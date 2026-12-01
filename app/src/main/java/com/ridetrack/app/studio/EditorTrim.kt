package com.ridetrack.app.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import java.util.Locale

/** Where a clip's kept part sits in its whole recording (ms), for the trim view. Pure, unit-tested. */
object TrimView {
    /** The kept part of [seg], from..to in its recording. */
    fun kept(seg: ClipSegment): LongRange = seg.inMs..(seg.inMs + seg.sourceMs).coerceAtMost(seg.bit.clipDurationMs)

    /** Where the words were said, in the recording's time (the clip's own words, from its kept part). */
    fun words(seg: ClipSegment): List<LongRange> {
        val f = Speed.outPerSource(seg.speed, seg.steps)
        return seg.lines.map { l -> (seg.inMs + (l.startMs / f).toLong())..(seg.inMs + (l.endMs / f).toLong()) }
    }

    /** Dragging the start by [dxFraction] of the bar: how far the clip's start moves in the Reel's time. */
    fun startDelta(seg: ClipSegment, dxFraction: Float): Long = (dxFraction * seg.bit.clipDurationMs * Speed.outPerSource(seg.speed, seg.steps)).toLong()
}

private fun secs(ms: Long) = String.format(Locale.US, "%.1f s", ms / 1000.0)

/**
 * Trim one clip: its whole recording as a bar, the part that plays bright, a handle at each end
 * (drag), the words where they were said, and Studio's suggested jump cuts for it. Use all puts the
 * whole recording back.
 */
@Composable
internal fun TrimPanel(
    seg: ClipSegment,
    cuts: List<EditSuggestions.Cut>,
    onStart: (deltaMs: Long) -> Unit,
    onEnd: (deltaMs: Long) -> Unit,
    onDragDone: () -> Unit,
    onUseAll: () -> Unit,
    onCut: (EditSuggestions.Cut) -> Unit,
    onCutAll: () -> Unit,
) {
    val whole = seg.bit.clipDurationMs.coerceAtLeast(1)
    val kept = TrimView.kept(seg)
    val words = TrimView.words(seg)
    val f = Speed.outPerSource(seg.speed, seg.steps)
    val start by rememberUpdatedState(onStart)
    val end by rememberUpdatedState(onEnd)
    val done by rememberUpdatedState(onDragDone)
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Trim", style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
            Text("${secs(seg.durMs)} of ${secs(whole)}", style = RtType.caption, color = RtColors.TextSecondary)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised)) {
            val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val density = LocalDensity.current
            fun x(ms: Long) = with(density) { (ms.toFloat() / whole * w).toDp() }
            // The words, where they were said (dim outside the kept part).
            words.forEach { r ->
                Box(Modifier.offset(x = x(r.first), y = 18.dp).width(x(r.last - r.first).coerceAtLeast(2.dp)).height(20.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.35f)))
            }
            // The kept part, bright, with a handle at each end.
            Box(Modifier.offset(x = x(kept.first)).width(x(kept.last - kept.first)).fillMaxHeight().border(2.dp, RtColors.Primary, RoundedCornerShape(8.dp)).background(RtColors.Primary.copy(alpha = 0.18f)))
            // Suggested cuts inside it.
            cuts.forEach { c ->
                val a = seg.inMs + (c.fromMs / f).toLong()
                val b = seg.inMs + (c.toMs / f).toLong()
                Box(Modifier.offset(x = x(a), y = 44.dp).width(x(b - a).coerceAtLeast(3.dp)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFFBBF24)))
            }
            Handle(Modifier.offset(x = x(kept.first) - 10.dp), onEnd = { done() }) { dx -> start(TrimView.startDelta(seg, dx / w)) }
            Handle(Modifier.offset(x = x(kept.last) - 10.dp), onEnd = { done() }) { dx -> end(TrimView.startDelta(seg, dx / w)) }
        }
        Text("Drag the ends · the light blocks are where you talk", style = RtType.caption, color = RtColors.TextTertiary)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Use all", enabled = kept.first > 0 || kept.last < whole - 20, onClick = onUseAll)
            if (cuts.size > 1) Chip("Cut all ${cuts.size} pauses", onClick = onCutAll)
            cuts.forEach { c -> Chip("Cut: ${c.why}", onClick = { onCut(c) }) }
        }
    }
}

@Composable
private fun Handle(modifier: Modifier, onEnd: () -> Unit, onDrag: (Float) -> Unit) {
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    Box(
        modifier.width(20.dp).fillMaxHeight().pointerInput(Unit) {
            detectHorizontalDragGestures(onDragEnd = { end() }, onDragCancel = { end() }) { ch, dx -> ch.consume(); drag(dx) }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(8.dp).height(32.dp).clip(RoundedCornerShape(4.dp)).background(RtColors.Primary))
    }
}

@Composable
private fun Chip(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label, style = RtType.button, color = if (enabled) RtColors.TextPrimary else RtColors.TextTertiary,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, RtColors.Outline, RoundedCornerShape(50))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}
