package com.reianix.reianix_local.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiAnixThemeContrastTest {
    @Test
    fun lightThemeTextRolesHaveReadableContrast() {
        val colors = ReiAnixTokens.Colors
        assertReadable(colors.lightOnBackground, colors.lightBackground, "light onBackground")
        assertReadable(colors.lightOnSurface, colors.lightSurface, "light onSurface")
        assertReadable(colors.lightMuted, colors.lightSurfaceVariant, "light muted text")
        assertReadable(colors.lightOnPrimary, colors.lightPrimary, "light primary button label")
    }

    @Test
    fun darkThemeTextRolesHaveReadableContrast() {
        val colors = ReiAnixTokens.Colors
        assertReadable(colors.onBackground, colors.background, "dark onBackground")
        assertReadable(colors.onSurface, colors.surface, "dark onSurface")
        assertReadable(colors.textMuted, colors.surfaceVariant, "dark muted text")
        assertReadable(colors.textOnPrimary, colors.primaryButton, "dark primary button label")
    }

    private fun assertReadable(foreground: Color, background: Color, label: String) {
        val ratio = contrastRatio(foreground, background)
        assertTrue("$label contrast was $ratio:1, expected at least 4.5:1", ratio >= 4.5)
    }

    private fun contrastRatio(first: Color, second: Color): Double {
        val firstLuminance = luminance(first)
        val secondLuminance = luminance(second)
        return (max(firstLuminance, secondLuminance) + 0.05) /
            (min(firstLuminance, secondLuminance) + 0.05)
    }

    private fun luminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val value = channel.toDouble()
            return if (value <= 0.04045) value / 12.92
            else Math.pow((value + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(color.red) +
            0.7152 * linear(color.green) +
            0.0722 * linear(color.blue)
    }
}
