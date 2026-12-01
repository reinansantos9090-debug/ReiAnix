package com.reianix.reianix_local.ui.artwork

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import kotlin.math.roundToInt

/** The parent resolves the same adaptive columns as LazyVerticalGrid, once. */
@Composable
internal fun ReiAnixMeasuredPosterGrid(
    columns: GridCells,
    state: LazyGridState,
    modifier: Modifier = Modifier,
    gridModifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    horizontalArrangement: Arrangement.Horizontal,
    verticalArrangement: Arrangement.Vertical,
    userScrollEnabled: Boolean = true,
    posterInset: Dp = 0.dp,
    content: LazyGridScope.(List<IntSize>) -> Unit,
) {
    BoxWithConstraints(modifier = modifier, propagateMinConstraints = true) {
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val widthPx = constraints.maxWidth
        val sizes = remember(widthPx, density, direction, columns, contentPadding,
            horizontalArrangement.spacing, posterInset, constraints.hasBoundedWidth) {
            with(density) {
                val available = widthPx - contentPadding.calculateStartPadding(direction).roundToPx() -
                    contentPadding.calculateEndPadding(direction).roundToPx()
                if (!constraints.hasBoundedWidth || available <= 0) emptyList()
                else with(columns) {
                    calculateCrossAxisCellSizes(available, horizontalArrangement.spacing.roundToPx())
                        .map { width -> posterSizeForWidth(width - 2 * posterInset.roundToPx()) }
                }.takeIf { it.all { size -> size.width > 0 && size.height > 0 } }.orEmpty()
            }
        }
        LazyVerticalGrid(
            columns = columns,
            state = state,
            modifier = Modifier.fillMaxSize().then(gridModifier),
            contentPadding = contentPadding,
            horizontalArrangement = horizontalArrangement,
            verticalArrangement = verticalArrangement,
            userScrollEnabled = userScrollEnabled,
        ) { content(sizes) }
    }
}

internal fun posterSizeAtColumn(sizes: List<IntSize>, index: Int): IntSize? =
    if (sizes.isEmpty()) null else sizes[index % sizes.size]

private fun posterSizeForWidth(width: Int): IntSize =
    if (width <= 0) IntSize.Zero else IntSize(
        width, (width / ReiAnixTokens.Dimensions.posterAspectRatio).roundToInt(),
    )

@Composable
internal fun rememberFixedPosterSize(width: Dp): IntSize? {
    val density = LocalDensity.current
    return remember(width, density) {
        posterSizeForWidth(with(density) { width.roundToPx() }).takeIf { it.width > 0 && it.height > 0 }
    }
}
