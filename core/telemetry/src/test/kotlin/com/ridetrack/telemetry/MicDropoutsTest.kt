package com.ridetrack.telemetry

import com.ridetrack.telemetry.moments.MicLevels
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class MicDropoutsTest {
    @Test
    fun wirelessDropoutsAndPeaksNearFullScale() {
        val rate = 48_000
        val m = MicLevels()
        val x = ShortArray(rate * 4) { (8000 * sin(2 * PI * 300 * it / rate)).toInt().toShort() }
        for (i in 60_000 until 60_000 + 4_800) x[i] = 0 // 100 ms dropout
        for (i in 100_000 until 100_000 + 240) x[i] = 1 // 5 ms: too short to count
        for (i in 150_000 until 150_000 + 24_000) x[i] = 0 // 500 ms dropout
        for (i in rate * 3 until rate * 3 + 10) x[i] = 30_000 // a peak near full scale in the 4th second
        var t = 0
        while (t < x.size) { val n = minOf(2048, x.size - t); m.feed(1_000_000L + t * 1000L / rate, rate, n) { x[t + it] }; t += n }
        val r = m.report(1_000_000L, 1_004_000L)!!
        assertEquals(2, r.dropouts)
        assertEquals(600, r.dropoutMs)
        assertEquals(1, r.hotSeconds)
        assertEquals(4, r.seconds)
        assertEquals(2, m.totalDropouts)
        assertEquals(600L, m.totalDropoutMs)
    }
}
