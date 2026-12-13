package com.ridetrack.app.studio

/** How the speed shows on a Reel: not at all, a clean badge, a gauge sticker or the bike's dash. Never two. */
enum class SpeedShow(val label: String) { OFF("Off"), BADGE("Badge"), GAUGE("Gauge"), DASH("Dash") }

/** How the title and stats cards look, drawn in that look's type and layout, in the style's colour. */
enum class CardLook(val label: String, val vibe: Vibe) {
    CLEAN("Clean", Vibe.VLOG),
    BOLD("Bold", Vibe.HYPE),
    DASH("Dash", Vibe.SPEEDTRAP),
    PRINTED("Printed", Vibe.EDITORIAL),
    FILM("Film", Vibe.FILM),
    ;

    companion object {
        /** The card look a style drew before cards were overlays (Clean where it has none of its own). */
        fun of(v: Vibe): CardLook = entries.firstOrNull { it.vibe == v } ?: CLEAN
    }
}

/**
 * What's on the video, the rider's and not the style's: the speed (off, badge or gauge), the lean,
 * the title card at the start, the stats card at the end, the map on them, and the Keppo Moto mark.
 * Each Reel has its own; new Reels start from the rider's default. Pure, unit-tested.
 */
object Overlays {
    data class Set(
        val speed: SpeedShow,
        val lean: Boolean,
        val redline: Boolean,
        val cards: CardLook,
        val title: Boolean,
        val stats: Boolean,
        val map: Boolean,
        val mark: Boolean,
    )

    fun of(plan: StudioPlan, o: StudioOptions): Set = Set(
        speed = when {
            plan.stickers.any { it.kind == StickerKind.SPEED } -> SpeedShow.GAUGE
            o.speedBadge && o.speedDash -> SpeedShow.DASH
            o.speedBadge -> SpeedShow.BADGE
            else -> SpeedShow.OFF
        },
        lean = plan.stickers.any { it.kind == StickerKind.LEAN },
        redline = o.redlineLight,
        cards = o.cards,
        title = plan.titleOverMs > 0 || plan.segments.any { it is TitleSegment },
        stats = plan.segments.any { it is StatsSegment },
        map = o.map,
        mark = o.watermark,
    )

    /** [plan] and [o] with the speed shown as [show]: one form only (a gauge hides the badge). */
    fun speed(plan: StudioPlan, o: StudioOptions, show: SpeedShow, newId: () -> String): Pair<StudioPlan, StudioOptions> {
        val bare = plan.copy(stickers = plan.stickers.filter { it.kind != StickerKind.SPEED })
        return when (show) {
            SpeedShow.OFF -> bare to o.copy(speedBadge = false)
            SpeedShow.BADGE -> bare to o.copy(speedBadge = true, speedDash = false)
            SpeedShow.DASH -> bare to o.copy(speedBadge = true, speedDash = true)
            SpeedShow.GAUGE -> (if (plan.stickers.any { it.kind == StickerKind.SPEED }) plan else TextTools.addSticker(bare, StickerKind.SPEED, 0, newId())) to o.copy(speedBadge = false)
        }
    }

    /** The lean sticker on (for the whole Reel) or off. */
    fun lean(plan: StudioPlan, on: Boolean, newId: () -> String): StudioPlan = when {
        !on -> plan.copy(stickers = plan.stickers.filter { it.kind != StickerKind.LEAN })
        plan.stickers.any { it.kind == StickerKind.LEAN } -> plan
        else -> TextTools.addSticker(plan, StickerKind.LEAN, 0, newId())
    }

    /** The title card (the route, before the first clip) on or off. */
    fun title(plan: StudioPlan, on: Boolean): StudioPlan {
        val has = plan.titleOverMs > 0 || plan.segments.any { it is TitleSegment }
        if (on == has) return plan
        if (!on && plan.titleOverMs > 0) return plan.copy(titleOverMs = 0)
        val segs = if (on) listOf(TitleSegment(StudioPlanner.INTRO_MS)) + plan.segments else plan.segments.filter { it !is TitleSegment }
        return TimelineEdits.normalize(plan.copy(segments = segs))
    }

    /** The stats card (before the loop back to the start, if there is one) on or off. */
    fun stats(plan: StudioPlan, on: Boolean): StudioPlan {
        val has = plan.segments.any { it is StatsSegment }
        if (on == has) return plan
        if (!on) return TimelineEdits.normalize(plan.copy(segments = plan.segments.filter { it !is StatsSegment }))
        val segs = plan.segments.toMutableList()
        val tail = segs.indexOfFirst { it is ClipSegment && it.tail }
        segs.add(if (tail >= 0) tail else segs.size, StatsSegment(StudioPlanner.OUTRO_MS))
        return TimelineEdits.normalize(plan.copy(segments = segs))
    }

    /** [s] onto a Reel: its plan and options. */
    fun apply(plan: StudioPlan, o: StudioOptions, s: Set, newId: () -> String): Pair<StudioPlan, StudioOptions> {
        val (p, oo) = speed(plan, o, s.speed, newId)
        val withRest = stats(title(lean(p, s.lean, newId), s.title), s.stats)
        val newO = oo.copy(map = s.map, watermark = s.mark, intro = s.title, outro = s.stats, redlineLight = s.redline, cards = s.cards)
        return Cards.settle(withRest, Cards.back(newO)) to oo.copy(map = s.map, watermark = s.mark, intro = s.title, outro = s.stats, redlineLight = s.redline, cards = s.cards)
    }

    /**
     * What a style suggests putting on the video (never added by itself): Speedtrap suggests the
     * dash speed and the redline light. Null when the style has no suggestion or it's already on.
     */
    fun suggestion(v: Vibe, s: Set): Suggestion? = when {
        v == Vibe.SPEEDTRAP && !(s.speed == SpeedShow.DASH && s.redline) ->
            Suggestion("Dash speed + redline light?", s.copy(speed = SpeedShow.DASH, redline = true))
        else -> null
    }

    data class Suggestion(val label: String, val set: Set)

    // ---- the Share page's designs -----------------------------------------------------------

    /** The live design on every clip (null = none). One speed only: a live design turns the speed badge off. */
    fun live(o: StudioOptions, layout: com.ridetrack.app.share.MomentLayout?): StudioOptions =
        o.copy(live = layout, speedBadge = if (layout != null) false else o.speedBadge)

    /** A live design's detail on or off (at least one stays on). */
    fun liveField(o: StudioOptions, f: com.ridetrack.app.share.MomentField): StudioOptions {
        val now = o.liveFields
        val want = if (f in now) now - f else now + f
        return if (want.isEmpty()) o else o.copy(liveFields = want)
    }

    /** Ride card [style] from [atMs] for 3 s (shorter at the end). */
    fun addCard(plan: StudioPlan, style: com.ridetrack.app.share.ShareStyle, atMs: Long, id: String): StudioPlan =
        TextTools.addSticker(plan, StickerKind.CARD, atMs, id, style.name)

    /** Ride card [id] in [style] instead. */
    fun cardStyle(plan: StudioPlan, id: String, style: com.ridetrack.app.share.ShareStyle): StudioPlan =
        plan.copy(stickers = plan.stickers.map { if (it.id == id && it.kind == StickerKind.CARD) it.copy(text = style.name) else it })

    /**
     * Ride card [style] at the end: over the stats card where there is one (it covers it), else
     * the last 3 s before the loop back to the start.
     */
    fun endCard(plan: StudioPlan, style: com.ridetrack.app.share.ShareStyle, id: String): StudioPlan {
        if (plan.totalMs <= 0) return plan
        val starts = TimelineEdits.starts(plan)
        val stats = plan.segments.indexOfFirst { it is StatsSegment }
        val tail = plan.segments.indexOfFirst { it is ClipSegment && it.tail }
        val (from, to) = when {
            stats >= 0 -> starts[stats] to starts[stats] + plan.segments[stats].durMs
            tail >= 0 -> (starts[tail] - END_CARD_MS).coerceAtLeast(0) to starts[tail]
            else -> (plan.totalMs - END_CARD_MS).coerceAtLeast(0) to plan.totalMs
        }
        if (to - from < 500) return plan
        return plan.copy(stickers = plan.stickers + StickerItem(id, StickerKind.CARD, from, to, text = style.name))
    }

    /** The ride card at the end of [plan] (ending in its last ~0.5 s before the loop), for "Use for new Reels". */
    fun endCardOf(plan: StudioPlan): com.ridetrack.app.share.ShareStyle? {
        val tail = plan.segments.indexOfFirst { it is ClipSegment && it.tail }
        val end = if (tail >= 0) TimelineEdits.starts(plan)[tail] else plan.totalMs
        return plan.stickers.lastOrNull { it.kind == StickerKind.CARD && !it.hidden && it.endMs >= end - 500 }?.let { ShareOnReel.styleOf(it) }
    }

    const val END_CARD_MS = 3_000L

    /** What new Reels start with, in words: the default [o] plus the default gauge and lean. */
    fun summary(o: StudioOptions, gauge: Boolean, lean: Boolean): String {
        val speed = when {
            gauge -> "speed gauge"
            o.speedBadge && o.speedDash -> "dash speed"
            o.speedBadge -> "speed badge"
            else -> null
        }
        val cards = listOfNotNull("title".takeIf { o.intro }, "stats".takeIf { o.outro }).joinToString(" and ").takeIf { it.isNotEmpty() }
            ?.let { "$it card${if (o.intro && o.outro) "s" else ""} (${o.cards.label.lowercase()}${if (o.map) ", with the map" else ""})" }
        val parts = listOfNotNull(speed, "lean".takeIf { lean }, "redline light".takeIf { o.redlineLight }, cards, "Keppo mark".takeIf { o.watermark })
        return if (parts.isEmpty()) "Nothing on the video" else parts.joinToString(", ").replaceFirstChar { it.uppercase() }
    }
}
