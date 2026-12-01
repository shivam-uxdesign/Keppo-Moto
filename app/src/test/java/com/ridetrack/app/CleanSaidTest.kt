package com.ridetrack.app

import com.ridetrack.app.ui.moments.cleanSaid
import kotlin.test.Test
import kotlin.test.assertEquals

class CleanSaidTest {
    @Test
    fun `fillers go, the words stay`() {
        assertEquals("She's just a nice human yaar.", cleanSaid("Aaaahh Uuuh Hmm she's just a nice human yaar."))
        assertEquals("Paani nahi piya, bhai.", cleanSaid("Umm, paani nahi piya, bhai."))
    }

    @Test
    fun `a sentence the next one starts over is dropped`() {
        assertEquals("Today is the day we ride to the hills.", cleanSaid("Today is the. Today is the day we ride to the hills."))
    }

    @Test
    fun `Hindi words that look like fillers stay`() {
        assertEquals("Aa gaya, ab chalo.", cleanSaid("Aa gaya, ab chalo."))
        assertEquals("Haan bhai.", cleanSaid("Haan bhai."))
        // Doubled words are Hinglish, not a stutter.
        assertEquals("Dheere dheere, chalo chalo.", cleanSaid("Dheere dheere, chalo chalo."))
    }
}
