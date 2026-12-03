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
import androidx.compose.ui.platform.LocalConfiguration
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
    val isTablet: Boolean = false,
) {
    // The original phone density can expose more virtual dp than the physical
    // display. A wide portrait phone must not accidentally become a tablet.
    val usesWideLayout: Boolean
        get() = maxWidth >= 600.dp && (isLandscape || isTablet)

    private val posterWidthClass: ReiAnixWindowWidthClass
        get() = if (isLandscape && !isTablet) ReiAnixWindowWidthClass.COMPACT else widthClass

    val detailsActionsMaxWidth: Dp
        get() = if (usesWideLayout) 520.dp else maxWidth

    val detailsPlayMaxWidth: Dp
        get() = if (usesWideLayout) 420.dp else maxWidth

    fun detailsInlineActions(fontScale: Float): Boolean =
        usesWideLayout && minOf(maxWidth, contentMaxWidth) - horizontalPadding * 2f -
            detailsPosterWidth() - 16.dp >= 336.dp * fontScale.coerceAtLeast(1f)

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
        if (posterWidthClass == ReiAnixWindowWidthClass.COMPACT) return compactBase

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
        val minimum = when (posterWidthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 54.dp
            ReiAnixWindowWidthClass.MEDIUM -> 68.dp
            ReiAnixWindowWidthClass.EXPANDED -> 84.dp
        }
        val maximum = when (posterWidthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 172.dp
            ReiAnixWindowWidthClass.MEDIUM -> 184.dp
            ReiAnixWindowWidthClass.EXPANDED -> 184.dp
        }
        return minimum + (maximum - minimum) * fraction
    }

    fun posterRailPadding(size: Int): Dp {
        val fraction = size.coerceIn(0, 16) / 16f
        val minimum = when (posterWidthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 4.dp
            ReiAnixWindowWidthClass.MEDIUM -> 12.dp
            ReiAnixWindowWidthClass.EXPANDED -> 16.dp
        }
        val maximum = when (posterWidthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 16.dp
            ReiAnixWindowWidthClass.MEDIUM -> 24.dp
            ReiAnixWindowWidthClass.EXPANDED -> 32.dp
        }
        return minimum + (maximum - minimum) * fraction
    }

    fun posterRailSpacing(size: Int): Dp {
        val fraction = size.coerceIn(0, 16) / 16f
        val minimum = when (posterWidthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 3.dp
            ReiAnixWindowWidthClass.MEDIUM -> 6.dp
            ReiAnixWindowWidthClass.EXPANDED -> 8.dp
        }
        val maximum = when (posterWidthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 12.dp
            ReiAnixWindowWidthClass.MEDIUM -> 14.dp
            ReiAnixWindowWidthClass.EXPANDED -> 16.dp
        }
        return minimum + (maximum - minimum) * fraction
    }

    fun posterGridSpacing(size: Int): Dp {
        val fraction = size.coerceIn(0, 16) / 16f
        val minimum = when (posterWidthClass) {
            ReiAnixWindowWidthClass.COMPACT -> 3.dp
            ReiAnixWindowWidthClass.MEDIUM -> 6.dp
            ReiAnixWindowWidthClass.EXPANDED -> 8.dp
        }
        val maximum = when (posterWidthClass) {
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
        if (usesWideLayout && isLandscape && !isTablet) {
            return (maxHeight * 0.50f).coerceIn(112.dp, 220.dp)
        }
        if (isLandscape || heightClass == ReiAnixWindowHeightClass.COMPACT) {
            return (maxWidth * 0.50f).coerceIn(
                ReiAnixTokens.Responsive.homeHeroLandscapeMinHeight,
                ReiAnixTokens.Responsive.homeHeroLandscapeMaxHeight,
            )
        }
        return (maxWidth * 0.56f).coerceIn(
            ReiAnixTokens.Responsive.homeHeroPortraitMinHeight,
            if (widthClass == ReiAnixWindowWidthClass.EXPANDED) {
                ReiAnixTokens.Responsive.homeHeroExpandedMaxHeight
            } else {
                ReiAnixTokens.Responsive.homeHeroPortraitMaxHeight
            },
        )
    }

    fun detailsPosterWidth(): Dp =
        if (usesWideLayout) {
            if (isTablet) 144.dp else 112.dp
        } else {
            ((maxWidth - horizontalPadding * 2f).coerceAtLeast(1.dp) * (112f / 608f))
                .coerceAtMost(ReiAnixTokens.Dimensions.detailsHeroPosterWidth)
        }

    fun detailsPosterOverlap(): Dp =
        if (usesWideLayout) 16.dp else ReiAnixTokens.Dimensions.detailsHeroPosterOverlap *
            (detailsPosterWidth() / ReiAnixTokens.Dimensions.detailsHeroPosterWidth)

    fun detailsHeroHeight(): Dp {
        if (usesWideLayout) {
            return if (isTablet) {
                minOf(maxWidth * .32f, maxHeight * .45f).coerceIn(160.dp, 320.dp)
            } else {
                (maxHeight * .42f).coerceIn(112.dp, 220.dp)
            }
        }
        if (isLandscape) {
            return (maxWidth * 0.44f).coerceIn(
                ReiAnixTokens.Responsive.detailsHeroLandscapeMinHeight,
                ReiAnixTokens.Responsive.detailsHeroLandscapeMaxHeight,
            )
        }
        // Preserve the wide reference's framing without a disproportionately
        // tall banner on narrower viewports (including accessibility mode).
        return (maxWidth * (300f / 640f)).coerceIn(
            120.dp,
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

val LocalReiAnixResponsiveMetrics = staticCompositionLocalOf {
    ReiAnixResponsiveMetrics.compactDefaults()
}

/** User-selected poster size (0..16), supplied from canonical SQLite settings. */
val LocalReiAnixPosterSize = staticCompositionLocalOf { 3 }

@Composable
fun ReiAnixResponsiveRoot(
    modifier: Modifier = Modifier.fillMaxSize(),
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
        val metrics = reiAnixResponsiveMetrics(maxWidth, maxHeight, isTablet)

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

internal fun reiAnixResponsiveMetrics(maxWidth: Dp, maxHeight: Dp, isTablet: Boolean = false): ReiAnixResponsiveMetrics {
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
        ReiAnixWindowWidthClass.COMPACT -> ReiAnixTokens.Dimensions.screenHorizontalPadding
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

    return ReiAnixResponsiveMetrics(
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        widthClass = widthClass,
        heightClass = heightClass,
        isLandscape = maxHeight.value.isFinite() && maxWidth > maxHeight,
        horizontalPadding = horizontalPadding,
        contentMaxWidth = contentMaxWidth,
        settingsMaxWidth = settingsMaxWidth,
        textMaxWidth = textMaxWidth,
        isTablet = isTablet,
    )
}
