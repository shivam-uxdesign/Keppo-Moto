package com.ridetrack.app.studio

import org.json.JSONObject
import java.io.File

/** What happens to the horns and bumps found on the engine mic. */
enum class HornMode(val label: String, val choice: NoiseChoice) {
    LOWER("Lowered", NoiseChoice.REDUCE),
    REMOVE("Removed", NoiseChoice.MUTE),
    KEEP("Kept", NoiseChoice.KEEP),
}

/** How quickly the engine comes back up after you stop talking. */
enum class DuckSpeed(val label: String, val backMs: Long) {
    QUICK("Quick", 150),
    NORMAL("Normal", 400),
    SLOW("Slow", 900),
}

/**
 * One moment's sound, kept next to it (`<clip>.sound.json`), set in the moment viewer's Sound
 * panel (31 Dec 2026). Used when the moment is shared or saved, and carried into Studio: its
 * Original or Clean and each mic's own rows go onto the clip and its engine track there.
 * Clean is on by default. The defaults follow the sound engineer review of 30 Dec: the engine
 * 9 dB under the voice and dipped 6 dB more while you talk, Even out at a quarter.
 */
data class MomentSoundSettings(
    val clean: Boolean = true,
    val strength: CleanStrength = CleanStrength.NORMAL,
    /** How much of your voice is taken out of the engine mic, 0..1. */
    val engineClean: Float = ENGINE_CLEAN,
    /** Each mic's level, 0..2. */
    val voice: Float = 1f,
    val engine: Float = ENGINE_LEVEL,
    val fadeInMs: Long = 0,
    val fadeOutMs: Long = 0,
    /** The engine dips while you talk: by [duckDb], back up at [duckSpeed]. */
    val duck: Boolean = true,
    val duckDb: Float = -6f,
    val duckSpeed: DuckSpeed = DuckSpeed.NORMAL,
    val horns: HornMode = HornMode.LOWER,
    /** Each mic's own rows (wind, EQ, even out, soften S, fixes). Clean is set from [clean], not here. */
    val voiceFx: SoundFx = VOICE_FX,
    val engineFx: SoundFx = SoundFx(),
) {
    /** The voice as it plays: these rows with Clean at its strength. */
    val voicePlay: SoundFx get() = voiceFx.copy(cleanOn = clean, clean = strength.amount, noiseOn = false, voiceOn = false, cleanSkip = false)

    /** The engine as it plays: its rows with Clean at [engineClean]. */
    val enginePlay: SoundFx get() = engineFx.copy(cleanOn = clean && engineClean > 0f, clean = engineClean, noiseOn = false, voiceOn = false, cleanSkip = false)

    /** As Studio has them on the clip and its engine track: its rows, and Original as "this sound: Original" (the Reel's Clean decides the rest). */
    val voiceInReel: SoundFx get() = voiceFx.copy(cleanOn = false, noiseOn = false, voiceOn = false, cleanSkip = !clean)
    val engineInReel: SoundFx get() = engineFx.copy(cleanOn = false, noiseOn = false, voiceOn = false, cleanSkip = !clean)

    companion object {
        /** The engine 9 dB under the voice. */
        const val ENGINE_LEVEL = 0.35f
        val VOICE_FX = SoundFx(evenOn = true, even = 0.25f)
    }
}

/** [MomentSoundSettings] ↔ JSON, and its file next to the clip. Pure apart from the file. */
object MomentSoundJson {
    fun fileOf(clip: File) = File(clip.parentFile, clip.name + ".sound.json")

    fun write(s: MomentSoundSettings): JSONObject = JSONObject()
        .put("clean", s.clean).put("strength", s.strength.name).put("engineClean", s.engineClean.toDouble())
        .put("voice", s.voice.toDouble()).put("engine", s.engine.toDouble())
        .put("fadeIn", s.fadeInMs).put("fadeOut", s.fadeOutMs)
        .put("duck", s.duck).put("duckDb", s.duckDb.toDouble()).put("duckSpeed", s.duckSpeed.name)
        .put("horns", s.horns.name)
        .put("voiceFx", SoundFxJson.write(s.voiceFx)).put("engineFx", SoundFxJson.write(s.engineFx))

    fun read(o: JSONObject?): MomentSoundSettings? = o?.let {
        runCatching {
            val d = MomentSoundSettings()
            MomentSoundSettings(
                clean = o.optBoolean("clean", d.clean),
                strength = CleanStrength.entries.firstOrNull { it.name == o.optString("strength") } ?: d.strength,
                engineClean = o.optDouble("engineClean", d.engineClean.toDouble()).toFloat().coerceIn(0f, 1f),
                voice = o.optDouble("voice", d.voice.toDouble()).toFloat().coerceIn(0f, 2f),
                engine = o.optDouble("engine", d.engine.toDouble()).toFloat().coerceIn(0f, 2f),
                fadeInMs = o.optLong("fadeIn", 0).coerceIn(0, SoundLines.MAX_FADE_MS),
                fadeOutMs = o.optLong("fadeOut", 0).coerceIn(0, SoundLines.MAX_FADE_MS),
                duck = o.optBoolean("duck", d.duck),
                duckDb = o.optDouble("duckDb", d.duckDb.toDouble()).toFloat().coerceIn(-30f, 0f),
                duckSpeed = DuckSpeed.entries.firstOrNull { it.name == o.optString("duckSpeed") } ?: d.duckSpeed,
                horns = HornMode.entries.firstOrNull { it.name == o.optString("horns") } ?: d.horns,
                voiceFx = SoundFxJson.read(o.optJSONObject("voiceFx")) ?: d.voiceFx,
                engineFx = SoundFxJson.read(o.optJSONObject("engineFx")) ?: d.engineFx,
            )
        }.getOrNull()
    }

    /** The clip's sound settings: null when none were saved (the defaults apply). */
    fun load(clip: File): MomentSoundSettings? =
        fileOf(clip).takeIf { it.isFile }?.let { f -> runCatching { read(JSONObject(f.readText())) }.getOrNull() }

    fun save(clip: File, s: MomentSoundSettings) {
        val f = fileOf(clip)
        if (s == MomentSoundSettings()) f.delete() else f.writeAtomically(write(s).toString())
    }
}

/**
 * A moment's sound carried into a Reel: each clip (and its engine track, and its sound moved to
 * its own row) that has no sound settings of its own yet takes its moment's rows and its Original
 * or Clean. Only moments whose Sound panel was set carry anything; a sound changed in Studio keeps
 * Studio's settings. Pure, unit-tested.
 */
object MomentSoundCarry {
    fun apply(plan: StudioPlan, sounds: Map<String, MomentSoundSettings>): StudioPlan {
        if (sounds.isEmpty()) return plan
        var changed = false
        val segments = plan.segments.map { sg ->
            if (sg !is ClipSegment || sg.fx != null || sg.tail || sg.still != null) return@map sg
            sounds[sg.bit.momentId]?.let { changed = true; sg.copy(fx = it.voiceInReel) } ?: sg
        }
        val audio = plan.audio.map { a ->
            if (a.fx != null) return@map a
            val s = sounds[a.bit.momentId] ?: return@map a
            when (a.kind) {
                TrackKind.ENGINE -> s.engineInReel
                TrackKind.DETACHED -> s.voiceInReel
                else -> null
            }?.let { changed = true; a.copy(fx = it) } ?: a
        }
        return if (changed) plan.copy(segments = segments, audio = audio) else plan
    }
}
