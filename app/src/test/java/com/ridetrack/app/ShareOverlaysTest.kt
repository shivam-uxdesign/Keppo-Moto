package com.ridetrack.app

import com.ridetrack.app.share.MomentField
import com.ridetrack.app.share.MomentLayout
import com.ridetrack.app.share.ShareStyle
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.Overlays
import com.ridetrack.app.studio.ReelJson
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.StatsSegment
import com.ridetrack.app.studio.StickerKind
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame

class ShareOverlaysTest {
    private val bit = Bit("m@0", "m", 10_000, 0, 10_000, 0, emptyList(), 40.0, 3f)
    private val plan = StudioPlan(listOf(ClipSegment(bit, 0, 6_000, emptyList(), hook = true), ClipSegment(bit, 0, 500, emptyList(), hook = false, tail = true)), Vibe.HYPE)

    @Test
    fun `a live design turns the speed badge off so the speed shows once`() {
        val o = Overlays.live(StudioOptions(speedBadge = true), MomentLayout.HUD)
        assertEquals(MomentLayout.HUD, o.live)
        assertFalse(o.speedBadge)
        assertNull(Overlays.live(o, null).live)
    }

    @Test
    fun `a live design keeps at least one detail`() {
        var o = StudioOptions(liveFields = setOf(MomentField.SPEED, MomentField.LEAN))
        o = Overlays.liveField(o, MomentField.LEAN)
        assertEquals(setOf(MomentField.SPEED), o.liveFields)
        assertSame(o, Overlays.liveField(o, MomentField.SPEED))
        assertEquals(setOf(MomentField.SPEED, MomentField.MAP), Overlays.liveField(o, MomentField.MAP).liveFields)
    }

    @Test
    fun `the end card sits before the loop, or over the stats card`() {
        val p = Overlays.endCard(plan, ShareStyle.SOLID, "c")
        val card = p.stickers.single()
        assertEquals(StickerKind.CARD, card.kind)
        assertEquals(3_000L to 6_000L, card.startMs to card.endMs)
        assertEquals(ShareStyle.SOLID, Overlays.endCardOf(p))
        val withStats = Overlays.stats(plan, true)
        val s = Overlays.endCard(withStats, ShareStyle.PASS, "d").stickers.single()
        val at = withStats.segments.indexOfFirst { it is StatsSegment }
        assertEquals(withStats.startOf(at), s.startMs)
        assertEquals(ShareStyle.PASS, Overlays.endCardOf(Overlays.endCard(withStats, ShareStyle.PASS, "d")))
    }

    @Test
    fun `a card added mid-Reel is not the end card, and its design changes`() {
        val p = Overlays.addCard(plan, ShareStyle.CORNER, 1_000, "c")
        assertEquals(1_000L to 4_000L, p.stickers.single().let { it.startMs to it.endMs })
        assertNull(Overlays.endCardOf(p))
        assertEquals(ShareStyle.TRACE.name, Overlays.cardStyle(p, "c", ShareStyle.TRACE).stickers.single().text)
    }

    @Test
    fun `live designs and ride cards are kept with the Reel, and older Reels have none`() {
        val o = StudioOptions(live = MomentLayout.BAR, liveFields = setOf(MomentField.SPEED, MomentField.G_FORCE))
        val p = Overlays.addCard(plan, ShareStyle.HEADLINE, 0, "c")
        val r = ReelProject("r", null, 0, 0, "t", "", 1, "", "", null, o, null, null, p, emptyList(), emptyList(), 1_000)
        val back = ReelJson.read(ReelJson.write(r))!!
        assertEquals(MomentLayout.BAR, back.options.live)
        assertEquals(setOf(MomentField.SPEED, MomentField.G_FORCE), back.options.liveFields)
        assertEquals(ShareStyle.HEADLINE.name, back.plan.stickers.single { it.kind == StickerKind.CARD }.text)
        assertNull(ReelJson.readOptionsJson("""{"vibe":"HYPE"}""").live)
        assertEquals(MomentField.DEFAULT, ReelJson.readOptionsJson("""{"vibe":"HYPE"}""").liveFields)
    }

    @Test
    fun `the Live row's eye is kept with the Reel, and older Reels show it`() {
        val r = ReelProject("r", null, 0, 0, "t", "", 1, "", "", null, StudioOptions(live = MomentLayout.BAR, liveHidden = true), null, null, plan, emptyList(), emptyList(), 1_000)
        assertEquals(true, ReelJson.read(ReelJson.write(r))!!.options.liveHidden)
        assertEquals(false, ReelJson.readOptionsJson("""{"vibe":"HYPE"}""").liveHidden)
    }
}
