package com.reianix.reianix_local.data.reiia

/**
 * Escopo da tela da comunidade (frente2-topico, ordem 2026-12-25):
 * tocar na caixinha abre SO o topico/review/atividade pedido, em tela
 * completa e organizada, sem abas Resumo/Topico/Reviews/Forum
 * mostrando tudo. O resto (resumo, outras reviews, topicos do forum)
 * so aparece — e so e buscado — quando o usuario pede explicitamente
 * ("Ver tudo da comunidade"). Funcao pura (JVM) pra tela nao decidir
 * escopo no olho e o harness provar sem aparelho.
 */
enum class ReiCommunitySection {
    TOPICO, REVIEW, ATIVIDADE, RESUMO, REVIEWS, FORUM,
}

object ReiCommunityScope {

    /**
     * Secoes visiveis, na ordem da tela. Sem pedido explicito de
     * "tudo" ([completeRequested] = false), e sempre uma secao so: a
     * do item tocado. FORUM/REVIEWS ja sao o pedido explicito da
     * lista, entao mostram so aquela lista (nunca expandem sozinhos
     * pro resto). Sem anime ligado ([hasMedia] = false) nao ha
     * "tudo" honesto pra mostrar, entao nem com pedido expande.
     */
    fun visibleSections(
        kind: ReiLinkKind,
        completeRequested: Boolean,
        hasMedia: Boolean,
    ): List<ReiCommunitySection> {
        val single = when (kind) {
            ReiLinkKind.THREAD -> ReiCommunitySection.TOPICO
            ReiLinkKind.REVIEW -> ReiCommunitySection.REVIEW
            ReiLinkKind.ACTIVITY -> ReiCommunitySection.ATIVIDADE
            ReiLinkKind.FORUM -> ReiCommunitySection.FORUM
            ReiLinkKind.REVIEWS -> ReiCommunitySection.REVIEWS
            ReiLinkKind.EXTERNAL -> return emptyList()
        }
        val canExpand = completeRequested && hasMedia &&
            kind != ReiLinkKind.FORUM && kind != ReiLinkKind.REVIEWS
        if (!canExpand) return listOf(single)
        return listOf(
            single,
            ReiCommunitySection.RESUMO,
            ReiCommunitySection.REVIEWS,
            ReiCommunitySection.FORUM,
        )
    }

    /** O botao "Ver tudo da comunidade" so existe se pode expandir. */
    fun canRequestComplete(kind: ReiLinkKind, hasMedia: Boolean): Boolean =
        hasMedia && kind != ReiLinkKind.FORUM &&
            kind != ReiLinkKind.REVIEWS && kind != ReiLinkKind.EXTERNAL

    /**
     * Busca da lista de reviews: so no "tudo" explicito, ou quando a
     * propria caixinha ja era o pedido da lista de reviews. Abrir um
     * topico/review unico nunca dispara essa chamada.
     */
    fun shouldFetchReviews(
        kind: ReiLinkKind,
        completeRequested: Boolean,
        hasMedia: Boolean,
    ): Boolean = hasMedia &&
        (kind == ReiLinkKind.REVIEWS ||
            (completeRequested && canRequestComplete(kind, hasMedia)))

    /** Idem pra lista de topicos do forum. */
    fun shouldFetchThreads(
        kind: ReiLinkKind,
        completeRequested: Boolean,
        hasMedia: Boolean,
    ): Boolean = hasMedia &&
        (kind == ReiLinkKind.FORUM ||
            (completeRequested && canRequestComplete(kind, hasMedia)))
}
