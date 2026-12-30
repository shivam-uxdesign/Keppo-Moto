package com.ridetrack.app.studio

import org.json.JSONArray
import org.json.JSONObject

/** What Fix a sound does to a marked sound. */
enum class FixMode(val label: String) { KEEP("Keep"), LOWER("Lower"), FILL("Fill from around") }

/**
 * A sound marked in Fix a sound: [fromMs]..[toMs] of the sound's own file, [loHz]..[hiHz] of its
 * pitches; lowered by [db] or filled from the sound either side. [horn]: found by the app (else drawn).
 */
data class FixBox(
    val fromMs: Long,
    val toMs: Long,
    val loHz: Float,
    val hiHz: Float,
    val mode: FixMode = FixMode.LOWER,
    val db: Float = -18f,
    val horn: Boolean = false,
)

/** The 5-band EQ's bands: a low shelf, three bells, a high shelf. */
val EQ_BANDS_HZ = floatArrayOf(80f, 250f, 1_000f, 3_500f, 10_000f)

/** The EQ's ready-made curves (dB per band). */
enum class EqPreset(val label: String, val gains: List<Float>) {
    HELMET("Helmet voice", listOf(-6f, -3f, 0f, 4f, 2f)),
    CLEAR("Clear voice", listOf(-3f, -1f, 1f, 3f, 2f)),
    ENGINE("Engine weight", listOf(5f, 2f, 0f, -1f, 0f)),
    EXHAUST("Exhaust", listOf(3f, 3f, -1f, 2f, 0f)),
    PHONE("Phone mic", listOf(2f, 1f, 0f, -1f, -3f)),
}

/**
 * Audio FX on one sound: every row is the rider's, with its own switch, nothing automatic. Off
 * rows keep their settings, so switching back on is as it was. Time is the sound's own file time,
 * so trims, speed, splits and slips keep it.
 */
data class SoundFx(
    /** Clean: the mic's own recipe ([CleanSound]), [clean] 0..1 of it; Noise and Voice wait while it's on. */
    val cleanOn: Boolean = false,
    val clean: Float = 1f,
    /** This sound left as recorded when the Reel's Clean is on ("This clip: Original"). */
    val cleanSkip: Boolean = false,
    /** Noise: a noise print taken off, [noise] 0..1. [learnFrom]..[learnTo]: the quiet stretch it learnt from (file ms); null = the quietest part. */
    val noiseOn: Boolean = false,
    val noise: Float = 0.6f,
    val learnFrom: Long? = null,
    val learnTo: Long? = null,
    /** Wind: a low cut at [lowCutHz] (0 = off) and the gust tamer, [gust] 0..1. */
    val windOn: Boolean = false,
    val lowCutHz: Int = 120,
    val gust: Float = 0.5f,
    /** Voice ↔ Background: the voice and what's around it (the engine), each 0..1.5. */
    val voiceOn: Boolean = false,
    val voice: Float = 1f,
    val background: Float = 0.4f,
    /** EQ: dB per band ([EQ_BANDS_HZ]), −12..12. */
    val eqOn: Boolean = false,
    val eq: List<Float> = List(5) { 0f },
    /** Even out (compressor) and Soften S (de-esser), each 0..1. */
    val evenOn: Boolean = false,
    val even: Float = 0.5f,
    val deEssOn: Boolean = false,
    val deEss: Float = 0.5f,
    /** Fix a sound: horns and other sounds marked, each kept, lowered or filled. */
    val fixes: List<FixBox> = emptyList(),
) {
    /** Something changes the sound. */
    val active: Boolean get() = cleanOn || noiseOn || (windOn && (lowCutHz > 0 || gust > 0f)) || voiceOn || (eqOn && eq.any { it != 0f }) || (evenOn && even > 0f) || (deEssOn && deEss > 0f) || fixes.any { it.mode != FixMode.KEEP }

    /** Needs the prepared copy (worked out once per recording): noise, voice and fixes. */
    val prepared: Boolean get() = cleanOn || noiseOn || voiceOn || fixes.any { it.mode != FixMode.KEEP }

    /** What the prepared copy depends on (its cache key): the fixes and the noise print's stretch. */
    val preparedKey: String get() = buildString {
        append(learnFrom ?: -1).append('-').append(learnTo ?: -1)
        fixes.filter { it.mode != FixMode.KEEP }.forEach { f -> append('|').append(f.fromMs).append(',').append(f.toMs).append(',').append(f.loHz.toInt()).append(',').append(f.hiHz.toInt()).append(',').append(f.mode.ordinal).append(',').append(f.db.toInt()) }
    }

    /** Every row off, its settings kept. */
    fun allOff() = copy(cleanOn = false, noiseOn = false, windOn = false, voiceOn = false, eqOn = false, evenOn = false, deEssOn = false, fixes = fixes.map { it.copy(mode = FixMode.KEEP) })
}

/** Audio FX ↔ JSON, and copying it to every clip. Pure, unit-tested. */
object SoundFxJson {
    fun write(f: SoundFx): JSONObject = JSONObject()
        .put("cleanOn", f.cleanOn).put("clean", f.clean.toDouble()).put("cleanSkip", f.cleanSkip)
        .put("noiseOn", f.noiseOn).put("noise", f.noise.toDouble())
        .apply { f.learnFrom?.let { put("learnFrom", it) }; f.learnTo?.let { put("learnTo", it) } }
        .put("windOn", f.windOn).put("lowCut", f.lowCutHz).put("gust", f.gust.toDouble())
        .put("voiceOn", f.voiceOn).put("voice", f.voice.toDouble()).put("bg", f.background.toDouble())
        .put("eqOn", f.eqOn).put("eq", JSONArray(f.eq.map { it.toDouble() }))
        .put("evenOn", f.evenOn).put("even", f.even.toDouble())
        .put("deEssOn", f.deEssOn).put("deEss", f.deEss.toDouble())
        .put("fixes", JSONArray().apply {
            f.fixes.forEach { b -> put(JSONObject().put("from", b.fromMs).put("to", b.toMs).put("lo", b.loHz.toDouble()).put("hi", b.hiHz.toDouble()).put("mode", b.mode.name).put("db", b.db.toDouble()).put("horn", b.horn)) }
        })

    fun read(o: JSONObject?): SoundFx? = o?.let {
        runCatching {
            SoundFx(
                cleanOn = o.optBoolean("cleanOn"), clean = o.optDouble("clean", 1.0).toFloat().coerceIn(0f, 1f), cleanSkip = o.optBoolean("cleanSkip"),
                noiseOn = o.optBoolean("noiseOn"), noise = o.optDouble("noise", 0.6).toFloat().coerceIn(0f, 1f),
                learnFrom = if (o.has("learnFrom")) o.optLong("learnFrom") else null,
                learnTo = if (o.has("learnTo")) o.optLong("learnTo") else null,
                windOn = o.optBoolean("windOn"), lowCutHz = o.optInt("lowCut", 120).coerceIn(0, 400), gust = o.optDouble("gust", 0.5).toFloat().coerceIn(0f, 1f),
                voiceOn = o.optBoolean("voiceOn"), voice = o.optDouble("voice", 1.0).toFloat().coerceIn(0f, 1.5f), background = o.optDouble("bg", 0.4).toFloat().coerceIn(0f, 1.5f),
                eqOn = o.optBoolean("eqOn"),
                eq = o.optJSONArray("eq")?.let { a -> List(5) { k -> a.optDouble(k, 0.0).toFloat().coerceIn(-12f, 12f) } } ?: List(5) { 0f },
                evenOn = o.optBoolean("evenOn"), even = o.optDouble("even", 0.5).toFloat().coerceIn(0f, 1f),
                deEssOn = o.optBoolean("deEssOn"), deEss = o.optDouble("deEss", 0.5).toFloat().coerceIn(0f, 1f),
                fixes = o.optJSONArray("fixes")?.let { a ->
                    (0 until a.length()).mapNotNull { k ->
                        a.optJSONObject(k)?.let { b ->
                            FixBox(
                                b.optLong("from"), b.optLong("to"), b.optDouble("lo", 0.0).toFloat(), b.optDouble("hi", 24_000.0).toFloat(),
                                FixMode.entries.firstOrNull { it.name == b.optString("mode") } ?: FixMode.LOWER, b.optDouble("db", -18.0).toFloat(), b.optBoolean("horn"),
                            )
                        }
                    }
                }.orEmpty(),
            )
        }.getOrNull()
    }

    /**
     * [from]'s settings on every clip ("Every clip"): the rows and their values, not its own
     * fixes or noise print (those belong to its recording).
     */
    fun everyClip(plan: StudioPlan, from: SoundFx): StudioPlan = plan.copy(segments = plan.segments.map { sg ->
        if (sg is ClipSegment && !sg.tail && sg.still == null) sg.copy(fx = from.copy(fixes = sg.fx?.fixes.orEmpty(), learnFrom = sg.fx?.learnFrom, learnTo = sg.fx?.learnTo)) else sg
    })
}
