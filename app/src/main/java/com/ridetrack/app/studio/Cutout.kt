package com.ridetrack.app.studio

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** How the rider is found: by Auto (the phone finds the person), or a box the rider drew that follows them. */
enum class CutoutMode(val label: String) { AUTO("Auto"), CUSTOM("Custom") }

/** What happens behind the rider. */
enum class CutoutBg(val label: String) { KEEP("Keep"), BLUR("Blur"), DIM("Dim"), MONO("Black & white"), COLOUR("Colour") }

/** A box on the clip's picture (0..1 of its width and height, upright, from the top left) at [atMs] of the clip. */
data class CutBox(val atMs: Long, val x: Float, val y: Float, val w: Float, val h: Float)

/**
 * A clip's cutout: the rider kept, the background changed behind them (and text can go between).
 * Custom: [box] is what the rider drew, [track] the box followed through the clip ([Cutouts.follow]).
 */
data class Cutout(
    val mode: CutoutMode = CutoutMode.AUTO,
    val bg: CutoutBg = CutoutBg.KEEP,
    val colour: Int = 0xFF14161A.toInt(),
    val box: CutBox? = null,
    val track: List<CutBox> = emptyList(),
    /** Custom: Auto's outline inside the box (else the box's soft oval). */
    val edges: Boolean = true,
    /** Hidden from its row's eye: kept, but the clip plays as if it had none. */
    val hidden: Boolean = false,
    /** The part of the clip it covers, in the clip's own file time; null: from its in point / to its out point. */
    val fromMs: Long? = null,
    val toMs: Long? = null,
)

/**
 * A clip's rider masks: one [w]×[h] picture (0 background … 255 rider, rows from the top) every
 * [stepMs] from [fromMs] of the clip.
 */
class MaskTrack(val w: Int, val h: Int, val fromMs: Long, val stepMs: Long, val frames: List<ByteArray>) {
    /** The mask nearest [clipMs]; null when there are none. */
    fun at(clipMs: Long): ByteArray? = if (frames.isEmpty()) null else frames[((clipMs - fromMs + stepMs / 2) / stepMs).toInt().coerceIn(0, frames.size - 1)]

    /** How much of the picture is rider, on average (0..1): near 0 means Auto found no one. */
    fun cover(): Float = if (frames.isEmpty()) 0f else frames.sumOf { f -> f.sumOf { (it.toInt() and 0xFF).toLong() } }.toFloat() / (frames.size.toLong() * w * h * 255)
}

/** The cutout's pure parts: tracking a box, the oval mask, where a mask lands on the Reel's frame, saving. Unit-tested. */
object Cutouts {
    const val STEP_MS = 100L
    const val MASK_W = 128

    /** Track a box: a grey picture [w]×[h] (0..255). */
    class Grey(val w: Int, val h: Int, val px: IntArray)

    /**
     * [box] (drawn on frame [start] of [frames], one every [stepMs] from [fromMs]) followed forward
     * and back through every frame by matching what's inside it (sum of differences, within
     * [reach] of the picture's width per frame). One box per frame.
     */
    fun follow(frames: List<Grey>, start: Int, box: CutBox, fromMs: Long, stepMs: Long, reach: Float = 0.08f): List<CutBox> {
        if (frames.isEmpty()) return emptyList()
        val s = start.coerceIn(0, frames.size - 1)
        val out = arrayOfNulls<CutBox>(frames.size)
        out[s] = box.copy(atMs = fromMs + s * stepMs)
        fun step(from: Int, to: Int) {
            val prev = out[from]!!
            val a = frames[from]
            val b = frames[to]
            val (dx, dy) = shift(a, b, prev, reach)
            out[to] = prev.copy(atMs = fromMs + to * stepMs, x = (prev.x + dx).coerceIn(-prev.w / 2, 1f - prev.w / 2), y = (prev.y + dy).coerceIn(-prev.h / 2, 1f - prev.h / 2))
        }
        for (k in s + 1 until frames.size) step(k - 1, k)
        for (k in s - 1 downTo 0) step(k + 1, k)
        return out.map { it!! }
    }

    /** How far what's in [box] on [a] moved by [b] (in 0..1 of the picture): the best match within [reach]. */
    fun shift(a: Grey, b: Grey, box: CutBox, reach: Float): Pair<Float, Float> {
        val x0 = (box.x * a.w).toInt().coerceIn(0, a.w - 2)
        val y0 = (box.y * a.h).toInt().coerceIn(0, a.h - 2)
        val x1 = ((box.x + box.w) * a.w).toInt().coerceIn(x0 + 1, a.w)
        val y1 = ((box.y + box.h) * a.h).toInt().coerceIn(y0 + 1, a.h)
        val r = max(1, (reach * a.w).toInt())
        // Every other pixel inside: fast enough, and a box is never tiny.
        val stride = if ((x1 - x0) * (y1 - y0) > 1600) 2 else 1
        var best = Long.MAX_VALUE
        var bx = 0
        var by = 0
        for (dy in -r..r) for (dx in -r..r) {
            var sum = 0L
            var n = 0
            var y = y0
            while (y < y1) {
                val yy = y + dy
                if (yy in 0 until b.h) {
                    var x = x0
                    while (x < x1) {
                        val xx = x + dx
                        if (xx in 0 until b.w) { sum += abs(a.px[y * a.w + x] - b.px[yy * b.w + xx]); n++ }
                        x += stride
                    }
                }
                y += stride
            }
            if (n == 0) continue
            // A tiny pull to staying put, so a flat background doesn't wander.
            val score = sum * 1000 / n + (abs(dx) + abs(dy)) * 2
            if (score < best) { best = score; bx = dx; by = dy }
        }
        return bx.toFloat() / a.w to by.toFloat() / a.h
    }

    /** The box at [clipMs] on a track (the nearest). */
    fun boxAt(track: List<CutBox>, clipMs: Long): CutBox? = track.minByOrNull { abs(it.atMs - clipMs) }

    /** A soft oval filling [b], as a [w]×[h] mask. */
    fun oval(b: CutBox, w: Int, h: Int): ByteArray {
        val out = ByteArray(w * h)
        val cx = (b.x + b.w / 2) * w
        val cy = (b.y + b.h / 2) * h
        val rx = (b.w / 2 * w).coerceAtLeast(1f)
        val ry = (b.h / 2 * h).coerceAtLeast(1f)
        for (y in 0 until h) for (x in 0 until w) {
            val d = sqrt(((x + 0.5f - cx) / rx).let { it * it } + ((y + 0.5f - cy) / ry).let { it * it })
            // Solid inside 85%, soft to the edge.
            val v = ((1f - d) / 0.15f).coerceIn(0f, 1f)
            out[y * w + x] = (v * 255f + 0.5f).toInt().toByte()
        }
        return out
    }

    /** [a] inside [b]: both masks, multiplied. */
    fun times(a: ByteArray, b: ByteArray): ByteArray = ByteArray(a.size) { i -> ((a[i].toInt() and 0xFF) * (b[i].toInt() and 0xFF) / 255).toByte() }

    /**
     * Where a point of the made frame (u, v: 0..1 from the top left) is on the clip's upright
     * picture, as the made video places it: turned [rotation] (0, 90, 180, 270, clockwise) and
     * flipped, then scaled to fill an [artW]×[artH] frame (cropped at the sides or the top and
     * bottom). [srcW]×[srcH]: the upright picture's size.
     */
    fun toSource(u: Float, v: Float, srcW: Int, srcH: Int, artW: Int, artH: Int, rotation: Int, flip: Boolean): Pair<Float, Float> {
        val turned = rotation % 180 != 0
        val sw = (if (turned) srcH else srcW).toFloat()
        val sh = (if (turned) srcW else srcH).toFloat()
        val fill = max(artW / sw, artH / sh)
        // Into the turned picture, centred (−0.5..0.5).
        var x = (u - 0.5f) * artW / (sw * fill)
        var y = (v - 0.5f) * artH / (sh * fill)
        // Undo the turn (clockwise on screen, y down) and the flip.
        when (((rotation % 360) + 360) % 360) {
            90 -> { val t = x; x = y; y = -t }
            180 -> { x = -x; y = -y }
            270 -> { val t = x; x = -y; y = t }
        }
        if (flip) x = -x
        return x + 0.5f to y + 0.5f
    }

    /** [toSource] as an affine map (a, b, c, d, e, f: u' = a·u + b·v + c, v' = d·u + e·v + f) for the shaders. */
    fun sourceMap(srcW: Int, srcH: Int, artW: Int, artH: Int, rotation: Int, flip: Boolean): FloatArray {
        val o = toSource(0f, 0f, srcW, srcH, artW, artH, rotation, flip)
        val ux = toSource(1f, 0f, srcW, srcH, artW, artH, rotation, flip)
        val vy = toSource(0f, 1f, srcW, srcH, artW, artH, rotation, flip)
        return floatArrayOf(ux.first - o.first, vy.first - o.first, o.first, ux.second - o.second, vy.second - o.second, o.second)
    }

    // ---- saving -----------------------------------------------------------------------------

    private fun boxJson(b: CutBox) = JSONArray().put(b.atMs).put(b.x.toDouble()).put(b.y.toDouble()).put(b.w.toDouble()).put(b.h.toDouble())

    private fun boxFrom(a: JSONArray) = CutBox(a.getLong(0), a.getDouble(1).toFloat(), a.getDouble(2).toFloat(), a.getDouble(3).toFloat(), a.getDouble(4).toFloat())

    fun toJson(c: Cutout): JSONObject = JSONObject().put("mode", c.mode.name).put("bg", c.bg.name).put("colour", c.colour).put("edges", c.edges).apply {
        if (c.hidden) put("hidden", true)
        c.fromMs?.let { put("from", it) }
        c.toMs?.let { put("to", it) }
        c.box?.let { put("box", boxJson(it)) }
        if (c.track.isNotEmpty()) put("track", JSONArray().apply { c.track.forEach { put(boxJson(it)) } })
    }

    fun fromJson(o: JSONObject): Cutout = Cutout(
        mode = CutoutMode.entries.firstOrNull { it.name == o.optString("mode") } ?: CutoutMode.AUTO,
        bg = CutoutBg.entries.firstOrNull { it.name == o.optString("bg") } ?: CutoutBg.KEEP,
        colour = o.optInt("colour", 0xFF14161A.toInt()),
        box = o.optJSONArray("box")?.let { runCatching { boxFrom(it) }.getOrNull() },
        track = o.optJSONArray("track")?.let { a -> (0 until a.length()).mapNotNull { runCatching { boxFrom(a.getJSONArray(it)) }.getOrNull() } }.orEmpty(),
        edges = o.optBoolean("edges", true),
        hidden = o.optBoolean("hidden", false),
        fromMs = if (o.has("from")) o.optLong("from") else null,
        toMs = if (o.has("to")) o.optLong("to") else null,
    )

    /** The least a cutout's part of its clip can be. */
    const val MIN_MS = 300L

    /**
     * The part of [cs] (its file time) its cutout covers: its own range kept inside the clip's in/out.
     * Null when it has no cutout, the clip can't have one, or less than [MIN_MS] is left.
     */
    fun span(cs: ClipSegment): LongRange? {
        val c = cs.cutout ?: return null
        if (cs.tail || cs.still != null || cs.reverse != null) return null
        val a = cs.inMs
        val b = cs.inMs + cs.sourceMs
        val f = (c.fromMs ?: a).coerceIn(a, b)
        val t = (c.toMs ?: b).coerceIn(a, b)
        return if (t - f < MIN_MS) null else f..t
    }

    /** [cs]'s cutout plays at [clipMs] of its file: shown, not hidden, and inside its range. */
    fun activeAt(cs: ClipSegment, clipMs: Long): Boolean =
        cs.cutout?.hidden == false && span(cs)?.let { clipMs in it } == true

    /**
     * Every cutout kept inside its clip after an edit (trim, slip, split): a range reaching an
     * edge follows that edge; one with nothing left is taken off. Speed doesn't move it (file time).
     */
    fun clampAll(plan: StudioPlan): StudioPlan {
        if (plan.segments.none { it is ClipSegment && it.cutout?.let { c -> c.fromMs != null || c.toMs != null } == true }) return plan
        return plan.copy(segments = plan.segments.map { sg ->
            if (sg !is ClipSegment || sg.cutout == null || sg.tail || sg.still != null || sg.reverse != null) sg
            else {
                val c = sg.cutout
                val sp = span(sg)
                if (sp == null) sg.copy(cutout = null)
                else sg.copy(cutout = c.copy(fromMs = sp.first.takeIf { it > sg.inMs }, toMs = sp.last.takeIf { it < sg.inMs + sg.sourceMs }))
            }
        })
    }

    /** How many clips have a cutout. */
    fun count(plan: StudioPlan): Int = plan.segments.count { it is ClipSegment && it.cutout != null }
}

/**
 * A style's "title behind you": the first clip's cutout over the title's time, the title put behind
 * the rider. Offered in Studio suggests once the rider is found there; never applied on its own. Pure, unit-tested.
 */
object StyleCutouts {
    /** The clip and the text to offer it for, or null when there's nothing to offer. */
    fun offer(plan: StudioPlan): Pair<Int, TextItem>? {
        if (!plan.offerBehind) return null
        val i = plan.segments.indexOfFirst { it is ClipSegment && it.hook && !it.tail }
        val cs = plan.segments.getOrNull(i) as? ClipSegment ?: return null
        if (cs.cutout != null || cs.still != null || cs.reverse != null) return null
        val st = plan.startOf(i)
        val t = plan.texts.filter { !it.behind && !it.hidden && it.endMs > st && it.startMs < st + cs.durMs }.minByOrNull { it.startMs } ?: return null
        return i to t
    }

    /** Yes: the cutout over the text's part of clip [i] (its file time), the text behind the rider. */
    fun apply(plan: StudioPlan, i: Int, textId: String): StudioPlan {
        val cs = plan.segments.getOrNull(i) as? ClipSegment ?: return plan
        val t = plan.texts.firstOrNull { it.id == textId } ?: return plan
        val st = plan.startOf(i)
        fun file(reelMs: Long) = cs.inMs + (reelMs - st).coerceIn(0, cs.durMs) * cs.sourceMs / cs.durMs.coerceAtLeast(1)
        val cut = Cutout(mode = CutoutMode.AUTO, fromMs = file(t.startMs), toMs = file(t.endMs))
        val p = plan.copy(
            segments = plan.segments.toMutableList().also { it[i] = cs.copy(cutout = cut) },
            texts = plan.texts.map { if (it.id == textId) it.copy(behind = true) else it },
            offerBehind = false,
        )
        return Cutouts.clampAll(p)
    }

    /** No thanks: not offered again on this Reel. */
    fun decline(plan: StudioPlan): StudioPlan = plan.copy(offerBehind = false)
}
