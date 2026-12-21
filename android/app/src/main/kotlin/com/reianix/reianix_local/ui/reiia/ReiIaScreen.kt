package com.reianix.reianix_local.ui.reiia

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.reianix.reianix_local.data.reiia.ReiIaSession
import com.reianix.reianix_local.data.reiia.ReiIaState
import com.reianix.reianix_local.data.reiia.ReiIaStore
import com.reianix.reianix_local.ui.ReiAnixChip
import com.reianix.reianix_local.ui.ReiAnixProgressIndicator
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.localizedGenreLabel
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Tela de conversa da Rei IA (fase 1). Vive dentro do tema/wallpaper/escala
 * ORIGINAL da rota secundária. Cards são informativos e NÃO clicáveis,
 * inclusive os do AniList (capa remota pública via Coil): abrir tela,
 * episódio ou adicionar à biblioteca é ação desativada nesta fase.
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
    var showSheet by remember { mutableStateOf(false) }
    var confirmClearConversation by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun persist(next: ReiIaState) {
        state = next
        scope.launch { store.save(next) }
    }

    LaunchedEffect(store) {
        val loaded = store.load()
        // Card antigo degrada se o anime saiu da biblioteca.
        val checked = loaded.messages.map { message ->
            val base = if (loaded.settings.memoryEnabled) message
            else message.copy(memoryProposal = null)
            if (base.cards.isEmpty()) base
            else base.copy(
                cards = message.cards.map { card ->
                    if (card.animeId > 0 && !gatewayForCards.existe(card.animeId)) {
                        card.copy(gone = true, coverPath = null)
                    } else card
                },
            )
        }
        state = loaded.copy(messages = checked)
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
                val reply = brain.reply(
                    question,
                    withUser.settings.personality,
                    session,
                    withUser.memories,
                    withUser.settings.memoryEnabled,
                )
                session = ReiIaSession(
                    focusAnimeId = if (reply.clearFocus) null
                    else reply.focusAnimeId ?: session.focusAnimeId,
                    focusTitle = if (reply.clearFocus) null
                    else reply.focusTitle ?: session.focusTitle,
                    pendingCandidates = reply.pendingCandidates,
                )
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
                persist(
                    withUser.copy(
                        messages = (withUser.messages + assistantMessage)
                            .takeLast(ReiIaStore.MAX_MESSAGES),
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

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        ReiAnixTopBar(
            title = stringResource(R.string.reiia_title),
            subtitle = if (busy) stringResource(R.string.reiia_consulting)
            else stringResource(R.string.reiia_subtitle),
            navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
            onNavigationClick = { navController.popBackStack() },
            actions = {
                IconButton(
                    onClick = { showSheet = true },
                    modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget),
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.reiia_options))
                }
            },
        )

        if (state == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }
        val current = state!!

        if (!current.settings.transparencySeen) {
            AlertDialog(
                onDismissRequest = {
                    persist(current.copy(settings = current.settings.copy(transparencySeen = true)))
                },
                title = { Text(stringResource(R.string.reiia_transparency_title)) },
                text = { Text(stringResource(R.string.reiia_transparency_body)) },
                confirmButton = {
                    TextButton(onClick = {
                        persist(current.copy(settings = current.settings.copy(transparencySeen = true)))
                    }) { Text(stringResource(R.string.reiia_understood)) }
                },
            )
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
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = ReiAnixTokens.Spacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
                    ) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            stringResource(R.string.reiia_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            stringResource(R.string.reiia_empty_body),
                            style = ReiAnixTokens.TypographyTokens.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(R.string.reiia_empty_transparency),
                            style = ReiAnixTokens.TypographyTokens.secondary,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    val chips = if (presentation.animeCount == 0) {
                        listOf("Como adiciono meus animes?", "O que você pode fazer?", "Como troco o wallpaper?")
                    } else {
                        ReiIaBrain.defaultChips()
                    }
                    ChipRow(chips, enabled = !busy) { send(it) }
                }
            }
            items(messages, key = { it.id }) { message ->
                MessageBubble(
                    message = message,
                    onConfirmMemory = { fact ->
                        val base = state ?: return@MessageBubble
                        // Interruptor desligado = sem confirmação: não guarda e
                        // limpa a proposta (nunca religa sozinho).
                        if (!base.settings.memoryEnabled) {
                            persist(
                                base.copy(
                                    messages = base.messages.map {
                                        if (it.id == message.id) it.copy(memoryProposal = null) else it
                                    },
                                ),
                            )
                            return@MessageBubble
                        }
                        persist(
                            base.copy(
                                memories = (base.memories + fact).distinct().take(ReiIaStore.MAX_MEMORIES),
                                messages = base.messages.map {
                                    if (it.id == message.id) it.copy(memoryProposal = null) else it
                                },
                            ),
                        )
                    },
                    onDismissMemory = {
                        val base = state ?: return@MessageBubble
                        persist(
                            base.copy(
                                messages = base.messages.map {
                                    if (it.id == message.id) it.copy(memoryProposal = null) else it
                                },
                            ),
                        )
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
                            style = ReiAnixTokens.TypographyTokens.secondary,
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
                    placeholder = { Text(stringResource(R.string.reiia_placeholder)) },
                    maxLines = 5,
                    shape = RoundedCornerShape(20.dp),
                )
                IconButton(
                    onClick = {
                        if (busy) job?.cancel() else send(draft)
                    },
                    enabled = busy || draft.isNotBlank(),
                    modifier = Modifier
                        .size(ReiAnixTokens.Dimensions.touchTarget)
                        .clip(RoundedCornerShape(24.dp))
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

    if (showSheet) {
        val current = state
        if (current != null) {
            ModalBottomSheet(onDismissRequest = { showSheet = false }) {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = ReiAnixTokens.Spacing.screen)
                        .padding(bottom = ReiAnixTokens.Spacing.xxl)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.md),
                ) {
                    Text(
                        stringResource(R.string.reiia_what_can_do),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(R.string.reiia_transparency_body),
                        style = ReiAnixTokens.TypographyTokens.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.reiia_personality),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    ChipRow(
                        ReiIaPersonality.entries.map { it.label },
                        enabled = true,
                        selected = current.settings.personality.label,
                    ) { label ->
                        val personality = ReiIaPersonality.entries.first { it.label == label }
                        persist(current.copy(settings = current.settings.copy(personality = personality)))
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.reiia_memory))
                            Text(
                                stringResource(R.string.reiia_memory_desc),
                                style = ReiAnixTokens.TypographyTokens.secondary,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = current.settings.memoryEnabled,
                            onCheckedChange = { enabled ->
                                persist(
                                    current.copy(
                                        settings = current.settings.copy(memoryEnabled = enabled),
                                        // Desligar cancela proposta pendente: sem
                                        // botão de confirmação órfão na conversa.
                                        messages = if (enabled) current.messages
                                        else current.messages.map { it.copy(memoryProposal = null) },
                                    ),
                                )
                            },
                        )
                    }
                    current.memories.forEach { memory ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("• $memory", Modifier.weight(1f), style = ReiAnixTokens.TypographyTokens.body)
                            IconButton(onClick = {
                                persist(current.copy(memories = current.memories - memory))
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.reiia_delete_memory))
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.reiia_local_only),
                        style = ReiAnixTokens.TypographyTokens.secondary,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { showSheet = false; confirmClearConversation = true }) {
                        Text(stringResource(R.string.reiia_clear_conversation))
                    }
                    TextButton(onClick = { showSheet = false; confirmClearAll = true }) {
                        Text(
                            stringResource(R.string.reiia_clear_all),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }

    if (confirmClearConversation) {
        AlertDialog(
            onDismissRequest = { confirmClearConversation = false },
            title = { Text(stringResource(R.string.reiia_clear_conversation)) },
            text = { Text(stringResource(R.string.reiia_clear_conversation_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearConversation = false
                    state?.let { persist(it.copy(messages = emptyList())) }
                    session = ReiIaSession()
                }) { Text(stringResource(R.string.reiia_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearConversation = false }) {
                    Text(stringResource(R.string.reiia_cancel))
                }
            },
        )
    }
    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text(stringResource(R.string.reiia_clear_all)) },
            text = { Text(stringResource(R.string.reiia_clear_all_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearAll = false
                    scope.launch { store.clearAll() }
                    state = ReiIaState(settings = ReiIaState().settings.copy(transparencySeen = true))
                    session = ReiIaSession()
                }) { Text(stringResource(R.string.reiia_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text(stringResource(R.string.reiia_cancel))
                }
            },
        )
    }
}

@Composable
private fun ChipRow(
    chips: List<String>,
    enabled: Boolean,
    selected: String? = null,
    onClick: (String) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm)) {
        items(chips) { chip ->
            ReiAnixChip(
                text = chip,
                onClick = { onClick(chip) },
                enabled = enabled,
                selected = chip == selected,
                modifier = Modifier.heightIn(min = ReiAnixTokens.Dimensions.touchTarget),
            )
        }
    }
}

@Composable
private fun MessageBubble(
    message: ReiIaMessage,
    onConfirmMemory: (String) -> Unit,
    onDismissMemory: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = if (message.fromUser) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
            contentColor = if (message.fromUser) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(
                topStart = 20.dp, topEnd = 20.dp,
                bottomStart = if (message.fromUser) 20.dp else 6.dp,
                bottomEnd = if (message.fromUser) 6.dp else 20.dp,
            ),
            // Balão limpo estilo chat: sem borda/quadrado, largura
            // acompanhando o texto (cards de capa usam quase toda a largura).
            modifier = Modifier
                .widthIn(max = 640.dp)
                .then(
                    if (message.cards.isNotEmpty()) Modifier.fillMaxWidth(0.94f)
                    else Modifier,
                )
        ) {
            Column(
                Modifier.padding(ReiAnixTokens.Spacing.md),
                verticalArrangement = Arrangement.spacedBy(ReiAnixTokens.Spacing.sm),
            ) {
                SelectionContainer {
                    Text(
                        boldText(message.text),
                        style = ReiAnixTokens.TypographyTokens.body,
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
                        items(message.cards) { card -> PosterCard(card) }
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


/** Capa grande da fileira de recomendação (não clicável, fase 1). */
@Composable
private fun PosterCard(card: AiAnimeCard) {
    Column(
        Modifier.width(132.dp).semantics { contentDescription = card.title },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(width = 132.dp, height = 190.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if ((!card.coverPath.isNullOrBlank() || !card.coverUrl.isNullOrBlank()) && !card.gone) {
                AsyncImage(
                    model = card.coverPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                        ?: card.coverUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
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
                style = ReiAnixTokens.TypographyTokens.secondary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        card.progressFraction?.let { progress -> ReiAnixProgressIndicator(progress = progress) }
        card.detail?.substringBefore("\n")?.takeIf { it.isNotBlank() }?.let { detail ->
            Text(
                detail,
                style = ReiAnixTokens.TypographyTokens.secondary,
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
                    AsyncImage(
                        model = card.coverPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                            ?: card.coverUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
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
                        style = ReiAnixTokens.TypographyTokens.secondary,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when {
                    card.gone -> Text(
                        stringResource(R.string.reiia_card_gone),
                        style = ReiAnixTokens.TypographyTokens.secondary,
                        color = MaterialTheme.colorScheme.error,
                    )
                    !card.detail.isNullOrBlank() -> Text(
                        card.detail,
                        style = ReiAnixTokens.TypographyTokens.secondary,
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
