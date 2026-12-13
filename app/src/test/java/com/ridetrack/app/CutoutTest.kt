package com.ridetrack.app

import com.ridetrack.app.studio.CutBox
import com.ridetrack.app.studio.Cutout
import com.ridetrack.app.studio.CutoutBg
import com.ridetrack.app.studio.CutoutMode
import com.ridetrack.app.studio.Cutouts
import com.ridetrack.app.studio.MaskTrack
import com.ridetrack.app.studio.MaskClean
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.CutRow
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.Vibe
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CutoutTest {
    /** A dark picture with a bright square at ([x], [y]). */
    private fun frame(x: Int, y: Int, w: Int = 64, h: Int = 48) = Cutouts.Grey(w, h, IntArray(w * h) { i ->
        val px = i % w
        val py = i / w
        if (px in x until x + 10 && py in y until y + 10) 220 else ((px * 7 + py * 13) % 40)
    })

    @Test
    fun `a box follows what's inside it, forward and back`() {
        val frames = (0 until 6).map { frame(10 + it * 3, 12 + it) }
        val start = CutBox(0, 10f / 64, 12f / 48, 10f / 64, 10f / 48)
        val track = Cutouts.follow(frames, 0, start, 0, 100)
        assertEquals(6, track.size)
        assertEquals(500L, track.last().atMs)
        assertEquals(25f / 64, track.last().x, 1.5f / 64)
        assertEquals(17f / 48, track.last().y, 1.5f / 48)
        // Drawn on the last frame, followed back to the first.
        val back = Cutouts.follow(frames, 5, track.last(), 0, 100)
        assertEquals(10f / 64, back.first().x, 1.5f / 64)
    }

    @Test
    fun `the oval is solid in the middle and clear outside`() {
        val m = Cutouts.oval(CutBox(0, 0.25f, 0.25f, 0.5f, 0.5f), 20, 20)
        assertEquals(255, m[10 * 20 + 10].toInt() and 0xFF)
        assertEquals(0, m[0].toInt() and 0xFF)
        assertEquals(0, Cutouts.times(m, ByteArray(400))[210].toInt())
    }

    @Test
    fun `a mask maps onto the made frame as the video is fitted`() {
        // A landscape clip in a portrait frame: cropped at the sides, the middle stays the middle.
        val c = Cutouts.toSource(0.5f, 0.5f, 1920, 1080, 1080, 1920, 0, false)
        assertEquals(0.5f, c.first, 1e-4f); assertEquals(0.5f, c.second, 1e-4f)
        val left = Cutouts.toSource(0f, 0.5f, 1920, 1080, 1080, 1920, 0, false)
        assertTrue(left.first > 0.3f)
        // A portrait clip fills a portrait frame exactly.
        assertEquals(0f, Cutouts.toSource(0f, 0f, 1080, 1920, 1080, 1920, 0, false).first, 1e-4f)
        // Flipped: left is right.
        assertEquals(1f, Cutouts.toSource(0f, 0.5f, 1080, 1920, 1080, 1920, 0, true).first, 1e-4f)
        // Turned 90° clockwise: the made frame's top comes from the clip's left.
        val top = Cutouts.toSource(0.5f, 0f, 1920, 1080, 1080, 1920, 90, false)
        assertEquals(0f, top.first, 1e-3f)
        // The affine map agrees with the function.
        val m = Cutouts.sourceMap(1920, 1080, 1080, 1920, 90, false)
        val p = Cutouts.toSource(0.3f, 0.7f, 1920, 1080, 1080, 1920, 90, false)
        assertTrue(abs(m[0] * 0.3f + m[1] * 0.7f + m[2] - p.first) < 1e-4f && abs(m[3] * 0.3f + m[4] * 0.7f + m[5] - p.second) < 1e-4f)
    }

    @Test
    fun `masks are picked by time, blended between, and say how much is the subject`() {
        val t = MaskTrack(2, 2, 1_000, 100, listOf(ByteArray(4), ByteArray(4) { -1 }))
        assertEquals(0, t.at(900)!![0].toInt())
        assertEquals(-1, t.at(1_100)!![0].toInt())
        // Half way: half way between (in quarter steps).
        assertEquals(127, t.at(1_050)!![0].toInt() and 0xFF)
        assertEquals(0.5f, t.cover(), 1e-4f)
    }

    @Test
    fun `a one-picture flicker goes, a real change stays`() {
        val off = ByteArray(1)
        val on = ByteArray(1) { -1 }
        val steady = MaskClean.steady(listOf(off, on, off, off, on, on))
        assertEquals(0, steady[1][0].toInt())
        assertEquals(-1, steady[4][0].toInt())
    }

    @Test
    fun `specks go and pinholes fill, the subject stays`() {
        val w = 40
        val h = 40
        val m = ByteArray(w * h)
        // The subject: a big block; a pinhole in it; a speck on its own.
        for (y in 10 until 30) for (x in 10 until 30) m[y * w + x] = -1
        m[20 * w + 20] = 0
        m[2 * w + 2] = -1
        val out = MaskClean.specks(m, w, h, minShare = 0.01f)
        assertEquals(-1, out[15 * w + 15].toInt())
        assertEquals(-1, out[20 * w + 20].toInt())
        assertEquals(0, out[2 * w + 2].toInt())
    }

    @Test
    fun `the cutout row decides what goes behind, and a cutout moves inside its clip`() {
        val bit = Bit("a", "a", 30_000, 0, 10_000, 1_000_000L, emptyList(), 30.0, 3f)
        val clip = ClipSegment(bit, 1_000, 4_000, emptyList(), hook = true, cutout = Cutout(fromMs = 2_000, toMs = 3_000))
        var p = StudioPlan(listOf(clip), Vibe.entries.first())
        assertTrue(CutRow.entries.none { Cutouts.behind(p, it) })
        p = Cutouts.moveRow(p, 1)
        assertEquals(listOf(CutRow.TEXT, CutRow.OVERLAYS), CutRow.entries.filter { Cutouts.behind(p, it) })
        // Later by 5 s: stops at the clip's end, its length kept.
        val moved = (Cutouts.shift(p, 0, 5_000).segments[0] as ClipSegment).let { Cutouts.span(it) }
        assertEquals(4_000L..5_000L, moved)
    }

    @Test
    fun `a cutout survives saving`() {
        val c = Cutout(CutoutMode.AUTO, CutoutBg.COLOUR, 0xFF2563EB.toInt(), soft = 0.4f, fromMs = 100, toMs = 900)
        assertEquals(c, Cutouts.fromJson(Cutouts.toJson(c)))
        // Custom is retired: an old one opens as the finder's.
        val old = Cutout(CutoutMode.CUSTOM, CutoutBg.DIM, box = CutBox(0, 0.1f, 0.1f, 0.5f, 0.5f))
        assertEquals(CutoutMode.AUTO, Cutouts.fromJson(Cutouts.toJson(old)).mode)
    }

    @Test
    fun `a hidden cutout survives saving, and old saves are shown`() {
        val c = Cutout(hidden = true)
        assertEquals(c, Cutouts.fromJson(Cutouts.toJson(c)))
        assertEquals(false, Cutouts.fromJson(Cutouts.toJson(Cutout())).hidden)
    }
}
