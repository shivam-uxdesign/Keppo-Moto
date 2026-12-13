package com.ridetrack.app

import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.studio.TalkLine
import com.ridetrack.app.studio.ChatLog
import com.ridetrack.app.studio.Footage
import com.ridetrack.app.studio.HandTrims
import com.ridetrack.app.studio.PieceFormat
import com.ridetrack.app.studio.Script
import com.ridetrack.app.studio.ScriptShot
import com.ridetrack.app.studio.Section
import com.ridetrack.app.studio.SectionKind
import com.ridetrack.app.studio.ShotCards
import com.ridetrack.app.studio.WordTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelTalkTest {
    private fun script(vararg shots: ScriptShot) = Script(
        PieceFormat.REEL, "Chai stop", null, 20, "story", null, null,
        shots.mapIndexed { i, sh -> Section(if (i == 0) SectionKind.HOOK else SectionKind.PEAK, "take", listOf(sh)) },
    )

    @Test
    fun `the chat is kept and read back, with what each change was`() {
        val lines = listOf(TalkLine(true, "Shorter, \"please\"", 1L), TalkLine(false, "Shorter · making it again", 2L, change = "Shorter"))
        assertEquals(lines, ChatLog.read(ChatLog.write(lines)))
        assertEquals(emptyList<TalkLine>(), ChatLog.read("not json"))
        // An idea's chat file is the same for the same title, different for another.
        assertEquals(ChatLog.key("Chai stop"), ChatLog.key("Chai stop"))
        assertFalse(ChatLog.key("Chai stop") == ChatLog.key("Chai stop 2"))
    }

    @Test
    fun `a hand trim survives Gemini's rewrite of the same shot`() {
        val mine = HandTrims.set(script(ScriptShot("m1", 1_000, 6_000), ScriptShot("m2", 0, 4_000)), 0, 0, inMs = 2_300)
        val hand = HandTrims.of(mine)
        assertEquals(1, hand.size)
        assertEquals(2_300L, hand[0].inMs)
        // Gemini moved it (and kept the other); the hand times come back, locked.
        val (kept, n) = HandTrims.keep(script(ScriptShot("m2", 0, 3_000), ScriptShot("m1", 500, 7_000)), hand)
        assertEquals(1, n)
        val m1 = kept.sections.flatMap { it.shots }.first { it.clip == "m1" }
        assertEquals(2_300L, m1.inMs)
        assertEquals(6_000L, m1.outMs)
        assertTrue(HandTrims.HAND in m1.locked)
        assertTrue(HandTrims.note(hand, mapOf("m1" to "c1")).contains("clip c1 from 2.3 s to 6.0 s"))
        // Too short is refused (unchanged).
        val s = script(ScriptShot("m1", 1_000, 6_000))
        assertEquals(s, HandTrims.set(s, 0, 0, outMs = 1_100))
    }

    @Test
    fun `words get times across their line, moved onto a pause nearby`() {
        val line = CaptionLine(1_000, 4_000, "bhai chai peete hain")
        val w = WordTimes.of(line)
        assertEquals(4, w.size)
        assertEquals(1_000L, w[0].startMs)
        assertEquals(4_000L, w.last().endMs)
        assertTrue(w.zipWithNext().all { (a, b) -> a.startMs < b.startMs && a.endMs == b.startMs })
        val snapped = WordTimes.of(line, pauses = listOf(w[2].startMs + 180))
        assertEquals(w[2].startMs + 180, snapped[2].startMs)
        assertTrue(WordTimes.of(CaptionLine(0, 1_000, "  ")).isEmpty())
    }

    @Test
    fun `shot cards carry the words around each shot, and follow each other`() {
        val fs = listOf(
            Footage("c1", "m1", 10_000, 0, "selfie", listOf(CaptionLine(2_000, 3_000, "chai time"), CaptionLine(9_500, 10_000, "far")), 30),
            Footage("c2", "m2", 8_000, 0, "road", emptyList(), 60),
        )
        val sc = HandTrims.set(script(ScriptShot("m1", 1_000, 4_000), ScriptShot("m2", 0, 3_000)), 1, 0, outMs = 2_500)
        val cards = ShotCards.of(sc, fs, emptyMap())
        assertEquals(2, cards.size)
        assertEquals(listOf("chai", "time"), cards[0].words.map { it.text })
        assertFalse(cards[0].hand)
        assertTrue(cards[1].hand)
        assertEquals(0L, cards[0].atMs)
        assertEquals(3_000L, cards[1].atMs)
        assertNull(cards[0].file)
    }
}
