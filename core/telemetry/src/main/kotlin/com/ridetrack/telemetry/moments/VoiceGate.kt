package com.ridetrack.telemetry.moments

/**
 * "The rider is talking, singing or laughing", for Film when I speak (14 Dec 2026).
 *
 * A voice puts a crisp layer on the sound (1–4 kHz); wind is a deep roar with little of it. So a
 * chunk counts when the helmet mic's crisp band stands close enough to its whole-band level
 * ([crispDb] = 1–4 kHz level − whole-band level), or when the voice detector hears a voice. How
 * close it must be comes from the speed ([barDb]), in 10 km/h bands: fast, wind roars but isn't
 * crisp, so a little crispness is the rider; slow, horns, traffic and idle are crisp too, so the
 * bar is higher (and the voice detector, which works without wind, does more of the work).
 *
 * The bands (15 Dec 2026) were fit by replaying the 13, 14 and 15 Dec rides against the rider's
 * marks: each as high as it goes while every marked stretch of talk is still filmed, and never
 * higher than a slower band (wind only grows with speed). 0–30 km/h are at that limit; 90–100
 * had no ride data and copies 80–90.
 *
 * Measured on the rider's own marks (13 and 14 Dec rides, talking, singing and laughing from
 * 0 to 88 km/h): silence at 45 km/h and up stayed under −11.5 dB nine times in ten; voice sat
 * around −1…−8 dB. Replayed with this gate, every marked stretch of voice on both rides was
 * filmed, singing at 48–80 km/h included (the old gate: none of it), and 6–13% of the silence
 * that a video could have left out was filmed.
 *
 * Silent chunks (a call holding the mic, a receiver dropout: [SILENT_DB] and under) never count,
 * so a call can't start a video when it ends. The helmet-vs-engine checks don't count either:
 * at speed the engine mic can be the louder one.
 *
 * When the rider's voice model runs ([VoiceModel], helmet mic alone, 21 Dec 2026) it alone
 * counts a chunk; the voice detector and the crisp check are what it replaced, kept for when
 * it can't run.
 *
 * Starts when at least [startFraction] of the last [windowMillis] counted (with that much heard);
 * keeps going while at least [keepFraction] of it does. Pure; fed with each chunk.
 */
class VoiceGate(
    private val windowMillis: Long = 1_000L,
    private val startFraction: Double = 0.6,
    private val keepFraction: Double = 0.15,
) {
    private class Chunk(val end: Long, val len: Long, val rules: Set<Rule>, val voice: Float, val crispDb: Float?, val barDb: Float)

    private val recent = ArrayDeque<Chunk>()

    enum class Rule(val key: String) {
        /** The voice detector heard a voice (works best slow, without wind). */
        VOICE("voice"),
        /** The helmet mic's crisp band stood out for the speed (works in wind). */
        CRISP("crisp"),
        /** The rider's voice model heard them (VoiceModel, helmet mic alone). When it runs, it alone decides. */
        MODEL("model"),
    }

    /** What was heard as talking started: the rules that counted, the most voice-like, the crispest and the bar then. */
    data class Heard(val rules: Set<Rule>, val voice: Float, val crispDb: Float?, val barDb: Float)

    var speaking: Boolean = false
        private set

    /** When the rider was last heard while speaking (the chunk's time). */
    var lastSpeechMillis: Long? = null
        private set

    /** The rules that counted the last chunk (empty = it didn't count). */
    var lastRules: Set<Rule> = emptySet()
        private set

    /** The bar the last chunk was held to (dB), for the log and the meter. */
    var lastBarDb: Float = barDb(null)
        private set

    /** How much of the last [windowMillis] counted (0..1): the HUD meter fills with it. */
    var share: Float = 0f
        private set

    /** The share that starts filming, or that keeps it going once it has started (for the meter's mark). */
    val shareNeeded: Float get() = (if (speaking) keepFraction else startFraction).toFloat()

    /** How long of the last second counted when speaking last started (for the log). */
    var sustainedMillis: Long = 0
        private set

    var startHeard: Heard? = null
        private set

    /**
     * One chunk. [voice]: the voice detector (0..1; 0 when none). [crispDb]: the helmet mic's crisp
     * band minus its whole-band level (null when not measured). [levelDb]: the helmet mic's
     * whole-band level (dBFS). [speedKmh]: null without GPS (taken as slow). [shiftDb]: the rider's
     * sensitivity, added to the bar (negative = more sensitive).
     */
    fun onLevel(
        timeMillis: Long,
        chunkMillis: Long,
        voice: Float,
        crispDb: Float?,
        levelDb: Float,
        speedKmh: Float?,
        shiftDb: Float = 0f,
        /** The rider's voice model (0..1); null when it isn't running (then the voice detector and crisp check decide). */
        model: Float? = null,
    ): Boolean {
        val bar = barDb(speedKmh) + shiftDb
        lastBarDb = bar
        lastRules = rules(voice, crispDb, bar, levelDb, model)
        recent.addLast(Chunk(timeMillis, chunkMillis, lastRules, voice, crispDb, bar))
        while (recent.isNotEmpty() && timeMillis - recent.first().end >= windowMillis) recent.removeFirst()
        val heardMillis = recent.sumOf { it.len }
        val loudMillis = recent.filter { it.rules.isNotEmpty() }.sumOf { it.len }
        share = (loudMillis.toFloat() / windowMillis).coerceIn(0f, 1f)
        val was = speaking
        speaking = if (was) {
            loudMillis >= keepFraction * windowMillis
        } else {
            heardMillis >= FULL * windowMillis && loudMillis >= startFraction * windowMillis
        }
        if (speaking && !was) {
            sustainedMillis = loudMillis
            val l = recent.filter { it.rules.isNotEmpty() }
            startHeard = Heard(
                rules = l.flatMap { it.rules }.toSet(),
                voice = l.maxOf { it.voice },
                crispDb = l.mapNotNull { it.crispDb }.maxOrNull(),
                barDb = bar,
            )
        }
        if (speaking && lastRules.isNotEmpty()) lastSpeechMillis = timeMillis
        return speaking
    }

    fun reset() {
        recent.clear()
        speaking = false
        lastSpeechMillis = null
        lastRules = emptySet()
        share = 0f
        startHeard = null
    }

    companion object {
        /** At or under this the mic hears nothing (a call has it, the receiver dropped out): never talking. */
        const val SILENT_DB = -80f
        /** Silero's own default. */
        const val VOICE_MIN = 0.5f
        /** Each band's middle (km/h): 0–10, 10–20 … 90–100. */
        private val BAND_KMH = floatArrayOf(5f, 15f, 25f, 35f, 45f, 55f, 65f, 75f, 85f, 95f)
        /** Each band's crisp bar (dB). */
        val BAND_BAR_DB = floatArrayOf(-4.5f, -5f, -6.3f, -6.5f, -6.7f, -7.5f, -7.5f, -7.5f, -8f, -8f)
        /** The window must be this full before a start: the first chunks of a ride (or after a reset) can't start on their own. */
        private const val FULL = 0.9

        /**
         * The crisp bar at [speedKmh] (dB), from its band; between two bands' middles it glides
         * in a straight line, so riding across a band's edge doesn't jump. No speed = stopped.
         */
        fun barDb(speedKmh: Float?): Float {
            val v = speedKmh ?: 0f
            if (v <= BAND_KMH.first()) return BAND_BAR_DB.first()
            if (v >= BAND_KMH.last()) return BAND_BAR_DB.last()
            val i = BAND_KMH.indexOfLast { it <= v }
            val x = (v - BAND_KMH[i]) / (BAND_KMH[i + 1] - BAND_KMH[i])
            return BAND_BAR_DB[i] + (BAND_BAR_DB[i + 1] - BAND_BAR_DB[i]) * x
        }

        /** The helmet mic's crisp band against its whole band (dB), from the two levels (dBFS). */
        fun crispDb(highDb: Float, levelDb: Float): Float? = if (levelDb <= SILENT_DB) null else highDb - levelDb

        /** Which rules count a chunk: none when the mic is silent. */
        fun rules(voice: Float, crispDb: Float?, barDb: Float, levelDb: Float, model: Float? = null): Set<Rule> {
            if (levelDb <= SILENT_DB) return emptySet()
            // The voice model replaces the two old checks (21 Dec 2026): 131–134 of 139 marked
            // talks against 123, 11–12 starts with no talk against 68.
            if (model != null) return if (model >= VoiceModel.TALK_MIN) setOf(Rule.MODEL) else emptySet()
            return buildSet {
                if (voice >= VOICE_MIN) add(Rule.VOICE)
                if (crispDb != null && crispDb >= barDb) add(Rule.CRISP)
            }
        }
    }
}
