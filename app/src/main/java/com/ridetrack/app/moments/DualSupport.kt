package com.ridetrack.app.moments

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import androidx.core.content.getSystemService

/** Whether this phone can film with its back and front cameras at the same time ("Both cameras"). */
object DualSupport {
    fun supported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_CONCURRENT)) return false
        val cm = context.getSystemService<CameraManager>() ?: return false
        return runCatching {
            cm.concurrentCameraIds.any { ids ->
                val facings = ids.mapNotNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) }
                CameraCharacteristics.LENS_FACING_BACK in facings && CameraCharacteristics.LENS_FACING_FRONT in facings
            }
        }.getOrDefault(false)
    }
}
