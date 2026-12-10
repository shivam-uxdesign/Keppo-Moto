package com.ridetrack.app.ui.summary

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import com.ridetrack.telemetry.model.TelemetrySample
import com.ridetrack.telemetry.processing.AccelLevel
import com.ridetrack.telemetry.processing.Bests
import com.ridetrack.telemetry.processing.BrakeLevel
import com.ridetrack.telemetry.processing.HeldLean
import com.ridetrack.telemetry.processing.RideFeats
import com.ridetrack.telemetry.processing.SpeedRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** A ride's held leans, pulls and stops, in words, and which are a new best on its bike. */
data class InWords(val leans: List<HeldLean>, val runs: List<SpeedRun>, val news: Set<String>)

/**
 * Each bike's bests (deepest held lean, hardest pull and stop), kept on the phone. A ride is
 * counted once: what it beat is remembered with it, so reopening it still says "New best".
 */
class RideBests(context: Context) {
    private val prefs = context.getSharedPreferences("ride-bests", Context.MODE_PRIVATE)

    private fun bests(bike: String) = Bests(prefs.getInt("lean:$bike", 0), prefs.getFloat("accel:$bike", 0f).toDouble(), prefs.getFloat("brake:$bike", 0f).toDouble())

    @Synchronized
    fun news(rideId: String, bike: String, leans: List<HeldLean>, runs: List<SpeedRun>): Set<String> {
        prefs.getString("news:$rideId", null)?.let { s -> return runCatching { JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }.getOrDefault(emptySet()) }
        val (b, news) = bests(bike).with(leans, runs)
        prefs.edit()
            .putInt("lean:$bike", b.leanDeg).putFloat("accel:$bike", b.accelG.toFloat()).putFloat("brake:$bike", b.brakeG.toFloat())
            .putString("news:$rideId", JSONArray(news.toList()).toString())
            .apply()
        return news
    }

    companion object {
        /** The ride in words, from its samples and the rider's settings. */
        fun inWords(samples: List<TelemetrySample>, leanDeg: Double, heldLean: Boolean, brakeG: Double, accelG: Double): Pair<List<HeldLean>, List<SpeedRun>> {
            val leans = if (heldLean) RideFeats.heldLeans(samples, leanDeg) else emptyList()
            val runs = RideFeats.speedRuns(samples, AccelLevel.of(accelG), BrakeLevel.of(brakeG))
            return leans to runs
        }
    }
}

/** The ride's held leans, best pulls and hardest stops, in words; "New best" where one beat the bike's best. */
@Composable
fun RideInWords(rideId: String, bikeId: String?, modifier: Modifier = Modifier) {
    val c = com.ridetrack.app.ui.appContainer()
    var words by remember(rideId) { mutableStateOf<InWords?>(null) }
    LaunchedEffect(rideId) {
        words = withContext(Dispatchers.IO) {
            runCatching {
                val m = c.settings.settings.first().moments
                val samples = c.rides.track(rideId).samples
                val (leans, runs) = RideBests.inWords(samples, m.leanDeg.toDouble(), m.heldLean, m.brakeG, m.accelG)
                val news = RideBests(c.appContext).news(rideId, bikeId ?: "none", leans, runs)
                InWords(leans, runs, news)
            }.getOrNull()
        }
    }
    val w = words ?: return
    // The best few of each: the longest-held leans, the hardest pulls and stops.
    val lines = w.leans.sortedByDescending { kotlin.math.abs(it.deg) * 100_000 + it.durMs }.take(3).map { it.text } +
        w.runs.filter { !it.braking }.sortedByDescending { it.g }.take(2).map { it.text } +
        w.runs.filter { it.braking }.sortedByDescending { it.g }.take(2).map { it.text }
    if (lines.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("IN WORDS", style = RtType.label, color = RtColors.TextTertiary)
        Spacer(Modifier.height(2.dp))
        lines.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(line, style = RtType.body, color = RtColors.TextPrimary)
                if (line in w.news) {
                    Spacer(Modifier.width(8.dp))
                    Text("New best", style = RtType.caption, color = RtColors.OnPrimary, modifier = Modifier.clip(RoundedCornerShape(50)).background(RtColors.Primary).padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
        }
    }
}
