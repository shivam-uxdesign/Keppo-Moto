package com.ridetrack.app.studio

import java.util.Locale

/**
 * What Studio suggests in the editor, one at a time, never applied without the rider: for now the
 * jump cuts it left in (pauses, "umm"s, things said twice). Pure, unit-tested.
 */
object EditSuggestions {
    /** A jump cut that could go in clip [index], from [fromMs] to [toMs] of its own time, and why. */
    data class Cut(val index: Int, val fromMs: Long, val toMs: Long, val why: String, val key: String)

    /** Every jump cut worth suggesting in [plan], in the order they play. */
    fun cuts(plan: StudioPlan): List<Cut> = plan.segments.withIndex().flatMap { (i, seg) ->
        val c = seg as? ClipSegment ?: return@flatMap emptyList()
        if (c.tail || c.teaser || c.still != null || c.lines.isEmpty()) return@flatMap emptyList()
        val kept = JumpCuts.ranges(0, c.durMs, c.lines)
        (0 until kept.lastIndex).mapNotNull { k ->
            val from = kept[k].last
            val to = kept[k + 1].first
            if (to - from < 250) return@mapNotNull null
            val inGap = c.lines.filter { it.startMs >= from - 50 && it.endMs <= to + 50 }
            val why = when {
                inGap.any { JumpCuts.isFiller(it.text) } -> "“${inGap.first { JumpCuts.isFiller(it.text) }.text.trim()}”"
                inGap.isNotEmpty() -> "Said twice"
                else -> String.format(Locale.US, "%.1f s pause", (to - from) / 1000.0)
            }
            Cut(i, from, to, why, "${c.bit.momentId}@${c.inMs + from}")
        }
    }

    fun apply(plan: StudioPlan, c: Cut): StudioPlan = TimelineEdits.cutOut(plan, c.index, c.fromMs, c.toMs)

    /** All of [cuts] at once (the last first, so the earlier ones stay where they are). */
    fun applyAll(plan: StudioPlan, cuts: List<Cut>): StudioPlan =
        cuts.sortedWith(compareByDescending<Cut> { it.index }.thenByDescending { it.fromMs }).fold(plan) { p, c -> apply(p, c) }
}
