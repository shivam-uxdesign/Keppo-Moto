package com.ridetrack.app.studio

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import org.json.JSONObject

/**
 * 👍 / 👎 on Studio's ideas, with a reason chip each. The reasons become rules in what Studio asks
 * Gemini for (the most given first). Only what the rider rates, never learned from their edits.
 */
object TasteRules {
    data class Reason(val label: String, val rule: String)

    val LIKE = listOf(
        Reason("Great start", "Open on the most exciting second, like the ideas the rider liked"),
        Reason("My words", "Build pieces around the rider's own words"),
        Reason("Right length", "Keep pieces about as long as the ones the rider liked"),
        Reason("Good pace", "Keep a steady pace: shots long enough to follow"),
    )
    val DISLIKE = listOf(
        Reason("Too long", "Make pieces shorter: cut anything that doesn't move the story"),
        Reason("Slow start", "No build-up: the first second must already be interesting"),
        Reason("Too many cuts", "Fewer cuts: let shots breathe"),
        Reason("Not my words", "Never write lines for the rider; use what they said"),
        Reason("Boring clips", "Pick the clips where something happens: speed, a lean, a reaction"),
    )

    /** The rules to send, most given first, at most [max]. Pure, unit-tested. */
    fun rules(counts: Map<String, Int>, max: Int = 6): List<String> =
        counts.filter { it.value > 0 }.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(max).map { it.key }

    fun ruleFor(label: String): String? = (LIKE + DISLIKE).firstOrNull { it.label == label }?.rule
}

/** The ratings, kept on the phone: each rule and how often it was given, and each idea's thumb. */
class IdeaTaste(context: Context) {
    private val prefs = context.getSharedPreferences("idea-taste", Context.MODE_PRIVATE)

    private fun counts(): Map<String, Int> = runCatching {
        val o = JSONObject(prefs.getString("rules", "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.getInt(it) }
    }.getOrDefault(emptyMap())

    /** +1 (liked), -1 (not), 0 (none) for an idea of a ride. */
    fun thumb(rideId: String, title: String): Int = prefs.getInt("thumb:$rideId|$title", 0)

    @Synchronized
    fun rate(rideId: String, title: String, up: Boolean, reason: String?) {
        val e = prefs.edit().putInt("thumb:$rideId|$title", if (up) 1 else -1)
        reason?.let(TasteRules::ruleFor)?.let { rule ->
            val c = counts().toMutableMap()
            c[rule] = (c[rule] ?: 0) + 1
            e.putString("rules", JSONObject(c as Map<*, *>).toString())
        }
        e.apply()
    }

    fun rules(): List<String> = TasteRules.rules(counts())
}

/** 👍 / 👎 for an idea, then a reason chip (it becomes a rule for the next ideas). */
@androidx.compose.runtime.Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
internal fun IdeaThumbs(rideId: String, title: String, said: (String) -> Unit) {
    val c = com.ridetrack.app.ui.appContainer()
    var thumb by androidx.compose.runtime.remember(rideId, title) { androidx.compose.runtime.mutableIntStateOf(c.ideaTaste.thumb(rideId, title)) }
    var asking by androidx.compose.runtime.remember(rideId, title) { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(vertical = 6.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.Text("Good idea?", style = com.ridetrack.app.ui.theme.RtType.body, color = com.ridetrack.app.ui.theme.RtColors.TextSecondary)
            listOf(true to "👍", false to "👎").forEach { (up, e) ->
                val on = thumb == (if (up) 1 else -1)
                androidx.compose.material3.Text(
                    e, style = com.ridetrack.app.ui.theme.RtType.title,
                    modifier = androidx.compose.ui.Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                        .background(if (on) com.ridetrack.app.ui.theme.RtColors.PrimaryContainer else com.ridetrack.app.ui.theme.RtColors.Surface)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (up) "Good idea" else "Not for me") { asking = up }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
        asking?.let { up ->
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                (if (up) TasteRules.LIKE else TasteRules.DISLIKE).forEach { r ->
                    androidx.compose.material3.Text(
                        r.label, style = com.ridetrack.app.ui.theme.RtType.caption, color = com.ridetrack.app.ui.theme.RtColors.TextPrimary,
                        modifier = androidx.compose.ui.Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                            .border(1.dp, com.ridetrack.app.ui.theme.RtColors.Outline, androidx.compose.foundation.shape.RoundedCornerShape(50))
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                c.ideaTaste.rate(rideId, title, up, r.label); thumb = if (up) 1 else -1; asking = null
                                said("Thanks: Studio's next ideas will keep that in mind")
                            }.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
