package com.ridetrack.app.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
        val list = if (what == AddWhat.LAYER) vm.insertable() + vm.layerable() else vm.insertable()
        list.distinctBy { it.id }.filter { find.isBlank() || ClipSearch.matches(find, it.lines.joinToString(" ") { l -> l.text }) }.take(50).forEach { b ->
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
