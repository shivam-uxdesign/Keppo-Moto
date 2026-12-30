package com.ridetrack.app.studio

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent

import androidx.compose.foundation.layout.wrapContentHeight

import androidx.compose.ui.draw.clipToBounds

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
import androidx.compose.material.icons.rounded.Cameraswitch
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
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.asComposeRenderEffect

/** What a text dialog is for. */

/** Which list of clips the add dialog is for. */
internal enum class AddWhat { CLIP, LAYER, REPLACE }

/** The selected clip's tool groups. */
internal enum class ClipTab { EDIT, SPEED, VOLUME, FRAME, SLIP, CAMS }

/** What the transport bar's ◆ does for the selected item: [add] a point at the playhead, hold to [clear] them. */
internal class PointTool(val name: String, val keyed: Boolean, val add: () -> Unit, val clear: () -> Unit)

/** One frame at 30 fps. */
internal const val FRAME_MS = 33L
/** How many layers play their video in the preview at once (the top ones); more show a still. */
internal const val MAX_LAYER_VIDEOS = 3
/** A playing layer drifting this far from the edit jumps back in step. */
internal const val LAYER_DRIFT_MS = 250L
/** A timeline row's height. */
internal val ROW = 44.dp

/** The clips row's height, and a clip's square while clips are being reordered. */
internal val CLIP_ROW = 64.dp
internal val SQUARE = 58.dp

/** Clips being reordered: which (a side-by-side group), the one held, where the finger started (row x) and how far it went. */
internal data class Reorder(val group: Set<Int>, val held: Int, val holdX: Float, val dx: Float)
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
    // The clips' pictures; again after each change (a piece laid out its own way gets its own once made).
    var files by remember { mutableStateOf(vm.previewFiles()) }
    // Moments filmed from both cameras (the Cameras tool shows for their pieces).
    val duals = remember(s.timelineVersion) { vm.duals() }
    // The Cameras card: the layout being changed (piece, layout, ms into its clip where), saved once it rests.
    var camsEdit by remember { mutableStateOf<Triple<Int, com.ridetrack.app.moments.DualLayout, Long>?>(null) }
    LaunchedEffect(camsEdit) {
        val (ci, l, at) = camsEdit ?: return@LaunchedEffect
        delay(450)
        vm.change("Cameras") { StudioCams.set(it, ci, l, at) }
        camsEdit = null
    }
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
    // What's open: one card, sheet or panel at a time (EditorPanel). The names below are views onto it.
    val open = remember { mutableStateOf<EditorPanel?>(null) }
    var adding by open.slot({ (it as? EditorPanel.Adding)?.what }) { EditorPanel.Adding(it) }
    /** A horn or bump tapped on the engine row: (sound item, where it starts in the source, horn?). */
    var noisePick by remember { mutableStateOf<Triple<String, Long, Boolean>?>(null) }
    // The Reel card (quality, safe zones, history): its tab; null = closed.
    var reelTab by open.slot({ (it as? EditorPanel.Reel)?.tab }) { EditorPanel.Reel(it) }
    var pausesAll by remember { mutableStateOf(false) }
    var noThanks by remember { mutableStateOf<Vibe?>(null) }
    var clipTab by remember { mutableStateOf(ClipTab.EDIT) }
    var speedTab by remember { mutableStateOf("Steady") }
    var cropTab by remember { mutableStateOf("Frame") }
    /** A tab's tool that picks the clip under the playhead and opens straight onto its panel. */
    var pendingTab by remember { mutableStateOf<ClipTab?>(null) }
    // 4K and 60 fps only when every clip allows them (asked once, when the sheet first opens).
    var qualityChoices by remember { mutableStateOf(false to false) }
    LaunchedEffect(reelTab != null) { if (reelTab != null) qualityChoices = vm.exportChoices() }
    /** Where the edit history stood when a clip panel opened (✕ goes back to it), and the clip's length then. */
    var panelFrom by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var addSticker by open.flag(EditorPanel.Sticker)
    var captionsOpen by open.flag(EditorPanel.Captions)
    var discard by remember { mutableStateOf(false) }
    var styleOpen by open.flag(EditorPanel.Style)
    var styleTab by remember { mutableStateOf("Styles") }
    val pickSoundFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.addSound(uri) }
    var addTabNow by remember { mutableStateOf("Clips") }
    var filterOpen by open.flag(EditorPanel.Filters)
    // "Ask Studio to change it": open while typing (the timeline hides, so the video fills what's left above the keyboard).
    var asking by open.flag(EditorPanel.Ask)
    // Tool search (🔍 in the top bar): every tool by name, straight to it.
    var finding by open.flag(EditorPanel.Search)
    // A tool's half card over the lower half (which card, which tab); "Apply to track" for text.
    // A text the Text tool just made: closed empty, it goes without a trace.
    var newText by remember { mutableStateOf<String?>(null) }
    var card by open.slot({ (it as? EditorPanel.Card)?.let { c -> c.name to c.tab } }) { EditorPanel.Card(it.first, it.second) }
    var trackAll by remember { mutableStateOf(false) }
    LaunchedEffect(s.pick) {
        // A card for the selected item follows the selection to another of its kind, else closes.
        val c = card?.first
        val p = s.pick
        val fits = when (c) {
            null -> true
            "Text" -> p is TimelinePick.Text
            "Transform" -> p is TimelinePick.Text || p is TimelinePick.Sticker || p is TimelinePick.Layer
            "Volume" -> p is TimelinePick.Layer || p is TimelinePick.Audio
            else -> p is TimelinePick.Layer
        }
        if (!fits) card = null
        newText?.let { id -> if (s.pick != TimelinePick.Text(id)) { vm.dropBlankText(id); newText = null } }
    }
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
    /** Custom: the clip's picture at the playhead (drawn on in the video's place), when, and the box drawn. */
    /** Finding the rider, per clip (by its segment). */
    val cutWork = remember { androidx.compose.runtime.mutableStateMapOf<Int, CutoutWork>() }
    /** Bumped when a clip's masks are made, so the preview picks them up. */
    var maskVersion by remember { mutableIntStateOf(0) }
    // Selecting another adjustment block while the card is open: the card follows it.
    // A per-item card follows the selection: another block, another clip.
    LaunchedEffect(s.pick) {
        val p = s.pick
        val t = adjustOpen
        if (p is TimelinePick.Adjust && (t is AdjustTarget.Item || t is AdjustTarget.New)) adjustOpen = AdjustTarget.Item(p.id)
        if (p is TimelinePick.Clip && t is AdjustTarget.Clip) adjustOpen = AdjustTarget.Clip(p.index)
        if (p is TimelinePick.Layer && t is AdjustTarget.Layer) adjustOpen = AdjustTarget.Layer(p.id)
        if (p is TimelinePick.Clip && cutoutTab != null) cutIdx = p.index
    }
    var askReply by remember { mutableStateOf<String?>(null) }
    var askIdeas by remember { mutableStateOf(false) }
    // Studio's suggestions (jump cuts it left in), and the ones the rider said to keep.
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
    var captionTab by remember { mutableStateOf(CaptionTab.LOOK) }
    var captionLine by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var voiceOn by open.flag(EditorPanel.Voice)
    // Which parents are open in the tool bar (indices down the tree); back to the top on a new selection.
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
    /** A selected block's edge being dragged: moved by ms, pulled onto the same targets as a moving block. */
    val edgeTrim = EdgeTrim(
        drag = { pick, start, ms, dir, fast ->
            var at: Long? = null
            vm.drag { p ->
                val e0 = Edges.at(p, pick, start)
                if (e0 == null) p else {
                    val raw = e0 + ms
                    val hit = if (fast || dir == 0) null else blockSnap(raw, 0, dir)
                    at = hit?.second
                    Edges.trim(p, pick, start, (hit?.first ?: raw) - e0)
                }
            }
            at
        },
        end = { vm.endDrag("Trim") },
    )
    var trimSnap by remember { mutableStateOf<Long?>(null) }
    var reorder by remember { mutableStateOf<Reorder?>(null) }
    /** Each segment's box on the clips row (x, width), for finding the clip under a hold. */
    val clipBoxes = remember { HashMap<Int, Pair<Float, Float>>() }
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
    // The bottom bar's open group (Look, Graphics, Sound), or null for the five.
    var toolGroup by remember { mutableStateOf<ToolGroup?>(null) }
    // Where each of the stack's rows sits in the timeline (px from its top), to keep the one being edited in view.
    val rowY = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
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
        val uri = StudioCams.uriFor(files, cs) ?: return null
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
                t.cover() < 0.02f -> CutoutWork(false, note = "Nothing found in front on this clip.")
                else -> CutoutWork(false, note = "Found it.")
            }
            // Edited on meanwhile: say it's done.
            if (cutoutTab == null) flash = if (t != null && t.cover() >= 0.02f) "Cutout ready" else "Cutout: nothing found in front"
            t?.let(then)
        }
    }

    // Pictures on the timeline's blocks: the cut-out rider, ride cards, callouts, the live design.
    // Drawn on their own StudioArt, one after another, away from the main thread.
    val thumbArt = remember(s.options.accent) { StudioArt(context, w = 540, h = 960, accentOverride = s.options.accent) }
    val cutStillKeys = (s.timeline?.segments ?: emptyList()).mapIndexedNotNull { k, sg ->
        (sg as? ClipSegment)?.takeIf { it.cutout != null && CutoutMasks.fits(it) }?.let { cs -> Triple(k, cs.bit.momentId, (Cutouts.span(cs)?.first ?: cs.inMs)) }
    }
    val cutStills by produceState(emptyMap<Int, EditorThumbs.CutStill>(), cutStillKeys, maskVersion) {
        val out = mutableMapOf<Int, EditorThumbs.CutStill>()
        cutStillKeys.forEach { (k, _, ms) ->
            val src = cutSource(k) ?: return@forEach
            val st = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { EditorThumbs.cutStill(context, src.first, ms, cutMasks(k)) }
            if (st != null) { out[k] = st; value = out.toMap() }
        }
        value = out.toMap()
    }
    // Videos on top: their clip's still, small.
    val layerFiles = (s.timeline?.layers ?: emptyList()).mapNotNull { l -> s.thumbs[l.bit.momentId]?.let { l.bit.momentId to it } }.toMap()
    val layerThumbs by produceState(emptyMap<String, androidx.compose.ui.graphics.ImageBitmap>(), layerFiles) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            layerFiles.mapNotNull { (id, f) ->
                runCatching { android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull()?.let { id to it }
            }.toMap()
        }
    }
    val riderThumbs = remember(cutStills) { cutStills.mapValues { (_, st) -> EditorThumbs.rider(st).asImageBitmap() } }
    val thumbPlan = s.timeline
    val overlayThumbs by produceState(emptyMap<String, androidx.compose.ui.graphics.ImageBitmap>(), thumbPlan?.stickers, s.options.live, s.options.liveFields, thumbArt) {
        val tp = thumbPlan ?: return@produceState
        val inp = vm.overlayInput(tp)
        val out = mutableMapOf<String, androidx.compose.ui.graphics.ImageBitmap>()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            s.options.live?.let { l ->
                val cs = tp.segments.filterIsInstance<ClipSegment>().firstOrNull { !it.tail }
                val mo = cs?.let { c -> inp?.momentAt?.invoke(c.bit.momentId, c.bit.atMillis - c.bit.inMs + c.inMs + c.sourceMs / 2) }
                mo?.let { EditorThumbs.live(thumbArt, it, s.options.liveFields, l) }?.let { out["live"] = it.asImageBitmap() }
            }
            tp.stickers.forEach { st ->
                val b = if (st.kind == StickerKind.CARD) inp?.shareCard?.let { EditorThumbs.card(thumbArt, st, it) } else if (st.kind == StickerKind.EMOJI) null else EditorThumbs.sticker(thumbArt, st, tp.vibe)
                b?.let { out[st.id] = it.asImageBitmap() }
            }
        }
        value = out
    }

    DisposableEffect(Unit) {
        val l = object : Player.Listener { override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying } }
        preview.player.addListener(l)
        onDispose { preview.player.removeListener(l); preview.release() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { active.pause() }
    // A change (not mid-drag): play the new edit from where the playhead is.
    LaunchedEffect(s.timelineVersion) {
        files = vm.previewFiles()
        preview.load(current, files, pos)
    }
    // The sound tracks besides the clips' own, mixed in the background once edits settle (the last mix plays meanwhile).
    LaunchedEffect(s.timelineVersion, s.takes, s.musicUri) {
        delay(600)
        preview.setSound(vm.previewSound(current))
    }
    // Clips with Audio FX: their sound made as the video will have it (worked out first if needed).
    LaunchedEffect(s.timelineVersion) {
        delay(600)
        val (f, segs) = vm.previewFxSound(current)
        preview.setFxSound(f, segs)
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
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // The text card closes: the typing becomes one step; a new text left empty goes; the text stays selected.
    fun closeText() {
        keyboard?.hide()
        vm.endDrag("Type text")
        newText?.let { vm.dropBlankText(it) }
        newText = null
        card = null
    }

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
        val cardOpen = card != null || overlaysTab != null || captionsOpen || adjustOpen != null || soundCard != null || cutoutTab != null ||
            styleOpen || filterOpen || voiceOn || adding != null || asking || cutsOpen || reelTab != null || finding ||
            (clipTab != ClipTab.EDIT && s.pick is TimelinePick.Clip)
        val clipStarts = remember(plan) { TimelineEdits.starts(plan) }
        val cardScrub = CardScrub(playing, { if (playing) active.pause() else active.play() }, { pos }, plan.totalMs, clipStarts, ::seekTo)
        // ---- the text card's top: Same for every text, Done (the K card has no header)
        if (card?.first == "Text" && s.pick is TimelinePick.Text) Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Checkbox) { trackAll = !trackAll }.padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Checkbox(trackAll, onCheckedChange = null, colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = RtColors.Primary))
                Text("Same for every text", style = RtType.caption, color = RtColors.TextSecondary)
            }
            Spacer(Modifier.weight(1f))
            Text("Done", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { closeText() }.padding(horizontal = 14.dp, vertical = 12.dp))
        }
        // ---- top bar: close, search, the Reel card, Save
        val cuts = remember(plan) { EditSuggestions.cuts(plan) }.filter { it.key !in keptCuts }
        // The style's "title behind you": look for the rider on the first clip, then offer it in Ask.
        val behindOffer = remember(plan) { StyleCutouts.offer(plan) }
        var behindFound by remember { mutableStateOf<Int?>(null) }
        LaunchedEffect(behindOffer?.first) {
            val i = behindOffer?.first ?: return@LaunchedEffect
            findRider(i) { t -> if (t.cover() >= 0.02f) { behindFound = i; flash = "Studio suggests: the title behind you · in Ask" } }
        }
        if (!cardOpen && viewP.value > 0f) Row(Modifier.shareOfHeight { viewP.value }.graphicsLayer { alpha = ((viewP.value - 0.3f) / 0.7f).coerceIn(0f, 1f) }.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIcon(Icons.Rounded.Close, "Close the editor") { close() }
            Spacer(Modifier.weight(1f))
            RoundIcon(Icons.Rounded.Search, "Find a tool") { goView(true); asking = false; filterOpen = false; cutAt = null; voiceOn = false; vm.pick(null); finding = true }
            RoundIcon(Icons.Rounded.MoreHoriz, "Quality, safe zones, history") { reelTab = "Quality" }
            Text(
                "Save", style = RtType.button, color = RtColors.OnPrimary,
                modifier = Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(RtColors.Primary)
                    .clickable(role = Role.Button, onClickLabel = "Save and go back") { active.pause(); vm.saveEdit() }.padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }

        // ---- preview: tap plays, swipe sideways for another style, hold to see it before, up and down change view
        val swipesOk = rememberUpdatedState(s.pick == null && !cardOpen)
        val viewTravelPx = with(density) { 240.dp.toPx() }
        val textK = card?.first == "Text" && s.pick is TimelinePick.Text
        val screenW = LocalConfiguration.current.screenWidthDp.dp
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(if (textK) Modifier.clipToBounds() else Modifier), contentAlignment = if (textK) Alignment.TopCenter else Alignment.Center) {
            val slotH = maxHeight
            val kH = maxOf(slotH, screenW * 0.6f * 16f / 9f)
            val panText = (s.pick as? TimelinePick.Text)?.let { tp -> plan.texts.firstOrNull { it.id == tp.id } }
            val pan = if (textK && panText != null) ((kH * panText.y) + 56.dp - slotH).coerceIn(0.dp, kH - slotH) else 0.dp
            val panPx by androidx.compose.animation.core.animateFloatAsState(with(density) { pan.toPx() }, androidx.compose.animation.core.tween(220), label = "pan")
            BoxWithConstraints(
                (if (textK) Modifier.wrapContentHeight(Alignment.Top, unbounded = true).requiredHeight(kH).graphicsLayer { translationY = -panPx } else Modifier.fillMaxHeight()).aspectRatio(9f / 16f).clip(RoundedCornerShape((16f * viewP.value).dp)).background(Color.Black)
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
                        val c = (plan.segments.getOrNull(ci) as? ClipSegment)?.takeIf { CutoutMasks.shows(it) }
                        val t = c?.let { cutMasks(ci) }
                        val clipMs = c?.let { it.inMs + cl * it.sourceMs / it.durMs.coerceAtLeast(1) } ?: 0L
                        if (c == null || t == null || !Cutouts.activeAt(c, clipMs)) null else CutoutMasks.frame(c.cutout!!, t, clipMs, t.w, t.h, 0, false)?.let { f -> Triple(c.cutout, f.bytes, f.w to f.h) }
                    }
                }
                val cutBitmap = remember(cutNow?.second) { cutNow?.let { (_, b, wh) -> CutoutPreview.bitmap(wh.first, wh.second, b) } }
                /** Where the mask goes on the preview: filled in, then moved as the camera moves the clip. */
                fun cutMaskMatrix(mb: android.graphics.Bitmap, w: Float, h: Float): android.graphics.Matrix {
                    val x = camXf(w, h)
                    return CutoutPreview.fill(mb.width, mb.height, w, h).apply {
                        postTranslate(-w / 2, -h / 2); postScale(x[0], x[1]); postRotate(x[4]); postTranslate(w / 2 + x[2], h / 2 + x[3])
                    }
                }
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
                    // Both cameras, while the piece's picture is still being made: the two cameras
                    // live in its layout, so the preview shows them straight away (the made picture
                    // takes over once ready; speed curves, crop and cutout show then).
                    val camsWait by remember(plan, files, duals) {
                        derivedStateOf(structuralEqualityPolicy()) {
                            val (k, _) = TimelineEdits.at(plan, pos)
                            (plan.segments.getOrNull(k) as? ClipSegment)?.takeIf { !it.tail && it.reverse == null && it.bit.momentId in duals && !StudioCams.ready(files, it) }?.let { k to it }
                        }
                    }
                    if (clipTab != ClipTab.CAMS) camsWait?.let { (k, wc) ->
                        val main = remember(wc.bit.momentId) { vm.momentFile(wc.bit.momentId) }
                        if (main != null) {
                            val base = remember(wc.bit.momentId) { com.ridetrack.app.moments.DualLayout.read(main) }
                            androidx.compose.runtime.key(wc.bit.momentId) {
                                CamsLive(main, wc, plan.startOf(k), wc.cams ?: base, StudioCams.points(wc, base), StudioCams.shape(wc.camsKeys), { pos }, active, onChange = {}, editable = false)
                            }
                        }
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
                // Layers where they'll be. The top few play their video; more than that show a
                // still, so the preview stays smooth.
                val showing by remember(plan) {
                    derivedStateOf(structuralEqualityPolicy()) {
                        val order = plan.rows.map { it.id }
                        plan.layers.filter { !it.hidden && pos in it.startMs until it.endMs }.sortedBy { -order.indexOf(it.row) }
                    }
                }
                // One piece of the stack: these drawn rows (and the clip's own graphics / captions).
                @Composable
                fun Graphics(parts: ReelOverlay.Parts) {
                    val oin = overlayIn ?: return
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val (oi, ol) = TimelineEdits.at(shown, pos)
                        val seg = shown.segments.getOrNull(oi) ?: return@Canvas
                        val live = (seg as? ClipSegment)?.let { ReelOverlay.liveAt(oin, it, ol, seg.durMs) } ?: ReelOverlay.Live(-1, "", null)
                        drawIntoCanvas { c ->
                            val nc = c.nativeCanvas
                            nc.save()
                            nc.scale(size.width / art.w, size.height / art.h)
                            ReelOverlay.draw(nc, art, shown, oi, ol, seg.durMs, oin, live, ReelOverlay.voiceLines(oin, shown, oi, seg.durMs), parts = parts)
                            nc.restore()
                        }
                    }
                }
                @Composable
                fun Layers(row: String) {
                    showing.forEachIndexed { n, l ->
                        if (l.row != row) return@forEachIndexed
                        androidx.compose.runtime.key(l.id) {
                            LayerPreview(
                                vm, s, l, { pos }, active, files[l.bit.momentId] ?: l.bit.source?.let(android.net.Uri::parse), boxW.value, boxH.value,
                                selected = (s.pick as? TimelinePick.Layer)?.id == l.id,
                                play = n >= showing.size - MAX_LAYER_VIDEOS,
                            )
                        }
                    }
                }
                val backToFront = remember(shown) { shown.rows.asReversed() }
                val behindIds = remember(shown) { Stack.behind(shown) }
                // Behind the rider: those rows, with the rider (the mask, where the camera puts it) cut out of them.
                if (cutBitmap != null && behindIds.isNotEmpty()) {
                    Box(
                        Modifier.fillMaxSize()
                            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val mb = cutBitmap
                                if (mb != null) drawIntoCanvas { c -> c.nativeCanvas.drawBitmap(mb, cutMaskMatrix(mb, size.width, size.height), CutoutPreview.punch(cutNow?.first?.soft ?: 0f)) }
                            },
                    ) {
                        for (band in Stack.bands(backToFront.filter { it.id in behindIds })) {
                            if (band.layer != null) Layers(band.layer) else Graphics(ReelOverlay.Parts(false, { it.id in band.ids }, false))
                        }
                    }
                }
                // The clip's own graphics, then the rows in front of the rider, back to front.
                Graphics(ReelOverlay.Parts(true, null, false))
                val front = if (cutBitmap != null) backToFront.filter { it.id !in behindIds } else backToFront
                for (band in Stack.bands(front)) {
                    if (band.layer != null) Layers(band.layer) else Graphics(ReelOverlay.Parts(false, { it.id in band.ids }, false))
                }
                // The captions: in front of everything.
                Graphics(ReelOverlay.Parts(false, null, true))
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
                textsHere.forEach { t0 ->
                    // With points it moves: drawn (and dragged) where it is now; a move sets the point here.
                    val t = if (t0.keys.isEmpty()) t0 else ItemPoints.text(t0, pos - t0.startMs)
                    val selected = (s.pick as? TimelinePick.Text)?.id == t.id
                    Placed(
                        t.x, t.y, t.size, t.rotation, selected,
                        onSelect = { vm.pick(TimelinePick.Text(t.id)) },
                        onDone = { dx, dy, z, r -> vm.change("Move text") { p -> ItemPoints.editText(p, t.id, pos) { k -> k.copy(x = k.x + dx, y = k.y + dy, size = k.size * z, rotation = k.rotation + r) } } },
                        ySnaps = listOf(plan.captionLook.y ?: Tok.CAPTION_Y, Tok.TOP_SAFE, Tok.BOTTOM_SAFE),
                        knob = true,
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
                stickersHere.forEach { st0 ->
                    val st = if (st0.keys.isEmpty()) st0 else ItemPoints.sticker(st0, pos - st0.startMs)
                    val selected = (s.pick as? TimelinePick.Sticker)?.id == st.id
                    Placed(
                        st.x, st.y, st.size, st.rotation, selected,
                        onSelect = { vm.pick(TimelinePick.Sticker(st.id)) },
                        onDone = { dx, dy, z, r -> vm.change("Move sticker") { p -> ItemPoints.editSticker(p, st.id, pos) { k -> k.copy(x = k.x + dx, y = k.y + dy, size = k.size * z, rotation = k.rotation + r) } } },
                    ) {
                        StickerPreview(st, hidden = true, selected = selected, unit = boxW.value / 540f)
                    }
                }
                if (safe) SafeZones()
                val clipSel = (s.pick as? TimelinePick.Clip)?.let { p -> (plan.segments.getOrNull(p.index) as? ClipSegment)?.takeIf { !it.tail }?.let { p.index to it } }
                // Cameras: the piece's two cameras live, as laid out; drag to change it.
                if (clipSel != null && clipTab == ClipTab.CAMS) {
                    val (ci, cs) = clipSel
                    val main = remember(cs.bit.momentId) { vm.momentFile(cs.bit.momentId) }
                    if (main != null && cs.bit.momentId in duals) {
                        val base = remember(cs.bit.momentId) { com.ridetrack.app.moments.DualLayout.read(main) }
                        val points = StudioCams.points(cs, base)
                        val at = StudioCams.clipMs(cs, pos - plan.startOf(ci))
                        val editing = camsEdit?.takeIf { it.first == ci }
                        val shown = editing?.second ?: if (cs.camsKeys.isNotEmpty()) com.ridetrack.app.moments.DualMotion.layoutAt(points, at) else cs.cams ?: base
                        // Moving between points while playing (or between them); still while being changed.
                        CamsLive(
                            main, cs, plan.startOf(ci), shown, points, StudioCams.shape(cs.camsKeys), { pos }, active,
                            onChange = { l -> camsEdit = Triple(ci, l, StudioCams.clipMs(cs, pos - plan.startOf(ci))) },
                            still = editing != null || (!playing && StudioCams.keyNear(cs, at) != null),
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
                                    // With crop points, the point at the playhead; else one crop for the whole clip.
                                    val moves = ClipTools.moving(cs)
                                    val local = if (moves) (pos - plan.startOf(ci)).coerceIn(0, cs.durMs) else 0L
                                    val here = ClipTools.frameAt(cs, local)
                                    // Pinch out past the picture's edge to make the video smaller (it sits on dark).
                                    val z = (here.zoom * c.z).coerceIn(ClipTools.MIN_ZOOM, 3f)
                                    val room = ClipTools.room(z, cs.box != null || z < 1f)
                                    val dx = if (room > 0f) -c.x / (wPx * room) else 0f
                                    val dy = if (room > 0f) -c.y / (hPx * room) else 0f
                                    val turns = Math.floorMod((c.r / 90f).roundToInt(), 4)
                                    vm.change("Crop") { p ->
                                        var q = if (moves) ClipTools.reframe(p, ci, local, dZoom = z - here.zoom, dx = dx, dy = dy, byHand = true)
                                        else ClipTools.reframe(p, ci, 0, dZoom = z - here.zoom, dx = dx, dy = dy, fixed = true)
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
                // Custom cutout: the video becomes the canvas for the box.
                s.recordingAt?.let { RecordingPill({ pos }, it, Modifier.align(Alignment.TopCenter).padding(top = 10.dp)) }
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
            }
        }
        // ---- transport: play, the time, split, undo (hold: history) and redo
        // A full card shows its own play and time (its scrub bar): not twice.
        val cardPlays = !finding && !asking && reelTab == null &&
            ((card != null && s.pick is TimelinePick.Text) || card?.first == "Transform" || overlaysTab != null || styleOpen || filterOpen || adding != null || cutsOpen)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!cardPlays) SmallIcon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play") { if (playing) active.pause() else active.play() }
            // ◆: a point at the playhead for what's selected; hold to clear its points. A video on
            // top, text or an overlay: where it is. A clip: its layout with Cameras open, else its sound's level. A sound: its level.
            val pointFor: PointTool? = when (val p = s.pick) {
                is TimelinePick.Layer -> plan.layers.firstOrNull { it.id == p.id }?.takeIf { pos in it.startMs..it.endMs }?.let { l ->
                    PointTool(
                        "Movement point", l.keys.isNotEmpty(),
                        add = { vm.change("Layer move point") { TrackEdits.addKey(it, l.id, pos) }; flash = "Movement point at ${clock(pos)} · move it on the video" },
                        clear = { vm.change("Clear moves") { TrackEdits.clearKeys(it, l.id) }; flash = "Movement points cleared" },
                    )
                }
                is TimelinePick.Clip -> (plan.segments.getOrNull(p.index) as? ClipSegment)?.takeIf { !it.tail }?.let { cs ->
                    val i = p.index
                    val local = pos - plan.startOf(i)
                    when {
                        local !in 0..cs.durMs -> null
                        clipTab == ClipTab.FRAME -> PointTool(
                            "Crop point", ClipTools.moving(cs),
                            add = { vm.change("Crop point") { ClipTools.addFramePoint(it, i, local) }; flash = "Crop point at ${clock(pos)} · pinch and drag the video to set it" },
                            clear = { vm.change("Clear crop points") { ClipTools.clearFramePoints(it, i) }; flash = "Crop points cleared · the crop stays as at the first" },
                        )
                        clipTab == ClipTab.CAMS -> PointTool(
                            "Layout point", cs.camsKeys.isNotEmpty(),
                            add = {
                                val base = vm.momentFile(cs.bit.momentId)?.let { com.ridetrack.app.moments.DualLayout.read(it) } ?: com.ridetrack.app.moments.DualLayout()
                                vm.change("Layout point") { StudioCams.addKey(it, i, StudioCams.clipMs(cs, local), base) }
                                flash = "Layout point at ${clock(pos)} · change the layout to set it"
                            },
                            clear = { vm.change("Clear layout points") { StudioCams.clearKeys(it, i) }; flash = "Layout points cleared" },
                        )
                        else -> PointTool(
                            "Volume point", cs.curve.isNotEmpty(),
                            add = { vm.change("Volume point") { TimelineEdits.addClipPoint(it, i, local, VolumeCurve.at(cs.curve, local)) }; flash = "Volume point at ${clock(pos)} · drag it in Volume" },
                            clear = { vm.change("Clear volume points") { TimelineEdits.clearClipCurve(it, i) }; flash = "Volume points cleared" },
                        )
                    }
                }
                is TimelinePick.Adjust -> plan.adjusts.firstOrNull { it.id == p.id }?.takeIf { pos in it.startMs..it.endMs }?.let { b ->
                    PointTool(
                        "Adjust point", b.keys.isNotEmpty(),
                        add = { vm.change("Adjust point") { Adjusts.addKey(it, b.id, pos) }; flash = "Adjust point at ${clock(pos)} · change the look in Edit to set it" },
                        clear = { vm.change("Clear adjust points") { Adjusts.clearKeys(it, b.id) }; flash = "Adjust points cleared · the look stays as at the first" },
                    )
                }
                is TimelinePick.Text -> plan.texts.firstOrNull { it.id == p.id }?.takeIf { pos in it.startMs..it.endMs }?.let { t ->
                    PointTool(
                        "Text point", t.keys.isNotEmpty(),
                        add = { vm.change("Text point") { ItemPoints.addTextKey(it, t.id, pos) }; flash = "Text point at ${clock(pos)} · move, size, turn or fade it to set it" },
                        clear = { vm.change("Clear text points") { ItemPoints.clearText(it, t.id) }; flash = "Text points cleared" },
                    )
                }
                is TimelinePick.Sticker -> plan.stickers.firstOrNull { it.id == p.id }?.takeIf { pos in it.startMs..it.endMs }?.let { st ->
                    PointTool(
                        "Overlay point", st.keys.isNotEmpty(),
                        add = { vm.change("Overlay point") { ItemPoints.addStickerKey(it, st.id, pos) }; flash = "Overlay point at ${clock(pos)} · move, size or turn it to set it" },
                        clear = { vm.change("Clear overlay points") { ItemPoints.clearSticker(it, st.id) }; flash = "Overlay points cleared" },
                    )
                }
                is TimelinePick.Audio -> plan.audio.firstOrNull { it.id == p.id }?.takeIf { pos in it.startMs..it.startMs + it.durMs }?.let { a ->
                    val local = pos - a.startMs
                    PointTool(
                        "Volume point", a.curve.isNotEmpty(),
                        add = { vm.change("Volume point") { TrackEdits.addVolumePoint(it, a.id, local, VolumeCurve.at(a.curve, local), Ease.SMOOTH) }; flash = "Volume point at ${clock(pos)} · drag it in Volume" },
                        clear = { vm.change("Clear volume points") { TrackEdits.clearCurve(it, a.id) }; flash = "Volume points cleared" },
                    )
                }
                else -> null
            }
            pointFor?.let { pt ->
                Box(
                    Modifier.size(40.dp).clip(CircleShape).combinedClickable(
                        role = Role.Button, onClickLabel = "${pt.name} here", onLongClickLabel = "Clear ${pt.name.lowercase()}s",
                        onLongClick = { if (pt.keyed) { tick(); pt.clear() } },
                    ) { tick(); pt.add() },
                    contentAlignment = Alignment.Center,
                ) { Text("◆", style = RtType.bodyStrong, color = if (pt.keyed) RtColors.Primary else RtColors.TextPrimary) }
            }
            if (cardPlays) Spacer(Modifier.weight(1f)) else TimeLabel({ pos }, plan.totalMs, Modifier.weight(1f))
            // Undo; hold it for the history.
            Box(
                Modifier.size(40.dp).clip(CircleShape).combinedClickable(
                    enabled = s.canUndo || s.steps.isNotEmpty(), role = Role.Button, onClickLabel = "Undo", onLongClickLabel = "History",
                    onLongClick = { if (s.steps.isNotEmpty()) { tick(); reelTab = "History" } },
                ) { if (s.canUndo) undoBanner(vm.undo(), false) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = if (s.canUndo) RtColors.TextPrimary else RtColors.TextTertiary, modifier = Modifier.size(22.dp)) }
            SmallIcon(Icons.AutoMirrored.Rounded.Redo, "Redo", enabled = s.canRedo) { undoBanner(vm.redo(), true) }
            // A bigger video (the timeline steps aside), here rather than over the picture.
            if (viewP.value >= 1f && s.pick == null && !cardOpen) SmallIcon(Icons.Rounded.Fullscreen, "Bigger video") { goView(false) }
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
            val itemCard = soundCard != null || cutoutTab != null || adjustOpen is AdjustTarget.Clip || adjustOpen is AdjustTarget.Layer || (cutsOpen && !pausesAll && s.pick is TimelinePick.Clip) ||
                (s.pick is TimelinePick.Clip && clipTab != ClipTab.EDIT && clipTab != ClipTab.FRAME) || card?.first in setOf("Volume", "Opacity", "Place")
            if (!cardOpen || itemCard) {
            // First time with rows to move: how they move (once, until Got it).
            val hintPrefs = remember { context.getSharedPreferences("studio_hints", android.content.Context.MODE_PRIVATE) }
            var rowHint by remember { mutableStateOf(!hintPrefs.getBoolean("rows", false)) }
            if (rowHint && (plan.texts.isNotEmpty() || plan.stickers.isNotEmpty() || plan.layers.isNotEmpty())) Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Hold a row's left edge to move it. Higher rows are in front.", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.weight(1f))
                Text(
                    "Got it", style = RtType.bodyStrong, color = RtColors.Primary,
                    modifier = Modifier.clickable(role = Role.Button) { rowHint = false; hintPrefs.edit().putBoolean("rows", true).apply() }.padding(12.dp),
                )
            }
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
            val viewDp = (if (itemCard) minOf(timelineDp, 150f) else timelineDp).coerceAtMost(maxTimeline)
            // A card opened for a block: its row scrolled into the (shorter) timeline.
            LaunchedEffect(s.pick, itemCard) {
                val pk = s.pick
                val row = when (pk) {
                    is TimelinePick.Text -> plan.texts.firstOrNull { it.id == pk.id }?.row
                    is TimelinePick.Sticker -> plan.stickers.firstOrNull { it.id == pk.id }?.row
                    is TimelinePick.Layer -> plan.layers.firstOrNull { it.id == pk.id }?.row
                    is TimelinePick.Cutout -> plan.rows.firstOrNull { it.kind == RowKind.CUTOUT }?.id
                    else -> null
                } ?: return@LaunchedEffect
                delay(60)
                val y = rowY[row] ?: return@LaunchedEffect
                val h = with(density) { viewDp.dp.roundToPx() }
                val rh = with(density) { ROW.roundToPx() }
                if (y < rowScroll.value || y + rh > rowScroll.value + h) rowScroll.animateScrollTo((y - (h - rh) / 2).coerceAtLeast(0))
            }
            // Clip edges and trim handles reach the screen's sides: drags there trim, not Android's swipe-back
            // (Android honours up to 200 dp per side, the lowest part of this box).
            Box(Modifier.fillMaxWidth().height(viewDp.dp).systemGestureExclusion().pinchToZoom { z -> zoom = (zoom * z).coerceIn(0.25f, 8f) }) {
                BoxWithConstraints(Modifier.fillMaxWidth().verticalScroll(rowScroll)) {
                    val half = maxWidth / 2
                    val starts = TimelineEdits.starts(plan)
                    fun w(ms: Long) = with(density) { (ms * pxPerMs).toDp() }
                    fun span(from: Long, to: Long) = with(density) { (map.xEnd(to) - map.x(from)).coerceAtLeast(0f).toDp() }
                    val many = (s.pick as? TimelinePick.Clips)?.indices
                    // Holding a clip: every clip turns into a square to drop it between others.
                    val ro = reorder
                    val reorderT by animateFloatAsState(if (ro != null) 1f else 0f, tween(160), label = "reorder")
                    val sqPx = with(density) { SQUARE.toPx() }
                    val halfPx0 = with(density) { half.roundToPx() }
                    SideEffect { halfPx = halfPx0 }
                    Row(Modifier.horizontalScroll(scroll)) {
                        Spacer(Modifier.width(half))
                        androidx.compose.runtime.CompositionLocalProvider(LocalRowLeft provides { scroll.value - halfPx0 }, LocalGuide provides guide, LocalEdgeTrim provides edgeTrim, LocalEdgeMap provides { t -> map.x(t) }) {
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
                                    // A 10 dp dot with a 48 dp touch area around it.
                                    Box(
                                        Modifier.offset { IntOffset(map.x(m.atMs).roundToInt() - 24.dp.roundToPx(), -11.dp.roundToPx()) }.zIndex(3f).size(48.dp, 32.dp)
                                            .clickable(role = Role.Button, onClickLabel = if (sel) "Deselect marker" else "Select marker") { seekTo(m.atMs); vm.pick(if (sel) null else TimelinePick.Marker(m.id)) },
                                        contentAlignment = Alignment.Center,
                                    ) { Box(Modifier.size(10.dp).clip(CircleShape).background(if (sel) RtColors.Primary else Color(0xFFFFC83D))) }
                                }
                            }
                            // Captions: always in front, so always on top. Ones said at the same time go on rows of their own. Hold one and drag to move it in time.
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
                                        line.text, sp.startMs, sp.endMs - sp.startMs, capRows[n], map, BlockColors.CAPTION, selected, hidden = !s.options.captions,
                                        icon = Icons.Rounded.ClosedCaption,
                                        onClick = { vm.pick(if (selected) null else TimelinePick.Caption(i, j)) },
                                        trim = TimelinePick.Caption(i, j),
                                    snap = { r, d, dir -> blockSnap(r, d, dir) },
                                ) { ms, _ -> vm.change("Caption time") { TimelineEdits.nudgeCaption(it, i, j, ms) }; vm.pick(null) }
                                }
                            }
                            // The stack: the rider's rows, the higher the more in front (the clips are the back).
                            // Hold a row's left edge and drag to move it; hold a block to move it in time or
                            // to another row of its kind (below the last row: a row of its own).
                            run {
                                val cutStarts = TimelineEdits.starts(plan)
                                val cutClips = plan.segments.withIndex().mapNotNull { (k, sg) -> (sg as? ClipSegment)?.takeIf { it.cutout != null }?.let { k to it } }
                                val o = s.options
                                val badge = if (o.speedBadge) (if (o.speedDash) "Dash speed" else "Speed badge") else null
                                val liveShows = o.live != null || badge != null
                                // The rows that show (the Live and Cutout rows only when there's something on them).
                                val visible = plan.rows.filter { r ->
                                    when (r.kind) {
                                        RowKind.LIVE -> liveShows
                                        RowKind.CUTOUT -> cutClips.isNotEmpty()
                                        else -> true
                                    }
                                }
                                // A place among the rows shown → its place in the whole stack (past the end: the bottom).
                                fun placeOf(v: Int): Int = visible.getOrNull(v)?.let { t -> plan.rows.indexOfFirst { it.id == t.id } } ?: if (v < 0) 0 else plan.rows.size
                                fun moveRow(r: StackRow, name: String, n: Int) {
                                    val v = visible.indexOfFirst { it.id == r.id }
                                    val to = placeOf((v + n).coerceIn(0, visible.size - 1))
                                    tick()
                                    val np = Stack.moveRow(plan, r.id, to)
                                    vm.change("Move row") { p -> Stack.moveRow(p, r.id, to) }
                                    if (cutClips.isNotEmpty() && r.kind != RowKind.CUTOUT) flash = if (r.id in Stack.behind(np)) "$name now goes behind you" else "$name now in front of you"
                                    else if (r.kind == RowKind.CUTOUT) flash = Stack.behind(np).size.let { k -> if (k == 0) "Nothing behind you" else "Rows below the cutout go behind you" }
                                }
                                // A block dropped [rows] rows away from row [v] → its place in the whole stack.
                                fun dropAt(v: Int, rows: Int): Int = placeOf(v + rows)
                                visible.forEachIndexed { v, r ->
                                    androidx.compose.runtime.key(r.id) {
                                        Box(Modifier.onGloballyPositioned { rowY[r.id] = it.positionInParent().y.roundToInt() }) {
                                        when (r.kind) {
                                            RowKind.TEXT -> {
                                                val mine = plan.texts.filter { it.row == r.id }
                                                Rows(1, "Text", Icons.Rounded.TextFields, eye(mine.isNotEmpty() && mine.all { it.hidden }) { h -> vm.change(if (h) "Hide text" else "Show text") { p -> p.copy(texts = p.texts.map { if (it.row == r.id) it.copy(hidden = h) else it }) } }, move = { n -> moveRow(r, "Text", n) }) {
                                                    mine.forEach { t ->
                                                        val selected = (s.pick as? TimelinePick.Text)?.id == t.id
                                                        androidx.compose.runtime.key(t.id) {
                                                            TrackBlock(
                                                                t.text, t.startMs, t.endMs - t.startMs, 0, map, BlockColors.TEXT, selected, t.hidden,
                                                                onClick = { vm.pick(if (selected) null else TimelinePick.Text(t.id)) },
                                                                trim = TimelinePick.Text(t.id),
                                                                snap = { rr, d, dir -> blockSnap(rr, d, dir) },
                                                                icon = Icons.Rounded.TextFields,
                                                            ) { ms, rows -> vm.change("Move text") { p -> TimelineEdits.moveText(p, t.id, ms).let { q -> if (rows != 0) Stack.moveItem(q, RowKind.TEXT, t.id, dropAt(v, rows)) else q } } }
                                                            if (t.keys.isNotEmpty()) PointMarks(t.keys.map { t.startMs + it.atMs }, map, Color(0xFFFBBF24), selected, onGo = { k -> seekTo(t.startMs + t.keys[k].atMs) }) { k ->
                                                                tick(); vm.change("Take out text point") { ItemPoints.removeTextKey(it, t.id, k) }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            RowKind.OVERLAYS -> {
                                                val mine = plan.stickers.filter { it.row == r.id }
                                                Rows(1, "Overlays", Icons.Rounded.AutoAwesome, eye(mine.isNotEmpty() && mine.all { it.hidden }) { h -> vm.change(if (h) "Hide overlays" else "Show overlays") { p -> p.copy(stickers = p.stickers.map { if (it.row == r.id) it.copy(hidden = h) else it }) } }, move = { n -> moveRow(r, "Overlays", n) }) {
                                                    mine.forEach { st ->
                                                        val selected = (s.pick as? TimelinePick.Sticker)?.id == st.id
                                                        androidx.compose.runtime.key(st.id) {
                                                            TrackBlock(
                                                                when (st.kind) { StickerKind.EMOJI -> st.text; StickerKind.CARD -> ShareOnReel.styleOf(st).label; else -> st.kind.label }, st.startMs, st.endMs - st.startMs, 0, map, BlockColors.OVERLAY, selected, st.hidden,
                                                                onClick = { vm.pick(if (selected) null else TimelinePick.Sticker(st.id)) },
                                                                thumb = overlayThumbs[st.id],
                                                                trim = TimelinePick.Sticker(st.id),
                                                                snap = { rr, d, dir -> blockSnap(rr, d, dir) },
                                                                icon = Icons.Rounded.AutoAwesome,
                                                            ) { ms, rows -> vm.change("Move overlay") { p -> TextTools.shiftSticker(p, st.id, ms).let { q -> if (rows != 0) Stack.moveItem(q, RowKind.OVERLAYS, st.id, dropAt(v, rows)) else q } } }
                                                            if (st.keys.isNotEmpty()) PointMarks(st.keys.map { st.startMs + it.atMs }, map, Color(0xFFFBBF24), selected, onGo = { k -> seekTo(st.startMs + st.keys[k].atMs) }) { k ->
                                                                tick(); vm.change("Take out overlay point") { ItemPoints.removeStickerKey(it, st.id, k) }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            RowKind.LAYERS -> {
                                                val mine = plan.layers.filter { it.row == r.id }
                                                Rows(1, "Video on top", Icons.Rounded.PictureInPicture, eye(mine.isNotEmpty() && mine.all { it.hidden }) { h -> vm.change(if (h) "Hide videos on top" else "Show videos on top") { p -> p.copy(layers = p.layers.map { if (it.row == r.id) it.copy(hidden = h) else it }) } }, move = { n -> moveRow(r, "Video on top", n) }) {
                                                    mine.forEach { l ->
                                                        val selected = (s.pick as? TimelinePick.Layer)?.id == l.id
                                                        if (l.keys.isNotEmpty()) PointMarks(l.keys.map { l.startMs + it.atMs }, map, Color(0xFFFBBF24), selected, onGo = { k -> seekTo(l.startMs + l.keys[k].atMs) }) { k ->
                                                            tick(); vm.change("Take out movement point") { TrackEdits.removeKey(it, l.id, k) }
                                                        }
                                                        androidx.compose.runtime.key(l.id) {
                                                            TrackBlock(
                                                                "Video on top" + if (l.keys.isNotEmpty()) " · moves" else "", l.startMs, l.durMs, 0, map, BlockColors.LAYER, selected, l.hidden,
                                                                onClick = { vm.pick(if (selected) null else TimelinePick.Layer(l.id)) },
                                                                thumb = layerThumbs[l.bit.momentId],
                                                                trim = TimelinePick.Layer(l.id),
                                                                snap = { rr, d, dir -> blockSnap(rr, d, dir) },
                                                                icon = Icons.Rounded.PictureInPicture,
                                                            ) { ms, rows -> vm.change("Move video on top") { p -> TrackEdits.shiftLayer(p, l.id, ms).let { q -> if (rows != 0) Stack.moveItem(q, RowKind.LAYERS, l.id, dropAt(v, rows)) else q } } }
                                                        }
                                                    }
                                                }
                                            }
                                            RowKind.LIVE -> {
                                                // The live design and the speed badge, on every clip (title and end cards aside).
                                                val clips = plan.segments.withIndex().filter { (_, sg) -> sg is ClipSegment && !sg.tail }
                                                val a = clips.minOfOrNull { cutStarts[it.index] } ?: 0L
                                                val b = clips.maxOfOrNull { cutStarts[it.index] + it.value.durMs } ?: plan.totalMs
                                                val items = listOfNotNull(o.live?.let { "Live · ${it.label}" to "Live" }, badge?.let { it to "Callouts" })
                                                Rows(1, "Live", Icons.Rounded.Speed, eye(o.liveHidden) { h -> vm.setOptions { it.copy(liveHidden = h) }; flash = if (h) "Live numbers hidden" else "Live numbers shown" }, move = { n -> moveRow(r, "Live", n) }) {
                                                    // Side by side on the one row: the design, then the badge.
                                                    val len = (b - a).coerceAtLeast(1)
                                                    items.forEachIndexed { n, (label, tab) ->
                                                        val part = len / items.size
                                                        TrackBlock(
                                                            label, a + part * n, part, 0, map, BlockColors.LIVE, overlaysTab == tab, o.liveHidden,
                                                            onClick = { vm.pick(null); overlaysTab = tab },
                                                            thumb = if (tab == "Live") overlayThumbs["live"] else null,
                                                            icon = Icons.Rounded.Speed,
                                                        ) { _, rows -> if (rows != 0) moveRow(r, "Live", rows) }
                                                    }
                                                }
                                            }
                                            RowKind.CUTOUT -> {
                                                Rows(1, "Cutout", Icons.Rounded.Person, eye(cutClips.all { it.second.cutout?.hidden == true }) { h ->
                                                    vm.change(if (h) "Hide cutouts" else "Show cutouts") { p -> p.copy(segments = p.segments.map { sg -> if (sg is ClipSegment && sg.cutout != null) sg.copy(cutout = sg.cutout.copy(hidden = h)) else sg }) }
                                                }, move = { n -> moveRow(r, "Cutout", n) }) {
                                                    cutClips.forEach { (k, cs) ->
                                                        val selected = (s.pick as? TimelinePick.Cutout)?.clipIndex == k
                                                        androidx.compose.runtime.key("cut$k") {
                                                            // Under its part of the clip (its range is in the clip's own file time).
                                                            val sp = Cutouts.span(cs)
                                                            val a = sp?.let { Edges.reelOf(cs, it.first) } ?: 0L
                                                            val b = sp?.let { Edges.reelOf(cs, it.last) } ?: cs.durMs
                                                            val work = cutWork[k]
                                                            TrackBlock(
                                                                when {
                                                                    work?.working == true -> "Finding you… ${(work.progress * 100).roundToInt()}%"
                                                                    CutoutMasks.fits(cs) -> "Cutout · " + cs.cutout!!.bg.label
                                                                    else -> "Cutout · off (plays backwards)"
                                                                },
                                                                cutStarts[k] + a, (b - a).coerceAtLeast(1), 0, map, BlockColors.CUTOUT, selected, cs.cutout!!.hidden || !CutoutMasks.fits(cs),
                                                                onClick = { vm.pick(if (selected) null else TimelinePick.Cutout(k)) },
                                                                thumb = riderThumbs[k],
                                                                trim = TimelinePick.Cutout(k).takeIf { sp != null },
                                                                snap = { rr, d, dir -> blockSnap(rr, d, dir) },
                                                                icon = Icons.Rounded.Person,
                                                                // Sideways: when it plays (inside its clip). Up or down: moves the Cutout row.
                                                                onDrop = { ms, rows ->
                                                                    if (ms != 0L) vm.change("Move cutout") { p -> Cutouts.shift(p, k, ms) }
                                                                    if (rows != 0) moveRow(r, "Cutout", rows)
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        }
                                    }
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
                            Box(
                                Modifier.fillMaxWidth().height(CLIP_ROW)
                                    .pointerInput(many, plan.segments) {
                                        // Hold a clip, then drag: it moves between the others (a selected group moves together).
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { o ->
                                                val hit = clipBoxes.entries.firstOrNull { (k, b) -> o.x >= b.first && o.x < b.first + b.second && (plan.segments.getOrNull(k) as? ClipSegment)?.tail == false }?.key
                                                if (hit != null) {
                                                    val group = many?.takeIf { hit in it } ?: setOf(hit)
                                                    if (!Edges.sideBySide(plan, group)) flash = "Only clips side by side move together"
                                                    else { tick(); reorder = Reorder(group, hit, o.x, 0f) }
                                                }
                                            },
                                            onDragEnd = {
                                                val r = reorder
                                                reorder = null
                                                if (r != null) {
                                                    val clipIdx = plan.segments.indices.filter { (plan.segments[it] as? ClipSegment)?.tail == false }
                                                    val p0 = clipIdx.indexOf(r.group.min())
                                                    val to = (p0 + (r.dx / sqPx).roundToInt()).coerceIn(0, clipIdx.size - r.group.size)
                                                    if (p0 >= 0 && to != p0) {
                                                        val moved = Edges.reorderGroup(plan, r.group, to).second
                                                        vm.change(if (r.group.size > 1) "Move clips" else "Move clip") { Edges.reorderGroup(it, r.group, to).first }
                                                        vm.pick(if (r.group.size > 1) TimelinePick.Clips(moved) else TimelinePick.Clip(moved.first()))
                                                    }
                                                }
                                            },
                                            onDragCancel = { reorder = null },
                                        ) { ch, amount -> ch.consume(); reorder = reorder?.let { it.copy(dx = it.dx + amount.x) } }
                                    },
                            ) {
                            RowName("Video", Icons.Rounded.Movie)
                            // While reordering: the held clip's square sits under the finger.
                            val clipPlaces = remember(plan.segments) { plan.segments.indices.filter { (plan.segments[it] as? ClipSegment)?.tail == false } }
                            val newPlaces = remember(ro?.group, ro?.dx?.let { (it / sqPx).roundToInt() }, clipPlaces) {
                                ro?.let { r ->
                                    val g = r.group.sorted()
                                    val p0 = clipPlaces.indexOf(g.first())
                                    val to = (p0 + (r.dx / sqPx).roundToInt()).coerceIn(0, clipPlaces.size - g.size)
                                    val rest = clipPlaces.filter { it !in r.group }
                                    rest.toMutableList().apply { addAll(to, g) }.withIndex().associate { (k, seg) -> seg to k }
                                }.orEmpty()
                            }
                            Row(Modifier.height(CLIP_ROW).graphicsLayer { translationX = reorderT * (ro?.let { it.holdX - (it.held * sqPx + sqPx / 2) } ?: 0f) }) {
                                plan.segments.forEachIndexed { i, seg ->
                                    val showsRest = (s.pick as? TimelinePick.Clip)?.index == i && seg is ClipSegment && ro == null
                                    // Where this clip goes while reordering (the held ones follow the finger).
                                    val slide by animateFloatAsState(
                                        if (ro == null || i in ro.group) 0f else ((newPlaces[i] ?: clipPlaces.indexOf(i)) - clipPlaces.indexOf(i)).toFloat() * sqPx, tween(160), label = "slide",
                                    )
                                    val follow = if (ro != null && i in ro.group) ro.dx else 0f
                                    if (showsRest && map.leftPx > 0f) Unused(s.thumbs[(seg as ClipSegment).bit.momentId], map.leftPx, (seg.inMs * Speed.outPerSource(seg.speed, seg.steps)).toLong(), before = true, talk = if (cutsOpen) TrimView.talkOutside(seg, true) else emptyList())
                                    val selected = (s.pick as? TimelinePick.Clip)?.index == i || many?.contains(i) == true
                                    val isClip = seg is ClipSegment && !seg.tail
                                    val cut = cutAt
                                    val part by animateFloatAsState(if (cut == null) 0f else if (i < cut) -1f else 1f, tween(260), label = "part")
                                    val near = cut == null || i == cut || i == cut - 1
                                    Box(
                                        Modifier.width(androidx.compose.ui.unit.lerp(w(seg.durMs), SQUARE, reorderT)).fillMaxHeight()
                                            .onPlaced { c -> if (ro == null) clipBoxes[i] = c.positionInParent().x to c.size.width.toFloat() }
                                            .zIndex(if (follow != 0f || (ro != null && i in ro.group)) 2f else 0f)
                                            .graphicsLayer {
                                                translationX = part * 14.dp.toPx() + slide + follow; alpha = if (near) 1f else 0.45f
                                                if (ro != null && i in ro.group) { scaleX = 1.08f; scaleY = 1.08f; shadowElevation = 8.dp.toPx() }
                                            }
                                            .padding(horizontal = 1.dp).clip(RoundedCornerShape(6.dp))
                                            .background(RtColors.SurfaceRaised)
                                            .then(if (selected) Modifier.border(2.dp, RtColors.Primary, RoundedCornerShape(6.dp)) else Modifier)
                                            .clickable(enabled = isClip || seg is TitleSegment || seg is StatsSegment, role = Role.Button) {
                                                when {
                                                    !isClip -> overlaysTab = "Title & end card"
                                                    many != null -> vm.pick(TimelinePick.Clips(if (i in many) many - i else many + i).takeIf { it.indices.isNotEmpty() })
                                                    else -> vm.pick(if (selected) null else TimelinePick.Clip(i))
                                                }
                                            },
                                    ) {
                                        when {
                                            seg is ClipSegment && !seg.tail -> {
                                                Thumb(s.thumbs[seg.bit.momentId], Modifier.fillMaxSize())
                                                // Crop points, where they fall in the clip.
                                                if (ClipTools.moving(seg)) ClipPoints(seg.frame.map { it.atMs.toFloat() / seg.durMs.coerceAtLeast(1) }, selected, onGo = { k -> seekTo(starts[i] + seg.frame[k].atMs) }) { k ->
                                                    tick(); vm.change("Take out crop point") { p -> ClipTools.removeFramePoint(p, i, k) }
                                                }
                                                // Layout points (both cameras), where they fall in the clip.
                                                if (seg.camsKeys.isNotEmpty()) {
                                                    val local = { clipMs: Long -> ((clipMs - seg.inMs) * seg.durMs / seg.sourceMs.coerceAtLeast(1)).coerceIn(0, seg.durMs) }
                                                    ClipPoints(seg.camsKeys.map { local(it.atMs).toFloat() / seg.durMs.coerceAtLeast(1) }, selected, onGo = { k -> seekTo(starts[i] + local(seg.camsKeys[k].atMs)) }) { k ->
                                                        tick(); vm.change("Take out layout point") { p -> StudioCams.removeKey(p, i, seg.camsKeys[k].atMs) }
                                                    }
                                                }
                                                if (seg.volume == 0f) Text("Muted", style = RtType.caption, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(3.dp))
                                                // The title over the ride sits on the first clip: tap it for the title's settings.
                                                if (i == 0 && plan.titleOverMs > 0) Text(
                                                    "Title", style = RtType.caption, color = Color.White, maxLines = 1,
                                                    modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp).clip(RoundedCornerShape(4.dp)).background(RtColors.Primary.copy(alpha = 0.85f))
                                                        .clickable(role = Role.Button, onClickLabel = "Title settings") { overlaysTab = "Title & end card" }.padding(horizontal = 4.dp),
                                                )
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
                                                // While its Pauses card is open: light blocks where the rider talks.
                                                if (cutsOpen && (s.pick as? TimelinePick.Clip)?.index == i && ro == null) seg.lines.forEach { l ->
                                                    Box(Modifier.align(Alignment.TopStart).offset(x = w(l.startMs)).width(w(minOf(l.endMs, seg.durMs) - l.startMs).coerceAtLeast(3.dp)).height(8.dp).background(Color.White.copy(alpha = 0.4f)))
                                                }
                                            }
                                            seg is ClipSegment -> Text("Loop", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.align(Alignment.Center))
                                            seg is TitleSegment -> Text("Title", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.align(Alignment.Center))
                                            else -> Text("End card", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.align(Alignment.Center))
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
                                    if (showsRest && map.rightPx > 0f) Unused(s.thumbs[(seg as ClipSegment).bit.momentId], map.rightPx, (map.rightPx / pxPerMs).toLong(), before = false, talk = if (cutsOpen) TrimView.talkOutside(seg as ClipSegment, false) else emptyList())
                                }
                            }
                            Cuts.marks(plan).forEach { m ->
                                val half = with(density) { 11.dp.toPx() }.roundToInt()
                                val on = cutAt == m.segment
                                val k by animateFloatAsState(if (on) 1.5f else 1f, tween(220), label = "mark")
                                val a by animateFloatAsState(if (cutAt == null || on) 1f else 0f, tween(220), label = "markAlpha")
                                Box(
                                    Modifier.offset { IntOffset(map.x(m.atMs).roundToInt() - half, with(density) { ((CLIP_ROW - 22.dp) / 2).toPx() }.roundToInt()) }
                                        .graphicsLayer { scaleX = k; scaleY = k; alpha = a * (1f - reorderT) }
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
                                Modifier.offset { IntOffset(map.xEnd(plan.totalMs).roundToInt() + 8.dp.roundToPx(), ((CLIP_ROW - 36.dp) / 2).roundToPx()) }
                                    .graphicsLayer { alpha = 1f - reorderT }
                                    .size(36.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.TextPrimary)
                                    .clickable(role = Role.Button, onClickLabel = "Add videos") { addTabNow = "Clips"; adding = AddWhat.CLIP },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Add, contentDescription = null, tint = RtColors.Background, modifier = Modifier.size(22.dp)) }
                            }
                            // Adjustment blocks
                            if (plan.adjusts.isNotEmpty()) {
                                val rows = Lanes.pack(plan.adjusts.map { Lanes.Span(it.startMs, it.endMs) })
                                Rows(Lanes.count(rows), "Adjust", Icons.Rounded.Tune, eye(plan.adjusts.all { it.hidden }) { h -> vm.change(if (h) "Hide adjustments" else "Show adjustments") { Adjusts.hideAll(it, h) } }) {
                                    plan.adjusts.forEachIndexed { n, ad ->
                                        val selected = (s.pick as? TimelinePick.Adjust)?.id == ad.id
                                        androidx.compose.runtime.key(ad.id) {
                                            TrackBlock(
                                                if (ad.whole) "Whole Reel" else ad.name.ifBlank { "Adjust" }, ad.startMs, ad.endMs - ad.startMs, rows[n], map, BlockColors.ADJUST, selected, ad.hidden,
                                                icon = Icons.Rounded.Tune,
                                                onClick = { vm.pick(if (selected) null else TimelinePick.Adjust(ad.id)) },
                                                trim = TimelinePick.Adjust(ad.id),
                                                snap = { r, d, dir -> blockSnap(r, d, dir) },
                                            ) { ms, _ -> vm.change("Move adjustment") { p -> Adjusts.shift(p, ad.id, ms) } }
                                            if (ad.keys.isNotEmpty()) PointMarks(ad.keys.map { ad.startMs + it.atMs }, map, Color(0xFFFBBF24), selected, onGo = { k -> seekTo(ad.startMs + ad.keys[k].atMs) }) { k ->
                                                tick(); vm.change("Take out adjust point") { Adjusts.removeKey(it, ad.id, k) }
                                            }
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
                                        // Points: the voice line's (Sound card), then each clip's own volume line.
                                        val voicePts = plan.sound.lines[SoundLine.VOICE].orEmpty()
                                        PointMarks(voicePts.map { it.atMs }, map, Color(0xFF7DD3FC), soundCard != null, onGo = { k -> seekTo(voicePts[k].atMs) }) { k ->
                                            tick(); vm.change("Take out voice point") { it.copy(sound = SoundLines.deletePoint(it.sound, SoundLine.VOICE, k)) }
                                        }
                                        voiced.forEach { (i, seg) ->
                                            val cs = seg as ClipSegment
                                            if (cs.curve.isNotEmpty()) PointMarks(cs.curve.map { starts[i] + it.atMs }, map, Color(0xFF38BDF8), (s.pick as? TimelinePick.Clip)?.index == i, onGo = { k -> seekTo(starts[i] + cs.curve[k].atMs) }) { k ->
                                                tick(); vm.change("Take out volume point") { TimelineEdits.deleteClipPoint(it, i, k) }
                                            }
                                        }
                                        voiced.forEach { (i, seg) ->
                                            // A clip with words shows the words instead of the name (the row's icon names it).
                                            val name = if ((seg as ClipSegment).bit.lines.isNotEmpty()) (if (muted) "Muted" else "") else label
                                            TrackBlock(name, starts[i], seg.durMs, 0, map, Color(0x5538BDF8), false, onClick = { vm.pick(TimelinePick.Clip(i)) })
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
                                "Music".takeIf { (s.musicUri != null && !plan.sound.musicOff) || plan.audio.any { it.kind == TrackKind.MUSIC } },
                                "Voice-over".takeIf { s.voiceTakes(plan).isNotEmpty() },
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
                            // A sound's own volume points, on its row.
                            val audioPoints: @Composable (AudioItem) -> Unit = { a ->
                                if (a.curve.isNotEmpty()) PointMarks(a.curve.map { a.startMs + it.atMs }, map, Color(0xFFA78BFA), (s.pick as? TimelinePick.Audio)?.id == a.id, onGo = { k -> seekTo(a.startMs + a.curve[k].atMs) }) { k ->
                                    tick(); vm.change("Take out volume point") { TrackEdits.deleteVolumePoint(it, a.id, k) }
                                }
                            }
                            listOf(TrackKind.DETACHED, TrackKind.ENGINE).forEach { kind ->
                                val items = plan.audio.filter { it.kind == kind }
                                if (items.isEmpty()) return@forEach
                                Rows(1, if (kind == TrackKind.ENGINE) "Mic 2 · Engine" else "Sound", if (kind == TrackKind.ENGINE) Icons.Rounded.TwoWheeler else Icons.Rounded.GraphicEq, speaker(kind)) {
                                    if (kind == TrackKind.ENGINE) {
                                        val enginePts = plan.sound.lines[SoundLine.ENGINE].orEmpty()
                                        PointMarks(enginePts.map { it.atMs }, map, Color(0xFFF97316), soundCard != null, onGo = { k -> seekTo(enginePts[k].atMs) }) { k ->
                                            tick(); vm.change("Take out engine point") { it.copy(sound = SoundLines.deletePoint(it.sound, SoundLine.ENGINE, k)) }
                                        }
                                    }
                                    items.forEach { a -> audioPoints(a) }
                                    items.forEach { a ->
                                        val selected = (s.pick as? TimelinePick.Audio)?.id == a.id
                                        val muted = plan.mix.gain(kind) == 0f
                                        TrackBlock(
                                            (if (kind == TrackKind.ENGINE) "Engine" else "♪ Sound") + if (muted) " · muted" else "", a.startMs, a.durMs, 0, map,
                                            if (kind == TrackKind.ENGINE) Color(0x55F97316) else Color(0x55A78BFA), selected,
                                            onClick = { vm.pick(if (selected) null else TimelinePick.Audio(a.id)) },
                                            trim = TimelinePick.Audio(a.id),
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
                                                TrackBlock("No engine sound for this clip", from, seg.durMs, 0, map, Color(0x1AFFFFFF), false, onClick = { flash = "No engine sound on this clip" })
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
                            if (s.voiceTakes(plan).isNotEmpty()) {
                                Rows(1, "Voice-over", Icons.Rounded.RecordVoiceOver, speaker(TrackKind.VOICE_OVER)) {
                                    s.takes.forEachIndexed { ti, t -> if (plan.sound.takes[t.file.name]?.deleted != true) TrackBlock("Voice-over", t.startMs, t.durMs, 0, map, Color(0x5560A5FA), s.pick == TimelinePick.Take(ti), onClick = { vm.pick(TimelinePick.Take(ti)) }) }
                                }
                            }
                            if ((s.musicUri != null && !plan.sound.musicOff)) {
                                Rows(1, "Music", Icons.Rounded.MusicNote, speaker(TrackKind.MUSIC)) {
                                    TrackBlock("♫ ${s.musicName ?: "Music"}", 0, plan.totalMs, 0, map, Color(0x5534D399), s.pick == TimelinePick.Music, onClick = { vm.pick(TimelinePick.Music) })
                                }
                            }
                            plan.audio.filter { it.kind == TrackKind.MUSIC }.forEach { a ->
                                val selected = (s.pick as? TimelinePick.Audio)?.id == a.id
                                Rows(1, "Music", Icons.Rounded.MusicNote, speaker(TrackKind.MUSIC)) {
                                    audioPoints(a)
                                    TrackBlock(
                                        "♫ ${a.name ?: "Sound"}" + if (plan.mix.gain(TrackKind.MUSIC) == 0f) " · muted" else "", a.startMs, a.durMs, 0, map, Color(0x5534D399), selected,
                                        onClick = { vm.pick(if (selected) null else TimelinePick.Audio(a.id)) },
                                        trim = TimelinePick.Audio(a.id),
                                    snap = { r, d, dir -> blockSnap(r, d, dir) },
                                ) { ms, _ -> vm.change("Sound time") { TrackEdits.shiftAudio(it, a.id, ms) } }
                                }
                            }
                            Text(
                                "+ Sound",
                                style = RtType.caption,
                                color = RtColors.TextPrimary,
                                modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, RtColors.Outline, RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button, onClickLabel = "Add sound") { soundCard = "Add" }.padding(horizontal = 10.dp, vertical = 3.dp),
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
            fun startText() { active.pause(); goView(true); val id = vm.addText(""); newText = id; card = "Text" to "Type" }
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
                is TimelinePick.Take -> "Voice-over ${p.index + 1}"
                TimelinePick.Music -> "Music"
                is TimelinePick.Cutout -> "Cutout · clip ${p.clipIndex + 1}"
                else -> "Selected"
            }
            fun leaf(icon: ImageVector, label: String, danger: Boolean = false, on: Boolean = false, enabled: Boolean = true, action: () -> Unit) = TNode(icon, label, danger, on, enabled, action = action)
            // A tool that can't be used here: faded, and a tap says why.
            fun why(icon: ImageVector, label: String, reason: String) = TNode(icon, label, dim = true, action = { flash = reason })
            fun leafOr(icon: ImageVector, label: String, ok: Boolean, reason: String, on: Boolean = false, action: () -> Unit) = if (ok) leaf(icon, label, on = on, action = action) else why(icon, label, reason)
            // One tray: each tool opens its card (Text still opens the typing page until text has one way).
            fun openTool(t: ToolTab) {
                when (t) {
                    ToolTab.ASK -> asking = true
                    ToolTab.STYLE -> { styleTab = "Styles"; styleOpen = true }
                    ToolTab.TEXT -> startText()
                    ToolTab.CAPTIONS -> { captionTab = CaptionTab.LOOK; captionLine = null; captionsOpen = true }
                    ToolTab.ONVIDEO -> overlaysTab = "Live"
                    ToolTab.SOUND -> {
                        val k = TimelineEdits.at(plan, pos).first
                        if (soundTargetOf(TimelinePick.Clip(k), plan) != null) vm.pick(TimelinePick.Clip(k))
                        soundCard = "Volume"
                    }
                    ToolTab.VOICE -> voiceOn = true
                    ToolTab.FILTERS -> filterOpen = true
                    ToolTab.ADJUST -> { adjustTab = "Adjust"; adjustOpen = vm.adjustTarget() }
                    ToolTab.CUTOUT -> { val k = TimelineEdits.at(plan, pos).first; if ((plan.segments.getOrNull(k) as? ClipSegment)?.let { CutoutMasks.fits(it) } != true) flash = "Cutouts work on clips that play forwards" else { cutIdx = k; cutoutTab = "Cutout" } }
                    ToolTab.ADD -> { addTabNow = "Clips"; adding = AddWhat.CLIP }
                }
            }
            fun toolTree(picked: TimelinePick?, seg: ClipSegment?): List<TNode> = when (val p = picked) {
                is TimelinePick.Clip -> {
                    val i = p.index
                    val moving = seg?.still == null
                    val muted = seg?.volume == 0f
                    val canCut = seg != null && CutoutMasks.fits(seg)
                    val partOnly = seg != null && (seg.inMs > 0 || seg.inMs + seg.sourceMs < seg.bit.clipDurationMs - 20)
                    val spare = seg != null && seg.bit.clipDurationMs - seg.sourceMs > 50
                    // Most used first.
                    listOfNotNull(
                        leaf(Icons.Rounded.ContentCut, "Split") { vm.change("Split") { TimelineEdits.split(it, pos) } },
                        leaf(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "Volume", on = muted) { clipTab = ClipTab.VOLUME },
                        if (moving) leaf(Icons.Rounded.Speed, "Speed", on = seg?.speed != 1f || seg.speedPoints.size >= 2) { active.pause(); speedTab = if ((seg?.speedPoints?.size ?: 0) >= 2) "Curve" else "Steady"; clipTab = ClipTab.SPEED } else why(Icons.Rounded.Speed, "Speed", "A freeze frame has no speed"),
                        leaf(Icons.Rounded.Crop, "Crop", on = seg?.box != null || seg?.rotation != 0 || seg.flip) { cropTab = "Frame"; clipTab = ClipTab.FRAME },
                        // Filmed from both cameras: half and half or pop-up, for this piece.
                        if (seg != null && seg.bit.momentId in duals) leaf(Icons.Rounded.Cameraswitch, "Cameras", on = seg.cams != null) { active.pause(); clipTab = ClipTab.CAMS } else null,
                        leaf(Icons.Rounded.Tune, "Adjust", on = seg?.adjust != null || seg?.color?.let { it.copy(look = true) != ClipColor() } == true) { adjustTab = "Adjust"; adjustOpen = AdjustTarget.Clip(i) },
                        leafOr(Icons.Rounded.Person, "Cutout", canCut, "Cutouts work on clips that play forwards", on = seg?.cutout != null) { cutIdx = i; cutoutTab = "Cutout" },
                        leaf(Icons.Rounded.SwapHoriz, "Replace") { adding = AddWhat.REPLACE },
                        leaf(Icons.Rounded.ContentCopy, "Duplicate") { vm.change("Duplicate") { ClipTools.duplicate(it, i) } },
                        leaf(Icons.Rounded.AcUnit, "Freeze") { vm.freeze() },
                        if (moving) leaf(Icons.Rounded.FastRewind, "Reverse", on = seg?.reverse != null) { vm.reverse(i) } else null,
                        if (moving && seg?.lines?.isNotEmpty() == true) leaf(Icons.Rounded.Compress, "Pauses") { pausesAll = false; cutsOpen = true } else null,
                        leaf(Icons.Rounded.FormatPaint, "Copy look") { vm.copySettings(i) },
                        if (s.copied != null) leaf(Icons.Rounded.ContentPaste, "Paste look") { vm.pasteSettings(setOf(i)) } else null,
                        if (moving) leafOr(Icons.Rounded.UnfoldMore, "Whole clip", partOnly, "The whole recording is already in") { vm.change("Whole clip") { TimelineEdits.useAll(it, i) } } else null,
                        if (moving) leafOr(Icons.Rounded.SwapHoriz, "Other part", spare, "The whole recording is in use: trim it first") { clipTab = ClipTab.SLIP } else null,
                        leaf(Icons.AutoMirrored.Rounded.CallSplit, "Split sound") { vm.detach(i) },
                        leaf(Icons.Rounded.BookmarkAdd, "Save clip") { vm.saveSegment(i) },
                        leaf(Icons.Rounded.LibraryAddCheck, "Select more") { vm.pick(TimelinePick.Clips(setOf(i))) },
                        leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete") { TimelineEdits.delete(it, i) }; vm.pick(null) },
                    )
                }
                is TimelinePick.Clips -> listOfNotNull(
                    if (s.copied != null) leaf(Icons.Rounded.ContentPaste, "Paste look") { vm.pasteSettings(p.indices) } else null,
                    leaf(Icons.Rounded.Delete, "Delete ${p.indices.size}", danger = true) { vm.change("Delete clips") { TrackEdits.deleteClips(it, p.indices) }; vm.pick(null) },
                )
                is TimelinePick.Text -> {
                    val hid = plan.texts.firstOrNull { it.id == p.id }?.hidden == true
                    listOf(
                        leaf(Icons.Rounded.Edit, "Edit") { active.pause(); card = "Text" to "Type" },
                        leaf(Icons.Rounded.OpenWith, "Transform") { active.pause(); card = "Transform" to "Size" },
                        leaf(Icons.Rounded.ContentCopy, "Duplicate") { vm.duplicateText(p.id) },
                        leaf(if (hid) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hid) "Show" else "Hide", on = hid) { vm.change(if (hid) "Show text" else "Hide text") { TrackEdits.hideText(it, p.id, !hid) } },
                        leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete text") { TimelineEdits.deleteText(it, p.id) }; vm.pick(null) },
                    )
                }
                is TimelinePick.Caption -> listOfNotNull(
                    leaf(Icons.Rounded.Edit, "Edit words") { captionTab = CaptionTab.WORDS; captionLine = p.index to p.line; captionsOpen = true },
                    leaf(Icons.Rounded.Palette, "Look") { captionTab = CaptionTab.LOOK; captionLine = null; captionsOpen = true },
                    (plan.segments.getOrNull(p.index) as? ClipSegment)?.let { cs -> leaf(Icons.Rounded.Hearing, "Read again") { vm.readAgain(cs.bit.momentId) } },
                    leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete caption") { TimelineEdits.caption(it, p.index, p.line, "") }; vm.pick(null) },
                )
                is TimelinePick.Sticker -> {
                    val st = plan.stickers.firstOrNull { it.id == p.id }
                    val hid = st?.hidden == true
                    listOfNotNull(
                        if (st?.kind == StickerKind.CARD) leaf(Icons.Rounded.Style, "Design") { overlaysTab = "Ride cards" } else null,
                        // Stickers from before: their emoji can still be changed.
                        if (st?.kind == StickerKind.EMOJI) leaf(Icons.Rounded.EmojiEmotions, "Change") { addSticker = true } else null,
                        leaf(Icons.Rounded.OpenWith, "Transform") { active.pause(); card = "Transform" to "Size" },
                        leaf(Icons.Rounded.ContentCopy, "Duplicate") { vm.duplicateSticker(p.id) },
                        leaf(if (hid) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hid) "Show" else "Hide", on = hid) { vm.change(if (hid) "Show overlay" else "Hide overlay") { TrackEdits.hideSticker(it, p.id, !hid) } },
                        leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete overlay") { TextTools.deleteSticker(it, p.id) }; vm.pick(null) },
                    )
                }
                is TimelinePick.Layer -> {
                    val l = plan.layers.firstOrNull { it.id == p.id }
                    val shape = l?.shape ?: LayerShape.ROUNDED
                    val nextShape = LayerShape.entries[(shape.ordinal + 1) % LayerShape.entries.size]
                    val loud = (l?.volume ?: 0f) > 0f
                    val hid = l?.hidden == true
                    listOf(
                        leaf(Icons.Rounded.PictureInPicture, "Place") { card = "Place" to "" },
                        leaf(Icons.Rounded.OpenWith, "Transform") { active.pause(); card = "Transform" to "Size" },
                        leaf(Icons.Rounded.RoundedCorner, shape.label) { vm.change("Layer shape") { TrackEdits.shape(it, p.id, nextShape) } },
                        leaf(Icons.Rounded.BorderOuter, "Frame", on = l?.border == true) { vm.change("Layer frame") { TrackEdits.border(it, p.id, l?.border != true) } },
                        leaf(Icons.Rounded.Opacity, "Opacity", on = (l?.opacity ?: 1f) < 1f) { card = "Opacity" to "" },
                        leaf(if (loud) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, "Volume", on = loud) { card = "Volume" to "" },
                        leaf(Icons.Rounded.Tune, "Adjust", on = l?.adjust != null) { adjustTab = "Adjust"; adjustOpen = AdjustTarget.Layer(p.id) },
                        leaf(if (hid) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hid) "Show" else "Hide", on = hid) { vm.change(if (hid) "Show layer" else "Hide layer") { TrackEdits.hideLayer(it, p.id, !hid) } },
                        leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete layer") { TrackEdits.deleteLayer(it, p.id) }; vm.pick(null) },
                    )
                }
                is TimelinePick.Adjust -> {
                    val hid = plan.adjusts.firstOrNull { it.id == p.id }?.hidden == true
                    listOf(
                        leaf(Icons.Rounded.Tune, "Edit") { adjustTab = "Adjust"; adjustOpen = AdjustTarget.Item(p.id) },
                        leaf(Icons.Rounded.ContentCopy, "Duplicate") { vm.duplicateAdjust(p.id) },
                        leaf(if (hid) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hid) "Show" else "Hide", on = hid) { vm.change(if (hid) "Show adjustment" else "Hide adjustment") { Adjusts.hide(it, p.id, !hid) } },
                        leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete adjustment") { Adjusts.delete(it, p.id) }; vm.pick(null) },
                    )
                }
                is TimelinePick.Cutout -> {
                    val k = p.clipIndex
                    val cut = (plan.segments.getOrNull(k) as? ClipSegment)?.cutout
                    val hid = cut?.hidden == true
                    fun setCut(label: String, f: (Cutout) -> Cutout?) = vm.change(label) { pl -> pl.copy(segments = pl.segments.mapIndexed { j, sg -> if (j == k && sg is ClipSegment && sg.cutout != null) sg.copy(cutout = f(sg.cutout)) else sg }) }
                    listOf(
                        leaf(Icons.Rounded.Person, "Edit") { cutIdx = k; cutoutTab = "Cutout" },
                        leaf(Icons.Rounded.Palette, "Background") { cutIdx = k; cutoutTab = "Background" },
                        leaf(if (hid) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hid) "Show" else "Hide", on = hid) { setCut(if (hid) "Show cutout" else "Hide cutout") { it.copy(hidden = !hid) } },
                        leaf(Icons.Rounded.Delete, "Delete", danger = true) { setCut("Delete cutout") { null }; vm.pick(null) },
                    )
                }
                is TimelinePick.Audio -> listOf(
                    leaf(Icons.AutoMirrored.Rounded.VolumeUp, "Volume") { card = "Volume" to "" },
                    leaf(Icons.Rounded.GraphicEq, "Sound") { soundCard = "Volume" },
                    leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete sound") { TrackEdits.deleteAudio(it, p.id) }; vm.pick(null) },
                )
                is TimelinePick.Take -> {
                    val t = s.takes.getOrNull(p.index)
                    listOf(
                        leaf(Icons.Rounded.PlayArrow, "Play") { if (t != null) { seekTo(t.startMs); active.play() } },
                        leaf(Icons.Rounded.GraphicEq, "Sound") { soundCard = "Volume" },
                        leaf(Icons.Rounded.Delete, "Delete", danger = true) { if (t != null) { vm.pick(null); vm.deleteTake(t); flash = "Voice-over deleted · Undo brings it back" } },
                    )
                }
                TimelinePick.Music -> listOf(
                    leaf(Icons.Rounded.MusicNote, "Replace") { soundCard = "Add" },
                    leaf(Icons.Rounded.GraphicEq, "Sound") { soundCard = "Volume" },
                    leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.pick(null); vm.change("Delete music") { it.copy(sound = it.sound.copy(musicOff = true)) }; flash = "Music deleted · Undo brings it back" },
                )
                is TimelinePick.Marker -> listOf(
                    leaf(Icons.Rounded.Delete, "Delete", danger = true) { vm.change("Delete marker") { TrackEdits.deleteMarker(it, p.id) }; vm.pick(null) },
                )
                else -> emptyList()
            }

            val seg = (s.pick as? TimelinePick.Clip)?.let { plan.segments.getOrNull(it.index) as? ClipSegment }
            val barKey = if (finding) "find" else if (asking) "ask" else if (cutsOpen) "pauses" else if (reelTab != null) "reel" else if (styleOpen) "style" else if (filterOpen) "filters" else if (voiceOn) "voice" else if (adding != null) "add" else if (cutoutTab != null) "cutout" else if (soundCard != null) "soundcard" else if (adjustOpen != null) "adjust" else if (captionsOpen) "captions" else if (overlaysTab != null) "overlays" else if (cutAt != null) "cut" else if (voiceOn) "voice" else if (filterOpen) "filter" else "${s.pick?.javaClass?.simpleName}:${(s.pick as? TimelinePick.Clip)?.index}:$clipTab"
            androidx.compose.runtime.key(barKey) {
                val cut = cutAt
                val picked = s.pick
                val cardText = (picked as? TimelinePick.Text)?.let { tp -> plan.texts.firstOrNull { it.id == tp.id } }
                val openCard = card
                if (openCard != null && cardText != null) {
                    val (which, tab) = openCard
                    val id = cardText.id
                    // Where it is at the playhead (it moves between its points).
                    val now = if (cardText.keys.isEmpty()) cardText else ItemPoints.text(cardText, pos - cardText.startMs)
                    val onPoint = ItemPoints.near(cardText.keys, cardText.startMs, pos)
                    HalfCard(
                        title = if (which == "Transform") "Transform" else "Text",
                        tabs = if (which == "Transform") TRANSFORM_TABS else TEXT_TABS,
                        tab = tab, onTab = { t -> if (tab == "Type") { vm.endDrag("Type text"); keyboard?.hide() }; card = which to t }, onDone = { closeText() },
                        size = if (which == "Text") CardSize.K else CardSize.S, scrub = if (which == "Text") null else cardScrub,
                    ) {
                        if (which == "Transform") Column {
                            if (onPoint != null) EaseRow(onPoint.ease) { e -> tick(); vm.change("Point ease") { ItemPoints.easeText(it, id, pos, e) } }
                            TransformBody(
                                tab, now.size, now.rotation, now.x, now.y,
                                onSize = { v -> vm.drag { ItemPoints.editText(it, id, pos) { k -> k.copy(size = v) } } },
                                onRotate = { v -> vm.drag { ItemPoints.editText(it, id, pos) { k -> k.copy(rotation = v) } } },
                                onX = { v -> vm.drag { ItemPoints.editText(it, id, pos) { k -> k.copy(x = v) } } },
                                onY = { v -> vm.drag { ItemPoints.editText(it, id, pos) { k -> k.copy(y = v) } } },
                                onEnd = { vm.endDrag("Move text") },
                            )
                        } else TextCardBody(
                            now, plan.vibe, tab,
                            edit = { label, f -> tick(); vm.change(label + if (trackAll) " (track)" else "") { TextTools.edit(it, id, trackAll, f) } },
                            onOpacity = { v -> vm.drag { if (trackAll) TextTools.edit(it, id, true) { t -> t.copy(opacity = v) } else ItemPoints.editText(it, id, pos) { k -> k.copy(opacity = v) } } },
                            onOpacityEnd = { vm.endDrag("Opacity") },
                            onWords = { w -> vm.drag { TextTools.edit(it, id, false) { t -> t.copy(text = w) } } },
                        )
                    }
                } else if (openCard != null && (picked is TimelinePick.Sticker || picked is TimelinePick.Layer || picked is TimelinePick.Audio)) {
                    // Cards for an overlay, a video on top or a sound: Transform, Place, Opacity, Volume.
                    val (which, tab) = openCard
                    val close = { card = null }
                    val st = (picked as? TimelinePick.Sticker)?.let { sp -> plan.stickers.firstOrNull { it.id == sp.id } }
                    val ly = (picked as? TimelinePick.Layer)?.let { lp -> plan.layers.firstOrNull { it.id == lp.id } }
                    val au = (picked as? TimelinePick.Audio)?.let { ap -> plan.audio.firstOrNull { it.id == ap.id } }
                    fun layerAt(p: StudioPlan, id: String): Pair<LayerItem, LayerKey>? = p.layers.firstOrNull { it.id == id }?.let { l -> l to TrackEdits.keyAt(l, pos - l.startMs) }
                    when {
                        which == "Transform" && st != null -> HalfCard(title = "Transform · overlay", tabs = TRANSFORM_TABS, tab = tab, onTab = { card = which to it }, onDone = close, size = CardSize.S, scrub = cardScrub) {
                            val now = if (st.keys.isEmpty()) st else ItemPoints.sticker(st, pos - st.startMs)
                            Column {
                                ItemPoints.near(st.keys, st.startMs, pos)?.let { k -> EaseRow(k.ease) { e -> tick(); vm.change("Point ease") { ItemPoints.easeSticker(it, st.id, pos, e) } } }
                                TransformBody(
                                    tab, now.size, now.rotation, now.x, now.y,
                                    onSize = { v -> vm.drag { p -> ItemPoints.editSticker(p, st.id, pos) { it.copy(size = v) } } },
                                    onRotate = { v -> vm.drag { p -> ItemPoints.editSticker(p, st.id, pos) { it.copy(rotation = v) } } },
                                    onX = { v -> vm.drag { p -> ItemPoints.editSticker(p, st.id, pos) { it.copy(x = v) } } },
                                    onY = { v -> vm.drag { p -> ItemPoints.editSticker(p, st.id, pos) { it.copy(y = v) } } },
                                    onEnd = { vm.endDrag("Move overlay") },
                                )
                            }
                        }
                        which == "Transform" && ly != null -> HalfCard(title = "Transform · video on top", tabs = TRANSFORM_TABS, tab = tab, onTab = { card = which to it }, onDone = close, size = CardSize.S, scrub = cardScrub) {
                            val k = TrackEdits.keyAt(ly, pos - ly.startMs)
                            Column {
                            // On a point: how it moves on to the next.
                            ly.keys.firstOrNull { kotlin.math.abs(ly.startMs + it.atMs - pos) <= 100 }?.let { pk -> EaseRow(pk.ease) { e -> tick(); vm.change("Point ease") { TrackEdits.easeKey(it, ly.id, pos, e) } } }
                            TransformBody(
                                tab, k.w, if (k.rotation > 180f) k.rotation - 360f else k.rotation, k.cx, k.cy,
                                onSize = { v -> vm.drag { p -> layerAt(p, ly.id)?.let { (_, k0) -> TrackEdits.resizeLayer(p, ly.id, v / k0.w.coerceAtLeast(0.01f), pos) } ?: p } },
                                onRotate = { v -> vm.drag { p -> layerAt(p, ly.id)?.let { (_, k0) -> TrackEdits.turnLayer(p, ly.id, v - k0.rotation, pos) } ?: p } },
                                onX = { v -> vm.drag { p -> layerAt(p, ly.id)?.let { (_, k0) -> TrackEdits.moveLayer(p, ly.id, v - k0.cx, 0f, pos) } ?: p } },
                                onY = { v -> vm.drag { p -> layerAt(p, ly.id)?.let { (_, k0) -> TrackEdits.moveLayer(p, ly.id, 0f, v - k0.cy, pos) } ?: p } },
                                onEnd = { vm.endDrag("Move layer") },
                                sizeRange = 0.1f..1.5f, sizeSnaps = listOf(0.5f, 1f), sizeLabel = { "${(it * 100).roundToInt()}% wide" },
                            )
                            }
                        }
                        which == "Place" && ly != null -> HalfCard(title = "Place · video on top", tabs = emptyList(), tab = "", onTab = {}, onDone = close, size = CardSize.S) {
                            PlaceBody { pr -> tick(); vm.change("Layer: ${pr.label}") { TrackEdits.preset(it, ly.id, pr) } }
                        }
                        which == "Opacity" && ly != null -> HalfCard(title = "Opacity · video on top", tabs = emptyList(), tab = "", onTab = {}, onDone = close, size = CardSize.S) {
                            // With points: the opacity at the playhead (down to 0, to fade it in or out).
                            val keyed = ly.keys.isNotEmpty()
                            val o = TrackEdits.keyAt(ly, pos - ly.startMs).opacity
                            PrecisionDial(o * 100f, (if (keyed) 0f else 10f)..100f, 0.3f, { "${it.roundToInt()}%" }, listOf(50f, 100f), { v -> vm.drag { TrackEdits.fadeLayer(it, ly.id, v / 100f, pos) } }, { vm.endDrag("Layer opacity") })
                        }
                        which == "Volume" && ly != null -> HalfCard(title = "Volume · video on top", tabs = emptyList(), tab = "", onTab = {}, onDone = close, size = CardSize.S) {
                            LevelBody(
                                ly.volume, onLevel = { v -> vm.drag { TrackEdits.layerVolume(it, ly.id, v) } }, onEnd = { vm.endDrag("Layer sound") },
                                onMute = { tick(); vm.change(if (ly.volume == 0f) "Layer sound on" else "Layer sound off") { TrackEdits.layerVolume(it, ly.id, if (ly.volume == 0f) 1f else 0f) } },
                                note = "Off by default: the clip under it carries the sound.",
                            )
                        }
                        which == "Volume" && au != null -> HalfCard(title = "Volume · " + soundTitle(soundTargetOf(picked, plan), plan), tabs = emptyList(), tab = "", onTab = {}, onDone = close, size = CardSize.S) {
                            LevelBody(
                                au.volume, onLevel = { v -> vm.drag { TrackEdits.audioVolume(it, au.id, v) } }, onEnd = { vm.endDrag("Sound level") },
                                onMute = { tick(); vm.change(if (au.volume == 0f) "Unmute" else "Mute") { TrackEdits.audioVolume(it, au.id, if (au.volume == 0f) 1f else 0f) } },
                                note = "Fades, ducking and its line over time: Sound card.",
                            )
                        }
                        else -> LaunchedEffect(Unit) { card = null }
                    }
                } else if (cutoutTab != null) {
                    val ci = cutIdx
                    val ccs = plan.segments.getOrNull(ci) as? ClipSegment
                    val tabNow = cutoutTab ?: "Cutout"
                    val clipMs = ccs?.let { c -> val st = TimelineEdits.starts(plan).getOrElse(ci) { 0L }; c.inMs + ((pos - st).coerceIn(0, c.durMs) * c.sourceMs / c.durMs.coerceAtLeast(1)) } ?: 0L
                    fun setCut(label: String, f: (Cutout?) -> Cutout?) = vm.change(label) { p -> p.copy(segments = p.segments.mapIndexed { k, sg -> if (k == ci && sg is ClipSegment) sg.copy(cutout = f(sg.cutout)) else sg }) }
                    HalfCard(title = "Cutout · clip ${plan.segments.take(ci + 1).count { it is ClipSegment && !it.tail }}", tabs = CUTOUT_TABS, tab = tabNow, onTab = { cutoutTab = it }, onDone = { cutoutTab = null }, size = CardSize.S) {
                        // Ready once the masks are made; a cutout with none (and nothing finding them) starts finding.
                        val ready = remember(ci, maskVersion, cutWork[ci]?.working) { cutSource(ci)?.let { (u, a, b) -> CutoutMasks.has(context, u, a, b) } ?: false }
                        LaunchedEffect(ci, ccs?.cutout != null, ready) { if (ccs?.cutout != null && !ready && cutWork[ci] == null) findRider(ci) }
                        CutoutCardBody(
                            tabNow, ccs?.cutout, cutWork[ci], ready,
                            CutoutActions(
                                set = { label, f -> tick(); setCut(label, f) },
                                setAll = { label, f ->
                                    tick()
                                    vm.change(label) { p -> p.copy(segments = p.segments.map { sg -> if (sg is ClipSegment && CutoutMasks.fits(sg)) sg.copy(cutout = f(sg.cutout)) else sg }) }
                                    plan.segments.forEachIndexed { k, sg -> if (sg is ClipSegment && CutoutMasks.fits(sg) && f(sg.cutout) != null) findRider(k) }
                                },
                                find = { cutWork.remove(ci); findRider(ci) },
                                keepEditing = { cutoutTab = null },
                            ),
                            still = cutStills[ci],
                            count = CutoutCount(
                                plan.segments.count { it is ClipSegment && CutoutMasks.fits(it) },
                                plan.segments.count { it is ClipSegment && it.cutout != null && CutoutMasks.fits(it) },
                            ),
                        )
                    }
                } else if (soundCard != null) {
                    val kinds = buildList {
                        add(TrackKind.CLIPS)
                        if (s.voiceTakes(plan).isNotEmpty()) add(TrackKind.VOICE_OVER)
                        if ((s.musicUri != null && !plan.sound.musicOff) || plan.audio.any { it.kind == TrackKind.MUSIC }) add(TrackKind.MUSIC)
                        if (plan.audio.any { it.kind == TrackKind.DETACHED }) add(TrackKind.DETACHED)
                        if (plan.audio.any { it.kind == TrackKind.ENGINE }) add(TrackKind.ENGINE)
                        if (plan.layers.any { it.volume > 0f }) add(TrackKind.LAYERS)
                    }
                    val target = soundTargetOf(picked, plan)
                    val tabNow = soundCard?.takeIf { it in SOUND_ITEM_TABS } ?: "Volume"
                    // Per sound: the timeline stays above it, and tapping another sound moves the card there.
                    HalfCard(title = soundTitle(target, plan), tabs = SOUND_ITEM_TABS, tab = tabNow, onTab = { soundCard = it }, onDone = { soundCard = null }, size = CardSize.S) {
                        SoundItemBody(
                            tabNow, target, vm, s, plan, pos, kinds,
                            SoundActions(
                                dragMix = { f -> vm.drag { it.copy(mix = f(it.mix)) } },
                                dragShape = { f -> vm.drag { it.copy(sound = f(it.sound)) } },
                                end = { label -> vm.endDrag(label) },
                                setMix = { label, f -> tick(); vm.change(label) { it.copy(mix = f(it.mix)) } },
                                setShape = { label, f -> tick(); vm.change(label) { it.copy(sound = f(it.sound)) } },
                                seek = { ms -> seekTo(ms) },
                            ),
                            onAddMusic = { pickSoundFile.launch(arrayOf("audio/*")) },
                            onNote = { flash = it },
                            onCompare = { preview.original = it },
                        )
                    }
                } else if (adjustOpen != null) {
                    val t = adjustOpen ?: AdjustTarget.Item("")
                    // A block with points: its look at the playhead.
                    val a = Adjusts.get(plan, t, pos)
                    var presets by remember { mutableStateOf(vm.adjustPresets()) }
                    val title = when (t) {
                        is AdjustTarget.Clip -> "Adjust · clip ${plan.segments.take(t.index + 1).count { it is ClipSegment && !it.tail }}"
                        is AdjustTarget.Layer -> "Adjust · video on top"
                        is AdjustTarget.Item -> plan.adjusts.firstOrNull { it.id == t.id }?.let { b -> "Adjust · " + (b.name.takeIf { n -> n.isNotBlank() && n != "Whole Reel" } ?: "whole Reel") } ?: "Adjust"
                        is AdjustTarget.New -> plan.adjusts.firstOrNull { it.id == t.id }?.let { b -> "Adjust · " + b.name.ifBlank { "block" } } ?: "Adjust · new, from ${clock(t.fromMs)}"
                    }
                    val blockId = (t as? AdjustTarget.Item)?.id ?: (t as? AdjustTarget.New)?.id
                    HalfCard(
                        title = title, tabs = ADJUST_TABS, tab = adjustTab, onTab = { adjustTab = it },
                        // Closing selects the block it made or changed.
                        onDone = { if (t is AdjustTarget.New && plan.adjusts.any { it.id == t.id }) vm.pick(TimelinePick.Adjust(t.id)); adjustOpen = null },
                        size = CardSize.S,
                        action = blockId?.let { id -> "Whole Reel" to { tick(); vm.change("Whole Reel") { Adjusts.stretchWhole(it, id) }; flash = "Over the whole Reel" } }
                            ?: (t as? AdjustTarget.Clip)?.let { ct -> "Every clip" to { tick(); vm.change("Adjust on every clip") { ClipTools.adjustAll(it, ct.index) }; flash = "On every clip" } },
                        scrub = if (t is AdjustTarget.Clip || t is AdjustTarget.Layer) null else cardScrub,
                    ) {
                        // A block on a point: how the look changes on to the next.
                        (t as? AdjustTarget.Item)?.let { it2 -> plan.adjusts.firstOrNull { it.id == it2.id } }?.let { b ->
                            b.keys.firstOrNull { kotlin.math.abs(b.startMs + it.atMs - pos) <= 100 }?.takeIf { it != b.keys.last() }?.let { pk ->
                                EaseRow(pk.ease) { e -> tick(); vm.change("Adjust point ease") { Adjusts.easeKey(it, b.id, pos, e) } }
                            }
                        }
                        // A clip's looks (they were its Look panel) and the style's own colour, over its sliders.
                        val lookClip = (t as? AdjustTarget.Clip)?.let { ct -> plan.segments.getOrNull(ct.index) as? ClipSegment }
                        if (lookClip != null && adjustTab == "Adjust") ClipLookRow(
                            a, lookClip.color.look,
                            onLook = { name, look ->
                                tick()
                                vm.change("Look: $name") { p -> ClipTools.color(Adjusts.edit(p, t) { look }, (t as AdjustTarget.Clip).index) { c -> ClipColor(look = c.look) } }
                            },
                            onStyle = { tick(); vm.change(if (lookClip.color.look) "Style's colour off" else "Style's colour on") { p -> ClipTools.color(p, (t as AdjustTarget.Clip).index) { c -> c.copy(look = !c.look) } } },
                        )
                        AdjustCardBody(
                            adjustTab, a, presets,
                            AdjustActions(
                                drag = { f -> vm.drag { Adjusts.edit(it, t, pos, f) } },
                                end = { label -> vm.endDrag(label) },
                                set = { label, f -> tick(); vm.change(label) { Adjusts.edit(it, t, pos, f) } },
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
                    // A still of the clip at the playhead (or the first), for the pictures to sit on.
                    val stillId = ((plan.segments.getOrNull(TimelineEdits.at(plan, pos).first) as? ClipSegment) ?: plan.segments.filterIsInstance<ClipSegment>().firstOrNull())?.bit?.momentId
                    val ovFrame by produceState<android.graphics.Bitmap?>(null, stillId, s.thumbs[stillId]) {
                        val f = s.thumbs[stillId] ?: return@produceState
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { android.graphics.BitmapFactory.decodeFile(f.path) }.getOrNull() }
                    }
                    val ovPics = remember(s.options.accent) { OverlayPics(context, s.options.accent) }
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
                                setCards = { label, f -> vm.setCards(f); flash = label },
                                titleLength = { ms -> tick(); vm.titleLength(ms) },
                            ),
                            titleMs = plan.titleOverMs.takeIf { it > 0 } ?: plan.segments.firstOrNull { it is TitleSegment }?.durMs,
                            pics = ovPics, frame = ovFrame, card = ovIn?.card, vibe = plan.vibe,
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
                        onPick = { t -> tick(); vm.change("Transition") { ClipTools.transition(it, cut, t.copy(byHand = true)) }; loopAt = at },
                        onLength = { t -> loopAt = null; vm.drag { ClipTools.transition(it, cut, t.copy(byHand = true)) } },
                        onLengthEnd = { vm.endDrag("Transition length"); loopAt = at },
                        onPreview = { if (loopAt != null) { loopAt = null; active.pause() } else loopAt = at },
                        onAll = { vm.change("Transition on all cuts") { ClipTools.transitionAll(it, tr.copy(byHand = false)) }; flash = "${tr.kind.label} on every cut" },
                        onDone = { cutAt = null; loopAt = null; active.pause() },
                    )
                } else if (finding) {
                    ToolSearch(
                        index = buildList {
                            fun go(t: ToolTab, tab: String?, act: () -> Unit) = add(Found(t, emptyList(), tab?.let { leaf(t.icon, it, action = act) }, if (tab == null) t.label else "${t.label} › $tab"))
                            ToolTab.entries.forEach { t -> go(t, null) { openTool(t) } }
                            STYLE_TABS.forEach { k -> go(ToolTab.STYLE, k) { styleTab = k; styleOpen = true } }
                            CAPTION_TABS.forEach { k -> go(ToolTab.CAPTIONS, k) { captionLine = null; captionTab = if (k == "Words") CaptionTab.WORDS else CaptionTab.LOOK; captionsOpen = true } }
                            OVERLAY_TABS.forEach { k -> go(ToolTab.ONVIDEO, k) { overlaysTab = k } }
                            SOUND_ITEM_TABS.forEach { k -> go(ToolTab.SOUND, k) { soundCard = k } }
                            ADJUST_TABS.forEach { k -> go(ToolTab.ADJUST, k) { adjustTab = k; adjustOpen = vm.adjustTarget() } }
                            CUTOUT_TABS.forEach { k -> go(ToolTab.CUTOUT, k) { cutIdx = TimelineEdits.at(plan, pos).first; cutoutTab = k } }
                            ADD_TABS.forEach { k -> go(ToolTab.ADD, k) { addTabNow = k; adding = if (k == "Video on top") AddWhat.LAYER else AddWhat.CLIP } }
                        },
                        onPick = { f ->
                            finding = false
                            val n = f.node
                            if (n == null) openTool(f.tab) else n.action?.invoke()
                        },
                        onClose = { finding = false },
                    )
                } else if (asking) {
                    HalfCard(title = "Ask Studio", tabs = emptyList(), tab = "", onTab = {}, onDone = { asking = false; askReply = null; askIdeas = false }) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // What Studio suggests: the jump cuts it left in, and graphics the style suggests.
                            val cutsLeft = EditSuggestions.cuts(plan).filter { it.key !in keptCuts }
                            if (cutsLeft.isNotEmpty()) CardOption(if (cutsLeft.size == 1) "1 pause to cut ›" else "${cutsLeft.size} pauses to cut ›", false, Modifier.fillMaxWidth()) { pausesAll = true; cutsOpen = true }
                            val bo = behindOffer
                            if (bo != null && behindFound == bo.first) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CardOption("Put “${bo.second.text.take(24)}” behind you?", false, Modifier.weight(1f)) { tick(); vm.change("Title behind you") { StyleCutouts.apply(it, bo.first, bo.second.id) }; flash = "Behind you · trim it on the Cutout row" }
                                Text("No thanks", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button) { vm.change("No thanks") { StyleCutouts.decline(it) } }.padding(10.dp))
                            }
                            val suggestion = Overlays.of(plan, s.options).let { Overlays.suggestion(plan.vibe, it) }.takeIf { noThanks != plan.vibe }
                            if (suggestion != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CardOption(suggestion.label, false, Modifier.weight(1f)) { tick(); vm.setOverlays(suggestion.label.removeSuffix("?")) { suggestion.set } }
                                Text("No thanks", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button) { noThanks = plan.vibe }.padding(10.dp))
                            }
                            EditorAsk(
                                vm, s, reply = askReply, ideas = askIdeas,
                                onSend = { t -> val (line, other) = vm.askChange(t); askReply = line; if (other) askIdeas = true },
                                onIdea = { key -> asking = false; vm.editIdea(key) },
                                onClose = { asking = false; askReply = null; askIdeas = false },
                            )
                        }
                    }
                } else if (cutsOpen) {
                    val clipPick = (picked as? TimelinePick.Clip)?.index
                    val perClip = clipPick != null && !pausesAll
                    val all = EditSuggestions.cuts(plan).filter { it.key !in keptCuts && (!perClip || it.index == clipPick) }
                    HalfCard(
                        title = if (perClip) "Pauses · clip ${plan.segments.take((clipPick ?: 0) + 1).count { it is ClipSegment && !it.tail }}" else "Pauses · whole Reel",
                        tabs = emptyList(), tab = "", onTab = {}, onDone = { cutsOpen = false; pausesAll = false },
                        size = if (perClip) CardSize.S else CardSize.M,
                        action = if (clipPick != null) (if (perClip) "Every clip" else "This clip") to { pausesAll = perClip } else null,
                        scrub = if (perClip) null else cardScrub,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (all.isEmpty()) {
                                Text("Nothing left to cut here.", style = RtType.body, color = RtColors.TextSecondary)
                            } else {
                                Text("Jump cuts: pauses, “umm”s and things said twice. Nothing is cut until you say so.", style = RtType.caption, color = RtColors.TextSecondary)
                                CardOption(if (all.size == 1) "Cut it" else "Cut all ${all.size}", false, Modifier.fillMaxWidth()) {
                                    val keys = all.map { it.key }.toSet()
                                    vm.change("Jump cuts") { p -> EditSuggestions.applyAll(p, EditSuggestions.cuts(p).filter { it.key in keys }) }; flash = "Cut ${all.size}"
                                }
                                all.forEach { c ->
                                    val at = plan.startOf(c.index) + c.fromMs
                                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(c.why, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                                            Text("At ${clock(at)} · clip ${c.index + 1}", style = RtType.caption, color = RtColors.TextSecondary)
                                        }
                                        Text("Play", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Play around it") { seekTo((at - 1_200).coerceAtLeast(0)); active.play() }.padding(10.dp))
                                        Text("Keep", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button) { keptCuts = keptCuts + c.key }.padding(10.dp))
                                        Text("Cut", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clickable(role = Role.Button) { vm.change("Jump cut") { p -> EditSuggestions.cuts(p).firstOrNull { it.key == c.key }?.let { x -> EditSuggestions.apply(p, x) } ?: p } }.padding(10.dp))
                                    }
                                }
                            }
                        }
                    }
                } else if (reelTab != null) {
                    val rt = reelTab ?: "Quality"
                    HalfCard(title = "Reel", tabs = listOf("Quality", "Safe zones", "History"), tab = rt, onTab = { reelTab = it }, onDone = { reelTab = null }) {
                        when (rt) {
                            "Quality" -> QualityPicker(
                                s.quality, plan.totalMs, choices = qualityChoices, onPick = vm::setQuality,
                                loudness = plan.sound.loudness,
                                onLoudness = { on -> vm.change(if (on) "Ready for Reels" else "Sound as mixed") { it.copy(sound = it.sound.copy(loudness = on)) } },
                            )
                            "Safe zones" -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Show safe zones", style = RtType.body, color = RtColors.TextPrimary)
                                    Text("Where Instagram's buttons and caption sit over the video", style = RtType.caption, color = RtColors.TextSecondary)
                                }
                                androidx.compose.material3.Switch(safe, onCheckedChange = { safe = it }, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = RtColors.Primary))
                            }
                            else -> HistoryBody(
                                s.steps, plan.markers,
                                onUndoTo = { vm.undoTo(it) },
                                onSeek = { ms -> seekTo(ms); scope.launch { scroll.animateScrollTo(map.x(ms).roundToInt()) } },
                                onDeleteMark = { id -> vm.change("Delete marker") { TrackEdits.deleteMarker(it, id) } },
                                onDismiss = { reelTab = null },
                            )
                        }
                    }
                } else if (styleOpen) {
                    HalfCard(title = "Style", tabs = STYLE_TABS, tab = styleTab, onTab = { styleTab = it }, onDone = { styleOpen = false }, scrub = cardScrub) {
                        if (styleTab == "Styles") {
                            val nav = com.ridetrack.app.ui.nav.LocalNavigate.current
                            StyleCardBody(vm, s, onAll = { styleOpen = false; nav(com.ridetrack.app.ui.nav.Routes.STYLES) })
                        } else {
                            // Every cut's style and length at once; a cut set by hand keeps its own unless asked.
                            val nearCut = remember(plan, pos) { ClipTools.cuts(plan).minByOrNull { kotlin.math.abs(plan.startOf(it) - pos) } }
                            ReelTransitions(
                                plan,
                                onSet = { label, t, all -> tick(); vm.change(label) { ClipTools.transitionReel(it, t, all) }; nearCut?.let { loopAt = plan.startOf(it) } },
                                onDrag = { t -> loopAt = null; vm.drag { ClipTools.transitionReel(it, t, false) } },
                                onDragEnd = { vm.endDrag("Transition length"); nearCut?.let { loopAt = plan.startOf(it) } },
                            )
                        }
                    }
                } else if (filterOpen) {
                    // Each filter shows on the video as it's tapped. It goes under every graphic.
                    HalfCard(title = "Filters", tabs = emptyList(), tab = "", onTab = {}, onDone = { filterOpen = false }, size = CardSize.S, scrub = cardScrub) {
                        FilterPanel(vm, s.options, onPicked = { f -> tick(); flash = f.label }, header = false) { filterOpen = false }
                    }
                } else if (voiceOn) {
                    HalfCard(
                        title = "Voice-over", tabs = emptyList(), tab = "", onTab = {},
                        onDone = { if (s.recordingAt != null) { vm.stopTake(); active.pause(); preview.setLevel(1f) }; voiceOn = false },
                    ) {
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
                            header = false,
                            onBack = { if (s.recordingAt != null) { vm.stopTake(); active.pause(); preview.setLevel(1f) }; voiceOn = false },
                        )
                    }
                } else if (adding != null) {
                    val what = adding ?: AddWhat.CLIP
                    val replacing = what == AddWhat.REPLACE
                    val clipNo = (picked as? TimelinePick.Clip)?.let { cp -> plan.segments.take(cp.index + 1).count { it is ClipSegment && !it.tail } }
                    HalfCard(
                        title = if (replacing) "Replace clip ${clipNo ?: ""} · same length" else "Add",
                        tabs = if (replacing) emptyList() else ADD_TABS,
                        tab = if (replacing) "Clips" else addTabNow,
                        onTab = { t -> addTabNow = t; adding = if (t == "Video on top") AddWhat.LAYER else AddWhat.CLIP },
                        onDone = { adding = null },
                        scrub = cardScrub,
                    ) {
                        AddCardBody(
                            vm, s, what, marker = !replacing && addTabNow == "Marker",
                            onMarker = { vm.addMarker(); flash = "Marker at the playhead"; adding = null },
                            onDone = { adding = null },
                        )
                    }
                } else if (!voiceOn && !(picked is TimelinePick.Clip && seg != null && clipTab != ClipTab.EDIT)) {
                    // At most 5 icons, never scrolling: a parent opens its own set, ‹ goes back up.
                    if (picked == null) {
                        val cutOk = (plan.segments.getOrNull(TimelineEdits.at(plan, pos).first) as? ClipSegment)?.let { CutoutMasks.fits(it) } == true
                        val g = toolGroup
                        if (g == null) ToolTabs { gr -> if (gr.tools.size == 1) openTool(gr.tools[0]) else toolGroup = gr }
                        else ToolBar(
                            g.tools.map { t ->
                                if (t == ToolTab.CUTOUT && !cutOk) why(t.icon, t.label, "Cutouts work on clips that play forwards")
                                else leaf(t.icon, t.label) { openTool(t) }
                            },
                            label = g.label, onClose = { toolGroup = null },
                        )
                    } else {
                        // Something selected: only its tools, its name on the left, ✕ back to the tabs.
                        ToolBar(toolTree(picked, seg), label = pickLabel(picked), onClose = { vm.pick(null) })
                    }
                } else if (!voiceOn && picked is TimelinePick.Clip && seg != null) {
                    // The clip's own cards: Speed, Volume, Crop and Slip (the clip plays round and round meanwhile).
                    val i = picked.index
                    val close = { clipTab = ClipTab.EDIT; active.pause() }
                    val clipNo = plan.segments.take(i + 1).count { it is ClipSegment && !it.tail }
                    when (clipTab) {
                        ClipTab.SPEED -> HalfCard(
                            title = "Speed · " + (if (seg.speedPoints.size >= 2) "curve" else speedLabel(seg.speed)) +
                                (panelFrom?.second?.takeIf { kotlin.math.abs(it - seg.durMs) > 50 }?.let { " · ${clock(it)} → ${clock(seg.durMs)}" } ?: " · ${clock(seg.durMs)}"),
                            tabs = listOf("Steady", "Curve"), tab = speedTab, onTab = { speedTab = it }, onDone = close, size = CardSize.S,
                            action = "Every clip" to { tick(); vm.change("Speed on every clip") { p -> ClipTools.speedAll(p, i) }; flash = "Speed on every clip" },
                        ) {
                            SpeedPanel(
                                seg,
                                onSpeed = { v -> vm.drag { ClipTools.speed(it, i, v) } },
                                onSpeedEnd = { vm.endDrag("Speed") },
                                onRamp = { r -> vm.change("Speed curve") { ClipTools.ramp(it, i, r) } },
                                onReverse = { vm.reverse(i) },
                                onFreeze = { vm.freeze() },
                                onMute = {},
                                onBack = close,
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
                                curve = speedTab == "Curve",
                            )
                        }
                        ClipTab.VOLUME -> HalfCard(title = "Volume · clip $clipNo", tabs = emptyList(), tab = "", onTab = {}, onDone = close, size = CardSize.S) {
                            LevelBody(
                                seg.volume,
                                onLevel = { v -> vm.drag { TimelineEdits.volume(it, i, v) } },
                                onEnd = { vm.endDrag("Clip volume") },
                                onMute = { tick(); vm.change(if (seg.volume == 0f) "Unmute" else "Mute") { TimelineEdits.volume(it, i, if (seg.volume == 0f) 1f else 0f) } },
                                note = "Voice and engine lines over time are in Sound.",
                            )
                        }
                        ClipTab.FRAME -> HalfCard(
                            title = "Crop · clip $clipNo", tabs = CROP_TABS, tab = cropTab, onTab = { cropTab = it }, onDone = close,
                            action = "Reset" to { tick(); vm.change("Reset crop") { p -> ClipTools.clearFrame(p, i).let { q -> if (seg.flip) ClipTools.flip(q, i) else q }.let { q -> var r = q; repeat(((360 - seg.rotation) % 360) / 90) { r = ClipTools.rotate(r, i) }; r } } },
                        ) {
                            Column {
                            // On a crop point: how the crop moves on to the next.
                            val cropLocal = pos - plan.startOf(i)
                            if (ClipTools.moving(seg)) seg.frame.firstOrNull { kotlin.math.abs(it.atMs - cropLocal) <= 100 }?.takeIf { it != seg.frame.last() }?.let { fk ->
                                EaseRow(fk.ease) { e -> tick(); vm.change("Crop point ease") { ClipTools.easeFrame(it, i, fk.atMs, e) } }
                            }
                            CropPanel(
                                seg,
                                onRotate = { tick(); vm.change("Rotate") { ClipTools.rotate(it, i) } },
                                onMirror = { tick(); vm.change("Mirror") { ClipTools.flip(it, i) } },
                                onPushIn = { tick(); vm.change("Slow push-in") { p -> ClipTools.reframe(ClipTools.reframe(ClipTools.clearFrame(p, i), i, 0), i, seg.durMs, dZoom = 0.25f) } },
                                onPunch = { tick(); vm.change("Punch-in") { ClipTools.punchIn(it, i) } },
                                onReset = {},
                                onBack = close,
                                onShape = { b -> tick(); vm.change(if (b == null) "No frame" else "Frame ${FrameBox.SHAPES.firstOrNull { it.second == b.aspect }?.first ?: ""}") { ClipTools.box(it, i, b) } },
                                tab = cropTab,
                            )
                            }
                        }
                        ClipTab.SLIP -> HalfCard(title = "Other part · clip $clipNo", tabs = emptyList(), tab = "", onTab = {}, onDone = close, size = CardSize.S) {
                            // Which part of the recording plays: the dial slides it, the length stays.
                            val most = (seg.bit.clipDurationMs - seg.sourceMs).coerceAtLeast(1)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PrecisionDial(
                                    seg.inMs.toFloat(), 0f..most.toFloat(), 8f, { "Starts ${clock(it.toLong())} in · ${clock(most)} to choose from" }, listOf(0f, most.toFloat()),
                                    onChange = { v -> vm.drag { p -> (p.segments.getOrNull(i) as? ClipSegment)?.let { c0 -> ClipTools.slip(p, i, v.toLong() - c0.inMs) } ?: p } },
                                    onEnd = { vm.endDrag("Other part") },
                                )
                                Text("Drag for an earlier or later part of the same recording; its length stays.", style = RtType.caption, color = RtColors.TextTertiary)
                            }
                        }
                        ClipTab.CAMS -> {
                            val main = remember(seg.bit.momentId) { vm.momentFile(seg.bit.momentId) }
                            val base = remember(seg.bit.momentId) { main?.let { com.ridetrack.app.moments.DualLayout.read(it) } ?: com.ridetrack.app.moments.DualLayout() }
                            val points = StudioCams.points(seg, base)
                            val start = plan.startOf(i)
                            val at = StudioCams.clipMs(seg, pos - start)
                            val shown = camsEdit?.takeIf { it.first == i }?.second
                                ?: if (seg.camsKeys.isNotEmpty()) com.ridetrack.app.moments.DualMotion.layoutAt(points, at) else seg.cams ?: base
                            // A point's place in the piece (Reel time from its start), and back.
                            fun local(clipMs: Long) = ((clipMs - seg.inMs) * seg.durMs / seg.sourceMs.coerceAtLeast(1)).coerceIn(0, seg.durMs)
                            HalfCard(
                                title = "Cameras · clip $clipNo", tabs = emptyList(), tab = "", onTab = {}, onDone = close, size = CardSize.S,
                                action = "Every both-camera clip" to {
                                    tick()
                                    camsEdit = null
                                    vm.change("Cameras on every both-camera clip") { p -> StudioCams.setAll(p, shown) { it in duals } }
                                    flash = "Laid out the same on every both-camera clip"
                                },
                            ) {
                                CamsPanel(
                                    shown,
                                    own = seg.cams != null || seg.camsKeys.isNotEmpty() || camsEdit?.first == i,
                                    keys = seg.camsKeys.map { k -> local(k.atMs) to (kotlin.math.abs(k.atMs - at) <= StudioCams.SAME_MS) },
                                    onChange = { l -> tick(); camsEdit = Triple(i, l, at) },
                                    onAddKey = {
                                        tick()
                                        camsEdit = null
                                        vm.change("Layout point") { p -> StudioCams.addKey(p, i, at, base) }
                                        flash = "Point at ${clock(pos - start)} · change the layout to set it"
                                    },
                                    onGoTo = { k -> seg.camsKeys.getOrNull(k)?.let { key -> active.pause(); seekTo(start + local(key.atMs)) } },
                                    onRemove = { k -> seg.camsKeys.getOrNull(k)?.let { key -> tick(); vm.change("Take out layout point") { p -> StudioCams.removeKey(p, i, key.atMs) } } },
                                    onClear = { tick(); vm.change("Clear layout points") { p -> StudioCams.clearKeys(p, i) }; flash = "Layout points cleared" },
                                    // At a point (not the last): how the cameras move on to the next.
                                    ease = StudioCams.keyNear(seg, at)?.takeIf { it != seg.camsKeys.last() }?.ease,
                                    onEase = { e -> tick(); vm.change("Layout point ease") { p -> StudioCams.easeKey(p, i, at, e) } },
                                )
                            }
                        }
                        ClipTab.EDIT -> Unit
                    }
                }
            }
            s.toast?.let { Text(it, style = RtType.caption, color = RtColors.TextPrimary) }
        }
    }

        // ---- sheets over the editor
        val pickVideos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris -> if (uris.isNotEmpty()) vm.addPhoneVideos(uris) }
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
