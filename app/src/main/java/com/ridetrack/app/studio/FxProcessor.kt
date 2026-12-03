package com.ridetrack.app.studio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Audio FX on one sound as it's made into the video (and the editor's sound mix): the prepared
 * copy ([PreparedSound.Data]) in place of the sound where Noise, Voice or Fix a sound are on, then
 * the live rows on each channel ([FxChannel]). [startMs]: where in its file the first sample is.
 * First in the item's chain, before speed, so its time is the file's own.
 */
@UnstableApi
class FxProcessor(private val fx: SoundFx, private val prepared: PreparedSound.Data?, private val startMs: Long) : BaseAudioProcessor() {
    private var frames = 0L
    private var chain: List<FxChannel> = emptyList()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        frames = 0
        chain = List(inputAudioFormat.channelCount) { FxChannel(fx, inputAudioFormat.sampleRate) }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val fmt = inputAudioFormat
        if (chain.size != fmt.channelCount) onFlush()
        val ch = fmt.channelCount
        val float = fmt.encoding == C.ENCODING_PCM_FLOAT
        val n = inputBuffer.remaining() / ((if (float) 4 else 2) * ch)
        val out = replaceOutputBuffer(inputBuffer.remaining())
        inputBuffer.order(ByteOrder.nativeOrder())
        val p = prepared?.takeIf { fx.prepared }
        // Where the prepared copy is, in its own samples, for this item's first sample.
        val pStart = p?.let { (startMs - it.startMs) * it.rate / 1000 } ?: 0L
        for (i in 0 until n) {
            val m = p?.mono(fx, (pStart + (frames + i) * p.rate / fmt.sampleRate).toInt())
            for (c in 0 until ch) {
                val x = if (float) inputBuffer.getFloat() else inputBuffer.getShort() / 32768f
                val y = chain[c].process((m ?: x).toDouble())
                if (float) out.putFloat(y.toFloat()) else out.putShort((y * 32768).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        frames += n
        out.flip()
    }

    override fun onReset() { frames = 0 }
}

/** The limiter on the finished mix (Ready for Reels), with [gainDb] first. */
@UnstableApi
class MasterProcessor(private val gainDb: Double) : BaseAudioProcessor() {
    private var lim: List<Limiter> = emptyList()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() { lim = List(inputAudioFormat.channelCount) { Limiter(inputAudioFormat.sampleRate) } }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val fmt = inputAudioFormat
        if (lim.size != fmt.channelCount) onFlush()
        val ch = fmt.channelCount
        val float = fmt.encoding == C.ENCODING_PCM_FLOAT
        val n = inputBuffer.remaining() / ((if (float) 4 else 2) * ch)
        val out = replaceOutputBuffer(inputBuffer.remaining())
        inputBuffer.order(ByteOrder.nativeOrder())
        val g = Math.pow(10.0, gainDb / 20)
        for (i in 0 until n) for (c in 0 until ch) {
            val x = if (float) inputBuffer.getFloat().toDouble() else inputBuffer.getShort() / 32768.0
            val y = lim[c].process(x * g)
            if (float) out.putFloat(y.toFloat()) else out.putShort((y * 32768).toInt().coerceIn(-32768, 32767).toShort())
        }
        out.flip()
    }
}
