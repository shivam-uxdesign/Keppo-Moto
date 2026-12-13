package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.EditStyle
import com.ridetrack.app.studio.EditSuggestions
import com.ridetrack.app.studio.JumpCuts
import com.ridetrack.app.studio.ScriptShot
import com.ridetrack.app.studio.Section
import com.ridetrack.app.studio.SectionKind
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TrimView
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EditStyleTest {
    private fun sec(vararg shots: ScriptShot) = Section(SectionKind.PEAK, "take", shots.toList())

    @Test
    fun `one clip is a One take, many short shots a Montage, else a Story`() {
        assertEquals(EditStyle.ONE_TAKE, EditStyle.guess(listOf(sec(ScriptShot("c1", 0, 4_000)), sec(ScriptShot("c1", 6_000, 9_000)))))
        assertEquals(EditStyle.MONTAGE, EditStyle.guess(listOf(sec(*Array(6) { ScriptShot("c$it", 0, 2_000) }))))
        assertEquals(EditStyle.STORY, EditStyle.guess(listOf(sec(ScriptShot("c1", 0, 5_000), ScriptShot("c2", 0, 6_000)))))
        assertEquals(EditStyle.ONE_TAKE, EditStyle.of("one take"))
        assertEquals(EditStyle.MONTAGE, EditStyle.of("MONTAGE"))
    }

    @Test
    fun `a One take only loses dead air, not short pauses or umms`() {
        val lines = listOf(CaptionLine(0, 1_000, "Bhai"), CaptionLine(2_100, 2_400, "umm"), CaptionLine(2_500, 3_500, "dekho"), CaptionLine(5_500, 6_500, "ho gaya"))
        assertEquals(3, JumpCuts.ranges(0, 7_000, lines).size)
        assertEquals(2, JumpCuts.ranges(0, 7_000, lines, pauseMs = JumpCuts.DEAD_AIR_MS, fillers = false).size)
    }

    @Test
    fun `suggested jump cuts say why, and cutting them keeps the words`() {
        val lines = listOf(CaptionLine(0, 1_000, "Bhai bus ko"), CaptionLine(2_400, 3_400, "dekho yaar"))
        val bit = Bit("m1@0", "m1", 10_000, 0, 4_000, 1_000_000, lines, 40.0, 3f)
        val plan = StudioPlan(listOf(ClipSegment(bit, 0, 4_000, lines, hook = true)), Vibe.HYPE)
        val cuts = EditSuggestions.cuts(plan)
        assertEquals(1, cuts.size)
        assertEquals("1.1 s pause", cuts.single().why)
        val after = EditSuggestions.apply(plan, cuts.single())
        val clips = after.segments.filterIsInstance<ClipSegment>()
        assertEquals(2, clips.size)
        assertTrue(after.totalMs < plan.totalMs)
        assertEquals(listOf("Bhai bus ko", "dekho yaar"), clips.flatMap { c -> c.lines.map { it.text } })
        assertTrue(EditSuggestions.cuts(after).isEmpty())
    }

    @Test
    fun `the trim view shows the kept part and the words in the whole recording`() {
        val lines = listOf(CaptionLine(500, 1_500, "Bhai"))
        val bit = Bit("m1@0", "m1", 20_000, 4_000, 9_000, 1_000_000, lines, 40.0, 3f)
        val seg = ClipSegment(bit, 4_000, 5_000, lines, hook = true)
        assertEquals(4_000L..9_000L, TrimView.kept(seg))
        assertEquals(listOf(4_500L..5_500L), TrimView.words(seg))
        // A tenth of the bar is a tenth of the recording.
        assertEquals(2_000L, TrimView.startDelta(seg, 0.1f))
    }
}
