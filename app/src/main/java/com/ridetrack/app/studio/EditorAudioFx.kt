package com.ridetrack.app.studio

import android.graphics.Bitmap
import android.net.Uri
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import com.ridetrack.telemetry.moments.EngineNoise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt

// ---- which sound, and its Audio FX ------------------------------------------------------------

/** [t]'s Audio FX (null: none yet). Voice-overs share one; the music track has its own. */
internal fun fxOf(plan: StudioPlan, t: SoundTarget): SoundFx? = when (t) {
    is SoundTarget.Clip -> (plan.segments.getOrNull(t.index) as? ClipSegment)?.fx
    is SoundTarget.Item -> plan.audio.firstOrNull { it.id == t.id }?.fx
    is SoundTarget.Take -> plan.sound.voiceFx
    SoundTarget.Music -> plan.sound.musicFx
}

/** [plan] with [t]'s Audio FX set to [fx] (all off: none). */
internal fun withFx(plan: StudioPlan, t: SoundTarget, fx: SoundFx?): StudioPlan {
    val f = fx?.takeIf { it.active || it.fixes.isNotEmpty() || it.learnFrom != null }
    return when (t) {
        is SoundTarget.Clip -> plan.copy(segments = plan.segments.mapIndexed { k, sg -> if (k == t.index && sg is ClipSegment) sg.copy(fx = f) else sg })
        is SoundTarget.Item -> plan.copy(audio = plan.audio.map { if (it.id == t.id) it.copy(fx = f) else it })
        is SoundTarget.Take -> plan.copy(sound = plan.sound.copy(voiceFx = f))
        SoundTarget.Music -> plan.copy(sound = plan.sound.copy(musicFx = f))
    }
}

/** A song: only the rows that suit music (no noise print, voice or fixes). */
internal fun isMusic(plan: StudioPlan, t: SoundTarget): Boolean =
    t == SoundTarget.Music || (t is SoundTarget.Item && plan.audio.firstOrNull { it.id == t.id }?.kind == TrackKind.MUSIC)

/** Where [t]'s sound is: its file, the part used (file ms), and file ms ↔ Reel ms. */
internal class FxSpot(val uri: Uri, val fromMs: Long, val toMs: Long, val toFile: (Long) -> Long, val toReel: (Long) -> Long)

internal suspend fun fxSpot(vm: StudioViewModel, s: StudioState, plan: StudioPlan, t: SoundTarget): FxSpot? {
    val input = vm.previewInput(plan) ?: return null
    return when (t) {
        is SoundTarget.Clip -> {
            val c = plan.segments.getOrNull(t.index) as? ClipSegment ?: return null
            val uri = input.files[c.bit.momentId] ?: c.bit.source?.let(Uri::parse) ?: return null
            val start = plan.startOf(t.index)
            val src = c.sourceMs.coerceAtLeast(1); val dur = c.durMs.coerceAtLeast(1)
            FxSpot(uri, c.inMs, c.inMs + c.sourceMs, { r -> c.inMs + (r - start) * src / dur }, { f -> start + (f - c.inMs) * dur / src })
        }
        is SoundTarget.Item -> {
            val a = plan.audio.firstOrNull { it.id == t.id } ?: return null
            val uri = a.file?.let(Uri::parse) ?: input.files[a.bit.momentId] ?: a.bit.source?.let(Uri::parse) ?: return null
            FxSpot(uri, a.inMs, a.inMs + a.durMs, { r -> a.inMs + r - a.startMs }, { f -> a.startMs + f - a.inMs })
        }
        is SoundTarget.Take -> {
            val wav = input.voice ?: return null
            val tk = s.takes.getOrNull(t.index) ?: return null
            // The voice-over is one track as long as the Reel: its file time is Reel time.
            FxSpot(Uri.fromFile(wav), tk.startMs, tk.startMs + tk.durMs, { it }, { it })
        }
        SoundTarget.Music -> null
    }
}

/** The sound's own samples, for the meter and Fix a sound's picture. */
private class FxLook(val rate: Int, val peaks: FloatArray, val pic: Bitmap?, val horns: List<EngineNoise.Noise>)

private const val PEAK_MS = 20
private const val COLS = 720
private const val ROWS = 96

private fun look(context: android.content.Context, spot: FxSpot, withPic: Boolean): FxLook? {
    val (x, rate) = PreparedSound.decode(context, spot.uri, spot.fromMs, spot.toMs) ?: return null
    val pk = peaks(x, rate, PEAK_MS)
    if (!withPic) return FxLook(rate, pk, null, emptyList())
    val v = Spectro.of(x, rate, COLS, ROWS)
    val px = IntArray(COLS * ROWS) { heat(v[it]) }
    val bmp = Bitmap.createBitmap(px, COLS, ROWS, Bitmap.Config.ARGB_8888)
    // Horns, found the way the engine mic's are (at 8 kHz), in file time.
    val at8 = Resample.to(x, rate, 8_000)
    val horns = EngineNoise.find(ShortArray(at8.size) { (at8[it] * 32767).toInt().coerceIn(-32768, 32767).toShort() }, 8_000)
        .filter { it.kind == EngineNoise.Kind.HORN }
        .map { it.copy(startMs = it.startMs + spot.fromMs, endMs = it.endMs + spot.fromMs) }
    return FxLook(rate, pk, bmp, horns)
}

/** Quiet dark → marigold → near white. */
private fun heat(v: Float): Int {
    val r: Float; val g: Float; val b: Float
    if (v < 0.5f) { val k = v / 0.5f; r = 0.06f + 0.9f * k; g = 0.06f + 0.5f * k; b = 0.08f + 0.05f * k }
    else { val k = (v - 0.5f) / 0.5f; r = 0.96f + 0.04f * k; g = 0.56f + 0.4f * k; b = 0.13f + 0.75f * k }
    return android.graphics.Color.rgb((r * 255).toInt().coerceIn(0, 255), (g * 255).toInt().coerceIn(0, 255), (b * 255).toInt().coerceIn(0, 255))
}

private fun secs(ms: Long) = String.format(Locale.US, "%.1f s", ms / 1000f)
private fun hz(f: Float) = if (f >= 1000) String.format(Locale.US, "%.1f kHz", f / 1000) else "${f.roundToInt()} Hz"

// ---- the tab ---------------------------------------------------------------------------------

/**
 * Audio FX for one sound: every row is the rider's, by hand. Noise, Voice and Fix a sound are
 * worked out once in the background (the bar shows it); the rest play live. The preview plays
 * the sound as the video will have it a moment after a change; hold to hear the original.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun AudioFxTab(target: SoundTarget?, vm: StudioViewModel, s: StudioState, plan: StudioPlan, posMs: Long, onCompare: (Boolean) -> Unit, onSeek: (Long) -> Unit, onNote: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ReelCleanPanel(vm, s, plan, onCompare)
        if (target == null) {
            Text("Tap a sound on the timeline to fine-tune it: a clip, the engine, a voice-over or a song.", style = RtType.caption, color = RtColors.TextSecondary)
            return@Column
        }
        var tune by remember(target) { mutableStateOf(false) }
        FxRow("Fine-tune this sound", "EQ, wind, even out, soften S, fix a sound", tune, { tune = it }, switchless = true) {
            FineTune(target, vm, s, plan, posMs, onCompare, onSeek, onNote)
        }
    }
}

/** One sound's own Audio FX (under Fine-tune): Original for this sound, then the live rows and Fix a sound. */
@Composable
private fun FineTune(target: SoundTarget, vm: StudioViewModel, s: StudioState, plan: StudioPlan, posMs: Long, onCompare: (Boolean) -> Unit, onSeek: (Long) -> Unit, onNote: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val fx = fxOf(plan, target) ?: SoundFx()
        val music = isMusic(plan, target)
        val context = androidx.compose.ui.platform.LocalContext.current
        fun set(label: String, f: (SoundFx) -> SoundFx) = vm.change(label) { p -> withFx(p, target, f(fxOf(p, target) ?: SoundFx())) }
        fun drag(f: (SoundFx) -> SoundFx) = vm.drag { p -> withFx(p, target, f(fxOf(p, target) ?: SoundFx())) }
        val end = { vm.endDrag("Audio FX") }

        // Where the sound is, and its picture (for the meter and Fix a sound).
        var spot by remember(target) { mutableStateOf<FxSpot?>(null) }
        var look by remember(target) { mutableStateOf<FxLook?>(null) }
        var fixOpen by remember(target) { mutableStateOf(false) }
        LaunchedEffect(target, plan.segments.size, plan.audio.size) {
            spot = fxSpot(vm, s, plan, target)
            look = spot?.let { sp -> withContext(Dispatchers.Default) { runCatching { look(context, sp, withPic = !music) }.getOrNull() } }
        }

        // Fixes worked out in the background (Clean's own work is the Reel panel's).
        LaunchedEffect(target, fx.preparedKey, plan.segments.size) {
            if (fx.fixes.none { it.mode != FixMode.KEEP }) return@LaunchedEffect
            delay(500)
            if (vm.prepareFx(plan)) vm.refreshPreview()
        }
        Meter(look, spot, posMs, Modifier.fillMaxWidth())
        val over = look?.peaks?.let { pk -> overloads(pk) } ?: 0
        if (over > 0) Text("Distorted in the recording in $over place${if (over > 1) "s" else ""} (the mic overloaded). Even out and a lower level soften it; it can't be fully undone.", style = RtType.caption, color = RtColors.Error)
        if (target is SoundTarget.Take) Text("Voice-over FX are for every take.", style = RtType.caption, color = RtColors.TextTertiary)

        if (!music && plan.mix.reelClean) {
            FxSwitch("This sound: Original", "Left as recorded while the rest of the Reel is cleaned", fx.cleanSkip) { on ->
                set(if (on) "This sound: Original" else "This sound: Clean") { it.copy(cleanSkip = on) }
            }
        }
        FxRow("Wind", "Low rumble cut, and gusts tamed", fx.windOn, { on -> set(if (on) "Wind on" else "Wind off") { it.copy(windOn = on) } }) {
            FxSlider("Low cut", if (fx.lowCutHz == 0) "Off" else "${fx.lowCutHz} Hz", fx.lowCutHz.toFloat(), 0f..300f, 10f, { v -> drag { it.copy(lowCutHz = v.roundToInt()) } }, end)
            FxSlider("Gust tamer", "${(fx.gust * 100).roundToInt()}%", fx.gust, 0f..1f, 0.05f, { v -> drag { it.copy(gust = v) } }, end)
        }
        FxRow("EQ", "Shape the tone", fx.eqOn, { on -> set(if (on) "EQ on" else "EQ off") { it.copy(eqOn = on) } }) {
            EqGraphPanel(target, vm, s, plan, posMs)
        }
        FxRow("Even out", "Loud and quiet brought closer", fx.evenOn, { on -> set(if (on) "Even out on" else "Even out off") { it.copy(evenOn = on) } }) {
            FxSlider("Amount", "${(fx.even * 100).roundToInt()}%", fx.even, 0f..1f, 0.05f, { v -> drag { it.copy(even = v) } }, end)
        }
        FxRow("Soften S", "Sharp “s” sounds made gentler", fx.deEssOn, { on -> set(if (on) "Soften S on" else "Soften S off") { it.copy(deEssOn = on) } }) {
            FxSlider("Amount", "${(fx.deEss * 100).roundToInt()}%", fx.deEss, 0f..1f, 0.05f, { v -> drag { it.copy(deEss = v) } }, end)
        }
        if (!music) {
            val n = fx.fixes.size
            FxRow("Fix a sound", if (n == 0) "A horn or a knock: box it, then lower or fill it" else "$n fixed", fixOpen, { fixOpen = it }, switchless = true) {
                FixSound(fx, look, spot, posMs, onSet = ::set, onDrag = ::drag, onEnd = end, onSeek = onSeek)
            }
        }
        if (target is SoundTarget.Clip && fx.active) {
            TextButton("Same Audio FX on every clip (each keeps its own fixes)") {
                vm.change("Audio FX on every clip") { SoundFxJson.everyClip(it, fx) }
                onNote("Audio FX on every clip")
            }
        }
        if (fx.active) TextButton("Turn all off") { set("Audio FX off") { it.allOff() } }
        Text("Changes play a moment later in the preview (it's made as the video will be).", style = RtType.caption, color = RtColors.TextTertiary)
    }
}

/**
 * The Reel's one Clean: Original or Clean for every clip, the engine and the voice-over; how
 * strongly on the voice and on the engine; hold to hear the original; and the work as it goes.
 */
@Composable
private fun ReelCleanPanel(vm: StudioViewModel, s: StudioState, plan: StudioPlan, onCompare: (Boolean) -> Unit) {
    val mix = plan.mix
    val on = mix.reelClean
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(false to "Original", true to "Clean").forEach { (v, label) ->
            Text(
                label, style = RtType.button,
                color = if (on == v) RtColors.OnPrimary else RtColors.TextPrimary,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on == v) RtColors.Primary else RtColors.Surface)
                    .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { if (on != v) vm.change(if (v) "Clean" else "Original sound") { p -> p.copy(mix = p.mix.copy(reelClean = v)) } }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised)
                .border(1.dp, RtColors.Hairline, RoundedCornerShape(10.dp))
                .pointerInput(Unit) { detectTapGestures(onPress = { onCompare(true); tryAwaitRelease(); onCompare(false) }) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) { Text("Hold: original", style = RtType.button, color = RtColors.TextPrimary) }
    }
    if (!on) {
        Text("Every sound as recorded.", style = RtType.caption, color = RtColors.TextSecondary)
        return
    }
    val end = { vm.endDrag("Clean") }
    FxSlider("Voice clean", "${(mix.voiceClean * 100).roundToInt()}%", mix.voiceClean, 0f..1f, 0.05f, { v -> vm.drag { p -> p.copy(mix = p.mix.copy(voiceClean = v)) } }, end)
    val engine = plan.audio.any { it.kind == TrackKind.ENGINE }
    if (engine) {
        FxSlider("Engine clean", "${(mix.engineClean * 100).roundToInt()}%", mix.engineClean, 0f..1f, 0.05f, { v -> vm.drag { p -> p.copy(mix = p.mix.copy(engineClean = v)) } }, end)
    }
    Text(
        (if (engine) "Voice: wind and engine taken down under what you say. Engine: wind rumble and your voice taken out of it." else "Wind and engine taken down under what you say.") +
            " Short mic dropouts smoothed. From the lossless copy of both mics when there is one.",
        style = RtType.caption, color = RtColors.TextTertiary,
    )
    // Worked out in the background as soon as it's on, so the video is ready to make.
    var working by remember { mutableStateOf<Float?>(null) }
    val skips = plan.segments.count { (it as? ClipSegment)?.fx?.cleanSkip == true } + plan.audio.count { it.fx?.cleanSkip == true }
    LaunchedEffect(on, plan.segments.size, plan.audio.size, skips, s.recordingAt) {
        if (s.recordingAt != null) return@LaunchedEffect
        delay(500)
        working = 0f
        val did = vm.prepareFx(plan) { p -> working = p }
        working = null
        if (did) vm.refreshPreview()
    }
    working?.let { p ->
        val sounds = (plan.segments.count { it is ClipSegment } + plan.audio.count { it.kind == TrackKind.ENGINE || it.kind == TrackKind.DETACHED }).coerceAtLeast(1)
        val at = (p * sounds).toInt().coerceIn(0, sounds - 1) + 1
        Text("Cleaning $at of $sounds sounds… ${(p * 100).roundToInt()}%", style = RtType.caption, color = RtColors.TextSecondary)
    }
}

/** Runs of the recording at full scale: where the mic overloaded. */
internal fun overloads(peaks: FloatArray): Int {
    var n = 0; var inRun = false
    for (p in peaks) { val hit = p >= 0.985f; if (hit && !inRun) n++; inRun = hit }
    return n
}

@Composable
private fun Meter(look: FxLook?, spot: FxSpot?, posMs: Long, modifier: Modifier) {
    val pk = look?.peaks
    val v = if (pk == null || spot == null) 0f else {
        val k = ((spot.toFile(posMs) - spot.fromMs) / PEAK_MS).toInt()
        if (k in pk.indices) pk[k] else 0f
    }
    val db = if (v <= 0f) -60f else (20 * log10(v)).coerceIn(-60f, 0f)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(RtColors.SurfaceRaised)) {
            val w = size.width * (db + 60f) / 60f
            drawRect(if (db > -1f) Color(0xFFE5484D) else if (db > -6f) Color(0xFFF2B544) else Color(0xFF4CC38A), size = Size(w, size.height))
        }
        Text(if (pk == null) "Level" else String.format(Locale.US, "Level here %.0f dB", db), style = RtType.caption, color = RtColors.TextTertiary)
    }
}

@Composable
private fun EqCurve(eq: List<Float>, modifier: Modifier) {
    val line = RtColors.Primary
    val grid = RtColors.Hairline
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(RtColors.SurfaceRaised)) {
        val lo = log10(30.0); val hi = log10(16_000.0)
        drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1f)
        val p = Path()
        val steps = 80
        for (k in 0..steps) {
            val f = Math.pow(10.0, lo + (hi - lo) * k / steps)
            val d = eqResponse(eq, f).coerceIn(-15.0, 15.0)
            val x = size.width * k / steps
            val y = (size.height / 2 - d / 15 * size.height / 2).toFloat()
            if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, line, style = Stroke(3f))
    }
}

/** Fix a sound: the sound's picture (time across, pitch up), horns found, boxes drawn and kept. */
@Composable
private fun FixSound(
    fx: SoundFx, look: FxLook?, spot: FxSpot?, posMs: Long,
    onSet: (String, (SoundFx) -> SoundFx) -> Unit, onDrag: ((SoundFx) -> SoundFx) -> Unit, onEnd: () -> Unit, onSeek: (Long) -> Unit,
) {
    if (look?.pic == null || spot == null) {
        Text("Reading the sound…", style = RtType.caption, color = RtColors.TextSecondary)
        return
    }
    val all = (spot.toMs - spot.fromMs).coerceAtLeast(1)
    val rate = look.rate
    var size by remember { mutableStateOf(IntSize.Zero) }
    var drawing by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
    // Zoom: 1×, 2×, 4×, 8×, the window kept round the playhead.
    var zoom by remember { mutableStateOf(1) }
    val len = (all / zoom).coerceAtLeast(1)
    val from = (spot.toFile(posMs) - len / 2).coerceIn(spot.fromMs, spot.toMs - len)
    fun msAt(x: Float) = from + (x / size.width.coerceAtLeast(1) * len).toLong().coerceIn(0, len)
    fun xOf(ms: Long) = (ms - from).toFloat() / len * size.width
    val img = remember(look) { look.pic.asImageBitmap() }
    val marigold = RtColors.Primary
    Text("Drag across the picture to box a sound (time across, pitch up). Tap a found horn to fix it. A horn over talking can't come out cleanly: lowering it lowers those words too.", style = RtType.caption, color = RtColors.TextSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1, 2, 4, 8).forEach { z -> CardOption("$z×", zoom == z, Modifier.weight(1f)) { zoom = z } }
    }
    // The waveform over the same stretch.
    val wave = RtColors.TextSecondary
    Canvas(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp)).background(RtColors.SurfaceRaised)) {
        val pk = look.peaks
        val mid = this.size.height / 2
        val n = this.size.width.toInt().coerceAtLeast(1)
        for (x in 0 until n) {
            val ms = from + len * x / n
            val k = ((ms - spot.fromMs) / PEAK_MS).toInt()
            val v = if (k in pk.indices) pk[k] else 0f
            drawLine(if (v >= 0.985f) Color(0xFFE5484D) else wave, Offset(x.toFloat(), mid - v * mid), Offset(x.toFloat(), mid + v * mid), 1f)
        }
        val px = xOf(spot.toFile(posMs))
        if (px in 0f..this.size.width) drawLine(Color.White, Offset(px, 0f), Offset(px, this.size.height), 2f)
    }
    Canvas(
        Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(8.dp))
            .pointerInput(look, zoom, from) {
                detectTapGestures { o ->
                    val ms = msAt(o.x)
                    val hit = look.horns.firstOrNull { h -> ms in h.startMs..h.endMs }
                    if (hit != null && fx.fixes.none { it.horn && it.fromMs == hit.startMs }) {
                        val lo = (hit.freqsHz.minOrNull() ?: 400f) * 0.8f
                        val hi = ((hit.freqsHz.maxOrNull() ?: 900f) * 2.6f).coerceAtMost(Spectro.hiHz(rate).toFloat())
                        onSet("Fix the horn") { it.copy(fixes = it.fixes + FixBox(hit.startMs, hit.endMs, lo, hi, FixMode.LOWER, -18f, horn = true)) }
                    } else {
                        onSeek(spot.toReel(ms))
                    }
                }
            }
            .pointerInput(look, zoom, from) {
                detectDragGestures(
                    onDragStart = { o -> drawing = o to o },
                    onDrag = { c, _ -> drawing = drawing?.let { it.first to c.position } },
                    onDragEnd = {
                        val d = drawing
                        drawing = null
                        if (d != null && size.height > 0) {
                            val a = minOf(msAt(d.first.x), msAt(d.second.x)); val b = maxOf(msAt(d.first.x), msAt(d.second.x))
                            val top = minOf(d.first.y, d.second.y) / size.height; val bottom = maxOf(d.first.y, d.second.y) / size.height
                            if (b - a >= 40) onSet("Box a sound") { it.copy(fixes = it.fixes + FixBox(a, b, Spectro.hzAt(bottom.coerceIn(0f, 1f), rate), Spectro.hzAt(top.coerceIn(0f, 1f), rate))) }
                        }
                    },
                    onDragCancel = { drawing = null },
                )
            },
    ) {
        size = IntSize(this.size.width.toInt(), this.size.height.toInt())
        // The picture's columns for the window shown.
        val c0 = ((from - spot.fromMs) * COLS / all).toInt().coerceIn(0, COLS - 1)
        val cw = (len * COLS / all).toInt().coerceIn(1, COLS - c0)
        drawImage(img, srcOffset = IntOffset(c0, 0), srcSize = IntSize(cw, ROWS), dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), dstOffset = IntOffset.Zero)
        // Found horns: dashed amber edges; the rider's boxes: solid, by what they do.
        look.horns.forEach { h ->
            val x0 = xOf(h.startMs); val x1 = xOf(h.endMs)
            drawRect(Color(0x66FFFFFF), Offset(x0, 0f), Size((x1 - x0).coerceAtLeast(2f), this.size.height), style = Stroke(2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
        }
        fx.fixes.forEach { f ->
            val x0 = xOf(f.fromMs); val x1 = xOf(f.toMs)
            val y0 = Spectro.yOf(f.hiHz, rate) * this.size.height; val y1 = Spectro.yOf(f.loHz, rate) * this.size.height
            val c = when (f.mode) { FixMode.KEEP -> Color(0xFF4CC38A); FixMode.LOWER -> marigold; FixMode.FILL -> Color(0xFF6EA8FE) }
            drawRect(c, Offset(x0, y0), Size((x1 - x0).coerceAtLeast(2f), (y1 - y0).coerceAtLeast(2f)), style = Stroke(3f))
        }
        drawing?.let { (a, b) -> drawRect(Color.White, Offset(minOf(a.x, b.x), minOf(a.y, b.y)), Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y)), style = Stroke(2f)) }
        val px = xOf(spot.toFile(posMs))
        if (px in 0f..this.size.width) drawLine(Color.White, Offset(px, 0f), Offset(px, this.size.height), 2f)
    }
    if (look.horns.isNotEmpty()) Text("${look.horns.size} horn${if (look.horns.size > 1) "s" else ""} found (dashed)", style = RtType.caption, color = RtColors.TextTertiary)
    fx.fixes.forEachIndexed { k, f ->
        fun edit(g: (FixBox) -> FixBox) = onSet("Fix") { it.copy(fixes = it.fixes.mapIndexed { j, b -> if (j == k) g(b) else b }) }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text((if (f.horn) "Horn · " else "") + "${secs(f.fromMs)}–${secs(f.toMs)} · ${hz(f.loHz)}–${hz(f.hiHz)}", style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
                TextButton("Remove") { onSet("Remove fix") { it.copy(fixes = it.fixes.filterIndexed { j, _ -> j != k }) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(FixMode.KEEP to "Keep", FixMode.LOWER to "Lower", FixMode.FILL to "Fill from around").forEach { (m, label) ->
                    CardOption(label, f.mode == m, Modifier.weight(1f)) { edit { it.copy(mode = m) } }
                }
            }
            if (f.mode == FixMode.LOWER) FxSlider("Lower by", String.format(Locale.US, "%.0f dB", f.db), f.db, -40f..0f, 1f,
                { v -> onDrag { s -> s.copy(fixes = s.fixes.mapIndexed { j, b -> if (j == k) b.copy(db = v) else b }) } }, onEnd)
        }
    }
}

// ---- small parts -----------------------------------------------------------------------------

@Composable
private fun FxSwitch(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = RtType.body, color = RtColors.TextPrimary)
            Text(sub, style = RtType.caption, color = RtColors.TextSecondary)
        }
        Switch(on, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary))
    }
}

/** A row with a switch; its controls show while it's on (or open, for [switchless]). */
@Composable
private fun FxRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit, switchless: Boolean = false, body: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (switchless) {
            Row(Modifier.fillMaxWidth().pointerInput(on) { detectTapGestures { onChange(!on) } }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = RtType.body, color = RtColors.TextPrimary)
                    Text(sub, style = RtType.caption, color = RtColors.TextSecondary)
                }
                Text(if (on) "Close" else "Open", style = RtType.button, color = RtColors.Primary)
            }
        } else {
            FxSwitch(title, sub, on, onChange)
        }
        if (on) Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { body() }
    }
}

@Composable
private fun FxSlider(label: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, step: Float, onChange: (Float) -> Unit, onEnd: () -> Unit) {
    Column {
        Row {
            Text(label, style = RtType.caption, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
            Text(value, style = RtType.caption, color = RtColors.TextSecondary)
        }
        Slider(
            value = v.coerceIn(range.start, range.endInclusive),
            onValueChange = { onChange(((it / step).roundToInt() * step).coerceIn(range.start, range.endInclusive)) },
            onValueChangeFinished = onEnd,
            valueRange = range,
            colors = studioSlider(),
        )
    }
}

@Composable
private fun TextButton(label: String, onClick: () -> Unit) {
    Text(
        label, style = RtType.button, color = RtColors.Primary,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).pointerInput(label) { detectTapGestures { onClick() } }.padding(horizontal = 8.dp, vertical = 10.dp),
    )
}
