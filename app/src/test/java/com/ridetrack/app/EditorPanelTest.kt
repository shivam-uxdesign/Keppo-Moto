package com.ridetrack.app

import androidx.compose.runtime.mutableStateOf
import com.ridetrack.app.studio.EditorPanel
import com.ridetrack.app.studio.flag
import com.ridetrack.app.studio.slot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorPanelTest {
    @Test
    fun `only one thing is ever open`() {
        val open = mutableStateOf<EditorPanel?>(null)
        var style by open.flag(EditorPanel.Style)
        var filters by open.flag(EditorPanel.Filters)
        var sound by open.slot({ (it as? EditorPanel.Sound)?.tab }) { EditorPanel.Sound(it) }
        style = true
        assertTrue(style)
        sound = "Fades"
        assertFalse(style)
        assertEquals("Fades", sound)
        assertEquals(EditorPanel.Sound("Fades"), open.value)
        // Closing something that isn't open leaves what is open alone.
        filters = false
        style = false
        assertEquals("Fades", sound)
        sound = null
        assertNull(open.value)
        filters = true
        sound = "Volume"
        assertFalse(filters)
    }
}
