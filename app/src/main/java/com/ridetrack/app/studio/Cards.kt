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
    fun titleLength(plan: StudioPlan, ms: Long): StudioPlan =
        plan.copy(segments = plan.segments.map { if (it is TitleSegment) TitleSegment(ms.coerceIn(MIN_MS, MAX_MS)) else it })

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
