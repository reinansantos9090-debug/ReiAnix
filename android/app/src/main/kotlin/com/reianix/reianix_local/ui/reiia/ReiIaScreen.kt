package com.reianix.reianix_local.ui.reiia

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.reiia.AiAnimeCard
import com.reianix.reianix_local.data.reiia.AiLibraryGateway
import com.reianix.reianix_local.data.reiia.ReiIaBrain
import com.reianix.reianix_local.data.reiia.ReiIaKnowledge
import com.reianix.reianix_local.data.reiia.ReiIaMessage
import com.reianix.reianix_local.data.reiia.ReiIaPersonality
import com.reianix.reianix_local.data.reiia.ReiConversationContext
import com.reianix.reianix_local.data.reiia.ReiIaSession
import com.reianix.reianix_local.data.reiia.ReiConversation
import com.reianix.reianix_local.data.reiia.ReiIaState
import com.reianix.reianix_local.data.reiia.ReiIaStore
import com.reianix.reianix_local.ui.ReiAnixProgressIndicator
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.localizedGenreLabel
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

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
    val brain = remember(context, viewModel) {
        val deps = ReiAnixAppDependencies.from(context)
        ReiIaBrain(
            AiLibraryGateway(
                deps,
                presentation = { viewModel.libraryPresentationState.value },
                continueWatching = { viewModel.continueWatching.value },
            ),
            ReiIaKnowledge(context.applicationContext),
        )
    }
    val gatewayForCards = remember(context, viewModel) {
        AiLibraryGateway(
            ReiAnixAppDependencies.from(context),
            presentation = { viewModel.libraryPresentationState.value },
            continueWatching = { viewModel.continueWatching.value },
        )
    }

    var state by remember { mutableStateOf<ReiIaState?>(null) }
    var session by remember { mutableStateOf(ReiIaSession()) }
    var draft by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var confirmClearMemories by remember { mutableStateOf(false) }
    var confirmDeleteConversation by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun persist(next: ReiIaState) {
        state = next
        scope.launch { store.save(next) }
    }

    // Menu ⋮ (itens definidos pelo Reinan): Nova conversa, Histórico de
    // conversas, Apagar conversa, Apagar Memória. Memória sempre ativada,
    // sem switch/folha antiga.
    fun archived(current: ReiIaState): List<ReiConversation> {
        val activeId = current.activeConversationId.ifBlank { UUID.randomUUID().toString() }
        val snapshot = ReiConversation(
            id = activeId,
            messages = current.messages,
            context = current.context,
            updatedAtMs = System.currentTimeMillis(),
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
        val conversations = if (current.messages.isEmpty()) current.conversations else archived(current)
        session = ReiIaSession(context = conversation.context)
        draft = ""
        persist(
            current.copy(
                messages = conversation.messages,
                context = conversation.context,
                conversations = conversations,
                activeConversationId = conversation.id,
            ),
        )
    }

    fun deleteConversation() {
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

    LaunchedEffect(store) {
        val loaded = store.load()
        // Card antigo degrada se o anime saiu da biblioteca.
        suspend fun checkCards(list: List<ReiIaMessage>) = list.map { message ->
            if (message.cards.isEmpty()) message
            else message.copy(
                cards = message.cards.map { card ->
                    if (card.animeId > 0 && !gatewayForCards.existe(card.animeId)) {
                        card.copy(gone = true, coverPath = null)
                    } else card
                },
            )
        }
        session = session.copy(context = loaded.context)
        state = loaded.copy(
            messages = checkCards(loaded.messages),
            conversations = loaded.conversations.map { it.copy(messages = checkCards(it.messages)) },
            settings = loaded.settings.copy(memoryEnabled = true),
        )
    }

    val messages = state?.messages.orEmpty()
    LaunchedEffect(messages.size, busy) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size)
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
        state = withUser
        busy = true
        job = scope.launch {
            try {
                // "Rei está pensando…" visível por um tempo natural,
                // como a Nyx, antes da resposta aparecer.
                val thinkingStarted = System.currentTimeMillis()
                val reply = brain.reply(
                    question,
                    withUser.settings.personality,
                    session.copy(history = current.messages.takeLast(60)),
                    withUser.memories,
                    true,
                )
                session = ReiIaSession(
                    history = session.history,
                    focusAnimeId = if (reply.clearFocus) null
                    else reply.focusAnimeId ?: session.focusAnimeId,
                    focusTitle = if (reply.clearFocus) null
                    else reply.focusTitle ?: session.focusTitle,
                    pendingCandidates = reply.pendingCandidates,
                    context = reply.context ?: session.context,
                )
                // Tempinho limite de pensar (Reinan 21:34): ele pensa de
                // verdade primeiro — contexto e interpretações. Se mesmo
                // assim a resposta for pergunta de esclarecimento (último
                // recurso), o "pensando" dura mais antes de perguntar, para
                // não parecer resposta automática sem entender.
                val asksBack = reply.cards.isEmpty() && reply.text.trimEnd().endsWith("?") && (
                    reply.text.contains("Me conta") || reply.text.contains("Me fala") ||
                        reply.text.contains("Mais do quê") || reply.text.contains("De qual") ||
                        reply.text.contains("Qual deles") || reply.text.contains("qual gênero") ||
                        reply.text.contains("quantos você quer")
                    )
                val thinkingBudgetMs = if (asksBack) 3500L else 1100L
                val thinkingElapsed = System.currentTimeMillis() - thinkingStarted
                if (thinkingElapsed < thinkingBudgetMs) delay(thinkingBudgetMs - thinkingElapsed)
                val cleanText = reply.text
                    .replace(Regex("""\[\[retenir:[^\]]*]]"""), "")
                    .trim()
                val assistantMessage = ReiIaMessage(
                    id = UUID.randomUUID().toString(),
                    fromUser = false,
                    text = cleanText,
                    sourceLabel = reply.sourceLabel,
                    originLabel = reply.originLabel,
                    cards = reply.cards,
                    chips = reply.chips,
                    memoryProposal = reply.memoryProposal,
                )
                // Confirmação/recusa por texto ("pode guardar"/"não guarda"):
                // salva ou descarta o fato e limpa a proposta pendente.
                val resolvedFact = reply.memorySave ?: reply.memoryDismiss
                persist(
                    withUser.copy(
                        memories = if (reply.memorySave != null)
                            (withUser.memories + reply.memorySave).distinct()
                                .take(ReiIaStore.MAX_MEMORIES)
                        else withUser.memories,
                        messages = (withUser.messages.map {
                            if (resolvedFact != null && it.memoryProposal == resolvedFact)
                                it.copy(memoryProposal = null) else it
                        } + assistantMessage)
                            .takeLast(ReiIaStore.MAX_MESSAGES),
                        context = session.context,
                    ),
                )
            } catch (cancelled: CancellationException) {
                val interrupted = ReiIaMessage(
                    id = UUID.randomUUID().toString(),
                    fromUser = false,
                    text = "Resposta interrompida.",
                )
                persist(withUser.copy(messages = withUser.messages + interrupted))
                throw cancelled
            } finally {
                busy = false
                job = null
            }
        }
    }

    CompositionLocalProvider(
        LocalTextStyle provides TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
    ) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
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
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.ui_back),
                )
            }
            Image(
                painter = painterResource(R.drawable.rei_mascote),
                contentDescription = null,
                modifier = Modifier.size(46.dp).clip(CircleShape),
                contentScale = ContentScale.Crop,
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
                    if (busy) stringResource(R.string.reiia_consulting)
                    else stringResource(R.string.reiia_subtitle),
                    style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget),
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.reiia_options))
                }
                // Menu flutuante arredondado no canto superior direito,
                // ícone + texto, apagar em vermelho no fim (print dele).
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    shape = RoundedCornerShape(16.dp),
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.reiia_new_conversation)) },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        onClick = { showMenu = false; newConversation() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.reiia_conversation_history)) },
                        leadingIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                        onClick = { showMenu = false; showHistory = true },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.reiia_delete_conversation),
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = { showMenu = false; confirmDeleteConversation = true },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.reiia_delete_memory),
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = { showMenu = false; confirmClearMemories = true },
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))

        if (state == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }
        val current = state!!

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
                        ReiAvatar(32.dp)
                        Spacer(Modifier.width(ReiAnixTokens.Spacing.sm))
                        Surface(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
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
            items(messages, key = { it.id }) { message ->
                MessageBubble(
                    message = message,
                    onConfirmMemory = { fact ->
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
                        persist(
                            base.copy(
                                memories = (base.memories + fact).distinct()
                                    .take(ReiIaStore.MAX_MEMORIES),
                                messages = (base.messages.map {
                                    if (it.id == message.id) it.copy(memoryProposal = null) else it
                                } + confirmation).takeLast(ReiIaStore.MAX_MESSAGES),
                            ),
                        )
                    },
                    onDismissMemory = {
                        val base = state ?: return@MessageBubble
                        val confirmation = ReiIaMessage(
                            id = UUID.randomUUID().toString(),
                            fromUser = false,
                            text = "Beleza, não guardei nada.",
                        )
                        persist(
                            base.copy(
                                messages = (base.messages.map {
                                    if (it.id == message.id) it.copy(memoryProposal = null) else it
                                } + confirmation).takeLast(ReiIaStore.MAX_MESSAGES),
                            ),
                        )
                    },
                    onOpenCard = { card ->
                        when {
                            card.aniListId != null && card.aniListId > 0 ->
                                navController.navigate(
                                    com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
                                        .aniListDetails(card.aniListId, com.reianix.reianix_local.ui.navigation.ReiAnixRoutes.REI_IA),
                                )
                            card.animeId > 0 && !card.gone ->
                                navController.navigate(
                                    com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
                                        .details(card.animeId.toString(), com.reianix.reianix_local.ui.navigation.ReiAnixRoutes.REI_IA),
                                )
                        }
                    },
                )
            }
            if (busy) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            stringResource(R.string.reiia_consulting),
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
                    onValueChange = { draft = it.take(1000) },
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
                        if (busy) job?.cancel() else send(draft)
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

    if (showHistory) {
        val current = state
        if (current != null) {
            val all = (if (current.messages.isEmpty()) current.conversations else archived(current))
                .sortedByDescending { it.updatedAtMs }
            AlertDialog(
                onDismissRequest = { showHistory = false },
                title = { Text(stringResource(R.string.reiia_conversation_history)) },
                text = {
                    if (all.isEmpty()) {
                        Text(stringResource(R.string.reiia_no_conversations))
                    } else {
                        LazyColumn(
                            Modifier.heightIn(max = 420.dp),
                            verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
                        ) {
                            items(all, key = { it.id }) { conversation ->
                                val title = conversation.messages.firstOrNull { it.fromUser }?.text
                                    ?.take(60)?.ifBlank { null }
                                    ?: stringResource(R.string.reiia_untitled_conversation)
                                Column(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            showHistory = false
                                            openConversation(conversation)
                                        }
                                        .padding(ReiAnixTokens.Spacing.sm),
                                ) {
                                    Text(
                                        title,
                                        fontWeight = if (conversation.id == current.activeConversationId)
                                            FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${conversation.messages.size} mensagens" +
                                            if (conversation.id == current.activeConversationId) " · atual" else "",
                                        style = ReiAnixTokens.TypographyTokens.secondary
                                            .copy(fontFamily = FontFamily.SansSerif),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHistory = false }) {
                        Text(stringResource(R.string.reiia_close))
                    }
                },
            )
        }
    }

    if (confirmDeleteConversation) {
        AlertDialog(
            onDismissRequest = { confirmDeleteConversation = false },
            title = { Text(stringResource(R.string.reiia_delete_conversation)) },
            text = { Text(stringResource(R.string.reiia_delete_conversation_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteConversation = false
                    deleteConversation()
                }) { Text(stringResource(R.string.reiia_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteConversation = false }) {
                    Text(stringResource(R.string.reiia_cancel))
                }
            },
        )
    }

    if (confirmClearMemories) {
        AlertDialog(
            onDismissRequest = { confirmClearMemories = false },
            title = { Text(stringResource(R.string.reiia_delete_memory)) },
            text = { Text(stringResource(R.string.reiia_delete_memories_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearMemories = false
                    state?.let {
                        persist(
                            it.copy(
                                memories = emptyList(),
                                messages = it.messages.map { m -> m.copy(memoryProposal = null) },
                            ),
                        )
                    }
                }) { Text(stringResource(R.string.reiia_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearMemories = false }) {
                    Text(stringResource(R.string.reiia_cancel))
                }
            },
        )
    }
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

@Composable
private fun MessageBubble(
    message: ReiIaMessage,
    onConfirmMemory: (String) -> Unit,
    onDismissMemory: () -> Unit,
    onOpenCard: (AiAnimeCard) -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start,
    ) {
        // Avatarzinho do Rei à esquerda do balão dele; usuário sem avatar.
        if (!message.fromUser) {
            ReiAvatar(32.dp)
            Spacer(Modifier.width(ReiAnixTokens.Spacing.sm))
        }
        Surface(
            color = if (message.fromUser) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
            contentColor = if (message.fromUser) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(18.dp),
            // Balão limpo estilo chat: sem borda/quadrado, largura
            // acompanhando o texto (cards de capa usam quase toda a largura).
            modifier = Modifier
                .widthIn(max = 640.dp)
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
                Modifier.padding(ReiAnixTokens.Spacing.md),
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
            ) {
                SelectionContainer {
                    Text(
                        boldText(message.text),
                        style = ReiAnixTokens.TypographyTokens.body.copy(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
                    )
                }
                if (message.cards.isNotEmpty()) {
                    // Toda lista de animes (biblioteca, favoritos, histórico,
                    // busca local e AniList): fileira horizontal de capas
                    // grandes com título embaixo, estilo Nyx, sem caixa.
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(message.cards) { card -> PosterCard(card) { onOpenCard(card) } }
                    }
                }
                if (!message.fromUser) {
                    Text(
                        stringResource(R.string.reiia_now),
                        style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
        Modifier.width(132.dp)
            .clickable { onClick() }
            .semantics { contentDescription = card.title },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(width = 132.dp, height = 190.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if ((!card.coverPath.isNullOrBlank() || !card.coverUrl.isNullOrBlank()) && !card.gone) {
                var coverModel by remember(card.coverPath, card.coverUrl) {
                    mutableStateOf<Any?>(
                        card.coverPath?.takeIf { it.isNotBlank() && File(it).isFile && File(it).length() > 0L }
                            ?.let { File(it) } ?: card.coverUrl,
                    )
                }
                var coverFailed by remember(card.coverPath, card.coverUrl) { mutableStateOf(false) }
                if (coverFailed) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else AsyncImage(
                    model = coverModel,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = {
                        if (coverModel is File && !card.coverUrl.isNullOrBlank()) {
                            coverModel = card.coverUrl
                        } else {
                            coverFailed = true
                        }
                    },
                )
            } else {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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

/** Card informativo e não clicável (zero ação na fase 1). */
@Composable
private fun AnimeInfoCard(card: AiAnimeCard) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(ReiAnixTokens.Dimensions.cornerRadius),
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = card.title
        },
    ) {
        Row(
            Modifier.padding(ReiAnixTokens.Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(width = 64.dp, height = 96.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if ((!card.coverPath.isNullOrBlank() || !card.coverUrl.isNullOrBlank()) && !card.gone) {
                    var coverModel by remember(card.coverPath, card.coverUrl) {
                        mutableStateOf<Any?>(
                            card.coverPath?.takeIf { it.isNotBlank() && File(it).isFile && File(it).length() > 0L }
                                ?.let { File(it) } ?: card.coverUrl,
                        )
                    }
                    var coverFailed by remember(card.coverPath, card.coverUrl) { mutableStateOf(false) }
                    if (coverFailed) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else AsyncImage(
                        model = coverModel,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (coverModel is File && !card.coverUrl.isNullOrBlank()) {
                                coverModel = card.coverUrl
                            } else {
                                coverFailed = true
                            }
                        },
                    )
                } else {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
            ) {
                Text(
                    card.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    card.year?.toString(),
                    card.genres.map { localizedGenreLabel(it) }.joinToString(", ").ifBlank { null },
                    card.scoreLabel,
                    if (card.favorite) "Favorito" else null,
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when {
                    card.gone -> Text(
                        stringResource(R.string.reiia_card_gone),
                        style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                        color = MaterialTheme.colorScheme.error,
                    )
                    !card.detail.isNullOrBlank() -> Text(
                        card.detail,
                        style = ReiAnixTokens.TypographyTokens.secondary.copy(fontFamily = FontFamily.SansSerif),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                card.progressFraction?.let { progress ->
                    ReiAnixProgressIndicator(progress = progress)
                }
            }
        }
    }
}

/** Negrito simples **texto**; URL continua texto não clicável. */
private fun boldText(raw: String): AnnotatedString = buildAnnotatedString {
    var index = 0
    while (index < raw.length) {
        val start = raw.indexOf("**", index)
        if (start < 0) {
            append(raw.substring(index)); break
        }
        val end = raw.indexOf("**", start + 2)
        if (end < 0) {
            append(raw.substring(index)); break
        }
        append(raw.substring(index, start))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append(raw.substring(start + 2, end))
        }
        index = end + 2
    }
}
