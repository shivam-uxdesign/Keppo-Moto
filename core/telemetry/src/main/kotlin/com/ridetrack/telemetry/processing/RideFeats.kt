package com.ridetrack.telemetry.processing

import com.ridetrack.telemetry.model.TelemetrySample
import kotlin.math.abs
import kotlin.math.roundToInt

/** How hard a stop has to be to count, in words (Settings › Moments): the G behind each word. */
enum class BrakeLevel(val label: String, val g: Double) {
    FIRM("Firm", 0.4), HARD("Hard", 0.5), VERY_HARD("Very hard", 0.7);

    companion object {
        /** The word for a strength in G (the strongest level reached; below the first, the first). */
        fun of(g: Double): BrakeLevel = entries.lastOrNull { g >= it.g - 1e-6 } ?: FIRM
    }
}

/** How hard a pull has to be to count, in words: the G behind each word. */
enum class AccelLevel(val label: String, val g: Double) {
    QUICK("Quick", 0.2), STRONG("Strong", 0.3), LAUNCH("Launch", 0.45);

    companion object {
        fun of(g: Double): AccelLevel = entries.lastOrNull { g >= it.g - 1e-6 } ?: QUICK
    }
}

/** A lean held through a bend: [deg] held (signed: + right) for [durMs]. */
data class HeldLean(val startMs: Long, val endMs: Long, val deg: Int, val peakDeg: Int) {
    val durMs: Long get() = endMs - startMs
    val text: String get() = "Held lean · ${abs(deg)}° for ${RideFeats.secs(durMs)} s"
}

/** A pull or a stop: from one speed to another (km/h, rounded to 5) in [durMs], and how hard, in words. */
data class SpeedRun(val braking: Boolean, val startMs: Long, val endMs: Long, val fromKmh: Int, val toKmh: Int, val g: Double) {
    val durMs: Long get() = endMs - startMs
    val word: String get() = if (braking) BrakeLevel.of(g).label else AccelLevel.of(g).label
    val text: String get() = "$word · $fromKmh → $toKmh km/h in ${RideFeats.secs(durMs)} s"
}

/**
 * What a ride did, in words, from its samples: leans held through bends, and pulls and stops with
 * their speeds. Pure, unit-tested.
 */
object RideFeats {
    /** A held lean: at least this share of the lean setting … */
    const val HOLD_SHARE = 0.75
    /** … for at least this long … */
    const val HOLD_MS = 3_000L
    /** … at this speed or more … */
    const val HOLD_MIN_KMH = 20.0
    /** … while turning (the heading moves at least this much). */
    const val HOLD_TURN_DEG = 20.0
    /** A dip under the bar this short doesn't end the hold. */
    private const val GAP_MS = 500L

    /** A pull or stop must change the speed by at least this much … */
    const val RUN_MIN_KMH = 15.0
    /** … and last at least this long. */
    const val RUN_MIN_MS = 1_000L
    /** A wobble this small in the other direction doesn't end it. */
    private const val WOBBLE_KMH = 1.5

    fun secs(ms: Long): String = String.format(java.util.Locale.US, "%.1f", (ms / 100.0).roundToInt() / 10.0)

    fun round5(kmh: Double): Int = ((kmh / 5).roundToInt() * 5).coerceAtLeast(0)

    /** Leans held through bends, one per bend (a change of side starts another). */
    fun heldLeans(samples: List<TelemetrySample>, leanSettingDeg: Double): List<HeldLean> {
        val bar = leanSettingDeg * HOLD_SHARE
        val out = ArrayList<HeldLean>()
        var run = ArrayList<TelemetrySample>()
        var lastIn = Long.MIN_VALUE
        var side = 0
        fun close() {
            if (run.size >= 2) {
                val dur = run.last().timeMillis - run.first().timeMillis
                val headings = run.mapNotNull { it.headingDeg }
                val turned = if (headings.size >= 2) abs(turn(headings)) else 0.0
                if (dur >= HOLD_MS && turned >= HOLD_TURN_DEG) {
                    val leans = run.mapNotNull { it.leanDeg }.filter { abs(it) >= bar }
                    val held = leans.map { abs(it) }.sorted().let { it[it.size / 2] }
                    val peak = leans.maxOf { abs(it) }
                    out += HeldLean(run.first().timeMillis, run.last().timeMillis, (held * side).roundToInt(), (peak * side).roundToInt())
                }
            }
            run = ArrayList(); side = 0
        }
        for (s in samples) {
            val lean = s.leanDeg
            val kmh = (s.speedMps ?: 0.0) * 3.6
            val ok = lean != null && abs(lean) >= bar && kmh >= HOLD_MIN_KMH
            if (ok) {
                val sd = if (lean!! > 0) 1 else -1
                if (side != 0 && sd != side) close()
                if (run.isNotEmpty() && s.timeMillis - lastIn > GAP_MS) close()
                side = sd
                run += s
                lastIn = s.timeMillis
            } else if (run.isNotEmpty() && s.timeMillis - lastIn > GAP_MS) {
                close()
            }
        }
        close()
        return out
    }

    /** How far the heading turned along [h] (degrees, signed), across the 360 wrap. */
    private fun turn(h: List<Double>): Double = h.zipWithNext().sumOf { (a, b) -> ((b - a + 540) % 360) - 180 }

    /**
     * Pulls and stops: the speed rising (or falling) steadily by [RUN_MIN_KMH] or more, at least as
     * hard as [accel] (or [brake]) on average.
     */
    fun speedRuns(samples: List<TelemetrySample>, accel: AccelLevel, brake: BrakeLevel): List<SpeedRun> {
        val pts = samples.filter { it.speedMps != null }
        if (pts.size < 2) return emptyList()
        val out = ArrayList<SpeedRun>()
        var i = 0
        while (i < pts.size - 1) {
            val dir = when {
                pts[i + 1].speedMps!! > pts[i].speedMps!! -> 1
                pts[i + 1].speedMps!! < pts[i].speedMps!! -> -1
                else -> 0
            }
            if (dir == 0) { i++; continue }
            // Run on while the speed keeps going the same way (small wobbles allowed).
            var best = i
            var j = i + 1
            while (j < pts.size) {
                val v = pts[j].speedMps!! * 3.6
                val top = pts[best].speedMps!! * 3.6
                // Only real change moves the end: holding a speed afterwards isn't part of the pull.
                if ((v - top) * dir > 0) best = j
                else if (abs(v - top) > WOBBLE_KMH) break
                j++
            }
            val a = pts[i]; val b = pts[best]
            val dv = (b.speedMps!! - a.speedMps!!) * 3.6
            val dt = b.timeMillis - a.timeMillis
            if (abs(dv) >= RUN_MIN_KMH && dt >= RUN_MIN_MS) {
                val g = abs(dv / 3.6) / (dt / 1000.0) / 9.81
                val braking = dir < 0
                if (g >= (if (braking) brake.g else accel.g) - 1e-6) {
                    out += SpeedRun(braking, a.timeMillis, b.timeMillis, round5(a.speedMps * 3.6), round5(b.speedMps * 3.6), g)
                }
            }
            i = maxOf(best, i + 1)
        }
        return out
    }
}

/** A rider's bests on one bike: deepest held lean, hardest pull, hardest stop. */
data class Bests(val leanDeg: Int = 0, val accelG: Double = 0.0, val brakeG: Double = 0.0) {
    /**
     * What in this ride beats them: (the new bests, which texts are a new best). The first ride on
     * a bike only sets them (nothing to beat yet). Pure, unit-tested.
     */
    fun with(leans: List<HeldLean>, runs: List<SpeedRun>): Pair<Bests, Set<String>> {
        val news = HashSet<String>()
        var b = this
        leans.maxByOrNull { abs(it.deg) * 100_000 + it.durMs }?.let { l -> if (abs(l.deg) > b.leanDeg) { if (b.leanDeg > 0) news += l.text; b = b.copy(leanDeg = abs(l.deg)) } }
        runs.filter { !it.braking }.maxByOrNull { it.g }?.let { r -> if (r.g > b.accelG + 0.005) { if (b.accelG > 0) news += r.text; b = b.copy(accelG = r.g) } }
        runs.filter { it.braking }.maxByOrNull { it.g }?.let { r -> if (r.g > b.brakeG + 0.005) { if (b.brakeG > 0) news += r.text; b = b.copy(brakeG = r.g) } }
        return b to news
    }
}
