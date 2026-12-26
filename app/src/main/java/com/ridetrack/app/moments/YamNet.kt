package com.ridetrack.app.moments

import android.content.Context
import android.util.Log
import com.ridetrack.telemetry.moments.VoiceModel
import com.ridetrack.telemetry.moments.VoiceTrees
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * YAMNet (Apache-2.0, Google): 521 sound scores (speech, wind, engine, music…) for the last
 * 0.975 s of 16 kHz sound, on the phone (LiteRT). One per app: runs are serialised, so two
 * recordings overlapping at a restart can share it.
 */
class YamNet private constructor(private val interpreter: Interpreter) {
    private val input = ByteBuffer.allocateDirect(VoiceModel.YAM_IN * 4).order(ByteOrder.nativeOrder())
    private val output = arrayOf(FloatArray(VoiceModel.YAM_OUT))

    @Synchronized
    fun scores(x: FloatArray): FloatArray? = runCatching {
        input.clear()
        input.asFloatBuffer().put(x)
        interpreter.run(input, output)
        output[0].copyOf()
    }.getOrElse {
        Log.w(TAG, "YAMNet failed", it)
        null
    }

    companion object {
        private const val TAG = "YamNet"
        @Volatile private var shared: Result<YamNet>? = null
        @Volatile private var trees: Result<VoiceTrees>? = null

        /** Null if the model can't be loaded (then the old voice checks decide). */
        fun get(context: Context): YamNet? = synchronized(this) {
            (shared ?: runCatching {
                val bytes = context.assets.open("yamnet.tflite").use { it.readBytes() }
                val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes)
                buf.rewind()
                YamNet(Interpreter(buf, Interpreter.Options().setNumThreads(1)))
            }.onFailure { Log.e(TAG, "couldn't load YAMNet", it) }.also { shared = it }).getOrNull()
        }

        /** The rider's voice model's trees; null if they can't be read. */
        fun trees(context: Context): VoiceTrees? = synchronized(this) {
            (trees ?: runCatching { VoiceTrees.read(context.assets.open("voice_trees.bin").use { it.readBytes() }) }
                .onFailure { Log.e(TAG, "couldn't load the voice model", it) }.also { trees = it }).getOrNull()
        }
    }
}
