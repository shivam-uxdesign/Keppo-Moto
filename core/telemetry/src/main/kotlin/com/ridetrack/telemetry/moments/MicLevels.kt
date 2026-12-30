package com.ridetrack.telemetry.moments

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * What one mic did, second by second, for troubleshooting clipping: the loudest sample, the
 * average (RMS) level, how many samples hit 0 dBFS (full scale), and clipping events (three or more
 * samples in a row at, or within 1% of, full scale count as one). Keeps the last [keepSeconds].
 * Pure and thread-safe; fed one chunk of 16-bit audio at a time.
 */
class MicLevels(private val keepSeconds: Int = 180) {
    private class Second(val at: Long) {
        var peak = 0
        var sumSq = 0.0
        var n = 0
        var full = 0
        var events = 0
        var dropouts = 0
        var dropoutMs = 0
    }

    private val seconds = ArrayDeque<Second>()
    private var run = 0
    private var silentRun = 0
    private var silentRate = 48_000

    /** The whole recording so far (not just the kept seconds): wireless dropouts, their ms, seconds near full scale, seconds heard. */
    var totalDropouts = 0
        private set
    var totalDropoutMs = 0L
        private set
    var totalHotSeconds = 0
        private set
    var totalSeconds = 0
        private set

    /** [n] samples at [rate] Hz, the first captured at [startMillis] (wall clock). */
    @Synchronized
    fun feed(startMillis: Long, rate: Int, n: Int, get: (Int) -> Short) {
        var sec: Second? = null
        for (i in 0 until n) {
            val at = (startMillis + i * 1000L / rate) / 1000
            if (sec == null || sec.at != at) sec = secondAt(at)
            val v = get(i).toInt()
            val a = if (v < 0) -v else v
            if (a > sec.peak) sec.peak = a
            sec.sumSq += a.toDouble() * a
            sec.n++
            if (v >= MAX || v <= MIN) sec.full++
            // Digital silence between sound: the wireless link dropped (the mic itself is never this quiet).
            if (a <= SILENT) {
                silentRun++
                silentRate = rate
            } else {
                if (silentRun >= rate * DROPOUT_MIN_MS / 1000 && silentRun <= rate * DROPOUT_MAX_MS / 1000) {
                    val ms = (silentRun * 1000L / rate).toInt()
                    sec.dropouts++
                    sec.dropoutMs += ms
                    totalDropouts++
                    totalDropoutMs += ms
                }
                silentRun = 0
            }
            if (a >= ClipWatch.FULL) {
                run++
                if (run == RUN) sec.events++
            } else {
                run = 0
            }
        }
    }

    private fun secondAt(at: Long): Second {
        seconds.lastOrNull()?.takeIf { it.at == at }?.let { return it }
        seconds.firstOrNull { it.at == at }?.let { return it }
        seconds.lastOrNull()?.let { done -> totalSeconds++; if (done.peak >= HOT) totalHotSeconds++ }
        val s = Second(at)
        seconds.addLast(s)
        while (seconds.size > keepSeconds) seconds.removeFirst()
        return s
    }

    /** What the mic did from [fromMillis] to [toMillis]; null when nothing was heard then. */
    @Synchronized
    fun report(fromMillis: Long, toMillis: Long): MicReport? {
        val a = fromMillis / 1000
        val b = (toMillis - 1).coerceAtLeast(fromMillis) / 1000
        val inside = seconds.filter { it.at in a..b }
        val n = inside.sumOf { it.n }
        if (n == 0) return null
        val byAt = inside.associateBy { it.at }
        return MicReport(
            peakDbfs = dbfs(inside.maxOf { it.peak }.toDouble()),
            averageDbfs = dbfs(sqrt(inside.sumOf { it.sumSq } / n)),
            samples = n,
            atFullScale = inside.sumOf { it.full },
            clippingEvents = inside.sumOf { it.events },
            eventsPerSecond = (a..b).map { byAt[it]?.events ?: 0 },
            dropouts = inside.sumOf { it.dropouts },
            dropoutMs = inside.sumOf { it.dropoutMs },
            hotSeconds = inside.count { it.peak >= HOT },
            seconds = inside.size,
        )
    }

    @Synchronized
    fun reset() { seconds.clear(); run = 0; silentRun = 0 }

    companion object {
        private const val MAX = Short.MAX_VALUE.toInt()
        private const val MIN = Short.MIN_VALUE.toInt()
        /** Samples in a row near full scale that make one clipping event. */
        const val RUN = 3
        /** At or below this, a sample is digital silence. */
        private const val SILENT = 2
        /** A dropout: 15 ms to 2 s of digital silence (longer is a muted or switched-off mic). */
        const val DROPOUT_MIN_MS = 15
        const val DROPOUT_MAX_MS = 2_000
        /** Within 3 dB of full scale: the transmitter's limiter is likely squashing it. */
        const val HOT = 23_198

        /** A 16-bit level as dBFS (0 = full scale); −120 for silence. */
        fun dbfs(v: Double): Float = if (v <= 0.0) -120f else (20 * log10(v / 32768.0)).toFloat()
    }
}

/** One mic over one clip: its peak and average (dBFS), samples at 0 dBFS, clipping events in all and per second. */
data class MicReport(
    val peakDbfs: Float,
    val averageDbfs: Float,
    val samples: Int,
    val atFullScale: Int,
    val clippingEvents: Int,
    val eventsPerSecond: List<Int>,
    /** Wireless dropouts (digital silence between sound) and their ms. */
    val dropouts: Int = 0,
    val dropoutMs: Int = 0,
    /** Seconds whose peak was within 3 dB of full scale, of [seconds]. */
    val hotSeconds: Int = 0,
    val seconds: Int = 0,
) {
    /** For the recording log: "peak −0.0 dBFS · avg −21.4 dBFS · 1,240 samples at 0 dBFS (0.3%) · 7 clipping events". */
    fun summary(): String = String.format(
        java.util.Locale.US, "peak %.1f dBFS · avg %.1f dBFS · %,d samples at 0 dBFS (%.2f%%) · %d clipping events",
        peakDbfs, averageDbfs, atFullScale, if (samples > 0) atFullScale * 100.0 / samples else 0.0, clippingEvents,
    ) + (if (dropouts > 0) " · $dropouts wireless dropout${if (dropouts > 1) "s" else ""} ($dropoutMs ms)" else "") +
        (if (hotSeconds > 0) " · within 3 dB of full scale in $hotSeconds of $seconds s" else "")
}
