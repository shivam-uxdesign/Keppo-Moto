package com.ridetrack.app.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** The Adjust card's tabs. */
internal val ADJUST_TABS = listOf("Adjust", "Warmth", "Colours", "Look", "Tones", "Curves")

/** One slider of the card: its name, how it reads and writes an [Adjust], and its range (−1..1 or 0..1). */
private class Knob(val label: String, val get: (Adjust) -> Float, val set: (Adjust, Float) -> Adjust, val signed: Boolean = true)

private val ADJUST_KNOBS = listOf(
    Knob("Brightness", { it.brightness }, { a, v -> a.copy(brightness = v) }),
    Knob("Contrast", { it.contrast }, { a, v -> a.copy(contrast = v) }),
    Knob("Highlights", { it.highlights }, { a, v -> a.copy(highlights = v) }),
    Knob("Shadows", { it.shadows }, { a, v -> a.copy(shadows = v) }),
    Knob("Whites", { it.whites }, { a, v -> a.copy(whites = v) }),
    Knob("Blacks", { it.blacks }, { a, v -> a.copy(blacks = v) }),
    Knob("Clarity", { it.clarity }, { a, v -> a.copy(clarity = v) }),
    Knob("Exposure", { it.exposure }, { a, v -> a.copy(exposure = v) }),
    Knob("Saturation", { it.saturation }, { a, v -> a.copy(saturation = v) }),
    Knob("Vibrance", { it.vibrance }, { a, v -> a.copy(vibrance = v) }),
)
private val WB_KNOBS = listOf(
    Knob("Temperature", { it.temperature }, { a, v -> a.copy(temperature = v) }),
    Knob("Tint", { it.tint }, { a, v -> a.copy(tint = v) }),
)
private val STYLE_KNOBS = listOf(
    Knob("Sharpen", { it.sharpen }, { a, v -> a.copy(sharpen = v) }, signed = false),
    Knob("Vignette", { it.vignette }, { a, v -> a.copy(vignette = v) }),
    Knob("Fade", { it.fade }, { a, v -> a.copy(fade = v) }, signed = false),
    Knob("Noise reduction", { it.noise }, { a, v -> a.copy(noise = v) }, signed = false),
)

/** What the Adjust card does to the Reel; the editor makes each an undoable step. */
internal class AdjustActions(
    /** A change while dragging (one undo step at [end]). */
    val drag: (f: (Adjust) -> Adjust) -> Unit,
    val end: (label: String) -> Unit,
    /** A change in one go. */
    val set: (label: String, f: (Adjust) -> Adjust) -> Unit,
    val savePreset: () -> Unit,
    val deletePreset: (AdjustPreset) -> Unit,
)

/**
 * The Adjust card's body for [tab]: tap a name, then turn the dial under it (a buzz at 0). A dot
 * marks names that are changed; tapping a selected name again sets it back to 0.
 */
@Composable
internal fun AdjustCardBody(tab: String, a: Adjust, presets: List<AdjustPreset>, act: AdjustActions) {
    val haptic = LocalHapticFeedback.current
    when (tab) {
        "Adjust" -> {
            // Presets: the rider's own saved sets, and saving this one.
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("+ Save preset", false, enabled = !a.plain) { act.savePreset() }
                presets.forEach { p -> Chip(p.name, a == p.adjust, onLong = { act.deletePreset(p) }) { act.set("Preset: ${p.name}") { p.adjust } } }
                Chip("Reset all", false, enabled = !a.plain) { act.set("Reset adjustments") { Adjust() } }
            }
            if (presets.isNotEmpty()) Text("Hold a preset to delete it.", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(10.dp))
            Knobs(ADJUST_KNOBS, a, act)
        }
        "Warmth" -> Knobs(WB_KNOBS, a, act)
        "Look" -> Knobs(STYLE_KNOBS, a, act)
        "Colours" -> {
            var colour by remember { mutableIntStateOf(0) }
            var part by remember { mutableIntStateOf(1) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HslColour.entries.forEachIndexed { i, c ->
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(Color(c.argb))
                            .border(if (i == colour) 3.dp else 0.dp, if (i == colour) Color.White else Color.Transparent, CircleShape)
                            .clickable(role = Role.RadioButton, onClickLabel = c.label) { colour = i },
                        contentAlignment = Alignment.Center,
                    ) { if (!a.hsl[i].plain) Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White)) }
                }
            }
            Spacer(Modifier.height(8.dp))
            val parts = listOf("Hue", "Saturation", "Luminance")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { parts.forEachIndexed { k, p -> Chip(p, k == part) { part = k } } }
            Spacer(Modifier.height(8.dp))
            val sh = a.hsl[colour]
            val v = when (part) { 0 -> sh.hue; 1 -> sh.sat; else -> sh.lum }
            fun with(x: Adjust, nv: Float): Adjust = x.copy(hsl = x.hsl.mapIndexed { i, h -> if (i != colour) h else when (part) { 0 -> h.copy(hue = nv); 1 -> h.copy(sat = nv); else -> h.copy(lum = nv) } })
            val name = "${HslColour.entries[colour].label} ${parts[part].lowercase()}"
            PrecisionDial(v * 100f, -100f..100f, 0.25f, { "${it.roundToInt()}" }, snaps = listOf(0f), onChange = { nv -> act.drag { x -> with(x, nv / 100f) } }, onEnd = { act.end(name) })
        }
        "Tones" -> {
            var which by remember { mutableIntStateOf(1) }
            val names = listOf("Shadows", "Mid-tones", "Highlights")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { names.forEachIndexed { k, n -> Chip(n, k == which) { which = k } } }
            Spacer(Modifier.height(8.dp))
            val w = when (which) { 0 -> a.shadowWheel; 1 -> a.midWheel; else -> a.highlightWheel }
            fun with(x: Adjust, nw: ColourWheel) = when (which) { 0 -> x.copy(shadowWheel = nw); 1 -> x.copy(midWheel = nw); else -> x.copy(highlightWheel = nw) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                WheelPad(w, onChange = { h, amt -> act.drag { x -> with(x, w.copy(hue = h, amount = amt)) } }, onEnd = { act.end("${names[which]} colour") })
                Column(Modifier.fillMaxWidth()) {
                    Text("Lighter or darker", style = RtType.caption, color = RtColors.TextSecondary)
                    PrecisionDial(w.lum * 100f, -100f..100f, 0.25f, { "${it.roundToInt()}" }, snaps = listOf(0f), onChange = { nv -> act.drag { x -> with(x, (when (which) { 0 -> x.shadowWheel; 1 -> x.midWheel; else -> x.highlightWheel }).copy(lum = nv / 100f)) } }, onEnd = { act.end("${names[which]} light") })
                    Spacer(Modifier.height(6.dp))
                    Chip("Reset", false, enabled = !w.plain) { act.set("Reset ${names[which].lowercase()}") { x -> with(x, ColourWheel()) } }
                }
            }
        }
        else -> {
            var ch by remember { mutableStateOf(CurveChannel.RGB) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CurveChannel.entries.forEach { c -> Chip(c.label, c == ch) { ch = c } }
                Chip("Reset", false, enabled = a.curves[ch].orEmpty().isNotEmpty()) { act.set("Reset ${ch.label} curve") { x -> x.copy(curves = x.curves - ch) } }
            }
            Spacer(Modifier.height(8.dp))
            CurveEditor(
                a.curves[ch].orEmpty(), ch,
                onChange = { pts -> act.drag { x -> x.copy(curves = x.curves + (ch to pts)) } },
                onEnd = { act.end("${ch.label} curve") },
                onSet = { label, pts -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); act.set(label) { x -> x.copy(curves = if (pts.isEmpty()) x.curves - ch else x.curves + (ch to pts)) } },
            )
            Text("Tap to add a point, drag it, double-tap it to take it away.", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun Knobs(knobs: List<Knob>, a: Adjust, act: AdjustActions) {
    var sel by remember(knobs) { mutableIntStateOf(0) }
    val k = knobs[sel.coerceIn(0, knobs.lastIndex)]
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        knobs.forEachIndexed { i, kn ->
            val v = kn.get(a)
            Chip(if (v != 0f) "${kn.label} ${(v * 100).roundToInt()}" else kn.label, i == sel, dot = v != 0f) {
                // Tapping the selected one again sets it back to 0.
                if (i == sel && v != 0f) act.set("Reset ${kn.label.lowercase()}") { x -> kn.set(x, 0f) } else sel = i
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    val lo = if (k.signed) -100f else 0f
    PrecisionDial(k.get(a) * 100f, lo..100f, 0.25f, { "${it.roundToInt()}" }, snaps = listOf(0f), onChange = { nv -> act.drag { x -> k.set(x, nv / 100f) } }, onEnd = { act.end(k.label) })
}

@Composable
private fun Chip(label: String, on: Boolean, enabled: Boolean = true, dot: Boolean = false, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLong)
    Row(
        Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) RtColors.Primary.copy(alpha = 0.18f) else RtColors.SurfaceRaised)
            .border(1.dp, if (on) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(16.dp))
            .then(if (!enabled) Modifier else if (onLong != null) Modifier.pointerInput(label) { detectTapGestures(onTap = { click() }, onLongPress = { long?.invoke() }) } else Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) Box(Modifier.padding(end = 5.dp).size(5.dp).clip(CircleShape).background(RtColors.Primary))
        Text(label, style = RtType.button, color = if (!enabled) RtColors.TextTertiary else if (on) RtColors.TextPrimary else RtColors.TextSecondary)
    }
}

/** A colour wheel: drag from the centre toward a colour (further = stronger); a buzz back at the centre. */
@Composable
private fun WheelPad(w: ColourWheel, onChange: (hue: Float, amount: Float) -> Unit, onEnd: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val change by rememberUpdatedState(onChange)
    val end by rememberUpdatedState(onEnd)
    val hues = remember { (0..6).map { i -> AdjustShader.hueRgb(i * 60f).let { (r, g, b) -> Color(r, g, b) } } }
    Canvas(
        Modifier.size(120.dp).pointerInput(Unit) {
            fun at(p: Offset) {
                val cx = size.width / 2f; val cy = size.height / 2f
                val dx = p.x - cx; val dy = p.y - cy
                val amt = (hypot(dx, dy) / cx).coerceIn(0f, 1f).let { if (it < 0.06f) 0f else it }
                // Screen angles turn clockwise from the right; hues go round the same way.
                val hue = ((Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 360f) % 360f)
                change(hue, amt)
            }
            detectDragGestures(onDragStart = { at(it) }, onDragEnd = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); end() }, onDragCancel = { end() }) { ch, _ -> ch.consume(); at(ch.position) }
        },
    ) {
        val r = size.minDimension / 2f
        drawCircle(Brush.sweepGradient(hues, center), r)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF8A8A8A), Color(0x008A8A8A)), center, r), r)
        drawCircle(Color.White.copy(alpha = 0.6f), r, style = Stroke(1.dp.toPx()))
        val a = Math.toRadians(w.hue.toDouble())
        val p = Offset(center.x + (cos(a) * r * w.amount).toFloat(), center.y + (sin(a) * r * w.amount).toFloat())
        drawCircle(Color.Black, 8.dp.toPx(), p)
        drawCircle(Color.White, 6.dp.toPx(), p)
    }
}

/** The tone curve for one channel: tap to add a point, drag one, double-tap one to remove it. */
@Composable
private fun CurveEditor(pts: List<CurvePoint>, ch: CurveChannel, onChange: (List<CurvePoint>) -> Unit, onEnd: () -> Unit, onSet: (String, List<CurvePoint>) -> Unit) {
    val now by rememberUpdatedState(pts)
    val change by rememberUpdatedState(onChange)
    val end by rememberUpdatedState(onEnd)
    val set by rememberUpdatedState(onSet)
    var dragging by remember { mutableIntStateOf(-1) }
    val ink = when (ch) { CurveChannel.RGB -> Color.White; CurveChannel.R -> Color(0xFFEF5350); CurveChannel.G -> Color(0xFF66BB6A); CurveChannel.B -> Color(0xFF42A5F5) }
    val grid = RtColors.Hairline
    val table = remember(pts) { Adjusts.curve(pts) }
    Canvas(
        Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0E1013))
            .pointerInput(ch) {
                fun norm(o: Offset) = CurvePoint((o.x / size.width).coerceIn(0f, 1f), (1f - o.y / size.height).coerceIn(0f, 1f))
                detectTapGestures(
                    onTap = { o ->
                        val p = norm(o)
                        if (Adjusts.pointNear(now, p.x, p.y, 0.08f) < 0) set("Curve point", (now + p).sortedBy { it.x })
                    },
                    onDoubleTap = { o ->
                        val p = norm(o)
                        val k = Adjusts.pointNear(now, p.x, p.y, 0.1f)
                        if (k >= 0) set("Remove curve point", now.filterIndexed { i, _ -> i != k })
                    },
                )
            }
            .pointerInput(ch) {
                fun norm(o: Offset) = CurvePoint((o.x / size.width).coerceIn(0f, 1f), (1f - o.y / size.height).coerceIn(0f, 1f))
                detectDragGestures(
                    onDragStart = { o ->
                        val p = norm(o)
                        dragging = Adjusts.pointNear(now, p.x, p.y, 0.1f)
                        // Dragging where there's no point starts one there.
                        if (dragging < 0) { val list = (now + p).sortedBy { it.x }; change(list); dragging = list.indexOf(p) }
                    },
                    onDragEnd = { dragging = -1; end() },
                    onDragCancel = { dragging = -1; end() },
                ) { c, _ ->
                    c.consume()
                    val k = dragging
                    if (k in now.indices) {
                        val p = norm(c.position)
                        // A point stays between its neighbours.
                        val lo = now.getOrNull(k - 1)?.x?.plus(0.02f) ?: 0.01f
                        val hi = now.getOrNull(k + 1)?.x?.minus(0.02f) ?: 0.99f
                        change(now.mapIndexed { i, q -> if (i == k) CurvePoint(p.x.coerceIn(lo, maxOf(lo, hi)), p.y) else q })
                    }
                }
            },
    ) {
        for (i in 1..3) {
            drawLine(grid, Offset(size.width * i / 4f, 0f), Offset(size.width * i / 4f, size.height))
            drawLine(grid, Offset(0f, size.height * i / 4f), Offset(size.width, size.height * i / 4f))
        }
        drawLine(grid, Offset(0f, size.height), Offset(size.width, 0f))
        val path = Path()
        table.forEachIndexed { i, v ->
            val x = size.width * i / 255f
            val y = size.height * (1f - v)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, ink, style = Stroke(2.dp.toPx()))
        pts.forEach { p ->
            val o = Offset(size.width * p.x, size.height * (1f - p.y))
            drawCircle(Color.Black, 7.dp.toPx(), o)
            drawCircle(ink, 5.dp.toPx(), o)
        }
    }
}
