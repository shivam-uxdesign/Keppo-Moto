package com.ridetrack.app

import com.ridetrack.app.studio.Adjust
import com.ridetrack.app.studio.AdjustItem
import com.ridetrack.app.studio.AdjustTarget
import com.ridetrack.app.studio.Adjusts
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.ClipTools
import com.ridetrack.app.studio.CurveChannel
import com.ridetrack.app.studio.CurvePoint
import com.ridetrack.app.studio.Ease
import com.ridetrack.app.studio.Edges
import com.ridetrack.app.studio.ItemPoints
import com.ridetrack.app.studio.ReelJson
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TextItem
import com.ridetrack.app.studio.TimelinePick
import com.ridetrack.app.studio.TrackEdits
import com.ridetrack.app.studio.Vibe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Points for video on top (turn, opacity), crop by hand, and Adjust over time. */
class MorePointsTest {
    private fun bit(id: String) = Bit("$id#0", id, 10_000, 0, 10_000, 1_000_000, emptyList(), 40.0, 3f)
    private fun plan() = StudioPlan(listOf(ClipSegment(bit("a"), 0, 10_000, emptyList(), hook = true)), Vibe.HYPE)
    private fun project(plan: StudioPlan) = ReelProject(
        id = "r", rideId = null, createdAt = 1, updatedAt = 1, title = "t", series = "", episode = 1, hookLine = "", postCaption = "", story = null,
        options = StudioOptions(), musicUri = null, musicName = null, plan = plan, takes = emptyList(), tips = emptyList(), durationMs = plan.totalMs,
    )

    @Test fun videoOnTopTurnsAndFadesBetweenPoints() {
        var p = TrackEdits.addLayer(plan(), bit("road"), 0, "l")
        // No points: turn and opacity are the layer's own.
        p = TrackEdits.turnLayer(p, "l", 350f, 1_000)
        assertEquals(350f, p.layers.single().rotation, 1e-3f)
        p = TrackEdits.addKey(p, "l", 2_000)
        p = TrackEdits.turnLayer(p, "l", 20f, 2_000)
        p = TrackEdits.fadeLayer(p, "l", 0f, 2_000)
        val l = p.layers.single()
        assertEquals(350f, l.rotation, 1e-3f) // the layer itself stays
        val mid = TrackEdits.keyAt(l, 1_000)
        // 350° to 10° the short way: through 0.
        assertEquals(0f, mid.rotation % 360f, 1e-3f)
        assertEquals(0.5f, mid.opacity, 1e-3f)
        // Hold: no change until the next point.
        val held = TrackEdits.easeKey(p, "l", 0, Ease.HOLD).layers.single()
        assertEquals(1f, TrackEdits.keyAt(held, 1_900).opacity, 1e-3f)
        assertEquals(project(p), ReelJson.read(ReelJson.write(project(p))))
    }

    @Test fun cropMovesByHandBetweenPoints() {
        // A crop (one for the whole clip), then a point at 4 s: the crop is the start, and pinching there sets the point.
        var p = ClipTools.reframe(plan(), 0, 0, dZoom = 0.5f, fixed = true)
        p = ClipTools.addFramePoint(p, 0, 4_000)
        assertEquals(listOf(0L, 4_000L), (p.segments[0] as ClipSegment).frame.map { it.atMs })
        p = ClipTools.reframe(p, 0, 4_050, dZoom = -1f, dx = 0.4f, byHand = true)
        val s = p.segments[0] as ClipSegment
        assertTrue(ClipTools.moving(s))
        assertEquals(listOf(1.5f, 0.5f), s.frame.map { it.zoom })
        assertEquals(1f, ClipTools.frameAt(s, 2_000).zoom, 1e-3f)
        assertEquals(0.2f, ClipTools.frameAt(s, 2_000).x, 1e-3f)
        // Linear from the start.
        val linPlan = ClipTools.easeFrame(p, 0, 0, Ease.LINEAR)
        val lin = linPlan.segments[0] as ClipSegment
        assertEquals(1.25f, ClipTools.frameAt(lin, 1_000).zoom, 1e-3f)
        assertEquals(project(linPlan), ReelJson.read(ReelJson.write(project(linPlan))))
        // Down to one point, or cleared: one crop for the whole clip.
        assertEquals(listOf(0L), (ClipTools.removeFramePoint(p, 0, 0).segments[0] as ClipSegment).frame.map { it.atMs })
        assertEquals(0.5f, (ClipTools.removeFramePoint(p, 0, 0).segments[0] as ClipSegment).frame.single().zoom, 1e-3f)
        assertEquals(1.5f, (ClipTools.clearFramePoints(p, 0).segments[0] as ClipSegment).frame.single().zoom, 1e-3f)
    }

    @Test fun adjustChangesOverTime() {
        // A block from 2 s to 8 s; a point at 6 s, made brighter there.
        var p = plan().copy(adjusts = listOf(AdjustItem("a", 2_000, 8_000, Adjust(brightness = 0.1f))))
        p = Adjusts.addKey(p, "a", 6_000)
        p = Adjusts.edit(p, AdjustTarget.Item("a"), 6_000) { it.copy(brightness = 0.5f, curves = mapOf(CurveChannel.RGB to listOf(CurvePoint(0.5f, 0.6f)))) }
        val b = p.adjusts.single()
        assertEquals(0.1f, b.adjust.brightness, 1e-4f)
        assertEquals(listOf(0L, 4_000L), b.keys.map { it.atMs })
        // Halfway (4 s): halfway brighter; curves change at the middle.
        assertEquals(0.3f, Adjusts.at(p, 0, 4_000)!!.brightness, 1e-4f)
        assertTrue(Adjusts.at(p, 0, 4_100)!!.curved)
        assertTrue(!Adjusts.at(p, 0, 3_000)!!.curved)
        assertEquals(0.5f, Adjusts.get(p, AdjustTarget.Item("a"), 7_000).brightness, 1e-4f)
        // Saved with the Reel.
        assertEquals(b, Adjusts.itemFrom(Adjusts.itemJson(b)))
        // Trimming its start keeps the points at the same Reel time.
        val trimmed = Edges.trim(p, TimelinePick.Adjust("a"), start = true, ms = 1_000).adjusts.single()
        assertEquals(3_000L, trimmed.startMs)
        // A quarter of the way, slow out: 0.1 + 0.4 × 0.15625.
        assertEquals(0.1625f, Adjusts.look(trimmed, 0).brightness, 1e-4f)
        assertEquals(3_000L, trimmed.keys.last().atMs)
        // Down to one, or cleared: one look throughout.
        assertEquals(0.5f, Adjusts.removeKey(p, "a", 0).adjusts.single().adjust.brightness, 1e-4f)
        assertEquals(0.1f, Adjusts.clearKeys(p, "a").adjusts.single().adjust.brightness, 1e-4f)
    }

    @Test fun trimmingTheStartKeepsTextPointsInPlace() {
        var p = plan().copy(texts = listOf(TextItem("t", 1_000, 6_000, "Ghat", x = 0.2f)))
        p = ItemPoints.addTextKey(p, "t", 5_000)
        p = ItemPoints.editText(p, "t", 5_000) { it.copy(x = 0.6f) }
        val t = Edges.trim(p, TimelinePick.Text("t"), start = true, ms = 2_000).texts.single()
        assertEquals(3_000L, t.startMs)
        // Where it was at 3 s, and still at 0.6 at 5 s.
        assertEquals(0.4f, ItemPoints.text(t, 0).x, 1e-3f)
        assertEquals(0.6f, ItemPoints.text(t, 2_000).x, 1e-3f)
    }
}
