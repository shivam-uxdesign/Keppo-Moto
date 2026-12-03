package com.ridetrack.app.studio

import androidx.compose.runtime.MutableState
import kotlin.reflect.KProperty

/**
 * What's open in the editor: one card, sheet or panel at a time (null = nothing). Opening one
 * closes whatever was open. Dialogs (discard, history, quality) and the typing overlay sit apart.
 */
internal sealed interface EditorPanel {
    data class Card(val name: String, val tab: String) : EditorPanel
    data class Overlays(val tab: String) : EditorPanel
    data object Captions : EditorPanel
    data class Adjust(val target: AdjustTarget) : EditorPanel
    data class Sound(val tab: String) : EditorPanel
    data class Cutout(val tab: String) : EditorPanel
    data object Style : EditorPanel
    data object Filters : EditorPanel
    data object Music : EditorPanel
    data object Add : EditorPanel
    data class Adding(val what: AddWhat) : EditorPanel
    data object Sticker : EditorPanel
    data object Mixer : EditorPanel
    data object Suggests : EditorPanel
    data object Voice : EditorPanel
    data object Search : EditorPanel
    data object Ask : EditorPanel
    data class Transition(val cut: Int) : EditorPanel
    data class Reel(val tab: String) : EditorPanel
}

/**
 * One kind of panel seen as its own value: reading gives this kind's value (or its closed value),
 * setting a value opens it (closing any other), and setting the closed value closes it only if
 * it's the one open.
 */
internal class PanelSlot<T>(
    private val open: MutableState<EditorPanel?>,
    private val read: (EditorPanel?) -> T,
    private val write: (T) -> EditorPanel?,
) {
    operator fun getValue(thisRef: Any?, property: KProperty<*>): T = read(open.value)
    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        val w = write(value)
        when {
            w != null -> open.value = w
            read(open.value) != read(null) -> open.value = null
        }
    }
}

/** A panel that's open or not. */
internal fun MutableState<EditorPanel?>.flag(kind: EditorPanel) = PanelSlot(this, { it == kind }, { if (it) kind else null })

/** A panel that carries a value (its tab, its target); null = closed. */
internal fun <T : Any> MutableState<EditorPanel?>.slot(get: (EditorPanel?) -> T?, make: (T) -> EditorPanel) =
    PanelSlot(this, get, { v: T? -> v?.let(make) })
