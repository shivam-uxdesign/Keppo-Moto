package com.ridetrack.app.transcribe

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer

/** A clip's sound on its own (AAC in .m4a), a fraction of the video's size, to send for transcription. */
object ClipAudio {
    /** Writes the audio of [video] to [out]; false if the clip has no sound. */
    fun extract(video: File, out: File): Boolean = extract(out) { it.setDataSource(video.path) }

    /** The same for a video from the phone's gallery. */
    fun extract(context: Context, video: Uri, out: File): Boolean = extract(out) { it.setDataSource(context, video, null) }

    /** How long after the picture's first frame the sound starts in [video] (ms, 0 when together or unknown). */
    fun startOffsetMs(video: File): Long = startOffset { it.setDataSource(video.path) }

    fun startOffsetMs(context: Context, video: Uri): Long = startOffset { it.setDataSource(context, video, null) }

    private fun startOffset(open: (MediaExtractor) -> Unit): Long {
        fun firstOf(prefix: String): Long? {
            val ex = MediaExtractor()
            return try {
                open(ex)
                val t = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true } ?: return null
                ex.selectTrack(t)
                ex.sampleTime.takeIf { it >= 0 }
            } catch (_: Exception) { null } finally { ex.release() }
        }
        val a = firstOf("audio/") ?: return 0
        val v = firstOf("video/") ?: return 0
        return ((a - v) / 1000).coerceIn(0, 5_000)
    }

    private fun extract(out: File, open: (MediaExtractor) -> Unit): Boolean {
        val ex = MediaExtractor()
        try {
            open(ex)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: return false
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            val mux = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val dst = mux.addTrack(format)
                mux.start()
                val buf = ByteBuffer.allocate(256 * 1024)
                val info = MediaCodec.BufferInfo()
                // From the first sound, at 0: Gemini's times are then from the sound's start, which
                // [startOffsetMs] turns into the video's (the sound can start a little after the picture).
                var first = -1L
                while (true) {
                    val size = ex.readSampleData(buf, 0)
                    if (size < 0) break
                    if (first < 0) first = ex.sampleTime
                    info.set(0, size, (ex.sampleTime - first).coerceAtLeast(0), if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    mux.writeSampleData(dst, buf, info)
                    ex.advance()
                }
                mux.stop()
            } finally {
                runCatching { mux.release() }
            }
            return out.length() > 0
        } finally {
            ex.release()
        }
    }
}
