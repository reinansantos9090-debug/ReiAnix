package com.reianix.reianix_local.ui.reiia

import android.graphics.Bitmap
import android.graphics.Outline
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import androidx.annotation.RawRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.reianix.reianix_local.R
import java.text.Normalizer
import kotlinx.coroutines.delay

/**
 * Estados animados do Rei (vídeos aprovados pelo Reinan em 2026-12-23).
 * Arquivos em res/raw: 192x192, sem áudio, loop ping-pong só do trecho de balanço
 * contínuo (pontas em virada natural, sem corte visível — Reinan 24/12).
 */
internal enum class ReiAvatarState(@RawRes val rawRes: Int) {
    /** Esperando: tela do Rei ociosa e botão flutuante. */
    PARADO(R.raw.rei_parado),

    /** Pensando na resposta. */
    PENSANDO(R.raw.rei_pensando),

    /** Buscando (AniList/comunidade/recomendação). */
    PROCURANDO(R.raw.rei_procurando),

    /** Acabou de entregar a resposta (animação dançando removida a pedido do Reinan). */
    FELIZ(R.raw.rei_parado),
}

/** Prioridade: ocupado > comemorando > parado. */
internal fun reiAvatarState(
    busy: Boolean,
    searching: Boolean,
    celebrating: Boolean,
): ReiAvatarState = when {
    busy && searching -> ReiAvatarState.PROCURANDO
    busy -> ReiAvatarState.PENSANDO
    celebrating -> ReiAvatarState.FELIZ
    else -> ReiAvatarState.PARADO
}

/**
 * O cérebro não expõe a fase (pensando vs buscando) durante o `busy`:
 * é uma chamada só. A UI deriva "procurando" da pergunta — pedidos de
 * busca/AniList/comunidade/recomendação mostram a lupa; o resto mostra
 * o pensando. Errar aqui só troca a animação, nunca a resposta.
 */
internal fun reiQuestionLooksLikeSearch(question: String): Boolean {
    val q = " " + Normalizer.normalize(question.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim() + " "
    val stems = listOf(
        "procura", "busca", "recomenda", "anilist", "review", "forum",
        "discuss", "comunidade", "sinopse", "genero", "indica", "sugere",
        "sugestao", "parecido", "similar", "lancamento", "temporada",
        "de fora", "quantos episodios", "qual anime", "manda um anime",
        "manda anime", "me mostra", "mostra um anime", "anime novo",
        "romance", "comedia", "terror", "ficcao",
    )
    if (stems.any { it in q }) return true
    // Palavras curtas só inteiras ("nota" dentro de "anotado" não conta).
    return listOf(" nota ", " feed ", " acao ").any { it in q }
}

/**
 * Avatar redondo do Rei: foto [R.drawable.rei_mascote] sempre embaixo
 * (fallback e primeira pintura) e o vídeo do estado por cima, em loop
 * mudo. Sem animação (reduzir movimento / modo leve) ou se o vídeo
 * falhar, fica só a foto — mesmo enquadramento de antes.
 *
 * Troca de estado sem piscar: o último frame vira uma foto tampão que
 * cobre o reset/preparo do próximo vídeo e some em fade quando o
 * primeiro frame novo entra. Pausa fora de tela (lifecycle), some junto
 * com o flutuante no player/teclado (quem chama controla a visibilidade)
 * e libera o player ao sair da composição.
 */
@Composable
internal fun ReiAnimatedAvatar(
    state: ReiAvatarState,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { ReiAvatarPlayer() }
    var failed by remember { mutableStateOf(false) }
    var videoShown by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<Bitmap?>(null) }
    var snapshotCovering by remember { mutableStateOf(false) }

    val videoAlpha by animateFloatAsState(
        targetValue = if (videoShown) 1f else 0f,
        animationSpec = tween(180),
        label = "rei-avatar-video",
    )
    val snapshotAlpha by animateFloatAsState(
        targetValue = if (snapshotCovering) 1f else 0f,
        animationSpec = if (snapshotCovering) snap() else tween(200),
        label = "rei-avatar-snapshot",
    )

    // Callbacks do player escrevem nos estados acima.
    holder.onFirstFrame = {
        videoShown = true
        snapshotCovering = false
    }
    holder.onError = {
        failed = true
        snapshotCovering = false
        snapshot = null
    }

    DisposableEffect(lifecycleOwner) {
        holder.resumed =
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    holder.resumed = true
                    holder.applyPlayPause()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    holder.resumed = false
                    holder.applyPlayPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) {
        onDispose { holder.release() }
    }
    LaunchedEffect(animate, failed) {
        holder.animateEnabled = animate && !failed
        holder.applyPlayPause()
        if (!animate || failed) holder.release()
    }
    LaunchedEffect(snapshotCovering) {
        if (snapshotCovering) {
            // Segurança: se o aviso de primeiro frame não vier, o tampão
            // sai mesmo assim (vídeo tocando embaixo) em vez de congelar.
            delay(1600)
            snapshotCovering = false
        } else if (snapshot != null) {
            delay(240)
            snapshot = null
        }
    }
    LaunchedEffect(state) { if (failed) failed = false } // nova tentativa a cada troca de estado
    LaunchedEffect(state, animate, failed) {
        if (!animate || failed) return@LaunchedEffect
        if (holder.currentRes != state.rawRes && videoShown) {
            // Tampa com o frame atual: nada de preto/foto piscando
            // entre um estado e outro.
            snapshot = holder.textureView?.bitmap
            snapshotCovering = snapshot != null
        }
        holder.load(context, state.rawRes)
    }

    Box(modifier.clip(CircleShape)) {
        Image(
            painter = painterResource(R.drawable.rei_mascote),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        if (animate && !failed) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        // Círculo de verdade na view (TextureView aceita
                        // outline clip; SurfaceView não aceitaria).
                        outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(view: View, outline: Outline) {
                                outline.setOval(0, 0, view.width, view.height)
                            }
                        }
                        clipToOutline = true
                        isOpaque = false
                        surfaceTextureListener = holder.surfaceListener
                        holder.textureView = this
                    }
                },
                onRelease = { if (holder.textureView === it) holder.textureView = null },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(videoAlpha),
            )
        }
        snapshot?.let { frame ->
            Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(snapshotAlpha),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/**
 * Um MediaPlayer só por avatar (sem dependência nova: Media3 continua
 * sendo o player de vídeo do app; aqui é um loop mudo de 192px, que o
 * MediaPlayer resolve com decode de hardware e sem thread de render).
 * Vídeo quadrado em caixa quadrada: preenche sem deformar; o rosto fica
 * no centro e o círculo só corta os cantos do fundo.
 */
private class ReiAvatarPlayer {
    var textureView: TextureView? = null
    var currentRes: Int = 0
        private set
    var resumed: Boolean = false
    var animateEnabled: Boolean = true
    var onFirstFrame: (() -> Unit)? = null
    var onError: (() -> Unit)? = null

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared: Boolean = false

    val surfaceListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(
            surfaceTexture: android.graphics.SurfaceTexture,
            width: Int,
            height: Int,
        ) {
            surface = Surface(surfaceTexture)
            runCatching { player?.setSurface(surface) }
            applyPlayPause()
        }

        override fun onSurfaceTextureSizeChanged(
            surfaceTexture: android.graphics.SurfaceTexture,
            width: Int,
            height: Int,
        ) = Unit

        override fun onSurfaceTextureDestroyed(
            surfaceTexture: android.graphics.SurfaceTexture,
        ): Boolean {
            player?.let {
                runCatching { if (it.isPlaying) it.pause() }
                runCatching { it.setSurface(null) }
            }
            surface?.release()
            surface = null
            return true
        }

        override fun onSurfaceTextureUpdated(
            surfaceTexture: android.graphics.SurfaceTexture,
        ) = Unit
    }

    fun load(context: android.content.Context, @RawRes res: Int) {
        if (res == currentRes && player != null) {
            applyPlayPause()
            return
        }
        currentRes = res
        prepared = false
        val mp = runCatching { ensurePlayer() }
            .getOrElse { onError?.invoke(); return }
        runCatching {
            mp.reset()
            // Sem áudio nos arquivos; volume zero e nenhum foco de
            // áudio pedido, mesmo assim.
            mp.setVolume(0f, 0f)
            mp.isLooping = true
            surface?.let { mp.setSurface(it) }
            context.resources.openRawResourceFd(res).use { fd ->
                mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            mp.prepareAsync()
        }.onFailure { onError?.invoke() }
    }

    fun applyPlayPause() {
        val mp = player ?: return
        val shouldPlay = prepared && resumed && animateEnabled && surface != null
        runCatching {
            if (shouldPlay && !mp.isPlaying) mp.start()
            if (!shouldPlay && mp.isPlaying) mp.pause()
        }
    }

    fun release() {
        player?.let {
            runCatching { it.setSurface(null) }
            runCatching { it.release() }
        }
        player = null
        runCatching { surface?.release() }
        surface = null
        prepared = false
        currentRes = 0
    }

    private fun ensurePlayer(): MediaPlayer {
        player?.let { return it }
        return MediaPlayer().also { mp ->
            player = mp
            mp.setOnPreparedListener {
                prepared = true
                // Sincronia (Reinan 21:52): header, ultima bolha e
                // flutuante entram na mesma fase do loop pelo relogio
                // do aparelho, sem comecar do zero desencontrado.
                runCatching {
                    val dur = mp.duration
                    if (dur > 0) {
                        val phase = (android.os.SystemClock.elapsedRealtime() % dur).toInt()
                        mp.seekTo(phase)
                    }
                }
                applyPlayPause()
            }
            mp.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    onFirstFrame?.invoke()
                }
                false
            }
            mp.setOnErrorListener { _, _, _ ->
                onError?.invoke()
                true
            }
        }
    }
}
