package com.reianix.reianix_local.ui.home
import com.reianix.reianix_local.ui.theme.ReiAnixHybridSystemContent
import com.reianix.reianix_local.ui.theme.reiAnixLandscapeSafeSides
import com.reianix.reianix_local.ui.theme.ReiAnixStandardPosterContent
import com.reianix.reianix_local.ui.theme.LocalReiAnixStandardSizing

import com.reianix.reianix_local.ui.artwork.ObserveCoverViewport

import com.reianix.reianix_local.ui.shell.LocalFloatingNavClearance
import com.reianix.reianix_local.ui.localizedGenreLabel
import com.reianix.reianix_local.ui.localizedUiLabel
import com.reianix.reianix_local.ui.localizedEpisodeCount

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.graphics.vector.ImageVector

import com.reianix.reianix_local.ui.theme.LocalReiAnixWallpaperVisible

import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.pager.rememberPagerState
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import com.reianix.reianix_local.ui.theme.reiAnixDarkPaletteScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.navigation.NavHostController
import com.reianix.reianix_local.ui.ReiAnixEmptyLibraryState
import com.reianix.reianix_local.ui.ReiAnixCompactButton
import com.reianix.reianix_local.ui.ReiAnixAnimeCard
import com.reianix.reianix_local.ui.ReiAnixIconActionButton
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.profile.ReiAnixProfileHeaderAction
import com.reianix.reianix_local.ui.ReiAnixEmptyState
import com.reianix.reianix_local.ui.ReiAnixMetadata
import com.reianix.reianix_local.ui.ReiAnixPrimaryButton
import com.reianix.reianix_local.ui.ReiAnixSecondaryButton
import com.reianix.reianix_local.ui.ReiAnixProgressIndicator
import com.reianix.reianix_local.ui.ReiAnixRecoverableErrorState
import com.reianix.reianix_local.ui.ReiAnixSectionTitle
import com.reianix.reianix_local.ui.ReiAnixSourceUnavailableState
import com.reianix.reianix_local.ui.artwork.ReiAnixBackdrop
import com.reianix.reianix_local.ui.artwork.ReiAnixEpisodeThumbnail
import com.reianix.reianix_local.ui.artwork.ReiAnixPoster
import com.reianix.reianix_local.ui.library.rememberReiAnixLibraryViewModel
import com.reianix.reianix_local.ui.scroll.ReiAnixScrollAwareHeader
import com.reianix.reianix_local.ui.scroll.ReiAnixScrollAwareHeaderState
import com.reianix.reianix_local.ui.scroll.rememberReiAnixScrollAwareHeaderState
import com.reianix.reianix_local.ui.model.ReiAnixContinueWatchingUiModel
import com.reianix.reianix_local.ui.model.ReiAnixHomeAnimeUiModel
import com.reianix.reianix_local.ui.model.presentationStateLabelRes
import com.reianix.reianix_local.ui.model.ReiAnixHomeLibraryUiState
import com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus
import com.reianix.reianix_local.ui.model.ReiAnixLibraryUiState
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToDetails
import com.reianix.reianix_local.ui.navigation.navigateToMyList
import com.reianix.reianix_local.ui.player.rememberEpisodeLauncher
import com.reianix.reianix_local.ui.navigation.navigateToTopLevel
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
import com.reianix.reianix_local.ui.theme.reiAnixScreenWidth
import com.reianix.reianix_local.ui.theme.LocalReiAnixPosterSize
import com.reianix.reianix_local.ui.theme.ReiAnixResponsiveRoot
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ReiAnixHomeRoute(
    navController: NavHostController,
    viewModel: ReiAnixLibraryViewModel = rememberReiAnixLibraryViewModel(),
    cardSize: String = "medium",
    showThumbnails: Boolean = true,
    continueWatchingEnabled: Boolean = true,
    continueWatchingLimit: Int = 10,
    onOpenCollector: () -> Unit = {},
) {
    val playEpisode = rememberEpisodeLauncher(viewModel)
    val state by viewModel.homeState.collectAsStateWithLifecycle(minActiveState = reiAnixVisibleCollectionState())
    val personalListMutationError by viewModel.personalListMutationError.collectAsStateWithLifecycle(minActiveState = reiAnixVisibleCollectionState())
    val hasContinueWatching = if (continueWatchingEnabled && continueWatchingLimit > 0) {
        viewModel.hasContinueWatching.collectAsStateWithLifecycle(minActiveState = reiAnixVisibleCollectionState()).value
    } else {
        false
    }
    val continueWatching: @Composable () -> List<ReiAnixContinueWatchingUiModel> = {
        if (continueWatchingEnabled) {
            viewModel.continueWatching.collectAsStateWithLifecycle(minActiveState = reiAnixVisibleCollectionState()).value
        } else {
            emptyList()
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        com.reianix.reianix_local.ui.LocalPosterPreviewFavorite provides viewModel::toggleFavorite,
    ) {
    ReiAnixHomeObservedScreen(
        state = state,
        hasContinueWatching = hasContinueWatching,
        continueWatching = continueWatching,
        continueWatchingLimit = continueWatchingLimit.coerceAtLeast(0),
        personalListMutationError = personalListMutationError,
        onDismissMutationError = viewModel::clearPersonalListMutationError,
        cardSize = cardSize,
        showThumbnails = showThumbnails,
        onOpenProfile = { navController.navigate(ReiAnixRoutes.PROFILE) { launchSingleTop = true } },
        onSearch = { navController.navigateToTopLevel(ReiAnixRoutes.SEARCH) },
        onOpenDetails = { animeId ->
            navController.navigateToDetails(
                animeId = animeId.toString(),
                origin = ReiAnixRoutes.HOME,
            )
        },
        onWatch = playEpisode,
        onToggleFavorite = viewModel::toggleFavorite,
        onOpenMyList = { navController.navigateToMyList() },
        onOpenLibrary = { navController.navigateToTopLevel(ReiAnixRoutes.LIBRARY) },
        onRefresh = viewModel::refresh,
        onSelectSource = viewModel::selectSafTree,
        onOpenTimeline = {
            navController.navigate(ReiAnixRoutes.timeline("animes")) { launchSingleTop = true }
        },
    )
    }
}


@Composable
private fun ReiAnixHomeObservedScreen(
    state: ReiAnixHomeLibraryUiState,
    hasContinueWatching: Boolean,
    continueWatching: @Composable () -> List<ReiAnixContinueWatchingUiModel>,
    continueWatchingLimit: Int = Int.MAX_VALUE,
    personalListMutationError: String?,
    onDismissMutationError: () -> Unit,
    cardSize: String = "medium",
    showThumbnails: Boolean = true,
    onOpenProfile: () -> Unit,
    onSearch: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onWatch: (Long, Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenMyList: () -> Unit,
    onOpenLibrary: () -> Unit,
    onRefresh: () -> Unit,
    onSelectSource: () -> Unit,
    onOpenTimeline: () -> Unit,
) {
    ReiAnixResponsiveRoot {
    val scrollHeaderState = rememberReiAnixScrollAwareHeaderState()
    val hasPreviousContent = state.animes.isNotEmpty()
    val hasOperationalError = state.status == ReiAnixLibraryLoadStatus.ERROR ||
        !state.error.isNullOrBlank()
    val operationalNotice = when {
        hasPreviousContent && hasOperationalError ->
            stringResource(R.string.flow_library_refresh_failed) +
                state.error?.takeIf(String::isNotBlank)?.let { " $it" }.orEmpty()
        hasPreviousContent && state.status == ReiAnixLibraryLoadStatus.LOADING ->
            stringResource(R.string.flow_library_refreshing)
        hasPreviousContent && state.status == ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE ->
            stringResource(R.string.flow_library_source_preserved)
        else -> null
    }
    val overlayHeader = hasPreviousContent &&
        state.status != ReiAnixLibraryLoadStatus.EMPTY &&
        personalListMutationError.isNullOrBlank() && operationalNotice == null
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (overlayHeader) Modifier else Modifier.nestedScroll(scrollHeaderState.nestedScrollConnection))
            .background(reiAnixScreenBackground())
            .then(if (!hasPreviousContent || state.status == ReiAnixLibraryLoadStatus.EMPTY) Modifier.reiAnixLandscapeSafeSides() else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val header: @Composable () -> Unit = {
            HomeHeader(
                onSearch = onSearch,
                onOpenTimeline = onOpenTimeline,
                onOpenProfile = onOpenProfile,
            )
        }
        if (!overlayHeader) {
            ReiAnixScrollAwareHeader(state = scrollHeaderState) { header() }
        }

        if (!personalListMutationError.isNullOrBlank()) {
            HomeNotice(
                message = personalListMutationError,
                isError = true,
                onDismiss = onDismissMutationError,
            )
        }

        if (operationalNotice != null) {
            HomeNotice(
                message = operationalNotice,
                isError = hasOperationalError,
                actionLabel = if (hasOperationalError) "Tentar novamente" else null,
                onAction = if (hasOperationalError) onRefresh else null,
            )
        }

        when (state.status) {
            ReiAnixLibraryLoadStatus.LOADING -> {
                if (state.animes.isNotEmpty()) {
                    HomeObservedContent(
                        state = state,
                        scrollHeaderState = if (overlayHeader) null else scrollHeaderState,
                        heroHeader = if (overlayHeader) header else null,
                        hasContinueWatching = hasContinueWatching,
                        continueWatching = continueWatching,
                        continueWatchingLimit = continueWatchingLimit,
                        cardSize = cardSize,
                        showThumbnails = showThumbnails,
                    onOpenDetails = onOpenDetails,
                        onWatch = onWatch,
                        onToggleFavorite = onToggleFavorite,
                        onOpenMyList = onOpenMyList,
                        onOpenLibrary = onOpenLibrary,
                    )
                } else {
                    HomeLoading()
                }
            }
            ReiAnixLibraryLoadStatus.ERROR -> {
                // Never discard a usable catalog because a later projection failed.
                if (state.animes.isNotEmpty()) {
                    HomeObservedContent(
                        state = state,
                        scrollHeaderState = if (overlayHeader) null else scrollHeaderState,
                        heroHeader = if (overlayHeader) header else null,
                        hasContinueWatching = hasContinueWatching,
                        continueWatching = continueWatching,
                        continueWatchingLimit = continueWatchingLimit,
                        cardSize = cardSize,
                        showThumbnails = showThumbnails,
                    onOpenDetails = onOpenDetails,
                        onWatch = onWatch,
                        onToggleFavorite = onToggleFavorite,
                        onOpenMyList = onOpenMyList,
                        onOpenLibrary = onOpenLibrary,
                    )
                } else {
                    ReiAnixRecoverableErrorState(
                        title = stringResource(R.string.ui_load_library),
                        message = state.error ?: stringResource(R.string.flow_library_return_error),
                        onRetry = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE -> {
                if (state.animes.isNotEmpty()) {
                    HomeObservedContent(
                        state = state,
                        scrollHeaderState = if (overlayHeader) null else scrollHeaderState,
                        heroHeader = if (overlayHeader) header else null,
                        hasContinueWatching = hasContinueWatching,
                        continueWatching = continueWatching,
                        continueWatchingLimit = continueWatchingLimit,
                        cardSize = cardSize,
                        showThumbnails = showThumbnails,
                    onOpenDetails = onOpenDetails,
                        onWatch = onWatch,
                        onToggleFavorite = onToggleFavorite,
                        onOpenMyList = onOpenMyList,
                        onOpenLibrary = onOpenLibrary,
                    )
                } else {
                    ReiAnixSourceUnavailableState(
                        title = stringResource(R.string.ui_local_unavailable),
                        message = stringResource(R.string.ui_source_unavailable),
                        actionLabel = stringResource(R.string.flow_select_folder),
                        onAction = onSelectSource,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            ReiAnixLibraryLoadStatus.EMPTY -> {
                if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    ReiAnixEmptyLibraryState(
                        transparentOnWallpaper = true,
                        message = stringResource(R.string.ui_setup_folder),
                        actionLabel = stringResource(R.string.flow_select_folder),
                        onAction = onSelectSource,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    ReiAnixEmptyLibraryState(
                        transparentOnWallpaper = true,
                        message = stringResource(R.string.ui_no_videos),
                        actionLabel = stringResource(R.string.flow_select_folder),
                        onAction = onSelectSource,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            ReiAnixLibraryLoadStatus.READY -> HomeObservedContent(
                state = state,
                scrollHeaderState = if (overlayHeader) null else scrollHeaderState,
                heroHeader = if (overlayHeader) header else null,
                hasContinueWatching = hasContinueWatching,
                continueWatching = continueWatching,
                continueWatchingLimit = continueWatchingLimit,
                cardSize = cardSize,
                    showThumbnails = showThumbnails,
                    onOpenDetails = onOpenDetails,
                onWatch = onWatch,
                onToggleFavorite = onToggleFavorite,
                onOpenMyList = onOpenMyList,
                onOpenLibrary = onOpenLibrary,
            )
        }
    }

    }
}

@Composable
private fun ColumnScope.HomeObservedContent(
    state: ReiAnixHomeLibraryUiState,
    scrollHeaderState: ReiAnixScrollAwareHeaderState?,
    heroHeader: (@Composable () -> Unit)?,
    hasContinueWatching: Boolean,
    continueWatching: @Composable () -> List<ReiAnixContinueWatchingUiModel>,
    continueWatchingLimit: Int = Int.MAX_VALUE,
    cardSize: String = "medium",
    showThumbnails: Boolean = true,
    onOpenDetails: (Long) -> Unit,
    onWatch: (Long, Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenMyList: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    val sections = state.sections ?: return
    val inListLabel = stringResource(R.string.flow_in_my_list)
    val addListLabel = stringResource(R.string.flow_add_my_list)
    HomeReadyContent(
        sections = sections,
        animesById = state.animesById,
        scrollHeaderState = scrollHeaderState,
        heroHeader = heroHeader,
        hasContinueWatching = hasContinueWatching,
        continueWatching = continueWatching,
        continueWatchingLimit = continueWatchingLimit,
        cardSize = cardSize,
                    showThumbnails = showThumbnails,
                    onOpenDetails = onOpenDetails,
        onWatch = onWatch,
        onHeroSecondaryAction = { featured -> onToggleFavorite(featured.id) },
        heroSecondaryLabel = { anime -> if (anime.favorite) inListLabel else addListLabel },
        onOpenMyList = onOpenMyList,
        onOpenLibrary = onOpenLibrary,
    )
}

@Composable
fun ReiAnixHomeScreen(
    state: ReiAnixLibraryUiState,
    cardSize: String = "medium",
    showThumbnails: Boolean = true,
    onSearch: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onWatch: (episodeId: Long, animeId: Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onRefresh: () -> Unit,
    onOpenMyList: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onSelectSource: () -> Unit = onRefresh,
    onOpenProfile: () -> Unit = {},
) {
    ReiAnixResponsiveRoot {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(reiAnixScreenBackground())
            .then(if (state.animes.isEmpty() || state.status == ReiAnixLibraryLoadStatus.EMPTY) Modifier.reiAnixLandscapeSafeSides() else Modifier),
    ) {
        val overlayHeader = state.animes.isNotEmpty() && state.status != ReiAnixLibraryLoadStatus.EMPTY
        val header: @Composable () -> Unit = {
            HomeHeader(onSearch = onSearch, onOpenProfile = onOpenProfile)
        }
        if (!overlayHeader) header()

        when (state.status) {
            ReiAnixLibraryLoadStatus.LOADING -> {
                if (state.animes.isNotEmpty()) {
                    HomeContent(
                        state = state,
                        heroHeader = if (overlayHeader) header else null,
                        cardSize = cardSize,
                        showThumbnails = showThumbnails,
                        onOpenDetails = onOpenDetails,
                        onWatch = onWatch,
                        onToggleFavorite = onToggleFavorite,
                        onOpenMyList = onOpenMyList,
                        onOpenLibrary = onOpenLibrary,
                    )
                } else {
                    HomeLoading()
                }
            }
            ReiAnixLibraryLoadStatus.ERROR -> {
                if (state.animes.isNotEmpty()) {
                    HomeContent(
                        state = state,
                        heroHeader = if (overlayHeader) header else null,
                        cardSize = cardSize,
                        showThumbnails = showThumbnails,
                        onOpenDetails = onOpenDetails,
                        onWatch = onWatch,
                        onToggleFavorite = onToggleFavorite,
                        onOpenMyList = onOpenMyList,
                        onOpenLibrary = onOpenLibrary,
                    )
                } else {
                    HomeError(
                        message = state.error ?: stringResource(R.string.ui_load_library),
                        onRefresh = onRefresh,
                    )
                }
            }
            ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE -> {
                if (state.animes.isNotEmpty()) {
                    HomeContent(
                        state = state,
                        heroHeader = if (overlayHeader) header else null,
                        cardSize = cardSize,
                        showThumbnails = showThumbnails,
                        onOpenDetails = onOpenDetails,
                        onWatch = onWatch,
                        onToggleFavorite = onToggleFavorite,
                        onOpenMyList = onOpenMyList,
                        onOpenLibrary = onOpenLibrary,
                    )
                } else {
                    HomeMessage(
                        title = stringResource(R.string.ui_local_unavailable),
                        message = stringResource(R.string.ui_source_unavailable),
                        actionLabel = stringResource(R.string.flow_select_folder),
                        onAction = onSelectSource,
                    )
                }
            }
            ReiAnixLibraryLoadStatus.EMPTY -> HomeMessage(
                transparentOnWallpaper = true,
                title = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    stringResource(R.string.flow_library_setup)
                } else {
                    stringResource(R.string.flow_library_no_content)
                },
                message = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    stringResource(R.string.flow_library_choose_folder)
                } else {
                    stringResource(R.string.ui_no_videos)
                },
                actionLabel = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    stringResource(R.string.flow_select_folder)
                } else {
                    stringResource(R.string.more_refresh)
                },
                onAction = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    onSelectSource
                } else {
                    onRefresh
                },
            )
            ReiAnixLibraryLoadStatus.READY -> HomeContent(
                state = state,
                heroHeader = if (overlayHeader) header else null,
                cardSize = cardSize,
                    showThumbnails = showThumbnails,
                    onOpenDetails = onOpenDetails,
                onWatch = onWatch,
                onToggleFavorite = onToggleFavorite,
                onOpenMyList = onOpenMyList,
                onOpenLibrary = onOpenLibrary,
            )
        }
    }

    }
}

@Composable
private fun HomeNotice(
    message: String,
    isError: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .reiAnixLandscapeSafeSides()
            .padding(horizontal = ReiAnixTokens.Spacing.md),
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = ReiAnixTokens.Spacing.md,
                    vertical = ReiAnixTokens.Spacing.sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (actionLabel != null && onAction != null) {
                ReiAnixCompactButton(
                    text = actionLabel,
                    onClick = onAction,
                )
            }
            if (onDismiss != null) {
                ReiAnixCompactButton(
                    text = stringResource(R.string.ui_dismiss),
                    onClick = onDismiss,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(ReiAnixTokens.Spacing.sm))
}

@Composable
internal fun HomeHeader(
    onSearch: () -> Unit,
    onOpenTimeline: (() -> Unit)? = null,
    onOpenProfile: () -> Unit = {},
) {
    // The header follows Android accessibility independently of poster sizing.
    ReiAnixHybridSystemContent {
    Row(
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .reiAnixLandscapeSafeSides()
            .offset(y = if (LocalReiAnixResponsiveMetrics.current.isLandscape) 12.dp else 0.dp)
            .heightIn(min = 48.dp)
            .padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(modifier = Modifier.weight(1f)) {
            // Keep the logo independent of the user-selected app typeface.
            // Its natural text width (not the weighted header slot) sizes the gradient.
            BasicText(
                text = "ReiAnix",
                style = TextStyle(
                    brush = remember {
                        Brush.horizontalGradient(
                            0f to Color(ReiAnixWordmarkColors.white),
                            ReiAnixWordmarkColors.middleStop to Color(ReiAnixWordmarkColors.lightBlue),
                            1f to Color(ReiAnixWordmarkColors.blue),
                        )
                    },
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    lineHeight = 26.sp,
                    letterSpacing = 0.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
        }
        if (onOpenTimeline != null) {
            HomeHeaderIcon(Icons.Filled.History, stringResource(R.string.more_timeline), onOpenTimeline)
        }
        HomeHeaderIcon(Icons.Filled.Search, stringResource(R.string.flow_search_local_label), onSearch)
        ReiAnixProfileHeaderAction(onClick = onOpenProfile)
    }
    // Move the controls upward within the existing hero footprint, without
    // moving the featured title or playback buttons down.
    Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun HomeHeaderIcon(icon: ImageVector, label: String, action: () -> Unit) {
    IconButton(onClick = action, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun ColumnScope.HomeContent(
    state: ReiAnixLibraryUiState,
    heroHeader: (@Composable () -> Unit)?,
    cardSize: String = "medium",
    showThumbnails: Boolean = true,
    onOpenDetails: (Long) -> Unit,
    onWatch: (Long, Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenMyList: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    // Standalone screen callers supply whole UI models directly. The observed
    // route receives the corresponding projection from the ViewModel worker.
    val animes = remember(state.animes) {
        state.animes.map { ReiAnixHomeLibraryUiState.projectAnime(it) }
    }
    val sections = remember(animes) { buildReiAnixHomeSections(animes) }
    val animesById = remember(animes) { animes.associateBy { it.id } }
    val detailsLabel = stringResource(R.string.ui_details)

    HomeReadyContent(
        sections = sections,
        animesById = animesById,
        heroHeader = heroHeader,
        hasContinueWatching = state.continueWatching.isNotEmpty(),
        continueWatching = { state.continueWatching },
        cardSize = cardSize,
        showThumbnails = showThumbnails,
        onOpenDetails = onOpenDetails,
        onWatch = onWatch,
        onHeroSecondaryAction = { featured -> onOpenDetails(featured.id) },
        heroSecondaryLabel = { detailsLabel },
        onOpenMyList = onOpenMyList,
        onOpenLibrary = onOpenLibrary,
    )
}

@Composable
private fun ColumnScope.HomeReadyContent(
    sections: ReiAnixHomeSections,
    animesById: Map<Long, ReiAnixHomeAnimeUiModel>,
    hasContinueWatching: Boolean,
    continueWatching: @Composable () -> List<ReiAnixContinueWatchingUiModel>,
    continueWatchingLimit: Int = Int.MAX_VALUE,
    cardSize: String = "medium",
    showThumbnails: Boolean = true,
    onOpenDetails: (Long) -> Unit,
    onWatch: (Long, Long) -> Unit,
    onHeroSecondaryAction: (ReiAnixHomeAnimeUiModel) -> Unit,
    heroSecondaryLabel: (ReiAnixHomeAnimeUiModel) -> String,
    onOpenMyList: () -> Unit,
    onOpenLibrary: () -> Unit,
    scrollHeaderState: ReiAnixScrollAwareHeaderState? = null,
    heroHeader: (@Composable () -> Unit)? = null,
) {
    val active = LocalReiAnixDestinationActive.current
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    StopHomeScrollWhenInactive(listState, active)
    ObserveCoverViewport(listState, active,
        scrolling = { listState.isScrollInProgress },
        keys = { listState.layoutInfo.visibleItemsInfo.map { it.key } })
    LaunchedEffect(listState, scrollHeaderState, active) {
        if (!active) return@LaunchedEffect
        val headerState = scrollHeaderState ?: return@LaunchedEffect
        snapshotFlow {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }.collect { isAtTop ->
            headerState.updateContentAtTop(isAtTop)
        }
    }
    val responsive = LocalReiAnixResponsiveMetrics.current
    val posterSize = LocalReiAnixPosterSize.current
    val posterCardWidth = responsive.posterCardWidth(posterSize)
    var expandedSection by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = active && expandedSection != null) { expandedSection = null }

    if (expandedSection != null) {
        val isContinue = expandedSection == "continue"
        ReiAnixTopBar(
            title = stringResource(if (isContinue) R.string.ui_continue_watching else R.string.flow_airing),
            navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
            onNavigationClick = { expandedSection = null },
        )
        val gridModifier = Modifier.weight(1f).fillMaxWidth().reiAnixLandscapeSafeSides()
        if (isContinue) {
            HomeExpandedContinueWatching(
                modifier = gridModifier,
                continueWatching = continueWatching,
                showThumbnails = showThumbnails,
                onWatch = onWatch,
            )
        } else {
            ReiAnixStandardPosterContent {
                val responsive = LocalReiAnixResponsiveMetrics.current
                val posterCardWidth = responsive.posterCardWidth(posterSize)
                val gridState = rememberLazyGridState()
                StopHomeScrollWhenInactive(gridState, active)
                ObserveCoverViewport(gridState, active,
                    scrolling = { gridState.isScrollInProgress },
                    keys = { gridState.layoutInfo.visibleItemsInfo.map { it.key } })
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(posterCardWidth),
                    modifier = gridModifier,
                    state = gridState,
                    userScrollEnabled = active,
                    contentPadding = PaddingValues(start = responsive.horizontalPadding, end = responsive.horizontalPadding, top = responsive.horizontalPadding, bottom = responsive.horizontalPadding + LocalFloatingNavClearance.current),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(sections.airingIds, key = { "anime:$it" }, contentType = { "home-media-anime" }) { animeId ->
                        val anime = animesById.getValue(animeId)
                        HomeMediaCard(anime, posterCardWidth, Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null)) { onOpenDetails(anime.id) }
                    }
                }
            }
        }
        return
    }

    var pull by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var fingerDown by remember { mutableStateOf(false) }
    val animate = ReiAnixMotionPolicy.systemAnimationsEnabled()
    LaunchedEffect(active) {
        if (!active) {
            fingerDown = false
            pull = 0f
        }
    }
    // A compact ReiAnix hero must not stretch by the same absolute distance
    // as a full-screen hero. Limit expansion to 16% of its normal body height.
    val maxPull = with(LocalDensity.current) {
        minOf(48.dp, responsive.homeHeroHeight() * .16f).toPx().coerceAtLeast(1f)
    }
    val stretch = if (active) {
        androidx.compose.animation.core.animateFloatAsState(
            pull,
            animationSpec = if (!animate || fingerDown) androidx.compose.animation.core.snap()
                else androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 320f),
            label = "banner stretch",
        )
    } else {
        null
    }
    val stretchConnection = remember(listState, maxPull, animate) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull <= 0f || available.y >= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                val consumed = available.y.coerceAtLeast(-pull)
                pull = (pull + consumed).coerceIn(0f, maxPull)
                return Offset(0f, consumed)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!animate || !fingerDown || listState.canScrollBackward || available.y <= 0f ||
                    source != NestedScrollSource.UserInput) return Offset.Zero
                val remaining = (1f - pull / maxPull).coerceIn(0f, 1f)
                val delta = (available.y * .30f * remaining * remaining)
                    .coerceAtMost((maxPull - pull).coerceAtLeast(0f))
                pull = (pull + delta).coerceIn(0f, maxPull)
                // Own the overscroll here rather than stacking the platform
                // stretch effect on top of the custom banner deformation.
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                val hadStretch = pull > .5f
                fingerDown = false
                pull = 0f
                return if (hadStretch && available.y > 0f) Velocity(0f, available.y) else Velocity.Zero
            }
        }
    }
    LazyColumn(
        modifier = Modifier.nestedScroll(stretchConnection).pointerInput(active) {
                if (!active) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    fingerDown = true
                    try {
                        do {
                            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        fingerDown = false
                        pull = 0f
                    }
                }
            }
            .weight(1f)
            .reiAnixScreenWidth(responsive)
            .fillMaxWidth()
            .testTag("reianix-benchmark-home-list"),
        state = listState,
        userScrollEnabled = active,
        contentPadding = PaddingValues(bottom = ReiAnixTokens.Spacing.xxl + LocalFloatingNavClearance.current),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        val slides = sections.heroIds
        if (slides.isNotEmpty()) {
            item(key = "home-hero", contentType = "home-hero") {
                val initialPage = if (slides.size > 1) (Int.MAX_VALUE / 2 / slides.size) * slides.size else 0
                val pager = rememberPagerState(initialPage = initialPage) {
                    if (slides.size > 1) Int.MAX_VALUE else 1
                }
                val scope = rememberCoroutineScope()
                val heroVisible by remember(listState) {
                    derivedStateOf { listState.firstVisibleItemIndex == 0 }
                }
                val carouselActive = active && heroVisible && slides.size > 1
                StopHomeScrollWhenInactive(pager, carouselActive)
                LaunchedEffect(slides, pager, carouselActive, fingerDown, animate) {
                    if (!carouselActive || fingerDown) return@LaunchedEffect
                    while (true) {
                        val page = snapshotFlow {
                            pager.settledPage.takeUnless { pager.isScrollInProgress }
                        }.filterNotNull().first()
                        val interacted = withTimeoutOrNull(8_000L) {
                            snapshotFlow { pager.isScrollInProgress || pager.settledPage != page }.first { it }
                        }
                        if (interacted != null || pager.isScrollInProgress || pager.settledPage != page) continue
                        val next = if (page < Int.MAX_VALUE - 2) page + 1 else initialPage
                        // Input can cancel the scroll mutation while the timer keeps waiting for an idle page.
                        coroutineScope {
                            launch {
                                if (animate) pager.animateScrollToPage(next) else pager.scrollToPage(next)
                            }
                        }
                    }
                }
                // Give the indicators their own measured space below the artwork.
                // Neither the pager nor its animated layers may draw into the next section.
                Column(Modifier.fillMaxWidth().clipToBounds()) {
                    HorizontalPager(
                        modifier = Modifier.fillMaxWidth().clipToBounds(),
                        state = pager,
                        beyondViewportPageCount = 0,
                        userScrollEnabled = active,
                        key = { it },
                    ) { page ->
                        val pageOffset = { (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1f, 1f) }
                        Box(Modifier.fillMaxWidth().clipToBounds().graphicsLayer {
                            if (animate) alpha = 1f - kotlin.math.abs(pageOffset()) * .12f
                        }) {
                            HomeHero(
                                anime = animesById.getValue(slides[page % slides.size]),
                                header = heroHeader,
                                onOpenDetails = onOpenDetails,
                                onWatch = onWatch,
                                onSecondaryAction = onHeroSecondaryAction,
                                secondaryLabel = heroSecondaryLabel,
                                scrollOffset = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 0 },
                                pullOffset = { stretch?.value ?: 0f },
                                pageOffset = { if (animate) pageOffset() else 0f },
                            )
                        }
                    }
                    if (slides.size > 1) Row(
                        Modifier.fillMaxWidth()
                            .reiAnixLandscapeSafeSides()
                            .padding(start = 18.dp, top = 6.dp, bottom = 2.dp)
                            .testTag("home-featured-indicators"),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        slides.indices.forEach { index ->
                            val isSelected = index == pager.currentPage % slides.size
                            val targetWidth = if (isSelected) 18.dp else 5.dp
                            val width = if (animate && carouselActive) {
                                androidx.compose.animation.core.animateDpAsState(
                                    targetWidth,
                                    animationSpec = androidx.compose.animation.core.spring(stiffness = 600f),
                                    label = "indicator",
                                ).value
                            } else {
                                targetWidth
                            }
                            Box(Modifier.width(width).height(4.dp).background(
                                if (isSelected) Color.White else Color.White.copy(alpha = .72f),
                                androidx.compose.foundation.shape.CircleShape,
                            ).clickable(enabled = carouselActive) { scope.launch {
                                val current = pager.currentPage
                                var delta = index - current % slides.size
                                if (delta > slides.size / 2) delta -= slides.size
                                if (delta < -slides.size / 2) delta += slides.size
                                val target = (current + delta).coerceIn(0, pager.pageCount - 1)
                                if (animate) pager.animateScrollToPage(target) else pager.scrollToPage(target)
                            } })
                        }
                    }
                }
            }
        }
        if (hasContinueWatching) {
            item(key = "home-section-continue", contentType = "home-continue-section") {
                HomeContinueSection(
                    continueWatching = continueWatching,
                    limit = continueWatchingLimit,
                    showThumbnails = showThumbnails,
                    onWatch = onWatch,
                    onSeeAll = { expandedSection = "continue" },
                )
            }
        }
        homeMediaSection(
            "airing", R.string.flow_airing, sections.airingIds.take(12),
            animesById, posterCardWidth, onOpenDetails,
            onSeeAll = { expandedSection = "airing" },
        )
        homeMediaSection(
            "recently-added", R.string.ui_recent_added, sections.recentlyAddedIds,
            animesById, posterCardWidth, onOpenDetails,
        )
        homeMediaSection(
            "recently-watched", R.string.ui_recent_watched, sections.recentlyWatchedIds,
            animesById, posterCardWidth, onOpenDetails,
        )
        homeMediaSection(
            "my-list", R.string.ui_my_list, sections.favoriteIds,
            animesById, posterCardWidth, onOpenDetails,
            contentDescriptionRes = R.string.a11y_home_my_list,
        )
        homeMediaSection(
            "rated", R.string.flow_top_rated, sections.topRatedIds,
            animesById, posterCardWidth, onOpenDetails,
        )
        homeMediaSection(
            "recommended", R.string.more_recommendations, sections.recommendedIds,
            animesById, posterCardWidth, onOpenDetails,
        )
        sections.genreSections.forEach { section ->
            item(key = "home-section-genre:" + section.key, contentType = "home-media-section") {
                val title = localizedGenreLabel(section.title)
                HomeMediaSection(
                    title = title,
                    animeIds = section.animeIds,
                    animesById = animesById,
                    cardWidth = posterCardWidth,
                    onOpenDetails = onOpenDetails,
                    contentDescription = stringResource(R.string.a11y_home_section, title),
                )
            }
        }
        homeMediaSection(
            "movies", R.string.ui_movies, sections.movieIds,
            animesById, posterCardWidth, onOpenDetails,
        )
    }
}

private fun LazyListScope.homeMediaSection(
    key: String,
    titleRes: Int,
    animeIds: List<Long>,
    animesById: Map<Long, ReiAnixHomeAnimeUiModel>,
    cardWidth: androidx.compose.ui.unit.Dp,
    onOpenDetails: (Long) -> Unit,
    contentDescriptionRes: Int? = null,
    onSeeAll: (() -> Unit)? = null,
) {
    if (animeIds.isEmpty()) return
    item(key = "home-section-" + key, contentType = "home-media-section") {
        val title = stringResource(titleRes)
        HomeMediaSection(
            title = title,
            animeIds = animeIds,
            animesById = animesById,
            cardWidth = cardWidth,
            onOpenDetails = onOpenDetails,
            contentDescription = if (contentDescriptionRes == null) {
                stringResource(R.string.a11y_home_section, title)
            } else {
                stringResource(contentDescriptionRes)
            },
            onSeeAll = onSeeAll,
        )
    }
}

@Composable
private fun StopHomeScrollWhenInactive(state: ScrollableState, active: Boolean) {
    LaunchedEffect(state, active) {
        if (!active) state.stopScroll(MutatePriority.PreventUserInput)
    }
}

@Composable
private fun HomeHero(
    anime: ReiAnixHomeAnimeUiModel,
    onOpenDetails: (Long) -> Unit,
    onWatch: (Long, Long) -> Unit,
    onSecondaryAction: (ReiAnixHomeAnimeUiModel) -> Unit,
    secondaryLabel: (ReiAnixHomeAnimeUiModel) -> String,
    pullOffset: () -> Float = { 0f },
    scrollOffset: () -> Int = { 0 },
    pageOffset: () -> Float = { 0f },
    header: (@Composable () -> Unit)? = null,
) {
    val heroHeight = LocalReiAnixResponsiveMetrics.current.homeHeroHeight()
    val wallpaperVisible = LocalReiAnixWallpaperVisible.current
    val background = MaterialTheme.colorScheme.background

    // Bring back the previous wide, cinematic Home artwork and text-first composition.
    Box(
        Modifier.fillMaxWidth()
            .clipToBounds()
            .testTag("home-featured-banner")
            .clickable(role = Role.Button) { onOpenDetails(anime.id) },
    ) {
        val fade = if (wallpaperVisible) {
            Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White,
                            .86f to Color.White,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
        } else Modifier

        Box(Modifier.matchParentSize().then(fade)) {
            ReiAnixBackdrop(
                localPath = anime.artwork?.backdropLocalPath,
                fallbackLocalPath = anime.artwork?.localPath,
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
                    .layout { measurable, constraints ->
                        // Keep Coil's decode bounds unchanged while stretching.
                        // Only the already loaded image layer grows, once, from its top edge.
                        val extra = pullOffset().coerceAtLeast(0f).roundToInt()
                        val normalHeight = (constraints.maxHeight - extra).coerceAtLeast(1)
                        val child = measurable.measure(
                            constraints.copy(minHeight = normalHeight, maxHeight = normalHeight),
                        )
                        val height = constraints.maxHeight
                        layout(child.width, height) {
                            child.placeRelativeWithLayer(0, 0) {
                                val zoom = (height.toFloat() / normalHeight).coerceAtLeast(1f)
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f)
                                scaleX = zoom
                                scaleY = zoom
                            }
                        }
                    }
                    .graphicsLayer {
                        val offset = scrollOffset().toFloat().coerceIn(0f, size.height)
                        translationY = offset * .28f
                        translationX = pageOffset() * size.width * .055f
                        scaleX = 1f + kotlin.math.abs(pageOffset()) * .14f
                        scaleY = scaleX
                    },
                identity = anime.stableKey,
                maxDimensionPx = 768,
                externalUrl = anime.artwork?.backdropExternalUrl,
                fallbackExternalUrl = anime.artwork?.externalUrl,
                sourceRevisions = anime.artwork?.sourceRevisions.orEmpty(),
            )

            Box(
                Modifier.fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to background.copy(alpha = .50f),
                            .44f to background.copy(alpha = .14f),
                            .70f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                    )
                    .background(
                        Brush.verticalGradient(
                            0f to if (header != null) Color.Black.copy(alpha = .72f) else Color.Transparent,
                            .25f to Color.Black.copy(alpha = .12f),
                            .40f to Color.Transparent,
                            .66f to background.copy(alpha = .22f),
                            .84f to background.copy(alpha = .76f),
                            1f to background.copy(alpha = if (wallpaperVisible) .82f else 1f),
                        ),
                    ),
            )
        }

        Column(Modifier.fillMaxWidth()) {
            if (header != null) {
                // Keep the white header readable even when the app uses a light theme.
                MaterialTheme(colorScheme = reiAnixDarkPaletteScheme()) { header() }
            }

            Box(
                Modifier.fillMaxWidth().layout { measurable, constraints ->
                    // Preserve the original measured hero height and its pull-to-stretch behavior.
                    val minimum = heroHeight.roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
                    val child = measurable.measure(constraints.copy(minHeight = minimum))
                    val extra = pullOffset().coerceAtLeast(0f).roundToInt()
                        .coerceAtMost((constraints.maxHeight - child.height).coerceAtLeast(0))
                    layout(child.width, child.height + extra) { child.placeRelative(0, extra) }
                },
            ) {
                Column(
                    modifier = Modifier.align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(
                            start = ReiAnixTokens.Spacing.xl,
                            end = ReiAnixTokens.Spacing.xl,
                            bottom = ReiAnixTokens.Spacing.xl,
                        ),
                    verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                ) {
                    Surface(
                        shape = ReiAnixTokens.Shapes.chip,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.ui_featured),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(
                                horizontal = ReiAnixTokens.Spacing.md,
                                vertical = ReiAnixTokens.Spacing.xs,
                            ),
                        )
                    }

                    Text(
                        text = anime.title,
                        style = ReiAnixTokens.TypographyTokens.heroTitle,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val format = when (anime.format?.trim()?.uppercase(Locale.ROOT)) {
                        "TV" -> "TV"
                        "TV_SHORT" -> stringResource(R.string.flow_tv_short)
                        "MOVIE" -> stringResource(R.string.flow_movie)
                        "OVA" -> "OVA"
                        "ONA" -> "ONA"
                        "SPECIAL" -> stringResource(R.string.flow_special)
                        else -> null
                    }
                    val genre = anime.genres.firstOrNull { it.name.isNotBlank() }
                        ?.let { localizedGenreLabel(it.name) }
                    val count = anime.availableContentCount.takeIf {
                        it > 0 && anime.mediaKind != com.reianix.reianix_local.ui.model.ReiAnixMediaKind.VIDEO
                    }?.let { localizedEpisodeCount(it) }
                    val metadata = listOfNotNull(format, genre, count, anime.year?.toString())
                    val score = anime.score?.takeIf { it.isFinite() && it > 0.0 }
                    if (metadata.isNotEmpty() || score != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (metadata.isNotEmpty()) {
                                Text(
                                    text = metadata.joinToString(" • "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (score != null) {
                                Text(
                                    text = (if (metadata.isNotEmpty()) " • " else "") +
                                        "★ " + String.format(
                                            Locale.getDefault(),
                                            "%.1f",
                                            (score / 10.0).coerceIn(0.0, 10.0),
                                        ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFFFD54F),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    anime.description?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { description ->
                            Text(
                                text = description,
                                style = ReiAnixTokens.TypographyTokens.bodySecondary,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                    ) {
                        anime.playbackTargetEpisodeId?.let { episodeId ->
                            ReiAnixPrimaryButton(
                                text = localizedUiLabel(anime.playbackActionLabel),
                                enabled = anime.playbackActionLabel != "Indisponível",
                                onClick = { onWatch(episodeId, anime.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        ReiAnixSecondaryButton(
                            text = secondaryLabel(anime),
                            onClick = { onSecondaryAction(anime) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeExpandedContinueWatching(
    modifier: Modifier,
    continueWatching: @Composable () -> List<ReiAnixContinueWatchingUiModel>,
    showThumbnails: Boolean,
    onWatch: (Long, Long) -> Unit,
) {
    val episodes = continueWatching()
    val responsive = LocalReiAnixResponsiveMetrics.current
    val active = LocalReiAnixDestinationActive.current
    val state = rememberLazyGridState()
    StopHomeScrollWhenInactive(state, active)
    ObserveCoverViewport(state, active,
        scrolling = { state.isScrollInProgress },
        keys = { state.layoutInfo.visibleItemsInfo.map { it.key } })
    LazyVerticalGrid(
        columns = GridCells.Adaptive(responsive.homeContinueCardWidth),
        modifier = modifier,
        state = state,
        userScrollEnabled = active,
        contentPadding = PaddingValues(
            start = responsive.horizontalPadding,
            end = responsive.horizontalPadding,
            top = responsive.horizontalPadding,
            bottom = responsive.horizontalPadding + LocalFloatingNavClearance.current,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(episodes, key = { it.stableKey }, contentType = { "home-continue-episode" }) { episode ->
            Box(
                Modifier.animateItem(
                    fadeInSpec = null,
                    placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(),
                    fadeOutSpec = null,
                ),
            ) {
                HomeContinueCard(episode, showThumbnails, onWatch)
            }
        }
    }
}

@Composable
private fun HomeContinueSection(
    continueWatching: @Composable () -> List<ReiAnixContinueWatchingUiModel>,
    limit: Int,
    showThumbnails: Boolean = true,
    onWatch: (Long, Long) -> Unit,
    onSeeAll: (() -> Unit)? = null,
) {
    val episodes = continueWatching()
    val items = remember(episodes, limit) { episodes.take(limit) }
    if (items.isEmpty()) return
    val active = LocalReiAnixDestinationActive.current
    val state = rememberLazyListState()
    StopHomeScrollWhenInactive(state, active)
    ObserveCoverViewport(state, active,
        scrolling = { state.isScrollInProgress },
        keys = { state.layoutInfo.visibleItemsInfo.map { it.key } })
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .reiAnixLandscapeSafeSides()
            .padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
    ) {
        HomeSectionHeader(
            title = stringResource(R.string.ui_continue_watching),
            onSeeAll = onSeeAll,
        )

        LazyRow(
            state = state,
            userScrollEnabled = active,
            contentPadding = PaddingValues(
                end = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        ) {
            items(
                items = items,
                key = { it.stableKey },
                contentType = { "home-continue-episode" },
            ) { item ->
                Box(Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null)) {
                    HomeContinueCard(
                        item = item,
                        showThumbnails = showThumbnails,
                        onWatch = onWatch,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeContinueCard(
    item: ReiAnixContinueWatchingUiModel,
    showThumbnails: Boolean = true,
    onWatch: (Long, Long) -> Unit,
) {
    val progress = progressFraction(item.progressSeconds, item.durationSeconds)
    val progressText = progress?.let(::formatProgressPercent)
    val episodeText = episodeLabel(item.seasonNumber, item.number)
    val durationText = item.durationSeconds
        ?.takeIf { it.isFinite() && it > 0.0 }
        ?.let(::formatDuration)
    val detailText = listOfNotNull(
        episodeText.takeIf { it.isNotBlank() },
        item.displayTitle.takeIf { it.isNotBlank() },
        durationText,
        progressText,
    ).joinToString(" • ")

    Card(
        modifier = Modifier
            .width(LocalReiAnixResponsiveMetrics.current.homeContinueCardWidth)
            .clickable(onClick = { onWatch(item.episodeId, item.animeId) })
            .semantics {
                role = Role.Button
                contentDescription =
                    listOfNotNull(
                        item.animeTitle,
                        episodeText.takeIf { it.isNotBlank() },
                        item.displayTitle.takeIf { it.isNotBlank() },
                        durationText,
                        progressText,
                    ).joinToString(" — ")
            },
        shape = ReiAnixTokens.Shapes.card,
        colors = CardDefaults.cardColors(
            containerColor = reiAnixScreenBackground(),
            contentColor = if (LocalReiAnixWallpaperVisible.current) MaterialTheme.colorScheme.onSurface
                else androidx.compose.material3.contentColorFor(MaterialTheme.colorScheme.background),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (LocalReiAnixWallpaperVisible.current) 0.dp else ReiAnixTokens.Elevation.card),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ReiAnixTokens.Dimensions.homeLandscapeArtworkAspectRatio)
                    .clip(ReiAnixTokens.Shapes.artwork),
            ) {
                ReiAnixEpisodeThumbnail(
                    localPath = item.artwork?.localPath.takeIf { showThumbnails },
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    identity = item.stableKey,
                    externalUrl = item.artwork?.externalUrl.takeIf { showThumbnails },
                    sourceRevisions = item.artwork?.sourceRevisions.orEmpty(),
                )

                ReiAnixProgressIndicator(
                    progress = progress ?: 0f,
                    visible = progress != null,
                    announceProgress = false,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = ReiAnixTokens.Spacing.sm),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = ReiAnixTokens.Spacing.sm,
                        vertical = ReiAnixTokens.Spacing.sm,
                    )
                    .clearAndSetSemantics {},
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
            ) {
                Text(
                    text = item.animeTitle,
                    style = ReiAnixTokens.TypographyTokens.cardTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Clip,
                )
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun homeAnimeCardWidth(
    preference: String,
    responsive: com.reianix.reianix_local.ui.theme.ReiAnixResponsiveMetrics,
): androidx.compose.ui.unit.Dp = responsive.homeCardWidth(preference)

@Composable
private fun HomeMediaSection(
    title: String,
    animeIds: List<Long>,
    animesById: Map<Long, ReiAnixHomeAnimeUiModel>,
    cardWidth: androidx.compose.ui.unit.Dp = ReiAnixTokens.Dimensions.homeCardWidth,
    onOpenDetails: (Long) -> Unit,
    contentDescription: String,
    onSeeAll: (() -> Unit)? = null,
) {
    ReiAnixStandardPosterContent {
        val responsive = LocalReiAnixResponsiveMetrics.current
        val posterSize = LocalReiAnixPosterSize.current
        val effectiveCardWidth = if (LocalReiAnixStandardSizing.current) {
            responsive.posterCardWidth(posterSize)
        } else cardWidth
        val railPadding = responsive.posterRailPadding(posterSize)
        val railSpacing = responsive.posterRailSpacing(posterSize)
        val active = LocalReiAnixDestinationActive.current
        val state = rememberLazyListState()
        StopHomeScrollWhenInactive(state, active)
        ObserveCoverViewport(state, active,
            scrolling = { state.isScrollInProgress },
            keys = { state.layoutInfo.visibleItemsInfo.map { it.key } })
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .reiAnixLandscapeSafeSides()
                .padding(horizontal = railPadding),
            verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        ) {
            HomeSectionHeader(title = title, onSeeAll = onSeeAll)

            LazyRow(
                modifier = Modifier.semantics {
                    this.contentDescription = contentDescription
                },
                state = state,
                userScrollEnabled = active,
                contentPadding = PaddingValues(end = railPadding),
                horizontalArrangement = Arrangement.spacedBy(railSpacing),
            ) {
                items(
                    items = animeIds,
                    key = { "anime:$it" },
                    contentType = { "home-media-anime" },
                ) { animeId ->
                    val anime = animesById.getValue(animeId)
                    HomeMediaCard(
                        anime = anime,
                        modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null),
                        cardWidth = effectiveCardWidth,
                        onClick = { onOpenDetails(anime.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSectionHeader(
    title: String,
    onSeeAll: (() -> Unit)? = null,
) {
    ReiAnixHybridSystemContent {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReiAnixSectionTitle(
            title = title,
            modifier = Modifier.weight(1f),
        )

        if (onSeeAll != null) {
            val seeAllDescription = stringResource(R.string.flow_see_all_title, title)
            ReiAnixCompactButton(
                text = stringResource(R.string.ui_see_all),
                onClick = onSeeAll,
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = seeAllDescription
                },
            )
        }
    }
    }
}

@Composable
private fun HomeMediaCard(
    anime: ReiAnixHomeAnimeUiModel,
    cardWidth: androidx.compose.ui.unit.Dp = ReiAnixTokens.Dimensions.homeCardWidth,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // Match Coil's poster decode bound to the displayed poster size.
    val requestedPosterDimensionPx = with(LocalDensity.current) {
        (cardWidth / ReiAnixTokens.Dimensions.posterAspectRatio).roundToPx().coerceAtLeast(1)
    }
    val previewFavorite = com.reianix.reianix_local.ui.LocalPosterPreviewFavorite.current
    // Home, Biblioteca, Search and Minha Lista deliberately share the same
    // canonical anime card so artwork, state badges and progress never drift.
    ReiAnixAnimeCard(
        anime = anime,
        modifier = modifier.width(cardWidth),
        onClick = onClick,
        maxDimensionPx = requestedPosterDimensionPx,
        previewFavoriteAction = previewFavorite?.let { toggle -> { toggle(anime.id) } },
        bottomBadgeText = presentationStateLabelRes(anime.presentationState)?.let { stringResource(it) },
    )
}

@Composable
private fun ColumnScope.HomeLoading() {
    // Keep the existing screen geometry while SQLite restores the saved catalog.
    // A transient startup state should not replace the Home with a spinning loader.
    Spacer(modifier = Modifier.weight(1f).fillMaxWidth())
}

@Composable
private fun HomeError(
    message: String,
    onRefresh: () -> Unit,
) {
    ReiAnixRecoverableErrorState(
        title = stringResource(R.string.ui_load_library),
        message = message,
        onRetry = onRefresh,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun HomeMessage(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    transparentOnWallpaper: Boolean = false,
) {
    ReiAnixEmptyState(
        title = title,
        message = message,
        actionLabel = actionLabel,
        onAction = onAction,
        transparentOnWallpaper = transparentOnWallpaper,
        modifier = Modifier.fillMaxSize(),
    )
}

private fun progressFraction(
    progress: Double?,
    duration: Double?,
): Float? {
    val value = progress ?: return null
    val total = duration ?: return null
    if (!value.isFinite() || !total.isFinite() || total <= 0.0) return null
    return (value.coerceAtLeast(0.0) / total).coerceIn(0.0, 1.0).toFloat()
}

private fun formatDuration(seconds: Double): String {
    val totalSeconds = seconds
        .coerceAtLeast(0.0)
        .toLong()
    val minutes = totalSeconds / 60
    val remainingSeconds = totalSeconds % 60
    return if (minutes >= 60) {
        val hours = minutes / 60
        val remainingMinutes = minutes % 60
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, remainingMinutes, remainingSeconds)
    } else {
        String.format(Locale.getDefault(), "%d:%02d", minutes, remainingSeconds)
    }
}

private fun formatProgressPercent(progress: Float): String {
    val percentage = (progress.coerceIn(0f, 1f) * 100f)
    val roundedTenths = (percentage * 10f).roundToInt() / 10f
    return if (roundedTenths % 1f == 0f) {
        roundedTenths.toInt().toString() + "%"
    } else {
        String.format(Locale.getDefault(), "%.1f%%", roundedTenths)
    }
}

private fun episodeLabel(
    seasonNumber: Int?,
    number: Double?,
): String {
    val season = seasonNumber?.let { "T" + it }
    val episode = number?.let { formatEpisode(it) }?.let { "EP " + it }
    return listOfNotNull(season, episode).joinToString(" • ")
}

private fun formatEpisode(value: Double): String =
    if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        value.toString().trimEnd('0').trimEnd('.')
    }
