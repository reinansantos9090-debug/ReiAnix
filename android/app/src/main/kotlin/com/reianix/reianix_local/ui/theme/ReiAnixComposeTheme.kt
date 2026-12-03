package com.reianix.reianix_local.ui.theme

import androidx.annotation.Keep
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.settings.ReiAnixPalette
import com.reianix.reianix_local.data.settings.ReiAnixSettingsContract
import kotlinx.coroutines.CancellationException

private val ReiAnixLightColorScheme = lightColorScheme(
    primary = ReiAnixTokens.Colors.lightPrimary,
    onPrimary = ReiAnixTokens.Colors.lightOnPrimary,
    primaryContainer = ReiAnixTokens.Colors.lightPrimaryContainer,
    onPrimaryContainer = ReiAnixTokens.Colors.lightOnPrimaryContainer,
    secondary = ReiAnixTokens.Colors.lightSecondary,
    onSecondary = ReiAnixTokens.Colors.lightOnSecondary,
    secondaryContainer = ReiAnixTokens.Colors.lightSecondaryContainer,
    onSecondaryContainer = ReiAnixTokens.Colors.lightOnSecondaryContainer,
    tertiary = ReiAnixTokens.Colors.lightTertiary,
    onTertiary = ReiAnixTokens.Colors.lightOnTertiary,
    tertiaryContainer = ReiAnixTokens.Colors.lightTertiaryContainer,
    onTertiaryContainer = ReiAnixTokens.Colors.lightOnTertiaryContainer,
    error = ReiAnixTokens.Colors.lightError,
    onError = ReiAnixTokens.Colors.lightOnError,
    errorContainer = ReiAnixTokens.Colors.lightErrorContainer,
    onErrorContainer = ReiAnixTokens.Colors.lightOnErrorContainer,
    background = ReiAnixTokens.Colors.lightBackground,
    onBackground = ReiAnixTokens.Colors.lightOnBackground,
    surface = ReiAnixTokens.Colors.lightSurface,
    onSurface = ReiAnixTokens.Colors.lightOnSurface,
    surfaceVariant = ReiAnixTokens.Colors.lightSurfaceVariant,
    surfaceDim = ReiAnixTokens.Colors.lightSurfaceVariant,
    surfaceBright = ReiAnixTokens.Colors.lightSurface,
    surfaceContainerLowest = ReiAnixTokens.Colors.lightSurface,
    surfaceContainerLow = ReiAnixTokens.Colors.lightSurfaceVariant,
    surfaceContainer = ReiAnixTokens.Colors.lightSurfaceVariant,
    surfaceContainerHigh = ReiAnixTokens.Colors.lightSurfaceVariant,
    surfaceContainerHighest = ReiAnixTokens.Colors.lightSurfaceDialog,
    onSurfaceVariant = ReiAnixTokens.Colors.lightMuted,
    outline = ReiAnixTokens.Colors.lightOutline,
    outlineVariant = ReiAnixTokens.Colors.lightDivider,
    inverseSurface = ReiAnixTokens.Colors.inverseSurface,
    inverseOnSurface = ReiAnixTokens.Colors.inverseOnSurface,
    inversePrimary = ReiAnixTokens.Colors.inversePrimary,
    scrim = ReiAnixTokens.Colors.overlay,
)

internal val ReiAnixDarkColorScheme = darkColorScheme(
    primary = ReiAnixTokens.Colors.primary,
    onPrimary = ReiAnixTokens.Colors.onPrimary,
    primaryContainer = ReiAnixTokens.Colors.primaryContainer,
    onPrimaryContainer = ReiAnixTokens.Colors.onPrimaryContainer,
    secondary = ReiAnixTokens.Colors.secondary,
    onSecondary = ReiAnixTokens.Colors.onSecondary,
    secondaryContainer = ReiAnixTokens.Colors.secondaryContainer,
    onSecondaryContainer = ReiAnixTokens.Colors.onSecondaryContainer,
    tertiary = ReiAnixTokens.Colors.tertiary,
    onTertiary = ReiAnixTokens.Colors.onTertiary,
    tertiaryContainer = ReiAnixTokens.Colors.tertiaryContainer,
    onTertiaryContainer = ReiAnixTokens.Colors.onTertiaryContainer,
    error = ReiAnixTokens.Colors.error,
    onError = ReiAnixTokens.Colors.onError,
    errorContainer = ReiAnixTokens.Colors.errorContainer,
    onErrorContainer = ReiAnixTokens.Colors.onErrorContainer,
    background = ReiAnixTokens.Colors.background,
    onBackground = ReiAnixTokens.Colors.onBackground,
    surface = ReiAnixTokens.Colors.surface,
    onSurface = ReiAnixTokens.Colors.onSurface,
    surfaceVariant = ReiAnixTokens.Colors.surfaceVariant,
    surfaceDim = ReiAnixTokens.Colors.background,
    surfaceBright = ReiAnixTokens.Colors.surfaceRaised,
    surfaceContainerLowest = ReiAnixTokens.Colors.background,
    surfaceContainerLow = ReiAnixTokens.Colors.backgroundSecondary,
    surfaceContainer = ReiAnixTokens.Colors.surface,
    surfaceContainerHigh = ReiAnixTokens.Colors.surfaceSheet,
    surfaceContainerHighest = ReiAnixTokens.Colors.surfaceDialog,
    onSurfaceVariant = ReiAnixTokens.Colors.muted,
    outline = ReiAnixTokens.Colors.outline,
    outlineVariant = ReiAnixTokens.Colors.divider,
    inverseSurface = ReiAnixTokens.Colors.inverseSurface,
    inverseOnSurface = ReiAnixTokens.Colors.inverseOnSurface,
    inversePrimary = ReiAnixTokens.Colors.inversePrimary,
    scrim = ReiAnixTokens.Colors.overlay,
)

/** Base colors for UI that keeps the original light or dark appearance. */
@Composable
internal fun reiAnixBaseColorScheme(): ColorScheme =
    if (MaterialTheme.colorScheme.background == ReiAnixLightColorScheme.background) {
        ReiAnixLightColorScheme
    } else {
        ReiAnixDarkColorScheme
    }

// The approved compact visual language was designed on a roughly 640dp
// short-edge viewport. Normalize only the Compose presentation on smaller
// windows; do not modify Android resources, display settings or video pixels.
internal fun reiAnixVisualScale(widthDp: Int, heightDp: Int, fontScale: Float): Float {
    if (widthDp <= 0 || heightDp <= 0) return 1f
    val shortEdge = minOf(widthDp, heightDp).toFloat()
    val base = (shortEdge / 640f).coerceIn(0.60f, 1f)
    // Gradually give back the OS scale when the user requests larger text.
    // Large accessibility font settings bypass the visual reduction entirely.
    val accessibility = ((fontScale - 1f) / 0.5f).coerceIn(0f, 1f)
    return base + (1f - base) * accessibility
}

internal val LocalReiAnixVisualScale = staticCompositionLocalOf { 1f }
private val LocalReiAnixDensityApplied = staticCompositionLocalOf { false }
internal val LocalReiAnixSystemSizing = staticCompositionLocalOf { false }
internal val LocalReiAnixHybridSizing = staticCompositionLocalOf { false }
private val LocalReiAnixNativeDensity = staticCompositionLocalOf<Density?> { null }
private val LocalReiAnixOriginalDensity = staticCompositionLocalOf<Density?> { null }
private val LocalReiAnixOriginalScale = staticCompositionLocalOf { 1f }
private val LocalReiAnixHybridPosterScreen = staticCompositionLocalOf { false }

/** Use Android sizing only inside the selected hybrid destinations or controls. */
@Composable
internal fun ReiAnixHybridSystemContent(content: @Composable () -> Unit) {
    val native = LocalReiAnixNativeDensity.current
    if (!LocalReiAnixHybridSizing.current || native == null) {
        content()
    } else {
        CompositionLocalProvider(
            LocalDensity provides native,
            LocalReiAnixVisualScale provides 1f,
            content = content,
        )
    }
}

/** A middle ground between compact ReiAnix and Android-sized search controls.
 * Bound density-driven growth to 35% above the original field size, while
 * retaining Android's font scale and letting text measure without clipping. */
@Composable
internal fun ReiAnixHybridSearchContent(content: @Composable () -> Unit) {
    val native = LocalReiAnixNativeDensity.current
    val original = LocalReiAnixOriginalDensity.current
    if (!LocalReiAnixHybridSizing.current || native == null || original == null) {
        content()
    } else {
        val boundedDensity = minOf(native.density, original.density * 1.35f)
        val searchDensity = remember(native, boundedDensity) {
            Density(boundedDensity, native.fontScale)
        }
        CompositionLocalProvider(
            LocalDensity provides searchDensity,
            LocalReiAnixVisualScale provides (boundedDensity / native.density),
            content = content,
        )
    }
}

/** Match the original ReiAnix poster geometry (including responsive breakpoints,
 * grid columns, spacing and the 0..16 preference). Only selected content
 * controls opt in to Android density; the entire destination must not grow. */
@Composable
internal fun ReiAnixHybridPosterContent(content: @Composable () -> Unit) {
    if (!LocalReiAnixHybridSizing.current) {
        content()
    } else {
        ReiAnixHybridOriginalContent {
            CompositionLocalProvider(
                LocalReiAnixHybridPosterScreen provides true,
                content = content,
            )
        }
    }
}

/** Keep the original compact sizing for protected dialogs and card details. */
@Composable
internal fun ReiAnixHybridOriginalContent(content: @Composable () -> Unit) {
    val original = LocalReiAnixOriginalDensity.current
    val originalScale = LocalReiAnixOriginalScale.current
    if (!LocalReiAnixHybridSizing.current || original == null) {
        content()
    } else {
        CompositionLocalProvider(
            LocalDensity provides original,
            LocalReiAnixVisualScale provides originalScale,
            content = content,
        )
    }
}

@Composable
internal fun ReiAnixHybridPosterDetails(content: @Composable () -> Unit) {
    if (LocalReiAnixHybridPosterScreen.current) {
        ReiAnixHybridOriginalContent(content)
    } else {
        content()
    }
}

@Composable
private fun ReiAnixVisualDensity(content: @Composable () -> Unit) {
    // Profile and other nested themes must not multiply the density twice.
    if (LocalReiAnixDensityApplied.current) {
        content()
        return
    }
    val configuration = LocalConfiguration.current
    val parent = LocalDensity.current
    val originalScale = reiAnixVisualScale(configuration.screenWidthDp, configuration.screenHeightDp, parent.fontScale)
    val scale = if (LocalReiAnixSystemSizing.current) 1f else originalScale
    val originalDensity = remember(parent, originalScale) {
        if (originalScale == 1f) parent else Density(parent.density * originalScale, parent.fontScale)
    }
    val visualDensity = remember(parent, scale) {
        if (scale == 1f) parent else Density(parent.density * scale, parent.fontScale)
    }
    CompositionLocalProvider(
        LocalDensity provides visualDensity,
        LocalReiAnixVisualScale provides scale,
        LocalReiAnixDensityApplied provides true,
        LocalReiAnixNativeDensity provides parent,
        LocalReiAnixOriginalDensity provides originalDensity,
        LocalReiAnixOriginalScale provides originalScale,
        content = content,
    )
}

/** Shared Material 3 theme and visual density for ReiAnix screens. */
@Keep
@Composable
fun ReiAnixComposeTheme(
    themeMode: String? = null,
    palette: ReiAnixPalette? = null,
    content: @Composable () -> Unit,
) {
    val normalizedMode = themeMode?.trim()?.lowercase().orEmpty()
    val darkTheme = when (normalizedMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }
    val activePalette = palette ?: LocalReiAnixPalette.current ?: rememberSavedReiAnixPalette()
    val scheme = remember(activePalette, darkTheme) {
        val base = if (darkTheme) ReiAnixDarkColorScheme else ReiAnixLightColorScheme
        activePalette.applyAccentTo(base, darkTheme)
    }
    ReiAnixVisualDensity {
        CompositionLocalProvider(LocalReiAnixPalette provides activePalette) {
            MaterialTheme(
                colorScheme = scheme,
                typography = ReiAnixTokens.typography,
                shapes = ReiAnixTokens.shapes,
                content = content,
            )
        }
    }
}

@Composable
private fun rememberSavedReiAnixPalette(): ReiAnixPalette {
    val context = LocalContext.current.applicationContext
    val palette by produceState(ReiAnixPalette.DEFAULT, context) {
        value = readSavedReiAnixPalette(context)
    }
    return palette
}

internal suspend fun readSavedReiAnixPalette(context: android.content.Context): ReiAnixPalette =
    try {
        val settings = ReiAnixAppDependencies.from(context).sqliteSettingsRepository
        ReiAnixPalette.fromKey(settings.getPreference(ReiAnixSettingsContract.APPEARANCE_PALETTE_KEY)?.value)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        android.util.Log.w("ReiAnixTheme", "Could not read the saved palette", error)
        ReiAnixPalette.DEFAULT
    }
