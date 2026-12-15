package com.hibiki.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.hibiki.app.data.ThemeMode

/**
 * Sumi & Washi color tokens for Hibiki, mapping key focal accents in Display P3 wide gamut.
 */
@Immutable
data class HibikiPalette(
    val isDark: Boolean,
    val background: Color,
    val playfield: Color,
    val playfieldBorder: Color,
    val sheetSurface: Color,
    val ink: Color,
    val inkMuted: Color,
    val stoneFill: Color,
    val stoneShadow: Color,
    val vermilion: Color,
    val chimeBrass: Color,
    val chimeLitGold: Color,
    val ghost: Color,
    val bambooGate: Color,
    val portalIndigo: Color,
    val portalVermilion: Color,
    val switchAccent: Color,
)

private fun p3Color(rgbHex: Int, alpha: Float = 1f): Color {
    val r = ((rgbHex shr 16) and 0xFF) / 255f
    val g = ((rgbHex shr 8) and 0xFF) / 255f
    val b = (rgbHex and 0xFF) / 255f
    return Color(
        red = r,
        green = g,
        blue = b,
        alpha = alpha,
        colorSpace = ColorSpaces.DisplayP3,
    )
}

val WashiPalette = HibikiPalette(
    isDark = false,
    background = Color(0xFFF3EEE4),
    playfield = Color(0xFFECE6D9),
    playfieldBorder = Color(0xFFC7BEB0),
    sheetSurface = Color(0xFFF7F3EB),
    ink = Color(0xFF262421),
    inkMuted = Color(0xFF6F685E),
    stoneFill = Color(0xFFE3DACB),
    stoneShadow = Color(0x2E262421),
    vermilion = p3Color(0xC84B31),
    chimeBrass = p3Color(0xB68B4C),
    chimeLitGold = p3Color(0xD9A441),
    ghost = Color(0xFF9C9386),
    bambooGate = Color(0xFF2E9663),
    portalIndigo = Color(0xFF39567A),
    portalVermilion = p3Color(0xB94B39),
    switchAccent = Color(0xFF267A9E),
)

val SumiPalette = HibikiPalette(
    isDark = true,
    background = Color(0xFF0B0A09),
    playfield = Color(0xFF131210),
    playfieldBorder = Color(0xFF2E2B26),
    sheetSurface = Color(0xFF161513),
    ink = Color(0xFFE5DED0),
    inkMuted = Color(0xFF9E9587),
    stoneFill = Color(0xFF22201D),
    stoneShadow = Color(0x66000000),
    vermilion = p3Color(0xE85D3F),
    chimeBrass = p3Color(0xC9A25B),
    chimeLitGold = p3Color(0xF5CF7B),
    ghost = Color(0xFF7A7268),
    bambooGate = Color(0xFF5AD193),
    portalIndigo = Color(0xFF6E97C8),
    portalVermilion = p3Color(0xDF6E54),
    switchAccent = Color(0xFF55BBE4),
)

val LocalHibikiPalette = compositionLocalOf { WashiPalette }

@Composable
fun isDarkPalette(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.WASHI -> false
    ThemeMode.SUMI -> true
}

/**
 * Resolves the next explicit [ThemeMode] when the user taps the light/dark switcher,
 * guaranteeing every tap visibly flips between Washi light and Sumi dark (no silent
 * no-op transitions through [ThemeMode.SYSTEM]).
 */
fun toggledThemeMode(isCurrentlyDark: Boolean): ThemeMode =
    if (isCurrentlyDark) ThemeMode.WASHI else ThemeMode.SUMI

@Composable
fun HibikiTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val isDark = isDarkPalette(themeMode)
    val palette = if (isDark) SumiPalette else WashiPalette

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.vermilion,
            onPrimary = Color(0xFF0B0A09),
            secondary = palette.chimeBrass,
            onSecondary = Color(0xFF0B0A09),
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.sheetSurface,
            onSurface = palette.ink,
            surfaceVariant = palette.playfield,
            onSurfaceVariant = palette.inkMuted,
            outline = palette.playfieldBorder,
        )
    } else {
        lightColorScheme(
            primary = palette.vermilion,
            onPrimary = Color(0xFFF7F3EB),
            secondary = palette.chimeBrass,
            onSecondary = Color(0xFF262421),
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.sheetSurface,
            onSurface = palette.ink,
            surfaceVariant = palette.playfield,
            onSurfaceVariant = palette.inkMuted,
            outline = palette.playfieldBorder,
        )
    }

    CompositionLocalProvider(LocalHibikiPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
