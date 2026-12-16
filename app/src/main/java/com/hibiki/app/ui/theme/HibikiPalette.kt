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
import com.hibiki.app.audio.ChapterVoice
import com.hibiki.app.data.ThemeMode

/**
 * Per-chapter chime material color tokens (Direction B): distinct tactile material tint per
 * instrument voice while harmonizing with the Sumi & Washi palette.
 */
@Immutable
data class ChimeMaterial(
    val base: Color,
    val lit: Color,
    val fillAlpha: Float,
)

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
    val kotoMaterial: ChimeMaterial,
    val bowlMaterial: ChimeMaterial,
    val bambooMaterial: ChimeMaterial,
    val bellMaterial: ChimeMaterial,
    val ensembleMaterial: ChimeMaterial,
) {
    fun chimeMaterialFor(voice: ChapterVoice): ChimeMaterial = when (voice) {
        ChapterVoice.ANGLE -> kotoMaterial
        ChapterVoice.STONE -> bowlMaterial
        ChapterVoice.GATE -> bambooMaterial
        ChapterVoice.FOLD -> bellMaterial
        ChapterVoice.RESONANCE -> ensembleMaterial
    }
}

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
    kotoMaterial = ChimeMaterial(
        base = p3Color(0xBD863B),
        lit = p3Color(0xE2A93B),
        fillAlpha = 0.14f,
    ),
    bowlMaterial = ChimeMaterial(
        base = p3Color(0x9A6F46),
        lit = p3Color(0xD49A4A),
        fillAlpha = 0.16f,
    ),
    bambooMaterial = ChimeMaterial(
        base = p3Color(0x6E8544),
        lit = p3Color(0xB3B842),
        fillAlpha = 0.15f,
    ),
    bellMaterial = ChimeMaterial(
        base = p3Color(0x6D8299),
        lit = p3Color(0x6BA7D6),
        fillAlpha = 0.16f,
    ),
    ensembleMaterial = ChimeMaterial(
        base = p3Color(0xC18B34),
        lit = p3Color(0xE6AE35),
        fillAlpha = 0.18f,
    ),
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
    kotoMaterial = ChimeMaterial(
        base = p3Color(0xD6A456),
        lit = p3Color(0xF7CE72),
        fillAlpha = 0.16f,
    ),
    bowlMaterial = ChimeMaterial(
        base = p3Color(0xC08E62),
        lit = p3Color(0xF0BC7A),
        fillAlpha = 0.18f,
    ),
    bambooMaterial = ChimeMaterial(
        base = p3Color(0x9DB86B),
        lit = p3Color(0xD7E67A),
        fillAlpha = 0.16f,
    ),
    bellMaterial = ChimeMaterial(
        base = p3Color(0x9AB8D4),
        lit = p3Color(0xCAE4FF),
        fillAlpha = 0.18f,
    ),
    ensembleMaterial = ChimeMaterial(
        base = p3Color(0xDFB35B),
        lit = p3Color(0xFFE08A),
        fillAlpha = 0.20f,
    ),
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
