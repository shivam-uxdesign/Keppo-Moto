package com.ridetrack.app.transcribe

import android.content.Context
import android.net.Uri
import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.studio.EngineAudio
import org.json.JSONObject
import java.io.File

/**
 * Gemini's caption lines settled against a clip's voice (see [CaptionFit]), what happened kept
 * beside the clip (`<clip>.capfit.json`, for its Sound check), and each ride's tally as a note in
 * the log ("36 fitted · 3 moved · 1 re-read with Flash · 0 couldn't check").
 */
object CaptionCheck {
    /** What happened to one clip's captions; [reread]: asked again with the full model. */
    data class Record(val result: CaptionFit.Result, val shiftMs: Long, val reread: Boolean)

    /** [raw] lines from Gemini (times from the sound's start) in the video's time, checked against its voice. */
    fun settle(context: Context, video: File?, uri: Uri?, durMs: Long, raw: List<CaptionLine>): CaptionFit.Fit {
        val offset = runCatching { if (video != null) ClipAudio.startOffsetMs(video) else if (uri != null) ClipAudio.startOffsetMs(context, uri) else 0L }.getOrDefault(0L)
        val lines = if (offset > 0) raw.map { it.copy(startMs = it.startMs + offset, endMs = it.endMs + offset) } else raw
        return check(context, video, uri, durMs, lines)
    }

    /** [lines] (already in the video's time) checked against the clip's voice. */
    fun check(context: Context, video: File?, uri: Uri?, durMs: Long, lines: List<CaptionLine>): CaptionFit.Fit {
        if (lines.isEmpty()) return CaptionFit.Fit(CaptionFit.Result.FITTED, lines, 0, 1f)
        val speech = runCatching {
            val offset = if (video != null) ClipAudio.startOffsetMs(video) else if (uri != null) ClipAudio.startOffsetMs(context, uri) else 0L
            EngineAudio.decode(context, video, uri)?.let { (pcm, rate) -> CaptionFit.speech(pcm, rate, offset) }
        }.getOrNull()
        return CaptionFit.fit(lines, speech, durMs.coerceAtLeast(lines.maxOf { it.endMs }))
    }

    private fun file(clip: File) = File(clip.parentFile, clip.name + ".capfit.json")

    fun save(clip: File, r: Record) = runCatching {
        file(clip).writeText(JSONObject().put("result", r.result.name).put("shift", r.shiftMs).put("reread", r.reread).put("at", System.currentTimeMillis()).toString())
    }

    fun read(clip: File): Record? = runCatching {
        val o = JSONObject(file(clip).readText())
        Record(CaptionFit.Result.valueOf(o.getString("result")), o.optLong("shift"), o.optBoolean("reread"))
    }.getOrNull()

    /** Checked before (old clips are checked once, the next time Studio reads the ride). */
    fun checked(clip: File): Boolean = file(clip).isFile

    /** One clip's line for its Sound check. */
    fun line(r: Record): String = when {
        r.reread -> "Read again with full Flash: the first timings didn't fit" + if (r.result == CaptionFit.Result.MOVED) ", then moved ${secs(r.shiftMs)}" else ""
        r.result == CaptionFit.Result.MOVED -> "Captions moved ${secs(r.shiftMs)} to fit your voice"
        r.result == CaptionFit.Result.UNCHECKED -> "Captions couldn't be checked: your voice and the wind are too alike"
        r.result == CaptionFit.Result.POOR -> "Captions may be off: they didn't fit your voice"
        else -> "Captions fit your voice"
    }

    private fun secs(ms: Long) = String.format(java.util.Locale.US, "%s%.1f s", if (ms > 0) "+" else "−", kotlin.math.abs(ms) / 1000.0)

    /** A ride's tally, for the log note. */
    class Tally {
        var fitted = 0; var moved = 0; var reread = 0; var unchecked = 0; var poor = 0
        fun add(r: Record) {
            if (r.reread) reread++
            when (r.result) {
                CaptionFit.Result.FITTED -> fitted++
                CaptionFit.Result.MOVED -> moved++
                CaptionFit.Result.UNCHECKED -> unchecked++
                CaptionFit.Result.POOR -> poor++
            }
        }
        val any get() = fitted + moved + unchecked + poor > 0
        fun line() = "$fitted fitted · $moved moved · $reread re-read with Flash · $unchecked couldn't check" + if (poor > 0) " · $poor still off" else ""
    }

    /** The share of clips, over the last [rides] rides' notes, that were moved, re-read or unchecked. */
    fun summary(notes: List<String>, rides: Int = 10): String? {
        val re = Regex("(\\d+) fitted · (\\d+) moved · (\\d+) re-read with Flash · (\\d+) couldn't check(?: · (\\d+) still off)?")
        val got = notes.mapNotNull { re.find(it)?.groupValues }.take(rides)
        if (got.isEmpty()) return null
        val fitted = got.sumOf { it[1].toInt() }; val moved = got.sumOf { it[2].toInt() }; val reread = got.sumOf { it[3].toInt() }
        val un = got.sumOf { it[4].toInt() }; val off = got.sumOf { it[5].toIntOrNull() ?: 0 }
        val all = (fitted + moved + un + off).coerceAtLeast(1)
        fun pct(n: Int) = "${(n * 100 + all / 2) / all}%"
        return "Caption timing, last ${got.size} ride${if (got.size == 1) "" else "s"}: ${pct(reread)} of clips re-read with Flash, ${pct(moved)} moved, ${pct(un)} couldn't check"
    }
}
