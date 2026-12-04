package com.reianix.reianix_local.ui.organize

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalContext
import com.reianix.reianix_local.ui.localizedUiLabel
import com.reianix.reianix_local.ui.localizedGenreLabel

import com.reianix.reianix_local.ui.motion.reiAnixScreenFade
import com.reianix.reianix_local.ui.theme.reiAnixContentBackground

import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import android.net.Uri

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import com.reianix.reianix_local.ui.motion.ReiAnixAnimatedMenu as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.reianix.reianix_local.ui.ReiAnixAnimeCard
import com.reianix.reianix_local.ui.ReiAnixBadge
import com.reianix.reianix_local.ui.ReiAnixIconActionButton
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.ReiAnixBadgeTone
import com.reianix.reianix_local.ui.ReiAnixChip
import com.reianix.reianix_local.ui.ReiAnixCompactButton
import com.reianix.reianix_local.ui.ReiAnixEmptyLibraryState
import com.reianix.reianix_local.ui.ReiAnixEmptyState
import com.reianix.reianix_local.ui.ReiAnixLoadingState
import com.reianix.reianix_local.ui.ReiAnixRecoverableErrorState
import com.reianix.reianix_local.ui.ReiAnixScannerInProgressState
import com.reianix.reianix_local.ui.ReiAnixSearchField
import com.reianix.reianix_local.ui.ReiAnixSourceUnavailableState
import com.reianix.reianix_local.ui.model.ReiAnixGenreUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus
import com.reianix.reianix_local.ui.model.ReiAnixLibraryUiState
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToDetails
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import androidx.compose.foundation.layout.imePadding
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
import com.reianix.reianix_local.ui.theme.reiAnixScreenWidth
import com.reianix.reianix_local.ui.theme.ReiAnixResponsiveRoot
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import com.reianix.reianix_local.ui.storage.ReiAnixSafFileManagerRoute
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.Folder

@Composable
fun ReiAnixOrganizeRoute(
    navController: NavHostController,
    viewModel: ReiAnixLibraryViewModel,
    onBack: () -> Unit,
    onOpenStorageAccess: () -> Unit,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var showSafFileManager by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().reiAnixScreenFade(showSafFileManager)) {
    if (showSafFileManager) {
        ReiAnixSafFileManagerRoute(
            viewModel = viewModel,
            onBack = { showSafFileManager = false },
        )
        return@Box
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val filters by viewModel.organizeFilters.collectAsStateWithLifecycle()
    val visibleAnimes by viewModel.organizeVisibleAnimes.collectAsStateWithLifecycle()
    val categories by viewModel.organizeCategories.collectAsStateWithLifecycle()
    val genres by viewModel.organizeGenres.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val genreOperation by viewModel.organizerGenreOperationState.collectAsStateWithLifecycle()

    ReiAnixOrganizeScreen(
        state = state,
        filters = filters,
        visibleAnimes = visibleAnimes,
        categories = categories,
        genres = genres,
        isRefreshing = isRefreshing,
        onBack = onBack,
        onOpenStorageAccess = onOpenStorageAccess,
        onAddFolder = onAddFolder,
        onRemoveFolder = onRemoveFolder,
        onOpenSettings = onOpenSettings,
        onOpenOverview = viewModel::openOrganizeOverview,
        onQueryChange = viewModel::setOrganizeQuery,
        onStateSelected = viewModel::setOrganizeState,
        onGenreSelected = viewModel::setOrganizeGenre,
        onSortSelected = viewModel::setOrganizeSort,
        onClearFilters = viewModel::clearOrganizeFilters,
        onOpenCollection = viewModel::openOrganizeCollection,
        onOpenDetails = { animeId ->
            navController.navigateToDetails(
                animeId = animeId.toString(),
                origin = ReiAnixRoutes.ORGANIZE,
            )
        },
        onRefresh = viewModel::refresh,
        onOpenSafFileManager = { showSafFileManager = true },
        onClassifyLocalGenres = viewModel::classifyMissingLocalGenres,
        organizerGenreOperationMessage = genreOperation.message,
        isClassifyingLocalGenres = genreOperation.isRunning,
        isOrganizerGenreOperationError = genreOperation.isError,
    )
    }
}

@Composable
fun ReiAnixOrganizeScreen(
    state: ReiAnixLibraryUiState,
    filters: ReiAnixOrganizeFilters,
    visibleAnimes: List<ReiAnixAnimeUiModel>,
    categories: List<ReiAnixOrganizeCategory>,
    genres: List<ReiAnixGenreUiModel>,
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onOpenStorageAccess: () -> Unit,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOverview: () -> Unit,
    onQueryChange: (String) -> Unit,
    onStateSelected: (String) -> Unit,
    onGenreSelected: (String?) -> Unit,
    onSortSelected: (String) -> Unit,
    onClearFilters: () -> Unit,
    onOpenCollection: (String) -> Unit,
    onOpenDetails: (Long) -> Unit,
    onRefresh: () -> Unit,
    onOpenSafFileManager: () -> Unit = {},
    onClassifyLocalGenres: () -> Unit = {},
    organizerGenreOperationMessage: String? = null,
    isClassifyingLocalGenres: Boolean = false,
    isOrganizerGenreOperationError: Boolean = false,
) {
    var pendingSourceRemoval by rememberSaveable { mutableStateOf<String?>(null) }

    ReiAnixResponsiveRoot {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(reiAnixScreenBackground()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OrganizeTopBar(
            sourceAvailable = state.sourceAvailable,
            isRefreshing = isRefreshing,
            onBack = onBack,
            onOpenStorageAccess = onOpenStorageAccess,
            onRefresh = onRefresh,
            onOpenSettings = onOpenSettings,
        )

        OrganizeSourcesAndScanPanel(
            state = state,
            isRefreshing = isRefreshing,
            onAddFolder = onAddFolder,
            onRemoveFolder = { pendingSourceRemoval = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                    vertical = ReiAnixTokens.Spacing.xs,
                ),
        )

        OutlinedButton(
            onClick = onOpenSafFileManager,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding),
        ) {
            Icon(Icons.Default.Folder, contentDescription = null)
            Text(stringResource(R.string.more_organize_saf), modifier = Modifier.padding(start = ReiAnixTokens.Spacing.sm))
        }

        OutlinedButton(
            onClick = onClassifyLocalGenres,
            enabled = !isClassifyingLocalGenres,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                    vertical = ReiAnixTokens.Spacing.xs,
                ),
        ) {
            Text(
                if (isClassifyingLocalGenres) stringResource(R.string.polish_classifying) else stringResource(R.string.polish_classify),
            )
        }
        Text(
            text = stringResource(R.string.more_organize_rules),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        organizerGenreOperationMessage?.takeIf(String::isNotBlank)?.let { message ->
            Text(
                text = message,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                        vertical = ReiAnixTokens.Spacing.xs,
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = if (isOrganizerGenreOperationError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        when (state.status) {
            ReiAnixLibraryLoadStatus.LOADING -> {
                if (state.scanInProgress) {
                    ReiAnixScannerInProgressState(
                        scanState = state.scanState,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                } else {
                    ReiAnixLoadingState(
                        title = stringResource(R.string.more_organize_loading),
                        message = stringResource(R.string.more_catalog_read),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            }

            ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE -> {
                ReiAnixSourceUnavailableState(
                    title = stringResource(R.string.ui_local_unavailable),
                    message = stringResource(R.string.more_storage_not_available),
                    actionLabel = stringResource(R.string.polish_manage_storage),
                    onAction = onOpenStorageAccess,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }

            ReiAnixLibraryLoadStatus.ERROR -> {
                if (state.animes.isEmpty()) {
                    ReiAnixRecoverableErrorState(
                        title = stringResource(R.string.more_organize_error),
                        message = state.error ?: state.lastCommandError
                            ?: stringResource(R.string.flow_library_return_error),
                        onRetry = onRefresh,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                } else {
                    OrganizeCollectionContent(
                        state = state,
                        filters = filters,
                        visibleAnimes = visibleAnimes,
                        genres = genres,
                        isRefreshing = isRefreshing,
                        onQueryChange = onQueryChange,
                        onStateSelected = onStateSelected,
                        onGenreSelected = onGenreSelected,
                        onSortSelected = onSortSelected,
                        onClearFilters = onClearFilters,
                        onOpenOverview = onOpenOverview,
                        onOpenDetails = onOpenDetails,
                        onRefresh = onRefresh,
                        modifier = Modifier.weight(1f),
                        showCatalogError = state.error ?: state.lastCommandError,
                    )
                }
            }

            ReiAnixLibraryLoadStatus.EMPTY -> {
                EmptyOrganizeContent(
                    onOpenStorageAccess = onOpenStorageAccess,
                    onAddFolder = onAddFolder,
                    onRefresh = onRefresh,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }

            ReiAnixLibraryLoadStatus.READY -> {
                if (filters.mode == ReiAnixOrganizeMode.OVERVIEW) {
                    OrganizeOverview(
                        state = state,
                        categories = categories,
                        genres = genres,
                        isRefreshing = isRefreshing,
                        onOpenCollection = onOpenCollection,
                        modifier = Modifier.weight(1f),
                        statusMessage = state.lastCommandError,
                    )
                } else {
                    OrganizeCollectionContent(
                        state = state,
                        filters = filters,
                        visibleAnimes = visibleAnimes,
                        genres = genres,
                        isRefreshing = isRefreshing,
                        onQueryChange = onQueryChange,
                        onStateSelected = onStateSelected,
                        onGenreSelected = onGenreSelected,
                        onSortSelected = onSortSelected,
                        onClearFilters = onClearFilters,
                        onOpenOverview = onOpenOverview,
                        onOpenDetails = onOpenDetails,
                        onRefresh = onRefresh,
                        modifier = Modifier.weight(1f),
                        showCatalogError = state.lastCommandError,
                    )
                }
            }
        }
    }

        pendingSourceRemoval?.let { reference ->
            val sourceName = state.storage.configuredSources
                .firstOrNull { it.reference == reference }
                ?.name
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: stringResource(R.string.polish_this_folder)
            AlertDialog(
                onDismissRequest = { pendingSourceRemoval = null },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                title = { Text(stringResource(R.string.more_source_remove)) },
                text = {
                    Text(
                        stringResource(R.string.polish_remove_source, sourceName)
                    )
                },
                confirmButton = {
                    ReiAnixCompactButton(
                        text = stringResource(R.string.extra_remove),
                        onClick = {
                            pendingSourceRemoval = null
                            onRemoveFolder(reference)
                        },
                    )
                },
                dismissButton = {
                    ReiAnixCompactButton(
                        text = stringResource(R.string.locale_cancel),
                        onClick = { pendingSourceRemoval = null },
                    )
                },
            )
        }

    }
}

@Composable
private fun OrganizeSourcesAndScanPanel(
    state: ReiAnixLibraryUiState,
    isRefreshing: Boolean,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val localeResources = LocalContext.current.resources
    val sources = state.storage.configuredSources
    val availableEpisodes = state.animes.sumOf { it.availableContentCount }
    val scanStatus = organizeScanStatus(state)

    Surface(
        modifier = modifier,
        shape = androidx.compose.ui.graphics.RectangleShape,
        color = reiAnixScreenBackground(),
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            modifier = Modifier.padding(ReiAnixTokens.Spacing.md),
            verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.more_sources),
                        style = ReiAnixTokens.TypographyTokens.itemTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.polish_folders_count, sources.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    onClick = onAddFolder,
                    enabled = !state.storage.safSelectionPending,
                    shape = ReiAnixTokens.Shapes.button,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.semantics {
                        contentDescription = localeResources.getString(R.string.extra_storage_add)
                        role = Role.Button
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = ReiAnixTokens.Spacing.md,
                            vertical = ReiAnixTokens.Spacing.sm,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null)
                        Text(stringResource(R.string.extra_storage_add), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Surface(
                shape = androidx.compose.ui.graphics.RectangleShape,
                color = reiAnixScreenBackground(),
        contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                Row(
                    modifier = Modifier.padding(ReiAnixTokens.Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                ) {
                    val icon = when (scanStatus.tone) {
                        ReiAnixBadgeTone.Success -> Icons.Filled.CheckCircle
                        ReiAnixBadgeTone.Error, ReiAnixBadgeTone.Warning -> Icons.Filled.Warning
                        else -> Icons.Filled.Info
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = when (scanStatus.tone) {
                            ReiAnixBadgeTone.Success -> ReiAnixTokens.Colors.success
                            ReiAnixBadgeTone.Error -> MaterialTheme.colorScheme.error
                            ReiAnixBadgeTone.Warning -> ReiAnixTokens.Colors.warning
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = scanStatus.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = pluralStringResource(R.plurals.common_anime_count, state.animes.size, state.animes.size) + " • " + stringResource(R.string.polish_video_count, availableEpisodes) + if (isRefreshing) " • " + stringResource(R.string.polish_updating) else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ReiAnixBadge(text = scanStatus.badge, tone = scanStatus.tone)
                }
            }

            HorizontalDivider(
                thickness = ReiAnixTokens.Dimensions.dividerHeight,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
            )

            if (sources.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = ReiAnixTokens.Dimensions.organizeFilterMaxHeight),
                    verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
                    contentPadding = PaddingValues(vertical = ReiAnixTokens.Spacing.xs),
                ) {
                    sources.forEach { source ->
                        item(
                            key = source.stableKey,
                            contentType = "organize-source-row",
                        ) {
                            val sourceState = state.storage.sourceState(source)
                            OrganizeSourceRow(
                                sourceName = sourceDisplayName(source.name, source.reference),
                                location = source.reference,
                                stateLabel = organizeSourceStateLabel(sourceState),
                                stateTone = organizeSourceStateTone(sourceState),
                                available = sourceState in setOf("available", "granted", "full"),
                                removeEnabled = !state.scanInProgress &&
                                    !state.storage.safSelectionPending &&
                                    !state.lastCommandAction.equals("remove_saf", ignoreCase = true),
                                onReauthorize = onAddFolder,
                                onRemove = { onRemoveFolder(source.reference) },
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.more_source_add_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class OrganizeScanStatus(
    val label: String,
    val badge: String,
    val tone: ReiAnixBadgeTone,
)

@Composable
private fun organizeScanStatus(state: ReiAnixLibraryUiState): OrganizeScanStatus {
    val configuredSourcesHaveLostAccess = state.storage.configuredSources.any {
        state.storage.sourceState(it) in setOf("revoked", "unavailable", "error")
    }
    if (configuredSourcesHaveLostAccess && !state.sourceAvailable) {
        return OrganizeScanStatus(stringResource(R.string.polish_permission), stringResource(R.string.polish_attention), ReiAnixBadgeTone.Warning)
    }
    if (state.scanInProgress) {
        return OrganizeScanStatus(stringResource(R.string.polish_processing), stringResource(R.string.polish_active), ReiAnixBadgeTone.Info)
    }
    return when (state.scanState.uppercase()) {
        "COMPLETED", "EMPTY_COMPLETE" ->
            OrganizeScanStatus(stringResource(R.string.flow_finished), "OK", ReiAnixBadgeTone.Success)
        "PARTIAL" ->
            OrganizeScanStatus(stringResource(R.string.polish_partial_done), stringResource(R.string.polish_partial), ReiAnixBadgeTone.Warning)
        "FAILED", "ERROR" ->
            OrganizeScanStatus(stringResource(R.string.polish_error), stringResource(R.string.polish_error), ReiAnixBadgeTone.Error)
        "CANCELLED" ->
            OrganizeScanStatus(stringResource(R.string.flow_cancelled), stringResource(R.string.flow_cancelled), ReiAnixBadgeTone.Warning)
        else ->
            OrganizeScanStatus(stringResource(R.string.polish_waiting), stringResource(R.string.polish_ready), ReiAnixBadgeTone.Info)
    }
}

@Composable
private fun OrganizeSourceRow(
    sourceName: String,
    location: String,
    stateLabel: String,
    stateTone: ReiAnixBadgeTone,
    available: Boolean,
    removeEnabled: Boolean,
    onReauthorize: () -> Unit,
    onRemove: () -> Unit,
) {
    val localeResources = LocalContext.current.resources
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = ReiAnixTokens.Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        ) {
            Icon(
                imageVector = if (available) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (available) ReiAnixTokens.Colors.success else ReiAnixTokens.Colors.warning,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sourceName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!location.startsWith("content://", ignoreCase = true) && location.isNotBlank()) {
                    Text(
                        text = location,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (!available) {
                    Text(
                        text = stringResource(R.string.more_folder_no_access),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
            ReiAnixBadge(text = stateLabel, tone = stateTone)
            IconButton(
                onClick = onReauthorize,
                modifier = Modifier.semantics {
                    contentDescription = if (available) localeResources.getString(R.string.polish_another_folder) else localeResources.getString(R.string.polish_reauthorize, sourceName)
                },
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
            }
            IconButton(
                onClick = onRemove,
                enabled = removeEnabled,
                modifier = Modifier.semantics {
                    contentDescription = localeResources.getString(R.string.polish_remove_named, sourceName)
                },
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null)
            }
        }
        HorizontalDivider(
            thickness = ReiAnixTokens.Dimensions.dividerHeight,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun sourceDisplayName(name: String, reference: String): String {
    val normalized = name.trim()
    if (
        normalized.isNotEmpty() &&
        !normalized.startsWith("content://", ignoreCase = true) &&
        !normalized.startsWith("file://", ignoreCase = true)
    ) return normalized
    val fallback = Uri.decode(reference.substringAfterLast('/')).trim()
    return fallback.ifBlank { stringResource(R.string.storage_library_folder) }
}

@Composable
private fun organizeSourceStateLabel(state: String): String = when (state.lowercase()) {
    "available", "granted", "full" -> stringResource(R.string.final_access_granted)
    "partial" -> stringResource(R.string.final_access_partial)
    "revoked" -> stringResource(R.string.polish_permission)
    "unavailable", "error" -> stringResource(R.string.ui_unavailable)
    else -> stringResource(R.string.polish_checking)
}

private fun organizeSourceStateTone(state: String): ReiAnixBadgeTone = when (state.lowercase()) {
    "available", "granted", "full" -> ReiAnixBadgeTone.Success
    "partial", "revoked", "unavailable", "error" -> ReiAnixBadgeTone.Warning
    else -> ReiAnixBadgeTone.Info
}

@Composable
private fun OrganizeTopBar(
    sourceAvailable: Boolean,
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onOpenStorageAccess: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val localeResources = LocalContext.current.resources
    ReiAnixTopBar(
        title = stringResource(R.string.more_organize),
        navigationIcon = Icons.Filled.ArrowBack,
        navigationContentDescription = stringResource(R.string.ui_back),
        onNavigationClick = onBack,
        actions = {
            ReiAnixIconActionButton(
                icon = Icons.Filled.Info,
                contentDescription = stringResource(R.string.polish_manage_access),
                onClick = onOpenStorageAccess,
            )
            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.semantics {
                    contentDescription = if (isRefreshing) {
                        localeResources.getString(R.string.polish_refreshing_library)
                    } else {
                        localeResources.getString(R.string.extra_refresh_library)
                    }
                },
            ) {
                if (isRefreshing) {
                    com.reianix.reianix_local.ui.ReiAnixLoadingIndicator()
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                }
            }
            ReiAnixIconActionButton(
                icon = Icons.Filled.Settings,
                contentDescription = stringResource(R.string.polish_open_settings),
                onClick = onOpenSettings,
            )
        },
    )
}

@Composable
private fun OrganizeOverview(
    state: ReiAnixLibraryUiState,
    categories: List<ReiAnixOrganizeCategory>,
    genres: List<ReiAnixGenreUiModel>,
    isRefreshing: Boolean,
    onOpenCollection: (String) -> Unit,
    modifier: Modifier = Modifier,
    statusMessage: String?,
) {
    val localeResources = LocalContext.current.resources
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            vertical = ReiAnixTokens.Spacing.md,
        ),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.lg),
    ) {
        if (state.scanInProgress) {
            item(key = "scan-status") {
                ReiAnixScannerInProgressState(
                    scanState = state.scanState,
                    compact = true,
                )
            }
        } else if (state.scanState.equals("COMPLETED", ignoreCase = true)) {
            item(key = "scan-completed") {
                OrganizeStatusBanner(
                    icon = Icons.Filled.CheckCircle,
                    message = stringResource(R.string.more_refresh_done),
                    tone = ReiAnixBadgeTone.Success,
                )
            }
        } else if (state.scanState.equals("PARTIAL", ignoreCase = true)) {
            item(key = "scan-partial") {
                OrganizeStatusBanner(
                    icon = Icons.Filled.Warning,
                    message = stringResource(R.string.more_refresh_partial_desc),
                    tone = ReiAnixBadgeTone.Warning,
                )
            }
        } else if (state.scanState.equals("FAILED", ignoreCase = true)) {
            item(key = "scan-failed") {
                OrganizeStatusBanner(
                    icon = Icons.Filled.Warning,
                    message = state.lastCommandError ?: stringResource(R.string.polish_refresh_failed),
                    tone = ReiAnixBadgeTone.Error,
                )
            }
        }

        statusMessage?.takeIf { it.isNotBlank() }?.let { message ->
            item(key = "command-error") {
                OrganizeStatusBanner(
                    icon = Icons.Filled.Warning,
                    message = message,
                    tone = ReiAnixBadgeTone.Error,
                )
            }
        }

        item(key = "categories-title") {
            OrganizeSectionHeader(
                title = stringResource(R.string.more_categories),
                subtitle = stringResource(R.string.polish_catalog_states),
                icon = Icons.Filled.Settings,
            )
        }

        item(key = "categories-row") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                contentPadding = PaddingValues(horizontal = ReiAnixTokens.Spacing.sm),
            ) {
                items(
                    items = categories,
                    key = { "category:" + it.label },
                    contentType = { "organize-category" },
                ) { category ->
                    OrganizeCategoryCard(
                        category = category,
                        onClick = { onOpenCollection(category.label) },
                    )
                }
            }
        }

        if (genres.isNotEmpty()) {
            item(key = "genres-title") {
                OrganizeSectionHeader(
                    title = stringResource(R.string.ui_genres),
                    subtitle = stringResource(R.string.polish_catalog_groups),
                    icon = Icons.Filled.Info,
                )
            }
            item(key = "genres-row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                    contentPadding = PaddingValues(end = ReiAnixTokens.Spacing.sm),
                ) {
                    items(
                        items = genres,
                        key = { "genre:" + it.stableKey },
                        contentType = { "organize-genre" },
                    ) { genre ->
                        val genreLabel = localizedGenreLabel(genre.name)
                        Surface(
                            modifier = Modifier
                                .width(ReiAnixTokens.Dimensions.organizeGenreCardWidth)
                                .semantics {
                                    contentDescription = localeResources.getString(R.string.polish_genre_named, genreLabel)
                                },
                            shape = ReiAnixTokens.Shapes.card,
                            color = reiAnixContentBackground(MaterialTheme.colorScheme.surfaceContainer),
        contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = { onOpenCollection(genre.stableKey) },
                        ) {
                            Column(
                                modifier = Modifier.padding(ReiAnixTokens.Spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
                            ) {
                                Text(
                                    text = genreLabel,
                                    style = ReiAnixTokens.TypographyTokens.itemTitle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.more_filter_library),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "overview-total") {
            Surface(
                shape = ReiAnixTokens.Shapes.large,
                color = reiAnixContentBackground(MaterialTheme.colorScheme.surfaceContainer),
        contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(ReiAnixTokens.Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.more_local_catalog),
                            style = ReiAnixTokens.TypographyTokens.itemTitle,
                        )
                        Text(
                            text = categories
                                .firstOrNull { it.label == ReiAnixOrganizeFilters.DEFAULT_STATE }
                                ?.let { stringResource(R.string.polish_available_anime, it.count) }
                                ?: stringResource(R.string.polish_catalog_loaded),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ReiAnixBadge(
                        text = if (isRefreshing) stringResource(R.string.polish_updating) else stringResource(R.string.polish_ready),
                        tone = if (isRefreshing) ReiAnixBadgeTone.Info else ReiAnixBadgeTone.Success,
                    )
                }
            }
        }
    }
}

@Composable
private fun OrganizeCollectionContent(
    state: ReiAnixLibraryUiState,
    filters: ReiAnixOrganizeFilters,
    visibleAnimes: List<ReiAnixAnimeUiModel>,
    genres: List<ReiAnixGenreUiModel>,
    isRefreshing: Boolean,
    onQueryChange: (String) -> Unit,
    onStateSelected: (String) -> Unit,
    onGenreSelected: (String?) -> Unit,
    onSortSelected: (String) -> Unit,
    onClearFilters: () -> Unit,
    onOpenOverview: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    showCatalogError: String?,
) {
    val localeResources = LocalContext.current.resources
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    var genreMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = LocalReiAnixResponsiveMetrics.current.libraryGridMinWidth("medium")),
        state = gridState,
        modifier = modifier
            .reiAnixScreenWidth(LocalReiAnixResponsiveMetrics.current)
            .fillMaxWidth()
            .imePadding(),
        contentPadding = PaddingValues(
            horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
            vertical = ReiAnixTokens.Spacing.sm,
        ),
        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.lg),
    ) {
        item(
            key = "organize-search",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
            ) {
                ReiAnixSearchField(
                    value = filters.query,
                    onValueChange = onQueryChange,
                    accessibilityLabel = stringResource(R.string.polish_search_organize),
                    placeholder = {
                        Text(stringResource(R.string.more_organize_search))
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (filters.query.isNotBlank()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.semantics {
                                    contentDescription = localeResources.getString(R.string.ui_clear_query)
                                },
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = null)
                            }
                        }
                    },
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
                    contentPadding = PaddingValues(end = ReiAnixTokens.Spacing.sm),
                ) {
                    items(
                        items = ReiAnixOrganizeFilters.states,
                        key = { "state:" + it },
                        contentType = { "organize-state-chip" },
                    ) { stateLabel ->
                        val displayLabel = localizedUiLabel(stateLabel)
                        ReiAnixChip(
                            text = displayLabel,
                            selected = stateLabel == filters.state,
                            onClick = { onStateSelected(stateLabel) },
                            modifier = Modifier.semantics {
                                contentDescription = localeResources.getString(R.string.common_filter, displayLabel)
                            },
                        )
                    }
                }
            }
        }

        item(
            key = "organize-filter-row",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReiAnixChip(
                    text = stringResource(R.string.more_overview),
                    onClick = onOpenOverview,
                    modifier = Modifier.semantics {
                        contentDescription = localeResources.getString(R.string.polish_back_overview)
                    },
                )
                Box {
                    ReiAnixChip(
                        text = filters.genreKey?.let { key ->
                            genres.firstOrNull { it.stableKey == key }?.name?.let { localizedGenreLabel(it) } ?: stringResource(R.string.common_genre)
                        } ?: stringResource(R.string.common_genre),
                        selected = filters.genreKey != null,
                        onClick = { genreMenuExpanded = true },
                        modifier = Modifier.semantics {
                            contentDescription = localeResources.getString(R.string.polish_select_genre)
                        },
                    )
                    DropdownMenu(
                        expanded = genreMenuExpanded,
                        onDismissRequest = { genreMenuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.more_all_m)) },
                            onClick = {
                                genreMenuExpanded = false
                                onGenreSelected(null)
                            },
                        )
                        genres.forEach { genre ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        localizedGenreLabel(genre.name),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                onClick = {
                                    genreMenuExpanded = false
                                    onGenreSelected(genre.stableKey)
                                },
                            )
                        }
                    }
                }

                Box {
                    val sortLabel = localizedUiLabel(filters.sort)
                    ReiAnixChip(
                        text = sortLabel,
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.semantics {
                            contentDescription = localeResources.getString(R.string.polish_sort_current, sortLabel)
                        },
                    )
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        com.reianix.reianix_local.ui.library.ReiAnixLibrarySort.OPTIONS.forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(localizedUiLabel(sort.label)) },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSortSelected(sort.label)
                                },
                            )
                        }
                    }
                }

                if (
                    filters.query.isNotBlank() ||
                    filters.state != ReiAnixOrganizeFilters.DEFAULT_STATE ||
                    filters.genreKey != null ||
                    filters.sort != ReiAnixOrganizeFilters.DEFAULT_SORT
                ) {
                    ReiAnixChip(
                        text = stringResource(R.string.ui_clear),
                        onClick = onClearFilters,
                    )
                }
            }
        }

        if (state.scanInProgress) {
            item(
                key = "organize-scan",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                ReiAnixScannerInProgressState(
                    scanState = state.scanState,
                    compact = true,
                )
            }
        } else if (state.scanState.equals("PARTIAL", ignoreCase = true)) {
            item(
                key = "organize-partial",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                OrganizeStatusBanner(
                    icon = Icons.Filled.Warning,
                    message = stringResource(R.string.more_refresh_partial),
                    tone = ReiAnixBadgeTone.Warning,
                )
            }
        } else if (state.scanState.equals("FAILED", ignoreCase = true)) {
            item(
                key = "organize-scan-error",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                OrganizeStatusBanner(
                    icon = Icons.Filled.Warning,
                    message = state.lastCommandError ?: stringResource(R.string.polish_refresh_failed),
                    tone = ReiAnixBadgeTone.Error,
                )
            }
        }

        item(
            key = "organize-summary",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            val selectedGenreName = filters.genreKey
                ?.let { key -> genres.firstOrNull { it.stableKey == key }?.name?.let { localizedGenreLabel(it) } }
            val resultLabel = stringResource(R.string.polish_result_count, visibleAnimes.size)
            val selectedStateLabel = filters.state.takeIf { it != ReiAnixOrganizeFilters.DEFAULT_STATE }?.let { localizedUiLabel(it) }
            val selectedSortLabel = filters.sort.takeIf { it != ReiAnixOrganizeFilters.DEFAULT_SORT }?.let { localizedUiLabel(it) }
            Text(
                text = listOfNotNull(resultLabel, selectedStateLabel, selectedGenreName, selectedSortLabel).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics {
                    contentDescription = localeResources.getString(R.string.polish_summary)
                },
            )
        }

        if (showCatalogError?.isNotBlank() == true) {
            item(
                key = "organize-error",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                OrganizeStatusBanner(
                    icon = Icons.Filled.Warning,
                    message = showCatalogError,
                    tone = ReiAnixBadgeTone.Error,
                )
            }
        }

        if (visibleAnimes.isEmpty()) {
            item(
                key = "organize-filter-empty",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                ReiAnixEmptyState(
                    title = stringResource(R.string.more_no_filter_match),
                    message = stringResource(R.string.more_no_filter_match_desc),
                    actionLabel = stringResource(R.string.ui_clear_filters),
                    onAction = onClearFilters,
                    icon = Icons.Filled.Search,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            items(
                items = visibleAnimes,
                key = { it.stableKey },
                contentType = { "organize-anime-card" },
            ) { anime ->
                ReiAnixAnimeCard(
                    anime = anime,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenDetails(anime.id) },
                    maxDimensionPx = 320,
                )
            }
        }
    }
}

@Composable
private fun EmptyOrganizeContent(
    onOpenStorageAccess: () -> Unit,
    onAddFolder: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(LocalReiAnixResponsiveMetrics.current.horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
    ) {
        ReiAnixEmptyLibraryState(
            title = stringResource(R.string.more_catalog_empty),
            message = stringResource(R.string.more_catalog_empty_desc),
            actionLabel = stringResource(R.string.flow_select_folder),
            onAction = onAddFolder,
            modifier = Modifier.weight(1f),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        ) {
            EmptyAction(
                label = stringResource(R.string.extra_storage_add),
                onClick = onAddFolder,
                icon = Icons.Filled.Info,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = ReiAnixTokens.Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        ) {
            EmptyAction(
                label = stringResource(R.string.more_refresh),
                onClick = onRefresh,
                icon = Icons.Filled.Refresh,
                modifier = Modifier.weight(1f),
            )
            EmptyAction(
                label = stringResource(R.string.settings_title),
                onClick = onOpenSettings,
                icon = Icons.Filled.Settings,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun EmptyAction(
    label: String,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .heightIn(min = ReiAnixTokens.Dimensions.touchTarget)
            .semantics {
                contentDescription = label
                role = Role.Button
            },
        onClick = onClick,
        shape = ReiAnixTokens.Shapes.button,
        color = reiAnixContentBackground(MaterialTheme.colorScheme.surfaceContainer),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ReiAnixTokens.Spacing.md),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(ReiAnixTokens.Spacing.xs))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OrganizeCategoryCard(
    category: ReiAnixOrganizeCategory,
    onClick: () -> Unit,
) {
    val categoryLabel = localizedUiLabel(category.label)
    val categoryCount = pluralStringResource(R.plurals.common_anime_count, category.count, category.count)
    Surface(
        modifier = Modifier
            .width(ReiAnixTokens.Dimensions.organizeCategoryCardWidth)
            .semantics {
                contentDescription = "$categoryLabel: $categoryCount"
                role = Role.Button
            },
        onClick = onClick,
        shape = ReiAnixTokens.Shapes.card,
        color = reiAnixContentBackground(MaterialTheme.colorScheme.surfaceContainer),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(ReiAnixTokens.Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
        ) {
            Text(
                text = categoryLabel,
                style = ReiAnixTokens.TypographyTokens.itemTitle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = categoryCount,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OrganizeSectionHeader(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = ReiAnixTokens.TypographyTokens.sectionTitle,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OrganizeStatusBanner(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
    tone: ReiAnixBadgeTone,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ReiAnixTokens.Shapes.large,
        color = when (tone) {
            ReiAnixBadgeTone.Error -> MaterialTheme.colorScheme.errorContainer
            ReiAnixBadgeTone.Warning -> MaterialTheme.colorScheme.surfaceVariant
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
    ) {
        Row(
            modifier = Modifier.padding(ReiAnixTokens.Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = when (tone) {
                    ReiAnixBadgeTone.Error -> MaterialTheme.colorScheme.onErrorContainer
                    ReiAnixBadgeTone.Warning -> ReiAnixTokens.Colors.warning
                    ReiAnixBadgeTone.Success -> ReiAnixTokens.Colors.success
                    else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium),
            )
            Text(
                message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
