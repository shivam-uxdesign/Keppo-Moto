package com.ridetrack.telemetry

import com.ridetrack.telemetry.moments.VoiceGate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoiceGateTest {
    private val chunk = 46L

    /** Feeds chunks (voice, crisp, level) at [kmh]; returns whether it was speaking after each. */
    private fun VoiceGate.feed(n: Int, from: Long, kmh: Float?, voice: Float = 0f, crisp: Float? = -15f, level: Float = -30f): List<Boolean> =
        List(n) { i -> onLevel(from + i * chunk, chunk, voice, crisp, level, kmh) }

    @Test
    fun `the bar follows the speed in 10 km per hour bands, gliding between them`() {
        assertEquals(-4.5f, VoiceGate.barDb(null))
        assertEquals(-4.5f, VoiceGate.barDb(0f))
        assertEquals(-4.5f, VoiceGate.barDb(5f))
        assertEquals(-4.75f, VoiceGate.barDb(10f), 0.001f)
        assertEquals(-6.5f, VoiceGate.barDb(35f), 0.001f)
        assertEquals(-7.5f, VoiceGate.barDb(65f), 0.001f)
        assertEquals(-8f, VoiceGate.barDb(95f))
        assertEquals(-8f, VoiceGate.barDb(130f))
        // Never higher at a faster speed: wind only grows.
        (0..120).map { VoiceGate.barDb(it.toFloat()) }.zipWithNext().forEach { (a, b) -> assertTrue(b <= a + 1e-6f) }
    }

    @Test
    fun `crisp talking at speed starts a video within a second, and wind does not`() {
        val g = VoiceGate()
        // Wind at 80 km/h: a deep roar, the crisp band far under the level.
        assertFalse(g.feed(100, 0, 80f, crisp = -13f).any { it })
        // Singing in it: crisp at -7 dB (over the -8 dB bar at speed), the detector deaf to it.
        val sing = g.feed(30, 100 * chunk, 80f, crisp = -7f)
        assertTrue(sing.last())
        assertTrue(sing.indexOf(true) <= 22)
        assertEquals(setOf(VoiceGate.Rule.CRISP), g.startHeard?.rules)
    }

    @Test
    fun `the same crispness stopped is not enough, the voice detector is`() {
        val g = VoiceGate()
        assertFalse(g.feed(60, 0, 0f, crisp = -7f).any { it })
        assertTrue(g.feed(30, 60 * chunk, 0f, voice = 0.9f, crisp = -7f).last())
        assertTrue(VoiceGate.Rule.VOICE in g.startHeard!!.rules)
    }

    @Test
    fun `natural pauses keep it going, a few seconds of quiet end it`() {
        val g = VoiceGate()
        g.feed(30, 0, 60f, crisp = -5f)
        assertTrue(g.speaking)
        // 0.8 s pause between sentences.
        assertTrue(g.feed(17, 30 * chunk, 60f, crisp = -14f).all { it })
        g.feed(10, 47 * chunk, 60f, crisp = -5f)
        assertTrue(g.speaking)
        assertFalse(g.feed(40, 57 * chunk, 60f, crisp = -14f).last())
    }

    @Test
    fun `a silent mic never counts, so a call ending can't start a video`() {
        val g = VoiceGate()
        // A call: the receiver sends digital silence; its crisp ratio is noise.
        assertFalse(g.feed(200, 0, 0f, voice = 0.9f, crisp = 0f, level = -95f).any { it })
        assertEquals(0f, g.share)
        assertNull(VoiceGate.crispDb(-90f, -95f))
        assertTrue(VoiceGate.rules(0.9f, 0f, -6f, -85f).isEmpty())
        // The call ends to plain road noise: still quiet.
        assertFalse(g.feed(40, 200 * chunk, 0f, crisp = -12f).any { it })
    }

    @Test
    fun `the voice model alone decides when it runs, never on a silent mic`() {
        // Crisp and voice would both count; the model says no.
        assertTrue(VoiceGate.rules(0.9f, 0f, -7.5f, -40f, model = 0.2f).isEmpty())
        assertEquals(setOf(VoiceGate.Rule.MODEL), VoiceGate.rules(0.1f, -15f, -7.5f, -40f, model = 0.8f))
        assertTrue(VoiceGate.rules(0.1f, -15f, -7.5f, -95f, model = 0.9f).isEmpty())
        // Not running: the old checks.
        assertEquals(setOf(VoiceGate.Rule.VOICE), VoiceGate.rules(0.9f, -15f, -7.5f, -40f, model = null))
        val g = VoiceGate()
        var on = false
        repeat(30) { i -> on = g.onLevel(i * 46L, 46, 0.1f, -15f, -40f, 80f, model = 0.9f) }
        assertTrue(on)
        assertEquals(setOf(VoiceGate.Rule.MODEL), g.startHeard?.rules)
    }

    @Test
    fun `the meter's share and mark follow the check`() {
        val g = VoiceGate()
        assertEquals(0.6f, g.shareNeeded, 0.001f)
        g.feed(11, 0, 60f, crisp = -5f)
        assertTrue(g.share in 0.45f..0.55f)
        g.feed(20, 11 * chunk, 60f, crisp = -5f)
        assertTrue(g.speaking)
        assertEquals(0.15f, g.shareNeeded, 0.001f)
        assertNotNull(g.lastSpeechMillis)
        g.reset()
        assertEquals(0f, g.share)
        assertFalse(g.speaking)
    }

    @Test
    fun `the sensitivity shifts the bar`() {
        val g = VoiceGate()
        // -8.5 dB at speed: under Strictest's -8 bar, over Most sensitive's -10.
        assertFalse(List(30) { i -> g.onLevel(i * chunk, chunk, 0f, -8.5f, -30f, 80f, 0f) }.any { it })
        val h = VoiceGate()
        assertTrue(List(30) { i -> h.onLevel(i * chunk, chunk, 0f, -8.5f, -30f, 80f, -2f) }.last())
    }
}
