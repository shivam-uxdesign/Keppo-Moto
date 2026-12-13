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
internal val SOUND_ITEM_TABS = listOf("Volume", "Audio FX", "Lower for voice", "Add")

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
    onCompare: (Boolean) -> Unit = {},
) {
    when (tab) {
        "Audio FX" -> { AudioFxTab(target, vm, s, plan, posMs, onCompare, act.seek, onNote); return }
        "Lower for voice" -> SoundCardBody("Lower for voice", plan, kinds, posMs, act)
        "Add" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardOption("Music or a sound from your phone", false, Modifier.fillMaxWidth(), onClick = onAddMusic)
            if (s.engineFiles.isNotEmpty() && plan.audio.none { it.kind == TrackKind.ENGINE }) {
                CardOption("Engine sound from the second mic", false, Modifier.fillMaxWidth()) { vm.addEngine() }
            }
            Text("A clip's own sound: select the clip, then Split sound. It can then run past its cut.", style = RtType.caption, color = RtColors.TextSecondary)
        }
        else -> VolumeTab(target, vm, s, plan, posMs)
    }
    if (target == null && tab != "Lower for voice" && tab != "Add") {
        Text("Tap a sound on the timeline: a clip, a song, the engine or a voice-over.", style = RtType.caption, color = RtColors.TextSecondary)
    }
    // Reel-wide voice and engine lines from before: they still play; they can go, not be edited.
    val olderFades = (plan.sound.fadeIn + plan.sound.fadeOut).filter { (k, v) -> k != TrackKind.MUSIC && v > 0 }
    if (tab == "Volume" && (plan.sound.lines.values.any { it.isNotEmpty() } || olderFades.isNotEmpty())) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Older Reel-wide lines and fades still play", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
            Text(
                "Remove", style = RtType.button, color = RtColors.Primary,
                modifier = Modifier.wrapContentWidth().clickableText {
                    act.setShape("Remove older lines and fades") { sh -> sh.copy(lines = emptyMap(), fadeIn = sh.fadeIn.filterKeys { it == TrackKind.MUSIC }, fadeOut = sh.fadeOut.filterKeys { it == TrackKind.MUSIC }) }
                    onNote("Older lines and fades removed")
                },
            )
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
                "clip-$i", c.curve, c.durMs, { t -> c.volume * VolumeCurve.at(c.curve, t) * SoundLines.edge(t, c.durMs, c.fadeInMs, c.fadeOutMs) }, posMs - clipStart,
                onAdd = { at, level -> vm.change("Volume point") { TimelineEdits.addClipPoint(it, i, at, level) } },
                onMove = { k, at, level -> vm.drag { TimelineEdits.moveClipPoint(it, i, k, at, level) } },
                onMoveEnd = { vm.endDrag("Volume point") },
                onDelete = { k -> vm.change("Delete point") { TimelineEdits.deleteClipPoint(it, i, k) } },
                onEase = { k, e -> vm.change("Ease: ${e.label}") { TimelineEdits.easeClipPoint(it, i, k, e) } },
                fades = c.fadeInMs to c.fadeOutMs,
                onFade = { fi, fo -> vm.drag { p -> p.copy(segments = p.segments.mapIndexed { k, sg -> if (k == i && sg is ClipSegment) sg.copy(fadeInMs = fi, fadeOutMs = fo) else sg }) } },
                onFadeEnd = { vm.endDrag("Fade") },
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
                onFade = { fi, fo -> vm.drag { TrackEdits.fade(it, a.id, fi, fo) } },
                onFadeEnd = { vm.endDrag("Fade") },
            )
            if (a.fadeInMs > 0 || a.fadeOutMs > 0) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FadeShape.entries.forEach { sh -> CardOption(sh.label, a.fadeShape == sh, Modifier.width(96.dp)) { vm.change("Fade shape") { TrackEdits.fadeShape(it, a.id, sh) } } }
            }
        }
        is SoundTarget.Take -> {
            val t = s.takes.getOrNull(target.index) ?: return
            val f = t.file.name
            val ts = plan.sound.takes[f] ?: TakeSound()
            fun drag(g: (TakeSound) -> TakeSound) = vm.drag { p -> p.copy(sound = SoundLines.editTake(p.sound, f, g)) }
            fun set(label: String, g: (TakeSound) -> TakeSound) = vm.change(label) { p -> p.copy(sound = SoundLines.editTake(p.sound, f, g)) }
            Level(ts.level, onChange = { v -> drag { it.copy(level = v) } }, onEnd = { vm.endDrag("Volume") })
            MuteRow(ts.level == 0f) { m -> set(if (m) "Mute" else "Unmute") { it.copy(level = if (m) 0f else 1f) } }
            VolumeLinePanel(
                "take-$f", ts.curve, t.durMs, { ms -> SoundLines.take(ts, ms, t.durMs) }, posMs - t.startMs,
                onAdd = { at, level -> set("Volume point") { it.copy(curve = SoundLines.addTo(it.curve, at, level)) } },
                onMove = { k, at, level -> drag { it.copy(curve = SoundLines.moveIn(it.curve, k, at, level)) } },
                onMoveEnd = { vm.endDrag("Volume point") },
                onDelete = { k -> set("Delete point") { it.copy(curve = SoundLines.deleteIn(it.curve, k)) } },
                onEase = { k, e -> set("Ease: ${e.label}") { it.copy(curve = SoundLines.easeIn(it.curve, k, e)) } },
                fades = ts.fadeInMs to ts.fadeOutMs,
                onFade = { fi, fo -> drag { it.copy(fadeInMs = fi, fadeOutMs = fo) } },
                onFadeEnd = { vm.endDrag("Fade") },
            )
        }
        SoundTarget.Music -> {
            val k = TrackKind.MUSIC
            val total = plan.totalMs
            fun dragLine(g: (List<VolumePoint>) -> List<VolumePoint>) = vm.drag { p -> p.copy(sound = p.sound.copy(musicLine = g(p.sound.musicLine))) }
            fun setLine(label: String, g: (List<VolumePoint>) -> List<VolumePoint>) = vm.change(label) { p -> p.copy(sound = p.sound.copy(musicLine = g(p.sound.musicLine))) }
            Level(plan.mix.volume(k), onChange = { v -> vm.drag { p -> p.copy(mix = SoundLines.volume(p.mix, setOf(k), v)) } }, onEnd = { vm.endDrag("Volume") })
            MuteRow(plan.mix.volume(k) == 0f) { m -> vm.change(if (m) "Mute" else "Unmute") { p -> p.copy(mix = SoundLines.volume(p.mix, setOf(k), if (m) 0f else 1f)) } }
            val fi = plan.sound.fadeIn[k] ?: 0L
            val fo = plan.sound.fadeOut[k] ?: 0L
            VolumeLinePanel(
                "music", plan.sound.musicLine, total, { ms -> VolumeCurve.at(plan.sound.musicLine, ms) * SoundLines.edge(ms, total, fi, fo) }, posMs,
                onAdd = { at, level -> setLine("Volume point") { SoundLines.addTo(it, at, level) } },
                onMove = { i, at, level -> dragLine { SoundLines.moveIn(it, i, at, level) } },
                onMoveEnd = { vm.endDrag("Volume point") },
                onDelete = { i -> setLine("Delete point") { SoundLines.deleteIn(it, i) } },
                onEase = { i, e -> setLine("Ease: ${e.label}") { SoundLines.easeIn(it, i, e) } },
                fades = fi to fo,
                onFade = { a, b -> vm.drag { p -> p.copy(sound = SoundLines.fades(p.sound, setOf(k), a, b)) } },
                onFadeEnd = { vm.endDrag("Fade") },
            )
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
