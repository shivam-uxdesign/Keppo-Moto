package com.ridetrack.telemetry

import com.ridetrack.telemetry.moments.EncodedSample
import com.ridetrack.telemetry.moments.LiveTimeline
import com.ridetrack.telemetry.moments.VoiceInWind
import com.ridetrack.telemetry.moments.soundFrom
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Wind from speed, and where a clip's sound files start.
 */
class VoiceAtSpeedTest {
    @Test
    fun `speed alone says wind, at once`() {
        assertEquals(0f, VoiceInWind.windFromSpeed(null))
        assertEquals(0f, VoiceInWind.windFromSpeed(30f))
        assertEquals(0.5f, VoiceInWind.windFromSpeed(55f))
        assertEquals(1f, VoiceInWind.windFromSpeed(100f))
        // The background hasn't caught up yet (calm), but the bike is at 80: full wind.
        assertEquals(1f, VoiceInWind.wind(-60f, 80f))
        // The background says windier than the speed: it wins.
        assertEquals(1f, VoiceInWind.wind(-20f, 10f))
    }

    private fun s(wall: Long) = EncodedSample(wall, true, ByteArray(1))

    @Test
    fun `every sound file of a clip starts on the frame that holds its first picture`() {
        // Frames every 23.2 ms; the picture starts 10 ms into one of them.
        val frames = (0 until 10).map { s(1_000_000L + it * 23_220L) }
        val from = soundFrom(frames, 1_023_220L + 10_000L)
        assertEquals(1_023_220L, from.first().wallMicros)
        // A picture starting on a frame keeps that frame first.
        assertEquals(1_046_440L, soundFrom(frames, 1_046_440L).first().wallMicros)
    }

    @Test
    fun `a long video's two sound tracks start on the same frame, at 0`() {
        val t = LiveTimeline()
        t.video(1_000_000L, keyFrame = true)
        // The frame that holds the first picture's moment started 10 ms before it.
        assertEquals(0L, t.audio(990_000L))
        assertEquals(0L, t.extra(990_000L))
        assertEquals(13_220L, t.audio(1_013_220L))
        assertEquals(13_220L, t.extra(1_013_220L))
        // Anything earlier than a frame before the picture is left out.
        val u = LiveTimeline()
        u.video(1_000_000L, keyFrame = true)
        assertEquals(null, u.audio(950_000L))
    }
}
