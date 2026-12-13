package com.ridetrack.app

import com.ridetrack.app.moments.DualLayout
import com.ridetrack.app.moments.DualPair
import com.ridetrack.app.moments.MomentMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DualCameraTest {
    @Test
    fun `the default layout is half and half with the back camera on top`() {
        val boxes = DualLayout().boxes(1080f, 1920f)
        assertEquals("back", boxes[0].first)
        assertEquals(0f, boxes[0].second.top, 0f)
        assertEquals(0.5f, boxes[0].second.height, 0f)
        assertEquals("front", boxes[1].first)
        assertEquals(0.5f, boxes[1].second.top, 0f)
    }

    @Test
    fun `pop-up shows the back camera full screen and the front in a 9 by 16 corner`() {
        val l = DualLayout(mode = DualLayout.Mode.POP)
        val (full, pop) = l.boxes(1080f, 1920f)
        assertEquals("back", full.first)
        assertEquals(1f, full.second.width, 0f)
        assertEquals("front", pop.first)
        val b = pop.second
        assertEquals(16f / 9f, b.height * 1920f / (b.width * 1080f), 0.01f)
        assertTrue("top right", b.left > 0.5f && b.top < 0.5f)
    }

    @Test
    fun `swap puts the front camera on top`() {
        assertEquals("front", DualLayout(swapped = true).boxes(1080f, 1920f)[0].first)
        assertEquals("front", DualLayout(mode = DualLayout.Mode.POP, swapped = true).boxes(1080f, 1920f)[0].first)
    }

    @Test
    fun `the line between the halves stays where both halves are usable`() {
        assertEquals(DualLayout.MIN_DIVIDER, DualLayout().withDivider(0.05f).divider, 0f)
        assertEquals(DualLayout.MAX_DIVIDER, DualLayout().withDivider(0.99f).divider, 0f)
        assertEquals(1f, DualLayout().withPan("front", 3f, -0.2f).frontX, 0f)
    }

    @Test
    fun `a layout survives being saved`() {
        val l = DualLayout(DualLayout.Mode.POP, true, 0.4f, 0.1f, -0.2f, 0.3f, 0.5f, DualLayout.Corner.BOTTOM_LEFT, DualLayout.PopSize.L)
        assertEquals(l, DualLayout.decode(DualLayout.encode(l)))
        assertEquals(DualLayout(), DualLayout.decode("{}"))
        assertNull(DualLayout.decode("not json"))
    }

    @Test
    fun `a pop-up let go snaps to the nearest corner`() {
        assertEquals(DualLayout.Corner.BOTTOM_LEFT, DualLayout.nearestCorner(0.2f, 0.9f))
        assertEquals(DualLayout.Corner.TOP_RIGHT, DualLayout.nearestCorner(0.8f, 0.1f))
    }

    @Test
    fun `pair info says which camera and how it lines up`() {
        val i = DualPair.Info("back", -420)
        assertEquals(i, DualPair.decode(DualPair.encode(i)))
        // The pair started 420 ms before the clip: clip time 0 is 420 ms into the pair.
        assertEquals(420L, i.pairAt(0))
        assertEquals(0L, DualPair.Info("front", 300).pairAt(100))
        assertEquals("clip-1.pair.mp4", DualPair.file(File("/x/clip-1.mp4"), clip = true).name)
        assertEquals("photo-1.pair.jpg", DualPair.file(File("/x/photo-1.jpg"), clip = false).name)
    }

    @Test
    fun `joining cuts the other camera at the same moments`() {
        // Pair started 400 ms before its clip: clip 2000..9000 is pair 2400..9400.
        assertEquals(2400L to 9400L, MomentMerge.pairSpan(MomentMerge.Part("a", 2000, 9000), -400, 12_000))
        // Pair started 300 ms after: the first 300 ms have no pair picture.
        assertEquals(0L to 4700L, MomentMerge.pairSpan(MomentMerge.Part("a", 0, 5000), 300, 12_000))
        // Cut to the pair's own length.
        assertEquals(1000L to 6000L, MomentMerge.pairSpan(MomentMerge.Part("a", 1000, 9000), 0, 6000))
        assertNull(MomentMerge.pairSpan(MomentMerge.Part("a", 7000, 9000), 0, 6000))
    }
}

class DualCropTest {
    @Test
    fun `a tall picture in a wide half keeps a band of its height, moved by the reframing`() {
        // 9:16 into a 1080×960 half: a band 9/16 / (1080/960) = 0.5 of its height.
        val mid = DualLayout.coverCrop(9f / 16f, 1080f / 960f, 0f, 0f)
        assertEquals(listOf(-1f, 1f, -0.5f, 0.5f), mid.toList())
        val top = DualLayout.coverCrop(9f / 16f, 1080f / 960f, 0f, -1f)
        assertEquals(listOf(-1f, 1f, 0f, 1f), top.toList())
    }

    @Test
    fun `the same shape is used whole`() {
        assertEquals(listOf(-1f, 1f, -1f, 1f), DualLayout.coverCrop(0.5625f, 0.5625f, 0.3f, 0.3f).toList())
    }
}
