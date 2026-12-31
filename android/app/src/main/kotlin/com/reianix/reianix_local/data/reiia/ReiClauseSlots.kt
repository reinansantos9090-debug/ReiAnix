package com.reianix.reianix_local.data.reiia

import java.text.Normalizer

/**
 * Frente 03 (treino max 2026-12-24): slots por clausula para a familia
 * comunidade x biblioteca. Parser PURO, sem IO: fonte pedida e ordem,
 * cada clausula carrega seus slots e nenhum slot vaza para a vizinha.
 *
 * Entrada esperada: frase ja normalizada pelo Brain (minuscula, sem
 * acento), mas [parse] normaliza de novo para ser testavel isolado.
 * Titulo entre aspas nao e tratado aqui: o Brain passa quotedTitle a
 * parte e o portao usa ele como titulo resolvido.
 *
 * Held-out (bateria 120 itens 45-56, Ram [H]) e so medicao: nenhuma
 * frase selada virou regra aqui; os gatilhos sao os da familia
 * descritos no relatorio 03-comunidade-biblioteca.md.
 */
enum class ReiKind {
    COMMUNITY_OPINION, RATING, REVIEWS, FORUM, FEED,
    LIBRARY_CHECK, LIBRARY_LIST, RECOMMEND, SEARCH,
    SOURCE_COMPARE, WRITE_REFUSED,
}

enum class ReiSource { COMMUNITY_ANILIST, ANILIST_CATALOG, LIBRARY, UNSPECIFIED }

data class ClauseRequest(
    val index: Int,
    val kind: ReiKind,
    /** De onde vem o dado/opiniao (nota e da comunidade mesmo com scope biblioteca). */
    val evidenceSource: ReiSource,
    /** Universo dos titulos (pode diferir da evidencia). */
    val titleScope: ReiSource,
    val negated: Set<ReiSource> = emptySet(),
    /** Residual da clausula sem gatilhos; null = pronome/contexto ou sem titulo. */
    val titleRaw: String? = null,
    val pronoun: Boolean = false,
    /** Especiais/OVA/filme/temporada N pedidos pelo nome. */
    val derivativeAsked: Boolean = false,
    val quantity: Int? = null,
    val spoilerGuard: Boolean = false,
    val episode: Int? = null,
    /** Kind com marcador explicito na clausula (portao so rouba o que fecha). */
    val explicit: Boolean = true,
)

/**
 * Veredito de FONTE por clausula (frente 3, wiring 2026-12-24).
 * Autoridade unica da pergunta "a fonte pedida manda executar
 * comunidade, passar, ou clarificar?": [ReiClauseSlots] decide
 * fonte/kind por clausula; quem executa continua sendo a rota
 * canonica do Brain (communityReply) e quem decide
 * executar/clarificar/passar no geral continua sendo o SlotGate.
 * Este veredito nunca inventa resposta, titulo, nota ou fonte:
 * PASS devolve a frase ao dispatch atual intacto.
 */
enum class ClauseSourceAction {
    /** Kind explicito de comunidade fechando: rota canonica executa. */
    EXECUTE_COMMUNITY,

    /** Nao e caso desta camada: dispatch/Partes seguem donos. */
    PASS,

    /** Contradicao fonte x kind num titulo so: perguntar nomeando as duas. */
    CLARIFY_SOURCE,
}

data class ClauseSourceVerdict(
    val action: ClauseSourceAction,
    /** Clausulas efetivas (kind negado removido), na ordem pedida. */
    val clauses: List<ClauseRequest> = emptyList(),
    /** Motivo curto p/ harness/log; nunca vai pro usuario. */
    val reason: String,
    /** Titulo explicito unico (aspas vencem residual), se houver. */
    val title: String? = null,
    /** Kind da contradicao, so em CLARIFY_SOURCE. */
    val clarifyKind: ReiKind? = null,
)

object ReiClauseSlots {

    private val COMMUNITY_KINDS = setOf(
        ReiKind.COMMUNITY_OPINION, ReiKind.RATING, ReiKind.REVIEWS,
        ReiKind.FORUM, ReiKind.FEED,
    )

    fun isCommunityKind(kind: ReiKind): Boolean = kind in COMMUNITY_KINDS

    /** Palavra inteira: "nota" nao casa em "anotei/anotado". */
    fun containsWord(q: String, vararg words: String): Boolean =
        words.any { Regex("""\b${Regex.escape(it)}\b""").containsMatchIn(q) }

    fun normalize(raw: String): String {
        val noAccent = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
        return noAccent
            .replace(Regex("""\boque\b"""), "o que")
            .replace(Regex("""\boq\b"""), "o que")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    // Negacoes de fonte: extraidas ANTES de segmentar, senao o "e" de
    // "ignora o que eu tenho salvo e me diz a nota" vira clausula falsa.
    private val NEGATE_LIBRARY = listOf(
        "ignora o que eu tenho salvo", "ignora minha biblioteca",
        "sem olhar minha biblioteca", "sem olhar a biblioteca",
        "sem ser da minha biblioteca", "sem ser da biblioteca",
        "fora da minha biblioteca", "fora da biblioteca",
        "nao procura na biblioteca", "nao quero da biblioteca",
        "nada da biblioteca", "que eu ainda nao tenho",
        "que eu nao tenho", "ainda nao tenho", "de fora",
    )
    private val NEGATE_ANILIST = listOf(
        "nao quero anilist", "sem anilist", "nada de anilist",
        "sem ser do anilist", "so os meus", "so os que eu tenho",
    )

    private val COLLECTIVE =
        """(?:o pessoal|a galera|o povo|a gente|todo mundo|a comunidade|pessoal|galera|povo)"""
    private val SPEECH =
        // frente4 seq17: passado coletivo
        // (gostou/curtiu/aprovou/odiou/...) tambem
        // e opiniao da comunidade, nao titulo solto.
        """(?:fala|falam|falando|falou|falaram|diz|dizem|disse|comenta|comentam|comentando|acha|acham|achou|acharam|gosta|gostam|gostando|gostou|gostaram|curtiu|curtiram|aprovou|aprovaram|odiou|odiaram|amou|amaram|elogia|elogiam|elogiou|elogiaram|reclama|reclamam|reclamou|reclamaram|criticou|criticaram)"""

    fun parse(raw: String): List<ClauseRequest> {
        var q = normalize(raw)
        if (q.isBlank()) return emptyList()
        val negated = mutableSetOf<ReiSource>()
        for (phrase in NEGATE_LIBRARY) {
            if (phrase in q) {
                negated += ReiSource.LIBRARY
                q = q.replace(phrase, " ")
            }
        }
        for (phrase in NEGATE_ANILIST) {
            if (phrase in q) {
                negated += ReiSource.COMMUNITY_ANILIST
                negated += ReiSource.ANILIST_CATALOG
                q = q.replace(phrase, " ")
            }
        }
        // Correcao de fonte no fim: "quero o que o pessoal fala, nao da biblioteca"
        if (Regex("""\bnao (?:e |era )?da (?:minha )?biblioteca\b""").containsMatchIn(q)) {
            negated += ReiSource.LIBRARY
            q = q.replace(Regex("""\bnao (?:e |era )?da (?:minha )?biblioteca\b"""), " ")
        }
        q = q.replace(Regex("""\s+"""), " ").trim(' ', ',', '.')

        val segments = segment(q)
        val clauses = mutableListOf<ClauseRequest>()
        var pendingTitleHint: String? = null
        for (segment in segments) {
            val clause = parseSegment(segment, clauses.size, negated)
            if (clause == null) {
                // Trecho sem kind ("anotei frieren aqui"): vira pista de
                // titulo da proxima clausula, nunca pedido proprio.
                val hint = residual(segment)
                if (!hint.isNullOrBlank()) pendingTitleHint = hint
                continue
            }
            val withHint = if (clause.titleRaw == null && pendingTitleHint != null) {
                clause.copy(titleRaw = pendingTitleHint, pronoun = false)
            } else {
                clause
            }
            pendingTitleHint = null
            clauses += withHint
        }
        return clauses.mapIndexed { i, c -> c.copy(index = i) }
    }

    /**
     * Corta em ; . ? ! e conectivos SOMENTE quando o trecho seguinte
     * tem marcador de kind/fonte: "lord of mysteries o que o pessoal
     * fala. a respeito" e UMA clausula (ponto = ruido de digitacao).
     */
    private fun segment(q: String): List<String> {
        val rough = q.split(Regex("""\s*(?:;|\bmas\b|\balem disso\b|\be tambem\b)\s*"""))
            .map { it.trim(' ', ',', '.') }.filter { it.isNotBlank() }
        val out = mutableListOf<String>()
        for (part in rough) {
            var rest = part
            while (true) {
                val cut = findClauseCut(rest) ?: break
                out += rest.substring(0, cut.first).trim(' ', ',', '.')
                rest = rest.substring(cut.second).trim(' ', ',', '.')
                if (rest.isBlank()) break
            }
            if (rest.isNotBlank()) out += rest
        }
        // Funde trecho final sem marcador ("a respeito") no anterior.
        val merged = mutableListOf<String>()
        for (part in out) {
            if (merged.isNotEmpty() && kindOf(part) == null &&
                residual(part).isNullOrBlank()
            ) {
                merged[merged.lastIndex] = merged.last() + " " + part
            } else {
                merged += part
            }
        }
        return merged
    }

    /** Posicao de corte em ". " ou " e " se o lado direito tem kind. */
    private fun findClauseCut(s: String): Pair<Int, Int>? {
        val separators = Regex("""(?:\.\s+|,\s+|\s+e\s+)""").findAll(s)
        for (m in separators) {
            val right = s.substring(m.range.last + 1)
            val left = s.substring(0, m.range.first)
            if (right.isBlank() || left.isBlank()) continue
            // "e outro que o pessoal elogia": o "outro" marca 2a clausula.
            val rightKind = kindOf(right.removePrefix("outro ").removePrefix("outra "))
            if (rightKind != null && kindOf(left) != null) {
                return m.range.first to (m.range.last + 1)
            }
            if (m.value.contains('.') && rightKind != null) {
                return m.range.first to (m.range.last + 1)
            }
        }
        return null
    }

    private fun kindOf(s: String): ReiKind? {
        // Escrita na comunidade: imperativo + destino, ou "por mim".
        // "o pessoal comenta" NAO e escrita (sujeito coletivo + fala).
        if (Regex(
                """^(?:posta|postar|comenta|comentar|publica|publicar|avalia|avaliar|da nota|dar nota|curte|curtir)\b""" +
                    """|\b(?:posta|comenta|publica|avalia|da nota)\b.{0,24}\bpor mim\b""" +
                    """|\bpor mim\b.{0,24}\b(?:posta|comenta|publica|avalia)\b""",
            ).containsMatchIn(s)
        ) return ReiKind.WRITE_REFUSED
        if ("biblioteca" in s && "anilist" in s && containsWord(s, "ou")) {
            return ReiKind.SOURCE_COMPARE
        }
        if (containsWord(s, "review", "reviews", "resenha", "resenhas")) {
            return ReiKind.REVIEWS
        }
        if (containsWord(s, "feed")) return ReiKind.FEED
        if (containsWord(s, "forum", "discussao", "discussoes", "topico", "topicos") ||
            Regex("""\bcomentarios\b""").containsMatchIn(s)
        ) return ReiKind.FORUM
        // Nota com fronteira de palavra: "anotei" nao dispara.
        if (containsWord(s, "nota", "notas", "avaliacao", "score")) {
            return ReiKind.RATING
        }
        if (Regex("""\b$COLLECTIVE\b.{0,20}\b$SPEECH\b""").containsMatchIn(s) ||
            // Plural/coletivo apenas: "fala a respeito dele" sem
            // coletivo e detalhe do titulo novo, nao comunidade
            // (turno 2 x turno 5 dos prints; uma palavra troca a fonte).
            Regex("""\b(?:falam|dizem|comentam|acham) a respeito\b""").containsMatchIn(s) ||
            Regex("""\bo que (?:falam|falaram|dizem|estao falando)\b""").containsMatchIn(s)
        ) return ReiKind.COMMUNITY_OPINION
        val libraryMarker = hasLibraryMarker(s)
        if (libraryMarker) {
            val listShape = containsWord(
                s, "quais", "lista", "categoria", "guardado", "guardados",
            ) || Regex(
                """\bo que (?:tem|eu tenho)\b|\bdos de\b|\bque ja baixei\b.*\bquais\b""" +
                    """|\bme diz um\b|\bme mostra\b|\bmostra\b""",
            ).containsMatchIn(s)
            return if (listShape) ReiKind.LIBRARY_LIST else ReiKind.LIBRARY_CHECK
        }
        // "sem indicar nada" nega recomendacao; nao e pedido dela.
        if (Regex("""\bsem (?:indicar|recomendar)\b""").containsMatchIn(s)) {
            return null
        }
        if (containsWord(s, "recomenda", "recomendar", "indica", "indicar", "sugere")) {
            return ReiKind.RECOMMEND
        }
        if (containsWord(s, "procura", "procurar", "busca", "buscar")) {
            return ReiKind.SEARCH
        }
        return null
    }

    private fun hasLibraryMarker(s: String): Boolean =
        Regex(
            """\bminha biblioteca\b|\bna biblioteca\b|\bda biblioteca\b""" +
                """|\bja tenho\b|\bja baixei\b|\bja baixados\b|\bonde parei\b""" +
                """|\bmeus\b|\bminhas\b|\bsalvo aqui\b|\bsalvos aqui\b""" +
                """|\bque eu tenho\b|\bdos que (?:eu )?(?:tenho|baixei)\b""" +
                """|\bminha categoria\b|\bminha lista\b|\bminha colecao\b""",
        ).containsMatchIn(s)

    private fun parseSegment(
        s: String,
        index: Int,
        negatedGlobal: Set<ReiSource>,
    ): ClauseRequest? {
        val kind = kindOf(s) ?: return null
        val libraryMarker = hasLibraryMarker(s)
        val negated = negatedGlobal.toMutableSet()
        // "sem indicar nada" nega recomendacao, nao fonte: nao entra.
        val evidence: ReiSource
        val scope: ReiSource
        when {
            kind == ReiKind.WRITE_REFUSED -> {
                evidence = ReiSource.COMMUNITY_ANILIST
                scope = ReiSource.ANILIST_CATALOG
            }
            kind == ReiKind.SOURCE_COMPARE -> {
                evidence = ReiSource.UNSPECIFIED
                scope = ReiSource.UNSPECIFIED
            }
            kind in COMMUNITY_KINDS -> {
                // Kind implica comunidade mesmo com titulo na biblioteca;
                // marcador de biblioteca vira SCOPE, nao evidencia.
                evidence = ReiSource.COMMUNITY_ANILIST
                scope = if (libraryMarker &&
                    ReiSource.LIBRARY !in negated
                ) {
                    ReiSource.LIBRARY
                } else {
                    ReiSource.ANILIST_CATALOG
                }
            }
            kind == ReiKind.LIBRARY_CHECK || kind == ReiKind.LIBRARY_LIST -> {
                evidence = ReiSource.LIBRARY
                scope = ReiSource.LIBRARY
            }
            else -> { // RECOMMEND / SEARCH: fora do portao nesta frente
                evidence = if (ReiSource.LIBRARY in negated) {
                    ReiSource.ANILIST_CATALOG
                } else if (libraryMarker) {
                    ReiSource.LIBRARY
                } else {
                    ReiSource.UNSPECIFIED
                }
                scope = evidence
            }
        }
        val title = residual(s)
        val pronoun = title == null && containsWord(
            s, "dele", "dela", "disso", "nele", "nela", "esse", "essa", "isso",
        )
        return ClauseRequest(
            index = index,
            kind = kind,
            evidenceSource = evidence,
            titleScope = scope,
            negated = negated,
            titleRaw = title,
            pronoun = pronoun,
            derivativeAsked = Regex(
                """\b(?:especiais|specials|ova|ovas|filme)\b|\btemporada \d+\b|\bseason \d+\b""",
            ).containsMatchIn(s),
            quantity = quantityOf(s),
            spoilerGuard = Regex("""\bsem spoilers?\b""").containsMatchIn(s),
            episode = Regex("""\bepisodio (\d+)\b""").find(s)
                ?.groupValues?.get(1)?.toIntOrNull(),
            explicit = kind != ReiKind.RECOMMEND && kind != ReiKind.SEARCH,
        )
    }

    private fun quantityOf(s: String): Int? {
        val words = mapOf(
            "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3,
            "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7, "oito" to 8,
        )
        val digit = Regex("""\b(\d{1,2})\b(?=\s+(?:reviews?|resenhas?|animes?|romances?|opcoes))""")
            .find(s)?.groupValues?.get(1)?.toIntOrNull()
        if (digit != null) return digit.coerceIn(1, 8)
        val word = Regex(
            """\b(um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito)\b""" +
                """(?=\s+(?:reviews?|resenhas?|animes?|romances?|opcoes))""",
        ).find(s)?.groupValues?.get(1)
        return word?.let { words[it] }?.coerceIn(1, 8)
    }

    /**
     * Residual = titulo provavel: remove so os gatilhos da clausula.
     * Titulo no inicio ("lord of mysteries o que o pessoal fala") e no
     * fim ("o que o pessoal fala de lord of mysteries") dao o mesmo.
     * Pronome/verbo nunca vira titulo: residual vazio ou so pronome
     * retorna null.
     */
    fun residual(segment: String): String? {
        var s = " ${normalize(segment)} "
        val strips = listOf(
            Regex("""\bo que $COLLECTIVE (?:ta |esta |tao |estao |anda |andam |vem )?$SPEECH(?: a respeito)?(?: na comunidade(?: do anilist)?)?\b"""),
            Regex("""\b$COLLECTIVE (?:ta |esta |tao |estao |anda |andam |vem )?$SPEECH(?: a respeito)?(?: na comunidade(?: do anilist)?)?\b"""),
            Regex("""\b(?:falam|fala|dizem|diz|comentam) a respeito\b"""),
            Regex("""\bo que (?:falam|falaram|dizem|estao falando)(?: a respeito)?\b"""),
            Regex("""\b(?:qual|quanto|quanta) (?:e |ta |esta )?(?:a |o )?(?:nota|avaliacao|score)\b"""),
            Regex("""\b(?:so )?(?:a )?(?:nota|avaliacao) (?:de|do|da|dos|das)\b"""),
            Regex("""\b(?:separa|manda|mostra|traz|quero|me diz|me fala|me mostra)\b"""),
            // Continuacao de topico em foco nao vira titulo
            // ("resume esse topico" -> residual vazio -> PASS).
            Regex("""\b(?:resume|resumir|resumo)\b"""),
            Regex("""\b(?:esse|essa|este|esta) (?:topico|topicos|forum|feed)\b"""),
            Regex("""\b\d{1,2} (?:reviews?|resenhas?)\b"""),
            Regex("""\b(?:reviews?|resenhas?) (?:de|do|da|dos|das)\b"""),
            Regex("""\b(?:no|na|nos|nas) (?:forum|feed)\b"""),
            Regex("""\b(?:forum|feed|discussoes|discussao|topicos|topico|comentarios) (?:de|do|da|sobre)\b"""),
            Regex("""\btao comentando\b|\bestao comentando\b|\bcomentando\b"""),
            Regex("""\bo episodio (?:novo|\d+)\b|\bepisodio (?:novo|\d+)\b"""),
            Regex("""\bta na minha biblioteca\b|\besta na minha biblioteca\b"""),
            Regex("""\bna minha biblioteca\b|\bda minha biblioteca\b|\bminha biblioteca\b"""),
            Regex("""\bminha categoria de\b|\bminha categoria\b|\bcategoria de\b"""),
            Regex("""\bo que tem guardado\b|\btem guardado\b|\bguardado\b"""),
            Regex("""\beu ja tenho\b|\bja tenho\b|\bja baixei\b|\bsalvo aqui\b|\bsalvos aqui\b"""),
            Regex("""\bdos que eu ja baixei\b|\bdos que eu baixei\b|\bque ja baixei\b"""),
            Regex("""\bqual a nota dos\b|\ba nota dos\b|\bnota dos\b"""),
            Regex("""\bsem spoilers?\b|\bcom spoilers?\b"""),
            Regex("""\bsem indicar nada(?: agora)?\b|\bsem recomendar nada\b"""),
            Regex("""\bquanto ta\b|\bquanto esta\b"""),
            Regex("""\bpra mim\b|\bpor favor\b|\bagora\b"""),
            Regex("""\bno anilist\b|\bdo anilist\b|\banilist\b"""),
            Regex("""\bquero\b|\bqueria\b|\bsaber\b|\bse\b"""),
            Regex("""\bnao pow\b|\bpow\b|\bnao\b"""),
            Regex("""\banotei\b|\banotar\b|\baqui\b"""),
            Regex("""\boutro\b|\boutra\b|\bde fora\b"""),
            Regex("""\ba respeito\b"""),
            Regex("""\b(?:falaram|falam|fala) alguma coisa (?:de|do|da)\b"""),
            Regex("""\balguma coisa (?:de|do|da)\b"""),
            Regex("""\bessa semana\b|\besta semana\b"""),
            Regex("""\bou so tem\b|\bso tem\b|\besse ta\b"""),
            Regex("""\b(?:comenta|posta|publica|avalia) la\b|\bcom \d+ la\b|\bpor mim\b"""),
            Regex("""\be o melhor\b"""),
            Regex("""\bque\b"""),
        )
        for (rx in strips) s = s.replace(rx, " ")
        s = s.replace(Regex("""[?.!,;]"""), " ")
            .replace(Regex("""\s+"""), " ").trim()
        // Bordas: preposicao/artigo solto sai; "no" de "kaiju no 8" fica
        // porque nao esta na borda.
        repeat(3) {
            s = s.replace(Regex("""^(?:de|do|da|dos|das|o|a|os|as|um|uma|e|sobre|em|no|na) """), "")
                .replace(Regex(""" (?:de|do|da|dos|das|o|a|os|as|e)$"""), "")
                .trim()
        }
        if (s.isBlank()) return null
        if (s in setOf("dele", "dela", "disso", "esse", "essa", "isso", "ele", "ela")) {
            return null
        }
        // Clausula so de kind ("nota e reviews de X": 1a clausula
        // e so "nota") nao tem titulo; kind nunca vira titulo.
        if (s in setOf(
                "nota", "notas", "avaliacao", "review", "reviews",
                "resenha", "resenhas", "forum", "feed", "discussao",
                "discussoes", "topico", "topicos", "comentarios",
            )
        ) {
            return null
        }
        // Residual so de verbo/pronome nao e titulo.
        val tokens = s.split(" ")
        val nonTitle = setOf(
            "dele", "dela", "disso", "esse", "essa", "isso", "ele", "ela",
            "bem", "mal", "gostando", "reclamando", "ta", "esta", "tao", "eu", "ou", "so", "tem",
        )
        val meaningful = tokens.filter { it !in nonTitle }
        if (meaningful.isEmpty()) return null
        return meaningful.joinToString(" ")
    }

    // ---- Veredito de fonte (wiring frente 3) ----

    private val GENRE_SCOPE_WORDS = setOf(
        "romance", "romances", "comedia", "acao", "terror", "drama",
        "fantasia", "aventura", "misterio", "suspense", "esporte",
        "especiais", "specials", "ova", "ovas", "filme", "filmes",
    )

    private fun slotKindOf(kind: ReiKind): SlotKind? = when (kind) {
        ReiKind.RATING -> SlotKind.NOTA
        ReiKind.REVIEWS -> SlotKind.REVIEW
        ReiKind.FORUM -> SlotKind.FORUM
        ReiKind.FEED -> SlotKind.FEED
        ReiKind.COMMUNITY_OPINION -> SlotKind.GERAL
        else -> null
    }

    /** Coletivo de verdade: sujeito coletivo ou verbo plural de fala. */
    private fun hasCollectiveMarker(nq: String): Boolean =
        Regex("""\b$COLLECTIVE\b.{0,24}\b$SPEECH\b""").containsMatchIn(nq) ||
            Regex(
                """\b(?:falam|dizem|comentam|acham) a respeito\b""" +
                    """|\bo que (?:falam|falaram|dizem|comentam|acham)\b""",
            ).containsMatchIn(nq)

    /**
     * Fonte como ordem, por clausula, na ordem pedida. Regras:
     * comunidade explicita com titulo executa; biblioteca pedida,
     * scope=biblioteca, comparacao, escrita, recomendacao/busca,
     * continuacao com foco e kind/fonte negados passam (donos
     * atuais); contradicao singular titulo+biblioteca clarifica.
     * [hasFocus] = ha titulo vivo p/ continuacao resolver sozinha.
     * [quotedTitle] e fronteira explicita e vence o residual.
     */
    fun sourceVerdict(
        q: String,
        hasFocus: Boolean,
        quotedTitle: String? = null,
    ): ClauseSourceVerdict {
        val nq = normalize(q)
        val clauses = parse(q)
        fun pass(reason: String) =
            ClauseSourceVerdict(ClauseSourceAction.PASS, clauses, reason)
        if (clauses.isEmpty()) return pass("sem-clausula")
        // Correcao manda antes de fonte/kind (ordem pendentes05):
        // "falei X nao Y" e da frente correcao, Y nunca roteia aqui.
        if (ReiIaSlotGate.correcaoFrame(nq) != null) {
            return pass("correcao-dona")
        }
        // Recomendacao/busca junto = multi das Partes, nao rouba.
        if (clauses.any { !it.explicit }) return pass("multi-recomendacao")
        // Entrega com quantidade/genero junto de kind de
        // comunidade ("manda 3 romances de fora e me diz a nota
        // de X") e multi das Partes, mesmo se o parser so fechar
        // a clausula de comunidade. "manda 3 reviews de X" nao
        // tem genero e continua executando.
        val genreWords = setOf(
            "romance", "romances", "comedia", "acao", "terror",
            "drama", "fantasia", "aventura", "misterio", "suspense",
            "shounen", "shoujo", "seinen", "josei", "isekai",
            "esporte", "animes",
        )
        if (Regex(
                """\b(?:manda|mandar|recomenda|recomendar|indica|""" +
                    """indicar|sugere|sugerir|lista|listar)\b""",
            ).containsMatchIn(nq) &&
            nq.split(" ").any { it in genreWords }
        ) {
            return pass("multi-entrega")
        }
        // Escrita fase 1 e comparacao de fontes ja tem dono/recusa.
        if (clauses.any { it.kind == ReiKind.WRITE_REFUSED }) {
            return pass("escrita-fase1")
        }
        if (clauses.any { it.kind == ReiKind.SOURCE_COMPARE }) {
            return pass("comparacao-fonte")
        }
        // Kind negado sai ("nao quero nota, so reviews"): se sobra
        // kind positivo ele executa; se nao sobra, passa.
        val effective = clauses.filterNot { clause ->
            slotKindOf(clause.kind)?.let {
                ReiIaSlotGate.negado(nq, it)
            } == true
        }
        if (effective.isEmpty()) return pass("kind-negado")
        // Fonte negada vence kind ("nao quero anilist, qual a nota"):
        // nunca executar a fonte que o usuario excluiu.
        if (effective.any {
                ReiSource.COMMUNITY_ANILIST in it.negated ||
                    ReiSource.ANILIST_CATALOG in it.negated
            }
        ) {
            return pass("comunidade-negada")
        }
        // Biblioteca pedida e ordem tambem: zero HTTP, dono atual.
        if (effective.any {
                it.kind == ReiKind.LIBRARY_CHECK ||
                    it.kind == ReiKind.LIBRARY_LIST
            }
        ) {
            return pass("biblioteca-dona")
        }
        val quoted = quotedTitle?.takeIf { it.isNotBlank() }
        val titles = (
            if (quoted != null) listOf(normalize(quoted))
            else effective.mapNotNull { it.titleRaw }
            ).distinct()
        val title = titles.singleOrNull()
        // Contradicao: kind de comunidade + titulo singular +
        // "na minha biblioteca" ("qual a nota de Frieren na minha
        // biblioteca?") clarifica nomeando as duas fontes, sem
        // buscar nada neste turno. Scope legitimo plural
        // ("nota dos que eu baixei", titulo genero/categoria)
        // nao e contradicao: passa p/ enumeracao local.
        val scopeEnumeration = Regex(
            """\b(?:dos|das) que\b|\bque eu (?:ja )?(?:tenho|baixei)\b""" +
                """|\bdos de\b|\bquais\b""",
        ).containsMatchIn(nq)
        if (effective.size == 1 &&
            effective[0].kind in COMMUNITY_KINDS &&
            effective[0].titleScope == ReiSource.LIBRARY &&
            title != null && title !in GENRE_SCOPE_WORDS &&
            !scopeEnumeration &&
            Regex("""\b(?:na|da) minha biblioteca\b""")
                .containsMatchIn(nq)
        ) {
            return ClauseSourceVerdict(
                action = ClauseSourceAction.CLARIFY_SOURCE,
                clauses = effective,
                reason = "contradicao-fonte",
                title = title,
                clarifyKind = effective[0].kind,
            )
        }
        // Scope biblioteca (evidence comunidade, universo local):
        // executar sem enumerar a biblioteca trocaria a fonte.
        if (effective.any { it.titleScope == ReiSource.LIBRARY }) {
            return pass("scope-biblioteca")
        }
        if (effective.any { it.kind !in COMMUNITY_KINDS }) {
            return pass("kind-fora-comunidade")
        }
        // Opiniao sem coletivo nao e comunidade ("fala a respeito
        // dele" = detalhe do titulo; "o pessoal fala" = comunidade).
        if (effective.any { it.kind == ReiKind.COMMUNITY_OPINION } &&
            !hasCollectiveMarker(nq)
        ) {
            return pass("fala-sem-coletivo")
        }
        if (titles.isEmpty()) {
            // Continuacao curta com foco ("e as reviews?", "resume
            // esse topico") ja tem dono; sem foco a rota atual pede
            // o anime pelo slot pendente. Nao roubar nenhum dos dois.
            return pass(
                if (hasFocus) "continuacao-foco" else "sem-titulo",
            )
        }
        // Multi com titulos distintos e clausula sem titulo: a
        // composicao e das Partes (pronome em multi nao fecha aqui).
        if (titles.size > 1 && quoted == null &&
            effective.any { it.titleRaw == null }
        ) {
            return pass("multi-titulo-ambiguo")
        }
        // fix-gates: residual sintatico nao e titulo. Ordinal/
        // lista, temporada, verbo coletivo ("reclamando",
        // "elogiando a s2 de X"), resumo/topico e comparacao
        // tem dono nas Partes; executar aqui buscava o lixo
        // literal e pulava template/ordinal/normalizacao.
        if (quoted == null && titles.any { t ->
                Regex(
                    """\b(primeir[oa]|segund[oa]|terceir[oa]|quart[oa]|quint[oa]|sext[oa]|setim[oa]|oitav[oa]|non[oa]|decim[oa]|ultim[oa]|lista|lote|temporada|season|s\d{1,2}|resume|resumo|topico|gostando|reclamando|elogiando|detonando|which|fewer|shorter)\b""",
                ).containsMatchIn(t)
            }
        ) {
            return pass("residual-nao-titulo")
        }
        if (Regex(
                """\b(resume|resumo) (esse|desse|o) topico\b""",
            ).containsMatchIn(nq)
        ) {
            return pass("resumo-continuacao")
        }
        return ClauseSourceVerdict(
            action = ClauseSourceAction.EXECUTE_COMMUNITY,
            clauses = effective,
            reason = if (effective.size > 1) {
                "multi-comunidade-ordem"
            } else {
                "comunidade-explicita"
            },
            title = title,
        )
    }

    // ---- Principal x derivado + capa (relatorio 03, secao 3.4-3.6) ----

    private val DERIVATIVE_SUFFIX = Regex(
        """\b(?:especiais|specials|ova|ovas)\s*$""",
    )

    fun isDerivativeTitle(title: String): Boolean =
        DERIVATIVE_SUFFIX.containsMatchIn(normalize(title))

    /**
     * Penalidade de ranking: derivado nao pedido perde para o
     * principal; derivado pedido pelo nome nao e penalizado.
     * Formato AniList SPECIAL/OVA/MOVIE tambem penaliza.
     */
    fun derivativePenalty(
        title: String,
        format: String?,
        derivativeAsked: Boolean,
    ): Int {
        if (derivativeAsked) return 0
        var penalty = 0
        if (isDerivativeTitle(title)) penalty += 2
        if (format in setOf("SPECIAL", "OVA", "MOVIE")) penalty += 1
        return penalty
    }

    /** Cadeia de capa: sem URL real = sem card, nunca placeholder preto. */
    fun coverOrNull(vararg urls: String?): String? =
        urls.firstOrNull { !it.isNullOrBlank() && it.startsWith("http") }
}
