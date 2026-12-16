package com.ridetrack.app

import com.ridetrack.app.moments.SourceProbe
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceProbeTest {
    private val camcorder = 5
    private val mic = 1
    private val unprocessed = 9

    @Test
    fun `a copy tries the next mode and keeps the one that gives two mics`() {
        val p = SourceProbe(listOf(camcorder, mic, unprocessed))
        assertEquals(SourceProbe.Step.Try(mic), p.onCopy())
        assertEquals(SourceProbe.Step.Keep(mic), p.onStereo())
        assertEquals(mic, p.current)
        // Two mics again on the kept mode: nothing to do.
        assertEquals(SourceProbe.Step.Nothing, p.onStereo())
    }

    @Test
    fun `every mode copying goes back to the usual one`() {
        val p = SourceProbe(listOf(camcorder, mic, unprocessed))
        assertEquals(SourceProbe.Step.Try(mic), p.onCopy())
        assertEquals(SourceProbe.Step.Try(unprocessed), p.onCopy())
        assertEquals(SourceProbe.Step.GiveUp(listOf(camcorder, mic, unprocessed)), p.onCopy())
        assertEquals(camcorder, p.current)
    }

    @Test
    fun `it stops after its rounds`() {
        val p = SourceProbe(listOf(camcorder, mic), maxRounds = 1)
        assertEquals(SourceProbe.Step.Try(mic), p.onCopy())
        assertEquals(SourceProbe.Step.GiveUp(listOf(camcorder, mic)), p.onCopy())
        assertEquals(SourceProbe.Step.Nothing, p.onCopy())
    }
}
