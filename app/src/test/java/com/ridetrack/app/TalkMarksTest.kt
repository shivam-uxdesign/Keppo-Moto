package com.ridetrack.app

import com.ridetrack.app.moments.TalkMarks
import com.ridetrack.app.moments.TalkMarks.Span
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TalkMarksTest {
    @Test
    fun marksJoinWhenTheyOverlapAndSortByStart() {
        var m = TalkMarks.add(emptyList(), 5_000, 8_000)
        m = TalkMarks.add(m, 1_000, 2_000)
        // Marked end first, then start: same span.
        m = TalkMarks.add(m, 9_000, 7_000)
        assertEquals(listOf(Span(1_000, 2_000), Span(5_000, 9_000)), m)
        assertEquals(5_000L, TalkMarks.total(m))
        // A double tap isn't a mark.
        assertEquals(m, TalkMarks.add(m, 3_000, 3_050))
        assertEquals(listOf(Span(5_000, 9_000)), TalkMarks.remove(m, Span(1_000, 2_000)))
    }

    @Test
    fun theFileRoundTripsAndSitsNextToTheClip() {
        val dir = Files.createTempDirectory("talk").toFile()
        val clip = File(dir, "123.mp4")
        assertEquals(File(dir, "123.talk.csv"), TalkMarks.file(clip))
        assertEquals(File(dir, "123.talk.csv"), TalkMarks.file(File(dir, "123.dual.mp4")))
        val m = listOf(Span(0, 1_500), Span(4_000, 6_000))
        TalkMarks.write(clip, m)
        assertEquals("0,1500\n4000,6000\n", TalkMarks.file(clip).readText())
        assertEquals(m, TalkMarks.read(clip))
        TalkMarks.write(clip, emptyList())
        assertFalse(TalkMarks.file(clip).exists())
        assertTrue(TalkMarks.read(clip).isEmpty())
        assertEquals(listOf(Span(1, 2)), TalkMarks.parse("junk\n1,2\n5,3\n-1,4\n"))
        dir.deleteRecursively()
    }
}
