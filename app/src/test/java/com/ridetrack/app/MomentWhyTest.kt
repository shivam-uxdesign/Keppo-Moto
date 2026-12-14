package com.ridetrack.app

import com.ridetrack.app.moments.Moment
import com.ridetrack.app.moments.MomentKind
import com.ridetrack.app.moments.MomentSource
import com.ridetrack.app.moments.MomentWhy
import com.ridetrack.app.moments.exportName
import com.ridetrack.app.moments.withWhy
import com.ridetrack.telemetry.model.RideEventType
import com.ridetrack.telemetry.moments.SpeechGate
import com.ridetrack.telemetry.moments.VoiceGate
import java.io.File
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MomentWhyTest {
    private fun clip(types: Set<RideEventType>, source: MomentSource = MomentSource.EVENT, why: MomentWhy? = null) = Moment(
        id = "a", rideId = "r", kind = MomentKind.CLIP, types = types, timeMillis = 1_796_368_192_000L,
        latitude = null, longitude = null, speedMps = 26.7, peakValue = null, file = File("clip.mp4"), thumb = null,
        durationMillis = 20_000, starred = false, source = source, why = why,
    )

    private fun heard(vararg rules: SpeechGate.Rule) = SpeechGate.Heard(rules.toSet(), 7.4f, 0.82f, null, 4.1f)

    @Test
    fun `the plain line says what started it, and the speed`() {
        val voice = clip(setOf(RideEventType.VOICE), why = MomentWhy.voice(heard(SpeechGate.Rule.VOICE, SpeechGate.Rule.HIGH), 96f, 1f))
        assertEquals("Your voice · clearly heard · 96 km/h", MomentWhy.line(voice, "96 km/h"))
        val twoMic = clip(setOf(RideEventType.VOICE), why = MomentWhy.voice(heard(SpeechGate.Rule.HIGH), 96f, 1f))
        assertEquals("Your voice? · helmet mic louder than engine mic, could be wind", MomentWhy.line(twoMic, null))
        assertEquals("Engine rev · 12 km/h", MomentWhy.line(clip(setOf(RideEventType.ENGINE_REV, RideEventType.VOICE)), "12 km/h"))
        assertEquals("You pressed record", MomentWhy.line(clip(emptySet(), MomentSource.MANUAL), null))
        assertEquals("Hard braking", MomentWhy.line(clip(setOf(RideEventType.HARD_BRAKE)), null))
    }

    @Test
    fun `older clips are told from their types, without claiming more`() {
        assertEquals("Your voice", MomentWhy.line(clip(setOf(RideEventType.VOICE, RideEventType.ENGINE_REV)), null))
        assertEquals("voice", MomentWhy.key(clip(setOf(RideEventType.VOICE))))
    }

    @Test
    fun `talking that started a video with an event waiting is still the voice`() {
        val m = clip(setOf(RideEventType.ENGINE_REV, RideEventType.VOICE), why = MomentWhy.voice(heard(SpeechGate.Rule.VOICE), 10f, 0.2f))
        assertEquals("voice", MomentWhy.key(m))
    }

    @Test
    fun `stored and read back the same, notes with odd characters included`() {
        val w = MomentWhy.voice(heard(SpeechGate.Rule.VOICE, SpeechGate.Rule.HIGH), 96f, 1f)
            .copy(oneMic = "one mic: 12 s; receiver=Mono 100%")
        val back = MomentWhy.decode(MomentWhy.encode(w))
        assertEquals(w.starter, back?.starter)
        assertEquals(w.rules, back?.rules)
        assertEquals(w.oneMic, back?.oneMic)
        assertEquals(0.82f, back?.voice)
        assertNull(MomentWhy.decode("starter=NOPE"))
    }

    @Test
    fun `the numbers for the export`() {
        val w = MomentWhy.voice(heard(SpeechGate.Rule.VOICE, SpeechGate.Rule.HIGH), 96f, 1f)
        assertEquals("voice 0.82 · +7 dB over background · high +4 dB · wind 1.00 · rules voice+high · 96 km/h", w.numbers())
    }

    @Test
    fun `a clip saved without talking gets its reason and one-mic note stored`() {
        val m = clip(setOf(RideEventType.ENGINE_REV)).withWhy(null, 10.0, "one mic: 5 s")
        assertEquals(MomentWhy.Starter.ENGINE_REV, m.why?.starter)
        assertEquals(36f, m.why?.speedKmh)
        assertEquals("one mic: 5 s", m.why?.oneMic)
    }

    @Test
    fun `the export name matches the audio files`() {
        // 1_796_368_192_000 ms = 07:09:52 UTC.
        assertEquals("07-09-52 VOICE+ENGINE_REV", clip(linkedSetOf(RideEventType.VOICE, RideEventType.ENGINE_REV)).exportName(ZoneOffset.UTC))
        assertEquals("07-09-52 MANUAL", clip(emptySet(), MomentSource.MANUAL).exportName(ZoneOffset.UTC))
    }

    @Test
    fun theVoiceGateSaysCrispOrVoiceAndKeepsItsNumbers() {
        val crisp = MomentWhy.voice(VoiceGate.Heard(setOf(VoiceGate.Rule.CRISP), 0.1f, -6.5f, -8f), 80f, 1f)
        assertEquals(MomentWhy.Starter.VOICE_CRISP, crisp.starter)
        val m = clip(setOf(RideEventType.VOICE), why = crisp)
        assertEquals("Your voice · crisp on the helmet mic · 80 km/h", MomentWhy.line(m, "80 km/h"))
        assertEquals("voice", MomentWhy.key(m))
        assertEquals(crisp, MomentWhy.decode(MomentWhy.encode(crisp)))
        assertEquals(true, crisp.heard)
        assertEquals(true, crisp.numbers().contains("crisp -6.5 dB · bar -8.0 dB"))
        val voice = MomentWhy.voice(VoiceGate.Heard(setOf(VoiceGate.Rule.VOICE, VoiceGate.Rule.CRISP), 0.9f, -3f, -6f), 5f, 0f)
        assertEquals("Your voice · clearly heard", MomentWhy.line(clip(setOf(RideEventType.VOICE), why = voice), null))
    }
}

