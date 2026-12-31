package com.ridetrack.app.ui.moments

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.animateContentSize
import com.ridetrack.app.ui.format.Units
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.ridetrack.telemetry.moments.telemetryAt
import kotlin.math.roundToInt
import com.ridetrack.app.studio.MomentSoundJson
import com.ridetrack.app.studio.MomentSoundMix
import com.ridetrack.app.studio.MomentSoundSettings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.gestures.draggable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ridetrack.app.AppContainer
import com.ridetrack.app.moments.Moment
import com.ridetrack.app.moments.MomentKind
import com.ridetrack.app.ui.appViewModel
import com.ridetrack.app.ui.common.sampleAt
import com.ridetrack.app.ui.components.Stat
import com.ridetrack.app.ui.components.StatRow
import com.ridetrack.app.ui.components.leanColor
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import com.ridetrack.telemetry.model.TelemetrySample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ViewerState(val loading: Boolean = true, val moments: List<Moment> = emptyList(), val samples: List<TelemetrySample> = emptyList())

class MomentViewerViewModel(private val c: AppContainer, rideId: String) : ViewModel() {
    private val samples = MutableStateFlow<List<TelemetrySample>>(emptyList())
    /** The rider's own keywords from all moments, offered when adding one. */
    val ownKeywords = MutableStateFlow<List<String>>(emptyList())

    val state: StateFlow<ViewerState> = combine(c.moments.observe(rideId), samples) { m, s -> ViewerState(false, m, s) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ViewerState())

    init {
        viewModelScope.launch {
            val s = c.rides.track(rideId).samples
            samples.value = s
            c.moments.fillTopSpeeds(rideId, s)
            runCatching { com.ridetrack.app.moments.KeywordTagger.tagRide(c, rideId) }
            ownKeywords.value = runCatching { c.moments.allLive().flatMap { m -> m.keywords.orEmpty().filter { it.kind == com.ridetrack.app.moments.MomentKeyword.Kind.OWN && !it.removed }.map { it.text } }.distinct() }.getOrDefault(emptyList())
        }
    }

    fun removeKeyword(m: Moment, text: String) {
        viewModelScope.launch { c.moments.setKeywords(m.id, com.ridetrack.app.moments.MomentKeywords.remove(c.moments.keywords(m.id).orEmpty(), text)) }
    }

    fun addKeyword(m: Moment, text: String) {
        viewModelScope.launch {
            c.moments.setKeywords(m.id, com.ridetrack.app.moments.MomentKeywords.add(c.moments.keywords(m.id).orEmpty(), text))
            if (ownKeywords.value.none { it.equals(text.trim(), ignoreCase = true) }) ownKeywords.value = listOf(text.trim()) + ownKeywords.value
        }
    }

    /** What the rider said, typed by hand (free riders' captions, or a fix to Gemini's). */
    fun setSaid(m: Moment, text: String) {
        viewModelScope.launch { c.moments.setTranscript(m.id, text.trim()) }
    }

    fun toggleStar(m: Moment) {
        viewModelScope.launch { c.moments.setStarred(m.id, !m.starred) }
    }

    fun delete(m: Moment) {
        viewModelScope.launch { c.trash.deleteMoment(m.id) }
    }

    /** Keeps the clip (its trimmed part, if set) in Studio's Saved clips; [done] gets the message. */
    fun saveClip(m: Moment, done: (String) -> Unit) {
        viewModelScope.launch {
            val ok = runCatching {
                val ride = c.rides.get(m.rideId)
                val lines = withContext(Dispatchers.IO) { com.ridetrack.app.studio.StudioText.load(m.file) }.orEmpty()
                val end = m.trimEndMillis ?: m.durationMillis ?: 0L
                c.savedClips.save(
                    android.net.Uri.fromFile(m.file), m.trimStartMillis ?: 0L, end, lines,
                    from = ride?.let { "${it.name} · ${Format.rideDate(it.startTimeMillis)}" }, rideId = m.rideId, atMillis = m.videoStartMillis,
                    camera = m.camera, topKmh = m.topSpeedMps?.let { (it * 3.6).roundToInt() },
                )
            }.onFailure { c.errors.record("Studio saved clips", "Couldn't save the clip", it) }.isSuccess
            done(if (ok) "Saved · Studio › Library › Saved clips" else "Couldn't save the clip")
        }
    }

    /** [st] on every clip of this ride, each keeping its own fixes (they belong to its recording). */
    fun soundOnAll(st: MomentSoundSettings, done: (String) -> Unit) {
        viewModelScope.launch {
            val clips = state.value.moments.filter { it.kind == MomentKind.CLIP && it.file.isFile }
            val n = withContext(Dispatchers.IO) {
                clips.count { m ->
                    runCatching {
                        // Its fixes and volume lines stay its own (they belong to its recording).
                        val own = com.ridetrack.app.studio.MomentSoundDefaults.of(c.appContext, m.file)
                        MomentSoundJson.save(
                            m.file,
                            st.copy(voiceFx = st.voiceFx.copy(fixes = own.voiceFx.fixes), engineFx = st.engineFx.copy(fixes = own.engineFx.fixes), voiceLine = own.voiceLine, engineLine = own.engineLine),
                            com.ridetrack.app.studio.MomentSoundDefaults.get(c.appContext),
                        )
                    }.isSuccess
                }
            }
            done("Sound set on $n moment${if (n == 1) "" else "s"}")
        }
    }
}

/** Full-screen moments of one ride; swipe between them. Clips loop, photos sit still. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MomentViewerScreen(rideId: String, startId: String?, onBack: () -> Unit, onShareMoment: (String) -> Unit, startAtMs: Long? = null) {
    // Opened at a second of the clip (a note in Keppo Journal): only the first time it loads.
    var startAt by remember { mutableStateOf(startAtMs) }
    val vm = appViewModel(key = "moments-$rideId") { MomentViewerViewModel(it, rideId) }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onBack)
    var confirmDelete by remember { mutableStateOf<Moment?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2_000)
            toast = null
        }
    }

    val player = remember { ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE } }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.playWhenReady = false }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    // Two-mic clips: the engine mic plays alongside, kept in step; listen to your voice, the engine or both.
    val enginePlayer = remember { ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE } }
    DisposableEffect(enginePlayer) { onDispose { enginePlayer.release() } }
    var hasEngine by remember { mutableStateOf(false) }
    // Both cameras: the other camera's video plays alongside, silent, kept in step.
    val pairPlayer = remember { ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE; volume = 0f } }
    DisposableEffect(pairPlayer) { onDispose { pairPlayer.release() } }
    var pairInfo by remember { mutableStateOf<com.ridetrack.app.moments.DualPair.Info?>(null) }
    val engineSync = remember { com.ridetrack.app.moments.EngineTrackSync() }
    // The moment's sound as its Sound panel sets it (both mics, cleaned and mixed), kept in step like the engine.
    val mixPlayer = remember { ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE; volume = 0f } }
    DisposableEffect(mixPlayer) { onDispose { mixPlayer.release() } }
    val mixSync = remember { com.ridetrack.app.moments.EngineTrackSync() }
    var mixFile by remember { mutableStateOf<java.io.File?>(null) }
    // Hold to compare: the clip as recorded (your voice, the engine under it).
    var comparing by remember { mutableStateOf(false) }
    // What you said: cleaned (fillers and false starts out) or word for word.
    var asSaid by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    LaunchedEffect(muted, hasEngine, mixFile, comparing) {
        val mixing = mixFile != null && !comparing
        player.volume = if (muted || mixing) 0f else 1f
        enginePlayer.volume = if (muted || mixing || !hasEngine) 0f else ENGINE_UNDER_VOICE
        mixPlayer.volume = if (muted || !mixing) 0f else 1f
    }
    LaunchedEffect(mixFile) {
        val f = mixFile
        if (f == null) {
            mixPlayer.stop()
            mixPlayer.clearMediaItems()
        } else {
            mixPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(f)))
            mixPlayer.prepare()
            mixPlayer.seekTo(player.currentPosition.coerceAtLeast(0))
        }
    }
    LaunchedEffect(player) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = player.duration.takeIf { it > 0 } ?: durationMs
            isPlaying = player.playWhenReady
            if (hasEngine) engineSync.keepInStep(player, enginePlayer, positionMs)
            if (mixFile != null) mixSync.keepInStep(player, mixPlayer, positionMs)
            pairInfo?.let { info ->
                if (pairPlayer.playWhenReady != player.playWhenReady) pairPlayer.playWhenReady = player.playWhenReady
                val want = info.pairAt(positionMs)
                if (kotlin.math.abs(pairPlayer.currentPosition - want) > 120) pairPlayer.seekTo(want)
            }
            delay(POSITION_TICK_MS)
        }
    }

    Box(Modifier.fillMaxSize().background(RtColors.Background)) {
        if (s.loading) return@Box
        if (s.moments.isEmpty()) {
            LaunchedEffect(Unit) { onBack() }
            return@Box
        }
        val initial = s.moments.indexOfFirst { it.id == startId }.coerceAtLeast(0)
        val pager = rememberPagerState(initialPage = initial) { s.moments.size }
        val current = s.moments.getOrNull(pager.currentPage) ?: return@Box
        val clip = current.kind == MomentKind.CLIP
        // One player, loaded with whichever clip is on screen.
        // Both cameras: the moment's layout, saved as it's changed.
        var dualLayout by remember(current.id) { mutableStateOf<com.ridetrack.app.moments.DualLayout?>(null) }
        LaunchedEffect(current.id) {
            dualLayout = withContext(Dispatchers.IO) { if (current.hasPair) com.ridetrack.app.moments.DualLayout.read(current.file) else null }
        }
        LaunchedEffect(dualLayout) {
            val l = dualLayout ?: return@LaunchedEffect
            delay(400)
            withContext(Dispatchers.IO) { runCatching { com.ridetrack.app.moments.DualLayout.write(current.file, l) } }
        }
        LaunchedEffect(current.id) {
            val pair = if (clip && current.hasPair) withContext(Dispatchers.IO) { com.ridetrack.app.moments.DualPair.read(current.file, current.camera) } else null
            pairInfo = pair
            if (pair != null) {
                pairPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(current.pairFile)))
                pairPlayer.prepare()
            } else {
                pairPlayer.stop()
                pairPlayer.clearMediaItems()
            }
            hasEngine = clip && current.engineFile.isFile
            if (hasEngine) {
                enginePlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(current.engineFile)))
                enginePlayer.prepare()
            } else {
                enginePlayer.stop()
                enginePlayer.clearMediaItems()
            }
            if (clip) {
                player.setMediaItem(MediaItem.fromUri(Uri.fromFile(current.file)))
                player.prepare()
                startAt?.takeIf { current.id == startId }?.let { player.seekTo((it - 1_000).coerceAtLeast(0)); startAt = null }
                player.playWhenReady = true
            } else {
                player.stop()
                player.clearMediaItems()
            }
            positionMs = 0
            more = false
        }
        // Its sound settings (Clean on unless set otherwise), and its mix made a moment after a change.
        var sound by remember(current.id) { mutableStateOf<MomentSoundSettings?>(null) }
        var soundNote by remember(current.id) { mutableStateOf<String?>(null) }
        var soundTouched by remember(current.id) { mutableStateOf(false) }
        var soundOpen by remember { mutableStateOf(false) }
        LaunchedEffect(current.id) {
            mixFile = null
            sound = if (clip) withContext(Dispatchers.IO) { runCatching { com.ridetrack.app.studio.MomentSoundDefaults.of(context, current.file) }.getOrNull() } ?: MomentSoundSettings() else null
        }
        LaunchedEffect(current.id, sound) {
            val st = sound ?: return@LaunchedEffect
            val engine = current.engineFile.takeIf { it.isFile }
            withContext(Dispatchers.IO) { MomentSoundMix.cached(context, current.file, engine, st) }?.let { mixFile = it; soundNote = null; return@LaunchedEffect }
            // Swiping past a moment doesn't start the work; a change waits for the finger to stop.
            delay(if (soundTouched) 500 else 1_500)
            if (soundTouched) withContext(Dispatchers.IO) { runCatching { MomentSoundJson.save(current.file, st, com.ridetrack.app.studio.MomentSoundDefaults.get(context)) } }
            val job = coroutineContext[kotlinx.coroutines.Job]
            var shown = -1
            soundNote = if (st.clean) "Cleaning…" else "Mixing…"
            val r = withContext(Dispatchers.Default) {
                runCatching {
                    MomentSoundMix.render(context, current.file, engine, st, cancelled = { job?.isActive == false }) { p ->
                        val pc = (p * 100).roundToInt()
                        if (pc / 5 != shown / 5) { shown = pc; soundNote = (if (st.clean) "Cleaning… " else "Mixing… ") + "$pc%" }
                    }
                }.getOrNull()
            }
            if (job?.isActive == false) return@LaunchedEffect
            soundNote = if (r == null) "Couldn't make the sound; playing it as recorded." else null
            r?.let { mixFile = it.file }
        }
        var menu by remember { mutableStateOf(false) }

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Top: back, "Moment 4 of 23", star, previous and next.
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = RtColors.TextPrimary) }
                Text("Moment", style = RtType.title, color = RtColors.TextPrimary)
                Text(" ${pager.currentPage + 1} of ${s.moments.size}", style = RtType.title, color = RtColors.TextSecondary)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.toggleStar(current) }) {
                    Icon(if (current.starred) Icons.Rounded.Star else Icons.Rounded.StarOutline, if (current.starred) "Unstar" else "Star", tint = if (current.starred) RtColors.Warning else RtColors.TextSecondary)
                }
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = pager.currentPage > 0) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous moment", tint = if (pager.currentPage > 0) RtColors.TextPrimary else RtColors.TextTertiary)
                }
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, enabled = pager.currentPage < s.moments.lastIndex) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next moment", tint = if (pager.currentPage < s.moments.lastIndex) RtColors.TextPrimary else RtColors.TextTertiary)
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // The clip, in a card: swipe for the next moment, tap to play or pause.
                val dual = dualLayout
                Box(
                    (if (dual != null) Modifier.align(Alignment.CenterHorizontally).heightIn(max = 600.dp).aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                    else Modifier.fillMaxWidth().aspectRatio(4f / 3.4f)).clip(RoundedCornerShape(20.dp)).background(Color.Black),
                ) {
                    HorizontalPager(pager, Modifier.fillMaxSize(), key = { s.moments[it].id }) { page ->
                        val m = s.moments[page]
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clickable(enabled = m.kind == MomentKind.CLIP, onClickLabel = "Play or pause", indication = null, interactionSource = null) {
                                    player.playWhenReady = !player.playWhenReady
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (page == pager.currentPage && dual != null && m.id == current.id) {
                                // Both cameras, as laid out: drag the line, reframe a half, move the pop-up.
                                val mainCam = if (m.camera == "back") "back" else "front"
                                val pairCam = if (mainCam == "back") "front" else "back"
                                val sources = if (m.kind == MomentKind.CLIP) {
                                    mapOf(mainCam to DualSource.Video(player), pairCam to DualSource.Video(pairPlayer))
                                } else {
                                    mapOf(mainCam to DualSource.Still(m.file), pairCam to DualSource.Still(m.pairFile))
                                }
                                DualFrame(
                                    dual, sources, Modifier.fillMaxSize(),
                                    onChange = { dualLayout = it },
                                    onTap = { if (m.kind == MomentKind.CLIP) player.playWhenReady = !player.playWhenReady },
                                )
                            } else if (m.kind == MomentKind.CLIP && page == pager.currentPage) {
                                AndroidView(
                                    factory = { ctx -> PlayerView(ctx).apply { useController = false } },
                                    update = { it.player = player },
                                    onRelease = { it.player = null },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (m.kind == MomentKind.CLIP) {
                                Thumb(m.thumb, Modifier.fillMaxSize(), maxEdge = 1080)
                            } else {
                                Thumb(m.file, Modifier.fillMaxSize(), maxEdge = 1600)
                            }
                        }
                    }
                    // What it is and when, over the picture.
                    Row(
                        Modifier.align(Alignment.TopStart).padding(12.dp).background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(7.dp).background(momentColor(current), CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text("${momentTitle(current)} · ${Format.timeOfDay(current.timeMillis)}", style = RtType.caption, color = Color.White, maxLines = 1)
                    }
                    if (clip) {
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                            PlayerControls(
                                playing = isPlaying,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                eventAtMs = (current.timeMillis - current.videoStartMillis).takeIf { it in 0..durationMs },
                                eventColor = momentColor(current),
                                muted = muted,
                                onToggle = { player.playWhenReady = !player.playWhenReady },
                                onSeek = { ms -> player.seekTo(ms); positionMs = ms; if (hasEngine) engineSync.follow(enginePlayer, ms); if (mixFile != null) mixSync.follow(mixPlayer, ms) },
                                onMute = { muted = !muted },
                            )
                        }
                    }
                }

                dual?.let { l -> DualControls(l, { dualLayout = it }) }

                // The moment's Sound: Clean or Original, and the panel with every setting.
                sound?.let { st ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RtColors.Surface)
                            .clickable(role = Role.Button, onClickLabel = "Open the sound settings") { soundOpen = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Sound", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.width(64.dp))
                        Text(soundNote ?: if (st.clean) "Clean · ${st.strength.label}" else "Original", style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
                        Text("Change", style = RtType.button, color = RtColors.Primary)
                    }
                    if (soundOpen) {
                        androidx.compose.material3.ModalBottomSheet(
                            onDismissRequest = { soundOpen = false; comparing = false },
                            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
                            containerColor = RtColors.Surface,
                        ) {
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Sound", style = RtType.headline, color = RtColors.TextPrimary)
                                MomentSoundPanel(
                                    s = st, clip = current.file, engineFile = current.engineFile.takeIf { it.isFile },
                                    lengthMs = durationMs, posMs = positionMs, note = soundNote,
                                    onChange = { sound = it; soundTouched = true },
                                    onCompare = { comparing = it },
                                    onSeek = { ms -> player.seekTo(ms); positionMs = ms; if (hasEngine) engineSync.follow(enginePlayer, ms); if (mixFile != null) mixSync.follow(mixPlayer, ms) },
                                    onAll = { vm.soundOnAll(st) { toast = it } },
                                    onReset = { sound = com.ridetrack.app.studio.MomentSoundDefaults.get(context); soundTouched = true },
                                )
                            }
                        }
                    }
                }

                // The ride at the frame on screen.
                val at = if (clip) current.videoStartMillis + positionMs else current.timeMillis
                val point = telemetryAt(s.samples, at)
                val elevation = s.samples.sampleAt(at)?.altitudeM
                val g = point?.longitudinalG
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile("Speed", Format.speedValue(point?.speedMps ?: current.speedMps.takeIf { !clip }), Units.speedUnit, Modifier.weight(1f))
                    Tile("Lean", Format.lean(point?.leanDeg), null, Modifier.weight(1f), leanColor(point?.leanDeg))
                    Tile(
                        when {
                            g != null && g < -0.05 -> "Braking"
                            g != null && g > 0.05 -> "Accel"
                            else -> "G"
                        },
                        point?.combinedG?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: Format.DASH, null, Modifier.weight(1f), RtColors.GForce,
                    )
                    Tile("Elev.", elevation?.let { "${it.roundToInt()}" } ?: Format.DASH, if (elevation != null) "m" else null, Modifier.weight(1f))
                }

                // Why it started, in plain words: "Your voice · clearly heard · 96 km/h".
                if (clip) {
                    val speedMps = current.why?.speedKmh?.let { it / 3.6 } ?: current.speedMps
                    com.ridetrack.app.moments.MomentWhy.line(current, speedMps?.let { Format.speedWithUnit(it) })?.let { why ->
                        Text("WHY IT STARTED", style = RtType.label, color = RtColors.TextTertiary)
                        Text(why, style = RtType.body, color = RtColors.TextPrimary)
                    }
                }

                // When you talked: marked by hand while it plays, to check the voice start against.
                if (clip) TalkMarker(current, positionMs, durationMs) { ms -> player.seekTo(ms); positionMs = ms; if (hasEngine) engineSync.follow(enginePlayer, ms) }

                // What you said: cleaned to read, or word for word; tap to write or fix it.
                if (clip) {
                    var writing by remember(current.id) { mutableStateOf(false) }
                    val said = current.transcript?.takeIf { it.isNotBlank() }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("WHAT YOU SAID", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
                        if (said != null) {
                            Pill("Cleaned", !asSaid) { asSaid = false }
                            Spacer(Modifier.width(6.dp))
                            Pill("As said", asSaid) { asSaid = true }
                        }
                    }
                    val shown = said?.let { if (asSaid) it else cleanSaid(it).ifBlank { it } }
                    var long by remember(current.id, asSaid) { mutableStateOf(false) }
                    Text(
                        if (shown != null) "“$shown”" else "Write what you said ›",
                        style = if (shown != null) RtType.body else RtType.caption,
                        color = if (shown != null) RtColors.TextPrimary else RtColors.Primary,
                        maxLines = if (more) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { if (!more) long = it.hasVisualOverflow },
                        modifier = Modifier.clickable(role = Role.Button, onClickLabel = if (said != null) "Edit what you said" else "Write what you said") { writing = true },
                    )
                    if (shown != null && (long || more)) {
                        Text(
                            if (more) "Less" else "More",
                            style = RtType.caption, color = RtColors.Primary,
                            modifier = Modifier.clickable(role = Role.Button) { more = !more }.padding(vertical = 2.dp),
                        )
                    }
                    if (writing) {
                        var text by remember { mutableStateOf(said.orEmpty()) }
                        AlertDialog(
                            onDismissRequest = { writing = false },
                            title = { Text("What you said") },
                            text = {
                                OutlinedTextField(text, { text = it }, placeholder = { Text("Bhai, ye road toh ekdum mast hai") }, minLines = 2)
                            },
                            confirmButton = { TextButton(onClick = { vm.setSaid(current, text); writing = false }) { Text("Save") } },
                            dismissButton = { TextButton(onClick = { writing = false }) { Text("Cancel") } },
                        )
                    }
                    // The keywords, in two groups: the riding (from the ride and its sound), and the scene (seen, or your own tags).
                    val own by vm.ownKeywords.collectAsStateWithLifecycle()
                    Row(verticalAlignment = Alignment.Top) {
                        Text("RIDING", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.width(64.dp).padding(top = 6.dp))
                        Box(Modifier.weight(1f)) {
                            KeywordChips(current.keywords, own, onRemove = { vm.removeKeyword(current, it) }, onAdd = { vm.addKeyword(current, it) }, kinds = setOf(com.ridetrack.app.moments.MomentKeyword.Kind.RIDE, com.ridetrack.app.moments.MomentKeyword.Kind.SOUND), addLabel = null)
                        }
                    }
                    Row(verticalAlignment = Alignment.Top) {
                        Text("SCENE", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.width(64.dp).padding(top = 6.dp))
                        Box(Modifier.weight(1f)) {
                            KeywordChips(current.keywords, own, onRemove = { vm.removeKeyword(current, it) }, onAdd = { vm.addKeyword(current, it) }, kinds = setOf(com.ridetrack.app.moments.MomentKeyword.Kind.SCENE, com.ridetrack.app.moments.MomentKeyword.Kind.OWN), addLabel = "Tag")
                        }
                    }
                    // Each mic's levels and clipping, to troubleshoot a clip that sounds broken (folded).
                    val check = androidx.compose.runtime.remember(current.id) { com.ridetrack.app.moments.SoundCheck.read(current.file) }
                    check?.let { SoundCheckCard(it) }
                    // How its captions' timing was checked against the voice.
                    val fit = androidx.compose.runtime.remember(current.id) { com.ridetrack.app.transcribe.CaptionCheck.read(current.file) }
                    fit?.let { Text(com.ridetrack.app.transcribe.CaptionCheck.line(it), style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.padding(horizontal = 4.dp)) }
                }
                Spacer(Modifier.height(4.dp))
            }

            // Keep it (Studio's Saved clips), share it, and the rest under ⋯.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (clip) {
                    com.ridetrack.app.ui.components.PrimaryButton("Keep", { vm.saveClip(current) { toast = it } }, Modifier.weight(1f), icon = Icons.Outlined.BookmarkAdd)
                } else {
                    com.ridetrack.app.ui.components.PrimaryButton("Save to gallery", {
                        scope.launch { toast = if (saveToGallery(context, current, sound)) "Saved to your gallery" else "Couldn't save" }
                    }, Modifier.weight(1f), icon = Icons.Outlined.Download)
                }
                RoundAction(Icons.Outlined.IosShare, "Share") { onShareMoment(current.id) }
                Box {
                    RoundAction(Icons.Rounded.MoreHoriz, "More") { menu = true }
                    androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = RtColors.SurfaceRaised) {
                        androidx.compose.material3.DropdownMenuItem(text = { Text("Share the original file") }, onClick = { menu = false; share(context, current) })
                        if (clip) androidx.compose.material3.DropdownMenuItem(text = { Text("Save to gallery") }, onClick = {
                            menu = false
                            scope.launch { toast = if (saveToGallery(context, current, sound)) "Saved to your gallery" else "Couldn't save" }
                        })
                        if (clip) {
                            // Only clips sent here go into Keppo Journal; the rest of the ride is its notes there.
                            val picks = com.ridetrack.app.ui.appContainer().journalPicks
                            val sent = picks.picked.collectAsStateWithLifecycle().value.contains(current.id)
                            val c = com.ridetrack.app.ui.appContainer()
                            androidx.compose.material3.DropdownMenuItem(text = { Text(if (sent) "Take out of Keppo Journal" else "Send to Keppo Journal") }, onClick = {
                                menu = false
                                picks.set(current.id, !sent)
                                scope.launch { c.journal.onRideSaved(current.rideId) }
                                toast = if (sent) "Taken out of Keppo Journal" else "Sent to Keppo Journal"
                            })
                        }
                        androidx.compose.material3.DropdownMenuItem(text = { Text("Delete", color = RtColors.Error) }, onClick = { menu = false; confirmDelete = current })
                    }
                }
            }
        }
        toast?.let {
            Text(
                it,
                style = RtType.caption,
                color = RtColors.TextPrimary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(RtColors.SurfaceRaised, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }

    confirmDelete?.let { m ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(if (m.kind == MomentKind.CLIP) "Delete this clip?" else "Delete this photo?") },
            text = { Text("It moves to Recently deleted. You can restore it there for 30 days.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(m)
                    confirmDelete = null
                }) { Text("Delete", color = RtColors.Error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
            containerColor = RtColors.SurfaceRaised,
        )
    }
}

private const val POSITION_TICK_MS = 100L
/** With "Both", the engine mic plays this loud under your voice. */
private const val ENGINE_UNDER_VOICE = 0.4f

/** Which of a two-mic clip's mics to hear. */
/**
 * "When you talked": tap Start as talking (or singing, laughing) begins and End as it stops,
 * while the clip plays. The marks sit on a strip under the buttons, are saved next to the clip
 * and go in the ride export, so the voice start can be scored against what really happened.
 */
@Composable
private fun TalkMarker(m: Moment, positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    var marks by remember(m.id) { mutableStateOf<List<com.ridetrack.app.moments.TalkMarks.Span>>(emptyList()) }
    var from by remember(m.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(m.id) { marks = withContext(Dispatchers.IO) { com.ridetrack.app.moments.TalkMarks.read(m.file) } }
    fun save(new: List<com.ridetrack.app.moments.TalkMarks.Span>) {
        marks = new
        scope.launch(Dispatchers.IO) { runCatching { com.ridetrack.app.moments.TalkMarks.write(m.file, new) } }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("WHEN YOU TALKED", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
        val start = from
        if (start != null) {
            Pill("Cancel", false) { from = null }
            Spacer(Modifier.width(6.dp))
        }
        Pill(if (start == null) "Start talking" else "End · from ${Format.clock(start)}", start != null) {
            if (start == null) {
                from = positionMs
            } else {
                save(com.ridetrack.app.moments.TalkMarks.add(marks, start, positionMs))
                from = null
            }
        }
    }
    // The strip: the marked talking in the accent colour, the playhead in white.
    val total = durationMs.coerceAtLeast(1)
    val accent = RtColors.Primary
    val pending = from
    androidx.compose.foundation.Canvas(
        Modifier.fillMaxWidth().height(10.dp).semantics {
            contentDescription = "Talking marked: ${marks.size} parts, ${Format.clock(com.ridetrack.app.moments.TalkMarks.total(marks))} in all"
        },
    ) {
        val w = size.width
        drawRect(Color.White.copy(alpha = 0.12f))
        marks.forEach { sp ->
            val x0 = w * sp.startMs / total
            val x1 = w * sp.endMs / total
            drawRect(accent, topLeft = androidx.compose.ui.geometry.Offset(x0, 0f), size = androidx.compose.ui.geometry.Size((x1 - x0).coerceAtLeast(2f), size.height))
        }
        if (pending != null) {
            val x0 = w * minOf(pending, positionMs) / total
            val x1 = w * maxOf(pending, positionMs) / total
            drawRect(accent.copy(alpha = 0.45f), topLeft = androidx.compose.ui.geometry.Offset(x0, 0f), size = androidx.compose.ui.geometry.Size((x1 - x0).coerceAtLeast(2f), size.height))
        }
        val x = (w * positionMs / total).coerceIn(0f, w - 2f)
        drawRect(Color.White, topLeft = androidx.compose.ui.geometry.Offset(x, 0f), size = androidx.compose.ui.geometry.Size(2f, size.height))
    }
    if (marks.isEmpty() && pending == null) {
        Text("Tap Start talking as you begin talking, singing or laughing, and End as you stop. Goes in the ride export.", style = RtType.caption, color = RtColors.TextSecondary)
    } else if (marks.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            marks.forEach { sp ->
                Row(
                    Modifier.background(RtColors.Primary.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(start = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${Format.clock(sp.startMs)}–${Format.clock(sp.endMs)}",
                        style = RtType.caption, color = RtColors.TextPrimary,
                        modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Play from here") { onSeek(sp.startMs) }.padding(vertical = 6.dp),
                    )
                    Text(
                        "✕", style = RtType.caption, color = RtColors.TextSecondary,
                        modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Remove this mark") { save(com.ridetrack.app.moments.TalkMarks.remove(marks, sp)) }.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}


/** One number at the frame on screen: label over value. */
@Composable
private fun Tile(label: String, value: String, unit: String?, modifier: Modifier, color: Color = RtColors.TextPrimary) {
    Column(modifier.background(RtColors.Surface, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label.uppercase(), style = RtType.label, color = RtColors.TextTertiary, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = RtType.metricS, color = color, maxLines = 1)
            unit?.let { Text(" $it", style = RtType.caption, color = RtColors.TextSecondary, maxLines = 1) }
        }
    }
}

@Composable
private fun Pill(label: String, on: Boolean, onClick: () -> Unit) = Text(
    label,
    style = RtType.caption,
    color = if (on) RtColors.Primary else RtColors.TextSecondary,
    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) RtColors.Primary.copy(alpha = 0.16f) else Color.Transparent)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp),
)

/** Choices side by side in one rounded bar; the picked one filled. */
@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp).border(1.dp, RtColors.Outline, CircleShape)) {
        Icon(icon, contentDescription = label, tint = RtColors.TextPrimary)
    }
}

/** Play/pause, a seek bar (with a tick where the event happened), time and mute. */
@Composable
private fun PlayerControls(
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    eventAtMs: Long?,
    eventColor: Color,
    muted: Boolean,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onMute: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .size(44.dp)
                .background(Color.White, CircleShape)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { contentDescription = if (playing) "Pause" else "Play" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(24.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            val max = durationMs.coerceAtLeast(1L).toFloat()
            if (eventAtMs != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(eventAtMs / max)
                            .height(14.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) { Box(Modifier.size(3.dp, 14.dp).background(eventColor, RoundedCornerShape(2.dp))) }
                }
            }
            Slider(
                value = positionMs.toFloat().coerceIn(0f, max),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..max,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.25f)),
                modifier = Modifier.semantics { contentDescription = "Seek" },
            )
        }
        Text(
            "${Format.clock(positionMs)} / ${Format.clock(durationMs)}",
            style = RtType.caption.copy(fontFeatureSettings = "tnum"),
            color = Color.White.copy(alpha = 0.85f),
        )
        IconButton(onClick = onMute, modifier = Modifier.background(Color.White.copy(alpha = 0.12f), CircleShape)) {
            Icon(
                if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (muted) "Unmute" else "Mute",
                tint = Color.White,
            )
        }
    }
}

private fun mime(m: Moment) = if (m.kind == MomentKind.CLIP) "video/mp4" else "image/jpeg"

private fun share(context: Context, m: Moment) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".exports", m.file)
        val send = Intent(Intent.ACTION_SEND).setType(mime(m)).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share moment"))
    }
}

/**
 * Copies into Movies/ or Pictures/Keppo Moto (no permission needed on Android 10+). A clip goes
 * with its sound as its Sound panel sets it (both mics, cleaned and mixed); as recorded if that
 * can't be made.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private suspend fun saveToGallery(context: Context, m: Moment, sound: MomentSoundSettings?): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    if (sound == null || m.kind != MomentKind.CLIP) return copyToGallery(context, m, m.file)
    val made = runCatching {
        val engine = m.engineFile.takeIf { it.isFile }
        val mix = withContext(Dispatchers.Default) { MomentSoundMix.render(context, m.file, engine, sound) }?.file ?: return@runCatching null
        val out = java.io.File(context.cacheDir, "save-${m.timeMillis}.mp4")
        com.ridetrack.app.share.MomentVideoExporter(context).export(m.file, out, m.videoStartMillis, draw = null, onProgress = {}, mixAudio = mix).getOrNull()
    }.getOrNull()
    return try { copyToGallery(context, m, made ?: m.file) } finally { made?.delete() }
}

private suspend fun copyToGallery(context: Context, m: Moment, file: java.io.File): Boolean = withContext(Dispatchers.IO) {
    val video = m.kind == MomentKind.CLIP
    val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, m.file.name)
        put(MediaStore.MediaColumns.MIME_TYPE, mime(m))
        put(MediaStore.MediaColumns.RELATIVE_PATH, (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/Keppo Moto")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(collection, values) ?: return@withContext false
    runCatching {
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    }.onFailure { resolver.delete(uri, null, null) }.isSuccess
}


/** A clip's sound check, folded: each mic's peak and average dBFS, samples at 0 dBFS, and clipping events across the clip. */
@Composable
private fun SoundCheckCard(c: com.ridetrack.app.moments.SoundCheck) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val worst = listOfNotNull(c.voice, c.engine).sumOf { it.clippingEvents }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RtColors.Surface)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (open) "Fold" else "Show the sound check") { open = !open }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SOUND CHECK", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
            Text(if (worst == 0) "No clipping" else "$worst clipping events", style = RtType.caption, color = if (worst == 0) RtColors.Ok else RtColors.Warning)
            Text(if (open) "  ▾" else "  ▸", style = RtType.caption, color = RtColors.TextTertiary)
        }
        if (open) {
            listOfNotNull(c.voice?.let { "Voice mic" to it }, c.engine?.let { "Engine mic" to it }).forEach { (name, r) ->
                Text(name, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        String.format(java.util.Locale.US, "%.1f", r.peakDbfs) to "Peak dBFS",
                        String.format(java.util.Locale.US, "%.1f", r.averageDbfs) to "Average dBFS",
                        String.format(java.util.Locale.US, "%,d", r.atFullScale) to "At 0 dBFS",
                        r.clippingEvents.toString() to "Clipping events",
                    ).forEach { (v, k) ->
                        Column(Modifier.weight(1f)) {
                            Text(v, style = RtType.bodyStrong, color = if (k != "Average dBFS" && (v.startsWith("-0.0") || v == "0.0" || (k.startsWith("At") && v != "0") || (k.startsWith("Clip") && v != "0"))) RtColors.Warning else RtColors.TextPrimary)
                            Text(k, style = RtType.caption, color = RtColors.TextSecondary, maxLines = 2)
                        }
                    }
                }
                // Clipping events over time: one bar per second of the clip.
                if (r.eventsPerSecond.isNotEmpty()) {
                    val most = r.eventsPerSecond.maxOrNull()?.coerceAtLeast(1) ?: 1
                    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        r.eventsPerSecond.forEach { e ->
                            Box(Modifier.weight(1f).fillMaxHeight(if (e == 0) 0.06f else (0.2f + 0.8f * e / most)).background(if (e == 0) RtColors.SurfaceRaised else RtColors.Warning, RoundedCornerShape(1.dp)))
                        }
                    }
                    Row {
                        Text("0:00", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
                        Text(com.ridetrack.app.ui.format.Format.clock(r.eventsPerSecond.size * 1000L), style = RtType.caption, color = RtColors.TextTertiary)
                    }
                }
            }
            Text("0 dBFS is as loud as the mic can record: samples there are cut off (clipped). Clipping events are 3 or more samples in a row at the top.", style = RtType.caption, color = RtColors.TextTertiary)
        }
    }
}
