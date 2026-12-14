package com.ridetrack.app.studio

import kotlin.math.abs

/**
 * Points for timeline text and overlays (stickers): where the item is, its size, turn and
 * opacity at [ItemKey.atMs] (ms from the item's start). Between points it moves from one to the
 * next, shaped by the earlier point's [ItemKey.ease]. With no points the item stays where it is.
 * Once it has points, moving it on the video (or in Transform) sets the point at the playhead.
 */
object ItemPoints {
    /** A change this close to a point is that point. */
    const val SAME_MS = 100L

    /** Where the item is [localMs] after it starts: between its points, or [base] with none. */
    fun at(keys: List<ItemKey>, localMs: Long, base: ItemKey): ItemKey {
        if (keys.isEmpty()) return base.copy(atMs = localMs)
        if (localMs <= keys.first().atMs) return keys.first().copy(atMs = localMs)
        if (localMs >= keys.last().atMs) return keys.last().copy(atMs = localMs)
        val b = keys.indexOfFirst { it.atMs >= localMs }
        val k1 = keys[b - 1]
        val k2 = keys[b]
        val e = k1.ease.of((localMs - k1.atMs).toFloat() / (k2.atMs - k1.atMs).coerceAtLeast(1))
        fun mix(a: Float, z: Float) = a + (z - a) * e
        // The short way round.
        val turn = ((k2.rotation - k1.rotation + 540f) % 360f) - 180f
        return ItemKey(localMs, mix(k1.x, k2.x), mix(k1.y, k2.y), mix(k1.size, k2.size), wrap(k1.rotation + turn * e), mix(k1.opacity, k2.opacity), k1.ease)
    }

    /** Points kept at the same Reel time when the item starts [d] ms later (earlier if negative); one cut off becomes a point at the new start. */
    fun later(keys: List<ItemKey>, d: Long, base: ItemKey): List<ItemKey> {
        if (keys.isEmpty() || d == 0L) return keys
        val moved = keys.map { it.copy(atMs = it.atMs - d) }
        if (moved.none { it.atMs < 0 }) return moved
        return listOf(at(keys, d, base).copy(atMs = 0)) + moved.filter { it.atMs > SAME_MS }
    }

    fun base(t: TextItem) = ItemKey(0, t.x, t.y, t.size, t.rotation, t.opacity)
    fun base(s: StickerItem) = ItemKey(0, s.x, s.y, s.size, s.rotation)

    fun pose(t: TextItem, localMs: Long) = at(t.keys, localMs, base(t))
    fun pose(s: StickerItem, localMs: Long) = at(s.keys, localMs, base(s))

    /** The text as drawn [localMs] after it starts. */
    fun text(t: TextItem, localMs: Long): TextItem =
        if (t.keys.isEmpty()) t else pose(t, localMs).let { k -> t.copy(x = k.x, y = k.y, size = k.size, rotation = k.rotation, opacity = k.opacity) }

    /** The overlay as drawn [localMs] after it starts. */
    fun sticker(s: StickerItem, localMs: Long): StickerItem =
        if (s.keys.isEmpty()) s else pose(s, localMs).let { k -> s.copy(x = k.x, y = k.y, size = k.size, rotation = k.rotation) }

    /** [keys] with the point at [localMs] set to [k] (replacing one within [SAME_MS]). */
    private fun put(keys: List<ItemKey>, k: ItemKey): List<ItemKey> {
        val near = keys.firstOrNull { abs(it.atMs - k.atMs) <= SAME_MS }
        val at = near?.atMs ?: k.atMs
        return (keys.filter { it !== near } + k.copy(atMs = at, ease = near?.ease ?: k.ease)).sortedBy { it.atMs }
    }

    /** A point where the item is now; the first also marks its start. */
    private fun added(keys: List<ItemKey>, base: ItemKey, localMs: Long): List<ItemKey> {
        val start = if (keys.isEmpty() && localMs > SAME_MS) listOf(base.copy(atMs = 0)) else emptyList()
        return put(keys + start, at(keys, localMs, base))
    }

    private fun wrap(deg: Float) = ((deg + 180f) % 360f + 360f) % 360f - 180f

    private fun fit(k: ItemKey, sizes: ClosedFloatingPointRange<Float>) = k.copy(
        x = k.x.coerceIn(0.05f, 0.95f), y = k.y.coerceIn(0.05f, 0.95f), size = k.size.coerceIn(sizes), rotation = wrap(k.rotation), opacity = k.opacity.coerceIn(0f, 1f),
    )

    private fun text(plan: StudioPlan, id: String, f: (TextItem) -> TextItem) = plan.copy(texts = plan.texts.map { if (it.id == id) f(it) else it })
    private fun sticker(plan: StudioPlan, id: String, f: (StickerItem) -> StickerItem) = plan.copy(stickers = plan.stickers.map { if (it.id == id) f(it) else it })
    private val TEXT_SIZES = 0.4f..3f
    private val STICKER_SIZES = 0.3f..4f

    /** Moves, sizes, turns or fades the text at [atMs] (Reel time): its point there if it has points, else the text itself. */
    fun editText(plan: StudioPlan, id: String, atMs: Long, f: (ItemKey) -> ItemKey) = text(plan, id) { t ->
        val local = (atMs - t.startMs).coerceIn(0, t.endMs - t.startMs)
        val k = fit(f(pose(t, local)), TEXT_SIZES)
        if (t.keys.isEmpty()) t.copy(x = k.x, y = k.y, size = k.size, rotation = k.rotation, opacity = k.opacity) else t.copy(keys = put(t.keys, k))
    }

    /** As [editText], for an overlay (no opacity). */
    fun editSticker(plan: StudioPlan, id: String, atMs: Long, f: (ItemKey) -> ItemKey) = sticker(plan, id) { s ->
        val local = (atMs - s.startMs).coerceIn(0, s.endMs - s.startMs)
        val k = fit(f(pose(s, local)), STICKER_SIZES).copy(opacity = 1f)
        if (s.keys.isEmpty()) s.copy(x = k.x, y = k.y, size = k.size, rotation = k.rotation) else s.copy(keys = put(s.keys, k))
    }

    fun addTextKey(plan: StudioPlan, id: String, atMs: Long) = text(plan, id) { t -> t.copy(keys = added(t.keys, base(t), (atMs - t.startMs).coerceIn(0, t.endMs - t.startMs))) }
    fun addStickerKey(plan: StudioPlan, id: String, atMs: Long) = sticker(plan, id) { s -> s.copy(keys = added(s.keys, base(s), (atMs - s.startMs).coerceIn(0, s.endMs - s.startMs))) }

    /** Takes out the [k]th point; the last one left becomes where the item stays. */
    fun removeTextKey(plan: StudioPlan, id: String, k: Int) = text(plan, id) { t ->
        val rest = t.keys.filterIndexed { j, _ -> j != k }
        rest.singleOrNull()?.let { only -> t.copy(x = only.x, y = only.y, size = only.size, rotation = only.rotation, opacity = only.opacity, keys = emptyList()) } ?: t.copy(keys = rest)
    }

    fun removeStickerKey(plan: StudioPlan, id: String, k: Int) = sticker(plan, id) { s ->
        val rest = s.keys.filterIndexed { j, _ -> j != k }
        rest.singleOrNull()?.let { only -> s.copy(x = only.x, y = only.y, size = only.size, rotation = only.rotation, keys = emptyList()) } ?: s.copy(keys = rest)
    }

    /** No points: it stays where its first point was. */
    fun clearText(plan: StudioPlan, id: String) = text(plan, id) { t ->
        t.keys.firstOrNull()?.let { f -> t.copy(x = f.x, y = f.y, size = f.size, rotation = f.rotation, opacity = f.opacity, keys = emptyList()) } ?: t
    }

    fun clearSticker(plan: StudioPlan, id: String) = sticker(plan, id) { s ->
        s.keys.firstOrNull()?.let { f -> s.copy(x = f.x, y = f.y, size = f.size, rotation = f.rotation, keys = emptyList()) } ?: s
    }

    /** The point at [atMs] (Reel time), if the item is on one. */
    fun near(keys: List<ItemKey>, startMs: Long, atMs: Long): ItemKey? = keys.firstOrNull { abs(startMs + it.atMs - atMs) <= SAME_MS }

    /** How the item moves on from the point at [atMs] (Reel time). */
    fun easeText(plan: StudioPlan, id: String, atMs: Long, ease: Ease) = text(plan, id) { t ->
        t.copy(keys = t.keys.map { if (abs(t.startMs + it.atMs - atMs) <= SAME_MS) it.copy(ease = ease) else it })
    }

    fun easeSticker(plan: StudioPlan, id: String, atMs: Long, ease: Ease) = sticker(plan, id) { s ->
        s.copy(keys = s.keys.map { if (abs(s.startMs + it.atMs - atMs) <= SAME_MS) it.copy(ease = ease) else it })
    }
}
