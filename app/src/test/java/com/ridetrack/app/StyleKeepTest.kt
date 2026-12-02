package com.ridetrack.app

import com.ridetrack.app.studio.ReelJson
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.StudioStyle
import com.ridetrack.app.studio.StyleJson
import com.ridetrack.app.studio.StyleWork
import com.ridetrack.app.studio.Styles
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StyleKeepTest {
    private fun reel(id: String, o: StudioOptions, posted: Boolean = false) = ReelProject(
        id, "r", 0, 0, "t", "", 1, "", "", null, o, null, null, StudioPlan(emptyList(), o.vibe), emptyList(), emptyList(), 20_000, posted = posted,
    )

    private val bold = Styles.builtIns.first { it.id == "hype" }
    private val mine = StudioStyle("st-1", "Night", Vibe.HYPE)

    @Test
    fun `a Reel keeps the style it was made in`() {
        val o = Styles.options(StudioOptions(), mine)
        assertEquals("st-1", o.styleId)
        assertEquals(o, ReelJson.readOptionsJson(ReelJson.writeOptionsJson(o)))
    }

    @Test
    fun `a style's Reels are its own, and older ones in a built-in's look`() {
        val reels = listOf(
            reel("a", Styles.options(StudioOptions(), mine)),
            reel("b", StudioOptions(vibe = Vibe.HYPE)), // before styles were kept: Bold's look
            reel("c", Styles.options(StudioOptions(), bold)),
            reel("d", StudioOptions(vibe = Vibe.FILM)),
            reel("e", Styles.options(StudioOptions(), bold), posted = true),
        )
        assertEquals(listOf("a"), Styles.reelsOf(mine, reels).map { it.id })
        assertEquals(listOf("b", "c", "e"), Styles.reelsOf(bold, reels).map { it.id })
        // Posted ones keep their look when a style is updated.
        assertEquals(listOf("b", "c"), StyleWork.changeable(bold, reels).map { it.id })
    }

    @Test
    fun `built-ins know when they're edited, and when their original was updated`() {
        assertFalse(Styles.edited(bold))
        assertFalse(Styles.edited(bold.copy(favourite = true)))
        val changed = bold.copy(pace = 1.4f)
        assertTrue(Styles.edited(changed))
        assertFalse(Styles.originalUpdated(changed))
        // Changed from version 0 while the app ships version 1: the original moved on.
        assertTrue(Styles.originalUpdated(changed.copy(version = 0)))
        // Files don't mark built-ins (the library does, on loading): the rest reads back.
        assertEquals(changed.copy(builtIn = false), StyleJson.read(StyleJson.write(changed)))
    }

    @Test
    fun `a Reel remembers how it was before a style update`() {
        val r = reel("a", StudioOptions(vibe = Vibe.CHILL))
        val updated = r.copy(lookBefore = ReelJson.write(r))
        val back = ReelJson.read(ReelJson.write(updated))!!
        assertEquals(Vibe.CHILL, ReelJson.read(back.lookBefore!!)!!.options.vibe)
    }
}
