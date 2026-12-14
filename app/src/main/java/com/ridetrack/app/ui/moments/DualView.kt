package com.ridetrack.app.ui.moments

import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.ridetrack.app.moments.ClipWriter
import com.ridetrack.app.moments.DualLayout
import com.ridetrack.app.moments.DualPose
import androidx.compose.ui.zIndex
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** One camera's picture in a dual frame: a playing video, or a still. */
sealed interface DualSource {
    class Video(val player: ExoPlayer) : DualSource
    class Still(val file: File) : DualSource
}

/**
 * A moment filmed from both cameras, shown as its [layout] (half and half, or full screen with
 * a pop-up). When [editable]: drag the line between the halves, drag a half to reframe it, drag
 * the pop-up to a corner. Every change goes to [onChange]; [onTap] for a tap elsewhere (play/pause).
 */
@Composable
fun DualFrame(
    layout: DualLayout,
    sources: Map<String, DualSource>,
    modifier: Modifier = Modifier,
    editable: Boolean = true,
    onChange: (DualLayout) -> Unit = {},
    onTap: () -> Unit = {},
    /** Where the cameras are right now, for a frame of (width, height), when moving between layout points (Reels); null = as [layout]. */
    pose: ((Float, Float) -> DualPose)? = null,
) {
    val current by rememberUpdatedState(layout)
    val change by rememberUpdatedState(onChange)
    BoxWithConstraints(modifier.background(Color.Black).clip(RoundedCornerShape(0.dp))) {
        val density = LocalDensity.current
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val now = pose?.invoke(wPx, hPx) ?: DualPose.of(layout, wPx, hPx)
        // Each camera stays in its place in the composition (its video view isn't moved); which
        // is on top is its z order.
        val order = now.parts.map { it.camera }
        now.parts.sortedBy { it.camera }.forEach { part -> key(part.camera) {
            val camera = part.camera
            val b = part.box
            val pop = part.round > 0.5f
            val corner = (14 * part.round).dp
            val bw = b.width * wPx
            val bh = b.height * hPx
            var aspect by remember(camera) { mutableFloatStateOf(9f / 16f) }
            // The picture covers its box (cropped), shifted by the reframing.
            val s = maxOf(bw / aspect, bh)
            val pw = s * aspect
            val ph = s
            val panX = part.panX
            val panY = part.panY
            val ox = (bw - pw) / 2f * (1f + panX)
            val oy = (bh - ph) / 2f * (1f + panY)
            var dragAt by remember { mutableStateOf<Pair<Float, Float>?>(null) }
            Box(
                Modifier
                    .zIndex(order.indexOf(camera).toFloat())
                    .offset { IntOffset((b.left * wPx).roundToInt(), (b.top * hPx).roundToInt()) }
                    .then(dragAt?.let { d -> Modifier.offset { IntOffset(d.first.roundToInt(), d.second.roundToInt()) } } ?: Modifier)
                    .size(with(density) { bw.toDp() }, with(density) { bh.toDp() })
                    .then(if (part.round > 0f) Modifier.clip(RoundedCornerShape(corner)).border(1.5.dp, Color.White.copy(alpha = 0.85f * part.round), RoundedCornerShape(corner)) else Modifier.clip(RoundedCornerShape(0.dp)))
                    .then(
                        if (!editable) Modifier
                        else if (pop) Modifier.pointerInput(Unit) {
                            // Drag the pop-up anywhere; let go and it snaps to the nearest corner.
                            detectDragGestures(
                                onDragStart = { dragAt = 0f to 0f },
                                onDragEnd = {
                                    val l = current
                                    val bx = l.boxes(wPx, hPx)[1].second
                                    val d = dragAt ?: (0f to 0f)
                                    val cx = (bx.left + bx.width / 2f) + d.first / wPx
                                    val cy = (bx.top + bx.height / 2f) + d.second / hPx
                                    dragAt = null
                                    change(l.copy(corner = DualLayout.nearestCorner(cx, cy)))
                                },
                                onDragCancel = { dragAt = null },
                            ) { c, amount ->
                                c.consume()
                                val d = dragAt ?: (0f to 0f)
                                dragAt = (d.first + amount.x) to (d.second + amount.y)
                            }
                        } else Modifier.pointerInput(camera, bh, ph) {
                            // Reframe: drag the picture up or down within its half (side to side
                            // stays free for swiping to the next moment).
                            detectVerticalDragGestures { c, amount ->
                                c.consume()
                                val l = current
                                val (x, y) = l.pan(camera)
                                val ny = if (ph > bh + 1) y + amount / ((bh - ph) / 2f) else y
                                change(l.withPan(camera, x, ny))
                            }
                        },
                    )
                    .clickable(indication = null, interactionSource = null, role = Role.Button, onClickLabel = "Play or pause") { onTap() },
            ) {
                // Measured at the picture's own size and placed at its offset (the box clips it).
                val pictureModifier = Modifier.layout { measurable, _ ->
                    val w = pw.roundToInt().coerceAtLeast(1)
                    val h = ph.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(bw.roundToInt().coerceAtLeast(1), bh.roundToInt().coerceAtLeast(1)) { placeable.place(ox.roundToInt(), oy.roundToInt()) }
                }
                when (val src = sources[camera]) {
                    is DualSource.Video -> VideoTexture(src.player, pictureModifier) { aspect = it }
                    is DualSource.Still -> StillPicture(src.file, pictureModifier) { aspect = it }
                    null -> Box(Modifier.fillMaxSize().background(RtColors.SurfaceRaised))
                }
            }
        } }
        // Half and half: the line between them, dragged up or down.
        if (pose == null && layout.mode == DualLayout.Mode.SPLIT) {
            val y = layout.divider * hPx
            Box(
                Modifier
                    .zIndex(3f)
                    .offset { IntOffset(0, (y - with(density) { 14.dp.toPx() }).roundToInt()) }
                    .fillMaxWidth()
                    .height(28.dp)
                    .then(
                        if (!editable) Modifier
                        else Modifier.pointerInput(Unit) {
                            detectVerticalDragGestures { c, amount ->
                                c.consume()
                                val l = current
                                change(l.withDivider(l.divider + amount / hPx))
                            }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.Black))
                if (editable) Box(Modifier.width(36.dp).height(5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.9f)))
            }
        }
    }
}

/** [player]'s picture on a TextureView (clips and overlaps properly, unlike a SurfaceView). */
@Composable
private fun VideoTexture(player: ExoPlayer, modifier: Modifier, onAspect: (Float) -> Unit) {
    val aspect by rememberUpdatedState(onAspect)
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) aspect(videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height)
            }
        }
        player.addListener(l)
        player.videoSize.takeIf { it.width > 0 && it.height > 0 }?.let { l.onVideoSizeChanged(it) }
        onDispose { player.removeListener(l) }
    }
    AndroidView(
        factory = { ctx -> TextureView(ctx) },
        // Attached once per player: setting it again builds a new video surface each time (it
        // runs on every redraw), which froze the viewer. A view handed to another player lets go of the first.
        update = { view ->
            val bound = view.tag as? ExoPlayer
            if (bound !== player) {
                bound?.clearVideoTextureView(view)
                player.setVideoTextureView(view)
                view.tag = player
            }
        },
        onRelease = { view ->
            (view.tag as? ExoPlayer)?.clearVideoTextureView(view)
            view.tag = null
        },
        modifier = modifier,
    )
}

@Composable
private fun StillPicture(file: File, modifier: Modifier, onAspect: (Float) -> Unit) {
    var bmp by remember(file) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file) {
        bmp = withContext(Dispatchers.IO) { runCatching { ClipWriter.load(file, 1600)?.asImageBitmap() }.getOrNull() }
        bmp?.let { if (it.height > 0) onAspect(it.width.toFloat() / it.height) }
    }
    val b = bmp
    if (b != null) Image(b, null, contentScale = ContentScale.FillBounds, modifier = modifier)
    else Box(modifier.background(RtColors.SurfaceRaised))
}

/** Under the picture: half and half or pop-up, swap, pop-up size, reset. */
@Composable
fun DualControls(layout: DualLayout, onChange: (DualLayout) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        DualChip("Half and half", layout.mode == DualLayout.Mode.SPLIT) { onChange(layout.copy(mode = DualLayout.Mode.SPLIT)) }
        Spacer(Modifier.width(6.dp))
        DualChip("Pop-up", layout.mode == DualLayout.Mode.POP) { onChange(layout.copy(mode = DualLayout.Mode.POP)) }
        Spacer(Modifier.weight(1f))
        DualChip("Swap", false) { onChange(layout.copy(swapped = !layout.swapped)) }
        Spacer(Modifier.width(6.dp))
        DualChip("Reset", false) { onChange(layout.reset()) }
    }
    if (layout.mode == DualLayout.Mode.POP) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Pop-up size", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.width(96.dp))
            DualLayout.PopSize.entries.forEach { size ->
                DualChip(size.name, layout.size == size) { onChange(layout.copy(size = size)) }
                Spacer(Modifier.width(6.dp))
            }
        }
    }
}

@Composable
private fun DualChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) RtColors.Primary.copy(alpha = 0.18f) else RtColors.SurfaceRaised)
            .border(1.dp, if (selected) RtColors.Primary else RtColors.Outline, RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text, style = RtType.caption, color = if (selected) RtColors.Primary else RtColors.TextPrimary)
    }
}
