package com.ridetrack.telemetry.moments

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The rider's voice model (21 Dec 2026): is the rider talking, from the helmet mic alone. The
 * engine mic plays no part (the rider's rule: each mic triggers on its own).
 *
 * Per chunk of the helmet mic it gathers: the sound's shape (bands, flatness, a voice's pitch,
 * syllable rhythm) and how it ran over the last 1.5 s; a pretrained sound model's 521 scores
 * (YAMNet, run on the last second every quarter second, and their mean over the last second);
 * the shape of the voice (MFCCs over the last second); the general voice detector; the speed.
 * [VoiceTrees] (gradient-boosted trees, trained on the rider's marked 16 Dec ride) turns them
 * into how sure it is the rider is talking.
 *
 * Replayed on 16 Dec audio it wasn't trained on: 131–134 of 139 marked talks caught (the old
 * gate: 123), 11–12 starts with no talk (old: 68).
 *
 * Must match the reference it was trained with (tools/voice-model/cref.py, Combined). Not thread-safe.
 */
class VoiceModel(
    /** YAMNet: 15 600 samples at 16 kHz in, 521 scores out; null when it can't run. */
    private val yamnet: (FloatArray) -> FloatArray?,
) {
    private val helmet = DoubleArray(N)
    private val speechHist = ArrayDeque<Double>()
    private val relHist = ArrayDeque<Double>()
    private val harmHist = ArrayDeque<Double>()
    private val re = DoubleArray(N)
    private val im = DoubleArray(N)
    private val re2 = DoubleArray(2 * N)
    private val im2 = DoubleArray(2 * N)

    // 44.1 kHz → 16 kHz, as VoiceWindows.
    private val lp = Biquad(SAMPLE_RATE, 7_000.0)
    private val step = SAMPLE_RATE.toDouble() / RATE
    private var pos = 0.0
    private var prev = 0.0

    private val r16 = DoubleArray(YAM_IN)
    private var r16Count = 0
    private var r16Head = 0
    private var since = 0
    private var scores = DoubleArray(YAM_OUT)

    private val mbuf = DoubleArray(MF_N)
    private var mHead = 0
    private var mFilled = 0
    private var mCount = 0
    private val mfccs = ArrayDeque<DoubleArray>()
    private val mre = DoubleArray(MF_N)
    private val mim = DoubleArray(MF_N)

    private val hands = ArrayDeque<DoubleArray>()
    private val scoreHist = ArrayDeque<DoubleArray>()

    /** How long the last YAMNet run took (ms), for the log. */
    var lastYamnetMillis: Long = 0
        private set

    /** One chunk of the helmet mic ([n] samples, 16-bit); [voiceProb]: the general detector's reading; [speedKmh]: null = stopped. The model's inputs. */
    fun step(voice: ShortArray, n: Int, voiceProb: Float, speedKmh: Float?): DoubleArray {
        val k = minOf(n, voice.size)
        val kk = minOf(k, N)
        if (kk < N) System.arraycopy(helmet, kk, helmet, 0, N - kk)
        for (i in 0 until kk) helmet[N - kk + i] = voice[k - kk + i] / 32768.0
        val hv = hand(voiceProb.toDouble(), (speedKmh ?: 0f).toDouble())
        for (i in 0 until k) {
            val x = lp.step(voice[i] / 32768.0)
            while (pos <= 1.0) {
                on16k(prev + (x - prev) * pos)
                pos += step
            }
            pos -= 1.0
            prev = x
        }
        push(hands, hv, 33)
        push(scoreHist, scores, 22)
        val out = DoubleArray(INPUTS)
        var o = 0
        hv.copyInto(out, o); o += HAND
        for (j in 0 until HAND) out[o + j] = hands.sumOf { it[j] } / hands.size
        o += HAND
        for (j in 0 until HAND) out[o + j] = hands.maxOf { it[j] }
        o += HAND
        for (j in 0 until HAND) out[o + j] = hands.minOf { it[j] }
        o += HAND
        scores.copyInto(out, o); o += YAM_OUT
        for (j in 0 until YAM_OUT) { var s = 0.0; for (h in scoreHist) s += h[j]; out[o + j] = s / scoreHist.size }
        o += YAM_OUT
        if (mfccs.isEmpty()) {
            o += 2 * MFCC
        } else {
            for (j in 0 until MFCC) {
                var s = 0.0
                for (m in mfccs) s += m[j]
                val mean = s / mfccs.size
                var v = 0.0
                for (m in mfccs) v += (m[j] - mean) * (m[j] - mean)
                out[o + j] = mean
                out[o + MFCC + j] = sqrt(v / mfccs.size)
            }
            o += 2 * MFCC
        }
        return out
    }

    private fun on16k(v: Double) {
        r16[r16Head] = v
        r16Head = (r16Head + 1) % YAM_IN
        if (r16Count < YAM_IN) r16Count++
        since++
        if (r16Count == YAM_IN && since >= YAM_HOP) {
            val x = FloatArray(YAM_IN) { r16[(r16Head + it) % YAM_IN].toFloat() }
            val t0 = System.nanoTime()
            yamnet(x)?.takeIf { it.size >= YAM_OUT }?.let { s -> scores = DoubleArray(YAM_OUT) { s[it].toDouble() } }
            lastYamnetMillis = (System.nanoTime() - t0) / 1_000_000
            since = 0
        }
        mbuf[mHead] = v
        mHead = (mHead + 1) % MF_N
        if (mFilled < MF_N) mFilled++
        mCount++
        if (mFilled == MF_N && mCount >= MF_HOP) {
            for (i in 0 until MF_N) { mre[i] = mbuf[(mHead + i) % MF_N] * MF_WIN[i]; mim[i] = 0.0 }
            fft(mre, mim, false)
            val p = DoubleArray(MF_N / 2 + 1) { mre[it] * mre[it] + mim[it] * mim[it] }
            val logMel = DoubleArray(MELS) { m ->
                var s = 0.0
                for (b in 0..MF_N / 2) s += FB[m * (MF_N / 2 + 1) + b] * p[b]
                ln(s + 1e-10)
            }
            push(mfccs, DoubleArray(MFCC) { c -> var s = 0.0; for (m in 0 until MELS) s += DCT[c * MELS + m] * logMel[m]; s }, 62)
            mCount = 0
        }
    }

    private fun hand(voice: Double, speed: Double): DoubleArray {
        for (i in 0 until N) { re[i] = helmet[i] * WINDOW[i]; im[i] = 0.0 }
        fft(re, im, false)
        val a = DoubleArray(N / 2 + 1) { re[it] * re[it] + im[it] * im[it] }
        val hb = DoubleArray(4) { db(bandSum(a, it)) }
        val speech = db(bandSum(a, 1) + bandSum(a, 2))
        var logSum = 0.0
        var sum = 0.0
        for (k in SPEECH_LO until SPEECH_HI) { val v = a[k] + 1e-12; logSum += ln(v); sum += v }
        val count = SPEECH_HI - SPEECH_LO
        val flat = exp(logSum / count) / (sum / count)
        val ha = harmonicity()
        push(speechHist, speech, 108)
        val rel = speech - percentile20(speechHist)
        push(relHist, rel, 11)
        push(harmHist, ha, 22)
        val hbMax = hb.max()
        val relMean = relHist.average()
        val relStd = sqrt(relHist.sumOf { (it - relMean) * (it - relMean) } / relHist.size)
        val last11 = harmHist.toList().takeLast(11)
        return doubleArrayOf(
            hb[0] - hbMax, hb[1] - hbMax, hb[2] - hbMax, hb[3] - hbMax,
            hb[1] - hb[0], hb[2] - hb[0], hb[3] - hb[0],
            rel, flat, ha, relMean, relStd, last11.average(),
            harmHist.count { it > 0.5 }.toDouble() / harmHist.size, voice, speed / 100,
        )
    }

    private fun bandSum(p: DoubleArray, band: Int): Double {
        var s = 0.0
        for (k in BAND_LO[band] until BAND_HI[band]) s += p[k]
        return s
    }

    /** How strongly the 80–1000 Hz sound repeats at a voice's pitch (75–400 Hz). */
    private fun harmonicity(): Double {
        for (i in 0 until N) { re[i] = helmet[i]; im[i] = 0.0 }
        fft(re, im, false)
        for (k in 0 until N) {
            val f = minOf(k, N - k) * SAMPLE_RATE.toDouble() / N
            if (f < 80.0 || f > 1000.0) { re[k] = 0.0; im[k] = 0.0 }
        }
        fft(re, im, true)
        var mean = 0.0
        for (i in 0 until N) mean += re[i]
        mean /= N
        for (i in 0 until 2 * N) { re2[i] = if (i < N) re[i] - mean else 0.0; im2[i] = 0.0 }
        fft(re2, im2, false)
        for (i in 0 until 2 * N) { re2[i] = re2[i] * re2[i] + im2[i] * im2[i]; im2[i] = 0.0 }
        fft(re2, im2, true)
        val ac0 = re2[0]
        if (ac0 <= 1e-9) return 0.0
        var best = Double.NEGATIVE_INFINITY
        for (k in LAG_LO until LAG_HI) best = maxOf(best, re2[k] / ac0)
        return best
    }

    private class Biquad(fs: Int, f: Double) {
        private val b0: Double; private val b1: Double; private val b2: Double
        private val a1: Double; private val a2: Double
        private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
        init {
            val w = 2 * PI * f / fs
            val c = cos(w)
            val alpha = sin(w) / (2 / sqrt(2.0))
            val a0 = 1 + alpha
            b0 = (1 - c) / 2 / a0; b1 = (1 - c) / a0; b2 = (1 - c) / 2 / a0; a1 = -2 * c / a0; a2 = (1 - alpha) / a0
        }
        fun step(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            return y
        }
    }

    companion object {
        const val N = 2048
        const val SAMPLE_RATE = 44_100
        const val RATE = 16_000
        const val YAM_IN = 15_600
        const val YAM_HOP = 3_840
        const val YAM_OUT = 521
        private const val HAND = 16
        private const val MF_N = 512
        private const val MF_HOP = 256
        private const val MELS = 40
        private const val MFCC = 20
        const val INPUTS = HAND * 4 + YAM_OUT * 2 + MFCC * 2
        /** At or over this a chunk counts as the rider talking. */
        const val TALK_MIN = 0.5
        private const val LAG_LO = SAMPLE_RATE / 400
        private const val LAG_HI = SAMPLE_RATE / 75
        private val WINDOW = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / (N - 1)) }
        private val MF_WIN = DoubleArray(MF_N) { 0.5 - 0.5 * cos(2 * PI * it / (MF_N - 1)) }
        private val BANDS = arrayOf(80.0 to 300.0, 300.0 to 1000.0, 1000.0 to 3000.0, 3000.0 to 8000.0)
        private fun firstBin(hz: Double): Int = (0..N / 2).first { it * SAMPLE_RATE.toDouble() / N >= hz }
        private val BAND_LO = IntArray(4) { firstBin(BANDS[it].first) }
        private val BAND_HI = IntArray(4) { firstBin(BANDS[it].second) }
        private val SPEECH_LO = firstBin(300.0)
        private val SPEECH_HI = firstBin(3000.0)

        private fun mel(f: Double) = 2595 * log10(1 + f / 700)
        private fun imel(m: Double) = 700 * (10.0.pow(m / 2595) - 1)
        /** 40 triangular mel filters over 257 bins (80–7600 Hz), row by row. */
        private val FB: DoubleArray = run {
            val bins = MF_N / 2 + 1
            val lo = mel(80.0); val hi = mel(7600.0)
            val pts = DoubleArray(MELS + 2) { imel(lo + (hi - lo) * it / (MELS + 1)) }
            DoubleArray(MELS * bins) { idx ->
                val m = idx / bins; val b = idx % bins
                val f = b * RATE.toDouble() / MF_N
                val a = pts[m]; val p = pts[m + 1]; val c = pts[m + 2]
                maxOf(0.0, minOf((f - a) / (p - a), (c - f) / (c - p)))
            }
        }
        private val DCT = DoubleArray(MFCC * MELS) { idx -> val k = idx / MELS; val m = idx % MELS; cos(PI / MELS * (m + 0.5) * k) }

        private fun db(x: Double): Double = 10 * log10(x + 1e-12)

        private fun <T> push(q: ArrayDeque<T>, v: T, max: Int) {
            q.addLast(v)
            while (q.size > max) q.removeFirst()
        }

        /** numpy.percentile(a, 20) (linear). */
        fun percentile20(q: Collection<Double>): Double {
            val s = q.sorted()
            val pos = 0.2 * (s.size - 1)
            val lo = floor(pos).toInt()
            val hi = minOf(lo + 1, s.size - 1)
            return s[lo] + (s[hi] - s[lo]) * (pos - lo)
        }

        /** In-place radix-2 FFT; [inverse] divides by the size. */
        fun fft(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                j = j xor bit
                if (i < j) {
                    var t = re[i]; re[i] = re[j]; re[j] = t
                    t = im[i]; im[i] = im[j]; im[j] = t
                }
            }
            var len = 2
            while (len <= n) {
                val ang = 2 * PI / len * (if (inverse) 1 else -1)
                val wr = cos(ang); val wi = sin(ang)
                var i = 0
                while (i < n) {
                    var cr = 1.0; var ci = 0.0
                    for (k in 0 until len / 2) {
                        val ur = re[i + k]; val ui = im[i + k]
                        val vr = re[i + k + len / 2] * cr - im[i + k + len / 2] * ci
                        val vi = re[i + k + len / 2] * ci + im[i + k + len / 2] * cr
                        re[i + k] = ur + vr; im[i + k] = ui + vi
                        re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
                        val ncr = cr * wr - ci * wi
                        ci = cr * wi + ci * wr; cr = ncr
                    }
                    i += len
                }
                len = len shl 1
            }
            if (inverse) for (i in 0 until n) { re[i] /= n; im[i] /= n }
        }
    }
}

/**
 * Gradient-boosted trees (scikit-learn's HistGradientBoostingClassifier, exported): the voice
 * model's last step. Format, little-endian: int trees, double baseline; per tree int nodes; per
 * node int feature, double threshold, int left, int right, byte leaf, byte missingLeft, double value.
 */
class VoiceTrees private constructor(
    private val baseline: Double,
    private val feature: Array<IntArray>,
    private val threshold: Array<DoubleArray>,
    private val left: Array<IntArray>,
    private val right: Array<IntArray>,
    private val leaf: Array<BooleanArray>,
    private val missingLeft: Array<BooleanArray>,
    private val value: Array<DoubleArray>,
) {
    val trees: Int get() = feature.size

    /** How sure the rider is talking (0..1). */
    fun predict(x: DoubleArray): Double {
        var raw = baseline
        for (t in feature.indices) {
            var n = 0
            while (!leaf[t][n]) {
                val v = x[feature[t][n]]
                n = if (v.isNaN()) (if (missingLeft[t][n]) left[t][n] else right[t][n]) else if (v <= threshold[t][n]) left[t][n] else right[t][n]
            }
            raw += value[t][n]
        }
        return 1 / (1 + exp(-raw))
    }

    companion object {
        fun read(bytes: ByteArray): VoiceTrees {
            val b = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val count = b.int
            val baseline = b.double
            val f = arrayOfNulls<IntArray>(count); val th = arrayOfNulls<DoubleArray>(count)
            val l = arrayOfNulls<IntArray>(count); val r = arrayOfNulls<IntArray>(count)
            val lf = arrayOfNulls<BooleanArray>(count); val ml = arrayOfNulls<BooleanArray>(count); val v = arrayOfNulls<DoubleArray>(count)
            for (t in 0 until count) {
                val n = b.int
                f[t] = IntArray(n); th[t] = DoubleArray(n); l[t] = IntArray(n); r[t] = IntArray(n)
                lf[t] = BooleanArray(n); ml[t] = BooleanArray(n); v[t] = DoubleArray(n)
                for (i in 0 until n) {
                    f[t]!![i] = b.int; th[t]!![i] = b.double; l[t]!![i] = b.int; r[t]!![i] = b.int
                    lf[t]!![i] = b.get().toInt() != 0; ml[t]!![i] = b.get().toInt() != 0; v[t]!![i] = b.double
                }
            }
            @Suppress("UNCHECKED_CAST")
            return VoiceTrees(baseline, f as Array<IntArray>, th as Array<DoubleArray>, l as Array<IntArray>, r as Array<IntArray>, lf as Array<BooleanArray>, ml as Array<BooleanArray>, v as Array<DoubleArray>)
        }
    }
}
