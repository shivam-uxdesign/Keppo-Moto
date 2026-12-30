package com.ridetrack.app.moments

import com.ridetrack.telemetry.moments.FlacEncoder
import com.ridetrack.telemetry.moments.LosslessTape
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Where [LosslessTape]'s stretches go: `sound/<wall ms it starts>.flac` in the ride's folder,
 * the helmet mic on the first channel and the engine mic on the second (one channel with one
 * mic). Encoded and written on a thread of its own, so the mic never waits for the disk.
 */
class LosslessFiles(private val dir: File, private val log: (String) -> Unit) {
    private val io = Executors.newSingleThreadExecutor { Thread(it, "moments-lossless").apply { priority = Thread.NORM_PRIORITY - 1 } }

    fun open(startMicros: Long, rate: Int, channels: Int): LosslessTape.Sink = FileSink(startMicros / 1000, rate, channels)

    /** Everything queued written (bounded), then the thread let go. */
    fun shutdown() {
        io.shutdown()
        runCatching { io.awaitTermination(20, TimeUnit.SECONDS) }
    }

    private inner class FileSink(startMillis: Long, private val rate: Int, private val channels: Int) : LosslessTape.Sink {
        private val file = File(File(dir, FOLDER).apply { mkdirs() }, "$startMillis.flac")
        private val enc = FlacEncoder(rate, channels)
        private val block = ShortArray(FlacEncoder.BLOCK * channels)
        private var inBlock = 0
        private var total = 0L
        private var out: RandomAccessFile? = null
        private var failed = false

        init {
            io.execute {
                if (dir.usableSpace < MIN_FREE_BYTES) {
                    failed = true
                    log("lossless sound skipped (${file.name}): storage almost full (${dir.usableSpace / 1_000_000} MB free)")
                    return@execute
                }
                runCatching { out = RandomAccessFile(file, "rw").apply { setLength(0); write(enc.header(0)) } }
                    .onFailure { fail(it) }
            }
        }

        override fun write(pcm: ShortArray, frames: Int) {
            io.execute {
                if (failed) return@execute
                runCatching {
                    var i = 0
                    while (i < frames) {
                        val m = minOf(frames - i, FlacEncoder.BLOCK - inBlock)
                        System.arraycopy(pcm, i * channels, block, inBlock * channels, m * channels)
                        inBlock += m
                        i += m
                        if (inBlock == FlacEncoder.BLOCK) flush()
                    }
                }.onFailure { fail(it) }
            }
        }

        private fun flush() {
            if (inBlock == 0) return
            out?.write(enc.frame(block, inBlock))
            total += inBlock
            inBlock = 0
        }

        override fun close() {
            io.execute {
                if (failed) return@execute
                runCatching {
                    flush()
                    out?.let { f -> f.seek(0); f.write(enc.header(total)); f.close() }
                    out = null
                    val s = total.toDouble() / rate
                    log("lossless sound kept: $FOLDER/${file.name} (${"%.1f".format(java.util.Locale.US, s)} s, ${if (channels == 2) "both mics" else "one mic"}, ${rate / 1000.0} kHz, ${file.length() / 1024} KB)")
                }.onFailure { fail(it) }
            }
        }

        private fun fail(e: Throwable) {
            if (failed) return
            failed = true
            runCatching { out?.close() }
            out = null
            log("lossless sound couldn't be written (${file.name}): ${e.message}")
        }
    }

    companion object {
        const val FOLDER = "sound"

        /** A FLAC file's (rate, channels, total frames; 0 = not known) from its STREAMINFO. */
        fun info(f: File): Triple<Int, Int, Long>? = runCatching {
            val b = ByteArray(26)
            java.io.FileInputStream(f).use { if (it.read(b) != 26) return null }
            if (String(b, 0, 4, Charsets.US_ASCII) != "fLaC") return null
            var v = 0L
            for (k in 18 until 26) v = (v shl 8) or (b[k].toLong() and 0xFF)
            Triple((v ushr 44).toInt(), ((v ushr 41) and 7).toInt() + 1, v and 0xF_FFFF_FFFFL)
        }.getOrNull()

        /** A lossless stretch's (start, end) wall ms from its name and header; end unknown = a day on. */
        fun span(f: File): Pair<Long, Long>? {
            val start = f.nameWithoutExtension.toLongOrNull() ?: return null
            val (rate, _, total) = info(f) ?: return start to start + DAY
            return start to if (total > 0 && rate > 0) start + total * 1000 / rate else start + DAY
        }

        /**
         * The stretches no video uses any more: [files]' (name, start, end) against the videos'
         * (start, end) wall ms (those in Recently deleted count: they can come back). A stretch
         * any video touches stays whole. Pure.
         */
        fun unused(files: List<Triple<String, Long, Long>>, videos: List<Pair<Long, Long>>): List<String> =
            files.filter { (_, a, b) -> videos.none { (s, e) -> s - MARGIN_MS < b && e + MARGIN_MS > a } }.map { it.first }

        /** Deletes [dir]'s lossless stretches that none of [videos] uses. Returns how many went. */
        fun prune(dir: File, videos: List<Pair<Long, Long>>): Int {
            val folder = File(dir, FOLDER)
            val files = folder.listFiles { f -> f.extension == "flac" }.orEmpty().mapNotNull { f -> span(f)?.let { (a, b) -> Triple(f.name, a, b) } }
            return unused(files, videos).count { File(folder, it).delete() }
        }

        private const val DAY = 86_400_000L
        private const val MARGIN_MS = 2_000L
        /** Below this free, no lossless sound: the videos come first. */
        private const val MIN_FREE_BYTES = 800_000_000L
    }
}
