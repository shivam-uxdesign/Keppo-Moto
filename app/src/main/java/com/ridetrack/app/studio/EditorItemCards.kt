package com.ridetrack.app.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlin.math.roundToInt

/**
 * One-tap looks for a clip, now made of the Adjust card's own sliders (a clip's old colour look,
 * [ClipColor], is still played as it was; new looks are adjustments only).
 */
internal val CLIP_LOOKS: List<Pair<String, Adjust>> = listOf(
    "None" to Adjust(),
    "Punchy" to Adjust(contrast = 0.3f, saturation = 0.3f),
    "Warm" to Adjust(exposure = 0.05f, temperature = 0.4f),
    "Cool" to Adjust(temperature = -0.4f, saturation = -0.1f),
    "Mono" to Adjust(contrast = 0.15f, saturation = -1f),
    "Dusk" to Adjust(exposure = -0.15f, contrast = 0.1f, saturation = -0.1f, temperature = 0.25f),
)

/** The clip's looks and the style's own colour, at the top of its Adjust card. */
@Composable
internal fun ClipLookRow(a: Adjust, styleOn: Boolean, onLook: (String, Adjust) -> Unit, onStyle: () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CLIP_LOOKS.forEach { (name, look) -> Pill(name, a == look) { onLook(name, look) } }
        Pill(if (styleOn) "✓ Style's colour" else "Style's colour", styleOn, onStyle)
    }
}

@Composable
private fun Pill(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, style = RtType.button, color = if (on) RtColors.TextPrimary else RtColors.TextSecondary,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) RtColors.Primary.copy(alpha = 0.18f) else RtColors.SurfaceRaised)
            .border(1.dp, if (on) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

/** A sound level on a precision dial (0–150 %, clicks at 0 and 100 %), with Mute under it. */
@Composable
internal fun LevelBody(level: Float, onLevel: (Float) -> Unit, onEnd: () -> Unit, onMute: () -> Unit, note: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrecisionDial(level * 100f, 0f..150f, 0.4f, { "${it.roundToInt()}%" }, listOf(0f, 100f), { v -> onLevel(v / 100f) }, onEnd)
        CardOption(if (level == 0f) "✓ Muted" else "Mute", level == 0f, Modifier.fillMaxWidth(), onMute)
        note?.let { Text(it, style = RtType.caption, color = RtColors.TextTertiary) }
    }
}

/** A video on top's ready-made places. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaceBody(onPlace: (LayerPreset) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LayerPreset.entries.forEach { pr -> CardOption(pr.label, false, Modifier.width(150.dp)) { onPlace(pr) } }
    }
}

/** The Crop card's tabs. */
internal val CROP_TABS = listOf("Frame", "Turn", "Camera")
