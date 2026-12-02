package com.ridetrack.app

import com.ridetrack.app.studio.FailedPiece
import com.ridetrack.app.studio.LibraryFilter
import com.ridetrack.app.studio.ReelFilter
import com.ridetrack.app.studio.MakerState
import com.ridetrack.app.studio.PieceInfo
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.ReelSource
import com.ridetrack.app.studio.RowTiles
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TileState
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals

class RowTilesTest {
    private fun reel(id: String, ride: String?, created: Long, posted: Boolean = false, asked: Boolean = false) = ReelProject(
        id = id, rideId = ride, createdAt = created, updatedAt = created, title = "T$id", series = "", episode = 1, hookLine = "", postCaption = "", story = null,
        options = StudioOptions(), musicUri = null, musicName = null, plan = StudioPlan(emptyList(), Vibe.HYPE), takes = emptyList(), tips = emptyList(),
        durationMs = 10_000, idea = "T$id", posted = posted, asked = asked,
    )

    @Test
    fun `a ride's row shows being made first, then what failed, then its Reels newest first`() {
        val maker = MakerState(
            current = "Bus", currentId = "m1", progress = 40,
            pieces = mapOf("m1" to PieceInfo("Bus", "r", asked = true), "q1" to PieceInfo("Long", "r", asked = false), "x" to PieceInfo("Other ride", "r2", asked = false)),
            failedPieces = listOf(FailedPiece("f1", "Flyover", "r", "Flyover", asked = false, why = "codec")),
        )
        val reels = listOf(reel("1", "r", 1), reel("2", "r", 2, posted = true), reel("3", "r", 3, asked = true), reel("4", "r2", 4))
        val row = RowTiles.build("r", reels, maker, seen = setOf("1"))
        assertEquals(listOf("m1", "q1", "f1", "3", "2", "1"), row.map { it.id })
        assertEquals(listOf(TileState.MAKING, TileState.QUEUED, TileState.FAILED, TileState.NEW, TileState.POSTED, TileState.READY), row.map { it.state })
        assertEquals(ReelSource.ASKED, row[0].source)
        assertEquals(40, row[0].progress)
        assertEquals(ReelSource.ASKED, row[3].source)
    }

    @Test
    fun `a failed piece being made again shows once, as being made`() {
        val maker = MakerState(pieces = mapOf("n" to PieceInfo("Flyover", "r", false)), failedPieces = listOf(FailedPiece("f1", "Flyover", "r", "Flyover", false, "x")))
        assertEquals(listOf(TileState.QUEUED), RowTiles.build("r", emptyList(), maker, emptySet()).map { it.state })
    }

    @Test
    fun `a Reel asked across rides says how many rides it's from`() {
        val r = reel("9", "r", 9, asked = true).copy(fromRides = 4)
        val row = RowTiles.build("r", listOf(r), MakerState(), seen = emptySet())
        assertEquals(4, row.single().fromRides)
        assertEquals(ReelSource.ASKED, row.single().source)
    }

    @Test
    fun `the Library filters by state and by who made it`() {
        val fresh = reel("1", "r", 1)
        val watched = reel("2", "r", 2)
        val posted = reel("3", "r", 3, posted = true)
        val draft = reel("4", "r", 4, asked = true)
        val gone = reel("5", "r", 5).copy(deletedAt = 1)
        val video = setOf("1", "2", "3", "5")
        val seen = setOf("2", "3")
        fun shown(f: ReelFilter, by: ReelSource? = null) =
            listOf(fresh, watched, posted, draft, gone).filter { LibraryFilter.shows(it, f, by, it.id in video, it.id in seen) }.map { it.id }
        assertEquals(listOf("1", "2", "3", "4"), shown(ReelFilter.ALL))
        assertEquals(listOf("1"), shown(ReelFilter.NEW))
        assertEquals(listOf("1", "2"), shown(ReelFilter.READY))
        assertEquals(listOf("3"), shown(ReelFilter.POSTED))
        assertEquals(listOf("4"), shown(ReelFilter.DRAFTS))
        assertEquals(listOf("4"), shown(ReelFilter.ALL, ReelSource.ASKED))
        assertEquals(listOf("1", "2", "3"), shown(ReelFilter.ALL, ReelSource.STUDIO))
    }

    @Test
    fun `a series episode shows its number and series`() {
        val ep = reel("e", "r1", 5).copy(seriesId = "s1", series = "Monsoon Diaries", episode = 3)
        val tiles = RowTiles.build("r1", listOf(ep, reel("o", "r1", 4)), com.ridetrack.app.studio.MakerState(), emptySet())
        assertEquals("Ep 3 · Monsoon Diaries", tiles.first { it.id == "e" }.episode)
        assertEquals(null, tiles.first { it.id == "o" }.episode)
    }
}
