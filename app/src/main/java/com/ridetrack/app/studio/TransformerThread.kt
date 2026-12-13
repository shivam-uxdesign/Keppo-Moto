package com.ridetrack.app.studio

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import kotlinx.coroutines.android.asCoroutineDispatcher

/**
 * Where Media3's Transformer (making videos) lives: its own thread, not the screen's. Cancelling a
 * Transformer waits until its work has stopped; on the screen's thread that froze the app for
 * 4 s each time a Studio page closed mid-export (crash reports, 25–26 Nov). Build every Transformer
 * with [looper], call it only from here ([dispatcher]), and cancel it with [cancel].
 */
object TransformerThread {
    private val thread: HandlerThread by lazy { HandlerThread("transformer").apply { start() } }
    val looper: Looper get() = thread.looper
    val handler: Handler by lazy { Handler(looper) }
    val dispatcher by lazy { handler.asCoroutineDispatcher("transformer") }
    private val main by lazy { Handler(Looper.getMainLooper()) }

    /** Runs [block] on this thread without waiting for it (for cancelling from anywhere). */
    fun cancel(block: () -> Unit) {
        handler.post { runCatching(block) }
    }

    /** Progress goes to the screen's thread, as it did when everything ran there. */
    fun onMain(block: () -> Unit) {
        main.post(block)
    }
}
