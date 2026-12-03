package com.reianix.reianix_local.viewmodel

import android.content.Context
import com.reianix.reianix_local.ReiAnixAppDependencies
import androidx.annotation.Keep
import androidx.lifecycle.viewModelScope
import com.reianix.reianix_local.data.settings.ReiAnixPalette
import com.reianix.reianix_local.data.settings.ReiAnixSettingsRepository
import com.reianix.reianix_local.data.settings.ReiAnixSettingsContract
import com.reianix.reianix_local.ui.model.ReiAnixSettingsUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Keep
class ReiAnixSettingsViewModel(
    context: Context,
    dependencies: ReiAnixAppDependencies? = null,
) : ReiAnixViewModel<ReiAnixSettingsUiState>() {

    private val repository = ReiAnixSettingsRepository(
        context,
        sharedSqliteSettingsRepository = dependencies?.sqliteSettingsRepository,
        sharedArtworkService = dependencies?.artworkService,
        sharedAccountRepository = dependencies?.sqliteAccountRepository,
    )
    override val uiState: StateFlow<ReiAnixSettingsUiState> = repository.state

    /**
     * Narrow projections used by the persistent Compose shell. The Settings
     * screen still consumes the full canonical state, while unrelated setting
     * mutations do not force Home/Library/theme composition to rebuild.
     */
    val themeMode: StateFlow<String> = uiState
        .map { it.settings["appearance.theme"] ?: "dark" }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), "dark")

    val appearancePalette: StateFlow<ReiAnixPalette> = uiState
        .map { ReiAnixPalette.fromKey(it.settings[ReiAnixSettingsContract.APPEARANCE_PALETTE_KEY]) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L),
            ReiAnixPalette.fromKey(uiState.value.settings[ReiAnixSettingsContract.APPEARANCE_PALETTE_KEY]))

    val interfaceScale: StateFlow<String> = uiState
        .map { ReiAnixSettingsContract.interfaceScale(it.settings[ReiAnixSettingsContract.INTERFACE_SCALE_KEY]) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L),
            ReiAnixSettingsContract.interfaceScale(uiState.value.settings[ReiAnixSettingsContract.INTERFACE_SCALE_KEY]))

    val navigationStyle: StateFlow<String> = uiState
        .map { ReiAnixSettingsContract.navigationStyle(it.settings[ReiAnixSettingsContract.NAVIGATION_STYLE_KEY]) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L),
            ReiAnixSettingsContract.navigationStyle(uiState.value.settings[ReiAnixSettingsContract.NAVIGATION_STYLE_KEY]))

    val appearanceCardSize: StateFlow<String> = uiState
        .map { it.settings["appearance.card_size"] ?: "medium" }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), "medium")

    val appearancePosterSize: StateFlow<Int> = uiState
        .map { state ->
            state.settings["appearance.poster_size"]?.toIntOrNull()?.coerceIn(0, 16) ?: 3
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 3)

    val artworkDownloadsAllowed: StateFlow<Boolean> = uiState
        .map { state -> state.settings["artwork.enabled"] != "false" }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)

    val appearanceShowThumbnails: StateFlow<Boolean> = uiState
        .map { state ->
            (state.settings["appearance.show_thumbnails"]
                ?: ReiAnixSettingsContract.defaultFor("appearance.show_thumbnails")) == "true"
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)

    /** Persisted library preferences projected from the canonical settings StateFlow. */
    val libraryPageSize: StateFlow<Int> = uiState
        .map { state ->
            state.settings["library.page_size"]?.toIntOrNull()
                ?.takeIf { it in setOf(0, 24, 36, 48, 72) }
                ?: 0
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    val librarySortDefault: StateFlow<String> = uiState
        .map { state ->
            state.settings["library.sort_default"]
                ?.takeIf { it in setOf("added_desc", "title_asc", "title_desc", "recently_watched") }
                ?: "added_desc"
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), "added_desc")

    val continueWatchingEnabled: StateFlow<Boolean> = uiState
        .map { state -> state.settings["library.continue_watching"] != "false" }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)

    val continueWatchingLimit: StateFlow<Int> = uiState
        .map { state ->
            state.settings["library.continue_watching_limit"]?.toIntOrNull()
                ?.takeIf { it in setOf(5, 10, 15, 20) }
                ?: 10
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 10)

    fun refresh() {
        viewModelScope.launch { repository.refresh() }
    }

    fun setSetting(key: String, value: String, requestId: String? = null) {
        repository.setSetting(key, value, requestId)
    }

    fun requestAction(action: String) {
        repository.requestAction(action)
    }

    fun requestAccountAction(action: String, requestId: String? = null) {
        repository.requestAccountAction(action, requestId)
    }

    override fun onCleared() {
        repository.close()
        super.onCleared()
    }
}