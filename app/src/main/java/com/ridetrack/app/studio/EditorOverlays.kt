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
    /** Draws the pictures; [frame] is a still of the rider's clip to draw them on. */
    pics: OverlayPics? = null,
    frame: Bitmap? = null,
    card: RideCard? = null,
    vibe: Vibe = Vibe.VLOG,
) {
    when (tab) {
        "Live" -> {
            Text("Numbers that follow the ride on every clip, as on the Share page.", style = RtType.caption, color = RtColors.TextSecondary)
            Spacer(Modifier.height(10.dp))
            val thumbs by produceState<Map<MomentLayout, Bitmap>>(emptyMap(), sample, o.liveFields, frame) {
                val s = sample ?: return@produceState
                value = withContext(Dispatchers.Default) {
                    MomentLayout.entries.associateWith { l ->
                        pics?.live(frame, s, o.liveFields, l) ?: Bitmap.createBitmap(THUMB_W, THUMB_H, Bitmap.Config.ARGB_8888).also { b ->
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
            val calls by produceState<Map<String, Bitmap>>(emptyMap(), frame, vibe, pics) {
                val p = pics ?: return@produceState
                val out = mutableMapOf<String, Bitmap>()
                withContext(Dispatchers.Default) {
                    listOf("arrow", "circle", "gauge", "badge", "dash", "lean").forEach { k ->
                        out[k] = when (k) {
                            "arrow" -> p.callout(frame, StickerKind.ARROW, vibe)
                            "circle" -> p.callout(frame, StickerKind.CIRCLE, vibe)
                            "gauge" -> p.callout(frame, StickerKind.SPEED, vibe)
                            "lean" -> p.callout(frame, StickerKind.LEAN, vibe)
                            else -> p.speed(frame, k == "dash", vibe)
                        }
                        value = out.toMap()
                    }
                }
            }
            fun pic(k: String) = calls[k]?.asImageBitmap()
            Text("Add at the playhead", style = RtType.label, color = RtColors.TextPrimary)
            Text("Point at something. Drag or stretch it on the timeline after.", style = RtType.caption, color = RtColors.TextSecondary)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PictureTile("Arrow", pic("arrow"), false) { act.addCallout(StickerKind.ARROW) }
                PictureTile("Circle", pic("circle"), false) { act.addCallout(StickerKind.CIRCLE) }
            }
            Spacer(Modifier.height(16.dp))
            Text("Speed and lean, all the way through", style = RtType.label, color = RtColors.TextPrimary)
            Text("Tap again to take it away. The speed shows one way at a time.", style = RtType.caption, color = RtColors.TextSecondary)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PictureTile("Gauge", pic("gauge"), set.speed == SpeedShow.GAUGE) { act.setSet(if (set.speed == SpeedShow.GAUGE) "No speed gauge" else "Speed gauge") { it.copy(speed = if (it.speed == SpeedShow.GAUGE) SpeedShow.OFF else SpeedShow.GAUGE) } }
                PictureTile("Badge", pic("badge"), set.speed == SpeedShow.BADGE) { act.setSet(if (set.speed == SpeedShow.BADGE) "No speed badge" else "Speed badge") { it.copy(speed = if (it.speed == SpeedShow.BADGE) SpeedShow.OFF else SpeedShow.BADGE) } }
                PictureTile("Dash", pic("dash"), set.speed == SpeedShow.DASH) { act.setSet(if (set.speed == SpeedShow.DASH) "No dash" else "Dash speed") { it.copy(speed = if (it.speed == SpeedShow.DASH) SpeedShow.OFF else SpeedShow.DASH) } }
                PictureTile("Lean", pic("lean"), set.lean) { act.setSet(if (set.lean) "No lean" else "Lean") { it.copy(lean = !it.lean) } }
            }
            // Older Reels may have it on: it can still be turned off here.
            if (set.redline) { Spacer(Modifier.height(8.dp)); CardOption("Redline light", true) { act.setSet("No redline light") { it.copy(redline = false) } } }
            if (o.live != null && set.speed != SpeedShow.OFF) {
                Spacer(Modifier.height(8.dp))
                Text("The live design shows the speed too: turn one off so it shows once.", style = RtType.caption, color = RtColors.TextTertiary)
            }
        }
        else -> {
            val endOn = set.stats
            val back = o.cardSet.back ?: if (o.map) TitleBack.MAP else TitleBack.RIDE
            // The two cards as they'll look, then each look and background as a picture.
            val cardPics by produceState<Map<String, Bitmap>>(emptyMap(), frame, card, o.cardSet, o.cards, o.map, o.watermark, endOn, pics) {
                val p = pics ?: return@produceState
                val c = card ?: return@produceState
                val out = mutableMapOf<String, Bitmap>(); out.putAll(value)
                kotlinx.coroutines.delay(250)
                withContext(Dispatchers.Default) {
                    out["title"] = p.title(frame, c, o.cardSet, back, o.cards, endOn); value = out.toMap()
                    out["end"] = p.end(c, o.cardSet, o.map, o.watermark, o.cards); value = out.toMap()
                    CardLook.entries.forEach { l -> kotlinx.coroutines.yield(); out["look:${l.name}"] = p.title(frame, c, o.cardSet, back, l, endOn); value = out.toMap() }
                    TitleBack.entries.forEach { b -> kotlinx.coroutines.yield(); out["back:${b.name}"] = p.title(frame, c, o.cardSet, b, o.cards, endOn); value = out.toMap() }
                }
            }
            fun pic(k: String) = cardPics[k]?.asImageBitmap()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PictureTile(if (set.title) "Title · on" else "Title · off", pic("title"), set.title, width = 96, height = 170) { act.setSet(if (set.title) "No title card" else "Title card") { it.copy(title = !it.title) } }
                PictureTile(if (set.stats) "End card · on" else "End card · off", pic("end"), set.stats, width = 96, height = 170) { act.setSet(if (set.stats) "No end card" else "End card") { it.copy(stats = !it.stats) } }
            }
            Text("Tap a card to add it or take it away.", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            if (set.title || set.stats) {
                Section("Look")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CardLook.entries.forEach { look -> PictureTile(look.label, pic("look:${look.name}"), set.cards == look) { act.setSet("Cards: ${look.label}") { it.copy(cards = look) } } }
                }
            }
            if (set.title) TitleCardOptions(o.cardSet, back, titleMs, act) { b -> pic("back:${b.name}") }
            if (set.stats) EndCardOptions(o.cardSet, set.map, act)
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
private fun TitleCardOptions(cs: CardSet, back: TitleBack, titleMs: Long?, act: OverlayActions, backPic: (TitleBack) -> androidx.compose.ui.graphics.ImageBitmap?) {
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
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TitleBack.entries.forEach { b -> PictureTile(b.label, backPic(b), back == b) { act.setCards("Title over: ${b.label.lowercase()}") { it.copy(back = b) } } }
    }
    Spacer(Modifier.height(8.dp))
    Text("Where", style = RtType.caption, color = RtColors.TextTertiary)
    Spacer(Modifier.height(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardOption("Auto", cs.pos == null) { act.setCards("Title: auto place") { it.copy(pos = null) } }
        CardPos.entries.forEach { p -> CardOption(p.label, cs.pos == p) { act.setCards("Title: ${p.label.lowercase()}") { it.copy(pos = p) } } }
    }
    Spacer(Modifier.height(8.dp))
    Text("Comes in", style = RtType.caption, color = RtColors.TextTertiary)
    Spacer(Modifier.height(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
private fun EndCardOptions(cs: CardSet, mapOn: Boolean, act: OverlayActions) {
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
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardOption("Route map behind the numbers", mapOn) { act.setSet(if (mapOn) "No map" else "Map") { it.copy(map = !it.map) } }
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
