package com.ridetrack.app.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.ridetrack.app.ui.home.ReadinessCard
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

    @Test fun homeReadiness() = captureRoboImage("build/shots/redesign-home-readiness.png") {
        RideTrackTheme(dark = true) {
            Column(Modifier.background(RtColors.Background).padding(16.dp)) {
                ReadinessCard(Readiness.checks(ReadyInputs(crashOn = true, contacts = 2, overlayAllowed = false, hudOn = true, batteryPct = 64)), {})
            }
        }
    }
}
