package com.ridetrack.app

import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.transcribe.CaptionCheck
import com.ridetrack.app.transcribe.CaptionFit
import com.ridetrack.app.transcribe.CaptionFit.Result
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptionFitTest {
    private val rate = 16_000

    /** Quiet hum with loud speech in [talk] (ms ranges), over [durMs]. */
    private fun pcm(durMs: Int, vararg talk: IntRange): ShortArray {
        val n = rate * durMs / 1000
        val r = java.util.Random(7)
        return ShortArray(n) { i ->
            val ms = i * 1000 / rate
            val loud = talk.any { ms in it }
            ((if (loud) 9_000 else 300) * (r.nextDouble() * 2 - 1)).toInt().toShort()
        }
    }

    private fun line(a: Long, b: Long) = CaptionLine(a, b, "x")

    @Test
    fun `timings on the voice stay as they are`() {
        val speech = CaptionFit.speech(pcm(10_000, 2_000..4_000, 6_000..8_000), rate)!!
        val f = CaptionFit.fit(listOf(line(2_000, 4_000), line(6_000, 8_000)), speech, 10_000)
        assertEquals(Result.FITTED, f.result)
        assertEquals(0, f.shiftMs)
    }

    @Test
    fun `a steady offset is slid into place`() {
        val speech = CaptionFit.speech(pcm(10_000, 3_000..5_000, 7_000..9_000), rate)!!
        val f = CaptionFit.fit(listOf(line(1_800, 3_800), line(5_800, 7_800)), speech, 10_000)
        assertEquals(Result.MOVED, f.result)
        assertTrue(f.shiftMs in 1_100..1_300, "moved ${f.shiftMs}")
        assertTrue(f.lines.first().startMs in 2_900..3_100)
    }

    @Test
    fun `lines where nobody talks are a poor fit, steady wind can't be checked`() {
        val speech = CaptionFit.speech(pcm(10_000, 500..1_200), rate)!!
        assertEquals(Result.POOR, CaptionFit.fit(listOf(line(5_000, 9_500)), speech, 10_000).result)
        assertNull(CaptionFit.speech(pcm(10_000), rate))
        assertEquals(Result.UNCHECKED, CaptionFit.fit(listOf(line(1_000, 2_000)), null, 10_000).result)
    }

    @Test
    fun `the sound starting late shifts the voice into the video's time`() {
        val speech = CaptionFit.speech(pcm(5_000, 1_000..2_000), rate, offsetMs = 800)!!
        assertEquals(Result.FITTED, CaptionFit.fit(listOf(line(1_800, 2_800)), speech, 6_000).result)
    }

    @Test
    fun `a ride's tally and the running total`() {
        val t = CaptionCheck.Tally()
        repeat(36) { t.add(CaptionCheck.Record(Result.FITTED, 0, false)) }
        repeat(3) { t.add(CaptionCheck.Record(Result.MOVED, 900, false)) }
        t.add(CaptionCheck.Record(Result.FITTED, 0, reread = true))
        assertEquals("37 fitted · 3 moved · 1 re-read with Flash · 0 couldn't check", t.line())
        val s = CaptionCheck.summary(listOf("Sunday ride: " + t.line()))!!
        assertTrue(s.startsWith("Caption timing, last 1 ride: 3% of clips re-read with Flash, 8% moved"), s)
    }
}
