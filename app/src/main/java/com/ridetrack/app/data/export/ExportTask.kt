package com.ridetrack.app.data.export

import android.content.Context
import com.ridetrack.app.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * BETA TOOL — runs one export at a time in the app's scope, so leaving the screen doesn't stop it,
 * and tells the floating progress card how far it has got. Delete with the rest of `data/export`.
 */
object ExportTask {
    /** What the card shows. [error] set means it failed; [step] null means it is still counting. */
    data class State(
        val title: String,
        val step: ExportShare.Step? = null,
        val error: String? = null,
        val message: String? = null,
    ) {
        val running: Boolean get() = error == null && message == null
    }

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state

    private var job: Job? = null

    /** Starts an export of [rideIds] (every ride when null). Does nothing while one is running. */
    fun start(context: Context, c: AppContainer, rideIds: List<String>? = null) {
        if (job?.isActive == true) return
        val title = if (rideIds?.size == 1) "Exporting ride" else "Exporting rides"
        _state.value = State(title)
        val app = context.applicationContext
        job = c.appScope.launch {
            try {
                val n = ExportShare.exportAndShare(app, c, rideIds) { step -> _state.value = State(title, step) }
                if (n == 0) {
                    _state.value = State(title, message = "No saved rides to export yet.")
                    delay(4_000)
                }
                _state.value = null
            } catch (e: CancellationException) {
                _state.value = null
                throw e
            } catch (e: Throwable) {
                _state.value = State(title, error = "Export failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** Stops the export between files; the half-made ZIP is deleted. */
    fun cancel() {
        job?.cancel()
        _state.value = null
    }

    /** Hides a failure or note. */
    fun dismiss() {
        if (job?.isActive != true) _state.value = null
    }
}
