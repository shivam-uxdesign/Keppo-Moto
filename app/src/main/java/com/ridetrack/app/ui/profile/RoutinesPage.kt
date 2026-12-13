package com.ridetrack.app.ui.profile

import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.hud.OverlayPermission
import com.ridetrack.app.routines.Routine
import com.ridetrack.app.routines.RoutineAction
import com.ridetrack.app.routines.RoutinePlace
import com.ridetrack.app.routines.RoutineTrigger
import com.ridetrack.app.routines.Routines
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.components.Label
import com.ridetrack.app.ui.components.PrimaryButton
import com.ridetrack.app.ui.components.RtCard
import com.ridetrack.app.ui.components.SecondaryButton
import com.ridetrack.app.ui.rides.MyLocation
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtDimens
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.launch

internal fun routinesSummary(encoded: String?): String {
    val list = Routines.decode(encoded)
    val on = list.count { it.enabled }
    return when {
        list.isEmpty() -> "Music and Maps when a ride starts, and more"
        on == 0 -> "${list.size} set up · all off"
        else -> "$on on" + if (on < list.size) " · ${list.size - on} off" else ""
    }
}

/**
 * Profile › Routines: the list, or one routine being edited ([editing], its id). Every change
 * saves as it's made.
 */
@Composable
internal fun RoutinesPage(editing: String?, onEdit: (String?) -> Unit, newRequests: Int = 0) {
    val c = appContainer()
    val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val list = Routines.decode(settings?.routines)
    val save: (List<Routine>) -> Unit = { l -> scope.launch { c.settings.setRoutines(Routines.encode(l)) } }
    // "+ New" in the top bar: a new routine, opened in the editor.
    androidx.compose.runtime.LaunchedEffect(newRequests) {
        if (newRequests > 0 && settings != null) {
            val n = Routine(name = "New routine", triggers = listOf(RoutineTrigger.RIDE_START), actions = emptyList())
            save(list + n)
            onEdit(n.id)
        }
    }
    val r = list.firstOrNull { it.id == editing }
    if (editing != null && r != null) {
        RoutineEditor(
            r,
            onTest = { scope.launch { c.routines.test(r) } },
            onChange = { n -> save(list.map { if (it.id == n.id) n else it }) },
            onDuplicate = {
                val copy = r.copy(id = java.util.UUID.randomUUID().toString(), name = "${r.name} copy")
                save(list.flatMap { if (it.id == r.id) listOf(it, copy) else listOf(it) })
                onEdit(copy.id)
            },
            onDelete = {
                onEdit(null)
                save(list.filterNot { it.id == r.id })
            },
        )
    } else {
        RoutineList(list, settings != null, c.routines::lastRun, save, onEdit)
    }
}

@Composable
internal fun RoutineList(list: List<Routine>, loaded: Boolean, lastRun: (String) -> String?, save: (List<Routine>) -> Unit, onEdit: (String?) -> Unit) {
    Text(
        "The phone does these by itself, so nothing needs a tap while you ride.",
        style = RtType.caption,
        color = RtColors.TextSecondary,
    )
    Spacer(Modifier.height(RtDimens.md))
    Permissions(list)
    if (list.isNotEmpty()) {
        Label("Your routines · " + routinesSummary(Routines.encode(list)).lowercase())
        Spacer(Modifier.height(RtDimens.xs))
    }
    list.forEach { r ->
        RtCard(Modifier.padding(bottom = RtDimens.sm)) {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onEdit(r.id) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.name.ifBlank { "Routine" }, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                    Text(r.whenLine, style = RtType.caption, color = RtColors.TextSecondary)
                    Text(r.doLine, style = RtType.caption, color = RtColors.TextSecondary)
                    lastRun(r.id)?.let { Text(it, style = RtType.caption, color = if (it.contains("didn't")) RtColors.Warning else RtColors.TextTertiary) }
                }
                Spacer(Modifier.padding(start = RtDimens.sm))
                Switch(
                    checked = r.enabled,
                    onCheckedChange = { on -> save(list.map { if (it.id == r.id) it.copy(enabled = on) else it }) },
                    colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary, checkedThumbColor = RtColors.OnPrimary),
                )
            }
        }
    }
    // Suggestions for what no routine does yet. One that needs a place opens in the editor to pick it.
    val suggested = if (loaded) Routines.suggestions(list) else emptyList()
    if (suggested.isNotEmpty()) {
        Spacer(Modifier.height(RtDimens.sm))
        Label("Suggested")
        Spacer(Modifier.height(RtDimens.xs))
        suggested.forEach { s ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = RtDimens.sm)
                    .border(1.dp, RtColors.Outline, androidx.compose.foundation.shape.RoundedCornerShape(RtDimens.cardRadius))
                    .padding(horizontal = RtDimens.cardPadding, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                    Text(s.actions.joinToString(", ") { it.label }, style = RtType.caption, color = RtColors.TextSecondary)
                }
                SecondaryButton("Set up", onClick = {
                    save(list + s)
                    if (RoutineTrigger.ARRIVE in s.triggers) onEdit(s.id)
                })
            }
        }
    }
}

/** What a routine needs from Android, asked for only when one of them is used. */
@Composable
private fun Permissions(list: List<Routine>) {
    val context = LocalContext.current
    val on = list.filter { it.enabled }
    val opens = on.any { r -> r.actions.any { it is RoutineAction.OpenApp || it == RoutineAction.OpenMaps } }
    val dnd = on.any { r -> RoutineAction.DoNotDisturb in r.actions }
    val needOverlay = opens && !OverlayPermission.isGranted(context)
    val needDnd = dnd && context.getSystemService<NotificationManager>()?.isNotificationPolicyAccessGranted != true
    if (!needOverlay && !needDnd) return
    RtCard(Modifier.padding(bottom = RtDimens.sm)) {
        if (needOverlay) {
            Text("Let routines open apps", style = RtType.bodyStrong, color = RtColors.Warning)
            Text("When a ride starts from the widget or the quick tile, Android only lets Keppo Moto open Maps if its pop-up is allowed. Otherwise you'll get a notification to tap.", style = RtType.caption, color = RtColors.TextSecondary)
            Spacer(Modifier.height(RtDimens.xs))
            SecondaryButton("Allow pop-up", onClick = { OverlayPermission.request(context) })
        }
        if (needOverlay && needDnd) Spacer(Modifier.height(RtDimens.md))
        if (needDnd) {
            Text("Allow Do Not Disturb", style = RtType.bodyStrong, color = RtColors.Warning)
            Text("Android asks once before an app may turn Do Not Disturb on and off.", style = RtType.caption, color = RtColors.TextSecondary)
            Spacer(Modifier.height(RtDimens.xs))
            SecondaryButton("Allow", onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoutineEditor(r: Routine, onTest: () -> Unit, onChange: (Routine) -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    var name by remember(r.id) { mutableStateOf(r.name) }
    var addingTrigger by remember { mutableStateOf(false) }
    // The step dialog: adding (null) or changing step [stepAt].
    var stepDialog by remember { mutableStateOf(false) }
    var stepAt by remember { mutableStateOf<Int?>(null) }
    var pickingApp by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val setStep: (RoutineAction) -> Unit = { a ->
        val at = stepAt
        onChange(r.copy(actions = if (at == null) r.actions + a else r.actions.mapIndexed { k, x -> if (k == at) a else x }))
    }

    RtCard {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; onChange(r.copy(name = it)) },
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ToggleRow("On", if (r.enabled) "Runs by itself" else "Off: kept, but never runs", r.enabled, { onChange(r.copy(enabled = it)) })
    }

    Spacer(Modifier.height(RtDimens.sm))
    RtCard {
        Label("When any of these happens")
        if (r.triggers.isEmpty()) Text("Add a trigger so it can run.", style = RtType.caption, color = RtColors.Warning, modifier = Modifier.padding(vertical = 8.dp))
        r.triggers.forEachIndexed { i, t ->
            if (i > 0) HorizontalDivider(color = RtColors.Outline.copy(alpha = 0.6f))
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t.label, style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    val left = r.triggers - t
                    onChange(r.copy(triggers = left, actions = if (RoutineTrigger.ARRIVE in left) r.actions else r.actions - RoutineAction.EndRide))
                }) { Icon(Icons.Rounded.Close, contentDescription = "Remove ${t.label}", tint = RtColors.TextSecondary) }
            }
            if (t == RoutineTrigger.ARRIVE) PlaceEditor(r, onChange)
        }
        if (r.triggers.size < RoutineTrigger.entries.size) {
            Spacer(Modifier.height(RtDimens.xs))
            SecondaryButton("Add a trigger", icon = Icons.Rounded.Add, onClick = { addingTrigger = true })
        }
    }

    Spacer(Modifier.height(RtDimens.sm))
    RtCard {
        Label("Do, in this order")
        if (r.actions.isEmpty()) Text("No steps yet", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(vertical = 8.dp))
        r.actions.forEachIndexed { i, a ->
            if (i > 0) HorizontalDivider(color = RtColors.Outline.copy(alpha = 0.6f))
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", style = RtType.caption, color = RtColors.TextTertiary, modifier = Modifier.padding(end = RtDimens.sm))
                Column(
                    Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Change step") {
                        stepAt = i
                        if (a is RoutineAction.OpenApp) pickingApp = true else stepDialog = true
                    },
                ) {
                    Text(a.label, style = RtType.body, color = RtColors.TextPrimary)
                    hint(a)?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary) }
                    if (a is RoutineAction.EndRide && RoutineTrigger.ARRIVE !in r.triggers) Text("Only runs on arrival", style = RtType.caption, color = RtColors.Warning)
                }
                IconButton(onClick = { onChange(r.copy(actions = r.actions.toMutableList().apply { add(i - 1, removeAt(i)) })) }, enabled = i > 0) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move ${a.label} up", tint = if (i > 0) RtColors.TextSecondary else RtColors.TextTertiary.copy(alpha = 0.3f))
                }
                IconButton(onClick = { onChange(r.copy(actions = r.actions.toMutableList().apply { add(i + 1, removeAt(i)) })) }, enabled = i < r.actions.lastIndex) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move ${a.label} down", tint = if (i < r.actions.lastIndex) RtColors.TextSecondary else RtColors.TextTertiary.copy(alpha = 0.3f))
                }
                IconButton(onClick = { onChange(r.copy(actions = r.actions.filterIndexed { k, _ -> k != i })) }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove ${a.label}", tint = RtColors.TextSecondary)
                }
            }
            val amounts = when (a) {
                is RoutineAction.MediaVolume -> listOf(30, 50, 70, 100).map { p -> "$p%" to (a.percent == p) to RoutineAction.MediaVolume(p) }
                is RoutineAction.Wait -> listOf(5, 10, 30, 60).map { t -> "$t s" to (a.seconds == t) to RoutineAction.Wait(t) }
                else -> emptyList()
            }
            if (amounts.isNotEmpty()) {
                FlowRow(Modifier.padding(start = 20.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(RtDimens.xs)) {
                    amounts.forEach { (chip, value) ->
                        Pick(chip.first, chip.second) { onChange(r.copy(actions = r.actions.mapIndexed { k, x -> if (k == i) value else x })) }
                    }
                }
            }
        }
        Spacer(Modifier.height(RtDimens.xs))
        SecondaryButton("Add a step", icon = Icons.Rounded.Add, onClick = { stepAt = null; stepDialog = true })
    }

    Spacer(Modifier.height(RtDimens.md))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(RtDimens.sm), verticalArrangement = Arrangement.spacedBy(RtDimens.xs)) {
        PrimaryButton("Test now", icon = Icons.Rounded.PlayArrow, onClick = onTest, enabled = r.actions.isNotEmpty())
        SecondaryButton("Duplicate", onClick = onDuplicate)
        TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = RtColors.Error) }
    }
    if (r.actions.any { it is RoutineAction.OpenApp || it == RoutineAction.OpenMaps }) {
        Spacer(Modifier.height(RtDimens.xs))
        Text("Test now opens apps over this screen; come back with Back.", style = RtType.caption, color = RtColors.TextTertiary)
    }

    if (addingTrigger) {
        AlertDialog(
            onDismissRequest = { addingTrigger = false },
            title = { Text("Add a trigger") },
            text = {
                Column {
                    (RoutineTrigger.entries - r.triggers.toSet()).forEach { t ->
                        Choice(t.label, triggerHint(t)) { addingTrigger = false; onChange(r.copy(triggers = r.triggers + t)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { addingTrigger = false }) { Text("Cancel") } },
        )
    }
    if (stepDialog) {
        val at = stepAt
        AlertDialog(
            onDismissRequest = { stepDialog = false },
            title = { Text(if (at == null) "Add a step" else "Change step ${at + 1}") },
            text = {
                Column {
                    Routines.choices(r.triggers).forEach { a ->
                        Choice(a.label.substringBefore(" 70%").substringBefore(" 10 s"), hint(a)) { stepDialog = false; setStep(a) }
                    }
                    Choice("Open an app…", "Any app on this phone") { stepDialog = false; pickingApp = true }
                }
            },
            confirmButton = { TextButton(onClick = { stepDialog = false }) { Text("Cancel") } },
        )
    }
    if (pickingApp) {
        val apps = remember {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .filter { it.first != context.packageName }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }
        AlertDialog(
            onDismissRequest = { pickingApp = false },
            title = { Text("Open an app") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(apps, key = { it.first }) { (pkg, label) ->
                        Choice(label, null) { pickingApp = false; setStep(RoutineAction.OpenApp(pkg, label)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingApp = false }) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${r.name}\"?") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = RtColors.Error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceEditor(r: Routine, onChange: (Routine) -> Unit) {
    val context = LocalContext.current
    var placeName by remember(r.id) { mutableStateOf(r.place?.name ?: "Home") }
    var locating by remember { mutableStateOf(false) }
    Spacer(Modifier.height(RtDimens.md))
    Label("Where")
    val p = r.place
    if (p != null) {
        Text(
            "${p.name} · within ${p.radiusM} m",
            style = RtType.body,
            color = RtColors.TextPrimary,
        )
        Text("It runs once you've been away and then stop there for 20 s.", style = RtType.caption, color = RtColors.TextSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(RtDimens.xs)) {
            listOf(100, 150, 300).forEach { m -> Pick("$m m", p.radiusM == m) { onChange(r.copy(place = p.copy(radiusM = m))) } }
        }
    } else {
        Text("Stand at the place (home, office) and save it.", style = RtType.caption, color = RtColors.TextSecondary)
    }
    Spacer(Modifier.height(RtDimens.xs))
    OutlinedTextField(
        value = placeName,
        onValueChange = { placeName = it; p?.let { onChange(r.copy(place = it.copy(name = placeName))) } },
        label = { Text("Place name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(RtDimens.xs))
    if (!MyLocation.allowed(context)) {
        Text("Allow location for Keppo Moto to save a place.", style = RtType.caption, color = RtColors.Warning)
    } else {
        SecondaryButton(if (locating) "Finding you…" else if (p == null) "Save where I am now" else "Move it to where I am now", onClick = {
            locating = true
            MyLocation.get(context) { ll ->
                locating = false
                onChange(r.copy(place = RoutinePlace(placeName.ifBlank { "Here" }, ll.latitude, ll.longitude, p?.radiusM ?: 150)))
            }
        })
    }
}

@Composable
private fun Pick(text: String, selected: Boolean, onClick: () -> Unit) = FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(text) },
    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RtColors.PrimaryContainer),
)

@Composable
private fun Choice(title: String, sub: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp)) {
        Text(title, style = RtType.body, color = RtColors.TextPrimary)
        sub?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary) }
    }
}

private fun triggerHint(t: RoutineTrigger): String = when (t) {
    RoutineTrigger.RIDE_START -> "From the app, the widget, the quick tile or auto-start"
    RoutineTrigger.RIDE_END -> "Once the ride is saved"
    RoutineTrigger.ARRIVE -> "A place you save, like home or the office"
}

private fun hint(a: RoutineAction): String? = when (a) {
    RoutineAction.ResumeMusic -> "Whatever you played last: YouTube Music, Spotify…"
    RoutineAction.PauseMusic -> "Pauses what's playing"
    RoutineAction.OpenMaps -> "Google Maps"
    RoutineAction.DoNotDisturb -> "Turned back off when the ride ends"
    is RoutineAction.MediaVolume -> "Put back when the ride ends"
    RoutineAction.EndRide -> "Stops recording and saves the ride"
    is RoutineAction.Wait -> "Before the next step"
    is RoutineAction.OpenApp -> null
}
