package com.ridetrack.app.moments

import org.json.JSONObject
import java.io.File

/**
 * How a moment filmed from both cameras is shown: half and half (one camera on top, the line
 * between them movable, each half reframed), or one camera full screen with the other in a
 * pop-up (a corner, three sizes). Saved per moment as `<clip>.layout.json`; used by the viewer,
 * Studio, sharing and the Journal. Pure.
 */
data class DualLayout(
    val mode: Mode = Mode.SPLIT,
    /** Split: the front camera on top (default: the back camera). Pop-up: the front camera full screen (default: the back camera). */
    val swapped: Boolean = false,
    /** Split: where the line between the halves is, from the top (0.25..0.75). */
    val divider: Float = 0.5f,
    /** Split: how each camera is reframed in its half, -1..1 across and down (0 = centred). */
    val backX: Float = 0f,
    val backY: Float = 0f,
    val frontX: Float = 0f,
    val frontY: Float = 0f,
    /** Pop-up: which corner, and how big. */
    val corner: Corner = Corner.TOP_RIGHT,
    val size: PopSize = PopSize.M,
) {
    enum class Mode { SPLIT, POP }
    enum class Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    /** Pop-up width as a share of the frame's width. */
    enum class PopSize(val widthShare: Float) { S(0.28f), M(0.36f), L(0.46f) }

    /** The camera on top (split) or full screen (pop-up). */
    val mainCamera: String get() = if (swapped) "front" else "back"
    val otherCamera: String get() = if (swapped) "back" else "front"

    /** Reframing for [camera] ("back" or "front"). */
    fun pan(camera: String): Pair<Float, Float> = if (camera == "front") frontX to frontY else backX to backY

    fun withPan(camera: String, x: Float, y: Float): DualLayout {
        val cx = x.coerceIn(-1f, 1f)
        val cy = y.coerceIn(-1f, 1f)
        return if (camera == "front") copy(frontX = cx, frontY = cy) else copy(backX = cx, backY = cy)
    }

    fun withDivider(d: Float) = copy(divider = d.coerceIn(MIN_DIVIDER, MAX_DIVIDER))

    /** Back to the default framing, keeping the mode. */
    fun reset() = DualLayout(mode = mode)

    /** A rectangle as shares of the frame (0..1). */
    data class Box(val left: Float, val top: Float, val width: Float, val height: Float) {
        val right: Float get() = left + width
        val bottom: Float get() = top + height
    }

    /**
     * Where each camera's picture goes in a frame of [frameW]×[frameH] (any units), as
     * (camera, box) in drawing order: the first is drawn under the second.
     */
    fun boxes(frameW: Float, frameH: Float): List<Pair<String, Box>> = when (mode) {
        Mode.SPLIT -> listOf(
            mainCamera to Box(0f, 0f, 1f, divider),
            otherCamera to Box(0f, divider, 1f, 1f - divider),
        )
        Mode.POP -> {
            val w = size.widthShare
            // The pop-up keeps the camera's 9:16 shape.
            val h = (w * frameW * 16f / 9f / frameH).coerceAtMost(0.6f)
            val mx = MARGIN
            val my = MARGIN * frameW / frameH
            val left = if (corner == Corner.TOP_LEFT || corner == Corner.BOTTOM_LEFT) mx else 1f - mx - w
            val top = if (corner == Corner.TOP_LEFT || corner == Corner.TOP_RIGHT) my + TOP_SAFE else 1f - my - h - BOTTOM_SAFE
            listOf(mainCamera to Box(0f, 0f, 1f, 1f), otherCamera to Box(left, top, w, h))
        }
    }

    companion object {
        const val MIN_DIVIDER = 0.25f
        const val MAX_DIVIDER = 0.75f
        const val MARGIN = 0.04f
        /** Room kept clear at the top and bottom for the viewer's own buttons. */
        const val TOP_SAFE = 0.07f
        const val BOTTOM_SAFE = 0.12f

        /**
         * The part of a picture (aspect [pictureAspect], width/height) that fills a box of
         * [boxAspect] when cropped to cover it and reframed by [panX]/[panY] (-1..1), as
         * (left, right, bottom, top) in -1..1 with y up (Media3's Crop).
         */
        fun coverCrop(pictureAspect: Float, boxAspect: Float, panX: Float, panY: Float): FloatArray =
            if (pictureAspect < boxAspect) {
                // Taller than the box: a band of its height; pan -1 shows the top.
                val f = pictureAspect / boxAspect
                val cy = -panY.coerceIn(-1f, 1f) * (1f - f)
                floatArrayOf(-1f, 1f, cy - f, cy + f)
            } else {
                // Wider: a band of its width; pan -1 shows the left.
                val f = boxAspect / pictureAspect
                val cx = panX.coerceIn(-1f, 1f) * (1f - f)
                floatArrayOf(cx - f, cx + f, -1f, 1f)
            }

        fun file(main: File): File = File(main.parentFile, main.nameWithoutExtension + ".layout.json")

        /** The corner nearest a point (shares of the frame), for a pop-up let go there. */
        fun nearestCorner(x: Float, y: Float): Corner = when {
            x < 0.5f && y < 0.5f -> Corner.TOP_LEFT
            x >= 0.5f && y < 0.5f -> Corner.TOP_RIGHT
            x < 0.5f -> Corner.BOTTOM_LEFT
            else -> Corner.BOTTOM_RIGHT
        }

        fun encode(l: DualLayout): String = JSONObject()
            .put("mode", l.mode.name.lowercase())
            .put("swapped", l.swapped)
            .put("divider", l.divider.toDouble())
            .put("backX", l.backX.toDouble()).put("backY", l.backY.toDouble())
            .put("frontX", l.frontX.toDouble()).put("frontY", l.frontY.toDouble())
            .put("corner", l.corner.name.lowercase())
            .put("size", l.size.name)
            .toString()

        fun decode(text: String): DualLayout? = runCatching {
            val o = JSONObject(text)
            val d = DualLayout()
            DualLayout(
                mode = if (o.optString("mode") == "pop") Mode.POP else Mode.SPLIT,
                swapped = o.optBoolean("swapped", false),
                divider = o.optDouble("divider", 0.5).toFloat().coerceIn(MIN_DIVIDER, MAX_DIVIDER),
                backX = o.optDouble("backX", 0.0).toFloat().coerceIn(-1f, 1f),
                backY = o.optDouble("backY", 0.0).toFloat().coerceIn(-1f, 1f),
                frontX = o.optDouble("frontX", 0.0).toFloat().coerceIn(-1f, 1f),
                frontY = o.optDouble("frontY", 0.0).toFloat().coerceIn(-1f, 1f),
                corner = Corner.entries.firstOrNull { it.name.equals(o.optString("corner"), true) } ?: d.corner,
                size = PopSize.entries.firstOrNull { it.name == o.optString("size") } ?: d.size,
            )
        }.getOrNull()

        /** A moment's layout; the default when none was saved. */
        fun read(main: File): DualLayout = file(main).takeIf { it.isFile }?.let { runCatching { decode(it.readText()) }.getOrNull() } ?: DualLayout()

        fun write(main: File, l: DualLayout) = file(main).writeText(encode(l))
    }
}
