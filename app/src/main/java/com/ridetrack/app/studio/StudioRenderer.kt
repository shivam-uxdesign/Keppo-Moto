package com.ridetrack.app.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.net.Uri
import android.util.Log
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.audio.SpeedChangingAudioProcessor
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMuxer
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/** Everything the video needs besides the plan. */
data class RenderInput(
    val plan: StudioPlan,
    /** Each clip's video by moment id: a moment's file, or a gallery video's content URI. */
    val files: Map<String, Uri>,
    val card: RideCard,
    val options: StudioOptions,
    /** Speed (km/h) and clock text at a wall time. */
    val speedAt: (Long) -> Int,
    val clockAt: (Long) -> String,
    /** The rider's own song; null = no music. */
    val music: Uri?,
    /** The song's level while the rider talks (0..1). */
    val duck: Float = 0.25f,
    /** Title label and hook line on the first clip. */
    val opener: StudioArt.Opener? = null,
    /** The voice-over as one track as long as the Reel; its captions and where it talks, in Reel ms. */
    val voice: File? = null,
    val voiceLines: List<CaptionLine> = emptyList(),
    /** Size, frame rate and bitrate to write; null = the Reel as usual (1080p, 30 fps). */
    val output: OutputSpec? = null,
    /** The rider's brand kit (used when the options turn it on). */
    val brand: BrandKit? = null,
    /** Lean (degrees, + right) at a wall time; null where it isn't known. */
    val leanAt: (Long) -> Int? = { null },
    /** How hard the engine revs (0..1) ms into a moment's clip; null where unknown. */
    val revAt: (String, Long) -> Float? = { _, _ -> null },
    /** The Share page's live numbers for clip (moment id) at a wall time; null where there's nothing to show. */
    val momentAt: (String, Long) -> com.ridetrack.app.share.MomentOverlay? = { _, _ -> null },
    /** The whole ride for the Share page's ride cards; null for phone videos only. */
    val shareCard: com.ridetrack.app.share.ShareCardData? = null,
)

/**
 * Makes the Reel with Media3 Transformer: each segment is a part of a clip, cropped to
 * 1080×1920, with its camera move, the vibe's colour grade and the drawn graphics on top.
 * The title and stats play over a clip with its sound off. The song, if any, is a second
 * track that dips while the rider talks.
 */
@UnstableApi
class StudioRenderer(private val context: Context) {

    /** The finished file, a note when it had to leave something out, and the attempts that failed on the way. */
    data class Rendered(val file: File, val note: String?, val failures: List<Throwable> = emptyList())

    /** Every export attempt failed; each attempt's error is attached (suppressed) with its stack trace. */
    class ExportFailed(message: String) : Exception(message)

    /** How layers are made: combined by Media3, drawn frame by frame (slower, any phone), or there are none. */
    private enum class LayerMode { COMPOSITE, DRAWN, NONE }

    /** One way of exporting; later ones leave things out, in case a phone's encoder or muxer chokes. */
    private data class Attempt(val inAppMuxer: Boolean, val extraTracks: Boolean, val sound: Boolean, val note: String?, val layers: LayerMode = LayerMode.NONE)

    /** The drawn layers of the export in progress (released when it ends). */
    private var drawer: LayerDrawer? = null

    /**
     * Tries Media3's own muxer first (it copes with odd timestamps), then the phone's, then
     * without the song and voice-over tracks, then without sound. Fails with every error's reason.
     */
    suspend fun render(input: RenderInput, output: File, onProgress: (Int) -> Unit): Result<Rendered> =
        renderReady(withDuals(input), output, onProgress)

    /** Clips filmed from both cameras are used as laid out in the viewer (made now if needed). */
    private suspend fun withDuals(input: RenderInput): RenderInput {
        val files = input.files.mapValues { (_, uri) ->
            val f = uri.takeIf { it.scheme == "file" }?.path?.let(::File)
            // A both-camera picture already chosen stands for its clip.
            val main = f?.let(::mainOf)
            if (main != null && DualRender.hasPair(main)) Uri.fromFile(DualRender.mediaFor(context, main)) else uri
        }
        // Pieces laid out their own way in this Reel: their own pictures (a failure: the moment's).
        val own = StudioCams.wanted(input.plan).mapNotNull { (id, layout) ->
            val main = input.files[id]?.takeIf { it.scheme == "file" }?.path?.let(::File)?.let(::mainOf) ?: return@mapNotNull null
            if (!DualRender.hasPair(main)) return@mapNotNull null
            val made = runCatching { DualRender.make(context, main, layout) }.getOrNull() ?: return@mapNotNull null
            StudioCams.key(id, layout) to Uri.fromFile(made)
        }.toMap()
        val all = files + own
        return if (all == input.files) input else input.copy(files = all)
    }

    /** A moment's own file from its made both-camera picture (or the file itself). */
    private fun mainOf(f: File): File {
        val stem = f.nameWithoutExtension
        return if (stem.endsWith(".dual")) File(f.parentFile, stem.removeSuffix(".dual") + "." + f.extension) else f
    }

    private suspend fun renderReady(input: RenderInput, output: File, onProgress: (Int) -> Unit): Result<Rendered> {
        val plan = input.plan
        // Cutouts: the rider found on each clip first (kept in the cache, so usually done already).
        masks = withContext(Dispatchers.IO) {
            plan.segments.mapIndexedNotNull { i, seg ->
                val cs = (seg as? ClipSegment)?.takeIf { CutoutMasks.shows(it) } ?: return@mapIndexedNotNull null
                val uri = StudioCams.uriFor(input.files, cs) ?: return@mapIndexedNotNull null
                val (a, b) = CutoutMasks.range(cs)
                CutoutMasks.make(context, uri, a, b)?.let { i to it }
            }.toMap()
        }
        // Audio FX: noise, voice and fixes worked out (usually done already while editing).
        prepared = withContext(Dispatchers.Default) { preparedFor(input, make = true) }
        val extras = input.music != null || input.voice != null || plan.audio.isNotEmpty() || plan.layers.any { it.volume > 0f }
        val hasLayers = plan.layers.isNotEmpty()
        // Videos on top below another row: only the frame-by-frame way can put them in order.
        // Laid over the finished picture only when that's where they belong: above every other row,
        // and no caption showing while they play (it must stay in front).
        val layersUnder = hasLayers && (!Stack.layersOnTop(Stack.normalize(plan), input.options) || Stack.captionsUnderLayers(plan, input.options, input.voiceLines))
        val first = if (hasLayers && !layersUnder) LayerMode.COMPOSITE else if (hasLayers) LayerMode.DRAWN else LayerMode.NONE
        val simple = if (hasLayers) LayerMode.DRAWN else LayerMode.NONE
        val attempts = listOfNotNull(
            Attempt(inAppMuxer = true, extraTracks = true, sound = true, note = null, layers = first),
            Attempt(inAppMuxer = false, extraTracks = true, sound = true, note = null, layers = first),
            // Layers drawn frame by frame: slower, but any phone can.
            if (hasLayers) Attempt(inAppMuxer = true, extraTracks = true, sound = true, note = "Made with a simpler method on this phone (layers drawn frame by frame).", layers = LayerMode.DRAWN) else null,
            if (extras) Attempt(inAppMuxer = true, extraTracks = false, sound = true, note = "Made without the extra sound tracks (song, voice-over, engine, detached sound): this phone couldn't mix them in.", layers = simple) else null,
            Attempt(inAppMuxer = true, extraTracks = false, sound = false, note = "Made without sound: this phone couldn't write the sound track. Send me the error below.", layers = simple),
        )
        val reasons = ArrayList<String>()
        val failures = ArrayList<Throwable>()
        var retried = false
        for (a in attempts) {
            var r = export(input, a, output, onProgress)
            // A decoder that fails once can work a moment later (the phone was short of them: on
            // 30 Nov attempt 2 made a Reel attempt 1 couldn't, same clips). One more try, after a pause.
            if (!retried && r.exceptionOrNull()?.let(::decoderFailed) == true) {
                retried = true
                val e = r.exceptionOrNull()!!
                failures += IllegalStateException("Attempt ${failures.size + 1} ($a) failed: ${describe(e)}; tried again in 3 s", e)
                onProgress(0)
                delay(3_000)
                r = export(input, a, output, onProgress)
            }
            if (a.sound && plan.sound.loudness) r = r.mapCatching { f -> readyForReels(f) }
            r.onSuccess { return Result.success(Rendered(it, a.note?.let { n -> if (a.sound) n else "$n (${reasons.joinToString(" / ")})" }, failures)) }
            val e = r.exceptionOrNull()!!
            if (e is kotlinx.coroutines.CancellationException) throw e
            reasons += describe(e)
            failures += IllegalStateException("Attempt ${failures.size + 1} ($a) failed: ${describe(e)}", e)
            Log.w(TAG, "Export attempt $a failed", e)
            onProgress(0)
        }
        // Every way failed on a decoder: find the clips this phone can't read and make it without them.
        if (!leavingOut && failures.any { f -> generateSequence(f) { it.cause }.any(::decoderFailed) }) {
            val bad = unreadable(input)
            val kept = withoutClips(input.plan, bad)
            if (bad.isNotEmpty() && kept != null) {
                leavingOut = true
                val again = render(input.copy(plan = kept), output, onProgress)
                again.onSuccess { done ->
                    val n = bad.size
                    val left = "Left out $n clip${if (n > 1) "s" else ""} this phone couldn't read"
                    val note = listOfNotNull(left, done.note).joinToString(". ")
                    val why = IllegalStateException("Left out ${bad.entries.joinToString { e -> "${e.key} (${e.value})" }}: they failed to decode")
                    return Result.success(Rendered(done.file, note, failures + why + done.failures))
                }
            }
        }
        val all = ExportFailed(reasons.distinct().joinToString(" / "))
        failures.forEach { all.addSuppressed(it) }
        return Result.failure(all)
    }

    /** Set while making again without unreadable clips, so it's tried once. */
    private var leavingOut = false

    /** The plan's clips (moment id → file) that this phone can't decode. */
    private suspend fun unreadable(input: RenderInput): Map<String, String> = withContext(Dispatchers.IO) {
        val ids = (input.plan.segments.filterIsInstance<ClipSegment>().map { it.bit.momentId } + input.plan.layers.map { it.bit.momentId }).distinct()
        ids.mapNotNull { id -> input.files[id]?.let { uri -> if (ClipProbe.readable(context, uri)) null else id to (uri.lastPathSegment ?: uri.toString()) } }.toMap()
    }

    /** True for a decoder failing (not the encoder or the muxer). */
    private fun decoderFailed(e: Throwable): Boolean =
        (e as? ExportException)?.errorCode in setOf(ExportException.ERROR_CODE_DECODING_FAILED, ExportException.ERROR_CODE_DECODER_INIT_FAILED)


    /** "Muxer error (ERROR_CODE_MUXING_FAILED: Failed to write sample …)" — enough to find the cause. */
    private fun describe(e: Throwable): String {
        val code = (e as? ExportException)?.errorCodeName
        val causes = generateSequence(e.cause) { it.cause }.take(3).mapNotNull { it.message?.take(120) }.toList()
        return listOfNotNull(e.message, code, causes.joinToString(": ").ifBlank { null }).joinToString(" · ")
    }

    private suspend fun export(input: RenderInput, a: Attempt, output: File, onProgress: (Int) -> Unit): Result<File> {
        output.delete()
        // Built off the screen's thread: it reads whole sound files (see soundMix).
        val composition = withContext(Dispatchers.Default) { runCatching { composition(input, a) } }.getOrElse { return Result.failure(it) }
        return withContext(TransformerThread.dispatcher) {
            suspendCancellableCoroutine { cont ->
                val transformer = Transformer.Builder(context)
                    .setLooper(TransformerThread.looper)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .apply {
                        input.output?.let { o ->
                            setEncoderFactory(
                                androidx.media3.transformer.DefaultEncoderFactory.Builder(context)
                                    .setRequestedVideoEncoderSettings(androidx.media3.transformer.VideoEncoderSettings.Builder().setBitrate(o.bitrate).build())
                                    .setEnableFallback(true)
                                    .build(),
                            )
                        }
                    }
                    .apply { if (a.inAppMuxer) setMuxerFactory(InAppMuxer.Factory.Builder().build()) }
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(Result.success(output))
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            output.delete()
                            if (cont.isActive) cont.resume(Result.failure(exportException))
                        }
                    })
                    .build()
                transformer.start(composition, output.path)
                val poll = CoroutineScope(TransformerThread.dispatcher).launch {
                    val holder = ProgressHolder()
                    while (cont.isActive) {
                        if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress.let { p -> TransformerThread.onMain { onProgress(p) } }
                        delay(200)
                    }
                }
                // Off the screen's thread: cancelling waits for the export to stop.
                cont.invokeOnCancellation {
                    poll.cancel()
                    TransformerThread.cancel { transformer.cancel(); output.delete() }
                }
            }
        }.also {
            drawer?.release()
            drawer = null
        }
    }

    /** True while building the editor's preview (frames may start anywhere). */
    private var preview = false

    /**
     * The edit as the made video would be, for the editor's exact preview: graphics, colour,
     * camera moves and every sound track. Layers aren't in it (the editor shows them as stills).
     */
    fun previewComposition(input: RenderInput): Composition {
        preview = true
        return composition(input, Attempt(inAppMuxer = true, extraTracks = true, sound = true, note = null, layers = LayerMode.NONE))
    }

    private fun composition(input: RenderInput, a: Attempt): Composition {
        val plan = input.plan
        val segs = plan.segments
        val clips = plan.clips
        require(clips.isNotEmpty()) { "No clips to use" }
        val art = StudioArt(context, brand = input.brand?.takeIf { input.options.brand }, grainOn = input.options.grain, accentOverride = input.options.accent).also { it.redlineStroke = input.options.redlineStroke }
        val mix = plan.mix
        drawer?.release()
        drawer = if (a.layers == LayerMode.DRAWN) LayerDrawer(context, plan.layers) { l -> uriOf(input, l.bit) } else null
        val items = segs.mapIndexed { i, seg -> item(input, art, i, seg, a.sound) }
        val sequences = mutableListOf<EditedMediaItemSequence>()
        // Layers first (the first is drawn on top; the newest layer is on top), then the main video.
        val stacked = plan.layers.asReversed()
        if (a.layers == LayerMode.COMPOSITE) stacked.forEach { sequences += layerSequence(input, art, it) }
        sequences += EditedMediaItemSequence(items)
        fun build(): Composition = Composition.Builder(if (preview) sequences.map(::withDurations) else sequences)
            .apply { if (a.layers == LayerMode.COMPOSITE) setVideoCompositorSettings(LayerCompositor(stacked, art.w, art.h)) }
            .apply {
                // Ready for Reels: a limiter on the whole mix now; the level is set after (see readyForReels).
                val master = listOfNotNull<androidx.media3.common.audio.AudioProcessor>(MasterProcessor(0.0).takeIf { a.sound && plan.sound.loudness && !preview })
                val out = input.output?.let(::outputEffects).orEmpty()
                if (master.isNotEmpty() || out.isNotEmpty()) setEffects(Effects(master, out))
            }
            .apply { if (a.sound) experimentalSetForceAudioTrack(true) }
            .build()
        if (!a.sound || !a.extraTracks) return build()
        sequences += extraSequences(input)
        return build()
    }

    /** The sound tracks besides the clips' own: voice-over, song, detached sounds, the engine mic, layers' sound. */
    private fun extraSequences(input: RenderInput): List<EditedMediaItemSequence> {
        val plan = input.plan
        val mix = plan.mix
        val sequences = ArrayList<EditedMediaItemSequence>()
        val total = plan.totalMs
        val talk = plan.talkingRanges() + voiceRanges(input)
        val shape = plan.sound
        // The Sound card: a track's line and fades on the Reel's clock, and whether it dips under the voice.
        fun line(k: TrackKind, reelMs: Long) = SoundLines.level(shape, k, reelMs, total)
        fun dips(k: TrackKind, level: Float): (Long) -> Float =
            if (mix.duck && SoundLines.ducks(shape, k)) SoundLines.duckRamps(shape).let { (dn, up) -> GainProcessor.ducking(talk, shape.duckLevel ?: level, dn, up) } else { _ -> 1f }
        input.voice?.let { wav ->
            val g = mix.gain(TrackKind.VOICE_OVER)
            val fx = listOfNotNull(ReelClean.forVoiceOver(plan)?.takeIf { it.active }?.let { FxProcessor(it, prepared["voice"], 0) })
            sequences += EditedMediaItemSequence(listOf(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(wav))).setEffects(Effects(fx + GainProcessor { us -> g * line(TrackKind.VOICE_OVER, us / 1000) }, emptyList())).build()))
        }
        input.music?.let { uri ->
            val duck = dips(TrackKind.MUSIC, input.duck)
            val g = mix.gain(TrackKind.MUSIC)
            val music = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setRemoveVideo(true)
                // The song fades in and out at the ends, and dips while the rider talks.
                .setEffects(Effects(listOfNotNull(shape.musicFx?.takeIf { it.active }?.let { FxProcessor(it.copy(cleanOn = false, noiseOn = false, voiceOn = false, fixes = emptyList()), null, 0) }) + GainProcessor { us -> MUSIC_LEVEL * g * duck(us) * fade(us / 1000, total) * line(TrackKind.MUSIC, us / 1000) * VolumeCurve.at(shape.musicLine, us / 1000) }, emptyList()))
                .build()
            sequences += EditedMediaItemSequence(listOf(music), true)
        }
        // Detached sounds, the engine mic, and layers' own sound, each lined up on its own track.
        plan.audio.forEach { au ->
            val g = mix.gain(au.kind)
            if (g == 0f) return@forEach
            val uri = au.file?.let(Uri::parse) ?: uriOf(input, au.bit) ?: return@forEach
            val duck = dips(au.kind, 0.35f)
            // The engine mic's horns and bumps turned down (or as the rider chose for each).
            val cleanEngine = if (au.kind == TrackKind.ENGINE && au.file != null) {
                EngineNoises.ofUri(context, au.file).takeIf { it.isNotEmpty() }?.let { EngineCleanProcessor(it, au.noise, au.inMs) }
            } else {
                null
            }
            val fx = ReelClean.forAudio(plan, au)?.takeIf { it.active }?.let { FxProcessor(it, prepared["audio:${au.id}"], au.inMs) }
            sequences += audioSequence(au.startMs, uri, au.inMs, au.durMs, clean = false, extra = listOfNotNull(fx, cleanEngine)) { local ->
                TrackEdits.levelAt(au, local) * g * duck((au.startMs + local) * 1000) * line(au.kind, au.startMs + local)
            }
        }
        plan.layers.filter { it.volume > 0f }.forEach { l ->
            val g = mix.gain(TrackKind.LAYERS) * l.volume
            val uri = uriOf(input, l.bit) ?: return@forEach
            val duck = dips(TrackKind.LAYERS, 0.35f)
            if (g > 0f) sequences += audioSequence(l.startMs, uri, l.inMs, l.durMs, clean = false) { local -> g * fade(local, l.durMs, 80) * duck((l.startMs + local) * 1000) * line(TrackKind.LAYERS, l.startMs + local) }
        }
        return sequences
    }

    /**
     * For the editor's preview: the sound tracks besides the clips' own mixed into one audio file
     * ([out], AAC) as long as the Reel. Null when there are none.
     */
    suspend fun soundMix(input: RenderInput, out: File, fxClips: Boolean = false): File? {
        // Off the screen's thread: getting the sounds ready reads whole files (the engine mic's
        // horns and bumps are found by decoding it), which froze the editor ("isn't responding").
        val (extras, silence) = withContext(Dispatchers.Default) {
            prepared = preparedFor(input, make = false)
            val made = runCatching { if (fxClips) listOfNotNull(fxClipSequence(input)) else extraSequences(input) }.getOrNull()
            (made ?: return@withContext null to null).let { ex ->
                if (ex.isEmpty()) ex to null else ex to Fillers.silence(context, input.plan.totalMs)
            }
        }
        if (extras == null || extras.isEmpty() || silence == null) return null
        // A silent track as long as the Reel first: it sets the length (the song loops to it).
        val base = EditedMediaItemSequence(listOf(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(silence))).build()))
        val composition = Composition.Builder(listOf(base) + extras).experimentalSetForceAudioTrack(true).build()
        out.delete()
        return withContext(TransformerThread.dispatcher) {
            suspendCancellableCoroutine { cont ->
                val t = Transformer.Builder(context)
                    .setLooper(TransformerThread.looper)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setMuxerFactory(InAppMuxer.Factory.Builder().build())
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) { if (cont.isActive) cont.resume(out) }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            Log.w(TAG, "Preview sound mix failed", exportException)
                            out.delete()
                            if (cont.isActive) cont.resume(null)
                        }
                    })
                    .build()
                t.start(composition, out.path)
                // The editor closing cancels this: never wait for it on the screen's thread (it froze the app).
                cont.invokeOnCancellation { TransformerThread.cancel { t.cancel(); out.delete() } }
            }
        }
    }

    /** Segments whose own sound has Audio FX on (the preview plays these from [soundMix] with fxClips). */
    fun fxClips(plan: StudioPlan): Set<Int> = plan.segments.indices.filter { i ->
        (plan.segments[i] as? ClipSegment)?.takeIf { !it.tail && it.still == null && it.reverse == null }?.let { ReelClean.forClip(plan, it) }?.active == true
    }.toSet()

    /** The clips with Audio FX, their sound only, each at its place in the Reel. Null when there are none. */
    private fun fxClipSequence(input: RenderInput): EditedMediaItemSequence? {
        val plan = input.plan
        val which = fxClips(plan).sorted()
        if (which.isEmpty()) return null
        val items = ArrayList<EditedMediaItem>()
        var at = 0L
        for (i in which) {
            val cs = plan.segments[i] as ClipSegment
            val uri = uriOf(input, cs.bit) ?: continue
            val from = cs.inMs
            val srcLen = cs.sourceMs.coerceAtMost(cs.bit.clipDurationMs - from).coerceAtLeast(300)
            val dur = Speed.outMs(srcLen, cs.speed, cs.steps)
            val start = plan.startOf(i)
            if (start > at) items += EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(Fillers.silence(context, start - at)))).build()
            items += EditedMediaItem.Builder(clipped(uri, from, from + srcLen)).setRemoveVideo(true)
                .setEffects(Effects(audioProcs(input, i, cs, from, srcLen, dur), emptyList())).build()
            at = maxOf(at, start) + dur
        }
        return items.takeIf { it.isNotEmpty() }?.let { EditedMediaItemSequence(it) }
    }

    /**
     * Ready for Reels' second step: the made video's loudness measured, then its sound set to
     * −14 LUFS (with the limiter again) and the picture copied as it is. [f] when it's already close.
     */
    private suspend fun readyForReels(f: File): File {
        val lufs = withContext(Dispatchers.IO) { Loudness.measure(context, Uri.fromFile(f)) } ?: return f
        val gain = LoudnessMeter.gainFor(lufs)
        if (kotlin.math.abs(gain) < 0.5) return f
        val tmp = File(f.parentFile, f.nameWithoutExtension + "-level.mp4")
        tmp.delete()
        val item = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(f))).setEffects(Effects(listOf(MasterProcessor(gain)), emptyList())).build()
        val ok = withContext(TransformerThread.dispatcher) {
            suspendCancellableCoroutine { cont ->
                val t = Transformer.Builder(context)
                    .setLooper(TransformerThread.looper)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setMuxerFactory(InAppMuxer.Factory.Builder().build())
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) { if (cont.isActive) cont.resume(true) }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            Log.w(TAG, "Ready for Reels level failed", exportException)
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    .build()
                t.start(item, tmp.path)
                cont.invokeOnCancellation { TransformerThread.cancel { t.cancel(); tmp.delete() } }
            }
        }
        // If the level step fails, the video stays as made (limited, just not levelled).
        if (!ok || !tmp.isFile || tmp.length() == 0L) { tmp.delete(); return f }
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
        return f
    }

    /** The export's own size and frame rate on the finished picture. */
    private fun outputEffects(o: OutputSpec): List<Effect> = listOfNotNull(
        if (o.width != 1080 || o.height != 1920) Presentation.createForWidthAndHeight(o.width, o.height, Presentation.LAYOUT_SCALE_TO_FIT) else null,
        if (o.fps <= 30) androidx.media3.effect.FrameDropEffect.createDefaultFrameDropEffect(o.fps.toFloat()) else null,
    )

    private fun uriOf(input: RenderInput, b: Bit): Uri? = input.files[b.momentId] ?: b.source?.let(Uri::parse)

    /** A layer's own video track: clear until it starts, the clip, then clear to the end. */
    private fun layerSequence(input: RenderInput, art: StudioArt, l: LayerItem): EditedMediaItemSequence {
        val (w, h) = layerSize(l, art.w)
        val fx: List<Effect> = listOf(Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)) + grade(input.plan.vibe) + filterEffects(input.options) + listOfNotNull(l.adjust?.takeUnless { it.plain }?.let { a -> AdjustEffect { a } }) + MaskEffect(l.shape, l.border, art.w / 540f)
        val uri = uriOf(input, l.bit) ?: error("Layer clip missing")
        val items = ArrayList<EditedMediaItem>()
        if (l.startMs > 0) items += filler(l.startMs, fx)
        items += EditedMediaItem.Builder(clipped(uri, l.inMs, l.inMs + l.durMs)).setRemoveAudio(true).setEffects(Effects(emptyList(), fx)).build()
        val after = input.plan.totalMs - l.endMs
        if (after > 0) items += filler(after, fx)
        return EditedMediaItemSequence(items)
    }

    private fun filler(ms: Long, fx: List<Effect>): EditedMediaItem =
        EditedMediaItem.Builder(MediaItem.Builder().setUri(Uri.fromFile(Fillers.picture(context))).setMimeType(MimeTypes.IMAGE_PNG).setImageDurationMs(ms).build())
            .setFrameRate(30)
            .setEffects(Effects(emptyList(), fx))
            .build()


    /**
     * The preview player needs every piece's full length up front (making the video doesn't):
     * read from each file, or an image's own time.
     */
    private fun withDurations(seq: EditedMediaItemSequence): EditedMediaItemSequence {
        val items = seq.editedMediaItems.map { e ->
            if (e.durationUs != androidx.media3.common.C.TIME_UNSET) return@map e
            val m = e.mediaItem
            val us = m.localConfiguration?.imageDurationMs?.takeIf { it != androidx.media3.common.C.TIME_UNSET }?.let { it * 1000 }
                ?: m.localConfiguration?.uri?.let { u -> lengthMs(u) * 1000 }?.takeIf { it > 0 }
                ?: return@map e
            e.buildUpon().setDurationUs(us).build()
        }
        return EditedMediaItemSequence(items, seq.isLooping)
    }

    private fun lengthMs(u: Uri): Long = LENGTHS.getOrPut(u.toString()) {
        runCatching {
            val r = android.media.MediaMetadataRetriever()
            try {
                if (u.scheme == "file") r.setDataSource(u.path) else r.setDataSource(context, u)
                r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally {
                r.release()
            }
        }.getOrDefault(0L)
    }

    private fun clipped(uri: Uri, fromMs: Long, toMs: Long): MediaItem = MediaItem.Builder().setUri(uri)
        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(fromMs).setEndPositionMs(toMs).build())
        .build()

    /** A sound on its own track: silence until [startMs], then [durMs] of [uri] from [inMs], at [level] (ms from its start). */
    private fun audioSequence(
        startMs: Long, uri: Uri, inMs: Long, durMs: Long, clean: Boolean,
        extra: List<androidx.media3.common.audio.AudioProcessor> = emptyList(),
        level: (Long) -> Float,
    ): EditedMediaItemSequence {
        val items = ArrayList<EditedMediaItem>()
        if (startMs > 0) items += EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(Fillers.silence(context, startMs)))).build()
        val procs = extra + listOfNotNull<androidx.media3.common.audio.AudioProcessor>(HighPassProcessor().takeIf { clean }, GainProcessor { us -> level(us / 1000) })
        items += EditedMediaItem.Builder(clipped(uri, inMs, inMs + durMs)).setRemoveVideo(true).setEffects(Effects(procs, emptyList())).build()
        return EditedMediaItemSequence(items)
    }

    /** One segment: which clip and part of it, how it's moved and graded, and what's drawn on it. */
    private fun item(input: RenderInput, art: StudioArt, i: Int, seg: Segment, sound: Boolean): EditedMediaItem {
        val plan = input.plan
        val o = input.options
        val segs = plan.segments
        val firstClip = plan.clips.first()
        val lastClip = plan.clips.last()
        val (clip, from) = when (seg) {
            is ClipSegment -> seg to seg.inMs
            // The title plays over the moments just before the first clip (or its start), muted.
            is TitleSegment -> firstClip to if (firstClip.inMs >= seg.durMs) firstClip.inMs - seg.durMs else firstClip.inMs
            is StatsSegment -> lastClip to 0L
        }
        val cs = (seg as? ClipSegment)?.takeIf { !it.tail }
        // How much of the clip plays (more than the segment when sped up), and how long it shows.
        val srcLen = when {
            cs?.still != null -> 0L
            cs != null -> cs.sourceMs.coerceAtMost(clip.bit.clipDurationMs - from).coerceAtLeast(300)
            else -> seg.durMs.coerceAtMost(clip.bit.clipDurationMs - from).coerceAtLeast(500)
        }
        val dur = when {
            cs?.still != null -> cs.durMs
            cs != null -> Speed.outMs(srcLen, cs.speed, cs.steps)
            else -> srcLen
        }
        val uri = StudioCams.uriFor(input.files, clip) ?: error("Clip file missing")
        val media = when {
            // A freeze frame: the picture held.
            cs?.still != null -> MediaItem.Builder().setUri(Uri.fromFile(File(cs.still))).setMimeType(MimeTypes.IMAGE_JPEG).setImageDurationMs(dur).build()
            // Backwards: the reversed copy made when Reverse was tapped.
            cs?.reverse != null && File(cs.reverse).isFile -> clipped(Uri.fromFile(File(cs.reverse)), 0, srcLen)
            else -> clipped(uri, from, from + srcLen)
        }
        val sped = cs != null && cs.still == null && cs.sped

        val segStart = plan.startOf(i)
        val clock = ItemClock(segStart, from, dur, preview)
        // Voice-over captions that fall in this segment, timed from its start.
        val voLines = ReelOverlay.voiceLines(input, plan, i, dur)
        val beatMs = o.bpm?.takeIf { it in 50..200 }?.let { 60_000L / it }
        val frameAt = { localMs: Long -> Cuts.frameAt(plan, i, localMs, dur, beatMs) }
        val clipStart = clip.bit.atMillis - clip.bit.inMs
        val cut = cs?.cutout
        val cutTrack = if (cut != null && CutoutMasks.shows(cs)) masks[i] else null
        // The cutout plays only over its part of the clip (file time), tested frame by frame.
        val cutOn = { localMs: Long -> cutTrack != null && Cutouts.activeAt(cs!!, from + localMs * srcLen / dur.coerceAtLeast(1)) }
        // The clip's own time runs at its speed; a freeze holds its moment.
        val liveAt = { localMs: Long ->
            (seg as? ClipSegment)?.let { cseg -> ReelOverlay.liveAt(input, cseg, clipStart + from + if (cs?.still != null) 0 else localMs * srcLen / dur.coerceAtLeast(1)) }
                ?: ReelOverlay.Live(-1, "", null)
        }
        val overlay = SegmentOverlay(overlayBitmap(art.w, art.h), clock) { c, localMs ->
            val live = liveAt(localMs)
            // Layers drawn frame by frame (the slower way) go under the text.
            ReelOverlay.draw(c, art, plan, i, localMs, dur, input, live, voLines, ReelOverlay.Layers { lc, global, row -> drawer?.draw(lc, global, row) }, skipBehind = cutOn(localMs))
        }
        val video = ArrayList<Effect>()
        // Speed first, so everything after sees the Reel's own time.
        if (sped) video += SpeedChangeEffect(RampSpeed(cs!!.speed, cs.steps, srcLen * 1000))
        if (cs != null && (cs.rotation != 0 || cs.flip)) {
            video += ScaleAndRotateTransformation.Builder().setRotationDegrees((360 - cs.rotation).toFloat()).setScale(if (cs.flip) -1f else 1f, 1f).build()
        }
        video += Presentation.createForWidthAndHeight(art.w, art.h, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
        // Cutout: the rider's mask rides along in the picture (see CutoutMaskEffect).
        if (cut != null && cutTrack != null) {
            video += CutoutMaskEffect { us ->
                val local = clock.localMs(us)
                if (!cutOn(local)) null else CutoutMasks.frame(cut, cutTrack, from + local * srcLen / dur.coerceAtLeast(1), art.w, art.h, cs!!.rotation, cs.flip)
            }
        }
        if (seg is ClipSegment) {
            video += MatrixTransformation { us ->
                val local = clock.localMs(us)
                art.cameraMatrix(reframed(art, art.camera(frameAt(local)), cs, local))
            }
            // The crop frame: dark outside it.
            cs?.box?.let { b -> video += FrameMaskEffect(b) }
            // Split, Blur and Luma fade work on the picture, after the camera (so they stay put on screen).
            if (PictureCuts.touches(frameAt(0))) video += CutPictureEffect { us -> PictureCuts.at(frameAt(clock.localMs(us))) }
        } else if (seg is TitleSegment && Cards.back(o) == TitleBack.RIDE) {
            video += MatrixTransformation { us -> Matrix().apply { val k = 1.12f - 0.05f * clock.localMs(us) / dur; setScale(k, k) } }
        }
        if (cs == null || cs.color.look) video += grade(plan.vibe)
        if (cs != null && !cs.color.plain) video += colour(cs.color)
        // The rider's filter: on the video, under every graphic.
        video += filterEffects(o)
        // Adjust: the clip's own and the adjustment blocks over this stretch, frame by frame.
        if (Adjusts.touches(plan, i, segStart, dur)) video += AdjustEffect { us -> Adjusts.at(plan, i, segStart + clock.localMs(us)) }
        // Cutout: the background changed, the "behind" text drawn there, the rider on top.
        if (cut != null && cutTrack != null) {
            val behind = ReelOverlay.anyBehind(plan, o, segStart, segStart + dur)
            video += CutoutLookEffect(cut, if (behind) { c: Canvas, us: Long ->
                val local = clock.localMs(us)
                if (cutOn(local)) ReelOverlay.drawBehind(c, art, plan, segStart + local, input, liveAt(local), ReelOverlay.Layers { lc, global, row -> drawer?.draw(lc, global, row) })
            } else null)
        }
        video += OverlayEffect(listOf(overlay))

        // A still or a reversed copy has no sound of its own (silence fills in).
        val silent = cs?.still != null || (cs?.reverse != null && File(cs.reverse).isFile)
        if (!sound || silent) {
            return EditedMediaItem.Builder(media).setRemoveAudio(true).apply { if (cs?.still != null) setFrameRate(30) }.setEffects(Effects(emptyList(), video)).build()
        }
        val procs = audioProcs(input, i, seg, from, srcLen, dur)
        return EditedMediaItem.Builder(media).setEffects(Effects(procs, video)).build()
    }

    /** A segment's sound chain: Audio FX, speed, clean-up, then its level (volume, lines, fades, dips). */
    private fun audioProcs(input: RenderInput, i: Int, seg: Segment, from: Long, srcLen: Long, dur: Long): List<androidx.media3.common.audio.AudioProcessor> {
        val plan = input.plan
        val cs = (seg as? ClipSegment)?.takeIf { !it.tail }
        val sped = cs != null && cs.still == null && cs.sped
        val segStart = plan.startOf(i)
        // Talking clips at full volume, riding noise softer, the title and stats silent; short fades at the
        // cuts; the clip dips under the voice-over.
        val level = when (seg) {
            is ClipSegment -> (if (seg.lines.isNotEmpty()) 1f else 0.55f) * seg.volume
            else -> 0f
        }
        val underVoice = GainProcessor.ducking(voiceRanges(input).map { (it.first - segStart)..(it.last - segStart) }, 0.3f)
        val g = plan.mix.gain(TrackKind.CLIPS)
        // The clip's own volume line, if the rider drew one.
        val curve = (seg as? ClipSegment)?.curve.orEmpty()
        val fin = (seg as? ClipSegment)?.fadeInMs ?: 0L
        val fout = (seg as? ClipSegment)?.fadeOutMs ?: 0L
        val total = plan.totalMs
        val audio = GainProcessor { us -> level * g * VolumeCurve.at(curve, us / 1000) * SoundLines.edge(us / 1000, dur, fin, fout) * fade(us / 1000, dur, 60) * underVoice(us) * SoundLines.level(plan.sound, TrackKind.CLIPS, segStart + us / 1000, total) }
        // Sped up or slowed: the sound at the same speed. The voice clean-up on talking clips.
        return listOfNotNull(
            // Audio FX first, on the file's own time.
            cs?.let { ReelClean.forClip(plan, it) }?.takeIf { it.active }?.let { FxProcessor(it, prepared["clip:$i"], from) },
            if (sped) SpeedChangingAudioProcessor(RampSpeed(cs!!.speed, cs.steps, srcLen * 1000)) else null,
            audio,
        )
    }

    /** The style's camera with the rider's zoom and pan on top. */
    private fun reframed(art: StudioArt, cam: Cam, cs: ClipSegment?, localMs: Long): Cam {
        if (cs == null || cs.frame.isEmpty()) return cam
        val f = ClipTools.frameAt(cs, localMs)
        val free = ClipTools.free(cs)
        val room = ClipTools.room(f.zoom, free)
        val k = if (free) maxOf(cam.k, art.fill(cam)) * f.zoom else cam.k * f.zoom
        return cam.copy(k = k, x = cam.x - f.x * art.w * room, y = cam.y - f.y * art.h * room, free = free)
    }

    /** A clip's own colour: exposure, contrast, saturation, warmth. */
    private fun colour(c: ClipColor): List<Effect> = effects(Looks.clip(c))

    /**
     * The speed over a clip's part ([lengthUs] long): constant, or in a ramp's steps. Times are
     * from the first frame or sample it sees.
     */
    private class RampSpeed(private val speed: Float, private val steps: List<Pair<Float, Float>>, private val lengthUs: Long) : androidx.media3.common.audio.SpeedProvider {
        @Volatile private var base: Long? = null

        private fun origin(timeUs: Long): Long = base ?: synchronized(this) { base ?: timeUs.also { base = it } }

        override fun getSpeed(timeUs: Long): Float {
            val b = origin(timeUs)
            val f = ((timeUs - b).toFloat() / lengthUs.coerceAtLeast(1)).coerceIn(0f, 1f)
            return Speed.at(speed, steps, f)
        }

        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
            val b = origin(timeUs)
            return steps.dropLast(1).map { b + (it.first * lengthUs).toLong() }.firstOrNull { it > timeUs } ?: androidx.media3.common.C.TIME_UNSET
        }
    }

    /** Where the voice-over talks, in Reel ms. */
    private fun voiceRanges(input: RenderInput): List<LongRange> = input.voiceLines.map { (it.startMs - 150)..(it.endMs + 250) }

    /** Each vibe's colour look. */
    private fun grade(v: Vibe): List<Effect> = effects(Looks.grade(v))

    /** A colour step ([Looks.Spec]) as Media3 effects, in order: brightness, contrast, saturation and lightness, gains, lift. */
    private fun effects(sp: Looks.Spec): List<Effect> = listOfNotNull(
        if (sp.bright != 0f) Brightness(sp.bright) else null,
        if (sp.contrast != 0f) Contrast(sp.contrast) else null,
        if (sp.sat != 0f || sp.light != 0f) HslAdjustment.Builder().adjustSaturation(sp.sat).adjustLightness(sp.light).build() else null,
        if (sp.r != 1f || sp.b != 1f) RgbAdjustment.Builder().setRedScale(sp.r).setBlueScale(sp.b).build() else null,
        if (sp.lift != 0f) LiftBlacks(sp.lift) else null,
    )

    /** The rider's filter as effects (none when off). */
    private fun filterEffects(o: StudioOptions): List<Effect> {
        if (o.filter == RideFilter.NONE || o.filterAmount <= 0f) return emptyList()
        // Red only needs to see the colours first: one shader does it all.
        if (RideFilters.keepsRed(o.filter)) return listOf(KeepRedEffect(o.filterAmount, RideFilters.grade(o.filter).contrast))
        val m = RideFilters.media3(o.filter, o.filterAmount)
        return listOf(androidx.media3.effect.RgbMatrix { _, _ -> m })
    }

    /** Faded blacks (Film): every channel lifted by [lift] (the matrix's last column is an offset). */
    private class LiftBlacks(lift: Float) : androidx.media3.effect.RgbMatrix {
        private val m = floatArrayOf(1 - lift, 0f, 0f, 0f, 0f, 1 - lift, 0f, 0f, 0f, 0f, 1 - lift, 0f, lift, lift, lift, 1f)
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = m
    }

    /** Ms since the item's first frame (frames may be stamped from the clip start or the composition). */
    /**
     * Ms into a segment from a frame's timestamp. Frames can be stamped from the composition's
     * start, the item's start, or the clip's own time; in a made video the first frame shows
     * which (it's the segment's first), and that's remembered for the preview, which can start
     * anywhere.
     */
    private inner class ItemClock(private val segStartMs: Long, private val fromMs: Long, private val durMs: Long, private val preview: Boolean) {
        @Volatile private var mode = -1
        @Volatile private var firstUs: Long? = null

        fun localMs(us: Long): Long {
            val t = us / 1000
            val cand = longArrayOf(t - segStartMs, t, t - fromMs)
            if (!preview) {
                // Exporting: the first frame is the segment's first.
                val first = firstUs ?: synchronized(this) { firstUs ?: us.also { f -> firstUs = f; learn(cand) } }
                return ((us - first) / 1000).coerceIn(0, durMs)
            }
            return cand[previewMode(cand)].coerceIn(0, durMs)
        }

        /** Which of [cand] the preview's frame times are (learnt once). */
        private fun previewMode(cand: LongArray): Int {
            if (mode < 0) mode = frameTimeMode(context).takeIf { it >= 0 } ?: (cand.indices.firstOrNull { cand[it] in 0..durMs } ?: 0)
            return mode
        }

        private fun learn(cand: LongArray) {
            cand.indices.firstOrNull { kotlin.math.abs(cand[it]) <= 80 }?.let { setFrameTimeMode(context, it) }
        }
    }

    /** A transparent frame-sized bitmap, redrawn for every frame. */
    /**
     * One overlay picture shared by every segment: segments play one after another, so they never
     * draw at the same time (a 5-minute video has dozens of segments; one 1080×1920 picture each
     * would run out of memory).
     */
    private var shared: Bitmap? = null

    /** Each cut-out segment's rider masks, made before the video. */
    private var masks: Map<Int, MaskTrack> = emptyMap()

    /** Audio FX's prepared copies ("clip:<segment>", "audio:<id>", "voice"), made before the video. */
    private var prepared: Map<String, PreparedSound.Data> = emptyMap()

    /** One sound that Audio FX needs worked out first: [uri]'s [fromMs]..[toMs]. */
    private class FxSource(val key: String, val uri: Uri, val fromMs: Long, val toMs: Long, val fx: SoundFx)

    private fun fxSources(input: RenderInput): List<FxSource> {
        val plan = input.plan
        val out = ArrayList<FxSource>()
        plan.segments.forEachIndexed { i, seg ->
            val cs = (seg as? ClipSegment)?.takeIf { !it.tail && it.still == null && it.reverse == null } ?: return@forEachIndexed
            val fx = ReelClean.forClip(plan, cs)?.takeIf { it.prepared } ?: return@forEachIndexed
            val uri = uriOf(input, cs.bit) ?: return@forEachIndexed
            val (a, b) = PreparedSound.range(cs.inMs, cs.inMs + cs.sourceMs)
            out += FxSource("clip:$i", uri, a, b, fx)
        }
        plan.audio.forEach { au ->
            val fx = ReelClean.forAudio(plan, au)?.takeIf { it.prepared } ?: return@forEach
            val uri = au.file?.let(Uri::parse) ?: uriOf(input, au.bit) ?: return@forEach
            val (a, b) = PreparedSound.range(au.inMs, au.inMs + au.durMs)
            out += FxSource("audio:${au.id}", uri, a, b, fx)
        }
        val vfx = ReelClean.forVoiceOver(plan)?.takeIf { it.prepared }
        if (vfx != null && input.voice != null) out += FxSource("voice", Uri.fromFile(input.voice), 0, PreparedSound.range(0, plan.totalMs).second, vfx)
        return out
    }

    /** Audio FX's prepared copies: worked out where missing ([make]), else only what's in the cache. */
    private fun preparedFor(input: RenderInput, make: Boolean, progress: (Float) -> Unit = {}): Map<String, PreparedSound.Data> {
        val all = fxSources(input)
        return all.mapIndexedNotNull { k, s ->
            val d = if (make) PreparedSound.make(context, s.uri, s.fromMs, s.toMs, s.fx) { p -> progress((k + p) / all.size) }
            else PreparedSound.cached(context, s.uri, s.fromMs, s.toMs, s.fx)
            d?.let { s.key to it }
        }.toMap()
    }

    /** True when every prepared copy [input] needs is in the cache already. */
    fun fxReady(input: RenderInput): Boolean = fxSources(input).all { s -> PreparedSound.cached(context, s.uri, s.fromMs, s.toMs, s.fx)?.covers(s.fx) == true }

    /** Works out every prepared copy [input] needs ([progress] 0..1); the editor runs it as the rider turns rows on. */
    suspend fun prepareFx(input: RenderInput, progress: (Float) -> Unit = {}) = withContext(Dispatchers.Default) { preparedFor(input, make = true, progress).size }

    private fun overlayBitmap(w: Int, h: Int): Bitmap =
        shared?.takeIf { it.width == w && it.height == h && !it.isRecycled } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { shared = it }

    private class SegmentOverlay(private val bitmap: Bitmap, private val clock: ItemClock, private val draw: (Canvas, Long) -> Unit) : BitmapOverlay() {
        private val canvas = Canvas(bitmap)

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            draw(canvas, clock.localMs(presentationTimeUs))
            return bitmap
        }
    }

    private companion object {
        /** Each file's length (ms), read once per file for the preview. */
        val LENGTHS = java.util.concurrent.ConcurrentHashMap<String, Long>()

        const val TAG = "Studio"
        const val MUSIC_LEVEL = 0.7f

        /** How frames are stamped (0 composition, 1 item, 2 clip time), learnt from a made video; -1 = not yet. */
        fun frameTimeMode(context: Context): Int = context.getSharedPreferences("studio", Context.MODE_PRIVATE).getInt("frame_time_mode", -1)

        fun setFrameTimeMode(context: Context, m: Int) {
            context.getSharedPreferences("studio", Context.MODE_PRIVATE).edit().putInt("frame_time_mode", m).apply()
        }

        /** 0 → 1 over [ms] at the start and 1 → 0 before [total]. */
        fun fade(t: Long, total: Long, ms: Long = 600): Float =
            minOf(1f, t.toFloat() / ms, (total - t).toFloat() / ms).coerceIn(0f, 1f)
    }
}
