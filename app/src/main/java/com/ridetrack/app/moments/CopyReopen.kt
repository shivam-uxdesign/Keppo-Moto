package com.ridetrack.app.moments

/**
 * The receiver sometimes sends one mic on both sides for a while. Reopening the audio clears it
 * within a few seconds (17 Dec 2026 ride: every recording mode worked, so the mode doesn't matter).
 * This decides when to reopen: at most [maxReopens] times in [windowMillis], so a receiver that
 * stays on Mono doesn't restart audio all ride. Pure: the recorder restarts and reports the time.
 */
class CopyReopen(
    private val maxReopens: Int = 3,
    private val windowMillis: Long = 5 * 60_000L,
) {
    private val times = ArrayDeque<Long>()

    /** The receiver is copying one mic at [nowMillis] (elapsed): true if the audio should be reopened. */
    fun onCopy(nowMillis: Long): Boolean {
        while (times.isNotEmpty() && nowMillis - times.first() >= windowMillis) times.removeFirst()
        if (times.size >= maxReopens) return false
        times.addLast(nowMillis)
        return true
    }
}
