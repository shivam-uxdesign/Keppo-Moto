package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.ClipTools
import com.ridetrack.app.studio.LookJson
import com.ridetrack.app.studio.SoundLines
import com.ridetrack.app.studio.SoundShape
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TakeSound
import com.ridetrack.app.studio.Transition
import com.ridetrack.app.studio.TransitionKind
import com.ridetrack.app.studio.TransitionLength
import com.ridetrack.app.studio.Vibe
import com.ridetrack.app.studio.VolumePoint
import kotlin.test.Test
import kotlin.test.assertEquals

/** Each sound's own fades and line (takes, music), and the Reel-wide transitions. */
class SoundAndCutsTest {
    private fun bit(id: String) = Bit("$id#0", id, 10_000, 0, 10_000, 1_000_000, emptyList(), 40.0, 3f)
    private fun plan() = StudioPlan((0 until 4).map { ClipSegment(bit("c$it"), 0, 3_000, emptyList(), hook = false) }, Vibe.HYPE)

    @Test
    fun `a fade at an item's own edges`() {
        assertEquals(0f, SoundLines.edge(0, 4_000, 1_000, 0), 1e-4f)
        assertEquals(0.5f, SoundLines.edge(500, 4_000, 1_000, 0), 1e-4f)
        assertEquals(1f, SoundLines.edge(2_000, 4_000, 1_000, 1_000), 1e-4f)
        assertEquals(0.5f, SoundLines.edge(3_500, 4_000, 0, 1_000), 1e-4f)
    }

    @Test
    fun `a take's level, line and fades`() {
        val t = TakeSound(level = 0.5f, fadeInMs = 1_000)
        assertEquals(0.25f, SoundLines.take(t, 500, 4_000), 1e-4f)
        assertEquals(0.5f, SoundLines.take(t, 2_000, 4_000), 1e-4f)
        assertEquals(1f, SoundLines.take(null, 0, 4_000), 1e-4f)
    }

    @Test
    fun `take sounds and the music line survive saving, and old saves have none`() {
        val s = SoundShape(takes = mapOf("take-1.pcm" to TakeSound(0.8f, 300, 700, listOf(VolumePoint(1_000, 0.4f)), deleted = true)), musicLine = listOf(VolumePoint(2_000, 0.3f)))
        val back = SoundLines.fromJson(SoundLines.toJson(s))
        assertEquals(s.takes, back.takes)
        assertEquals(s.musicLine, back.musicLine)
        assertEquals(SoundShape(), SoundLines.fromJson(SoundLines.toJson(SoundShape())))
    }

    @Test
    fun `Reel-wide transitions leave cuts set by hand, unless asked`() {
        var p = ClipTools.transition(plan(), 2, Transition(TransitionKind.FADE, byHand = true))
        p = ClipTools.transitionReel(p, Transition(TransitionKind.WHIP, TransitionLength.SHORT), alsoByHand = false)
        assertEquals(TransitionKind.WHIP, (p.segments[1] as ClipSegment).transition?.kind)
        assertEquals(TransitionKind.FADE, (p.segments[2] as ClipSegment).transition?.kind)
        assertEquals(1, ClipTools.byHand(p))
        assertEquals(Transition(TransitionKind.WHIP, TransitionLength.SHORT), ClipTools.reelTransition(p))
        p = ClipTools.transitionReel(p, Transition(TransitionKind.WHIP), alsoByHand = true)
        assertEquals(TransitionKind.WHIP, (p.segments[2] as ClipSegment).transition?.kind)
        assertEquals(0, ClipTools.byHand(p))
        // The first clip has no cut before it.
        assertEquals(null, (p.segments[0] as ClipSegment).transition)
    }

    @Test
    fun `set by hand survives saving`() {
        val t = Transition(TransitionKind.FADE, customMs = 400, byHand = true)
        assertEquals(t, LookJson.transition(LookJson.transition(t)))
        assertEquals(false, LookJson.transition(LookJson.transition(Transition())).byHand)
    }
}
