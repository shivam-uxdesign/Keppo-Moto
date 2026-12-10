package com.ridetrack.app.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val CUTOUT_TABS = listOf("Cutout", "Background")

/** Finding the rider on a clip: working (with how far), or a note on how it went. */
internal data class CutoutWork(val working: Boolean, val progress: Float = 0f, val note: String? = null)

internal class CutoutActions(
    /** Changes this clip's cutout (null = none) as one undo step. */
    val set: (label: String, f: (Cutout?) -> Cutout?) -> Unit,
    /** The same on every clip. */
    val setAll: (label: String, f: (Cutout?) -> Cutout?) -> Unit,
    /** Find what's in front on this clip. */
    val find: () -> Unit,
    /** Close the card and carry on editing while the cutout is found. */
    val keepEditing: () -> Unit,
)

/** How many clips can have a cutout, and how many have one. */
internal data class CutoutCount(val clips: Int, val withCut: Int)

private val CUT_COLOURS = listOf(0xFF14161A.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2B544.toInt(), 0xFF2563EB.toInt(), 0xFF16A34A.toInt(), 0xFFDC2626.toInt(), 0xFF7C3AED.toInt())

@Composable
internal fun CutoutCardBody(
    tab: String,
    cut: Cutout?,
    work: CutoutWork?,
    /** The rider has been found on this clip (its masks are made). */
    ready: Boolean,
    act: CutoutActions,
    /** The clip's picture and the rider's mask, for the pictures here (null while they load). */
    still: EditorThumbs.CutStill? = null,
    count: CutoutCount = CutoutCount(1, if (cut != null) 1 else 0),
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            cut == null -> Start(act)
            // Still finding the rider: only how it's going (the choices come once it's done).
            !ready -> Finding(still, work, act)
            tab == "Cutout" -> {
                Status(still)
                EdgeControl(cut, act)
                // The other clips, and taking it off this one.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (count.withCut < count.clips) Quiet("Cut out every clip") { act.setAll("Cutout on every clip") { c -> c ?: cut.copy(hidden = false) } }
                    if (count.withCut > 1) Quiet("Remove from every clip", danger = true) { act.setAll("Cutouts off") { null } }
                    if (count.withCut <= 1) Quiet("Remove cutout", danger = true) { act.set("Cutout off") { null } }
                }
                Text("To put things behind you, drag their row below the Cutout row on the timeline.", style = RtType.caption, color = RtColors.TextTertiary)
            }
            else -> {
                val looks by produceState<Map<CutoutBg, ImageBitmap>>(emptyMap(), still, cut.colour) {
                    val st = still ?: return@produceState
                    value = withContext(Dispatchers.Default) { CutoutBg.entries.associateWith { b -> EditorThumbs.look(st, b, cut.colour).asImageBitmap() } }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CutoutBg.entries.forEach { b -> PictureTile(b.label, looks[b], cut.bg == b) { act.set("Background: ${b.label}") { c -> c?.copy(bg = b) } } }
                }
                if (cut.bg == CutoutBg.COLOUR) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CUT_COLOURS.forEach { k ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(Color(k))
                                .border(if (cut.colour == k) 3.dp else 1.dp, if (cut.colour == k) RtColors.Primary else RtColors.Hairline, CircleShape)
                                .clickable(role = Role.RadioButton) { act.set("Background colour") { c -> c?.copy(colour = k) } },
                        )
                    }
                }
                if (count.withCut > 1) Quiet("Use this background on every clip") { act.setAll("Background on every clip") { c -> c?.copy(bg = cut.bg, colour = cut.colour) } }
            }
        }
    }
}

/**
 * Finding the rider: a picture of the clip with a sweep over it, how far, and a way back to
 * editing (it carries on; the timeline's Cutout block shows how far).
 */
@Composable
private fun Finding(still: EditorThumbs.CutStill?, work: CutoutWork?, act: CutoutActions) {
    val frame = remember(still) { still?.frame?.asImageBitmap() }
    val failed = work != null && !work.working && work.note != null && work.note != "Found it."
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(96.dp, 150.dp).clip(RoundedCornerShape(10.dp)).background(Checks), contentAlignment = Alignment.Center) {
            if (frame != null) Image(frame, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize(), alpha = 0.6f)
            if (!failed) {
                // A slow sweep down the picture while it works.
                val sweep by androidx.compose.animation.core.rememberInfiniteTransition(label = "sweep").animateFloat(
                    0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1400), androidx.compose.animation.core.RepeatMode.Reverse), label = "sweepY",
                )
                val glow = RtColors.Primary.copy(alpha = 0.45f)
                Box(Modifier.matchParentSize().drawBehind {
                    val y = sweep * size.height
                    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, glow, Color.Transparent), y - 40f, y + 40f))
                })
            }
            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(36.dp))
        }
        if (failed) {
            Text(work!!.note!!, style = RtType.body, color = RtColors.TextPrimary, textAlign = TextAlign.Center)
            Quiet("Try again") { act.find() }
        } else {
            val p = work?.progress ?: 0f
            Text(if (p <= 0f) "Getting ready…" else "Finding you · ${(p * 100).toInt()}%", style = RtType.bodyStrong, color = RtColors.TextPrimary)
            LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth(0.7f), color = RtColors.Primary, trackColor = RtColors.Hairline, drawStopIndicator = {})
            Text("About 5 s for every second of clip, the first time. It carries on while you edit.", style = RtType.caption, color = RtColors.TextTertiary, textAlign = TextAlign.Center)
            Quiet("Keep editing") { act.keepEditing() }
        }
    }
}

/** No cutout on this clip yet: one clear way to make one. */
@Composable
private fun Start(act: CutoutActions) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RtColors.SurfaceRaised)
            .clickable(role = Role.Button) { act.set("Cutout on") { c -> c ?: Cutout() }; act.find() }
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Rounded.Person, contentDescription = null, tint = RtColors.Primary, modifier = Modifier.size(32.dp))
        Text("Cut out what's in front", style = RtType.button, color = RtColors.TextPrimary)
        Text("You, the bike, anything close to the camera. Then change what's behind, or put text behind you.", style = RtType.caption, color = RtColors.TextSecondary, textAlign = TextAlign.Center)
    }
}

/** The rider as found. */
@Composable
private fun Status(still: EditorThumbs.CutStill?) {
    val rider = remember(still) { still?.let { EditorThumbs.rider(it).asImageBitmap() } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(56.dp, 72.dp).clip(RoundedCornerShape(8.dp)).background(Checks), contentAlignment = Alignment.Center) {
            if (rider != null && still?.mask != null) Image(rider, contentDescription = "What's cut out", contentScale = ContentScale.Fit, modifier = Modifier.padding(4.dp))
            else Icon(Icons.Rounded.Person, contentDescription = null, tint = RtColors.TextTertiary)
        }
        Text("You're cut out. Change the background, or move rows behind you on the timeline.", style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
    }
}

/** How sharp the outline is: a word for where it is now, and the slider under it. */
@Composable
private fun EdgeControl(cut: Cutout, act: CutoutActions) {
    var soft by remember(cut.soft) { mutableFloatStateOf(cut.soft) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Edge", style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
            Text(when { soft < 0.2f -> "Sharp"; soft > 0.75f -> "Soft"; else -> "A little soft" }, style = RtType.caption, color = RtColors.TextSecondary)
        }
        Slider(
            soft, { soft = it }, Modifier.fillMaxWidth(),
            onValueChangeFinished = { act.set("Edge") { c -> c?.copy(soft = soft) } },
            colors = studioSlider(),
        )
    }
}

/** A choice shown as a picture with its name under it; lit when on. */
@Composable
internal fun PictureTile(label: String, picture: ImageBitmap?, on: Boolean, modifier: Modifier = Modifier, width: Int = 72, height: Int = 114, onClick: () -> Unit) {
    Column(
        modifier.width(width.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.RadioButton, onClickLabel = label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(width.dp, height.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2F36))
                .border(if (on) 2.dp else 1.dp, if (on) RtColors.Primary else RtColors.Hairline, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (picture != null) Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(width.dp, height.dp).clip(RoundedCornerShape(8.dp)))
        }
        Text(label, style = RtType.caption, color = if (on) RtColors.TextPrimary else RtColors.TextSecondary, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

/** A secondary action: an outlined button (the card's main choices are tiles; on/off are switches). */
@Composable
internal fun Quiet(label: String, danger: Boolean = false, onClick: () -> Unit) {
    val ink = if (danger) RtColors.Error else RtColors.TextPrimary
    Text(
        label, style = RtType.button, color = ink, maxLines = 1,
        modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, if (danger) RtColors.Error.copy(alpha = 0.6f) else RtColors.Outline, RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp, horizontal = 14.dp),
    )
}

private val Checks = Color(0xFF23272E)
