package com.reianix.reianix_local.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * ReiAnix responsive window policy.
 *
 * Decisions are based only on the currently available Compose constraints.
 * No device model, brand, resolution fingerprint, or orientation-specific
 * device profile is used. The compact values intentionally preserve the
 * existing phone visual language while medium/expanded windows gain room
 * without making cards or text grow without bounds.
 */
enum class ReiAnixWindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

enum class ReiAnixWindowHeightClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

object ReiAnixResponsiveBreakpoints {
    val mediumWidth = ReiAnixTokens.Responsive.mediumWidth
    val expandedWidth = ReiAnixTokens.Responsive.expandedWidth
    val mediumHeight = ReiAnixTokens.Responsive.mediumHeight
    val expandedHeight = ReiAnixTokens.Responsive.expandedHeight
}

@Immutable
data class ReiAnixResponsiveMetrics(
    val maxWidth: Dp,
    val maxHeight: Dp,
    val widthClass: ReiAnixWindowWidthClass,
    val heightClass: ReiAnixWindowHeightClass,
    val isLandscape: Boolean,
    val horizontalPadding: Dp,
    val contentMaxWidth: Dp,
    val settingsMaxWidth: Dp,
    val textMaxWidth: Dp,
) {
    // Adapt visual dimensions to the actual viewport, not a device DPI or model.
    // Keep normal-size phones/tablets on the existing design tokens.
    val compactVisualScale: Float
        get() = reiAnixCompactScale(maxWidth.value)

    fun detailsPosterWidth(): Dp =
        ReiAnixTokens.Dimensions.detailsHeroPosterWidth * compactVisualScale

    fun detailsPosterOverlap(): Dp =
        (ReiAnixTokens.Dimensions.detailsHeroPosterOverlap * compactVisualScale)
            .coerceAtMost(detailsPosterWidth() / ReiAnixTokens.Dimensions.posterAspectRatio * 0.5f)

    private fun preferredCardWidth(preference: String): Dp =
        when (preference.trim().lowercase()) {
            "small" -> ReiAnixTokens.Dimensions.cardWidthSmall
            "large" -> ReiAnixTokens.Dimensions.cardWidthLarge
            else -> ReiAnixTokens.Dimensions.cardWidthMedium
        }

    fun libraryGridMinWidth(preference: String): Dp {
        val normalized = preference.trim().lowercase()
        val compactBase = when (normalized) {
            "small" -> ReiAnixTokens.Dimensions.gridMinWidthSmall
            "large" -> ReiAnixTokens.Dimensions.gridMinWidthLarge
            else -> ReiAnixTokens.Dimensions.gridMinWidthMedium
        }
        if (widthClass == ReiAnixWindowWidthClass.COMPACT) return compactBase

        // Preserve distinct card sizes on tablets, where the previous
        // minimum-width clamp collapsed small/medium/large into one value.
        val mediumBase = when (widthClass) {
            ReiAnixWindowWidthClass.MEDIUM -> ReiAnixTokens.Responsive.mediumLibraryGridMinWidth
            ReiAnixWindowWidthClass.EXPANDED -> ReiAnixTokens.Responsive.expandedLibraryGridMinWidth
            ReiAnixWindowWidthClass.COMPACT -> ReiAnixTokens.Dimensions.gridMinWidthMedium
        }
        val scale = compactBase.value / ReiAnixTokens.Dimensions.gridMinWidthMedium.value
        return mediumBase * scale
    }

    fun homeCardWidth(preference: String): Dp {
        val base = preferredCardWidth(preference)
        return when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> base
            ReiAnixWindowWidthClass.MEDIUM -> maxOf(base, ReiAnixTokens.Responsive.mediumHomeCardWidth)
            ReiAnixWindowWidthClass.EXPANDED -> maxOf(base, ReiAnixTokens.Responsive.expandedHomeCardWidth)
        }.coerceAtMost(ReiAnixTokens.Dimensions.gridMaxItemWidth)
    }

    /** Shared poster scale for Home and Library, from compact to expanded. */
    fun posterCardWidth(size: Int): Dp {
        val fraction = size.coerceIn(0, 16) / 16f
        val minimum = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 54.dp
            ReiAnixWindowWidthClass.MEDIUM -> 68.dp
            ReiAnixWindowWidthClass.EXPANDED -> 84.dp
        }
        val maximum = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 172.dp
            ReiAnixWindowWidthClass.MEDIUM -> 184.dp
            ReiAnixWindowWidthClass.EXPANDED -> 184.dp
        }
        return (minimum + (maximum - minimum) * fraction) * compactVisualScale
    }

    fun posterRailPadding(size: Int): Dp {
        val fraction = size.coerceIn(0, 16) / 16f
        val minimum = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 4.dp
            ReiAnixWindowWidthClass.MEDIUM -> 12.dp
            ReiAnixWindowWidthClass.EXPANDED -> 16.dp
        }
        val maximum = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 16.dp
            ReiAnixWindowWidthClass.MEDIUM -> 24.dp
            ReiAnixWindowWidthClass.EXPANDED -> 32.dp
        }
        return minimum + (maximum - minimum) * fraction
    }

    fun posterRailSpacing(size: Int): Dp {
        val fraction = size.coerceIn(0, 16) / 16f
        val minimum = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 3.dp
            ReiAnixWindowWidthClass.MEDIUM -> 6.dp
            ReiAnixWindowWidthClass.EXPANDED -> 8.dp
        }
        val maximum = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 12.dp
            ReiAnixWindowWidthClass.MEDIUM -> 14.dp
            ReiAnixWindowWidthClass.EXPANDED -> 16.dp
        }
        return minimum + (maximum - minimum) * fraction
    }

    fun posterGridSpacing(size: Int): Dp {
        val fraction = size.coerceIn(0, 16) / 16f
        val minimum = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 3.dp
            ReiAnixWindowWidthClass.MEDIUM -> 6.dp
            ReiAnixWindowWidthClass.EXPANDED -> 8.dp
        }
        val maximum = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 10.dp
            ReiAnixWindowWidthClass.MEDIUM -> 12.dp
            ReiAnixWindowWidthClass.EXPANDED -> 14.dp
        }
        return minimum + (maximum - minimum) * fraction
    }

    val homeContinueCardWidth: Dp
        get() = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> ReiAnixTokens.Responsive.compactContinueCardWidth
            ReiAnixWindowWidthClass.MEDIUM -> ReiAnixTokens.Responsive.mediumContinueCardWidth
            ReiAnixWindowWidthClass.EXPANDED -> ReiAnixTokens.Responsive.expandedContinueCardWidth
        }

    val searchGridMinWidth: Dp
        get() = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> ReiAnixTokens.Responsive.compactSearchGridMinWidth
            ReiAnixWindowWidthClass.MEDIUM -> ReiAnixTokens.Responsive.mediumSearchGridMinWidth
            ReiAnixWindowWidthClass.EXPANDED -> ReiAnixTokens.Responsive.expandedSearchGridMinWidth
        }

    fun gridItemMinWidth(preference: String): Dp = libraryGridMinWidth(preference)

    val myListGridMinWidth: Dp
        get() = libraryGridMinWidth("medium")

    fun homeHeroHeight(): Dp {
        if (isLandscape || heightClass == ReiAnixWindowHeightClass.COMPACT) {
            return (maxWidth * 0.50f).coerceIn(
                ReiAnixTokens.Responsive.homeHeroLandscapeMinHeight,
                ReiAnixTokens.Responsive.homeHeroLandscapeMaxHeight,
            )
        }
        return (maxWidth * 0.56f).coerceIn(
            ReiAnixTokens.Responsive.homeHeroPortraitMinHeight * compactVisualScale,
            if (widthClass == ReiAnixWindowWidthClass.EXPANDED) {
                ReiAnixTokens.Responsive.homeHeroExpandedMaxHeight
            } else {
                ReiAnixTokens.Responsive.homeHeroPortraitMaxHeight
            },
        )
    }

    fun detailsHeroHeight(): Dp {
        if (isLandscape) {
            return (maxWidth * 0.44f).coerceIn(
                ReiAnixTokens.Responsive.detailsHeroLandscapeMinHeight,
                ReiAnixTokens.Responsive.detailsHeroLandscapeMaxHeight,
            )
        }
        return (maxWidth * 0.66f).coerceIn(
            ReiAnixTokens.Dimensions.detailsHeroHeight * compactVisualScale,
            ReiAnixTokens.Dimensions.detailsHeroMaxHeight,
        )
    }

    companion object {
        fun compactDefaults(): ReiAnixResponsiveMetrics =
            ReiAnixResponsiveMetrics(
                maxWidth = ReiAnixTokens.Responsive.compactWindowWidth,
                maxHeight = ReiAnixTokens.Responsive.compactWindowHeight,
                widthClass = ReiAnixWindowWidthClass.COMPACT,
                heightClass = ReiAnixWindowHeightClass.MEDIUM,
                isLandscape = false,
                horizontalPadding = ReiAnixTokens.Dimensions.screenHorizontalPadding,
                contentMaxWidth = ReiAnixTokens.Responsive.compactWindowWidth,
                settingsMaxWidth = ReiAnixTokens.Responsive.compactWindowWidth,
                textMaxWidth = ReiAnixTokens.Responsive.compactWindowWidth,
            )
    }
}

/** Stable, bounded scale for visual layout only; never overrides LocalDensity or fontScale. */
internal fun reiAnixCompactScale(widthDp: Float): Float =
    if (!widthDp.isFinite() || widthDp <= 0f) 1f
    else (widthDp / 360f).coerceIn(0.72f, 1f)

internal fun reiAnixPlayerVisualScale(widthDp: Float, heightDp: Float, landscape: Boolean): Float =
    if (landscape) minOf(
        if (widthDp.isFinite() && widthDp > 0f) (widthDp / 640f).coerceIn(0.72f, 1f) else 1f,
        if (heightDp.isFinite() && heightDp > 0f) (heightDp / 360f).coerceIn(0.72f, 1f) else 1f,
    ) else reiAnixCompactScale(widthDp)

val LocalReiAnixResponsiveMetrics = staticCompositionLocalOf {
    ReiAnixResponsiveMetrics.compactDefaults()
}

/** User-selected poster size (0..16), supplied from canonical SQLite settings. */
val LocalReiAnixPosterSize = staticCompositionLocalOf { 8 }

@Composable
fun ReiAnixResponsiveRoot(
    modifier: Modifier = Modifier.fillMaxSize(),
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val widthClass = when {
            maxWidth >= ReiAnixResponsiveBreakpoints.expandedWidth ->
                ReiAnixWindowWidthClass.EXPANDED
            maxWidth >= ReiAnixResponsiveBreakpoints.mediumWidth ->
                ReiAnixWindowWidthClass.MEDIUM
            else -> ReiAnixWindowWidthClass.COMPACT
        }
        val heightClass = when {
            maxHeight >= ReiAnixResponsiveBreakpoints.expandedHeight ->
                ReiAnixWindowHeightClass.EXPANDED
            maxHeight >= ReiAnixResponsiveBreakpoints.mediumHeight ->
                ReiAnixWindowHeightClass.MEDIUM
            else -> ReiAnixWindowHeightClass.COMPACT
        }

        val horizontalPadding = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> ReiAnixTokens.Dimensions.screenHorizontalPadding * reiAnixCompactScale(maxWidth.value)
            ReiAnixWindowWidthClass.MEDIUM -> ReiAnixTokens.Responsive.mediumHorizontalPadding
            ReiAnixWindowWidthClass.EXPANDED -> ReiAnixTokens.Responsive.expandedHorizontalPadding
        }

        val contentMaxWidth = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> maxWidth
            ReiAnixWindowWidthClass.MEDIUM -> ReiAnixTokens.Responsive.mediumContentMaxWidth
            ReiAnixWindowWidthClass.EXPANDED -> ReiAnixTokens.Responsive.expandedContentMaxWidth
        }

        val settingsMaxWidth = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> maxWidth
            ReiAnixWindowWidthClass.MEDIUM -> ReiAnixTokens.Responsive.mediumSettingsMaxWidth
            ReiAnixWindowWidthClass.EXPANDED -> ReiAnixTokens.Responsive.expandedSettingsMaxWidth
        }

        val textMaxWidth = when (widthClass) {
            ReiAnixWindowWidthClass.COMPACT -> maxWidth
            ReiAnixWindowWidthClass.MEDIUM -> ReiAnixTokens.Responsive.mediumTextMaxWidth
            ReiAnixWindowWidthClass.EXPANDED -> ReiAnixTokens.Responsive.expandedTextMaxWidth
        }

        val metrics = ReiAnixResponsiveMetrics(
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            widthClass = widthClass,
            heightClass = heightClass,
            isLandscape = maxHeight.value.isFinite() && maxWidth > maxHeight,
            horizontalPadding = horizontalPadding,
            contentMaxWidth = contentMaxWidth,
            settingsMaxWidth = settingsMaxWidth,
            textMaxWidth = textMaxWidth,
        )

        CompositionLocalProvider(
            LocalReiAnixResponsiveMetrics provides metrics,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                content()
            }
        }
    }
}
