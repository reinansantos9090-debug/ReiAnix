package com.reianix.reianix_local.ui.library
import com.reianix.reianix_local.ui.theme.ReiAnixHybridSystemContent
import com.reianix.reianix_local.ui.theme.ReiAnixHybridOriginalContent
import com.reianix.reianix_local.ui.theme.ReiAnixStandardPosterContent
import com.reianix.reianix_local.ui.theme.ReiAnixStandardPosterControls

import com.reianix.reianix_local.ui.artwork.ObserveCoverViewport

import com.reianix.reianix_local.ui.shell.LocalFloatingNavClearance
import com.reianix.reianix_local.ui.formatDurationLabel

import com.reianix.reianix_local.ui.localizedUiLabel
import com.reianix.reianix_local.ui.localizedGenreLabel
import com.reianix.reianix_local.ui.localizedEpisodeCount

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource

import com.reianix.reianix_local.ui.motion.reiAnixScreenFade
import com.reianix.reianix_local.ui.theme.reiAnixContentBackground

import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.stopScroll
import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.ui.model.ReiAnixLibraryCardUiModel
import com.reianix.reianix_local.ui.model.toLibraryCard
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import kotlinx.coroutines.flow.collect
import kotlin.math.roundToInt
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.reianix.reianix_local.ui.ReiAnixAnimeCard
import com.reianix.reianix_local.ui.collections.ReiAnixCollectionsScreen
import com.reianix.reianix_local.ui.ReiAnixIconActionButton
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.ReiAnixBadge
import com.reianix.reianix_local.ui.ReiAnixBadgeTone
import com.reianix.reianix_local.ui.ReiAnixChip
import com.reianix.reianix_local.ui.ReiAnixCompactButton
import com.reianix.reianix_local.ui.ReiAnixEmptyLibraryState
import com.reianix.reianix_local.ui.ReiAnixRecoverableErrorState
import com.reianix.reianix_local.ui.ReiAnixSearchField
import com.reianix.reianix_local.ui.ReiAnixScannerInProgressState
import com.reianix.reianix_local.ui.ReiAnixSourceUnavailableState
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixArtworkUiModel
import com.reianix.reianix_local.ui.model.ReiAnixGenreUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus
import com.reianix.reianix_local.ui.model.ReiAnixLibraryUiState
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToDetails
import com.reianix.reianix_local.ui.navigation.navigateToTopLevel
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
import com.reianix.reianix_local.ui.theme.reiAnixScreenWidth
import com.reianix.reianix_local.ui.theme.LocalReiAnixPosterSize
import com.reianix.reianix_local.ui.theme.ReiAnixResponsiveRoot
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import com.reianix.reianix_local.viewmodel.ReiAnixMissingArtworkRetryUiState

@Composable
fun ReiAnixLibraryRoute(
    navController: NavHostController,
    viewModel: ReiAnixLibraryViewModel,
    cardSize: String = "medium",
    pageSize: Int = 0,
    defaultSortKey: String = "added_desc",
) {
    LaunchedEffect(pageSize) {
        viewModel.applyLibraryPageSize(pageSize)
    }
    LaunchedEffect(defaultSortKey) {
        viewModel.applyLibrarySortDefault(defaultSortKey)
    }

    val baseState by viewModel.libraryPresentationState.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val gridContent by viewModel.libraryGridContent.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val filters by viewModel.libraryFilters.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    LaunchedEffect(Unit) { viewModel.refreshPersonalLibraryFilters() }
    val genres by viewModel.libraryGenres.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val missingArtworkRetryState by viewModel.missingArtworkRetryState.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val state = baseState

    ReiAnixLibraryPresentationScreen(
        state = state,
        filters = filters,
        cards = gridContent.cards,
        genres = genres,
        cardSize = cardSize,
        isRefreshing = isRefreshing,
        missingArtworkRetryState = missingArtworkRetryState,
        onRetryMissingArtwork = viewModel::retryMissingArtwork,
        onQueryChange = viewModel::setLibrarySearchQuery,
        onGenreSelected = viewModel::setLibraryGenreFilter,
        onToggleFavorites = viewModel::toggleLibraryFavoritesFilter,
        onToggleWatching = viewModel::toggleLibraryWatchingFilter,
        onToggleCompleted = viewModel::toggleLibraryCompletedFilter,
        onSortSelected = viewModel::setLibrarySort,
        onApplyFilters = viewModel::applyLibraryFilters,
        onClearFilters = viewModel::clearLibraryFilters,
        onRefresh = viewModel::refresh,
        onSelectSource = viewModel::selectSafTree,
        onSearch = {
            navController.navigateToTopLevel(ReiAnixRoutes.SEARCH)
        },
        onOpenStorage = {
            navController.navigate(ReiAnixRoutes.STORAGE) { launchSingleTop = true }
        },
        onOpenDetails = { animeId ->
            navController.navigateToDetails(
                animeId = animeId.toString(),
                origin = ReiAnixRoutes.LIBRARY,
            )
        },
        onToggleFavorite = viewModel::toggleFavorite,
        onOpenCollections = { navController.navigate(ReiAnixRoutes.COLLECTIONS) { launchSingleTop = true } },
        hasMore = gridContent.hasMore,
        isLoadingMore = gridContent.isLoadingMore,
        isLoadingFirstPage = gridContent.isLoadingFirstPage,
        onLoadMore = viewModel::loadNextLibraryPage,
    )
}

@Composable
fun ReiAnixLibraryRoute(
    viewModel: ReiAnixLibraryViewModel,
    onOpenDetails: (Long) -> Unit,
) {
    var showCollections by rememberSaveable { mutableStateOf(false) }
    val baseState by viewModel.libraryPresentationState.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val gridContent by viewModel.libraryGridContent.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val filters by viewModel.libraryFilters.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    LaunchedEffect(Unit) { viewModel.refreshPersonalLibraryFilters() }
    val genres by viewModel.libraryGenres.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val missingArtworkRetryState by viewModel.missingArtworkRetryState.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val state = baseState

    if (showCollections) {
        val catalogState by viewModel.uiState.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
        ReiAnixCollectionsScreen(
            viewModel = viewModel,
            animes = catalogState.animes,
            onOpenAnime = onOpenDetails,
            onDismiss = { showCollections = false },
        )
        return
    }

    ReiAnixLibraryPresentationScreen(
        state = state,
        filters = filters,
        cards = gridContent.cards,
        genres = genres,
        isRefreshing = isRefreshing,
        missingArtworkRetryState = missingArtworkRetryState,
        onRetryMissingArtwork = viewModel::retryMissingArtwork,
        onQueryChange = viewModel::setLibrarySearchQuery,
        onGenreSelected = viewModel::setLibraryGenreFilter,
        onToggleFavorites = viewModel::toggleLibraryFavoritesFilter,
        onToggleWatching = viewModel::toggleLibraryWatchingFilter,
        onToggleCompleted = viewModel::toggleLibraryCompletedFilter,
        onSortSelected = viewModel::setLibrarySort,
        onApplyFilters = viewModel::applyLibraryFilters,
        onClearFilters = viewModel::clearLibraryFilters,
        onRefresh = viewModel::refresh,
        onSelectSource = viewModel::selectSafTree,
        onOpenDetails = onOpenDetails,
        onToggleFavorite = viewModel::toggleFavorite,
        onOpenCollections = { showCollections = true },
        hasMore = gridContent.hasMore,
        isLoadingMore = gridContent.isLoadingMore,
        isLoadingFirstPage = gridContent.isLoadingFirstPage,
        onLoadMore = viewModel::loadNextLibraryPage,
    )
}

/**
 * Compatibility overload for existing callers/tests that still provide the
 * canonical full library state. Production navigation uses the compact
 * presentation projection above so progress-only catalog changes do not force
 * unrelated source-state UI to observe the full snapshot.
 */
@Composable
fun ReiAnixLibraryScreen(
    state: ReiAnixLibraryUiState,
    filters: ReiAnixLibraryFilters,
    cardSize: String = "medium",
    visibleAnimes: List<ReiAnixAnimeUiModel>,
    genres: List<ReiAnixGenreUiModel>,
    isRefreshing: Boolean = false,
    missingArtworkRetryState: ReiAnixMissingArtworkRetryUiState = ReiAnixMissingArtworkRetryUiState(),
    onRetryMissingArtwork: () -> Unit = {},
    onQueryChange: (String) -> Unit,
    onGenreSelected: (String?) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleWatching: () -> Unit,
    onToggleCompleted: () -> Unit,
    onSortSelected: (String) -> Unit = {},
    onApplyFilters: ((ReiAnixLibraryFilters) -> Unit)? = null,
    onClearFilters: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit = {},
    onSearch: (() -> Unit)? = null,
    onOpenStorage: (() -> Unit)? = null,
    onOpenCollections: (() -> Unit)? = null,
    hasMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    onSelectSource: () -> Unit = onRefresh,
) {
    val presentation = com.reianix.reianix_local.ui.model.ReiAnixLibraryPresentationUiState(
        status = state.status,
        sourceAvailable = state.sourceAvailable,
        sourceState = state.sourceState,
        scanInProgress = state.scanInProgress,
        scanState = state.scanState,
        error = state.error,
        animeCount = state.animes.size,
        availableEpisodeCount = state.animes.sumOf { it.availableContentCount },
        favoriteCount = state.animes.count { it.favorite },
    )
    ReiAnixLibraryPresentationScreen(
        state = presentation,
        filters = filters,
        cardSize = cardSize,
        cards = remember(visibleAnimes) { visibleAnimes.map { it.toLibraryCard() } },
        genres = genres,
        isRefreshing = isRefreshing,
        missingArtworkRetryState = missingArtworkRetryState,
        onRetryMissingArtwork = onRetryMissingArtwork,
        onQueryChange = onQueryChange,
        onGenreSelected = onGenreSelected,
        onToggleFavorites = onToggleFavorites,
        onToggleWatching = onToggleWatching,
        onToggleCompleted = onToggleCompleted,
        onSortSelected = onSortSelected,
        onApplyFilters = onApplyFilters,
        onClearFilters = onClearFilters,
        onRefresh = onRefresh,
        onSelectSource = onSelectSource,
        onOpenDetails = onOpenDetails,
        onToggleFavorite = onToggleFavorite,
        onSearch = onSearch,
        onOpenStorage = onOpenStorage,
        onOpenCollections = onOpenCollections,
        hasMore = hasMore,
        isLoadingMore = isLoadingMore,
        onLoadMore = onLoadMore,
    )
}

@Composable
private fun ReiAnixLibraryPresentationScreen(
    state: com.reianix.reianix_local.ui.model.ReiAnixLibraryPresentationUiState,
    filters: ReiAnixLibraryFilters,
    cardSize: String = "medium",
    cards: List<ReiAnixLibraryCardUiModel>,
    genres: List<ReiAnixGenreUiModel>,
    isRefreshing: Boolean = false,
    missingArtworkRetryState: ReiAnixMissingArtworkRetryUiState = ReiAnixMissingArtworkRetryUiState(),
    onRetryMissingArtwork: () -> Unit = {},
    onQueryChange: (String) -> Unit,
    onGenreSelected: (String?) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleWatching: () -> Unit,
    onToggleCompleted: () -> Unit,
    onSortSelected: (String) -> Unit = {},
    onApplyFilters: ((ReiAnixLibraryFilters) -> Unit)? = null,
    onClearFilters: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit = {},
    onSearch: (() -> Unit)? = null,
    onOpenStorage: (() -> Unit)? = null,
    onOpenCollections: (() -> Unit)? = null,
    hasMore: Boolean = false,
    isLoadingMore: Boolean = false,
    isLoadingFirstPage: Boolean = false,
    onLoadMore: () -> Unit = {},
    onSelectSource: () -> Unit = onRefresh,
) {
    ReiAnixResponsiveRoot {
    var showFilters by rememberSaveable { mutableStateOf(false) }
    if (showFilters) {
        LibraryFiltersDialog(
            filters = filters,
            genres = genres,
            onDismiss = { showFilters = false },
            onSelection = { draft ->
                if (onApplyFilters != null) onApplyFilters(draft) else {
                    onSortSelected(draft.sort)
                    onGenreSelected(draft.selectedGenreKey)
                }
            },
            onRefresh = { showFilters = false; onRefresh() },
            isRefreshing = isRefreshing,
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(reiAnixScreenBackground()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val header: @Composable () -> Unit = {
            Box(
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
            ) {
                LibraryHeader(
                    sourceAvailable = state.sourceAvailable,
                    onSearch = onSearch,
                    onRefresh = onRefresh,
                    isRefreshing = isRefreshing,
                    onOpenCollections = onOpenCollections,
                    missingArtworkRetryState = missingArtworkRetryState,
                    onRetryMissingArtwork = onRetryMissingArtwork,
                    onFilters = { showFilters = true },
                )
            }
        }

        val hasReadyContent = state.animeCount > 0 ||
            (!state.scanInProgress && state.status == ReiAnixLibraryLoadStatus.READY)
        if (!hasReadyContent) header()

        val renderReadyContent: @Composable () -> Unit = {
            ReiAnixStandardPosterContent {
                LibraryReadyContent(
                    state = state,
                    header = header,
                    filters = filters,
                    cards = cards,
                    genres = genres,
                    isRefreshing = isRefreshing,
                    missingArtworkRetryState = missingArtworkRetryState,
                    onRetryMissingArtwork = onRetryMissingArtwork,
                    onOpenStorage = onOpenStorage,
                    onQueryChange = onQueryChange,
                    onGenreSelected = onGenreSelected,
                    onToggleFavorites = onToggleFavorites,
                    onToggleWatching = onToggleWatching,
                    onToggleCompleted = onToggleCompleted,
                    onApplyFilters = onApplyFilters,
                    onSortSelected = onSortSelected,
                    onClearFilters = onClearFilters,
                    onOpenDetails = onOpenDetails,
                    onToggleFavorite = onToggleFavorite,
                    onRefresh = onRefresh,
                    hasMore = hasMore,
                    isLoadingMore = isLoadingMore,
                    isLoadingFirstPage = isLoadingFirstPage,
                    onLoadMore = onLoadMore,
                    errorMessage = state.error,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        val waitingForInitialCatalog = state.animeCount == 0 &&
            (state.scanInProgress || state.status == ReiAnixLibraryLoadStatus.LOADING)
        var showInitialIndicator by remember(waitingForInitialCatalog) { mutableStateOf(false) }
        LaunchedEffect(waitingForInitialCatalog) {
            if (waitingForInitialCatalog) {
                delay(200)
                showInitialIndicator = true
            }
        }

        // A non-empty canonical snapshot is usable even while the source is
        // being checked or the scanner is reconciling it. Never replace that
        // catalog with a full-screen loading state.
        if (state.animeCount > 0) {
            renderReadyContent()
        } else if (waitingForInitialCatalog && !showInitialIndicator) {
            Box(Modifier.weight(1f))
        } else if (state.scanInProgress) {
            // An initial scan is not an empty library. Keep the state compact
            // and never claim the catalog is empty until reconciliation settles.
            ReiAnixHybridSystemContent {
                ReiAnixScannerInProgressState(
                    scanState = state.scanState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        } else {
            when (state.status) {
                ReiAnixLibraryLoadStatus.LOADING -> LibraryLoadingGrid(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )

                ReiAnixLibraryLoadStatus.ERROR -> ReiAnixRecoverableErrorState(
                    title = stringResource(R.string.ui_library_error),
                    message = state.error ?: stringResource(R.string.ui_load_library),
                    onRetry = onRefresh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )

                ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE -> ReiAnixSourceUnavailableState(
                    title = stringResource(R.string.ui_local_unavailable),
                    message = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                        stringResource(R.string.flow_library_open_folder)
                    } else {
                        stringResource(R.string.ui_source_unavailable)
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )

                ReiAnixLibraryLoadStatus.EMPTY -> ReiAnixEmptyLibraryState(
                    transparentOnWallpaper = true,
                    title = stringResource(R.string.ui_library_empty),
                    message = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                        stringResource(R.string.flow_library_media_folder)
                    } else {
                        stringResource(R.string.flow_library_add_folder)
                    },
                    actionLabel = when {
                        state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true) -> stringResource(R.string.flow_select_folder)
                        onOpenStorage != null -> stringResource(R.string.extra_storage_add)
                        else -> stringResource(R.string.extra_refresh_library)
                    },
                    onAction = when {
                        state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true) -> onSelectSource
                        else -> onOpenStorage ?: onRefresh
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )

                ReiAnixLibraryLoadStatus.READY -> renderReadyContent()
            }
        }
    }

    }
}

@Composable
private fun LibraryHeader(
    sourceAvailable: Boolean,
    onSearch: (() -> Unit)?,
    onRefresh: () -> Unit,
    isRefreshing: Boolean,
    onOpenCollections: (() -> Unit)? = null,
    missingArtworkRetryState: ReiAnixMissingArtworkRetryUiState,
    onRetryMissingArtwork: () -> Unit,
    onFilters: () -> Unit,
) {
    ReiAnixHybridSystemContent {
    ReiAnixTopBar(
        title = stringResource(R.string.nav_library),
        actions = {
            val actionIconColor = MaterialTheme.colorScheme.onSurface
            val actionSurfaceColor = MaterialTheme.colorScheme.surface
            val missingCoversDescription = stringResource(R.string.ui_missing_covers)
            val libraryFiltersDescription = stringResource(R.string.ui_library_filters)
            IconButton(
                onClick = onRetryMissingArtwork,
                enabled = !missingArtworkRetryState.isRunning,
                modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget).semantics {
                    contentDescription = missingCoversDescription
                },
            ) {
                if (missingArtworkRetryState.isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Canvas(Modifier.size(ReiAnixTokens.Dimensions.iconMedium)) {
                        val u = size.width / 32f
                        val stroke = 2f * u
                        val white = actionIconColor
                        drawRoundRect(white, Offset(3*u,4*u), Size(24*u,22*u),
                            cornerRadius = CornerRadius(2*u), style = Stroke(stroke))
                        drawLine(white, Offset(3*u,21*u), Offset(11*u,13*u), stroke, StrokeCap.Round)
                        drawLine(white, Offset(11*u,13*u), Offset(17*u,19*u), stroke, StrokeCap.Round)
                        drawCircle(white, 2*u, Offset(20*u,10*u), style = Stroke(stroke))
                        drawRoundRect(actionSurfaceColor, Offset(16*u,16*u), Size(16*u,16*u), CornerRadius(2*u))
                        drawLine(white, Offset(24*u,18*u), Offset(24*u,29*u), stroke, StrokeCap.Round)
                        drawLine(white, Offset(19*u,24*u), Offset(24*u,29*u), stroke, StrokeCap.Round)
                        drawLine(white, Offset(29*u,24*u), Offset(24*u,29*u), stroke, StrokeCap.Round)
                    }
                }
            }
            if (onOpenCollections != null) {
                LibraryWhiteIconButton(Icons.Outlined.Folder, stringResource(R.string.common_collections), onOpenCollections)
            }
            if (onSearch != null) {
                LibraryWhiteIconButton(Icons.Filled.Search, stringResource(R.string.flow_search_local_label), onSearch)
            }
            IconButton(
                onClick = onFilters,
                modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget).semantics {
                    contentDescription = libraryFiltersDescription
                },
            ) {
                Canvas(Modifier.size(ReiAnixTokens.Dimensions.iconMedium)) {
                    val u = size.width / 48f
                    val stroke = 3.5f * u
                    drawLine(actionIconColor, Offset(8*u,12*u), Offset(40*u,12*u), stroke, StrokeCap.Round)
                    drawLine(actionIconColor, Offset(14*u,24*u), Offset(34*u,24*u), stroke, StrokeCap.Round)
                    drawLine(actionIconColor, Offset(21*u,36*u), Offset(27*u,36*u), stroke, StrokeCap.Round)
                }
            }
        },
    )
    Spacer(modifier = Modifier.height(ReiAnixTokens.Spacing.sm))
    }
}

@Composable
private fun LibraryWhiteIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick,
        modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget).semantics {
            contentDescription = description
        },
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium))
    }
}

/**
 * Single modal sheet with four tabs; selections apply immediately.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryFiltersDialog(
    filters: ReiAnixLibraryFilters,
    genres: List<ReiAnixGenreUiModel>,
    onDismiss: () -> Unit,
    onSelection: (ReiAnixLibraryFilters) -> Unit,
    onRefresh: () -> Unit,
    isRefreshing: Boolean,
) {
    ReiAnixHybridOriginalContent {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val tabs = listOf("Ordenar", "Gêneros", "Estado", "Etiqueta")
    var tab by rememberSaveable { mutableStateOf(0) }
    var sort by rememberSaveable { mutableStateOf(filters.sort) }
    var genre by rememberSaveable { mutableStateOf(filters.selectedGenreKey) }
    var state by rememberSaveable { mutableStateOf(filters.watchState) }
    var label by rememberSaveable { mutableStateOf(filters.labelFilter) }
    var closing by remember { mutableStateOf(false) }

    fun closeThen(action: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
                if (!sheetState.isVisible) action()
            } finally {
                closing = false
            }
        }
    }

    val optionsCache = remember(genres) { mutableMapOf<Int, List<Pair<String?, String>>>() }
    val options = remember(tab, optionsCache, genres) {
        optionsCache[tab] ?: libraryFilterTabOptions(tab, genres)
    }
    LaunchedEffect(tab, genres) {
        // Let the selected tab render first, then prepare only its next neighbor.
        withFrameNanos { }
        val neighbor = if (tab == tabs.lastIndex) tab - 1 else tab + 1
        val neighborOptions = optionsCache[neighbor] ?: libraryFilterTabOptions(neighbor, genres)
        optionsCache.clear()
        optionsCache[tab] = options
        optionsCache[neighbor] = neighborOptions
    }
    val selectedKey = when (tab) {
        0 -> sort
        1 -> genre
        2 -> state
        else -> label
    }
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // Leave the sheet's outer constraints at full window height so its
        // expanded anchor is measured from the actual bottom of the window.
        modifier = Modifier.testTag("library-filter-sheet"),
        sheetMaxWidth = Dp.Unspecified,
        sheetGesturesEnabled = false,
        dragHandle = null,
        shape = sheetShape,
        // Modal panels must be opaque; the wallpaper remains behind the scrim.
        containerColor = colors.background.copy(alpha = 1f),
        contentColor = colors.onBackground,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Size the content, not the anchor's parent constraints.
                .fillMaxHeight(0.48f)
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.ui_library_filters),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                val refreshDescription = stringResource(R.string.extra_refresh_library)
                IconButton(
                    enabled = !isRefreshing && !closing,
                    onClick = { closeThen(onRefresh) },
                    modifier = Modifier.semantics { contentDescription = refreshDescription },
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                }
            }

            Row(Modifier.fillMaxWidth().selectableGroup()) {
                tabs.forEachIndexed { index, title ->
                    val active = index == tab
                    val tabLabel = localizedUiLabel(title)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .selectable(
                                selected = active,
                                enabled = !closing,
                                role = Role.Tab,
                                onClick = { tab = index },
                            )
                            .semantics { contentDescription = tabLabel },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier.heightIn(min = 44.dp).fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                tabLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) accent else colors.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        Box(
                            Modifier.fillMaxWidth().height(3.dp)
                                .background(if (active) accent else colors.outlineVariant, RoundedCornerShape(2.dp)),
                        )
                    }
                }
            }

            // One bounded scrolling surface; heading and tabs remain fixed.
            val optionsFade = Modifier.reiAnixScreenFade(tab)
            key(tab) {
                LazyColumn(
                    modifier = optionsFade.fillMaxWidth().weight(1f).selectableGroup()
                        .testTag("library-filter-options"),
                    // Disable the Android stretch/bounce at either scroll boundary
                    // for this list only. The library grid keeps its own behavior.
                    overscrollEffect = null,
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(options, key = { it.first ?: "__all_genres__" }) { (value, title) ->
                        val selected = value == selectedKey
                        val optionLabel = if (tab == 1 && value != null) localizedGenreLabel(title) else localizedUiLabel(title)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    enabled = !closing,
                                    role = Role.RadioButton,
                                    onClick = {
                                        if (!selected) {
                                            when (tab) {
                                                0 -> sort = value ?: ReiAnixLibrarySort.DEFAULT.label
                                                1 -> genre = value
                                                2 -> state = value ?: "ALL"
                                                else -> label = value ?: "ALL"
                                            }
                                            // Apply each selection immediately, preserving other
                                            // tabs and the existing search filters.
                                            onSelection(filters.copy(
                                                sort = sort,
                                                selectedGenreKey = genre,
                                                watchState = state,
                                                labelFilter = label,
                                            ))
                                        }
                                    },
                                )
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 0.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            // The empty leading slot keeps every label aligned; only the
                            // selected option draws the lightweight checkmark.
                            Box(
                                modifier = Modifier.size(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = colors.onBackground,
                                        modifier = Modifier.size(22.dp).testTag("library-filter-check"),
                                    )
                                }
                            }
                            Text(optionLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) colors.onBackground else colors.onBackground.copy(alpha = 0.65f),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ColumnScope.LibraryReadyContent(
    state: com.reianix.reianix_local.ui.model.ReiAnixLibraryPresentationUiState,
    cardSize: String = "medium",
    filters: ReiAnixLibraryFilters,
    cards: List<ReiAnixLibraryCardUiModel>,
    genres: List<ReiAnixGenreUiModel>,
    isRefreshing: Boolean,
    missingArtworkRetryState: ReiAnixMissingArtworkRetryUiState,
    onOpenStorage: (() -> Unit)?,
    onRetryMissingArtwork: () -> Unit,
    onQueryChange: (String) -> Unit,
    onGenreSelected: (String?) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleWatching: () -> Unit,
    onToggleCompleted: () -> Unit,
    onApplyFilters: ((ReiAnixLibraryFilters) -> Unit)?,
    onSortSelected: (String) -> Unit,
    onClearFilters: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onRefresh: () -> Unit,
    hasMore: Boolean = false,
    isLoadingMore: Boolean = false,
    isLoadingFirstPage: Boolean = false,
    onLoadMore: () -> Unit = {},
    errorMessage: String? = null,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    val refreshState = rememberPullToRefreshState()
    // Fast filter queries should never flash a loading spinner. This delays
    // only its presentation, not the query or the publication of results.
    var showFirstPageIndicator by remember(isLoadingFirstPage, filters) { mutableStateOf(false) }
    LaunchedEffect(isLoadingFirstPage, filters) {
        if (isLoadingFirstPage) {
            delay(1_000)
            showFirstPageIndicator = true
        }
    }
    val availableEpisodeCount = state.availableEpisodeCount
    val responsive = LocalReiAnixResponsiveMetrics.current
    val posterSize = LocalReiAnixPosterSize.current
    val posterGridMinimum = responsive.posterCardWidth(posterSize)
    val posterRequestDimensionPx = with(LocalDensity.current) {
        (posterGridMinimum / ReiAnixTokens.Dimensions.posterAspectRatio).roundToPx().coerceAtLeast(1)
    }
    val posterGridPadding = responsive.posterRailPadding(posterSize)
    val posterGridSpacing = responsive.posterGridSpacing(posterSize) + 1.dp
    val gridState = rememberSaveable(
        saver = LazyGridState.Saver,
    ) {
        LazyGridState()
    }

    // Scroll observation should not restart its coroutine whenever the page
    // count or background scan state changes. Read the latest callback/flags
    // from snapshot state, while preserving the exact prefetch threshold.
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val currentCanLoadMore by rememberUpdatedState(hasMore && !isLoadingMore)
    val active = LocalReiAnixDestinationActive.current
    ObserveCoverViewport(gridState, active,
        scrolling = { gridState.isScrollInProgress },
        keys = { gridState.layoutInfo.visibleItemsInfo.map { it.key } })
    LaunchedEffect(gridState, active) {
        if (!active) {
            gridState.stopScroll()
            return@LaunchedEffect
        }
        snapshotFlow {
            if (!currentCanLoadMore) return@snapshotFlow false
            val layout = gridState.layoutInfo
            val lastVisibleIndex = layout.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
            layout.totalItemsCount > 0 && lastVisibleIndex >= layout.totalItemsCount - 6
        }.collect { nearEnd ->
            if (nearEnd) currentOnLoadMore()
        }
    }

    PullToRefreshBox(
        modifier = modifier
            .reiAnixScreenWidth(LocalReiAnixResponsiveMetrics.current)
            .fillMaxWidth(),
        state = refreshState,
        isRefreshing = isRefreshing,
        onRefresh = {
            if (!isRefreshing) onRefresh()
        },
        indicator = {
            ReiAnixHybridSystemContent {
                PullToRefreshDefaults.Indicator(
                    modifier = Modifier.align(Alignment.TopCenter),
                    state = refreshState,
                    isRefreshing = isRefreshing,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
    ) {
        LibraryPosterGrid(
            state = gridState,
            minimumCellWidth = posterGridMinimum,
            horizontalPadding = posterGridPadding,
            spacing = posterGridSpacing,
        ) { exactPosterSlotPx ->
            // The title and search belong to the same scroll surface.
            item(
                key = "library-header",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "library-header",
            ) {
                header()
            }

            if (!errorMessage.isNullOrBlank()) {
                item(
                    key = "library-error-banner",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "library-error-banner",
                ) {
                    ReiAnixStandardPosterControls {
                        ReiAnixRecoverableErrorState(
                            title = stringResource(R.string.ui_refresh_unavailable),
                            message = errorMessage,
                            onRetry = onRefresh,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item(
                key = "library-search",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "library-search",
            ) {
                ReiAnixHybridSystemContent {
                ReiAnixSearchField(
                    value = filters.query,
                    onValueChange = onQueryChange,
                    accessibilityLabel = stringResource(R.string.flow_search_local_label),
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.ui_title_genre)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (filters.query.isNotBlank()) {
                            val clearSearch = stringResource(R.string.ui_clear_search)
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.semantics {
                                    contentDescription = clearSearch
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = null,
                                )
                            }
                        }
                    },
                )
                }
            }

            item(
                key = "library-quick-filters",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "library-quick-filters",
            ) {
                ReiAnixHybridSystemContent {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ReiAnixChip(
                            text = stringResource(R.string.ui_favorites),
                            selected = filters.favoritesOnly,
                            onClick = onToggleFavorites,
                        )
                        ReiAnixChip(
                            text = stringResource(R.string.ui_watching),
                            selected = filters.watchingOnly,
                            onClick = onToggleWatching,
                        )
                        ReiAnixChip(
                            text = stringResource(R.string.library_filter_unwatched),
                            selected = filters.unwatchedOnly,
                            enabled = onApplyFilters != null,
                            onClick = {
                                val enabled = !filters.unwatchedOnly
                                onApplyFilters?.invoke(filters.copy(
                                    unwatchedOnly = enabled,
                                    watchingOnly = if (enabled) false else filters.watchingOnly,
                                    completedOnly = if (enabled) false else filters.completedOnly,
                                ))
                            },
                        )
                        ReiAnixChip(
                            text = stringResource(R.string.library_filter_pinned),
                            selected = filters.pinnedOnly,
                            enabled = onApplyFilters != null,
                            onClick = { onApplyFilters?.invoke(filters.copy(pinnedOnly = !filters.pinnedOnly)) },
                        )
                    }
                }
            }

            if (!missingArtworkRetryState.message.isNullOrBlank()) {
                item(
                    key = "library-missing-artwork-retry-status",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "library-missing-artwork-retry-status",
                ) {
                    ReiAnixHybridSystemContent {
                    Text(
                        text = missingArtworkRetryState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (missingArtworkRetryState.isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ReiAnixTokens.Spacing.xs),
                    )
                    }
                }
            }

            if (filters.hasAnyFilter && !isLoadingFirstPage) {
                item(
                    key = "library-filter-summary",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "library-filter-summary",
                ) {
                    ReiAnixHybridSystemContent {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = libraryResultLabel(cards.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(ReiAnixTokens.Spacing.xs))
                        val clearFilters = stringResource(R.string.ui_clear_filters)
                        ReiAnixChip(
                            text = stringResource(R.string.ui_clear),
                            onClick = onClearFilters,
                            modifier = Modifier.semantics {
                                contentDescription = clearFilters
                            },
                        )
                    }
                    }
                }
            }

            // An automatic startup reconciliation is silent when cached covers are visible.
            // Show the scanner row only for a refresh explicitly requested by the user.
            if (state.scanInProgress && isRefreshing) {
                item(
                    key = "library-scanner",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "library-scanner",
                ) {
                    ReiAnixHybridSystemContent {
                        ReiAnixScannerInProgressState(
                            scanState = state.scanState,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (isLoadingFirstPage) {
                if (showFirstPageIndicator) {
                    item(
                        key = "library-loading-results",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "library-loading-results",
                    ) {
                        ReiAnixHybridSystemContent {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(ReiAnixTokens.Spacing.md),
                                contentAlignment = Alignment.Center,
                            ) {
                                com.reianix.reianix_local.ui.ReiAnixLoadingIndicator()
                            }
                        }
                    }
                }
            } else if (cards.isEmpty()) {
                item(
                    key = "library-empty-results",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "library-empty-results",
                ) {
                    ReiAnixHybridSystemContent {
                        ReiAnixEmptyLibraryState(
                            title = if (filters.hasAnyFilter) {
                                stringResource(R.string.flow_library_no_results)
                            } else {
                                stringResource(R.string.flow_library_no_visible)
                            },
                            message = if (filters.hasAnyFilter) {
                                stringResource(R.string.flow_library_filters_none)
                            } else {
                                stringResource(R.string.flow_library_no_visible_desc)
                            },
                            actionLabel = if (filters.hasAnyFilter) stringResource(R.string.ui_clear_filters) else null,
                            onAction = if (filters.hasAnyFilter) onClearFilters else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = ReiAnixTokens.Spacing.lg),
                        )
                    }
                }
            } else {
                items(
                    items = cards,
                    key = { it.stableKey },
                    contentType = { "library-anime-card" },
                ) { card ->
                    val animeId = card.id
                    Box(
                        modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null).fillMaxWidth(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        LibraryAnimeCard(
                            card = card,
                            onClick = remember(onOpenDetails, animeId) { { onOpenDetails(animeId) } },
                            onToggleFavorite = remember(onToggleFavorite, animeId) { { onToggleFavorite(animeId) } },
                            maxDimensionPx = posterRequestDimensionPx,
                            exactPosterSlotPx = exactPosterSlotPx,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = ReiAnixTokens.Dimensions.gridMaxItemWidth)
                                .then(if (BuildConfig.BUILD_TYPE == "benchmark") {
                                    Modifier.testTag("reianix-benchmark-library-card")
                                } else Modifier),
                        )
                    }
                }
                if (isLoadingMore && cards.isNotEmpty()) {
                    item(
                        key = "library-loading-more",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "library-loading-more",
                    ) {
                        ReiAnixStandardPosterControls {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = ReiAnixTokens.Spacing.lg),
                                contentAlignment = Alignment.Center,
                            ) {
                                com.reianix.reianix_local.ui.ReiAnixLoadingIndicator()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPosterGrid(
    state: LazyGridState,
    minimumCellWidth: Dp,
    horizontalPadding: Dp,
    spacing: Dp,
    content: LazyGridScope.(IntSize?) -> Unit,
) {
    val density = LocalDensity.current
    val columns = remember(minimumCellWidth) { GridCells.Adaptive(minSize = minimumCellWidth) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.takeIf { constraints.hasBoundedWidth }
        val exactPosterSlotPx = remember(widthPx, density, columns, horizontalPadding, spacing) {
            widthPx?.let { width ->
                with(density) {
                    // The grid rounds each side separately before computing its slots.
                    val available = width - 2 * horizontalPadding.roundToPx()
                    if (available <= 0) return@with null
                    val widths = with(columns) { calculateCrossAxisCellSizes(available, spacing.roundToPx()) }
                    val slotWidth = widths.firstOrNull() ?: return@with null
                    // Artwork fills the column and uses a width-first aspect ratio.
                    // Uneven columns or slots beyond the card max keep actual measurement.
                    if (slotWidth !in 1..ReiAnixTokens.Dimensions.gridMaxItemWidth.roundToPx() ||
                        widths.any { it != slotWidth }
                    ) return@with null
                    val slotHeight = (slotWidth / ReiAnixTokens.Dimensions.posterAspectRatio).roundToInt()
                    // Preserve the old constraints -> dp -> px round-trip exactly.
                    IntSize(slotWidth.toDp().toPx().roundToInt(), slotHeight.toDp().toPx().roundToInt())
                }
            }
        }
        LazyVerticalGrid(
            columns = columns,
            state = state,
            modifier = Modifier.fillMaxSize().testTag("reianix-benchmark-library-grid"),
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = ReiAnixTokens.Spacing.xs,
                bottom = ReiAnixTokens.Spacing.xxl + LocalFloatingNavClearance.current,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            content(this, exactPosterSlotPx)
        }
    }
}

@Composable
private fun libraryGridMinWidth(preference: String): androidx.compose.ui.unit.Dp =
    LocalReiAnixResponsiveMetrics.current.libraryGridMinWidth(preference)

@Composable
private fun LibrarySourceSummaryCard(
    animeCount: Int,
    episodeCount: Int,
    sourceAvailable: Boolean,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ReiAnixTokens.Shapes.large,
        color = reiAnixContentBackground(MaterialTheme.colorScheme.surfaceContainer),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(ReiAnixTokens.Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
        ) {
            Surface(
                shape = ReiAnixTokens.Shapes.card,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    imageVector = Icons.Filled.List,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .size(ReiAnixTokens.Dimensions.touchTarget)
                        .padding(ReiAnixTokens.Spacing.sm),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
            ) {
                Text(
                    text = stringResource(R.string.ui_covers_synced),
                    style = ReiAnixTokens.TypographyTokens.sectionTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Text(
                    text = librarySourceCountLabel(animeCount, episodeCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                ReiAnixBadge(
                    text = stringResource(if (sourceAvailable) R.string.native_offline else R.string.flow_source_unavailable),
                    tone = if (sourceAvailable) ReiAnixBadgeTone.Success else ReiAnixBadgeTone.Warning,
                )
            }

            Icon(
                imageVector = Icons.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium),
            )
        }
    }
}

@Composable
private fun librarySourceCountLabel(animeCount: Int, episodeCount: Int): String =
    androidx.compose.ui.res.pluralStringResource(R.plurals.common_anime_count, animeCount, animeCount) + " • " + localizedEpisodeCount(episodeCount)

@Composable
private fun LibraryLoadingGrid(
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(
            minSize = LocalReiAnixResponsiveMetrics.current.libraryGridMinWidth("medium"),
        ),
        modifier = modifier
            .reiAnixScreenWidth(LocalReiAnixResponsiveMetrics.current)
            .fillMaxWidth(),
        userScrollEnabled = false,
        contentPadding = PaddingValues(
            start = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            end = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            top = ReiAnixTokens.Spacing.sm,
            bottom = ReiAnixTokens.Spacing.xxl,
        ),
        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
    ) {
        items(
            count = 6,
            key = { index -> "library-skeleton-" + index },
            contentType = { "library-skeleton" },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ReiAnixTokens.Dimensions.posterAspectRatio)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = ReiAnixTokens.Shapes.artwork,
                        ),
                )
                Box(
                    modifier = Modifier
                        .padding(top = ReiAnixTokens.Spacing.sm)
                        .fillMaxWidth(0.78f)
                        .height(ReiAnixTokens.Spacing.md)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = ReiAnixTokens.Shapes.small,
                        ),
                )
                Box(
                    modifier = Modifier
                        .padding(top = ReiAnixTokens.Spacing.xs)
                        .fillMaxWidth(0.48f)
                        .height(ReiAnixTokens.Spacing.sm)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = ReiAnixTokens.Shapes.small,
                        ),
                )
            }
        }
    }
}

private fun libraryFilterTabOptions(
    tab: Int,
    genres: List<ReiAnixGenreUiModel>,
): List<Pair<String?, String>> = when (tab) {
    0 -> ReiAnixLibrarySort.OPTIONS.map { it.label to it.label }
    1 -> listOf(null to "Todos") + genres.map { it.stableKey to it.name }
    2 -> ReiAnixLibraryFilters.WATCH_STATES
    else -> ReiAnixLibraryFilters.LABEL_FILTERS
}

@Composable
private fun LibraryAnimeCard(
    card: ReiAnixLibraryCardUiModel,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    maxDimensionPx: Int,
    exactPosterSlotPx: IntSize?,
    modifier: Modifier = Modifier,
) {
    val count = card.availableContentCount
    val countLabel = if (count <= 0) null else if (card.isVideo) {
        card.localVideoDurationSeconds?.let(::formatDurationLabel)
            ?: androidx.compose.ui.res.pluralStringResource(R.plurals.local_video_count, count, count)
    } else localizedEpisodeCount(count)
    val metadata = remember(card.yearLabel, countLabel) { listOfNotNull(card.yearLabel, countLabel) }
    ReiAnixAnimeCard(
        title = card.title,
        artworkPath = card.artwork?.localPath,
        artworkExternalUrl = card.artwork?.externalUrl,
        artworkIdentity = card.stableKey,
        artworkSourceRevisions = card.artwork?.sourceRevisions.orEmpty(),
        metadata = metadata,
        progress = card.progress,
        favorite = card.favorite,
        watching = card.watching,
        watched = card.watched,
        completed = card.completed,
        modifier = modifier,
        onClick = onClick,
        bottomBadgeText = if (card.isVideo) stringResource(R.string.local_video_badge) else card.badge?.let { stringResource(it) },
        onFavoriteClick = onToggleFavorite,
        previewAnimeId = card.id,
        previewFavoriteAction = onToggleFavorite,
        maxDimensionPx = maxDimensionPx,
        exactPosterSlotPx = exactPosterSlotPx,
    )
}

@Composable
private fun libraryResultLabel(count: Int): String =
    androidx.compose.ui.res.pluralStringResource(R.plurals.common_result_count, count, count)
