package com.ridetrack.app.studio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock

/**
 * Can this phone read a clip? Decodes its sound and picture start to end, as making a Reel would.
 * Used only after an export failed on a decoder: a clip filmed while the phone was hot (640×480),
 * or cut short when Android closed the app, could stop every Reel it was in (crash reports, 30 Nov).
 */
object ClipProbe {
    /** False when a track can't be decoded. Slow (it decodes it all), so never on the screen's thread. */
    fun readable(context: Context, uri: Uri, budgetMs: Long = 20_000): Boolean {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(context, uri, null)
            (0 until ex.trackCount).all { t ->
                val f = ex.getTrackFormat(t)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mime.startsWith("audio/") && !mime.startsWith("video/")) true else decodes(ex, t, f, mime, budgetMs)
            }
        } catch (e: Exception) {
            false
        } finally {
            runCatching { ex.release() }
        }
    }

    private fun decodes(ex: MediaExtractor, track: Int, format: MediaFormat, mime: String, budgetMs: Long): Boolean {
        ex.selectTrack(track)
        ex.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val codec = try { MediaCodec.createDecoderByType(mime) } catch (e: Exception) { ex.unselectTrack(track); return false }
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            val end = SystemClock.elapsedRealtime() + budgetMs
            while (SystemClock.elapsedRealtime() < end) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val n = ex.readSampleData(codec.getInputBuffer(i) ?: return false, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o >= 0) {
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
            }
            // Out of time with no error: a long clip on a slow phone, not a broken one.
            return true
        } catch (e: Exception) {
            return false
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { ex.unselectTrack(track) }
        }
    }
}

/** [plan] without the clips of the [bad] moments (and their layers); null when no clip would be left. */
fun withoutClips(plan: StudioPlan, bad: Map<String, String>): StudioPlan? {
    if (bad.isEmpty()) return null
    val segments = plan.segments.filterNot { it is ClipSegment && it.bit.momentId in bad }
    if (segments.none { it is ClipSegment && !it.tail && !it.teaser }) return null
    return TimelineEdits.normalize(plan.copy(segments = segments, layers = plan.layers.filterNot { it.bit.momentId in bad }))
}
