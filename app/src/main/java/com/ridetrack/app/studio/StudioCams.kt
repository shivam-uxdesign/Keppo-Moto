package com.ridetrack.app.studio

import android.net.Uri
import com.ridetrack.app.moments.DualLayout

/**
 * Clips filmed from both cameras in a Reel: each piece can have its own layout ([ClipSegment.cams]),
 * kept in the Reel only (the moment's own layout, in its viewer, stays). A piece laid out its own
 * way plays its own made picture, found in the edit's files under [key]; until that's made, the
 * moment's picture stands in. Pure.
 */
object StudioCams {
    /** Where a piece's own picture is in an edit's files. */
    fun key(momentId: String, layout: DualLayout): String = "$momentId#${made(layout)}"

    /** The part of the made picture's name that says which layout it is (`<clip>.dual-<tag>.mp4`). */
    fun made(layout: DualLayout): String = "dual-" + DualRender.tag(layout)

    /** The picture a clip piece plays: its own layout's once made, else its moment's. */
    fun uriFor(files: Map<String, Uri>, cs: ClipSegment): Uri? =
        cs.cams?.let { files[key(cs.bit.momentId, it)] } ?: files[cs.bit.momentId] ?: cs.bit.source?.let(Uri::parse)

    /**
     * Piece [cs] (filmed from both cameras) has its picture made: its own layout's, or the
     * moment's (`<clip>.dual.mp4`) when it has none. Until then the preview shows the cameras live.
     */
    fun ready(files: Map<String, Uri>, cs: ClipSegment): Boolean =
        if (cs.cams != null) files.containsKey(key(cs.bit.momentId, cs.cams))
        else files[cs.bit.momentId]?.lastPathSegment?.let { DUAL_MADE.containsMatchIn(it) } == true

    private val DUAL_MADE = Regex("""\.dual\.(mp4|jpg)$""")

    /** Piece [i] laid out as [layout]. */
    fun set(p: StudioPlan, i: Int, layout: DualLayout): StudioPlan {
        val cs = p.segments.getOrNull(i) as? ClipSegment ?: return p
        return p.copy(segments = p.segments.toMutableList().also { it[i] = cs.copy(cams = layout) })
    }

    /** Every piece filmed from both cameras ([dual] says which moments are) laid out as [layout]. */
    fun setAll(p: StudioPlan, layout: DualLayout, dual: (String) -> Boolean): StudioPlan =
        p.copy(segments = p.segments.map { s -> if (s is ClipSegment && dual(s.bit.momentId)) s.copy(cams = layout) else s })

    /** The layouts each moment needs made for this edit: (moment id, layout). */
    fun wanted(p: StudioPlan): Set<Pair<String, DualLayout>> =
        p.segments.mapNotNull { s -> (s as? ClipSegment)?.let { c -> c.cams?.let { c.bit.momentId to it } } }.toSet()
}
