package com.ridetrack.app.moments

import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.Build
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.ExtendableBuilder

/**
 * Asking a camera to steady its picture. Left alone, the phone decides: on the Nothing Phone (2a)
 * the back camera's optical stabiliser looked off while both cameras filmed (shaky, wavy back
 * video on 14 Dec 2026, the front fine). So it's asked for: optical stabilisation where the lens
 * has it, and preview stabilisation (Android 13+, steadies what the encoder gets too) where the
 * camera offers it. What the camera really does is reported once, and again when it changes.
 *
 * The back camera films the road, so its focus is held, not searched for: left to itself it kept
 * hunting at night and on a shaking mount (14 Dec 2026: soft, smeary road video at 6:35 PM, while
 * the steadying was better). It's set to the lens's hyperfocal distance (everything from half
 * that out to the horizon is sharp), or to infinity where the lens doesn't know it ([roadFocus]).
 */
@OptIn(ExperimentalCamera2Interop::class)
object CameraSteady {
    /** What a camera can do. */
    data class Can(
        val ois: Boolean,
        val previewStab: Boolean,
        val videoStab: Boolean,
        /** Where the back camera's focus is held (diopters, 0 = infinity); null = left to the camera (a fixed-focus lens, or the front). */
        val focusDiopters: Float? = null,
    )

    fun can(context: Context, front: Boolean): Can = runCatching {
        val cm = context.getSystemService(CameraManager::class.java) ?: return Can(false, false, false)
        val facing = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == facing } ?: return Can(false, false, false)
        val c = cm.getCameraCharacteristics(id)
        val ois = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
        val modes = c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)?.toSet().orEmpty()
        val manualFocus = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true ||
            c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.contains(CameraCharacteristics.CONTROL_AF_MODE_OFF) == true
        Can(
            ois = ois,
            previewStab = Build.VERSION.SDK_INT >= 33 && CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION in modes,
            videoStab = CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON in modes,
            focusDiopters = if (front || !manualFocus) {
                null
            } else {
                roadFocus(
                    c.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE),
                    c.get(CameraCharacteristics.LENS_INFO_HYPERFOCAL_DISTANCE),
                    c.get(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION),
                )
            },
        )
    }.getOrDefault(Can(false, false, false))

    /**
     * Asks [builder]'s camera ([front] or back) for what it can do to steady the picture, and
     * reports in [report] (as "<label> steady: optical on · stabilisation preview") what it
     * actually does: on the first frame and whenever that changes. [holdFocus]: a road camera
     * (Moments), whose back-camera focus is held. Returns what was asked.
     */
    fun apply(context: Context, builder: ExtendableBuilder<*>, front: Boolean, label: String, holdFocus: Boolean = false, report: ((String) -> Unit)? = null): Can {
        // Studio's shoot keeps autofocus: there the back camera may film something close.
        val can = can(context, front).let { if (holdFocus) it else it.copy(focusDiopters = null) }
        val ext = Camera2Interop.Extender(builder)
        if (can.ois) ext.setCaptureRequestOption(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON)
        when {
            can.previewStab -> ext.setCaptureRequestOption(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION)
            can.videoStab -> ext.setCaptureRequestOption(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON)
        }
        can.focusDiopters?.let { d ->
            ext.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            ext.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, d)
        }
        if (report != null) {
            var last: String? = null
            ext.setSessionCaptureCallback(
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                        val now = describe(result.get(CaptureResult.LENS_OPTICAL_STABILIZATION_MODE), result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE)) +
                            " · " + focus(result.get(CaptureResult.CONTROL_AF_MODE), result.get(CaptureResult.LENS_FOCUS_DISTANCE))
                        if (now != last) {
                            last = now
                            report("$label steady: $now (asked: ${asked(can)})")
                        }
                    }
                },
            )
        }
        return can
    }

    fun asked(can: Can): String = listOfNotNull(
        "optical".takeIf { can.ois },
        when {
            can.previewStab -> "preview stabilisation"
            can.videoStab -> "video stabilisation"
            else -> null
        },
        can.focusDiopters?.let { "focus held at ${distance(it)}" },
    ).ifEmpty { listOf("nothing it offers") }.joinToString(" + ")

    /** A capture result's stabilisation, in words. */
    fun describe(ois: Int?, video: Int?): String {
        val o = when (ois) {
            null -> "optical ?"
            CaptureResult.LENS_OPTICAL_STABILIZATION_MODE_ON -> "optical on"
            else -> "optical off"
        }
        val v = when (video) {
            null -> "stabilisation ?"
            CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE_ON -> "stabilisation on"
            2 -> "stabilisation preview"
            else -> "stabilisation off"
        }
        return "$o · $v"
    }

    /**
     * Where to hold a road camera's focus (diopters): the hyperfocal distance when the lens knows
     * it, else infinity (0). Null for a fixed-focus lens (nothing to hold).
     */
    fun roadFocus(minFocusDiopters: Float?, hyperfocalDiopters: Float?, calibration: Int?): Float? {
        if (minFocusDiopters == null || minFocusDiopters <= 0f) return null
        val known = calibration != null && calibration != CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED
        return if (known && hyperfocalDiopters != null && hyperfocalDiopters > 0f && hyperfocalDiopters < minFocusDiopters) hyperfocalDiopters else 0f
    }

    /** A focus in diopters as a distance: "infinity", "2.5 m". */
    fun distance(diopters: Float): String = if (diopters <= 0f) "infinity" else "%.1f m".format(java.util.Locale.US, 1f / diopters)

    /** A capture result's focus, in words. */
    fun focus(afMode: Int?, diopters: Float?): String {
        val mode = when (afMode) {
            null -> "focus ?"
            CaptureResult.CONTROL_AF_MODE_OFF -> "focus held"
            CaptureResult.CONTROL_AF_MODE_CONTINUOUS_VIDEO -> "focus following (video)"
            CaptureResult.CONTROL_AF_MODE_CONTINUOUS_PICTURE -> "focus following (photo)"
            else -> "focus auto"
        }
        return mode + (diopters?.let { " at ${distance(it)}" } ?: "")
    }
}
