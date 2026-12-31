package com.ridetrack.app.ui.moments

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

/**
 * A moment's mixed sound ([com.ridetrack.app.studio.MomentSoundMix]) on its own player, beside a
 * video's: [mix] loaded (none: stopped and silent). The caller keeps it in step
 * ([com.ridetrack.app.moments.EngineTrackSync]) and sets its volume, and mutes the video's own sound
 * while it plays, so a moment sounds the same everywhere: the viewer, the ride's pop-up, sharing.
 */
@Composable
internal fun rememberMixPlayer(video: Player, mix: File?): ExoPlayer {
    val context = LocalContext.current
    val p = remember { ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE; volume = 0f } }
    DisposableEffect(p) { onDispose { p.release() } }
    LaunchedEffect(mix) {
        if (mix == null) {
            p.stop()
            p.clearMediaItems()
        } else {
            p.setMediaItem(MediaItem.fromUri(Uri.fromFile(mix)))
            p.prepare()
            p.seekTo(video.currentPosition.coerceAtLeast(0))
        }
    }
    return p
}

/** A moment card's sound mark: its sound check found a problem, or its cleaned sound is ready. */
enum class SoundMark { WARN, CLEAN }

/** [m]'s mark ([SoundMark]); null for a photo, or a clip not cleaned yet with nothing wrong. Reads files: off the main thread. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun soundMarkOf(context: android.content.Context, m: com.ridetrack.app.moments.Moment): SoundMark? {
    if (m.kind != com.ridetrack.app.moments.MomentKind.CLIP) return null
    val check = com.ridetrack.app.moments.SoundCheck.read(m.file)
    if (check != null && com.ridetrack.app.moments.SoundTips.of(listOf(check)).any { it.warn }) return SoundMark.WARN
    val s = com.ridetrack.app.studio.MomentSoundDefaults.of(context, m.file)
    return if (com.ridetrack.app.studio.MomentSoundMix.cached(context, m.file, m.engineFile.takeIf { it.isFile }, s) != null) SoundMark.CLEAN else null
}

/** One line on [clip]'s sound check for its Sound panel, and whether it's a problem; null without one. */
internal fun soundCheckLine(clip: File): com.ridetrack.app.moments.SoundTips.Tip? =
    com.ridetrack.app.moments.SoundCheck.read(clip)?.let { com.ridetrack.app.moments.SoundTips.of(listOf(it)) }?.let { tips -> tips.firstOrNull { it.warn } ?: tips.firstOrNull() }
