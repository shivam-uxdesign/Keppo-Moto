package com.ridetrack.telemetry.moments

/**
 * Talking at speed. Wind fills the voice range, so the background rises close to the voice and
 * even a shout is only a few dB above it. As the background rises the margin needed comes
 * down (to a third, at least 3 dB), and the voice detector, whose confidence drops in wind,
 * is asked for a little less. Wind alone still doesn't count: it isn't voice-like. Pure.
 */
object VoiceInWind {
    /** At or below this background (dBFS, voice range), no wind: settings apply as they are. */
    const val CALM_DB = -45f
    /** At or above this, heavy wind: the lowest margin and voice bar. */
    const val WINDY_DB = -25f

    /** 0 (calm) .. 1 (heavy wind), from the background level. */
    fun wind(backgroundDb: Float): Float = ((backgroundDb - CALM_DB) / (WINDY_DB - CALM_DB)).coerceIn(0f, 1f)

    /** At or below this speed (km/h), no wind from speed. */
    const val CALM_KMH = 30f
    /** At or above this, full wind from speed. */
    const val WINDY_KMH = 80f

    /**
     * 0 .. 1 from speed alone: the wind is there the moment the bike is fast, while the background
     * takes its 8 s to learn it. Unknown speed adds nothing.
     */
    fun windFromSpeed(speedKmh: Float?): Float =
        if (speedKmh == null) 0f else ((speedKmh - CALM_KMH) / (WINDY_KMH - CALM_KMH)).coerceIn(0f, 1f)

    /** The wind to use: whichever says windier, the background or the speed. */
    fun wind(backgroundDb: Float, speedKmh: Float?): Float = maxOf(wind(backgroundDb), windFromSpeed(speedKmh))

    /** The margin above the background needed in this wind. */
    fun margin(baseDb: Float, wind: Float): Float {
        val lowest = maxOf(3f, baseDb * 0.35f).coerceAtMost(baseDb)
        return baseDb - (baseDb - lowest) * wind.coerceIn(0f, 1f)
    }

    /** How voice-like a chunk must be in this wind (0.5 calm, 0.35 in heavy wind). */
    fun voiceMin(wind: Float): Float = VoiceGate.VOICE_MIN - 0.15f * wind.coerceIn(0f, 1f)
}
