package com.ridetrack.app

import com.ridetrack.app.studio.AddedClips
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.BitTag
import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.studio.ClipPauses
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.LeftOut
import com.ridetrack.app.studio.StatsSegment
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TitleSegment
import com.ridetrack.app.studio.Vibe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddedClipsTest {
    private fun bit(id: String, inMs: Long, outMs: Long, at: Long = 1_000_000L + inMs, lines: List<CaptionLine> = emptyList(), kmh: Double = 30.0) =
        Bit(id, id.substringBefore('#'), 30_000, inMs, outMs, at, lines, kmh, 3f)

    private val said = listOf(CaptionLine(2_000, 5_000, "chai peete hain"), CaptionLine(6_000, 9_500, "bhai mast weather"))

    @Test
    fun `an added clip keeps its whole sentences and shows them as captions`() {
        // Picked mid-sentence, 3-7 s: it grows to both sentences.
        val f = AddedClips.fit(bit("m1#0", 3_000, 7_000), said)
        assertTrue(f.inMs <= 2_000)
        assertTrue(f.outMs >= 9_500)
        assertEquals(2, f.lines.size)
        assertEquals(2_000 - f.inMs, f.lines[0].startMs)
    }

    @Test
    fun `cuts move onto the sound's pauses, outward more than inward`() {
        val pauses = listOf(1_400L, 5_600L, 10_100L)
        assertEquals(1_400L, ClipPauses.snapStart(1_850, pauses))
        assertEquals(10_100L, ClipPauses.snapEnd(9_750, pauses))
        // Too far: left as it is.
        assertEquals(4_000L, ClipPauses.snapStart(4_000, listOf(1_000L)))
    }

    @Test
    fun `pauses are the quiet stretches between louder parts`() {
        // 20 ms frames: loud 1 s, quiet 300 ms, loud 1 s, quiet 60 ms (too short), loud 1 s.
        val env = FloatArray(50) { -20f } + FloatArray(15) { -50f } + FloatArray(50) { -20f } + FloatArray(3) { -50f } + FloatArray(50) { -20f }
        val p = ClipPauses.pausesOf(env)
        assertEquals(1, p.size)
        assertTrue(p[0] in 1_000L..1_300L)
    }

    @Test
    fun `left out means mostly not shown, even from a clip the reel uses`() {
        val used = bit("m1#0", 0, 4_000)
        val plan = StudioPlan(listOf(ClipSegment(used, 0, 4_000, emptyList(), hook = true)), Vibe.entries.first())
        val again = bit("m1#0b", 500, 3_500)
        val later = bit("m1#1", 10_000, 14_000)
        val other = bit("m2#0", 0, 3_000)
        val left = LeftOut.of(plan, listOf(again, later, other))
        assertEquals(listOf("m1#1", "m2#0").sorted(), left.map { it.id }.sorted())
    }

    @Test
    fun `an added clip goes where it was filmed, or after the selected one`() {
        val a = bit("a#0", 0, 3_000, at = 1_000)
        val b = bit("b#0", 0, 3_000, at = 5_000)
        val c = bit("c#0", 0, 3_000, at = 9_000)
        val plan = StudioPlan(
            listOf(TitleSegment(2_000), ClipSegment(c, 0, 3_000, emptyList(), hook = true), ClipSegment(a, 0, 3_000, emptyList(), hook = false), ClipSegment(c.copy(id = "c#1", atMillis = 12_000), 0, 3_000, emptyList(), hook = false), StatsSegment(1_500)),
            Vibe.entries.first(),
        )
        // Filmed between a (1 s) and the later c (12 s): before that c, after the hook.
        assertEquals(3, LeftOut.position(plan, b, selected = null))
        assertEquals(2, LeftOut.position(plan, b, selected = 1))
    }

    @Test
    fun `a short excited line is a reaction, a fast one is fast`() {
        val r = bit("m#0", 0, 2_000, lines = listOf(CaptionLine(0, 1_500, "Arre wah!")), kmh = 72.0)
        val t = LeftOut.tags(r, lean = false)
        assertTrue(BitTag.REACTION in t && BitTag.FAST in t && BitTag.TALKING in t)
    }
}
