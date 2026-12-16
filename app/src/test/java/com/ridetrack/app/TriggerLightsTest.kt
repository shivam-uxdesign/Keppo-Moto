package com.ridetrack.app

import com.ridetrack.app.hud.TriggerLights
import com.ridetrack.telemetry.model.RideEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TriggerLightsTest {
    @Test fun nothing_lit_without_motion_triggers() {
        assertNull(TriggerLights.speedTag(setOf(RideEventType.VOICE, RideEventType.ENGINE_REV)))
        assertFalse(TriggerLights.leanLit(setOf(RideEventType.VOICE)))
    }

    @Test fun accel_and_brake_light_the_speed_unit() {
        assertEquals(TriggerLights.SpeedTag.ACCEL, TriggerLights.speedTag(setOf(RideEventType.STRONG_ACCELERATION)))
        assertEquals(TriggerLights.SpeedTag.BRAKE, TriggerLights.speedTag(setOf(RideEventType.HARD_BRAKE)))
        assertEquals(TriggerLights.SpeedTag.BRAKE, TriggerLights.speedTag(setOf(RideEventType.HARD_BRAKE, RideEventType.STRONG_ACCELERATION)))
    }

    @Test fun lean_lights_the_lean_label() {
        assertTrue(TriggerLights.leanLit(setOf(RideEventType.SIGNIFICANT_LEAN, RideEventType.HARD_BRAKE)))
    }
}
