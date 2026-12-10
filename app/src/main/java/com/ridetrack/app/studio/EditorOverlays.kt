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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    /** The title and end cards' words and look. */
    val setCards: (label: String, f: (CardSet) -> CardSet) -> Unit = { _, _ -> },
    /** How long the title shows. */
    val titleLength: (Long) -> Unit = {},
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
    /** How long the title shows now; null = no title. */
    titleMs: Long? = null,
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
            if (set.title) TitleCardOptions(o.cardSet, o.map, titleMs, act)
            if (set.stats) EndCardOptions(o.cardSet, act)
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

/** The title card: its words, the small line under it, what's behind it, where, how long, how it comes in. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TitleCardOptions(cs: CardSet, mapOn: Boolean, titleMs: Long?, act: OverlayActions) {
    Section("Title")
    CardText(cs.titleText, "The ride's name") { t -> act.setCards("Title words") { it.copy(titleText = t) } }
    Spacer(Modifier.height(8.dp))
    Text("Under it", style = RtType.caption, color = RtColors.TextTertiary)
    Spacer(Modifier.height(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardFact.entries.forEach { f ->
            val on = f in cs.titleFacts
            CardOption(f.label, on) { act.setCards(if (on) "No ${f.label.lowercase()} on the title" else "${f.label} on the title") { it.copy(titleFacts = if (on) it.titleFacts - f else it.titleFacts + f) } }
        }
    }
    if (cs.titleFacts.any { it in cs.endFacts && it != CardFact.DAY }) {
        Text("Numbers the end card shows aren't repeated on the title.", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 4.dp))
    }
    Spacer(Modifier.height(8.dp))
    Text("Behind it", style = RtType.caption, color = RtColors.TextTertiary)
    Spacer(Modifier.height(4.dp))
    val back = cs.back ?: if (mapOn) TitleBack.MAP else TitleBack.RIDE
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TitleBack.entries.forEach { b -> CardOption(b.label, back == b) { act.setCards("Title over: ${b.label.lowercase()}") { it.copy(back = b) } } }
    }
    Spacer(Modifier.height(8.dp))
    Text("Where", style = RtType.caption, color = RtColors.TextTertiary)
    Spacer(Modifier.height(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardOption("Auto", cs.pos == null) { act.setCards("Title: auto place") { it.copy(pos = null) } }
        CardPos.entries.forEach { p -> CardOption(p.label, cs.pos == p) { act.setCards("Title: ${p.label.lowercase()}") { it.copy(pos = p) } } }
        CardIn.entries.forEach { e -> CardOption(e.label, cs.entrance == e) { act.setCards("Title: ${e.label.lowercase()}") { it.copy(entrance = e) } } }
    }
    if (titleMs != null) {
        Spacer(Modifier.height(8.dp))
        var ms by remember(titleMs) { mutableFloatStateOf(titleMs.toFloat()) }
        Text("Shows for %.1f s".format(ms / 1000f), style = RtType.caption, color = RtColors.TextTertiary)
        Slider(
            ms, { ms = it }, valueRange = Cards.MIN_MS.toFloat()..Cards.MAX_MS.toFloat(), steps = 9,
            onValueChangeFinished = { act.titleLength(ms.toLong()) },
            colors = SliderDefaults.colors(thumbColor = RtColors.Primary, activeTrackColor = RtColors.Primary),
        )
    }
}

/** The end card: which numbers, in what order, a last line, the handle and the mark. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EndCardOptions(cs: CardSet, act: OverlayActions) {
    Section("End card")
    Text("Tap to add or take away; they show in the order you turn them on.", style = RtType.caption, color = RtColors.TextTertiary)
    Spacer(Modifier.height(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardFact.entries.filter { it != CardFact.DAY }.forEach { f ->
            val n = cs.endFacts.indexOf(f)
            CardOption(if (n >= 0) "${n + 1}  ${f.label}" else f.label, n >= 0) {
                act.setCards(if (n >= 0) "No ${f.label.lowercase()} at the end" else "${f.label} at the end") { it.copy(endFacts = if (f in it.endFacts) it.endFacts - f else it.endFacts + f) }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    CardText(cs.signOff, "A last line, like \"See you on the next one\"") { t -> act.setCards("Last line") { it.copy(signOff = t) } }
    Spacer(Modifier.height(8.dp))
    CardText(cs.handle, "@handle (your brand kit's when empty)") { t -> act.setCards("Handle") { it.copy(handle = t) } }
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CardOption("Keppo mark big enough to read", cs.bigMark) { act.setCards(if (cs.bigMark) "Small mark" else "Readable mark") { it.copy(bigMark = !it.bigMark) } }
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(16.dp))
    Text(title, style = RtType.label, color = RtColors.TextPrimary)
    Spacer(Modifier.height(6.dp))
}

/** A line of the card's words: saved as typed; empty = the default ([hint]). */
@Composable
private fun CardText(value: String?, hint: String, onChange: (String?) -> Unit) {
    var text by remember { mutableStateOf(value.orEmpty()) }
    OutlinedTextField(
        text, { t -> text = t.take(60); onChange(text.trim().ifEmpty { null }) },
        placeholder = { Text(hint, style = RtType.body, color = RtColors.TextTertiary) },
        singleLine = true, textStyle = RtType.body.copy(color = RtColors.TextPrimary),
        modifier = Modifier.fillMaxWidth(),
    )
}
