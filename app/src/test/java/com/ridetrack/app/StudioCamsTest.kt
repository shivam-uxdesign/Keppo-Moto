package com.ridetrack.app

import com.ridetrack.app.moments.DualLayout
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.ReelJson
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.StatsSegment
import com.ridetrack.app.studio.StudioCams
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.StudioSweeper
import com.ridetrack.app.studio.TimelineEdits
import com.ridetrack.app.studio.Vibe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StudioCamsTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun bit(id: String) = Bit("$id#0", id, 10_000, 0, 10_000, 1_000_000, emptyList(), 40.0, 3f)

    /** Clip a (both cameras), clip b (one camera), stats. */
    private fun plan() = StudioPlan(
        listOf(ClipSegment(bit("a"), 1_000, 4_000, emptyList(), hook = true), ClipSegment(bit("b"), 0, 3_000, emptyList(), hook = false), StatsSegment(1_500)),
        Vibe.HYPE,
    )

    private val pop = DualLayout(mode = DualLayout.Mode.POP, size = DualLayout.PopSize.L, corner = DualLayout.Corner.BOTTOM_LEFT)

    private fun cams(p: StudioPlan, i: Int) = (p.segments[i] as ClipSegment).cams

    @Test fun aPieceGetsItsOwnLayoutAndTheOthersStay() {
        val p = StudioCams.set(plan(), 0, pop)
        assertEquals(pop, cams(p, 0))
        assertNull(cams(p, 1))
        assertEquals(setOf("a" to pop), StudioCams.wanted(p))
        // Not a clip: nothing changes.
        assertEquals(p, StudioCams.set(p, 2, DualLayout()))
    }

    @Test fun everyBothCameraClipOnly() {
        val p = StudioCams.setAll(plan(), pop) { it == "a" }
        assertEquals(pop, cams(p, 0))
        assertNull(cams(p, 1))
    }

    @Test fun splittingKeepsTheLayoutSoEachPartCanChange() {
        val p = TimelineEdits.split(StudioCams.set(plan(), 0, pop), 2_000)
        assertEquals(pop, cams(p, 0))
        assertEquals(pop, cams(p, 1))
        val q = StudioCams.set(p, 1, DualLayout())
        assertEquals(setOf("a" to pop, "a" to DualLayout()), StudioCams.wanted(q))
    }

    @Test fun keysDifferByLayout() {
        assertEquals(StudioCams.key("a", pop), StudioCams.key("a", pop.copy()))
        assertNotEquals(StudioCams.key("a", pop), StudioCams.key("a", DualLayout()))
        assertTrue(Regex("dual-[0-9a-f]{8}").matches(StudioCams.made(pop)))
    }

    @Test fun savedWithTheReel() {
        val plan = StudioCams.set(plan(), 0, pop.copy(swapped = true, backY = 0.5f))
        val p = ReelProject(
            id = "r", rideId = null, createdAt = 1, updatedAt = 1, title = "t", series = "", episode = 1, hookLine = "", postCaption = "", story = null,
            options = StudioOptions(), musicUri = null, musicName = null, plan = plan, takes = emptyList(), tips = emptyList(), durationMs = plan.totalMs,
        )
        val text = ReelJson.write(p)
        assertEquals(p, ReelJson.read(text))
        // The made picture's tag is in the saved edit, so the sweeper keeps it.
        assertTrue(StudioCams.made(cams(plan, 0)!!) in text)
    }

    @Test fun sweeperKeepsPicturesAnEditUses() {
        val now = 100L * 24 * 3600 * 1000
        val old = now - StudioSweeper.MIN_AGE_MS - 1
        fun file(path: String, text: String = "x") = File(tmp.root, path).apply { parentFile!!.mkdirs(); writeText(text); setLastModified(old) }
        val tag = StudioCams.made(pop)
        val used = file("moments/ride1/clip1.$tag.mp4")
        val unused = file("moments/ride1/clip1.dual-0badf00d.mp4")
        val own = file("moments/ride1/clip1.dual.mp4")
        val clip = file("moments/ride1/clip1.mp4")
        file("reels/abc/project.json", text = """{"camsTag":"$tag"}""")
        assertEquals(1, StudioSweeper.sweep(tmp.root, now))
        assertTrue(used.exists()); assertTrue(own.exists()); assertTrue(clip.exists())
        assertFalse(unused.exists())
    }
}
