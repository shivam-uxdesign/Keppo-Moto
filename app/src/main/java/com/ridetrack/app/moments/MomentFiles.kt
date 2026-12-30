package com.ridetrack.app.moments

/**
 * The files of one moment besides its main file and thumbnail, by name, as they sit next to it:
 * the engine mic's sound, the other camera's video or photo and its offset, the layout of both
 * cameras, the "when you talked" marks, the caption lines and what Studio saw in it. Pictures
 * made for Reels (`.dual.mp4`, `.dual-…`) are left out: they're made again from these.
 * The backup keeps all of them, so a moment comes back whole. Pure.
 */
object MomentFiles {
    fun sidecars(fileName: String): List<String> {
        val stem = fileName.substringBeforeLast('.')
        val base = stem.removeSuffix(".dual")
        return listOf(
            "$base.engine.m4a",
            "$base.talk.csv",
            "$stem.pair.mp4",
            "$stem.pair.jpg",
            "$stem.pair.json",
            "$stem.layout.json",
            "$fileName.lines.json",
            "$fileName.seen.json",
            "$fileName.sound.json",
        ).distinct().filter { it != fileName }
    }

    /** All of a moment's own files by name: main, thumbnail, then [sidecars]. */
    fun all(fileName: String, thumbName: String?): List<String> = (listOfNotNull(fileName, thumbName) + sidecars(fileName)).distinct()

    enum class OnDrive { ALL, SOME, NONE }

    /**
     * How much of a moment is on Drive: [local] its files on the phone (name → bytes), [drive]
     * what the backup holds for its ride (name → bytes, live files only).
     */
    fun onDrive(local: Map<String, Long>, drive: Map<String, Long>): OnDrive {
        if (local.isEmpty()) return OnDrive.NONE
        val up = local.count { (n, size) -> drive[n] == size }
        return when (up) {
            local.size -> OnDrive.ALL
            0 -> OnDrive.NONE
            else -> OnDrive.SOME
        }
    }
}
