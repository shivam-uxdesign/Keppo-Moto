package com.ridetrack.app.studio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * A moment's two mics mixed as its [MomentSoundSettings] say: each mic's level, the engine
 * dipped while you talk, the fades, and a limiter so nothing distorts. Pure, unit-tested.
 */
object MomentMix {
    private const val FRAME_MS = 50
    /** Talk: louder than this and than the quiet floor plus [OVER_FLOOR_DB]. */
    private const val MIN_DB = -42.0
    private const val OVER_FLOOR_DB = 12.0
    /** Gaps shorter than this inside talk are kept as talk; bursts shorter than [MIN_TALK_MS] aren't talk. */
    private const val JOIN_MS = 300L
    private const val MIN_TALK_MS = 200L

    /** Where you talk in [voice] (best on the cleaned voice, whose background is down), in ms. */
    fun talk(voice: FloatArray, rate: Int): List<LongRange> {
        val n = rate * FRAME_MS / 1000
        if (n <= 0 || voice.size < n) return emptyList()
        val db = DoubleArray(voice.size / n) { k ->
            var s = 0.0
            for (i in k * n until (k + 1) * n) s += voice[i].toDouble() * voice[i]
            10 * log10(max(s / n, 1e-12))
        }
        // The quiet floor: the 20th percentile of the frames.
        val floor = db.sorted()[db.size / 5]
        val thr = max(MIN_DB, floor + OVER_FLOOR_DB)
        val out = ArrayList<LongRange>()
        var start = -1L
        var last = -1L
        for (k in db.indices) {
            if (db[k] < thr) continue
            val ms = k.toLong() * FRAME_MS
            if (start >= 0 && ms - last <= JOIN_MS) { last = ms + FRAME_MS; continue }
            if (start >= 0 && last - start >= MIN_TALK_MS) out += start until last
            start = ms; last = ms + FRAME_MS
        }
        if (start >= 0 && last - start >= MIN_TALK_MS) out += start until last
        return out
    }

    /**
     * [voice] and [engine] (same rate, the engine cut or padded to the voice) mixed at their levels
     * and volume lines, the engine dipped by [MomentSoundSettings.duckDb] inside [talk], faded,
     * brought to −14 LUFS when [level], then limited.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun mix(voice: FloatArray, engine: FloatArray?, rate: Int, s: MomentSoundSettings, talk: List<LongRange>, level: Boolean = true): FloatArray {
        val lengthMs = voice.size * 1000L / rate
        val duck = if (s.duck && engine != null && talk.isNotEmpty()) GainProcessor.ducking(talk, SoundLines.duckLevelOf(s.duckDb), SoundLines.DUCK_IN_MS, s.duckSpeed.backMs) else null
        val fade = { ms: Long ->
            val a = if (s.fadeInMs > 0) (ms.toFloat() / s.fadeInMs).coerceIn(0f, 1f) else 1f
            val b = if (s.fadeOutMs > 0) ((lengthMs - ms).toFloat() / s.fadeOutMs).coerceIn(0f, 1f) else 1f
            FadeShape.SMOOTH.of(minOf(a, b))
        }
        val raw = FloatArray(voice.size) { i ->
            val ms = i * 1000L / rate
            var y = voice[i] * s.voice * VolumeCurve.at(s.voiceLine, ms)
            if (engine != null && i < engine.size) y += engine[i] * s.engine * VolumeCurve.at(s.engineLine, ms) * (duck?.invoke(ms * 1000) ?: 1f)
            y * fade(ms)
        }
        // Every shared or saved video at Instagram's loudness (−14 LUFS, as Studio's Ready for Reels), then limited.
        val gain = if (level) Math.pow(10.0, LoudnessMeter.gainFor(lufs(raw, rate)) / 20).toFloat() else 1f
        val lim = Limiter(rate)
        return FloatArray(raw.size) { lim.process((raw[it] * gain).toDouble()).toFloat() }
    }

    /** [x]'s loudness as it's kept (the same sound on both sides). */
    fun lufs(x: FloatArray, rate: Int): Double {
        val m = LoudnessMeter(rate, 2)
        val f = DoubleArray(2)
        for (v in x) { f[0] = v.toDouble(); f[1] = f[0]; m.add(f) }
        return m.lufs()
    }

    /** RMS of [x] in dBFS (for tests and the status line). */
    fun rmsDb(x: FloatArray): Double {
        if (x.isEmpty()) return -120.0
        var s = 0.0
        for (v in x) s += v.toDouble() * v
        return 20 * log10(max(sqrt(s / x.size), 1e-6))
    }
}

/**
 * Makes a moment's sound file (both mics, cleaned and mixed as its settings say) for the moment
 * viewer to play and for sharing and saving, kept in the cache by the clip and the settings. The
 * voice model's work is [PreparedSound]'s, kept between changes, so only the first one waits.
 */
@UnstableApi
object MomentSoundMix {
    private const val VERSION = 2

    /** What came out: the file, and where you talk (ms; empty when it came from the cache). */
    class Result(val file: File, val talk: List<LongRange>)

    private fun dir(context: Context) = File(context.cacheDir, "moment-sound").apply { mkdirs() }

    private fun stamp(f: File?) = f?.takeIf { it.isFile }?.let { "${it.path}:${it.length()}@${it.lastModified()}" }

    /** Already made for these settings: no work. */
    fun cached(context: Context, clip: File, engine: File?, s: MomentSoundSettings): File? =
        File(dir(context), key(clip, engine, s) + ".wav").takeIf { it.isFile && it.length() > 44 }

    private fun key(clip: File, engine: File?, s: MomentSoundSettings): String =
        MessageDigest.getInstance("SHA-1").digest(listOf(VERSION, stamp(clip), stamp(engine), MomentSoundJson.write(s).toString()).joinToString("|").toByteArray())
            .joinToString("") { "%02x".format(it) }.take(24)

    /**
     * The mixed sound, [progress] 0..1; null when the clip's sound can't be read or [cancelled]
     * (checked before anything is kept, so a half-done mix is never cached). Slow: off the main thread.
     */
    fun render(context: Context, clip: File, engine: File?, s: MomentSoundSettings, cancelled: () -> Boolean = { false }, progress: (Float) -> Unit = {}): Result? {
        val out = File(dir(context), key(clip, engine, s) + ".wav")
        if (out.isFile && out.length() > 44) return Result(out.also { it.setLastModified(System.currentTimeMillis()) }, emptyList())
        val lengthMs = lengthMs(clip) ?: return null
        val eng = engine?.takeIf { it.isFile && s.engine > 0f }
        val share = if (eng != null) 0.6f else 1f
        val (voice, rate) = mic(context, clip, lengthMs, s.voicePlay) { p -> progress(p * share) } ?: return null
        if (cancelled()) return null
        val talk = MomentMix.talk(voice, rate)
        val engineX = eng?.let { e ->
            mic(context, e, lengthMs, s.enginePlay) { p -> progress(share + (1 - share) * p) }?.let { (x, r) ->
                val noises = if (s.horns == HornMode.KEEP) emptyList() else EngineNoises.of(context, e)
                val treated = if (noises.isEmpty()) x else horns(x, r, noises, s.horns)
                val at = Resample.to(treated, r, rate)
                FloatArray(voice.size) { if (it < at.size) at[it] else 0f }
            }
        }
        if (cancelled()) return null
        writeWav(out, MomentMix.mix(voice, engineX, rate, s, talk), rate)
        prune(context, keep = out)
        progress(1f)
        return Result(out, talk)
    }

    /** One mic's sound as it plays: the prepared voice model's work if Clean or fixes need it, then its live rows. */
    private fun mic(context: Context, file: File, lengthMs: Long, fx: SoundFx, progress: (Float) -> Unit): Pair<FloatArray, Int>? {
        val uri = Uri.fromFile(file)
        val (x, rate) = PreparedSound.decode(context, uri, 0, lengthMs) ?: return null
        val n = (lengthMs * rate / 1000).toInt().coerceAtMost(x.size)
        val (from, to) = PreparedSound.range(0, lengthMs)
        val data = if (fx.prepared) PreparedSound.make(context, uri, from, to, fx, progress)?.takeIf { it.covers(fx) } else null
        val ch = FxChannel(fx, rate)
        val live = fx.active
        val y = FloatArray(n) { i ->
            val m = data?.let { d -> d.mono(fx, ((i.toLong() * d.rate / rate) - d.startMs * d.rate / 1000).toInt()) } ?: x[i]
            if (live) ch.process(m.toDouble()).toFloat() else m
        }
        return y to rate
    }

    /** The engine's horns and bumps treated as the rider chose, the way the Reel's engine track is. */
    private fun horns(x: FloatArray, rate: Int, noises: List<com.ridetrack.telemetry.moments.EngineNoise.Noise>, mode: HornMode): FloatArray {
        val p = EngineCleanProcessor(noises, noises.associate { it.startMs to mode.choice }, 0)
        p.configure(AudioProcessor.AudioFormat(rate, 1, C.ENCODING_PCM_FLOAT))
        p.flush()
        val buf = ByteBuffer.allocateDirect(x.size * 4).order(ByteOrder.nativeOrder())
        buf.asFloatBuffer().put(x)
        p.queueInput(buf)
        val o = p.output.order(ByteOrder.nativeOrder()).asFloatBuffer()
        return FloatArray(x.size) { if (it < o.limit()) o.get(it) else 0f }
    }

    private fun lengthMs(f: File): Long? {
        val r = MediaMetadataRetriever()
        return try { r.setDataSource(f.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 } } catch (e: Exception) { null } finally { runCatching { r.release() } }
    }

    /** 16-bit stereo (the mix on both sides), so it plays and muxes like the clip's own sound. */
    private fun writeWav(out: File, x: FloatArray, rate: Int) {
        val tmp = File(out.path + ".tmp")
        RandomAccessFile(tmp, "rw").use { f ->
            f.setLength(0)
            val data = x.size * 4
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
            h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(rate).putInt(rate * 4).putShort(4).putShort(16)
            h.put("data".toByteArray()).putInt(data)
            f.write(h.array())
            val body = ByteBuffer.allocate(data).order(ByteOrder.LITTLE_ENDIAN)
            for (v in x) { val s = (v * 32767f).toInt().coerceIn(-32768, 32767).toShort(); body.putShort(s).putShort(s) }
            f.write(body.array())
        }
        tmp.renameTo(out)
    }

    /** Room for a whole ride's videos cleaned after it (about 6 MB a 30 s video); the oldest go first. */
    const val CACHE_BYTES = 700L * 1024 * 1024

    private fun prune(context: Context, keep: File) {
        var total = 0L
        dir(context).listFiles()?.filter { it.name.endsWith(".wav") }?.sortedByDescending { if (it == keep) Long.MAX_VALUE else it.lastModified() }?.forEach { f ->
            total += f.length()
            if (total > CACHE_BYTES && f != keep) f.delete()
        }
    }
}
