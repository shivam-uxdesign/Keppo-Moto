package com.ridetrack.telemetry

import com.ridetrack.telemetry.moments.TwoMics
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TwoMicsTest {
    private val rate = 44_100

    private fun feed(m: TwoMics, seconds: Int, l: (Int) -> Double, r: (Int) -> Double) {
        val frames = 2048
        val pcm = ShortArray(frames * 2)
        val left = ShortArray(frames)
        val right = ShortArray(frames)
        var t = 0
        repeat(seconds * rate / frames) {
            for (i in 0 until frames) {
                pcm[2 * i] = (l(t + i) * 12_000).toInt().toShort()
                pcm[2 * i + 1] = (r(t + i) * 12_000).toInt().toShort()
            }
            m.split(pcm, frames, left, right, rate)
            t += frames
        }
    }

    @Test
    fun `one mic on both sides is not two mics`() {
        val m = TwoMics()
        feed(m, 3, { sin(2 * PI * 220 * it / rate) }, { sin(2 * PI * 220 * it / rate) })
        assertTrue(m.known)
        assertFalse(m.differ)
    }

    @Test
    fun `a voice on the left and an engine on the right are two mics`() {
        val m = TwoMics()
        feed(m, 3, { sin(2 * PI * 300 * it / rate) }, { 0.6 * sin(2 * PI * 80 * it / rate) })
        assertTrue(m.differ)
    }

    @Test
    fun `the same sound on both sides is one mic only after 5 s`() {
        val same = TwoMics()
        feed(same, 4, { noise[it] }, { noise[it] })
        assertFalse(same.mono)
        feed(same, 3, { noise[it] }, { noise[it] })
        assertTrue(same.mono)
        assertTrue(same.copied)
    }

    @Test
    fun `a receiver that starts copying mid-ride is caught, and cleared when two mics come back`() {
        // 4 Dec: two mics at first, then the receiver sent the helmet mic on both sides.
        val m = TwoMics()
        feed(m, 5, { noise[it] }, { 0.5 * other[it] })
        assertTrue(m.differ)
        assertFalse(m.copied)
        feed(m, 4, { noise[it] }, { noise[it] })
        assertFalse(m.copied, "4 s of copy isn't enough")
        feed(m, 3, { noise[it] }, { noise[it] })
        assertTrue(m.copied)
        assertTrue(m.mono)
        feed(m, 2, { noise[it] }, { 0.5 * other[it] })
        assertTrue(m.copied, "2 s of two mics isn't enough to clear")
        feed(m, 3, { noise[it] }, { 0.5 * other[it] })
        assertFalse(m.copied)
    }

    @Test
    fun `quiet seconds keep the verdict as it was`() {
        val m = TwoMics()
        feed(m, 7, { noise[it] }, { noise[it] })
        assertTrue(m.copied)
        feed(m, 6, { 0.0 }, { 0.0 })
        assertTrue(m.copied)
    }

    // Wind-like noise, the same every run.
    private val noise = java.util.Random(7).let { r -> DoubleArray(rate * 20) { r.nextGaussian() * 0.3 } }
    private val other = java.util.Random(11).let { r -> DoubleArray(rate * 20) { r.nextGaussian() * 0.3 } }

    @Test
    fun `one-mic times overlap a clip by the part that had one mic`() {
        val t = com.ridetrack.telemetry.moments.OneMicTimes()
        t.start(10_000)
        t.end(20_000)
        assertEquals(5_000, t.overlap(15_000, 30_000, 40_000))
        assertEquals(0, t.overlap(20_000, 30_000, 40_000))
        t.start(35_000)
        assertEquals(5_000, t.overlap(30_000, 50_000, 40_000), "still going: counted to now")
    }

    @Test
    fun `a receiver's backup copy of the same mic (Safety Track, -6 dB) is one mic, not two`() {
        // 22 Oct: this read as two mics, and the two-mic voice rules heard "talking" all ride.
        val m = TwoMics()
        feed(m, 12, { noise[it] }, { 0.5 * noise[it] })
        assertFalse(m.differ)
        assertTrue(m.mono)
    }

    @Test
    fun `the same mic with the louder side saturating in wind is still one mic`() {
        val m = TwoMics()
        feed(m, 12, { (noise[it] * 4).coerceIn(-0.9, 0.9) }, { 0.5 * noise[it] })
        assertFalse(m.differ)
    }

    @Test
    fun `two mics hearing different wind are two`() {
        val m = TwoMics()
        feed(m, 3, { noise[it] }, { 0.5 * other[it] })
        assertTrue(m.differ)
    }

    @Test
    fun `silence tells nothing`() {
        val m = TwoMics()
        feed(m, 3, { 0.0 }, { 0.0 })
        assertFalse(m.known)
        assertFalse(m.differ)
    }

    @Test
    fun `split puts each side in its own track`() {
        val m = TwoMics()
        val pcm = shortArrayOf(1, 2, 3, 4, 5, 6)
        val l = ShortArray(3)
        val r = ShortArray(3)
        m.split(pcm, 3, l, r, rate)
        assertEquals(listOf<Short>(1, 3, 5), l.toList())
        assertEquals(listOf<Short>(2, 4, 6), r.toList())
    }

    @Test
    fun `two mics both hearing a loud engine are not one mic`() {
        // 9 Dec: the engine reaching both mics read 0.15-0.6 and was taken for a copy 18 times.
        val m = TwoMics()
        feed(m, 12, { noise[it] }, { noise[it] * 0.9 + other[it] * 0.55 })
        val ind = m.lastIndependence!!
        assertTrue(ind in 0.15..0.5, "independence $ind")
        assertFalse(m.copied)
    }
}
