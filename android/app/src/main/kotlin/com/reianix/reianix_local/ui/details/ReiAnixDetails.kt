package com.reianix.reianix_local.ui.details

import androidx.activity.compose.BackHandler
import android.text.format.Formatter.formatShortFileSize

import com.reianix.reianix_local.ui.artwork.ObserveCoverViewport

import com.reianix.reianix_local.ui.motion.posterMotion
import androidx.compose.ui.graphics.graphicsLayer
import com.reianix.reianix_local.ui.localizedUiLabel
import com.reianix.reianix_local.ui.localizedGenreLabel
import com.reianix.reianix_local.ui.localizedEpisodeCount

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource

import com.reianix.reianix_local.data.organize.ReiAnixGenreNames

import com.reianix.reianix_local.data.tracemoe.ReiAnixTraceMoeConsent
import com.reianix.reianix_local.ui.privacy.TraceMoeConsentDialog

import com.reianix.reianix_local.ui.motion.reiAnixScreenFade
import com.reianix.reianix_local.ui.theme.reiAnixContentBackground
import com.reianix.reianix_local.ui.theme.reiAnixLandscapeSafeSides

import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import com.reianix.reianix_local.ui.motion.ReiAnixAnimatedMenu as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel as composeViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.reianix.reianix_local.ui.ReiAnixBadge
import com.reianix.reianix_local.ui.ReiAnixBadgeTone
import com.reianix.reianix_local.ui.ReiAnixCompactButton
import com.reianix.reianix_local.ui.ReiAnixChip
import com.reianix.reianix_local.ui.ReiAnixEmptyLibraryState
import com.reianix.reianix_local.ui.ReiAnixEmptyState
import com.reianix.reianix_local.ui.ReiAnixEpisodeCard
import com.reianix.reianix_local.ui.ReiAnixIconActionButton
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.ReiAnixPrimaryButton
import com.reianix.reianix_local.ui.ReiAnixProgressIndicator
import com.reianix.reianix_local.ui.formatDurationLabel
import com.reianix.reianix_local.ui.ReiAnixRecoverableErrorState
import com.reianix.reianix_local.ui.ReiAnixSecondaryButton
import com.reianix.reianix_local.ui.ReiAnixSourceUnavailableState
import com.reianix.reianix_local.ui.artwork.ReiAnixBackdrop
import com.reianix.reianix_local.ui.artwork.ReiAnixEpisodeThumbnail
import com.reianix.reianix_local.ui.artwork.ReiAnixPoster
import com.reianix.reianix_local.ui.model.ReiAnixLibraryUiState
import kotlinx.coroutines.flow.StateFlow
import com.reianix.reianix_local.ui.model.ReiAnixConsumptionState
import com.reianix.reianix_local.ui.model.presentationStateLabelRes
import com.reianix.reianix_local.ui.model.ReiAnixDetailsAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixDetailsLoadStatus
import com.reianix.reianix_local.ui.model.ReiAnixDetailsUiState
import com.reianix.reianix_local.ui.model.ReiAnixDetailsUiStateProjection
import com.reianix.reianix_local.ui.model.ReiAnixEpisodeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixMediaKind
import com.reianix.reianix_local.ui.model.ReiAnixSeasonUiModel
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import com.reianix.reianix_local.ui.navigation.isActiveDetailsDestination
import com.reianix.reianix_local.ui.player.rememberEpisodeLauncher
import com.reianix.reianix_local.ui.navigation.navigateToDetails
import com.reianix.reianix_local.ui.theme.reiAnixBaseColorScheme
import com.reianix.reianix_local.ui.theme.reiAnixPrimaryButtonColor
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
import com.reianix.reianix_local.ui.theme.reiAnixScreenWidth
import com.reianix.reianix_local.ui.theme.ReiAnixResponsiveRoot
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import com.reianix.reianix_local.viewmodel.ReiAnixTraceMoeIdentificationStatus
import com.reianix.reianix_local.viewmodel.ReiAnixTraceMoeIdentificationUiState
import com.reianix.reianix_local.viewmodel.ReiAnixAniListUiState
import com.reianix.reianix_local.viewmodel.ReiAnixAniListViewModel
import com.reianix.reianix_local.viewmodel.ReiAnixAniListViewModelFactory
import com.reianix.reianix_local.data.anilist.AniListAnime
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.util.Locale

@Composable
fun ReiAnixDetailsRoute(
    navController: NavHostController,
    viewModel: ReiAnixLibraryViewModel,
    animeId: String,
    origin: String,
    showThumbnails: Boolean = true,
) {
    val canonicalId = animeId.trim().toLongOrNull()

    if (canonicalId == null) {
        ReiAnixDetailsScreen(
            state = ReiAnixDetailsUiStateProjection.invalidAnimeId(),
            onBack = { navController.popBackStack() },
            onRetry = {},
            onWatch = {},
            onToggleFavorite = {},
        )
        return
    }

    val detailsStateFlow = remember(viewModel, canonicalId) {
        viewModel.detailsState(canonicalId)
    }
    // The underlying catalog is already in memory when returning from the player.
    // Starting with a synthetic LOADING state flashes the entire Details content
    // until the asynchronous flow emits, even though the anime is available.
    val initialDetailsState = remember(viewModel, canonicalId) {
        viewModel.currentDetailsState(canonicalId)
    }
    val active = com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive.current
    val minActiveState = com.reianix.reianix_local.ui.motion.reiAnixVisibleCollectionState()
    val state by detailsStateFlow.collectAsStateWithLifecycle(
        initialValue = initialDetailsState,
        minActiveState = minActiveState,
    )
    val traceMoeFlow = remember(viewModel, canonicalId) { viewModel.traceMoeState(canonicalId) }
    val traceMoeState by traceMoeFlow.collectAsStateWithLifecycle(
        initialValue = viewModel.traceMoeIdentificationStates.value[canonicalId]
            ?: ReiAnixTraceMoeIdentificationUiState(),
        minActiveState = minActiveState,
    )
    val aniListViewModel: ReiAnixAniListViewModel = composeViewModel(
        factory = ReiAnixAniListViewModelFactory(LocalContext.current),
    )
    val aniListState by aniListViewModel.uiState.collectAsStateWithLifecycle()
    val repairContext = LocalContext.current
    LaunchedEffect(canonicalId, aniListState.repairRevision) {
        aniListViewModel.takeRepairNotice(canonicalId, aniListState.repairRevision)?.let { message ->
            android.widget.Toast.makeText(repairContext, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    var showManualAssociation by rememberSaveable(canonicalId) { mutableStateOf(false) }
    var showTraceMoeConsent by rememberSaveable(canonicalId) { mutableStateOf(false) }
    // Source revisions are projected from the canonical episode records.
    // Publishing an image for an unchanged source should not enqueue the season again.
    LaunchedEffect(canonicalId, state.status, active) {
        if (active && state.status == ReiAnixDetailsLoadStatus.READY) {
            aniListViewModel.autoMatchAniList(canonicalId)
        }
    }

    LaunchedEffect(canonicalId, state.status, state.mediaRevision, active) {
        if (active && state.status == ReiAnixDetailsLoadStatus.READY) {
            viewModel.requestMissingEpisodeThumbnails(canonicalId)
        }
    }

    LaunchedEffect(aniListState.associationRevision, active) {
        if (active && aniListState.associationRevision > 0L) viewModel.refreshDetails(canonicalId)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val playEpisode = rememberEpisodeLauncher(viewModel)
    val detailsEntryId = (lifecycleOwner as? NavBackStackEntry)?.id

    fun isForegroundDetails(): Boolean = isActiveDetailsDestination(
        detailsEntryId = detailsEntryId,
        currentEntryId = navController.currentBackStackEntry?.id,
        currentRoute = navController.currentDestination?.route,
    )



    val deletionScope = rememberCoroutineScope()
    var pendingDeleteIds by rememberSaveable(canonicalId) { mutableStateOf(emptyList<Long>()) }
    var pendingDeletePaths by rememberSaveable(canonicalId) { mutableStateOf(emptyList<String>()) }
    var deletionError by rememberSaveable(canonicalId) { mutableStateOf<String?>(null) }
    fun clearPendingDeletion() { pendingDeleteIds = emptyList(); pendingDeletePaths = emptyList() }
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val ids = pendingDeleteIds
        val pathsToConfirm = pendingDeletePaths
        if (result.resultCode == android.app.Activity.RESULT_OK && ids.isNotEmpty() && ids.size == pathsToConfirm.size) {
            deletionScope.launch {
                try {
                    viewModel.completeMediaStoreEpisodeDeletions(ids.zip(pathsToConfirm))
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) {
                    deletionError = error.message ?: repairContext.getString(R.string.final_details_confirm_delete)
                } finally { clearPendingDeletion() }
            }
        } else clearPendingDeletion()
    }

    fun launchEpisodeDeletion(items: List<Pair<Long, String>>) {
        if (!isForegroundDetails() || pendingDeleteIds.isNotEmpty() || items.isEmpty()) return
        pendingDeleteIds = items.map { it.first }
        pendingDeletePaths = items.map { it.second }
        deletionScope.launch {
            var awaitingConsent = false
            try {
                val request = viewModel.requestEpisodesDeletion(items)
                if (request.systemRequest != null) {
                    pendingDeleteIds = request.pendingMediaStoreItems.map { it.first }
                    pendingDeletePaths = request.pendingMediaStoreItems.map { it.second }
                    deleteLauncher.launch(IntentSenderRequest.Builder(request.systemRequest.intentSender).build())
                    awaitingConsent = true
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                deletionError = error.message ?: repairContext.getString(R.string.final_details_delete_failed)
            } finally { if (!awaitingConsent) clearPendingDeletion() }
        }
    }

    ReiAnixDetailsScreen(
        state = state,
        associationRevision = aniListState.associationRevision,
        showThumbnails = showThumbnails,
        onBack = {
            if (isForegroundDetails()) navController.popBackStack()
        },
        onRetry = { viewModel.refreshDetails(canonicalId) },
        onWatch = { episodeId ->
            if (isForegroundDetails()) playEpisode(episodeId, canonicalId)
        },
        onToggleFavorite = viewModel::toggleFavorite,
        recommendationLibraryState = viewModel.uiState,
        onOpenRecommendedAnime = { recommendedId ->
            if (isForegroundDetails()) navController.navigateToDetails(recommendedId.toString(), origin)
        },
        onOpenRecommendedAnimeWithMotion = { recommendedId, posterKey ->
            if (isForegroundDetails()) navController.navigateToDetails(recommendedId.toString(), origin, posterKey)
        },
        onDeleteEpisode = { id, path -> launchEpisodeDeletion(listOf(id to path)) },
        onDeleteEpisodes = ::launchEpisodeDeletion,
        onSelectSource = viewModel::selectSafTree,
        onManageAniList = { aniListViewModel.repairAniListMetadata(canonicalId) },
        onManualAniList = {
            aniListViewModel.clearAniListMessage()
            aniListViewModel.searchAniList("")
            showManualAssociation = true
        },
        aniListRepairRunning = aniListState.repairRunning,
        onTogglePinned = viewModel::toggleAnimePinnedNative,
        onSavePersonalNote = viewModel::saveAnimePersonalNoteNative,
        onSaveUserTags = viewModel::saveAnimeUserTagsNative,
        onSetEpisodeIdentification = viewModel::setEpisodeManualIdentificationNative,
        traceMoeState = traceMoeState,
        onIdentifyWithTraceMoe = { requestedId ->
            if (requestedId == canonicalId && isForegroundDetails()) {
                if (ReiAnixTraceMoeConsent.allowed(repairContext)) {
                    viewModel.identifyAnimeWithTraceMoe(canonicalId)
                } else {
                    showTraceMoeConsent = true
                }
            }
        },
        onCancelTraceMoe = viewModel::cancelTraceMoeIdentification,
    )
    deletionError?.let { message ->
        AlertDialog(
            onDismissRequest = { deletionError = null },
            title = { Text(stringResource(R.string.ui_delete_failed)) },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { deletionError = null }) { Text("OK") } },
        )
    }
    if (showTraceMoeConsent && isForegroundDetails()) {
        TraceMoeConsentDialog(
            onAuthorized = {
                showTraceMoeConsent = false
                if (isForegroundDetails()) viewModel.identifyAnimeWithTraceMoe(canonicalId)
            },
            onDismiss = { showTraceMoeConsent = false },
        )
    }
    if (showManualAssociation) {
        AniListAssociationDialog(
            state = aniListState,
            initialQuery = state.anime?.title.orEmpty(),
            onSearch = aniListViewModel::searchAniList,
            onAssociate = { remoteId -> aniListViewModel.associateAniListManually(canonicalId, remoteId) },
            onDismiss = { showManualAssociation = false },
        )
    }
}

@Composable
fun ReiAnixDetailsScreen(
    state: ReiAnixDetailsUiState,
    associationRevision: Long = 0L,
    showThumbnails: Boolean = true,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onWatch: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    recommendationLibraryState: StateFlow<ReiAnixLibraryUiState>? = null,
    onOpenRecommendedAnime: (Long) -> Unit = {},
    onOpenRecommendedAnimeWithMotion: ((Long, String) -> Unit)? = null,
    onDeleteEpisode: (Long, String) -> Unit = { _, _ -> },
    onDeleteEpisodes: (List<Pair<Long, String>>) -> Unit = {},
    onSelectSource: () -> Unit = onRetry,
    onManageAniList: () -> Unit = {},
    aniListRepairRunning: Boolean = false,
    onTogglePinned: suspend (Long) -> Boolean = { false },
    onSavePersonalNote: suspend (Long, String?) -> String? = { _, note -> note?.trim()?.takeIf { it.isNotEmpty() } },
    onSaveUserTags: suspend (Long, List<String>) -> List<String> = { _, tags -> tags },
    onSetEpisodeIdentification: suspend (Long, Int?, Double?, String, String?) -> Unit = { _, _, _, _, _ -> },
    traceMoeState: ReiAnixTraceMoeIdentificationUiState = ReiAnixTraceMoeIdentificationUiState(),
    onIdentifyWithTraceMoe: (Long) -> Unit = {},
    onCancelTraceMoe: (Long) -> Unit = {},
    onManualAniList: (() -> Unit)? = null,
) {
    ReiAnixResponsiveRoot {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(reiAnixScreenBackground())
            .then(
                if (state.status == ReiAnixDetailsLoadStatus.READY && state.anime != null) Modifier
                else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).reiAnixLandscapeSafeSides(),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state.status) {
            ReiAnixDetailsLoadStatus.LOADING -> ReiAnixDetailsLoadingContent()
            ReiAnixDetailsLoadStatus.READY -> {
                state.anime?.let { anime ->
                    ReiAnixDetailsReady(
                        anime = anime,
                        associationRevision = associationRevision,
                        showThumbnails = showThumbnails,
                        onBack = onBack,
                        onRefresh = onRetry,
                        onWatch = onWatch,
                        onToggleFavorite = onToggleFavorite,
                        recommendationLibraryState = recommendationLibraryState,
                        onOpenRecommendedAnime = onOpenRecommendedAnime,
                        onOpenRecommendedAnimeWithMotion = onOpenRecommendedAnimeWithMotion,
                        onDeleteEpisode = onDeleteEpisode,
                        onDeleteEpisodes = onDeleteEpisodes,
                        onManageAniList = onManageAniList,
                        onManualAniList = onManualAniList,
                        aniListRepairRunning = aniListRepairRunning,
                        onTogglePinned = onTogglePinned,
                        onSavePersonalNote = onSavePersonalNote,
                        onSaveUserTags = onSaveUserTags,
                        onSetEpisodeIdentification = onSetEpisodeIdentification,
                        traceMoeState = traceMoeState,
                        onIdentifyWithTraceMoe = onIdentifyWithTraceMoe,
                        onCancelTraceMoe = onCancelTraceMoe,
                    )
                } ?: ReiAnixRecoverableErrorState(
                    title = stringResource(R.string.ui_details_unavailable),
                    message = stringResource(R.string.ui_content_data_unavailable),
                    onRetry = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            ReiAnixDetailsLoadStatus.EMPTY -> ReiAnixEmptyLibraryState(
                message = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    stringResource(R.string.flow_details_folder)
                } else {
                    stringResource(R.string.flow_no_local_anime)
                },
                actionLabel = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    stringResource(R.string.flow_select_folder)
                } else {
                    stringResource(R.string.more_refresh)
                },
                onAction = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    onSelectSource
                } else {
                    onRetry
                },
                modifier = Modifier.fillMaxSize(),
            )

            ReiAnixDetailsLoadStatus.SOURCE_UNAVAILABLE -> ReiAnixSourceUnavailableState(
                title = stringResource(R.string.ui_local_unavailable),
                message = state.error ?: if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    stringResource(R.string.flow_details_folder)
                } else {
                    stringResource(R.string.flow_source_now)
                },
                actionLabel = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    stringResource(R.string.flow_select_folder)
                } else {
                    stringResource(R.string.more_refresh)
                },
                onAction = if (state.sourceState.equals("NOT_CONFIGURED", ignoreCase = true)) {
                    onSelectSource
                } else {
                    onRetry
                },
                modifier = Modifier.fillMaxSize(),
            )

            ReiAnixDetailsLoadStatus.NOT_FOUND -> ReiAnixEmptyState(
                title = stringResource(R.string.ui_content_not_found),
                message = state.error ?: stringResource(R.string.flow_content_missing),
                modifier = Modifier.fillMaxSize(),
            )

            ReiAnixDetailsLoadStatus.ERROR -> ReiAnixRecoverableErrorState(
                title = stringResource(R.string.ui_details_error),
                message = state.error ?: stringResource(R.string.more_details_load_error),
                onRetry = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    }
}

@Composable
private fun ReiAnixDetailsLoadingContent() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("details-loading"),
        contentPadding = PaddingValues(bottom = ReiAnixTokens.Spacing.xxxl),
    ) {
        item(key = "details-loading-hero", contentType = "details-loading-hero") {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ReiAnixTokens.Dimensions.detailsHeroMaxHeight)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Column(
                    modifier = Modifier.reiAnixLandscapeSafeSides().padding(
                        horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                        vertical = ReiAnixTokens.Spacing.lg,
                    ),
                    verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                ) {
                    DetailsSkeletonLine(width = 0.72f, height = ReiAnixTokens.Spacing.xxl)
                    DetailsSkeletonLine(width = 0.46f, height = ReiAnixTokens.Spacing.lg)
                    DetailsSkeletonButton(modifier = Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        repeat(6) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(ReiAnixTokens.Spacing.md))
                    DetailsSkeletonLine(width = 0.35f, height = ReiAnixTokens.Spacing.xxl)
                    DetailsSkeletonLine(width = 0.92f, height = ReiAnixTokens.Spacing.md)
                    DetailsSkeletonLine(width = 0.86f, height = ReiAnixTokens.Spacing.md)
                }
            }
        }
        item(key = "details-loading-seasons", contentType = "details-loading-seasons") {
            Column(
                modifier = Modifier.reiAnixLandscapeSafeSides().padding(
                    horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                    vertical = ReiAnixTokens.Spacing.lg,
                ),
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
            ) {
                DetailsSkeletonLine(width = 0.34f, height = ReiAnixTokens.Spacing.xxl)
                DetailsSkeletonButton(modifier = Modifier.fillMaxWidth())
                DetailsSkeletonButton(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun DetailsSkeletonLine(width: Float, height: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth(width.coerceIn(0.08f, 1f))
            .height(height)
            .clip(ReiAnixTokens.Shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

@Composable
private fun DetailsSkeletonButton(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(ReiAnixTokens.Dimensions.buttonMinHeight)
            .clip(ReiAnixTokens.Shapes.button)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

@Composable
private fun ColumnScope.ReiAnixDetailsReady(
    anime: ReiAnixDetailsAnimeUiModel,
    associationRevision: Long,
    showThumbnails: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onWatch: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    recommendationLibraryState: StateFlow<ReiAnixLibraryUiState>?,
    onOpenRecommendedAnime: (Long) -> Unit,
    onOpenRecommendedAnimeWithMotion: ((Long, String) -> Unit)?,
    onDeleteEpisode: (Long, String) -> Unit,
    onDeleteEpisodes: (List<Pair<Long, String>>) -> Unit,
    onManageAniList: () -> Unit,
    onManualAniList: (() -> Unit)?,
    aniListRepairRunning: Boolean,
    onTogglePinned: suspend (Long) -> Boolean,
    onSavePersonalNote: suspend (Long, String?) -> String?,
    onSaveUserTags: suspend (Long, List<String>) -> List<String>,
    onSetEpisodeIdentification: suspend (Long, Int?, Double?, String, String?) -> Unit,
    traceMoeState: ReiAnixTraceMoeIdentificationUiState,
    onIdentifyWithTraceMoe: (Long) -> Unit,
    onCancelTraceMoe: (Long) -> Unit,
) {
    val firstSeasonKey = anime.seasons.firstOrNull()?.stableKey
    var savedSeasonKey by rememberSaveable(anime.id) {
        mutableStateOf(firstSeasonKey)
    }
    val selectedSeasonKey = savedSeasonKey
        ?.takeIf { key -> anime.seasons.any { it.stableKey == key } }
        ?: firstSeasonKey
    val selectedSeason = anime.seasons.firstOrNull { it.stableKey == selectedSeasonKey }
        ?: anime.seasons.firstOrNull()

    val regularEpisodes = remember(anime.seasons) {
        anime.seasons.flatMap { it.episodes }
    }
    val currentEpisode = anime.playbackTargetEpisode
        ?.takeIf { it.consumptionState == ReiAnixConsumptionState.IN_PROGRESS }
    val nextEpisode = remember(anime.seasons, currentEpisode?.id, anime.playbackTargetEpisode?.id) {
        currentEpisode?.let { current ->
            val currentIndex = regularEpisodes.indexOfFirst { it.id == current.id }
            if (currentIndex >= 0) {
                regularEpisodes
                    .asSequence()
                    .drop(currentIndex + 1)
                    .firstOrNull { it.isPlayable }
            } else {
                null
            }
        } ?: anime.playbackTargetEpisode?.takeIf {
            it.isPlayable && !it.isCompleted
        }
    }

    val listState = rememberSaveable(
        anime.id,
        saver = LazyListState.Saver,
    ) {
        LazyListState()
    }
    ObserveCoverViewport(listState, com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive.current,
        scrolling = { listState.isScrollInProgress },
        keys = { listOf(anime.stableKey) })
    val coroutineScope = rememberCoroutineScope()
    val hasSeasons = anime.seasons.isNotEmpty()
    // Hero and recommendations precede the season/episode list.
    val episodeHeadingIndex = if (hasSeasons) 3 else 2
    val allEpisodeItems = remember(anime.seasons, anime.specials, anime.mediaFiles) {
        (anime.seasons.flatMap { it.episodes } + anime.specials + anime.mediaFiles).distinctBy { it.id }
    }
    val episodesById = remember(allEpisodeItems) { allEpisodeItems.associateBy { it.id } }
    fun episodeDeletionPath(episode: ReiAnixEpisodeUiModel): String? =
        (episode.media.reference ?: episode.media.uri ?: episode.media.path)
            ?.takeIf { it.isNotBlank() && episode.media.availability.name == "AVAILABLE" }
    var selectedEpisodeIds by rememberSaveable(anime.id) { mutableStateOf(emptyList<Long>()) }
    var isEpisodeSelectionActive by rememberSaveable(anime.id) { mutableStateOf(false) }
    var showBulkDeleteConfirmation by rememberSaveable(anime.id) { mutableStateOf(false) }
    val selectedDeletionItems = selectedEpisodeIds.mapNotNull { id ->
        episodesById[id]?.let { episode -> episodeDeletionPath(episode)?.let { path -> id to path } }
    }
    val selectionMode = isEpisodeSelectionActive
    val visibleSelectableEpisodeIds = remember(selectedSeason?.episodes, anime.specials, anime.mediaFiles) {
        (selectedSeason?.episodes.orEmpty() + anime.specials + anime.mediaFiles)
            .distinctBy { it.id }
            .filter { episode ->
                val path = episode.media.reference ?: episode.media.uri ?: episode.media.path
                !path.isNullOrBlank() && episode.media.availability.name == "AVAILABLE"
            }
            .map { it.id }
    }
    val allVisibleEpisodesSelected = visibleSelectableEpisodeIds.isNotEmpty() &&
        visibleSelectableEpisodeIds.all { it in selectedEpisodeIds }
    val selectedEpisodeBytes = selectedEpisodeIds.sumOf { id ->
        episodesById[id]?.fileSizeBytes?.coerceAtLeast(0L) ?: 0L
    }
    val selectedEpisodeSizeLabel = formatShortFileSize(LocalContext.current, selectedEpisodeBytes)

    fun clearEpisodeSelection() {
        selectedEpisodeIds = emptyList()
        isEpisodeSelectionActive = false
    }

    fun toggleEpisodeSelection(episodeId: Long, expectedPath: String) {
        val episode = episodesById[episodeId] ?: return
        if (episodeDeletionPath(episode) != expectedPath) return
        isEpisodeSelectionActive = true
        selectedEpisodeIds = if (episodeId in selectedEpisodeIds) {
            selectedEpisodeIds - episodeId
        } else {
            selectedEpisodeIds + episodeId
        }
    }

    BackHandler(enabled = selectionMode) {
        if (showBulkDeleteConfirmation) {
            showBulkDeleteConfirmation = false
        } else {
            clearEpisodeSelection()
        }
    }

    val selectionToolbarBottomInset = with(LocalDensity.current) {
        WindowInsets.safeDrawing.getBottom(this).toDp()
    }
    val selectionToolbarHeight = 128.dp

    fun scrollToDetailsSection(index: Int) {
        coroutineScope.launch {
            if (ReiAnixMotionPolicy.systemAnimationsEnabled()) {
                listState.animateScrollToItem(index)
            } else {
                listState.scrollToItem(index)
            }
        }
    }

    val seasonSlide = remember(anime.id) { androidx.compose.animation.core.Animatable(0f) }
    var seasonJob by remember(anime.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun selectSeason(seasonKey: String) {
        if (anime.seasons.none { it.stableKey == seasonKey }) return
        if (seasonKey == selectedSeasonKey) return
        val direction = if (anime.seasons.indexOfFirst { it.stableKey == seasonKey } >
            anime.seasons.indexOfFirst { it.stableKey == selectedSeasonKey }) 1f else -1f
        seasonJob?.cancel()
        seasonJob = coroutineScope.launch {
            val animate = ReiAnixMotionPolicy.systemAnimationsEnabled()
            if (animate) seasonSlide.animateTo(-direction, com.reianix.reianix_local.ui.motion.reiAnixPrimaryTabMotionSpec())
            savedSeasonKey = seasonKey
            seasonSlide.snapTo(if (animate) direction else 0f)
            scrollToDetailsSection(episodeHeadingIndex)
            if (animate) seasonSlide.animateTo(0f, com.reianix.reianix_local.ui.motion.reiAnixPrimaryTabMotionSpec())
        }
    }

    var cinematic by remember(anime.stableKey) { mutableStateOf<com.reianix.reianix_local.ui.artwork.CinematicArtwork?>(null) }
    val cinemaReceiver = remember(anime.stableKey) {
        { image: com.reianix.reianix_local.ui.artwork.CinematicArtwork? -> cinematic = image }
    }
    val collapseThreshold = with(LocalDensity.current) { 112.dp.roundToPx() }
    val compactHeader by remember(listState, collapseThreshold) {
        androidx.compose.runtime.derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset >= collapseThreshold
        }
    }
    val background = reiAnixScreenBackground()
    val themeBackground = MaterialTheme.colorScheme.background
    val wallpaperVisible = com.reianix.reianix_local.ui.theme.LocalReiAnixWallpaperVisible.current
    val tone by androidx.compose.animation.animateColorAsState(
        targetValue = cinematic?.tone ?: themeBackground,
        animationSpec = if (ReiAnixMotionPolicy.systemAnimationsEnabled()) androidx.compose.animation.core.tween(300) else androidx.compose.animation.core.snap(),
        label = "details artwork tone",
    )
    Box(Modifier.fillMaxWidth().weight(1f).background(background)) {
        // One shared canvas for the entire screen; the hero and the
        // recommendations must never paint competing section backgrounds.
        cinematic?.let { look ->
            androidx.compose.foundation.Image(
                bitmap = look.image, contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = if (wallpaperVisible) .10f else .16f,
            )
            val upper = androidx.compose.ui.graphics.lerp(themeBackground, tone, .18f)
            val middle = androidx.compose.ui.graphics.lerp(themeBackground, tone, .08f)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to upper.copy(alpha = if (wallpaperVisible) .18f else .86f),
                .40f to upper.copy(alpha = if (wallpaperVisible) .14f else .90f),
                .72f to middle.copy(alpha = if (wallpaperVisible) .06f else .96f),
                1f to background,
            )))
        }
        androidx.compose.runtime.CompositionLocalProvider(
            com.reianix.reianix_local.ui.artwork.LocalCinematicArtworkReceiver provides cinemaReceiver,
        ) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .reiAnixScreenWidth(LocalReiAnixResponsiveMetrics.current)
            .fillMaxWidth()
            .testTag("details-episode-list"),
        contentPadding = PaddingValues(
            bottom = if (selectionMode) {
                ReiAnixTokens.Spacing.xxxl + selectionToolbarHeight + selectionToolbarBottomInset
            } else {
                ReiAnixTokens.Spacing.xxxl
            },
        ),
    ) {
        item(
            key = "details-hero:" + anime.stableKey,
            contentType = "details-hero",
        ) {
            DetailsHero(
                scrollOffset = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 0 },
                anime = anime,
                associationRevision = associationRevision,
                onBack = onBack,
                onRefresh = onRefresh,
                onWatch = onWatch,
                onToggleFavorite = onToggleFavorite,
                onManageAniList = onManageAniList,
                onManualAniList = onManualAniList,
                aniListRepairRunning = aniListRepairRunning,
                onTogglePinned = onTogglePinned,
                onSavePersonalNote = onSavePersonalNote,
                onSaveUserTags = onSaveUserTags,
                traceMoeState = traceMoeState,
                onIdentifyWithTraceMoe = onIdentifyWithTraceMoe,
                onCancelTraceMoe = onCancelTraceMoe,
            )
        }

        // Recommendations replace Sobre/Episódios and Informações, just below playback.
        if (anime.mediaKind != ReiAnixMediaKind.VIDEO) item(
            key = "details-recommendations:" + anime.stableKey,
            contentType = "details-recommendations",
        ) {
            Box(modifier = Modifier.fillMaxWidth().reiAnixLandscapeSafeSides().testTag("details-recommendations")) {
                ReiAnixPersonalExtras(
                    animeId = anime.id,
                    libraryState = recommendationLibraryState,
                    onOpenAnime = onOpenRecommendedAnime,
                    onToggleFavorite = onToggleFavorite,
                    onOpenAnimeWithMotion = onOpenRecommendedAnimeWithMotion,
                )
            }
        }

        if (hasSeasons) {
            item(
                key = "details-seasons:" + anime.stableKey,
                contentType = "details-seasons",
            ) {
                DetailsSeasonsSection(
                    anime = anime,
                    showThumbnails = showThumbnails,
                    selectedSeason = selectedSeason,
                    selectedSeasonKey = selectedSeasonKey,
                    onSeasonSelected = ::selectSeason,
                    onViewEpisodes = {
                        scrollToDetailsSection(episodeHeadingIndex)
                    },
                )
            }
        }

        selectedSeason?.let { season ->
            item(
                key = "details-episode-heading:" + season.stableKey,
                contentType = "details-episode-heading",
            ) {
                DetailsSectionHeader(
                    title = stringResource(if (anime.mediaKind == ReiAnixMediaKind.MOVIE) R.string.flow_content else R.string.ui_episodes),
                    subtitle = episodeCountLabel(season.episodes.size),
                )
            }

            if (season.episodes.isEmpty()) {
                item(
                    key = "details-empty-season:" + season.stableKey,
                    contentType = "details-empty-season",
                ) {
                    ReiAnixEmptyState(
                        title = stringResource(R.string.ui_no_season_episodes),
                        message = stringResource(R.string.ui_no_local_season),
                        modifier = Modifier.reiAnixLandscapeSafeSides().padding(
                            horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                            vertical = ReiAnixTokens.Spacing.lg,
                        ),
                    )
                }
            }

            items(
                items = season.episodes,
                key = { episode -> episode.stableKey },
                contentType = { "details-episode" },
            ) { episode ->
                Box(Modifier.animateItem(fadeInSpec = null, placementSpec = com.reianix.reianix_local.ui.motion.reiAnixPlacementMotionSpec(), fadeOutSpec = null).graphicsLayer { translationX = size.width * seasonSlide.value }) {
                DetailsEpisodeItem(
                    episode = episode,
                    showThumbnail = showThumbnails,
                    isCurrent = episode.id == currentEpisode?.id,
                    isNext = episode.id == nextEpisode?.id,
                    onWatch = onWatch,
                    onDeleteEpisode = onDeleteEpisode,
                    selectionMode = selectionMode,
                    isSelected = episode.id in selectedEpisodeIds,
                    onToggleEpisodeSelection = ::toggleEpisodeSelection,
                    onSetEpisodeIdentification = onSetEpisodeIdentification,
                    allowEpisodeIdentification = anime.mediaKind != ReiAnixMediaKind.MOVIE && anime.mediaKind != ReiAnixMediaKind.VIDEO,
                )
                }
            }
        }

        if (anime.mediaFiles.isNotEmpty()) {
            item(
                key = "details-media-files-heading:" + anime.stableKey,
                contentType = "details-media-files-heading",
            ) {
                DetailsSectionHeader(
                    title = stringResource(when (anime.mediaKind) {
                        ReiAnixMediaKind.VIDEO -> R.string.local_video_section
                        ReiAnixMediaKind.MOVIE -> R.string.ui_movies
                        else -> R.string.flow_content
                    }),
                    subtitle = if (anime.mediaKind == ReiAnixMediaKind.VIDEO) {
                        androidx.compose.ui.res.pluralStringResource(R.plurals.local_video_count, anime.mediaFiles.size, anime.mediaFiles.size)
                    } else episodeCountLabel(anime.mediaFiles.size),
                )
            }
            items(
                items = anime.mediaFiles,
                key = { episode -> "movie:" + episode.id },
                contentType = { "details-movie" },
            ) { episode ->
                DetailsEpisodeItem(
                    episode = episode,
                    showThumbnail = showThumbnails,
                    isCurrent = episode.id == currentEpisode?.id,
                    isNext = episode.id == nextEpisode?.id,
                    onWatch = onWatch,
                    onDeleteEpisode = onDeleteEpisode,
                    selectionMode = selectionMode,
                    isSelected = episode.id in selectedEpisodeIds,
                    onToggleEpisodeSelection = ::toggleEpisodeSelection,
                    onSetEpisodeIdentification = onSetEpisodeIdentification,
                    allowEpisodeIdentification = anime.mediaKind != ReiAnixMediaKind.MOVIE && anime.mediaKind != ReiAnixMediaKind.VIDEO,
                )
            }
        }

        if (anime.specials.isNotEmpty()) {
            item(
                key = "details-specials-heading:" + anime.stableKey,
                contentType = "details-specials-heading",
            ) {
                DetailsSectionHeader(
                    title = stringResource(R.string.ui_specials),
                    subtitle = episodeCountLabel(anime.specials.size),
                )
            }
            items(
                items = anime.specials,
                key = { episode -> "special:" + episode.id },
                contentType = { "details-special" },
            ) { episode ->
                DetailsEpisodeItem(
                    episode = episode,
                    showThumbnail = showThumbnails,
                    isCurrent = episode.id == currentEpisode?.id,
                    isNext = episode.id == nextEpisode?.id,
                    onWatch = onWatch,
                    onDeleteEpisode = onDeleteEpisode,
                    selectionMode = selectionMode,
                    isSelected = episode.id in selectedEpisodeIds,
                    onToggleEpisodeSelection = ::toggleEpisodeSelection,
                    onSetEpisodeIdentification = onSetEpisodeIdentification,
                    allowEpisodeIdentification = anime.mediaKind != ReiAnixMediaKind.MOVIE && anime.mediaKind != ReiAnixMediaKind.VIDEO,
                )
            }
        }

        if (anime.seasons.isEmpty() && anime.specials.isEmpty() && anime.mediaFiles.isEmpty()) {
            item(
                key = "details-empty-episodes:" + anime.stableKey,
                contentType = "details-empty-episodes",
            ) {
                ReiAnixEmptyState(
                    title = stringResource(R.string.ui_no_local_episodes),
                    message = stringResource(R.string.ui_no_episode_files),
                    modifier = Modifier.reiAnixLandscapeSafeSides().padding(
                        horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                        vertical = ReiAnixTokens.Spacing.lg,
                    ),
                )
            }
        }
    }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = selectionMode,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            enter = androidx.compose.animation.EnterTransition.None,
            exit = androidx.compose.animation.ExitTransition.None,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 4.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.details_selected_episodes, selectedEpisodeIds.size),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(
                            onClick = {
                                selectedEpisodeIds = if (allVisibleEpisodesSelected) {
                                    selectedEpisodeIds.filterNot { it in visibleSelectableEpisodeIds }
                                } else {
                                    (selectedEpisodeIds + visibleSelectableEpisodeIds).distinct()
                                }
                            },
                            enabled = visibleSelectableEpisodeIds.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DoneAll,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(
                                        if (allVisibleEpisodesSelected) R.string.details_deselect_all
                                        else R.string.details_select_all,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        TextButton(
                            onClick = { showBulkDeleteConfirmation = true },
                            enabled = selectedDeletionItems.isNotEmpty() &&
                                selectedDeletionItems.size == selectedEpisodeIds.size,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.ui_delete),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showBulkDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showBulkDeleteConfirmation = false },
                title = { Text(stringResource(R.string.ui_delete)) },
                text = { Text(stringResource(R.string.details_bulk_delete_warning, selectedDeletionItems.size)) },
                confirmButton = {
                    TextButton(
                        enabled = selectedDeletionItems.isNotEmpty() && selectedDeletionItems.size == selectedEpisodeIds.size,
                        onClick = {
                            val itemsToDelete = selectedDeletionItems
                            showBulkDeleteConfirmation = false
                            clearEpisodeSelection()
                            if (itemsToDelete.isNotEmpty()) onDeleteEpisodes(itemsToDelete)
                        },
                    ) {
                        Text(stringResource(R.string.ui_delete), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBulkDeleteConfirmation = false }) {
                        Text(stringResource(R.string.locale_cancel))
                    }
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = compactHeader && !selectionMode,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            enter = if (selectionMode) androidx.compose.animation.EnterTransition.None
                else if (ReiAnixMotionPolicy.systemAnimationsEnabled()) androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180))
                else androidx.compose.animation.EnterTransition.None,
            exit = if (selectionMode) androidx.compose.animation.ExitTransition.None
                else if (ReiAnixMotionPolicy.systemAnimationsEnabled()) androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
                else androidx.compose.animation.ExitTransition.None,
        ) {
            ReiAnixTopBar(
                title = anime.title,
                modifier = Modifier.background(background.copy(alpha = .97f))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
                navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                navigationContentDescription = stringResource(R.string.ui_back),
                onNavigationClick = onBack,
            )
        }
    }
}

/** Direct pin action; persistence and the in-flight guard remain owned by the caller. */
@Composable
internal fun DetailsPinAction(
    pinned: Boolean,
    pinEnabled: Boolean,
    onTogglePinned: () -> Unit,
) {
    val pinStateLabel = stringResource(if (pinned) R.string.final_details_pinned else R.string.final_details_unpinned)
    IconButton(
        onClick = onTogglePinned,
        enabled = pinEnabled,
        modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget)
            .testTag("details-pin").semantics {
                selected = pinned
                stateDescription = pinStateLabel
            },
    ) {
        Icon(
            imageVector = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
            contentDescription = stringResource(if (pinned) R.string.flow_unpin else R.string.flow_pin),
            modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium),
            tint = if (!pinEnabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                else if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Independent manual lookup; the existing automatic repair remains unchanged. */
@Composable
internal fun DetailsManualAniListAction(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget).testTag("details-manual-anilist"),
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = stringResource(R.string.ui_associate_search),
            modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** One tap triggers the explicit repair; no intermediate menu or dialog. */
@Composable
internal fun DetailsAniListAction(
    running: Boolean,
    onRepair: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ReiAnixDetailsQuickAction(
        label = if (running) stringResource(R.string.flow_checking) else "AniList",
        icon = ReiAnixDetailsShortcutIcons.AniList,
        onClick = onRepair,
        enabled = !running,
        modifier = modifier.semantics {
            stateDescription = if (running) "Verificando capa e metadados" else "Verificar capa e metadados"
        },
    )
}

/** Keep at least 10 dp between shortcuts, distributing spare width evenly when they fit. */
private object DetailsShortcutArrangement : Arrangement.Horizontal {
    override val spacing: Dp = 10.dp

    override fun Density.arrange(
        totalSize: Int,
        sizes: IntArray,
        layoutDirection: LayoutDirection,
        outPositions: IntArray,
    ) {
        with(Arrangement.SpaceBetween) {
            arrange(totalSize, sizes, layoutDirection, outPositions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsHero(
    scrollOffset: () -> Int,
    anime: ReiAnixDetailsAnimeUiModel,
    associationRevision: Long,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onWatch: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onManageAniList: () -> Unit,
    onManualAniList: (() -> Unit)?,
    aniListRepairRunning: Boolean,
    onTogglePinned: suspend (Long) -> Boolean,
    onSavePersonalNote: suspend (Long, String?) -> String?,
    onSaveUserTags: suspend (Long, List<String>) -> List<String>,
    traceMoeState: ReiAnixTraceMoeIdentificationUiState,
    onIdentifyWithTraceMoe: (Long) -> Unit,
    onCancelTraceMoe: (Long) -> Unit,
) {
    val context = LocalContext.current
    val favoriteStateLabel = stringResource(if (anime.favorite) R.string.final_details_favorite else R.string.final_details_not_favorite)
    var pinSaving by remember(anime.id) { mutableStateOf(false) }
    var showNoteEditor by rememberSaveable(anime.id) { mutableStateOf(false) }
    var actionError by rememberSaveable(anime.id) { mutableStateOf<String?>(null) }
    var showTagsEditor by rememberSaveable(anime.id) { mutableStateOf(false) }
    var tagsDraft by rememberSaveable(anime.id) { mutableStateOf(anime.userTags.joinToString(", ")) }
    var tagsSaving by rememberSaveable(anime.id) { mutableStateOf(false) }
    var tagsError by rememberSaveable(anime.id) { mutableStateOf<String?>(null) }
    val actionScope = rememberCoroutineScope()
    val responsive = LocalReiAnixResponsiveMetrics.current
    val heroHeight = responsive.detailsHeroHeight()
    val posterOverlap = responsive.detailsPosterOverlap()
    val backdropPath = anime.artwork?.backdropLocalPath?.takeIf { it.isNotBlank() }
    val posterPath = anime.artwork?.localPath?.takeIf { it.isNotBlank() }
    val target = anime.playbackTargetEpisode

    val localizedStatus = anime.status?.trim()?.takeIf { it.isNotBlank() }?.let { statusLabel(it) }
    val localizedFormat = anime.format?.trim()?.takeIf { it.isNotBlank() }?.let { formatLabel(it) }
    val localEpisodeLabel = if (anime.mediaKind == ReiAnixMediaKind.VIDEO) {
        val label = stringResource(R.string.local_video_label)
        val duration = (target ?: anime.mediaFiles.firstOrNull())?.durationSeconds
            ?.takeIf { it.isFinite() && it > 0.0 }?.let(::formatDurationLabel)
        listOfNotNull(label, duration).joinToString(" • ")
    } else anime.episodeCount?.takeIf { it > 0 }?.let { stringResource(R.string.final_details_local_label, localizedEpisodeCount(it)) }
    val scoreLabel = anime.score?.let { stringResource(R.string.final_details_score, formatScore(it)) }
    val durationLabel = anime.durationMinutes?.takeIf { it > 0 }?.let { stringResource(R.string.final_details_duration, it) }
    // Keep the metadata vertically organized in compact, related lines.
    // No fields are discarded to force the information into the poster height.
    val metadataRows = listOf(
        listOfNotNull(anime.year?.toString(), localizedFormat, localizedStatus),
        listOfNotNull(localEpisodeLabel, durationLabel, scoreLabel),
    ).map { it.joinToString(" • ") }.filter { it.isNotBlank() }

    // Full-width action row below the poster and metadata at every window size.
    val traceRunning = traceMoeState.status == ReiAnixTraceMoeIdentificationStatus.RUNNING
    val traceDescription = when (traceMoeState.status) {
        ReiAnixTraceMoeIdentificationStatus.RUNNING -> stringResource(R.string.final_details_cancel_id)
        ReiAnixTraceMoeIdentificationStatus.IDLE -> stringResource(R.string.final_details_identify)
        ReiAnixTraceMoeIdentificationStatus.SUCCESS -> stringResource(R.string.final_details_identify_again)
        else -> stringResource(R.string.ui_retry)
    }
    val playbackLabel = if (target?.isPlayable == true) localizedUiLabel(target.playbackActionLabel)
        else stringResource(R.string.flow_playback_unavailable)
    val playbackActions: @Composable () -> Unit = {
        val playable = target?.isPlayable == true
        Column(
            modifier = Modifier.fillMaxWidth().testTag("details-playback-actions"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val playShape = RoundedCornerShape(10.dp)
            val playContentColor = if (playable) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("details-play-action")
                    .detailsButtonInteraction(playShape, playable) {
                        target?.takeIf { it.isPlayable }?.let { onWatch(it.id) }
                    }
                    .background(reiAnixPrimaryButtonColor(enabled = playable), playShape)
                    .padding(horizontal = 20.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp), tint = playContentColor)
                Text(
                    playbackLabel,
                    style = DetailsButtonTextStyle,
                    color = playContentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BoxWithConstraints(Modifier.fillMaxWidth().testTag("details-quick-actions")) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .widthIn(min = maxWidth),
                    horizontalArrangement = DetailsShortcutArrangement,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (anime.mediaKind != ReiAnixMediaKind.VIDEO) {
                        DetailsAniListAction(
                            running = aniListRepairRunning,
                            onRepair = onManageAniList,
                            modifier = Modifier.testTag("details-quick-anilist"),
                        )
                    }
                    ReiAnixDetailsQuickAction(
                        label = stringResource(R.string.ui_favorites),
                        icon = ReiAnixDetailsShortcutIcons.Favorite,
                        onClick = { onToggleFavorite(anime.id) },
                        active = anime.favorite,
                        modifier = Modifier.testTag("details-quick-favorite").semantics {
                            stateDescription = favoriteStateLabel
                        },
                    )
                    ReiAnixDetailsQuickAction(
                        label = stringResource(R.string.details_shortcut_notes),
                        icon = ReiAnixDetailsShortcutIcons.Note,
                        onClick = { showNoteEditor = true },
                        active = !anime.personalNote.isNullOrBlank(),
                        modifier = Modifier.testTag("details-quick-note"),
                    )
                    ReiAnixDetailsQuickAction(
                        label = stringResource(R.string.details_shortcut_tags),
                        icon = ReiAnixDetailsShortcutIcons.Tag,
                        onClick = {
                            tagsDraft = anime.userTags.joinToString(", ")
                            tagsError = null
                            showTagsEditor = true
                        },
                        active = anime.userTags.isNotEmpty(),
                        modifier = Modifier.testTag("details-quick-tags"),
                    )
                    ReiAnixPersonalListButton(
                        animeId = anime.id,
                        modifier = Modifier.testTag("details-quick-list"),
                    )
                    ReiAnixDetailsQuickAction(
                        label = "trace.moe",
                        icon = if (traceRunning) Icons.Filled.Close else ReiAnixDetailsShortcutIcons.TraceMoe,
                        onClick = {
                            if (traceRunning) onCancelTraceMoe(anime.id) else onIdentifyWithTraceMoe(anime.id)
                        },
                        active = traceRunning,
                        modifier = Modifier.testTag("details-tracemoe-identify-button").semantics {
                            contentDescription = traceDescription
                        },
                    )
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        ReiAnixTopBar(
            title = stringResource(R.string.ui_details),
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
            navigationContentDescription = stringResource(R.string.ui_back),
            onNavigationClick = onBack,
            actions = {
                var expanded by rememberSaveable(anime.id) { mutableStateOf(false) }
                val pinLabel = stringResource(if (anime.pinned) R.string.flow_unpin else R.string.flow_pin)
                Box {
                    ReiAnixIconActionButton(
                        icon = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.ui_more_options),
                        onClick = { expanded = true },
                        modifier = Modifier.testTag("details-overflow"),
                    )
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        DropdownMenuItem(
                            text = { Text(pinLabel) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (anime.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = null,
                                    tint = if (anime.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            enabled = !pinSaving,
                            modifier = Modifier.testTag("details-pin").semantics {
                                selected = anime.pinned
                                stateDescription = pinLabel
                            },
                            onClick = {
                                expanded = false
                                if (!pinSaving) {
                                    pinSaving = true
                                    actionError = null
                                    actionScope.launch {
                                        try {
                                            onTogglePinned(anime.id)
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (failure: Exception) {
                                            actionError = failure.message?.takeIf(String::isNotBlank)
                                                ?: context.getString(R.string.final_details_pin_error)
                                        } finally {
                                            pinSaving = false
                                        }
                                    }
                                }
                            },
                        )
                        if (onManualAniList != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.ui_link_anilist)) },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                modifier = Modifier.testTag("details-manual-anilist"),
                                onClick = {
                                    expanded = false
                                    onManualAniList()
                                },
                            )
                        }
                    }
                }
            },
        )
        // Measure the banner and information row together. The overlapping
        // poster is inside the measured parent, never drawn outside its bounds.
        Layout(
            modifier = Modifier.fillMaxWidth(),
            content = {
        Box(modifier = Modifier.fillMaxWidth().height(heroHeight)
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))) {
            // Clip the animated image to its original banner bounds.
            Box(Modifier.matchParentSize().clipToBounds()) {
            ReiAnixBackdrop(
                localPath = backdropPath,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val offset = scrollOffset().toFloat().coerceIn(0f, size.height)
                    translationY = offset * .25f
                    scaleX = 1f + (offset / size.height.coerceAtLeast(1f)) * .08f
                    scaleY = scaleX
                },
                identity = anime.stableKey + ":backdrop",
                fallbackLocalPath = posterPath,
                maxDimensionPx = 1024,
                externalUrl = anime.artwork?.backdropExternalUrl,
                fallbackExternalUrl = anime.artwork?.externalUrl,
                sourceRevisions = anime.artwork?.sourceRevisions.orEmpty(),
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                adaptiveBannerContrast = false,
            )
            }
            // Restore the original bottom-only fade from the classic details banner.
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.06f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.70f),
                            MaterialTheme.colorScheme.background,
                        ),
                    ),
                ),
            )
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().reiAnixLandscapeSafeSides().padding(horizontal = responsive.horizontalPadding)) {
            // Restore exactly the poster sizing from PR #513.
            val gap = ReiAnixTokens.Spacing.md
            val posterWidth = responsive.detailsPosterWidth().coerceAtMost(maxWidth * 0.34f)
            val posterHeight = posterWidth / ReiAnixTokens.Dimensions.posterAspectRatio
            Column(
                modifier = Modifier.fillMaxWidth().testTag("details-side-by-side-header"),
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    ReiAnixPoster(localPath = posterPath, contentDescription = null,
                        modifier = Modifier.width(posterWidth).posterMotion(
                            com.reianix.reianix_local.ui.motion.LocalDetailsRecommendationPosterKey.current ?: anime.stableKey,
                        )
                            .aspectRatio(ReiAnixTokens.Dimensions.posterAspectRatio)
                            .clip(ReiAnixTokens.Shapes.artwork)
                            .testTag("details-hero-poster"),
                        identity = anime.stableKey + ":poster",
                        maxDimensionPx = 512,
                        externalUrl = anime.artwork?.externalUrl,
                        sourceRevisions = anime.artwork?.sourceRevisions.orEmpty())
                    Spacer(modifier = Modifier.width(gap))
                    Column(
                        modifier = Modifier.weight(1f)
                            .heightIn(min = posterHeight)
                            .testTag("details-hero-information"),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Column(
                            modifier = Modifier.testTag("details-header-metadata"),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val titleStyle = ReiAnixTokens.TypographyTokens.heroTitle
                            val metadataStyle = MaterialTheme.typography.bodyMedium
                            val largerMetadataStyle = metadataStyle.copy(
                                fontSize = metadataStyle.fontSize.value.plus(1f).sp,
                                lineHeight = metadataStyle.lineHeight.value.plus(1f).sp,
                                shadow = null,
                            )
                            Text(
                                text = anime.title,
                                style = titleStyle.copy(
                                    fontSize = titleStyle.fontSize.value.plus(2f).sp,
                                    lineHeight = titleStyle.lineHeight.value.plus(2f).sp,
                                    shadow = null,
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            metadataRows.forEach { line ->
                                Text(text = line, style = largerMetadataStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
            },
        ) { measurables, constraints ->
            val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val banner = measurables[0].measure(childConstraints)
            val info = measurables[1].measure(childConstraints)
            val overlap = posterOverlap.roundToPx().coerceIn(0, minOf(banner.height, info.height))
            val infoY = banner.height - overlap
            val totalHeight = maxOf(banner.height, infoY + info.height)
                .coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(maxOf(banner.width, info.width).coerceIn(constraints.minWidth, constraints.maxWidth), totalHeight) {
                banner.placeRelative(0, 0)
                info.placeRelative(0, infoY)
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().reiAnixLandscapeSafeSides().padding(horizontal = responsive.horizontalPadding),
        ) {
            Spacer(Modifier.height(ReiAnixTokens.Spacing.lg))
            playbackActions()
        }
        presentationStateLabelRes(anime.presentationState)?.let { stateLabel ->
            Row(
                modifier = Modifier.fillMaxWidth().reiAnixLandscapeSafeSides().padding(horizontal = responsive.horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
            ) {
                ReiAnixBadge(
                    text = stringResource(stateLabel),
                    tone = when (anime.presentationState) {
                        com.reianix.reianix_local.ui.model.ReiAnixPresentationState.ARTWORK_FAILED ->
                            ReiAnixBadgeTone.Warning
                        com.reianix.reianix_local.ui.model.ReiAnixPresentationState.METADATA_MISSING ->
                            ReiAnixBadgeTone.Warning
                        else -> ReiAnixBadgeTone.Primary
                    },
                )
            }
        }
        anime.description?.trim()?.takeIf { it.isNotBlank() }?.let { description ->
            Column(
                modifier = Modifier.fillMaxWidth()
                    .reiAnixLandscapeSafeSides()
                    .padding(horizontal = responsive.horizontalPadding)
                    .padding(top = 24.dp)
                    .testTag("details-synopsis"),
            ) {
                DetailsExpandableSynopsis(description)
            }
        }
        if (anime.genres.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth()
                    .reiAnixLandscapeSafeSides()
                    .padding(horizontal = responsive.horizontalPadding)
                    .padding(top = 16.dp)
                    .testTag("details-genres"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                anime.genres.distinctBy { ReiAnixGenreNames.key(it.name) }.forEach { genre ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = localizedGenreLabel(genre.name),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .reiAnixLandscapeSafeSides()
                .padding(horizontal = responsive.horizontalPadding)
                .testTag("details-characters"),
        ) {
            ReiAnixMetadataCharacters(
                aniListId = anime.aniListId,
                associationRevision = associationRevision,
            )
        }
        val isTraceMoeRunning = traceMoeState.status == ReiAnixTraceMoeIdentificationStatus.RUNNING
        val identifyFeedback = when (traceMoeState.status) {
            ReiAnixTraceMoeIdentificationStatus.RUNNING ->
                traceMoeState.message ?: stringResource(R.string.final_details_next_thumbnail)
            ReiAnixTraceMoeIdentificationStatus.SUCCESS,
            ReiAnixTraceMoeIdentificationStatus.NO_MATCH,
            ReiAnixTraceMoeIdentificationStatus.FAILED,
            ReiAnixTraceMoeIdentificationStatus.CANCELLED -> traceMoeState.message
            ReiAnixTraceMoeIdentificationStatus.IDLE -> null
        }
        if (isTraceMoeRunning || identifyFeedback != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .reiAnixLandscapeSafeSides()
                    .padding(
                        start = responsive.horizontalPadding,
                        top = ReiAnixTokens.Spacing.md,
                        end = responsive.horizontalPadding,
                    ),
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
            ) {
                if (isTraceMoeRunning && !traceMoeState.currentThumbnailPath.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = ReiAnixTokens.Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(104.dp)
                                .aspectRatio(16f / 9f)
                                .clip(ReiAnixTokens.Shapes.small),
                        ) {
                            ReiAnixEpisodeThumbnail(
                                localPath = traceMoeState.currentThumbnailPath,
                                sourceRevisions = anime.seasons.asSequence()
                                    .flatMap { it.episodes.asSequence() }
                                    .plus(anime.specials.asSequence())
                                    .plus(anime.mediaFiles.asSequence())
                                    .firstOrNull { it.id == traceMoeState.currentEpisodeId }
                                    ?.artwork?.sourceRevisions.orEmpty(),
                                contentDescription = traceMoeState.currentEpisodeLabel ?: stringResource(R.string.final_details_thumb_check),
                                modifier = Modifier.fillMaxSize(),
                                identity = "${anime.stableKey}:trace-moe:${traceMoeState.currentEpisodeId}",
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
                        ) {
                            Text(
                                text = traceMoeState.currentEpisodeLabel ?: stringResource(R.string.flow_thumbnail_current),
                                style = ReiAnixTokens.TypographyTokens.itemTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.flow_trace_valid, traceMoeState.validResponses.coerceIn(0, 3)),
                                style = ReiAnixTokens.TypographyTokens.metadata,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                identifyFeedback?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (anime.userTags.isNotEmpty()) {
            Text(
                text = stringResource(R.string.flow_tags, anime.userTags.joinToString(" • ")),
                modifier = Modifier.fillMaxWidth().reiAnixLandscapeSafeSides().padding(horizontal = responsive.horizontalPadding, vertical = ReiAnixTokens.Spacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        anime.personalNote?.takeIf(String::isNotBlank)?.let { note ->
            Text(
                text = note,
                modifier = Modifier.fillMaxWidth().reiAnixLandscapeSafeSides().padding(horizontal = responsive.horizontalPadding, vertical = ReiAnixTokens.Spacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showTagsEditor) {
            AlertDialog(
                onDismissRequest = { if (!tagsSaving) showTagsEditor = false },
                title = { Text(stringResource(R.string.ui_personal_tags)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm)) {
                        OutlinedTextField(
                            value = tagsDraft,
                            onValueChange = { value -> if (value.length <= 2000) tagsDraft = value },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.ui_comma_tags)) },
                            minLines = 2,
                            maxLines = 5,
                            enabled = !tagsSaving,
                            isError = tagsError != null,
                        )
                        tagsError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    }
                },
                confirmButton = {
                    ReiAnixPrimaryButton(
                        text = stringResource(if (tagsSaving) R.string.flow_saving else R.string.pref_save),
                        enabled = !tagsSaving,
                        onClick = {
                            if (!tagsSaving) {
                                tagsSaving = true
                                tagsError = null
                                val tags = tagsDraft.split(Regex("[,\\n]")).map(String::trim).filter(String::isNotEmpty)
                                actionScope.launch {
                                    try {
                                        onSaveUserTags(anime.id, tags)
                                        showTagsEditor = false
                                    } catch (failure: Exception) {
                                        tagsError = failure.message?.takeIf(String::isNotBlank)
                                            ?: context.getString(R.string.final_details_tags_error)
                                    } finally {
                                        tagsSaving = false
                                    }
                                }
                            }
                        },
                    )
                },
                dismissButton = {
                    ReiAnixCompactButton(
                        text = stringResource(R.string.locale_cancel),
                        onClick = { if (!tagsSaving) showTagsEditor = false },
                    )
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
        }
        if (showNoteEditor) {
            ReiAnixPersonalNoteDialog(
                animeId = anime.id,
                initialNote = anime.personalNote,
                onSaveNote = onSavePersonalNote,
                onDismiss = { showNoteEditor = false },
            )
        }
        actionError?.let { message ->
            AlertDialog(
                onDismissRequest = { actionError = null },
                title = { Text(stringResource(R.string.ui_action_error)) },
                text = { Text(message) },
                confirmButton = { ReiAnixCompactButton(text = stringResource(R.string.ui_close), onClick = { actionError = null }) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
        }
    }
}

@Composable
private fun DetailsHeroIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    ReiAnixIconActionButton(icon = icon, contentDescription = label, onClick = onClick, modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = ReiAnixTokens.Colors.surfaceOverlayAlpha), CircleShape))
}

@Composable
private fun DetailsExpandableSynopsis(description: String) {
    var expanded by rememberSaveable(description) { mutableStateOf(false) }
    var truncated by remember(description) { mutableStateOf(false) }
    val responsive = LocalReiAnixResponsiveMetrics.current
    val visualScale = detailsReferenceScale(
        minOf(responsive.maxWidth, responsive.contentMaxWidth) - responsive.horizontalPadding * 2f,
    )
    val synopsisStyle = MaterialTheme.typography.bodyMedium
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.ui_synopsis),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = description,
            style = synopsisStyle.copy(
                fontSize = synopsisStyle.fontSize * visualScale,
                lineHeight = synopsisStyle.lineHeight * visualScale,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = if (expanded) TextOverflow.Clip else TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded) truncated = result.hasVisualOverflow
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("details-synopsis-text")
                .then(
                    if (expanded || truncated) {
                        Modifier.clickable(role = Role.Button) { expanded = !expanded }
                            .semantics {
                                stateDescription = if (expanded) "Sinopse completa" else "Sinopse resumida"
                            }
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

@Composable
private fun DetailsSeasonsSection(
    anime: ReiAnixDetailsAnimeUiModel,
    showThumbnails: Boolean,
    selectedSeason: ReiAnixSeasonUiModel?,
    selectedSeasonKey: String?,
    onSeasonSelected: (String) -> Unit,
    onViewEpisodes: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth().reiAnixLandscapeSafeSides()
            .padding(
                horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                vertical = ReiAnixTokens.Spacing.sm,
            ),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.ui_seasons),
                style = ReiAnixTokens.TypographyTokens.sectionTitle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (selectedSeason != null && anime.seasons.size > 1) {
                val seeEpisodesDescription = stringResource(R.string.ui_see_episodes)
                ReiAnixCompactButton(
                    text = stringResource(R.string.ui_see_seasons),
                    onClick = onViewEpisodes,
                    modifier = Modifier.semantics {
                        contentDescription = seeEpisodesDescription
                    },
                )
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
            contentPadding = PaddingValues(end = LocalReiAnixResponsiveMetrics.current.horizontalPadding),
        ) {
            items(
                items = anime.seasons,
                key = { season -> season.stableKey },
                contentType = { "details-season-card" },
            ) { season ->
                DetailsSeasonCard(
                    season = season,
                    showThumbnail = showThumbnails,
                    selected = season.stableKey == selectedSeasonKey,
                    onClick = { onSeasonSelected(season.stableKey) },
                )
            }
        }
    }
}

@Composable
private fun DetailsSeasonCard(
    season: ReiAnixSeasonUiModel,
    showThumbnail: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val preview = season.episodes.firstOrNull()?.artwork?.localPath
    val responsive = LocalReiAnixResponsiveMetrics.current
    val availableWidth = (
        responsive.maxWidth -
            responsive.horizontalPadding -
            responsive.horizontalPadding
        ).coerceAtLeast(ReiAnixTokens.Dimensions.detailsSeasonCardMinWidth)
    val title = season.title.ifBlank {
        season.number?.let { stringResource(R.string.flow_season_number, it) } ?: stringResource(R.string.ui_season)
    }
    val selectionLabel = stringResource(if (selected) R.string.nav_selected else R.string.nav_not_selected)
    val episodeCountText = episodeCountLabel(season.episodes.size)
    val subtitle = buildString {
        season.number?.let { append(it) }
        if (season.number != null && season.episodes.isNotEmpty()) append(" • ")
        append(episodeCountText)
    }

    Surface(
        modifier = Modifier
            .width(minOf(ReiAnixTokens.Dimensions.detailsSeasonCardWidth, availableWidth))
            .clickable(onClick = onClick)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                contentDescription = title + ", " + episodeCountText
                stateDescription = selectionLabel
            },
        shape = ReiAnixTokens.Shapes.card,
        color = if (selected) {
            reiAnixBaseColorScheme().primary.copy(alpha = 0.16f)
        } else {
            reiAnixContentBackground(MaterialTheme.colorScheme.surface)
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(ReiAnixTokens.Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
        ) {
            Box(
                modifier = Modifier
                    .width(ReiAnixTokens.Dimensions.detailsSeasonPreviewWidth)
                    .height(ReiAnixTokens.Dimensions.detailsSeasonPreviewHeight)
                    .clip(ReiAnixTokens.Shapes.small),
            ) {
                if (showThumbnail) {
                    val previewExternal = season.episodes.firstOrNull()?.artwork?.externalUrl
                    ReiAnixEpisodeThumbnail(
                        localPath = preview,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        identity = season.stableKey + ":preview",
                        externalUrl = previewExternal,
                        sourceRevisions = season.episodes.firstOrNull()?.artwork?.sourceRevisions.orEmpty(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clearAndSetSemantics {},
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
            ) {
                Text(
                    text = title,
                    style = ReiAnixTokens.TypographyTokens.itemTitle,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DetailsSectionHeader(
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth().reiAnixLandscapeSafeSides()
            .padding(
                start = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                end = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                top = ReiAnixTokens.Spacing.lg,
                bottom = ReiAnixTokens.Spacing.sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = ReiAnixTokens.TypographyTokens.sectionTitle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DetailsEpisodeItem(
    episode: ReiAnixEpisodeUiModel,
    showThumbnail: Boolean,
    isCurrent: Boolean,
    isNext: Boolean,
    onWatch: (Long) -> Unit,
    onDeleteEpisode: (Long, String) -> Unit,
    selectionMode: Boolean,
    isSelected: Boolean,
    onToggleEpisodeSelection: (Long, String) -> Unit,
    onSetEpisodeIdentification: suspend (Long, Int?, Double?, String, String?) -> Unit = { _, _, _, _, _ -> },
    allowEpisodeIdentification: Boolean = true,
) {
    var menuExpanded by remember(episode.stableKey) { mutableStateOf(false) }
    var deletePath by rememberSaveable(episode.stableKey) { mutableStateOf<String?>(null) }
    val localPath = episode.media.reference ?: episode.media.uri ?: episode.media.path
    val canSelectForDeletion = !localPath.isNullOrBlank() && episode.media.availability.name == "AVAILABLE"
    var showIdentificationEditor by rememberSaveable(episode.stableKey) { mutableStateOf(false) }
    var seasonInput by rememberSaveable(episode.stableKey) { mutableStateOf(episode.seasonNumber?.toString().orEmpty()) }
    var numberInput by rememberSaveable(episode.stableKey) { mutableStateOf(episode.number?.toString().orEmpty()) }
    var titleInput by rememberSaveable(episode.stableKey) { mutableStateOf(episode.title.orEmpty()) }
    var typeInput by rememberSaveable(episode.stableKey) { mutableStateOf(episode.episodeType?.takeIf(String::isNotBlank) ?: "regular") }
    var typeMenuExpanded by rememberSaveable(episode.stableKey) { mutableStateOf(false) }
    var identificationSaving by rememberSaveable(episode.stableKey) { mutableStateOf(false) }
    var identificationError by rememberSaveable(episode.stableKey) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val episodeActionsLabel = stringResource(if (episode.episodeType == "video") R.string.local_video_actions else R.string.final_details_ep_actions, episode.displayTitle)
    val editScope = rememberCoroutineScope()

    ReiAnixEpisodeCard(episode = episode, showThumbnail = showThumbnail, isCurrent = isCurrent, isNext = isNext,
        modifier = Modifier.reiAnixLandscapeSafeSides().padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding, vertical = ReiAnixTokens.Spacing.xs),
        selectionMode = selectionMode,
        isSelected = isSelected,
        onLongClick = if (canSelectForDeletion) { { onToggleEpisodeSelection(episode.id, localPath.orEmpty()) } } else null,
        onPlay = {
            if (selectionMode) { if (canSelectForDeletion) onToggleEpisodeSelection(episode.id, localPath.orEmpty()) }
            else onWatch(episode.id)
        },
        trailingContent = if (selectionMode) ({
            Checkbox(
                checked = isSelected,
                onCheckedChange = { checked ->
                    if (canSelectForDeletion && checked != isSelected) {
                        onToggleEpisodeSelection(episode.id, localPath.orEmpty())
                    }
                },
                enabled = canSelectForDeletion,
            )
        }) else ({
            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.semantics { contentDescription = episodeActionsLabel }) {
                    Icon(imageVector = Icons.Filled.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    if (allowEpisodeIdentification) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ui_correct)) },
                            onClick = {
                                menuExpanded = false
                                seasonInput = episode.seasonNumber?.toString().orEmpty()
                                numberInput = episode.number?.toString().orEmpty()
                                titleInput = episode.title.orEmpty()
                                typeInput = episode.episodeType?.takeIf(String::isNotBlank) ?: "regular"
                                identificationError = null
                                showIdentificationEditor = true
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ui_delete)) },
                        enabled = !localPath.isNullOrBlank() && episode.media.availability.name == "AVAILABLE",
                        onClick = {
                            menuExpanded = false
                            deletePath = localPath
                        },
                    )
                }
            }
        }))
    deletePath?.let { path ->
        AlertDialog(
            onDismissRequest = { deletePath = null },
            title = { Text(stringResource(if (episode.episodeType == "video") R.string.local_video_delete else R.string.ui_delete_episode)) },
            text = {
                Text(stringResource(if (episode.episodeType == "video") R.string.local_video_delete_warning else R.string.flow_delete_episode_warning, episode.fileName))
            },
            confirmButton = {
                TextButton(onClick = {
                    deletePath = null
                    onDeleteEpisode(episode.id, path)
                }) { Text(stringResource(R.string.ui_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletePath = null }) { Text(stringResource(R.string.locale_cancel)) } },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
    if (showIdentificationEditor) {
        AlertDialog(
            onDismissRequest = { if (!identificationSaving) showIdentificationEditor = false },
            title = { Text(stringResource(R.string.ui_correct_identity)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm)) {
                    OutlinedTextField(
                        value = seasonInput,
                        onValueChange = { seasonInput = it },
                        label = { Text(stringResource(R.string.ui_season)) },
                        singleLine = true,
                        enabled = !identificationSaving,
                    )
                    OutlinedTextField(
                        value = numberInput,
                        onValueChange = { numberInput = it },
                        label = { Text(stringResource(R.string.ui_episode_number)) },
                        singleLine = true,
                        enabled = !identificationSaving,
                    )
                    Box {
                        ReiAnixSecondaryButton(
                            text = stringResource(R.string.flow_type, typeInput),
                            onClick = { typeMenuExpanded = true },
                        )
                        DropdownMenu(
                            expanded = typeMenuExpanded,
                            onDismissRequest = { typeMenuExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            listOf("regular", "special", "ova", "oad", "ona", "extra", "movie", "unknown").forEach { value ->
                                DropdownMenuItem(
                                    text = { Text(value) },
                                    onClick = { typeInput = value; typeMenuExpanded = false },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text(stringResource(R.string.ui_episode_title)) },
                        singleLine = true,
                        enabled = !identificationSaving,
                    )
                    identificationError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                ReiAnixPrimaryButton(
                    text = stringResource(if (identificationSaving) R.string.flow_saving else R.string.pref_save),
                    enabled = !identificationSaving,
                    onClick = {
                        if (!identificationSaving) {
                            val seasonValue = if (seasonInput.isBlank()) null else seasonInput.trim().toIntOrNull()
                            val numberValue = if (numberInput.isBlank()) null else numberInput.trim().toDoubleOrNull()
                            when {
                                seasonInput.isNotBlank() && (seasonValue == null || seasonValue < 0) ->
                                    identificationError = context.getString(R.string.final_details_invalid_season)
                                numberInput.isNotBlank() && (numberValue == null || !numberValue.isFinite() || numberValue < 0.0) ->
                                    identificationError = context.getString(R.string.final_details_invalid_episode)
                                else -> {
                                    identificationSaving = true
                                    identificationError = null
                                    editScope.launch {
                                        try {
                                            onSetEpisodeIdentification(
                                                episode.id,
                                                seasonValue,
                                                numberValue,
                                                typeInput,
                                                titleInput.trim().ifBlank { null },
                                            )
                                            showIdentificationEditor = false
                                        } catch (failure: Exception) {
                                            identificationError = failure.message?.takeIf(String::isNotBlank)
                                                ?: context.getString(R.string.final_details_id_save_error)
                                        } finally {
                                            identificationSaving = false
                                        }
                                    }
                                }
                            }
                        }
                    },
                )
            },
            dismissButton = {
                ReiAnixCompactButton(
                    text = stringResource(R.string.locale_cancel),
                    onClick = { if (!identificationSaving) showIdentificationEditor = false },
                )
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

@Composable
private fun DetailsMetaText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun episodeCountLabel(count: Int): String =
    androidx.compose.ui.res.pluralStringResource(R.plurals.flow_episode_count, count, count)

private fun formatEpisodeNumber(number: Double?): String {
    val value = number?.takeIf { it.isFinite() } ?: return "Episódio"
    return if (value % 1.0 == 0.0) {
        "E" + value.toInt().toString().padStart(2, '0')
    } else {
        "E" + String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}

private fun formatScore(value: Double): String =
    String.format(
        Locale.ROOT,
        "%.1f",
        (value / 10.0).coerceIn(0.0, 10.0),
    )

@Composable
private fun formatLabel(raw: String): String = when (raw.trim().uppercase(Locale.ROOT)) {
    "TV" -> "TV"
    "TV_SHORT" -> stringResource(R.string.flow_tv_short)
    "MOVIE" -> stringResource(R.string.flow_movie)
    "OVA" -> "OVA"
    "ONA" -> "ONA"
    "SPECIAL" -> stringResource(R.string.flow_special)
    else -> raw.trim()
}

@Composable
private fun statusLabel(raw: String): String = when (raw.trim().uppercase(Locale.ROOT)) {
    "FINISHED" -> stringResource(R.string.flow_finished)
    "RELEASING", "ONGOING" -> stringResource(R.string.flow_airing_status)
    "NOT_YET_RELEASED" -> stringResource(R.string.flow_not_released)
    "CANCELLED", "CANCELED" -> stringResource(R.string.flow_cancelled)
    else -> raw.trim()
}

@Composable
private fun seasonLabel(raw: String): String = when (raw.trim().uppercase(Locale.ROOT)) {
    "WINTER" -> stringResource(R.string.flow_winter)
    "SPRING" -> stringResource(R.string.flow_spring)
    "SUMMER" -> stringResource(R.string.flow_summer)
    "FALL" -> stringResource(R.string.flow_fall)
    else -> raw.trim()
}

@Composable
internal fun AniListAssociationDialog(
    state: ReiAnixAniListUiState,
    initialQuery: String,
    onSearch: (String) -> Unit,
    onAssociate: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    val saving = state.isManualAssociationLoading
    val searching = state.isSearchLoading
    val selection = state.results.firstOrNull { it.id == selectedId }
        ?.takeIf { state.query == query.trim() }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.ui_link_anilist)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; selectedId = null },
                    label = { Text(stringResource(R.string.ui_anime_title)) },
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReiAnixCompactButton(
                        text = stringResource(R.string.ui_search),
                        enabled = query.isNotBlank() && !saving && !searching,
                        onClick = { selectedId = null; onSearch(query) },
                    )
                    if (searching || saving) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (state.lastAssociationMessage == "Associação AniList salva.") {
                    Text(state.lastAssociationMessage, color = MaterialTheme.colorScheme.primary)
                }
                if (!searching && state.query == query.trim() && state.query.isNotBlank() &&
                    state.results.isEmpty() && state.error == null) Text(stringResource(R.string.ui_no_results))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (state.query == query.trim()) {
                        items(state.results, key = { it.id }) { anime ->
                            AniListCandidateRow(anime, selectedId == anime.id, !saving && !searching) {
                                selectedId = anime.id
                            }
                        }
                    }
                }
                if (selection != null) {
                    Text(stringResource(R.string.ui_link_confirmation),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            ReiAnixPrimaryButton(
                text = stringResource(if (saving) R.string.flow_linking else R.string.flow_link_anime),
                enabled = selection != null && !saving && !searching,
                onClick = { selection?.let { onAssociate(it.id) } },
            )
        },
        dismissButton = {
            ReiAnixSecondaryButton(text = stringResource(R.string.ui_close), enabled = !saving, onClick = onDismiss)
        },
    )
}

@Composable
private fun AniListCandidateRow(
    anime: AniListAnime,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onSelect),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
            else reiAnixContentBackground(MaterialTheme.colorScheme.surfaceContainer),
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        shape = ReiAnixTokens.Shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReiAnixPoster(
                localPath = null,
                contentDescription = null,
                modifier = Modifier.width(48.dp).aspectRatio(2f / 3f),
                identity = "manual-anilist:" + anime.id,
                maxDimensionPx = 192,
                externalUrl = anime.coverLargeUrl ?: anime.coverExtraLargeUrl,
                fallbackExternalUrl = anime.coverExtraLargeUrl,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(anime.preferredTitle, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val facts = listOfNotNull(anime.seasonYear?.toString(), anime.format, anime.episodes?.let { "$it episódios" })
                if (facts.isNotEmpty()) Text(facts.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                Text("AniList ID: ${anime.id}", style = MaterialTheme.typography.labelSmall)
            }
            RadioButton(selected = selected, onClick = null, enabled = enabled)
        }
    }
}
