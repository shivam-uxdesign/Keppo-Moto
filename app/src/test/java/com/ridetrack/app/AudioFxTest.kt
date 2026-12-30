package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.DeepFilter
import com.ridetrack.app.studio.EqPreset
import com.ridetrack.app.studio.Fft
import com.ridetrack.app.studio.FixBox
import com.ridetrack.app.studio.FixMode
import com.ridetrack.app.studio.FxChannel
import com.ridetrack.app.studio.Limiter
import com.ridetrack.app.studio.LoudnessMeter
import com.ridetrack.app.studio.Resample
import com.ridetrack.app.studio.SoundFx
import com.ridetrack.app.studio.SoundFxJson
import com.ridetrack.app.studio.SoundLines
import com.ridetrack.app.studio.SoundShape
import com.ridetrack.app.studio.Spectral
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.Vibe
import com.ridetrack.app.studio.SoundTarget
import com.ridetrack.app.studio.Spectro
import com.ridetrack.app.studio.eqResponse
import com.ridetrack.app.studio.fxOf
import com.ridetrack.app.studio.overloads
import com.ridetrack.app.studio.withFx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Audio FX: its maths on test tones, and what's saved. */
class AudioFxTest {
    private val rate = 48_000
    private fun tone(hz: Double, amp: Double, secs: Double, r: Int = rate) = FloatArray((r * secs).toInt()) { (amp * sin(2 * PI * hz * it / r)).toFloat() }
    private fun rms(x: FloatArray, from: Int = 0, to: Int = x.size) = sqrt((from until to).sumOf { x[it].toDouble() * x[it] } / (to - from))
    private fun dB(v: Double) = 20 * log10(v)

    @Test
    fun `the FFT matches a plain DFT for 960 and 2048 points`() {
        for (n in listOf(960, 2048, 12)) {
            val rnd = Random(n)
            val xr = DoubleArray(n) { rnd.nextDouble() - 0.5 }
            val xi = DoubleArray(n) { rnd.nextDouble() - 0.5 }
            val re = xr.copyOf(); val im = xi.copyOf()
            Fft(n).transform(re, im)
            for (k in listOf(0, 1, 7, n / 2, n - 1)) {
                var sr = 0.0; var si = 0.0
                for (t in 0 until n) { val a = -2 * PI * k * t / n; sr += xr[t] * cos(a) - xi[t] * sin(a); si += xr[t] * sin(a) + xi[t] * cos(a) }
                assertEquals(sr, re[k], 1e-6); assertEquals(si, im[k], 1e-6)
            }
            // And back.
            Fft(n).transform(re, im, inverse = true)
            assertEquals(xr[3], re[3] / n, 1e-9)
        }
    }

    @Test
    fun `the voice model's framing gives the sound back when the network keeps everything`() {
        // A window that adds up (Vorbis), ERB bands of 15 bins (the last one longer).
        val win = FloatArray(960) { val s = sin(PI * (it + 0.5) / 960); sin(PI / 2 * s * s).toFloat() }
        val fwd = FloatArray(481 * 32); val inv = FloatArray(32 * 481)
        for (b in 0 until 481) { val e = (b / 15).coerceAtMost(31); fwd[b * 32 + e] = 1f; inv[e * 481 + b] = 1f }
        val keepAll = DeepFilter.Model { _, _, frames ->
            FloatArray(frames * 32) { 1f } to FloatArray(5 * frames * 96 * 2).also { c -> for (t in 0 until frames) for (b in 0 until 96) c[((2 * frames + t) * 96 + b) * 2] = 1f }
        }
        val x = tone(440.0, 0.3, 2.5)
        val y = DeepFilter(DeepFilter.Aux(fwd, inv, win), keepAll).voice(x)
        assertEquals(x.size, y.size)
        assertTrue((1_000 until x.size - 1_000).all { abs(x[it] - y[it]) < 1e-3 })
    }

    @Test
    fun `EQ, low cut and the limiter do what they say`() {
        fun through(fx: SoundFx, x: FloatArray): FloatArray { val c = FxChannel(fx, rate); return FloatArray(x.size) { c.process(x[it].toDouble()).toFloat() } }
        // Helmet voice: 3.5 kHz up about 4 dB, 80 Hz down.
        val hi = tone(3_500.0, 0.1, 1.0)
        val helmet = SoundFx(eqOn = true, eq = EqPreset.HELMET.gains)
        assertEquals(4.0, dB(rms(through(helmet, hi), 24_000) / rms(hi, 24_000)), 1.0)
        val lo = tone(60.0, 0.1, 1.0)
        assertTrue(dB(rms(through(SoundFx(windOn = true, lowCutHz = 120, gust = 0f), lo), 24_000) / rms(lo, 24_000)) < -9)
        // Off rows change nothing.
        assertEquals(rms(hi, 24_000), rms(through(helmet.copy(eqOn = false), hi), 24_000), 1e-9)
        val l = Limiter(rate)
        val loud = tone(200.0, 2.0, 0.5)
        assertTrue(loud.map { abs(l.process(it.toDouble())) }.max() <= 0.8915)
    }

    @Test
    fun `loudness reads like Reels measure it, and sets the gain to -14 LUFS`() {
        val m = LoudnessMeter(rate, 1)
        tone(997.0, 0.1, 5.0).forEach { m.add(doubleArrayOf(it.toDouble())) }
        assertEquals(-23.0, m.lufs(), 0.4)
        assertEquals(9.0, LoudnessMeter.gainFor(m.lufs()), 0.4)
        assertEquals(0.0, LoudnessMeter.gainFor(-70.0), 0.0)
    }

    @Test
    fun `a 2 kHz tone boxed and lowered 12 dB, the rest left alone`() {
        val r = 48_000
        val x = FloatArray(r * 2) { (0.2 * sin(2 * PI * 2_000.0 * it / r) + 0.2 * sin(2 * PI * 300.0 * it / r)).toFloat() }
        val y = Spectral.fix(x, r, 0, listOf(FixBox(500, 1_500, 1_800f, 2_200f, FixMode.LOWER, -12f)))
        // Inside the box: the 2 kHz part is 12 dB down, 300 Hz untouched (by a narrow look at each).
        fun level(z: FloatArray, hz: Double, from: Int, to: Int): Double {
            var sr = 0.0; var si = 0.0
            for (i in from until to) { sr += z[i] * cos(2 * PI * hz * i / r); si += z[i] * sin(2 * PI * hz * i / r) }
            return sqrt(sr * sr + si * si) * 2 / (to - from)
        }
        assertEquals(-12.0, dB(level(y, 2_000.0, 36_000, 60_000) / level(x, 2_000.0, 36_000, 60_000)), 1.0)
        assertEquals(0.0, dB(level(y, 300.0, 36_000, 60_000) / level(x, 300.0, 36_000, 60_000)), 0.5)
        // Outside it, nothing changes.
        assertEquals(0.0, dB(level(y, 2_000.0, 76_000, 90_000) / level(x, 2_000.0, 76_000, 90_000)), 0.5)
        assertEquals(x.toList(), Spectral.fix(x, r, 0, emptyList()).toList())
    }

    @Test
    fun `noise is taken off quiet parts and a tone stays`() {
        val rnd = Random(3)
        val r = 48_000
        val x = FloatArray(r * 3) { i -> (0.03 * (rnd.nextDouble() - 0.5) + if (i > r) 0.3 * sin(2 * PI * 440.0 * i / r) else 0.0).toFloat() }
        val y = Spectral.denoise(x, r, 0, 0, 900)
        assertTrue(dB(rms(y, 10_000, 40_000) / rms(x, 10_000, 40_000)) < -10)
        assertEquals(0.0, dB(rms(y, 80_000, 130_000) / rms(x, 80_000, 130_000)), 1.0)
    }

    @Test
    fun `resampling keeps a tone's pitch and level`() {
        val x = tone(1_000.0, 0.5, 1.0, 44_100)
        val y = Resample.to(x, 44_100, 48_000)
        assertEquals(48_000, y.size)
        assertEquals(rms(x, 1_000, 40_000), rms(y, 1_000, 44_000), 0.01)
    }

    @Test
    fun `Audio FX is saved, and Every clip copies the rows not the fixes`() {
        val f = SoundFx(noiseOn = true, learnFrom = 100, learnTo = 900, eqOn = true, eq = EqPreset.EXHAUST.gains, fixes = listOf(FixBox(1_000, 1_400, 400f, 900f, FixMode.FILL, horn = true)))
        assertEquals(f, SoundFxJson.read(SoundFxJson.write(f)))
        val shape = SoundShape(voiceFx = f, loudness = true)
        val back = SoundLines.fromJson(SoundLines.toJson(shape))
        assertEquals(f, back.voiceFx)
        assertTrue(back.loudness)
        val bit = Bit("a#0", "a", 10_000, 0, 10_000, 1, emptyList(), 40.0, 3f)
        val p = StudioPlan(listOf(ClipSegment(bit, 0, 3_000, emptyList(), hook = false, fx = f), ClipSegment(bit, 3_000, 3_000, emptyList(), hook = false)), Vibe.HYPE)
        val q = SoundFxJson.everyClip(p, f)
        val second = (q.segments[1] as ClipSegment).fx!!
        assertTrue(second.noiseOn && second.eqOn)
        assertTrue(second.fixes.isEmpty())
        assertEquals(f, (q.segments[0] as ClipSegment).fx)
        assertTrue(!SoundFx().active && f.active && f.prepared)
    }

    @Test
    fun `the EQ curve matches what plays, and the sound picture finds a tone's pitch`() {
        assertEquals(0.0, eqResponse(List(5) { 0f }, 1_000.0), 1e-9)
        assertEquals(6.0, eqResponse(listOf(0f, 0f, 6f, 0f, 0f), 1_000.0), 0.2)
        assertEquals(-12.0, eqResponse(listOf(-12f, 0f, 0f, 0f, 0f), 30.0), 1.5)
        val pic = Spectro.of(tone(2_000.0, 0.5, 1.0), rate, 20, 64)
        val row = (0 until 64).maxBy { r -> pic[r * 20 + 10] }
        val hz = Spectro.hzAt((row + 0.5f) / 64, rate)
        assertTrue(hz in 1_700f..2_400f, "found $hz")
        assertEquals(0.25f, Spectro.yOf(Spectro.hzAt(0.25f, rate), rate), 1e-3f)
    }

    @Test
    fun `overloads count each run at full scale once`() {
        assertEquals(2, overloads(floatArrayOf(0.2f, 1f, 1f, 0.5f, 0.99f, 0.3f)))
        assertEquals(0, overloads(floatArrayOf(0.2f, 0.9f)))
    }

    @Test
    fun `each sound keeps its own Audio FX, and all off stays all off on a clip`() {
        val bit = Bit("a#0", "a", 10_000, 0, 10_000, 1, emptyList(), 40.0, 3f)
        val p = StudioPlan(listOf(ClipSegment(bit, 0, 3_000, emptyList(), hook = false), ClipSegment(bit, 3_000, 3_000, emptyList(), hook = false)), Vibe.HYPE)
        val on = SoundFx(windOn = true)
        val q = withFx(p, SoundTarget.Clip(1), on)
        assertEquals(on, fxOf(q, SoundTarget.Clip(1)))
        assertEquals(null, fxOf(q, SoundTarget.Clip(0)))
        // Kept as all off (not none), so the moment's own Sound isn't carried in again.
        assertEquals(on.allOff(), fxOf(withFx(q, SoundTarget.Clip(1), on.allOff()), SoundTarget.Clip(1)))
        assertEquals(null, fxOf(withFx(p, SoundTarget.Take(0), SoundFx()), SoundTarget.Take(0)))
        assertEquals(on, fxOf(withFx(p, SoundTarget.Take(0), on), SoundTarget.Take(3)))
    }
}
