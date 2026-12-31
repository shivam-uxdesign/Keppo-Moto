package com.ridetrack.app.ui.moments

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ridetrack.app.studio.AvgSpectrum
import com.ridetrack.app.studio.CardOption
import com.ridetrack.app.studio.CleanTop
import com.ridetrack.app.studio.DuckSpeed
import com.ridetrack.app.studio.EqGraphBody
import com.ridetrack.app.studio.EqSide
import com.ridetrack.app.studio.EqView
import com.ridetrack.app.studio.FixMode
import com.ridetrack.app.studio.FixSound
import com.ridetrack.app.studio.FoldRow
import com.ridetrack.app.studio.FxLook
import com.ridetrack.app.studio.FxSlider
import com.ridetrack.app.studio.FxSpot
import com.ridetrack.app.studio.FxSummary
import com.ridetrack.app.studio.FxSwitch
import com.ridetrack.app.studio.FxTextButton
import com.ridetrack.app.studio.HornMode
import com.ridetrack.app.studio.MomentSoundSettings
import com.ridetrack.app.studio.PreparedSound
import com.ridetrack.app.studio.SoundFx
import com.ridetrack.app.studio.SoundStyle
import com.ridetrack.app.studio.Ease
import com.ridetrack.app.studio.VolumeCurve
import com.ridetrack.app.studio.VolumeLinePanel
import com.ridetrack.app.studio.VolumePoint
import com.ridetrack.app.studio.look
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * A moment's Sound panel (31 Dec 2026): the same shape as the Reel editor's. Original or Clean
 * and its strength on top, hold to compare, then folded rows that say what they're set to. Every
 * setting Studio has is here; what's set is kept with the moment, used when it's shared or saved,
 * and carried into Studio.
 */
@Composable
internal fun MomentSoundPanel(
    s: MomentSoundSettings,
    clip: File,
    engineFile: File?,
    lengthMs: Long,
    posMs: Long,
    note: String?,
    onChange: (MomentSoundSettings) -> Unit,
    onCompare: (Boolean) -> Unit,
    onSeek: (Long) -> Unit,
    onAll: () -> Unit,
    onReset: () -> Unit,
) {
    val hasEngine = engineFile != null
    var open by remember(clip) { mutableStateOf<String?>(null) }
    fun openRow(name: String) = { o: Boolean -> open = if (o) name else null }
    fun voice(f: (SoundFx) -> SoundFx) = onChange(s.copy(voiceFx = f(s.voiceFx)))
    fun engine(f: (SoundFx) -> SoundFx) = onChange(s.copy(engineFx = f(s.engineFx)))
    val none = {}

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // The style first: one tap sets the clean, both mics' levels and the dip while you talk.
        val style = SoundStyle.of(s)
        Text("STYLE" + if (style == null) " · CUSTOM" else "", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(bottom = 4.dp))
        SoundStyle.entries.filter { hasEngine || it != SoundStyle.ENGINE }.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { st -> CardOption(st.label, style == st, Modifier.weight(1f)) { onChange(st.apply(s)) } }
                if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        }
        style?.let { Text(it.blurb, style = RtType.caption, color = RtColors.TextSecondary) }
        androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 6.dp))
        CleanTop(
            clean = s.clean, strength = s.strength,
            onClean = { onChange(s.copy(clean = it)) }, onStrength = { onChange(s.copy(strength = it)) },
            onCompare = onCompare, note = note,
        )
        // What the mics did while it was filmed: clipped, dropped out, or clear.
        var check by remember(clip) { mutableStateOf<com.ridetrack.app.moments.SoundTips.Tip?>(null) }
        LaunchedEffect(clip) { check = withContext(Dispatchers.IO) { runCatching { soundCheckLine(clip) }.getOrNull() } }
        check?.let { t -> Text((if (t.warn) "⚠ " else "✓ ") + t.text, style = RtType.caption, color = if (t.warn) RtColors.Warning else RtColors.TextSecondary, modifier = Modifier.padding(top = 6.dp)) }
        Text("FINE-TUNE", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))

        val volSummary = buildString {
            append("Voice ${(s.voice * 100).roundToInt()}%")
            if (hasEngine) append(" · engine ${(s.engine * 100).roundToInt()}%")
            if (s.fadeInMs > 0 || s.fadeOutMs > 0) append(" · fades")
            if (s.voiceLine.isNotEmpty() || s.engineLine.isNotEmpty()) append(" · line")
        }
        FoldRow("Volume & fades", volSummary, false, open == "vol", openRow("vol")) {
            FxSlider("Your voice", "${(s.voice * 100).roundToInt()}%", s.voice, 0f..2f, 0.05f, { onChange(s.copy(voice = it)) }, none)
            if (hasEngine) FxSlider("Engine", "${(s.engine * 100).roundToInt()}%", s.engine, 0f..2f, 0.05f, { onChange(s.copy(engine = it)) }, none)
            FxSlider("Fade in", secs(s.fadeInMs), s.fadeInMs / 1000f, 0f..3f, 0.1f, { onChange(s.copy(fadeInMs = (it * 1000).toLong())) }, none)
            FxSlider("Fade out", secs(s.fadeOutMs), s.fadeOutMs / 1000f, 0f..3f, 0.1f, { onChange(s.copy(fadeOutMs = (it * 1000).toLong())) }, none)
            // Volume lines, as in Studio: tap to add a point, drag it, hold to delete. They go into Studio with the clip.
            Text("Voice over time", style = RtType.caption, color = RtColors.TextPrimary, modifier = Modifier.padding(top = 6.dp))
            LineEditor("voice-${clip.name}", s.voiceLine, lengthMs, posMs, s.fadeInMs to s.fadeOutMs, { l -> onChange(s.copy(voiceLine = l)) }) { fi, fo -> onChange(s.copy(fadeInMs = fi, fadeOutMs = fo)) }
            if (hasEngine) {
                Text("Engine over time", style = RtType.caption, color = RtColors.TextPrimary, modifier = Modifier.padding(top = 6.dp))
                LineEditor("engine-${clip.name}", s.engineLine, lengthMs, posMs, null, { l -> onChange(s.copy(engineLine = l)) }, null)
            }
        }

        val fx = s.voiceFx
        FoldRow("Wind", FxSummary.wind(fx, s.clean), fx.windOn, open == "wind", openRow("wind")) {
            FxSwitch("Wind", "Low rumble cut, and gusts tamed" + if (s.clean) " (Clean already cuts the lowest rumble)" else "", fx.windOn) { on -> voice { it.copy(windOn = on) } }
            if (fx.windOn) {
                FxSlider("Low cut", if (fx.lowCutHz == 0) "Off" else "${fx.lowCutHz} Hz", fx.lowCutHz.toFloat(), 0f..300f, 10f, { v -> voice { it.copy(lowCutHz = v.roundToInt()) } }, none)
                FxSlider("Gust tamer", "${(fx.gust * 100).roundToInt()}%", fx.gust, 0f..1f, 0.05f, { v -> voice { it.copy(gust = v) } }, none)
            }
        }

        FoldRow("Tone", FxSummary.tone(fx), fx.eqOn || fx.deEssOn, open == "tone", openRow("tone")) {
            ToneEq(s, clip, engineFile, onChange)
            FxSwitch("Soften S", "Sharp “s” sounds made gentler", fx.deEssOn) { on -> voice { it.copy(deEssOn = on) } }
            if (fx.deEssOn) FxSlider("Amount", "${(fx.deEss * 100).roundToInt()}%", fx.deEss, 0f..1f, 0.05f, { v -> voice { it.copy(deEss = v) } }, none)
        }

        FoldRow("Even out", FxSummary.even(fx), fx.evenOn, open == "even", openRow("even")) {
            FxSwitch("Even out", "Quiet words brought up, loud ones kept from jumping out", fx.evenOn) { on -> voice { it.copy(evenOn = on) } }
            if (fx.evenOn) FxSlider("Amount", "${(fx.even * 100).roundToInt()}%", fx.even, 0f..1f, 0.05f, { v -> voice { it.copy(even = v) } }, none)
        }

        if (hasEngine) {
            FoldRow("Lower engine while I talk", if (s.duck) "On · ${s.duckDb.roundToInt()} dB" else "Off", s.duck, open == "duck", openRow("duck")) {
                FxSwitch("Lower engine while I talk", "The engine dips under your words, then comes back", s.duck) { on -> onChange(s.copy(duck = on)) }
                if (s.duck) {
                    FxSlider("Lower by", "${s.duckDb.roundToInt()} dB", s.duckDb, -30f..0f, 1f, { onChange(s.copy(duckDb = it)) }, none)
                    Text("Comes back", style = RtType.caption, color = RtColors.TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DuckSpeed.entries.forEach { d -> CardOption(d.label, s.duckSpeed == d, Modifier.weight(1f)) { onChange(s.copy(duckSpeed = d)) } }
                    }
                }
            }
            val engSummary = (if (s.clean && s.engineClean > 0f) "Pure engine ${(s.engineClean * 100).roundToInt()}% · " else "") + "horns ${s.horns.label.lowercase(Locale.US)}"
            FoldRow("Engine mic", engSummary, s.horns != HornMode.KEEP || (s.clean && s.engineClean > 0f), open == "engine", openRow("engine")) {
                if (s.clean) {
                    FxSlider("Pure engine", "${(s.engineClean * 100).roundToInt()}%", s.engineClean, 0f..1f, 0.05f, { onChange(s.copy(engineClean = it)) }, none)
                    Text("Your voice, wind and road taken out, only the engine's note kept, with its bass brought forward. Lower it to mix some of the mic as it was back in.", style = RtType.caption, color = RtColors.TextTertiary)
                }
                Text("Horns and bumps", style = RtType.caption, color = RtColors.TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HornMode.entries.forEach { h -> CardOption(h.label, s.horns == h, Modifier.weight(1f)) { onChange(s.copy(horns = h)) } }
                }
                FxSwitch("Even out the engine", "Revs and idle brought closer", s.engineFx.evenOn) { on -> engine { it.copy(evenOn = on) } }
            }
        }

        FoldRow("Fix a sound", FxSummary.fixes(fx), fx.fixes.any { it.mode != FixMode.KEEP }, open == "fix", openRow("fix")) {
            FixOnClip(fx, clip, lengthMs, posMs, onSeek) { f -> voice(f) }
        }

        HorizontalDivider(color = RtColors.Hairline)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            FxTextButton("Use on all moments of this ride", onAll)
            FxTextButton("Reset", onReset)
        }
        Text("Kept with this moment. Used when you share or save it, and Studio starts from it when it goes into a Reel.", style = RtType.caption, color = RtColors.TextTertiary)
    }
}

/** The EQ curve for the voice (and the engine, when there is one), over each mic's spectrum. */
@Composable
private fun ToneEq(s: MomentSoundSettings, clip: File, engineFile: File?, onChange: (MomentSoundSettings) -> Unit) {
    val context = LocalContext.current
    var view by remember(clip) { mutableStateOf(EqView.VOICE) }
    var side by remember(clip) { mutableStateOf(EqSide.VOICE) }
    var band by remember(clip) { mutableIntStateOf(3) }
    var voiceSpec by remember(clip) { mutableStateOf<FloatArray?>(null) }
    var engineSpec by remember(clip) { mutableStateOf<FloatArray?>(null) }
    LaunchedEffect(clip) {
        suspend fun spec(f: File) = withContext(Dispatchers.Default) {
            runCatching { PreparedSound.decode(context, Uri.fromFile(f), 0, 60_000)?.let { (x, r) -> AvgSpectrum.of(x, r) } }.getOrNull()
        }
        voiceSpec = spec(clip)
        engineSpec = engineFile?.let { spec(it) }
    }
    fun withEq(sd: EqSide, eq: List<Float>) = if (sd == EqSide.ENGINE) s.copy(engineFx = s.engineFx.copy(eqOn = true, eq = eq)) else s.copy(voiceFx = s.voiceFx.copy(eqOn = true, eq = eq))
    fun eqOf(sd: EqSide) = if (sd == EqSide.ENGINE) s.engineFx.eq else s.voiceFx.eq
    fun band(sd: EqSide, k: Int, db: Float) = withEq(sd, eqOf(sd).toMutableList().also { it[k] = db.coerceIn(-12f, 12f) })
    val hasEngine = engineFile != null
    EqGraphBody(
        hasEngine = hasEngine,
        view = if (hasEngine) view else EqView.VOICE,
        active = if (hasEngine) side else EqSide.VOICE,
        band = band,
        voiceEq = s.voiceFx.eq,
        engineEq = if (hasEngine) s.engineFx.eq else null,
        voiceSpec = voiceSpec,
        engineSpec = engineSpec,
        onView = { v -> view = v; if (v != EqView.BOTH) side = if (v == EqView.ENGINE) EqSide.ENGINE else EqSide.VOICE },
        onPick = { sd, k -> if (sd != null) side = sd; band = k },
        onEq = { sd, _, eq -> onChange(withEq(sd, eq)) },
        onBand = { sd, k, db -> onChange(band(sd, k, db)) },
        onDrag = { sd, k, db -> onChange(band(sd, k, db)) },
        onDragEnd = {},
    )
    if (s.voiceFx.eqOn || s.engineFx.eqOn) {
        FxTextButton("EQ off") { onChange(s.copy(voiceFx = s.voiceFx.copy(eqOn = false), engineFx = s.engineFx.copy(eqOn = false))) }
    }
}

/** Fix a sound on the clip's own sound: its picture, the horns found, boxes drawn. */
@Composable
private fun FixOnClip(fx: SoundFx, clip: File, lengthMs: Long, posMs: Long, onSeek: (Long) -> Unit, onSet: ((SoundFx) -> SoundFx) -> Unit) {
    val context = LocalContext.current
    val spot = remember(clip, lengthMs) { FxSpot(Uri.fromFile(clip), 0, lengthMs.coerceAtLeast(1), { it }, { it }) }
    var look by remember(clip) { mutableStateOf<FxLook?>(null) }
    LaunchedEffect(clip, lengthMs) {
        if (lengthMs > 0) look = withContext(Dispatchers.Default) { runCatching { look(context, spot, withPic = true) }.getOrNull() }
    }
    FixSound(fx, look, spot, posMs, onSet = { _, f -> onSet(f) }, onDrag = { f -> onSet(f) }, onEnd = {}, onSeek = onSeek)
}

/** One mic's volume line over the clip ([VolumeLinePanel]); [fades] adds the fade tabs. */
@Composable
private fun LineEditor(key: String, line: List<VolumePoint>, lengthMs: Long, posMs: Long, fades: Pair<Long, Long>?, onLine: (List<VolumePoint>) -> Unit, onFade: ((Long, Long) -> Unit)?) {
    val len = lengthMs.coerceAtLeast(1)
    VolumeLinePanel(
        key = key, points = line, durMs = len, levelAt = { VolumeCurve.at(line, it) }, playheadMs = posMs,
        onAdd = { at, level -> onLine(VolumeCurve.add(line, at, level, Ease.SMOOTH, len)) },
        onMove = { k, at, level -> if (k < line.size) onLine(line.toMutableList().also { it[k] = it[k].copy(atMs = at.coerceIn(0, len), level = level.coerceIn(0f, 1.5f)) }.sortedBy { it.atMs }) },
        onMoveEnd = {},
        onDelete = { k -> onLine(line.filterIndexed { i, _ -> i != k }) },
        onEase = { k, e -> if (k < line.size) onLine(line.toMutableList().also { it[k] = it[k].copy(ease = e) }) },
        fades = fades, onFade = onFade,
    )
}

private fun secs(ms: Long) = if (ms <= 0) "Off" else String.format(Locale.US, "%.1f s", ms / 1000f)
