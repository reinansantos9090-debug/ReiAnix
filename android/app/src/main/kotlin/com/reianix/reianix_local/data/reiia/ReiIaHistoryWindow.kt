package com.reianix.reianix_local.data.reiia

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
    const val MAX_TEXT = 4000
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

    /** Tetos de caixinha: titulo/subtitulo/URL nunca gigantes. */
    fun capLinkBoxes(
        boxes: List<ReiLinkBox>,
    ): List<ReiLinkBox> = boxes.take(MAX_LINK_BOXES).map {
        it.copy(
            title = it.title.take(MAX_LINK_TITLE),
            subtitle = it.subtitle
                ?.take(MAX_LINK_SUBTITLE)
                ?.ifBlank { null },
            url = it.url.take(MAX_LINK_URL),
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
