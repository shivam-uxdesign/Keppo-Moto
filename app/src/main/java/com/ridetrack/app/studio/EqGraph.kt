package com.ridetrack.app.studio

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** The EQ bands' plain names, with [EQ_BANDS_HZ]. */
val EQ_BAND_NAMES = listOf("Rumble", "Mud", "Body", "Clarity", "Air")

/** Which sound the EQ graph shapes: your voice (the clip's own sound) or the engine mic (every engine piece). */
enum class EqSide(val label: String) { VOICE("Voice"), ENGINE("Engine") }

/**
 * The EQ graph's maths: pitch across (log, 20 Hz..20 kHz), dB up (±[RANGE_DB]), which dot a touch
 * means, and the two sides' EQ in the plan. Pure, unit-tested.
 */
object EqGraph {
    const val LO_HZ = 20.0
    const val HI_HZ = 20_000.0
    /** The graph shows ±15 dB, so a ±12 dB dot and shelves that add up stay on it. */
    const val RANGE_DB = 15f
    const val MAX_DB = 12f
    /** Dots move in half-dB steps; − / + in 1 dB. */
    const val STEP_DB = 0.5f

    /** [hz] across the graph, 0..1. */
    fun xOf(hz: Double): Float = (ln(hz.coerceIn(LO_HZ, HI_HZ) / LO_HZ) / ln(HI_HZ / LO_HZ)).toFloat()

    /** The pitch at [x] (0..1). */
    fun hzAt(x: Float): Double = LO_HZ * (HI_HZ / LO_HZ).pow(x.coerceIn(0f, 1f).toDouble())

    /** [db] down the graph, 0 (top, +[RANGE_DB]) .. 1 (bottom). */
    fun yOf(db: Float): Float = (0.5f - db / (2 * RANGE_DB)).coerceIn(0f, 1f)

    /** The dB at [y] (0 top .. 1 bottom), in [STEP_DB] steps, within ±[MAX_DB]. */
    fun dbAt(y: Float): Float = snap((0.5f - y) * 2 * RANGE_DB)

    fun snap(db: Float): Float = ((db / STEP_DB).roundToInt() * STEP_DB).coerceIn(-MAX_DB, MAX_DB)

    /** The band whose dot is nearest [x] across. */
    fun nearestBand(x: Float): Int = EQ_BANDS_HZ.indices.minBy { abs(xOf(EQ_BANDS_HZ[it].toDouble()) - x) }

    fun hzText(hz: Float): String = if (hz >= 1000) String.format(Locale.US, if (hz % 1000f == 0f) "%.0f kHz" else "%.1f kHz", hz / 1000) else "${hz.roundToInt()} Hz"

    /** "3.5 kHz · Clarity". */
    fun bandLabel(k: Int): String = "${hzText(EQ_BANDS_HZ[k])} · ${EQ_BAND_NAMES[k]}"

    fun dbText(db: Float): String = if (db == 0f) "0 dB" else String.format(Locale.US, if (db % 1f == 0f) "%+.0f dB" else "%+.1f dB", db)

    // ---- the two sides in the plan --------------------------------------------------------

    /** The engine mic's pieces. */
    fun engineIds(plan: StudioPlan): List<String> = plan.audio.filter { it.kind == TrackKind.ENGINE }.map { it.id }

    /** The clip playing at [posMs] (Reel time), else the nearest one before it. */
    fun clipAt(plan: StudioPlan, posMs: Long): Int? {
        var t = 0L
        var last: Int? = null
        plan.segments.forEachIndexed { i, sg ->
            val clip = sg is ClipSegment && !sg.tail && !sg.teaser && sg.still == null
            if (clip && posMs < t + sg.durMs) return if (posMs >= t) i else last ?: i
            if (clip) last = i
            t += sg.durMs
        }
        return last
    }

    /**
     * The sound each side means, for [target]: a clip's voice with the engine under it, or the
     * engine with the clip at the playhead. Null when [target] is neither (music, a voice-over,
     * a moved sound): the graph then has one sound and no switch.
     */
    internal fun sides(plan: StudioPlan, target: SoundTarget, posMs: Long): Pair<SoundTarget, SoundTarget?>? {
        val engine = engineIds(plan)
        val engineTarget = engine.firstOrNull()?.let { SoundTarget.Item(it) }
        return when {
            target is SoundTarget.Clip -> target to engineTarget
            target is SoundTarget.Item && target.id in engine -> clipAt(plan, posMs)?.let { SoundTarget.Clip(it) to target }
            else -> null
        }
    }

    /** A sound's EQ as it plays: flat when off. */
    internal fun eqOf(plan: StudioPlan, t: SoundTarget): List<Float> = fxOf(plan, t)?.takeIf { it.eqOn }?.eq ?: List(EQ_BANDS_HZ.size) { 0f }

    /**
     * [plan] with [eq] on [t] (and switched on). The engine's EQ goes on every engine piece: the
     * bike sounds the same all ride.
     */
    internal fun withEq(plan: StudioPlan, t: SoundTarget, eq: List<Float>): StudioPlan {
        val engine = engineIds(plan)
        val all = if (t is SoundTarget.Item && t.id in engine) engine.map { SoundTarget.Item(it) } else listOf(t)
        return all.fold(plan) { p, s -> withFx(p, s, (fxOf(p, s) ?: SoundFx()).copy(eqOn = true, eq = eq)) }
    }

    /** One band of [t]'s EQ set to [db]. */
    internal fun withBand(plan: StudioPlan, t: SoundTarget, k: Int, db: Float): StudioPlan =
        withEq(plan, t, eqOf(plan, t).toMutableList().also { it[k] = snap(db) })
}
