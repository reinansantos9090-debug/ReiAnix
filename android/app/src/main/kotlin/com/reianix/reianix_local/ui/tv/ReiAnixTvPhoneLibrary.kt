package com.reianix.reianix_local.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.reianix.reianix_local.player.tv.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun ReiAnixTvPhoneLibrary(nav: NavHostController) {
    val context = LocalContext.current
    val client = remember { ReiAnixPhoneLibraryClient(context) }
    val scope = rememberCoroutineScope()
    var hosts by remember { mutableStateOf(emptyList<PhoneShareHost>()) }
    var selected by remember { mutableStateOf<PhoneShareHost?>(null) }
    var connected by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var catalog by remember { mutableStateOf(PhoneShareCatalog()) }
    var opened by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<PhoneShareEpisode?>(null) }
    var query by remember { mutableStateOf("") }
    var onlyFavorites by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Ative Compartilhar biblioteca no ReiAnix do celular.") }
    val focus = remember { FocusRequester() }

    fun execute(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { action() }
            catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                // Network failures can contain the private session URL. Never display it.
                message = if (error is IllegalStateException || error is IllegalArgumentException)
                    error.message?.takeUnless { it.contains("http") } ?: "Não foi possível concluir."
                    else "Falha de conexão. Confira o Wi-Fi e o compartilhamento no celular."
            } finally { busy = false }
        }
    }
    fun discover() = execute {
        message = "Procurando celulares na rede…"
        hosts = client.discover()
        message = if (hosts.isEmpty()) "Nenhum celular encontrado. Confira a rede e tente novamente."
            else "Selecione seu celular, aprove a TV nele e digite o código."
    }
    fun refresh() = execute {
        catalog = client.catalog()
        message = "Biblioteca compartilhada • " + catalog.animes.size + " títulos"
    }
    fun disconnect() {
        client.disconnect()
        connected = false
        selected = null
        pin = ""
        catalog = PhoneShareCatalog()
        opened = null
        message = "Conexão encerrada."
    }
    DisposableEffect(client) { onDispose { client.disconnect() } }
    BackHandler(enabled = playing == null && opened != null) { opened = null }
    val episode = playing
    if (episode != null) {
        PhoneVideo(client, episode) { position, duration, completed, error ->
            playing = null
            execute {
                if (position >= 0 && duration > 0) {
                    client.sync("progress", episode.id, position = position, duration = duration)
                    if (completed) client.sync("watched", episode.id, value = true)
                }
                catalog = client.catalog()
                message = error ?: "Progresso sincronizado."
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TvAction("Voltar", Modifier.focusRequester(focus)) {
                if (opened != null) opened = null else nav.popBackStack()
            }
            Text("Biblioteca do celular", style = MaterialTheme.typography.headlineMedium)
            if (connected) {
                TvAction("Atualizar", enabled = !busy) { refresh() }
                TvAction("Desconectar", enabled = !busy) { disconnect() }
            }
        }
        TvInitialFocus(focus)
        Text(message, style = MaterialTheme.typography.bodyLarge)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!connected) {
            TvAction("Procurar celular", enabled = !busy) { discover() }
            hosts.forEach { host ->
                TvAction(host.name + " • " + host.origin.substringAfter("://"), selected = selected == host,
                    enabled = !busy) {
                    selected = host
                    pin = ""
                    message = "No celular, aprove Android TV e use o código de seis dígitos."
                }
            }
            selected?.let { host ->
                OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(6) }, label = { Text("Código de pareamento") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                TvAction("Conectar", enabled = !busy && pin.length == 6) {
                    execute {
                        client.pair(host, pin)
                        try { catalog = client.catalog() }
                        catch (e: Exception) { client.disconnect(); throw e }
                        connected = true
                        pin = ""
                        message = "Biblioteca compartilhada • " + catalog.animes.size + " títulos"
                    }
                }
            }
        } else {
            val anime = catalog.animes.firstOrNull { it.id == opened }
            if (anime == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(query, { query = it }, Modifier.weight(1f), label = { Text("Pesquisar") }, singleLine = true)
                    TvAction("Favoritos", selected = onlyFavorites) { onlyFavorites = !onlyFavorites }
                    TvAction("Limpar") { query = ""; onlyFavorites = false }
                }
                val rows = remember(catalog, query, onlyFavorites) {
                    catalog.animes.filter { (!onlyFavorites || it.favorite) && it.title.contains(query, ignoreCase = true) }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(rows, key = { it.id }) { row ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val poster = row.episodes.firstOrNull { it.poster }
                            if (poster != null) {
                                AsyncImage(model = client.posterUrl(poster.id), contentDescription = null,
                                    modifier = Modifier.width(68.dp).aspectRatio(2f / 3f), contentScale = ContentScale.Crop)
                            }
                            TvAction(row.title + " • " + row.episodes.size + " episódios", Modifier.weight(1f)) { opened = row.id }
                        }
                    }
                }
            } else {
                Text(anime.title, style = MaterialTheme.typography.headlineSmall)
                Text(listOf(anime.year.takeIf { it > 0 }?.toString().orEmpty(), anime.genres).filter { it.isNotBlank() }.joinToString(" • "))
                TvAction(if (anime.favorite) "Remover favorito" else "Favoritar", enabled = !busy) {
                    execute { client.sync("favorite", anime.id, value = !anime.favorite); catalog = client.catalog() }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (anime.description.isNotBlank()) item("description") { Text(anime.description, maxLines = 6) }
                    anime.episodes.groupBy { it.season }.forEach { (season, episodes) ->
                        item("season:" + season) { Text("Temporada " + season, style = MaterialTheme.typography.titleLarge) }
                        items(episodes, key = { it.id }) { ep ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                TvAction((if (ep.watched) "✓ " else if (ep.progress > 0) "▶ " else "") + ep.title,
                                    Modifier.weight(1f), enabled = !busy) { playing = ep }
                                TvAction(if (ep.watched) "Desmarcar" else "Marcar", enabled = !busy) {
                                    execute { client.sync("watched", ep.id, value = !ep.watched); catalog = client.catalog() }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun PhoneVideo(client: ReiAnixPhoneLibraryClient, episode: PhoneShareEpisode,
                       onExit: (Double, Double, Boolean, String?) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val player = remember(episode.id) { ExoPlayer.Builder(context).build() }
    val latestExit by rememberUpdatedState(onExit)
    var finished by remember { mutableStateOf(false) }
    var syncFailed by remember { mutableStateOf(false) }
    fun exit(completed: Boolean = false, error: String? = null) {
        if (finished) return
        finished = true
        player.pause()
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.div(1000.0) ?: -1.0
        val position = if (completed && duration > 0) duration else player.currentPosition / 1000.0
        latestExit(position, duration, completed, error)
    }
    DisposableEffect(player, owner) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) exit(completed = true)
            }
            override fun onPlayerError(error: PlaybackException) {
                exit(error = "Não foi possível reproduzir. Código " + error.errorCode + ". Confira o arquivo e o Wi-Fi.")
            }
        }
        val lifecycle = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        owner.lifecycle.addObserver(lifecycle)
        player.addListener(listener)
        try {
            player.setMediaItem(MediaItem.fromUri(client.mediaUrl(episode.id)))
            if (episode.progress > 0 && !episode.watched) player.seekTo((episode.progress * 1000).toLong())
            player.prepare()
            player.playWhenReady = true
        } catch (_: Exception) {
            exit(error = "Conexão indisponível. Conecte novamente.")
        }
        onDispose {
            owner.lifecycle.removeObserver(lifecycle)
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player) {
        while (!finished) {
            delay(20_000)
            if (player.duration > 0 && player.isPlaying) {
                try {
                    client.sync("progress", episode.id, position = player.currentPosition / 1000.0, duration = player.duration / 1000.0)
                    syncFailed = false
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { syncFailed = true }
            }
        }
    }
    BackHandler { exit() }
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
        AndroidView(factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = true
                controllerAutoShow = true
                isFocusable = true
                requestFocus()
            }
        }, modifier = Modifier.fillMaxSize())
        if (syncFailed) Text("Progresso não sincronizado.", Modifier.align(Alignment.TopCenter).padding(16.dp),
            color = androidx.compose.ui.graphics.Color.White)
    }
}
