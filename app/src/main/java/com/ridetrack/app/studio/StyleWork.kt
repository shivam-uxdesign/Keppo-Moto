package com.ridetrack.app.studio

import com.ridetrack.app.AppContainer

/**
 * Changing a style for good: saving the change, optionally onto the Reels already made in it (each
 * made again, and able to go back to how it was), and undoing it all.
 */
object StyleWork {
    /** What [update] did, so it can be undone. */
    data class Done(val before: StudioStyle?, val after: StudioStyle, val reels: List<String>)

    /** The Reels [s] would change if applied to those already made: not posted ones (Instagram keeps what was posted). */
    fun changeable(s: StudioStyle, reels: List<ReelProject>): List<ReelProject> = Styles.reelsOf(s, reels).filter { !it.posted }

    /**
     * [after] saved over the style with its id; with [alsoMade], onto the Reels already made in it
     * too, each made again in the background and keeping how it was ([ReelProject.lookBefore]).
     */
    suspend fun update(c: AppContainer, after: StudioStyle, alsoMade: Boolean): Done {
        val before = c.styles.get(after.id)
        c.styles.save(after)
        if (!alsoMade) return Done(before, after, emptyList())
        val now = System.currentTimeMillis()
        var n = 0
        val again = changeable(before ?: after, c.reels.reels.value).map { r ->
            r.copy(
                plan = Styles.apply(r.plan, after) { "su${n++}" },
                options = Styles.options(r.options, after),
                updatedAt = now,
                lastChange = "Style \u201c${after.name}\u201d updated",
                // The first look is the one to go back to (a second update keeps it).
                lookBefore = r.lookBefore ?: ReelJson.write(r.copy(lookBefore = null)),
            )
        }
        again.forEach { r -> c.reels.update(r.id) { r } }
        c.reelMaker.remake(again)
        return Done(before, after, again.map { it.id })
    }

    /** Undoes [d]: the style as it was, and its Reels back to how they were. */
    suspend fun undo(c: AppContainer, d: Done) {
        d.before?.let { c.styles.save(it) }
        if (d.reels.isNotEmpty()) putBack(c, d.reels)
    }

    /** These Reels back to how they were before their style was updated onto them, made again. How many. */
    suspend fun putBack(c: AppContainer, ids: List<String>): Int {
        val back = ids.mapNotNull { id ->
            val r = c.reels.get(id) ?: return@mapNotNull null
            val was = r.lookBefore?.let(ReelJson::read) ?: return@mapNotNull null
            r.copy(plan = was.plan, options = was.options, durationMs = was.durationMs, updatedAt = System.currentTimeMillis(), lookBefore = null, lastChange = "Back to before the style update")
        }
        back.forEach { r -> c.reels.update(r.id) { r } }
        return c.reelMaker.remake(back)
    }
}

/** A video shared to Keppo Moto, waiting for Styles to make a style like it. */
object SharedStyleVideo {
    private val _uri = kotlinx.coroutines.flow.MutableStateFlow<android.net.Uri?>(null)
    val uri: kotlinx.coroutines.flow.StateFlow<android.net.Uri?> = _uri

    fun put(u: android.net.Uri) { _uri.value = u }

    /** The waiting video, once. */
    fun take(): android.net.Uri? = _uri.value.also { _uri.value = null }
}
