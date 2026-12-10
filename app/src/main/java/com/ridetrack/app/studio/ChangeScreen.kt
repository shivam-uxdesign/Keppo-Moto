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
 * Change a Reel by saying what to change: the video on top (it shrinks to fit while the keyboard is
 * up), what was asked and Studio's replies, quick asks, the Reel's history (each version made again
 * when picked), the ride's other ideas to start from, and Edit it yourself.
 */
@Composable
fun ChangeScreen(reelId: String, onBack: () -> Unit, onEdit: (ReelProject) -> Unit, focus: Boolean = true) {
    val c = appContainer()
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
    var showShots by remember { mutableStateOf(false) }
    var cards by remember { mutableStateOf<List<ShotCard>>(emptyList()) }
    var seek by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var wish by remember { mutableStateOf("") }
    var working by remember { mutableStateOf<String?>(null) }
    var showIdeas by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var ideas by remember { mutableStateOf<List<Script>>(emptyList()) }
    var ideasNote by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(id, ideasNote) { ideas = withContext(Dispatchers.IO) { runCatching { ReelChange.ideas(c, id) }.getOrDefault(emptyList()) } }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var unmuted by remember { mutableStateOf(false) }
    // The version before the last change, kept as a video while this page is open: Before plays it at once.
    var beforeFile by remember { mutableStateOf<File?>(null) }
    var showBefore by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { beforeFile?.delete() } }
    LaunchedEffect(typing) { if (!typing) unmuted = false }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (focus) runCatching { focusRequester.requestFocus() } }
    androidx.activity.compose.BackHandler(onBack = onBack)
    if (p == null) {
        Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().padding(24.dp)) {
            Text("This Reel isn't here any more", style = RtType.title, color = Color.White)
            Text("‹ Back", style = RtType.button, color = RtColors.Primary, modifier = Modifier.padding(top = 16.dp).clickable(role = Role.Button, onClick = onBack).padding(8.dp))
        }
        return
    }
    val making = maker.currentId == p.id || maker.pieces.containsKey(p.id)
    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty() || working != null) return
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
    Column(Modifier.fillMaxSize().background(RtColors.Background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        // ---- top: back, the Reel's name, history
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", style = RtType.title, color = RtColors.TextPrimary, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack).padding(horizontal = 12.dp, vertical = 2.dp))
            Column(Modifier.weight(1f)) {
                Text(p.title, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.lastChange ?: "Studio's first cut", style = RtType.caption, color = RtColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            beforeFile?.takeIf { it.isFile }?.let {
                Text(if (showBefore) "After" else "Before", style = RtType.button, color = if (showBefore) RtColors.Primary else RtColors.TextPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (showBefore) RtColors.PrimaryContainer else Color.Transparent).clickable(role = Role.Button) { showBefore = !showBefore }.padding(horizontal = 10.dp, vertical = 8.dp))
            }
            Text("Shots", style = RtType.button, color = if (showShots) RtColors.Primary else RtColors.TextPrimary, modifier = Modifier.clip(RoundedCornerShape(50)).background(if (showShots) RtColors.PrimaryContainer else Color.Transparent).clickable(role = Role.Button) { showShots = !showShots }.padding(horizontal = 10.dp, vertical = 8.dp))
            Text("History", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) { historyOpen = true }.padding(horizontal = 10.dp, vertical = 8.dp))
        }
        // ---- the video: fills what's left, so it shrinks (still 9:16) while the keyboard is up
        Box(Modifier.weight(1f).fillMaxWidth().animateContentSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxHeight().aspectRatio(9f / 16f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
                val file = beforeFile?.takeIf { showBefore && it.isFile } ?: c.reels.video(p.id)
                // While typing, a tap on the video puts the keyboard away (and the video back to full size).
                if (file.isFile) ReelVideo(file, if (showBefore) -1L else p.updatedAt, muted = typing && MUTE_WHILE_TYPING && !unmuted, Modifier.fillMaxSize(), onTap = if (typing) ({ focusManager.clearFocus() }) else null, seek = seek)
                if (showBefore) Text("Before", style = RtType.caption, color = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp))
                if (making) {
                    Column(Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = RtColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        Text(if (maker.currentId == p.id) "Making it again · ${maker.progress}%" else "Waiting to be made", style = RtType.caption, color = Color.White, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                if (typing) {
                    val off = MUTE_WHILE_TYPING && !unmuted
                    Icon(
                        if (off) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, contentDescription = if (off) "Sound on" else "Sound off", tint = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                            .clickable(role = Role.Button) { unmuted = !unmuted }.padding(6.dp),
                    )
                }
            }
        }
        // ---- the shots: real frames, tap to play, tap a word to start or end there (locked)
        if (showShots && !typing) {
            LaunchedEffect(p.updatedAt) {
                cards = withContext(Dispatchers.IO) {
                    runCatching {
                        val e = StudioEngine(c, p.rideId ?: return@runCatching emptyList())
                        if (e.load() != null) emptyList() else ShotCards.of(p.script ?: ScriptEdits.fromPlan(p.plan, p.title), e.footage(), IdeaTalk.files(e), p.plan)
                    }.getOrDefault(emptyList())
                }
            }
            if (cards.isEmpty()) Text(if (p.rideId == null) "Shot cards are for Reels from a ride" else "Reading the shots…", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            ShotStrip(
                cards, busy = working != null || making,
                onPlay = { seek = it.atMs to System.nanoTime() },
                onTrim = { card, start, w ->
                    if (working == null) {
                        say(TalkLine(true, "${if (start) "Start" else "End"} shot ${cards.indexOf(card) + 1} at \u201c${w.text}\u201d", System.currentTimeMillis()))
                        working = "Trimming it…"
                        c.appScope.launch {
                            val r = ReelChange.trim(c, id, card.section, card.shot, if (start) w.startMs else null, if (start) null else w.endMs, w.text)
                            r.reelId?.let { if (it != id) { ChatLog.save(File(c.reels.dir(it), ChatLog.FILE), said); id = it } }
                            say(TalkLine(false, r.reply, System.currentTimeMillis(), r.change))
                            working = null
                        }
                    }
                },
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        // ---- what was said (kept), newest last; each change a chip to go back to
        ChatLines(
            (if (earlier.isNotEmpty()) earlier + TalkLine(false, "Made into this Reel", 0) else emptyList()) + said, working, now = p.lastChange,
            empty = "Say what to change: the cut, the look, what's on the video or the sound.",
            onChange = { ch ->
                c.appScope.launch {
                    val v = withContext(Dispatchers.IO) { c.reels.history(p.id) }.lastOrNull { it.label == ch }
                    say(TalkLine(true, "Back to: $ch", System.currentTimeMillis()))
                    say(TalkLine(false, if (v != null && ReelChange.restore(c, p.id, v)) "Making that version again" else "That version isn't kept any more", System.currentTimeMillis(), v?.let { "Back to: ${it.label}" }))
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).let { if (typing) it.height(64.dp) else it.height(if (showShots) 90.dp else 120.dp) },
        )
        // ---- the ride's other ideas, to start from instead (hidden while typing)
        if (!typing && (showIdeas || ideas.isNotEmpty())) {
            Text("OR START FROM ANOTHER IDEA", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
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
        // ---- quick asks
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CHIPS.forEach { chip ->
                Text(chip, style = RtType.caption, color = RtColors.TextPrimary, modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, RtColors.Outline, RoundedCornerShape(50)).clickable(role = Role.Button) { send(chip) }.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        // ---- the box, Edit it yourself
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Edit, contentDescription = "Edit it yourself", tint = RtColors.TextPrimary,
                modifier = Modifier.size(44.dp).clip(CircleShape).background(RtColors.Surface).clickable(role = Role.Button) { focusManager.clearFocus(); onEdit(p) }.padding(11.dp),
            )
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = wish, onValueChange = { wish = it.take(300) },
                placeholder = { Text("Ask Keppo to change anything…", style = RtType.body, color = RtColors.TextTertiary) },
                enabled = working == null, maxLines = 3,
                textStyle = RtType.body.copy(color = RtColors.TextPrimary),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = RtColors.Primary, unfocusedBorderColor = RtColors.Hairline, cursorColor = RtColors.Primary),
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.ArrowUpward, contentDescription = "Change it", tint = if (wish.isNotBlank()) RtColors.OnPrimary else RtColors.TextTertiary,
                modifier = Modifier.size(44.dp).clip(CircleShape).background(if (wish.isNotBlank()) RtColors.Primary else RtColors.Surface).clickable(role = Role.Button) { send(wish) }.padding(11.dp),
            )
        }
    }
    StudioSheet(historyOpen, { historyOpen = false }, "History") {
        HistoryList(c, p, onPicked = { v ->
            historyOpen = false
            say(TalkLine(true, "Back to: ${v.label}", System.currentTimeMillis()))
            c.appScope.launch { val ok = ReelChange.restore(c, p.id, v); say(TalkLine(false, if (ok) "Making that version again" else "Couldn't make it again: one of its clips is gone.", System.currentTimeMillis(), if (ok) "Back to: ${v.label}" else null)) }
        })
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
internal fun ReelVideo(file: File, version: Long, muted: Boolean, modifier: Modifier, onTap: (() -> Unit)? = null, seek: Pair<Long, Long>? = null) {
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
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { useController = false } },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = modifier.clickable(role = Role.Button, onClickLabel = if (onTap != null) "Close the keyboard" else "Play or pause") { if (onTap != null) onTap() else player.playWhenReady = !player.playWhenReady },
    )
}
