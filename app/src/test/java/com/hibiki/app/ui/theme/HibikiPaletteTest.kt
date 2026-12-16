package com.hibiki.app.ui.theme

import com.hibiki.app.audio.ChapterVoice
import com.hibiki.app.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HibikiPaletteTest {

    @Test
    fun toggledThemeModeAlwaysFlipsBetweenWashiAndSumi() {
        assertEquals(ThemeMode.SUMI, toggledThemeMode(isCurrentlyDark = false))
        assertEquals(ThemeMode.WASHI, toggledThemeMode(isCurrentlyDark = true))
    }

    @Test
    fun everyChapterVoiceHasValidDistinctMaterialInWashiAndSumi() {
        for (palette in listOf(WashiPalette, SumiPalette)) {
            val materials = ChapterVoice.entries.map { palette.chimeMaterialFor(it) }
            assertEquals(5, materials.size)
            assertEquals(5, materials.map { it.base }.toSet().size)
            for (mat in materials) {
                assertTrue(mat.fillAlpha in 0.08f..0.30f)
            }
        }
    }
}
