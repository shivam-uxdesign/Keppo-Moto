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

/** The picker's order: None (a plain cut) first, then the style's own, then the rest. */
/**
 * The transitions in the picker: Instant first, then the style's own and its picks, then every
 * other one (Glitch is kept for saved edits only). All of them, whatever the style.
 */
internal fun pickerOrder(vibe: Vibe): List<TransitionKind> {
    val first = listOf(TransitionKind.CUT, TransitionKind.STYLE) + vibe.spec.picker
    return (first + TransitionKind.entries.filter { it != TransitionKind.GLITCH }).distinct()
}

/** Size, frame rate and quality of the made video, with how big the file will be. */
@Composable
internal fun QualityPicker(q: Quality, totalMs: Long, choices: Pair<Boolean, Boolean>, onPick: (Quality) -> Unit) {
    @Composable
    fun Group(title: String, note: String?, content: @Composable () -> Unit) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row { Text(title, style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.weight(1f)); note?.let { Text(it, style = RtType.caption, color = RtColors.TextTertiary) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }
    @Composable
    fun Pick(label: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
        Text(
            label, style = RtType.button,
            color = if (!enabled) RtColors.TextTertiary else if (on) RtColors.OnPrimary else RtColors.TextPrimary,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) RtColors.Primary else RtColors.Surface)
                .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Group("Size", if (!choices.first) "4K needs every clip filmed in 4K" else null) {
            Pick("720p", q.height == 1280) { onPick(q.copy(height = 1280)) }
            Pick("1080p", q.height == 1920) { onPick(q.copy(height = 1920)) }
            Pick("4K", q.height == 3840, enabled = choices.first) { onPick(q.copy(height = 3840)) }
        }
        Group("Frame rate", if (!choices.second) "60 needs every clip filmed at 60" else null) {
            Pick("30 fps", !q.fps60) { onPick(q.copy(fps60 = false)) }
            Pick("60 fps", q.fps60, enabled = choices.second) { onPick(q.copy(fps60 = true)) }
        }
        Group("Quality", null) {
            Pick("Smaller", q.level == 0) { onPick(q.copy(level = 0)) }
            Pick("Recommended", q.level == 1) { onPick(q.copy(level = 1)) }
            Pick("Best", q.level == 2) { onPick(q.copy(level = 2)) }
        }
        val spec = Exports.withQuality(OutputSpec(), q)
        Text(
            "${Exports.sizeLabel(Exports.sizeBytes(spec, totalMs))} for ${com.ridetrack.app.ui.format.Format.clock(totalMs)} · 9:16 for Reels, Shorts and Stories",
            style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
        )
    }
}

/** Under a tool's panel: ✕ takes back everything since it opened, ✓ keeps it, Apply to all where it fits. */
@Composable
internal fun PanelActions(onCancel: () -> Unit, onApplyAll: (() -> Unit)?, onDone: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(56.dp, 40.dp).clip(RoundedCornerShape(12.dp)).background(RtColors.Surface).clickable(role = Role.Button, onClickLabel = "Cancel", onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = RtColors.TextPrimary) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (onApplyAll != null) {
                Text(
                    "Apply to all", style = RtType.button, color = RtColors.TextPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(RtColors.Surface).clickable(role = Role.Button, onClick = onApplyAll).padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }
        Box(
            Modifier.size(56.dp, 40.dp).clip(RoundedCornerShape(12.dp)).background(RtColors.Primary).clickable(role = Role.Button, onClickLabel = "Done", onClick = onDone),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Check, contentDescription = "Done", tint = RtColors.OnPrimary) }
    }
}

/**
 * The volume line of one sound, full width: tap to add a point, drag one to move it (sideways in
 * time, up and down in level), hold one to delete it. The selected point's ease (how the line
 * goes on to the next point) is picked below it. 100% is the dashed line.
 */
@Composable
internal fun VolumeLinePanel(
    a: AudioItem,
    playheadMs: Long,
    onAdd: (atMs: Long, level: Float) -> Unit,
    onMove: (k: Int, atMs: Long, level: Float) -> Unit,
    onMoveEnd: () -> Unit,
    onDelete: (Int) -> Unit,
    onEase: (Int, Ease) -> Unit,
    onFade: ((inMs: Long, outMs: Long) -> Unit)? = null,
    onFadeEnd: () -> Unit = {},
) = VolumeLinePanel(a.id, a.curve, a.durMs, { TrackEdits.levelAt(a, it) }, playheadMs, onAdd, onMove, onMoveEnd, onDelete, onEase, a.fadeInMs to a.fadeOutMs, onFade, onFadeEnd)

/** The same, for any volume line: [points] over [durMs], drawn at [levelAt] (with fades and the item's volume). */
@Composable
internal fun VolumeLinePanel(
    key: String,
    points: List<VolumePoint>,
    durMs: Long,
    levelAt: (Long) -> Float,
    playheadMs: Long,
    onAdd: (atMs: Long, level: Float) -> Unit,
    onMove: (k: Int, atMs: Long, level: Float) -> Unit,
    onMoveEnd: () -> Unit,
    onDelete: (Int) -> Unit,
    onEase: (Int, Ease) -> Unit,
    /** Its fades at its own start and end, dragged in from the top corners; null = no fades here. */
    fades: Pair<Long, Long>? = null,
    onFade: ((inMs: Long, outMs: Long) -> Unit)? = null,
    onFadeEnd: () -> Unit = {},
) {
    var picked by remember(key) { mutableStateOf<Int?>(null) }
    val fadesNow by rememberUpdatedState(fades)
    val curve by rememberUpdatedState(points)
    val dur = durMs.coerceAtLeast(1)
    val accent = RtColors.Primary
    val faint = RtColors.TextTertiary
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.Surface)) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()
            fun x(ms: Long) = ms.toFloat() / dur * wPx
            fun y(level: Float) = hPx - 8f - (level / 1.5f) * (hPx - 16f)
            fun level(yy: Float) = ((hPx - 8f - yy) / (hPx - 16f) * 1.5f).coerceIn(0f, 1.5f)
            fun ms(xx: Float) = (xx / wPx * dur).toLong().coerceIn(0, dur)
            fun hit(o: androidx.compose.ui.geometry.Offset): Int? = curve.indices.minByOrNull { k -> kotlin.math.abs(x(curve[k].atMs) - o.x) + kotlin.math.abs(y(curve[k].level) - o.y) }
                ?.takeIf { k -> kotlin.math.abs(x(curve[k].atMs) - o.x) < 48f && kotlin.math.abs(y(curve[k].level) - o.y) < 48f }
            androidx.compose.foundation.Canvas(
                Modifier.fillMaxSize()
                    .pointerInput(key) {
                        detectTapGestures(
                            onTap = { o -> val k = hit(o); if (k != null) picked = k else onAdd(ms(o.x), level(o.y)) },
                            onLongPress = { o -> hit(o)?.let { k -> onDelete(k); picked = null } },
                        )
                    }
                    .pointerInput(key, "drag") {
                        var k: Int? = null
                        // A fade handle: -1 the start's, -2 the end's.
                        var handle = 0
                        detectDragGestures(
                            onDragStart = { o ->
                                val f = fadesNow
                                handle = when {
                                    f == null || onFade == null || o.y > 56f -> 0
                                    kotlin.math.abs(o.x - x(f.first)) < 44f -> -1
                                    kotlin.math.abs(o.x - x(dur - f.second)) < 44f -> -2
                                    else -> 0
                                }
                                if (handle == 0) { k = hit(o); picked = k }
                            },
                            onDragEnd = { if (handle != 0) onFadeEnd() else if (k != null) onMoveEnd(); k = null; handle = 0 },
                            onDragCancel = { if (handle != 0) onFadeEnd() else if (k != null) onMoveEnd(); k = null; handle = 0 },
                        ) { ch, _ ->
                            val f = fadesNow
                            if (handle != 0 && f != null && onFade != null) {
                                ch.consume()
                                val most = minOf(SoundLines.MAX_FADE_MS, dur / 2)
                                if (handle == -1) onFade(ms(ch.position.x).coerceIn(0, most), f.second)
                                else onFade(f.first, (dur - ms(ch.position.x)).coerceIn(0, most))
                                return@detectDragGestures
                            }
                            val kk = k ?: return@detectDragGestures
                            ch.consume()
                            onMove(kk, ms(ch.position.x), level(ch.position.y))
                        }
                    },
            ) {
                // 100% guide, the playhead, the line and its points.
                drawLine(faint, androidx.compose.ui.geometry.Offset(0f, y(1f)), androidx.compose.ui.geometry.Offset(size.width, y(1f)), strokeWidth = 1f,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                if (playheadMs in 0..dur) drawLine(Color.White, androidx.compose.ui.geometry.Offset(x(playheadMs), 0f), androidx.compose.ui.geometry.Offset(x(playheadMs), size.height), strokeWidth = 2f)
                var prev: androidx.compose.ui.geometry.Offset? = null
                val steps = 120
                for (j in 0..steps) {
                    val t = dur * j / steps
                    val pt = androidx.compose.ui.geometry.Offset(x(t), y(levelAt(t)))
                    prev?.let { drawLine(accent, it, pt, strokeWidth = 3f) }
                    prev = pt
                }
                curve.forEachIndexed { k, pnt ->
                    drawCircle(if (k == picked) Color.White else accent, radius = if (k == picked) 11f else 8f, center = androidx.compose.ui.geometry.Offset(x(pnt.atMs), y(pnt.level)))
                }
                // The fade handles: small tabs on the top edge, at where each fade ends.
                fades?.takeIf { onFade != null }?.let { (fi, fo) ->
                    listOf(x(fi), x(dur - fo)).forEach { hx ->
                        drawRoundRect(Color.White, topLeft = androidx.compose.ui.geometry.Offset(hx - 10f, 2f), size = androidx.compose.ui.geometry.Size(20f, 16f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(5f))
                    }
                }
            }
        }
        val k = picked?.takeIf { it < points.size }
        if (k != null && k < points.size - 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Ease.entries.forEach { e ->
                    val on = points[k].ease == e
                    Text(
                        e.label, style = RtType.caption, color = if (on) RtColors.Background else RtColors.TextPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) RtColors.Primary else RtColors.Surface)
                            .clickable(role = Role.Button) { onEase(k, e) }.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        } else {
            Text(
                if (points.isEmpty()) "Tap the line to add a point · drag it up or down" else "Tap a point to choose how it eases into the next · hold to delete",
                style = RtType.caption, color = RtColors.TextSecondary,
            )
        }
        fades?.takeIf { onFade != null }?.let { (fi, fo) ->
            Text(
                if (fi == 0L && fo == 0L) "Fade: drag a top corner's tab inward" else "Fade in ${seconds(fi)} · fade out ${seconds(fo)} · they stay at the edges when you trim",
                style = RtType.caption, color = RtColors.TextTertiary,
            )
        }
    }
}

/** Ride moments on the timeline: a glyph and a colour each. */
internal val MARK_LOOK = mapOf(
    RideMark.Kind.DOWNSHIFT to ("⬇" to Color(0xFFE7792B)),
    RideMark.Kind.BRAKING to ("■" to Color(0xFFE5484D)),
    RideMark.Kind.TOP to ("▲" to Color(0xFF2FB5B5)),
    RideMark.Kind.LEAN to ("◢" to Color(0xFF8B7CF6)),
)

internal val TRANSITION_GLYPH = mapOf(
    TransitionKind.STYLE to "✦", TransitionKind.CUT to "⚡", TransitionKind.FADE to "◐", TransitionKind.FLASH to "✺", TransitionKind.ZOOM to "⊕",
    TransitionKind.WHIP to "≫", TransitionKind.GLITCH to "▚", TransitionKind.SLASH to "▮", TransitionKind.SHUTTER to "◫", TransitionKind.SUN to "●", TransitionKind.CARD to "▭",
    TransitionKind.DIP to "◼", TransitionKind.ZOOM_THROUGH to "⊙", TransitionKind.LIGHT_LEAK to "☀", TransitionKind.TACH to "◔",
    TransitionKind.GEAR to "⚙", TransitionKind.VISOR to "◒", TransitionKind.MIRROR to "⬭", TransitionKind.EXHAUST to "☁", TransitionKind.BLIP to "〰",
    TransitionKind.SPLIT to "◧", TransitionKind.BLUR to "◍", TransitionKind.LUMA to "◑",
)

/** The longest a transition can be set to (the cut's two clips may shorten it further). */
internal const val TRANSITION_MAX_MS = 1_500f

/**
 * The transition picker, where the tools were: every transition in a row to swipe through (the
 * chosen one bigger, each named), its length from Instant to 1.5 s, Apply to all and Done. The
 * cut plays on a loop meanwhile. [fit] is how long a length really plays on this cut.
 */
@Composable
internal fun TransitionPicker(
    vibe: Vibe,
    tr: Transition,
    looping: Boolean,
    fit: (Long) -> Long,
    onPick: (Transition) -> Unit,
    onLength: (Transition) -> Unit,
    onLengthEnd: () -> Unit,
    onPreview: () -> Unit,
    onAll: () -> Unit,
    onDone: () -> Unit,
) {
    val list = rememberLazyListState()
    val order = remember(vibe) { pickerOrder(vibe) }
    // The transition to come back to when the length is dragged up from Instant.
    var lastKind by remember { mutableStateOf(if (tr.kind == TransitionKind.CUT) TransitionKind.STYLE else tr.kind) }
    LaunchedEffect(tr.kind) {
        if (tr.kind != TransitionKind.CUT) lastKind = tr.kind
        list.animateScrollToItem((order.indexOf(tr.kind) - 2).coerceAtLeast(0))
    }
    val instant = tr.kind == TransitionKind.CUT
    val ms = if (instant) 0L else tr.ms(vibe)
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LazyRow(
            state = list,
            modifier = Modifier.fillMaxWidth().height(104.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(order) { k ->
                val on = k == tr.kind
                val z by animateFloatAsState(if (on) 1.12f else 0.92f, tween(200), label = "pick")
                Column(
                    // No clip here: the picked circle grows past its slot and must not be cut off.
                    Modifier.width(64.dp).padding(top = 6.dp)
                        .clickable(role = Role.Button, onClickLabel = k.label) { onPick(Transition(k)) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier.graphicsLayer { scaleX = z; scaleY = z }.size(52.dp).clip(CircleShape)
                            .background(if (on) RtColors.Primary else RtColors.SurfaceRaised)
                            .then(if (on) Modifier.border(2.dp, Color.White, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { Text(TRANSITION_GLYPH[k] ?: "", fontSize = 20.sp, color = Color.White) }
                    Text(
                        if (k == TransitionKind.STYLE) "Style's" else k.label,
                        style = RtType.caption,
                        color = if (on) RtColors.Primary else RtColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Text(if (tr.kind == TransitionKind.STYLE) "Style's own · ${vibe.spec.section.label}" else tr.kind.label, style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.align(Alignment.CenterHorizontally))
        // Length: all the way left is Instant; 0.1 s steps feel too coarse at the short end, so 0.05 s.
        val plays = if (instant) 0L else fit(ms)
        val said = when {
            instant -> "Instant"
            plays < ms -> "${seconds(ms)} · plays ${seconds(plays)} (short clips)"
            else -> seconds(ms)
        }
        Box(Modifier.padding(horizontal = 16.dp)) {
            LabelledSlider(
                "Length", said, ms.toFloat().coerceAtMost(TRANSITION_MAX_MS), 0f..TRANSITION_MAX_MS,
                { v ->
                    val step = (v / 50f).roundToInt() * 50L
                    onLength(if (step < 50) Transition(TransitionKind.CUT) else tr.copy(kind = if (instant) lastKind else tr.kind, customMs = step.coerceAtLeast(100)))
                },
                onLengthEnd,
            )
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Small(if (looping) "■ Stop" else "▶ Play", on = looping, onClick = onPreview)
            Small("Apply to all", onClick = onAll)
            Spacer(Modifier.weight(1f))
            Text(
                "Done",
                style = RtType.button,
                color = RtColors.Background,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(RtColors.TextPrimary).clickable(role = Role.Button, onClick = onDone).padding(horizontal = 18.dp, vertical = 8.dp),
            )
        }
    }
}

/** A length in seconds, as few decimals as it needs ("0.35 s", "0.5 s", "1.0 s"). */
internal fun seconds(ms: Long): String = String.format(Locale.US, "%.2f", ms / 1000.0).trimEnd('0').let { if (it.endsWith('.')) it + "0" else it } + " s"
