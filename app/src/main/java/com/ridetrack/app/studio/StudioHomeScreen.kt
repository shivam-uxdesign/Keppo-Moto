package com.ridetrack.app.studio

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ridetrack.app.AppContainer
import com.ridetrack.app.moments.MomentKind
import com.ridetrack.app.ui.appViewModel
import com.ridetrack.app.ui.components.EmptyState
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.moments.Thumb
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtDimens
import com.ridetrack.app.ui.theme.RtType
import com.ridetrack.telemetry.model.RideEventType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.io.File

/** One idea for a ride, as the Studio tab shows it. */
data class IdeaCard(
    val title: String,
    val format: String,
    val why: String?,
    val lengthSec: Int,
    val thumb: File?,
    val made: Boolean,
    val fromClips: Boolean,
    /** When its unsaved edit was last changed; null when there's none. */
    val draftAt: Long? = null,
    /** Its opening clip and where in it, for a peek. */
    val peek: Pair<File, Long>? = null,
)

/** A ride Studio can make a Reel from. */
data class StudioRide(
    val id: String,
    val name: String,
    val startMillis: Long,
    val endMillis: Long,
    val distanceM: Double,
    val topSpeedMps: Double? = null,
    val clips: Int,
    val talking: Int,
    val thumbs: List<File>,
    /** Its ideas (Gemini's first, then Show all's), from the saved plan. */
    val ideas: List<IdeaCard> = emptyList(),
    val made: Int = 0,
    /** Clips whose words haven't been read yet. */
    val unread: Int = 0,
    /** Why ideas aren't there yet (waiting for Wi-Fi, Gemini's limit); null when not waiting. */
    val waiting: String? = null,
    /** Talking clips Gemini kept leaving out: Reels go ahead without their words. */
    val skipped: Int = 0,
    /** Gemini is choosing the ride's top Reels in the background right now. */
    val suggesting: Boolean = false,
)

/** What the Studio tab asks of its view model (a stand-in draws it in screenshots). */
internal interface StudioHomeActions {
    fun hide(rideId: String, title: String)
    fun unhide(rideId: String, title: String)
    fun makeAll(rideId: String, done: (Int) -> Unit)
    /** The ride's top 3 from its ideas, made in the background; [done] gets how many were queued. */
    fun makeTop(rideId: String, done: (Int) -> Unit) {}
    fun sendAllToJournal(rideId: String, done: (Int) -> Unit)
    fun picked(uris: List<android.net.Uri>, openRide: (String) -> Unit, openPhone: () -> Unit)
    /** Asks Gemini again for the clips it left out or hasn't written down yet. */
    fun tryWritingAgain(rideId: String) {}
    /** Goes on without the clips not written down: the ride's top Reels are found and made now. */
    fun makeWithoutThem(rideId: String) {}
    /** Gemini suggests what to make from the ride, right here; [say] gets what went wrong. */
    fun findIdeas(rideId: String, say: (String) -> Unit)
    /** Gemini writes [text] for the ride; it goes first in the ride's ideas and [written] gets its title. */
    fun ask(rideId: String, text: String, say: (String) -> Unit, written: (String) -> Unit)
    /** Makes one of the ride's ideas in the background, into the ride's row; [asked]: from the chat. */
    fun makeIdea(rideId: String, title: String, asked: Boolean, say: (String) -> Unit) {}
}

class StudioHomeViewModel(private val c: AppContainer) : ViewModel(), StudioHomeActions {
    private val prefs = c.appContext.getSharedPreferences("studio-feed", Context.MODE_PRIVATE)
    private val _hidden = MutableStateFlow(prefs.getStringSet(HIDDEN, emptySet()).orEmpty())
    /** Ideas the rider swiped away: "rideId|title". */
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    /** Bumped when a ride's saved ideas change here (found or asked for), so the feed reads them again. */
    private val plansChanged = MutableStateFlow(0)
    private val _working = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Rides Gemini is working on here: ride id → what it's doing ("Reading what you said"). */
    val working: StateFlow<Map<String, String>> = _working.asStateFlow()

    /** Rides with at least 2 clips, newest first; null while loading. */
    val rides: StateFlow<List<StudioRide>?> = kotlinx.coroutines.flow.combine(c.rides.observeCompleted(), c.reels.reels, plansChanged, c.transcripts.status, AfterRideWorker.jobs(c.appContext)) { rides, reels, _, _, _ -> rides to reels }.map { (rides, reels) ->
        val clips = c.moments.all().filter { it.kind == MomentKind.CLIP && it.file.isFile && (it.durationMillis ?: 0) >= 1_500 }.groupBy { it.rideId }
        val now = System.currentTimeMillis()
        val geminiAt = com.ridetrack.app.transcribe.GeminiQuota.freeAt(com.ridetrack.app.transcribe.GeminiQuota.STORY)?.takeIf { it > now }
        val status = c.transcripts.status.value
        val since = c.transcripts.since
        rides.mapNotNull { r ->
            val ms = clips[r.id].orEmpty()
            if (ms.size < 2) return@mapNotNull null
            val madeIdeas = reels.filter { it.rideId == r.id && it.deletedAt == null }
            val thumbOf = ms.associate { it.id to it.thumb?.takeIf(File::isFile) }
            val fileOf = ms.associate { it.id to it.file }
            val drafts = File(c.appContext.filesDir, "studio-drafts")
            // One card per moment: other takes on it are in the editor's Ideas (every idea of the ride).
            val ideas = IdeaGroups.group(planOf(r.id)) { it }.map { it.main }.map { sc ->
                val first = sc.sections.firstOrNull { it.shots.isNotEmpty() }?.shots?.first()
                IdeaCard(
                    title = sc.title, format = sc.format.label, why = sc.why, lengthSec = sc.lengthSec,
                    thumb = first?.clip?.let { thumbOf[it] } ?: ms.first().thumb,
                    made = madeIdeas.any { it.idea == sc.title }, fromClips = sc.every,
                    draftAt = File(drafts, "ride-${r.id}-idea-" + Integer.toHexString(sc.title.hashCode()) + ".json").takeIf { it.isFile }?.lastModified(),
                    peek = first?.let { sh -> fileOf[sh.clip]?.let { it to sh.inMs } },
                )
            }
            val after = if (ideas.isEmpty()) AfterRideWorker.state(c.appContext, r.id) else null
            val waiting = if (ideas.isEmpty()) {
                when {
                    after == null || after == androidx.work.WorkInfo.State.RUNNING -> null
                    geminiAt != null -> "Gemini is free again at ${com.ridetrack.app.transcribe.GeminiQuota.clock(geminiAt)}"
                    else -> "Ideas are waiting for a connection"
                }
            } else {
                null
            }
            StudioRide(
                ideas = ideas,
                made = madeIdeas.size,
                // Only what the background job writes down: talking clips not done yet (done, empty or given up on aren't).
                unread = ms.count { RideEventType.VOICE in it.types && it.transcript == null && it.timeMillis >= since && StudioText.load(it.file) == null },
                waiting = waiting,
                skipped = ms.count { it.id in status.gaveUp },
                suggesting = after == androidx.work.WorkInfo.State.RUNNING,
                id = r.id,
                name = r.name,
                startMillis = r.startTimeMillis,
                endMillis = r.endTimeMillis ?: r.startTimeMillis,
                distanceM = r.stats.distanceM,
                topSpeedMps = r.stats.maxSpeedMps,
                clips = ms.size,
                talking = ms.count { m -> RideEventType.VOICE in m.types || !m.transcript.isNullOrBlank() },
                thumbs = ms.sortedByDescending { it.starred }.mapNotNull { it.thumb?.takeIf(File::isFile) }.take(3),
            )
        }.sortedByDescending { it.startMillis }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The saved ideas of a ride. */
    private fun planOf(rideId: String): List<Script> = runCatching {
        val f = File(File(c.appContext.filesDir, "studio-plans"), "$rideId.json")
        if (!f.isFile) return emptyList()
        val a = org.json.JSONObject(f.readText()).getJSONArray("pieces")
        (0 until a.length()).mapNotNull { ScriptJson.read(a.optJSONObject(it)) }
    }.getOrDefault(emptyList())


    override fun tryWritingAgain(rideId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ids = c.moments.all().filter { it.rideId == rideId && it.kind == MomentKind.CLIP && RideEventType.VOICE in it.types && (it.transcript == null || it.id in c.transcripts.status.value.gaveUp) }.map { it.id }
            c.transcripts.tryAgain(ids, c.moments)
        }
    }

    override fun makeWithoutThem(rideId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            // The clips still waiting stop holding the ride up; Try again still asks for them later.
            val ids = c.moments.all().filter { it.rideId == rideId && it.kind == MomentKind.CLIP && RideEventType.VOICE in it.types && it.transcript == null }.map { it.id }
            ids.forEach { c.moments.setTranscript(it, "") }
            c.transcripts.giveUp(ids)
            AfterRideWorker.schedule(c.appContext, rideId, now = true)
        }
    }

    /** Every idea of [rideId] not made yet, made in the background; [done] gets how many. */
    override fun makeTop(rideId: String, done: (Int) -> Unit) {
        viewModelScope.launch { done(StudioBatch.makeTop(c, rideId, service = true)) }
    }

    override fun makeAll(rideId: String, done: (Int) -> Unit) {
        viewModelScope.launch { done(StudioBatch.makeAll(c, rideId, service = true)) }
    }

    /** This ride's Reels into its Keppo Journal entry. */
    override fun sendAllToJournal(rideId: String, done: (Int) -> Unit) {
        viewModelScope.launch {
            val list = c.reels.reels.value.filter { it.rideId == rideId && it.deletedAt == null }
            if (list.isNotEmpty()) sendToJournal(c, list)
            done(list.size)
        }
    }

    override fun findIdeas(rideId: String, say: (String) -> Unit) = work(rideId, "Getting the ride ready", say) { engine ->
        val gemini = c.transcripts.available
        if (gemini && c.studio.options.captions && kotlinx.coroutines.withContext(Dispatchers.IO) { engine.unreadCount() } > 0) {
            status(rideId, "Reading what you said")
            val read = engine.readCaptions(onProgress = { d -> status(rideId, "Reading what you said · $d") })
            read.unreachable?.let { return@work say(com.ridetrack.app.transcribe.GeminiNet.message(it)) }
        }
        status(rideId, if (gemini) "Gemini is suggesting what to make" else "Finding ideas")
        when (val r = engine.suggest(engine.card?.title.orEmpty())) {
            is Suggested.Unreachable -> say(com.ridetrack.app.transcribe.GeminiNet.message(r.error))
            Suggested.Busy -> say("Gemini's free limit is used up, so it can't suggest now.")
            is Suggested.Scripts -> if (r.scripts.isEmpty()) say("No ideas came back. Try again in a bit.")
        }
    }

    /** Gemini lists every story in the ride (one request); they join its ideas. */
    fun everyStory(rideId: String, say: (String) -> Unit) = work(rideId, "Gemini is reading the whole ride", say) { engine ->
        when (val r = engine.suggest(engine.card?.title.orEmpty(), all = true)) {
            is Suggested.Unreachable -> say(com.ridetrack.app.transcribe.GeminiNet.message(r.error))
            Suggested.Busy -> say("Gemini's free limit is used up, so it can't read the ride now.")
            is Suggested.Scripts -> say("${r.scripts.size} stories in this ride")
        }
    }

    override fun ask(rideId: String, text: String, say: (String) -> Unit, written: (String) -> Unit) {
        val t = text.trim()
        if (t.isEmpty()) return
        if (!c.transcripts.available) return say("Gemini isn't in this build")
        c.studio.rememberAsk(t)
        work(rideId, "Gemini is writing “${t.take(40)}”", say) { engine ->
            val sc = try {
                engine.ask(t)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                c.errors.record("Studio ask", "Gemini couldn't write what you asked for", e)
                return@work say(StudioEngine.askProblem(e))
            }
            engine.putFirst(sc)
            plansChanged.value++
            written(sc.title)
        }
    }

    override fun makeIdea(rideId: String, title: String, asked: Boolean, say: (String) -> Unit) {
        if (!c.studioOpen()) return say("This week's free Reel is made. Pro makes any idea, any time.")
        viewModelScope.launch {
            try {
                val engine = StudioEngine(c, rideId)
                engine.load()?.let { return@launch say(it) }
                val pc = engine.pieces(engine.loadPlan().orEmpty()).firstOrNull { it.script.title == title }
                    ?: return@launch say("That idea isn't in the ride's plan any more")
                val s = StudioState(
                    title = engine.card?.title.orEmpty(), options = c.studio.options,
                    musicUri = c.studio.music?.first?.let(android.net.Uri::parse), musicName = c.studio.music?.second,
                )
                val job = engine.job(pc, s) ?: return@launch say("This ride's clips aren't on the phone any more")
                c.reelMaker.enqueue(listOf(job.copy(project = job.project.copy(asked = asked))))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                c.errors.record("Studio make", "Couldn't start making \"$title\"", e)
                say("Couldn't start making it: ${e.message ?: "something went wrong"}")
            }
        }
    }

    /** One Gemini job for a ride at a time, its status shown on the feed while it runs. */
    private fun work(rideId: String, first: String, say: (String) -> Unit, block: suspend (StudioEngine) -> Unit) {
        if (rideId in _working.value) return
        // As the ride's Studio was: a free rider whose weekly Reel is made waits (or goes Pro).
        if (!c.studioOpen()) return say("This week's free Reel is made. Pro finds ideas any time.")
        status(rideId, first)
        viewModelScope.launch {
            try {
                val engine = StudioEngine(c, rideId)
                engine.load()?.let { return@launch say(it) }
                block(engine)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                c.errors.record("Studio ideas", "Couldn't find ideas", e)
                say("Couldn't find ideas (${e.message?.take(60) ?: e.javaClass.simpleName})")
            } finally {
                _working.value = _working.value - rideId
                plansChanged.value++
            }
        }
    }

    private fun status(rideId: String, text: String) {
        _working.value = _working.value + (rideId to text)
    }

    override fun hide(rideId: String, title: String) = setHidden(_hidden.value + "$rideId|$title")
    override fun unhide(rideId: String, title: String) = setHidden(_hidden.value - "$rideId|$title")
    private fun setHidden(v: Set<String>) {
        _hidden.value = v
        prefs.edit().putStringSet(HIDDEN, v).apply()
    }

    /**
     * Videos picked for a new Reel: when all were filmed during one recorded ride, that ride's
     * Studio opens with them (real speed and route); otherwise Studio for phone videos only.
     */
    override fun picked(uris: List<android.net.Uri>, openRide: (String) -> Unit, openPhone: () -> Unit) {
        viewModelScope.launch { PhonePick.take(c, uris)?.let(openRide) ?: openPhone() }
    }

    /** Read again on coming back: an idea can be hidden from its own page. */
    fun reloadHidden() { _hidden.value = prefs.getStringSet(HIDDEN, emptySet()).orEmpty() }

    companion object {
        private const val HIDDEN = "hidden"
        /** Hides an idea from anywhere (its own page); the Studio tab reads it again when it shows. */
        fun hideIdea(context: Context, rideId: String, title: String) {
            val prefs = context.getSharedPreferences("studio-feed", Context.MODE_PRIVATE)
            prefs.edit().putStringSet(HIDDEN, prefs.getStringSet(HIDDEN, emptySet()).orEmpty() + "$rideId|$title").apply()
        }
    }
}

/** Videos picked from the phone: kept for the editor; filmed on a ride, they open in that ride's Studio. */
internal object PhonePick {
    /** The ride the videos were all filmed on (they then get its speed and route), or null. */
    suspend fun take(c: com.ridetrack.app.AppContainer, uris: List<android.net.Uri>): String? {
        val times = kotlinx.coroutines.withContext(Dispatchers.IO) { uris.mapNotNull { PhoneVideos.read(c.appContext, it)?.startMillis } }
        val ride = c.rides.observeCompleted().first().firstOrNull { r ->
            val end = r.endTimeMillis ?: return@firstOrNull false
            times.isNotEmpty() && times.all { it in (r.startTimeMillis - 120_000)..(end + 120_000) }
        }
        c.studio.setPending(uris)
        return ride?.id
    }
}

/**
 * The Studio tab: a strip of rides, then the chosen ride's ideas one big card at a time
 * (swipe up for the next, left to hide, hold for options, tap to open it in the editor).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudioHomeScreen(
    /** A ride's clips straight in the editor, made your own way (no idea to start from). */
    onOwnWay: (String) -> Unit,
    onOpenPhone: (reelId: String?) -> Unit,
    onOpenReels: () -> Unit,
    onOpenStyles: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenIdea: (rideId: String, title: String, make: Boolean) -> Unit = { r, _, _ -> onOwnWay(r) },
    onOpenPaywall: () -> Unit = {},
    startRide: String? = null,
    onBack: (() -> Unit)? = null,
    onOpenStoryboard: () -> Unit = {},
    /** A saved Reel in the editor (an ask across all rides opens its result there). */
    onOpenSaved: (rideId: String, reelId: String) -> Unit = { _, _ -> },
    /** A ride's Reels in the player, starting at [reelId]. */
    onOpenReview: (reelId: String, rideId: String) -> Unit = { _, _ -> },
) {
    val c = com.ridetrack.app.ui.appContainer()
    val pro by c.entitlements.pro.collectAsStateWithLifecycle()
    val usedAt by c.freeReels.usedAt.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    // A free rider whose weekly Reel is made: Studio shows through, blurred, under the lock.
    val locked = !pro && !com.ridetrack.app.pro.FreeReelRule.available(usedAt, now)
    val consent by c.aiConsent.given.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        Box(if (locked || !consent) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize()) {
            StudioHomeBody(onOwnWay, onOpenPhone, onOpenReels, onOpenStyles, onOpenSearch, onOpenSettings, onOpenIdea, startRide, onBack, onOpenSaved, onOpenReview)
        }
        if (!consent) com.ridetrack.app.ui.pro.AiConsentCard(onNotNow = null)
        else if (locked) com.ridetrack.app.ui.pro.StudioLocked(com.ridetrack.app.pro.FreeReelRule.nextAt(usedAt, now), onOpenPaywall, onOpenReels = onOpenReels)
        else {
            if (!pro) com.ridetrack.app.ui.pro.FreeReelChip(onOpenPaywall, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudioHomeBody(
    onOwnWay: (String) -> Unit,
    onOpenPhone: (reelId: String?) -> Unit,
    onOpenReels: () -> Unit,
    onOpenStyles: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIdea: (rideId: String, title: String, make: Boolean) -> Unit,
    startRide: String?,
    onBack: (() -> Unit)?,
    onOpenSaved: (rideId: String, reelId: String) -> Unit,
    onOpenReview: (reelId: String, rideId: String) -> Unit,
) {
    val vm = appViewModel { StudioHomeViewModel(it) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { vm.reloadHidden() }
    // Asking across all rides: its own screen over the feed.
    val askAll = appViewModel { AskAllViewModel(it) }
    val asking by askAll.state.collectAsStateWithLifecycle()
    val askNote by askAll.note.collectAsStateWithLifecycle()
    val rides by vm.rides.collectAsStateWithLifecycle()
    val hidden by vm.hidden.collectAsStateWithLifecycle()
    val reels by com.ridetrack.app.ui.appContainer().reels.reels.collectAsStateWithLifecycle()
    val working by vm.working.collectAsStateWithLifecycle()
    val c = com.ridetrack.app.ui.appContainer()
    val nav = com.ridetrack.app.ui.nav.LocalNavigate.current
    val scope = rememberCoroutineScope()
    // Made by Studio and not watched yet; and what keeps coming back across rides (read off the main thread).
    val ready = remember(reels) { c.postPlan.queue(reels).size }
    var themes by remember { mutableStateOf<List<Theme>>(emptyList()) }
    var themesSeen by remember { mutableStateOf(0) }
    var themeNote by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reels.size, themesSeen) { themes = runCatching { Compilations.themes(c) }.getOrDefault(emptyList()) }
    // Each ride's row: its Reels, what's being made for it, and what failed.
    val maker by c.reelMaker.state.collectAsStateWithLifecycle()
    val seen by c.reelsSeen.seen.collectAsStateWithLifecycle()
    val writingRun by remember { c.transcripts.run }.collectAsStateWithLifecycle(initialValue = com.ridetrack.app.transcribe.TranscribeRun.IDLE)
    val writingStatus by c.transcripts.status.collectAsStateWithLifecycle()
    val tiles = remember(rides, reels, maker, seen) {
        rides.orEmpty().associate { r -> r.id to RowTiles.build(r.id, reels, maker, seen) { id -> c.reels.cover(id).takeIf { it.isFile } } }
    }
    StudioHomeContent(
        vm, rides, hidden, reels.count { it.deletedAt == null },
        onOwnWay, onOpenPhone, onOpenReels, onOpenStyles, onOpenSearch, onOpenSettings, onOpenIdea,
        pill = { open -> MakingPill(Modifier.fillMaxWidth(), open) },
        makingSheet = { visible, close -> MakingSheet(visible, close) },
        startRide = startRide,
        onBack = onBack,
        working = working,
        askAll = askAll::ask,
        message = askNote ?: themeNote,
        onMessageShown = { askAll.note.value = null; themeNote = null },
        ready = ready,
        noticed = themes.firstOrNull(),
        onMakeTheme = { t ->
            scope.launch {
                themeNote = if (Compilations.make(c, t)) "Making \u201c${t.title}\u201d: it'll be in the Library when it's done" else "Its clips couldn't be found"
                Compilations.dismiss(c.appContext, t.label); themesSeen++
            }
        },
        onSkipTheme = { t -> Compilations.dismiss(c.appContext, t.label); themesSeen++ },
        tiles = tiles,
        onOpenTile = { rideId, t -> c.reelsSeen.mark(t.id); onOpenReview(t.id, rideId) },
        onRetry = { rideId, t ->
            c.reelMaker.dismissFailed(t.id)
            vm.makeIdea(rideId, t.idea ?: t.title, asked = t.source == ReelSource.ASKED) { askAll.note.value = it }
        },
        onMakeMore = { nav(com.ridetrack.app.ui.nav.Routes.makeMore(it)) },
        writing = writingRun,
        writingStatus = writingStatus,
        onWhatsWrong = { nav(com.ridetrack.app.ui.nav.Routes.profilePage(com.ridetrack.app.ui.profile.ProfilePage.MOMENTS)) },
        routeView = { id, m ->
            var pts by remember(id) { mutableStateOf<List<com.ridetrack.app.ui.components.GeoPoint>>(emptyList()) }
            LaunchedEffect(id) { pts = runCatching { c.routes.route(id) }.getOrDefault(emptyList()) }
            com.ridetrack.app.ui.components.RouteThumbnail(pts, m)
        },
        rideSheet = { r, close ->
            RideSheet(r, close, onOpenRide = { id -> close(); nav(com.ridetrack.app.ui.nav.Routes.detail(id)) }, onMakeMore = { id -> close(); nav(com.ridetrack.app.ui.nav.Routes.makeMore(id)) })
        },
        planView = { com.ridetrack.app.studio.storyboard.StoryboardListScreen(onBack = {}, onOpen = { nav(com.ridetrack.app.ui.nav.Routes.storyboardChat(it)) }, onGear = { nav(com.ridetrack.app.ui.nav.Routes.STORYBOARD_GEAR) }, embedded = true) },
    )
    if (asking != null) AskAllSheet(askAll, onOpenReel = onOpenSaved, onNote = { askAll.note.value = it })
}

/** The Studio tab itself, drawn from [rides]; [pill] and [makingSheet] are the background-making parts. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StudioHomeContent(
    vm: StudioHomeActions,
    rides: List<StudioRide>?,
    hidden: Set<String>,
    made: Int,
    onOwnWay: (String) -> Unit,
    onOpenPhone: (reelId: String?) -> Unit,
    onOpenReels: () -> Unit,
    onOpenStyles: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIdea: (rideId: String, title: String, make: Boolean) -> Unit,
    pill: @Composable (open: () -> Unit) -> Unit = {},
    makingSheet: @Composable (visible: Boolean, close: () -> Unit) -> Unit = { _, _ -> },
    /** The ride to show first (from a ride's page, Home, search…), the same feed as the tab. */
    startRide: String? = null,
    /** Set when opened from outside the tab: a back arrow in the top bar. */
    onBack: (() -> Unit)? = null,
    /** Rides Gemini is working on here (finding ideas, writing an ask): ride id → what it's doing. */
    working: Map<String, String> = emptyMap(),
    /** Asks across all rides (null: the switch shows, sending does nothing, as in screenshots). */
    askAll: ((String) -> Unit)? = null,
    /** A note from elsewhere to show at the bottom ("Making … in the background"), once. */
    message: String? = null,
    onMessageShown: () -> Unit = {},
    /** Reels Studio made that haven't been watched yet. */
    ready: Int = 0,
    /** Something that keeps coming back across rides, offered as a compilation under All rides. */
    noticed: Theme? = null,
    onMakeTheme: (Theme) -> Unit = {},
    onSkipTheme: (Theme) -> Unit = {},
    /** Open with the ask on All rides (screenshots). */
    startEveryRide: Boolean = false,
    /** Each ride's row: made, being made, failed (ride id → tiles). */
    tiles: Map<String, List<RowTile>> = emptyMap(),
    onOpenTile: (rideId: String, tile: RowTile) -> Unit = { _, _ -> },
    onRetry: (rideId: String, tile: RowTile) -> Unit = { _, _ -> },
    /** The Plan view (storyboards, series, gear). */
    planView: @Composable () -> Unit = {},
    startPlan: Boolean = false,
    /** Make more from a ride: its own page. */
    onMakeMore: (rideId: String) -> Unit = {},
    /** A ride's route, small, for its strip. */
    routeView: @Composable (rideId: String, Modifier) -> Unit = { _, _ -> },
    /** The writing-down job right now. */
    writing: com.ridetrack.app.transcribe.TranscribeRun = com.ridetrack.app.transcribe.TranscribeRun.IDLE,
    /** The writing-down job's last problem, retry time and given-up clips. */
    writingStatus: com.ridetrack.app.transcribe.TranscriptStatus = com.ridetrack.app.transcribe.TranscriptStatus(),
    /** Where Gemini's setup and its problems are explained (You › Moments). */
    onWhatsWrong: () -> Unit = {},
    /** The ride sheet over Studio (null: closed). */
    rideSheet: @Composable (ride: StudioRide?, close: () -> Unit) -> Unit = { _, _ -> },
) {
    val haptics = LocalHapticFeedback.current
    // An idea Gemini wrote opens in the editor only while the feed is on screen (not after leaving it).
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var picked by rememberSaveable { mutableStateOf(startRide) }
    // A Gemini result being reported: its title and line ("" for a general report).
    var reporting by remember { mutableStateOf<Pair<String, String>?>(null) }
    var more by remember { mutableStateOf(false) }
    var making by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) { if (note != null) { delay(3_000); note = null } }
    LaunchedEffect(message) { message?.let { note = it; onMessageShown() } }
    // Where the Ask box looks: this ride, or every ride.
    var everyRide by rememberSaveable { mutableStateOf(startEveryRide) }
    var quick by remember { mutableStateOf<IdeaCard?>(null) }
    var undo by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(undo) { if (undo != null) { delay(4_000); undo = null } }

    val list = rides
    fun visible(r: StudioRide) = r.ideas.filter { "${r.id}|${it.title}" !in hidden }
    var plan by rememberSaveable { mutableStateOf(startPlan) }
    var switching by remember { mutableStateOf(false) }
    var chatting by remember { mutableStateOf(false) }
    var sheetRide by remember { mutableStateOf<String?>(null) }
    val navTo = com.ridetrack.app.ui.nav.LocalNavigate.current
    // Each ride's chat, while Studio is open.
    val chats = remember { androidx.compose.runtime.mutableStateMapOf<String, List<ChatLine>>() }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Column(Modifier.padding(horizontal = RtDimens.screenPadding)) {
                // ---- top bar: the title, the Library (every Reel), more
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    onBack?.let { RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = it) }
                    Text("Studio", style = RtType.title, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
                    Box {
                        RoundIcon(Icons.Outlined.VideoLibrary, "Library, every Reel", onClick = onOpenReels)
                        if (ready > 0) Box(Modifier.align(Alignment.TopEnd).size(10.dp).clip(RoundedCornerShape(50)).background(RtColors.Primary))
                    }
                    RoundIcon(Icons.Outlined.MoreHoriz, "More") { more = true }
                }
                // Reels (what's made from rides) · Plan (storyboards, series, gear: what to film next).
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(50)).background(RtColors.Surface).padding(4.dp)) {
                    listOf("Reels" to false, "Plan" to true).forEach { (label, isPlan) ->
                        val on = plan == isPlan
                        Text(
                            label, style = RtType.button, color = if (on) RtColors.OnInverse else RtColors.TextSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) RtColors.Inverse else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable(role = Role.Tab) { plan = isPlan }.padding(vertical = 9.dp),
                        )
                    }
                }
                pill { making = true }
            }
            if (plan) {
                Box(Modifier.weight(1f)) { planView() }
                return@Column
            }
            if (list == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = RtColors.Primary, strokeWidth = 2.dp) }
                return@Column
            }
            if (list.isEmpty()) {
                Box(Modifier.padding(horizontal = RtDimens.screenPadding)) {
                    EmptyState(
                        title = "No rides with clips yet",
                        message = "Turn on Moments on Home before a ride. After the ride, Studio makes its best Reels here. Or make one from your own videos (More › New Reel).",
                        icon = Icons.Outlined.Movie,
                    )
                }
                return@Column
            }
            // Made and not posted yet, across rides: one card at the top.
            val toPost = list.flatMap { r -> tiles[r.id].orEmpty().filter { it.state == TileState.NEW || it.state == TileState.READY }.map { r.id to it } }
            if (toPost.isNotEmpty()) ReadyToPost(toPost.map { it.second }, Modifier.padding(horizontal = RtDimens.screenPadding, vertical = 4.dp)) { toPost.first().let { (rid, t) -> onOpenTile(rid, t) } }
            // The ride shown: the one picked, else the latest.
            val ride = list.firstOrNull { it.id == picked } ?: list.first()
            val rowTiles = tiles[ride.id].orEmpty()
            val inRow = rowTiles.filter { it.state in setOf(TileState.MAKING, TileState.QUEUED, TileState.FAILED) }.map { it.title }.toSet()
            RideReels(
                ride, rowTiles,
                ideas = visible(ride).filter { !it.made && it.title !in inRow },
                working = working[ride.id],
                onSwitch = { switching = true },
                onOpen = { onOpenTile(ride.id, it) },
                onRetry = { onRetry(ride.id, it) },
                onFindIdeas = { vm.findIdeas(ride.id) { note = it } },
                onFacts = { sheetRide = ride.id },
                onMakeMore = { onMakeMore(ride.id) },
                route = { m -> routeView(ride.id, m) },
                writing = writing,
                writingStatus = writingStatus,
                onTryAgain = { vm.tryWritingAgain(ride.id) },
                onWithoutThem = { vm.makeWithoutThem(ride.id) },
                onWhatsWrong = onWhatsWrong,
                onMakeTop = { vm.makeTop(ride.id) { n -> note = if (n == 0) "They're made or being made already" else "Making $n: they'll show here as they're ready" } },
                modifier = Modifier.weight(1f).padding(top = 12.dp),
                others = list.filter { it.id != ride.id }.take(6).map { r -> OtherRide(r.id, rideLabel(r), visible(r).count { !it.made }, tiles[r.id].orEmpty().count { it.state != TileState.FAILED }, r.thumbs.firstOrNull()) },
                onOther = { picked = it },
            )
            AskBar({ chatting = true }, Modifier.padding(horizontal = RtDimens.screenPadding, vertical = 10.dp))
        }

        // ---- "Idea hidden · Undo"
        AnimatedVisibility(undo != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp, start = 16.dp, end = 16.dp), enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RtColors.Inverse).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Idea hidden", style = RtType.body, color = RtColors.OnInverse, modifier = Modifier.weight(1f))
                Text("Undo", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clickable(role = Role.Button) { undo?.let { (r, t) -> vm.unhide(r, t) }; undo = null }.padding(6.dp))
            }
        }

        AnimatedVisibility(note != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp, start = 16.dp, end = 16.dp), enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
            Text(note.orEmpty(), style = RtType.body, color = RtColors.OnInverse, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RtColors.Inverse).padding(horizontal = 14.dp, vertical = 12.dp))
        }

        val current = list?.firstOrNull { it.id == picked } ?: list?.firstOrNull()
        StudioSheet(switching, { switching = false }, title = "Switch ride") {
            list?.let { l ->
                RideSwitch(l, current?.id, newOf = { id -> tiles[id].orEmpty().count { it.state == TileState.NEW } }) { picked = it; switching = false }
            }
        }
        // ---- the one ride chat, full screen; the chip says what it's about (a ride, or all rides)
        var scoping by remember { mutableStateOf(false) }
        if (chatting && current != null) {
            val r = current
            val key = if (everyRide) "*" else r.id
            fun put(l: List<ChatLine>) { chats[key] = l }
            RideChatPage(
                scope = if (everyRide) "All rides" else "This ride · ${rideLabel(r)}",
                onScope = { scoping = true },
                lines = chats[key].orEmpty(),
                tiles = tiles[r.id].orEmpty(),
                chips = if (everyRide) listOf("Every time I talked about the bike", "All my downshifts", "Rain rides") else listOf("15 s, funny", "Just the downshifts", "With music, no talking", "The whole ride in 30 s"),
                empty = if (everyRide) "Say what to find across every ride: “every time I talked about the bike”. Keppo finds the clips; you narrow them down." else "Say what you want: “15 s, funny, the bit where the bus cut in”. It's made into this ride's row.",
                placeholder = if (everyRide) "Ask across all rides…" else "Ask for a Reel…",
                onSend = { t ->
                    put(chats[key].orEmpty() + ChatLine(true, t))
                    when {
                        everyRide -> askAll?.let { put(chats[key].orEmpty() + ChatLine(false, "Looking across every ride…")); it(t) } ?: put(chats[key].orEmpty() + ChatLine(false, "Asking across all rides isn't on in this build."))
                        working[r.id] != null -> put(chats[key].orEmpty() + ChatLine(false, "Studio is still busy with this ride (${working[r.id]}). Ask again in a moment."))
                        else -> {
                            put(chats[key].orEmpty() + ChatLine(false, "Writing it…"))
                            vm.ask(r.id, t, say = { msg -> put(chats[key].orEmpty().dropLast(1) + ChatLine(false, msg)) }) { title ->
                                put(chats[key].orEmpty().dropLast(1) + ChatLine(false, "\u201c$title\u201d is first in this ride's row now.", reel = title))
                                vm.makeIdea(r.id, title, asked = true) { msg -> put(chats[key].orEmpty() + ChatLine(false, msg)) }
                            }
                        }
                    }
                },
                onOpen = { chatting = false; onOpenTile(r.id, it) },
                onBack = { chatting = false },
            )
            ScopeSheet(
                scoping, { scoping = false }, list.orEmpty().map { it.id to rideLabel(it) }, r.id, everyRide,
            ) { id -> scoping = false; if (id == null) everyRide = true else { everyRide = false; picked = id } }
        }
        StudioSheet(more, { more = false }) {
            // Everything but the feed and the Library lives here, so Studio's first screen stays calm.
            SheetRow("Search", "Rides, moments, what you said and Reels") { more = false; onOpenSearch() }
            SheetRow("Styles", "Every style, the Reels made in each, the brand kit") { more = false; onOpenStyles() }
            SheetRow("Series", "Your series and their episodes") { more = false; navTo(com.ridetrack.app.ui.nav.Routes.SERIES_LIST) }
            val shown = list?.firstOrNull { it.id == picked } ?: list?.firstOrNull { visible(it).isNotEmpty() } ?: list?.firstOrNull()
            shown?.takeIf { visible(it).any { i -> !i.made && !i.fromClips } }?.let { r ->
                SheetRow("Make all of this ride's ideas", "In the background, into its row") {
                    more = false
                    vm.makeAll(r.id) { n -> note = if (n == 0) "All its ideas are made already" else "Making $n in the background" }
                }
            }
            shown?.takeIf { it.made > 0 }?.let { r ->
                SheetRow("Send ${r.name}'s Reels to Keppo Journal") { more = false; vm.sendAllToJournal(r.id) { n -> note = "Sent $n to Keppo Journal" } }
            }
            SheetRow("Settings", "After each ride, what new videos start with, saving") { more = false; onOpenSettings() }
            SheetRow("Report a Gemini result", "Something it wrote was offensive, harmful or made up") { more = false; reporting = "" to "" }
        }
        makingSheet(making) { making = false }
        rideSheet(list?.firstOrNull { it.id == sheetRide }) { sheetRide = null }
        reporting?.let { (title, line) ->
            com.ridetrack.app.ui.pro.AiReportDialog(if (title.isBlank()) "Gemini result" else "idea", listOf(title, line).filter { it.isNotBlank() }.joinToString(": ")) { sent ->
                reporting = null
                if (sent) note = "Thanks: reported. It helps make Studio better."
            }
        }
        StudioSheet(quick != null, { quick = null }, title = quick?.title) {
            val r = list?.firstOrNull { it.id == picked } ?: list?.firstOrNull { it.ideas.any { i -> i.title == quick?.title } }
            quick?.let { idea ->
                // A peek: its opening clip plays.
                idea.peek?.let { (file, at) -> Player(android.net.Uri.fromFile(file), Modifier.align(Alignment.CenterHorizontally), seek = at to idea.title.hashCode().toLong(), height = 240.dp) }
                r?.let { rr -> IdeaThumbs(rr.id, idea.title) { m -> note = m } }
                SheetRow("Open it", "Its shots and a chat: change it before it's made") { quick = null; r?.let { navTo(com.ridetrack.app.ui.nav.Routes.ideaChat(it.id, idea.title)) } }
                SheetRow("Make it", "In the background, into the ride's row") { quick = null; r?.let { vm.makeIdea(it.id, idea.title, asked = false) { m -> note = m } } }
                SheetRow("Hide this idea", danger = true) { quick = null; r?.let { vm.hide(it.id, idea.title); undo = it.id to idea.title } }
                SheetRow("Report this idea", "Offensive, harmful or made up: Gemini wrote it") { quick = null; reporting = idea.title to (idea.why ?: "") }
            }
        }
    }
}
