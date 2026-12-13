package com.ridetrack.app

import com.ridetrack.app.studio.CardFact
import com.ridetrack.app.studio.CardIn
import com.ridetrack.app.studio.CardPos
import com.ridetrack.app.studio.CardSet
import com.ridetrack.app.studio.Cards
import com.ridetrack.app.studio.RideCard
import com.ridetrack.app.studio.StatsSegment
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TitleBack
import com.ridetrack.app.studio.TitleSegment
import com.ridetrack.app.studio.Vibe
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.Marker
import com.ridetrack.app.studio.TextItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The title and end cards: no repeated numbers, the end card's order, length limits, saving. */
class CardsTest {
    private val card = RideCard(
        "Sunday hills", "old line", emptyList(), emptyList(),
        facts = mapOf(
            CardFact.DISTANCE to ("42" to "km"), CardFact.TIME to ("1:10" to "h"),
            CardFact.TOP to ("96" to "km/h"), CardFact.MOMENTS to ("7" to "moments"),
        ),
        day = "Sun 6 Dec",
    )

    @Test fun titleSkipsWhatTheEndCardShows() {
        val set = CardSet(titleFacts = setOf(CardFact.DAY, CardFact.DISTANCE, CardFact.TOP), endFacts = listOf(CardFact.TOP))
        assertEquals("Sun 6 Dec · 42 km", Cards.title(card, set, endOn = true).subtitle)
        // With no end card, the title shows them all.
        assertEquals("Sun 6 Dec · 42 km · 96 km/h", Cards.title(card, set, endOn = false).subtitle)
    }

    @Test fun ownWordsReplaceTheRideName() {
        assertEquals("Hills!", Cards.title(card, CardSet(titleText = "Hills!"), true).title)
        assertEquals("Sunday hills", Cards.title(card, CardSet(titleText = "  "), true).title)
    }

    @Test fun endCardKeepsTheChosenOrder() {
        val end = Cards.end(card, CardSet(endFacts = listOf(CardFact.MOMENTS, CardFact.DISTANCE)))
        assertEquals(listOf("7" to "moments", "42" to "km"), end.stats)
    }

    @Test fun titleLengthStaysBetweenOneAndAHalfAndFourSeconds() {
        val plan = StudioPlan(listOf(TitleSegment(2_000), StatsSegment(3_000)), Vibe.entries.first())
        assertEquals(1_500L, Cards.titleLength(plan, 200).segments[0].durMs)
        assertEquals(4_000L, Cards.titleLength(plan, 9_000).segments[0].durMs)
        assertEquals(3_000L, Cards.titleLength(plan, 2_500).segments[1].durMs)
    }

    @Test fun savesAndReadsBack() {
        val set = CardSet(
            titleText = "Hills", titleFacts = setOf(CardFact.TIME), back = TitleBack.PLAIN, pos = CardPos.BOTTOM, entrance = CardIn.STILL,
            endFacts = listOf(CardFact.TOP), signOff = "See you", handle = "@me", bigMark = true,
        )
        assertEquals(set, Cards.read(Cards.write(set)))
        assertEquals(CardSet(), Cards.read(Cards.write(CardSet())))
        assertEquals(CardSet(), Cards.read(null))
    }

    private fun clipPlan() = StudioPlan(
        listOf(TitleSegment(2_000), ClipSegment(Bit("a", "a", 30_000, 0, 5_000, 1_000_000L, emptyList(), 30.0, 3f), 0, 5_000, emptyList(), hook = true)),
        Vibe.entries.first(),
        texts = listOf(TextItem("t1", 3_000, 4_000, "hi"), TextItem("t0", 0, 1_500, "gone")),
        markers = listOf(Marker("m", 2_500)),
    )

    @Test fun overTheRideTheTitleSitsOnTheFirstClip() {
        val p = Cards.settle(clipPlan(), TitleBack.RIDE)
        assertTrue(p.segments.none { it is TitleSegment })
        assertEquals(2_000L, p.titleOverMs)
        // Text stays on the same footage; text only on the old title goes.
        assertEquals(listOf(1_000L to 2_000L), p.texts.map { it.startMs to it.endMs })
        assertEquals(500L, p.markers.single().atMs)
        assertEquals(3_000L, Cards.titleLength(p, 3_000).titleOverMs)
    }

    @Test fun mapOrPlainGetsItsOwnCardBack() {
        val over = Cards.settle(clipPlan(), TitleBack.RIDE)
        val own = Cards.settle(over, TitleBack.MAP)
        assertEquals(TitleSegment(2_000), own.segments.first())
        assertEquals(0L, own.titleOverMs)
        assertEquals(3_000L, own.texts.single().startMs)
        assertEquals(clipPlan().segments, Cards.settle(clipPlan(), TitleBack.PLAIN).segments)
    }
}
