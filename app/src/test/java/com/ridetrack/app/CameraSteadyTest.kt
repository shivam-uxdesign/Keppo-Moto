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
}
