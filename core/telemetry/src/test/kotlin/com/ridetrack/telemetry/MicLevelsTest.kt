package com.ridetrack.telemetry.moments

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MicLevelsTest {
    @Test
    fun `peak, average, samples at full scale and clipping events per second`() {
        val m = MicLevels()
        // Second 1: a quiet tone at half scale.
        m.feed(1_000, 1_000, 1_000) { 16_384 }
        // Second 2: mostly quiet, then two bursts at full scale (5 and 2 samples).
        val loud = (0 until 1_000).map { i -> if (i in 100..104) Short.MAX_VALUE else if (i in 500..501) Short.MIN_VALUE else 1_000.toShort() }
        m.feed(2_000, 1_000, 1_000) { loud[it] }
        val r = m.report(1_000, 3_000)!!
        assertEquals(0f, r.peakDbfs, 0.01f)
        assertEquals(7, r.atFullScale)
        assertEquals(1, r.clippingEvents) // the 2-sample burst is too short to count
        assertEquals(listOf(0, 1), r.eventsPerSecond)
        assertTrue(r.averageDbfs < -6f && r.averageDbfs > -20f)
        val quiet = m.report(1_000, 2_000)!!
        assertEquals(-6.0f, quiet.peakDbfs, 0.05f)
        assertEquals(0, quiet.atFullScale)
        assertNull(m.report(10_000, 12_000))
    }
}
