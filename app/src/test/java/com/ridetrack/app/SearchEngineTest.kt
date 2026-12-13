package com.ridetrack.app

import com.ridetrack.app.moments.MomentKeyword
import com.ridetrack.app.search.Filters
import com.ridetrack.app.search.Found
import com.ridetrack.app.search.MomentDoc
import com.ridetrack.app.search.ReelDoc
import com.ridetrack.app.search.RideDoc
import com.ridetrack.app.search.SearchEngine
import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.telemetry.model.RideEventType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchEngineTest {
    private val zone = ZoneOffset.UTC
    private fun at(y: Int, m: Int, d: Int, h: Int = 18) = LocalDateTime.of(y, m, d, h, 0).toInstant(zone).toEpochMilli()
    private val now = at(2026, 12, 1, 12)

    @Test
    fun `the query's filters are read and the rest are words to find`() {
        val q = SearchEngine.parse("lean 30 near dwarka", now, zone)
        assertEquals(30.0, q.minLean)
        assertEquals("near dwarka", q.words)
        assertEquals(80.0, SearchEngine.parse("over 80", now, zone).minKmh)
        assertEquals(80.0, SearchEngine.parse("80 km/h", now, zone).minKmh)
        val far = SearchEngine.parse("rides over 50 km", now, zone)
        assertEquals(50.0, far.minKm)
        assertEquals("", far.words)
        val oct = SearchEngine.parse("ride october rain", now, zone)
        assertEquals(at(2026, 10, 1, 0), oct.fromMillis)
        assertEquals(at(2026, 11, 1, 0), oct.toMillis)
        assertEquals("rain", oct.words)
        val y = SearchEngine.parse("yesterday", now, zone)
        assertEquals(at(2026, 11, 30, 0), y.fromMillis)
        assertTrue(SearchEngine.parse("night rides", now, zone).night)
        // A number before a word that isn't a month stays a word to find.
        assertEquals("2 buses", SearchEngine.parse("2 buses", now, zone).words)
        assertNull(SearchEngine.parse("2 buses", now, zone).fromMillis)
    }

    private val rides = listOf(
        RideDoc("r1", "Sector 62 → Dwarka", at(2026, 10, 23), 23_700.0, "b1", "Pulsar", listOf("Bhai, bus ko dekho")),
        RideDoc("r2", "Around Sector 62", at(2026, 11, 28, 22), 1_100.0, "b2", "Duke"),
    )
    private val moments = listOf(
        MomentDoc("m1", "r1", "Sector 62 → Dwarka", true, setOf(RideEventType.VOICE), at(2026, 10, 23), at(2026, 10, 23) - 10_000,
            lines = listOf(CaptionLine(4_000, 6_000, "Bhai, bus ko dekho"))),
        MomentDoc("m2", "r1", "Sector 62 → Dwarka", true, setOf(RideEventType.SIGNIFICANT_LEAN), at(2026, 10, 23, 19), 0,
            keywords = listOf(MomentKeyword("Lean 31° right", MomentKeyword.Kind.RIDE, 31.0, "°")), leanDeg = 31.0, topKmh = 84.0),
        MomentDoc("m3", "r2", "Around Sector 62", true, setOf(RideEventType.HARD_BRAKE), at(2026, 11, 28, 22), 0, seen = listOf("night", "road"), topKmh = 40.0),
    )
    private val reels = listOf(ReelDoc("e1", "r1", "Bus vs me", "Bus ko dekho #motovlog", "", "", "You asked", false, at(2026, 10, 24)))

    private fun find(text: String, f: Filters = Filters()) = SearchEngine.run(SearchEngine.parse(text, now, zone), f, rides, moments, reels, zone)

    @Test
    fun `what was said is found at its second, Hinglish forgiving`() {
        val said = find("bas ko dekho").filter { it.found == Found.SAID }
        assertTrue(said.isEmpty()) // "bas" isn't "bus"
        val hit = find("bus dekho").first { it.found == Found.SAID }
        assertEquals("m1", hit.id)
        assertEquals(4_000L, hit.offsetMs)
        // The ride (its notes) and the Reel are found too.
        assertTrue(find("bus dekho").any { it.found == Found.RIDE && it.id == "r1" })
        assertTrue(find("bus").any { it.found == Found.REEL && it.id == "e1" })
    }

    @Test
    fun `filters in the words and the chips narrow it down`() {
        assertEquals(listOf("m2"), find("lean 30").map { it.id })
        assertEquals(listOf("m2"), find("over 80").map { it.id })
        assertEquals(listOf("m3"), find("braking").filter { it.found == Found.MOMENT }.map { it.id })
        assertEquals(listOf("r1"), find("rides over 20 km").map { it.id })
        assertEquals(setOf("r2", "m3"), find("night").map { it.id }.toSet())
        // Chips: one bike, one month, rides of 10 km or more.
        assertTrue(find("sector", Filters(bikeId = "b2")).all { it.rideId == "r2" })
        assertTrue(find("sector", Filters(month = YearMonth.of(2026, 10))).none { it.rideId == "r2" })
        assertEquals(listOf("r1"), find("sector", Filters(found = Found.RIDE, minKm = 10)).map { it.id })
        // Chips alone (nothing typed) still list what fits.
        assertEquals(listOf("r2"), find("", Filters(found = Found.RIDE, bikeId = "b2")).map { it.id })
    }

    @Test
    fun `nothing typed and no chips, nothing listed`() {
        assertTrue(find("").isEmpty())
        assertEquals(LocalDate.of(2026, 12, 1), LocalDate.ofEpochDay(now / 86_400_000))
    }
}
