package com.ridetrack.app.hud

import java.util.Locale

/**
 * The pop-up's top row, as text. Pure, so it is unit-tested.
 *
 * Left is the ride: "Riding 00:00", "Stopped 00:00", "Paused 00:00", "On a break 05:00", or amber
 * "GPS lost" while it is lost. Right is the camera: "cam" when idle, "cam 00:12" while filming
 * (an event clip counts from its look-back), "3", "2", "1" before a photo, then "photo".
 * With the phone's own mic recording, it's blue: "cam · phone" when idle and a blue timer while
 * filming, so it's clear the sound isn't from the DJI. When the phone is hot and video is filmed
 * small, the idle label is amber "cam · hot".
 */
object HudTopRow {
    enum class Tone { TEXT, MUTED, DIM, WARNING, PAUSED, REC, ACCENT, PHONE }

    data class Label(val text: String, val tone: Tone)

    /** How long "photo" stays after a photo is taken. */
    const val PHOTO_SHOWN_MILLIS = 1_500L

    fun left(data: HudData): Label = when (data.status) {
        HudStatus.GPS_LOST -> Label("GPS lost", Tone.WARNING)
        HudStatus.STOPPED -> Label("Stopped " + clock(data.stoppedForMillis ?: 0), Tone.PAUSED)
        HudStatus.BREAK -> Label("On a break " + clock(data.stoppedForMillis ?: 0), Tone.PAUSED)
        HudStatus.PAUSED -> Label("Paused " + clock(data.elapsedMillis ?: 0), Tone.WARNING)
        HudStatus.RECORDING -> Label("Riding " + clock(data.elapsedMillis ?: 0), Tone.TEXT)
    }

    fun right(data: HudData): Label {
        val now = data.nowMillis
        val video = data.video
        val clipStart = data.clipStartMillis
        val photoAt = data.photoAtMillis
        val photoTaken = data.photoTakenAtMillis
        val filming = if (data.phoneMic) Tone.PHONE else Tone.REC
        return when {
            // Waking the camera (from rest, or the first moments of a video): never a silent grey.
            video != null && video.starting -> Label("cam · starting", filming)
            video != null -> Label("cam " + clock(video.elapsedMillis) + if (video.back) " · back" else "", if (video.paused) Tone.WARNING else filming)
            clipStart != null -> Label("cam " + clock(now - clipStart), filming)
            photoAt != null && now < photoAt -> Label(((photoAt - now + 999) / 1000).coerceIn(1, 3).toString(), Tone.ACCENT)
            photoTaken != null && now >= photoTaken && now - photoTaken < PHOTO_SHOWN_MILLIS -> Label("photo", Tone.ACCENT)
            data.camera == CameraIndicator.OFF -> Label("cam", Tone.DIM)
            data.lowQuality -> Label("cam · hot", Tone.WARNING)
            data.phoneMic -> Label("cam · phone", Tone.PHONE)
            else -> Label("cam", Tone.MUTED)
        }
    }

    /** "00:42", "12:05", "1:02:05". */
    fun clock(millis: Long): String {
        val total = (millis / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%02d:%02d", m, s)
    }
}
