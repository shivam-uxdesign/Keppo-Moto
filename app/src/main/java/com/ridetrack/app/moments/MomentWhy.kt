package com.ridetrack.app.moments

import com.ridetrack.telemetry.model.RideEventType
import com.ridetrack.telemetry.moments.SpeechGate
import com.ridetrack.telemetry.moments.VoiceGate
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Why a clip started, in plain words for the moment viewer, with the numbers behind it for the
 * ride export; and, when it had only one mic, why. Stored with the moment ([encode]); clips
 * saved before this was kept are told from their source and types alone ([of]). Pure.
 */
data class MomentWhy(
    val starter: Starter,
    /** Talking: the highest readings while it started (dB over the background, 0..1, dB, dB). */
    val aboveDb: Float? = null,
    val voice: Float? = null,
    val liftDb: Float? = null,
    val highLiftDb: Float? = null,
    /** 0 calm .. 1 heavy wind, from the background and the speed. */
    val wind: Float? = null,
    /** The rules that counted ("voice", "lift", "high"). */
    val rules: Set<String> = emptySet(),
    val speedKmh: Float? = null,
    /** The voice gate: how crisp the helmet mic sounded, against the speed's bar (dB). */
    val crispDb: Float? = null,
    val barDb: Float? = null,
    /** Why there's no separate engine sound, when the receiver sent one mic on both sides; null = not so. */
    val oneMic: String? = null,
) {
    enum class Starter {
        /** The voice detector heard a voice. */
        VOICE,
        /** Only the two-mic checks: the helmet mic louder than the engine mic (could be wind). */
        VOICE_TWO_MIC,
        /** The helmet mic sounded crisp (speech's 1–4 kHz) for the speed, without the detector. */
        VOICE_CRISP,
        ENGINE_REV,
        MANUAL,
        GPS_LOST,
        /** A riding event (braking, lean, acceleration…). */
        EVENT,
    }

    /** True when the numbers behind it were recorded (newer clips). */
    val heard: Boolean get() = aboveDb != null || crispDb != null

    /** The numbers behind it, for the export: "voice 0.82 · +7 dB over wind · high +4 dB · wind 1.00 · rules voice+high". */
    fun numbers(): String = listOfNotNull(
        voice?.let { "voice ${"%.2f".format(Locale.US, it)}" },
        aboveDb?.let { "${signed(it)} dB over background" },
        liftDb?.let { "lift ${signed(it)} dB" },
        highLiftDb?.let { "high ${signed(it)} dB" },
        crispDb?.let { "crisp ${"%.1f".format(Locale.US, it)} dB" },
        barDb?.let { "bar ${"%.1f".format(Locale.US, it)} dB" },
        wind?.let { "wind ${"%.2f".format(Locale.US, it)}" },
        rules.takeIf { it.isNotEmpty() }?.let { "rules ${it.joinToString("+")}" },
        speedKmh?.let { "${it.roundToInt()} km/h" },
    ).joinToString(" · ")

    companion object {
        /** Talking started it: what the speech gate heard then. */
        fun voice(h: SpeechGate.Heard, speedKmh: Float?, wind: Float?): MomentWhy = MomentWhy(
            starter = if (SpeechGate.Rule.VOICE in h.rules) Starter.VOICE else Starter.VOICE_TWO_MIC,
            aboveDb = h.aboveDb,
            voice = h.voice,
            liftDb = h.liftDb,
            highLiftDb = h.highLiftDb,
            wind = wind,
            rules = h.rules.map { it.key }.toSet(),
            speedKmh = speedKmh,
        )

        /** Talking started it: what the voice gate heard then. */
        fun voice(h: VoiceGate.Heard, speedKmh: Float?, wind: Float?): MomentWhy = MomentWhy(
            starter = if (VoiceGate.Rule.VOICE in h.rules) Starter.VOICE else Starter.VOICE_CRISP,
            voice = h.voice,
            crispDb = h.crispDb,
            barDb = h.barDb,
            wind = wind,
            rules = h.rules.map { it.key }.toSet(),
            speedKmh = speedKmh,
        )

        /** The stored reason, or one told from the clip's source and types (older clips). */
        fun of(m: Moment): MomentWhy = m.why ?: MomentWhy(
            starter = when {
                m.source == MomentSource.MANUAL -> Starter.MANUAL
                m.source == MomentSource.GPS_LOST -> Starter.GPS_LOST
                m.types.firstOrNull() == RideEventType.VOICE -> Starter.VOICE
                m.types.firstOrNull() == RideEventType.ENGINE_REV -> Starter.ENGINE_REV
                else -> Starter.EVENT
            },
        )

        /**
         * One plain line for the moment viewer: "Your voice · clearly heard · 96 km/h". [speed] is
         * the speed already written in the rider's units; null for photos.
         */
        fun line(m: Moment, speed: String?): String? {
            if (m.kind == MomentKind.PHOTO) return null
            val w = of(m)
            val what = when (w.starter) {
                Starter.VOICE -> if (w.heard) "Your voice · clearly heard" else "Your voice"
                Starter.VOICE_TWO_MIC -> "Your voice? · helmet mic louder than engine mic, could be wind"
                Starter.VOICE_CRISP -> "Your voice · crisp on the helmet mic"
                Starter.ENGINE_REV -> "Engine rev"
                Starter.MANUAL -> "You pressed record"
                Starter.GPS_LOST -> "GPS lost"
                Starter.EVENT -> eventLabel(m.types.firstOrNull { it != RideEventType.VOICE && it != RideEventType.ENGINE_REV }) ?: return null
            }
            return listOfNotNull(what, speed).joinToString(" · ")
        }

        /** The same reason as one short word for the export's index: voice, voice?, engine rev, you, gps lost, braking… */
        fun key(m: Moment): String {
            val w = of(m)
            return when (w.starter) {
                Starter.VOICE -> "voice"
                Starter.VOICE_TWO_MIC -> "voice?"
                Starter.VOICE_CRISP -> "voice"
                Starter.ENGINE_REV -> "engine rev"
                Starter.MANUAL -> "you pressed record"
                Starter.GPS_LOST -> "gps lost"
                Starter.EVENT -> eventLabel(m.types.firstOrNull())?.lowercase(Locale.US) ?: "event"
            }
        }

        private fun eventLabel(t: RideEventType?): String? = when (t) {
            null -> null
            RideEventType.HARD_BRAKE -> "Hard braking"
            RideEventType.STRONG_ACCELERATION -> "Acceleration"
            RideEventType.SIGNIFICANT_LEAN -> "Lean"
            else -> t.name.lowercase(Locale.US).replace('_', ' ').replaceFirstChar { it.uppercase() }
        }

        private fun signed(v: Float) = (if (v >= 0) "+" else "") + v.roundToInt()

        fun encode(w: MomentWhy): String = listOfNotNull(
            "starter" to w.starter.name,
            w.aboveDb?.let { "above" to num(it) },
            w.voice?.let { "voice" to num(it) },
            w.liftDb?.let { "lift" to num(it) },
            w.highLiftDb?.let { "high" to num(it) },
            w.crispDb?.let { "crisp" to num(it) },
            w.barDb?.let { "bar" to num(it) },
            w.wind?.let { "wind" to num(it) },
            w.rules.takeIf { it.isNotEmpty() }?.let { "rules" to it.joinToString("+") },
            w.speedKmh?.let { "kmh" to num(it) },
            w.oneMic?.let { "mic" to it },
        ).joinToString(";") { (k, v) -> "$k=${esc(v)}" }

        fun decode(s: String): MomentWhy? {
            val map = s.split(';').mapNotNull { p ->
                val i = p.indexOf('=')
                if (i <= 0) null else p.substring(0, i) to unesc(p.substring(i + 1))
            }.toMap()
            val starter = Starter.entries.firstOrNull { it.name == map["starter"] } ?: return null
            return MomentWhy(
                starter = starter,
                aboveDb = map["above"]?.toFloatOrNull(),
                voice = map["voice"]?.toFloatOrNull(),
                liftDb = map["lift"]?.toFloatOrNull(),
                highLiftDb = map["high"]?.toFloatOrNull(),
                crispDb = map["crisp"]?.toFloatOrNull(),
                barDb = map["bar"]?.toFloatOrNull(),
                wind = map["wind"]?.toFloatOrNull(),
                rules = map["rules"]?.split('+')?.filter { it.isNotEmpty() }?.toSet() ?: emptySet(),
                speedKmh = map["kmh"]?.toFloatOrNull(),
                oneMic = map["mic"],
            )
        }

        private fun num(v: Float) = "%.2f".format(Locale.US, v)
        private fun esc(v: String) = v.replace("%", "%25").replace(";", "%3B").replace("=", "%3D")
        private fun unesc(v: String) = v.replace("%3D", "=").replace("%3B", ";").replace("%25", "%")
    }
}

/** This moment with its reason stored: [why] when talking started it, else told from its source and types. */
fun Moment.withWhy(why: MomentWhy?, speedMps: Double?, oneMic: String?): Moment {
    val base = why ?: MomentWhy.of(this)
    return copy(why = base.copy(speedKmh = base.speedKmh ?: speedMps?.let { (it * 3.6).toFloat() }, oneMic = oneMic))
}

/**
 * A clip's name in the ride export ("12-39-52 VOICE+ENGINE_REV"): its audio files, its line in
 * audio/index.csv and in moments.json, and the moments log all use it.
 */
fun Moment.exportName(zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String =
    "${EXPORT_TIME.format(java.time.Instant.ofEpochMilli(timeMillis).atZone(zone))} ${types.joinToString("+") { it.name }.ifEmpty { if (source == MomentSource.MANUAL) "MANUAL" else "CLIP" }}"

private val EXPORT_TIME = java.time.format.DateTimeFormatter.ofPattern("HH-mm-ss")
