package com.ridetrack.app.studio

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** One of the eight colours HSL works on, at its hue (degrees). */
enum class HslColour(val label: String, val hue: Float, val argb: Long) {
    RED("Red", 0f, 0xFFE53935), ORANGE("Orange", 30f, 0xFFFB8C00), YELLOW("Yellow", 60f, 0xFFFDD835), GREEN("Green", 120f, 0xFF43A047),
    AQUA("Aqua", 180f, 0xFF00ACC1), BLUE("Blue", 240f, 0xFF1E88E5), PURPLE("Purple", 270f, 0xFF8E24AA), MAGENTA("Magenta", 300f, 0xFFD81B60),
}

/** One colour's hue, saturation and luminance shifts (each −1..1). */
data class HslShift(val hue: Float = 0f, val sat: Float = 0f, val lum: Float = 0f) {
    val plain: Boolean get() = hue == 0f && sat == 0f && lum == 0f
}

/** A colour wheel: a tint toward [hue] (degrees) by [amount] (0..1), and brighter or darker by [lum] (−1..1). */
data class ColourWheel(val hue: Float = 0f, val amount: Float = 0f, val lum: Float = 0f) {
    val plain: Boolean get() = amount == 0f && lum == 0f
}

/** A point on a tone curve, both 0..1. */
data class CurvePoint(val x: Float, val y: Float)

/** Which tone curve: all three channels, or one. */
enum class CurveChannel(val label: String) { RGB("RGB"), R("Red"), G("Green"), B("Blue") }

/**
 * The rider's picture adjustments, as on a photo editor. Sliders are −1..1 around 0 (as filmed)
 * except [sharpen], [fade] and [noise] (0..1). Curves are points beyond the straight line's ends.
 */
data class Adjust(
    // Adjust
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val clarity: Float = 0f,
    val exposure: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    // White balance
    val temperature: Float = 0f,
    val tint: Float = 0f,
    // HSL, one per colour, in [HslColour] order
    val hsl: List<HslShift> = NO_HSL,
    // Style
    val sharpen: Float = 0f,
    val vignette: Float = 0f,
    val fade: Float = 0f,
    val noise: Float = 0f,
    // Wheels
    val shadowWheel: ColourWheel = ColourWheel(),
    val midWheel: ColourWheel = ColourWheel(),
    val highlightWheel: ColourWheel = ColourWheel(),
    // Curves, by [CurveChannel]
    val curves: Map<CurveChannel, List<CurvePoint>> = emptyMap(),
) {
    val plain: Boolean get() = copy(hsl = NO_HSL, curves = emptyMap()) == NONE && hsl.all { it.plain } && !curved

    /** The curves differ from straight lines. */
    val curved: Boolean get() = curves.values.any { it.isNotEmpty() }

    companion object {
        val NO_HSL: List<HslShift> = List(HslColour.entries.size) { HslShift() }
        val NONE = Adjust()
    }
}

/** An adjustment block on its own lane: [adjust] on every frame from [startMs] to [endMs] (Reel time). */
data class AdjustItem(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val adjust: Adjust = Adjust(),
    val hidden: Boolean = false,
    val name: String = "",
    /** Over the whole Reel: it stays so when the Reel gets longer or shorter. */
    val whole: Boolean = false,
    /** Points: the look changes over time, from one to the next ([Adjusts.look]); none = [adjust] throughout. */
    val keys: List<AdjustKey> = emptyList(),
)

/** An adjustment block's look at [atMs] (ms from its start); [ease]: how it changes on to the next. */
data class AdjustKey(val atMs: Long, val adjust: Adjust, val ease: Ease = Ease.SMOOTH)

/** What an Adjust card changes: the whole Reel (an adjustment block made on the first change), a block, or a clip. */
sealed interface AdjustTarget {
    /** The block [id]; made over the whole Reel when there isn't one yet. */
    data class Item(val id: String) : AdjustTarget
    data class Clip(val index: Int) : AdjustTarget
    /** A video on top, by its id. */
    data class Layer(val id: String) : AdjustTarget
    /** A new block [id] from [fromMs] to the end of the Reel, made on the first change (the whole Reel from 0). */
    data class New(val id: String, val fromMs: Long) : AdjustTarget
}

/** A saved set of adjustments, for "Save preset". */
data class AdjustPreset(val name: String, val adjust: Adjust)

/**
 * The adjustments' pure parts: which apply where, adding them up, editing them, the tone curves'
 * lookup table, and saving them. Unit-tested; the shader ([AdjustShader]) does the pixels.
 */
object Adjusts {
    const val BLOCK_MS = 3_000L

    /** What [t] holds on [plan] (nothing yet for a block that isn't made); a block with points, at [atMs] (Reel time). */
    fun get(plan: StudioPlan, t: AdjustTarget, atMs: Long? = null): Adjust = when (t) {
        is AdjustTarget.Item -> plan.adjusts.firstOrNull { it.id == t.id }?.let { b -> if (atMs != null) look(b, atMs - b.startMs) else b.adjust } ?: Adjust()
        is AdjustTarget.New -> plan.adjusts.firstOrNull { it.id == t.id }?.adjust ?: Adjust()
        is AdjustTarget.Clip -> (plan.segments.getOrNull(t.index) as? ClipSegment)?.adjust ?: Adjust()
        is AdjustTarget.Layer -> plan.layers.firstOrNull { it.id == t.id }?.adjust ?: Adjust()
    }

    /**
     * [plan] with [t] changed by [f]; a block not made yet is made over the whole Reel. A block with
     * points: its point at [atMs] (Reel time), made there if there's none.
     */
    fun edit(plan: StudioPlan, t: AdjustTarget, f: (Adjust) -> Adjust): StudioPlan = edit(plan, t, null, f)

    fun edit(plan: StudioPlan, t: AdjustTarget, atMs: Long?, f: (Adjust) -> Adjust): StudioPlan = when (t) {
        is AdjustTarget.Item ->
            if (plan.adjusts.any { it.id == t.id }) plan.copy(adjusts = plan.adjusts.map {
                if (it.id != t.id) it
                else if (it.keys.isNotEmpty() && atMs != null) (atMs - it.startMs).coerceIn(0, it.endMs - it.startMs).let { local -> it.copy(keys = put(it.keys, AdjustKey(local, f(look(it, local))))) }
                else it.copy(adjust = f(it.adjust))
            })
            else plan.copy(adjusts = plan.adjusts + AdjustItem(t.id, 0, plan.totalMs, f(Adjust()), name = "Whole Reel", whole = true))
        is AdjustTarget.New ->
            if (plan.adjusts.any { it.id == t.id }) plan.copy(adjusts = plan.adjusts.map { if (it.id == t.id) it.copy(adjust = f(it.adjust)) else it })
            else {
                val from = t.fromMs.coerceIn(0, (plan.totalMs - 500).coerceAtLeast(0))
                plan.copy(adjusts = plan.adjusts + AdjustItem(t.id, from, plan.totalMs, f(Adjust()), name = "Adjust ${plan.adjusts.size + 1}", whole = from == 0L))
            }
        is AdjustTarget.Clip -> plan.copy(segments = plan.segments.mapIndexed { i, s -> if (i == t.index && s is ClipSegment) s.copy(adjust = f(s.adjust ?: Adjust()).takeUnless { it.plain }) else s })
        is AdjustTarget.Layer -> plan.copy(layers = plan.layers.map { l -> if (l.id == t.id) l.copy(adjust = f(l.adjust ?: Adjust()).takeUnless { it.plain }) else l })
    }

    /** Block [id] stretched over the whole Reel (made, plain, if it isn't yet). */
    fun stretchWhole(plan: StudioPlan, id: String): StudioPlan =
        if (plan.adjusts.any { it.id == id }) plan.copy(adjusts = plan.adjusts.map { if (it.id == id) it.copy(startMs = 0, endMs = plan.totalMs, whole = true) else it })
        else plan.copy(adjusts = plan.adjusts + AdjustItem(id, 0, plan.totalMs, Adjust(), name = "Adjust ${plan.adjusts.size + 1}", whole = true))

    /** The block over the whole Reel (from 0 to the end), if there is one. */
    fun wholeReel(plan: StudioPlan): AdjustItem? = plan.adjusts.firstOrNull { it.whole }

    /** After the clips change: the whole-Reel block still covers it all, the others stay inside it. */
    fun clamp(plan: StudioPlan): List<AdjustItem> {
        val total = plan.totalMs
        return plan.adjusts.mapNotNull { a ->
            when {
                a.whole -> a.copy(startMs = 0, endMs = total)
                a.startMs >= total - 250 -> null
                else -> a.copy(endMs = minOf(a.endMs, total))
            }
        }
    }

    /** A new [BLOCK_MS] block from [atMs]. */
    fun add(plan: StudioPlan, atMs: Long, id: String): StudioPlan {
        val start = atMs.coerceIn(0, (plan.totalMs - 500).coerceAtLeast(0))
        val n = plan.adjusts.size + 1
        return plan.copy(adjusts = plan.adjusts + AdjustItem(id, start, minOf(start + BLOCK_MS, plan.totalMs), name = "Adjust $n"))
    }

    fun duplicate(plan: StudioPlan, id: String, newId: String): StudioPlan {
        val a = plan.adjusts.firstOrNull { it.id == id } ?: return plan
        val len = a.endMs - a.startMs
        val start = minOf(a.endMs, (plan.totalMs - len).coerceAtLeast(0))
        return plan.copy(adjusts = plan.adjusts + a.copy(id = newId, startMs = start, endMs = minOf(start + len, plan.totalMs)))
    }

    fun delete(plan: StudioPlan, id: String) = plan.copy(adjusts = plan.adjusts.filter { it.id != id })
    fun hide(plan: StudioPlan, id: String, hidden: Boolean) = plan.copy(adjusts = plan.adjusts.map { if (it.id == id) it.copy(hidden = hidden) else it })
    fun hideAll(plan: StudioPlan, hidden: Boolean) = plan.copy(adjusts = plan.adjusts.map { it.copy(hidden = hidden) })

    /** Block [id] moved by [ms], kept inside the Reel. */
    fun shift(plan: StudioPlan, id: String, ms: Long) = plan.copy(adjusts = plan.adjusts.map {
        if (it.id != id) it else {
            val len = it.endMs - it.startMs
            val s = (it.startMs + ms).coerceIn(0, (plan.totalMs - len).coerceAtLeast(0))
            it.copy(startMs = s, endMs = s + len, whole = it.whole && s == 0L && s + len >= plan.totalMs)
        }
    })

    /** Block [id] longer or shorter by [ms] at its end (at least 0.5 s). */
    fun resize(plan: StudioPlan, id: String, ms: Long) = plan.copy(adjusts = plan.adjusts.map {
        if (it.id != id) it else (it.endMs + ms).coerceIn(it.startMs + 500, plan.totalMs).let { e -> it.copy(endMs = e, whole = it.whole && e >= plan.totalMs) }
    })

    /** Everything on segment [i] at [globalMs]: the clip's own, then every block over that time, added up; null = nothing. */
    fun at(plan: StudioPlan, i: Int, globalMs: Long): Adjust? {
        var a = (plan.segments.getOrNull(i) as? ClipSegment)?.takeIf { !it.tail }?.adjust
        plan.adjusts.forEach { b -> if (!b.hidden && globalMs in b.startMs until b.endMs) look(b, globalMs - b.startMs).let { l -> a = a?.let { plus(it, l) } ?: l } }
        return a?.takeUnless { it.plain }
    }

    /** Segment [i] has adjustments anywhere along it (from [start] for [dur] ms). */
    fun touches(plan: StudioPlan, i: Int, start: Long, dur: Long): Boolean =
        (plan.segments.getOrNull(i) as? ClipSegment)?.adjust?.plain == false ||
            plan.adjusts.any { b -> !b.hidden && (!b.adjust.plain || b.keys.any { !it.adjust.plain }) && b.endMs > start && b.startMs < start + dur }

    // ---- points: the look over time ---------------------------------------------------------

    private const val SAME_MS = 100L

    /** Block [b]'s look [localMs] after it starts: between its points, or its one look. */
    fun look(b: AdjustItem, localMs: Long): Adjust {
        val keys = b.keys
        if (keys.isEmpty()) return b.adjust
        if (localMs <= keys.first().atMs) return keys.first().adjust
        if (localMs >= keys.last().atMs) return keys.last().adjust
        val n = keys.indexOfFirst { it.atMs >= localMs }
        val k1 = keys[n - 1]
        val k2 = keys[n]
        return mix(k1.adjust, k2.adjust, k1.ease.of((localMs - k1.atMs).toFloat() / (k2.atMs - k1.atMs).coerceAtLeast(1)))
    }

    /** [a] changing into [b], [f] (0..1) of the way: sliders and wheels move; curves change halfway. */
    fun mix(a: Adjust, b: Adjust, f: Float): Adjust {
        if (f <= 0f) return a
        if (f >= 1f) return b
        fun m(x: Float, y: Float) = x + (y - x) * f
        fun wheel(x: ColourWheel, y: ColourWheel): ColourWheel {
            // A plain wheel takes the other's hue, so only its strength changes.
            val h1 = if (x.plain) y.hue else x.hue
            val h2 = if (y.plain) x.hue else y.hue
            val turn = ((h2 - h1 + 540f) % 360f) - 180f
            return ColourWheel(((h1 + turn * f) % 360f + 360f) % 360f, m(x.amount, y.amount), m(x.lum, y.lum))
        }
        return Adjust(
            m(a.brightness, b.brightness), m(a.contrast, b.contrast), m(a.highlights, b.highlights), m(a.shadows, b.shadows),
            m(a.whites, b.whites), m(a.blacks, b.blacks), m(a.clarity, b.clarity), m(a.exposure, b.exposure),
            m(a.saturation, b.saturation), m(a.vibrance, b.vibrance), m(a.temperature, b.temperature), m(a.tint, b.tint),
            a.hsl.zip(b.hsl) { x, y -> HslShift(m(x.hue, y.hue), m(x.sat, y.sat), m(x.lum, y.lum)) },
            m(a.sharpen, b.sharpen), m(a.vignette, b.vignette), m(a.fade, b.fade), m(a.noise, b.noise),
            wheel(a.shadowWheel, b.shadowWheel), wheel(a.midWheel, b.midWheel), wheel(a.highlightWheel, b.highlightWheel),
            if (f < 0.5f) a.curves else b.curves,
        )
    }

    private fun put(keys: List<AdjustKey>, k: AdjustKey): List<AdjustKey> {
        val near = keys.firstOrNull { abs(it.atMs - k.atMs) <= SAME_MS }
        return (keys.filter { it !== near } + k.copy(atMs = near?.atMs ?: k.atMs, ease = near?.ease ?: k.ease)).sortedBy { it.atMs }
    }

    private fun block(plan: StudioPlan, id: String, f: (AdjustItem) -> AdjustItem) = plan.copy(adjusts = plan.adjusts.map { if (it.id == id) f(it) else it })

    /** A point at [atMs] (Reel time) with the look there; the first also keeps the start. */
    fun addKey(plan: StudioPlan, id: String, atMs: Long) = block(plan, id) { b ->
        val local = (atMs - b.startMs).coerceIn(0, b.endMs - b.startMs)
        val start = if (b.keys.isEmpty() && local > SAME_MS) listOf(AdjustKey(0, b.adjust)) else emptyList()
        b.copy(keys = put(b.keys + start, AdjustKey(local, look(b, local))))
    }

    /** Takes out point [k]; the one left is the block's look throughout. */
    fun removeKey(plan: StudioPlan, id: String, k: Int) = block(plan, id) { b ->
        val rest = b.keys.filterIndexed { j, _ -> j != k }
        rest.singleOrNull()?.let { b.copy(adjust = it.adjust, keys = emptyList()) } ?: b.copy(keys = rest)
    }

    /** No more change: the look as at the first point throughout. */
    fun clearKeys(plan: StudioPlan, id: String) = block(plan, id) { b -> b.keys.firstOrNull()?.let { b.copy(adjust = it.adjust, keys = emptyList()) } ?: b }

    /** How the look changes on from the point at [atMs] (Reel time). */
    fun easeKey(plan: StudioPlan, id: String, atMs: Long, ease: Ease) = block(plan, id) { b ->
        b.copy(keys = b.keys.map { if (abs(b.startMs + it.atMs - atMs) <= SAME_MS) it.copy(ease = ease) else it })
    }

    /** The points kept at the same Reel time when [b] starts [d] ms later (earlier if negative). */
    fun later(b: AdjustItem, d: Long): List<AdjustKey> {
        if (b.keys.isEmpty() || d == 0L) return b.keys
        val moved = b.keys.map { it.copy(atMs = it.atMs - d) }
        if (moved.none { it.atMs < 0 }) return moved
        val n = b.keys.indexOfLast { it.atMs <= d }.coerceAtLeast(0)
        return listOf(AdjustKey(0, look(b, d), b.keys[n].ease)) + moved.filter { it.atMs > SAME_MS }
    }

    /** [a] then [b]: sliders add up (within their range); a later wheel or curve replaces an earlier one. */
    fun plus(a: Adjust, b: Adjust): Adjust {
        fun s(x: Float, y: Float) = (x + y).coerceIn(-1f, 1f)
        fun u(x: Float, y: Float) = (x + y).coerceIn(0f, 1f)
        return Adjust(
            s(a.brightness, b.brightness), s(a.contrast, b.contrast), s(a.highlights, b.highlights), s(a.shadows, b.shadows),
            s(a.whites, b.whites), s(a.blacks, b.blacks), s(a.clarity, b.clarity), s(a.exposure, b.exposure),
            s(a.saturation, b.saturation), s(a.vibrance, b.vibrance), s(a.temperature, b.temperature), s(a.tint, b.tint),
            a.hsl.zip(b.hsl) { x, y -> HslShift(s(x.hue, y.hue), s(x.sat, y.sat), s(x.lum, y.lum)) },
            u(a.sharpen, b.sharpen), s(a.vignette, b.vignette), u(a.fade, b.fade), u(a.noise, b.noise),
            if (b.shadowWheel.plain) a.shadowWheel else b.shadowWheel,
            if (b.midWheel.plain) a.midWheel else b.midWheel,
            if (b.highlightWheel.plain) a.highlightWheel else b.highlightWheel,
            if (b.curved) b.curves else a.curves,
        )
    }

    // ---- tone curves ------------------------------------------------------------------------

    /**
     * A curve through (0,0), [pts] and (1,1), smooth and without overshoot (monotone cubic), at
     * 256 steps (0..1). Points are kept in x order, and a point's y is whatever the rider dragged it to.
     */
    fun curve(pts: List<CurvePoint>): FloatArray {
        val p = (listOf(CurvePoint(0f, 0f)) + pts.sortedBy { it.x }.filter { it.x > 0.001f && it.x < 0.999f } + listOf(CurvePoint(1f, 1f)))
        // An end point the rider moved replaces the fixed one.
        val xs = p.map { it.x }.toFloatArray()
        val ys = p.map { it.y.coerceIn(0f, 1f) }.toFloatArray()
        val n = xs.size
        val d = FloatArray(n - 1) { k -> (ys[k + 1] - ys[k]) / (xs[k + 1] - xs[k]).coerceAtLeast(1e-4f) }
        val m = FloatArray(n) { k ->
            when (k) {
                0 -> d[0]
                n - 1 -> d[n - 2]
                else -> if (d[k - 1] * d[k] <= 0f) 0f else (d[k - 1] + d[k]) / 2
            }
        }
        // Fritsch–Carlson: no overshoot between points.
        for (k in 0 until n - 1) {
            if (d[k] == 0f) { m[k] = 0f; m[k + 1] = 0f; continue }
            val a = m[k] / d[k]
            val b = m[k + 1] / d[k]
            val h = a * a + b * b
            if (h > 9f) { val t = 3f / kotlin.math.sqrt(h); m[k] = t * a * d[k]; m[k + 1] = t * b * d[k] }
        }
        return FloatArray(256) { i ->
            val x = i / 255f
            var k = 0
            while (k < n - 2 && x > xs[k + 1]) k++
            val h = (xs[k + 1] - xs[k]).coerceAtLeast(1e-4f)
            val t = ((x - xs[k]) / h).coerceIn(0f, 1f)
            val t2 = t * t; val t3 = t2 * t
            (( 2 * t3 - 3 * t2 + 1) * ys[k] + (t3 - 2 * t2 + t) * h * m[k] + (-2 * t3 + 3 * t2) * ys[k + 1] + (t3 - t2) * h * m[k + 1]).coerceIn(0f, 1f)
        }
    }

    /** The curves as one 256-step table per channel (RGB first, then the channel's own), as RGBA bytes. */
    fun lut(a: Adjust): ByteArray {
        val all = curve(a.curves[CurveChannel.RGB].orEmpty())
        val r = curve(a.curves[CurveChannel.R].orEmpty())
        val g = curve(a.curves[CurveChannel.G].orEmpty())
        val b = curve(a.curves[CurveChannel.B].orEmpty())
        fun at(c: FloatArray, v: Float) = c[(v * 255f).toInt().coerceIn(0, 255)]
        val out = ByteArray(256 * 4)
        for (i in 0 until 256) {
            val v = all[i]
            out[i * 4] = (at(r, v) * 255f + 0.5f).toInt().toByte()
            out[i * 4 + 1] = (at(g, v) * 255f + 0.5f).toInt().toByte()
            out[i * 4 + 2] = (at(b, v) * 255f + 0.5f).toInt().toByte()
            out[i * 4 + 3] = 255.toByte()
        }
        return out
    }

    /** A curve point near ([x], [y]) on [pts] (within [reach]), its index; −1 = none. */
    fun pointNear(pts: List<CurvePoint>, x: Float, y: Float, reach: Float): Int =
        pts.indices.minByOrNull { abs(pts[it].x - x) + abs(pts[it].y - y) }?.takeIf { abs(pts[it].x - x) + abs(pts[it].y - y) <= reach } ?: -1

    // ---- saving -----------------------------------------------------------------------------

    fun toJson(a: Adjust): JSONObject {
        val o = JSONObject()
        fun put(k: String, v: Float) { if (v != 0f) o.put(k, v.toDouble()) }
        put("br", a.brightness); put("co", a.contrast); put("hi", a.highlights); put("sh", a.shadows); put("wh", a.whites); put("bl", a.blacks)
        put("cl", a.clarity); put("ex", a.exposure); put("sa", a.saturation); put("vi", a.vibrance); put("te", a.temperature); put("ti", a.tint)
        put("sp", a.sharpen); put("vg", a.vignette); put("fa", a.fade); put("no", a.noise)
        if (a.hsl.any { !it.plain }) o.put("hsl", JSONArray().apply { a.hsl.forEach { put(JSONArray().put(it.hue.toDouble()).put(it.sat.toDouble()).put(it.lum.toDouble())) } })
        fun wheel(k: String, w: ColourWheel) { if (!w.plain) o.put(k, JSONArray().put(w.hue.toDouble()).put(w.amount.toDouble()).put(w.lum.toDouble())) }
        wheel("ws", a.shadowWheel); wheel("wm", a.midWheel); wheel("wh2", a.highlightWheel)
        if (a.curved) o.put("cu", JSONObject().apply {
            a.curves.forEach { (ch, pts) -> if (pts.isNotEmpty()) put(ch.name, JSONArray().apply { pts.forEach { put(JSONArray().put(it.x.toDouble()).put(it.y.toDouble())) } }) }
        })
        return o
    }

    fun fromJson(o: JSONObject): Adjust {
        fun f(k: String) = o.optDouble(k, 0.0).toFloat()
        fun wheel(k: String) = o.optJSONArray(k)?.let { ColourWheel(it.optDouble(0).toFloat(), it.optDouble(1).toFloat(), it.optDouble(2).toFloat()) } ?: ColourWheel()
        val hsl = o.optJSONArray("hsl")?.let { a -> List(HslColour.entries.size) { i -> a.optJSONArray(i)?.let { HslShift(it.optDouble(0).toFloat(), it.optDouble(1).toFloat(), it.optDouble(2).toFloat()) } ?: HslShift() } } ?: Adjust.NO_HSL
        val curves = o.optJSONObject("cu")?.let { c ->
            CurveChannel.entries.mapNotNull { ch -> c.optJSONArray(ch.name)?.let { a -> ch to (0 until a.length()).map { i -> a.getJSONArray(i).let { p -> CurvePoint(p.optDouble(0).toFloat(), p.optDouble(1).toFloat()) } } } }.toMap()
        }.orEmpty()
        return Adjust(
            f("br"), f("co"), f("hi"), f("sh"), f("wh"), f("bl"), f("cl"), f("ex"), f("sa"), f("vi"), f("te"), f("ti"),
            hsl, f("sp"), f("vg"), f("fa"), f("no"), wheel("ws"), wheel("wm"), wheel("wh2"), curves,
        )
    }

    fun itemJson(a: AdjustItem): JSONObject = JSONObject().put("id", a.id).put("s", a.startMs).put("e", a.endMs).put("a", toJson(a.adjust)).put("hidden", a.hidden).put("name", a.name).put("whole", a.whole)
        .apply { if (a.keys.isNotEmpty()) put("keys", JSONArray().apply { a.keys.forEach { k -> put(JSONObject().put("at", k.atMs).put("a", toJson(k.adjust)).put("ease", k.ease.name)) } }) }

    fun itemFrom(o: JSONObject): AdjustItem = AdjustItem(
        o.getString("id"), o.getLong("s"), o.getLong("e"), o.optJSONObject("a")?.let(::fromJson) ?: Adjust(), o.optBoolean("hidden"), o.optString("name"), o.optBoolean("whole"),
        keys = o.optJSONArray("keys")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
                runCatching { a.getJSONObject(i).let { k -> AdjustKey(k.getLong("at"), fromJson(k.getJSONObject("a")), Ease.entries.firstOrNull { it.name == k.optString("ease") } ?: Ease.SMOOTH) } }.getOrNull()
            }
        }.orEmpty().sortedBy { it.atMs },
    )

    fun presetsJson(list: List<AdjustPreset>): String = JSONArray().apply { list.forEach { put(JSONObject().put("name", it.name).put("a", toJson(it.adjust))) } }.toString()

    fun presetsFrom(text: String?): List<AdjustPreset> = runCatching {
        val a = JSONArray(text ?: return emptyList())
        (0 until a.length()).map { i -> a.getJSONObject(i).let { AdjustPreset(it.getString("name"), fromJson(it.getJSONObject("a"))) } }
    }.getOrDefault(emptyList())
}
