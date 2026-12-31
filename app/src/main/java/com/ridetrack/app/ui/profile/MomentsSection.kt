package com.ridetrack.app.ui.profile

import androidx.compose.ui.draw.clip
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import com.ridetrack.app.moments.MicChoice
import com.ridetrack.app.moments.MicType
import com.ridetrack.app.moments.Microphones
import android.Manifest
import kotlin.math.roundToInt
import com.ridetrack.telemetry.moments.RollingBuffer
import com.ridetrack.app.moments.AudioEncoder
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.DisposableEffect
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ridetrack.app.BuildConfig
import com.ridetrack.app.data.MomentSettings
import com.ridetrack.app.data.PhotoInterval
import com.ridetrack.app.data.VideoQuality
import com.ridetrack.app.data.VoiceDial
import com.ridetrack.telemetry.moments.BackgroundLevel
import com.ridetrack.app.moments.SileroVad
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.rememberUpdatedState
import com.ridetrack.app.sensors.Permissions
import com.ridetrack.app.ui.components.Label
import com.ridetrack.app.ui.components.PrimaryButton
import com.ridetrack.app.ui.components.RtCard
import com.ridetrack.app.ui.components.SectionHeader
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtDimens
import com.ridetrack.app.ui.theme.RtType
import java.util.Locale

/** Moments' sub-pages: rarely changed settings, one tap deeper. */
enum class MomentsSub(val title: String) {
    WHAT("What to film"),
    STORAGE("Storage"),
    MORE("More settings"),
}

/**
 * Opt-in background capture of clips and photos. One short screen of five rows; the rest is on
 * [MomentsSub] pages, and the explanations are in the "How Moments works" sheet ([showHow]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MomentsSection(
    s: ProfileUiState,
    vm: ProfileViewModel,
    showHeader: Boolean = true,
    sub: MomentsSub? = null,
    onSub: (MomentsSub?) -> Unit = {},
    showHow: Boolean = false,
    onHowDismiss: () -> Unit = {},
    /** Mics, talking and captions live on You › Settings › Sound. */
    onOpenSound: () -> Unit = {},
) {
    val context = LocalContext.current
    val m = s.settings.moments
    var explain by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var testQueued by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshMomentsStorage() }
    val editable = !s.rideActive

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val camera = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (camera) vm.setMoments(m.copy(enabled = true)) else denied = true
    }

    if (showHeader) SectionHeader("Moments")
    // While riding, one banner instead of a note on every row.
    if (s.rideActive) {
        Text(
            "Settings are locked while riding. The voice sensitivity can still be tuned (More settings).",
            style = RtType.caption,
            color = RtColors.Warning,
            modifier = Modifier.fillMaxWidth().background(RtColors.Warning.copy(alpha = 0.12f), RoundedCornerShape(10.dp)).padding(10.dp),
        )
        Spacer(Modifier.height(RtDimens.sm))
    }
    when (sub) {
        null -> RtCard {
            val mic = MicChoice.decode(m.mic)
            ToggleRow(
                "Capture moments",
                if (m.enabled) "${m.clipSeconds} s clips · ${if (mic.type == MicType.AUTO) "best mic connected" else mic.label}" else "Off",
                m.enabled,
                onChange = { on -> if (!on) vm.setMoments(m.copy(enabled = false)) else explain = true },
                enabled = editable,
            )
            if (m.enabled) {
                Divider()
                SubRow("What to film", whatSummary(m)) { onSub(MomentsSub.WHAT) }
                Divider()
                SubRow("Sound", soundSummary(m)) { onOpenSound() }
            }
            Divider()
            SubRow("Storage", "${formatBytes(s.momentsBytes)} · Manage") { onSub(MomentsSub.STORAGE) }
            if (m.enabled) {
                Divider()
                SubRow("More settings", "Clip length, photos, video quality") { onSub(MomentsSub.MORE) }
            }
            if (BuildConfig.DEBUG && s.rideActive && vm.canTestClip) {
                // Beta: checks the whole clip path in ~15 s (camera → buffer → MP4 → ride page).
                TextButton(onClick = {
                    vm.testClip()
                    testQueued = true
                }, enabled = !testQueued) {
                    Text(if (testQueued) "Test clip queued: check the ride page after it ends" else "Save a test clip now (beta)", color = RtColors.Primary)
                }
            }
        }
        MomentsSub.WHAT -> RtCard {
            ToggleRow("Hard braking", "${brakeWord(m.brakeG)} or harder (${gText(m.brakeG)})", m.braking, { vm.setMoments(m.copy(braking = it)) }, enabled = editable)
            if (m.braking) ValueMenu("Strength", BRAKE_WORDS, nearest(BRAKE_WORDS, m.brakeG), ::brakeWord, editable) { vm.setMoments(m.copy(brakeG = it)) }
            Divider()
            ToggleRow("Strong acceleration", "${accelWord(m.accelG)} or harder (${gText(m.accelG)})", m.acceleration, { vm.setMoments(m.copy(acceleration = it)) }, enabled = editable)
            if (m.acceleration) ValueMenu("Strength", ACCEL_WORDS, nearest(ACCEL_WORDS, m.accelG), ::accelWord, editable) { vm.setMoments(m.copy(accelG = it)) }
            Divider()
            ToggleRow("Deep lean", "Past ${m.leanDeg}° · needs a calibrated mount", m.lean, { vm.setMoments(m.copy(lean = it)) }, enabled = editable)
            if (m.lean) ValueMenu("Angle", MomentSettings.LEAN_CHOICES, m.leanDeg, { "$it°" }, editable) { vm.setMoments(m.copy(leanDeg = it)) }
            Divider()
            ToggleRow("Held lean", "A lean of ${(m.leanDeg * com.ridetrack.telemetry.processing.RideFeats.HOLD_SHARE).toInt()}°+ held 3 s through a bend, shown on the ride and in Studio", m.heldLean, { vm.setMoments(m.copy(heldLean = it)) })
            Divider()
            ToggleRow("When I speak", "From 10 s before you talk until 5 s after", m.voice, { vm.setMoments(m.copy(voice = it)) })
            if (m.twoMics) {
                Divider()
                ToggleRow("Revs and exhaust pops", "From the engine mic (two mics). Studio can open a piece on one.", m.engineMoments, { vm.setMoments(m.copy(engineMoments = it)) }, enabled = editable)
            }
        }
        MomentsSub.STORAGE -> RtCard {
            var reels by remember { mutableStateOf<Long?>(null) }
            val store = com.ridetrack.app.ui.appContainer().reels
            LaunchedEffect(Unit) { reels = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.bytes() } }
            InfoRow("Moments", formatBytes(s.momentsBytes))
            InfoRow("Reels", formatBytes(reels))
            Text("Kept on this phone; nothing is deleted automatically.", style = RtType.caption, color = RtColors.TextTertiary)
            val nav = com.ridetrack.app.ui.nav.LocalNavigate.current
            TextButton(onClick = { nav(com.ridetrack.app.ui.nav.Routes.REELS) }) { Text("Manage Reels", color = RtColors.Primary) }
            if ((s.momentsBytes ?: 0) > 0) {
                TextButton(onClick = { confirmDelete = true }, enabled = editable) { Text("Delete all moments", color = RtColors.Error) }
            }
        }
        MomentsSub.MORE -> RtCard {
            ValueMenu("Clip length", MomentSettings.CLIP_CHOICES, m.clipSeconds, { "$it s before & after" }, editable) { vm.setMoments(m.copy(clipSeconds = it)) }
            Divider()
            ValueMenu("Photos", PhotoInterval.entries, m.photos, { if (it == PhotoInterval.OFF) it.label else "Every ${it.label}" }, editable) { vm.setMoments(m.copy(photos = it)) }
            Text("Plus one photo at each stop longer than a minute.", style = RtType.caption, color = RtColors.TextTertiary)
            Divider()
            ValueMenu("Video quality", VideoQuality.entries, m.quality, { it.label }, editable) { vm.setMoments(m.copy(quality = it)) }
            // Both cameras: only on phones that can film with the back and front cameras together.
            // Switchable during a ride (the cameras restart; a video being filmed finishes first).
            val context = androidx.compose.ui.platform.LocalContext.current
            if (remember { com.ridetrack.app.moments.DualSupport.supported(context) }) {
                Divider()
                ToggleRow(
                    "Both cameras",
                    if (m.bothCameras) "Every clip and photo from the back and front cameras. Choose the layout when you watch." else "Film the road and you together",
                    m.bothCameras,
                    { vm.setMoments(m.copy(bothCameras = it)) },
                )
                val hub by com.ridetrack.app.ui.appContainer().momentsHub.state.collectAsStateWithLifecycle()
                if (s.rideActive && m.bothCameras && hub.bothCamerasFailed) {
                    Text("This ride films with one camera: the phone couldn't run both. Switch off and on to try again.", style = RtType.caption, color = RtColors.Warning)
                }
            }
        }
    }

    if (showHow) MomentsExplainer(onContinue = null, onDismiss = onHowDismiss)
    if (explain) {
        MomentsExplainer(
            onContinue = {
                explain = false
                permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
            },
            onDismiss = { explain = false },
        )
    }
    if (denied) {
        AlertDialog(
            onDismissRequest = { denied = false },
            title = { Text("Camera access is off") },
            text = { Text("Moments needs the camera. You can allow it in Settings; sound also needs the microphone.") },
            confirmButton = {
                TextButton(onClick = {
                    denied = false
                    Permissions.openAppSettings(context)
                }) { Text("Open settings") }
            },
            dismissButton = { TextButton(onClick = { denied = false }) { Text("Not now") } },
            containerColor = RtColors.SurfaceRaised,
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete all moments?") },
            text = { Text("Every clip and photo from all rides moves to Recently deleted, where you can restore them for 30 days. Rides themselves are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteAllMoments()
                }) { Text("Delete", color = RtColors.Error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            containerColor = RtColors.SurfaceRaised,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MomentsExplainer(onContinue: (() -> Unit)?, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = RtColors.SurfaceRaised,
    ) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(RtDimens.md),
        ) {
            Text("How Moments works", style = RtType.headline, color = RtColors.TextPrimary)
            Bullet("During a ride, the selfie camera and microphone keep the last few seconds in memory. Nothing is saved unless something happens.")
            Bullet("On hard braking, strong acceleration or a deep lean, the seconds before and after are saved as a clip. You choose how strong each one must be, and how often a photo is taken.")
            Bullet("No camera screen opens. The ride screen and pop-up show a small CAM dot, and REC while a moment is saved. Android also shows its green camera dot.")
            Bullet("Clips stay on this phone (about 12 MB each at 720p) until you delete them. It uses more battery, and the phone may get warm on the mount; Moments pauses itself if it gets hot.")
            Bullet("Film when I speak starts a clip when you talk (a voice, not horns or engines). Write down what I say turns your words into text with Gemini after the ride.")
            Bullet("While filming your own video from the pop-up, the flip button switches to the back camera for the road ahead.")
            if (onContinue != null) PrimaryButton("Continue", onContinue, large = true)
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(bottom = RtDimens.md)) {
                Text(if (onContinue != null) "Not now" else "Close", style = RtType.button, color = RtColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Text("•  $text", style = RtType.body, color = RtColors.TextSecondary)
}

@Composable
private fun Pick(text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(text) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = RtColors.Primary.copy(alpha = 0.18f),
            selectedLabelColor = RtColors.Primary,
            labelColor = RtColors.TextSecondary,
        ),
    )
}

internal fun formatBytes(b: Long?): String = when {
    b == null -> "…"
    b < 1_000_000 -> "none"
    b < 1_000_000_000 -> "${b / 1_000_000} MB"
    else -> String.format(Locale.US, "%.1f GB", b / 1e9)
}

private fun whatSummary(m: MomentSettings): String =
    listOfNotNull("Braking".takeIf { m.braking }, "acceleration".takeIf { m.acceleration }, "lean".takeIf { m.lean }, "when I speak".takeIf { m.voice })
        .joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "Nothing yet" }

@Composable
private fun Divider() = HorizontalDivider(color = RtColors.Outline.copy(alpha = 0.6f))

/** A row that opens a sub-page. */
@Composable
private fun SubRow(title: String, summary: String, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = RtType.bodyStrong, color = RtColors.TextPrimary)
            Text(summary, style = RtType.caption, color = RtColors.TextSecondary)
        }
        androidx.compose.material3.Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = RtColors.TextTertiary)
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(title, style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
        Text(value, style = RtType.body, color = RtColors.TextSecondary)
    }
}

/** A setting with one value shown as a chip; tapping it opens a small menu of the choices. */
@Composable
private fun <T> ValueMenu(title: String, choices: List<T>, selected: T, label: (T) -> String, enabled: Boolean, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(title, style = RtType.body, color = if (enabled) RtColors.TextPrimary else RtColors.TextTertiary, modifier = Modifier.weight(1f))
        Box {
            Pick(label(selected) + "  ▾", true, enabled) { open = true }
            androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = RtColors.SurfaceRaised) {
                choices.forEach { c ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(label(c), color = if (c == selected) RtColors.Primary else RtColors.TextPrimary) },
                        onClick = { open = false; onPick(c) },
                    )
                }
            }
        }
    }
}

private fun gText(g: Double): String = String.format(java.util.Locale.US, "%.1f G", g)

/** The strengths in words (Firm, Hard, Very hard; Quick, Strong, Launch), each a G behind it. */
private val BRAKE_WORDS = com.ridetrack.telemetry.processing.BrakeLevel.entries.map { it.g }
private val ACCEL_WORDS = com.ridetrack.telemetry.processing.AccelLevel.entries.map { it.g }
private fun brakeWord(g: Double) = com.ridetrack.telemetry.processing.BrakeLevel.of(g).label
private fun accelWord(g: Double) = com.ridetrack.telemetry.processing.AccelLevel.of(g).label
/** A setting saved before the words (0.6 G…) shows as the word nearest it. */
private fun nearest(choices: List<Double>, g: Double) = choices.minBy { kotlin.math.abs(it - g) }

/** A row of chips for a trigger's strength; the lower the value, the more often it fires. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChoiceRow(choices: List<T>, selected: T, label: (T) -> String, enabled: Boolean, onPick: (T) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(RtDimens.xs),
        modifier = Modifier.padding(start = 4.dp, bottom = RtDimens.xs),
    ) {
        choices.forEach { c -> Pick(label(c), c == selected, enabled) { onPick(c) } }
    }
}

/**
 * Which microphone records clip audio. Automatic (the default) takes the best one connected:
 * a USB-C receiver (DJI Mic), then a wired mic, then the Bluetooth headset, then the phone.
 * A specific mic that isn't connected stays selected; rides use the phone mic until it's back.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MicPicker(saved: String?, enabled: Boolean, headsetAllowed: Boolean, onPick: (String?) -> Unit) {
    val context = LocalContext.current
    var scan by remember { mutableIntStateOf(0) }
    val btPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { scan++ }
    val available = remember(scan) { Microphones.available(context) }
    val current = MicChoice.decode(saved)
    val options = listOf(MicChoice.AUTO) + if (current in available || current.type == MicType.AUTO) available else available + current
    Label("Microphone")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(RtDimens.xs)) {
        options.forEach { choice ->
            val connected = choice.type == MicType.AUTO || choice in available
            Pick(if (connected) choice.label else "${choice.label} (not connected)", choice == current, enabled) {
                onPick(if (choice.type == MicType.AUTO) null else choice.encode())
            }
        }
        Pick("Look for mics", false, enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            ) {
                btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                scan++
            }
        }
    }
    Text(
        when (current.type) {
            MicType.AUTO -> if (headsetAllowed) {
                "Uses a USB-C mic (like the DJI receiver) when it's plugged in, else your Bluetooth headset, else the phone. " +
                    "A Bluetooth headset can't play music while its mic records, so plug in the USB-C mic to keep your music."
            } else {
                "Uses a USB-C mic (like the DJI receiver) when it's plugged in, else the phone. Never your Bluetooth headset, so your music keeps playing."
            }
            MicType.BLUETOOTH -> "Music on this headset stops while its mic is recording (Bluetooth can't do both). For music and recording together, use a USB-C mic."
            MicType.PHONE -> "Records from the phone's own mic, even when other mics are connected."
            else -> "Clips record from this mic while it's connected; otherwise the phone mic (never your headset, so your music keeps playing)."
        },
        style = RtType.caption,
        color = RtColors.TextSecondary,
    )
}

/**
 * The two-mic test: with the receiver plugged in, a level bar per transmitter, so the rider
 * sees which is the voice and which the engine (and swaps them), and whether they're really two.
 */
@Composable
private fun TwoMicTest(mic: String?, swapped: Boolean, onSwap: (Boolean) -> Unit) {
    val context = LocalContext.current
    var left by remember { mutableStateOf<Float?>(null) }
    var right by remember { mutableStateOf<Float?>(null) }
    var status by remember { mutableStateOf("") }
    val canListen = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val device = remember(mic) { Microphones.resolve(context, MicChoice.decode(mic), allowHeadset = false)?.takeIf { Microphones.typeOf(it) == MicType.USB } }
    DisposableEffect(device, canListen) {
        val meter = if (device != null && canListen) {
            runCatching {
                AudioEncoder(context, RollingBuffer(2_000_000L), device, twoMics = true, onChannels = { l, r -> left = l; right = r })
            }.getOrNull()
        } else {
            null
        }
        val check = Thread {
            while (meter != null && !Thread.currentThread().isInterrupted) {
                status = when {
                    !meter.recordingTwo -> "This receiver sends one channel: one mic."
                    !meter.twoKnown -> "Talk, then rev: listening…"
                    meter.twoDifferent -> "Two different mics: voice and engine are kept apart."
                    meter.twoMono -> "Both sides carry the same mic: the receiver is on Mono or Safety Track. Set it to Stereo so the engine mic is recorded on its own and voice at speed works."
                    else -> "Talk, then rev: listening…"
                }
                runCatching { Thread.sleep(400) }.onFailure { return@Thread }
            }
        }.apply { start() }
        onDispose {
            check.interrupt()
            meter?.release()
            left = null
            right = null
        }
    }
    // The last ride heard your voice on Mic 2 (set as Engine): offer the swap.
    var voiceOnMic2 by remember { mutableStateOf(com.ridetrack.app.moments.MicRolePrefs.voiceOnMic2(context)) }
    Column(Modifier.fillMaxWidth().padding(vertical = RtDimens.xs), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (voiceOnMic2) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RtColors.Warning.copy(alpha = 0.14f)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "On your last ride, your voice was heard on Mic 2, which is set as Engine. So engine noise was treated as your voice. Swap them so Mic 1 is your helmet.",
                    style = RtType.caption,
                    color = RtColors.TextPrimary,
                )
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Swap now", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) {
                        onSwap(!swapped)
                        com.ridetrack.app.moments.MicRolePrefs.setVoiceOnMic2(context, false)
                        voiceOnMic2 = false
                    }.padding(vertical = 4.dp))
                    Text("They're right", style = RtType.button, color = RtColors.TextSecondary, modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) {
                        com.ridetrack.app.moments.MicRolePrefs.setVoiceOnMic2(context, false)
                        voiceOnMic2 = false
                    }.padding(vertical = 4.dp))
                }
            }
        }
        when {
            !canListen -> Text("Allow the microphone to test the mics.", style = RtType.caption, color = RtColors.TextSecondary)
            device == null -> Text("Plug in the USB-C receiver to test the two mics.", style = RtType.caption, color = RtColors.TextSecondary)
            else -> {
                ChannelBar(if (swapped) "Engine" else "Voice", "Transmitter 1", left)
                ChannelBar(if (swapped) "Voice" else "Engine", "Transmitter 2", right)
                Text(status, style = RtType.caption, color = RtColors.TextSecondary)
                ToggleRow("Swap voice and engine", "If the bars move the wrong way round when you talk.", swapped, onSwap)
            }
        }
    }
}

/** The two mics as the ride is recording them: a bar each, and whether they're really two. */
@Composable
private fun RideTwoMics() {
    val two by com.ridetrack.app.ui.appContainer().momentsHub.twoMics.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().padding(vertical = RtDimens.xs), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val t = two
        if (t == null) {
            Text("Not recording from a two-channel receiver right now (phone mic, Bluetooth, or the camera is resting).", style = RtType.caption, color = RtColors.TextSecondary)
        } else {
            ChannelBar("Voice", "this ride", t.voiceDb)
            ChannelBar("Engine", "this ride", t.engineDb)
            Text(
                when (t.kind) {
                    com.ridetrack.app.moments.TwoMicKind.LISTENING -> "Talk, then rev: listening…"
                    com.ridetrack.app.moments.TwoMicKind.TWO -> "Two different mics: the engine sound is kept with each clip."
                    com.ridetrack.app.moments.TwoMicKind.MONO -> "Both sides carry the same mic: the receiver is on Mono or Safety Track. Set it to Stereo so the engine mic is recorded on its own and voice at speed works."
                },
                style = RtType.caption,
                color = RtColors.TextSecondary,
            )
        }
    }
}

private fun micSummary(m: com.ridetrack.app.data.MomentSettings): String {
    val mic = MicChoice.decode(m.mic)
    return (if (mic.type == MicType.AUTO) "Best mic connected" else mic.label) + if (m.twoMics) " · two mics (voice + engine)" else ""
}

@Composable
private fun ChannelBar(role: String, name: String, db: Float?) {
    Column {
        Text("$role · $name", style = RtType.caption, color = RtColors.TextPrimary)
        Box(Modifier.fillMaxWidth().height(8.dp).background(RtColors.Outline.copy(alpha = 0.5f), RoundedCornerShape(4.dp))) {
            // -60 dBFS (quiet) to 0 (loudest).
            val f = db?.let { ((it + 60f) / 60f).coerceIn(0f, 1f) } ?: 0f
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(RtColors.Primary, RoundedCornerShape(4.dp)))
        }
    }
}

/**
 * How far the mic is above the background noise right now, against the sensitivity margin,
 * and the sensitivity choice. During a ride the level comes from Moments; otherwise the
 * chosen mic is opened just while this is on screen, with the same background tracking and
 * 1.5 s rule as the ride, so "Films now" here means it would film on the bike.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceLevel(dial: Int, mic: String?, rideActive: Boolean, onDial: (Int) -> Unit) {
    val context = LocalContext.current
    val hub = com.ridetrack.app.ui.appContainer().momentsHub
    val rideLevel by hub.micLevel.collectAsStateWithLifecycle()
    val rideSpeaking by hub.speaking.collectAsStateWithLifecycle()
    var localLevel by remember { mutableStateOf<Float?>(null) }
    var localSpeaking by remember { mutableStateOf(false) }
    val shift by rememberUpdatedState(VoiceDial.shiftDb(dial))
    val canListen = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    DisposableEffect(rideActive, mic, canListen) {
        val background = BackgroundLevel()
        val gate = com.ridetrack.telemetry.moments.VoiceGate()
        val vad = if (!rideActive && canListen) SileroVad.load(context) else null
        val meter = if (!rideActive && canListen) {
            runCatching {
                val device = Microphones.resolve(context, MicChoice.decode(mic))
                AudioEncoder(context, RollingBuffer(2_000_000L), device, vad = vad, onLevel = { t, db, len, voice, whole, high, _ ->
                    val above = db - background.onLevel(t, db)
                    // The same check as on a ride, as if stopped (no speed off the bike).
                    localSpeaking = gate.onLevel(t, len, voice, com.ridetrack.telemetry.moments.VoiceGate.crispDb(high, whole), whole, null, shift)
                    localLevel = above
                })
            }.getOrNull()
        } else {
            null
        }
        onDispose {
            meter?.release()
            vad?.close()
            localLevel = null
            localSpeaking = false
        }
    }
    val level = if (rideActive) rideLevel else localLevel
    val speaking = if (rideActive) rideSpeaking else localSpeaking
    val loud = level != null && level >= VoiceDial.MARGIN_DB
    Column(Modifier.fillMaxWidth().padding(bottom = RtDimens.xs)) {
        Text(
            when {
                !canListen -> "Allow the microphone to see the level."
                level == null -> "Films at +${VoiceDial.MARGIN_DB.roundToInt()} dB over the background, held about 1 s"
                speaking -> "Films now · +${level.roundToInt()} dB over the background"
                else -> "+${level.roundToInt()} dB over the background · films at +${VoiceDial.MARGIN_DB.roundToInt()} dB, held about 1 s"
            },
            style = RtType.caption,
            color = if (speaking) RtColors.Primary else RtColors.TextSecondary,
        )
        Spacer(Modifier.height(6.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(8.dp).background(RtColors.Outline.copy(alpha = 0.5f), RoundedCornerShape(4.dp))) {
            val f = level?.let { (it / VOICE_METER_MAX).coerceIn(0f, 1f) } ?: 0f
            Box(
                Modifier.fillMaxWidth(f).fillMaxHeight().background(
                    when {
                        speaking -> RtColors.Primary
                        loud -> RtColors.Primary.copy(alpha = 0.5f)
                        else -> RtColors.TextTertiary
                    },
                    RoundedCornerShape(4.dp),
                ),
            )
            // The margin.
            Box(Modifier.offset(x = maxWidth * (VoiceDial.MARGIN_DB / VOICE_METER_MAX)).width(2.dp).fillMaxHeight().background(RtColors.TextPrimary))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Voice dial", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.weight(1f))
            Text("$dial of ${VoiceDial.MAX}", style = RtType.caption, color = RtColors.TextPrimary)
        }
        androidx.compose.material3.Slider(
            value = dial.toFloat(),
            onValueChange = { v -> VoiceDial.clamp(v.roundToInt()).let { if (it != dial) onDial(it) } },
            valueRange = 0f..VoiceDial.MAX.toFloat(),
            steps = VoiceDial.MAX - 1,
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = RtColors.Primary, activeTrackColor = RtColors.Primary),
            modifier = Modifier.semantics { stateDescription = "Voice dial $dial of ${VoiceDial.MAX}" },
        )
        Row {
            Text("Hears quieter talking", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
            Text("Fewer false starts", style = RtType.caption, color = RtColors.TextTertiary)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "0 is how it was measured on your rides. Each step needs the helmet mic to sound a little crisper before a video starts. Videos starting when you aren't talking: turn it up. Talking not filmed: turn it down. Also under the pop-up during a ride; change it when stopped.",
            style = RtType.caption,
            color = RtColors.TextTertiary,
        )
    }
}

/**
 * "Write down what I say": talking clips are transcribed with Gemini (through the app's Firebase
 * project) after the ride. Test builds show the App Check debug token to register once.
 */
@Composable
private fun TranscribeSettings(m: MomentSettings, onChange: (MomentSettings) -> Unit) {
    val context = LocalContext.current
    val t = com.ridetrack.app.ui.appContainer().transcripts
    val status by t.status.collectAsStateWithLifecycle()
    val pro by com.ridetrack.app.ui.appContainer().entitlements.pro.collectAsStateWithLifecycle()
    val consent = com.ridetrack.app.ui.appContainer().aiConsent
    if (!pro) {
        // Free riders: no Gemini. They type what they said on each moment (in the moment viewer).
        ToggleRow(
            "Write down what I say · Pro",
            "With Pro, what you say in talking clips is written out for you after the ride. Without it, open a moment and tap Write what you said.",
            false,
            {},
            enabled = false,
        )
        return
    }
    ToggleRow(
        "Write down what I say",
        "After the ride, what you say in talking clips is written out in the language you speak (Hindi in English letters) with Google's Gemini. " +
            "The clips' sound is sent to Google for this; on the free tier Google may use it to improve its products.",
        m.transcribe,
        { on ->
            // This switch says what's sent to Gemini: turning it on is agreeing to that.
            if (on) consent.set(true)
            onChange(m.copy(transcribe = on))
            if (on) t.schedule(m.transcribeWifiOnly)
        },
        enabled = t.available,
    )
    if (!t.available) {
        Text("Not available in this build (it needs the app's Firebase setup).", style = RtType.caption, color = RtColors.TextTertiary)
        return
    }
    if (!m.transcribe) return
    Column(Modifier.fillMaxWidth().padding(bottom = RtDimens.xs), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ToggleRow("Only on Wi-Fi", "Uses no mobile data.", m.transcribeWifiOnly, { onChange(m.copy(transcribeWifiOnly = it)) })
        val wait = com.ridetrack.app.transcribe.rememberGeminiWait()
        val waitLine = wait.line.takeIf { wait.captionsBlocked }
        Text(
            when {
                waitLine != null -> waitLine + if (status.waiting > 0) " · ${status.waiting} clips waiting" else ""
                status.lastError != null -> status.lastError!!
                status.waiting > 0 -> "${status.waiting} clips waiting to be written out."
                else -> "Talking clips are written out after each ride (clips from before this was turned on are skipped)."
            },
            style = RtType.caption,
            color = if (status.lastError != null || waitLine != null) RtColors.Warning else RtColors.TextTertiary,
        )
        // How the captions' timings fared lately (from the log's notes): moved, read again with full Flash, unchecked.
        val logged by com.ridetrack.app.ui.appContainer().errors.entries.collectAsStateWithLifecycle()
        com.ridetrack.app.transcribe.CaptionCheck.summary(logged.filter { it.note && it.area == "Captions" }.map { it.summary })?.let {
            Text(it, style = RtType.caption, color = RtColors.TextSecondary)
        }
        // Test builds only: the App Check debug token, added once in the Firebase console.
        com.ridetrack.app.transcribe.AppCheckSetup.debugToken(context)?.let { token ->
            Text("App Check test token (add it once in Firebase › App Check › Apps › Manage debug tokens):", style = RtType.caption, color = RtColors.TextSecondary)
            Text(token, style = RtType.caption, color = RtColors.TextPrimary)
            Pick("Copy token", false, true) {
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("App Check debug token", token))
            }
        }
    }
}

/** dB over the background at the right end of the meter. */
private const val VOICE_METER_MAX = 24f


private fun soundSummary(m: MomentSettings): String =
    listOf(micSummary(m), if (m.voice) "films when you talk" else "talking doesn't film").joinToString(" · ")

/**
 * You › Settings › Sound: your mics (live bars, swap), what last ride's sound checks found, when
 * talking starts a video, captions, and the rarely changed mic choices folded away. The lossless
 * copy is always kept, so it has no switch. Each video's own sound is set in the moment viewer.
 */
@Composable
internal fun SoundSection(s: ProfileUiState, vm: ProfileViewModel) {
    val m = s.settings.moments
    val editable = !s.rideActive
    var advanced by remember { mutableStateOf(false) }
    if (s.rideActive) {
        Text(
            "Mic choices are locked while riding. How readily talking starts a video can still be tuned.",
            style = RtType.caption,
            color = RtColors.Warning,
            modifier = Modifier.fillMaxWidth().background(RtColors.Warning.copy(alpha = 0.12f), RoundedCornerShape(10.dp)).padding(10.dp),
        )
        Spacer(Modifier.height(RtDimens.sm))
    }
    if (!m.enabled) {
        Text("Moments is off, so nothing records sound. Turn it on in Settings › Moments.", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.padding(bottom = RtDimens.sm))
    }

    Label("Your mics")
    Spacer(Modifier.height(RtDimens.xs))
    RtCard {
        Text(micSummary(m), style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.padding(vertical = 8.dp))
        Divider()
        ToggleRow(
            "Two mics",
            "With a two-transmitter receiver (DJI Mic Mini on stereo): your voice and the engine are kept as separate sounds.",
            m.twoMics,
            { vm.setMoments(m.copy(twoMics = it)) },
            enabled = editable,
        )
        if (m.twoMics) {
            // During a ride the meters come from the recording itself.
            if (s.rideActive) RideTwoMics() else TwoMicTest(m.mic, m.swapMics) { vm.setMoments(m.copy(swapMics = it)) }
        }
    }

    Spacer(Modifier.height(RtDimens.md))
    Label("Sound for new videos")
    Spacer(Modifier.height(RtDimens.xs))
    RtCard { DefaultSound() }

    Spacer(Modifier.height(RtDimens.md))
    Label("Last ride")
    Spacer(Modifier.height(RtDimens.xs))
    RtCard { LastRideSound() }

    Spacer(Modifier.height(RtDimens.md))
    Label("When to film")
    Spacer(Modifier.height(RtDimens.xs))
    RtCard {
        ToggleRow("Start a video when I talk", "From 10 s before you talk until 5 s after", m.voice, { vm.setMoments(m.copy(voice = it)) })
        if (m.voice) {
            // Tunable during a ride: watch the pop-up's meter and adjust.
            VoiceLevel(m.voiceLevel, m.mic, s.rideActive) { vm.setMoments(m.copy(voiceLevel = it)) }
            Text(
                "Voice at speed: put the helmet mic inside the helmet near your chin, behind the padding and out of the airflow, with the fur windscreen on. With two mics, the helmet mic standing out from the engine mic is enough to start a video, even in strong wind.",
                style = RtType.caption,
                color = RtColors.TextSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = RtDimens.xs),
            )
        }
        if (m.twoMics) {
            Divider()
            ToggleRow("Engine revs and pops", "From the engine mic. Studio can open a piece on one.", m.engineMoments, { vm.setMoments(m.copy(engineMoments = it)) }, enabled = editable)
        }
    }

    Spacer(Modifier.height(RtDimens.md))
    Label("Captions")
    Spacer(Modifier.height(RtDimens.xs))
    RtCard { TranscribeSettings(m) { vm.setMoments(it) } }

    Spacer(Modifier.height(RtDimens.md))
    RtCard {
        SubRow("Advanced", if (advanced) "Hide" else "Choose a mic, headset mic, recording mode") { advanced = !advanced }
        if (advanced) {
            Divider()
            MicPicker(m.mic, editable, m.headsetMic) { vm.setMoments(m.copy(mic = it)) }
            ToggleRow(
                "Allow Bluetooth headset mic",
                "Off: Automatic never records from a Bluetooth headset (your music keeps playing).",
                m.headsetMic,
                { vm.setMoments(m.copy(headsetMic = it)) },
                enabled = editable,
            )
            Divider()
            ValueMenu("Recording mode", com.ridetrack.app.data.MicMode.entries, m.micMode, { it.label }, editable) { vm.setMoments(m.copy(micMode = it)) }
            Text(
                when (m.micMode) {
                    com.ridetrack.app.data.MicMode.STANDARD -> "Android's camcorder mode (some phones clean the sound)."
                    com.ridetrack.app.data.MicMode.UNTOUCHED -> "The mic's sound exactly as it arrives."
                    com.ridetrack.app.data.MicMode.COMPARE -> "Switches between Standard and Untouched every 5 minutes, between videos, so you can hear which is better."
                },
                style = RtType.caption, color = RtColors.TextTertiary,
            )
        }
    }
    Text(
        "A lossless copy of each ride's sound is always kept for cleaning. Each video's own sound (Clean, engine level, tone) is set from its Sound button when you watch it.",
        style = RtType.caption,
        color = RtColors.TextTertiary,
        modifier = Modifier.padding(top = RtDimens.sm),
    )
}

/** The newest ride's videos' sound checks, as plain tips ([com.ridetrack.app.moments.SoundTips]). */
@Composable
private fun LastRideSound() {
    val repo = com.ridetrack.app.ui.appContainer().moments
    var tips by remember { mutableStateOf<List<com.ridetrack.app.moments.SoundTips.Tip>?>(null) }
    var count by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val clips = runCatching { repo.all() }.getOrDefault(emptyList()).filter { it.kind == com.ridetrack.app.moments.MomentKind.CLIP }
            val last = clips.maxByOrNull { it.timeMillis }?.rideId
            val checks = clips.filter { it.rideId == last }.mapNotNull { com.ridetrack.app.moments.SoundCheck.read(it.file) }
            count = checks.size
            tips = com.ridetrack.app.moments.SoundTips.of(checks)
        }
    }
    val t = tips
    when {
        t == null -> Text("Reading…", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(vertical = 8.dp))
        t.isEmpty() -> Text("No videos with sound yet. After a ride, this says how the mics did.", style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.padding(vertical = 8.dp))
        else -> Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            t.forEach { tip -> Text(tip.text, style = RtType.body, color = if (tip.warn) RtColors.Warning else RtColors.TextPrimary) }
            Text("From $count video${if (count == 1) "" else "s"}", style = RtType.caption, color = RtColors.TextTertiary)
        }
    }
}

/**
 * What every video's sound starts as until its own Sound is set: a style, and Clean's strength.
 * Changes apply to videos not set by hand (they're cleaned again when next played).
 */
@Composable
private fun DefaultSound() {
    val context = LocalContext.current
    var d by remember { mutableStateOf(com.ridetrack.app.studio.MomentSoundDefaults.get(context)) }
    fun set(n: com.ridetrack.app.studio.MomentSoundSettings) { d = n; com.ridetrack.app.studio.MomentSoundDefaults.set(context, n) }
    val style = com.ridetrack.app.studio.SoundStyle.of(d)
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        com.ridetrack.app.studio.SoundStyle.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { st -> com.ridetrack.app.studio.CardOption(st.label, style == st, Modifier.weight(1f)) { set(st.apply(d)) } }
            }
        }
        Text(style?.blurb ?: "Custom", style = RtType.caption, color = RtColors.TextSecondary)
        if (d.clean) {
            Text("Clean", style = RtType.caption, color = RtColors.TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.ridetrack.app.studio.CleanStrength.entries.forEach { st -> com.ridetrack.app.studio.CardOption(st.label, d.strength == st, Modifier.weight(1f)) { set(d.copy(strength = st)) } }
            }
        }
        Text("Each video is cleaned this way after the ride. A video's own Sound button changes just that one.", style = RtType.caption, color = RtColors.TextTertiary)
    }
}
