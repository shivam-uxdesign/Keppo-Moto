package com.ridetrack.app.diag

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.MediaCodec
import android.os.Build
import android.os.PowerManager
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ConcurrentCamera
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.ridetrack.app.moments.VideoEncoder
import com.ridetrack.telemetry.moments.RollingBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.atan
import kotlin.math.roundToInt

/**
 * Test builds: what this phone lets the app do with its cameras, before dual-camera recording and
 * the 0.5× lens are built. Reads every camera's details, then films a few seconds through the same
 * path Moments uses (camera → H.264 encoder): each camera alone at 1× and at its lowest zoom, then
 * both together at 1080p and at 720p. Nothing is saved. Must not run during a ride: it takes the
 * cameras over.
 */
@OptIn(ExperimentalCamera2Interop::class)
class CameraCheck(private val context: Context) {

    private val main = ContextCompat.getMainExecutor(context)
    private val out = StringBuilder()
    private val verdict = mutableListOf<String>()

    /** Runs the whole check; [onStep] gets a short line for the screen. Returns the report. */
    suspend fun run(onStep: (String) -> Unit): String = withContext(Dispatchers.Main) {
        val time = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date())
        out.appendLine("Keppo Moto camera check · $time")
        out.appendLine("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        thermal()?.let { out.appendLine("Heat at start: $it") }
        out.appendLine()

        onStep("Reading camera details…")
        val ids = staticInfo()

        val provider = providerOrNull()
        if (provider == null) {
            out.appendLine("CameraX couldn't start: no live tests.")
            return@withContext finish()
        }
        val owner = TestOwner()
        try {
            cameraXInfo(provider)
            onStep("Back camera alone…")
            single(provider, owner, CameraSelector.DEFAULT_BACK_CAMERA, "Back", ids)
            onStep("Front camera alone…")
            single(provider, owner, CameraSelector.DEFAULT_FRONT_CAMERA, "Front", ids)
            onStep("Both cameras at 1080p…")
            val ok1080 = both(provider, owner, Size(1920, 1080), tryZoom = true)
            onStep("Both cameras at 720p…")
            val ok720 = both(provider, owner, Size(1280, 720), tryZoom = !ok1080)
            if (!ok1080 && !ok720) verdict.add("Both cameras together: NO (couldn't film both at once)")
        } finally {
            runCatching { provider.unbindAll() }
            owner.destroy()
        }
        thermal()?.let { out.appendLine("Heat at end: $it") }
        finish()
    }

    private fun finish(): String =
        buildString {
            appendLine("SUMMARY")
            verdict.forEach { appendLine("• $it") }
            appendLine()
            append(out)
        }

    // ---- What the phone says (Camera2) -----------------------------------------------------

    /** Every camera the phone lists, and the lenses behind each; returns camera id → short name. */
    private fun staticInfo(): Map<String, String> {
        val names = mutableMapOf<String, String>()
        val cm = context.getSystemService(CameraManager::class.java) ?: return names
        val concurrentFeature = Build.VERSION.SDK_INT >= 30 && context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_CONCURRENT)
        out.appendLine("PHONE SAYS")
        out.appendLine("Both cameras at once (system feature): ${if (Build.VERSION.SDK_INT < 30) "needs Android 11" else yesNo(concurrentFeature)}")
        if (Build.VERSION.SDK_INT >= 30) {
            val sets = runCatching { cm.concurrentCameraIds }.getOrNull().orEmpty()
            out.appendLine("Camera pairs that can run together: ${if (sets.isEmpty()) "none" else sets.joinToString { it.sorted().joinToString("+", "[", "]") }}")
        }
        out.appendLine()
        val listed = runCatching { cm.cameraIdList.toList() }.getOrDefault(emptyList())
        val seen = mutableSetOf<String>()
        for (id in listed) {
            describe(cm, id, physicalOf = null, names)
            seen += id
            val c = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
            if (Build.VERSION.SDK_INT >= 28) {
                for (pid in c.physicalCameraIds) if (pid !in seen) {
                    describe(cm, pid, physicalOf = id, names)
                    seen += pid
                }
            }
        }
        return names
    }

    private fun describe(cm: CameraManager, id: String, physicalOf: String?, names: MutableMap<String, String>) {
        val c = runCatching { cm.getCameraCharacteristics(id) }.getOrElse {
            out.appendLine("Camera $id: can't read (${it.message})")
            return
        }
        val facing = when (c.get(CameraCharacteristics.LENS_FACING)) {
            CameraCharacteristics.LENS_FACING_BACK -> "back"
            CameraCharacteristics.LENS_FACING_FRONT -> "front"
            CameraCharacteristics.LENS_FACING_EXTERNAL -> "external"
            else -> "?"
        }
        val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
        val sensor = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val fov = if (focal != null && sensor != null && focal > 0f) (2 * Math.toDegrees(atan(sensor.width / (2.0 * focal)))).roundToInt() else null
        val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toSet().orEmpty()
        val logical = Build.VERSION.SDK_INT >= 28 && CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA in caps
        val level = when (c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "legacy"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "limited"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "full"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "level 3"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "external"
            else -> "?"
        }
        val ois = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
        val vstab = c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)?.toSet().orEmpty()
        val eis = CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON in vstab
        val previewStab = Build.VERSION.SDK_INT >= 33 && CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION in vstab
        val zoom = if (Build.VERSION.SDK_INT >= 30) c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) else null
        val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = runCatching { map?.getOutputSizes(MediaCodec::class.java)?.toList() }.getOrNull().orEmpty()
        val biggest = sizes.maxByOrNull { it.width.toLong() * it.height }
        val has1080 = sizes.any { it.width == 1920 && it.height == 1080 }

        val name = "$facing${if (physicalOf != null) " lens" else ""} $id"
        names[id] = name
        out.appendLine(if (physicalOf != null) "  Lens $id (inside camera $physicalOf), $facing" else "Camera $id, $facing")
        val pad = if (physicalOf != null) "    " else "  "
        out.appendLine("${pad}Focal ${focal?.let { "%.2f mm".format(it) } ?: "?"} · view ${fov?.let { "$it°" } ?: "?"} · $level")
        if (zoom != null) out.appendLine("${pad}Zoom ${"%.2f".format(zoom.lower)}× to ${"%.2f".format(zoom.upper)}×")
        if (logical) out.appendLine("${pad}Joins several lenses: ${if (Build.VERSION.SDK_INT >= 28) c.physicalCameraIds.joinToString() else "?"}")
        out.appendLine("${pad}Optical stabilisation ${yesNo(ois)} · video stabilisation ${yesNo(eis)}${if (previewStab) " · preview stabilisation yes" else ""}")
        out.appendLine("${pad}Biggest video size ${biggest?.let { "${it.width}×${it.height}" } ?: "?"} · 1080p ${yesNo(has1080)}")
        if (physicalOf == null && !logical && Build.VERSION.SDK_INT >= 28 && c.physicalCameraIds.isNotEmpty()) {
            out.appendLine("${pad}Lenses: ${c.physicalCameraIds.joinToString()}")
        }
    }

    // ---- What CameraX offers --------------------------------------------------------------

    private fun cameraXInfo(p: ProcessCameraProvider) {
        out.appendLine()
        out.appendLine("APP CAN USE (CameraX)")
        for (info in p.availableCameraInfos) {
            val id = runCatching { Camera2CameraInfo.from(info).cameraId }.getOrDefault("?")
            val z = info.zoomState.value
            out.appendLine("Camera $id (${facingOf(info)}): zoom ${z?.let { "%.2f×–%.2f×".format(it.minZoomRatio, it.maxZoomRatio) } ?: "?"}")
        }
        val pairs = runCatching { p.availableConcurrentCameraInfos }.getOrDefault(emptyList())
        out.appendLine(
            "Pairs CameraX can run together: " +
                if (pairs.isEmpty()) "none" else pairs.joinToString { pair -> pair.joinToString("+", "[", "]") { "${runCatching { Camera2CameraInfo.from(it).cameraId }.getOrDefault("?")} ${facingOf(it)}" } },
        )
        out.appendLine()
    }

    // ---- Live tests -------------------------------------------------------------------------

    /** One camera alone: film at 1×, then at its lowest zoom, and see which lens answers. */
    private suspend fun single(p: ProcessCameraProvider, owner: TestOwner, selector: CameraSelector, label: String, names: Map<String, String>) {
        out.appendLine("TEST: $label camera alone (1080p)")
        if (!runCatching { p.hasCamera(selector) }.getOrDefault(false)) {
            out.appendLine("  No $label camera.")
            out.appendLine()
            return
        }
        val probe = Probe(label)
        try {
            p.unbindAll()
            val cam = p.bindToLifecycle(owner, selector, probe.preview(Size(1920, 1080)))
            if (!probe.awaitFirstFrame()) {
                out.appendLine("  No frames came within 5 s.")
                verdict.add("$label camera: didn't film in the test")
                return
            }
            delay(SETTLE_MS)
            val one = probe.measure(MEASURE_MS)
            out.appendLine("  1×: ${one.line(names)}")
            val min = cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
            if (min < 0.99f) {
                val set = awaitZoom(cam, min)
                delay(SETTLE_MS)
                val wide = probe.measure(MEASURE_MS)
                out.appendLine("  ${"%.2f".format(min)}×${if (!set) " (zoom refused)" else ""}: ${wide.line(names)}")
                val switched = wide.lensId != null && wide.lensId != one.lensId
                val widerFocal = wider(wide.focal, one.focal)
                val how = when {
                    switched -> "switches to lens ${wide.lensId}"
                    widerFocal -> "wider lens engaged"
                    else -> "lens change not confirmed"
                }
                verdict.add("$label ${ratioText(min)}: YES ($how)")
            } else {
                out.appendLine("  Lowest zoom is 1×: no wider lens offered to apps.")
                verdict.add("$label wide (below 1×): NO (lowest zoom offered is 1×)")
            }
        } catch (e: Exception) {
            out.appendLine("  Failed: ${e.javaClass.simpleName}: ${e.message}")
            verdict.add("$label camera: test failed (${e.javaClass.simpleName})")
        } finally {
            runCatching { p.unbindAll() }
            runCatching { delay(400) } // let the cameras close before the encoders go; skipped if cancelled
            probe.release()
            out.appendLine()
        }
    }

    /** Both cameras at once, each into its own encoder. Returns true if both filmed. */
    private suspend fun both(p: ProcessCameraProvider, owner: TestOwner, size: Size, tryZoom: Boolean): Boolean {
        val tag = if (size.height >= 1080) "1080p" else "720p"
        out.appendLine("TEST: both cameras together ($tag each)")
        val pairs = runCatching { p.availableConcurrentCameraInfos }.getOrDefault(emptyList())
        val pair = pairs.firstOrNull { pr -> pr.any { facingOf(it) == "back" } && pr.any { facingOf(it) == "front" } }
        if (pair == null) {
            out.appendLine("  CameraX lists no back+front pair: skipped.")
            out.appendLine()
            return false
        }
        val backInfo = pair.first { facingOf(it) == "back" }
        val frontInfo = pair.first { facingOf(it) == "front" }
        val back = Probe("back")
        val front = Probe("front")
        try {
            p.unbindAll()
            val cc: ConcurrentCamera = p.bindToLifecycle(
                listOf(
                    ConcurrentCamera.SingleCameraConfig(backInfo.cameraSelector, UseCaseGroup.Builder().addUseCase(back.preview(size)).build(), owner),
                    ConcurrentCamera.SingleCameraConfig(frontInfo.cameraSelector, UseCaseGroup.Builder().addUseCase(front.preview(size)).build(), owner),
                ),
            )
            val b = back.awaitFirstFrame()
            val f = front.awaitFirstFrame()
            if (!b || !f) {
                out.appendLine("  Frames within 5 s: back ${yesNo(b)}, front ${yesNo(f)}")
                verdict.add("Both cameras at $tag: NO (${if (!b && !f) "neither" else if (!b) "back" else "front"} camera gave no frames)")
                return false
            }
            delay(SETTLE_MS)
            val mb = back.measureWith(front, BOTH_MS)
            out.appendLine("  Back: ${mb.first.line(emptyMap())}")
            out.appendLine("  Front: ${mb.second.line(emptyMap())}")
            val fpsLow = minOf(mb.first.fps, mb.second.fps)
            verdict.add(
                "Both cameras at $tag: YES (back ${mb.first.sizeText}, front ${mb.second.sizeText}, " +
                    "${"%.0f".format(mb.first.fps)}/${"%.0f".format(mb.second.fps)} fps${if (fpsLow < 24) ", choppy" else ""})",
            )
            val backCam: Camera? = cc.cameras.firstOrNull { cam -> facingOf(cam.cameraInfo) == "back" }
            if (backCam != null) {
                val min = backCam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
                out.appendLine("  Back zoom while both run: ${"%.2f".format(min)}× lowest")
                if (tryZoom) {
                    if (min < 0.99f) {
                        val set = awaitZoom(backCam, min)
                        delay(SETTLE_MS)
                        val wide = back.measure(MEASURE_MS)
                        out.appendLine("  Back at ${"%.2f".format(min)}×${if (!set) " (zoom refused)" else ""}: ${wide.line(emptyMap())}")
                        val widerFocal = wider(wide.focal, mb.first.focal)
                        verdict.add("Back ${ratioText(min)} while both run: ${if (set) "YES" else "NO"}${if (set && !widerFocal) " (lens change not confirmed)" else ""}")
                    } else {
                        verdict.add("Back wide while both run: NO (locked to 1×)")
                    }
                }
            }
            return true
        } catch (e: Exception) {
            out.appendLine("  Failed: ${e.javaClass.simpleName}: ${e.message}")
            verdict.add("Both cameras at $tag: NO (${e.javaClass.simpleName})")
            return false
        } finally {
            runCatching { p.unbindAll() }
            runCatching { delay(400) } // let the cameras close before the encoders go; skipped if cancelled
            back.release()
            front.release()
            out.appendLine()
        }
    }

    private suspend fun awaitZoom(cam: Camera, ratio: Float): Boolean {
        val f = cam.cameraControl.setZoomRatio(ratio)
        return withTimeoutOrNull(3_000) {
            suspendCancellableCoroutine { cont ->
                f.addListener({ cont.resume(runCatching { f.get() }.isSuccess) }, main)
            }
        } ?: false
    }

    // ---- One camera's stream -----------------------------------------------------------------

    /** A Preview feeding a real Moments encoder, plus what each finished frame reports. */
    private inner class Probe(val label: String) {
        @Volatile var encoder: VideoEncoder? = null
        @Volatile var resolution: Size? = null
        @Volatile var lensId: String? = null
        @Volatile var focal: Float? = null
        @Volatile var zoom: Float? = null
        @Volatile var stab: Int? = null

        fun preview(size: Size): Preview {
            val builder = Preview.Builder().setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .build(),
            )
            Camera2Interop.Extender(builder).setSessionCaptureCallback(
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                        if (Build.VERSION.SDK_INT >= 29) lensId = result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID)
                        focal = result.get(CaptureResult.LENS_FOCAL_LENGTH)
                        if (Build.VERSION.SDK_INT >= 30) zoom = result.get(CaptureResult.CONTROL_ZOOM_RATIO)
                        stab = result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE)
                    }
                },
            )
            val pv = builder.build()
            pv.setSurfaceProvider(main) { request ->
                val res = request.resolution
                val enc = try {
                    VideoEncoder(res, if (res.height >= 1080 || res.width >= 1920) 10_000_000 else 5_000_000, RollingBuffer(5_000_000L))
                } catch (e: Exception) {
                    out.appendLine("  $label: video encoder unavailable (${e.message})")
                    request.willNotProvideSurface()
                    return@setSurfaceProvider
                }
                encoder?.release()
                encoder = enc
                resolution = res
                request.provideSurface(enc.inputSurface, main) {
                    enc.release()
                    if (encoder === enc) encoder = null
                }
            }
            return pv
        }

        suspend fun awaitFirstFrame(): Boolean =
            withTimeoutOrNull(5_000) {
                while ((encoder?.frames ?: 0L) == 0L) delay(100)
                true
            } ?: false

        suspend fun measure(ms: Long): Sample {
            val f0 = encoder?.frames ?: 0L
            val t0 = System.currentTimeMillis()
            delay(ms)
            return snapshot(f0, t0)
        }

        /** Measures this and [other] over the same window. */
        suspend fun measureWith(other: Probe, ms: Long): Pair<Sample, Sample> {
            val a0 = encoder?.frames ?: 0L
            val b0 = other.encoder?.frames ?: 0L
            val t0 = System.currentTimeMillis()
            delay(ms)
            return snapshot(a0, t0) to other.snapshot(b0, t0)
        }

        fun snapshot(f0: Long, t0: Long): Sample {
            val secs = (System.currentTimeMillis() - t0) / 1000.0
            val frames = (encoder?.frames ?: 0L) - f0
            return Sample(resolution, if (secs > 0) frames / secs else 0.0, lensId, focal, zoom, stab)
        }

        fun release() {
            encoder?.release()
            encoder = null
        }
    }

    private class Sample(val size: Size?, val fps: Double, val lensId: String?, val focal: Float?, val zoom: Float?, val stab: Int?) {
        val sizeText: String get() = size?.let { "${it.width}×${it.height}" } ?: "?"
        fun line(names: Map<String, String>): String = buildString {
            append(sizeText)
            append(" · ${"%.1f".format(fps)} fps")
            if (zoom != null) append(" · zoom ${"%.2f".format(zoom)}×")
            if (focal != null) append(" · focal ${"%.2f".format(focal)} mm")
            if (lensId != null) append(" · lens ${names[lensId] ?: lensId}")
            if (stab != null) append(" · stabilisation ${if (stab == 0) "off" else "on ($stab)"}")
        }
    }

    // ---- Small helpers --------------------------------------------------------------------

    private suspend fun providerOrNull(): ProcessCameraProvider? = runCatching {
        val f = ProcessCameraProvider.getInstance(context)
        suspendCancellableCoroutine { cont ->
            f.addListener({
                try {
                    cont.resume(f.get())
                } catch (e: Exception) {
                    cont.resumeWithException(e)
                }
            }, main)
        }
    }.getOrNull()

    private fun facingOf(info: CameraInfo): String = when (info.lensFacing) {
        CameraSelector.LENS_FACING_BACK -> "back"
        CameraSelector.LENS_FACING_FRONT -> "front"
        else -> "other"
    }

    private fun thermal(): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        return when (context.getSystemService(PowerManager::class.java)?.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "light"
            PowerManager.THERMAL_STATUS_MODERATE -> "moderate"
            PowerManager.THERMAL_STATUS_SEVERE -> "severe"
            PowerManager.THERMAL_STATUS_CRITICAL -> "critical"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "emergency"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "shutdown"
            else -> null
        }
    }

    /** True if focal length [now] is clearly shorter (a wider lens) than [before]. */
    private fun wider(now: Float?, before: Float?) = now != null && before != null && now < before - 0.1f

    private fun yesNo(b: Boolean) = if (b) "yes" else "no"

    private fun ratioText(min: Float) = "${"%.1f".format(min).removeSuffix(".0")}×"

    /** A lifecycle that's resumed for the length of the check. */
    private class TestOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }

    private companion object {
        const val SETTLE_MS = 1_500L
        const val MEASURE_MS = 3_000L
        const val BOTH_MS = 5_000L
    }
}
