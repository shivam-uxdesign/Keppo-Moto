package com.ridetrack.app.ui.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.sp
import com.ridetrack.app.moments.MomentSource
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.rememberHaptics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ridetrack.app.data.HudLayout
import com.ridetrack.app.data.HudSettings
import com.ridetrack.app.data.HudSize
import com.ridetrack.app.hud.HudData
import com.ridetrack.app.ui.theme.RideDark

/** Callbacks from the pop-up's quick controls. */
interface HudControlActions {
    fun setLayout(layout: HudLayout)
    fun setSize(size: HudSize)
    fun setOpacity(percent: Int)
    fun hideForRide()
    fun openApp()
    fun closeControls()
    fun recordVideo()
    fun pauseVideo()
    fun resumeVideo()
    fun stopVideo()
    fun flipCamera()
    fun reconnectMic()
    /** "Filled up": noted for the amount after the ride. */
    fun filledUp() {}
    /** The app swapped the mics: put them back as they were set. */
    fun undoMicSwap() {}
    /** The app swapped the mics: keep it, hide the note. */
    fun dismissMicSwap() {}
    /** The voice dial under the pop-up: 0 as measured, higher needs crisper sound to start a video. */
    fun setVoiceLevel(level: Int) {}
}

@Composable
fun HudOverlayContent(
    data: HudData,
    settings: HudSettings,
    collapsed: Boolean,
    controlsOpen: Boolean,
    actions: HudControlActions,
    viewfinder: ImageBitmap? = null,
    onButtonsTop: (Float) -> Unit = {},
) {
    RideDark {
        // As wide as the card: notes under it wrap to the card's width instead of widening the pop-up.
        Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalAlignment = Alignment.CenterHorizontally) {
            ScaledBy(settings.size.scale) {
                val video = data.video
                when {
                    collapsed && !controlsOpen -> HudBubble(data, settings)
                    // A chain of events keeps the normal card: its top row counts the video.
                    video != null && video.source != MomentSource.EVENT -> ViewfinderCard(data, video, viewfinder)
                    else -> HudCard(data, settings)
                }
            }
            if (!collapsed && !controlsOpen) {
                ScaledBy(settings.size.scale) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        VideoButtons(data, actions, Modifier.onGloballyPositioned { onButtonsTop(it.positionInRoot().y) })
                        if (data.voiceOn) VoiceDialRow(data.voiceLevel, actions::setVoiceLevel)
                        data.savedNote?.let { SavedNote(it) }
                        if (data.micsSwapped) MicSwapNote(onUndo = actions::undoMicSwap, onOk = actions::dismissMicSwap)
                    }
                }
            } else {
                SideEffect { onButtonsTop(Float.MAX_VALUE) }
            }
            if (controlsOpen) {
                Spacer(Modifier.height(8.dp))
                HudControls(
                    settings = settings,
                    onLayout = actions::setLayout,
                    onSize = actions::setSize,
                    onOpacity = actions::setOpacity,
                    onHide = actions::hideForRide,
                    onOpenApp = actions::openApp,
                    onClose = actions::closeControls,
                    missingMic = data.micFallback,
                    onReconnectMic = actions::reconnectMic,
                    onFilledUp = actions::filledUp,
                )
            }
        }
    }
}

/**
 * Scales dp and sp together so the card's layout size changes, not just its drawing. The
 * phone's larger text makes the whole card bigger (up to 30%) rather than the text alone,
 * which would no longer fit the card's fixed width.
 */
@Composable
fun ScaledBy(scale: Float, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    val text = d.fontScale.coerceIn(1f, MAX_TEXT_GROWTH)
    CompositionLocalProvider(LocalDensity provides Density(d.density * scale * text, 1f), content = content)
}

private const val MAX_TEXT_GROWTH = 1.3f

/**
 * Under the card: a record button that films a video (saved as a moment); while filming,
 * Pause/Resume and Stop. A GPS-lost video stops by itself, so it only offers Stop.
 */
@Composable
private fun VideoButtons(data: HudData, actions: HudControlActions, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val video = data.video
    Row(modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (video == null) {
            RoundButton("Record a video moment", Color(0xE60C0C0E), border = Color.White, borderWidth = 3.dp, size = 60.dp, onClick = { haptics.confirm(); actions.recordVideo() }) {
                Box(Modifier.size(22.dp).background(Color(0xFFFF3B3B), CircleShape))
            }
        } else {
            if (video.source == MomentSource.MANUAL) {
                RoundButton(
                    if (video.paused) "Resume filming" else "Pause filming",
                    if (video.paused) RtColors.Primary else Color(0xE60C0C0E),
                    onClick = { haptics.tick(); if (video.paused) actions.resumeVideo() else actions.pauseVideo() },
                ) {
                    Icon(
                        if (video.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = if (video.paused) RtColors.OnPrimary else Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            RoundButton("Stop and save the video", Color(0xE60C0C0E), onClick = { haptics.confirm(); actions.stopVideo() }) {
                Box(Modifier.size(18.dp).background(RtColors.Error, RoundedCornerShape(4.dp)))
            }
            // Your video: the back camera for the road ahead, or filming off the bike.
            if (video.source == MomentSource.MANUAL && !video.starting) {
                RoundButton(if (video.back) "Switch to the selfie camera" else "Switch to the back camera", Color(0xE60C0C0E), onClick = { haptics.tick(); actions.flipCamera() }) {
                    Icon(Icons.Rounded.Cameraswitch, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/**
 * The app found the helmet mic on the side set as Engine and swapped them: says so, and stays
 * (a one-off note is easy to miss while riding) until Undo or OK.
 */
@Composable
private fun MicSwapNote(onUndo: () -> Unit, onOk: () -> Unit) {
    val haptics = rememberHaptics()
    Column(
        Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xEB0C0C0E))
            .border(1.dp, RtColors.Warning.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Mics were swapped · your voice was on the engine side. Fixed",
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = Color.White,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            NoteButton("Undo", "Undo the mic swap") { haptics.tick(); onUndo() }
            NoteButton("OK", "Keep the mic swap") { haptics.tick(); onOk() }
        }
    }
}

/**
 * The voice dial, for testing which level suits the helmet: − and + either side of the level
 * (0 as measured; each step needs 1 dB crisper sound before a video starts). Meant for stops.
 */
@Composable
private fun VoiceDialRow(level: Int, onLevel: (Int) -> Unit) {
    val haptics = rememberHaptics()
    Row(
        Modifier
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xEB0C0C0E))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DialButton("−", "Voice dial down: hears more", enabled = level > 0) { haptics.tick(); onLevel(level - 1) }
        Text(
            "Voice $level",
            fontSize = 14.sp,
            color = Color.White,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.width(76.dp).semantics { contentDescription = "Voice dial $level of ${com.ridetrack.app.data.VoiceDial.MAX}" },
        )
        DialButton("+", "Voice dial up: fewer false starts", enabled = level < com.ridetrack.app.data.VoiceDial.MAX) { haptics.tick(); onLevel(level + 1) }
    }
}

@Composable
private fun DialButton(text: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 24.sp, color = if (enabled) RtColors.Primary else Color.White.copy(alpha = 0.3f), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    }
}

@Composable
private fun NoteButton(text: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 13.sp, color = RtColors.Primary, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    }
}

@Composable
private fun SavedNote(text: String) {
    // The card's width (the column is as wide as the card), wrapping onto up to three lines.
    Text(
        text,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = Color.White,
        maxLines = 3,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xEB0C0C0E))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun RoundButton(
    label: String,
    background: Color,
    border: Color = Color.White.copy(alpha = 0.12f),
    borderWidth: Dp = 1.dp,
    size: Dp = 56.dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(background)
            .border(borderWidth, border, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}
