package com.ridetrack.app.moments

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player

/**
 * Keeps a clip's engine-mic track (`<clip>.engine.m4a`, its own player) in step with the video.
 *
 * Seeking the engine player every time it drifted a tenth of a second cut its sound out again and
 * again: each seek empties the player and it reloads, a short silence; on long clips or a stuttering
 * video that happened over and over (14 Dec 2026: "sometimes I hear the voice, sometimes audio loss").
 * Now a small drift is evened out by playing the engine track a touch faster or slower, which you
 * can't hear, and only a big one (you moved the slider, the clip looped) is a jump.
 */
class EngineTrackSync {
    private var lastJumpAt = Long.MIN_VALUE / 2

    enum class Step { NOTHING, NORMAL, FASTER, SLOWER, JUMP }

    /** Call often (every 30–100 ms) with the video's player and position. */
    fun keepInStep(video: Player, engine: Player, videoMs: Long, nowMillis: Long = android.os.SystemClock.elapsedRealtime()) {
        // The engine plays only while the video really plays (not while it loads).
        val play = video.playWhenReady && video.playbackState == Player.STATE_READY
        if (engine.playWhenReady != play) engine.playWhenReady = play
        val ready = video.playbackState == Player.STATE_READY && engine.playbackState == Player.STATE_READY
        val step = decide(engine.currentPosition - videoMs, ready, play, nowMillis - lastJumpAt)
        when (step) {
            Step.JUMP -> {
                lastJumpAt = nowMillis
                engine.seekTo(videoMs)
                setSpeed(engine, 1f)
            }
            Step.FASTER -> setSpeed(engine, 1f + NUDGE)
            Step.SLOWER -> setSpeed(engine, 1f - NUDGE)
            Step.NORMAL -> setSpeed(engine, 1f)
            Step.NOTHING -> Unit
        }
    }

    /** The video moved by hand (slider, loop to the start): the engine follows at once. */
    fun follow(engine: Player, videoMs: Long, nowMillis: Long = android.os.SystemClock.elapsedRealtime()) {
        lastJumpAt = nowMillis
        engine.seekTo(videoMs)
        setSpeed(engine, 1f)
    }

    private fun setSpeed(engine: Player, speed: Float) {
        if (engine.playbackParameters.speed != speed) engine.playbackParameters = PlaybackParameters(speed)
    }

    companion object {
        /** Drift (ms) under which nothing is done; over it, the engine plays a touch faster or slower. */
        const val CLOSE_MS = 40L
        /** Drift (ms) that's a jump: too far to even out by speed. */
        const val JUMP_MS = 600L
        /** At most one jump in this long, so a player that's still settling isn't jumped again and again. */
        const val JUMP_EVERY_MS = 1_500L
        /** 4% faster or slower: 40 ms of drift evens out in about a second, and you can't hear it. */
        const val NUDGE_PERCENT = 4
        private const val NUDGE = NUDGE_PERCENT / 100f

        /** [driftMs]: engine position minus the video's (positive = the engine is ahead). Pure. */
        fun decide(driftMs: Long, ready: Boolean, playing: Boolean, sinceJumpMs: Long): Step {
            val far = kotlin.math.abs(driftMs)
            return when {
                // Paused: line them up quietly (nothing to hear), but not while either loads.
                !playing -> if (ready && far > CLOSE_MS && sinceJumpMs >= JUMP_EVERY_MS) Step.JUMP else Step.NORMAL
                !ready -> Step.NOTHING
                far > JUMP_MS -> if (sinceJumpMs >= JUMP_EVERY_MS) Step.JUMP else Step.NOTHING
                far > CLOSE_MS -> if (driftMs > 0) Step.SLOWER else Step.FASTER
                else -> Step.NORMAL
            }
        }
    }
}
