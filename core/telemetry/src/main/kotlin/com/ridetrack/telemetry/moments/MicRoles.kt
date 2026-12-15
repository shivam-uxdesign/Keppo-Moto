package com.ridetrack.telemetry.moments

/**
 * Which receiver side really carries the voice, from the voice detector run on both sides.
 * Talking shows up as voice-like on the helmet mic and hardly on the back-seat mic, so when the
 * "Engine" side keeps hearing a voice the "Voice" side doesn't, the two are set the wrong way
 * round (the helmet transmitter is on the other channel). The app then swaps them itself, live,
 * once it is sure ([AUTO_NEED_MILLIS], [AUTO_RATIO]: 14 Dec 2026, a swapped ride heard 492 s of voice
 * on the Engine side only and 1 s the other way), and offers Undo. Pure; fed with each chunk.
 */
class MicRoleCheck(
    private val needMillis: Long = 4_000L,
    private val ratio: Double = 3.0,
) {
    enum class Verdict { UNKNOWN, RIGHT, SWAPPED }

    /** Time a voice was heard on the Voice side only, and on the Engine side only. */
    var onVoiceMillis: Long = 0
        private set
    var onEngineMillis: Long = 0
        private set

    /** [voice] and [engine]: each side's voice probability (0..1) for a chunk [chunkMillis] long. */
    fun onChunk(chunkMillis: Long, voice: Float, engine: Float): Verdict {
        if (voice >= SURE && engine < UNSURE) onVoiceMillis += chunkMillis
        if (engine >= SURE && voice < UNSURE) onEngineMillis += chunkMillis
        return verdict
    }

    val verdict: Verdict
        get() = when {
            onEngineMillis >= needMillis && onEngineMillis >= ratio * onVoiceMillis -> Verdict.SWAPPED
            onVoiceMillis >= needMillis && onVoiceMillis >= ratio * onEngineMillis -> Verdict.RIGHT
            else -> Verdict.UNKNOWN
        }

    fun reset() {
        onVoiceMillis = 0
        onEngineMillis = 0
    }

    companion object {
        private const val SURE = 0.6f
        private const val UNSURE = 0.3f
        /** How much one-sided voice the live swap waits for: 10 s, five times the other side. */
        const val AUTO_NEED_MILLIS = 10_000L
        const val AUTO_RATIO = 5.0
    }
}
