package com.ridetrack.app.moments

/**
 * When Moments films smaller (low power) or stops filming, from the phone's heat. Pure, so it's
 * unit-tested.
 *
 * On the Nothing Phone (2a) neither of Android's own heat signals can be trusted at rest: on
 * 13 Dec 2026 (Android 16) the status said SEVERE for whole rides while idle and cool, so every clip
 * was filmed at 640×480; on 14 Dec (Android 17) the status said MODERATE but the headroom read
 * 0.95–0.97 (1.0 = throttling) on a cool phone (battery 39 °C, not charging). So low power follows
 * the battery's temperature, with a gap between on and off so it doesn't flap. The headroom is
 * only logged. A CRITICAL status stops video. Without a battery reading, the old status rule.
 */
object HeatRule {
    /** Battery temperature (°C) at which filming goes small, and below which it comes back. */
    const val BATTERY_ON = 45.0
    const val BATTERY_OFF = 42.0

    /** Android's PowerManager.THERMAL_STATUS_SEVERE and THERMAL_STATUS_CRITICAL. */
    const val STATUS_SEVERE = 3
    const val STATUS_CRITICAL = 4

    data class Reading(
        /** PowerManager thermal status; null before Android 10. */
        val status: Int?,
        /** Thermal headroom forecast; null when the phone doesn't give one (or gave NaN). Logged only. */
        val headroom: Float?,
        /** Battery temperature in °C; null when unknown. */
        val batteryC: Double?,
    )

    data class Decision(val lowPower: Boolean, val stopVideo: Boolean, val why: String)

    fun decide(r: Reading, wasLow: Boolean): Decision {
        val stop = (r.status ?: 0) >= STATUS_CRITICAL
        val parts = listOfNotNull(
            r.batteryC?.let { "battery ${fmt(it)} °C" },
            "status ${r.status ?: "?"}",
            r.headroom?.let { "headroom ${fmt(it)}" },
        ).joinToString(", ")
        val b = r.batteryC
        val low = if (b != null) {
            if (wasLow) b >= BATTERY_OFF else b >= BATTERY_ON
        } else {
            (r.status ?: 0) >= STATUS_SEVERE
        }
        return Decision(low || stop, stop, parts + if (b == null && low) " (no battery reading: status rule)" else "")
    }

    private fun fmt(v: Number) = String.format(java.util.Locale.US, "%.2f", v.toDouble()).trimEnd('0').trimEnd('.')
}
