package com.ridetrack.app.diag

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.MediaCodec
import android.os.BatteryManager
import android.provider.MediaStore
import android.util.Range
import java.io.File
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
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.ridetrack.app.moments.ClipWriter
import com.ridetrack.app.moments.MomentLog
import com.ridetrack.app.moments.VideoEncoder
import com.ridetrack.telemetry.moments.RollingBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
 * both together in 4:3 and in 16:9. Version 2 adds heat readings through the check, how much of
 * the recent rides' Moments ran in low power, and two 5-second front-camera clips (frame rate
 * left free, then held at 30) saved to Movies/Keppo camera check to compare. Must not run during
 * a ride: it takes the cameras over.
 */
@OptIn(ExperimentalCamera2Interop::class)
class CameraCheck(private val context: Context) {

    private val main = ContextCompat.getMainExecutor(context)
    private val out = StringBuilder()
    private val verdict = mutableListOf<String>()

    /** Heat readings taken through the check: seconds since start, the step, and the reading. */
    private val heat = mutableListOf<Triple<Long, String, String>>()
    @Volatile private var stepName = "start"
    private val startedAt = System.currentTimeMillis()

    /** Runs the whole check; [onStep] gets a short line for the screen. Returns the report. */
    suspend fun run(onStep: (String) -> Unit): String = withContext(Dispatchers.Main) {
        val time = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date())
        out.appendLine("Keppo Moto camera check v2 · $time")
        out.appendLine("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        val startHeat = heatNow()
        out.appendLine("Heat at start: $startHeat")
        heatVerdict(startHeat)
        out.appendLine()

        fun step(text: String) {
            stepName = text.removeSuffix("…")
            onStep(text)
        }

        step("Reading past rides…")
        pastRides()

        step("Reading camera details…")
        val ids = staticInfo()

        val provider = providerOrNull()
        if (provider == null) {
            out.appendLine("CameraX couldn't start: no live tests.")
            return@withContext finish()
        }
        val owner = TestOwner()
        coroutineScope {
            val sampler: Job = launch {
                while (isActive) {
                    heat.add(Triple((System.currentTimeMillis() - startedAt) / 1000, stepName, heatNow()))
                    delay(HEAT_EVERY_MS)
                }
            }
            try {
                cameraXInfo(provider)
                step("Back camera alone…")
                single(provider, owner, CameraSelector.DEFAULT_BACK_CAMERA, "Back", ids)
                step("Front camera alone…")
                single(provider, owner, CameraSelector.DEFAULT_FRONT_CAMERA, "Front", ids)
                step("Front camera: free vs 30 fps…")
                frontFps(provider, owner)
                step("Both cameras, 4:3…")
                val ok43 = both(provider, owner, Size(1920, 1080), wide = false, tryZoom = true)
                step("Both cameras, 16:9…")
                val ok169 = both(provider, owner, Size(1920, 1080), wide = true, tryZoom = false)
                if (!ok169) {
                    step("Both cameras, 16:9 at 720p…")
                    both(provider, owner, Size(1280, 720), wide = true, tryZoom = false)
                }
                if (!ok43 && !ok169) verdict.add("Both cameras together: NO (couldn't film both at once)")
            } finally {
                runCatching { provider.unbindAll() }
                owner.destroy()
                sampler.cancel()
            }
        }
        out.appendLine("Heat at end: ${heatNow()}")
        out.appendLine()
        out.appendLine("HEAT THROUGH THE CHECK (every ${HEAT_EVERY_MS / 1000} s)")
        heat.forEach { (sec, what, reading) -> out.appendLine("  ${sec}s · $what · $reading") }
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
    private suspend fun both(p: ProcessCameraProvider, owner: TestOwner, size: Size, wide: Boolean, tryZoom: Boolean): Boolean {
        // 16:9 is how Moments films both: the front camera held at 30 fps, as it will be.
        val tag = (if (size.height >= 1080) "1080p" else "720p") + if (wide) " 16:9, front held at 30" else " 4:3"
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
                    ConcurrentCamera.SingleCameraConfig(backInfo.cameraSelector, UseCaseGroup.Builder().addUseCase(back.preview(size, wide)).build(), owner),
                    ConcurrentCamera.SingleCameraConfig(frontInfo.cameraSelector, UseCaseGroup.Builder().addUseCase(front.preview(size, wide, fps = if (wide) Range(30, 30) else null)).build(), owner),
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
        /** The last ~12 s of this camera's encoded video, for saving a test clip. */
        val buffer = RollingBuffer(12_000_000L)
        @Volatile var rotation = 0
        @Volatile var encoder: VideoEncoder? = null
        @Volatile var resolution: Size? = null
        @Volatile var lensId: String? = null
        @Volatile var focal: Float? = null
        @Volatile var zoom: Float? = null
        @Volatile var stab: Int? = null

        /** [wide] asks for 16:9 (else the camera's own 4:3); [fps] holds the frame rate in that range. */
        fun preview(size: Size, wide: Boolean = false, fps: Range<Int>? = null): Preview {
            val selector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
            if (wide) selector.setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
            val builder = Preview.Builder().setResolutionSelector(selector.build())
            val extender = Camera2Interop.Extender(builder)
            if (fps != null) extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fps)
            extender.setSessionCaptureCallback(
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
                    VideoEncoder(res, if (res.height >= 1080 || res.width >= 1920) 10_000_000 else 5_000_000, buffer)
                } catch (e: Exception) {
                    out.appendLine("  $label: video encoder unavailable (${e.message})")
                    request.willNotProvideSurface()
                    return@setSurfaceProvider
                }
                encoder?.release()
                encoder = enc
                resolution = res
                request.setTransformationInfoListener(main) { rotation = it.rotationDegrees }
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

        /** Saves the video from [fromMillis] to now as an MP4 in the cache; null if nothing usable. */
        fun clip(name: String, fromMillis: Long): File? {
            val fmt = encoder?.format ?: return null
            val (video, _) = buffer.extract(fromMillis * 1000, System.currentTimeMillis() * 1000)
            if (video.isEmpty()) return null
            val f = File(File(context.cacheDir, "camera-check").apply { mkdirs() }, name)
            return runCatching { ClipWriter.writeMp4(f, fmt, null, video, emptyList(), rotation) }.getOrNull()?.let { f }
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

    // ---- Front camera: free frame rate vs held at 30 --------------------------------------

    /** Films the front camera 5 s as today (frame rate free), then 5 s held at 30 fps, saving both. */
    private suspend fun frontFps(p: ProcessCameraProvider, owner: TestOwner) {
        out.appendLine("TEST: front camera, frame rate free vs held at 30 (16:9)")
        val cm = context.getSystemService(CameraManager::class.java)
        val frontId = runCatching { cm?.cameraIdList?.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT } }.getOrNull()
        val ranges = frontId?.let { id -> runCatching { cm?.getCameraCharacteristics(id)?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) }.getOrNull() }.orEmpty()
        out.appendLine("  Frame-rate ranges offered: ${if (ranges.isEmpty()) "?" else ranges.joinToString { "${it.lower}–${it.upper}" }}")
        // Held at 30: [30,30] if offered, else the 30-topped range with the highest floor.
        val held = ranges.filter { it.upper == 30 }.maxByOrNull { it.lower } ?: Range(30, 30)
        val saved = mutableListOf<String>()
        for ((label, fps) in listOf("free" to null, "held ${held.lower}–${held.upper}" to held)) {
            val probe = Probe("front $label")
            try {
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, probe.preview(Size(1920, 1080), wide = true, fps = fps))
                if (!probe.awaitFirstFrame()) {
                    out.appendLine("  $label: no frames within 5 s")
                    continue
                }
                delay(SETTLE_MS)
                val from = System.currentTimeMillis()
                val m = probe.measure(CLIP_MS)
                out.appendLine("  $label: ${m.line(emptyMap())}")
                val name = if (fps == null) "front-free.mp4" else "front-30fps.mp4"
                val file = probe.clip(name, from)
                val where = file?.let { saveToMovies(it) }
                if (where != null) saved.add(name)
                if (file == null) out.appendLine("    (clip couldn't be saved)")
                if (fps == null) verdict.add("Front, frame rate free: ${"%.0f".format(m.fps)} fps")
                else verdict.add("Front, held at ${held.lower}–${held.upper}: ${"%.0f".format(m.fps)} fps${if (m.fps < 27) " (didn't hold)" else ""}")
            } catch (e: Exception) {
                out.appendLine("  $label failed: ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                runCatching { p.unbindAll() }
                runCatching { delay(400) }
                probe.release()
            }
        }
        if (saved.isNotEmpty()) {
            out.appendLine("  Saved to Movies/Keppo camera check: ${saved.joinToString()}")
            verdict.add("Front clips to compare: Movies/Keppo camera check (${saved.joinToString()})")
        }
        out.appendLine()
    }

    /** Copies [file] into the phone's Movies/Keppo camera check (seen in Photos/Files); its name there, or null. */
    private fun saveToMovies(file: File): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Keppo camera check")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = runCatching { resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) }.getOrNull() ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { o -> file.inputStream().use { it.copyTo(o) } } ?: error("no stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            file.name
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        } finally {
            file.delete()
        }
    }

    // ---- Heat -------------------------------------------------------------------------------

    /** "severe · headroom 0.62 · battery 31.5 °C, not charging". */
    private fun heatNow(): String {
        val parts = mutableListOf<String>()
        parts += thermal() ?: "status ?"
        if (Build.VERSION.SDK_INT >= 30) {
            val h = runCatching { context.getSystemService(PowerManager::class.java)?.getThermalHeadroom(10) }.getOrNull()
            parts += "headroom ${if (h == null || h.isNaN()) "?" else "%.2f".format(h)}"
        }
        val battery = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val t = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        parts += "battery ${if (t == Int.MIN_VALUE) "?" else "%.1f °C".format(t / 10.0)}, ${if (plugged) "charging" else "not charging"}"
        return parts.joinToString(" · ")
    }

    private fun heatVerdict(reading: String) {
        val severe = reading.startsWith("severe") || reading.startsWith("critical") || reading.startsWith("emergency")
        verdict.add("Heat at start: $reading${if (severe) " → Moments films in low power at this level" else ""}")
    }

    // ---- Past rides -------------------------------------------------------------------------

    /** From each recent ride's Moments log: video sizes filmed, low-power starts, and time at each heat level. */
    private fun pastRides() {
        out.appendLine("PAST RIDES (Moments logs, newest first)")
        val logs = File(context.filesDir, "moments").listFiles().orEmpty()
            .map { File(it, MomentLog.FILE_NAME) }
            .filter { it.isFile }
            .sortedByDescending { it.lastModified() }
            .take(PAST_RIDES)
        if (logs.isEmpty()) {
            out.appendLine("  No Moments logs found.")
            out.appendLine()
            return
        }
        val day = SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH)
        var ridesLow = 0
        for (f in logs) {
            val lines = runCatching { f.readLines() }.getOrDefault(emptyList())
            val binds = lines.filter { "bound " in it && " camera:" in it }
            val lowBinds = binds.count { "(low power)" in it }
            val sizes = lines.mapNotNull { Regex("video format: \\S+ (\\d+x\\d+)").find(it)?.groupValues?.get(1) }
                .groupingBy { it }.eachCount()
            // Status lines (about every 30 s while riding) carry the heat level as "thermal=N".
            val levels = lines.mapNotNull { Regex("thermal=(\\d)").find(it)?.groupValues?.get(1)?.toIntOrNull() }
            val atSevere = levels.count { it >= PowerManager.THERMAL_STATUS_SEVERE }
            if (lowBinds > 0) ridesLow++
            out.appendLine("  Ride ${day.format(Date(f.lastModified()))} (ended): " +
                "camera starts ${binds.size}, in low power $lowBinds · " +
                "video ${if (sizes.isEmpty()) "?" else sizes.entries.joinToString { "${it.key}×${it.value}" }} · " +
                "heat readings ${levels.size}, severe or worse ${if (levels.isEmpty()) "?" else "${atSevere * 100 / levels.size}%"}")
        }
        verdict.add("Past rides with low-power filming: $ridesLow of ${logs.size}")
        out.appendLine()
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
        const val CLIP_MS = 5_000L
        const val HEAT_EVERY_MS = 3_000L
        const val PAST_RIDES = 10
    }
}
