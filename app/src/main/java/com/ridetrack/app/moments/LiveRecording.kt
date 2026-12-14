package com.ridetrack.app.moments

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import com.ridetrack.telemetry.moments.EncodedSample
import com.ridetrack.telemetry.moments.LiveTimeline
import com.ridetrack.telemetry.moments.RollingBuffer
import java.io.File
import java.nio.ByteBuffer

/**
 * A video written to disk while it's filmed, so it can run for minutes (the clip buffer
 * only holds ~45 s). Fed the buffered lead-in first, then every new encoded sample.
 * Pausing leaves no gap in the file. Thread-safe: encoders write from their own threads.
 *
 * The disk writes happen on this recording's own thread, in the order they were handed in:
 * [seed], [write] and [writeEngine] only queue. They're called inside the clip buffer's lock,
 * which the mic needs for every sound frame; writing to disk there made the mic wait, and with
 * both cameras writing at once it waited past its own buffer (14 Dec: 44 s of sound lost in an
 * hour, holes in 13 videos).
 */
class LiveRecording(
    val file: File,
    videoFormat: MediaFormat,
    audioFormat: MediaFormat?,
    rotationDegrees: Int,
    /** The engine mic's format (two mics): its sound goes beside the video as `<clip>.engine.m4a`, in step. */
    engineFormat: MediaFormat? = null,
) {
    private val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val timeline = LiveTimeline()
    private val info = MediaCodec.BufferInfo()
    private val videoTrack: Int
    private val audioTrack: Int
    private var closed = false
    private var wroteVideo = false
    /** Queued and not yet on disk (for the log). */
    private val pending = java.util.concurrent.atomic.AtomicInteger()
    private val queue = java.util.concurrent.LinkedBlockingQueue<() -> Unit>()
    @Volatile private var finishing = false
    private val writer = Thread({
        try {
            while (true) {
                val job = queue.take()
                job()
                pending.decrementAndGet()
                if (job === STOP) break
            }
        } catch (_: InterruptedException) {
        }
    }, "live-recording").apply { start() }

    private fun later(job: () -> Unit) {
        if (finishing) return
        pending.incrementAndGet()
        queue.put(job)
    }

    /** The most writes waiting for the disk at once (for the log). */
    @Volatile var mostQueued: Int = 0
        private set

    /** The engine mic's own file, written alongside on the same timeline. */
    val engineFile: File = File(file.parentFile, file.nameWithoutExtension + ".engine.m4a")
    private val engineMuxer: MediaMuxer? = engineFormat?.let { f ->
        runCatching { MediaMuxer(engineFile.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { it.addTrack(f); it.start() } }.getOrNull()
    }
    private var wroteEngine = false
    private val engineInfo = MediaCodec.BufferInfo()
    private val coverage = com.ridetrack.telemetry.moments.SoundCoverage()

    /** Where the sound starts and ends against the picture, and its holes, for the log. */
    @Synchronized fun soundSummary(): String = coverage.summary()

    /** Whether the engine mic is being recorded with this video. */
    val recordsEngine: Boolean get() = engineMuxer != null

    /** Wall time of the first frame in the file. */
    @Volatile var firstFrameMillis: Long? = null
        private set

    /** A write failed (disk full, bad sample); the file is finished at the next stop. */
    @Volatile var failed: Throwable? = null
        private set

    init {
        muxer.setOrientationHint(((rotationDegrees % 360) + 360) % 360)
        videoTrack = muxer.addTrack(videoFormat)
        audioTrack = audioFormat?.let { muxer.addTrack(it) } ?: -1
        muxer.start()
    }

    /** The buffered lead-in, in time order. */
    fun seed(video: List<EncodedSample>, audio: List<EncodedSample>) {
        // Known at once: the other camera's video starts from here.
        if (firstFrameMillis == null) video.firstOrNull()?.let { firstFrameMillis = it.wallMicros / 1000 }
        val all = RollingBuffer.interleave(video, audio)
        later { all.forEach { (isVideo, s) -> writeNow(isVideo, s) } }
    }

    fun write(isVideo: Boolean, s: EncodedSample) {
        later { writeNow(isVideo, s) }
        val q = pending.get()
        if (q > mostQueued) mostQueued = q
    }

    @Synchronized
    private fun writeNow(isVideo: Boolean, s: EncodedSample) {
        if (closed || failed != null) return
        val pts = if (isVideo) timeline.video(s.wallMicros, s.keyFrame) else if (audioTrack >= 0) timeline.audio(s.wallMicros) else null
        if (pts == null) return
        if (isVideo && firstFrameMillis == null) firstFrameMillis = s.wallMicros / 1000
        if (isVideo) coverage.onVideo(pts) else coverage.onSound(pts)
        info.set(0, s.data.size, pts, if (s.keyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
        try {
            muxer.writeSampleData(if (isVideo) videoTrack else audioTrack, ByteBuffer.wrap(s.data), info)
            if (isVideo) wroteVideo = true
        } catch (e: Exception) {
            failed = e
        }
    }

    /** One engine-mic sample (from the buffer's lead-in, then live). */
    fun writeEngine(s: EncodedSample) = later { writeEngineNow(s) }

    @Synchronized
    private fun writeEngineNow(s: EncodedSample) {
        val m = engineMuxer ?: return
        if (closed) return
        val pts = timeline.extra(s.wallMicros) ?: return
        engineInfo.set(0, s.data.size, pts, MediaCodec.BUFFER_FLAG_KEY_FRAME)
        runCatching { m.writeSampleData(0, ByteBuffer.wrap(s.data), engineInfo); wroteEngine = true }
    }

    fun pause() = later { synchronized(this) { timeline.pause() } }

    fun resume() = later { synchronized(this) { timeline.resume() } }

    /**
     * Writes what's still queued, then closes the file; its length in ms, or null (and no file)
     * when no video got in. Waits for the disk (call it off the mic's and the cameras' threads).
     */
    fun finish(): Long? {
        if (!finishing) {
            later(STOP)
            finishing = true
        }
        writer.join(FINISH_WAIT_MILLIS)
        return close()
    }

    @Synchronized
    private fun close(): Long? {
        if (closed) return null
        closed = true
        val ok = wroteVideo && runCatching { muxer.stop() }.isSuccess
        runCatching { muxer.release() }
        engineMuxer?.let { m ->
            val engineOk = ok && wroteEngine && runCatching { m.stop() }.isSuccess
            runCatching { m.release() }
            if (!engineOk) engineFile.delete()
        }
        if (!ok) {
            file.delete()
            return null
        }
        return timeline.lengthMicros / 1000
    }

    private companion object {
        val STOP: () -> Unit = {}
        /** Long enough for a slow card to take a 45 s lead-in; a stuck disk doesn't hold the ride up longer. */
        const val FINISH_WAIT_MILLIS = 20_000L
    }
}
