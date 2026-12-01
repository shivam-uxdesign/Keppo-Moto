package com.ridetrack.app

import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.studio.MakeMoreRules
import com.ridetrack.app.studio.MomentFilter
import com.ridetrack.app.studio.RideMoment
import com.ridetrack.telemetry.model.RideEventType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MakeMoreRulesTest {
    private fun m(id: String, at: Long, speed: Double?, lines: List<CaptionLine> = emptyList(), types: Set<RideEventType> = emptySet(), dur: Long = 20_000) =
        RideMoment(id, at, at - 10_000, dur, "M$id", lines, speed, types, null, null)

    @Test
    fun `filters find your voice, the fast bits and the stops`() {
        val talk = m("1", 1_000, 10.0, listOf(CaptionLine(2_000, 4_000, "Bhai, bus ko dekho")))
        val fast = m("2", 2_000, 23.0)
        val pull = m("3", 3_000, 9.0, types = setOf(RideEventType.STRONG_ACCELERATION))
        val stop = m("4", 4_000, 0.5)
        val all = listOf(talk, fast, pull, stop)
        val top = 23.0
        fun shown(f: MomentFilter) = all.filter { MakeMoreRules.shows(it, f, top) }.map { it.id }
        assertEquals(listOf("1", "2", "3", "4"), shown(MomentFilter.ALL))
        assertEquals(listOf("1"), shown(MomentFilter.VOICE))
        assertEquals(listOf("2", "3"), shown(MomentFilter.FAST))
        assertEquals(listOf("4"), shown(MomentFilter.STOPS))
    }

    @Test
    fun `a quote is the first sentence, cut short with an ellipsis`() {
        val two = m("1", 0, 5.0, listOf(CaptionLine(0, 1_000, "Ho gaya. Ghar aa gaye finally")))
        assertEquals("“Ho gaya.”", MakeMoreRules.quote(two))
        val long = m("2", 0, 5.0, listOf(CaptionLine(0, 1_000, "this is a really long thing to say on a ride without stopping once")))
        assertEquals("“this is a really long…”", MakeMoreRules.quote(long, 25))
        assertNull(MakeMoreRules.quote(m("3", 0, 5.0)))
    }

    @Test
    fun `a Reel uses what was said with some air, else 6 s around the moment`() {
        val talk = m("1", 50_000, 5.0, listOf(CaptionLine(3_000, 5_000, "a"), CaptionLine(5_500, 7_000, "b")))
        assertEquals(2_700L to 7_350L, MakeMoreRules.window(talk))
        // The moment is 10 s into its clip (the clip starts 10 s before it).
        assertEquals(7_000L to 13_000L, MakeMoreRules.window(m("2", 50_000, 5.0)))
        // Near the clip's end it stays inside the clip.
        val short = m("3", 50_000, 5.0, dur = 11_000)
        val (a, b) = MakeMoreRules.window(short)
        assertTrue(a >= 0 && b <= 11_000 && b - a == 6_000L)
    }

    @Test
    fun `picked parts go in the order they happened, shortened alike to fit 15 s`() {
        val late = m("late", 90_000, 5.0)
        val early = m("early", 10_000, 5.0)
        val third = m("mid", 50_000, 5.0)
        val parts = MakeMoreRules.parts(listOf(late, early, third))
        assertEquals(listOf("early", "mid", "late"), parts.map { it.first.id })
        assertEquals(18_000L, parts.sumOf { it.third - it.second })
        val fit = MakeMoreRules.parts(listOf(late, early, third), maxMs = 15_000)
        assertFalse(fit.sumOf { it.third - it.second } > 15_000)
        assertEquals(listOf(5_000L, 5_000L, 5_000L), fit.map { it.third - it.second })
    }
}
