package com.ridetrack.app

import com.ridetrack.app.moments.SoundCheck
import com.ridetrack.app.moments.SoundTips
import com.ridetrack.telemetry.moments.MicReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundTipsTest {
    private fun mic(seconds: Int, hot: Int = 0, drops: Int = 0, dropMs: Int = 0) = MicReport(-3f, -24f, seconds * 48_000, 0, 0, emptyList(), drops, dropMs, hot, seconds)

    @Test
    fun `a clean ride says so`() {
        val t = SoundTips.of(listOf(SoundCheck(0, mic(30), mic(30)), SoundCheck(1, mic(30), mic(30))))
        assertEquals(1, t.size)
        assertFalse(t[0].warn)
        assertTrue(t[0].text.startsWith("Clear"))
        assertTrue(SoundTips.of(emptyList()).isEmpty())
    }

    @Test
    fun `a mic near its limit, and signal drops, each get a tip`() {
        val t = SoundTips.of(listOf(SoundCheck(0, mic(30, hot = 9, drops = 2, dropMs = 900), mic(30)), SoundCheck(1, mic(30, hot = 3, drops = 1, dropMs = 400), null)))
        assertEquals(2, t.size)
        assertTrue(t[0].text.contains("Helmet mic hit its limit in 20%"))
        assertTrue(t[1].text.startsWith("3 short signal drops (1.3 s in all)"))
        assertTrue(t.all { it.warn })
        // One drop: noted, no advice.
        val one = SoundTips.of(listOf(SoundCheck(0, mic(30, drops = 1, dropMs = 100), null)))
        assertFalse(one.single().warn)
        // Too little sound to judge the limit.
        assertTrue(SoundTips.of(listOf(SoundCheck(0, mic(5, hot = 5), null))).single().text.startsWith("Clear"))
    }
}
