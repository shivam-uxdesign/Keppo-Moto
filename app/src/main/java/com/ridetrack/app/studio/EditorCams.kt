package com.ridetrack.app.studio

import androidx.compose.foundation.layout.Arrangement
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
 * The Cameras card's live picture over the preview: the clip piece's two cameras as [layout],
 * kept in step with the edit (it plays while the edit plays, shows the frame at the playhead
 * otherwise). Drag the line, a half or the pop-up as in the viewer; every change to [onChange].
 */
@Composable
internal fun CamsLive(main: File, cs: ClipSegment, segStart: Long, layout: DualLayout, pos: () -> Long, edit: Player, onChange: (DualLayout) -> Unit, modifier: Modifier = Modifier, editable: Boolean = true) {
    val context = LocalContext.current
    val clip = main.extension.equals("mp4", true)
    val mainCam = remember(main) { mainCameraOf(main) }
    val info = remember(main) { DualPair.read(main, mainCam) }
    val pairFile = remember(main) { DualPair.file(main, clip) }
    val otherCam = info?.camera ?: if (mainCam == "back") "front" else "back"
    if (!clip) {
        DualFrame(layout, mapOf(mainCam to DualSource.Still(main), otherCam to DualSource.Still(pairFile)), modifier.fillMaxSize(), editable = editable, onChange = onChange)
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
    val piece by rememberUpdatedState(cs)
    val start by rememberUpdatedState(segStart)
    LaunchedEffect(players) {
        while (true) {
            val p = piece
            // Reel time to the clip's own time (a freeze frame holds its first frame).
            val local = (pos() - start).coerceIn(0, p.durMs)
            val mainMs = p.inMs + if (p.still != null || p.durMs <= 0) 0 else local * p.sourceMs / p.durMs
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
    )
}

/** The Cameras card: half and half or pop-up, swap, pop-up size, reset; drags on the picture above. */
@Composable
internal fun CamsPanel(layout: DualLayout, own: Boolean, onChange: (DualLayout) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DualControls(layout, onChange)
        Text(
            (if (own) "This piece's own layout, for this Reel only. " else "As laid out in the clip's viewer until you change it here. ") +
                "Drag the line, a half or the pop-up on the picture. Split the clip to change it partway.",
            style = RtType.caption, color = RtColors.TextTertiary,
        )
    }
}
