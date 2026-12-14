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
 */
@OptIn(ExperimentalCamera2Interop::class)
object CameraSteady {
    /** What a camera can do. */
    data class Can(val ois: Boolean, val previewStab: Boolean, val videoStab: Boolean)

    fun can(context: Context, front: Boolean): Can = runCatching {
        val cm = context.getSystemService(CameraManager::class.java) ?: return Can(false, false, false)
        val facing = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == facing } ?: return Can(false, false, false)
        val c = cm.getCameraCharacteristics(id)
        val ois = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
        val modes = c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)?.toSet().orEmpty()
        Can(
            ois = ois,
            previewStab = Build.VERSION.SDK_INT >= 33 && CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION in modes,
            videoStab = CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON in modes,
        )
    }.getOrDefault(Can(false, false, false))

    /**
     * Asks [builder]'s camera ([front] or back) for what it can do to steady the picture, and
     * reports in [report] (as "<label> steady: optical on · stabilisation preview") what it
     * actually does: on the first frame and whenever that changes. Returns what was asked.
     */
    fun apply(context: Context, builder: ExtendableBuilder<*>, front: Boolean, label: String, report: ((String) -> Unit)? = null): Can {
        val can = can(context, front)
        val ext = Camera2Interop.Extender(builder)
        if (can.ois) ext.setCaptureRequestOption(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON)
        when {
            can.previewStab -> ext.setCaptureRequestOption(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION)
            can.videoStab -> ext.setCaptureRequestOption(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON)
        }
        if (report != null) {
            var last: String? = null
            ext.setSessionCaptureCallback(
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                        val now = describe(result.get(CaptureResult.LENS_OPTICAL_STABILIZATION_MODE), result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE))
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
}
