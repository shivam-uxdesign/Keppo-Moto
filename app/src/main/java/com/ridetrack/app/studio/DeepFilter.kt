package com.ridetrack.app.studio

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Voice ↔ Background's voice: DeepFilterNet3 (MIT/Apache-2.0, Schröter et al.) on mono 48 kHz
 * sound. This is everything around the network (its STFT, features, ERB mask, deep filter and
 * synthesis, to the export's contract); the network itself is [Model] (onnxruntime on the phone).
 * Long sounds go through in pieces with a second's run-in each, so memory stays small. Pure.
 */
class DeepFilter(private val aux: Aux, private val model: Model) {
    /** The network: features for [frames] frames in, (ERB mask [frames×32], deep-filter coefficients [5×frames×96×2]) out. */
    fun interface Model {
        fun run(featErb: FloatArray, featSpec: FloatArray, frames: Int): Pair<FloatArray, FloatArray>
    }

    /** The fixed tables shipped with the model: forward ERB [481×32], inverse ERB [32×481], window [960]. */
    class Aux(val fwd: FloatArray, val inv: FloatArray, val window: FloatArray) {
        companion object {
            fun read(bytes: ByteArray): Aux {
                val b = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                val fwd = FloatArray(BINS * ERB).also { b.get(it) }
                val inv = FloatArray(ERB * BINS).also { b.get(it) }
                val win = FloatArray(N).also { b.get(it) }
                return Aux(fwd, inv, win)
            }
        }
    }

    /** The voice in [x] (mono, 48 kHz), the same length; [progress] 0..1 as it goes. */
    fun voice(x: FloatArray, progress: (Float) -> Unit = {}): FloatArray {
        if (x.isEmpty()) return x
        val n = x.size
        val frames = (n + N) / HOP
        val fft = Fft(N)
        val re = Array(frames) { DoubleArray(BINS) }
        val im = Array(frames) { DoubleArray(BINS) }
        val br = DoubleArray(N); val bi = DoubleArray(N)
        val wnorm = 1.0 / (N.toDouble() * N / (2 * HOP))
        // Analysis: the last hop and this one, windowed.
        for (t in 0 until frames) {
            for (k in 0 until N) {
                val i = t * HOP - HOP + k
                br[k] = (if (i in 0 until n) x[i] else 0f) * aux.window[k].toDouble(); bi[k] = 0.0
            }
            fft.transform(br, bi)
            for (b in 0 until BINS) { re[t][b] = br[b] * wnorm; im[t][b] = bi[b] * wnorm }
        }
        // Features, with their running normalisation over the whole sound.
        val featErb = FloatArray(frames * ERB)
        val featSpec = FloatArray(2 * frames * DF)
        val erbState = DoubleArray(ERB) { -60.0 - 30.0 * it / (ERB - 1) }
        val unitState = DoubleArray(DF) { 0.001 - 0.0009 * it / (DF - 1) }
        for (t in 0 until frames) {
            for (e in 0 until ERB) {
                var s = 0.0
                for (b in 0 until BINS) { val w = aux.fwd[b * ERB + e]; if (w != 0f) s += (re[t][b] * re[t][b] + im[t][b] * im[t][b]) * w }
                val v = 10 * log10(s + 1e-10)
                erbState[e] = v * (1 - ALPHA) + erbState[e] * ALPHA
                featErb[t * ERB + e] = ((v - erbState[e]) / 40).toFloat()
            }
            for (b in 0 until DF) {
                val m = sqrt(re[t][b] * re[t][b] + im[t][b] * im[t][b])
                unitState[b] = m * (1 - ALPHA) + unitState[b] * ALPHA
                val d = sqrt(unitState[b])
                featSpec[t * DF + b] = (re[t][b] / d).toFloat()
                featSpec[frames * DF + t * DF + b] = (im[t][b] / d).toFloat()
            }
        }
        // The network, in pieces.
        val mask = FloatArray(frames * ERB)
        val coefs = FloatArray(ORDER * frames * DF * 2)
        var start = 0
        while (start < frames) {
            val from = (start - RUN_IN).coerceAtLeast(0)
            val to = (start + PIECE).coerceAtMost(frames)
            val len = to - from
            val fe = FloatArray(len * ERB) { featErb[from * ERB + it] }
            val fs = FloatArray(2 * len * DF) { k -> val c = k / (len * DF); val r = k % (len * DF); featSpec[c * frames * DF + from * DF + r] }
            val (m, c) = model.run(fe, fs, len)
            for (t in start until to) {
                val lt = t - from
                System.arraycopy(m, lt * ERB, mask, t * ERB, ERB)
                for (o in 0 until ORDER) System.arraycopy(c, ((o * len + lt) * DF) * 2, coefs, ((o * frames + t) * DF) * 2, DF * 2)
            }
            start = to
            progress(start.toFloat() / frames)
        }
        // The mask on every pitch, then the deep filter on the lowest 96 (from the untouched spectrum), and synthesis.
        val out = DoubleArray((frames + 1) * HOP)
        val mem = DoubleArray(HOP)
        for (t in 0 until frames) {
            for (b in 0 until BINS) {
                var g = 0.0
                for (e in 0 until ERB) { val w = aux.inv[e * BINS + b]; if (w != 0f) g += mask[t * ERB + e] * w }
                br[b] = re[t][b] * g; bi[b] = im[t][b] * g
            }
            for (b in 0 until DF) {
                var sr = 0.0; var si = 0.0
                for (o in 0 until ORDER) {
                    val src = t - LOOKAHEAD + o
                    if (src < 0 || src >= frames) continue
                    val k = ((o * frames + t) * DF + b) * 2
                    val cr = coefs[k].toDouble(); val ci = coefs[k + 1].toDouble()
                    sr += cr * re[src][b] - ci * im[src][b]; si += cr * im[src][b] + ci * re[src][b]
                }
                br[b] = sr; bi[b] = si
            }
            for (b in 1 until N / 2) { br[N - b] = br[b]; bi[N - b] = -bi[b] }
            bi[0] = 0.0; bi[N / 2] = 0.0
            fft.transform(br, bi, inverse = true)
            for (k in 0 until HOP) out[t * HOP + k] = br[k] * aux.window[k] + mem[k]
            for (k in 0 until HOP) mem[k] = br[HOP + k] * aux.window[HOP + k]
        }
        // Synthesis lags one hop behind.
        return FloatArray(n) { (out.getOrElse(it + HOP) { 0.0 }).toFloat() }
    }

    companion object {
        const val RATE = 48_000
        const val N = 960
        const val HOP = 480
        const val BINS = 481
        const val ERB = 32
        const val DF = 96
        const val ORDER = 5
        const val LOOKAHEAD = 2
        const val ALPHA = 0.99
        /** Frames per piece (10 s) and the run-in before each (1 s), so the network's memory settles. */
        const val PIECE = 1_000
        const val RUN_IN = 100
    }
}
