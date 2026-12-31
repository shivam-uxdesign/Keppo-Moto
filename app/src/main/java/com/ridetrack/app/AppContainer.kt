package com.ridetrack.app

import com.ridetrack.app.trash.RecentlyDeleted
import com.ridetrack.app.journal.JournalSource
import com.ridetrack.app.share.RouteImages
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import com.ridetrack.app.backup.BackupWorker
import com.ridetrack.app.backup.BackupRepository
import android.content.Context
import com.ridetrack.app.data.BikeRepository
import com.ridetrack.app.data.RideRepository
import com.ridetrack.app.data.RouteCache
import com.ridetrack.app.data.SettingsRepository
import com.ridetrack.app.data.db.RideTrackDatabase
import com.ridetrack.app.hud.HudController
import com.ridetrack.app.moments.MomentRepository
import com.ridetrack.app.moments.MomentsHub
import com.ridetrack.app.fuel.FuelRepository
import com.ridetrack.app.ride.BatteryWatch
import com.ridetrack.app.transcribe.Transcripts
import com.ridetrack.app.ride.RideContinuation
import com.ridetrack.app.ride.RideSessionManager
import com.ridetrack.app.safety.CrashAlerts
import com.ridetrack.app.sensors.BatteryMonitor
import com.ridetrack.app.sensors.PhoneTelemetrySource
import com.ridetrack.app.sensors.SensorInventory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency container; one instance per process. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database = RideTrackDatabase.create(appContext)
    val bikes = BikeRepository(database.bikeDao())
    val rides = RideRepository(database.rideDao())

    /** Names rides by where they went ("13 October | Bandra to Lonavala"). */
    val places = com.ridetrack.app.ride.RidePlaces(appContext, rides)
    val routes = RouteCache(rides)
    val moments = MomentRepository(appContext, database.momentDao())

    /** Joins a ride's clips that overlap or are under 5 s apart, once it's saved. */
    val momentMerger by lazy { com.ridetrack.app.moments.MomentMerger(appContext, moments) }
    val momentsHub = MomentsHub()
    val settings = SettingsRepository(appContext)
    val sensorInventory = SensorInventory(appContext)
    val battery = BatteryMonitor(appContext)

    fun phoneSource(includeGps: Boolean = true) = PhoneTelemetrySource(appContext, sensorInventory, includeGps)

    val session = RideSessionManager(
        context = appContext,
        rides = rides,
        bikes = bikes,
        momentsHub = momentsHub,
        settings = settings,
        phoneSource = { phoneSource() },
        scope = appScope,
        onRideSaved = { id ->
            backUpSoon()
            appScope.launch { runCatching { fuel.checkRide(id) } }
            appScope.launch {
                // Clips that overlap or are under 5 s apart become one, before anything reads them.
                runCatching { momentMerger.mergeRide(id) }
                    .onFailure { errors.record("Moments", "Couldn't join neighbouring clips", it) }
                // Downshifts tagged from the joined clips' engine sound and the ride's speed.
                runCatching { com.ridetrack.app.studio.ClipDownshifts.tagRide(this@AppContainer, id) }
                    .onFailure { errors.warn("Moments", "Couldn't tag downshifts", it) }
                // Keywords to find each clip by: lean, speed runs, top speed, turns, time of day…
                runCatching { com.ridetrack.app.moments.KeywordTagger.tagRide(this@AppContainer, id) }
                    .onFailure { errors.warn("Moments", "Couldn't add keywords to the clips", it) }
                // Each video's sound cleaned and mixed now, so it opens ready.
                runCatching { com.ridetrack.app.studio.SoundPrepWorker.schedule(appContext, id) }
                transcribeSoon()
                // Storyboard templates with empty shots get the new ride's best matches.
                runCatching { com.ridetrack.app.studio.storyboard.TemplateFill.suggestOpen(this@AppContainer) }
                    .onFailure { errors.warn("Storyboard", "Couldn't suggest clips for templates", it) }
                // Named by place (when the phone can look it up), so the Journal gets the name.
                runCatching { places.nameRide(id) }
                journal.onRideSaved(id)
                // Studio's suggestions for the ride, ready by the time the rider looks.
                runCatching { com.ridetrack.app.studio.AfterRideWorker.schedule(appContext, id) }
                    .onFailure { errors.record("Studio after ride", "Couldn't plan the suggestions after the ride", it) }
            }
        },
    )

    /** Pro (Reels and everything that uses Gemini) or free. */
    val entitlements = com.ridetrack.app.pro.Entitlements(appContext)

    /** Crash reports, with the rider's consent where it's needed. */
    val crashReports = com.ridetrack.app.diag.CrashReports(appContext)

    /** The rider agreed to Gemini; nothing goes to it without this. */
    val aiConsent = com.ridetrack.app.pro.AiConsent(appContext)

    /** Gemini results the rider reported. */
    val aiReports = com.ridetrack.app.pro.AiReports(appContext)

    /** The free rider's one Reel a week. */
    val freeReels = com.ridetrack.app.pro.FreeReels(appContext)

    /** Studio's Gemini work is allowed: Pro, or the free Reel this week is still there. */
    fun studioOpen(): Boolean = entitlements.isPro || freeReels.available()

    /**
     * Gemini outside the free weekly Reel (captions, petrol prices, styles, search, series):
     * Pro, the rider agreed to send clips to Gemini, and Gemini is set up in this build.
     */
    fun proAi(): Boolean = transcripts.available && entitlements.isPro && aiConsent.isGiven

    /** A Reel was made: a free rider's weekly Reel is used. */
    fun reelMade() {
        if (!entitlements.isPro) freeReels.markUsed()
    }

    /** The Pro subscription through Google Play. */
    val billing = com.ridetrack.app.pro.Billing(appContext, appScope) { entitlements.setSubscribed(it) }

    /** Fill-ups, petrol pump stops and mileage. */
    val fuel = FuelRepository(
        appContext, settings, rides,
        // Today's petrol price for the city, found by Gemini with Google Search (Pro; free riders type it).
        com.ridetrack.app.fuel.FuelPrices(
            appContext,
            lookup = { prompt ->
                if (!proAi()) null
                else com.ridetrack.app.studio.StudioGemini(preferred = { transcripts.model }, onWorking = { transcripts.model = it }).searched(prompt)
            },
            onBetaIssue = { errors.record("Fuel beta", it.message.orEmpty(), it) },
        ),
        onBetaIssue = { errors.record("Fuel beta", it.message.orEmpty(), it) },
    )

    /** "Write down what I say": Gemini transcripts of talking clips. */
    val transcripts = Transcripts(appContext)

    /** Transcribe new talking clips soon, if it's on. */
    fun transcribeSoon() {
        appScope.launch {
            val m = settings.settings.first().moments
            if (m.transcribe && proAi()) transcripts.schedule(m.transcribeWifiOnly)
        }
    }

    /** Every failure with its full technical detail, to copy or share from Profile › Error log. */
    val errors = com.ridetrack.app.diag.ErrorLog(appContext)

    /** Every Reel Studio made, with its edit, so it can be reopened. */
    val reels = com.ridetrack.app.studio.ReelStore(appContext)

    /** A Reel was saved, changed or deleted: Keppo Journal hears about it if the Reel is in the Journal. */
    fun reelsChanged(p: com.ridetrack.app.studio.ReelProject) {
        val ride = p.rideId ?: return
        appScope.launch { journal.onRideSaved(ride) }
    }

    /** Reels the rider has watched (the rest show as new in Studio). */
    val reelsSeen by lazy { com.ridetrack.app.studio.ReelsSeen(appContext) }

    /** Studio's making: pieces made one after another in the background, with a notification. */
    val reelMaker: com.ridetrack.app.studio.ReelMaker by lazy {
        com.ridetrack.app.studio.ReelMaker(
            appContext, reels, errors,
            rebuild = { p -> com.ridetrack.app.studio.StudioEngine(this, p.rideId ?: com.ridetrack.app.studio.PHONE_STUDIO).inputFor(p) },
            alsoToGallery = { studio.alsoSaveToGallery },
            riding = kotlinx.coroutines.flow.flow { session.state.collect { emit(it.isActive) } },
        ) { reelMade(); reelsChanged(it) }
    }

    /** Studio's styles (built-in and the rider's), favourites and the brand kit. */
    val styles = com.ridetrack.app.studio.StyleLibrary(appContext)

    /** Parts of clips the rider kept, to reuse in Reels of other rides. */
    val savedClips = com.ridetrack.app.studio.SavedClipStore(appContext)

    /** How the rider wants stories written: their rules and every change they made to a script. */
    val style = com.ridetrack.app.studio.StyleStore(appContext)
    /** 👍 / 👎 on Studio's ideas, as rules for what it asks Gemini. */
    val ideaTaste = com.ridetrack.app.studio.IdeaTaste(appContext)
    /** Storyboard: chats, their scripts, and the rider's gear. */
    val storyboard = com.ridetrack.app.studio.storyboard.StoryboardStore(appContext)

    /** Keppo Studio's series name and the shot list for the next ride. */
    val studio = com.ridetrack.app.studio.StudioPrefs(appContext)

    /** The rider's series: a brief, a look and the next episode each; episodes are found after each ride. */
    /** One post a day: today's post and the daily reminder. */
    val postPlan = com.ridetrack.app.studio.PostPlan(appContext)

    val series = com.ridetrack.app.studio.SeriesStore(appContext) { studio.series to studio.nextEpisode }

    /** The battery during a ride: time left, and when to charge. */
    val batteryWatch = BatteryWatch(appContext, battery, moments)

    /** The bike's OBD adapter: engine data in rides, the test screen, alerts and fault codes. */
    val obd = com.ridetrack.app.obd.ObdManager(appContext, settings, session, moments, errors, appScope)
    /** Keep moving, step 0: Google's traffic to a destination logged during rides (test builds). */
    val trafficLog = com.ridetrack.app.keepmoving.TrafficLogger(appContext, session, moments, appScope)
    /** Keep moving's directions and rerouting (test builds). */
    val keepMoving = com.ridetrack.app.keepmoving.KeepMovingGuide(appContext as android.app.Application, session, trafficLog, appScope) { trafficMemory.snapshot() }
    val keepMovingPrefs = com.ridetrack.app.keepmoving.KeepMovingPrefs(appContext)
    val savedPlaces = com.ridetrack.app.keepmoving.SavedPlaces(appContext)
    /** Step 4: how you usually move on each road at each hour, learned from your rides (on the phone only). */
    val trafficMemory = com.ridetrack.app.keepmoving.TrafficMemory(appContext, rides, moments, appScope)
    val planner = com.ridetrack.app.keepmoving.Planner(appContext, trafficLog, trafficMemory::snapshot)

    /** The rider's routines: when a ride starts, ends or arrives somewhere, do these. */
    val routines = com.ridetrack.app.routines.RoutineRunner(appContext, settings, session, errors, keepMovingDirections = { keepMoving.directionsThisRide }, note = { hud.showNote(it) })

    /** Unfinished rides: carry on, or save; and why the app last stopped. */
    val continuation = RideContinuation(appContext, rides, bikes, moments, session)

    val routeImages = RouteImages(appContext, database)
    /** Moments the rider sent to Keppo Journal (their clips go in; the rest of a ride is its notes). */
    val journalPicks = com.ridetrack.app.journal.JournalPicks(appContext)
    val journal = JournalSource(appContext, database, settings, routeImages, reels, journalPicks) { transcripts.available && aiConsent.isGiven && entitlements.isPro }
    val backup = BackupRepository(appContext, database, settings, journal::routePng, onRidesRestored = { journal.onRideSaved(null) }, onStudioRestored = {
        storyboard.reload()
        style.reload()
        reels.reload()
        com.ridetrack.app.studio.storyboard.TemplateBuilder.redraw(this)
    })
    val trash = RecentlyDeleted(appContext, database, journal) { backUpSoon() }

    /** A ride was renamed: Keppo Journal re-reads its ride.json, and Drive gets the new one. */
    fun onRideRenamed(id: String) {
        backUpSoon()
        appScope.launch { journal.onRideSaved(id) }
    }

    /** Queues a Drive backup if Drive is connected (Wi-Fi only unless the rider allowed mobile data). */
    fun backUpSoon() {
        appScope.launch {
            val b = settings.settings.first().backup
            if (b.connected && b.adopted) BackupWorker.backUpSoon(appContext, b.allowMobileData)
        }
    }

    val hud = HudController(appContext, session, settings, momentsHub, { studio.shots.value.filter { !it.done }.map { it.text } }, bikes.observeBikes(), errors)
    val crashAlerts = CrashAlerts(appContext, settings, session, battery, appScope)
}
