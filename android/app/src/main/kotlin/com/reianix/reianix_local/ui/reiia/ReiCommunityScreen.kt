package com.reianix.reianix_local.ui.reiia

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.reiia.AiAnimeCard
import com.reianix.reianix_local.data.reiia.AiCommunityReview
import com.reianix.reianix_local.data.reiia.AiCommunityReviewDetail
import com.reianix.reianix_local.data.reiia.AiCommunityThread
import com.reianix.reianix_local.data.reiia.AiCommunityThreadDetail
import com.reianix.reianix_local.data.reiia.AiLibraryGateway
import com.reianix.reianix_local.data.reiia.AiResult
import com.reianix.reianix_local.data.reiia.ReiCommunityScope
import com.reianix.reianix_local.data.reiia.ReiCommunitySection
import com.reianix.reianix_local.data.reiia.ReiCommunitySummary
import com.reianix.reianix_local.data.reiia.ReiIaGateway
import com.reianix.reianix_local.data.reiia.ReiLinkKind
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.ReiCommunityArgs
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel

/**
 * Tela de item unico da comunidade (frente2-topico, ordem
 * 2026-12-25): tocar na caixinha abre SO o topico/review/atividade
 * pedido, em tela completa organizada em pt-BR — sem abas
 * Resumo/Topico/Reviews/Forum mostrando tudo. Resumo, outras
 * reviews e topicos do forum so aparecem (e so sao buscados) se o
 * usuario tocar em "Ver tudo da comunidade"; tocar num item dessas
 * listas volta pro item unico dele. Escopo decidido pela funcao
 * pura ReiCommunityScope. Somente leitura, sem conta, nenhuma acao
 * no app; "Abrir no AniList" e fallback no rodape, nunca o caminho
 * principal. Composables pequenos em arquivo proprio
 * (anti-VerifyError — nada de crescer ReiIaRoute/MessageBubble).
 */

private data class ReiCommunityLoaded(
    val header: AiAnimeCard? = null,
    val thread: AiCommunityThreadDetail? = null,
    val review: AiCommunityReviewDetail? = null,
    val error: String? = null,
)

@Composable
fun ReiCommunityRoute(
    navController: NavHostController,
    viewModel: ReiAnixLibraryViewModel,
    args: ReiCommunityArgs,
) {
    val context = LocalContext.current
    val gateway = remember(viewModel) {
        AiLibraryGateway(
            ReiAnixAppDependencies.from(context),
            presentation = { viewModel.libraryPresentationState.value },
            continueWatching = { viewModel.continueWatching.value },
        )
    }
    ReiCommunityScreen(
        args = args,
        gateway = gateway,
        onBack = { navController.popBackStack() },
        onOpenDetails = { mediaId ->
            if (mediaId > 0) {
                navController.navigate(
                    ReiAnixRoutes.aniListDetails(
                        mediaId,
                        ReiAnixRoutes.REI_COMMUNITY_ORIGIN,
                    ),
                )
            }
        },
    )
}

@Composable
internal fun ReiCommunityScreen(
    args: ReiCommunityArgs,
    gateway: ReiIaGateway,
    onBack: () -> Unit,
    onOpenDetails: (Int) -> Unit,
) {
    var reloadKey by rememberSaveable(args.kind, args.itemId) {
        mutableStateOf(0)
    }
    var loading by remember(args.kind, args.itemId, reloadKey) {
        mutableStateOf(true)
    }
    var loaded by remember(args.kind, args.itemId, reloadKey) {
        mutableStateOf(ReiCommunityLoaded())
    }
    // "Tudo" so com pedido explicito do usuario nesta tela.
    var completo by rememberSaveable(args.kind, args.itemId) {
        mutableStateOf(false)
    }
    // Item unico aberto a partir de uma lista explicita (FORUM/REVIEWS).
    var singleKindName by rememberSaveable(args.kind, args.itemId) {
        mutableStateOf<String?>(null)
    }
    var reviews by remember(args.mediaId, reloadKey) {
        mutableStateOf<List<AiCommunityReview>?>(null)
    }
    var reviewsError by remember(args.mediaId, reloadKey) {
        mutableStateOf<String?>(null)
    }
    var threads by remember(args.mediaId, reloadKey) {
        mutableStateOf<List<AiCommunityThread>?>(null)
    }
    var threadsError by remember(args.mediaId, reloadKey) {
        mutableStateOf<String?>(null)
    }
    var listsKey by rememberSaveable { mutableStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    var externalUrl by rememberSaveable(args.kind, args.itemId) {
        mutableStateOf(args.url)
    }
    var pendingThreadId by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingReviewId by rememberSaveable { mutableStateOf<Int?>(null) }

    LaunchedEffect(args.kind, args.itemId, reloadKey) {
        loading = true
        loaded = loadCommunityInitial(gateway, args)
        loading = false
    }
    val singleKind = ReiLinkKind.entries
        .firstOrNull { it.name == singleKindName }
    val effectiveKind = singleKind ?: args.kind
    val mediaId = loaded.review?.mediaId?.takeIf { it > 0 }
        ?: args.mediaId.takeIf { it > 0 }
    val sections = ReiCommunityScope.visibleSections(
        kind = effectiveKind,
        completeRequested = completo,
        hasMedia = mediaId != null,
    )

    // Listas so sao buscadas no "tudo" explicito (ou na caixinha que
    // ja era o pedido daquela lista). Abrir o item unico nao busca.
    LaunchedEffect(completo, effectiveKind, mediaId, listsKey, reloadKey) {
        if (mediaId == null) return@LaunchedEffect
        if (ReiCommunityScope.shouldFetchReviews(
                effectiveKind, completo, hasMedia = true,
            ) && reviews == null && reviewsError == null
        ) {
            when (val r = gateway.comunidadeReviews(
                title = headerTitle(args, loaded),
                knownId = mediaId,
            )) {
                is AiResult.Ok -> reviews = r.value.reviews
                is AiResult.Empty -> reviewsError = r.message
                is AiResult.Failure -> reviewsError = r.message
            }
        }
        if (ReiCommunityScope.shouldFetchThreads(
                effectiveKind, completo, hasMedia = true,
            ) && threads == null && threadsError == null
        ) {
            when (val r = gateway.comunidadeForum(
                title = headerTitle(args, loaded),
                knownId = mediaId,
            )) {
                is AiResult.Ok -> threads = r.value.threads
                is AiResult.Empty -> threadsError = r.message
                is AiResult.Failure -> threadsError = r.message
            }
        }
    }

    // Topico/review tocado numa lista: vira o item unico da tela.
    LaunchedEffect(pendingThreadId, pendingReviewId) {
        val threadId = pendingThreadId
        val reviewId = pendingReviewId
        if (threadId != null) {
            when (val r = gateway.comunidadeTopico(threadId)) {
                is AiResult.Ok ->
                    loaded = loaded.copy(thread = r.value, error = null)
                is AiResult.Empty ->
                    loaded = loaded.copy(error = r.message)
                is AiResult.Failure ->
                    loaded = loaded.copy(error = r.message)
            }
            loading = false
            pendingThreadId = null
        }
        if (reviewId != null) {
            when (val r = gateway.comunidadeReview(reviewId)) {
                is AiResult.Ok ->
                    loaded = loaded.copy(review = r.value, error = null)
                is AiResult.Empty ->
                    loaded = loaded.copy(error = r.message)
                is AiResult.Failure ->
                    loaded = loaded.copy(error = r.message)
            }
            loading = false
            pendingReviewId = null
        }
    }

    val onOpenThread: (Int) -> Unit = { threadId ->
        // Tocar num topico abre so ele, mesmo vindo do "tudo".
        completo = false
        if (args.kind == ReiLinkKind.FORUM) {
            singleKindName = ReiLinkKind.THREAD.name
        }
        notice = null
        externalUrl = "https://anilist.co/forum/thread/$threadId"
        loaded = loaded.copy(thread = null, error = null)
        loading = true
        pendingThreadId = threadId
    }
    val onOpenReview: (Int) -> Unit = { reviewId ->
        completo = false
        if (args.kind == ReiLinkKind.REVIEWS) {
            singleKindName = ReiLinkKind.REVIEW.name
        }
        notice = null
        externalUrl = "https://anilist.co/review/$reviewId"
        loaded = loaded.copy(review = null, error = null)
        loading = true
        pendingReviewId = reviewId
    }
    val onRetryLists: () -> Unit = {
        reviews = null
        reviewsError = null
        threads = null
        threadsError = null
        listsKey++
    }

    Column(
        Modifier
            .fillMaxSize()
            .testTag("rei-community-screen"),
    ) {
        ReiCommunityTopBar(kind = effectiveKind, onBack = onBack)
        ReiCommunityHeader(args = args, header = loaded.header)
        LazyColumn(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("rei-community-single")
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (singleKind != null) {
                item {
                    TextButton(
                        onClick = {
                            singleKindName = null
                            externalUrl = args.url
                            loaded = loaded.copy(
                                thread = null,
                                review = null,
                                error = null,
                            )
                        },
                        modifier = Modifier
                            .testTag("rei-community-back-to-list"),
                    ) {
                        Text(
                            if (args.kind == ReiLinkKind.FORUM) {
                                "← Voltar pra lista de tópicos"
                            } else {
                                "← Voltar pra lista de reviews"
                            },
                            fontFamily = FontFamily.SansSerif,
                        )
                    }
                }
            }
            sections.forEach { section ->
                when (section) {
                    ReiCommunitySection.TOPICO -> reiThreadSection(
                        loading = loading,
                        loaded = loaded,
                        onRetry = { reloadKey++ },
                    )
                    ReiCommunitySection.REVIEW -> reiReviewSection(
                        loading = loading,
                        loaded = loaded,
                        onRetry = { reloadKey++ },
                    )
                    ReiCommunitySection.ATIVIDADE ->
                        reiActivitySection(args)
                    ReiCommunitySection.RESUMO -> reiSummarySection(
                        args = args,
                        loaded = loaded,
                        reviews = reviews,
                        threads = threads,
                    )
                    ReiCommunitySection.REVIEWS -> reiReviewsSection(
                        title = if (effectiveKind == ReiLinkKind.REVIEWS) {
                            "Reviews"
                        } else {
                            "Outras reviews"
                        },
                        reviews = reviews,
                        error = reviewsError,
                        excludeId = loaded.review?.id,
                        onRetry = onRetryLists,
                        onOpenReview = onOpenReview,
                    )
                    ReiCommunitySection.FORUM -> reiForumSection(
                        title = "Tópicos do fórum",
                        emptyText = if (effectiveKind == ReiLinkKind.FORUM) {
                            "Não achei tópico desse anime no fórum " +
                                "do AniList agora."
                        } else {
                            "Não achei outro tópico desse anime no " +
                                "fórum do AniList agora."
                        },
                        threads = threads,
                        error = threadsError,
                        excludeId = loaded.thread?.id,
                        onRetry = onRetryLists,
                        onOpenThread = onOpenThread,
                    )
                }
            }
            if (ReiCommunityScope.canRequestComplete(
                    effectiveKind, hasMedia = mediaId != null,
                )
            ) {
                item {
                    if (completo) {
                        ReiCommunityCompleteActions(
                            mediaId = mediaId,
                            onOpenDetails = onOpenDetails,
                            onCollapse = { completo = false },
                        )
                    } else {
                        ReiCommunityRequestComplete(
                            kind = effectiveKind,
                            onRequest = { completo = true },
                        )
                    }
                }
            }
        }
        notice?.let {
            Text(
                it,
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ReiCommunityFooter(
            externalUrl = externalUrl,
            onExternalError = {
                notice = "Não consegui abrir o AniList neste aparelho."
            },
        )
    }
}

private fun headerTitle(
    args: ReiCommunityArgs,
    loaded: ReiCommunityLoaded,
): String = loaded.header?.title?.takeIf { it.isNotBlank() }
    ?: args.mediaTitle.takeIf { it.isNotBlank() }
    ?: args.title

/** Abertura: so o detalhe do item + cabecalho se faltar titulo/capa. */
private suspend fun loadCommunityInitial(
    gateway: ReiIaGateway,
    args: ReiCommunityArgs,
): ReiCommunityLoaded {
    var thread: AiCommunityThreadDetail? = null
    var review: AiCommunityReviewDetail? = null
    var error: String? = null
    when (args.kind) {
        ReiLinkKind.THREAD -> when (
            val r = gateway.comunidadeTopico(args.itemId)
        ) {
            is AiResult.Ok -> thread = r.value
            is AiResult.Empty -> error = r.message
            is AiResult.Failure -> error = r.message
        }
        ReiLinkKind.REVIEW -> when (
            val r = gateway.comunidadeReview(args.itemId)
        ) {
            is AiResult.Ok -> review = r.value
            is AiResult.Empty -> error = r.message
            is AiResult.Failure -> error = r.message
        }
        else -> Unit // ACTIVITY/FORUM/REVIEWS: sem detalhe por id.
    }
    val mediaId = review?.mediaId?.takeIf { it > 0 }
        ?: args.mediaId.takeIf { it > 0 }
    val needsHeader = mediaId != null &&
        (args.mediaTitle.isBlank() || args.coverUrl.isBlank() ||
            (review?.mediaId != null && review.mediaId != args.mediaId))
    var header: AiAnimeCard? = null
    if (needsHeader && mediaId != null) {
        when (val r = gateway.comunidadeCabecalho(mediaId)) {
            is AiResult.Ok -> header = r.value
            is AiResult.Empty -> if (error == null) error = r.message
            is AiResult.Failure -> if (error == null) error = r.message
        }
    }
    return ReiCommunityLoaded(header, thread, review, error)
}

@Composable
private fun ReiCommunityTopBar(kind: ReiLinkKind, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Voltar para a conversa com o Rei",
            )
        }
        Text(
            when (kind) {
                ReiLinkKind.THREAD -> "Tópico"
                ReiLinkKind.REVIEW -> "Review"
                ReiLinkKind.ACTIVITY -> "Atividade"
                ReiLinkKind.FORUM -> "Fórum"
                ReiLinkKind.REVIEWS -> "Reviews"
                ReiLinkKind.EXTERNAL -> "Comunidade do AniList"
            },
            Modifier.weight(1f).semantics { heading() },
            fontFamily = FontFamily.SansSerif,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ReiCommunityExternalButton(
    externalUrl: String,
    onError: () -> Unit,
) {
    if (!externalUrl.startsWith("https://anilist.co/")) return
    val context = LocalContext.current
    TextButton(onClick = {
        val opened = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(externalUrl)),
            )
        }.isSuccess
        if (!opened) onError()
    }) {
        Text("Abrir no AniList ↗", fontFamily = FontFamily.SansSerif)
    }
}

/** Contexto minimo do anime: capa + titulo principal, nada alem. */
@Composable
private fun ReiCommunityHeader(
    args: ReiCommunityArgs,
    header: AiAnimeCard?,
) {
    val title = header?.title?.takeIf { it.isNotBlank() }
        ?: args.mediaTitle.takeIf { it.isNotBlank() }
        ?: when (args.kind) {
            ReiLinkKind.THREAD, ReiLinkKind.FORUM ->
                "Fórum da comunidade do AniList"
            ReiLinkKind.ACTIVITY -> "Feed da comunidade do AniList"
            else -> args.title
        }
    val cover = header?.coverUrl?.takeIf { it.isNotBlank() }
        ?: args.coverUrl.takeIf { it.isNotBlank() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cover != null) {
            ReiCommunityCover(cover, title)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                Modifier.semantics { heading() },
                fontFamily = FontFamily.SansSerif,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "comunidade do AniList · somente leitura",
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun ReiCommunityCover(coverUrl: String, title: String) {
    var failed by remember(coverUrl) { mutableStateOf(false) }
    Box(
        Modifier
            .size(width = 72.dp, height = 104.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            // Capa que falhou vira icone honesto, nunca preto.
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            AsyncImage(
                model = coverUrl,
                contentDescription = "Capa de $title",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { failed = true },
            )
        }
    }
}

@Composable
private fun ReiCommunityFooter(
    externalUrl: String,
    onExternalError: () -> Unit,
) {
    HorizontalDivider()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Somente leitura · comunidade do AniList",
            Modifier.weight(1f),
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ReiCommunityExternalButton(externalUrl, onExternalError)
    }
}

/** Pedido explicito do completo: sem tocar aqui, nada alem do item. */
@Composable
private fun ReiCommunityRequestComplete(
    kind: ReiLinkKind,
    onRequest: () -> Unit,
) {
    val single = when (kind) {
        ReiLinkKind.THREAD -> "este tópico"
        ReiLinkKind.REVIEW -> "esta review"
        else -> "esta atividade"
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("rei-community-complete")
            .semantics {
                role = Role.Button
                contentDescription =
                    "Ver tudo da comunidade do AniList: resumo, " +
                        "outras reviews e tópicos do fórum"
            }
            .clickable { onRequest() },
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "Ver tudo da comunidade",
                fontFamily = FontFamily.SansSerif,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Resumo, outras reviews e tópicos do fórum — " +
                    "só se você quiser. Por enquanto, só $single.",
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReiCommunityCompleteActions(
    mediaId: Int?,
    onOpenDetails: (Int) -> Unit,
    onCollapse: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (mediaId != null) {
            TextButton(onClick = { onOpenDetails(mediaId) }) {
                Text(
                    "Ver detalhes do anime",
                    fontFamily = FontFamily.SansSerif,
                )
            }
        }
        TextButton(
            onClick = onCollapse,
            modifier = Modifier.testTag("rei-community-collapse"),
        ) {
            Text(
                "Mostrar só o item que eu abri",
                fontFamily = FontFamily.SansSerif,
            )
        }
    }
}

@Composable
private fun ReiCommunityLoading() {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(
            "Consultando a comunidade do AniList…",
            fontFamily = FontFamily.SansSerif,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReiCommunityError(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(message, fontFamily = FontFamily.SansSerif, fontSize = 15.sp)
        TextButton(onClick = onRetry) {
            Text("Tentar de novo", fontFamily = FontFamily.SansSerif)
        }
    }
}

@Composable
private fun ReiCommunitySectionTitle(text: String, tag: String) {
    Text(
        text,
        Modifier
            .testTag(tag)
            .semantics { heading() },
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun ReiCommunityKicker(text: String) {
    Text(
        text,
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun LazyListScope.reiThreadSection(
    loading: Boolean,
    loaded: ReiCommunityLoaded,
    onRetry: () -> Unit,
) {
    if (loading) {
        item { ReiCommunityLoading() }
        return
    }
    val thread = loaded.thread
    if (thread == null) {
        item {
            ReiCommunityError(
                loaded.error
                    ?: "Não consegui abrir esse tópico agora.",
                onRetry,
            )
        }
        return
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ReiCommunityKicker("Tópico · comunidade do AniList")
            Text(
                thread.title +
                    ReiCommunitySummary.languageSuffix(
                        thread.translated,
                        en = false,
                    ),
                Modifier
                    .testTag("rei-community-section-topico")
                    .semantics { heading() },
                fontFamily = FontFamily.SansSerif,
                fontSize = 19.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.SemiBold,
            )
            ReiCommunityMetaLine(
                listOfNotNull(
                    thread.userName?.let { "por $it" },
                    thread.replyCount?.let {
                        if (it == 1) "1 resposta" else "$it respostas"
                    },
                ),
            )
            if (reiThreadMaySpoil(thread.title)) {
                Text(
                    "Pode ter spoiler — lê por sua conta.",
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (thread.body.isNotBlank()) {
                Text(
                    thread.body,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
            } else if (thread.comments.isEmpty()) {
                Text(
                    "Esse tópico veio sem texto de abertura e sem " +
                        "comentários públicos agora.",
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
            }
        }
    }
    if (thread.comments.isNotEmpty()) {
        item {
            ReiCommunitySectionTitle(
                "Comentários · ${thread.comments.size}",
                "rei-community-comments",
            )
        }
        items(thread.comments) { comment ->
            ReiCommunityTextCard(
                title = comment.userName ?: "Usuário do AniList",
                body = comment.comment +
                    ReiCommunitySummary.languageSuffix(
                        comment.translated,
                        en = false,
                    ),
            )
        }
    } else if (thread.commentsUnavailable) {
        item {
            Text(
                "Não consegui carregar os comentários agora.",
                fontFamily = FontFamily.SansSerif,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun reiThreadMaySpoil(title: String): Boolean =
    Regex(
        "(?i)\\b(episode|epis[oó]dio|ep)\\s*\\d+\\b|spoiler",
    ).containsMatchIn(title)

private fun LazyListScope.reiReviewSection(
    loading: Boolean,
    loaded: ReiCommunityLoaded,
    onRetry: () -> Unit,
) {
    if (loading) {
        item { ReiCommunityLoading() }
        return
    }
    val review = loaded.review
    if (review == null) {
        item {
            ReiCommunityError(
                loaded.error
                    ?: "Não consegui abrir essa review agora.",
                onRetry,
            )
        }
        return
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ReiCommunityKicker("Review · comunidade do AniList")
            val heading = review.summary.trim()
            val body = review.body.trim()
            if (heading.isNotBlank() && heading != body) {
                Text(
                    heading +
                        ReiCommunitySummary.languageSuffix(
                            review.translated,
                            en = false,
                        ),
                    Modifier
                        .testTag("rei-community-section-review")
                        .semantics { heading() },
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 19.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            ReiCommunityMetaLine(
                listOfNotNull(
                    review.userName?.let { "por $it" },
                    ReiCommunitySummary.scoreLabel(review.score)
                        ?.let { "nota $it" },
                ),
            )
            val text = body.ifBlank { heading }
            if (text.isNotBlank()) {
                Text(
                    text +
                        if (heading.isBlank() || heading == body) {
                            ReiCommunitySummary.languageSuffix(
                                review.translated,
                                en = false,
                            )
                        } else {
                            ""
                        },
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
            } else {
                Text(
                    "Essa review veio sem texto público agora.",
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
            }
        }
    }
}

private fun LazyListScope.reiActivitySection(args: ReiCommunityArgs) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ReiCommunityKicker("Atividade · comunidade do AniList")
            Text(
                args.title,
                Modifier
                    .testTag("rei-community-section-atividade")
                    .semantics { heading() },
                fontFamily = FontFamily.SansSerif,
                fontSize = 19.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (args.subtitle.isNotBlank()) {
                Text(
                    args.subtitle,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
            }
        }
    }
}

/** Resumo so dentro do "tudo" explicito, de dado real ja retornado. */
private fun LazyListScope.reiSummarySection(
    args: ReiCommunityArgs,
    loaded: ReiCommunityLoaded,
    reviews: List<AiCommunityReview>?,
    threads: List<AiCommunityThread>?,
) {
    val score = loaded.header?.scoreLabel?.takeIf { it.isNotBlank() }
        ?: args.scoreLabel.takeIf { it.isNotBlank() }
    val lines = ReiCommunitySummary.lines(
        mediaTitle = loaded.header?.title
            ?: args.mediaTitle.takeIf { it.isNotBlank() },
        averageScore = null, // nota real entra pela linha score acima
        reviewCount = reviews?.size,
        threadCount = threads?.size,
        topReview = reviews?.firstOrNull(),
        topThread = threads?.firstOrNull(),
        activityLine = null,
    )
    item {
        ReiCommunitySectionTitle(
            "Resumo do que o pessoal fala",
            "rei-community-section-resumo",
        )
    }
    if (score != null) {
        item {
            Text(
                "$score na comunidade do AniList",
                fontFamily = FontFamily.SansSerif,
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
        }
    }
    items(lines) { line ->
        Text(
            "• $line",
            fontFamily = FontFamily.SansSerif,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
    }
}

private fun LazyListScope.reiReviewsSection(
    title: String,
    reviews: List<AiCommunityReview>?,
    error: String?,
    excludeId: Int?,
    onRetry: () -> Unit,
    onOpenReview: (Int) -> Unit,
) {
    item {
        ReiCommunitySectionTitle(title, "rei-community-section-reviews")
    }
    val visible = reviews?.filter { it.id == null || it.id != excludeId }
    when {
        error != null && reviews == null -> item {
            ReiCommunityError(error, onRetry)
        }
        visible == null -> item { ReiCommunityLoading() }
        visible.isEmpty() -> item {
            Text(
                if (title == "Reviews") {
                    "Ainda não tem review pública desse anime no AniList."
                } else {
                    "Nenhuma outra review pública desse anime agora."
                },
                fontFamily = FontFamily.SansSerif,
                fontSize = 15.sp,
            )
        }
        else -> items(visible) { review ->
            ReiCommunityTextCard(
                title = listOfNotNull(
                    review.userName ?: "Usuário do AniList",
                    ReiCommunitySummary.scoreLabel(review.score)
                        ?.let { "nota $it" },
                ).joinToString(" · "),
                body = review.summary +
                    ReiCommunitySummary.languageSuffix(
                        review.translated,
                        en = false,
                    ),
                onClick = review.id?.takeIf { it > 0 }
                    ?.let { id -> { onOpenReview(id) } },
            )
        }
    }
}

private fun LazyListScope.reiForumSection(
    title: String,
    emptyText: String,
    threads: List<AiCommunityThread>?,
    error: String?,
    excludeId: Int?,
    onRetry: () -> Unit,
    onOpenThread: (Int) -> Unit,
) {
    item {
        ReiCommunitySectionTitle(title, "rei-community-section-forum")
    }
    val visible = threads?.filter { it.id == null || it.id != excludeId }
    when {
        error != null && threads == null -> item {
            ReiCommunityError(error, onRetry)
        }
        visible == null -> item { ReiCommunityLoading() }
        visible.isEmpty() -> item {
            Text(
                emptyText,
                fontFamily = FontFamily.SansSerif,
                fontSize = 15.sp,
            )
        }
        else -> items(visible) { thread ->
            ReiCommunityTextCard(
                title = thread.title +
                    ReiCommunitySummary.languageSuffix(
                        thread.translated,
                        en = false,
                    ),
                body = listOfNotNull(
                    thread.userName?.let { "por $it" },
                    thread.replyCount?.let {
                        if (it == 1) "1 resposta" else "$it respostas"
                    },
                ).joinToString(" · "),
                onClick = thread.id?.takeIf { it > 0 }
                    ?.let { id -> { onOpenThread(id) } },
            )
        }
    }
}

@Composable
private fun ReiCommunityMetaLine(parts: List<String>) {
    if (parts.isEmpty()) return
    Text(
        parts.joinToString(" · "),
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ReiCommunityTextCard(
    title: String,
    body: String,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (onClick != null) {
                    Modifier
                        .semantics {
                            role = Role.Button
                            contentDescription = "Abrir só este item: $title"
                        }
                        .clickable { onClick() }
                } else {
                    Modifier
                },
            ),
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                title,
                fontFamily = FontFamily.SansSerif,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (body.isNotBlank()) {
                Text(
                    body,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
