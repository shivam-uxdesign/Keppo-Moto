package com.ridetrack.app.moments

import com.ridetrack.telemetry.moments.MicReport
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A clip's sound check: each mic's levels and clipping (null = that mic wasn't recorded). Kept as `<clip>.levels.json`. */
data class SoundCheck(val startMillis: Long, val voice: MicReport?, val engine: MicReport?) {
    companion object {
        fun file(clip: File) = File(clip.parentFile, clip.nameWithoutExtension + ".levels.json")

        fun write(clip: File, s: SoundCheck) = file(clip).writeText(toJson(s).toString())

        fun read(clip: File): SoundCheck? = runCatching { file(clip).takeIf { it.isFile }?.let { fromJson(JSONObject(it.readText())) } }.getOrNull()

        fun toJson(s: SoundCheck): JSONObject = JSONObject().put("start", s.startMillis).apply {
            s.voice?.let { put("voice", mic(it)) }
            s.engine?.let { put("engine", mic(it)) }
        }

        fun fromJson(o: JSONObject) = SoundCheck(o.optLong("start"), o.optJSONObject("voice")?.let(::report), o.optJSONObject("engine")?.let(::report))

        private fun mic(r: MicReport) = JSONObject()
            .put("peak", r.peakDbfs.toDouble()).put("avg", r.averageDbfs.toDouble()).put("samples", r.samples)
            .put("full", r.atFullScale).put("events", r.clippingEvents).put("perSecond", JSONArray(r.eventsPerSecond))
            .put("dropouts", r.dropouts).put("dropoutMs", r.dropoutMs).put("hot", r.hotSeconds).put("seconds", r.seconds)

        private fun report(o: JSONObject) = MicReport(
            o.optDouble("peak").toFloat(), o.optDouble("avg").toFloat(), o.optInt("samples"), o.optInt("full"), o.optInt("events"),
            o.optJSONArray("perSecond")?.let { a -> (0 until a.length()).map { a.optInt(it) } }.orEmpty(),
            o.optInt("dropouts"), o.optInt("dropoutMs"), o.optInt("hot"), o.optInt("seconds"),
        )
    }
}
