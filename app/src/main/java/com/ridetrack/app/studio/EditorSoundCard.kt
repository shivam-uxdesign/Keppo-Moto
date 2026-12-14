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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlin.math.abs
import kotlin.math.roundToInt

/** The Sound card's tabs. */
internal val SOUND_TABS = listOf("Volume", "Lower for voice", "Fades", "Voice & engine")

/** How each ease reads in the card (Smooth first: the one new points get). */
internal val EASE_ORDER = listOf(Ease.SMOOTH to "Smooth", Ease.LINEAR to "Linear", Ease.IN to "Ease in", Ease.OUT to "Ease out", Ease.HOLD to "Hold")

private val LINE_INK = mapOf(SoundLine.VOICE to Color(0xFF7DD3FC), SoundLine.ENGINE to Color(0xFFF97316))

/** What the Sound card does; the editor makes each an undoable step. */
internal class SoundActions(
    val dragMix: (f: (TrackMix) -> TrackMix) -> Unit,
    val dragShape: (f: (SoundShape) -> SoundShape) -> Unit,
    val end: (label: String) -> Unit,
    val setMix: (label: String, f: (TrackMix) -> TrackMix) -> Unit,
    val setShape: (label: String, f: (SoundShape) -> SoundShape) -> Unit,
    val seek: (Long) -> Unit,
)

/**
 * The Sound card's body. Volume, Ducking and Fades work on every ticked track at once; Voice &
 * engine draws the two level lines on the Reel's clock.
 */
@Composable
internal fun SoundCardBody(
    tab: String,
    plan: StudioPlan,
    /** The tracks this Reel has (clip sound always). */
    kinds: List<TrackKind>,
    posMs: Long,
    act: SoundActions,
) {
    val mix = plan.mix
    val shape = plan.sound
    var ticked by remember(kinds) { mutableStateOf(kinds.toSet()) }
    @Composable
    fun Ticks(options: List<TrackKind>) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { k ->
                val on = k in ticked
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) RtColors.Primary.copy(alpha = 0.18f) else RtColors.SurfaceRaised)
                        .border(1.dp, if (on) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(16.dp))
                        .clickable(role = Role.Checkbox) { ticked = if (on && ticked.size > 1) ticked - k else ticked + k }.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text((if (on) "✓ " else "") + k.label, style = RtType.button, color = if (on) RtColors.TextPrimary else RtColors.TextSecondary) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Changes go on every ticked track.", style = RtType.caption, color = RtColors.TextTertiary)
        Spacer(Modifier.height(10.dp))
    }
    when (tab) {
        "Volume" -> {
            Ticks(kinds)
            val sel = kinds.filter { it in ticked }
            val v = sel.firstOrNull()?.let { mix.volume(it) } ?: 1f
            PrecisionDial(v * 100f, 0f..150f, 0.25f, { "${it.roundToInt()}%" }, snaps = listOf(100f, 0f), onChange = { nv -> act.dragMix { m -> SoundLines.volume(m, sel.toSet(), nv / 100f) } }, onEnd = { act.end("Volume") })
        }
        "Lower for voice" -> {
            // The voice itself never dips under the voice.
            val duckable = kinds.filter { SoundLine.of(it) != SoundLine.VOICE }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Dip while you talk", style = RtType.body, color = RtColors.TextPrimary)
                    Text("The ticked tracks go down under your voice", style = RtType.caption, color = RtColors.TextSecondary)
                }
                Switch(mix.duck, onCheckedChange = { on -> act.setMix(if (on) "Dip under voice" else "No dip under voice") { it.copy(duck = on) } }, colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary))
            }
            if (mix.duck && duckable.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    duckable.forEach { k ->
                        val on = SoundLines.ducks(shape, k)
                        Text(
                            (if (on) "✓ " else "") + k.label, style = RtType.button, color = if (on) RtColors.TextPrimary else RtColors.TextSecondary,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) RtColors.Primary.copy(alpha = 0.18f) else RtColors.SurfaceRaised)
                                .border(1.dp, if (on) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(16.dp))
                                .clickable(role = Role.Checkbox) { act.setShape(if (on) "${k.label} doesn't dip" else "${k.label} dips") { s -> SoundLines.duck(s, setOf(k), !on) } }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Dip by", style = RtType.caption, color = RtColors.TextSecondary)
                PrecisionDial(
                    SoundLines.duckDb(shape.duckLevel ?: SoundLines.DUCK_LEVEL), SoundLines.DUCK_FLOOR_DB..0f, 0.05f,
                    { db -> if (db <= SoundLines.DUCK_FLOOR_DB) "Silent" else if (db >= -0.05f) "No dip" else "%.0f dB".format(java.util.Locale.US, db) },
                    snaps = listOf(-10f),
                    onChange = { db -> act.dragShape { s -> s.copy(duckLevel = SoundLines.duckLevelOf(kotlin.math.round(db))) } },
                    onEnd = { act.end("Dip level") },
                )
                Spacer(Modifier.height(10.dp))
                val (_, back) = SoundLines.duckRamps(shape)
                Text("Comes back after you stop talking", style = RtType.caption, color = RtColors.TextSecondary)
                PrecisionDial(
                    back.toFloat(), SoundLines.DUCK_BACK_MS.first.toFloat()..SoundLines.DUCK_BACK_MS.last.toFloat(), 2f,
                    { ms -> (if (ms < 250f) "Fast · " else if (ms > 600f) "Slow · " else "") + "%.1f s".format(java.util.Locale.US, ms / 1000f) },
                    snaps = listOf(SoundLines.DUCK_BACK_SUGGESTED.toFloat()),
                    onChange = { ms -> act.dragShape { s -> s.copy(duckBackMs = ((ms / 10f).roundToInt() * 10L).coerceIn(SoundLines.DUCK_BACK_MS)) } },
                    onEnd = { act.end("Dip comes back") },
                )
                Text(
                    if (shape.duckBackMs == null) "Now: 0.15 s down and up, as before. 0.4 s suits talking over the engine." else "Goes down in 0.08 s so your first word isn't dipped.",
                    style = RtType.caption, color = RtColors.TextTertiary,
                )
            }
        }
        "Fades" -> {
            Ticks(kinds)
            val first = kinds.firstOrNull { it in ticked }
            val sel = ticked
            Text("Fade in at the start", style = RtType.caption, color = RtColors.TextSecondary)
            PrecisionDial(((first?.let { shape.fadeIn[it] } ?: 0L) / 1000f), 0f..5f, 0.01f, { "%.1f s".format(java.util.Locale.US, it) }, snaps = listOf(0f, 1f), onChange = { nv -> act.dragShape { s -> SoundLines.fades(s, sel, (nv * 1000).toLong(), null) } }, onEnd = { act.end("Fade in") })
            Spacer(Modifier.height(10.dp))
            Text("Fade out at the end", style = RtType.caption, color = RtColors.TextSecondary)
            PrecisionDial(((first?.let { shape.fadeOut[it] } ?: 0L) / 1000f), 0f..5f, 0.01f, { "%.1f s".format(java.util.Locale.US, it) }, snaps = listOf(0f, 1f), onChange = { nv -> act.dragShape { s -> SoundLines.fades(s, sel, null, (nv * 1000).toLong()) } }, onEnd = { act.end("Fade out") })
        }
        else -> VoiceEngineGraph(plan, posMs, act)
    }
}

/**
 * The voice and engine lines on the Reel's clock. Tap to add a point to the chosen line, drag a
 * point to move it (it snaps to the playhead and to the other line's points, with a buzz), tap a
 * point to choose it (its ease and Delete show under the graph). Drag the clip strip above to move
 * through the Reel; ‹ › step a frame.
 */
@Composable
private fun VoiceEngineGraph(plan: StudioPlan, posMs: Long, act: SoundActions) {
    val haptic = LocalHapticFeedback.current
    val total = plan.totalMs.coerceAtLeast(1)
    var line by remember { mutableStateOf(SoundLine.ENGINE) }
    var picked by remember { mutableIntStateOf(-1) }
    val shape = plan.sound
    val pts = shape.lines[line].orEmpty()
    val now by rememberUpdatedState(shape)
    val pos by rememberUpdatedState(posMs)
    val lineNow by rememberUpdatedState(line)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        SoundLine.entries.forEach { l ->
            val on = l == line
            Row(
                Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) RtColors.SurfaceRaised else Color.Transparent)
                    .border(1.dp, if (on) LINE_INK.getValue(l) else RtColors.Hairline, RoundedCornerShape(16.dp))
                    .clickable(role = Role.RadioButton) { line = l; picked = -1 }.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(LINE_INK.getValue(l)))
                Text(" ${l.label}", style = RtType.button, color = RtColors.TextPrimary)
            }
        }
        Spacer(Modifier.weight(1f))
        Text("‹", style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Back a frame") { act.seek((pos - FRAME_MS).coerceAtLeast(0)) }.padding(horizontal = 10.dp, vertical = 4.dp))
        Text("›", style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "On a frame") { act.seek((pos + FRAME_MS).coerceAtMost(total)) }.padding(horizontal = 10.dp, vertical = 4.dp))
    }
    Spacer(Modifier.height(6.dp))
    // The clips as a strip: drag it to move through the Reel.
    val starts = remember(plan) { TimelineEdits.starts(plan) }
    Canvas(
        Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(6.dp))
            .pointerInput(total) {
                detectDragGestures(onDragStart = { o -> act.seek((o.x / size.width * total).toLong().coerceIn(0, total)) }) { c, _ -> c.consume(); act.seek((c.position.x / size.width * total).toLong().coerceIn(0, total)) }
            }
            .pointerInput(total) { detectTapGestures { o -> act.seek((o.x / size.width * total).toLong().coerceIn(0, total)) } },
    ) {
        plan.segments.forEachIndexed { i, seg ->
            val x0 = size.width * starts[i] / total
            val x1 = size.width * (starts[i] + seg.durMs) / total
            drawRect(if (i % 2 == 0) Color(0xFF2B3540) else Color(0xFF36424F), Offset(x0, 0f), Size(x1 - x0, size.height))
            if (seg is ClipSegment && seg.lines.isNotEmpty()) drawRect(Color(0x6638BDF8), Offset(x0, size.height * 0.7f), Size(x1 - x0, size.height * 0.3f))
        }
        val px = size.width * pos / total
        drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), 2.dp.toPx())
    }
    Spacer(Modifier.height(6.dp))
    val other = shape.lines[if (line == SoundLine.VOICE) SoundLine.ENGINE else SoundLine.VOICE].orEmpty()
    var drag by remember { mutableIntStateOf(-1) }
    var snapped by remember { mutableStateOf<Long?>(null) }
    Canvas(
        Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0E1013))
            .pointerInput(total) {
                fun ms(x: Float) = (x / size.width * total).toLong().coerceIn(0, total)
                fun lvl(y: Float) = ((1f - y / size.height) * TOP).coerceIn(0f, TOP)
                detectTapGestures { o ->
                    val list = now.lines[lineNow].orEmpty()
                    val near = list.indices.minByOrNull { abs(size.width * list[it].atMs / total - o.x) + abs(size.height * (1f - list[it].level / TOP) - o.y) }
                    if (near != null && abs(size.width * list[near].atMs / total - o.x) < 28f && abs(size.height * (1f - list[near].level / TOP) - o.y) < 40f) {
                        picked = near
                    } else {
                        val reach = (14.dp.toPx() / size.width * total).toLong()
                        val otherNow = now.lines[if (lineNow == SoundLine.VOICE) SoundLine.ENGINE else SoundLine.VOICE].orEmpty()
                        val t = SoundLines.snap(ms(o.x), listOf(pos) + otherNow.map { it.atMs }, reach)
                        if (t != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        var idx = -1
                        act.setShape("${lineNow.label} point") { s -> SoundLines.addPoint(s, lineNow, t ?: ms(o.x), lvl(o.y)).also { idx = it.second }.first }
                        picked = idx
                    }
                }
            }
            .pointerInput(total) {
                fun ms(x: Float) = (x / size.width * total).toLong().coerceIn(0, total)
                fun lvl(y: Float) = ((1f - y / size.height) * TOP).coerceIn(0f, TOP)
                detectDragGestures(
                    onDragStart = { o ->
                        val list = now.lines[lineNow].orEmpty()
                        drag = list.indices.minByOrNull { abs(size.width * list[it].atMs / total - o.x) + abs(size.height * (1f - list[it].level / TOP) - o.y) }
                            ?.takeIf { abs(size.width * list[it].atMs / total - o.x) < 40f && abs(size.height * (1f - list[it].level / TOP) - o.y) < 50f } ?: -1
                        if (drag >= 0) picked = drag else act.seek(ms(o.x))
                    },
                    onDragEnd = { if (drag >= 0) act.end("Move ${lineNow.label.lowercase()} point"); drag = -1; snapped = null },
                    onDragCancel = { if (drag >= 0) act.end("Move ${lineNow.label.lowercase()} point"); drag = -1; snapped = null },
                ) { c, _ ->
                    c.consume()
                    // Dragging the empty graph moves through the Reel; dragging a point moves it.
                    if (drag < 0) { act.seek(ms(c.position.x)); return@detectDragGestures }
                    val reach = (12.dp.toPx() / size.width * total).toLong()
                    val otherNow = now.lines[if (lineNow == SoundLine.VOICE) SoundLine.ENGINE else SoundLine.VOICE].orEmpty()
                    val t = SoundLines.snap(ms(c.position.x), listOf(pos) + otherNow.map { it.atMs }, reach)
                    if (t != null && t != snapped) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    snapped = t
                    val k = drag
                    act.dragShape { s -> SoundLines.movePoint(s, lineNow, k, t ?: ms(c.position.x), lvl(c.position.y)) }
                }
            },
    ) {
        // 100% and the playhead.
        val full = size.height * (1f - 1f / TOP)
        drawLine(RtColorsHairline, Offset(0f, full), Offset(size.width, full), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        val px = size.width * pos / total
        drawLine(Color.White.copy(alpha = 0.8f), Offset(px, 0f), Offset(px, size.height), 1.5f.dp.toPx())
        // The other line faintly, then the chosen one with its points.
        drawLevelLine(other, total, LINE_INK.getValue(if (line == SoundLine.VOICE) SoundLine.ENGINE else SoundLine.VOICE).copy(alpha = 0.35f), points = true, picked = -1)
        drawLevelLine(pts, total, LINE_INK.getValue(line), points = true, picked = picked)
        snapped?.let { t -> val x = size.width * t / total; drawLine(Color(Tok.YELLOW), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()) }
    }
    Spacer(Modifier.height(8.dp))
    val sel = pts.getOrNull(picked)
    if (sel != null) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${(sel.level * 100).roundToInt()}% at " + "%.1f s · ".format(java.util.Locale.US, sel.atMs / 1000f), style = RtType.caption, color = RtColors.TextSecondary)
            EASE_ORDER.forEach { (e, label) ->
                val on = sel.ease == e
                Text(
                    label, style = RtType.button, color = if (on) RtColors.TextPrimary else RtColors.TextSecondary,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) RtColors.Primary.copy(alpha = 0.18f) else RtColors.SurfaceRaised)
                        .border(1.dp, if (on) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(16.dp))
                        .clickable(role = Role.RadioButton) { act.setShape("Ease: $label") { s -> SoundLines.ease(s, line, picked, e) } }.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            Text(
                "Delete", style = RtType.button, color = RtColors.Error,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { val k = picked; picked = -1; act.setShape("Delete point") { s -> SoundLines.deletePoint(s, line, k) } }.padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tap the graph to add a point; tap one to choose it.", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
            Text(
                "+ At playhead", style = RtType.button, color = RtColors.Primary,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) {
                    val cur = if (pts.isEmpty()) 1f else VolumeCurve.at(pts, posMs)
                    var idx = -1
                    act.setShape("${line.label} point") { s -> SoundLines.addPoint(s, line, posMs, cur).also { idx = it.second }.first }
                    picked = idx
                }.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
    Spacer(Modifier.width(1.dp))
}

private val RtColorsHairline = Color(0x33FFFFFF)

/** Levels up to 150% fit the graph. */
private const val TOP = 1.5f

private fun DrawScope.drawLevelLine(pts: List<VolumePoint>, total: Long, ink: Color, points: Boolean, picked: Int) {
    if (pts.isEmpty()) {
        // No points: steady at 100%.
        val y = size.height * (1f - 1f / TOP)
        drawLine(ink.copy(alpha = ink.alpha * 0.5f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
        return
    }
    val path = Path()
    val steps = 160
    for (k in 0..steps) {
        val t = total * k / steps
        val x = size.width * k / steps
        val y = size.height * (1f - VolumeCurve.at(pts, t) / TOP)
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, ink, style = Stroke(2.dp.toPx()))
    if (points) pts.forEachIndexed { i, p ->
        val o = Offset(size.width * p.atMs / total, size.height * (1f - p.level / TOP))
        diamond(o, if (i == picked) 9.dp.toPx() else 6.dp.toPx(), if (i == picked) Color.White else ink)
    }
}

/** A ◆ at [o]. */
internal fun DrawScope.diamond(o: Offset, r: Float, ink: Color) {
    val p = Path().apply { moveTo(o.x, o.y - r); lineTo(o.x + r, o.y); lineTo(o.x, o.y + r); lineTo(o.x - r, o.y); close() }
    drawPath(p, Color.Black.copy(alpha = 0.6f), style = Stroke(2.dp.toPx()))
    drawPath(p, ink)
}
