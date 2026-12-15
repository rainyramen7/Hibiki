package com.hibiki.app.ui.theme

import com.hibiki.app.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class HibikiPaletteTest {

    @Test
    fun toggledThemeModeAlwaysFlipsBetweenWashiAndSumi() {
        assertEquals(ThemeMode.SUMI, toggledThemeMode(isCurrentlyDark = false))
        assertEquals(ThemeMode.WASHI, toggledThemeMode(isCurrentlyDark = true))
    }
}
