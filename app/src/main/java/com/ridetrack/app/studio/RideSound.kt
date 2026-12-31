package com.ridetrack.app.studio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Clean's finish for each mic, chosen by the rider from the 30 Dec ride (31 Dec 2026):
 * - [CrispVoice], the helmet mic only: on the voice model's output (never the wind under it), a
 *   little less low-mid, a presence lift, a bright top, the consonants' detail rebuilt above
 *   4.5 kHz (the helmet padding takes it: 3–6 kHz is 27 dB under the mids), then softer S and
 *   gentle levelling. DNSMOS 2.32 against plain Clean's 2.37 with 4 dB more 3–8 kHz.
 * - [PureEngine], the engine mic only: flat tops repaired, the rider's voice taken out by the voice
 *   model and, while the helmet mic hears them talk, by what that voice sounds like in the engine
 *   mic (voice overlap 0.03 → 0.002), then only the firing note and its harmonics kept below 2 kHz
 *   (a single-cylinder four-stroke fires at rpm/120 Hz, followed frame by frame from the sound),
 *   wind and road between them down (7 dB at an 80 Hz note, up to 14 dB at higher revs), then the bass brought forward: a low shelf and
 *   harmonics of the engine's own low notes, so it's heard on a phone speaker too.
 * The helmet mic is only a reference for cleaning afterwards; what starts a video never compares
 * the mics. Pure, unit-tested.
 */
object RideSound {
    /** Both mics' hard ceiling (DJI receiver, 30 Dec: flat tops at −1.97 dBFS). */
    val CEILING = (Math.pow(10.0, -1.97 / 20) * 0.995).toFloat()

    /** [x] with its flat tops at the ceiling rebuilt by a cubic through four samples each side. */
    fun declip(x: FloatArray): FloatArray {
        val y = x.copyOf()
        var i = 0
        while (i < x.size) {
            if (abs(x[i]) < CEILING) { i++; continue }
            var j = i
            while (j < x.size && abs(x[j]) >= CEILING && (x[j] > 0) == (x[i] > 0)) j++
            if (j - i >= 2 && i >= 4 && j + 4 <= x.size) {
                val px = DoubleArray(8) { k -> if (k < 4) (i - 4 + k).toDouble() else (j + k - 4).toDouble() }
                val py = DoubleArray(8) { k -> x[px[k].toInt()].toDouble() }
                val c = cubicFit(px, py)
                val s = if (x[i] > 0) 1f else -1f
                var ok = true
                val seg = FloatArray(j - i) { k -> val t = (i + k).toDouble(); (c[0] + c[1] * t + c[2] * t * t + c[3] * t * t * t).toFloat() }
                for (v in seg) if ((v > 0) != (s > 0)) ok = false
                if (ok) for (k in seg.indices) y[i + k] = s * max(abs(seg[k]), CEILING).coerceAtMost(1.6f)
            }
            i = j
        }
        return y
    }

    /** Least-squares cubic through ([px], [py]), centred for precision; coefficients in t. */
    private fun cubicFit(px: DoubleArray, py: DoubleArray): DoubleArray {
        val m = px.average()
        val a = Array(4) { DoubleArray(5) }
        for (k in px.indices) {
            val t = px[k] - m
            val p = doubleArrayOf(1.0, t, t * t, t * t * t)
            for (r in 0 until 4) { for (c in 0 until 4) a[r][c] += p[r] * p[c]; a[r][4] += p[r] * py[k] }
        }
        for (c in 0 until 4) {
            val piv = (c until 4).maxBy { abs(a[it][c]) }
            val tmp = a[c]; a[c] = a[piv]; a[piv] = tmp
            if (abs(a[c][c]) < 1e-12) return doubleArrayOf(py.average(), 0.0, 0.0, 0.0)
            for (r in 0 until 4) if (r != c) { val f = a[r][c] / a[c][c]; for (k in c..4) a[r][k] -= f * a[c][k] }
        }
        val q = DoubleArray(4) { a[it][4] / a[it][it] }
        // Back from (t − m) to t.
        return doubleArrayOf(
            q[0] - q[1] * m + q[2] * m * m - q[3] * m * m * m,
            q[1] - 2 * q[2] * m + 3 * q[3] * m * m,
            q[2] - 3 * q[3] * m,
            q[3],
        )
    }

    internal fun run(x: FloatArray, vararg f: Biquad): FloatArray = FloatArray(x.size) { i -> var v = x[i].toDouble(); for (b in f) v = b.process(v); v.toFloat() }

    /** A peak follower: [attMs] up, [relMs] down. */
    internal fun envelope(x: FloatArray, rate: Int, attMs: Double, relMs: Double): FloatArray {
        val a = exp(-1.0 / (attMs * 0.001 * rate)); val r = exp(-1.0 / (relMs * 0.001 * rate))
        var e = 0.0
        return FloatArray(x.size) { i -> val v = abs(x[i]).toDouble(); val c = if (v > e) a else r; e = c * e + (1 - c) * v; e.toFloat() }
    }

    /** Downward compression above [thrDb] at [ratio]. */
    internal fun compress(x: FloatArray, rate: Int, thrDb: Double, ratio: Double, attMs: Double, relMs: Double): FloatArray {
        val e = envelope(x, rate, attMs, relMs)
        return FloatArray(x.size) { i ->
            val db = 20 * kotlin.math.log10(max(e[i].toDouble(), 1e-9))
            val gr = min(0.0, (thrDb - db) * (1 - 1 / ratio))
            (x[i] * Math.pow(10.0, gr / 20)).toFloat()
        }
    }

    internal fun rms(x: FloatArray): Double = if (x.isEmpty()) 0.0 else sqrt(x.sumOf { it.toDouble() * it } / x.size)
}

/** The helmet mic's crisp finish ([RideSound]): on the voice model's output only. */
object CrispVoice {
    /** The rider's pick: the mild setting (0.6 of the full lift). */
    const val AMOUNT = 0.6f
    /** Of the rest (wind, engine) under the crisp voice: 5% (−26 dB). */
    const val REST = 0.05f

    fun tone(voice: FloatArray, rate: Int, amount: Float = AMOUNT): FloatArray {
        val a = amount.toDouble()
        var y = RideSound.run(
            voice,
            Biquad.peak(rate, 250.0, -3 * a, 0.9),
            Biquad.peak(rate, 3_200.0, 5 * a, 0.7),
            Biquad.highShelf(rate, minOf(5_000.0, rate * 0.4), 9 * a, 0.6),
        )
        // The consonants' detail: 2–4.5 kHz driven, its new harmonics above 4.5 kHz added.
        if (rate >= 16_000) {
            val band = RideSound.run(y, Biquad.highPass(rate, 2_000.0), Biquad.lowPass(rate, minOf(4_500.0, rate * 0.45)))
            val drive = FloatArray(band.size) { (tanh(4.0 * band[it]) / 4).toFloat() }
            val top = RideSound.run(drive, Biquad.highPass(rate, minOf(4_500.0, rate * 0.45), 0.5412), Biquad.highPass(rate, minOf(4_500.0, rate * 0.45), 1.3066))
            y = FloatArray(y.size) { y[it] + top[it] * 0.35f * amount }
        }
        return y
    }

    /** Softer S: the 5–9 kHz band turned down while it stands out from the whole. */
    fun deEss(x: FloatArray, rate: Int): FloatArray {
        if (rate < 20_000) return x
        val s = RideSound.run(x, Biquad.highPass(rate, 5_000.0), Biquad.lowPass(rate, 9_000.0))
        val es = RideSound.envelope(s, rate, 2.0, 50.0)
        val eb = RideSound.envelope(x, rate, 5.0, 100.0)
        return FloatArray(x.size) { i ->
            val red = ((eb[i] * 0.35f) / (es[i] + 1e-9f)).coerceIn(0.35f, 1f)
            x[i] - s[i] * (1 - red)
        }
    }

    /** The helmet mic cleaned and crisp: [voice] (the model's, of [cut]) finished, [REST] of the rest under it, level-matched. */
    fun mix(cut: FloatArray, voice: FloatArray, rate: Int): FloatArray {
        val y = RideSound.compress(deEss(tone(voice, rate), rate), rate, -26.0, 3.0, 4.0, 120.0)
        val g = (RideSound.rms(y) / max(RideSound.rms(voice), 1e-9)).toFloat()
        return FloatArray(cut.size) { y[it] + (cut[it] - voice[it]) * REST * g }
    }
}

/** The engine mic's pure, bassy finish ([RideSound]). */
object PureEngine {
    private const val N = 4096
    private const val HOP = 1024
    /** Between the harmonics, below [COMB_TOP_HZ]: 14 dB down. */
    private val FLOOR = Math.pow(10.0, -14 / 20.0)
    const val COMB_TOP_HZ = 2_000.0
    /** A single cylinder's firing note: 9 Hz (540 rpm) to 110 Hz (13,200 rpm). */
    const val F0_MIN = 9.0
    const val F0_MAX = 110.0
    /** The rider asked for more bass than the 30 Dec pack (+7 dB): +10 dB at 110 Hz. */
    const val BASS_DB = 10.0
    const val BASS_HARMONICS = 1.2f

    private val window = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / N) }

    /**
     * [cut] (the engine mic, low-cut) with the voice model's [modelVoice] of it taken out at full
     * strength, the voice the [helmet] mic heard (its voice model output, same length and time)
     * taken out where it leaks in, and only the firing harmonics kept below 2 kHz.
     */
    fun clean(cut: FloatArray, modelVoice: FloatArray, helmet: FloatArray?, rate: Int): FloatArray {
        val x = FloatArray(cut.size) { cut[it] - modelVoice[it] }
        if (x.size < N) return x
        val fft = Fft(N)
        val bins = N / 2 + 1
        val hz = rate.toDouble() / N
        val frames = (x.size + N) / HOP
        val re = DoubleArray(N); val im = DoubleArray(N)
        fun spectrum(src: FloatArray, t: Int, outRe: DoubleArray, outIm: DoubleArray) {
            val start = t * HOP - N / 2
            for (k in 0 until N) { val i = start + k; outRe[k] = if (i in src.indices) src[i] * window[k] else 0.0; outIm[k] = 0.0 }
            fft.transform(outRe, outIm)
        }
        // 1) How the helmet's voice sounds in the engine mic: per bin, over the frames the helmet hears talk.
        val leak = helmet?.takeIf { it.size >= x.size }?.let { h ->
            val talkE = DoubleArray(frames)
            val lo = (300 / hz).toInt(); val hi = (3_000 / hz).toInt().coerceAtMost(bins - 1)
            for (t in 0 until frames) { spectrum(h, t, re, im); var s = 0.0; for (b in lo..hi) s += sqrt(re[b] * re[b] + im[b] * im[b]); talkE[t] = s }
            val thr = talkE.sorted()[(frames * 0.6).toInt().coerceAtMost(frames - 1)]
            if (thr <= 1e-6) return@let null
            val num = DoubleArray(bins); val den = DoubleArray(bins)
            val r2 = DoubleArray(N); val i2 = DoubleArray(N)
            for (t in 0 until frames) {
                if (talkE[t] <= thr) continue
                spectrum(h, t, re, im); spectrum(x, t, r2, i2)
                for (b in 0 until bins) { val v = sqrt(re[b] * re[b] + im[b] * im[b]); num[b] += sqrt(r2[b] * r2[b] + i2[b] * i2[b]) * v; den[b] += v * v }
            }
            DoubleArray(bins) { num[it] / (den[it] + 1e-12) }
        }
        // 2) The firing note, frame by frame (harmonic sum on the log spectrum, then a median of 7).
        val f0 = DoubleArray(frames)
        val logM = DoubleArray(bins)
        val cands = generateSequence(F0_MIN) { it + 0.5 }.takeWhile { it <= F0_MAX }.toList()
        for (t in 0 until frames) {
            spectrum(x, t, re, im)
            for (b in 0 until bins) logM[b] = ln(sqrt(re[b] * re[b] + im[b] * im[b]) + 1e-9)
            var best = cands[0]; var bestS = Double.NEGATIVE_INFINITY
            for (c in cands) {
                var s = 0.0; var n = 0
                var k = 1
                while (k <= 12 && k * c < 1_500) { s += interp(logM, k * c / hz); n++; k++ }
                if (n > 0 && s / n > bestS) { bestS = s / n; best = c }
            }
            f0[t] = best
        }
        val smooth = DoubleArray(frames) { t -> (maxOf(0, t - 3)..minOf(frames - 1, t + 3)).map { f0[it] }.sorted().let { it[it.size / 2] } }
        // 3) Rebuilt: the leak suppressed, the harmonics kept, overlap-add.
        val out = DoubleArray(x.size + N)
        val norm = DoubleArray(x.size + N)
        val hr = DoubleArray(N); val hi2 = DoubleArray(N)
        val topBin = (COMB_TOP_HZ / hz).toInt()
        for (t in 0 until frames) {
            spectrum(x, t, re, im)
            if (leak != null) spectrum(helmet!!, t, hr, hi2)
            val f = smooth[t]
            val w = max(2 * hz, 0.12 * f)
            for (b in 0 until bins) {
                var g = 1.0
                if (leak != null && b * hz >= 150) {
                    val m = sqrt(re[b] * re[b] + im[b] * im[b])
                    val bleed = leak[b] * sqrt(hr[b] * hr[b] + hi2[b] * hi2[b])
                    g = (1 - 1.5 * bleed / (m + 1e-12)).coerceIn(0.05, 1.0)
                }
                if (b < topBin) {
                    val fb = b * hz
                    val k = Math.round(fb / f).coerceAtLeast(1)
                    val d = abs(fb - k * f)
                    g *= max(FLOOR, exp(-(d / w) * (d / w)))
                }
                re[b] *= g; im[b] *= g
                if (b in 1 until N / 2) { re[N - b] = re[b]; im[N - b] = -im[b] }
            }
            fft.transform(re, im, inverse = true)
            val start = t * HOP - N / 2
            for (k in 0 until N) {
                val i = start + k
                if (i < 0 || i >= x.size) continue
                out[i] += re[k] / N * window[k]
                norm[i] += window[k] * window[k]
            }
        }
        return FloatArray(x.size) { (out[it] / max(norm[it], 1e-6)).toFloat() }
    }

    private fun interp(a: DoubleArray, pos: Double): Double {
        val i = pos.toInt().coerceIn(0, a.size - 2)
        val f = (pos - i).coerceIn(0.0, 1.0)
        return a[i] * (1 - f) + a[i + 1] * f
    }

    /** The bass brought forward: a low shelf, and harmonics (140–450 Hz) of the 40–140 Hz notes, so a phone plays it. */
    fun bass(x: FloatArray, rate: Int, amount: Float = 1f): FloatArray {
        val shelf = RideSound.run(x, Biquad.lowShelf(rate, 110.0, BASS_DB * amount))
        val sub = RideSound.run(shelf, Biquad.highPass(rate, 40.0), Biquad.lowPass(rate, 140.0))
        val peak = max(sub.maxOf { abs(it) }, 1e-9f)
        val driven = FloatArray(sub.size) { (tanh(6.0 * sub[it] / peak) * peak).toFloat() }
        val harm = RideSound.run(driven, Biquad.highPass(rate, 140.0), Biquad.lowPass(rate, 450.0))
        val y = FloatArray(x.size) { shelf[it] + harm[it] * BASS_HARMONICS * amount }
        val dipped = RideSound.run(y, Biquad.peak(rate, 2_500.0, -3.0 * amount, 0.8))
        return RideSound.compress(dipped, rate, -22.0, 2.5, 20.0, 300.0)
    }
}
