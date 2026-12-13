package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.ReelChange
import com.ridetrack.app.studio.ReelChange.Ask
import com.ridetrack.app.studio.SpeedShow
import com.ridetrack.app.studio.StatsSegment
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.Styles
import com.ridetrack.app.studio.TrackKind
import com.ridetrack.app.studio.TransitionKind
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReelChangeTest {
    private val styles = Styles.builtIns
    private fun bit(id: String) = Bit("$id#0", id, 10_000, 0, 10_000, 1_000_000, emptyList(), 40.0, 3f)
    private val plan = StudioPlan(
        listOf(ClipSegment(bit("a"), 0, 3_000, emptyList(), hook = true, section = 0), ClipSegment(bit("b"), 0, 3_000, emptyList(), hook = false, section = 1), StatsSegment(1_500)),
        Vibe.VLOG,
    )

    @Test
    fun `the phone understands the look, graphics and sound, and the rest goes to Gemini`() {
        val u = ReelChange.understand("One clip, no cuts and make it Speedtrap, dash speed, no music", styles)
        assertEquals("One clip, no cuts", u.rest)
        assertTrue(u.asks.any { it is Ask.Style && it.style.id == "speedtrap" })
        assertTrue(u.asks.any { it is Ask.Speed && it.show == SpeedShow.DASH })
        assertTrue(u.asks.any { it is Ask.Music && !it.on })
    }

    @Test
    fun `small asks`() {
        fun one(t: String) = ReelChange.understand(t, styles).asks.single()
        assertTrue(one("no captions").let { it is Ask.Captions && !it.on })
        assertTrue(one("captions in English").let { it is Ask.Subtitles && it.lang == "English" })
        assertTrue(one("remove the stats card").let { it is Ask.Stats && !it.on })
        assertTrue(one("no speed").let { it is Ask.Speed && it.show == SpeedShow.OFF })
        assertEquals(Ask.PlainCuts, one("plain cuts"))
        assertEquals(Ask.NextStyle, one("another style"))
        assertEquals(Ask.EngineOnly, one("only the engine"))
        assertTrue(one("music quieter").let { it is Ask.Louder && it.track == TrackKind.MUSIC && it.by < 1f })
        assertEquals(Ask.OtherIdeas, one("show me other ideas"))
        assertEquals("make it funnier", ReelChange.understand("make it funnier", styles).rest)
        // A style only when it's plainly about one.
        assertTrue(ReelChange.understand("clean up my voice", styles).asks.none { it is Ask.Style })
        assertTrue(one("use the Film style").let { it is Ask.Style && it.style.id == "film" })
    }

    @Test
    fun `asks go onto the plan and options`() {
        val asks = ReelChange.understand("plain cuts, no stats, no music, dash speed, no captions", styles).asks
        val (p, o) = ReelChange.apply(plan, StudioOptions(), asks, styles) { "x" }
        assertTrue(p.segments.none { it is StatsSegment })
        assertTrue(TrackKind.MUSIC in p.mix.muted)
        assertTrue(o.speedBadge && o.speedDash)
        assertFalse(o.captions)
        assertTrue(p.segments.drop(1).filterIsInstance<ClipSegment>().all { it.transition?.kind == TransitionKind.CUT })
    }

    @Test
    fun `another style goes to the next one`() {
        val o = Styles.options(StudioOptions(), styles.first())
        val (_, after) = ReelChange.apply(plan, o, listOf(Ask.NextStyle), styles) { "x" }
        assertEquals(styles[1].id, after.styleId)
    }
}
