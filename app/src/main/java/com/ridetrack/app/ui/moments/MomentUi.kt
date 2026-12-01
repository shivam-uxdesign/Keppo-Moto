package com.ridetrack.app.ui.moments

import androidx.compose.runtime.ReadOnlyComposable
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.ridetrack.app.moments.Moment
import com.ridetrack.app.moments.MomentKind
import com.ridetrack.app.moments.MomentSource
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.telemetry.model.RideEventType
import java.util.Locale
import kotlin.math.abs

/** Dot colour for a moment: what kind of event it was. */
@Composable
@ReadOnlyComposable
fun momentColor(m: Moment): Color = when {
    m.source == MomentSource.MANUAL -> RtColors.Error
    m.source == MomentSource.GPS_LOST -> RtColors.Warning
    else -> eventColor(m)
}

@Composable
@ReadOnlyComposable
private fun eventColor(m: Moment): Color = when (m.primaryType) {
    RideEventType.HARD_BRAKE -> RtColors.Brake
    RideEventType.STRONG_ACCELERATION -> RtColors.Accel
    RideEventType.SIGNIFICANT_LEAN -> if ((m.peakValue ?: 0.0) < 0) RtColors.Left else RtColors.Right
    else -> if (m.kind == MomentKind.PHOTO) RtColors.TextPrimary else RtColors.Primary
}

fun momentTitle(m: Moment): String {
    if (m.kind == MomentKind.PHOTO) return "Photo"
    if (m.source == MomentSource.MANUAL) return "Your video"
    if (m.source == MomentSource.GPS_LOST) return "GPS lost"
    val v = m.peakValue
    val parts = m.types.sortedBy { it.ordinal }.map {
        when (it) {
            RideEventType.HARD_BRAKE -> "Hard braking"
            RideEventType.STRONG_ACCELERATION -> "Acceleration"
            RideEventType.SIGNIFICANT_LEAN -> "Lean"
            RideEventType.VOICE -> "Talking"
            RideEventType.ENGINE_REV -> "Engine"
            else -> it.name.lowercase().replace('_', ' ')
        }
    }
    val value = when (m.primaryType) {
        RideEventType.SIGNIFICANT_LEAN -> v?.let { "${abs(it).toInt()}° ${if (it < 0) "L" else "R"}" }
        RideEventType.HARD_BRAKE, RideEventType.STRONG_ACCELERATION -> v?.let { String.format(Locale.US, "%.2f G", abs(it)) }
        else -> null
    }
    if (parts.isEmpty()) return "Clip"
    return listOfNotNull(parts.joinToString(" + "), value).joinToString(" · ")
}

fun momentSubtitle(m: Moment): String =
    listOfNotNull(Format.timeOfDay(m.timeMillis), m.speedMps?.let { Format.speedWithUnit(it) }).joinToString(" · ")

@Composable
fun rememberMoments(rideId: String): List<Moment> {
    val c = appContainer()
    val flow = remember(rideId) { c.moments.observe(rideId) }
    val list by flow.collectAsState(initial = emptyList())
    return list
}

/** Round map pin: the thumbnail cropped to a circle inside a coloured ring. */
fun circlePin(thumb: Bitmap?, ring: Color, sizePx: Int, ringPx: Float, empty: Color): Bitmap {
    val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val r = sizePx / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = ring.toArgb()
    c.drawCircle(r, r, r, paint)
    val inner = r - ringPx
    if (thumb != null) {
        val scale = (inner * 2) / minOf(thumb.width, thumb.height)
        val m = android.graphics.Matrix().apply {
            setScale(scale, scale)
            postTranslate(r - thumb.width * scale / 2, r - thumb.height * scale / 2)
        }
        paint.shader = BitmapShader(thumb, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
    } else {
        paint.color = empty.toArgb()
    }
    c.drawCircle(r, r, inner, paint)
    return out
}

/** Chip colour by where a keyword came from: the ride, sound, the picture, or the rider. */
@androidx.compose.runtime.Composable
fun keywordColor(kind: com.ridetrack.app.moments.MomentKeyword.Kind): androidx.compose.ui.graphics.Color = when (kind) {
    com.ridetrack.app.moments.MomentKeyword.Kind.RIDE -> com.ridetrack.app.ui.theme.RtColors.Primary
    com.ridetrack.app.moments.MomentKeyword.Kind.SOUND -> com.ridetrack.app.ui.theme.RtColors.Left
    com.ridetrack.app.moments.MomentKeyword.Kind.SCENE -> com.ridetrack.app.ui.theme.RtColors.Ok
    com.ridetrack.app.moments.MomentKeyword.Kind.OWN -> com.ridetrack.app.ui.theme.RtColors.Warning
}

/**
 * What the rider said, cleaned for reading: "umm", "aaah", "hmm" and the like go, and a sentence
 * the next one starts over is dropped. The words as said stay on the moment. Pure.
 */
fun cleanSaid(text: String): String {
    val filler = Regex("(?i)(?<![\\p{L}])(u+m+|u+h+|h+m+|a+h+|e+r+m*|e+h+)(?![\\p{L}])[,.…]*\\s*")
    val noFillers = text.replace(filler, "")
        .replace(Regex("\\s{2,}"), " ").trim()
    val sentences = noFillers.split(Regex("(?<=[.!?…])\\s+")).filter { it.isNotBlank() }
    val kept = sentences.filterIndexed { i, sn ->
        val next = sentences.getOrNull(i + 1) ?: return@filterIndexed true
        !com.ridetrack.app.studio.JumpCuts.falseStart(sn.trimEnd('.', '!', '?', '…', ','), next)
    }
    return kept.joinToString(" ").replaceFirstChar { it.uppercase() }
}
