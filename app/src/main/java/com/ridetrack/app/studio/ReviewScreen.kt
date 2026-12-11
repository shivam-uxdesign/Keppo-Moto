package com.ridetrack.app.studio

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.ridetrack.app.AppContainer
import com.ridetrack.app.share.ShareImages
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.moments.Thumb
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.launch
import java.io.File

/**
 * The player: ready Reels full screen, one after another, playing by themselves. Post (to Instagram,
 * the caption copied; back here it asks "Did it go up?"), Edit, or Not this one (to Deleted for 30
 * days). Swipe up for the next, left to skip it today. All that's waiting to be posted, from [start]
 * on; or only [rideId]'s. A Reel shown here counts as watched (no longer new).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReviewScreen(start: String?, rideId: String?, onBack: () -> Unit, onChange: (ReelProject) -> Unit = {}) {
    val c = appContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by c.reels.reels.collectAsStateWithLifecycle()
    // The line as it was when opened, so pages don't jump while sharing.
    val list = remember {
        val reels = c.reels.reels.value
        val line = if (rideId != null) reels.filter { it.rideId == rideId && it.deletedAt == null && !it.posted }.sortedBy { it.createdAt } else c.postPlan.queue(reels)
        val first = line.firstOrNull { it.id == start } ?: start?.let { id -> reels.firstOrNull { it.id == id && it.deletedAt == null } }
        (listOfNotNull(first) + line.filter { it.id != first?.id }).filter { c.reels.video(it.id).isFile }
    }
    var done by remember { mutableStateOf(mapOf<String, String>()) }
    var deleting by remember { mutableStateOf<ReelProject?>(null) }
    // Posted to Instagram and not confirmed yet: asked "Did it go up?" when back here.
    var posting by remember { mutableStateOf<String?>(null) }
    var askPosted by remember { mutableStateOf<String?>(null) }
    var away by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (posting != null) away = true }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (away) { askPosted = posting; posting = null; away = false } }
    // Each ride's name, for the top line ("2 of 4 · Today · Sector 62 → Uttam Nagar").
    var rideNames by remember { mutableStateOf(mapOf<String, String>()) }
    LaunchedEffect(Unit) {
        rideNames = list.mapNotNull { it.rideId }.distinct().mapNotNull { id -> c.rides.get(id)?.let { r -> id to rideLabel(r.name, r.startTimeMillis) } }.toMap()
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (list.isEmpty()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nothing waiting to be posted", style = RtType.title, color = Color.White)
                Text("Videos Studio makes after your rides show up here.", style = RtType.body, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(top = 8.dp))
                Text("‹ Back", style = RtType.button, color = RtColors.Primary, modifier = Modifier.padding(top = 24.dp).clickable(role = Role.Button, onClick = onBack).padding(8.dp))
            }
            return@Box
        }
        val pager = rememberPagerState { list.size }
        LaunchedEffect(pager.settledPage) { list.getOrNull(pager.settledPage)?.let { c.reelsSeen.mark(it.id) } }
        // Top bar, then the video in its own space, then its words and buttons under it: nothing sits on the video.
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("‹", style = RtType.title, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack).padding(horizontal = 12.dp, vertical = 4.dp))
                val cur = list.getOrNull(pager.currentPage)?.let { l -> all.firstOrNull { it.id == l.id } ?: l }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        listOfNotNull("${pager.currentPage + 1} of ${list.size}", cur?.rideId?.let { rideNames[it] }).joinToString(" · "),
                        style = RtType.bodyStrong, color = Color.White, maxLines = 1,
                    )
                    cur?.let { Text("${madeByLine(it)} · ${com.ridetrack.app.ui.format.Format.clock(it.durationMs)}", style = RtType.caption, color = Color.White.copy(alpha = 0.8f), maxLines = 1) }
                }
                // Delete (asks first): it goes to Deleted for 30 days, and the next one shows.
                if (cur != null && cur.deletedAt == null) androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Rounded.Delete, contentDescription = "Delete this Reel", tint = Color.White,
                    modifier = Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button) { deleting = cur }.padding(10.dp),
                )
            }
            VerticalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { list[it].id }) { page ->
                val p = all.firstOrNull { it.id == list[page].id } ?: list[page]
                val skipPx = with(LocalDensity.current) { 110.dp.toPx() }
                var drag by remember { mutableStateOf(0f) }
                Column(
                    Modifier.fillMaxSize()
                        .graphicsLayer { translationX = drag; alpha = 1f - (-drag / (skipPx * 3)).coerceIn(0f, 0.6f) }
                        .pointerInput(p.id) {
                            // Swipe left: not today (it goes to the back of the line), on to the next.
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (drag < -skipPx) {
                                        c.postPlan.skip(p.id)
                                        done = done + (p.id to "Skipped for today")
                                        scope.launch { pager.animateScrollToPage((page + 1).coerceAtMost(list.lastIndex)) }
                                    }
                                    drag = 0f
                                },
                                onDragCancel = { drag = 0f },
                            ) { ch, d -> ch.consume(); drag = (drag + d).coerceAtMost(0f) }
                        },
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val file = c.reels.video(p.id)
                        Box(Modifier.fillMaxHeight().aspectRatio(9f / 16f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
                            if (page == pager.settledPage && file.isFile) FullPlayer(file) else Thumb(c.reels.cover(p.id).takeIf { it.isFile }, Modifier.fillMaxSize(), maxEdge = 1080)
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (p.seriesId != null) Text("${p.series} · Ep ${p.episode}", style = RtType.caption, color = RtColors.Primary)
                        Text(p.title, style = RtType.title, color = Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (p.postCaption.isNotBlank()) Text(p.postCaption, style = RtType.caption, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        done[p.id]?.let { Text(it, style = RtType.caption, color = RtColors.Primary) }
                        Spacer(Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (p.deletedAt != null) {
                                Button("Undo", primary = false, modifier = Modifier.weight(1f)) {
                                    scope.launch { c.reels.restore(p.id)?.let { c.reelsChanged(it) }; done = done - p.id }
                                }
                            } else {
                                // To change it: its Reel page (shots, chat, and Edit from there).
                                Row(
                                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.12f))
                                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(26.dp))
                                        .clickable(role = Role.Button, onClickLabel = "Change it") { onChange(p) }.padding(start = 16.dp, end = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Ask Keppo to change it…", style = RtType.body, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("Change it ›", style = RtType.button, color = Color.White, maxLines = 1)
                                }
                                Button(if (p.posted) "Post again" else "Post", primary = true, modifier = Modifier.width(110.dp)) {
                                    if (postToInstagram(context, c, p) != null) {
                                        posting = p.id
                                        done = done + (p.id to if (p.postCaption.isNotBlank()) "Caption copied" else "Opened")
                                    }
                                }
                            }
                        }
                        Text(
                            if (page < list.lastIndex) "Swipe up for the next · swipe left to skip it today" else "That's all that's waiting",
                            style = RtType.caption,
                            color = Color.White.copy(alpha = 0.5f),
                        )
                        if (!p.posted && p.deletedAt == null) {
                            Text("No Instagram on this phone? Post opens Save to phone and the other apps.", style = RtType.caption, color = Color.White.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }
        deleting?.let { d ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text("Delete this Reel?") },
                text = { Text("It stays in Deleted for 30 days, where you can bring it back.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        deleting = null
                        scope.launch {
                            c.reels.delete(d.id)?.let { c.reelsChanged(it) }
                            done = done + (d.id to "In Deleted for 30 days")
                            if (pager.currentPage < list.lastIndex) pager.animateScrollToPage(pager.currentPage + 1)
                        }
                    }) { Text("Delete", color = RtColors.Error) }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { deleting = null }) { Text("Cancel") } },
            )
        }
        askPosted?.let { id ->
            val p = all.firstOrNull { it.id == id }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp)
                    .clip(RoundedCornerShape(24.dp)).background(RtColors.Surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Back from Instagram. Did it go up?", style = RtType.bodyStrong, color = RtColors.TextPrimary)
                Text("Marking it posted takes it out of what's waiting, and Studio asks tomorrow how it did.", style = RtType.caption, color = RtColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button("Not yet", primary = false, modifier = Modifier.weight(1f)) { askPosted = null }
                    Button("Yes, posted", primary = true, modifier = Modifier.weight(1.3f)) {
                        askPosted = null
                        if (p != null) scope.launch { markPostedNow(context, c, p); done = done + (p.id to "Posted") }
                    }
                }
            }
        }
    }
}

/** The video filling the screen, looping, muted only by the phone. */
@Composable
private fun FullPlayer(file: File) {
    val context = LocalContext.current
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.playWhenReady = false }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { player.playWhenReady = true }
    AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { useController = false } },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Play or pause") { player.playWhenReady = !player.playWhenReady },
    )
}

/**
 * Shares [p]'s video with its caption copied (Instagram asks for the caption after the video): no
 * longer a draft, "How did it do?" tomorrow, and a series episode counts as used. False if its video is gone.
 */
internal suspend fun sharePost(context: Context, c: AppContainer, p: ReelProject): Boolean {
    val file = c.reels.video(p.id).takeIf { it.isFile } ?: return false
    copyCaption(context, p)
    ShareImages.share(context, ShareImages.uriFor(context, file), "video/mp4")
    markPostedNow(context, c, p)
    return true
}

private fun copyCaption(context: Context, p: ReelProject) {
    if (p.postCaption.isBlank()) return
    context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("Caption", p.postCaption))
}

/** Opens Instagram with [p]'s video, its caption copied (the chooser when there's no Instagram). Null if its video is gone; else whether Instagram opened. */
internal fun postToInstagram(context: Context, c: AppContainer, p: ReelProject): Boolean? {
    val file = c.reels.video(p.id).takeIf { it.isFile } ?: return null
    copyCaption(context, p)
    return ShareImages.shareTo(context, ShareImages.uriFor(context, file), "video/mp4", "com.instagram.android")
}

/** [p] went up: no longer waiting, "How did it do?" tomorrow, and a series episode counts as used. */
internal suspend fun markPostedNow(context: Context, c: AppContainer, p: ReelProject) {
    if (!p.posted) PostedReminderWorker.schedule(context, p.id)
    c.reels.markPosted(p.id)
    p.seriesId?.let { c.series.used(it, p.episode) }
}

/** Who made it, for the player: "Studio made it", "You asked for it"… */
internal fun madeByLine(p: ReelProject): String = when (p.source) {
    ReelSource.STUDIO -> "Studio made it"
    ReelSource.ASKED -> if (p.fromRides > 1) "You asked · from ${p.fromRides} rides" else "You asked for it"
    ReelSource.PLAN -> "From your plan"
    ReelSource.VIDEOS -> "From your videos"
    ReelSource.YOURS -> "Your edit"
}

/** Home, below the bike card: today's post, to share or swap for the next one. */
@Composable
fun TodayPostCard(modifier: Modifier = Modifier) {
    val c = appContainer()
    if (!c.postPlan.on) return
    val nav = com.ridetrack.app.ui.nav.LocalNavigate.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by c.reels.reels.collectAsStateWithLifecycle()
    var swaps by remember { mutableStateOf(0) }
    val p = remember(all, swaps) { c.postPlan.today(all) } ?: return
    val waiting = remember(all, swaps) { c.postPlan.queue(all).size }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(RtColors.Surface)
            .clickable(role = Role.Button, onClickLabel = "Watch") { nav(com.ridetrack.app.ui.nav.Routes.review(p.id)) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(64.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised)) {
            Thumb(c.reels.cover(p.id).takeIf { it.isFile }, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("TODAY'S POST", style = RtType.label, color = RtColors.Primary)
            if (p.seriesId != null) Text("${p.series} · Ep ${p.episode}", style = RtType.caption, color = RtColors.TextSecondary, maxLines = 1)
            Text(p.title, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 2)
            Text(if (waiting > 1) "${waiting - 1} more waiting" else "The last one waiting", style = RtType.caption, color = RtColors.TextTertiary)
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Text("Share", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clickable(role = Role.Button) { scope.launch { sharePost(context, c, p) } }.padding(vertical = 4.dp))
                if (waiting > 1) Text("Swap", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = Role.Button) { c.postPlan.swap(all); swaps++ }.padding(vertical = 4.dp))
            }
        }
    }
}
