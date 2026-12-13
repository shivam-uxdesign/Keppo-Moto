package com.ridetrack.app.ui.profile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ridetrack.app.diag.CameraCheck
import com.ridetrack.app.ui.components.RtCard
import com.ridetrack.app.ui.components.SecondaryButton
import com.ridetrack.app.ui.components.SectionHeader
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.launch

/** Test builds: runs [CameraCheck] (v2) and shares its report (step 0 of dual camera and 0.5×). */
@Composable
fun CameraCheckSection(rideActive: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf<String?>(null) }
    var report by rememberSaveable { mutableStateOf<String?>(null) }

    fun start() {
        if (running) return
        running = true
        report = null
        scope.launch {
            report = runCatching { CameraCheck(context).run { step = it } }
                .getOrElse { "Camera check stopped: ${it.javaClass.simpleName}: ${it.message}" }
            running = false
            step = null
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else report = "Camera permission is needed for the check."
    }

    SectionHeader("Camera check (test builds)")
    RtCard {
        Text("Both cameras and the wide lens", style = RtType.bodyStrong, color = RtColors.TextPrimary)
        Text(
            "Films a few seconds from each camera, then both together, to see what this phone allows, and reads heat and your recent rides' Moments logs. Two 5-second front-camera clips are saved to Movies/Keppo camera check to compare. Takes about a minute; keep the app open.",
            style = RtType.caption,
            color = RtColors.TextSecondary,
        )
        Spacer(Modifier.height(14.dp))
        SecondaryButton(
            when {
                running -> step ?: "Checking…"
                rideActive -> "Can't run during a ride"
                else -> "Run camera check"
            },
            onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) start()
                else ask.launch(Manifest.permission.CAMERA)
            },
            icon = Icons.Outlined.CameraAlt,
            enabled = !running && !rideActive,
        )
        report?.let { text ->
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                "Share the result",
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    context.startActivity(Intent.createChooser(send, "Share camera check").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
                icon = Icons.Outlined.IosShare,
            )
            Spacer(Modifier.height(12.dp))
            SelectionContainer {
                Text(
                    text,
                    style = RtType.caption.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp),
                    color = RtColors.TextSecondary,
                )
            }
        }
    }
}
