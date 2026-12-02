package com.ridetrack.app.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ridetrack.app.share.MomentField
import com.ridetrack.app.share.MomentLayout
import com.ridetrack.app.share.MomentOverlay
import com.ridetrack.app.share.ShareCardData
import com.ridetrack.app.share.ShareStyle
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The Overlays card's tabs: the Share page's designs, then what was on the video before them. */
internal val OVERLAY_TABS = listOf("Live", "Ride cards", "Details", "Callouts", "Title & stats")

/** What the Overlays card changes; the editor turns each into an undoable edit. */
internal class OverlayActions(
    val setLive: (MomentLayout?) -> Unit,
    val toggleField: (MomentField) -> Unit,
    /** A new ride card at the playhead, or the selected one's design changed. */
    val pickCard: (ShareStyle) -> Unit,
    val addCallout: (StickerKind) -> Unit,
    val setSet: (label: String, f: (Overlays.Set) -> Overlays.Set) -> Unit,
    val useForNew: () -> Unit,
)

/**
 * The Overlays card: the live design (numbers that follow the ride), ride cards placed on the
 * timeline, which details the live design shows, callouts and the title and stats cards. Each
 * design shows as a small preview, drawn by the Share page's own renderers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverlaysCardBody(
    tab: String,
    o: StudioOptions,
    set: Overlays.Set,
    /** The ride card selected on the timeline (its design is what a tap changes); null = taps add one. */
    selectedCard: ShareStyle?,
    share: ShareOnReel,
    sample: MomentOverlay?,
    data: ShareCardData?,
    act: OverlayActions,
) {
    when (tab) {
        "Live" -> {
            Text("Numbers that follow the ride on every clip, as on the Share page.", style = RtType.caption, color = RtColors.TextSecondary)
            Spacer(Modifier.height(10.dp))
            val thumbs by produceState<Map<MomentLayout, Bitmap>>(emptyMap(), sample, o.liveFields) {
                val s = sample ?: return@produceState
                value = withContext(Dispatchers.Default) {
                    MomentLayout.entries.associateWith { l ->
                        Bitmap.createBitmap(THUMB_W, THUMB_H, Bitmap.Config.ARGB_8888).also { b ->
                            val c = Canvas(b)
                            c.drawColor(THUMB_BG)
                            runCatching { share.live(c, THUMB_W, THUMB_H, s, o.liveFields, l) }
                        }
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile("Off", null, o.live == null) { act.setLive(null) }
                MomentLayout.entries.forEach { l -> Tile(l.label, thumbs[l], o.live == l) { act.setLive(l) } }
            }
            UseForNew(act)
        }
        "Ride cards" -> {
            Text(
                if (selectedCard != null) "Tap a design to change the selected card." else "Tap a design to add it at the playhead. Drag or stretch it on the timeline.",
                style = RtType.caption, color = RtColors.TextSecondary,
            )
            Spacer(Modifier.height(10.dp))
            if (data == null) {
                Text("Ride cards need a ride: this Reel is only phone videos.", style = RtType.body, color = RtColors.TextTertiary)
            } else {
                val thumbs by produceState<Map<ShareStyle, Bitmap>>(emptyMap(), data) {
                    // One at a time, so the first ones show while the rest are made.
                    ShareStyle.entries.forEach { st ->
                        val b = withContext(Dispatchers.Default) { runCatching { Bitmap.createScaledBitmap(share.card(data, st), THUMB_W, THUMB_H, true) }.getOrNull() }
                        if (b != null) value = value + (st to b)
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShareStyle.entries.forEach { st -> Tile(st.label, thumbs[st], selectedCard == st) { act.pickCard(st) } }
                }
            }
            UseForNew(act)
        }
        "Details" -> {
            Text(
                if (o.live == null) "Pick a live design first (Live)." else "What the live design shows, where the ride has it.",
                style = RtType.caption, color = RtColors.TextSecondary,
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MomentField.entries.forEach { f -> CardOption(f.label, f in o.liveFields) { act.toggleField(f) } }
            }
            UseForNew(act)
        }
        "Callouts" -> {
            Text("Point at something, or show one number on its own.", style = RtType.caption, color = RtColors.TextSecondary)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CardOption("Arrow", false) { act.addCallout(StickerKind.ARROW) }
                CardOption("Circle", false) { act.addCallout(StickerKind.CIRCLE) }
                CardOption("Speed gauge", set.speed == SpeedShow.GAUGE) { act.setSet(if (set.speed == SpeedShow.GAUGE) "No speed gauge" else "Speed gauge") { it.copy(speed = if (it.speed == SpeedShow.GAUGE) SpeedShow.OFF else SpeedShow.GAUGE) } }
                CardOption("Speed badge", set.speed == SpeedShow.BADGE) { act.setSet(if (set.speed == SpeedShow.BADGE) "No speed badge" else "Speed badge") { it.copy(speed = if (it.speed == SpeedShow.BADGE) SpeedShow.OFF else SpeedShow.BADGE) } }
                CardOption("Dash", set.speed == SpeedShow.DASH) { act.setSet(if (set.speed == SpeedShow.DASH) "No dash" else "Dash speed") { it.copy(speed = if (it.speed == SpeedShow.DASH) SpeedShow.OFF else SpeedShow.DASH) } }
                CardOption("Lean", set.lean) { act.setSet(if (set.lean) "No lean" else "Lean") { it.copy(lean = !it.lean) } }
                // Older Reels may have it on: it can still be turned off here.
                if (set.redline) CardOption("Redline light", true) { act.setSet("No redline light") { it.copy(redline = false) } }
            }
            if (o.live != null && set.speed != SpeedShow.OFF) {
                Spacer(Modifier.height(8.dp))
                Text("The live design shows the speed too: turn one off so it shows once.", style = RtType.caption, color = RtColors.TextTertiary)
            }
        }
        else -> {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CardOption("Title at the start", set.title) { act.setSet(if (set.title) "No title card" else "Title card") { it.copy(title = !it.title) } }
                CardOption("Stats at the end", set.stats) { act.setSet(if (set.stats) "No stats card" else "Stats card") { it.copy(stats = !it.stats) } }
                CardOption("Map on them", set.map) { act.setSet(if (set.map) "No map" else "Map") { it.copy(map = !it.map) } }
            }
            Spacer(Modifier.height(12.dp))
            Text("Their look", style = RtType.caption, color = RtColors.TextSecondary)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CardLook.entries.forEach { look -> CardOption(look.label, set.cards == look) { act.setSet("Cards: ${look.label}") { it.copy(cards = look) } } }
            }
            UseForNew(act)
        }
    }
}

@Composable
private fun UseForNew(act: OverlayActions) {
    Spacer(Modifier.height(12.dp))
    Text(
        "Use for new Reels", style = RtType.button, color = RtColors.Primary,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = act.useForNew).padding(vertical = 8.dp, horizontal = 4.dp),
    )
}

/** A design to pick: its small preview (a dash while it's being made) and its name; lit when on. */
@Composable
private fun Tile(label: String, thumb: Bitmap?, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(72.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.RadioButton, onClickLabel = label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp, 114.dp).clip(RoundedCornerShape(8.dp)).background(Color(THUMB_BG))
                .border(if (on) 2.dp else 1.dp, if (on) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) Image(thumb.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp, 114.dp).clip(RoundedCornerShape(8.dp)))
            else if (label == "Off") Text("Off", style = RtType.caption, color = RtColors.TextTertiary)
        }
        Text(label, style = RtType.caption, color = if (on) RtColors.TextPrimary else RtColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

private const val THUMB_W = 216
private const val THUMB_H = 384
private const val THUMB_BG = 0xFF2A2F36.toInt()
