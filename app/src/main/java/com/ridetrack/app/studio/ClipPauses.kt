package com.ridetrack.app.studio

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import java.io.File
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Where a clip's sound really pauses, so a cut lands between words, not in one. Captions are
 * timed by the line and can be off by half a second; the sound itself says where the gaps are.
 * Worked out once per clip on the phone and kept beside it (`<clip>.pauses.json`).
 */
object ClipPauses {
    /** One loudness reading every this many ms. */
    const val FRAME_MS = 20L
    /** A pause is at least this long. */
    const val MIN_PAUSE_MS = 120L
    /** How far a cut may move to reach a pause: outward (keeping more) up to here… */
    const val REACH_OUT_MS = 700L
    /** …inward (keeping less) only this little, so a word is never lost. */
    const val REACH_IN_MS = 150L

    fun file(clip: File) = File(clip.parentFile, clip.nameWithoutExtension + ".pauses.json")

    fun cached(clip: File): List<Long>? = runCatching {
        file(clip).takeIf { it.isFile }?.let { f -> JSONArray(f.readText()).let { a -> (0 until a.length()).map { a.getLong(it) } } }
    }.getOrNull()

    /** Reads [clip]'s sound and keeps its pauses; null when it has no readable sound. */
    fun make(context: Context, clip: File, durationMs: Long): List<Long>? {
        cached(clip)?.let { return it }
        val (pcm, rate) = PreparedSound.decode(context, Uri.fromFile(clip), 0, durationMs) ?: return null
        val p = pausesOf(envelope(pcm, rate))
        runCatching { file(clip).writeAtomically(JSONArray(p).toString()) }
        return p
    }

    /** Loudness (dBFS) every [FRAME_MS]. */
    fun envelope(pcm: FloatArray, rate: Int): FloatArray {
        val n = (rate * FRAME_MS / 1000).toInt().coerceAtLeast(1)
        return FloatArray(pcm.size / n) { i ->
            var s = 0.0
            for (k in i * n until (i + 1) * n) s += pcm[k].toDouble() * pcm[k]
            val rms = sqrt(s / n)
            if (rms <= 1e-5) -100f else (20 * log10(rms)).toFloat()
        }
    }

    /**
     * The middles of the quiet stretches (ms): at least [MIN_PAUSE_MS] well under the clip's
     * loud parts. "Quiet" is relative: riding, the background is never silent.
     */
    fun pausesOf(env: FloatArray): List<Long> {
        if (env.size < 10) return emptyList()
        val sorted = env.sorted()
        val floor = sorted[sorted.size / 10]
        val loud = sorted[sorted.size * 9 / 10]
        val bar = floor + maxOf(4f, (loud - floor) * 0.3f)
        val out = ArrayList<Long>()
        var start = -1
        for (i in 0..env.size) {
            val quiet = i < env.size && env[i] <= bar
            if (quiet && start < 0) start = i
            if (!quiet && start >= 0) {
                if ((i - start) * FRAME_MS >= MIN_PAUSE_MS) out += (start + i) * FRAME_MS / 2
                start = -1
            }
        }
        return out
    }

    /**
     * A shot's start moved onto the nearest pause before it (or just after), or left where it is
     * when none is near.
     */
    fun snapStart(ms: Long, pauses: List<Long>): Long =
        pauses.filter { it in (ms - REACH_OUT_MS)..(ms + REACH_IN_MS) }.minByOrNull { if (it <= ms) ms - it else (it - ms) * 3 } ?: ms

    /** A shot's end moved onto the nearest pause after it (or just before). */
    fun snapEnd(ms: Long, pauses: List<Long>): Long =
        pauses.filter { it in (ms - REACH_IN_MS)..(ms + REACH_OUT_MS) }.minByOrNull { if (it >= ms) it - ms else (ms - it) * 3 } ?: ms

    /** Whether [ms] is inside a word (no pause within [nearMs]). */
    fun midWord(ms: Long, pauses: List<Long>, nearMs: Long = 200): Boolean = pauses.none { abs(it - ms) <= nearMs }
}
