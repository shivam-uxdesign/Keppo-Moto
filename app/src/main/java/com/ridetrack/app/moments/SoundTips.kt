package com.ridetrack.app.moments

import kotlin.math.roundToInt

/**
 * You › Settings › Sound's "Last ride": what the videos' sound checks ([SoundCheck], one per clip)
 * say about the mics, as one or two plain tips. Pure, unit-tested.
 */
object SoundTips {
    /** A mic near its limit for at least this share of the time is worth a tip. */
    const val HOT_SHARE = 0.15
    /** Fewer dropouts than this in a ride are only noted, with no advice. */
    const val DROPS_WORTH_ADVICE = 3

    data class Tip(val text: String, val warn: Boolean)

    fun of(checks: List<SoundCheck>): List<Tip> {
        if (checks.isEmpty()) return emptyList()
        val voice = checks.mapNotNull { it.voice }
        val engine = checks.mapNotNull { it.engine }
        val tips = mutableListOf<Tip>()
        hotShare(voice)?.let { share ->
            tips += Tip("Helmet mic hit its limit in ${pct(share)} of the time: move it a little away from your mouth, to the cheek pad.", true)
        }
        hotShare(engine)?.let { share ->
            tips += Tip("Engine mic hit its limit in ${pct(share)} of the time: move it a little further from the exhaust.", true)
        }
        val drops = (voice + engine).sumOf { it.dropouts }
        val dropMs = (voice + engine).sumOf { it.dropoutMs }
        if (drops > 0) {
            val what = "$drops short signal drop${if (drops == 1) "" else "s"} (${String.format(java.util.Locale.US, "%.1f", dropMs / 1000.0)} s in all)"
            tips += if (drops >= DROPS_WORTH_ADVICE) Tip("$what: keep the receiver where your body doesn't block it from the mics.", true) else Tip(what, false)
        }
        if (tips.isEmpty()) tips += Tip(if (engine.isEmpty()) "Clear · no drops, the mic stayed under its limit" else "Clear · no drops, both mics stayed under their limit", false)
        return tips
    }

    private fun hotShare(r: List<com.ridetrack.telemetry.moments.MicReport>): Double? {
        val seconds = r.sumOf { it.seconds }
        if (seconds < 10) return null
        return (r.sumOf { it.hotSeconds }.toDouble() / seconds).takeIf { it >= HOT_SHARE }
    }

    private fun pct(share: Double) = "${(share * 100).roundToInt()}%"
}
