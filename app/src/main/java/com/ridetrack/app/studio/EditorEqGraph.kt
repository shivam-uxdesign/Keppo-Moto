package com.ridetrack.app.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** What the graph shows: one side, or both (one of them editable). */
internal enum class EqView(val label: String) { VOICE("Voice"), ENGINE("Engine"), BOTH("Both") }

/** The most of a sound the spectrum listens to: enough for its average, quick to work out. */
private const val SPECTRUM_MAX_MS = 60_000L

/**
 * The EQ as a curve: five dots over the sound's average spectrum, dragged up and down. For a clip
 * or the engine mic, Voice | Engine | Both: the other mic's sound shows faintly so you can see
 * where they clash. In Both, the side you picked last is the one you drag; tap a faint dot to
 * switch. The engine's EQ goes on every engine piece.
 */
@Composable
internal fun EqGraphPanel(target: SoundTarget, vm: StudioViewModel, s: StudioState, plan: StudioPlan, posMs: Long) {
    val sides = EqGraph.sides(plan, target, posMs)
    val voiceT: SoundTarget = sides?.first ?: target
    val engineT: SoundTarget? = sides?.second
    var chosenView by remember(target) { mutableStateOf(if (sides != null && engineT == target) EqView.ENGINE else EqView.VOICE) }
    var chosenSide by remember(target) { mutableStateOf(if (sides != null && engineT == target) EqSide.ENGINE else EqSide.VOICE) }
    var band by remember(target) { mutableIntStateOf(3) }
    fun t(side: EqSide): SoundTarget = if (side == EqSide.ENGINE && engineT != null) engineT else voiceT

    // Each side's average spectrum, from its own file (before any FX).
    val context = LocalContext.current
    var voiceSpec by remember(voiceT) { mutableStateOf<FloatArray?>(null) }
    var engineSpec by remember(engineT) { mutableStateOf<FloatArray?>(null) }
    LaunchedEffect(voiceT, plan.segments.size) { voiceSpec = spectrum(context, vm, s, plan, voiceT) }
    LaunchedEffect(engineT, plan.audio.size) { engineSpec = engineT?.let { spectrum(context, vm, s, plan, it) } }

    fun name(side: EqSide) = if (sides == null) "EQ" else "${side.label} EQ"
    EqGraphBody(
        hasEngine = engineT != null,
        view = if (engineT == null) EqView.VOICE else chosenView,
        active = if (engineT == null) EqSide.VOICE else chosenSide,
        band = band,
        voiceEq = EqGraph.eqOf(plan, voiceT),
        engineEq = engineT?.let { EqGraph.eqOf(plan, it) },
        voiceSpec = voiceSpec,
        engineSpec = engineSpec,
        onView = { v -> chosenView = v; if (v != EqView.BOTH) chosenSide = if (v == EqView.ENGINE) EqSide.ENGINE else EqSide.VOICE },
        onPick = { side, k -> if (side != null) chosenSide = side; band = k },
        onEq = { side, label, eq -> vm.change("${name(side)}: $label") { p -> EqGraph.withEq(p, t(side), eq) } },
        onBand = { side, k, db -> vm.change("${name(side)}: ${EQ_BAND_NAMES[k]}") { p -> EqGraph.withBand(p, t(side), k, db) } },
        onDrag = { side, k, db -> vm.drag { p -> EqGraph.withBand(p, t(side), k, db) } },
        onDragEnd = { side -> vm.endDrag(name(side)) },
    )
}

/**
 * The EQ graph and its controls, from what to show: [view] and [active] (the side being shaped),
 * each side's EQ and spectrum (null while worked out). Every change comes back with its side.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun EqGraphBody(
    hasEngine: Boolean,
    view: EqView,
    active: EqSide,
    band: Int,
    voiceEq: List<Float>,
    engineEq: List<Float>?,
    voiceSpec: FloatArray?,
    engineSpec: FloatArray?,
    onView: (EqView) -> Unit,
    onPick: (EqSide?, Int) -> Unit,
    onEq: (EqSide, String, List<Float>) -> Unit,
    onBand: (EqSide, Int, Float) -> Unit,
    onDrag: (EqSide, Int, Float) -> Unit,
    onDragEnd: (EqSide) -> Unit,
) {
    val activeEq = if (active == EqSide.ENGINE) engineEq ?: voiceEq else voiceEq
    val voiceColor = RtColors.Primary
    val engineColor = RtColors.Warning
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Voice | Engine | Both.
        if (hasEngine) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                EqView.entries.forEach { v ->
                    val on = v == view
                    Text(
                        v.label, style = RtType.button, textAlign = TextAlign.Center,
                        color = if (on) RtColors.TextPrimary else RtColors.TextSecondary,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                            .background(if (on) RtColors.Surface else Color.Transparent)
                            .clickable(role = Role.Tab) { onView(v) }
                            .padding(vertical = 9.dp),
                    )
                }
            }
            Text(
                when {
                    view == EqView.BOTH -> "Shaping the ${active.label.lowercase()}: tap a faint dot to shape the other."
                    active == EqSide.ENGINE -> "The engine's EQ is for the whole Reel (every engine piece). Your voice shows faintly."
                    else -> "This clip's voice. The engine shows faintly: cut where they clash."
                },
                style = RtType.caption, color = RtColors.TextTertiary,
            )
        }

        // Presets, for the side being shaped.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EqPreset.entries.forEach { pr -> CardOption(pr.label, activeEq == pr.gains, Modifier.width(112.dp)) { onEq(active, pr.label, pr.gains) } }
            CardOption("Flat", activeEq.all { it == 0f }, Modifier.width(112.dp)) { onEq(active, "flat", List(EQ_BANDS_HZ.size) { 0f }) }
        }

        // The graph. The other mic, faint, so the clash shows: in Voice the engine's sound, in Engine the voice's.
        val ghostSpec = if (!hasEngine) null else when (view) { EqView.VOICE -> engineSpec; EqView.ENGINE -> voiceSpec; EqView.BOTH -> null }
        EqCanvas(
            voice = if (view != EqView.ENGINE) EqTrace(voiceEq, voiceSpec, voiceColor, active == EqSide.VOICE) else null,
            engine = if (hasEngine && view != EqView.VOICE && engineEq != null) EqTrace(engineEq, engineSpec, engineColor, active == EqSide.ENGINE) else null,
            ghost = ghostSpec?.let { it to if (view == EqView.VOICE) engineColor else voiceColor },
            band = band,
            active = active,
            onPick = onPick,
            onDrag = onDrag,
            onDragEnd = onDragEnd,
            onReset = { side, k -> onBand(side, k, 0f) },
        )

        // The chosen dot, exactly: − / + in 1 dB steps.
        val d = activeEq.getOrElse(band) { 0f }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(if (active == EqSide.ENGINE) engineColor else voiceColor))
            Column(Modifier.weight(1f)) {
                Text(EqGraph.bandLabel(band), style = RtType.body, color = RtColors.TextPrimary)
                Text(EqGraph.dbText(d) + if (hasEngine) " · ${active.label}" else "", style = RtType.caption, color = RtColors.TextSecondary)
            }
            StepButton("−") { onBand(active, band, d - 1f) }
            StepButton("+") { onBand(active, band, d + 1f) }
        }
        Text("Drag a dot up or down · tap to choose it · double-tap to reset it", style = RtType.caption, color = RtColors.TextTertiary)
    }
}

/** One side on the graph: its EQ, its spectrum (null while it's worked out), its colour, and whether it's the one being shaped. */
private class EqTrace(val eq: List<Float>, val spec: FloatArray?, val color: Color, val active: Boolean)

@Composable
private fun EqCanvas(
    voice: EqTrace?,
    engine: EqTrace?,
    ghost: Pair<FloatArray, Color>?,
    band: Int,
    active: EqSide,
    onPick: (EqSide?, Int) -> Unit,
    onDrag: (EqSide, Int, Float) -> Unit,
    onDragEnd: (EqSide) -> Unit,
    onReset: (EqSide, Int) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    val grid = RtColors.Hairline
    val axis = RtColors.Outline
    val labelColor = RtColors.TextSecondary
    val faint = RtColors.TextTertiary
    val bg = RtColors.SurfaceRaised
    val traces by rememberUpdatedState(listOfNotNull(voice?.let { EqSide.VOICE to it }, engine?.let { EqSide.ENGINE to it }))
    val pick by rememberUpdatedState(onPick)
    val drag by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val reset by rememberUpdatedState(onReset)
    val activeNow by rememberUpdatedState(active)
    var dragBand by remember { mutableIntStateOf(-1) }
    var dragSide by remember { mutableStateOf(EqSide.VOICE) }
    var lastDb by remember { mutableStateOf(0f) }

    // Which side's dot a touch at (x, y) means: the nearer one at that band (both shown), else the one being shaped.
    fun choose(x: Float, y: Float): Pair<EqSide?, Int> {
        val k = EqGraph.nearestBand(x)
        val shown = traces
        val s = if (shown.size < 2) null else shown.minBy { (_, tr) -> abs(EqGraph.yOf(tr.eq[k]) - y) }.first
        return s to k
    }

    val graphH = 200.dp
    val labelsH = 34.dp
    Canvas(
        Modifier.fillMaxWidth().height(graphH + labelsH).clip(RoundedCornerShape(10.dp)).background(bg)
            .pointerInput(Unit) {
                val h = graphH.toPx()
                detectTapGestures(
                    onTap = { o -> val (s, k) = choose(o.x / size.width, (o.y / h).coerceIn(0f, 1f)); pick(s, k) },
                    onDoubleTap = { o -> val (s, k) = choose(o.x / size.width, (o.y / h).coerceIn(0f, 1f)); pick(s, k); reset(s ?: activeNow, k); haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                )
            }
            .pointerInput(Unit) {
                val h = graphH.toPx()
                detectDragGestures(
                    onDragStart = { o ->
                        val (s, k) = choose(o.x / size.width, (o.y / h).coerceIn(0f, 1f))
                        pick(s, k)
                        dragSide = s ?: activeNow
                        dragBand = k
                        lastDb = Float.NaN
                    },
                    onDragEnd = { if (dragBand >= 0) dragEnd(dragSide); dragBand = -1 },
                    onDragCancel = { if (dragBand >= 0) dragEnd(dragSide); dragBand = -1 },
                ) { change, _ ->
                    change.consume()
                    val k = dragBand.takeIf { it >= 0 } ?: return@detectDragGestures
                    val db = EqGraph.dbAt((change.position.y / h).coerceIn(0f, 1f))
                    if (db != lastDb) {
                        // A buzz when the dot crosses 0 dB, so flat is easy to find by feel.
                        if (!lastDb.isNaN() && (db == 0f || (lastDb < 0f) != (db < 0f))) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lastDb = db
                        drag(dragSide, k, db)
                    }
                }
            },
    ) {
        val gh = graphH.toPx()
        val w = size.width
        fun x(hz: Double) = EqGraph.xOf(hz) * w
        fun y(db: Float) = EqGraph.yOf(db) * gh
        val small = TextStyle(fontSize = 10.sp, color = faint)

        // Grid: pitch lines, the 0 dB line, ±6 and ±12.
        listOf(50.0, 100.0, 200.0, 500.0, 1_000.0, 2_000.0, 5_000.0, 10_000.0).forEach { f -> drawLine(grid, Offset(x(f), 0f), Offset(x(f), gh), 1f) }
        listOf(-12f, -6f, 6f, 12f).forEach { d -> drawLine(grid, Offset(0f, y(d)), Offset(w, y(d)), 1f) }
        drawLine(axis, Offset(0f, y(0f)), Offset(w, y(0f)), 1.5f)
        listOf(12f, 6f, -6f, -12f).forEach { d ->
            val txt = measurer.measure(if (d > 0) "+${d.toInt()}" else "${d.toInt()}", small)
            drawText(txt, topLeft = Offset(4.dp.toPx(), y(d) - txt.size.height - 1f))
        }

        // Spectra: the other mic faint behind, then each side shown.
        ghost?.let { (sp, c) -> spectrumArea(sp, c.copy(alpha = 0.10f), c.copy(alpha = 0.30f), gh) }
        traces.forEach { (_, tr) -> tr.spec?.let { spectrumArea(it, tr.color.copy(alpha = if (tr.active) 0.20f else 0.08f), tr.color.copy(alpha = if (tr.active) 0.45f else 0.2f), gh) } }

        // Curves: the shaped side bold, the other faint (Both).
        traces.sortedBy { it.second.active }.forEach { (_, tr) ->
            val p = Path()
            val steps = 120
            for (i in 0..steps) {
                val f = EqGraph.hzAt(i.toFloat() / steps)
                val d = eqResponse(tr.eq, f).toFloat().coerceIn(-EqGraph.RANGE_DB, EqGraph.RANGE_DB)
                val px = w * i / steps
                if (i == 0) p.moveTo(px, y(d)) else p.lineTo(px, y(d))
            }
            drawPath(p, if (tr.active) tr.color else tr.color.copy(alpha = 0.45f), style = Stroke(if (tr.active) 3.dp.toPx() else 1.5.dp.toPx()))
            // Dots at each band's own setting.
            EQ_BANDS_HZ.forEachIndexed { k, hz ->
                val c = Offset(x(hz.toDouble()), y(tr.eq[k]))
                if (tr.active) {
                    if (k == band) drawCircle(tr.color.copy(alpha = 0.25f), 16.dp.toPx(), c)
                    drawCircle(tr.color, 8.dp.toPx(), c)
                    drawCircle(Color.Black.copy(alpha = 0.35f), 8.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                } else {
                    drawCircle(tr.color.copy(alpha = 0.6f), 6.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                }
            }
        }

        // Band labels under the graph: Hz, then the plain word.
        val top = gh + 3.dp.toPx()
        EQ_BANDS_HZ.forEachIndexed { k, hz ->
            val on = k == band
            val a = measurer.measure(EqGraph.hzText(hz), TextStyle(fontSize = 10.sp, color = if (on) labelColor else faint, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal))
            val b = measurer.measure(EQ_BAND_NAMES[k], TextStyle(fontSize = 11.sp, color = if (on) labelColor else faint, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal))
            val cx = x(hz.toDouble())
            drawText(a, topLeft = Offset((cx - a.size.width / 2).coerceIn(2f, w - a.size.width - 2f), top))
            drawText(b, topLeft = Offset((cx - b.size.width / 2).coerceIn(2f, w - b.size.width - 2f), top + a.size.height))
        }
    }
}

/** A spectrum as a filled shape from the bottom of the graph. */
private fun DrawScope.spectrumArea(sp: FloatArray, fill: Color, edge: Color, gh: Float) {
    if (sp.isEmpty()) return
    val w = size.width
    val p = Path().apply { moveTo(0f, gh) }
    val line = Path()
    sp.forEachIndexed { i, v ->
        val px = w * (i + 0.5f) / sp.size
        val py = gh - v * gh * 0.92f
        p.lineTo(px, py)
        if (i == 0) line.moveTo(px, py) else line.lineTo(px, py)
    }
    p.lineTo(w, gh); p.close()
    drawPath(p, fill)
    drawPath(line, edge, style = Stroke(1.dp.toPx()))
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Text(
        label, style = RtType.button, color = RtColors.TextPrimary, textAlign = TextAlign.Center,
        modifier = Modifier.width(52.dp).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised)
            .border(1.dp, RtColors.Hairline, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
    )
}

/** [t]'s average spectrum from its own file (the used part, up to a minute); null if it can't be read. */
private suspend fun spectrum(context: android.content.Context, vm: StudioViewModel, s: StudioState, plan: StudioPlan, t: SoundTarget): FloatArray? {
    val spot = fxSpot(vm, s, plan, t) ?: return null
    return withContext(Dispatchers.Default) {
        runCatching {
            val (x, rate) = PreparedSound.decode(context, spot.uri, spot.fromMs, minOf(spot.toMs, spot.fromMs + SPECTRUM_MAX_MS)) ?: return@runCatching null
            AvgSpectrum.of(x, rate)
        }.getOrNull()
    }
}
