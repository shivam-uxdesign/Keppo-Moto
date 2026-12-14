package com.ridetrack.app.studio

import org.json.JSONArray
import org.json.JSONObject

/** The two hand-drawn level lines on the Reel's clock: the rider's voice and the engine. */
enum class SoundLine(val label: String, val kinds: Set<TrackKind>) {
    VOICE("Voice", setOf(TrackKind.CLIPS, TrackKind.VOICE_OVER, TrackKind.DETACHED)),
    ENGINE("Engine", setOf(TrackKind.ENGINE)),
    ;

    companion object {
        fun of(k: TrackKind): SoundLine? = entries.firstOrNull { k in it.kinds }
    }
}

/**
 * The Sound card's mix on top of each track's volume: the voice and engine lines (points in Reel
 * time, each easing to the next), each track's fade in at the Reel's start and out at its end,
 * and which tracks dip while the rider talks and how far. Pure, unit-tested.
 */
data class SoundShape(
    val lines: Map<SoundLine, List<VolumePoint>> = emptyMap(),
    val fadeIn: Map<TrackKind, Long> = emptyMap(),
    val fadeOut: Map<TrackKind, Long> = emptyMap(),
    /** The tracks that dip while the rider talks; null = as before (the song and the engine). */
    val ducked: Set<TrackKind>? = null,
    /** How far they dip (0..1 of their level); null = as before. */
    val duckLevel: Float? = null,
    /** How long they take to come back up after you stop talking (ms); null = as before (150 ms down and up). */
    val duckBackMs: Long? = null,
    /** Each voice-over take's own sound, by its file's name. */
    val takes: Map<String, TakeSound> = emptyMap(),
    /** The music track's own volume line (Reel time; empty = steady). */
    val musicLine: List<VolumePoint> = emptyList(),
    /** The Reel's music track deleted (kept, so Undo brings it back; it isn't played or saved into the video). */
    val musicOff: Boolean = false,
    /** Audio FX on the voice-over (every take) and on the music track. */
    val voiceFx: SoundFx? = null,
    val musicFx: SoundFx? = null,
    /** The whole Reel's loudness made ready for Reels (−14 LUFS), with a limiter so it never distorts. */
    val loudness: Boolean = false,
) {
    val empty: Boolean get() = this == SoundShape()
}

/**
 * A voice-over take's own sound: its level, fades at its own start and end, a volume line from its
 * start; [deleted] takes stay on disk until the Reel is saved, so Undo brings them back.
 */
data class TakeSound(
    val level: Float = 1f,
    val fadeInMs: Long = 0,
    val fadeOutMs: Long = 0,
    val curve: List<VolumePoint> = emptyList(),
    val deleted: Boolean = false,
)

object SoundLines {
    /** A fade at an item's own edges: 0 at its start or end, 1 once [inMs] / [outMs] in. */
    fun edge(localMs: Long, durMs: Long, inMs: Long, outMs: Long): Float {
        var f = 1f
        if (inMs > 0) f *= (localMs.toFloat() / inMs).coerceIn(0f, 1f)
        if (outMs > 0) f *= ((durMs - localMs).toFloat() / outMs).coerceIn(0f, 1f)
        return f
    }

    /** A take's level at [localMs] of it: level, line and its own fades. */
    fun take(t: TakeSound?, localMs: Long, durMs: Long): Float =
        if (t == null) 1f else t.level * VolumeCurve.at(t.curve, localMs) * edge(localMs, durMs, t.fadeInMs, t.fadeOutMs)

    /** [pts] with a point at [atMs] (one within [nearMs] replaced), sorted. */
    fun addTo(pts: List<VolumePoint>, atMs: Long, level: Float, nearMs: Long = 80): List<VolumePoint> =
        (pts.filter { kotlin.math.abs(it.atMs - atMs) > nearMs } + VolumePoint(atMs.coerceAtLeast(0), level.coerceIn(0f, 1.5f), Ease.SMOOTH)).sortedBy { it.atMs }

    /** Point [i] of [pts] moved, kept between its neighbours. */
    fun moveIn(pts: List<VolumePoint>, i: Int, atMs: Long, level: Float): List<VolumePoint> {
        if (i !in pts.indices) return pts
        val lo = pts.getOrNull(i - 1)?.atMs?.plus(20) ?: 0L
        val hi = pts.getOrNull(i + 1)?.atMs?.minus(20) ?: Long.MAX_VALUE
        return pts.mapIndexed { k, q -> if (k == i) q.copy(atMs = atMs.coerceIn(lo, maxOf(lo, hi)), level = level.coerceIn(0f, 1.5f)) else q }
    }

    fun deleteIn(pts: List<VolumePoint>, i: Int) = pts.filterIndexed { k, _ -> k != i }
    fun easeIn(pts: List<VolumePoint>, i: Int, e: Ease) = pts.mapIndexed { k, q -> if (k == i) q.copy(ease = e) else q }

    fun editTake(s: SoundShape, file: String, f: (TakeSound) -> TakeSound): SoundShape = s.copy(takes = s.takes + (file to f(s.takes[file] ?: TakeSound())))

    /** The tracks that dip while talking, before the rider chose. */
    val DUCKED_BEFORE = setOf(TrackKind.ENGINE, TrackKind.MUSIC)
    const val MAX_FADE_MS = 5_000L

    fun ducks(s: SoundShape, k: TrackKind): Boolean = k in (s.ducked ?: DUCKED_BEFORE)

    /** Track [k]'s level from the Sound card at [reelMs] of a [totalMs] Reel: its line and its fades. */
    fun level(s: SoundShape, k: TrackKind, reelMs: Long, totalMs: Long): Float {
        val line = SoundLine.of(k)?.let { s.lines[it] }?.takeIf { it.isNotEmpty() }?.let { VolumeCurve.at(it, reelMs) } ?: 1f
        val fin = s.fadeIn[k] ?: 0L
        val fout = s.fadeOut[k] ?: 0L
        var f = 1f
        if (fin > 0) f *= (reelMs.toFloat() / fin).coerceIn(0f, 1f)
        if (fout > 0) f *= ((totalMs - reelMs).toFloat() / fout).coerceIn(0f, 1f)
        return line * f
    }

    /**
     * Line [l] with a point at [atMs] (a point within [nearMs] is replaced): sorted, the new one
     * easing [ease] to the next. Its index in the result.
     */
    fun addPoint(s: SoundShape, l: SoundLine, atMs: Long, level: Float, nearMs: Long = 80, ease: Ease = Ease.SMOOTH): Pair<SoundShape, Int> {
        val pts = s.lines[l].orEmpty().filter { kotlin.math.abs(it.atMs - atMs) > nearMs }
        val p = VolumePoint(atMs.coerceAtLeast(0), level.coerceIn(0f, 1.5f), ease)
        val out = (pts + p).sortedBy { it.atMs }
        return s.copy(lines = s.lines + (l to out)) to out.indexOf(p)
    }

    /** Point [i] of line [l] moved to [atMs] and [level], kept between its neighbours. */
    fun movePoint(s: SoundShape, l: SoundLine, i: Int, atMs: Long, level: Float): SoundShape {
        val pts = s.lines[l].orEmpty()
        if (i !in pts.indices) return s
        val lo = pts.getOrNull(i - 1)?.atMs?.plus(20) ?: 0L
        val hi = pts.getOrNull(i + 1)?.atMs?.minus(20) ?: Long.MAX_VALUE
        val p = pts[i].copy(atMs = atMs.coerceIn(lo, maxOf(lo, hi)), level = level.coerceIn(0f, 1.5f))
        return s.copy(lines = s.lines + (l to pts.mapIndexed { k, q -> if (k == i) p else q }))
    }

    fun ease(s: SoundShape, l: SoundLine, i: Int, e: Ease): SoundShape =
        s.copy(lines = s.lines + (l to s.lines[l].orEmpty().mapIndexed { k, q -> if (k == i) q.copy(ease = e) else q }))

    fun deletePoint(s: SoundShape, l: SoundLine, i: Int): SoundShape {
        val left = s.lines[l].orEmpty().filterIndexed { k, _ -> k != i }
        return s.copy(lines = if (left.isEmpty()) s.lines - l else s.lines + (l to left))
    }

    /** [ms] pulled onto the nearest of [targets] within [reachMs]; the target, or null. */
    fun snap(ms: Long, targets: List<Long>, reachMs: Long): Long? = targets.minByOrNull { kotlin.math.abs(it - ms) }?.takeIf { kotlin.math.abs(it - ms) <= reachMs }

    /** Every ticked track's volume set to [v]. */
    fun volume(mix: TrackMix, kinds: Set<TrackKind>, v: Float): TrackMix = mix.copy(volumes = mix.volumes + kinds.associateWith { v.coerceIn(0f, 1.5f) })

    fun fades(s: SoundShape, kinds: Set<TrackKind>, inMs: Long?, outMs: Long?): SoundShape = s.copy(
        fadeIn = if (inMs == null) s.fadeIn else s.fadeIn + kinds.associateWith { inMs.coerceIn(0, MAX_FADE_MS) },
        fadeOut = if (outMs == null) s.fadeOut else s.fadeOut + kinds.associateWith { outMs.coerceIn(0, MAX_FADE_MS) },
    )

    /** How far the dip goes when none is chosen (0..1 of the track's level). */
    const val DUCK_LEVEL = 0.3f
    /** The dip's floor in dB: at or below it the track is silent while you talk. */
    const val DUCK_FLOOR_DB = -30f
    /** How fast the dip goes in once "Comes back" is chosen: quick, so it never clips your first word. */
    const val DUCK_IN_MS = 80L
    /** Before "Comes back" was chosen: 150 ms down and up. */
    const val DUCK_RAMP_BEFORE = 150L
    /** "Comes back": 100 ms (fast) .. 1 s (slow); 400 ms suggested. */
    val DUCK_BACK_MS = 100L..1_000L
    const val DUCK_BACK_SUGGESTED = 400L

    /** The dip's ramps, down and back up (ms). */
    fun duckRamps(s: SoundShape): Pair<Long, Long> =
        s.duckBackMs?.let { DUCK_IN_MS to it.coerceIn(DUCK_BACK_MS) } ?: (DUCK_RAMP_BEFORE to DUCK_RAMP_BEFORE)

    /** A dip level (0..1) in dB, [DUCK_FLOOR_DB] for silent. */
    fun duckDb(level: Float): Float = if (level <= 0f) DUCK_FLOOR_DB else (20 * kotlin.math.log10(level)).coerceIn(DUCK_FLOOR_DB, 0f)

    /** dB back to a dip level; [DUCK_FLOOR_DB] or below is silent. */
    fun duckLevelOf(db: Float): Float = if (db <= DUCK_FLOOR_DB) 0f else Math.pow(10.0, db.coerceAtMost(0f) / 20.0).toFloat()

    /** The ticked tracks dip while talking (or don't): the rest keep their choice. */
    fun duck(s: SoundShape, kinds: Set<TrackKind>, on: Boolean): SoundShape {
        val now = s.ducked ?: DUCKED_BEFORE
        return s.copy(ducked = if (on) now + kinds else now - kinds)
    }

    // ---- saving -----------------------------------------------------------------------------

    fun toJson(s: SoundShape): JSONObject = JSONObject().apply {
        if (s.lines.isNotEmpty()) put("lines", JSONObject().apply {
            s.lines.forEach { (l, pts) -> put(l.name, JSONArray().apply { pts.forEach { p -> put(JSONObject().put("at", p.atMs).put("l", p.level.toDouble()).put("e", p.ease.name)) } }) }
        })
        if (s.fadeIn.isNotEmpty()) put("in", JSONObject().apply { s.fadeIn.forEach { (k, v) -> put(k.name, v) } })
        if (s.fadeOut.isNotEmpty()) put("out", JSONObject().apply { s.fadeOut.forEach { (k, v) -> put(k.name, v) } })
        s.ducked?.let { d -> put("ducked", JSONArray(d.map { it.name })) }
        s.duckLevel?.let { put("duckLevel", it.toDouble()) }
        s.duckBackMs?.let { put("duckBack", it) }
        if (s.musicLine.isNotEmpty()) put("musicLine", points(s.musicLine))
        if (s.musicOff) put("musicOff", true)
        s.voiceFx?.let { put("voiceFx", SoundFxJson.write(it)) }
        s.musicFx?.let { put("musicFx", SoundFxJson.write(it)) }
        if (s.loudness) put("loudness", true)
        if (s.takes.isNotEmpty()) put("takes", JSONObject().apply {
            s.takes.forEach { (f, t) -> put(f, JSONObject().put("level", t.level.toDouble()).put("in", t.fadeInMs).put("out", t.fadeOutMs).put("curve", points(t.curve)).put("deleted", t.deleted)) }
        })
    }

    private fun points(pts: List<VolumePoint>) = JSONArray().apply { pts.forEach { p -> put(JSONObject().put("at", p.atMs).put("l", p.level.toDouble()).put("e", p.ease.name)) } }
    private fun readPoints(a: JSONArray?): List<VolumePoint> = a?.let { (0 until it.length()).map { i -> it.getJSONObject(i).let { p -> VolumePoint(p.getLong("at"), p.optDouble("l", 1.0).toFloat(), Ease.entries.firstOrNull { e -> e.name == p.optString("e") } ?: Ease.SMOOTH) } } }.orEmpty()

    fun fromJson(o: JSONObject?): SoundShape {
        if (o == null) return SoundShape()
        fun kinds(j: JSONObject?) = j?.let { m -> TrackKind.entries.filter { m.has(it.name) }.associateWith { m.getLong(it.name) } }.orEmpty()
        return SoundShape(
            lines = o.optJSONObject("lines")?.let { m ->
                SoundLine.entries.mapNotNull { l ->
                    m.optJSONArray(l.name)?.let { a ->
                        l to (0 until a.length()).map { i -> a.getJSONObject(i).let { p -> VolumePoint(p.getLong("at"), p.optDouble("l", 1.0).toFloat(), Ease.entries.firstOrNull { it.name == p.optString("e") } ?: Ease.SMOOTH) } }
                    }
                }.toMap()
            }.orEmpty(),
            fadeIn = kinds(o.optJSONObject("in")),
            fadeOut = kinds(o.optJSONObject("out")),
            ducked = o.optJSONArray("ducked")?.let { a -> (0 until a.length()).mapNotNull { i -> TrackKind.entries.firstOrNull { it.name == a.optString(i) } }.toSet() },
            duckLevel = if (o.has("duckLevel")) o.optDouble("duckLevel").toFloat() else null,
            duckBackMs = if (o.has("duckBack")) o.optLong("duckBack").coerceIn(DUCK_BACK_MS) else null,
            musicLine = readPoints(o.optJSONArray("musicLine")),
            musicOff = o.optBoolean("musicOff"),
            voiceFx = SoundFxJson.read(o.optJSONObject("voiceFx")),
            musicFx = SoundFxJson.read(o.optJSONObject("musicFx")),
            loudness = o.optBoolean("loudness"),
            takes = o.optJSONObject("takes")?.let { m ->
                m.keys().asSequence().associateWith { f ->
                    m.getJSONObject(f).let { t -> TakeSound(t.optDouble("level", 1.0).toFloat(), t.optLong("in"), t.optLong("out"), readPoints(t.optJSONArray("curve")), t.optBoolean("deleted")) }
                }
            }.orEmpty(),
        )
    }
}
