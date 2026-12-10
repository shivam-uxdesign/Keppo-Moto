package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.ReelJson
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.RowKind
import com.ridetrack.app.studio.Stack
import com.ridetrack.app.studio.StickerItem
import com.ridetrack.app.studio.StickerKind
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TextItem
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class StackTest {
    private val bit = Bit("m@0", "m", 10_000, 0, 10_000, 0, emptyList(), 40.0, 3f)
    private val base = StudioPlan(listOf(ClipSegment(bit, 0, 8_000, emptyList(), hook = true)), Vibe.HYPE)
    private fun text(id: String, a: Long, b: Long, row: String? = null, behind: Boolean = false) = TextItem(id, a, b, id, row = row, behind = behind)
    private fun kinds(p: StudioPlan) = p.rows.map { it.kind }

    @Test
    fun `an older Reel keeps its look - overlapping texts get a row each, nothing behind you`() {
        val p = Stack.normalize(base.copy(texts = listOf(text("a", 0, 3_000), text("b", 1_000, 2_000)), stickers = listOf(StickerItem("s", StickerKind.ARROW, 0, 1_000))))
        assertEquals(listOf(RowKind.OVERLAYS, RowKind.TEXT, RowKind.TEXT, RowKind.LIVE, RowKind.CUTOUT), kinds(p))
        // The later text was drawn on top: it's on the upper row.
        assertTrue(p.rows.indexOfFirst { it.id == p.texts.single { t -> t.id == "b" }.row } < p.rows.indexOfFirst { it.id == p.texts.single { t -> t.id == "a" }.row })
        assertTrue(Stack.behind(p).isEmpty())
    }

    @Test
    fun `an older Reel's cutout place and behind texts come out the same`() {
        // Text and overlays were behind you (the cutout's old place was 1).
        val p = Stack.normalize(base.copy(cutoutRow = 1, texts = listOf(text("a", 0, 1_000)), stickers = listOf(StickerItem("s", StickerKind.ARROW, 0, 1_000))))
        assertEquals(listOf(RowKind.CUTOUT, RowKind.OVERLAYS, RowKind.TEXT, RowKind.LIVE), kinds(p))
        assertTrue(p.texts.single().row in Stack.behind(p))
        assertTrue(Stack.liveBehind(p))
        // One text marked behind, the other in front.
        val q = Stack.normalize(base.copy(texts = listOf(text("a", 0, 1_000), text("b", 0, 1_000, behind = true))))
        val behind = Stack.behind(q)
        assertTrue(q.texts.single { it.id == "b" }.row in behind)
        assertFalse(q.texts.single { it.id == "a" }.row in behind)
    }

    @Test
    fun `items never overlap on a row, and empty rows go`() {
        var p = Stack.normalize(base.copy(texts = listOf(text("a", 0, 2_000))))
        val row = p.texts.single().row!!
        // A copy at the same time lands on a new row just under it.
        p = Stack.normalize(p.copy(texts = p.texts + text("b", 500, 1_500, row = row)))
        val rb = p.texts.single { it.id == "b" }.row!!
        assertNotEquals(row, rb)
        assertEquals(p.rows.indexOfFirst { it.id == row } + 1, p.rows.indexOfFirst { it.id == rb })
        // Delete it: its row goes, Live and Cutout stay.
        p = Stack.normalize(p.copy(texts = p.texts.filter { it.id == "a" }))
        assertEquals(listOf(RowKind.TEXT, RowKind.LIVE, RowKind.CUTOUT), kinds(p))
    }

    @Test
    fun `rows move past each other, and a row below the cutout goes behind you`() {
        var p = Stack.normalize(base.copy(texts = listOf(text("a", 0, 1_000))))
        val row = p.texts.single().row!!
        assertFalse(row in Stack.behind(p))
        p = Stack.moveRow(p, row, p.rows.size)
        assertTrue(row in Stack.behind(p))
        p = Stack.moveRow(p, "cut", 0)
        assertEquals(RowKind.CUTOUT, p.rows.first().kind)
    }

    @Test
    fun `an item dragged to another row of its kind stays there if there is room, else gets its own row`() {
        var p = Stack.normalize(base.copy(texts = listOf(text("a", 0, 1_000), text("b", 500, 1_500), text("c", 2_000, 3_000))))
        val ra = p.texts.single { it.id == "a" }.row!!
        val rc = p.texts.single { it.id == "c" }.row!!
        // c onto a's row: no overlap, it joins it.
        p = Stack.moveItem(p, RowKind.TEXT, "c", p.rows.indexOfFirst { it.id == ra })
        assertEquals(ra, p.texts.single { it.id == "c" }.row)
        // b onto a's row: they overlap, so b gets a new row there.
        val before = p.rows.size
        p = Stack.moveItem(p, RowKind.TEXT, "b", p.rows.indexOfFirst { it.id == ra })
        assertNotEquals(ra, p.texts.single { it.id == "b" }.row)
        assertTrue(p.rows.size <= before + 1)
        // Onto the Cutout row (another kind): a new text row there.
        p = Stack.moveItem(p, RowKind.TEXT, "c", p.rows.indexOfFirst { it.kind == RowKind.CUTOUT } + 1)
        assertTrue(p.texts.single { it.id == "c" }.row in Stack.behind(p))
        assertTrue(rc.isNotEmpty())
    }

    @Test
    fun `new text goes on the row last touched if there is room, else just above it`() {
        var p = Stack.normalize(base.copy(texts = listOf(text("a", 0, 1_000))))
        p = Stack.moveRow(p, p.texts.single().row!!, p.rows.size)
        val ra = p.texts.single().row!!
        val (q, r) = Stack.placeNew(p, RowKind.TEXT, 2_000, 3_000, ra)
        assertEquals(ra, r)
        val (q2, r2) = Stack.placeNew(q, RowKind.TEXT, 500, 900, ra)
        assertEquals(q2.rows.indexOfFirst { it.id == ra } - 1, q2.rows.indexOfFirst { it.id == r2 })
        // No text yet: a new row on top.
        val (q3, r3) = Stack.placeNew(Stack.normalize(base), RowKind.TEXT, 0, 1_000, null)
        assertEquals(r3, q3.rows.first().id)
    }

    @Test
    fun `videos on top go over the finished picture only when they're above everything that shows`() {
        val o = StudioOptions(speedBadge = false)
        val p = Stack.normalize(base.copy(texts = listOf(text("a", 0, 1_000))))
        assertTrue(Stack.layersOnTop(p, o))
    }

    @Test
    fun `rows are kept with the Reel`() {
        var p = Stack.normalize(base.copy(texts = listOf(text("a", 0, 1_000), text("b", 0, 1_000))))
        p = Stack.moveRow(p, "cut", 1)
        val r = ReelProject("r", null, 0, 0, "t", "", 1, "", "", null, StudioOptions(), null, null, p, emptyList(), emptyList(), 1_000)
        val back = ReelJson.read(ReelJson.write(r))!!.plan
        assertEquals(p.rows, back.rows)
        assertEquals(p.texts.map { it.row }, back.texts.map { it.row })
        assertEquals(p.rows, Stack.normalize(back).rows)
    }

    @Test
    fun `a block dropped on a taken row of its kind gets a new row just under it`() {
        var p = Stack.normalize(base.copy(texts = listOf(text("a", 0, 2_000), text("b", 3_000, 4_000))))
        val row = p.texts.first().row!!
        assertEquals(row, p.texts.last().row)
        // Moved in time onto "a", then dropped on the same row: a new row just under.
        p = Stack.normalize(p.copy(texts = p.texts.map { if (it.id == "b") it.copy(startMs = 500, endMs = 1_500) else it }))
        val at = p.rows.indexOfFirst { it.id == row }
        val q = Stack.moveItem(p, RowKind.TEXT, "b", at)
        val rb = q.texts.single { it.id == "b" }.row!!
        assertEquals(q.rows.indexOfFirst { it.id == row } + 1, q.rows.indexOfFirst { it.id == rb })
    }

    @Test
    fun `bands split the rows at each row of videos on top`() {
        val rows = listOf(
            com.ridetrack.app.studio.StackRow("t0", RowKind.TEXT),
            com.ridetrack.app.studio.StackRow("v0", RowKind.LAYERS),
            com.ridetrack.app.studio.StackRow("o0", RowKind.OVERLAYS),
            com.ridetrack.app.studio.StackRow("live", RowKind.LIVE),
        )
        val b = Stack.bands(rows)
        assertEquals(3, b.size)
        assertEquals(setOf("t0"), b[0].ids)
        assertEquals("v0", b[1].layer)
        assertEquals(setOf("o0", "live"), b[2].ids)
    }

    @Test
    fun `a caption under a video on top makes the Reel the frame-by-frame way`() {
        val talk = ClipSegment(bit, 0, 8_000, listOf(com.ridetrack.app.studio.CaptionLine(1_000, 2_000, "hey")), hook = true)
        val layer = com.ridetrack.app.studio.LayerItem("l", bit, 0, 1_500, 1_000)
        val o = StudioOptions()
        val p = base.copy(segments = listOf(talk), layers = listOf(layer))
        assertTrue(Stack.captionsUnderLayers(p, o, emptyList()))
        // Later than the caption: laid over as before.
        assertFalse(Stack.captionsUnderLayers(p.copy(layers = listOf(layer.copy(startMs = 4_000))), o, emptyList()))
        // A voice-over caption counts too; captions off, nothing to cover.
        val later = p.copy(layers = listOf(layer.copy(startMs = 5_000)))
        assertTrue(Stack.captionsUnderLayers(later, o, listOf(com.ridetrack.app.studio.CaptionLine(5_200, 6_000, "vo"))))
        assertFalse(Stack.captionsUnderLayers(p, o.copy(captions = false), emptyList()))
    }
}
