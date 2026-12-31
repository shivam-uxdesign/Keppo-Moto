package com.ridetrack.app

import com.ridetrack.app.studio.AudioItem
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.CleanStrength
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.DuckSpeed
import com.ridetrack.app.studio.Ease
import com.ridetrack.app.studio.FixBox
import com.ridetrack.app.studio.FxSummary
import com.ridetrack.app.studio.HornMode
import com.ridetrack.app.studio.MomentMix
import com.ridetrack.app.studio.MomentSoundCarry
import com.ridetrack.app.studio.MomentSoundJson
import com.ridetrack.app.studio.MomentSoundSettings
import com.ridetrack.app.studio.ReelJson
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.SoundFx
import com.ridetrack.app.studio.SoundStyle
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TrackKind
import com.ridetrack.app.studio.TrackMix
import com.ridetrack.app.studio.Vibe
import com.ridetrack.app.studio.VolumeCurve
import com.ridetrack.app.studio.VolumePoint
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class MomentSoundTest {
    private val rate = 16_000

    private fun tone(ms: Int, amp: Float, hz: Double = 300.0) = FloatArray(rate * ms / 1000) { (amp * sin(2 * PI * hz * it / rate)).toFloat() }

    @Test
    fun `a moment's sound settings are kept and read back, junk reads as nothing`() {
        val s = MomentSoundSettings(
            clean = false, strength = CleanStrength.STRONG, engineClean = 0.3f, voice = 1.2f, engine = 0.5f, fadeInMs = 400, fadeOutMs = 900,
            duck = false, duckDb = -12f, duckSpeed = DuckSpeed.SLOW, horns = HornMode.REMOVE,
            voiceFx = SoundFx(windOn = true, eqOn = true, eq = listOf(1f, 2f, 0f, -1f, 3f), fixes = listOf(FixBox(10, 200, 400f, 900f))),
            engineFx = SoundFx(evenOn = true),
        )
        assertEquals(s, MomentSoundJson.read(MomentSoundJson.write(s)))
        assertEquals(MomentSoundSettings(), MomentSoundJson.read(JSONObject()))
        assertNull(MomentSoundJson.read(null))
    }

    @Test
    fun `Clean is on by default at Normal, and plays at its strength`() {
        val d = MomentSoundSettings()
        assertTrue(d.clean)
        assertTrue(d.voicePlay.cleanOn)
        assertEquals(CleanStrength.NORMAL.amount, d.voicePlay.clean)
        assertTrue(d.voicePlay.evenOn)
        assertEquals(1f, d.enginePlay.clean)
        assertFalse(d.copy(clean = false).voicePlay.cleanOn)
        assertFalse(d.copy(engineClean = 0f).enginePlay.cleanOn)
    }

    @Test
    fun `Clean's strengths keep less of the rest as they go up`() {
        assertEquals(CleanStrength.NORMAL, CleanStrength.of(0.9f))
        assertEquals(CleanStrength.STRONG, CleanStrength.of(1f))
        assertEquals(CleanStrength.LIGHT, CleanStrength.of(0.4f))
        // The rest kept: 1 − amount × (1 − 3%), in dB, near each strength's figure.
        CleanStrength.entries.forEach { st ->
            val rest = 1 - st.amount * (1 - com.ridetrack.app.studio.CleanSound.VOICE_BACKGROUND)
            assertEquals(st.restDb.toDouble(), 20 * kotlin.math.log10(rest.toDouble()), 1.0)
        }
    }

    @Test
    fun `talk is found where the voice is well above its quiet`() {
        val x = tone(1_000, 0.001f) + tone(1_500, 0.2f) + tone(1_000, 0.001f) + tone(80, 0.3f) + tone(1_000, 0.001f)
        val talk = MomentMix.talk(x, rate)
        assertEquals(1, talk.size)
        assertTrue(abs(talk[0].first - 1_000) <= 50)
        assertTrue(abs(talk[0].last - 2_500) <= 60)
    }

    @Test
    fun `the engine dips while you talk, fades shape the ends, nothing goes over the ceiling`() {
        val voice = FloatArray(rate * 3)
        val engine = tone(3_000, 0.5f, 120.0)
        val s = MomentSoundSettings(engine = 1f, duckDb = -12f, duckSpeed = DuckSpeed.QUICK)
        val out = MomentMix.mix(voice, engine, rate, s, listOf(1_000L until 2_000L))
        fun rms(fromMs: Int, toMs: Int) = MomentMix.rmsDb(out.copyOfRange(rate * fromMs / 1000, rate * toMs / 1000))
        assertEquals(-12.0, rms(1_200, 1_800) - rms(200, 800), 1.0)
        val loud = MomentMix.mix(tone(1_000, 0.9f), tone(1_000, 0.9f), rate, s.copy(duck = false), emptyList())
        assertTrue(loud.all { abs(it) <= 0.892f })
        val faded = MomentMix.mix(tone(2_000, 0.3f), null, rate, s.copy(fadeInMs = 500), emptyList())
        assertTrue(abs(faded[0]) < 1e-3f)
        assertTrue(MomentMix.rmsDb(faded.copyOfRange(0, rate / 10)) < MomentMix.rmsDb(faded.copyOfRange(rate, rate + rate / 10)) - 10)
    }

    @Test
    fun `shared sound lands at -14 LUFS, and volume lines shape each mic`() {
        val quiet = MomentMix.mix(tone(4_000, 0.1f), null, rate, MomentSoundSettings(), emptyList())
        assertEquals(-14.0, MomentMix.lufs(quiet, rate), 1.0)
        val asIs = MomentMix.mix(tone(4_000, 0.05f), null, rate, MomentSoundSettings(), emptyList(), level = false)
        assertTrue(MomentMix.lufs(asIs, rate) < -20)
        // Voice line down to a quarter from 2 s: 12 dB lower there.
        val line = listOf(VolumePoint(0, 1f), VolumePoint(1_900, 1f), VolumePoint(2_000, 0.25f))
        val lined = MomentMix.mix(tone(4_000, 0.1f), null, rate, MomentSoundSettings(voiceLine = line), emptyList(), level = false)
        fun rms(out: FloatArray, a: Int, b: Int) = MomentMix.rmsDb(out.copyOfRange(rate * a / 1000, rate * b / 1000))
        assertEquals(-12.0, rms(lined, 2_500, 3_500) - rms(lined, 500, 1_500), 0.5)
        // Lines are kept and read back.
        val st = MomentSoundSettings(voiceLine = line, engineLine = listOf(VolumePoint(500, 0.5f, Ease.SMOOTH)))
        assertEquals(st, MomentSoundJson.read(MomentSoundJson.write(st)))
    }

    @Test
    fun `styles set the mix in one tap, a changed one reads as custom`() {
        val d = MomentSoundSettings()
        assertEquals(SoundStyle.BALANCED, SoundStyle.of(d))
        SoundStyle.entries.forEach { assertEquals(it, SoundStyle.of(it.apply(d))) }
        val voice = SoundStyle.VOICE.apply(d)
        assertEquals(CleanStrength.STRONG, voice.strength)
        assertTrue(voice.engine < d.engine)
        assertFalse(SoundStyle.RECORDED.apply(d).clean)
        assertNull(SoundStyle.of(d.copy(engine = 0.9f)))
    }

    @Test
    fun `a moment's volume line goes into its Reel clip, cut to the part it shows`() {
        val line = listOf(VolumePoint(0, 1f), VolumePoint(4_000, 0.2f))
        val plan = StudioPlan(listOf(ClipSegment(bit, 2_000, 2_000, emptyList(), hook = false)), Vibe.HYPE)
        val seg = MomentSoundCarry.apply(plan, mapOf("a" to MomentSoundSettings(voiceLine = line))).segments[0] as ClipSegment
        assertEquals(0.6f, VolumeCurve.at(seg.curve, 0), 0.02f)
        assertEquals(0.2f, VolumeCurve.at(seg.curve, 2_000), 0.02f)
    }

    private val bit = Bit("a#0", "a", 10_000, 0, 10_000, 1, emptyList(), 40.0, 3f)
    private val other = bit.copy(id = "b#0", momentId = "b")

    @Test
    fun `a moment's sound goes onto its clips and engine in a Reel, never over Studio's own`() {
        val st = MomentSoundSettings(clean = false, voiceFx = SoundFx(deEssOn = true), engineFx = SoundFx(windOn = true))
        val plan = StudioPlan(
            listOf(ClipSegment(bit, 0, 3_000, emptyList(), hook = false), ClipSegment(bit, 3_000, 2_000, emptyList(), hook = false, fx = SoundFx(eqOn = true)), ClipSegment(other, 0, 2_000, emptyList(), hook = false)),
            Vibe.HYPE,
            audio = listOf(AudioItem("e", TrackKind.ENGINE, bit, 0, 0, 3_000, file = "a.engine.m4a"), AudioItem("m", TrackKind.MUSIC, bit, 0, 0, 3_000)),
        )
        val out = MomentSoundCarry.apply(plan, mapOf("a" to st))
        val c0 = (out.segments[0] as ClipSegment).fx!!
        assertTrue(c0.deEssOn); assertTrue(c0.cleanSkip); assertFalse(c0.cleanOn)
        assertTrue((out.segments[1] as ClipSegment).fx!!.eqOn)
        assertFalse((out.segments[1] as ClipSegment).fx!!.deEssOn)
        assertNull((out.segments[2] as ClipSegment).fx)
        assertTrue(out.audio[0].fx!!.windOn)
        assertNull(out.audio[1].fx)
        assertEquals(plan, MomentSoundCarry.apply(plan, emptyMap()))
        // Applied again, nothing changes.
        assertEquals(out, MomentSoundCarry.apply(out, mapOf("a" to st)))
    }

    @Test
    fun `older Reels at full Clean read as Normal`() {
        val plan = StudioPlan(listOf(ClipSegment(bit, 0, 3_000, emptyList(), hook = false)), Vibe.HYPE, mix = TrackMix(voiceClean = 1f))
        val p = ReelProject(
            id = "r", rideId = null, createdAt = 1, updatedAt = 1, title = "t", series = "", episode = 1, hookLine = "", postCaption = "", story = null,
            options = StudioOptions(), musicUri = null, musicName = null, plan = plan, takes = emptyList(), tips = emptyList(), durationMs = plan.totalMs,
        )
        val json = JSONObject(ReelJson.write(p))
        assertEquals(1f, ReelJson.read(json.toString())!!.plan.mix.voiceClean)
        // Without the version mark (saved before the strengths), 100% was the old recipe.
        json.getJSONObject("mix").remove("cleanV")
        assertEquals(CleanStrength.NORMAL.amount, ReelJson.read(json.toString())!!.plan.mix.voiceClean, 1e-4f)
    }

    @Test
    fun `folded rows say what they're set to`() {
        assertEquals("Auto (in Clean)", FxSummary.wind(SoundFx(), clean = true))
        assertEquals("Off", FxSummary.wind(SoundFx(), clean = false))
        assertEquals("120 Hz", FxSummary.wind(SoundFx(windOn = true), clean = true))
        assertEquals("Helmet voice · soften S", FxSummary.tone(SoundFx(eqOn = true, eq = listOf(-6f, -3f, 0f, 4f, 2f), deEssOn = true)))
        assertEquals("Custom", FxSummary.tone(SoundFx(eqOn = true, eq = listOf(1f, 0f, 0f, 0f, 0f))))
        assertEquals("Off", FxSummary.tone(SoundFx(eqOn = true)))
        assertEquals("25%", FxSummary.even(MomentSoundSettings.VOICE_FX))
        assertEquals("None", FxSummary.fixes(SoundFx()))
    }
}
