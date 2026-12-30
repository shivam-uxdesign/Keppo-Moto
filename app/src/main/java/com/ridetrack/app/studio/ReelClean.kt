package com.ridetrack.app.studio

/**
 * The Reel's one Clean (30 Dec 2026, replacing per-clip Clean, Noise, Voice ↔ Background and
 * "Clean up my voice"): on or off for the whole Reel, its voice strength on every clip, moved clip
 * sound and voice-over (all from the rider's mic), and its engine strength on the engine track.
 * A clip set to Original ([SoundFx.cleanSkip]) keeps its sound. The recipes are [CleanSound]'s.
 * Pure.
 */
object ReelClean {
    /** A clip's own sound as it plays. */
    fun forClip(plan: StudioPlan, c: ClipSegment): SoundFx? = with(plan, c.fx, plan.mix.voiceClean)

    /** A sound on its own row: the engine with the engine strength, a moved clip sound with the voice's; others as they are. */
    fun forAudio(plan: StudioPlan, a: AudioItem): SoundFx? = when (a.kind) {
        TrackKind.ENGINE -> with(plan, a.fx, plan.mix.engineClean)
        TrackKind.DETACHED -> with(plan, a.fx, plan.mix.voiceClean)
        else -> a.fx?.copy(cleanOn = false)
    }

    /** The voice-over (every take). */
    fun forVoiceOver(plan: StudioPlan): SoundFx? = with(plan, plan.sound.voiceFx, plan.mix.voiceClean)

    private fun with(plan: StudioPlan, fx: SoundFx?, amount: Float): SoundFx? {
        val on = plan.mix.reelClean && amount > 0f && fx?.cleanSkip != true
        if (!on) return fx?.copy(cleanOn = false)
        return (fx ?: SoundFx()).copy(cleanOn = true, clean = amount.coerceIn(0f, 1f))
    }

    /**
     * An older Reel with the old ways of cleaning: "Clean up my voice", Noise or Voice ↔ Background
     * on a sound, or a sound's own Clean. They become the Reel's Clean, so nothing loses its sound.
     */
    fun upgrade(plan: StudioPlan): StudioPlan {
        fun old(f: SoundFx?) = f != null && (f.noiseOn || f.voiceOn || f.cleanOn)
        val had = plan.mix.cleanVoice || plan.segments.any { (it as? ClipSegment)?.fx.let(::old) } ||
            plan.audio.any { old(it.fx) } || old(plan.sound.voiceFx)
        if (!had) return plan
        fun clear(f: SoundFx?) = f?.copy(noiseOn = false, voiceOn = false, cleanOn = false)
        return plan.copy(
            mix = plan.mix.copy(reelClean = true, cleanVoice = false),
            segments = plan.segments.map { if (it is ClipSegment && it.fx != null) it.copy(fx = clear(it.fx)) else it },
            audio = plan.audio.map { if (it.fx != null) it.copy(fx = clear(it.fx)) else it },
            sound = plan.sound.copy(voiceFx = clear(plan.sound.voiceFx)),
        )
    }
}
