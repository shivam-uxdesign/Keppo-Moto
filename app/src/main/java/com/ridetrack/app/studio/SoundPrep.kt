package com.ridetrack.app.studio

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ridetrack.app.RideTrackApp
import com.ridetrack.app.moments.MomentKind

/**
 * After a ride, each video's sound is cleaned and mixed as its Sound says (or the default style),
 * so it opens ready everywhere it plays: the moment viewer, the ride's pop-up, sharing and saving.
 * Waits for the battery not to be low; a stopped run picks up where it was (made ones are kept).
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class SoundPrepWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as RideTrackApp).container
        val rideId = inputData.getString(RIDE) ?: return Result.success()
        val clips = runCatching { c.moments.forRide(rideId) }.getOrDefault(emptyList()).filter { it.kind == MomentKind.CLIP && it.file.isFile }
        var made = 0
        for (m in clips.sortedByDescending { it.timeMillis }) {
            if (isStopped) return Result.retry()
            val s = runCatching { MomentSoundDefaults.of(applicationContext, m.file) }.getOrDefault(MomentSoundSettings())
            val engine = m.engineFile.takeIf { it.isFile }
            if (MomentSoundMix.cached(applicationContext, m.file, engine, s) != null) continue
            runCatching { MomentSoundMix.render(applicationContext, m.file, engine, s, cancelled = { isStopped }) }
                .onSuccess { if (it != null) made++ }
                .onFailure { c.errors.warn("Sound", "Couldn't clean a video's sound after the ride", it) }
        }
        if (made > 0) c.errors.note("Sound", "$made video${if (made == 1) "" else "s"} cleaned after the ride")
        return Result.success()
    }

    companion object {
        private const val RIDE = "ride"

        fun schedule(context: Context, rideId: String) {
            val req = OneTimeWorkRequestBuilder<SoundPrepWorker>()
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .setInputData(workDataOf(RIDE to rideId))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("sound-prep-$rideId", ExistingWorkPolicy.KEEP, req)
        }
    }
}

/**
 * A clip's voice cleaned (the voice model, as Clean plays it) for captions: mono 16 kHz WAV, so
 * Gemini hears the words without the wind. Gemini charges by the second, so it costs the same as
 * the clip's own sound; only bigger to send (32 KB a second). Uses what cleaning after the ride
 * already made when it's there.
 */
object CleanVoiceFile {
    const val RATE = 16_000

    /** [clip]'s cleaned voice written to [out]; false (nothing written) when it can't be made. */
    fun write(context: Context, clip: java.io.File, out: java.io.File): Boolean = runCatching {
        val uri = android.net.Uri.fromFile(clip)
        val r = android.media.MediaMetadataRetriever()
        val lengthMs = try { r.setDataSource(clip.path); r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() } finally { runCatching { r.release() } } ?: return false
        if (lengthMs <= 0) return false
        val own = MomentSoundDefaults.of(context, clip)
        val fx = own.voiceFx.copy(cleanOn = true, clean = (if (own.clean) own.strength else CleanStrength.NORMAL).amount, noiseOn = false, voiceOn = false, cleanSkip = false)
        val (from, to) = PreparedSound.range(0, lengthMs)
        val d = PreparedSound.make(context, uri, from, to, fx)?.takeIf { it.covers(fx) } ?: return false
        val n = (lengthMs * d.rate / 1000).toInt()
        val x = FloatArray(n) { i -> d.mono(fx, i - (d.startMs * d.rate / 1000).toInt()) }
        val y = Resample.to(x, d.rate, RATE)
        val tmp = java.io.File(out.path + ".tmp")
        java.io.RandomAccessFile(tmp, "rw").use { f ->
            f.setLength(0)
            val data = y.size * 2
            val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
            h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            h.put("data".toByteArray()).putInt(data)
            f.write(h.array())
            val b = java.nio.ByteBuffer.allocate(data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            for (v in y) b.putShort((v * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            f.write(b.array())
        }
        tmp.renameTo(out)
    }.getOrDefault(false)
}
