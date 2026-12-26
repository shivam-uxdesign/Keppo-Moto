package com.ridetrack.telemetry

import com.ridetrack.telemetry.moments.RateChange
import com.ridetrack.telemetry.moments.Rechunk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class RateChangeTest {
    private fun tone(hz: Double, rate: Int, n: Int, amp: Double = 10_000.0) = ShortArray(n) { (amp * sin(2 * PI * hz * it / rate)).toInt().toShort() }

    @Test fun `same rate passes samples through`() {
        val x = tone(440.0, 44_100, 3000)
        assertArrayEquals(x, RateChange(44_100, 44_100).push(x, x.size))
    }

    @Test fun `48 to 44_1 kHz keeps the count, pitch and level, in odd-sized pieces`() {
        val r = RateChange(48_000, 44_100)
        val x = tone(1000.0, 48_000, 48_000)
        val out = ArrayList<Short>()
        var i = 0
        val sizes = intArrayOf(2048, 1000, 4096, 17, 3000)
        var k = 0
        while (i < x.size) {
            val n = minOf(sizes[k++ % sizes.size], x.size - i)
            out.addAll(r.push(x.copyOfRange(i, i + n), n).toList())
            i += n
        }
        assertTrue("count ${out.size}", abs(out.size - 44_100) < 40)
        // Compare with an ideal 1 kHz tone at 44.1 kHz past the filter's start-up, allowing its fixed delay.
        val y = out.subList(1000, 40_000).map { it.toDouble() }
        val rms = sqrt(y.sumOf { it * it } / y.size)
        assertEquals(10_000 / sqrt(2.0), rms, 150.0)
        var best = 0.0
        for (lag in 0 until 60) {
            var s = 0.0
            for (j in y.indices) s += y[j] * 10_000 * sin(2 * PI * 1000 * (j + 1000 - lag) / 44_100)
            best = maxOf(best, s / y.size / (rms * 10_000 / sqrt(2.0)))
        }
        assertTrue("match $best", best > 0.995)
    }

    @Test fun `tones above 22 kHz are filtered out`() {
        val out = RateChange(48_000, 44_100).push(tone(23_000.0, 48_000, 20_000), 20_000).drop(500)
        val rms = sqrt(out.sumOf { it.toDouble() * it } / out.size)
        assertTrue("rms $rms", rms < 2_000)
    }

    @Test fun `rechunk cuts exact chunks and counts what's left`() {
        val c = Rechunk(2048)
        val got = ArrayList<Pair<Int, Int>>()
        c.push(ShortArray(1882) { it.toShort() }) { a, left -> got += a[0].toInt() to left }
        assertTrue(got.isEmpty())
        c.push(ShortArray(3000) { (1882 + it).toShort() }) { a, left -> got += a[0].toInt() to left }
        assertEquals(listOf(0 to 2834, 2048 to 786), got)
    }
}
