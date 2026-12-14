package com.ridetrack.app.studio

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.ime

import androidx.compose.foundation.layout.WindowInsets

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A card's height: S (40% of the screen), M (50%), or K (typing: the keyboard sets the rest). */
internal enum class CardSize(val share: Float) { S(0.40f), M(0.50f), K(0.34f) }

/** A K card's own height above the keyboard: its tabs and the words. */
internal const val K_CARD_DP = 196f

/** The keyboard's height, kept in prefs once seen, so even the first K card doesn't jump (300 dp until known). */
@Composable
internal fun rememberKeyboardDp(imeDp: androidx.compose.ui.unit.Dp): Float {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("studio_ui", android.content.Context.MODE_PRIVATE) }
    var kb by remember { androidx.compose.runtime.mutableFloatStateOf(prefs.getFloat("keyboard_dp", 300f)) }
    LaunchedEffect(imeDp) {
        if (imeDp.value > 120f && kotlin.math.abs(imeDp.value - kb) > 1f) { kb = imeDp.value; prefs.edit().putFloat("keyboard_dp", kb).apply() }
    }
    return kb
}

/** Emphasized decelerate (cards rising) and accelerate (cards leaving). */
internal val EaseRise = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
internal val EaseLeave = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/** A detail page inside a card ("‹ Outline ✓"): the card's height stays, the content slides. */
internal class CardSubPage(val title: String, val onBack: () -> Unit)

/** What the scrub bar above an S or M card plays and scrubs. */
internal class CardScrub(
    val playing: Boolean,
    val onPlay: () -> Unit,
    val pos: () -> Long,
    val totalMs: Long,
    /** Where each clip starts, in Reel time, for the strip under the playhead. */
    val cuts: List<Long>,
    val onSeek: (Long) -> Unit,
)

/**
 * The one half card every tool opens in. Rises from the bottom (260 ms), follows a finger
 * swiped down on its handle or header and closes past 96 dp or on a fling, else settles back.
 * ✓, the system back and that swipe close it (200 ms). Changes are applied as they're made;
 * closing never undoes them. Tabs scroll and keep the chosen one in view; a [subPage] replaces
 * the content with "‹ Title ✓" at the same height.
 */
@Composable
internal fun EditorCard(
    title: String,
    tabs: List<String>,
    tab: String,
    onTab: (String) -> Unit,
    onDone: () -> Unit,
    size: CardSize = CardSize.M,
    /** A grey action on the header's right ("Every clip", "Whole Reel"). */
    action: Pair<String, () -> Unit>? = null,
    /** Text only, until text has one way (phase 5). */
    applyToTrack: Boolean? = null,
    onApplyToTrack: (Boolean) -> Unit = {},
    subPage: CardSubPage? = null,
    scrub: CardScrub? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val screenDp = LocalConfiguration.current.screenHeightDp
    // K (typing): a fixed card on the keyboard; when the keyboard goes, the card takes its place, so the two keep one height.
    val imeDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val kbDp = rememberKeyboardDp(imeDp)
    val cardH = if (size == CardSize.K) (K_CARD_DP + (kbDp - imeDp.value).coerceAtLeast(0f)).dp else (screenDp * size.share).dp
    val cardPx = with(density) { cardH.toPx() }
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone)
    // How far the card sits below its place: the whole card on the way in, 0 when settled.
    val drop = remember { Animatable(cardPx) }
    var leaving by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(Unit) { drop.animateTo(0f, tween(260, easing = EaseRise)) }
    fun close() {
        if (leaving) return
        leaving = true
        scope.launch {
            drop.animateTo(cardPx, tween(200, easing = EaseLeave))
            done()
        }
    }
    BackHandler(enabled = !leaving) { if (subPage != null) subPage.onBack() else close() }
    val closeAt = with(density) { 96.dp.toPx() }
    val swipeDown = Modifier.pointerInput(Unit) {
        val tracker = VelocityTracker()
        detectVerticalDragGestures(
            onDragStart = { tracker.resetTracking() },
            onDragEnd = {
                val v = tracker.calculateVelocity().y
                if (drop.value > closeAt || v > 1_500f) close()
                else scope.launch { drop.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
            },
            onDragCancel = { scope.launch { drop.animateTo(0f, tween(200)) } },
        ) { ch, dy ->
            ch.consume()
            tracker.addPosition(ch.uptimeMillis, ch.position)
            scope.launch { drop.snapTo((drop.value + dy).coerceAtLeast(0f)) }
        }
    }
    Column(Modifier.fillMaxWidth().offset { IntOffset(0, drop.value.roundToInt()) }) {
        if (scrub != null && size != CardSize.K) ScrubBar(scrub)
        Column(
            Modifier.fillMaxWidth().height(cardH).clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).background(RtColors.Surface),
        ) {
            // Handle + header: the parts a swipe down closes from.
            Column(swipeDown) {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(RtColors.Outline))
                }
                if (size != CardSize.K || subPage != null) {
                    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (subPage != null) {
                            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Back", onClick = subPage.onBack), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = RtColors.TextPrimary, modifier = Modifier.size(22.dp))
                            }
                        }
                        Text(
                            subPage?.title ?: title, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1,
                            modifier = Modifier.weight(1f).padding(start = if (subPage != null) 0.dp else 12.dp),
                        )
                        if (subPage == null && applyToTrack != null) {
                            Row(
                                Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Checkbox) { onApplyToTrack(!applyToTrack) }.padding(end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(applyToTrack, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = RtColors.Primary))
                                Text("Apply to track", style = RtType.caption, color = RtColors.TextSecondary)
                            }
                        }
                        if (subPage == null && action != null) {
                            Text(
                                action.first, style = RtType.button, color = RtColors.TextSecondary,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = action.second).padding(horizontal = 10.dp, vertical = 12.dp),
                            )
                        }
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Done") { if (subPage != null) subPage.onBack() else close() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Check, contentDescription = "Done", tint = RtColors.Primary, modifier = Modifier.size(24.dp)) }
                    }
                }
            }
            if (subPage == null && tabs.size > 1) CardTabs(tabs, tab, onTab, if (size == CardSize.K) swipeDown else Modifier)
            Box(Modifier.fillMaxWidth().height(1.dp).background(RtColors.Hairline))
            AnimatedContent(
                targetState = Triple(subPage?.title, tab, subPage != null),
                transitionSpec = {
                    val sub = targetState.third != initialState.third
                    if (sub) {
                        val dir = if (targetState.third) 1 else -1
                        (slideInHorizontally(tween(200)) { (it * 0.06f * dir).roundToInt() } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(200)) { (-it * 0.06f * dir).roundToInt() } + fadeOut(tween(120)))
                    } else fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                },
                label = "card content",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { shown ->
                androidx.compose.runtime.key(shown) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) { content() }
                }
            }
        }
    }
}

/** Text tabs with a 2 dp underline; they scroll, and the chosen one scrolls into view. */
@Composable
private fun CardTabs(tabs: List<String>, tab: String, onTab: (String) -> Unit, modifier: Modifier) {
    val scroll: ScrollState = rememberScrollState()
    val lefts = remember(tabs) { IntArray(tabs.size) }
    val widths = remember(tabs) { IntArray(tabs.size) }
    val picked = tabs.indexOf(tab)
    LaunchedEffect(picked) {
        androidx.compose.runtime.withFrameNanos { }
        if (picked >= 0 && widths[picked] > 0) {
            val l = lefts[picked]
            val r = l + widths[picked]
            val view = scroll.viewportSize
            if (l < scroll.value) scroll.animateScrollTo(l)
            else if (r > scroll.value + view) scroll.animateScrollTo(r - view)
        }
    }
    Row(
        modifier.fillMaxWidth().height(44.dp)
            // Fades at an edge with more tabs past it, so the row reads as one that scrolls.
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val more = scroll.value < scroll.maxValue
                val less = scroll.value > 0
                if (more || less) drawRect(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        0f to (if (less) Color.Transparent else Color.Black), 0.1f to Color.Black, 0.86f to Color.Black, 1f to (if (more) Color.Transparent else Color.Black),
                    ),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            }
            .horizontalScroll(scroll).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { i, t ->
            val on = t == tab
            Column(
                Modifier.height(44.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Tab) { onTab(t) }
                    .onGloballyPositioned { c -> lefts[i] = c.positionInParent().x.roundToInt(); widths[i] = c.size.width }
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(t, style = RtType.button, color = if (on) RtColors.TextPrimary else RtColors.TextSecondary, modifier = Modifier.padding(top = 6.dp))
                Box(Modifier.padding(top = 6.dp).height(2.dp).width(24.dp).clip(RoundedCornerShape(1.dp)).background(if (on) RtColors.Primary else Color.Transparent))
            }
        }
    }
}

/**
 * 48 dp over an open card: play / pause, the time, and a thin strip of the clips under a fixed
 * playhead. Drag the strip to scrub; tap a place to jump there.
 */
@Composable
private fun ScrubBar(sc: CardScrub) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (sc.playing) "Pause" else "Play", onClick = sc.onPlay),
            contentAlignment = Alignment.Center,
        ) { Icon(if (sc.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = RtColors.TextPrimary, modifier = Modifier.size(24.dp)) }
        TimeLabel(sc.pos, sc.totalMs, Modifier.width(92.dp))
        ReelStrip(sc.pos, sc.totalMs, sc.cuts, sc.onSeek, Modifier.weight(1f).height(28.dp))
    }
}

/**
 * The Reel's clips as a strip, 6× its own width, under a fixed playhead in the middle: drag to
 * scrub, tap a place to jump there.
 */
@Composable
internal fun ReelStrip(pos0: () -> Long, totalMs: Long, cuts: List<Long>, onSeek: (Long) -> Unit, modifier: Modifier) {
    val seek by rememberUpdatedState(onSeek)
    val pos by rememberUpdatedState(pos0)
    Canvas(
        modifier.clip(RoundedCornerShape(6.dp))
            // Full width: a drag from its ends scrubs, not Android's swipe-back.
            .systemGestureExclusion()
            .semantics { contentDescription = "Drag to move through the Reel" }
            .pointerInput(totalMs) {
                detectHorizontalDragGestures { ch, dx ->
                    ch.consume()
                    val msPerPx = totalMs / (size.width * 6f)
                    seek((pos() - (dx * msPerPx).toLong()).coerceIn(0, totalMs))
                }
            }
            .pointerInput(totalMs) {
                detectTapGestures { o ->
                    val msPerPx = totalMs / (size.width * 6f)
                    seek((pos() + ((o.x - size.width / 2f) * msPerPx).toLong()).coerceIn(0, totalMs))
                }
            },
    ) {
        val total = totalMs.coerceAtLeast(1)
        val pxPerMs = size.width * 6f / total
        val left = size.width / 2f - pos() * pxPerMs
        val ends = cuts.drop(1) + total
        cuts.forEachIndexed { i, from ->
            val x0 = left + from * pxPerMs
            val x1 = left + ends[i] * pxPerMs
            if (x1 < 0f || x0 > size.width) return@forEachIndexed
            drawRoundRect(
                if (i % 2 == 0) Color(0xFF3A3F47) else Color(0xFF2C3036),
                Offset(x0 + 1f, 4f), Size((x1 - x0 - 2f).coerceAtLeast(1f), size.height - 8f),
                androidx.compose.ui.geometry.CornerRadius(4f, 4f),
            )
        }
        drawRect(Color(0xFFFFD23F), Offset(size.width / 2f - 1f, 0f), Size(2f, size.height))
    }
}
