package com.ridetrack.app.search

import com.ridetrack.app.moments.MomentKeyword
import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.studio.ClipSearch
import com.ridetrack.telemetry.model.RideEventType
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** What a result is. */
enum class Found(val label: String) { RIDE("Rides"), MOMENT("Moments"), SAID("What you said"), REEL("Reels") }

/** A ride as search sees it. */
data class RideDoc(
    val id: String,
    val name: String,
    val startMillis: Long,
    val distanceM: Double,
    val bikeId: String?,
    val bikeName: String?,
    /** The ride's notes (what the rider said, in short). */
    val notes: List<String> = emptyList(),
)

/** A moment (clip or photo) as search sees it. */
data class MomentDoc(
    val id: String,
    val rideId: String,
    val rideName: String,
    val clip: Boolean,
    val types: Set<RideEventType>,
    val atMillis: Long,
    /** When its video starts: what was said is timed from here. */
    val videoStartMillis: Long,
    val lines: List<CaptionLine> = emptyList(),
    /** What Gemini saw in it, and tags the phone worked out ("downshift"). */
    val seen: List<String> = emptyList(),
    val keywords: List<MomentKeyword> = emptyList(),
    val topKmh: Double? = null,
    /** The deepest lean in it (degrees, either side); null when unknown. */
    val leanDeg: Double? = null,
    val bikeId: String? = null,
)

/** A Reel as search sees it. */
data class ReelDoc(
    val id: String,
    val rideId: String?,
    val title: String,
    val caption: String,
    val hook: String,
    val series: String,
    /** Who made it ("Studio", "You asked", "Plan"…) and whether it's posted. */
    val madeBy: String,
    val posted: Boolean,
    val createdAt: Long,
    val bikeId: String? = null,
)

/** The chips: what kind, which bike, which month, how far. Null = any. */
data class Filters(val found: Found? = null, val bikeId: String? = null, val month: YearMonth? = null, val minKm: Int? = null)

/** One result: what it is, its title, why it matched, and where to open it ([offsetMs] into the clip). */
data class SearchResult(
    val found: Found,
    val id: String,
    val rideId: String?,
    val title: String,
    val why: String,
    val atMillis: Long,
    val offsetMs: Long? = null,
    val score: Int = 0,
)

/**
 * What the rider typed, read on the phone: words to find, and the bits that are filters —
 * "lean 30" (30° or more), "over 80" / "80 km/h" (that fast or faster), "50 km" (rides that far),
 * "today", "yesterday", "this week", "last week", a month ("October"), a weekday ("Sunday"),
 * "2 Nov", and a time of day ("night", "morning", "evening", "afternoon").
 */
data class Query(
    val words: String,
    val minLean: Double? = null,
    val minKmh: Double? = null,
    val minKm: Double? = null,
    val fromMillis: Long? = null,
    val toMillis: Long? = null,
    val timeOfDay: ClosedRange<LocalTime>? = null,
    /** "night" wraps past midnight. */
    val night: Boolean = false,
) {
    val empty: Boolean get() = words.isBlank() && minLean == null && minKmh == null && minKm == null && fromMillis == null && timeOfDay == null && !night
}

/** Rides, moments, what was said and Reels, found by words and filters. Pure, unit-tested. */
object SearchEngine {
    private val MONTHS = Month.entries.associateBy { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase() } +
        Month.entries.associateBy { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase() } + mapOf("sept" to Month.SEPTEMBER)
    private val DAYS = DayOfWeek.entries.associateBy { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase() }

    /** Words that mean an event type, so "braking" finds hard braking (also in the haystack). */
    private val TYPE_WORDS = mapOf(
        RideEventType.HARD_BRAKE to "hard brake braking brakes",
        RideEventType.STRONG_ACCELERATION to "hard acceleration accelerate accel",
        RideEventType.SIGNIFICANT_LEAN to "deep lean leaning corner",
        RideEventType.VOICE to "talking voice spoke said",
        RideEventType.ENGINE_REV to "engine revs rev exhaust pop",
    )

    fun parse(text: String, now: Long, zone: ZoneId = ZoneId.systemDefault()): Query {
        var rest = " " + text.lowercase(Locale.US).replace('°', ' ').replace(Regex("\\s+"), " ").trim() + " "
        fun take(re: Regex, ok: (MatchResult) -> Boolean = { true }): MatchResult? =
            re.findAll(rest).firstOrNull(ok)?.also { rest = rest.replaceRange(it.range, " ") }
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun day(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        // A month in the future means last year's ("December", asked in March).
        fun yearOf(m: Month) = if (m.value > today.monthValue) today.year - 1 else today.year

        val lean = (take(Regex("(?<= )lean(?:ing)? +(?:of +|over +|above +)?(\\d{1,2})(?= )")) ?: take(Regex("(?<= )(\\d{1,2}) ?deg(?:rees?)?(?= )")))?.groupValues?.get(1)?.toDouble()
        val km = take(Regex("(?<= )(?:over +|above +|more +than +)?(\\d{1,4}) ?km(?! ?/ ?h| ?ph|h)(?= )"))?.groupValues?.get(1)?.toDouble()
        val kmh = (take(Regex("(?<= )(\\d{2,3}) ?(?:km ?/ ?h|kmph|kmh)(?= )"))
            ?: take(Regex("(?<= )(?:over|above|faster +than) +(\\d{2,3})(?= )")))?.groupValues?.get(1)?.toDouble()

        var from: Long? = null
        var to: Long? = null
        fun range(a: LocalDate, b: LocalDate) { from = day(a); to = day(b) }
        val dayMonth = take(Regex("(?<= )(\\d{1,2}) +([a-z]{3,9})(?= )")) { it.groupValues[2] in MONTHS }?.let { it.groupValues[1].toInt() to MONTHS.getValue(it.groupValues[2]) }
            ?: take(Regex("(?<= )([a-z]{3,9}) +(\\d{1,2})(?= )")) { it.groupValues[1] in MONTHS }?.let { it.groupValues[2].toInt() to MONTHS.getValue(it.groupValues[1]) }
        when {
            take(Regex("(?<= )today(?= )")) != null -> range(today, today.plusDays(1))
            take(Regex("(?<= )yesterday(?= )")) != null -> range(today.minusDays(1), today)
            take(Regex("(?<= )this +week(?= )")) != null -> today.with(DayOfWeek.MONDAY).let { range(it, it.plusWeeks(1)) }
            take(Regex("(?<= )last +week(?= )")) != null -> today.with(DayOfWeek.MONDAY).minusWeeks(1).let { range(it, it.plusWeeks(1)) }
            dayMonth != null -> runCatching { LocalDate.of(yearOf(dayMonth.second), dayMonth.second, dayMonth.first) }.getOrNull()?.let { range(it, it.plusDays(1)) }
            else -> {
                val month = take(Regex("(?<= )([a-z]{3,9})(?= )")) { it.groupValues[1] in MONTHS }?.let { MONTHS.getValue(it.groupValues[1]) }
                val weekday = take(Regex("(?<= )(?:last +)?([a-z]{6,9})(?= )")) { it.groupValues[1] in DAYS }?.let { DAYS.getValue(it.groupValues[1]) }
                when {
                    month != null -> LocalDate.of(yearOf(month), month, 1).let { range(it, it.plusMonths(1)) }
                    weekday != null -> {
                        var d = today
                        while (d.dayOfWeek != weekday) d = d.minusDays(1)
                        range(d, d.plusDays(1))
                    }
                }
            }
        }
        var tod: ClosedRange<LocalTime>? = null
        var night = false
        when {
            take(Regex("(?<= )night(?:s)?(?= )")) != null -> night = true
            take(Regex("(?<= )mornings?(?= )")) != null -> tod = LocalTime.of(5, 0)..LocalTime.of(12, 0)
            take(Regex("(?<= )afternoons?(?= )")) != null -> tod = LocalTime.of(12, 0)..LocalTime.of(17, 0)
            take(Regex("(?<= )evenings?(?= )")) != null -> tod = LocalTime.of(17, 0)..LocalTime.of(21, 0)
        }
        // "rides" and the like say what to look for, not words to find.
        val words = rest.split(' ').filter { it.isNotBlank() && it !in setOf("ride", "rides", "my", "the", "in", "on", "of", "a", "an", "with", "when", "i") }.joinToString(" ")
        return Query(words, lean, kmh, km, from, to, tod, night)
    }

    private fun timeOk(q: Query, millis: Long, zone: ZoneId): Boolean {
        if (q.fromMillis != null && millis < q.fromMillis) return false
        if (q.toMillis != null && millis >= q.toMillis) return false
        if (q.timeOfDay == null && !q.night) return true
        val t = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
        return if (q.night) t >= LocalTime.of(21, 0) || t < LocalTime.of(5, 0) else t in q.timeOfDay!!
    }

    private fun monthOk(f: Filters, millis: Long, zone: ZoneId) =
        f.month == null || YearMonth.from(Instant.ofEpochMilli(millis).atZone(zone)) == f.month

    /** How well [text] matches: 2 per word found whole, 1 per word that starts one; 0 if any is missing. */
    private fun score(words: String, text: String): Int {
        val q = ClipSearch.words(words)
        if (q.isEmpty()) return 1
        val t = ClipSearch.words(text)
        var s = 0
        for (w in q) {
            s += when {
                t.contains(w) -> 2
                t.any { it.startsWith(w) } -> 1
                else -> return 0
            }
        }
        return s
    }

    private fun km(m: Double) = String.format(Locale.US, "%.0f km", m / 1000)

    private fun date(millis: Long, zone: ZoneId) = Instant.ofEpochMilli(millis).atZone(zone).let { z ->
        "${z.dayOfMonth} ${z.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
    }

    fun run(
        q: Query,
        f: Filters,
        rides: List<RideDoc>,
        moments: List<MomentDoc>,
        reels: List<ReelDoc>,
        zone: ZoneId = ZoneId.systemDefault(),
        limit: Int = 200,
    ): List<SearchResult> {
        val noFilters = f.bikeId == null && f.month == null && f.minKm == null
        if (q.empty && noFilters) return emptyList()
        val out = ArrayList<SearchResult>()
        val rideById = rides.associateBy { it.id }
        fun rideOk(id: String?): Boolean {
            if (f.minKm == null) return true
            val r = id?.let { rideById[it] } ?: return false
            return r.distanceM / 1000 >= f.minKm
        }
        val want = { k: Found -> f.found == null || f.found == k }

        if (want(Found.RIDE) && q.minLean == null && q.minKmh == null) rides.forEach { r ->
            if (f.bikeId != null && r.bikeId != f.bikeId) return@forEach
            if (!monthOk(f, r.startMillis, zone) || !timeOk(q, r.startMillis, zone)) return@forEach
            if (f.minKm != null && r.distanceM / 1000 < f.minKm) return@forEach
            if (q.minKm != null && r.distanceM / 1000 < q.minKm) return@forEach
            val text = listOfNotNull(r.name, r.bikeName).joinToString(" ")
            val inName = score(q.words, text)
            val note = if (inName == 0 && q.words.isNotBlank()) r.notes.firstOrNull { score(q.words, it) > 0 } else null
            if (inName == 0 && note == null) return@forEach
            val why = listOfNotNull(date(r.startMillis, zone), km(r.distanceM), r.bikeName, note?.let { "said “$it”" }).joinToString(" · ")
            out += SearchResult(Found.RIDE, r.id, r.id, r.name, why, r.startMillis, score = (if (note != null) 1 else inName) + 1)
        }

        if (q.minKm == null) moments.forEach { m ->
            if (f.bikeId != null && m.bikeId != f.bikeId) return@forEach
            if (!rideOk(m.rideId) || !monthOk(f, m.atMillis, zone) || !timeOk(q, m.atMillis, zone)) return@forEach
            if (q.minLean != null && (m.leanDeg == null || abs(m.leanDeg) < q.minLean)) return@forEach
            if (q.minKmh != null && (m.topKmh == null || m.topKmh < q.minKmh)) return@forEach
            // What happened, what was seen and the keywords.
            if (want(Found.MOMENT)) {
                val kw = m.keywords.filter { !it.removed }.map { it.text }
                val text = (listOf(m.rideName) + m.types.mapNotNull { TYPE_WORDS[it] } + m.seen + kw).joinToString(" ")
                val s = score(q.words, text)
                if (s > 0 || q.words.isBlank()) {
                    val what = (kw.take(2) + m.seen.filter { q.words.isNotBlank() && score(q.words, it) > 0 }.take(2)).distinct()
                    val why = listOfNotNull(
                        what.joinToString(", ").ifEmpty { null },
                        q.minLean?.let { m.leanDeg?.let { l -> "lean ${abs(l).toInt()}°" } },
                        q.minKmh?.let { m.topKmh?.let { k -> "${k.toInt()} km/h" } },
                        date(m.atMillis, zone),
                    ).joinToString(" · ")
                    out += SearchResult(Found.MOMENT, m.id, m.rideId, m.rideName, why, m.atMillis, score = s)
                }
            }
            // What was said: each line that matches, opened at its second.
            if (want(Found.SAID) && q.words.isNotBlank()) m.lines.forEach { l ->
                val s = score(q.words, l.text)
                if (s > 0) out += SearchResult(Found.SAID, m.id, m.rideId, "“${l.text.trim()}”", "${m.rideName} · ${date(m.videoStartMillis + l.startMs, zone)}", m.videoStartMillis + l.startMs, l.startMs, s + 1)
            }
        }

        if (want(Found.REEL) && q.minLean == null && q.minKmh == null && q.minKm == null) reels.forEach { r ->
            if (f.bikeId != null && r.bikeId != f.bikeId) return@forEach
            if (!rideOk(r.rideId) || !monthOk(f, r.createdAt, zone) || !timeOk(q, r.createdAt, zone)) return@forEach
            val text = listOf(r.title, r.caption, r.hook, r.series, r.madeBy, if (r.posted) "posted" else "draft").joinToString(" ")
            val s = score(q.words, text)
            if (s == 0) return@forEach
            out += SearchResult(Found.REEL, r.id, r.rideId, r.title.ifBlank { "Untitled" }, listOf(r.madeBy, if (r.posted) "Posted" else "Not posted", date(r.createdAt, zone)).joinToString(" · "), r.createdAt, score = s)
        }
        return out.sortedWith(compareByDescending<SearchResult> { it.score }.thenByDescending { it.atMillis }).take(limit)
    }

    /** How many of each kind, for the chips. */
    fun counts(all: List<SearchResult>): Map<Found, Int> = all.groupingBy { it.found }.eachCount()
}
