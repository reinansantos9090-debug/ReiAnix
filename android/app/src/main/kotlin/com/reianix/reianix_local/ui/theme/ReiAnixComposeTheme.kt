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
import androidx.compose.ui.graphics.Color
import com.reianix.reianix_local.ui.collector.rememberCollectorRewards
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
internal val LocalReiAnixStandardSizing = staticCompositionLocalOf { false }
private val LocalReiAnixNativeDensity = staticCompositionLocalOf<Density?> { null }
private val LocalReiAnixOriginalDensity = staticCompositionLocalOf<Density?> { null }
private val LocalReiAnixOriginalScale = staticCompositionLocalOf { 1f }
private val LocalReiAnixHybridPosterScreen = staticCompositionLocalOf { false }

/** Use Android sizing only inside the selected hybrid destinations or controls. */
@Composable
internal fun ReiAnixHybridSystemContent(content: @Composable () -> Unit) {
    val native = LocalReiAnixNativeDensity.current
    if (LocalReiAnixStandardSizing.current && LocalReiAnixHybridPosterScreen.current) {
        ReiAnixHybridOriginalContent(content)
    } else if (!LocalReiAnixHybridSizing.current || native == null) {
        content()
    } else {
        CompositionLocalProvider(
            LocalDensity provides native,
            LocalReiAnixVisualScale provides 1f,
            content = content,
        )
    }
}

/** The poster layout follows the device's stable dp density, not the user's
 * display/font magnification. The 0..16 poster preference remains independent. */
@Composable
internal fun ReiAnixHybridPosterContent(content: @Composable () -> Unit) {
    if (LocalReiAnixHybridSizing.current) {
        ReiAnixStablePosterContent(rebaseMetrics = false, content = content)
    } else {
        content()
    }
}

/** Apply the same poster sizing only to Home/Library poster layouts in standard mode. */
@Composable
internal fun ReiAnixStandardPosterContent(content: @Composable () -> Unit) {
    if (LocalReiAnixStandardSizing.current && !LocalReiAnixHybridPosterScreen.current) {
        ReiAnixStablePosterContent(rebaseMetrics = true, content = content)
    } else {
        content()
    }
}

@Composable
private fun ReiAnixStablePosterContent(
    rebaseMetrics: Boolean,
    content: @Composable () -> Unit,
) {
    val native = LocalReiAnixNativeDensity.current
    if (native == null) {
        content()
        return
    }
    val stable = if (android.os.Build.VERSION.SDK_INT >= 24) {
        android.util.DisplayMetrics.DENSITY_DEVICE_STABLE / 160f
    } else native.density
    val density = remember(native, stable) {
        Density(stable.takeIf { it > 0f } ?: native.density, native.fontScale)
    }
    val parentDensity = LocalDensity.current
    val parentMetrics = LocalReiAnixResponsiveMetrics.current
    // Standard poster scopes sit inside the responsive root. Express its
    // existing window bounds in the same dp units as the hybrid poster root.
    val metrics = remember(rebaseMetrics, parentMetrics, parentDensity, density) {
        if (rebaseMetrics) {
            val ratio = parentDensity.density / density.density
            reiAnixResponsiveMetrics(parentMetrics.maxWidth * ratio, parentMetrics.maxHeight * ratio, parentMetrics.isLandscape)
        } else parentMetrics
    }
    CompositionLocalProvider(
        LocalDensity provides density,
        LocalReiAnixVisualScale provides (density.density / native.density),
        LocalReiAnixHybridPosterScreen provides true,
        LocalReiAnixResponsiveMetrics provides metrics,
        content = content,
    )
}

/** Keep the original compact sizing for protected dialogs and card details. */
@Composable
internal fun ReiAnixHybridOriginalContent(content: @Composable () -> Unit) {
    val original = LocalReiAnixOriginalDensity.current
    val originalScale = LocalReiAnixOriginalScale.current
    if ((!LocalReiAnixHybridSizing.current && !LocalReiAnixHybridPosterScreen.current) || original == null) {
        content()
    } else {
        CompositionLocalProvider(
            LocalDensity provides original,
            LocalReiAnixVisualScale provides originalScale,
            content = content,
        )
    }
}

/** Keep standard-mode non-poster controls unchanged inside a poster layout. */
@Composable
internal fun ReiAnixStandardPosterControls(content: @Composable () -> Unit) {
    if (LocalReiAnixStandardSizing.current && LocalReiAnixHybridPosterScreen.current) {
        ReiAnixHybridOriginalContent(content)
    } else {
        content()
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
    val rewardSelection = rememberCollectorRewards()
    val exclusiveTheme = rewardSelection.theme.takeIf { rewardSelection.matchColors }.orEmpty()
    val scheme = remember(activePalette, darkTheme, exclusiveTheme) {
        val base = if (darkTheme) ReiAnixDarkColorScheme else ReiAnixLightColorScheme
        val ordinary = activePalette.applyAccentTo(base, darkTheme)
        if (exclusiveTheme.isEmpty()) ordinary else collectorExclusiveScheme(ordinary,darkTheme,exclusiveTheme)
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

/** Reward palettes alter the complete surface family, not only a decorative swatch. */
internal fun collectorExclusiveScheme(base:ColorScheme,dark:Boolean,id:String):ColorScheme {
    val supreme=id=="SUPREME"
    val gold=id=="LEGEND_THEME" || supreme
    val accent=if(dark) { if(gold) Color(0xFFFFD073) else Color(0xFFC6A0FF) }
        else { if(gold) Color(0xFF785000) else Color(0xFF6740A4) }
    val bg=if(dark) { if(supreme) Color(0xFF10091D) else if(gold) Color(0xFF100D08) else Color(0xFF110B21) }
        else { if(supreme) Color(0xFFFAF3FF) else if(gold) Color(0xFFFFF9EB) else Color(0xFFF8F2FF) }
    val surface=if(dark) { if(supreme) Color(0xFF251635) else if(gold) Color(0xFF1C170E) else Color(0xFF201735) }
        else { if(supreme) Color(0xFFF3E4F9) else if(gold) Color(0xFFF4E8CD) else Color(0xFFEDE2FA) }
    val raised=if(dark) { if(supreme) Color(0xFF46315C) else if(gold) Color(0xFF32281A) else Color(0xFF35254F) }
        else { if(supreme) Color(0xFFE4D0EF) else if(gold) Color(0xFFEAD9B2) else Color(0xFFE1D1F3) }
    return base.copy(primary=accent,onPrimary=if(dark) Color.Black else Color.White,
        primaryContainer=raised,onPrimaryContainer=base.onSurface,
        secondary=accent,tertiary=accent,background=bg,surface=surface,surfaceVariant=raised,
        surfaceDim=bg,surfaceBright=raised,surfaceContainerLowest=bg,surfaceContainerLow=surface,
        surfaceContainer=surface,surfaceContainerHigh=raised,surfaceContainerHighest=raised)
}
