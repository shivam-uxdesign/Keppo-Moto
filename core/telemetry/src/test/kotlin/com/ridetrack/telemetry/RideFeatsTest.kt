package com.ridetrack.telemetry

import com.ridetrack.telemetry.model.TelemetrySample
import com.ridetrack.telemetry.processing.AccelLevel
import com.ridetrack.telemetry.processing.Bests
import com.ridetrack.telemetry.processing.BrakeLevel
import com.ridetrack.telemetry.processing.RideFeats
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

class RideFeatsTest {
    private fun s(t: Long, kmh: Double, lean: Double? = null, heading: Double? = null) =
        TelemetrySample(t, null, null, kmh / 3.6, null, heading, null, null, lean, null)

    @Test
    fun `a lean held through a bend is one held lean, in words`() {
        // 10 Hz, 50 km/h, 16° (setting 20: bar 15°) for 4 s while turning 60°, then upright.
        val bend = (0..40).map { i -> s(i * 100L, 50.0, 16.0, i * 1.5) }
        val after = (41..60).map { i -> s(i * 100L, 50.0, 2.0, 60.0) }
        val held = RideFeats.heldLeans(bend + after, leanSettingDeg = 20.0)
        assertEquals(1, held.size)
        assertEquals("Held lean · 16° for 4.0 s", held[0].text)
    }

    @Test
    fun `no held lean when it's short, slow, straight or under the bar`() {
        val short = (0..20).map { i -> s(i * 100L, 50.0, 16.0, i * 3.0) }
        val slow = (0..40).map { i -> s(i * 100L, 15.0, 16.0, i * 1.5) }
        val straight = (0..40).map { i -> s(i * 100L, 50.0, 16.0, 90.0) }
        val shallow = (0..40).map { i -> s(i * 100L, 50.0, 12.0, i * 1.5) }
        listOf(short, slow, straight, shallow).forEach { assertTrue(RideFeats.heldLeans(it, 20.0).isEmpty()) }
        // A left then a right: two bends.
        val esses = (0..40).map { i -> s(i * 100L, 50.0, -18.0, -i * 1.5) } + (41..81).map { i -> s(i * 100L, 50.0, 18.0, i * 1.5) }
        assertEquals(2, RideFeats.heldLeans(esses, 20.0).size)
    }

    @Test
    fun `a pull and a stop with their speeds, rounded`() {
        // 0 → 51 km/h in 3 s (≈0.48 G), steady, then 51 → 9 km/h in 2 s (≈0.6 G).
        val pull = (0..30).map { i -> s(i * 100L, i * 1.7) }
        val cruise = (31..50).map { i -> s(i * 100L, 51.0) }
        val stop = (51..70).map { i -> s(i * 100L, 51.0 - (i - 50) * 2.1) }
        val runs = RideFeats.speedRuns(pull + cruise + stop, AccelLevel.QUICK, BrakeLevel.FIRM)
        assertEquals(2, runs.size)
        assertEquals("Launch · 0 → 50 km/h in 3.0 s", runs[0].text)
        assertEquals("Hard · 50 → 10 km/h in 2.0 s", runs[1].text)
        // Gentle riding isn't a pull.
        assertTrue(RideFeats.speedRuns((0..100).map { i -> s(i * 100L, 30 + i * 0.2) }, AccelLevel.QUICK, BrakeLevel.FIRM).isEmpty())
    }

    @Test
    fun `new bests only once there's something to beat`() {
        val pull = (0..30).map { i -> s(i * 100L, i * 1.7) }
        val runs = RideFeats.speedRuns(pull, AccelLevel.QUICK, BrakeLevel.FIRM)
        val (first, news1) = Bests().with(emptyList(), runs)
        assertTrue(news1.isEmpty())
        assertTrue(first.accelG > 0.4)
        val (_, news2) = Bests(accelG = 0.3).with(emptyList(), runs)
        assertEquals(setOf(runs[0].text), news2)
        val (_, news3) = first.with(emptyList(), runs)
        assertTrue(news3.isEmpty())
    }
}
