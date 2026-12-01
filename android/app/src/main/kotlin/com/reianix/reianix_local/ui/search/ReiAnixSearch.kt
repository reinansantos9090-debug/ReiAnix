package com.reianix.reianix_local.ui.search

import com.reianix.reianix_local.ui.artwork.ObserveCoverViewport

import com.reianix.reianix_local.ui.shell.LocalFloatingNavClearance
import com.reianix.reianix_local.ui.localizedUiLabel
import com.reianix.reianix_local.ui.localizedGenreLabel
import com.reianix.reianix_local.ui.localizedEpisodeCount

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource

import com.reianix.reianix_local.ui.motion.reiAnixScreenFade
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationSettled
import androidx.compose.ui.focus.onFocusChanged
import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import com.reianix.reianix_local.ui.motion.ReiAnixAnimatedMenu as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel as composeViewModel
import androidx.navigation.NavHostController
import com.reianix.reianix_local.data.anilist.AniListAnime
import com.reianix.reianix_local.ui.artwork.ReiAnixPoster
import com.reianix.reianix_local.ui.ReiAnixSurface
import com.reianix.reianix_local.ui.ReiAnixAnimeCard
import com.reianix.reianix_local.ui.ReiAnixBadge
import com.reianix.reianix_local.ui.ReiAnixBadgeTone
import com.reianix.reianix_local.ui.ReiAnixCompactButton
import com.reianix.reianix_local.ui.ReiAnixChip
import com.reianix.reianix_local.ui.ReiAnixEmptyLibraryState
import com.reianix.reianix_local.ui.ReiAnixEmptyState
import com.reianix.reianix_local.ui.ReiAnixIconActionButton
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.ReiAnixLoadingState
import com.reianix.reianix_local.ui.ReiAnixRecoverableErrorState
import com.reianix.reianix_local.ui.ReiAnixSearchField
import com.reianix.reianix_local.ui.ReiAnixScreenTitle
import com.reianix.reianix_local.ui.ReiAnixSourceUnavailableState
import com.reianix.reianix_local.ui.library.ReiAnixLibrarySort
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixGenreUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus
import com.reianix.reianix_local.ui.model.ReiAnixSearchFilters
import com.reianix.reianix_local.ui.model.ReiAnixSearchUiState
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToDetails
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import com.reianix.reianix_local.ui.artwork.ReiAnixMeasuredPosterGrid
import com.reianix.reianix_local.ui.artwork.posterSizeAtColumn
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
import com.reianix.reianix_local.ui.theme.ReiAnixResponsiveRoot
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import com.reianix.reianix_local.viewmodel.ReiAnixAniListUiState
import com.reianix.reianix_local.viewmodel.ReiAnixAniListViewModel
import com.reianix.reianix_local.viewmodel.ReiAnixAniListViewModelFactory
import androidx.compose.ui.unit.dp

private val ReiAnixFilterIcon: ImageVector = ImageVector.Builder(
    name = "ReiAnixFilter",
    defaultWidth = ReiAnixTokens.Dimensions.iconViewportSize,
    defaultHeight = ReiAnixTokens.Dimensions.iconViewportSize,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        fill = SolidColor(androidx.compose.ui.graphics.Color.Black),
    ) {
        moveTo(4f, 6f)
        lineTo(20f, 6f)
        lineTo(14f, 13f)
        lineTo(14f, 19f)
        lineTo(10f, 21f)
        lineTo(10f, 13f)
        close()
    }
}.build()

@Composable
fun ReiAnixSearchRoute(
    navController: NavHostController,
    viewModel: ReiAnixLibraryViewModel,
    cardSize: String = "medium",
) {
    val libraryState by viewModel.libraryPresentationState.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val catalogAnimes by viewModel.searchCatalog.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val searchState by viewModel.searchState.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val genres by viewModel.searchGenres.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    val aniListViewModel: ReiAnixAniListViewModel = composeViewModel(
        factory = ReiAnixAniListViewModelFactory(LocalContext.current),
    )
    val aniListState by aniListViewModel.uiState.collectAsStateWithLifecycle(minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState())
    var source by rememberSaveable { mutableStateOf("local") }
    var aniListQuery by rememberSaveable { mutableStateOf("") }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val displayedQuery = if (source == "anilist") aniListQuery else searchQuery

    LaunchedEffect(source, aniListQuery, aniListViewModel) {
        aniListViewModel.setDiscoveryQuery(if (source == "anilist") aniListQuery else "")
    }

    if (showFilterSheet && source == "local") {
        ReiAnixSearchFilterSheet(
            filters = searchState.filters,
            genres = genres,
            onGenreSelected = viewModel::setSearchGenreFilter,
            onToggleFavorites = viewModel::toggleSearchFavoritesFilter,
            onToggleWatching = viewModel::toggleSearchWatchingFilter,
            onToggleCompleted = viewModel::toggleSearchCompletedFilter,
            onSortSelected = viewModel::setSearchSort,
            onClear = viewModel::clearSearchFilters,
            onDismiss = { showFilterSheet = false },
        )
    }

    val previousRoute = navController.previousBackStackEntry?.destination?.route
    val showBackButton = previousRoute != null &&
        previousRoute !in setOf(
            ReiAnixRoutes.HOME,
            ReiAnixRoutes.LIBRARY,
            ReiAnixRoutes.SEARCH,
            ReiAnixRoutes.SETTINGS,
        )

    ReiAnixSearchScreen(
        libraryState = libraryState,
        browseAnimes = catalogAnimes,
        searchQuery = displayedQuery,
        searchState = searchState,
        genres = genres,
        aniListState = aniListState,
        source = source,
        cardSize = cardSize,
        showBackButton = showBackButton,
        onQueryChange = { value ->
            if (source == "anilist") {
                aniListQuery = value
            } else {
                viewModel.setSearchQuery(value)
            }
        },
        onBack = { navController.popBackStack() },
        onRefresh = viewModel::refresh,
        onSelectSource = viewModel::selectSafTree,
        onOpenFilters = { showFilterSheet = true },
        onClearFilters = viewModel::clearSearchFilters,
        onSourceSelected = { selected ->
            source = selected
            if (selected == "anilist") showFilterSheet = false
        },
        onRetryAniListSearch = aniListViewModel::retryDiscoverySearch,
        onOpenAniListDetails = { anilistId ->
            navController.navigate(ReiAnixRoutes.aniListDetails(anilistId, ReiAnixRoutes.SEARCH))
        },
        onOpenDetails = { animeId ->
            navController.navigateToDetails(
                animeId = animeId.toString(),
                origin = ReiAnixRoutes.SEARCH,
            )
        },
    )
}
@Composable
fun ReiAnixSearchScreen(
    libraryState: com.reianix.reianix_local.ui.model.ReiAnixLibraryPresentationUiState,
    browseAnimes: List<ReiAnixAnimeUiModel> = emptyList(),
    searchQuery: String,
    searchState: ReiAnixSearchUiState,
    genres: List<ReiAnixGenreUiModel> = emptyList(),
    cardSize: String = "medium",
    showBackButton: Boolean = false,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onOpenFilters: () -> Unit = {},
    onClearFilters: () -> Unit = {},
    onOpenDetails: (Long) -> Unit = {},
    onSelectSource: () -> Unit = onRefresh,
    source: String = "local",
    aniListState: ReiAnixAniListUiState = ReiAnixAniListUiState(),
    onSourceSelected: (String) -> Unit = {},
    onRetryAniListSearch: (String) -> Unit = {},
    onOpenAniListDetails: (Int) -> Unit = {},
) {
    ReiAnixResponsiveRoot {
    val listState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    val context = LocalContext.current
    val history = remember(context) { context.getSharedPreferences("search_history", 0) }
    var recent by remember(source) {
        mutableStateOf(runCatching {
            val entries = org.json.JSONArray(history.getString(source, "[]"))
            List(entries.length()) { entries.getString(it) }
        }.getOrDefault(emptyList()))
    }
    fun recordSearch() {
        val term = searchQuery.trim().take(160)
        if (term.isEmpty()) return
        recent = (listOf(term) + recent.filterNot { it.equals(term, true) }).take(12)
        history.edit().putString(source, org.json.JSONArray(recent).toString()).apply()
    }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val destinationActive = LocalReiAnixDestinationActive.current
    val destinationSettled = LocalReiAnixDestinationSettled.current
    ObserveCoverViewport(listState, destinationActive,
        scrolling = { listState.isScrollInProgress },
        keys = { if (source == "local") listState.layoutInfo.visibleItemsInfo.map { it.key } else emptyList() })
    var initialFocusRequested by remember { mutableStateOf(false) }
    var searchFieldFocused by remember { mutableStateOf(false) }

    // Let the route's visual transition finish before the keyboard/focus can
    // resize the incoming screen. An outgoing entry must never regain focus.
    LaunchedEffect(destinationActive, destinationSettled) {
        if (!destinationActive) {
            initialFocusRequested = false
            if (searchFieldFocused) {
                keyboardController?.hide()
                focusManager.clearFocus(force = true)
            }
        } else if (destinationSettled && !initialFocusRequested) {
            initialFocusRequested = true
            focusRequester.requestFocus()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(reiAnixScreenBackground())
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ReiAnixTopBar(
            title = stringResource(R.string.nav_search),
            navigationIcon = if (showBackButton) Icons.Filled.ArrowBack else null,
            navigationContentDescription = "Voltar da busca",
            onNavigationClick = if (showBackButton) onBack else null,
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReiAnixChip(
                text = stringResource(R.string.ui_local_library),
                selected = source == "local",
                onClick = { onSourceSelected("local") },
            )
            ReiAnixChip(
                text = stringResource(R.string.ui_discover_anilist),
                selected = source == "anilist",
                onClick = { onSourceSelected("anilist") },
            )
        }

        Spacer(modifier = Modifier.height(ReiAnixTokens.Spacing.sm))

        ReiAnixSearchField(
            value = searchQuery,
            onValueChange = onQueryChange,
            accessibilityLabel = stringResource(if (source == "anilist") R.string.flow_search_anilist_label else R.string.flow_search_local_label),
            modifier = Modifier
                .padding(
                    horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                )
                .focusRequester(focusRequester)
                .onFocusChanged { searchFieldFocused = it.isFocused },
            placeholder = {
                Text(
                    if (source == "anilist") {
                        stringResource(R.string.flow_search_anilist_placeholder)
                    } else {
                        stringResource(R.string.flow_search_local_placeholder)
                    },
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                )
            },
            trailingIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (searchQuery.isNotBlank()) {
                        val clearSearchDescription = stringResource(R.string.ui_clear_query)
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.semantics {
                                contentDescription = clearSearchDescription
                                role = Role.Button
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = null,
                            )
                        }
                    }
                    if (source == "local") {
                        val filterDescription = stringResource(if (searchState.filters.hasAnyFilter) R.string.flow_filters_active else R.string.flow_filters_open)
                        IconButton(
                            onClick = onOpenFilters,
                            modifier = Modifier.semantics {
                                contentDescription = filterDescription
                                role = Role.Button
                            },
                        ) {
                            Icon(
                                imageVector = ReiAnixFilterIcon,
                                contentDescription = null,
                                tint = if (searchState.filters.hasAnyFilter) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }
            },
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(
                onSearch = {
                    recordSearch()
                    keyboardController?.hide()
                    focusManager.clearFocus()
                },
            ),
        )

        if (searchQuery.isBlank() && recent.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ui_history), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                androidx.compose.material3.TextButton(onClick = {
                    recent = emptyList()
                    history.edit().remove(source).apply()
                }) { Text(stringResource(R.string.ui_clear)) }
            }
            LazyRow {
                items(recent, key = { it }) { term ->
                    androidx.compose.material3.TextButton(onClick = { onQueryChange(term) }) {
                        Text(term, maxLines = 1)
                    }
                }
            }
        }
        if (source == "local" && searchState.filters.hasAnyFilter) {
            SearchActiveFilters(
                filters = searchState.filters,
                genres = genres,
                onClear = onClearFilters,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .reiAnixScreenFade(source),
        ) {
            if (source == "anilist") {
                when {
                    searchQuery.isBlank() -> AniListSearchPromptState(
                        message = stringResource(R.string.ui_search_anilist_hint),
                    )
                    aniListState.query != searchQuery.trim() || aniListState.isSearchLoading ->
                        ReiAnixLoadingState(
                            title = stringResource(R.string.ui_searching_anilist),
                            message = stringResource(R.string.ui_search_remote),
                            modifier = Modifier.fillMaxSize(),
                        )
                    aniListState.error != null -> ReiAnixRecoverableErrorState(
                        title = stringResource(R.string.ui_anilist_error),
                        message = aniListState.error,
                        onRetry = { onRetryAniListSearch(searchQuery) },
                        modifier = Modifier.fillMaxSize(),
                        retryLabel = stringResource(R.string.ui_retry),
                    )
                    aniListState.results.isEmpty() -> AniListSearchPromptState(
                        message = stringResource(R.string.ui_anilist_none),
                    )
                    else -> AniListSearchResults(
                        results = aniListState.results,
                        listState = listState,
                        cardSize = cardSize,
                        onOpenDetails = { recordSearch(); onOpenAniListDetails(it) },
                    )
                }
            } else {
            val hasLocalCatalog = browseAnimes.isNotEmpty()
            when {
                searchQuery.isBlank() && !searchState.filters.hasAnyFilter -> {
                    if (hasLocalCatalog) {
                        SearchEmptyQueryState(librarySize = browseAnimes.size)
                    } else {
                        when (libraryState.status) {
                            ReiAnixLibraryLoadStatus.ERROR -> ReiAnixRecoverableErrorState(
                                title = stringResource(R.string.ui_search_error),
                                message = libraryState.error
                                    ?: stringResource(R.string.flow_library_return_error),
                                onRetry = onRefresh,
                                modifier = Modifier.fillMaxSize(),
                                retryLabel = stringResource(R.string.more_refresh),
                            )
                            ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE -> ReiAnixSourceUnavailableState(
                                title = stringResource(R.string.ui_local_unavailable),
                                message = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                                    stringResource(R.string.flow_search_folder)
                                } else {
                                    stringResource(R.string.ui_source_unavailable)
                                },
                                actionLabel = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                                    stringResource(R.string.flow_select_folder)
                                } else {
                                    stringResource(R.string.more_refresh)
                                },
                                onAction = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                                    onSelectSource
                                } else {
                                    onRefresh
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            ReiAnixLibraryLoadStatus.EMPTY,
                            ReiAnixLibraryLoadStatus.READY,
                            -> ReiAnixEmptyLibraryState(
                                transparentOnWallpaper = true,
                                message = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                                    stringResource(R.string.flow_search_folder)
                                } else {
                                    stringResource(R.string.flow_search_empty)
                                },
                                actionLabel = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                                    stringResource(R.string.flow_select_folder)
                                } else {
                                    stringResource(R.string.more_refresh)
                                },
                                onAction = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                                    onSelectSource
                                } else {
                                    onRefresh
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            ReiAnixLibraryLoadStatus.LOADING -> ReiAnixLoadingState(
                                title = stringResource(R.string.ui_search_loading),
                                message = if (libraryState.scanInProgress) {
                                    stringResource(R.string.flow_search_scan_loading)
                                } else {
                                    stringResource(R.string.flow_library_reading)
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                !hasLocalCatalog -> when (libraryState.status) {
                    ReiAnixLibraryLoadStatus.ERROR -> ReiAnixRecoverableErrorState(
                        title = stringResource(R.string.ui_search_error),
                        message = libraryState.error
                            ?: stringResource(R.string.flow_library_return_error),
                        onRetry = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                        retryLabel = stringResource(R.string.more_refresh),
                    )
                    ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE -> ReiAnixSourceUnavailableState(
                        title = stringResource(R.string.ui_local_unavailable),
                        message = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                            stringResource(R.string.flow_search_folder)
                        } else {
                            stringResource(R.string.ui_source_unavailable)
                        },
                        actionLabel = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                            stringResource(R.string.flow_select_folder)
                        } else {
                            stringResource(R.string.more_refresh)
                        },
                        onAction = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                            onSelectSource
                        } else {
                            onRefresh
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    ReiAnixLibraryLoadStatus.EMPTY,
                    ReiAnixLibraryLoadStatus.READY,
                    -> ReiAnixEmptyLibraryState(
                        transparentOnWallpaper = true,
                        message = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                            stringResource(R.string.flow_search_folder)
                        } else {
                            stringResource(R.string.flow_search_empty)
                        },
                        actionLabel = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                            stringResource(R.string.flow_select_folder)
                        } else {
                            stringResource(R.string.more_refresh)
                        },
                        onAction = if (libraryState.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                            onSelectSource
                        } else {
                            onRefresh
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    ReiAnixLibraryLoadStatus.LOADING -> ReiAnixLoadingState(
                        title = stringResource(R.string.ui_search_loading),
                        message = if (libraryState.scanInProgress) {
                            stringResource(R.string.flow_search_scan_loading)
                        } else {
                            stringResource(R.string.flow_library_reading)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                searchState.query != searchQuery -> SearchQueryLoadingState()

                searchState.isLoading -> SearchQueryLoadingState()

                searchState.error != null -> ReiAnixRecoverableErrorState(
                    title = stringResource(R.string.ui_search_failed),
                    message = searchState.error,
                    onRetry = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                    retryLabel = stringResource(R.string.ui_retry),
                )

                searchState.results.isEmpty() -> SearchNoResultsState(
                    query = searchState.query,
                    filtersActive = searchState.filters.hasAnyFilter,
                )

                else -> SearchResults(
                    results = searchState.results,
                    listState = listState,
                    cardSize = cardSize,
                    onOpenDetails = { recordSearch(); onOpenDetails(it) },
                )
            }
            }
        }
    }

    }
}

@Composable
private fun SearchQueryLoadingState() {
    ReiAnixLoadingState(
        title = stringResource(R.string.ui_searching_library),
        message = stringResource(R.string.ui_search_local),
        modifier = Modifier.fillMaxSize(),
    )
}


@Composable
private fun AniListSearchPromptState(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(ReiAnixTokens.Spacing.sm),
        )
    }
}

@Composable
private fun AniListSearchResults(
    results: List<AniListAnime>,
    listState: LazyGridState,
    cardSize: String,
    onOpenDetails: (Int) -> Unit,
) {
    ReiAnixMeasuredPosterGrid(
        columns = GridCells.Adaptive(
            minSize = LocalReiAnixResponsiveMetrics.current.gridItemMinWidth(cardSize),
        ),
        state = listState,
        modifier = Modifier
            .widthIn(max = LocalReiAnixResponsiveMetrics.current.contentMaxWidth)
            .fillMaxWidth(),
        contentPadding = PaddingValues(
            start = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            end = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            top = ReiAnixTokens.Spacing.sm,
            bottom = ReiAnixTokens.Spacing.xxl + LocalFloatingNavClearance.current,
        ),
        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        posterInset = ReiAnixTokens.Spacing.sm,
    ) { posterSizes ->
        item(
            key = "anilist-search-results-header",
            contentType = "anilist-search-results-header",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = ReiAnixTokens.Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.ui_anilist_results), style = ReiAnixTokens.TypographyTokens.sectionTitle,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.width(ReiAnixTokens.Spacing.sm))
                ReiAnixBadge(text = results.size.toString(), tone = ReiAnixBadgeTone.Neutral)
            }
        }
        itemsIndexed(
            items = results,
            key = { _, anime -> "anilist:" + anime.id },
            contentType = { _, _ -> "anilist-search-result" },
        ) { index, anime ->
            ReiAnixSurface(modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null).clickable { onOpenDetails(anime.id) }) {
                Column(modifier = Modifier.padding(ReiAnixTokens.Spacing.sm)) {
                    ReiAnixPoster(
                        localPath = null,
                        contentDescription = stringResource(R.string.a11y_cover, anime.preferredTitle),
                        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                        identity = "anilist:" + anime.id,
                        measuredLayoutSize = posterSizeAtColumn(posterSizes, index),
                        externalUrl = anime.coverExtraLargeUrl ?: anime.coverLargeUrl,
                    )
                    Spacer(modifier = Modifier.height(ReiAnixTokens.Spacing.sm))
                    Text(
                        text = anime.preferredTitle.ifBlank { stringResource(R.string.search_anilist_title, anime.id) },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                    )
                    anime.titleRomaji?.takeIf { it.isNotBlank() && it != anime.preferredTitle }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                    val metadata = listOfNotNull(
                        anime.seasonYear?.toString(),
                        anime.format?.replace('_', ' ')?.lowercase(),
                    ).joinToString(" · ")
                    if (metadata.isNotBlank()) {
                        Text(metadata, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (anime.genres.isNotEmpty()) {
                        Text(anime.genres.take(3).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                    Text(stringResource(R.string.ui_remote_catalog), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SearchResults(
    results: List<ReiAnixAnimeUiModel>,
    listState: androidx.compose.foundation.lazy.grid.LazyGridState,
    cardSize: String,
    onOpenDetails: (Long) -> Unit,
) {
    ReiAnixMeasuredPosterGrid(
        columns = GridCells.Adaptive(
            minSize = if (cardSize.equals("medium", ignoreCase = true)) {
                LocalReiAnixResponsiveMetrics.current.libraryGridMinWidth("medium")
            } else {
                LocalReiAnixResponsiveMetrics.current.gridItemMinWidth(cardSize)
            },
        ),
        state = listState,
        modifier = Modifier
            .widthIn(max = LocalReiAnixResponsiveMetrics.current.contentMaxWidth)
            .fillMaxWidth(),
        contentPadding = PaddingValues(
            start = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            end = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            top = ReiAnixTokens.Spacing.sm,
            bottom = ReiAnixTokens.Spacing.xxl + LocalFloatingNavClearance.current,
        ),
        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
    ) { posterSizes ->
        item(
            key = "search-results-header",
            contentType = "search-results-header",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = ReiAnixTokens.Spacing.xs,
                        bottom = ReiAnixTokens.Spacing.xs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.ui_results),
                    style = ReiAnixTokens.TypographyTokens.sectionTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.width(ReiAnixTokens.Spacing.sm))
                ReiAnixBadge(
                    text = results.size.toString(),
                    tone = ReiAnixBadgeTone.Neutral,
                )
            }
        }

        itemsIndexed(
            items = results,
            key = { _, anime -> anime.stableKey },
            contentType = { _, _ -> "search-result-anime-card" },
        ) { index, anime ->
            Column(
                modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
            ) {
                ReiAnixAnimeCard(
                    anime = anime,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenDetails(anime.id) },
                    maxDimensionPx = 320,
                    measuredPosterSize = posterSizeAtColumn(posterSizes, index),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
                ) {
                    anime.year?.let { year ->
                        Text(
                            text = year.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    if (anime.genres.isNotEmpty()) {
                        Text(
                            text = anime.genres.take(2).joinToString(" • ") { it.name },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchEmptyQueryState(
    librarySize: Int,
) {
    ReiAnixEmptyState(
        title = stringResource(R.string.ui_search_library_hint),
        message = if (librarySize == 0) {
            stringResource(R.string.flow_search_input_hint)
        } else {
            androidx.compose.ui.res.pluralStringResource(R.plurals.flow_search_titles, librarySize, librarySize)
        },
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding),
    )
}

@Composable
private fun SearchNoResultsState(
    query: String,
    filtersActive: Boolean,
) {
    ReiAnixEmptyState(
        title = stringResource(R.string.ui_anime_not_found),
        message = if (filtersActive) {
            stringResource(R.string.flow_search_no_match_filters, query.trim())
        } else {
            stringResource(R.string.flow_search_no_match, query.trim())
        },
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding),
    )
}

@Composable
private fun SearchActiveFilters(
    filters: ReiAnixSearchFilters,
    genres: List<ReiAnixGenreUiModel>,
    onClear: () -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = ReiAnixTokens.Spacing.sm),
        contentPadding = PaddingValues(
            horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
    ) {
        if (filters.favoritesOnly) {
            item(key = "active-filter-favorites") {
                ReiAnixChip(
                    text = stringResource(R.string.ui_favorites),
                    selected = true,
                    onClick = onClear,
                )
            }
        }
        if (filters.watchingOnly) {
            item(key = "active-filter-watching") {
                ReiAnixChip(
                    text = stringResource(R.string.ui_watching),
                    selected = true,
                    onClick = onClear,
                )
            }
        }
        if (filters.completedOnly) {
            item(key = "active-filter-completed") {
                ReiAnixChip(
                    text = stringResource(R.string.ui_completed),
                    selected = true,
                    onClick = onClear,
                )
            }
        }
        if (filters.selectedGenreKey != null) {
            item(key = "active-filter-genre") {
                ReiAnixChip(
                    text = genres.firstOrNull {
                        it.stableKey == filters.selectedGenreKey
                    }?.name ?: stringResource(R.string.flow_genre_selected),
                    selected = true,
                    onClick = onClear,
                )
            }
        }
        if (!filters.sort.isNullOrBlank()) {
            item(key = "active-filter-sort") {
                ReiAnixChip(
                    text = filters.sort.orEmpty(),
                    selected = true,
                    onClick = onClear,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReiAnixSearchFilterSheet(
    filters: ReiAnixSearchFilters,
    genres: List<ReiAnixGenreUiModel>,
    onGenreSelected: (String?) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleWatching: () -> Unit,
    onToggleCompleted: () -> Unit,
    onSortSelected: (String?) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
    )
    var sortMenuExpanded by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        sheetState = sheetState,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                    end = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                    bottom = ReiAnixTokens.Spacing.xxl + LocalFloatingNavClearance.current,
                ),
            verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReiAnixScreenTitle(
                    title = stringResource(R.string.ui_filters),
                    modifier = Modifier.weight(1f),
                )
                if (filters.hasAnyFilter) {
                    ReiAnixCompactButton(
                        text = stringResource(R.string.ui_clear),
                        onClick = onClear,
                    )
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                contentPadding = PaddingValues(end = ReiAnixTokens.Spacing.sm),
            ) {
                item(key = "search-filter-favorites") {
                    ReiAnixChip(
                        text = stringResource(R.string.ui_favorites),
                        selected = filters.favoritesOnly,
                        onClick = onToggleFavorites,
                    )
                }
                item(key = "search-filter-watching") {
                    ReiAnixChip(
                        text = stringResource(R.string.ui_watching),
                        selected = filters.watchingOnly,
                        onClick = onToggleWatching,
                    )
                }
                item(key = "search-filter-completed") {
                    ReiAnixChip(
                        text = stringResource(R.string.ui_completed),
                        selected = filters.completedOnly,
                        onClick = onToggleCompleted,
                    )
                }
            }

            if (genres.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.ui_genres),
                    style = ReiAnixTokens.TypographyTokens.itemTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                    contentPadding = PaddingValues(end = ReiAnixTokens.Spacing.sm),
                ) {
                    genres.forEach { genre ->
                        item(key = "search-genre-" + genre.stableKey) {
                            ReiAnixChip(
                                text = localizedGenreLabel(genre.name),
                                selected = filters.selectedGenreKey == genre.stableKey,
                                onClick = {
                                    onGenreSelected(
                                        genre.stableKey.takeUnless {
                                            it == filters.selectedGenreKey
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }

            Box {
                val sortText = filters.sort?.let { localizedUiLabel(it) }
                val sortDescription = if (sortText.isNullOrBlank()) stringResource(R.string.flow_sort_results) else stringResource(R.string.flow_sort_current, sortText)
                ReiAnixChip(
                    text = sortText ?: stringResource(R.string.flow_sort),
                    selected = !filters.sort.isNullOrBlank(),
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier.semantics {
                        contentDescription = sortDescription
                    },
                )
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ui_relevance)) },
                        onClick = {
                            sortMenuExpanded = false
                            onSortSelected(null)
                        },
                    )
                    ReiAnixLibrarySort.OPTIONS.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(localizedUiLabel(option.label)) },
                            onClick = {
                                sortMenuExpanded = false
                                onSortSelected(option.label)
                            },
                            trailingIcon = if (filters.sort == option.label) {
                                {
                                    Text(
                                        text = "✓",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            Text(
                text = if (filters.hasAnyFilter) {
                    stringResource(R.string.flow_filters_refine)
                } else {
                    stringResource(R.string.flow_filters_optional)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
