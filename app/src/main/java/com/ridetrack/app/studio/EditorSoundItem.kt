package com.ridetrack.app.studio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import java.util.Locale
import kotlin.math.roundToInt

/** The Sound card's tabs: it works on one sound (the one selected on the timeline). */
internal val SOUND_ITEM_TABS = listOf("Volume", "Fades", "Ducking", "Add")

/** The one sound the Sound card is on. */
internal sealed interface SoundTarget {
    /** A clip's own sound. */
    data class Clip(val index: Int) : SoundTarget
    /** A sound on its own row: a song, a moved clip sound, the engine. */
    data class Item(val id: String) : SoundTarget
    /** A voice-over take. */
    data class Take(val index: Int) : SoundTarget
    /** The Reel's music track. */
    data object Music : SoundTarget
}

/** The sound a timeline selection stands for; null when it isn't a sound. */
internal fun soundTargetOf(p: TimelinePick?, plan: StudioPlan): SoundTarget? = when (p) {
    is TimelinePick.Clip -> (plan.segments.getOrNull(p.index) as? ClipSegment)?.takeIf { it.still == null && !it.tail }?.let { SoundTarget.Clip(p.index) }
    is TimelinePick.Audio -> SoundTarget.Item(p.id)
    is TimelinePick.Take -> SoundTarget.Take(p.index)
    TimelinePick.Music -> SoundTarget.Music
    else -> null
}

/** The card's title for [t]: "Sound · clip 2". */
internal fun soundTitle(t: SoundTarget?, plan: StudioPlan): String = when (t) {
    null -> "Sound"
    is SoundTarget.Clip -> "Sound · clip ${plan.segments.take(t.index + 1).count { it is ClipSegment && !it.tail }}"
    is SoundTarget.Item -> "Sound · " + when (plan.audio.firstOrNull { it.id == t.id }?.kind) {
        TrackKind.ENGINE -> "engine"
        TrackKind.MUSIC -> plan.audio.firstOrNull { it.id == t.id }?.name ?: "song"
        else -> "moved sound"
    }
    is SoundTarget.Take -> "Sound · voice-over ${t.index + 1}"
    SoundTarget.Music -> "Sound · music"
}

private fun secs(ms: Long) = String.format(Locale.US, "%.1f s", ms / 1000f)

/**
 * The Sound card's body for one sound. Volume: its level, mute and its own volume line (clips
 * and sounds on their own rows). Fades: at its own edges (a sound on its own row), or at the
 * Reel's start and end (clip sound, voice-over, music: they run the whole Reel). Ducking is for
 * the whole Reel. Add brings in more sound.
 */
@Composable
internal fun SoundItemBody(
    tab: String,
    target: SoundTarget?,
    vm: StudioViewModel,
    s: StudioState,
    plan: StudioPlan,
    posMs: Long,
    kinds: List<TrackKind>,
    act: SoundActions,
    onAddMusic: () -> Unit,
    onNote: (String) -> Unit,
) {
    when (tab) {
        "Ducking" -> SoundCardBody("Ducking", plan, kinds, posMs, act)
        "Add" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardOption("Music or a sound from your phone", false, Modifier.fillMaxWidth(), onClick = onAddMusic)
            if (s.engineFiles.isNotEmpty() && plan.audio.none { it.kind == TrackKind.ENGINE }) {
                CardOption("Engine sound from the second mic", false, Modifier.fillMaxWidth()) { vm.addEngine() }
            }
            Text("A clip's own sound: select the clip, then Detach sound. It can then run past its cut.", style = RtType.caption, color = RtColors.TextSecondary)
        }
        "Fades" -> FadesTab(target, vm, plan, act)
        else -> VolumeTab(target, vm, s, plan, posMs)
    }
    if (target == null && tab != "Ducking" && tab != "Add") {
        Text("Tap a sound on the timeline: a clip, a song, the engine or a voice-over.", style = RtType.caption, color = RtColors.TextSecondary)
    }
    // Reel-wide voice and engine lines from before: they still play; they can go, not be edited.
    if (tab == "Volume" && plan.sound.lines.values.any { it.isNotEmpty() }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Older Reel-wide voice and engine lines still play", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
            Text(
                "Remove", style = RtType.button, color = RtColors.Primary,
                modifier = Modifier.wrapContentWidth().clickableText { act.setShape("Remove older lines") { it.copy(lines = emptyMap()) }; onNote("Older lines removed") },
            )
        }
    }
}

@Composable
private fun VolumeTab(target: SoundTarget?, vm: StudioViewModel, s: StudioState, plan: StudioPlan, posMs: Long) {
    when (target) {
        null -> Unit
        is SoundTarget.Clip -> {
            val i = target.index
            val c = plan.segments.getOrNull(i) as? ClipSegment ?: return
            val clipStart = plan.startOf(i)
            Level(c.volume, onChange = { v -> vm.drag { TimelineEdits.volume(it, i, v) } }, onEnd = { vm.endDrag("Sound") })
            MuteRow(c.volume == 0f) { m -> vm.change(if (m) "Mute" else "Unmute") { TimelineEdits.volume(it, i, if (m) 0f else 1f) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Clean up voice", style = RtType.body, color = RtColors.TextPrimary)
                    Text("Less wind and engine under what you say, on every clip", style = RtType.caption, color = RtColors.TextSecondary)
                }
                Switch(plan.mix.cleanVoice, onCheckedChange = { on -> vm.change("Clean voice") { TrackEdits.cleanVoice(it, on) } }, colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary))
            }
            VolumeLinePanel(
                "clip-$i", c.curve, c.durMs, { t -> c.volume * VolumeCurve.at(c.curve, t) }, posMs - clipStart,
                onAdd = { at, level -> vm.change("Volume point") { TimelineEdits.addClipPoint(it, i, at, level) } },
                onMove = { k, at, level -> vm.drag { TimelineEdits.moveClipPoint(it, i, k, at, level) } },
                onMoveEnd = { vm.endDrag("Volume point") },
                onDelete = { k -> vm.change("Delete point") { TimelineEdits.deleteClipPoint(it, i, k) } },
                onEase = { k, e -> vm.change("Ease: ${e.label}") { TimelineEdits.easeClipPoint(it, i, k, e) } },
            )
        }
        is SoundTarget.Item -> {
            val a = plan.audio.firstOrNull { it.id == target.id } ?: return
            Level(a.volume, onChange = { v -> vm.drag { TrackEdits.audioVolume(it, a.id, v) } }, onEnd = { vm.endDrag("Volume") })
            MuteRow(a.volume == 0f) { m -> vm.change(if (m) "Mute" else "Unmute") { TrackEdits.audioVolume(it, a.id, if (m) 0f else 1f) } }
            VolumeLinePanel(
                a,
                playheadMs = posMs - a.startMs,
                onAdd = { at, level -> vm.change("Volume point") { TrackEdits.addVolumePoint(it, a.id, at, level, Ease.SMOOTH) } },
                onMove = { k, at, level -> vm.drag { TrackEdits.moveVolumePoint(it, a.id, k, at, level) } },
                onMoveEnd = { vm.endDrag("Volume point") },
                onDelete = { k -> vm.change("Delete point") { TrackEdits.deleteVolumePoint(it, a.id, k) } },
                onEase = { k, e -> vm.change("Ease: ${e.label}") { TrackEdits.easePoint(it, a.id, k, e) } },
            )
        }
        is SoundTarget.Take, SoundTarget.Music -> {
            val k = if (target is SoundTarget.Take) TrackKind.VOICE_OVER else TrackKind.MUSIC
            Level(plan.mix.volume(k), onChange = { v -> vm.drag { p -> p.copy(mix = SoundLines.volume(p.mix, setOf(k), v)) } }, onEnd = { vm.endDrag("Volume") })
            MuteRow(plan.mix.volume(k) == 0f) { m -> vm.change(if (m) "Mute" else "Unmute") { p -> p.copy(mix = SoundLines.volume(p.mix, setOf(k), if (m) 0f else 1f)) } }
            Text(
                if (target is SoundTarget.Take) "The level is the same for every voice-over take (${s.takes.size})." else "The music's level for the whole Reel.",
                style = RtType.caption, color = RtColors.TextTertiary,
            )
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FadesTab(target: SoundTarget?, vm: StudioViewModel, plan: StudioPlan, act: SoundActions) {
    when (target) {
        null -> Unit
        is SoundTarget.Item -> {
            val a = plan.audio.firstOrNull { it.id == target.id } ?: return
            Text("At this sound's own start and end", style = RtType.caption, color = RtColors.TextSecondary)
            Text("Fade in", style = RtType.caption, color = RtColors.TextSecondary)
            PrecisionDial(a.fadeInMs / 1000f, 0f..3f, 0.01f, { secs((it * 1000).toLong()) }, snaps = listOf(0f, 1f), onChange = { x -> vm.drag { TrackEdits.fade(it, a.id, (x * 1000).toLong(), a.fadeOutMs) } }, onEnd = { vm.endDrag("Fade in") })
            Text("Fade out", style = RtType.caption, color = RtColors.TextSecondary)
            PrecisionDial(a.fadeOutMs / 1000f, 0f..3f, 0.01f, { secs((it * 1000).toLong()) }, snaps = listOf(0f, 1f), onChange = { x -> vm.drag { TrackEdits.fade(it, a.id, a.fadeInMs, (x * 1000).toLong()) } }, onEnd = { vm.endDrag("Fade out") })
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FadeShape.entries.forEach { sh -> CardOption(sh.label, a.fadeShape == sh, Modifier.width(96.dp)) { vm.change("Fade shape") { TrackEdits.fadeShape(it, a.id, sh) } } }
            }
        }
        else -> {
            val k = when (target) { is SoundTarget.Take -> TrackKind.VOICE_OVER; SoundTarget.Music -> TrackKind.MUSIC; else -> TrackKind.CLIPS }
            val shape = plan.sound
            Text("${k.label} runs the whole Reel: it fades at the Reel's start and end", style = RtType.caption, color = RtColors.TextSecondary)
            Text("Fade in", style = RtType.caption, color = RtColors.TextSecondary)
            PrecisionDial((shape.fadeIn[k] ?: 0L) / 1000f, 0f..5f, 0.01f, { secs((it * 1000).toLong()) }, snaps = listOf(0f, 1f), onChange = { x -> act.dragShape { s -> s.copy(fadeIn = s.fadeIn + (k to (x * 1000).toLong())) } }, onEnd = { act.end("Fade in") })
            Text("Fade out", style = RtType.caption, color = RtColors.TextSecondary)
            PrecisionDial((shape.fadeOut[k] ?: 0L) / 1000f, 0f..5f, 0.01f, { secs((it * 1000).toLong()) }, snaps = listOf(0f, 1f), onChange = { x -> act.dragShape { s -> s.copy(fadeOut = s.fadeOut + (k to (x * 1000).toLong())) } }, onEnd = { act.end("Fade out") })
        }
    }
}

@Composable
private fun Level(v: Float, onChange: (Float) -> Unit, onEnd: () -> Unit) {
    Text("Level", style = RtType.caption, color = RtColors.TextSecondary)
    PrecisionDial(v * 100f, 0f..150f, 0.25f, { "${it.roundToInt()}%" }, snaps = listOf(100f, 0f), onChange = { onChange(it / 100f) }, onEnd = onEnd)
}

@Composable
private fun MuteRow(muted: Boolean, onMute: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Mute", style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
        Switch(muted, onCheckedChange = onMute, colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary))
    }
}

private fun Modifier.clickableText(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)).then(Modifier.padding(horizontal = 8.dp, vertical = 10.dp))
