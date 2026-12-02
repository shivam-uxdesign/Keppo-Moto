package com.ridetrack.app.studio

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Every Reel Studio makes, saved on the phone: files/reels/<id>/ holds reel.mp4, cover.jpg,
 * project.json and the voice-over takes. Deleted Reels stay 30 days in Recently deleted.
 */
class ReelStore(private val context: Context) {
    private val root = File(context.filesDir, "reels").apply { mkdirs() }
    private val _reels = MutableStateFlow(load())
    /** Newest first, including those in Recently deleted (see [ReelProject.deletedAt]). */
    val reels: StateFlow<List<ReelProject>> = _reels.asStateFlow()

    fun dir(id: String) = File(root, id)
    /** Unique names, so Keppo Journal's shared folder can list several Reels of a ride side by side. */
    fun video(id: String) = File(dir(id), "reel-$id.mp4")
    fun cover(id: String) = File(dir(id), "reel-$id.jpg")
    fun get(id: String): ReelProject? = _reels.value.firstOrNull { it.id == id }

    fun newId(): String = UUID.randomUUID().toString().take(13)

    /**
     * Saves [p] with its freshly made [video] (moved in) and voice-over [takes] (copied in);
     * makes a plain cover from a frame if there's none yet. Returns the saved project.
     */
    suspend fun save(p: ReelProject, video: File?, takes: List<VoiceTake>): ReelProject = withContext(Dispatchers.IO) {
        val d = dir(p.id).apply { mkdirs() }
        // The version it replaces goes into its history (as data: made again if it's picked).
        get(p.id)?.takeIf { old -> old.plan != p.plan || old.options != p.options }?.let { old -> remember(old) }
        video?.let { v ->
            val target = video(p.id)
            if (v.absolutePath != target.absolutePath) {
                if (!v.renameTo(target)) { v.copyTo(target, overwrite = true); v.delete() }
            }
        }
        // Takes live with the Reel, so it can be reopened and remade later.
        val saved = takes.mapIndexed { i, t ->
            val name = "voice-$i.pcm"
            val dst = File(d, name)
            if (t.file.absolutePath != dst.absolutePath && t.file.isFile) t.file.copyTo(dst, overwrite = true)
            SavedTake(t.startMs, t.durMs, name, t.lines)
        }
        d.listFiles()?.filter { it.name.startsWith("voice-") && saved.none { s -> s.file == it.name } }?.forEach { it.delete() }
        val project = p.copy(takes = saved, updatedAt = System.currentTimeMillis())
        File(d, PROJECT).writeAtomically(ReelJson.write(project))
        if (!cover(p.id).isFile) frame(video(p.id), project.durationMs / 6)?.let { writeCover(p.id, it) }
        publish(project)
        project
    }

    /**
     * A Reel's earlier versions, oldest first: each its recipe (no video), made again when picked.
     * At most [HISTORY_MAX]; the oldest go first.
     */
    fun history(id: String): List<ReelVersion> = runCatching {
        val a = org.json.JSONArray(File(dir(id), HISTORY).readText())
        (0 until a.length()).map { i -> a.getJSONObject(i).let { ReelVersion(it.getLong("at"), it.getString("label"), it.getString("project")) } }
    }.getOrDefault(emptyList())

    private fun remember(old: ReelProject) {
        val v = ReelVersion(old.updatedAt, old.lastChange ?: "Studio's first cut", ReelJson.write(old.copy(lookBefore = null)))
        val all = (history(old.id) + v).takeLast(HISTORY_MAX)
        val a = org.json.JSONArray().apply { all.forEach { put(org.json.JSONObject().put("at", it.at).put("label", it.label).put("project", it.project)) } }
        runCatching { File(dir(old.id), HISTORY).writeAtomically(a.toString()) }
    }

    /** Shared or saved to the phone: no longer a draft (the first time is remembered, to learn when the rider posts). */
    suspend fun markPosted(id: String): ReelProject? = update(id) { it.copy(posted = true, postedAt = it.postedAt ?: System.currentTimeMillis()) }

    /** Updates the saved details only (cover settings, Journal state…). */
    suspend fun update(id: String, f: (ReelProject) -> ReelProject): ReelProject? = withContext(Dispatchers.IO) {
        val p = get(id)?.let(f) ?: return@withContext null
        File(dir(id), PROJECT).writeAtomically(ReelJson.write(p))
        publish(p)
        p
    }

    fun writeCover(id: String, bmp: Bitmap) {
        val tmp = File(dir(id), "cover.part")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        tmp.renameTo(cover(id))
    }

    /** The voice-over takes as Studio uses them. */
    fun takes(p: ReelProject): List<VoiceTake> = p.takes.map { VoiceTake(it.startMs, it.durMs, File(dir(p.id), it.file), it.lines) }

    /** A copy with a new id (video, cover and takes copied), to try another take. */
    suspend fun duplicate(id: String): ReelProject? = withContext(Dispatchers.IO) {
        val p = get(id) ?: return@withContext null
        val copy = p.copy(id = newId(), createdAt = System.currentTimeMillis(), title = p.title, inJournal = false, journalCover = false)
        dir(copy.id).mkdirs()
        dir(id).listFiles()?.forEach { f ->
            val name = f.name.replace(id, copy.id)
            f.copyTo(File(dir(copy.id), name), overwrite = true)
        }
        File(dir(copy.id), PROJECT).writeAtomically(ReelJson.write(copy))
        publish(copy)
        copy
    }

    /**
     * Keeps the Reel as it is now (video, cover, project) as a version before it's made again,
     * so the rider can go back. The newest [MAX_VERSIONS] are kept.
     */
    suspend fun archive(id: String) = withContext(Dispatchers.IO) {
        val p = get(id) ?: return@withContext
        if (!video(id).isFile) return@withContext
        val vd = File(dir(id), "versions").apply { mkdirs() }
        val n = (versions(id).maxOfOrNull { it.first } ?: 0) + 1
        val d = File(vd, "v$n").apply { mkdirs() }
        video(id).copyTo(File(d, "reel.mp4"), overwrite = true)
        cover(id).takeIf { it.isFile }?.copyTo(File(d, "cover.jpg"), overwrite = true)
        File(d, PROJECT).writeAtomically(ReelJson.write(p))
        versions(id).sortedBy { it.first }.dropLast(MAX_VERSIONS).forEach { File(vd, "v${it.first}").deleteRecursively() }
    }

    /** Earlier versions of a Reel: number and when it was made, oldest first. */
    fun versions(id: String): List<Pair<Int, Long>> =
        File(dir(id), "versions").listFiles()?.mapNotNull { d ->
            val n = d.name.removePrefix("v").toIntOrNull() ?: return@mapNotNull null
            val p = File(d, PROJECT).takeIf { it.isFile }?.let { ReelJson.read(it.readText()) } ?: return@mapNotNull null
            n to p.updatedAt
        }?.sortedBy { it.first }.orEmpty()

    /** Goes back to version [n]: the current one is kept as a version first. */
    suspend fun restoreVersion(id: String, n: Int): ReelProject? = withContext(Dispatchers.IO) {
        val d = File(File(dir(id), "versions"), "v$n")
        val old = File(d, PROJECT).takeIf { it.isFile }?.let { ReelJson.read(it.readText()) } ?: return@withContext null
        archive(id)
        File(d, "reel.mp4").copyTo(video(id), overwrite = true)
        File(d, "cover.jpg").takeIf { it.isFile }?.copyTo(cover(id), overwrite = true)
        val p = old.copy(id = id, updatedAt = System.currentTimeMillis(), inJournal = get(id)?.inJournal ?: old.inJournal, journalCover = get(id)?.journalCover ?: old.journalCover)
        File(dir(id), PROJECT).writeAtomically(ReelJson.write(p))
        d.deleteRecursively()
        publish(p)
        p
    }

    suspend fun delete(id: String) = update(id) { it.copy(deletedAt = System.currentTimeMillis(), inJournal = false, journalCover = false) }
    suspend fun restore(id: String) = update(id) { it.copy(deletedAt = null) }

    /** Deletes a Reel for good. */
    suspend fun purge(id: String) = withContext(Dispatchers.IO) {
        dir(id).deleteRecursively()
        _reels.value = _reels.value.filter { it.id != id }
    }

    /** Removes Reels that have been in Recently deleted for 30 days. */
    suspend fun purgeExpired(now: Long = System.currentTimeMillis()) {
        _reels.value.filter { (it.deletedAt ?: Long.MAX_VALUE) < now - KEEP_MS }.forEach { purge(it.id) }
    }

    fun bytes(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Reads every Reel from disk again (after a restore). */
    fun reload() { _reels.value = load() }

    private fun publish(p: ReelProject) {
        _reels.value = (listOf(p) + _reels.value.filter { it.id != p.id }).sortedByDescending { it.createdAt }
    }

    private fun load(): List<ReelProject> =
        root.listFiles()?.mapNotNull { d -> File(d, PROJECT).takeIf { it.isFile }?.let { ReelJson.read(it.readText()) } }
            ?.filter { video(it.id).isFile || it.template != null }
            ?.sortedByDescending { it.createdAt }
            .orEmpty()

    companion object {
        const val HISTORY = "history.json"
        const val HISTORY_MAX = 30
        const val PROJECT = "project.json"
        const val KEEP_MS = 30L * 24 * 3600 * 1000
        const val MAX_VERSIONS = 5

        /** The frame at [atMs] of [video], upright. */
        fun frame(video: File, atMs: Long): Bitmap? = runCatching {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(video.path)
                r.getFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                r.release()
            }
        }.getOrNull()
    }
}

/** An earlier version of a Reel: when, what it was ("One clip, no cuts"), and its recipe (project JSON). */
data class ReelVersion(val at: Long, val label: String, val project: String)
