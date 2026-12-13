package com.ridetrack.app

import com.ridetrack.app.journal.RideNotes
import com.ridetrack.app.journal.TalkClip
import com.ridetrack.app.studio.CaptionLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RideNotesTest {
    private fun clip(id: String, start: Long, vararg lines: Pair<Long, String>) =
        TalkClip(id, start, 20_000, lines.map { (at, t) -> CaptionLine(at, at + 1_500, t) })

    @Test
    fun `the phone's notes are each clip's clearest line, in the rider's words, with where it was said`() {
        val clips = listOf(
            clip("a", 1_000_000, 2_000L to "umm", 5_000L to "Bhai, bus ko dekho yaar"),
            clip("b", 1_060_000, 1_000L to "ok"),
            clip("c", 1_120_000, 3_000L to "Signal pe sab ruk gaye"),
        )
        val notes = RideNotes.fromPhone(clips)
        assertEquals(listOf("a", "c"), notes.map { it.momentId })
        assertEquals("Bhai, bus ko dekho yaar", notes[0].text)
        assertEquals(5_000L, notes[0].offsetMs)
        assertEquals(1_005_000L, notes[0].atMillis)
    }

    @Test
    fun `at most eight notes, spread over the whole ride`() {
        val clips = (0 until 20).map { clip("m$it", it * 60_000L, 0L to "line number $it said here") }
        val notes = RideNotes.fromPhone(clips)
        assertEquals(8, notes.size)
        assertTrue(notes.first().momentId in setOf("m0", "m1", "m2") && notes.last().momentId in setOf("m17", "m18", "m19"))
    }

    @Test
    fun `Gemini's notes keep real clips only, inside the clip`() {
        val clips = listOf(clip("a", 1_000_000, 5_000L to "Bhai, bus ko dekho"), clip("b", 2_000_000, 1_000L to "Paani nahi piya"))
        val reply = """{"notes":[{"clip":"c1","at":1.0,"text":"Paani nahi piya, galti ho gayi"},{"clip":"c9","at":2,"text":"made up"},{"clip":"c0","at":99,"text":"Bus ko dekho"}]}"""
        val notes = RideNotes.parse(reply, clips)
        assertEquals(listOf("a", "b"), notes.map { it.momentId })
        assertEquals(20_000L, notes[0].offsetMs)
        assertEquals("Paani nahi piya, galti ho gayi", notes[1].text)
    }

    @Test
    fun `the notes are made again when what was said changes`() {
        val one = listOf(clip("a", 0, 0L to "Bhai bus ko dekho"))
        val two = listOf(clip("a", 0, 0L to "Bhai bus ko dekho yaar"))
        assertNotEquals(RideNotes.key(one), RideNotes.key(two))
        assertEquals(RideNotes.key(one), RideNotes.key(one.toList()))
    }
}
