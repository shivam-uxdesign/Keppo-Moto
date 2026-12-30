package com.ridetrack.telemetry.moments

/**
 * Both mics exactly as recorded, kept for every video (29 Dec 2026: Studio cleans from the
 * original, not from the compressed track). The last [holdMicros] of sound waits here; a
 * video asks for its stretch ([want], look-back included, open-ended while it's filming), and
 * sound is decided once it's [holdMicros] old (nothing can ask for it after that, the video
 * buffer is shorter): wanted sound goes to a [Sink], one per unbroken stretch, the rest is
 * dropped. A change of rate or channels (the mic reopened) starts a new sink. [close] decides
 * the rest. Times are wall-clock µs. Thread-safe. Pure.
 */
class LosslessTape(
    private val holdMicros: Long = 50_000_000L,
    private val open: (startMicros: Long, rate: Int, channels: Int) -> Sink,
) {
    interface Sink {
        /** [frames] frames of [pcm], interleaved. */
        fun write(pcm: ShortArray, frames: Int)
        fun close()
    }

    private class Chunk(val startMicros: Long, val rate: Int, val channels: Int, val pcm: ShortArray, val frames: Int) {
        val endMicros: Long get() = startMicros + frames * 1_000_000L / rate
    }

    private val held = ArrayDeque<Chunk>()
    private val spans = ArrayList<LongArray>() // [from, until]
    private var sink: Sink? = null
    private var sinkRate = 0
    private var sinkChannels = 0
    private var sinkEnd = Long.MIN_VALUE

    /** Sound written so far (frames). */
    var keptFrames = 0L
        private set

    /** Keep [fromMicros]..[untilMicros] (Long.MAX_VALUE: until [stopWanting]). */
    @Synchronized
    fun want(fromMicros: Long, untilMicros: Long) {
        spans += longArrayOf(fromMicros, untilMicros)
    }

    /** Open-ended wants end at [atMicros] (the video stopped). */
    @Synchronized
    fun stopWanting(atMicros: Long) {
        for (s in spans) if (s[1] == Long.MAX_VALUE) s[1] = atMicros
    }

    /** One chunk from the mic: [voice] and, with two mics, [engine] ([frames] each), starting at [startMicros]. */
    @Synchronized
    fun add(startMicros: Long, rate: Int, voice: ShortArray, engine: ShortArray?, frames: Int) {
        if (frames <= 0) return
        val ch = if (engine != null) 2 else 1
        val pcm = ShortArray(frames * ch)
        if (engine == null) {
            System.arraycopy(voice, 0, pcm, 0, frames)
        } else {
            for (i in 0 until frames) { pcm[2 * i] = voice[i]; pcm[2 * i + 1] = engine[i] }
        }
        held.addLast(Chunk(startMicros, rate, ch, pcm, frames))
        while (held.isNotEmpty() && startMicros - held.first().startMicros >= holdMicros) decide(held.removeFirst())
    }

    /** Decide everything still held, and close the sink (the ride ended). */
    @Synchronized
    fun close() {
        while (held.isNotEmpty()) decide(held.removeFirst())
        endSink()
        spans.clear()
    }

    private fun decide(c: Chunk) {
        // Wants that ended before this sound can't ask for anything again.
        spans.removeAll { it[1] <= c.startMicros }
        val wanted = spans.any { c.startMicros < it[1] && c.endMicros > it[0] }
        if (!wanted) { endSink(); return }
        // A gap in the sound (the mic reopened) or a new format: a new stretch.
        val gap = sink != null && c.startMicros - sinkEnd > GAP_MICROS
        if (sink != null && (gap || c.rate != sinkRate || c.channels != sinkChannels)) endSink()
        val s = sink ?: open(c.startMicros, c.rate, c.channels).also { sink = it; sinkRate = c.rate; sinkChannels = c.channels }
        s.write(c.pcm, c.frames)
        sinkEnd = c.endMicros
        keptFrames += c.frames
    }

    private fun endSink() {
        sink?.let { runCatching { it.close() } }
        sink = null
    }

    companion object {
        /** More than this between chunks is a break in the sound: the next stretch gets its own file. */
        const val GAP_MICROS = 500_000L
    }
}
