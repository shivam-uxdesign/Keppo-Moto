package com.ridetrack.app.moments

/**
 * TESTER DIAGNOSTIC: the receiver's two mics arrive as one mic copied to both sides. Android
 * may have opened the USB input in mono and copied it, and which recording mode (audio source)
 * it uses can change that. So on a copy, try the next mode; keep the first that gives two
 * different mics. Pure: the recorder restarts audio and reports what each mode gave.
 */
class SourceProbe(
    /** The modes to try, the usual one first (Android's MediaRecorder.AudioSource values). */
    private val sources: List<Int>,
    /** Full rounds of trying per ride: a receiver that copies on and off doesn't restart audio all ride. */
    private val maxRounds: Int = 2,
) {
    /** The mode to record with now. */
    var current: Int = sources.first()
        private set
    /** Trying a mode and waiting for its verdict. */
    var probing = false
        private set
    private var index = 0
    private var rounds = 0
    private val copied = mutableListOf<Int>()

    sealed interface Step {
        /** Restart audio with [source]. */
        data class Try(val source: Int) : Step
        /** [source] gives two different mics: keep it. */
        data class Keep(val source: Int) : Step
        /** No mode gave two mics ([copied] lists them): back to the usual one, stop trying. */
        data class GiveUp(val copied: List<Int>) : Step
        data object Nothing : Step
    }

    /** The current mode copies one mic to both sides (or gave no verdict in time). */
    fun onCopy(): Step {
        if (!probing) {
            if (rounds >= maxRounds) return Step.Nothing
            rounds++
            probing = true
            copied.clear()
            index = sources.indexOf(current).coerceAtLeast(0)
        }
        copied += current
        index++
        if (index >= sources.size) {
            probing = false
            current = sources.first()
            return Step.GiveUp(copied.toList())
        }
        current = sources[index]
        return Step.Try(current)
    }

    /** The current mode gives two different mics. */
    fun onStereo(): Step {
        if (!probing) return Step.Nothing
        probing = false
        return Step.Keep(current)
    }
}
