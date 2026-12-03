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
    /** Custom: the box drawn on the video ([CustomCanvas]), and whether the picture to draw on is ready. */
    drawn: CutBox?,
    stillReady: Boolean,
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
            "Custom" -> CustomBox(cut, drawn, stillReady, act)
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

/** Custom's controls; the box itself is drawn on the video above the card ([CustomCanvas]). */
@Composable
private fun CustomBox(cut: Cutout?, drawn: CutBox?, stillReady: Boolean, act: CutoutActions) {
    Text(
        if (!stillReady) "Getting the picture…" else if (drawn == null) "Drag a box on the video round what to keep." else "Follow it to keep it through the clip, or drag again.",
        style = RtType.caption, color = RtColors.TextSecondary,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CardOption(if (cut?.mode == CutoutMode.CUSTOM && cut.track.isNotEmpty()) "Follow it again" else "Follow it", false, Modifier.weight(1f).alpha(if (drawn == null) 0.4f else 1f)) {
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

/**
 * The clip's picture at the playhead filling the video, to draw Custom's box on (drawing here never
 * plays, pauses or closes anything). [drawn] is in the picture's terms (0..1, upright).
 */
@Composable
internal fun CustomCanvas(still: Bitmap, stillMs: Long, drawn: CutBox?, onDrawn: (CutBox?) -> Unit, modifier: Modifier = Modifier) {
    val now by androidx.compose.runtime.rememberUpdatedState(onDrawn)
    Box(modifier.background(Color.Black)) {
        var from by remember { mutableStateOf(Offset.Zero) }
        Canvas(
            Modifier.fillMaxSize().pointerInput(stillMs, still) {
                // Where the picture sits, fitted inside.
                fun fit(): Pair<Offset, Size> {
                    val k = minOf(size.width / still.width.toFloat(), size.height / still.height.toFloat())
                    val sz = Size(still.width * k, still.height * k)
                    return Offset((size.width - sz.width) / 2, (size.height - sz.height) / 2) to sz
                }
                detectDragGestures(onDragStart = { o -> from = o; now(null) }) { c, _ ->
                    c.consume()
                    val (o, sz) = fit()
                    fun ux(x: Float) = ((x - o.x) / sz.width).coerceIn(0f, 1f)
                    fun uy(y: Float) = ((y - o.y) / sz.height).coerceIn(0f, 1f)
                    val to = c.position
                    val x0 = minOf(ux(from.x), ux(to.x)); val x1 = maxOf(ux(from.x), ux(to.x))
                    val y0 = minOf(uy(from.y), uy(to.y)); val y1 = maxOf(uy(from.y), uy(to.y))
                    now(CutBox(stillMs, x0, y0, (x1 - x0).coerceAtLeast(0.02f), (y1 - y0).coerceAtLeast(0.02f)))
                }
            },
        ) {
            val k = minOf(size.width / still.width, size.height / still.height)
            val sz = Size(still.width * k, still.height * k)
            val o = Offset((size.width - sz.width) / 2, (size.height - sz.height) / 2)
            drawImage(still.asImageBitmap(), dstOffset = androidx.compose.ui.unit.IntOffset(o.x.toInt(), o.y.toInt()), dstSize = androidx.compose.ui.unit.IntSize(sz.width.toInt(), sz.height.toInt()))
            drawn?.let { b ->
                val tl = Offset(o.x + b.x * sz.width, o.y + b.y * sz.height)
                val bs = Size(b.w * sz.width, b.h * sz.height)
                val dim = Color.Black.copy(alpha = 0.45f)
                drawRect(dim, o, Size(sz.width, tl.y - o.y))
                drawRect(dim, Offset(o.x, tl.y + bs.height), Size(sz.width, o.y + sz.height - tl.y - bs.height))
                drawRect(dim, Offset(o.x, tl.y), Size(tl.x - o.x, bs.height))
                drawRect(dim, Offset(tl.x + bs.width, tl.y), Size(o.x + sz.width - tl.x - bs.width, bs.height))
                drawRect(Color(0xFFF2B544), tl, bs, style = Stroke(2.dp.toPx()))
            }
        }
    }
}
