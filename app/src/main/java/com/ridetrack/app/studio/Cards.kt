package com.ridetrack.app.studio

import org.json.JSONArray
import org.json.JSONObject

/** A fact a card can show. */
enum class CardFact(val label: String) { DAY("Day"), DISTANCE("Distance"), TIME("Time"), TOP("Top speed"), MOMENTS("Moments") }

/** Where the title sits. */
enum class CardPos(val label: String, val y: Float) { TOP("Top", 0.26f), MIDDLE("Middle", 0.46f), BOTTOM("Bottom", 0.70f) }

/** How the title comes in. */
enum class CardIn(val label: String) { RISE("Animated"), STILL("Still") }

/** What's behind the title: the ride's footage, the route drawing itself, or plain. */
enum class TitleBack(val label: String) { RIDE("The ride"), MAP("Map"), PLAIN("Plain") }

/**
 * The title and end cards as the rider set them (Title & end card sheet): each on or off on its
 * own (the segments), and what they say and how they look.
 */
data class CardSet(
    /** The title's words; null = the ride's name. */
    val titleText: String? = null,
    /** The small line under the title. A fact the end card shows isn't repeated here. */
    val titleFacts: Set<CardFact> = setOf(CardFact.DAY),
    /** Null: the map when the map is on, else the ride. */
    val back: TitleBack? = null,
    /** Null: where the look puts it (higher over a map). */
    val pos: CardPos? = null,
    val entrance: CardIn = CardIn.RISE,
    /** The numbers on the end card, in this order. */
    val endFacts: List<CardFact> = listOf(CardFact.DISTANCE, CardFact.TOP, CardFact.TIME, CardFact.MOMENTS),
    /** A last line on the end card ("See you on the next one"); null = none. */
    val signOff: String? = null,
    /** The @handle on the end card; null = the brand kit's. */
    val handle: String? = null,
    /** The Keppo mark big enough to read. */
    val bigMark: Boolean = false,
)

/** The cards' words and facts, worked out from the ride's card. Pure, unit-tested. */
object Cards {
    const val MIN_MS = 1_500L
    const val MAX_MS = 4_000L

    fun back(o: StudioOptions): TitleBack = o.cardSet.back ?: if (o.map) TitleBack.MAP else TitleBack.RIDE

    /** The title card's card: its words, and the facts asked for that the end card doesn't show. */
    fun title(card: RideCard, set: CardSet, endOn: Boolean): RideCard {
        if (card.facts.isEmpty()) return card.copy(title = set.titleText?.takeIf { it.isNotBlank() } ?: card.title)
        val shown = set.titleFacts.filter { !(endOn && it in set.endFacts) }
        val line = CardFact.entries.filter { it in shown }.mapNotNull { f -> if (f == CardFact.DAY) card.day else card.facts[f]?.let { (v, u) -> "$v $u" } }
        return card.copy(title = set.titleText?.takeIf { it.isNotBlank() } ?: card.title, subtitle = line.joinToString(" · "))
    }

    /** The end card's card: the numbers asked for, in their order. */
    fun end(card: RideCard, set: CardSet): RideCard {
        if (card.facts.isEmpty()) return card
        return card.copy(stats = set.endFacts.mapNotNull { card.facts[it] })
    }

    /** [plan] with the title [ms] long (1.5–4 s). */
    fun titleLength(plan: StudioPlan, ms: Long): StudioPlan {
        val n = ms.coerceIn(MIN_MS, MAX_MS)
        if (plan.titleOverMs > 0) return plan.copy(titleOverMs = n)
        return plan.copy(segments = plan.segments.map { if (it is TitleSegment) TitleSegment(n) else it })
    }

    /**
     * Where the title goes, for what's behind it. Over the ride, it sits on the first clip (the
     * Reel starts on footage with its sound, no quiet seconds first); over the map or plain, it's
     * a card of its own before the first clip. Everything placed in Reel time moves with the footage.
     */
    fun settle(plan: StudioPlan, back: TitleBack): StudioPlan {
        val own = plan.segments.firstOrNull() as? TitleSegment
        return when {
            back == TitleBack.RIDE && own != null && plan.clips.isNotEmpty() ->
                shift(plan.copy(segments = plan.segments.drop(1), titleOverMs = own.durMs), -own.durMs)
            back != TitleBack.RIDE && plan.titleOverMs > 0 ->
                shift(plan.copy(segments = listOf(TitleSegment(plan.titleOverMs)) + plan.segments, titleOverMs = 0), plan.titleOverMs)
            else -> plan
        }
    }

    /** Everything placed in Reel time moved by [d] ms (never before 0; text only in the old title goes). */
    private fun shift(p: StudioPlan, d: Long): StudioPlan {
        fun at(ms: Long) = (ms + d).coerceAtLeast(0)
        return p.copy(
            texts = p.texts.filter { it.endMs + d > 0 }.map { it.copy(startMs = at(it.startMs), endMs = it.endMs + d) },
            stickers = p.stickers.filter { it.endMs + d > 0 }.map { it.copy(startMs = at(it.startMs), endMs = it.endMs + d) },
            layers = p.layers.map { it.copy(startMs = at(it.startMs)) },
            audio = p.audio.map { it.copy(startMs = at(it.startMs)) },
            markers = p.markers.map { it.copy(atMs = at(it.atMs)) },
            redlines = p.redlines.filter { it.endMs + d > 0 }.map { it.copy(startMs = at(it.startMs), endMs = it.endMs + d) },
            adjusts = p.adjusts.filter { it.endMs + d > 0 }.map { it.copy(startMs = at(it.startMs), endMs = it.endMs + d) },
        )
    }

    fun write(s: CardSet): JSONObject = JSONObject()
        .put("titleText", s.titleText ?: JSONObject.NULL)
        .put("titleFacts", JSONArray(s.titleFacts.map { it.name }))
        .put("back", s.back?.name ?: JSONObject.NULL)
        .put("pos", s.pos?.name ?: JSONObject.NULL).put("entrance", s.entrance.name)
        .put("endFacts", JSONArray(s.endFacts.map { it.name }))
        .put("signOff", s.signOff ?: JSONObject.NULL).put("handle", s.handle ?: JSONObject.NULL)
        .put("bigMark", s.bigMark)

    fun read(o: JSONObject?): CardSet {
        if (o == null) return CardSet()
        fun str(k: String) = if (o.has(k) && !o.isNull(k)) o.optString(k).takeIf { it.isNotEmpty() } else null
        fun facts(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { i -> CardFact.entries.firstOrNull { it.name == a.optString(i) } } }
        val d = CardSet()
        return CardSet(
            titleText = str("titleText"),
            titleFacts = facts("titleFacts")?.toSet() ?: d.titleFacts,
            back = str("back")?.let { n -> TitleBack.entries.firstOrNull { it.name == n } },
            pos = CardPos.entries.firstOrNull { it.name == o.optString("pos") },
            entrance = CardIn.entries.firstOrNull { it.name == o.optString("entrance") } ?: d.entrance,
            endFacts = facts("endFacts")?.distinct() ?: d.endFacts,
            signOff = str("signOff"),
            handle = str("handle"),
            bigMark = o.optBoolean("bigMark"),
        )
    }
}
