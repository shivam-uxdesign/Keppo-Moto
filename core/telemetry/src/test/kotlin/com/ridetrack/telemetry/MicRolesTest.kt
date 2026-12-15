package com.ridetrack.telemetry

import com.ridetrack.telemetry.moments.MicRoleCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MicRolesTest {
    @Test
    fun voiceHeardOnTheEngineSideMeansSwapped() {
        val check = MicRoleCheck()
        // 5 s of talking that only the "Engine" side hears, 1 s heard on the "Voice" side.
        repeat(100) { check.onChunk(50, voice = 0.1f, engine = 0.9f) }
        repeat(20) { check.onChunk(50, voice = 0.8f, engine = 0.1f) }
        assertEquals(MicRoleCheck.Verdict.SWAPPED, check.verdict)
    }

    @Test
    fun theLiveSwapWaitsFor10SecondsOfOneSidedVoice() {
        val check = MicRoleCheck(MicRoleCheck.AUTO_NEED_MILLIS, MicRoleCheck.AUTO_RATIO)
        // 5 s on the Engine side only: the old note's bar, not enough to swap the mics.
        repeat(100) { check.onChunk(50, voice = 0.1f, engine = 0.9f) }
        assertEquals(MicRoleCheck.Verdict.UNKNOWN, check.verdict)
        // 10 s, but with 3 s the other way: not five times as much, still no swap.
        repeat(60) { check.onChunk(50, voice = 0.9f, engine = 0.1f) }
        repeat(100) { check.onChunk(50, voice = 0.1f, engine = 0.9f) }
        assertEquals(MicRoleCheck.Verdict.UNKNOWN, check.verdict)
        // 16 s against 3 s: swapped.
        repeat(120) { check.onChunk(50, voice = 0.1f, engine = 0.9f) }
        assertEquals(MicRoleCheck.Verdict.SWAPPED, check.verdict)
    }

    @Test
    fun voiceOnTheVoiceSideIsRight() {
        val check = MicRoleCheck()
        repeat(100) { check.onChunk(50, voice = 0.9f, engine = 0.2f) }
        assertEquals(MicRoleCheck.Verdict.RIGHT, check.verdict)
    }

    @Test
    fun bothSidesHearingItSaysNothing() {
        val check = MicRoleCheck()
        // A loud voice reaches both mics: no evidence either way.
        repeat(200) { check.onChunk(50, voice = 0.9f, engine = 0.9f) }
        // Engine noise: neither side voice-like.
        repeat(200) { check.onChunk(50, voice = 0.05f, engine = 0.1f) }
        assertEquals(MicRoleCheck.Verdict.UNKNOWN, check.verdict)
    }
}
