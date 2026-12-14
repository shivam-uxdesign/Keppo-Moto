package com.ridetrack.app.studio

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.ui.draw.clipToBounds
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

/**
 * Something placed on the video at [x], [y] (0..1), [scale] and [rotation]: tap selects it; the
 * selected one drags, pinches and turns, and [onDone] gets the move (fractions), zoom and turn.
 */
@Composable
internal fun Placed(
    x: Float,
    y: Float,
    scale: Float,
    rotation: Float,
    selected: Boolean,
    onSelect: () -> Unit,
    onDone: (dx: Float, dy: Float, zoom: Float, turn: Float) -> Unit,
    /** More lines across (0..1 down the video) it snaps to: the caption line, the safe area's edges. */
    ySnaps: List<Float> = emptyList(),
    /** A corner knob on the selected one: drag it to size and turn with one finger. */
    knob: Boolean = false,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        var dx by remember(x, y) { mutableFloatStateOf(0f) }
        var dy by remember(x, y) { mutableFloatStateOf(0f) }
        var z by remember(scale) { mutableFloatStateOf(1f) }
        var r by remember(rotation) { mutableFloatStateOf(0f) }
        // Snap to the middle (across and down) and to straight, with a buzz and a guide line.
        var onX by remember { mutableStateOf(false) }
        var onY by remember { mutableStateOf(false) }
        var level by remember { mutableStateOf(true) }
        var moving by remember { mutableStateOf(false) }
        var onLine by remember { mutableStateOf<Float?>(null) }
        var box by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        val near = with(LocalDensity.current) { 10.dp.toPx() }
        if (onX) Box(Modifier.align(Alignment.Center).width(1.dp).fillMaxHeight().background(Color(0xFFF2D94E)))
        if (onY) Box(Modifier.align(Alignment.Center).height(1.dp).fillMaxWidth().background(Color(0xFFF2D94E)))
        onLine?.let { ly -> Box(Modifier.offset { IntOffset(0, (ly * hPx).roundToInt()) }.height(1.dp).fillMaxWidth().background(Color(0xFFF2D94E))) }
        Box(
            Modifier.align(Alignment.Center)
                .offset { IntOffset(((x - 0.5f) * wPx + dx).roundToInt(), ((y - 0.5f) * hPx + dy).roundToInt()) }
                .onSizeChanged { box = it }
                .graphicsLayer { scaleX = scale * z; scaleY = scale * z; rotationZ = rotation + r }
                .clickable(role = Role.Button, onClickLabel = "Select", onClick = onSelect)
                .pointerInput(selected) {
                    if (!selected) return@pointerInput
                    detectTransformGestures { _, pan, zoom, turn ->
                        moving = true
                        dx += pan.x * scale * z
                        dy += pan.y * scale * z
                        z = (z * zoom).coerceIn(0.2f, 5f)
                        r += turn
                        val cx = (x - 0.5f) * wPx + dx
                        val cy = (y - 0.5f) * hPx + dy
                        val sx = abs(cx) < near
                        val sy = abs(cy) < near
                        if ((sx && !onX) || (sy && !onY)) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        if (sx) dx -= cx
                        if (sy) dy -= cy
                        // The other lines across: the caption line, the safe area's top and bottom.
                        val line = if (sy) null else ySnaps.firstOrNull { abs((y + dy / hPx - it) * hPx) < near }
                        if (line != null && line != onLine) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        if (line != null) dy = (line - y) * hPx
                        onLine = line
                        onX = sx; onY = sy
                        // Straight: within 3° of level, it sits level.
                        val ang = ((rotation + r) % 360f + 360f) % 360f
                        val off = listOf(0f, 90f, 180f, 270f, 360f).minByOrNull { abs(it - ang) }!! - ang
                        val lv = abs(off) < 3f
                        if (lv) r += off
                        if (lv && !level && abs(turn) > 0f) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        level = lv
                    }
                }
                .pointerInput(selected, "end") {
                    if (!selected) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val e = awaitPointerEvent()
                        } while (e.changes.any { it.pressed })
                        onX = false; onY = false; moving = false; onLine = null
                        if (dx != 0f || dy != 0f || z != 1f || r != 0f) onDone(dx / wPx, dy / hPx, z, r)
                    }
                },
        ) { content() }
        // The corner knob: its bottom-right corner, turned with it; dragging it sizes and turns about the middle.
        if (selected && knob && box.width > 0) {
            val half = androidx.compose.ui.geometry.Offset(box.width / 2f, box.height / 2f)
            fun corner(): androidx.compose.ui.geometry.Offset {
                val k = scale * z
                val a = Math.toRadians((rotation + r).toDouble())
                val vx = half.x * k
                val vy = half.y * k
                return androidx.compose.ui.geometry.Offset((vx * kotlin.math.cos(a) - vy * kotlin.math.sin(a)).toFloat(), (vx * kotlin.math.sin(a) + vy * kotlin.math.cos(a)).toFloat())
            }
            val c = corner()
            Box(
                Modifier.align(Alignment.Center)
                    .offset { IntOffset(((x - 0.5f) * wPx + dx + c.x).roundToInt(), ((y - 0.5f) * hPx + dy + c.y).roundToInt()) }
                    .size(28.dp).clip(CircleShape).background(Color.White).border(2.dp, RtColors.Primary, CircleShape)
                    .pointerInput(Unit) {
                        var v0 = androidx.compose.ui.geometry.Offset.Zero
                        var p = androidx.compose.ui.geometry.Offset.Zero
                        var z0 = 1f
                        var r0 = 0f
                        detectDragGestures(
                            onDragStart = { v0 = corner(); p = v0; z0 = z; r0 = r; moving = true },
                            onDragEnd = { moving = false; if (z != 1f || r != 0f || dx != 0f || dy != 0f) onDone(dx / wPx, dy / hPx, z, r) },
                            onDragCancel = { moving = false },
                        ) { ch, d ->
                            ch.consume()
                            p += d
                            val len0 = v0.getDistance().coerceAtLeast(1f)
                            z = (z0 * p.getDistance() / len0).coerceIn(0.2f, 5f)
                            r = r0 + Math.toDegrees((kotlin.math.atan2(p.y, p.x) - kotlin.math.atan2(v0.y, v0.x)).toDouble()).toFloat()
                        }
                    },
            )
        }
        // Where it is while it moves: across and down from the middle, its turn and its size.
        if (moving) Text(
            String.format(java.util.Locale.US, "↔ %d  ↕ %d  %d°  %.1f×", (((x - 0.5f) * wPx + dx) / wPx * 100).roundToInt(), (((y - 0.5f) * hPx + dy) / hPx * 100).roundToInt(), (rotation + r).roundToInt(), scale * z),
            style = RtType.caption, color = Color.White,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** A sticker as the editor shows it (the made video draws it properly, with live numbers). */
@Composable
internal fun StickerPreview(st: StickerItem, hidden: Boolean, selected: Boolean, unit: Float) {
    val frame = if (selected) Modifier.border(2.dp, RtColors.Primary, RoundedCornerShape(8.dp)) else Modifier
    val ink = if (hidden) Color.Transparent else Color.White
    when (st.kind) {
        StickerKind.SPEED, StickerKind.LEAN -> Box(
            frame.size((184 * unit).dp).clip(CircleShape).background(if (hidden) Color.Transparent else Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (st.kind == StickerKind.SPEED) "${Units.fromKmh(62.0)}\n${Units.speedUnit.uppercase()}" else "32°", style = RtType.bodyStrong.copy(fontSize = (28 * unit).sp, textAlign = TextAlign.Center), color = ink)
        }
        StickerKind.EMOJI -> Text(st.text.ifEmpty { "🔥" }, style = TextStyle(fontSize = (110 * unit).sp, color = if (hidden) Color.Transparent else Color.Unspecified), modifier = frame)
        StickerKind.ARROW -> Text("➜", style = TextStyle(fontSize = (140 * unit).sp, color = ink), modifier = frame)
        StickerKind.CIRCLE -> Box(frame.size((240 * unit).dp).border((5 * unit).dp, if (hidden) Color.Transparent else Color(Tok.YELLOW), CircleShape))
        // A ride card is drawn whole-frame by the made video's code; this is just where to grab it.
        StickerKind.CARD -> Box(frame.size((540 * unit).dp, (960 * unit).dp))
    }
}

/**
 * A layer on the preview, where it is at the playhead (read as it's laid out, not every frame in
 * the composition). With [play] its video plays in step with the edit; otherwise a still shows.
 * The selected one drags to move and pinches to resize.
 */
@Composable
internal fun LayerPreview(
    vm: StudioViewModel,
    s: StudioState,
    l: LayerItem,
    pos: () -> Long,
    main: Player,
    uri: android.net.Uri?,
    boxW: Float,
    boxH: Float,
    selected: Boolean,
    play: Boolean,
) {
    var dx by remember(l) { mutableFloatStateOf(0f) }
    var dy by remember(l) { mutableFloatStateOf(0f) }
    var scale by remember(l) { mutableFloatStateOf(1f) }
    var turn by remember(l) { mutableFloatStateOf(0f) }
    val adjShader = remember { AdjustPreview.shader() }
    val shape: Shape = when (l.shape) {
        LayerShape.RECT -> RoundedCornerShape(0.dp)
        LayerShape.ROUNDED -> RoundedCornerShape((Tok.R_MD * boxW / 540f).dp)
        LayerShape.CIRCLE -> CircleShape
    }
    val density = LocalDensity.current
    Box(
        Modifier
            .layout { m, c ->
                val k = TrackEdits.keyAt(l, pos() - l.startMs)
                val w = (boxW * k.w).dp.roundToPx().coerceAtLeast(1)
                val h = (boxW * k.w / l.aspect).dp.roundToPx().coerceAtLeast(1)
                val p = m.measure(Constraints.fixed(w, h))
                layout(c.maxWidth, c.maxHeight) {
                    p.place(((boxW * k.cx).dp.toPx() - w / 2f + dx).roundToInt(), ((boxH * k.cy).dp.toPx() - h / 2f + dy).roundToInt())
                }
            }
            .graphicsLayer {
                // Where it is now: turn and opacity move between its points.
                val now = TrackEdits.keyAt(l, pos() - l.startMs)
                scaleX = scale; scaleY = scale; alpha = now.opacity; rotationZ = now.rotation + turn
                // Its own adjustments, as the made video has them (Android 13+).
                if (android.os.Build.VERSION.SDK_INT >= 33) renderEffect = AdjustPreview.effect(l.adjust, size.width, size.height, adjShader)?.asComposeRenderEffect()
            }
            .clip(shape)
            .then(if (l.border) Modifier.border((Tok.BORDER * boxW / 540f).dp, Color.White.copy(alpha = Tok.BORDER_A), shape) else Modifier)
            .then(if (selected) Modifier.border(2.dp, RtColors.Primary, shape) else Modifier)
            .clickable(role = Role.Button, onClickLabel = "Select layer") { vm.pick(TimelinePick.Layer(l.id)) }
            .pointerInput(l.id, selected) {
                if (!selected) return@pointerInput
                detectTransformGestures(
                    onGesture = { _, pan, zoom, twist ->
                        dx += pan.x
                        dy += pan.y
                        scale = (scale * zoom).coerceIn(0.3f, 3f)
                        turn += twist
                    },
                )
            }
            .pointerInput(l.id, selected, "end") {
                if (!selected) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val e = awaitPointerEvent()
                    } while (e.changes.any { it.pressed })
                    // The gesture ended: keep where it was put.
                    val mx = with(density) { dx / (boxW.dp.toPx()) }
                    val my = with(density) { dy / (boxH.dp.toPx()) }
                    val f = scale
                    val r = turn
                    val at = pos()
                    if (mx != 0f || my != 0f || f != 1f || r != 0f) {
                        vm.change("Move layer") { p ->
                            val moved = TrackEdits.moveLayer(p, l.id, mx, my, at)
                            val sized = if (f != 1f) TrackEdits.resizeLayer(moved, l.id, f, at) else moved
                            if (r != 0f) TrackEdits.turnLayer(sized, l.id, r, at) else sized
                        }
                    }
                }
            },
    ) {
        Thumb(s.thumbs[l.bit.momentId], Modifier.fillMaxSize())
        if (play && uri != null) LayerVideo(l, uri, main, pos)
    }
}

/**
 * A layer's own video, kept in step with the edit: it plays while the edit plays and shows the
 * right frame while scrubbing. Silent (its sound, when on, is in the preview's sound mix).
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun LayerVideo(l: LayerItem, uri: android.net.Uri, main: Player, pos: () -> Long) {
    val context = LocalContext.current
    val player = remember(uri) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
            volume = 0f
            setMediaItem(androidx.media3.common.MediaItem.fromUri(uri))
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    val layer by rememberUpdatedState(l)
    LaunchedEffect(player) {
        while (true) {
            val at = layer
            val want = (at.inMs + pos() - at.startMs).coerceAtLeast(0)
            if (main.isPlaying) {
                if (!player.playWhenReady) player.playWhenReady = true
                if (abs(player.currentPosition - want) > LAYER_DRIFT_MS) player.seekTo(want)
            } else {
                if (player.playWhenReady) player.playWhenReady = false
                if (abs(player.currentPosition - want) > FRAME_MS) player.seekTo(want)
            }
            delay(60)
        }
    }
    AndroidView(
        factory = { ctx -> (android.view.LayoutInflater.from(ctx).inflate(com.ridetrack.app.R.layout.layer_player, null) as PlayerView).also { it.player = player } },
        modifier = Modifier.fillMaxSize(),
    )
}

/** "Recording" and how long, over the video (reads the playhead on its own). */
@Composable
internal fun RecordingPill(pos: () -> Long, from: Long, modifier: Modifier) {
    Pill("● Recording · ${clock((pos() - from).coerceAtLeast(0))}", modifier)
}

/** Where Instagram and YouTube put their buttons and text: keep your words out of these. */
@Composable
internal fun SafeZones() {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The same lines the made video keeps rider-placed text and stickers inside.
        val shade = RtColors.Error.copy(alpha = 0.33f)
        Box(Modifier.fillMaxWidth().height(maxHeight * Tok.TOP_SAFE).background(shade))
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(maxHeight * (1 - Tok.BOTTOM_SAFE)).background(shade))
        Box(Modifier.offset(x = maxWidth * Tok.RAIL_X, y = maxHeight * Tok.RAIL_TOP).width(maxWidth * (1 - Tok.RAIL_X)).height(maxHeight * (Tok.RAIL_BOTTOM - Tok.RAIL_TOP)).background(shade))
        Text("Safe area", style = RtType.caption, color = Color.White, modifier = Modifier.align(Alignment.Center))
    }
}

/**
 * Quick taps with several fingers anywhere (two to undo, three to redo, like Procreate). Only
 * watches: pinches, drags and other gestures carry on as normal.
 */
internal fun Modifier.fingerTaps(onTap: (Int) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        val t0 = first.uptimeMillis
        val starts = HashMap<androidx.compose.ui.input.pointer.PointerId, androidx.compose.ui.geometry.Offset>()
        starts[first.id] = first.position
        var most = 1
        var moved = false
        while (true) {
            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            e.changes.forEach { c ->
                val from = starts.getOrPut(c.id) { c.position }
                if ((c.position - from).getDistance() > viewConfiguration.touchSlop) moved = true
            }
            most = maxOf(most, e.changes.count { it.pressed })
            if (e.changes.none { it.pressed }) {
                val quick = (e.changes.firstOrNull()?.uptimeMillis ?: t0) - t0 < 350
                if (most >= 2 && quick && !moved) onTap(most)
                break
            }
        }
    }
}

/** A crop being pinched: zoom, move (px) and turn (degrees) on top of what's kept. */
internal data class CropLive(val z: Float = 1f, val x: Float = 0f, val y: Float = 0f, val r: Float = 0f)


/** A short note in a dark pill, on the video. */
@Composable
internal fun Pill(text: String, modifier: Modifier) {
    Text(text, style = RtType.caption, color = Color.White, modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 4.dp))
}

/**
 * Lays its content out as usual but takes only [share] (0..1) of its height, clipped: how the
 * timeline, tools and the big preview's strip grow and shrink as the views change. Read at layout,
 * so moving the share never recomposes.
 */
internal fun Modifier.shareOfHeight(share: () -> Float): Modifier = this.then(Modifier.clipToBounds()).layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0))
    val h = (p.height * share().coerceIn(0f, 1f)).roundToInt()
    layout(p.width, h) { p.place(0, 0) }
}

/**
 * The video's gestures. Tap and hold as before; a drag picks its direction once it passes the
 * touch slop and keeps it: sideways is a style swipe (on letting go, past 48 dp), up or down
 * follows the finger to change view ([onView] gets each move, [onViewEnd] the speed). Swipes only
 * while [swipes] says so (nothing selected, no card open).
 */
internal fun Modifier.videoGestures(
    keys: Array<Any?>,
    swipes: () -> Boolean,
    onTap: (yFraction: Float) -> Unit,
    onHold: (Boolean) -> Unit,
    onStyle: (step: Int) -> Unit,
    onView: (dyPx: Float) -> Unit,
    onViewEnd: (velocityPxPerS: Float) -> Unit,
): Modifier = pointerInput(*keys) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = viewConfiguration.touchSlop
        var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
        var movedTo: androidx.compose.ui.geometry.Offset? = null
        var other = false
        val beforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id }
                if (c == null || e.changes.count { it.pressed } > 1 || (c.pressed && c.isConsumed)) { other = true; break }
                if (!c.pressed) { up = c; break }
                if ((c.position - down.position).getDistance() > slop) { movedTo = c.position; break }
            }
        }
        if (other) return@awaitEachGesture
        if (beforeHold == null) {
            onHold(true)
            do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed })
            onHold(false)
            return@awaitEachGesture
        }
        up?.let { if (!it.isConsumed) onTap(if (size.height > 0) it.position.y / size.height else 0.5f); return@awaitEachGesture }
        val first = movedTo ?: return@awaitEachGesture
        if (!swipes()) return@awaitEachGesture
        val d0 = first - down.position
        if (abs(d0.y) > abs(d0.x)) {
            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            onView(d0.y)
            var last = first
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                tracker.addPosition(c.uptimeMillis, c.position)
                if (!c.pressed) break
                c.consume()
                onView(c.position.y - last.y)
                last = c.position
            }
            onViewEnd(tracker.calculateVelocity().y)
        } else {
            var last = first
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (c.isConsumed) return@awaitEachGesture
                last = c.position
                if (!c.pressed) break
            }
            val dx = last.x - down.position.x
            if (abs(dx) > 48.dp.toPx()) onStyle(if (dx < 0) 1 else -1)
        }
    }
}
