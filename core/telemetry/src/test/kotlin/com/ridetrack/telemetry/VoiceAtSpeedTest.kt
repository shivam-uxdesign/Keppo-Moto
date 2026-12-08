package com.ridetrack.telemetry

import com.ridetrack.telemetry.moments.EncodedSample
import com.ridetrack.telemetry.moments.LiveTimeline
import com.ridetrack.telemetry.moments.SpeechGate
import com.ridetrack.telemetry.moments.SpeechGate.Rule
import com.ridetrack.telemetry.moments.VoiceInWind
import com.ridetrack.telemetry.moments.soundFrom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Talking at speed (fit to the 4 Dec ride, 80–110 km/h, made up here: no ride data in the repo).
 * The rider's margin is 20 dB; their two-mic bars are lift 6 dB and high 3 dB.
 */
class VoiceAtSpeedTest {
    private fun rules(above: Float, voice: Float, high: Float? = null, kmh: Float?, bgDb: Float = -50f): Set<Rule> {
        val w = VoiceInWind.wind(bgDb, kmh)
        return SpeechGate.rules(above, VoiceInWind.margin(20f, w), voice, VoiceInWind.voiceMin(w), null, high, 6f, 3f, kmh)
    }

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

    @Test
    fun `just after speeding up, a shout 8 dB over the wind counts without waiting for the background`() {
        // Background still calm (-50 dBFS): before, the margin stayed near 20 dB for 7–8 s.
        assertTrue(Rule.VOICE !in rules(8f, 0.5f, kmh = null))
        assertTrue(Rule.VOICE in rules(8f, 0.5f, kmh = 85f))
    }

    @Test
    fun `fast, a voice the detector is sure of counts at 3 dB over the wind`() {
        // 12:48:35 on 4 Dec: the rider talking, the detector at 0.8, the sound barely over the wind.
        assertEquals(setOf(Rule.VOICE), rules(3.5f, 0.8f, kmh = 100f, bgDb = -20f))
        // Not below 80 km/h, and not when it isn't sure.
        assertTrue(Rule.VOICE !in rules(3.5f, 0.8f, kmh = 60f, bgDb = -50f))
        assertTrue(rules(3.5f, 0.6f, kmh = 100f, bgDb = -20f).isEmpty())
    }

    @Test
    fun `fast, a gust lifting the helmet mic's crisp band alone doesn't count`() {
        // 12:52–12:55 on 4 Dec: wind starts from the high rule, the sound only 1–4 dB over the wind.
        assertTrue(rules(2f, 0.1f, high = 5f, kmh = 100f, bgDb = -20f).isEmpty())
        // Clearly over the wind as well: still counts.
        assertEquals(setOf(Rule.HIGH), rules(6f, 0.1f, high = 5f, kmh = 100f, bgDb = -20f))
        // Slower than 80: the two-mic rule works as before.
        assertEquals(setOf(Rule.HIGH), rules(2f, 0.1f, high = 5f, kmh = 70f, bgDb = -20f))
    }

    @Test
    fun `the gate remembers what started it`() {
        val g = SpeechGate()
        var t = 0L
        while (t < 1_500) {
            g.onLevel(t, 6f, 46, 3f, voice = 0.2f, voiceMin = 0.35f, highLiftDb = if (t > 300) 7f else 1f, speedKmh = 100f)
            t += 46
        }
        assertTrue(g.speaking)
        val h = assertNotNull(g.startHeard)
        assertEquals(setOf(Rule.HIGH), h.rules)
        assertEquals(6f, h.aboveDb)
        assertEquals(7f, h.highLiftDb)
        g.reset()
        assertFalse(g.speaking)
        assertEquals(null, g.startHeard)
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
