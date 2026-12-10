package com.ridetrack.app.studio

/** What a row of the timeline's stack holds: one kind each. */
enum class RowKind(val label: String, val prefix: String) {
    TEXT("Text", "t"), OVERLAYS("Overlays", "o"), LAYERS("Video on top", "v"), LIVE("Live", "live"), CUTOUT("Cutout", "cut");

    /** Kinds there can be several rows of (Live and Cutout have one each). */
    val many: Boolean get() = this == TEXT || this == OVERLAYS || this == LAYERS
}

/** One row of the stack. */
data class StackRow(val id: String, val kind: RowKind)

/**
 * The rows the rider arranges, front first: the top row is drawn over the ones below it, and
 * everything below the Cutout row goes behind the rider. Each text, overlay and video on top
 * sits on a row of its kind, never overlapping another item on its row. Pure (unit-tested).
 */
object Stack {
    /** [plan]'s rows, put in order: every item on a row of its kind, no overlaps, no empty rows, one Live and one Cutout. */
    fun normalize(plan: StudioPlan): StudioPlan {
        var p = if (plan.rows.isEmpty()) legacy(plan) else plan
        // One Live and one Cutout row, always (shown only when they hold something).
        var rows = p.rows.distinctBy { it.id }
        if (rows.count { it.kind == RowKind.LIVE } != 1) rows = rows.filter { it.kind != RowKind.LIVE }.let { r ->
            val cut = r.indexOfFirst { it.kind == RowKind.CUTOUT }
            if (cut >= 0) r.toMutableList().apply { add(cut, StackRow("live", RowKind.LIVE)) } else r + StackRow("live", RowKind.LIVE)
        }
        if (rows.count { it.kind == RowKind.CUTOUT } != 1) rows = rows.filter { it.kind != RowKind.CUTOUT } + StackRow("cut", RowKind.CUTOUT)
        p = p.copy(rows = rows)
        // Items on a row that's gone or of another kind: placed as if new.
        p.texts.forEach { t -> if (!fits(p, t.row, RowKind.TEXT)) p = put(p, RowKind.TEXT, t.id, place(p, RowKind.TEXT, t.startMs, t.endMs, null, t.id)) }
        p.stickers.forEach { s -> if (!fits(p, s.row, RowKind.OVERLAYS)) p = put(p, RowKind.OVERLAYS, s.id, place(p, RowKind.OVERLAYS, s.startMs, s.endMs, null, s.id)) }
        p.layers.forEach { l -> if (!fits(p, l.row, RowKind.LAYERS)) p = put(p, RowKind.LAYERS, l.id, place(p, RowKind.LAYERS, l.startMs, l.endMs, null, l.id)) }
        p = untangle(p)
        // Empty rows go (Live and Cutout stay).
        val used = (p.texts.map { it.row } + p.stickers.map { it.row } + p.layers.map { it.row }).toSet()
        return p.copy(rows = p.rows.filter { !it.kind.many || it.id in used })
    }

    /** The items on row [id], as time spans with their ids. */
    fun items(plan: StudioPlan, id: String): List<Item> {
        val r = plan.rows.firstOrNull { it.id == id } ?: return emptyList()
        return when (r.kind) {
            RowKind.TEXT -> plan.texts.filter { it.row == id }.map { Item(it.id, it.startMs, it.endMs) }
            RowKind.OVERLAYS -> plan.stickers.filter { it.row == id }.map { Item(it.id, it.startMs, it.endMs) }
            RowKind.LAYERS -> plan.layers.filter { it.row == id }.map { Item(it.id, it.startMs, it.endMs) }
            else -> emptyList()
        }
    }

    /** A run of rows drawn together: drawn rows ([ids]) or one row of videos on top ([layer]). */
    data class Band(val ids: Set<String>, val layer: String?)

    /**
     * [rows] back to front, cut into bands at each row of videos on top, so a preview can draw
     * the drawn rows and the playing videos in the stack's order.
     */
    fun bands(rows: List<StackRow>): List<Band> {
        val out = ArrayList<Band>()
        var run = LinkedHashSet<String>()
        for (r in rows) {
            if (r.kind == RowKind.LAYERS) {
                if (run.isNotEmpty()) { out += Band(run, null); run = LinkedHashSet() }
                out += Band(emptySet(), r.id)
            } else run += r.id
        }
        if (run.isNotEmpty()) out += Band(run, null)
        return out
    }

    data class Item(val id: String, val startMs: Long, val endMs: Long)

    /** Rows below the Cutout row: their items go behind the rider. */
    fun behind(plan: StudioPlan): Set<String> {
        val cut = plan.rows.indexOfFirst { it.kind == RowKind.CUTOUT }
        return if (cut < 0) emptySet() else plan.rows.drop(cut + 1).map { it.id }.toSet()
    }

    /** The Live row is below the Cutout row. */
    fun liveBehind(plan: StudioPlan): Boolean = plan.rows.firstOrNull { it.kind == RowKind.LIVE }?.id in behind(plan)

    /**
     * Videos on top can be laid over the finished picture (the faster way) only when every one of
     * their rows is above every other row that shows something; otherwise they're drawn in order.
     */
    fun layersOnTop(plan: StudioPlan, o: StudioOptions): Boolean {
        val showing = plan.rows.filter { r ->
            when (r.kind) {
                RowKind.LAYERS -> false
                RowKind.LIVE -> o.live != null || o.speedBadge
                RowKind.CUTOUT -> plan.segments.any { it is ClipSegment && it.cutout != null }
                else -> items(plan, r.id).isNotEmpty()
            }
        }
        val firstOther = showing.minOfOrNull { plan.rows.indexOf(it) } ?: return true
        val lastLayer = plan.rows.indexOfLast { it.kind == RowKind.LAYERS }
        return lastLayer < firstOther
    }

    /**
     * A caption shows while a video on top plays ([voice]: the voice-over's captions, Reel time).
     * Laid over the finished picture, that video would cover the caption, so the Reel is made
     * the frame-by-frame way instead (captions stay in front). A little either side, as captions
     * come in early and stay a moment.
     */
    fun captionsUnderLayers(plan: StudioPlan, o: StudioOptions, voice: List<CaptionLine>): Boolean {
        if (!o.captions) return false
        val starts = TimelineEdits.starts(plan)
        val spans = plan.segments.flatMapIndexed { i, seg ->
            if (seg !is ClipSegment || seg.tail) emptyList()
            else seg.lines.map { (starts[i] + it.startMs) to (starts[i] + minOf(it.endMs, seg.durMs)) }
        } + voice.map { it.startMs to it.endMs }
        return plan.layers.any { l -> !l.hidden && spans.any { (a, b) -> b + CAPTION_SLACK > l.startMs && a - CAPTION_SLACK < l.endMs } }
    }

    private const val CAPTION_SLACK = 300L

    /** Row [id] moved to place [to] in the stack (0 = the top). */
    fun moveRow(plan: StudioPlan, id: String, to: Int): StudioPlan {
        val r = plan.rows.firstOrNull { it.id == id } ?: return plan
        val rest = plan.rows.filter { it.id != id }
        return plan.copy(rows = rest.toMutableList().apply { add(to.coerceIn(0, rest.size), r) })
    }

    /**
     * Item [itemId] of [kind] moved onto the row at place [to]: kept there when that row is of its
     * kind and has room, otherwise a new row of its own goes in at that place (past the end = at
     * the bottom).
     */
    fun moveItem(plan: StudioPlan, kind: RowKind, itemId: String, to: Int): StudioPlan {
        val span = spanOf(plan, kind, itemId) ?: return plan
        val target = plan.rows.getOrNull(to)
        if (target != null && target.kind == kind && room(plan, target.id, span.startMs, span.endMs, itemId)) return normalize(put(plan, kind, itemId, target.id))
        // Onto a row of its kind that's taken there: a new row just under it. Elsewhere: a new row in its place.
        val at = if (target != null && target.kind == kind) to + 1 else to
        val (p, id) = newRow(plan, kind, at.coerceIn(0, plan.rows.size))
        return normalize(put(p, kind, itemId, id))
    }

    /**
     * Where a new item of [kind] over [startMs]..[endMs] goes: the row of [near] (the item last
     * touched) if it has room; else a new row just above that one; with no such item, the top
     * row of its kind with room, else a new row above it; with no row of its kind, a new row on top.
     * Returns the plan (with any new row) and the row's id.
     */
    fun placeNew(plan: StudioPlan, kind: RowKind, startMs: Long, endMs: Long, near: String?): Pair<StudioPlan, String> {
        val hint = near?.let { h -> plan.rows.firstOrNull { it.id == h && it.kind == kind } }
        if (hint != null) {
            if (room(plan, hint.id, startMs, endMs, null)) return plan to hint.id
            return newRow(plan, kind, plan.rows.indexOf(hint))
        }
        val first = plan.rows.firstOrNull { it.kind == kind } ?: return newRow(plan, kind, 0)
        if (room(plan, first.id, startMs, endMs, null)) return plan to first.id
        return newRow(plan, kind, plan.rows.indexOf(first))
    }

    /** New items (no row yet) placed by [placeNew], near the item of their kind last touched ([near]). */
    fun placeNewItems(plan: StudioPlan, near: (RowKind) -> String?): StudioPlan {
        if (plan.rows.isEmpty()) return plan
        var p = plan
        plan.texts.filter { it.row == null }.forEach { t -> val (q, r) = placeNew(p, RowKind.TEXT, t.startMs, t.endMs, near(RowKind.TEXT)); p = put(q, RowKind.TEXT, t.id, r) }
        plan.stickers.filter { it.row == null }.forEach { s -> val (q, r) = placeNew(p, RowKind.OVERLAYS, s.startMs, s.endMs, near(RowKind.OVERLAYS)); p = put(q, RowKind.OVERLAYS, s.id, r) }
        plan.layers.filter { it.row == null }.forEach { l -> val (q, r) = placeNew(p, RowKind.LAYERS, l.startMs, l.endMs, near(RowKind.LAYERS)); p = put(q, RowKind.LAYERS, l.id, r) }
        return p
    }

    /** The row an item is on. */
    fun rowOf(plan: StudioPlan, kind: RowKind, itemId: String): String? = when (kind) {
        RowKind.TEXT -> plan.texts.firstOrNull { it.id == itemId }?.row
        RowKind.OVERLAYS -> plan.stickers.firstOrNull { it.id == itemId }?.row
        RowKind.LAYERS -> plan.layers.firstOrNull { it.id == itemId }?.row
        else -> null
    }

    // ---- inside ----

    private fun fits(p: StudioPlan, row: String?, kind: RowKind) = row != null && p.rows.any { it.id == row && it.kind == kind }

    private fun place(p: StudioPlan, kind: RowKind, a: Long, b: Long, near: String?, self: String): String =
        p.rows.firstOrNull { it.kind == kind && room(p, it.id, a, b, self) }?.id ?: (near ?: "")

    private fun room(p: StudioPlan, row: String, a: Long, b: Long, self: String?): Boolean =
        items(p, row).none { it.id != self && it.startMs < b && a < it.endMs }

    private fun spanOf(p: StudioPlan, kind: RowKind, id: String): Item? = when (kind) {
        RowKind.TEXT -> p.texts.firstOrNull { it.id == id }?.let { Item(it.id, it.startMs, it.endMs) }
        RowKind.OVERLAYS -> p.stickers.firstOrNull { it.id == id }?.let { Item(it.id, it.startMs, it.endMs) }
        RowKind.LAYERS -> p.layers.firstOrNull { it.id == id }?.let { Item(it.id, it.startMs, it.endMs) }
        else -> null
    }

    private fun put(p: StudioPlan, kind: RowKind, id: String, row: String): StudioPlan {
        // No row with room yet: a new one, on top.
        val (q, r) = if (row.isEmpty() || p.rows.none { it.id == row }) newRow(p, kind, 0) else p to row
        return when (kind) {
            RowKind.TEXT -> q.copy(texts = q.texts.map { if (it.id == id) it.copy(row = r) else it })
            RowKind.OVERLAYS -> q.copy(stickers = q.stickers.map { if (it.id == id) it.copy(row = r) else it })
            RowKind.LAYERS -> q.copy(layers = q.layers.map { if (it.id == id) it.copy(row = r) else it })
            else -> q
        }
    }

    /** A new, empty row of [kind] at place [at]; its id is the kind's letter and the next number. */
    fun newRow(p: StudioPlan, kind: RowKind, at: Int): Pair<StudioPlan, String> {
        val n = (p.rows.mapNotNull { r -> r.id.takeIf { r.kind == kind }?.removePrefix(kind.prefix)?.toIntOrNull() }.maxOrNull() ?: -1) + 1
        val id = kind.prefix + n
        return p.copy(rows = p.rows.toMutableList().apply { add(at.coerceIn(0, size), StackRow(id, kind)) }) to id
    }

    /** Items overlapping on a row: the later one goes to a new row just under it. */
    private fun untangle(plan: StudioPlan): StudioPlan {
        var p = plan
        var guard = 0
        while (guard++ < 200) {
            val clash = p.rows.firstNotNullOfOrNull { r ->
                val its = items(p, r.id).sortedWith(compareBy({ it.startMs }, { it.id }))
                its.zipWithNext().firstOrNull { (a, b) -> b.startMs < a.endMs }?.let { r to it.second }
            } ?: return p
            val (row, item) = clash
            val (q, id) = newRow(p, row.kind, p.rows.indexOf(row) + 1)
            p = put(q, row.kind, item.id, id)
        }
        return p
    }

    /**
     * Rows for a Reel made before rows could be arranged: videos on top, overlays, text, then the
     * live numbers, with the cutout where its old place put it (and text marked "behind" just
     * under it). Overlapping items went on lanes then: each lane becomes a row.
     */
    internal fun legacy(plan: StudioPlan): StudioPlan {
        val behindKinds = CutRow.entries.filter { it.ordinal >= plan.cutoutRow }.toSet()
        val rows = ArrayList<StackRow>()
        var texts = plan.texts
        var stickers = plan.stickers
        var layers = plan.layers
        fun lanes(kind: RowKind, behind: Boolean, only: (String) -> Boolean) {
            val tag = if (behind) "b" else ""
            when (kind) {
                RowKind.LAYERS -> {
                    val top = layers.asReversed().filter { only(it.id) }
                    val lane = Lanes.pack(top.map { Lanes.Span(it.startMs, it.endMs) })
                    (0 until Lanes.count(lane)).forEach { rows += StackRow("v$tag$it", kind) }
                    val by = top.indices.associate { top[it].id to "v$tag${lane[it]}" }
                    layers = layers.map { l -> by[l.id]?.let { l.copy(row = it) } ?: l }
                }
                RowKind.OVERLAYS -> {
                    val top = stickers.asReversed().filter { only(it.id) }
                    val lane = Lanes.pack(top.map { Lanes.Span(it.startMs, it.endMs) })
                    (0 until Lanes.count(lane)).forEach { rows += StackRow("o$tag$it", kind) }
                    val by = top.indices.associate { top[it].id to "o$tag${lane[it]}" }
                    stickers = stickers.map { s -> by[s.id]?.let { s.copy(row = it) } ?: s }
                }
                else -> {
                    val top = texts.asReversed().filter { only(it.id) }
                    val lane = Lanes.pack(top.map { Lanes.Span(it.startMs, it.endMs) })
                    (0 until Lanes.count(lane)).forEach { rows += StackRow("t$tag$it", kind) }
                    val by = top.indices.associate { top[it].id to "t$tag${lane[it]}" }
                    texts = texts.map { t -> by[t.id]?.let { t.copy(row = it) } ?: t }
                }
            }
        }
        val order = listOf(CutRow.LAYERS to RowKind.LAYERS, CutRow.OVERLAYS to RowKind.OVERLAYS, CutRow.TEXT to RowKind.TEXT)
        val textAllBehind = CutRow.TEXT in behindKinds
        val oneBehind = plan.texts.filter { it.behind && !textAllBehind }.map { it.id }.toSet()
        order.filter { it.first !in behindKinds }.forEach { (_, k) -> lanes(k, false) { id -> k != RowKind.TEXT || id !in oneBehind } }
        if (CutRow.OVERLAYS !in behindKinds) rows += StackRow("live", RowKind.LIVE)
        rows += StackRow("cut", RowKind.CUTOUT)
        if (oneBehind.isNotEmpty()) lanes(RowKind.TEXT, true) { it in oneBehind }
        order.filter { it.first in behindKinds }.forEach { (_, k) -> lanes(k, true) { true } }
        if (CutRow.OVERLAYS in behindKinds) rows += StackRow("live", RowKind.LIVE)
        return plan.copy(rows = rows, texts = texts, stickers = stickers, layers = layers)
    }
}
