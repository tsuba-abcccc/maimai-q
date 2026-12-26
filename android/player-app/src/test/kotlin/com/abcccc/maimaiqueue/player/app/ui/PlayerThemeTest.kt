package com.abcccc.maimaiqueue.player.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

class PlayerThemeTest {
    @Test
    fun previewShowsAnOpenQueueWithPlayingAndWaitingPlayers() {
        val view = previewQueueView()
        assertEquals(true, view.state?.terminalOnline)
        assertEquals(true, view.state?.registrationOpen)
        val machine = view.machines.single()
        assertEquals(2, machine.playing.size)
        assertEquals(2, machine.waitingPositions.size)
        assertEquals(4, machine.registrationCount)
    }

    @Test
    fun scaleIsClampedAndEmptyInputKeepsPreviousScale() {
        assertEquals(80, pagePercent("20", 100))
        assertEquals(110, pagePercent("200", 100))
        assertEquals(93, pagePercent("93", 100))
        assertEquals(96, pagePercent("", 96))
    }

    @Test
    fun scaleSliderValueBecomesWholePercentWithinRange() {
        assertEquals(80, pageScalePercent(0.8f))
        assertEquals(90, pageScalePercent(0.9f))
        assertEquals(100, pageScalePercent(1f))
        assertEquals(95, pageScalePercent(0.95f))
        assertEquals(110, pageScalePercent(1.1f))
        assertEquals(80, pageScalePercent(0.5f))
        assertEquals(110, pageScalePercent(1.5f))
    }

    @Test
    fun specPickerOnlyOffersSupportedCombinations() {
        assertEquals(listOf("SPEC_2026"), ThemePaletteStyle.Cmf.specOptions())
        assertEquals(listOf("SPEC_2021"), ThemePaletteStyle.Monochrome.specOptions())
        assertEquals(listOf("SPEC_2021", "SPEC_2025"), ThemePaletteStyle.Vibrant.specOptions())
        assertEquals(4, ThemePaletteStyle.entries.count { it.specOptions().size == 2 })
    }

    @Test
    fun allSeedsHaveDistinctLabelsAndValues() {
        assertEquals(16, seeds.distinct().size)
        assertEquals(seeds.size, seedNames.distinct().size)
        assertEquals(0L, seeds.first())
    }
}
