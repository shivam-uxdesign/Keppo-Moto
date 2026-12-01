package com.ridetrack.app

import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.StatsSegment
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import com.ridetrack.app.studio.withoutClips
import kotlin.test.assertNull

class LeaveOutClipsTest {
    private fun bit(id: String, clipDur: Long = 10_000) = Bit("$id#0", id, clipDur, 0, clipDur, 1_000_000, emptyList(), 40.0, 3f)

    private fun plan(): StudioPlan {
        val a = ClipSegment(bit("a"), 2_000, 4_000, emptyList(), hook = true, section = 0)
        val b = ClipSegment(bit("b"), 1_000, 3_000, emptyList(), hook = false, section = 1)
        val tail = ClipSegment(a.bit, a.inMs, 600, emptyList(), hook = false, tail = true)
        return StudioPlan(listOf(a, b, StatsSegment(1_500), tail), Vibe.HYPE)
    }

    @Test
    fun `a clip the phone can't read is left out, the rest of the Reel stays`() {
        val p = withoutClips(plan(), mapOf("b" to "video-b.mp4"))!!
        val clips = p.segments.filterIsInstance<ClipSegment>()
        assertTrue(clips.none { it.bit.momentId == "b" })
        assertEquals(listOf("a", "a"), clips.map { it.bit.momentId })
        assertEquals(plan().totalMs - 3_000, p.totalMs)
    }

    @Test
    fun `nothing is made when every clip is unreadable, or none is`() {
        assertNull(withoutClips(plan(), mapOf("a" to "x", "b" to "y")))
        assertNull(withoutClips(plan(), emptyMap()))
    }
}
