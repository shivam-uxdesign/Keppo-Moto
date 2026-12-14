package com.ridetrack.app

import com.ridetrack.app.studio.AudioItem
import com.ridetrack.app.studio.AvgSpectrum
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.EQ_BANDS_HZ
import com.ridetrack.app.studio.EqGraph
import com.ridetrack.app.studio.FxChannel
import com.ridetrack.app.studio.GainProcessor
import com.ridetrack.app.studio.SoundFx
import com.ridetrack.app.studio.SoundLines
import com.ridetrack.app.studio.SoundShape
import com.ridetrack.app.studio.SoundTarget
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TrackKind
import com.ridetrack.app.studio.Vibe
import com.ridetrack.app.studio.eqResponse
import com.ridetrack.app.studio.fxOf
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The EQ graph's maths, the two sides in the plan, and the dip's depth and speed. */
class EqGraphTest {
    private val rate = 48_000

    private fun tone(hz: Double, secs: Double) = FloatArray((rate * secs).toInt()) { (0.25 * sin(2 * PI * hz * it / rate)).toFloat() }
    private fun rms(x: FloatArray, from: Int) = sqrt((from until x.size).sumOf { x[it].toDouble() * x[it] } / (x.size - from))

    @Test
    fun theCurveDrawnIsWhatTheSoundGets() {
        // Each band at +6, then a mix: the graph's number at a pitch matches a tone through the real filter.
        val curves = EQ_BANDS_HZ.indices.map { k -> List(5) { if (it == k) 6f else 0f } } + listOf(listOf(-6f, -3f, 0f, 4f, 2f), listOf(5f, 2f, 0f, -1f, 0f))
        for (eq in curves) for (hz in listOf(60.0, 250.0, 700.0, 1_000.0, 3_500.0, 8_000.0)) {
            val x = tone(hz, 0.5)
            val c = FxChannel(SoundFx(eqOn = true, eq = eq), rate)
            val y = FloatArray(x.size) { c.process(x[it].toDouble()).toFloat() }
            val heard = 20 * log10(rms(y, rate / 5) / rms(x, rate / 5))
            assertEquals(eqResponse(eq, hz, rate), heard, 0.2, "eq $eq at $hz Hz")
        }
    }

    @Test
    fun pitchAndDbOnTheGraph() {
        assertEquals(0f, EqGraph.xOf(20.0), 1e-6f)
        assertEquals(1f, EqGraph.xOf(20_000.0), 1e-6f)
        for (hz in listOf(80.0, 1_000.0, 10_000.0)) assertEquals(hz, EqGraph.hzAt(EqGraph.xOf(hz)), hz * 1e-4)
        assertEquals(0.5f, EqGraph.yOf(0f))
        assertEquals(0f, EqGraph.dbAt(0.5f))
        assertEquals(6f, EqGraph.dbAt(EqGraph.yOf(6f)))
        // Half-dB steps, never past ±12 (the graph shows ±15).
        assertEquals(3.5f, EqGraph.snap(3.4f))
        assertEquals(12f, EqGraph.dbAt(0f))
        assertEquals(-12f, EqGraph.dbAt(1f))
        // A touch goes to the nearest dot across.
        EQ_BANDS_HZ.forEachIndexed { k, hz -> assertEquals(k, EqGraph.nearestBand(EqGraph.xOf(hz.toDouble()))) }
        assertEquals(0, EqGraph.nearestBand(0f))
        assertEquals(4, EqGraph.nearestBand(1f))
    }

    @Test
    fun bandsAreHzPlusWords() {
        assertEquals(listOf("80 Hz · Rumble", "250 Hz · Mud", "1 kHz · Body", "3.5 kHz · Clarity", "10 kHz · Air"), EQ_BANDS_HZ.indices.map { EqGraph.bandLabel(it) })
        assertEquals("+4 dB", EqGraph.dbText(4f))
        assertEquals("-2.5 dB", EqGraph.dbText(-2.5f))
        assertEquals("0 dB", EqGraph.dbText(0f))
    }

    @Test
    fun theSpectrumPeaksAtTheTone() {
        val sp = AvgSpectrum.of(tone(1_000.0, 2.0), rate)
        val top = sp.indices.maxBy { sp[it] }
        assertEquals(EqGraph.xOf(1_000.0), (top + 0.5f) / sp.size, 0.02f)
        assertEquals(1f, sp[top])
        // Far from the tone: quiet.
        assertTrue(sp[(EqGraph.xOf(100.0) * sp.size).toInt()] < 0.3f)
        // Above what an 16 kHz file holds: nothing drawn.
        val low = AvgSpectrum.of(FloatArray(16_000) { (0.25 * sin(2 * PI * 500.0 * it / 16_000)).toFloat() }, 16_000)
        assertEquals(0f, low[low.size - 1])
        // Too short to read: flat.
        assertTrue(AvgSpectrum.of(FloatArray(100), rate).all { it == 0f })
    }

    private val bit = Bit("a#0", "a", 10_000, 0, 10_000, 1, emptyList(), 40.0, 3f)
    private fun plan() = StudioPlan(
        listOf(ClipSegment(bit, 0, 3_000, emptyList(), hook = false), ClipSegment(bit, 3_000, 3_000, emptyList(), hook = false)),
        Vibe.HYPE,
        audio = listOf(
            AudioItem("e1", TrackKind.ENGINE, bit, 0, 0, 3_000),
            AudioItem("e2", TrackKind.ENGINE, bit, 3_000, 3_000, 3_000),
            AudioItem("m", TrackKind.MUSIC, bit, 0, 0, 6_000),
        ),
    )

    @Test
    fun voiceAndEngineSides() {
        val p = plan()
        // A clip: its voice, the engine under it.
        assertEquals(SoundTarget.Clip(1) to SoundTarget.Item("e1"), EqGraph.sides(p, SoundTarget.Clip(1), 0))
        // The engine: the clip at the playhead.
        assertEquals(SoundTarget.Clip(1) to SoundTarget.Item("e2"), EqGraph.sides(p, SoundTarget.Item("e2"), 4_000))
        assertEquals(SoundTarget.Clip(0) to SoundTarget.Item("e2"), EqGraph.sides(p, SoundTarget.Item("e2"), 500))
        // Music: one sound, no switch.
        assertNull(EqGraph.sides(p, SoundTarget.Item("m"), 0))
        assertEquals(1, EqGraph.clipAt(p, 5_999))
        assertEquals(1, EqGraph.clipAt(p, 60_000))
    }

    @Test
    fun theEngineEqIsForEveryEnginePieceTheVoiceForOneClip() {
        val gains = listOf(1f, 2f, 0f, -3f, 0f)
        val e = EqGraph.withEq(plan(), SoundTarget.Item("e1"), gains)
        assertEquals(gains, EqGraph.eqOf(e, SoundTarget.Item("e1")))
        assertEquals(gains, EqGraph.eqOf(e, SoundTarget.Item("e2")))
        assertNull(fxOf(e, SoundTarget.Item("m")))
        assertNull(fxOf(e, SoundTarget.Clip(0)))
        val v = EqGraph.withBand(plan(), SoundTarget.Clip(0), 3, 4.3f)
        assertEquals(listOf(0f, 0f, 0f, 4.5f, 0f), EqGraph.eqOf(v, SoundTarget.Clip(0)))
        assertEquals(true, fxOf(v, SoundTarget.Clip(0))?.eqOn)
        assertNull(fxOf(v, SoundTarget.Clip(1)))
        // EQ switched off: flat on the graph, the settings kept.
        val off = v.copy(segments = v.segments.mapIndexed { k, s -> if (k == 0) (s as ClipSegment).copy(fx = s.fx!!.copy(eqOn = false)) else s })
        assertEquals(List(5) { 0f }, EqGraph.eqOf(off, SoundTarget.Clip(0)))
    }

    @Test
    fun theDipsDepthAndSpeed() {
        // Before "Comes back" is chosen: 150 ms down and up, as Reels already made sound.
        assertEquals(150L to 150L, SoundLines.duckRamps(SoundShape()))
        assertEquals(80L to 400L, SoundLines.duckRamps(SoundShape(duckBackMs = 400)))
        assertEquals(80L to 1_000L, SoundLines.duckRamps(SoundShape(duckBackMs = 5_000)))
        // Down fast, back slowly.
        val g = GainProcessor.ducking(listOf(1_000L..2_000L), 0.2f, 80, 400)
        assertEquals(1f, g(900_000), 1e-6f)
        assertEquals(0.6f, g(960_000), 1e-3f)
        assertEquals(0.2f, g(1_500_000), 1e-6f)
        assertEquals(0.6f, g(2_200_000), 1e-3f)
        assertEquals(1f, g(2_400_000), 1e-6f)
        // The old call is unchanged.
        assertEquals(GainProcessor.ducking(listOf(1_000L..2_000L), 0.3f, 150)(2_075_000), GainProcessor.ducking(listOf(1_000L..2_000L), 0.3f)(2_075_000))
        // Depth in dB: 30% is about −10 dB; the floor is silent.
        assertEquals(-10.46f, SoundLines.duckDb(0.3f), 0.01f)
        assertEquals(-30f, SoundLines.duckDb(0f))
        assertEquals(0f, SoundLines.duckLevelOf(-30f))
        assertEquals(1f, SoundLines.duckLevelOf(0f))
        assertEquals(0.5f, SoundLines.duckLevelOf(SoundLines.duckDb(0.5f)), 1e-5f)
    }

    @Test
    fun theDipsSpeedIsSaved() {
        val s = SoundShape(duckLevel = 0.1f, duckBackMs = 400)
        assertEquals(s, SoundLines.fromJson(SoundLines.toJson(s)))
        // Reels saved before it: none chosen.
        assertNull(SoundLines.fromJson(SoundLines.toJson(SoundShape(duckLevel = 0.3f))).duckBackMs)
        assertTrue(!SoundLines.toJson(SoundShape()).has("duckBack"))
    }
}
