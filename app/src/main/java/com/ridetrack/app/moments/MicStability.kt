package com.ridetrack.app.moments

/**
 * Whether a mic that dropped out is back for good. Each switch restarts audio (a gap in
 * clips), so a mic that comes and goes, e.g. a USB receiver renegotiating power on a bike,
 * is only switched back to once it has stayed connected for [holdMillis], or [flappingHoldMillis]
 * after [flapCount] drops within [flapWindowMillis]. Pure; times are any monotonic millis.
 */
class MicStability(
    // 2 s (was 10 s): on the 16 Dec ride the helmet mic came back but the phone mic recorded 13–18 s more.
    private val holdMillis: Long = 2_000L,
    private val flappingHoldMillis: Long = 60_000L,
    private val flapCount: Int = 3,
    private val flapWindowMillis: Long = 120_000L,
) {
    private val drops = ArrayDeque<Long>()
    private var presentSince: Long? = null
    private var forced = false

    /** What's connected now: is the wanted mic there? */
    fun onSeen(nowMillis: Long, present: Boolean) {
        if (present) {
            if (presentSince == null) presentSince = nowMillis
        } else {
            if (presentSince != null) drops.addLast(nowMillis)
            presentSince = null
            forced = false
        }
        while (drops.isNotEmpty() && nowMillis - drops.first() > flapWindowMillis) drops.removeFirst()
    }

    /** True once the mic has been connected long enough to switch back to it. */
    fun stable(nowMillis: Long): Boolean {
        val since = presentSince ?: return false
        return forced || nowMillis - since >= hold()
    }

    /** "Reconnect mic": switch at once if it's connected. */
    fun force() {
        forced = true
    }

    /** It's been dropping repeatedly; the HUD can say so. */
    val flapping: Boolean get() = drops.size >= flapCount

    private fun hold() = if (flapping) flappingHoldMillis else holdMillis
}

/**
 * The mic Android really records from can differ from the one asked for: a preferred device is
 * only a preference, and another app taking the mic for a moment (the Assistant, a call) can
 * leave the recording on the phone mic, or on a Bluetooth headset (which then often sends
 * silence), while the receiver is still plugged in. Decides when to
 * reopen on the asked-for mic, at most once per [minGapMillis]. Pure; times are monotonic millis.
 */
class MicRouting(private val minGapMillis: Long = 30_000L) {
    private var lastReopen: Long? = null
    /** How many times this ride the recording had to be moved back. */
    var reopens = 0
        private set

    /** [routed] is the kind Android reports recording from (null = unknown). */
    fun shouldReopen(asked: MicType, routed: MicType?, askedConnected: Boolean, nowMillis: Long): Boolean {
        if (asked == MicType.PHONE || asked == MicType.AUTO) return false
        if (routed == null || routed == asked || !askedConnected) return false
        lastReopen?.let { if (nowMillis - it < minGapMillis) return false }
        lastReopen = nowMillis
        reopens++
        return true
    }
}
