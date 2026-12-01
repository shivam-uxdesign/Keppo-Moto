package com.ridetrack.app.ui.profile

import com.ridetrack.app.ui.format.Units
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PictureInPicture
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Settings as SettingsIcon
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.ui.draw.clip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.BuildConfig
import com.ridetrack.app.data.AppTheme
import com.ridetrack.app.data.LiveMetric
import com.ridetrack.app.data.PhotoInterval
import com.ridetrack.app.data.Settings
import com.ridetrack.app.ui.appViewModel
import com.ridetrack.app.ui.components.EmptyState
import com.ridetrack.app.ui.components.InfoRow
import com.ridetrack.app.ui.components.RtCard
import com.ridetrack.app.ui.components.ScreenHeader
import com.ridetrack.app.ui.components.SectionHeader
import com.ridetrack.app.ui.components.StatTile
import com.ridetrack.app.ui.components.TwoColumn
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtDimens
import com.ridetrack.app.ui.theme.RtType

/** The pages behind the rows on You (and Settings, Rides › Your riding). */
enum class ProfilePage(val route: String, val title: String) {
    STATISTICS("statistics", "Your riding"),
    ACHIEVEMENTS("achievements", "Achievements"),
    SETTINGS("settings", "Settings"),
    RIDING("riding", "Riding"),
    MOMENTS("moments", "Moments"),
    SAFETY("safety", "Safety"),
    ROUTINES("routines", "Routines"),
    PRO("pro-plan", "Keppo Moto Pro"),
    SYNC("sync", "Your data"),
    APPEARANCE("appearance", "Appearance"),
    DEVELOPER("developer", "Developer"),
    ABOUT("about", "About and diagnostics"),
    ERRORS("errors", "Error log"),
    ;

    companion object {
        fun of(route: String?) = entries.firstOrNull { it.route == route }
    }
}

/**
 * You (was Profile and Bike): the bike, then safety, then everything else behind four rows.
 * Totals and badges moved to Rides › Your riding; the settings live on Settings.
 */
@Composable
fun ProfileScreen(onOpenPage: (ProfilePage) -> Unit, onOpenBike: () -> Unit) {
    val vm = appViewModel { ProfileViewModel(it) }
    val s by vm.state.collectAsStateWithLifecycle()
    val st = s.settings
    val bikesVm = appViewModel { com.ridetrack.app.ui.bike.BikesViewModel(it) }
    val bikes by bikesVm.state.collectAsStateWithLifecycle()
    val fuel by bikesVm.fuel.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val bike = bikes.bikes.firstOrNull { it.id == bikes.selectedId }
    val due = bike?.let { b -> bikes.care[b.id].orEmpty().count { it.due } } ?: 0
    YouContent(
        YouData(
            loading = bikes.loading,
            bikeName = bike?.displayName,
            bikePhoto = bike?.photoFile,
            bikeLine = bike?.let { b ->
                listOfNotNull(
                    bikes.odometers[b.id]?.let { "${Format.odometer(it)} ${Units.distanceUnit}" },
                    fuel.mileage[b.id]?.kmPerLitre?.let { "${String.format(java.util.Locale.US, "%.1f", Units.economy(it))} ${Units.economyUnit}" },
                ).joinToString(" · ").ifEmpty { null }
            },
            careDue = due,
            bikeCount = bikes.bikes.size,
            crashAlertsOn = st.safety.crashDetection,
            contactNames = st.safety.contacts.map { it.name },
            fullScreenOff = android.os.Build.VERSION.SDK_INT >= 34 &&
                context.getSystemService(android.app.NotificationManager::class.java)?.canUseFullScreenIntent() == false,
            proSummary = proSummary(),
            dataSummary = syncSummary(st),
            aboutSummary = aboutSummary(),
        ),
        onOpenPage = onOpenPage,
        onOpenBike = onOpenBike,
    )
}

/** Everything You shows, worked out (so the page can be drawn in screenshot tests). */
data class YouData(
    val loading: Boolean = false,
    val bikeName: String? = null,
    val bikePhoto: String? = null,
    /** "33,551 km · 15.5 km/l". */
    val bikeLine: String? = null,
    val careDue: Int = 0,
    val bikeCount: Int = 0,
    val crashAlertsOn: Boolean = false,
    val contactNames: List<String> = emptyList(),
    val fullScreenOff: Boolean = false,
    val proSummary: String = "",
    val dataSummary: String = "",
    val aboutSummary: String = "",
)

@Composable
fun YouContent(d: YouData, onOpenPage: (ProfilePage) -> Unit, onOpenBike: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = RtDimens.screenPadding),
    ) {
        ScreenHeader("You")

        SectionHeader("Your bike")
        RtCard(onClick = onOpenBike) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.ridetrack.app.ui.components.BikeImage(
                    d.bikePhoto,
                    Modifier.size(width = 72.dp, height = 54.dp).clip(RoundedCornerShape(10.dp)).background(RtColors.SurfaceRaised),
                    maxEdge = 300,
                    iconSize = 22.dp,
                )
                Spacer(Modifier.width(RtDimens.sm))
                Column(Modifier.weight(1f)) {
                    if (d.bikeName == null) {
                        Text(if (d.loading) " " else "Add your bike", style = RtType.bodyStrong, color = RtColors.TextPrimary)
                        Text("Every ride is saved against a bike", style = RtType.caption, color = RtColors.TextSecondary)
                    } else {
                        Text(d.bikeName, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1)
                        d.bikeLine?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary) }
                        if (d.careDue > 0) Text(if (d.careDue == 1) "1 care item due" else "${d.careDue} care items due", style = RtType.caption, color = RtColors.Warning)
                        if (d.bikeCount > 1) Text("${d.bikeCount} bikes", style = RtType.caption, color = RtColors.TextTertiary)
                    }
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = RtColors.TextSecondary)
            }
        }

        SectionHeader("Safety")
        SafetyCard(d, onClick = { onOpenPage(ProfilePage.SAFETY) })

        Group("Everything else") {
            NavRow(Icons.Outlined.SettingsIcon, "Settings", "Riding, pop-up HUD, Moments, routines, appearance") { onOpenPage(ProfilePage.SETTINGS) }
            Line()
            NavRow(Icons.Outlined.StarOutline, "Keppo Moto Pro", d.proSummary) { onOpenPage(ProfilePage.PRO) }
            Line()
            NavRow(Icons.Outlined.Storage, "Your data", d.dataSummary) { onOpenPage(ProfilePage.SYNC) }
            Line()
            NavRow(Icons.Outlined.Info, "About and diagnostics", d.aboutSummary) { onOpenPage(ProfilePage.ABOUT) }
        }
        Spacer(Modifier.height(RtDimens.lg))
    }
}

/** You › Safety: whether alerts are on and who gets the text, with the lock-screen warning when it applies. */
@Composable
private fun SafetyCard(d: YouData, onClick: () -> Unit) {
    val on = d.crashAlertsOn
    RtCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).background((if (on) RtColors.Primary else RtColors.Warning).copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Shield, contentDescription = null, tint = if (on) RtColors.Primary else RtColors.Warning, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(RtDimens.sm))
            Column(Modifier.weight(1f)) {
                Text(if (on) "Crash alerts on" else "Crash alerts off", style = RtType.bodyStrong, color = RtColors.TextPrimary)
                Text(safetyWho(d.contactNames, on), style = RtType.caption, color = RtColors.TextSecondary)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = RtColors.TextSecondary)
        }
        if (on && d.fullScreenOff) {
            Spacer(Modifier.height(RtDimens.sm))
            Row(
                Modifier.fillMaxWidth().background(RtColors.Warning.copy(alpha = 0.12f), RoundedCornerShape(10.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = RtColors.Warning, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Allow full-screen alerts so the countdown shows on a locked phone", style = RtType.caption, color = RtColors.Warning)
            }
        }
    }
}

/** "Reema and Aayush get a text with where you are". */
internal fun safetyWho(names: List<String>, on: Boolean): String {
    val who = names.map { it.trim().substringBefore(' ').ifEmpty { "Your contact" } }
    return when {
        who.isEmpty() -> if (on) "No one gets a text yet: add a contact" else "Add who gets the text, then turn it on. Free, no account"
        !on -> "Turned off: ${who.size} ${if (who.size == 1) "contact" else "contacts"} set"
        who.size == 1 -> "${who[0]} gets a text with where you are"
        else -> "${who.dropLast(1).joinToString(", ")} and ${who.last()} get a text with where you are"
    }
}

@Composable
private fun proSummary(): String {
    val c = com.ridetrack.app.ui.appContainer()
    val pro by c.entitlements.pro.collectAsStateWithLifecycle()
    return when {
        c.entitlements.subscribed && pro -> "Active"
        pro -> "Free in the beta"
        else -> "Free plan · one Reel a week"
    }
}

@Composable
private fun aboutSummary(): String {
    val errors = com.ridetrack.app.ui.appContainer().errors
    val logged = errors.entries.collectAsStateWithLifecycle().value
    val seenAt = errors.seenAt.collectAsStateWithLifecycle().value
    val fresh = logged.count { it.timeMillis > seenAt }
    return "Version ${BuildConfig.VERSION_NAME} · " + if (fresh > 0) "$fresh new in the error log" else "error log"
}

/** You › Settings: what happens while you ride, then the app itself. */
@Composable
private fun SettingsPage(st: Settings, onOpenPage: (ProfilePage) -> Unit, onOpenHudSettings: () -> Unit) {
    Group("While you ride") {
        NavRow(Icons.Outlined.TwoWheeler, "Riding", ridingSummary(st)) { onOpenPage(ProfilePage.RIDING) }
        Line()
        NavRow(Icons.Outlined.PictureInPicture, "Pop-up HUD", if (st.hud.enabled) "On · ${st.hud.layout.label}" else "Off", onOpenHudSettings)
        Line()
        NavRow(Icons.Outlined.Videocam, "Moments", momentsSummary(st)) { onOpenPage(ProfilePage.MOMENTS) }
        Line()
        NavRow(Icons.Outlined.AutoMode, "Routines", routinesSummary(st.routines)) { onOpenPage(ProfilePage.ROUTINES) }
    }
    Group("App") {
        NavRow(Icons.Outlined.Palette, "Appearance", st.appTheme.label + " · " + Units.distanceUnit) { onOpenPage(ProfilePage.APPEARANCE) }
        Line()
        NavRow(Icons.Outlined.Code, "Developer", if (st.demoMode) "Demo mode on" else "Demo mode, testing") { onOpenPage(ProfilePage.DEVELOPER) }
    }
    Text(
        "Safety and your bike have their own place on You. Diagnostics and the error log are under About.",
        style = RtType.caption,
        color = RtColors.TextTertiary,
        modifier = Modifier.padding(top = RtDimens.sm, start = 4.dp, end = 4.dp),
    )
}

/** One of the pages behind You (and Rides › Your riding). */
@Composable
fun ProfilePageScreen(
    page: ProfilePage,
    onBack: () -> Unit,
    onOpenPage: (ProfilePage) -> Unit = {},
    onOpenHudSettings: () -> Unit = {},
    onOpenRecentlyDeleted: () -> Unit = {},
    onOpenPaywall: () -> Unit = {},
) {
    val vm = appViewModel { ProfileViewModel(it) }
    val s by vm.state.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = RtDimens.screenPadding),
    ) {
        // Moments has its own sub-pages and a "How Moments works" sheet (ⓘ).
        var momentsSub by rememberSaveable { mutableStateOf<MomentsSub?>(null) }
        var how by remember { mutableStateOf(false) }
        // Routines: one routine open in its editor.
        var routine by rememberSaveable { mutableStateOf<String?>(null) }
        androidx.activity.compose.BackHandler(enabled = momentsSub != null) { momentsSub = null }
        androidx.activity.compose.BackHandler(enabled = routine != null) { routine = null }
        ScreenHeader(
            momentsSub?.title ?: if (routine != null) "Routine" else page.title,
            onBack = { if (momentsSub != null) momentsSub = null else if (routine != null) routine = null else onBack() },
            actions = {
                if (page == ProfilePage.MOMENTS && momentsSub == null) {
                    IconButton(onClick = { how = true }) { Icon(Icons.Outlined.Info, contentDescription = "How Moments works", tint = RtColors.TextSecondary) }
                }
            },
        )
        when (page) {
            // Your riding: the totals, then the badges (one page; it was Profile's card and Achievements).
            ProfilePage.STATISTICS -> {
                StatisticsPage(s)
                Spacer(Modifier.height(RtDimens.md))
                AchievementsPage()
            }
            ProfilePage.ACHIEVEMENTS -> AchievementsPage()
            ProfilePage.SETTINGS -> SettingsPage(s.settings, onOpenPage, onOpenHudSettings)
            ProfilePage.PRO -> ProSection(onUnlock = onOpenPaywall)
            ProfilePage.RIDING -> RidingPage(s, vm)
            ProfilePage.MOMENTS -> MomentsSection(s, vm, showHeader = false, sub = momentsSub, onSub = { momentsSub = it }, showHow = how, onHowDismiss = { how = false })
            ProfilePage.SAFETY -> SafetySection(s, vm, showHeader = false)
            ProfilePage.ROUTINES -> RoutinesPage(routine) { routine = it }
            ProfilePage.SYNC -> {
                JournalSection(s, vm)
                BackupSection(s, vm)
                Spacer(Modifier.height(RtDimens.md))
                RtCard(contentPadding = PaddingValues(horizontal = RtDimens.cardPadding, vertical = 4.dp)) {
                    NavRow(Icons.Outlined.DeleteOutline, "Recently deleted", "Kept for 30 days", onOpenRecentlyDeleted)
                }
            }
            ProfilePage.APPEARANCE -> AppearancePage(s, vm)
            ProfilePage.DEVELOPER -> DeveloperPage(s, vm)
            ProfilePage.ABOUT -> {
                RtCard(contentPadding = PaddingValues(horizontal = RtDimens.cardPadding, vertical = 4.dp)) {
                    NavRow(Icons.Outlined.BugReport, "Error log", errorLogSummary()) { onOpenPage(ProfilePage.ERRORS) }
                }
                Spacer(Modifier.height(RtDimens.md))
                AboutPage()
            }
            ProfilePage.ERRORS -> ErrorLogPage()
        }
        Spacer(Modifier.height(RtDimens.lg))
    }
}

// ---- Summaries (one line under each row) ---------------------------------------------------

@Composable
private fun errorLogSummary(): String {
    val errors = com.ridetrack.app.ui.appContainer().errors
    val logged = errors.entries.collectAsStateWithLifecycle().value
    val seenAt = errors.seenAt.collectAsStateWithLifecycle().value
    val fresh = logged.count { it.timeMillis > seenAt }
    return when {
        logged.isEmpty() -> "No errors"
        fresh > 0 -> "$fresh new · ${logged.size} recorded"
        else -> "${logged.size} recorded · tap to send"
    }
}

internal fun ridingSummary(s: Settings): String = listOf(
    if (s.autoPause) "Auto pause on" else "Auto pause off",
    if (s.breakMinutes > 0) "breaks after ${s.breakMinutes} min" else "no breaks",
).joinToString(" · ")

internal fun momentsSummary(s: Settings): String {
    val m = s.moments
    if (!m.enabled) return "Off"
    val events = listOf(m.braking, m.acceleration, m.lean).count { it }
    return listOfNotNull(
        "On",
        when (events) {
            0 -> null
            1 -> "1 event"
            else -> "$events events"
        },
        "voice".takeIf { m.voice },
        if (m.photos == PhotoInterval.OFF) null else "photos every ${m.photos.label}",
    ).joinToString(" · ")
}

internal fun safetySummary(s: Settings): String {
    val sf = s.safety
    val contacts = when (sf.contacts.size) {
        0 -> "no contacts"
        1 -> "1 contact"
        else -> "${sf.contacts.size} contacts"
    }
    return if (sf.crashDetection) "Crash detection on · $contacts" else "Crash detection off · $contacts"
}

internal fun syncSummary(s: Settings): String = listOf(
    if (s.journalSharing) "Journal on" else "Journal off",
    when {
        s.backup.email == null -> "Drive not connected"
        s.backup.lastSuccessMillis == null -> "not backed up yet"
        else -> "backed up ${DateUtils.getRelativeTimeSpanString(s.backup.lastSuccessMillis)}"
    },
).joinToString(" · ")

// ---- Pages ---------------------------------------------------------------------------------

@Composable
private fun StatisticsPage(s: ProfileUiState) {
    val t = s.totals
    if (t == null) {
        if (!s.loading) {
            EmptyState(
                "No statistics yet",
                "Your totals will appear here after your first recorded ride. Demo rides are not counted.",
                icon = Icons.Outlined.QueryStats,
            )
        }
        return
    }
    TwoColumn(
        left = { StatTile("Total rides", t.rideCount.toString(), it) },
        right = { StatTile("Total distance", Format.distanceValue(t.distanceM), it, unit = Units.distanceUnit) },
    )
    Spacer(Modifier.height(RtDimens.cardSpacing))
    TwoColumn(
        left = { StatTile("Riding time", Format.duration(t.movingMillis), it) },
        right = { StatTile("Longest ride", t.longestRideM?.let(Format::distanceValue) ?: Format.DASH, it, unit = Units.distanceUnit) },
    )
    Spacer(Modifier.height(RtDimens.cardSpacing))
    TwoColumn(
        left = { StatTile("Max speed", Format.speedValue(t.maxSpeedMps), it, unit = Units.speedUnit) },
        right = { StatTile("Total stops", t.totalStops.toString(), it) },
    )
    Spacer(Modifier.height(RtDimens.cardSpacing))
    RtCard {
        InfoRow("Distance this month", Format.distance(t.distanceThisMonthM))
        Line()
        InfoRow("Rides this month", t.ridesThisMonth.toString())
        Line()
        InfoRow("Average ride distance", Format.distanceOrDash(t.averageRideM))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RidingPage(s: ProfileUiState, vm: ProfileViewModel) {
    RtCard {
        Text("Start a ride faster", style = RtType.bodyStrong, color = RtColors.TextPrimary)
        Text(
            "Each of these opens Keppo Moto and starts after a 3 s countdown you can cancel:\n" +
                "• The Keppo Moto widget on your home screen (long-press the home screen › Widgets).\n" +
                "• Long-press the app icon › Start ride.\n" +
                "• The Start ride tile in Quick Settings (swipe down, edit the tiles).\n" +
                "• \"Hey Google, start a ride on Keppo Moto\" (when the app is installed from the Play Store). " +
                "If your phone's assistant doesn't follow it, make a routine in the Google app: " +
                "when you say \"Let's ride\", open the Keppo Moto shortcut Start ride.",
            style = RtType.caption,
            color = RtColors.TextSecondary,
        )
    }
    Spacer(Modifier.height(RtDimens.md))
    RtCard {
        ToggleRow(
            "Auto pause",
            "Show the ride as paused when you've been stopped for a few seconds. The ride never ends on its own.",
            s.settings.autoPause,
            vm::setAutoPause,
        )
        Line()
        Column(Modifier.padding(vertical = 12.dp)) {
            Text("Breaks", style = RtType.bodyStrong, color = RtColors.TextPrimary)
            Text(
                "A stop this long counts as a break, kept out of your riding time. Taking the phone off the mount starts a break sooner. It resumes when you ride on.",
                style = RtType.caption,
                color = RtColors.TextSecondary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            ChoiceRow(listOf(0, 3, 5, 10), s.settings.breakMinutes, { if (it == 0) "Off" else "$it min" }, enabled = true, onPick = vm::setBreakMinutes)
        }
        Line()
        ToggleRow("G-force indicator", "Show the G-force dot on the live ride screen.", s.settings.showGForceIndicator, vm::setGIndicator)
    }
    SectionHeader("Live ride metrics")
    RtCard {
        Text(
            "Choose up to ${LiveMetric.MAX_VISIBLE} extra metrics. Speed, lean, distance, average speed and ride time are always shown.",
            style = RtType.caption,
            color = RtColors.TextSecondary,
        )
        Spacer(Modifier.height(RtDimens.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(RtDimens.xs), verticalArrangement = Arrangement.spacedBy(RtDimens.xs)) {
            LiveMetric.entries.forEach { m ->
                val selected = m in s.settings.liveMetrics
                FilterChip(
                    selected = selected,
                    onClick = { vm.toggleMetric(m) },
                    enabled = selected || s.settings.liveMetrics.size < LiveMetric.MAX_VISIBLE,
                    label = { Text(m.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RtColors.Primary.copy(alpha = 0.18f),
                        selectedLabelColor = RtColors.Primary,
                        labelColor = RtColors.TextSecondary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun AppearancePage(s: ProfileUiState, vm: ProfileViewModel) {
    RtCard {
        Text("Theme", style = RtType.bodyStrong, color = RtColors.TextPrimary)
        Text("The ride screen, pop-up HUD and crash alert stay dark either way.", style = RtType.caption, color = RtColors.TextSecondary)
        Spacer(Modifier.height(RtDimens.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(RtDimens.xs)) {
            AppTheme.entries.forEach { t ->
                FilterChip(
                    selected = s.settings.appTheme == t,
                    onClick = { vm.setAppTheme(t) },
                    label = { Text(t.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RtColors.PrimaryContainer,
                        selectedLabelColor = RtColors.TextPrimary,
                        labelColor = RtColors.TextSecondary,
                    ),
                )
            }
        }
    }
    Spacer(Modifier.height(RtDimens.md))
    RtCard {
        ToggleRow(
            "Match the app to my bike",
            "Buttons, tabs and the pop-up take the colour of the bike you ride. Change a bike's colour in You › Your bike › Edit.",
            s.settings.matchAppToBike,
            vm::setMatchAppToBike,
        )
    }
    Spacer(Modifier.height(RtDimens.md))
    RtCard {
        val country = com.ridetrack.app.ui.format.Units.country
        val auto = com.ridetrack.app.ui.format.Units.defaultFor(country)
        Text("Units", style = RtType.bodyStrong, color = RtColors.TextPrimary)
        Text("Speed and distance everywhere: the pop-up, rides, share cards and Reels.", style = RtType.caption, color = RtColors.TextSecondary)
        Spacer(Modifier.height(RtDimens.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(RtDimens.xs)) {
            (listOf(null) + com.ridetrack.app.ui.format.UnitSystem.entries).forEach { u ->
                FilterChip(
                    selected = s.settings.units == u,
                    onClick = { vm.setUnits(u) },
                    label = { Text(u?.label ?: "Automatic (${if (auto == com.ridetrack.app.ui.format.UnitSystem.IMPERIAL) "mi" else "km"})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RtColors.PrimaryContainer,
                        selectedLabelColor = RtColors.TextPrimary,
                        labelColor = RtColors.TextSecondary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun DeveloperPage(s: ProfileUiState, vm: ProfileViewModel) {
    RtCard {
        ToggleRow(
            "Demo mode",
            if (s.rideActive) "Can't be changed during a ride."
            else "Record simulated rides to try the app without riding. Demo rides are labelled DEMO and excluded from your statistics.",
            s.settings.demoMode,
            vm::setDemoMode,
            enabled = !s.rideActive,
        )
        if (s.settings.demoMode) {
            ToggleRow(
                "Simulated OBD",
                "Demo rides also send engine RPM and gear, so you can try the rev meter on the ride screen and pop-up.",
                s.settings.demoObd,
                vm::setDemoObd,
                enabled = !s.rideActive,
            )
        }
        ToggleRow(
            "Share demo rides with Keppo Journal",
            "For testing: demo rides appear in Keppo Journal (marked DEMO in ride.json). Drive backup still skips them.",
            s.settings.journalShareDemo,
            vm::setJournalShareDemo,
        )
    }
    if (BuildConfig.DEBUG || BuildConfig.TEST_BUILD) BetaExportSection()
    // Keep moving, step 0: Google's traffic logged on rides to a destination.
    if (BuildConfig.TEST_BUILD) KeepMovingSection()
    if (BuildConfig.TEST_BUILD) {
        // Try the app as a free rider would see it (no Gemini, no automatic Reels).
        val ent = com.ridetrack.app.ui.appContainer().entitlements
        val pro by ent.pro.collectAsStateWithLifecycle()
        ToggleRow(
            "Act as a free rider (test builds)",
            "Turns off everything Pro: Gemini captions, the petrol price lookup and Studio's automatic ideas.",
            !pro,
            { ent.actAsFree = it },
        )
        val free = com.ridetrack.app.ui.appContainer().freeReels
        val usedAt by free.usedAt.collectAsStateWithLifecycle()
        ToggleRow(
            "This week's free Reel is made (test builds)",
            "Off gives a free rider their weekly Reel again, to try the lock and the paywall.",
            usedAt != null && !free.available(),
            { made -> if (made) free.markUsed() else free.reset() },
        )
    }
}

@Composable
private fun AboutPage() {
    RtCard {
        InfoRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TAG})")
    }
    SectionHeader("Privacy")
    RtCard {
        Text(
            "Your rides are stored only on this phone. Keppo Moto has no account, and recording works fully offline. " +
                "Map backgrounds are downloaded from OpenFreeMap's servers (OpenStreetMap data) when you view a map. " +
                "Drive backup, if you turn it on, goes to your own Google Drive. " +
                "Studio and Pro's captions and petrol prices use Google's Gemini, only after you agree: then the sound of talking clips, a few frames and ride details are sent to Google for the answer. " +
                "Crash reports, if allowed (below), go to Google's Firebase Crashlytics.",
            style = RtType.body,
            color = RtColors.TextSecondary,
        )
        Spacer(Modifier.height(RtDimens.sm))
        Text(
            "Lean angle and G-force are estimates from phone sensors, not certified measurements. Crash detection is a best-effort aid: it can miss a crash or raise a false alarm, and it doesn't replace calling emergency services.",
            style = RtType.body,
            color = RtColors.TextSecondary,
        )
    }
    Spacer(Modifier.height(RtDimens.sm))
    val reports = com.ridetrack.app.ui.appContainer().crashReports
    val choice by reports.choice.collectAsStateWithLifecycle()
    ToggleRow(
        "Send crash reports",
        "If the app crashes: what it was doing and your phone model, to Google's Firebase Crashlytics. Never your rides, places, videos or messages.",
        choice ?: reports.on,
        { reports.set(it) },
    )
    LegalSection()
}

// ---- Building blocks -----------------------------------------------------------------------

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionHeader(title)
    RtCard(contentPadding = PaddingValues(horizontal = RtDimens.cardPadding, vertical = 4.dp), content = content)
}

@Composable
private fun NavRow(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .background(RtColors.SurfaceRaised, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = RtColors.TextPrimary, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(RtDimens.sm))
        Column(Modifier.weight(1f)) {
            Text(title, style = RtType.bodyStrong, color = RtColors.TextPrimary)
            Text(summary, style = RtType.caption, color = RtColors.TextSecondary, maxLines = 2)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = RtColors.TextSecondary)
    }
}

@Composable
internal fun ToggleRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = RtType.bodyStrong, color = if (enabled) RtColors.TextPrimary else RtColors.TextTertiary)
            Text(description, style = RtType.caption, color = RtColors.TextSecondary)
        }
        Spacer(Modifier.width(RtDimens.md))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = RtColors.Primary, checkedThumbColor = RtColors.OnPrimary),
        )
    }
}

@Composable
private fun Line() = HorizontalDivider(color = RtColors.Outline.copy(alpha = 0.6f))
