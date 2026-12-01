package com.ridetrack.app

import com.ridetrack.app.moments.SoundCheck
import com.ridetrack.telemetry.moments.MicReport
import kotlin.test.Test
import kotlin.test.assertEquals

class SoundCheckTest {
    @Test
    fun `a sound check round-trips, with or without the engine mic`() {
        val v = MicReport(-0.1f, -21.5f, 441_000, 1_240, 7, listOf(0, 2, 5, 0))
        val both = SoundCheck(1_000L, v, v.copy(atFullScale = 0, clippingEvents = 0))
        assertEquals(both, SoundCheck.fromJson(org.json.JSONObject(SoundCheck.toJson(both).toString())))
        val one = SoundCheck(1_000L, v, null)
        assertEquals(one, SoundCheck.fromJson(org.json.JSONObject(SoundCheck.toJson(one).toString())))
    }
}
