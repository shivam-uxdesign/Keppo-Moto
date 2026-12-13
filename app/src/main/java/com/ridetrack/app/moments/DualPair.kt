package com.ridetrack.app.moments

import org.json.JSONObject
import java.io.File

/**
 * The second camera of a moment filmed from both cameras. The main file stays as it always
 * was (picture and sound); the other camera's picture sits beside it as `<clip>.pair.mp4`
 * (no sound) or `<photo>.pair.jpg`, with `<clip>.pair.json` saying which camera it is and
 * how it lines up: the pair's frame at main time t is at t - [Info.offsetMillis].
 */
object DualPair {
    data class Info(
        /** "back" or "front". */
        val camera: String,
        /** When the pair's first frame was filmed, against the main file's first frame (ms; negative = earlier). */
        val offsetMillis: Long,
    ) {
        /** Where in the pair to be when the main file is at [mainMillis]. */
        fun pairAt(mainMillis: Long): Long = (mainMillis - offsetMillis).coerceAtLeast(0)
    }

    fun file(main: File, clip: Boolean): File = File(main.parentFile, main.nameWithoutExtension + if (clip) ".pair.mp4" else ".pair.jpg")

    fun infoFile(main: File): File = File(main.parentFile, main.nameWithoutExtension + ".pair.json")

    fun encode(i: Info): String = JSONObject().put("camera", i.camera).put("offsetMs", i.offsetMillis).toString()

    fun decode(text: String): Info? = runCatching {
        val o = JSONObject(text)
        Info(o.optString("camera", "back").ifEmpty { "back" }, o.optLong("offsetMs", 0))
    }.getOrNull()

    /** The pair's info; a pair without one is the other camera, in step. */
    fun read(main: File, mainCamera: String?): Info? {
        val f = infoFile(main)
        val other = if (mainCamera == "back") "front" else "back"
        if (!f.isFile) return Info(other, 0)
        return decode(f.readText()) ?: Info(other, 0)
    }

    fun write(main: File, i: Info) = infoFile(main).writeText(encode(i))
}
