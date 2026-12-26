package com.reianix.reianix_local.data.reiia

/**
 * Frente 4/10 — correção do usuário + rethink anti-sequestro
 * (rei-treino-max-20261224/04-correcao-rethink.md).
 *
 * Objeto PURO (sem Android, sem rede, sem gateway): extrai o
 * [CorrectionFrame] e os [ExplicitSlots] da frase, confere conflito
 * resposta-confiante × slot explícito ([hijackConflict]) e decide o
 * aceite estrito da segunda passada ([strictAccept]). Quem executa é o
 * cérebro (ReiIaBrain): gate de correção antes das Partes, conferência
 * em replyInner, aceite em rethink — ver patches/04/INTEGRACAO.md.
 *
 * Gênero/fonte/quantidade NÃO são reimplementados aqui: entram como
 * lambda do cérebro (genreOf/sourceOf/parseQuantity atuais, mapa único
 * de aliases). Se o portão de slots da frente 01 (ReiIaSlotGate) já
 * estiver integrado, o coordenador alimenta [ExplicitSlots] a partir de
 * SlotsExplicitos/CorrecaoFrame dele e usa [extract] só como reserva —
 * nunca duas extrações divergindo no mesmo turno.
 *
 * Held-out é só para medir: nenhum padrão abaixo veio de bateria
 * held-out; são as famílias de print público (romance×comédia,
 * principal×derivado) e âncoras de família (verbo de correção + negação).
 */

enum class CorrectedSlot { TITLE, GENRE, SOURCE, KIND, QUANTITY, PRINCIPAL }

/**
 * Correção extraída uma vez, cedo. [wanted] é o X que ele falou (null =
 * "não foi isso", sem X); [rejected] é o Y negado — entra em exclusão e
 * NUNCA roteia, nunca é assunto/card/gênero/fonte da resposta, e nem a
 * desculpa o nomeia (a desculpa nomeia X).
 */
data class CorrectionFrame(
    val slot: CorrectedSlot,
    val wanted: String?,
    val rejected: String?,
    /** Correção que também troca o pedido: kind novo manda, o velho morre. */
    val newKind: String? = null,
    /** "library" | "anilist" (comunidade conta como anilist aqui). */
    val newSource: String? = null,
    val wantedGenre: String? = null,
    val rejectedGenre: String? = null,
    val raw: String,
)

/**
 * Slots EXPLÍCITOS na frase do usuário (só eles vetam resposta; slot
 * herdado de contexto nunca veta — contexto velho não sequestra pela
 * porta dos fundos). kind: nota/review/forum/feed/comunidade/
 * recomendacao. source: library/anilist. title: só título entre aspas
 * (fronteira explícita) nesta frente; título residual é da frente 01/02.
 */
data class ExplicitSlots(
    val kind: String? = null,
    val source: String? = null,
    val title: String? = null,
    val rejected: String? = null,
    val rejectedGenre: String? = null,
    val quantity: Int? = null,
)

object ReiIaCorrection {

    private fun norm(raw: String): String =
        ReiIaThinking.normalize(raw)
            .replace(Regex("""\bnao{2,}\b"""), "nao")

    private val fillers = setOf(
        "mesmo", "ai", "por favor", "agora", "entao", "pow", "cara",
        "rei", "porra", "po",
    )

    private fun clean(s: String?): String? {
        var t = s?.trim().orEmpty()
        t = t.removePrefix("o ").removePrefix("a ")
            .removePrefix("os ").removePrefix("as ")
            .removePrefix("de ").removePrefix("da ")
            .removePrefix("do ").trim()
        for (f in fillers) {
            if (t.endsWith(" $f")) t = t.dropLast(f.length + 1).trim()
        }
        return t.takeIf { it.isNotBlank() }
    }

    private val kindWords = mapOf(
        "nota" to "nota", "avaliacao" to "nota", "score" to "nota",
        "reviews" to "review", "review" to "review",
        "resenhas" to "review", "resenha" to "review",
        "forum" to "forum", "discussoes" to "forum",
        "discussao" to "forum", "topicos" to "forum",
        "feed" to "feed", "atividades" to "feed",
        "comunidade" to "comunidade",
        "recomendacao" to "recomendacao", "recomendacoes" to "recomendacao",
        "recomenda" to "recomendacao",
    )

    private val sourceWords = mapOf(
        "biblioteca" to "library", "minha biblioteca" to "library",
        "da biblioteca" to "library", "da minha biblioteca" to "library",
        "minha colecao" to "library", "meus animes" to "library",
        "anilist" to "anilist", "do anilist" to "anilist",
        "no anilist" to "anilist", "de fora" to "anilist",
        "fora da biblioteca" to "anilist",
        "comunidade" to "anilist", "da comunidade" to "anilist",
        "o que o pessoal fala" to "anilist",
        "o pessoal fala" to "anilist",
    )

    private val numberWords = mapOf(
        "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3,
        "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7,
        "oito" to 8, "nove" to 9, "dez" to 10,
    )

    /**
     * Extrai a correção. Âncoras de família, não frases decoradas:
     * verbo de correção (falei/disse/quis dizer/corrige/troca) e/ou
     * negação pareada. Sem âncora, é pedido novo — devolve null e o
     * dispatch normal segue (correção não sequestra pedido legítimo).
     */
    fun extract(
        raw: String,
        genreOf: (String) -> String?,
    ): CorrectionFrame? {
        val q = norm(raw)
        if (q.isBlank()) return null

        // Sem X: "não foi isso (que eu pedi/falei)", "não era isso".
        // Só a frase curta inteira — com resto, quem separa bronca de
        // pedido continua sendo o correctionRest atual.
        if (Regex(
                """^(?:rei )?(?:nao foi isso|nao era isso|nao e isso)""" +
                    """(?: que eu (?:pedi|falei|quis dizer))?""" +
                    """(?: pow| cara| rei)?$""",
            ).matches(q)
        ) {
            return CorrectionFrame(
                slot = CorrectedSlot.PRINCIPAL,
                wanted = null, rejected = null, raw = raw,
            )
        }

        // Principal × derivado: "não é esse, é o X mesmo" / "o
        // principal, não o derivado|especiais|ova".
        Regex(
            """^(?:nao e esse|nao e essa|esse nao|essa nao)[, ]+""" +
                """(?:e|era) (?:o |a )?(.+?)(?: mesmo)?$""",
        ).find(q)?.let { m ->
            clean(m.groupValues[1])?.let { wanted ->
                return frame(CorrectedSlot.PRINCIPAL, wanted, null, raw, genreOf)
            }
        }
        if (Regex(
                """\bo principal\b.*\bnao (?:o |a )?(?:derivado|derivada|""" +
                    """especiais|specials|ova|filme|movie|spin ?off)\b""",
            ).containsMatchIn(q) ||
            Regex(
                """^(?:quero |e )?o principal(?: mesmo)?$""",
            ).matches(q)
        ) {
            return CorrectionFrame(
                slot = CorrectedSlot.PRINCIPAL,
                wanted = "principal", rejected = "derivado", raw = raw,
            )
        }

        // Fonte/kind trocados: "não da biblioteca, da comunidade",
        // "não recomendação, quero a nota (do primeiro)".
        Regex(
            """^nao (?:da |do |de |a |o )?(.+?)[, ]+""" +
                """(?:quero |manda |e |era )?(?:da |do |de |a |o )?(.+)$""",
        ).find(q)?.let { m ->
            val rejected = clean(m.groupValues[1])
            val wanted = clean(m.groupValues[2])
            val newSource = wanted?.let { sourceWords[it] }
            val oldSource = rejected?.let { sourceWords[it] }
            if (newSource != null && oldSource != null &&
                newSource != oldSource
            ) {
                return CorrectionFrame(
                    slot = CorrectedSlot.SOURCE,
                    wanted = wanted, rejected = rejected,
                    newSource = newSource, raw = raw,
                )
            }
            val newKind = wanted?.let {
                kindWords[it] ?: kindWords[it.split(" ").first()]
            }
            val oldKind = rejected?.let {
                kindWords[it] ?: kindWords[it.split(" ").first()]
            }
            if (newKind != null && oldKind != null && newKind != oldKind) {
                return CorrectionFrame(
                    slot = CorrectedSlot.KIND,
                    wanted = wanted, rejected = rejected,
                    newKind = newKind,
                    newSource = if (newKind in COMMUNITY_KINDS) {
                        "anilist"
                    } else {
                        null
                    },
                    raw = raw,
                )
            }
        }

        // Famílias X/Y pareadas (ordem invertida inclusa).
        // wantedGroup/rejectedGroup por padrão.
        val patterns = listOf(
            // "falei X, não Y" / "eu disse X nao Y" / "quis dizer X, nao Y"
            Triple(
                Regex(
                    """^(?:eu )?(?:falei|disse|quis dizer|queria dizer|""" +
                        """corrige ai|corrigindo) (.+?)[, ]+nao (?:era |e )?(.+)$""",
                ), 1, 2,
            ),
            // "não era Y, era X" / "nao e Y e X"
            Triple(
                Regex(
                    """^nao (?:era|e|foi) (?:de )?(.+?)[, ]+(?:era|e|foi) (?:de )?(.+)$""",
                ), 2, 1,
            ),
            // "troca Y por X"
            Triple(Regex("""^troca (?:de )?(.+?) por (?:de )?(.+)$"""), 2, 1),
            // "sem Y, eu falei X" / "sem Y, era X"
            Triple(
                Regex(
                    """^sem (.+?)[, ]+(?:eu falei|eu disse|era|e|falei|disse) (.+)$""",
                ), 2, 1,
            ),
            // "corrige aí: X, não Y" já cai na 1ª; "era X, não Y"
            Triple(
                Regex("""^(?:era|e) (.+?)[, ]+nao (?:era |e )?(.+)$"""), 1, 2,
            ),
        )
        for ((regex, wantedGroup, rejectedGroup) in patterns) {
            val m = regex.find(q) ?: continue
            val wanted = clean(m.groupValues[wantedGroup]) ?: continue
            val rejected = clean(m.groupValues[rejectedGroup])
            if (wanted == rejected) continue
            if (wanted in setOf(
                    "isso", "esse", "essa", "aquilo", "outra coisa",
                    "ele", "ela",
                )
            ) continue
            if (wanted.split(" ").size > 8) continue
            return frame(null, wanted, rejected, raw, genreOf)
        }
        return null
    }

    private fun frame(
        forcedSlot: CorrectedSlot?,
        wanted: String,
        rejected: String?,
        raw: String,
        genreOf: (String) -> String?,
    ): CorrectionFrame {
        val wantedGenre = wanted.takeIf { it.split(" ").size <= 3 }
            ?.let { genreOf(it) }
        val rejectedGenre = rejected?.takeIf { it.split(" ").size <= 3 }
            ?.let { genreOf(it) }
        val newSource = sourceWords[wanted]
        val newKind = kindWords[wanted]
        val slot = forcedSlot ?: when {
            newKind != null -> CorrectedSlot.KIND
            newSource != null -> CorrectedSlot.SOURCE
            wantedGenre != null -> CorrectedSlot.GENRE
            wanted in numberWords || wanted.toIntOrNull() != null ->
                CorrectedSlot.QUANTITY
            else -> CorrectedSlot.TITLE
        }
        return CorrectionFrame(
            slot = slot,
            wanted = wanted,
            rejected = rejected,
            newKind = newKind,
            newSource = newSource
                ?: if (newKind in COMMUNITY_KINDS) "anilist" else null,
            wantedGenre = wantedGenre,
            rejectedGenre = rejectedGenre,
            raw = raw,
        )
    }

    val COMMUNITY_KINDS = setOf("nota", "review", "forum", "feed", "comunidade")

    /** Kinds de comunidade aceitos por kind pedido (metadado do reply). */
    fun acceptedCommunityKinds(kind: String?): Set<String>? = when (kind) {
        "nota" -> setOf("nota", "geral")
        "review" -> setOf("review")
        "forum" -> setOf("forum", "episodio", "comentarios")
        "feed" -> setOf("feed")
        "comunidade" -> setOf(
            "nota", "review", "forum", "feed", "geral",
            "episodio", "comentarios",
        )
        else -> null
    }

    /**
     * Slots explícitos do turno. [sourceOf]/[quantityOf] são os do
     * cérebro; fonte só entra se a frase nomeia fonte (sourceOf devolve
     * "library" também para offline — isso não é slot explícito).
     * Dois kinds de comunidade na frase = multi-pedido: kind null,
     * fora da conferência (quem compõe é o dispatch de partes).
     */
    fun explicitSlots(
        raw: String,
        frame: CorrectionFrame?,
        sourceOf: (String) -> String?,
        quantityOf: (String) -> Int?,
    ): ExplicitSlots {
        val q = norm(raw)
        val quoted = Regex("\"([^\"]{2,120})\"|“([^”]{2,120})”")
            .find(raw)?.groupValues?.drop(1)
            ?.firstOrNull { it.isNotBlank() }?.trim()
        val qSemTitulo = if (quoted != null) {
            q.replace(norm(quoted), " ")
        } else {
            q
        }
        val kinds = kindWords.entries
            .filter { (word, _) ->
                Regex("""\b""" + Regex.escape(word) + """\b""")
                    .containsMatchIn(qSemTitulo)
            }
            .map { it.value }.toSet()
        val communityKinds = kinds intersect COMMUNITY_KINDS
        val kind = when {
            frame?.newKind != null -> frame.newKind
            // Multi-pedido (comunidade + recomendação, ou 2 kinds):
            // fora da conferência, quem compõe é o dispatch de partes.
            communityKinds.size > 1 -> null
            communityKinds.size == 1 && "recomendacao" in kinds -> null
            communityKinds.size == 1 -> communityKinds.first()
            "recomendacao" in kinds -> "recomendacao"
            else -> null
        }
        val nomeiaFonte = Regex(
            """\b(biblioteca|anilist|comunidade|de fora|fora da|""" +
                """minha colecao|meus animes|minha lista)\b""",
        ).containsMatchIn(qSemTitulo)
        // fix-gates: pedido composto (4 da biblioteca e 4 do
        // anilist / pares de genero) nao tem fonte/qty unica;
        // vetar pela 1a qty apagava os 8 cards compostos.
        val fontes = listOf(
            Regex("""\b(biblioteca|minha colecao|meus animes)\b"""),
            Regex("""\b(anilist|comunidade|de fora|fora da)\b"""),
        ).count { it.containsMatchIn(qSemTitulo) }
        val qtys = Regex("""\b\d{1,2}\b""")
            .findAll(qSemTitulo).count()
        val composto = fontes >= 2 || qtys >= 2
        val source = frame?.newSource
            ?: if (nomeiaFonte && !composto) sourceOf(q) else null
        return ExplicitSlots(
            kind = kind,
            source = source,
            title = quoted,
            rejected = frame?.rejected,
            rejectedGenre = frame?.rejectedGenre,
            quantity = if (composto) null else {
                quantityOf(q)?.takeIf { it in 1..99 }
            },
        )
    }

    /** Mesmo título: igualdade normalizada (derivado NÃO é o principal). */
    fun sameTitle(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return false
        return norm(a) == norm(b)
    }

    /**
     * Conferência anti-sequestro: resposta confiante que conflita com
     * slot explícito devolve o motivo ("kind"/"source"/"title"/
     * "rejected"/"quantity"); sem conflito, null e a resposta passa
     * intacta. Comparação só por METADADO do reply (context/cards/
     * focusTitle) — nunca substring do texto. Caminho sem metadado
     * fica fora da conferência, nunca entra por chute.
     */
    fun hijackConflict(slots: ExplicitSlots, reply: ReiIaReply): String? {
        val ctx = reply.context
        val replyKind = ctx?.communityKind ?: ctx?.intent
        val accepted = acceptedCommunityKinds(slots.kind)
        if (accepted != null && replyKind != null &&
            replyKind !in accepted && replyKind != "community"
        ) return "kind"
        if (slots.kind == "recomendacao" && ctx?.communityKind != null) {
            return "kind"
        }
        if (slots.source != null && ctx?.source != null &&
            ctx.source != slots.source
        ) return "source"
        val focus = reply.focusTitle ?: ctx?.communityTitle
        if (slots.title != null && focus != null &&
            !sameTitle(slots.title, focus) &&
            reply.cards.none { sameTitle(it.title, slots.title) }
        ) return "title"
        if (slots.rejected != null && focus != null &&
            sameTitle(slots.rejected, focus)
        ) return "rejected"
        if (slots.rejectedGenre != null && reply.cards.isNotEmpty() &&
            reply.cards.any { slots.rejectedGenre in it.genres }
        ) return "rejected"
        val qty = slots.quantity
        // fix-gates: mais cards que a qty simples e composicao
        // multi/pares, nao sequestro; so falta e conflito
        // (escassez declarada ja e tratada pelo chamador).
        if (qty != null && reply.cards.isNotEmpty() &&
            reply.cards.size < minOf(qty, REI_MAX_CARDS)
        ) return "quantity"
        return null
    }

    /**
     * Aceite estrito da segunda passada: null NÃO é ok quando kind/
     * fonte/título foram pedidos; candidato igual à 1ª resposta (mesmo
     * kind+fonte+foco+texto) é rejeitado; Y negado nunca é o assunto.
     * Fechamento (DIRECT/SEARCHED) e falha de rede são do chamador.
     */
    fun strictAccept(
        expectedKinds: Set<String>?,
        wantedSource: String?,
        wantedTitle: String?,
        rejected: String?,
        rejectedGenre: String?,
        candidate: ReiIaReply,
        first: ReiIaReply,
    ): Boolean {
        val ctx = candidate.context
        if (expectedKinds != null && ctx?.communityKind !in expectedKinds) {
            return false
        }
        if (wantedSource != null && ctx?.source != wantedSource) {
            return false
        }
        val focus = candidate.focusTitle ?: ctx?.communityTitle
        if (wantedTitle != null && !sameTitle(focus, wantedTitle) &&
            candidate.cards.none { sameTitle(it.title, wantedTitle) }
        ) return false
        if (rejected != null && sameTitle(focus, rejected)) return false
        if (rejectedGenre != null &&
            candidate.cards.any { rejectedGenre in it.genres }
        ) return false
        val firstFocus = first.focusTitle ?: first.context?.communityTitle
        val sameAsFirst = candidate.text.trim() == first.text.trim() &&
            ctx?.communityKind == first.context?.communityKind &&
            ctx?.source == first.context?.source &&
            // Sem foco dos dois lados tambem e "igual a primeira":
            // sameTitle(null, null) e false (nao prova titulo), e
            // isso deixava a 2a passada identica ser aceita.
            (focus == firstFocus || sameTitle(focus, firstFocus))
        return !sameAsFirst
    }

    /**
     * Desculpa breve: exatamente uma, prefixo da resposta certa, nomeia
     * X e nunca repete Y. Aplicada uma única vez na montagem final
     * (replyInner), só quando houve correção do usuário — rethink
     * interno nunca gera desculpa. [displayWanted] já vem formatado
     * pelo cérebro (genrePt/título); [turn] varia a abertura.
     */
    fun apologyPrefix(
        frame: CorrectionFrame,
        displayWanted: String?,
        turn: Int,
    ): String = when {
        frame.wanted == null -> "Foi mal, me confundi. "
        frame.slot == CorrectedSlot.GENRE && displayWanted != null ->
            listOf(
                "Verdade, $displayWanted! ",
                "Isso, $displayWanted então! ",
            )[turn % 2]
        frame.slot == CorrectedSlot.TITLE ||
            frame.slot == CorrectedSlot.PRINCIPAL ->
            if (displayWanted != null) {
                "Foi mal, me confundi — é $displayWanted. "
            } else {
                "Entendi, o principal! "
            }
        else -> listOf(
            "Ah, entendi agora! ",
            "Agora sim, peguei! ",
        )[turn % 2]
    }

    /** Pergunta honesta curta quando o rethink não fecha nos slots. */
    fun honestQuestion(slots: ExplicitSlots): String = when {
        slots.kind in COMMUNITY_KINDS && slots.title != null ->
            "Não fechei isso de ${slots.title} na comunidade do " +
                "AniList agora. Me fala o nome de novo que eu tento " +
                "direto nele?"
        slots.kind in COMMUNITY_KINDS ->
            "Não fechei esse pedido da comunidade do AniList agora. " +
                "De qual anime você quer que eu veja?"
        slots.source == "library" ->
            "Não fechei isso na sua biblioteca agora. Me fala o " +
                "gênero ou o nome que eu procuro nela?"
        slots.source == "anilist" ->
            "Não fechei isso no AniList agora. Me fala o gênero ou " +
                "o nome que eu procuro fora da sua biblioteca?"
        else ->
            "Não fechei do jeito que você pediu agora. Me fala do " +
                "seu jeito de novo que eu acerto?"
    }
}
