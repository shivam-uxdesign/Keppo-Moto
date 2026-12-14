package com.ridetrack.app

import com.ridetrack.app.moments.CameraSteady
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraSteadyTest {
    @Test fun saysWhatTheCameraDoes() {
        assertEquals("optical on · stabilisation preview", CameraSteady.describe(1, 2))
        assertEquals("optical off · stabilisation off", CameraSteady.describe(0, 0))
        assertEquals("optical ? · stabilisation on", CameraSteady.describe(null, 1))
    }

    @Test fun saysWhatWasAsked() {
        assertEquals("optical + preview stabilisation", CameraSteady.asked(CameraSteady.Can(ois = true, previewStab = true, videoStab = false)))
        assertEquals("video stabilisation", CameraSteady.asked(CameraSteady.Can(ois = false, previewStab = false, videoStab = true)))
        assertEquals("nothing it offers", CameraSteady.asked(CameraSteady.Can(false, false, false)))
    }

    @Test fun holdsTheRoadCameraFocusAtHyperfocalOrInfinity() {
        val calibrated = android.hardware.camera2.CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_CALIBRATED
        val uncalibrated = android.hardware.camera2.CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED
        assertEquals(0.4f, CameraSteady.roadFocus(10f, 0.4f, calibrated)!!, 0.0001f)
        // The lens doesn't know its distances: infinity.
        assertEquals(0f, CameraSteady.roadFocus(10f, 0.4f, uncalibrated)!!, 0.0001f)
        assertEquals(0f, CameraSteady.roadFocus(10f, null, calibrated)!!, 0.0001f)
        // Fixed focus: nothing to hold.
        assertEquals(null, CameraSteady.roadFocus(0f, 0f, calibrated))
        assertEquals(null, CameraSteady.roadFocus(null, null, null))
        assertEquals("focus held at 2.5 m", CameraSteady.focus(0, 0.4f))
        assertEquals("focus following (photo) at infinity", CameraSteady.focus(4, 0f))
        assertEquals("optical + focus held at infinity", CameraSteady.asked(CameraSteady.Can(true, false, false, 0f)))
    }
}
