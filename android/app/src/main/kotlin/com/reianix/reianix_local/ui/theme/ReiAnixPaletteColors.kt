package com.reianix.reianix_local.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.reianix.reianix_local.data.settings.ReiAnixPalette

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
    }

internal fun ReiAnixPalette.applyTo(base: ColorScheme, dark: Boolean): ColorScheme {
    if (this == ReiAnixPalette.DEFAULT) return base

    val accent = swatch
    val primary = if (dark) accent else lerp(accent, Color.Black, 0.57f)
    val surfaceBase = if (dark) Color.Black else Color.White
    fun tone(strength: Float): Color = Color(
        red = surfaceBase.red + (accent.red - surfaceBase.red) * strength,
        green = surfaceBase.green + (accent.green - surfaceBase.green) * strength,
        blue = surfaceBase.blue + (accent.blue - surfaceBase.blue) * strength,
    )

    return base.copy(
        primary = primary,
        onPrimary = if (dark) Color.Black else Color.White,
        primaryContainer = tone(if (dark) 0.21f else 0.20f),
        surfaceTint = primary,
        inversePrimary = if (dark) lerp(accent, Color.Black, 0.57f) else accent,
        background = tone(0.045f),
        surface = tone(0.085f),
        surfaceDim = tone(if (dark) 0.045f else 0.17f),
        surfaceBright = tone(if (dark) 0.15f else 0.03f),
        surfaceVariant = tone(0.14f),
        surfaceContainerLowest = tone(if (dark) 0.04f else 0.015f),
        surfaceContainerLow = tone(0.07f),
        surfaceContainer = tone(0.095f),
        surfaceContainerHigh = tone(0.12f),
        surfaceContainerHighest = tone(0.16f),
    )
}

@Composable
internal fun reiAnixDarkPaletteScheme(): ColorScheme {
    val palette = LocalReiAnixPalette.current ?: ReiAnixPalette.DEFAULT
    return remember(palette) { palette.applyTo(ReiAnixDarkColorScheme, dark = true) }
}

@Composable
internal fun reiAnixPrimaryButtonColor(enabled: Boolean = true): Color {
    val palette = LocalReiAnixPalette.current ?: ReiAnixPalette.DEFAULT
    if (palette == ReiAnixPalette.DEFAULT) {
        return if (enabled) ReiAnixTokens.Colors.primaryButton else ReiAnixTokens.Colors.accentDisabled
    }
    val accent = MaterialTheme.colorScheme.primary
    return if (enabled) accent else accent.copy(alpha = ReiAnixTokens.Colors.statusContainerAlpha)
}
