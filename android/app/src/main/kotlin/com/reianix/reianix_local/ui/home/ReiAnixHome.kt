package com.reianix.reianix_local.ui.home

import com.reianix.reianix_local.ui.shell.LocalFloatingNavClearance
import com.reianix.reianix_local.ui.localizedUiLabel
import com.reianix.reianix_local.ui.localizedGenreLabel
import com.reianix.reianix_local.ui.localizedEpisodeCount

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.reianix.reianix_local.data.organize.ReiAnixGenreNames
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.graphics.vector.ImageVector

import com.reianix.reianix_local.ui.theme.LocalReiAnixWallpaperVisible

import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.pager.rememberPagerState
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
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
import kotlinx.coroutines.flow.conflate
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import com.reianix.reianix_local.ui.theme.reiAnixDarkPaletteScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.collect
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
import com.reianix.reianix_local.ui.ReiAnixProgressIndicator
import com.reianix.reianix_local.ui.ReiAnixRecoverableErrorState
import com.reianix.reianix_local.ui.ReiAnixSectionTitle
import com.reianix.reianix_local.ui.ReiAnixSecondaryButton
import com.reianix.reianix_local.ui.ReiAnixSourceUnavailableState
import com.reianix.reianix_local.ui.artwork.ReiAnixBackdrop
import com.reianix.reianix_local.ui.artwork.ReiAnixEpisodeThumbnail
import com.reianix.reianix_local.ui.artwork.ReiAnixPoster
import com.reianix.reianix_local.ui.library.rememberReiAnixLibraryViewModel
import com.reianix.reianix_local.ui.scroll.ReiAnixScrollAwareHeader
import com.reianix.reianix_local.ui.scroll.ReiAnixScrollAwareHeaderState
import com.reianix.reianix_local.ui.scroll.rememberReiAnixScrollAwareHeaderState
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixContinueWatchingUiModel
import com.reianix.reianix_local.ui.model.ReiAnixHomeAnimeUiModel
import com.reianix.reianix_local.ui.model.presentationStateLabelRes
import com.reianix.reianix_local.ui.model.ReiAnixHomeLibraryUiState
import com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus
import com.reianix.reianix_local.ui.model.ReiAnixLibraryUiState
import com.reianix.reianix_local.ui.model.ReiAnixMediaKind
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToDetails
import com.reianix.reianix_local.ui.navigation.navigateToMyList
import com.reianix.reianix_local.ui.player.rememberEpisodeLauncher
import com.reianix.reianix_local.ui.navigation.navigateToTopLevel
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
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
    val state by viewModel.homeState.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val personalListMutationError by viewModel.personalListMutationError.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val visibleContinueWatching = if (continueWatchingEnabled) {
        continueWatching
    } else {
        emptyList()
    }

    ReiAnixHomeObservedScreen(
        state = state,
        continueWatching = visibleContinueWatching,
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


@Composable
private fun ReiAnixHomeObservedScreen(
    state: ReiAnixHomeLibraryUiState,
    continueWatching: List<ReiAnixContinueWatchingUiModel>,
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
            .background(reiAnixScreenBackground()),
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
    continueWatching: List<ReiAnixContinueWatchingUiModel>,
    continueWatchingLimit: Int = Int.MAX_VALUE,
    cardSize: String = "medium",
    showThumbnails: Boolean = true,
    onOpenDetails: (Long) -> Unit,
    onWatch: (Long, Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenMyList: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    val inListLabel = stringResource(R.string.flow_in_my_list)
    val addListLabel = stringResource(R.string.flow_add_my_list)
    HomeReadyContent(
        animes = state.animes,
        scrollHeaderState = scrollHeaderState,
        heroHeader = heroHeader,
        continueWatching = continueWatching,
        continueWatchingLimit = continueWatchingLimit,
        cardSize = cardSize,
                    showThumbnails = showThumbnails,
                    onOpenDetails = onOpenDetails,
        onWatch = onWatch,
        onHeroSecondaryAction = { featured -> onToggleFavorite(featured.id) },
        heroSecondaryLabel = { anime ->
            if (anime.favorite) inListLabel else addListLabel
        },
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
            .background(reiAnixScreenBackground()),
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
    Row(
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .heightIn(min = 48.dp)
            .padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "ReiAnix",
            style = ReiAnixTokens.TypographyTokens.brandTitle.copy(fontSize = 22.sp, lineHeight = 26.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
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
    val homeState = remember(state) {
        ReiAnixHomeLibraryUiState.from(state)
    }

    val detailsLabel = stringResource(R.string.ui_details)
    HomeReadyContent(
        animes = homeState.animes,
        heroHeader = heroHeader,
        continueWatching = state.continueWatching,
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
    animes: List<ReiAnixHomeAnimeUiModel>,
    continueWatching: List<ReiAnixContinueWatchingUiModel>,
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
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val screenActive = com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive.current
    LaunchedEffect(listState, scrollHeaderState, screenActive) {
        if (!screenActive) return@LaunchedEffect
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
    val shelves = rememberHomeShelves(animes, screenActive)
    val recentlyAdded = shelves.recentlyAdded
    val recentlyWatched = shelves.recentlyWatched
    val favorites = shelves.favorites
    val available = shelves.available
    val genreSections = shelves.genreSections
    val newEpisodes = shelves.newEpisodes
    val airing = shelves.airing
    val topRated = shelves.topRated
    val recommended = shelves.recommended
    val movies = shelves.movies
    val visibleContinue = remember(continueWatching, continueWatchingLimit) {
        continueWatching.take(continueWatchingLimit.coerceAtLeast(0))
    }
    var expandedSection by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = screenActive && expandedSection != null) { expandedSection = null }

    if (expandedSection != null) {
        val isContinue = expandedSection == "continue"
        ReiAnixTopBar(
            title = stringResource(if (isContinue) R.string.ui_continue_watching else R.string.ui_new_episodes),
            navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
            onNavigationClick = { expandedSection = null },
        )
        if (isContinue) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(responsive.homeContinueCardWidth),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = responsive.horizontalPadding, end = responsive.horizontalPadding, top = responsive.horizontalPadding, bottom = responsive.horizontalPadding + LocalFloatingNavClearance.current),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(continueWatching, key = { it.stableKey }) { episode ->
                    Box(Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null)) { HomeContinueCard(episode, showThumbnails, onWatch) }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(posterCardWidth),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = responsive.horizontalPadding, end = responsive.horizontalPadding, top = responsive.horizontalPadding, bottom = responsive.horizontalPadding + LocalFloatingNavClearance.current),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(newEpisodes, key = { it.stableKey }) { anime ->
                    HomeMediaCard(anime, posterCardWidth, Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null)) { onOpenDetails(anime.id) }
                }
            }
        }
        return
    }

    var pull by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var fingerDown by remember { mutableStateOf(false) }
    val animate = ReiAnixMotionPolicy.systemAnimationsEnabled()
    // A compact ReiAnix hero must not stretch by the same absolute distance
    // as a full-screen hero. Limit expansion to 16% of its normal body height.
    val maxPull = with(LocalDensity.current) {
        minOf(48.dp, responsive.homeHeroHeight() * .16f).toPx().coerceAtLeast(1f)
    }
    val stretch = androidx.compose.animation.core.animateFloatAsState(
        pull,
        animationSpec = if (!animate || fingerDown) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 320f),
        label = "banner stretch",
    )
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
        modifier = Modifier.nestedScroll(stretchConnection).pointerInput(Unit) {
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
            .widthIn(max = responsive.contentMaxWidth)
            .fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(bottom = ReiAnixTokens.Spacing.xxl + LocalFloatingNavClearance.current),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (animes.isNotEmpty()) {
            item(key = "home-hero") {
                val slides = remember(animes) {
                    val featured = selectFeaturedAnime(animes)
                    listOf(featured) + animes.asSequence().filter { it.id != featured.id }.take(5).toList()
                }
                val initialPage = if (slides.size > 1) (Int.MAX_VALUE / 2 / slides.size) * slides.size else 0
                val pager = rememberPagerState(initialPage = initialPage) {
                    if (slides.size > 1) Int.MAX_VALUE else 1
                }
                val scope = rememberCoroutineScope()
                val active = com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive.current
                val heroVisible by remember(listState) {
                    derivedStateOf { listState.firstVisibleItemIndex == 0 }
                }
                val slideIdentities = remember(slides) { slides.map { it.stableKey } }
                LaunchedEffect(slideIdentities, pager.settledPage, pager.isScrollInProgress, active, heroVisible, fingerDown) {
                    if (active && heroVisible && !fingerDown && !pager.isScrollInProgress && slides.size > 1) {
                        kotlinx.coroutines.delay(8_000L)
                        val next = if (pager.settledPage < Int.MAX_VALUE - 2) pager.settledPage + 1 else initialPage
                        if (animate) pager.animateScrollToPage(next) else pager.scrollToPage(next)
                    }
                }
                Box(Modifier.fillMaxWidth().clipToBounds()) {
                    HorizontalPager(
                        state = pager,
                        beyondViewportPageCount = 0,
                        key = { it },
                    ) { page ->
                        val pageOffset = { (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1f, 1f) }
                        Box(Modifier.graphicsLayer {
                            if (animate) alpha = 1f - kotlin.math.abs(pageOffset()) * .12f
                        }) {
                            HomeHero(
                                anime = slides[page % slides.size],
                                header = heroHeader,
                                onWatch = onWatch,
                                onSecondaryAction = onHeroSecondaryAction,
                                secondaryLabel = heroSecondaryLabel,
                                scrollOffset = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 0 },
                                pullOffset = { stretch.value },
                                pageOffset = { if (animate) pageOffset() else 0f },
                            )
                        }
                    }
                    if (slides.size > 1) Row(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        slides.indices.forEach { index ->
                            val width by androidx.compose.animation.core.animateDpAsState(
                                if (index == pager.currentPage % slides.size) 14.dp else 5.dp,
                                animationSpec = if (animate) androidx.compose.animation.core.spring(stiffness = 600f)
                                    else androidx.compose.animation.core.snap(),
                                label = "indicator",
                            )
                            Box(Modifier.width(width).height(4.dp).background(
                                if (index == pager.currentPage % slides.size) Color.White else Color.Gray,
                                androidx.compose.foundation.shape.CircleShape,
                            ).clickable { scope.launch {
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
        if (visibleContinue.isNotEmpty()) {
            item(key = "home-section-continue") {
                HomeContinueSection(
                    items = visibleContinue,
                    showThumbnails = showThumbnails,
                    onWatch = onWatch,
                    onSeeAll = { expandedSection = "continue" },
                )
            }
        }
        if (newEpisodes.isNotEmpty()) {
            item(key = "home-section-new-episodes") {
                HomeMediaSection(
                    title = stringResource(R.string.ui_new_episodes),
                    items = newEpisodes.take(12),
                    cardWidth = posterCardWidth,
                    onOpenDetails = onOpenDetails,
                    contentDescription = stringResource(R.string.a11y_home_section, stringResource(R.string.ui_new_episodes)),
                    onSeeAll = { expandedSection = "new" },
                )
            }
        }
        if (recentlyAdded.isNotEmpty()) {
            item(key = "home-section-recently-added") {
                HomeMediaSection(
                    title = stringResource(R.string.ui_recent_added),
                    items = recentlyAdded,
                    cardWidth = posterCardWidth,
                    onOpenDetails = onOpenDetails,
                    contentDescription = stringResource(R.string.a11y_home_section, stringResource(R.string.ui_recent_added)),
                )
            }
        }
        if (available.isNotEmpty()) {
            item(key = "home-section-available") {
                HomeMediaSection(
                    title = stringResource(R.string.ui_available),
                    items = available,
                    cardWidth = posterCardWidth,
                    onOpenDetails = onOpenDetails,
                    contentDescription = stringResource(R.string.a11y_home_section, stringResource(R.string.ui_available)),
                )
            }
        }

        if (recentlyWatched.isNotEmpty()) {
            item(key = "home-section-recently-watched") {
                HomeMediaSection(
                    title = stringResource(R.string.ui_recent_watched),
                    items = recentlyWatched,
                    cardWidth = posterCardWidth,
                    onOpenDetails = onOpenDetails,
                    contentDescription = stringResource(R.string.a11y_home_section, stringResource(R.string.ui_recent_watched)),
                )
            }
        }
        if (favorites.isNotEmpty()) {
            item(key = "home-section-my-list") {
                HomeMediaSection(
                    title = stringResource(R.string.ui_my_list),
                    items = favorites,
                    cardWidth = posterCardWidth,
                    onOpenDetails = onOpenDetails,
                    contentDescription = stringResource(R.string.a11y_home_my_list),
                )
            }
        }
        listOf(
            Triple("airing", R.string.flow_airing, airing),
            Triple("rated", R.string.flow_top_rated, topRated),
            Triple("recommended", R.string.more_recommendations, recommended),
        ).forEach { (key, title, cards) ->
            if (cards.isNotEmpty()) {
                item(key = "home-section-" + key) {
                    HomeMediaSection(stringResource(title), cards, posterCardWidth, onOpenDetails, stringResource(R.string.a11y_home_section, stringResource(title)))
                }
            }
        }
        genreSections.forEach { section ->
            item(key = "home-section-genre:" + section.key) {
                HomeMediaSection(
                    title = localizedGenreLabel(section.title),
                    items = section.items,
                    cardWidth = posterCardWidth,
                    onOpenDetails = onOpenDetails,
                    contentDescription = stringResource(R.string.a11y_home_section, localizedGenreLabel(section.title)),
                )
            }
        }
        if (movies.isNotEmpty()) {
            item(key = "home-section-movies") {
                HomeMediaSection(
                    title = stringResource(R.string.ui_movies),
                    items = movies,
                    cardWidth = posterCardWidth,
                    onOpenDetails = onOpenDetails,
                    contentDescription = stringResource(R.string.a11y_home_section, stringResource(R.string.ui_movies)),
                )
            }
        }
    }
}
@Composable
private fun HomeHero(
    anime: ReiAnixHomeAnimeUiModel,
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
    // Header and hero share one image, one scroll item and one measurement.
    // Its original body height is retained, so the bottom actions do not move.
    Box(Modifier.fillMaxWidth().testTag("home-featured-banner")) {
        val fade = if (wallpaperVisible) {
            Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0f to Color.White, .86f to Color.White, 1f to Color.Transparent),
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
                        val child = measurable.measure(constraints.copy(minHeight = normalHeight, maxHeight = normalHeight))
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
                    )
            )
        }
        Column(Modifier.fillMaxWidth()) {
            if (header != null) {
                // Keep the white header readable even when the app uses a light theme.
                MaterialTheme(colorScheme = reiAnixDarkPaletteScheme()) { header() }
            }
            Box(Modifier.fillMaxWidth().layout { measurable, constraints ->
                // Measure the content at its original height; add only the
                // small elastic displacement to the measured hero.
                val minimum = heroHeight.roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
                val child = measurable.measure(constraints.copy(minHeight = minimum))
                val extra = pullOffset().coerceAtLeast(0f).roundToInt()
                    .coerceAtMost((constraints.maxHeight - child.height).coerceAtLeast(0))
                layout(child.width, child.height + extra) { child.placeRelative(0, extra) }
            }) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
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
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val genres = anime.genres
                        .map { it.name.trim() }
                        .filter(String::isNotEmpty)
                        .take(3)
                    if (genres.isNotEmpty()) {
                        Text(
                            text = genres.joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    anime.description?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { description ->
                            Text(
                                text = description,
                                style = ReiAnixTokens.TypographyTokens.bodySecondary,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun HomeContinueSection(
    items: List<ReiAnixContinueWatchingUiModel>,
    showThumbnails: Boolean = true,
    onWatch: (Long, Long) -> Unit,
    onSeeAll: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
    ) {
        HomeSectionHeader(
            title = stringResource(R.string.ui_continue_watching),
            onSeeAll = onSeeAll,
        )

        LazyRow(
            modifier = Modifier,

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
    items: List<ReiAnixHomeAnimeUiModel>,
    cardWidth: androidx.compose.ui.unit.Dp = ReiAnixTokens.Dimensions.homeCardWidth,
    onOpenDetails: (Long) -> Unit,
    contentDescription: String,
    onSeeAll: (() -> Unit)? = null,
) {
    val responsive = LocalReiAnixResponsiveMetrics.current
    val posterSize = LocalReiAnixPosterSize.current
    val railPadding = responsive.posterRailPadding(posterSize)
    val railSpacing = responsive.posterRailSpacing(posterSize)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = railPadding),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
    ) {
        HomeSectionHeader(title = title, onSeeAll = onSeeAll)

        LazyRow(
            modifier = Modifier.semantics {
                this.contentDescription = contentDescription
            },
            contentPadding = PaddingValues(end = railPadding),
            horizontalArrangement = Arrangement.spacedBy(railSpacing),
        ) {
            items(
                items = items,
                key = { it.stableKey },
                contentType = { "home-media-anime" },
            ) { anime ->
                HomeMediaCard(
                    anime = anime,
                    modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null),
                    cardWidth = cardWidth,
                    onClick = { onOpenDetails(anime.id) },
                )
            }
        }
    }
}

@Composable
private fun HomeSectionHeader(
    title: String,
    onSeeAll: (() -> Unit)? = null,
) {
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
    // Home, Biblioteca, Search and Minha Lista deliberately share the same
    // canonical anime card so artwork, state badges and progress never drift.
    ReiAnixAnimeCard(
        anime = anime,
        modifier = modifier.width(cardWidth),
        onClick = onClick,
        maxDimensionPx = requestedPosterDimensionPx,
        bottomBadgeText = presentationStateLabelRes(anime.presentationState)?.let { stringResource(it) },
    )
}

private fun selectFeaturedAnime(items: List<ReiAnixHomeAnimeUiModel>): ReiAnixHomeAnimeUiModel =
    items.firstOrNull {
        it.playbackTargetEpisodeId != null && it.playbackActionLabel != "Indisponível"
    }
        ?: items.firstOrNull { it.isWatching }
        ?: items.firstOrNull { it.favorite }
        ?: items.firstOrNull { it.pinned }
        ?: items.firstOrNull()
        ?: error("Home hero requested without library data")

/**
 * Maintain only the twelve best cards rather than sorting a full large catalog.
 * Original input order is retained for equal-ranked cards (stable sort semantics).
 */
private fun topHomeItems(
    items: Sequence<ReiAnixHomeAnimeUiModel>,
    comparator: Comparator<ReiAnixHomeAnimeUiModel>,
    limit: Int = 12,
): List<ReiAnixHomeAnimeUiModel> {
    data class Ranked(val anime: ReiAnixHomeAnimeUiModel, val index: Int)
    val order = Comparator<Ranked> { left, right ->
        val ranked = comparator.compare(left.anime, right.anime)
        if (ranked != 0) ranked else left.index.compareTo(right.index)
    }
    val top = java.util.PriorityQueue<Ranked>(limit, order.reversed())
    items.forEachIndexed { index, anime ->
        if (top.size < limit) {
            top.add(Ranked(anime, index))
        } else if (comparator.compare(anime, top.peek().anime) < 0) {
            // Allocate a wrapper only for cards that actually enter the top twelve.
            // Equal-ranked later cards never replace earlier cards.
            top.poll()
            top.add(Ranked(anime, index))
        }
    }
    return top.sortedWith(order).map { it.anime }
}

private fun buildRecentlyAddedItems(
    items: List<ReiAnixHomeAnimeUiModel>,
): List<ReiAnixHomeAnimeUiModel> =
    topHomeItems(
        items.asSequence().filter { it.addedAt?.isFinite() == true }.distinctBy { it.id },
        compareByDescending<ReiAnixHomeAnimeUiModel> { it.addedAt ?: Double.NEGATIVE_INFINITY }
            .thenBy { it.title.trim().lowercase() },
    )

private fun buildRecentlyWatchedItems(
    items: List<ReiAnixHomeAnimeUiModel>,
): List<ReiAnixHomeAnimeUiModel> =
    topHomeItems(
        items.asSequence()
            .filter { it.lastPlayedAt?.isFinite() == true && (it.lastPlayedAt ?: 0.0) > 0.0 }
            .distinctBy { it.id },
        compareByDescending<ReiAnixHomeAnimeUiModel> { it.lastPlayedAt ?: Double.NEGATIVE_INFINITY }
            .thenBy { it.title.trim().lowercase() },
    )

private fun buildHomeGenreSections(
    items: List<ReiAnixHomeAnimeUiModel>,
): List<HomeGenreSection> {
    data class MutableSection(
        val key: String,
        val title: String,
        val items: MutableList<ReiAnixHomeAnimeUiModel>,
        val seenIds: MutableSet<Long>,
    )

    val sections = linkedMapOf<String, MutableSection>()

    items.forEach { anime ->
        anime.genres.forEach { genre ->
            val title = genre.name.trim()
            if (title.isNotEmpty()) {
                val key = ReiAnixGenreNames.key(title)
                val section = sections.getOrPut(key) {
                    MutableSection(
                        key = key,
                        title = ReiAnixGenreNames.label(title),
                        items = mutableListOf(),
                        seenIds = hashSetOf(),
                    )
                }
                if (section.seenIds.add(anime.id)) {
                    section.items += anime
                }
            }
        }
    }

    return sections.values
        .filter { it.items.isNotEmpty() }
        .sortedBy { com.reianix.reianix_local.data.organize.normalizeReiAnixGenre(it.title) }
        .map { HomeGenreSection(it.key, it.title, it.items.toList()) }
}

private fun buildHomeRecommendations(items: List<ReiAnixHomeAnimeUiModel>): List<ReiAnixHomeAnimeUiModel> {
    val liked = items.filter { it.favorite || it.isWatching || (it.lastPlayedAt ?: 0.0) > 0.0 }
    val likedIds = liked.mapTo(hashSetOf()) { it.id }
    val genreWeights = mutableMapOf<String, Int>()
    liked.forEach { anime ->
        anime.genres.map { ReiAnixGenreNames.key(it.name) }.distinct().forEach { key ->
            genreWeights[key] = (genreWeights[key] ?: 0) + if (anime.favorite) 2 else 1
        }
    }
    if (genreWeights.isEmpty()) return emptyList()
    val candidates = items.asSequence().filter { it.id !in likedIds && it.availableContentCount > 0 }
        .distinctBy { it.id }
        .map { anime ->
            anime to anime.genres.map { ReiAnixGenreNames.key(it.name) }.distinct().sumOf { genreWeights[it] ?: 0 }
        }.filter { it.second > 0 }
    return candidates.sortedWith(compareByDescending<Pair<ReiAnixHomeAnimeUiModel, Int>> { it.second }
        .thenByDescending { it.first.score ?: 0.0 }.thenBy { it.first.id })
        .take(12).map { it.first }.toList()
}

private data class HomeGenreSection(
    val key: String,
    val title: String,
    val items: List<ReiAnixHomeAnimeUiModel>,
)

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

private data class HomeShelfProjection(
    val recentlyAdded: List<ReiAnixHomeAnimeUiModel>,
    val recentlyWatched: List<ReiAnixHomeAnimeUiModel>,
    val favorites: List<ReiAnixHomeAnimeUiModel>,
    val available: List<ReiAnixHomeAnimeUiModel>,
    val genreSections: List<HomeGenreSection>,
    val newEpisodes: List<ReiAnixHomeAnimeUiModel>,
    val airing: List<ReiAnixHomeAnimeUiModel>,
    val topRated: List<ReiAnixHomeAnimeUiModel>,
    val recommended: List<ReiAnixHomeAnimeUiModel>,
    val movies: List<ReiAnixHomeAnimeUiModel>,
)

private fun projectHomeShelves(animes: List<ReiAnixHomeAnimeUiModel>): HomeShelfProjection {
    val recentlyAdded = run { buildRecentlyAddedItems(animes) }
    val recentlyWatched = run { buildRecentlyWatchedItems(animes) }
    val favorites = run { animes.filter { it.favorite }.distinctBy { it.id } }
    val available = run {
        topHomeItems(
            animes.asSequence().filter { it.availableContentCount > 0 }.distinctBy { it.id },
            compareByDescending<ReiAnixHomeAnimeUiModel> { it.isWatching }
                .thenByDescending { it.lastPlayedAt ?: Double.NEGATIVE_INFINITY }
                .thenByDescending { it.addedAt ?: Double.NEGATIVE_INFINITY }
                .thenBy { it.title.trim().lowercase() },
        )
    }
    val genreSections = run { buildHomeGenreSections(animes) }
    val newEpisodes = run {
        val now = System.currentTimeMillis() / 1000.0
        animes.filter {
            val timestamp = it.latestUnwatchedEpisodeAt
            timestamp != null && timestamp in (now - 30 * 86400.0)..now
        }.distinctBy { it.id }.sortedByDescending { it.latestUnwatchedEpisodeAt }
    }
    val airing = run {
        animes.filter { it.status?.trim()?.uppercase(Locale.ROOT)?.replace(' ', '_') in
            setOf("RELEASING", "CURRENT", "AIRING", "CURRENTLY_AIRING", "EM_LANÇAMENTO", "EM_EXIBIÇÃO") }
            .distinctBy { it.id }
    }
    val topRated = run {
        topHomeItems(animes.asSequence().filter { (it.score ?: 0.0) > 0.0 }.distinctBy { it.id },
            compareByDescending<ReiAnixHomeAnimeUiModel> { it.score ?: 0.0 })
    }
    val recommended = run { buildHomeRecommendations(animes) }
    val movies = run {
        animes.asSequence()
            .filter { it.mediaKind == ReiAnixMediaKind.MOVIE }
            .distinctBy { it.id }
            .toList()
    }
    return HomeShelfProjection(recentlyAdded, recentlyWatched, favorites, available, genreSections, newEpisodes, airing, topRated, recommended, movies)
}

@Composable
private fun rememberHomeShelves(animes: List<ReiAnixHomeAnimeUiModel>, active: Boolean): HomeShelfProjection {
    val latest by rememberUpdatedState(animes)
    // Small collections can render immediately, without waiting for a worker.
    // For larger libraries keep a complete previous snapshot while sorting on Default.
    val initial = remember { projectHomeShelves(if (animes.size <= 24) animes else emptyList()) }
    val shelves by androidx.compose.runtime.produceState(initialValue = initial, key1 = active) {
        if (!active) return@produceState
        snapshotFlow { latest }.conflate().collect { snapshot ->
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { projectHomeShelves(snapshot) }
        }
    }
    return shelves
}
