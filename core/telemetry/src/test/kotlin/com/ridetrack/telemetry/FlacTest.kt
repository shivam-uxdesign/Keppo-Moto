package com.ridetrack.telemetry

import com.ridetrack.telemetry.moments.FlacEncoder
import com.ridetrack.telemetry.moments.LosslessTape
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class FlacTest {
    private fun sound(frames: Int, channels: Int, seed: Int = 1): ShortArray {
        val r = java.util.Random(seed.toLong())
        return ShortArray(frames * channels) { k ->
            val i = k / channels; val c = k % channels
            val v = 9000 * sin(2 * PI * (220 + 330 * c) * i / 48_000) + 3000 * r.nextGaussian() + if (i % 5000 == 0) 30_000 else 0
            v.toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun encode(pcm: ShortArray, frames: Int, channels: Int, rate: Int = 48_000): ByteArray {
        val e = FlacEncoder(rate, channels)
        val out = java.io.ByteArrayOutputStream()
        out.write(e.header(0))
        var i = 0
        while (i < frames) {
            val m = minOf(FlacEncoder.BLOCK, frames - i)
            out.write(e.frame(pcm.copyOfRange(i * channels, (i + m) * channels), m))
            i += m
        }
        val b = out.toByteArray()
        System.arraycopy(e.header(frames.toLong()), 0, b, 0, FlacEncoder.HEADER_BYTES)
        return b
    }

    @Test
    fun headerIsStreamInfo() {
        val h = FlacEncoder(48_000, 2).header(123_456)
        assertEquals(FlacEncoder.HEADER_BYTES, h.size)
        assertEquals("fLaC", String(h, 0, 4, Charsets.US_ASCII))
        assertEquals(0x80, h[4].toInt() and 0xFF) // last block, STREAMINFO
    }

    @Test
    fun smallerThanPcm() {
        val frames = 48_000
        val pcm = sound(frames, 2)
        val b = encode(pcm, frames, 2)
        assertTrue("${b.size} vs ${frames * 4}", b.size < frames * 4 * 0.9)
    }

    @Test
    fun crcsAreFlacs() {
        // CRC-8 (poly 0x07) and CRC-16 (poly 0x8005) of "123456789".
        val t = "123456789".toByteArray()
        assertEquals(0xF4, FlacEncoder.crc8(t))
        assertEquals(0xFEE8, FlacEncoder.crc16(t))
    }

    /** Bit-exact back through ffmpeg's FLAC decoder, when this machine has ffmpeg. */
    @Test
    fun decodesExactly() {
        val ffmpeg = listOf("/usr/bin/ffmpeg", "/usr/local/bin/ffmpeg", "/opt/homebrew/bin/ffmpeg").firstOrNull { File(it).canExecute() }
        assumeTrue("no ffmpeg", ffmpeg != null)
        for ((channels, frames) in listOf(2 to 48_000 * 3 + 1234, 1 to 4096 * 5, 2 to 777)) {
            val pcm = sound(frames, channels, channels + frames)
            // A silent stretch and a full-scale square: predictors and Rice codes at their edges.
            for (i in 0 until minOf(frames, 3000)) for (c in 0 until channels) pcm[i * channels + c] = 0
            if (frames > 9000) for (i in 6000 until 9000) for (c in 0 until channels) pcm[i * channels + c] = if ((i / 7) % 2 == 0) 32767 else -32768
            val f = File.createTempFile("flac", ".flac")
            val raw = File.createTempFile("flac", ".raw")
            try {
                f.writeBytes(encode(pcm, frames, channels))
                val p = ProcessBuilder(ffmpeg, "-v", "error", "-y", "-i", f.path, "-f", "s16le", raw.path).redirectErrorStream(true).start()
                val msg = p.inputStream.bufferedReader().readText()
                assertEquals(msg, 0, p.waitFor())
                assertTrue(msg, msg.isBlank())
                val b = java.nio.ByteBuffer.wrap(raw.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val back = ShortArray(b.remaining()).also { b.get(it) }
                assertArrayEquals(pcm, back)
            } finally {
                f.delete(); raw.delete()
            }
        }
    }

    private class Taken(val start: Long, val rate: Int, val channels: Int) : LosslessTape.Sink {
        var frames = 0
        var closed = false
        override fun write(pcm: ShortArray, frames: Int) { this.frames += frames }
        override fun close() { closed = true }
    }

    /** A chunk of 48 kHz sound every 50 ms (2400 frames), [n] of them from [fromMs]. */
    private fun feed(t: LosslessTape, fromMs: Long, n: Int, engine: Boolean = true, rate: Int = 48_000) {
        val v = ShortArray(rate / 20)
        for (k in 0 until n) t.add((fromMs + k * 50L) * 1000, rate, v, if (engine) v else null, v.size)
    }

    @Test
    fun keepsOnlyWhatVideosAskFor_lookBackIncluded() {
        val sinks = ArrayList<Taken>()
        val t = LosslessTape(holdMicros = 10_000_000L) { s, r, c -> Taken(s, r, c).also { sinks += it } }
        feed(t, 0, 200) // 0..10 s
        // A clip asked for after the fact, its look-back reaching 4 s back.
        t.want(6_000_000L, 9_000_000L)
        feed(t, 10_000, 400) // 10..30 s: everything up to 20 s decided
        assertEquals(1, sinks.size)
        assertEquals(6_000_000L, sinks[0].start)
        assertEquals(60 * 2400, sinks[0].frames)
        assertTrue(sinks[0].closed)
        assertEquals(2, sinks[0].channels)
    }

    @Test
    fun liveVideoUntilItStops_thenCloseWritesTheRest() {
        val sinks = ArrayList<Taken>()
        val t = LosslessTape(holdMicros = 10_000_000L) { s, r, c -> Taken(s, r, c).also { sinks += it } }
        t.want(2_000_000L, Long.MAX_VALUE)
        feed(t, 0, 100) // 0..5 s
        t.stopWanting(5_000_000L)
        feed(t, 5_000, 100) // 5..10 s
        t.close()
        assertEquals(1, sinks.size)
        assertEquals(60 * 2400, sinks[0].frames)
        assertTrue(sinks[0].closed)
    }

    @Test
    fun newFileWhenTheMicChanges() {
        val sinks = ArrayList<Taken>()
        val t = LosslessTape(holdMicros = 10_000_000L) { s, r, c -> Taken(s, r, c).also { sinks += it } }
        t.want(0, Long.MAX_VALUE)
        feed(t, 0, 20) // two mics
        feed(t, 1_000, 20, engine = false) // the receiver unplugged: the phone mic, one channel
        feed(t, 3_000, 20, engine = false) // a second's gap (the mic reopened)
        t.close()
        assertEquals(listOf(2, 1, 1), sinks.map { it.channels })
        assertEquals(listOf(0L, 1_000_000L, 3_000_000L), sinks.map { it.start })
        assertTrue(sinks.all { it.closed })
    }
}
