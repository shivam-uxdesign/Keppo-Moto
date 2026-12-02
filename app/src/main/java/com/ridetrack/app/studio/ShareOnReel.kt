package com.ridetrack.app.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.ridetrack.app.share.MomentField
import com.ridetrack.app.share.MomentLayout
import com.ridetrack.app.share.MomentOverlay
import com.ridetrack.app.share.MomentShareRenderer
import com.ridetrack.app.share.ShareCardData
import com.ridetrack.app.share.ShareCardRenderer
import com.ridetrack.app.share.ShareStyle
import com.ridetrack.app.share.drawFrameGraphic

/**
 * The Share page's designs on a Reel, drawn by the Share page's own renderers so they look the
 * same: the live design (numbers at each frame) and the ride cards (made once per design, kept).
 */
class ShareOnReel(context: Context) {
    private val moments = MomentShareRenderer(context.applicationContext)
    private val cards = ShareCardRenderer(context.applicationContext)
    private var data: ShareCardData? = null
    private val made = HashMap<ShareStyle, Bitmap>()

    /** The live design over a [w]×[h] frame. */
    fun live(c: Canvas, w: Int, h: Int, o: MomentOverlay, on: Set<MomentField>, layout: MomentLayout) = moments.draw(c, w, h, o, on, layout)

    /** Ride card [style] for [d] (1080×1920), made the first time it's asked for. */
    @Synchronized
    fun card(d: ShareCardData, style: ShareStyle): Bitmap {
        if (d != data) { made.clear(); data = d }
        return made.getOrPut(style) { cards.render(d, style) }
    }

    /**
     * Ride card [st] over a [w]×[h] frame, [localMs] into its time: faded in and out, moved,
     * sized and turned as the rider placed it (centred and full size by default).
     */
    fun drawCard(c: Canvas, w: Int, h: Int, st: StickerItem, d: ShareCardData, localMs: Long) {
        val bmp = card(d, styleOf(st))
        val dur = (st.endMs - st.startMs).coerceAtLeast(1)
        val a = (minOf(localMs, dur - localMs) / FADE_MS).coerceIn(0f, 1f)
        if (a <= 0f) return
        val saved = if (a < 1f) c.saveLayerAlpha(null, (a * 255).toInt()) else c.save()
        c.translate((st.x - 0.5f) * w, (st.y - 0.5f) * h)
        c.rotate(st.rotation, w / 2f, h / 2f)
        c.scale(st.size, st.size, w / 2f, h / 2f)
        drawFrameGraphic(c, w, h, bmp)
        c.restoreToCount(saved)
    }

    companion object {
        private const val FADE_MS = 250f

        fun styleOf(st: StickerItem): ShareStyle = ShareStyle.entries.firstOrNull { it.name == st.text } ?: ShareStyle.SOLID
    }
}
