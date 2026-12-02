package com.ridetrack.app

import com.ridetrack.app.studio.ReelJson
import com.ridetrack.app.studio.ReelProject
import com.ridetrack.app.studio.StudioOptions
import com.ridetrack.app.studio.StudioPlan
import com.ridetrack.app.studio.TextEffect
import com.ridetrack.app.studio.TextItem
import com.ridetrack.app.studio.TextLook
import com.ridetrack.app.studio.TextTools
import com.ridetrack.app.studio.Vibe
import kotlin.test.Test
import kotlin.test.assertEquals

class TextCardTest {
    private val plan = StudioPlan(emptyList(), Vibe.VLOG, texts = listOf(TextItem("a", 0, 1_000, "One"), TextItem("b", 2_000, 3_000, "Two")))

    @Test
    fun `a change goes to one text, or the whole track`() {
        val one = TextTools.edit(plan, "a", all = false) { it.copy(opacity = 0.5f) }
        assertEquals(listOf(0.5f, 1f), one.texts.map { it.opacity })
        val all = TextTools.edit(plan, "a", all = true) { it.copy(opacity = 0.5f) }
        assertEquals(listOf(0.5f, 0.5f), all.texts.map { it.opacity })
    }

    @Test
    fun `an effect on the style's look switches it to plain letters`() {
        val t = TextTools.effect(TextItem("a", 0, 1, "x"), TextEffect.NEON)
        assertEquals(TextLook.PLAIN, t.look)
        assertEquals(TextLook.BOX, TextTools.effect(TextItem("a", 0, 1, "x", look = TextLook.BOX), TextEffect.SHADOW).look)
    }

    @Test
    fun `opacity and effect are saved with the Reel`() {
        val p = plan.copy(texts = listOf(TextItem("a", 0, 1_000, "One", opacity = 0.4f, effect = TextEffect.GLOW)))
        val r = ReelProject("r", null, 0, 0, "t", "", 1, "", "", null, StudioOptions(), null, null, p, emptyList(), emptyList(), 1_000)
        val back = ReelJson.read(ReelJson.write(r))!!.plan.texts.single()
        assertEquals(0.4f, back.opacity, 0.001f)
        assertEquals(TextEffect.GLOW, back.effect)
    }
}
