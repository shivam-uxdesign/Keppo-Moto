package com.ridetrack.app.studio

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
import androidx.compose.foundation.combinedClickable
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

/** Block names on the timeline: a little larger and firmer than captions, to read at a glance. */
internal val BLOCK_LABEL = RtType.caption.copy(fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)

/** Each kind of block's own colour on the timeline (never two alike). */
internal object BlockColors {
    val CAPTION = Color(0x5560A5FA)
    val TEXT = Color(0x55FFC83D)
    val OVERLAY = Color(0x55F472B6)
    val LAYER = Color(0x55FB923C)
    val LIVE = Color(0x55A78BFA)
    val CUTOUT = Color(0x552DD4BF)
    val ADJUST = Color(0x5594A3B8)
}

/** A track's switch on its row: off = hidden (eye) or muted (speaker). */
internal class RowToggle(val off: Boolean, val sound: Boolean, val flip: () -> Unit)

/** A group of timeline rows, [count] high, named on the left (or its eye or speaker). Nothing at all when empty. */
@Composable
internal fun Rows(
    count: Int, name: String, icon: ImageVector, toggle: RowToggle? = null,
    /** A row of the stack: hold its name and drag up or down; gets how many rows it moved (negative: up). */
    move: ((Int) -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    if (count <= 0) return
    var dy by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    // A row is ROW high with 3 dp between rows (the timeline's column spacing).
    val stepPx = with(density) { (ROW + 3.dp).toPx() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val moveNow by rememberUpdatedState(move)
    Box(
        Modifier.fillMaxWidth().height(ROW * count)
            .zIndex(if (held) 5f else 0f)
            .graphicsLayer { translationY = dy; if (held) { shadowElevation = 8.dp.toPx(); alpha = 0.92f } },
    ) {
        content()
        RowName(
            name, icon, toggle,
            drag = if (move == null) null else Modifier.pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { held = true; dy = 0f; haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                    onDragEnd = { val n = (dy / stepPx).roundToInt(); held = false; dy = 0f; if (n != 0) moveNow?.invoke(n) },
                    onDragCancel = { held = false; dy = 0f },
                ) { ch, amount -> ch.consume(); dy += amount.y }
            },
            held = held,
        )
    }
}

/**
 * The timeline's left edge, in the rows' own coordinates (it moves as the timeline scrolls):
 * row names stay pinned there, and block labels slide along so they're never off screen.
 */
internal val LocalRowLeft = androidx.compose.runtime.staticCompositionLocalOf<() -> Int> { { 0 } }

/** The snapping guide's place on the timeline (px from its start), or null when nothing's snapped. */
internal val LocalGuide = androidx.compose.runtime.staticCompositionLocalOf { androidx.compose.runtime.mutableStateOf<Float?>(null) }

/**
 * Trimming a selected block by its edges: (which block, its start or end, ms since the drag began,
 * direction, fast) → the Reel time it snapped onto (for the guide line), or null; then the end.
 */
internal class EdgeTrim(val drag: (TimelinePick, Boolean, Long, Int, Boolean) -> Long?, val end: () -> Unit)
internal val LocalEdgeTrim = androidx.compose.runtime.staticCompositionLocalOf<EdgeTrim?> { null }

/** Faster than this (px per ms) a drag passes through snap points. */
internal const val FAST_PX_PER_MS = 0.6f

/** The fixed column of row names: an icon over the row's left edge, named for TalkBack. */
@Composable
internal fun RowName(name: String, icon: ImageVector, toggle: RowToggle? = null, drag: Modifier? = null, held: Boolean = false) {
    val left = LocalRowLeft.current
    Box(
        Modifier
            .offset { IntOffset(left(), 0) }
            .zIndex(4f)
            .width(ROW_NAME_W)
            .fillMaxHeight()
            .background(if (held) RtColors.SurfaceRaised else RtColors.Background)
            .then(drag ?: Modifier)
            .then(
                if (toggle == null) Modifier.semantics { contentDescription = name }
                else Modifier.clickable(role = Role.Switch, onClickLabel = if (toggle.off) (if (toggle.sound) "Unmute $name" else "Show $name") else (if (toggle.sound) "Mute $name" else "Hide $name"), onClick = toggle.flip)
                    .semantics { contentDescription = name + if (toggle.off) (if (toggle.sound) ", muted" else ", hidden") else "" },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // What the row holds (its icon), and over it the switch (eye or speaker) for rows that have one.
        val tint = if (toggle?.off == true) RtColors.TextTertiary else RtColors.TextSecondary
        if (toggle == null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Icon(icon, contentDescription = null, tint = RtColors.TextSecondary, modifier = Modifier.size(14.dp))
            val sw = when {
                toggle.sound -> if (toggle.off) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp
                else -> if (toggle.off) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility
            }
            Icon(sw, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        }
        // A row that moves: a grip line at its left edge.
        if (drag != null) Box(Modifier.align(Alignment.CenterStart).padding(start = 2.dp).width(2.dp).height(16.dp).clip(RoundedCornerShape(1.dp)).background(RtColors.Outline))
    }
}

/**
 * A block on a timeline row, from [startMs] for [durMs]. Tap selects it. With [onDrop], hold it
 * and drag: sideways moves it in time, up or down to another row; [onDrop] gets how far (ms) and
 * how many rows (negative: up).
 */
@Composable
internal fun TrackBlock(
    label: String,
    startMs: Long,
    durMs: Long,
    row: Int,
    map: TimeMap,
    color: Color,
    selected: Boolean,
    hidden: Boolean = false,
    onClick: () -> Unit,
    /** While moving: (start it would have, its length, direction) → the start to snap to and where the guide goes. */
    snap: ((Long, Long, Int) -> Pair<Long, Long>?)? = null,
    /** A sound's level along the block (0..1 of its length → 0..1.5), drawn as a shape: fades and points show as you change them. */
    envelope: ((Float) -> Float)? = null,
    /** What this block is, so its edges can be trimmed while it's selected. */
    trim: TimelinePick? = null,
    /** A small picture of what the block is (a ride card, the cut-out rider), before its name. */
    thumb: androidx.compose.ui.graphics.ImageBitmap? = null,
    /** What kind of thing it is, before its name when there's no picture. */
    icon: ImageVector? = null,
    onDrop: ((deltaMs: Long, rows: Int) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val pxPerMs = map.pxPerMs
    val guide = LocalGuide.current
    val snapNow by rememberUpdatedState(snap)
    val startNow by rememberUpdatedState(startMs)
    val durNow by rememberUpdatedState(durMs)
    val mapNow by rememberUpdatedState(map)
    // Where the block shows while moving: the finger, or the snap point it's pulled onto.
    var shown by remember { mutableFloatStateOf(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val rowPx = with(density) { ROW.toPx() }
    val drop by rememberUpdatedState(onDrop)
    val perMs by rememberUpdatedState(pxPerMs)
    Box(
        Modifier.offset { IntOffset((map.x(startMs) + (if (held) shown else dx)).roundToInt(), (row * rowPx + dy).roundToInt()) }
            .zIndex(if (held) 1f else 0f)
            .width(with(density) { (map.xEnd(startMs + durMs.coerceAtLeast(200)) - map.x(startMs)).toDp() }).height(ROW - 4.dp)
            .graphicsLayer {
                alpha = if (hidden && !held) 0.3f else 1f
                if (held) { scaleY = 1.08f; shadowElevation = 8.dp.toPx() }
            }
            .clip(RoundedCornerShape(6.dp)).background(color)
            .then(
                if (envelope == null) Modifier else Modifier.drawBehind {
                    // The level as a filled shape from the bottom; 100% sits at two thirds of the height.
                    val n = 48
                    val path = androidx.compose.ui.graphics.Path()
                    path.moveTo(0f, size.height)
                    for (k in 0..n) {
                        val f = k / n.toFloat()
                        val lv = envelope(f).coerceIn(0f, 1.5f) / 1.5f
                        path.lineTo(f * size.width, size.height * (1f - lv))
                    }
                    path.lineTo(size.width, size.height)
                    path.close()
                    drawPath(path, Color.White.copy(alpha = 0.22f))
                },
            )
            .then(if (selected || held) Modifier.border(2.dp, RtColors.Primary, RoundedCornerShape(6.dp)) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .then(
                if (onDrop == null) Modifier else Modifier.pointerInput(Unit) {
                    var lastT = 0L
                    var lastSnap: Long? = null
                    detectDragGesturesAfterLongPress(
                        onDragStart = { held = true; dx = 0f; dy = 0f; shown = 0f; lastT = 0L; lastSnap = null; haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                        onDragEnd = {
                            val ms = (shown / perMs).toLong()
                            val rows = (dy / rowPx).roundToInt()
                            held = false; dx = 0f; dy = 0f; shown = 0f; guide.value = null
                            if (ms != 0L || rows != 0) drop?.invoke(ms, rows)
                        },
                        onDragCancel = { held = false; dx = 0f; dy = 0f; shown = 0f; guide.value = null },
                    ) { ch, amount ->
                        ch.consume(); dx += amount.x; dy += amount.y
                        // Moving fast passes through snap points; slowing near one pulls onto it.
                        val now = ch.uptimeMillis
                        val fast = lastT > 0 && kotlin.math.abs(amount.x) / (now - lastT).coerceAtLeast(1) > FAST_PX_PER_MS
                        lastT = now
                        val dir = if (amount.x > 0) 1 else if (amount.x < 0) -1 else 0
                        val raw = startNow + (dx / perMs).toLong()
                        val hit = if (fast || dir == 0) null else snapNow?.invoke(raw, durNow, dir)
                        shown = if (hit != null) (hit.first - startNow) * perMs else dx
                        guide.value = hit?.let { mapNow.x(it.second) }
                        if (hit != null && hit.first != lastSnap) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        lastSnap = hit?.first
                    }
                },
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // The label slides along the block to stay just right of the row names while the block's
        // start is scrolled off screen.
        val left = LocalRowLeft.current
        val nameW = with(density) { (ROW_NAME_W + 4.dp).roundToPx() }
        val blockX = map.x(startMs).roundToInt()
        val room = ((durMs.coerceAtLeast(200) * pxPerMs) - with(density) { 60.dp.toPx() }).roundToInt().coerceAtLeast(0)
        Row(
            Modifier.offset { IntOffset((left() + nameW - blockX).coerceIn(0, room), 0) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (thumb != null) androidx.compose.foundation.Image(
                thumb, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.padding(vertical = 3.dp).size(ROW - 10.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.25f)),
            )
            else if (icon != null) Icon(icon, contentDescription = null, tint = RtColors.TextPrimary, modifier = Modifier.size(14.dp))
            if (hidden) Icon(Icons.Rounded.VisibilityOff, contentDescription = "Hidden", tint = RtColors.TextPrimary, modifier = Modifier.size(12.dp))
            Text(label, style = BLOCK_LABEL, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    // Selected: a handle at each edge, its touch area outside the block so the middle stays free to drag.
    val edges = LocalEdgeTrim.current
    if (selected && !held && trim != null && edges != null) {
        EdgeHandle(true, map.x(startMs), row, pxPerMs, { ms, dir, fast -> edges.drag(trim, true, ms, dir, fast) }, edges.end)
        EdgeHandle(false, map.xEnd(startMs + durMs.coerceAtLeast(200)), row, pxPerMs, { ms, dir, fast -> edges.drag(trim, false, ms, dir, fast) }, edges.end)
    }
}

/**
 * A selected block's edge: a 16 dp yellow bar on the edge, a 48 dp touch area outside it. The
 * touch area stays where it was while dragging (the bar follows the edge), so the drag reads true.
 */
@Composable
private fun EdgeHandle(start: Boolean, x: Float, row: Int, pxPerMs: Float, onDrag: (ms: Long, dir: Int, fast: Boolean) -> Long?, onEnd: () -> Unit) {
    val density = LocalDensity.current
    val guide = LocalGuide.current
    val map = LocalEdgeMap.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    val per by rememberUpdatedState(pxPerMs)
    var held by remember { mutableStateOf<Float?>(null) }
    val touch = with(density) { 48.dp.toPx() }
    val bar = with(density) { 16.dp.toPx() }
    val rowPx = with(density) { ROW.toPx() }
    // The bar, on the live edge.
    Box(
        Modifier.offset { IntOffset((if (start) x - bar else x).roundToInt(), (row * rowPx).roundToInt()) }.zIndex(2f)
            .width(16.dp).height(ROW - 4.dp).clip(RoundedCornerShape(if (start) 6.dp else 0.dp, if (start) 0.dp else 6.dp, if (start) 0.dp else 6.dp, if (start) 6.dp else 0.dp))
            .background(RtColors.Primary),
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.width(2.dp).height(12.dp).background(Color.Black.copy(alpha = 0.55f))) }
    // The touch area, outside the block.
    val tx = held ?: x
    Box(
        Modifier.offset { IntOffset((if (start) tx - touch else tx).roundToInt(), (row * rowPx).roundToInt()) }.zIndex(3f)
            .width(48.dp).height(ROW - 4.dp)
            .semantics { contentDescription = if (start) "Start: drag to trim" else "End: drag to trim" }
            .pointerInput(start) {
                var acc = 0f
                var lastT = 0L
                var lastHit: Long? = null
                detectHorizontalDragGestures(
                    onDragStart = { acc = 0f; lastT = 0L; lastHit = null; held = x },
                    onDragEnd = { held = null; guide.value = null; end() },
                    onDragCancel = { held = null; guide.value = null; end() },
                ) { ch, dx ->
                    ch.consume()
                    acc += dx
                    val now = ch.uptimeMillis
                    val fast = lastT > 0 && kotlin.math.abs(dx) / (now - lastT).coerceAtLeast(1) > FAST_PX_PER_MS
                    lastT = now
                    val hit = drag((acc / per).toLong(), if (dx > 0) 1 else if (dx < 0) -1 else 0, fast)
                    guide.value = hit?.let { map?.invoke(it) }
                    if (hit != null && hit != lastHit) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    lastHit = hit
                }
            },
    )
}

/** Reel time → x on the timeline, for the edges' guide line. */
internal val LocalEdgeMap = androidx.compose.runtime.staticCompositionLocalOf<((Long) -> Float)?> { null }

/** A small text button. */
@Composable
internal fun Small(label: String, on: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        style = RtType.button,
        color = if (on) RtColors.Primary else RtColors.TextPrimary,
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** Two fingers pinch to zoom (one finger still scrolls). */
internal fun Modifier.pinchToZoom(onZoom: (Float) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } >= 2) {
                val z = event.calculateZoom()
                if (z != 1f) onZoom(z)
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

/** A white edge on the selected clip: drag it to trim; reports ms since the drag started. */
@Composable
internal fun TrimHandle(modifier: Modifier, pxPerMs: Float, onEnd: () -> Unit, limit: Boolean = false, onDrag: (ms: Long, dir: Int, fast: Boolean) -> Unit) {
    var acc by remember { mutableFloatStateOf(0f) }
    var lastT by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    Box(
        modifier.width(14.dp).fillMaxHeight().background(RtColors.Primary)
            .pointerInput(pxPerMs) {
                detectHorizontalDragGestures(
                    onDragStart = { acc = 0f },
                    onDragEnd = onEnd,
                    onDragCancel = onEnd,
                ) { ch, dx ->
                    ch.consume()
                    acc += dx
                    val now = ch.uptimeMillis
                    val fast = lastT > 0 && kotlin.math.abs(dx) / (now - lastT).coerceAtLeast(1) > FAST_PX_PER_MS
                    lastT = now
                    onDrag((acc / pxPerMs).toLong(), if (dx > 0) 1 else if (dx < 0) -1 else 0, fast)
                }
            },
    ) {
        Box(Modifier.align(Alignment.Center).width(if (limit) 3.dp else 2.dp).height(18.dp).background(if (limit) Color(0xFFE5484D) else Color.Black.copy(alpha = 0.6f)))
    }
}

/**
 * The rest of a selected clip's recording, beside it on the timeline: its picture faded and
 * striped, with how much there is ("← 4.2 s"). Drag the clip's white edge into it to bring it in.
 */
@Composable
internal fun Unused(thumb: java.io.File?, widthPx: Float, ms: Long, before: Boolean, talk: List<ClosedFloatingPointRange<Float>> = emptyList()) {
    val density = LocalDensity.current
    Box(
        Modifier
            .width(with(density) { widthPx.toDp() })
            .fillMaxHeight()
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(RtColors.SurfaceRaised)
            .semantics { contentDescription = "${seconds(ms)} of the recording not in the video, ${if (before) "before" else "after"} this clip" },
    ) {
        Thumb(thumb, Modifier.fillMaxSize().graphicsLayer { alpha = 0.35f })
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val step = 12.dp.toPx()
            var x = -size.height
            while (x < size.width) {
                drawLine(Color.White.copy(alpha = 0.10f), androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x + size.height, 0f), strokeWidth = 5.dp.toPx())
                x += step
            }
            // Where the rider talks in the unused part (while the Pauses card is open).
            talk.forEach { r ->
                drawRect(Color.White.copy(alpha = 0.4f), androidx.compose.ui.geometry.Offset(r.start * size.width, 0f), androidx.compose.ui.geometry.Size(((r.endInclusive - r.start) * size.width).coerceAtLeast(3f), 8.dp.toPx()))
            }
        }
        if (widthPx > with(density) { 44.dp.toPx() }) {
            Text(
                if (before) "← ${seconds(ms)}" else "${seconds(ms)} →",
                style = RtType.caption,
                color = Color.White,
                modifier = Modifier.align(if (before) Alignment.BottomStart else Alignment.BottomEnd).padding(3.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
            )
        }
    }
}

internal fun clock(ms: Long): String = String.format(Locale.US, "%d:%04.1f", ms / 60_000, (ms % 60_000) / 1000.0)

/** The playhead's time and the length, redrawn on its own as the video plays. */
@Composable
internal fun TimeLabel(pos: () -> Long, totalMs: Long, modifier: Modifier) {
    Text("${clock(pos())} / ${clock(totalMs)}", style = RtType.caption, color = RtColors.TextSecondary, modifier = modifier, textAlign = TextAlign.Center)
}

/** Points inside one clip box, at [at] (0..1 of the clip): tap one to go there, hold it to take it out. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ClipPoints(at: List<Float>, strong: Boolean, onGo: (Int) -> Unit, onRemove: (Int) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth
        at.forEachIndexed { k, f ->
            Text(
                "◆", color = if (strong) Color(0xFFFBBF24) else Color(0xCCFBBF24), fontSize = if (strong) 14.sp else 11.sp,
                modifier = Modifier.offset { IntOffset((f * wPx).roundToInt() - 6.dp.roundToPx(), 0) }
                    .combinedClickable(role = Role.Button, onClickLabel = "Go to this point", onLongClickLabel = "Take out this point", onLongClick = { onRemove(k) }) { onGo(k) },
            )
        }
    }
}

/**
 * Points on a timeline row, at [atMs] (Reel ms): a ◆ at each, over the blocks, the same for every
 * kind of point. Tap one to go there, hold it to take it out. [strong]: its item is selected.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun PointMarks(atMs: List<Long>, map: TimeMap, ink: Color, strong: Boolean, onGo: (Int) -> Unit, onRemove: (Int) -> Unit) {
    atMs.forEachIndexed { k, ms ->
        val size = if (strong) 14.sp else 11.sp
        Text(
            "◆", color = if (strong) ink else ink.copy(alpha = 0.7f), fontSize = size,
            modifier = Modifier.offset { IntOffset(map.x(ms).roundToInt() - (if (strong) 6 else 5).dp.roundToPx(), 0) }.zIndex(3f)
                .combinedClickable(role = Role.Button, onClickLabel = "Go to this point", onLongClickLabel = "Take out this point", onLongClick = { onRemove(k) }) { onGo(k) },
        )
    }
}
