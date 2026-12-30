package com.ridetrack.app.moments

import android.Manifest
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaFormat
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.util.Size
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ConcurrentCamera
import androidx.camera.core.UseCase
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.LifecycleOwner
import com.ridetrack.app.data.MomentSettings
import com.ridetrack.telemetry.moments.RollingBuffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.Executors
import com.ridetrack.app.BuildConfig
import java.io.File
import java.util.UUID
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume

/**
 * Background capture for Moments, owned by the ride's foreground service.
 *
 * The selfie camera streams into a hardware H.264 encoder and the mic into AAC, both
 * into a [RollingBuffer] of the last ~45 s. Nothing touches storage until a request comes
 * in: a clip is cut from the buffer once its after-window has passed; a photo uses the
 * same camera session. The ride never depends on any of this. Every failure here only
 * pauses Moments, and every step is written to the ride's [MomentLog].
 */
class MomentRecorder(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val repo: MomentRepository,
    private val hub: MomentsHub,
    private val settings: MomentSettings,
    private val landscapeMount: Boolean,
    private val scope: CoroutineScope,
    rideId: String,
    /** Where a mic the app had to move back is noted once per ride, for Send details. */
    private val errors: com.ridetrack.app.diag.ErrorLog? = null,
) {
    private val buffer = RollingBuffer()
    /** Which side is the helmet mic: the setting, until the app swaps them mid-ride (or Undo). */
    @Volatile private var swapNow = settings.swapMics
    /** Joins a clip that starts where (or soon after) the last one ended into it, right after it's saved. */
    private val merger = MomentMerger(context, repo)
    private val mergeLock = kotlinx.coroutines.sync.Mutex()
    /** The last clip saved: (start, end) on the wall clock, for continuing it live. */
    @Volatile private var lastClip: Pair<Long, Long>? = null
    private val requests = Channel<MomentRequest>(Channel.UNLIMITED)
    private val main = ContextCompat.getMainExecutor(context)
    private val log = MomentLog(File(repo.dir(rideId), MomentLog.FILE_NAME))

    /** Both mics exactly as recorded, for every video's stretch (look-back included): FLAC files in the ride's sound folder. */
    private val lossless = LosslessFiles(repo.dir(rideId), log::log)
    private val tape = com.ridetrack.telemetry.moments.LosslessTape(open = lossless::open)

    /** The ride's wireless dropouts (both mics), their ms, and the helmet mic's seconds near full scale of all heard. */
    private var rideDropouts = 0
    private var rideDropoutMs = 0L
    private var rideHot = 0
    private var rideSeconds = 0

    /** The receiver started copying one mic while a video was filming: reopen once it ends, not mid-video. */
    @Volatile private var reopenAfterVideo = false

    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null

    @Volatile private var encoder: VideoEncoder? = null
    @Volatile private var rotationDegrees = 0
    /** Formats of the stream that's in the buffer; outlive the encoder that made them. */
    @Volatile private var videoFormat: MediaFormat? = null
    private var audio: AudioEncoder? = null
    /** Silero, loaded once per ride when "Film when I speak" is on. */
    private val vad: SileroVad? by lazy {
        if (!settings.voice) null
        else SileroVad.load(context).also { log.log(if (it != null) "voice detector ready" else "voice detector unavailable: loudness only") }
    }
    /** A second Silero for the engine side (two mics): tells whether the voice is on the side set as Voice. */
    private val engineVad: SileroVad? by lazy { if (!settings.voice || !settings.twoMics) null else SileroVad.load(context) }
    /** Tester builds: every voice chunk's readings, exported with the ride, to replay and tune the speech rules. */
    private val trace: VoiceTrace? = if (BuildConfig.TEST_BUILD && settings.voice) VoiceTrace(File(repo.dir(rideId), VoiceTrace.FILE_NAME)) else null
    /** Tester builds: the voice detector on de-winded audio, logged in the trace only (never decides). */
    /** The rider's voice model's parts (loaded once); null = the old voice checks decide. */
    private val voiceYam: YamNet? by lazy { if (!settings.voice) null else YamNet.get(context) }
    private val voiceTrees: com.ridetrack.telemetry.moments.VoiceTrees? by lazy { if (!settings.voice) null else YamNet.trees(context) }
    private val dewindVad: SileroVad? by lazy { if (trace == null) null else SileroVad.load(context) }
    /** The mic [audio] records from. */
    private var audioMic: MicChoice? = null
    /** The headset dropped call mode: skip it until the camera next restarts (no retry loop). */
    private var headsetSkipped = false
    private var micCheck: Job? = null
    private var inCall = false
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) {
            logMics("connected", added)
            micsChanged()
        }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) {
            logMics("disconnected", removed)
            micsChanged()
        }
    }
    /** A mic that dropped out is only switched back to once it stays connected. */
    private val micStability = MicStability()
    private val routing = MicRouting()
    /** The kind of mic Android really records from now (may differ from [audioMic]). */
    @Volatile private var routedMic: MicType? = null
    /** The external mic used last this ride, so Automatic can say which one went missing. */
    private var lastExternal: MicChoice? = null
    private var powerReceiver: BroadcastReceiver? = null

    private val reasons = linkedSetOf<PauseReason>()
    private var videoBound = false
    /** Hot ([HeatRule]): keep filming, but smaller and lighter. */
    private var lowPower = false
    private var boundLowPower = false
    private var bindAtMillis = 0L
    private var watchdogRebinds = 0
    private var worker: Job? = null
    private var watcher: Job? = null
    private var idleJob: Job? = null
    private var retryJob: Job? = null
    private var thermalListener: PowerManager.OnThermalStatusChangedListener? = null

    // ---- Both cameras: the other camera films beside the main one, picture only ----------------
    private val pairBuffer = RollingBuffer()
    @Volatile private var pairEncoder: VideoEncoder? = null
    @Volatile private var pairFormat: MediaFormat? = null
    @Volatile private var pairRotation = 0
    private var pairCapture: ImageCapture? = null
    /** The pair camera takes its own photos; false = its photo is the newest frame of its video. */
    @Volatile private var pairPhotos = false
    /** "Both cameras" is on; it can be switched during the ride ([setBothCameras]). */
    @Volatile private var bothWanted = settings.bothCameras
    /** The phone couldn't run both cameras this ride: one camera until the setting is switched again. */
    private var bothFailed = false
    /** The other camera filming now ("back" or "front"); null = one camera. */
    @Volatile private var pairBound: String? = null

    /** A long video being filmed (yours, or GPS lost); event clips wait until it stops. */
    private class Live(val rec: LiveRecording, val request: MomentRequest.StartLive, val pair: LiveRecording? = null) {
        /** Events filmed in a chain video; more join while it runs. */
        val types = request.types.toMutableSet()
        var peakValue = request.peakValue
    }
    @Volatile private var live: Live? = null
    private val liveLock = Mutex()
    /** Show the camera on the HUD: only while you film on purpose. */
    @Volatile private var viewfinderWanted = false
    @Volatile private var liveStarting = false
    private var viewfinderBound = false
    private var usingFront = false
    /** Your video wants the back camera (road view, or filming off the bike); back to selfie when it stops. */
    @Volatile private var wantBack = false
    /** The back camera is the one bound now. */
    private var boundBack = false
    /** Bumped for every new encoder session, so a start can wait for a fresh stream. */
    @Volatile private var encoderSession = 0
    private val analysisExecutor = Executors.newSingleThreadExecutor()

    /**
     * Writing and joining clips, below the mic's thread: on 9 Dec every lost bit of mic sound
     * came within 30 s of a save or a join.
     */
    private val saving = Executors.newSingleThreadExecutor { r ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }, "moments-save").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private var lastViewfinderMillis = 0L

    private val targetRotation get() = if (landscapeMount) Surface.ROTATION_90 else Surface.ROTATION_0

    fun start() {
        hub.setStatus(MomentStatus.STARTING)
        log.log(
            "start: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}); " +
                "quality=${settings.quality} photos=${settings.photos} braking=${settings.braking} accel=${settings.acceleration} " +
                "lean=${settings.lean} bothCameras=${settings.bothCameras}; camera=${granted(Manifest.permission.CAMERA)} mic=${granted(Manifest.permission.RECORD_AUDIO)}; " +
                "free=${freeBytes() / 1_000_000}MB",
        )
        startMicCompare()
        if (!granted(Manifest.permission.CAMERA)) {
            log.error("no camera permission; Moments off for this ride")
            log.flush()
            hub.setStatus(MomentStatus.PAUSED, PauseReason.NO_PERMISSION)
            return
        }
        worker = scope.launch(saving) { for (r in requests) handle(r) }
        watcher = scope.launch {
            var tick = 0
            while (isActive) {
                delay(10_000)
                tick++
                setReason(PauseReason.LOW_STORAGE, lowStorage())
                noteCalls()
                // A missed "connected" signal, or a mic waiting out its stability hold.
                withContext(Dispatchers.Main) { if (audio != null) micsChanged(settleMillis = 0) }
                if (live != null && lowStorage()) withContext(Dispatchers.IO) { liveLock.withLock { stopLive("storage almost full") } }
                withContext(Dispatchers.Main) {
                    checkHeat("tick")
                    watchdog()
                }
                if (tick % 6 == 0) log.log("status: ${hub.state.value.status} reasons=$reasons encoder=${encoderInfo()} ${buffer.describe()}${pairBound?.let { " pair=$it ${pairEncoder?.frames ?: 0} frames ${pairBuffer.describe()}" }.orEmpty()} thermal=${thermal()} heat=${lastHeatWhy}${if (lowPower) " low power" else ""}")
                log.flush()
            }
        }
        watchThermal()
        context.getSystemService<AudioManager>()?.registerAudioDeviceCallback(deviceCallback, android.os.Handler(android.os.Looper.getMainLooper()))
        watchPower()
        hub.onLog = { log.log(it) }
        hub.trace = trace
        // The mics found the wrong way round mid-ride: swap them from the next chunk (and Undo).
        hub.onSwapMics = {
            swapNow = !swapNow
            audio?.swap = swapNow
            swapNow
        }
        if (trace != null) log.log("voice trace on: ${VoiceTrace.FILE_NAME} (tester build)")
        hub.onReconnectMic = {
            scope.launch(Dispatchers.Main) {
                log.log("reconnect mic pressed")
                micStability.force()
                micsChanged(settleMillis = 0)
            }
        }
        hub.attach { r ->
            if (r is MomentRequest.StartLive || r is MomentRequest.LiveControl || r is MomentRequest.LiveEvents) {
                scope.launch(Dispatchers.IO) { liveLock.withLock { handleLive(r) } }
            } else {
                requests.trySend(r)
            }
        }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                provider = future.get()
                bindCamera()
            } catch (e: ExecutionException) {
                log.error("camera provider unavailable", e)
                setReason(PauseReason.FAILED, true)
            }
        }, main)
    }

    /**
     * Ride paused. An ordinary stop (lights, a pump, chatting on the bike) keeps the camera
     * filming into its buffer, so talking still gets the 10 s before; it rests only after
     * [STOP_REST_MS] stopped. Getting off the bike (a break) or pausing by hand rests it after
     * 20 s (an event's after-window may still be running). Heat, battery and storage guards
     * apply as always. [cause]: "manual", "stop" or "break".
     */
    fun setRidePaused(paused: Boolean, cause: String = "stop") {
        idleJob?.cancel()
        if (paused) {
            val restAfter = if (cause == "stop") STOP_REST_MS else 20_000L
            log.log("ride paused ($cause): camera keeps its buffer for ${restAfter / 1000} s")
            idleJob = scope.launch {
                delay(restAfter)
                log.log("camera resting ($cause, ${restAfter / 1000} s); the mic keeps listening")
                setReason(PauseReason.RIDE_PAUSED, true)
            }
        } else {
            setReason(PauseReason.RIDE_PAUSED, false)
        }
    }

    /** Ride over: write what's queued (bounded), then release everything. */
    suspend fun finish() {
        log.log("finish: ${buffer.describe()} saved=${hub.state.value.saved}")
        hub.detach()
        withContext(Dispatchers.IO) { liveLock.withLock { stopLive("ride ended") } }
        hub.drainQueued().forEach { requests.trySend(it) }
        requests.close()
        if (withTimeoutOrNull(25_000) { worker?.join() } == null) log.error("finish: timed out writing queued moments")
        worker?.cancel()
        watcher?.cancel()
        idleJob?.cancel()
        retryJob?.cancel()
        withContext(Dispatchers.Main) {
            runCatching { provider?.unbindAll() }
            val pm = context.getSystemService<PowerManager>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) thermalListener?.let { pm?.removeThermalStatusListener(it) }
            context.getSystemService<AudioManager>()?.unregisterAudioDeviceCallback(deviceCallback)
            powerReceiver?.let { runCatching { context.unregisterReceiver(it) } }
            powerReceiver = null
            hub.onReconnectMic = null
            hub.onLog = null
            hub.trace = null
            hub.onSwapMics = null
            micCheck?.cancel()
        }
        stopAudio()
        log.log("sound this ride: $rideDropouts wireless dropout${if (rideDropouts == 1) "" else "s"} (${"%.1f".format(java.util.Locale.US, rideDropoutMs / 1000.0)} s), helmet mic within 3 dB of full scale in $rideHot of $rideSeconds s" +
            if (rideSeconds >= 60 && rideHot * 10 >= rideSeconds) ": loud words are likely squashed by the transmitter's limiter, turn its gain down a step" else "")
        // The last held sound decided and written (bounded), off the main thread.
        withContext(Dispatchers.IO) { tape.close(); lossless.shutdown() }
        if (settings.voice) vad?.close()
        if (settings.voice && settings.twoMics) engineVad?.close()
        if (trace != null) dewindVad?.close()
        trace?.flush()
        analysisExecutor.shutdown()
        // A join still running finishes; nothing new starts here.
        saving.close()
        encoder?.release()
        encoder = null
        buffer.clear()
        pairEncoder?.release()
        pairEncoder = null
        pairBuffer.clear()
        hub.reset()
        log.log("finished")
        log.flush()
    }

    // ---- Camera -------------------------------------------------------------------------

    private val videoWanted: Boolean
        get() = reasons.none { it == PauseReason.HOT || it == PauseReason.LOW_STORAGE || (it == PauseReason.RIDE_PAUSED && live == null && !liveStarting) }

    /** (Re)binds the use cases for the current state. Main thread. */
    private fun bindCamera() {
        val p = provider ?: return
        val hasBack = p.hasCameraSafe(CameraSelector.DEFAULT_BACK_CAMERA)
        if (wantBack && !hasBack) wantBack = false
        val hasFront = p.hasCameraSafe(CameraSelector.DEFAULT_FRONT_CAMERA)
        val front = hasFront && !(wantBack && hasBack)
        val selector = when {
            front -> CameraSelector.DEFAULT_FRONT_CAMERA
            hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
            else -> {
                log.error("no camera found")
                setReason(PauseReason.FAILED, true)
                return
            }
        }
        val withVideo = videoWanted
        val capture = imageCapture ?: ImageCapture.Builder()
            .setTargetRotation(targetRotation)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
            .also { imageCapture = it }
        usingFront = front
        boundBack = !front
        val withViewfinder = withVideo && viewfinderWanted
        val useCases = buildList {
            add(capture)
            if (withVideo) add(buildPreview())
            if (withViewfinder) add(buildViewfinder())
        }
        try {
            p.unbindAll()
            var withFinder = withViewfinder
            // Both cameras: the other one films beside it (not when hot: it's the first thing dropped).
            val both = if (withVideo && pairWanted && hasBack && hasFront) bindBoth(p, front, useCases, withViewfinder) else null
            val cam = both?.first ?: try {
                p.bindToLifecycle(owner, selector, *useCases.toTypedArray())
            } catch (e: Exception) {
                if (!withViewfinder) throw e
                // Some cameras can't stream three ways at once: film without the viewfinder.
                log.error("viewfinder not supported with filming; recording without it", e)
                withFinder = false
                p.unbindAll()
                p.bindToLifecycle(owner, selector, *useCases.dropLast(1).toTypedArray())
            }
            if (both != null) withFinder = both.second
            pairBound = if (both != null) (if (front) "back" else "front") else null
            if (both == null) dropPair()
            viewfinderBound = withFinder
            camera = cam
            videoBound = withVideo
            boundLowPower = lowPower
            bindAtMillis = System.currentTimeMillis()
            log.log(
                "bound ${if (front) "front" else "back"} camera: photo${if (withVideo) " + video" + (if (lowPower) " (low power)" else "") else " only"}" +
                    pairBound?.let { " + $it camera video${if (pairPhotos) " and photo" else ""} (both cameras)" }.orEmpty(),
            )
            cam.cameraInfo.cameraState.removeObservers(owner)
            cam.cameraInfo.cameraState.observe(owner) { st -> onCameraState(st) }
            if (withVideo) {
                startAudio()
            } else if (settings.voice) {
                // "Film when I speak" keeps listening while the camera rests (stopped, paused, on a break).
                startAudio()
            } else {
                stopAudio()
                // Camera off for now: next time it starts, the headset may be tried again.
                headsetSkipped = false
            }
        } catch (e: Exception) {
            log.error("camera bind failed", e)
            setReason(PauseReason.CAMERA_BUSY, true)
            scheduleRetry()
        }
    }

    private fun buildPreview(): Preview {
        // 16:9 (it was the camera's own 4:3, 1440×1080): full frame for a 9:16 video and for dual cam.
        val size = when {
            lowPower -> Size(640, 360)
            settings.quality.height >= 1080 -> Size(1920, 1080)
            else -> Size(1280, 720)
        }
        val bitrate = if (lowPower) LOW_POWER_BITRATE else settings.quality.bitrate
        val builder = Preview.Builder()
            .setTargetRotation(targetRotation)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .build(),
            )
        // The selfie camera slows to 16–22 fps in dim light when left free; held at 30 it stays smooth
        // (a little darker at night: the rider compared both clips on 14 Dec 2026 and chose 30).
        if (usingFront) CameraFps.steady30(context, front = true)?.let { CameraFps.apply(builder, it) }
        // Steadied where the camera can (the phone's own choice left the back camera shaky with both filming).
        CameraSteady.apply(context, builder, front = usingFront, label = if (usingFront) "front" else "back", holdFocus = true) { log.log(it) }
        val pv = builder.build()
        pv.setSurfaceProvider(main) { request ->
            log.log("surface requested: ${request.resolution.width}x${request.resolution.height}")
            val enc = try {
                VideoEncoder(
                    request.resolution, bitrate, buffer,
                    onFormat = { f ->
                        videoFormat = f
                        log.log("video format: ${f.getString(MediaFormat.KEY_MIME)} ${f.getInteger(MediaFormat.KEY_WIDTH)}x${f.getInteger(MediaFormat.KEY_HEIGHT)}")
                    },
                    onFirstFrame = { log.log("first video frame encoded") },
                )
            } catch (e: Exception) {
                log.error("video encoder unavailable", e)
                request.willNotProvideSurface()
                setReason(PauseReason.FAILED, true)
                return@setSurfaceProvider
            }
            // A new encoder session: older samples came from a different stream. A video
            // being filmed can't change streams mid-file, so it's finished here.
            if (live != null) {
                buffer.stopTap()
                scope.launch(Dispatchers.IO) { liveLock.withLock { stopLive("camera restarted") } }
            }
            if (encoder != null || videoFormat != null) buffer.clear()
            encoder = enc
            encoderSession++
            request.setTransformationInfoListener(main) { rotationDegrees = it.rotationDegrees }
            request.provideSurface(enc.inputSurface, main) { result ->
                log.log("surface released (result ${result.resultCode}) after ${enc.frames} frames")
                enc.release()
                if (encoder === enc) encoder = null
            }
            refreshStatus()
        }
        return pv
    }

    /** Both cameras should film now: on, the phone managed it, and not hot. */
    private val pairWanted: Boolean get() = bothWanted && !bothFailed && !lowPower

    /**
     * "Both cameras" switched on or off during the ride: the cameras restart at once (about a
     * second of look-back is lost), or, while a video is filmed, when it ends.
     */
    fun setBothCameras(on: Boolean) {
        scope.launch(Dispatchers.Main) {
            if (bothWanted == on) return@launch
            bothWanted = on
            bothFailed = false
            hub.setBothCamerasFailed(false)
            log.log("both cameras switched ${if (on) "on" else "off"} during the ride" + if (live != null || liveStarting) "; from when this video ends" else "")
            rebindIfNeeded()
        }
    }

    /**
     * Binds the main camera's use cases and the other camera (its video, and its own photos if
     * the phone allows) together. Returns the main camera and whether the viewfinder is on, or
     * null (nothing bound) when the phone can't: one camera then, for the rest of the ride.
     */
    private fun bindBoth(p: ProcessCameraProvider, mainFront: Boolean, mainCases: List<UseCase>, withViewfinder: Boolean): Pair<Camera, Boolean>? {
        val front = CameraSelector.LENS_FACING_FRONT
        val back = CameraSelector.LENS_FACING_BACK
        val pairs = runCatching { p.availableConcurrentCameraInfos }.getOrDefault(emptyList())
        val pair = pairs.firstOrNull { l -> l.any { it.lensFacing == back } && l.any { it.lensFacing == front } }
        if (pair == null) {
            log.log("both cameras: this phone can't film with the back and front cameras together; filming with one")
            bothFailed = true
            hub.setBothCamerasFailed(true)
            return null
        }
        val mainInfo = pair.first { it.lensFacing == if (mainFront) front else back }
        val otherInfo = pair.first { it.lensFacing == if (mainFront) back else front }
        val pairPreview = buildPairPreview(otherFront = !mainFront)
        val pairCap = pairCapture ?: ImageCapture.Builder()
            .setTargetRotation(targetRotation)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
            .also { pairCapture = it }
        val noFinder = if (withViewfinder) mainCases.dropLast(1) else mainCases
        // Most to least: viewfinder and photos from both; no viewfinder; the other camera's photo from its video.
        val tries = buildList {
            if (withViewfinder) add(Triple(mainCases, listOf(pairCap, pairPreview), true))
            add(Triple(noFinder, listOf(pairCap, pairPreview), false))
            add(Triple(noFinder, listOf<UseCase>(pairPreview), false))
        }
        var last: Exception? = null
        for ((main, other, finder) in tries) {
            try {
                p.unbindAll()
                val cc: ConcurrentCamera = p.bindToLifecycle(
                    listOf(
                        ConcurrentCamera.SingleCameraConfig(mainInfo.cameraSelector, UseCaseGroup.Builder().apply { main.forEach { addUseCase(it) } }.build(), owner),
                        ConcurrentCamera.SingleCameraConfig(otherInfo.cameraSelector, UseCaseGroup.Builder().apply { other.forEach { addUseCase(it) } }.build(), owner),
                    ),
                )
                val cam = cc.cameras.firstOrNull { it.cameraInfo.lensFacing == mainInfo.lensFacing } ?: cc.cameras.first()
                pairPhotos = pairCap in other
                if (withViewfinder && !finder) log.log("both cameras: no viewfinder with both filming")
                if (!pairPhotos) log.log("both cameras: the ${if (mainFront) "back" else "front"} camera's photos come from its video")
                return cam to finder
            } catch (e: Exception) {
                last = e
            }
        }
        log.error("both cameras couldn't start together; filming with one camera for this ride", last)
        bothFailed = true
        hub.setBothCamerasFailed(true)
        runCatching { p.unbindAll() }
        return null
    }

    /** The other camera's stream: its own encoder into [pairBuffer], picture only. */
    private fun buildPairPreview(otherFront: Boolean): Preview {
        val size = if (settings.quality.height >= 1080) Size(1920, 1080) else Size(1280, 720)
        val bitrate = if (settings.quality.height >= 1080) PAIR_BITRATE_1080 else PAIR_BITRATE_720
        val builder = Preview.Builder()
            .setTargetRotation(targetRotation)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .build(),
            )
        if (otherFront) CameraFps.steady30(context, front = true)?.let { CameraFps.apply(builder, it) }
        CameraSteady.apply(context, builder, front = otherFront, label = if (otherFront) "pair front" else "pair back", holdFocus = true) { log.log(it) }
        val pv = builder.build()
        pv.setSurfaceProvider(main) { request ->
            log.log("pair surface requested: ${request.resolution.width}x${request.resolution.height}")
            val enc = try {
                VideoEncoder(
                    request.resolution, bitrate, pairBuffer,
                    onFormat = { f ->
                        pairFormat = f
                        log.log("pair video format: ${f.getInteger(MediaFormat.KEY_WIDTH)}x${f.getInteger(MediaFormat.KEY_HEIGHT)}")
                    },
                    onFirstFrame = { log.log("first pair frame encoded") },
                )
            } catch (e: Exception) {
                log.error("pair video encoder unavailable; one camera", e)
                request.willNotProvideSurface()
                return@setSurfaceProvider
            }
            // A new stream: what's buffered came from another one.
            pairBuffer.stopTap()
            pairBuffer.clear()
            pairEncoder = enc
            request.setTransformationInfoListener(main) { pairRotation = it.rotationDegrees }
            request.provideSurface(enc.inputSurface, main) { result ->
                log.log("pair surface released (result ${result.resultCode}) after ${enc.frames} frames")
                enc.release()
                if (pairEncoder === enc) pairEncoder = null
            }
        }
        return pv
    }

    /** One camera again: the other camera's stream is let go (its encoder goes with its surface). */
    private fun dropPair() {
        pairBound = null
        pairPhotos = false
        pairBuffer.stopTap()
        pairBuffer.clear()
        pairFormat = null
    }

    /** The other camera's stream, if it covers [fromMicros]..[toMicros] (wall clock). */
    private fun pairSamples(fromMicros: Long, toMicros: Long): List<com.ridetrack.telemetry.moments.EncodedSample>? {
        if (pairBound == null || pairFormat == null) return null
        val v = pairBuffer.extract(fromMicros, toMicros).first
        if (v.isEmpty()) return null
        // It has to cover the clip: started within a second or two and still filming at its end.
        if (kotlin.math.abs(v.first().wallMicros - fromMicros) > PAIR_SLACK_MICROS || v.last().wallMicros < toMicros - PAIR_SLACK_MICROS) return null
        return v
    }

    /** The other camera's picture for a clip whose first frame is at [baseMicros]: `<clip>.pair.mp4` and `.pair.json`. */
    private fun writePairClip(clip: File, baseMicros: Long, endMicros: Long) {
        val camera = pairBound ?: return
        val format = pairFormat ?: return log.log("pair video skipped for ${clip.name}: no format yet")
        val v = pairSamples(baseMicros, endMicros) ?: return log.log("pair video skipped for ${clip.name}: the other camera's stream doesn't cover it (${pairBuffer.describe()})")
        runCatching {
            val out = DualPair.file(clip, clip = true)
            val length = ClipWriter.writeMp4(out, format, null, v, emptyList(), pairRotation) ?: return
            val offset = (v.first().wallMicros - baseMicros) / 1000
            DualPair.write(clip, DualPair.Info(camera, offset))
            log.log("pair video kept: ${out.name} ($camera, ${length / 1000}s, ${out.length() / 1024}KB, offset ${offset}ms)")
        }.onFailure { log.error("pair video couldn't be written", it) }
    }

    /** The other camera's photo, beside [photo]: its own capture, or the newest frame of its video. */
    private suspend fun takePairPhoto(photo: File) {
        val camera = pairBound ?: return
        val out = DualPair.file(photo, clip = false)
        val cap = pairCapture
        val ok = if (pairPhotos && cap != null) {
            capturePhoto(cap, out) && ClipWriter.uprightPhoto(out)
        } else {
            val format = pairFormat
            val now = System.currentTimeMillis() * 1000
            val v = pairBuffer.extract(now, Long.MAX_VALUE).first
            format != null && ClipWriter.photoFromStream(out, format, v, pairRotation)
        }
        if (ok) {
            DualPair.write(photo, DualPair.Info(camera, 0))
            log.log("pair photo saved: ${out.name} ($camera${if (pairPhotos) "" else ", from its video"})")
        } else {
            out.delete()
            log.log("pair photo not saved")
        }
    }

    private suspend fun capturePhoto(cap: ImageCapture, file: File): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            cap.takePicture(
                ImageCapture.OutputFileOptions.Builder(file).build(),
                main,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) = cont.resume(true)
                    override fun onError(exception: ImageCaptureException) {
                        log.error("photo failed", exception)
                        cont.resume(false)
                    }
                },
            )
        }
    }

    /** Small frames for the HUD's viewfinder, upright (and mirrored for the selfie camera). */
    private fun buildViewfinder(): ImageAnalysis {
        val analysis = ImageAnalysis.Builder()
            .setTargetRotation(targetRotation)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(Size(480, 360), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .build(),
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
        analysis.setAnalyzer(analysisExecutor) { img ->
            try {
                val now = System.currentTimeMillis()
                if (viewfinderWanted && now - lastViewfinderMillis >= VIEWFINDER_FRAME_MILLIS) {
                    lastViewfinderMillis = now
                    val m = Matrix().apply {
                        postRotate(img.imageInfo.rotationDegrees.toFloat())
                        if (usingFront) postScale(-1f, 1f)
                    }
                    val raw = img.toBitmap()
                    hub.setViewfinder(Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true))
                }
            } catch (e: Exception) {
                // A dropped viewfinder frame doesn't matter.
            } finally {
                img.close()
            }
        }
        return analysis
    }

    /**
     * Video is wanted but frames aren't arriving: rebind (up to 3 times), then give up
     * with a clear reason instead of silently producing no clips.
     */
    private fun watchdog() {
        if (!videoBound || provider == null || PauseReason.FAILED in reasons || PauseReason.CAMERA_BUSY in reasons) return
        val now = System.currentTimeMillis()
        // The other camera stopped giving frames: carry on with one (the main stream matters more).
        if (pairBound != null && live == null && now - bindAtMillis > STALL_MILLIS) {
            val pe = pairEncoder
            if (pe == null || pe.frames == 0L || now - pe.lastFrameMillis > STALL_MILLIS) {
                log.error("both cameras: no frames from the ${pairBound} camera (${pe?.frames ?: 0} frames); filming with one for this ride")
                bothFailed = true
                hub.setBothCamerasFailed(true)
                bindCamera()
                return
            }
        }
        val enc = encoder
        val stalled = when {
            enc == null -> now - bindAtMillis > STALL_MILLIS
            enc.frames == 0L -> now - bindAtMillis > STALL_MILLIS
            else -> now - enc.lastFrameMillis > STALL_MILLIS
        }
        if (!stalled) {
            if (enc != null && enc.frames > 0) watchdogRebinds = 0
            return
        }
        watchdogRebinds++
        log.error("watchdog: no video frames (encoder=${encoderInfo()}), rebind $watchdogRebinds/3")
        if (watchdogRebinds > 3) {
            setReason(PauseReason.FAILED, true)
        } else {
            bindCamera()
        }
    }

    private fun encoderInfo(): String = encoder?.let { "${it.frames} frames" } ?: "none"

    private fun onCameraState(st: CameraState) {
        val err = st.error
        log.log("camera ${st.type}" + (err?.let { " error ${it.code}" } ?: ""))
        if (err != null && (err.code == CameraState.ERROR_CAMERA_IN_USE || err.code == CameraState.ERROR_MAX_CAMERAS_IN_USE ||
                err.code == CameraState.ERROR_CAMERA_DISABLED)
        ) {
            setReason(PauseReason.CAMERA_BUSY, true)
            scheduleRetry()
        } else if (st.type == CameraState.Type.OPEN) {
            setReason(PauseReason.CAMERA_BUSY, false)
        }
    }

    private fun scheduleRetry() {
        if (retryJob?.isActive == true) return
        retryJob = scope.launch(Dispatchers.Main) {
            delay(30_000)
            bindCamera()
        }
    }

    /** The mic to use now: the saved choice resolved against what's connected (see [Microphones.pick]). */
    private fun pickMic(): MicChoice {
        val connected = Microphones.available(context).filter { it.type != MicType.PHONE && !(headsetSkipped && it.type == MicType.BLUETOOTH) }
        return Microphones.pick(connected, MicChoice.decode(settings.mic), allowHeadset = settings.headsetMic)
    }

    private fun startAudio() {
        if (audio != null) return
        if (!granted(Manifest.permission.RECORD_AUDIO)) {
            log.log("no microphone permission: clips without sound")
            return
        }
        val choice = MicChoice.decode(settings.mic)
        val mic = pickMic()
        micStability.onSeen(android.os.SystemClock.elapsedRealtime(), mic.type != MicType.PHONE)
        val device = if (mic.type == MicType.PHONE) null else Microphones.find(context, mic)
        if (choice.type != MicType.AUTO && choice.type != MicType.PHONE && mic.type == MicType.PHONE) {
            log.log("mic ${choice.label} not connected: using the phone mic")
        }
        audio = try {
            // Both channels of a USB-C receiver: its second transmitter can be the engine mic.
            AudioEncoder(context, buffer, device, onLevel = hub::reportLevel, vad = vad, onClipping = hub::reportClipping, twoMics = settings.twoMics && mic.type == MicType.USB, swap = swapNow,
                engineVad = if (settings.twoMics && mic.type == MicType.USB) engineVad else null,
                onEngineVoice = hub::reportEngineVoice,
                onHigh = hub::reportHigh,
                dewindVad = dewindVad,
                // The rider's voice model (helmet mic alone); a fresh one per recording, YAMNet shared.
                voiceModel = if (settings.voice) voiceYam?.let { y -> com.ridetrack.telemetry.moments.VoiceModel(y::scores) } else null,
                voiceTrees = if (settings.voice) voiceTrees else null,
                speedKmh = { hub.speedKmh },
                onPcm = tape::add,
                onDropout = hub::reportDropout,
                source = if (untouchedNow && untouchedOk) android.media.MediaRecorder.AudioSource.UNPROCESSED else null,
                onTrace = if (trace != null) hub::reportTrace else null,
                onSoundLost = { us -> log.log("mic sound lost: ${"%.1f".format(java.util.Locale.US, us / 1_000_000.0)} s around 10–20 s ago, not made up after (recordings have a hole there)") },
                onReadPaused = { n, ms -> log.log("mic read paused: $n time${if (n > 1) "s" else ""} in the last 10 s, longest $ms ms (Android held the sound; nothing lost) · thermal ${thermal()}") },
                onChecksBehind = { n -> log.log("voice checks behind: skipped $n chunks (about ${"%.1f".format(java.util.Locale.US, n * 2048 / 48_000.0)} s) to keep up; the recording kept all its sound · thermal ${thermal()}") },
                // The engine mic's level, for revs and exhaust pops (only when the two mics really differ).
                onChannels = { l, r ->
                    val enc = audio
                    val sw = enc?.swap ?: swapNow
                    val voiceDb = if (sw) r else l
                    val engineDb = if (sw) l else r
                    // Roles come from the Swap setting (or the app's swap mid-ride); this only says whether the receiver mixes them.
                    val kind = when {
                        enc == null -> TwoMicKind.LISTENING
                        enc.twoDifferent -> TwoMicKind.TWO
                        enc.twoMono -> TwoMicKind.MONO
                        else -> TwoMicKind.LISTENING
                    }
                    hub.reportTwo(voiceDb, engineDb, kind)
                    if (kind != twoMicLogged && kind != TwoMicKind.LISTENING) {
                        val was = twoMicLogged
                        twoMicLogged = kind
                        val ind = enc?.twoIndependence?.let { " (independence ${"%.2f".format(java.util.Locale.US, it)})" } ?: ""
                        val path = if (probeOn) enc?.describePath() else null
                        scope.launch(Dispatchers.Main) {
                            if (audio !== enc) return@launch
                            path?.let { log.log("audio path when ${if (kind == TwoMicKind.MONO) "the copy started" else "two mics were heard"}: $it") }
                            if (kind == TwoMicKind.MONO) reopenOnCopy() else copyCheck?.cancel()
                        }
                        if (kind == TwoMicKind.MONO) {
                            oneMic.start(System.currentTimeMillis() - com.ridetrack.telemetry.moments.TwoMics.COPIED_MS)
                            log.log("two mics: one mic on both sides for 5 s$ind: the receiver is sending the helmet mic twice (Mono or Safety Track). Engine sound not kept and the two-mic voice checks are off until it stops; set the receiver to Stereo")
                        } else {
                            if (was == TwoMicKind.MONO) oneMic.end(System.currentTimeMillis() - com.ridetrack.telemetry.moments.TwoMics.CLEAR_MS)
                            log.log(if (was == TwoMicKind.MONO) "two mics: two different mics again for 3 s$ind: engine sound kept again" else "two mics: voice and engine differ$ind, engine sound kept with each clip")
                        }
                    }
                    if (kind == TwoMicKind.TWO) hub.reportEngine(System.currentTimeMillis(), engineDb, ENGINE_CHUNK_MS)
                },
                onHeadsetLost = {
                scope.launch(Dispatchers.Main) {
                    log.log("headset left call mode: released it (its music can play again); switching mic")
                    headsetSkipped = true
                    restartAudio()
                }
            }).also { enc ->
                audioMic = mic
                hub.setMicType(mic.type)
                if (mic.type != MicType.PHONE) lastExternal = mic
                hub.setMicFallback(fallbackName(choice, mic))
                log.log("audio from ${if (device == null) "phone mic" else "${mic.type.label} ${device.productName}"} (setting: ${choice.label})${if (enc.recordingTwo) ", both channels (two mics)" else ""} · ${enc.rate / 1000.0} kHz · recording mode ${modeName()}${if (settings.voice) (if (voiceYam != null && voiceTrees != null) " · voice model on (helmet mic)" else " · voice model unavailable: the old voice checks decide") else ""}")
                if (probeOn && enc.recordingTwo) scope.launch(Dispatchers.Main) {
                    // Android reports the real format once recording has started.
                    delay(1_500)
                    if (audio === enc) log.log("audio path: ${enc.describePath()}")
                }
                // A mic that drops out (battery, range) falls back to the phone; note it in the log.
                enc.addOnRoutingChanged { d ->
                    log.log("audio now from ${d?.let { "${Microphones.typeOf(it)?.label ?: it.type} ${it.productName}" } ?: "default mic"}")
                    scope.launch(Dispatchers.Main) {
                        if (audio !== enc) return@launch
                        // The pop-up shows the mic really recording; the check moves it back if it can.
                        routedMic = d?.let(Microphones::typeOf)
                        hub.setMicType(routedMic ?: mic.type)
                        micsChanged()
                    }
                }
            }
        } catch (e: Exception) {
            log.error("audio unavailable, clips without sound", e)
            null
        }
    }

    /** What the log last said about the two mics (said again only when it changes). */
    @Volatile private var twoMicLogged: TwoMicKind? = null

    /** Tester diagnostic: log the real mic format Android opened. */
    private val probeOn = BuildConfig.TEST_BUILD || BuildConfig.DEBUG

    /** One mic on both sides: reopening the audio clears it; capped so a receiver set to Mono isn't restarted all ride. */
    private val copyReopen = CopyReopen()
    private var copyCheck: Job? = null

    /** Main thread: the receiver is copying one mic; reopen the audio, and again if it's still a copy after [COPY_RECHECK_MILLIS]. */
    private fun reopenOnCopy() {
        copyCheck?.cancel()
        // Reopening costs about half a second of sound: never in the middle of a video (29 Dec 2026).
        // The helmet mic is still recorded meanwhile; only the engine sound waits.
        if (live != null) {
            if (!reopenAfterVideo) log.log("two mics: reopening the audio once this video ends (the helmet mic is still recorded)")
            reopenAfterVideo = true
            return
        }
        if (!copyReopen.onCopy(android.os.SystemClock.elapsedRealtime())) {
            log.log("two mics: still one mic on both sides; reopened 3 times in 5 min, waiting (check the receiver is on Stereo)")
            return
        }
        log.log("two mics: reopening the audio to get both mics back")
        restartAudio()
        copyCheck = scope.launch(Dispatchers.Main) {
            delay(COPY_RECHECK_MILLIS)
            if (twoMicLogged == TwoMicKind.MONO && audio != null) {
                log.log("two mics: still one mic on both sides ${COPY_RECHECK_MILLIS / 1000} s after reopening")
                reopenOnCopy()
            }
        }
    }

    /** When the receiver sent one mic on both sides this ride (no real engine sound then). */
    private val oneMic = com.ridetrack.telemetry.moments.OneMicTimes()

    /** The note for a clip filmed [from]..[to] (wall ms) while the receiver sent one mic on both sides; null if it didn't. */
    private fun oneMicNote(from: Long, to: Long): String? {
        val ms = oneMic.overlap(from, to, System.currentTimeMillis())
        // Under a second is the edge of a copy, not a copy in this clip.
        if (ms < 1_000) return null
        return "one mic: the receiver sent the helmet mic on both sides for ${(ms + 500) / 1000} s of this clip (Mono or Safety Track)" +
            if (engineMostlyCopied(from, to)) ", so there's no separate engine sound" else "; the engine sound is kept for the rest"
    }

    /** Most of [from]..[to] was one mic copied: its "engine" sound is mostly the voice again, so it isn't kept. */
    private fun engineMostlyCopied(from: Long, to: Long): Boolean =
        to > from && oneMic.overlap(from, to, System.currentTimeMillis()) * 2 >= to - from

    /** Why a clip has (or hasn't) the engine mic's sound, for the log. */
    private fun engineNote(kept: Boolean): String {
        val enc = audio
        return when {
            kept -> "engine sound kept"
            !settings.twoMics -> "no engine sound: Two mics is off"
            enc == null -> "no engine sound: no mic open"
            audioMic?.type != MicType.USB -> "no engine sound: recording with ${audioMic?.type?.label ?: "the phone mic"}, not the receiver"
            !enc.recordingTwo -> "no engine sound: the receiver sends one channel"
            enc.engineFormat == null -> "no engine sound: the engine mic wasn't ready"
            else -> "no engine sound: couldn't be written"
        }
    }

    private fun writeEngine(clip: File, fromMicros: Long, toMicros: Long) {
        val enc = audio ?: return log.log(engineNote(false))
        if (!enc.recordingTwo) return log.log(engineNote(false))
        val format = enc.engineFormat ?: return log.log(engineNote(false))
        // A copy of the helmet mic isn't an engine sound: the editor would offer the same sound twice.
        if (engineMostlyCopied(fromMicros / 1000, toMicros / 1000)) {
            oneMicNote(fromMicros / 1000, toMicros / 1000)?.let { return log.log("no engine sound for ${clip.name}: $it") }
        }
        runCatching {
            val out = File(clip.parentFile, clip.nameWithoutExtension + ".engine.m4a")
            if (ClipWriter.writeAudio(out, format, buffer.extraBetween(fromMicros, toMicros), fromMicros)) log.log("engine mic kept: ${out.name}")
        }.onFailure { log.error("engine mic sound couldn't be written", it) }
    }

    /** "why: Your voice · clearly heard (voice 0.82 · +7 dB over background …)", for each saved clip's log line. */
    private fun whyNote(m: Moment): String {
        val w = MomentWhy.of(m)
        return "why: ${MomentWhy.line(m, null) ?: MomentWhy.key(m)}" + w.numbers().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
    }

    /** The mic really recording, for each saved clip's log line. */
    private fun micNow(): String = when {
        audio == null -> "none"
        (routedMic ?: audioMic?.type) == MicType.PHONE -> "phone"
        else -> audioMic?.label ?: "phone"
    } + if (audio != null) " · recording mode ${modeName()}" else ""

    /** Recording the mic untouched (Android's unprocessed mode) now, rather than as a camcorder. */
    @Volatile private var untouchedNow = settings.micMode == com.ridetrack.app.data.MicMode.UNTOUCHED

    /** The phone offers the untouched mode. */
    private val untouchedOk: Boolean by lazy {
        context.getSystemService(AudioManager::class.java)?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
    }

    private fun modeName(): String = when {
        !untouchedNow -> "standard"
        untouchedOk -> "untouched"
        else -> "standard (this phone has no untouched mode)"
    }

    /** Compare both: every [COMPARE_MILLIS], between videos and not while you talk, switch Standard ↔ Untouched. */
    private fun startMicCompare() {
        if (settings.micMode != com.ridetrack.app.data.MicMode.COMPARE) return
        if (!untouchedOk) {
            log.log("recording mode: compare asked, but this phone has no untouched mode; standard all ride")
            return
        }
        log.log("recording mode: comparing standard and untouched, switching every ${COMPARE_MILLIS / 60_000} min between videos")
        scope.launch(Dispatchers.Main) {
            while (true) {
                delay(COMPARE_MILLIS)
                while (audio == null || live != null || liveStarting || hub.speaking.value) delay(1_000)
                untouchedNow = !untouchedNow
                log.log("recording mode: switching to ${modeName()} (compare)")
                restartAudio()
            }
        }
    }

    private fun stopAudio() {
        // A new mic starts its own check: a copy in progress ends here.
        if (twoMicLogged == TwoMicKind.MONO) oneMic.end(System.currentTimeMillis())
        twoMicLogged = null
        audio?.let { enc ->
            rideDropouts += enc.voiceLevels.totalDropouts + enc.engineLevels.totalDropouts
            rideDropoutMs += enc.voiceLevels.totalDropoutMs + enc.engineLevels.totalDropoutMs
            rideHot += enc.voiceLevels.totalHotSeconds
            rideSeconds += enc.voiceLevels.totalSeconds
        }
        audio?.release()
        audio = null
        audioMic = null
        routedMic = null
        hub.setMicType(null)
        hub.clearLevel()
    }

    /** The mic the rider wanted, when the phone mic is standing in for it; null when all's well. */
    private fun fallbackName(choice: MicChoice, using: MicChoice): String? {
        if (using.type != MicType.PHONE) return null
        val wanted = when (choice.type) {
            MicType.PHONE -> return null
            MicType.AUTO -> lastExternal ?: return null
            else -> choice
        }
        // The headset let go on purpose (so its music plays): not a problem to flag.
        if (wanted.type == MicType.BLUETOOTH && headsetSkipped) return null
        return wanted.name?.takeIf { it.isNotBlank() } ?: wanted.type.label
    }

    private fun logMics(what: String, devices: Array<out AudioDeviceInfo>?) {
        devices.orEmpty().filter { it.isSource && Microphones.typeOf(it) != null && Microphones.typeOf(it) != MicType.PHONE }.forEach {
            log.log("mic $what: ${Microphones.typeOf(it)?.label} ${it.productName}")
        }
    }

    /**
     * Each mic's sound check for a clip ([fromMillis]..[toMillis], wall clock): peak and average dBFS,
     * samples at 0 dBFS and clipping events per second, beside the clip as `<clip>.levels.json` and
     * one line in the log, to find where a mic clips.
     */
    private fun writeLevels(clip: File, fromMillis: Long, toMillis: Long) {
        val enc = audio ?: return
        runCatching {
            val voice = enc.voiceLevels.report(fromMillis, toMillis)
            val engine = enc.engineLevels.report(fromMillis, toMillis).takeIf { enc.recordingTwo }
            if (voice == null && engine == null) return
            SoundCheck.write(clip, SoundCheck(fromMillis, voice, engine))
            log.log("sound check: voice " + (voice?.summary() ?: "none") + " | engine " + (engine?.summary() ?: "none") +
                if (voice != null && voice.seconds >= 5 && voice.hotSeconds * 3 >= voice.seconds) " · helmet mic often near full scale: turn the transmitter's gain down a step" else "")
        }.onFailure { log.error("sound check couldn't be written", it) }
    }

    /** Charging coming and going, to match against mic drops in the log. */
    private fun watchPower() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                log.log(if (intent.action == Intent.ACTION_POWER_CONNECTED) "power: charging" else "power: not charging")
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        runCatching { ContextCompat.registerReceiver(context, r, filter, ContextCompat.RECEIVER_NOT_EXPORTED) }
            .onSuccess { powerReceiver = r }
        val charging = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0)?.let { it != 0 }
        log.log("power: ${if (charging == true) "charging" else "not charging"} at start")
    }

    private fun restartAudio() {
        if (audio == null) return
        stopAudio()
        if (videoBound) startAudio()
    }

    /**
     * A mic was plugged in or out (or the periodic check): switch if the best one changed.
     * Dropping to the phone mic is immediate; going back to a mic that dropped waits until
     * it has stayed connected ([MicStability]), so a flapping receiver doesn't chop clips.
     */
    private fun micsChanged(settleMillis: Long = MIC_SETTLE_MILLIS) {
        micCheck?.cancel()
        micCheck = scope.launch(Dispatchers.Main) {
            if (settleMillis > 0) delay(settleMillis)
            val current = audioMic ?: return@launch
            val now = android.os.SystemClock.elapsedRealtime()
            // Asked for the receiver but Android records from the phone mic or a Bluetooth headset
            // (another app or the headset took the mic for a moment): reopen on the receiver while
            // it's still connected.
            val routed = audio?.routedDevice?.let(Microphones::typeOf)
            if (routed != null && routed != routedMic) {
                routedMic = routed
                hub.setMicType(routed)
            }
            if (routing.shouldReopen(current.type, routed, Microphones.find(context, current) != null, now)) {
                val other = if (routed == MicType.PHONE) "phone mic" else "${routed?.label} mic"
                log.log("$other used although ${current.label} is connected: reopened")
                if (routing.reopens == 1) runCatching {
                    errors?.record("Moments", "Recording had moved to the $other although ${current.label} was connected; moved it back", warning = true)
                }
                restartAudio()
                return@launch
            }
            val best = pickMic()
            micStability.onSeen(now, best.type != MicType.PHONE)
            if (best == current) return@launch
            if (best.type != MicType.PHONE && current.type == MicType.PHONE && !micStability.stable(now)) return@launch
            log.log("mic change: ${current.label} → ${best.label}")
            restartAudio()
        }
    }

    /** Calls take the microphone; note it, so silent stretches in clips make sense. */
    private fun noteCalls() {
        val mode = context.getSystemService<AudioManager>()?.mode ?: return
        val call = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_CALL_SCREENING
        if (call != inCall) {
            inCall = call
            log.log(if (call) "mic busy (call): clips are silent until it ends" else "call ended: mic back")
        }
    }

    /** Reasons are only touched on the main thread; callers may be on any thread. */
    private fun setReason(reason: PauseReason, on: Boolean) {
        scope.launch(Dispatchers.Main.immediate) {
            val changed = if (on) reasons.add(reason) else reasons.remove(reason)
            if (!changed) return@launch
            log.log(if (on) "paused: $reason" else "resumed: $reason cleared")
            rebindIfNeeded()
            refreshStatus()
        }
    }

    private fun rebindIfNeeded() {
        if (provider == null || PauseReason.FAILED in reasons) return
        // "Both cameras" switched during a video: it changes when the video ends (a restart would end it).
        val pairChange = videoBound && live == null && !liveStarting && (pairBound != null) != pairWanted
        if (videoWanted != videoBound || (videoBound && lowPower != boundLowPower) || (videoBound && viewfinderWanted != viewfinderBound) || boundBack != wantBack || pairChange) bindCamera()
    }

    private fun refreshStatus() {
        val reason = reasons.firstOrNull()
        when {
            reason != null -> hub.setStatus(MomentStatus.PAUSED, reason)
            encoder != null -> hub.setStatus(MomentStatus.ARMED)
            else -> hub.setStatus(MomentStatus.STARTING)
        }
    }

    /**
     * Heat ([HeatRule]): low power films smaller (640×360, low bitrate); CRITICAL stops filming.
     * Photos continue. Checked when the status changes and every 10 s.
     */
    private fun watchThermal() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            checkHeat("start")
            return
        }
        val pm = context.getSystemService<PowerManager>() ?: return
        val l = PowerManager.OnThermalStatusChangedListener { status ->
            log.log("thermal status $status")
            checkHeat("status")
        }
        thermalListener = l
        pm.addThermalStatusListener(main, l)
        checkHeat("start")
    }

    private var lastHeatWhy: String? = null

    /** Reads the heat and applies [HeatRule]. Main thread. */
    private fun checkHeat(source: String) {
        val d = HeatRule.decide(heatReading(), lowPower)
        val wasLow = lowPower
        lowPower = d.lowPower
        setReason(PauseReason.HOT, d.stopVideo)
        hub.setLowQuality(lowPower)
        if (wasLow != lowPower) {
            log.log(if (lowPower) "phone hot (${d.why}): filming at low power" else "phone cooled (${d.why}): filming at full quality")
            rebindIfNeeded()
        } else if (source == "start") {
            log.log("heat at start: ${d.why}${if (lowPower) ", low power" else ""}")
        }
        lastHeatWhy = d.why
    }

    private fun heatReading(): HeatRule.Reading {
        val pm = context.getSystemService<PowerManager>()
        val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) pm?.currentThermalStatus else null
        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { pm?.getThermalHeadroom(10) }.getOrNull()?.takeUnless { it.isNaN() }
        } else {
            null
        }
        val t = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
            ?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        return HeatRule.Reading(status, headroom, if (t == Int.MIN_VALUE) null else t / 10.0)
    }

    private fun thermal(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.getSystemService<PowerManager>()?.currentThermalStatus?.toString() ?: "?" else "?"

    // ---- Requests -----------------------------------------------------------------------

    private suspend fun handle(r: MomentRequest) {
        try {
            when (r) {
                is MomentRequest.Clip -> writeClip(r)
                is MomentRequest.Photo -> takePhoto(r)
                is MomentRequest.StartLive, is MomentRequest.LiveControl, is MomentRequest.LiveEvents -> Unit
            }
        } catch (e: Exception) {
            log.error("moment not saved", e)
        } finally {
            hub.setWriting(false)
            log.flush()
        }
    }

    private suspend fun writeClip(r: MomentRequest.Clip) {
        val w = r.window
        val label = w.types.joinToString("+").ifEmpty { "test" }
        log.log("clip requested: $label, window ${(w.endMillis - w.startMillis) / 1000}s")
        if (live != null) {
            log.log("clip skipped: a video is being filmed")
            return
        }
        // Let the encoders catch up with the end of the window.
        val wait = w.endMillis + ENCODER_LATENCY_MILLIS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        if (live != null) {
            log.log("clip skipped: a video started filming")
            return
        }
        if (lowStorage()) {
            log.log("clip skipped: storage almost full (${freeBytes() / 1_000_000}MB free)")
            setReason(PauseReason.LOW_STORAGE, true)
            return
        }
        hub.setWriting(true)
        val vFormat = videoFormat
        if (vFormat == null) {
            log.log("clip skipped: no video yet (encoder=${encoderInfo()}, reasons=$reasons)")
            return
        }
        val (video, audioSamples) = buffer.extract(w.startMillis * 1000, w.endMillis * 1000)
        if (video.isEmpty()) {
            log.log("clip skipped: buffer has no video for the window (${buffer.describe()}, reasons=$reasons)")
            return
        }
        val dir = repo.dir(r.rideId)
        val id = UUID.randomUUID().toString()
        val file = File(dir, "clip-${w.anchorMillis}-${id.take(6)}.mp4")
        val aFormat = audio?.format
        val length = try {
            ClipWriter.writeMp4(file, vFormat, aFormat, video, audioSamples, rotationDegrees)
        } catch (e: Exception) {
            if (aFormat == null) throw e
            // A bad audio track shouldn't cost the clip: retry with video only.
            log.error("mp4 with audio failed, retrying video-only", e)
            ClipWriter.writeMp4(file, vFormat, null, video, emptyList(), rotationDegrees)
        } ?: return
        val clipStartMillis = video.first().wallMicros / 1000
        tape.want(video.first().wallMicros, w.endMillis * 1000)
        writeEngine(file, video.first().wallMicros, w.endMillis * 1000)
        writeLevels(file, video.first().wallMicros / 1000, w.endMillis)
        writePairClip(file, video.first().wallMicros, video.last().wallMicros)
        val thumb = File(dir, file.nameWithoutExtension + ".jpg")
        val hasThumb = ClipWriter.videoThumbnail(file, (w.anchorMillis - clipStartMillis).coerceAtLeast(0), thumb)
        val saved = (
            Moment(
                id = id,
                rideId = r.rideId,
                kind = MomentKind.CLIP,
                types = w.types,
                timeMillis = w.anchorMillis,
                latitude = w.latitude,
                longitude = w.longitude,
                speedMps = w.speedMps,
                peakValue = w.peakValue,
                file = file,
                thumb = thumb.takeIf { hasThumb },
                durationMillis = length,
                starred = false,
                clipStartMillis = clipStartMillis,
            ).withWhy(null, w.speedMps, oneMicNote(clipStartMillis, clipStartMillis + length))
            )
        repo.add(saved)
        val coverage = com.ridetrack.telemetry.moments.SoundCoverage().apply {
            val first = video.first().wallMicros
            video.forEach { onVideo(it.wallMicros - first) }
            audioSamples.forEach { onSound(it.wallMicros - first) }
        }
        log.log("clip saved: ${file.name} (${saved.exportName()}) · ${whyNote(saved)} · ${length / 1000}s ${file.length() / 1024}KB, ${video.size} frames, ${audioSamples.size} audio · mic: ${micNow()} · ${coverage.summary()}")
        hub.onSaved()
        continueLast(r.rideId, clipStartMillis, clipStartMillis + length)
    }

    /**
     * A clip that starts within [MomentMerge.GAP_MILLIS] of the last one's end (the look-back
     * fills the gap, so usually right where it ended) is joined into it now, during the ride:
     * one video, its kinds combined. The after-ride join stays as a safety net.
     */
    private fun continueLast(rideId: String, start: Long, end: Long) {
        val prev = lastClip
        lastClip = if (prev != null && start - prev.second < MomentMerge.GAP_MILLIS) prev.first to maxOf(prev.second, end) else start to end
        if (prev == null || start - prev.second >= MomentMerge.GAP_MILLIS) return
        scope.launch(saving) {
            mergeLock.withLock {
                runCatching { merger.mergeRide(rideId) }
                    .onSuccess { n -> if (n > 0) log.log("continued the last clip: joined ${n + 1} into one video") }
                    .onFailure { log.error("couldn't join with the last clip (joined after the ride instead)", it) }
            }
        }
    }

    private suspend fun takePhoto(r: MomentRequest.Photo) {
        val capture = imageCapture
        if (capture == null) {
            log.log("photo skipped: camera not bound")
            return
        }
        if (lowStorage()) {
            log.log("photo skipped: storage almost full")
            return
        }
        val dir = repo.dir(r.rideId)
        val id = UUID.randomUUID().toString()
        val file = File(dir, "photo-${r.timeMillis}-${id.take(6)}.jpg")
        val ok = capturePhoto(capture, file)
        if (!ok) return
        val thumb = File(dir, "photo-${r.timeMillis}-${id.take(6)}-t.jpg")
        val hasThumb = ClipWriter.finishPhoto(file, thumb)
        takePairPhoto(file)
        repo.add(
            Moment(
                id = id,
                rideId = r.rideId,
                kind = MomentKind.PHOTO,
                types = emptySet(),
                timeMillis = r.timeMillis,
                latitude = r.latitude,
                longitude = r.longitude,
                speedMps = r.speedMps,
                peakValue = null,
                file = file,
                thumb = thumb.takeIf { hasThumb },
                durationMillis = null,
                starred = false,
            ),
        )
        log.log("photo saved: ${file.name}")
        hub.onSaved()
    }

    // ---- Long videos (yours, GPS lost) ------------------------------------------------------

    private suspend fun handleLive(r: MomentRequest) {
        try {
            when (r) {
                is MomentRequest.StartLive -> startLive(r)
                is MomentRequest.LiveEvents -> live?.let { l ->
                    l.types += r.types
                    val p = l.peakValue
                    if (p == null || (r.peakValue != null && kotlin.math.abs(r.peakValue) > kotlin.math.abs(p))) l.peakValue = r.peakValue
                    log.log("video chain: ${l.types.joinToString("+")}")
                }
                is MomentRequest.LiveControl -> when (r.action) {
                    LiveAction.PAUSE -> live?.let { l ->
                        l.rec.pause()
                        l.pair?.pause()
                        hub.live.value?.let { st ->
                            if (!st.paused) hub.setLive(st.copy(paused = true, recordedMillis = st.elapsedMillis(System.currentTimeMillis()), segmentStartMillis = null))
                        }
                        log.log("video paused")
                    }
                    LiveAction.RESUME -> live?.let { l ->
                        l.rec.resume()
                        l.pair?.resume()
                        hub.live.value?.let { st -> if (st.paused) hub.setLive(st.copy(paused = false, segmentStartMillis = System.currentTimeMillis())) }
                        log.log("video resumed")
                    }
                    LiveAction.STOP -> stopLive("stopped")
                    LiveAction.FLIP -> flip()
                }
                else -> Unit
            }
        } catch (e: Exception) {
            log.error("video control failed", e)
        } finally {
            log.flush()
        }
    }

    private suspend fun startLive(r: MomentRequest.StartLive) {
        if (live != null) return
        val manual = r.source == MomentSource.MANUAL
        log.log("video requested: ${r.source}, lead-in ${r.preRollMillis / 1000}s")
        if (lowStorage()) {
            log.log("video skipped: storage almost full")
            return
        }
        hub.setLive(LiveState(r.source, starting = true))
        liveStarting = true
        try {
            beginLive(r, manual)
        } finally {
            liveStarting = false
        }
    }

    private suspend fun beginLive(r: MomentRequest.StartLive, manual: Boolean) {
        val session = encoderSession
        // Your video shows the camera on the HUD, which needs the camera re-set up (a new
        // stream, so no lead-in). GPS-lost videos keep the running stream and its lead-in.
        val restart = manual && (!viewfinderBound || boundBack != wantBack)
        viewfinderWanted = manual
        withContext(Dispatchers.Main) { if (restart) bindCamera() else rebindIfNeeded() }
        val askedAt = System.currentTimeMillis()
        val fromMillis = askedAt - r.preRollMillis
        var rec: LiveRecording? = null
        val started = withTimeoutOrNull<Boolean>(LIVE_START_TIMEOUT_MILLIS) {
            while (true) {
                val fmt = videoFormat
                val fresh = !restart || encoderSession != session
                // The mic restarts with the camera: give it a moment so the video has sound.
                val waited = System.currentTimeMillis() - askedAt
                val audioReady = audio == null || audio?.format != null || waited > AUDIO_WAIT_MILLIS
                if (fmt != null && encoder != null && fresh && audioReady) {
                    if (audio?.format == null && audio != null) log.log("video without sound: the mic wasn't ready")
                    val candidate = rec ?: LiveRecording(
                        File(repo.dir(r.rideId), "video-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}.mp4"),
                        fmt, audio?.format, rotationDegrees,
                        // Both mics, always: the engine mic records everything the voice mic does.
                        engineFormat = audio?.takeIf { it.recordingTwo }?.engineFormat,
                    ).also { rec = it }
                    val from = if (restart) 0L else fromMillis * 1000
                    if (buffer.startTap(from, seed = candidate::seed, onSample = candidate::write, onExtra = candidate::writeEngine.takeIf { candidate.recordsEngine })) return@withTimeoutOrNull true
                }
                delay(150)
            }
            @Suppress("UNREACHABLE_CODE")
            false
        } == true
        val recording = rec
        if (!started || recording == null) {
            log.error("video not started: camera not ready (encoder=${encoderInfo()}, reasons=$reasons)")
            hub.reportLiveFailed()
            recording?.finish()
            viewfinderWanted = false
            wantBack = false
            hub.setLive(null)
            withContext(Dispatchers.Main) { rebindIfNeeded() }
            return
        }
        live = Live(recording, r, startPairLive(recording))
        tape.want(if (restart) askedAt * 1000 else fromMillis * 1000, Long.MAX_VALUE)
        // A chain of events counts from the clip's start, look-back included (the HUD's "cam 00:10");
        // one that continues the last clip counts on from that clip's start (0:23 → 0:30 …).
        val prev = lastClip
        val countFrom = when {
            r.source != MomentSource.EVENT -> System.currentTimeMillis()
            prev != null && fromMillis - prev.second < MomentMerge.GAP_MILLIS -> prev.first
            else -> fromMillis
        }
        hub.setLive(LiveState(r.source, segmentStartMillis = countFrom, back = boundBack))
        log.log("video filming: ${recording.file.name}")
    }

    /** The other camera's video beside [main], from the same moment (both cameras); null with one camera. */
    private fun startPairLive(main: LiveRecording): LiveRecording? {
        val camera = pairBound ?: return null
        val format = pairFormat ?: return null.also { log.log("pair video not started: the other camera isn't ready") }
        val from = (main.firstFrameMillis ?: System.currentTimeMillis()) * 1000
        val rec = runCatching { LiveRecording(DualPair.file(main.file, clip = true), format, null, pairRotation) }
            .onFailure { log.error("pair video not started", it) }.getOrNull() ?: return null
        if (!pairBuffer.startTap(from, seed = rec::seed, onSample = rec::write)) {
            rec.finish()
            log.log("pair video not started: no frames from the $camera camera yet")
            return null
        }
        log.log("pair video filming: ${rec.file.name} ($camera)")
        return rec
    }

    /**
     * Your video: switches between the selfie and the back camera. The encoder can't change
     * streams mid-file, so this clip is saved and a new one starts on the other camera at once.
     */
    private suspend fun flip() {
        val l = live ?: return
        if (l.request.source != MomentSource.MANUAL) return
        val back = !boundBack
        log.log("camera flip: to ${if (back) "back" else "front"}")
        stopLive("camera flipped", rebind = false)
        wantBack = back
        startLive(l.request.copy(preRollMillis = 0))
    }

    /** [rebind] false while flipping: the next clip binds the other camera itself. */
    private suspend fun stopLive(reason: String, rebind: Boolean = true) {
        val l = live ?: return
        buffer.stopTap()
        pairBuffer.stopTap()
        live = null
        tape.stopWanting(System.currentTimeMillis() * 1000)
        if (reopenAfterVideo) {
            reopenAfterVideo = false
            scope.launch(Dispatchers.Main) { if (twoMicLogged == TwoMicKind.MONO && audio != null && live == null) reopenOnCopy() }
        }
        val length = l.rec.finish()
        val pairLength = l.pair?.finish()
        if (l.pair != null) {
            val mainFirst = l.rec.firstFrameMillis
            val pairFirst = l.pair.firstFrameMillis
            if (length != null && pairLength != null && mainFirst != null && pairFirst != null) {
                val camera = if (boundBack) "front" else "back"
                DualPair.write(l.rec.file, DualPair.Info(camera, pairFirst - mainFirst))
                log.log("pair video kept: ${l.pair.file.name} ($camera, ${pairLength / 1000}s, offset ${pairFirst - mainFirst}ms)")
            } else {
                l.pair.file.delete()
            }
        }
        val camera = if (boundBack) "back" else null
        if (rebind) {
            viewfinderWanted = false
            // Event and voice clips always use the selfie camera.
            wantBack = false
            hub.setViewfinder(null)
            hub.setLive(null)
        }
        l.rec.failed?.let { log.error("video write failed", it) }
        // Also "Both cameras", if it was switched while the video ran.
        if (rebind) withContext(Dispatchers.Main) { rebindIfNeeded() }
        if (length == null) {
            log.log("video not saved ($reason): no frames")
            return
        }
        val file = l.rec.file
        val start = l.rec.firstFrameMillis ?: System.currentTimeMillis()
        val req = l.request
        // A chain's picture is its first event; other videos use their first second.
        val anchor = req.anchorMillis?.takeIf { it in start..start + length }
        val thumb = File(file.parentFile, file.nameWithoutExtension + ".jpg")
        val hasThumb = ClipWriter.videoThumbnail(file, anchor?.let { it - start } ?: minOf(1_000L, length / 2), thumb)
        val saved = (
            Moment(
                id = UUID.randomUUID().toString(),
                rideId = req.rideId,
                kind = MomentKind.CLIP,
                types = l.types,
                timeMillis = anchor ?: start,
                latitude = req.latitude,
                longitude = req.longitude,
                speedMps = req.speedMps,
                peakValue = l.peakValue,
                file = file,
                thumb = thumb.takeIf { hasThumb },
                durationMillis = length,
                starred = false,
                clipStartMillis = start,
                source = req.source,
                camera = camera,
            ).withWhy(req.why, req.speedMps, oneMicNote(start, start + length))
            )
        repo.add(saved)
        // The receiver copied the helmet mic for most of it: that "engine" sound is the voice again.
        val oneMicNow = oneMicNote(start, start + length)
        if (oneMicNow != null && engineMostlyCopied(start, start + length) && l.rec.engineFile.isFile) {
            l.rec.engineFile.delete()
            log.log("no engine sound for ${file.name}: $oneMicNow")
        }
        log.log("video saved ($reason): ${file.name} (${saved.exportName()}) · ${whyNote(saved)} · ${length / 1000}s ${file.length() / 1024}KB · mic: ${micNow()} · " + engineNote(l.rec.engineFile.isFile) + " · " + l.rec.soundSummary() + " · disk queue peak ${l.rec.mostQueued}" + (l.pair?.let { " (other camera ${it.mostQueued})" } ?: ""))
        writeLevels(file, start, start + length)
        hub.onSaved()
        // Your own videos stay separate; event and voice videos continue the last clip.
        if (req.source != MomentSource.MANUAL) continueLast(req.rideId, start, start + length) else lastClip = null
        hub.onLiveSaved(LiveSaved(req.source, length, System.currentTimeMillis()))
    }

    private fun freeBytes(): Long = runCatching { StatFs(context.filesDir.path).availableBytes }.getOrDefault(-1)

    private fun lowStorage(): Boolean = freeBytes().let { it in 0 until MIN_FREE_BYTES }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun ProcessCameraProvider.hasCameraSafe(s: CameraSelector) = runCatching { hasCamera(s) }.getOrDefault(false)

    companion object {
        /** How long each recording mode runs in Compare both. */
        const val COMPARE_MILLIS = 5 * 60_000L
        /** An ordinary stop keeps the camera's buffer this long before it rests. */
        const val STOP_REST_MS = 10L * 60_000
        private const val ENCODER_LATENCY_MILLIS = 800L
        /** One stereo chunk: 2048 frames at 44.1 kHz. */
        private const val ENGINE_CHUNK_MS = 46L
        private const val MIN_FREE_BYTES = 1_000_000_000L
        private const val STALL_MILLIS = 10_000L
        private const val LOW_POWER_BITRATE = 1_500_000
        /** The other camera (both cameras): a little lighter than the main stream, for the phone's memory and heat. */
        private const val PAIR_BITRATE_1080 = 5_000_000
        private const val PAIR_BITRATE_720 = 3_500_000
        private const val PAIR_SLACK_MICROS = 2_000_000L
        private const val LIVE_START_TIMEOUT_MILLIS = 6_000L
        private const val VIEWFINDER_FRAME_MILLIS = 100L
        private const val AUDIO_WAIT_MILLIS = 2_000L
        private const val MIC_SETTLE_MILLIS = 800L
        /** How long a recording mode has to show two mics or a copy before the next is tried. */
        private const val COPY_RECHECK_MILLIS = 12_000L
    }
}
