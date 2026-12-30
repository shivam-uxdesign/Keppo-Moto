package com.ridetrack.app.data.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.ridetrack.app.AppContainer
import com.ridetrack.app.BuildConfig
import com.ridetrack.app.moments.Moment
import com.ridetrack.app.moments.exportName
import com.ridetrack.app.moments.MomentLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * BETA TOOL — writes a ZIP of ride exports to the cache and opens the share sheet.
 * Each ride gets `<stem>.json` (everything), `<stem>.csv` (1 Hz samples) and `<stem>.gpx`.
 */
object ExportShare {
    private const val AUTHORITY_SUFFIX = ".exports"

    /** How far an export has got: [done] of [total] steps (one per ride's files, one per video's sound). */
    data class Step(val label: String, val done: Int, val total: Int)

    /**
     * Exports [rideIds] (or every saved ride when null). Returns the number of rides exported.
     * [onProgress] hears each step; cancelling the caller stops between files and deletes the half-made ZIP.
     */
    suspend fun exportAndShare(
        context: Context,
        c: AppContainer,
        rideIds: List<String>? = null,
        onProgress: (Step) -> Unit = {},
    ): Int {
        val zip = withContext(Dispatchers.IO) {
            val all = c.rides.observeCompleted().first()
            val rides = if (rideIds == null) all else all.filter { it.id in rideIds }
            if (rides.isEmpty()) return@withContext null
            val bikes = c.bikes.observeBikes().first().associateBy { it.id }
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val name = if (rides.size == 1) RideExporter.fileStem(rides.first()) else "ridetrack-export-${rides.size}-rides"
            val file = File(dir, "$name.zip")
            val momentsOf = rides.associate { it.id to c.moments.forRide(it.id) }
            val videoCount = if (BuildConfig.TEST_BUILD) momentsOf.values.sumOf { list -> list.count { it.file.extension == "mp4" && it.file.isFile } } else 0
            val total = rides.size + videoCount
            var done = 0
            var video = 0
            onProgress(Step("Ride files", 0, total))
            try { ZipOutputStream(file.outputStream().buffered()).use { out ->
                fun put(path: String, text: String) {
                    out.putNextEntry(ZipEntry(path))
                    out.write(text.toByteArray(Charsets.UTF_8))
                    out.closeEntry()
                }
                val audioNames = HashSet<String>()
                fun putFile(path: String, f: File) {
                    out.putNextEntry(ZipEntry(path))
                    f.inputStream().use { it.copyTo(out) }
                    out.closeEntry()
                }
                rides.forEach { ride ->
                    ensureActive()
                    val track = c.rides.track(ride.id)
                    val bike = bikes[ride.bikeId]
                    val stem = RideExporter.fileStem(ride)
                    val folder = if (rides.size == 1) "" else "$stem/"
                    put("$folder$stem.json", RideExporter.json(ride, bike?.displayName, bike?.let { it.calibration != null }, track, BuildConfig.VERSION_NAME))
                    put("$folder$stem.csv", RideExporter.csv(ride, track))
                    put("$folder$stem.gpx", RideExporter.gpx(ride, track))
                    // Moments diagnostics: the capture log and what was saved (files themselves are not included).
                    val log = File(c.moments.dir(ride.id), MomentLog.FILE_NAME)
                    if (log.exists()) put("${folder}moments-log.txt", log.readText())
                    // Tester builds: every voice chunk's readings, to replay the speech rules on this ride.
                    val trace = File(c.moments.dir(ride.id), com.ridetrack.app.moments.VoiceTrace.FILE_NAME)
                    if (trace.exists()) put("${folder}${com.ridetrack.app.moments.VoiceTrace.FILE_NAME}", trace.readText())
                    val obdLog = File(c.moments.dir(ride.id), com.ridetrack.app.obd.ObdManager.LOG_FILE)
                    if (obdLog.exists()) put("${folder}${com.ridetrack.app.obd.ObdManager.LOG_FILE}", obdLog.readText())
                    // Keep moving, step 0: Google's traffic checks during the ride.
                    val trafficLog = File(c.moments.dir(ride.id), com.ridetrack.app.keepmoving.TrafficLogger.LOG_FILE)
                    if (trafficLog.exists()) put("${folder}${com.ridetrack.app.keepmoving.TrafficLogger.LOG_FILE}", trafficLog.readText())
                    val moments = momentsOf[ride.id].orEmpty()
                    if (moments.isNotEmpty() || log.exists()) put("${folder}moments.json", momentsJson(moments))
                    onProgress(Step(if (videoCount > 0) "Video sound" else "Ride files", ++done, total))
                    // Tester builds: each video's sound on its own (voice mic, and the engine mic when kept),
                    // named by the time it started, so it can be heard without the videos.
                    if (BuildConfig.TEST_BUILD) {
                        val index = StringBuilder(INDEX_HEADER)
                        moments.filter { it.file.extension == "mp4" && it.file.isFile }.forEach { m ->
                            ensureActive()
                            onProgress(Step("Video ${++video} of $videoCount", done, total))
                            val base = "${folder}audio/${m.exportName()}"
                            var stem = base
                            var n = 2
                            while (!audioNames.add(stem)) stem = "$base (${n++})"
                            val voice = File(dir, "voice.m4a")
                            if (runCatching { com.ridetrack.app.transcribe.ClipAudio.extract(m.file, voice) }.getOrDefault(false)) putFile("$stem voice.m4a", voice)
                            voice.delete()
                            if (m.engineFile.isFile) putFile("$stem engine.m4a", m.engineFile)
                            com.ridetrack.app.moments.TalkMarks.file(m.file).takeIf { it.isFile }?.let { putFile("$stem talk.csv", it) }
                            index.append(indexRow(stem.substringAfterLast('/'), m))
                            onProgress(Step("Video $video of $videoCount", ++done, total))
                        }
                        if (index.length > INDEX_HEADER.length) put("${folder}audio/index.csv", index.toString())
                        // Both mics exactly as recorded (lossless), named by the wall-clock ms each stretch starts.
                        File(c.moments.dir(ride.id), com.ridetrack.app.moments.LosslessFiles.FOLDER).listFiles { f -> f.extension == "flac" }
                            ?.sortedBy { it.name }?.forEach { ensureActive(); putFile("${folder}lossless/${it.name}", it) }
                    }
                }
                put("rides_summary.csv", RideExporter.summaryCsv(rides.map { it to bikes[it.bikeId]?.displayName }))
            } } catch (e: Throwable) {
                file.delete()
                throw e
            }
            onProgress(Step("Opening share", total, total))
            file to rides.size
        } ?: return 0

        val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, zip.first)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Keppo Moto export")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share ride data").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return zip.second
    }

    private const val INDEX_HEADER = "name,file,start,length_s,speed_kmh,trigger,why,numbers,engine_track,one_mic\n"

    /** One clip in audio/index.csv: its audio files' name, why it started, and whether it has its own engine sound. */
    internal fun indexRow(name: String, m: Moment, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val w = com.ridetrack.app.moments.MomentWhy.of(m)
        val start = m.clipStartMillis ?: m.timeMillis
        val kmh = (w.speedKmh ?: m.speedMps?.let { (it * 3.6).toFloat() })?.let { "%.0f".format(java.util.Locale.US, it) } ?: ""
        val cells = listOf(
            name,
            m.file.name,
            java.time.Instant.ofEpochMilli(start).atZone(zone).toLocalTime().toString(),
            m.durationMillis?.let { "%.1f".format(java.util.Locale.US, it / 1000.0) } ?: "",
            kmh,
            com.ridetrack.app.moments.MomentWhy.key(m),
            com.ridetrack.app.moments.MomentWhy.line(m, null) ?: "",
            w.numbers(),
            if (m.engineFile.isFile) "yes" else "no",
            w.oneMic ?: "",
        )
        return cells.joinToString(",") { csv(it) } + "\n"
    }

    private fun csv(v: String) = if (v.any { it == ',' || it == '"' || it == '\n' }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    private fun json(v: String) = v.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun talkJson(m: Moment): String =
        com.ridetrack.app.moments.TalkMarks.read(m.file).joinToString(", ", "[", "]") {
            "{\"startMs\": ${it.startMs}, \"endMs\": ${it.endMs}, \"start\": \"${java.time.Instant.ofEpochMilli(m.videoStartMillis + it.startMs)}\", \"end\": \"${java.time.Instant.ofEpochMilli(m.videoStartMillis + it.endMs)}\"}"
        }

    private fun momentsJson(list: List<Moment>): String = list.joinToString(",\n", "[\n", "\n]\n") { m ->
        "  {\"kind\": \"${m.kind}\", \"types\": \"${m.types.joinToString("+")}\", \"time\": \"${java.time.Instant.ofEpochMilli(m.timeMillis)}\", " +
            // When the video's first frame was filmed (the audio files start there too); null for photos and older clips.
            "\"clipStart\": ${m.clipStartMillis?.let { "\"${java.time.Instant.ofEpochMilli(it)}\"" } ?: "null"}, " +
            "\"file\": \"${m.file.name}\", \"bytes\": ${m.file.length()}, \"durationMs\": ${m.durationMillis ?: "null"}, " +
            "\"thumb\": ${m.thumb?.exists() == true}, " +
            // The same name as its audio files and audio/index.csv; why it started; its own engine sound or not.
            "\"name\": \"${json(m.exportName())}\", \"trigger\": \"${json(com.ridetrack.app.moments.MomentWhy.key(m))}\", " +
            "\"why\": ${com.ridetrack.app.moments.MomentWhy.line(m, null)?.let { "\"${json(it)}\"" } ?: "null"}, " +
            "\"numbers\": \"${json(com.ridetrack.app.moments.MomentWhy.of(m).numbers())}\", " +
            "\"engineTrack\": ${m.engineFile.isFile}, " +
            // Where the rider marked talking (from the clip's first frame, and as ride time).
            "\"talk\": ${talkJson(m)}, \"oneMic\": ${m.why?.oneMic?.let { "\"${json(it)}\"" } ?: "null"}, " +
            // Both cameras: the other camera's file and how it lines up (its frame at clip time t is at t - offset).
            "\"pair\": ${if (m.hasPair) com.ridetrack.app.moments.DualPair.read(m.file, m.camera)?.let { "{\"camera\": \"${it.camera}\", \"file\": \"${m.pairFile.name}\", \"offsetMs\": ${it.offsetMillis}}" } ?: "null" else "null"}}"
    }
}
