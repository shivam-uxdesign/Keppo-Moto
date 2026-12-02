package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.Overlays
import com.ridetrack.app.studio.SpeedShow
import com.ridetrack.app.studio.StatsSegment
import com.ridetrack.app.studio.StickerKind
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.StudioStyle
import com.ridetrack.app.studio.Styles
import com.ridetrack.app.studio.TitleSegment
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OverlaysTest {
    private val bit = Bit("m@0", "m", 10_000, 0, 10_000, 0, emptyList(), 40.0, 3f)
    private val plan = StudioPlan(listOf(ClipSegment(bit, 0, 6_000, emptyList(), hook = true), ClipSegment(bit, 0, 500, emptyList(), hook = false, tail = true)), Vibe.HYPE)
    private var n = 0
    private val id = { "s${n++}" }

    @Test
    fun `the speed shows one way at a time`() {
        val (gauge, o1) = Overlays.speed(plan, StudioOptions(speedBadge = true), SpeedShow.GAUGE, id)
        assertEquals(1, gauge.stickers.count { it.kind == StickerKind.SPEED })
        assertFalse(o1.speedBadge)
        assertEquals(SpeedShow.GAUGE, Overlays.of(gauge, o1).speed)
        val (badge, o2) = Overlays.speed(gauge, o1, SpeedShow.BADGE, id)
        assertTrue(badge.stickers.none { it.kind == StickerKind.SPEED })
        assertEquals(SpeedShow.BADGE, Overlays.of(badge, o2).speed)
        val (off, o3) = Overlays.speed(badge, o2, SpeedShow.OFF, id)
        assertEquals(SpeedShow.OFF, Overlays.of(off, o3).speed)
    }

    @Test
    fun `cards come and go in their places`() {
        val withBoth = Overlays.stats(Overlays.title(plan, true), true)
        assertTrue(withBoth.segments.first() is TitleSegment)
        // The stats card goes before the loop back to the start.
        assertTrue(withBoth.segments[withBoth.segments.lastIndex - 1] is StatsSegment)
        val none = Overlays.stats(Overlays.title(withBoth, false), false)
        assertEquals(plan.segments.size, none.segments.size)
        assertTrue(Overlays.lean(plan, true, id).stickers.any { it.kind == StickerKind.LEAN })
    }

    @Test
    fun `a style changes the look, never what's on the video`() {
        val speedtrap = StudioStyle("speedtrap", "Speedtrap", Vibe.SPEEDTRAP, builtIn = true, speedBadge = true, map = true, outro = true, watermark = true)
        val native = StudioStyle("native", "Native", Vibe.NATIVE, builtIn = true, speedBadge = false, map = false, outro = false, watermark = false)
        val mine = StudioOptions(speedBadge = false, map = false, watermark = true, outro = true)
        val a = Styles.options(mine, speedtrap)
        assertEquals(Vibe.SPEEDTRAP, a.vibe)
        assertEquals(listOf(false, false, true, true), listOf(a.speedBadge, a.map, a.watermark, a.outro))
        val b = Styles.options(StudioOptions(speedBadge = true), native)
        assertTrue(b.speedBadge)
        val gauge = Overlays.speed(plan, mine, SpeedShow.GAUGE, id).first
        assertEquals(1, Styles.apply(gauge, native.copy(speedSticker = false)) { "x" }.stickers.count { it.kind == StickerKind.SPEED })
    }
}
