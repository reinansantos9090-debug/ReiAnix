package com.reianix.reianix_local.viewmodel

import kotlinx.coroutines.flow.filter

import com.reianix.reianix_local.data.artwork.ReiAnixArtworkWorkPolicy

import com.reianix.reianix_local.data.organize.ReiAnixGenreNames

import android.content.Context
import android.content.Intent
import com.reianix.reianix_local.security.ReiAnixPrivateLog as Log
import com.reianix.reianix_local.MainActivity
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ui.settings.ReiAnixAppLocales
import com.reianix.reianix_local.bridge.NativeInternalIntentGuard
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.resolveNativePlaybackStartPosition
import com.reianix.reianix_local.data.artwork.ReiAnixArtworkPublication
import com.reianix.reianix_local.ReiAnixBootstrapState
import androidx.annotation.Keep
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import com.reianix.reianix_local.data.library.ReiAnixCatalogProjection
import com.reianix.reianix_local.data.library.ReiAnixNativeLibraryCatalogProjector
import com.reianix.reianix_local.data.library.differsOnlyInArtworkFrom
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryCatalogRow
import com.reianix.reianix_local.ui.home.buildReiAnixHomeSections
import com.reianix.reianix_local.data.anilist.AniListHomeRank
import com.reianix.reianix_local.data.anilist.ReiAnixHomeRankCache
import com.reianix.reianix_local.ui.home.sameHomeSectionInputs
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLibraryGridContent
import com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus
import kotlinx.coroutines.delay
import com.reianix.reianix_local.data.library.ReiAnixLibraryRepository
import com.reianix.reianix_local.data.collections.ReiAnixPersonalCollectionsRepository
import com.reianix.reianix_local.data.library.ReiAnixLibraryDiscoveryService
import com.reianix.reianix_local.data.organize.ReiAnixGenreRegistry
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryQueryService
import com.reianix.reianix_local.data.sqlite.ReiAnixConsumptionService
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryService
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryQueryResult
import com.reianix.reianix_local.data.sqlite.ReiAnixAnimeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixEpisodeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixFolderRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixArtworkRecord
import com.reianix.reianix_local.data.settings.ReiAnixSettingsContract
import com.reianix.reianix_local.data.sqlite.toggleAnimePinned
import com.reianix.reianix_local.data.sqlite.removeAnimeFromLibrary
import com.reianix.reianix_local.data.sqlite.setAnimePersonalNote
import com.reianix.reianix_local.data.sqlite.setAnimeUserTags
import com.reianix.reianix_local.data.sqlite.setEpisodeManualIdentification
import com.reianix.reianix_local.data.sqlite.removeConfirmedDeletedEpisode
import com.reianix.reianix_local.storage.SafFileOperations
import com.reianix.reianix_local.data.tracemoe.ReiAnixTraceMoeClient
import com.reianix.reianix_local.data.tracemoe.TraceMoeApiException
import com.reianix.reianix_local.data.tracemoe.TraceMoeFailureKind
import com.reianix.reianix_local.data.tracemoe.TraceMoeEpisodeSample
import com.reianix.reianix_local.data.tracemoe.TraceMoeIdentificationProgress
import com.reianix.reianix_local.data.tracemoe.TraceMoeIdentificationProgressPhase
import kotlinx.coroutines.flow.receiveAsFlow
import com.reianix.reianix_local.storage.VideoThumbnailExtractor
import com.reianix.reianix_local.bridge.NativeMailbox
import com.reianix.reianix_local.scanner.NativeScanController
import com.reianix.reianix_local.scanner.ScanLifecycleState
import com.reianix.reianix_local.scanner.ScanProgressSnapshot
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import kotlinx.coroutines.withContext
import android.net.Uri
import java.io.File
import java.util.Locale
import java.util.UUID
import com.reianix.reianix_local.ui.model.ReiAnixLibraryUiState
import com.reianix.reianix_local.ui.model.ReiAnixLibraryPagedUiState
import com.reianix.reianix_local.ui.model.ReiAnixLibraryRefreshWindow
import com.reianix.reianix_local.ui.model.ReiAnixLibraryPresentationUiState
import com.reianix.reianix_local.ui.model.ReiAnixLibraryDataState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicBoolean
import com.reianix.reianix_local.ui.model.ReiAnixHomeLibraryUiState
import com.reianix.reianix_local.ui.model.ReiAnixContinueWatchingUiModel
import com.reianix.reianix_local.ui.model.ReiAnixGenreUiModel
import com.reianix.reianix_local.ui.model.ReiAnixDetailsUiState
import com.reianix.reianix_local.ui.model.ReiAnixDetailsUiStateProjection
import com.reianix.reianix_local.ui.model.ReiAnixSearchFilters
import com.reianix.reianix_local.ui.model.ReiAnixSearchUiState
import com.reianix.reianix_local.ui.library.ReiAnixLibraryFilters
import com.reianix.reianix_local.ui.library.ReiAnixLibrarySort
import com.reianix.reianix_local.ui.mylist.ReiAnixMyListFilter
import com.reianix.reianix_local.ui.organize.ReiAnixOrganizeFilters
import com.reianix.reianix_local.ui.organize.ReiAnixOrganizeCategory
import com.reianix.reianix_local.ui.organize.ReiAnixOrganizeMode
import com.reianix.reianix_local.ui.organize.buildOrganizeCategories
import com.reianix.reianix_local.ui.organize.filterOrganizeAnimes
import com.reianix.reianix_local.ui.search.ReiAnixSearchEngine

private const val REIANIX_PLAYER_ORDER_SENTINEL = 1_000_000.0
private const val REIANIX_LIBRARY_ALL_ITEMS = 0
private val REIANIX_NON_REGULAR_PLAYER_EPISODE_TYPES =
    setOf("movie", "special", "ova", "oad", "ona", "extra")

/**
 * Mirrors LibraryStore._episode_order_key for the native Compose player.
 * Rows with relative episode numbers sort before absolute-number-only rows;
 * stable media identity, filename and local path are the final tie breakers.
 */
private data class ReiAnixNativePlayerEpisodeOrderKey(
    val season: Double,
    val orderGroup: Int,
    val primaryNumber: Double,
    val secondaryNumber: Double,
    val mediaIdentity: String,
    val fileName: String,
    val path: String,
) : Comparable<ReiAnixNativePlayerEpisodeOrderKey> {
    override fun compareTo(other: ReiAnixNativePlayerEpisodeOrderKey): Int {
        var result = season.compareTo(other.season)
        if (result != 0) return result
        result = orderGroup.compareTo(other.orderGroup)
        if (result != 0) return result
        result = primaryNumber.compareTo(other.primaryNumber)
        if (result != 0) return result
        if (orderGroup == 1) {
            result = secondaryNumber.compareTo(other.secondaryNumber)
            if (result != 0) return result
        }
        result = mediaIdentity.compareTo(other.mediaIdentity)
        if (result != 0) return result
        result = fileName.compareTo(other.fileName)
        if (result != 0) return result
        return path.compareTo(other.path)
    }
}

private fun nativePlayerOrderText(value: String): String =
    value.lowercase(Locale.ROOT).replace("ß", "ss").replace("ς", "σ")

private fun nativePlayerEpisodeOrderKey(
    episode: ReiAnixEpisodeRecord,
): ReiAnixNativePlayerEpisodeOrderKey {
    fun numeric(value: Double?): Double =
        value?.takeIf { it.isFinite() } ?: REIANIX_PLAYER_ORDER_SENTINEL

    val number = numeric(episode.number)
    val absolute = numeric(episode.absoluteNumber)
    val hasRelativeNumber = number < REIANIX_PLAYER_ORDER_SENTINEL
    return ReiAnixNativePlayerEpisodeOrderKey(
        season = episode.season.toDouble(),
        orderGroup = if (hasRelativeNumber) 1 else 0,
        primaryNumber = if (hasRelativeNumber) number else absolute,
        secondaryNumber = if (hasRelativeNumber) absolute else 0.0,
        mediaIdentity = episode.mediaIdentity.orEmpty(),
        fileName = nativePlayerOrderText(episode.fileName),
        path = nativePlayerOrderText(episode.path),
    )
}

/** Keep the pull-to-refresh affordance tied to a deliberate user command, never passive scanning. */
private fun terminalLibraryScans(scans: Map<String, ScanProgressSnapshot>): Map<String, Long?> =
    scans.filterValues { it.state.isTerminal }.mapValues { (_, scan) -> scan.finishedAtMillis }

internal fun hasUnpublishedLibraryScan(
    terminalScans: Map<String, Long?>,
    reconciledScans: Map<String, Long?>,
): Boolean = terminalScans.any { (id, finishedAt) ->
    !reconciledScans.containsKey(id) || reconciledScans[id] != finishedAt
}

internal fun isExplicitLibraryRefresh(action: String?, status: String?): Boolean =
    action.equals("refresh", ignoreCase = true) &&
        status?.uppercase(java.util.Locale.ROOT) in setOf("QUEUED", "RUNNING")

enum class ReiAnixNativeFoldersStatus {
    IDLE,
    LOADING,
    READY,
    EMPTY,
    NOT_FOUND,
    ERROR,
}

data class ReiAnixOrganizerGenreOperationState(
    val isRunning: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

data class ReiAnixMissingArtworkRetryUiState(
    val isRunning: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

data class ReiAnixNativeFolderUiModel(
    val name: String?,
    val path: String,
)

data class ReiAnixNativeFoldersUiState(
    val status: ReiAnixNativeFoldersStatus = ReiAnixNativeFoldersStatus.IDLE,
    val folders: List<ReiAnixNativeFolderUiModel> = emptyList(),
)

/**
 * ViewModel coordinating the real read-only SQLite folder query for Storage.
 * The existing projection still owns SAF commands and permission state.
 */
enum class ReiAnixTraceMoeIdentificationStatus {
    IDLE,
    RUNNING,
    SUCCESS,
    NO_MATCH,
    FAILED,
    CANCELLED,
}

data class ReiAnixTraceMoeIdentificationUiState(
    val status: ReiAnixTraceMoeIdentificationStatus = ReiAnixTraceMoeIdentificationStatus.IDLE,
    val message: String? = null,
    val currentEpisodeId: Long? = null,
    val currentEpisodeLabel: String? = null,
    val currentThumbnailPath: String? = null,
    val validResponses: Int = 0,
)

/** Main-thread queue: FIFO automatic work, newest explicit request first. */
internal class EpisodeThumbnailQueue {
    data class Batch(val animeId: Long, val priority: Boolean, val priorityOrder: Long = 0L)
    private val automatic = linkedSetOf<Long>()
    private val explicit = linkedMapOf<Long, Long>()
    private var priorityOrder = 0L

    fun enqueue(animeId: Long, priority: Boolean) {
        if (priority) {
            automatic.remove(animeId)
            explicit.remove(animeId)
            explicit[animeId] = ++priorityOrder
        } else if (animeId !in explicit) {
            automatic.add(animeId)
        }
    }

    fun poll(): Batch? {
        explicit.entries.lastOrNull()?.let { entry ->
            val batch = Batch(entry.key, true, entry.value)
            explicit.remove(batch.animeId)
            return batch
        }
        automatic.firstOrNull()?.let {
            automatic.remove(it)
            return Batch(it, false)
        }
        return null
    }

    fun contains(animeId: Long): Boolean = animeId in explicit || animeId in automatic
    fun isExplicit(animeId: Long): Boolean = animeId in explicit
    fun shouldYield(batch: Batch): Boolean = explicit.any { (id, order) ->
        id != batch.animeId && order > batch.priorityOrder
    }

    fun defer(batch: Batch) {
        explicit.remove(batch.animeId)
        automatic.add(batch.animeId)
    }
}

/** New media or a removed thumbnail association is work; our own publications are not. */
internal fun <K> shouldScheduleAutomaticThumbnailBatch(
    previous: Map<K, String?>?,
    current: Map<K, String?>,
): Boolean = current.isNotEmpty() && (previous == null ||
    current.keys != previous.keys ||
    current.any { (key, path) ->
        path.isNullOrBlank() && !previous[key].isNullOrBlank()
    })

@Keep
data class ReiAnixEpisodeDeletionRequest(
    val systemRequest: android.app.PendingIntent?,
    val pendingMediaStoreItems: List<Pair<Long, String>> = emptyList(),
)

@Keep
class ReiAnixLibraryViewModel(
    context: Context,
    dependencies: ReiAnixAppDependencies? = null,
) :
    ReiAnixViewModel<ReiAnixLibraryUiState>() {
    private val appContext = context.applicationContext

    private fun localizedMessage(@androidx.annotation.StringRes id: Int, vararg args: Any): String =
        ReiAnixAppLocales.localizedContext(appContext).getString(id, *args)
    /** Loaded only when Collections or Roulette is opened; canonical SQLite preference ownership. */
    val personalCollectionsRepository: ReiAnixPersonalCollectionsRepository by lazy(LazyThreadSafetyMode.NONE) {
        ReiAnixPersonalCollectionsRepository(appContext)
    }
    private val appDependencies = dependencies ?: ReiAnixAppDependencies.existingOrNull(appContext)
    private val traceMoeRequestsInFlight = ConcurrentHashMap.newKeySet<Long>()
    private val traceMoeRequestJobs = ConcurrentHashMap<Long, Job>()
    private val traceMoeCancellationRequested = ConcurrentHashMap.newKeySet<Long>()
    private val _traceMoeIdentificationStates =
        MutableStateFlow<Map<Long, ReiAnixTraceMoeIdentificationUiState>>(emptyMap())
    val traceMoeIdentificationStates: StateFlow<Map<Long, ReiAnixTraceMoeIdentificationUiState>> =
        _traceMoeIdentificationStates.asStateFlow()

    private fun publishTraceMoeIdentificationState(
        animeId: Long,
        state: ReiAnixTraceMoeIdentificationUiState,
    ) {
        _traceMoeIdentificationStates.value = _traceMoeIdentificationStates.value + (animeId to state)
    }

    // The former main.py player_launch_inflight flag allowed only one handoff to
    // be pending at a time. Keep that guarantee while MainActivity validates and
    // acknowledges the URI request.
    private val nativePlayerHandoffLock = Any()
    private var pendingNativePlayerHandoffRequestId: String? = null

    private val missingArtworkRetryLock = AtomicBoolean(false)
    private val _missingArtworkRetryState = MutableStateFlow(ReiAnixMissingArtworkRetryUiState())
    val missingArtworkRetryState: StateFlow<ReiAnixMissingArtworkRetryUiState> =
        _missingArtworkRetryState.asStateFlow()

    /** Process-owned bootstrap state is observable by Compose without transferring lifecycle ownership. */
    val bootstrapState: StateFlow<ReiAnixBootstrapState> =
        appDependencies?.bootstrap?.state ?: MutableStateFlow(ReiAnixBootstrapState())

    
    companion object {
        private const val TAG = "ReiAnixLibraryViewModel"
        const val DERIVED_FLOW_STOP_TIMEOUT_MS = 5_000L
        const val SEARCH_DEBOUNCE_MS = 180L

        internal fun projectHomeState(state: ReiAnixLibraryUiState): ReiAnixHomeLibraryUiState =
            ReiAnixHomeLibraryUiState.from(state)

        internal fun projectDetailsState(
            state: ReiAnixLibraryUiState,
            animeId: Long,
        ): ReiAnixDetailsUiState =
            ReiAnixDetailsUiStateProjection.from(state, animeId)

        internal fun projectMyListAnimes(
            animes: List<com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel>,
            selectedFilter: ReiAnixMyListFilter,
        ): List<com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel> {
            val saved = animes.asSequence().filter { it.favorite }
            val filtered = when (selectedFilter) {
                ReiAnixMyListFilter.ALL,
                ReiAnixMyListFilter.FAVORITES,
                -> saved
                ReiAnixMyListFilter.WATCHING ->
                    saved.filter { it.isWatching }
                ReiAnixMyListFilter.COMPLETED ->
                    saved.filter { it.isCompleted }
            }
            return filtered
                .sortedWith(
                    compareBy<com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel> {
                        it.title.trim().lowercase()
                    }.thenBy { it.id },
                )
                .toList()
        }
    }

    private data class NativeCatalogState(
        val status: com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus =
            com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING,
        val catalog: ReiAnixCatalogProjection = ReiAnixCatalogProjection(),
        val continueWatching: List<ReiAnixContinueWatchingUiModel> = emptyList(),
        val error: String? = null,
        // Artwork publications change card presentation, not SQLite result membership.
        val searchRevision: Long = 0L,
        val profileDataRevision: Long = 0L,
        val revision: Long = 0L,
        val patchedAnimeIds: Set<Long>? = null,
        // Terminal scans acknowledged by the same canonical read that publishes the catalog.
        val reconciledScans: Map<String, Long?> = emptyMap(),
    ) {
        val animes: List<ReiAnixAnimeUiModel> get() = catalog.animes
    }

    // Sharing jobs use the same ViewModel lifecycle, including cleanup on destruction.
    private val projectionScope = CoroutineScope(viewModelScope.coroutineContext + Dispatchers.Default)
    private val nativeCatalogState = MutableStateFlow(
        NativeCatalogState(reconciledScans = terminalLibraryScans(NativeScanController.progress.value)),
    )
    internal val profileDataChanges: Flow<Long> = nativeCatalogState
        .map { it.profileDataRevision }
        .distinctUntilChanged()
    private val nativeCatalogReloadMutex = Mutex()
    // All catalog and Details requests share this one serial extraction lane.
    private val episodeThumbnailQueue = EpisodeThumbnailQueue()
    private val episodeThumbnailWake = Channel<Unit>(Channel.CONFLATED)
    private val episodeThumbnailForeground = MutableStateFlow(appDependencies == null)
    private data class ThumbnailMediaRevision(
        val id: Long,
        val source: String,
        val identity: String?,
        val size: Long?,
        val modified: Double?,
    )
    private data class ThumbnailCatalogRevision(
        val anime: com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel,
        val episodes: Map<ThumbnailMediaRevision, String?>,
    )
    private data class TraceMoeSampleSession(
        val channel: Channel<TraceMoeEpisodeSample>,
        val queuedEpisodeIds: MutableSet<Long>,
        val job: Job,
    )
    private val traceMoeSampleSessions = ConcurrentHashMap<Long, TraceMoeSampleSession>()
    // Completes only after the active thumbnail batch and any requested rerun have settled.
    private val episodeThumbnailBatchCompletions = ConcurrentHashMap<Long, CompletableDeferred<Unit>>()
    // Buffer artwork publications while the canonical catalog is being restored.
    private val traceMoePublicationQueue = Channel<ReiAnixArtworkPublication>(Channel.UNLIMITED)
    private data class EpisodeThumbnailWorkItem(
        val episode: com.reianix.reianix_local.ui.model.ReiAnixEpisodeUiModel,
        val rawSource: String,
        val existingPath: String?,
        val existingIsUsable: Boolean,
        val requiresGeneration: Boolean,
        val oldAssociationInvalidated: Boolean,
    )
    // Legacy runtime callbacks can invalidate the same projection many times in a burst.
    // A conflated channel keeps one follow-up reload instead of launching dozens of
    // identical SQLite catalog reads while the previous reload is still in flight.
    private val projectionRefreshRequests = Channel<Unit>(Channel.CONFLATED)
    private val nativePageGeneration = AtomicLong(0L)
    // Cancel superseded SQLite page requests rather than merely discarding their results.
    private var nativePageJob: Job? = null
    private val nativePagedLibraryState = MutableStateFlow(ReiAnixLibraryPagedUiState())

    private val repository = ReiAnixLibraryRepository(context)
    /**
     * All native library consumers below share one repository/database instance.
     * The legacy repository remains only for projection/IPC operations that have
     * not yet been migrated; it is not the writer for favorite/watched mutations.
     */
    private val nativeLibraryRepository = dependencies?.sqliteLibraryRepository
        ?: com.reianix.reianix_local.data.sqlite.ReiAnixSqliteLibraryRepository(context)
    /** Shared native genre identity service; uses the same canonical SQLite object. */
    private val nativeGenreRegistry = dependencies?.genreRegistry
        ?: ReiAnixGenreRegistry(nativeLibraryRepository.database)
    private val nativeLibraryQueries = dependencies?.libraryQueryService
        ?: ReiAnixLibraryQueryService(context, nativeLibraryRepository)
    private val nativeLibraryService = dependencies?.libraryService
        ?: ReiAnixLibraryService(nativeLibraryRepository)
    private val personalListService = dependencies?.personalListService
        ?: com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService(
            nativeLibraryRepository.database,
            nativeLibraryRepository,
        )
    private val consumptionService = dependencies?.consumptionService
        ?: com.reianix.reianix_local.data.sqlite.ReiAnixConsumptionService(nativeLibraryRepository)
    /** Native projection-only discovery rules use the same canonical library repository. */
    private val nativeLibraryDiscovery = dependencies?.libraryDiscoveryService
        ?: ReiAnixLibraryDiscoveryService(nativeLibraryRepository)

    private val _personalListMutationError = MutableStateFlow<String?>(null)
    val personalListMutationError: StateFlow<String?> = _personalListMutationError.asStateFlow()

    /** Dismisses a Home-owned error after the user has seen the failed list mutation. */
    fun clearPersonalListMutationError() {
        _personalListMutationError.value = null
    }

    private val _consumptionMutationError = MutableStateFlow<String?>(null)
    val consumptionMutationError: StateFlow<String?> = _consumptionMutationError.asStateFlow()
    /** SAF mutations operate only on persisted, user-authorized content URIs. */
    private val nativeFileOperations = SafFileOperations(context.applicationContext)

    fun authorizedSafTreeUris(): List<Uri> = nativeFileOperations.authorizedTreeUris()
    fun safTreeDisplayName(uri: Uri): String = nativeFileOperations.treeDisplayName(uri)

    suspend fun listSafDirectory(uri: Uri): SafFileOperations.ResultOrItems =
        nativeFileOperations.list(uri)

    suspend fun createSafDirectory(parentUri: Uri, name: String): SafFileOperations.Result =
        nativeFileOperations.createDirectory(parentUri, name)

    private suspend fun enqueueSafIdentityReconciliation(
        oldUri: Uri,
        result: SafFileOperations.Result,
        operation: String,
    ): SafFileOperations.Result {
        if (result !is SafFileOperations.Result.Success) return result
        val treeUri = result.treeUri
            ?: return SafFileOperations.Result.Failure(
                SafFileOperations.FailureKind.PARTIAL,
                "A mutação SAF foi confirmada, mas não foi possível identificar a árvore para reconciliar o catálogo. Verifique a biblioteca antes de repetir.",
                oldUri,
                result.uri,
                recoverable = true,
            )

        return try {
            // Do not re-key a row while a scan of this same tree can still publish
            // a snapshot containing the old provider URI.
            val scanKey = "saf:$treeUri"
            val activeScanId = NativeScanController.activeScanId(scanKey)
            if (activeScanId != null) {
                NativeScanController.progress.first { snapshots ->
                    snapshots[activeScanId]?.state?.isTerminal == true
                }
            }

            val reconciliation = withContext(Dispatchers.IO) {
                nativeLibraryService.reconcileSafDocumentIdentityChange(
                    oldUri = oldUri.toString(),
                    newUri = result.uri.toString(),
                    name = result.name,
                    treeUri = treeUri.toString(),
                )
            }
            val reconciliationStatus = reconciliation.optString("status", "unknown")
            if (reconciliationStatus !in setOf("reconciled", "already_reconciled")) {
                Log.w(
                    "ReiAnixStorage",
                    "SAF identity reconciliation not applied operation=$operation status=$reconciliationStatus",
                )
                return SafFileOperations.Result.Failure(
                    SafFileOperations.FailureKind.PARTIAL,
                    "A operação no provedor foi confirmada, mas não foi possível provar a correspondência no catálogo ($reconciliationStatus). O registro existente foi preservado; verifique a biblioteca antes de repetir.",
                    oldUri,
                    result.uri,
                    recoverable = true,
                )
            }

            // This event now informs Python/UI only. The canonical URI mutation has
            // already committed in Kotlin and must never be repeated by LibraryStore.
            val event = JSONObject()
                .put("type", "saf_document_identity_change")
                .put(
                    "payload",
                    JSONObject()
                        .put("operation", operation)
                        .put("treeUri", treeUri.toString())
                        .put("oldUri", oldUri.toString())
                        .put("newUri", result.uri.toString())
                        .put("name", result.name)
                        .put("status", reconciliationStatus)
                        .put("episodeId", reconciliation.optLong("episode_id", -1L))
                        .put("nativeIdentityOwner", true),
                )
            val queued = withContext(Dispatchers.IO) {
                NativeMailbox.write(appContext, event)
            }
            if (queued) {
                result.copy(catalogReconciliationQueued = true)
            } else {
                SafFileOperations.Result.Failure(
                    SafFileOperations.FailureKind.PARTIAL,
                    "A URI do catálogo foi atualizada, mas a notificação de atualização da interface não pôde ser enfileirada. A mídia não foi removida; abra a biblioteca novamente para atualizar a projeção.",
                    oldUri,
                    result.uri,
                    recoverable = true,
                )
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e("ReiAnixStorage", "SAF identity reconciliation failed after provider mutation", error)
            SafFileOperations.Result.Failure(
                SafFileOperations.FailureKind.PARTIAL,
                "A operação no provedor foi confirmada, mas a reconciliação canônica falhou. O registro existente foi preservado; verifique a biblioteca antes de repetir.",
                oldUri,
                result.uri,
                recoverable = true,
            )
        }
    }

    suspend fun renameSafItem(uri: Uri, newName: String): SafFileOperations.Result {
        val result = nativeFileOperations.rename(uri, newName)
        return enqueueSafIdentityReconciliation(uri, result, "rename")
    }

    suspend fun moveSafItem(uri: Uri, destinationDirectoryUri: Uri): SafFileOperations.Result {
        val result = nativeFileOperations.move(uri, destinationDirectoryUri)
        return enqueueSafIdentityReconciliation(uri, result, "move")
    }

    suspend fun deleteSafItem(uri: Uri): SafFileOperations.Result =
        nativeFileOperations.delete(uri)

    /** A null request means SAF has already confirmed and reconciled the deletion. */
    suspend fun requestEpisodeDeletion(episodeId: Long, expectedPath: String): android.app.PendingIntent? {
        val episode = nativeLibraryRepository.getEpisode(episodeId)
            ?: error("O episódio não está mais na biblioteca.")
        check(episode.path == expectedPath && episode.missing != true &&
            episode.availabilityState.orEmpty().let { it.isBlank() || it == "available" }) {
            "O arquivo mudou ou não está mais disponível. Atualize a biblioteca."
        }
        val uri = Uri.parse(expectedPath)
        if (android.provider.DocumentsContract.isDocumentUri(appContext, uri)) {
            withContext(kotlinx.coroutines.NonCancellable) {
                when (val result = nativeFileOperations.delete(uri, filesOnly = true)) {
                    is SafFileOperations.Result.Success -> finishConfirmedEpisodeDeletion(episodeId, expectedPath)
                    is SafFileOperations.Result.Failure -> error(result.message)
                }
            }
            return null
        }
        check(uri.scheme == "content" && uri.authority == "media" &&
            uri.pathSegments.lastOrNull()?.toLongOrNull()?.let { it > 0 } == true) {
            "Este arquivo não possui uma URI de exclusão autorizada. Selecione sua pasta novamente."
        }
        check(android.os.Build.VERSION.SDK_INT >= 30) {
            "Nesta versão do Android, selecione a pasta do episódio para autorizar a exclusão."
        }
        return withContext(Dispatchers.IO) {
            val mime = appContext.contentResolver.getType(uri)
            check(mime?.startsWith("video/") == true) { "O item não é um vídeo disponível." }
            android.provider.MediaStore.createDeleteRequest(appContext.contentResolver, listOf(uri))
        }
    }

    /** Permanently deletes selected local files through the existing authorized storage providers. */
    suspend fun requestEpisodesDeletion(items: List<Pair<Long, String>>): ReiAnixEpisodeDeletionRequest {
        require(items.isNotEmpty()) { "Selecione pelo menos um episódio." }
        require(items.map { it.first }.distinct().size == items.size) { "A seleção contém episódios duplicados." }
        data class PreparedItem(val id: Long, val path: String, val uri: Uri, val saf: Boolean)
        val prepared = items.map { (id, path) ->
            require(id > 0L && path.isNotBlank()) { "A seleção contém um episódio sem arquivo válido." }
            val episode = nativeLibraryRepository.getEpisode(id)
                ?: error("Um dos episódios selecionados não está mais na biblioteca.")
            check(episode.path == path && episode.missing != true &&
                episode.availabilityState.orEmpty().let { it.isBlank() || it == "available" }) {
                "Um dos arquivos mudou ou não está mais disponível. Atualize a biblioteca."
            }
            val uri = Uri.parse(path)
            val saf = android.provider.DocumentsContract.isDocumentUri(appContext, uri)
            if (!saf) {
                check(uri.scheme == "content" && uri.authority == "media" &&
                    uri.pathSegments.lastOrNull()?.toLongOrNull()?.let { it > 0L } == true) {
                    "Um dos arquivos não possui uma URI de exclusão autorizada. Selecione sua pasta novamente."
                }
                check(android.os.Build.VERSION.SDK_INT >= 30) {
                    "Nesta versão do Android, selecione a pasta do episódio para autorizar a exclusão."
                }
            }
            PreparedItem(id, path, uri, saf)
        }
        check(prepared.map { it.saf }.distinct().size == 1) {
            "Os episódios selecionados usam origens de armazenamento diferentes. Faça a exclusão em grupos separados."
        }
        val safItems = prepared.filter { it.saf }
        if (safItems.isNotEmpty()) {
            withContext(kotlinx.coroutines.NonCancellable) {
                val confirmed = mutableListOf<Pair<Long, String>>()
                try {
                    for (item in safItems) {
                        when (val result = nativeFileOperations.delete(item.uri, filesOnly = true)) {
                            is SafFileOperations.Result.Success -> confirmed += item.id to item.path
                            is SafFileOperations.Result.Failure -> error(result.message)
                        }
                    }
                } finally {
                    if (confirmed.isNotEmpty()) finishConfirmedEpisodeDeletions(confirmed)
                }
            }
        }
        val mediaStoreItems = prepared.filterNot { it.saf }
        if (mediaStoreItems.isEmpty()) return ReiAnixEpisodeDeletionRequest(systemRequest = null)
        val pendingIntent = withContext(Dispatchers.IO) {
            mediaStoreItems.forEach { item ->
                check(appContext.contentResolver.getType(item.uri)?.startsWith("video/") == true) {
                    "Um dos itens selecionados não é um vídeo disponível."
                }
            }
            android.provider.MediaStore.createDeleteRequest(appContext.contentResolver, mediaStoreItems.map { it.uri })
        }
        return ReiAnixEpisodeDeletionRequest(pendingIntent, mediaStoreItems.map { it.id to it.path })
    }

    /** Compatibility wrapper for callers that delete a single MediaStore episode. */
    suspend fun completeMediaStoreEpisodeDeletion(episodeId: Long, expectedPath: String) {
        completeMediaStoreEpisodeDeletions(listOf(episodeId to expectedPath))
    }

    /** RESULT_OK confirms all selected MediaStore URIs before deleting their SQLite rows. */
    suspend fun completeMediaStoreEpisodeDeletions(items: List<Pair<Long, String>>) {
        require(items.isNotEmpty()) { "Nenhum arquivo aguardava confirmação do Android." }
        require(items.map { it.first }.distinct().size == items.size) { "A confirmação contém episódios duplicados." }
        withContext(kotlinx.coroutines.NonCancellable) {
            items.forEach { (_, path) ->
                val uri = Uri.parse(path)
                check(uri.scheme == "content" && uri.authority == "media") {
                    "A confirmação contém uma URI que não pertence ao MediaStore."
                }
                val stillPresent = withContext(Dispatchers.IO) {
                    appContext.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { it.moveToFirst() }
                }
                check(stillPresent == false) {
                    "Não foi possível confirmar a exclusão de todos os arquivos. Atualize a biblioteca."
                }
            }
            finishConfirmedEpisodeDeletions(items)
        }
    }

    private suspend fun finishConfirmedEpisodeDeletion(episodeId: Long, expectedPath: String) {
        finishConfirmedEpisodeDeletions(listOf(episodeId to expectedPath))
    }

    private suspend fun finishConfirmedEpisodeDeletions(items: List<Pair<Long, String>>) {
        var failure: Exception? = null
        items.forEach { (id, path) ->
            try {
                check(nativeLibraryRepository.removeConfirmedDeletedEpisode(id, path)) {
                    "Um arquivo foi excluído, mas o registro mudou. Atualize a biblioteca."
                }
            } catch (error: Exception) { if (failure == null) failure = error }
        }
        refreshNativeCatalog()
        failure?.let { throw it }
    }


    /** Native replacement for legacy local release timeline calculations. */
    suspend fun queryNativeTimelineGroups() = nativeLibraryDiscovery.timelineGroups()

    /** Native replacement for the local duration anomaly report; does not mutate playback state. */
    suspend fun queryNativeDurationAnomalies(animeId: Long? = null) =
        nativeLibraryDiscovery.durationAnomalies(animeId)

    /** Native replacement for the remaining-time marathon projection. */
    suspend fun queryNativeMarathonPlan(animeId: Long, currentPath: String? = null) =
        nativeLibraryDiscovery.marathonPlan(animeId, currentPath)

    suspend fun queryNativeAnime(id: Long): ReiAnixLibraryQueryResult<ReiAnixAnimeRecord> =
        nativeLibraryQueries.animeById(id)

    suspend fun queryNativeEpisodes(animeId: Long): ReiAnixLibraryQueryResult<List<ReiAnixEpisodeRecord>> =
        nativeLibraryQueries.episodesForAnime(animeId)

    suspend fun queryNativeEpisode(id: Long): ReiAnixLibraryQueryResult<ReiAnixEpisodeRecord> =
        nativeLibraryQueries.episodeById(id)

    suspend fun queryNativeRecentlyPlayed(
        limit: Int = ReiAnixLibraryQueryService.DEFAULT_PAGE_SIZE,
    ): ReiAnixLibraryQueryResult<List<ReiAnixEpisodeRecord>> =
        nativeLibraryQueries.recentlyPlayed(limit)

    suspend fun queryNativeFolders(): ReiAnixLibraryQueryResult<List<ReiAnixFolderRecord>> =
        nativeLibraryQueries.folders()

    private val _nativeFoldersState = MutableStateFlow(ReiAnixNativeFoldersUiState())
    val nativeFoldersState: StateFlow<ReiAnixNativeFoldersUiState> = _nativeFoldersState.asStateFlow()
    private var nativeFoldersJob: Job? = null

    /** Refreshes the read-only SQLite folder view without changing folder ownership or SAF grants. */
    fun refreshNativeFolders() {
        nativeFoldersJob?.cancel()
        _nativeFoldersState.value = ReiAnixNativeFoldersUiState(
            status = ReiAnixNativeFoldersStatus.LOADING,
        )
        nativeFoldersJob = viewModelScope.launch {
            val result = queryNativeFolders()
            _nativeFoldersState.value = when (result) {
                is ReiAnixLibraryQueryResult.Success -> ReiAnixNativeFoldersUiState(
                    status = ReiAnixNativeFoldersStatus.READY,
                    folders = result.value.map { folder ->
                        ReiAnixNativeFolderUiModel(name = folder.name, path = folder.path)
                    },
                )
                is ReiAnixLibraryQueryResult.Empty -> ReiAnixNativeFoldersUiState(
                    status = ReiAnixNativeFoldersStatus.EMPTY,
                )
                is ReiAnixLibraryQueryResult.NotFound -> ReiAnixNativeFoldersUiState(
                    status = ReiAnixNativeFoldersStatus.NOT_FOUND,
                )
                is ReiAnixLibraryQueryResult.Failure -> ReiAnixNativeFoldersUiState(
                    status = ReiAnixNativeFoldersStatus.ERROR,
                )
            }
        }
    }

    suspend fun queryNativeArtwork(
        animeId: Long,
    ): ReiAnixLibraryQueryResult<List<ReiAnixArtworkRecord>> =
        nativeLibraryQueries.artworkForAnime(animeId)
    override val uiState: StateFlow<ReiAnixLibraryUiState> = combine(
        repository.state,
        nativeCatalogState,
        NativeScanController.progress,
    ) { bridgeState, catalog, scans ->
        val mergedStatus = when {
            catalog.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING ->
                if (bridgeState.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.ERROR) {
                    bridgeState.status
                } else {
                    com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING
                }
            catalog.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.ERROR &&
                catalog.animes.isNotEmpty() ->
                com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.READY
            else -> catalog.status
        }

        // Current Android scan progress and terminal status come from the native
        // coordinator. The compatibility snapshot still owns storage/onboarding,
        // but can no longer leave Compose in "scanning" after Kotlin has finished.
        val safScans = scans.values.filter { it.source.equals("saf", ignoreCase = true) }
        val activeSafScan = safScans
            .filter { !it.state.isTerminal }
            .maxByOrNull { it.startedAtMillis }
        val latestSafScan = safScans
            .maxByOrNull { it.finishedAtMillis ?: it.startedAtMillis }
        val selectedScan = activeSafScan ?: latestSafScan
        val nativeScanState = when (selectedScan?.state) {
            ScanLifecycleState.PREPARING -> "PREPARING"
            ScanLifecycleState.RUNNING -> "RUNNING"
            ScanLifecycleState.CANCELLATION_REQUESTED -> "CANCELLING"
            ScanLifecycleState.CANCELLED -> "CANCELLED"
            ScanLifecycleState.SUCCEEDED -> "COMPLETED"
            ScanLifecycleState.PARTIAL -> "PARTIAL"
            ScanLifecycleState.FAILED -> "FAILED"
            ScanLifecycleState.IDLE, null -> bridgeState.scanState
        }
        val nativeLastScanStatus = when (latestSafScan?.state) {
            ScanLifecycleState.CANCELLED -> "CANCELLED"
            ScanLifecycleState.SUCCEEDED -> "COMPLETED"
            ScanLifecycleState.PARTIAL -> "PARTIAL"
            ScanLifecycleState.FAILED -> "FAILED"
            else -> bridgeState.lastScanStatus
        }
        val nativeScanInProgress = when {
            latestSafScan == null -> bridgeState.scanInProgress
            else -> activeSafScan != null
        }

        bridgeState.copy(
            status = mergedStatus,
            animes = catalog.animes,
            continueWatching = catalog.continueWatching,
            scanInProgress = nativeScanInProgress,
            scanState = nativeScanState,
            lastScanStatus = nativeLastScanStatus,
            // Availability still describes the configured storage/source contract;
            // a successful SQLite read must not masquerade as granted storage access.
            sourceAvailable = bridgeState.sourceAvailable,
            sourceState = bridgeState.sourceState,
            error = catalog.error ?: bridgeState.error,
        )
    }.stateIn(
        projectionScope,
        SharingStarted.Eagerly,
        repository.state.value.copy(
            status = com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING,
            animes = emptyList(),
            continueWatching = emptyList(),
        ),
    )

    /** Filtered Library pages are now projected from Kotlin records read from canonical SQLite. */
    val pagedLibraryState: StateFlow<ReiAnixLibraryPagedUiState> = nativePagedLibraryState.asStateFlow()

    private var libraryFilterJob: Job? = null
    private var lastPersonalFilterKey = ReiAnixLibraryFilters().personalFilterKey

    // These values are projections of the persisted SettingsStore preferences,
    // not another preference store. The settings StateFlow remains canonical.
    private var configuredLibraryPageSize: Int = REIANIX_LIBRARY_ALL_ITEMS
    private var appliedLibrarySortDefault: String = "added_desc"

    private fun librarySortLabelForSetting(value: String): String = when (value) {
        "title_asc" -> ReiAnixLibrarySort.TITLE_ASC.label
        "title_desc" -> ReiAnixLibrarySort.TITLE_DESC.label
        "recently_watched" -> ReiAnixLibrarySort.RECENTLY_WATCHED.label
        else -> ReiAnixLibrarySort.RECENT.label
    }

    fun applyLibraryPageSize(value: Int) {
        val normalized = value.takeIf { it in setOf(REIANIX_LIBRARY_ALL_ITEMS, 24, 36, 48, 72) }
            ?: REIANIX_LIBRARY_ALL_ITEMS
        if (configuredLibraryPageSize == normalized) return
        configuredLibraryPageSize = normalized
        // The first canonical read will build the requested page. Avoid an
        // empty reset/query while it is still restoring the catalog.
        if (nativeCatalogState.value.status == ReiAnixLibraryLoadStatus.LOADING) {
            nativePagedLibraryState.update { it.copy(pageSize = normalized) }
            return
        }
        val filters = libraryFilters.value
        loadNativeLibraryPage(
            page = 0,
            pageSize = configuredLibraryPageSize,
            query = filters.query,
            genre = filters.selectedGenreKey ?: "Todos",
            sort = filters.sort,
            favoritesOnly = filters.favoritesOnly,
            watchingOnly = filters.watchingOnly,
            completedOnly = filters.completedOnly,
            reset = true,
        )
    }

    fun applyLibrarySortDefault(value: String) {
        val normalized = value.takeIf {
            it in setOf("added_desc", "title_asc", "title_desc", "recently_watched")
        } ?: "added_desc"
        if (normalized == appliedLibrarySortDefault) return

        val previousDefaultLabel = librarySortLabelForSetting(appliedLibrarySortDefault)
        val nextDefaultLabel = librarySortLabelForSetting(normalized)
        appliedLibrarySortDefault = normalized

        // A changed default follows the preference only while the current order
        // still equals the previously applied default. A custom transient sort
        // selected by the user is not silently discarded.
        val current = libraryFilters.value
        if (current.sort == previousDefaultLabel && current.sort != nextDefaultLabel) {
            _libraryFilters.value = current.copy(sort = nextDefaultLabel)
        }
    }

    /**
     * Canonical immutable catalog projection.
     *
     * All catalog-derived screens consume this flow instead of re-running
     * against the full UiState for unrelated scan/command/error emissions.
     * The underlying entities still come exclusively from the repository's
     * single canonical snapshot.
     */
    private val canonicalCatalog: StateFlow<List<com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel>> =
        uiState
            .map { it.animes }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .stateIn(
                projectionScope,
                SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
                uiState.value.animes,
            )

    private val homeAvailability = uiState.map { state ->
        ReiAnixHomeLibraryUiState(
            status = if (state.scanInProgress && state.animes.isEmpty() && state.status == ReiAnixLibraryLoadStatus.EMPTY) {
                ReiAnixLibraryLoadStatus.LOADING
            } else state.status,
            sourceAvailable = state.sourceAvailable,
            sourceState = state.sourceState,
            error = state.error,
        )
    }.distinctUntilChanged()

    // Keep lightweight Home data prepared even before the route is mounted.
    // Section membership remains independent of visual changes (covers and badges).
    private var previousHomeContent = ReiAnixHomeLibraryUiState()
    private var previousHomeRanks: Map<Int, AniListHomeRank> = emptyMap()
    private val homeRankCache = ReiAnixHomeRankCache(appContext)
    private val homeRanks = nativeCatalogState.map { state ->
        state.catalog.entries.asSequence()
            .filter { it.home.availableContentCount > 0 && it.home.mediaKind != com.reianix.reianix_local.ui.model.ReiAnixMediaKind.VIDEO }
            .mapNotNull { it.home.aniListId?.takeIf { id -> id > 0 } }
            .toSet()
    }.distinctUntilChanged().transformLatest { ids ->
        if (ids.isEmpty()) {
            emit(emptyMap<Int, AniListHomeRank>())
            return@transformLatest
        }
        emit(homeRankCache.read(ids))
        val service = appDependencies?.aniListIntegrationService ?: return@transformLatest
        delay(2_500L)
        while (true) {
            emit(homeRankCache.refresh(ids, service))
            delay(24 * 60 * 60 * 1000L)
        }
    }.stateIn(projectionScope, SharingStarted.Eagerly, emptyMap<Int, AniListHomeRank>())

    private val homeContent = combine(nativeCatalogState.map { it.catalog }.distinctUntilChanged(), homeRanks) { catalog, ranks ->
            val previous = previousHomeContent
            val entries = catalog.entries
            val sectionsCurrent = previousHomeRanks == ranks && previous.sections?.hasCurrentNewEpisodes() == true
            previousHomeRanks = ranks
            if (sectionsCurrent && entries.size == previous.animes.size &&
                entries.indices.all { entries[it].home === previous.animes[it] }
            ) return@combine previous

            val animes = entries.map { it.home }
            val sameSections = sectionsCurrent && animes.size == previous.animes.size &&
                animes.indices.all { index ->
                    val before = previous.animes[index]
                    val after = animes[index]
                    before === after || before.sameHomeSectionInputs(after)
                }
            ReiAnixHomeLibraryUiState(
                animes = animes,
                sections = if (sameSections) previous.sections else buildReiAnixHomeSections(animes, ranks),
                animesById = animes.associateBy { it.id },
            ).also { previousHomeContent = it }
        }.distinctUntilChanged()

    val homeState: StateFlow<ReiAnixHomeLibraryUiState> = combine(homeContent, homeAvailability) { content, availability ->
        availability.copy(animes = content.animes, sections = content.sections, animesById = content.animesById)
    }.stateIn(projectionScope, SharingStarted.Eagerly, ReiAnixHomeLibraryUiState())

    private val _libraryFilters = MutableStateFlow(ReiAnixLibraryFilters())

    val libraryFilters: StateFlow<ReiAnixLibraryFilters> = _libraryFilters.asStateFlow()

    val libraryGenres: StateFlow<List<ReiAnixGenreUiModel>> = canonicalCatalog
        .map { animes ->
            ReiAnixGenreNames.options(animes.flatMap { it.genres })
        }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.Eagerly,
            emptyList(),
        )

    /** Background startup scans keep the catalog current but are not user pull-to-refresh gestures. */
    val isRefreshing: StateFlow<Boolean> = uiState
        .map { state ->
            isExplicitLibraryRefresh(state.lastCommandAction, state.lastCommandStatus)
        }
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            false,
        )

    private val libraryAvailabilitySource: StateFlow<ReiAnixLibraryPresentationUiState> = uiState
        .map { state ->
            ReiAnixLibraryPresentationUiState(
                status = state.status,
                sourceAvailable = state.sourceAvailable,
                sourceState = state.sourceState,
                scanInProgress = state.scanInProgress,
                scanState = state.scanState,
                error = state.error,
            )
        }
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            ReiAnixLibraryPresentationUiState(),
        )

    private data class CatalogCounts(
        val animeCount: Int,
        val availableEpisodeCount: Int,
        val favoriteCount: Int,
        val reconciledScans: Map<String, Long?> = emptyMap(),
        val status: ReiAnixLibraryLoadStatus = ReiAnixLibraryLoadStatus.LOADING,
    )

    private val catalogCounts: StateFlow<CatalogCounts> = nativeCatalogState
        .map { catalog ->
            val animes = catalog.animes
            CatalogCounts(
                animeCount = animes.size,
                availableEpisodeCount = animes.sumOf { it.availableContentCount },
                favoriteCount = animes.count { it.favorite },
                reconciledScans = catalog.reconciledScans,
                status = catalog.status,
            )
        }
        .distinctUntilChanged()
        // Counting all episodes is a catalog-change operation, never a frame-time UI task.
        .flowOn(Dispatchers.Default)
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            CatalogCounts(animeCount = 0, availableEpisodeCount = 0, favoriteCount = 0),
        )

    val libraryPresentationState: StateFlow<ReiAnixLibraryPresentationUiState> = combine(
        libraryAvailabilitySource,
        catalogCounts,
        pagedLibraryState,
        NativeScanController.progress,
    ) { source, counts, page, scans ->
        val canonicalReady = counts.animeCount > 0
        val awaitingCatalog = hasUnpublishedLibraryScan(terminalLibraryScans(scans), counts.reconciledScans)
        val scanning = source.scanInProgress || scans.values.any {
            it.source.equals("saf", ignoreCase = true) && !it.state.isTerminal
        } || awaitingCatalog
        val dataState = when {
            canonicalReady && page.error != null ->
                ReiAnixLibraryDataState.CANONICAL_READY_PAGE_ERROR
            canonicalReady && page.isLoading ->
                ReiAnixLibraryDataState.CANONICAL_READY_PAGE_LOADING
            canonicalReady && page.animes.isNotEmpty() ->
                ReiAnixLibraryDataState.CANONICAL_READY_PAGE_READY
            canonicalReady ->
                ReiAnixLibraryDataState.CANONICAL_READY
            source.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE ||
                source.sourceState.uppercase() in setOf("UNAVAILABLE", "NOT_CONFIGURED") ->
                ReiAnixLibraryDataState.SOURCE_UNAVAILABLE
            awaitingCatalog ->
                ReiAnixLibraryDataState.INITIAL_LOADING
            counts.status == ReiAnixLibraryLoadStatus.ERROR ||
                source.status == ReiAnixLibraryLoadStatus.ERROR ->
                ReiAnixLibraryDataState.CANONICAL_ERROR
            counts.status == ReiAnixLibraryLoadStatus.LOADING ||
                source.status == ReiAnixLibraryLoadStatus.LOADING ->
                ReiAnixLibraryDataState.INITIAL_LOADING
            source.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.EMPTY ->
                ReiAnixLibraryDataState.CANONICAL_EMPTY
            else ->
                ReiAnixLibraryDataState.INITIAL_LOADING
        }
        val status = when (dataState) {
            ReiAnixLibraryDataState.CANONICAL_ERROR ->
                com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.ERROR
            ReiAnixLibraryDataState.CANONICAL_EMPTY ->
                com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.EMPTY
            ReiAnixLibraryDataState.SOURCE_UNAVAILABLE ->
                com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE
            else -> if (canonicalReady) {
                ReiAnixLibraryLoadStatus.READY
            } else if (awaitingCatalog || counts.status == ReiAnixLibraryLoadStatus.LOADING) {
                ReiAnixLibraryLoadStatus.LOADING
            } else {
                source.status
            }
        }
        source.copy(
            status = status,
            scanInProgress = scanning,
            scanState = if (awaitingCatalog && !source.scanInProgress) "RUNNING" else source.scanState,
            dataState = dataState,
            error = page.error ?: source.error,
            animeCount = counts.animeCount,
            availableEpisodeCount = counts.availableEpisodeCount,
            favoriteCount = counts.favoriteCount,
        )
    }
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.Eagerly,
            ReiAnixLibraryPresentationUiState(),
        )

    internal val libraryGridContent: StateFlow<ReiAnixLibraryGridContent> = combine(
        nativeCatalogState,
        pagedLibraryState,
        libraryFilters,
    ) { catalog, page, filters ->
        val cards = when {
            page.status == ReiAnixLibraryLoadStatus.EMPTY && filters != ReiAnixLibraryFilters() -> emptyList()
            page.animes.isNotEmpty() -> page.animes.mapNotNull { catalog.catalog[it.id]?.card }
            // The initial unfiltered catalog is already in the SQLite default order.
            // Other filters, including a confirmed empty result, use only the SQL query.
            filters == ReiAnixLibraryFilters() -> {
                val entries = catalog.catalog.entries
                val initialSize = if (page.pageSize == REIANIX_LIBRARY_ALL_ITEMS) entries.size
                    else page.pageSize.coerceAtMost(entries.size)
                entries.subList(0, initialSize).map { it.card }
            }
            else -> emptyList()
        }
        ReiAnixLibraryGridContent(
            cards = cards,
            hasMore = page.hasMore && !page.isRefreshingPage,
            isLoadingMore = page.isLoadingMore,
            isLoadingFirstPage = page.status == ReiAnixLibraryLoadStatus.LOADING && cards.isEmpty(),
        )
    }.distinctUntilChanged { previous, next ->
        previous.hasMore == next.hasMore && previous.isLoadingMore == next.isLoadingMore &&
            previous.isLoadingFirstPage == next.isLoadingFirstPage && previous.cards == next.cards
    }.stateIn(projectionScope, SharingStarted.Eagerly, ReiAnixLibraryGridContent())

    private val _myListFilter = MutableStateFlow(ReiAnixMyListFilter.ALL)

    val myListFilter: StateFlow<ReiAnixMyListFilter> = _myListFilter.asStateFlow()

    /**
     * Minha Lista derives its presentation state from the canonical local
     * snapshot instead of the paged Biblioteca window. This keeps opening the
     * screen independent from page loading and lets already-materialized local
     * favorites appear immediately, including while the source is offline or
     * temporarily unavailable.
     */
    val myListPresentationState: StateFlow<ReiAnixLibraryPresentationUiState> = combine(
        libraryAvailabilitySource,
        canonicalCatalog,
    ) { source, animes ->
        val savedCount = animes.count { it.favorite }
        val status = when {
            source.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.ERROR ->
                com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.ERROR
            source.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE ->
                com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.SOURCE_UNAVAILABLE
            source.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING &&
                animes.isEmpty() ->
                com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING
            savedCount > 0 ->
                com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.READY
            else ->
                com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.EMPTY
        }
        source.copy(
            status = status,
            animeCount = savedCount,
            availableEpisodeCount = animes
                .asSequence()
                .filter { it.favorite }
                .sumOf { it.availableContentCount },
            favoriteCount = savedCount,
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            ReiAnixLibraryPresentationUiState(),
        )

    /**
     * Minha Lista is a presentation projection over the canonical library.
     * Membership remains the existing favorite flag; the remaining filters
     * only derive subsets from that same immutable snapshot.
     */
    val myListAnimes: StateFlow<List<com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel>> =
        combine(
            canonicalCatalog,
            myListFilter,
        ) { animes, selectedFilter ->
            projectMyListAnimes(animes, selectedFilter)
        }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()
            .stateIn(
                projectionScope,
                SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
                emptyList(),
            )

    fun setMyListFilter(filter: ReiAnixMyListFilter) {
        _myListFilter.value = filter
    }

    /**
     * Canonical Details projection. Episode state is included so progress and
     * watched changes are reflected by the same real-library snapshot.
     */
    private data class DetailsSelection(
        val entry: ReiAnixCatalogProjection.Entry?,
        val status: ReiAnixLibraryLoadStatus,
        val sourceAvailable: Boolean,
        val sourceState: String,
        val error: String?,
    ) {
        fun project(): ReiAnixDetailsUiState = ReiAnixDetailsUiStateProjection.from(
            ReiAnixLibraryUiState(status = status, sourceAvailable = sourceAvailable, sourceState = sourceState, error = error),
            entry?.anime,
            entry?.mediaRevision ?: 0L,
        )
    }

    private fun detailsSelection(catalog: NativeCatalogState, state: ReiAnixLibraryUiState, id: Long) =
        DetailsSelection(catalog.catalog[id], state.status, state.sourceAvailable, state.sourceState, state.error)

    internal fun currentDetailsState(animeId: Long): ReiAnixDetailsUiState =
        detailsSelection(nativeCatalogState.value, uiState.value, animeId).project()

    fun detailsState(animeId: Long): kotlinx.coroutines.flow.Flow<ReiAnixDetailsUiState> =
        combine(nativeCatalogState, uiState) { catalog, state -> detailsSelection(catalog, state, animeId) }
            .distinctUntilChanged()
            .map { it.project() }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    internal fun traceMoeState(animeId: Long): kotlinx.coroutines.flow.Flow<ReiAnixTraceMoeIdentificationUiState> =
        traceMoeIdentificationStates.map { it[animeId] ?: ReiAnixTraceMoeIdentificationUiState() }
            .distinctUntilChanged()

    /** Dedicated state, independent of Home section membership and artwork elsewhere. */
    val continueWatching: StateFlow<List<ReiAnixContinueWatchingUiModel>> = nativeCatalogState
        .map { it.continueWatching }
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.Eagerly,
            uiState.value.continueWatching,
        )

    /** Parent Home only needs this flag to add/remove the section item. */
    val hasContinueWatching: StateFlow<Boolean> = continueWatching
        .map { it.isNotEmpty() }
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.Eagerly,
            uiState.value.continueWatching.isNotEmpty(),
        )

    /**
     * Search index is rebuilt only when the canonical library snapshot changes.
     * Query changes operate against the in-memory index and never touch SQLite
     * or remote services from the UI layer.
     */
    /**
     * Search consumes the same canonical catalog instance used by Home, Library,
     * Details and Organize. Exposing this flow does not create a second source
     * of truth or duplicate the catalog in memory.
     */
    val searchCatalog: StateFlow<List<com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel>>
        get() = canonicalCatalog

    /**
     * Shared in-memory search index derived exclusively from the canonical
     * library snapshot. It is not a second source of truth and performs no
     * persistence or remote work.
     */
    private val searchIndex = canonicalCatalog
        .map { animes -> ReiAnixSearchEngine.buildIndex(animes) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            ReiAnixSearchEngine.buildIndex(canonicalCatalog.value),
        )

    /**
     * Search filters must see genres from the entire canonical catalog, not
     * only the currently paged Library window.
     */
    val searchGenres: StateFlow<List<ReiAnixGenreUiModel>> = canonicalCatalog
        .map { animes ->
            ReiAnixGenreNames.options(animes.flatMap { it.genres })
        }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            emptyList(),
        )

    private val _organizeFilters = MutableStateFlow(ReiAnixOrganizeFilters())

    val organizeFilters: StateFlow<ReiAnixOrganizeFilters> = _organizeFilters.asStateFlow()

    val organizeGenres: StateFlow<List<ReiAnixGenreUiModel>> = canonicalCatalog
        .map { animes ->
            ReiAnixGenreNames.options(animes.flatMap { it.genres })
        }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            emptyList(),
        )

    val organizeCategories: StateFlow<List<ReiAnixOrganizeCategory>> = canonicalCatalog
        .map { animes -> buildOrganizeCategories(animes) }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            emptyList(),
        )

    val organizeVisibleAnimes: StateFlow<List<com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel>> =
        combine(
            canonicalCatalog,
            searchIndex,
            organizeFilters,
        ) { animes, index, filters ->
            filterOrganizeAnimes(
                animes = animes,
                searchIndex = index,
                filters = filters,
            )
        }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()
            .stateIn(
                projectionScope,
                SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
                emptyList(),
            )

    fun setOrganizeQuery(value: String) {
        _organizeFilters.value = _organizeFilters.value.copy(
            query = value,
            mode = ReiAnixOrganizeMode.COLLECTION,
        )
    }

    fun setOrganizeState(value: String) {
        val normalized = value.trim().takeIf { it.isNotEmpty() }
            ?: ReiAnixOrganizeFilters.DEFAULT_STATE
        _organizeFilters.value = _organizeFilters.value.copy(
            state = normalized,
            mode = ReiAnixOrganizeMode.COLLECTION,
        )
    }

    fun setOrganizeGenre(key: String?) {
        _organizeFilters.value = _organizeFilters.value.copy(
            genreKey = key?.trim()?.takeIf { it.isNotEmpty() },
            mode = ReiAnixOrganizeMode.COLLECTION,
        )
    }

    fun setOrganizeSort(label: String) {
        val normalized = ReiAnixLibrarySort.fromLabel(label).label
        _organizeFilters.value = _organizeFilters.value.copy(
            sort = normalized,
            mode = ReiAnixOrganizeMode.COLLECTION,
        )
    }

    fun clearOrganizeFilters() {
        _organizeFilters.value = ReiAnixOrganizeFilters(
            mode = ReiAnixOrganizeMode.COLLECTION,
        )
    }

    fun openOrganizeCollection(value: String) {
        val normalized = value.trim()
        if (normalized.isBlank()) return
        _organizeFilters.value = when {
            ReiAnixOrganizeFilters.states.contains(normalized) ->
                _organizeFilters.value.copy(
                    state = normalized,
                    genreKey = null,
                    mode = ReiAnixOrganizeMode.COLLECTION,
                )
            else ->
                _organizeFilters.value.copy(
                    genreKey = normalized,
                    mode = ReiAnixOrganizeMode.COLLECTION,
                )
        }
    }

    fun openOrganizeOverview() {
        _organizeFilters.value = _organizeFilters.value.copy(
            mode = ReiAnixOrganizeMode.OVERVIEW,
        )
    }

    private val _organizerGenreOperationState =
        MutableStateFlow(ReiAnixOrganizerGenreOperationState())
    val organizerGenreOperationState: StateFlow<ReiAnixOrganizerGenreOperationState> =
        _organizerGenreOperationState.asStateFlow()

    /**
     * Explicit local classification action for missing genres only. The writer is
     * Kotlin and commits to the canonical database; mailbox events below are
     * projection-refresh notifications only and never repeat the catalog mutation.
     */
    fun classifyMissingLocalGenres() {
        if (_organizerGenreOperationState.value.isRunning) return
        viewModelScope.launch {
            _organizerGenreOperationState.value = ReiAnixOrganizerGenreOperationState(
                isRunning = true,
                message = localizedMessage(R.string.organize_genres_classifying),
            )
            try {
                nativeGenreRegistry.initialize()
                val report = nativeGenreRegistry.classifyMissingLocalGenres()
                val notificationFailed = report.changedAnimeIds.isNotEmpty() &&
                    !withContext(Dispatchers.IO) {
                        NativeMailbox.write(
                            appContext,
                            JSONObject()
                                .put("type", "native_genres_committed")
                                .put(
                                    "payload",
                                    JSONObject().put("changedCount", report.changedAnimeIds.size),
                                ),
                        )
                    }
                val message = when {
                    report.classifiedAnime > 0 && notificationFailed ->
                        localizedMessage(R.string.organize_genres_saved_refresh, report.classifiedAnime)
                    report.classifiedAnime > 0 ->
                        localizedMessage(R.string.organize_genres_saved, report.assignedGenreCount, report.classifiedAnime)
                    report.skippedAuthoritativeMetadata > 0 ->
                        localizedMessage(R.string.organize_genres_preserved, report.skippedAuthoritativeMetadata)
                    else ->
                        localizedMessage(R.string.organize_genres_no_match)
                }
                _organizerGenreOperationState.value = ReiAnixOrganizerGenreOperationState(
                    message = message,
                )
            } catch (cancelled: CancellationException) {
                _organizerGenreOperationState.value = ReiAnixOrganizerGenreOperationState()
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Local genre classification failed", error)
                _organizerGenreOperationState.value = ReiAnixOrganizerGenreOperationState(
                    message = localizedMessage(R.string.organize_genres_failed),
                    isError = true,
                )
            }
        }
    }

    private data class SearchRequest(
        val requestedQuery: String,
        val settledQuery: String,
        val filters: ReiAnixSearchFilters,
    )

    private data class SearchSelection(
        val query: String,
        val filters: ReiAnixSearchFilters,
        val ids: List<Long> = emptyList(),
        val error: String? = null,
        val isLoading: Boolean = false,
    )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val debouncedSearchQuery: StateFlow<String> = _searchQuery
        .debounce(SEARCH_DEBOUNCE_MS)
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            "",
        )

    private val _searchFilters = MutableStateFlow(ReiAnixSearchFilters())

    /**
     * Only a new user request cancels the current query and shows the loading state.
     * Real catalog changes are conflated and processed serially for that request:
     * an ongoing metadata/index update must not clear the grid or starve the first
     * query by continuously cancelling it. Artwork-only updates never query SQLite.
     */
    private val searchSelection = combine(
        _searchQuery,
        debouncedSearchQuery,
        _searchFilters,
    ) { requestedQuery, settledQuery, filters ->
        SearchRequest(requestedQuery, settledQuery, filters)
    }
        .distinctUntilChanged()
        .transformLatest { request ->
            val filters = request.filters
            if (request.requestedQuery != request.settledQuery) {
                emit(SearchSelection(query = request.settledQuery, filters = filters, isLoading = true))
                return@transformLatest
            }
            if (request.settledQuery.isBlank() && !filters.hasAnyFilter) {
                emit(SearchSelection(query = request.settledQuery, filters = filters))
                return@transformLatest
            }

            emit(SearchSelection(query = request.settledQuery, filters = filters, isLoading = true))

            nativeCatalogState
                .map { it.searchRevision }
                .distinctUntilChanged()
                .conflate()
                .collect {
                    // Preserve the existing SQLite matching, filters, ordering and result window.
                    var queryError: String? = null
                    val selectedIds = when (val result = nativeLibraryQueries.searchAnime(
                        searchText = request.settledQuery,
                        genreKey = filters.selectedGenreKey,
                        favoritesOnly = filters.favoritesOnly,
                        watchingOnly = filters.watchingOnly,
                        completedOnly = filters.completedOnly,
                        sortLabel = filters.sort,
                        limit = ReiAnixLibraryQueryService.MAX_SEARCH_RESULTS,
                        offset = 0,
                        libraryOnly = true,
                    )) {
                        is ReiAnixLibraryQueryResult.Success -> result.value.animeIds
                        is ReiAnixLibraryQueryResult.Empty -> emptyList()
                        is ReiAnixLibraryQueryResult.Failure -> {
                            queryError = result.cause.message?.takeIf(String::isNotBlank)
                                ?: "Não foi possível pesquisar no banco SQLite da biblioteca."
                            emptyList()
                        }
                        is ReiAnixLibraryQueryResult.NotFound -> {
                            queryError = "O banco SQLite não encontrou o item solicitado."
                            emptyList()
                        }
                    }
                    emit(SearchSelection(
                        query = request.settledQuery,
                        filters = filters,
                        ids = selectedIds.distinct(),
                        error = queryError,
                    ))
                }
        }

    /**
     * SQLite owns membership/order. Resolve those IDs against the latest canonical
     * snapshot, not the snapshot captured before the query. This lets a single
     * poster update replace only its existing card (stable anime ID) without
     * removing the lazy grid, resetting scroll, or restarting the search.
     */
    val searchState: StateFlow<ReiAnixSearchUiState> = combine(
        searchSelection,
        nativeCatalogState,
    ) { selection, catalog ->
        val results = if (selection.ids.isEmpty()) {
            emptyList()
        } else {
            selection.ids.mapNotNull { catalog.catalog[it]?.anime }
        }
        val missingProjection = selection.ids.isNotEmpty() && results.isEmpty()
        ReiAnixSearchUiState(
            query = selection.query,
            results = results,
            filters = selection.filters,
            error = selection.error ?: if (missingProjection &&
                catalog.status != com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING
            ) {
                "A pesquisa SQLite retornou itens que ainda não estão disponíveis na projeção da biblioteca. Atualize a biblioteca e tente novamente."
            } else null,
            isLoading = selection.isLoading || (missingProjection &&
                catalog.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING),
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            projectionScope,
            SharingStarted.WhileSubscribed(DERIVED_FLOW_STOP_TIMEOUT_MS),
            ReiAnixSearchUiState(query = "", results = emptyList()),
        )

    fun setSearchQuery(value: String) {
        _searchQuery.value = value
    }

    fun setSearchGenreFilter(key: String?) {
        _searchFilters.value = _searchFilters.value.copy(
            selectedGenreKey = key?.takeIf { it.isNotBlank() },
        )
    }

    fun toggleSearchFavoritesFilter() {
        _searchFilters.value = _searchFilters.value.copy(
            favoritesOnly = !_searchFilters.value.favoritesOnly,
        )
    }

    fun toggleSearchWatchingFilter() {
        _searchFilters.value = _searchFilters.value.copy(
            watchingOnly = !_searchFilters.value.watchingOnly,
        )
    }

    fun toggleSearchCompletedFilter() {
        _searchFilters.value = _searchFilters.value.copy(
            completedOnly = !_searchFilters.value.completedOnly,
        )
    }

    fun setSearchSort(label: String?) {
        val normalized = label?.trim().orEmpty()
        _searchFilters.value = _searchFilters.value.copy(
            sort = normalized.takeIf { it.isNotEmpty() },
        )
    }

    fun clearSearchFilters() {
        _searchFilters.value = ReiAnixSearchFilters()
    }

    fun refresh() {
        // Explicit user refresh is a scan request. After its terminal event,
        // refreshNativeCatalog() reloads both the canonical catalog and the active
        // filtered page directly from SQLite.
        repository.refresh()
    }

    /** Close only the manual-refresh indicator when its native scan finishes. */
    fun reportNativeScanRefreshCompletion(requestId: String?, status: String) {
        repository.reportNativeRefreshCompletion(requestId, status)
    }

    /**
     * Reloads the canonical SQLite projection without requesting another filesystem scan.
     * Use after a completed local mutation, player checkpoint, permission-state update,
     * metadata/artwork commit, or catalog event.
     */
    fun refreshCatalogProjection() {
        projectionRefreshRequests.trySend(Unit)
    }

    /**
     * Refreshes the local Details projection directly from canonical SQLite and
     * asks the native artwork pipeline to repair this item's poster/backdrop.
     * This read path deliberately does not issue a legacy Python catalog command.
     */
    fun refreshDetails(animeId: Long) {
        if (animeId <= 0L) return
        viewModelScope.launch {
            refreshNativeCatalog(setOf(animeId), revalidateArtwork = true, revalidateAllEpisodes = true)
            appDependencies?.artworkService?.requestAnimeArtwork(animeId)
        }
    }

    /**
     * Explicitly retries only missing posters using the same native artwork and catalog
     * services used after folder scans. No media scan or second downloader is started.
     */
    fun retryMissingArtwork() {
        if (!missingArtworkRetryLock.compareAndSet(false, true)) return
        val dependencies = appDependencies
        if (dependencies == null) {
            _missingArtworkRetryState.value = ReiAnixMissingArtworkRetryUiState(
                message = localizedMessage(R.string.artwork_retry_unavailable),
                isError = true,
            )
            missingArtworkRetryLock.set(false)
            return
        }
        if (uiState.value.scanInProgress) {
            _missingArtworkRetryState.value = ReiAnixMissingArtworkRetryUiState(
                message = localizedMessage(R.string.artwork_retry_scan_pending),
                isError = true,
            )
            missingArtworkRetryLock.set(false)
            return
        }

        _missingArtworkRetryState.value = ReiAnixMissingArtworkRetryUiState(
            isRunning = true,
            message = localizedMessage(R.string.artwork_retry_checking),
        )
        viewModelScope.launch {
            try {
                val missingAnimeIds = withContext(Dispatchers.IO) {
                    dependencies.externalCatalogIntegrationService.missingPosterAnimeIds()
                }
                if (missingAnimeIds.isEmpty()) {
                    _missingArtworkRetryState.value = ReiAnixMissingArtworkRetryUiState(
                        message = localizedMessage(R.string.artwork_retry_all_available),
                    )
                    return@launch
                }

                // Start canonical URL/cache recovery immediately. Per-anime locks, verified
                // local files, the shared two-request semaphore and publication remain intact.
                withContext(Dispatchers.IO) {
                    dependencies.artworkService.requestMissingPosterArtwork(
                        animeIds = missingAnimeIds,
                        forceRetry = true,
                    )
                }

                // Match the artwork discovery phases used after a successful folder scan,
                // but let this explicit user action bypass old lookup/source cooldowns.
                withContext(Dispatchers.IO) {
                    dependencies.aniListIntegrationService.recoverMissingArtworkMetadata(
                        maxRecords = 12,
                        forceRetry = true,
                        targetAnimeIds = missingAnimeIds,
                    )
                }
                withContext(Dispatchers.IO) {
                    dependencies.externalCatalogIntegrationService.enrichMissingArtworkForAnime(
                        animeIds = missingAnimeIds,
                        maxRecords = 12,
                        forceRetry = true,
                    )
                }
                refreshCatalogProjection()
                _missingArtworkRetryState.value = ReiAnixMissingArtworkRetryUiState(
                    message = localizedMessage(R.string.artwork_retry_started, missingAnimeIds.size),
                )
            } catch (cancelled: CancellationException) {
                _missingArtworkRetryState.value = ReiAnixMissingArtworkRetryUiState(
                    message = localizedMessage(R.string.artwork_retry_interrupted),
                    isError = true,
                )
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Manual missing-artwork recovery failed", error)
                _missingArtworkRetryState.value = ReiAnixMissingArtworkRetryUiState(
                    message = localizedMessage(R.string.artwork_retry_failed),
                    isError = true,
                )
            } finally {
                missingArtworkRetryLock.set(false)
                _missingArtworkRetryState.value = _missingArtworkRetryState.value.copy(isRunning = false)
            }
        }
    }

    /**
     * Start Trace.moe only after an explicit user action on this anime.
     * Existing local thumbnails are sent immediately; newly generated thumbnails
     * are appended to this anime's session before its input is closed.
     */
    fun identifyAnimeWithTraceMoe(animeId: Long) {
        if (animeId <= 0L) return
        if (!com.reianix.reianix_local.data.tracemoe.ReiAnixTraceMoeConsent.allowed(appContext)) {
            publishTraceMoeIdentificationState(animeId, ReiAnixTraceMoeIdentificationUiState(
                status = ReiAnixTraceMoeIdentificationStatus.FAILED,
                message = localizedMessage(R.string.trace_permission_required),
            ))
            return
        }
        if (!traceMoeRequestsInFlight.add(animeId)) return
        val integration = appDependencies?.aniListIntegrationService
        if (integration == null) {
            traceMoeRequestsInFlight.remove(animeId)
            publishTraceMoeIdentificationState(
                animeId,
                ReiAnixTraceMoeIdentificationUiState(
                    status = ReiAnixTraceMoeIdentificationStatus.FAILED,
                    message = localizedMessage(R.string.trace_service_unavailable),
                ),
            )
            return
        }

        traceMoeCancellationRequested.remove(animeId)
        publishTraceMoeIdentificationState(
            animeId,
            ReiAnixTraceMoeIdentificationUiState(
                status = ReiAnixTraceMoeIdentificationStatus.RUNNING,
                message = localizedMessage(R.string.trace_preparing_local),
            ),
        )
        val requestJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val matched = runTraceMoeIdentificationAttempt(
                    animeId = animeId,
                    integration = integration,
                    prepareMissingThumbnails = true,
                )
                publishTraceMoeIdentificationState(
                    animeId,
                    if (matched) {
                        ReiAnixTraceMoeIdentificationUiState(
                            status = ReiAnixTraceMoeIdentificationStatus.SUCCESS,
                            message = localizedMessage(R.string.trace_identified),
                        )
                    } else {
                        ReiAnixTraceMoeIdentificationUiState(
                            status = ReiAnixTraceMoeIdentificationStatus.NO_MATCH,
                            message = localizedMessage(R.string.trace_no_match_three)
                                .takeIf { _traceMoeIdentificationStates.value[animeId]?.validResponses == 3 }
                                ?: localizedMessage(R.string.trace_no_match),
                            validResponses = _traceMoeIdentificationStates.value[animeId]?.validResponses ?: 0,
                        )
                    },
                )
            } catch (cancelled: CancellationException) {
                if (traceMoeCancellationRequested.remove(animeId)) {
                    publishTraceMoeIdentificationState(
                        animeId,
                        ReiAnixTraceMoeIdentificationUiState(
                            status = ReiAnixTraceMoeIdentificationStatus.CANCELLED,
                            message = localizedMessage(R.string.trace_cancelled),
                        ),
                    )
                } else {
                    throw cancelled
                }
            } catch (error: TraceMoeApiException) {
                Log.w(TAG, "Manual Trace.moe identification stopped: ${error.kind}", error)
                val failureMessage = when (error.kind) {
                    TraceMoeFailureKind.QUOTA_EXHAUSTED -> {
                        val used = error.quotaUsed
                        val quota = error.quota
                        if (used != null && quota != null) {
                            localizedMessage(R.string.trace_quota_used, used, quota)
                        } else {
                            localizedMessage(R.string.trace_quota_exhausted)
                        }
                    }
                    TraceMoeFailureKind.CONCURRENCY_LIMIT ->
                        localizedMessage(R.string.trace_concurrency_limit)
                    TraceMoeFailureKind.ACCOUNT_STATUS_UNAVAILABLE,
                    TraceMoeFailureKind.PAYMENT_REQUIRED_UNCLASSIFIED ->
                        localizedMessage(R.string.trace_payment_required)
                    TraceMoeFailureKind.AUTHENTICATION ->
                        localizedMessage(R.string.trace_auth_failed)
                    TraceMoeFailureKind.FORBIDDEN ->
                        localizedMessage(R.string.trace_forbidden)
                    TraceMoeFailureKind.RATE_LIMITED ->
                        localizedMessage(R.string.trace_rate_limited)
                    else ->
                        localizedMessage(R.string.trace_api_failed, "${error.kind}${error.httpStatus?.let { " HTTP $it" }.orEmpty()}")
                }
                publishTraceMoeIdentificationState(
                    animeId,
                    ReiAnixTraceMoeIdentificationUiState(
                        status = ReiAnixTraceMoeIdentificationStatus.FAILED,
                        message = failureMessage,
                        validResponses = _traceMoeIdentificationStates.value[animeId]?.validResponses ?: 0,
                    ),
                )
            } catch (error: Exception) {
                Log.w(TAG, "Manual Trace.moe identification failed.", error)
                publishTraceMoeIdentificationState(
                    animeId,
                    ReiAnixTraceMoeIdentificationUiState(
                        status = ReiAnixTraceMoeIdentificationStatus.FAILED,
                        message = localizedMessage(R.string.trace_failed),
                    ),
                )
            } finally {
                traceMoeSampleSessions.remove(animeId)?.channel?.close()
                traceMoeRequestsInFlight.remove(animeId)
                traceMoeRequestJobs.remove(animeId)
                traceMoeCancellationRequested.remove(animeId)
            }
        }
        traceMoeRequestJobs[animeId] = requestJob
        requestJob.start()
    }

    fun cancelTraceMoeIdentification(animeId: Long) {
        if (animeId <= 0L) return
        val job = traceMoeRequestJobs[animeId] ?: return
        traceMoeCancellationRequested.add(animeId)
        job.cancel(CancellationException("User cancelled Trace.moe identification."))
    }

    private suspend fun runTraceMoeIdentificationAttempt(
        animeId: Long,
        integration: com.reianix.reianix_local.data.anilist.ReiAnixAniListIntegrationService,
        prepareMissingThumbnails: Boolean,
    ): Boolean = coroutineScope {
        val channel = Channel<TraceMoeEpisodeSample>(Channel.UNLIMITED)
        var matched = false
        lateinit var session: TraceMoeSampleSession
        val analysisJob = launch(start = CoroutineStart.LAZY) {
            try {
                matched = integration.identifyFromEpisodeThumbnails(
                    animeId = animeId,
                    samples = channel.receiveAsFlow(),
                    userInitiated = true,
                    onProgress = { progress: TraceMoeIdentificationProgress ->
                        val episode = progress.episodeId?.let { episodeId ->
                            nativeCatalogState.value.catalog[animeId]?.episodesById?.get(episodeId)
                        }
                        val label = episode?.let {
                            val numberLabel = it.number?.let { number ->
                                if (number % 1.0 == 0.0) number.toInt().toString()
                                else number.toString()
                            } ?: it.title?.takeIf(String::isNotBlank) ?: it.id.toString()
                            localizedMessage(R.string.polish_episode_number, numberLabel)
                        }
                        val previous = _traceMoeIdentificationStates.value[animeId]
                        publishTraceMoeIdentificationState(
                            animeId,
                            ReiAnixTraceMoeIdentificationUiState(
                                status = ReiAnixTraceMoeIdentificationStatus.RUNNING,
                                message = when (progress.phase) {
                                    TraceMoeIdentificationProgressPhase.PREPARING_THUMBNAIL ->
                                        localizedMessage(R.string.trace_preparing_thumbnail, label ?: localizedMessage(R.string.flow_episode))
                                    TraceMoeIdentificationProgressPhase.CHECKING_QUOTA,
                                    TraceMoeIdentificationProgressPhase.WAITING_FOR_QUOTA ->
                                        localizedMessage(R.string.trace_checking_quota)
                                    TraceMoeIdentificationProgressPhase.SENDING_TO_API -> localizedMessage(R.string.trace_uploading)
                                    TraceMoeIdentificationProgressPhase.WAITING_FOR_API -> localizedMessage(R.string.trace_waiting)
                                    TraceMoeIdentificationProgressPhase.RETRYING_REQUEST -> localizedMessage(R.string.trace_retrying)
                                    TraceMoeIdentificationProgressPhase.RESPONSE_RECEIVED -> localizedMessage(R.string.trace_response_received)
                                    TraceMoeIdentificationProgressPhase.SKIPPING_FAILED_EPISODE -> localizedMessage(R.string.trace_skipping_episode)
                                    TraceMoeIdentificationProgressPhase.VERIFYING_IDENTITY -> localizedMessage(R.string.trace_verifying)
                                    TraceMoeIdentificationProgressPhase.UPDATING_COVER -> localizedMessage(R.string.trace_fetching_cover)
                                },
                                currentEpisodeId = progress.episodeId ?: previous?.currentEpisodeId,
                                currentEpisodeLabel = label
                                    ?: progress.episodeId?.let { localizedMessage(R.string.polish_episode_number, it.toString()) }
                                    ?: previous?.currentEpisodeLabel,
                                currentThumbnailPath = progress.thumbnailPath ?: previous?.currentThumbnailPath,
                                validResponses = progress.validResponses,
                            ),
                        )
                    },
                )
            } finally {
                channel.close()
                traceMoeSampleSessions.remove(animeId, session)
            }
        }
        session = TraceMoeSampleSession(
            channel = channel,
            queuedEpisodeIds = ConcurrentHashMap.newKeySet<Long>(),
            job = analysisJob,
        )
        if (traceMoeSampleSessions.putIfAbsent(animeId, session) != null) {
            channel.close()
            analysisJob.cancel()
            throw IllegalStateException("A Trace.moe session for this anime is already active.")
        }

        // Thumbnail generation remains its own ViewModel job. This feeder only waits
        // for the batch to publish local JPEGs; it is cancelled when Trace.moe has
        // already identified the cover or consumed its three valid responses.
        val feedJob = launch(start = CoroutineStart.LAZY) {
            try {
                refreshNativeCatalog()
                enqueuePersistedEpisodeThumbnailsForTraceMoe(animeId)
                if (prepareMissingThumbnails) {
                    requestMissingEpisodeThumbnails(animeId)
                    awaitEpisodeThumbnailBatch(animeId)
                }
                refreshNativeCatalog()
                enqueuePersistedEpisodeThumbnailsForTraceMoe(animeId)
            } finally {
                channel.close()
            }
        }
        try {
            analysisJob.start()
            feedJob.start()
            analysisJob.join()
            matched
        } finally {
            feedJob.cancelAndJoin()
            channel.close()
        }
    }

    private suspend fun awaitEpisodeThumbnailBatch(animeId: Long) {
        episodeThumbnailBatchCompletions[animeId]?.await()
    }

    /**
     * MainActivity owns the foreground gate. Finish the current decode, but do not
     * start another while the player, document picker or another app is visible.
     */
    fun setEpisodeThumbnailForeground(foreground: Boolean) {
        episodeThumbnailForeground.value = foreground
    }

    private fun thumbnailMediaRevision(
        episode: com.reianix.reianix_local.ui.model.ReiAnixEpisodeUiModel,
    ): ThumbnailMediaRevision? {
        if (episode.media.availability.name != "AVAILABLE") return null
        val source = episodeThumbnailSource(episode) ?: return null
        return ThumbnailMediaRevision(
            episode.id, source, episode.media.mediaIdentity,
            episode.fileSizeBytes, episode.modifiedAt,
        )
    }

    private suspend fun catalogAnimeForEpisode(episodeId: Long): Long? =
        nativeCatalogState.value.catalog.episodeOwners[episodeId]
            ?: nativeLibraryRepository.getEpisode(episodeId)?.animeId

    /** Keep the full initial discovery and visit only changed entries on the next revision. */
    private suspend fun observeAutomaticEpisodeThumbnails() {
        val previous = HashMap<Long, ThumbnailCatalogRevision>()
        var seenRevision = -1L
        nativeCatalogState.collect { state ->
            if ((state.status != ReiAnixLibraryLoadStatus.READY && state.status != ReiAnixLibraryLoadStatus.EMPTY) ||
                seenRevision == state.revision
            ) return@collect

            val requests = withContext(Dispatchers.Default) {
                val catalog = state.catalog
                val changed = state.patchedAnimeIds.takeIf { state.revision == seenRevision + 1 }
                if (changed == null) previous.keys.retainAll(catalog.positions.keys)
                val entries = changed?.asSequence()?.mapNotNull { catalog[it] } ?: catalog.entries.asSequence()
                buildList {
                    for (entry in entries) {
                        val anime = entry.anime
                        val old = previous[anime.id]
                        if (old?.anime === anime) continue
                        if (com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy
                                .blocked(anime.genres.map { it.name })
                        ) {
                            previous.remove(anime.id)
                            continue
                        }
                        val episodes = buildMap {
                            anime.contentEpisodes.forEach { episode ->
                                thumbnailMediaRevision(episode)?.let { put(it, episode.artwork?.localPath) }
                            }
                        }
                        previous[anime.id] = ThumbnailCatalogRevision(anime, episodes)
                        if (shouldScheduleAutomaticThumbnailBatch(old?.episodes, episodes)) add(anime.id)
                    }
                }
            }
            seenRevision = state.revision
            requests.forEach { enqueueEpisodeThumbnailBatch(it, priority = false) }
        }
    }

    /** Explicit Details/Trace.moe requests move ahead of automatic work. */
    fun requestMissingEpisodeThumbnails(animeId: Long) {
        enqueueEpisodeThumbnailBatch(animeId, priority = true)
    }

    private fun enqueueEpisodeThumbnailBatch(animeId: Long, priority: Boolean) {
        if (animeId <= 0L) return
        episodeThumbnailBatchCompletions.computeIfAbsent(animeId) { CompletableDeferred() }
        episodeThumbnailQueue.enqueue(animeId, priority)
        episodeThumbnailWake.trySend(Unit)
    }

    private suspend fun consumeEpisodeThumbnailQueue() {
        for (ignored in episodeThumbnailWake) {
            while (true) {
                episodeThumbnailForeground.first { it }
                val batch = episodeThumbnailQueue.poll() ?: break
                try {
                    generateEpisodeThumbnailBatch(batch)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w(TAG, "Episode thumbnail batch failed", error)
                } finally {
                    if (!episodeThumbnailQueue.contains(batch.animeId)) {
                        episodeThumbnailBatchCompletions.remove(batch.animeId)?.complete(Unit)
                    }
                }
            }
        }
    }

    /**
     * Reuse the existing local frame extractor and canonical artwork registration.
     * Only one anime batch runs at a time, including explicit Details requests.
     */
    private suspend fun generateEpisodeThumbnailBatch(batch: EpisodeThumbnailQueue.Batch) {
        val animeId = batch.animeId
        val priority = batch.priority
        val anime = nativeCatalogState.value.catalog[animeId]?.anime ?: return
        if (!priority && com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy
                .blocked(anime.genres.map { it.name })) return
        val pending = withContext(Dispatchers.Default) {
            anime.contentEpisodes.filter { thumbnailMediaRevision(it) != null }.distinctBy { it.id }
        }
        if (pending.isEmpty()) return

        // Inspect all saved paths first so invalid rows can be hidden before
        // replacement extraction. Do not submit cached samples in this pass:
        // the ordered processing pass below must offer episode 1 before 2 or 3.
        val thumbnailWorkItems = withContext(Dispatchers.IO) {
            pending.mapNotNull { episode ->
                val rawSource = episodeThumbnailSource(episode) ?: return@mapNotNull null
                val existingPath = episode.artwork?.localPath
                val existingIsUsable = VideoThumbnailExtractor.isUsableThumbnailFile(existingPath)
                val requiresGeneration =
                    VideoThumbnailExtractor.thumbnailNeedsRegeneration(existingPath, existingIsUsable)

                if (!requiresGeneration) {

                    return@mapNotNull EpisodeThumbnailWorkItem(
                        episode = episode,
                        rawSource = rawSource,
                        existingPath = existingPath,
                        existingIsUsable = existingIsUsable,
                        requiresGeneration = false,
                        oldAssociationInvalidated = false,
                    )
                }

                var oldAssociationInvalidated = false
                if (!existingPath.isNullOrBlank() && !existingIsUsable) {
                    val file = File(existingPath)
                    val reason = if (file.isFile) "VISUALLY_UNUSABLE" else "FILE_MISSING"

                    // The selected row is only the first one in the canonical
                    // projection. Invalidate every unusable generated row so an
                    // older black duplicate cannot become selected after refresh.
                    oldAssociationInvalidated = (appDependencies?.artworkService
                        ?.invalidateVisuallyUnusableGeneratedThumbnails(
                            episodeId = episode.id,
                            reason = reason,
                        ) ?: 0) > 0
                }
                EpisodeThumbnailWorkItem(
                    episode = episode,
                    rawSource = rawSource,
                    existingPath = existingPath,
                    existingIsUsable = existingIsUsable,
                    requiresGeneration = true,
                    oldAssociationInvalidated = oldAssociationInvalidated,
                )
            }
        }

        // Hide unusable associations before decoding replacement frames.
        if (thumbnailWorkItems.any { it.oldAssociationInvalidated }) {
            refreshNativeCatalog(setOf(animeId), revalidateArtwork = true)
        }

        // Preserve the canonical season/episode order. File creation time is
        // unrelated to episode order and previously caused episode 3 or later
        // to be sent before episode 1.
        if (traceMoeSampleSessions.containsKey(animeId)) {
            for (item in thumbnailWorkItems) {
                if (!item.requiresGeneration && item.existingIsUsable) {
                    item.existingPath?.let { enqueueTraceMoeSample(animeId, item.episode.id, File(it)) }
                }
            }
        }

        for (item in thumbnailWorkItems) {
            val episode = item.episode
            if (!item.requiresGeneration) {
                continue
            }
            episodeThumbnailForeground.first { it }
            // Yield at a frame boundary to a newer Details request, never interrupt
            // the decoder or an explicitly active Trace.moe sample session.
            // Cached progress remains in the canonical table.
            if (!traceMoeSampleSessions.containsKey(animeId) && episodeThumbnailQueue.shouldYield(batch)) {
                episodeThumbnailQueue.defer(batch)
                return
            }
            val currentEntry = nativeCatalogState.value.catalog[animeId] ?: return
            val currentAnime = currentEntry.anime
            val currentEpisode = currentEntry.episodesById[episode.id] ?: continue
            if (thumbnailMediaRevision(currentEpisode) != thumbnailMediaRevision(episode)) continue
            if (!priority && com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy
                    .blocked(currentAnime.genres.map { it.name })) return

            // Make local preparation visible before extraction finishes. This
            // state is published only while the user-initiated Trace.moe session
            // is active; the thumbnail generator itself remains independent.
            if (traceMoeSampleSessions.containsKey(animeId)) {
                val numberLabel = episode.number?.let { number ->
                    if (number % 1.0 == 0.0) number.toInt().toString()
                    else number.toString()
                } ?: episode.title?.takeIf(String::isNotBlank) ?: episode.id.toString()
                val episodeLabel = localizedMessage(R.string.polish_episode_number, numberLabel)
                val previousProgress = _traceMoeIdentificationStates.value[animeId]
                if (previousProgress?.status == ReiAnixTraceMoeIdentificationStatus.RUNNING) {
                    publishTraceMoeIdentificationState(
                        animeId,
                        previousProgress.copy(
                            message = localizedMessage(R.string.trace_preparing_thumbnail, episodeLabel),
                            currentEpisodeId = episode.id,
                            currentEpisodeLabel = episodeLabel,
                            currentThumbnailPath = null,
                        ),
                    )
                }
            }

            try {
                val sourceUri = VideoThumbnailExtractor.normalizeLocalMediaUri(item.rawSource)
                if (sourceUri == null) {

                    continue
                }

                withContext(Dispatchers.IO) {
                    val result = VideoThumbnailExtractor.extract(
                        appContext,
                        sourceUri,
                        episode.fileSizeBytes ?: 0L,
                        episode.modifiedAt?.toLong() ?: 0L,
                        episode.media.mediaIdentity,
                    )
                    // Send the first usable frame before the generation batch completes.
                    if (result != null && traceMoeSampleSessions.containsKey(animeId) &&
                        (result.canonicalArtworkRegistered || VideoThumbnailExtractor.isUsableThumbnailFile(result.path))
                    ) {
                        enqueueTraceMoeSample(animeId, episode.id, File(result.path))
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Episode thumbnail generation failed for episodeId=" + episode.id, error)
            }
        }
    }

    private fun episodeThumbnailSource(episode: com.reianix.reianix_local.ui.model.ReiAnixEpisodeUiModel): String? =
        episode.media.reference?.trim()?.takeIf(String::isNotEmpty)
            ?: episode.media.uri?.trim()?.takeIf(String::isNotEmpty)
            ?: episode.media.path?.trim()?.takeIf(String::isNotEmpty)

    /** Feed a thumbnail only when the user explicitly started Trace.moe for this anime. */
    private fun enqueueTraceMoeSample(animeId: Long, episodeId: Long, imageFile: File) {
        val session = traceMoeSampleSessions[animeId] ?: return
        if (episodeId <= 0L || !session.job.isActive || !imageFile.isFile) return
        val accepted = synchronized(session) {
            session.queuedEpisodeIds.add(episodeId)
        }
        if (!accepted) return
        if (session.channel.trySend(
                TraceMoeEpisodeSample(episodeId = episodeId, imageFile = imageFile),
            ).isFailure
        ) {
            synchronized(session) { session.queuedEpisodeIds.remove(episodeId) }
        }
    }

    private fun enqueuePublishedEpisodeThumbnail(publication: ReiAnixArtworkPublication) {
        if (traceMoeSampleSessions.isEmpty() || publication.entityType != "episode" ||
            publication.artworkType != "episode_thumbnail" ||
            publication.localPath.isNullOrBlank()
        ) return
        traceMoePublicationQueue.trySend(publication)
    }

    private suspend fun processPublishedEpisodeThumbnail(publication: ReiAnixArtworkPublication) {
        val episodeId = publication.entityId.toLongOrNull() ?: return
        val localPath = publication.localPath?.trim()?.takeIf(String::isNotEmpty) ?: return
        try {
            val animeId = catalogAnimeForEpisode(episodeId) ?: return
            if (!traceMoeSampleSessions.containsKey(animeId)) return
            withContext(Dispatchers.IO) { enqueueTraceMoeSample(animeId, episodeId, File(localPath)) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Could not route a published episode thumbnail to Trace.moe", error)
        }
    }

    /** Queue usable saved thumbnails for the one anime explicitly requested by the user. */
    private suspend fun enqueuePersistedEpisodeThumbnailsForTraceMoe(animeId: Long) {
        val anime = nativeCatalogState.value.catalog[animeId]?.anime ?: return

        // Inspect and queue one episode at a time. Building/validating a complete
        // season-sized list before sending anything delayed episode 1 behind every
        // later file and made the first API request wait unnecessarily.
        for (episode in anime.contentEpisodes.distinctBy { it.id }) {
            val path = episode.artwork?.localPath?.trim()?.takeIf(String::isNotEmpty) ?: continue
            val imageFile = File(path)
            if (!imageFile.isFile ||
                imageFile.length() !in 4L..ReiAnixTraceMoeClient.MAX_IMAGE_BYTES
            ) continue

            val usable = withContext(Dispatchers.IO) {
                VideoThumbnailExtractor.isUsableThumbnailFile(imageFile.absolutePath)
            }
            if (!usable) continue

            enqueueTraceMoeSample(animeId, episode.id, imageFile)
        }
    }

    private var canonicalConsumersStarted = false
    private val initialCatalogLoadFinished = CompletableDeferred<Unit>()

    /** Wait only for the already persisted catalog, never for a scan or artwork.
     * The caller owns a bounded timeout and bypasses first-run/recovery. */
    internal suspend fun awaitInitialHomePresentation() {
        initialCatalogLoadFinished.await()
        val initial = nativeCatalogState.value
        if (initial.status != ReiAnixLibraryLoadStatus.READY || initial.animes.isEmpty()) return
        // Observe both flows, including empty/error transitions without a new Home emission.
        combine(nativeCatalogState, homeState) { catalog, home ->
            catalog.status == ReiAnixLibraryLoadStatus.EMPTY ||
                catalog.status == ReiAnixLibraryLoadStatus.ERROR ||
                home.status == ReiAnixLibraryLoadStatus.ERROR ||
                (home.animes.isNotEmpty() && home.sections != null &&
                    home.status != ReiAnixLibraryLoadStatus.EMPTY)
        }.first { it }
    }

    init {
        val dependencies = appDependencies
        viewModelScope.launch {
            // Queue projection-only refreshes until the canonical database is healthy.
            // Recovery mode already has its own route and will release this worker only
            // after bootstrap has accepted the restored database.
            if (dependencies != null) {
                dependencies.bootstrap.state.first { state ->
                    !state.recoveryRequired &&
                        state.stage == com.reianix.reianix_local.ReiAnixBootstrapStage.READY &&
                        state.persistenceStatus in setOf(
                            com.reianix.reianix_local.ReiAnixBootstrapPersistenceStatus.HEALTHY,
                            com.reianix.reianix_local.ReiAnixBootstrapPersistenceStatus.NOT_CREATED,
                        )
                }
            }
            // The initial load has priority. Invalidation signals stay conflated
            // until it finishes, rather than starting a competing catalog read.
            startCanonicalConsumersAfterDatabaseValidation()
            initialCatalogLoadFinished.await()
            for (ignored in projectionRefreshRequests) {
                try {
                    if (dependencies == null) {
                        refreshNativeCatalog()
                    } else {
                        refreshCanonicalCatalogAfterBootstrapValidation()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.e(TAG, "Projection-only refresh failed", error)
                }
            }
        }
        if (dependencies == null) {
            // Isolated UI/test construction has no process bootstrap to await.
            startCanonicalConsumersAfterDatabaseValidation()
        } else {
            viewModelScope.launch {
                dependencies.bootstrap.state.first { state ->
                    !state.recoveryRequired &&
                        state.stage == com.reianix.reianix_local.ReiAnixBootstrapStage.READY &&
                        state.persistenceStatus in setOf(
                            com.reianix.reianix_local.ReiAnixBootstrapPersistenceStatus.HEALTHY,
                            com.reianix.reianix_local.ReiAnixBootstrapPersistenceStatus.NOT_CREATED,
                        )
                }
                startCanonicalConsumersAfterDatabaseValidation()
            }
        }
    }

    @Synchronized
    private fun startCanonicalConsumersAfterDatabaseValidation() {
        if (canonicalConsumersStarted) return
        canonicalConsumersStarted = true

        viewModelScope.launch { consumeEpisodeThumbnailQueue() }
        viewModelScope.launch { observeAutomaticEpisodeThumbnails() }

        // Read the canonical catalog and rehydrate saved thumbnails after app startup.
        // New publication events are buffered while this runs, so older saved images
        // enter the per-anime stream before thumbnails published during startup.
        viewModelScope.launch {
            try {
                refreshNativeCatalog()
            } finally {
                initialCatalogLoadFinished.complete(Unit)
            }
            for (publication in traceMoePublicationQueue) {
                processPublishedEpisodeThumbnail(publication)
            }
        }

        // A catalog metadata-only commit must refresh Details even when no artwork was
        // downloaded. This independent stream cannot start, delay or retry poster work.
        appDependencies?.candidateMetadataService?.updates?.let { updates ->
            viewModelScope.launch {
                val affected = linkedSetOf<Long>()
                updates.onEach { affected += it }
                    .conflate()
                    .collect {
                        val ids = affected.toSet()
                        affected.clear()
                        refreshNativeCatalog(ids)
                    }
            }
        }

        // Local TV writes use the same scoped projection as other SQLite mutations.
        if (appDependencies != null) {
            viewModelScope.launch {
                initialCatalogLoadFinished.await()
                val affected = linkedSetOf<Long>()
                com.reianix.reianix_local.player.tv.ReiAnixLibraryShareUpdates.changes
                    .onEach { affected += it }.conflate().collect {
                        val ids = affected.toSet()
                        affected.clear()
                        refreshNativeCatalog(ids, committedPlayback = true)
                    }
            }
        }

        // Cover presentation is independent of episode thumbnails and Trace.moe.
        // Both coroutines mutate the pending sets only on viewModelScope/Main.
        appDependencies?.artworkService?.publishedArtworks?.let { publications ->
            viewModelScope.launch {
                val pendingCovers = linkedSetOf<Long>()
                val wake = Channel<Unit>(Channel.CONFLATED)
                launch {
                    initialCatalogLoadFinished.await()
                    for (ignored in wake) {
                        if (pendingCovers.isEmpty()) continue
                        delay(150L) // Fixed window, not debounce: arrivals cannot starve publication.
                        while (pendingCovers.isNotEmpty()) {
                            val ids = ReiAnixArtworkWorkPolicy.prioritize(pendingCovers.toList())
                                .take(ReiAnixArtworkWorkPolicy.publicationBatchLimit()).toSet()
                            pendingCovers.removeAll(ids)
                            ReiAnixArtworkWorkPolicy.awaitPresentationFrame()
                            try {
                                refreshNativeCatalog(ids, revalidateArtwork = true)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                Log.e(TAG, "Cover projection failed; requesting canonical refresh", error)
                                projectionRefreshRequests.trySend(Unit)
                            }
                        }
                    }
                }
                val affected = linkedSetOf<Long>()
                val affectedEpisodes = linkedSetOf<Long>()
                publications.onEach { publication ->
                    enqueuePublishedEpisodeThumbnail(publication)
                    val id = publication.entityId.toLongOrNull()?.takeIf { it > 0L } ?: return@onEach
                    when (publication.entityType) {
                        "anime", "movie" -> {
                            pendingCovers.add(id)
                            wake.trySend(Unit)
                        }
                        "episode" -> {
                            val owner = catalogAnimeForEpisode(id) ?: return@onEach
                            affectedEpisodes.add(id)
                            affected.add(owner)
                        }
                    }
                }.filter { it.entityType == "episode" }.conflate().collect {
                    val ids = affected.toSet()
                    val episodeIds = affectedEpisodes.toSet()
                    affected.clear()
                    affectedEpisodes.clear()
                    if (ids.isNotEmpty()) {
                        refreshNativeCatalog(ids, revalidateArtwork = true, revalidateEpisodeIds = episodeIds)
                    }
                }
            }
        }

        // Opening the app must not schedule missing/stale remote artwork downloads.
        // Local episode thumbnails are coordinated separately by the serial queue above.
        // Player notifications are emitted only after a successful SQLite commit.
        // Periodic notifications arrive at the existing 15-second checkpoint, not the
        // 250 ms UI clock, so Compose remains responsive without excessive full queries.
        viewModelScope.launch {
            // Every committed episode matters when refreshes are scoped per anime.
            // Conflation/cancel-latest could silently lose a different anime's update.
            ReiAnixConsumptionService.playbackChanges
                .collect { change ->
                    Log.d(
                        TAG,
                        "Native playback committed episodeId=${change.episodeId} " +
                            "event=${change.eventType} sessionId=${change.playerSessionId} " +
                            "playerGeneration=${change.playerGeneration} " +
                            "transitionGeneration=${change.transitionGeneration}",
                    )
                    val animeId = catalogAnimeForEpisode(change.episodeId)
                    refreshNativeCatalog(animeId?.let(::setOf), committedPlayback = true)
                }
        }

        // Load catalog records directly from the canonical SQLite repository. The legacy
        // snapshot is retained only for storage/onboarding and diagnostic scan state.
        viewModelScope.launch {
            NativeScanController.progress
                .map(::terminalLibraryScans)
                .distinctUntilChanged()
                .conflate()
                .collect { terminalScans ->
                    // Previously completed scans are acknowledged at construction.
                    // New terminal events must be read before the UI leaves scanning.
                    // Serial reads avoid cancelling a reconciliation midway through.
                    if (hasUnpublishedLibraryScan(terminalScans, nativeCatalogState.value.reconciledScans)) {
                        refreshNativeCatalog(reconciledScans = terminalScans)
                    }
                }
        }
        // Legacy commands can still mutate unrelated fields; their revision is only an
        // invalidation signal. Actual anime/episode values are always reread from SQLite.
        viewModelScope.launch {
            repository.state
                .map { it.revision }
                .distinctUntilChanged()
                .drop(1)
                .collect { projectionRefreshRequests.trySend(Unit) }
        }

        libraryFilterJob?.cancel()
        libraryFilterJob = viewModelScope.launch {
            libraryFilters
                .drop(1) // The initial catalog loads the current filter, including values applied before startup.
                .debounce(SEARCH_DEBOUNCE_MS)
                .distinctUntilChanged()
                .collectLatest { filters ->
                    loadNativeLibraryPage(
                        page = 0,
                        pageSize = configuredLibraryPageSize,
                        query = filters.query,
                        genre = filters.selectedGenreKey ?: "Todos",
                        sort = filters.sort,
                        favoritesOnly = filters.favoritesOnly,
                        watchingOnly = filters.watchingOnly,
                        completedOnly = filters.completedOnly,
                        reset = true,
                    )
                }
        }

    }

    /**
     * Recovery restore uses this path after the process bootstrap has revalidated the
     * canonical database. Unlike refresh(), this never starts a scan or Python catalog
     * page request; it reloads the committed SQLite catalog and its local filtered page.
     */
    suspend fun refreshCanonicalCatalogAfterBootstrapValidation(): Boolean {
        val state = appDependencies?.bootstrap?.state?.value ?: return false
        if (
            state.recoveryRequired ||
            state.stage != com.reianix.reianix_local.ReiAnixBootstrapStage.READY ||
            state.persistenceStatus !in setOf(
                com.reianix.reianix_local.ReiAnixBootstrapPersistenceStatus.HEALTHY,
                com.reianix.reianix_local.ReiAnixBootstrapPersistenceStatus.NOT_CREATED,
            )
        ) return false

        startCanonicalConsumersAfterDatabaseValidation()
        refreshNativeCatalog()
        return nativeCatalogState.value.status != com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.ERROR &&
            nativePagedLibraryState.value.status != com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.ERROR
    }

    private suspend fun refreshNativeCatalog(
        affectedAnimeIds: Set<Long>? = null,
        revalidateArtwork: Boolean = false,
        revalidateAllEpisodes: Boolean = false,
        revalidateEpisodeIds: Set<Long> = emptySet(),
        committedPlayback: Boolean = false,
        reconciledScans: Map<String, Long?>? = null,
    ) = withContext(Dispatchers.Default) {
        if (affectedAnimeIds?.isEmpty() == true) return@withContext
        nativeCatalogReloadMutex.withLock {
            try {
                val previous = nativeCatalogState.value
                val initialReadStarted = if (previous.status == ReiAnixLibraryLoadStatus.LOADING) android.os.SystemClock.elapsedRealtime() else null
                val catalog = previous.catalog
                val incremental = affectedAnimeIds != null && catalog.entries.isNotEmpty()
                val changedRows = nativeLibraryRepository.loadLibraryCatalogRows(
                    if (incremental) affectedAnimeIds else null,
                )
                // Add/remove/reorder only after reading the canonical SQL order.
                val canPatch = incremental && changedRows.size == affectedAnimeIds?.size &&
                    changedRows.all { row ->
                        val old = catalog[row.anime.id]?.row
                        old != null && old.anime.title == row.anime.title && old.anime.addedAt == row.anime.addedAt
                    }
                val rows = if (incremental && !canPatch) nativeLibraryRepository.loadLibraryCatalogRows()
                    else changedRows
                val changedIds = linkedSetOf<Long>()
                var episodeOwners: MutableMap<Long, Long>? = null
                var affectsQueries = !canPatch
                var affectsContinueWatching = !canPatch

                fun project(row: ReiAnixLibraryCatalogRow): ReiAnixCatalogProjection.Entry {
                    val previousEntry = catalog[row.anime.id]
                    val sameRow = previousEntry?.row == row
                    if (previousEntry != null && sameRow && !revalidateArtwork) {
                        return previousEntry
                    }
                    val onlyArtwork = previousEntry != null && row.differsOnlyInArtworkFrom(previousEntry.row)
                    val anime = ReiAnixNativeLibraryCatalogProjector.projectAnime(
                        row, previousEntry?.takeIf { onlyArtwork }, revalidateAllEpisodes, revalidateEpisodeIds,
                    )
                        .let { projected ->
                            previousEntry?.anime?.takeIf { it == projected } ?: projected
                        }
                    // The backing file was revalidated even when the row was unchanged.
                    // Reuse the entry only if neither canonical data nor presentation changed.
                    if (previousEntry != null && sameRow && previousEntry.anime === anime) {
                        return previousEntry
                    }
                    if (previousEntry == null || previousEntry.anime !== anime) changedIds += row.anime.id
                    if (!onlyArtwork) affectsQueries = true
                    return ReiAnixCatalogProjection.Entry(row, anime, previousEntry, onlyArtwork).also {
                        if (it.continueWatching != previousEntry?.continueWatching) affectsContinueWatching = true
                    }
                }

                val result = if (canPatch) {
                    var updated: MutableList<ReiAnixCatalogProjection.Entry>? = null
                    for (row in rows) {
                        val index = catalog.positions.getValue(row.anime.id)
                        val replacement = project(row)
                        if (catalog.entries[index] === replacement) continue
                        val entries = updated ?: catalog.entries.toMutableList().also { updated = it }
                        val previousEntry = entries[index]
                        entries[index] = replacement
                        val oldEpisodes = previousEntry.row.episodes
                        if (oldEpisodes.size != row.episodes.size ||
                            oldEpisodes.indices.any { oldEpisodes[it].id != row.episodes[it].id }
                        ) {
                            val owners = episodeOwners ?: catalog.episodeOwners.toMutableMap().also { episodeOwners = it }
                            oldEpisodes.forEach { if (owners[it.id] == row.anime.id) owners.remove(it.id) }
                            row.episodes.forEach { owners[it.id] = row.anime.id }
                        }
                    }
                    updated?.let { ReiAnixCatalogProjection(it, catalog.positions, episodeOwners ?: catalog.episodeOwners) }
                        ?: catalog
                } else {
                    val entries = rows.map(::project)
                    val positions = buildMap {
                        entries.forEachIndexed { index, entry -> put(entry.anime.id, index) }
                    }
                    val owners = buildMap {
                        rows.forEach { row -> row.episodes.forEach { put(it.id, row.anime.id) } }
                    }
                    ReiAnixCatalogProjection(entries, positions, owners)
                }
                val continueWatching = if (affectsContinueWatching) {
                    ReiAnixNativeLibraryCatalogProjector.combineContinueWatching(
                        result.entries.asSequence().flatMap { it.continueWatching },
                    )
                } else previous.continueWatching
                nativeCatalogState.value = NativeCatalogState(
                    status = if (result.entries.isEmpty()) ReiAnixLibraryLoadStatus.EMPTY else ReiAnixLibraryLoadStatus.READY,
                    catalog = result,
                    continueWatching = continueWatching,
                    searchRevision = previous.searchRevision + if (affectsQueries) 1L else 0L,
                    // Profile SQL includes history not present in the visible catalog.
                    profileDataRevision = previous.profileDataRevision + if (affectsQueries || committedPlayback) 1L else 0L,
                    revision = previous.revision + if (result !== catalog) 1L else 0L,
                    patchedAnimeIds = if (result === catalog) previous.patchedAnimeIds else changedIds.takeIf { canPatch },
                    reconciledScans = reconciledScans ?: previous.reconciledScans,
                )
                if (initialReadStarted != null) {
                    Log.d(TAG, "INITIAL_CATALOG_READY count=${result.entries.size} durationMs=${android.os.SystemClock.elapsedRealtime() - initialReadStarted}")
                }

                // A full catalog rebuild may remove the last local episode of
                // an anime. Drop those cards immediately from the retained SQL
                // page while the replacement query is pending. Existing page
                // generation and reload mutex protect against stale results.
                if (!canPatch && catalog.positions.keys.any { it !in result.positions }) {
                    nativePagedLibraryState.update { page ->
                        page.copy(animes = page.animes.mapNotNull { result[it.id]?.anime })
                    }
                }
                val page = nativePagedLibraryState.value
                if (!canPatch || (affectsQueries && libraryFilters.value != ReiAnixLibraryFilters()) ||
                    (page.loadedPage < 0 && !page.isLoading)
                ) {
                    withContext(Dispatchers.Main.immediate) {
                        val filters = libraryFilters.value
                        // First load: the validated catalog already has the exact
                        // membership and default SQL ordering. Avoid immediately
                        // querying/counting the same rows a second time.
                        if (previous.status == ReiAnixLibraryLoadStatus.LOADING &&
                            filters == ReiAnixLibraryFilters() &&
                            nativePagedLibraryState.value.loadedPage < 0
                        ) {
                            val total = result.animes.size
                            val size = configuredLibraryPageSize
                            val count = if (size == REIANIX_LIBRARY_ALL_ITEMS) total else size.coerceIn(12, 72).coerceAtMost(total)
                            val generation = nativePageGeneration.incrementAndGet()
                            nativePageJob?.cancel()
                            lastPersonalFilterKey = filters.personalFilterKey
                            nativePagedLibraryState.value = ReiAnixLibraryPagedUiState(
                                status = if (total == 0) ReiAnixLibraryLoadStatus.EMPTY else ReiAnixLibraryLoadStatus.READY,
                                animes = result.animes.subList(0, count),
                                totalCount = total,
                                hasMore = count < total,
                                loadedPage = 0,
                                pageSize = size,
                                generation = generation,
                                sort = filters.sort,
                            )
                        } else loadNativeLibraryPage(
                            page = 0,
                            pageSize = configuredLibraryPageSize,
                            query = filters.query,
                            genre = filters.selectedGenreKey ?: "Todos",
                            sort = filters.sort,
                            favoritesOnly = filters.favoritesOnly,
                            watchingOnly = filters.watchingOnly,
                            completedOnly = filters.completedOnly,
                            reset = true,
                        )
                    }
                }
                if (canPatch && changedIds.isNotEmpty()) {
                    nativePagedLibraryState.update { page ->
                        if (page.animes.none { it.id in changedIds }) page
                        else page.copy(animes = page.animes.map { anime ->
                            if (anime.id in changedIds) result[anime.id]?.anime ?: anime else anime
                        })
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Native canonical library projection failed", error)
                val previous = nativeCatalogState.value
                nativeCatalogState.value = previous.copy(
                    status = ReiAnixLibraryLoadStatus.ERROR,
                    error = error.message ?: error::class.java.simpleName,
                    profileDataRevision = previous.profileDataRevision + if (committedPlayback) 1L else 0L,
                    reconciledScans = reconciledScans ?: previous.reconciledScans,
                )
                nativePagedLibraryState.update { page ->
                    page.copy(
                        status = if (previous.animes.isEmpty()) ReiAnixLibraryLoadStatus.ERROR else page.status,
                        isLoading = false,
                        isRefreshingPage = false,
                        error = error.message ?: if (previous.animes.isEmpty()) "Não foi possível ler a biblioteca SQLite."
                            else "A atualização da biblioteca falhou; dados anteriores foram preservados.",
                    )
                }
            }
        }
    }

    private fun loadNativeLibraryPage(
        page: Int = 0,
        pageSize: Int = configuredLibraryPageSize,
        query: String = "",
        genre: String = "Todos",
        sort: String = "Mais recentes",
        favoritesOnly: Boolean = false,
        watchingOnly: Boolean = false,
        completedOnly: Boolean = false,
        reset: Boolean = page == 0,
    ) {
        val requestedPage = page.coerceAtLeast(0)
        val normalizedPageSize = if (pageSize == REIANIX_LIBRARY_ALL_ITEMS) {
            REIANIX_LIBRARY_ALL_ITEMS
        } else {
            pageSize.coerceIn(12, 72)
        }
        val generation = if (reset) {
            nativePageGeneration.incrementAndGet()
        } else {
            nativePageGeneration.get().let { current ->
                if (current > 0L) current else nativePageGeneration.incrementAndGet()
            }
        }
        val normalizedGenre = genre.takeIf { it != "Todos" }?.trim()
        val previous = nativePagedLibraryState.value
        val personalFilters = libraryFilters.value
        val personalKey = personalFilters.personalFilterKey
        val samePersonalFilters = lastPersonalFilterKey == personalKey
        lastPersonalFilterKey = personalKey
        val retainedPageIndex = if (reset && samePersonalFilters) {
            ReiAnixLibraryRefreshWindow.retainedPageIndex(
                previous = previous,
                pageSize = normalizedPageSize,
                query = query,
                genreKey = normalizedGenre,
                sort = sort,
                favoritesOnly = favoritesOnly,
                watchingOnly = watchingOnly,
                completedOnly = completedOnly,
            )
        } else {
            null
        }
        // Refresh the loaded prefix so Compose can retain the visible item's key.
        val queryLimit = if (retainedPageIndex != null &&
            normalizedPageSize != REIANIX_LIBRARY_ALL_ITEMS
        ) {
            ((retainedPageIndex.toLong() + 1) * normalizedPageSize).coerceAtMost(Int.MAX_VALUE.toLong() - 1).toInt()
        } else if (normalizedPageSize == REIANIX_LIBRARY_ALL_ITEMS) {
            ReiAnixLibraryQueryService.DEFAULT_PAGE_SIZE
        } else {
            normalizedPageSize
        }
        nativePagedLibraryState.value = if (reset && retainedPageIndex != null) {
            previous.copy(
                generation = generation,
                isLoading = true,
                isRefreshingPage = true,
                requestId = null,
                error = null,
            )
        } else if (reset) {
            ReiAnixLibraryPagedUiState(
                status = com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING,
                isLoading = true,
                pageSize = normalizedPageSize,
                generation = generation,
                query = query.trim(),
                genreKey = normalizedGenre,
                favoritesOnly = favoritesOnly,
                watchingOnly = watchingOnly,
                completedOnly = completedOnly,
                sort = sort.trim().ifEmpty { "Mais recentes" },
            )
        } else if (previous.generation == generation) {
            previous.copy(
                isLoading = true,
                pageSize = normalizedPageSize,
                query = query.trim(),
                genreKey = normalizedGenre,
                favoritesOnly = favoritesOnly,
                watchingOnly = watchingOnly,
                completedOnly = completedOnly,
                sort = sort.trim().ifEmpty { "Mais recentes" },
                error = null,
            )
        } else {
            previous
        }

        if (reset) nativePageJob?.cancel()
        nativePageJob = viewModelScope.launch(Dispatchers.Default) {
            val catalog = nativeCatalogState.value
            if (catalog.status == com.reianix.reianix_local.ui.model.ReiAnixLibraryLoadStatus.LOADING) return@launch
            if (generation != nativePageGeneration.get()) return@launch

            val offsetLong = requestedPage.toLong() * normalizedPageSize.toLong()
            val offset = offsetLong.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val current = nativePagedLibraryState.value
            if (current.generation != generation) return@launch
            val result = nativeLibraryQueries.searchAnime(
                searchText = query,
                genreKey = normalizedGenre,
                favoritesOnly = favoritesOnly,
                watchingOnly = watchingOnly,
                completedOnly = completedOnly,
                sortLabel = sort,
                limit = queryLimit,
                offset = if (normalizedPageSize == REIANIX_LIBRARY_ALL_ITEMS) 0 else offset,
                libraryOnly = true,
                allResults = normalizedPageSize == REIANIX_LIBRARY_ALL_ITEMS,
                watchState = personalFilters.watchState,
                labelFilter = personalFilters.labelFilter,
                unwatchedOnly = personalFilters.unwatchedOnly,
                pinnedOnly = personalFilters.pinnedOnly,
                retainLibraryWindow = retainedPageIndex != null && normalizedPageSize != REIANIX_LIBRARY_ALL_ITEMS,
            )
            nativeCatalogReloadMutex.withLock {
                if (generation != nativePageGeneration.get()) return@launch
                val latest = nativeCatalogState.value.catalog
                val successfulPage = (result as? ReiAnixLibraryQueryResult.Success)?.value
                val pageItems = successfulPage?.animeIds?.mapNotNull { latest[it]?.anime }
                val missingItems = successfulPage != null && pageItems?.size != successfulPage.animeIds.size
                val error = when {
                    missingItems -> "A consulta SQLite encontrou alterações concorrentes; a biblioteca será relida."
                    result is ReiAnixLibraryQueryResult.Failure -> result.cause.message?.takeIf(String::isNotBlank)
                        ?: "Não foi possível consultar a biblioteca SQLite."
                    result is ReiAnixLibraryQueryResult.NotFound -> "A consulta da biblioteca retornou um resultado inconsistente."
                    else -> null
                }
                nativePagedLibraryState.update { pageState ->
                    if (pageState.generation != generation || generation != nativePageGeneration.get()) return@update pageState
                    when {
                        error != null -> pageState.copy(
                            status = if (pageState.animes.isEmpty()) ReiAnixLibraryLoadStatus.ERROR else pageState.status,
                            isLoading = false,
                            isRefreshingPage = false,
                            requestId = null,
                            error = error,
                        )
                        successfulPage != null && pageItems != null -> pageState.copy(
                            status = ReiAnixLibraryLoadStatus.READY,
                            animes = if (reset) pageItems else (pageState.animes + pageItems).distinctBy { it.id },
                            totalCount = successfulPage.totalCount,
                            hasMore = successfulPage.hasMore,
                            loadedPage = if (reset) retainedPageIndex ?: requestedPage else requestedPage,
                            isLoading = false,
                            isRefreshingPage = false,
                            requestId = null,
                            error = null,
                        )
                        else -> pageState.copy(
                            status = if (requestedPage == 0) ReiAnixLibraryLoadStatus.EMPTY else pageState.status,
                            animes = if (requestedPage == 0) emptyList() else pageState.animes,
                            totalCount = if (requestedPage == 0) 0 else pageState.totalCount,
                            hasMore = false,
                            loadedPage = if (requestedPage == 0) 0 else pageState.loadedPage,
                            isLoading = false,
                            isRefreshingPage = false,
                            requestId = null,
                            error = null,
                        )
                    }
                }
                if (missingItems && generation == nativePageGeneration.get()) refreshCatalogProjection()
            }
        }
    }

    fun loadNextLibraryPage() {
        val page = pagedLibraryState.value
        if (!page.hasMore || page.isLoading || page.loadedPage < 0) return
        val filters = libraryFilters.value
        if (lastPersonalFilterKey != (filters.personalFilterKey) ||
            ReiAnixLibraryRefreshWindow.retainedPageIndex(
                previous = page,
                pageSize = configuredLibraryPageSize,
                query = filters.query,
                genreKey = filters.selectedGenreKey,
                sort = filters.sort,
                favoritesOnly = filters.favoritesOnly,
                watchingOnly = filters.watchingOnly,
                completedOnly = filters.completedOnly,
            ) == null
        ) return
        loadNativeLibraryPage(
            page = page.loadedPage + 1,
            pageSize = configuredLibraryPageSize,
            query = filters.query,
            genre = filters.selectedGenreKey ?: "Todos",
            sort = filters.sort,
            favoritesOnly = filters.favoritesOnly,
            watchingOnly = filters.watchingOnly,
            completedOnly = filters.completedOnly,
            reset = false,
        )
    }

    /** Start the platform SAF selector natively from the Compose storage surface. */
    fun selectSafTree() {
        appContext.startActivity(MainActivity.createNativeStorageActionIntent(appContext, "select_tree"))
    }

    fun dismissStorageOnboarding() = repository.dismissStorageOnboarding()

    /**
     * Requests native release first. MainActivity owns the permission -> canonical SQLite
     * removal transaction and calls onSafRemovalTerminal only after the durable result.
     */
    private val pendingSafRemovalReferences = ConcurrentHashMap.newKeySet<String>()

    fun removeSafTree(reference: String) {
        val normalized = reference.trim()
        if (normalized.isBlank()) return
        if (!pendingSafRemovalReferences.add(normalized)) {
            Log.i("ReiAnixLibraryViewModel", "Ignoring duplicate SAF removal request while pending")
            return
        }
        try {
            appContext.startActivity(
                MainActivity.createNativeStorageActionIntent(appContext, "release_tree", normalized),
            )
        } catch (error: Exception) {
            pendingSafRemovalReferences.remove(normalized)
            Log.e("ReiAnixLibraryViewModel", "Could not dispatch native SAF removal", error)
        }
    }

    /** Refresh Compose only after MainActivity publishes a terminal native result. */
    fun onSafRemovalTerminal(reference: String) {
        pendingSafRemovalReferences.remove(reference.trim())
        refreshNativeFolders()
        viewModelScope.launch {
            // Refresh the committed native catalog directly; do not wait for
            // the compatibility mailbox or a new disk/metadata scan.
            refreshNativeCatalog()
            repository.publishCatalog()
        }
    }

    fun applyLibraryFilters(filters: ReiAnixLibraryFilters) {
        _libraryFilters.value = filters
    }

    // The status editor owns preferences separately from artwork/catalog mutations.
    // Re-query only when such a filter is active and the user returns to Library.
    fun refreshPersonalLibraryFilters() {
        val filters = libraryFilters.value
        if (!filters.hasPersonalFilters) return
        loadNativeLibraryPage(
            page = 0,
            query = filters.query,
            genre = filters.selectedGenreKey ?: "Todos",
            sort = filters.sort,
            favoritesOnly = filters.favoritesOnly,
            watchingOnly = filters.watchingOnly,
            completedOnly = filters.completedOnly,
            reset = true,
        )
    }

    fun setLibrarySearchQuery(value: String) {
        _libraryFilters.value = _libraryFilters.value.copy(query = value)
    }

    fun setLibrarySort(label: String) {
        val normalized = ReiAnixLibrarySort.fromLabel(label).label
        _libraryFilters.value = _libraryFilters.value.copy(sort = normalized)
    }

    fun setLibraryGenreFilter(key: String?) {
        _libraryFilters.value = _libraryFilters.value.copy(selectedGenreKey = key)
    }

    fun toggleLibraryFavoritesFilter() {
        _libraryFilters.value = _libraryFilters.value.copy(
            favoritesOnly = !_libraryFilters.value.favoritesOnly,
        )
    }

    fun toggleLibraryWatchingFilter() {
        _libraryFilters.value = _libraryFilters.value.copy(
            watchingOnly = !_libraryFilters.value.watchingOnly,
            unwatchedOnly = if (!_libraryFilters.value.watchingOnly) false else _libraryFilters.value.unwatchedOnly,
        )
    }

    fun toggleLibraryCompletedFilter() {
        _libraryFilters.value = _libraryFilters.value.copy(
            completedOnly = !_libraryFilters.value.completedOnly,
        )
    }

    fun clearLibraryFilters() {
        _libraryFilters.value = ReiAnixLibraryFilters(
            sort = librarySortLabelForSetting(appliedLibrarySortDefault),
        )
    }

    /**
     * Persist personal-list membership in the canonical SQLite database. Do not
     * route this through episode watched/progress state. Refresh the shared
     * canonical catalog projection only after the transaction has succeeded.
     */
    fun toggleFavorite(animeId: Long) {
        if (animeId <= 0L) {
            _personalListMutationError.value = "Não foi possível alterar Minha Lista: identificador inválido."
            return
        }
        viewModelScope.launch {
            _personalListMutationError.value = null
            when (val result = personalListService.toggle(animeId)) {
                is com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.Success -> {
                    refreshNativeCatalog(setOf(animeId))
                    repository.publishCatalog()
                }
                com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.NotFound ->
                    _personalListMutationError.value = "Este anime não existe mais na biblioteca local."
                com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.Conflict ->
                    _personalListMutationError.value = "Minha Lista foi alterada por outra operação. Atualize e tente novamente."
                is com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.Failure ->
                    _personalListMutationError.value = result.cause.message
                        ?.takeIf(String::isNotBlank)
                        ?.let { "Não foi possível salvar Minha Lista: $it" }
                        ?: "Não foi possível salvar Minha Lista."
            }
        }
    }

    suspend fun personalListItems() = personalListService.list()

    suspend fun addToPersonalList(animeId: Long) = updatePersonalListMembership(animeId) {
        personalListService.add(animeId)
    }

    suspend fun removeFromPersonalList(animeId: Long) = updatePersonalListMembership(animeId) {
        personalListService.remove(animeId)
    }

    private suspend fun updatePersonalListMembership(
        animeId: Long,
        operation: suspend () -> com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result<Boolean>,
    ): com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result<Boolean> {
        _personalListMutationError.value = null
        val result = operation()
        when (result) {
            is com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.Success -> {
                refreshNativeCatalog(setOf(animeId))
                repository.publishCatalog()
            }
            com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.NotFound ->
                _personalListMutationError.value = "Este anime não existe mais na biblioteca local."
            com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.Conflict ->
                _personalListMutationError.value = "Minha Lista foi alterada por outra operação. Atualize e tente novamente."
            is com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.Failure ->
                _personalListMutationError.value = result.cause.message
                    ?.takeIf(String::isNotBlank)
                    ?.let { "Não foi possível salvar Minha Lista: $it" }
                    ?: "Não foi possível salvar Minha Lista."
        }
        return result
    }

    fun setEpisodeWatched(episodeId: Long, watched: Boolean) {
        if (episodeId <= 0L) {
            _consumptionMutationError.value = "Não foi possível atualizar o episódio: identificador inválido."
            return
        }
        viewModelScope.launch {
            _consumptionMutationError.value = null
            try {
                consumptionService.setWatched(episodeId, watched)
                val animeId = catalogAnimeForEpisode(episodeId)
                refreshNativeCatalog(animeId?.let(::setOf))
                // The projection bridge only republishes compatibility/diagnostic state;
                // the watched-state mutation itself is performed once by Kotlin.
                repository.publishCatalog()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _consumptionMutationError.value = error.message
                    ?.takeIf(String::isNotBlank)
                    ?.let { "Não foi possível atualizar o episódio: $it" }
                    ?: "Não foi possível atualizar o episódio."
            }
        }
    }

    /** Persist personal pin state in the canonical SQLite store and refresh native projections. */
    suspend fun toggleAnimePinnedNative(animeId: Long): Boolean {
        val pinned = nativeLibraryRepository.toggleAnimePinned(animeId)
        refreshNativeCatalog(setOf(animeId))
        repository.publishCatalog()
        return pinned
    }

    /** Remove o anime da biblioteca local (arquivos no aparelho ficam intactos). */
    suspend fun removeAnimeFromLibraryNative(animeId: Long): Boolean {
        val removed = nativeLibraryRepository.removeAnimeFromLibrary(animeId)
        if (removed) {
            refreshNativeCatalog()
            repository.publishCatalog()
        }
        return removed
    }

    /** Save the private note without modifying remote editorial metadata or another store. */
    suspend fun saveAnimePersonalNoteNative(animeId: Long, note: String?): String? {
        val saved = nativeLibraryRepository.setAnimePersonalNote(animeId, note)
        refreshNativeCatalog(setOf(animeId))
        repository.publishCatalog()
        return saved
    }

    /** Persist normalized personal tags in the canonical anime.user_tags field. */
    suspend fun saveAnimeUserTagsNative(animeId: Long, tags: List<String>): List<String> {
        val saved = nativeLibraryRepository.setAnimeUserTags(animeId, tags)
        refreshNativeCatalog(setOf(animeId))
        repository.publishCatalog()
        return saved
    }

    /** Persist a manual episode identity while preserving its playback progress and file identity. */
    suspend fun setEpisodeManualIdentificationNative(
        episodeId: Long,
        season: Int?,
        number: Double?,
        episodeType: String,
        title: String?,
    ) {
        nativeLibraryRepository.setEpisodeManualIdentification(
            episodeId = episodeId,
            season = season,
            number = number,
            episodeType = episodeType,
            title = title,
        )
        refreshNativeCatalog()
        repository.publishCatalog()
    }

    /**
     * Resolve a Compose playback request from canonical SQLite and request the
     * existing native MainActivity handoff. This path does not send open_media
     * through NativeMailbox or invoke the Python worker.
     */
    /** Publish native player handoff status into the existing library UI state. */
    fun reportNativePlayerHandoff(
        requestId: String,
        status: String,
        error: String? = null,
        externalChooser: Boolean = false,
    ) {
        repository.reportNativePlayerHandoff(requestId, status, error, externalChooser)
        val normalizedStatus = status.trim().uppercase(Locale.ROOT)
        val eventName = when (normalizedStatus) {
            "COMPLETED", "ACCEPTED", "SUCCESS" -> "PLAYER_HANDOFF_ACCEPTED"
            "CANCELLED", "CANCELED" -> "PLAYER_HANDOFF_CANCELLED"
            else -> "PLAYER_HANDOFF_FAILED"
        }

        if (eventName == "PLAYER_HANDOFF_ACCEPTED") {


        }
        synchronized(nativePlayerHandoffLock) {
            if (pendingNativePlayerHandoffRequestId == requestId) {
                pendingNativePlayerHandoffRequestId = null
            }
        }
    }

    /** Release the single-flight gate when the legacy runtime disconnects mid-handoff. */
    fun cancelPendingNativePlayerHandoff(reason: String = "runtime_disconnect") {
        val pending = synchronized(nativePlayerHandoffLock) {
            pendingNativePlayerHandoffRequestId
        } ?: return
        reportNativePlayerHandoff(
            requestId = pending,
            status = "CANCELLED",
            error = reason,
        )
    }

    internal fun cancelNativePlayerHandoff(requestId: String) {
        synchronized(nativePlayerHandoffLock) {
            if (pendingNativePlayerHandoffRequestId == requestId) {
                pendingNativePlayerHandoffRequestId = null
            }
        }
    }

    fun openEpisode(episodeId: Long, expectedAnimeId: Long? = null, favoriteSceneId: String? = null): String? {
        val requestId = UUID.randomUUID().toString()
        val duplicateRequestId = synchronized(nativePlayerHandoffLock) {
            val existing = pendingNativePlayerHandoffRequestId
            if (existing != null) {
                existing
            } else {
                pendingNativePlayerHandoffRequestId = requestId
                null
            }
        }
        if (duplicateRequestId != null) {
            Log.i(TAG, "PLAYER_HANDOFF_DUPLICATE_IGNORED episodeId=$episodeId pendingRequestId=$duplicateRequestId")

            // The legacy player_launch_inflight guard ignored duplicate play taps.
            // Returning null prevents Compose from treating the old request ID as
            // a new launch and leaves the first handoff as the only player request.
            return null
        }
        val isCurrentHandoff = {
            synchronized(nativePlayerHandoffLock) {
                pendingNativePlayerHandoffRequestId == requestId
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            var nativeIntentStarted = false
            try {
                require(episodeId > 0L) { "O identificador do episódio é inválido." }
                val progressLookupStartedAtMs = System.currentTimeMillis()


                val episode = nativeLibraryRepository.getEpisode(episodeId)
                    ?: run {

                        throw IllegalArgumentException("Episódio não encontrado no catálogo local.")
                    }

                require(expectedAnimeId == null || episode.animeId == expectedAnimeId) {
                    "O episódio não pertence ao anime solicitado."
                }
                require(episode.missing != true && episode.path.isNotBlank()) {
                    "Este episódio não possui uma mídia local disponível."
                }
                nativeLibraryRepository.getAnime(episode.animeId)
                    ?: throw IllegalStateException("O anime associado ao episódio não existe no catálogo.")

                val dependencies = appDependencies
                    ?: throw IllegalStateException("O grafo nativo ainda não está pronto para abrir episódios.")
                val persistedSettings = dependencies.sqliteSettingsRepository.allPreferences()
                fun preferenceValue(key: String): String =
                    persistedSettings[key] ?: ReiAnixSettingsContract.defaultFor(key).orEmpty()

                // Keep episode adjacency in one canonical SQLite query. This applies
                // the same availability predicate and ordering as the retained LibraryStore.
                val navigation = dependencies.sqliteLibraryRepository.playerNavigation(episodeId)
                    ?: throw IllegalArgumentException("O episódio não existe no catálogo local.")
                require(navigation.current.id == episodeId && navigation.current.animeId == episode.animeId) {
                    "O catálogo local mudou durante a abertura do episódio."
                }
                val canPrevious = navigation.previous != null
                val canNext = navigation.next != null

                val rawReference = episode.path.trim()
                val parsedReference = Uri.parse(rawReference)
                val mediaUri = when (parsedReference.scheme?.lowercase(Locale.ROOT)) {
                    "content", "file" -> parsedReference
                    null -> {
                        require(rawReference.startsWith("/")) {
                            "A referência de mídia local não é um caminho absoluto nem uma URI autorizada."
                        }
                        Uri.fromFile(File(rawReference))
                    }
                    else -> throw IllegalArgumentException(
                        "O ReiAnix aceita somente mídias locais autorizadas.",
                    )
                }

                val favoriteScene = favoriteSceneId?.let { id ->
                    com.reianix.reianix_local.player.PlayerLocalMetadataStore(appContext).favoriteScenes()
                        .firstOrNull { it.note.id == id && it.mediaId == mediaUri.toString() &&
                            (it.note.clipEndMs ?: -1L) > it.note.timestampMs }
                        ?: throw IllegalArgumentException("A cena favorita não está mais disponível.")
                }

                val resumeEnabled = preferenceValue("player.resume").toBooleanStrictOrNull() ?: true
                val playbackStart = resolveNativePlaybackStartPosition(
                    progressSeconds = episode.progress,
                    durationSeconds = episode.duration,
                    watched = episode.watched,
                    resumeEnabled = resumeEnabled,
                )

                if (playbackStart.progressInvalid) {
                    Log.w(
                        TAG,
                        "PLAYER_PROGRESS_REJECTED episodeId=${episode.id} reason=INVALID_PERSISTED_PROGRESS",
                    )

                }
                val createdAtMs = System.currentTimeMillis()
                val playerSessionId = UUID.randomUUID().toString()


                val title = episode.episodeTitle?.trim()?.takeIf { it.isNotEmpty() }
                    ?: episode.fileName.trim().takeIf { it.isNotEmpty() }
                    ?: "Episódio"

                val commandUri = Uri.parse("reianix://native").buildUpon()
                    .appendQueryParameter("action", "play")
                    .appendQueryParameter("request_id", requestId)
                    .appendQueryParameter("protocol_version", "2")
                    .appendQueryParameter("created_at", createdAtMs.toString())
                    .appendQueryParameter("uri", mediaUri.toString())
                    .appendQueryParameter("episode_id", episode.id.toString())
                    .appendQueryParameter("anime_id", episode.animeId.toString())
                    .appendQueryParameter("player_session_id", playerSessionId)
                    .appendQueryParameter("title", title)
                    .appendQueryParameter("media_file_name", episode.fileName)
                    .apply {
                        episode.number?.takeIf { it.isFinite() }?.let { number ->
                            appendQueryParameter("episode_number", number.toString().removeSuffix(".0"))
                        }
                        playbackStart.positionMsOverride?.let { positionMs ->
                            appendQueryParameter("position_ms", positionMs.toString())
                        }
                    }
                    .appendQueryParameter("can_next", canNext.toString())
                    .appendQueryParameter("can_previous", canPrevious.toString())
                    .appendQueryParameter(
                        "autoplay",
                        preferenceValue("player.autoplay_next").toBooleanStrictOrNull()?.toString() ?: "true",
                    )
                    .appendQueryParameter("native_compose", "true")

                val playerSettings = listOf(
                    "player.default_speed" to "setting_player_default_speed",
                    "player.engine" to "setting_player_engine",
                    "player.aspect_ratio" to "setting_player_aspect_ratio",
                    "player.zoom_enabled" to "setting_player_zoom_enabled",
                    "player.immersive" to "setting_player_immersive",
                    "player.rotation" to "setting_player_rotation",
                    "player.pip" to "setting_player_pip",
                    "player.lock_mode" to "setting_player_lock_mode",
                    "player.auto_hide_seconds" to "setting_player_auto_hide_seconds",
                    "player.double_tap_seek_seconds" to "setting_player_double_tap_seek_seconds",
                    "player.long_press_speed" to "setting_player_long_press_speed",
                    "player.max_video_resolution" to "setting_player_max_video_resolution",
                    "player.max_video_frame_rate" to "setting_player_max_video_frame_rate",
                    "player.max_audio_channels" to "setting_player_max_audio_channels",
                    "gestures.volume" to "setting_gestures_volume",
                    "gestures.brightness" to "setting_gestures_brightness",
                    "gestures.horizontal_seek" to "setting_gestures_horizontal_seek",
                    "gestures.double_tap" to "setting_gestures_double_tap",
                    "gestures.long_press" to "setting_gestures_long_press",
                    "audio.preferred_language" to "setting_audio_preferred_language",
                    "audio.preferred_subtitle_language" to "setting_audio_preferred_subtitle_language",
                    "audio.subtitles" to "setting_audio_subtitles",
                    "audio.subtitle_scale" to "setting_audio_subtitle_scale",
                    "audio.subtitle_bottom_padding" to "setting_audio_subtitle_bottom_padding",
                    "audio.subtitle_embedded_style" to "setting_audio_subtitle_embedded_style",
                )
                playerSettings.forEach { (preferenceKey, queryKey) ->
                    commandUri.appendQueryParameter(queryKey, preferenceValue(preferenceKey))
                }

                val intent = Intent(
                    Intent.ACTION_VIEW,
                    commandUri.build(),
                    appContext,
                    MainActivity::class.java,
                ).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP,
                )
                NativeInternalIntentGuard.stamp(appContext, intent)
                val handoffStarted = withContext(Dispatchers.Main) {
                    // A lifecycle disconnect can cancel the pending request while
                    // SQLite/settings work is running on Dispatchers.IO. Re-check
                    // on Main immediately before the side effect so a cancelled or
                    // superseded request cannot still launch NativePlayerActivity.
                    if (!isCurrentHandoff()) {
                        false
                    } else {

                        if (favoriteScene == null &&
                            ReiAnixSettingsContract.defaultPlayerMode(preferenceValue("player.default_player")) == "external"
                        ) {
                            val chooser = com.reianix.reianix_local.player.ExternalVideoChooser
                                .createIntent(appContext, mediaUri)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            appContext.startActivity(chooser)
                            reportNativePlayerHandoff(requestId, "COMPLETED", externalChooser = true)
                            return@withContext true
                        }

                        favoriteScene?.let {
                            com.reianix.reianix_local.player.ProfileClipHandoff.put(requestId, it)
                        }
                        try {
                            appContext.startActivity(intent)
                        } catch (failure: Exception) {
                            com.reianix.reianix_local.player.ProfileClipHandoff.clear(requestId)
                            throw failure
                        }
                        true
                    }
                }
                if (!handoffStarted) {


                    return@launch
                }
                nativeIntentStarted = true
            } catch (cancelled: CancellationException) {
                synchronized(nativePlayerHandoffLock) {
                    if (pendingNativePlayerHandoffRequestId == requestId) {
                        pendingNativePlayerHandoffRequestId = null
                    }
                }
                throw cancelled
            } catch (error: Exception) {
                Log.e(
                    TAG,
                    "Native Compose player handoff failed requestId=$requestId episodeId=$episodeId",
                    error,
                )


                reportNativePlayerHandoff(
                    requestId = requestId,
                    status = "FAILED",
                    error = error.message?.takeIf(String::isNotBlank)
                        ?: "Não foi possível preparar a reprodução local.",
                )
            } finally {
                if (!nativeIntentStarted) {
                    synchronized(nativePlayerHandoffLock) {
                        if (pendingNativePlayerHandoffRequestId == requestId) {
                            pendingNativePlayerHandoffRequestId = null
                        }
                    }
                }
            }
        }
        return requestId
    }


    override fun onCleared() {
        repository.close()
        super.onCleared()
    }
}
 
