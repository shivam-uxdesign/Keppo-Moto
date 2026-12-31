package com.ridetrack.app.studio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest

/**
 * Audio FX's heavy part, worked out once per recording and kept in the cache: the sound with Fix
 * a sound's boxes done ("dry"), with its noise print taken off ("clean"), and its voice alone
 * ("voice", the DeepFilterNet model). The rider's amounts mix these as it plays ([mono]).
 */
object PreparedSound {
    private const val TAG = "PreparedSound"
    /** The part of a recording worked out: its used part, out to whole 5 s steps (small trims don't redo it). */
    private const val STEP_MS = 5_000L
    /** Clean's recipe, in its cache name: a new recipe works the sound out again. */
    private const val CLEAN_RECIPE = "clean-v3"
    /** How far before a video's name time its look-back can start, and after it its first frame. */
    private const val LOOK_BACK_MS = 60_000L
    private const val LOOK_AHEAD_MS = 15_000L
    /** Longer stretches use the track (decoding a long lossless window takes too much memory). */
    private const val MAX_LOSSLESS_S = 600

    /** One recording's prepared parts, 16-bit mono at its own rate from [startMs] (file time). */
    class Data(val rate: Int, val startMs: Long, private val dry: ShortBuffer, private val clean: ShortBuffer?, private val voice: ShortBuffer?, private val tidy: ShortBuffer? = null) {
        val frames: Int = dry.limit()

        /** The sound at [i] (frames from [startMs]) as [fx]'s amounts mix it. */
        fun mono(fx: SoundFx, i: Int): Float {
            if (i < 0 || i >= frames) return 0f
            val d = dry.get(i) / 32768f
            if (fx.cleanOn && tidy != null) return d + (tidy.get(i) / 32768f - d) * fx.clean
            val base = if (fx.noiseOn && clean != null) d + (clean.get(i) / 32768f - d) * fx.noise else d
            if (!fx.voiceOn || voice == null) return base
            val v = voice.get(i) / 32768f
            return v * fx.voice + (base - v) * fx.background
        }

        /** Ready for everything [fx] asks of it. */
        fun covers(fx: SoundFx) = (!fx.noiseOn || clean != null) && (!fx.voiceOn || voice != null) && (!fx.cleanOn || tidy != null)
    }

    /** The part of a recording to work out for a sound using [fromMs]..[toMs] of it. */
    fun range(fromMs: Long, toMs: Long): Pair<Long, Long> =
        ((fromMs - 500).coerceAtLeast(0) / STEP_MS * STEP_MS) to ((toMs + 500 + STEP_MS - 1) / STEP_MS * STEP_MS)

    private fun dir(context: Context) = File(context.cacheDir, "audiofx").apply { mkdirs() }

    private fun hash(vararg parts: Any?): String =
        MessageDigest.getInstance("SHA-1").digest(parts.joinToString("|").toByteArray()).joinToString("") { "%02x".format(it) }.take(24)

    private fun names(uri: Uri, fromMs: Long, toMs: Long, fx: SoundFx): List<String> {
        val fixes = fx.copy(learnFrom = null, learnTo = null).preparedKey
        // A file made again under the same name (the voice-over) is a new recording.
        val stamp = uri.takeIf { it.scheme == "file" }?.path?.let(::File)?.let { "${it.length()}@${it.lastModified()}" }
        val dry = hash(uri, stamp, fromMs, toMs, fixes)
        return listOf(dry, hash(dry, fx.learnFrom, fx.learnTo), hash(dry, "voice"), hash(dry, CLEAN_RECIPE))
    }

    /** What's already worked out (no work); null when the dry part isn't. */
    fun cached(context: Context, uri: Uri, fromMs: Long, toMs: Long, fx: SoundFx): Data? {
        if (!fx.prepared) return null
        val (d, c, v, t) = names(uri, fromMs, toMs, fx)
        val meta = File(dir(context), "$d.meta").takeIf { it.isFile }?.readText()?.split(',') ?: return null
        val rate = meta.getOrNull(0)?.toIntOrNull() ?: return null
        val start = meta.getOrNull(1)?.toLongOrNull() ?: return null
        val dry = map(File(dir(context), "$d.pcm")) ?: return null
        return Data(rate, start, dry, if (fx.noiseOn) map(File(dir(context), "$c.pcm")) else null, if (fx.voiceOn) map(File(dir(context), "$v.pcm")) else null,
            if (fx.cleanOn) map(File(dir(context), "$t.pcm")) else null)
    }

    /**
     * Works out what [fx] needs of [uri]'s [fromMs]..[toMs] (a few seconds; the voice takes the
     * longest), keeping each part; [progress] 0..1. Null when the sound can't be read.
     */
    fun make(context: Context, uri: Uri, fromMs: Long, toMs: Long, fx: SoundFx, progress: (Float) -> Unit = {}): Data? {
        if (!fx.prepared) return null
        val (d, c, v, t) = names(uri, fromMs, toMs, fx)
        val dir = dir(context)
        cached(context, uri, fromMs, toMs, fx)?.takeIf { it.covers(fx) }?.let { return it }
        var dryPcm: FloatArray? = null
        var rate = 0
        val dryFile = File(dir, "$d.pcm")
        if (!dryFile.isFile || !File(dir, "$d.meta").isFile) {
            val (x, r) = decode(context, uri, fromMs, toMs) ?: return null
            rate = r
            dryPcm = Spectral.fix(x, r, fromMs, fx.fixes)
            write(dryFile, dryPcm)
            File(dir, "$d.meta").writeText("$r,$fromMs")
        }
        progress(0.1f)
        fun dry(): Pair<FloatArray, Int> = dryPcm?.let { it to rate } ?: run {
            val meta = File(dir, "$d.meta").readText().split(',')
            val buf = map(dryFile)!!
            FloatArray(buf.limit()) { buf.get(it) / 32768f } to meta[0].toInt()
        }
        if (fx.noiseOn && !File(dir, "$c.pcm").isFile) {
            val (x, r) = dry()
            write(File(dir, "$c.pcm"), Spectral.denoise(x, r, fromMs, fx.learnFrom, fx.learnTo))
        }
        progress(0.2f)
        // The voice and Clean each run the voice model: the bar shares out between them.
        val split = if (fx.voiceOn && fx.cleanOn) 0.6f else 1f
        if (fx.voiceOn && !File(dir, "$v.pcm").isFile) {
            val (x, r) = dry()
            val voice = voice(context, x, r) { p -> progress(0.2f + (split - 0.2f) * p) }
            if (voice != null) write(File(dir, "$v.pcm"), voice)
        }
        if (fx.cleanOn && !File(dir, "$t.pcm").isFile) {
            val (x, r) = dry()
            val engine = isEngine(uri)
            // From the lossless copy when it lines up exactly, else the track as it is; fixes on it as on the track.
            val src = lossless(context, uri, fromMs, x, r, engine)?.let { Spectral.fix(it, r, fromMs, fx.fixes) } ?: x
            val (filled, _) = GapRepair.fill(RideSound.declip(src), r)
            val cut = CleanSound.lowCut(filled, r, if (engine) CleanSound.ENGINE_LOW_CUT_HZ else CleanSound.VOICE_LOW_CUT_HZ)
            val from = if (split < 1f) split else 0.2f
            val end = if (engine) from + (1f - from) * 0.5f else 1f
            val voice = voice(context, cut, r) { p -> progress(from + (end - from) * p) }
            if (voice != null) {
                // Helmet: crisp. Engine: the voice out (the helmet's voice as the reference), the firing harmonics kept, bass forward.
                val done = if (engine) {
                    val ref = helmetVoice(context, uri, fromMs, toMs, cut.size, r) { p -> progress(end + (1f - end) * p) }
                    PureEngine.bass(PureEngine.clean(cut, voice, ref, r), r)
                } else {
                    CrispVoice.mix(cut, voice, r)
                }
                write(File(dir, "$t.pcm"), done)
            }
        }
        progress(1f)
        return cached(context, uri, fromMs, toMs, fx)
    }

    /**
     * The helmet mic's voice (the voice model's output) over the same stretch as [engineUri]'s
     * [fromMs]..[toMs], [len] samples at [rate]: from the clip beside the engine track, from the
     * lossless copy when it lines up. Kept, as the engine's Clean may be made again. Null without
     * the clip; the engine is then cleaned without it.
     */
    private fun helmetVoice(context: Context, engineUri: Uri, fromMs: Long, toMs: Long, len: Int, rate: Int, progress: (Float) -> Unit): FloatArray? = runCatching {
        val engine = engineUri.path?.takeIf { engineUri.scheme == "file" }?.let(::File) ?: return null
        val base = engine.name.removeSuffix(".engine.m4a")
        val clip = listOf("$base.mp4", "$base.dual.mp4").map { File(engine.parentFile, it) }.firstOrNull { it.isFile } ?: return null
        val cache = File(dir(context), hash(clip.path, clip.lastModified(), fromMs, toMs, "helmet-voice-v1") + ".pcm")
        map(cache)?.takeIf { it.limit() == len }?.let { b -> return FloatArray(len) { b.get(it) / 32768f } }
        val clipUri = Uri.fromFile(clip)
        val (x, r) = decode(context, clipUri, fromMs, toMs) ?: return null
        if (r != rate) return null
        val src = lossless(context, clipUri, fromMs, x, r, engine = false) ?: x
        val cut = CleanSound.lowCut(GapRepair.fill(RideSound.declip(src), r).first, r, CleanSound.VOICE_LOW_CUT_HZ)
        val v = voice(context, cut, r, progress) ?: return null
        val out = if (v.size == len) v else v.copyOf(len)
        write(cache, out)
        out
    }.onFailure { Log.w(TAG, "helmet voice not used for the engine", it) }.getOrNull()

    /** The engine mic's own track (`<clip>.engine.m4a`), not a clip's voice. */
    fun isEngine(uri: Uri): Boolean = uri.path?.endsWith(".engine.m4a") == true

    /**
     * The same stretch as [x] (the decoded track, [fromMs] into [uri], at [rate]) from the lossless
     * copy beside it (`sound/<wall ms>.flac`: the helmet mic first, the engine mic second), when it
     * lines up to the sample at both ends; null otherwise (an older recording, a pause or a join
     * inside, a different rate), and Clean uses the track.
     */
    private fun lossless(context: Context, uri: Uri, fromMs: Long, x: FloatArray, rate: Int, engine: Boolean): FloatArray? = runCatching {
        val file = uri.path?.takeIf { uri.scheme == "file" }?.let(::File) ?: return null
        val folder = File(file.parentFile, "sound").takeIf { it.isDirectory } ?: return null
        if (x.size < rate * 3 || x.size > rate * MAX_LOSSLESS_S) return null
        // Videos and clips are named by the wall ms they were asked for; their look-back starts before it.
        val named = Regex("-(\\d{12,})-").find(file.name)?.groupValues?.get(1)?.toLongOrNull() ?: return null
        val lenMs = x.size * 1000L / rate
        val wantFrom = named - LOOK_BACK_MS + fromMs
        val wantTo = named + LOOK_AHEAD_MS + fromMs + lenMs
        val head = x.copyOf(rate * 2)
        val tail = x.copyOfRange(x.size - rate * 2, x.size)
        val channel = if (engine) 1 else 0
        val files = folder.listFiles { f -> f.extension == "flac" }?.sortedBy { it.name }.orEmpty()
        for (f in files) {
            val start = f.nameWithoutExtension.toLongOrNull() ?: continue
            val (fr, chans, total) = com.ridetrack.app.moments.LosslessFiles.info(f) ?: continue
            if (fr != rate || chans <= channel) continue
            val end = if (total > 0) start + total * 1000 / fr else Long.MAX_VALUE
            if (end < wantFrom || start > wantTo) continue
            val a = (wantFrom - start).coerceAtLeast(0)
            val b = (wantTo - start).coerceAtMost(end - start)
            val (y, yr) = decode(context, Uri.fromFile(f), a, b, channel) ?: continue
            if (yr != rate) continue
            val o = LosslessMatch.offset(head, y) ?: continue
            if (o + x.size > y.size) continue
            if (LosslessMatch.likeness(tail, y, o + x.size - tail.size) < LosslessMatch.MIN_LIKENESS) continue
            Log.i(TAG, "Clean from the lossless copy: ${f.name} +${a + o * 1000L / rate} ms")
            return y.copyOfRange(o, o + x.size)
        }
        null
    }.onFailure { Log.w(TAG, "lossless copy not used", it) }.getOrNull()

    /** [x]'s voice alone (at [rate]), through the model at 48 kHz; null if the model can't load. */
    private fun voice(context: Context, x: FloatArray, rate: Int, progress: (Float) -> Unit): FloatArray? = runCatching {
        val env = OrtEnvironment.getEnvironment()
        val bytes = context.assets.open("deepfilter/deepfilter.onnx").use { it.readBytes() }
        val aux = DeepFilter.Aux.read(context.assets.open("deepfilter/deepfilter-auxiliary.bin").use { it.readBytes() })
        val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2); setInterOpNumThreads(1) }
        env.createSession(bytes, opts).use { session ->
            val model = DeepFilter.Model { erb, spec, frames ->
                OnnxTensor.createTensor(env, FloatBuffer.wrap(erb), longArrayOf(1, 1, frames.toLong(), DeepFilter.ERB.toLong())).use { te ->
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(spec), longArrayOf(1, 2, frames.toLong(), DeepFilter.DF.toLong())).use { ts ->
                        session.run(mapOf("feat_erb" to te, "feat_spec" to ts)).use { r ->
                            val m = (r.get("erb_mask").get() as OnnxTensor).floatBuffer.let { b -> FloatArray(b.remaining()).also { b.get(it) } }
                            val k = (r.get("df_coefs").get() as OnnxTensor).floatBuffer.let { b -> FloatArray(b.remaining()).also { b.get(it) } }
                            m to k
                        }
                    }
                }
            }
            val at48 = Resample.to(x, rate, DeepFilter.RATE)
            val v = DeepFilter(aux, model).voice(at48, progress)
            Resample.to(v, DeepFilter.RATE, rate).let { if (it.size == x.size) it else it.copyOf(x.size) }
        }
    }.onFailure { Log.e(TAG, "voice model failed", it) }.getOrNull()

    private fun write(f: File, x: FloatArray) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        val b = ByteBuffer.allocate(x.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        x.forEach { b.putShort((it * 32767f).toInt().coerceIn(-32768, 32767).toShort()) }
        tmp.writeBytes(b.array())
        tmp.renameTo(f)
    }

    private fun map(f: File): ShortBuffer? = runCatching {
        java.io.RandomAccessFile(f, "r").use { raf -> raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, raf.length()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer() }
    }.getOrNull()

    /** [uri]'s first sound track, mono at its own rate (its [channel] alone, or all mixed), from [fromMs] to [toMs]. */
    fun decode(context: Context, uri: Uri, fromMs: Long, toMs: Long, channel: Int? = null): Pair<FloatArray, Int>? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (uri.scheme == "file") ex.setDataSource(uri.path!!) else ex.setDataSource(context, uri, null)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            ex.seekTo(fromMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).also { codec = it }
            c.configure(format, null, null, 0)
            c.start()
            var out = FloatArray(rate * ((toMs - fromMs) / 1000 + 2).toInt().coerceAtLeast(1))
            var n = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            while (true) {
                if (!inputDone) {
                    val i = c.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = c.getInputBuffer(i)!!
                        val size = ex.readSampleData(buf, 0)
                        if (size < 0 || ex.sampleTime > toMs * 1000 + 100_000) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else { c.queueInputBuffer(i, 0, size, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    c.outputFormat.let { f -> rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }
                } else if (o >= 0) {
                    val sb = c.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val ch = channels.coerceAtLeast(1)
                    val frames = sb.remaining() / ch
                    for (k in 0 until frames) {
                        val us = info.presentationTimeUs + k * 1_000_000L / rate
                        if (us < fromMs * 1000) continue
                        if (us >= toMs * 1000) break
                        if (n == out.size) out = out.copyOf(out.size * 2)
                        if (channel != null && channel < ch) {
                            out[n++] = sb.get(k * ch + channel) / 32768f
                        } else {
                            var s = 0
                            for (q in 0 until ch) s += sb.get(k * ch + q)
                            out[n++] = s / ch / 32768f
                        }
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    if (info.presentationTimeUs > toMs * 1000) break
                }
            }
            return out.copyOf(n) to rate
        } catch (e: Exception) {
            Log.w(TAG, "couldn't read the sound", e)
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            ex.release()
        }
    }
}

/** A made video's loudness (LUFS, every channel), as Reels measure it; null when it can't be read. */
object Loudness {
    fun measure(context: Context, uri: Uri): Double? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (uri.scheme == "file") ex.setDataSource(uri.path!!) else ex.setDataSource(context, uri, null)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var meter = LoudnessMeter(rate, channels)
            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).also { codec = it }
            c.configure(format, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var frame = DoubleArray(channels)
            while (true) {
                if (!inputDone) {
                    val i = c.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val size = ex.readSampleData(c.getInputBuffer(i)!!, 0)
                        if (size < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else { c.queueInputBuffer(i, 0, size, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    c.outputFormat.let { f -> rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1) }
                    meter = LoudnessMeter(rate, channels)
                    frame = DoubleArray(channels)
                } else if (o >= 0) {
                    val sb = c.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val n = sb.remaining() / channels
                    for (k in 0 until n) {
                        for (q in 0 until channels) frame[q] = sb.get(k * channels + q) / 32768.0
                        meter.add(frame)
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            return meter.lufs()
        } catch (e: Exception) {
            Log.w("Loudness", "couldn't measure", e)
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            ex.release()
        }
    }
}
