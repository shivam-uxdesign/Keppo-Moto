package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.Cutouts
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.StudioStyle
import com.ridetrack.app.studio.StyleCutouts
import com.ridetrack.app.studio.StyleJson
import com.ridetrack.app.studio.Styles
import com.ridetrack.app.studio.TextItem
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A style's "title behind you": offered, never applied on its own, and over the title's time only. */
class StyleCutoutsTest {
    private fun bit(id: String) = Bit("$id#0", id, 20_000, 0, 20_000, 1_000_000, emptyList(), 40.0, 3f)
    private fun plan(offer: Boolean = true) = StudioPlan(
        listOf(ClipSegment(bit("a"), 1_000, 6_000, emptyList(), hook = true), ClipSegment(bit("b"), 0, 4_000, emptyList(), hook = false)),
        Vibe.HYPE,
        texts = listOf(TextItem("t", 500, 2_500, "Sunday run", 0.3f)),
        offerBehind = offer,
    )

    @Test
    fun `offered on the first clip only when the style asks`() {
        assertEquals(0 to "t", StyleCutouts.offer(plan())?.let { it.first to it.second.id })
        assertNull(StyleCutouts.offer(plan(offer = false)))
    }

    @Test
    fun `yes puts the title behind the rider for the title's time, and stops offering`() {
        val p = StyleCutouts.apply(plan(), 0, "t")
        val c = p.segments[0] as ClipSegment
        assertEquals(1_500L..3_500L, Cutouts.span(c))
        assertTrue(p.texts[0].behind)
        assertNull(StyleCutouts.offer(p))
        assertNull(StyleCutouts.offer(StyleCutouts.decline(plan())))
    }

    @Test
    fun `the style's switch is saved and asks for the offer`() {
        val s = StudioStyle("x", "Mine", Vibe.HYPE, titleBehind = true)
        assertTrue(StyleJson.read(StyleJson.write(s))!!.titleBehind)
        assertTrue(Styles.apply(plan(offer = false), s) { "n" }.offerBehind)
    }
}
