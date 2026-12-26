package com.ridetrack.app

import com.ridetrack.telemetry.moments.VoiceModel
import com.ridetrack.telemetry.moments.VoiceTrees
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** The voice model on the phone matches the Python reference it was trained with (tools/voice-model/cref.py). */
class VoiceModelTest {
    private fun signal(chunks: Int): ShortArray {
        var seed = 12345L
        val n = chunks * VoiceModel.N
        return ShortArray(n) { i ->
            seed = (1103515245L * seed + 12345L) % (1L shl 31)
            val nz = seed.toDouble() / (1L shl 31) - 0.5
            val t = i / 44_100.0
            val amp = if ((i / VoiceModel.N) % 10 < 6) 0.15 else 0.01
            floor((amp * sin(2 * PI * 150 * t) + amp * 0.5 * sin(2 * PI * 300 * t) + 0.02 * nz) * 32767).toInt().toShort()
        }
    }

    /** A stand-in for YAMNet that shows the 16 kHz buffer's order. */
    private val stub: (FloatArray) -> FloatArray = { x -> FloatArray(VoiceModel.YAM_OUT) { x[(it * 29) % VoiceModel.YAM_IN] * 10 } }

    @Test fun matchesTheReference() {
        val h = signal(40)
        val model = VoiceModel(stub)
        val trees = VoiceTrees.read(File("src/main/assets/voice_trees.bin").readBytes())
        assertEquals(300, trees.trees)
        val xs = (0 until 40).map { c -> model.step(h.copyOfRange(c * VoiceModel.N, (c + 1) * VoiceModel.N), VoiceModel.N, 0.3f, 72f) }
        assertEquals(VoiceModel.INPUTS, xs.last().size)
        val idx = intArrayOf(0, 7, 9, 12, 15, 20, 40, 63, 64, 100, 584, 585, 700, 1105, 1106, 1125, 1145)
        val want = doubleArrayOf(0.0, 0.241797326, 0.854793525, 0.848416305, 0.72, -7.02197391, 0.217282812, 0.72, -0.103106387, -0.124997079, 0.375763357, -0.0805677965, 0.732301133, 0.329675852, -140.033799, 4.66543187, 2.77931879)
        idx.forEachIndexed { k, i -> assertEquals("input $i", want[k], xs.last()[i], 1e-4 * maxOf(1.0, kotlin.math.abs(want[k]))) }
        val p = doubleArrayOf(0.422675, 0.430679, 0.430679, 0.389375, 0.369139, 0.388226, 0.438655, 0.441071, 0.458380, 0.541237)
        p.forEachIndexed { k, v -> assertEquals("chunk ${30 + k}", v, trees.predict(xs[30 + k]), 1e-3) }
    }

    @Test fun silenceIsNotTalk() {
        val model = VoiceModel { null }
        val trees = VoiceTrees.read(File("src/main/assets/voice_trees.bin").readBytes())
        val z = ShortArray(VoiceModel.N)
        var p = 1.0
        repeat(40) { p = trees.predict(model.step(z, VoiceModel.N, 0f, 50f)) }
        assert(p < VoiceModel.TALK_MIN) { "silence read as talk: $p" }
    }
}
