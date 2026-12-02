package com.ridetrack.app

import com.ridetrack.app.studio.WritingLine
import com.ridetrack.app.studio.WritingLine.Kind
import com.ridetrack.app.transcribe.TranscribeRun
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WritingLineTest {
    private fun line(unread: Int, run: TranscribeRun = TranscribeRun.IDLE, skipped: Int = 0, error: String? = null, retryAt: Long? = null, freeAt: Long? = null) =
        WritingLine.of(40, unread, skipped, run, working = false, lastError = error, retryAt = retryAt, geminiFreeAt = freeAt, now = 1_000L, clock = { "3:40 pm" })

    @Test
    fun `working moves and counts`() {
        val l = line(3, TranscribeRun.WRITING)
        assertEquals(Kind.WORKING, l.kind)
        assertEquals("Writing down what you said · 37 of 40", l.text)
    }

    @Test
    fun `waiting says what for`() {
        assertEquals("3 clips left · trying again at 3:40 pm", line(3, TranscribeRun.WAITING, retryAt = 5_000L).text)
        assertEquals("3 clips left · waiting for a connection", line(3, TranscribeRun.WAITING).text)
        val quota = line(3, TranscribeRun.WAITING, freeAt = 9_000L)
        assertEquals(Kind.WAITING, quota.kind)
        assertEquals("Make Reels now (no captions)", quota.without)
        val err = line(1, TranscribeRun.WAITING, error = "App Check")
        assertTrue(err.whatsWrong && err.tryAgain)
        assertEquals("1 clip left · Gemini isn't answering", err.text)
    }

    @Test
    fun `nothing running with clips left is stuck, and says what to do`() {
        val l = line(3)
        assertEquals(Kind.STUCK, l.kind)
        assertTrue(l.tryAgain)
        assertNotNull(l.without)
        assertFalse(l.whatsWrong)
    }

    @Test
    fun `done, with the clips Gemini left out offered again`() {
        assertEquals(Kind.DONE, line(0).kind)
        val l = line(0, skipped = 3)
        assertEquals("What you said is written down · 3 without words", l.text)
        assertTrue(l.tryAgain)
    }
}
