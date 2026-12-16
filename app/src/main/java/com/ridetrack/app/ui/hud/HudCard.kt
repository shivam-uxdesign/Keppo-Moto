package com.ridetrack.app.ui.hud

import com.ridetrack.app.ui.format.Units
import com.ridetrack.app.ui.theme.DarkPalette
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GpsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridetrack.app.data.HudLayout
import com.ridetrack.app.data.HudSettings
import com.ridetrack.app.data.HudTheme
import com.ridetrack.app.hud.CameraIndicator
import com.ridetrack.app.hud.HudData
import com.ridetrack.app.hud.HudStatus
import com.ridetrack.app.hud.HudTopRow
import com.ridetrack.app.ui.components.RevBar
import com.ridetrack.app.ui.components.leanColor
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.theme.RtColors
import kotlin.math.abs

private val hudNumber = TextStyle(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum", letterSpacing = (-0.5).sp)
private val hudLabel = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 1.2.sp)

private data class HudColors(val bg: Color, val border: Color, val text: Color, val muted: Color, val borderWidth: Dp)

// The HUD is a riding surface: always the dark palette.
private fun hudColors(s: HudSettings, demo: Boolean): HudColors = when (s.theme) {
    HudTheme.HIGH_CONTRAST -> HudColors(Color.Black, Color.White, Color.White, Color.White, 2.dp)
    HudTheme.DARK -> HudColors(
        bg = Color(0xFF141317).copy(alpha = s.opacity / 100f),
        border = if (demo) DarkPalette.warning.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.09f),
        text = DarkPalette.textPrimary,
        muted = DarkPalette.textSecondary,
        borderWidth = 1.dp,
    )
}


private fun statusColor(status: HudStatus) = when (status) {
    HudStatus.RECORDING -> DarkPalette.ok
    HudStatus.STOPPED, HudStatus.BREAK -> DarkPalette.paused
    HudStatus.PAUSED, HudStatus.GPS_LOST -> DarkPalette.warning
}

/** The floating pop-up card. Size scaling is applied by the caller via density. */
@Composable
fun HudCard(data: HudData, settings: HudSettings, modifier: Modifier = Modifier) {
    val c = hudColors(settings, data.demo)
    val width = if (settings.layout == HudLayout.MINIMAL) 168.dp else 196.dp
    Column(
        modifier
            .width(width)
            .background(c.bg, RoundedCornerShape(22.dp))
            .border(c.borderWidth, c.border, RoundedCornerShape(22.dp))
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Ride pop-up. Speed ${Format.speedWithUnit(data.speedMps)}, lean ${Format.lean(data.leanDeg)}"
            },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StatusRow(data, c)
        if (data.voiceOn) VoiceMeter(data, c)
        data.twoMics?.let { TwoMicMeter(it, c, data.triggers, data.speaking) }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                Format.speedValue(data.speedMps),
                style = hudNumber.copy(fontSize = 60.sp, lineHeight = 56.sp),
                color = if (data.speedMps == null) RtColors.TextTertiary else c.text,
            )
            Spacer(Modifier.width(4.dp))
            // Accel or brake started the clip: the unit becomes a solid tag in that colour while it records.
            val g = com.ridetrack.app.hud.TriggerLights.speedTag(data.triggers)
            val tag = when (g) {
                com.ridetrack.app.hud.TriggerLights.SpeedTag.ACCEL -> DarkPalette.accel
                com.ridetrack.app.hud.TriggerLights.SpeedTag.BRAKE -> DarkPalette.brake
                null -> null
            }
            Text(
                Units.speedUnit,
                fontSize = 12.sp,
                fontWeight = if (tag != null) FontWeight.Bold else null,
                color = if (tag != null) Color.Black else c.muted,
                modifier = Modifier.padding(bottom = 8.dp)
                    .then(if (tag != null) Modifier.background(tag, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp) else Modifier)
                    .semantics { if (g != null) contentDescription = Units.speedUnit + if (g == com.ridetrack.app.hud.TriggerLights.SpeedTag.ACCEL) ", filming hard acceleration" else ", filming hard braking" },
            )
            if (data.gear != null) {
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text("GEAR", style = hudLabel, color = c.muted)
                    Text(
                        Format.gear(data.gear),
                        style = hudNumber.copy(fontSize = 30.sp, lineHeight = 32.sp),
                        color = if (data.gear == 0) RtColors.Ok else c.text,
                    )
                }
            }
        }
        if (data.rpm != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RevBar(data.rpm, data.redlineRpm)
                Text(Format.rpm(data.rpm) + " rpm", fontSize = 11.sp, color = c.muted, style = hudNumber)
            }
        }
        if (settings.layout != HudLayout.TOURING) LeanBlock(data, c, settings.theme)
        when (settings.layout) {
            HudLayout.MINIMAL -> Unit
            HudLayout.TOURING -> Cells(
                c,
                // Units go in the labels, so three-digit values fit the half-width cells.
                "Distance ${Units.distanceUnit}" to (data.distanceM?.let { Format.distanceValue(it) } ?: Format.DASH),
                "Time" to (data.elapsedMillis?.let(Format::clock) ?: Format.DASH),
                "Avg ${Units.speedUnit}" to Format.speedValue(data.avgSpeedMps),
                "Max ${Units.speedUnit}" to Format.speedValue(data.maxSpeedMps),
            )
            HudLayout.SPORT -> Cells(
                c,
                "G-force" to Format.g(data.combinedG),
                "Max lean" to Format.lean(data.maxLeanDeg),
                valueColors = listOf(RtColors.GForce, null),
            )
            HudLayout.TELEMETRY -> Cells(
                c,
                "Accel" to Format.gSigned(data.longitudinalG),
                "G-force" to Format.g(data.combinedG),
                "Heading" to Format.heading(data.headingDeg),
                "Time" to (data.elapsedMillis?.let(Format::clock) ?: Format.DASH),
                valueColors = listOf(
                    data.longitudinalG?.let { if (it < 0) RtColors.Brake else RtColors.Accel },
                    RtColors.GForce,
                    null,
                    null,
                ),
            )
        }
    }
}

/**
 * Left: the ride ("Riding 00:00", "Stopped 00:00", amber "GPS lost" while lost).
 * Right: the camera ("cam", "cam 00:12" while filming, 3 · 2 · 1 then "photo"). See [HudTopRow].
 */
@Composable
private fun StatusRow(data: HudData, c: HudColors) {
    val label = hudLabel.copy(letterSpacing = 0.4.sp, fontFeatureSettings = "tnum")
    Row(verticalAlignment = Alignment.CenterVertically) {
        val left = HudTopRow.left(data)
        if (data.status == HudStatus.GPS_LOST) {
            Icon(Icons.Outlined.GpsOff, contentDescription = null, tint = toneColor(left.tone, c), modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(left.text, style = label, color = toneColor(left.tone, c), maxLines = 1, softWrap = false)
        Spacer(Modifier.weight(1f))
        val right = HudTopRow.right(data)
        val filming = data.video != null || data.clipStartMillis != null
        if (right.tone == HudTopRow.Tone.REC || (right.tone == HudTopRow.Tone.PHONE && filming)) {
            Box(Modifier.size(6.dp).background(toneColor(right.tone, c), CircleShape))
            Spacer(Modifier.width(4.dp))
        }
        Text(right.text, style = label, color = toneColor(right.tone, c), maxLines = 1, softWrap = false)
    }
}

private fun toneColor(t: HudTopRow.Tone, c: HudColors): Color = when (t) {
    HudTopRow.Tone.TEXT -> c.text
    HudTopRow.Tone.MUTED -> c.muted
    HudTopRow.Tone.DIM -> c.muted.copy(alpha = 0.45f)
    HudTopRow.Tone.WARNING -> DarkPalette.warning
    HudTopRow.Tone.PAUSED -> DarkPalette.paused
    HudTopRow.Tone.REC -> DarkPalette.error
    HudTopRow.Tone.ACCENT -> DarkPalette.primary
    HudTopRow.Tone.PHONE -> PHONE_MIC_BLUE
}

/** The phone's own mic is recording: blue, so it stands apart from the DJI's grey and red. */
private val PHONE_MIC_BLUE = Color(0xFF60A5FA)

/**
 * "Start filming when I speak": how far the mic is above the background noise, as a slim bar,
 * with a tick at the sensitivity margin.
 * It turns the accent colour while it hears you, so the threshold can be tuned by eye.
 */
@Composable
private fun VoiceMeter(data: HudData, c: HudColors) {
    val level = data.micLevelDb
    val share = data.voiceShare
    fun frac(db: Float) = ((db - METER_MIN_DB) / (METER_MAX_DB - METER_MIN_DB)).coerceIn(0f, 1f)
    // While a ride listens, the bar is the voice gate's own check: the share of the last second
    // that sounded like talking, with the mark where it starts (or keeps) filming.
    val fill = share?.coerceIn(0f, 1f) ?: level?.let(::frac) ?: 0f
    val tick = if (share != null) data.voiceShareNeeded else frac(data.voiceMarginDb)
    // Loud enough but not voice-like: say so, rather than a bar past the mark that does nothing.
    val blocked = share == null && !data.speaking && !data.voiceLike && level != null && level >= data.voiceMarginDb
    val color = when { data.speaking -> DarkPalette.primary; blocked -> Color(0xFFFBBF24); else -> c.muted }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {
        contentDescription = when {
            share != null -> "Mic: ${(share * 100).toInt()} percent of the last second sounded like talking, films at ${(data.voiceShareNeeded * 100).toInt()} percent"
            level == null -> "Mic off"
            else -> "Mic ${level.toInt()} dB above background, films at ${data.voiceMarginDb.toInt()} dB" + if (blocked) ", but it doesn't sound like a voice" else ""
        }
    }) {
        Text(if (blocked) "NOT VOICE" else "MIC", style = hudLabel, color = color)
        Spacer(Modifier.width(6.dp))
        Layout(
            content = {
                Box(Modifier.background(c.muted.copy(alpha = 0.2f), RoundedCornerShape(2.dp)))
                Box(Modifier.background(color, RoundedCornerShape(2.dp)))
                Box(Modifier.background(c.text))
            },
            modifier = Modifier.weight(1f).height(8.dp),
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val bar = 4.dp.roundToPx()
            val track = measurables[0].measure(androidx.compose.ui.unit.Constraints.fixed(w, bar))
            val lvl = measurables[1].measure(androidx.compose.ui.unit.Constraints.fixed((w * fill).toInt().coerceAtLeast(0), bar))
            val mark = measurables[2].measure(androidx.compose.ui.unit.Constraints.fixed(2.dp.roundToPx(), h))
            layout(w, h) {
                track.place(0, (h - bar) / 2)
                lvl.place(0, (h - bar) / 2)
                mark.place((w * tick).toInt().coerceIn(0, w - mark.width), 0)
            }
        }
    }
}

/**
 * Two mics (a two-transmitter receiver): a slim bar per mic, always Voice and Engine (the mics
 * are fixed: helmet and back seat). When the receiver mixes them (Mono), the engine bar dims and
 * an amber line says how to fix it.
 */
@Composable
private fun TwoMicMeter(m: com.ridetrack.app.moments.TwoMicLevels, c: HudColors, triggers: Set<com.ridetrack.telemetry.model.RideEventType> = emptySet(), speaking: Boolean = false) {
    val mono = m.kind == com.ridetrack.app.moments.TwoMicKind.MONO
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Voice mic ${m.voiceDb.toInt()} dB, engine mic ${m.engineDb.toInt()} dB" + if (mono) ". One mic on both sides (receiver on Mono or Safety Track): set it to Stereo" else ""
        },
    ) {
        // The mic that set off the recording lights up in its colour; VOICE also while you're heard talking.
        LevelRow("VOICE", m.voiceDb, DarkPalette.primary, c, lit = speaking || com.ridetrack.telemetry.model.RideEventType.VOICE in triggers)
        LevelRow("ENGINE", m.engineDb, if (mono) c.muted.copy(alpha = 0.45f) else ENGINE_ORANGE, c, lit = com.ridetrack.telemetry.model.RideEventType.ENGINE_REV in triggers)
        if (mono) Text("One mic on both sides · set receiver to Stereo", style = hudLabel, color = DarkPalette.warning, maxLines = 2)
    }
}

@Composable
private fun LevelRow(label: String, db: Float, color: Color, c: HudColors, lit: Boolean = false) {
    val fill = ((db - DBFS_MIN) / -DBFS_MIN).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, style = hudLabel, color = if (lit) Color.Black else c.muted, maxLines = 1, softWrap = false,
            modifier = Modifier.width(48.dp).then(if (lit) Modifier.background(color, RoundedCornerShape(3.dp)).padding(horizontal = 3.dp) else Modifier),
        )
        Box(Modifier.weight(1f).height(4.dp).background(c.muted.copy(alpha = 0.2f), RoundedCornerShape(2.dp))) {
            Box(Modifier.fillMaxWidth(fill).height(4.dp).background(color, RoundedCornerShape(2.dp)))
        }
    }
}

/** The engine mic's colour, as on the editor's Engine row. */
private val ENGINE_ORANGE = Color(0xFFF97316)
/** The two-mic bars show dBFS from this (quiet) to 0 (loudest). */
private const val DBFS_MIN = -60f

/** The meter shows dB above the background noise. */
private const val METER_MIN_DB = 0f
private const val METER_MAX_DB = 24f

/** Tiny camera state: a dim dot + CAM while buffering, red dot + REC while saving. */
@Composable
fun CameraBadge(state: CameraIndicator, muted: Color, modifier: Modifier = Modifier) {
    val rec = state == CameraIndicator.REC
    Row(modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(if (rec) RtColors.Error else muted.copy(alpha = 0.6f), CircleShape))
        Spacer(Modifier.width(4.dp))
        Text(if (rec) "REC" else "CAM", style = hudLabel, color = if (rec) RtColors.Error else muted.copy(alpha = 0.8f), maxLines = 1)
    }
}

@Composable
private fun LeanBlock(data: HudData, c: HudColors, theme: HudTheme) {
    val lean = data.leanDeg
    val color = if (lean == null) RtColors.TextTertiary else if (theme == HudTheme.HIGH_CONTRAST) Color.White else leanColor(lean)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            // A lean started the clip: LEAN becomes a solid tag in the lean's colour while it records.
            val lit = com.ridetrack.app.hud.TriggerLights.leanLit(data.triggers)
            Box(Modifier.weight(1f).padding(bottom = 4.dp)) {
                Text(
                    "LEAN", style = hudLabel, color = if (lit) Color.Black else c.muted,
                    modifier = if (lit) Modifier.background(if (lean == null) c.muted else color, RoundedCornerShape(3.dp)).padding(horizontal = 3.dp) else Modifier,
                )
            }
            Text(Format.lean(lean), style = hudNumber.copy(fontSize = 26.sp, lineHeight = 28.sp), color = color)
        }
        if (lean == null) {
            data.leanNote?.let { Text(it, fontSize = 11.sp, color = c.muted) }
        } else {
            LeanBar(lean, color)
        }
    }
}

/** Thin bar: centre tick, fill toward the lean side (full = 60°). */
@Composable
private fun LeanBar(leanDeg: Double, color: Color) {
    Layout(
        content = {
            Box(Modifier.background(RtColors.Outline, RoundedCornerShape(2.dp)))
            Box(Modifier.background(RtColors.TextTertiary))
            Box(Modifier.background(color, RoundedCornerShape(2.dp)))
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp),
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val track = 4.dp.roundToPx()
        val tick = 2.dp.roundToPx()
        val fill = ((abs(leanDeg).coerceAtMost(60.0) / 60.0) * (w / 2)).toInt()
        val p0 = measurables[0].measure(androidx.compose.ui.unit.Constraints.fixed(w, track))
        val p1 = measurables[1].measure(androidx.compose.ui.unit.Constraints.fixed(tick, h))
        val p2 = measurables[2].measure(androidx.compose.ui.unit.Constraints.fixed(fill.coerceAtLeast(0), track))
        layout(w, h) {
            val top = (h - track) / 2
            p0.place(0, top)
            p2.place(if (leanDeg >= 0) w / 2 else w / 2 - fill, top)
            p1.place(w / 2 - tick / 2, 0)
        }
    }
}

@Composable
private fun Cells(c: HudColors, vararg cells: Pair<String, String>, valueColors: List<Color?> = emptyList()) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cells.toList().chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                pair.forEachIndexed { i, (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label.uppercase(), style = hudLabel, color = c.muted, maxLines = 1)
                        Text(
                            value,
                            style = hudNumber.copy(fontSize = 19.sp, lineHeight = 22.sp),
                            color = valueColors.getOrNull(row * 2 + i) ?: c.text,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Collapsed speed bubble; ring colour and icon-free text reflect status. */
@Composable
fun HudBubble(data: HudData, settings: HudSettings, modifier: Modifier = Modifier) {
    val c = hudColors(settings, data.demo)
    Column(
        modifier
            .size(76.dp)
            .background(c.bg, CircleShape)
            .border(2.dp, if (settings.theme == HudTheme.HIGH_CONTRAST) Color.White else statusColor(data.status), CircleShape)
            .semantics(mergeDescendants = true) { contentDescription = "Speed ${Format.speedWithUnit(data.speedMps)}" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(Format.speedValue(data.speedMps), style = hudNumber.copy(fontSize = 30.sp, lineHeight = 30.sp), color = c.text)
        // The camera row's right side, when it has something to say; otherwise the unit.
        val cam = HudTopRow.right(data)
        if (cam.tone == HudTopRow.Tone.REC || cam.tone == HudTopRow.Tone.ACCENT || cam.tone == HudTopRow.Tone.WARNING || cam.tone == HudTopRow.Tone.PHONE) {
            // "cam · phone" is too wide for the bubble: just "phone".
            Text(if (cam.text == "cam · phone") "phone" else cam.text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = toneColor(cam.tone, c), maxLines = 1, modifier = Modifier.offset(y = (-2).dp))
        } else {
            Text(Units.speedUnit, fontSize = 10.sp, color = c.muted, modifier = Modifier.offset(y = (-2).dp))
        }
    }
}
