package com.ridetrack.app.studio

import kotlin.math.abs

/** What's selected on the timeline. */
sealed interface TimelinePick {
    data class Clip(val index: Int) : TimelinePick
    data class Caption(val index: Int, val line: Int) : TimelinePick
    data class Text(val id: String) : TimelinePick
    data class Layer(val id: String) : TimelinePick
    data class Audio(val id: String) : TimelinePick
    /** Several clips selected together (to move, delete or paste settings). */
    data class Clips(val indices: Set<Int>) : TimelinePick
    data class Marker(val id: String) : TimelinePick
    data class Sticker(val id: String) : TimelinePick
    /** An adjustment block. */
    data class Adjust(val id: String) : TimelinePick
    /** A voice-over take (by its place in the list). */
    data class Take(val index: Int) : TimelinePick
    /** The Reel's music track (the one picked for the whole Reel, not a placed song). */
    data object Music : TimelinePick
    /** A clip's cutout, on the Cutout row. */
    data class Cutout(val clipIndex: Int) : TimelinePick
}

/**
 * The timeline editor's changes to a plan: trim, split, move, delete, volume, captions and text.
 * Every change returns a new plan, so undo is a list of plans. Pure, unit-tested.
 */
object TimelineEdits {
    const val MIN_MS = 300L

    /** The segment at [ms] into the Reel and how far into it. */
    fun at(plan: StudioPlan, ms: Long): Pair<Int, Long> {
        var start = 0L
        plan.segments.forEachIndexed { i, s ->
            if (ms < start + s.durMs) return i to (ms - start).coerceAtLeast(0)
            start += s.durMs
        }
        val last = plan.segments.lastIndex
        return last to (plan.segments.lastOrNull()?.durMs ?: 0L)
    }

    private fun clip(plan: StudioPlan, i: Int): ClipSegment? = (plan.segments.getOrNull(i) as? ClipSegment)?.takeIf { !it.tail }

    private fun with(plan: StudioPlan, i: Int, seg: Segment) = plan.copy(segments = plan.segments.toMutableList().also { it[i] = seg })

    /** Moves a clip's start by [deltaMs] (positive = later), keeping its words where they were said. */
    fun trimStart(plan: StudioPlan, i: Int, deltaMs: Long): StudioPlan {
        val s = clip(plan, i) ?: return plan
        // A freeze frame only gets shorter or longer.
        if (s.still != null) return normalize(with(plan, i, s.copy(durMs = (s.durMs - deltaMs).coerceIn(MIN_MS, 10_000))))
        // Sped up or slowed down: the edge moves in the Reel's time, the clip moves in its own.
        val f = Speed.outPerSource(s.speed, s.steps)
        val newIn = (s.inMs + (deltaMs / f).toLong()).coerceIn(0, s.inMs + s.sourceMs - (MIN_MS / f).toLong())
        val shift = ((newIn - s.inMs) * f).toLong()
        val dur = s.durMs - shift
        val lines = s.lines.map { it.copy(startMs = it.startMs - shift, endMs = it.endMs - shift) }.filter { it.endMs > 0 && it.startMs < dur }
        // The volume line stays with the sound: what's cut off goes, what's added keeps the edge's level.
        val curve = if (shift >= 0) VolumeCurve.cut(s.curve, shift, s.durMs) else VolumeCurve.shift(s.curve, -shift)
        return normalize(with(plan, i, s.copy(inMs = newIn, durMs = dur, lines = lines, curve = curve)))
    }

    /** Moves a clip's end by [deltaMs] (positive = longer), never past the end of the clip. */
    fun trimEnd(plan: StudioPlan, i: Int, deltaMs: Long): StudioPlan {
        val s = clip(plan, i) ?: return plan
        val max = if (s.still != null) 10_000 else ((s.bit.clipDurationMs - s.inMs) * Speed.outPerSource(s.speed, s.steps)).toLong()
        val dur = (s.durMs + deltaMs).coerceIn(MIN_MS, max.coerceAtLeast(MIN_MS))
        val curve = if (dur < s.durMs) VolumeCurve.cut(s.curve, 0, dur) else s.curve
        return normalize(with(plan, i, s.copy(durMs = dur, lines = s.lines.filter { it.startMs < dur }, curve = curve)))
    }

    /**
     * Cuts the pauses out of a talking clip: keeps each run of words with [airMs] around it,
     * joins runs less than [joinMs] apart, and drops the quiet before the first and after the
     * last. One clip becomes one per run, in order; the first keeps its transition.
     */
    fun removePauses(plan: StudioPlan, i: Int, airMs: Long = 150, joinMs: Long = 500): StudioPlan {
        val s = clip(plan, i) ?: return plan
        if (s.still != null || s.lines.isEmpty()) return plan
        val spans = ArrayList<LongArray>()
        s.lines.sortedBy { it.startMs }.forEach { l ->
            val a = (l.startMs - airMs).coerceAtLeast(0)
            val b = (l.endMs + airMs).coerceAtMost(s.durMs)
            if (b <= a) return@forEach
            val last = spans.lastOrNull()
            if (last != null && a - last[1] < joinMs) last[1] = maxOf(last[1], b) else spans += longArrayOf(a, b)
        }
        val kept = spans.filter { it[1] - it[0] >= MIN_MS }
        if (kept.isEmpty() || (kept.size == 1 && kept[0][0] == 0L && kept[0][1] == s.durMs)) return plan
        val f = Speed.outPerSource(s.speed, s.steps)
        val parts = kept.mapIndexed { k, (a, b) ->
            s.copy(
                inMs = s.inMs + (a / f).toLong(),
                durMs = b - a,
                lines = s.lines.filter { it.endMs > a && it.startMs < b }.map { it.copy(startMs = (it.startMs - a).coerceAtLeast(0), endMs = (it.endMs - a).coerceAtMost(b - a)) },
                transition = if (k == 0) s.transition else null,
                curve = VolumeCurve.cut(s.curve, a, b),
            )
        }
        return normalize(plan.copy(segments = plan.segments.toMutableList().also { it.removeAt(i); it.addAll(i, parts) }))
    }

    /** Cuts [fromMs]..[toMs] (its own time) out of clip [i]: a jump cut, the two sides kept as two pieces. */
    fun cutOut(plan: StudioPlan, i: Int, fromMs: Long, toMs: Long): StudioPlan {
        val s = clip(plan, i) ?: return plan
        if (s.still != null) return plan
        val a = fromMs.coerceIn(0, s.durMs)
        val b = toMs.coerceIn(a, s.durMs)
        if (b - a < 100) return plan
        val spans = listOf(0L to a, b to s.durMs).filter { (x, y) -> y - x >= MIN_MS }
        if (spans.isEmpty()) return plan
        val f = Speed.outPerSource(s.speed, s.steps)
        val parts = spans.mapIndexed { k, (x, y) ->
            s.copy(
                inMs = s.inMs + (x / f).toLong(),
                durMs = y - x,
                lines = s.lines.filter { it.endMs > x && it.startMs < y }.map { it.copy(startMs = (it.startMs - x).coerceAtLeast(0), endMs = (it.endMs - x).coerceAtMost(y - x)) },
                transition = if (k == 0) s.transition else null,
                curve = VolumeCurve.cut(s.curve, x, y),
            )
        }
        return normalize(plan.copy(segments = plan.segments.toMutableList().also { it.removeAt(i); it.addAll(i, parts) }))
    }

    /** The whole recording back in the clip ("Use all"): from its first frame to its last. */
    fun useAll(plan: StudioPlan, i: Int): StudioPlan {
        val s = clip(plan, i) ?: return plan
        if (s.still != null) return plan
        val f = Speed.outPerSource(s.speed, s.steps)
        val dur = (s.bit.clipDurationMs * f).toLong().coerceAtLeast(MIN_MS)
        val lines = s.bit.lines.map { it.copy(startMs = (it.startMs * f).toLong(), endMs = (it.endMs * f).toLong()) }.filter { it.startMs < dur }
        // The volume line stays on the same sound, now further in.
        return normalize(with(plan, i, s.copy(inMs = 0, durMs = dur, lines = lines, curve = VolumeCurve.shift(s.curve, (s.inMs * f).toLong()))))
    }

    /** Cuts the clip under [atMs] in two (each part at least [MIN_MS]). */
    fun split(plan: StudioPlan, atMs: Long): StudioPlan {
        val (i, local) = at(plan, atMs)
        val s = clip(plan, i) ?: return plan
        if (local < MIN_MS || local > s.durMs - MIN_MS) return plan
        val a = s.copy(durMs = local, lines = s.lines.filter { it.startMs < local }.map { it.copy(endMs = minOf(it.endMs, local)) }, curve = VolumeCurve.cut(s.curve, 0, local))
        val srcLocal = if (s.still != null) 0L else (local / Speed.outPerSource(s.speed, s.steps)).toLong()
        val b = s.copy(
            inMs = s.inMs + srcLocal, durMs = s.durMs - local, hook = false, text = null, transition = Transition(TransitionKind.CUT),
            frame = s.frame.filter { it.atMs >= local }.map { it.copy(atMs = it.atMs - local) },
            lines = s.lines.filter { it.endMs > local }.map { it.copy(startMs = (it.startMs - local).coerceAtLeast(0), endMs = it.endMs - local) },
            curve = VolumeCurve.cut(s.curve, local, s.durMs),
        )
        return normalize(plan.copy(segments = plan.segments.toMutableList().also { it[i] = a; it.add(i + 1, b) }))
    }

    /** Swaps a clip with the clip [by] places away (title, stats and the loop end stay put). */
    fun move(plan: StudioPlan, i: Int, by: Int): StudioPlan {
        val a = clip(plan, i) ?: return plan
        val b = clip(plan, i + by) ?: return plan
        return normalize(plan.copy(segments = plan.segments.toMutableList().also { it[i] = b; it[i + by] = a }))
    }

    fun delete(plan: StudioPlan, i: Int): StudioPlan {
        clip(plan, i) ?: return plan
        if (plan.clips.size <= 1) return plan
        return normalize(plan.copy(segments = plan.segments.filterIndexed { k, _ -> k != i }))
    }

    fun volume(plan: StudioPlan, i: Int, v: Float): StudioPlan {
        val s = clip(plan, i) ?: return plan
        return with(plan, i, s.copy(volume = v.coerceIn(0f, 1.5f)))
    }

    // ---- a clip's own sound over time (its volume line) ----------------------------------------

    private fun curve(plan: StudioPlan, i: Int, f: (ClipSegment) -> List<VolumePoint>): StudioPlan {
        val s = clip(plan, i) ?: return plan
        return with(plan, i, s.copy(curve = f(s)))
    }

    /** A point [atMs] after the clip starts (one within 100 ms gives way). */
    fun addClipPoint(plan: StudioPlan, i: Int, atMs: Long, level: Float, ease: Ease = Ease.SMOOTH) = curve(plan, i) { VolumeCurve.add(it.curve, atMs, level, ease, it.durMs) }
    fun moveClipPoint(plan: StudioPlan, i: Int, k: Int, atMs: Long, level: Float) = curve(plan, i) { VolumeCurve.move(it.curve, k, atMs, level, it.durMs) }
    fun deleteClipPoint(plan: StudioPlan, i: Int, k: Int) = curve(plan, i) { s -> s.curve.filterIndexed { j, _ -> j != k } }
    fun easeClipPoint(plan: StudioPlan, i: Int, k: Int, ease: Ease) = curve(plan, i) { s -> s.curve.mapIndexed { j, p -> if (j == k) p.copy(ease = ease) else p } }
    fun clearClipCurve(plan: StudioPlan, i: Int) = curve(plan, i) { emptyList() }

    /** Puts [bit] in after the clip under [atMs]. */
    fun insert(plan: StudioPlan, bit: Bit, atMs: Long): StudioPlan {
        val (i, _) = at(plan, atMs)
        return insertAt(plan, bit, (i + 1).coerceAtMost(plan.segments.indexOfLast { it is ClipSegment && !it.tail } + 1).coerceAtLeast(0))
    }

    /** Puts [bit] in as segment [pos]. */
    fun insertAt(plan: StudioPlan, bit: Bit, pos: Int): StudioPlan {
        // All of its sentences: the beat may round it up, never cut it short.
        val dur = maxOf(bit.outMs - bit.inMs, StudioPlanner.durationOf(bit, plan.vibe, 0.5)).coerceAtMost(bit.clipDurationMs - bit.inMs)
        val seg = ClipSegment(bit, bit.inMs, dur, bit.lines, hook = false)
        return normalize(plan.copy(segments = plan.segments.toMutableList().also { it.add(pos.coerceIn(0, it.size), seg) }))
    }

    // ---- captions ---------------------------------------------------------------------------

    /** New words for a caption line; empty removes it. */
    fun caption(plan: StudioPlan, i: Int, line: Int, text: String): StudioPlan {
        val s = clip(plan, i) ?: return plan
        val t = text.trim()
        val lines = s.lines.toMutableList()
        if (line !in lines.indices) return plan
        if (t.isEmpty()) lines.removeAt(line) else lines[line] = lines[line].copy(text = t)
        return with(plan, i, s.copy(lines = lines))
    }

    /** Shows a caption line [deltaMs] earlier or later, inside its clip. */
    fun nudgeCaption(plan: StudioPlan, i: Int, line: Int, deltaMs: Long): StudioPlan {
        val s = clip(plan, i) ?: return plan
        val l = s.lines.getOrNull(line) ?: return plan
        val len = l.endMs - l.startMs
        val start = (l.startMs + deltaMs).coerceIn(0, (s.durMs - len).coerceAtLeast(0))
        return with(plan, i, s.copy(lines = s.lines.toMutableList().also { it[line] = l.copy(startMs = start, endMs = start + len) }.sortedBy { it.startMs }))
    }

    /** A new caption at [atMs] for 2 s (inside the clip there). */
    fun addCaption(plan: StudioPlan, atMs: Long, text: String): StudioPlan {
        val (i, local) = at(plan, atMs)
        val s = clip(plan, i) ?: return plan
        val start = local.coerceIn(0, (s.durMs - 500).coerceAtLeast(0))
        val line = CaptionLine(start, minOf(start + 2_000, s.durMs), text.trim())
        return with(plan, i, s.copy(lines = (s.lines + line).sortedBy { it.startMs }))
    }

    // ---- text -------------------------------------------------------------------------------

    fun addText(plan: StudioPlan, atMs: Long, text: String, id: String): StudioPlan {
        val start = atMs.coerceIn(0, (plan.totalMs - 500).coerceAtLeast(0))
        return plan.copy(texts = plan.texts + TextItem(id, start, minOf(start + 2_500, plan.totalMs), text.trim(), 0.3f))
    }

    private fun text(plan: StudioPlan, id: String, f: (TextItem) -> TextItem?) =
        plan.copy(texts = plan.texts.mapNotNull { if (it.id == id) f(it) else it })

    fun editText(plan: StudioPlan, id: String, text: String) = text(plan, id) { t -> text.trim().takeIf { it.isNotEmpty() }?.let { t.copy(text = it) } }

    fun deleteText(plan: StudioPlan, id: String) = text(plan, id) { null }

    /** Longer or shorter by [deltaMs] (at least half a second, not past the end). */
    fun resizeText(plan: StudioPlan, id: String, deltaMs: Long) = text(plan, id) { t -> t.copy(endMs = (t.endMs + deltaMs).coerceIn(t.startMs + 500, plan.totalMs)) }

    /** Earlier or later by [deltaMs], keeping its length. */
    fun moveText(plan: StudioPlan, id: String, deltaMs: Long) = text(plan, id) { t ->
        val len = t.endMs - t.startMs
        val start = (t.startMs + deltaMs).coerceIn(0, (plan.totalMs - len).coerceAtLeast(0))
        t.copy(startMs = start, endMs = start + len)
    }

    fun placeText(plan: StudioPlan, id: String, y: Float) = text(plan, id) { it.copy(y = y.coerceIn(0.08f, 0.92f)) }

    /** The section texts the script put on clips become timeline text, so they can be moved and edited. */
    /**
     * The opening title ([hookLine]) and the series label above it become texts on the timeline,
     * over the first clip, so they can be moved, lengthened, reworded and restyled like any text.
     * Done once per edit; the style then stops drawing its own opener.
     */
    fun liftOpener(plan: StudioPlan, label: String?, hookLine: String?, newId: () -> String): StudioPlan {
        if (plan.openerLifted) return plan
        val first = plan.segments.indexOfFirst { it is ClipSegment && !it.tail && !it.teaser }
        if (first < 0) return plan.copy(openerLifted = true)
        val start = plan.startOf(first)
        val end = start + minOf(Tok.OPENER_MS, plan.segments[first].durMs)
        val extra = listOfNotNull(
            hookLine?.takeIf { it.isNotBlank() }?.let { TextItem(newId(), start, end, it, Tok.TITLE_Y, size = 1.15f) },
            label?.takeIf { it.isNotBlank() }?.let { TextItem(newId(), start, end, it.uppercase(), Tok.TITLE_Y - 0.065f, size = 0.42f) },
        )
        return plan.copy(texts = plan.texts + extra, openerLifted = true)
    }

    fun liftTexts(plan: StudioPlan, newId: () -> String): StudioPlan {
        val extra = ArrayList<TextItem>()
        var start = 0L
        val segs = plan.segments.map { s ->
            val out = if (s is ClipSegment && s.text != null) {
                extra += TextItem(newId(), start, start + minOf(Tok.SECTION_TEXT_MS, s.durMs), s.text, Tok.TITLE_Y)
                s.copy(text = null)
            } else s
            start += s.durMs
            out
        }
        return plan.copy(segments = segs, texts = plan.texts + extra)
    }

    /**
     * After a change: the first clip opens the Reel (the hook, with the title and hook line), the
     * loop end shows its first split second again, and texts stay inside the Reel.
     */
    fun normalize(plan: StudioPlan): StudioPlan {
        val firstClip = plan.segments.indexOfFirst { it is ClipSegment && !it.tail && !it.teaser }
        var segs = plan.segments.mapIndexed { k, s -> if (s is ClipSegment && !s.tail) s.copy(hook = k == firstClip) else s }
        val tail = segs.indexOfFirst { it is ClipSegment && it.tail }
        if (tail >= 0 && firstClip >= 0) {
            val f = segs[firstClip] as ClipSegment
            segs = segs.toMutableList().also { it[tail] = ClipSegment(f.bit, f.inMs, StudioPlanner.TAIL_MS.coerceAtMost(f.durMs), emptyList(), hook = false, tail = true) }
        }
        val total = segs.sumOf { it.durMs }
        val texts = plan.texts.mapNotNull { t ->
            if (t.startMs >= total) null else t.copy(endMs = minOf(t.endMs, total))
        }
        var out = plan.copy(segments = segs, texts = texts)
        // The engine sound follows its clips wherever they moved.
        val engine = plan.audio.filter { it.kind == TrackKind.ENGINE && it.file != null }
        if (engine.isNotEmpty()) {
            var n = 0
            out = TrackEdits.addEngine(out, engine.associate { it.bit.momentId to it.file!! }, { "eng-${n++}" }, engine.first().volume)
        }
        return TrackEdits.clamp(out)
    }

    /** Where each segment starts, in Reel ms. */
    fun starts(plan: StudioPlan): List<Long> {
        var t = 0L
        return plan.segments.map { s -> t.also { t += s.durMs } }
    }

    /** The nearest cut to [ms] within [snapMs], for snapping the playhead; null if none. */
    fun snap(plan: StudioPlan, ms: Long, snapMs: Long = 150): Long? =
        (starts(plan) + plan.totalMs).minByOrNull { abs(it - ms) }?.takeIf { abs(it - ms) <= snapMs }
}

/** Undo and redo for the timeline: every change pushes the plan before it. */
class EditHistory(start: StudioPlan) {
    private val undo = ArrayDeque<StudioPlan>()
    private val redo = ArrayDeque<StudioPlan>()
    private val undoLabels = ArrayDeque<String>()
    private val redoLabels = ArrayDeque<String>()

    /** What each undo step did, oldest first. */
    val steps: List<String> get() = undoLabels.toList()
    var current: StudioPlan = start
        private set

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    fun apply(next: StudioPlan, label: String = "Change") {
        if (next == current) return
        undo.addLast(current)
        undoLabels.addLast(label)
        if (undo.size > 100) { undo.removeFirst(); undoLabels.removeFirst() }
        redo.clear()
        redoLabels.clear()
        current = next
    }

    /** While a finger drags (a trim): show [next] without adding a step yet. */
    fun preview(next: StudioPlan) { current = next }

    /** The drag ended: one undo step back to [before]. */
    fun settle(before: StudioPlan, label: String = "Trim") {
        if (before == current) return
        undo.addLast(before)
        undoLabels.addLast(label)
        if (undo.size > 100) { undo.removeFirst(); undoLabels.removeFirst() }
        redo.clear()
        redoLabels.clear()
    }

    /** Takes back the last change; returns its name (null when there was none). */
    fun undo(): String? = undo.removeLastOrNull()?.let {
        val label = undoLabels.removeLastOrNull() ?: "Change"
        redo.addLast(current); redoLabels.addLast(label); current = it
        label
    }

    /** Puts back the last change taken back; returns its name (null when there was none). */
    fun redo(): String? = redo.removeLastOrNull()?.let {
        val label = redoLabels.removeLastOrNull() ?: "Change"
        undo.addLast(current); undoLabels.addLast(label); current = it
        label
    }

    /** Goes back to just before step [index] of [steps] (undoing it and everything after). */
    fun undoTo(index: Int) {
        while (undo.size > index && undo.isNotEmpty()) undo()
    }
}
