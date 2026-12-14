package com.ridetrack.app

import com.ridetrack.app.moments.DualLayout
import com.ridetrack.app.moments.DualMotion
import com.ridetrack.app.moments.DualPose
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.CamsKey
import com.ridetrack.app.studio.DualPlace
import com.ridetrack.app.studio.Ease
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
        assertEquals(setOf("a" to listOf(CamsKey(0, pop))), StudioCams.wanted(p))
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
        assertEquals(setOf("a" to listOf(CamsKey(0, pop)), "a" to listOf(CamsKey(0, DualLayout()))), StudioCams.wanted(q))
    }

    @Test fun keysDifferByLayout() {
        assertEquals(StudioCams.key("a", pop), StudioCams.key("a", pop.copy()))
        assertNotEquals(StudioCams.key("a", pop), StudioCams.key("a", DualLayout()))
        assertTrue(Regex("dual-[0-9a-f]{8}").matches(StudioCams.made(pop)))
    }

    @Test fun pointsMoveTheCamerasAndCanBeChangedAndTakenOut() {
        // Clip a plays 1 s..5 s of its recording. A point at 3 s: the first also marks the start (1 s).
        var p = StudioCams.set(plan(), 0, pop)
        p = StudioCams.addKey(p, 0, 3_000, DualLayout())
        assertEquals(listOf(CamsKey(1_000, pop), CamsKey(3_000, pop)), (p.segments[0] as ClipSegment).camsKeys)
        // A change with points sets the point at the playhead; elsewhere it adds one.
        p = StudioCams.set(p, 0, DualLayout(), 3_050)
        p = StudioCams.set(p, 0, pop.copy(size = DualLayout.PopSize.S), 4_500)
        val keys = (p.segments[0] as ClipSegment).camsKeys
        assertEquals(listOf(1_000L, 3_050L, 4_500L), keys.map { it.atMs })
        assertEquals(DualLayout(), keys[1].layout)
        assertTrue(StudioCams.made(keys) != StudioCams.made(pop))
        // Taken out down to one: that one becomes the piece's layout.
        p = StudioCams.removeKey(p, 0, 4_500)
        p = StudioCams.removeKey(p, 0, 1_000)
        assertEquals(emptyList<CamsKey>(), (p.segments[0] as ClipSegment).camsKeys)
        assertEquals(DualLayout(), cams(p, 0))
    }

    @Test fun clearingKeepsTheStartAndEveryClipDropsPoints() {
        var p = StudioCams.addKey(StudioCams.set(plan(), 0, pop), 0, 3_000, DualLayout())
        p = StudioCams.set(p, 0, DualLayout(), 3_000)
        assertEquals(pop, cams(StudioCams.clearKeys(p, 0), 0))
        val all = StudioCams.setAll(p, DualLayout()) { true }
        assertTrue((all.segments[0] as ClipSegment).camsKeys.isEmpty())
    }

    @Test fun moveEasesFromOneLayoutToTheNext() {
        val split = DualLayout()
        val pts = listOf(1_000L to split, 3_000L to pop)
        val w = 1080f; val h = 1920f
        assertEquals(DualPose.of(split, w, h), DualMotion.at(pts, 500, w, h))
        assertEquals(DualPose.of(pop, w, h), DualMotion.at(pts, 9_000, w, h))
        val mid = DualMotion.at(pts, 2_000, w, h)
        val front = mid.part("front")!!
        val a = DualPose.of(split, w, h).part("front")!!.box
        val b = DualPose.of(pop, w, h).part("front")!!.box
        // Halfway in time is halfway in place (slow out, slow in is symmetric).
        assertEquals((a.top + b.top) / 2, front.box.top, 1e-4f)
        assertEquals(0.5f, front.round, 1e-4f)
        // The smaller box is on top.
        assertEquals("front", mid.parts.last().camera)
        assertEquals(split, DualMotion.layoutAt(pts, 2_000))
        assertEquals(pop, DualMotion.layoutAt(pts, 3_000))
    }

    @Test fun eachPointSaysHowTheCamerasMoveOn() {
        var p = StudioCams.addKey(StudioCams.set(plan(), 0, DualLayout()), 0, 3_000, DualLayout())
        p = StudioCams.set(p, 0, pop, 3_000)
        val smooth = StudioCams.made((p.segments[0] as ClipSegment).camsKeys)
        // Hold from the start: no move until the next point, then a cut.
        p = StudioCams.easeKey(p, 0, 1_000, Ease.HOLD)
        val keys = (p.segments[0] as ClipSegment).camsKeys
        assertEquals(listOf(Ease.HOLD, Ease.SMOOTH), keys.map { it.ease })
        assertNotEquals(smooth, StudioCams.made(keys))
        val pts = keys.map { it.atMs to it.layout }
        val shape = StudioCams.shape(keys)
        assertEquals(DualPose.of(DualLayout(), 1080f, 1920f), DualMotion.at(pts, 2_900, 1080f, 1920f, shape))
        assertEquals(DualPose.of(pop, 1080f, 1920f), DualMotion.at(pts, 3_000, 1080f, 1920f, shape))
        // Linear: halfway in time is halfway in place, like smooth; ease-in lags behind.
        val inn = StudioCams.shape(keys.map { it.copy(ease = Ease.IN) })
        val a = DualPose.of(DualLayout(), 1080f, 1920f).part("front")!!.box.top
        val b = DualPose.of(pop, 1080f, 1920f).part("front")!!.box.top
        val quarter = DualMotion.at(pts, 2_000, 1080f, 1920f, inn).part("front")!!.box.top
        assertEquals(a + (b - a) * 0.25f, quarter, 1e-3f)
        // Saved and read back with the ease.
        val r = ReelProject(
            id = "r", rideId = null, createdAt = 1, updatedAt = 1, title = "t", series = "", episode = 1, hookLine = "", postCaption = "", story = null,
            options = StudioOptions(), musicUri = null, musicName = null, plan = p, takes = emptyList(), tips = emptyList(), durationMs = p.totalMs,
        )
        assertEquals(r, ReelJson.read(ReelJson.write(r)))
    }

    @Test fun madeVideoPlacesEachCamera() {
        // Pop-up, back full screen: the back camera fills the frame, the front sits in its corner, rounded.
        val pts = listOf(0L to pop)
        val back = DualPlace.frame(pts, "back", 0, 9f / 16f, 1080, 1920, top = false)!!
        assertEquals(listOf(0f, 0f, 1080f, 1920f), back.box.toList())
        assertEquals(0f, back.radius)
        val front = DualPlace.frame(pts, "front", 0, 9f / 16f, 1080, 1920, top = true)!!
        assertTrue(front.radius > 0f && front.box[0] < 540f && front.box[1] + front.box[3] > 1500f)
        assertNull(front.hole)
        // Swapped (the front camera full screen) while the front is the top sequence: the back shows through its pop-up.
        val swapped = listOf(0L to pop.copy(swapped = true))
        val under = DualPlace.frame(swapped, "front", 0, 9f / 16f, 1080, 1920, top = true)!!
        assertTrue(under.hole != null && under.holeRadius > 0f)
        // A 16:9 picture in a tall box is cropped to a band of its width.
        val crop = DualPlace.frame(pts, "back", 0, 16f / 9f, 1080, 1920, top = false)!!.crop
        assertTrue(crop[2] - crop[0] < 0.4f && crop[1] == 0f && crop[3] == 1f)
    }

    @Test fun savedWithTheReel() {
        val keyed = StudioCams.addKey(StudioCams.set(plan(), 0, pop), 0, 3_000, DualLayout())
        val plan = StudioCams.set(keyed, 0, DualLayout(swapped = true, backY = 0.5f), 3_000)
        val p = ReelProject(
            id = "r", rideId = null, createdAt = 1, updatedAt = 1, title = "t", series = "", episode = 1, hookLine = "", postCaption = "", story = null,
            options = StudioOptions(), musicUri = null, musicName = null, plan = plan, takes = emptyList(), tips = emptyList(), durationMs = plan.totalMs,
        )
        val text = ReelJson.write(p)
        assertEquals(p, ReelJson.read(text))
        // The made picture's tag is in the saved edit, so the sweeper keeps it.
        assertTrue(StudioCams.made(StudioCams.motion(plan.segments[0] as ClipSegment)!!) in text)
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
