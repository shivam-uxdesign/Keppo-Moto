package com.ridetrack.app

import com.ridetrack.app.studio.CutBox
import com.ridetrack.app.studio.Cutout
import com.ridetrack.app.studio.CutoutBg
import com.ridetrack.app.studio.CutoutMode
import com.ridetrack.app.studio.Cutouts
import com.ridetrack.app.studio.MaskTrack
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
    fun `masks are picked by time and say how much is rider`() {
        val t = MaskTrack(2, 2, 1_000, 100, listOf(ByteArray(4), ByteArray(4) { -1 }))
        assertEquals(0, t.at(900)!![0].toInt())
        assertEquals(-1, t.at(1_080)!![0].toInt())
        assertEquals(0.5f, t.cover(), 1e-4f)
    }

    @Test
    fun `a cutout survives saving`() {
        val c = Cutout(CutoutMode.CUSTOM, CutoutBg.COLOUR, 0xFF2563EB.toInt(), CutBox(200, 0.1f, 0.2f, 0.3f, 0.4f), listOf(CutBox(0, 0.1f, 0.2f, 0.3f, 0.4f)), edges = false)
        assertEquals(c, Cutouts.fromJson(Cutouts.toJson(c)))
    }

    @Test
    fun `a hidden cutout survives saving, and old saves are shown`() {
        val c = Cutout(hidden = true)
        assertEquals(c, Cutouts.fromJson(Cutouts.toJson(c)))
        assertEquals(false, Cutouts.fromJson(Cutouts.toJson(Cutout())).hidden)
    }
}
