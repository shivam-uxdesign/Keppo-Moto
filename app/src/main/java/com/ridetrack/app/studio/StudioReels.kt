package com.ridetrack.app.studio

import androidx.core.content.edit
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ride.RidePlaceNames
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.moments.Thumb
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtDimens
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---- The ride's row: what it holds ------------------------------------------------------------

/** Where a tile in a ride's row is: waiting to be made, being made, made, or failed. */
enum class TileState { QUEUED, MAKING, NEW, READY, POSTED, FAILED }

/** One tile in a ride's row: a Reel made from it, or one being made (or that failed). */
data class RowTile(
    val id: String,
    val title: String,
    val source: ReelSource,
    val state: TileState,
    val thumb: File? = null,
    val durationMs: Long = 0,
    /** Making: how far, 0–100. */
    val progress: Int? = null,
    /** Failed: the idea to make again, and why it failed. */
    val idea: String? = null,
    val why: String? = null,
    /** Asked across every ride: how many rides it's from. */
    val fromRides: Int = 0,
    /** A series episode: "Ep 3 · Monsoon Diaries"; null otherwise. */
    val episode: String? = null,
)

/** A Reel's episode label, "Ep 3 · Monsoon Diaries", when it's a series episode. Pure. */
internal fun episodeLabel(p: ReelProject): String? =
    p.seriesId?.let { "Ep ${p.episode}" + (p.series.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "") }

/**
 * A ride's row, newest first: what's being made and waiting (the rider's asks among them), what
 * failed (to try again), then its Reels. Pure, unit-tested.
 */
object RowTiles {
    fun build(rideId: String, reels: List<ReelProject>, maker: MakerState, seen: Set<String>, cover: (String) -> File? = { null }): List<RowTile> {
        val making = maker.pieces.filter { (_, p) -> p.rideId == rideId }.map { (id, p) ->
            val now = id == maker.currentId
            RowTile(id, p.title, if (p.asked) ReelSource.ASKED else ReelSource.STUDIO, if (now) TileState.MAKING else TileState.QUEUED, progress = if (now) maker.progress else null, episode = p.episode)
        }.sortedBy { if (it.state == TileState.MAKING) 0 else 1 }
        val failed = maker.failedPieces.filter { it.rideId == rideId && maker.pieces.values.none { p -> p.title == it.title && p.rideId == rideId } }.map {
            RowTile(it.id, it.title, if (it.asked) ReelSource.ASKED else ReelSource.STUDIO, TileState.FAILED, idea = it.idea ?: it.title, why = it.why)
        }
        val made = reels.filter { it.rideId == rideId && it.deletedAt == null }.sortedByDescending { it.createdAt }.map { p ->
            RowTile(
                p.id, p.title, p.source,
                when {
                    p.posted -> TileState.POSTED
                    p.id !in seen -> TileState.NEW
                    else -> TileState.READY
                },
                thumb = cover(p.id), durationMs = p.durationMs, fromRides = p.fromRides, episode = episodeLabel(p),
            )
        }
        return making + failed + made
    }
}

/** Reels the rider has watched (opened), so the rest show as new. Kept on the phone. */
class ReelsSeen(context: Context) {
    private val prefs = context.getSharedPreferences("reels-seen", Context.MODE_PRIVATE)
    private val _seen = MutableStateFlow(prefs.getStringSet(KEY, emptySet()).orEmpty())
    val seen: StateFlow<Set<String>> = _seen.asStateFlow()

    fun mark(id: String) {
        if (id in _seen.value) return
        _seen.value = _seen.value + id
        prefs.edit { putStringSet(KEY, _seen.value) }
    }

    private companion object {
        const val KEY = "ids"
    }
}

/** A line in a ride's chat: the rider's ask, or Studio's answer (with the Reel it's making). */
data class ChatLine(val fromRider: Boolean, val text: String, val reel: String? = null)

// ---- The Reels view ---------------------------------------------------------------------------

/** Reels | Plan, at the top of Studio. */
@Composable
internal fun ReelsPlanSwitch(plan: Boolean, onPick: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(RtColors.Surface).padding(4.dp).semantics { contentDescription = "Reels or Plan" },
    ) {
        listOf(false to "Reels", true to "Plan").forEach { (p, label) ->
            val on = plan == p
            Text(
                label,
                style = RtType.button,
                color = if (on) RtColors.Primary else RtColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) RtColors.PrimaryContainer else Color.Transparent)
                    .clickable(role = Role.Tab) { onPick(p) }.padding(vertical = 10.dp),
            )
        }
    }
}

/** The ride's name for Studio: "Today · Uttam Nagar → Bhagwati Garden". */
internal fun rideLabel(r: StudioRide, now: LocalDate = LocalDate.now()): String = rideLabel(r.name, r.startMillis, now)

internal fun rideLabel(name: String, startMillis: Long, now: LocalDate = LocalDate.now()): String {
    val day = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    val d = when (day) {
        now -> "Today"
        now.minusDays(1) -> "Yesterday"
        else -> DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()).format(day)
    }
    return "$d · ${RidePlaceNames.listTitle(name, startMillis)}"
}

/**
 * One ride in Studio: its row of Reels (made, being made, failed), its ideas still to make (one tap
 * makes one), and, right after the ride, what Studio is doing with it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RideReels(
    ride: StudioRide,
    tiles: List<RowTile>,
    ideas: List<IdeaCard>,
    working: String?,
    onSwitch: () -> Unit,
    onOpen: (RowTile) -> Unit,
    onRetry: (RowTile) -> Unit,
    onFindIdeas: () -> Unit,
    modifier: Modifier = Modifier,
    /** The ride strip: opens the ride sheet. */
    onFacts: () -> Unit = {},
    /** Make more from this ride (its ideas, moments, what was said). */
    onMakeMore: () -> Unit = {},
    /** The ride's route, small, for the strip. */
    route: @Composable (Modifier) -> Unit = {},
    /** The writing-down job right now (it runs in the background after a ride). */
    writing: com.ridetrack.app.transcribe.TranscribeRun = com.ridetrack.app.transcribe.TranscribeRun.IDLE,
    /** The writing-down job's last problem, its retry time and the clips given up on. */
    writingStatus: com.ridetrack.app.transcribe.TranscriptStatus = com.ridetrack.app.transcribe.TranscriptStatus(),
    onTryAgain: () -> Unit = {},
    onWithoutThem: () -> Unit = {},
    onWhatsWrong: () -> Unit = {},
    /** Makes the ride's top 3 from its ideas (shown when it has ideas and no Reels). */
    onMakeTop: () -> Unit = {},
    /** The other rides, as rows under this one (tap: show that ride). */
    others: List<OtherRide> = emptyList(),
    onOther: (String) -> Unit = {},
) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = RtDimens.screenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(RtColors.Surface).border(1.dp, RtColors.Outline, RoundedCornerShape(50))
                .clickable(role = Role.Button, onClickLabel = "Switch ride", onClick = onSwitch).padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(rideLabel(ride), style = RtType.body, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = RtColors.TextSecondary, modifier = Modifier.size(18.dp))
        }
        // The ride strip: its route and numbers; the sheet opens with the rest.
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(RtColors.Surface)
                .clickable(role = Role.Button, onClickLabel = "Ride details", onClick = onFacts).padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(width = 56.dp, height = 40.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised)) { route(Modifier.fillMaxSize().padding(4.dp)) }
            Spacer(Modifier.width(12.dp))
            Text(
                listOfNotNull(Format.distance(ride.distanceM), Format.duration(ride.endMillis - ride.startMillis), ride.topSpeedMps?.let { "${Format.speedWithUnit(it)} top" }).joinToString("  ·  "),
                style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = null, tint = RtColors.TextSecondary, modifier = Modifier.size(18.dp))
        }

        val made = tiles.count { it.state in setOf(TileState.NEW, TileState.READY, TileState.POSTED) }
        val busy = tiles.count { it.state == TileState.MAKING || it.state == TileState.QUEUED }
        // Right after the ride: nothing made yet, and Studio is still on it.
        val reading = made == 0 && (busy > 0 || working != null || ride.waiting != null || ride.suggesting || (ride.ideas.isEmpty() && ride.unread > 0))
        if (reading) ReadingRide(ride, working, busy, writing, writingStatus, onTryAgain, onWithoutThem, onWhatsWrong)

        if (tiles.isNotEmpty()) {
            val new = tiles.count { it.state == TileState.NEW }
            Row(verticalAlignment = Alignment.Bottom) {
                Text("THIS RIDE'S REELS · ${tiles.size}", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
                Text(listOfNotNull(new.takeIf { it > 0 }?.let { "$it new" }, busy.takeIf { it > 0 }?.let { "$it making" }).joinToString(" · "), style = RtType.caption, color = RtColors.Primary)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tiles.forEach { t -> ReelTile(t, ride.thumbs.firstOrNull(), onOpen = { onOpen(t) }, onRetry = { onRetry(t) }) }
            }
        } else if (!reading) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(1.dp, RtColors.Outline, RoundedCornerShape(20.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val n = ride.ideas.size
                Text(
                    when {
                        n > 0 -> "$n idea${if (n == 1) "" else "s"} ready, no Reels yet"
                        ride.talking == 0 -> "No talking on this ride"
                        else -> "No Reels from this ride yet"
                    },
                    style = RtType.bodyStrong, color = RtColors.TextPrimary,
                )
                Text(
                    when {
                        n > 2 -> "Studio makes the top 3: a long reel, the best moment and your story. Or pick your own in Make more."
                        n > 0 -> "Studio makes ${if (n == 1) "it" else "both"} for you, or open Make more to change ${if (n == 1) "it" else "them"} first."
                        else -> "${ride.clips} clips. Studio reads them and suggests what to make, or ask for something below."
                    },
                    style = RtType.caption, color = RtColors.TextSecondary,
                )
                if (n > 0) {
                    Text(
                        if (n > 2) "Make the top 3" else if (n == 1) "Make it" else "Make both", style = RtType.button, color = RtColors.OnPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(RtColors.Primary).clickable(role = Role.Button, onClick = onMakeTop).padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
                if (n == 0) {
                    Text(
                        "Find ideas", style = RtType.button, color = RtColors.OnPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(RtColors.Primary).clickable(role = Role.Button, onClick = onFindIdeas).padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
        }

        // The way in to everything else the ride has: its ideas, moments, what was said.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(RtColors.Surface).border(1.dp, RtColors.Outline, RoundedCornerShape(20.dp))
                .clickable(role = Role.Button, onClick = onMakeMore).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (ride.thumbs.isNotEmpty()) {
                Box {
                    ride.thumbs.take(3).forEachIndexed { i, f ->
                        Thumb(f, Modifier.padding(start = (i * 14).dp).size(width = 34.dp, height = 48.dp).clip(RoundedCornerShape(8.dp)).border(2.dp, RtColors.Surface, RoundedCornerShape(8.dp)))
                    }
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("Make more from this ride", style = RtType.bodyStrong, color = RtColors.TextPrimary)
                Text(
                    listOfNotNull(
                        ideas.size.takeIf { it > 0 }?.let { if (it == 1) "1 idea" else "$it ideas" },
                        "${ride.clips} moments",
                        ride.talking.takeIf { it > 0 }?.let { "$it with your voice" },
                    ).joinToString(" · "),
                    style = RtType.caption, color = RtColors.TextSecondary,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(22.dp))
        }
        // The other rides, one row each: what's waiting in them.
        if (others.isNotEmpty()) {
            Text("OTHER RIDES", style = RtType.label, color = RtColors.TextTertiary, modifier = Modifier.padding(top = 8.dp))
            others.forEach { o ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClickLabel = "Show this ride") { onOther(o.id) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Thumb(o.thumb, Modifier.size(width = 34.dp, height = 48.dp).clip(RoundedCornerShape(8.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(o.label, style = RtType.body, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(o.ideas.takeIf { it > 0 }?.let { if (it == 1) "1 idea" else "$it ideas" }, o.reels.takeIf { it > 0 }?.let { if (it == 1) "1 Reel" else "$it Reels" }).joinToString(" · ").ifEmpty { "Nothing made yet" },
                            style = RtType.caption, color = RtColors.TextSecondary,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RtColors.TextTertiary, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Another ride, as a row on Studio's first screen. */
data class OtherRide(val id: String, val label: String, val ideas: Int, val reels: Int, val thumb: File?)

/** Made and not posted yet, across rides: one quiet card at the top of Studio. */
@Composable
internal fun ReadyToPost(tiles: List<RowTile>, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.PrimaryContainer)
            .clickable(role = Role.Button, onClickLabel = "Watch the newest", onClick = onOpen).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            tiles.take(3).forEachIndexed { i, t ->
                Thumb(t.thumb, Modifier.padding(start = (i * 12).dp).size(width = 30.dp, height = 44.dp).clip(RoundedCornerShape(7.dp)).border(2.dp, RtColors.PrimaryContainer, RoundedCornerShape(7.dp)))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Ready to post · ${tiles.size}", style = RtType.bodyStrong, color = RtColors.TextPrimary)
            Text(tiles.first().title, style = RtType.caption, color = RtColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(22.dp))
    }
}

/**
 * What the after-ride card says about writing down what was said: working (it moves), waiting (it
 * pulses, and says for what), stuck (it says so, with what to do), or done. Pure, unit-tested.
 */
internal object WritingLine {
    enum class Kind { DONE, WORKING, WAITING, STUCK }

    data class Line(
        val kind: Kind,
        val text: String,
        /** A second, quieter line: what went wrong. */
        val detail: String? = null,
        val tryAgain: Boolean = false,
        /** The button that goes on without the clips (its words differ when Gemini is out of requests). */
        val without: String? = null,
        val whatsWrong: Boolean = false,
    )

    fun of(
        talking: Int,
        unread: Int,
        skipped: Int,
        run: com.ridetrack.app.transcribe.TranscribeRun,
        working: Boolean,
        lastError: String?,
        retryAt: Long?,
        geminiFreeAt: Long?,
        now: Long,
        clock: (Long) -> String,
    ): Line {
        val left = "$unread clip${if (unread == 1) "" else "s"}"
        return when {
            unread == 0 && skipped > 0 -> Line(Kind.DONE, "What you said is written down · $skipped without words", tryAgain = true)
            unread == 0 -> Line(Kind.DONE, "What you said is written down")
            working || run == com.ridetrack.app.transcribe.TranscribeRun.WRITING ->
                Line(Kind.WORKING, "Writing down what you said · ${(talking - unread).coerceAtLeast(0)} of $talking")
            geminiFreeAt != null && geminiFreeAt > now ->
                Line(Kind.WAITING, "Gemini is out of free requests · free again at ${clock(geminiFreeAt)}", without = "Make Reels now (no captions)")
            run == com.ridetrack.app.transcribe.TranscribeRun.WAITING && lastError != null ->
                Line(Kind.WAITING, "$left left · Gemini isn't answering", detail = lastError, tryAgain = true, without = "Make Reels without them", whatsWrong = true)
            run == com.ridetrack.app.transcribe.TranscribeRun.WAITING && retryAt != null && retryAt > now ->
                Line(Kind.WAITING, "$left left · trying again at ${clock(retryAt)}")
            run == com.ridetrack.app.transcribe.TranscribeRun.WAITING -> Line(Kind.WAITING, "$left left · waiting for a connection")
            else -> Line(
                Kind.STUCK, "$left couldn't be written down", detail = lastError,
                tryAgain = true, without = "Make Reels without them", whatsWrong = lastError != null,
            )
        }
    }
}

/** Right after a ride: what Studio has done with it, and what it's doing now. */
@Composable
private fun ReadingRide(
    ride: StudioRide,
    working: String?,
    busy: Int,
    writing: com.ridetrack.app.transcribe.TranscribeRun,
    status: com.ridetrack.app.transcribe.TranscriptStatus,
    onTryAgain: () -> Unit,
    onWithoutThem: () -> Unit,
    onWhatsWrong: () -> Unit,
) {
    val wait = com.ridetrack.app.transcribe.rememberGeminiWait()
    val line = WritingLine.of(
        talking = ride.talking, unread = ride.unread, skipped = ride.skipped, run = writing, working = working != null && ride.unread > 0,
        lastError = status.lastError, retryAt = status.retryAt, geminiFreeAt = wait.captionsAt, now = wait.now,
        clock = { com.ridetrack.app.transcribe.GeminiQuota.clock(it) },
    )
    val writingNow = line.kind == WritingLine.Kind.WORKING
    val active = writingNow || (working != null && ride.unread == 0) || busy > 0 || ride.suggesting
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(RtColors.Surface)) {
    // Something is happening: a thin moving line along the top of the card.
    if (active) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp), color = RtColors.Primary, trackColor = Color.Transparent)
    Column(
        Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Studio is reading your ride", style = RtType.headline, color = RtColors.TextPrimary)
        Text(ride.waiting ?: "You can leave Studio: you'll get a note when your Reels are ready.", style = RtType.caption, color = if (ride.waiting != null) RtColors.Warning else RtColors.TextSecondary)
        Step(true, "Ride saved · ${Format.distance(ride.distanceM)}")
        Step(true, "${ride.clips} moments, ${ride.talking} with your voice")
        Step(
            line.kind == WritingLine.Kind.DONE, line.text,
            busy = writingNow, waiting = line.kind == WritingLine.Kind.WAITING, stuck = line.kind == WritingLine.Kind.STUCK,
        )
        line.detail?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 32.dp)) }
        if (writingNow && ride.talking > 0) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { (ride.talking - ride.unread).coerceAtLeast(0).toFloat() / ride.talking },
                modifier = Modifier.fillMaxWidth().padding(start = 32.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = RtColors.Primary, trackColor = RtColors.SurfaceRaised,
            )
        }
        // What to do when Gemini isn't working: ask again, go on without those clips, or see why.
        if (line.tryAgain || line.without != null || line.whatsWrong) {
            Row(Modifier.padding(start = 24.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (line.tryAgain) CardAction("Try again", onTryAgain)
                line.without?.let { CardAction(it, onWithoutThem) }
                if (line.whatsWrong) CardAction("What's wrong?", onWhatsWrong)
            }
        }
        Step(
            false,
            when {
                busy > 0 -> "Making your top Reels · $busy to go"
                ride.suggesting -> "Gemini is choosing your best ideas"
                working != null && ride.unread == 0 -> working
                line.kind == WritingLine.Kind.STUCK -> "Then: your top 3 Reels · waiting on the clips above"
                else -> "Then: your top 3 Reels"
            },
            busy = busy > 0 || ride.suggesting || (working != null && ride.unread == 0),
        )
    }
    }
}

@Composable
private fun CardAction(label: String, onClick: () -> Unit) {
    Text(
        label, style = RtType.button, color = RtColors.Primary,
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

/** A step: done (a tick), working (a spinner), waiting (a ring that breathes), stuck (a warning ring) or to come. */
@Composable
private fun Step(done: Boolean, text: String, busy: Boolean = false, waiting: Boolean = false, stuck: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            when {
                done -> Box(Modifier.size(22.dp).clip(CircleShape).background(RtColors.PrimaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(14.dp))
                }
                busy -> CircularProgressIndicator(color = RtColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                waiting -> {
                    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "waiting")
                    val a by pulse.animateFloat(
                        0.25f, 1f,
                        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween<Float>(900), androidx.compose.animation.core.RepeatMode.Reverse),
                        label = "breathe",
                    )
                    Box(Modifier.size(20.dp).alpha(a).clip(CircleShape).border(2.dp, RtColors.Primary, CircleShape), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(RtColors.Primary))
                    }
                }
                stuck -> Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, RtColors.Warning, CircleShape), contentAlignment = Alignment.Center) {
                    Text("!", style = RtType.caption, color = RtColors.Warning)
                }
                else -> Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, RtColors.Outline, CircleShape))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = RtType.body, color = if (done || busy || waiting || stuck) RtColors.TextPrimary else RtColors.TextSecondary)
    }
}

/** A Reel in the ride's row: its picture and tag; being made shows how far; failed offers Try again. */
@Composable
private fun ReelTile(t: RowTile, rideThumb: File?, onOpen: () -> Unit, onRetry: () -> Unit) {
    val ready = t.state in setOf(TileState.NEW, TileState.READY, TileState.POSTED)
    Box(
        Modifier.size(width = 132.dp, height = 234.dp).clip(RoundedCornerShape(20.dp)).background(RtColors.Surface)
            .then(if (t.state == TileState.MAKING) Modifier.border(1.dp, RtColors.Primary, RoundedCornerShape(20.dp)) else Modifier)
            .then(
                when {
                    ready -> Modifier.clickable(role = Role.Button, onClickLabel = "Watch", onClick = onOpen)
                    t.state == TileState.FAILED -> Modifier.clickable(role = Role.Button, onClickLabel = "Try again", onClick = onRetry)
                    else -> Modifier
                },
            ),
    ) {
        Thumb(t.thumb ?: rideThumb, Modifier.fillMaxSize().alpha(if (ready) 1f else 0.3f))
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.8f)))))
        SourceTag(t.source, Modifier.align(Alignment.TopStart).padding(8.dp), t.fromRides, episode = t.episode)
        if (t.state == TileState.NEW) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(9.dp).clip(CircleShape).background(RtColors.Primary).semantics { contentDescription = "New" })
        when (t.state) {
            TileState.MAKING, TileState.QUEUED -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.state == TileState.MAKING && t.progress != null && t.progress > 0) {
                    CircularProgressIndicator(progress = { t.progress / 100f }, color = RtColors.Primary, trackColor = RtColors.Outline, strokeWidth = 3.dp, modifier = Modifier.size(44.dp))
                } else {
                    CircularProgressIndicator(color = RtColors.Primary, strokeWidth = 3.dp, modifier = Modifier.size(44.dp))
                }
                Text(if (t.state == TileState.MAKING) "Making… ${t.progress?.let { "$it%" } ?: ""}" else "Waiting to make", style = RtType.caption, color = Color.White)
            }
            TileState.FAILED -> Column(Modifier.align(Alignment.Center).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, tint = RtColors.Warning, modifier = Modifier.size(28.dp))
                Text("Couldn't make it", style = RtType.caption, color = Color.White, textAlign = TextAlign.Center)
                Text("Try again", style = RtType.button, color = RtColors.Primary)
            }
            else -> Box(Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(t.title, style = RtType.bodyStrong, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (ready) Text(
                when (t.state) {
                    TileState.POSTED -> "Posted"
                    TileState.NEW -> "New · ${Format.clock(t.durationMs)}"
                    else -> Format.clock(t.durationMs)
                },
                style = RtType.caption, color = if (t.state == TileState.POSTED) RtColors.Ok else Color(0xFFD4D4D8),
            )
        }
    }
}

/** Who made a Reel, as a small tag; [fromRides] > 1 adds "From N rides" (asked across every ride). */
@Composable
internal fun SourceTag(s: ReelSource, modifier: Modifier = Modifier, fromRides: Int = 0, episode: String? = null) {
    val (bg, fg) = when (s) {
        ReelSource.STUDIO -> RtColors.Primary to RtColors.OnPrimary
        ReelSource.ASKED -> Color(0xFFF4F4F5) to Color(0xFF0A0A0B)
        ReelSource.PLAN -> RtColors.PrimaryContainer to RtColors.Primary
        ReelSource.VIDEOS, ReelSource.YOURS -> Color.Black.copy(alpha = 0.65f) to Color.White
    }
    Text(episode ?: if (fromRides > 1) "From $fromRides rides" else s.label, style = RtType.caption, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 6.dp, vertical = 1.dp))
}

/** The bar at the bottom: ask for a Reel from this ride (opens the chat). */
@Composable
internal fun AskBar(onAsk: () -> Unit, modifier: Modifier = Modifier, label: String = "Ask for a Reel from this ride") {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(RtColors.Surface).border(1.dp, RtColors.Outline, RoundedCornerShape(26.dp))
            .clickable(role = Role.Button, onClickLabel = "Ask Studio", onClick = onAsk).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(18.dp))
        Text(label, style = RtType.body, color = RtColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---- Switch ride, and older rides by month ----------------------------------------------------------

/** Recent rides with search; Older rides opens a month calendar. Picking one shows it in Studio. */
@Composable
internal fun RideSwitch(rides: List<StudioRide>, current: String?, newOf: (String) -> Int, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var calendar by remember { mutableStateOf(false) }
    if (calendar) {
        RideCalendar(rides, onPick, onBack = { calendar = false })
        return
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RtColors.SurfaceRaised).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = RtColors.TextSecondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            query, { query = it.take(60) },
            singleLine = true,
            textStyle = RtType.body.copy(color = RtColors.TextPrimary),
            cursorBrush = SolidColor(RtColors.Primary),
            modifier = Modifier.weight(1f).padding(vertical = 12.dp).semantics { contentDescription = "Search rides by place" },
            decorationBox = { f -> Box { if (query.isEmpty()) Text("Search rides by place", style = RtType.body, color = RtColors.TextTertiary); f() } },
        )
    }
    val shown = rides.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }.take(if (query.isBlank()) 8 else 30)
    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
        shown.forEach { r ->
            val on = r.id == current
            val n = newOf(r.id)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) RtColors.PrimaryContainer else Color.Transparent)
                    .clickable(role = Role.Button) { onPick(r.id) }.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumb(r.thumbs.firstOrNull(), Modifier.size(width = 36.dp, height = 50.dp).clip(RoundedCornerShape(8.dp)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(RidePlaceNames.listTitle(r.name, r.startMillis), style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(rideLabel(r).substringBefore(" · "), "${r.made} Reels", n.takeIf { it > 0 }?.let { "$it new" }).joinToString(" · "),
                        style = RtType.caption, color = if (n > 0) RtColors.Primary else RtColors.TextSecondary,
                    )
                }
                if (on) Icon(Icons.Outlined.Check, contentDescription = "Showing now", tint = RtColors.Primary)
            }
        }
        if (shown.isEmpty()) Text("No ride matches", style = RtType.body, color = RtColors.TextSecondary, modifier = Modifier.padding(12.dp))
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(26.dp)).background(RtColors.SurfaceRaised)
            .clickable(role = Role.Button) { calendar = true }.padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = RtColors.TextPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Older rides · Calendar", style = RtType.button, color = RtColors.TextPrimary)
    }
}

/** A month at a time: days you rode are marked; tap one for its rides. */
@Composable
private fun RideCalendar(rides: List<StudioRide>, onPick: (String) -> Unit, onBack: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val byDay = remember(rides) { rides.groupBy { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() } }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back to recent rides", tint = RtColors.TextPrimary) }
        Text("Older rides", style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { month = month.minusMonths(1); day = null }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Month before", tint = RtColors.TextPrimary) }
        val inMonth = rides.count { YearMonth.from(Instant.ofEpochMilli(it.startMillis).atZone(zone)) == month }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())), style = RtType.bodyStrong, color = RtColors.TextPrimary)
            Text(if (inMonth == 1) "1 ride" else "$inMonth rides", style = RtType.caption, color = RtColors.TextSecondary)
        }
        IconButton(onClick = { month = month.plusMonths(1); day = null }, enabled = month < YearMonth.now()) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Month after", tint = if (month < YearMonth.now()) RtColors.TextPrimary else RtColors.TextTertiary)
        }
    }
    Row { listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, style = RtType.label, color = RtColors.TextTertiary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }
    val first = month.atDay(1)
    val lead = first.dayOfWeek.value - 1
    val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { d ->
                    val ridden = d?.let { byDay[it] }.orEmpty()
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (ridden.isNotEmpty()) RtColors.SurfaceRaised else Color.Transparent)
                            .then(if (d != null && d == day) Modifier.border(2.dp, RtColors.Primary, RoundedCornerShape(10.dp)) else Modifier)
                            .then(if (ridden.isNotEmpty()) Modifier.clickable(role = Role.Button) { if (ridden.size == 1) onPick(ridden.first().id) else day = d } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (ridden.isNotEmpty()) Thumb(ridden.first().thumbs.firstOrNull(), Modifier.fillMaxSize().alpha(0.55f))
                        d?.let { Text("${it.dayOfMonth}", style = RtType.caption, color = if (ridden.isNotEmpty()) RtColors.TextPrimary else RtColors.TextTertiary) }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    day?.let { d ->
        byDay[d].orEmpty().forEach { r ->
            Text(
                RidePlaceNames.listTitle(r.name, r.startMillis), style = RtType.body, color = RtColors.TextPrimary,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(RtColors.SurfaceRaised).clickable(role = Role.Button) { onPick(r.id) }.padding(12.dp),
            )
        }
    }
}

// ---- The chat -----------------------------------------------------------------------------------

/**
 * Ask Studio, about one ride (or every ride with the All rides chip). An ask is written by Gemini,
 * then made straight into the ride's row; its card here opens it once it's made.
 */
@Composable
internal fun AskChat(
    ride: StudioRide,
    lines: List<ChatLine>,
    tiles: List<RowTile>,
    everyRide: Boolean,
    onEveryRide: (Boolean) -> Unit,
    onSend: (String) -> Unit,
    onOpen: (RowTile) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    Text(if (everyRide) "Across all your rides" else "About ${rideLabel(ride)}", style = RtType.caption, color = RtColors.TextSecondary)
    Column(Modifier.heightIn(min = 120.dp, max = 380.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (lines.isEmpty()) {
            Text("Say what you want: “15 s, funny, the bit where the bus cut in”. It's made into this ride's row.", style = RtType.body, color = RtColors.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("15 s, funny", "Just the downshifts", "With music, no talking").forEach { ex ->
                    Text(ex, style = RtType.caption, color = RtColors.Primary, modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, RtColors.Primary, RoundedCornerShape(50)).clickable(role = Role.Button) { text = ex }.padding(horizontal = 12.dp, vertical = 7.dp))
                }
            }
        }
        lines.forEach { l ->
            if (l.fromRider) {
                Text(
                    l.text, style = RtType.body, color = RtColors.TextPrimary,
                    modifier = Modifier.fillMaxWidth().padding(start = 48.dp).clip(RoundedCornerShape(16.dp)).background(RtColors.PrimaryContainer).padding(horizontal = 14.dp, vertical = 10.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(l.text, style = RtType.body, color = RtColors.TextPrimary)
                    val t = l.reel?.let { title -> tiles.firstOrNull { it.title == title && it.source == ReelSource.ASKED } }
                    if (t != null) {
                        val ready = t.state in setOf(TileState.NEW, TileState.READY, TileState.POSTED)
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.SurfaceRaised)
                                .then(if (ready) Modifier.clickable(role = Role.Button, onClickLabel = "Watch") { onOpen(t) } else Modifier).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Thumb(t.thumb, Modifier.size(width = 40.dp, height = 70.dp).clip(RoundedCornerShape(8.dp)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    when (t.state) {
                                        TileState.MAKING -> "Making… ${t.progress ?: 0}%"
                                        TileState.QUEUED -> "Waiting to make"
                                        TileState.FAILED -> "Couldn't make it: Try again in the row"
                                        else -> "Watch ›"
                                    },
                                    style = RtType.caption, color = if (ready) RtColors.Primary else RtColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    val send = { val t = text.trim(); if (t.isNotEmpty()) { onSend(t); text = "" } }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(RtColors.Background)
            .border(1.dp, RtColors.Primary, RoundedCornerShape(26.dp)).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            text, { text = it.take(300) },
            singleLine = true,
            textStyle = RtType.body.copy(color = RtColors.TextPrimary),
            cursorBrush = SolidColor(RtColors.Primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            modifier = Modifier.weight(1f).padding(vertical = 12.dp).semantics { contentDescription = "Ask Studio" },
            decorationBox = { f -> Box { if (text.isEmpty()) Text(if (everyRide) "Ask across all rides" else "Ask for a Reel", style = RtType.body, color = RtColors.TextTertiary, maxLines = 1); f() } },
        )
        Text(
            "All rides", style = RtType.caption, color = if (everyRide) RtColors.Primary else RtColors.TextSecondary,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (everyRide) RtColors.PrimaryContainer else Color.Transparent)
                .border(1.dp, if (everyRide) RtColors.Primary else RtColors.Outline, RoundedCornerShape(50))
                .clickable(role = Role.Switch, onClickLabel = if (everyRide) "Only this ride" else "Ask across all rides") { onEveryRide(!everyRide) }.padding(horizontal = 12.dp, vertical = 8.dp),
        )
        if (text.isNotBlank()) IconButton(onClick = { send() }) { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = RtColors.Primary) }
    }
}
