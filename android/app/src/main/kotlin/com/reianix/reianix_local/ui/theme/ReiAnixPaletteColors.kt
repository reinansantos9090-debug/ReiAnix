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

internal fun ReiAnixPalette.applyAccentTo(base: ColorScheme, dark: Boolean): ColorScheme {
    if (this == ReiAnixPalette.DEFAULT) return base

    return base.copy(
        primary = if (dark) swatch else lerp(swatch, Color.Black, 0.57f),
        onPrimary = if (dark) Color.Black else Color.White,
    )
}

@Composable
internal fun reiAnixDarkPaletteScheme(): ColorScheme {
    val palette = LocalReiAnixPalette.current ?: ReiAnixPalette.DEFAULT
    return remember(palette) { palette.applyAccentTo(ReiAnixDarkColorScheme, dark = true) }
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
