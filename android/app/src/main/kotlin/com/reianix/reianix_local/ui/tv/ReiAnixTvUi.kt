package com.reianix.reianix_local.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.navOptions
import com.reianix.reianix_local.MainActivity
import com.reianix.reianix_local.ui.artwork.ReiAnixPoster
import com.reianix.reianix_local.ui.artwork.ReiAnixEpisodeThumbnail
import com.reianix.reianix_local.ui.model.*
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToTopLevel
import com.reianix.reianix_local.ui.navigation.navigateToDetails
import com.reianix.reianix_local.ui.navigation.navigateToPlayer
import com.reianix.reianix_local.ui.navigation.navigateToMyList
import com.reianix.reianix_local.player.tv.ReiAnixLibraryShareService
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import com.reianix.reianix_local.viewmodel.ReiAnixSettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// TV-only UI; the existing canonical catalog and player own all persisted state.
private val tvShape = RoundedCornerShape(12.dp)
private data class TvPoster(val id: Long, val title: String, val artwork: ReiAnixArtworkUiModel?, val subtitle: String = "")
private fun ReiAnixAnimeUiModel.tvPoster() = TvPoster(id, title, artwork, year?.toString().orEmpty())
private fun ReiAnixHomeAnimeUiModel.tvPoster() = TvPoster(id, title, artwork, year?.toString().orEmpty())

@Composable
internal fun TvAction(label: String, modifier: Modifier = Modifier, selected: Boolean = false,
                     enabled: Boolean = true, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(modifier.onFocusChanged { focused = it.isFocused }.clip(tvShape)
        .background(if (focused) colors.primary else if (selected) colors.secondaryContainer else colors.surfaceVariant)
        .border(2.dp, if (focused) colors.onPrimary else Color.Transparent, tvShape)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart) {
        Text(label, color = if (!enabled) colors.onSurface.copy(alpha = .45f)
            else if (focused) colors.onPrimary else colors.onSurface,
            style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun TvInitialFocus(requester: FocusRequester) {
    LaunchedEffect(requester) {
        withFrameNanos { }
        runCatching { requester.requestFocus() }
    }
}

private fun NavHostController.tvNavigate(route: String) {
    if (currentDestination?.route == route) return
    if (route == ReiAnixRoutes.MY_LIST) navigateToMyList()
    else navigateToTopLevel(route)
}

@Composable
private fun TvScaffold(nav: NavHostController, route: String, content: @Composable ColumnScope.() -> Unit) {
    val focus = remember { FocusRequester() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("ReiAnix", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            val destinations = listOf(ReiAnixRoutes.HOME to "Início", ReiAnixRoutes.LIBRARY to "Biblioteca",
                ReiAnixRoutes.SEARCH to "Pesquisa", ReiAnixRoutes.MY_LIST to "Favoritos", ReiAnixRoutes.SETTINGS to "Configurações")
            destinations.forEach { (target, title) ->
                TvAction(title, if (target == route) Modifier.focusRequester(focus) else Modifier,
                    selected = route == target) { nav.tvNavigate(target) }
            }
        }
        TvInitialFocus(focus)
        content()
    }
}

@Composable
private fun PosterCard(item: TvPoster, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(modifier.onFocusChanged { focused = it.isFocused }.clip(tvShape)
        .background(if (focused) colors.primaryContainer else colors.surface)
        .border(3.dp, if (focused) colors.primary else Color.Transparent, tvShape)
        .clickable(onClick = onClick).padding(5.dp)) {
        ReiAnixPoster(localPath = item.artwork?.localPath, contentDescription = item.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f), identity = "anime:" + item.id,
            externalUrl = item.artwork?.externalUrl, sourceRevisions = item.artwork?.sourceRevisions.orEmpty(),
            maxDimensionPx = 512)
        Text(item.title, Modifier.padding(6.dp), style = MaterialTheme.typography.bodyLarge,
            maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        if (item.subtitle.isNotBlank()) Text(item.subtitle, Modifier.padding(horizontal = 6.dp),
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TvRail(title: String, rows: List<TvPoster>, nav: NavHostController) {
    if (rows.isEmpty()) return
    Text(title, style = MaterialTheme.typography.titleLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
        items(rows, key = { it.id }) { item ->
            PosterCard(item, Modifier.width(132.dp)) { nav.navigateToDetails(item.id.toString(), ReiAnixRoutes.HOME) }
        }
    }
}

@Composable
internal fun ReiAnixTvHome(nav: NavHostController, vm: ReiAnixLibraryViewModel, showContinue: Boolean, limit: Int) {
    val home by vm.homeState.collectAsStateWithLifecycle()
    val continuing by vm.continueWatching.collectAsStateWithLifecycle()
    val sections = home.sections
    val byId = home.animesById
    fun rail(ids: List<Long>?): List<TvPoster> = ids.orEmpty().mapNotNull { byId[it]?.tvPoster() }
    TvScaffold(nav, ReiAnixRoutes.HOME) {
        TvAction("Biblioteca do celular", Modifier.fillMaxWidth()) { nav.navigate(ReiAnixRoutes.TV_PHONE_LIBRARY) }
        if (home.animes.isEmpty()) {
            Text(if (home.status == ReiAnixLibraryLoadStatus.LOADING) "Carregando biblioteca…" else "Sua biblioteca local está vazia.",
                style = MaterialTheme.typography.titleLarge)
            TvAction("Adicionar pasta") { nav.navigate(ReiAnixRoutes.STORAGE) }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (showContinue && continuing.isNotEmpty()) item("continue") {
                    Text("Continuar assistindo", style = MaterialTheme.typography.titleLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(continuing.take(limit.coerceIn(1,20)), key = { it.episodeId }) { episode ->
                            TvAction(episode.animeTitle + "\n" + episode.displayTitle, Modifier.width(240.dp)) {
                                nav.navigateToPlayer(episode.episodeId.toString(), episode.animeId.toString(), ReiAnixRoutes.HOME)
                            }
                        }
                    }
                }
                item("available") { TvRail("Biblioteca", rail(sections?.availableIds).ifEmpty { home.animes.take(24).map { it.tvPoster() } }, nav) }
                if (!sections?.newEpisodePreviewIds.isNullOrEmpty()) item("new") { TvRail("Novos episódios", rail(sections?.newEpisodePreviewIds), nav) }
                if (!sections?.recentlyAddedIds.isNullOrEmpty()) item("recent") { TvRail("Adicionados recentemente", rail(sections?.recentlyAddedIds), nav) }
                if (!sections?.favoriteIds.isNullOrEmpty()) item("favorite") { TvRail("Favoritos", rail(sections?.favoriteIds?.take(24)), nav) }
                if (!sections?.movieIds.isNullOrEmpty()) item("movies") { TvRail("Filmes", rail(sections?.movieIds?.take(24)), nav) }
            }
        }
    }
}

@Composable
private fun TvGrid(rows: List<ReiAnixAnimeUiModel>, nav: NavHostController, origin: String, modifier: Modifier = Modifier) {
    LazyVerticalGrid(columns = GridCells.Adaptive(132.dp), modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(4.dp)) {
        items(rows, key = { it.id }) { item ->
            PosterCard(item.tvPoster()) { nav.navigateToDetails(item.id.toString(), origin) }
        }
    }
}

@Composable
internal fun ReiAnixTvLibrary(nav: NavHostController, vm: ReiAnixLibraryViewModel, favoritesOnly: Boolean) {
    val all by vm.searchCatalog.collectAsStateWithLifecycle()
    var sort by rememberSaveable { mutableStateOf("recent") }
    var filter by rememberSaveable { mutableStateOf("all") }
    val rows by produceState(initialValue = emptyList<ReiAnixAnimeUiModel>(), all, sort, filter, favoritesOnly) {
        value = withContext(Dispatchers.Default) {
            val matching = all.filter { (!favoritesOnly || it.favorite) && when (filter) {
                "watching" -> it.isWatching
                "completed" -> it.isCompleted
                "movies" -> it.mediaKind == ReiAnixMediaKind.MOVIE
                else -> true
            } }
            when (sort) {
                "title" -> matching.sortedBy { it.title.lowercase() }
                "played" -> matching.sortedByDescending { it.lastPlayedAt ?: 0.0 }
                else -> matching.sortedByDescending { it.addedAt ?: 0.0 }
            }
        }
    }
    val route = if (favoritesOnly) ReiAnixRoutes.MY_LIST else ReiAnixRoutes.LIBRARY
    TvScaffold(nav, route) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(rows.size.toString() + " títulos", style = MaterialTheme.typography.titleMedium)
            TvAction("Tudo", selected = filter == "all") { filter = "all" }
            TvAction("Assistindo", selected = filter == "watching") { filter = "watching" }
            TvAction("Completos", selected = filter == "completed") { filter = "completed" }
            TvAction("Filmes", selected = filter == "movies") { filter = "movies" }
            TvAction(when(sort) { "title" -> "A–Z"; "played" -> "Últimos assistidos"; else -> "Recentes" }) {
                sort = when(sort) { "recent" -> "title"; "title" -> "played"; else -> "recent" }
            }
        }
        if (all.isEmpty()) TvAction("Adicionar pasta") { nav.navigate(ReiAnixRoutes.STORAGE) }
        TvGrid(rows, nav, route, Modifier.weight(1f))
    }
}

@Composable
internal fun ReiAnixTvSearch(nav: NavHostController, vm: ReiAnixLibraryViewModel) {
    val state by vm.searchState.collectAsStateWithLifecycle()
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    TvScaffold(nav, ReiAnixRoutes.SEARCH) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, vm::setSearchQuery, Modifier.weight(1f), label = { Text("Pesquisar na biblioteca") }, singleLine = true)
            TvAction("Limpar") { vm.setSearchQuery("") }
        }
        if (state.isLoading) Text("Pesquisando…")
        if (!state.isLoading && state.results.isEmpty()) Text("Nenhum resultado.")
        TvGrid(state.results, nav, ReiAnixRoutes.SEARCH, Modifier.weight(1f))
    }
}

@Composable
internal fun ReiAnixTvDetails(nav: NavHostController, vm: ReiAnixLibraryViewModel, rawId: String) {
    val id = rawId.toLongOrNull()
    if (id == null || id <= 0L) {
        val focus = remember { FocusRequester() }
        Column(Modifier.fillMaxSize().padding(28.dp)) {
            TvAction("Voltar", Modifier.focusRequester(focus)) { nav.popBackStack() }
            Text("Anime indisponível.")
        }
        TvInitialFocus(focus)
        return
    }
    val flow = remember(id, vm) { vm.detailsState(id) }
    val state by flow.collectAsStateWithLifecycle(initialValue = vm.currentDetailsState(id))
    val anime = state.anime
    val favoriteError by vm.personalListMutationError.collectAsStateWithLifecycle()
    val consumptionError by vm.consumptionMutationError.collectAsStateWithLifecycle()
    val focus = remember(id) { FocusRequester() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TvAction("Voltar", Modifier.focusRequester(focus)) { nav.popBackStack() }
        TvInitialFocus(focus)
        favoriteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        consumptionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (anime == null) {
            Text(if (state.status == ReiAnixDetailsLoadStatus.LOADING) "Carregando…" else state.error ?: "Anime indisponível.")
            return@Column
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(180.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReiAnixPoster(anime.artwork?.localPath, anime.title, Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                    identity = "anime:" + id, externalUrl = anime.artwork?.externalUrl, sourceRevisions = anime.artwork?.sourceRevisions.orEmpty())
                TvAction(if (anime.shouldContinue) "Continuar" else "Assistir", Modifier.fillMaxWidth(),
                    enabled = anime.playbackTargetEpisodeId != null) {
                    anime.playbackTargetEpisodeId?.let { nav.navigateToPlayer(it.toString(), id.toString(), ReiAnixRoutes.DETAILS_ORIGIN) }
                }
                TvAction(if (anime.favorite) "Remover favorito" else "Favoritar", Modifier.fillMaxWidth()) { vm.toggleFavorite(id) }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item("title") {
                    Text(anime.title, style = MaterialTheme.typography.headlineMedium)
                    Text(listOfNotNull(anime.year?.toString(), anime.score?.let { "★ " + (it / 10.0) }, anime.episodeCount?.let { "$it episódios" }).joinToString(" • "))
                    Text(anime.genres.joinToString(" • ") { it.name })
                    anime.description?.takeIf { it.isNotBlank() }?.let { Text(it, maxLines = 5, overflow = TextOverflow.Ellipsis) }
                }
                anime.seasons.forEach { season ->
                    item(season.stableKey) { Text(season.title, style = MaterialTheme.typography.titleLarge) }
                    items(season.episodes, key = { it.stableKey }) { episode -> TvEpisode(episode, nav, vm) }
                }
                if (anime.specials.isNotEmpty()) {
                    item("specials") { Text("Especiais", style = MaterialTheme.typography.titleLarge) }
                    items(anime.specials, key = { "special:" + it.id }) { TvEpisode(it, nav, vm) }
                }
                if (anime.mediaFiles.isNotEmpty()) {
                    item("media") { Text("Vídeos", style = MaterialTheme.typography.titleLarge) }
                    items(anime.mediaFiles, key = { "media:" + it.id }) { TvEpisode(it, nav, vm) }
                }
            }
        }
    }
}

@Composable
private fun TvEpisode(episode: ReiAnixEpisodeUiModel, nav: NavHostController, vm: ReiAnixLibraryViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ReiAnixEpisodeThumbnail(episode.artwork?.localPath, null, Modifier.width(100.dp).aspectRatio(16f / 9f),
            identity = episode.stableKey)
        Column(Modifier.weight(1f)) {
            TvAction(episode.displayTitle, Modifier.fillMaxWidth(), enabled = episode.isPlayable) {
                nav.navigateToPlayer(episode.id.toString(), episode.animeId.toString(), ReiAnixRoutes.DETAILS_ORIGIN)
            }
            if (episode.progressFraction > 0f) LinearProgressIndicator(progress = { episode.progressFraction }, modifier = Modifier.fillMaxWidth())
        }
        TvAction(if (episode.isWatched) "✓" else "Marcar") { vm.setEpisodeWatched(episode.id, !episode.isWatched) }
    }
}

@Composable
internal fun ReiAnixTvSettings(nav: NavHostController, vm: ReiAnixSettingsViewModel, activity: MainActivity) {
    val theme by vm.themeMode.collectAsStateWithLifecycle()
    val artwork by vm.artworkDownloadsAllowed.collectAsStateWithLifecycle()
    val resume by vm.continueWatchingEnabled.collectAsStateWithLifecycle()
    val sharing by ReiAnixLibraryShareService.state.collectAsStateWithLifecycle()
    TvScaffold(nav, ReiAnixRoutes.SETTINGS) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { TvAction("Receber biblioteca do celular", Modifier.fillMaxWidth()) { nav.navigate(ReiAnixRoutes.TV_PHONE_LIBRARY) } }
            item { TvAction("Pastas da biblioteca", Modifier.fillMaxWidth()) { nav.navigate(ReiAnixRoutes.STORAGE) } }
            item { TvAction("Atualizar biblioteca", Modifier.fillMaxWidth()) { activity.requestNativeStorageAction("scan_library") } }
            item { TvAction("Tema: $theme", Modifier.fillMaxWidth()) { vm.setSetting("appearance.theme", if (theme == "dark") "light" else "dark") } }
            item { TvAction("Baixar capas: " + if (artwork) "Sim" else "Não", Modifier.fillMaxWidth()) { vm.setSetting("artwork.enabled", (!artwork).toString()) } }
            item { TvAction("Continuar assistindo: " + if (resume) "Sim" else "Não", Modifier.fillMaxWidth()) { vm.setSetting("library.continue_watching", (!resume).toString()) } }
            item { TvAction(if (sharing.enabled) "Parar compartilhamento com Roku" else "Compartilhar biblioteca com Roku", Modifier.fillMaxWidth()) {
                if (sharing.enabled) ReiAnixLibraryShareService.stop(activity) else ReiAnixLibraryShareService.start(activity)
            } }
            val paired=sharing.pairedName
            if(paired!=null) item { TvAction("Desvincular $paired",Modifier.fillMaxWidth()) { ReiAnixLibraryShareService.revoke(activity) } }
            if (sharing.enabled) {
                item { Text(if(sharing.hotspot) "Roteador Wi-Fi • arquivos locais" else "Rede local") }
                items(sharing.devices, key = { it.address }) { device ->
                    TvAction(device.name + if (sharing.connected == device.address) " • Conectado" else " • Conectar", Modifier.fillMaxWidth(), enabled = sharing.connected != device.address) {
                        ReiAnixLibraryShareService.approve(activity, device.address)
                    }
                }
                sharing.code?.let { code -> item { Text("Código de pareamento: " + code, style = MaterialTheme.typography.headlineSmall) } }
            }
            sharing.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
            item { TvAction("Configurações avançadas", Modifier.fillMaxWidth()) { nav.navigate(ReiAnixRoutes.TV_ADVANCED) } }
        }
    }
}

@Composable
internal fun ReiAnixTvFolders(nav: NavHostController, vm: ReiAnixLibraryViewModel, activity: MainActivity) {
    val state by vm.nativeFoldersState.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    var removing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(vm) { vm.refreshNativeFolders() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Pastas da biblioteca", style = MaterialTheme.typography.headlineMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvAction("Voltar", Modifier.focusRequester(focus)) { nav.popBackStack() }
            TvAction("Adicionar pasta") { vm.selectSafTree() }
            TvAction("Permissão de vídeos") { activity.requestNativeStorageAction("request_media_access") }
            TvAction("Atualizar") { vm.refreshNativeFolders(); activity.requestNativeStorageAction("check_storage_access") }
        }
        TvInitialFocus(focus)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.folders, key = { it.path }) { folder ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(folder.name ?: folder.path, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    TvAction("Remover") { removing = folder.path }
                }
            }
        }
    }
    removing?.let { path ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text("Remover pasta?") },
            text = { Text("Os arquivos não serão apagados. A pasta será removida da biblioteca.") },
            confirmButton = { TextButton(onClick = { removing = null; vm.removeSafTree(path) }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } })
    }
}

@Composable
internal fun ReiAnixTvWelcome(selectedFolder: String?, onSelect: () -> Unit, onMedia: () -> Unit, onContinue: () -> Unit) {
    val focus = remember { FocusRequester() }
    AlertDialog(onDismissRequest = {}, title = { Text("Bem-vindo ao ReiAnix TV") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Escolha uma pasta ou permita acesso aos vídeos locais. Use as setas e OK do controle remoto.")
            selectedFolder?.let { Text(it) }
            TvAction("Escolher pasta", Modifier.focusRequester(focus), onClick = onSelect)
            TvAction("Permitir acesso aos vídeos", onClick = onMedia)
            TvInitialFocus(focus)
        } },
        confirmButton = { TextButton(onClick = onContinue) { Text("Continuar") } })
}
