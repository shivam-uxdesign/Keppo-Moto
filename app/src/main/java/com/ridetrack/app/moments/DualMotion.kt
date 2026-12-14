package com.ridetrack.app.moments

/**
 * Where the two cameras are at one moment: each camera's box, its reframing and how rounded its
 * corners are (0 = a half, square; 1 = a pop-up, rounded with its white frame), in drawing order
 * (the first under the second). A [DualLayout] is one pose; layout points in a Reel move from one
 * pose to the next. Pure.
 */
data class DualPose(val parts: List<Part>) {
    data class Part(val camera: String, val box: DualLayout.Box, val panX: Float, val panY: Float, val round: Float) {
        val area: Float get() = box.width * box.height
    }

    fun part(camera: String): Part? = parts.firstOrNull { it.camera == camera }

    companion object {
        /** [layout] in a frame of [frameW]×[frameH]. */
        fun of(layout: DualLayout, frameW: Float, frameH: Float): DualPose = DualPose(
            layout.boxes(frameW, frameH).map { (camera, b) ->
                val (x, y) = layout.pan(camera)
                Part(camera, b, x, y, if (layout.mode == DualLayout.Mode.POP && b.width < 0.999f) 1f else 0f)
            },
        )

        /**
         * Between [a] (f = 0) and [b] (f = 1): each camera's box, reframing and rounding slide;
         * the bigger box is drawn underneath.
         */
        fun lerp(a: DualPose, b: DualPose, f: Float): DualPose {
            if (f <= 0f) return a
            if (f >= 1f) return b
            val parts = a.parts.mapNotNull { pa ->
                val pb = b.part(pa.camera) ?: return@mapNotNull pa
                Part(
                    pa.camera,
                    DualLayout.Box(mix(pa.box.left, pb.box.left, f), mix(pa.box.top, pb.box.top, f), mix(pa.box.width, pb.box.width, f), mix(pa.box.height, pb.box.height, f)),
                    mix(pa.panX, pb.panX, f), mix(pa.panY, pb.panY, f), mix(pa.round, pb.round, f),
                )
            }
            return DualPose(parts.sortedByDescending { it.area })
        }

        private fun mix(a: Float, b: Float, f: Float) = a + (b - a) * f
    }
}

/**
 * Layout points: the layout at given times (ms into the clip's own recording), easing from one
 * to the next (slow out, slow in). Before the first and after the last, that point holds. Pure.
 */
object DualMotion {
    /**
     * The pose at [ms], from points (ms, layout) sorted by time; [shape] (point index, 0..1 of
     * the way to the next) gives how far the move has got (default: slow out, slow in).
     */
    fun at(points: List<Pair<Long, DualLayout>>, ms: Long, frameW: Float, frameH: Float, shape: (Int, Float) -> Float = { _, f -> ease(f) }): DualPose {
        require(points.isNotEmpty())
        if (points.size == 1 || ms <= points.first().first) return DualPose.of(points.first().second, frameW, frameH)
        if (ms >= points.last().first) return DualPose.of(points.last().second, frameW, frameH)
        val b = points.indexOfFirst { it.first >= ms }
        val (t1, l1) = points[b - 1]
        val (t2, l2) = points[b]
        val f = ((ms - t1).toFloat() / (t2 - t1).coerceAtLeast(1)).coerceIn(0f, 1f)
        return DualPose.lerp(DualPose.of(l1, frameW, frameH), DualPose.of(l2, frameW, frameH), shape(b - 1, f))
    }

    /** The point's layout in force at [ms]: the last one at or before it (the first, before any). */
    fun layoutAt(points: List<Pair<Long, DualLayout>>, ms: Long): DualLayout =
        points.lastOrNull { it.first <= ms }?.second ?: points.first().second

    /** Slow out, slow in. */
    fun ease(f: Float): Float = f * f * (3 - 2 * f)
}
