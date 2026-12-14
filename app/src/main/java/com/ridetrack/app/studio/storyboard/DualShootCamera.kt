package com.ridetrack.app.studio.storyboard

import android.annotation.SuppressLint
import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ConcurrentCamera
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.ridetrack.app.moments.DualPair
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

/**
 * Shoot mode with "Both cameras" on: the shot's camera films with sound into the take, and the
 * other camera films beside it, picture only, as `<take>.pair.mp4` with its `.pair.json` (as
 * Moments does), so the take can be laid out like any moment from both cameras.
 */
class DualShootCamera(private val context: Context) {
    private var provider: ProcessCameraProvider? = null
    private var mainCapture: VideoCapture<Recorder>? = null
    private var pairCapture: VideoCapture<Recorder>? = null
    private var mainFront = false
    private var main: Recording? = null
    private var pair: Recording? = null

    /**
     * Binds both cameras, the shot's ([front] or back) shown on [surface]. False when the phone
     * can't film with both (nothing is bound then).
     */
    suspend fun bind(owner: LifecycleOwner, front: Boolean, surface: Preview.SurfaceProvider): Boolean {
        val p = provider ?: suspendCancellableCoroutine<ProcessCameraProvider?> { cont ->
            val f = ProcessCameraProvider.getInstance(context)
            f.addListener({ cont.resume(runCatching { f.get() }.getOrNull()) }, ContextCompat.getMainExecutor(context))
        }?.also { provider = it } ?: return false
        val facingMain = if (front) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
        val facingPair = if (front) CameraSelector.LENS_FACING_BACK else CameraSelector.LENS_FACING_FRONT
        val pairInfos = runCatching { p.availableConcurrentCameraInfos }.getOrDefault(emptyList())
            .firstOrNull { l -> l.any { it.lensFacing == facingMain } && l.any { it.lensFacing == facingPair } } ?: return false
        val quality = QualitySelector.from(Quality.FHD, androidx.camera.video.FallbackStrategy.lowerQualityOrHigherThan(Quality.HD))
        // Each camera steadied where it can (left alone, the back camera shook with both filming).
        fun capture(camFront: Boolean) = VideoCapture.Builder(Recorder.Builder().setQualitySelector(quality).build())
            .also { com.ridetrack.app.moments.CameraSteady.apply(context, it, front = camFront, label = if (camFront) "front" else "back") }
            .build()
        val mc = capture(front)
        val pc = capture(!front)
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(surface) }
        return runCatching {
            p.unbindAll()
            p.bindToLifecycle(
                listOf(
                    ConcurrentCamera.SingleCameraConfig(pairInfos.first { it.lensFacing == facingMain }.cameraSelector, UseCaseGroup.Builder().addUseCase(preview).addUseCase(mc).build(), owner),
                    ConcurrentCamera.SingleCameraConfig(pairInfos.first { it.lensFacing == facingPair }.cameraSelector, UseCaseGroup.Builder().addUseCase(pc).build(), owner),
                ),
            )
            mainCapture = mc
            pairCapture = pc
            mainFront = front
            true
        }.getOrElse {
            runCatching { p.unbindAll() }
            false
        }
    }

    /**
     * Films into [file] (with sound) and its pair beside it. [onDone] gets the take, or null and
     * why, once both have stopped.
     */
    @SuppressLint("MissingPermission")
    fun start(file: File, onDone: (File?, String?) -> Unit): Boolean {
        val mc = mainCapture ?: return false
        val pc = pairCapture ?: return false
        val pairFile = DualPair.file(file, clip = true)
        val exec = ContextCompat.getMainExecutor(context)
        var mainStart = 0L
        var pairStart = 0L
        var mainResult: Pair<Boolean, String?>? = null
        var pairOk: Boolean? = null
        fun finish() {
            val m = mainResult ?: return
            val pOk = pairOk ?: return
            if (m.first && pOk && pairFile.isFile && mainStart > 0 && pairStart > 0) {
                DualPair.write(file, DualPair.Info(if (mainFront) "back" else "front", pairStart - mainStart))
            } else {
                pairFile.delete()
                DualPair.infoFile(file).delete()
            }
            onDone(file.takeIf { m.first && it.isFile }, m.second)
        }
        main = mc.output.prepareRecording(context, FileOutputOptions.Builder(file).build()).withAudioEnabled().start(exec) { e ->
            if (e is VideoRecordEvent.Start) mainStart = System.currentTimeMillis()
            if (e is VideoRecordEvent.Finalize) {
                main = null
                mainResult = (!e.hasError() || file.isFile) to (if (e.hasError() && !file.isFile) "Couldn't save the take (${e.error}). Try again." else null)
                finish()
            }
        }
        pair = runCatching {
            pc.output.prepareRecording(context, FileOutputOptions.Builder(pairFile).build()).start(exec) { e ->
                if (e is VideoRecordEvent.Start) pairStart = System.currentTimeMillis()
                if (e is VideoRecordEvent.Finalize) {
                    pair = null
                    pairOk = !e.hasError() || pairFile.isFile
                    finish()
                }
            }
        }.getOrElse {
            pairOk = false
            null
        }
        return true
    }

    val recording: Boolean get() = main != null

    fun stop() {
        main?.stop()
        pair?.stop()
    }

    fun unbind() {
        stop()
        runCatching { provider?.unbindAll() }
        mainCapture = null
        pairCapture = null
    }
}
