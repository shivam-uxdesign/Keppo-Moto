package com.ridetrack.app.studio

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** While typing, the shrunk video plays muted (the speaker icon turns it on). Change after testing. */
internal const val MUTE_WHILE_TYPING = true

/** Quick asks under the box. */
private val CHIPS = listOf("One clip, no cuts", "Shorter", "No music", "Another style", "Dash speed", "No captions")

/**
 * A Reel's page, its one home: the shots as a strip (tap one to talk about just it, or to start or
 * end it on a word), the chat where every change is a version to go back to, quick asks, and the box
 * with the round Edit button (the editor's only way in from here). ▶ plays it on Watch; Post posts it.
 */
@Composable
fun ChangeScreen(
    reelId: String,
    onBack: () -> Unit,
    onEdit: (ReelProject) -> Unit,
    focus: Boolean = true,
    onWatch: (ReelProject) -> Unit = {},
    onExport: (ReelProject) -> Unit = {},
) {
    val c = appContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reels by c.reels.reels.collectAsStateWithLifecycle()
    val maker by c.reelMaker.state.collectAsStateWithLifecycle()
    // A posted Reel's change goes to a copy: from then on this page follows the copy.
    var id by remember { mutableStateOf(reelId) }
    val p = reels.firstOrNull { it.id == id }
    // The chat is kept with the Reel (and its idea's chat, from before it was made, shows above it).
    val chatFile = remember(id) { File(c.reels.dir(id), ChatLog.FILE) }
    val earlier = remember(reelId) {
        c.reels.get(reelId)?.let { r -> r.rideId?.let { ride -> (r.idea)?.let { ChatLog.load(ChatLog.ideaFile(c.appContext.filesDir, ride, it)) } } }.orEmpty()
    }
    var said by remember(id) { mutableStateOf(ChatLog.load(chatFile)) }
    fun say(l: TalkLine) { said = said + l; ChatLog.save(chatFile, said) }
    var cards by remember { mutableStateOf<List<ShotCard>>(emptyList()) }
    var cardsRead by remember { mutableStateOf(false) }
    var focusShot by remember(id) { mutableStateOf<Int?>(null) }
    var wish by remember { mutableStateOf("") }
    var working by remember { mutableStateOf<String?>(null) }
    var showIdeas by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var ideas by remember { mutableStateOf<List<Script>>(emptyList()) }
    var ideasNote by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(id, ideasNote) { ideas = withContext(Dispatchers.IO) { runCatching { ReelChange.ideas(c, id) }.getOrDefault(emptyList()) } }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // The version before the last change, kept as a video while this page is open, to watch again.
    var beforeFile by remember { mutableStateOf<File?>(null) }
    var showBefore by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { beforeFile?.delete() } }
    // Posted to Instagram: asked "Did it go up?" when back here.
    var posting by remember { mutableStateOf<String?>(null) }
    var askPosted by remember { mutableStateOf<String?>(null) }
    var away by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (posting != null) away = true }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (away) { askPosted = posting; posting = null; away = false } }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (focus) runCatching { focusRequester.requestFocus() } }
    androidx.activity.compose.BackHandler { if (showBefore) showBefore = false else onBack() }
    if (p == null) {
        Column(Modifier.fillMaxSize().background(RtColors.Background).statusBarsPadding().padding(24.dp)) {
            Text("This Reel isn't here any more", style = RtType.title, color = RtColors.TextPrimary)
            Text("‹ Back", style = RtType.button, color = RtColors.Primary, modifier = Modifier.padding(top = 16.dp).clickable(role = Role.Button, onClick = onBack).padding(8.dp))
        }
        return
    }
    val making = maker.currentId == p.id || maker.pieces.containsKey(p.id)
    LaunchedEffect(p.updatedAt) {
        cards = withContext(Dispatchers.IO) {
            runCatching {
                val e = StudioEngine(c, p.rideId ?: return@runCatching emptyList())
                if (e.load() != null) emptyList() else ShotCards.of(p.script ?: ScriptEdits.fromPlan(p.plan, p.title), e.footage(), IdeaTalk.files(e), p.plan)
            }.getOrDefault(emptyList())
        }
        cardsRead = true
        if ((focusShot ?: 0) >= cards.size) focusShot = null
    }
    fun send(text: String) {
        val said0 = text.trim()
        if (said0.isEmpty() || working != null) return
        // Focused on a shot: the ask is about that shot.
        val t = focusShot?.let { "Shot ${it + 1}: $said0" } ?: said0
        say(TalkLine(true, t, System.currentTimeMillis()))
        wish = ""
        working = "Working on it…"
        val now = c.reels.video(id)
        c.appScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { File(c.appContext.cacheDir, "change-before-$id.mp4").also { now.copyTo(it, overwrite = true) } }.getOrNull()
            }?.let { beforeFile = it; showBefore = false }
            val r = runCatching { ReelChange.run(c, id, t) { step -> working = step } }
                .getOrElse { e -> if (e is kotlinx.coroutines.CancellationException) throw e; c.errors.record("Studio change", "Couldn't change the Reel", e); ReelChange.Result("Something went wrong. Try again.", id) }
            r.reelId?.let { if (it != id) { ChatLog.save(File(c.reels.dir(it), ChatLog.FILE), said); id = it } }
            say(TalkLine(false, r.reply, System.currentTimeMillis(), r.change))
            if (r.showIdeas) showIdeas = true
            working = null
        }
    }
    fun trim(card: ShotCard, start: Boolean, w: WordTimes.Word) {
        if (working != null) return
        say(TalkLine(true, "${if (start) "Start" else "End"} shot ${cards.indexOf(card) + 1} at “${w.text}”", System.currentTimeMillis()))
        working = "Trimming it…"
        c.appScope.launch {
            val r = ReelChange.trim(c, id, card.section, card.shot, if (start) w.startMs else null, if (start) null else w.endMs, w.text)
            r.reelId?.let { if (it != id) { ChatLog.save(File(c.reels.dir(it), ChatLog.FILE), said); id = it } }
            say(TalkLine(false, r.reply, System.currentTimeMillis(), r.change))
            working = null
        }
    }
    val video = c.reels.video(p.id)
    Box(Modifier.fillMaxSize().background(RtColors.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            ReelPageTop(
                title = p.title,
                sub = when {
                    maker.currentId == p.id -> "Making it again · ${maker.progress}%"
                    making -> "Waiting to be made"
                    else -> listOf("Reel", Format.clock(p.durationMs), p.lastChange ?: "Studio's first cut").joinToString(" · ")
                },
                onBack = onBack,
                cover = c.reels.cover(p.id),
                onPlay = { focusManager.clearFocus(); onWatch(p) },
                action = if (p.posted) "Post again" else "Post",
                actionEnabled = !making && video.isFile,
                onAction = { if (postToInstagram(context, c, p) != null) posting = p.id },
                onMore = { focusManager.clearFocus(); moreOpen = true },
            )
            // ---- the shots: real frames, wider = longer; tap one to talk about just it
            if (cards.isNotEmpty()) {
                ShotRow(cards, focusShot, { focusShot = it }, Modifier.padding(top = 4.dp, bottom = 10.dp), label = "Shots · tap one")
            } else {
                Text(
                    if (p.rideId == null) "Shot cards are for Reels from a ride" else if (cardsRead) "No shots to show for this Reel" else "Reading the shots…",
                    style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            val fc = focusShot?.let { cards.getOrNull(it) }
            if (fc != null) {
                FocusCard(
                    fc, focusShot ?: 0, busy = working != null || making,
                    onClose = { focusShot = null },
                    onTrim = { start, w -> trim(fc, start, w) },
                    preview = { m -> if (video.isFile) ReelVideo(video, p.updatedAt, muted = false, m, loop = fc.atMs..(fc.atMs + fc.durMs)) else Box(m) },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(RtColors.Hairline))
            // ---- what was said (kept), newest last; each change a chip to go back to
            ChatLines(
                (if (earlier.isNotEmpty()) earlier + TalkLine(false, "Made into this Reel", 0) else emptyList()) + said, working, now = p.lastChange,
                empty = "Say what to change: the cut, the look, what's on the video or the sound. Tap a shot first to change just that one.",
                onChange = { ch ->
                    c.appScope.launch {
                        val v = withContext(Dispatchers.IO) { c.reels.history(p.id) }.lastOrNull { it.label == ch }
                        say(TalkLine(true, "Back to: $ch", System.currentTimeMillis()))
                        say(TalkLine(false, if (v != null && ReelChange.restore(c, p.id, v)) "Making that version again" else "That version isn't kept any more", System.currentTimeMillis(), v?.let { "Back to: ${it.label}" }))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            )
            // ---- the ride's other ideas, to start from instead (when Keppo offers them, or from ⋯)
            if (!typing && showIdeas) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("OR START FROM ANOTHER IDEA", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
                    Text("Hide", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) { showIdeas = false }.padding(8.dp))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ideas.forEach { sc ->
                        Text(
                            sc.title.ifBlank { "Idea" }, style = RtType.caption, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(120.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.Surface)
                                .clickable(role = Role.Button, onClickLabel = "Use this idea") {
                                    if (working == null) {
                                        working = "Making “${sc.title}”…"
                                        c.appScope.launch { val r = ReelChange.useIdea(c, id, sc); r.reelId?.let { id = it }; say(TalkLine(false, r.reply, System.currentTimeMillis(), r.change)); working = null }
                                    }
                                }.padding(10.dp),
                        )
                    }
                    Text(
                        ideasNote ?: "Every story in this ride ›", style = RtType.caption, color = RtColors.Primary,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, RtColors.Outline, RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { ideasNote = "Gemini is reading the ride…"; scope.launch { ideasNote = ReelChange.everyStory(c, id) } }.padding(10.dp),
                    )
                }
            }
            if (!typing) QuickAsks(CHIPS, working == null) { send(it) }
            AskBox(
                wish, { wish = it }, onSend = { send(wish) },
                placeholder = focusShot?.let { "Ask about shot ${it + 1}…" } ?: "Ask Keppo to change anything…",
                enabled = working == null,
                chip = focusShot?.let { "Shot ${it + 1}" }, onClearChip = { focusShot = null },
                onEdit = { focusManager.clearFocus(); onEdit(p) },
                focusRequester = focusRequester,
            )
        }
        // ---- the version before the last change, full screen until tapped
        val bf = beforeFile
        if (showBefore && bf != null && bf.isFile) {
            Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                ReelVideo(bf, -1L, muted = false, Modifier.fillMaxHeight().aspectRatio(9f / 16f, matchHeightConstraintsFirst = true), onTap = { showBefore = false })
                Text("The version before · tap to close", style = RtType.caption, color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
        askPosted?.let { pid ->
            val posted = reels.firstOrNull { it.id == pid }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp)
                    .clip(RoundedCornerShape(24.dp)).background(RtColors.Surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Back from Instagram. Did it go up?", style = RtType.bodyStrong, color = RtColors.TextPrimary)
                Text("Marking it posted takes it out of what's waiting, and Studio asks tomorrow how it did.", style = RtType.caption, color = RtColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Not yet", style = RtType.button, color = RtColors.TextPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).border(1.dp, RtColors.Outline, RoundedCornerShape(50)).clickable(role = Role.Button) { askPosted = null }.padding(vertical = 12.dp))
                    Text("Yes, posted", style = RtType.button, color = RtColors.OnInverse, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1.3f).clip(RoundedCornerShape(50)).background(RtColors.Inverse).clickable(role = Role.Button) {
                            askPosted = null
                            if (posted != null) scope.launch { markPostedNow(context, c, posted) }
                        }.padding(vertical = 12.dp))
                }
            }
        }
        StudioSheet(moreOpen, { moreOpen = false }, p.title.ifBlank { "This Reel" }) {
            SheetRow("History", "Every version: go back to one") { moreOpen = false; historyOpen = true }
            if (beforeFile?.isFile == true) SheetRow("Watch the version before", "As it was before the last change") { moreOpen = false; showBefore = true }
            SheetRow("Start from another idea", "This ride's other ideas, made instead") { moreOpen = false; showIdeas = true }
            SheetRow("Export, cover & captions", "Where it's going and its quality, the cover, captions, style, voice-over, subtitles, duplicate, delete") { moreOpen = false; onExport(p) }
        }
        StudioSheet(historyOpen, { historyOpen = false }, "History") {
            HistoryList(c, p, onPicked = { v ->
                historyOpen = false
                say(TalkLine(true, "Back to: ${v.label}", System.currentTimeMillis()))
                c.appScope.launch { val ok = ReelChange.restore(c, p.id, v); say(TalkLine(false, if (ok) "Making that version again" else "Couldn't make it again: one of its clips is gone.", System.currentTimeMillis(), if (ok) "Back to: ${v.label}" else null)) }
            })
        }
    }
}

/** The Reel's versions, newest first: what each was, when; tap one to make it again. */
@Composable
private fun HistoryList(c: com.ridetrack.app.AppContainer, p: ReelProject, onPicked: (ReelVersion) -> Unit) {
    var list by remember { mutableStateOf<List<ReelVersion>>(emptyList()) }
    LaunchedEffect(p.updatedAt) { list = withContext(Dispatchers.IO) { c.reels.history(p.id) } }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Text("Now: ${p.lastChange ?: "Studio's first cut"}", style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
            Text(Format.timeOfDay(p.updatedAt), style = RtType.caption, color = RtColors.TextSecondary)
        }
        if (list.isEmpty()) Text("No earlier versions yet. Each change keeps the one before, to go back to.", style = RtType.caption, color = RtColors.TextTertiary)
        list.asReversed().forEach { v ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = "Go back to this") { onPicked(v) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(v.label, style = RtType.body, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(Format.timeOfDay(v.at), style = RtType.caption, color = RtColors.TextSecondary)
                }
                Text("Go back", style = RtType.button, color = RtColors.Primary)
            }
        }
        Text("Older versions are kept as recipes, not videos: going back makes it again.", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
    }
}

/** A Reel's video, looping; made again in place ([version] changes) it reloads. */
@Composable
internal fun ReelVideo(file: File, version: Long, muted: Boolean, modifier: Modifier, onTap: (() -> Unit)? = null, seek: Pair<Long, Long>? = null, loop: LongRange? = null) {
    val context = LocalContext.current
    val player = remember(file, version) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
            prepare()
            playWhenReady = true
        }
    }
    LaunchedEffect(player, muted) { player.volume = if (muted) 0f else 1f }
    LaunchedEffect(player, seek) { seek?.let { player.seekTo(it.first); player.playWhenReady = true } }
    // Just one stretch of it, over and over (a shot picked on the Reel page).
    LaunchedEffect(player, loop) {
        val l = loop ?: return@LaunchedEffect
        player.seekTo(l.first); player.playWhenReady = true
        while (true) {
            kotlinx.coroutines.delay(80)
            if (player.currentPosition >= l.last || player.currentPosition < l.first - 200) player.seekTo(l.first)
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { useController = false } },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = modifier.clickable(role = Role.Button, onClickLabel = if (onTap != null) "Close the keyboard" else "Play or pause") { if (onTap != null) onTap() else player.playWhenReady = !player.playWhenReady },
    )
}
