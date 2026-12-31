package com.ridetrack.app.transcribe

import android.content.Context
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.FirebaseApp
import com.ridetrack.app.RideTrackApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/** Where transcription stands, for Profile. */
data class TranscriptStatus(
    val waiting: Int = 0,
    val lastError: String? = null,
    /** Clips Gemini kept leaving out, given up on (moment ids): Reels go ahead without their words. */
    val gaveUp: Set<String> = emptySet(),
    /** When the job tries the clips Gemini left out again; null when it isn't waiting to. */
    val retryAt: Long? = null,
)

/**
 * "Write down what I say": talking clips are transcribed with Gemini through the app's Firebase
 * project after the ride, in the background (on Wi-Fi unless the rider allows mobile data).
 */
/** The writing-down job: running now, waiting to run, or not queued. */
enum class TranscribeRun { WRITING, WAITING, IDLE }

class Transcripts(private val context: Context) {
    private val state = context.getSharedPreferences("transcripts", Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(
        TranscriptStatus(
            lastError = state.getString(ERROR, null),
            gaveUp = state.getStringSet(GAVE_UP, null).orEmpty().toSet(),
            retryAt = state.getLong(RETRY_AT, 0L).takeIf { it > System.currentTimeMillis() },
        ),
    )
    val status: StateFlow<TranscriptStatus> = _status.asStateFlow()

    /** Built with the Firebase config (app/google-services.json); without it there's nothing to send to. */
    val available: Boolean get() = FirebaseApp.getApps(context).isNotEmpty()

    fun setError(e: String?) {
        state.edit().putString(ERROR, e).apply()
        _status.value = _status.value.copy(lastError = e)
    }

    fun setWaiting(n: Int) {
        _status.value = _status.value.copy(waiting = n)
    }

    fun setRetryAt(at: Long?) {
        state.edit { putLong(RETRY_AT, at ?: 0L) }
        _status.value = _status.value.copy(retryAt = at)
    }

    /** Gemini left [id] out once more: how many runs it has now been left out of. */
    fun leftOut(id: String): Int {
        val n = state.getInt(TRIES + id, 0) + 1
        state.edit { putInt(TRIES + id, n) }
        return n
    }

    /** Stop asking for [ids]: Reels go ahead without their words (Try again asks once more). */
    fun giveUp(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val all = _status.value.gaveUp + ids
        state.edit { putStringSet(GAVE_UP, all); ids.forEach { remove(TRIES + it) } }
        _status.value = _status.value.copy(gaveUp = all)
    }

    /**
     * Try [ids] again now (given up on, or still waiting): they're asked for afresh, straight away
     * on any connection.
     */
    suspend fun tryAgain(ids: Collection<String>, moments: com.ridetrack.app.moments.MomentRepository) {
        val all = _status.value.gaveUp - ids.toSet()
        state.edit { putStringSet(GAVE_UP, all); ids.forEach { remove(TRIES + it) } }
        _status.value = _status.value.copy(gaveUp = all)
        moments.clearTranscripts(ids.toList())
        setRetryAt(null)
        setError(null)
        schedule(wifiOnly = false, now = true)
    }

    /** What the background job is doing now: writing, waiting (for a connection or its retry), or nothing. */
    val run: kotlinx.coroutines.flow.Flow<TranscribeRun>
        get() = WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(WORK).map { infos ->
            when {
                infos.any { it.state == androidx.work.WorkInfo.State.RUNNING } -> TranscribeRun.WRITING
                infos.any { it.state == androidx.work.WorkInfo.State.ENQUEUED || it.state == androidx.work.WorkInfo.State.BLOCKED } -> TranscribeRun.WAITING
                else -> TranscribeRun.IDLE
            }
        }

    /** Transcribe soon. */
    fun schedule(wifiOnly: Boolean, now: Boolean = false) {
        if (!available) return
        val req = OneTimeWorkRequestBuilder<TranscribeWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()
        // KEEP: a job already waiting or running carries on (it picks up every waiting clip);
        // replacing it would cancel the one in progress.
        // Try again: a job waiting for its retry is replaced, so it runs now (a running one carries on).
        val running = now && runCatching { WorkManager.getInstance(context).getWorkInfosForUniqueWork(WORK).get().any { it.state == androidx.work.WorkInfo.State.RUNNING } }.getOrDefault(false)
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, if (now && !running) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, req)
    }

    /**
     * Only clips filmed after this are written out in the background: older ones are skipped
     * (Studio still reads them when you make a Reel of that ride). Set the first time it's asked.
     */
    val since: Long
        get() = state.getLong(SINCE, 0L).takeIf { it > 0 } ?: System.currentTimeMillis().also { state.edit().putLong(SINCE, it).apply() }

    /** The Gemini model that last worked. */
    internal var model: String?
        get() = state.getString(MODEL, null)
        set(v) = state.edit().putString(MODEL, v).apply()

    private companion object {
        const val ERROR = "last_error"
        const val MODEL = "model"
        const val SINCE = "since"
        const val WORK = "keppo-transcribe"
        const val GAVE_UP = "gave_up"
        const val TRIES = "tries_"
        const val RETRY_AT = "retry_at"
    }
}

/** Transcribes waiting talking clips, a few seconds apart (the free tier limits requests per minute). */
class TranscribeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = (applicationContext as RideTrackApp).container
        val t = c.transcripts
        // Gemini captions are Pro; free riders type theirs in the moment viewer.
        if (!t.available || !c.entitlements.isPro || !c.aiConsent.isGiven || !c.settings.settings.first().moments.transcribe) return@withContext Result.success()
        val waiting = c.moments.untranscribed().filter { it.timeMillis >= t.since }
        t.setWaiting(waiting.size)
        if (waiting.isEmpty()) return@withContext Result.success()
        val rides = HashSet<String>()
        // Clips Gemini answered without (it sometimes leaves a few out of a batch).
        val leftOut = ArrayList<com.ridetrack.app.moments.Moment>()
        // Clips whose timings didn't fit the rider's voice: each read again with full Flash, after the batches.
        val again = ArrayList<Pair<com.ridetrack.app.moments.Moment, com.ridetrack.app.studio.StudioGemini.Heard>>()
        val tally = HashMap<String, CaptionCheck.Tally>()
        try {
            val g = com.ridetrack.app.studio.StudioGemini(preferred = { t.model }, onWorking = { t.model = it })
            // Clips Studio already captioned need no request: their words become the transcript.
            val todo = ArrayList<com.ridetrack.app.moments.Moment>()
            for (m in waiting) {
                val saved = com.ridetrack.app.studio.StudioText.load(m.file)
                if (saved != null) { c.moments.setTranscript(m.id, saved.joinToString(" ") { it.text }); rides += m.rideId } else if (m.file.exists()) todo += m
            }
            // Several clips per request: the free tier allows only a few requests a day. Fewer on
            // mobile data (slow uploads, more drops); halved again when Gemini answers too slowly.
            var most = if (GeminiNet.metered(applicationContext)) METERED_CLIPS else MAX_CLIPS
            var left = todo.size
            val queue = ArrayDeque(batches(todo, most))
            val drops = GeminiNet.drops.get()
            // Clips asked again on their own: after a refusal over a song's words, and after taking too long.
            val sing = HashSet<String>()
            val slow = HashSet<String>()
            while (queue.isNotEmpty()) {
                if (isStopped) break
                val batch = queue.removeFirst()
                if (batch.size > most) { batch.chunked(most).asReversed().forEach { queue.addFirst(it) }; continue }
                // The cleaned voice when it can be made (fewer wrong words at speed), else the clip's own sound.
                val audios = batch.map { m ->
                    val wav = File(applicationContext.cacheDir, "transcribe-${m.id}.wav")
                    m to (if (com.ridetrack.app.studio.CleanVoiceFile.write(applicationContext, m.file, wav) && wav.length() <= MAX_BYTES) wav else File(applicationContext.cacheDir, "transcribe-${m.id}.m4a"))
                }
                try {
                    val usable = audios.filter { (m, f) -> (f.extension == "wav" || ClipAudio.extract(m.file, f)) && f.length() <= MAX_BYTES }
                    audios.filter { it !in usable }.forEach { (m, _) -> c.moments.setTranscript(m.id, ""); rides += m.rideId }
                    val one = batch.singleOrNull()?.id
                    val results = if (usable.isEmpty()) emptyList() else g.hear(usable.map { it.second }, singing = one in sing, slow = one in slow)
                    usable.forEachIndexed { i, (m, _) ->
                        val heard = results.getOrNull(i) ?: run { leftOut += m; return@forEachIndexed } // left out by Gemini: asked again
                        // Checked against the clip's voice: slid into place, or asked again with full Flash below.
                        val fit = CaptionCheck.settle(applicationContext, m.file, null, m.durationMillis ?: 0, heard.lines)
                        if (fit.result == CaptionFit.Result.POOR) { again += m to heard; return@forEachIndexed }
                        CaptionCheck.save(m.file, CaptionCheck.Record(fit.result, fit.shiftMs, reread = false).also { tally.getOrPut(m.rideId) { CaptionCheck.Tally() }.add(it) })
                        val lines = fit.lines
                        com.ridetrack.app.studio.StudioText.save(m.file, lines)
                        c.moments.setTranscript(m.id, lines.joinToString(" ") { it.text })
                        // Sound keywords: talking and its words, the sounds heard, a shout.
                        runCatching {
                            val said = com.ridetrack.app.studio.ClipTags.of(lines, "back", null).filter { it != "road" && it != "talking" }
                            val shouted = com.ridetrack.app.studio.EngineAudio.decode(applicationContext, m.file, null)?.let { (pcm, rate) -> com.ridetrack.app.moments.MomentKeywords.loud(pcm, rate) } == true
                            c.moments.addKeywords(m.id, com.ridetrack.app.moments.MomentKeywords.sound(said, heard.sounds, shouted))
                        }
                        rides += m.rideId
                    }
                } catch (e: GeminiUnreachable) {
                    // Too slow for this connection: the same clips in smaller requests.
                    if (!e.timedOut) throw e
                    if (batch.size > 1) {
                        most = (batch.size / 2).coerceAtLeast(1)
                        batch.chunked(most).asReversed().forEach { queue.addFirst(it) }
                        continue
                    }
                    // One clip alone too slow: once more with twice the time, then it waits for the next run (the rest go on).
                    val m = batch.single()
                    if (slow.add(m.id)) { queue.addFirst(batch); continue }
                    leftOut += m
                    c.errors.warn("Transcripts", "${m.file.name}: Gemini took too long twice; asked again on the next run", e)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException || !GeminiNet.isRecitation(e)) throw e
                    // Refused over a song's words (the rider singing along): only that clip is asked again,
                    // with the song as "♪ singing"; still refused, it goes without words and the rest go on.
                    if (batch.size > 1) { batch.chunked(1).asReversed().forEach { queue.addFirst(it) }; continue }
                    val m = batch.single()
                    if (sing.add(m.id)) { queue.addFirst(batch); continue }
                    com.ridetrack.app.studio.StudioText.save(m.file, emptyList())
                    c.moments.setTranscript(m.id, "")
                    rides += m.rideId
                    c.errors.warn("Transcripts", "${m.file.name}: Gemini wouldn't write it (a song in it); left without words", e)
                } finally {
                    audios.forEach { it.second.delete() }
                }
                left -= batch.size
                t.setWaiting(left)
                delay(BETWEEN_MILLIS)
            }
            for ((m, first) in again) {
                if (isStopped) break
                val f = File(applicationContext.cacheDir, "transcribe-again-${m.id}.m4a")
                try {
                    val heard = (if (ClipAudio.extract(m.file, f)) runCatching { g.hear(listOf(f), com.ridetrack.app.studio.FULL_FLASH).firstOrNull() }
                        .onFailure { e -> if (e is kotlinx.coroutines.CancellationException) throw e; c.errors.warn("Transcripts", "Couldn't read a clip again with full Flash", e) }.getOrNull() else null) ?: first
                    val fit = CaptionCheck.settle(applicationContext, m.file, null, m.durationMillis ?: 0, heard.lines)
                    // Still off: the full model's reading is kept anyway.
                    com.ridetrack.app.studio.StudioText.save(m.file, fit.lines)
                    c.moments.setTranscript(m.id, fit.lines.joinToString(" ") { it.text })
                    CaptionCheck.save(m.file, CaptionCheck.Record(fit.result, fit.shiftMs, reread = heard !== first).also { tally.getOrPut(m.rideId) { CaptionCheck.Tally() }.add(it) })
                    rides += m.rideId
                } finally {
                    f.delete()
                }
            }
            // Each ride's tally, as a note in the log (You › Error log; summed in You › Moments).
            tally.forEach { (ride, t) -> if (t.any) c.errors.note("Captions", "${runCatching { c.rides.get(ride)?.name }.getOrNull() ?: "Ride"}: ${t.line()}") }
            (GeminiNet.drops.get() - drops).takeIf { it > 0 }?.let { n ->
                c.errors.warn("Transcripts", "The connection dropped $n time${if (n > 1) "s" else ""} while sending clips; they were sent again when it came back")
            }
            t.setError(null)
            // Left out: asked again on the next two runs (in about 5, then 10 minutes); after
            // that, Reels go ahead without their words (Studio's card offers Try again).
            val tooMany = leftOut.filter { t.leftOut(it.id) >= MAX_RUNS }
            tooMany.forEach { m -> c.moments.setTranscript(m.id, ""); rides += m.rideId }
            t.giveUp(tooMany.map { it.id })
            if (tooMany.isNotEmpty()) c.errors.warn("Transcripts", "Gemini kept leaving out ${tooMany.size} clip${if (tooMany.size > 1) "s" else ""}: Reels go ahead without their words")
            if (leftOut.size > tooMany.size) {
                t.setRetryAt(System.currentTimeMillis() + RETRY_MS * (1L shl runAttemptCount.coerceAtMost(4)))
                Result.retry()
            } else {
                t.setRetryAt(null)
                Result.success()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Stopped by the system (or a newer job): not an error, the clips wait for the next run.
            throw e
        } catch (e: FirebaseTranscriber.Busy) {
            c.errors.record("Transcripts", FirebaseTranscriber.busyMessage(e), e)
            // Profile shows a live countdown from the saved reset time instead of a frozen message.
            t.setError(null)
            Result.retry()
        } catch (e: Exception) {
            c.errors.record("Transcripts", "Couldn't transcribe", e)
            t.setError(
                when {
                    GeminiNet.isUnreachable(e) -> GeminiNet.message(e)
                    AppCheckSetup.isRejected(e) -> "Firebase didn't accept this phone (App Check). Add the debug token shown below in Firebase › App Check › Manage debug tokens."
                    else -> "Couldn't transcribe: ${e.message}"
                },
            )
            // A dropped connection says nothing about the model: keep the one that worked.
            if (!GeminiNet.isUnreachable(e)) t.model = null
            Result.retry()
        } finally {
            // Keppo Journal and the backup pick up the new transcripts.
            rides.forEach { c.journal.onRideSaved(it) }
            if (rides.isNotEmpty()) c.backUpSoon()
            // A ride whose words are all in (or given up on) and has no ideas yet: on to its top 3.
            runCatching { readyRides(c, rides) }
        }
    }

    /** Rides in [rides] with every talking clip written down (or given up on) and no ideas yet: their top 3 are found and made. */
    private suspend fun readyRides(c: com.ridetrack.app.AppContainer, rides: Set<String>) {
        if (rides.isEmpty()) return
        val open = c.moments.untranscribed().map { it.rideId }.toSet()
        rides.filter { it !in open }.forEach { id ->
            if (com.ridetrack.app.studio.AfterRideWorker.hasIdeas(applicationContext, id) || com.ridetrack.app.studio.AfterRideWorker.pending(applicationContext, id)) return@forEach
            com.ridetrack.app.studio.AfterRideWorker.schedule(applicationContext, id)
        }
    }

    /** Up to [most] clips per request, and not more sound than Gemini takes inline. */
    private fun batches(list: List<com.ridetrack.app.moments.Moment>, most: Int): List<List<com.ridetrack.app.moments.Moment>> {
        val out = ArrayList<List<com.ridetrack.app.moments.Moment>>()
        var cur = ArrayList<com.ridetrack.app.moments.Moment>()
        var bytes = 0L
        for (m in list) {
            // About 12 kB of sound per second of video.
            val est = (m.durationMillis ?: 20_000) * 12
            if (cur.isNotEmpty() && (cur.size >= most || bytes + est > MAX_BATCH_BYTES)) { out += cur; cur = ArrayList(); bytes = 0 }
            cur += m
            bytes += est
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    private companion object {
        const val MAX_BATCH_BYTES = 9L * 1024 * 1024
        /** Runs a clip Gemini leaves out is asked for, before Reels go ahead without its words. */
        const val MAX_RUNS = 3
        /** The first retry's wait (it doubles after). */
        const val RETRY_MS = 5 * 60_000L
        const val BETWEEN_MILLIS = 5_000L
        const val MAX_CLIPS = 4
        /** On mobile data: about 1 MB of sound per request. */
        const val METERED_CLIPS = 3
        /** Gemini takes up to 20 MB inline; base64 adds a third. */
        const val MAX_BYTES = 14L * 1024 * 1024
    }
}
