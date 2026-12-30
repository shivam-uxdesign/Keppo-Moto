package com.ridetrack.app.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType

/**
 * The top of every Sound panel (the moment viewer's and the Reel editor's, 31 Dec 2026):
 * Original or Clean, hold to compare, and Clean's strength. [note] is the line under it
 * (the work as it goes, or what Clean did).
 */
@Composable
internal fun CleanTop(
    clean: Boolean,
    strength: CleanStrength,
    onClean: (Boolean) -> Unit,
    onStrength: (CleanStrength) -> Unit,
    onCompare: (Boolean) -> Unit,
    note: String?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(50)).background(RtColors.Surface).border(1.dp, RtColors.Hairline, RoundedCornerShape(50)).padding(3.dp)) {
                listOf(false to "Original", true to "Clean").forEach { (v, label) ->
                    Text(
                        label, style = RtType.button,
                        color = if (clean == v) RtColors.OnPrimary else RtColors.TextSecondary,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (clean == v) RtColors.Primary else RtColors.Surface)
                            .clickable(role = Role.RadioButton) { if (clean != v) onClean(v) }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised)
                    .border(1.dp, RtColors.Hairline, RoundedCornerShape(10.dp))
                    .semantics { contentDescription = "Hold to hear the original" }
                    .pointerInput(Unit) { detectTapGestures(onPress = { onCompare(true); tryAwaitRelease(); onCompare(false) }) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Hold to compare", style = RtType.button, color = RtColors.TextPrimary) }
        }
        if (clean) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("How much wind and engine to take out under your voice", style = RtType.caption, color = RtColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CleanStrength.entries.forEach { st -> CardOption(st.label, strength == st, Modifier.weight(1f)) { if (strength != st) onStrength(st) } }
                }
            }
        }
        Text(note ?: if (clean) "Short mic dropouts are smoothed too." else "As recorded.", style = RtType.caption, color = RtColors.TextTertiary)
    }
}

/**
 * A folded row: its name and, folded, what it's set to ([summary], in the accent while it
 * changes the sound); tap to open its controls.
 */
@Composable
internal fun FoldRow(title: String, summary: String, active: Boolean, open: Boolean, onOpen: (Boolean) -> Unit, body: @Composable () -> Unit) {
    Column {
        HorizontalDivider(color = RtColors.Hairline)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClickLabel = if (open) "Fold" else "Open") { onOpen(!open) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
            Text(summary, style = RtType.caption, color = if (active) RtColors.Primary else RtColors.TextSecondary)
            Text("›", style = RtType.body, color = RtColors.TextTertiary, modifier = Modifier.rotate(if (open) 90f else 0f))
        }
        if (open) Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { body() }
    }
}

/** What each folded row says about a sound's own rows. Pure. */
object FxSummary {
    /** Wind: its low cut, or "Auto (in Clean)" while Clean's own low cut and dropout repair work. */
    fun wind(fx: SoundFx, clean: Boolean): String = when {
        fx.windOn -> if (fx.lowCutHz > 0) "${fx.lowCutHz} Hz" else "Gusts tamed"
        clean -> "Auto (in Clean)"
        else -> "Off"
    }

    /** Tone: the preset it matches, or Custom; and Soften S. */
    fun tone(fx: SoundFx): String {
        val eq = fx.eqOn && fx.eq.any { it != 0f }
        val name = if (!eq) null else EqPreset.entries.firstOrNull { it.gains == fx.eq }?.label ?: "Custom"
        val s = fx.deEssOn && fx.deEss > 0f
        return when {
            name != null && s -> "$name · soften S"
            name != null -> name
            s -> "Soften S"
            else -> "Off"
        }
    }

    fun even(fx: SoundFx): String = if (fx.evenOn && fx.even > 0f) "${(fx.even * 100).toInt()}%" else "Off"

    fun fixes(fx: SoundFx): String = fx.fixes.count { it.mode != FixMode.KEEP }.let { n -> if (n == 0) "None" else "$n fixed" }
}
