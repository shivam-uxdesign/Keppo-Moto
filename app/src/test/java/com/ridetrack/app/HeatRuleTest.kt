package com.ridetrack.app

import com.ridetrack.app.moments.HeatRule
import com.ridetrack.app.moments.HeatRule.Reading
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HeatRuleTest {
    @Test
    fun `a stuck SEVERE status on a cool phone films at full quality (Nothing Phone 2a, 13 Dec)`() {
        val d = HeatRule.decide(Reading(status = 3, headroom = 0.82f, batteryC = 38.0), wasLow = false)
        assertFalse(d.lowPower)
        assertFalse(d.stopVideo)
    }

    @Test
    fun `high headroom on a cool phone films at full quality (Nothing Phone 2a, Android 17, 14 Dec)`() {
        assertFalse(HeatRule.decide(Reading(status = 2, headroom = 0.97f, batteryC = 39.0), wasLow = false).lowPower)
    }

    @Test
    fun `a hot battery films small, and comes back only below 42`() {
        assertTrue(HeatRule.decide(Reading(0, 0.5f, 45.5), wasLow = false).lowPower)
        assertFalse(HeatRule.decide(Reading(0, 0.5f, 44.0), wasLow = false).lowPower)
        assertTrue(HeatRule.decide(Reading(0, 0.5f, 43.0), wasLow = true).lowPower)
        assertFalse(HeatRule.decide(Reading(0, 0.5f, 41.0), wasLow = true).lowPower)
    }

    @Test
    fun `CRITICAL stops video whatever the other readings say`() {
        val d = HeatRule.decide(Reading(4, 0.5f, 30.0), wasLow = false)
        assertTrue(d.stopVideo)
        assertTrue(d.lowPower)
    }

    @Test
    fun `without a battery reading the status rule stays`() {
        assertTrue(HeatRule.decide(Reading(3, null, null), wasLow = false).lowPower)
        assertFalse(HeatRule.decide(Reading(2, 0.99f, null), wasLow = false).lowPower)
        assertFalse(HeatRule.decide(Reading(null, null, null), wasLow = false).lowPower)
    }
}
