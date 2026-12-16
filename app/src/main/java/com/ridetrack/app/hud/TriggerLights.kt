package com.ridetrack.app.hud

import com.ridetrack.telemetry.model.RideEventType

/**
 * Which existing HUD labels light up for the motion triggers, as VOICE and ENGINE do:
 * the speed unit for accel (green) or brake (rose), the LEAN label for a lean.
 * Lit while that clip records; nothing is added to the HUD.
 */
object TriggerLights {
    enum class SpeedTag { ACCEL, BRAKE }

    /** Brake wins if both are somehow set: it's the one worth seeing. */
    fun speedTag(triggers: Set<RideEventType>): SpeedTag? = when {
        RideEventType.HARD_BRAKE in triggers -> SpeedTag.BRAKE
        RideEventType.STRONG_ACCELERATION in triggers -> SpeedTag.ACCEL
        else -> null
    }

    fun leanLit(triggers: Set<RideEventType>): Boolean = RideEventType.SIGNIFICANT_LEAN in triggers
}
