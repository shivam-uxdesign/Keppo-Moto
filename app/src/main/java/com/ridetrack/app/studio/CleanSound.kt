package com.ridetrack.app.studio

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Audio FX › Clean: one switch per mic (30 Dec 2026). Measured on the 29 Dec ride:
 * - The helmet mic: a low cut at 90 Hz, then the voice model, with 3% (−30 dB) of the rest kept;
 *   [CleanStrength] mixes it with the low-cut sound, so Normal keeps the rest at about −18 dB
 *   (the old fixed recipe kept a tenth, −20 dB: DNSMOS 1.75 → 2.41 overall, voice 2.76 → 3.14).
 *   The model's output lines up with its input to the sample (checked on the 30 Dec ride), so
 *   mixing them doesn't comb. A pop tamer before the model was tried: thumps at stops 2.28% → 2.18%
 *   of talk once the low cut is in, so it was left out.
 * - The engine mic: a low cut at 40 Hz (wind rumble, 2–7 dB less), then the rider's voice taken
 *   out (1–6 dB less while talking, the engine 0.2–1 dB).
 * Using the engine mic to clean the helmet mic was measured and dropped: the two mics share
 * almost nothing (coherence 0.2–0.4 below 400 Hz, about 0 above), so it could take off 2 dB at most.
 * Short wireless dropouts (the mic's digital silence) are filled first. Pure.
 * Since 31 Dec (recipe clean-v3) flat tops are repaired first and each mic gets its finish:
 * [CrispVoice] on the helmet mic, [PureEngine] on the engine mic (see [RideSound]).
 */
object CleanSound {
    const val VOICE_LOW_CUT_HZ = 90.0
    const val VOICE_BACKGROUND = 0.03f
    /** Low enough to keep the single cylinder's firing note (rpm/120: about 12 Hz at idle is felt, 25 Hz and up heard). */
    const val ENGINE_LOW_CUT_HZ = 25.0

    /** [x] through a 4th-order high-pass at [hz] (two Butterworth stages). */
    fun lowCut(x: FloatArray, rate: Int, hz: Double): FloatArray {
        val a = Biquad.highPass(rate, hz, 0.5412)
        val b = Biquad.highPass(rate, hz, 1.3066)
        return FloatArray(x.size) { b.process(a.process(x[it].toDouble())).toFloat() }
    }

    /** The helmet mic cleaned: the voice model's [voice] of [cut], with [VOICE_BACKGROUND] of the rest. */
    fun voiceMix(cut: FloatArray, voice: FloatArray): FloatArray =
        FloatArray(cut.size) { voice[it] + (cut[it] - voice[it]) * VOICE_BACKGROUND }

    /** The engine mic cleaned: [cut] with the voice model's [voice] of it taken out. */
    fun engineMix(cut: FloatArray, voice: FloatArray): FloatArray =
        FloatArray(cut.size) { cut[it] - voice[it] }
}

/**
 * How strongly Clean works on the voice: how much of the rest (wind, engine) stays under it.
 * [amount] is the mix of the cleaned sound over the low-cut one ([SoundFx.clean]).
 */
enum class CleanStrength(val label: String, val restDb: Int, val amount: Float) {
    LIGHT("Light", -10, 0.70f),
    NORMAL("Normal", -18, 0.90f),
    STRONG("Strong", -30, 1f);

    companion object {
        /** The strength nearest [amount]. */
        fun of(amount: Float): CleanStrength = entries.minBy { kotlin.math.abs(it.amount - amount) }
    }
}

/**
 * Wireless dropouts (DJI Mic Mini, 29 Dec: 35–450 ms of exact silence at speed) filled from
 * the sound either side: the stretch before mirrored forward and the stretch after mirrored back,
 * crossfaded across the gap, so it plays as a smooth blip instead of a cut. It can't bring back
 * a lost word. Only digital silence between sound counts. Pure.
 */
object GapRepair {
    /** Below this (about −80 dBFS) is the mic's digital silence. */
    private const val SILENT = 1e-4f
    const val MIN_MS = 10
    const val MAX_MS = 600

    /** [x] with its dropouts filled, and how many there were. */
    fun fill(x: FloatArray, rate: Int): Pair<FloatArray, Int> {
        val out = x.copyOf()
        val minLen = rate * MIN_MS / 1000
        val maxLen = rate * MAX_MS / 1000
        var count = 0
        var i = 0
        while (i < x.size) {
            if (abs(x[i]) >= SILENT) { i++; continue }
            var j = i
            while (j < x.size && abs(x[j]) < SILENT) j++
            val len = j - i
            // Sound on both sides, and a dropout's length (not a quiet start or a muted mic).
            if (i > 0 && j < x.size && len in minLen..maxLen && i >= len && j + len <= x.size) {
                for (k in 0 until len) {
                    val t = (k + 0.5f) / len
                    // Mirrored at each edge, so the filled sound meets the real sound without a step.
                    val before = x[i - 1 - k] // what came just before, reflected forward
                    val after = x[j + len - 1 - k] // what comes just after, reflected back
                    out[i + k] = before * (1 - t) + after * t
                }
                count++
            }
            i = j
        }
        return out to count
    }
}

/**
 * Where the lossless copy (both mics as recorded, `sound/<wall ms>.flac`) lines up with a
 * decoded track: the offset (samples into [signal]) that matches [template] best, found coarsely
 * at a twelfth of the rate and then to the sample. Null when nothing matches well. Pure.
 */
object LosslessMatch {
    private const val STEP = 12
    /** How alike (0..1, after the low-pass) the two must be to count as the same sound. */
    const val MIN_LIKENESS = 0.8

    fun offset(template: FloatArray, signal: FloatArray): Int? {
        if (template.size < STEP * 64 || signal.size < template.size) return null
        val t = down(template)
        val s = down(signal)
        val coarse = best(t, s) ?: return null
        // To the sample, around the coarse match.
        var bestAt = -1
        var bestScore = -1.0
        val from = (coarse * STEP - 2 * STEP).coerceAtLeast(0)
        val to = (coarse * STEP + 2 * STEP).coerceAtMost(signal.size - template.size)
        for (o in from..to) {
            val sc = likeness(template, signal, o)
            if (sc > bestScore) { bestScore = sc; bestAt = o }
        }
        return bestAt.takeIf { bestScore >= MIN_LIKENESS }
    }

    /** Normalised correlation of [a] with [b] from [at]. */
    fun likeness(a: FloatArray, b: FloatArray, at: Int): Double {
        var ab = 0.0; var aa = 0.0; var bb = 0.0
        for (k in a.indices) { val x = a[k].toDouble(); val y = b[at + k].toDouble(); ab += x * y; aa += x * x; bb += y * y }
        return if (aa <= 0 || bb <= 0) 0.0 else ab / sqrt(aa * bb)
    }

    /** A twelfth of the samples, each the mean of its twelve (a rough low-pass). */
    private fun down(x: FloatArray): FloatArray = FloatArray(x.size / STEP) { k ->
        var s = 0f
        for (i in k * STEP until k * STEP + STEP) s += x[i]
        s / STEP
    }

    /** The best offset of [t] in [s] by FFT correlation, normalised by [s]'s local energy. */
    private fun best(t: FloatArray, s: FloatArray): Int? {
        var n = 1
        while (n < s.size + t.size) n *= 2
        val fft = Fft(n)
        val sr = DoubleArray(n) { if (it < s.size) s[it].toDouble() else 0.0 }; val si = DoubleArray(n)
        val tr = DoubleArray(n) { if (it < t.size) t[it].toDouble() else 0.0 }; val ti = DoubleArray(n)
        fft.transform(sr, si); fft.transform(tr, ti)
        // S · conj(T), back: the correlation at each lag.
        for (k in 0 until n) {
            val r = sr[k] * tr[k] + si[k] * ti[k]
            val i = si[k] * tr[k] - sr[k] * ti[k]
            sr[k] = r; si[k] = i
        }
        fft.transform(sr, si, inverse = true)
        val tt = t.sumOf { it.toDouble() * it }
        if (tt <= 0) return null
        // Running energy of s over the template's length.
        var e = 0.0
        for (k in 0 until t.size) e += s[k].toDouble() * s[k]
        var bestAt = -1
        var bestScore = -1.0
        for (o in 0..s.size - t.size) {
            if (o > 0) { val a = s[o - 1].toDouble(); val b = s[o + t.size - 1].toDouble(); e += b * b - a * a }
            if (e <= 1e-12) continue
            val sc = sr[o] / n / sqrt(tt * e)
            if (sc > bestScore) { bestScore = sc; bestAt = o }
        }
        return bestAt.takeIf { bestScore >= MIN_LIKENESS * 0.9 }
    }
}
