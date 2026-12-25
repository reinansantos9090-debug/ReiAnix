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
        """(?:fala|falam|falando|diz|dizem|comenta|comentam|comentando|acha|acham|gosta|gostam|gostando|elogia|elogiam|reclama|reclamam)"""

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
            Regex("""\b(?:falam|fala|dizem|diz|comentam) a respeito\b""").containsMatchIn(s) ||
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
            Regex("""\bo que $COLLECTIVE $SPEECH(?: a respeito)?\b"""),
            Regex("""\b$COLLECTIVE (?:ta |esta |tao |estao )?$SPEECH(?: a respeito)?\b"""),
            Regex("""\b(?:falam|fala|dizem|diz|comentam) a respeito\b"""),
            Regex("""\bo que (?:falam|falaram|dizem|estao falando)(?: a respeito)?\b"""),
            Regex("""\b(?:qual|quanto|quanta) (?:e |ta |esta )?(?:a |o )?(?:nota|avaliacao|score)\b"""),
            Regex("""\b(?:so )?(?:a )?(?:nota|avaliacao) (?:de|do|da|dos|das)\b"""),
            Regex("""\b(?:separa|manda|mostra|traz|quero|me diz|me fala|me mostra)\b"""),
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
