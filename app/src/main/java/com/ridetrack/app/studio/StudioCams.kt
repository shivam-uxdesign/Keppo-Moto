package com.ridetrack.app.studio

import android.net.Uri
import com.ridetrack.app.moments.DualLayout
import kotlin.math.abs

/**
 * Clips filmed from both cameras in a Reel: each piece can have its own layout ([ClipSegment.cams])
 * and layout points ([ClipSegment.camsKeys]: the cameras move from one layout to the next), kept
 * in the Reel only (the moment's own layout, in its viewer, stays). A piece laid out its own way
 * plays its own made picture, found in the edit's files under [key]; until that's made, the
 * preview shows the cameras live. Pure.
 */
object StudioCams {
    /** Points closer than this are the same point. */
    const val SAME_MS = 100L

    /** A piece's layout over time: its points, or its one layout from the start; null = the moment's own. */
    fun motion(cs: ClipSegment): List<CamsKey>? = cs.camsKeys.takeIf { it.isNotEmpty() } ?: cs.cams?.let { listOf(CamsKey(0, it)) }

    /** Where a piece's own picture is in an edit's files. */
    fun key(momentId: String, motion: List<CamsKey>): String = "$momentId#${made(motion)}"

    fun key(momentId: String, layout: DualLayout): String = key(momentId, listOf(CamsKey(0, layout)))

    /** The part of the made picture's name that says which layout (or points) it is (`<clip>.dual-<tag>.mp4`). */
    fun made(motion: List<CamsKey>): String = "dual-" + DualRender.tag(motion)

    fun made(layout: DualLayout): String = made(listOf(CamsKey(0, layout)))

    /** The picture a clip piece plays: its own layout's once made, else its moment's. */
    fun uriFor(files: Map<String, Uri>, cs: ClipSegment): Uri? =
        motion(cs)?.let { files[key(cs.bit.momentId, it)] } ?: files[cs.bit.momentId] ?: cs.bit.source?.let(Uri::parse)

    /**
     * Piece [cs] (filmed from both cameras) has its picture made: its own layout's, or the
     * moment's (`<clip>.dual.mp4`) when it has none. Until then the preview shows the cameras live.
     */
    fun ready(files: Map<String, Uri>, cs: ClipSegment): Boolean =
        motion(cs)?.let { files.containsKey(key(cs.bit.momentId, it)) }
            ?: (files[cs.bit.momentId]?.lastPathSegment?.let { DUAL_MADE.containsMatchIn(it) } == true)

    private val DUAL_MADE = Regex("""\.dual\.(mp4|jpg)$""")

    /** [localMs] into the piece (Reel time) as ms into the clip's own recording (a freeze frame: its first). */
    fun clipMs(cs: ClipSegment, localMs: Long): Long =
        cs.inMs + if (cs.still != null || cs.durMs <= 0) 0 else localMs.coerceIn(0, cs.durMs) * cs.sourceMs / cs.durMs

    /** The points as (clip ms, layout), [base] when the piece has none of its own. */
    fun points(cs: ClipSegment, base: DualLayout): List<Pair<Long, DualLayout>> =
        (motion(cs) ?: listOf(CamsKey(0, base))).map { it.atMs to it.layout }

    /** How the cameras move on from point k (its ease), for [com.ridetrack.app.moments.DualMotion.at]. */
    fun shape(keys: List<CamsKey>): (Int, Float) -> Float = { k, f -> (keys.getOrNull(k)?.ease ?: Ease.SMOOTH).of(f) }

    /** How the cameras move on from the point at [clipMs]. */
    fun easeKey(p: StudioPlan, i: Int, clipMs: Long, ease: Ease): StudioPlan = piece(p, i) { cs ->
        cs.copy(camsKeys = cs.camsKeys.map { if (abs(it.atMs - clipMs) <= SAME_MS) it.copy(ease = ease) else it })
    }

    /** The point at [clipMs] (within [SAME_MS]), if there is one. */
    fun keyNear(cs: ClipSegment, clipMs: Long): CamsKey? = cs.camsKeys.firstOrNull { abs(it.atMs - clipMs) <= SAME_MS }

    private fun piece(p: StudioPlan, i: Int, f: (ClipSegment) -> ClipSegment): StudioPlan {
        val cs = p.segments.getOrNull(i) as? ClipSegment ?: return p
        return p.copy(segments = p.segments.toMutableList().also { it[i] = f(cs) })
    }

    private fun withKey(keys: List<CamsKey>, k: CamsKey): List<CamsKey> = (keys.filter { abs(it.atMs - k.atMs) > SAME_MS } + k).sortedBy { it.atMs }

    /** Piece [i] laid out as [layout] (with points: the point at [clipMs], added if none is there). */
    fun set(p: StudioPlan, i: Int, layout: DualLayout, clipMs: Long? = null): StudioPlan = piece(p, i) { cs ->
        if (cs.camsKeys.isEmpty() || clipMs == null) cs.copy(cams = layout)
        else cs.copy(camsKeys = withKey(cs.camsKeys, CamsKey(clipMs, layout, keyNear(cs, clipMs)?.ease ?: Ease.SMOOTH)))
    }

    /**
     * A point at [clipMs] with the layout in force there; the first one also marks the piece's
     * start with [base] (its layout until now), so it moves from there.
     */
    fun addKey(p: StudioPlan, i: Int, clipMs: Long, base: DualLayout): StudioPlan = piece(p, i) { cs ->
        val from = cs.camsKeys.ifEmpty { listOf(CamsKey(cs.inMs, cs.cams ?: base)) }
        val here = com.ridetrack.app.moments.DualMotion.layoutAt(from.map { it.atMs to it.layout }, clipMs)
        val near = from.firstOrNull { abs(it.atMs - clipMs) <= SAME_MS }
        cs.copy(camsKeys = withKey(from, CamsKey(clipMs, here, near?.ease ?: Ease.SMOOTH)))
    }

    /** Takes out the point at [clipMs]; the last one left becomes the piece's layout. */
    fun removeKey(p: StudioPlan, i: Int, clipMs: Long): StudioPlan = piece(p, i) { cs ->
        val left = cs.camsKeys.filter { abs(it.atMs - clipMs) > SAME_MS }
        if (left.size <= 1) cs.copy(cams = (left.firstOrNull() ?: cs.camsKeys.firstOrNull())?.layout ?: cs.cams, camsKeys = emptyList()) else cs.copy(camsKeys = left)
    }

    /** No more points: the layout at the piece's start stays. */
    fun clearKeys(p: StudioPlan, i: Int): StudioPlan = piece(p, i) { cs ->
        cs.copy(cams = cs.camsKeys.firstOrNull()?.layout ?: cs.cams, camsKeys = emptyList())
    }

    /** Every piece filmed from both cameras ([dual] says which moments are) laid out as [layout] (their points go). */
    fun setAll(p: StudioPlan, layout: DualLayout, dual: (String) -> Boolean): StudioPlan =
        p.copy(segments = p.segments.map { s -> if (s is ClipSegment && dual(s.bit.momentId)) s.copy(cams = layout, camsKeys = emptyList()) else s })

    /** What each moment needs made for this edit: (moment id, layout over time). */
    fun wanted(p: StudioPlan): Set<Pair<String, List<CamsKey>>> =
        p.segments.mapNotNull { s -> (s as? ClipSegment)?.let { c -> motion(c)?.let { c.bit.momentId to it } } }.toSet()
}
