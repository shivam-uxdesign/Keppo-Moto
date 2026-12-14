package com.ridetrack.app.studio

import android.graphics.Canvas

/**
 * One frame's graphics over segment [i] of a Reel, [localMs] into it: the made video and the
 * editor's preview both draw through here, so what the rider sees is what they get.
 */
object ReelOverlay {
    /** What's live at the frame: speed (−1 = none), the clock, lean (null = unknown). */
    data class Live(val kmh: Int, val clock: String, val lean: Int?)

    /**
     * The speed, clock and lean at [wall] in clip [seg]. Clips from other rides have no samples
     * here: their own speed; no speed for that moment (a GPS gap, a phone video): none rather
     * than a wrong "0".
     */
    fun liveAt(input: RenderInput, seg: ClipSegment, wall: Long): Live {
        val kmh = input.speedAt(wall).takeIf { it >= 0 && seg.bit.fromRide == null } ?: seg.bit.speedKmh.toInt().takeIf { it > 0 } ?: -1
        return Live(kmh, input.clockAt(wall), input.leanAt(wall))
    }

    /** [liveAt] for the editor's preview, [localMs] into the segment (its time runs at the clip's speed). */
    fun liveAt(input: RenderInput, seg: ClipSegment, localMs: Long, durMs: Long): Live {
        val start = seg.bit.atMillis - seg.bit.inMs + seg.inMs
        return liveAt(input, seg, start + if (seg.still != null) 0 else localMs * seg.sourceMs / durMs.coerceAtLeast(1))
    }

    /**
     * The redline light over clip [seg] (segment [i], shown for [durMs]) at [localMs]: from the
     * rider's tags where there are some, else from the engine sound. 0 when off.
     */
    fun redline(input: RenderInput, plan: StudioPlan, i: Int, seg: ClipSegment, localMs: Long, durMs: Long): Float {
        val start = plan.startOf(i)
        val tags = plan.redlines.filter { it.endMs > start && it.startMs < start + durMs }
        val level = { t: Long ->
            tags.firstNotNullOfOrNull { Revs.tagLevel(it, start + t) }
                ?: if (seg.still != null) null else input.revAt(seg.bit.momentId, seg.inMs + t * seg.sourceMs / durMs.coerceAtLeast(1))
        }
        return Revs.pulse(level, localMs)
    }

    /** How hard the engine revs (0..1) over clip [seg] at [localMs], from a tag or the engine sound; null where unknown. */
    fun revLevel(input: RenderInput, plan: StudioPlan, i: Int, seg: ClipSegment, localMs: Long, durMs: Long): Float? {
        val start = plan.startOf(i)
        return plan.redlines.firstNotNullOfOrNull { Revs.tagLevel(it, start + localMs) }
            ?: if (seg.still != null) null else input.revAt(seg.bit.momentId, seg.inMs + localMs * seg.sourceMs / durMs.coerceAtLeast(1))
    }

    /** The voice-over's captions over segment [i] (shown for [durMs]), timed from its start. */
    fun voiceLines(input: RenderInput, plan: StudioPlan, i: Int, durMs: Long): List<CaptionLine> {
        val start = plan.startOf(i)
        return input.voiceLines.filter { it.endMs > start && it.startMs < start + durMs }.map { it.copy(startMs = it.startMs - start, endMs = it.endMs - start) }
    }

    /** Draws a video on top's row: (canvas, Reel time, row id). */
    fun interface Layers { fun draw(c: Canvas, global: Long, row: String) }

    /**
     * What goes behind the rider at [global] (Reel time): the rows below the Cutout row, back to
     * front ([Stack.behind]).
     */
    fun drawBehind(c: Canvas, art: StudioArt, plan: StudioPlan, global: Long, input: RenderInput? = null, live: Live? = null, layers: Layers? = null) {
        val behind = Stack.behind(plan)
        val (i, local) = TimelineEdits.at(plan, global)
        drawRows(c, art, plan, i, local, plan.segments.getOrNull(i)?.durMs ?: 0L, input, live, layers) { it.id in behind }
    }

    /** True when anything shows behind the rider from [fromMs] to [toMs] (Reel time). */
    fun anyBehind(plan: StudioPlan, o: StudioOptions, fromMs: Long, toMs: Long): Boolean {
        val behind = Stack.behind(plan)
        return behind.any { id ->
            val r = plan.rows.first { it.id == id }
            when (r.kind) {
                RowKind.LIVE -> !o.liveHidden && (o.live != null || o.speedBadge)
                else -> Stack.items(plan, id).any { it.endMs > fromMs && it.startMs < toMs }
            }
        }
    }

    /**
     * The stack's rows that pass [which], back to front, over segment [i] at [localMs]: text,
     * overlays, videos on top ([layers]) and the live numbers, each row over the ones below it.
     */
    fun drawRows(c: Canvas, art: StudioArt, plan: StudioPlan, i: Int, localMs: Long, durMs: Long, input: RenderInput?, live: Live?, layers: Layers?, which: (StackRow) -> Boolean) {
        val global = plan.startOf(i) + localMs
        for (r in plan.rows.asReversed()) {
            if (!which(r)) continue
            when (r.kind) {
                RowKind.TEXT -> plan.texts.forEach { t -> if (t.row == r.id && global in t.startMs until t.endMs) art.drawTextItem(c, plan.vibe, ItemPoints.text(t, global - t.startMs), global - t.startMs, t.endMs - t.startMs) }
                RowKind.OVERLAYS -> if (input != null && live != null) stickers(c, art, plan, global, input, live) { it.row == r.id }
                RowKind.LAYERS -> layers?.draw(c, global, r.id)
                RowKind.LIVE -> if (input != null && live != null) liveRow(c, art, plan, i, localMs, durMs, input, live)
                RowKind.CUTOUT -> {}
            }
        }
    }

    /** The Live row: the Share page's live design and the speed badge (or the dash). */
    private fun liveRow(c: Canvas, art: StudioArt, plan: StudioPlan, i: Int, localMs: Long, durMs: Long, input: RenderInput, live: Live) {
        val seg = plan.segments.getOrNull(i) as? ClipSegment ?: return
        val o = input.options
        if (o.liveHidden || seg.tail) return
        liveDesign(c, art, plan, seg, localMs, durMs, input)
        val global = plan.startOf(i) + localMs
        // The speed shows once: not here while a speed sticker shows it.
        val sticker = plan.stickers.any { it.kind == StickerKind.SPEED && global in it.startMs until it.endMs }
        if (!o.speedBadge || sticker || live.kmh < 0) return
        val beatMs = o.bpm?.takeIf { it in 50..200 }?.let { 60_000L / it }
        val f = Cuts.frameAt(plan, i, localMs, durMs, beatMs)
        val rev = if (o.speedDash) revLevel(input, plan, i, seg, localMs, durMs) else null
        art.drawSpeed(c, f, live.kmh, live.clock, rev, o.speedDash)
    }

    /**
     * Draws the frame on [c] (sized as [art]): the clip's own graphics, the title, the stack's rows
     * back to front, then the captions in front of everything. [voLines] are the voice-over's
     * captions timed from the segment's start; [layers] draws videos on top drawn frame by frame.
     */
    fun draw(
        c: Canvas,
        art: StudioArt,
        plan: StudioPlan,
        i: Int,
        localMs: Long,
        durMs: Long,
        input: RenderInput,
        live: Live,
        voLines: List<CaptionLine> = emptyList(),
        layers: Layers? = null,
        /** A cutout plays here: the rows behind the rider are drawn elsewhere ([drawBehind]). */
        skipBehind: Boolean = false,
        /** Only these parts (the editor's preview draws videos on top between them). */
        parts: Parts = Parts.ALL,
    ) {
        val seg = plan.segments.getOrNull(i) ?: return
        val o = input.options
        val beatMs = o.bpm?.takeIf { it in 50..200 }?.let { 60_000L / it }
        val f = Cuts.frameAt(plan, i, localMs, durMs, beatMs)
        val global = plan.startOf(i) + localMs
        if (parts.base) {
            when (seg) {
                is ClipSegment -> {
                    val opener = input.opener.takeIf { seg.hook && !seg.tail }
                    val red = if (o.redlineLight) redline(input, plan, i, seg, localMs, durMs) else 0f
                    art.drawClip(c, f, emptyList(), -1, live.clock, false, opener, plan.captionLook, red, null, false)
                    // Not under the title over the ride: the two would overlap.
                    if (global >= plan.titleOverMs) seg.text?.let { t -> art.drawSectionText(c, plan.vibe, t, localMs) }
                }
                is TitleSegment -> art.drawTitle(c, f, Cards.title(input.card, o.cardSet, plan.segments.any { it is StatsSegment }), Cards.back(o), o.cards.vibe, o.cardSet)
                is StatsSegment -> art.drawStats(c, f, Cards.end(input.card, o.cardSet), o.map, o.watermark, o.cards.vibe, o.cardSet)
            }
            // A title over the ride: on the first clip, from the very start, for its length.
            if (global < plan.titleOverMs && seg is ClipSegment) {
                art.drawTitle(c, f.copy(localMs = global, durMs = plan.titleOverMs, hasPrev = false, hasNext = false), Cards.title(input.card, o.cardSet, plan.segments.any { it is StatsSegment }), TitleBack.RIDE, o.cards.vibe, o.cardSet)
            }
        }
        if (parts.rows != null) {
            val behind = if (skipBehind) Stack.behind(plan) else emptySet()
            drawRows(c, art, plan, i, localMs, durMs, input, live, layers) { it.id !in behind && parts.rows.invoke(it) }
        }
        // The captions: in front of everything.
        if (parts.captions && seg is ClipSegment && !seg.tail && o.captions) {
            art.drawCaptions(c, f, (seg.lines + voLines).sortedBy { it.startMs }, plan.captionLook)
        }
    }

    /** Which parts [draw] draws: the clip's own graphics, which rows (null = none), the captions. */
    class Parts(val base: Boolean, val rows: ((StackRow) -> Boolean)?, val captions: Boolean) {
        companion object {
            val ALL = Parts(true, { true }, true)
        }
    }

    /** The Share page's live design on clip [seg], with the ride's numbers at this frame. */
    private fun liveDesign(c: Canvas, art: StudioArt, plan: StudioPlan, seg: ClipSegment, localMs: Long, durMs: Long, input: RenderInput) {
        val layout = input.options.live ?: return
        if (input.options.liveHidden) return
        if (seg.tail) return
        val wall = seg.bit.atMillis - seg.bit.inMs + seg.inMs + if (seg.still != null) 0 else localMs * seg.sourceMs / durMs.coerceAtLeast(1)
        // A clip from another ride has none of this ride's numbers.
        val ov = input.momentAt(seg.bit.momentId, wall)?.let { if (seg.bit.fromRide != null) it.copy(point = null, eventTypes = emptySet()) else it }
        if (ov != null) art.share.live(c, art.w, art.h, ov, input.options.liveFields, layout)
    }

    private fun stickers(c: Canvas, art: StudioArt, plan: StudioPlan, global: Long, input: RenderInput, live: Live, only: (StickerItem) -> Boolean = { true }) {
        plan.stickers.forEach { st ->
            if (global !in st.startMs until st.endMs || !only(st)) return@forEach
            val now = ItemPoints.sticker(st, global - st.startMs)
            if (st.kind == StickerKind.CARD) input.shareCard?.let { d -> art.share.drawCard(c, art.w, art.h, now, d, global - st.startMs) }
            else art.drawSticker(c, now, global - st.startMs, live.kmh, live.lean, plan.vibe)
        }
    }
}
