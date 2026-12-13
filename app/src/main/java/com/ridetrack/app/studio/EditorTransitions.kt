package com.ridetrack.app.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType

/**
 * The Style card's Transitions tab: one transition style and length for every cut in this Reel.
 * Length: Instant, Short, Normal (each style's own) and Long in one tap, or the dial for any
 * length, clicking at each of them; at 0 the cuts are Instant, and dragging up brings the style
 * back. Cuts set one at a time keep theirs unless "Change them too".
 */
@Composable
internal fun ReelTransitions(
    plan: StudioPlan,
    onSet: (label: String, t: Transition, alsoByHand: Boolean) -> Unit,
    onDrag: (Transition) -> Unit,
    onDragEnd: () -> Unit,
) {
    val vibe = plan.vibe
    val tr = ClipTools.reelTransition(plan)
    val instant = tr.kind == TransitionKind.CUT
    var lastKind by remember { mutableStateOf(if (instant) TransitionKind.STYLE else tr.kind) }
    LaunchedEffect(tr.kind) { if (tr.kind != TransitionKind.CUT) lastKind = tr.kind }
    val kind = if (instant) lastKind else tr.kind
    fun lengthOf(l: TransitionLength) = Transition(kind, l).ms(vibe)
    val ms = if (instant) 0L else tr.ms(vibe)
    val order = remember(vibe) { pickerOrder(vibe).filter { it != TransitionKind.CUT } }
    val list = rememberLazyListState()
    LaunchedEffect(kind) { list.animateScrollToItem((order.indexOf(kind) - 2).coerceAtLeast(0)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Style: the same circles as one cut's picker.
        LazyRow(state = list, modifier = Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            items(order) { k ->
                val on = k == kind && !instant
                Column(
                    Modifier.width(64.dp).clickable(role = Role.Button, onClickLabel = k.label) { onSet("Transitions: ${k.label}", Transition(k, tr.length, tr.customMs.takeUnless { instant }), false) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier.size(if (on) 54.dp else 48.dp).clip(CircleShape).background(if (on) RtColors.Primary else RtColors.SurfaceRaised)
                            .then(if (on) Modifier.border(2.dp, Color.White, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { Text(TRANSITION_GLYPH[k] ?: "", fontSize = 20.sp, color = Color.White) }
                    Text(if (k == TransitionKind.STYLE) "Style's" else k.label, style = RtType.caption, color = if (on) RtColors.Primary else RtColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // Length: one tap for Instant, Short, Normal, Long.
        val chips = listOf("Instant" to null) + TransitionLength.entries.map { it.label to it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { (label, l) ->
                val on = if (l == null) instant else !instant && tr.customMs == null && tr.length == l
                CardOption(label, on, Modifier.weight(1f)) {
                    onSet(if (l == null) "Instant cuts" else "Transitions ${label.lowercase()}", if (l == null) Transition(TransitionKind.CUT) else Transition(kind, l), false)
                }
            }
        }
        // Or any length on the dial; it clicks at each of those.
        val snaps = listOf(0f) + TransitionLength.entries.map { lengthOf(it) / 1000f }
        PrecisionDial(
            ms / 1000f, 0f..TRANSITION_MAX_MS / 1000f, 0.002f,
            { v -> if (v < 0.05f) "Instant" else seconds((v * 1000).toLong()) + (TransitionLength.entries.firstOrNull { kotlin.math.abs(lengthOf(it) / 1000f - v) < 0.005f }?.let { " · ${it.label}" } ?: "") },
            snaps = snaps,
            onChange = { v ->
                val step = (v * 1000 / 10).toLong() * 10
                val near = TransitionLength.entries.firstOrNull { kotlin.math.abs(lengthOf(it) - step) <= 5 }
                onDrag(
                    when {
                        step < 50 -> Transition(TransitionKind.CUT)
                        near != null -> Transition(kind, near)
                        else -> Transition(kind, TransitionLength.NORMAL, step.coerceIn(100, TRANSITION_MAX_MS.toLong()))
                    },
                )
            },
            onEnd = onDragEnd,
        )
        // Where the clips are too short for it, a cut plays shorter.
        val cuts = ClipTools.cuts(plan)
        val short = if (instant) 0 else cuts.count { k -> Cuts.fitted(ms, plan.segments.getOrNull(k - 1)?.durMs, plan.segments.getOrNull(k)?.durMs) < ms }
        if (short > 0) Text("$short ${if (short == 1) "cut is" else "cuts are"} too short for ${seconds(ms)} · ${if (short == 1) "it plays" else "they play"} shorter", style = RtType.caption, color = RtColors.TextTertiary)
        val hand = ClipTools.byHand(plan)
        if (hand > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$hand ${if (hand == 1) "cut" else "cuts"} set by hand", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.weight(1f))
            Text("Change them too", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clickable(role = Role.Button) { onSet("Every cut the same", tr, true) }.padding(horizontal = 8.dp, vertical = 10.dp))
        }
        Text("To change one cut, tap the square between two clips on the timeline.", style = RtType.caption, color = RtColors.TextTertiary)
    }
}
