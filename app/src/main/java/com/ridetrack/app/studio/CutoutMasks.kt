package com.ridetrack.app.studio

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Finding the rider on a clip (Auto): ML Kit's person finder (on the phone, no network) on a
 * picture every [Cutouts.STEP_MS], kept as a small mask file in the cache, and read back for the
 * preview and the made video. Custom boxes are followed here too ([follow]).
 */
object CutoutMasks {
    private const val TAG = "Cutout"
    private const val VERSION = 1
    private val memory = object : LinkedHashMap<String, MaskTrack>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MaskTrack>?) = size > 6
    }

    /** The stretch of the clip a segment plays (what its masks cover). */
    fun range(cs: ClipSegment): Pair<Long, Long> = cs.inMs to cs.inMs + cs.sourceMs

    /** Masks can be made for this segment: a clip playing forwards (not a freeze frame or reversed). */
    fun fits(cs: ClipSegment): Boolean = !cs.tail && cs.still == null && cs.reverse == null

    /** The clip's cutout plays: it has one, it isn't hidden, and the clip plays forwards. */
    fun shows(cs: ClipSegment): Boolean = cs.cutout?.hidden == false && fits(cs)

    /** The mask at [clipMs] of [cut] (Auto's, or the followed box's), placed on an [artW]×[artH] frame. */
    internal fun frame(cut: Cutout, track: MaskTrack, clipMs: Long, artW: Int, artH: Int, rotation: Int, flip: Boolean): MaskFrame? {
        val auto = track.at(clipMs) ?: return null
        val bytes = when (cut.mode) {
            CutoutMode.AUTO -> auto
            CutoutMode.CUSTOM -> {
                val b = Cutouts.boxAt(cut.track, clipMs) ?: cut.box ?: return MaskFrame(track.w, track.h, auto, Cutouts.sourceMap(track.w, track.h, artW, artH, rotation, flip))
                val oval = Cutouts.oval(b, track.w, track.h)
                if (cut.edges) Cutouts.times(auto, oval) else oval
            }
        }
        return MaskFrame(track.w, track.h, bytes, Cutouts.sourceMap(track.w, track.h, artW, artH, rotation, flip))
    }

    private fun key(uri: Uri, fromMs: Long, toMs: Long): String =
        MessageDigest.getInstance("SHA-1").digest("$uri|$fromMs|$toMs|$VERSION".toByteArray()).joinToString("") { "%02x".format(it) }.take(24)

    private fun file(context: Context, k: String) = File(File(context.cacheDir, "cutout").apply { mkdirs() }, "$k.mask")

    /** The masks for [uri] from [fromMs] to [toMs] of the clip, if they've been made. */
    fun cached(context: Context, uri: Uri, fromMs: Long, toMs: Long): MaskTrack? {
        val k = key(uri, fromMs, toMs)
        synchronized(memory) { memory[k] }?.let { return it }
        val f = file(context, k)
        if (!f.isFile) return null
        return runCatching { read(f) }.onFailure { f.delete() }.getOrNull()?.also { synchronized(memory) { memory[k] = it } }
    }

    /**
     * The masks for [uri] from [fromMs] to [toMs], made now if needed (slow: about a second for
     * every few seconds of clip). [progress] 0..1. Null if the clip couldn't be read.
     */
    fun make(context: Context, uri: Uri, fromMs: Long, toMs: Long, progress: (Float) -> Unit = {}): MaskTrack? {
        cached(context, uri, fromMs, toMs)?.let { return it }
        val segmenter = Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.STREAM_MODE).build())
        val frames = ArrayList<ByteArray>()
        var w = 0
        var h = 0
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val n = ((toMs - fromMs) / Cutouts.STEP_MS + 1).toInt().coerceIn(1, 1200)
            for (k in 0 until n) {
                val bmp = grab(r, (fromMs + k * Cutouts.STEP_MS) * 1000)
                if (bmp == null) {
                    // A frame that wouldn't come: the one before stands in.
                    frames.lastOrNull()?.let { frames += it }
                    continue
                }
                val mask = Tasks.await(segmenter.process(InputImage.fromBitmap(bmp, 0)))
                val mw = mask.width
                val mh = mask.height
                val buf = mask.buffer.order(ByteOrder.nativeOrder()).asFloatBuffer()
                if (w == 0) { w = Cutouts.MASK_W; h = (Cutouts.MASK_W * mh / mw.toFloat()).toInt().coerceAtLeast(1) }
                val out = ByteArray(w * h)
                for (y in 0 until h) for (x in 0 until w) {
                    val v = buf.get((y * mh / h) * mw + (x * mw / w))
                    out[y * w + x] = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
                }
                frames += out
                bmp.recycle()
                progress((k + 1f) / n)
            }
        } catch (e: Exception) {
            Log.w(TAG, "masks failed", e)
            return null
        } finally {
            runCatching { r.release() }
            segmenter.close()
        }
        if (frames.isEmpty() || w == 0) return null
        val track = MaskTrack(w, h, fromMs, Cutouts.STEP_MS, frames)
        val k = key(uri, fromMs, toMs)
        runCatching { write(file(context, k), track) }
        synchronized(memory) { memory[k] = track }
        return track
    }

    /**
     * [box] (drawn at [atMs] of the clip) followed from [fromMs] to [toMs]: one box every
     * [Cutouts.STEP_MS]. Empty if the clip couldn't be read.
     */
    fun follow(context: Context, uri: Uri, fromMs: Long, toMs: Long, box: CutBox, progress: (Float) -> Unit = {}): List<CutBox> {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            val n = ((toMs - fromMs) / Cutouts.STEP_MS + 1).toInt().coerceIn(1, 1200)
            val greys = ArrayList<Cutouts.Grey>()
            for (k in 0 until n) {
                val bmp = grab(r, (fromMs + k * Cutouts.STEP_MS) * 1000, 96)
                greys += bmp?.let { grey(it).also { _ -> it.recycle() } } ?: greys.lastOrNull() ?: Cutouts.Grey(1, 1, IntArray(1))
                progress((k + 1f) / n * 0.9f)
            }
            val start = ((box.atMs - fromMs) / Cutouts.STEP_MS).toInt()
            Cutouts.follow(greys, start, box, fromMs, Cutouts.STEP_MS).also { progress(1f) }
        } catch (e: Exception) {
            Log.w(TAG, "follow failed", e)
            emptyList()
        } finally {
            runCatching { r.release() }
        }
    }

    /** The picture at [us] of the clip, upright, [width] wide. */
    fun grab(r: MediaMetadataRetriever, us: Long, width: Int = 256): Bitmap? = runCatching {
        val vw = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
        val vh = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
        val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val (uw, uh) = if (rot % 180 != 0) vh to vw else vw to vh
        val h = (width * uh / uw.toFloat()).toInt().coerceAtLeast(1)
        val frame = if (android.os.Build.VERSION.SDK_INT >= 27) {
            r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, width, h)
        } else {
            r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)?.let { full -> Bitmap.createScaledBitmap(full, width, h, true).also { if (it !== full) full.recycle() } }
        }
        frame?.let { b ->
            if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false).also { b.recycle() }
        }
    }.getOrNull()

    /** One picture of the clip at [ms], for drawing a Custom box on. */
    fun still(context: Context, uri: Uri, ms: Long): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            grab(r, ms * 1000, 480)
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    private fun grey(b: Bitmap): Cutouts.Grey {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        for (i in px.indices) {
            val c = px[i]
            px[i] = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
        }
        return Cutouts.Grey(b.width, b.height, px)
    }

    private fun write(f: File, t: MaskTrack) {
        val tmp = File(f.path + ".part")
        DataOutputStream(tmp.outputStream().buffered()).use { o ->
            o.writeInt(VERSION); o.writeInt(t.w); o.writeInt(t.h); o.writeLong(t.fromMs); o.writeLong(t.stepMs); o.writeInt(t.frames.size)
            t.frames.forEach { o.write(it) }
        }
        tmp.renameTo(f)
    }

    private fun read(f: File): MaskTrack = DataInputStream(f.inputStream().buffered()).use { i ->
        check(i.readInt() == VERSION)
        val w = i.readInt(); val h = i.readInt(); val from = i.readLong(); val step = i.readLong(); val n = i.readInt()
        MaskTrack(w, h, from, step, List(n) { ByteArray(w * h).also { i.readFully(it) } })
    }
}
