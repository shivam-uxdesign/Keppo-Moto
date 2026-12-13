package com.ridetrack.app

import com.ridetrack.app.studio.Adjust
import com.ridetrack.app.studio.AdjustTarget
import com.ridetrack.app.studio.Adjusts
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.CurveChannel
import com.ridetrack.app.studio.CurvePoint
import com.ridetrack.app.studio.Ease
import com.ridetrack.app.studio.SoundLine
import com.ridetrack.app.studio.SoundLines
import com.ridetrack.app.studio.SoundShape
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TrackKind
import com.ridetrack.app.studio.TrackMix
import com.ridetrack.app.studio.Vibe
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AdjustSoundTest {
    private val bit = Bit("m@0", "m", 10_000, 0, 10_000, 0, emptyList(), 40.0, 3f)
    private val plan = StudioPlan(listOf(ClipSegment(bit, 0, 6_000, emptyList(), hook = true), ClipSegment(bit, 0, 4_000, emptyList(), hook = false)), Vibe.HYPE)

    @Test
    fun `the first change makes a block over the whole Reel`() {
        val p = Adjusts.edit(plan, AdjustTarget.Item("a"), { it.copy(contrast = 0.3f) })
        val a = p.adjusts.single()
        assertTrue(a.whole)
        assertEquals(0L to plan.totalMs, a.startMs to a.endMs)
        assertEquals(0.3f, Adjusts.at(p, 1, 8_000)?.contrast)
    }

    @Test
    fun `the clip's own and a block add up, hidden blocks don't count`() {
        var p = Adjusts.edit(plan, AdjustTarget.Clip(0), { it.copy(brightness = 0.2f) })
        p = Adjusts.add(p, 1_000, "b")
        p = Adjusts.edit(p, AdjustTarget.Item("b"), { it.copy(brightness = 0.5f) })
        assertEquals(0.7f, Adjusts.at(p, 0, 2_000)!!.brightness, 1e-4f)
        assertEquals(0.2f, Adjusts.at(p, 0, 5_000)!!.brightness, 1e-4f)
        assertNull(Adjusts.at(p, 1, 7_000))
        assertEquals(0.2f, Adjusts.at(Adjusts.hide(p, "b", true), 0, 2_000)!!.brightness, 1e-4f)
    }

    @Test
    fun `the whole-Reel block follows the Reel's length`() {
        val p = Adjusts.edit(plan, AdjustTarget.Item("a"), { it.copy(fade = 0.2f) })
        val shorter = p.copy(segments = p.segments.take(1))
        assertEquals(6_000L, Adjusts.clamp(shorter).single().endMs)
    }

    @Test
    fun `a straight curve is the identity and a lifted one brightens`() {
        val flat = Adjusts.curve(emptyList())
        assertTrue((0 until 256).all { abs(flat[it] - it / 255f) < 0.01f })
        val up = Adjusts.curve(listOf(CurvePoint(0.5f, 0.7f)))
        assertTrue(up[128] > 0.65f)
        assertTrue((1 until 256).all { up[it] >= up[it - 1] })
        assertEquals(256 * 4, Adjusts.lut(Adjust()).size)
    }

    @Test
    fun `adjustments and presets survive saving`() {
        val a = Adjust(contrast = 0.4f, temperature = -0.2f, curves = mapOf(CurveChannel.R to listOf(CurvePoint(0.3f, 0.4f))))
        assertEquals(a, Adjusts.fromJson(Adjusts.toJson(a)))
        val item = Adjusts.edit(plan, AdjustTarget.Item("a"), { a }).adjusts.single()
        assertEquals(item, Adjusts.itemFrom(Adjusts.itemJson(item)))
    }

    @Test
    fun `a line point eases smoothly by default and can be moved, eased and deleted`() {
        var (s, i) = SoundLines.addPoint(SoundShape(), SoundLine.ENGINE, 2_000, 0.2f)
        assertEquals(Ease.SMOOTH, s.lines[SoundLine.ENGINE]!![i].ease)
        s = SoundLines.addPoint(s, SoundLine.ENGINE, 4_000, 1f).first
        assertEquals(0.2f, SoundLines.level(s, TrackKind.ENGINE, 1_000, 10_000), 1e-4f)
        assertEquals(0.6f, SoundLines.level(s, TrackKind.ENGINE, 3_000, 10_000), 1e-3f)
        // The voice line is untouched by the engine's.
        assertEquals(1f, SoundLines.level(s, TrackKind.CLIPS, 3_000, 10_000))
        // Kept between its neighbours.
        s = SoundLines.movePoint(s, SoundLine.ENGINE, 0, 9_000, 0.5f)
        assertTrue(s.lines[SoundLine.ENGINE]!![0].atMs < 4_000)
        s = SoundLines.ease(s, SoundLine.ENGINE, 0, Ease.HOLD)
        assertEquals(0.5f, SoundLines.level(s, TrackKind.ENGINE, 3_900, 10_000), 1e-4f)
        s = SoundLines.deletePoint(SoundLines.deletePoint(s, SoundLine.ENGINE, 0), SoundLine.ENGINE, 0)
        assertTrue(s.empty)
    }

    @Test
    fun `fades, ducking and volume reach every ticked track`() {
        val kinds = setOf(TrackKind.MUSIC, TrackKind.ENGINE)
        val s = SoundLines.fades(SoundShape(), kinds, 1_000, 2_000)
        assertEquals(0.5f, SoundLines.level(s, TrackKind.MUSIC, 500, 10_000), 1e-4f)
        assertEquals(0.5f, SoundLines.level(s, TrackKind.ENGINE, 9_000, 10_000), 1e-4f)
        assertEquals(1f, SoundLines.level(s, TrackKind.CLIPS, 500, 10_000))
        val m = SoundLines.volume(TrackMix(), kinds, 0.4f)
        assertEquals(0.4f, m.volume(TrackKind.MUSIC))
        assertEquals(1f, m.volume(TrackKind.CLIPS))
        val d = SoundLines.duck(SoundShape(), setOf(TrackKind.ENGINE), false)
        assertTrue(SoundLines.ducks(d, TrackKind.MUSIC))
        assertTrue(!SoundLines.ducks(d, TrackKind.ENGINE))
    }

    @Test
    fun `snapping pulls onto the nearest target in reach`() {
        assertEquals(1_000L, SoundLines.snap(1_040, listOf(1_000, 3_000), 50))
        assertNull(SoundLines.snap(1_100, listOf(1_000), 50))
    }

    @Test
    fun `the sound shape survives saving`() {
        var s = SoundLines.addPoint(SoundShape(), SoundLine.VOICE, 1_000, 1.2f, ease = Ease.OUT).first
        s = SoundLines.fades(s, setOf(TrackKind.MUSIC), 1_500, null).copy(ducked = setOf(TrackKind.MUSIC), duckLevel = 0.2f)
        val back = SoundLines.fromJson(SoundLines.toJson(s))
        assertEquals(s.lines, back.lines)
        assertEquals(s.fadeIn, back.fadeIn)
        assertEquals(s.ducked, back.ducked)
        assertNotNull(back.duckLevel)
    }

    @Test
    fun `Adjust from the tray makes a new block from the playhead, on the first change`() {
        val t = AdjustTarget.New("n", 3_000)
        assertEquals(0, plan.adjusts.size)
        var p = Adjusts.edit(plan, t, { it.copy(contrast = 0.2f) })
        val b = p.adjusts.single()
        assertEquals(3_000L, b.startMs); assertEquals(10_000L, b.endMs); assertEquals("Adjust 1", b.name)
        // The second change goes on the same block.
        p = Adjusts.edit(p, t, { it.copy(contrast = 0.4f) })
        assertEquals(1, p.adjusts.size)
        // Whole Reel stretches it.
        p = Adjusts.stretchWhole(p, "n")
        assertEquals(0L, p.adjusts.single().startMs)
        // From 0 it's the whole Reel.
        assertEquals(true, Adjusts.edit(plan, AdjustTarget.New("w", 0), { it.copy(contrast = 0.1f) }).adjusts.single().whole)
    }
}
