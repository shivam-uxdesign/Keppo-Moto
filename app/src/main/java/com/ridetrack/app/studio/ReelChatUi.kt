package com.ridetrack.app.studio

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A real frame of [file] at [atMs] (small), for a shot card. */
@Composable
internal fun ClipFrame(file: File?, atMs: Long, modifier: Modifier) {
    var bmp by remember(file, atMs) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file, atMs) {
        bmp = file?.takeIf { it.isFile }?.let { f ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(f.absolutePath)
                        val us = atMs * 1000
                        val b: Bitmap? = if (android.os.Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 180, 320)
                        else r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        b?.asImageBitmap()
                    } finally { r.release() }
                }.getOrNull()
            }
        }
    }
    val b = bmp
    if (b != null) Image(b, null, contentScale = ContentScale.Crop, modifier = modifier) else Box(modifier.background(RtColors.SurfaceRaised))
}

/**
 * The shots as cards with real frames: tap one to play it, then tap a word under the row to start
 * or end the shot there (it's locked: Studio leaves it). 🔒 marks shots trimmed by hand.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShotStrip(cards: List<ShotCard>, busy: Boolean, onPlay: (ShotCard) -> Unit, onTrim: (ShotCard, start: Boolean, WordTimes.Word) -> Unit, modifier: Modifier = Modifier) {
    var picked by remember(cards) { mutableStateOf<Int?>(null) }
    var start by remember { mutableStateOf(true) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            cards.forEachIndexed { i, card ->
                val on = picked == i
                Column(
                    Modifier.width(72.dp).clip(RoundedCornerShape(10.dp))
                        .border(if (on) 2.dp else 1.dp, if (on) RtColors.Primary else RtColors.Outline, RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClickLabel = "Play this shot") { picked = i; onPlay(card) },
                ) {
                    Box {
                        ClipFrame(card.file, card.inMs, Modifier.fillMaxWidth().height(96.dp))
                        if (card.hand) Icon(Icons.Rounded.Lock, contentDescription = "Trimmed by you", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(16.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(2.dp))
                    }
                    Text("${i + 1} · ${"%.1f".format(card.durMs / 1000.0)} s", style = RtType.caption, color = RtColors.TextSecondary, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                }
            }
        }
        val card = picked?.let { cards.getOrNull(it) }
        if (card != null) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tap a word to", style = RtType.caption, color = RtColors.TextTertiary)
                listOf(true to "start here", false to "end here").forEach { (s, label) ->
                    Text(label, style = RtType.caption, color = if (start == s) RtColors.OnPrimary else RtColors.TextPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (start == s) RtColors.Primary else RtColors.Surface).clickable(role = Role.RadioButton) { start = s }.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            if (card.words.isEmpty()) {
                Text("No words in this shot: it's cut on the picture.", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(horizontal = 16.dp))
            } else {
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(84.dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    card.words.forEach { w ->
                        val inside = w.startMs >= card.inMs - 100 && w.endMs <= card.outMs + 100
                        Text(
                            w.text, style = RtType.body, color = if (inside) RtColors.TextPrimary else RtColors.TextTertiary,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, enabled = !busy, onClickLabel = if (start) "Start here" else "End here") { onTrim(card, start, w) }.padding(horizontal = 3.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** What was said, newest last; Keppo's replies carry a chip for what changed (tap it to go back to that version). */
@Composable
internal fun ChatLines(lines: List<TalkLine>, working: String?, now: String?, empty: String, onChange: ((String) -> Unit)?, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState(), reverseScrolling = true), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (lines.isEmpty() && working == null) Text(empty, style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 8.dp))
        lines.forEach { l ->
            Column(Modifier.align(if (l.mine) Alignment.End else Alignment.Start), horizontalAlignment = if (l.mine) Alignment.End else Alignment.Start) {
                // One look for every chat: Keppo on the left in grey, you on the right in teal.
                Text(
                    l.text, style = RtType.body, color = RtColors.TextPrimary,
                    modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp)).background(if (l.mine) RtColors.PrimaryContainer else RtColors.Surface).padding(horizontal = 14.dp, vertical = 10.dp),
                )
                l.change?.let { ch ->
                    val current = ch == now
                    Row(
                        Modifier.padding(start = 8.dp, top = 6.dp).clip(RoundedCornerShape(50)).border(1.dp, if (current) RtColors.Primary else RtColors.Outline, RoundedCornerShape(50))
                            .clickable(role = Role.Button, enabled = onChange != null && !current, onClickLabel = "Go back to this version") { onChange?.invoke(ch) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (current) Icon(Icons.Rounded.Check, null, tint = RtColors.Primary, modifier = Modifier.size(12.dp))
                        Text(if (current) " $ch · now" else "$ch · go back", style = RtType.caption, color = if (current) RtColors.Primary else RtColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        working?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = RtColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                Text("  $it", style = RtType.caption, color = RtColors.TextSecondary)
            }
        }
    }
}

/** Quick asks for an idea that isn't made yet. */
private val IDEA_CHIPS = listOf("Shorter", "Start on the best bit", "More of my talking", "Less talking, more riding", "One clip, no cuts")

/**
 * An idea talked through before it's made: its shots as cards (tap to play, tap a word to start
 * or end there), the chat (kept), quick asks, and Make this reel.
 */
@Composable
fun IdeaChatScreen(rideId: String, title: String, onBack: () -> Unit) {
    val c = appContainer()
    val engine = remember(rideId) { StudioEngine(c, rideId) }
    val chatFile = remember(rideId, title) { ChatLog.ideaFile(c.appContext.filesDir, rideId, title) }
    var lines by remember { mutableStateOf(ChatLog.load(chatFile)) }
    var script by remember { mutableStateOf<Script?>(null) }
    var cards by remember { mutableStateOf<List<ShotCard>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf<String?>(null) }
    var wish by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf<Pair<ShotCard, Long>?>(null) }
    androidx.activity.compose.BackHandler(onBack = onBack)
    fun say(l: TalkLine) { lines = lines + l; ChatLog.save(chatFile, lines) }
    suspend fun show(sc: Script) {
        script = sc
        cards = withContext(Dispatchers.IO) { ShotCards.of(sc, engine.footage(), IdeaTalk.files(engine)) }
    }
    LaunchedEffect(rideId, title) {
        engine.load()?.let { problem = it; return@LaunchedEffect }
        val sc = IdeaTalk.current(c, engine, rideId, title) ?: run { problem = "This idea isn't here any more"; return@LaunchedEffect }
        show(sc)
    }
    fun send(text: String) {
        val t = text.trim()
        val sc = script ?: return
        if (t.isEmpty() || working != null) return
        say(TalkLine(true, t, System.currentTimeMillis()))
        wish = ""
        working = "Gemini is changing it…"
        c.appScope.launch {
            val r = IdeaTalk.change(c, engine, rideId, title, sc, t)
            r.script?.let { show(it) }
            say(TalkLine(false, r.reply, System.currentTimeMillis(), change = r.script?.let { t.take(40) }))
            working = null
        }
    }
    Column(Modifier.fillMaxSize().background(RtColors.Background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", style = RtType.title, color = RtColors.TextPrimary, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack).padding(horizontal = 12.dp, vertical = 2.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(script?.let { sc -> "Idea · ${cards.size} shots · ${(sc.sections.sumOf { s -> s.shots.sumOf { it.durMs } } / 1000)} s" } ?: "Idea", style = RtType.caption, color = RtColors.TextSecondary)
            }
            Text(
                "Make this reel", style = RtType.button, color = RtColors.OnPrimary,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (script != null && working == null) RtColors.Primary else RtColors.Surface)
                    .clickable(role = Role.Button, enabled = script != null && working == null) {
                        val sc = script ?: return@clickable
                        working = "Getting it ready…"
                        c.appScope.launch { val m = IdeaTalk.make(c, engine, sc); say(TalkLine(false, m, System.currentTimeMillis())); working = null }
                    }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        problem?.let { Text(it, style = RtType.body, color = RtColors.TextSecondary, modifier = Modifier.padding(24.dp)); return@Column }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val p = playing
            if (p != null && p.first.file?.isFile == true) {
                Player(android.net.Uri.fromFile(p.first.file), Modifier, seek = p.first.inMs to p.second, height = 300.dp)
            } else if (script == null) {
                CircularProgressIndicator(color = RtColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            } else {
                cards.firstOrNull()?.let { ClipFrame(it.file, it.inMs, Modifier.height(300.dp).width(169.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClickLabel = "Play") { playing = it to System.nanoTime() }) }
            }
        }
        ShotStrip(
            cards, busy = working != null,
            onPlay = { playing = it to System.nanoTime() },
            onTrim = { card, start, w ->
                val sc = script ?: return@ShotStrip
                c.appScope.launch {
                    val next = IdeaTalk.trim(c, rideId, title, sc, card.section, card.shot, if (start) w.startMs else null, if (start) null else w.endMs)
                    if (next == null) say(TalkLine(false, "That would make the shot too short", System.currentTimeMillis()))
                    else { show(next); say(TalkLine(false, "Shot ${cards.indexOf(card) + 1} ${if (start) "starts" else "ends"} at “${w.text}” · locked", System.currentTimeMillis())) }
                }
            },
            modifier = Modifier.padding(top = 8.dp),
        )
        ChatLines(lines, working, now = null, empty = "Say what to change before it's made: the start, the length, what to keep.", onChange = null,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(110.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IDEA_CHIPS.forEach { chip ->
                Text(chip, style = RtType.caption, color = RtColors.TextPrimary, modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, RtColors.Outline, RoundedCornerShape(50)).clickable(role = Role.Button) { send(chip) }.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = wish, onValueChange = { wish = it.take(300) },
                placeholder = { Text("Ask Keppo to change anything…", style = RtType.body, color = RtColors.TextTertiary) },
                enabled = working == null && script != null, maxLines = 3,
                textStyle = RtType.body.copy(color = RtColors.TextPrimary),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = RtColors.Primary, unfocusedBorderColor = RtColors.Hairline, cursorColor = RtColors.Primary),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.ArrowUpward, contentDescription = "Send", tint = if (wish.isNotBlank()) RtColors.OnPrimary else RtColors.TextTertiary,
                modifier = Modifier.size(44.dp).clip(CircleShape).background(if (wish.isNotBlank()) RtColors.Primary else RtColors.Surface).clickable(role = Role.Button) { send(wish) }.padding(11.dp),
            )
        }
    }
}
