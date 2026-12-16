package com.ridetrack.app

import com.ridetrack.app.data.VoiceDial
import com.ridetrack.telemetry.moments.VoiceGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceDialTest {
    @Test
    fun zeroIsTheMeasuredBarAndEachStepAddsOneDb() {
        assertEquals(0f, VoiceDial.shiftDb(0), 0f)
        assertEquals(3f, VoiceDial.shiftDb(3), 0f)
        assertEquals(VoiceDial.MAX.toFloat(), VoiceDial.shiftDb(VoiceDial.MAX), 0f)
    }

    @Test
    fun outOfRangeLevelsAreClamped() {
        assertEquals(0, VoiceDial.clamp(-2))
        assertEquals(VoiceDial.MAX, VoiceDial.clamp(VoiceDial.MAX + 5))
        assertEquals(VoiceDial.MAX.toFloat(), VoiceDial.shiftDb(99), 0f)
    }

    @Test
    fun aHigherDialIgnoresRoadNoiseThatPassedAtZero() {
        // Stopped, road noise at -4 dB crisp (15 Dec): passes the -4.5 bar at 0, not at 3 (bar -1.5).
        fun films(level: Int): Boolean {
            val gate = VoiceGate()
            var t = 0L
            repeat(30) { t += 50; gate.onLevel(t, 50, 0f, -4f, -30f, 0f, VoiceDial.shiftDb(level)) }
            return gate.speaking
        }
        assertTrue(films(0))
        assertFalse(films(3))
    }

    @Test
    fun theVoiceDetectorStillStartsAtTheTop() {
        val gate = VoiceGate()
        var t = 0L
        repeat(30) { t += 50; gate.onLevel(t, 50, 0.9f, -20f, -30f, 0f, VoiceDial.shiftDb(VoiceDial.MAX)) }
        assertTrue(gate.speaking)
    }

    @Test
    fun `the dial eases to plus 1 dB at speed`() {
        assertEquals(3f, VoiceDial.shiftDb(3, null), 0f)
        assertEquals(3f, VoiceDial.shiftDb(3, 20f), 0f)
        assertEquals(2f, VoiceDial.shiftDb(3, 45f), 0.001f)
        assertEquals(1f, VoiceDial.shiftDb(3, 80f), 0f)
        assertEquals(1f, VoiceDial.shiftDb(10, 60f), 0f)
        // Dials 0 and 1 never change.
        assertEquals(0f, VoiceDial.shiftDb(0, 90f), 0f)
        assertEquals(1f, VoiceDial.shiftDb(1, 10f), 0f)
        assertEquals(1f, VoiceDial.shiftDb(1, 90f), 0f)
    }
}
