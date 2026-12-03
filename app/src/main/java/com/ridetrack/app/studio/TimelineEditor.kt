package com.ridetrack.app.studio

import androidx.compose.foundation.combinedClickable
import com.ridetrack.app.ui.format.Units
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.BorderOuter
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Moving
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material.icons.rounded.LibraryAddCheck
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.ui.appContainer
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.ridetrack.app.ui.moments.Thumb
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.asComposeRenderEffect

/** What a text dialog is for. */
internal sealed interface TextAsk {
    data object NewText : TextAsk
    data object NewCaption : TextAsk
    data class EditText(val id: String, val text: String) : TextAsk
    data class EditCaption(val index: Int, val line: Int, val text: String) : TextAsk
}

/** Which list of clips the add dialog is for. */
internal enum class AddWhat { CLIP, LAYER, REPLACE }

/** The selected clip's tool groups. */
internal enum class ClipTab { EDIT, TRIM, SPEED, LOOK, FRAME }

/** One frame at 30 fps. */
internal const val FRAME_MS = 33L
/** How many layers play their video in the preview at once (the top ones); more show a still. */
internal const val MAX_LAYER_VIDEOS = 3
/** A playing layer drifting this far from the edit jumps back in step. */
internal const val LAYER_DRIFT_MS = 250L
/** A timeline row's height. */
internal val ROW = 34.dp
/** The column of row names on the timeline's left. */
internal val ROW_NAME_W = 34.dp
/** The timeline's height to start with, and its least; the rider drags the handle above it. */
internal const val TIMELINE_DP = 230f
internal const val TIMELINE_MIN_DP = 120f

/**
 * The timeline editor: the edit plays live at the top (no rendering), the timeline below scrolls
 * under a fixed playhead to scrub (pinch to zoom). Tracks: clips (tap to select, drag the edges
 * to trim, Select more to pick several), markers, layers, captions, text and the sound tracks.
 * Tools change with what's selected. Edits are kept as you go; Save makes the video once.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun TimelineEditor(vm: StudioViewModel, s: StudioState, modifier: Modifier) {
    val plan = s.timeline ?: return
    val context = LocalContext.current
    val density = LocalDensity.current
    // The one preview: it plays the edit and the picture above draws the look, camera and graphics.
    val preview = remember { EditorPreview(context) }
    val files = remember { vm.previewFiles() }
    val active: Player = preview.player
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var safe by remember { mutableStateOf(false) }
    // Which view: 1 = the edit view (timeline and tools; the editor opens here), 0 = the big
    // preview. In between while a finger moves it or it settles.
    val viewP = remember { androidx.compose.animation.core.Animatable(1f) }
    val viewScope = androidx.compose.runtime.rememberCoroutineScope()
    fun goView(edit: Boolean) {
        viewScope.launch { viewP.animateTo(if (edit) 1f else 0f, androidx.compose.animation.core.tween(if (edit) 320 else 280, easing = if (edit) EaseRise else EaseLeave)) }
    }
    // Where a finger started moving the view from (1 or 0), while it moves it.
    var viewFrom by remember { mutableStateOf<Float?>(null) }
    var ask by remember { mutableStateOf<TextAsk?>(null) }
    // What's open: one card, sheet or panel at a time (EditorPanel). The names below are views onto it.
    val open = remember { mutableStateOf<EditorPanel?>(null) }
    var adding by open.slot({ (it as? EditorPanel.Adding)?.what }) { EditorPanel.Adding(it) }
    var mixer by open.flag(EditorPanel.Mixer)
    /** A horn or bump tapped on the engine row: (sound item, where it starts in the source, horn?). */
    var noisePick by remember { mutableStateOf<Triple<String, Long, Boolean>?>(null) }
    var historyOpen by remember { mutableStateOf(false) }
    var clipTab by remember { mutableStateOf(ClipTab.EDIT) }
    /** A tab's tool that picks the clip under the playhead and opens straight onto its panel. */
    var pendingTab by remember { mutableStateOf<ClipTab?>(null) }
    var qualityOpen by remember { mutableStateOf(false) }
    // 4K and 60 fps only when every clip allows them (asked once, when the sheet first opens).
    var qualityChoices by remember { mutableStateOf(false to false) }
    LaunchedEffect(qualityOpen) { if (qualityOpen) qualityChoices = vm.exportChoices() }
    /** Where the edit history stood when a clip panel opened (✕ goes back to it), and the clip's length then. */
    var panelFrom by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var addSticker by open.flag(EditorPanel.Sticker)
    var captionsOpen by open.flag(EditorPanel.Captions)
    var discard by remember { mutableStateOf(false) }
    var styleOpen by open.flag(EditorPanel.Style)
    var filterOpen by open.flag(EditorPanel.Filters)
    var addOpen by open.flag(EditorPanel.Add)
    var soundOpen by open.flag(EditorPanel.Music)
    // "Ask Studio to change it": open while typing (the timeline hides, so the video fills what's left above the keyboard).
    var asking by open.flag(EditorPanel.Ask)
    // Tool search (🔍 in the top bar): every tool by name, straight to it.
    var finding by open.flag(EditorPanel.Search)
    // A tool's half card over the lower half (which card, which tab); "Apply to track" for text.
    var card by open.slot({ (it as? EditorPanel.Card)?.let { c -> c.name to c.tab } }) { EditorPanel.Card(it.first, it.second) }
    var trackAll by remember { mutableStateOf(false) }
    LaunchedEffect(s.pick) { if (s.pick !is TimelinePick.Text) card = null }
    // The Overlays card (its tab), open over the lower half; null = closed.
    var overlaysTab by open.slot({ (it as? EditorPanel.Overlays)?.tab }) { EditorPanel.Overlays(it) }
    // The Adjust card: what it changes (the whole Reel, a block, a clip) and its tab; null = closed.
    var adjustOpen by open.slot({ (it as? EditorPanel.Adjust)?.target }) { EditorPanel.Adjust(it) }
    var adjustTab by remember { mutableStateOf("Adjust") }
    /** The Sound card's tab; null when it's closed. */
    var soundCard by open.slot({ (it as? EditorPanel.Sound)?.tab }) { EditorPanel.Sound(it) }
    /** The Cutout card's tab and the clip it's on; null when it's closed. */
    var cutoutTab by open.slot({ (it as? EditorPanel.Cutout)?.tab }) { EditorPanel.Cutout(it) }
    var cutIdx by remember { mutableIntStateOf(0) }
    /** Finding the rider, per clip (by its segment). */
    val cutWork = remember { androidx.compose.runtime.mutableStateMapOf<Int, CutoutWork>() }
    /** Bumped when a clip's masks are made, so the preview picks them up. */
    var maskVersion by remember { mutableIntStateOf(0) }
    // Selecting another adjustment block while the card is open: the card follows it.
    LaunchedEffect(s.pick) { (s.pick as? TimelinePick.Adjust)?.let { p -> if (adjustOpen is AdjustTarget.Item) adjustOpen = AdjustTarget.Item(p.id) } }
    var askReply by remember { mutableStateOf<String?>(null) }
    var askIdeas by remember { mutableStateOf(false) }
    // Studio's suggestions (jump cuts it left in), and the ones the rider said to keep.
    var moreOpen by remember { mutableStateOf(false) }
    var cutsOpen by open.flag(EditorPanel.Suggests)
    var soundRowsOpen by remember { mutableStateOf(false) }
    var keptCuts by remember { mutableStateOf(setOf<String>()) }
    // The cut whose transition is being picked (the clip after it); the clips part around it.
    var cutAt by open.slot({ (it as? EditorPanel.Transition)?.cut }) { EditorPanel.Transition(it) }
    // A word popping up on the video (the style's name after a swipe), and holding to see the made one.
    var flash by remember { mutableStateOf<String?>(null) }
    var holding by remember { mutableStateOf(false) }
    var styleAt by remember { mutableIntStateOf(-1) }
    // A crop being pinched on the video: shown straight away, kept on letting go.
    var crop by remember { mutableStateOf(CropLive()) }
    /** The crop frame while its corner is being dragged (shown live, kept on letting go). */
    var cropBox by remember { mutableStateOf<FrameBox?>(null) }
    // Typing on the video: a new text (id null) or the one being changed.
    var typing by remember { mutableStateOf(false) }
    var typingId by remember { mutableStateOf<String?>(null) }
    var captionTab by remember { mutableStateOf(CaptionTab.LOOK) }
    var captionLine by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var voiceOn by open.flag(EditorPanel.Voice)
    // Which parents are open in the tool bar (indices down the tree); back to the top on a new selection.
    var toolPath by remember { mutableStateOf(emptyList<Int>()) }
    LaunchedEffect(s.pick) { toolPath = emptyList() }
    // With nothing selected: the tab shown at the bottom (Edit · Sound · Text · Look · Add).
    var toolTab by remember { mutableStateOf<ToolTab?>(null) }
    var micAllowed by remember {
        mutableStateOf(androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micAllowed = it }
    val styles by appContainer().styles.styles.collectAsStateWithLifecycle()
    // A cut whose transition is playing on a loop (ms into the Reel); null when not.
    var loopAt by remember { mutableStateOf<Long?>(null) }
    // The preview's graphics (transitions, captions, text, stickers), drawn at half size.
    val art = remember(s.options.accent, s.options.grain, s.options.redlineStroke) {
        StudioArt(context, w = 540, h = 960, grainOn = s.options.grain, accentOverride = s.options.accent).also { it.redlineStroke = s.options.redlineStroke }
    }
    val pxPerMs = with(density) { 64.dp.toPx() } * zoom / 1000f
    // A selected clip shows the rest of its recording beside it: everything after it makes room.
    val map = remember(plan, s.pick, pxPerMs) { TimeMap.of(plan, (s.pick as? TimelinePick.Clip)?.index, pxPerMs) }
    val guide = remember { mutableStateOf<Float?>(null) }
    var halfPx by remember { mutableIntStateOf(0) }
    val pullMs = with(density) { 6.dp.toPx() } / pxPerMs
    val letGoMs = with(density) { 2.dp.toPx() } / pxPerMs
    // What blocks snap to, in Reel time: cuts, the start and end of what was said, ride moments.
    val snapTargets = remember(plan, s.rideTraces) {
        val st = TimelineEdits.starts(plan)
        buildList {
            addAll(st); add(plan.totalMs)
            plan.segments.forEachIndexed { i, sg ->
                val cs = sg as? ClipSegment ?: return@forEachIndexed
                if (cs.tail || cs.still != null) return@forEachIndexed
                val f = Speed.outPerSource(cs.speed, cs.steps)
                val range = cs.inMs..cs.inMs + cs.sourceMs
                fun at(c: Long) = st[i] + ((c - cs.inMs) * f).toLong()
                cs.bit.lines.forEach { l -> if (l.startMs in range) add(at(l.startMs)); if (l.endMs in range) add(at(l.endMs)) }
                s.rideTraces[cs.bit.momentId]?.marks?.forEach { m -> if (m.clipMs in range) add(at(m.clipMs)) }
            }
        }
    }
    /** A moving block: its start or its end pulled onto a target just ahead (6 dp), let go 2 dp past. */
    fun blockSnap(raw: Long, dur: Long, dir: Int): Pair<Long, Long>? {
        var best: Pair<Long, Long>? = null
        var bestD = Float.MAX_VALUE
        (snapTargets + pos).forEach { t ->
            listOf(t to t, (t - dur) to t).forEach { (start, at) ->
                val ahead = (start - raw).toFloat() * dir
                if (ahead <= pullMs && ahead >= -letGoMs && kotlin.math.abs(ahead) < bestD && start >= 0) { best = start to at; bestD = kotlin.math.abs(ahead) }
            }
        }
        return best
    }
    var trimSnap by remember { mutableStateOf<Long?>(null) }
    val snapHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    /** A clip edge being trimmed: pulled onto where talking starts or stops, or a ride moment. */
    fun trimSnapped(p: StudioPlan, i: Int, ms: Long, start: Boolean, dir: Int, fast: Boolean): Long {
        val cs = p.segments.getOrNull(i) as? ClipSegment
        if (fast || dir == 0 || cs == null) { trimSnap = null; guide.value = null; return ms }
        val f = Speed.outPerSource(cs.speed, cs.steps)
        val air = 150L
        val clipTargets = cs.bit.lines.map { if (start) it.startMs - air else it.endMs + air } + (s.rideTraces[cs.bit.momentId]?.marks?.map { it.clipMs } ?: emptyList())
        val cands = clipTargets.map { c -> if (start) ((c - cs.inMs) * f).toLong() else ((c - cs.inMs - cs.sourceMs) * f).toLong() }
        val best = cands.filter { c -> val ahead = (c - ms).toFloat() * dir; ahead <= pullMs && ahead >= -letGoMs }.minByOrNull { kotlin.math.abs(it - ms) }
        if (best != null && best != trimSnap) snapHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        trimSnap = best
        return best ?: ms
    }
    val scroll = rememberScrollState()
    val rowScroll = rememberScrollState()
    var timelineDp by androidx.compose.runtime.saveable.rememberSaveable { mutableFloatStateOf(TIMELINE_DP) }
    val current by rememberUpdatedState(plan)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // A track's eye (hide all on it) or speaker (mute it), on its row's left edge.
    fun eye(off: Boolean, set: (Boolean) -> Unit) = RowToggle(off, sound = false) { set(!off) }
    fun speaker(k: TrackKind) = RowToggle(k in plan.mix.muted, sound = true) { vm.change(if (k in plan.mix.muted) "Unmute" else "Mute") { TrackEdits.mute(it, k) } }
    fun tick() = haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)

    /** Cutout: a clip's file and the stretch its masks cover. */
    fun cutSource(i: Int): Triple<android.net.Uri, Long, Long>? {
        val cs = (s.timeline?.segments?.getOrNull(i) as? ClipSegment)?.takeIf { CutoutMasks.fits(it) } ?: return null
        val uri = files[cs.bit.momentId] ?: cs.bit.source?.let(android.net.Uri::parse) ?: return null
        val (a, b) = CutoutMasks.range(cs)
        return Triple(uri, a, b)
    }

    /** Cutout: the clip's masks, from the cache (null until they're made). */
    fun cutMasks(i: Int): MaskTrack? = cutSource(i)?.let { (u, a, b) -> CutoutMasks.cached(context, u, a, b) }

    /** Cutout: find the rider on clip [i] (Auto), then [then]. */
    fun findRider(i: Int, then: (MaskTrack) -> Unit = {}) {
        val (u, a, b) = cutSource(i) ?: run { cutWork[i] = CutoutWork(false, note = "This clip can't be cut out (a freeze frame or played backwards)."); return }
        if (cutWork[i]?.working == true) return
        cutWork[i] = CutoutWork(true, 0f)
        scope.launch {
            val t = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                CutoutMasks.make(context, u, a, b) { p -> scope.launch { cutWork[i] = CutoutWork(true, p) } }
            }
            maskVersion++
            cutWork[i] = when {
                t == null -> CutoutWork(false, note = "Couldn't read this clip. Try again.")
                t.cover() < 0.02f -> CutoutWork(false, note = "Couldn't find anyone here: try Custom.")
                else -> CutoutWork(false, note = "Found the rider.")
            }
            t?.let(then)
        }
    }

    /** Cutout: follow [box] through clip [i] (Custom). */
    fun followBox(i: Int, box: CutBox) {
        findRider(i) { _ ->
            val (u, a, b) = cutSource(i) ?: return@findRider
            cutWork[i] = CutoutWork(true, 0f)
            scope.launch {
                val track = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    CutoutMasks.follow(context, u, a, b, box) { p -> scope.launch { cutWork[i] = CutoutWork(true, p) } }
                }
                cutWork[i] = if (track.isEmpty()) CutoutWork(false, note = "Couldn't follow it. Try a bigger box.") else CutoutWork(false, note = "Following it through the clip.")
                if (track.isNotEmpty()) vm.change("Follow the box") { p ->
                    p.copy(segments = p.segments.mapIndexed { k, sg -> if (k == i && sg is ClipSegment) sg.copy(cutout = sg.cutout?.copy(track = track)) else sg })
                }
            }
        }
    }

    DisposableEffect(Unit) {
        val l = object : Player.Listener { override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying } }
        preview.player.addListener(l)
        onDispose { preview.player.removeListener(l); preview.release() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { active.pause() }
    // A change (not mid-drag): play the new edit from where the playhead is.
    LaunchedEffect(s.timelineVersion) { preview.load(current, files, pos) }
    // The sound tracks besides the clips' own, mixed in the background once edits settle (the last mix plays meanwhile).
    LaunchedEffect(s.timelineVersion, s.takes, s.musicUri) {
        delay(600)
        preview.setSound(vm.previewSound(current))
    }
    // Playing: the timeline follows the video.
    LaunchedEffect(playing, map) {
        while (playing) {
            pos = preview.positionMs().coerceIn(0, current.totalMs)
            preview.syncSound()
            vm.playheadMs = pos
            scroll.scrollTo(map.x(pos).roundToInt())
            delay(33)
        }
    }
    // Scrolling the timeline by hand scrubs the video.
    val dragged by scroll.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(map) {
        scroll.scrollTo(map.x(pos).roundToInt())
        var lastSeek = 0L
        snapshotFlow { scroll.value }.collectLatest { v ->
            if (!active.isPlaying) {
                pos = map.ms(v.toFloat()).coerceIn(0, current.totalMs)
                vm.playheadMs = pos
                // The time moves at once; the video jumps at most every 60 ms, and to where the
                // finger stops (a jump on every pixel makes scrubbing heavy).
                val wait = 60 - (android.os.SystemClock.uptimeMillis() - lastSeek)
                if (wait > 0) delay(wait)
                lastSeek = android.os.SystemClock.uptimeMillis()
                preview.seek(pos)
            }
        }
    }
    // Let go near a cut or a marker: the playhead snaps to it.
    LaunchedEffect(dragged) {
        if (dragged) {
            active.pause()
        } else {
            delay(250)
            val snap = (TimelineEdits.snap(current, pos) ?: current.markers.map { it.atMs }.minByOrNull { abs(it - pos) }?.takeIf { abs(it - pos) <= 150 })
            if (snap != null && snap != pos && !scroll.isScrollInProgress) { tick(); scroll.animateScrollTo(map.x(snap).roundToInt()) }
        }
    }
    // A transition just picked (or its mark tapped): play across the cut, three times.
    LaunchedEffect(loopAt, s.timelineVersion) {
        val at = loopAt ?: return@LaunchedEffect
        delay(350) // the new edit loads first
        repeat(3) {
            val t = (at - 1_200).coerceAtLeast(0)
            pos = t
            preview.seek(t)
            scroll.scrollTo(map.x(t).roundToInt())
            active.play()
            delay(2_400)
        }
        active.pause()
        loopAt = null
    }
    LaunchedEffect(dragged) { if (dragged) loopAt = null }
    // A clip panel open: remember where to go back to on ✕, and play the clip round and round so
    // each change is seen (and heard) at once.
    val panelClip = (s.pick as? TimelinePick.Clip)?.index?.takeIf { clipTab != ClipTab.EDIT }
    LaunchedEffect(panelClip, clipTab) {
        panelFrom = panelClip?.let { k -> s.steps.size to (s.timeline?.segments?.getOrNull(k)?.durMs ?: 0L) }
    }
    LaunchedEffect(panelClip, clipTab, s.timelineVersion) {
        val k = panelClip ?: return@LaunchedEffect
        if (clipTab == ClipTab.FRAME) return@LaunchedEffect
        delay(300)
        while (true) {
            val plan0 = s.timeline ?: break
            val from = plan0.startOf(k)
            val len = plan0.segments.getOrNull(k)?.durMs ?: break
            pos = from
            preview.seek(from)
            active.play()
            delay(len.coerceIn(500, 20_000))
        }
    }
    LaunchedEffect(flash) { if (flash != null) { delay(1_300); flash = null } }
    // A different selection closes the transition picker.
    LaunchedEffect(s.pick) { if (s.pick != null) { cutAt = null; voiceOn = false; filterOpen = false }; clipTab = pendingTab ?: ClipTab.EDIT; pendingTab = null }
    // A take stops at the end of the Reel.
    // (Watched without reading the playhead here, so the whole editor isn't redrawn 30 times a second.)
    LaunchedEffect(s.recordingAt) {
        if (s.recordingAt == null) return@LaunchedEffect
        snapshotFlow { pos }.collect { p -> if (p >= current.totalMs - 60) { vm.stopTake(); active.pause(); preview.setLevel(1f) } }
    }
    // Two fingers tap: undo; three: redo. A short banner says what went.
    fun undoBanner(label: String?, redo: Boolean) { label?.let { tick(); flash = (if (redo) "Redo · " else "Undo · ") + it } }
    BackHandler { if (s.canUndo) discard = true else vm.closeEdit() }
    BackHandler(enabled = viewP.targetValue < 1f) { goView(true) }
    BackHandler(enabled = cutAt != null || s.pick != null) { if (cutAt != null) { cutAt = null; loopAt = null } else vm.pick(null) }

    fun seekTo(ms: Long) {
        active.pause()
        val t = ms.coerceIn(0, current.totalMs)
        pos = t
        vm.playheadMs = t
        preview.seek(t)
    }

    fun close() { if (s.canUndo) discard = true else vm.closeEdit() }

    // Swipe across the video: the next or previous style goes on the edit, its name pops up.
    fun nextStyle(step: Int) {
        val list = styles.sortedByDescending { it.favourite }
        if (list.isEmpty()) { flash = "No styles yet"; return }
        styleAt = Math.floorMod(styleAt + step, list.size)
        val st = list[styleAt]
        vm.styleOnTimeline(st)
        tick()
        // A style never adds graphics; one that suggests some (Speedtrap: the dash and the redline light) asks below the video.
        flash = "‹  ${st.name}  ›"
    }

    Box(modifier.fingerTaps { fingers -> if (fingers == 2) undoBanner(vm.undo(), false) else if (fingers == 3) undoBanner(vm.redo(), true) }) {
    Column(Modifier.fillMaxSize().imePadding()) {
        // A half card is open: the top bar steps aside so the video moves up into its place.
        val cardOpen = card != null || overlaysTab != null || captionsOpen || adjustOpen != null || soundCard != null || cutoutTab != null
        val clipStarts = remember(plan) { TimelineEdits.starts(plan) }
        val cardScrub = CardScrub(playing, { if (playing) active.pause() else active.play() }, { pos }, plan.totalMs, clipStarts, ::seekTo)
        // ---- top bar: close, Studio's suggestions, more, Post
        val cuts = remember(plan) { EditSuggestions.cuts(plan) }.filter { it.key !in keptCuts }
        if (!cardOpen && viewP.value > 0f) Row(Modifier.shareOfHeight { viewP.value }.graphicsLayer { alpha = ((viewP.value - 0.3f) / 0.7f).coerceIn(0f, 1f) }.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIcon(Icons.Rounded.Close, "Close the editor") { close() }
            Spacer(Modifier.weight(1f))
            if (cuts.isNotEmpty()) {
                Row(
                    Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(RtColors.PrimaryContainer)
                        .clickable(role = Role.Button, onClickLabel = "Studio's suggestions") { active.pause(); cutsOpen = true }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(16.dp))
                    Text(if (cuts.size == 1) "1 suggestion" else "${cuts.size} suggestions", style = RtType.button, color = RtColors.Primary)
                }
            }
            Spacer(Modifier.weight(1f))
            RoundIcon(Icons.Rounded.Search, "Find a tool") { goView(true); asking = false; filterOpen = false; cutAt = null; voiceOn = false; vm.pick(null); finding = true }
            Box {
                RoundIcon(Icons.Rounded.MoreHoriz, "More") { moreOpen = true }
                androidx.compose.material3.DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Quality · ${s.quality.label}") }, onClick = { moreOpen = false; qualityOpen = true })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("History") }, enabled = s.steps.isNotEmpty(), onClick = { moreOpen = false; historyOpen = true })
                    androidx.compose.material3.DropdownMenuItem(text = { Text(if (safe) "Hide safe zones" else "Show safe zones") }, onClick = { moreOpen = false; safe = !safe })
                }
            }
            Text(
                "Save", style = RtType.button, color = RtColors.OnPrimary,
                modifier = Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(RtColors.Primary)
                    .clickable(role = Role.Button, onClickLabel = "Save and go back") { active.pause(); vm.saveEdit() }.padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }

        // ---- preview: tap plays, swipe sideways for another style, hold to see it before, up and down change view
        val swipesOk = rememberUpdatedState(s.pick == null && !cardOpen)
        val viewTravelPx = with(density) { 240.dp.toPx() }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            BoxWithConstraints(
                Modifier.fillMaxHeight().aspectRatio(9f / 16f).clip(RoundedCornerShape((16f * viewP.value).dp)).background(Color.Black)
                    .videoGestures(
                        keys = arrayOf(active, s.video, s.canUndo),
                        swipes = { swipesOk.value },
                        onTap = { yf ->
                            // Tap the words on the video to fix them; anywhere else plays or pauses.
                            val starts = TimelineEdits.starts(plan)
                            val k = plan.segments.indices.lastOrNull { starts[it] <= pos }
                            val cs = k?.let { plan.segments[it] as? ClipSegment }?.takeIf { !it.tail }
                            val line = cs?.lines?.indexOfFirst { (pos - starts[k]) in it.startMs..it.endMs } ?: -1
                            val capY = plan.captionLook.y ?: Tok.CAPTION_Y
                            if (s.options.captions && k != null && line >= 0 && kotlin.math.abs(yf - capY) < 0.12f) {
                                active.pause()
                                vm.pick(TimelinePick.Caption(k, line))
                                captionTab = CaptionTab.WORDS; captionLine = k to line; captionsOpen = true
                            } else if (active.isPlaying) active.pause() else active.play()
                        },
                        onHold = { on ->
                            if (s.video == null) { if (on) flash = "Nothing made yet to compare" } else { if (on) active.pause(); holding = on }
                        },
                        onStyle = { step -> nextStyle(step) },
                        // Up and down follow the finger between the two views (full at 240 dp of travel).
                        onView = { dy ->
                            if (viewFrom == null) viewFrom = viewP.targetValue
                            viewScope.launch { viewP.snapTo((viewP.value + dy / viewTravelPx).coerceIn(0f, 1f)) }
                        },
                        onViewEnd = { v ->
                            val from = viewFrom ?: viewP.targetValue
                            viewFrom = null
                            val fast = v / density.density
                            goView(if (from >= 1f) !(1f - viewP.value > 0.35f || fast > 1_000f) else (viewP.value > 0.35f || fast < -1_000f))
                        },
                    ),
            ) {
                val boxW = maxWidth
                val boxH = maxHeight
                // The clip under the playhead changes only at cuts, so the editor redraws then and not on
                // every frame; what moves within a clip (camera, graphics, layers) reads the playhead
                // where it's drawn.
                val ti by remember(plan) { derivedStateOf { TimelineEdits.at(plan, pos).first } }
                val cs = (plan.segments.getOrNull(ti) as? ClipSegment)?.takeIf { !it.tail }
                val unit = with(density) { boxW.toPx() } / art.w
                val lookPaint = remember(plan.vibe, cs?.color, s.options.filter, s.options.filterAmount) {
                    android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(Looks.matrix(plan.vibe, cs?.color, s.options.filter, s.options.filterAmount)) }
                }
                // The picture: the style's camera (with the transitions' moves) and the clip's own crop,
                // turn and flip, never zoomed less than the made video's fill; the look as one colour
                // matrix (Red only as a shader where the phone can).
                val cutShader = remember { PreviewEffects.cutShader() }
                // The camera on the picture (scale x, scale y, move x, move y, turn), as the made video has it.
                fun camXf(w: Float, h: Float): FloatArray {
                    val (fi, fl) = TimelineEdits.at(plan, pos)
                    val fseg = plan.segments.getOrNull(fi) as? ClipSegment
                    val fcs = fseg?.takeIf { !it.tail }
                    val cam = fseg?.let { seg ->
                        val c0 = art.camera(Cuts.frameAt(plan, fi, fl, seg.durMs))
                        if (fcs == null || fcs.frame.isEmpty() && fcs.box == null) c0 else ClipTools.frameAt(fcs, fl).let { f ->
                            val free = ClipTools.free(fcs)
                            val room = ClipTools.room(f.zoom, free)
                            val k0 = if (free) maxOf(c0.k, art.fill(c0)) * f.zoom else c0.k * f.zoom
                            c0.copy(k = k0, x = c0.x - f.x * art.w * room, y = c0.y - f.y * art.h * room, free = free)
                        }
                    }
                    val turned = fcs != null && (fcs.rotation == 90 || fcs.rotation == 270)
                    val k = (cam?.let { if (it.free) it.k else maxOf(it.k, art.fill(it)) } ?: 1f) * crop.z * (if (turned) maxOf(h / w, w / h) else 1f)
                    return floatArrayOf(k * (if (fcs?.flip == true) -1f else 1f), k, (cam?.x ?: 0f) * unit + crop.x, (cam?.y ?: 0f) * unit + crop.y, (cam?.deg ?: 0f) + crop.r + (fcs?.rotation ?: 0))
                }
                // Cutout: the clip's mask at the playhead (a picture), and its look.
                val cutNow by remember(plan, maskVersion) {
                    derivedStateOf(structuralEqualityPolicy()) {
                        val (ci, cl) = TimelineEdits.at(plan, pos)
                        val c = (plan.segments.getOrNull(ci) as? ClipSegment)?.takeIf { it.cutout != null && CutoutMasks.fits(it) }
                        val t = c?.let { cutMasks(ci) }
                        if (c == null || t == null) null else CutoutMasks.frame(c.cutout!!, t, c.inMs + cl * c.sourceMs / c.durMs.coerceAtLeast(1), t.w, t.h, 0, false)?.let { f -> Triple(c.cutout, f.bytes, f.w to f.h) }
                    }
                }
                val cutBitmap = remember(cutNow?.second) { cutNow?.let { (_, b, wh) -> CutoutPreview.bitmap(wh.first, wh.second, b) } }
                val cutoutShader = remember { CutoutPreview.shader() }
                // Split, Blur and Luma fade change the picture: on a layer of their own, round the camera.
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val (ci, cl) = TimelineEdits.at(plan, pos)
                        val cseg = plan.segments.getOrNull(ci) as? ClipSegment
                        val cut = cseg?.let { PictureCuts.at(Cuts.frameAt(plan, ci, cl, it.durMs)) }
                        val fx = cut?.let { PreviewEffects.cut(it, size.width, size.height, cutShader) }
                        renderEffect = if (android.os.Build.VERSION.SDK_INT >= 31) fx?.asComposeRenderEffect() else null
                        alpha = if (cut != null && fx == null) 1f - cut.cov * cut.cov * (3 - 2 * cut.cov) else 1f
                        clip = true
                    },
                ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val x = camXf(size.width, size.height)
                        scaleX = x[0]; scaleY = x[1]
                        translationX = x[2]
                        translationY = x[3]
                        rotationZ = x[4]
                    },
                ) {
                    val redOnly = if (RideFilters.keepsRed(s.options.filter)) s.options.filterAmount else 0f
                    val redSet = remember { floatArrayOf(-1f) }
                    // Adjust on the picture (the same shader as the made video, Android 13+): changes only at block edges and cuts.
                    val adjShader = remember { AdjustPreview.shader() }
                    val adjNow by remember(plan) { derivedStateOf(structuralEqualityPolicy()) { plan.shown().let { sp -> Adjusts.at(sp, TimelineEdits.at(sp, pos).first, pos) } } }
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        renderEffect = if (android.os.Build.VERSION.SDK_INT >= 33) AdjustPreview.effect(adjNow, size.width, size.height, adjShader)?.asComposeRenderEffect() else null
                    }) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        renderEffect = if (android.os.Build.VERSION.SDK_INT >= 33) CutoutPreview.effect(cutNow?.first, cutBitmap, size.width, size.height, cutoutShader)?.asComposeRenderEffect() else null
                    }) {
                    AndroidView(
                        factory = { ctx ->
                            (android.view.LayoutInflater.from(ctx).inflate(com.ridetrack.app.R.layout.moment_popup_player, null) as PlayerView).also { v -> v.player = active }
                        },
                        update = { v ->
                            if (v.player !== active) v.player = active
                            (v.videoSurfaceView as? android.view.TextureView)?.let { tv ->
                                tv.setLayerPaint(lookPaint)
                                // Only when it changes: a new shader every update is slow.
                                if (redSet[0] != redOnly) {
                                    redSet[0] = redOnly
                                    PreviewEffects.redOnly(tv, redOnly)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    // A freeze frame, where one plays.
                    preview.still?.let { b ->
                        androidx.compose.foundation.Image(
                            b.asImageBitmap(), contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(Looks.matrix(plan.vibe, cs?.color, s.options.filter, s.options.filterAmount))),
                        )
                    }
                    }
                    }
                }
                }
                // The crop frame of the clip showing: dark outside it (as in the made video).
                val boxNow by remember(plan) { derivedStateOf { (plan.segments.getOrNull(TimelineEdits.at(plan, pos).first) as? ClipSegment)?.takeIf { !it.tail }?.box } }
                (cropBox ?: boxNow)?.let { b ->
                    val ink = Color(Tok.INK)
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val l = b.left * size.width; val r = b.right * size.width; val t = b.top * size.height; val bt = b.bottom * size.height
                        drawRect(ink, Offset.Zero, androidx.compose.ui.geometry.Size(size.width, t))
                        drawRect(ink, Offset(0f, bt), androidx.compose.ui.geometry.Size(size.width, size.height - bt))
                        drawRect(ink, Offset(0f, t), androidx.compose.ui.geometry.Size(l, bt - t))
                        drawRect(ink, Offset(r, t), androidx.compose.ui.geometry.Size(size.width - r, bt - t))
                    }
                }
                // The graphics: drawn by the same code as the made video (hidden text and stickers left out).
                val shown = remember(plan) { plan.shown() }
                val overlayIn = remember(shown, s.options, s.title, s.hookLine, s.label, s.takes) { vm.overlayInput(shown) }
                if (overlayIn != null) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val (oi, ol) = TimelineEdits.at(shown, pos)
                        val seg = shown.segments.getOrNull(oi) ?: return@Canvas
                        val live = (seg as? ClipSegment)?.let { ReelOverlay.liveAt(overlayIn, it, ol, seg.durMs) } ?: ReelOverlay.Live(-1, "", null)
                        drawIntoCanvas { c ->
                            val nc = c.nativeCanvas
                            nc.save()
                            nc.scale(size.width / art.w, size.height / art.h)
                            ReelOverlay.draw(nc, art, shown, oi, ol, seg.durMs, overlayIn, live, ReelOverlay.voiceLines(overlayIn, shown, oi, seg.durMs), skipBehind = cutBitmap != null)
                            nc.restore()
                            // Text behind the rider: drawn, then the rider (the mask, where the camera puts it) cut out of it.
                            val mb = cutBitmap
                            if (mb != null && shown.texts.any { it.behind }) {
                                val g = nc.saveLayer(null, null)
                                nc.save()
                                nc.scale(size.width / art.w, size.height / art.h)
                                ReelOverlay.drawBehind(nc, art, shown, shown.startOf(oi) + ol)
                                nc.restore()
                                val x = camXf(size.width, size.height)
                                val m = CutoutPreview.fill(mb.width, mb.height, size.width, size.height)
                                m.postTranslate(-size.width / 2, -size.height / 2)
                                m.postScale(x[0], x[1])
                                m.postRotate(x[4])
                                m.postTranslate(size.width / 2 + x[2], size.height / 2 + x[3])
                                nc.drawBitmap(mb, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) })
                                nc.restoreToCount(g)
                            }
                        }
                    }
                }
                // Layers where they'll be, the newest on top. The top few play their video; more
                // than that show a still, so the preview stays smooth.
                val showing by remember(plan) { derivedStateOf(structuralEqualityPolicy()) { plan.layers.filter { !it.hidden && pos in it.startMs until it.endMs } } }
                showing.forEachIndexed { n, l ->
                    androidx.compose.runtime.key(l.id) {
                        LayerPreview(
                            vm, s, l, { pos }, active, files[l.bit.momentId] ?: l.bit.source?.let(android.net.Uri::parse), boxW.value, boxH.value,
                            selected = (s.pick as? TimelinePick.Layer)?.id == l.id,
                            play = n >= showing.size - MAX_LAYER_VIDEOS,
                        )
                    }
                }
                val fontPx = maxWidth.value * 0.075f
                val font = VibeFonts[plan.vibe]
                val style = TextStyle(fontFamily = font, fontSize = fontPx.sp, color = Color.White, textAlign = TextAlign.Center)
                // The caption being said: tap it to fix a word, drag it up or down to move every
                // caption. Its spot is where it's really drawn (measured by drawing it off-screen).
                val captionNow by remember(plan, s.options.captions) {
                    derivedStateOf(structuralEqualityPolicy()) {
                        if (!s.options.captions) return@derivedStateOf null
                        val (si, local) = TimelineEdits.at(plan, pos)
                        val cseg = (plan.segments.getOrNull(si) as? ClipSegment)?.takeIf { !it.tail } ?: return@derivedStateOf null
                        val j = cseg.lines.indexOfLast { local >= it.startMs - Tok.LEAD }
                        if (j >= 0 && local <= cseg.lines[j].endMs + 300) si to j else null
                    }
                }
                captionNow?.let { (si, j) ->
                    val cseg = plan.segments[si] as ClipSegment
                    var moving by remember { mutableStateOf(false) }
                    // Kept still while it's dragged, so the finger's moves read true.
                    val bounds = remember(si, j, cseg.lines, plan.vibe, if (moving) null else plan.captionLook) {
                        val pic = android.graphics.Picture()
                        val line = cseg.lines[j]
                        art.caption(pic.beginRecording(art.w, art.h), plan.vibe, cseg.lines, ((line.startMs + line.endMs) / 2).toFloat(), plan.captionLook).also { pic.endRecording() }
                    }
                    if (bounds != null) {
                        val hPx = with(density) { boxH.toPx() }
                        Box(
                            Modifier.offset(x = boxW * (bounds.left / art.w), y = boxH * (bounds.top / art.h))
                                .size(width = boxW * (bounds.width() / art.w), height = boxH * (bounds.height() / art.h))
                                .then(if (moving) Modifier.border(1.5.dp, RtColors.Primary, RoundedCornerShape(6.dp)) else Modifier)
                                .clickable(role = Role.Button, onClickLabel = "Fix this caption") { active.pause(); captionTab = CaptionTab.WORDS; captionLine = si to j; captionsOpen = true }
                                .pointerInput(si, j) {
                                    var total = 0f
                                    detectVerticalDragGestures(
                                        onDragStart = { total = 0f; moving = true; active.pause() },
                                        onDragEnd = { moving = false; vm.endDrag("Captions height") },
                                        onDragCancel = { moving = false; vm.endDrag("Captions height") },
                                    ) { ch, dy ->
                                        ch.consume()
                                        total += dy
                                        vm.drag { p -> TextTools.captionLook(p) { l -> l.copy(y = ((l.y ?: Tok.CAPTION_Y) + total / hPx).coerceIn(0.1f, 0.9f)) } }
                                    }
                                },
                        )
                    }
                }
                // Text and stickers: drag anywhere, pinch to size and turn (the selected one). They're
                // drawn with the video's graphics (above): here only their spot listens, and the
                // selected one's frame shows, to move it.
                val textsHere by remember(plan) { derivedStateOf(structuralEqualityPolicy()) { plan.texts.filter { !it.hidden && pos in it.startMs until it.endMs } } }
                textsHere.forEach { t ->
                    val selected = (s.pick as? TimelinePick.Text)?.id == t.id
                    Placed(
                        t.x, t.y, t.size, t.rotation, selected,
                        onSelect = { vm.pick(TimelinePick.Text(t.id)) },
                        onDone = { dx, dy, z, r -> vm.change("Move text") { p -> TextTools.rotate(TextTools.scale(TextTools.place(p, t.id, t.x + dx, t.y + dy), t.id, z), t.id, r) } },
                    ) {
                        val look = when (t.look) {
                            TextLook.HAND -> style.copy(fontFamily = VibeFonts[Vibe.CHILL])
                            TextLook.OUTLINE -> style.copy(fontFamily = VibeFonts[Vibe.HYPE])
                            TextLook.PLAIN, TextLook.BOX -> style.copy(fontFamily = VibeFonts[Vibe.VLOG])
                            TextLook.STYLE -> style
                        }.let { st -> fontFamilyOf(t.font)?.let { st.copy(fontFamily = it) } ?: st }
                            .let { st -> if (t.look == TextLook.BOX) st.copy(color = Color.Black, shadow = null) else t.color?.let { st.copy(color = Color(it)) } ?: st }
                        Text(
                            t.text,
                            style = look.copy(color = Color.Transparent, shadow = null),
                            modifier = Modifier
                                .then(if (selected) Modifier.border(1.dp, RtColors.Primary, RoundedCornerShape(4.dp)) else Modifier)
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                }
                val stickersHere by remember(plan) { derivedStateOf(structuralEqualityPolicy()) { plan.stickers.filter { !it.hidden && pos in it.startMs until it.endMs && (it.kind != StickerKind.CARD || (s.pick as? TimelinePick.Sticker)?.id == it.id) } } }
                stickersHere.forEach { st ->
                    val selected = (s.pick as? TimelinePick.Sticker)?.id == st.id
                    Placed(
                        st.x, st.y, st.size, st.rotation, selected,
                        onSelect = { vm.pick(TimelinePick.Sticker(st.id)) },
                        onDone = { dx, dy, z, r -> vm.change("Move sticker") { p -> TextTools.rotateSticker(TextTools.scaleSticker(TextTools.placeSticker(p, st.id, st.x + dx, st.y + dy), st.id, z), st.id, r) } },
                    ) {
                        StickerPreview(st, hidden = true, selected = selected, unit = boxW.value / 540f)
                    }
                }
                if (safe) SafeZones()
                val clipSel = (s.pick as? TimelinePick.Clip)?.let { p -> (plan.segments.getOrNull(p.index) as? ClipSegment)?.takeIf { !it.tail }?.let { p.index to it } }
                // The selected clip's speed and volume, on the video's left edge.
                if (clipSel != null && clipTab == ClipTab.EDIT && cutAt == null) {
                    val (ci, cs) = clipSel
                    Row(Modifier.align(Alignment.CenterStart).padding(start = 8.dp).fillMaxHeight(0.45f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (cs.still == null) {
                            EdgeSlider(speedToSlider(cs.speed), speedLabel(cs.speed), Modifier.fillMaxHeight(), onChange = { f -> vm.drag { ClipTools.speed(it, ci, sliderToSpeed(f)) } }, onEnd = { vm.endDrag("Speed") })
                        }
                        EdgeSlider(
                            cs.volume / 1.5f,
                            "Vol ${(cs.volume * 100).roundToInt()}%",
                            Modifier.fillMaxHeight(),
                            onChange = { f -> vm.drag { TimelineEdits.volume(it, ci, (f * 1.5f * 20).roundToInt() / 20f) } },
                            onEnd = { vm.endDrag("Sound") },
                        )
                    }
                }
                // Cropping: pinch, drag and twist the video itself.
                if (clipSel != null && clipTab == ClipTab.FRAME) {
                    val (ci, cs) = clipSel
                    val wPx = with(density) { boxW.toPx() }
                    val hPx = with(density) { boxH.toPx() }
                    Box(
                        Modifier.fillMaxSize().border(2.dp, RtColors.Primary, RoundedCornerShape(16.dp))
                            .pointerInput(ci) {
                                detectTransformGestures { _, pan, zoom, turn ->
                                    crop = crop.copy(z = (crop.z * zoom).coerceIn(0.5f, 4f), x = crop.x + pan.x, y = crop.y + pan.y, r = crop.r + turn)
                                }
                            }
                            .pointerInput(ci, cs) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val e = awaitPointerEvent()
                                    } while (e.changes.any { it.pressed })
                                    val c = crop
                                    crop = CropLive()
                                    if (c == CropLive()) return@awaitEachGesture
                                    val here = ClipTools.frameAt(cs, 0)
                                    // Pinch out past the picture's edge to make the video smaller (it sits on dark).
                                    val z = (here.zoom * c.z).coerceIn(ClipTools.MIN_ZOOM, 3f)
                                    val room = ClipTools.room(z, cs.box != null || z < 1f)
                                    val dx = if (room > 0f) -c.x / (wPx * room) else 0f
                                    val dy = if (room > 0f) -c.y / (hPx * room) else 0f
                                    val turns = Math.floorMod((c.r / 90f).roundToInt(), 4)
                                    vm.change("Crop") { p ->
                                        var q = ClipTools.reframe(p, ci, 0, dZoom = z - here.zoom, dx = dx, dy = dy, fixed = true)
                                        repeat(turns) { q = ClipTools.rotate(q, ci) }
                                        q
                                    }
                                }
                            },
                    )
                    // The frame: drag a corner to size it (its shape kept, unless Free); the opposite corner stays.
                    val shownBox = cropBox ?: cs.box ?: FrameBox(1f, 1f, aspect = null)
                    val handle = 28.dp
                    listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1).forEach { (cxSide, cySide) ->
                        val hx = (if (cxSide == 0) shownBox.left else shownBox.right) * wPx
                        val hy = (if (cySide == 0) shownBox.top else shownBox.bottom) * hPx
                        Box(
                            Modifier.offset { IntOffset((hx - handle.toPx() / 2).roundToInt(), (hy - handle.toPx() / 2).roundToInt()) }
                                .size(handle)
                                .pointerInput(ci, cxSide, cySide) {
                                    detectDragGestures(
                                        onDragStart = { cropBox = cs.box ?: FrameBox(1f, 1f, aspect = null) },
                                        onDragEnd = { cropBox?.let { b -> vm.change("Crop frame") { ClipTools.box(it, ci, b) } }; cropBox = null },
                                        onDragCancel = { cropBox = null },
                                    ) { ch, d ->
                                        ch.consume()
                                        val b = cropBox ?: return@detectDragGestures
                                        // The fixed corner, and the dragged one moved.
                                        val fx = if (cxSide == 0) b.right else b.left
                                        val fy = if (cySide == 0) b.bottom else b.top
                                        var mx = (if (cxSide == 0) b.left else b.right) + d.x / wPx
                                        var my = (if (cySide == 0) b.top else b.bottom) + d.y / hPx
                                        var w = kotlin.math.abs(mx - fx).coerceIn(0.15f, 1f)
                                        var h = kotlin.math.abs(my - fy).coerceIn(0.1f, 1f)
                                        b.aspect?.let { a -> h = (a.let { w * FrameBox.CANVAS / it }).coerceIn(0.1f, 1f); w = h * a / FrameBox.CANVAS }
                                        mx = if (cxSide == 0) fx - w else fx + w
                                        my = if (cySide == 0) fy - h else fy + h
                                        cropBox = FrameBox.clamp(b.copy(w = w, h = h, cx = (mx + fx) / 2, cy = (my + fy) / 2))
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(Color.White).border(1.5.dp, RtColors.Primary, RoundedCornerShape(3.dp)))
                        }
                    }
                    // The frame's outline.
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        drawRect(Color.White.copy(alpha = 0.9f), Offset(shownBox.left * size.width, shownBox.top * size.height), androidx.compose.ui.geometry.Size(shownBox.w * size.width, shownBox.h * size.height), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                    }
                }
                if (!playing) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.align(Alignment.Center).size(48.dp))
                }
                // The preview couldn't play after three tries: say so, tap to try again.
                preview.problem?.let { msg ->
                    Text(
                        msg,
                        style = RtType.caption,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.65f))
                            .clickable(role = Role.Button, onClickLabel = "Try again") { preview.retry() }.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                if (holding) s.video?.let { before ->
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        Player(android.net.Uri.fromFile(before), Modifier.align(Alignment.Center), height = boxH)
                        Pill("Before your changes", Modifier.align(Alignment.TopCenter).padding(top = 10.dp))
                    }
                }
                // The style's name (or a note) pops up after a swipe.
                var said by remember { mutableStateOf("") }
                LaunchedEffect(flash) { flash?.let { said = it } }
                androidx.compose.animation.AnimatedVisibility(
                    flash != null,
                    modifier = Modifier.align(Alignment.Center),
                    enter = androidx.compose.animation.scaleIn(initialScale = 0.8f) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut(),
                ) {
                    Text(said, style = RtType.bodyStrong, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 14.dp, vertical = 8.dp))
                }
                s.recordingAt?.let { RecordingPill({ pos }, it, Modifier.align(Alignment.TopCenter).padding(top = 10.dp)) }
                // What the style suggests putting on the video: never added until the rider taps it.
                var noThanks by remember { mutableStateOf<Vibe?>(null) }
                val suggestion = Overlays.of(plan, s.options).let { Overlays.suggestion(plan.vibe, it) }.takeIf { noThanks != plan.vibe }
                if (suggestion != null) Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.75f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        suggestion.label, style = RtType.bodyStrong, color = Color.White,
                        modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Add") { tick(); vm.setOverlays(suggestion.label.removeSuffix("?")) { suggestion.set } }.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                    )
                    Text("Add", style = RtType.bodyStrong, color = RtColors.Primary, modifier = Modifier.clickable(role = Role.Button) { tick(); vm.setOverlays(suggestion.label.removeSuffix("?")) { suggestion.set } }.padding(horizontal = 6.dp, vertical = 8.dp))
                    Text("✕", style = RtType.bodyStrong, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.clickable(role = Role.Button, onClickLabel = "No thanks") { noThanks = plan.vibe }.padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp))
                }
                if (cutAt != null && loopAt != null) {
                    val kind = (plan.segments.getOrNull(cutAt ?: 0) as? ClipSegment)?.transition?.kind ?: TransitionKind.STYLE
                    Pill("Looping the cut · ${kind.label}", Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
                }
            }
            if (viewP.value < 1f) {
                Box(Modifier.align(Alignment.TopStart).padding(8.dp).graphicsLayer { alpha = 1f - viewP.value }) {
                    Box(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))) { RoundIcon(Icons.Rounded.Close, "Close the editor") { close() } }
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).graphicsLayer { alpha = 1f - viewP.value }
                        .clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.45f))
                        .clickable(role = Role.Button, onClickLabel = "Edit") { goView(true) }.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Text("Edit", style = RtType.button, color = Color.White)
                }
            } else if (s.pick == null && !cardOpen) {
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(48.dp).clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Bigger video") { goView(false) },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Bigger video", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(24.dp)) }
            }
        }
        // ---- transport: play, the time, split, undo (hold: history) and redo
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallIcon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play") { if (playing) active.pause() else active.play() }
            TimeLabel({ pos }, plan.totalMs, Modifier.weight(1f))
            // Split, by the time: cuts the clip under the playhead.
            SmallIcon(Icons.Rounded.ContentCut, "Split at the playhead") { vm.change("Split") { TimelineEdits.split(it, pos) } }
            // Undo; hold it for the history.
            Box(
                Modifier.size(40.dp).clip(CircleShape).combinedClickable(
                    enabled = s.canUndo || s.steps.isNotEmpty(), role = Role.Button, onClickLabel = "Undo", onLongClickLabel = "History",
                    onLongClick = { if (s.steps.isNotEmpty()) { tick(); historyOpen = true } },
                ) { if (s.canUndo) undoBanner(vm.undo(), false) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = if (s.canUndo) RtColors.TextPrimary else RtColors.TextTertiary, modifier = Modifier.size(22.dp)) }
            SmallIcon(Icons.AutoMirrored.Rounded.Redo, "Redo", enabled = s.canRedo) { undoBanner(vm.redo(), true) }
        }
        // The big preview: the Reel's strip to scrub and Ask Studio; it grows as the edit view goes.
        if (viewP.value < 1f) Column(
            Modifier.shareOfHeight { 1f - viewP.value }.fillMaxWidth().padding(bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReelStrip({ pos }, plan.totalMs, clipStarts, ::seekTo, Modifier.fillMaxWidth().height(56.dp))
            Row(
                Modifier.graphicsLayer { alpha = (1f - viewP.value / 0.3f).coerceIn(0f, 1f) }
                    .fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(RtColors.Surface)
                    .border(1.dp, RtColors.Outline, RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClickLabel = "Change it") { vm.pick(null); goView(true); asking = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { Text("Ask Studio to change it…", style = RtType.body, color = RtColors.TextTertiary) }
        }

        if (viewP.value > 0f) Column(Modifier.shareOfHeight { viewP.value }.graphicsLayer { alpha = ((viewP.value - 0.2f) / 0.8f).coerceIn(0f, 1f) }) {
            // While asking Studio the timeline steps aside, so the video fills what's left above the keyboard.
            if (!asking && card == null && overlaysTab == null && !captionsOpen && adjustOpen == null && soundCard == null && cutoutTab == null) {
            // ---- the handle: drag it up for a taller timeline, down for a bigger video
            val maxTimeline = LocalConfiguration.current.screenHeightDp * 0.6f
            Box(
                Modifier.fillMaxWidth().height(18.dp)
                    .pointerInput(maxTimeline) {
                        detectVerticalDragGestures { ch, dy -> ch.consume(); timelineDp = (timelineDp - dy.toDp().value).coerceIn(TIMELINE_MIN_DP, maxTimeline) }
                    }
                    .semantics { contentDescription = "Drag to make the timeline taller or shorter" },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(RtColors.TextTertiary)) }
            // ---- timeline (pinch to zoom; scrolls up and down when its rows don't fit)
            Box(Modifier.fillMaxWidth().height(timelineDp.coerceAtMost(maxTimeline).dp).pinchToZoom { z -> zoom = (zoom * z).coerceIn(0.25f, 8f) }) {
                BoxWithConstraints(Modifier.fillMaxWidth().verticalScroll(rowScroll)) {
                    val half = maxWidth / 2
                    val starts = TimelineEdits.starts(plan)
                    fun w(ms: Long) = with(density) { (ms * pxPerMs).toDp() }
                    fun span(from: Long, to: Long) = with(density) { (map.xEnd(to) - map.x(from)).coerceAtLeast(0f).toDp() }
                    val many = (s.pick as? TimelinePick.Clips)?.indices
                    val halfPx0 = with(density) { half.roundToPx() }
                    SideEffect { halfPx = halfPx0 }
                    Row(Modifier.horizontalScroll(scroll)) {
                        Spacer(Modifier.width(half))
                        androidx.compose.runtime.CompositionLocalProvider(LocalRowLeft provides { scroll.value - halfPx0 }, LocalGuide provides guide) {
                        Column(Modifier.width(span(0, plan.totalMs) + 52.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            // The ruler: seconds, and frames ("3 f") once zoomed in far enough to step by frame.
                            val rulerInk = RtColors.TextTertiary
                            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                                val perSec = pxPerMs * 1000
                                val paint = android.graphics.Paint().apply { color = android.graphics.Color.argb(170, 255, 255, 255); textSize = 9.dp.toPx(); isAntiAlias = true }
                                val frames = perSec >= 360
                                val h = size.height
                                if (frames) {
                                    var f = 0L
                                    while (f * FRAME_MS <= plan.totalMs) {
                                        val ms = f * 1000 / 30
                                        val x = map.x(ms)
                                        val n = (f % 30).toInt()
                                        drawLine(rulerInk, Offset(x, h - if (n == 0) 7.dp.toPx() else 3.dp.toPx()), Offset(x, h), strokeWidth = 1f)
                                        if (n == 0) drawContext.canvas.nativeCanvas.drawText(com.ridetrack.app.ui.format.Format.clock(ms), x + 2, 9.dp.toPx(), paint)
                                        else if (n % 3 == 0 && perSec >= 600) drawContext.canvas.nativeCanvas.drawText("$n f", x + 2, 9.dp.toPx(), paint)
                                        f++
                                    }
                                } else {
                                    // Labels at least ~56 dp apart: 1, 2, 5, 10 or 30 s.
                                    val step = (listOf(1, 2, 5, 10, 30, 60).firstOrNull { it * perSec >= 56.dp.toPx() } ?: 60) * 1000L
                                    var t = 0L
                                    while (t <= plan.totalMs) {
                                        val x = map.x(t)
                                        drawLine(rulerInk, Offset(x, h - 7.dp.toPx()), Offset(x, h), strokeWidth = 1f)
                                        drawContext.canvas.nativeCanvas.drawText(com.ridetrack.app.ui.format.Format.clock(t), x + 2, 9.dp.toPx(), paint)
                                        val mid = map.x(t + step / 2)
                                        if (t + step / 2 <= plan.totalMs) drawLine(rulerInk, Offset(mid, h - 3.dp.toPx()), Offset(mid, h), strokeWidth = 1f)
                                        t += step
                                    }
                                }
                            }
                            // Markers, and the redline tags as red bars (tap one to remove it)
                            Box(Modifier.fillMaxWidth().height(10.dp)) {
                                plan.redlines.forEach { r ->
                                    Box(
                                        Modifier.offset { IntOffset(map.x(r.startMs).roundToInt(), 0) }.width(span(r.startMs, r.endMs)).height(10.dp)
                                            .clip(RoundedCornerShape(3.dp)).background(Color(Tok.RED).copy(alpha = 0.8f))
                                            .clickable(role = Role.Button, onClickLabel = "Remove redline") { vm.deleteRedline(r.id) },
                                    )
                                }
                                plan.markers.forEach { m ->
                                    val sel = (s.pick as? TimelinePick.Marker)?.id == m.id
                                    Box(
                                        Modifier.offset { IntOffset(map.x(m.atMs).roundToInt() - 5, 0) }.size(10.dp).clip(CircleShape)
                                            .background(if (sel) RtColors.Primary else Color(0xFFFFC83D))
                                            .clickable(role = Role.Button) { seekTo(m.atMs); vm.pick(if (sel) null else TimelinePick.Marker(m.id)) },
                                    )
                                }
                            }
                            // Speed and ride moments, above the clips: tap a moment to jump there. A selected
                            // clip shows them over its whole recording (faded where it isn't in the video).
                            if (s.rideTraces.isNotEmpty()) {
                                val selIdx = (s.pick as? TimelinePick.Clip)?.index
                                val segs = plan.segments.withIndex().filter { (_, sg) -> sg is ClipSegment && !sg.tail && sg.still == null }
                                val accent = RtColors.Primary
                                Rows(1, "Speed and ride moments", Icons.Rounded.Speed) {
                                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                                        val h = size.height
                                        segs.forEach { (i, sg) ->
                                            val cs = sg as ClipSegment
                                            val tr = s.rideTraces[cs.bit.momentId] ?: return@forEach
                                            val f = Speed.outPerSource(cs.speed, cs.steps)
                                            val whole = i == selIdx
                                            val from = if (whole) 0L else cs.inMs
                                            val to = if (whole) cs.bit.clipDurationMs else cs.inMs + cs.sourceMs
                                            var prev: androidx.compose.ui.geometry.Offset? = null
                                            tr.speed.forEach { (t, v) ->
                                                if (t < from || t > to) { prev = null; return@forEach }
                                                val pt = androidx.compose.ui.geometry.Offset(map.x(starts[i]) + ((t - cs.inMs) * f * pxPerMs).toFloat(), h - 3f - (v / 130f).coerceIn(0f, 1f) * (h - 8f))
                                                val inUse = t >= cs.inMs && t <= cs.inMs + cs.sourceMs
                                                prev?.let { drawLine(if (inUse) accent else Color.White.copy(alpha = 0.3f), it, pt, strokeWidth = 1.5.dp.toPx()) }
                                                prev = pt
                                            }
                                        }
                                    }
                                    segs.forEach { (i, sg) ->
                                        val cs = sg as ClipSegment
                                        val f = Speed.outPerSource(cs.speed, cs.steps)
                                        val whole = i == selIdx
                                        s.rideTraces[cs.bit.momentId]?.marks?.forEach { m ->
                                            val inUse = m.clipMs >= cs.inMs && m.clipMs <= cs.inMs + cs.sourceMs
                                            if (!inUse && !whole) return@forEach
                                            val x = map.x(starts[i]) + ((m.clipMs - cs.inMs) * f * pxPerMs).toFloat()
                                            val (glyph, col) = MARK_LOOK.getValue(m.kind)
                                            Box(
                                                Modifier.offset { IntOffset(x.roundToInt() - 9.dp.roundToPx(), 7.dp.roundToPx()) }.size(18.dp).zIndex(3f)
                                                    .graphicsLayer { alpha = if (inUse) 1f else 0.45f }
                                                    .clip(CircleShape).background(col)
                                                    .clickable(role = Role.Button, onClickLabel = "${m.label}: jump there") {
                                                        val reelT = starts[i] + ((m.clipMs - cs.inMs) * f).toLong()
                                                        if (inUse) { seekTo(reelT); scope.launch { scroll.animateScrollTo(map.x(reelT).roundToInt()) }; flash = m.label }
                                                        else { scope.launch { scroll.animateScrollTo(x.roundToInt()) }; flash = "${m.label} · not in the video yet: drag the edge to bring it in" }
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) { Text(glyph, color = Color.White, fontSize = 9.sp, lineHeight = 9.sp) }
                                        }
                                    }
                                }
                            }
                            // Clips, with a mark on each cut that plays a transition
                            Box(Modifier.fillMaxWidth().height(52.dp)) {
                            RowName("Video", Icons.Rounded.Movie)
                            Row(Modifier.height(52.dp)) {
                                plan.segments.forEachIndexed { i, seg ->
                                    val showsRest = (s.pick as? TimelinePick.Clip)?.index == i && seg is ClipSegment
                                    if (showsRest && map.leftPx > 0f) Unused(s.thumbs[(seg as ClipSegment).bit.momentId], map.leftPx, (seg.inMs * Speed.outPerSource(seg.speed, seg.steps)).toLong(), before = true)
                                    val selected = (s.pick as? TimelinePick.Clip)?.index == i || many?.contains(i) == true
                                    val isClip = seg is ClipSegment && !seg.tail
                                    val cut = cutAt
                                    val part by animateFloatAsState(if (cut == null) 0f else if (i < cut) -1f else 1f, tween(260), label = "part")
                                    val near = cut == null || i == cut || i == cut - 1
                                    Box(
                                        Modifier.width(w(seg.durMs)).fillMaxHeight()
                                            .graphicsLayer { translationX = part * 14.dp.toPx(); alpha = if (near) 1f else 0.45f }
                                            .padding(horizontal = 1.dp).clip(RoundedCornerShape(6.dp))
                                            .background(RtColors.SurfaceRaised)
                                            .then(if (selected) Modifier.border(2.dp, RtColors.Primary, RoundedCornerShape(6.dp)) else Modifier)
                                            .clickable(enabled = isClip, role = Role.Button) {
                                                when {
                                                    many != null -> vm.pick(TimelinePick.Clips(if (i in many) many - i else many + i).takeIf { it.indices.isNotEmpty() })
                                                    else -> vm.pick(if (selected) null else TimelinePick.Clip(i))
                                                }
                                            },
                                    ) {
                                        when {
                                            seg is ClipSegment && !seg.tail -> {
                                                Thumb(s.thumbs[seg.bit.momentId], Modifier.fillMaxSize())
                                                if (seg.volume == 0f) Text("Muted", style = RtType.caption, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(3.dp))
                                                // The story's sections on the strip: Hook, Peak, Ending… where each starts.
                                                val prevSection = (plan.segments.getOrNull(i - 1) as? ClipSegment)?.section
                                                if (seg.section >= 0 && seg.section != prevSection) {
                                                    s.script?.sections?.getOrNull(seg.section)?.kind?.label?.let { name ->
                                                        Text(name, style = RtType.caption, color = Color.White, maxLines = 1, modifier = Modifier.align(Alignment.TopStart).padding(2.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 4.dp))
                                                    }
                                                }
                                                // Studio's suggested jump cuts in this clip, in amber.
                                                cuts.filter { it.index == i }.forEach { c ->
                                                    Box(Modifier.align(Alignment.BottomStart).offset(x = w(c.fromMs)).width(w(c.toMs - c.fromMs).coerceAtLeast(3.dp)).height(5.dp).background(Color(0xFFFBBF24)))
                                                }
                                            }
                                            seg is ClipSegment -> Text("Loop", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.align(Alignment.Center))
                                            seg is TitleSegment -> Text("Title", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.align(Alignment.Center))
                                            else -> Text("Stats", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.align(Alignment.Center))
                                        }
                                        if ((s.pick as? TimelinePick.Clip)?.index == i) {
                                            // Red at the very start or end of the recording.
                                            val cs = seg as? ClipSegment
                                            val atStart = cs != null && cs.inMs <= 0
                                            val atEnd = cs != null && cs.inMs + cs.sourceMs >= cs.bit.clipDurationMs - 20
                                            TrimHandle(Modifier.align(Alignment.CenterStart), pxPerMs, { trimSnap = null; vm.endDrag() }, limit = atStart) { ms, dir, fast -> vm.drag { p -> TimelineEdits.trimStart(p, i, trimSnapped(p, i, ms, true, dir, fast)) } }
                                            TrimHandle(Modifier.align(Alignment.CenterEnd), pxPerMs, { trimSnap = null; vm.endDrag() }, limit = atEnd) { ms, dir, fast -> vm.drag { p -> TimelineEdits.trimEnd(p, i, trimSnapped(p, i, ms, false, dir, fast)) } }
                                        }
                                    }
                                    if (showsRest && map.rightPx > 0f) Unused(s.thumbs[(seg as ClipSegment).bit.momentId], map.rightPx, (map.rightPx / pxPerMs).toLong(), before = false)
                                }
                            }
                            Cuts.marks(plan).forEach { m ->
                                val half = with(density) { 11.dp.toPx() }.roundToInt()
                                val on = cutAt == m.segment
                                val k by animateFloatAsState(if (on) 1.5f else 1f, tween(220), label = "mark")
                                val a by animateFloatAsState(if (cutAt == null || on) 1f else 0f, tween(220), label = "markAlpha")
                                Box(
                                    Modifier.offset { IntOffset(map.x(m.atMs).roundToInt() - half, with(density) { 15.dp.toPx() }.roundToInt()) }
                                        .graphicsLayer { scaleX = k; scaleY = k; alpha = a }
                                        .size(22.dp).clip(RoundedCornerShape(6.dp))
                                        // A plain cut: a faint mark, still tappable to give it a transition.
                                        .background(if (on) RtColors.Primary else if (!m.plays) Color.Black.copy(alpha = 0.35f) else if (m.chosen) RtColors.Primary else Color.Black.copy(alpha = 0.65f))
                                        .border(1.5.dp, Color.White.copy(alpha = if (m.plays || on) 0.9f else 0.4f), RoundedCornerShape(6.dp))
                                        .clickable(role = Role.Button, onClickLabel = if (m.plays) "Transition: ${m.kind.label}" else "No transition: add one") {
                                            vm.pick(null); cutAt = m.segment; loopAt = m.atMs
                                        },
                                    contentAlignment = Alignment.Center,
                                ) { Text(TRANSITION_GLYPH[m.kind] ?: "⧓", style = RtType.caption, color = Color.White) }
                            }
                            // + after the last clip: add videos.
                            Box(
                                Modifier.offset { IntOffset(map.xEnd(plan.totalMs).roundToInt() + 8.dp.roundToPx(), 8.dp.roundToPx()) }
                                    .size(36.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.TextPrimary)
                                    .clickable(role = Role.Button, onClickLabel = "Add videos") { addOpen = true },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Add, contentDescription = null, tint = RtColors.Background, modifier = Modifier.size(22.dp)) }
                            }
                            // Layers: things that overlap go on rows of their own, the top row drawn over
                            // the ones below. Hold one and drag: sideways in time, up or down a row.
                            if (plan.layers.isNotEmpty()) {
                                val top = plan.layers.asReversed()
                                val rows = Lanes.pack(top.map { Lanes.Span(it.startMs, it.endMs) })
                                Rows(Lanes.count(rows), "Video on top", Icons.Rounded.Layers, eye(plan.layers.isNotEmpty() && plan.layers.all { it.hidden }) { h -> vm.change(if (h) "Hide videos on top" else "Show videos on top") { TrackEdits.hideAllLayers(it, h) } }) {
                                    top.forEachIndexed { n, l ->
                                        val selected = (s.pick as? TimelinePick.Layer)?.id == l.id
                                        androidx.compose.runtime.key(l.id) {
                                            TrackBlock(
                                                "▣ Layer" + if (l.keys.isNotEmpty()) " · moves" else "", l.startMs, l.durMs, rows[n], map, Color(0x5594E2B8), selected, l.hidden,
                                                onClick = { vm.pick(if (selected) null else TimelinePick.Layer(l.id)) },
                                            snap = { r, d, dir -> blockSnap(r, d, dir) },
                                        ) { ms, r -> vm.change("Move layer") { p -> TrackEdits.stackLayer(TrackEdits.shiftLayer(p, l.id, ms), l.id, r) } }
                                        }
                                    }
                                }
                            }
                            // Captions: ones said at the same time go on rows of their own. Hold one and drag to move it in time.
                            val caps = remember(plan.segments) {
                                plan.segments.flatMapIndexed { i, seg ->
                                    if (seg !is ClipSegment || seg.tail) emptyList()
                                    else seg.lines.mapIndexed { j, l -> Triple(i, j, Lanes.Span(starts[i] + l.startMs, starts[i] + minOf(l.endMs, seg.durMs).coerceAtLeast(l.startMs + 1))) }
                                }
                            }
                            val capRows = remember(caps) { Lanes.pack(caps.map { it.third }) }
                            Rows(Lanes.count(capRows), "Captions", Icons.Rounded.ClosedCaption, eye(!s.options.captions) { h -> vm.setOptions { o -> o.copy(captions = !h) } }) {
                                caps.forEachIndexed { n, (i, j, sp) ->
                                    val line = (plan.segments[i] as ClipSegment).lines[j]
                                    val selected = s.pick == TimelinePick.Caption(i, j)
                                    TrackBlock(
                                        line.text, sp.startMs, sp.endMs - sp.startMs, capRows[n], map, RtColors.Primary.copy(alpha = 0.25f), selected, hidden = !s.options.captions,
                                        onClick = { vm.pick(if (selected) null else TimelinePick.Caption(i, j)) },
                                    snap = { r, d, dir -> blockSnap(r, d, dir) },
                                ) { ms, _ -> vm.change("Caption time") { TimelineEdits.nudgeCaption(it, i, j, ms) }; vm.pick(null) }
                                }
                            }
                            // Text
                            run {
                                val top = plan.texts.asReversed()
                                val rows = Lanes.pack(top.map { Lanes.Span(it.startMs, it.endMs) })
                                Rows(Lanes.count(rows), "Text", Icons.Rounded.TextFields, eye(plan.texts.isNotEmpty() && plan.texts.all { it.hidden }) { h -> vm.change(if (h) "Hide text" else "Show text") { TrackEdits.hideAllTexts(it, h) } }) {
                                    top.forEachIndexed { n, t ->
                                        val selected = (s.pick as? TimelinePick.Text)?.id == t.id
                                        androidx.compose.runtime.key(t.id) {
                                            TrackBlock(
                                                "T  ${t.text}", t.startMs, t.endMs - t.startMs, rows[n], map, Color(0x55FFC83D), selected, t.hidden,
                                                onClick = { vm.pick(if (selected) null else TimelinePick.Text(t.id)) },
                                            snap = { r, d, dir -> blockSnap(r, d, dir) },
                                        ) { ms, r -> vm.change("Move text") { p -> TrackEdits.stackText(TimelineEdits.moveText(p, t.id, ms), t.id, r) } }
                                        }
                                    }
                                }
                            }
                            // Overlays: ride cards and callouts (and stickers from before)
                            if (plan.stickers.isNotEmpty()) {
                                val top = plan.stickers.asReversed()
                                val rows = Lanes.pack(top.map { Lanes.Span(it.startMs, it.endMs) })
                                Rows(Lanes.count(rows), "Overlays", Icons.Rounded.Layers, eye(plan.stickers.isNotEmpty() && plan.stickers.all { it.hidden }) { h -> vm.change(if (h) "Hide overlays" else "Show overlays") { TrackEdits.hideAllStickers(it, h) } }) {
                                    top.forEachIndexed { n, st ->
                                        val selected = (s.pick as? TimelinePick.Sticker)?.id == st.id
                                        androidx.compose.runtime.key(st.id) {
                                            TrackBlock(
                                                when (st.kind) { StickerKind.EMOJI -> st.text; StickerKind.CARD -> ShareOnReel.styleOf(st).label; else -> st.kind.label }, st.startMs, st.endMs - st.startMs, rows[n], map, Color(0x55F472B6), selected, st.hidden,
                                                onClick = { vm.pick(if (selected) null else TimelinePick.Sticker(st.id)) },
                                            snap = { r, d, dir -> blockSnap(r, d, dir) },
                                        ) { ms, r -> vm.change("Move overlay") { p -> TrackEdits.stackSticker(TextTools.shiftSticker(p, st.id, ms), st.id, r) } }
                                        }
                                    }
                                }
                            }
                            // Adjustment blocks
                            if (plan.adjusts.isNotEmpty()) {
                                val rows = Lanes.pack(plan.adjusts.map { Lanes.Span(it.startMs, it.endMs) })
                                Rows(Lanes.count(rows), "Adjust", Icons.Rounded.Tune, eye(plan.adjusts.all { it.hidden }) { h -> vm.change(if (h) "Hide adjustments" else "Show adjustments") { Adjusts.hideAll(it, h) } }) {
                                    plan.adjusts.forEachIndexed { n, ad ->
                                        val selected = (s.pick as? TimelinePick.Adjust)?.id == ad.id
                                        androidx.compose.runtime.key(ad.id) {
                                            TrackBlock(
                                                if (ad.whole) "Whole Reel" else ad.name.ifBlank { "Adjust" }, ad.startMs, ad.endMs - ad.startMs, rows[n], map, Color(0x5564B5F6), selected, ad.hidden,
                                                onClick = { vm.pick(if (selected) null else TimelinePick.Adjust(ad.id)) },
                                                snap = { r, d, dir -> blockSnap(r, d, dir) },
                                            ) { ms, _ -> vm.change("Move adjustment") { p -> Adjusts.shift(p, ad.id, ms) } }
                                        }
                                    }
                                }
                            }
                            // Your voice: each clip's own sound (its mic), on a row of its own
                            run {
                                val starts = TimelineEdits.starts(plan)
                                val voiced = plan.segments.withIndex().filter { (_, seg) -> seg is ClipSegment && !seg.tail && seg.volume > 0f }
                                if (voiced.isNotEmpty()) {
                                    val muted = plan.mix.gain(TrackKind.CLIPS) == 0f
                                    val label = (if (s.engineFiles.isNotEmpty()) "Voice" else "Clip sound") + if (muted) " · muted" else ""
                                    Rows(1, "Mic 1 · Voice", Icons.Rounded.Mic, speaker(TrackKind.CLIPS)) {
                                        LinePoints(plan.sound.lines[SoundLine.VOICE].orEmpty(), map, Color(0xFF7DD3FC)) { soundCard = "Voice & engine" }
                                        voiced.forEach { (i, seg) ->
                                            // A clip with words shows the words instead of the name (the row's icon names it).
                                            val name = if ((seg as ClipSegment).bit.lines.isNotEmpty()) (if (muted) "Muted" else "") else label
                                            TrackBlock(name, starts[i], seg.durMs, 0, map, Color(0x5538BDF8), false, onClick = { mixer = true })
                                        }
                                        // What was said, as faint text over the row (and over a selected clip's unused parts).
                                        val selIdx = (s.pick as? TimelinePick.Clip)?.index
                                        voiced.forEach { (i, seg) ->
                                            val cs = seg as ClipSegment
                                            val f = Speed.outPerSource(cs.speed, cs.steps)
                                            cs.bit.lines.forEach { l ->
                                                val inUse = l.endMs > cs.inMs && l.startMs < cs.inMs + cs.sourceMs
                                                if (!inUse && i != selIdx) return@forEach
                                                val x = map.x(starts[i]) + ((l.startMs - cs.inMs) * f * pxPerMs).toFloat()
                                                val wpx = ((l.endMs - l.startMs) * f * pxPerMs).toFloat().coerceAtLeast(8f)
                                                Text(
                                                    l.text, color = Color.White.copy(alpha = if (inUse) 0.95f else 0.5f), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.offset { IntOffset(x.roundToInt(), 9.dp.roundToPx()) }.width(with(density) { wpx.toDp() }).zIndex(2f)
                                                        .background(Color.Black.copy(alpha = if (inUse) 0.6f else 0.3f), RoundedCornerShape(3.dp)).padding(horizontal = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            // Sound: one line, folded; tap it for every sound track (hold one and drag to move it in time).
                            val soundNames = listOfNotNull(
                                "Voice",
                                "Engine".takeIf { plan.audio.any { it.kind == TrackKind.ENGINE } },
                                "Music".takeIf { s.musicUri != null || plan.audio.any { it.kind == TrackKind.MUSIC } },
                                "Voice-over".takeIf { s.takes.isNotEmpty() },
                                "Sounds".takeIf { plan.audio.any { it.kind == TrackKind.DETACHED } },
                            )
                            Text(
                                (if (soundRowsOpen) "▾ Sound" else "▸ Sound") + " · " + soundNames.joinToString(", "),
                                style = RtType.caption,
                                color = RtColors.TextSecondary,
                                modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(12.dp)).background(RtColors.SurfaceRaised)
                                    .clickable(role = Role.Button, onClickLabel = if (soundRowsOpen) "Fold the sound tracks" else "Show the sound tracks") { soundRowsOpen = !soundRowsOpen }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                            if (soundRowsOpen) {
                            listOf(TrackKind.DETACHED, TrackKind.ENGINE).forEach { kind ->
                                val items = plan.audio.filter { it.kind == kind }
                                if (items.isEmpty()) return@forEach
                                Rows(1, if (kind == TrackKind.ENGINE) "Mic 2 · Engine" else "Sound", if (kind == TrackKind.ENGINE) Icons.Rounded.TwoWheeler else Icons.Rounded.GraphicEq, speaker(kind)) {
                                    if (kind == TrackKind.ENGINE) LinePoints(plan.sound.lines[SoundLine.ENGINE].orEmpty(), map, Color(0xFFF97316)) { soundCard = "Voice & engine" }
                                    items.forEach { a ->
                                        val selected = (s.pick as? TimelinePick.Audio)?.id == a.id
                                        val muted = plan.mix.gain(kind) == 0f
                                        TrackBlock(
                                            (if (kind == TrackKind.ENGINE) "Engine" else "♪ Sound") + if (muted) " · muted" else "", a.startMs, a.durMs, 0, map,
                                            if (kind == TrackKind.ENGINE) Color(0x55F97316) else Color(0x55A78BFA), selected,
                                            onClick = { vm.pick(if (selected) null else TimelinePick.Audio(a.id)) },
                                        snap = { r, d, dir -> blockSnap(r, d, dir) },
                                        envelope = { f -> TrackEdits.levelAt(a, (f * a.durMs).toLong()) },
                                    ) { ms, _ -> vm.change("Sound time") { TrackEdits.shiftAudio(it, a.id, ms) } }
                                    }
                                    // Clips whose engine mic wasn't recorded: say so where its sound would be.
                                    if (kind == TrackKind.ENGINE) {
                                        val starts = TimelineEdits.starts(plan)
                                        plan.segments.withIndex().filter { (_, seg) -> seg is ClipSegment && !seg.tail }.forEach { (i, seg) ->
                                            val from = starts[i]
                                            val to = from + seg.durMs
                                            if (items.none { it.startMs < to && it.startMs + it.durMs > from }) {
                                                TrackBlock("No engine sound for this clip", from, seg.durMs, 0, map, Color(0x1AFFFFFF), false, onClick = { mixer = true })
                                            }
                                        }
                                    }
                                }
                                // Horns and bumps the engine mic heard, under its row: tap one to choose.
                                if (kind == TrackKind.ENGINE) {
                                    val marks = items.flatMap { a ->
                                        s.engineNoise[a.file].orEmpty()
                                            .filter { n -> n.endMs > a.inMs && n.startMs < a.inMs + a.durMs }
                                            .map { n -> Triple(a, n, a.noise[n.startMs] ?: NoiseChoice.REDUCE) }
                                    }
                                    if (marks.isNotEmpty()) Rows(1, "Horns and bumps", Icons.Rounded.Campaign) {
                                        marks.forEach { (a, n, choice) ->
                                            val horn = n.kind == com.ridetrack.telemetry.moments.EngineNoise.Kind.HORN
                                            val from = a.startMs + (n.startMs - a.inMs).coerceAtLeast(0)
                                            val to = a.startMs + (n.endMs - a.inMs).coerceAtMost(a.durMs)
                                            TrackBlock(
                                                (if (horn) "Horn" else "Bump") + when (choice) {
                                                    NoiseChoice.REDUCE -> if (horn) " · reduced" else " · softened"
                                                    NoiseChoice.MUTE -> " · muted"
                                                    NoiseChoice.KEEP -> " · kept"
                                                },
                                                from, (to - from).coerceAtLeast(250), 0, map,
                                                if (choice == NoiseChoice.KEEP) Color(0x33F97316) else Color(0x66FBBF24), false,
                                                onClick = { noisePick = Triple(a.id, n.startMs, horn) },
                                            )
                                        }
                                    }
                                }
                            }
                            if (s.takes.isNotEmpty()) {
                                Rows(1, "Voice-over", Icons.Rounded.RecordVoiceOver, speaker(TrackKind.VOICE_OVER)) {
                                    s.takes.forEach { t -> TrackBlock("Voice-over", t.startMs, t.durMs, 0, map, Color(0x5560A5FA), false, onClick = { mixer = true }) }
                                }
                            }
                            if (s.musicUri != null) {
                                Rows(1, "Music", Icons.Rounded.MusicNote, speaker(TrackKind.MUSIC)) {
                                    TrackBlock("♫ ${s.musicName ?: "Music"}", 0, plan.totalMs, 0, map, Color(0x5534D399), false, onClick = { mixer = true })
                                }
                            }
                            plan.audio.filter { it.kind == TrackKind.MUSIC }.forEach { a ->
                                val selected = (s.pick as? TimelinePick.Audio)?.id == a.id
                                Rows(1, "Music", Icons.Rounded.MusicNote, speaker(TrackKind.MUSIC)) {
                                    TrackBlock(
                                        "♫ ${a.name ?: "Sound"}" + if (plan.mix.gain(TrackKind.MUSIC) == 0f) " · muted" else "", a.startMs, a.durMs, 0, map, Color(0x5534D399), selected,
                                        onClick = { vm.pick(if (selected) null else TimelinePick.Audio(a.id)) },
                                    snap = { r, d, dir -> blockSnap(r, d, dir) },
                                ) { ms, _ -> vm.change("Sound time") { TrackEdits.shiftAudio(it, a.id, ms) } }
                                }
                            }
                            Text(
                                "+ Sound",
                                style = RtType.caption,
                                color = RtColors.TextPrimary,
                                modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, RtColors.Outline, RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button, onClickLabel = "Add sound") { soundOpen = true }.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                            }
                        }
                        }
                        Spacer(Modifier.width(half))
                    }
                }
                // The playhead, over every track; and the yellow guide while something snaps.
                Box(Modifier.matchParentSize()) {
                    Box(Modifier.align(Alignment.TopCenter).width(2.dp).fillMaxHeight().background(Color.White))
                    guide.value?.let { gx ->
                        Box(Modifier.offset { IntOffset((halfPx + gx - scroll.value).roundToInt(), 0) }.width(1.5.dp).fillMaxHeight().background(Color(0xFFFFD23F)))
                    }
                }
            }
            }

            // ---- tools: a tree of at most 5 icons per level (see docs/plans/editor-toolbar-plan.md)
            fun pickLabel(p: TimelinePick?): String = when (p) {
                null -> "Your video"
                is TimelinePick.Clip -> "Clip ${p.index + 1}" + (plan.segments.getOrNull(p.index)?.let { " · " + com.ridetrack.app.ui.format.Format.clock(it.durMs) } ?: "")
                is TimelinePick.Clips -> "${p.indices.size} clips"
                is TimelinePick.Layer -> "Video on top"
                is TimelinePick.Audio -> when (plan.audio.firstOrNull { it.id == p.id }?.kind) { TrackKind.ENGINE -> "Mic 2 · Engine"; TrackKind.MUSIC -> "Music"; else -> "Sound" }
                is TimelinePick.Caption -> "Caption"
                is TimelinePick.Text -> "Text"
                is TimelinePick.Sticker -> "Overlay"
                is TimelinePick.Adjust -> "Adjustment"
                is TimelinePick.Marker -> "Marker"
                else -> "Selected"
            }
            fun leaf(icon: ImageVector, label: String, danger: Boolean = false, on: Boolean = false, enabled: Boolean = true, action: () -> Unit) = TNode(icon, label, danger, on, enabled, action = action)
            fun parent(icon: ImageVector, label: String, kids: List<TNode>) = TNode(icon, label, kids = kids)
            fun slider(icon: ImageVector, label: String, value: Float, range: ClosedFloatingPointRange<Float>, format: (Float) -> String, onChange: (Float) -> Unit, onEnd: () -> Unit) =
                TNode(icon, label, slider = TSlider(value, range, format, onChange, onEnd))
            val pct: (Float) -> String = { "${(it * 100).roundToInt()}%" }
            fun addNode() = parent(Icons.Rounded.Add, "Add", listOf(
                parent(Icons.Rounded.Movie, "Video", listOf(
                    leaf(Icons.Rounded.PictureInPicture, "Video on top") { adding = AddWhat.LAYER },
                    leaf(Icons.Rounded.VideoLibrary, "Clip") { adding = AddWhat.CLIP },
                    leaf(Icons.Rounded.AcUnit, "Freeze frame") { vm.freeze() },
                )),
                leaf(Icons.Rounded.TextFields, "Text") { active.pause(); typingId = null; typing = true },
                leaf(Icons.Rounded.Layers, "Overlay") { overlaysTab = "Ride cards" },
                leaf(Icons.Rounded.Tune, "Adjustment") { adjustOpen = AdjustTarget.Item(vm.addAdjustBlock()); adjustTab = "Adjust" },
                parent(Icons.Rounded.MusicNote, "Sound", listOf(
                    leaf(Icons.Rounded.MusicNote, "Music, sound") { soundOpen = true },
                    leaf(Icons.Rounded.Mic, "Voice-over") { voiceOn = true },
                )),
                leaf(Icons.Rounded.Gradient, if (s.options.filter == RideFilter.NONE) "Filter" else "Filter: ${s.options.filter.label}", on = s.options.filter != RideFilter.NONE) { filterOpen = true },
            ))
            fun timeKids(earlier: () -> Unit, later: () -> Unit, shorter: () -> Unit, longer: () -> Unit) = listOf(
                leaf(Icons.Rounded.KeyboardDoubleArrowLeft, "Earlier", action = earlier),
                leaf(Icons.Rounded.KeyboardDoubleArrowRight, "Later", action = later),
                leaf(Icons.Rounded.UnfoldLess, "Shorter", action = shorter),
                leaf(Icons.Rounded.UnfoldMore, "Longer", action = longer),
            )
            // The clip under the playhead: tab tools work on it without selecting it first.
            fun clipHere(): Int? {
                val starts = TimelineEdits.starts(plan)
                return plan.segments.indices.lastOrNull { k -> plan.segments[k] is ClipSegment && !(plan.segments[k] as ClipSegment).tail && starts[k] <= pos }
            }
            fun openOnClip(tab: ClipTab) {
                val k = clipHere() ?: return run { flash = "Move the playhead onto a clip" }
                pendingTab = tab
                vm.pick(TimelinePick.Clip(k))
            }
            fun tabTree(tab: ToolTab): List<TNode> = when (tab) {
                ToolTab.SOUND -> SOUND_TABS.map { t -> leaf(if (t == "Voice & engine") Icons.Rounded.GraphicEq else Icons.Rounded.Tune, t) { soundCard = t } } + listOf(
                    leaf(Icons.Rounded.Tune, "Mixer") { mixer = true },
                    leaf(Icons.AutoMirrored.Rounded.VolumeDown, "Duck", on = plan.mix.duck) {
                        val on = !plan.mix.duck
                        vm.change(if (on) "Dip under voice" else "No dip under voice") { TrackEdits.duck(it, on) }
                        flash = if (on) "Engine and music dip while you talk" else "No dip while you talk"
                    },
                    leaf(Icons.Rounded.MusicNote, "Music") { soundOpen = true },
                    parent(Icons.Rounded.MoreVert, "More", listOfNotNull(
                        clipHere()?.let { k -> leaf(Icons.AutoMirrored.Rounded.CallSplit, "Detach clip sound") { vm.detach(k) } },
                    )),
                )
                ToolTab.TEXT -> listOf(
                    leaf(Icons.Rounded.TextFields, "Text") { active.pause(); typingId = null; typing = true },
                )
                ToolTab.CAPTIONS -> listOf(
                    leaf(Icons.Rounded.ClosedCaption, "Look") { captionTab = CaptionTab.LOOK; captionLine = null; captionsOpen = true },
                    leaf(Icons.Rounded.Subtitles, "Add a line") { ask = TextAsk.NewCaption },
                    leaf(if (s.options.captions) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (s.options.captions) "Hide captions" else "Show captions", on = !s.options.captions) { vm.setOptions { o -> o.copy(captions = !o.captions) } },
                )
                ToolTab.STYLE -> {
                    // Every cut plain, or back to what Studio chose.
                    val plain = plan.segments.drop(1).filterIsInstance<ClipSegment>().filter { !it.tail && it.still == null }.let { cs -> cs.isNotEmpty() && cs.all { it.transition?.kind == TransitionKind.CUT } }
                    listOf(
                        leaf(Icons.Rounded.Palette, "Styles") { styleOpen = true },
                        parent(Icons.Rounded.Animation, "Transitions", listOf(
                            leaf(Icons.Rounded.Animation, "Choose", enabled = plan.segments.size > 1) { cutAt = 1; loopAt = plan.startOf(1) },
                            leaf(Icons.Rounded.ContentCut, "None", on = plain, enabled = plan.segments.size > 1) {
                                vm.change(if (plain) "Transitions back" else "No transitions") { ClipTools.transitionAll(it, if (plain) null else Transition(TransitionKind.CUT)) }
                                flash = if (plain) "Studio's transitions are back" else "Plain cuts everywhere"
                            },
                        )),
                    )
                }
                // What's on the video: the rider's, per Reel (a style never changes it), and their default for new Reels.
                // The Overlays card opens straight away (see ToolTabs); its tabs, for search.
                ToolTab.ONVIDEO -> OVERLAY_TABS.map { t -> leaf(Icons.Rounded.Layers, t) { overlaysTab = t } }
                // The Adjust card opens straight away; its tabs and a new block, for search.
                ToolTab.CUTOUT -> CUTOUT_TABS.map { t -> leaf(Icons.Rounded.Person, t) { cutIdx = TimelineEdits.at(plan, pos).first; cutoutTab = t } }
                ToolTab.ADJUST -> ADJUST_TABS.map { t -> leaf(Icons.Rounded.Tune, t) { adjustTab = t; adjustOpen = vm.adjustTarget() } } +
                    leaf(Icons.Rounded.Add, "Adjustment block") { adjustOpen = AdjustTarget.Item(vm.addAdjustBlock()); adjustTab = "Adjust" }
                // Filters and Voice open straight away (see ToolTabs); nothing to list.
                ToolTab.FILTERS, ToolTab.VOICE -> emptyList()
                ToolTab.ADD -> listOf(
                    leaf(Icons.Rounded.VideoLibrary, "Clip") { adding = AddWhat.CLIP },
                    leaf(Icons.Rounded.PictureInPicture, "Video on top") { adding = AddWhat.LAYER },
                    leaf(Icons.Rounded.AcUnit, "Freeze frame") { vm.freeze() },
                    leaf(Icons.Rounded.Layers, "Overlay") { overlaysTab = "Ride cards" },
                    leaf(Icons.Rounded.Tune, "Adjustment") { adjustOpen = AdjustTarget.Item(vm.addAdjustBlock()); adjustTab = "Adjust" },
                    // Markers and redline tags were only in an old menu the editor no longer showed.
                    leaf(Icons.Rounded.Flag, "Marker") { vm.addMarker(); flash = "Marker at the playhead" },
                    if (s.options.redlineLight) leaf(Icons.Rounded.Speed, "Tag redline") { vm.tagRedline() } else null,
                ).filterNotNull()
            }
            fun toolTree(picked: TimelinePick?, seg: ClipSegment?): List<TNode> = when (val p = picked) {
                null -> listOf(
                    addNode(),
                    parent(Icons.Rounded.Palette, "Style", listOf(
                        leaf(Icons.Rounded.Palette, "Styles") { styleOpen = true },
                        leaf(Icons.Rounded.Animation, "Transitions", enabled = plan.segments.size > 1) { cutAt = 1; loopAt = plan.startOf(1) },
                        leaf(Icons.Rounded.Gradient, "Filter", on = s.options.filter != RideFilter.NONE) { filterOpen = true },
                    )),
                    parent(Icons.Rounded.ClosedCaption, "Captions", listOf(
                        leaf(Icons.Rounded.Palette, "Look") { captionTab = CaptionTab.LOOK; captionLine = null; captionsOpen = true },
                        leaf(Icons.Rounded.Subtitles, "Add caption") { ask = TextAsk.NewCaption },
                        leaf(if (s.options.captions) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (s.options.captions) "Hide" else "Show", on = !s.options.captions) { vm.setOptions { o -> o.copy(captions = !o.captions) } },
                    )),
                    parent(Icons.Rounded.Tune, "Sound", listOf(
                        leaf(Icons.Rounded.Tune, "Mixer") { mixer = true },
                        leaf(Icons.Rounded.Mic, "Voice-over") { voiceOn = true },
                        leaf(Icons.Rounded.MusicNote, "Music") { soundOpen = true },
                    )),
                    parent(Icons.Rounded.MoreVert, "More", listOfNotNull(
                        leaf(Icons.Rounded.Flag, "Marker") { vm.addMarker() },
                        if (s.options.redlineLight) leaf(Icons.Rounded.Speed, "Tag redline") { vm.tagRedline() } else null,
                        leaf(Icons.Rounded.CropFree, "Safe zones", on = safe) { safe = !safe },
                    )),
                )
                is TimelinePick.Clip -> {
                    val i = p.index
                    val v = seg?.volume ?: 1f
                    listOf(
                        if (seg?.still == null) leaf(Icons.Rounded.ContentCut, "Trim") { clipTab = ClipTab.TRIM } else leaf(Icons.Rounded.ContentCut, "Split") { vm.change("Split") { TimelineEdits.split(it, pos) } },
                        if (seg?.still == null) leaf(Icons.Rounded.Speed, "Speed") { clipTab = ClipTab.SPEED } else leaf(Icons.Rounded.AcUnit, "Freeze") { vm.freeze() },
                        parent(if (v == 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "Sound", listOfNotNull(
                            slider(Icons.AutoMirrored.Rounded.VolumeUp, "Volume", v, 0f..1.5f, pct, { x -> vm.drag { TimelineEdits.volume(it, i, x) } }, { vm.endDrag("Sound") }),
                            // The clip's own sound over time: the same volume line as every other sound.
                            seg?.takeIf { it.still == null }?.let { c ->
                                val clipStart = plan.startOf(i)
                                TNode(Icons.Rounded.ShowChart, "Volume line", panel = {
                                    VolumeLinePanel(
                                        "clip-$i", c.curve, c.durMs, { t -> c.volume * VolumeCurve.at(c.curve, t) }, pos - clipStart,
                                        onAdd = { at, level -> vm.change("Volume point") { TimelineEdits.addClipPoint(it, i, at, level) } },
                                        onMove = { k, at, level -> vm.drag { TimelineEdits.moveClipPoint(it, i, k, at, level) } },
                                        onMoveEnd = { vm.endDrag("Volume point") },
                                        onDelete = { k -> vm.change("Delete point") { TimelineEdits.deleteClipPoint(it, i, k) } },
                                        onEase = { k, e -> vm.change("Ease: ${e.label}") { TimelineEdits.easeClipPoint(it, i, k, e) } },
                                    )
                                })
                            },
                            leaf(Icons.AutoMirrored.Rounded.VolumeDown, "Dip here") { vm.change("Volume point") { TimelineEdits.addClipPoint(it, i, pos - plan.startOf(i), 0.3f) } },
                            leaf(Icons.AutoMirrored.Rounded.VolumeUp, "Full here") { vm.change("Volume point") { TimelineEdits.addClipPoint(it, i, pos - plan.startOf(i), 1f) } },
                            if (seg?.curve?.isNotEmpty() == true) leaf(Icons.Rounded.ClearAll, "Clear points") { vm.change("Clear points") { TimelineEdits.clearClipCurve(it, i) } } else null,
                            leaf(if (v == 0f) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, if (v == 0f) "Unmute" else "Mute", on = v == 0f) { vm.change(if (v == 0f) "Unmute" else "Mute") { TimelineEdits.volume(it, i, if (v == 0f) 1f else 0f) } },
                            leaf(Icons.AutoMirrored.Rounded.CallSplit, "Detach") { vm.detach(i) },
                        )),
                        parent(Icons.Rounded.Contrast, "Look", listOf(
                            leaf(Icons.Rounded.Contrast, "Colour") { clipTab = ClipTab.LOOK },
                            leaf(Icons.Rounded.Tune, "Adjust", on = seg?.adjust != null) { adjustTab = "Adjust"; adjustOpen = AdjustTarget.Clip(i) },
                            leaf(Icons.Rounded.Person, "Cutout", on = seg?.cutout != null) { cutIdx = i; cutoutTab = "Auto" },
                            leaf(Icons.Rounded.Crop, "Crop") { clipTab = ClipTab.FRAME },
                            leaf(Icons.Rounded.Animation, "Transition") { if (i == 0) flash = "The first clip has no cut before it" else { cutAt = i; vm.pick(null); loopAt = plan.startOf(i) } },
                        )),
                        parent(Icons.Rounded.MoreVert, "More", listOf(
                            parent(Icons.Rounded.ContentCut, "Edit", listOfNotNull(
                            if (seg?.still == null) leaf(Icons.Rounded.FastRewind, "Reverse", on = seg?.reverse != null) { vm.reverse(i) } else null,
                            if (seg?.lines?.isNotEmpty() == true && seg.still == null) leaf(Icons.Rounded.Compress, "Remove pauses") { vm.change("Remove pauses") { TimelineEdits.removePauses(it, i) }; flash = "Pauses removed" } else null,
                                leaf(Icons.Rounded.AcUnit, "Freeze") { vm.freeze() },
                            )),
                            leaf(Icons.Rounded.UnfoldMore, "Use all", enabled = seg != null && seg.still == null && (seg.inMs > 0 || seg.inMs + seg.sourceMs < seg.bit.clipDurationMs - 20)) { vm.change("Use all") { TimelineEdits.useAll(it, i) } },
                            parent(Icons.Rounded.SwapHoriz, "Arrange", listOfNotNull(
                                leaf(Icons.AutoMirrored.Rounded.ArrowBack, "Move left") { vm.change("Move") { TimelineEdits.move(it, i, -1) }; vm.pick(TimelinePick.Clip(i - 1)) },
                                leaf(Icons.AutoMirrored.Rounded.ArrowForward, "Move right") { vm.change("Move") { TimelineEdits.move(it, i, 1) }; vm.pick(TimelinePick.Clip(i + 1)) },
                                if (seg?.still == null) leaf(Icons.Rounded.KeyboardDoubleArrowLeft, "Earlier part") { vm.change("Other part") { ClipTools.slip(it, i, -500) } } else null,
                                if (seg?.still == null) leaf(Icons.Rounded.KeyboardDoubleArrowRight, "Later part") { vm.change("Other part") { ClipTools.slip(it, i, 500) } } else null,
                                leaf(Icons.Rounded.LibraryAddCheck, "Select more") { vm.pick(TimelinePick.Clips(setOf(i))) },
                            )),
                            parent(Icons.Rounded.ContentCopy, "Copy", listOfNotNull(
                                leaf(Icons.Rounded.ContentCopy, "Duplicate") { vm.change("Duplicate") { ClipTools.duplicate(it, i) } },
                                leaf(Icons.Rounded.FormatPaint, "Copy look") { vm.copySettings(i) },
                                if (s.copied != null) leaf(Icons.Rounded.ContentPaste, "Paste look") { vm.pasteSettings(setOf(i)) } else null,
                                leaf(Icons.Rounded.SwapHoriz, "Replace") { adding = AddWhat.REPLACE },
                                leaf(Icons.Rounded.BookmarkAdd, "Save clip") { vm.saveSegment(i) },
                            )),
                            leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete") { TimelineEdits.delete(it, i) }; vm.pick(null) },
                        )),
                    )
                }
                is TimelinePick.Clips -> listOfNotNull(
                    leaf(Icons.AutoMirrored.Rounded.ArrowBack, "Move left") { var moved = p.indices; vm.change("Move clips") { pl -> TrackEdits.moveClips(pl, p.indices, -1).also { moved = it.second }.first }; vm.pick(TimelinePick.Clips(moved)) },
                    leaf(Icons.AutoMirrored.Rounded.ArrowForward, "Move right") { var moved = p.indices; vm.change("Move clips") { pl -> TrackEdits.moveClips(pl, p.indices, 1).also { moved = it.second }.first }; vm.pick(TimelinePick.Clips(moved)) },
                    if (s.copied != null) leaf(Icons.Rounded.ContentPaste, "Paste look") { vm.pasteSettings(p.indices) } else null,
                    leaf(Icons.Rounded.Delete, "Delete ${p.indices.size}", danger = true) { vm.change("Delete clips") { TrackEdits.deleteClips(it, p.indices) }; vm.pick(null) },
                )
                is TimelinePick.Layer -> {
                    val l = plan.layers.firstOrNull { it.id == p.id }
                    val shape = l?.shape ?: LayerShape.ROUNDED
                    val nextShape = LayerShape.entries[(shape.ordinal + 1) % LayerShape.entries.size]
                    val loud = (l?.volume ?: 0f) > 0f
                    val hid = l?.hidden == true
                    listOf(
                        parent(Icons.Rounded.Crop, "Edit", listOf(
                            parent(Icons.Rounded.PictureInPicture, "Place", LayerPreset.entries.take(5).map { pr -> leaf(LAYER_ICON[pr] ?: Icons.Rounded.PictureInPicture, pr.label) { vm.change("Layer: ${pr.label}") { TrackEdits.preset(it, p.id, pr) } } }),
                            parent(Icons.Rounded.ZoomIn, "Size", listOf(
                                leaf(Icons.Rounded.ZoomOut, "Smaller") { vm.change("Layer size") { TrackEdits.resizeLayer(it, p.id, 0.85f, pos) } },
                                leaf(Icons.Rounded.ZoomIn, "Bigger") { vm.change("Layer size") { TrackEdits.resizeLayer(it, p.id, 1.18f, pos) } },
                                leaf(Icons.Rounded.RotateRight, "Rotate") { vm.change("Rotate layer") { TrackEdits.rotateLayer(it, p.id, 90f) } },
                            )),
                            leaf(Icons.Rounded.RoundedCorner, shape.label) { vm.change("Layer shape") { TrackEdits.shape(it, p.id, nextShape) } },
                            parent(Icons.Rounded.Moving, "Motion", listOfNotNull(
                                leaf(Icons.Rounded.Moving, "Move here", on = l?.keys?.isNotEmpty() == true) { vm.change("Layer move point") { TrackEdits.addKey(it, p.id, pos) } },
                                if (l?.keys?.isNotEmpty() == true) leaf(Icons.Rounded.LayersClear, "Clear moves") { vm.change("Clear moves") { TrackEdits.clearKeys(it, p.id) } } else null,
                            )),
                            parent(Icons.Rounded.Timer, "Time", timeKids(
                                { vm.change("Layer time") { TrackEdits.shiftLayer(it, p.id, -500) } }, { vm.change("Layer time") { TrackEdits.shiftLayer(it, p.id, 500) } },
                                { vm.change("Layer length") { TrackEdits.resizeLayerTime(it, p.id, -500) } }, { vm.change("Layer length") { TrackEdits.resizeLayerTime(it, p.id, 500) } },
                            )),
                        )),
                        parent(Icons.Rounded.Contrast, "Look", listOf(
                            slider(Icons.Rounded.Opacity, "Opacity", l?.opacity ?: 1f, 0.1f..1f, pct, { x -> vm.drag { TrackEdits.opacity(it, p.id, x) } }, { vm.endDrag("Layer opacity") }),
                            leaf(Icons.Rounded.BorderOuter, "Frame", on = l?.border == true) { vm.change("Layer frame") { TrackEdits.border(it, p.id, l?.border != true) } },
                            leaf(if (hid) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hid) "Show" else "Hide", on = hid) { vm.change(if (hid) "Show layer" else "Hide layer") { TrackEdits.hideLayer(it, p.id, !hid) } },
                        )),
                        slider(if (loud) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, "Volume", l?.volume ?: 0f, 0f..1.5f, pct, { x -> vm.drag { TrackEdits.layerVolume(it, p.id, x) } }, { vm.endDrag("Layer sound") }),
                        parent(Icons.Rounded.MoreVert, "More", listOf(
                            leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete layer") { TrackEdits.deleteLayer(it, p.id) }; vm.pick(null) },
                        )),
                    )
                }
                is TimelinePick.Audio -> {
                    val a = plan.audio.firstOrNull { it.id == p.id }
                    val faded = (a?.fadeInMs ?: 0) > 0
                    listOf(
                        parent(Icons.AutoMirrored.Rounded.VolumeUp, "Volume", listOfNotNull(
                            slider(Icons.AutoMirrored.Rounded.VolumeUp, "Level", a?.volume ?: 1f, 0f..1.5f, pct, { x -> vm.drag { TrackEdits.audioVolume(it, p.id, x) } }, { vm.endDrag("Volume") }),
                            a?.let { item -> TNode(Icons.Rounded.ShowChart, "Volume line", panel = {
                                VolumeLinePanel(
                                    item,
                                    playheadMs = pos - item.startMs,
                                    onAdd = { at, level -> vm.change("Volume point") { TrackEdits.addVolumePoint(it, p.id, at, level, Ease.SMOOTH) } },
                                    onMove = { k, at, level -> vm.drag { TrackEdits.moveVolumePoint(it, p.id, k, at, level) } },
                                    onMoveEnd = { vm.endDrag("Volume point") },
                                    onDelete = { k -> vm.change("Delete point") { TrackEdits.deleteVolumePoint(it, p.id, k) } },
                                    onEase = { k, e -> vm.change("Ease: ${e.label}") { TrackEdits.easePoint(it, p.id, k, e) } },
                                )
                            }) },
                            leaf(Icons.AutoMirrored.Rounded.VolumeDown, "Dip here") { vm.change("Volume point") { TrackEdits.addVolumePoint(it, p.id, pos - (a?.startMs ?: 0), 0.3f, Ease.SMOOTH) } },
                            leaf(Icons.AutoMirrored.Rounded.VolumeUp, "Full here") { vm.change("Volume point") { TrackEdits.addVolumePoint(it, p.id, pos - (a?.startMs ?: 0), 1f, Ease.SMOOTH) } },
                            if (a?.curve?.isNotEmpty() == true) leaf(Icons.Rounded.ClearAll, "Clear points") { vm.change("Clear points") { TrackEdits.clearCurve(it, p.id) } } else null,
                        )),
                        parent(Icons.Rounded.Gradient, "Fades", listOf(
                            slider(Icons.Rounded.Gradient, "Fade in", (a?.fadeInMs ?: 0) / 1000f, 0f..3f, { "%.1f s".format(java.util.Locale.US, it) },
                                { x -> vm.drag { TrackEdits.fade(it, p.id, (x * 1000).toLong(), a?.fadeOutMs ?: 0) } }, { vm.endDrag("Fade in") }),
                            slider(Icons.Rounded.Gradient, "Fade out", (a?.fadeOutMs ?: 0) / 1000f, 0f..3f, { "%.1f s".format(java.util.Locale.US, it) },
                                { x -> vm.drag { TrackEdits.fade(it, p.id, a?.fadeInMs ?: 0, (x * 1000).toLong()) } }, { vm.endDrag("Fade out") }),
                            parent(Icons.Rounded.ShowChart, "Shape: ${(a?.fadeShape ?: FadeShape.LINEAR).label}", FadeShape.entries.map { sh ->
                                leaf(Icons.Rounded.ShowChart, sh.label, on = a?.fadeShape == sh) { vm.change("Fade shape") { TrackEdits.fadeShape(it, p.id, sh) } }
                            }),
                        )),
                        parent(Icons.Rounded.Timer, "Time", listOf(
                            leaf(Icons.Rounded.KeyboardDoubleArrowLeft, "Earlier") { vm.change("Sound time") { TrackEdits.shiftAudio(it, p.id, -250) } },
                            leaf(Icons.Rounded.KeyboardDoubleArrowRight, "Later") { vm.change("Sound time") { TrackEdits.shiftAudio(it, p.id, 250) } },
                            leaf(Icons.Rounded.FastRewind, "Start sooner") { vm.change("Sound start") { TrackEdits.trimAudioStart(it, p.id, -250) } },
                            leaf(Icons.Rounded.FastForward, "Start later") { vm.change("Sound start") { TrackEdits.trimAudioStart(it, p.id, 250) } },
                            parent(Icons.Rounded.UnfoldMore, "Length", listOf(
                                leaf(Icons.Rounded.UnfoldLess, "Shorter") { vm.change("Sound length") { TrackEdits.resizeAudio(it, p.id, -250) } },
                                leaf(Icons.Rounded.UnfoldMore, "Longer") { vm.change("Sound length") { TrackEdits.resizeAudio(it, p.id, 250) } },
                            )),
                        )),
                        parent(Icons.Rounded.MoreVert, "More", listOf(
                            leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete sound") { TrackEdits.deleteAudio(it, p.id) }; vm.pick(null) },
                        )),
                    )
                }
                is TimelinePick.Marker -> listOf(
                    leaf(Icons.Rounded.Delete, "Delete mark", danger = true) { vm.change("Delete marker") { TrackEdits.deleteMarker(it, p.id) }; vm.pick(null) },
                )
                is TimelinePick.Caption -> {
                    val off = !s.options.captions
                    listOf(
                        leaf(Icons.Rounded.Edit, "Fix words") { captionTab = CaptionTab.WORDS; captionLine = p.index to p.line; captionsOpen = true },
                        leaf(Icons.Rounded.Palette, "Look") { captionTab = CaptionTab.LOOK; captionLine = null; captionsOpen = true },
                        parent(Icons.Rounded.Timer, "Time", listOf(
                            leaf(Icons.Rounded.KeyboardDoubleArrowLeft, "Earlier") { vm.change("Caption time") { TimelineEdits.nudgeCaption(it, p.index, p.line, -200) } },
                            leaf(Icons.Rounded.KeyboardDoubleArrowRight, "Later") { vm.change("Caption time") { TimelineEdits.nudgeCaption(it, p.index, p.line, 200) } },
                        )),
                        parent(Icons.Rounded.MoreVert, "More", listOfNotNull(
                            (plan.segments.getOrNull(p.index) as? ClipSegment)?.let { cs -> leaf(Icons.Rounded.Hearing, "Read again") { vm.readAgain(cs.bit.momentId) } },
                            leaf(if (off) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (off) "Show all" else "Hide all", on = off) { vm.setOptions { o -> o.copy(captions = !o.captions) } },
                            leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete caption") { TimelineEdits.caption(it, p.index, p.line, "") }; vm.pick(null) },
                        )),
                    )
                }
                is TimelinePick.Text -> {
                    val t = plan.texts.firstOrNull { it.id == p.id }
                    val hid = t?.hidden == true
                    listOf(
                        // Edit opens its card (font, colour, effects, background, animation, align); Transform and Opacity too.
                        leaf(Icons.Rounded.Edit, "Edit") { active.pause(); card = "Text" to "Font" },
                        leaf(Icons.Rounded.OpenWith, "Transform") { active.pause(); card = "Transform" to "Size" },
                        leaf(Icons.Rounded.Opacity, "Opacity") { active.pause(); card = "Text" to "Effects" },
                        leaf(Icons.Rounded.Keyboard, "Words") { active.pause(); typingId = p.id; typing = true },
                        parent(Icons.Rounded.Timer, "Time", timeKids(
                            { vm.change("Text time") { TimelineEdits.moveText(it, p.id, -500) } }, { vm.change("Text time") { TimelineEdits.moveText(it, p.id, 500) } },
                            { vm.change("Text length") { TimelineEdits.resizeText(it, p.id, -500) } }, { vm.change("Text length") { TimelineEdits.resizeText(it, p.id, 500) } },
                        )),
                        parent(Icons.Rounded.MoreVert, "More", listOf(
                            leaf(if (hid) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hid) "Show" else "Hide", on = hid) { vm.change(if (hid) "Show text" else "Hide text") { TrackEdits.hideText(it, p.id, !hid) } },
                            leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete text") { TimelineEdits.deleteText(it, p.id) }; vm.pick(null) },
                        )),
                    )
                }
                is TimelinePick.Adjust -> {
                    val ad = plan.adjusts.firstOrNull { it.id == p.id }
                    val hid = ad?.hidden == true
                    listOf(
                        leaf(Icons.Rounded.Tune, "Edit") { adjustTab = "Adjust"; adjustOpen = AdjustTarget.Item(p.id) },
                        parent(Icons.Rounded.Timer, "Time", timeKids(
                            { vm.change("Adjustment time") { Adjusts.shift(it, p.id, -500) } }, { vm.change("Adjustment time") { Adjusts.shift(it, p.id, 500) } },
                            { vm.change("Adjustment length") { Adjusts.resize(it, p.id, -500) } }, { vm.change("Adjustment length") { Adjusts.resize(it, p.id, 500) } },
                        )),
                        parent(Icons.Rounded.MoreVert, "More", listOf(
                            leaf(Icons.Rounded.ContentCopy, "Duplicate") { vm.duplicateAdjust(p.id) },
                            leaf(if (hid) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hid) "Show" else "Hide", on = hid) { vm.change(if (hid) "Show adjustment" else "Hide adjustment") { Adjusts.hide(it, p.id, !hid) } },
                            leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete adjustment") { Adjusts.delete(it, p.id) }; vm.pick(null) },
                        )),
                    )
                }
                is TimelinePick.Sticker -> {
                    val st = plan.stickers.firstOrNull { it.id == p.id }
                    val hid = st?.hidden == true
                    listOfNotNull(
                        if (st?.kind == StickerKind.EMOJI) leaf(Icons.Rounded.EmojiEmotions, "Change") { addSticker = true } else null,
                        if (st?.kind == StickerKind.CARD) leaf(Icons.Rounded.Style, "Design") { overlaysTab = "Ride cards" } else null,
                        parent(Icons.Rounded.ZoomIn, "Size", listOf(
                            leaf(Icons.Rounded.ZoomOut, "Smaller") { vm.change("Sticker size") { TextTools.scaleSticker(it, p.id, 0.85f) } },
                            leaf(Icons.Rounded.ZoomIn, "Bigger") { vm.change("Sticker size") { TextTools.scaleSticker(it, p.id, 1.18f) } },
                            leaf(Icons.Rounded.RotateRight, "Turn") { vm.change("Turn sticker") { TextTools.rotateSticker(it, p.id, 15f) } },
                        )),
                        parent(Icons.Rounded.Timer, "Time", timeKids(
                            { vm.change("Sticker time") { TextTools.shiftSticker(it, p.id, -500) } }, { vm.change("Sticker time") { TextTools.shiftSticker(it, p.id, 500) } },
                            { vm.change("Sticker length") { TextTools.resizeStickerTime(it, p.id, -500) } }, { vm.change("Sticker length") { TextTools.resizeStickerTime(it, p.id, 500) } },
                        )),
                        parent(Icons.Rounded.MoreVert, "More", listOf(
                            leaf(Icons.Rounded.ContentCopy, "Duplicate") { st?.let { vm.addSticker(it.kind, it.text) } },
                            leaf(if (hid) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hid) "Show" else "Hide", on = hid) { vm.change(if (hid) "Show sticker" else "Hide sticker") { TrackEdits.hideSticker(it, p.id, !hid) } },
                            leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete sticker") { TextTools.deleteSticker(it, p.id) }; vm.pick(null) },
                        )),
                    )
                }
                else -> listOf(addNode())
            }

            val seg = (s.pick as? TimelinePick.Clip)?.let { plan.segments.getOrNull(it.index) as? ClipSegment }
            val barKey = if (cutoutTab != null) "cutout" else if (soundCard != null) "soundcard" else if (adjustOpen != null) "adjust" else if (captionsOpen) "captions" else if (overlaysTab != null) "overlays" else if (cutAt != null) "cut" else if (voiceOn) "voice" else if (filterOpen) "filter" else "${s.pick?.javaClass?.simpleName}:${(s.pick as? TimelinePick.Clip)?.index}:$clipTab"
            androidx.compose.runtime.key(barKey) {
                val cut = cutAt
                val picked = s.pick
                val cardText = (picked as? TimelinePick.Text)?.let { tp -> plan.texts.firstOrNull { it.id == tp.id } }
                val openCard = card
                if (openCard != null && cardText != null) {
                    val (which, tab) = openCard
                    val id = cardText.id
                    HalfCard(
                        title = if (which == "Transform") "Transform" else "Text",
                        tabs = if (which == "Transform") TRANSFORM_TABS else TEXT_TABS,
                        tab = tab, onTab = { card = which to it }, onDone = { card = null }, size = CardSize.S, scrub = cardScrub,
                        applyToTrack = if (which == "Text") trackAll else null, onApplyToTrack = { trackAll = it },
                    ) {
                        if (which == "Transform") TransformBody(
                            tab, cardText.size, cardText.rotation, cardText.x, cardText.y,
                            onSize = { v -> vm.drag { TextTools.edit(it, id, false) { t -> t.copy(size = v) } } },
                            onRotate = { v -> vm.drag { TextTools.edit(it, id, false) { t -> t.copy(rotation = v) } } },
                            onX = { v -> vm.drag { TextTools.edit(it, id, false) { t -> t.copy(x = v) } } },
                            onY = { v -> vm.drag { TextTools.edit(it, id, false) { t -> t.copy(y = v) } } },
                            onEnd = { vm.endDrag("Move text") },
                        ) else TextCardBody(
                            cardText, plan.vibe, tab,
                            edit = { label, f -> tick(); vm.change(label + if (trackAll) " (track)" else "") { TextTools.edit(it, id, trackAll, f) } },
                            onOpacity = { v -> vm.drag { TextTools.edit(it, id, trackAll) { t -> t.copy(opacity = v) } } },
                            onOpacityEnd = { vm.endDrag("Opacity") },
                            onType = { typingId = id; typing = true },
                        )
                    }
                } else if (cutoutTab != null) {
                    val ci = cutIdx
                    val ccs = plan.segments.getOrNull(ci) as? ClipSegment
                    val tabNow = cutoutTab ?: "Auto"
                    val clipMs = ccs?.let { c -> val st = TimelineEdits.starts(plan).getOrElse(ci) { 0L }; c.inMs + ((pos - st).coerceIn(0, c.durMs) * c.sourceMs / c.durMs.coerceAtLeast(1)) } ?: 0L
                    var still by remember(ci) { mutableStateOf<android.graphics.Bitmap?>(null) }
                    var stillAt by remember(ci) { mutableLongStateOf(clipMs) }
                    LaunchedEffect(ci, tabNow, clipMs / 500) {
                        if (tabNow == "Custom") cutSource(ci)?.let { (u, _, _) ->
                            stillAt = clipMs
                            still = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CutoutMasks.still(context, u, clipMs) }
                        }
                    }
                    val clipTexts = plan.texts.filter { t -> val st = TimelineEdits.starts(plan).getOrElse(ci) { 0L }; t.endMs > st && t.startMs < st + (ccs?.durMs ?: 0L) }
                    fun setCut(label: String, f: (Cutout?) -> Cutout?) = vm.change(label) { p -> p.copy(segments = p.segments.mapIndexed { k, sg -> if (k == ci && sg is ClipSegment) sg.copy(cutout = f(sg.cutout)) else sg }) }
                    HalfCard(title = "Cutout · clip ${plan.segments.take(ci + 1).count { it is ClipSegment && !it.tail }}", tabs = CUTOUT_TABS, tab = tabNow, onTab = { cutoutTab = it }, onDone = { cutoutTab = null }, size = if (tabNow == "Custom") CardSize.S else CardSize.M, scrub = cardScrub) {
                        CutoutCardBody(
                            tabNow, ccs?.cutout, cutWork[ci], still, stillAt, clipTexts,
                            CutoutActions(
                                set = { label, f -> tick(); setCut(label, f) },
                                setAll = { label, f ->
                                    tick()
                                    vm.change(label) { p -> p.copy(segments = p.segments.map { sg -> if (sg is ClipSegment && CutoutMasks.fits(sg)) sg.copy(cutout = f(sg.cutout)) else sg }) }
                                    plan.segments.forEachIndexed { k, sg -> if (sg is ClipSegment && CutoutMasks.fits(sg) && f(sg.cutout) != null) findRider(k) }
                                },
                                behind = { id, on -> tick(); vm.change(if (on) "Text behind the rider" else "Text in front") { p -> p.copy(texts = p.texts.map { if (it.id == id) it.copy(behind = on) else it }) } },
                                find = { findRider(ci) },
                                follow = { b -> followBox(ci, b) },
                            ),
                        )
                    }
                } else if (soundCard != null) {
                    val kinds = buildList {
                        add(TrackKind.CLIPS)
                        if (s.takes.isNotEmpty()) add(TrackKind.VOICE_OVER)
                        if (s.musicUri != null || plan.audio.any { it.kind == TrackKind.MUSIC }) add(TrackKind.MUSIC)
                        if (plan.audio.any { it.kind == TrackKind.DETACHED }) add(TrackKind.DETACHED)
                        if (plan.audio.any { it.kind == TrackKind.ENGINE }) add(TrackKind.ENGINE)
                        if (plan.layers.any { it.volume > 0f }) add(TrackKind.LAYERS)
                    }
                    HalfCard(title = "Sound", tabs = SOUND_TABS, tab = soundCard ?: "Volume", onTab = { soundCard = it }, onDone = { soundCard = null }, scrub = cardScrub) {
                        SoundCardBody(
                            soundCard ?: "Volume", plan, kinds, pos,
                            SoundActions(
                                dragMix = { f -> vm.drag { it.copy(mix = f(it.mix)) } },
                                dragShape = { f -> vm.drag { it.copy(sound = f(it.sound)) } },
                                end = { label -> vm.endDrag(label) },
                                setMix = { label, f -> tick(); vm.change(label) { it.copy(mix = f(it.mix)) } },
                                setShape = { label, f -> tick(); vm.change(label) { it.copy(sound = f(it.sound)) } },
                                seek = { ms -> seekTo(ms) },
                            ),
                        )
                    }
                } else if (adjustOpen != null) {
                    val t = adjustOpen ?: AdjustTarget.Item("")
                    val a = Adjusts.get(plan, t)
                    var presets by remember { mutableStateOf(vm.adjustPresets()) }
                    val title = when (t) {
                        is AdjustTarget.Clip -> "Adjust · clip ${plan.segments.take(t.index + 1).count { it is ClipSegment && !it.tail }}"
                        is AdjustTarget.Item -> plan.adjusts.firstOrNull { it.id == t.id }?.takeIf { !it.whole }?.let { "Adjust · ${it.name.ifBlank { "block" }}" } ?: "Adjust · whole Reel"
                    }
                    HalfCard(title = title, tabs = ADJUST_TABS, tab = adjustTab, onTab = { adjustTab = it }, onDone = { adjustOpen = null }, size = CardSize.S, scrub = cardScrub) {
                        AdjustCardBody(
                            adjustTab, a, presets,
                            AdjustActions(
                                drag = { f -> vm.drag { Adjusts.edit(it, t, f) } },
                                end = { label -> vm.endDrag(label) },
                                set = { label, f -> tick(); vm.change(label) { Adjusts.edit(it, t, f) } },
                                savePreset = { val n = vm.saveAdjustPreset(a); presets = vm.adjustPresets(); flash = "Saved as $n" },
                                deletePreset = { p -> vm.deleteAdjustPreset(p); presets = vm.adjustPresets(); flash = "${p.name} deleted" },
                            ),
                        )
                    }
                } else if (captionsOpen) {
                    var capTab by remember(captionTab, captionLine) { mutableStateOf(captionCardTab(captionTab)) }
                    CaptionsCard(vm, plan, capTab, captionLine, onTab = { capTab = it }, onDone = { captionsOpen = false })
                } else if (overlaysTab != null) {
                    val ovTab = overlaysTab ?: "Live"
                    val selCard = (picked as? TimelinePick.Sticker)?.let { sp -> plan.stickers.firstOrNull { it.id == sp.id && it.kind == StickerKind.CARD } }
                    val ovIn = remember(plan, s.options) { vm.overlayInput(plan) }
                    // The live numbers at the playhead (or the first clip), for the design previews.
                    val sample = remember(ovIn, plan) {
                        ovIn?.let { inp ->
                            val (k, l) = TimelineEdits.at(plan, pos)
                            val cs = (plan.segments.getOrNull(k) as? ClipSegment) ?: plan.segments.filterIsInstance<ClipSegment>().firstOrNull()
                            cs?.let { c -> inp.momentAt(c.bit.momentId, c.bit.atMillis - c.bit.inMs + c.inMs + if (c === plan.segments.getOrNull(k)) l else 0) }
                        }
                    }
                    HalfCard(title = "Overlays", tabs = OVERLAY_TABS, tab = ovTab, onTab = { overlaysTab = it }, onDone = { overlaysTab = null }, scrub = cardScrub) {
                        OverlaysCardBody(
                            ovTab, s.options, Overlays.of(plan, s.options), selCard?.let { ShareOnReel.styleOf(it) }, art.share, sample, ovIn?.shareCard,
                            OverlayActions(
                                setLive = { l -> tick(); vm.setLive(l); flash = l?.let { "Live: ${it.label}" } ?: "No live design" },
                                toggleField = { f -> tick(); vm.toggleLiveField(f) },
                                pickCard = { st ->
                                    tick()
                                    if (selCard != null) vm.change("Card: ${st.label}") { Overlays.cardStyle(it, selCard.id, st) }
                                    else { vm.addRideCard(st); flash = "${st.label} added at the playhead" }
                                },
                                addCallout = { k -> tick(); vm.addSticker(k); flash = "${k.label} added at the playhead" },
                                setSet = { label, f -> tick(); vm.setOverlays(label, f) },
                                useForNew = { vm.useOverlaysForNew(); flash = "New Reels start with these" },
                            ),
                        )
                    }
                } else if (cut != null) {
                    val tr = (plan.segments.getOrNull(cut) as? ClipSegment)?.transition ?: if (Cuts.plays(plan, cut)) Transition() else Transition(TransitionKind.CUT)
                    val at = plan.startOf(cut)
                    TransitionPicker(
                        plan.vibe,
                        tr,
                        looping = loopAt != null,
                        fit = { ms -> Cuts.fitted(ms, plan.segments.getOrNull(cut - 1)?.durMs, plan.segments.getOrNull(cut)?.durMs) },
                        onPick = { t -> tick(); vm.change("Transition") { ClipTools.transition(it, cut, t) }; loopAt = at },
                        onLength = { t -> loopAt = null; vm.drag { ClipTools.transition(it, cut, t) } },
                        onLengthEnd = { vm.endDrag("Transition length"); loopAt = at },
                        onPreview = { if (loopAt != null) { loopAt = null; active.pause() } else loopAt = at },
                        onAll = { vm.change("Transition on all cuts") { ClipTools.transitionAll(it, tr) }; flash = "${tr.kind.label} on every cut" },
                        onDone = { cutAt = null; loopAt = null; active.pause() },
                    )
                } else if (filterOpen) {
                    // Filters right under the video, so each one shows on it as it's tapped.
                    FilterPanel(vm, s.options, onPicked = { f -> tick(); flash = f.label }) { filterOpen = false }
                } else if (!voiceOn && !(picked is TimelinePick.Clip && seg != null && clipTab != ClipTab.EDIT)) {
                    // At most 5 icons, never scrolling: a parent opens its own set, ‹ goes back up.
                    if (picked == null && asking) {
                        EditorAsk(
                            vm, s, reply = askReply, ideas = askIdeas,
                            onSend = { t -> val (line, other) = vm.askChange(t); askReply = line; if (other) askIdeas = true },
                            onIdea = { key -> asking = false; vm.editIdea(key) },
                            onClose = { asking = false; askReply = null; askIdeas = false },
                        )
                    } else if (picked == null) {
                        // Say what to change, above the tabs.
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp).height(44.dp).clip(RoundedCornerShape(22.dp)).background(RtColors.Surface)
                                .border(1.dp, RtColors.Outline, RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClickLabel = "Change it") { asking = true }.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) { Text("Ask Studio to change it…", style = RtType.body, color = RtColors.TextTertiary) }
                        // Nothing selected: the tab's tools over five fixed tabs, one tap between them.
                        // Only once a tab is tapped do its tools appear above it; tapping it again hides them.
                        toolTab?.let { t -> ToolBar(tabTree(t), toolPath, onPath = { toolPath = it }, label = t.label) }
                        if (finding) ToolSearch(
                            index = buildList {
                                ToolTab.entries.forEach { t ->
                                    if (t == ToolTab.FILTERS || t == ToolTab.VOICE) add(Found(t, emptyList(), null, t.label))
                                    fun walk(nodes: List<TNode>, path: List<Int>, crumb: String) {
                                        nodes.forEachIndexed { k, n ->
                                            val c = "$crumb › ${n.label}"
                                            add(Found(t, path + k, n, c))
                                            n.kids?.let { walk(it, path + k, c) }
                                        }
                                    }
                                    walk(unfoldMore(tabTree(t)), emptyList(), t.label)
                                }
                            },
                            onPick = { f ->
                                finding = false
                                val n = f.node
                                when {
                                    n == null && f.tab == ToolTab.FILTERS -> filterOpen = true
                                    n == null && f.tab == ToolTab.VOICE -> voiceOn = true
                                    n != null && (n.kids != null || n.slider != null || n.panel != null) -> { toolTab = f.tab; toolPath = f.path }
                                    n != null -> { toolTab = f.tab; toolPath = f.path.dropLast(1); n.action?.invoke() }
                                }
                            },
                            onClose = { finding = false },
                        )
                        ToolTabs(toolTab) { t ->
                            when (t) {
                                ToolTab.FILTERS -> { toolTab = null; filterOpen = true }
                                ToolTab.VOICE -> { toolTab = null; voiceOn = true }
                                ToolTab.ONVIDEO -> { toolTab = null; overlaysTab = "Live" }
                                ToolTab.ADJUST -> { toolTab = null; adjustTab = "Adjust"; adjustOpen = vm.adjustTarget() }
                                ToolTab.CUTOUT -> { toolTab = null; cutIdx = TimelineEdits.at(plan, pos).first; cutoutTab = "Auto" }
                                else -> { toolTab = if (toolTab == t) null else t }
                            }
                            toolPath = emptyList()
                        }
                    } else {
                        // Something selected: only its tools, its name on the left, ✕ back to the tabs.
                        ToolBar(toolTree(picked, seg), toolPath, onPath = { toolPath = it }, label = pickLabel(picked), onClose = { vm.pick(null) })
                    }
                } else if (!voiceOn && picked is TimelinePick.Clip && seg != null) {
                    val i = picked.index
                    val back = { clipTab = ClipTab.EDIT; active.pause() }
                    val cancel = {
                        panelFrom?.let { (n, _) -> if (s.steps.size > n) { vm.undoTo(n); vm.pick(TimelinePick.Clip(i)) } }
                        clipTab = ClipTab.EDIT
                        active.pause()
                    }
                    val applyAll: (() -> Unit)? = when (clipTab) {
                        ClipTab.SPEED -> { -> vm.change("Speed on every clip") { p -> ClipTools.speedAll(p, i) }; flash = "Speed on every clip" }
                        ClipTab.LOOK -> { -> vm.change("Look on every clip") { p -> ClipTools.colorAll(p, i) }; flash = "Look on every clip" }
                        else -> null
                    }
                    Column {
                    when (clipTab) {
                        ClipTab.SPEED -> SpeedPanel(
                            seg,
                            fromMs = panelFrom?.second,
                            onSpeed = { v -> vm.drag { ClipTools.speed(it, i, v) } },
                            onSpeedEnd = { vm.endDrag("Speed") },
                            onRamp = { r -> vm.change("Speed curve") { ClipTools.ramp(it, i, r) } },
                            onReverse = { vm.reverse(i) },
                            onFreeze = { vm.freeze() },
                            onMute = { vm.change(if (seg.volume == 0f) "Unmute" else "Mute") { TimelineEdits.volume(it, i, if (seg.volume == 0f) 1f else 0f) } },
                            onBack = back,
                            marks = s.rideTraces[seg.bit.momentId]?.marks.orEmpty(),
                            onPoints = { pts -> vm.drag { ClipTools.speedPoints(it, i, pts) } },
                            onPointsEnd = { vm.endDrag("Speed curve") },
                            onPointsSet = { label, pts -> vm.change(label) { ClipTools.speedPoints(it, i, pts) } },
                            playFraction = run {
                                val local = (pos - plan.startOf(i)).coerceAtLeast(0)
                                // Output time back to the part's own time, along the curve.
                                var src = 0f; var out = 0.0; val st = seg.steps; var prev = 0f
                                val total = Speed.outPerSource(seg.speed, st) * seg.sourceMs
                                for ((end, mult) in st) {
                                    val span = (end - prev) * seg.sourceMs / (seg.speed * mult)
                                    if (out + span >= local) { src = prev + ((local - out) / span * (end - prev)).toFloat(); break }
                                    out += span; prev = end; src = end
                                }
                                if (total <= 0) null else src
                            },
                        )
                        ClipTab.LOOK -> LookPanel(
                            seg.color,
                            onColor = { c -> vm.drag { ClipTools.color(it, i) { c } } },
                            onColorEnd = { label -> vm.endDrag(label) },
                            onPreset = { name, c -> vm.change("Look: $name") { ClipTools.color(it, i) { c } } },
                            onBack = back,
                        )
                        ClipTab.FRAME -> CropPanel(
                            seg,
                            onRotate = { vm.change("Rotate") { ClipTools.rotate(it, i) } },
                            onMirror = { vm.change("Mirror") { ClipTools.flip(it, i) } },
                            onPushIn = { vm.change("Slow push-in") { p -> ClipTools.reframe(ClipTools.reframe(ClipTools.clearFrame(p, i), i, 0), i, seg.durMs, dZoom = 0.25f) } },
                            onPunch = { vm.change("Punch-in") { ClipTools.punchIn(it, i) } },
                            onShape = { b -> vm.change(if (b == null) "No frame" else "Frame ${FrameBox.SHAPES.firstOrNull { it.second == b.aspect }?.first ?: ""}") { ClipTools.box(it, i, b) } },
                            onReset = { vm.change("Reset crop") { p -> ClipTools.clearFrame(p, i).let { q -> if (seg.flip) ClipTools.flip(q, i) else q }.let { q -> var r = q; repeat(((360 - seg.rotation) % 360) / 90) { r = ClipTools.rotate(r, i) }; r } } },
                            onBack = back,
                        )
                        ClipTab.TRIM -> TrimPanel(
                            seg,
                            cuts = EditSuggestions.cuts(plan).filter { it.index == i && it.key !in keptCuts },
                            onStart = { d -> vm.drag { TimelineEdits.trimStart(it, i, d) } },
                            onEnd = { d -> vm.drag { TimelineEdits.trimEnd(it, i, d) } },
                            onDragDone = { vm.endDrag("Trim") },
                            onUseAll = { vm.change("Use all") { TimelineEdits.useAll(it, i) } },
                            onCut = { c -> vm.change("Jump cut") { p -> EditSuggestions.cuts(p).firstOrNull { it.key == c.key }?.let { x -> EditSuggestions.apply(p, x) } ?: p } },
                            onCutAll = { vm.change("Jump cuts") { p -> EditSuggestions.applyAll(p, EditSuggestions.cuts(p).filter { it.index == i && it.key !in keptCuts }) } },
                        )
                        ClipTab.EDIT -> Unit
                    }
                    PanelActions(onCancel = cancel, onApplyAll = applyAll, onDone = back)
                    }
                } else if (voiceOn) {
                    VoicePanel(
                        s.takes,
                        s.recordingAt,
                        { pos },
                        allowed = micAllowed,
                        onAsk = { askMic.launch(android.Manifest.permission.RECORD_AUDIO) },
                        onStart = {
                            if (pos >= plan.totalMs - 200) seekTo(0)
                            preview.setLevel(0f)
                            vm.startTake(pos)
                            active.play()
                        },
                        onStop = { vm.stopTake(); active.pause(); preview.setLevel(1f) },
                        onDelete = { vm.deleteTake(it) },
                        onBack = { if (s.recordingAt != null) { vm.stopTake(); active.pause(); preview.setLevel(1f) }; voiceOn = false },
                    )
                }
            }
            Text(
                when {
                    cutAt != null -> "Tap a transition: the cut plays on a loop. Done when you like it."
                    filterOpen -> "Tap a filter: it shows on the video. It goes under every graphic."
                    s.pick == null -> "Tap the video to play, swipe it for another style. Drag a caption up or down to move the captions. Hold a block on the timeline to drag it. Pinch the timeline to zoom."
                    else -> when (s.pick) {
                        is TimelinePick.Clip -> "Drag the white edges to trim. Split cuts at the playhead."
                        is TimelinePick.Clips -> "Tap clips to add or take them out of the selection."
                        is TimelinePick.Layer -> "Drag the layer on the video to move it, pinch to resize. On the timeline, hold it and drag up to put it over the others."
                        is TimelinePick.Audio -> "A sound can run past its cut. Dip here and Full here shape its volume."
                        is TimelinePick.Text -> "Drag the text on the video to place it; pinch to size and turn."
                        else -> "Layers show as stills here; they play in the saved video."
                    }
                },
                style = RtType.caption,
                color = RtColors.TextTertiary,
            )
            s.toast?.let { Text(it, style = RtType.caption, color = RtColors.TextPrimary) }
        }
    }

        // ---- sheets over the editor
        val pickVideos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris -> if (uris.isNotEmpty()) vm.addPhoneVideos(uris) }
        val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.addSound(uri) }
        StudioSheet(addOpen, { addOpen = false }, "Add videos") {
            Text("They go in at the playhead.", style = RtType.caption, color = RtColors.TextSecondary)
            SheetRow("From your phone") { addOpen = false; pickVideos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
            SheetRow("From your rides and saved clips", "Find one by what you said") { addOpen = false; adding = AddWhat.CLIP }
            SheetRow("Over the video", "Picture in picture, at the playhead") { addOpen = false; adding = AddWhat.LAYER }
        }
        StudioSheet(soundOpen, { soundOpen = false }, "Add sound") {
            Text("Starts at the playhead, on its own row. Add as many as you like.", style = RtType.caption, color = RtColors.TextSecondary)
            SheetRow("Music or a sound from your phone") { soundOpen = false; pickSound.launch(arrayOf("audio/*")) }
            if (s.engineFiles.isNotEmpty() && plan.audio.none { it.kind == TrackKind.ENGINE }) {
                SheetRow("Engine sound from the second mic", "Lined up under every clip that has it") { soundOpen = false; vm.addEngine() }
            }
            SheetRow("A clip's own sound", "Tap the clip, then Detach sound: it can run past its cut") { soundOpen = false; flash = "Tap a clip, then Detach sound" }
            SheetRow("Volumes and the mix") { soundOpen = false; mixer = true }
        }
        noisePick?.let { (audioId, atMs, horn) ->
            val current = plan.audio.firstOrNull { it.id == audioId }?.noise?.get(atMs) ?: NoiseChoice.REDUCE
            StudioSheet(true, { noisePick = null }, if (horn) "Horn in the engine sound" else "Bump in the engine sound") {
                Text(
                    if (horn) "Turned down by default: its own pitches are taken out, the engine stays." else "Softened by default: the thud dips for a moment, the engine carries on.",
                    style = RtType.caption, color = RtColors.TextSecondary,
                )
                val options = if (horn) {
                    listOf(NoiseChoice.REDUCE to "Reduce horn", NoiseChoice.MUTE to "Mute the engine sound here", NoiseChoice.KEEP to "Keep it")
                } else {
                    listOf(NoiseChoice.REDUCE to "Soften bump", NoiseChoice.KEEP to "Keep it")
                }
                options.forEach { (choice, label) ->
                    SheetRow(label + if (choice == current) "  ✓" else "") { vm.noiseChoice(audioId, atMs, choice); noisePick = null }
                }
            }
        }
        MixerSheet(vm, s, plan, mixer, onMusic = { mixer = false; soundOpen = true }, onVoice = { mixer = false; voiceOn = true }) { mixer = false }
        StickersSheet(
            addSticker,
            onPick = { kind, text ->
                val sel = (s.pick as? TimelinePick.Sticker)?.id?.let { id -> plan.stickers.firstOrNull { it.id == id } }
                if (sel?.kind == StickerKind.EMOJI && kind == StickerKind.EMOJI) {
                    vm.change("Change emoji") { p -> p.copy(stickers = p.stickers.map { if (it.id == sel.id) it.copy(text = text) else it }) }
                } else {
                    vm.addSticker(kind, text)
                }
                addSticker = false
            },
            onDismiss = { addSticker = false },
        )
        HistorySheet(
            s.steps,
            plan.markers,
            historyOpen,
            onUndoTo = { vm.undoTo(it) },
            onSeek = { ms -> seekTo(ms); scope.launch { scroll.animateScrollTo(map.x(ms).roundToInt()) } },
            onDeleteMark = { id -> vm.change("Delete marker") { TrackEdits.deleteMarker(it, id) } },
            onDismiss = { historyOpen = false },
        )
        // Studio's suggestions: each jump cut it left in, to watch, cut or keep; or all at once.
        StudioSheet(cutsOpen, { cutsOpen = false }, title = "Studio suggests") {
            val all = EditSuggestions.cuts(plan).filter { it.key !in keptCuts }
            if (all.isEmpty()) {
                Text("Nothing left to suggest.", style = RtType.body, color = RtColors.TextSecondary, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                Text("Jump cuts: pauses, “umm”s and things said twice. Nothing is cut until you say so.", style = RtType.caption, color = RtColors.TextSecondary)
                Text(
                    if (all.size == 1) "Cut it" else "Cut all ${all.size}", style = RtType.button, color = RtColors.OnPrimary,
                    modifier = Modifier.padding(vertical = 6.dp).clip(RoundedCornerShape(20.dp)).background(RtColors.Primary)
                        .clickable(role = Role.Button) { vm.change("Jump cuts") { p -> EditSuggestions.applyAll(p, EditSuggestions.cuts(p).filter { it.key !in keptCuts }) }; flash = "Cut ${all.size}"; cutsOpen = false }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    all.forEach { c ->
                        val at = plan.startOf(c.index) + c.fromMs
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.why, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                                Text("At ${clock(at)} · clip ${c.index + 1}", style = RtType.caption, color = RtColors.TextSecondary)
                            }
                            Text("Play", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Play around it") { cutsOpen = false; seekTo((at - 1_200).coerceAtLeast(0)); active.play() }.padding(8.dp))
                            Text("Keep", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button) { keptCuts = keptCuts + c.key }.padding(8.dp))
                            Text("Cut", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clickable(role = Role.Button) { vm.change("Jump cut") { p -> EditSuggestions.cuts(p).firstOrNull { it.key == c.key }?.let { x -> EditSuggestions.apply(p, x) } ?: p } }.padding(8.dp))
                        }
                    }
                }
            }
        }
        if (typing) {
            val editingText = typingId?.let { id -> plan.texts.firstOrNull { it.id == id } }
            TextComposer(editingText, plan.vibe, onCancel = { typing = false }) { d ->
                typing = false
                fun styled(t: TextItem) = t.copy(look = d.look, font = d.font, color = d.color, size = d.size, align = d.align, animIn = d.anim, animOut = d.anim)
                when {
                    editingText == null -> if (d.text.isNotBlank()) vm.addText(d.text) { styled(it) }
                    d.text.isBlank() -> { vm.change("Delete text") { TimelineEdits.deleteText(it, editingText.id) }; vm.pick(null) }
                    else -> vm.change("Edit text") { p -> p.copy(texts = p.texts.map { if (it.id == editingText.id) styled(it).copy(text = d.text.trim()) else it }) }
                }
            }
        }
        StudioSheet(qualityOpen, { qualityOpen = false }, "Quality") {
            QualityPicker(s.quality, plan.totalMs, choices = qualityChoices, onPick = vm::setQuality)
        }
    }
    ask?.let { a ->
        var value by remember(a) {
            mutableStateOf(
                when (a) {
                    is TextAsk.EditText -> a.text
                    is TextAsk.EditCaption -> a.text
                    else -> ""
                },
            )
        }
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(when (a) { TextAsk.NewText -> "Text on the video"; TextAsk.NewCaption -> "New caption"; is TextAsk.EditText -> "Edit text"; is TextAsk.EditCaption -> "Edit caption" }) },
            text = {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    textStyle = RtType.body.copy(color = RtColors.TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = RtColors.Primary, unfocusedBorderColor = RtColors.Hairline, cursorColor = RtColors.Primary),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    when (a) {
                        TextAsk.NewText -> if (value.isNotBlank()) vm.addText(value)
                        TextAsk.NewCaption -> if (value.isNotBlank()) vm.addCaption(value)
                        is TextAsk.EditText -> vm.change("Edit text") { TimelineEdits.editText(it, a.id, value) }
                        is TextAsk.EditCaption -> vm.change("Edit caption") { TimelineEdits.caption(it, a.index, a.line, value) }
                    }
                    ask = null
                }) { Text("Done") }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Cancel") } },
        )
    }
    adding?.let { what ->
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris -> if (uris.isNotEmpty()) vm.addPhoneVideos(uris) }
        androidx.compose.ui.window.Dialog(onDismissRequest = { adding = null }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.SurfaceRaised).padding(14.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    when (what) {
                        AddWhat.LAYER -> "Layer over the video, at the playhead"
                        AddWhat.REPLACE -> "Replace the clip (same length)"
                        AddWhat.CLIP -> "Add at the playhead"
                    },
                    style = RtType.bodyStrong,
                    color = RtColors.TextPrimary,
                )
                Text("From your phone", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clickable(role = Role.Button) {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)); adding = null
                }.padding(vertical = 6.dp))
                var find by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = find,
                    onValueChange = { find = it },
                    placeholder = { Text("Find what you said…", style = RtType.body, color = RtColors.TextTertiary) },
                    singleLine = true,
                    textStyle = RtType.body.copy(color = RtColors.TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = RtColors.Primary, unfocusedBorderColor = RtColors.Hairline, cursorColor = RtColors.Primary),
                    modifier = Modifier.fillMaxWidth(),
                )
                val list = if (what == AddWhat.LAYER) vm.insertable() + vm.layerable() else vm.insertable()
                list.distinctBy { it.id }.filter { find.isBlank() || ClipSearch.matches(find, it.lines.joinToString(" ") { l -> l.text }) }.take(50).forEach { b ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) {
                            when (what) {
                                AddWhat.LAYER -> vm.addLayer(b, LayerPreset.CORNER)
                                AddWhat.REPLACE -> (s.pick as? TimelinePick.Clip)?.let { vm.replace(it.index, b) }
                                AddWhat.CLIP -> vm.insert(b)
                            }
                            adding = null
                        }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(s.thumbs[b.momentId], Modifier.size(width = 36.dp, height = 48.dp).clip(RoundedCornerShape(6.dp)))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.lines.joinToString(" ") { it.text }.ifBlank { "Riding · ${Units.kmhText(b.speedKmh)}" }, style = RtType.body, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(b.fromRide, b.source?.takeIf { b.fromRide == null }?.let { "Phone" }, if (b.camera == "back") "Road" else null, String.format(Locale.US, "%.1f s", (b.outMs - b.inMs) / 1000.0)).joinToString(" · "), style = RtType.caption, color = RtColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
    if (styleOpen) {
        val nav = com.ridetrack.app.ui.nav.LocalNavigate.current
        StylePicker(vm, s, onAll = { nav(com.ridetrack.app.ui.nav.Routes.STYLES) }, timeline = true) { styleOpen = false }
    }
    if (discard) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text("Discard your changes?") },
            text = { Text("The Reel stays as it was.") },
            confirmButton = { TextButton(onClick = { discard = false; vm.closeEdit() }) { Text("Discard", color = RtColors.Error) } },
            dismissButton = { TextButton(onClick = { discard = false }) { Text("Keep editing") } },
        )
    }
}
