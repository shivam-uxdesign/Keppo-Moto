package com.ridetrack.app.hud

import com.ridetrack.telemetry.moments.VoiceInWind
import android.content.Context
import androidx.compose.ui.graphics.asImageBitmap
import com.ridetrack.app.moments.MomentSource
import com.ridetrack.app.moments.MomentStatus
import com.ridetrack.app.moments.MomentsHub
import com.ridetrack.app.moments.MicRolePrefs
import com.ridetrack.app.ui.format.Format
import android.content.Intent
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import com.ridetrack.app.MainActivity
import com.ridetrack.app.data.HudLayout
import com.ridetrack.app.data.HudSize
import com.ridetrack.app.data.SettingsRepository
import com.ridetrack.app.data.VoiceDial
import com.ridetrack.app.ride.RideSessionManager
import com.ridetrack.app.ui.hud.HudControlActions
import com.ridetrack.telemetry.state.RideState
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch

/**
 * Shows the pop-up HUD when a ride is being recorded and Keppo Moto is not in front,
 * and removes it when the rider returns, the ride ends, or they hide it for this ride.
 * Its record button films a video (saved as a moment); rides start and end in the app.
 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
class HudController(
    private val context: Context,
    private val session: RideSessionManager,
    private val settings: SettingsRepository,
    private val moments: MomentsHub,
    /** The coach's "film next time" shots not ticked off yet, shown at the start of a ride. */
    private val shots: () -> List<String> = { emptyList() },
    /** The garage, for the pop-up's accent: the ridden bike's colour. */
    private val bikes: kotlinx.coroutines.flow.Flow<List<com.ridetrack.telemetry.model.Bike>> = kotlinx.coroutines.flow.emptyFlow(),
    private val errors: com.ridetrack.app.diag.ErrorLog? = null,
) {
    private val trail = HudTrail(HudTrail.prefs(context))
    private val scope = MainScope()
    private val appVisible = MutableStateFlow(true)
    /** The ride the rider hid the pop-up for; it stays hidden until that ride ends. */
    private val hiddenForRide = MutableStateFlow<String?>(null)
    private var stoppedSinceMillis: Long? = null
    /** A short note under the buttons (why a video couldn't start), with when it was set. */
    private val note = MutableStateFlow<Pair<String, Long>?>(null)

    /** A short note on the pop-up for a few seconds (e.g. a battery warning). */
    fun showNote(text: String, showMillis: Long = 10_000L) {
        // Notes show for SAVED_NOTE_MILLIS from their time: set it ahead to show this one longer.
        note.value = text to System.currentTimeMillis() + (showMillis - SAVED_NOTE_MILLIS).coerceAtLeast(0L)
    }
    /** "Start filming when I speak" and the voice dial, for the pop-up's meter and dial. */
    private val voice = MutableStateFlow(false to 0)

    private val actions: HudControlActions = object : HudControlActions {
        override fun setLayout(layout: HudLayout) { scope.launch { settings.setHudLayout(layout) } }
        override fun setSize(size: HudSize) { scope.launch { settings.setHudSize(size) } }
        override fun setOpacity(percent: Int) { scope.launch { settings.setHudOpacity(percent) } }
        override fun hideForRide() = hideForCurrentRide()
        override fun openApp() = openRideTrack()
        override fun closeControls() = overlay.closeControls()
        override fun recordVideo() {
            if (!session.startVideo()) note.value = "Turn on Moments in Keppo Moto to film" to System.currentTimeMillis()
        }
        override fun pauseVideo() = session.pauseVideo()
        override fun resumeVideo() = session.resumeVideo()
        override fun stopVideo() = session.stopVideo()
        override fun flipCamera() = session.flipCamera()
        override fun reconnectMic() {
            moments.reconnectMic()
            overlay.closeControls()
        }
        override fun undoMicSwap() = moments.undoMicSwap()
        override fun dismissMicSwap() = moments.dismissMicSwap()
        override fun setVoiceLevel(level: Int) {
            voice.value = voice.value.first to VoiceDial.clamp(level)
            scope.launch { settings.setVoiceLevel(level) }
        }
        override fun filledUp() {
            com.ridetrack.app.fuel.FilledUp.now(context)
            overlay.closeControls()
            note.value = "Fill-up noted · add the amount after the ride" to System.currentTimeMillis()
        }
    }

    /**
     * The pop-up's data, look, camera and controls, for the fixed HUD on Keep moving's directions
     * (the same card, in the app; the pop-up itself hides while the app is on screen).
     */
    val liveData: HudData? get() = overlay.data
    val liveSettings: com.ridetrack.app.data.HudSettings get() = overlay.settings
    val liveViewfinder: androidx.compose.ui.graphics.ImageBitmap? get() = overlay.viewfinder
    val liveAccent: Int? get() = overlay.accent
    val controls: HudControlActions get() = actions

    private val overlay: HudOverlay = HudOverlay(
        context = context,
        actions = actions,
        onHideByDrag = ::hideForCurrentRide,
        onPositionChanged = { x, y -> scope.launch { settings.setHudPosition(x, y) } },
    )

    fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> appVisible.value = true
                    Lifecycle.Event.ON_STOP -> appVisible.value = false
                    else -> Unit
                }
            },
        )

        scope.launch {
            combine(bikes, settings.settings, session.active) { garage, s, active ->
                if (s.matchAppToBike) com.ridetrack.app.ui.common.BikeColors.appAccent(garage, active?.bikeId ?: s.selectedBikeId) else null
            }.distinctUntilChanged().collect { overlay.accent = it }
        }
        scope.launch {
            combine(session.state, session.active, appVisible, settings.settings, hiddenForRide) { state, active, visible, s, hidden ->
                overlay.settings = s.hud
                want(active?.rideId?.takeIf { state.isActive }, visible, s.hud.enabled, hidden)
            }.distinctUntilChanged().collectLatest { w -> keepUp(w) }
        }

        scope.launch {
            combine(session.frame, session.state, session.active, moments.state, combine(session.manuallyPaused, moments.live, moments.liveSaved, note) { _, _, _, _ -> Unit }) { _, _, _, _, _ -> Unit }
                .collect { refreshData() }
        }

        scope.launch {
            moments.viewfinder.collect { overlay.viewfinder = it?.asImageBitmap() }
        }

        scope.launch {
            settings.settings.map { it.moments.voice to it.moments.voiceLevel }.distinctUntilChanged().collect { voice.value = it }
        }

        scope.launch {
            // The level meter: ~10 updates a second is plenty to watch.
            combine(moments.micLevel.sample(100), moments.speaking, voice) { _, _, _ -> Unit }.collect { if (voice.value.first) refreshData() }
        }

        scope.launch {
            // The two-mic meter, at the same rate.
            moments.twoMics.sample(100).collect { refreshData() }
        }

        scope.launch {
            // The chosen mic dropping out (or coming back): say so once under the pop-up.
            var missing: String? = null
            moments.state.map { it.micFallback }.distinctUntilChanged().collect { name ->
                val now = System.currentTimeMillis()
                when {
                    name != null && missing == null -> note.value = "$name disconnected · recording with the phone mic" to now
                    name == null && missing != null && moments.state.value.status != MomentStatus.OFF -> note.value = "$missing back" to now
                }
                missing = name
            }
        }

        scope.launch {
            // A video was asked for (your voice, an event) but the camera didn't start: say so,
            // so a grey badge never leaves you guessing.
            moments.liveFailed.collect { at -> if (at != null) note.value = "Camera didn't start · it'll try on the next moment" to at }
        }

        // Wind overloading the helmet mic: said once every few minutes, not on every gust.
        scope.launch {
            var lastSaid = 0L
            moments.micOverloaded.collect { over ->
                val now = System.currentTimeMillis()
                if (over && now - lastSaid > OVERLOAD_NOTE_EVERY_MS) {
                    lastSaid = now
                    note.value = "Mic overloaded by wind · your voice may not start a video (tips: Settings › Moments)" to now
                }
            }
        }

        scope.launch {
            // The voice keeps turning up on the side set as Engine even after the app swapped the mics
            // (or with no ride to swap them in): said once, and remembered so Settings offers the swap.
            moments.voiceOnEngineSide.collect { swapped ->
                if (!swapped) return@collect
                note.value = "Your voice is on the engine side · check the mics in Settings › Moments after the ride" to System.currentTimeMillis()
                MicRolePrefs.setVoiceOnMic2(context, true)
            }
        }

        scope.launch {
            // The app swapped the mics: the note with Undo shows at once and stays until tapped.
            moments.micSwapBanner.collect { refreshData() }
        }

        scope.launch {
            // "Speaking" for 30 s with no voice in it: engine or wind kept the video going.
            moments.liftDistrusted.collect { at ->
                if (at > 0) note.value = "That was engine noise, not your voice · it won't keep filming now" to at
            }
        }

        scope.launch {
            // Riding off after a break: say so briefly under the pop-up.
            var wasOnBreak = false
            session.frame.map { it?.onBreak == true }.distinctUntilChanged().collect { onBreak ->
                if (wasOnBreak && !onBreak && session.state.value.isActive) note.value = "Break over · ride resumed" to System.currentTimeMillis()
                wasOnBreak = onBreak
            }
        }

        scope.launch {
            // Reset per-ride state when a ride ends.
            session.state.collect { if (!it.isActive && it !is RideState.Saving) hiddenForRide.value = null }
        }

        scope.launch {
            // A ride that ends with the pop-up having gone away says why, in the error log.
            var wasRiding = false
            session.state.collect { s ->
                if (wasRiding && !s.isActive) {
                    val unexpected = trail.unexpected
                    trail.ended()?.let { said ->
                        Log.i(TAG, said)
                        if (unexpected) runCatching { errors?.warn("Pop-up", said) }
                    }
                }
                wasRiding = s.isActive
            }
        }

    }

    private fun refreshData() {
        val state = session.state.value
        val paused = state is RideState.Paused || (state is RideState.EndingRide && state.wasPaused)
        val now = System.currentTimeMillis()
        stoppedSinceMillis = if (paused) stoppedSinceMillis ?: now else null
        overlay.data = HudData.from(
            frame = session.frame.value,
            active = session.active.value,
            paused = paused,
            stoppedForMillis = stoppedSinceMillis?.let { now - it },
            camera = CameraIndicator.from(moments.state.value, filming = moments.live.value != null),
            manuallyPaused = session.manuallyPaused.value,
            video = moments.live.value?.let { HudVideo(it.source, it.starting, it.paused, it.elapsedMillis(now), it.back) },
            savedNote = moments.liveSaved.value?.takeIf { now - it.atMillis < SAVED_NOTE_MILLIS }?.let { saved ->
                (if (saved.source == MomentSource.GPS_LOST) "GPS back · saved · " else "Saved to moments · ") + Format.clock(saved.lengthMillis)
            } ?: note.value?.takeIf { now - it.second < SAVED_NOTE_MILLIS }?.first,
            moments = moments.state.value,
            // Clip and photo times come from ride frames, so count on the same clock.
            nowMillis = session.frame.value?.timeMillis ?: now,
        ).let { d ->
            // The first half minute of a ride: the shots to film today, one at a time.
            val shot = d.elapsedMillis?.takeIf { it in 0 until SHOTS_MILLIS }?.let { e ->
                shots().takeIf { it.isNotEmpty() }?.let { list -> "Film today: " + list[((e / SHOT_EACH_MILLIS) % list.size).toInt()] }
            }
            d.copy(savedNote = d.savedNote ?: shot)
        }.copy(
            voiceOn = voice.value.first && session.active.value?.moments != null,
            // The meter shows what the speech check uses: the mark comes down in wind, and with
            // two mics the helmet mic standing out from the engine mic fills the bar too.
            micLevelDb = run {
                val margin = VoiceInWind.margin(VoiceDial.MARGIN_DB, moments.wind.value)
                val fromLift = moments.micLift.value?.let { it / VoiceDial.LIFT_DB * margin }
                val fromHigh = moments.micHighLift.value?.let { it / VoiceDial.HIGH_DB * margin }
                listOfNotNull(moments.micLevel.value, fromLift, fromHigh).maxOrNull()
            },
            voiceMarginDb = VoiceInWind.margin(VoiceDial.MARGIN_DB, moments.wind.value),
            voiceLevel = voice.value.second,
            speaking = moments.speaking.value,
            voiceShare = moments.voiceShare.value.share,
            voiceShareNeeded = moments.voiceShare.value.needed,
            voiceLike = moments.voiceLike.value,
            twoMics = moments.twoMics.value,
            micsSwapped = moments.micSwapBanner.value,
        )
    }

    /** Whether the pop-up should be up, or why not. */
    private data class Want(val rideId: String?, val why: HudTrail.Why?) {
        val show: Boolean get() = rideId != null && why == null
    }

    private fun want(rideId: String?, appVisible: Boolean, enabled: Boolean, hiddenFor: String?) = Want(
        rideId,
        when {
            rideId == null -> null
            hiddenFor == rideId -> HudTrail.Why.DRAGGED
            !enabled -> HudTrail.Why.TURNED_OFF
            appVisible -> HudTrail.Why.APP_OPEN
            else -> null
        },
    )

    /**
     * Shows or hides the pop-up for [w], and while it should be up keeps it up: a show Android refuses
     * is tried again, and a pop-up Android removed is put back. Before, one refusal hid it for good.
     */
    private suspend fun keepUp(w: Want) {
        val ride = w.rideId
        if (ride != null) trail.riding(ride)
        if (!w.show) {
            if (overlay.isShowing && ride != null && w.why != null) trail.hid(ride, w.why)
            overlay.hide()
            return
        }
        ride!!
        var said: HudTrail.Why? = null
        while (true) {
            val why = when {
                !canDrawOverlays() -> HudTrail.Why.NO_PERMISSION
                overlay.isShowing && !overlay.attached -> { overlay.hide(); HudTrail.Why.REMOVED }
                overlay.isShowing -> null
                else -> {
                    refreshData()
                    if (overlay.show()) { trail.shown(ride); null } else HudTrail.Why.NOT_SHOWN
                }
            }
            if (why != null && why != said) {
                Log.w(TAG, "Pop-up down: ${why.label}")
                trail.hid(ride, why)
            }
            said = why
            kotlinx.coroutines.delay(if (why == null) CHECK_MS else RETRY_MS)
        }
    }

    private fun hideForCurrentRide() {
        val ride = session.active.value?.rideId
        if (ride != null && overlay.isShowing) trail.hid(ride, HudTrail.Why.DRAGGED)
        hiddenForRide.value = ride
        overlay.hide()
    }

    private fun openRideTrack() {
        overlay.closeControls()
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        runCatching { context.startActivity(intent) }.onFailure { Log.w(TAG, "Could not open app", it) }
    }

    private fun canDrawOverlays(): Boolean = OverlayPermission.isGranted(context)

    companion object {
        private const val OVERLOAD_NOTE_EVERY_MS = 5 * 60_000L
        private const val TAG = "HudController"
        /** While up: how often to check Android hasn't taken the pop-up away. */
        private const val CHECK_MS = 5_000L
        /** While it can't show: how soon to try again. */
        private const val RETRY_MS = 3_000L
        private const val SAVED_NOTE_MILLIS = 2_500L
        /** The shot list shows for the ride's first 30 s, each shot for 6 s. */
        private const val SHOTS_MILLIS = 30_000L
        private const val SHOT_EACH_MILLIS = 6_000L
    }
}
