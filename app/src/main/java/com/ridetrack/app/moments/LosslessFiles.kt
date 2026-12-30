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
        /** Below this free, no lossless sound: the videos come first. */
        private const val MIN_FREE_BYTES = 800_000_000L
    }
}
