package com.ridetrack.app.journal

import android.content.Context
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ridetrack.app.RideTrackApp
import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.studio.JumpCuts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** One line of a ride's notes: what the rider said, in their words, and where in which clip. */
data class RideNote(val momentId: String, val atMillis: Long, val offsetMs: Long, val text: String)

/** A talking clip, as the notes read it: its id, when its video starts, and its timed lines. */
data class TalkClip(val momentId: String, val videoStartMillis: Long, val durationMs: Long, val lines: List<CaptionLine>)

/**
 * A ride's notes for Keppo Journal: like meeting minutes, what the rider talked about, in their
 * own words (Hinglish as said), each pointing at the clip and the second. Worked out on the phone
 * at once (the clearest line of each talking clip), then written better by Gemini once the words
 * are in. Kept in `ride-notes/<rideId>.json`. The pure parts are unit-tested.
 */
object RideNotes {
    const val MAX = 8
    private const val MIN_WORDS = 3
    private const val MAX_CHARS = 140

    /** What the notes were made from: changes when a clip is added, or its words change. */
    fun key(clips: List<TalkClip>): String = clips.sortedBy { it.momentId }
        .joinToString("|") { c -> c.momentId + ":" + c.lines.joinToString(" ") { it.text } }.hashCode().toString(16)

    /** The phone's own notes: each talking clip's clearest line, at most [max], spread over the ride. */
    fun fromPhone(clips: List<TalkClip>, max: Int = MAX): List<RideNote> {
        val best = clips.mapNotNull { c ->
            val l = c.lines.filter { !JumpCuts.isFiller(it.text) && words(it.text) >= MIN_WORDS }.maxByOrNull { words(it.text) } ?: return@mapNotNull null
            RideNote(c.momentId, c.videoStartMillis + l.startMs, l.startMs, clean(l.text)) to words(l.text)
        }.sortedBy { it.first.atMillis }
        if (best.size <= max) return best.map { it.first }
        // Too many: the wordiest in each stretch of the ride, so the notes cover all of it.
        val step = best.size.toDouble() / max
        return (0 until max).map { k -> best.subList((k * step).toInt(), ((k + 1) * step).toInt().coerceAtLeast((k * step).toInt() + 1)).maxBy { it.second }.first }
    }

    /** What Gemini is asked: the clips' words with their times, for 3–8 notes in the rider's own words. */
    fun prompt(rideName: String, clips: List<TalkClip>): String = buildString {
        appendLine("These are the clips from one motorcycle ride (\"${rideName.replace("\"", "'")}\") where the rider talked, with what they said and when (seconds into each clip).")
        appendLine("Write the ride's notes, like short meeting minutes: the $MAX or fewer things they talked about that are worth remembering, in time order.")
        appendLine("Keep the rider's own words and language: Hinglish stays Hinglish in English letters, exactly as said. Don't translate, don't add anything they didn't say. Leave out fillers and repeats. Each note is at most 15 words.")
        appendLine("Each note points at the clip and the second where it was said.")
        clips.forEachIndexed { i, c ->
            appendLine("c$i:")
            c.lines.forEach { l -> appendLine("  ${sec(l.startMs)} \"${l.text.replace("\"", "'")}\"") }
        }
        append("Reply with JSON only: {\"notes\":[{\"clip\":\"c0\",\"at\":12.4,\"text\":\"…\"}]}")
    }

    /** Gemini's notes, kept only where the clip is real; the time stays inside the clip. */
    fun parse(reply: String, clips: List<TalkClip>): List<RideNote> = runCatching {
        val a = reply.indexOf('{'); val b = reply.lastIndexOf('}')
        val arr = JSONObject(if (a >= 0 && b > a) reply.substring(a, b + 1) else reply).optJSONArray("notes") ?: return emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val c = o.optString("clip").removePrefix("c").toIntOrNull()?.let { clips.getOrNull(it) } ?: return@mapNotNull null
            val text = clean(o.optString("text")).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val at = (o.optDouble("at", 0.0) * 1000).toLong().coerceIn(0, c.durationMs.coerceAtLeast(0))
            RideNote(c.momentId, c.videoStartMillis + at, at, text)
        }.sortedBy { it.atMillis }.take(MAX)
    }.getOrDefault(emptyList())

    private fun words(t: String) = t.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    private fun clean(t: String): String {
        val s = t.trim().trim('"', '“', '”').replace(Regex("\\s+"), " ")
        return if (s.length <= MAX_CHARS) s else s.take(MAX_CHARS).substringBeforeLast(' ') + "…"
    }

    private fun sec(ms: Long) = String.format(Locale.US, "%.1f", ms / 1000.0)

    // ---- kept on the phone -------------------------------------------------------------------

    /** The notes as kept: who wrote them ("phone" or "gemini") and what from ([key]). */
    data class Saved(val by: String, val key: String, val notes: List<RideNote>)

    private fun file(context: Context, rideId: String) = File(File(context.filesDir, "ride-notes").apply { mkdirs() }, "$rideId.json")

    fun load(context: Context, rideId: String): Saved? = runCatching {
        val f = file(context, rideId).takeIf { it.isFile } ?: return null
        val o = JSONObject(f.readText())
        val arr = o.optJSONArray("notes") ?: JSONArray()
        Saved(o.optString("by"), o.optString("key"), (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::note) })
    }.getOrNull()

    fun save(context: Context, rideId: String, s: Saved) {
        file(context, rideId).writeText(JSONObject().put("by", s.by).put("key", s.key).put("notes", JSONArray().apply { s.notes.forEach { put(json(it)) } }).toString())
    }

    fun json(n: RideNote): JSONObject = JSONObject().put("momentId", n.momentId).put("atMillis", n.atMillis).put("offsetMs", n.offsetMs).put("text", n.text)

    private fun note(o: JSONObject): RideNote? {
        val id = o.optString("momentId").takeIf { it.isNotEmpty() } ?: return null
        return RideNote(id, o.optLong("atMillis"), o.optLong("offsetMs"), o.optString("text"))
    }

    /**
     * The notes for [clips] now: the kept ones when nothing changed; else the phone's own (kept),
     * and Gemini is asked to write them better when it may.
     */
    fun current(context: Context, rideId: String, clips: List<TalkClip>, geminiMay: Boolean): Saved {
        val key = key(clips)
        load(context, rideId)?.takeIf { it.key == key }?.let { return it }
        val mine = Saved("phone", key, fromPhone(clips))
        save(context, rideId, mine)
        if (geminiMay && clips.isNotEmpty()) schedule(context, rideId)
        return mine
    }

    fun schedule(context: Context, rideId: String) {
        val req = OneTimeWorkRequestBuilder<RideNotesWorker>()
            .setInputData(workDataOf(RideNotesWorker.RIDE to rideId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("ride-notes-$rideId", ExistingWorkPolicy.REPLACE, req)
    }
}

/** Gemini writes a ride's notes (one small text request), then Keppo Journal is told. */
class RideNotesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = (applicationContext as RideTrackApp).container
        val rideId = inputData.getString(RIDE) ?: return@withContext Result.success()
        if (!c.transcripts.available || !c.aiConsent.isGiven || !c.entitlements.isPro) return@withContext Result.success()
        val ride = c.rides.get(rideId) ?: return@withContext Result.success()
        val clips = c.journal.talkClips(rideId)
        if (clips.isEmpty()) return@withContext Result.success()
        val key = RideNotes.key(clips)
        if (RideNotes.load(applicationContext, rideId)?.let { it.by == "gemini" && it.key == key } == true) return@withContext Result.success()
        try {
            val g = com.ridetrack.app.studio.StudioGemini(preferred = { c.transcripts.model }, onWorking = { })
            val notes = RideNotes.parse(g.rideNotes(RideNotes.prompt(ride.name, clips)), clips)
            if (notes.isEmpty()) return@withContext Result.success()
            RideNotes.save(applicationContext, rideId, RideNotes.Saved("gemini", key, notes))
            if (c.settings.settings.first().journalSharing) c.journal.onRideSaved(rideId)
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // The phone's own notes stay; another try later.
            c.errors.warn("Ride notes", "Gemini couldn't write the ride's notes: ${e.message}")
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }

    companion object {
        const val RIDE = "rideId"
    }
}

/** Moments the rider sent to Keppo Journal (their clip goes into the entry). Kept on the phone. */
class JournalPicks(context: Context) {
    private val prefs = context.getSharedPreferences("journal-picks", Context.MODE_PRIVATE)
    private val _picked = kotlinx.coroutines.flow.MutableStateFlow(prefs.getStringSet(KEY, emptySet()).orEmpty())
    val picked: kotlinx.coroutines.flow.StateFlow<Set<String>> = _picked

    fun has(id: String) = id in _picked.value

    fun set(id: String, on: Boolean) {
        _picked.value = if (on) _picked.value + id else _picked.value - id
        prefs.edit { putStringSet(KEY, _picked.value) }
    }

    private companion object { const val KEY = "moments" }
}
