package com.ridetrack.app

import com.ridetrack.app.moments.LosslessFiles
import com.ridetrack.app.studio.AudioItem
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.SoundFx
import com.ridetrack.app.studio.ReelClean
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TrackKind
import com.ridetrack.app.studio.TrackMix
import com.ridetrack.app.studio.Vibe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelCleanTest {
    private val bit = Bit("a#0", "a", 10_000, 0, 10_000, 1, emptyList(), 40.0, 3f)
    private fun clip(fx: SoundFx? = null) = ClipSegment(bit, 0, 3_000, emptyList(), hook = false, fx = fx)
    private val engine = AudioItem("e", TrackKind.ENGINE, bit, 0, 0, 3_000, file = "x.engine.m4a")

    @Test
    fun `one Clean for the Reel with its voice and engine strengths`() {
        val p = StudioPlan(listOf(clip(), clip(SoundFx(cleanSkip = true))), Vibe.HYPE, audio = listOf(engine), mix = TrackMix(voiceClean = 0.6f, engineClean = 0.3f))
        val c = ReelClean.forClip(p, p.segments[0] as ClipSegment)!!
        assertTrue(c.cleanOn); assertEquals(0.6f, c.clean)
        assertFalse(ReelClean.forClip(p, p.segments[1] as ClipSegment)!!.cleanOn)
        assertEquals(0.3f, ReelClean.forAudio(p, engine)!!.clean)
        assertEquals(0.6f, ReelClean.forVoiceOver(p)!!.clean)
        val off = p.copy(mix = p.mix.copy(reelClean = false))
        assertNull(ReelClean.forClip(off, off.segments[0] as ClipSegment))
        assertFalse(ReelClean.forAudio(off, engine.copy(fx = SoundFx(cleanOn = true)))!!.cleanOn)
    }

    @Test
    fun `older Reels keep their cleaning as the Reel's Clean`() {
        val old = StudioPlan(listOf(clip(SoundFx(noiseOn = true, eqOn = true))), Vibe.HYPE, mix = TrackMix(reelClean = false))
        val up = ReelClean.upgrade(old)
        assertTrue(up.mix.reelClean)
        val fx = (up.segments[0] as ClipSegment).fx!!
        assertFalse(fx.noiseOn); assertTrue(fx.eqOn)
        val plain = StudioPlan(listOf(clip()), Vibe.HYPE, mix = TrackMix(reelClean = false))
        assertFalse(ReelClean.upgrade(plain).mix.reelClean)
        assertTrue(ReelClean.upgrade(plain.copy(mix = plain.mix.copy(cleanVoice = true))).mix.reelClean)
    }

    @Test
    fun `a lossless stretch goes once no video uses it`() {
        val files = listOf(Triple("1.flac", 0L, 60_000L), Triple("2.flac", 100_000L, 160_000L))
        assertEquals(listOf("2.flac"), LosslessFiles.unused(files, listOf(10_000L to 20_000L)))
        assertEquals(emptyList<String>(), LosslessFiles.unused(files, listOf(10_000L to 20_000L, 159_000L to 170_000L)))
        assertEquals(listOf("1.flac", "2.flac"), LosslessFiles.unused(files, emptyList()))
    }
}
