package com.ridetrack.app.studio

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

internal val CUTOUT_TABS = listOf("Auto", "Custom", "Background", "Text behind")

/** Finding the rider on a clip: working (with how far), or a note on how it went. */
internal data class CutoutWork(val working: Boolean, val progress: Float = 0f, val note: String? = null)

internal class CutoutActions(
    /** Changes this clip's cutout (null = none) as one undo step. */
    val set: (label: String, f: (Cutout?) -> Cutout?) -> Unit,
    /** The same on every clip. */
    val setAll: (label: String, f: (Cutout?) -> Cutout?) -> Unit,
    val behind: (textId: String, on: Boolean) -> Unit,
    /** Find the rider on this clip (Auto). */
    val find: () -> Unit,
    /** Follow [box] through this clip (Custom). */
    val follow: (CutBox) -> Unit,
)

private val CUT_COLOURS = listOf(0xFF14161A.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2B544.toInt(), 0xFF2563EB.toInt(), 0xFF16A34A.toInt(), 0xFFDC2626.toInt(), 0xFF7C3AED.toInt())

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CutoutCardBody(
    tab: String,
    cut: Cutout?,
    work: CutoutWork?,
    /** The clip's picture at the playhead, for drawing a Custom box on; [stillMs]: when in the clip. */
    still: Bitmap?,
    stillMs: Long,
    texts: List<TextItem>,
    act: CutoutActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        work?.let { w ->
            if (w.working) {
                Text(if (cut?.mode == CutoutMode.CUSTOM) "Following it… ${(w.progress * 100).toInt()}%" else "Finding the rider… ${(w.progress * 100).toInt()}%", style = RtType.caption, color = RtColors.TextSecondary)
                LinearProgressIndicator(progress = { w.progress }, Modifier.fillMaxWidth(), color = RtColors.Primary)
            } else {
                w.note?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary) }
            }
        }
        when (tab) {
            "Auto" -> {
                val on = cut?.mode == CutoutMode.AUTO
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Cut out the rider", style = RtType.body, color = RtColors.TextPrimary)
                        Text("The phone finds the person in this clip", style = RtType.caption, color = RtColors.TextSecondary)
                    }
                    Switch(on, onCheckedChange = { v ->
                        act.set(if (v) "Cutout on" else "Cutout off") { c -> if (v) (c ?: Cutout()).copy(mode = CutoutMode.AUTO) else null }
                        if (v) act.find()
                    }, colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardOption("Every clip", false, Modifier.weight(1f)) { act.setAll("Cutout on every clip") { c -> (c ?: cut ?: Cutout()).copy(mode = CutoutMode.AUTO) } }
                    CardOption("No clip", false, Modifier.weight(1f)) { act.setAll("Cutout off") { null } }
                }
                Text("Auto is new: check it on your clips. If it misses you, try Custom.", style = RtType.caption, color = RtColors.TextTertiary)
            }
            "Custom" -> CustomBox(cut, still, stillMs, act)
            "Background" -> {
                if (cut == null) Text("Turn the cutout on first (Auto or Custom).", style = RtType.caption, color = RtColors.TextTertiary)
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
                Text("Text here goes behind the rider on clips with a cutout.", style = RtType.caption, color = RtColors.TextSecondary)
                if (texts.isEmpty()) Text("No text on this clip yet: add some with Text.", style = RtType.caption, color = RtColors.TextTertiary)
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

/** Draw a box round what to keep on the clip's picture; "Follow it" tracks it through the clip. */
@Composable
private fun CustomBox(cut: Cutout?, still: Bitmap?, stillMs: Long, act: CutoutActions) {
    var drawn by remember(cut?.box) { mutableStateOf(cut?.box) }
    Text("Drag a box round what to keep. It follows it through the clip.", style = RtType.caption, color = RtColors.TextSecondary)
    if (still == null) {
        Text("Getting the picture…", style = RtType.caption, color = RtColors.TextTertiary)
        return
    }
    Box(
        Modifier.fillMaxWidth(0.6f).aspectRatio(still.width / still.height.toFloat()).clip(RoundedCornerShape(10.dp)),
    ) {
        Image(still.asImageBitmap(), contentDescription = "The clip at the playhead", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        var from by remember { mutableStateOf(Offset.Zero) }
        Canvas(
            Modifier.fillMaxSize().pointerInput(stillMs) {
                detectDragGestures(
                    onDragStart = { o -> from = o; drawn = null },
                    onDragEnd = {},
                ) { c, _ ->
                    c.consume()
                    val to = c.position
                    val x0 = minOf(from.x, to.x).coerceIn(0f, size.width.toFloat()) / size.width
                    val y0 = minOf(from.y, to.y).coerceIn(0f, size.height.toFloat()) / size.height
                    val x1 = maxOf(from.x, to.x).coerceIn(0f, size.width.toFloat()) / size.width
                    val y1 = maxOf(from.y, to.y).coerceIn(0f, size.height.toFloat()) / size.height
                    drawn = CutBox(stillMs, x0, y0, (x1 - x0).coerceAtLeast(0.02f), (y1 - y0).coerceAtLeast(0.02f))
                }
            },
        ) {
            drawn?.let { b ->
                val tl = Offset(b.x * size.width, b.y * size.height)
                val sz = Size(b.w * size.width, b.h * size.height)
                drawRect(Color.Black.copy(alpha = 0.45f), Offset.Zero, Size(size.width, tl.y))
                drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, tl.y + sz.height), Size(size.width, size.height - tl.y - sz.height))
                drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, tl.y), Size(tl.x, sz.height))
                drawRect(Color.Black.copy(alpha = 0.45f), Offset(tl.x + sz.width, tl.y), Size(size.width - tl.x - sz.width, sz.height))
                drawRect(Color(0xFFF2B544), tl, sz, style = Stroke(2.dp.toPx()))
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CardOption(if (cut?.mode == CutoutMode.CUSTOM && cut.track.isNotEmpty()) "Follow it again" else "Follow it", false, Modifier.weight(1f)) {
            drawn?.let { b -> act.set("Custom cutout") { c -> (c ?: Cutout()).copy(mode = CutoutMode.CUSTOM, box = b, track = emptyList()) }; act.follow(b) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Find the edges inside it", style = RtType.body, color = RtColors.TextPrimary)
            Text("Off: a soft oval the box's size", style = RtType.caption, color = RtColors.TextSecondary)
        }
        Switch(cut?.edges ?: true, onCheckedChange = { v -> act.set(if (v) "Edges on" else "Edges off") { c -> c?.copy(edges = v) }; if (v) act.find() }, colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary), enabled = cut?.mode == CutoutMode.CUSTOM)
    }
    Box(Modifier.height(4.dp).padding(0.dp))
}
