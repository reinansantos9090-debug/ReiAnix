package com.reianix.reianix_local.ui.settings

import com.reianix.reianix_local.ui.diagnostics.ReiAnixRenderPerformance
import com.reianix.reianix_local.ui.diagnostics.ReiAnixRenderPerformanceSetting

import com.reianix.reianix_local.ui.shell.LocalFloatingNavClearance
import com.reianix.reianix_local.ui.privacy.TraceMoeConsentDialog
import com.reianix.reianix_local.ui.privacy.ReiOnlineConsentDialog

import com.reianix.reianix_local.ui.motion.reiAnixScreenFade
import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.R
import androidx.compose.ui.res.stringResource
import com.reianix.reianix_local.ui.ReiAnixLoadingState
import com.reianix.reianix_local.ui.ReiAnixIconActionButton
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.ReiAnixTextField
import com.reianix.reianix_local.ui.ReiAnixRecoverableErrorState
import com.reianix.reianix_local.ui.model.ReiAnixSettingsOperationState
import com.reianix.reianix_local.ui.model.ReiAnixSettingsUiState
import com.reianix.reianix_local.viewmodel.ReiAnixSettingsViewModel
import com.reianix.reianix_local.data.settings.ReiAnixPalette
import com.reianix.reianix_local.data.settings.ReiAnixSettingsContract
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.ui.theme.LocalReiAnixPalette
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
import com.reianix.reianix_local.ui.theme.reiAnixScreenWidth

data class ReiAnixSettingsCategoryUiModel(
    val label: String,
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    companion object {
        fun defaultCategories(): List<ReiAnixSettingsCategoryUiModel> = listOf(
            ReiAnixSettingsCategoryUiModel("Geral", "Preferências gerais do aplicativo", Icons.Filled.Settings),
            ReiAnixSettingsCategoryUiModel("Aparência", "Tema, cores e densidade visual", Icons.Filled.Palette),
            ReiAnixSettingsCategoryUiModel("Biblioteca", "Organização, ordenação e progresso", Icons.Filled.LibraryBooks),
            ReiAnixSettingsCategoryUiModel("Player", "Reprodução, vídeo e controles", Icons.Filled.PlayArrow),
            ReiAnixSettingsCategoryUiModel("Gestos", "Toque, swipe, seek e zoom", Icons.Filled.TouchApp),
            ReiAnixSettingsCategoryUiModel("Áudio e Legendas", "Idiomas, faixas e legendas", Icons.Filled.Headphones),
            ReiAnixSettingsCategoryUiModel("Metadata", "AniList e correspondência", Icons.Filled.ManageSearch),
            ReiAnixSettingsCategoryUiModel("Artwork", "Capas, thumbnails e cache", Icons.Filled.Image),
            ReiAnixSettingsCategoryUiModel("Armazenamento", "SAF, MediaStore, permissões e volumes", Icons.Filled.Storage),
            ReiAnixSettingsCategoryUiModel("Dados e Cache", "Configurações e dados temporários", Icons.Filled.Cached),
            ReiAnixSettingsCategoryUiModel("Backup e Restauração", "Backup, restore e integridade", Icons.Filled.Backup),
            ReiAnixSettingsCategoryUiModel("Privacidade", "Dados locais e conectividade", Icons.Filled.PrivacyTip),
            ReiAnixSettingsCategoryUiModel("Varredura", "Estado e histórico do scanner", Icons.Filled.Refresh),
            ReiAnixSettingsCategoryUiModel("Sobre", "Versão e informações do ReiAnix", Icons.Filled.Info),
        )
    }
}


private data class SettingChoice(
    val value: String,
    val label: String,
)

private val themeChoices = listOf(
    SettingChoice("system", "Sistema"),
    SettingChoice("light", "Claro"),
    SettingChoice("dark", "Escuro"),
)

private val cardSizeChoices = listOf(
    SettingChoice("small", "Pequeno"),
    SettingChoice("medium", "Médio"),
    SettingChoice("large", "Grande"),
)

private val defaultSpeedChoices = listOf(
    SettingChoice("0.5", "0,50x"),
    SettingChoice("0.75", "0,75x"),
    SettingChoice("1.0", "1,00x"),
    SettingChoice("1.25", "1,25x"),
    SettingChoice("1.5", "1,50x"),
    SettingChoice("1.75", "1,75x"),
    SettingChoice("2.0", "2,00x"),
)

private val aspectRatioChoices = listOf(
    SettingChoice("fit", "Ajustar"),
    SettingChoice("stretch", "Esticar"),
    SettingChoice("fill", "Zoom"),
)

private val immersiveChoices = listOf(
    SettingChoice("always", "Sempre"),
    SettingChoice("landscape", "Somente em paisagem"),
    SettingChoice("never", "Nunca"),
)

private val rotationChoices = listOf(
    SettingChoice("auto", "Automática"),
    SettingChoice("portrait", "Retrato"),
    SettingChoice("landscape", "Paisagem"),
)

private val autoHideChoices = listOf(
    SettingChoice("5", "5s"),
    SettingChoice("10", "10s"),
    SettingChoice("15", "15s"),
    SettingChoice("30", "30s"),
    SettingChoice("0", "Nunca"),
)

private val doubleTapSeekChoices = listOf(
    SettingChoice("5", "5s"),
    SettingChoice("10", "10s"),
    SettingChoice("15", "15s"),
    SettingChoice("30", "30s"),
)

private val longPressSpeedChoices = listOf(
    SettingChoice("1.5", "1,50x"),
    SettingChoice("1.75", "1,75x"),
    SettingChoice("2.0", "2,00x"),
)

private val maxVideoResolutionChoices = listOf(
    SettingChoice("auto", "Automática"),
    SettingChoice("480p", "480p"),
    SettingChoice("720p", "720p"),
    SettingChoice("1080p", "1080p"),
    SettingChoice("1440p", "1440p"),
    SettingChoice("2160p", "2160p"),
)

private val maxVideoFrameRateChoices = listOf(
    SettingChoice("0", "Automático"),
    SettingChoice("24", "24 fps"),
    SettingChoice("30", "30 fps"),
    SettingChoice("60", "60 fps"),
)

private val maxAudioChannelsChoices = listOf(
    SettingChoice("0", "Automático"),
    SettingChoice("2", "2 canais"),
    SettingChoice("6", "5.1 / 6"),
    SettingChoice("8", "7.1 / 8"),
)

private val subtitleScaleChoices = listOf(
    SettingChoice("0.75", "75%"),
    SettingChoice("1.0", "100%"),
    SettingChoice("1.25", "125%"),
    SettingChoice("1.5", "150%"),
)

private val subtitlePaddingChoices = listOf(
    SettingChoice("4", "4%"),
    SettingChoice("8", "8% (padrão)"),
    SettingChoice("12", "12%"),
    SettingChoice("16", "16%"),
)

private val subtitleModeChoices = listOf(
    SettingChoice("auto", "Automático"),
    SettingChoice("always", "Sempre"),
    SettingChoice("never", "Nunca"),
)

@Composable
fun ReiAnixSettingsRoute(
    viewModel: ReiAnixSettingsViewModel,
    onBack: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenStorage: () -> Unit = {},
    scanInProgress: Boolean = false,
    scanState: String = "IDLE",
    lastScanStatus: String? = null,
    libraryFoldersContent: (@Composable (() -> Unit) -> Unit)? = null,
    initialDestination: String? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedDestination by rememberSaveable(initialDestination) {
        androidx.compose.runtime.mutableStateOf<String?>(initialDestination)
    }
    var selectedItemIndex by rememberSaveable { androidx.compose.runtime.mutableStateOf(0) }
    val rootListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val rootStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // Restore saved navigation from APKs that still had these intermediate pages.
    val destination = settingsPageForDestination(selectedDestination)
    fun goBack() {
        if (initialDestination != null && selectedDestination == initialDestination) {
            onBack()
            return
        }
        selectedDestination = when (selectedDestination) {
            "Backup protegido" -> "Dados e Backup"
            "Licenças", "Política de privacidade", "Termos de uso" -> "Sobre"
            else -> initialDestination
        }
        selectedItemIndex = 0
    }
    BackHandler(enabled = destination != null) { goBack() }
    val tvContext = androidx.compose.ui.platform.LocalContext.current
    val television = remember(tvContext) { com.reianix.reianix_local.player.DeviceInteractionProfile.detect(tvContext).isTelevision }
    val settingsModifier = if (television) Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 16.dp)
        else Modifier.fillMaxSize().reiAnixScreenFade(destination)
    Box(settingsModifier) {
    when {
        destination == "Pastas" -> {
            if (libraryFoldersContent != null) {
                libraryFoldersContent(::goBack)
            } else {
                // Fallback navigation must clear the internal destination, or returning
                // from Storage will immediately open it again.
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    selectedDestination = null
                    onOpenStorage()
                }
            }
        }
        destination == "Rede" -> androidx.compose.runtime.key(destination) {
            ReiAnixLibraryShareScreen(onBack = ::goBack)
        }
        destination == "Backup protegido" -> androidx.compose.runtime.key(destination) {
            ReiAnixProtectedBackupScreen(onBack = ::goBack)
        }
        destination == "Licenças" -> androidx.compose.runtime.key(destination) {
            ReiAnixOpenSourceLicensesScreen(onBack = ::goBack)
        }
        destination == "Política de privacidade" || destination == "Termos de uso" -> androidx.compose.runtime.key(destination) {
            ReiAnixLegalDocumentScreen(
                document = if (destination == "Política de privacidade") ReiAnixLegalDocument.PRIVACY else ReiAnixLegalDocument.TERMS,
                onBack = ::goBack,
            )
        }
        destination == "Contas e Avançado" -> androidx.compose.runtime.key(destination) {
            ReiAnixSettingsRoot {
                com.reianix.reianix_local.AniListAccountSettingsScreen(onBack = ::goBack)
            }
        }
        destination != null -> androidx.compose.runtime.key(destination, selectedItemIndex) {
            ReiAnixComposeSettingsCategoryScreen(
                category = destination,
                initialItemIndex = 0,
                onOpenSubmenu = { selectedDestination = it; selectedItemIndex = 0 },
                state = state,
                onBack = ::goBack,
                onUpdateSetting = viewModel::setSetting,
                onAction = viewModel::requestAction,
                onOpenStorage = onOpenStorage,
                libraryFoldersContent = libraryFoldersContent,
                scanInProgress = scanInProgress,
                scanState = scanState,
                lastScanStatus = lastScanStatus,
                onRetry = viewModel::refresh,
            )
        }
        else -> rootStateHolder.SaveableStateProvider("settings-root") {
            ReiAnixSettingsScreen(
                state = state,
                listState = rootListState,
                onBack = onBack,
                onOpenCategory = { label ->
                    keyboard?.hide()
                    val route = label.substringBefore('#')
                    val itemKey = label.substringAfter('#', "")
                    val submenu = settingsDestination(route)
                    if (submenu != null || SettingsRootCategories.any { it.label == route }) {
                        selectedDestination = route
                        selectedItemIndex = submenu?.entries?.indexOfFirst { it.key == itemKey }
                            ?.takeIf { it >= 0 }?.let { it + 2 + SettingsDestinations.count { child -> child.parent == route } } ?: 0
                    } else {
                        onOpenCategory(label)
                    }
                },
                onRetry = viewModel::refresh,
            )
        }
    }
    }
}

@Composable
fun ReiAnixSettingsScreen(
    state: ReiAnixSettingsUiState,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val accountContext = androidx.compose.ui.platform.LocalContext.current
    val account by com.reianix.reianix_local.ReiAnixAppDependencies.from(accountContext)
        .aniListAccountService.state.collectAsStateWithLifecycle()
    ReiAnixSettingsRoot {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = reiAnixScreenBackground(),
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            LazyColumn(
                modifier = Modifier
                    .reiAnixScreenWidth(LocalReiAnixResponsiveMetrics.current, settings = true)
                    .fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(
                    start = 0.dp,
                    end = 0.dp,
                    top = ReiAnixTokens.Spacing.sm,
                    bottom = ReiAnixTokens.Spacing.xl + LocalFloatingNavClearance.current,
                ),
                verticalArrangement = Arrangement.Center,
            ) {
                when (state.status) {
                    com.reianix.reianix_local.ui.model.ReiAnixSettingsLoadStatus.LOADING -> {
                        item(key = "settings:loading") {
                            ReiAnixLoadingState(
                                title = stringResource(R.string.settings_loading),
                                message = stringResource(R.string.settings_loading_desc),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    com.reianix.reianix_local.ui.model.ReiAnixSettingsLoadStatus.ERROR -> {
                        item(key = "settings:error") {
                            ReiAnixRecoverableErrorState(
                                title = stringResource(R.string.settings_load_error),
                                message = state.error
                                    ?: stringResource(R.string.settings_load_error_desc),
                                onRetry = onRetry,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    com.reianix.reianix_local.ui.model.ReiAnixSettingsLoadStatus.READY -> {
                        item(key = "settings:top-bar") {
                            Row(
                                Modifier.fillMaxWidth()
                                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                                    .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (account.connected) {
                                    com.reianix.reianix_local.ui.account.ReiAnixAccountAvatar(
                                        pictureUrl = account.avatarUrl,
                                        contentDescription = stringResource(R.string.a11y_account_photo, account.name),
                                        modifier = Modifier.size(50.dp),
                                    )
                                }
                                Text(
                                    text = if (account.connected) account.name else stringResource(R.string.settings_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                                )
                            }
                        }
                        items(SettingsRootCategories, key = { "settings-category:${it.label}" }) { category ->
                            SettingsFlatCategoryRow(category = category, onClick = { onOpenCategory(category.label) })
                        }


                        if (ReiAnixRenderPerformance.COMPARISON_ENABLED) {
                            item(key = "settings:render-performance") {
                                ReiAnixRenderPerformanceSetting()
                            }
                        }
                        item(key = "settings:footer") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        top = ReiAnixTokens.Spacing.lg,
                                        bottom = ReiAnixTokens.Spacing.md,
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "ReiAnix  •  ${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun SettingsFlatCategoryRow(
    category: ReiAnixSettingsCategoryUiModel,
    onClick: () -> Unit,
    showDescription: Boolean = false,
) {
    val localizedLabel = localizedSettingsCategory(category.label)
    val localizedDescription = localizedSettingsDescription(category.description)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp)
            .settingsClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = if (showDescription) 12.dp else 0.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$localizedLabel. $localizedDescription"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(localizedLabel, style = MaterialTheme.typography.bodyMedium)
            if (showDescription) Text(localizedDescription, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun ReiAnixComposeSettingsCategoryScreen(
    category: String,
    initialItemIndex: Int = 0,
    onOpenSubmenu: (String) -> Unit,
    state: ReiAnixSettingsUiState,
    onBack: () -> Unit,
    onUpdateSetting: (String, String) -> Unit,
    onAction: (String) -> Unit,
    onOpenStorage: () -> Unit,
    libraryFoldersContent: (@Composable (() -> Unit) -> Unit)?,
    scanInProgress: Boolean = false,
    scanState: String = "IDLE",
    lastScanStatus: String? = null,
    onRetry: () -> Unit,
) {
    fun actionBusy(action: String): Boolean =
        state.operations.values.any {
            it.action == action &&
                it.state in setOf(
                    ReiAnixSettingsOperationState.QUEUED,
                    ReiAnixSettingsOperationState.RUNNING,
                )
        }

    val latestOperationError = state.operations.values.lastOrNull()
        ?.takeIf { it.state == ReiAnixSettingsOperationState.ERROR }

    var pendingConfirmationAction by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf<String?>(null)
    }
    fun requestDestructiveAction(action: String) {
        if (actionBusy(action)) return
        if (state.settings["app.confirm_destructive"] == "true") {
            pendingConfirmationAction = action
        } else {
            onAction(action)
        }
    }

    ReiAnixSettingsRoot {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = reiAnixScreenBackground(),
            contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        pendingConfirmationAction?.let { action ->
            val (title, message, confirmLabel) = when (action) {
                "clear_anilist_cache" -> Triple(
                    stringResource(R.string.choice_clear_cache_question),
                    stringResource(R.string.choice_clear_cache_message),
                    stringResource(R.string.ui_clear),
                )
                "reset_all_settings" -> Triple(
                    stringResource(R.string.choice_reset_all_question),
                    stringResource(R.string.choice_reset_all_message),
                    stringResource(R.string.pref_reset),
                )
                "reset_player" -> Triple(
                    stringResource(R.string.choice_reset_player_question),
                    stringResource(R.string.choice_reset_player_message),
                    stringResource(R.string.pref_reset),
                )
                "backup_restore" -> Triple(
                    stringResource(R.string.choice_restore_question),
                    stringResource(R.string.choice_restore_message),
                    stringResource(R.string.choice_continue),
                )
                "settings_import" -> Triple(
                    stringResource(R.string.choice_import_question),
                    stringResource(R.string.choice_import_message),
                    stringResource(R.string.choice_import),
                )
                "backup_reconcile" -> Triple(
                    stringResource(R.string.choice_reconcile_question),
                    stringResource(R.string.choice_reconcile_message),
                    stringResource(R.string.choice_reconcile),
                )
                else -> Triple(
                    stringResource(R.string.choice_confirm_action),
                    stringResource(R.string.choice_confirm_message),
                    stringResource(R.string.choice_confirm),
                )
            }
            AlertDialog(
                onDismissRequest = { pendingConfirmationAction = null },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                title = { Text(title) },
                text = { Text(message) },
                confirmButton = {
                    SettingsDialogButton(
                        text = confirmLabel,
                        onClick = {
                            pendingConfirmationAction = null
                            onAction(action)
                        },
                        enabled = !actionBusy(action),
                    )
                },
                dismissButton = {
                    SettingsDialogButton(
                        text = stringResource(R.string.locale_cancel),
                        onClick = { pendingConfirmationAction = null },
                    )
                },
            )
        }

        LazyColumn(
            state = rememberSaveable(category, initialItemIndex, saver = LazyListState.Saver) { LazyListState(initialItemIndex) },
            modifier = Modifier
                .reiAnixScreenWidth(LocalReiAnixResponsiveMetrics.current, settings = true)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                horizontal = 0.dp,
                vertical = 8.dp,
            ),
            verticalArrangement = Arrangement.Top,
        ) {
            item(key = "header:" + category) {
                SettingsHeader(
                    title = localizedSettingsCategory(settingsDestination(category)?.title ?: category),
                    subtitle = settingsDestination(category)?.parent?.takeIf { it.isNotBlank() } ?: settingsCategoryDescription(category),
                    onBack = onBack,
                )
            }
            if (category == "Geral") {
                item(key = "section:app-language") {
                    SettingsSectionLabel(stringResource(R.string.locale_section))
                }
                item(key = "settings:language") { ReiAnixAppLanguageRow() }
            }
            item(key = "operation-error") {
                latestOperationError?.let { operation ->
                    ReiAnixSettingsSurface(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(ReiAnixTokens.Spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
                        ) {
                            Text(
                                text = operation.error ?: "A operação de configurações não pôde ser concluída.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            operation.message?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            if (state.status == com.reianix.reianix_local.ui.model.ReiAnixSettingsLoadStatus.LOADING) {
                item(key = "category-loading") {
                    ReiAnixLoadingState(
                        title = stringResource(R.string.settings_loading),
                        message = stringResource(R.string.settings_loading_desc),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else if (state.status == com.reianix.reianix_local.ui.model.ReiAnixSettingsLoadStatus.ERROR) {
                item(key = "category-error") {
                    ReiAnixRecoverableErrorState(
                        title = stringResource(R.string.settings_load_error),
                        message = state.error ?: stringResource(R.string.settings_load_error_desc),
                        onRetry = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                settingsPageSections(category).forEach { section ->
                    if (section != "Sobre") {
                        item(key = "section:$section") { SettingsSectionLabel(localizedSettingsCategory(settingsSectionTitle(section))) }
                    }
                    when (section) {
                "Biblioteca" -> {
                    item(key = "setting:library.sort_default") {
                        ChoiceSettingRow(
                            keyName = "library.sort_default",
                            title = stringResource(R.string.pref_sort),
                            description = stringResource(R.string.pref_sort_desc),
                            selectedValue = state.settings["library.sort_default"],
                            choices = listOf(
                                SettingChoice("added_desc", "Mais recentes"),
                                SettingChoice("title_asc", "Nome A–Z"),
                                SettingChoice("title_desc", "Nome Z–A"),
                                SettingChoice("recently_watched", "Assistidos recentemente"),
                            ),
                            onSelected = { onUpdateSetting("library.sort_default", it) },
                        )
                    }
                    item(key = "setting:library.page_size") {
                        ChoiceSettingRow(
                            keyName = "library.page_size",
                            title = stringResource(R.string.pref_batch),
                            description = stringResource(R.string.pref_batch_desc),
                            selectedValue = state.settings["library.page_size"],
                            choices = listOf(
                                SettingChoice("0", "Tudo"),
                                SettingChoice("24", "24"),
                                SettingChoice("36", "36"),
                                SettingChoice("48", "48"),
                                SettingChoice("72", "72"),
                            ),
                            onSelected = { onUpdateSetting("library.page_size", it) },
                        )
                    }
                }

                "Geral" -> {
                    item(key = "setting:app.immersive") {
                        BooleanSettingRow(
                            keyName = "app.immersive",
                            title = stringResource(R.string.pref_immersive),
                            description = stringResource(R.string.pref_immersive_desc),
                            checked = com.reianix.reianix_local.data.settings.ReiAnixSettingsContract.appImmersiveEnabled(state.settings["app.immersive"]),
                            onCheckedChange = { onUpdateSetting("app.immersive", it.toString()) },
                        )
                    }
                    item(key = "setting:app.confirm_destructive") {
                        BooleanSettingRow(
                            keyName = "app.confirm_destructive",
                            title = stringResource(R.string.pref_confirm),
                            description = stringResource(R.string.pref_confirm_desc),
                            checked = state.settings["app.confirm_destructive"] == "true",
                            onCheckedChange = { onUpdateSetting("app.confirm_destructive", it.toString()) },
                        )
                    }
                }

                "Player" -> {
                    item(key = "setting:player.reset") {
                        ReiAnixSettingsSurface(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(ReiAnixTokens.Spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                            ) {
                                Text(
                                    text = stringResource(R.string.pref_reset_player),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.pref_reset_player_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                SettingsActionRow(
                                    text = stringResource(R.string.pref_reset),
                                    iconKey = "Restaurar",
                                    onClick = { requestDestructiveAction("reset_player") },
                                    enabled = !actionBusy("reset_player"),
                                    modifier = Modifier.align(Alignment.End),
                                )
                            }
                        }
                    }
                }

                "Metadados e Capas" -> {
                    item(key = "setting:metadata.anilist_enabled") {
                        BooleanSettingRow(
                            keyName = "metadata.anilist_enabled",
                            title = stringResource(R.string.pref_use_anilist),
                            description = stringResource(R.string.pref_use_anilist_desc),
                            checked = state.settings["metadata.anilist_enabled"] == "true",
                            onCheckedChange = { onUpdateSetting("metadata.anilist_enabled", it.toString()) },
                        )
                    }
                    item(key = "setting:metadata.auto_match") {
                        BooleanSettingRow(
                            keyName = "metadata.auto_match",
                            title = stringResource(R.string.pref_auto_match),
                            description = stringResource(R.string.pref_auto_match_desc),
                            checked = state.settings["metadata.auto_match"] == "true",
                            onCheckedChange = { onUpdateSetting("metadata.auto_match", it.toString()) },
                        )
                    }
                    item(key = "privacy:trace_moe") {
                        TraceMoeConsentSetting()
                    }
                    item(key = "privacy:rei_online") {
                        ReiOnlineSetting()
                    }
                    item(key = "setting:artwork.enabled") {
                        BooleanSettingRow(
                            keyName = "artwork.enabled",
                            title = stringResource(R.string.pref_cover_download),
                            description = stringResource(R.string.pref_cover_download_desc),
                            checked = state.settings["artwork.enabled"] == "true",
                            onCheckedChange = { onUpdateSetting("artwork.enabled", it.toString()) },
                        )
                    }
                    item(key = "setting:releases.notifications") {
                        ReiAnixReleaseAlertsSetting()
                    }
                    item(key = "setting:artwork.cache_limit_mb") {
                        ChoiceSettingRow(
                            keyName = "artwork.cache_limit_mb",
                            title = stringResource(R.string.pref_cache_limit),
                            description = stringResource(R.string.pref_cache_limit_desc),
                            selectedValue = state.settings["artwork.cache_limit_mb"],
                            choices = listOf(
                                SettingChoice("64", "64 MB"),
                                SettingChoice("128", "128 MB"),
                                SettingChoice("256", "256 MB"),
                                SettingChoice("512", "512 MB"),
                            ),
                            onSelected = { onUpdateSetting("artwork.cache_limit_mb", it) },
                        )
                    }
                }

                "Dados e Backup" -> {
                    item(key = "data-cache:artwork-cache") {
                        ReiAnixSettingsSurface(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(ReiAnixTokens.Spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                            ) {
                                Text(
                                    text = stringResource(R.string.pref_cache),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.pref_cache_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                SettingsActionRow(
                                    text = stringResource(R.string.pref_cache_clear),
                                    iconKey = "Limpar cache de capas",
                                    onClick = { requestDestructiveAction("clear_anilist_cache") },
                                    enabled = !actionBusy("clear_anilist_cache"),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                "Sobre" -> {
                    item(key = "about:terms") {
                        ReiAnixSettingsRow(
                            icon = settingsIcon("about:terms"),
                            title = stringResource(R.string.pref_terms),
                            description = stringResource(R.string.pref_terms_desc),
                            onClick = { onOpenSubmenu("Termos de uso") },
                        )
                    }
                    item(key = "about:privacy") {
                        ReiAnixSettingsRow(
                            icon = settingsIcon("about:privacy"),
                            title = stringResource(R.string.pref_privacy),
                            description = stringResource(R.string.pref_privacy_desc),
                            onClick = { onOpenSubmenu("Política de privacidade") },
                        )
                    }
                    item(key = "about:licenses") {
                        ReiAnixSettingsRow(
                            icon = Icons.Filled.Info,
                            title = stringResource(R.string.pref_licenses),
                            description = stringResource(R.string.pref_licenses_desc),
                            onClick = { onOpenSubmenu("Licenças") },
                        )
                    }
                    item(key = "section:$section") {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = ReiAnixTokens.Spacing.lg),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        SettingsSectionLabel(localizedSettingsCategory(settingsSectionTitle(section)))
                    }
                    item(key = "about:app") {
                        ReiAnixSettingsSurface(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(ReiAnixTokens.Spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                            ) {
                                Text(
                                    text = "ReiAnix",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.pref_about_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = stringResource(R.string.about_playback_engine),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = stringResource(R.string.about_storage_engine),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                "appearance_theme" -> {
                    val paletteKey = ReiAnixSettingsContract.APPEARANCE_PALETTE_KEY
                    item(key = "setting:$paletteKey") {
                        ReiAnixPaletteRow(
                            selected = ReiAnixPalette.fromKey(state.settings[paletteKey]),
                            onConfirm = { onUpdateSetting(paletteKey, it.key) },
                        )
                    }
                    item(key = "setting:${ReiAnixSettingsContract.NAVIGATION_STYLE_KEY}") {
                        ChoiceSettingRow(
                            keyName = ReiAnixSettingsContract.NAVIGATION_STYLE_KEY,
                            title = stringResource(R.string.pref_navigation_style),
                            description = "",
                            selectedValue = ReiAnixSettingsContract.navigationStyle(state.settings[ReiAnixSettingsContract.NAVIGATION_STYLE_KEY]),
                            choices = listOf(
                                SettingChoice("floating", "Flutuante"),
                                SettingChoice("classic", "Clássica"),
                                SettingChoice("capsules", "Cápsulas independentes"),
                            ),
                            onSelected = { onUpdateSetting(ReiAnixSettingsContract.NAVIGATION_STYLE_KEY, it) },
                        )
                    }
                    item(key = "setting:${ReiAnixSettingsContract.INTERFACE_SCALE_KEY}") {
                        val key = ReiAnixSettingsContract.INTERFACE_SCALE_KEY
                        ChoiceSettingRow(
                            keyName = key,
                            title = stringResource(R.string.pref_interface_scale),
                            description = "",
                            selectedValue = ReiAnixSettingsContract.interfaceScale(state.settings[key]),
                            choices = listOf(
                                SettingChoice("reianix", stringResource(R.string.pref_interface_scale_reianix)),
                                SettingChoice("hybrid", stringResource(R.string.pref_interface_scale_hybrid)),
                                SettingChoice("system", stringResource(R.string.pref_interface_scale_system)),
                            ),
                            onSelected = { onUpdateSetting(key, it) },
                        )
                    }
                    item(key = "setting:appearance.theme") {
                        ChoiceSettingRow(
                            keyName = "appearance.theme",
                            title = stringResource(R.string.pref_theme_mode),
                            description = "",
                            selectedValue = state.settings["appearance.theme"],
                            choices = themeChoices,
                            onSelected = { onUpdateSetting("appearance.theme", it) },
                        )
                    }
                }
                "appearance_library" -> {
                    item(key = "setting:appearance.card_size") {
                        ChoiceSettingRow(
                            keyName = "appearance.card_size",
                            title = stringResource(R.string.pref_card_size),
                            description = stringResource(R.string.pref_card_size_desc),
                            selectedValue = state.settings["appearance.card_size"],
                            choices = cardSizeChoices,
                            onSelected = { onUpdateSetting("appearance.card_size", it) },
                        )
                    }
                    item(key = "setting:appearance.poster_size") {
                        PosterSizeSettingRow(
                            selectedValue = state.settings["appearance.poster_size"],
                            onSelected = { onUpdateSetting("appearance.poster_size", it.toString()) },
                        )
                    }
                    item(key = "setting:appearance.show_thumbnails") {
                        BooleanSettingRow(
                            keyName = "appearance.show_thumbnails",
                            title = stringResource(R.string.pref_home_thumbs),
                            description = stringResource(R.string.pref_home_thumbs_desc),
                            checked = state.settings["appearance.show_thumbnails"] == "true",
                            onCheckedChange = { onUpdateSetting("appearance.show_thumbnails", it.toString()) },
                        )
                    }
                    item(key = "setting:library.continue_watching") {
                        BooleanSettingRow(
                            keyName = "library.continue_watching",
                            title = stringResource(R.string.ui_continue_watching),
                            description = stringResource(R.string.pref_continue_desc),
                            checked = state.settings["library.continue_watching"] == "true",
                            onCheckedChange = { onUpdateSetting("library.continue_watching", it.toString()) },
                        )
                    }
                    item(key = "setting:library.continue_watching_limit") {
                        ChoiceSettingRow(
                            keyName = "library.continue_watching_limit",
                            title = stringResource(R.string.pref_continue_limit),
                            description = stringResource(R.string.pref_continue_limit_desc),
                            selectedValue = state.settings["library.continue_watching_limit"],
                            choices = listOf(
                                SettingChoice("5", "5"),
                                SettingChoice("10", "10"),
                                SettingChoice("15", "15"),
                                SettingChoice("20", "20"),
                            ),
                            onSelected = { onUpdateSetting("library.continue_watching_limit", it) },
                        )
                    }
                }
                "player_playback" -> {
                    item(key = "setting:player.aniskip_enabled") {
                        BooleanSettingRow(
                            keyName = "player.aniskip_enabled",
                            title = stringResource(R.string.pref_skip_detect),
                            description = stringResource(R.string.pref_skip_detect_desc),
                            checked = state.settings["player.aniskip_enabled"] != "false",
                            onCheckedChange = { onUpdateSetting("player.aniskip_enabled", it.toString()) },
                        )
                    }
                    item(key = "setting:player.anime_preferences_enabled") {
                        BooleanSettingRow(
                            keyName = "player.anime_preferences_enabled",
                            title = stringResource(R.string.pref_anime_prefs),
                            description = stringResource(R.string.pref_anime_prefs_desc),
                            checked = state.settings["player.anime_preferences_enabled"] != "false",
                            onCheckedChange = { onUpdateSetting("player.anime_preferences_enabled", it.toString()) },
                        )
                    }
                    item(key = "setting:player.autoplay_next") {
                        BooleanSettingRow(
                            keyName = "player.autoplay_next",
                            title = stringResource(R.string.pref_autoplay_next),
                            description = stringResource(R.string.pref_autoplay_next_desc),
                            checked = state.settings["player.autoplay_next"] == "true",
                            onCheckedChange = { onUpdateSetting("player.autoplay_next", it.toString()) },
                        )
                    }
                    item(key = "setting:player.resume") {
                        BooleanSettingRow(
                            keyName = "player.resume",
                            title = stringResource(R.string.pref_resume),
                            description = stringResource(R.string.pref_resume_desc),
                            checked = state.settings["player.resume"] == "true",
                            onCheckedChange = { onUpdateSetting("player.resume", it.toString()) },
                        )
                    }
                    item(key = "setting:player.smart_resume") {
                        BooleanSettingRow(
                            keyName = "player.smart_resume",
                            title = stringResource(R.string.pref_smart_resume),
                            description = stringResource(R.string.pref_smart_resume_desc),
                            checked = state.settings["player.smart_resume"] == "true",
                            onCheckedChange = { onUpdateSetting("player.smart_resume", it.toString()) },
                        )
                    }
                    item(key = "setting:player.default_speed") {
                        ChoiceSettingRow(
                            keyName = "player.default_speed",
                            title = stringResource(R.string.pref_default_speed),
                            description = stringResource(R.string.pref_default_speed_desc),
                            selectedValue = state.settings["player.default_speed"],
                            choices = defaultSpeedChoices,
                            onSelected = { onUpdateSetting("player.default_speed", it) },
                        )
                    }
                    if (com.reianix.reianix_local.BuildConfig.EXPERIMENTAL_MPV) {
                        item(key = "setting:player.engine") {
                            ChoiceSettingRow(
                                keyName = "player.engine",
                                title = stringResource(R.string.pref_playback_engine),
                                description = stringResource(R.string.pref_playback_engine_desc),
                                selectedValue = state.settings["player.engine"] ?: "auto",
                                choices = listOf(
                                    SettingChoice("auto", "Auto"),
                                    SettingChoice("media3", "Media3"),
                                    SettingChoice("mpv", "MPV"),
                                ),
                                onSelected = { onUpdateSetting("player.engine", it) },
                            )
                        }
                    }
                    item(key = "setting:player.default_player") {
                        ChoiceSettingRow(
                            keyName = "player.default_player",
                            title = stringResource(R.string.pref_default_player),
                            description = stringResource(R.string.pref_default_player_desc),
                            selectedValue = com.reianix.reianix_local.data.settings.ReiAnixSettingsContract
                                .defaultPlayerMode(state.settings["player.default_player"]),
                            choices = listOf(
                                SettingChoice("internal", "Reprodutor interno"),
                                SettingChoice("external", "Reprodutor externo"),
                            ),
                            onSelected = { onUpdateSetting("player.default_player", it) },
                        )
                    }
                }
                "player_video" -> {
                    item(key = "setting:player.aspect_ratio") {
                        ChoiceSettingRow(
                            keyName = "player.aspect_ratio",
                            title = stringResource(R.string.pref_video_mode),
                            description = stringResource(R.string.pref_video_mode_desc),
                            selectedValue = state.settings["player.aspect_ratio"],
                            choices = aspectRatioChoices,
                            onSelected = { onUpdateSetting("player.aspect_ratio", it) },
                        )
                    }
                    item(key = "setting:player.max_video_resolution") {
                        ChoiceSettingRow(
                            keyName = "player.max_video_resolution",
                            title = stringResource(R.string.pref_max_resolution),
                            description = stringResource(R.string.pref_max_resolution_desc),
                            selectedValue = state.settings["player.max_video_resolution"],
                            choices = maxVideoResolutionChoices,
                            onSelected = { onUpdateSetting("player.max_video_resolution", it) },
                        )
                    }
                    item(key = "setting:player.max_video_frame_rate") {
                        ChoiceSettingRow(
                            keyName = "player.max_video_frame_rate",
                            title = stringResource(R.string.pref_max_fps),
                            description = stringResource(R.string.pref_max_fps_desc),
                            selectedValue = state.settings["player.max_video_frame_rate"],
                            choices = maxVideoFrameRateChoices,
                            onSelected = { onUpdateSetting("player.max_video_frame_rate", it) },
                        )
                    }
                }
                "player_controls" -> {
                    item(key = "setting:player.double_tap_seek_seconds") {
                        ChoiceSettingRow(
                            keyName = "player.double_tap_seek_seconds",
                            title = stringResource(R.string.pref_double_tap_seek),
                            description = stringResource(R.string.pref_double_tap_seek_desc),
                            selectedValue = state.settings["player.double_tap_seek_seconds"],
                            choices = doubleTapSeekChoices,
                            onSelected = { onUpdateSetting("player.double_tap_seek_seconds", it) },
                        )
                    }
                    item(key = "setting:player.long_press_speed") {
                        ChoiceSettingRow(
                            keyName = "player.long_press_speed",
                            title = stringResource(R.string.pref_long_press_speed),
                            description = stringResource(R.string.pref_long_press_speed_desc),
                            selectedValue = state.settings["player.long_press_speed"],
                            choices = longPressSpeedChoices,
                            onSelected = { onUpdateSetting("player.long_press_speed", it) },
                        )
                    }
                    item(key = "setting:gestures.horizontal_seek") {
                        BooleanSettingRow(
                            keyName = "gestures.horizontal_seek",
                            title = stringResource(R.string.pref_horizontal_swipe),
                            description = stringResource(R.string.pref_horizontal_swipe_desc),
                            checked = state.settings["gestures.horizontal_seek"] == "true",
                            onCheckedChange = { onUpdateSetting("gestures.horizontal_seek", it.toString()) },
                        )
                    }
                    item(key = "setting:gestures.volume") {
                        BooleanSettingRow(
                            keyName = "gestures.volume",
                            title = stringResource(R.string.pref_vertical_swipe),
                            description = stringResource(R.string.pref_vertical_swipe_desc),
                            checked = state.settings["gestures.volume"] == "true" ||
                                state.settings["gestures.brightness"] == "true",
                            onCheckedChange = {
                                onUpdateSetting("gestures.volume", it.toString())
                                onUpdateSetting("gestures.brightness", it.toString())
                            },
                        )
                    }
                    item(key = "setting:gestures.double_tap") {
                        BooleanSettingRow(
                            keyName = "gestures.double_tap",
                            title = stringResource(R.string.pref_double_tap_control),
                            description = stringResource(R.string.pref_double_tap_control_desc),
                            checked = state.settings["gestures.double_tap"]?.toBooleanStrictOrNull() ?: true,
                            onCheckedChange = { onUpdateSetting("gestures.double_tap", it.toString()) },
                        )
                    }
                    item(key = "setting:gestures.long_press") {
                        BooleanSettingRow(
                            keyName = "gestures.long_press",
                            title = stringResource(R.string.pref_hold_speed),
                            description = stringResource(R.string.pref_hold_speed_desc),
                            checked = state.settings["gestures.long_press"] == "true",
                            onCheckedChange = { onUpdateSetting("gestures.long_press", it.toString()) },
                        )
                    }
                    item(key = "setting:player.zoom_enabled") {
                        BooleanSettingRow(
                            keyName = "player.zoom_enabled",
                            title = stringResource(R.string.pref_auto_fit),
                            description = stringResource(R.string.pref_auto_fit_desc),
                            checked = state.settings["player.zoom_enabled"] != "false",
                            onCheckedChange = { onUpdateSetting("player.zoom_enabled", it.toString()) },
                        )
                    }
                }
                "player_audio" -> {
                    item(key = "setting:player.max_audio_channels") {
                        ChoiceSettingRow(
                            keyName = "player.max_audio_channels",
                            title = stringResource(R.string.pref_max_audio),
                            description = stringResource(R.string.choice_max_audio_desc),
                            selectedValue = state.settings["player.max_audio_channels"],
                            choices = maxAudioChannelsChoices,
                            onSelected = { onUpdateSetting("player.max_audio_channels", it) },
                        )
                    }
                    item(key = "setting:audio.preferred_language") {
                        LanguageSettingRow(
                            keyName = "audio.preferred_language",
                            title = stringResource(R.string.pref_audio_language),
                            description = stringResource(R.string.choice_audio_language_desc),
                            selectedValue = state.settings["audio.preferred_language"].orEmpty(),
                            onSave = { onUpdateSetting("audio.preferred_language", it) },
                        )
                    }
                    item(key = "setting:audio.preferred_subtitle_language") {
                        LanguageSettingRow(
                            keyName = "audio.preferred_subtitle_language",
                            title = stringResource(R.string.pref_subtitle_language),
                            description = stringResource(R.string.choice_subtitle_language_desc),
                            selectedValue = state.settings["audio.preferred_subtitle_language"].orEmpty(),
                            onSave = { onUpdateSetting("audio.preferred_subtitle_language", it) },
                        )
                    }
                    item(key = "setting:audio.subtitle_scale") {
                        ChoiceSettingRow(
                            keyName = "audio.subtitle_scale",
                            title = stringResource(R.string.pref_subtitle_scale),
                            description = stringResource(R.string.choice_subtitle_scale_desc),
                            selectedValue = state.settings["audio.subtitle_scale"],
                            choices = subtitleScaleChoices,
                            onSelected = { onUpdateSetting("audio.subtitle_scale", it) },
                        )
                    }
                    item(key = "setting:audio.subtitle_bottom_padding") {
                        ChoiceSettingRow(
                            keyName = "audio.subtitle_bottom_padding",
                            title = stringResource(R.string.pref_subtitle_margin),
                            description = stringResource(R.string.choice_subtitle_margin_desc),
                            selectedValue = state.settings["audio.subtitle_bottom_padding"],
                            choices = subtitlePaddingChoices,
                            onSelected = { onUpdateSetting("audio.subtitle_bottom_padding", it) },
                        )
                    }
                    item(key = "setting:audio.subtitle_color") {
                        ChoiceSettingRow(
                            keyName = "audio.subtitle_color",
                            title = stringResource(R.string.pref_subtitle_color),
                            description = stringResource(R.string.choice_subtitle_color_desc),
                            selectedValue = state.settings["audio.subtitle_color"],
                            choices = listOf(SettingChoice("system", "Sistema"), SettingChoice("white", "Branco"),
                                SettingChoice("yellow", "Amarelo"), SettingChoice("cyan", "Ciano")),
                            onSelected = { onUpdateSetting("audio.subtitle_color", it) },
                        )
                    }
                    item(key = "setting:audio.subtitle_font") {
                        ChoiceSettingRow(
                            keyName = "audio.subtitle_font",
                            title = stringResource(R.string.pref_subtitle_font),
                            description = stringResource(R.string.choice_subtitle_font_desc),
                            selectedValue = state.settings["audio.subtitle_font"],
                            choices = listOf(SettingChoice("system", "Sistema"), SettingChoice("sans", "Sem serifa"),
                                SettingChoice("serif", "Serifada"), SettingChoice("mono", "Monoespaçada")),
                            onSelected = { onUpdateSetting("audio.subtitle_font", it) },
                        )
                    }
                    item(key = "setting:audio.subtitle_embedded_style") {
                        BooleanSettingRow(
                            keyName = "audio.subtitle_embedded_style",
                            title = stringResource(R.string.pref_subtitle_style),
                            description = stringResource(R.string.choice_subtitle_style_desc),
                            checked = state.settings["audio.subtitle_embedded_style"] == "true",
                            onCheckedChange = { onUpdateSetting("audio.subtitle_embedded_style", it.toString()) },
                        )
                    }
                    item(key = "setting:audio.subtitles") {
                        ChoiceSettingRow(
                            keyName = "audio.subtitles",
                            title = stringResource(R.string.ui_subtitles),
                            description = stringResource(R.string.choice_subtitle_mode_desc),
                            selectedValue = state.settings["audio.subtitles"],
                            choices = subtitleModeChoices,
                            onSelected = { onUpdateSetting("audio.subtitles", it) },
                        )
                    }
                }
                "player_display" -> {
                    item(key = "setting:player.immersive") {
                        ChoiceSettingRow(
                            keyName = "player.immersive",
                            title = stringResource(R.string.pref_immersive),
                            description = stringResource(R.string.choice_player_immersive_desc),
                            selectedValue = state.settings["player.immersive"],
                            choices = immersiveChoices,
                            onSelected = { onUpdateSetting("player.immersive", it) },
                        )
                    }
                    item(key = "setting:player.rotation") {
                        ChoiceSettingRow(
                            keyName = "player.rotation",
                            title = stringResource(R.string.pref_rotation),
                            description = stringResource(R.string.choice_rotation_desc),
                            selectedValue = state.settings["player.rotation"],
                            choices = rotationChoices,
                            onSelected = { onUpdateSetting("player.rotation", it) },
                        )
                    }
                    item(key = "setting:player.pip") {
                        BooleanSettingRow(
                            keyName = "player.pip",
                            title = "Picture-in-Picture",
                            description = stringResource(R.string.choice_pip_desc),
                            checked = state.settings["player.pip"] == "true",
                            onCheckedChange = { onUpdateSetting("player.pip", it.toString()) },
                        )
                    }
                    item(key = "setting:player.auto_hide_seconds") {
                        ChoiceSettingRow(
                            keyName = "player.auto_hide_seconds",
                            title = stringResource(R.string.pref_auto_hide),
                            description = stringResource(R.string.pref_never_zero),
                            selectedValue = state.settings["player.auto_hide_seconds"],
                            choices = autoHideChoices,
                            onSelected = { onUpdateSetting("player.auto_hide_seconds", it) },
                        )
                    }
                }
                "data_settings" -> {
                    item(key = "data-cache:actions") {
                        ReiAnixSettingsSurface(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(ReiAnixTokens.Spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                            ) {
                                SettingsActionRow(
                                    text = stringResource(R.string.pref_export),
                                    iconKey = "Exportar configurações",
                                    onClick = { onAction("settings_export") },
                                    enabled = !actionBusy("settings_export"),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                SettingsActionRow(
                                    text = stringResource(R.string.pref_import),
                                    iconKey = "Importar configurações",
                                    onClick = { requestDestructiveAction("settings_import") },
                                    enabled = !actionBusy("settings_import"),
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                SettingsActionRow(
                                    text = stringResource(R.string.pref_reset_settings),
                                    iconKey = "Restaurar configurações",
                                    onClick = { requestDestructiveAction("reset_all_settings") },
                                    enabled = !actionBusy("reset_all_settings"),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                "data_backup" -> {
                    item(key = "backup:actions") {
                        ReiAnixSettingsSurface(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(ReiAnixTokens.Spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                            ) {
                                SettingsActionRow(
                                    text = stringResource(R.string.pref_backup),
                                    iconKey = "Fazer backup",
                                    onClick = { onAction("backup_create") },
                                    enabled = !actionBusy("backup_create"),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                SettingsActionRow(
                                    text = stringResource(R.string.pref_protected_backup),
                                    iconKey = "Backup protegido",
                                    onClick = { onOpenSubmenu("Backup protegido") },
                                    enabled = android.os.Build.VERSION.SDK_INT >= 26,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                SettingsActionRow(
                                    text = stringResource(R.string.pref_restore_backup),
                                    iconKey = "Restaurar backup",
                                    onClick = { requestDestructiveAction("backup_restore") },
                                    enabled = !actionBusy("backup_restore"),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                SettingsActionRow(
                                    text = stringResource(R.string.pref_integrity),
                                    iconKey = "Verificar integridade",
                                    onClick = { onAction("backup_integrity") },
                                    enabled = !actionBusy("backup_integrity"),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                SettingsActionRow(
                                    text = stringResource(R.string.pref_reconcile),
                                    iconKey = "Reconciliar arquivos",
                                    onClick = { requestDestructiveAction("backup_reconcile") },
                                    enabled = !actionBusy("backup_reconcile"),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }


                }
                }
            }
            }
        }
    
    }
}

@Composable
private fun SettingsSectionLabel(
    title: String,
) {
    val useNeutralHeading = LocalReiAnixPalette.current == ReiAnixPalette.WHITE
    val labelStyle = MaterialTheme.typography.labelLarge
    val colors = MaterialTheme.colorScheme
    Text(
        text = title,
        style = if (useNeutralHeading) labelStyle.copy(fontWeight = FontWeight.SemiBold) else labelStyle,
        color = if (useNeutralHeading) colors.onSurfaceVariant else colors.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = 24.dp,
                bottom = 8.dp,
                start = 60.dp,
            )
            .semantics { heading() },
    )
}

/**
 * Flat content wrapper shared by Settings and Storage.
 *
 * Keep the public name for existing call sites, but intentionally avoid a
 * decorative Material surface: no separate background, shape or elevation.
 * The screen's canonical background and content color remain theme-driven.
 */
@Composable
fun ReiAnixSettingsSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        ) {
            content()
        }
    }
}

@Composable
fun ReiAnixSettingsRow(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showDivider: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = if (description.isBlank()) title else "$title. $description"
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ReiAnixTokens.Dimensions.settingsRowMinHeight)
                .settingsClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(
                    horizontal = 20.dp,
                    vertical = 16.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 10,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            trailingContent?.let {
                Box(
                    modifier = Modifier.size(ReiAnixTokens.Dimensions.settingsTrailingSize),
                    contentAlignment = Alignment.Center,
                ) {
                    it()
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = ReiAnixTokens.Dimensions.dividerHeight,
                color = MaterialTheme.colorScheme.outlineVariant.copy(
                    alpha = ReiAnixTokens.Colors.dividerAlpha,
                ),
            )
        }
    }
}
@Composable
fun SettingsHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    backContentDescription: String = "Voltar das configurações",
) {
    ReiAnixTopBar(
        title = title,
        subtitle = null,
        navigationIcon = Icons.Filled.ArrowBack,
        navigationContentDescription = if (backContentDescription == "Voltar das configurações") stringResource(R.string.choice_back_settings) else backContentDescription,
        onNavigationClick = onBack,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
        titleStyle = MaterialTheme.typography.titleLarge,
        titleColor = MaterialTheme.colorScheme.onSurface,
        applyResponsiveHorizontalPadding = false,
    )
}


private fun settingsCategoryDescription(category: String): String =
    ReiAnixSettingsCategoryUiModel.defaultCategories()
        .firstOrNull { it.label == category }
        ?.description
        .orEmpty()
        .ifBlank { "Preferências do ReiAnix" }

@Composable
private fun SettingsPreferenceText(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (description.isNotBlank()) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BooleanSettingRow(
    keyName: String,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val checkedLabel = stringResource(if (checked) R.string.choice_enabled else R.string.choice_disabled)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = if (description.isBlank()) title else title + ". " + description
                stateDescription = checkedLabel
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ReiAnixTokens.Dimensions.settingsRowMinHeight)
                .settingsClickable(
                    role = Role.Switch,
                    onClick = { onCheckedChange(!checked) },
                )
                .padding(
                    horizontal = 20.dp,
                    vertical = 16.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsLeadingIcon(keyName)
            SettingsPreferenceText(
                title = title,
                description = description,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier
                    .semantics {
                        stateDescription = checkedLabel
                    },
            )
        }

    }
}

@Composable
private fun LanguageSettingRow(
    keyName: String,
    title: String,
    description: String,
    selectedValue: String,
    onSave: (String) -> Unit,
) {
    val saveDescription = stringResource(R.string.a11y_save_setting, title)
    var draftValue by androidx.compose.runtime.saveable.rememberSaveable(selectedValue) {
        androidx.compose.runtime.mutableStateOf(selectedValue)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = if (description.isBlank()) title else title + ". " + description
            },
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsLeadingIcon(keyName)
            SettingsPreferenceText(
                title = title,
                description = description,
                modifier = Modifier.weight(1f),
            )
            SettingsDialogButton(
                text = stringResource(R.string.pref_save),
                onClick = { onSave(draftValue.trim()) },
                modifier = Modifier.semantics { contentDescription = saveDescription },
            )
        }
        ReiAnixTextField(
            value = draftValue,
            onValueChange = { draftValue = it },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = ReiAnixTokens.Spacing.sm)
                .semantics { contentDescription = title },
        )

    }
}

@Composable
private fun ChoiceSettingRow(
    keyName: String,
    title: String,
    description: String,
    selectedValue: String?,
    choices: List<SettingChoice>,
    onSelected: (String) -> Unit,
) {
    var dialogOpen by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(false)
    }
    val selectedLabel = choices.firstOrNull { it.value == selectedValue }?.let { localizedSettingChoice(it.label) }
        ?: selectedValue?.ifBlank { null }
        ?: stringResource(R.string.choice_select)
    val currentLabel = stringResource(R.string.choice_current, selectedLabel)

    if (dialogOpen) {
        AlertDialog(
            onDismissRequest = { dialogOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            title = { Text(title) },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = ReiAnixTokens.Dimensions.settingsChoiceDialogMaxHeight),
                ) {
                    items(
                        items = choices,
                        key = { choice -> keyName + ":" + choice.value },
                    ) { choice ->
                        val selected = choice.value == selectedValue
                        val localizedLabel = localizedSettingChoice(choice.label)
                        val selectedState = stringResource(if (selected) R.string.nav_selected else R.string.nav_not_selected)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    onClick = {
                                        onSelected(choice.value)
                                        dialogOpen = false
                                    },
                                    role = Role.RadioButton,
                                )
                                .semantics {
                                    contentDescription = title + ": " + localizedLabel
                                    stateDescription = selectedState
                                }
                                .heightIn(min = ReiAnixTokens.Dimensions.touchTarget),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = null,
                            )
                            Text(
                                text = localizedLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                SettingsDialogButton(
                    text = stringResource(R.string.ui_close),
                    onClick = { dialogOpen = false },
                )
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = if (description.isBlank()) title else title + ". " + description
                stateDescription = currentLabel
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ReiAnixTokens.Dimensions.settingsRowMinHeight)
                .settingsClickable(
                    role = Role.Button,
                    onClick = { dialogOpen = true },
                )
                .padding(
                    horizontal = 20.dp,
                    vertical = 16.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsLeadingIcon(keyName)
            SettingsPreferenceText(
                title = title,
                description = if (description.isBlank()) selectedLabel else "$selectedLabel\n$description",
                modifier = Modifier.weight(1f),
            )

        }

    }
}

@Composable
private fun ReiAnixSettingsCategoryCard(
    category: ReiAnixSettingsCategoryUiModel,
    valueSummary: String,
    onClick: () -> Unit,
) {
    val description = if (valueSummary.isBlank()) {
        category.description
    } else {
        category.description + " • " + valueSummary
    }

    ReiAnixSettingsRow(
        icon = category.icon,
        title = category.label,
        description = description,
        onClick = onClick,
    ) {
        Icon(
            imageVector = Icons.Filled.ArrowBack,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(ReiAnixTokens.Dimensions.iconMedium)
                .rotate(180f),
        )
    }
}

private fun categorySummary(label: String, settings: Map<String, String>): String =
    when (label) {
        "Geral" -> if (settings["app.confirm_destructive"] == "true") {
            "Confirmações ativadas"
        } else {
            "Confirmações desativadas"
        }
        "Aparência" -> when (settings["appearance.theme"]) {
            "system" -> "Sistema"
            "light" -> "Claro"
            "dark" -> "Escuro"
            else -> ""
        }
        "Biblioteca" -> listOfNotNull(
            settings["library.page_size"]?.takeIf { it.isNotBlank() }?.let { "$it itens/página" },
            if (settings["library.continue_watching"] == "true") "Continuar assistindo" else null,
        ).joinToString(" • ")
        "Player" -> listOfNotNull(
            if (settings["player.autoplay_next"] == "true") "Autoplay" else null,
            if (settings["player.resume"] == "true") "Retomar" else null,
            settings["player.default_speed"]?.takeIf { it.isNotBlank() }?.let { "$it×" },
        ).joinToString(" • ")
        "Gestos" -> if (
            settings["gestures.volume"] == "true" ||
            settings["gestures.brightness"] == "true" ||
            settings["gestures.double_tap"] == "true" ||
            settings["gestures.long_press"] == "true"
        ) "Ativados" else "Desativados"
        "Áudio e Legendas" -> settings["audio.preferred_language"]
            ?.takeIf { it.isNotBlank() }
            ?: "Padrão"
        "Metadata" -> if (settings["metadata.anilist_enabled"] == "true") "AniList ativo" else "AniList desativado"
        "Artwork" -> if (settings["artwork.enabled"] == "true") "Baixar capas pela internet ativo" else "Baixar capas pela internet desativado"
        "Privacidade" -> "Dados locais"
        "Varredura" -> "ScanCoordinator existente"
        "Dados e Cache" -> "Preferências locais"
        "Backup e Restauração" -> "BackupService existente"
        "Sobre" -> "ReiAnix"
        else -> ""
    }



private fun storageMediaAccessLabel(state: String): String = when (state.lowercase()) {
    "full" -> "Acesso concedido"
    "partial" -> "Acesso parcial"
    "denied" -> "Sem permissão"
    "unknown" -> "Verificando"
    else -> state.ifBlank { "Desconhecido" }
}

private fun storageBroadAccessLabel(state: String): String = when (state.lowercase()) {
    "available" -> "Disponível"
    "unavailable" -> "Indisponível"
    "unknown" -> "Verificando"
    else -> state.ifBlank { "Desconhecido" }
}

private fun storageApiLabel(api: Int?): String = api?.toString() ?: "desconhecida"

private fun com.reianix.reianix_local.ui.model.ReiAnixSettingsStorageUiState.lifecycleStateLabel(): String =
    lifecycleState.ifBlank { "desconhecido" }

private fun storageSummary(state: ReiAnixSettingsUiState): String {
    val storage = state.storage
    if (!storage.known) return "Verificando permissões"
    val media = when (storage.mediaReadState) {
        "full" -> "Vídeos permitidos"
        "partial" -> "Acesso parcial"
        "denied" -> "Vídeos sem permissão"
        else -> "Estado de vídeos desconhecido"
    }
    return buildString {
        append(media)
        if (storage.safRootCount > 0) append(" • " + storage.safRootCount + " SAF")
        if (storage.safSelectionPending) append(" • Seleção em andamento")
    }
}


@Composable
private fun PosterSizeSettingRow(
    selectedValue: String?,
    onSelected: (Int) -> Unit,
) {
    val persistedValue = selectedValue?.toIntOrNull()?.coerceIn(0, 16) ?: 1
    var sliderValue by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableFloatStateOf(persistedValue.toFloat())
    }
    androidx.compose.runtime.LaunchedEffect(persistedValue) {
        sliderValue = persistedValue.toFloat()
    }
    val displayedValue = sliderValue.toInt().coerceIn(0, 16)
    val posterSizeLabel = stringResource(R.string.pref_poster_size)
    val posterSizeState = stringResource(R.string.a11y_poster_size, displayedValue, 16)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 20.dp,
                vertical = 16.dp,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = posterSizeLabel
                stateDescription = posterSizeState
            },
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsLeadingIcon("appearance.poster_size", Modifier.padding(end = 16.dp))
            SettingsPreferenceText(
                title = posterSizeLabel,
                description = stringResource(R.string.pref_poster_size_desc),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$displayedValue / 16",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = sliderValue,
            onValueChange = { sliderValue = it.coerceIn(0f, 16f) },
            valueRange = 0f..16f,
            steps = 15,
            onValueChangeFinished = {
                onSelected(sliderValue.toInt().coerceIn(0, 16))
            },
            modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.poster_size_minimum, 0),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.poster_size_maximum, 16),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsActionRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconKey: String = text,
) {
    val enabledLabel = stringResource(if (enabled) R.string.choice_enabled else R.string.choice_disabled)
    Row(
        modifier.fillMaxWidth().heightIn(min = 50.dp)
            .settingsClickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp)
            .semantics { stateDescription = enabledLabel },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsLeadingIcon(iconKey, Modifier.padding(end = 16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f))
    }
}

@Composable
private fun SettingsDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun TraceMoeConsentSetting() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val consent = com.reianix.reianix_local.data.tracemoe.ReiAnixTraceMoeConsent
    var allowed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(consent.allowed(context)) }
    var confirm by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    BooleanSettingRow(
        keyName = "privacy:trace_moe",
        title = stringResource(R.string.pref_trace),
        description = stringResource(R.string.pref_trace_desc),
        checked = allowed,
        onCheckedChange = { next ->
            if (next) confirm = true else if (consent.setAllowed(context, false)) allowed = false
        },
    )
    if (confirm) TraceMoeConsentDialog(
        onAuthorized = {
            allowed = true
            confirm = false
        },
        onDismiss = { confirm = false },
    )
}

@Composable
private fun ReiOnlineSetting() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val consent = com.reianix.reianix_local.data.reiia.ReiOnlineConsent
    var allowed by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(consent.podeEnviar(context))
    }
    var confirm by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }
    BooleanSettingRow(
        keyName = "privacy:rei_online",
        title = stringResource(R.string.pref_rei_online),
        description = stringResource(R.string.pref_rei_online_desc),
        checked = allowed,
        onCheckedChange = { next ->
            if (next) {
                if (consent.consentido(context)) {
                    if (consent.definirLigado(context, true)) allowed = true
                } else confirm = true
            } else if (consent.definirLigado(context, false)) allowed = false
        },
    )
    if (confirm) ReiOnlineConsentDialog(
        onAuthorized = {
            if (consent.aceitar(context)) allowed = true
            confirm = false
        },
        onDismiss = { confirm = false },
    )
}
