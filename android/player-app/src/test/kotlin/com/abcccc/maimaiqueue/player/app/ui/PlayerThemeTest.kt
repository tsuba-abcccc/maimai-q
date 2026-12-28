package com.abcccc.maimaiqueue.player.app.ui

import org.junit.Assert.*
import org.junit.Test

class PlayerThemeTest {
    @Test
    fun themeColorsPersistByNameAndUnknownValuesKeepDefaultAppearance() {
        assertEquals(ThemeColor.DEFAULT, ThemeColor.restore(null))
        assertEquals(ThemeColor.DEFAULT, ThemeColor.restore("unknown"))
        ThemeColor.entries.forEach { color ->
            assertEquals(color, ThemeColor.restore(color.name))
            assertEquals(color == ThemeColor.DEFAULT || color == ThemeColor.MONET, color.seed == null)
        }
    }

    @Test
    fun visualEffectsHaveExplicitPrerequisites() {
        assertFalse(Effect.GLASS.available(34, emptySet()))
        assertFalse(Effect.PROGRESSIVE.available(34, setOf(Effect.FLOATING)))
        assertTrue(Effect.GLASS.available(33, setOf(Effect.FLOATING)))
        assertTrue(Effect.PROGRESSIVE.available(33, setOf(Effect.BLUR)))
        assertFalse(Effect.GLASS.available(32, setOf(Effect.FLOATING)))
        assertFalse(Effect.BLUR.available(32, emptySet()))
        assertFalse(Effect.PREDICTIVE.available(33, emptySet()))
        assertTrue(Effect.PREDICTIVE.available(34, emptySet()))
    }
}
