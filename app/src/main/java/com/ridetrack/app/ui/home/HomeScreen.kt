package com.ridetrack.app.ui.home

import com.ridetrack.app.ui.components.KeppoWordmark
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ridetrack.app.hud.OverlayPermission
import com.ridetrack.app.ui.common.BikeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.sensors.Permissions
import com.ridetrack.app.ui.appViewModel
import com.ridetrack.app.ui.components.Chip
import com.ridetrack.app.ui.components.DemoBadge
import com.ridetrack.app.ui.components.EmptyState
import com.ridetrack.app.ui.components.PrimaryButton
import com.ridetrack.app.ui.components.SecondaryButton
import com.ridetrack.app.ui.components.riseIn
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtDimens
import com.ridetrack.app.ui.theme.RtType
import com.ridetrack.app.ui.theme.pressScale
import com.ridetrack.telemetry.model.Bike
import com.ridetrack.telemetry.model.Ride
import java.time.LocalTime

@Composable
fun HomeScreen(
    onRideStarted: () -> Unit,
    /** Keep moving is on: slide to ride opens Where to? (the bike is selected first). */
    onKeepMoving: () -> Unit = {},
    onReturnToRide: () -> Unit,
    onOpenProfile: () -> Unit,
    onAddBike: () -> Unit,
    onEditBike: (String) -> Unit,
    onOpenRide: (String) -> Unit,
    onShareRide: (String) -> Unit,
    onMakeReel: (String) -> Unit = {},
    onOpenBike: () -> Unit,
    onOpenSafety: () -> Unit = onOpenProfile,
    onOpenAchievements: () -> Unit = onOpenProfile,
) {
    val vm = appViewModel { HomeViewModel(it) }
    val s by vm.state.collectAsStateWithLifecycle()
    val container = com.ridetrack.app.ui.appContainer()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshEnvironment()
        vm.checkUnfinished()
    }
    // Mics get plugged in and the battery drains while Home is open.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(5_000)
                vm.refreshEnvironment()
            }
        }
    }
    var confirmDiscard by remember { mutableStateOf<Ride?>(null) }
    val fuel by vm.fuel.collectAsStateWithLifecycle()
    var fillUp by remember { mutableStateOf<com.ridetrack.app.fuel.FuelPrompt?>(null) }
    var pendingBike by remember { mutableStateOf<Bike?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }

    val km = com.ridetrack.app.ui.appContainer()
    val keepMovingOn by km.keepMovingPrefs.enabled.collectAsStateWithLifecycle()
    val keepMovingAvailable = com.ridetrack.app.BuildConfig.TEST_BUILD && km.trafficLog.available
    val scopeHome = androidx.compose.runtime.rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val bike = pendingBike
        pendingBike = null
        vm.refreshEnvironment()
        if (Permissions.hasFineLocation(context)) {
            if (bike != null && keepMovingAvailable && keepMovingOn && !s.demoMode) {
                scopeHome.launch { km.settings.setSelectedBike(bike.id); onKeepMoving() }
            } else if (bike != null) vm.startRide(bike, onRideStarted)
        } else {
            permissionDenied = true
        }
    }

    // Moments needs the camera (and the mic for sound) before it can be switched on.
    val momentsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refreshEnvironment()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) vm.setMoments(true)
    }
    val onMoments: (Boolean) -> Unit = { on ->
        val missing = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (on && missing.isNotEmpty()) momentsPermission.launch(missing.toTypedArray()) else vm.setMoments(on)
    }
    val dualSupported = remember { com.ridetrack.app.moments.DualSupport.supported(context) }
    val toggles = RideToggles(
        moments = s.momentsOn,
        bothCameras = s.bothCamerasOn.takeIf { dualSupported },
        voice = s.voiceOn,
        keepMoving = keepMovingOn.takeIf { keepMovingAvailable },
    )
    var setupOpen by remember { mutableStateOf(false) }


    // Slide on a bike's card → (location permission, first time only) → recording; with Keep
    // moving on, Where to? first (24 Nov: the only way into Keep moving).
    fun go(bike: Bike) {
        if (!s.demoMode && !Permissions.hasFineLocation(context)) {
            pendingBike = bike
            permissionLauncher.launch(Permissions.rideStartPermissions())
        } else if (keepMovingAvailable && keepMovingOn && !s.demoMode) {
            scopeHome.launch { km.settings.setSelectedBike(bike.id); onKeepMoving() }
        } else {
            vm.startRide(bike, onRideStarted)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            // The same margins as every other tab.
            .padding(horizontal = RtDimens.screenPadding),
    ) {
        Header(s, onOpenProfile)
        Spacer(Modifier.height(16.dp))

        // The order (24 Nov): alerts waiting for an answer, then Before you ride, the bike, bike care
        // and milestones, always; then the last ride, today's post, shots to film, the week.
        val bike = s.bike
        val last = s.lastRide

        // 0. Alerts, waiting for an answer: a ride left unfinished, a fill-up, the crash-report question.
        s.unfinished?.let { ride ->
            UnfinishedRideCard(
                ride,
                recent = s.unfinishedRecent,
                onSave = { vm.saveUnfinished(ride) },
                onDiscard = { confirmDiscard = ride },
                onContinue = { vm.continueUnfinished(onRideStarted) },
            )
            Spacer(Modifier.height(14.dp))
        }
        fuel.prompt?.let { p ->
            FuelPromptCard(p, onAdd = { fillUp = p }, onDismiss = { vm.dismissFuel(p) }, modifier = Modifier.riseIn(0))
            Spacer(Modifier.height(14.dp))
        }
        val nudge = fuel.nudge
        val nudgeBike = fuel.nudgeBikeId
        if (fuel.prompt == null && nudge != null && nudgeBike != null) {
            FuelNudgeCard(
                nudge,
                onAdd = { fillUp = com.ridetrack.app.fuel.FuelPrompt("", nudgeBike, System.currentTimeMillis(), "Fuel stop", null, sure = true, how = "nudge") },
                onNotYet = { vm.snoozeNudge(nudgeBike, nudge.sinceKm) },
                modifier = Modifier.riseIn(0),
            )
            Spacer(Modifier.height(14.dp))
        }
        // Riders in the EU, EEA, UK and Switzerland are asked once about crash reports.
        val reports = com.ridetrack.app.ui.appContainer().crashReports
        val reportChoice by reports.choice.collectAsStateWithLifecycle()
        if (reportChoice == null && reports.needsAsking) {
            CrashReportsCard(onChoose = reports::set)
            Spacer(Modifier.height(14.dp))
        }

        // 1. Before you ride: one line for the checks, then the four switches for this ride.
        if (bike != null && !s.rideState.isActive) {
            RideSetupCard(
                checks = s.checks,
                toggles = toggles,
                onMoments = onMoments,
                onBothCameras = vm::setBothCameras,
                onVoice = vm::setVoice,
                onKeepMoving = km.keepMovingPrefs::setEnabled,
                onOpen = { setupOpen = true },
                modifier = Modifier.riseIn(0),
            )
            Spacer(Modifier.height(14.dp))
        }

        if (bike != null) {
            // 2. The bike, with slide to ride.
            GarageStack(
                bikes = s.bikes,
                selected = bike,
                odometers = s.odometers,
                lastRidden = s.lastRidden,
                stats = s.bikeStats,
                starting = s.starting,
                rideActive = s.rideState.isActive,
                onSelect = vm::selectBike,
                onStart = ::go,
                onReturnToRide = onReturnToRide,
                onEditBike = onEditBike,
                modifier = Modifier.riseIn(1),
            )
            Spacer(Modifier.height(14.dp))
            // 3. Bike care.
            BikeCareCard(bike.displayName, s.odometers[bike.id], s.care, onOpenBike, Modifier.riseIn(2), onDone = vm::markCareDone, onUndo = vm::undoCare)
            Spacer(Modifier.height(14.dp))
        } else if (!s.loading) {
            if (s.offerRestore) {
                RestoreCard(onRestore = onOpenProfile, onDismiss = vm::dismissRestore, modifier = Modifier.riseIn(0))
                Spacer(Modifier.height(RtDimens.md))
            }
            AddBikeCard(onAddBike, Modifier.riseIn(0))
            Spacer(Modifier.height(14.dp))
        }

        // 4. Milestones.
        if (!s.loading && s.milestones.isNotEmpty()) {
            MilestonesCard(s.milestones, Modifier.riseIn(3), onOpen = onOpenAchievements)
            Spacer(Modifier.height(14.dp))
        }

        if (!s.loading) {
            // The last ride.
            if (last != null) {
                LastRideCard(
                    last = last,
                    bikeName = s.bikes.firstOrNull { it.id == last.ride.bikeId }?.displayName,
                    fuelLine = fuel.lastRide,
                    routeColor = s.bikes.firstOrNull { it.id == last.ride.bikeId }?.let { BikeColors.of(it, s.bikes) } ?: BikeColors.PALETTE[0],
                    justRode = s.justRode,
                    onOpen = { onOpenRide(last.ride.id) },
                    onShare = { onShareRide(last.ride.id) },
                    onReel = { onMakeReel(last.ride.id) },
                    onClose = { vm.dismissJustRode(last.ride.id) },
                    modifier = Modifier.riseIn(5),
                )
                Spacer(Modifier.height(14.dp))
            }
            if (bike != null && !s.rideState.isActive) {
                // One ready video to post today, then the shots still to film.
                // (It draws nothing on days without one, so it carries its own gap.)
                com.ridetrack.app.studio.TodayPostCard(Modifier.padding(bottom = 14.dp).riseIn(6))
                if (container.studio.shots.collectAsStateWithLifecycle().value.isNotEmpty()) {
                    com.ridetrack.app.studio.ShotListCard(container.studio, Modifier.riseIn(6))
                    Spacer(Modifier.height(14.dp))
                }
            }
            // The week so far.
            val week = s.week
            if (s.totals != null && week != null) {
                WeekLine(week, Modifier.riseIn(7))
            } else if (s.hasBikes && last == null) {
                EmptyState(
                    title = "No rides yet",
                    message = "Slide to ride to record your first one. It shows up here with its route and moments.",
                    icon = Icons.Outlined.Route,
                    modifier = Modifier.padding(top = RtDimens.sm),
                )
            }
        }
        Spacer(Modifier.height(RtDimens.lg))
    }

    if (setupOpen) {
        RideSetupSheet(
            checks = s.checks,
            toggles = toggles,
            onMoments = onMoments,
            onBothCameras = vm::setBothCameras,
            onVoice = vm::setVoice,
            onKeepMoving = km.keepMovingPrefs::setEnabled,
            onFix = { if (it == ReadyFix.SAFETY) { setupOpen = false; onOpenSafety() } else fix(context, it) },
            onDismiss = { setupOpen = false },
        )
    }

    confirmDiscard?.let { ride ->
        AlertDialog(
            onDismissRequest = { confirmDiscard = null },
            title = { Text("Discard unfinished ride?") },
            text = { Text("It moves to Recently deleted. You can restore it there for 30 days; after that it's gone for good.") },
            confirmButton = {
                TextButton(onClick = { vm.discardUnfinished(ride); confirmDiscard = null }) { Text("Discard", color = RtColors.Error) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = null }) { Text("Keep") } },
            containerColor = RtColors.SurfaceRaised,
        )
    }

    fillUp?.let { p ->
        com.ridetrack.app.fuel.FillUpDialog(
            title = "Fill-up",
            station = "${p.station} · ${Format.timeOfDay(p.timeMillis)}",
            amount = p.amount,
            price = fuel.lastPrice,
            onSave = { litres, amount, price ->
                vm.addFill(p, litres, amount, price)
                fillUp = null
            },
            onDismiss = { fillUp = null },
        )
    }

    if (permissionDenied) {
        AlertDialog(
            onDismissRequest = { permissionDenied = false },
            title = { Text("Location is needed to record") },
            text = { Text("Keppo Moto uses GPS for speed, distance and your route. Allow location in Settings, or try Demo mode in You › Settings › Developer.") },
            confirmButton = {
                TextButton(onClick = {
                    permissionDenied = false
                    Permissions.openAppSettings(context)
                }) { Text("Open settings") }
            },
            dismissButton = { TextButton(onClick = { permissionDenied = false }) { Text("Not now") } },
            containerColor = RtColors.SurfaceRaised,
        )
    }
}

/** Opens the screen that fixes a readiness problem. */
private fun fix(context: Context, f: ReadyFix) {
    when (f) {
        ReadyFix.LOCATION_SETTINGS -> runCatching {
            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        ReadyFix.APP_SETTINGS -> Permissions.openAppSettings(context)
        ReadyFix.OVERLAY -> OverlayPermission.request(context)
        ReadyFix.KEEP_RUNNING -> com.ridetrack.app.ride.KeepRunning.request(context)
        ReadyFix.SAFETY -> Unit
    }
}

private fun greeting(): String = when (LocalTime.now().hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Good night"
}

@Composable
private fun Header(s: HomeUiState, onOpenProfile: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = RtDimens.sm), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            KeppoWordmark(Modifier.padding(bottom = 10.dp))
            Text(greeting(), style = RtType.title.copy(fontSize = 26.sp, lineHeight = 30.sp), color = RtColors.TextPrimary)
        }
        if (s.demoMode) DemoBadge(Modifier.padding(end = RtDimens.xs))
        val interaction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(42.dp)
                .pressScale(interaction)
                .clip(CircleShape)
                .background(RtColors.Surface)
                .border(1.dp, RtColors.Hairline, CircleShape)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onOpenProfile)
                .semantics { contentDescription = "Profile and settings" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Person, contentDescription = null, tint = RtColors.TextSecondary, modifier = Modifier.size(19.dp))
        }
    }
}

/** Asks once (where the law wants consent) whether crash reports may be sent. */
@Composable
private fun CrashReportsCard(onChoose: (Boolean) -> Unit) {
    com.ridetrack.app.ui.components.RtCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Help fix crashes?", style = RtType.bodyStrong, color = RtColors.TextPrimary)
            Text(
                "If Keppo Moto crashes, it can send a crash report: what the app was doing and your phone model. Never your rides, places, videos or messages. You can change this in You › About and diagnostics.",
                style = RtType.caption,
                color = RtColors.TextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.ridetrack.app.ui.components.PrimaryButton("Send reports", onClick = { onChoose(true) }, modifier = Modifier.weight(1f))
                com.ridetrack.app.ui.components.SecondaryButton("No thanks", onClick = { onChoose(false) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** First run: every ride is saved against a bike, so the garage starts with adding one. */
@Composable
private fun AddBikeCard(onAddBike: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RtColors.Surface)
            .border(1.dp, RtColors.Hairline, shape)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Column {
            Text("Add your motorcycle", style = RtType.hero, color = RtColors.TextPrimary)
            Text(
                "Every ride is saved against a bike. Add yours, with a photo and its odometer, to start recording.",
                style = RtType.body,
                color = RtColors.TextSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        PrimaryButton("Add bike", onAddBike, large = true, icon = Icons.Outlined.TwoWheeler)
    }
}

/** First launch on a new phone: rides, bikes and settings can come back from Google Drive (Profile › Backup). */
@Composable
private fun RestoreCard(onRestore: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(RtDimens.cardRadius)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RtColors.Surface)
            .border(1.dp, RtColors.Hairline, shape)
            .padding(RtDimens.cardPadding),
    ) {
        Text("Restoring a phone?", style = RtType.bodyStrong, color = RtColors.TextPrimary)
        Text(
            "Bring your rides, moments, bikes and settings back from Google Drive.",
            style = RtType.caption,
            color = RtColors.TextSecondary,
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(RtDimens.xs)) {
            SecondaryButton("Restore from Drive", onRestore, Modifier.weight(1f))
            SecondaryButton("Not now", onDismiss, Modifier.weight(1f), contentColor = RtColors.TextSecondary)
        }
    }
}

@Composable
private fun UnfinishedRideCard(ride: Ride, recent: Boolean, onSave: () -> Unit, onDiscard: () -> Unit, onContinue: () -> Unit) {
    val shape = RoundedCornerShape(RtDimens.cardRadius)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RtColors.SurfaceRaised)
            .border(1.dp, RtColors.Warning.copy(alpha = 0.3f), shape)
            .padding(20.dp),
    ) {
        Chip("Unfinished ride", RtColors.Warning)
        Spacer(Modifier.height(RtDimens.sm))
        Text(
            if (recent) {
                "${ride.name.ifBlank { "Your ride" }} stopped recording ${Format.timeOfDay(ride.startTimeMillis).let { "(started $it)" }}. " +
                    "${Format.distance(ride.stats.distanceM)} so far. Carry on as the same ride? The gap shows as a break."
            } else {
                "A ride started ${Format.rideDate(ride.startTimeMillis)} was interrupted before it was saved. " +
                    "${Format.distance(ride.stats.distanceM)} was recorded."
            },
            style = RtType.body,
            color = RtColors.TextPrimary,
        )
        Spacer(Modifier.height(RtDimens.md))
        if (recent) {
            PrimaryButton("Continue ride", onContinue, Modifier.fillMaxWidth())
            Spacer(Modifier.height(RtDimens.sm))
            Row {
                SecondaryButton("Discard", onDiscard, Modifier.weight(1f), contentColor = RtColors.Error)
                Spacer(Modifier.width(RtDimens.sm))
                SecondaryButton("Save as it is", onSave, Modifier.weight(1f))
            }
        } else {
            Row {
                SecondaryButton("Discard", onDiscard, Modifier.weight(1f), contentColor = RtColors.Error)
                Spacer(Modifier.width(RtDimens.sm))
                PrimaryButton("Save ride", onSave, Modifier.weight(1f))
            }
        }
    }
}
