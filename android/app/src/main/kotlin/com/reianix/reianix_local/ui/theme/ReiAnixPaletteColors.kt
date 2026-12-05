package com.reianix.reianix_local.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.reianix.reianix_local.data.settings.ReiAnixPalette
import com.reianix.reianix_local.ui.collector.rememberCollectorRewards

internal val LocalReiAnixPalette = staticCompositionLocalOf<ReiAnixPalette?> { null }

internal val ReiAnixPalette.swatch: Color
    get() = when (this) {
        ReiAnixPalette.DEFAULT -> ReiAnixTokens.Colors.primary
        ReiAnixPalette.WHITE -> Color(0xFFF4F4F4)
        ReiAnixPalette.CRIMSON -> Color(0xFFFF6B73)
        ReiAnixPalette.OCEAN -> Color(0xFF54B5EC)
        ReiAnixPalette.VIOLET -> Color(0xFFBE91FF)
        ReiAnixPalette.EMERALD -> Color(0xFF52CD9A)
        ReiAnixPalette.AMBER -> Color(0xFFFFBE60)
        ReiAnixPalette.ROSE -> Color(0xFFF988B1)
        ReiAnixPalette.DANDELION_YELLOW -> Color(0xFFF5BB00)
        ReiAnixPalette.DARK_GREEN -> Color(0xFF004500)
        ReiAnixPalette.MAROON -> Color(0xFF451010)
        ReiAnixPalette.NAVY_BLUE -> Color(0xFF000080)
        ReiAnixPalette.GREY -> Color(0xFF515151)
        ReiAnixPalette.BROWN -> Color(0xFF622C00)
        ReiAnixPalette.PERIWINKLE -> Color(0xFF5664B7)
        ReiAnixPalette.TURQUOISE -> Color(0xFF00BFA5)
        ReiAnixPalette.APPLE_GREEN -> Color(0xFF48E484)
        ReiAnixPalette.LAVENDER -> Color(0xFF6F55AF)
    }

internal val ReiAnixPalette.darkAccent: Color
    get() {
        val color = swatch
        val luminance = color.luminance()
        val minimumLuminance = 0.20f
        if (luminance >= minimumLuminance) return color

        // Blend in linear sRGB so low-luminance shades stay visible on the dark UI.
        val whiteAlpha = (minimumLuminance - luminance) / (1f - luminance)
        return Color.White.convert(ColorSpaces.LinearSrgb).copy(alpha = whiteAlpha)
            .compositeOver(color.convert(ColorSpaces.LinearSrgb))
            .convert(ColorSpaces.Srgb)
    }

internal fun ReiAnixPalette.applyAccentTo(base: ColorScheme, dark: Boolean): ColorScheme {
    if (this == ReiAnixPalette.DEFAULT) return base

    val color = swatch
    val lightAccent = if (color.luminance() <= 0.175f) color else lerp(color, Color.Black, 0.57f)
    return base.copy(
        primary = if (dark) darkAccent else lightAccent,
        onPrimary = if (dark) Color.Black else Color.White,
    )
}

@Composable
internal fun reiAnixDarkPaletteScheme(): ColorScheme {
    val palette = LocalReiAnixPalette.current ?: ReiAnixPalette.DEFAULT
    val selection=rememberCollectorRewards()
    val exclusive=selection.theme.takeIf { selection.matchColors }.orEmpty()
    return remember(palette,exclusive) {
        val base=palette.applyAccentTo(ReiAnixDarkColorScheme,dark=true)
        if(exclusive.isEmpty()) base else collectorExclusiveScheme(base,true,exclusive)
    }
}

@Composable
internal fun reiAnixPrimaryButtonColor(enabled: Boolean = true): Color {
    val palette = LocalReiAnixPalette.current ?: ReiAnixPalette.DEFAULT
    val selection=rememberCollectorRewards()
    if (palette == ReiAnixPalette.DEFAULT && (selection.theme.isEmpty() || !selection.matchColors)) {
        return if (enabled) ReiAnixTokens.Colors.primaryButton else ReiAnixTokens.Colors.accentDisabled
    }
    val accent = MaterialTheme.colorScheme.primary
    return if (enabled) accent else accent.copy(alpha = ReiAnixTokens.Colors.statusContainerAlpha)
}
