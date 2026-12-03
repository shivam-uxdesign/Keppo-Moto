package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.ClipTools
import com.ridetrack.app.studio.Cutout
import com.ridetrack.app.studio.Cutouts
import com.ridetrack.app.studio.Edges
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TimelineEdits
import com.ridetrack.app.studio.TimelinePick
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A cutout over part of its clip: kept in the clip's own file time through trims, speed, slips and splits. */
class CutoutRangeTest {
    private fun bit(id: String) = Bit("$id#0", id, 20_000, 0, 20_000, 1_000_000, emptyList(), 40.0, 3f)
    private fun plan(cut: Cutout? = Cutout()) = StudioPlan(
        listOf(ClipSegment(bit("a"), 2_000, 6_000, emptyList(), hook = false, cutout = cut), ClipSegment(bit("b"), 0, 4_000, emptyList(), hook = false)),
        Vibe.HYPE,
    )
    private fun clip(p: StudioPlan, i: Int = 0) = p.segments[i] as ClipSegment

    @Test
    fun `a cutout trimmed to 2 s covers only that part`() {
        val p = Edges.trim(plan(), TimelinePick.Cutout(0), false, -4_000)
        assertEquals(2_000L..4_000L, Cutouts.span(clip(p)))
        assertTrue(Cutouts.activeAt(clip(p), 3_000))
        assertTrue(!Cutouts.activeAt(clip(p), 4_500))
        // Never under 0.3 s, never past the clip.
        assertEquals(2_000L..2_300L, Cutouts.span(clip(Edges.trim(p, TimelinePick.Cutout(0), false, -9_000))))
        assertEquals(2_000L..8_000L, Cutouts.span(clip(Edges.trim(p, TimelinePick.Cutout(0), false, 60_000))))
        // Reaching the edge again, it follows the clip's edge (saved as whole).
        assertNull(clip(Edges.trim(p, TimelinePick.Cutout(0), false, 60_000)).cutout!!.toMs)
    }

    @Test
    fun `sped up 2x it covers the same moment, and its block halves`() {
        val p = Edges.trim(plan(), TimelinePick.Cutout(0), true, 1_000)
        val q = Cutouts.clampAll(ClipTools.speed(p, 0, 2f))
        assertEquals(Cutouts.span(clip(p)), Cutouts.span(clip(q)))
        assertEquals(Edges.reelOf(clip(p), 3_000) / 2, Edges.reelOf(clip(q), 3_000))
    }

    @Test
    fun `split gives each half its part, a trim takes away what's outside`() {
        val p = Cutouts.clampAll(plan(Cutout(fromMs = 3_000, toMs = 6_000)))
        val s = Cutouts.clampAll(TimelineEdits.split(p, 2_000))
        assertEquals(3_000L..4_000L, Cutouts.span(clip(s, 0)))
        assertEquals(4_000L..6_000L, Cutouts.span(clip(s, 1)))
        // Trimmed so its part is gone: the cutout goes.
        val t = Cutouts.clampAll(TimelineEdits.trimEnd(p, 0, -5_500))
        assertNull(clip(t).cutout)
        // Slipped later in the file: what's still inside is kept.
        val sl = Cutouts.clampAll(ClipTools.slip(p, 0, 3_500))
        assertEquals(5_500L..6_000L, Cutouts.span(clip(sl)))
    }

    @Test
    fun `deleting the clip takes its cutout, and the range is saved`() {
        val p = Cutouts.clampAll(plan(Cutout(fromMs = 3_000, toMs = 6_000)))
        assertEquals(0, Cutouts.count(TimelineEdits.delete(p, 0)))
        val back = Cutouts.fromJson(Cutouts.toJson(clip(p).cutout!!))
        assertEquals(3_000L, back.fromMs)
        assertEquals(6_000L, back.toMs)
        assertNull(Cutouts.fromJson(Cutouts.toJson(Cutout())).fromMs)
    }
}
