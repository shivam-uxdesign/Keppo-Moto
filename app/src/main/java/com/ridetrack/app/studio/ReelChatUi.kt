package com.ridetrack.app.studio

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ime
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
 * An idea's page, before it's made: the same look as a Reel's page. Its shots as a strip (tap one to
 * talk about just it, or start or end it on a word), the chat, quick asks, the box with the round
 * Edit button (the idea in the editor), Make it, and ⋯ for Hide and Report.
 */
@Composable
fun IdeaChatScreen(rideId: String, title: String, onBack: () -> Unit, onEdit: () -> Unit = {}, onWatch: (reelId: String) -> Unit = {}) {
    val c = appContainer()
    val context = androidx.compose.ui.platform.LocalContext.current
    val engine = remember(rideId) { StudioEngine(c, rideId) }
    val chatFile = remember(rideId, title) { ChatLog.ideaFile(c.appContext.filesDir, rideId, title) }
    var lines by remember { mutableStateOf(ChatLog.load(chatFile)) }
    var script by remember { mutableStateOf<Script?>(null) }
    var cards by remember { mutableStateOf<List<ShotCard>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf<String?>(null) }
    var wish by remember { mutableStateOf("") }
    var focusShot by remember { mutableStateOf<Int?>(null) }
    var moreOpen by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var made by remember { mutableStateOf(false) }
    val typing = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    androidx.activity.compose.BackHandler(onBack = onBack)
    fun say(l: TalkLine) { lines = lines + l; ChatLog.save(chatFile, lines) }
    suspend fun show(sc: Script) {
        script = sc
        cards = withContext(Dispatchers.IO) { ShotCards.of(sc, engine.footage(), IdeaTalk.files(engine)) }
        if ((focusShot ?: 0) >= cards.size) focusShot = null
    }
    LaunchedEffect(rideId, title) {
        engine.load()?.let { problem = it; return@LaunchedEffect }
        val sc = IdeaTalk.current(c, engine, rideId, title) ?: run { problem = "This idea isn't here any more"; return@LaunchedEffect }
        show(sc)
    }
    fun send(text: String) {
        val said = text.trim()
        val sc = script ?: return
        if (said.isEmpty() || working != null) return
        val t = focusShot?.let { "Shot ${it + 1}: $said" } ?: said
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
    // Once it's made (from here or elsewhere), Watch it.
    val reels by c.reels.reels.collectAsStateWithLifecycle()
    val maker by c.reelMaker.state.collectAsStateWithLifecycle()
    val madeReel = reels.lastOrNull { it.rideId == rideId && (it.idea == title || it.title == title) && it.deletedAt == null }
    val ready = madeReel?.takeIf { it.id != maker.currentId && !maker.pieces.containsKey(it.id) && c.reels.video(it.id).isFile }
    val lengthS = script?.let { sc -> sc.sections.sumOf { s -> s.shots.sumOf { it.durMs } } / 1000 }
    Box(Modifier.fillMaxSize().background(RtColors.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            ReelPageTop(
                title = title,
                sub = if (ready != null) "Made · ready to watch" else if (madeReel != null && maker.currentId == madeReel.id) "Being made · ${maker.progress}%" else if (made || madeReel != null) "Being made · it shows in the ride's row" else script?.let { "Idea · ${cards.size} shots · $lengthS s · not made yet" } ?: "Idea",
                onBack = onBack,
                action = if (ready != null) "Watch" else if (made || madeReel != null) null else "Make it", actionTeal = ready == null,
                actionEnabled = ready != null || (script != null && working == null),
                onAction = {
                    if (ready != null) { onWatch(ready.id); return@ReelPageTop }
                    val sc = script ?: return@ReelPageTop
                    working = "Getting it ready…"
                    c.appScope.launch { val m = IdeaTalk.make(c, engine, sc); say(TalkLine(false, m, System.currentTimeMillis())); working = null; made = true }
                },
                onMore = { focusManager.clearFocus(); moreOpen = true },
            )
            problem?.let { Text(it, style = RtType.body, color = RtColors.TextSecondary, modifier = Modifier.padding(24.dp)); return@Column }
            if (script == null) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = RtColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(22.dp)) }
            } else if (cards.isNotEmpty()) {
                ShotRow(cards, focusShot, { focusShot = it }, Modifier.padding(top = 4.dp, bottom = 10.dp), label = "Shots · tap one")
            }
            val fc = focusShot?.let { cards.getOrNull(it) }
            if (fc != null && !typing) {
                val seekTo = remember(fc) { fc.inMs to System.nanoTime() }
                FocusCard(
                    fc, focusShot ?: 0, busy = working != null,
                    onClose = { focusShot = null },
                    onTrim = { start, w ->
                        val sc = script ?: return@FocusCard
                        c.appScope.launch {
                            val next = IdeaTalk.trim(c, rideId, title, sc, fc.section, fc.shot, if (start) w.startMs else null, if (start) null else w.endMs)
                            if (next == null) say(TalkLine(false, "That would make the shot too short", System.currentTimeMillis()))
                            else { show(next); say(TalkLine(false, "Shot ${cards.indexOf(fc) + 1} ${if (start) "starts" else "ends"} at “${w.text}” · locked", System.currentTimeMillis())) }
                        }
                    },
                    preview = { m ->
                        val f = fc.file
                        if (f != null && f.isFile) Box(m) { Player(android.net.Uri.fromFile(f), Modifier.fillMaxSize(), seek = seekTo, height = 128.dp) } else Box(m)
                    },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(RtColors.Hairline))
            ChatLines(
                lines, working, now = null,
                empty = "Say what to change before it's made: the start, the length, what to keep. Tap a shot first to change just that one.",
                onChange = null,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            )
            if (!typing) QuickAsks(IDEA_CHIPS, working == null && script != null) { send(it) }
            AskBox(
                wish, { wish = it }, onSend = { send(wish) },
                placeholder = focusShot?.let { "Ask about shot ${it + 1}…" } ?: "Ask Keppo to change anything…",
                enabled = working == null && script != null,
                chip = focusShot?.let { "Shot ${it + 1}" }, onClearChip = { focusShot = null },
                onEdit = { focusManager.clearFocus(); onEdit() },
            )
        }
        StudioSheet(moreOpen, { moreOpen = false }, title) {
            SheetRow("Hide this idea", "It stops showing in the ride's ideas", danger = true) {
                moreOpen = false
                StudioHomeViewModel.hideIdea(context, rideId, title)
                onBack()
            }
            SheetRow("Report this idea", "Offensive, harmful or made up: Gemini wrote it") { moreOpen = false; reporting = true }
        }
        if (reporting) com.ridetrack.app.ui.pro.AiReportDialog("idea", title) { reporting = false }
    }
}
