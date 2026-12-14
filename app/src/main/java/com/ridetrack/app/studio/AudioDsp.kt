package com.ridetrack.app.studio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** One second-order filter (RBJ cookbook), transposed direct form II. */
class Biquad private constructor(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun process(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    fun reset() { z1 = 0.0; z2 = 0.0 }

    /** Its gain at [hz] (for drawing the EQ curve), as a ratio. */
    fun gainAt(hz: Double, rate: Int): Double {
        val w = 2 * PI * hz / rate
        val cr = cos(w); val ci = -sin(w); val c2r = cos(2 * w); val c2i = -sin(2 * w)
        val nr = b0 + b1 * cr + b2 * c2r; val ni = b1 * ci + b2 * c2i
        val dr = 1 + a1 * cr + a2 * c2r; val di = a1 * ci + a2 * c2i
        return sqrt((nr * nr + ni * ni) / (dr * dr + di * di))
    }

    companion object {
        private fun make(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) = Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)

        fun highPass(rate: Int, hz: Double, q: Double = 0.7071): Biquad {
            val w = 2 * PI * hz / rate; val c = cos(w); val al = sin(w) / (2 * q)
            return make((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al)
        }

        fun lowPass(rate: Int, hz: Double, q: Double = 0.7071): Biquad {
            val w = 2 * PI * hz / rate; val c = cos(w); val al = sin(w) / (2 * q)
            return make((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al)
        }

        fun bandPass(rate: Int, hz: Double, q: Double): Biquad {
            val w = 2 * PI * hz / rate; val c = cos(w); val al = sin(w) / (2 * q)
            return make(al, 0.0, -al, 1 + al, -2 * c, 1 - al)
        }

        fun peak(rate: Int, hz: Double, db: Double, q: Double = 1.0): Biquad {
            val a = 10.0.pow(db / 40); val w = 2 * PI * hz / rate; val c = cos(w); val al = sin(w) / (2 * q)
            return make(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a)
        }

        fun lowShelf(rate: Int, hz: Double, db: Double, q: Double = 0.7071): Biquad {
            val a = 10.0.pow(db / 40); val w = 2 * PI * hz / rate; val c = cos(w); val al = sin(w) / (2 * q); val s = 2 * sqrt(a) * al
            return make(a * ((a + 1) - (a - 1) * c + s), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - s), (a + 1) + (a - 1) * c + s, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - s)
        }

        fun highShelf(rate: Int, hz: Double, db: Double, q: Double = 0.7071): Biquad {
            val a = 10.0.pow(db / 40); val w = 2 * PI * hz / rate; val c = cos(w); val al = sin(w) / (2 * q); val s = 2 * sqrt(a) * al
            return make(a * ((a + 1) + (a - 1) * c + s), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - s), (a + 1) - (a - 1) * c + s, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - s)
        }
    }
}

private fun coef(ms: Double, rate: Int) = exp(-1.0 / (ms * 0.001 * rate))
private fun db(x: Double) = 20 * log10(max(x, 1e-9))
private fun undb(d: Double) = 10.0.pow(d / 20)

/**
 * Audio FX's live rows on one channel (low cut, gust tamer, EQ, Soften S, Even out), in that order,
 * sample by sample. The same code runs in the saved video and the editor's sound. Pure, unit-tested.
 */
class FxChannel(fx: SoundFx, private val rate: Int) {
    private val lowCut = if (fx.windOn && fx.lowCutHz > 0) listOf(Biquad.highPass(rate, fx.lowCutHz.toDouble()), Biquad.highPass(rate, fx.lowCutHz.toDouble())) else emptyList()
    // Gust tamer: the lows (under 250 Hz) dipped while they jump above their own steady level.
    private val gust = if (fx.windOn && fx.gust > 0f) fx.gust.toDouble() else 0.0
    private val gustLp = Biquad.lowPass(rate, 250.0)
    private var gustEnv = 0.0
    private var gustFloor = 1e-4
    private val gustAtk = coef(2.0, rate)
    private val gustRel = coef(90.0, rate)
    private val gustSlow = coef(1_500.0, rate)
    private var gustGain = 1.0
    private val eq = if (fx.eqOn) fx.eq.mapIndexedNotNull { k, d ->
        if (d == 0f) null else when (k) {
            0 -> Biquad.lowShelf(rate, EQ_BANDS_HZ[0].toDouble(), d.toDouble())
            4 -> Biquad.highShelf(rate, EQ_BANDS_HZ[4].toDouble().coerceAtMost(rate * 0.45), d.toDouble())
            else -> Biquad.peak(rate, EQ_BANDS_HZ[k].toDouble(), d.toDouble(), 1.0)
        }
    } else emptyList()
    // Soften S: the "s" band (5–9 kHz) watched; the highs above 4.5 kHz dipped while it's loud.
    private val deEss = if (fx.deEssOn && fx.deEss > 0f && rate >= 22_050) fx.deEss.toDouble() else 0.0
    private val sBand = Biquad.bandPass(rate, 6_500.0.coerceAtMost(rate * 0.4), 1.2)
    private val sHp = Biquad.highPass(rate, 4_500.0.coerceAtMost(rate * 0.35))
    private var sEnv = 0.0
    private var allEnv = 0.0
    private val sAtk = coef(1.0, rate)
    private val sRel = coef(60.0, rate)
    private var sGain = 1.0
    // Even out: a gentle compressor that brings quiet words up and loud ones down.
    private val even = if (fx.evenOn && fx.even > 0f) fx.even.toDouble() else 0.0
    private val thr = -18.0 - 12.0 * even
    private val ratio = 1.5 + 4.5 * even
    private val makeup = undb(-thr * (1 - 1 / ratio) * 0.5)
    private var cEnv = 0.0
    private val cAtk = coef(8.0, rate)
    private val cRel = coef(160.0, rate)

    fun process(input: Double): Double {
        var x = input
        for (f in lowCut) x = f.process(x)
        if (gust > 0) {
            val lo = gustLp.process(x)
            val a = abs(lo)
            gustEnv = if (a > gustEnv) gustAtk * gustEnv + (1 - gustAtk) * a else gustRel * gustEnv + (1 - gustRel) * a
            gustFloor = gustSlow * gustFloor + (1 - gustSlow) * gustEnv
            // How far above its steady level, in dB; beyond 4 dB counts as a gust.
            val over = db(gustEnv) - db(gustFloor) - 4
            val target = if (over > 0) undb(-over * (0.4 + 0.6 * gust)).coerceAtLeast(undb(-24 * gust)) else 1.0
            gustGain = if (target < gustGain) target else 0.995 * gustGain + 0.005 * target
            x = (x - lo) + lo * gustGain
        }
        for (f in eq) x = f.process(x)
        if (deEss > 0) {
            val s = abs(sBand.process(x))
            sEnv = if (s > sEnv) sAtk * sEnv + (1 - sAtk) * s else sRel * sEnv + (1 - sRel) * s
            val a = abs(x)
            allEnv = if (a > allEnv) sAtk * allEnv + (1 - sAtk) * a else sRel * allEnv + (1 - sRel) * a
            // The "s" band taking more than its share of the sound: dip the highs, up to 12 dB.
            val share = db(sEnv) - db(allEnv) + 9 - 6 * deEss
            val target = if (share > 0) undb(-min(12 * deEss, share * 2)) else 1.0
            sGain = if (target < sGain) target else 0.99 * sGain + 0.01 * target
            val hi = sHp.process(x)
            x = (x - hi) + hi * sGain
        }
        if (even > 0) {
            val p = x * x
            cEnv = if (p > cEnv) cAtk * cEnv + (1 - cAtk) * p else cRel * cEnv + (1 - cRel) * p
            val lev = 10 * log10(max(cEnv, 1e-12))
            // Soft knee 6 dB.
            val over = lev - thr
            val red = when {
                over <= -3 -> 0.0
                over >= 3 -> over * (1 - 1 / ratio)
                else -> (1 - 1 / ratio) * (over + 3) * (over + 3) / 12
            }
            x *= undb(-red) * makeup
        }
        return x
    }
}

/** A peak limiter (ceiling −1 dBFS) that never lets the sound distort: 1 ms in, 80 ms out, a soft clip as a last guard. */
class Limiter(rate: Int, private val ceiling: Double = 0.891) {
    private val atk = coef(1.0, rate)
    private val rel = coef(80.0, rate)
    private var g = 1.0

    fun process(x: Double): Double {
        val a = abs(x)
        val want = if (a * g > ceiling) ceiling / a else 1.0
        g = if (want < g) atk * g + (1 - atk) * want else rel * g + (1 - rel) * min(1.0, want)
        val y = x * g
        // Whatever still pokes over is rounded off, not clipped.
        val k = 0.9 * ceiling
        return if (abs(y) <= k) y else (k + (ceiling - k) * tanh((abs(y) - k) / (ceiling - k))) * if (y < 0) -1 else 1
    }
}

/** Loudness as Reels measure it (ITU BS.1770-4: K-weighting, 400 ms blocks, gated), in LUFS. Pure. */
class LoudnessMeter(private val rate: Int, private val channels: Int) {
    private val stage1 = List(channels) { Biquad.highShelf(rate, 1_681.974450955533, 3.999843853973347, 0.7071752369554196) }
    private val stage2 = List(channels) { Biquad.highPass(rate, 38.13547087602444, 0.5003270373238773) }
    private val step = rate / 10
    private val sums = ArrayList<Double>()
    private var acc = 0.0
    private var n = 0

    /** One frame (one sample per channel). */
    fun add(frame: DoubleArray) {
        var s = 0.0
        for (c in 0 until channels) { val y = stage2[c].process(stage1[c].process(frame[c])); s += y * y }
        acc += s; n++
        if (n == step) { sums += acc; acc = 0.0; n = 0 }
    }

    /** The whole sound's loudness; −70 when it's silent. */
    fun lufs(): Double {
        // 400 ms blocks every 100 ms.
        val blocks = (0..sums.size - 4).map { k -> (sums[k] + sums[k + 1] + sums[k + 2] + sums[k + 3]) / (4 * step) }
        val abs = blocks.filter { -0.691 + 10 * log10(max(it, 1e-12)) > -70 }
        if (abs.isEmpty()) return -70.0
        val rel = -0.691 + 10 * log10(abs.average()) - 10
        val gated = abs.filter { -0.691 + 10 * log10(max(it, 1e-12)) > rel }
        return if (gated.isEmpty()) -70.0 else -0.691 + 10 * log10(gated.average())
    }

    companion object {
        /** Reels' target. */
        const val TARGET = -14.0

        /** The gain (dB) that brings [lufs] to [TARGET], at most +12. */
        fun gainFor(lufs: Double): Double = if (lufs <= -69) 0.0 else (TARGET - lufs).coerceIn(-20.0, 12.0)
    }
}

/**
 * The offline parts of Audio FX on a mono sound (in an STFT, 2048 points, 75 % overlap): Fix a
 * sound's boxes, and the noise print taken off. Pure, unit-tested.
 */
object Spectral {
    private const val N = 2048
    private const val HOP = 512

    private fun window() = DoubleArray(N) { sqrt(0.5 - 0.5 * cos(2 * PI * it / N)) }

    /**
     * [x] (sampled at [rate], starting [startMs] into its file) with each per-bin gain [gainOf]
     * applied: (frame's time in file ms, bin's Hz, magnitude, frame index) → gain. Same length back.
     */
    private fun process(x: FloatArray, rate: Int, prepare: (mags: Array<DoubleArray>) -> Unit = {}, gain: (frame: Int, ms: Long, bin: Int, mags: Array<DoubleArray>) -> Double, startMs: Long): FloatArray {
        val w = window()
        val fft = Fft(N)
        val pad = N
        val frames = (x.size + pad) / HOP + 1
        val re = Array(frames) { DoubleArray(N / 2 + 1) }
        val im = Array(frames) { DoubleArray(N / 2 + 1) }
        val mags = Array(frames) { DoubleArray(N / 2 + 1) }
        val br = DoubleArray(N); val bi = DoubleArray(N)
        for (t in 0 until frames) {
            val s0 = t * HOP - pad / 2
            for (k in 0 until N) { val i = s0 + k; br[k] = if (i in x.indices) x[i] * w[k] else 0.0; bi[k] = 0.0 }
            fft.transform(br, bi)
            for (b in 0..N / 2) { re[t][b] = br[b]; im[t][b] = bi[b]; mags[t][b] = sqrt(br[b] * br[b] + bi[b] * bi[b]) }
        }
        prepare(mags)
        val out = DoubleArray(x.size + N)
        for (t in 0 until frames) {
            // Frame t is centred on sample t·HOP.
            val ms = startMs + (t.toLong() * HOP * 1000 / rate)
            for (b in 0..N / 2) {
                val g = gain(t, ms, b, mags)
                br[b] = re[t][b] * g; bi[b] = im[t][b] * g
                if (b in 1 until N / 2) { br[N - b] = br[b]; bi[N - b] = -bi[b] }
            }
            fft.transform(br, bi, inverse = true)
            val s0 = t * HOP - pad / 2
            for (k in 0 until N) { val i = s0 + k; if (i >= 0 && i < out.size) out[i] += br[k] / N * w[k] }
        }
        // sqrt-Hann in and out at 75 % overlap adds up to 2.
        return FloatArray(x.size) { (out[it] / 2.0).toFloat() }
    }

    private fun hzOf(bin: Int, rate: Int) = bin.toDouble() * rate / N

    /** Fix a sound: each box lowered by its dB, or filled from the sound just before and after it (in its pitches only). */
    fun fix(x: FloatArray, rate: Int, startMs: Long, boxes: List<FixBox>): FloatArray {
        val live = boxes.filter { it.mode != FixMode.KEEP }
        if (live.isEmpty() || x.isEmpty()) return x
        val frameMs = HOP * 1000.0 / rate
        // For Fill: each box's level per bin just outside it (before and after), from the magnitudes.
        var fills: List<Pair<DoubleArray, DoubleArray>> = emptyList()
        return process(x, rate, prepare = { mags ->
            fills = live.map { b ->
                fun avg(fromMs: Long, toMs: Long): DoubleArray {
                    val a = ((fromMs - startMs) / frameMs).toInt().coerceIn(0, mags.size - 1)
                    val z = ((toMs - startMs) / frameMs).toInt().coerceIn(a, mags.size - 1)
                    return DoubleArray(N / 2 + 1) { bin -> (a..z).sumOf { mags[it][bin] } / (z - a + 1) }
                }
                avg(b.fromMs - 150, b.fromMs - 20) to avg(b.toMs + 20, b.toMs + 150)
            }
        }, gain = { t, ms, bin, mags ->
            var g = 1.0
            val hz = hzOf(bin, rate)
            live.forEachIndexed { k, b ->
                if (hz < b.loHz || hz > b.hiHz) return@forEachIndexed
                // Soft 20 ms edges in time.
                val edge = min(ms - b.fromMs + 20, b.toMs + 20 - ms).toDouble() / 20
                if (edge <= 0) return@forEachIndexed
                val w = edge.coerceAtMost(1.0)
                val want = when (b.mode) {
                    FixMode.LOWER -> undb(b.db.toDouble())
                    FixMode.FILL -> {
                        val (pre, post) = fills[k]
                        val f = ((ms - b.fromMs).toDouble() / (b.toMs - b.fromMs).coerceAtLeast(1)).coerceIn(0.0, 1.0)
                        val target = pre[bin] * (1 - f) + post[bin] * f
                        val m = mags[t][bin]
                        if (m > target && m > 0) target / m else 1.0
                    }
                    FixMode.KEEP -> 1.0
                }
                g *= 1 - w + w * want
            }
            g
        }, startMs = startMs)
    }

    /**
     * Noise taken off (all of it; the rider's amount mixes this with the sound as it was): a noise
     * print per pitch from [learnFrom]..[learnTo] (file ms), or from the quietest tenth of the sound,
     * subtracted gently and smoothed so it doesn't warble.
     */
    fun denoise(x: FloatArray, rate: Int, startMs: Long, learnFrom: Long?, learnTo: Long?): FloatArray {
        if (x.isEmpty()) return x
        val frameMs = HOP * 1000.0 / rate
        var print = DoubleArray(N / 2 + 1)
        var smooth = DoubleArray(N / 2 + 1) { 1.0 }
        var lastFrame = -1
        return process(x, rate, prepare = { mags ->
            val frames = if (learnFrom != null && learnTo != null && learnTo > learnFrom) {
                val a = ((learnFrom - startMs) / frameMs).toInt().coerceIn(0, mags.size - 1)
                val z = ((learnTo - startMs) / frameMs).toInt().coerceIn(a, mags.size - 1)
                (a..z).toList()
            } else {
                // The quietest tenth of the frames.
                val e = mags.indices.map { t -> t to mags[t].sum() }.sortedBy { it.second }
                e.take((e.size / 10).coerceAtLeast(1)).map { it.first }
            }
            print = DoubleArray(N / 2 + 1) { b -> sqrt(frames.sumOf { mags[it][b] * mags[it][b] } / frames.size) }
        }, gain = { t, _, b, mags ->
            if (t != lastFrame) {
                lastFrame = t
                // Wiener-like gain, over-subtracted ×2, floor −20 dB; smoothed across pitches and in time.
                val raw = DoubleArray(N / 2 + 1) { k ->
                    val m = mags[t][k]
                    if (m <= 0) 0.1 else max(0.1, 1 - 2.0 * print[k] * print[k] / (m * m))
                }
                val across = DoubleArray(N / 2 + 1) { k -> (raw[max(0, k - 1)] + raw[k] + raw[min(N / 2, k + 1)]) / 3 }
                smooth = DoubleArray(N / 2 + 1) { k -> if (across[k] > smooth[k]) across[k] else 0.6 * smooth[k] + 0.4 * across[k] }
            }
            smooth[b]
        }, startMs = startMs)
    }
}

/** Sound at one rate to another (Catmull–Rom; for the noise model's 48 kHz). Pure. */
object Resample {
    fun to(x: FloatArray, from: Int, to: Int): FloatArray {
        if (from == to || x.isEmpty()) return x
        val n = (x.size.toLong() * to / from).toInt()
        val r = from.toDouble() / to
        fun at(i: Int) = x[i.coerceIn(0, x.size - 1)]
        return FloatArray(n) { k ->
            val p = k * r
            val i = p.toInt()
            val f = (p - i).toFloat()
            val p0 = at(i - 1); val p1 = at(i); val p2 = at(i + 1); val p3 = at(i + 2)
            p1 + 0.5f * f * (p2 - p0 + f * (2 * p0 - 5 * p1 + 4 * p2 - p3 + f * (3 * (p1 - p2) + p3 - p0)))
        }
    }
}

/** Peaks along a sound for the meter and the waveform: one per [stepMs]. */
fun peaks(x: FloatArray, rate: Int, stepMs: Int = 20): FloatArray {
    val step = (rate * stepMs / 1000).coerceAtLeast(1)
    return FloatArray((x.size + step - 1) / step) { k -> var m = 0f; for (i in k * step until min(x.size, (k + 1) * step)) m = max(m, abs(x[i])); m }
}

/** The EQ's whole response (dB) at [hz], as [FxChannel] plays it (for the curve on the card). */
fun eqResponse(eq: List<Float>, hz: Double, rate: Int = 48_000): Double =
    eq.mapIndexed { k, d ->
        if (d == 0f) 0.0 else 20 * kotlin.math.log10(when (k) {
            0 -> Biquad.lowShelf(rate, EQ_BANDS_HZ[0].toDouble(), d.toDouble())
            4 -> Biquad.highShelf(rate, EQ_BANDS_HZ[4].toDouble().coerceAtMost(rate * 0.45), d.toDouble())
            else -> Biquad.peak(rate, EQ_BANDS_HZ[k].toDouble(), d.toDouble(), 1.0)
        }.gainAt(hz, rate))
    }.sum()

/** A sound's picture for Fix a sound: time across, pitch up (log, [LO_HZ]..[hiHz]), loudness 0..1. */
object Spectro {
    const val LO_HZ = 50.0
    private const val N = 1024

    fun hiHz(rate: Int) = minOf(rate / 2.0, 16_000.0)

    /** [cols]×[rows] values (row 0 at the top, the highest pitch), 0 quiet .. 1 loudest. */
    fun of(x: FloatArray, rate: Int, cols: Int, rows: Int): FloatArray {
        val out = FloatArray(cols * rows)
        if (x.isEmpty()) return out
        val fft = Fft(N)
        val win = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / N) }
        val re = DoubleArray(N); val im = DoubleArray(N)
        val hi = hiHz(rate)
        // Each row's bins.
        val edges = IntArray(rows + 1) { r -> (LO_HZ * (hi / LO_HZ).pow(1.0 - r.toDouble() / rows) * N / rate).toInt().coerceIn(1, N / 2) }
        var top = -200.0
        val db = DoubleArray(cols * rows)
        for (c in 0 until cols) {
            val mid = ((c + 0.5) * x.size / cols).toInt()
            for (k in 0 until N) { val i = mid - N / 2 + k; re[k] = (if (i in x.indices) x[i].toDouble() else 0.0) * win[k]; im[k] = 0.0 }
            fft.transform(re, im)
            for (r in 0 until rows) {
                val a = edges[r + 1]; val b = maxOf(edges[r], a + 1)
                var m = 0.0
                for (k in a until b) m = maxOf(m, re[k] * re[k] + im[k] * im[k])
                val v = 10 * log10(m + 1e-12)
                db[c * rows + r] = v; top = maxOf(top, v)
            }
        }
        for (c in 0 until cols) for (r in 0 until rows) out[r * cols + c] = ((db[c * rows + r] - (top - 80)) / 80).coerceIn(0.0, 1.0).toFloat()
        return out
    }

    /** The pitch at [y] (0 top .. 1 bottom) and back. */
    fun hzAt(y: Float, rate: Int): Float = (LO_HZ * (hiHz(rate) / LO_HZ).pow(1.0 - y)).toFloat()
    fun yOf(hz: Float, rate: Int): Float = (1.0 - ln(hz.coerceAtLeast(1f) / LO_HZ) / ln(hiHz(rate) / LO_HZ)).toFloat().coerceIn(0f, 1f)
}

/**
 * A sound's average spectrum for the EQ graph: [bins] values across 20 Hz..20 kHz (log, as
 * [EqGraph] draws it), each 0 (60 dB under the loudest, or above what the file holds) .. 1.
 * Up to [frames] windows spread over the sound. Pure, unit-tested.
 */
object AvgSpectrum {
    private const val N = 2048
    private const val SPAN_DB = 60.0

    fun of(x: FloatArray, rate: Int, bins: Int = 96, frames: Int = 160): FloatArray {
        val out = FloatArray(bins)
        if (x.size < N) return out
        val fft = Fft(N)
        val win = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / N) }
        val re = DoubleArray(N); val im = DoubleArray(N)
        val power = DoubleArray(N / 2)
        val count = minOf(frames, x.size / N).coerceAtLeast(1)
        for (f in 0 until count) {
            val start = ((x.size - N).toLong() * f / maxOf(1, count - 1)).toInt()
            for (k in 0 until N) { re[k] = x[start + k] * win[k]; im[k] = 0.0 }
            fft.transform(re, im)
            for (k in 0 until N / 2) power[k] += re[k] * re[k] + im[k] * im[k]
        }
        val nyq = rate / 2.0
        val db = DoubleArray(bins) { Double.NaN }
        var top = -300.0
        for (b in 0 until bins) {
            val lo = EqGraph.hzAt(b.toFloat() / bins); val hi = EqGraph.hzAt((b + 1f) / bins)
            if (lo >= nyq) continue
            val a = (lo * N / rate).toInt().coerceIn(1, N / 2 - 1)
            val e = (hi * N / rate).toInt().coerceIn(a + 1, N / 2)
            var m = 0.0
            for (k in a until e) m += power[k]
            db[b] = 10 * log10(m / (e - a) / count + 1e-20)
            top = maxOf(top, db[b])
        }
        for (b in 0 until bins) out[b] = if (db[b].isNaN()) 0f else ((db[b] - (top - SPAN_DB)) / SPAN_DB).coerceIn(0.0, 1.0).toFloat()
        return out
    }
}
