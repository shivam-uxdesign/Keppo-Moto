package com.ridetrack.app.studio

/** Where a clip's kept part sits in its whole recording (ms), and where it was talked over. Pure, unit-tested. */
object TrimView {
    /** The kept part of [seg], from..to in its recording. */
    fun kept(seg: ClipSegment): LongRange = seg.inMs..(seg.inMs + seg.sourceMs).coerceAtMost(seg.bit.clipDurationMs)

    /** Where the words were said, in the recording's time (the clip's own words, from its kept part). */
    fun words(seg: ClipSegment): List<LongRange> {
        val f = Speed.outPerSource(seg.speed, seg.steps)
        return seg.lines.map { l -> (seg.inMs + (l.startMs / f).toLong())..(seg.inMs + (l.endMs / f).toLong()) }
    }

    /** Dragging the start by [dxFraction] of the bar: how far the clip's start moves in the Reel's time. */
    fun startDelta(seg: ClipSegment, dxFraction: Float): Long = (dxFraction * seg.bit.clipDurationMs * Speed.outPerSource(seg.speed, seg.steps)).toLong()

    /**
     * Where the rider talks in the recording outside the kept part ([before] it or after), as
     * fractions 0..1 of that unused stretch, for light blocks over the clip's ghost frames.
     */
    fun talkOutside(seg: ClipSegment, before: Boolean): List<ClosedFloatingPointRange<Float>> {
        val from = if (before) 0L else seg.inMs + seg.sourceMs
        val to = if (before) seg.inMs else seg.bit.clipDurationMs
        val len = (to - from).takeIf { it > 0 } ?: return emptyList()
        return seg.bit.lines.mapNotNull { l ->
            val a = maxOf(l.startMs, from); val b = minOf(l.endMs, to)
            if (b <= a) null else ((a - from).toFloat() / len)..((b - from).toFloat() / len)
        }
    }
}
