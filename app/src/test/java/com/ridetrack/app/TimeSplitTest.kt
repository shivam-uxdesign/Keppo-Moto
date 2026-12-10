package com.ridetrack.app

import com.ridetrack.app.ui.summary.timeSplit
import com.ridetrack.telemetry.model.RideStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeSplitTest {
    private val min = 60_000L

    @Test
    fun `total time shows how it split, small parts left out`() {
        val s = RideStats(movingMillis = 36 * min, stoppedMillis = 11 * min, breakMillis = 30_000)
        val line = timeSplit(s, 47 * min + 30_000)!!
        assertEquals(true, line.startsWith("Riding "))
        assertEquals(true, line.contains("stopped "))
        assertEquals(false, line.contains("breaks"))
        assertEquals(false, line.contains("paused"))
    }

    @Test
    fun `paused is what's left after riding, stopped and breaks`() {
        val s = RideStats(movingMillis = 30 * min, stoppedMillis = 5 * min, breakMillis = 10 * min)
        val line = timeSplit(s, 50 * min)!!
        assertEquals(true, line.contains("breaks "))
        assertEquals(true, line.contains("paused "))
    }

    @Test
    fun `only riding says nothing more`() {
        assertNull(timeSplit(RideStats(movingMillis = 20 * min), 20 * min))
    }
}
