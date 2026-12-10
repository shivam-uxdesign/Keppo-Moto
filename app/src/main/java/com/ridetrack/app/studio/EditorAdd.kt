package com.ridetrack.app.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.format.Units
import com.ridetrack.app.ui.moments.Thumb
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import java.util.Locale

internal val ADD_TABS = listOf("Clips", "Over the video", "Marker")

/** The Add card's tab for [what]. */
internal fun addTab(what: AddWhat): String = when (what) { AddWhat.LAYER -> "Over the video"; else -> "Clips" }

/**
 * The Add card: clips from the phone or from the rides and saved clips (found by what was said),
 * at the playhead; the same list over the video; a marker. [what] REPLACE swaps the selected clip.
 */
@Composable
internal fun AddCardBody(vm: StudioViewModel, s: StudioState, what: AddWhat, marker: Boolean, onMarker: () -> Unit, onDone: () -> Unit) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris -> if (uris.isNotEmpty()) vm.addPhoneVideos(uris) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (marker) {
            Text("A marker is a note for you on the timeline: it isn't in the video.", style = RtType.caption, color = RtColors.TextSecondary)
            CardOption("Add a marker at the playhead", false, Modifier.fillMaxWidth(), onClick = onMarker)
            return@Column
        }
        Text(
            when (what) {
                AddWhat.LAYER -> "Picture in picture, at the playhead"
                AddWhat.REPLACE -> "Pick one to swap in: it keeps the clip's length"
                AddWhat.CLIP -> "Added at the playhead"
            },
            style = RtType.caption, color = RtColors.TextSecondary,
        )
        if (what == AddWhat.CLIP) CardOption("From your phone", false, Modifier.fillMaxWidth()) {
            pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)); onDone()
        }
        var find by remember { mutableStateOf("") }
        OutlinedTextField(
            value = find,
            onValueChange = { find = it },
            placeholder = { Text("Find what you said…", style = RtType.body, color = RtColors.TextTertiary) },
            singleLine = true,
            textStyle = RtType.body.copy(color = RtColors.TextPrimary),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = RtColors.Primary, unfocusedBorderColor = RtColors.Hairline, cursorColor = RtColors.Primary),
            modifier = Modifier.fillMaxWidth(),
        )
        val all = if (what == AddWhat.LAYER) vm.insertable() + vm.layerable() else vm.insertable()
        val matches = { b: Bit -> find.isBlank() || ClipSearch.matches(find, b.lines.joinToString(" ") { l -> l.text }) }
        // This ride's parts the Reel left out, with what each has; then everything else.
        var tag by remember { mutableStateOf<BitTag?>(null) }
        var near by remember { mutableStateOf<Long?>(null) }
        val left = if (what == AddWhat.CLIP) vm.leftOut() else emptyList()
        if (left.isNotEmpty()) {
            Text("Not in this reel · ${left.size}", style = RtType.label, color = RtColors.TextSecondary, modifier = Modifier.padding(top = 4.dp))
            vm.rideSpan()?.let { span -> RideStrip(span, s.timeline, left, near) { t -> near = if (near == t) null else t } }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AddChip("All", tag == null) { tag = null }
                BitTag.entries.forEach { t -> AddChip(t.label, tag == t) { tag = if (tag == t) null else t } }
            }
            val shown = left.filter { b ->
                matches(b) && (tag == null || tag in LeftOut.tags(b, vm.leaned(b.momentId))) &&
                    (near == null || kotlin.math.abs(b.atMillis - near!!) <= 45_000)
            }
            if (shown.isEmpty()) Text("None here.", style = RtType.caption, color = RtColors.TextTertiary)
            shown.take(40).forEach { b -> BitRow(b, s, LeftOut.reason(b, vm.leaned(b.momentId))) { vm.insert(b); onDone() } }
            Text("More clips", style = RtType.label, color = RtColors.TextSecondary, modifier = Modifier.padding(top = 8.dp))
        }
        val list = all.filter { b -> left.none { it.id == b.id } }
        list.distinctBy { it.id }.filter(matches).take(50).forEach { b ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) {
                    when (what) {
                        AddWhat.LAYER -> vm.addLayer(b, LayerPreset.CORNER)
                        AddWhat.REPLACE -> (s.pick as? TimelinePick.Clip)?.let { vm.replace(it.index, b) }
                        AddWhat.CLIP -> vm.insert(b)
                    }
                    onDone()
                }.padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumb(s.thumbs[b.momentId], Modifier.size(width = 36.dp, height = 48.dp).clip(RoundedCornerShape(6.dp)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.lines.joinToString(" ") { it.text }.ifBlank { "Riding · ${Units.kmhText(b.speedKmh)}" }, style = RtType.body, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(b.fromRide, b.source?.takeIf { b.fromRide == null }?.let { "Phone" }, if (b.camera == "back") "Road" else null, String.format(Locale.US, "%.1f s", (b.outMs - b.inMs) / 1000.0)).joinToString(" · "),
                        style = RtType.caption, color = RtColors.TextTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = RtType.button,
        color = if (on) RtColors.Primary else RtColors.TextPrimary,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(RtColors.SurfaceRaised)
            .border(1.dp, if (on) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** A left-out part of the ride: its thumbnail, what was said, and what it has. */
@Composable
private fun BitRow(b: Bit, s: StudioState, reason: String, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = "Add to the reel", onClick = onAdd).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(s.thumbs[b.momentId], Modifier.size(width = 36.dp, height = 48.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(b.lines.joinToString(" ") { it.text }.ifBlank { "Riding · ${Units.kmhText(b.speedKmh)}" }, style = RtType.body, color = RtColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(com.ridetrack.app.ui.format.Format.timeOfDay(b.atMillis), reason, String.format(Locale.US, "%.1f s", (b.outMs - b.inMs) / 1000.0)).joinToString(" · "),
                style = RtType.caption, color = RtColors.TextTertiary,
            )
        }
        Text("Add", style = RtType.button, color = RtColors.Primary, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

/**
 * The ride from first clip to last: what the Reel shows (filled), and the talking parts it
 * leaves out (dots). Tapping near a dot lists only what was filmed around then; again shows all.
 */
@Composable
private fun RideStrip(span: LongRange, plan: StudioPlan?, left: List<Bit>, near: Long?, onNear: (Long) -> Unit) {
    val len = (span.last - span.first).coerceAtLeast(1).toFloat()
    val used = plan?.segments?.filterIsInstance<ClipSegment>()?.filter { !it.tail && !it.teaser && it.bit.fromRide == null && it.bit.source == null }
        ?.map { (it.bit.atMillis - it.bit.inMs + it.inMs) to (it.bit.atMillis - it.bit.inMs + it.inMs + maxOf(it.durMs, it.sourceMs)) }.orEmpty()
    val talking = left.filter { it.talking }
    val usedColor = RtColors.Primary
    val dot = RtColors.TextPrimary
    val track = RtColors.Hairline
    val ring = RtColors.Warning
    Canvas(
        Modifier.fillMaxWidth().height(28.dp)
            .semantics { contentDescription = "The ride: ${used.size} parts in the reel, ${talking.size} talking parts left out" }
            .pointerInput(span, talking) {
                detectTapGestures { o ->
                    val t = span.first + (o.x / size.width * len).toLong()
                    talking.minByOrNull { kotlin.math.abs(it.atMillis - t) }?.let { onNear(it.atMillis) }
                }
            },
    ) {
        val y = size.height / 2
        drawRoundRect(track, topLeft = Offset(0f, y - 3.dp.toPx()), size = Size(size.width, 6.dp.toPx()), cornerRadius = CornerRadius(3.dp.toPx()))
        used.forEach { (a, b) ->
            val x0 = ((a - span.first) / len * size.width).coerceIn(0f, size.width)
            val x1 = ((b - span.first) / len * size.width).coerceIn(x0 + 2f, size.width)
            drawRoundRect(usedColor, topLeft = Offset(x0, y - 4.dp.toPx()), size = Size(x1 - x0, 8.dp.toPx()), cornerRadius = CornerRadius(2.dp.toPx()))
        }
        talking.forEach { b ->
            val x = ((b.atMillis - span.first) / len * size.width).coerceIn(0f, size.width)
            drawCircle(dot, 3.5.dp.toPx(), Offset(x, y))
            if (near != null && kotlin.math.abs(b.atMillis - near) <= 45_000) drawCircle(ring, 6.dp.toPx(), Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        }
    }
}
