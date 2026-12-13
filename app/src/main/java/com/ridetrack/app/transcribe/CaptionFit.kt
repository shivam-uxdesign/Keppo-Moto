package com.ridetrack.app.transcribe

import com.ridetrack.app.studio.CaptionLine
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Do Gemini's caption timings sit where the rider actually talks? Checked on the phone against the
 * clip's own voice mic: fine as they are, a steady offset slid into place (per clip, then a little
 * per line), a poor fit (asked again, with the full model), or no way to tell (wind drowns the voice).
 * Pure, unit-tested; times are the video's.
 */
object CaptionFit {
    enum class Result(val word: String) { FITTED("fitted"), MOVED("moved"), POOR("poor fit"), UNCHECKED("couldn't check") }

    /** [lines] as they should be, what happened, how far they moved (ms) and how well they fit (0..1). */
    data class Fit(val result: Result, val lines: List<CaptionLine>, val shiftMs: Long, val score: Float)

    const val FRAME_MS = 50
    private const val SEARCH_MS = 3_000L
    private const val LINE_NUDGE_MS = 400L
    private const val GOOD = 0.6f
    private const val BETTER_BY = 0.15f
    private const val POOR_BELOW = 0.45f

    /**
     * Which [FRAME_MS] frames have speech, from [pcm] at [rate] (mono 16-bit), starting [offsetMs]
     * into the video. Null when the loud and quiet parts are too alike to tell (steady wind).
     */
    fun speech(pcm: ShortArray, rate: Int, offsetMs: Long = 0): BooleanArray? {
        val per = (rate * FRAME_MS / 1000).coerceAtLeast(1)
        val n = pcm.size / per
        if (n < 10) return null
        val db = FloatArray(n) { f ->
            var sum = 0.0
            for (i in f * per until (f + 1) * per) { val v = pcm[i].toDouble(); sum += v * v }
            (20 * log10(sqrt(sum / per) + 1.0)).toFloat()
        }
        val sorted = db.sorted()
        val floor = sorted[(n * 0.2).toInt()]
        val high = sorted[(n * 0.95).toInt().coerceAtMost(n - 1)]
        if (high - floor < 6f) return null
        val gate = floor + maxOf(6f, (high - floor) * 0.35f)
        val lead = (offsetMs / FRAME_MS).toInt().coerceAtLeast(0)
        return BooleanArray(lead + n) { i -> i >= lead && db[i - lead] > gate }
    }

    /** How much of the lines' time (shifted by [shiftMs]) has speech under it, 0..1. */
    fun score(lines: List<CaptionLine>, speech: BooleanArray, shiftMs: Long = 0): Float {
        var said = 0
        var all = 0
        lines.forEach { l ->
            val a = ((l.startMs + shiftMs) / FRAME_MS).toInt()
            val b = ((l.endMs + shiftMs) / FRAME_MS).toInt()
            for (f in a until b) { all++; if (f in speech.indices && speech[f]) said++ }
        }
        return if (all == 0) 1f else said.toFloat() / all
    }

    /** [lines] checked against [speech] (null: couldn't tell); [durMs] is the clip's length. */
    fun fit(lines: List<CaptionLine>, speech: BooleanArray?, durMs: Long): Fit {
        if (lines.isEmpty()) return Fit(Result.FITTED, lines, 0, 1f)
        if (speech == null) return Fit(Result.UNCHECKED, lines, 0, 0f)
        val base = score(lines, speech)
        var best = 0L
        var bestScore = base
        var s = -SEARCH_MS
        while (s <= SEARCH_MS) {
            val sc = score(lines, speech, s)
            // Ties go to the smaller move.
            if (sc > bestScore + 0.001f || (kotlin.math.abs(sc - bestScore) <= 0.001f && kotlin.math.abs(s) < kotlin.math.abs(best))) { bestScore = sc; best = s }
            s += FRAME_MS
        }
        return when {
            base >= GOOD && bestScore - base < BETTER_BY -> Fit(Result.FITTED, lines, 0, base)
            bestScore >= GOOD && bestScore - base >= BETTER_BY -> {
                val moved = nudge(shift(lines, best, durMs), speech, durMs)
                Fit(Result.MOVED, moved, best, score(moved, speech))
            }
            bestScore < POOR_BELOW -> Fit(Result.POOR, lines, 0, base)
            else -> Fit(Result.FITTED, lines, 0, base)
        }
    }

    private fun shift(lines: List<CaptionLine>, by: Long, durMs: Long) = lines.map { l ->
        val a = (l.startMs + by).coerceIn(0, durMs)
        l.copy(startMs = a, endMs = (l.endMs + by).coerceIn(a + 1, maxOf(a + 1, durMs)))
    }

    /** Each line a little earlier or later when that clearly fits better, never past its neighbours. */
    private fun nudge(lines: List<CaptionLine>, speech: BooleanArray, durMs: Long): List<CaptionLine> {
        val out = lines.toMutableList()
        for (i in out.indices) {
            val l = out[i]
            val lo = if (i > 0) out[i - 1].endMs else 0L
            val hi = if (i < out.lastIndex) out[i + 1].startMs else durMs
            val now = score(listOf(l), speech)
            var best = 0L
            var bestScore = now
            var s = -LINE_NUDGE_MS
            while (s <= LINE_NUDGE_MS) {
                if (l.startMs + s >= lo && l.endMs + s <= hi) {
                    val sc = score(listOf(l), speech, s)
                    if (sc > bestScore + 0.2f) { bestScore = sc; best = s }
                }
                s += FRAME_MS
            }
            if (best != 0L) out[i] = l.copy(startMs = l.startMs + best, endMs = l.endMs + best)
        }
        return out
    }
}
