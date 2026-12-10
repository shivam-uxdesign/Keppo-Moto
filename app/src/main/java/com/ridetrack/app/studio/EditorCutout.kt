package com.ridetrack.app.studio

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Slider
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType

internal val CUTOUT_TABS = listOf("Cutout", "Background", "Behind you")

/** Finding the rider on a clip: working (with how far), or a note on how it went. */
internal data class CutoutWork(val working: Boolean, val progress: Float = 0f, val note: String? = null)

internal class CutoutActions(
    /** Changes this clip's cutout (null = none) as one undo step. */
    val set: (label: String, f: (Cutout?) -> Cutout?) -> Unit,
    /** The same on every clip. */
    val setAll: (label: String, f: (Cutout?) -> Cutout?) -> Unit,
    val behind: (textId: String, on: Boolean) -> Unit,
    /** Find what's in front on this clip. */
    val find: () -> Unit,
    /** The cutout's row moved among the timeline's rows (what goes behind you). */
    val row: (Int) -> Unit,
)

private val CUT_COLOURS = listOf(0xFF14161A.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2B544.toInt(), 0xFF2563EB.toInt(), 0xFF16A34A.toInt(), 0xFFDC2626.toInt(), 0xFF7C3AED.toInt())

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CutoutCardBody(
    tab: String,
    cut: Cutout?,
    work: CutoutWork?,
    /** Where the cutout's row is ([StudioPlan.cutoutRow]). */
    cutoutRow: Int,
    texts: List<TextItem>,
    act: CutoutActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        work?.let { w ->
            if (w.working) {
                Text(if (w.progress <= 0f) "Getting the finder ready…" else "Finding what's in front… ${(w.progress * 100).toInt()}%", style = RtType.caption, color = RtColors.TextSecondary)
                LinearProgressIndicator(progress = { w.progress }, Modifier.fillMaxWidth(), color = RtColors.Primary)
            } else {
                w.note?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary) }
            }
        }
        when (tab) {
            "Cutout" -> {
                val on = cut != null
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Cut out what's in front", style = RtType.body, color = RtColors.TextPrimary)
                        Text("You, the bike, anything close to the camera", style = RtType.caption, color = RtColors.TextSecondary)
                    }
                    Switch(on, onCheckedChange = { v ->
                        act.set(if (v) "Cutout on" else "Cutout off") { c -> if (v) (c ?: Cutout()) else null }
                        if (v) act.find()
                    }, colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary))
                }
                if (cut != null) {
                    var soft by remember(cut.soft) { mutableFloatStateOf(cut.soft) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Edge", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.width(44.dp))
                        Text("Sharp", style = RtType.caption, color = RtColors.TextTertiary)
                        Slider(
                            soft, { soft = it }, Modifier.weight(1f).padding(horizontal = 8.dp),
                            onValueChangeFinished = { act.set("Edge") { c -> c?.copy(soft = soft) } },
                            colors = SliderDefaults.colors(thumbColor = RtColors.Primary, activeTrackColor = RtColors.Primary),
                        )
                        Text("Soft", style = RtType.caption, color = RtColors.TextTertiary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardOption("Every clip", false, Modifier.weight(1f)) { act.setAll("Cutout on every clip") { c -> c ?: cut ?: Cutout() } }
                    CardOption("No clip", false, Modifier.weight(1f)) { act.setAll("Cutout off") { null } }
                }
                Text("Finding takes a while the first time on each clip (about 5 s for every second of clip); after that it's saved.", style = RtType.caption, color = RtColors.TextTertiary)
            }
            "Background" -> {
                if (cut == null) Text("Turn the cutout on first.", style = RtType.caption, color = RtColors.TextTertiary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CutoutBg.entries.forEach { b -> CardOption(b.label, cut?.bg == b, Modifier.width(110.dp)) { act.set("Background: ${b.label}") { c -> (c ?: Cutout()).copy(bg = b) }; if (cut == null) act.find() } }
                }
                if (cut?.bg == CutoutBg.COLOUR) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CUT_COLOURS.forEach { k ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(Color(k))
                                .border(if (cut.colour == k) 3.dp else 1.dp, if (cut.colour == k) RtColors.Primary else RtColors.Hairline, CircleShape)
                                .clickable(role = Role.RadioButton) { act.set("Background colour") { c -> c?.copy(colour = k) } },
                        )
                    }
                }
                CardOption("Same on every clip", false, Modifier.fillMaxWidth()) { act.setAll("Background on every clip") { c -> c?.copy(bg = cut?.bg ?: CutoutBg.KEEP, colour = cut?.colour ?: c.colour) } }
            }
            else -> {
                Text("What goes behind you where the cutout plays. On the timeline, drag the Cutout block up or down for the same.", style = RtType.caption, color = RtColors.TextSecondary)
                val n = CutRow.entries.size
                listOf(n to "Nothing", n - 1 to "Overlays and live numbers", n - 2 to "Text and overlays", 0 to "Everything, videos on top too").forEach { (row, label) ->
                    CardOption(label, cutoutRow == row, Modifier.fillMaxWidth()) { act.row(row) }
                }
                if (cutoutRow > CutRow.TEXT.ordinal && texts.isNotEmpty()) {
                    Text("Or just this text:", style = RtType.caption, color = RtColors.TextTertiary)
                    texts.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("“${t.text}”", style = RtType.body, color = RtColors.TextPrimary, maxLines = 1, modifier = Modifier.weight(1f))
                            Switch(t.behind, onCheckedChange = { v -> act.behind(t.id, v) }, colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary))
                        }
                    }
                }
            }
        }
    }
}
