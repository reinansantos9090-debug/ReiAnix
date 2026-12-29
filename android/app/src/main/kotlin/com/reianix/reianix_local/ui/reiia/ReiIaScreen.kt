package com.reianix.reianix_local.ui.reiia

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
// pAQ: imports flush — DisposableEffect/
// rememberUpdatedState pro flush ao sair.
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.reiia.AiAnimeCard
import com.reianix.reianix_local.data.reiia.AiResult
import com.reianix.reianix_local.data.reiia.ReiAcaoPreparada
import com.reianix.reianix_local.ui.model.ReiAnixLibraryPresentationUiState
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.data.reiia.AiLibraryGateway
import com.reianix.reianix_local.data.reiia.ReiIaBrain
import com.reianix.reianix_local.data.reiia.ReiKiloClient
import com.reianix.reianix_local.data.reiia.ReiWikipediaClient
import com.reianix.reianix_local.data.reiia.ReiIaKnowledge
import com.reianix.reianix_local.data.reiia.ReiIntentClassifier
import com.reianix.reianix_local.data.reiia.ReiNeural
import com.reianix.reianix_local.data.reiia.ReiParaphraseHybrid
import com.reianix.reianix_local.data.reiia.ReiExportConversa
import com.reianix.reianix_local.data.reiia.ReiIaMessage
import com.reianix.reianix_local.data.reiia.ReiLinkBox
import com.reianix.reianix_local.data.reiia.ReiIaPersonality
import com.reianix.reianix_local.data.reiia.ReiConversationContext
import com.reianix.reianix_local.data.reiia.ReiIaSession
import com.reianix.reianix_local.data.reiia.ReiFontes
import com.reianix.reianix_local.data.reiia.ehPlaceholderReiResolvivel
import com.reianix.reianix_local.data.reiia.reiDedupCards
import com.reianix.reianix_local.data.reiia.reiModeloPrefetchCapa
import com.reianix.reianix_local.data.reiia.ReiIaThinking
import com.reianix.reianix_local.data.reiia.ReiRespostaCurta
import com.reianix.reianix_local.data.reiia.ReiReplyKind
// pAE: import teto tela — REI_MAX_CARDS na tela.
import com.reianix.reianix_local.data.reiia.REI_MAX_CARDS
import com.reianix.reianix_local.data.reiia.ReiConversation
import com.reianix.reianix_local.data.reiia.ReiIaState
import com.reianix.reianix_local.data.reiia.ReiIaHistoryWindow
import com.reianix.reianix_local.data.reiia.ReiIaStore
import com.reianix.reianix_local.ui.ReiAnixProgressIndicator
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.localizedGenreLabel
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import kotlinx.coroutines.CancellationException
// pAQ: imports scope — save fora da
// composicao (flush nao morre ao sair).
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

// Mesma cor do painel de opções do player de vídeo
// (ReiAnixNativePlayerOptionsPanel): cinza bem escuro translúcido,
// raio de 18dp, texto branco e secundário #BBBBBB. Pedido do Reinan:
// menu ⋮ e histórico do Rei nessa cor.
// Sólido (sem o alpha do player): sobre o fundo preto do Rei, o
// translúcido sumiria; #26262A é a cor do player já compensada.
private val ReiPanelColor = Color(0xFF26262A)
private val ReiPanelTextColor = Color.White
private val ReiPanelSecondaryColor = Color(0xFFB8B8BE)
private val ReiPanelDeleteColor = Color(0xFFFF7A7A)
private val ReiPanelShape = RoundedCornerShape(20.dp)
private val ReiHistoryShape = RoundedCornerShape(24.dp)
private val ReiHistoryCardColor = Color(0xFF303036)
private val ReiPanelAccentColor = Color(0xFF7FB3FF)

/** Título legível da conversa: sem URL crua gigante. Link vira
 * "Instagram · palominha_pl_" (domínio + primeiro trecho do caminho). */
private fun reiConversationTitle(raw: String?, fallback: String, linkLabel: String): String {
    val text = raw?.trim().orEmpty()
    if (text.isBlank()) return fallback
    val urlRegex = Regex("https?://\\S+")
    val url = urlRegex.find(text)?.value
    val withoutUrl = text.replace(urlRegex, "").trim().trim('-', ':', '·').trim()
    if (withoutUrl.isNotBlank()) return withoutUrl.take(70)
    if (url == null) return fallback
    val hostAndPath = url.removePrefix("https://").removePrefix("http://")
        .removePrefix("www.").substringBefore('?').substringBefore('#')
    val host = hostAndPath.substringBefore('/')
    val site = host.substringBefore('.').replaceFirstChar { it.uppercase() }
    val firstSegment = hostAndPath.substringAfter('/', "").substringBefore('/')
    val handle = if (site.equals("Instagram", ignoreCase = true)) "@$firstSegment" else firstSegment
    return if (firstSegment.isNotBlank()) "$linkLabel $site · $handle" else "$linkLabel $site"
}

/** Prévia curta da última mensagem, sem URL crua. */
private fun reiConversationPreview(raw: String?): String =
    raw?.replace(Regex("https?://\\S+"), "")?.trim()?.take(90).orEmpty()

/** "hoje 22:41" / "ontem 21:03" / "21/12/2026 22:41" para o histórico. */
private fun reiHistoryDateLabel(
    updatedAtMs: Long,
    todayLabel: String,
    yesterdayLabel: String,
): String {
    if (updatedAtMs <= 0L) return ""
    val locale = Locale("pt", "BR")
    val time = SimpleDateFormat("HH:mm", locale).format(updatedAtMs)
    val day = Calendar.getInstance().apply { timeInMillis = updatedAtMs }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun sameDay(other: Calendar) =
        day.get(Calendar.YEAR) == other.get(Calendar.YEAR) &&
            day.get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
    return when {
        sameDay(today) -> "$todayLabel $time"
        sameDay(yesterday) -> "$yesterdayLabel $time"
        else -> SimpleDateFormat("dd/MM/yyyy", locale).format(updatedAtMs) + " $time"
    }
}

/** Grupo do histórico: 0 = hoje, 1 = ontem, 2 = anteriores. */
private fun reiHistoryGroup(updatedAtMs: Long): Int {
    if (updatedAtMs <= 0L) return 2
    val day = Calendar.getInstance().apply { timeInMillis = updatedAtMs }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun sameDay(other: Calendar) =
        day.get(Calendar.YEAR) == other.get(Calendar.YEAR) &&
            day.get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
    return when {
        sameDay(today) -> 0
        sameDay(yesterday) -> 1
        else -> 2
    }
}

/** Rede ativa com internet agora? Offline = Rei local. */
private fun reiEstaOnline(context: Context): Boolean {
    val manager = context.getSystemService(
        ConnectivityManager::class.java,
    ) ?: return false
    val network = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(network)
        ?: return false
    return caps.hasCapability(
        NetworkCapabilities.NET_CAPABILITY_INTERNET,
    )
}


/** Pre-carrega a primeira capa de cada card
 * no mesmo loader da capa exibida, enquanto o
 * provedor ainda responde: a mensagem final
 * e o card preto aparecem juntos e a capa
 * entra por cima assim que baixar. */
private suspend fun prefetchReiCapas(
    context: Context,
    cards: List<AiAnimeCard>,
) {
    // So o 1o modelo de cada card (build
    // 10852): a menor capa adequada (large)
    // baixa sem competir com extraLarge/
    // banner/Kitsu/Shikimori pela rede; a
    // variante seguinte so baixa se a
    // exibicao cair nela (onError).
    val models = cards
        .mapNotNull(::reiModeloPrefetchCapa)
        .distinct()
    if (models.isEmpty()) return
    val loader = SingletonImageLoader.get(context)
    coroutineScope {
        models.map { model ->
            async {
                runCatching {
                    loader.execute(
                        ImageRequest.Builder(context)
                            .data(model)
                            .size(450, 648)
                            .build(),
                    )
                }
            }
        }.awaitAll()
    }
}

/**
 * Tela de conversa do Rei. Cards são clicáveis só para leitura (pedido do
 * Reinan): AniList abre a tela Detalhes do AniList existente; biblioteca
 * abre os detalhes locais. Nada adiciona, baixa ou favorita por aqui.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReiIaRoute(navController: NavHostController, viewModel: ReiAnixLibraryViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val presentation by viewModel.libraryPresentationState.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()

    val store = remember(context) { ReiIaStore(context) }
    // Abertura sem trava (video 2026-12-27): nada pesado
    // na main ao tocar no flutuante. Hibrido/neural/
    // classificador carregam em background (pre-aquecidos
    // pelo flutuante) e o cerebro e construido em
    // Default; a tela pinta ja e o envio aguarda o
    // Deferred se ele ainda nao estiver pronto.
    val brainDeferred = remember(context, viewModel) {
        ReiNeural.initAsync(context.applicationContext)
        ReiIntentClassifier.init(context.applicationContext)
        ReiParaphraseHybrid.initAsync(context.applicationContext)
        scope.async(Dispatchers.Default) {
        val deps = ReiAnixAppDependencies.from(context)
        ReiIaBrain(
            AiLibraryGateway(
                deps,
                presentation = { viewModel.libraryPresentationState.value },
                continueWatching = { viewModel.continueWatching.value },
            ),
            ReiIaKnowledge(context.applicationContext),
            // Kilo (Reinan 2026-12-27): online responde
            // tudo como Rei, direto do celular, sem
            // chave; local/AniList/Kitsu so ferramenta
            // de dado/card. Offline o Rei local so faz
            // o simples/biblioteca ou pede internet.
            kiloAsk = { pergunta ->
                ReiKiloClient.ask(pergunta)
            },
            kiloStreamAsk = { pergunta, parcial ->
                ReiKiloClient.askStreaming(
                    pergunta, parcial,
                )
            },
            // O Brain compartilha o mesmo deadline
            // com o cliente para evitar cancelar uma
            // corrida de 12s por fora aos 7s.
            kiloAskComOrcamento = { pergunta, orcamentoMs ->
                ReiKiloClient.ask(
                    pergunta,
                    orcamentoMs = orcamentoMs,
                )
            },
            kiloStreamAskComOrcamento = {
                pergunta, parcial, orcamentoMs ->
                ReiKiloClient.askStreaming(
                    pergunta, parcial,
                    orcamentoMs = orcamentoMs,
                )
            },
            // Multi-numerada: teto total 16s e
            // sistema curto (print 10840 >1min;
            // Nyx responde em segundos).
            kiloAskRapido = { pergunta ->
                ReiKiloClient.ask(
                    pergunta,
                    orcamentoMs = 16_000L,
                    sistemaCurto = true,
                )
            },
            kiloStreamAskRapido = { pergunta, parcial ->
                ReiKiloClient.askStreaming(
                    pergunta, parcial,
                    orcamentoMs = 16_000L,
                    sistemaCurto = true,
                )
            },
            kiloOnline = {
                reiEstaOnline(context.applicationContext)
            },
            wikiAsk = { termo, fonte ->
                if (reiEstaOnline(
                        context.applicationContext,
                    )
                ) {
                    ReiWikipediaClient.summary(termo, fonte)
                } else null
            },
        )
        }
    }
    val gatewayForCardsDeferred = remember(context, viewModel) {
        scope.async(Dispatchers.Default) {
            AiLibraryGateway(
                ReiAnixAppDependencies.from(context),
                presentation = { viewModel.libraryPresentationState.value },
                continueWatching = { viewModel.continueWatching.value },
            )
        }
    }

    var state by remember { mutableStateOf<ReiIaState?>(null) }
    var session by remember { mutableStateOf(ReiIaSession()) }
    var draft by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var thinkingLong by remember { mutableStateOf(false) }
    // Parcial do vencedor visivel (QA B1):
    // texto do Rei aparecendo enquanto gera,
    // sem persistir; a mensagem final com os
    // cards substitui o parcial.
    var parcialRei by remember {
        mutableStateOf("")
    }
    LaunchedEffect(busy) {
        thinkingLong = false
        if (busy) {
            delay(3000)
            thinkingLong = true
        }
    }
    // Animação do avatar do cabeçalho: procurando quando o pedido é de
    // busca (derivado da pergunta; o cérebro não expõe a fase), feliz
    // por alguns segundos ao entregar a resposta, parado no resto.
    var searching by remember { mutableStateOf(false) }
    var searchShown by remember { mutableStateOf(false) }
    var celebrating by remember { mutableStateOf(false) }
    LaunchedEffect(busy, searching) {
        searchShown = false
        if (busy && searching) {
            // Um respiro de "pensando" antes da lupa.
            delay(600)
            searchShown = true
        }
    }
    LaunchedEffect(celebrating) {
        if (celebrating) {
            delay(4500)
            celebrating = false
        }
    }
    var job by remember { mutableStateOf<Job?>(null) }
    var turnId by remember { mutableStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var confirmClearMemories by remember { mutableStateOf(false) }
    var confirmDeleteConversation by remember { mutableStateOf(false) }
    var historyDeleteTarget by remember { mutableStateOf<ReiConversation?>(null) }
    var historyQuery by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Saves em ordem garantida: clique rápido não sobrescreve fato salvo.
    var saveJob by remember { mutableStateOf<Job?>(null) }
    // pAQ: persist flush — save em scope
    // proprio (nao morre com a composicao)
    // + flush ao sair da tela: fechar logo
    // apos a resposta nao perde o turno
    // (advogado Bug3).
    val saveScope = remember {
        CoroutineScope(
            SupervisorJob() + Dispatchers.IO,
        )
    }
    val latestState by rememberUpdatedState(state)
    fun persist(next: ReiIaState) {
        state = next
        val prev = saveJob
        saveJob = saveScope.launch {
            prev?.join(); store.save(next)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val latest = latestState
            if (latest != null) {
                val prev = saveJob
                saveScope.launch {
                    prev?.join(); store.save(latest)
                }
            }
        }
    }

    // Menu ⋮ (itens definidos pelo Reinan): Nova conversa, Histórico de
    // conversas, Apagar conversa, Apagar Memória. Memória sempre ativada,
    // sem switch/folha antiga.
    // Cards removidos: consulta distinta fora da main,
    // depois de publicar a conversa; patch guardado
    // por conversa + id da mensagem (nao sobrescreve
    // envio/troca/exclusao que aconteceu no meio).
    fun checkCardsAsync(
        conversationId: String,
        messages: List<ReiIaMessage>,
    ) {
        // So a janela visivel inicial: checar 200 mensagens
        // de cards na abertura somava com load+capas no A15.
        val windowCards = messages
            .takeLast(ReiIaHistoryWindow.INITIAL)
            .flatMap { it.cards }
        if (windowCards.isEmpty()) return
        val ids = windowCards
            .map { it.animeId }.filter { it > 0 }
            .distinct().take(48)
        // Identidade estavel do card (capa muda no enrich, id/titulo nao).
        fun coverKey(card: AiAnimeCard) =
            listOf<Any?>(card.animeId, card.aniListId, card.title)
        scope.launch {
            val gatewayForCards = gatewayForCardsDeferred.await()
            // Protecao total: falha aqui nunca derruba o app;
            // cancelamento continua cancelamento.
            try {
                val removidos = ids.filter { id ->
                    runCatching {
                        gatewayForCards.cardRemovido(id)
                    }.getOrElse { e ->
                        if (e is CancellationException) {
                            throw e
                        }
                        null
                    } == true
                }.toHashSet()
                // Historico autocorretivo: card pelado/podre da janela
                // ganha a cadeia fresca (sem limpar dados; a proxima
                // gravacao do store persiste so os campos de capa).
                // Placeholder do historico resolve
                // a identidade aqui (ele so nasce
                // em turno sem ordem de fonte;
                // Shikimori continua desligado sem
                // pergunta). A chave e a do card
                // ANTIGO: o resolvido muda titulo/
                // id, entao associateBy do fresco
                // perderia o patch.
                val distintosCards = windowCards
                    .distinctBy(::coverKey).take(48)
                val enriched = runCatching {
                    gatewayForCards.enrichCards(
                        distintosCards,
                        session.context.language ?: "pt",
                    )
                }.getOrElse { e ->
                    if (e is CancellationException) throw e
                    emptyList()
                }.let { frescos ->
                    distintosCards.zip(frescos)
                        .associate {
                            coverKey(it.first) to
                                it.second
                        }
                }
                val coverChanges = distintosCards
                    .any { old ->
                        enriched[coverKey(old)]?.let {
                            fresh -> fresh != old
                        } == true
                    }
                if (removidos.isEmpty() && !coverChanges) return@launch
                val current = state ?: return@launch
                if (current.activeConversationId !=
                    conversationId
                ) {
                    return@launch
                }
                fun patch(list: List<ReiIaMessage>) =
                    list.map { message ->
                        val cards = message.cards.map { card ->
                            when {
                                card.animeId in removidos -> card.copy(
                                    gone = true,
                                    coverPath = null,
                                    coverUrl = null,
                                    coverUrls = emptyList(),
                                )
                                else -> enriched[coverKey(card)]?.let { fresh ->
                                    // Placeholder resolvido
                                    // entra inteiro
                                    // (identidade nova);
                                    // card comum so capa.
                                    if (card.ehPlaceholderReiResolvivel()) {
                                        fresh
                                    } else {
                                        card.copy(
                                            coverPath = fresh.coverPath,
                                            coverUrl = fresh.coverUrl,
                                            coverUrls = fresh.coverUrls,
                                        )
                                    }
                                } ?: card
                            }
                        }
                        if (cards == message.cards) message
                        else message.copy(cards = cards)
                    }
                state = current.copy(
                    messages = patch(current.messages),
                    conversations = current.conversations.map {
                        if (it.id == conversationId &&
                            !it.truncated
                        ) {
                            it.copy(
                                messages = patch(it.messages),
                            )
                        } else {
                            it
                        }
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(
                    "ReiIa",
                    "checkCards falhou: " +
                        e.javaClass.simpleName,
                )
            } catch (e: OutOfMemoryError) {
                Log.w("ReiIa", "checkCards sem memoria")
            }
        }
    }

    fun archived(current: ReiIaState): List<ReiConversation> {
        val activeId = current.activeConversationId.ifBlank { UUID.randomUUID().toString() }
        val snapshot = ReiConversation(
            id = activeId,
            messages = current.messages,
            context = current.context,
            updatedAtMs = System.currentTimeMillis(),
            truncated = false,
            messageCount = current.messages.size,
        )
        return (current.conversations.filter { it.id != activeId } + snapshot)
            .takeLast(ReiIaStore.MAX_CONVERSATIONS)
    }

    fun newConversation() {
        val current = state ?: return
        if (busy) return
        val conversations = if (current.messages.isEmpty()) current.conversations else archived(current)
        val fresh = ReiConversation()
        session = ReiIaSession()
        draft = ""
        persist(
            current.copy(
                messages = emptyList(),
                context = ReiConversationContext(),
                conversations = conversations,
                activeConversationId = fresh.id,
            ),
        )
    }

    fun openConversation(conversation: ReiConversation) {
        val current = state ?: return
        if (busy || conversation.id == current.activeConversationId) return
        if (conversation.truncated) {
            // Resumo em memoria: inteiro volta do disco fora
            // da main. Se falhar, fica onde esta (nunca salva
            // resumo por cima do historico inteiro).
            val fromId = current.activeConversationId
            scope.launch {
                val full = try {
                    store.loadConversation(conversation.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                } catch (e: OutOfMemoryError) {
                    null
                }
                if (full != null && !busy &&
                    state?.activeConversationId == fromId
                ) {
                    openConversation(full)
                }
            }
            return
        }
        val conversations = if (current.messages.isEmpty()) current.conversations else archived(current)
        // pAQ: open foco — conversa reaberta
        // restaura foco/candidatos salvos.
        session = ReiIaSession(
            context = conversation.context,
            focusAnimeId = conversation.context.focusAnimeId,
            focusTitle = conversation.context.focusTitle,
            pendingCandidates = conversation.context.pendingCandidates,
        )
        draft = ""
        persist(
            current.copy(
                messages = conversation.messages,
                context = conversation.context,
                conversations = conversations,
                activeConversationId = conversation.id,
            ),
        )
        checkCardsAsync(conversation.id, conversation.messages)
    }

    fun deleteConversation() {
        if (busy) return
        val current = state ?: return
        val fresh = ReiConversation()
        session = ReiIaSession()
        draft = ""
        persist(
            current.copy(
                messages = emptyList(),
                context = ReiConversationContext(),
                conversations = current.conversations.filter { it.id != current.activeConversationId },
                activeConversationId = fresh.id,
            ),
        )
    }

    fun deleteHistoryConversation(conversation: ReiConversation) {
        if (busy) return
        val current = state ?: return
        if (conversation.id == current.activeConversationId) {
            deleteConversation()
        } else {
            persist(
                current.copy(
                    conversations = current.conversations.filter { it.id != conversation.id },
                ),
            )
        }
    }

    LaunchedEffect(store) {
        // Crash flutuante (video 2026-12-24): abrir o Rei
        // nunca derruba o app — qualquer falha de load/
        // checagem degrada pra conversa vazia.
        val loaded = runCatching { store.load() }
            .getOrElse { ReiIaState() }
        // pAQ: load foco — fechar/reabrir
        // restaura alvo do follow-up (Bug3).
        session = session.copy(
            context = loaded.context,
            focusAnimeId = loaded.context.focusAnimeId,
            focusTitle = loaded.context.focusTitle,
            pendingCandidates = loaded.context.pendingCandidates,
        )
        // Publica ja; cards checam depois, fora da
        // main, sem prender abertura no spinner.
        state = loaded.copy(
            settings = loaded.settings.copy(memoryEnabled = true),
        )
        checkCardsAsync(
            loaded.activeConversationId, loaded.messages,
        )
    }

    val messages = state?.messages.orEmpty()
    val activeConversationId =
        state?.activeConversationId
    // Janela inicial (regressao A15): abertura compoe so as
    // ultimas 30; anteriores entram em levas pelo botao.
    // (conversa, visiveis): trocar de conversa volta pra
    // janela inicial ja na primeira composicao, sem escrever
    // estado durante a composicao.
    var windowState by remember {
        mutableStateOf<Pair<String?, Int>>(
            null to ReiIaHistoryWindow.INITIAL,
        )
    }
    val visibleCount =
        if (windowState.first == activeConversationId) {
            windowState.second
        } else {
            ReiIaHistoryWindow.INITIAL
        }
    val window = remember(messages, visibleCount) {
        ReiIaHistoryWindow.window(messages, visibleCount)
    }
    var scrolledConversationId by remember {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(
        messages.size, busy, activeConversationId,
    ) {
        if (messages.isEmpty()) return@LaunchedEffect
        val currentWindow = ReiIaHistoryWindow.window(
            messages,
            if (scrolledConversationId !=
                activeConversationId
            ) {
                ReiIaHistoryWindow.INITIAL
            } else {
                visibleCount
            },
        )
        val target = ReiIaHistoryWindow.scrollTargetIndex(
            windowSize = currentWindow.messages.size,
            hasEarlierButton =
                currentWindow.hiddenCount > 0,
            busy = busy,
        )
        // Abertura e troca de conversa pulam direto pro fim
        // da janela; mensagem nova anima so esse trecho.
        if (scrolledConversationId !=
            activeConversationId
        ) {
            scrolledConversationId =
                activeConversationId
            runCatching {
                listState.scrollToItem(target)
            }
        } else {
            runCatching {
                listState.animateScrollToItem(target)
            }
        }
    }

    fun send(text: String) {
        val current = state ?: return
        val question = text.trim()
        if (question.isBlank() || busy) return
draft = ""
        val sensitive = ReiIaStore.looksSensitive(question)
        val userMessage = ReiIaMessage(
            id = UUID.randomUUID().toString(),
            fromUser = true,
            text = if (sensitive) "[trecho sensível não guardado]" else question,
        )
        val withUser = current.copy(messages = (current.messages + userMessage).takeLast(ReiIaStore.MAX_MESSAGES))
        // pAQ: persist pergunta — pergunta
        // salva ja no pensando; fechar no
        // meio nao perde o turno (Bug3).
        persist(withUser.copy(context = session.context))
        searching = reiQuestionLooksLikeSearch(question)
        celebrating = false
        busy = true
        parcialRei = ""
        turnId += 1
        val myTurn = turnId
        val onlineTurno =
            reiEstaOnline(context.applicationContext)
        job = scope.launch {
            // Prefetch das capas lancado pelo
            // onCardsReady enquanto o provedor
            // responde; aguardado no final.
            val prefetchJobs =
                java.util.Collections
                    .synchronizedList(
                        mutableListOf<Job>(),
                    )
            try {
                // "Rei está pensando…" visível por um tempo natural,
                // como o Rei, antes da resposta aparecer.
                val thinkingStarted = System.currentTimeMillis()
                // Envio sem trava: classify do hibrido e as
                // regex da borda rodam fora da main; o
                // pensando anima enquanto isso.
                val reply = withContext(Dispatchers.Default) {
                    brainDeferred.await().reply(
                        question,
                        withUser.settings.personality,
                        session.copy(history = current.messages.takeLast(60)),
                        withUser.memories,
                        true,
                        // Parcial do vencedor na
                        // tela na hora (QA B1):
                        // so do turno atual, sem
                        // persistir; final substitui.
                        onKiloPartial = { parcial ->
                            // Parcial menor corrigido
                            // tambem entra (Grupo 3
                            // E): guarda e !=, nao
                            // so maior.
                            if (myTurn == turnId &&
                                parcial != parcialRei
                            ) {
                                parcialRei = parcial
                            }
                        },
                        onCardsReady = { cards ->
                            prefetchJobs +=
                                scope.launch {
                                    if (myTurn == turnId) {
                                        prefetchReiCapas(
                                            context
                                                .applicationContext,
                                            cards,
                                        )
                                    }
                                }
                        },
                    )
                }
                if (myTurn != turnId) return@launch
                val newFocusId = if (reply.clearFocus) null
                    else reply.focusAnimeId ?: session.focusAnimeId
                val newFocusTitle = if (reply.clearFocus) null
                    else reply.focusTitle ?: session.focusTitle
                session = ReiIaSession(
                    history = session.history,
                    focusAnimeId = newFocusId,
                    focusTitle = newFocusTitle,
                    pendingCandidates = reply.pendingCandidates,
                    // pAQ: foco no contexto salvo —
                    // reabrir restaura o alvo.
                    context = (reply.context
                        ?: session.context.copy(pendingSlot = null)
                    ).copy(
                        focusAnimeId = newFocusId,
                        focusTitle = newFocusTitle,
                        pendingCandidates = reply.pendingCandidates,
                    ),
                )
                // Pensar antes de responder (ordem do Reinan 2026-12-22
                // 15:43): o cérebro já tentou de novo por dentro se a
                // resposta era incerta (ReiIaBrain.rethink). Aqui só o
                // piso de exibição por complexidade: conversa simples
                // rápida, busca mostra trabalho, resolvido pensando mais
                // demora um pouco mais, pergunta de volta só depois do
                // pensar longo. Piso é mínimo, não soma: busca real que
                // já demorou não ganha espera extra.
                val replyKind = ReiIaThinking.classify(question, reply)
                if (replyKind == ReiReplyKind.ASKS_BACK ||
                    replyKind == ReiReplyKind.UNCERTAIN || reply.rethought
                ) {
                    // "pensando mais um pouco…" já, sem esperar os 3s.
                    thinkingLong = true
                }
                // Online o pensando real ja
                // ocorreu (pesquisa+provedor):
                // sem piso artificial depois do
                // texto. Offline simples capado
                // em 900ms; resto offline mantem
                // o piso por complexidade.
                val thinkingBudgetMs = if (onlineTurno) {
                    0L
                } else if (
                    ReiIaThinking
                        .isSimpleConversation(question)
                ) {
                    minOf(
                        ReiIaThinking.floorMs(
                            question, reply, replyKind,
                        ),
                        900L,
                    )
                } else {
                    ReiIaThinking.floorMs(
                        question, reply, replyKind,
                    )
                }
                val thinkingElapsed = System.currentTimeMillis() - thinkingStarted
                if (thinkingElapsed < thinkingBudgetMs) delay(thinkingBudgetMs - thinkingElapsed)
                var cleanText = reply.text
                    .replace(Regex("""\[\[retenir:[^\]]*]]"""), "")
                    .trim()
                // Mensagem sem esperar enrich nem
                // prefetch de capa (QA 2026-12-27):
                // publica ja com os cards da
                // resposta; enrich/prefetch rodam
                // depois e so trocam a capa.
                var cardsMensagem =
                    reiDedupCards(reply.cards)
                        .take(REI_MAX_CARDS)
                // Enrich antes de publicar (QA B6):
                // placeholder preto/fallback tenta
                // resolver identidade+capa em ate
                // 1,2s antes da mensagem final (o
                // parcial ja esta visivel, nao e
                // espera calada); estourou, publica
                // preto e o patch pos-publicacao
                // continua igual.
                if (cardsMensagem.any {
                        it.ehPlaceholderReiResolvivel()
                    }
                ) {
                    val perguntaNormPre =
                        AiLibraryGateway.normalize(
                            question,
                        )
                    val enriquecidos =
                        withTimeoutOrNull(1_200L) {
                            runCatching {
                                gatewayForCardsDeferred
                                    .await()
                                    .enrichCards(
                                        cardsMensagem,
                                        session.context
                                            .language
                                            ?: "pt",
                                        ReiFontes
                                            .shikimoriPermitido(
                                                perguntaNormPre,
                                            ),
                                        ReiFontes
                                            .fallbackAniListPermitido(
                                                perguntaNormPre,
                                            ),
                                        ReiFontes
                                            .fallbackKitsuPermitido(
                                                perguntaNormPre,
                                            ),
                                    )
                            }.getOrNull()
                        }
                    if (enriquecidos != null &&
                        enriquecidos.isNotEmpty()
                    ) {
                        // Dedup do enrich: card
                        // resolvido funde com o
                        // placeholder, lista pode
                        // encolher (Grupo 3 E).
                        cardsMensagem =
                            reiDedupCards(
                                enriquecidos,
                            ).take(REI_MAX_CARDS)
                    }
                }
                // Grupo 2: atalho de card e so
                // fallback. Com modelo disponivel
                // quem escreveu foi o modelo (card
                // como dado no prompt); a tela nao
                // troca a voz dele por template
                // depois do enrich. So resgata
                // quando a resposta e a falha
                // humana (modelo falhou/pausou) e o
                // card enriquecido agora confirma
                // opiniao/episodios.
                val respostaCard =
                    if (cleanText.isBlank() ||
                        cleanText.startsWith(
                            "Não consegui " +
                                "responder agora",
                        )
                    ) {
                        ReiRespostaCurta
                            .respostaOpiniaoEEpisodiosConfirmados(
                                question, cardsMensagem,
                            ) ?: ReiRespostaCurta
                            .respostaEpisodiosConfirmados(
                                question, cardsMensagem,
                            ) ?: ReiRespostaCurta
                            .respostaOpiniaoConfirmada(
                                question, cardsMensagem,
                            )
                    } else {
                        null
                    }
                respostaCard?.let { cleanText = it }
                val assistantMessage = ReiIaMessage(
                    id = UUID.randomUUID().toString(),
                    fromUser = false,
                    text = cleanText.take(
                        ReiIaHistoryWindow.MAX_TEXT,
                    ),
                    sourceLabel = reply.sourceLabel,
                    originLabel = reply.originLabel,
                    // pAE: teto cards tela — mesma
                    // verdade do Brain e do Store (8).
                    // Card pelado de ordinal/pilha ganha capa aqui, num
                    // ponto so; card com capa nao paga consulta.
                    cards = cardsMensagem,
                    chips = ReiRespostaCurta
                        .sugestoesContextuais(
                            question,
                            withUser.messages.takeLast(24),
                            cardsMensagem,
                            reply.chips,
                        )
                        .take(ReiIaHistoryWindow.MAX_CHIPS)
                        .map {
                            it.take(
                                ReiIaHistoryWindow.MAX_CHIP,
                            )
                        },
                    linkBoxes = ReiIaHistoryWindow
                        .capLinkBoxes(reply.linkBoxes),
                    memoryProposal = reply.memoryProposal,
                    acaoPreparada = reply.acaoPreparada,
                )
                // Confirmação/recusa por texto ("pode guardar"/"não guarda"):
                // salva ou descarta o fato e limpa a proposta pendente.
                if (myTurn != turnId) return@launch
                val resolvedFact = reply.memorySave ?: reply.memoryDismiss
                persist(
                    withUser.copy(
                        memories = when {
                            reply.memorySave != null ->
                                (withUser.memories + reply.memorySave).distinct()
                                    .takeLast(ReiIaStore.MAX_MEMORIES)
                            reply.memoryForget != null ->
                                withUser.memories - reply.memoryForget
                            else -> withUser.memories
                        },
                        // pA: screen proposta unica — proposta nova
                        // invalida as anteriores e resolver limpa TODAS
                        // (antiga empilhada nunca ressuscita, D11).
                        messages = (withUser.messages.map {
                            if (resolvedFact != null || reply.memoryProposal != null)
                                it.copy(memoryProposal = null) else it
                        } + assistantMessage)
                            .takeLast(ReiIaStore.MAX_MESSAGES),
                        context = session.context,
                    ),
                )
                // Resposta entregue: Rei feliz por alguns segundos
                // (erro/cancelamento não comemora).
                celebrating = true
                // Enrich/prefetch depois da
                // mensagem na tela (10852):
                // final + cards pretos ja
                // publicados; a capa de cada
                // card entra por patch
                // incremental assim que o
                // enrich dele termina, sem
                // esperar os outros nem
                // segurar o texto. Shikimori
                // so pelo gate unico da
                // pergunta do turno (QA B1:
                // fonte exclusiva, sem Kitsu
                // ou sem Shikimori barra).
                if (cardsMensagem.isNotEmpty()) {
                    prefetchJobs.forEach {
                        it.cancel()
                    }
                    val perguntaNormEnrich =
                        AiLibraryGateway.normalize(
                            question,
                        )
                    val permitirShikimori =
                        ReiFontes.shikimoriPermitido(
                            perguntaNormEnrich,
                        )
                    // Gates do resolvedor de
                    // placeholder derivados da
                    // pergunta (2026-12-28):
                    // fonte exclusiva/exclusao
                    // pelo nome fecha a perna
                    // correspondente da corrida.
                    val permitirAniListEnrich =
                        ReiFontes
                            .fallbackAniListPermitido(
                                perguntaNormEnrich,
                            )
                    val permitirKitsuEnrich =
                        ReiFontes
                            .fallbackKitsuPermitido(
                                perguntaNormEnrich,
                            )
                    val idiomaEnrich =
                        session.context.language
                            ?: "pt"
                    // Patch so na mesma conversa
                    // e na mesma mensagem (Grupo
                    // 3 E): turno novo nao
                    // descarta; troca/apagar de
                    // conversa no meio descarta o
                    // patch tardio em vez de
                    // sobrescrever estado novo
                    // com snapshot velho.
                    val conversaDoTurno =
                        withUser.activeConversationId
                    cardsMensagem.forEachIndexed {
                        indice, cardOriginal ->
                        scope.launch {
                            // Falha do patch nunca
                            // derruba a tela nem a
                            // resposta ja publicada;
                            // cancelamento continua
                            // cancelamento (QA B3).
                            try {
                                // Patch em duas etapas
                                // dentro do teto de 4s
                                // (QA/Juiz item 4):
                                // etapa 1 pode vestir
                                // capa com rating
                                // confirmado; se o
                                // card seguir
                                // placeholder com capa
                                // e sem id, a etapa 2
                                // resolve a identidade
                                // no tempo restante —
                                // identidade nao se
                                // perde atras da capa.
                                val deadlineEnrichMs =
                                    System
                                        .currentTimeMillis() +
                                        4_000L
                                var originalEtapa =
                                    cardOriginal
                                for (etapa in 1..2) {
                                val restanteMs =
                                    deadlineEnrichMs -
                                        System
                                            .currentTimeMillis()
                                if (restanteMs <= 0) {
                                    break
                                }
                                val enriched =
                                    withTimeoutOrNull(
                                        restanteMs,
                                    ) {
                                        gatewayForCardsDeferred
                                            .await()
                                            .enrichCards(
                                                listOf(
                                                    originalEtapa,
                                                ),
                                                idiomaEnrich,
                                                permitirShikimori,
                                                permitirAniListEnrich,
                                                permitirKitsuEnrich,
                                            )
                                    }?.firstOrNull()
                                        ?: break
                                if (enriched ==
                                    originalEtapa ||
                                    enriched.gone
                                ) {
                                    break
                                }
                                // Patch sem guarda de
                                // turno (Grupo 3 E):
                                // so conversa+mensagem
                                // mandam; turno novo nao
                                // descarta capa certa
                                // da mensagem antiga.
                                val current = state
                                    ?: break
                                if (current
                                        .activeConversationId !=
                                    conversaDoTurno
                                ) {
                                    break
                                }
                                // So campos de capa,
                                // e so se o card atual
                                // e o mesmo (titulo e
                                // ids iguais) e nao
                                // virou gone no meio:
                                // patch nao ressuscita
                                // card removido nem
                                // sobrescreve o resto
                                // do card (QA B3).
                                // Excecao placeholder
                                // resolvivel: o card
                                // preto resolvido entra
                                // inteiro (titulo/id/
                                // ano/nota/generos/
                                // capa), identidade
                                // pela mensagem+indice
                                // e guarda de conversa
                                // acima.
                                fun patchCard(
                                    list: List<ReiIaMessage>,
                                ) = list.map { message ->
                                    val atual =
                                        message.cards
                                            .getOrNull(
                                                indice,
                                            )
                                    if (message.id !=
                                        assistantMessage.id ||
                                        atual == null ||
                                        atual.gone ||
                                        atual.title !=
                                        originalEtapa.title ||
                                        atual.animeId !=
                                        originalEtapa.animeId ||
                                        atual.aniListId !=
                                        originalEtapa.aniListId
                                    ) {
                                        message
                                    } else {
                                        val cardsAtualizados =
                                            message.cards.mapIndexed {
                                                i, card ->
                                                if (i == indice) {
                                                    if (originalEtapa
                                                            .ehPlaceholderReiResolvivel()
                                                    ) {
                                                        enriched
                                                    } else {
                                                        card.copy(
                                                            coverPath =
                                                                enriched.coverPath,
                                                            coverUrl =
                                                                enriched.coverUrl,
                                                            coverUrls =
                                                                enriched.coverUrls,
                                                        )
                                                    }
                                                } else {
                                                    card
                                                }
                                            }
                                        // Grupo 2: enrich tardio
                                        // so resgata falha
                                        // humana com o card
                                        // confirmado; nunca
                                        // sobrescreve a voz
                                        // do modelo por
                                        // template de atalho.
                                        val textoCard =
                                            if (message.text
                                                    .isBlank() ||
                                                message.text
                                                    .startsWith(
                                                        "Não " +
                                                            "consegui " +
                                                            "responder " +
                                                            "agora",
                                                    )
                                            ) {
                                                ReiRespostaCurta
                                                    .respostaOpiniaoEEpisodiosConfirmados(
                                                        question,
                                                        cardsAtualizados,
                                                    )
                                                    ?: ReiRespostaCurta
                                                        .respostaEpisodiosConfirmados(
                                                            question,
                                                            cardsAtualizados,
                                                        )
                                                    ?: ReiRespostaCurta
                                                        .respostaOpiniaoConfirmada(
                                                            question,
                                                            cardsAtualizados,
                                                        )
                                            } else {
                                                null
                                            }
                                        message.copy(
                                            cards = cardsAtualizados,
                                            text = textoCard
                                                ?: message.text,
                                        )
                                    }
                                }
                                // Reler o state antes
                                // de persistir: patch
                                // tardio nao sobrescreve
                                // estado novo com
                                // snapshot velho.
                                val atualState = state
                                    ?: break
                                if (atualState
                                        .activeConversationId !=
                                    conversaDoTurno
                                ) {
                                    break
                                }
                                val patchedMessages =
                                    patchCard(
                                        atualState.messages,
                                    )
                                if (patchedMessages ==
                                    atualState.messages
                                ) {
                                    break
                                }
                                scope.launch {
                                    prefetchReiCapas(
                                        context
                                            .applicationContext,
                                        listOf(enriched),
                                    )
                                }
                                persist(
                                    atualState.copy(
                                        messages =
                                            patchedMessages,
                                        conversations =
                                            atualState
                                                .conversations
                                                .map { conv ->
                                                    if (conv.id ==
                                                        conversaDoTurno &&
                                                        !conv.truncated
                                                    ) {
                                                        conv.copy(
                                                            messages =
                                                                patchCard(
                                                                    conv.messages,
                                                                ),
                                                        )
                                                    } else {
                                                        conv
                                                    }
                                                },
                                    ),
                                )
                                if (!enriched
                                        .ehPlaceholderReiResolvivel() ||
                                    (enriched.coverUrl ==
                                        null &&
                                        enriched.coverUrls
                                            .isEmpty())
                                ) {
                                    break
                                }
                                originalEtapa = enriched
                                }
                            } catch (
                                cancelled:
                                CancellationException,
                            ) {
                                throw cancelled
                            } catch (e: Exception) {
                                Log.w(
                                    "ReiIa",
                                    "patch capa falhou: " +
                                        e.javaClass
                                            .simpleName,
                                )
                            } catch (
                                _: OutOfMemoryError,
                            ) {
                                Log.w(
                                    "ReiIa",
                                    "patch capa sem memoria",
                                )
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                if (myTurn != turnId) throw cancelled
                val interrupted = ReiIaMessage(
                    id = UUID.randomUUID().toString(),
                    fromUser = false,
                    text = "Resposta interrompida.",
                )
                persist(withUser.copy(messages = withUser.messages + interrupted))
                throw cancelled
            } catch (e: Exception) {
                // pAJ: screen streak — log classe/msg
                // (tag ReiIa, sem texto do usuario),
                // streak de verdade e pendencia so
                // executavel, igual a borda do Brain.
                Log.e(
                    "ReiIa",
                    "screen crash " +
                        e.javaClass.simpleName + ": " +
                        (e.message ?: ""),
                )
                var streak = 0
                for (m in withUser.messages.asReversed()) {
                    if (m.fromUser) continue
                    if (m.text.startsWith("Travei")) {
                        streak++
                    } else break
                }
                // pAN: screen fallback nunca
                // identico — sobe ate o texto
                // mudar, igual a borda do Brain.
                val pANLastScreen = withUser.messages
                    .asReversed()
                    .firstOrNull { !it.fromUser }?.text
                    ?.trim()
                while (pANLastScreen != null &&
                    ReiIaBrain.pAKCrashText(streak) ==
                    pANLastScreen
                ) streak++
                // pAK: screen executavel fonte
                // unica normalizada (acento ok).
                val executavel =
                    ReiIaBrain.pAKExecutablePending(
                        question,
                    )
                session = session.copy(
                    context = session.context.copy(
                        pendingRequest = if (
                            streak == 0 && executavel
                        ) question else null,
                        fallbackStreak = streak + 1,
                    ),
                )
                val failed = ReiIaMessage(
                    id = UUID.randomUUID().toString(),
                    fromUser = false,
                    // pAK: screen streak fonte
                    // unica sem teto, igual Brain.
                    text = ReiIaBrain.pAKCrashText(
                        streak,
                    ),
                )
                persist(
                    withUser.copy(
                        messages = withUser.messages +
                            failed,
                        context = session.context,
                    ),
                )
            } catch (e: StackOverflowError) {
                // pAJ: screen SO igual Exception —
                // log, streak, pendencia e texto
                // variado; nunca repete o mesmo.
                Log.e(
                    "ReiIa",
                    "screen crash " +
                        "StackOverflowError: " +
                        (e.message ?: ""),
                )
                var streak = 0
                for (m in withUser.messages.asReversed()) {
                    if (m.fromUser) continue
                    if (m.text.startsWith("Travei")) {
                        streak++
                    } else break
                }
                // pAN: screen fallback nunca
                // identico — sobe ate o texto
                // mudar, igual a borda do Brain.
                val pANLastScreen = withUser.messages
                    .asReversed()
                    .firstOrNull { !it.fromUser }?.text
                    ?.trim()
                while (pANLastScreen != null &&
                    ReiIaBrain.pAKCrashText(streak) ==
                    pANLastScreen
                ) streak++
                // pAK: screen executavel fonte
                // unica normalizada (acento ok).
                val executavel =
                    ReiIaBrain.pAKExecutablePending(
                        question,
                    )
                session = session.copy(
                    context = session.context.copy(
                        pendingRequest = if (
                            streak == 0 && executavel
                        ) question else null,
                        fallbackStreak = streak + 1,
                    ),
                )
                val failed = ReiIaMessage(
                    id = UUID.randomUUID().toString(),
                    fromUser = false,
                    // pAK: screen streak fonte
                    // unica sem teto, igual Brain.
                    text = ReiIaBrain.pAKCrashText(
                        streak,
                    ),
                )
                persist(
                    withUser.copy(
                        messages = withUser.messages +
                            failed,
                        context = session.context,
                    ),
                )
            } finally {
                // Resposta, erro ou interrupcao: nunca deixar
                // pensando/stop presos apos o turno terminar.
                // Turno cancelado/antigo nao apaga o estado do novo.
                if (myTurn == turnId) {
                    busy = false
                    thinkingLong = false
                    searching = false
                    parcialRei = ""
                    job = null
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalTextStyle provides TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
    ) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        ReiIaHeader(
            navController = navController,
            busy = busy,
            thinkingLong = thinkingLong,
            searchShown = searchShown,
            celebrating = celebrating,
            showMenu = showMenu,
            onShowMenuChange = { showMenu = it },
            onNewConversation = { newConversation() },
            onShowHistory = { showHistory = true },
            onExportConversation = {
                // Exportar conversa (ideia do Reinan): arquivo markdown
                // completo + compartilhamento do Android, p/ ele mandar
                // perguntas/respostas p/ Rem conferir. Nada é apagado.
                val now = System.currentTimeMillis()
                val md = ReiExportConversa.markdown(
                    messages, BuildConfig.VERSION_CODE, now,
                )
                val html = ReiExportConversa.html(
                    messages, BuildConfig.VERSION_CODE, now,
                )
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/html"
                    putExtra(Intent.EXTRA_SUBJECT, "Conversa com o Rei")
                }
                scope.launch {
                    runCatching {
                        val uri = withContext(Dispatchers.IO) {
                            val dir = java.io.File(context.cacheDir, "rei_export")
                                .apply { mkdirs() }
                            val file = java.io.File(dir, ReiExportConversa.fileNameHtml(now))
                            file.writeText(html)
                            androidx.core.content.FileProvider.getUriForFile(
                                context,
                                context.packageName + ".videoexports",
                                file,
                            )
                        }
                        send.putExtra(Intent.EXTRA_STREAM, uri)
                        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }.onFailure {
                        send.putExtra(Intent.EXTRA_TEXT, md)
                    }
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(send, "Exportar conversa"),
                        )
                    }
                }
            },
            onConfirmDeleteConversation = { confirmDeleteConversation = true },
            onConfirmClearMemories = { confirmClearMemories = true },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))

        if (state == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }
        val current = state!!

        ReiIaMessageList(
            navController = navController,
            state = state,
            messages = messages,
            window = window,
            listState = listState,
            busy = busy,
            parcialRei = parcialRei,
            thinkingLong = thinkingLong,
            searchShown = searchShown,
            celebrating = celebrating,
            onExpandWindow = {
                windowState =
                    activeConversationId to
                        ReiIaHistoryWindow.expanded(
                            visibleCount,
                            window.totalDistinct,
                        )
            },
            onPersist = { persist(it) },
            // Chip de sugestao tocado entra como pergunta
            // digitada: mesmo send() do campo.
            onSendChip = { chip -> send(chip) },
        )

        ReiIaInputBar(
            draft = draft,
            busy = busy,
            onDraftChange = { draft = it },
            onCancel = {
                // Interromper funciona na hora mesmo se o cerebro/
                // rede estiver preso em chamada nao cancelavel:
                // invalida o turno, limpa pensando e cancela o job.
                // A resposta tardia desse turno e descartada.
                turnId += 1
                job?.cancel()
                job = null
                parcialRei = ""
                busy = false
                thinkingLong = false
                searching = false
                state?.let { cur ->
                    persist(cur.copy(messages = (cur.messages + ReiIaMessage(
                        id = UUID.randomUUID().toString(),
                        fromUser = false,
                        text = "Resposta interrompida.",
                    )).takeLast(ReiIaStore.MAX_MESSAGES)))
                }
            },
            onSend = { send(draft) },
        )
    }

    ReiIaHistoryAndDialogs(
        showHistory = showHistory,
        state = state,
        archived = { archived(it) },
        historyQuery = historyQuery,
        onHistoryQueryChange = { historyQuery = it },
        historyDeleteTarget = historyDeleteTarget,
        onHistoryDeleteTargetChange = { historyDeleteTarget = it },
        confirmDeleteConversation = confirmDeleteConversation,
        onConfirmDeleteConversationChange = { confirmDeleteConversation = it },
        confirmClearMemories = confirmClearMemories,
        onConfirmClearMemoriesChange = { confirmClearMemories = it },
        onCloseHistory = { showHistory = false },
        onNewConversation = { newConversation() },
        onOpenConversation = { openConversation(it) },
        onDeleteHistoryConversation = { deleteHistoryConversation(it) },
        onDeleteConversation = { deleteConversation() },
        onPersist = { persist(it) },
    )
    }
}

/** Foto redonda do Rei (a que o Reinan enviou), sem deformar. */
@Composable
private fun ReiAvatar(size: androidx.compose.ui.unit.Dp) {
    Image(
        painter = painterResource(R.drawable.rei_mascote),
        contentDescription = null,
        modifier = Modifier.size(size).clip(CircleShape),
        contentScale = ContentScale.Crop,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageBubble(
    message: ReiIaMessage,
    animateAvatar: Boolean = false,
    avatarState: ReiAvatarState = ReiAvatarState.PARADO,
    onConfirmMemory: (String) -> Unit,
    onDismissMemory: () -> Unit,
    onConfirmAction: (ReiAcaoPreparada) -> Unit = {},
    onDismissAction: () -> Unit = {},
    onOpenCard: (AiAnimeCard) -> Unit = {},
    onOpenLinkBox: (ReiLinkBox) -> Unit = {},
    // Chips so na ultima resposta do Rei e com ele livre:
    // chip antigo nao reenvia pedido fora de contexto.
    showChips: Boolean = false,
    onSendChip: (String) -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = if (message.fromUser) MaterialTheme.colorScheme.primary
            else androidx.compose.ui.graphics.Color.Transparent,
            contentColor = if (message.fromUser) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(20.dp),
            // Layout conversa adaptado: Rei texto largo sem bolha, usuario bolha a direita.
            // Balão limpo estilo chat: sem borda/quadrado, largura
            // acompanhando o texto (cards de capa usam quase toda a largura).
            modifier = Modifier
                .widthIn(max = if (message.fromUser) 320.dp else 640.dp)
                .then(
                    when {
                        // Balão do Rei ocupa quase toda a largura restante
                        // (mockup); cards de capa idem.
                        !message.fromUser -> Modifier.weight(1f)
                        else -> Modifier
                    },
                )
        ) {
            Column(
                Modifier.padding(horizontal = if (message.fromUser) 14.dp else 4.dp, vertical = if (message.fromUser) 10.dp else 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SelectionContainer {
                    Text(
                        remember(message.text) { boldText(message.text) },
                        style = ReiAnixTokens.TypographyTokens.body.copy(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
                    )
                }
                if (message.cards.isNotEmpty()) {
                    // Toda lista de animes (biblioteca, favoritos, histórico,
                    // busca local e AniList): fileira horizontal de capas
                    // grandes com título embaixo, estilo Rei, sem caixa.
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(message.cards.take(REI_MAX_CARDS)) { card -> PosterCard(card) { onOpenCard(card) } }
                    }
                }
                if (message.linkBoxes.isNotEmpty()) {
                    // Aba interna (frente 5/10): card proprio pequeno;
                    // clique sobe pra lista, que navega dentro do app
                    // (fallback externo so sem kind/id valido).
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReiIaHistoryWindow.capLinkBoxes(
                            message.linkBoxes,
                        ).forEach { box ->
                            ReiLinkBoxCard(box) { onOpenLinkBox(it) }
                        }
                    }
                }
                if (showChips && message.chips.isNotEmpty()) {
                    // Chips de sugestao da resposta (bug real
                    // 10634: eram guardados em chips =
                    // reply.chips e nunca desenhados). Pequenos
                    // estilo Nyx; tocar envia o texto do chip
                    // pelo mesmo send() da pergunta digitada,
                    // nada executa sozinho ao responder.
                    FlowRow(
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp),
                        verticalArrangement =
                            Arrangement.spacedBy(8.dp),
                    ) {
                        message.chips
                            .take(ReiIaHistoryWindow.MAX_CHIPS)
                            .forEach { chip ->
                                SuggestionChip(
                                    onClick = {
                                        onSendChip(chip)
                                    },
                                    label = {
                                        Text(
                                            chip,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow =
                                                TextOverflow
                                                    .Ellipsis,
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(
                                            min = 32.dp,
                                            max = 40.dp,
                                        ),
                                )
                            }
                    }
                }
                message.acaoPreparada?.let { acao ->
                    Row(horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm)) {
                        TextButton(onClick = { onConfirmAction(acao) }) {
                            Text(
                                if (acao.favoritar) {
                                    "Confirmar favoritar"
                                } else {
                                    "Confirmar tirar dos favoritos"
                                },
                            )
                        }
                        TextButton(onClick = onDismissAction) {
                            Text("Cancelar")
                        }
                    }
                }
                message.memoryProposal?.let { fact ->
                    Row(horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm)) {
                        TextButton(onClick = { onConfirmMemory(fact) }) {
                            Text(stringResource(R.string.reiia_memory_confirm))
                        }
                        TextButton(onClick = onDismissMemory) {
                            Text(stringResource(R.string.reiia_memory_dismiss))
                        }
                    }
                }
            }
        }
    }
}


/** Capa grande da fileira: tocar abre os detalhes (leitura). */
@Composable
private fun PosterCard(card: AiAnimeCard, onClick: () -> Unit = {}) {
    Column(
        Modifier.width(150.dp)
            .clickable { onClick() }
            .semantics { contentDescription = card.title },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(width = 150.dp, height = 216.dp)
                .clip(RoundedCornerShape(14.dp))
                // Card preto enquanto a capa nao
                // chega (Reinan 2026-12-28): a
                // resposta aparece sem esperar a
                // capa; achou no AniList, Kitsu
                // ou Shikimori, a capa entra
                // sozinha por cima do preto.
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            ReiCoverImage(card, Modifier.fillMaxSize())
        }
        Text(
            card.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = listOfNotNull(card.year?.toString(), card.scoreLabel)
            .joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(
                meta,
                style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        card.progressFraction?.let { progress -> ReiAnixProgressIndicator(progress = progress) }
        card.detail?.substringBefore("\n")?.takeIf { it.isNotBlank() }?.let { detail ->
            Text(
                detail,
                style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Markdown renderizado na tela (QA
 * 2026-12-27): **negrito** pareado na mesma
 * linha, *italico* e _italico_, `codigo` e
 * bloco ```, [texto](url) e URL solta
 * clicaveis, titulos (#) em negrito e
 * listas (- ) com marcador. Marcador sem
 * par na linha fica texto comum, nunca
 * pareia com outra linha.
 */
private fun boldText(rawInput: String): AnnotatedString {
    val linhas = rawInput.lines()
    return buildAnnotatedString {
        var emBlocoCodigo = false
        linhas.forEachIndexed { idx, linhaBruta ->
            if (idx > 0) append("\n")
            val t = linhaBruta.trimStart()
            if (t.startsWith("```")) {
                emBlocoCodigo = !emBlocoCodigo
                return@forEachIndexed
            }
            if (emBlocoCodigo) {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                    ),
                ) { append(linhaBruta) }
                return@forEachIndexed
            }
            val linha = when {
                t.startsWith("### ") ->
                    "**" + t.removePrefix("### ") + "**"
                t.startsWith("## ") ->
                    "**" + t.removePrefix("## ") + "**"
                t.startsWith("# ") ->
                    "**" + t.removePrefix("# ") + "**"
                t.startsWith("- ") ->
                    "• " + t.removePrefix("- ")
                t.startsWith("* ") ->
                    "• " + t.removePrefix("* ")
                else -> linhaBruta
            }
            appendMarkdownLinha(linha)
        }
    }
}

private fun androidx.compose.ui.text
    .AnnotatedString.Builder
    .appendMarkdownLinha(linha: String) {
    var i = 0
    fun estiloLink() = TextLinkStyles(
        style = SpanStyle(
            textDecoration =
                TextDecoration.Underline,
        ),
    )
    while (i < linha.length) {
        when {
            // `codigo` inline, conteudo literal.
            linha[i] == '`' -> {
                val fim = linha.indexOf('`', i + 1)
                if (fim > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily =
                                FontFamily.Monospace,
                        ),
                    ) {
                        append(
                            linha.substring(i + 1, fim),
                        )
                    }
                    i = fim + 1
                } else {
                    append(linha[i]); i++
                }
            }
            // [texto](url) clicavel.
            linha[i] == '[' -> {
                val fecha = linha.indexOf("](", i)
                val fimUrl = if (fecha > i) {
                    linha.indexOf(')', fecha + 2)
                } else {
                    -1
                }
                val url = if (fimUrl > fecha) {
                    linha.substring(fecha + 2, fimUrl)
                        .trim()
                } else {
                    ""
                }
                if (fecha > i + 1 && fimUrl > fecha &&
                    (url.startsWith("https://") ||
                        url.startsWith("http://"))
                ) {
                    withLink(
                        LinkAnnotation.Url(
                            url, estiloLink(),
                        ),
                    ) {
                        append(
                            linha.substring(
                                i + 1, fecha,
                            ),
                        )
                    }
                    i = fimUrl + 1
                } else {
                    append(linha[i]); i++
                }
            }
            // **negrito** pareado na mesma linha.
            linha.startsWith("**", i) -> {
                val fim = linha.indexOf("**", i + 2)
                if (fim > i + 2) {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                        ),
                    ) {
                        appendMarkdownLinha(
                            linha.substring(i + 2, fim),
                        )
                    }
                    i = fim + 2
                } else {
                    // Sem par: marcador sai, texto fica.
                    i += 2
                }
            }
            // *italico* ou _italico_ na mesma linha.
            (linha[i] == '*' || linha[i] == '_') &&
                i + 1 < linha.length &&
                !linha[i + 1].isWhitespace() -> {
                val marca = linha[i]
                val fim = linha.indexOf(marca, i + 1)
                if (fim > i + 1 &&
                    !linha[fim - 1].isWhitespace()
                ) {
                    withStyle(
                        SpanStyle(
                            fontStyle = FontStyle.Italic,
                        ),
                    ) {
                        append(
                            linha.substring(i + 1, fim),
                        )
                    }
                    i = fim + 1
                } else {
                    append(linha[i]); i++
                }
            }
            // URL solta clicavel.
            linha.startsWith("https://", i) ||
                linha.startsWith("http://", i) -> {
                var fim = i
                while (fim < linha.length &&
                    !linha[fim].isWhitespace() &&
                    linha[fim] !in ")]}>"
                ) fim++
                val url = linha.substring(i, fim)
                    .trimEnd('.', ',', ';', ':')
                withLink(
                    LinkAnnotation.Url(
                        url, estiloLink(),
                    ),
                ) { append(url) }
                i += url.length
            }
            else -> {
                append(linha[i]); i++
            }
        }
    }
}

// --- Quebra anti-VerifyError (bugreport A15 2026-12-24) ---
// ReiIaRoute era um composable de ~1400 linhas; o R8 inlineava
// tudo num metodo so (>255 registradores, v306) e o ART do
// Android 16 rejeitava a classe ao abrir o Rei (VerifyError).
// Cabecalho, entrada, historico e dialogos vivem em composables
// proprios e a regra keep em proguard-native-player.pro impede
// o R8 de fundir tudo de volta. Interface identica.

@Composable
private fun ReiIaHeader(
    navController: NavHostController,
    busy: Boolean,
    thinkingLong: Boolean,
    searchShown: Boolean,
    celebrating: Boolean,
    showMenu: Boolean,
    onShowMenuChange: (Boolean) -> Unit,
    onNewConversation: () -> Unit,
    onShowHistory: () -> Unit,
    onExportConversation: () -> Unit,
    onConfirmDeleteConversation: () -> Unit,
    onConfirmClearMemories: () -> Unit,
) {
    // Cabeçalho à esquerda, estilo CloudStream organizado (mockup do
    // Reinan): voltar, foto redonda do Rei, nome + subtítulo ao lado,
    // ⋮ à direita e divisória fina embaixo. Sem barra colorida.
    Row(
        Modifier.fillMaxWidth()
            // safeDrawing inclui o recorte da câmera (furo no topo do
            // Galaxy A15); statusBarsPadding sozinho deixava o topo
            // por cima da câmera.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .padding(
                start = ReiAnixTokens.Spacing.xs,
                end = ReiAnixTokens.Spacing.xs,
                top = ReiAnixTokens.Spacing.sm,
                bottom = ReiAnixTokens.Spacing.sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = {
            if (navController.currentDestination?.route ==
                ReiAnixRoutes.REI_IA
            ) navController.popBackStack()
        }) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.ui_back),
            )
        }
        // Mesmo círculo de 46dp do mockup; a foto vira animação por
        // estado (parado/pensando/procurando/feliz), com a foto de
        // fallback e respeito a reduzir movimento do sistema.
        ReiAnimatedAvatar(
            state = reiAvatarState(
                busy = busy,
                searching = searchShown,
                celebrating = celebrating,
            ),
            animate = com.reianix.reianix_local.ui.motion
                .ReiAnixMotionPolicy.systemAnimationsEnabled(),
            modifier = Modifier.size(46.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                stringResource(R.string.reiia_title),
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.SansSerif, fontSize = 17.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                // Marcador discreto de build (run do CI =
                // versionCode): prova qual APK foi testado.
                (if (busy && thinkingLong) stringResource(R.string.reiia_thinking_more)
                else if (busy) stringResource(R.string.reiia_consulting)
                else stringResource(R.string.reiia_subtitle)) +
                    " · build " + BuildConfig.VERSION_CODE,
                style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(
                onClick = { onShowMenuChange(true) },
                modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget),
            ) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.reiia_options))
            }
            // Menu flutuante arredondado no canto superior direito,
            // na cor do menu do player de vídeo, ícone + texto,
            // apagar em vermelho no fim (prints do Reinan).
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { onShowMenuChange(false) },
                shape = ReiPanelShape,
                containerColor = ReiPanelColor,
                tonalElevation = 0.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.widthIn(min = 260.dp),
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.reiia_new_conversation),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 16.sp,
                            color = ReiPanelTextColor,
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = ReiPanelTextColor)
                    },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    onClick = { onShowMenuChange(false); onNewConversation() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.reiia_conversation_history),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 16.sp,
                            color = ReiPanelTextColor,
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.History, contentDescription = null, tint = ReiPanelTextColor)
                    },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    onClick = { onShowMenuChange(false); onShowHistory() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.reiia_export_conversation),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 16.sp,
                            color = ReiPanelTextColor,
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = ReiPanelTextColor)
                    },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    onClick = { onShowMenuChange(false); onExportConversation() },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    color = ReiPanelTextColor.copy(alpha = 0.14f),
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.reiia_delete_conversation),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 16.sp,
                            color = ReiPanelDeleteColor,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = ReiPanelDeleteColor,
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    onClick = { onShowMenuChange(false); onConfirmDeleteConversation() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.reiia_delete_memory),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 16.sp,
                            color = ReiPanelDeleteColor,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = ReiPanelDeleteColor,
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    onClick = { onShowMenuChange(false); onConfirmClearMemories() },
                )
            }
        }
    }
}

@Composable
private fun ReiIaInputBar(
    draft: String,
    busy: Boolean,
    onDraftChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSend: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(ReiAnixTokens.Spacing.md),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { onDraftChange(it.take(1000)) },
                modifier = Modifier.weight(1f).heightIn(max = 140.dp),
                placeholder = {
                    Text(
                        stringResource(R.string.reiia_placeholder),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 16.sp,
                    )
                },
                textStyle = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
                maxLines = 5,
                shape = RoundedCornerShape(26.dp),
            )
            IconButton(
                onClick = {
                    if (busy) onCancel() else onSend()
                },
                enabled = busy || draft.isNotBlank(),
                modifier = Modifier
                    .size(ReiAnixTokens.Dimensions.touchTarget)
                    .clip(CircleShape)
                    .background(
                        if (busy || draft.isNotBlank()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
            ) {
                Icon(
                    if (busy) Icons.Filled.Stop else Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(
                        if (busy) R.string.reiia_stop else R.string.reiia_send,
                    ),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun ReiIaHistoryAndDialogs(
    showHistory: Boolean,
    state: ReiIaState?,
    archived: (ReiIaState) -> List<ReiConversation>,
    historyQuery: String,
    onHistoryQueryChange: (String) -> Unit,
    historyDeleteTarget: ReiConversation?,
    onHistoryDeleteTargetChange: (ReiConversation?) -> Unit,
    confirmDeleteConversation: Boolean,
    onConfirmDeleteConversationChange: (Boolean) -> Unit,
    confirmClearMemories: Boolean,
    onConfirmClearMemoriesChange: (Boolean) -> Unit,
    onCloseHistory: () -> Unit,
    onNewConversation: () -> Unit,
    onOpenConversation: (ReiConversation) -> Unit,
    onDeleteHistoryConversation: (ReiConversation) -> Unit,
    onDeleteConversation: () -> Unit,
    onPersist: (ReiIaState) -> Unit,
) {
if (showHistory) {
    val current = state
    if (current != null) {
        val all = (if (current.messages.isEmpty()) current.conversations else archived(current))
            .sortedByDescending { it.updatedAtMs }
        val todayLabel = stringResource(R.string.reiia_history_today)
        val yesterdayLabel = stringResource(R.string.reiia_history_yesterday)
        val earlierLabel = stringResource(R.string.reiia_history_earlier)
        val untitled = stringResource(R.string.reiia_untitled_conversation)
        val linkLabel = stringResource(R.string.reiia_shared_link)
        val query = historyQuery.trim()
        val filtered = if (query.isBlank()) all else all.filter { conversation ->
            val title = reiConversationTitle(
                conversation.messages.firstOrNull { it.fromUser }?.text, untitled, linkLabel,
            )
            val preview = reiConversationPreview(conversation.messages.lastOrNull()?.text)
            title.contains(query, ignoreCase = true) ||
                preview.contains(query, ignoreCase = true)
        }
        // Histórico estilo ChatGPT: painel limpo lá em cima, à direita,
        // como uma extensão interativa do menu ⋮ — busca, nova conversa
        // e lista simples agrupada (Hoje/Ontem/Anteriores), na cor do
        // menu do player de vídeo.
        Dialog(
            onDismissRequest = { onCloseHistory() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier.fillMaxSize()
                    .clickable { onCloseHistory() }
                    .padding(horizontal = 12.dp)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .padding(top = 64.dp, bottom = 24.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {},
                    shape = ReiHistoryShape,
                    color = ReiPanelColor,
                    tonalElevation = 0.dp,
                    shadowElevation = 16.dp,
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.reiia_conversation_history),
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ReiPanelTextColor,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    onCloseHistory()
                                    onNewConversation()
                                },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = stringResource(
                                        R.string.reiia_new_conversation,
                                    ),
                                    tint = ReiPanelTextColor,
                                )
                            }
                            IconButton(
                                onClick = { onCloseHistory() },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.reiia_close),
                                    tint = ReiPanelSecondaryColor,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = historyQuery,
                            onValueChange = { onHistoryQueryChange(it) },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    stringResource(R.string.reiia_history_search),
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 14.sp,
                                    color = ReiPanelSecondaryColor,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = ReiPanelSecondaryColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            textStyle = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 15.sp,
                                color = ReiPanelTextColor,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ReiHistoryCardColor,
                                unfocusedContainerColor = ReiHistoryCardColor,
                                focusedBorderColor = ReiPanelTextColor.copy(alpha = 0.25f),
                                unfocusedBorderColor = Color.Transparent,
                                cursorColor = ReiPanelTextColor,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        if (filtered.isEmpty()) {
                            Text(
                                stringResource(
                                    if (all.isEmpty()) R.string.reiia_no_conversations
                                    else R.string.reiia_history_no_results,
                                ),
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 14.sp,
                                color = ReiPanelSecondaryColor,
                                modifier = Modifier.padding(vertical = 18.dp),
                            )
                        } else {
                            LazyColumn(
                                Modifier.heightIn(max = 440.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                var lastGroup = -1
                                filtered.forEach { conversation ->
                                    val group = reiHistoryGroup(conversation.updatedAtMs)
                                    if (group != lastGroup) {
                                        lastGroup = group
                                        item(key = "group-$group") {
                                            Text(
                                                when (group) {
                                                    0 -> todayLabel
                                                    1 -> yesterdayLabel
                                                    else -> earlierLabel
                                                },
                                                fontFamily = FontFamily.SansSerif,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ReiPanelSecondaryColor,
                                                modifier = Modifier.padding(
                                                    top = 12.dp, bottom = 4.dp, start = 10.dp,
                                                ),
                                            )
                                        }
                                    }
                                    item(key = conversation.id) {
                                        val isCurrent =
                                            conversation.id == current.activeConversationId
                                        val title = reiConversationTitle(
                                            conversation.messages
                                                .firstOrNull { it.fromUser }?.text,
                                            untitled, linkLabel,
                                        )
                                        val preview = reiConversationPreview(
                                            conversation.messages.lastOrNull()?.text,
                                        )
                                        val dateLabel = reiHistoryDateLabel(
                                            conversation.updatedAtMs,
                                            todayLabel.lowercase(),
                                            yesterdayLabel.lowercase(),
                                        )
                                        Row(
                                            Modifier.fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isCurrent)
                                                        ReiPanelAccentColor.copy(alpha = 0.16f)
                                                    else Color.Transparent,
                                                )
                                                .clickable {
                                                    onCloseHistory()
                                                    onOpenConversation(conversation)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(
                                                Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(1.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment =
                                                        Alignment.CenterVertically,
                                                    horizontalArrangement =
                                                        Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Text(
                                                        title,
                                                        fontFamily = FontFamily.SansSerif,
                                                        fontSize = 15.sp,
                                                        fontWeight = if (isCurrent)
                                                            FontWeight.SemiBold
                                                        else FontWeight.Normal,
                                                        color = ReiPanelTextColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false),
                                                    )
                                                    if (isCurrent) {
                                                        Text(
                                                            stringResource(
                                                                R.string.reiia_history_current,
                                                            ),
                                                            fontFamily = FontFamily.SansSerif,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = ReiPanelAccentColor,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(50))
                                                                .background(
                                                                    ReiPanelAccentColor
                                                                        .copy(alpha = 0.20f),
                                                                )
                                                                .padding(
                                                                    horizontal = 8.dp,
                                                                    vertical = 2.dp,
                                                                ),
                                                        )
                                                    }
                                                }
                                                Text(
                                                    listOf(
                                                        preview.takeIf { it != title }.orEmpty(),
                                                        dateLabel,
                                                        stringResource(
                                                            R.string.reiia_history_messages,
                                                            conversation.effectiveMessageCount,
                                                        ),
                                                    ).filter { it.isNotBlank() }
                                                        .joinToString(" · "),
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontSize = 12.sp,
                                                    color = ReiPanelSecondaryColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(
                                                onClick = { onHistoryDeleteTargetChange(conversation) },
                                                modifier = Modifier.size(38.dp),
                                            ) {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = stringResource(
                                                        R.string.reiia_delete_conversation,
                                                    ),
                                                    tint = ReiPanelSecondaryColor,
                                                    modifier = Modifier.size(19.dp),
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
}

historyDeleteTarget?.let { target ->
    AlertDialog(
        onDismissRequest = { onHistoryDeleteTargetChange(null) },
        shape = ReiHistoryShape,
        containerColor = ReiPanelColor,
        tonalElevation = 0.dp,
        title = {
            Text(
                stringResource(R.string.reiia_delete_conversation),
                fontFamily = FontFamily.SansSerif,
                color = ReiPanelTextColor,
            )
        },
        text = {
            Text(
                stringResource(R.string.reiia_delete_conversation_body),
                fontFamily = FontFamily.SansSerif,
                color = ReiPanelSecondaryColor,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onHistoryDeleteTargetChange(null)
                onDeleteHistoryConversation(target)
            }) {
                Text(
                    stringResource(R.string.reiia_clear),
                    fontFamily = FontFamily.SansSerif,
                    color = ReiPanelDeleteColor,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { onHistoryDeleteTargetChange(null) }) {
                Text(
                    stringResource(R.string.reiia_cancel),
                    fontFamily = FontFamily.SansSerif,
                    color = ReiPanelTextColor,
                )
            }
        },
    )
}

if (confirmDeleteConversation) {
    AlertDialog(
        onDismissRequest = { onConfirmDeleteConversationChange(false) },
        title = { Text(stringResource(R.string.reiia_delete_conversation)) },
        text = { Text(stringResource(R.string.reiia_delete_conversation_body)) },
        confirmButton = {
            TextButton(onClick = {
                onConfirmDeleteConversationChange(false)
                onDeleteConversation()
            }) { Text(stringResource(R.string.reiia_clear)) }
        },
        dismissButton = {
            TextButton(onClick = { onConfirmDeleteConversationChange(false) }) {
                Text(stringResource(R.string.reiia_cancel))
            }
        },
    )
}

if (confirmClearMemories) {
    AlertDialog(
        onDismissRequest = { onConfirmClearMemoriesChange(false) },
        title = { Text(stringResource(R.string.reiia_delete_memory)) },
        text = { Text(stringResource(R.string.reiia_delete_memories_body)) },
        confirmButton = {
            TextButton(onClick = {
                onConfirmClearMemoriesChange(false)
                state?.let {
                    onPersist(
                        it.copy(
                            memories = emptyList(),
                            messages = it.messages.map { m -> m.copy(memoryProposal = null) },
                            // Proposta antiga em conversa arquivada não
                            // ressuscita o fato pelo botão Guardar.
                            conversations = it.conversations.map { c ->
                                c.copy(messages = c.messages.map { m ->
                                    m.copy(memoryProposal = null)
                                })
                            },
                        ),
                    )
                }
            }) { Text(stringResource(R.string.reiia_clear)) }
        },
        dismissButton = {
            TextButton(onClick = { onConfirmClearMemoriesChange(false) }) {
                Text(stringResource(R.string.reiia_cancel))
            }
        },
    )
}
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ReiIaMessageList(
    navController: NavHostController,
    state: ReiIaState?,
    messages: List<ReiIaMessage>,
    window: ReiIaHistoryWindow.Window,
    listState: androidx.compose.foundation.lazy.LazyListState,
    busy: Boolean,
    parcialRei: String,
    thinkingLong: Boolean,
    searchShown: Boolean,
    celebrating: Boolean,
    onExpandWindow: () -> Unit,
    onPersist: (ReiIaState) -> Unit,
    onSendChip: (String) -> Unit,
) {
    val linkBoxContext = LocalContext.current
    val actionScope = rememberCoroutineScope()
    val lastAssistantId = remember(messages) {
        messages.lastOrNull { !it.fromUser }?.id
    }
    val lastMessageId = remember(messages) {
        messages.lastOrNull()?.id
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = ReiAnixTokens.Spacing.screen,
            vertical = ReiAnixTokens.Spacing.md,
        ),
        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
    ) {
        if (messages.isEmpty()) {
            // Abertura do mockup: avatarzinho do Rei à esquerda do
            // balão cinza, rodapé "Rei · agora" dentro do balão.
            // Sugestões ficam acima do campo, só neste começo.
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                ) {
                    Surface(
                        color = androidx.compose.ui.graphics.Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            Modifier.padding(
                                horizontal = 14.dp,
                                vertical = ReiAnixTokens.Spacing.md,
                            ),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                stringResource(R.string.reiia_empty_body),
                                style = ReiAnixTokens.TypographyTokens.body.copy(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
                            )
                            Text(
                                stringResource(R.string.reiia_now),
                                style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        if (window.hiddenCount > 0) {
            item(key = "rei-ver-anteriores") {
                Box(
                    Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(onClick = { onExpandWindow() }) {
                        Text(
                            stringResource(
                                R.string
                                    .reiia_earlier_messages,
                                window.hiddenCount,
                            ),
                        )
                    }
                }
            }
        }
        items(window.messages, key = { it.id }) { message ->
            MessageBubble(
                message = message,
                // So a ultima bolha do Rei anima (1 video extra,
                // sem pesar/bateria); as outras ficam na foto.
                animateAvatar = message.id == lastAssistantId,
                avatarState = reiAvatarState(
                    busy = busy,
                    searching = searchShown,
                    celebrating = celebrating,
                ),
                showChips = !busy && !message.fromUser &&
                    message.id == lastMessageId,
                onSendChip = onSendChip,
                onConfirmMemory = { fact ->
                    if (busy) return@MessageBubble
                    val base = state ?: return@MessageBubble
                    // Confirmação visível na conversa: apertar Guardar
                    // nunca é silencioso. Interruptor desligado = não
                    // guarda (nunca religa sozinho) e avisa.
                    val confirmation = ReiIaMessage(
                        id = UUID.randomUUID().toString(),
                        fromUser = false,
                        text = "Guardei! Vou lembrar: “$fact”. " +
                            "Pra ver tudo que guardei, pergunta “o que você lembra de mim?”.",
                    )
                    onPersist(
                        base.copy(
                            memories = (base.memories + fact).distinct()
                                .takeLast(ReiIaStore.MAX_MEMORIES),
                            // pA: screen guardar todas
                            messages = (base.messages.map {
                                it.copy(memoryProposal = null)
                            } + confirmation).takeLast(ReiIaStore.MAX_MESSAGES),
                        ),
                    )
                },
                onConfirmAction = { acao ->
                    if (busy) return@MessageBubble
                    val base = state ?: return@MessageBubble
                    // Acao real so apos confirmacao:
                    // executa no gateway local e so
                    // afirma sucesso com verificacao.
                    actionScope.launch {
                        val gateway = AiLibraryGateway(
                            ReiAnixAppDependencies.from(
                                linkBoxContext,
                            ),
                            presentation = {
                                ReiAnixLibraryPresentationUiState()
                            },
                            continueWatching = {
                                emptyList()
                            },
                        )
                        val resultado = gateway
                            .executarAcaoFavorito(
                                acao.animeId,
                                acao.favoritar,
                            )
                        val texto = when (resultado) {
                            is AiResult.Ok ->
                                if (acao.favoritar) {
                                    "Pronto! Favoritei " +
                                        acao.titulo +
                                        " e confirmei na " +
                                        "Minha Lista."
                                } else {
                                    "Pronto! Tirei " +
                                        acao.titulo +
                                        " dos favoritos e " +
                                        "confirmei na " +
                                        "Minha Lista."
                                }
                            is AiResult.Empty ->
                                resultado.message
                            is AiResult.Failure ->
                                resultado.message
                        }
                        onPersist(
                            base.copy(
                                messages = (
                                    base.messages.map {
                                        it.copy(
                                            acaoPreparada =
                                                null,
                                        )
                                    } + ReiIaMessage(
                                        id = UUID
                                            .randomUUID()
                                            .toString(),
                                        fromUser = false,
                                        text = texto,
                                    )
                                ).takeLast(
                                    ReiIaStore.MAX_MESSAGES,
                                ),
                            ),
                        )
                    }
                },
                onDismissAction = {
                    if (busy) return@MessageBubble
                    val base = state ?: return@MessageBubble
                    onPersist(
                        base.copy(
                            messages = (
                                base.messages.map {
                                    it.copy(
                                        acaoPreparada = null,
                                    )
                                } + ReiIaMessage(
                                    id = UUID.randomUUID()
                                        .toString(),
                                    fromUser = false,
                                    text = "Beleza, " +
                                        "cancelei e não " +
                                        "mexi em nada.",
                                )
                            ).takeLast(
                                ReiIaStore.MAX_MESSAGES,
                            ),
                        ),
                    )
                },
                onDismissMemory = {
                    if (busy) return@MessageBubble
                    val base = state ?: return@MessageBubble
                    val confirmation = ReiIaMessage(
                        id = UUID.randomUUID().toString(),
                        fromUser = false,
                        text = "Beleza, não guardei nada.",
                    )
                    onPersist(
                        base.copy(
                            // pA: screen recusar todas
                            messages = (base.messages.map {
                                it.copy(memoryProposal = null)
                            } + confirmation).takeLast(ReiIaStore.MAX_MESSAGES),
                        ),
                    )
                },
                onOpenCard = { card ->
                    // Placeholder preto ainda sem
                    // aniListId e sem animeId nao
                    // navega: clique nao abre
                    // detalhe errado (2026-12-28).
                    if (navController.currentDestination?.route !=
                        ReiAnixRoutes.REI_IA
                    ) return@MessageBubble
                    when {
                        card.aniListId != null && card.aniListId > 0 ->
                            navController.navigate(
                                ReiAnixRoutes
                                    .aniListDetails(card.aniListId, ReiAnixRoutes.REI_IA),
                            )
                        card.animeId > 0 && !card.gone ->
                            navController.navigate(
                                ReiAnixRoutes
                                    .details(card.animeId.toString(), ReiAnixRoutes.REI_IA),
                            )
                    }
                },
                onOpenLinkBox = { box ->
                    if (navController.currentDestination?.route !=
                        ReiAnixRoutes.REI_IA
                    ) return@MessageBubble
                    val route = com.reianix.reianix_local.ui.navigation
                        .ReiAnixRoutes.reiCommunity(box)
                    if (route != null) {
                        navController.navigate(route)
                    } else if (box.url.startsWith("https://anilist.co/")) {
                        // Fallback: so caixinha sem identidade interna.
                        runCatching {
                            linkBoxContext.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(box.url),
                                ),
                            )
                        }
                    }
                },
            )
        }
        if (busy && parcialRei.isNotBlank()) {
            // Parcial vencedor visivel (QA B1):
            // mesmo texto largo do Rei, sem bolha,
            // crescendo enquanto gera.
            item(key = "rei-parcial") {
                Text(
                    // Parcial com o mesmo
                    // markdown do final
                    // (Grupo 3 E): **negrito**
                    // nao aparece cru.
                    boldText(parcialRei),
                    style = ReiAnixTokens
                        .TypographyTokens.body.copy(
                            fontFamily =
                                FontFamily.SansSerif,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                        ),
                    color = MaterialTheme
                        .colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                )
            }
        } else if (busy) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        if (thinkingLong) {
                            stringResource(R.string.reiia_thinking_more)
                        } else {
                            stringResource(R.string.reiia_consulting)
                        },
                        style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // Chips de sugestão só no começo da conversa (conversa vazia,
        // acima): depois que a conversa anda, somem — pedido do Reinan.
        item { Spacer(Modifier.height(ReiAnixTokens.Spacing.sm)) }
    }
}
