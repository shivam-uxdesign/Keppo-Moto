package com.ridetrack.app.studio

/**
 * A clip the rider adds by hand: whole sentences (never one cut short), its words as captions,
 * and its cuts on the sound's real pauses. Pure.
 */
object AddedClips {
    private const val BEFORE_MS = 150L
    private const val AFTER_MS = 250L

    /**
     * [bit] widened to the whole sentences it touches in [full] (the clip's own lines, ms into the
     * clip), moved onto [pauses], with those sentences as its captions. With no words known it's
     * returned as it is.
     */
    fun fit(bit: Bit, full: List<CaptionLine>?, pauses: List<Long> = emptyList()): Bit {
        val said = full.orEmpty().filter { it.text.isNotBlank() && it.endMs > it.startMs }
        var a = bit.inMs
        var b = bit.outMs
        val touched = said.filter { it.endMs > a && it.startMs < b }
        if (touched.isNotEmpty()) {
            a = minOf(a, touched.first().startMs - BEFORE_MS)
            b = maxOf(b, touched.last().endMs + AFTER_MS)
        }
        a = a.coerceIn(0, bit.clipDurationMs)
        b = b.coerceIn(a, bit.clipDurationMs)
        if (pauses.isNotEmpty()) {
            a = ClipPauses.snapStart(a, pauses).coerceIn(0, bit.clipDurationMs)
            b = ClipPauses.snapEnd(b, pauses).coerceIn(a, bit.clipDurationMs)
        }
        if (b - a < 1_000) return bit
        val lines = if (said.isEmpty()) bit.lines else said.filter { it.endMs > a && it.startMs < b }.map { it.copy(startMs = it.startMs - a, endMs = it.endMs - a) }
        return bit.copy(inMs = a, outMs = b, atMillis = bit.atMillis - bit.inMs + a, lines = lines)
    }

    /**
     * Segments of [momentId] in [plan] with no captions get [full] (the clip's words, read after it
     * was added), each the part it shows.
     */
    fun withWords(plan: StudioPlan, momentId: String, full: List<CaptionLine>): StudioPlan {
        val said = full.filter { it.text.isNotBlank() && it.endMs > it.startMs }
        if (said.isEmpty()) return plan
        var changed = false
        val segs = plan.segments.map { s ->
            if (s !is ClipSegment || s.tail || s.teaser || s.bit.momentId != momentId || s.lines.isNotEmpty()) return@map s
            val end = s.inMs + s.sourceMs.coerceAtLeast(s.durMs)
            val lines = said.filter { it.endMs > s.inMs && it.startMs < end }.map { it.copy(startMs = it.startMs - s.inMs, endMs = it.endMs - s.inMs) }
            if (lines.isEmpty()) s else { changed = true; s.copy(lines = lines) }
        }
        return if (changed) plan.copy(segments = segs) else plan
    }
}

/** What a left-out bit has, for the Add card's filters. */
enum class BitTag(val label: String) { TALKING("Talking"), REACTION("Reactions"), FAST("Fast"), LEAN("Lean"), ROAD("Road view") }

object LeftOut {
    /** Fast enough to show off. */
    const val FAST_KMH = 60.0
    private val REACT = Regex("!|\\b(wow|wah|arre|bhai|yaar|oh|damn|whoa|mast|kya baat)\\b", RegexOption.IGNORE_CASE)

    /** The clip ranges [plan] shows (moment → ms into the clip). */
    fun used(plan: StudioPlan): Map<String, List<LongRange>> =
        plan.segments.filterIsInstance<ClipSegment>().filter { !it.tail && !it.teaser }
            .groupBy({ it.bit.momentId }, { it.inMs..(it.inMs + maxOf(it.sourceMs, it.durMs)) })

    /** [bits] none of whose seconds are in [plan], in filming order (several parts of one clip can be). */
    fun of(plan: StudioPlan, bits: List<Bit>): List<Bit> {
        val used = used(plan)
        return bits.filter { b ->
            val r = used[b.momentId] ?: return@filter true
            // Mostly new: under a third of it already shown.
            val shown = r.sumOf { u -> (minOf(u.last, b.outMs) - maxOf(u.first, b.inMs)).coerceAtLeast(0) }
            shown * 3 < (b.outMs - b.inMs)
        }.distinctBy { it.id }.sortedBy { it.atMillis }
    }

    fun tags(b: Bit, lean: Boolean): Set<BitTag> = buildSet {
        if (b.talking) add(BitTag.TALKING)
        val text = b.lines.joinToString(" ") { it.text }
        if (b.talking && (REACT.containsMatchIn(text) || b.punch >= 6f) && text.split(Regex("\\s+")).size <= 12) add(BitTag.REACTION)
        if (b.speedKmh >= FAST_KMH) add(BitTag.FAST)
        if (lean) add(BitTag.LEAN)
        if (b.camera == "back") add(BitTag.ROAD)
    }

    /** One line on what it has: "You talk · 72 km/h · lean". */
    fun reason(b: Bit, lean: Boolean): String = listOfNotNull(
        if (b.talking) "You talk" else "Riding",
        "${b.speedKmh.toInt()} km/h".takeIf { b.speedKmh >= 5 },
        "lean".takeIf { lean },
        "road view".takeIf { b.camera == "back" },
    ).joinToString(" · ")

    /** The good ones worth a nudge: talking bits left out (reactions and fast ones first). */
    fun worthNoting(left: List<Bit>): List<Bit> = left.filter { it.talking }.sortedByDescending { it.punch + it.speedKmh / 40 }

    /**
     * Where an added bit goes: after the selected clip when one is; otherwise in filming order
     * among the clips after the hook (before the end card and the loop).
     */
    fun position(plan: StudioPlan, bit: Bit, selected: Int?): Int {
        val segs = plan.segments
        val lastClip = segs.indexOfLast { it is ClipSegment && !it.tail }
        if (selected != null && selected in segs.indices) return (selected + 1).coerceAtMost(lastClip + 1)
        val firstClip = segs.indexOfFirst { it is ClipSegment && !it.tail && !it.teaser }
        if (firstClip < 0) return segs.indexOfFirst { it !is TitleSegment }.coerceAtLeast(0).let { if (segs.getOrNull(it) is TitleSegment) it + 1 else it }
        val after = (firstClip + 1..lastClip).firstOrNull { k -> (segs[k] as? ClipSegment)?.let { !it.tail && it.bit.atMillis > bit.atMillis } == true }
        return after ?: (lastClip + 1)
    }
}
