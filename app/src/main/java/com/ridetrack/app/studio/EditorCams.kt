package com.ridetrack.app.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.ridetrack.app.moments.DualMotion
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.ridetrack.app.moments.DualLayout
import com.ridetrack.app.moments.DualPair
import com.ridetrack.app.ui.moments.DualControls
import com.ridetrack.app.ui.moments.DualFrame
import com.ridetrack.app.ui.moments.DualSource
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs

/** The camera filmed into [main] ("back" or "front"): the other one from its pair's. */
internal fun mainCameraOf(main: File): String = if (DualPair.read(main, null)?.camera == "front") "back" else "front"

/**
 * The two cameras live over the preview, kept in step with the edit (they play while the edit
 * plays, show the frame at the playhead otherwise). With layout [points] (clip ms, layout) they
 * move as the made video will; [layout] is what a drag changes (and while [still], all that
 * shows). Drag the line, a half or the pop-up as in the viewer; every change to [onChange].
 */
@Composable
internal fun CamsLive(
    main: File,
    cs: ClipSegment,
    segStart: Long,
    layout: DualLayout,
    points: List<Pair<Long, DualLayout>>,
    shape: (Int, Float) -> Float,
    pos: () -> Long,
    edit: Player,
    onChange: (DualLayout) -> Unit,
    modifier: Modifier = Modifier,
    editable: Boolean = true,
    still: Boolean = false,
) {
    val context = LocalContext.current
    val clip = main.extension.equals("mp4", true)
    val mainCam = remember(main) { mainCameraOf(main) }
    val info = remember(main) { DualPair.read(main, mainCam) }
    val pairFile = remember(main) { DualPair.file(main, clip) }
    val otherCam = info?.camera ?: if (mainCam == "back") "front" else "back"
    val piece by rememberUpdatedState(cs)
    val start by rememberUpdatedState(segStart)
    // Where the playhead is in the clip's own recording, every frame (the cameras move with it).
    var clipNow by remember { mutableLongStateOf(StudioCams.clipMs(cs, pos() - segStart)) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            clipNow = StudioCams.clipMs(piece, pos() - start)
        }
    }
    val moving = points.size > 1 && !still
    val pose: ((Float, Float) -> com.ridetrack.app.moments.DualPose)? =
        if (moving) { w, h -> DualMotion.at(points, clipNow, w, h, shape) } else null
    if (!clip) {
        DualFrame(layout, mapOf(mainCam to DualSource.Still(main), otherCam to DualSource.Still(pairFile)), modifier.fillMaxSize(), editable = editable, onChange = onChange, pose = pose)
        return
    }
    val players = remember(main) {
        listOf(main, pairFile).map { f ->
            ExoPlayer.Builder(context).build().apply {
                volume = 0f
                setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(f)))
                prepare()
            }
        }
    }
    DisposableEffect(players) { onDispose { players.forEach { it.release() } } }
    LaunchedEffect(players) {
        while (true) {
            val p = piece
            val mainMs = StudioCams.clipMs(p, pos() - start)
            val wants = listOf(mainMs, info?.pairAt(mainMs) ?: mainMs)
            players.forEachIndexed { k, pl ->
                val want = wants[k]
                if (edit.isPlaying && p.still == null) {
                    if (!pl.playWhenReady) pl.playWhenReady = true
                    if (abs(pl.currentPosition - want) > LAYER_DRIFT_MS) pl.seekTo(want)
                } else {
                    if (pl.playWhenReady) pl.playWhenReady = false
                    if (abs(pl.currentPosition - want) > FRAME_MS) pl.seekTo(want)
                }
            }
            delay(60)
        }
    }
    DualFrame(
        layout,
        mapOf(mainCam to DualSource.Video(players[0]), otherCam to DualSource.Video(players[1])),
        modifier.fillMaxSize(),
        editable = editable,
        onChange = onChange,
        pose = pose,
    )
}

/**
 * The Cameras card: half and half or pop-up, swap, pop-up size, reset; drags on the picture
 * above. Layout points: ◆ adds one at the playhead (the cameras move from point to point);
 * with points, a change sets the point at the playhead. Each point: tap to go to it, ✕ to take
 * it out. [keys] are (ms into the piece, at the playhead?).
 */
@Composable
internal fun CamsPanel(
    layout: DualLayout,
    own: Boolean,
    keys: List<Pair<Long, Boolean>>,
    onChange: (DualLayout) -> Unit,
    onAddKey: () -> Unit,
    onGoTo: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    ease: Ease? = null,
    onEase: (Ease) -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DualControls(layout, onChange)
        if (ease != null) EaseRow(ease, onEase)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeyChip(if (keys.isEmpty()) "◆ Add point" else "◆ Point here", on = false, onClick = onAddKey)
            keys.forEachIndexed { k, (ms, here) ->
                KeyChip("◆ ${clock(ms)}", on = here, onClick = { onGoTo(k) }, onRemove = { onRemove(k) })
            }
            if (keys.size > 1) KeyChip("Clear", on = false, onClick = onClear)
        }
        Text(
            when {
                keys.size > 1 -> "Points: the cameras move from one layout to the next. Go to a point (or anywhere) and change the layout to set it there."
                own -> "This piece's own layout, for this Reel only. ◆ adds a point, to move the cameras over the piece."
                else -> "As laid out in the clip's viewer until you change it here. Drag the line, a half or the pop-up on the picture."
            },
            style = RtType.caption, color = RtColors.TextTertiary,
        )
    }
}

/** How a point moves on to the next one. */
@Composable
internal fun EaseRow(ease: Ease, onEase: (Ease) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("To the next", style = RtType.caption, color = RtColors.TextSecondary)
        Ease.entries.forEach { e -> KeyChip(e.label, on = e == ease, onClick = { onEase(e) }) }
    }
}

@Composable
private fun KeyChip(text: String, on: Boolean, onClick: () -> Unit, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) RtColors.Primary.copy(alpha = 0.18f) else RtColors.SurfaceRaised)
            .border(1.dp, if (on) RtColors.Primary else RtColors.Outline, RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = if (onRemove != null) 4.dp else 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = RtType.caption, color = if (on) RtColors.Primary else RtColors.TextPrimary)
        if (onRemove != null) {
            Box(Modifier.padding(start = 4.dp).size(22.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Take out this point", onClick = onRemove), contentAlignment = Alignment.Center) {
                Text("✕", style = RtType.caption, color = RtColors.TextSecondary)
            }
        }
    }
}
