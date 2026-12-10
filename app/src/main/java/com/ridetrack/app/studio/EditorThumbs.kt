package com.ridetrack.app.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.net.Uri
import com.ridetrack.app.share.MomentField
import com.ridetrack.app.share.MomentLayout
import com.ridetrack.app.share.MomentOverlay
import com.ridetrack.app.share.ShareCardData

/**
 * Small pictures for the editor: what a timeline block is (the cut-out rider, a ride card, a
 * callout, the live design) and the cutout's background looks. Drawn by the same code as the video.
 */
internal object EditorThumbs {
    /** Longest side of a block's picture, in px. */
    private const val MAX = 160

    /** A clip's picture at [clipMs] and the rider's mask there (alpha 0..255, the mask's size). */
    class CutStill(val frame: Bitmap, val mask: Bitmap?)

    fun cutStill(context: Context, uri: Uri, clipMs: Long, track: MaskTrack?): CutStill? {
        val f = CutoutMasks.still(context, uri, clipMs) ?: return null
        val m = track?.at(clipMs)?.let { CutoutPreview.bitmap(track.w, track.h, it) }
        return CutStill(f, m)
    }

    /** Only the rider, cropped close (the whole picture while there's no mask yet). */
    fun rider(s: CutStill): Bitmap {
        val m = s.mask ?: return small(s.frame)
        val out = Bitmap.createBitmap(s.frame.width, s.frame.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(s.frame, 0f, 0f, null)
        c.drawBitmap(m, Rect(0, 0, m.width, m.height), Rect(0, 0, out.width, out.height), Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        return small(crop(out) ?: out)
    }

    /** The clip with background [bg] behind the rider ([colour] for a colour background). */
    fun look(s: CutStill, bg: CutoutBg, colour: Int): Bitmap {
        val w = s.frame.width
        val h = s.frame.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val pf = Paint(Paint.FILTER_BITMAP_FLAG)
        when (bg) {
            CutoutBg.KEEP -> c.drawBitmap(s.frame, 0f, 0f, null)
            CutoutBg.BLUR -> {
                val tiny = Bitmap.createScaledBitmap(s.frame, (w / 16).coerceAtLeast(1), (h / 16).coerceAtLeast(1), true)
                c.drawBitmap(tiny, null, Rect(0, 0, w, h), pf)
            }
            CutoutBg.DIM -> { c.drawBitmap(s.frame, 0f, 0f, null); c.drawColor(0x99000000.toInt()) }
            CutoutBg.MONO -> c.drawBitmap(s.frame, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) })
            CutoutBg.COLOUR -> c.drawColor(colour)
        }
        val m = s.mask
        if (bg != CutoutBg.KEEP && m != null) {
            val g = c.saveLayer(null, null)
            c.drawBitmap(s.frame, 0f, 0f, null)
            c.drawBitmap(m, Rect(0, 0, m.width, m.height), Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
            c.restoreToCount(g)
        }
        return out
    }

    /** A callout as it shows on the video, cropped close. */
    fun sticker(art: StudioArt, st: StickerItem, vibe: Vibe): Bitmap? = drawn(art.w, art.h) { c ->
        val dur = (st.endMs - st.startMs).coerceAtLeast(1)
        art.drawSticker(c, st, minOf(dur / 2, 1_200L), 42, 18, vibe)
    }

    /** A ride card as it shows on the video, cropped close. */
    fun card(art: StudioArt, st: StickerItem, d: ShareCardData): Bitmap? = drawn(art.w, art.h) { c ->
        val dur = (st.endMs - st.startMs).coerceAtLeast(1)
        art.share.drawCard(c, art.w, art.h, st, d, minOf(dur / 2, 1_200L))
    }

    /** The live design with these numbers, cropped close. */
    fun live(art: StudioArt, o: MomentOverlay, fields: Set<MomentField>, layout: MomentLayout): Bitmap? =
        drawn(art.w, art.h) { c -> art.share.live(c, art.w, art.h, o, fields, layout) }

    private inline fun drawn(w: Int, h: Int, block: (Canvas) -> Unit): Bitmap? = runCatching {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        block(Canvas(b))
        crop(b)?.let(::small)
    }.getOrNull()

    /** [b] cut down to what's drawn on it; null when nothing is. */
    fun crop(b: Bitmap): Bitmap? {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var l = w; var t = h; var r = -1; var btm = -1
        for (y in 0 until h step 2) for (x in 0 until w step 2) {
            if ((px[y * w + x] ushr 24) > 16) {
                if (x < l) l = x
                if (x > r) r = x
                if (y < t) t = y
                if (y > btm) btm = y
            }
        }
        if (r < 0) return null
        val pad = 4
        l = (l - pad).coerceAtLeast(0); t = (t - pad).coerceAtLeast(0)
        r = (r + pad).coerceAtMost(w - 1); btm = (btm + pad).coerceAtMost(h - 1)
        return Bitmap.createBitmap(b, l, t, r - l + 1, btm - t + 1)
    }

    fun small(b: Bitmap, max: Int = MAX): Bitmap {
        val k = max.toFloat() / maxOf(b.width, b.height)
        if (k >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
    }
}

/**
 * The Overlays card's pictures: each choice drawn over a frame of the rider's own clip, by the
 * same code as the video, at 540×960 and shrunk. One at a time (the art isn't shared safely).
 */
internal class OverlayPics(context: Context, accent: Int?) {
    private val art = StudioArt(context, w = 540, h = 960, accentOverride = accent)
    private val lock = Any()

    private fun pic(frame: Bitmap?, draw: (Canvas) -> Unit): Bitmap = synchronized(lock) {
        val b = Bitmap.createBitmap(art.w, art.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        if (frame != null) {
            val k = maxOf(art.w.toFloat() / frame.width, art.h.toFloat() / frame.height)
            val m = android.graphics.Matrix().apply { setScale(k, k); postTranslate((art.w - frame.width * k) / 2, (art.h - frame.height * k) / 2) }
            c.drawBitmap(frame, m, Paint(Paint.FILTER_BITMAP_FLAG))
        } else c.drawColor(0xFF2A2F36.toInt())
        runCatching { draw(c) }
        Bitmap.createScaledBitmap(b, 216, 384, true).also { if (it !== b) b.recycle() }
    }

    private fun at(vibe: Vibe, ms: Long, dur: Long) = FrameAt(vibe = vibe, localMs = ms, durMs = dur, hasPrev = false, hasNext = false)

    fun title(frame: Bitmap?, card: RideCard, set: CardSet, back: TitleBack, look: CardLook, endOn: Boolean): Bitmap =
        pic(if (back == TitleBack.RIDE) frame else null) { c -> art.drawTitle(c, at(look.vibe, 1_600, 4_000), Cards.title(card, set, endOn), back, look.vibe, set) }

    fun end(card: RideCard, set: CardSet, map: Boolean, watermark: Boolean, look: CardLook): Bitmap =
        pic(null) { c -> art.drawStats(c, at(look.vibe, 3_000, 4_000), Cards.end(card, set), map, watermark, look.vibe, set) }

    fun callout(frame: Bitmap?, kind: StickerKind, vibe: Vibe): Bitmap = pic(frame) { c ->
        val (x, y) = when (kind) { StickerKind.SPEED -> 0.22f to 0.74f; StickerKind.LEAN -> 0.64f to 0.74f; else -> 0.5f to 0.45f }
        art.drawSticker(c, StickerItem("pic", kind, 0, 2_500, x, y), 1_200, 42, 18, vibe)
    }

    fun speed(frame: Bitmap?, dash: Boolean, vibe: Vibe): Bitmap = pic(frame) { c ->
        art.drawClip(c, at(vibe, 1_500, 4_000), emptyList(), 42, "6:21 pm", false, null, CaptionLook(), 0f, if (dash) 0.6f else null, dash)
    }

    fun live(frame: Bitmap?, o: MomentOverlay, fields: Set<MomentField>, layout: MomentLayout): Bitmap =
        pic(frame) { c -> art.share.live(c, art.w, art.h, o, fields, layout) }
}
