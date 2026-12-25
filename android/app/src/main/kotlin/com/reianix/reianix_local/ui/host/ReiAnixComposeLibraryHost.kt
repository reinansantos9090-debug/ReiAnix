package com.reianix.reianix_local.ui.host

import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withTimeoutOrNull

import com.reianix.reianix_local.data.artwork.ReiAnixArtworkWorkPolicy

import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.flow.first
import com.reianix.reianix_local.MainActivity
import com.reianix.reianix_local.ReiAnixBootstrapPhase
import com.reianix.reianix_local.ReiAnixBootstrapPersistenceStatus
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ui.ReiAnixComposeRoot
import com.reianix.reianix_local.ui.theme.LocalReiAnixPosterSize
import com.reianix.reianix_local.ui.artwork.LocalReiAnixRemoteArtworkAllowed
import com.reianix.reianix_local.ui.navigation.ReiAnixNavigationHost
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToMyList
import com.reianix.reianix_local.ui.navigation.navigateToCollector
import com.reianix.reianix_local.ui.organize.ReiAnixOrganizeRoute
import com.reianix.reianix_local.ui.navigation.navigateToTopLevel
import com.reianix.reianix_local.ui.reiia.ReiTesteNavigator
import com.reianix.reianix_local.ui.settings.ReiAnixSettingsRoute
import com.reianix.reianix_local.ui.recovery.ReiAnixRecoveryRoute
import com.reianix.reianix_local.ui.storage.ReiAnixLibraryFolderOnboarding
import com.reianix.reianix_local.ui.storage.ReiAnixStorageRoute
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import com.reianix.reianix_local.viewmodel.ReiAnixSettingsViewModel
import com.reianix.reianix_local.ReiAnixAppDependencies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay

/**
 * Single native Compose root used during the incremental Flet -> Compose cutover.
 *
 * The legacy class name is retained because MainActivity, packaging checks and
 * the existing bridge already depend on it. Runtime-wise this is now the app
 * shell host rather than a Library-only surface.
 */
private data class HostLibrarySignal(
    val animeCount: Int,
    val scanInProgress: Boolean,
    val scanState: String,
    val lastScanStatus: String?,
)

class ReiAnixComposeLibraryHost(
    private val activity: MainActivity,
    private val libraryViewModel: ReiAnixLibraryViewModel,
    private val settingsViewModel: ReiAnixSettingsViewModel,
) {
    private var composeView: ComposeView? = null

    @Volatile
    private var composeNavController: NavHostController? = null
    private var lastHomeBackAtElapsedRealtimeMs: Long = 0L
    private var lastBackAtElapsedRealtimeMs: Long = 0L

    val isVisible: Boolean
        get() = composeView?.visibility == View.VISIBLE

    /**
     * Shows the single Compose shell. The first attach uses [startDestination];
     * later calls reuse the same ComposeView/NavHostController rather than
     * creating another root or another setContent tree.
     */
    fun show(
        startDestination: String = ReiAnixRoutes.LIBRARY,
        resetBackStack: Boolean = false,
    ) {
        val view = ensureAttached()
        if (view.tag != CONTENT_TAG) {
            view.tag = CONTENT_TAG
            view.setContent {
            val television = remember(activity) { com.reianix.reianix_local.player.DeviceInteractionProfile.detect(activity).isTelevision }
            val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
            val appearancePalette by settingsViewModel.appearancePalette.collectAsStateWithLifecycle()
            val navigationStyle by settingsViewModel.navigationStyle.collectAsStateWithLifecycle()
            val interfaceScale by settingsViewModel.interfaceScale.collectAsStateWithLifecycle()
            val appearanceCardSize by settingsViewModel.appearanceCardSize.collectAsStateWithLifecycle()
            val appearancePosterSize by settingsViewModel.appearancePosterSize.collectAsStateWithLifecycle()
            val appearanceShowThumbnails by settingsViewModel.appearanceShowThumbnails.collectAsStateWithLifecycle()
            val remoteArtworkAllowed by settingsViewModel.artworkDownloadsAllowed.collectAsStateWithLifecycle()
            val libraryPageSize by settingsViewModel.libraryPageSize.collectAsStateWithLifecycle()
            val librarySortDefault by settingsViewModel.librarySortDefault.collectAsStateWithLifecycle()
            val continueWatchingEnabled by settingsViewModel.continueWatchingEnabled.collectAsStateWithLifecycle()
            val continueWatchingLimit by settingsViewModel.continueWatchingLimit.collectAsStateWithLifecycle()
            // Apply persisted library preferences before the first Library visit.
            // This is independent of its navigation-entry lifecycle.
            LaunchedEffect(libraryViewModel, libraryPageSize, librarySortDefault) {
                libraryViewModel.applyLibrarySortDefault(librarySortDefault)
                libraryViewModel.applyLibraryPageSize(libraryPageSize)
            }
            // The shell needs only scan status and anime count. Observing the full
            // catalog here invalidated the navigation root on progress/cover changes.
            val librarySignalFlow = remember(libraryViewModel) {
                libraryViewModel.uiState
                    .map { state ->
                        HostLibrarySignal(
                            animeCount = state.animes.size,
                            scanInProgress = state.scanInProgress,
                            scanState = state.scanState,
                            lastScanStatus = state.lastScanStatus,
                        )
                    }
                    .distinctUntilChanged()
            }
            val initialLibrarySignal = remember(libraryViewModel) {
                libraryViewModel.uiState.value.let { state ->
                    HostLibrarySignal(
                        animeCount = state.animes.size,
                        scanInProgress = state.scanInProgress,
                        scanState = state.scanState,
                        lastScanStatus = state.lastScanStatus,
                    )
                }
            }
            val libraryState by librarySignalFlow.collectAsStateWithLifecycle(
                initialValue = initialLibrarySignal,
            )
            val bootstrapState by libraryViewModel.bootstrapState.collectAsStateWithLifecycle()

            LaunchedEffect(
                bootstrapState.phase,
                bootstrapState.stage,
                bootstrapState.persistenceStatus,
            ) {
                if (bootstrapState.phase == ReiAnixBootstrapPhase.DEGRADED) {
                    android.util.Log.w(
                        TAG,
                        "APP_BOOTSTRAP_DEGRADED stage=${bootstrapState.stage} " +
                            "persistence=${bootstrapState.persistenceStatus} " +
                            "warningCount=${bootstrapState.warnings.size}",
                    )
                }
            }
            val nativeOnboarding by activity.nativeStorageOnboardingState.collectAsStateWithLifecycle()
            val welcomeRequired by activity.welcomeNeedsSetup.collectAsStateWithLifecycle()
            val welcomeFolderPaths by activity.welcomeFolderPaths.collectAsStateWithLifecycle()

            val ordinaryEnrichmentPasses = remember { MutableStateFlow(0) }
            val artworkStartupReleased = remember { MutableStateFlow(false) }
            LaunchedEffect(activity) {
                activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    val observer = ReiAnixArtworkWorkPolicy.observeWindow(activity.window)
                    try { awaitCancellation() } finally { observer.close() }
                }
            }

            // A route mount must not cause remote reconciliation. Observe scan-state
            // transitions only; drop the first snapshot so a stored/idle state on process
            // startup never triggers AniList or artwork work.
            LaunchedEffect(libraryViewModel) {
                libraryViewModel.uiState
                    .map { it.scanInProgress }
                    .distinctUntilChanged()
                    .drop(1)
                    .filter { scanning -> !scanning }
                    .collectLatest {
                        // The completed scan is authoritative even before the UI projection catches up.
                        ordinaryEnrichmentPasses.value += 1
                        try {
                        val dependencies = ReiAnixAppDependencies.from(activity.applicationContext)
                        try {
                            withContext(Dispatchers.IO) {
                                dependencies.aniListIntegrationService.reconcileUnmatchedLibraryMetadata()
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            android.util.Log.w(
                                TAG,
                                "Native AniList reconciliation after scan failed. errorType=" +
                                    error::class.java.simpleName,
                            )
                        }
                        try {
                            withContext(Dispatchers.IO) {
                                dependencies.aniListIntegrationService.recoverMissingArtworkMetadata()
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            android.util.Log.w(
                                TAG,
                                "Native missing-artwork discovery after scan failed. errorType=" +
                                    error::class.java.simpleName,
                            )
                        }
                        runCatching { dependencies.artworkService.requestPendingArtwork() }
                            .onFailure { error ->
                                android.util.Log.w(
                                    TAG,
                                    "Native artwork backfill after scan failed. errorType=" +
                                        error::class.java.simpleName,
                                )
                            }

                        try {
                            withContext(Dispatchers.IO) {
                                dependencies.externalCatalogIntegrationService.enrichLibraryGaps(
                                    restartFromLibraryScan = true,
                                )
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            android.util.Log.w(
                                TAG,
                                "Supplemental catalog enrichment after scan failed. errorType=" +
                                    error::class.java.simpleName,
                            )
                        }
                        } finally {
                            ordinaryEnrichmentPasses.value -= 1
                        }
                    }
            }

            // Give the first persisted catalog/layout a bounded head start before
            // resuming durable artwork. No network work is added by route mounting.
            LaunchedEffect(
                libraryViewModel,
                bootstrapState.phase,
                bootstrapState.persistenceStatus,
            ) {
                if (
                    bootstrapState.phase != ReiAnixBootstrapPhase.READY ||
                    bootstrapState.persistenceStatus != ReiAnixBootstrapPersistenceStatus.HEALTHY
                ) return@LaunchedEffect

                artworkStartupReleased.value = false
                val dependencies = ReiAnixAppDependencies.from(activity.applicationContext)
                withTimeoutOrNull(900L) {
                    libraryViewModel.awaitInitialHomePresentation()
                    androidx.compose.runtime.withFrameNanos { }
                    androidx.compose.runtime.withFrameNanos { }
                }
                withContext(Dispatchers.IO) {
                    runCatching { dependencies.artworkService.requestPendingArtwork() }
                        .onFailure { error ->
                            android.util.Log.w(TAG, "Native artwork startup recovery failed", error)
                        }
                }
                artworkStartupReleased.value = true
            }

            // Recover missing metadata after the durable local artwork queue has
            // already been resumed. Keep this bounded metadata pass separate.
            LaunchedEffect(
                libraryViewModel,
                bootstrapState.phase,
                bootstrapState.persistenceStatus,
                libraryState.animeCount,
            ) {
                if (
                    bootstrapState.phase != ReiAnixBootstrapPhase.READY ||
                    bootstrapState.persistenceStatus != ReiAnixBootstrapPersistenceStatus.HEALTHY ||
                    libraryState.animeCount == 0
                ) return@LaunchedEffect

                artworkStartupReleased.first { it }
                ordinaryEnrichmentPasses.value += 1
                try {
                val dependencies = ReiAnixAppDependencies.from(activity.applicationContext)
                // Bound the wait so missing-cover discovery cannot starve.
                withTimeoutOrNull(1_200L) {
                    while (!withContext(Dispatchers.IO) { dependencies.artworkService.isOrdinaryArtworkIdle() }) delay(120L)
                }
                try {
                    withContext(Dispatchers.IO) {
                        dependencies.aniListIntegrationService.recoverMissingArtworkMetadata()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w(
                        TAG,
                        "Native missing-artwork metadata discovery failed. errorType=" +
                            error::class.java.simpleName,
                    )
                }
                try {
                    withContext(Dispatchers.IO) {
                        dependencies.externalCatalogIntegrationService.enrichLibraryGaps()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w(
                        TAG,
                        "Supplemental catalog startup enrichment failed. errorType=" +
                            error::class.java.simpleName,
                    )
                }

                // Optional metadata-only recovery need not compete with the
                // initial layout or start while the Activity is backgrounded.
                // Do not gate the ordinary missing-artwork discovery above.
                activity.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                androidx.compose.runtime.withFrameNanos { }
                // Prefer AniList for existing AniList posters; this metadata-only
                // lookup does not request artwork or change existing poster scheduling.
                try {
                    withContext(Dispatchers.IO) {
                        dependencies.aniListIntegrationService.recoverMetadataForReadyAniListPosters()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w(
                        TAG,
                        "Ready AniList-poster metadata recovery failed. errorType=" +
                            error::class.java.simpleName,
                    )
                }

                activity.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                // Backfill synopsis/details for posters already on disk from older
                // sessions. The recovery is metadata-only and yields whenever artwork
                // is actively downloading; it never queues a poster or a media scan.
                try {
                    withContext(Dispatchers.IO) {
                        dependencies.externalCatalogIntegrationService.recoverMetadataForReadyPosters()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w(
                        TAG,
                        "Ready-poster metadata recovery failed. errorType=" +
                            error::class.java.simpleName,
                    )
                }
                } finally {
                    ordinaryEnrichmentPasses.value -= 1
                }
            }

            // Separate pass: observe completed enrichment and late Kitsu publications.
            // Ordinary loading never awaits this pass, even on a large library.
            LaunchedEffect(libraryViewModel, bootstrapState.phase, bootstrapState.persistenceStatus) {
                if (bootstrapState.phase != ReiAnixBootstrapPhase.READY ||
                    bootstrapState.persistenceStatus != ReiAnixBootstrapPersistenceStatus.HEALTHY
                ) return@LaunchedEffect
                val dependencies = ReiAnixAppDependencies.from(activity.applicationContext)
                merge(
                    ordinaryEnrichmentPasses.filter { it == 0 }.map { Unit },
                    dependencies.artworkService.publishedArtworks
                        // Cached remote publications use the generic AniList label;
                        // inspect the persisted provider URL in the upgrade pass instead.
                        .filter { it.entityType in setOf("anime", "movie") &&
                            it.artworkType in setOf("poster", "cover", "backdrop", "banner") }.map { Unit },
                    libraryViewModel.uiState.map { it.scanInProgress }.distinctUntilChanged()
                        .filter { !it }.map { Unit },
                    // Retry transient failures even if no new cover is published.
                    flow { while (true) { delay(15 * 60_000L); emit(Unit) } },
                ).debounce(1_000L).conflate().collect {
                    try {
                        withContext(Dispatchers.IO) {
                            dependencies.aniListIntegrationService.upgradeKitsuLibraryToAniList {
                                activity.lifecycle.currentStateFlow.value.isAtLeast(Lifecycle.State.RESUMED) &&
                                    ordinaryEnrichmentPasses.value == 0 &&
                                    !libraryViewModel.uiState.value.scanInProgress &&
                                    dependencies.artworkService.isOrdinaryArtworkIdle()
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        android.util.Log.w(TAG, "Deferred AniList upgrade failed: " + error::class.java.simpleName)
                    }
                }
            }

            ProvideLegacyAppLocale {
            val navController = rememberNavController()
            val currentRoute by navController.currentBackStackEntryAsState()
            CompositionLocalProvider(
                com.reianix.reianix_local.ui.theme.LocalReiAnixHybridSizing provides (!television && interfaceScale == "hybrid"),
                com.reianix.reianix_local.ui.theme.LocalReiAnixStandardSizing provides (!television && interfaceScale == "reianix"),
                com.reianix.reianix_local.ui.theme.LocalReiAnixSystemSizing provides
                    (television || com.reianix.reianix_local.ui.navigation.reiAnixUsesSystemSizing(
                        interfaceScale, currentRoute?.destination?.route ?: startDestination,
                    )),
            ) {
            ReiAnixComposeRoot(
                themeMode = themeMode,
                palette = appearancePalette,
            ) {
                    DisposableEffect(navController) {
                        composeNavController = navController
                        onDispose {
                            if (composeNavController === navController) {
                                composeNavController = null
                            }
                        }
                    }

                    LaunchedEffect(currentRoute?.destination?.route) {
                        val route = currentRoute?.destination?.route
                        if (route != ReiAnixRoutes.HOME && route != ReiAnixRoutes.RECOVERY) {
                            lastHomeBackAtElapsedRealtimeMs = 0L
                        }
                    }

                    // Modo teste do Rei: abre a conversa existente
                    // quando ha pedido na fila (ver ReiTesteUi).
                    ReiTesteNavigator(navController, television)
                    val onboardingAllowed =
                        (currentRoute?.destination?.route ?: startDestination) in setOf(
                            ReiAnixRoutes.HOME,
                            ReiAnixRoutes.LIBRARY,
                        )

                    Box(modifier = Modifier.fillMaxSize()) {
                    CompositionLocalProvider(
                        LocalReiAnixPosterSize provides appearancePosterSize,
                        LocalReiAnixRemoteArtworkAllowed provides remoteArtworkAllowed,
                    ) {
                    ReiAnixNavigationHost(
                        navController = navController,
                        homeViewModel = libraryViewModel,
                        myList = {
                            com.reianix.reianix_local.ui.mylist.ReiAnixMyListRoute(
                                navController = navController,
                                viewModel = libraryViewModel,
                                cardSize = appearanceCardSize,
                            )
                        },
                        organize = {
                            ReiAnixOrganizeRoute(
                                navController = navController,
                                viewModel = libraryViewModel,
                                onBack = {
                                    if (!navController.popBackStack()) {
                                        handleBack()
                                    }
                                },
                                onOpenStorageAccess = {
                                    // Manage folders through SAF rather than requesting all-files access.
                                    navController.navigate(ReiAnixRoutes.STORAGE)
                                },
                                onAddFolder = libraryViewModel::selectSafTree,
                                onRemoveFolder = libraryViewModel::removeSafTree,
                                onOpenSettings = {
                                    navController.navigate(
                                        ReiAnixRoutes.SETTINGS,
                                        navOptions {
                                            launchSingleTop = true
                                        },
                                    )
                                },
                            )
                        },
                        navigationStyle = navigationStyle,
                        appearanceCardSize = appearanceCardSize,
                        appearanceShowThumbnails = appearanceShowThumbnails,
                        libraryPageSize = libraryPageSize,
                        librarySortDefault = librarySortDefault,
                        continueWatchingEnabled = continueWatchingEnabled,
                        continueWatchingLimit = continueWatchingLimit,
                        settings = {
                            if (television) com.reianix.reianix_local.ui.tv.ReiAnixTvSettings(navController, settingsViewModel, activity)
                            else ReiAnixSettingsRoute(
                                viewModel = settingsViewModel,
                                onBack = {
                                    if (!navController.popBackStack()) {
                                        handleBack()
                                    }
                                },
                                onOpenCategory = { label ->
                                    // Every known Settings category is now owned by
                                    // ReiAnixSettingsRoute. Keep this callback only as a
                                    // defensive boundary for an unexpected future label;
                                    // never leave the Compose Settings surface for a
                                    // legacy/Flet category view.
                                    android.util.Log.w(
                                        TAG,
                                        "Ignoring unsupported Compose Settings category=" + label,
                                    )
                                },
                                onOpenStorage = {
                                    navController.navigate(
                                        ReiAnixRoutes.STORAGE,
                                        navOptions {
                                            launchSingleTop = true
                                        },
                                    )
                                },
                                scanInProgress = libraryState.scanInProgress,
                                scanState = libraryState.scanState,
                                lastScanStatus = libraryState.lastScanStatus,
                                libraryFoldersContent = { onFoldersBack ->
                                    com.reianix.reianix_local.ui.storage.ReiAnixLibraryFoldersRoute(
                                        libraryViewModel,
                                        onBack = onFoldersBack,
                                    )
                                },
                            )
                        },
                        settingsGeneral = {
                            ReiAnixSettingsRoute(
                                viewModel = settingsViewModel,
                                initialDestination = if (television) null else "Geral",
                                onBack = {
                                    if (!navController.popBackStack()) {
                                        handleBack()
                                    }
                                },
                                onOpenCategory = { label ->
                                    // Every known Settings category is now owned by
                                    // ReiAnixSettingsRoute. Keep this callback only as a
                                    // defensive boundary for an unexpected future label;
                                    // never leave the Compose Settings surface for a
                                    // legacy/Flet category view.
                                    android.util.Log.w(
                                        TAG,
                                        "Ignoring unsupported Compose Settings category=" + label,
                                    )
                                },
                                onOpenStorage = {
                                    navController.navigate(
                                        ReiAnixRoutes.STORAGE,
                                        navOptions {
                                            launchSingleTop = true
                                        },
                                    )
                                },
                                scanInProgress = libraryState.scanInProgress,
                                scanState = libraryState.scanState,
                                lastScanStatus = libraryState.lastScanStatus,
                                libraryFoldersContent = { onFoldersBack ->
                                    com.reianix.reianix_local.ui.storage.ReiAnixLibraryFoldersRoute(
                                        libraryViewModel,
                                        onBack = onFoldersBack,
                                    )
                                },
                            )
                        },
                        recovery = {
                            ReiAnixRecoveryRoute(
                                viewModel = settingsViewModel,
                                failureReason = bootstrapState.error,
                            )
                        },
                        storage = {
                            if (television) com.reianix.reianix_local.ui.tv.ReiAnixTvFolders(navController, libraryViewModel, activity)
                            else ReiAnixStorageRoute(
                                viewModel = libraryViewModel,
                                title = androidx.compose.ui.res.stringResource(com.reianix.reianix_local.R.string.storage_library_folder),
                                onBack = {
                                    if (!navController.popBackStack()) {
                                        handleBack()
                                    }
                                },
                                onRemoveSaf = libraryViewModel::removeSafTree,
                                onOpenBroadSettings = libraryViewModel::selectSafTree,
                                onCheckAccess = {
                                    activity.requestNativeStorageAction("check_storage_access")
                                },
                            )
                        },
                        startDestination = startDestination,
                        showBottomNavigation = true,
                        television = television,
                        onOpenCollector = {
                            navController.navigateToCollector()
                        },
                    )
                    if (onboardingAllowed && welcomeRequired == true) {
                        if (television) com.reianix.reianix_local.ui.tv.ReiAnixTvWelcome(
                            selectedFolder = welcomeFolderPaths.selectedFolder,
                            onSelect = { activity.requestNativeStorageAction("select_tree") },
                            onMedia = { activity.requestNativeStorageAction("request_media_access") },
                            onContinue = activity::completeReiAnixWelcome,
                        ) else ReiAnixLibraryFolderOnboarding(
                            state = nativeOnboarding.phase,
                            error = nativeOnboarding.error,
                            selectedFolderPath = welcomeFolderPaths.selectedFolder,
                            onStart = activity::completeReiAnixWelcome,
                            onSelectFolder = {
                                activity.requestNativeStorageAction("select_tree")
                            },
                        )
                    }
                    ReiAnixInitialReveal(ready = welcomeRequired != null, enabled = onboardingAllowed)
                    }
                }
                }
            }
            }
            }
        } else {
            navigateToRequestedDestination(
                route = startDestination,
                resetBackStack = resetBackStack,
            )
        }

        view.visibility = View.VISIBLE
    }

    @Composable
    private fun ProvideLegacyAppLocale(content: @Composable () -> Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            content()
            return
        }
        val systemConfiguration = LocalConfiguration.current
        val resources = activity.resources
        val configuration = remember(resources, systemConfiguration) {
            Configuration(resources.configuration)
        }
        val direction = if (configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
            LayoutDirection.Rtl
        } else {
            LayoutDirection.Ltr
        }
        CompositionLocalProvider(
            LocalConfiguration provides configuration,
            LocalResources provides resources,
            LocalLayoutDirection provides direction,
            content = content,
        )
    }

    fun hide() {
        composeView?.visibility = View.GONE
    }

    /**
     * Handles Back for the visible native Compose navigation graph.
     *
     * Navigation Compose owns all transitions while this shell is visible:
     * nested routes pop one entry, secondary roots return to an appropriate
     * in-app destination, and Home/Recovery use a single native exit policy.
     * The Flet bridge is not consulted to decide a Compose destination.
     */
    fun handleBack(): Boolean {
        val controller = composeNavController ?: return false
        val now = SystemClock.elapsedRealtime()
        val previousBack = lastBackAtElapsedRealtimeMs
        if (previousBack > 0L && now - previousBack < BACK_DEBOUNCE_WINDOW_MS) {
            android.util.Log.i(
                TAG,
                "NATIVE_BACK_DUPLICATE_SUPPRESSED deltaMs=" + (now - previousBack),
            )
            return true
        }
        lastBackAtElapsedRealtimeMs = now
        val route = controller.currentBackStackEntry?.destination?.route

        if (route != ReiAnixRoutes.HOME && route != ReiAnixRoutes.RECOVERY) {
            lastHomeBackAtElapsedRealtimeMs = 0L
        }

        if (controller.previousBackStackEntry != null) {
            return controller.popBackStack()
        }

        return when (route) {
            ReiAnixRoutes.HOME,
            ReiAnixRoutes.RECOVERY -> handleRootBack()

            ReiAnixRoutes.LIBRARY,
            ReiAnixRoutes.SEARCH,
            ReiAnixRoutes.SETTINGS,
            ReiAnixRoutes.MY_LIST,
            ReiAnixRoutes.ORGANIZE,
            ReiAnixRoutes.COLLECTOR -> {
                controller.navigateToTopLevel(ReiAnixRoutes.HOME)
                true
            }

            ReiAnixRoutes.STORAGE -> {
                controller.navigateToTopLevel(ReiAnixRoutes.SETTINGS)
                true
            }

            ReiAnixRoutes.DETAILS,
            ReiAnixRoutes.ANILIST_DETAILS,
            ReiAnixRoutes.PLAYER -> {
                android.util.Log.w(
                    TAG,
                    "Native Back had no origin for secondary route=" + route + "; returning Home",
                )
                controller.navigateToTopLevel(ReiAnixRoutes.HOME)
                true
            }

            else -> {
                android.util.Log.w(
                    TAG,
                    "Native Back received unknown route=" + (route ?: "null") + "; returning Home",
                )
                controller.navigateToTopLevel(ReiAnixRoutes.HOME)
                true
            }
        }
    }

    private fun handleRootBack(): Boolean {
        val now = SystemClock.elapsedRealtime()
        val previous = lastHomeBackAtElapsedRealtimeMs
        if (previous > 0L && now - previous <= HOME_DOUBLE_BACK_WINDOW_MS) {
            lastHomeBackAtElapsedRealtimeMs = 0L
            android.util.Log.i(TAG, "NATIVE_ROOT_BACK_EXIT")
            activity.finish()
        } else {
            lastHomeBackAtElapsedRealtimeMs = now
            Toast.makeText(
                activity,
                "Pressione voltar novamente para sair",
                Toast.LENGTH_SHORT,
            ).show()
        }
        return true
    }

    fun dispose() {
        composeView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.disposeComposition()
        }
        composeNavController = null
        composeView = null
    }

    private fun navigateToRequestedDestination(
        route: String,
        resetBackStack: Boolean,
    ) {
        val controller = composeNavController ?: return
        val destination = route.trim()

        // Validate before touching the existing stack. An unsupported request
        // must not remove the active screen and then fail during navigate().
        if (!ReiAnixRoutes.isSupportedShellDestination(destination)) {
            android.util.Log.w(
                TAG,
                "Ignoring unsupported Compose shell destination=" + route +
                    "; current back stack was preserved",
            )
            return
        }

        if (resetBackStack) {
            val startDestinationId = controller.graph.findStartDestination().id
            controller.popBackStack(startDestinationId, true)
            controller.navigate(
                destination,
                navOptions {
                    launchSingleTop = true
                },
            )
            return
        }

        when (destination) {
            ReiAnixRoutes.HOME,
            ReiAnixRoutes.LIBRARY,
            ReiAnixRoutes.SEARCH,
            -> controller.navigateToTopLevel(destination)

            ReiAnixRoutes.MY_LIST -> controller.navigateToMyList()

            ReiAnixRoutes.ORGANIZE,
            ReiAnixRoutes.COLLECTIONS,
            ReiAnixRoutes.SETTINGS,
            ReiAnixRoutes.STORAGE,
            -> controller.navigate(
                destination,
                navOptions {
                    launchSingleTop = true
                },
            )

            else -> {
                android.util.Log.w(
                    TAG,
                    "Ignoring unsupported Compose shell destination=" + route,
                )
            }
        }
    }

    private fun ensureAttached(): ComposeView {
        composeView?.let { existing ->
            if (existing.parent != null) return existing
        }

        val view = ComposeView(activity).apply {
            // ComponentActivity initializes LifecycleOwner, ViewModelStoreOwner and
            // SavedStateRegistryOwner on its content hierarchy through setContentView().
            // Installing this as the Activity content root keeps Compose and Navigation
            // attached to those owners on the very first launch (and after recreation).
            setId(R.id.reianix_compose_app_shell)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            elevation = 100f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            visibility = View.GONE
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
            )
        }
        activity.attachInitialComposeShell(view)
        composeView = view
        return view
    }

    private companion object {
        const val CONTENT_TAG = "reianix_compose_app_shell_content"
        const val TAG = "[REIANIX][COMPOSE_SHELL]"
        const val BACK_DEBOUNCE_WINDOW_MS = 300L
        const val HOME_DOUBLE_BACK_WINDOW_MS = 2_000L
    }
}

/** Keep an unresolved first-run decision covered, but never delay a known
 * route or add an animated full-screen alpha layer during initial rendering. */
@Composable
private fun ReiAnixInitialReveal(ready: Boolean, enabled: Boolean) {
    if (enabled && !ready) Surface(
        modifier = Modifier.fillMaxSize(),
        color = androidx.compose.material3.MaterialTheme.colorScheme.background,
    ) {}
}
