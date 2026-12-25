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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.semantics.heading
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
import com.reianix.reianix_local.data.reiia.ReiCommunitySummary
import com.reianix.reianix_local.data.reiia.ReiIaGateway
import com.reianix.reianix_local.data.reiia.ReiLinkKind
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.ReiCommunityArgs
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel

/**
 * Tela interna da comunidade (frente 5/10, ordem Reinan 2026-12-24):
 * caixinha de topico/review/feed abre AQUI, nativo, sem WebView.
 * Somente leitura, sem conta, nenhuma acao no app alem de voltar e
 * ver detalhes; "Abrir no AniList" e fallback, nunca o caminho
 * principal. Composables pequenos em arquivo proprio
 * (anti-VerifyError — nada de crescer ReiIaRoute/MessageBubble).
 * Abertura: no maximo 2 chamadas (detalhe do item + cabecalho se
 * faltar titulo/capa); Reviews/Forum so buscam ao abrir a aba, tudo
 * pelo gateway/cache/cooldown que o chat ja usa.
 */

private enum class ReiCommunityTab(val label: String) {
    RESUMO("Resumo"),
    TOPICO("Tópico"),
    REVIEWS("Reviews"),
    FORUM("Fórum"),
}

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
    var tabName by rememberSaveable(args.kind, args.itemId) {
        mutableStateOf(ReiCommunityTab.RESUMO.name)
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
    var notice by remember { mutableStateOf<String?>(null) }
    var pendingThreadId by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingReviewId by rememberSaveable { mutableStateOf<Int?>(null) }

    LaunchedEffect(args.kind, args.itemId, reloadKey) {
        loading = true
        loaded = loadCommunityInitial(gateway, args)
        loading = false
    }
    val tab = ReiCommunityTab.entries
        .firstOrNull { it.name == tabName } ?: ReiCommunityTab.RESUMO
    val mediaId = loaded.review?.mediaId?.takeIf { it > 0 }
        ?: args.mediaId.takeIf { it > 0 }
    LaunchedEffect(tab, mediaId, reloadKey) {
        if (mediaId == null) return@LaunchedEffect
        if (tab == ReiCommunityTab.REVIEWS && reviews == null &&
            reviewsError == null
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
        if (tab == ReiCommunityTab.FORUM && threads == null &&
            threadsError == null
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

    // Fetch de topico/review tocado na lista (mesma tela).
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
            pendingReviewId = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .testTag("rei-community-screen"),
    ) {
        ReiCommunityTopBar(
            onBack = onBack,
            externalUrl = args.url,
            onExternalError = {
                notice = "Não consegui abrir o AniList neste aparelho."
            },
        )
        ReiCommunityHeader(
            args = args,
            header = loaded.header,
            mediaId = mediaId,
            onOpenDetails = onOpenDetails,
        )
        ReiCommunityTabs(
            args = args,
            mediaId = mediaId,
            selected = tab,
            onSelect = { tabName = it.name },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            ReiCommunityTabBody(
                args = args,
                tab = tab,
                loading = loading,
                loaded = loaded,
                reviews = reviews,
                reviewsError = reviewsError,
                threads = threads,
                threadsError = threadsError,
                onRetry = { reloadKey++ },
                onOpenThread = { threadId ->
                    tabName = ReiCommunityTab.TOPICO.name
                    notice = null
                    // Troca o topico na mesma tela, sem empilhar rota.
                    loaded = loaded.copy(thread = null, error = null)
                    loading = true
                    // O fetch roda no efeito abaixo via chave do topico.
                    pendingThreadId = threadId
                },
                onOpenReview = { reviewId ->
                    pendingReviewId = reviewId
                },
            )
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
            externalUrl = args.url,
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

/** Abertura: detalhe do item + cabecalho so se faltar titulo/capa. */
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
private fun ReiCommunityTopBar(
    onBack: () -> Unit,
    externalUrl: String,
    onExternalError: () -> Unit,
) {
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
            "Comunidade do AniList",
            Modifier.weight(1f).semantics { heading() },
            fontFamily = FontFamily.SansSerif,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        ReiCommunityExternalButton(externalUrl, onExternalError)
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

@Composable
private fun ReiCommunityHeader(
    args: ReiCommunityArgs,
    header: AiAnimeCard?,
    mediaId: Int?,
    onOpenDetails: (Int) -> Unit,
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
    val score = header?.scoreLabel?.takeIf { it.isNotBlank() }
        ?: args.scoreLabel.takeIf { it.isNotBlank() }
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
            val meta = listOfNotNull(
                score,
                "comunidade do AniList",
            ).joinToString(" · ")
            Text(
                meta,
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (mediaId != null) {
                TextButton(onClick = { onOpenDetails(mediaId) }) {
                    Text(
                        "Ver detalhes do anime",
                        fontFamily = FontFamily.SansSerif,
                    )
                }
            }
        }
    }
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
private fun ReiCommunityTabs(
    args: ReiCommunityArgs,
    mediaId: Int?,
    selected: ReiCommunityTab,
    onSelect: (ReiCommunityTab) -> Unit,
) {
    val tabs = buildList {
        add(ReiCommunityTab.RESUMO)
        if (args.kind == ReiLinkKind.THREAD ||
            args.kind == ReiLinkKind.FORUM
        ) {
            add(ReiCommunityTab.TOPICO)
        }
        if (mediaId != null || args.kind == ReiLinkKind.REVIEW ||
            args.kind == ReiLinkKind.REVIEWS
        ) {
            add(ReiCommunityTab.REVIEWS)
        }
        if (mediaId != null) add(ReiCommunityTab.FORUM)
    }.distinct()
    val safeSelected = if (selected in tabs) {
        selected
    } else {
        ReiCommunityTab.RESUMO
    }
    ScrollableTabRow(
        selectedTabIndex = tabs.indexOf(safeSelected),
        edgePadding = 8.dp,
    ) {
        tabs.forEach { tab ->
            Tab(
                selected = tab == safeSelected,
                onClick = { onSelect(tab) },
                modifier = Modifier.testTag(
                    "rei-community-tab-${tab.name.lowercase()}",
                ),
                text = {
                    Text(
                        tab.label,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = if (tab == safeSelected) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Normal
                        },
                    )
                },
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

@Composable
private fun ReiCommunityLoading() {
    Row(
        Modifier.fillMaxWidth().padding(16.dp),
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
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(message, fontFamily = FontFamily.SansSerif, fontSize = 15.sp)
        TextButton(onClick = onRetry) {
            Text("Tentar de novo", fontFamily = FontFamily.SansSerif)
        }
    }
}

@Composable
private fun ReiCommunityTabBody(
    args: ReiCommunityArgs,
    tab: ReiCommunityTab,
    loading: Boolean,
    loaded: ReiCommunityLoaded,
    reviews: List<AiCommunityReview>?,
    reviewsError: String?,
    threads: List<AiCommunityThread>?,
    threadsError: String?,
    onRetry: () -> Unit,
    onOpenThread: (Int) -> Unit,
    onOpenReview: (Int) -> Unit,
) {
    when (tab) {
        ReiCommunityTab.RESUMO -> ReiCommunitySummaryTab(
            args = args,
            loading = loading,
            loaded = loaded,
            reviews = reviews,
            threads = threads,
            onRetry = onRetry,
        )
        ReiCommunityTab.TOPICO -> ReiCommunityThreadTab(
            loading = loading,
            loaded = loaded,
            onRetry = onRetry,
        )
        ReiCommunityTab.REVIEWS -> ReiCommunityReviewsTab(
            loaded = loaded,
            hasMedia = args.mediaId > 0 ||
                (loaded.review?.mediaId ?: 0) > 0,
            reviews = reviews,
            error = reviewsError,
            onRetry = onRetry,
            onOpenReview = onOpenReview,
        )
        ReiCommunityTab.FORUM -> ReiCommunityForumTab(
            threads = threads,
            error = threadsError,
            onRetry = onRetry,
            onOpenThread = onOpenThread,
        )
    }
}

@Composable
private fun ReiCommunitySummaryTab(
    args: ReiCommunityArgs,
    loading: Boolean,
    loaded: ReiCommunityLoaded,
    reviews: List<AiCommunityReview>?,
    threads: List<AiCommunityThread>?,
    onRetry: () -> Unit,
) {
    if (loading) {
        ReiCommunityLoading()
        return
    }
    val activityLine = if (args.kind == ReiLinkKind.ACTIVITY) {
        listOf(args.title, args.subtitle)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    } else {
        null
    }
    val lines = ReiCommunitySummary.lines(
        mediaTitle = loaded.header?.title
            ?: args.mediaTitle.takeIf { it.isNotBlank() },
        averageScore = null, // nota real vai no cabecalho (scoreLabel)
        reviewCount = reviews?.size,
        threadCount = threads?.size,
        topReview = loaded.review?.let {
            AiCommunityReview(
                summary = it.summary,
                score = it.score,
                userName = it.userName,
                translated = it.translated,
                id = it.id,
            )
        } ?: reviews?.firstOrNull(),
        topThread = loaded.thread?.let {
            AiCommunityThread(
                id = it.id,
                title = it.title,
                replyCount = it.replyCount,
                userName = it.userName,
                translated = it.translated,
            )
        } ?: threads?.firstOrNull(),
        activityLine = activityLine,
    )
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                "O que o pessoal fala",
                fontFamily = FontFamily.SansSerif,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        items(lines) { line ->
            Text(
                "• $line",
                fontFamily = FontFamily.SansSerif,
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
        }
        if (loaded.error != null) {
            item { ReiCommunityError(loaded.error, onRetry) }
        }
    }
}

@Composable
private fun ReiCommunityThreadTab(
    loading: Boolean,
    loaded: ReiCommunityLoaded,
    onRetry: () -> Unit,
) {
    if (loading) {
        ReiCommunityLoading()
        return
    }
    val thread = loaded.thread
    if (thread == null) {
        ReiCommunityError(
            loaded.error
                ?: "Escolhe um tópico na aba Fórum pra ler aqui dentro.",
            onRetry,
        )
        return
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    thread.title +
                        ReiCommunitySummary.languageSuffix(
                            thread.translated,
                            en = false,
                        ),
                    Modifier.semantics { heading() },
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                ReiCommunityMetaLine(
                    listOfNotNull(
                        thread.userName,
                        thread.replyCount?.let { "$it respostas" },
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
                        lineHeight = 21.sp,
                    )
                }
            }
        }
        if (thread.comments.isNotEmpty()) {
            item {
                Text(
                    "Comentários",
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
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
}

private fun reiThreadMaySpoil(title: String): Boolean =
    Regex(
        "(?i)\\b(episode|epis[oó]dio|ep)\\s*\\d+\\b|spoiler",
    ).containsMatchIn(title)

@Composable
private fun ReiCommunityReviewsTab(
    loaded: ReiCommunityLoaded,
    hasMedia: Boolean,
    reviews: List<AiCommunityReview>?,
    error: String?,
    onRetry: () -> Unit,
    onOpenReview: (Int) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        loaded.review?.let { detail ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Review" + ReiCommunitySummary.languageSuffix(
                            detail.translated,
                            en = false,
                        ),
                        Modifier.semantics { heading() },
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    ReiCommunityMetaLine(
                        listOfNotNull(
                            detail.userName,
                            ReiCommunitySummary.scoreLabel(detail.score)
                                ?.let { "nota $it" },
                        ),
                    )
                    Text(
                        detail.body.ifBlank { detail.summary },
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                    )
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                }
            }
        }
        when {
            error != null && reviews == null -> item {
                ReiCommunityError(error, onRetry)
            }
            reviews == null && !hasMedia -> item {
                Text(
                    "Essa review não trouxe o anime ligado, então " +
                        "não vou listar review de outro título.",
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 15.sp,
                )
            }
            reviews == null -> item { ReiCommunityLoading() }
            reviews.isEmpty() -> item {
                Text(
                    "Ainda não tem review pública desse anime no AniList.",
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 15.sp,
                )
            }
            else -> items(reviews) { review ->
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
}

@Composable
private fun ReiCommunityForumTab(
    threads: List<AiCommunityThread>?,
    error: String?,
    onRetry: () -> Unit,
    onOpenThread: (Int) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            error != null && threads == null -> item {
                ReiCommunityError(error, onRetry)
            }
            threads == null -> item { ReiCommunityLoading() }
            threads.isEmpty() -> item {
                Text(
                    "Não achei tópico desse anime no fórum do AniList agora.",
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 15.sp,
                )
            }
            else -> items(threads) { thread ->
                ReiCommunityTextCard(
                    title = thread.title +
                        ReiCommunitySummary.languageSuffix(
                            thread.translated,
                            en = false,
                        ),
                    body = listOfNotNull(
                        thread.userName,
                        thread.replyCount?.let { "$it respostas" },
                    ).joinToString(" · "),
                    onClick = thread.id?.takeIf { it > 0 }
                        ?.let { id -> { onOpenThread(id) } },
                )
            }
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
                    Modifier.clickable { onClick() }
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
