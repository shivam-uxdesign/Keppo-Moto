package com.ridetrack.app.ui.bike

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.ridetrack.app.ui.home.BikeCardFace
import com.ridetrack.app.ui.home.bikeTint
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.ui.appViewModel
import com.ridetrack.app.ui.common.BikeColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import com.ridetrack.app.ui.components.Chip
import com.ridetrack.app.ui.components.EmptyState
import com.ridetrack.app.ui.components.InfoRow
import com.ridetrack.app.ui.components.PrimaryButton
import com.ridetrack.app.ui.components.RtCard
import com.ridetrack.app.ui.components.ScreenHeader
import com.ridetrack.app.ui.components.SecondaryButton
import com.ridetrack.app.ui.components.SectionHeader
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtDimens
import com.ridetrack.app.ui.theme.RtType
import com.ridetrack.telemetry.model.Bike
import java.util.Locale

@Composable
fun BikeScreen(onBack: () -> Unit, onAddBike: () -> Unit, onEditBike: (String) -> Unit, onCalibrate: (String) -> Unit) {
    val vm = appViewModel { BikesViewModel(it) }
    val s by vm.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<Bike?>(null) }

    val fuel by vm.fuel.collectAsStateWithLifecycle()
    var addingFill by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val bike = s.bikes.firstOrNull { it.id == s.selectedId }
    val nav = com.ridetrack.app.ui.nav.LocalNavigate.current

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = RtDimens.screenPadding),
        ) {
            ScreenHeader(if (s.bikes.size > 1) "Your bikes" else "Your bike", onBack = onBack) {
                if (bike != null) {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, contentDescription = "More for ${bike.displayName}", tint = RtColors.TextPrimary) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = RtColors.SurfaceRaised) {
                            DropdownMenuItem(text = { Text("Edit bike") }, onClick = { menu = false; onEditBike(bike.id) })
                            DropdownMenuItem(text = { Text("OBD adapter") }, onClick = { menu = false; nav(com.ridetrack.app.ui.nav.Routes.obd(bike.id)) })
                            DropdownMenuItem(text = { Text("Add another bike") }, onClick = { menu = false; onAddBike() })
                            DropdownMenuItem(text = { Text("Delete bike", color = RtColors.Error) }, onClick = { menu = false; confirmDelete = bike })
                        }
                    }
                }
            }
            if (!s.loading && s.bikes.isEmpty()) {
                EmptyState(
                    title = "No bikes yet",
                    message = "Add your motorcycle. Every ride is saved against a bike.",
                    icon = Icons.Outlined.TwoWheeler,
                    action = { PrimaryButton("Add bike", onAddBike, icon = Icons.Outlined.Add) },
                )
            }
            // With more than one bike: pick the one this page (and your next ride) is about.
            if (s.bikes.size > 1) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = RtDimens.sm), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.bikes.forEach { b ->
                        FilterChip(
                            selected = b.id == s.selectedId,
                            onClick = { vm.select(b.id) },
                            label = { Text(b.displayName) },
                            leadingIcon = { Box(Modifier.size(8.dp).background(BikeColors.of(b, s.bikes), CircleShape)) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RtColors.Primary.copy(alpha = 0.18f), selectedLabelColor = RtColors.TextPrimary),
                        )
                    }
                }
            }
            if (bike != null) {
                BikeCard(
                    bike = bike,
                    tintIndex = s.bikes.indexOf(bike),
                    odometerKm = s.odometers[bike.id],
                    lastRidden = s.lastRidden[bike.id],
                    onEdit = { onEditBike(bike.id) },
                )
                BikeCareSection(
                    bike = bike,
                    odometerKm = s.odometers[bike.id],
                    care = s.care[bike.id].orEmpty(),
                    onSave = vm::saveCare,
                    onDelete = vm::deleteCare,
                    onDone = vm::markCareDone,
                    onUndo = vm::undoCare,
                )
                FuelSection(bike, fuel, vm, adding = addingFill, onAdding = { addingFill = it })
            }

            SectionHeader("Phone sensors")
            RtCard {
                InfoRow("GPS", if (s.hasGps) "Available" else "Unavailable")
                Line()
                InfoRow("Accelerometer", if (s.sensors.accelerometer) "Available" else "Unavailable")
                Line()
                InfoRow("Gyroscope", if (s.sensors.gyroscope) "Available" else "Unavailable · lean angle disabled")
                Line()
                InfoRow("Compass", if (s.sensors.magnetometer) "Available" else "Unavailable")
            }
            Spacer(Modifier.height(RtDimens.lg))
        }
        // The two things you come here to do, always in reach.
        if (bike != null) {
            Row(
                Modifier.fillMaxWidth().background(RtColors.Background).padding(horizontal = RtDimens.screenPadding, vertical = RtDimens.sm),
                horizontalArrangement = Arrangement.spacedBy(RtDimens.sm),
            ) {
                PrimaryButton("Add fill-up", { addingFill = true }, Modifier.weight(1f), icon = Icons.Outlined.Add)
                SecondaryButton(if (bike.calibration == null) "Calibrate" else "Recalibrate", { onCalibrate(bike.id) })
            }
        }
    }

    confirmDelete?.let { bike ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${bike.displayName}?") },
            text = { Text("Bikes with recorded rides can't be deleted, so your ride history stays intact.") },
            confirmButton = { TextButton(onClick = { vm.delete(bike.id); confirmDelete = null }) { Text("Delete", color = RtColors.Error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
            containerColor = RtColors.SurfaceRaised,
        )
    }
    s.message?.let { msg ->
        AlertDialog(
            onDismissRequest = vm::dismissMessage,
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("OK") } },
            containerColor = RtColors.SurfaceRaised,
        )
    }
}

/** The bike's photo card (as on Home), with its details under it. */
@Composable
private fun BikeCard(
    bike: Bike,
    tintIndex: Int,
    odometerKm: Double?,
    lastRidden: String?,
    onEdit: () -> Unit,
) {
    Column {
        BikeCardFace(
            bike = bike,
            tint = bikeTint(tintIndex),
            odometerKm = odometerKm,
            lastRidden = lastRidden,
            onEditOdometer = onEdit,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(bikeDetails(bike), style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.padding(horizontal = 4.dp))
        Text(
            bike.calibration?.let { "Mount calibrated · ${Format.rideDate(it.createdAtMillis)}" } ?: "The mount calibrates itself on your next ride",
            style = RtType.caption,
            color = RtColors.TextTertiary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

/** "2024 · 199 cc · 153 kg · redline 8,000 · petrol · portrait mount". */
internal fun bikeDetails(bike: Bike): String = listOfNotNull(
    bike.year?.toString(),
    bike.displacementCc?.let { "$it cc" },
    bike.weightKg?.let { "$it kg" },
    bike.redlineRpm?.let { "redline ${Format.rpm(it.toDouble())}" },
    bike.fuelType.name.lowercase(Locale.getDefault()),
    bike.mountOrientation.name.lowercase(Locale.getDefault()) + " mount",
).joinToString(" · ")

@Composable
private fun Line() = HorizontalDivider(color = RtColors.Outline.copy(alpha = 0.6f))
