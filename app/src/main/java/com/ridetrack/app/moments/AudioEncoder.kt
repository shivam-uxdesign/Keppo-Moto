package com.ridetrack.app.moments

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import androidx.core.content.getSystemService
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.util.Log
import com.ridetrack.telemetry.moments.EncodedSample
import com.ridetrack.telemetry.moments.RollingBuffer
import com.ridetrack.telemetry.moments.TwoMics
import com.ridetrack.telemetry.moments.VoiceBand
import com.ridetrack.telemetry.moments.VoiceWindows

/**
 * Microphone → AAC into the [RollingBuffer]. Runs its own thread until [release].
 * [device] picks an external mic (USB-C receiver, Bluetooth, wired); null = the phone's.
 *
 * Only a Bluetooth headset needs the phone's call-audio link (and while it's open the
 * headset can't play music). It's opened here, and closed on release or as soon as the
 * headset drops it: [onHeadsetLost] then tells the owner to carry on with another mic.
 * Any other mic never touches the call link or the headset.
 */
class AudioEncoder(
    private val context: Context,
    private val buffer: RollingBuffer,
    private val device: AudioDeviceInfo? = null,
    private val onHeadsetLost: () -> Unit = {},
    /**
     * Each chunk: (wall time, dBFS in the voice range, chunk length in ms, voice probability 0..1,
     * the voice mic's whole-band level and its 1–4 kHz level, dBFS: how crisp it sounds, see VoiceGate).
     */
    /** Each chunk: (wall time, level, chunk ms, voice probability, whole-band dBFS, 1–4 kHz dBFS, the voice model or null). */
    private val onLevel: ((Long, Float, Long, Float, Float, Float, Float?) -> Unit)? = null,
    /** Silero, for "Film when I speak"; null = no voice check (probability reads 1). */
    private val vad: SileroVad? = null,
    /**
     * Records both channels of a two-transmitter receiver: the voice side goes on as usual,
     * the other (the engine mic) into the buffer's second track. False = one mic, mono.
     */
    twoMics: Boolean = false,
    /** The voice mic is on the right channel (the rider swapped them in the mic test); see [swap]. */
    swap: Boolean = false,
    /** Each chunk: (wall time, samples at full scale, samples) on the voice mic, for "overloaded by wind". */
    private val onClipping: ((Long, Int, Int) -> Unit)? = null,
    /** Each chunk with two mics: (left dBFS, right dBFS). */
    private val onChannels: ((Float, Float) -> Unit)? = null,
    /** Each chunk: (wall time, the voice mic's 1–4 kHz level, the engine mic's, with two mics; dBFS). */
    private val onHigh: ((Long, Float, Float?) -> Unit)? = null,
    /** A second voice detector for the engine side: is the voice really on the Voice side? */
    private val engineVad: SileroVad? = null,
    /** Each chunk with two mics: the engine side's voice probability (0..1). */
    private val onEngineVoice: ((Float) -> Unit)? = null,
    /** The voice detector again on the voice mic with the wind rumble taken out: only for the trace. */
    private val dewindVad: SileroVad? = null,
    /** Each chunk, after all the others: the raw readings for the voice trace (tester builds). */
    private val onTrace: ((TraceAudio) -> Unit)? = null,
    /** µs of sound the mic dropped in the last 10 s, when the app fell behind (Android throws away what doesn't fit). */
    private val onSoundLost: ((Long) -> Unit)? = null,
    /** Chunks the voice checks skipped in the last 10 s because they fell behind (the recording kept them). */
    private val onChecksBehind: ((Long) -> Unit)? = null,
    /** Reading the mic paused in the last 10 s: (how many pauses over 200 ms, the longest in ms). Android held the sound. */
    private val onReadPaused: ((Int, Long) -> Unit)? = null,
    /** The recording mode (MediaRecorder.AudioSource) to use; null = the usual one (camcorder). */
    private val source: Int? = null,
    /** The rider's voice model, on the helmet mic alone; null = the old checks decide. */
    private val voiceModel: com.ridetrack.telemetry.moments.VoiceModel? = null,
    private val voiceTrees: com.ridetrack.telemetry.moments.VoiceTrees? = null,
    /** The speed now (km/h; null = no GPS), for [voiceModel]. */
    private val speedKmh: () -> Float? = { null },
    /** Each read, both mics as recorded: (wall µs of its first sample, rate, helmet side, engine side or null, frames). */
    private val onPcm: ((Long, Int, ShortArray, ShortArray?, Int) -> Unit)? = null,
    /** A wireless dropout on the helmet mic (digital silence between sound), at its wall ms. */
    private val onDropout: ((Long) -> Unit)? = null,
) {
    /**
     * The voice mic is on the right channel. Changes live (the app found the mics swapped mid-ride):
     * read once per chunk, so a chunk's voice and engine always come from one side each.
     */
    @Volatile var swap: Boolean = swap

    private val dewindWindows = VoiceWindows(SAMPLE_RATE)
    // Wind roar sits mostly below 250 Hz; a voice hardly does.
    private val dewindBand = VoiceBand(SAMPLE_RATE, 250.0, 7_000.0)
    private var lastDewind = 0f
    @Volatile private var lastLeftDb: Float? = null
    @Volatile private var lastRightDb: Float? = null
    private val windows = VoiceWindows(SAMPLE_RATE)
    private var lastVoice = 0f
    private val engineWindows = VoiceWindows(SAMPLE_RATE)
    private var lastEngineVoice = 0f
    private val voiceBand = VoiceBand(SAMPLE_RATE)
    // The crisp part of a voice (1–4 kHz), where wind is weakest; measured on both mics for the log.
    private val voiceHigh = VoiceBand(SAMPLE_RATE, 1_000.0, 4_000.0)
    private val engineHigh = VoiceBand(SAMPLE_RATE, 1_000.0, 4_000.0)
    @Volatile private var lastEngineHigh: Float? = null
    private val audioManager = context.getSystemService<AudioManager>()
    private val bluetooth = device != null && Microphones.typeOf(device) == MicType.BLUETOOTH
    @Volatile private var scoStarted = false
    private val startNanos = System.nanoTime()

    @Volatile
    var format: MediaFormat? = null
        private set

    @Volatile
    private var running = true
    private val thread = Thread(::loop, "moments-audio")
    private val reader = Thread(::read, "moments-mic")

    // Bluetooth mics only arrive on the voice path; everything else films like a camcorder.
    private val sourceType = if (bluetooth) MediaRecorder.AudioSource.MIC else source ?: MediaRecorder.AudioSource.CAMCORDER

    /**
     * The rate the mic is recorded at: 48 kHz, the receiver's own (27 Dec 2026; 44.1 kHz made
     * Android convert every sample). 44.1 kHz only if the phone won't open 48. The voice checks
     * still get 44.1 kHz ([toChecks]): what they were tuned and trained on.
     */
    @Volatile
    var rate: Int = RECORD_RATE
        private set

    // RECORD_AUDIO is checked by the caller before constructing this.
    @SuppressLint("MissingPermission")
    private fun open(channels: Int): AudioRecord {
        fun at(hz: Int) = AudioRecord(
            sourceType,
            hz,
            channels,
            AudioFormat.ENCODING_PCM_16BIT,
            // Four seconds of sound (about 0.75 MB): a stall in reading (a video saving, memory being
            // tidied) is caught up, not lost. Was one second; 30 Dec pauses reached half of that.
            maxOf(AudioRecord.getMinBufferSize(hz, channels, AudioFormat.ENCODING_PCM_16BIT) * 2, BUFFER_SECONDS * hz * 2 * (if (channels == AudioFormat.CHANNEL_IN_STEREO) 2 else 1)),
        )
        val r = runCatching { at(RECORD_RATE) }.getOrNull()
        if (r != null && r.state == AudioRecord.STATE_INITIALIZED) { rate = RECORD_RATE; return r }
        r?.release()
        rate = SAMPLE_RATE
        return at(SAMPLE_RATE)
    }

    /** Stereo when two mics are wanted and the input allows it; mono otherwise. */
    private val record: AudioRecord = if (twoMics && !bluetooth) {
        runCatching { open(AudioFormat.CHANNEL_IN_STEREO).takeIf { it.state == AudioRecord.STATE_INITIALIZED && it.channelCount == 2 } }
            .getOrNull() ?: open(AudioFormat.CHANNEL_IN_MONO)
    } else {
        open(AudioFormat.CHANNEL_IN_MONO)
    }
    private val stereo = record.channelCount == 2
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    /** The engine side's encoder (two mics only). */
    private val engineCodec: MediaCodec? = if (stereo) MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC) else null
    private val twoMicCheck = TwoMics()

    /** Recording both channels of the receiver. */
    val recordingTwo: Boolean get() = stereo

    /** Enough sound heard to tell one mic from two. */
    val twoKnown: Boolean get() = stereo && twoMicCheck.known

    /** The two channels are really two different mics now (so the engine track is worth keeping). */
    val twoDifferent: Boolean get() = stereo && twoMicCheck.differ && !twoMicCheck.copied

    /** One mic on both sides now (the receiver's Mono or Safety Track): no separate engine sound. */
    val twoMono: Boolean get() = stereo && twoMicCheck.copied

    /** The last two seconds' independence (0 = a copy .. 1 = two mics), for the log. */
    val twoIndependence: Double? get() = if (stereo) twoMicCheck.lastIndependence else null

    @Volatile
    var engineFormat: MediaFormat? = null
        private set


    /**
     * One chunk handed from the capture thread to the listening thread: the voice side's samples,
     * the engine side's (two mics), and what the capture thread already knew about it.
     */
    private class Heard(
        val at: Long,
        val startMillis: Long,
        val voice: ShortArray,
        val engine: ShortArray?,
        val n: Int,
        val leftDb: Float?,
        val rightDb: Float?,
    )

    /**
     * Chunks waiting for the voice checks (about 3 s). The capture thread never waits for them:
     * when the checks fall behind (a hot phone), the oldest chunk is skipped for listening only;
     * the recording itself keeps every sample. (4 Dec: three voice detectors on the capture
     * thread made it miss reads, and Android threw that sound away: holes in the clips.)
     */
    private val heard = java.util.concurrent.ArrayBlockingQueue<Heard>(64)
    private val listener = Thread(::listen, "moments-listen")

    /** Chunks the voice checks skipped because they fell behind (the recording kept them). */
    @Volatile
    var skippedChecks: Long = 0
        private set

    private var skippedReported = 0L
    private var skippedReportedAt = 0L

    /** One read from the mic, as it came (interleaved with two mics), and when the read returned. */
    private class Raw(val nowMicros: Long, val pcm: ShortArray, val frames: Int)

    /**
     * Reads waiting for the encoders (about 5 s). The reading thread does nothing but read
     * (30 Dec 2026: reading and encoding on one thread let a slow encoder hold up the reads, and
     * Android threw that sound away); only a stall longer than this loses sound.
     */
    private val raw = java.util.concurrent.ArrayBlockingQueue<Raw>(RAW_CHUNKS)
    @Volatile private var droppedMicros = 0L
    /** Pauses in reading over [PAUSE_MICROS] since the last report, and the longest (µs); the reader writes, the encoder reports. */
    @Volatile private var pauses = 0
    @Volatile private var longestPause = 0L

    private fun read() {
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) }
        val ch = if (stereo) 2 else 1
        var lastMicros = -1L
        try {
            while (running) {
                val buf = ShortArray(FRAMES * ch)
                val got = record.read(buf, 0, buf.size)
                val nowMicros = System.nanoTime() / 1000
                // A read that took far longer than its sound: the thread was held up (or the mic was).
                if (lastMicros >= 0 && nowMicros - lastMicros > PAUSE_MICROS) {
                    longestPause = maxOf(longestPause, nowMicros - lastMicros)
                    pauses++
                }
                lastMicros = nowMicros
                val frames = got.coerceAtLeast(0) / ch
                shortfall.onRead(nowMicros, frames)?.let { onSoundLost?.invoke(it) }
                if (got <= 0) {
                    if (got < 0) Thread.sleep(5)
                    continue
                }
                val c = Raw(nowMicros, buf, frames)
                if (!raw.offer(c)) {
                    raw.poll()?.let { droppedMicros += it.frames * 1_000_000L / rate }
                    raw.offer(c)
                }
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            Log.e(TAG, "Audio capture stopped", e)
        }
    }

    /** The encoding thread: each read split into the two mics, encoded, and handed on. */
    private fun loop() {
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO) }
        val info = MediaCodec.BufferInfo()
        // Wall clock = monotonic + a fixed offset measured once.
        val offsetMicros = System.currentTimeMillis() * 1000 - System.nanoTime() / 1000
        var droppedReported = 0L
        var droppedReportedAt = 0L
        var pausesReportedAt = 0L
        try {
            while (running) {
                val c = raw.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS) ?: continue
                val n = c.frames
                val voice: ShortArray
                val engine: ShortArray?
                if (stereo) {
                    val (lDb, rDb) = twoMicCheck.split(c.pcm, n, left, right, rate)
                    lastLeftDb = lDb
                    lastRightDb = rDb
                    onChannels?.invoke(lDb, rDb)
                    val sw = swap
                    voice = (if (sw) right else left).copyOf(n)
                    engine = (if (sw) left else right).copyOf(n)
                } else {
                    voice = c.pcm
                    engine = null
                }
                // pts = when the first sample of this read was captured.
                val pts = c.nowMicros - n * 1_000_000L / rate
                feed(codec, voice, n, pts) { drainVoice(info, offsetMicros) }
                if (engine != null) engineCodec?.let { ec -> feed(ec, engine, n, pts) { drainEngine(ec, info, offsetMicros) } }
                drainVoice(info, offsetMicros)
                engineCodec?.let { drainEngine(it, info, offsetMicros) }
                onPcm?.invoke(pts + offsetMicros, rate, voice, engine, n)
                val chunk = Heard(
                    at = (c.nowMicros + offsetMicros) / 1000,
                    startMillis = c.nowMicros / 1000 + wallOffsetMillis - n * 1000L / rate,
                    voice = voice,
                    engine = engine,
                    n = n,
                    leftDb = lastLeftDb,
                    rightDb = lastRightDb,
                )
                if (!heard.offer(chunk)) {
                    heard.poll()
                    skippedChecks++
                    heard.offer(chunk)
                }
                if (skippedChecks > skippedReported && c.nowMicros - skippedReportedAt >= 10_000_000L) {
                    onChecksBehind?.invoke(skippedChecks - skippedReported)
                    skippedReported = skippedChecks
                    skippedReportedAt = c.nowMicros
                }
                if (pauses > 0 && c.nowMicros - pausesReportedAt >= 10_000_000L) {
                    val n = pauses
                    val longest = longestPause
                    pauses = 0
                    longestPause = 0L
                    pausesReportedAt = c.nowMicros
                    onReadPaused?.invoke(n, longest / 1000)
                }
                val dropped = droppedMicros
                if (dropped > droppedReported && c.nowMicros - droppedReportedAt >= 10_000_000L) {
                    onSoundLost?.invoke(dropped - droppedReported)
                    droppedReported = dropped
                    droppedReportedAt = c.nowMicros
                }
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            Log.e(TAG, "Audio encoding stopped", e)
        }
    }

    /** [n] samples of [x] into [mc], waiting for room (and emptying its output meanwhile, [drain]). */
    private fun feed(mc: MediaCodec, x: ShortArray, n: Int, pts: Long, drain: () -> Unit) {
        var off = 0
        while (off < n && running) {
            val idx = mc.dequeueInputBuffer(10_000)
            if (idx < 0) { drain(); continue }
            val b = mc.getInputBuffer(idx)?.apply { clear(); order(java.nio.ByteOrder.nativeOrder()) } ?: continue
            val m = minOf(n - off, b.capacity() / 2)
            for (i in off until off + m) b.putShort(x[i])
            mc.queueInputBuffer(idx, 0, m * 2, pts + off * 1_000_000L / rate, 0)
            off += m
        }
    }

    private fun drainVoice(info: MediaCodec.BufferInfo, offsetMicros: Long) {
        while (true) {
            val outIndex = codec.dequeueOutputBuffer(info, 0)
            if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                format = codec.outputFormat
                continue
            }
            if (outIndex < 0) break
            val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
            if (!config && info.size > 0) {
                codec.getOutputBuffer(outIndex)?.let { out ->
                    val bytes = ByteArray(info.size)
                    out.position(info.offset)
                    out.get(bytes, 0, info.size)
                    buffer.addAudio(EncodedSample(info.presentationTimeUs + offsetMicros, true, bytes))
                }
            }
            codec.releaseOutputBuffer(outIndex, false)
        }
    }

    /** The listening thread: levels, voice detectors and the trace, a chunk at a time. */
    private fun listen() {
        try {
            while (running) {
                val c = heard.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS) ?: continue
                check(c)
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            Log.e(TAG, "Voice checks stopped", e)
        }
    }

    /** 48 → 44.1 kHz for the voice checks (each side its own), cut into the 2048-sample chunks they were trained on. */
    private val voiceRate by lazy { com.ridetrack.telemetry.moments.RateChange(rate, SAMPLE_RATE) }
    private val engineRate by lazy { com.ridetrack.telemetry.moments.RateChange(rate, SAMPLE_RATE) }
    private val voiceChunks = com.ridetrack.telemetry.moments.Rechunk(FRAMES)
    private val engineChunks = com.ridetrack.telemetry.moments.Rechunk(FRAMES)
    private val pendingEngine = ArrayDeque<ShortArray>()
    private var lastClipped = 0

    private fun check(c: Heard) {
        val v0 = c.voice
        // Levels and clipping on the sound as recorded.
        val dropsBefore = voiceLevels.totalDropouts
        voiceLevels.feed(c.startMillis, rate, c.n) { i -> v0[i] }
        if (voiceLevels.totalDropouts > dropsBefore) onDropout?.invoke(c.startMillis)
        c.engine?.let { e -> engineLevels.feed(c.startMillis, rate, c.n) { i -> e[i] } }
        onClipping?.let { clip ->
            lastClipped = clipWatch.count({ i -> v0[i] }, c.n)
            clip(c.at, lastClipped, c.n)
        }
        val clippedShare = lastClipped.toFloat() / c.n.coerceAtLeast(1)
        c.engine?.let { e -> engineChunks.push(engineRate.push(e, c.n)) { chunk, _ -> pendingEngine.addLast(chunk) } }
        voiceChunks.push(voiceRate.push(v0, c.n)) { chunk, left ->
            val engine = if (c.engine != null) pendingEngine.removeFirstOrNull() else null
            // The chunk ended [left] samples (at 44.1 kHz) before this read's end.
            toChecks(c.at - left * 1000L / SAMPLE_RATE, chunk, engine, clippedShare, c.leftDb, c.rightDb)
        }
        while (pendingEngine.size > 4) pendingEngine.removeFirst()
    }

    /** One 44.1 kHz chunk: the voice checks, the voice model, the trace. */
    private fun toChecks(at: Long, v: ShortArray, e: ShortArray?, clippedShare: Float, leftDb: Float?, rightDb: Float?) {
        val samples = v.size
        e?.let { e ->
            lastEngineHigh = engineHigh.levelDb(samples) { i -> e[i] / 32768.0 }
            engineVad?.let { vd ->
                var best = -1f
                engineWindows.feed(samples, { i -> e[i] / 32768.0 }) { w -> best = maxOf(best, vd.probability(w)) }
                if (best >= 0f) lastEngineVoice = best
                onEngineVoice?.invoke(lastEngineVoice)
            }
        }
        onLevel?.let { report ->
            val highDb = voiceHigh.levelDb(samples) { i -> v[i] / 32768.0 }
            val voiceProb = voice(v, samples)
            // The rider's voice model: the helmet mic alone (the engine mic never decides it).
            val vm = voiceModel
            val vt = voiceTrees
            val model = if (vm != null && vt != null) {
                runCatching { vt.predict(vm.step(v, samples, voiceProb, speedKmh())).toFloat() }.getOrNull()
            } else null
            report(at, voiceBand.levelDb(samples) { i -> v[i] / 32768.0 }, samples * 1000L / SAMPLE_RATE, voiceProb, wholeDb(v, samples), highDb, model)
            onHigh?.let { high -> high(at, highDb, if (twoDifferent) lastEngineHigh else null) }
            onTrace?.let { trace ->
                trace(TraceAudio(
                    at, highDb, if (stereo) lastEngineHigh else null, dewind(v, samples),
                    if (stereo) twoMicCheck.independenceNow else null, clippedShare,
                    leftDb, rightDb,
                ))
            }
        }
    }

    private val clipWatch = com.ridetrack.telemetry.moments.ClipWatch()

    /** The voice mic's whole-band level (dBFS), measured as the two-mic split measures each side. */
    private fun wholeDb(v: ShortArray, samples: Int): Float {
        var sum = 0.0
        for (i in 0 until samples) sum += v[i].toDouble() * v[i]
        return com.ridetrack.telemetry.moments.TwoMics.db(sum, samples)
    }

    /** Each mic's peak, average, full-scale samples and clipping events, second by second (for each clip's sound check). */
    val voiceLevels = com.ridetrack.telemetry.moments.MicLevels()
    val engineLevels = com.ridetrack.telemetry.moments.MicLevels()
    private val wallOffsetMillis = System.currentTimeMillis() - System.nanoTime() / 1_000_000
    private val shortfall by lazy { com.ridetrack.telemetry.moments.SoundShortfall(rate) }
    private val left = ShortArray(FRAMES)
    private val right = ShortArray(FRAMES)

    private fun drainEngine(ec: MediaCodec, info: MediaCodec.BufferInfo, offsetMicros: Long) {
        while (true) {
            val out = ec.dequeueOutputBuffer(info, 0)
            if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { engineFormat = ec.outputFormat; continue }
            if (out < 0) break
            val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
            if (!config && info.size > 0) {
                ec.getOutputBuffer(out)?.let { b ->
                    val bytes = ByteArray(info.size)
                    b.position(info.offset)
                    b.get(bytes, 0, info.size)
                    buffer.addExtra(EncodedSample(info.presentationTimeUs + offsetMicros, true, bytes))
                }
            }
            ec.releaseOutputBuffer(out, false)
        }
    }

    /** The highest voice probability among the 32 ms windows this chunk completed. */
    private fun voice(v: ShortArray, samples: Int): Float {
        val d = vad ?: return 1f
        var best = -1f
        windows.feed(samples, { i -> v[i] / 32768.0 }) { w -> best = maxOf(best, d.probability(w)) }
        // A chunk too short to finish a window keeps the last reading.
        if (best >= 0f) lastVoice = best
        return lastVoice
    }

    /** The voice detector on the voice mic minus the wind rumble (trace only); null when it isn't run. */
    private fun dewind(v: ShortArray, samples: Int): Float? {
        val d = dewindVad ?: return null
        var best = -1f
        dewindWindows.feed(samples, { i -> dewindBand.filter(v[i] / 32768.0) }) { w -> best = maxOf(best, d.probability(w)) }
        if (best >= 0f) lastDewind = best
        return lastDewind
    }

    /** The input actually in use (may differ from the preferred one if it disconnected). */
    val routedDevice: AudioDeviceInfo? get() = runCatching { record.routedDevice }.getOrNull()

    /**
     * Tester diagnostic, for "one mic on both sides": the recording mode; what the app asked for;
     * what Android really opened the mic with (the device format: 1 channel means Android copies
     * it to both sides itself); how many other recordings share the mic; and what the device offers.
     */
    fun describePath(): String = runCatching {
        val configs = audioManager?.activeRecordingConfigurations.orEmpty()
        val mine = configs.firstOrNull { it.clientAudioSessionId == record.audioSessionId }
        val dev = record.routedDevice
        fun ch(n: Int) = if (n == 1) "1 channel" else "$n channels"
        buildString {
            append("mode ${sourceName(sourceType)} · recorded at $rate Hz")
            append(" · app gets ${ch(record.channelCount)}")
            append(" · Android opened the mic with ")
            append(mine?.format?.let { "${ch(it.channelCount)} at ${it.sampleRate} Hz" } ?: "(not reported)")
            append(" · other recordings using a mic: ${(configs.size - if (mine != null) 1 else 0).coerceAtLeast(0)}")
            if (dev != null) {
                append(" · ${dev.productName} offers ")
                append(dev.channelCounts.takeIf { it.isNotEmpty() }?.sorted()?.joinToString("/") ?: "any")
                append(" channels at ")
                append(dev.sampleRates.takeIf { it.isNotEmpty() }?.sorted()?.joinToString("/") ?: "any")
                append(" Hz")
            }
        }
    }.getOrElse { "path unknown (${it.javaClass.simpleName})" }

    fun addOnRoutingChanged(listener: (AudioDeviceInfo?) -> Unit) {
        record.addOnRoutingChangedListener({ r -> listener(r.routedDevice) }, null)
    }

    @Suppress("DEPRECATION")
    private fun openBluetoothRoute() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val target = am.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                if (target != null) scoStarted = am.setCommunicationDevice(target)
            } else {
                am.startBluetoothSco()
                am.isBluetoothScoOn = true
                scoStarted = true
            }
        }.onFailure { Log.w(TAG, "Bluetooth mic route unavailable", it) }
    }

    @Suppress("DEPRECATION")
    @Synchronized
    private fun closeBluetoothRoute() {
        if (!scoStarted) return
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                am.isBluetoothScoOn = false
                am.stopBluetoothSco()
            }
        }
        scoStarted = false
    }

    fun release() {
        running = false
        runCatching { reader.interrupt(); reader.join(500) }
        runCatching { thread.interrupt(); thread.join(500) }
        runCatching { listener.interrupt(); listener.join(500) }
        runCatching { record.stop() }
        record.release()
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { engineCodec?.stop() }
        runCatching { engineCodec?.release() }
        closeBluetoothRoute()
    }

    // Last, so every field above is set before the threads start.
    init {
        fun aac(bitRate: Int) = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        // Your voice at 160 kbps (27 Dec 2026, was 96): clearer consonants, about 1 MB a minute more.
        // The engine mic too (30 Dec 2026, was 96): its detail is what Studio cleans the voice with.
        codec.configure(aac(VOICE_BIT_RATE), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        engineCodec?.configure(aac(ENGINE_BIT_RATE), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        engineCodec?.start()
        if (bluetooth) openBluetoothRoute()
        if (device != null) record.setPreferredDevice(device)
        if (bluetooth) {
            record.addOnRoutingChangedListener({ r ->
                val d = r.routedDevice
                // The headset left call mode: let it go at once. Holding the request keeps it
                // bouncing in and out of call mode, so its music stays silent.
                if (scoStarted && System.nanoTime() - startNanos > SETTLE_NANOS && (d == null || Microphones.typeOf(d) != MicType.BLUETOOTH)) {
                    closeBluetoothRoute()
                    onHeadsetLost()
                }
            }, null)
        }
        record.startRecording()
        reader.start()
        thread.start()
        listener.start()
    }

    companion object {
        /** A recording mode's name, for the log. */
        fun sourceName(source: Int): String = when (source) {
            MediaRecorder.AudioSource.CAMCORDER -> "camcorder"
            MediaRecorder.AudioSource.MIC -> "mic"
            MediaRecorder.AudioSource.UNPROCESSED -> "unprocessed"
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> "voice recognition"
            else -> "source $source"
        }

        private const val TAG = "MomentsAudio"
        /** What the voice checks and the voice model run at. */
        private const val SAMPLE_RATE = 44_100
        /** What the mic is recorded at (the DJI receiver's own rate). */
        const val RECORD_RATE = 48_000
        const val VOICE_BIT_RATE = 160_000
        const val ENGINE_BIT_RATE = 160_000
        /** Frames read per chunk (2048, about 43 ms). */
        private const val FRAMES = 2048
        /** Reads that can wait for the encoders: about 5 s. */
        private const val RAW_CHUNKS = 120
        /** Android's own mic buffer, in seconds of sound. */
        private const val BUFFER_SECONDS = 4
        /** A read this much later than the last one counts as a pause (a read is about 43 ms of sound). */
        private const val PAUSE_MICROS = 200_000L
        /** The call link takes a moment to come up; routing flips during it don't count as a drop. */
        private const val SETTLE_NANOS = 4_000_000_000L
    }
}
