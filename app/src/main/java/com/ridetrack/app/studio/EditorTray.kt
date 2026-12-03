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

/** Quick asks in the Ideas sheet; one ending in … is finished by the rider. */
internal val QUICK_ASKS = listOf("Funnier", "15 s", "A caption clip", "Only my voice", "Slow and cinematic", "Fewer cuts", "Open with…")

/** A picture for each layer layout. */
internal val LAYER_ICON = mapOf(
    LayerPreset.CORNER to Icons.Rounded.PictureInPicture,
    LayerPreset.TOP to Icons.Rounded.VerticalAlignTop,
    LayerPreset.BOTTOM to Icons.Rounded.VerticalAlignBottom,
    LayerPreset.BOTTOM_LEFT to Icons.Rounded.SouthWest,
    LayerPreset.BOTTOM_RIGHT to Icons.Rounded.SouthEast,
    LayerPreset.FULL to Icons.Rounded.Fullscreen,
)

/** A small round icon button (the transport row). */
@Composable
internal fun SmallIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) RtColors.TextPrimary else RtColors.TextTertiary, modifier = Modifier.size(22.dp))
    }
}

/** One tool in the bar under the timeline: an icon on a tile and its name. It rises in, the [n]th a little after the one before. */
@Composable
internal fun Tool(icon: ImageVector, label: String, n: Int = 0, danger: Boolean = false, on: Boolean = false, onClick: () -> Unit) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(n * 30L); rise.animateTo(1f, tween(220)) }
    Column(
        Modifier.width(64.dp)
            .graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 12.dp.toPx() }
            .clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(width = 56.dp, height = 44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) RtColors.Primary.copy(alpha = 0.25f) else RtColors.SurfaceRaised),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (danger) RtColors.Error else if (on) RtColors.Primary else RtColors.TextPrimary, modifier = Modifier.size(22.dp))
        }
        Text(label, style = RtType.caption, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** Back to the full set of tools. */
@Composable
internal fun BackTool(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 36.dp, height = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = label, tint = RtColors.TextPrimary, modifier = Modifier.size(26.dp))
    }
}

/** A mark for each transition, on the timeline and in the picker. */
/** One tool bar icon: an action, a parent with its own set ([kids]), or a value ([slider]). */
internal class TNode(
    val icon: ImageVector,
    val label: String,
    val danger: Boolean = false,
    val on: Boolean = false,
    val enabled: Boolean = true,
    val kids: List<TNode>? = null,
    val slider: TSlider? = null,
    val action: (() -> Unit)? = null,
    /** A bigger control in place of the icons (the volume line). */
    val panel: (@Composable () -> Unit)? = null,
)

internal fun TNode.copyKids(kids: List<TNode>?): TNode = if (kids === this.kids) this else TNode(icon, label, danger, on, enabled, kids, slider, action, panel)

internal class TSlider(val value: Float, val range: ClosedFloatingPointRange<Float>, val format: (Float) -> String, val onChange: (Float) -> Unit, val onEnd: () -> Unit)

/**
 * The tool bar: where you are ("Add › Sticker"), ‹ fixed on the left to go back, and at most 5
 * icons spread across the width (never scrolling). A parent (small corner mark) opens its set; a
 * value opens a slider in place of the icons.
 */
/** No "More": its tools follow on the next page instead (the tool bar and search index alike). */
internal fun unfoldMore(l: List<TNode>): List<TNode> = l.flatMap { n -> if (n.label == "More" && n.kids != null) unfoldMore(n.kids) else listOf(n.copyKids(n.kids?.let(::unfoldMore))) }

@Composable
internal fun ToolBar(top0: List<TNode>, path: List<Int>, onPath: (List<Int>) -> Unit, label: String, onClose: (() -> Unit)? = null) {
    val top = unfoldMore(top0)
    var level = top
    val names = ArrayList<String>()
    var open: TNode? = null
    for (k in path) {
        val n = level.getOrNull(k) ?: break
        names += n.label
        if (n.kids != null) level = n.kids else { open = n; break }
    }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 44.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (names.isEmpty()) label else (listOf(label) + names).joinToString(" › "),
                style = RtType.caption, color = if (onClose != null) RtColors.TextPrimary else RtColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onClose != null) {
                Text(
                    "✕ Done", style = RtType.caption, color = RtColors.TextSecondary,
                    modifier = Modifier.padding(end = 12.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = "Deselect", onClick = onClose).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(40.dp).height(48.dp), contentAlignment = Alignment.Center) {
                if (path.isNotEmpty()) {
                    IconButton(onClick = { onPath(path.dropLast(1)) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RtColors.TextPrimary) }
                }
            }
            val sl = open?.slider
            val panel = open?.panel
            if (panel != null) {
                Box(Modifier.weight(1f).padding(end = 12.dp)) { panel() }
            } else if (sl != null) {
                var v by remember(open) { mutableFloatStateOf(sl.value) }
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Row {
                        Text(open.label, style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.weight(1f))
                        Text(sl.format(v), style = RtType.caption, color = RtColors.TextPrimary)
                    }
                    androidx.compose.material3.Slider(
                        value = v, onValueChange = { v = it; sl.onChange(it) }, onValueChangeFinished = sl.onEnd, valueRange = sl.range,
                        colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = RtColors.Primary, activeTrackColor = RtColors.Primary),
                    )
                }
            } else {
                // Five at a time; more than five: swipe sideways for the next five (dots say where).
                val pages = (level.size + 4) / 5
                val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { pages.coerceAtLeast(1) })
                Column(Modifier.weight(1f)) {
                    androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxWidth(), key = { "$it:${path.size}" }) { pg ->
                        Row(Modifier.fillMaxWidth()) {
                            val slice = level.drop(pg * 5).take(5)
                            slice.forEachIndexed { j, n ->
                                val k = pg * 5 + j
                                TreeTool(n, Modifier.weight(1f)) {
                                    when {
                                        n.kids != null || n.slider != null || n.panel != null -> onPath(path + k)
                                        else -> n.action?.invoke()
                                    }
                                }
                            }
                            repeat(5 - slice.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (pages > 1) {
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
                            repeat(pages) { d ->
                                Box(Modifier.padding(horizontal = 3.dp).size(if (d == pager.currentPage) 7.dp else 5.dp).clip(CircleShape).background(if (d == pager.currentPage) RtColors.TextPrimary else RtColors.TextTertiary))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The five areas of the editor, always at the bottom while nothing is selected. */
/** The editor's one row of tools (it scrolls); each opens its own tools above it, or straight away. */
internal enum class ToolTab(val label: String, val icon: ImageVector) {
    ASK("Ask", Icons.Rounded.AutoAwesome),
    STYLE("Style", Icons.Rounded.Palette),
    TEXT("Text", Icons.Rounded.TextFields),
    CAPTIONS("Captions", Icons.Rounded.ClosedCaption),
    ONVIDEO("Overlays", Icons.Rounded.Layers),
    SOUND("Sound", Icons.Rounded.GraphicEq),
    VOICE("Voice", Icons.Rounded.Mic),
    FILTERS("Filters", Icons.Rounded.Gradient),
    ADJUST("Adjust", Icons.Rounded.Tune),
    CUTOUT("Cutout", Icons.Rounded.Person),
    ADD("Add", Icons.Rounded.Add),
}

@Composable
internal fun ToolTabs(selected: ToolTab?, dim: Set<ToolTab> = emptySet(), onSelect: (ToolTab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).border(width = 0.5.dp, color = RtColors.Hairline, shape = RoundedCornerShape(0.dp)).padding(vertical = 4.dp)
            // fades at the right edge, so it reads as a row that scrolls
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent { drawContent(); drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(0.82f to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }
            .horizontalScroll(rememberScrollState()),
    ) {
        ToolTab.entries.forEach { t ->
            val on = t == selected
            Column(
                Modifier.width(68.dp).alpha(if (t in dim) 0.35f else 1f).clickable(role = Role.Tab, onClickLabel = t.label) { onSelect(t) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(t.icon, contentDescription = null, tint = if (on) RtColors.Primary else RtColors.TextTertiary, modifier = Modifier.size(22.dp))
                Text(t.label, style = RtType.caption, color = if (on) RtColors.TextPrimary else RtColors.TextTertiary)
            }
        }
    }
}

@Composable
internal fun TreeTool(n: TNode, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.alpha(if (n.enabled) 1f else 0.35f).clickable(enabled = n.enabled, role = Role.Button, onClickLabel = if (n.kids != null) "Open" else null, onClick = onClick).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(48.dp, 40.dp).clip(RoundedCornerShape(12.dp))
                .background(if (n.on) RtColors.Primary.copy(alpha = 0.25f) else RtColors.Surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(n.icon, contentDescription = null, tint = if (n.danger) RtColors.Error else RtColors.TextPrimary, modifier = Modifier.size(20.dp))
            if (n.kids != null || n.slider != null || n.panel != null) {
                Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(5.dp).clip(RoundedCornerShape(1.dp)).background(RtColors.TextTertiary))
            }
        }
        Text(n.label, style = RtType.caption, color = if (n.danger) RtColors.Error else RtColors.TextPrimary, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The editor's ask: the box (it opens with the keyboard), quick asks, Studio's last reply, and the
 * ride's other ideas to switch the edit to (and Every story in this ride).
 */
@Composable
internal fun EditorAsk(vm: StudioViewModel, s: StudioState, reply: String?, ideas: Boolean, onSend: (String) -> Unit, onIdea: (String) -> Unit, onClose: () -> Unit) {
    var wish by remember { mutableStateOf("") }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    androidx.activity.compose.BackHandler(onBack = onClose)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (s.planning ?: reply)?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary, maxLines = 2) }
        if (ideas || s.pieces.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                s.pieces.filter { it.key != s.piece?.key }.forEach { pc ->
                    Text(pc.script.title.ifBlank { "Idea" }, style = RtType.caption, color = RtColors.TextPrimary, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(RtColors.Surface).clickable(role = Role.Button, onClickLabel = "Switch to this idea") { onIdea(pc.key) }.padding(horizontal = 10.dp, vertical = 6.dp))
                }
                if (vm.canAsk && s.planning == null) Text("Every story in this ride ›", style = RtType.caption, color = RtColors.Primary,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, RtColors.Outline, RoundedCornerShape(10.dp)).clickable(role = Role.Button) { vm.suggestAll() }.padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("One clip, no cuts", "Shorter", "No music", "Another style", "Dash speed", "No captions").forEach { chip ->
                Text(chip, style = RtType.caption, color = RtColors.TextPrimary, modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, RtColors.Outline, RoundedCornerShape(50)).clickable(role = Role.Button) { onSend(chip) }.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("✕", style = RtType.bodyStrong, color = RtColors.TextSecondary, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Close", onClick = onClose).padding(10.dp))
            OutlinedTextField(
                value = wish, onValueChange = { wish = it.take(300) }, maxLines = 3, enabled = s.planning == null,
                placeholder = { Text("One clip, no cuts · make it Speedtrap", style = RtType.body, color = RtColors.TextTertiary) },
                textStyle = RtType.body.copy(color = RtColors.TextPrimary),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = RtColors.Primary, unfocusedBorderColor = RtColors.Hairline, cursorColor = RtColors.Primary),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            Spacer(Modifier.width(8.dp))
            RoundIcon(Icons.Rounded.ArrowUpward, "Change it", primary = wish.isNotBlank()) { if (wish.isNotBlank() && s.planning == null) { onSend(wish); wish = "" } }
        }
    }
}

/** A tool found by search: its tab, where it sits (indices, as the tool bar walks them), the node and its trail. */
internal data class Found(val tab: ToolTab, val path: List<Int>, val node: TNode?, val crumb: String)

/** Every tool by name: type a word ("fade", "speed", "marker") and tap one to go straight to it. */
@Composable
internal fun ToolSearch(index: List<Found>, onPick: (Found) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    HalfCard(title = "Find a tool", tabs = emptyList(), tab = "", onTab = {}, onDone = onClose) {
    Column {
        OutlinedTextField(
            value = q, onValueChange = { q = it.take(40) }, singleLine = true,
            placeholder = { Text("Fade, speed, font, marker…", style = RtType.body, color = RtColors.TextTertiary) },
            textStyle = RtType.body.copy(color = RtColors.TextPrimary),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = RtColors.Primary, unfocusedBorderColor = RtColors.Hairline, cursorColor = RtColors.Primary),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        val words = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val hits = index.filter { f -> f.node?.enabled != false && words.all { w -> f.crumb.lowercase().contains(w) } }.take(30)
        Column {
            hits.forEach { f ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { onPick(f) }.padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(f.node?.icon ?: f.tab.icon, contentDescription = null, tint = RtColors.TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.node?.label ?: f.tab.label, style = RtType.body, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(f.crumb, style = RtType.caption, color = RtColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (hits.isEmpty()) Text("No tool by that name.", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.padding(vertical = 10.dp))
        }
    }
    }
}
