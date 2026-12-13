package com.ridetrack.app.studio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A complex FFT of any size made of 2s, 3s and 5s (the noise model's 960 = 2⁶·3·5, Fix a sound's
 * 2048), mixed-radix Cooley–Tukey. Not thread-safe (scratch arrays are reused). Pure, unit-tested.
 */
class Fft(val n: Int) {
    private val factors: IntArray
    private val cosT = DoubleArray(n) { cos(-2 * PI * it / n) }
    private val sinT = DoubleArray(n) { sin(-2 * PI * it / n) }
    private val tr = DoubleArray(n)
    private val ti = DoubleArray(n)

    init {
        val f = ArrayList<Int>()
        var m = n
        for (p in intArrayOf(4, 2, 3, 5)) while (m % p == 0) { f += p; m /= p }
        require(m == 1 && n > 0) { "FFT size $n must be made of 2s, 3s and 5s" }
        factors = f.toIntArray()
    }

    /** In place: [re], [im] (length [n]) to their transform; [inverse] without the 1/n. */
    fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean = false) {
        rec(re, im, 0, 1, tr, ti, 0, n, 0, if (inverse) -1 else 1)
        System.arraycopy(tr, 0, re, 0, n)
        System.arraycopy(ti, 0, im, 0, n)
    }

    /** x[inOff + k·stride], k < len, transformed into out[outOff..outOff+len). */
    private fun rec(xr: DoubleArray, xi: DoubleArray, inOff: Int, stride: Int, or: DoubleArray, oi: DoubleArray, outOff: Int, len: Int, fi: Int, sign: Int) {
        if (len == 1) { or[outOff] = xr[inOff]; oi[outOff] = xi[inOff]; return }
        val p = factors[fi]
        val m = len / p
        // Each of the p interleaved sub-sequences, transformed into its block.
        for (q in 0 until p) rec(xr, xi, inOff + q * stride, stride * p, or, oi, outOff + q * m, m, fi + 1, sign)
        // Butterflies of radix p across the blocks.
        val step = n / len
        val br = DoubleArray(p)
        val bi = DoubleArray(p)
        for (k in 0 until m) {
            for (q in 0 until p) {
                val idx = (q * k * step) % n
                val c = cosT[idx]; val s = sinT[idx] * sign
                val ar = or[outOff + q * m + k]; val ai = oi[outOff + q * m + k]
                br[q] = ar * c - ai * s; bi[q] = ar * s + ai * c
            }
            for (r in 0 until p) {
                var sr = 0.0; var si = 0.0
                for (q in 0 until p) {
                    val idx = ((q * r * m) % len) * step
                    val c = cosT[idx]; val s = sinT[idx] * sign
                    sr += br[q] * c - bi[q] * s; si += br[q] * s + bi[q] * c
                }
                or[outOff + r * m + k] = sr; oi[outOff + r * m + k] = si
            }
        }
    }
}
