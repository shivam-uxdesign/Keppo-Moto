package com.ridetrack.app.moments

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Preview

/** Holding a camera's frame rate steady, where the phone offers it. */
@OptIn(ExperimentalCamera2Interop::class)
object CameraFps {
    /** [30, 30] if the front (or back) camera offers it; null otherwise (left to the camera). */
    fun steady30(context: Context, front: Boolean): Range<Int>? = runCatching {
        val cm = context.getSystemService(CameraManager::class.java) ?: return null
        val facing = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == facing } ?: return null
        val ranges = cm.getCameraCharacteristics(id).get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
        ranges.firstOrNull { it.lower == 30 && it.upper == 30 }
    }.getOrNull()

    fun apply(builder: Preview.Builder, range: Range<Int>) {
        Camera2Interop.Extender(builder).setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, range)
    }
}
