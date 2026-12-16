package com.ridetrack.app.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.ridetrack.app.ui.home.Readiness
import com.ridetrack.app.ui.home.ReadyInputs
import com.ridetrack.app.ui.profile.YouContent
import com.ridetrack.app.ui.profile.YouData
import com.ridetrack.app.ui.theme.RideTrackTheme
import com.ridetrack.app.ui.theme.RtColors
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The audit redesign's screens, with the case study's sample data, to compare with its "after" shots (build/shots). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi", application = android.app.Application::class)
class RedesignShots {
    private val you = YouData(
        bikeName = "Bajaj Pulsar NS 200",
        bikeLine = "33,551 km · 15.5 km/l",
        careDue = 2,
        bikeCount = 1,
        crashAlertsOn = true,
        contactNames = listOf("Reema", "Aayush Gulabi"),
        fullScreenOff = true,
        proSummary = "Free in the beta",
        dataSummary = "Journal on · backed up 2 hours ago",
        aboutSummary = "Version 0.1.0 · error log",
    )

    @Test fun youDark() = captureRoboImage("build/shots/redesign-you-dark.png") {
        RideTrackTheme(dark = true) { Column(Modifier.background(RtColors.Background)) { YouContent(you, {}, {}) } }
    }

    @Test fun youLight() = captureRoboImage("build/shots/redesign-you-light.png") {
        RideTrackTheme(dark = false) { Column(Modifier.background(RtColors.Background)) { YouContent(you.copy(fullScreenOff = false), {}, {}) } }
    }

    @Test fun youEmpty() = captureRoboImage("build/shots/redesign-you-empty.png") {
        RideTrackTheme(dark = true) { Column(Modifier.background(RtColors.Background)) { YouContent(YouData(proSummary = "Free plan · one Reel a week"), {}, {}) } }
    }

    private fun ride(id: String, name: String, daysAgo: Int, km: Double, min: Int, maxKmh: Double): com.ridetrack.telemetry.model.Ride {
        val start = java.time.LocalDate.now().minusDays(daysAgo.toLong()).atTime(18, 22).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        return com.ridetrack.telemetry.model.Ride(
            id, "b", name, com.ridetrack.telemetry.model.RideStatus.COMPLETED, com.ridetrack.telemetry.model.DataSourceKind.PHONE,
            start, start + min * 60_000L,
            com.ridetrack.telemetry.model.RideStats(distanceM = km * 1000, movingMillis = (km / (km / min * 60.0 / 1.25) * 3_600_000).toLong(), maxSpeedMps = maxKmh / 3.6),
        )
    }

    @Test fun ridesList() = captureRoboImage("build/shots/redesign-rides.png") {
        val day = java.time.format.DateTimeFormatter.ofPattern("d MMMM")
        fun named(daysAgo: Int, where: String) = day.format(java.time.LocalDate.now().minusDays(daysAgo.toLong())) + " | " + where
        val wiggle = (0..20).map { com.ridetrack.app.ui.components.GeoPoint(28.6 + it * 0.004, 77.3 + kotlin.math.sin(it / 3.0) * 0.01) }
        RideTrackTheme(dark = true) {
            Column(Modifier.background(RtColors.Background).padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                com.ridetrack.app.ui.common.RideRow(ride("1", named(2, "Sector 62 to Dwarka"), 2, 23.7, 54, 92.0), "Bajaj Pulsar NS 200", {}, route = wiggle, moments = com.ridetrack.app.moments.RideMoments(19, emptyList()))
                com.ridetrack.app.ui.common.RideRow(ride("2", named(2, "Around Sector 62"), 2, 1.1, 8, 56.0), "Bajaj Pulsar NS 200", {}, route = wiggle.take(8), moments = com.ridetrack.app.moments.RideMoments(4, emptyList()))
                com.ridetrack.app.ui.common.RideRow(ride("3", "Tuesday Night Ride", 4, 30.7, 55, 109.0), "Bajaj Pulsar NS 200", {}, route = wiggle)
            }
        }
    }

    @Test fun homeReadiness() = captureRoboImage("build/shots/redesign-home-readiness.png") {
        RideTrackTheme(dark = true) {
            Column(Modifier.background(RtColors.Background).padding(16.dp)) {
                com.ridetrack.app.ui.home.RideSetupCard(Readiness.checks(ReadyInputs(crashOn = true, contacts = 2, overlayAllowed = false, hudOn = true, batteryPct = 64)), com.ridetrack.app.ui.home.RideToggles(moments = true, bothCameras = false, voice = true, keepMoving = null), {}, {}, {}, {}, {})
            }
        }
    }
}
