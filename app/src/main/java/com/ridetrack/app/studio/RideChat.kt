package com.ridetrack.app.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.moments.Thumb
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import java.io.File

/**
 * The one ride chat, full screen: what it's about as a chip ([scope]; tap to change it), the chat,
 * quick asks and the box. An ask is written by Gemini and made into the ride's row; its card here
 * opens it once it's made. Used by the Studio tab (a ride, or all rides) and Make more (the
 * moments picked).
 */
@Composable
internal fun RideChatPage(
    scope: String,
    onScope: (() -> Unit)?,
    lines: List<ChatLine>,
    tiles: List<RowTile>,
    chips: List<String>,
    empty: String,
    placeholder: String,
    onSend: (String) -> Unit,
    onOpen: (RowTile) -> Unit,
    onBack: () -> Unit,
    thumbs: List<File?> = emptyList(),
) {
    var text by remember { mutableStateOf("") }
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()
    LaunchedEffect(lines.size) { scroll.animateScrollTo(scroll.maxValue) }
    fun send(t: String) { val s = t.trim(); if (s.isNotEmpty()) { onSend(s); text = "" } }
    Column(Modifier.fillMaxSize().background(RtColors.Background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        ReelPageTop(title = "Ask Keppo", sub = "It writes a Reel and makes it into the ride's row", onBack = onBack)
        // ---- what it's about
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(RtColors.PrimaryContainer)
                    .then(if (onScope != null) Modifier.clickable(role = Role.Button, onClickLabel = "Change what it's about", onClick = onScope) else Modifier)
                    .padding(start = 12.dp, end = if (onScope != null) 6.dp else 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(scope, style = RtType.caption, color = RtColors.Primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 260.dp))
                if (onScope != null) Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(18.dp))
            }
        }
        if (thumbs.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                thumbs.take(12).forEach { Thumb(it, Modifier.size(width = 40.dp, height = 56.dp).clip(RoundedCornerShape(8.dp))) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(RtColors.Hairline))
        // ---- the chat
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (lines.isEmpty()) Text(empty, style = RtType.body, color = RtColors.TextSecondary)
            lines.forEach { l ->
                if (l.fromRider) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(l.text, style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp)).background(RtColors.PrimaryContainer).padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(l.text, style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp)).background(RtColors.Surface).padding(horizontal = 14.dp, vertical = 10.dp))
                        val t = l.reel?.let { title -> tiles.firstOrNull { it.title == title && it.source == ReelSource.ASKED } }
                        if (t != null) MadeCard(t) { onOpen(t) }
                    }
                }
            }
        }
        QuickAsks(chips, true) { send(it) }
        AskBox(text, { text = it.take(300) }, onSend = { send(text) }, placeholder = placeholder)
    }
}

/** A Reel asked for in the chat: its cover and where it's got to; Watch once made. */
@Composable
private fun MadeCard(t: RowTile, onOpen: () -> Unit) {
    val ready = t.state in setOf(TileState.NEW, TileState.READY, TileState.POSTED)
    Row(
        Modifier.widthIn(max = 300.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.SurfaceRaised)
            .border(1.dp, RtColors.Hairline, RoundedCornerShape(16.dp))
            .then(if (ready) Modifier.clickable(role = Role.Button, onClickLabel = "Watch", onClick = onOpen) else Modifier).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(t.thumb, Modifier.size(width = 40.dp, height = 70.dp).clip(RoundedCornerShape(8.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                when (t.state) {
                    TileState.MAKING -> "Making… ${t.progress ?: 0}%"
                    TileState.QUEUED -> "Waiting to make"
                    TileState.FAILED -> "Couldn't make it: Try again in the row"
                    else -> "Watch ›"
                },
                style = RtType.caption, color = if (ready) RtColors.Primary else RtColors.TextSecondary,
            )
        }
    }
}

/** What the scope sheet lists: every ride, then all of them. */
@Composable
internal fun ScopeSheet(open: Boolean, onDismiss: () -> Unit, rides: List<Pair<String, String>>, current: String?, everyRide: Boolean, onPick: (rideId: String?) -> Unit) {
    StudioSheet(open, onDismiss, title = "Ask about") {
        SheetRow("All rides", if (everyRide) "Asking now · finds clips across every ride" else "Finds clips across every ride") { onPick(null) }
        rides.forEach { (id, label) ->
            SheetRow(label, if (!everyRide && id == current) "Asking now" else null) { onPick(id) }
        }
    }
}
