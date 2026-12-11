package com.ridetrack.app.studio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.AppContainer
import com.ridetrack.app.moments.Moment
import com.ridetrack.app.moments.MomentKind
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.appViewModel
import com.ridetrack.app.ui.components.GeoPoint
import com.ridetrack.app.ui.components.RouteThumbnail
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.moments.Thumb
import com.ridetrack.app.ui.moments.momentTitle
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtDimens
import com.ridetrack.app.ui.theme.RtType
import com.ridetrack.telemetry.model.RideEventType
import com.ridetrack.telemetry.model.RideStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot

/** One clip of a ride, as Make more shows it: when, where, what, and what was said. */
data class RideMoment(
    val id: String,
    val atMillis: Long,
    /** When its video starts (wall clock), and how long it is. */
    val videoStartMillis: Long,
    val durationMs: Long,
    val label: String,
    val lines: List<CaptionLine>,
    val speedMps: Double?,
    val types: Set<RideEventType>,
    val latitude: Double?,
    val longitude: Double?,
    val thumb: File? = null,
    val file: File? = null,
) {
    val voice: Boolean get() = lines.isNotEmpty() || RideEventType.VOICE in types
    /** What was said, as one line ("" when nothing). */
    val said: String get() = lines.joinToString(" ") { it.text.trim() }.trim()
}

enum class MomentFilter(val label: String) { ALL("All"), VOICE("Your voice"), FAST("Fast"), STOPS("Stops") }

/** Make more's rules: which moments a filter shows, the quotes, and the part of each clip a Reel uses. Pure, unit-tested. */
object MakeMoreRules {
    /** Below this (m/s, about 7 km/h) the bike is stopped. */
    private const val STOPPED_MPS = 2.0

    fun fast(m: RideMoment, top: Double): Boolean =
        RideEventType.STRONG_ACCELERATION in m.types || ((m.speedMps ?: 0.0) >= 8.0 && (m.speedMps ?: 0.0) >= top * 0.75)

    fun stop(m: RideMoment): Boolean = m.speedMps != null && m.speedMps < STOPPED_MPS

    fun shows(m: RideMoment, f: MomentFilter, top: Double): Boolean = when (f) {
        MomentFilter.ALL -> true
        MomentFilter.VOICE -> m.voice && m.said.isNotEmpty()
        MomentFilter.FAST -> fast(m, top)
        MomentFilter.STOPS -> stop(m)
    }

    /** A moment's words as a quote: the first sentence, at most [max] characters; null when nothing was said. */
    fun quote(m: RideMoment, max: Int = 80): String? {
        val t = m.said.takeIf { it.isNotEmpty() } ?: return null
        val first = t.split(Regex("(?<=[.!?])\\s+")).first()
        val cut = if (first.length <= max) first else first.take(max).substringBeforeLast(' ').trimEnd(',', ' ') + "…"
        return "“$cut”"
    }

    /**
     * The part of the clip a Reel uses (ms into it): what was said, with a little air either side
     * (at most 12 s); else 6 s around the moment itself.
     */
    fun window(m: RideMoment): Pair<Long, Long> {
        val d = m.durationMs.coerceAtLeast(1)
        if (m.lines.isNotEmpty()) {
            val a = (m.lines.minOf { it.startMs } - 300).coerceIn(0, d)
            val b = (m.lines.maxOf { it.endMs } + 350).coerceIn(a, d)
            return a to minOf(b, a + 12_000).coerceAtLeast(minOf(d, a + 1_500))
        }
        val at = (m.atMillis - m.videoStartMillis).coerceIn(0, d)
        val a = (at - 3_000).coerceIn(0, (d - 6_000).coerceAtLeast(0))
        return a to minOf(d, a + 6_000)
    }

    /** Each picked moment's part, in the order they happened; [maxMs] shortens them alike to fit. */
    /** A line of what was said, as it's picked: its clip and where it starts. */
    fun lineKey(m: RideMoment, l: CaptionLine): String = "${m.id}|${l.startMs}"

    /** The picked lines alone, in the order they were said, each with a little air (for Send to Studio). */
    fun lineParts(list: List<RideMoment>, keys: Collection<String>): List<Triple<RideMoment, Long, Long>> =
        list.sortedBy { it.videoStartMillis }.flatMap { m ->
            m.lines.filter { lineKey(m, it) in keys }.sortedBy { it.startMs }
                .map { l -> Triple(m, (l.startMs - 150).coerceAtLeast(0), (l.endMs + 250).coerceAtMost(m.durationMs.coerceAtLeast(l.endMs))) }
        }

    /** What Studio is asked when Keppo's ideas are added: the lines, in order, and room for the rest. */
    fun linesAsk(list: List<RideMoment>, keys: Collection<String>): String =
        "Build a piece around these lines of mine, kept in this order and word for word: " +
            lineParts(list, keys).joinToString(" / ") { (m, a, b) -> "\u201c" + m.lines.filter { it.startMs >= a && it.endMs <= b }.joinToString(" ") { it.text.trim() } + "\u201d" } +
            ". Add what fits around them: riding shots, reactions, a strong opening."

    fun parts(picked: List<RideMoment>, maxMs: Long? = null): List<Triple<RideMoment, Long, Long>> {
        val ws = picked.sortedBy { it.atMillis }.map { m -> window(m).let { (a, b) -> Triple(m, a, b) } }
        val total = ws.sumOf { it.third - it.second }
        if (maxMs == null || total <= maxMs || ws.isEmpty()) return ws
        val each = maxMs / ws.size
        return ws.map { (m, a, b) -> Triple(m, a, minOf(b, a + each.coerceAtLeast(1_500))) }
    }
}

/** A ride's moments and route, read for Make more and the ride sheet. */
internal suspend fun loadRideMoments(c: AppContainer, rideId: String): List<RideMoment> = withContext(Dispatchers.IO) {
    c.moments.all().filter { it.rideId == rideId && it.kind == MomentKind.CLIP && it.file.isFile && (it.durationMillis ?: 0) >= 1_500 }
        .sortedBy { it.timeMillis }
        .map { m -> m.toRideMoment() }
}

private fun Moment.toRideMoment(): RideMoment {
    val dur = durationMillis ?: 0
    val lines = StudioText.load(file) ?: transcript?.takeIf { it.isNotBlank() }?.let { listOf(CaptionLine(0, minOf(dur, 4_000), it)) }.orEmpty()
    return RideMoment(
        id = id, atMillis = timeMillis, videoStartMillis = videoStartMillis, durationMs = dur, label = momentTitle(this), lines = lines,
        speedMps = speedMps, types = types, latitude = latitude, longitude = longitude, thumb = thumb?.takeIf { it.isFile }, file = file,
    )
}

/**
 * Makes a Reel from [parts] of [rideId]'s clips in the background, first in the ride's row (You
 * asked). [hook]: the line that opens it. Returns what went wrong, or null when it's being made.
 */
internal suspend fun makeFromMoments(c: AppContainer, rideId: String, rideName: String, title: String, parts: List<Triple<RideMoment, Long, Long>>, hook: String? = null): String? {
    if (parts.isEmpty()) return "Pick a moment first"
    if (!c.studioOpen()) return "This week's free Reel is made. Pro makes any Reel, any time."
    val engine = Compilations.hosted(c, rideId, parts.map { it.first.id }) ?: return "This ride's clips aren't on the phone any more"
    val hits = parts.map { (m, a, b) -> AskHit(m.id, rideId, rideName, a, b, m.videoStartMillis + a, m.label, m.thumb) }
    val script = AskSearch.script(title, hits).copy(
        why = "Picked on Make more: ${parts.size} moment${if (parts.size == 1) "" else "s"} of this ride",
        hookLine = hook?.trim('“', '”'),
        postCaption = "$title\n#motovlog #bikelife #motorcycle",
    )
    val pc = engine.pieces(listOf(script)).firstOrNull() ?: return "Those clips couldn't be put together"
    val st = StudioState(title = title, options = c.studio.options, musicUri = c.studio.music?.first?.let(android.net.Uri::parse), musicName = c.studio.music?.second)
    val job = engine.job(pc, st) ?: return "Those clips couldn't be put together"
    c.reelMaker.enqueue(listOf(job.copy(project = job.project.copy(asked = true))))
    return null
}

/** A ride's facts for the strip and the sheet. */
internal data class RideFacts(val stats: RideStats, val startMillis: Long, val endMillis: Long, val route: List<GeoPoint>)

internal suspend fun loadRideFacts(c: AppContainer, rideId: String): RideFacts? {
    val r = c.rides.get(rideId) ?: return null
    val route = runCatching { c.routes.route(rideId) }.getOrDefault(emptyList())
    return RideFacts(r.stats, r.startTimeMillis, r.endTimeMillis ?: r.startTimeMillis, route)
}

private fun RideFacts.grid(): List<Pair<String, String>> {
    val moving = stats.movingMillis.takeIf { it > 0 } ?: (endMillis - startMillis)
    val avg = if (moving > 0) stats.distanceM / (moving / 1000.0) else null
    return listOfNotNull(
        Format.distance(stats.distanceM) to "Distance",
        Format.duration(endMillis - startMillis) to "Time",
        Format.speedWithUnit(stats.maxSpeedMps) to "Top speed",
        Format.speedWithUnit(avg) to "Average",
        Format.duration(stats.stoppedMillis) to "Stopped",
        stats.maxLeftLeanDeg?.let { l -> maxOf(kotlin.math.abs(l), kotlin.math.abs(stats.maxRightLeanDeg ?: 0.0)) }?.let { "${it.toInt()}°" to "Most lean" },
    )
}

/**
 * The ride sheet: opens at half height over Studio (route, facts, Make more); pull it up for the
 * moments in order. Close, swipe down or Back: Studio, where it was.
 */
@Composable
internal fun RideSheet(ride: StudioRide?, onClose: () -> Unit, onOpenRide: (String) -> Unit, onMakeMore: (String) -> Unit) {
    val c = appContainer()
    var full by remember(ride?.id) { mutableStateOf(false) }
    if (ride != null) BackHandler { if (full) full = false else onClose() }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(ride != null, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close", onClick = onClose))
        }
        val r = ride ?: return@Box
        var facts by remember(r.id) { mutableStateOf<RideFacts?>(null) }
        var moments by remember(r.id) { mutableStateOf<List<RideMoment>>(emptyList()) }
        LaunchedEffect(r.id) {
            facts = loadRideFacts(c, r.id)
            moments = loadRideMoments(c, r.id)
        }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            val h = if (full) maxHeight * 0.92f else maxHeight * 0.58f
            Column(
                Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(RtColors.Surface).navigationBarsPadding(),
            ) {
                // The grabber and title: pull up for more, down for less (or to close).
                Column(
                    Modifier.fillMaxWidth().pointerInput(full) {
                        var pulled = 0f
                        detectVerticalDragGestures(
                            onDragStart = { pulled = 0f },
                            onDragEnd = { if (pulled < -50f) full = true else if (pulled > 50f) { if (full) full = false else onClose() } },
                        ) { _, dy -> pulled += dy }
                    }.padding(horizontal = 20.dp),
                ) {
                    Box(
                        Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp).size(width = 96.dp, height = 24.dp)
                            .clickable(role = Role.Button, onClickLabel = if (full) "Show less" else "Show more") { full = !full },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(width = 40.dp, height = 5.dp).clip(CircleShape).background(RtColors.Outline)) }
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                listOfNotNull(Format.rideDate(r.startMillis), "${Format.timeOfDay(r.startMillis)} – ${Format.timeOfDay(r.endMillis)}").joinToString(" · "),
                                style = RtType.caption, color = RtColors.TextSecondary,
                            )
                            Text(r.name, style = RtType.headline, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        RoundIcon(Icons.Outlined.Close, "Close", onClick = onClose)
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RouteWithMoments(facts?.route.orEmpty(), moments, Modifier.fillMaxWidth().height(130.dp))
                    facts?.let { f ->
                        f.grid().chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { (v, k) ->
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(RtColors.SurfaceRaised).padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(v, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1)
                                        Text(k, style = RtType.caption, color = RtColors.TextSecondary)
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Text(
                        listOf("${r.clips} moments", "${r.talking} with your voice", if (r.made == 1) "1 Reel made" else "${r.made} Reels made").joinToString(" · "),
                        style = RtType.body, color = RtColors.TextSecondary,
                    )
                    if (full) {
                        Text("WHAT HAPPENED", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 4.dp))
                        moments.forEach { m ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(Format.timeOfDay(m.atMillis), style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.width(72.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(m.label, style = RtType.body, color = RtColors.TextPrimary, maxLines = 1)
                                    MakeMoreRules.quote(m, 60)?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                                Text(Format.speedWithUnit(m.speedMps), style = RtType.caption, color = RtColors.TextTertiary)
                            }
                        }
                    } else {
                        Row(
                            Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50)).clickable(role = Role.Button) { full = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = null, tint = RtColors.TextSecondary, modifier = Modifier.size(16.dp))
                            Text(" Pull up for what happened, in order", style = RtType.caption, color = RtColors.TextSecondary)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Open full ride", primary = false, modifier = Modifier.weight(1f)) { onOpenRide(r.id) }
                    PillButton("Make more from this ride", primary = true, modifier = Modifier.weight(1.4f)) { onMakeMore(r.id) }
                }
            }
        }
    }
}

@Composable
private fun PillButton(label: String, primary: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(50))
            .then(if (primary) Modifier.background(if (enabled) RtColors.TextPrimary else RtColors.SurfaceRaised) else Modifier.border(1.dp, RtColors.Outline, RoundedCornerShape(50)))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = RtType.button, color = if (primary) (if (enabled) RtColors.Background else RtColors.TextTertiary) else RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The ride's route with a dot where each moment was (white: you were talking). [onTap]: the moment nearest the tap. */
@Composable
private fun RouteWithMoments(route: List<GeoPoint>, moments: List<RideMoment>, modifier: Modifier, picked: Set<String> = emptySet(), onTap: ((RideMoment) -> Unit)? = null) {
    val pins = moments.filter { it.latitude != null && it.longitude != null }
    val all = route + pins.map { GeoPoint(it.latitude!!, it.longitude!!) }
    val surface = RtColors.SurfaceRaised
    val primary = RtColors.Primary
    val white = RtColors.TextPrimary
    val grey = RtColors.TextTertiary
    var box by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }
    fun project(p: GeoPoint, w: Float, h: Float, pad: Float): Offset {
        val minLat = all.minOf { it.latitude }; val maxLat = all.maxOf { it.latitude }
        val minLon = all.minOf { it.longitude }; val maxLon = all.maxOf { it.longitude }
        val k = cos(Math.toRadians((minLat + maxLat) / 2))
        val sx = ((maxLon - minLon) * k).coerceAtLeast(1e-9)
        val sy = (maxLat - minLat).coerceAtLeast(1e-9)
        val s = minOf((w - pad * 2) / sx, (h - pad * 2) / sy)
        val ox = (w - sx * s) / 2
        val oy = (h - sy * s) / 2
        return Offset((ox + (p.longitude - minLon) * k * s).toFloat(), (h - oy - (p.latitude - minLat) * s).toFloat())
    }
    Canvas(
        modifier.clip(RoundedCornerShape(16.dp)).background(surface).then(
            if (onTap == null || pins.isEmpty()) Modifier else Modifier.pointerInput(pins, all) {
                detectTapGestures { o ->
                    val pad = 14.dp.toPx()
                    pins.minByOrNull { m -> project(GeoPoint(m.latitude!!, m.longitude!!), box.width, box.height, pad).let { hypot(it.x - o.x, it.y - o.y) } }
                        ?.takeIf { m -> project(GeoPoint(m.latitude!!, m.longitude!!), box.width, box.height, pad).let { hypot(it.x - o.x, it.y - o.y) } < 28.dp.toPx() }
                        ?.let(onTap)
                }
            },
        ),
    ) {
        if (box != size) box = size
        if (all.size < 2) return@Canvas
        val pad = 14.dp.toPx()
        if (route.size >= 2) {
            val path = Path()
            route.forEachIndexed { i, p -> val o = project(p, size.width, size.height, pad); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
            drawPath(path, primary.copy(alpha = 0.6f), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        pins.forEach { m ->
            val o = project(GeoPoint(m.latitude!!, m.longitude!!), size.width, size.height, pad)
            val on = m.id in picked
            drawCircle(surface, (if (on) 9 else 7).dp.toPx(), o)
            drawCircle(if (on) primary else if (m.voice) white else grey, (if (on) 7 else 5).dp.toPx(), o)
        }
    }
}

/**
 * Make more: everything a ride has to make Reels from. Its ideas (one tap each), its moments
 * (watch one, or pick several), what was said, and where it all happened. Whatever is made goes
 * back to Studio as the first tile in the ride's row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MakeMoreScreen(rideId: String, onBack: () -> Unit) {
    val c = appContainer()
    val vm = appViewModel { StudioHomeViewModel(it) }
    val rides by vm.rides.collectAsStateWithLifecycle()
    val hidden by vm.hidden.collectAsStateWithLifecycle()
    val reels by c.reels.reels.collectAsStateWithLifecycle()
    val maker by c.reelMaker.state.collectAsStateWithLifecycle()
    val ride = rides?.firstOrNull { it.id == rideId }
    val scope = rememberCoroutineScope()
    var moments by remember { mutableStateOf<List<RideMoment>?>(null) }
    var facts by remember { mutableStateOf<RideFacts?>(null) }
    LaunchedEffect(rideId) { facts = loadRideFacts(c, rideId); moments = loadRideMoments(c, rideId) }
    var allIdeas by rememberSaveable { mutableStateOf(false) }
    var allMoments by rememberSaveable { mutableStateOf(false) }
    var allQuotes by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(MomentFilter.ALL) }
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    var quoteOpen by remember { mutableStateOf<String?>(null) }
    // Picking lines of what was said (across the ride), to send to Studio as they are.
    var pickingLines by rememberSaveable { mutableStateOf(false) }
    var lines by rememberSaveable { mutableStateOf(listOf<String>()) }
    var playing by remember { mutableStateOf<RideMoment?>(null) }
    var asking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) { if (note != null) { kotlinx.coroutines.delay(3_500); note = null } }
    var busy by remember { mutableStateOf(false) }

    val name = ride?.name ?: facts?.let { "Ride" }.orEmpty()
    val list = moments.orEmpty()
    val top = list.maxOfOrNull { it.speedMps ?: 0.0 } ?: 0.0
    fun toggle(id: String) { picked = if (id in picked) picked - id else picked + id }
    fun done(err: String?) { busy = false; if (err != null) note = err else onBack() }
    fun make(title: String, ms: List<RideMoment>, hook: String? = null, maxMs: Long? = null) {
        if (busy) return
        busy = true
        scope.launch { done(runCatching { makeFromMoments(c, rideId, name, title, MakeMoreRules.parts(ms, maxMs), hook) }.getOrElse { "Couldn't start making it: ${it.message}" }) }
    }

    Box(Modifier.fillMaxSize().background(RtColors.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Column(Modifier.padding(horizontal = RtDimens.screenPadding)) {
                Row(
                    Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onBack).padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(20.dp))
                    Text(" Studio", style = RtType.button, color = RtColors.Primary)
                }
                Text("Make more", style = RtType.title, color = RtColors.TextPrimary)
                ride?.let { Text(rideLabel(it), style = RtType.body, color = RtColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = RtDimens.screenPadding, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // ---- Your own way: the ride's clips in the editor, from a blank edit.
                val navTo = com.ridetrack.app.ui.nav.LocalNavigate.current
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, RtColors.Outline, RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button) { navTo(com.ridetrack.app.ui.nav.Routes.ownWay(rideId)) }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Your own way", style = RtType.bodyStrong, color = RtColors.TextPrimary)
                        Text("This ride's clips in the editor, nothing chosen for you", style = RtType.caption, color = RtColors.TextSecondary)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(22.dp))
                }
                // ---- Ideas: Studio's, not made yet; one tap makes one.
                val inRow = remember(reels, maker) { RowTiles.build(rideId, reels, maker, emptySet()).map { it.title }.toSet() }
                val ideas = ride?.ideas.orEmpty().filter { "${rideId}|${it.title}" !in hidden && !it.made && it.title !in inRow }
                if (ideas.isNotEmpty()) {
                    Label("IDEAS · TAP ONE TO SEE IT · ＋ MAKES IT")
                    (if (allIdeas) ideas else ideas.take(3)).forEach { idea ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.Surface)
                                .clickable(role = Role.Button, onClickLabel = "Open it") { navTo(com.ridetrack.app.ui.nav.Routes.ideaChat(rideId, idea.title)) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Thumb(idea.thumb, Modifier.size(width = 36.dp, height = 52.dp).clip(RoundedCornerShape(8.dp)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(idea.title, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(listOf(idea.format, Format.clock(idea.lengthSec * 1000L)).joinToString(" · "), style = RtType.caption, color = RtColors.TextSecondary)
                            }
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Make it") { vm.makeIdea(rideId, idea.title, asked = false) { note = it }; onBack() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(36.dp).clip(CircleShape).background(RtColors.PrimaryContainer), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if (ideas.size > 3) Link(if (allIdeas) "Show fewer" else "Show all ${ideas.size} ideas") { allIdeas = !allIdeas }
                    if (c.proAi()) Link("Every story in this ride (Gemini)") { vm.everyStory(rideId) { note = it }; allIdeas = true }
                }

                // ---- Moments: watch one, or pick several.
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                    Label("MOMENTS · ${list.size}", Modifier.weight(1f))
                    Text("Tap to watch · ○ to pick", style = RtType.caption, color = RtColors.TextTertiary)
                }
                if (moments == null) {
                    Text("Reading the ride…", style = RtType.caption, color = RtColors.TextSecondary)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MomentFilter.entries.forEach { f ->
                            val n = list.count { MakeMoreRules.shows(it, f, top) }
                            if (f == MomentFilter.ALL || n > 0) {
                                FilterChip(
                                    selected = filter == f, onClick = { filter = f },
                                    label = { Text("${f.label} · $n") },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RtColors.PrimaryContainer, selectedLabelColor = RtColors.Primary, labelColor = RtColors.TextSecondary),
                                )
                            }
                        }
                    }
                    val shown = list.filter { MakeMoreRules.shows(it, filter, top) }
                    (if (allMoments) shown else shown.take(12)).chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { m -> MomentTile(m, m.id in picked, Modifier.weight(1f), onPlay = { playing = m }, onPick = { toggle(m.id) }) }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (shown.size > 12) Link(if (allMoments) "Show fewer" else "Show all ${shown.size}") { allMoments = !allMoments }
                }

                // ---- What you said: the lines, newest last; tap one for what to do with it.
                val quotes = list.filter { MakeMoreRules.quote(it) != null }
                if (quotes.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Label("WHAT YOU SAID", Modifier.weight(1f))
                        Link(if (pickingLines) "Done picking" else "Pick lines") { pickingLines = !pickingLines; if (!pickingLines) lines = emptyList() }
                    }
                    if (pickingLines) {
                        // Every line, in the order it was said: tap to pick; picked lines go to Studio as they are.
                        quotes.forEach { m ->
                            Text(Format.timeOfDay(m.atMillis) + " · " + m.label, style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 4.dp))
                            m.lines.forEach { l ->
                                val k = MakeMoreRules.lineKey(m, l)
                                val on = k in lines
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) RtColors.PrimaryContainer else RtColors.Surface)
                                        .clickable(role = Role.Checkbox, onClickLabel = if (on) "Unpick" else "Pick") { lines = if (on) lines - k else lines + k }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(if (on) "✓" else "○", style = RtType.bodyStrong, color = if (on) RtColors.Primary else RtColors.TextTertiary, modifier = Modifier.width(22.dp))
                                    Text(l.text.trim(), style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else (if (allQuotes) quotes else quotes.take(4)).forEach { m ->
                        val q = MakeMoreRules.quote(m) ?: return@forEach
                        val open = quoteOpen == m.id
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.Surface)) {
                            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { quoteOpen = if (open) null else m.id }.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Text(q, style = RtType.headline, color = RtColors.TextPrimary)
                                Text(Format.timeOfDay(m.atMillis) + " · " + m.label, style = RtType.caption, color = RtColors.TextSecondary)
                            }
                            if (open) {
                                FlowRow(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PillButton("Make a Reel around this", primary = true, enabled = !busy) { make(q.trim('“', '”'), listOf(m)) }
                                    PillButton("Use as the hook", primary = false, enabled = !busy) {
                                        // The line opens it; the rest of what's picked follows.
                                        make(q.trim('“', '”'), listOf(m) + list.filter { it.id in picked && it.id != m.id }, hook = q)
                                    }
                                    PillButton("Play", primary = false) { playing = m }
                                }
                            }
                        }
                    }
                    if (quotes.size > 4 && !pickingLines) Link(if (allQuotes) "Show fewer" else "Everything you said · ${quotes.size} clips") { allQuotes = !allQuotes }
                }

                // ---- Where they happened: tap a dot to watch it.
                if (list.any { it.latitude != null } || facts?.route.orEmpty().size >= 2) {
                    Label("WHERE THEY HAPPENED · TAP A DOT", Modifier.padding(top = 8.dp))
                    RouteWithMoments(facts?.route.orEmpty(), list, Modifier.fillMaxWidth().height(200.dp), picked.toSet()) { playing = it }
                }
                Spacer(Modifier.height(8.dp))
            }

            // ---- Bottom: the lines picked, what's picked, or ask about the ride.
            if (lines.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().background(RtColors.Background).navigationBarsPadding().padding(horizontal = RtDimens.screenPadding, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (lines.size == 1) "1 line picked" else "${lines.size} lines picked", style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
                        Text("Clear", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button) { lines = emptyList() }.padding(8.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton("Add Keppo's ideas", primary = false, enabled = !busy, modifier = Modifier.weight(1f)) {
                            val ask = MakeMoreRules.linesAsk(list, lines)
                            note = "Writing it…"
                            vm.ask(rideId, ask, say = { note = it }) { title -> vm.makeIdea(rideId, title, asked = true) { note = it }; onBack() }
                        }
                        PillButton("Send to Studio", primary = true, enabled = !busy, modifier = Modifier.weight(1.3f)) {
                            // My lines only, in the order I said them.
                            val parts = MakeMoreRules.lineParts(list, lines)
                            if (busy) return@PillButton
                            busy = true
                            scope.launch { done(runCatching { makeFromMoments(c, rideId, name, titleFor(parts.map { it.first }), parts, null) }.getOrElse { "Couldn't start making it: ${it.message}" }) }
                        }
                    }
                }
            } else if (picked.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().background(RtColors.Background).navigationBarsPadding().padding(horizontal = RtDimens.screenPadding, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (picked.size == 1) "1 moment picked" else "${picked.size} moments picked", style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
                        Text("Clear", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button) { picked = emptyList() }.padding(8.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton("Ask about these", primary = false, modifier = Modifier.weight(1f)) { asking = true }
                        PillButton("Make a Reel", primary = true, enabled = !busy, modifier = Modifier.weight(1.3f)) {
                            val ms = list.filter { it.id in picked }
                            make(titleFor(ms), ms)
                        }
                    }
                }
            } else {
                AskBar({ asking = true }, Modifier.navigationBarsPadding().padding(horizontal = RtDimens.screenPadding, vertical = 10.dp), label = "Ask about this ride")
            }
        }

        AnimatedVisibility(note != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 90.dp, start = 16.dp, end = 16.dp), enter = fadeIn(), exit = fadeOut()) {
            Text(note.orEmpty(), style = RtType.body, color = RtColors.OnInverse, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RtColors.Inverse).padding(horizontal = 14.dp, vertical = 12.dp))
        }

        // ---- Asking: about the picked moments (made from them), or the whole ride (Studio writes it).
        StudioSheet(asking, { asking = false }, title = if (picked.isEmpty()) "Ask about this ride" else if (picked.size == 1) "Ask about this moment" else "Ask about these ${picked.size} moments") {
            var text by remember { mutableStateOf("") }
            val ms = list.filter { it.id in picked }
            fun send(t: String, maxMs: Long? = null, voiceOnly: Boolean = false) {
                val ask = t.trim().ifEmpty { return }
                asking = false
                if (ms.isEmpty()) {
                    vm.ask(rideId, ask, say = { note = it }) { title -> vm.makeIdea(rideId, title, asked = true) { note = it }; onBack() }
                    note = "Writing it…"
                } else {
                    make(ask, if (voiceOnly) ms.filter { it.voice }.ifEmpty { ms } else ms, maxMs = maxMs)
                }
            }
            if (ms.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    ms.take(6).forEach { Thumb(it.thumb, Modifier.size(width = 40.dp, height = 56.dp).clip(RoundedCornerShape(8.dp))) }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                if (ms.isNotEmpty()) {
                    PillButton("Short, 15 s", primary = false) { send(titleFor(ms), maxMs = 15_000) }
                    PillButton("Only where I talk", primary = false) { send(titleFor(ms), voiceOnly = true) }
                    PillButton("In the order they happened", primary = false) { send(titleFor(ms)) }
                } else {
                    listOf("Only my voice", "The fast stretch", "Calm, with music", "The whole ride in 30 s").forEach { s -> PillButton(s, primary = false) { send(s) } }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    placeholder = { Text(if (ms.isEmpty()) "e.g. the bus bits, funny, 20 s" else "Its title, e.g. Bus vs me", color = RtColors.TextTertiary) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send(text) }),
                    modifier = Modifier.weight(1f),
                )
                RoundIcon(Icons.Outlined.Check, "Send", primary = true) { send(text) }
            }
        }

        // ---- Watching one moment.
        playing?.let { m ->
            androidx.compose.ui.window.Dialog(onDismissRequest = { playing = null }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(RtColors.Surface).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.label, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                            Text(listOf(Format.timeOfDay(m.atMillis), Format.speedWithUnit(m.speedMps)).joinToString(" · "), style = RtType.caption, color = RtColors.TextSecondary)
                        }
                        RoundIcon(Icons.Outlined.Close, "Close") { playing = null }
                    }
                    m.file?.let { Player(android.net.Uri.fromFile(it), Modifier.align(Alignment.CenterHorizontally), seek = MakeMoreRules.window(m).first to m.id.hashCode().toLong(), height = 380.dp) }
                    MakeMoreRules.quote(m)?.let { Text(it, style = RtType.headline, color = RtColors.TextPrimary) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(if (m.id in picked) "Picked ✓" else "Pick", primary = false, modifier = Modifier.weight(1f)) { toggle(m.id); playing = null }
                        PillButton("Make a Reel around this", primary = true, enabled = !busy, modifier = Modifier.weight(1.6f)) {
                            playing = null
                            make(MakeMoreRules.quote(m)?.trim('“', '”') ?: m.label, listOf(m))
                        }
                    }
                }
            }
        }
    }
}

/** A title for a Reel of [ms]: the first thing said, else the first moment's name. */
private fun titleFor(ms: List<RideMoment>): String =
    ms.sortedBy { it.atMillis }.firstNotNullOfOrNull { MakeMoreRules.quote(it, 40)?.trim('“', '”') } ?: ms.minByOrNull { it.atMillis }?.label ?: "This ride"

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) = Text(text, style = RtType.label, color = RtColors.TextTertiary, modifier = modifier)

@Composable
private fun Link(text: String, onClick: () -> Unit) =
    Text(text, style = RtType.button, color = RtColors.Primary, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp))

/** A moment in the grid: tap to watch; the circle picks it. */
@Composable
private fun MomentTile(m: RideMoment, on: Boolean, modifier: Modifier, onPlay: () -> Unit, onPick: () -> Unit) {
    Box(
        modifier.aspectRatio(9f / 14f).clip(RoundedCornerShape(14.dp)).background(RtColors.SurfaceRaised)
            .then(if (on) Modifier.border(3.dp, RtColors.Primary, RoundedCornerShape(14.dp)) else Modifier)
            .clickable(role = Role.Button, onClickLabel = "Watch", onClick = onPlay),
    ) {
        Thumb(m.thumb, Modifier.fillMaxSize(), maxEdge = 360)
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        if (m.voice && m.said.isNotEmpty()) {
            Text("Voice", style = RtType.caption, color = Color(0xFF0A0A0B), modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFF4F4F5)).padding(horizontal = 5.dp))
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(44.dp).clickable(role = Role.Checkbox, onClickLabel = if (on) "Unpick" else "Pick", onClick = onPick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(22.dp).clip(CircleShape).then(if (on) Modifier.background(RtColors.Primary) else Modifier.background(Color.Black.copy(alpha = 0.35f)).border(2.dp, Color.White, CircleShape)),
                contentAlignment = Alignment.Center,
            ) { if (on) Icon(Icons.Outlined.Check, contentDescription = null, tint = RtColors.OnPrimary, modifier = Modifier.size(14.dp)) }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(7.dp)) {
            Text(m.label, style = RtType.caption, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(Format.timeOfDay(m.atMillis), style = RtType.caption, color = Color.White.copy(alpha = 0.75f))
        }
    }
}
