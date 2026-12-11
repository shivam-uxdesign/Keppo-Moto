package com.ridetrack.app.studio

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.moments.Thumb
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import java.io.File

/*
 * One look for every page about one Reel (a made Reel, an idea, a plan): a top bar, the shots as a
 * strip (wider = longer, a colour per part), a focused shot's card, the chat, and the box with the
 * round Edit button. White means "you do this" (Post, Edit); teal means Keppo (send, Make it).
 */

/** A colour per part of the Reel (its script's sections), in order, repeating. */
@Composable
internal fun partColor(section: Int): Color = when (section.mod(4)) {
    0 -> RtColors.Left
    1 -> RtColors.Primary
    2 -> Color(0xFFFB7185)
    else -> RtColors.Warning
}

/**
 * The top bar: back, the name and a line under it, then (when there is a video) the cover with ▶
 * to play it, the page's one action ([action]: Post in white, Make it in teal) and ⋯.
 */
@Composable
internal fun ReelPageTop(
    title: String,
    sub: String,
    onBack: () -> Unit,
    cover: File? = null,
    onPlay: (() -> Unit)? = null,
    action: String? = null,
    actionTeal: Boolean = false,
    actionEnabled: Boolean = true,
    onAction: () -> Unit = {},
    onMore: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("‹", style = RtType.title, color = RtColors.TextPrimary, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack).padding(horizontal = 14.dp, vertical = 4.dp))
        Column(Modifier.weight(1f)) {
            Text(title.ifBlank { "Untitled" }, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = RtType.caption, color = RtColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onPlay != null) {
            Box(
                Modifier.padding(end = 8.dp).width(32.dp).height(52.dp).clip(RoundedCornerShape(8.dp)).background(RtColors.SurfaceRaised)
                    .clickable(role = Role.Button, onClickLabel = "Play the Reel", onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                cover?.takeIf { it.isFile }?.let { Thumb(it, Modifier.matchParentSize()) }
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play the Reel", tint = Color.White, modifier = Modifier.size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).padding(2.dp))
            }
        }
        action?.let { a ->
            Text(
                a, style = RtType.button,
                color = when { !actionEnabled -> RtColors.TextTertiary; actionTeal -> RtColors.OnPrimary; else -> RtColors.OnInverse },
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(when { !actionEnabled -> RtColors.Surface; actionTeal -> RtColors.Primary; else -> RtColors.Inverse })
                    .clickable(role = Role.Button, enabled = actionEnabled, onClick = onAction).padding(horizontal = 16.dp, vertical = 11.dp),
            )
        }
        if (onMore != null) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = RtColors.TextPrimary, modifier = Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onMore).padding(10.dp))
        }
    }
}

/** Width of a shot in the strip: by its length, so the strip reads like a small timeline. */
private fun shotWidth(durMs: Long) = (durMs / 1000f * 14f).coerceIn(48f, 120f).dp

/**
 * The shots as a strip of real frames, wider = longer, a coloured bar for its part under each. A
 * tap focuses one (the others fade; tap it again to let go). [missing] shots are dashed, "Film it".
 */
@Composable
internal fun ShotRow(
    cards: List<ShotCard>,
    focus: Int?,
    onFocus: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    lit: Set<Int> = emptySet(),
    missing: Set<Int> = emptySet(),
    label: String? = null,
) {
    Column(modifier) {
        label?.let { Text(it.uppercase(), style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)) }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            cards.forEachIndexed { i, card ->
                val on = focus == i
                val gone = i in missing
                Column(
                    Modifier.width(shotWidth(card.durMs)).alpha(if (focus != null && !on) 0.45f else 1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = if (on) "Let go of shot ${i + 1}" else "Talk about shot ${i + 1}") { onFocus(if (on) null else i) },
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(8.dp))
                            .border(if (on || i in lit) 2.dp else if (gone) 1.5.dp else 0.dp, if (on || i in lit) RtColors.Primary else if (gone) RtColors.Warning else Color.Transparent, RoundedCornerShape(8.dp)),
                    ) {
                        if (!gone) ClipFrame(card.file, card.inMs, Modifier.fillMaxWidth().height(96.dp))
                        Text("${i + 1}", style = RtType.caption, color = Color.White, modifier = Modifier.padding(5.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 4.dp))
                        Text(
                            if (gone) "Film it" else "%.1f s".format(card.durMs / 1000.0), style = RtType.caption,
                            color = if (gone) RtColors.Warning else Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = if (gone) 0f else 0.45f)).padding(horizontal = 4.dp),
                        )
                        if (card.hand) Icon(Icons.Rounded.Lock, contentDescription = "Trimmed by you", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(16.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(2.dp))
                    }
                    Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(partColor(card.section)))
                }
            }
        }
    }
}

/**
 * The focused shot: [preview] plays it, and its words, to start or end the shot on one (it's then
 * locked: Studio leaves it). [onTrim] null: the shot can't be trimmed here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FocusCard(
    card: ShotCard,
    index: Int,
    busy: Boolean,
    onClose: () -> Unit,
    onTrim: ((start: Boolean, WordTimes.Word) -> Unit)?,
    preview: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    var start by remember(card) { mutableStateOf(true) }
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.Surface).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        preview(Modifier.width(72.dp).height(128.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Shot ${index + 1} · %.1f s".format(card.durMs / 1000.0), style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.Close, contentDescription = "Let go of this shot", tint = RtColors.TextTertiary, modifier = Modifier.size(32.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose).padding(6.dp))
            }
            if (onTrim == null || card.words.isEmpty()) {
                Text(if (onTrim == null) "Ask about this shot in the box below." else "No words in this shot: it's cut on the picture. Ask below to change it.", style = RtType.caption, color = RtColors.TextTertiary)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tap a word to", style = RtType.caption, color = RtColors.TextTertiary)
                    listOf(true to "start here", false to "end here").forEach { (s, label) ->
                        Text(label, style = RtType.caption, color = if (start == s) RtColors.OnPrimary else RtColors.TextPrimary,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (start == s) RtColors.Primary else RtColors.SurfaceRaised).clickable(role = Role.RadioButton) { start = s }.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
                FlowRow(Modifier.fillMaxWidth().heightIn(max = 78.dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    card.words.forEach { w ->
                        val inside = w.startMs >= card.inMs - 100 && w.endMs <= card.outMs + 100
                        Text(
                            w.text, style = RtType.body, color = if (inside) RtColors.TextPrimary else RtColors.TextTertiary,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, enabled = !busy, onClickLabel = if (start) "Start here" else "End here") { onTrim(start, w) }.padding(horizontal = 3.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Quick asks, one tap each. */
@Composable
internal fun QuickAsks(chips: List<String>, enabled: Boolean, onAsk: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach { chip ->
            Text(chip, style = RtType.caption, color = RtColors.TextPrimary, modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, RtColors.Outline, RoundedCornerShape(50)).clickable(role = Role.Button, enabled = enabled) { onAsk(chip) }.padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}

/**
 * The box every chat uses: [chip] (what it's about, × to let go), the words, teal send; then the
 * round white Edit button when [onEdit] is given (the only way into the editor from a Reel's page).
 */
@Composable
internal fun AskBox(
    value: String,
    onValue: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Ask Keppo to change anything…",
    enabled: Boolean = true,
    chip: String? = null,
    onClearChip: () -> Unit = {},
    onEdit: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(RtColors.SurfaceRaised).padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            chip?.let { label ->
                Row(
                    Modifier.padding(end = 4.dp).clip(RoundedCornerShape(50)).background(RtColors.PrimaryContainer).clickable(role = Role.Button, onClickLabel = "Let go of $label", onClick = onClearChip).padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, style = RtType.caption, color = RtColors.Primary, maxLines = 1)
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.padding(start = 2.dp).size(14.dp))
                }
            }
            Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = RtType.body, color = RtColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicTextField(
                    value = value, onValueChange = { onValue(it.take(300)) }, enabled = enabled, maxLines = 4,
                    textStyle = RtType.body.copy(color = RtColors.TextPrimary), cursorBrush = SolidColor(RtColors.Primary),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder }.let { m -> focusRequester?.let { m.focusRequester(it) } ?: m },
                )
            }
            val ready = value.isNotBlank() && enabled
            Icon(
                Icons.Rounded.ArrowUpward, contentDescription = "Send", tint = if (ready) RtColors.OnPrimary else RtColors.TextTertiary,
                modifier = Modifier.size(44.dp).clip(CircleShape).background(if (ready) RtColors.Primary else RtColors.Surface).clickable(role = Role.Button, enabled = ready, onClick = onSend).padding(11.dp),
            )
        }
        if (onEdit != null) EditCircle(onEdit)
    }
}

/** The round white Edit button: a timeline drawn small (three tracks, two cuts). */
@Composable
internal fun EditCircle(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ink = RtColors.OnInverse
    Box(
        modifier.size(56.dp).clip(CircleShape).background(RtColors.Inverse).clickable(role = Role.Button, onClickLabel = "Edit in the timeline", onClick = onClick)
            .semantics { contentDescription = "Edit in the timeline" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            val u = size.width / 24f
            val w = 2f * u
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(ink, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), w, StrokeCap.Round)
            line(3f, 7f, 13f, 7f); line(3f, 12f, 21f, 12f); line(3f, 17f, 10f, 17f)
            line(16f, 4f, 16f, 10f); line(13f, 14f, 13f, 20f)
        }
    }
}
