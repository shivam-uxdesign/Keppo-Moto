package com.ridetrack.app

import com.ridetrack.app.moments.EngineTrackSync
import com.ridetrack.app.moments.EngineTrackSync.Step
import kotlin.test.Test
import kotlin.test.assertEquals

class EngineTrackSyncTest {
    private fun decide(drift: Long, ready: Boolean = true, playing: Boolean = true, sinceJump: Long = 10_000) =
        EngineTrackSync.decide(drift, ready, playing, sinceJump)

    @Test
    fun aSmallDriftIsEvenedOutBySpeedNotAJump() {
        // 120 ms used to be a seek, and a cut in the sound; now the engine track just catches up.
        assertEquals(Step.SLOWER, decide(120))
        assertEquals(Step.FASTER, decide(-120))
        assertEquals(Step.SLOWER, decide(500))
    }

    @Test
    fun inStepPlaysAtNormalSpeed() {
        assertEquals(Step.NORMAL, decide(20))
        assertEquals(Step.NORMAL, decide(-40))
    }

    @Test
    fun aBigDriftJumpsButNotAgainAndAgain() {
        assertEquals(Step.JUMP, decide(2_000))
        // Just jumped: the player is still settling, leave it.
        assertEquals(Step.NOTHING, decide(2_000, sinceJump = 300))
    }

    @Test
    fun nothingWhileEitherLoads() {
        assertEquals(Step.NOTHING, decide(2_000, ready = false))
        assertEquals(Step.NOTHING, decide(200, ready = false))
    }

    @Test
    fun pausedLinesUpQuietly() {
        assertEquals(Step.JUMP, decide(200, playing = false))
        assertEquals(Step.NORMAL, decide(10, playing = false))
        assertEquals(Step.NORMAL, decide(200, ready = false, playing = false))
    }
}
