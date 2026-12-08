package com.ridetrack.telemetry.moments

/**
 * Timestamps for a long recording written as it's filmed: the file starts at its first
 * keyframe, and pausing leaves no gap. After a resume, video waits for the next keyframe
 * (so it decodes) and audio waits for the video, keeping the two in step.
 * Times are wall-clock µs in, presentation µs out; null = leave the sample out.
 */
class LiveTimeline {
    private var base = -1L
    /** Total paused time cut out so far. */
    private var shift = 0L
    private var pausedAt = -1L
    private var awaitingKey = false
    /** Audio before this belongs to the paused stretch. */
    private var audioFrom = Long.MIN_VALUE
    private var lastVideo = -1L
    private var lastAudio = -1L
    private var lastExtra = -1L
    private var lastWall = -1L

    val paused: Boolean get() = pausedAt >= 0

    /** Length written so far (µs of video). */
    val lengthMicros: Long get() = lastVideo.coerceAtLeast(0)

    fun pause() {
        if (pausedAt < 0 && base >= 0) pausedAt = lastWall.coerceAtLeast(base)
    }

    fun resume() {
        if (pausedAt >= 0) awaitingKey = true
    }

    fun video(wallMicros: Long, keyFrame: Boolean): Long? {
        if (base < 0) {
            if (!keyFrame) return null
            base = wallMicros
            audioFrom = wallMicros
        }
        if (pausedAt >= 0) {
            if (!awaitingKey || !keyFrame || wallMicros <= pausedAt) return null
            shift += wallMicros - pausedAt
            pausedAt = -1
            awaitingKey = false
            audioFrom = wallMicros
        }
        lastWall = wallMicros
        val pts = maxOf(wallMicros - base - shift, lastVideo + 1)
        lastVideo = pts
        return pts
    }

    fun audio(wallMicros: Long): Long? {
        if (base < 0 || pausedAt >= 0 || !inSound(wallMicros, lastAudio)) return null
        val pts = maxOf(wallMicros - base - shift, lastAudio + 1)
        lastAudio = pts
        return pts
    }

    /** The second sound track (the engine mic): on the same timeline as [audio], so the two line up. */
    fun extra(wallMicros: Long): Long? {
        if (base < 0 || pausedAt >= 0 || !inSound(wallMicros, lastExtra)) return null
        val pts = maxOf(wallMicros - base - shift, lastExtra + 1)
        lastExtra = pts
        return pts
    }

    /**
     * Each track's first sound is the frame that holds the first picture's moment, written at 0;
     * see [soundFrom]. (A file's first sound sample always plays at its start: a track starting
     * a little after 0 kept that offset next to the picture but lost it in the engine's own file,
     * so the two sounds were 0–43 ms apart: 4 Dec.)
     */
    private fun inSound(wallMicros: Long, last: Long): Boolean =
        wallMicros >= audioFrom || (last < 0 && wallMicros > audioFrom - AAC_FRAME_MICROS)
}

/** One AAC frame: 1024 samples at 44.1 kHz, rounded up (µs). */
const val AAC_FRAME_MICROS = 23_300L

/**
 * A clip's sound from [baseMicros] (its first picture): from the frame that holds that moment,
 * so every sound file of the clip starts on the same sample and plays at 0. The sound may lead
 * the picture by less than a frame (23 ms), the same in every file.
 */
fun soundFrom(samples: List<EncodedSample>, baseMicros: Long): List<EncodedSample> {
    val i = samples.indexOfFirst { it.wallMicros >= baseMicros }
    if (i < 0) return samples.lastOrNull()?.takeIf { it.wallMicros > baseMicros - AAC_FRAME_MICROS }?.let { listOf(it) } ?: emptyList()
    val from = if (i > 0 && samples[i].wallMicros > baseMicros && samples[i - 1].wallMicros > baseMicros - AAC_FRAME_MICROS) i - 1 else i
    return samples.subList(from, samples.size)
}
