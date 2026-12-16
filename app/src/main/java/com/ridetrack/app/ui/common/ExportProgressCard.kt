package com.ridetrack.app.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.data.export.ExportTask
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType

/** BETA TOOL — floats over every screen while a ride export runs: how far it is, and Cancel. */
@Composable
fun ExportProgressCard(modifier: Modifier = Modifier) {
    val state by ExportTask.state.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = state != null,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it },
        exit = fadeOut() + slideOutVertically { it },
    ) {
        val s = state ?: return@AnimatedVisibility
        Surface(
            color = RtColors.SurfaceRaised,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 8.dp,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 88.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp)) {
                Text(s.title, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                Spacer(Modifier.height(10.dp))
                when {
                    s.error != null -> Text(s.error, style = RtType.caption, color = RtColors.Error, modifier = Modifier.padding(end = 8.dp))
                    s.message != null -> Text(s.message, style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.padding(end = 8.dp))
                    else -> {
                        val step = s.step
                        Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (step == null || step.total == 0) {
                                LinearProgressIndicator(Modifier.weight(1f), color = RtColors.Primary, trackColor = RtColors.Outline)
                            } else {
                                LinearProgressIndicator(
                                    progress = { step.done.toFloat() / step.total },
                                    modifier = Modifier.weight(1f),
                                    color = RtColors.Primary,
                                    trackColor = RtColors.Outline,
                                )
                            }
                            Spacer(Modifier.padding(start = 12.dp))
                            Text(step?.label ?: "Getting ready", style = RtType.caption, color = RtColors.TextSecondary)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (s.running) TextButton(onClick = ExportTask::cancel) { Text("Cancel", color = RtColors.Primary) }
                    else TextButton(onClick = ExportTask::dismiss) { Text("OK", color = RtColors.Primary) }
                }
            }
        }
    }
}
