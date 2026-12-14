package com.ridetrack.app.studio

/**
 * Trimming a timeline block by its edges: the selected block's start or end moves by [ms] (from
 * the plan before the drag), the other edge stays. Each kind keeps its own least length and stays
 * inside the Reel (sounds and videos on top also inside their recording). Pure, unit-tested.
 */
object Edges {
    /** The least a caption line can be. */
    const val CAPTION_MIN_MS = 300L
    /** The least text, an overlay or an adjustment block can be. */
    const val ITEM_MIN_MS = 500L

    /** Where the edge is now (Reel time), for snapping; null when [pick] has no edges to trim. */
    fun at(plan: StudioPlan, pick: TimelinePick, start: Boolean): Long? = when (pick) {
        is TimelinePick.Text -> plan.texts.firstOrNull { it.id == pick.id }?.let { if (start) it.startMs else it.endMs }
        is TimelinePick.Sticker -> plan.stickers.firstOrNull { it.id == pick.id }?.let { if (start) it.startMs else it.endMs }
        is TimelinePick.Adjust -> plan.adjusts.firstOrNull { it.id == pick.id }?.let { if (start) it.startMs else it.endMs }
        is TimelinePick.Layer -> plan.layers.firstOrNull { it.id == pick.id }?.let { if (start) it.startMs else it.endMs }
        is TimelinePick.Audio -> plan.audio.firstOrNull { it.id == pick.id }?.let { if (start) it.startMs else it.startMs + it.durMs }
        is TimelinePick.Caption -> {
            val s = plan.segments.getOrNull(pick.index) as? ClipSegment
            s?.lines?.getOrNull(pick.line)?.let { l -> plan.startOf(pick.index) + if (start) l.startMs else minOf(l.endMs, s.durMs) }
        }
        is TimelinePick.Cutout -> {
            val s = plan.segments.getOrNull(pick.clipIndex) as? ClipSegment
            val sp = s?.let { Cutouts.span(it) }
            if (s == null || sp == null) null else plan.startOf(pick.clipIndex) + reelOf(s, if (start) sp.first else sp.last)
        }
        else -> null
    }

    /** [pick]'s [start] (or end) edge moved by [ms]. */
    fun trim(plan: StudioPlan, pick: TimelinePick, start: Boolean, ms: Long): StudioPlan = when (pick) {
        is TimelinePick.Text -> plan.copy(texts = plan.texts.map { t ->
            if (t.id != pick.id) t else if (start) (t.startMs + ms).coerceIn(0, (t.endMs - ITEM_MIN_MS).coerceAtLeast(0)).let { s -> t.copy(startMs = s, keys = ItemPoints.later(t.keys, s - t.startMs, ItemPoints.base(t))) }
            else t.copy(endMs = (t.endMs + ms).coerceIn(t.startMs + ITEM_MIN_MS, plan.totalMs.coerceAtLeast(t.startMs + ITEM_MIN_MS)))
        })
        is TimelinePick.Sticker -> plan.copy(stickers = plan.stickers.map { t ->
            if (t.id != pick.id) t else if (start) (t.startMs + ms).coerceIn(0, (t.endMs - ITEM_MIN_MS).coerceAtLeast(0)).let { s -> t.copy(startMs = s, keys = ItemPoints.later(t.keys, s - t.startMs, ItemPoints.base(t))) }
            else t.copy(endMs = (t.endMs + ms).coerceIn(t.startMs + ITEM_MIN_MS, plan.totalMs.coerceAtLeast(t.startMs + ITEM_MIN_MS)))
        })
        is TimelinePick.Adjust -> plan.copy(adjusts = plan.adjusts.map { a ->
            if (a.id != pick.id) a else {
                val b = if (start) (a.startMs + ms).coerceIn(0, (a.endMs - ITEM_MIN_MS).coerceAtLeast(0)).let { s -> a.copy(startMs = s, keys = Adjusts.later(a, s - a.startMs)) }
                else a.copy(endMs = (a.endMs + ms).coerceIn(a.startMs + ITEM_MIN_MS, plan.totalMs.coerceAtLeast(a.startMs + ITEM_MIN_MS)))
                b.copy(whole = a.whole && b.startMs == 0L && b.endMs >= plan.totalMs)
            }
        })
        is TimelinePick.Layer -> plan.copy(layers = plan.layers.map { l ->
            if (l.id != pick.id) l else if (start) {
                // Its start comes earlier or later in its recording too; its end stays put.
                val d = ms.coerceIn(-minOf(l.inMs, l.startMs), l.durMs - TrackEdits.MIN_MS)
                l.copy(inMs = l.inMs + d, startMs = l.startMs + d, durMs = l.durMs - d, keys = l.keys.map { k -> k.copy(atMs = (k.atMs - d).coerceAtLeast(0)) })
            } else {
                val max = minOf(l.bit.clipDurationMs - l.inMs, plan.totalMs - l.startMs).coerceAtLeast(TrackEdits.MIN_MS)
                l.copy(durMs = (l.durMs + ms).coerceIn(TrackEdits.MIN_MS, max))
            }
        })
        is TimelinePick.Audio -> if (start) TrackEdits.trimAudioStart(plan, pick.id, ms) else TrackEdits.resizeAudio(plan, pick.id, ms)
        is TimelinePick.Caption -> {
            val s = plan.segments.getOrNull(pick.index) as? ClipSegment
            val l = s?.lines?.getOrNull(pick.line)
            if (s == null || l == null) plan else {
                val end = minOf(l.endMs, s.durMs)
                val nl = if (start) l.copy(startMs = (l.startMs + ms).coerceIn(0, (end - CAPTION_MIN_MS).coerceAtLeast(0)))
                else l.copy(endMs = (end + ms).coerceIn(l.startMs + CAPTION_MIN_MS, s.durMs.coerceAtLeast(l.startMs + CAPTION_MIN_MS)))
                val lines = s.lines.toMutableList().also { it[pick.line] = nl }
                plan.copy(segments = plan.segments.toMutableList().also { it[pick.index] = s.copy(lines = lines) })
            }
        }
        is TimelinePick.Cutout -> {
            val s = plan.segments.getOrNull(pick.clipIndex) as? ClipSegment
            val sp = s?.let { Cutouts.span(it) }
            if (s == null || sp == null) plan else {
                // Dragged on the Reel's clock, kept in the clip's own file time.
                val d = ms * s.sourceMs / s.durMs.coerceAtLeast(1)
                val end = s.inMs + s.sourceMs
                val c = s.cutout!!
                val nc = if (start) c.copy(fromMs = (sp.first + d).coerceIn(s.inMs, sp.last - Cutouts.MIN_MS), toMs = sp.last)
                else c.copy(fromMs = sp.first, toMs = (sp.last + d).coerceIn(sp.first + Cutouts.MIN_MS, end))
                Cutouts.clampAll(plan.copy(segments = plan.segments.toMutableList().also { it[pick.clipIndex] = s.copy(cutout = nc) }))
            }
        }
        else -> plan
    }

    /** Where [clipMs] of [s]'s file falls on the Reel, from the clip's start. */
    fun reelOf(s: ClipSegment, clipMs: Long): Long = (clipMs - s.inMs) * s.durMs / s.sourceMs.coerceAtLeast(1)

    /** A copy of text [id] right after it (the same length, inside the Reel), under [newId]. */
    fun duplicateText(plan: StudioPlan, id: String, newId: String): StudioPlan {
        val t = plan.texts.firstOrNull { it.id == id } ?: return plan
        val len = t.endMs - t.startMs
        val start = minOf(t.endMs, (plan.totalMs - len).coerceAtLeast(0))
        return plan.copy(texts = plan.texts + t.copy(id = newId, startMs = start, endMs = minOf(start + len, plan.totalMs)))
    }

    /** A copy of overlay [id] right after it, under [newId]. */
    fun duplicateSticker(plan: StudioPlan, id: String, newId: String): StudioPlan {
        val t = plan.stickers.firstOrNull { it.id == id } ?: return plan
        val len = t.endMs - t.startMs
        val start = minOf(t.endMs, (plan.totalMs - len).coerceAtLeast(0))
        return plan.copy(stickers = plan.stickers + t.copy(id = newId, startMs = start, endMs = minOf(start + len, plan.totalMs)))
    }

    /**
     * The clip at [from] dropped at clip place [to] (places count clips only: titles, stats and the
     * loop end stay where they are). Returns the plan and the clip's segment index now.
     */
    fun reorder(plan: StudioPlan, from: Int, to: Int): Pair<StudioPlan, Int> = reorderGroup(plan, setOf(from), to).let { (p, s) -> p to (s.firstOrNull() ?: from) }

    /**
     * The clips at [indices] (side by side) moved together so the first lands at clip place [to].
     * Returns the plan and where they are now; a selection with gaps doesn't move.
     */
    fun reorderGroup(plan: StudioPlan, indices: Set<Int>, to: Int): Pair<StudioPlan, Set<Int>> {
        val clipIdx = plan.segments.indices.filter { (plan.segments[it] as? ClipSegment)?.tail == false }
        val chosen = indices.filter { it in clipIdx }.sorted()
        if (chosen.isEmpty() || !sideBySide(plan, chosen.toSet())) return plan to indices
        val rest = clipIdx.filter { it !in chosen }
        val at = to.coerceIn(0, rest.size)
        val order = rest.toMutableList().apply { addAll(at, chosen) }
        if (order == clipIdx) return plan to indices
        val segs = plan.segments.toMutableList()
        clipIdx.forEachIndexed { k, slot -> segs[slot] = plan.segments[order[k]] }
        return TimelineEdits.normalize(plan.copy(segments = segs)) to chosen.indices.map { clipIdx[at + it] }.toSet()
    }

    /** The clips at [indices] sit next to each other (no other clip between them). */
    fun sideBySide(plan: StudioPlan, indices: Set<Int>): Boolean {
        val clipIdx = plan.segments.indices.filter { (plan.segments[it] as? ClipSegment)?.tail == false }
        val places = indices.map { clipIdx.indexOf(it) }.sorted()
        if (places.isEmpty() || places.first() < 0) return false
        return places.zipWithNext().all { (a, b) -> b == a + 1 }
    }
}
