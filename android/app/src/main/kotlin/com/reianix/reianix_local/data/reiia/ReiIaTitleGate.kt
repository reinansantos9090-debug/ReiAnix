package com.reianix.reianix_local.data.reiia

import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

/**
 * Frente 02 (titulo/fuzzy) — portao de titulo explicito, puro e sem estado.
 *
 * Regra-mae: quem decide e o span sintatico, nao a substring. Titulo citado
 * mata o contexto velho; extracao incerta pergunta/valida, nunca responde o
 * anime anterior; genero dentro do span do titulo nao vira slot; fuzzy so
 * casa candidato real (biblioteca/cards/lexico/busca validada), nunca
 * keyword de intencao. Sem Android, sem rede: quem chama executa a decisao.
 * Destino: android/.../data/reiia/ReiIaTitleGate.kt (arquivo novo).
 */
object ReiIaTitleGate {

    enum class Origin { QUOTED, AFTER_MARKER, CORRECTION, COMPARISON, BARE, SEED_LIKE }

    data class ExplicitTitle(
        val raw: String,
        /** Indices de token (frase normalizada) do residual; vazio = sem span. */
        val spanTokens: IntRange,
        val origin: Origin,
        val confidence: Double,
        /** Kind explicito da frase atual ("nota"/"reviews"/"forum"/"feed"), se houver. */
        val kind: String? = null,
        /** Titulo proibido na resposta (lado X de uma correcao). */
        val forbidden: String? = null,
        /** Sujeito coletivo ("o pessoal fala"): fonte = comunidade do
         * AniList, nunca biblioteca (pendentes05 invariante 1). */
        val collective: Boolean = false,
    ) {
        val isSeed: Boolean get() = origin == Origin.SEED_LIKE
    }

    enum class Action { KEEP_CONTEXT, NEW_TITLE, SEED_ONLY, ASK_OR_VALIDATE }

    data class Decision(
        val action: Action,
        val explicit: ExplicitTitle?,
        /** Titulos que nao podem aparecer como resposta nesta rodada. */
        val forbiddenTitles: List<String>,
        val clearGenre: Boolean,
        val clearCommunity: Boolean,
        val clearSeed: Boolean,
    )

    // ------------------------------------------------------------------
    // Normalizacao (comparar, nunca exibir)
    // ------------------------------------------------------------------

    fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            // ";" / ":" de titulo (Steins;Gate, Re:Zero) viram espaco,
            // igual ao normalizeInformal do Brain (R6): manter colava
            // "steins;gate" num token so e o fuzzy nunca casava
            // "stains gate" com o candidato real.
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()

    /** Fonetica leve pt-BR + letra dobrada colapsada, so p/ comparar. */
    fun phonetic(s: String): String = normalize(s)
        .replace("ph", "f").replace("tch", "ch").replace("ck", "k")
        .replace('y', 'i')
        .replace(Regex("(.)\\1+"), "$1")

    private fun tokens(q: String): List<String> =
        normalize(q).split(" ").filter { it.isNotEmpty() }

    // ------------------------------------------------------------------
    // 2.1 Extracao do titulo explicito (padroes ancorados, nao substring)
    // ------------------------------------------------------------------

    private val NOT_TITLE = setOf(
        "ele", "ela", "dele", "dela", "esse", "essa", "isso", "aquele",
        "aquela", "outro", "outra", "mais", "continua", "de novo", "sim",
        "nao", "primeiro", "primeira", "segundo", "segunda", "terceiro",
        "terceira", "ultimo", "ultima", "episodio", "temporada", "capitulo",
        // fix-gates: social/retry/comando nunca e titulo solto
        // ("hello", "dnv", "ainda", "se apresenta" viraram busca).
        "hello", "hi", "hey", "hola", "thanks", "ainda", "dnv", "pow",
        "apresenta", "apresentacao", "lista", "biblioteca", "anilist",
        "comunidade", "forum", "resumo", "resume", "topico",
        // Palavra-funcao/coletivo sozinho nunca e titulo: o padrao
        // titulo-na-frente capturava "o" de "o pessoal acha X" e
        // "o que o" de "o que o pessoal ta achando...".
        "o", "a", "e", "de", "do", "da", "dos", "das", "em", "no",
        "na", "um", "uma", "os", "as", "que", "pessoal", "galera",
        "povo", "gente",
    )
    private val INTENT_VERBS = setOf(
        "recomenda", "recomendar", "indica", "indicar", "sugere", "manda",
        "mostra", "quero", "queria", "assistir", "ver", "oi", "ola", "obrigado",
        "obrigada", "valeu", "tchau", "guarda", "lembra", "esquece", "quem",
        "qual", "quais", "como", "onde", "quando", "porque", "voce", "consegue",
        "pode", "sabe", "ajuda", "tenta", "anotei", "jamais",
        // fix-gates: entrega en/es/pt ("dame/passa 3 de
        // adventure" e recomendacao, nunca titulo literal).
        "dame", "passa", "joga", "solta", "bota", "give", "recommend",
        "recomiendame", "muestrame", "quiero", "gracias", "thank",
        "separa", "traz", "lista", "resume", "resumo", "compara",
    )
    /** Caudas que nao fazem parte do titulo (cortadas do residual). */
    private val TAIL = listOf(
        "tem final fechado", "final fechado", "quantos episodios tem",
        "quantos eps tem", "quantas temporadas tem", "de fora da biblioteca",
        "fora da biblioteca", "da biblioteca", "na biblioteca", "no anilist",
        "do anilist", "de fora", "pra mim", "para mim", "por favor",
        "e bom", "e boa", "presta", "vale a pena", "mesmo", "ai", "hoje",
        // seq11: "bleach hoje em dia"/"bleach compensa
        // assistir ainda" — cauda temporal/opiniao fora.
        "hoje em dia", "ainda hoje", "ainda", "atualmente",
        "nos dias de hoje", "compensa assistir", "compensa ver",
        "compensa", "vale assistir", "vale ver",
        "mas mais leve", "mas mais pesado", "mais leve", "mais pesado",
        "sem spoiler", "sem spoilers", "com spoiler", "com spoilers",
    )
    private val KIND_WORDS = mapOf(
        "nota" to "nota", "notas" to "nota", "reviews" to "reviews",
        "review" to "reviews", "forum" to "forum", "topicos" to "forum",
        "feed" to "feed",
        // seq22: historia/sinopse sao kind, nunca titulo.
        "historia" to "sinopse", "sinopse" to "sinopse",
    )

    private fun cleanResidual(raw: String): String? {
        var r = normalize(raw).trim(' ', ',', '?', '!', '.')
        // seq22: "historia de naruto" -> titulo e naruto.
        r = r.replace(Regex("^(?:historia|sinopse) (?:de|do|da) "), "")
        // seq22: "historia de naruto" -> titulo e naruto.
        r = r.replace(Regex("^(?:historia|sinopse) (?:de|do|da) "), "")
        // Corta em clausula nova: "stains gate, tem final fechado?"
        r = r.split(Regex(",|\\?|;|\\bmas\\b|\\bquantos\\b|\\bquantas\\b"))[0].trim()
        // fix-gates: 2a clausula de kind nao entra no titulo
        // ("frieren s2 e reviews de naruto" != titulo unico).
        r = r.split(
            Regex("""\b(?:e|y) (?:a )?(?:nota|reviews?|forum|feed|topicos) (?:de|do|da)\b"""),
        )[0].trim()
        var changed = true
        while (changed) {
            changed = false
            for (tail in TAIL) {
                if (r == tail) return null
                if (r.endsWith(" $tail")) {
                    r = r.removeSuffix(" $tail").trim(); changed = true
                }
            }
            val stripped = r.removePrefix("o ").removePrefix("a ")
                .removePrefix("um ").removePrefix("uma ")
                .removePrefix("do ").removePrefix("da ").removePrefix("de ")
            if (stripped != r) { r = stripped.trim(); changed = true }
        }
        if (r.isEmpty() || r in NOT_TITLE) return null
        val ts = r.split(" ")
        // Residual so de kind/pronome/artigo ("as reviews dele") e
        // continuacao do foco, nunca titulo novo: o marcador "e ..."
        // capturava isso como titulo e matava o contexto.
        if (ts.all {
                it in NOT_TITLE || it in KIND_WORDS ||
                    it.all { c -> c.isDigit() }
            }
        ) return null
        if (ts.size > 8) return null
        return r
    }

    private fun spanOf(qTokens: List<String>, residual: String): IntRange {
        val rt = residual.split(" ")
        for (i in 0..qTokens.size - rt.size) {
            if (qTokens.subList(i, i + rt.size) == rt) return i until i + rt.size
        }
        return IntRange.EMPTY
    }

    /**
     * Extrai no maximo os titulos citados. [quotedTitle] vem do Brain (aspas
     * do texto cru); [genreAliases] so serve p/ genero sozinho nao virar BARE.
     */
    fun extract(
        qRaw: String,
        quotedTitle: String? = null,
        genreAliases: Map<String, String> = emptyMap(),
    ): List<ExplicitTitle> {
        val q = normalize(qRaw)
        val qt = tokens(q)
        if (qt.isEmpty()) return emptyList()
        val kind = qt.firstNotNullOfOrNull { KIND_WORDS[it] }

        fun make(
            raw: String?, origin: Origin, conf: Double,
            forbidden: String? = null, collective: Boolean = false,
            kindOverride: String? = null,
        ): ExplicitTitle? {
            val r = raw?.let { cleanResidual(it) } ?: return null
            return ExplicitTitle(r, spanOf(qt, r), origin, conf,
                kindOverride ?: kind, forbidden, collective)
        }

        // QUOTED: fronteira do usuario, confianca maxima, nunca reescrever.
        quotedTitle?.let { make(it, Origin.QUOTED, 1.0)?.let { t -> return listOf(t) } }

        // CORRECTION print: "falei Lord of Mysteries nao Loid" — X e o
        // titulo novo, Y e proibido e nunca roteia (pendentes05 §4/§5).
        Regex("""^(?:eu )?(?:falei|disse|quis dizer) (.+?) (?:nao|nunca) (.+)$""")
            .find(q)?.let { m ->
                make(m.groupValues[1], Origin.CORRECTION, 0.95,
                    forbidden = cleanResidual(m.groupValues[2]))
                    ?.let { return listOf(it) }
            }
        // CORRECTION: "nao e X, e o Y" / "quis dizer Y" / "corrige: Y, nao X".
        Regex("""\bnao (?:e|era) (.+?)[, ]+(?:e|era) (?:o |a )?(.+)$""")
            .find(q)?.let { m ->
                make(m.groupValues[2], Origin.CORRECTION, 0.95,
                    forbidden = cleanResidual(m.groupValues[1]))
                    ?.let { return listOf(it) }
            }
        Regex("""\bquis dizer (?:o |a )?(.+)$""").find(q)?.let { m ->
            make(m.groupValues[1], Origin.CORRECTION, 0.9)?.let { return listOf(it) }
        }
        Regex("""\bcorrige:? (?:o |a )?(.+?)(?:,? nao (.+))?$""").find(q)?.let { m ->
            make(m.groupValues[1], Origin.CORRECTION, 0.9,
                forbidden = cleanResidual(m.groupValues[2]))
                ?.let { return listOf(it) }
        }
        // "nao, quero saber de Y" (correcao sem X nomeado).
        Regex("""^nao,? (?:quero saber|me fala|fala|conta) (?:do|da|de|sobre) (.+)$""")
            .find(q)?.let { m ->
                make(m.groupValues[1], Origin.CORRECTION, 0.9)?.let { return listOf(it) }
            }

        // SEED_LIKE: seed de recomendacao, nao foco.
        Regex("""\b(?:tipo|parecido com|parecida com|semelhante a|estilo de) (?:o |a )?(.+)$""")
            .find(q)?.let { m ->
                make(m.groupValues[1], Origin.SEED_LIKE, 0.9)?.let { return listOf(it) }
            }

        // COMPARISON: dois titulos, nenhum cai p/ contexto.
        Regex("""\bcompara (?:o |a )?(.+?) (?:e|com) (?:o |a )?(.+)$""").find(q)?.let { m ->
            val a = make(m.groupValues[1], Origin.COMPARISON, 0.9)
            val b = make(m.groupValues[2], Origin.COMPARISON, 0.9)
            if (a != null && b != null) return listOf(a, b)
        }

        // TITULO NA FRENTE (print): "<titulo> (me) oque (o pessoal)
        // fala (a respeito) (dele)" e "<titulo> me fala a respeito
        // dele". Sem coletivo = detalhe/opiniao do titulo novo; com
        // coletivo = comunidade do AniList (uma palavra troca a fonte).
        Regex(
            """^(.+?) (?:me )?(?:oque|o que) (?:o |a )?(pessoal|galera|povo|gente|comunidade) """ +
                """(?:fala|falam|diz|dizem|acha|acham|comenta|comentam)""" +
                """(?: a respeito)?(?: dele| dela| disso)?$""",
        ).find(q)?.let { m ->
            make(m.groupValues[1], Origin.AFTER_MARKER, 0.95,
                collective = true, kindOverride = "geral")
                ?.let { return listOf(it) }
        }
        Regex(
            """^(.+?) (?:me )?(?:oque|o que) (?:fala|falam|diz|dizem)""" +
                """(?: a respeito)?(?: dele| dela| disso)?$""",
        ).find(q)?.let { m ->
            make(m.groupValues[1], Origin.AFTER_MARKER, 0.9)
                ?.let { return listOf(it) }
        }
        Regex(
            """^(.+?) (?:me )?(?:fala|conta) a respeito(?: dele| dela| disso)?$""",
        ).find(q)?.let { m ->
            make(m.groupValues[1], Origin.AFTER_MARKER, 0.9)
                ?.let { return listOf(it) }
        }
        // "<titulo> oque o pessoal fala. a respeito": o ponto vira
        // espaco na normalizacao e a cauda "a respeito" ja foi cortada
        // pelos padroes acima; coletivo sem "oque" idem:
        Regex(
            """^(.+?) (?:o |a )?(pessoal|galera|povo|gente|comunidade) """ +
                """(?:fala|falam|diz|dizem|acha|acham|comenta|comentam)""" +
                """(?: a respeito)?(?: dele| dela)?$""",
        ).find(q)?.let { m ->
            make(m.groupValues[1], Origin.AFTER_MARKER, 0.95,
                collective = true, kindOverride = "geral")
                ?.let { return listOf(it) }
        }

        // Coletivo com titulo no fim: "o que o pessoal fala de X" /
        // "oque falam a respeito de X" (mesmo slot do titulo na frente).
        Regex(
            """^(?:oque|o que) (?:(?:o |a )?(?:pessoal|galera|povo|gente|comunidade) """ +
                """(?:fala|falam|diz|dizem|acha|acham|comenta|comentam)|""" +
                """(?:falam|dizem|acham|comentam)) (?:a respeito )?(?:de|sobre) (.+)$""",
        ).find(q)?.let { m ->
            make(m.groupValues[1], Origin.AFTER_MARKER, 0.95,
                collective = true, kindOverride = "geral")
                ?.let { return listOf(it) }
        }

        // fix6 R6 C10: coletivo-objeto — "o pessoal acha
        // Kaguya-sama engracado ou so romance meloso?" e
        // opiniao da comunidade sobre o titulo, nao busca:
        // o marcador generico "acha" capturava o resto como
        // titulo e caia em buscar. Titulo corta no predicado
        // ou na alternativa ("ou ...").
        Regex(
            """^(?:o que )?(?:o |a )?(?:pessoal|galera|povo|gente|comunidade) """ +
                // frente4 seq17: passado de sentimento
                // (gostou/curtiu/aprovou/...) e o mesmo
                // coletivo; recorte final/fim/comeco
                // antes do titulo sai do span.
                """(?:acha|acham|fala|falam|diz|dizem|comenta|comentam|gosta|gostam|gostou|gostaram|curtiu|curtiram|aprovou|aprovaram|odiou|odiaram|amou|amaram|elogiou|elogiaram|criticou|criticaram|reclamou|reclamaram) """ +
                """(?:(?:do|da|de|o|a) (?:final|fim|comeco|inicio|arco final|ultimo arco) (?:de|do|da) |de |do |da |sobre )?(?:o |a )?(.+?)(?: ou .+)?$""",
        ).find(q)?.let { m ->
            val predicado = Regex(
                """\b(?:engracado|engracada|bom|boa|ruim|meloso|melosa|chato|chata|""" +
                    """legal|triste|fofo|fofa|fraco|fraca|forte|mediano|mediana|""" +
                    """vale a pena|presta|e bom|e boa)\b.*$""",
            )
            val titulo = predicado.replace(m.groupValues[1], "").trim()
            make(titulo, Origin.AFTER_MARKER, 0.95,
                collective = true, kindOverride = "geral")
                ?.let { return listOf(it) }
        }

        // AFTER_MARKER (kind carrega, titulo troca).
        val markers = listOf(
            Regex("""\b(?:nota|notas|reviews|review|forum|topicos|feed) (?:do|da|de) (?:o |a )?(.+)$""") to 0.95,
            Regex("""\b(?:me fala|fala|conta|me conta) (?:do|da|de|sobre) (?:o |a )?(.+)$""") to 0.95,
            Regex("""^(?:pera,? )?(?:agora )?(?:e|e o|e a) (?:o |a )?(.+)$""") to 0.85,
            Regex("""\bagora (?:o|a) (.+)$""") to 0.85,
            Regex("""\b(?:procura|busca|acha|pesquisa) (?:o |a )?(.+)$""") to 0.9,
            Regex("""\bquantos (?:episodios|eps) tem (?:o |a )?(.+)$""") to 0.9,
            Regex("""\bquantas temporadas tem (?:o |a )?(.+)$""") to 0.9,
            Regex("""\bquem (?:criou|fez|escreveu) (?:o |a )?(.+)$""") to 0.9,
            Regex("""^sobre (?:o |a )?(.+)$""") to 0.85,
        )
        for ((re, conf) in markers) {
            re.find(q)?.let { m ->
                make(m.groupValues[1], Origin.AFTER_MARKER, conf)
                    ?.let { return listOf(it) }
            }
        }
        // "e o X, quantos eps tem" / "o X e bom?" — residual antes da pergunta.
        Regex("""^(?:e )?(?:o|a) (.+?)(?:,| e bom| presta| quantos| tem final)""")
            .find(q)?.let { m ->
                make(m.groupValues[1], Origin.AFTER_MARKER, 0.8)
                    ?.let { return listOf(it) }
            }

        // BARE: frase curta sem verbo de intencao/pronome/ordinal/"mais".
        // Humor/estado ("to triste hoje") nunca e titulo solto.
        // fix-gates: digito/qty+genero/fonte/temporada/lista
        // tambem nao — BARE so sobra p/ nome solto provavel
        // ("loid of mysteries"); genero dentro do nome fica.
        val bareLixo = qt.any { t -> t.any { it.isDigit() } } ||
            Regex("""\b\d{1,2}\s+de\b""").containsMatchIn(q) ||
            Regex("""\bs\d{1,2}\b""").containsMatchIn(q) ||
            qt.any {
                it in setOf(
                    "biblioteca", "anilist", "comunidade", "lista",
                    "temporada", "season", "fora", "dentro",
                )
            }
        if (!bareLixo && qt.size <= 6 && qt.none {
                it in INTENT_VERBS || it in NOT_TITLE || it in MOOD ||
                    it in setOf("to", "estou", "hoje", "agora", "bem", "mal")
            } &&
            q !in genreAliases && qt.none { KIND_WORDS.containsKey(it) }
        ) {
            make(q, Origin.BARE, 0.55)?.let { return listOf(it) }
        }
        return emptyList()
    }

    /** Mesmo titulo com typo nao e titulo novo ("cowboy bepop" ~ foco). */
    fun isSameTitle(a: String, b: String): Boolean =
        normalize(a) == normalize(b) || scoreCandidate(a, b).let {
            it.accepted && it.value >= 0.85
        }

    /**
     * 2.2 Transicao: titulo novo explicito mata contexto; incerto pergunta/
     * valida com o velho congelado (proibido responder), nunca o velho.
     */
    fun decide(
        explicit: ExplicitTitle?,
        currentTitles: List<String?>,
    ): Decision {
        val current = currentTitles.filterNotNull().filter { it.isNotBlank() }
        if (explicit == null) {
            return Decision(Action.KEEP_CONTEXT, null, emptyList(),
                clearGenre = false, clearCommunity = false, clearSeed = false)
        }
        val forbidden = (current + listOfNotNull(explicit.forbidden))
            .filter { !isSameTitle(explicit.raw, it) }
        if (current.any { isSameTitle(explicit.raw, it) } &&
            explicit.origin != Origin.CORRECTION
        ) {
            return Decision(Action.KEEP_CONTEXT, explicit, emptyList(),
                clearGenre = false, clearCommunity = false, clearSeed = false)
        }
        if (explicit.isSeed) {
            return Decision(Action.SEED_ONLY, explicit, listOf(explicit.raw),
                clearGenre = false, clearCommunity = false, clearSeed = false)
        }
        val action = if (explicit.confidence >= 0.8) Action.NEW_TITLE
            else Action.ASK_OR_VALIDATE
        return Decision(action, explicit, forbidden,
            clearGenre = true, clearCommunity = true, clearSeed = true)
    }

    // ------------------------------------------------------------------
    // 3.1 Spans protegidos p/ correctIntentTokens (proteger antes)
    // ------------------------------------------------------------------

    /**
     * Indices de token que a correcao de intencao NAO pode reescrever: span
     * do titulo, token desconhecido (nome ate prova contraria), posicao de
     * nome (artigo + desconhecido + desconhecido: "o loid forger"), token
     * com digito/simbolo de titulo e token colado longo (vai p/ segmentacao).
     * [knownVocab] = vocabulario pt/intencao conhecido do Brain/Fuzzy.
     */
    fun protectedTokenIndexes(
        qRaw: String,
        explicit: ExplicitTitle?,
        knownVocab: Set<String>,
    ): Set<Int> {
        val qt = tokens(qRaw)
        val out = mutableSetOf<Int>()
        explicit?.spanTokens?.forEach { out += it }
        qt.forEachIndexed { i, tok ->
            // frente2: desconhecido SOZINHO nao protege — "notta" fora
            // do span e typo de intencao e tem que corrigir p/ "nota"
            // (protecao total da spec 02 §3.1 quebraria isso). Quem
            // protege e o span citado + posicao de nome abaixo.
            if (tok.any { it.isDigit() } || ':' in tok || ';' in tok) out += i
            if (tok.length >= 9 && tok !in knownVocab) out += i
            // Sintagma de nome: artigo + desconhecido (+ sobrenome desconhecido).
            if (tok in setOf("o", "a", "do", "da") &&
                qt.getOrNull(i + 1)?.let { it !in knownVocab } == true
            ) {
                out += i + 1
                if (qt.getOrNull(i + 2)?.let { it !in knownVocab } == true) out += i + 2
            }
            if (tok == "personagem") qt.getOrNull(i + 1)?.let { out += i + 1 }
        }
        return out
    }

    // ------------------------------------------------------------------
    // 3.2 Pontuacao de candidato (tabela da spec) + margem
    // ------------------------------------------------------------------

    data class Score(val value: Double, val accepted: Boolean, val hasAnchor: Boolean)

    private val NON_ANCHOR = setOf("on", "no", "x", "de", "do", "da", "the", "a", "o", "e")
    private val PT_COMMON = setOf(
        "nota", "mais", "forma", "revista", "familia", "casa", "tempo",
        "coisa", "muito", "pouco", "bom", "boa", "novo", "nova",
    )

    private fun tokenMatch(query: String, cand: String, anchored: Boolean): Double? {
        val a = phonetic(query); val b = phonetic(cand)
        if (a == b) {
            // Igual so na fonetica (letra dobrada colapsada, y->i,
            // ph->f) nao e exato: "bal" nao pode valer 1.0 contra
            // "ball" e vencer "balx" sem margem — perto e pergunta.
            // Penaliza como 1 edicao, igual ao caminho de typo.
            val nq = normalize(query); val nc = normalize(cand)
            if (nq == nc) return 1.0
            return 1.0 - 1.0 / max(nq.length, nc.length)
        }
        val len = max(a.length, b.length)
        val edits = ReiIaFuzzy.damerauLevenshtein(a, b, 3)
        val sim = 1.0 - edits.toDouble() / len
        val ok = when {
            // <=3: so exato, salvo typo de 1 com ancora exata no sintagma
            // ("chainsaw mam"); sozinho ("mob") a cobertura reprova depois.
            min(a.length, b.length) <= 3 -> edits <= 1 && anchored
            len <= 5 -> edits <= 1 && anchored
            else -> edits <= 2 && sim >= 0.70
        }
        return if (ok) sim else null
    }

    fun scoreCandidate(query: String, candidate: String): Score {
        val q = tokens(query); val c = tokens(candidate)
        if (q.isEmpty() || c.isEmpty()) return Score(0.0, false, false)
        if (normalize(query) == normalize(candidate)) return Score(1.0, true, true)
        // Colado == candidato sem espacos ("spyxfamily").
        // Igual so na fonetica (letra dobrada colapsada)
        // nao e exato: "dragon bal" x "Dragon Ball"
        // valia 0,98 e vencia "Dragon Balx" (0,875) sem
        // margem. Penaliza pelas edicoes no texto
        // normalizado, igual ao tokenMatch: perto
        // continua pergunta (Ambiguous), nunca chute.
        if (phonetic(query).replace(" ", "") ==
            phonetic(candidate).replace(" ", "")
        ) {
            val nq = normalize(query).replace(" ", "")
            val nc = normalize(candidate).replace(" ", "")
            val edits =
                ReiIaFuzzy.damerauLevenshtein(nq, nc, 3)
            val penalty = if (edits == 0) 0.0 else
                edits.toDouble() / max(nq.length, nc.length)
            return Score(0.98 - penalty, true, true)
        }
        // Palavra pt comum sozinha nunca vira titulo por fuzzy.
        if (q.size == 1 && q[0] in PT_COMMON) return Score(0.0, false, false)
        val used = BooleanArray(c.size)
        var total = 0.0; var matched = 0; var anchor = false
        // Ancora primeiro: token exato/quase-exato fora das stopwords.
        for (pass in 0..1) {
            for (qtok in q) {
                if (pass == 0 && qtok in NON_ANCHOR) continue
                var best = -1; var bestSim = 0.0
                for (j in c.indices) {
                    if (used[j]) continue
                    val sim = tokenMatch(qtok, c[j], anchored = anchor ||
                        q.any { it in c && it !in NON_ANCHOR }) ?: continue
                    if (sim > bestSim) { bestSim = sim; best = j }
                }
                if (best >= 0) {
                    used[best] = true; total += bestSim; matched++
                    if (qtok !in NON_ANCHOR && (bestSim >= 0.9 ||
                        (qtok.length >= 6 && bestSim >= 0.70))) anchor = true
                }
            }
            if (matched == q.size) break
        }
        val coverage = matched.toDouble() / c.size
        val value = (total / max(q.size, c.size)).coerceIn(0.0, 1.0)
        val accepted = anchor && coverage >= 0.6 && value >= 0.7 &&
            (q.size > 1 || value >= 0.70)
        return Score(value, accepted, anchor)
    }

    sealed interface Pick {
        data class Accepted(val title: String, val score: Double) : Pick
        data class Ambiguous(val first: String, val second: String) : Pick
        data object None : Pick
    }

    /** Margem >= 0,08 sobre o 2o; perto = pergunta curta, nunca chute. */
    fun pickCandidate(query: String, candidates: List<String>): Pick {
        val scored = candidates.distinct()
            .map { it to scoreCandidate(query, it) }
            .filter { it.second.accepted }
            .sortedByDescending { it.second.value }
        if (scored.isEmpty()) return Pick.None
        val top = scored[0]
        val second = scored.getOrNull(1)
        if (second != null && top.second.value - second.second.value < 0.08 &&
            normalize(top.first) != normalize(second.first)
        ) {
            return Pick.Ambiguous(top.first, second.first)
        }
        return Pick.Accepted(top.first, top.second.value)
    }

    /**
     * Nome completo vence palavra comum isolada (regra Lord/Loid sem lista
     * de nomes): sintagma de entidade aceito nao compete com keyword.
     */
    fun pickEntity(phrase: String, entities: List<String>): String? =
        (pickCandidate(phrase, entities) as? Pick.Accepted)?.title

    // ------------------------------------------------------------------
    // 3.3 Titulo colado = segmentacao competitiva
    // ------------------------------------------------------------------

    sealed interface Glued {
        data class Title(val title: String, val coverage: Double) : Glued
        data class IntentPhrase(val words: List<String>, val coverage: Double) : Glued
        data object Unknown : Glued
    }

    fun segmentGlued(
        token: String,
        titleLexicon: List<String>,
        intentVocab: Set<String>,
    ): Glued {
        val s = phonetic(token).replace(" ", "")
        if (s.length < 6) return Glued.Unknown
        // Hipotese titulo: forma colada de um candidato, cobertura ~total.
        val titleHit = titleLexicon
            .map { it to phonetic(it).replace(" ", "") }
            .filter { (_, glued) ->
                glued == s || (glued.length >= 6 &&
                    ReiIaFuzzy.damerauLevenshtein(s, glued, 2) <=
                    if (s.length >= 9) 2 else 1)
            }
            .maxByOrNull { it.second.length }
        val titleCoverage = titleHit?.let {
            1.0 - ReiIaFuzzy.damerauLevenshtein(s, it.second, 3)
                .toDouble() / max(s.length, it.second.length)
        } ?: 0.0
        // Hipotese frase pt: DP de segmentacao contra vocabulario de intencao.
        val vocab = intentVocab.map { phonetic(it) }.filter { it.length >= 2 }.toSet()
        val best = IntArray(s.length + 1) { -1 }; best[0] = 0
        val prev = IntArray(s.length + 1) { -1 }
        for (i in s.indices) {
            if (best[i] < 0) continue
            for (j in i + 2..min(s.length, i + 14)) {
                if (s.substring(i, j) in vocab && best[j] < best[i] + (j - i)) {
                    best[j] = best[i] + (j - i); prev[j] = i
                }
            }
        }
        val intentCoverage = (0..s.length).maxOf { best[it] }
            .toDouble() / s.length
        val intentWords = mutableListOf<String>()
        if (intentCoverage >= 0.85) {
            var end = (0..s.length).maxByOrNull { best[it] } ?: 0
            while (end > 0 && prev[end] >= 0) {
                intentWords += s.substring(prev[end], end); end = prev[end]
            }
            intentWords.reverse()
        }
        return when {
            titleHit != null && titleCoverage >= 0.85 &&
                titleCoverage - intentCoverage >= 0.10 ->
                Glued.Title(titleHit.first, titleCoverage)
            intentCoverage >= 0.85 && intentCoverage - titleCoverage >= 0.10 ->
                Glued.IntentPhrase(intentWords, intentCoverage)
            else -> Glued.Unknown // residual desconhecido: pergunta/busca validada
        }
    }

    // ------------------------------------------------------------------
    // 4. Genero so em slot de genero; span de titulo vence
    // ------------------------------------------------------------------

    data class GenreHit(val genre: String, val spanTokens: IntRange)

    private val MOOD = setOf(
        "triste", "leve", "leves", "familia", "sangue", "fofinho",
        "fofinha", "engracado", "engracada", "chorar", "apaixonado",
        "apaixonada", "suspirar", "tranquilo", "tranquila",
    )
    private val REQUEST = setOf(
        "recomenda", "recomendar", "indica", "indicar", "sugere", "manda",
        "quero", "queria", "separa", "passa", "joga",
    )

    /**
     * Devolve genero so se em posicao de genero: pedido+"de", quantificador,
     * ou bare curto. Dentro do span do titulo, apos marcador de citacao,
     * plural ingles fora de pedido e humor sem pedido nao contam.
     */
    fun genreSlot(
        qRaw: String,
        genreAliases: Map<String, String>,
        explicit: ExplicitTitle? = null,
        pendingGenreSlot: Boolean = false,
    ): GenreHit? {
        val q = normalize(qRaw); val qt = tokens(q)
        val hasRequest = qt.any { it in REQUEST } ||
            qt.any { it.all { c -> c.isDigit() } } || pendingGenreSlot
        var best: GenreHit? = null
        for ((alias, genre) in genreAliases) {
            val at = tokens(alias)
            if (at.isEmpty()) continue
            for (i in 0..qt.size - at.size) {
                if (qt.subList(i, i + at.size) != at) continue
                val span = i until i + at.size
                // Titulo vence: genero contido no span citado e descartado.
                if (explicit != null && !explicit.spanTokens.isEmpty() &&
                    span.first >= explicit.spanTokens.first &&
                    span.last <= explicit.spanTokens.last
                ) continue
                if (alias in MOOD && !hasRequest) continue
                val englishPlural = at.size == 1 &&
                    (alias.endsWith("ies") || (alias.endsWith("s") &&
                        alias !in setOf("romances", "dramas", "comedias", "acoes")))
                if (englishPlural && !hasRequest) continue
                val inSlot = hasRequest || qt.size <= 3 ||
                    qt.getOrNull(i - 1) == "de"
                if (!inSlot) continue
                if (best == null || i > best!!.spanTokens.first) {
                    best = GenreHit(genre, span)
                }
            }
        }
        return best
    }

    /** genreGuess apertado: sem verbo de pedido/"mais", nao sintetiza lista. */
    fun genreGuessAllowed(qRaw: String): Boolean {
        val qt = tokens(qRaw)
        return qt.any { it in REQUEST } ||
            qt.any { it in setOf("mais", "outro", "outra", "outros", "outras") }
    }

    // ------------------------------------------------------------------
    // 3.4 Validacao pos-busca: nao apresentar vizinho como se fosse pedido
    // ------------------------------------------------------------------

    sealed interface Validation {
        data class Accepted(val title: String) : Validation
        /** "Nao achei X. O mais perto foi Y, e esse?" */
        data class AskClosest(val closest: String) : Validation
        data object NotFound : Validation
    }

    fun validateSearch(
        residual: String,
        results: List<Pair<String, List<String>>>, // titulo + sinonimos/romaji/ingles
    ): Validation {
        if (results.isEmpty()) return Validation.NotFound
        val allNames = results.flatMap { (title, syns) ->
            (listOf(title) + syns).map { it to title }
        }
        return when (val pick = pickCandidate(residual, allNames.map { it.first })) {
            is Pick.Accepted -> Validation.Accepted(
                allNames.first { it.first == pick.title }.second)
            is Pick.Ambiguous -> Validation.AskClosest(
                allNames.first { it.first == pick.first }.second)
            Pick.None -> {
                // Vizinho fraco vira pergunta, nunca card confiante.
                val closest = results.maxByOrNull {
                    scoreCandidate(residual, it.first).value
                }
                if (closest != null &&
                    scoreCandidate(residual, closest.first).value >= 0.45
                ) Validation.AskClosest(closest.first)
                else Validation.NotFound
            }
        }
    }
}
