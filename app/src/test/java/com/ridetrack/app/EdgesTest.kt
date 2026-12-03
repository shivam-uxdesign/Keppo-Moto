package com.ridetrack.app

import com.ridetrack.app.studio.Adjust
import com.ridetrack.app.studio.AdjustTarget
import com.ridetrack.app.studio.Adjusts
import com.ridetrack.app.studio.AdjustItem
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.studio.ClipColor
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.ClipTools
import com.ridetrack.app.studio.Edges
import com.ridetrack.app.studio.LayerItem
import com.ridetrack.app.studio.LayerKey
import com.ridetrack.app.studio.ReelJson
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.SoundLines
import com.ridetrack.app.studio.SoundShape
import com.ridetrack.app.studio.StickerItem
import com.ridetrack.app.studio.StickerKind
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TextItem
import com.ridetrack.app.studio.TimelinePick
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Trimming blocks by their edges, reordering clips by dragging, duplicates, and what's saved for them. */
class EdgesTest {
    private fun bit(id: String) = Bit("$id#0", id, 10_000, 0, 10_000, 1_000_000, emptyList(), 40.0, 3f)
    private fun plan() = StudioPlan(
        (0 until 3).map { ClipSegment(bit("c$it"), 0, 3_000, if (it == 0) listOf(CaptionLine(500, 1_000, "hi")) else emptyList(), hook = false) },
        Vibe.HYPE,
        texts = listOf(TextItem("t", 1_000, 3_000, "Title", 0.3f)),
        stickers = listOf(StickerItem("s", StickerKind.CARD, 2_000, 4_000)),
        adjusts = listOf(AdjustItem("a", 0, 9_000, Adjust(contrast = 0.2f), whole = true)),
        layers = listOf(LayerItem("l", bit("x"), inMs = 1_000, startMs = 2_000, durMs = 2_000, keys = listOf(LayerKey(0, 0.3f, 0.3f, 0.4f), LayerKey(1_500, 0.6f, 0.6f, 0.4f)))),
    )

    @Test
    fun `text trims at either edge, never under half a second or past the Reel`() {
        val p = plan()
        assertEquals(1_500L, Edges.trim(p, TimelinePick.Text("t"), true, 500).texts[0].startMs)
        assertEquals(2_500L, Edges.trim(p, TimelinePick.Text("t"), true, 5_000).texts[0].startMs)
        assertEquals(0L, Edges.trim(p, TimelinePick.Text("t"), true, -5_000).texts[0].startMs)
        assertEquals(9_000L, Edges.trim(p, TimelinePick.Text("t"), false, 60_000).texts[0].endMs)
        assertEquals(3_000L, Edges.trim(p, TimelinePick.Text("t"), false, 0).texts[0].endMs)
        assertEquals(1_000L, Edges.at(p, TimelinePick.Text("t"), true))
    }

    @Test
    fun `a half-second caption trims at its edges inside its clip`() {
        val p = plan()
        val pick = TimelinePick.Caption(0, 0)
        assertEquals(700L, (Edges.trim(p, pick, true, 200).segments[0] as ClipSegment).lines[0].startMs)
        // Never under 0.3 s.
        assertEquals(700L, (Edges.trim(p, pick, true, 400).segments[0] as ClipSegment).lines[0].startMs)
        assertEquals(3_000L, (Edges.trim(p, pick, false, 9_000).segments[0] as ClipSegment).lines[0].endMs)
        assertEquals(1_000L, Edges.at(p, pick, false))
    }

    @Test
    fun `overlays and adjustment blocks trim, a whole-Reel block stops being whole`() {
        val p = plan()
        assertEquals(2_500L, Edges.trim(p, TimelinePick.Sticker("s"), true, 500).stickers[0].startMs)
        val a = Edges.trim(p, TimelinePick.Adjust("a"), false, -1_000).adjusts[0]
        assertEquals(8_000L, a.endMs)
        assertEquals(false, a.whole)
    }

    @Test
    fun `a video on top trimmed at its start starts later in its clip, its moves stay put`() {
        val l = Edges.trim(plan(), TimelinePick.Layer("l"), true, 500).layers[0]
        assertEquals(1_500L, l.inMs)
        assertEquals(2_500L, l.startMs)
        assertEquals(1_500L, l.durMs)
        assertEquals(listOf(0L, 1_000L), l.keys.map { it.atMs })
        // No earlier than its recording starts.
        assertEquals(0L, Edges.trim(plan(), TimelinePick.Layer("l"), true, -5_000).layers[0].inMs)
    }

    @Test
    fun `clips reorder by dragging, alone or side by side`() {
        val p = plan()
        val (q, at) = Edges.reorder(p, 0, 2)
        assertEquals(listOf("c1", "c2", "c0"), q.segments.map { (it as ClipSegment).bit.momentId })
        assertEquals(2, at)
        val (g, moved) = Edges.reorderGroup(p, setOf(1, 2), 0)
        assertEquals(listOf("c1", "c2", "c0"), g.segments.map { (it as ClipSegment).bit.momentId })
        assertEquals(setOf(0, 1), moved)
        // A selection with a gap doesn't move.
        assertTrue(!Edges.sideBySide(p, setOf(0, 2)))
        assertEquals(p, Edges.reorderGroup(p, setOf(0, 2), 1).first)
    }

    @Test
    fun `talk in a clip's unused part, as shares of that part`() {
        val seg = ClipSegment(bit("c").copy(lines = listOf(CaptionLine(1_000, 2_000, "a"), CaptionLine(6_000, 9_000, "b"))), 4_000, 1_000, emptyList(), hook = false)
        assertEquals(listOf(0.25f..0.5f), com.ridetrack.app.studio.TrimView.talkOutside(seg, before = true))
        assertEquals(listOf(0.2f..0.8f), com.ridetrack.app.studio.TrimView.talkOutside(seg, before = false))
    }

    @Test
    fun `duplicates land right after the original`() {
        val t = Edges.duplicateText(plan(), "t", "t2").texts.first { it.id == "t2" }
        assertEquals(3_000L to 5_000L, t.startMs to t.endMs)
        val s = Edges.duplicateSticker(plan(), "s", "s2").stickers.first { it.id == "s2" }
        assertEquals(4_000L to 6_000L, s.startMs to s.endMs)
    }

    @Test
    fun `Every clip copies the adjustments, and keeps old colour looks as they were`() {
        var p = ClipTools.color(plan(), 1) { ClipColor(exposure = 0.05f, warmth = 0.4f) }
        p = Adjusts.edit(p, AdjustTarget.Clip(0)) { Adjust(saturation = 0.3f) }
        p = ClipTools.adjustAll(p, 0)
        assertEquals(Adjust(saturation = 0.3f), (p.segments[2] as ClipSegment).adjust)
        // The old "Warm" look on clip 2 still plays as before.
        assertEquals(0.4f, (p.segments[1] as ClipSegment).color.warmth)
    }

    @Test
    fun `a video on top's adjustments and a deleted music track are saved`() {
        val pl = Adjusts.edit(plan(), AdjustTarget.Layer("l")) { Adjust(contrast = -0.2f) }.copy(sound = SoundShape(musicOff = true))
        assertEquals(Adjust(contrast = -0.2f), pl.layers[0].adjust)
        val p = ReelProject(
            id = "r", rideId = null, createdAt = 1, updatedAt = 1, title = "t", series = "", episode = 1, hookLine = "", postCaption = "", story = null,
            options = StudioOptions(), musicUri = "content://m", musicName = "Song", plan = pl, takes = emptyList(), tips = emptyList(), durationMs = pl.totalMs,
        )
        val back = ReelJson.read(ReelJson.write(p))!!
        assertEquals(pl.layers[0].adjust, back.plan.layers[0].adjust)
        assertEquals(true, back.plan.sound.musicOff)
        assertEquals(false, SoundLines.fromJson(SoundLines.toJson(SoundShape())).musicOff)
    }
}
