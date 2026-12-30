package com.ridetrack.app

import com.ridetrack.app.studio.CleanSound
import com.ridetrack.app.studio.GapRepair
import com.ridetrack.app.studio.LosslessMatch
import com.ridetrack.app.studio.SoundFx
import com.ridetrack.app.studio.SoundFxJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class CleanSoundTest {
    private val rate = 48_000
    private fun tone(n: Int, seed: Long = 3) = java.util.Random(seed).let { r -> FloatArray(n) { (0.3 * sin(2 * PI * 300 * it / rate) + 0.05 * r.nextGaussian()).toFloat() } }
    private fun rms(x: FloatArray, a: Int, b: Int) = sqrt((a until b).sumOf { x[it].toDouble() * x[it] } / (b - a))

    @Test
    fun dropoutFilledSmoothly_otherSoundUntouched() {
        val x = tone(rate)
        val gap = 20_000 until 20_000 + rate / 10 // 100 ms of the mic's digital silence
        for (i in gap) x[i] = 0f
        val (y, n) = GapRepair.fill(x, rate)
        assertEquals(1, n)
        assertTrue(rms(y, gap.first, gap.last + 1) > 0.1)
        for (i in 0 until gap.first) assertEquals(x[i], y[i], 0f)
        for (i in gap.last + 1 until x.size) assertEquals(x[i], y[i], 0f)
        // No step at either edge.
        assertTrue(abs(y[gap.first] - y[gap.first - 1]) < 0.2f)
        assertTrue(abs(y[gap.last + 1] - y[gap.last]) < 0.2f)
    }

    @Test
    fun quietStartAndLongMuteAreLeftAlone() {
        val x = tone(rate * 3)
        for (i in 0 until 4_000) x[i] = 0f // the start of the sound, not a dropout
        for (i in rate until rate * 2) x[i] = 0f // a second's mute: too long for a dropout
        val (y, n) = GapRepair.fill(x, rate)
        assertEquals(0, n)
        for (i in x.indices) assertEquals(x[i], y[i], 0f)
    }

    @Test
    fun losslessLinesUpToTheSample() {
        val signal = tone(rate * 20, 7)
        val at = 123_457
        // The track: a lightly changed copy (as compression does) of 4 s of it.
        val r = java.util.Random(9)
        val track = FloatArray(rate * 4) { signal[at + it] + 0.01f * r.nextGaussian().toFloat() }
        assertEquals(at, LosslessMatch.offset(track.copyOf(rate * 2), signal))
        assertTrue(LosslessMatch.likeness(track.copyOfRange(rate * 2, rate * 4), signal, at + rate * 2) > 0.9)
    }

    @Test
    fun noLineUpWithADifferentSound() {
        val signal = tone(rate * 10, 7)
        val other = java.util.Random(11).let { r -> FloatArray(rate * 2) { r.nextGaussian().toFloat() * 0.2f } }
        assertNull(LosslessMatch.offset(other, signal))
    }

    @Test
    fun lowCutTakesRumbleKeepsVoice() {
        val rumble = FloatArray(rate) { (0.3 * sin(2 * PI * 25 * it / rate)).toFloat() }
        val voice = FloatArray(rate) { (0.3 * sin(2 * PI * 400 * it / rate)).toFloat() }
        val r = CleanSound.lowCut(rumble, rate, CleanSound.VOICE_LOW_CUT_HZ)
        val v = CleanSound.lowCut(voice, rate, CleanSound.VOICE_LOW_CUT_HZ)
        assertTrue(rms(r, rate / 2, rate) < 0.01)
        assertTrue(rms(v, rate / 2, rate) > 0.2)
    }

    @Test
    fun recipes() {
        val cut = floatArrayOf(1f, 0.5f)
        val voice = floatArrayOf(0.8f, 0f)
        val m = CleanSound.voiceMix(cut, voice)
        assertEquals(0.8f + 0.2f * CleanSound.VOICE_BACKGROUND, m[0], 1e-6f)
        val e = CleanSound.engineMix(cut, voice)
        assertEquals(0.2f, e[0], 1e-6f)
        assertEquals(0.5f, e[1], 1e-6f)
    }

    @Test
    fun cleanIsSavedAndNeedsPreparing() {
        val fx = SoundFx(cleanOn = true, clean = 0.7f)
        assertTrue(fx.active)
        assertTrue(fx.prepared)
        val back = SoundFxJson.read(SoundFxJson.write(fx))!!
        assertTrue(back.cleanOn)
        assertEquals(0.7f, back.clean, 1e-6f)
        assertFalse(fx.allOff().cleanOn)
        // Older edits (no clean in them) read as off at full amount.
        val old = SoundFxJson.read(org.json.JSONObject().put("noiseOn", true))!!
        assertFalse(old.cleanOn)
        assertEquals(1f, old.clean, 0f)
    }
}
