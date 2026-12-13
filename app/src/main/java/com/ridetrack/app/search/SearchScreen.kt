package com.ridetrack.app.search

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ridetrack.app.AppContainer
import com.ridetrack.app.moments.Moment
import com.ridetrack.app.moments.MomentKind
import com.ridetrack.app.studio.AskClip
import com.ridetrack.app.studio.AskPrompt
import com.ridetrack.app.studio.AskSearch
import com.ridetrack.app.studio.CaptionLine
import com.ridetrack.app.studio.ClipDownshifts
import com.ridetrack.app.studio.ClipSeen
import com.ridetrack.app.studio.StudioGemini
import com.ridetrack.app.studio.StudioText
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.appViewModel
import com.ridetrack.app.ui.moments.Thumb
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtDimens
import com.ridetrack.app.ui.theme.RtType
import com.ridetrack.telemetry.model.RideEventType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

data class SearchUi(
    val loading: Boolean = true,
    val query: String = "",
    val filters: Filters = Filters(),
    /** Everything found, before the kind chip (for its counts). */
    val all: List<SearchResult> = emptyList(),
    val bikes: List<Pair<String, String>> = emptyList(),
    val months: List<YearMonth> = emptyList(),
    val recent: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    /** Clips whose words aren't written down / that Gemini hasn't looked at: they can't be found by those. */
    val unread: Int = 0,
    val unseen: Int = 0,
    val looking: String? = null,
    /** Ask Gemini: working, its answer (moments it found), or why it couldn't. */
    val asking: Boolean = false,
    val asked: List<SearchResult>? = null,
    val askProblem: String? = null,
    val toast: String? = null,
) {
    val shown: List<SearchResult> get() = all.filter { filters.found == null || it.found == filters.found }
}

/**
 * One search for the whole app: rides, moments, what was said and Reels, by words and filters
 * ("lean 30", "over 80", "October", "night"), on the phone. Ask Gemini is there when it isn't enough.
 */
class SearchViewModel(private val c: AppContainer, scope: Found?) : ViewModel() {
    private val _state = MutableStateFlow(SearchUi(filters = Filters(found = scope)))
    val state: StateFlow<SearchUi> = _state.asStateFlow()
    private val prefs = c.appContext.getSharedPreferences("search", Context.MODE_PRIVATE)
    private var rides: List<RideDoc> = emptyList()
    private var moments: List<MomentDoc> = emptyList()
    private var reels: List<ReelDoc> = emptyList()
    private var clips: Map<String, Moment> = emptyMap()
    private var lines: Map<String, List<CaptionLine>> = emptyMap()
    private var job: Job? = null

    init { reload() }

    private fun reload() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val zone = ZoneId.systemDefault()
                val bikes = c.bikes.observeBikes().first().associateBy { it.id }
                val all = c.rides.observeCompleted().first()
                rides = all.map { r ->
                    RideDoc(
                        r.id, r.name, r.startTimeMillis, r.stats.distanceM, r.bikeId, bikes[r.bikeId]?.displayName,
                        com.ridetrack.app.journal.RideNotes.load(c.appContext, r.id)?.notes?.map { it.text }.orEmpty(),
                    )
                }
                val names = all.associate { it.id to it.name }
                val bikeOf = all.associate { it.id to it.bikeId }
                val ms = c.moments.all().filter { it.rideId in names && it.file.isFile }
                clips = ms.filter { it.kind == MomentKind.CLIP }.associateBy { it.id }
                thumbs = ms.associate { it.id to (it.thumb ?: it.file.takeIf { f -> it.kind == MomentKind.PHOTO && f.isFile }) }
                lines = clips.values.associate { m ->
                    m.id to (StudioText.load(m.file) ?: m.transcript?.takeIf { it.isNotBlank() }?.let { listOf(CaptionLine(0, m.durationMillis ?: 0, it)) }.orEmpty())
                }
                moments = ms.map { m ->
                    val seen = (if (m.kind == MomentKind.CLIP) ClipSeen.load(m.file).orEmpty() else emptyList()) +
                        (if (m.kind == MomentKind.CLIP && ClipDownshifts.load(m.file)?.isNotEmpty() == true) listOf("downshift", "downshifting") else emptyList())
                    val lean = m.keywords.orEmpty().filter { !it.removed && it.unit == "°" }.mapNotNull { it.value }.maxOrNull()
                        ?: m.peakValue?.takeIf { RideEventType.SIGNIFICANT_LEAN in m.types }?.let { abs(it) }
                    MomentDoc(
                        m.id, m.rideId, names[m.rideId] ?: "A ride", m.kind == MomentKind.CLIP, m.types, m.timeMillis, m.videoStartMillis,
                        lines[m.id].orEmpty(), seen, m.keywords.orEmpty(), (m.topSpeedMps ?: m.speedMps)?.let { it * 3.6 }, lean, bikeOf[m.rideId],
                    )
                }
                reels = c.reels.reels.value.filter { it.deletedAt == null }.map { p ->
                    ReelDoc(p.id, p.rideId, p.title, p.postCaption, p.hookLine, p.series, p.source.label, p.posted, p.createdAt, p.rideId?.let { bikeOf[it] })
                }
                val months = rides.map { YearMonth.from(Instant.ofEpochMilli(it.startMillis).atZone(zone)) }.distinct().sortedDescending()
                _state.update { s ->
                    s.copy(
                        loading = false,
                        bikes = rides.mapNotNull { r -> r.bikeId?.let { it to (r.bikeName ?: "Bike") } }.distinct(),
                        months = months,
                        recent = recent(),
                        suggestions = suggestions(),
                        unread = clips.values.count { lines[it.id].isNullOrEmpty() && it.transcript == null },
                        unseen = clips.values.count { ClipSeen.load(it.file) == null },
                    )
                }
            }
            run()
        }
    }

    /** From the rider's own data: the places they ride most, then the kinds of moment they have. */
    private fun suggestions(): List<String> {
        val places = rides.flatMap { r -> r.name.split("→", "->", " to ").map { it.trim() } }.filter { it.length in 3..24 && !it.startsWith("Around") }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
        val kinds = buildList {
            if (moments.any { RideEventType.HARD_BRAKE in it.types }) add("Hard braking")
            if (moments.any { it.seen.contains("downshift") }) add("Downshifts")
            if (moments.any { (it.leanDeg ?: 0.0) >= 30 }) add("Lean 30")
            if (moments.any { (it.topKmh ?: 0.0) >= 80 }) add("Over 80")
            add("Night rides")
            add("Last week")
        }
        return places + kinds
    }

    private fun recent(): List<String> = prefs.getString(RECENT, "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun query(q: String) {
        _state.update { it.copy(query = q, asked = null, askProblem = null) }
        job?.cancel()
        job = viewModelScope.launch { delay(150); run() }
    }

    fun filters(f: Filters) {
        _state.update { it.copy(filters = f) }
        run()
    }

    /** Remembered once a result is opened, newest first. */
    fun remember(q: String) {
        val t = q.trim().takeIf { it.length >= 2 } ?: return
        val list = (listOf(t) + recent().filter { !it.equals(t, ignoreCase = true) }).take(8)
        prefs.edit { putString(RECENT, list.joinToString("\n")) }
        _state.update { it.copy(recent = list) }
    }

    fun clearRecent() {
        prefs.edit { remove(RECENT) }
        _state.update { it.copy(recent = emptyList()) }
    }

    private fun run() {
        val s = _state.value
        // The kind chip only picks which results show; the counts are over all of them.
        val found = SearchEngine.run(SearchEngine.parse(s.query, System.currentTimeMillis()), s.filters.copy(found = null), rides, moments, reels)
        _state.update { it.copy(all = found) }
    }

    fun thumb(r: SearchResult): File? = when (r.found) {
        Found.RIDE -> null
        Found.REEL -> c.reels.cover(r.id).takeIf { it.isFile }
        else -> thumbs[r.id]?.takeIf { it.isFile }
    }

    private var thumbs: Map<String, File?> = emptyMap()

    /** Gemini looks at the clips it hasn't seen (a few per request, while the free allowance lasts). */
    fun look() {
        if (_state.value.looking != null) return
        viewModelScope.launch {
            val n = ClipSeen.look(c, clips.values.sortedByDescending { it.timeMillis }) { done, of -> _state.update { it.copy(looking = "Gemini is looking · $done of $of") } }
            _state.update { it.copy(looking = null, toast = if (n == 0) "Gemini couldn't look now (its free limit, or no connection)" else "Looked at $n clips") }
            reload()
        }
    }

    /** Keeps just that sentence (a little either side) in Saved clips. */
    fun keep(r: SearchResult) {
        val m = clips[r.id] ?: return
        val line = lines[m.id].orEmpty().firstOrNull { it.startMs == r.offsetMs } ?: return
        viewModelScope.launch {
            val start = (line.startMs - 300).coerceAtLeast(0)
            val end = (line.endMs + 400).coerceAtMost(m.durationMillis ?: (line.endMs + 400))
            val ok = runCatching {
                c.savedClips.save(android.net.Uri.fromFile(m.file), start, end, lines[m.id].orEmpty(), from = r.why.substringBefore(" · "), rideId = m.rideId, atMillis = m.videoStartMillis, camera = m.camera, topKmh = m.topSpeedMps?.let { (it * 3.6).toInt() })
            }.onFailure { c.errors.record("Search", "Couldn't keep the clip", it) }.isSuccess
            _state.update { it.copy(toast = if (ok) "Kept · Library › Saved clips" else "Couldn't keep it") }
        }
    }

    /** Not what they wanted: Gemini reads the ask into a search, and the phone finds the clips. */
    fun askGemini() {
        val q = _state.value.query.trim().takeIf { it.isNotEmpty() } ?: return
        if (!c.transcripts.available || !c.aiConsent.isGiven) {
            _state.update { it.copy(askProblem = "Gemini isn't on for this phone (Settings › AI).") }
            return
        }
        _state.update { it.copy(asking = true, askProblem = null) }
        viewModelScope.launch {
            val askClips = withContext(Dispatchers.IO) {
                val names = rides.associate { it.id to it.name }
                clips.values.map { m ->
                    val dur = m.durationMillis ?: 0
                    AskClip(m.id, m.rideId, names[m.rideId].orEmpty(), m.videoStartMillis, dur, (m.timeMillis - m.videoStartMillis).takeIf { it in 0..dur }, m.types, lines[m.id].orEmpty(), ClipSeen.load(m.file), ClipDownshifts.load(m.file), m.thumb?.takeIf { it.isFile })
                }
            }
            val answer = runCatching {
                StudioGemini(preferred = { c.transcripts.model }, onWorking = { c.transcripts.model = it }).askFilter(AskPrompt.prompt(q, AskSearch.menu(askClips), LocalDate.now()))
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; c.errors.record("Search", "Gemini couldn't read the search", it) }.getOrNull()
            val plan = answer?.let(AskPrompt::parse)
            if (plan == null) {
                _state.update { it.copy(asking = false, askProblem = "Gemini couldn't answer now. Try again in a bit, or say it another way.") }
                return@launch
            }
            val hits = AskSearch.find(plan.filter, askClips)
            val results = hits.map { h ->
                SearchResult(Found.MOMENT, h.momentId, h.rideId, h.rideName, "Gemini: " + h.why, h.atMillis, offsetMs = h.inMs)
            }
            _state.update { it.copy(asking = false, asked = results) }
        }
    }

    fun toastShown() = _state.update { it.copy(toast = null) }

    private companion object { const val RECENT = "recent" }
}

/**
 * Search: one screen for rides, moments, what was said and Reels. Opened from Rides, the Library
 * and Studio, with that kind picked first ([scope]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    scope: Found?,
    onBack: () -> Unit,
    onOpenRide: (String) -> Unit,
    onOpenMoment: (rideId: String, momentId: String, atMs: Long?) -> Unit,
    onOpenReel: (reelId: String, rideId: String?) -> Unit,
) {
    val c = appContainer()
    val vm = appViewModel(key = "search-${scope?.name}") { SearchViewModel(it, scope) }
    val s by vm.state.collectAsStateWithLifecycle()
    BackHandler(onBack = onBack)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(s.toast) { if (s.toast != null) { delay(2_500); vm.toastShown() } }
    fun open(r: SearchResult) {
        vm.remember(s.query)
        when (r.found) {
            Found.RIDE -> onOpenRide(r.id)
            Found.REEL -> onOpenReel(r.id, r.rideId)
            Found.MOMENT, Found.SAID -> r.rideId?.let { onOpenMoment(it, r.id, r.offsetMs) }
        }
    }
    Column(Modifier.fillMaxSize().background(RtColors.Background).statusBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RtColors.TextPrimary,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onBack).padding(10.dp),
            )
            OutlinedTextField(
                value = s.query, onValueChange = vm::query, singleLine = true,
                placeholder = { Text("Rides, places, what you said, Reels…", color = RtColors.TextTertiary, maxLines = 1) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = RtColors.TextSecondary) },
                trailingIcon = if (s.query.isNotEmpty()) ({ Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button) { vm.query("") }) }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.remember(s.query) }),
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = RtColors.Primary, unfocusedBorderColor = RtColors.Outline, cursorColor = RtColors.Primary),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        // Chips: what kind (with counts), then bike, month and distance.
        val counts = SearchEngine.counts(s.all)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = RtDimens.screenPadding), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("All" + if (s.all.isNotEmpty()) " · ${s.all.size}" else "", s.filters.found == null) { vm.filters(s.filters.copy(found = null)) }
            Found.entries.forEach { k ->
                Chip(k.label + (counts[k]?.let { " · $it" } ?: ""), s.filters.found == k) { vm.filters(s.filters.copy(found = if (s.filters.found == k) null else k)) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = RtDimens.screenPadding, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (s.bikes.size > 1) Pick("Bike", s.bikes.firstOrNull { it.first == s.filters.bikeId }?.second, s.bikes.map { it.second }) { i -> vm.filters(s.filters.copy(bikeId = i?.let { s.bikes[it].first })) }
            if (s.months.isNotEmpty()) Pick("Month", s.filters.month?.let(::monthName), s.months.map(::monthName)) { i -> vm.filters(s.filters.copy(month = i?.let { s.months[it] })) }
            Pick("Distance", s.filters.minKm?.let { "$it+ km" }, KM.map { "$it+ km" }) { i -> vm.filters(s.filters.copy(minKm = i?.let { KM[it] })) }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = RtDimens.screenPadding, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val nothingYet = s.query.isBlank() && s.filters.copy(found = null) == Filters()
            if (s.loading) {
                item { Text("Reading your rides…", style = RtType.caption, color = RtColors.TextSecondary) }
            } else if (nothingYet) {
                if (s.recent.isNotEmpty()) item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("RECENT", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
                        Text("Clear", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button, onClick = vm::clearRecent).padding(6.dp))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { s.recent.forEach { t -> Suggestion(t) { vm.query(t) } } }
                }
                item {
                    Text("TRY", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { s.suggestions.forEach { t -> Suggestion(t) { vm.query(t) } } }
                    Text(
                        "Search by place, what you said (Hinglish too), what was seen, “lean 30”, “over 80”, “50 km”, a month or a day, “night”.",
                        style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 12.dp),
                    )
                }
            } else {
                val shown = s.shown
                if (shown.isEmpty()) item { Text("Nothing found.", style = RtType.body, color = RtColors.TextSecondary, modifier = Modifier.padding(vertical = 8.dp)) }
                items(shown, key = { "${it.found}-${it.id}-${it.offsetMs}" }) { r -> ResultRow(r, s.query, vm.thumb(r), onOpen = { open(r) }, onKeep = if (r.found == Found.SAID) ({ vm.keep(r) }) else null) }
                // Not what they wanted: Gemini, on request.
                if (s.query.isNotBlank()) item {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.asked?.let { asked ->
                            Text("GEMINI FOUND · ${asked.size}", style = RtType.label, color = RtColors.TextTertiary)
                            if (asked.isEmpty()) Text("Nothing either. Try other words.", style = RtType.caption, color = RtColors.TextSecondary)
                            asked.forEach { r -> ResultRow(r, "", vm.thumb(r), onOpen = { open(r) }, onKeep = null) }
                        }
                        if (s.asked == null) {
                            Row(
                                Modifier.clip(RoundedCornerShape(50)).border(1.dp, RtColors.Outline, RoundedCornerShape(50))
                                    .clickable(enabled = !s.asking, role = Role.Button, onClick = vm::askGemini).padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(16.dp))
                                Text(if (s.asking) "  Asking Gemini…" else "  Not what you wanted? Ask Gemini", style = RtType.button, color = RtColors.TextPrimary)
                            }
                        }
                        s.askProblem?.let { Text(it, style = RtType.caption, color = RtColors.Warning) }
                    }
                }
            }
            // What can't be found yet, and the fix.
            if (!s.loading && (s.unread > 0 || s.unseen > 0)) item {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (s.unread > 0) Text("${s.unread} clips aren't written down yet, so what you said in them can't be found.", style = RtType.caption, color = RtColors.TextTertiary)
                    if (s.unseen > 0 && c.transcripts.available) {
                        Text(
                            s.looking ?: "${s.unseen} clips haven't been looked at, so what's in them can't be found. Look now ›",
                            style = RtType.caption, color = RtColors.Primary,
                            modifier = Modifier.clickable(enabled = s.looking == null, role = Role.Button, onClick = vm::look),
                        )
                    }
                }
            }
        }
        s.toast?.let {
            Text(it, style = RtType.body, color = RtColors.OnInverse, modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).clip(RoundedCornerShape(12.dp)).background(RtColors.Inverse).padding(14.dp))
        }
    }
}

private val KM = listOf(10, 25, 50, 100)

private fun monthName(m: YearMonth): String =
    m.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + if (m.year != YearMonth.now().year) " ${m.year}" else ""

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = on, onClick = onClick, label = { Text(label, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RtColors.PrimaryContainer, selectedLabelColor = RtColors.Primary, labelColor = RtColors.TextSecondary),
    )
}

/** A chip that opens a list: "Bike ▾", or the one picked (tap it again to choose another, or Any). */
@Composable
private fun Pick(name: String, picked: String?, options: List<String>, onPick: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(picked ?: "$name ▾", picked != null) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Any ${name.lowercase()}") }, onClick = { open = false; onPick(null) })
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) }) }
        }
    }
}

@Composable
private fun Suggestion(text: String, onClick: () -> Unit) {
    Text(
        text, style = RtType.body, color = RtColors.TextPrimary,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(RtColors.Surface).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** A result: its picture, what it is, its title and why it matched (the words lit), tap to open. */
@Composable
private fun ResultRow(r: SearchResult, query: String, thumb: File?, onOpen: () -> Unit, onKeep: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(14.dp)).background(RtColors.Surface)
            .clickable(role = Role.Button, onClick = onOpen).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 40.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)).background(RtColors.SurfaceRaised), contentAlignment = Alignment.Center) {
            if (thumb != null) Thumb(thumb, Modifier.fillMaxSize()) else Text(r.found.label.take(1), style = RtType.bodyStrong, color = RtColors.TextTertiary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(r.found.label.uppercase(), style = RtType.label, color = RtColors.TextTertiary)
            Text(lit(r.title, query, RtColors.Primary), style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(lit(r.why, query, RtColors.Primary), style = RtType.caption, color = RtColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        onKeep?.let { Text("Keep", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = it).padding(10.dp)) }
    }
}

/** [text] with each word of [query] lit in the brand colour. */
private fun lit(text: String, query: String, ink: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    query.trim().split(Regex("\\s+")).filter { it.length >= 2 }.forEach { w ->
        Regex(Regex.escape(w), RegexOption.IGNORE_CASE).findAll(text).forEach { m ->
            addStyle(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
        }
    }
}
