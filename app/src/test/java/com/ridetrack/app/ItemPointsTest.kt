package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.Ease
import com.ridetrack.app.studio.ItemPoints
import com.ridetrack.app.studio.ReelJson
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.StickerItem
import com.ridetrack.app.studio.StickerKind
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TextItem
import com.ridetrack.app.studio.Vibe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemPointsTest {
    private fun bit(id: String) = Bit("$id#0", id, 10_000, 0, 10_000, 1_000_000, emptyList(), 40.0, 3f)

    /** A 10 s clip, text from 1 s to 5 s at the centre, an arrow from 2 s to 6 s. */
    private fun plan() = StudioPlan(
        listOf(ClipSegment(bit("a"), 0, 10_000, emptyList(), hook = true)), Vibe.HYPE,
        texts = listOf(TextItem("t", 1_000, 5_000, "Ghat road", y = 0.5f)),
        stickers = listOf(StickerItem("s", StickerKind.ARROW, 2_000, 6_000)),
    )

    private fun text(p: StudioPlan) = p.texts.single()
    private fun sticker(p: StudioPlan) = p.stickers.single()

    @Test fun withoutPointsAMoveMovesTheText() {
        val p = ItemPoints.editText(plan(), "t", 3_000) { it.copy(x = 0.2f, opacity = 0.5f) }
        assertEquals(0.2f, text(p).x)
        assertEquals(0.5f, text(p).opacity)
        assertTrue(text(p).keys.isEmpty())
    }

    @Test fun pointsMoveTheTextFromOnePlaceToTheNext() {
        // A point at 3 s (2 s in): the first also marks the start. Then moved there: only that point changes.
        var p = ItemPoints.addTextKey(plan(), "t", 3_000)
        assertEquals(listOf(0L, 2_000L), text(p).keys.map { it.atMs })
        p = ItemPoints.editText(p, "t", 3_050) { it.copy(x = 0.9f, size = 2f, rotation = 30f, opacity = 0f) }
        val t = text(p)
        assertEquals(0.5f, t.x) // the text itself stays
        assertEquals(listOf(0L, 2_000L), t.keys.map { it.atMs })
        // Halfway (1 s in), slow out and in: halfway there.
        val mid = ItemPoints.text(t, 1_000)
        assertEquals(0.7f, mid.x, 1e-4f)
        assertEquals(1.5f, mid.size, 1e-4f)
        assertEquals(15f, mid.rotation, 1e-4f)
        assertEquals(0.5f, mid.opacity, 1e-4f)
        // After the last point it stays there.
        assertEquals(0.9f, ItemPoints.text(t, 3_500).x, 1e-4f)
    }

    @Test fun turnsTheShortWayAndHoldCuts() {
        var p = ItemPoints.editSticker(plan(), "s", 2_000) { it.copy(rotation = 170f) }
        p = ItemPoints.addStickerKey(p, "s", 4_000)
        p = ItemPoints.editSticker(p, "s", 4_000) { it.copy(rotation = -170f, x = 0.8f) }
        val s = sticker(p)
        assertEquals(180f, kotlin.math.abs(ItemPoints.sticker(s, 1_000).rotation), 1e-3f)
        p = ItemPoints.easeSticker(p, "s", 2_000, Ease.HOLD)
        val held = sticker(p)
        assertEquals(Ease.HOLD, held.keys.first().ease)
        assertEquals(0.5f, ItemPoints.sticker(held, 1_900).x, 1e-4f)
        assertEquals(0.8f, ItemPoints.sticker(held, 2_000).x, 1e-4f)
    }

    @Test fun takenOutOrClearedItStaysPut() {
        var p = ItemPoints.addTextKey(plan(), "t", 3_000)
        p = ItemPoints.editText(p, "t", 3_000) { it.copy(y = 0.8f) }
        // Down to one point: that one is where it stays.
        val one = ItemPoints.removeTextKey(p, "t", 0)
        assertTrue(text(one).keys.isEmpty())
        assertEquals(0.8f, text(one).y, 1e-4f)
        // Cleared: where the first point was.
        val cleared = ItemPoints.clearText(p, "t")
        assertTrue(text(cleared).keys.isEmpty())
        assertEquals(0.5f, text(cleared).y, 1e-4f)
        assertEquals(2, text(p).keys.size)
    }

    @Test fun savedWithTheReel() {
        var plan = ItemPoints.addTextKey(plan(), "t", 3_000)
        plan = ItemPoints.editText(plan, "t", 3_000) { it.copy(x = 0.3f, opacity = 0.4f) }
        plan = ItemPoints.easeText(plan, "t", 1_000, Ease.OUT)
        plan = ItemPoints.addStickerKey(plan, "s", 5_000)
        val p = ReelProject(
            id = "r", rideId = null, createdAt = 1, updatedAt = 1, title = "t", series = "", episode = 1, hookLine = "", postCaption = "", story = null,
            options = StudioOptions(), musicUri = null, musicName = null, plan = plan, takes = emptyList(), tips = emptyList(), durationMs = plan.totalMs,
        )
        val back = ReelJson.read(ReelJson.write(p))
        assertEquals(p.plan.texts, back!!.plan.texts)
        assertEquals(p.plan.stickers, back.plan.stickers)
    }
}
