package com.ridetrack.app.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The editor's half card: a tool's own tabs along the top and Done, over the lower half while the
 * video stays in view above. [applyToTrack]: the "Apply to track" box (every item on the track).
 */
@Composable
internal fun HalfCard(
    title: String,
    tabs: List<String>,
    tab: String,
    onTab: (String) -> Unit,
    onDone: () -> Unit,
    applyToTrack: Boolean? = null,
    onApplyToTrack: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).background(RtColors.Surface)
            .pointerInput(Unit) { detectVerticalSwipeDown(onDone) },
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(RtColors.Outline))
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
            if (applyToTrack != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Checkbox) { onApplyToTrack(!applyToTrack) }.padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(applyToTrack, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = RtColors.Primary))
                    Text("Apply to track", style = RtType.caption, color = RtColors.TextSecondary)
                }
            }
            Text(
                "Done", style = RtType.button, color = RtColors.Primary,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onDone).padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        if (tabs.size > 1) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                tabs.forEach { t ->
                    val on = t == tab
                    Text(
                        t, style = RtType.button, color = if (on) RtColors.TextPrimary else RtColors.TextSecondary,
                        modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (on) RtColors.SurfaceRaised else Color.Transparent)
                            .clickable(role = Role.Tab) { onTab(t) }.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(RtColors.Hairline))
        Column(Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 300.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) { content() }
    }
}

/** A firm swipe down on the card closes it. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectVerticalSwipeDown(onDown: () -> Unit) {
    var total = 0f
    detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > 120f) onDown() }) { _, dy -> total += dy }
}

/** A choice in a card: a tile that's lit when on. */
@Composable
internal fun CardOption(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised)
            .border(if (on) 2.dp else 1.dp, if (on) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = RtType.button, color = RtColors.TextPrimary) }
}

/**
 * A precision dial: drag the ruler sideways for fine steps (a buzz at each whole step and at
 * the [snaps]); the value shows under it.
 */
@Composable
internal fun PrecisionDial(value: Float, range: ClosedFloatingPointRange<Float>, perPx: Float, label: (Float) -> String, snaps: List<Float> = emptyList(), onChange: (Float) -> Unit, onEnd: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val change by rememberUpdatedState(onChange)
    val end by rememberUpdatedState(onEnd)
    var v by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0E1013))
                .pointerInput(range, perPx) {
                    detectHorizontalDragGestures(onDragEnd = { end() }, onDragCancel = { end() }) { ch, dx ->
                        ch.consume()
                        val before = v
                        var nv = (v - dx * perPx).coerceIn(range.start, range.endInclusive)
                        snaps.firstOrNull { abs(it - nv) < perPx * 6 }?.let { s -> nv = s; if (before != s) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        v = nv
                        change(nv)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // The ruler slides under a fixed centre mark: a tick every 12 px, a long one every fifth.
            val mark = RtColors.Primary
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(52.dp)) {
                val step = 12.dp.toPx()
                val shift = (v / perPx) % (step * 5)
                var x = size.width / 2 - shift - step * 40
                var i = 0
                while (x < size.width + step) {
                    if (x > -step) {
                        val long = ((i % 5) + 5) % 5 == 0
                        val h = if (long) 22.dp.toPx() else 12.dp.toPx()
                        drawLine(Color(if (long) 0xFFB8BEC6 else 0xFF6B7179), androidx.compose.ui.geometry.Offset(x, (size.height - h) / 2), androidx.compose.ui.geometry.Offset(x, (size.height + h) / 2), strokeWidth = if (long) 2f else 1.5f)
                    }
                    x += step; i++
                }
                drawLine(mark, androidx.compose.ui.geometry.Offset(size.width / 2, 6.dp.toPx()), androidx.compose.ui.geometry.Offset(size.width / 2, size.height - 6.dp.toPx()), strokeWidth = 3.dp.toPx())
            }
        }
        Text(label(v), style = RtType.caption, color = RtColors.TextPrimary, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
    }
}

/** The Text card's tabs. */
internal val TEXT_TABS = listOf("Type", "Font", "Colour", "Effects", "Background", "Animation", "Align")

/**
 * The selected text's card: font, colour, effect and opacity, background (look), animation and
 * alignment, each changed live on the video. [edit] changes it (or the whole track) as one undo
 * step; [onType] opens the keyboard to change the words.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TextCardBody(t: TextItem, vibe: Vibe, tab: String, edit: (label: String, f: (TextItem) -> TextItem) -> Unit, onOpacity: (Float) -> Unit, onOpacityEnd: () -> Unit, onType: () -> Unit) {
    when (tab) {
        "Type" -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("“${t.text}”", style = RtType.body, color = RtColors.TextPrimary)
            CardOption("Change the words", false, Modifier.fillMaxWidth(), onClick = onType)
        }
        "Font" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fontChoices(vibe).forEach { f ->
                Box(
                    Modifier.width(150.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised)
                        .border(if (t.font == f) 2.dp else 1.dp, if (t.font == f) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(10.dp))
                        .clickable(role = Role.RadioButton) { edit("Font") { it.copy(font = f) } },
                    contentAlignment = Alignment.Center,
                ) { Text(f.label, style = RtType.body.copy(fontFamily = fontFamilyOf(f) ?: RtType.body.fontFamily, fontSize = 17.sp), color = RtColors.TextPrimary) }
            }
        }
        "Colour" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ColourDots(t.color) { c -> edit("Text colour") { it.copy(color = c) } }
            Text("The first is the look's own; then the style's and the brand's colours.", style = RtType.caption, color = RtColors.TextTertiary)
        }
        "Effects" -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextEffect.entries.forEach { e -> CardOption(e.label, t.effect == e, Modifier.width(150.dp)) { edit("Text effect: ${e.label}") { TextTools.effect(it, e) } } }
            }
            var op by remember(t.id) { mutableFloatStateOf(t.opacity) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Opacity", style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.width(80.dp))
                Slider(op, { op = it; onOpacity(it) }, Modifier.weight(1f), valueRange = 0.1f..1f, onValueChangeFinished = onOpacityEnd, colors = SliderDefaults.colors(thumbColor = RtColors.Primary, activeTrackColor = RtColors.Primary))
                Text("${(op * 100).roundToInt()}%", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.width(44.dp))
            }
            if (t.effect != TextEffect.NONE && t.look == TextLook.STYLE) Text("Effects use letters of their own: the look is Plain.", style = RtType.caption, color = RtColors.TextTertiary)
            CardOption(if (t.behind) "✓ Behind the rider" else "Behind the rider", t.behind, Modifier.fillMaxWidth()) { edit(if (t.behind) "Text in front" else "Text behind the rider") { it.copy(behind = !it.behind) } }
            if (t.behind) Text("Shows behind you on clips with a cutout (Cutout tool); in front elsewhere.", style = RtType.caption, color = RtColors.TextTertiary)
        }
        "Background" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextLook.entries.forEach { l -> CardOption(if (l == TextLook.STYLE) "Style's own" else l.label, t.look == l, Modifier.width(150.dp)) { edit("Text look: ${l.label}") { it.copy(look = l) } } }
        }
        "Animation" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Comes in", style = RtType.caption, color = RtColors.TextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TextAnim.entries.forEach { a -> CardOption(a.label, t.animIn == a) { edit("Text in: ${a.label}") { it.copy(animIn = a) } } }
            }
            Text("Goes out", style = RtType.caption, color = RtColors.TextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TextAnim.entries.forEach { a -> CardOption(a.label, t.animOut == a) { edit("Text out: ${a.label}") { it.copy(animOut = a) } } }
            }
        }
        "Align" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextAlignment.entries.forEach { a -> CardOption(a.label, t.align == a, Modifier.weight(1f)) { edit("Align ${a.label.lowercase(Locale.getDefault())}") { it.copy(align = a) } } }
        }
    }
}

/** Where something sits: size, turn, left–right and up–down, each on a precision dial. */
internal val TRANSFORM_TABS = listOf("Size", "Rotate", "Left–right", "Up–down")

@Composable
internal fun TransformBody(tab: String, size: Float, rotation: Float, x: Float, y: Float, onSize: (Float) -> Unit, onRotate: (Float) -> Unit, onX: (Float) -> Unit, onY: (Float) -> Unit, onEnd: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (tab) {
            "Size" -> PrecisionDial(size, 0.4f..3f, 0.004f, { String.format(Locale.US, "%.2f×", it) }, listOf(1f), onSize, onEnd)
            "Rotate" -> PrecisionDial(rotation, -180f..180f, 0.25f, { "${it.roundToInt()}°" }, listOf(-90f, 0f, 90f), onRotate, onEnd)
            "Left–right" -> PrecisionDial(x, 0.05f..0.95f, 0.0015f, { "X ${(it * 100).roundToInt()}" }, listOf(0.5f), onX, onEnd)
            else -> PrecisionDial(y, 0.05f..0.95f, 0.0015f, { "Y ${(it * 100).roundToInt()}" }, listOf(0.5f), onY, onEnd)
        }
        Spacer(Modifier.height(2.dp))
        Text("Drag the dial for fine steps; it clicks at the middle and at level. On the video, drag and pinch.", style = RtType.caption, color = RtColors.TextTertiary)
    }
}
