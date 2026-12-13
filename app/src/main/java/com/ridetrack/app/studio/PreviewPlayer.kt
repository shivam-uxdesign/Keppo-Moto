package com.ridetrack.app.studio

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.image.ImageOutput
import java.io.File
import kotlin.math.abs

/**
 * The editor's one preview. The edit plays as a playlist (one item per segment: the clip's part
 * at its speed, its reversed copy, or a freeze frame) into the editor's picture, which draws the
 * look, the camera and the graphics on top, the same as the made video. A change only swaps the
 * playlist, which a normal player takes any number of times. The next clip is loaded before the
 * cut. The sound tracks besides the clips' own play from a mixed file on a second player, kept in
 * step. A playback error reloads where it was (three tries) and then says so; it never switches
 * to another preview.
 */
@UnstableApi
class EditorPreview(context: Context) {
    val player: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        repeatMode = Player.REPEAT_MODE_ALL
        // The next clip is opened ahead, so cuts (and the transitions on them) play smoothly.
        setPreloadConfiguration(ExoPlayer.PreloadConfiguration(PRELOAD_US))
    }

    /** The song, voice-over, engine and other sound tracks, mixed (see [StudioRenderer.soundMix]). */
    private val sound: ExoPlayer = ExoPlayer.Builder(context).build()

    /** Clips with Audio FX, their sound as made (see soundMix's fxClips); those clips are muted on [player]. */
    private val fxSound: ExoPlayer = ExoPlayer.Builder(context).build()
    private var fxSegs: Set<Int> = emptySet()

    /** Held to compare: the clips' own sound without Audio FX. */
    var original: Boolean = false
        set(v) { field = v; applyLevel(); fxSound.volume = if (v) 0f else level }

    /** A freeze frame being shown (drawn over the picture); null when a clip plays. */
    var still by mutableStateOf<Bitmap?>(null)
        private set

    /** Shown on the video when the preview couldn't play after three tries; null when fine. */
    var problem by mutableStateOf<String?>(null)
        private set

    private var plan: StudioPlan? = null
    private var files: Map<String, Uri> = emptyMap()
    private var starts: List<Long> = emptyList()
    /** Each segment's length on the Reel, its source length (ms), and level. */
    private var lengths: List<Long> = emptyList()
    private var sources: List<Long> = emptyList()
    private var volumes: List<Float> = emptyList()
    /** Each segment's own volume line (empty: steady). */
    private var curves: List<List<VolumePoint>> = emptyList()
    private var images: List<Boolean> = emptyList()
    private var tries = 0
    private var level = 1f

    init {
        player.setImageOutput(object : ImageOutput {
            override fun onImageAvailable(presentationTimeUs: Long, bitmap: Bitmap) { still = bitmap }
            override fun onDisabled() { still = null }
        })
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = settle()

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) { tries = 0; problem = null }
                sound.playWhenReady = isPlaying
                fxSound.playWhenReady = isPlaying
                if (isPlaying) syncSound(force = true)
            }

            override fun onPlayerError(error: PlaybackException) {
                // Load again where it was; after three tries, say so on the video.
                if (tries < MAX_TRIES) {
                    tries++
                    val at = positionMs()
                    plan?.let { load(it, files, at) }
                } else {
                    problem = "Preview couldn't play: tap to try again"
                }
            }
        })
    }

    /** The current segment's speed, level and whether it's a still. */
    private fun settle() {
        val i = player.currentMediaItemIndex
        val speed = if (images.getOrElse(i) { false }) 1f else (sources.getOrElse(i) { 1L }.toFloat() / lengths.getOrElse(i) { 1L }.coerceAtLeast(1)).coerceIn(0.1f, 8f)
        player.playbackParameters = PlaybackParameters(speed)
        applyLevel()
        if (!images.getOrElse(i) { false }) still = null
    }

    /** The current clip's level: its volume, its volume line where the playhead is, and the screen's level. */
    private fun applyLevel() {
        val i = player.currentMediaItemIndex
        val curve = curves.getOrNull(i).orEmpty()
        val local = positionMs() - starts.getOrElse(i) { 0L }
        val line = if (curve.isEmpty()) 1f else VolumeCurve.at(curve, local)
        // Its own fades at its edges.
        val edge = (plan?.segments?.getOrNull(i) as? ClipSegment)?.let { c -> SoundLines.edge(local, c.durMs, c.fadeInMs, c.fadeOutMs) } ?: 1f
        // The Sound card's voice line and fades on the clips' sound.
        val shape = plan?.sound?.takeUnless { it.empty }?.let { SoundLines.level(it, TrackKind.CLIPS, positionMs(), plan?.totalMs ?: 0L) } ?: 1f
        // Audio FX's clips play from fxSound once it's mixed (unless held to hear the original).
        if (i in fxSegs && fxSound.mediaItemCount > 0 && !original) { player.volume = 0f; return }
        player.volume = (volumes.getOrElse(i) { 1f } * line * edge * shape * level).coerceIn(0f, 1f)
    }

    /** Loads [p] and goes to [atMs] (Reel time). */
    fun load(p: StudioPlan, files: Map<String, Uri>, atMs: Long) {
        val items = ArrayList<MediaItem>()
        val lens = ArrayList<Long>()
        val srcs = ArrayList<Long>()
        val vols = ArrayList<Float>()
        val imgs = ArrayList<Boolean>()
        val crvs = ArrayList<List<VolumePoint>>()
        val first = p.clips.firstOrNull() ?: return
        val last = p.clips.last()
        for (seg in p.segments) {
            val cs = seg as? ClipSegment
            val (clip, from) = when (seg) {
                is ClipSegment -> seg to seg.inMs
                is TitleSegment -> first to (first.inMs - seg.durMs).coerceAtLeast(0)
                is StatsSegment -> last to 0L
            }
            val uri = files[clip.bit.momentId] ?: clip.bit.source?.let(Uri::parse) ?: return
            val dur = seg.durMs.coerceAtLeast(MIN_MS)
            val stillFile = cs?.still?.let(::File)?.takeIf { it.isFile }
            val reversed = cs?.reverse?.let(::File)?.takeIf { it.isFile }
            // How much of the clip plays in the segment (more than it shows when sped up).
            val src = when {
                stillFile != null -> dur
                cs != null -> cs.sourceMs.coerceAtMost(clip.bit.clipDurationMs - from).coerceAtLeast(MIN_MS)
                else -> dur.coerceAtMost(clip.bit.clipDurationMs - from).coerceAtLeast(MIN_MS)
            }
            items += when {
                stillFile != null -> MediaItem.Builder().setUri(Uri.fromFile(stillFile)).setMimeType(MimeTypes.IMAGE_JPEG).setImageDurationMs(dur).build()
                reversed != null -> clipped(Uri.fromFile(reversed), 0, src)
                else -> clipped(uri, from, from + src)
            }
            lens += dur
            srcs += src
            imgs += stillFile != null
            crvs += cs?.curve.orEmpty()
            vols += if (cs != null && stillFile == null && reversed == null) ((if (cs.lines.isNotEmpty()) 1f else CLIP_RIDING) * cs.volume * p.mix.gain(TrackKind.CLIPS)).coerceIn(0f, 1f) else 0f
        }
        plan = p
        this.files = files
        starts = TimelineEdits.starts(p)
        lengths = lens
        sources = srcs
        volumes = vols
        curves = crvs
        images = imgs
        val (i, local) = TimelineEdits.at(p, atMs.coerceIn(0, p.totalMs))
        player.setMediaItems(items, i, sourceMs(i, local))
        player.prepare()
        settle()
        syncSound(force = true)
    }

    private fun clipped(uri: Uri, fromMs: Long, toMs: Long) = MediaItem.Builder().setUri(uri)
        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(fromMs).setEndPositionMs(toMs).build())
        .build()

    /** [local] Reel ms into segment [i] as ms into its item (its clip time runs at the segment's speed). */
    private fun sourceMs(i: Int, local: Long): Long = local * sources.getOrElse(i) { 1L } / lengths.getOrElse(i) { 1L }.coerceAtLeast(1)

    /** Where the preview is, in Reel ms. */
    fun positionMs(): Long {
        val i = player.currentMediaItemIndex
        val local = player.currentPosition * lengths.getOrElse(i) { 1L } / sources.getOrElse(i) { 1L }.coerceAtLeast(1)
        return (starts.getOrNull(i) ?: 0L) + local
    }

    fun seek(ms: Long) {
        val p = plan ?: return
        val (i, local) = TimelineEdits.at(p, ms.coerceIn(0, p.totalMs))
        player.seekTo(i, sourceMs(i, local))
        syncSound(force = true)
    }

    /** Plays the mixed sound tracks from [file] (null: none), in step with the picture. */
    fun setSound(file: File?) {
        if (file == null) { sound.clearMediaItems(); return }
        sound.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        sound.prepare()
        syncSound(force = true)
        sound.playWhenReady = player.isPlaying
    }

    /** Plays the Audio FX clips' sound from [file] (null: none); [segs] are the segments in it. */
    fun setFxSound(file: File?, segs: Set<Int>) {
        if (file == null || segs.isEmpty()) { fxSound.clearMediaItems(); fxSegs = emptySet(); applyLevel(); return }
        fxSound.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        fxSound.prepare()
        fxSegs = segs
        fxSound.volume = if (original) 0f else level
        applyLevel()
        syncSound(force = true)
        fxSound.playWhenReady = player.isPlaying
    }

    /** Keeps the sound tracks with the picture (call often while playing); [force] jumps it there now. */
    fun syncSound(force: Boolean = false) {
        // The clip's volume line follows the playhead (called often enough to sound smooth).
        if (curves.getOrNull(player.currentMediaItemIndex)?.isNotEmpty() == true || plan?.sound?.empty == false || plan?.segments?.any { it is ClipSegment && (it.fadeInMs > 0 || it.fadeOutMs > 0) } == true) applyLevel()
        if (fxSegs.isNotEmpty()) applyLevel()
        val at = positionMs()
        if (fxSound.mediaItemCount > 0 && (force || abs(fxSound.currentPosition - at) > DRIFT_MS)) fxSound.seekTo(at)
        if (sound.mediaItemCount == 0) return
        if (force || abs(sound.currentPosition - at) > DRIFT_MS) sound.seekTo(at)
    }

    /** All sound at [v] of its level (quiet while the rider records a voice-over). */
    fun setLevel(v: Float) {
        level = v
        applyLevel()
        sound.volume = v
        fxSound.volume = if (original) 0f else v
    }

    /** After "tap to try again". */
    fun retry() {
        tries = 0
        problem = null
        val at = positionMs()
        plan?.let { load(it, files, at) }
    }

    fun release() {
        player.release()
        sound.release()
        fxSound.release()
    }

    private companion object {
        const val PRELOAD_US = 2_000_000L
        const val MAX_TRIES = 3
        const val DRIFT_MS = 120L
        const val MIN_MS = 100L
        /** Riding noise plays a little quieter than talking (as in the made video). */
        const val CLIP_RIDING = 0.55f
    }
}
