package com.ridetrack.app

import com.ridetrack.app.studio.CrispVoice
import com.ridetrack.app.studio.PureEngine
import com.ridetrack.app.studio.RideSound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class RideSoundTest {
    private val rate = 48_000

    /** The level of [hz] in [x] (Goertzel), as a magnitude. */
    private fun at(x: FloatArray, hz: Double, from: Int = 0, to: Int = x.size): Double {
        val w = 2 * PI * hz / rate; val c = 2 * cos(w)
        var s1 = 0.0; var s2 = 0.0
        for (i in from until to) { val s = x[i] + c * s1 - s2; s2 = s1; s1 = s }
        return sqrt(s1 * s1 + s2 * s2 - c * s1 * s2) / (to - from)
    }
    private fun db(a: Double, b: Double) = 20 * log10(a / b)

    @Test
    fun `flat tops at the ceiling are rebuilt toward the wave`() {
        val wave = FloatArray(4_800) { (1.1 * sin(2 * PI * 200 * it / rate)).toFloat() }
        val clipped = FloatArray(wave.size) { wave[it].coerceIn(-RideSound.CEILING, RideSound.CEILING) }
        val fixed = RideSound.declip(clipped)
        val before = wave.indices.sumOf { abs(wave[it] - clipped[it]).toDouble() }
        val after = wave.indices.sumOf { abs(wave[it] - fixed[it]).toDouble() }
        assertTrue("error $before → $after", after < before * 0.5)
        assertTrue(fixed.maxOf { it } > RideSound.CEILING)
        // Below the ceiling nothing changes.
        val quiet = FloatArray(1_000) { (0.5 * sin(it * 0.05)).toFloat() }
        assertTrue(RideSound.declip(quiet).contentEquals(quiet))
    }

    @Test
    fun `crisp lifts the presence and top over the body`() {
        val x = FloatArray(rate) { (0.05 * (sin(2 * PI * 1_000 * it / rate) + sin(2 * PI * 6_000 * it / rate))).toFloat() }
        val y = CrispVoice.tone(x, rate)
        val lift = db(at(y, 6_000.0, rate / 2), at(x, 6_000.0, rate / 2)) - db(at(y, 1_000.0, rate / 2), at(x, 1_000.0, rate / 2))
        assertTrue("6 kHz over 1 kHz: $lift dB", lift > 3)
        val cut = FloatArray(rate) { x[it] * 2 }
        assertEquals(cut.size, CrispVoice.mix(cut, x, rate).size)
    }

    @Test
    fun `the engine keeps its firing harmonics and loses the voice and the noise between`() {
        val f0 = 80.0
        val n = rate * 4
        val rnd = java.util.Random(1)
        val engine = FloatArray(n) { i -> (1..10).sumOf { k -> 0.05 / k * sin(2 * PI * k * f0 * i / rate) }.toFloat() }
        // The rider talks in the second half: a 700 Hz voice, loud in the helmet, a little in the engine mic.
        val talk = FloatArray(n) { i -> if (i > n / 2) (0.2 * sin(2 * PI * 700 * i / rate)).toFloat() else 0f }
        val noise = FloatArray(n) { (rnd.nextGaussian() * 0.005).toFloat() }
        val mic = FloatArray(n) { engine[it] + talk[it] * 0.1f + noise[it] }
        val out = PureEngine.clean(mic, FloatArray(n), talk, rate)
        val h = n / 2 + rate / 2
        assertTrue("harmonic kept ${db(at(out, 160.0, rate, n / 2), at(mic, 160.0, rate, n / 2))}", db(at(out, 160.0, rate, n / 2), at(mic, 160.0, rate, n / 2)) > -3)
        assertTrue("voice out: ${db(at(out, 700.0, h, n), at(mic, 700.0, h, n))}", db(at(out, 700.0, h, n), at(mic, 700.0, h, n)) < -10)
        // Noise between harmonics: power over 985–1,015 Hz (midway between the 12th and 13th slots).
        fun gap(x: FloatArray) = (0..30).sumOf { val a = at(x, 985.0 + it, rate, n / 2); a * a }
        val down = 10 * log10(gap(out) / gap(mic))
        assertTrue("between the harmonics down $down dB", down < -5)
    }

    @Test
    fun `bass comes forward and is heard above 140 Hz too`() {
        val x = FloatArray(rate * 2) { (0.1 * sin(2 * PI * 70 * it / rate) + 0.1 * sin(2 * PI * 1_000 * it / rate)).toFloat() }
        val y = PureEngine.bass(x, rate)
        val tilt = db(at(y, 70.0, rate), at(x, 70.0, rate)) - db(at(y, 1_000.0, rate), at(x, 1_000.0, rate))
        assertTrue("70 Hz over 1 kHz: $tilt dB", tilt > 6)
        assertTrue("harmonics at 210 Hz", at(y, 210.0, rate) > at(x, 210.0, rate) * 10)
    }
}
