package com.reianix.reianix_local.data.reiia

import java.text.Normalizer

/**
 * Pensar antes de responder (ordem do Reinan 2026-12-22 15:43): se o Rei
 * não entendeu, ele pensa por mais tempo e tenta outras estratégias antes
 * de responder qualquer coisa ou perguntar de volta.
 *
 * Este objeto é puro (sem Android, sem rede) e decide duas coisas:
 *  1. [classify] — a resposta é direta, buscada, esclarecimento real com
 *     opções, incerta ou pergunta de volta genérica?
 *  2. [floorMs] — piso do "Rei está pensando…" por complexidade. O piso é
 *     tempo MÍNIMO de exibição, não espera somada: se a busca real já
 *     demorou mais que o piso, nada é acrescentado.
 *
 * Quem tenta de novo de verdade é o cérebro (ReiIaBrain.rethink): título
 * plausível, título do contexto, título do histórico e gênero — cada
 * tentativa é trabalho real (biblioteca/AniList) enquanto o "pensando"
 * está na tela. Esperar sem tentar não conta como pensar.
 */
enum class ReiReplyKind {
    /** Resposta direta local (sim/não, fato, conversa). Rápida. */
    DIRECT,

    /** Houve busca real (cards ou fonte AniList/biblioteca), inclusive
     * "não achei" conferido: é resposta, não incerteza. */
    SEARCHED,

    /** Ambiguidade real com candidatos concretos na tela ("qual deles?"
     * com cards): perguntar é o certo, sem segunda passada. */
    CLARIFY_REAL,

    /** Não achou / não fechou, sem pergunta clara: merece segunda passada. */
    UNCERTAIN,

    /** Pergunta de volta genérica (pendingSlot armado ou "me fala…"):
     * só depois de esgotar as estratégias, e com o pensar mais longo. */
    ASKS_BACK,
}

object ReiIaThinking {

    /** Teto do atraso artificial: rede lenta nunca soma espera em cima. */
    const val MAX_ARTIFICIAL_MS = 6_600L

    fun normalize(raw: String): String =
        Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** Conversa simples nunca é punida com pensar longo nem segunda
     * passada: "oi", "tudo bem?", "obrigado", "sim" respondem rápido,
     * mesmo que a resposta convide a continuar ("me conta…"). */
    fun isSimpleConversation(question: String): Boolean {
        val q = normalize(question)
        if (q.isBlank()) return true
        val simple = listOf(
            "oi", "ola", "eai", "e ai", "opa", "hey", "bom dia", "boa tarde",
            "boa noite", "tudo bem", "como vai", "como voce esta", "obrigado",
            "obrigada", "valeu", "tchau", "ate mais", "sim", "nao", "beleza",
            "blz", "ok", "ta bom", "entendi", "kkk",
        )
        val pedido = listOf(
            "nota", "review", "forum", "discussao", "discussoes", "feed",
            "recomenda", "episodio", "sinopse", "quantos", "quantas",
            "favorito", "biblioteca", "anilist", "manda", "mostra",
            "procura", "busca", "qual", "onde parei", "comunidade",
        ).any { it in q }
        return !pedido && simple.any { q == it || q.startsWith("$it ") } &&
            q.split(" ").size <= 5
    }

    private val strongUncertain = listOf(
        "nao fechei", "nao entendi", "nao quero te responder qualquer coisa",
        "nao vou chutar", "nao consegui fechar", "entendi errado",
        "me manda de novo", "viajei nessa", "nenhum pedido pendente",
        "procure um anime ou veja sua biblioteca", "nao peguei direito",
        "ainda nao fechei",
    )

    private val askBackPhrases = listOf(
        "me fala um nome", "me fala o nome", "me fala um anime",
        "me fala do seu jeito", "me fala um genero", "de qual anime",
        "qual deles", "qual genero", "o que voce procura", "mais do que",
        "quantos voce quer", "qual episodio", "me conta o que voce procura",
        "qual anime voce quer", "me fala os dois", "me fala um genero ou nome",
        "me fala do seu jeito", "me manda so ele", "o que voce quer assistir",
    )

    /** Resposta que já respondeu (sim/não direto) e só então convida ou
     * pede o próximo dado não é genérica: pensar médio, não o máximo. */
    private fun answeredFirst(textNorm: String): Boolean =
        listOf(
            "consigo sim", "tem sim", "posso sim", "da sim", "precisa sim",
            // pAS: copy capacidade ja respondeu (biblioteca/
            // AniList/nota) — convite no fim nao e ask-back
            // generico nem merece rethink que troca a resposta.
            "eu acho anime pra voce",
            "nao consigo", "isso eu nao faco", "to bem", "estou bem",
        ).any { textNorm.startsWith(it) }

    fun classify(question: String, reply: ReiIaReply): ReiReplyKind {
        // Ambiguidade real com opções concretas: perguntar é o certo.
        if (reply.pendingCandidates.isNotEmpty()) return ReiReplyKind.CLARIFY_REAL
        // Slot de episódio com título resolvido é esclarecimento real:
        // rethink trocaria "qual episódio?" por fórum geral sem episódio.
        if (reply.context?.pendingSlot == "episode") return ReiReplyKind.CLARIFY_REAL
        // pAW: slot com template — pergunta de nome com o
        // pedido inteiro guardado (__titulo__) e
        // esclarecimento real: rethink nao troca por
        // titulo do contexto/historico nem apaga o slot.
        if (reply.context?.pendingSlotRequest
                ?.contains("__titulo__") == true
        ) return ReiReplyKind.CLARIFY_REAL
        if (isSimpleConversation(question)) return ReiReplyKind.DIRECT
        // R22: ajuda do app ja respondeu; pedir o nome do
        // arquivo no fim nao e ask-back generico nem busca.
        if (reply.sourceLabel?.contains("ajuda") == true) {
            return ReiReplyKind.DIRECT
        }
        // Comunidade vazia/erro ja conferida no AniList (rotulo de
        // fonte presente): negativo honesto e resposta, nao incerteza
        // — segunda passada nao troca "sem reviews/forum/feed" por
        // busca de outro titulo nem por clima inventado.
        if (reply.context?.communityKind != null &&
            (reply.sourceLabel?.contains("AniList") == true ||
                reply.originLabel?.contains("AniList") == true)
        ) {
            return ReiReplyKind.SEARCHED
        }

        val text = normalize(reply.text)
        // Falha de rede/pausa do AniList: não tentar de novo na hora
        // (respeita a pausa); é resposta de busca, com retry guardado.
        // pendingRequest sozinho NÃO basta: "me fala do seu jeito de
        // novo" também grava pendência, mas é incerteza de verdade e
        // merece a segunda passada antes de perguntar.
        if (listOf(
                "tenta de novo", "pediu uma pausa", "nao consegui pesquisar",
                "busco outra vez", "pesquiso outra vez",
            ).any { it in text }
        ) {
            return ReiReplyKind.SEARCHED
        }
        // Cards concretos na tela vencem frase incerta colada: trocar
        // busca boa por outra estratégia só piora.
        if (reply.cards.isNotEmpty() && "nao achei" !in text) {
            return ReiReplyKind.SEARCHED
        }
        // Sinal estrutural: pendingSlot armado = perguntando de volta.
        if (reply.context?.pendingSlot != null) return ReiReplyKind.ASKS_BACK
        if (strongUncertain.any { it in text }) return ReiReplyKind.ASKS_BACK
        // pAS: ja respondeu direto e so convidou no fim:
        // DIRECT, sem segunda passada (capacidade).
        if (answeredFirst(text)) return ReiReplyKind.DIRECT
        val asksQuestion = reply.text.trimEnd().endsWith("?")
        if (reply.cards.isEmpty() && askBackPhrases.any { it in text } &&
            (asksQuestion || "me fala" in text)
        ) {
            return ReiReplyKind.ASKS_BACK
        }
        // "Não achei" sem cards e sem fonte conferida: incerto, tenta
        // outra estratégia. Com fonte/cards é negativo conferido.
        val searched = reply.cards.isNotEmpty() ||
            reply.sourceLabel?.contains("AniList") == true ||
            reply.sourceLabel?.contains("biblioteca") == true
        // SourceLabel sozinho não prova que o título certo foi conferido:
        // "não achei" sem cards merece outra estratégia (contexto/fuzzy).
        if ("nao achei" in text && reply.cards.isEmpty()) return ReiReplyKind.UNCERTAIN
        if (searched) return ReiReplyKind.SEARCHED
        return ReiReplyKind.DIRECT
    }

    /** Segunda passada só para incerto/pergunta de volta. */
    fun needsRethink(question: String, reply: ReiIaReply): Boolean =
        classify(question, reply) in
            setOf(ReiReplyKind.UNCERTAIN, ReiReplyKind.ASKS_BACK)

    /**
     * Piso do "pensando" por complexidade (ms). Conversa simples não
     * trava; busca mostra trabalho; incerto resolvido na segunda passada
     * mostra que pensou mais; pergunta de volta só depois do pensar
     * longo — nunca resposta automática sem entender.
     */
    fun floorMs(question: String, reply: ReiIaReply, kind: ReiReplyKind): Long {
        val words = normalize(question).split(" ").count { it.isNotBlank() }
        val base = when {
            isSimpleConversation(question) &&
                kind in setOf(ReiReplyKind.ASKS_BACK, ReiReplyKind.UNCERTAIN) -> 1_800L
            isSimpleConversation(question) -> 700L
            kind == ReiReplyKind.ASKS_BACK && answeredFirst(normalize(reply.text)) ->
                2_400L
            // pAS: piso ask-back — 4500 com jitter +-12%
            // maximo 5040, nunca os 5200 do pensar longo;
            // 6000 garante >=5280 e o teto corta em 6600.
            kind == ReiReplyKind.ASKS_BACK -> 6_000L
            kind == ReiReplyKind.UNCERTAIN -> 3_500L
            // Resolveu na segunda passada: pensar visivelmente mais longo
            // que uma busca comum, sem punir quem já esperou a rede.
            reply.rethought -> 2_800L
            kind == ReiReplyKind.CLARIFY_REAL -> 1_800L
            kind == ReiReplyKind.SEARCHED -> 2_200L
            words > 12 || question.length > 60 -> 1_800L
            words > 6 -> 1_300L
            else -> 900L
        }
        // Variação determinística ±12%: nada de metrônomo robótico.
        val jitter = 1.0 + ((kotlin.math.abs(question.hashCode()) % 25) - 12) / 100.0
        return (base * jitter).toLong().coerceAtMost(MAX_ARTIFICIAL_MS)
    }
}
