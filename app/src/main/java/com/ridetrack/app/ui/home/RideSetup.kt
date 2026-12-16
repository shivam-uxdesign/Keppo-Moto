package com.ridetrack.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridetrack.app.ui.components.Label
import com.ridetrack.app.ui.components.RtCard
import com.ridetrack.app.ui.profile.ToggleRow
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType

/** The switches for the next ride. Null hides one (both cameras on phones that can't; Keep moving without the key). */
data class RideToggles(
    val moments: Boolean,
    val bothCameras: Boolean?,
    val voice: Boolean,
    val keepMoving: Boolean?,
)

/** The top line of the ride setup card: what needs fixing, or that the bike is ready. */
internal data class SetupHeadline(val title: String, val detail: String, val problems: Int)

internal fun setupHeadline(checks: List<ReadyCheck>): SetupHeadline {
    val problems = checks.filter { it.state == CheckState.PROBLEM }
    val rest = checks.size - problems.size
    val restText = "$rest other ${if (rest == 1) "check" else "checks"} ready"
    return when (problems.size) {
        0 -> {
            val offer = Readiness.offer(checks)
            if (offer != null) SetupHeadline("Ready to ride", "${offer.label} · ${offer.fixLabel}", 0)
            else SetupHeadline("Ready to ride", "All ${checks.size} checks passed", 0)
        }
        1 -> SetupHeadline(problems[0].problem ?: problems[0].label, restText, 1)
        else -> SetupHeadline("${problems.size} things to fix", problems.joinToString(" · ") { it.label }, problems.size)
    }
}

/**
 * Before you ride, in one small card: one line for the checks (tap it for Ride setup) and the
 * four switches for this ride as icons, so each is one tap.
 */
@Composable
fun RideSetupCard(
    checks: List<ReadyCheck>,
    toggles: RideToggles,
    onMoments: (Boolean) -> Unit,
    onBothCameras: (Boolean) -> Unit,
    onVoice: (Boolean) -> Unit,
    onKeepMoving: (Boolean) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val head = setupHeadline(checks)
    RtCard(modifier, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 14.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClickLabel = "Open ride setup", onClick = onOpen)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (head.problems == 0) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = RtColors.Ok, modifier = Modifier.size(20.dp))
            } else {
                Box(Modifier.padding(horizontal = 5.dp).size(10.dp).background(RtColors.Error, CircleShape))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(head.title, style = RtType.bodyStrong, color = RtColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(head.detail, style = RtType.caption, color = RtColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RtColors.TextSecondary)
        }
        HorizontalDivider(Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 12.dp), color = RtColors.Hairline)
        Row(Modifier.fillMaxWidth()) {
            IconToggle("Moments", Icons.Outlined.Videocam, toggles.moments, enabled = true, onMoments, Modifier.weight(1f))
            toggles.bothCameras?.let { on -> IconToggle("Both cams", Icons.Outlined.Cameraswitch, on, enabled = toggles.moments, onBothCameras, Modifier.weight(1f)) }
            IconToggle("When I speak", Icons.Outlined.Mic, toggles.voice, enabled = toggles.moments, onVoice, Modifier.weight(1f))
            toggles.keepMoving?.let { on -> IconToggle("Keep moving", Icons.Outlined.Directions, on, enabled = true, onKeepMoving, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun IconToggle(label: String, icon: ImageVector, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier) {
    val lit = on && enabled
    Column(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(16.dp))
            .toggleable(value = lit, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(if (lit) RtColors.PrimaryContainer else RtColors.SurfaceRaised, CircleShape)
                .border(1.dp, if (lit) RtColors.Primary.copy(alpha = 0.4f) else RtColors.Outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (lit) RtColors.Primary else RtColors.TextSecondary, modifier = Modifier.size(22.dp))
        }
        Text(
            label,
            style = RtType.caption.copy(fontSize = RtType.label.fontSize, lineHeight = RtType.label.lineHeight),
            color = if (lit) RtColors.TextPrimary else RtColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Ride setup: the same switches with their full names, then every check with its fix. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideSetupSheet(
    checks: List<ReadyCheck>,
    toggles: RideToggles,
    onMoments: (Boolean) -> Unit,
    onBothCameras: (Boolean) -> Unit,
    onVoice: (Boolean) -> Unit,
    onKeepMoving: (Boolean) -> Unit,
    onFix: (ReadyFix) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = RtColors.SurfaceRaised,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text("Ride setup", style = RtType.headline, color = RtColors.TextPrimary)
            Spacer(Modifier.height(16.dp))
            Label("This ride")
            ToggleRow("Moments", "Films itself on hard braking and deep lean", toggles.moments, onMoments)
            toggles.bothCameras?.let { on ->
                Line()
                ToggleRow("Both cameras", if (toggles.moments) "Film the road and you together" else "Turn on Moments first", on && toggles.moments, onBothCameras, enabled = toggles.moments)
            }
            Line()
            ToggleRow("Film when I speak", if (toggles.moments) "Starts a clip when you talk" else "Turn on Moments first", toggles.voice && toggles.moments, onVoice, enabled = toggles.moments)
            toggles.keepMoving?.let { on ->
                Line()
                ToggleRow("Keep moving", "Slide to ride opens Where to? first", on, onKeepMoving)
            }
            Spacer(Modifier.height(20.dp))
            Label("Checks")
            Spacer(Modifier.height(4.dp))
            checks.forEach { c -> CheckRow(c, onFix) }
        }
    }
}

@Composable
private fun CheckRow(c: ReadyCheck, onFix: (ReadyFix) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(24.dp).padding(top = 2.dp), contentAlignment = Alignment.Center) {
            when (c.state) {
                CheckState.OK -> Icon(Icons.Rounded.Check, contentDescription = "Ready", tint = RtColors.Ok, modifier = Modifier.size(18.dp))
                CheckState.WAIT -> Box(Modifier.padding(top = 4.dp).size(9.dp).background(RtColors.Warning, CircleShape))
                CheckState.PROBLEM -> Box(Modifier.padding(top = 4.dp).size(9.dp).background(RtColors.Error, CircleShape))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (c.state == CheckState.PROBLEM) c.problem ?: c.label else c.label,
                style = if (c.state == CheckState.OK) RtType.body else RtType.bodyStrong,
                color = if (c.state == CheckState.OK) RtColors.TextSecondary else RtColors.TextPrimary,
            )
            if (c.state != CheckState.OK) c.detail?.let { Text(it, style = RtType.caption, color = RtColors.TextSecondary) }
            val fix = c.fix
            if (c.state != CheckState.OK && fix != null && c.fixLabel != null) {
                Text(
                    c.fixLabel,
                    style = RtType.bodyStrong,
                    color = RtColors.Primary,
                    modifier = Modifier.padding(top = 2.dp).clickable(role = Role.Button) { onFix(fix) }.padding(vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun Line() = HorizontalDivider(color = RtColors.Hairline)
