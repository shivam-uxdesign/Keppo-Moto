package com.ridetrack.app

import com.ridetrack.app.share.RouteImages
import com.ridetrack.app.share.SharePoint
import com.ridetrack.app.ui.common.momentsCount
import com.ridetrack.app.ui.common.rideMeta
import com.ridetrack.app.ui.rides.splitShort
import com.ridetrack.app.ride.RidePlaceNames
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RideCardTest {
    @Test
    fun `moments count says how many, and nothing for none`() {
        assertNull(momentsCount(0))
        assertEquals("1 moment", momentsCount(1))
        assertEquals("19 moments", momentsCount(19))
    }

    private val oct23 = LocalDate.of(LocalDate.now().year, 10, 23).atTime(18, 22).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `a list title drops the date the row already shows, and arrows the way`() {
        val t = { n: String -> RidePlaceNames.listTitle(n, oct23, ZoneOffset.UTC, Locale.UK) }
        assertEquals("Sector 62 → Dwarka", t("23 October | Sector 62 to Dwarka"))
        assertEquals("Around Sector 62", t("23 October | Around Sector 62"))
        assertEquals("Sector 62", t("23 October | Sector 62"))
        // Typed names, and names from another day, stay as they are.
        assertEquals("Ride to work", t("Ride to work"))
        assertEquals("22 October | A to B", t("22 October | A to B"))
    }

    @Test
    fun `the detail line has the weekday, the time and the speeds`() {
        val line = rideMeta(oct23, 30 / 3.6, 92 / 3.6, ZoneOffset.UTC, Locale.UK)
        assertTrue(line.matches(Regex("[A-Z][a-z]{2} 23 Oct · 6:22 pm · avg 30, max 92 km/h")), line)
        assertEquals(2, rideMeta(oct23, null, null, ZoneOffset.UTC, Locale.UK).split(" · ").size)
    }

    @Test
    fun `rides under 100 m are hidden until asked, and counted`() {
        val rides = listOf(23_700.0, 40.0, 1_100.0, 99.9)
        assertEquals(listOf(23_700.0, 1_100.0) to 2, splitShort(rides, { it }, show = false))
        assertEquals(rides to 0, splitShort(rides, { it }, show = true))
    }

    @Test
    fun `map bounds pad the route on every side`() {
        val route = listOf(SharePoint(30.0, 77.0, null), SharePoint(30.1, 77.2, null))
        val (n, e, s, w) = RouteImages.paddedBox(route).toList()
        assertTrue(n > 30.1 && s < 30.0 && e > 77.2 && w < 77.0)
        assertEquals(0.1 * 1.36, n - s, 1e-9)
        assertEquals(0.2 * 1.36, e - w, 1e-9)
    }

    @Test
    fun `a ride that barely moved still gets a few hundred metres of map`() {
        val route = listOf(SharePoint(30.0, 77.0, null), SharePoint(30.0, 77.0, null))
        val (n, e, s, w) = RouteImages.paddedBox(route).toList()
        assertTrue(n - s > 0.004 && e - w > 0.004)
    }
}
