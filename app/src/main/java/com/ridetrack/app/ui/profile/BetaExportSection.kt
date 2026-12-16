package com.ridetrack.app.ui.profile

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.data.export.ExportTask
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.components.RtCard
import com.ridetrack.app.ui.components.SecondaryButton
import com.ridetrack.app.ui.components.SectionHeader
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType

/** BETA TOOL — shown only in debug/beta builds. Delete with `data/export`. */
@Composable
fun BetaExportSection(showHeader: Boolean = true) {
    val context = LocalContext.current
    val container = appContainer()
    val export by ExportTask.state.collectAsStateWithLifecycle()
    val busy = export?.running == true

    if (showHeader) SectionHeader("Beta tools")
    RtCard {
        Text("Export ride data", style = RtType.bodyStrong, color = RtColors.TextPrimary)
        Text(
            "Creates a ZIP with every saved ride (JSON, CSV and GPX) and opens the share sheet. For beta testing — this tool will be removed.",
            style = RtType.caption,
            color = RtColors.TextSecondary,
        )
        Spacer(Modifier.height(14.dp))
        SecondaryButton(
            if (busy) "Exporting…" else "Export all rides",
            onClick = { ExportTask.start(context, container) },
            icon = Icons.Outlined.IosShare,
            enabled = !busy,
        )
    }
}

