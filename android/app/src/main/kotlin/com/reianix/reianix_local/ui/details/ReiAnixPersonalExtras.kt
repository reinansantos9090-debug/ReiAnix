package com.reianix.reianix_local.ui.details

import com.reianix.reianix_local.ui.localizedUiLabel

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.layout.onGloballyPositioned
import com.reianix.reianix_local.ui.motion.posterMotion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.reianix.reianix_local.ui.ReiAnixPrimaryButton
import com.reianix.reianix_local.ui.artwork.ReiAnixPoster
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import com.reianix.reianix_local.ui.motion.ReiAnixAnimatedMenu as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
import coil3.compose.AsyncImage
import com.reianix.reianix_local.ReiAnixAppDependencies
import kotlinx.coroutines.CancellationException
import com.reianix.reianix_local.data.anilist.AniListResult
import com.reianix.reianix_local.data.anilist.ReiAnixAnimeCharacter
import com.reianix.reianix_local.data.anilist.ReiAnixVoiceActor
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.reianix.reianix_local.ui.artwork.LocalReiAnixRemoteArtworkAllowed
import com.reianix.reianix_local.data.personal.ReiAnixLocalRecommendation
import com.reianix.reianix_local.data.personal.ReiAnixPersonalAnimeService
import com.reianix.reianix_local.data.personal.ReiAnixWatchStatus
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reianix.reianix_local.ui.model.ReiAnixArtworkUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLibraryUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

private const val DETAILS_RECOMMENDATION_LIMIT = 12

/** A Details back-stack entry retains this ViewModel while its player is on top.
 * In contrast, remember() inside the LazyColumn item is discarded when Details
 * leaves composition, which used to replace the suggestions with a loading label
 * and re-query SQLite for 1–2 seconds every time playback was closed.
 */
internal class ReiAnixRecommendationListViewModel : ViewModel() {
    private var loadedAnimeId by mutableStateOf<Long?>(null)
    private var loadJob: Job? = null

    private var recommendations by mutableStateOf<List<ReiAnixLocalRecommendation>?>(null)
    private var failed by mutableStateOf(false)

    fun recommendationsFor(animeId: Long): List<ReiAnixLocalRecommendation>? =
        recommendations.takeIf { loadedAnimeId == animeId }

    fun failedFor(animeId: Long): Boolean = loadedAnimeId == animeId && failed

    fun ensureLoaded(animeId: Long, service: ReiAnixPersonalAnimeService) {
        if (!shouldLoadRecommendations(
                loadedAnimeId = loadedAnimeId,
                requestedAnimeId = animeId,
                hasResult = recommendations != null,
                isLoading = loadJob?.isActive == true,
            )
        ) return

        loadJob?.cancel()
        if (loadedAnimeId != animeId) {
            recommendations = null
        }
        loadedAnimeId = animeId
        failed = false
        loadJob = viewModelScope.launch {
            try {
                val result = service.recommendLocal(animeId, limit = DETAILS_RECOMMENDATION_LIMIT)
                if (loadedAnimeId == animeId) {
                    recommendations = result
                    failed = false
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A transient SQLite problem must not erase covers already visible.
                if (loadedAnimeId == animeId && recommendations == null) failed = true
            }
        }
    }
}

internal fun shouldLoadRecommendations(
    loadedAnimeId: Long?,
    requestedAnimeId: Long,
    hasResult: Boolean,
    isLoading: Boolean,
): Boolean = loadedAnimeId != requestedAnimeId || (!hasResult && !isLoading)

/** Automatically loaded only in Details, with existing local covers. */
@Composable
fun ReiAnixPersonalExtras(
    animeId: Long,
    libraryState: StateFlow<ReiAnixLibraryUiState>? = null,
    onOpenAnime: (Long) -> Unit,
    onToggleFavorite: ((Long) -> Unit)? = null,
    onOpenAnimeWithMotion: ((Long, String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val service = remember(context) { ReiAnixAppDependencies.from(context).personalAnimeService }
    val cachedSuggestions = remember(service, animeId) {
        service.cachedRecommendations(animeId, limit = DETAILS_RECOMMENDATION_LIMIT)
    }
    // Scoped to the Details NavBackStackEntry, not to this disposable LazyColumn item.
    val recommendationState: ReiAnixRecommendationListViewModel = viewModel()
    var showAll by remember(animeId) { mutableStateOf(false) }

    LaunchedEffect(animeId, service) {
        recommendationState.ensureLoaded(animeId, service)
    }

    val responsive = LocalReiAnixResponsiveMetrics.current
    val recommendationScale = detailsReferenceScale(
        minOf(responsive.maxWidth, responsive.contentMaxWidth) - 32.dp,
    )
    val suggestions = recommendationState.recommendationsFor(animeId) ?: cachedSuggestions
    val posterIds = remember(suggestions) { suggestions.orEmpty().map { it.animeId }.toSet() }
    val artworkById = if (libraryState != null && posterIds.isNotEmpty()) {
        val initialArtwork = remember(libraryState, posterIds) {
            recommendationArtwork(libraryState.value, posterIds)
        }
        val artworkFlow = remember(libraryState, posterIds) {
            libraryState.map { recommendationArtwork(it, posterIds) }
                .distinctUntilChanged()
                .flowOn(Dispatchers.Default)
        }
        key(posterIds) {
            artworkFlow.collectAsStateWithLifecycle(initialValue = initialArtwork).value
        }
    } else {
        emptyMap()
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.more_recommendations), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
            if (!suggestions.isNullOrEmpty()) {
                IconButton(onClick = { showAll = true }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(R.string.profile_all_suggestions))
                }
            }
        }
        when {
            suggestions == null && recommendationState.failedFor(animeId) -> Text(stringResource(R.string.more_suggestions_error), style = MaterialTheme.typography.bodySmall)
            suggestions == null -> Text(stringResource(R.string.more_suggestions_loading), style = MaterialTheme.typography.bodySmall)
            suggestions.isEmpty() -> Text(stringResource(R.string.more_suggestions_insufficient), style = MaterialTheme.typography.bodySmall)
            else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp * recommendationScale)) {
                items(suggestions.take(6), key = { it.animeId }) { suggestion ->
                    RecommendationPoster(
                        suggestion,
                        artworkById[suggestion.animeId],
                        modifier = Modifier.width(108.dp * recommendationScale),
                        onToggleFavorite = onToggleFavorite,
                        onOpenWithMotion = onOpenAnimeWithMotion?.let { navigate ->
                            { posterKey -> navigate(suggestion.animeId, posterKey) }
                        },
                    ) { onOpenAnime(suggestion.animeId) }
                }
            }
        }
    }
    if (showAll && !suggestions.isNullOrEmpty()) {
        AlertDialog(
            onDismissRequest = { showAll = false },
            title = { Text(stringResource(R.string.more_suggestions)) },
            text = {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(92.dp),
                    modifier = Modifier.heightIn(max = 420.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(suggestions, key = { it.animeId }) { suggestion ->
                        RecommendationPoster(suggestion, artworkById[suggestion.animeId], Modifier.fillMaxWidth(), onToggleFavorite) {
                            showAll = false
                            onOpenAnime(suggestion.animeId)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAll = false }) { Text(stringResource(R.string.ui_close)) } },
        )
    }
}

private data class RecommendationPreviewInfo(
    val artwork: ReiAnixArtworkUiModel?,
    val year: Int?,
    val favorite: Boolean,
)

private fun recommendationArtwork(
    state: ReiAnixLibraryUiState,
    posterIds: Set<Long>,
): Map<Long, RecommendationPreviewInfo> = buildMap {
    for (anime in state.animes) {
        if (anime.id in posterIds) put(anime.id, RecommendationPreviewInfo(anime.artwork, anime.year, anime.favorite))
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun RecommendationPoster(
    suggestion: ReiAnixLocalRecommendation,
    info: RecommendationPreviewInfo?,
    modifier: Modifier = Modifier.width(108.dp),
    onToggleFavorite: ((Long) -> Unit)? = null,
    onOpenWithMotion: ((String) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val artwork = info?.artwork
    // Saved per-card navigation-edge identity survives nested Details entries.
    var motionKey by rememberSaveable(suggestion.animeId) { mutableStateOf<String?>(null) }
    var preview by remember(suggestion.animeId) { mutableStateOf(false) }
    var anchor by remember(suggestion.animeId) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val coordinates = remember(suggestion.animeId) { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val view = androidx.compose.ui.platform.LocalView.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    com.reianix.reianix_local.ui.ReiAnixPosterPreviewHost(
        visible = preview,
        animeId = suggestion.animeId,
        title = suggestion.title,
        year = info?.year?.toString(),
        localPath = artwork?.localPath?.takeIf { it.isNotBlank() } ?: suggestion.posterPath,
        fallbackLocalPath = suggestion.posterPath,
        externalUrl = artwork?.externalUrl,
        favorite = info?.favorite == true,
        anchor = anchor,
        onDismiss = { preview = false },
        onToggleFavorite = onToggleFavorite?.let { toggle -> { toggle(suggestion.animeId) } },
    )
    Column(
        modifier = modifier.combinedClickable(
            role = Role.Button,
            onClick = {
                if (onOpenWithMotion != null) {
                    val key = "recommendation:" + java.util.UUID.randomUUID().toString()
                    motionKey = key
                    onOpenWithMotion(key)
                } else onClick()
            },
            onLongClick = {
                anchor = coordinates[0]?.takeIf { it.isAttached }?.let {
                    com.reianix.reianix_local.ui.posterPreviewScreenBounds(it, view)
                }
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                preview = true
            },
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ReiAnixPoster(
            localPath = artwork?.localPath?.takeIf { it.isNotBlank() } ?: suggestion.posterPath,
            fallbackLocalPath = suggestion.posterPath,
            externalUrl = artwork?.externalUrl,
            sourceRevisions = artwork?.sourceRevisions.orEmpty(),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .posterMotion(motionKey.takeIf { onOpenWithMotion != null })
                .onGloballyPositioned { coordinates[0] = it }
                .then(if (preview) Modifier.graphicsLayer { alpha = 0f } else Modifier),
            identity = "anime:" + suggestion.animeId + ":poster",
            maxDimensionPx = 320,
        )
        Text(suggestion.title, style = MaterialTheme.typography.bodySmall,
            maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** Written note and optional numerical rating share one editor; existing stores remain intact. */
@Composable
internal fun ReiAnixPersonalNoteDialog(
    animeId: Long,
    initialNote: String?,
    onSaveNote: suspend (Long, String?) -> String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val dependencies = remember(context) { ReiAnixAppDependencies.from(context) }
    val service = remember(dependencies) {
        ReiAnixPersonalAnimeService(dependencies.sqliteSettingsRepository, dependencies.sqliteLibraryRepository)
    }
    val scope = rememberCoroutineScope()
    var note by rememberSaveable(animeId) { mutableStateOf(initialNote.orEmpty()) }
    var rating by rememberSaveable(animeId) { mutableStateOf<Int?>(null) }
    var originalRating by rememberSaveable(animeId) { mutableStateOf<Int?>(null) }
    var loaded by remember(animeId) { mutableStateOf(false) }
    var saving by remember(animeId) { mutableStateOf(false) }
    var error by remember(animeId) { mutableStateOf<String?>(null) }

    LaunchedEffect(animeId) {
        try {
            val state = service.load(animeId)
            originalRating = state.ratingTenths
            rating = state.ratingTenths
            loaded = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = context.getString(R.string.profile_rating_load_error)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.ui_personal_note)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 2000) note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.more_private_note)) },
                    minLines = 3,
                    maxLines = 5,
                    enabled = !saving,
                    supportingText = {
                        Text(note.length.toString() + "/2000")
                    },
                )
                HorizontalDivider()
                Text(stringResource(R.string.more_my_rating), style = MaterialTheme.typography.titleSmall)
                Text(rating?.let { String.format(Locale.forLanguageTag("pt-BR"), "%.1f / 10", it / 10.0) }
                    ?: stringResource(R.string.profile_no_rating), color = MaterialTheme.colorScheme.primary)
                Slider(
                    value = (rating ?: 0).toFloat(),
                    onValueChange = { rating = (it / 5f).roundToInt().times(5).coerceIn(0, 100) },
                    valueRange = 0f..100f,
                    steps = 19,
                    enabled = loaded && !saving,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("0", style = MaterialTheme.typography.labelSmall)
                    Text("5", style = MaterialTheme.typography.labelSmall)
                    Text("10", style = MaterialTheme.typography.labelSmall)
                }
                if (rating != null) {
                    TextButton(onClick = { rating = null }, enabled = loaded && !saving) {
                        Text(stringResource(R.string.more_remove_rating))
                    }
                } else {
                    TextButton(onClick = { rating = 0 }, enabled = loaded && !saving) {
                        Text(stringResource(R.string.more_rate_zero))
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            ReiAnixPrimaryButton(
                text = if (saving) stringResource(R.string.flow_saving) else stringResource(R.string.pref_save),
                enabled = !saving && loaded,
                onClick = {
                    if (!saving && loaded) {
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                if (note.trim() != initialNote.orEmpty().trim()) {
                                    onSaveNote(animeId, note.trim().takeIf { it.isNotEmpty() })
                                }
                                if (rating != originalRating) {
                                    service.setRating(animeId, rating)
                                    originalRating = rating
                                }
                                onDismiss()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                error = context.getString(R.string.profile_rating_save_error)
                            } finally {
                                saving = false
                            }
                        }
                    }
                },
            )
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.locale_cancel)) }
                if (note.isNotBlank()) {
                    TextButton(onClick = { note = "" }, enabled = !saving) { Text(stringResource(R.string.more_clear_text)) }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}


/** Material icons share the reference button's 24-unit icon viewport. */
internal object ReiAnixDetailsShortcutIcons {
    val AniList get() = Icons.Filled.Link
    val Favorite get() = Icons.Filled.FavoriteBorder
    val Note get() = Icons.Filled.EditNote
    val Tag get() = Icons.Outlined.LocalOffer
    val TraceMoe get() = Icons.Filled.CenterFocusWeak
    val Bookmark get() = Icons.Filled.BookmarkBorder
}

/** Follow the application's system-aware typography, retaining the button's size and weight. */
internal val DetailsButtonTextStyle: TextStyle
    @Composable get() = MaterialTheme.typography.labelLarge.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
    )

@Composable
internal fun Modifier.detailsButtonInteraction(
    shape: Shape,
    enabled: Boolean,
    onClick: () -> Unit,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused && enabled) 1.04f else 1f, label = "detailsButtonFocus")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .onFocusChanged { focused = it.isFocused }
        .then(if (focused && enabled) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
        .clip(shape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
}

/** Reference screenshot proportions, bounded for larger screens and accessibility. */
internal fun detailsReferenceScale(contentWidth: Dp): Float =
    (contentWidth.value / 568f).coerceIn(1f, 1.18f)

/** Compact, content-sized shortcut with the label next to its icon. */
@Composable
internal fun ReiAnixDetailsQuickAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
) {
    val shape = RoundedCornerShape(10.dp)
    val neutral = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color.White else Color.Black
    val iconColor = when {
        !enabled -> neutral.copy(alpha = 0.5f)
        active -> MaterialTheme.colorScheme.primary
        else -> neutral
    }
    Row(
        modifier = modifier
            .detailsButtonInteraction(shape, enabled, onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = iconColor)
        Text(
            text = label,
            style = DetailsButtonTextStyle,
            color = if (enabled) neutral else neutral.copy(alpha = 0.5f),
            maxLines = 1,
        )
    }
}

/** List shortcut in the action row, backed by the original local watch-state service. */
@Composable
fun ReiAnixPersonalListButton(animeId: Long, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dependencies = remember(context) { ReiAnixAppDependencies.from(context) }
    val service = remember(dependencies) {
        ReiAnixPersonalAnimeService(
            dependencies.sqliteSettingsRepository,
            dependencies.sqliteLibraryRepository,
        )
    }
    val scope = rememberCoroutineScope()
    var selected by remember(animeId) { mutableStateOf<ReiAnixWatchStatus?>(null) }
    var loading by remember(animeId) { mutableStateOf(true) }
    var saving by remember(animeId) { mutableStateOf(false) }
    var expanded by remember(animeId) { mutableStateOf(false) }

    LaunchedEffect(animeId) {
        loading = true
        try {
            selected = service.load(animeId).status
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // An unavailable preference must not interfere with the normal Details hero.
        } finally {
            loading = false
        }
    }

    fun save(value: ReiAnixWatchStatus?) {
        if (loading || saving) return
        expanded = false
        saving = true
        scope.launch {
            try {
                selected = service.setStatus(animeId, value).status
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, context.getString(R.string.profile_list_save_error), Toast.LENGTH_SHORT).show()
            } finally {
                saving = false
            }
        }
    }

    val listDescription = selected?.let { localizedUiLabel(it.label) } ?: stringResource(R.string.profile_list_outside)
    Box {
        ReiAnixDetailsQuickAction(
            label = stringResource(R.string.details_shortcut_lists),
            icon = ReiAnixDetailsShortcutIcons.Bookmark,
            onClick = { expanded = true },
            enabled = !loading && !saving,
            active = selected != null,
            modifier = modifier.semantics { stateDescription = listDescription },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            ReiAnixWatchStatus.entries.forEach { status ->
                DropdownMenuItem(
                    text = { Text((if (selected == status) "✓ " else "") + localizedUiLabel(status.label)) },
                    onClick = { save(status) },
                )
            }
            if (selected != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.more_remove_list)) },
                    onClick = { save(null) },
                )
            }
        }
    }
}

/**
 * Display characters below the synopsis and genres.
 * This is an independent, lazily composed Details-only effect, never part of
 * library scanning, cover discovery or the existing AniList metadata client mutex.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReiAnixMetadataCharacters(
    aniListId: Int?,
    associationRevision: Long,
) {
    if (aniListId == null) return

    val context = LocalContext.current
    val charactersRepository = remember(context) { ReiAnixAppDependencies.from(context).characterCache }
    var characters by remember(charactersRepository, aniListId) {
        mutableStateOf<List<ReiAnixAnimeCharacter>>(charactersRepository.peek(aniListId).orEmpty())
    }

    LaunchedEffect(charactersRepository, aniListId, associationRevision) {
        try {
            when (val result = charactersRepository.load(aniListId)) {
                is AniListResult.Success -> characters = result.value
                is AniListResult.Failure -> Unit // do not impact Details when AniList is unavailable
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // This metadata enrichment is optional, never blocks the synopsis.
        }
    }

    var previewCharacter by remember(aniListId) { mutableStateOf<ReiAnixAnimeCharacter?>(null) }
    var previewAnchor by remember(aniListId) { mutableStateOf<Rect?>(null) }
    var previewImage by remember(aniListId) { mutableStateOf<coil3.Image?>(null) }
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    previewCharacter?.let { character ->
        CharacterVoicePreview(aniListId, character, previewAnchor, previewImage) {
            previewCharacter = null
            previewImage = null
        }
    }

    if (characters.isNotEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Text(
            text = stringResource(R.string.details_characters_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val spacing = (maxWidth * 0.018f).coerceIn(8.dp, 12.dp)
        val cardWidth = ((maxWidth - spacing * 6f) / 7f).coerceIn(56.dp, 85.dp)
        val portraitSize = cardWidth * (70f / 85f)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(spacing),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(characters, key = { it.id }) { character ->
                val coordinates = remember(character.id) { arrayOfNulls<LayoutCoordinates>(1) }
                val loadedPortrait = remember(character.id, character.imageUrl) { arrayOfNulls<coil3.Image>(1) }
                // Se a variante medium falhar no CDN, tenta a large em vez
                // de deixar o círculo vazio com só o nome embaixo.
                var portraitModel by remember(character.id, character.imageUrl, character.largeImageUrl) {
                    mutableStateOf(character.imageUrl ?: character.largeImageUrl)
                }
                Column(
                    modifier = Modifier.width(cardWidth),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsyncImage(
                        model = portraitModel,
                        onSuccess = { loadedPortrait[0] = it.result.image },
                        onError = {
                            if (portraitModel != character.largeImageUrl) {
                                portraitModel = character.largeImageUrl
                            }
                        },
                        contentDescription = stringResource(R.string.a11y_character, character.name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(portraitSize).clip(CircleShape)
                            .onGloballyPositioned { coordinates[0] = it }
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    previewAnchor = coordinates[0]?.takeIf { it.isAttached }?.let {
                                        com.reianix.reianix_local.ui.posterPreviewScreenBounds(it, view)
                                    }
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    previewImage = loadedPortrait[0]
                                    previewCharacter = character
                                },
                            ),
                    )
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = character.role,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        }
    }
        }
}

@Composable
private fun CharacterVoicePreview(
    animeId: Int,
    character: ReiAnixAnimeCharacter,
    anchor: Rect?,
    initialImage: coil3.Image?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cache = remember(context) { ReiAnixAppDependencies.from(context).characterCache }
    var cast by remember(animeId) { mutableStateOf(cache.peekVoiceCast(animeId)) }
    var loading by remember(animeId) { mutableStateOf(cast == null) }
    LaunchedEffect(cache, animeId) {
        if (cast == null) {
            try {
                when (val result = cache.loadVoiceCast(animeId)) {
                    is AniListResult.Success -> cast = result.value
                    is AniListResult.Failure -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The portrait remains available when optional voice metadata cannot load.
            } finally {
                loading = false
            }
        }
    }
    val details = cast?.get(character.id)
    com.reianix.reianix_local.ui.ReiAnixCharacterPreview(
        title = character.name,
        imageUrl = character.imageUrl,
        largeImageUrl = details?.largeImageUrl ?: character.largeImageUrl,
        initialImage = initialImage,
        anchor = anchor,
        onDismiss = onDismiss,
    ) {
        if (loading) {
            Box(Modifier.fillMaxWidth().height(108.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
            }
        } else {
            details?.actors?.takeIf { it.isNotEmpty() }?.let { CharacterVoiceActors(it) }
        }
    }
}

@Composable
private fun CharacterVoiceActors(actors: List<ReiAnixVoiceActor>) {
    val context = LocalContext.current
    val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
    val allowRemote = LocalReiAnixRemoteArtworkAllowed.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.details_voice_actors_title),
            color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            items(actors, key = { it.id }) { actor ->
                Column(
                    modifier = Modifier.width(80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(Modifier.size(62.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center) {
                        var actorModel by remember(actor.id, actor.imageUrl, actor.largeImageUrl) {
                            mutableStateOf(actor.imageUrl ?: actor.largeImageUrl)
                        }
                        AsyncImage(
                            model = actorModel.takeIf { allowRemote },
                            onError = {
                                if (actorModel != actor.largeImageUrl) actorModel = actor.largeImageUrl
                            },
                            contentDescription = actor.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(62.dp).clip(CircleShape),
                        )
                    }
                    Text(actor.name, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    actor.language?.let { language ->
                        val tag = when (language.lowercase(Locale.ROOT)) {
                            "portuguese" -> "pt"
                            "brazilian portuguese", "portuguese (brazil)" -> "pt-BR"
                            "japanese" -> "ja"
                            "english" -> "en"
                            "spanish" -> "es"
                            "french" -> "fr"
                            "german" -> "de"
                            "italian" -> "it"
                            "korean" -> "ko"
                            "chinese" -> "zh"
                            "russian" -> "ru"
                            else -> null
                        }
                        val label = tag?.let { Locale.forLanguageTag(it).getDisplayName(locale) }
                            ?.takeIf { it.isNotBlank() } ?: language
                        Text(label.replaceFirstChar { it.titlecase(locale) },
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
