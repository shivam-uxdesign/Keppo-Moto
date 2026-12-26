package com.ridetrack.telemetry.moments

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Streaming sample-rate change (windowed sinc, 32 taps), for handing the voice checks the 44.1 kHz
 * sound they were tuned and trained on while the recording itself stays at the mic's own rate
 * (48 kHz, 27 Dec 2026). Same rate in and out: samples pass through untouched. Not thread-safe.
 */
class RateChange(private val from: Int, private val to: Int) {
    private val same = from == to
    private val step = from.toDouble() / to
    /** Cut-off as a share of the input's Nyquist: just under the lower of the two rates. */
    private val cut = 0.95 * minOf(1.0, to.toDouble() / from)
    private val hist = DoubleArray(TAPS + 2048 * 4)
    private var have = 0
    /** Where the next output falls, in input samples from hist[0]. */
    private var pos = (TAPS / 2).toDouble()
    private val table = Array(PHASES + 1) { p ->
        val frac = p.toDouble() / PHASES
        DoubleArray(TAPS) { k ->
            val x = k - (TAPS / 2 - 1) - frac
            val sinc = if (x == 0.0) 1.0 else sin(PI * cut * x) / (PI * cut * x)
            val w = 0.5 + 0.5 * cos(PI * x / (TAPS / 2 + 1))
            cut * sinc * w
        }
    }

    /** Converts [n] samples of [input]; returns the samples at the new rate. */
    fun push(input: ShortArray, n: Int): ShortArray {
        if (same) return input.copyOf(n)
        val out = ShortArray(((have + n - pos) / step).toInt().coerceAtLeast(0) + 2)
        var o = 0
        var i = 0
        while (i < n) {
            val take = minOf(n - i, hist.size - have)
            for (j in 0 until take) hist[have + j] = input[i + j].toDouble()
            have += take
            i += take
            while (pos + TAPS / 2 + 1 < have) {
                val base = floor(pos).toInt()
                val t = table[((pos - base) * PHASES).toInt()]
                var s = 0.0
                val start = base - (TAPS / 2 - 1)
                for (k in 0 until TAPS) s += hist[start + k] * t[k]
                out[o++] = s.coerceIn(-32768.0, 32767.0).toInt().toShort()
                pos += step
            }
            carry(floor(pos).toInt())
        }
        return out.copyOf(o)
    }

    /** Keeps only what the next outputs still need. */
    private fun carry(base: Int) {
        val drop = base - TAPS
        if (drop <= 0) return
        System.arraycopy(hist, drop, hist, 0, have - drop)
        have -= drop
        pos -= drop
    }

    private companion object {
        const val TAPS = 32
        const val PHASES = 512
    }
}

/** Cuts a stream into fixed chunks (the voice checks' 2048 samples). Not thread-safe. */
class Rechunk(private val size: Int) {
    private val buf = ShortArray(size * 4)
    private var have = 0

    /** Adds [x]; [onChunk] gets each full chunk (a fresh array) and how many samples are left over after it. */
    fun push(x: ShortArray, onChunk: (ShortArray, Int) -> Unit) {
        var i = 0
        while (i < x.size) {
            val take = minOf(x.size - i, buf.size - have)
            System.arraycopy(x, i, buf, have, take)
            have += take
            i += take
            while (have >= size) {
                val c = buf.copyOf(size)
                System.arraycopy(buf, size, buf, 0, have - size)
                have -= size
                onChunk(c, have + (x.size - i))
            }
        }
    }
}
