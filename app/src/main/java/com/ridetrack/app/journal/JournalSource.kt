package com.ridetrack.app.journal

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.DocumentsContract
import com.ridetrack.app.backup.BackupFormat
import com.ridetrack.app.backup.RideBundle
import com.ridetrack.app.data.SettingsRepository
import com.ridetrack.app.data.db.RideEntity
import com.ridetrack.app.data.db.RideTrackDatabase
import com.ridetrack.app.data.toModel
import com.ridetrack.app.share.ShareCardData
import com.ridetrack.app.share.ShareCardRenderer
import com.ridetrack.app.share.RouteImages
import com.ridetrack.app.moments.MomentRepository
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.ReelStore
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * What Keppo Journal can read from this phone: finished, real rides, each as `ride.json`
 * (the shared keppo.ride format), `route.png` and its moment files. Read-only.
 */
class JournalSource(
    private val context: Context,
    private val db: RideTrackDatabase,
    private val settings: SettingsRepository,
    private val routeImages: RouteImages,
    private val reels: ReelStore,
    private val picks: JournalPicks,
    /** Gemini may write ride notes (Pro, the rider's OK, Gemini in this build). */
    private val geminiMay: () -> Boolean = { false },
) {
    @Volatile private var lastReadRecorded = 0L

    suspend fun enabled(): Boolean = settings.settings.first().journalSharing

    /** Finished, real rides; demo ones too while the Developer testing switch is on. */
    suspend fun rides(): List<RideEntity> =
        (if (shareDemo()) db.rideDao().completed() else db.rideDao().backupable()).sortedByDescending { it.startTimeMillis }

    suspend fun ride(id: String): RideEntity? =
        db.rideDao().get(id)?.takeIf { it.status == "COMPLETED" && (it.source != "DEMO" || shareDemo()) }

    private suspend fun shareDemo() = settings.settings.first().journalShareDemo

    /**
     * Moment files present on the phone for [rideId]: photos, and only the clips the rider sent to
     * the journal (with their thumbnails); the rest of a ride is its notes, linking back here. Then
     * the Reels sent to the journal.
     */
    suspend fun momentFiles(rideId: String): List<File> {
        val dir = momentsDir(rideId)
        return db.momentDao().forRide(rideId).filter { it.kind != "CLIP" || picks.has(it.id) }.flatMap { listOfNotNull(it.file, it.thumbFile) + dualFiles(it.file) }
            .map { File(dir, it) }.filter { it.isFile } +
            journalReels(rideId).flatMap { listOf(reels.video(it.id), reels.cover(it.id)) }.filter { it.isFile }
    }

    /** Reels of [rideId] the rider sent to Keppo Journal, newest first. */
    private fun journalReels(rideId: String): List<ReelProject> =
        reels.reels.value.filter { it.rideId == rideId && it.inJournal && it.deletedAt == null && reels.video(it.id).isFile }

    fun momentFile(rideId: String, name: String): File = File(momentsDir(rideId), name)

    /**
     * The picture to show for a file in lists: a clip's saved thumbnail frame, a photo or
     * thumbnail itself, or the route picture. Null for files without one (ride.json).
     */
    suspend fun thumbnail(rideId: String, name: String): File? {
        if (name == JournalTree.ROUTE_PNG) return ride(rideId)?.let { routePng(it) }
        journalReels(rideId).firstOrNull { reels.video(it.id).name == name || reels.cover(it.id).name == name }
            ?.let { return reels.cover(it.id).takeIf(File::isFile) }
        val dir = momentsDir(rideId)
        val clip = db.momentDao().forRide(rideId).firstOrNull { it.file == name && it.kind == "CLIP" }
        val f = when {
            clip != null -> clip.thumbFile?.let { File(dir, it) }
            name.endsWith(".jpg") || name.endsWith(".jpeg") -> File(dir, name)
            else -> null
        }
        return f?.takeIf { it.isFile }
    }

    /** `ride.json`, regenerated when the ride or its moments changed. */
    suspend fun rideJson(ride: RideEntity): File {
        // Clips get their top speed from the samples the first time they're written out.
        MomentRepository(context, db.momentDao()).fillTopSpeeds(ride.id, db.rideDao().samples(ride.id).map { it.toModel() })
        val moments = db.momentDao().forRide(ride.id)
        val bike = db.bikeDao().get(ride.bikeId)
        val text = withNotes(
            withReels(
                BackupFormat.rideJson(RideBundle(ride, db.rideDao().events(ride.id), moments), bike?.let { "${it.make} ${it.model}".trim() }),
                journalReels(ride.id),
            ),
            ride,
        )
        val f = File(cacheDir(ride.id), JournalTree.RIDE_JSON)
        if (!f.exists() || f.readText() != text) f.writeText(text)
        return f
    }

    /** The ride's talking clips with their timed words, for its notes. */
    suspend fun talkClips(rideId: String): List<TalkClip> {
        val dir = momentsDir(rideId)
        return db.momentDao().forRide(rideId).filter { it.kind == "CLIP" && it.deletedAtMillis == null }.sortedBy { it.timeMillis }.mapNotNull { m ->
            val f = File(dir, m.file).takeIf { it.isFile } ?: return@mapNotNull null
            val dur = m.durationMillis ?: 0
            val lines = com.ridetrack.app.studio.StudioText.load(f)
                ?: m.transcript?.takeIf { it.isNotBlank() }?.let { listOf(com.ridetrack.app.studio.CaptionLine(0, minOf(dur, 4_000), it)) }
                ?: return@mapNotNull null
            if (lines.isEmpty()) return@mapNotNull null
            TalkClip(m.id, m.clipStartMillis ?: (m.timeMillis - 10_000), dur, lines)
        }
    }

    /**
     * The ride's notes (`notes[]`: what the rider said, in their words, each with its moment and
     * second, so the journal can open it here) and which clips the rider sent (`moments[].journal`).
     * `notes` is always written (empty when nothing was said): a journal that reads it shows the
     * notes and only the sent clips.
     */
    private suspend fun withNotes(json: String, ride: RideEntity): String {
        val o = JSONObject(json)
        val saved = RideNotes.current(context, ride.id, talkClips(ride.id), geminiMay())
        o.put("notes", JSONArray().apply { saved.notes.forEach { put(RideNotes.json(it)) } })
        o.put("notesBy", saved.by)
        o.optJSONArray("moments")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { m ->
                if (picks.has(m.optString("id"))) m.put("journal", true)
                dualJson(ride.id, m)?.let { m.put("pair", it) }
            }
        }
        return o.toString(1)
    }

    /**
     * Adds the sent Reels (`reels[]`) and, when one is chosen, the entry's `cover` (that Reel's
     * cover picture; otherwise the journal keeps using `route.png`).
     */
    private fun withReels(json: String, list: List<ReelProject>): String {
        if (list.isEmpty()) return json
        val o = JSONObject(json)
        o.put("reels", JSONArray().apply {
            list.forEach { p ->
                put(
                    JSONObject().put("file", reels.video(p.id).name).put("cover", reels.cover(p.id).name).put("title", p.title)
                        .put("durationMs", p.durationMs).put("createdAt", p.createdAt).put("postCaption", p.postCaption),
                )
            }
        })
        list.firstOrNull { it.journalCover && reels.cover(it.id).isFile }?.let { o.put("cover", reels.cover(it.id).name) }
        return o.toString(1)
    }

    /**
     * `route.png`: the route on a dark map. Offline, the plain route line instead, swapped for
     * the map version on a later read once the phone is online.
     */
    suspend fun routePng(ride: RideEntity): File {
        routeImages.mapImage(ride, ROUTE_PNG_PX)?.let { return it }
        val f = File(cacheDir(ride.id), JournalTree.ROUTE_PNG)
        if (f.exists() && f.lastModified() >= ride.lastUpdateMillis) return f
        val data = ShareCardData.from(ride.toModel(), null, db.rideDao().samples(ride.id).map { it.toModel() })
        val bmp = ShareCardRenderer(context).renderRoute(data)
        val tmp = File(f.parentFile, "${f.name}.part")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        tmp.renameTo(f)
        return f
    }

    /** Remember (at most once a minute) that the journal read our rides, for Profile's status line. */
    suspend fun markRead() {
        val now = System.currentTimeMillis()
        if (now - lastReadRecorded < 60_000) return
        lastReadRecorded = now
        settings.setJournalLastRead(now)
    }

    /**
     * A ride was saved or restored: tell the file picker, and tap Keppo Journal on the shoulder.
     * No [rideId] means "several rides changed, check everything" (after a Drive restore).
     */
    suspend fun onRideSaved(rideId: String?) = signal(ACTION_RIDE_SAVED, rideId)

    /** A ride moved to Recently deleted. `deleted.json` records it too, in case this is missed. */
    suspend fun onRideDeleted(rideId: String) = signal(ACTION_RIDE_DELETED, rideId)

    /** Something inside the folder changed (a moment deleted or restored): refresh listings only. */
    fun onContentsChanged() {
        context.contentResolver.notifyChange(DocumentsContract.buildChildDocumentsUri(authority(context), JournalTree.ROOT), null)
    }

    private suspend fun signal(action: String, rideId: String?) {
        if (!enabled()) return
        onContentsChanged()
        val intent = Intent(action).setPackage(JOURNAL_PACKAGE).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        if (rideId != null) intent.putExtra(EXTRA_RIDE_ID, rideId)
        context.sendBroadcast(intent)
    }

    /** Sharing turned on or off: the "Keppo Moto" root appears in, or leaves, the file picker. */
    fun onSharingChanged() {
        context.contentResolver.notifyChange(DocumentsContract.buildRootsUri(authority(context)), null)
        context.contentResolver.notifyChange(DocumentsContract.buildChildDocumentsUri(authority(context), JournalTree.ROOT), null)
    }

    /** Both cameras: the other camera's file and the picture made in its layout, beside a moment's [file]. */
    private fun dualFiles(file: String): List<String> {
        val stem = file.substringBeforeLast('.')
        val clip = file.endsWith(".mp4")
        return listOf(stem + if (clip) ".pair.mp4" else ".pair.jpg", stem + if (clip) ".dual.mp4" else ".dual.jpg")
    }

    /**
     * `moments[].pair` for a moment filmed from both cameras: the other camera's file, which camera
     * it is, how it lines up, the layout chosen in the viewer, and the picture made in it (if made).
     */
    private fun dualJson(rideId: String, m: JSONObject): JSONObject? {
        val main = File(momentsDir(rideId), m.optString("file").ifEmpty { return null })
        val clip = main.extension == "mp4"
        val pair = com.ridetrack.app.moments.DualPair.file(main, clip)
        if (!pair.isFile) return null
        val info = com.ridetrack.app.moments.DualPair.read(main, if (m.optString("camera") == "back") "back" else null) ?: return null
        val made = File(main.parentFile, main.nameWithoutExtension + if (clip) ".dual.mp4" else ".dual.jpg")
        return JSONObject()
            .put("file", pair.name)
            .put("camera", info.camera)
            .put("offsetMs", info.offsetMillis)
            .put("layout", JSONObject(com.ridetrack.app.moments.DualLayout.encode(com.ridetrack.app.moments.DualLayout.read(main))))
            .put("made", if (made.isFile) made.name else JSONObject.NULL)
    }

    private fun momentsDir(rideId: String) = File(File(context.filesDir, "moments"), rideId)
    private fun cacheDir(rideId: String) = File(File(context.cacheDir, "journal"), rideId).apply { mkdirs() }

    companion object {
        const val JOURNAL_PACKAGE = "com.keppo.journal"
        const val ACTION_RIDE_SAVED = "com.keppo.action.RIDE_SAVED"
        const val ACTION_RIDE_DELETED = "com.keppo.action.RIDE_DELETED"
        /** `route.png` is this many pixels square. */
        const val ROUTE_PNG_PX = 1080
        /** Keppo Journal's one-tap connect; handled by [ShareRidesActivity]. */
        const val ACTION_SHARE_RIDES = "com.keppo.action.SHARE_RIDES"
        const val EXTRA_RIDE_ID = "rideId"

        /**
         * [pkg] is the real Keppo Journal. Its name alone isn't enough: any app installed outside
         * Play can take that name when Journal isn't on the phone. So it must also come from the
         * Play Store (test builds trust the name, so a Journal installed by hand still connects).
         */
        fun isGenuine(context: Context, pkg: String?): Boolean {
            if (pkg != JOURNAL_PACKAGE) return false
            if (com.ridetrack.app.BuildConfig.DEBUG || com.ridetrack.app.BuildConfig.TEST_BUILD) return true
            val installer = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) context.packageManager.getInstallSourceInfo(pkg).installingPackageName
                else @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName(pkg)
            }.getOrNull()
            return installer == PLAY_STORE
        }

        private const val PLAY_STORE = "com.android.vending"

        fun authority(context: Context) = "${context.packageName}.rides"
    }
}
