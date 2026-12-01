package com.ridetrack.app

import com.ridetrack.app.ui.home.BikeCare
import com.ridetrack.app.ui.home.CareItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BikeCareDoneTest {
    private val day = 86_400_000L
    private val now = 1_764_000_000_000L
    private val tyres = CareItem("t", "b", "Tyre pressure", everyDays = 30, doneAtMillis = now - 16 * day, prevDoneAtMillis = now - 40 * day)

    @Test
    fun `done today shows when it was before and when it's next, and Undo puts it back`() {
        val done = BikeCare.markDone(listOf(tyres), "t", 33_551.0, now).single()
        assertTrue(BikeCare.doneToday(done, now))
        assertEquals(now - 16 * day, done.prevDoneAtMillis)
        val (head, tail) = BikeCare.line(BikeCare.status(done, 33_551.0, now), now)
        assertTrue(head.startsWith("Done today, "))
        assertTrue(tail.startsWith(" · was ") && " · next " in tail)
        val back = BikeCare.undo(listOf(done), "t").single()
        assertEquals(tyres.copy(prevDoneAtMillis = null), back)
        assertFalse(BikeCare.doneToday(back, now))
    }

    @Test
    fun `a due reminder says when it was last done`() {
        val wash = CareItem("w", "b", "Wash and clean", everyDays = 14, doneAtMillis = now - 20 * day, prevDoneAtMillis = now - 40 * day)
        val (head, tail) = BikeCare.line(BikeCare.status(wash, null, now), now)
        assertEquals("Due now", head)
        assertTrue(tail.startsWith(" · last done "))
    }

    @Test
    fun `old saved reminders still read, and the new fields round-trip`() {
        val old = "w|b|Wash|500||100.0|1700000000000"
        assertEquals(1, BikeCare.decode(old).size)
        val done = BikeCare.markDone(listOf(tyres), "t", 33_551.0, now)
        assertEquals(done, BikeCare.decode(BikeCare.encode(done)))
    }
}
