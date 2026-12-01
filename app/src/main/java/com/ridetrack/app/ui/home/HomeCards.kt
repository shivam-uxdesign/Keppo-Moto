package com.ridetrack.app.ui.home

import com.ridetrack.app.ui.format.Units
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.components.Label
import com.ridetrack.app.ui.components.PrimaryButton
import com.ridetrack.app.ui.components.RouteThumbnail
import com.ridetrack.app.ui.components.RtCard
import com.ridetrack.app.ui.components.SecondaryButton
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlin.math.abs

/**
 * Will everything record? One quiet line when it will; otherwise each problem with its fix,
 * and the other checks as chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadinessCard(checks: List<ReadyCheck>, onFix: (ReadyFix) -> Unit, modifier: Modifier = Modifier) {
    if (checks.isEmpty()) return
    val problems = checks.filter { it.state == CheckState.PROBLEM }
    if (problems.isEmpty()) {
        Row(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(20.dp).background(RtColors.Ok.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Check, contentDescription = null, tint = RtColors.Ok, modifier = Modifier.size(13.dp)) }
            Spacer(Modifier.width(8.dp))
            Text(
                Readiness.summary(checks),
                style = RtType.caption,
                color = RtColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Readiness.offer(checks)?.let { o ->
            Text(
                "${o.label} · ${o.fixLabel}",
                style = RtType.caption,
                color = RtColors.Primary,
                modifier = Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button) { o.fix?.let(onFix) }.padding(horizontal = 4.dp),
            )
        }
        return
    }
    RtCard(modifier) {
        Label("Before you ride")
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            problems.forEach { p ->
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(RtColors.Error.copy(alpha = 0.08f))
                        .border(1.dp, RtColors.Error.copy(alpha = 0.25f), shape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(p.problem ?: p.label, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                    p.detail?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary) }
                    val fix = p.fix
                    if (fix != null && p.fixLabel != null) {
                        Text(
                            p.fixLabel,
                            style = RtType.bodyStrong,
                            color = RtColors.Primary,
                            modifier = Modifier.padding(top = 4.dp).clickable(role = Role.Button) { onFix(fix) },
                        )
                    }
                }
            }
        }
        // The rest folds into one line: the problem stays the only thing that needs reading.
        val rest = checks - problems.toSet()
        if (rest.isNotEmpty()) {
            var all by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = RtColors.Ok, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(restSummary(rest), style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (all) "Hide" else "See all",
                    style = RtType.button,
                    color = RtColors.Primary,
                    modifier = Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button) { all = !all }.padding(horizontal = 4.dp),
                )
            }
            if (all) {
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rest.forEach { CheckChip(it) }
                }
            }
        }
    }
}

/** "Everything else is ready · 7 checks", or how many still wait for the ride. */
internal fun restSummary(rest: List<ReadyCheck>): String {
    val waiting = rest.count { it.state != CheckState.OK }
    val n = rest.size
    return if (waiting == 0) "Everything else is ready · $n ${if (n == 1) "check" else "checks"}"
    else "${n - waiting} ready · $waiting sorted on the ride"
}

@Composable
private fun CheckChip(c: ReadyCheck) {
    val ok = c.state == CheckState.OK
    Row(
        Modifier
            .background(RtColors.SurfaceRaised, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (ok) "✓" else "…", style = RtType.caption, color = if (ok) RtColors.Ok else RtColors.Warning)
        Spacer(Modifier.width(5.dp))
        Text(c.label, style = RtType.caption, color = if (ok) RtColors.TextSecondary else RtColors.Warning)
    }
}

/** A stop at a petrol pump after a ride: was it a fill-up? */
@Composable
fun FuelPromptCard(prompt: com.ridetrack.app.fuel.FuelPrompt, onAdd: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    RtCard(modifier) {
        Label("Fuel")
        Text(
            "Filled up at ${prompt.station}?",
            style = RtType.bodyStrong,
            color = RtColors.TextPrimary,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            Format.timeOfDay(prompt.timeMillis) + (prompt.amount?.let { " · ${com.ridetrack.app.fuel.Fuel.money(it)} on your card" } ?: ""),
            style = RtType.caption,
            color = RtColors.TextSecondary,
        )
        // Side by side; stacked on small phones or with large text, so the labels never cut off.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(top = 12.dp)) {
            if (maxWidth < 300.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Add fill-up", onAdd, Modifier.fillMaxWidth())
                    SecondaryButton("Not a fill-up", onDismiss, Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Add fill-up", onAdd, Modifier.weight(1f))
                    SecondaryButton("Not a fill-up", onDismiss, Modifier.weight(1f))
                }
            }
        }
    }
}

/** Quick switches above Start: Moments, and "Film when I speak" while Moments is on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MomentsToggles(
    moments: Boolean,
    voice: Boolean,
    onMoments: (Boolean) -> Unit,
    onVoice: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** Keep moving (test builds with the Google key): on, starting a ride asks Where to? first. Null hides it. */
    keepMoving: Boolean? = null,
    onKeepMoving: (Boolean) -> Unit = {},
) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleChip("Moments", moments, Icons.Outlined.Videocam) { onMoments(!moments) }
        if (moments) ToggleChip("Film when I speak", voice, Icons.Outlined.Mic) { onVoice(!voice) }
        keepMoving?.let { on -> ToggleChip("Keep moving", on, Icons.Outlined.Directions) { onKeepMoving(!on) } }
    }
}

@Composable
private fun ToggleChip(label: String, on: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(if (on) RtColors.Primary.copy(alpha = 0.16f) else RtColors.Surface)
            .border(1.dp, if (on) RtColors.Primary.copy(alpha = 0.5f) else RtColors.Hairline, shape)
            .toggleable(value = on, role = Role.Switch, onValueChange = { onClick() })
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) RtColors.Primary else RtColors.TextTertiary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = RtType.caption, color = if (on) RtColors.TextPrimary else RtColors.TextSecondary)
        Spacer(Modifier.width(6.dp))
        Text(if (on) "On" else "Off", style = RtType.caption, color = if (on) RtColors.Primary else RtColors.TextTertiary)
    }
}

/**
 * The latest ride, compact: route thumbnail on the left, name and details on the right, the
 * numbers underneath. [justRode] adds Share and Open, and a close.
 */
@Composable
fun LastRideCard(
    last: LastRide,
    bikeName: String?,
    /** "≈0.6 L · ₹57", once the fuel log knows the bike's mileage. */
    fuelLine: String?,
    /** The bike's route colour. */
    routeColor: androidx.compose.ui.graphics.Color,
    justRode: Boolean,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onReel: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val r = last.ride
    RtCard(modifier, onClick = if (justRode && last.moments.size < 2) null else onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(RtColors.SurfaceRaised),
            ) {
                RouteThumbnail(last.route, Modifier.fillMaxSize().padding(8.dp), color = routeColor)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(if (justRode) "Just now" else "Last ride", Modifier.weight(1f))
                    if (justRode) {
                        Icon(
                            Icons.Outlined.Close, contentDescription = "Close",
                            tint = RtColors.TextTertiary,
                            modifier = Modifier.size(18.dp).clickable(role = Role.Button, onClick = onClose),
                        )
                    }
                }
                Text(
                    r.name,
                    style = RtType.bodyStrong,
                    color = RtColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(Format.rideDate(r.startTimeMillis), style = RtType.caption, color = RtColors.TextSecondary, maxLines = 1)
                val details = listOfNotNull(
                    bikeName,
                    fuelLine,
                    last.moments.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "moment" else "moments"}" },
                ).joinToString(" · ")
                if (details.isNotEmpty()) {
                    Text(details, style = RtType.caption, color = RtColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        val lean = listOfNotNull(r.stats.maxLeftLeanDeg, r.stats.maxRightLeanDeg).maxOfOrNull { abs(it) }
        Row(Modifier.padding(top = 14.dp)) {
            Num(Format.distanceValue(r.stats.distanceM), Units.distanceUnit)
            Num(Format.duration(r.stats.movingMillis), "riding")
            Num(Format.speedValue(r.stats.maxSpeedMps), "top " + Units.speedUnit)
            Num(Format.leanMagnitude(lean), "max lean")
        }
        if (justRode) {
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // With clips, the Reel leads; the card itself still opens the ride.
                if (last.moments.size >= 2) {
                    PrimaryButton("Make a Reel", onReel, Modifier.weight(1f), icon = Icons.Outlined.Movie)
                    SecondaryButton("Share ride", onShare, Modifier.weight(1f))
                } else {
                    PrimaryButton("Share ride", onShare, Modifier.weight(1f), icon = Icons.Outlined.IosShare)
                    SecondaryButton("Open ride", onOpen, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Num(value: String, label: String) {
    Column(Modifier.weight(1f)) {
        Text(value, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1)
        Text(label, style = RtType.caption, color = RtColors.TextTertiary, maxLines = 1)
    }
}

/** Odometer and the rider's reminders for the selected bike, most due first. */
@Composable
fun BikeCareCard(
    bikeName: String,
    odometerKm: Double?,
    care: List<CareStatus>,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    onDone: ((CareItem) -> Unit)? = null,
    onUndo: ((CareItem) -> Unit)? = null,
    now: Long = System.currentTimeMillis(),
) {
    RtCard(modifier, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The label keeps its room; the bike's name and odometer shorten instead.
            Label("Bike care")
            Spacer(Modifier.width(12.dp))
            Text(
                listOfNotNull(bikeName, odometerKm?.let { BikeCare.km(it) }).joinToString(" · "),
                style = RtType.caption,
                color = RtColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
        if (care.isEmpty()) {
            Text(
                "Set reminders for chain lube, oil and service. They count down with every ride.",
                style = RtType.caption,
                color = RtColors.TextSecondary,
                modifier = Modifier.padding(top = 8.dp),
            )
            return@RtCard
        }
        Column(Modifier.padding(top = 10.dp)) {
            care.take(3).forEachIndexed { k, st ->
                if (k > 0) androidx.compose.material3.HorizontalDivider(color = RtColors.Outline.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 10.dp))
                CareRow(st, now = now, onDone = onDone?.let { f -> { f(st.item) } }, onUndo = onUndo?.let { f -> { f(st.item) } })
            }
        }
    }
}

/**
 * A reminder: a ring to tap when it's done (ticked today, with Undo), its name, where it stands
 * ("Due now · last done 2 Nov", "Done today, 25 Nov · was 9 Nov · next 9 Dec") and a bar. Without
 * [onDone] it shows a plain icon instead of the ring.
 */
@Composable
fun CareRow(st: CareStatus, now: Long = System.currentTimeMillis(), onDone: (() -> Unit)? = null, onUndo: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    val doneToday = BikeCare.doneToday(st.item, now)
    val (head, tail) = BikeCare.line(st, now)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onDone != null) {
            // The ring: tap when it's done; ticked once it is.
            Box(
                Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable(enabled = !doneToday, role = Role.Checkbox, onClickLabel = "Mark ${st.item.name} done", onClick = onDone),
                contentAlignment = Alignment.Center,
            ) {
                if (doneToday) {
                    Box(Modifier.size(26.dp).background(RtColors.Primary, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, contentDescription = "Done", tint = RtColors.OnPrimary, modifier = Modifier.size(16.dp))
                    }
                } else {
                    Box(Modifier.size(26.dp).border(2.dp, if (st.due) RtColors.Warning else RtColors.TextTertiary, androidx.compose.foundation.shape.CircleShape))
                }
            }
        } else {
            Box(
                Modifier.size(34.dp).background(RtColors.SurfaceRaised, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Build, contentDescription = null, tint = if (st.due) RtColors.Warning else RtColors.TextSecondary, modifier = Modifier.size(17.dp)) }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(st.item.name, style = RtType.bodyStrong, color = RtColors.TextPrimary)
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    withStyle(androidx.compose.ui.text.SpanStyle(color = when { doneToday -> RtColors.Primary; st.due -> RtColors.Warning; else -> RtColors.TextSecondary })) { append(head) }
                    withStyle(androidx.compose.ui.text.SpanStyle(color = RtColors.TextSecondary)) { append(tail) }
                },
                style = RtType.caption,
            )
            Box(
                Modifier
                    .padding(top = 5.dp)
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(RtColors.SurfaceRaised),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(st.used.coerceIn(0.02f, 1f))
                        .height(5.dp)
                        .background(if (st.used >= 0.8f) RtColors.Warning else RtColors.Primary, RoundedCornerShape(3.dp)),
                )
            }
        }
        if (doneToday && onUndo != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                "Undo", style = RtType.button, color = RtColors.TextPrimary,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(RtColors.SurfaceRaised).clickable(role = Role.Button, onClick = onUndo).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        trailing()
    }
}

@Composable
fun MilestonesCard(milestones: List<Milestone>, modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null) {
    if (milestones.isEmpty()) return
    RtCard(modifier, onClick = onOpen) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            milestones.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).background(RtColors.Warning.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Star, contentDescription = null, tint = RtColors.Warning, modifier = Modifier.size(17.dp)) }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(m.title, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                        Text(m.detail, style = RtType.caption, color = RtColors.TextSecondary)
                    }
                }
            }
        }
    }
}

/** "This week  1 ride · 29.8 km · 44 min". */
@Composable
fun WeekLine(week: PeriodStats, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("This week", style = RtType.body, color = RtColors.TextPrimary, modifier = Modifier.weight(1f))
        Text(
            if (week.rides == 0) "No rides yet"
            else "${week.rides} ${if (week.rides == 1) "ride" else "rides"} · ${Format.distance(week.distanceM)} · ${Format.duration(week.movingMillis)}",
            style = RtType.caption,
            color = RtColors.TextSecondary,
        )
    }
}

/** After about a tank's distance with no fill-up recorded. */
@Composable
fun FuelNudgeCard(nudge: com.ridetrack.app.fuel.Nudge, onAdd: () -> Unit, onNotYet: () -> Unit, modifier: Modifier = Modifier) {
    RtCard(modifier) {
        Label("Fuel")
        Text("Did you fill up?", style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.padding(top = 4.dp))
        Text(
            "${Format.distance(nudge.sinceKm * 1000)} since your last fill-up; you usually fill up every ${Format.distance(nudge.usualKm * 1000)}.",
            style = RtType.caption,
            color = RtColors.TextSecondary,
        )
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(top = 12.dp)) {
            if (maxWidth < 300.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Add fill-up", onAdd, Modifier.fillMaxWidth())
                    SecondaryButton("Not yet", onNotYet, Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Add fill-up", onAdd, Modifier.weight(1f))
                    SecondaryButton("Not yet", onNotYet, Modifier.weight(1f))
                }
            }
        }
    }
}
