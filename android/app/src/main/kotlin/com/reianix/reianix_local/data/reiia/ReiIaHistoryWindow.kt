package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.data.artwork.validReiAnixArtworkHttpUrl

/**
 * Janela inicial da conversa + tetos puros (testaveis na JVM).
 *
 * Regressao Galaxy A15 (2026-12-24): abrir o Rei com historico
 * grande compunha as 200 mensagens de uma vez (capas 150x216 na
 * LazyColumn desde o topo) e o app fechava. A abertura agora
 * renderiza so as ultimas [INITIAL] mensagens; "ver anteriores"
 * expande em levas de [EXPAND] sem mudar o visual aprovado.
 */
object ReiIaHistoryWindow {
    const val INITIAL = 30
    const val EXPAND = 60
    const val MAX_LINK_BOXES = 8
    const val MAX_LINK_TITLE = 160
    const val MAX_LINK_SUBTITLE = 80
    const val MAX_LINK_URL = 200
    const val MAX_LINK_MEDIA_TITLE = 120
    const val MAX_LINK_COVER = 200
    const val MAX_LINK_SCORE = 16
    // Mesmo teto maximo da resposta (multi
    // numerada): tela/historico/store nunca
    // cortam em 4000 o que o teto novo de
    // 12000/16000/24000 permitiu (QA 10829).
    const val MAX_TEXT =
        ReiRespostaCurta.TETO_CHARS_MULTI_MAX
    const val MAX_CHIPS = 6
    const val MAX_CHIP = 120

    data class Window(
        val messages: List<ReiIaMessage>,
        val hiddenCount: Int,
        val totalDistinct: Int,
    )

    /** Ultimas [visibleCount] mensagens, IDs duplicados fora. */
    fun window(
        all: List<ReiIaMessage>,
        visibleCount: Int,
    ): Window {
        val distinct = all.distinctBy { it.id }
        val visible = visibleCount.coerceIn(
            0, distinct.size,
        )
        return Window(
            messages = distinct.takeLast(visible),
            hiddenCount = distinct.size - visible,
            totalDistinct = distinct.size,
        )
    }

    /** Proxima leva ao tocar "ver anteriores". */
    fun expanded(
        visibleCount: Int,
        totalDistinct: Int,
    ): Int = minOf(
        totalDistinct,
        maxOf(visibleCount, INITIAL) + EXPAND,
    )

    /**
     * Indice na LazyColumn da ultima mensagem da janela,
     * contando o botao "ver anteriores" quando ele existe.
     * Coerente com o distinctBy da janela (nunca aponta pra
     * fora da lista composta).
     */
    fun scrollTargetIndex(
        windowSize: Int,
        hasEarlierButton: Boolean,
        busy: Boolean,
    ): Int {
        if (windowSize <= 0) return 0
        val header = if (hasEarlierButton) 1 else 0
        val last = header + windowSize - 1
        return if (busy) last + 1 else last
    }

    /**
     * Identidade inferida da URL publica (historico antigo, so
     * t/s/u): thread/activity/review do AniList viram caixinha
     * interna; qualquer outra URL e EXTERNAL (fallback atual).
     * Nunca inventa id: fora do padrao, sem id.
     */
    fun inferLinkIdentity(url: String): Pair<ReiLinkKind, Int?> {
        val match = Regex(
            "^https://anilist\\.co/" +
                "(forum/thread|activity|review)/(\\d+)(?:[/?#].*)?$",
        ).matchEntire(url.trim()) ?: return ReiLinkKind.EXTERNAL to null
        val id = match.groupValues[2].toIntOrNull()
            ?.takeIf { it > 0 } ?: return ReiLinkKind.EXTERNAL to null
        val kind = when (match.groupValues[1]) {
            "forum/thread" -> ReiLinkKind.THREAD
            "activity" -> ReiLinkKind.ACTIVITY
            else -> ReiLinkKind.REVIEW
        }
        return kind to id
    }

    /** Caixinha abre dentro do ReiAnix? Sem id valido, nao. */
    fun isInternal(box: ReiLinkBox): Boolean =
        box.kind != ReiLinkKind.EXTERNAL &&
            (box.itemId ?: 0) > 0

    /** Tetos de caixinha: texto/URL/capa nunca gigantes nem inseguros. */
    fun capLinkBoxes(
        boxes: List<ReiLinkBox>,
    ): List<ReiLinkBox> = boxes.take(MAX_LINK_BOXES).map { box ->
        val inferred = inferLinkIdentity(box.url)
        val kind: ReiLinkKind
        val itemId: Int?
        when {
            box.kind != ReiLinkKind.EXTERNAL &&
                (box.itemId ?: 0) > 0 -> {
                kind = box.kind
                itemId = box.itemId
            }
            // Id presente mas invalido (0/negativo): a
            // identidade foi negada, nao ressuscita da URL
            // (rotaInterna: sem id valido, sem rota interna
            // inventada). Kind fica, itemId vira null.
            box.itemId != null -> {
                kind = box.kind
                itemId = null
            }
            // Caixinha de formato novo (mediaId so existe
            // nela) marcada EXTERNAL sem itemId: externa de
            // proposito, nao infere rota da URL. So a antiga
            // (sem mediaId, so t/s/u e exibicao) infere
            // kind/id da URL, como no historico legado.
            box.kind == ReiLinkKind.EXTERNAL &&
                box.mediaId != null -> {
                kind = ReiLinkKind.EXTERNAL
                itemId = null
            }
            else -> {
                kind = inferred.first
                itemId = inferred.second
            }
        }
        box.copy(
            title = box.title.take(MAX_LINK_TITLE),
            subtitle = box.subtitle
                ?.take(MAX_LINK_SUBTITLE)
                ?.ifBlank { null },
            url = box.url.take(MAX_LINK_URL),
            kind = kind,
            itemId = itemId,
            mediaId = box.mediaId?.takeIf { it > 0 },
            mediaTitle = box.mediaTitle
                ?.take(MAX_LINK_MEDIA_TITLE)
                ?.ifBlank { null },
            coverUrl = box.coverUrl
                ?.takeIf { it.length <= MAX_LINK_COVER }
                ?.let { validReiAnixArtworkHttpUrl(it) },
            scoreLabel = box.scoreLabel
                ?.take(MAX_LINK_SCORE)
                ?.ifBlank { null },
        )
    }

    /** Tetos de uma mensagem vindos de historico/resposta. */
    fun capMessage(message: ReiIaMessage): ReiIaMessage =
        message.copy(
            text = message.text.take(MAX_TEXT),
            cards = message.cards.take(REI_MAX_CARDS),
            chips = message.chips.take(MAX_CHIPS)
                .map { it.take(MAX_CHIP) },
            linkBoxes = capLinkBoxes(message.linkBoxes),
            memoryProposal = message.memoryProposal
                ?.take(200),
        )

    /**
     * Resumo retido de conversa nao-ativa na abertura: so a
     * primeira fala do usuario (titulo do historico) e a
     * ultima mensagem (previa). O resto fica no disco e so
     * volta inteiro ao abrir aquela conversa.
     */
    fun summaryMessages(
        firstUser: ReiIaMessage?,
        last: ReiIaMessage?,
    ): List<ReiIaMessage> = listOfNotNull(
        firstUser?.let {
            it.copy(
                text = it.text.take(200),
                cards = emptyList(),
                chips = emptyList(),
                linkBoxes = emptyList(),
                memoryProposal = null,
            )
        },
        last?.let {
            it.copy(
                text = it.text.take(200),
                cards = emptyList(),
                chips = emptyList(),
                linkBoxes = emptyList(),
                memoryProposal = null,
            )
        },
    ).distinctBy { it.id }
}
