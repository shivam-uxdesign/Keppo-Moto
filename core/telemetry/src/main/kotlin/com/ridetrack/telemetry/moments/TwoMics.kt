package com.ridetrack.telemetry.moments

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * A two-transmitter receiver (DJI Mic Mini in its mono setting) sends one mic on the left
 * channel and the other on the right. This splits a stereo chunk into the two, and tells
 * whether they really are two different mics. A single mic can arrive on both sides at any
 * volume: the same on both (the receiver's Mono, mixing the transmitters) or a quieter backup
 * copy (its Safety Track, -6 dB); either way one side is the other scaled, so it's measured
 * independent of volume. (Comparing the sides sample by sample took a -6 dB copy, or one side
 * saturating in wind, for two mics: 22 Oct, and the two-mic voice rules then heard "talking".)
 */
class TwoMics {
    private var cross = 0.0
    private var leftSq = 0.0
    private var rightSq = 0.0
    private var heardMs = 0L
    /** Two different mics were heard once. */
    @Volatile private var everDiffer = false

    // The copy check: every second, the last two seconds of sound.
    private var bucketFrames = 0
    private var bucket = DoubleArray(4) // cross, left², right², sound ms
    private var lastBucket = DoubleArray(4)
    private var copiedMs = 0L
    private var differentMs = 0L
    private var nowMs = 0L

    /**
     * Splits [frames] interleaved 16-bit stereo frames of [pcm] into [left] and [right], and
     * learns from them whether the channels differ. Returns (left dBFS, right dBFS).
     */
    fun split(pcm: ShortArray, frames: Int, left: ShortArray, right: ShortArray, sampleRate: Int): Pair<Float, Float> {
        var l2 = 0.0
        var r2 = 0.0
        var lr = 0.0
        for (i in 0 until frames) {
            val l = pcm[2 * i]
            val r = pcm[2 * i + 1]
            left[i] = l
            right[i] = r
            l2 += l.toDouble() * l
            r2 += r.toDouble() * r
            lr += l.toDouble() * r
        }
        // Only sound counts: silence on both sides says nothing about how many mics there are.
        val sound = frames > 0 && maxOf(l2, r2) / frames > SILENCE
        if (sound) {
            cross = cross * DECAY + lr
            leftSq = leftSq * DECAY + l2
            rightSq = rightSq * DECAY + r2
            heardMs += frames * 1000L / sampleRate
            if (heardMs >= MIN_HEARD_MS && independence(cross, leftSq, rightSq) > THRESHOLD) everDiffer = true
            bucket[0] += lr; bucket[1] += l2; bucket[2] += r2; bucket[3] += frames * 1000.0 / sampleRate
        }
        bucketFrames += frames
        if (bucketFrames >= sampleRate) {
            onSecond(bucketFrames * 1000L / sampleRate)
            bucketFrames = 0
        }
        return db(l2, frames) to db(r2, frames)
    }

    /** Once a second: were the last two seconds one mic on both sides? */
    private fun onSecond(ms: Long) {
        nowMs += ms
        val soundMs = bucket[3] + lastBucket[3]
        if (soundMs >= MIN_WINDOW_SOUND_MS) {
            val ind = independence(bucket[0] + lastBucket[0], bucket[1] + lastBucket[1], bucket[2] + lastBucket[2])
            lastIndependence = ind
            // Only a near-perfect copy counts as one mic: two mics both hearing a loud engine read
            // 0.15-0.6 (9 Dec: 18 short false "one mic" stretches), a real copy 0.00.
            if (ind >= COPY_MAX) {
                differentMs += ms
                copiedMs = 0
                if (copied && differentMs >= CLEAR_MS) copied = false
            } else {
                copiedMs += ms
                differentMs = 0
                if (!copied && copiedMs >= COPIED_MS) {
                    copied = true
                    copiedSinceMs = nowMs - copiedMs
                }
            }
        }
        // Quiet seconds tell nothing: the verdict stays as it was.
        lastBucket = bucket
        bucket = DoubleArray(4)
    }

    /** Two different mics have been heard (the engine sound is worth keeping when not [copied]). */
    val differ: Boolean get() = everDiffer

    /**
     * One mic on both sides now: the last [COPIED_MS] of sound were a copy (the receiver's Mono
     * or Safety Track, or it switching to that mid-ride, as on 4 Dec). Clears after [CLEAR_MS] of
     * two different mics. Checked every second over the last two.
     */
    @Volatile
    var copied: Boolean = false
        private set

    /** When the current copy began, in ms of sound read since the start (for the log). */
    var copiedSinceMs: Long = 0
        private set

    /** The last two-second verdict (0 = a copy, about 1 = two mics); null before one. */
    @Volatile
    var lastIndependence: Double? = null
        private set

    /** The same as [copied]: the HUD's "One mic on both sides". */
    val mono: Boolean get() = copied

    /** How independent the two sides sound now (0 = one mic copied, about 1 = two mics), for the trace. */
    val independenceNow: Double get() = independence(cross, leftSq, rightSq)

    /** Enough sound has been heard to tell. */
    val known: Boolean get() = heardMs >= MIN_HEARD_MS

    companion object {
        /**
         * Above this [independence] the sides are two mics. Measured: the 20 Oct helmet and jacket
         * mics 0.96–1.0; a -6 dB copy 0.00; a copy with one side saturating 0.01 (0.22 at worst).
         */
        const val THRESHOLD = 0.5

        /** Below this a second is one mic copied: 9 Dec, real copies 0.00 (p25), false alarms 0.15 and up. */
        const val COPY_MAX = 0.1

        /** 0 when one side is the other at any volume, about 1 for two independent mics. */
        fun independence(lr: Double, l2: Double, r2: Double): Double =
            if (l2 <= 0 || r2 <= 0) 1.0 else (1 - lr * lr / (l2 * r2)).coerceIn(0.0, 1.0)
        const val MIN_HEARD_MS = 1_500L
        /** This long a copy in a row before saying so. */
        const val COPIED_MS = 5_000L
        /** This long two mics in a row before the warning goes. */
        const val CLEAR_MS = 3_000L
        /** A two-second window needs this much sound to be judged. */
        const val MIN_WINDOW_SOUND_MS = 1_000.0
        private const val DECAY = 0.98
        /** Mean square below this (about -60 dBFS) is silence. */
        private const val SILENCE = 32768.0 * 32768.0 * 1e-6

        fun db(sumSquares: Double, n: Int): Float {
            if (n <= 0) return -90f
            val rms = sqrt(sumSquares / n) / 32768.0
            return if (rms <= 1e-5) -90f else (20 * log10(rms)).toFloat()
        }
    }
}

/**
 * When the receiver sent one mic on both sides during a ride (wall ms), so a clip can tell how
 * much of it had no real engine sound. Thread-safe; [end] without a [start] does nothing.
 */
class OneMicTimes {
    private val periods = ArrayList<LongArray>() // start, end (-1 = still going)

    @Synchronized
    fun start(atMillis: Long) {
        if (periods.lastOrNull()?.get(1) == -1L) return
        periods += longArrayOf(atMillis, -1L)
    }

    @Synchronized
    fun end(atMillis: Long) {
        val last = periods.lastOrNull() ?: return
        if (last[1] == -1L) last[1] = maxOf(atMillis, last[0])
    }

    /** How many ms of [from]..[to] had one mic; an open period runs to [nowMillis]. */
    @Synchronized
    fun overlap(from: Long, to: Long, nowMillis: Long): Long = periods.sumOf { p ->
        val e = if (p[1] == -1L) nowMillis else p[1]
        (minOf(to, e) - maxOf(from, p[0])).coerceAtLeast(0L)
    }
}
