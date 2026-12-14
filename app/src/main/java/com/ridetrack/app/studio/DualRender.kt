package com.ridetrack.app.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.VideoCompositorSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.ridetrack.app.moments.DualLayout
import com.ridetrack.app.moments.DualPair
import com.ridetrack.app.moments.Moment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * A moment filmed from both cameras, made into one upright 9:16 picture in its [DualLayout]:
 * `<clip>.dual.mp4` (the clip's own sound) or `<photo>.dual.jpg`. Made when first needed and
 * again after the layout changes. Studio, sharing and the Journal use it in place of the clip.
 */
@OptIn(UnstableApi::class)
object DualRender {
    const val OUT_W = 1080
    const val OUT_H = 1920

    private val lock = Mutex()

    private fun isClip(main: File) = main.extension.equals("mp4", true)

    /** The made picture beside a moment's [main] file. */
    fun output(main: File): File = File(main.parentFile, main.nameWithoutExtension + if (isClip(main)) ".dual.mp4" else ".dual.jpg")

    /**
     * The made picture for a Reel's own [layout] of [main] (a clip piece laid out in the editor):
     * `<clip>.dual-<tag>.mp4`; null = the moment's own layout, [output].
     */
    fun output(main: File, motion: List<CamsKey>?): File =
        if (motion == null) output(main) else File(main.parentFile, main.nameWithoutExtension + ".dual-" + tag(motion) + if (isClip(main)) ".mp4" else ".jpg")

    /** A short name for a layout (the same layout, the same name). */
    fun tag(layout: DualLayout): String = "%08x".format(DualLayout.encode(layout).hashCode())

    /** A short name for a layout over time: one layout from the start is named as the layout. */
    fun tag(motion: List<CamsKey>): String =
        if (motion.size == 1 && motion[0].atMs == 0L) tag(motion[0].layout)
        else "%08x".format(motion.joinToString("|") { "${it.atMs}:${it.ease.name}:" + DualLayout.encode(it.layout) }.hashCode())

    fun output(m: Moment): File = output(m.file)

    /** [main] was filmed from both cameras. */
    fun hasPair(main: File): Boolean = !main.nameWithoutExtension.endsWith(".dual") && DualPair.file(main, isClip(main)).isFile

    /** The made picture is newer than the moment's files and its layout. */
    fun isFresh(main: File, motion: List<CamsKey>? = null): Boolean {
        val out = output(main, motion)
        if (!out.isFile || out.length() == 0L) return false
        // A Reel's own layout is in its name; the moment's own is in its file.
        val layoutFile = DualLayout.file(main).takeIf { motion == null }
        return out.lastModified() >= maxOf(main.lastModified(), DualPair.file(main, isClip(main)).lastModified(), if (layoutFile?.isFile == true) layoutFile.lastModified() else 0L)
    }

    /** The made picture if it's up to date, else [main] itself (no waiting). */
    fun readyOr(main: File): File = if (hasPair(main) && isFresh(main)) output(main) else main

    /**
     * What to use for [m] wherever one picture is needed: the made one for a moment from both
     * cameras (made now if needed), else the moment's own file. A failure falls back to the
     * moment's own file.
     */
    suspend fun mediaFor(context: Context, m: Moment): File = mediaFor(context, m.file)

    suspend fun mediaFor(context: Context, main: File): File {
        if (!hasPair(main)) return main
        return runCatching { make(context, main) }.getOrNull() ?: main
    }

    /**
     * Makes (or reuses) the picture for [main] in [own] (a Reel's layout over time; null: the
     * moment's layout); null when it has no pair. A photo takes the first layout.
     */
    suspend fun make(context: Context, main: File, own: List<CamsKey>? = null): File? = lock.withLock {
        if (!hasPair(main)) return@withLock null
        if (isFresh(main, own)) return@withLock output(main, own)
        val layout = own?.first()?.layout ?: withContext(Dispatchers.IO) { DualLayout.read(main) }
        val out = output(main, own)
        when {
            !isClip(main) -> withContext(Dispatchers.IO) { photo(main, layout, out) }
            own != null && own.size > 1 -> moving(context, main, own, out)
            else -> video(context, main, layout, out)
        }
        out
    }

    /** The main file's camera: the other one from its pair's. */
    private fun mainCamera(main: File): String = if (DualPair.read(main, null)?.camera == "front") "back" else "front"

    private fun pairOf(main: File): File = DualPair.file(main, isClip(main))

    // ---- Video ------------------------------------------------------------------------------

    private suspend fun video(context: Context, main: File, layout: DualLayout, out: File) {
        val mainCam = mainCamera(main)
        val pair = pairOf(main)
        val info = withContext(Dispatchers.IO) { DualPair.read(main, if (mainCam == "back") "back" else null) } ?: error("no pair info")
        val mainLen = ClipMedia.lengthMs(main) ?: error("clip unreadable")
        val pairLen = ClipMedia.lengthMs(pair) ?: error("pair unreadable")
        val aspects = mapOf(
            mainCam to aspectOf(context, main),
            info.camera to aspectOf(context, pair),
        )
        val boxes = layout.boxes(OUT_W.toFloat(), OUT_H.toFloat())
        // The compositor draws the first sequence on top: the second box (bottom half, or the pop-up) first.
        val ordered = boxes.asReversed()
        val sequences = ordered.map { (camera, box) ->
            val bw = even(box.width * OUT_W)
            val bh = even(box.height * OUT_H)
            val (px, py) = layout.pan(camera)
            val c = DualLayout.coverCrop(aspects[camera] ?: (9f / 16f), bw.toFloat() / bh, px, py)
            val pop = layout.mode == DualLayout.Mode.POP && box.width < 1f
            val fx: List<Effect> = listOf(Crop(c[0], c[1], c[2], c[3]), Presentation.createForWidthAndHeight(bw, bh, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)) +
                listOfNotNull(MaskEffect(LayerShape.ROUNDED, true, OUT_W / 540f).takeIf { pop })
            if (camera == mainCam) {
                EditedMediaItemSequence(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(main))).setEffects(Effects(emptyList(), fx)).build())
            } else {
                // The pair in step with the clip: cut its start (it began earlier), or wait (it began later).
                val items = ArrayList<EditedMediaItem>()
                val wait = info.offsetMillis.coerceAtLeast(0)
                if (wait > 0) items += filler(context, wait, fx)
                val from = (-info.offsetMillis).coerceAtLeast(0).coerceAtMost(pairLen)
                val to = (from + mainLen - wait).coerceIn(from, pairLen)
                items += EditedMediaItem.Builder(
                    MediaItem.Builder().setUri(Uri.fromFile(pair))
                        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(from).setEndPositionMs(to).build())
                        .build(),
                ).setRemoveAudio(true).setEffects(Effects(emptyList(), fx)).build()
                // As long as the clip, so the finished video isn't cut short.
                val short = mainLen - wait - (to - from)
                if (short > 50) items += filler(context, short, fx)
                EditedMediaItemSequence(items)
            }
        }
        val composition = Composition.Builder(sequences)
            .setVideoCompositorSettings(Placer(ordered.map { it.second }))
            .build()
        val tmp = File(out.parentFile, out.nameWithoutExtension + ".making.mp4")
        export(context, composition, tmp)
        if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
    }

    /**
     * Layout points: each camera drawn where it is at each frame by [DualPlace] (whole frames,
     * laid straight on top of each other), the cameras moving from one layout to the next.
     */
    private suspend fun moving(context: Context, main: File, keys: List<CamsKey>, out: File) {
        val points = keys.map { it.atMs to it.layout }
        val mainCam = mainCamera(main)
        val pair = pairOf(main)
        val info = withContext(Dispatchers.IO) { DualPair.read(main, if (mainCam == "back") "back" else null) } ?: error("no pair info")
        val mainLen = ClipMedia.lengthMs(main) ?: error("clip unreadable")
        val pairLen = ClipMedia.lengthMs(pair) ?: error("pair unreadable")
        // On top: the camera that starts in front (the pop-up, or the lower half).
        val first = com.ridetrack.app.moments.DualMotion.at(points, points.first().first, OUT_W.toFloat(), OUT_H.toFloat())
        val topCam = first.parts.last().camera
        val sequences = listOf(topCam, if (topCam == mainCam) info.camera else mainCam).map { camera ->
            val fx: List<Effect> = listOf(DualPlace(camera, points, StudioCams.shape(keys), OUT_W, OUT_H, top = camera == topCam))
            if (camera == mainCam) {
                EditedMediaItemSequence(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(main))).setEffects(Effects(emptyList(), fx)).build())
            } else {
                val items = ArrayList<EditedMediaItem>()
                val wait = info.offsetMillis.coerceAtLeast(0)
                if (wait > 0) items += filler(context, wait, fx)
                val from = (-info.offsetMillis).coerceAtLeast(0).coerceAtMost(pairLen)
                val to = (from + mainLen - wait).coerceIn(from, pairLen)
                items += EditedMediaItem.Builder(
                    MediaItem.Builder().setUri(Uri.fromFile(pair))
                        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(from).setEndPositionMs(to).build())
                        .build(),
                ).setRemoveAudio(true).setEffects(Effects(emptyList(), fx)).build()
                val short = mainLen - wait - (to - from)
                if (short > 50) items += filler(context, short, fx)
                EditedMediaItemSequence(items)
            }
        }
        val composition = Composition.Builder(sequences)
            .setVideoCompositorSettings(Placer(List(2) { DualLayout.Box(0f, 0f, 1f, 1f) }))
            .build()
        val tmp = File(out.parentFile, out.nameWithoutExtension + ".making.mp4")
        export(context, composition, tmp)
        if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
    }

    /** Puts each sequence's frames in its box (sequence i ↔ [boxes][i]). */
    @UnstableApi
    private class Placer(private val boxes: List<DualLayout.Box>) : VideoCompositorSettings {
        override fun getOutputSize(inputSizes: List<Size>): Size = Size(OUT_W, OUT_H)

        override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
            val b = boxes.getOrNull(inputId) ?: return OverlaySettings.Builder().build()
            val cx = (b.left + b.width / 2f) * 2f - 1f
            val cy = 1f - (b.top + b.height / 2f) * 2f
            return OverlaySettings.Builder()
                .setBackgroundFrameAnchor(cx, cy)
                .setOverlayFrameAnchor(0f, 0f)
                .build()
        }
    }

    private fun filler(context: Context, ms: Long, fx: List<Effect>): EditedMediaItem =
        EditedMediaItem.Builder(MediaItem.Builder().setUri(Uri.fromFile(Fillers.picture(context))).setMimeType(MimeTypes.IMAGE_PNG).setImageDurationMs(ms).build())
            .setFrameRate(30)
            .setEffects(Effects(emptyList(), fx))
            .build()

    private fun aspectOf(context: Context, f: File): Float =
        ClipMedia.info(context, Uri.fromFile(f))?.let { (w, h, _) -> w.toFloat() / h } ?: (9f / 16f)

    private fun even(v: Float): Int = v.roundToInt().let { it - (it and 1) }.coerceAtLeast(2)

    private suspend fun export(context: Context, composition: Composition, out: File) = withContext(TransformerThread.dispatcher) {
        suspendCancellableCoroutine { cont ->
            val t = Transformer.Builder(context)
                .setLooper(TransformerThread.looper)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        out.delete()
                        if (cont.isActive) cont.resumeWith(Result.failure(exportException))
                    }
                })
                .build()
            t.start(composition, out.path)
            cont.invokeOnCancellation { TransformerThread.cancel { t.cancel(); out.delete() } }
        }
    }

    // ---- Photo ------------------------------------------------------------------------------

    private fun photo(main: File, layout: DualLayout, out: File) {
        val mainCam = mainCamera(main)
        val pics = mapOf(
            mainCam to (BitmapFactory.decodeFile(main.path) ?: error("photo unreadable")),
            (if (mainCam == "back") "front" else "back") to (BitmapFactory.decodeFile(pairOf(main).path) ?: error("pair photo unreadable")),
        )
        val canvasBmp = Bitmap.createBitmap(OUT_W, OUT_H, Bitmap.Config.ARGB_8888)
        val c = Canvas(canvasBmp)
        c.drawColor(android.graphics.Color.BLACK)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = android.graphics.Color.WHITE
            strokeWidth = Tok.BORDER * OUT_W / 540f
            alpha = (Tok.BORDER_A * 255).roundToInt()
        }
        layout.boxes(OUT_W.toFloat(), OUT_H.toFloat()).forEach { (camera, b) ->
            val bmp = pics[camera] ?: return@forEach
            val rect = RectF(b.left * OUT_W, b.top * OUT_H, b.right * OUT_W, b.bottom * OUT_H)
            val (px, py) = layout.pan(camera)
            val crop = DualLayout.coverCrop(bmp.width.toFloat() / bmp.height, rect.width() / rect.height(), px, py)
            // -1..1 (y up) to the bitmap's pixels.
            val src = Rect(
                ((crop[0] + 1f) / 2f * bmp.width).roundToInt(),
                ((1f - crop[3]) / 2f * bmp.height).roundToInt(),
                ((crop[1] + 1f) / 2f * bmp.width).roundToInt(),
                ((1f - crop[2]) / 2f * bmp.height).roundToInt(),
            )
            val pop = layout.mode == DualLayout.Mode.POP && b.width < 1f
            c.save()
            if (pop) {
                val r = Tok.R_MD * OUT_W / 540f
                c.clipPath(Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) })
            }
            c.drawBitmap(bmp, src, rect, paint)
            c.restore()
            if (pop) {
                val r = Tok.R_MD * OUT_W / 540f
                c.drawRoundRect(rect, r, r, frame)
            }
        }
        if (layout.mode == DualLayout.Mode.SPLIT) {
            val y = layout.divider * OUT_H
            c.drawRect(0f, y - 2f, OUT_W.toFloat(), y + 2f, Paint().apply { color = android.graphics.Color.BLACK })
        }
        val tmp = File(out.parentFile, out.nameWithoutExtension + ".making.jpg")
        tmp.outputStream().use { canvasBmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
        canvasBmp.recycle()
        pics.values.forEach { it.recycle() }
    }
}
