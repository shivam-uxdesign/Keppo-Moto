package com.ridetrack.app.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.ridetrack.app.studio.AvgSpectrum
import com.ridetrack.app.studio.Bit
import com.ridetrack.app.studio.ClipSegment
import com.ridetrack.app.studio.EqGraphBody
import com.ridetrack.app.studio.EqPreset
import com.ridetrack.app.studio.EqSide
import com.ridetrack.app.studio.EqView
import com.ridetrack.app.studio.SoundActions
import com.ridetrack.app.studio.SoundCardBody
import com.ridetrack.app.studio.SoundShape
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TrackKind
import com.ridetrack.app.studio.TrackMix
import com.ridetrack.app.studio.Vibe
import com.ridetrack.app.ui.theme.RideTrackTheme
import com.ridetrack.app.ui.theme.RtColors
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.random.Random

/** The Audio FX curve EQ (Voice, Engine, Both) and the dip's depth and speed (build/shots), to check how they read. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi", application = android.app.Application::class)
class EqGraphShots {
    private val rate = 48_000

    /** Harmonics of [f0], shaped by [shape], with a little hiss: a stand-in for a real recording. */
    private fun sound(f0: Double, shape: (Double) -> Double, hiss: Double): FloatArray {
        val r = Random(7)
        val n = rate * 2
        val parts = (1..(16_000 / f0).toInt()).map { k -> k * f0 to shape(k * f0) / k }
        return FloatArray(n) { i -> (parts.sumOf { (f, a) -> a * sin(2 * PI * f * i / rate) } * 0.2 + hiss * (r.nextDouble() - 0.5)).toFloat() }
    }

    private fun bump(f: Double, at: Double, width: Double) = exp(-((ln(f) - ln(at)) / width).let { it * it })
    private val voice = AvgSpectrum.of(sound(150.0, { f -> bump(f, 500.0, 0.9) + 0.6 * bump(f, 2_800.0, 0.5) + 0.4 * bump(f, 200.0, 0.4) }, 0.004), rate)
    private val engine = AvgSpectrum.of(sound(48.0, { f -> 2 * bump(f, 110.0, 0.9) + 0.3 * bump(f, 3_000.0, 0.7) }, 0.02), rate)

    private fun shot(name: String, view: EqView, active: EqSide, band: Int) = captureRoboImage("build/shots/eq-$name.png") {
        RideTrackTheme(dark = true) {
            Column(Modifier.fillMaxWidth().background(RtColors.Background).padding(16.dp)) {
                EqGraphBody(
                    hasEngine = true, view = view, active = active, band = band,
                    voiceEq = EqPreset.HELMET.gains, engineEq = listOf(3f, 0f, -1f, -4f, 0f),
                    voiceSpec = voice, engineSpec = engine,
                    onView = {}, onPick = { _, _ -> }, onEq = { _, _, _ -> }, onBand = { _, _, _ -> }, onDrag = { _, _, _ -> }, onDragEnd = {},
                )
            }
        }
    }

    @Test fun voice() = shot("voice", EqView.VOICE, EqSide.VOICE, 3)
    @Test fun engine() = shot("engine", EqView.ENGINE, EqSide.ENGINE, 0)
    @Test fun both() = shot("both", EqView.BOTH, EqSide.ENGINE, 3)

    @Test fun ducking() = captureRoboImage("build/shots/eq-ducking.png") {
        val bit = Bit("a#0", "a", 10_000, 0, 10_000, 1, emptyList(), 40.0, 3f)
        val plan = StudioPlan(listOf(ClipSegment(bit, 0, 3_000, emptyList(), hook = false)), Vibe.HYPE, mix = TrackMix(duck = true), sound = SoundShape(duckLevel = 0.2f, duckBackMs = 400))
        val act = SoundActions({}, {}, {}, { _, _ -> }, { _, _ -> }, {})
        RideTrackTheme(dark = true) {
            Column(Modifier.fillMaxWidth().background(RtColors.Background).padding(16.dp)) {
                SoundCardBody("Lower for voice", plan, listOf(TrackKind.CLIPS, TrackKind.ENGINE, TrackKind.MUSIC), 0, act)
            }
        }
    }
}
