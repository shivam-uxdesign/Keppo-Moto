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

    /**
     * Draws the frame on [c] (sized as [art]). [voLines] are the voice-over's captions timed from
     * the segment's start; [layers] draws layers (made frame by frame) under the text, by Reel time.
     */
    /**
     * What goes behind the rider at [global] (Reel time), in the made video's order: videos on top,
     * the live numbers, text, then overlays, as the cutout's row puts them ([Cutouts.behind]).
     */
    fun drawBehind(c: Canvas, art: StudioArt, plan: StudioPlan, global: Long, input: RenderInput? = null, live: Live? = null, layers: ((Canvas, Long) -> Unit)? = null) {
        if (Cutouts.behind(plan, CutRow.LAYERS)) layers?.invoke(c, global)
        val i = TimelineEdits.at(plan, global).first
        val seg = plan.segments.getOrNull(i)
        if (input != null && seg is ClipSegment && Cutouts.behind(plan, CutRow.OVERLAYS)) liveDesign(c, art, plan, seg, global - plan.startOf(i), seg.durMs, input)
        val allText = Cutouts.behind(plan, CutRow.TEXT)
        plan.texts.forEach { t -> if ((t.behind || allText) && global in t.startMs until t.endMs) art.drawTextItem(c, plan.vibe, t, global - t.startMs, t.endMs - t.startMs) }
        if (input != null && live != null && Cutouts.behind(plan, CutRow.OVERLAYS)) stickers(c, art, plan, global, input, live)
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

    private fun stickers(c: Canvas, art: StudioArt, plan: StudioPlan, global: Long, input: RenderInput, live: Live) {
        plan.stickers.forEach { st ->
            if (global !in st.startMs until st.endMs) return@forEach
            if (st.kind == StickerKind.CARD) input.shareCard?.let { d -> art.share.drawCard(c, art.w, art.h, st, d, global - st.startMs) }
            else art.drawSticker(c, st, global - st.startMs, live.kmh, live.lean, plan.vibe)
        }
    }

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
        layers: ((Canvas, Long) -> Unit)? = null,
        /** A cutout plays here: what goes behind the rider is drawn elsewhere ([drawBehind]). */
        skipBehind: Boolean = false,
    ) {
        val seg = plan.segments.getOrNull(i) ?: return
        val o = input.options
        val beatMs = o.bpm?.takeIf { it in 50..200 }?.let { 60_000L / it }
        val f = Cuts.frameAt(plan, i, localMs, durMs, beatMs)
        val global = plan.startOf(i) + localMs
        when (seg) {
            is ClipSegment -> {
                val lines = if (seg.tail) emptyList() else (seg.lines + voLines).sortedBy { it.startMs }
                // The speed shows once: not in the corner while a speed sticker shows it.
                val sticker = plan.stickers.any { it.kind == StickerKind.SPEED && global in it.startMs until it.endMs }
                val opener = input.opener.takeIf { seg.hook && !seg.tail }
                val badge = o.speedBadge && !o.liveHidden
                val red = if (o.redlineLight) redline(input, plan, i, seg, localMs, durMs) else 0f
                val rev = if (badge && o.speedDash) revLevel(input, plan, i, seg, localMs, durMs) else null
                art.drawClip(c, f, lines, if (badge && !sticker) live.kmh else -1, live.clock, o.captions, opener, plan.captionLook, red, rev, o.speedDash)
                seg.text?.let { t -> art.drawSectionText(c, plan.vibe, t, localMs) }
                // The Share page's live design, with the ride's numbers at this frame.
                if (!(skipBehind && Cutouts.behind(plan, CutRow.OVERLAYS))) liveDesign(c, art, plan, seg, localMs, durMs, input)
            }
            is TitleSegment -> art.drawTitle(c, f, Cards.title(input.card, o.cardSet, plan.segments.any { it is StatsSegment }), Cards.back(o), o.cards.vibe, o.cardSet)
            is StatsSegment -> art.drawStats(c, f, Cards.end(input.card, o.cardSet), o.map, o.watermark, o.cards.vibe, o.cardSet)
        }
        // A title over the ride: on the first clip, from the very start, for its length.
        if (global < plan.titleOverMs && seg is ClipSegment) {
            art.drawTitle(c, f.copy(localMs = global, durMs = plan.titleOverMs, hasPrev = false, hasNext = false), Cards.title(input.card, o.cardSet, plan.segments.any { it is StatsSegment }), TitleBack.RIDE, o.cards.vibe, o.cardSet)
        }
        if (!(skipBehind && Cutouts.behind(plan, CutRow.LAYERS))) layers?.invoke(c, global)
        // Text and stickers the rider placed on the timeline, in Reel time.
        val textBehind = skipBehind && Cutouts.behind(plan, CutRow.TEXT)
        plan.texts.forEach { t -> if (global in t.startMs until t.endMs && !(skipBehind && t.behind) && !textBehind) art.drawTextItem(c, plan.vibe, t, global - t.startMs, t.endMs - t.startMs) }
        if (!(skipBehind && Cutouts.behind(plan, CutRow.OVERLAYS))) stickers(c, art, plan, global, input, live)
    }
}
