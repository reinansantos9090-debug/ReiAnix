package com.reianix.reianix_local.data.reiia

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Tolerância a erro de digitação do Rei (rodada Inteligência Máxima).
 *
 * Motivação (falha real, 2026-12-22): "dragon ball berus",
 * "Pragon Ball Super: Beerus" e até "dragon Ball Super: Beerus" caíram na
 * resposta genérica. Eram DOIS buracos, não um:
 *  1. título solto (sem verbo de intenção) não tinha caminho nenhum no
 *     cérebro — nem com a grafia certa;
 *  2. nenhum matching tolerava letra errada fora da biblioteca local
 *     (o fuzzy do gateway só roda se `buscar` for chamado).
 *
 * Este arquivo é puro (sem Android, sem rede, sem estado): só pontua,
 * corrige token de intenção, corrige título conhecido, reconhece título
 * solto e monta a escada de termos para retry de busca. Quem chama decide
 * o que fazer com o resultado. Nenhuma função aqui executa ação no app.
 *
 * Regra de ouro: fuzzy NUNCA sequestra frase normal. Para isso cada
 * correção passa por portões independentes (comprimento, distância máxima
 * por palavra, similaridade mínima, margem sobre a 2ª opção, blocklist de
 * palavras reais do português, posição do token na frase). Se qualquer
 * portão reprova, o texto fica como o usuário escreveu.
 */
object ReiIaFuzzy {

    /** Resultado de uma correção: texto final + se mudou + confiança 0..1. */
    data class Correction(
        val original: String,
        val corrected: String,
        val changed: Boolean,
        val confidence: Double,
    )

    // ------------------------------------------------------------------
    // Núcleo: distância, trigramas, similaridade
    // ------------------------------------------------------------------

    /**
     * Damerau-Levenshtein (optimal string alignment: inserção, remoção,
     * substituição e transposição de vizinhos custam 1) com banda e corte
     * antecipado. Se a distância passar de [maxDistance], devolve
     * `maxDistance + 1` sem terminar a matriz — é o que mantém o custo
     * baixo ao varrer vocabulário/biblioteca. Memória: 3 linhas.
     */
    fun damerauLevenshtein(a: String, b: String, maxDistance: Int = Int.MAX_VALUE): Int {
        if (a == b) return 0
        val la = a.length
        val lb = b.length
        if (la == 0) return lb
        if (lb == 0) return la
        if (abs(la - lb) > maxDistance) return maxDistance + 1
        val band = if (maxDistance == Int.MAX_VALUE) max(la, lb) else maxDistance
        var prevPrev = IntArray(lb + 1) { Int.MAX_VALUE / 2 }
        var prev = IntArray(lb + 1) { it }
        var curr = IntArray(lb + 1)
        for (i in 1..la) {
            curr[0] = i
            val jFrom = max(1, i - band)
            val jTo = min(lb, i + band)
            if (jFrom > 1) curr[jFrom - 1] = Int.MAX_VALUE / 2
            var rowMin = curr[0]
            for (j in jFrom..jTo) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    min(prev[j] + 1, curr[j - 1] + 1),
                    prev[j - 1] + cost,
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, prevPrev[j - 2] + 1)
                }
                curr[j] = best
                if (best < rowMin) rowMin = best
            }
            if (jTo < lb) curr[jTo + 1] = Int.MAX_VALUE / 2
            // Linha inteira acima do teto: nenhuma continuação volta.
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prevPrev; prevPrev = prev; prev = curr; curr = tmp
        }
        return prev[lb]
    }

    /** Colapsa letras repetidas: "beerus" -> "berus", "notta" -> "nota". */
    fun squeeze(s: String): String {
        if (s.length < 2) return s
        val out = StringBuilder(s.length)
        for (c in s) if (out.isEmpty() || out[out.length - 1] != c) out.append(c)
        return out.toString()
    }

    private fun trigrams(s: String): Set<String> {
        val padded = "  $s "
        if (padded.length < 3) return setOf(padded)
        val out = HashSet<String>(padded.length)
        for (i in 0..padded.length - 3) out.add(padded.substring(i, i + 3))
        return out
    }

    /** Dice sobre trigramas com padding estilo pg_trgm. 0..1. */
    fun trigramDice(a: String, b: String): Double {
        if (a == b) return 1.0
        val ta = trigrams(a)
        val tb = trigrams(b)
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        val (small, large) = if (ta.size <= tb.size) ta to tb else tb to ta
        var hits = 0
        for (t in small) if (t in large) hits++
        return 2.0 * hits / (ta.size + tb.size)
    }

    private fun commonPrefixRatio(a: String, b: String): Double {
        val limit = min(a.length, b.length)
        var n = 0
        while (n < limit && a[n] == b[n]) n++
        return n.toDouble() / max(a.length, b.length)
    }

    /**
     * Similaridade combinada de UMA palavra, 0..1.
     * Pesos calibrados nos casos reais: edição manda (0,65), trigramas
     * desempatam (0,25), prefixo comum ajuda truncamento (0,10).
     * Igualdade após squeeze ("berus"/"beerus") vale 0,96: letra dobrada
     * faltando/sobrando é o typo mais comum em nome estrangeiro.
     * Exemplos medidos: pragon/dragon 0,69 · reviu/review 0,65 ·
     * anilis/anilist 0,84 · forma/forum 0,58 · animes/anilist 0,51.
     */
    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val edit = 1.0 - damerauLevenshtein(a, b).toDouble() / max(a.length, b.length)
        var score = 0.65 * edit + 0.25 * trigramDice(a, b) + 0.10 * commonPrefixRatio(a, b)
        if (min(a.length, b.length) >= 4 && squeeze(a) == squeeze(b)) {
            score = max(score, 0.96)
        }
        return score.coerceIn(0.0, 1.0)
    }

    /**
     * Score de título inteiro (várias palavras), 0..1.
     * Cobertura dos tokens da BUSCA (cada token casa no máximo um token do
     * título, guloso pelo melhor par), com penalidade leve para título
     * muito mais longo que a busca — "naruto" não vira certeza em
     * "boruto naruto next generations" (0,85, faixa "parecido"), mas
     * continua achável. Token só conta se similaridade >= 0,55.
     * Faixas de uso: >= 0,85 afirma; 0,60..0,85 mostra como parecido;
     * 0,50..0,60 só entra em lista de candidatos; < 0,50 não afirma nada.
     */
    fun titleScore(query: String, title: String): Double {
        val q = AiLibraryGateway.normalize(query)
        val t = AiLibraryGateway.normalize(title)
        if (q.isEmpty() || t.isEmpty()) return 0.0
        if (q == t) return 1.0
        val qTokens = q.split(" ")
        val tTokens = t.split(" ")
        val used = BooleanArray(tTokens.size)
        var total = 0.0
        for (qt in qTokens) {
            var best = 0.0
            var bestIdx = -1
            for (j in tTokens.indices) {
                if (used[j]) continue
                val s = similarity(qt, tTokens[j])
                if (s > best) { best = s; bestIdx = j }
            }
            if (bestIdx >= 0 && best >= 0.55) {
                used[bestIdx] = true
                total += best
            }
        }
        val coverage = total / qTokens.size
        val lengthFactor = 0.80 + 0.20 * min(1.0, qTokens.size.toDouble() / tTokens.size)
        val whole = similarity(q.replace(" ", ""), t.replace(" ", "")) * 0.98
        return max(coverage * lengthFactor, whole).coerceIn(0.0, 1.0)
    }

    /** Distância máxima tolerável pelo comprimento (título/vocabulário). */
    fun maxEditsForLength(length: Int): Int = when {
        length <= 3 -> 0
        length <= 5 -> 1
        length <= 8 -> 2
        else -> 3
    }

    // ------------------------------------------------------------------
    // Palavras reais que NUNCA viram outra coisa
    // ------------------------------------------------------------------

    /**
     * Português (e inglês de título) de verdade, perto de alguma palavra-
     * chave: sem esta lista, "death note" viraria "death nota" e dispararia
     * intenção de nota; "índio" viraria "indica"; "forma" viraria "forum".
     * Token nesta lista nunca é reescrito — nem por intenção, nem por título.
     */
    private val NEVER_REWRITE by lazy { setOf(
        // perto de nota/review/forum/feed
        "note", "death", "nada", "novo", "nova", "nora", "mota", "rota",
        "forma", "forno", "foro", "forte", "fede", "fome", "revista",
        "rever", "revela", "noticia", "noticias",
        // perto de indica/sugere/busca
        "indio", "india", "indica", "indice", "sujeira", "busco", "buscou",
        // perto de anilist/biblioteca/anime
        "animes", "anime", "biblia", "biblias", "lista", "listas",
        // palavras comuns que são/foram vocabulário de título
        "super", "solo", "sola", "sala", "bola", "ball", "saga", "zero",
        "hero", "heroi", "familia", "familias", "demonio", "dragao",
        "acao", "acai", "drama", "romance", "comedia", "terror",
        // conversa normal
        "favor", "comenta", "comentar", "slice", "life", "love", "school",
        "favorita", "favoritas", "favoritar",
        "quero", "queria", "assistir", "assistindo", "hoje", "agora",
        "obrigado", "obrigada", "valeu", "tchau", "mais", "outro", "outra",
        "outros", "outras", "continua", "sim", "nao", "pode", "guardar",
        "primeiro", "primeira", "segundo", "segunda", "terceiro", "terceira",
        "esse", "essa", "isso", "ele", "ela", "dele", "dela", "voce",
        "como", "onde", "quando", "porque", "qual", "quais", "quanto",
        "quantos", "quantas", "tem", "tenho", "fala", "falar", "diz",
        "gostei", "gosto", "bom", "boa", "muito", "pouco", "casa",
        "tempo", "dia", "noite", "manha", "tarde", "coisa", "coisas",
        // R10: atributo do lote e palavra exata do usuario —
        // "mais curto" nao vira verbo de escrita "curte"
        // (compara pt sequestrado pelo fuzzy, R9-D).
        "curto", "curta", "curtos", "curtas", "longo", "longa",
        "pesado", "pesada", "triste", "leve", "agitado",
        "agitada", "calmo", "calma", "chato", "chata",
        "curtinho", "curtinha",
        // So portugues (borda en): palavra inglesa
        // exata nao e typo de pt — "episodes" virava
        // "episodios" e quebrava o canone factual en
        // ("how many episodes does frieren have"
        // caia em busca de titulo sem o fato).
        "episode", "episodes", "season", "seasons",
    )
    }

    // ------------------------------------------------------------------
    // Fuzzy de intenção: notta, reviu, forun, anilis, recomeda...
    // ------------------------------------------------------------------

    /** Forma canônica (a que os gatilhos atuais já reconhecem) + teto de edição. */
    private data class Keyword(val form: String, val maxEdits: Int)

    /**
     * Tetos por palavra, não genéricos: palavra curta ou com vizinha real
     * perigosa tem teto baixo. "feed" e "acao" são exatas (fede/açaí);
     * "indica"/"sugere" teto 1 (índio); "review" teto 2 porque "reviu"
     * (fonético) está a 2 e não tem vizinha real.
     */
    private val INTENT_KEYWORDS by lazy { listOf(
        Keyword("nota", 1), Keyword("notas", 1),
        Keyword("avaliacao", 2), Keyword("avaliado", 2), Keyword("score", 1),
        Keyword("review", 2), Keyword("reviews", 2), Keyword("resenha", 1),
        Keyword("resenhas", 1),
        Keyword("forum", 1), Keyword("discussao", 2), Keyword("discussoes", 2),
        Keyword("topico", 1), Keyword("topicos", 1),
        Keyword("comentario", 2), Keyword("comentarios", 2),
        Keyword("feed", 0), Keyword("comunidade", 2),
        Keyword("recomenda", 2), Keyword("recomendar", 2),
        Keyword("recomendacao", 2), Keyword("indica", 1), Keyword("indicar", 1),
        Keyword("sugere", 1), Keyword("sugerir", 1),
        Keyword("biblioteca", 2), Keyword("anilist", 2),
        Keyword("busca", 1), Keyword("buscar", 1),
        Keyword("procura", 2), Keyword("procurar", 2),
        Keyword("pesquisa", 2), Keyword("pesquisar", 2),
        Keyword("episodio", 2), Keyword("episodios", 2),
        Keyword("sinopse", 1), Keyword("favorito", 2), Keyword("favoritos", 2),
        Keyword("genero", 1), Keyword("temporada", 2),
        Keyword("colecionador", 2), Keyword("historico", 2),
        Keyword("memoria", 1), Keyword("ajuda", 1),
        Keyword("romance", 1), Keyword("comedia", 1), Keyword("acao", 0),
        Keyword("avaliacoes", 2), Keyword("pontuacao", 1), Keyword("estrela", 1),
        Keyword("conquista", 2), Keyword("conquistas", 2), Keyword("resumo", 1),
        Keyword("historia", 1), Keyword("progresso", 1), Keyword("assistindo", 2),
        Keyword("trofeu", 1), Keyword("missao", 1), Keyword("mostra", 1),
        Keyword("separa", 1), Keyword("romances", 1),
        Keyword("fantasia", 1), Keyword("terror", 1), Keyword("aventura", 1),
        Keyword("misterio", 1), Keyword("suspense", 1), Keyword("drama", 0),
        // p05: fronteira de escrita tolera typo como o resto do cerebro
        // (teto 1, lista fechada; "comenta" exato continua na blocklist).
        Keyword("posta", 1), Keyword("postar", 1), Keyword("comenta", 1),
        Keyword("publica", 1), Keyword("publicar", 1), Keyword("curte", 1),
        Keyword("gratis", 1),
        // R6: ordinal/genero com typo (segndo/romntica) corrige
        // igual ao resto da intencao; forma exata nunca reescreve.
        Keyword("primeiro", 1), Keyword("primeira", 1),
        Keyword("segundo", 1), Keyword("segunda", 1),
        Keyword("terceiro", 1), Keyword("terceira", 1),
        Keyword("quarto", 1), Keyword("quarta", 1),
        Keyword("quinto", 1), Keyword("quinta", 1),
        Keyword("sexto", 1), Keyword("sexta", 1),
        Keyword("ultimo", 1), Keyword("ultima", 1),
        Keyword("romantica", 1), Keyword("romantico", 1),
        Keyword("culinaria", 1), Keyword("esporte", 1),
        Keyword("ficcao", 1), Keyword("suspense", 1),
        Keyword("sobrenatural", 2), Keyword("psicologico", 2),
        // frente1 protagonista: typo da familia factual
        // (protagonsita/personagen/prinsipal) corrige igual
        // ao resto da intencao; forma exata nunca reescreve.
        Keyword("protagonista", 2), Keyword("protagonistas", 2),
        Keyword("personagem", 2), Keyword("personagens", 2),
        Keyword("principal", 1), Keyword("principais", 1),
    )
    }

    /** Typos conhecidos que os portões numéricos não pegam (transposição curta etc.). */
    private val KNOWN_INTENT_TYPOS by lazy { mapOf(
        "ntoa" to "nota", "forun" to "forum", "reviu" to "review",
        "revil" to "review", "anilis" to "anilist", "anilits" to "anilist",
        "recomeda" to "recomenda", "rcomenda" to "recomenda",
        "bibloteca" to "biblioteca", "discusao" to "discussao",
        "feedi" to "feed", "sinopce" to "sinopse",
        "indique" to "indica", "sugira" to "sugere", "busque" to "busca",
        "riviu" to "review", "revius" to "reviews",
        // p05 adversarial: kind curto e verbo de escrita com letra a mais
        // nao furam a fronteira ("feedz de frieren", "postta uma reviu").
        "feedz" to "feed", "feeds" to "feed", "postta" to "posta",
        "comentta" to "comenta", "publicca" to "publica",
        "curtti" to "curte", "gratiz" to "gratis", "gratuito" to "gratis",
    )
    }

    /** Truncamentos legítimos que a regra genérica segura não pega. */
    private val KNOWN_TRUNCATIONS by lazy { mapOf(
        "anili" to "anilist", "tempor" to "temporada", "episo" to "episodio",
        "biblio" to "biblioteca", "comu" to "comunidade",
    )
    }

    private val INTENT_FORMS: Set<String> by lazy { INTENT_KEYWORDS.map { it.form }.toSet() }

    /**
     * Casa um token com uma palavra-chave de intenção, ou null.
     * Portões: token >= 4 letras, sem dígito, fora da blocklist, não é já
     * uma forma exata; distância <= teto da palavra; similaridade >= 0,62
     * (0,55 se distância 1 em palavra curta — "ntoa" já está no mapa, mas
     * "forun"/"notta" passam folgados); primeira letra igual, salvo typo
     * de 1 edição em palavra longa ("enilist"); margem >= 0,07 sobre a
     * segunda palavra-chave. Truncamento ("bibliotec", "anilis") e
     * squeeze-igual ("notta") também casam.
     */

    private fun matchIntentToken(token: String): Pair<String, Double>? {
        if (token.length < 4 || token.any { it.isDigit() }) return null
        if (token in NEVER_REWRITE || token in INTENT_FORMS) return null
        KNOWN_INTENT_TYPOS[token]?.let { return it to 0.95 }
        KNOWN_TRUNCATIONS[token]?.let { return it to 0.92 }
        var best: Pair<String, Double>? = null
        val candidateScores = mutableListOf<Pair<String, Double>>()
        for (kw in INTENT_KEYWORDS) {
            val form = kw.form
            if (abs(token.length - form.length) > max(kw.maxEdits, 3)) continue
            // Truncamento seguro: "por favor" nunca vira "favorito",
            // "comenta" nunca vira "comentario" (blocklist + teto menor).
            val truncated = token.length >= 6 && form.startsWith(token) &&
                form.length - token.length <= 2
            val squeezed = squeeze(token) == squeeze(form)
            val distance = damerauLevenshtein(token, form, max(kw.maxEdits, 1))
            val withinEdits = distance <= kw.maxEdits ||
                (squeezed && kw.maxEdits >= 1) || truncated
            if (!withinEdits) continue
            if (token[0] != form[0] && !(distance == 1 && form.length >= 6)) continue
            var score = similarity(token, form)
            if (truncated) {
                score = max(score, 0.70 + 0.30 * token.length.toDouble() / form.length)
            }
            val floor = if (distance <= 1 && form.length <= 5) 0.55 else 0.62
            if (score < floor) continue
            candidateScores += form to score
            if (best == null || score > best.second) best = form to score
        }
        val winner = best ?: return null
        // Margem só contra família diferente: singular/plural da mesma
        // palavra (review/reviews, favorito/favoritos) não são rivais.
        fun family(form: String): String = when (form) {
            "discussoes" -> "discussao"
            else -> form.removeSuffix("s")
        }
        val secondScore = candidateScores
            .filter { family(it.first) != family(winner.first) }
            .maxOfOrNull { it.second } ?: 0.0
        if (winner.second < 0.90 && winner.second - secondScore < 0.07) return null
        return winner
    }

    /** O token anterior sugere que este é palavra de intenção, não título. */
    private val INTENT_PREV by lazy { setOf(
        "qual", "que", "me", "mostra", "mostrar", "ve", "ver", "e", "no",
        "na", "o", "a", "um", "uma", "quero", "tem", "manda",
        "procura", "busca", "pesquisa", "sobre", "nas", "nos", "da", "do", "de", "dos", "das",
        "as", "os", "uns", "umas", "esse", "essa", "desse", "dessa", "dele",
        "dela", "ai", "la",
    )
    }

    /** O token seguinte sugere intenção: "reviu de X", "recomeda um romance". */
    private val INTENT_NEXT by lazy { setOf(
        "de", "do", "da", "dos", "das", "no", "na", "um", "uma", "anime",
        "animes", "pra", "para", "dele", "dela", "desse", "dessa", "ai", "la",
    )
    }

    /** Pares de titulo conhecido: typo que fecha
     * um deles e titulo, nao intencao (print
     * 2026-12-23: "death notta presta" e Death
     * Note, nao "death nota"; ja "frieren notta"
     * nao fecha par nenhum e segue nota). */
    private val KNOWN_TITLE_PHRASES by lazy { setOf(
        "death note", "dragon ball", "one piece", "re zero",
        "jujutsu kaisen", "demon slayer",
        "attack on titan", "my hero academia",
        "spy x family", "chainsaw man",
        "black clover", "solo leveling",
        "hunter x hunter", "sword art online",
        "fullmetal alchemist", "vinland saga",
        "fairy tail", "cowboy bebop",
        "steins gate", "code geass",
        "sailor moon", "slam dunk",
        "mob psycho", "violet evergarden", "lord of mysteries",
        "naruto shippuden", "one punch man",
        // Exportacoes 2026-12-25 (frente A): titulo nomeado
        // de protagonista/personagem fecha como titulo.
        "blue lock", "tokyo revengers", "tokyo ghoul",
        "mushoku tensei",
    )
    }

    /**
     * Reescreve SÓ os tokens de intenção com typo, na frase já normalizada
     * (minúsculas, sem acento — saída de `normalizeInformal`). O resto da
     * frase fica byte a byte igual, então todos os `containsAny` atuais
     * passam a disparar sem tocar em nenhum despachante.
     *
     * Portão de posição (anti-sequestro de título): token só é corrigido
     * se estiver entre os 6 primeiros OU cercado de contexto de intenção.
     * "death note" não muda (blocklist + posição); "qual a notta de
     * dragon ball" vira "qual a nota de dragon ball".
     *
     * [protectedTokens]: tokens normalizados que vieram com maiúscula no
     * meio da frase original (provável título) — nunca reescrever.
     */
    fun correctIntentTokens(
        q: String,
        protectedTokens: Set<String> = emptySet(),
        // frente2 titulo: indices do span citado (TitleGate) — posicao,
        // nao palavra: "loid" dentro do span nao vira keyword, o mesmo
        // token fora do span continua corrigivel.
        protectedIndexes: Set<Int> = emptySet(),
    ): Correction {
        val tokens = q.split(" ").filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return Correction(q, q, false, 1.0)
        var changed = false
        var minConfidence = 1.0
        val out = tokens.mapIndexed { index, token ->
            if (index in protectedIndexes) return@mapIndexed token
            if (token in protectedTokens) return@mapIndexed token
            val inIntentPosition = index <= 5 ||
                tokens.getOrNull(index - 1) in INTENT_PREV ||
                tokens.getOrNull(index + 1) in INTENT_NEXT
            if (!inIntentPosition) return@mapIndexed token
            // Contextual curto: "qual a mota de naruto" é nota; "mota"
            // fora desse cercado continua palavra real (blocklist).
            val contextual = mapOf("mota" to "nota", "fed" to "feed")[token]?.takeIf {
                tokens.getOrNull(index - 1) in setOf("a", "o", "no", "na", "qual") &&
                    tokens.getOrNull(index + 1) in setOf("de", "do", "da", "dele", "dela")
            }
            if (contextual != null) {
                changed = true
                return@mapIndexed contextual
            }
            // Titulo novo com typo vence a intencao:
            // token anterior + este corrigido fecham
            // titulo conhecido ("death notta" ->
            // "death note"), entao corrige pro titulo
            // e nunca vira "nota" que apaga o titulo
            // e deixa o contexto sequestrar a frase.
            val prevToken = tokens.getOrNull(index - 1)
            val prev2Token = tokens.getOrNull(index - 2)
            if (prevToken != null && prev2Token != null) {
                val triple = correctKnownTitle(
                    "$prev2Token $prevToken $token",
                    floor = 0.55,
                ).corrected
                if (triple in KNOWN_TITLE_PHRASES &&
                    triple != "$prev2Token $prevToken $token"
                ) {
                    changed = true
                    return@mapIndexed triple
                        .substringAfterLast(" ")
                }
            }
            if (prevToken != null) {
                val pair = correctKnownTitle(
                    "$prevToken $token", floor = 0.55,
                ).corrected
                if (pair in KNOWN_TITLE_PHRASES &&
                    pair != "$prevToken $token"
                ) {
                    changed = true
                    return@mapIndexed pair
                        .substringAfterLast(" ")
                }
            }
            val match = matchIntentToken(token) ?: return@mapIndexed token
            changed = true
            minConfidence = min(minConfidence, match.second)
            match.first
        }
        val corrected = out.joinToString(" ")
        return Correction(q, corrected, changed, if (changed) minConfidence else 1.0)
    }

    /** Vocabulario pt/intencao ja existente, p/ o TitleGate reconhecer
     * posicao de nome sem duplicar lista (frente2 titulo). */
    fun knownVocabForTitleGate(): Set<String> =
        INTENT_FORMS + NEVER_REWRITE + KNOWN_INTENT_TYPOS.keys +
            KNOWN_TRUNCATIONS.keys + INTENT_PREV + INTENT_NEXT + NOT_BARE_TITLE

    /** Typo de intenção do token, para desproteger maiúscula errada. */
    fun intentTypoOf(token: String): String? = matchIntentToken(token)?.first

    /**
     * Sem reescrever: a frase contém a intenção [form] exata ou com typo?
     * Para despachantes que preferem perguntar em vez de confiar na
     * reescrita (ex.: `hasFuzzyIntent(q, "anilist")`).
     */
    fun hasFuzzyIntent(q: String, form: String): Boolean {
        val tokens = q.split(" ").filter { it.isNotEmpty() }
        if (form in tokens) return true
        return tokens.any { matchIntentToken(it)?.first == form }
    }

    // ------------------------------------------------------------------
    // Títulos conhecidos: vocabulário + apelidos
    // ------------------------------------------------------------------

    /**
     * Apelido/frase inteira -> termo de busca canônico. Inclui romaji que
     * o AniList responde com título em inglês (senão o score de conferência
     * despenca e um re-rank ingênuo rejeitaria o anime certo).
     */
    private val TITLE_ALIASES by lazy { mapOf(
        "dbz" to "dragon ball z",
        "dbs" to "dragon ball super",
        "dbgt" to "dragon ball gt",
        "aot" to "attack on titan",
        "shingeki no kyojin" to "attack on titan",
        "kimetsu no yaiba" to "demon slayer",
        "boku no hero" to "my hero academia",
        "boku no hero academia" to "my hero academia",
        "mha" to "my hero academia",
        "jjk" to "jujutsu kaisen",
        "fma" to "fullmetal alchemist",
        "hxh" to "hunter x hunter",
        "sao" to "sword art online",
        "rezero" to "re zero",
        "opm" to "one punch man",
        "sousou no frieren" to "frieren",
        // Frente C: titulo conhecido fecha a busca
        // (KonoSuba/Tensura nao fechavam).
        "konosuba" to "kono subarashii sekai ni shukufuku wo",
        "tensura" to "tensei shitara slime datta ken",
        "tensei shitara slime datta ken" to
            "tensei shitara slime datta ken",
        "dungeon meshi" to "delicious in dungeon",
        "spy x family" to "spy x family",
        "one piece" to "one piece",
        "dragon ball" to "dragon ball",
        // Título que parece frase com verbo (QA 2026-12-22): busca ele,
        // não trata como pedido genérico.
        "quero comer seu pancreas" to "i want to eat your pancreas",
        "86" to "86 eighty six",
        "lord of mysteries" to "lord of mysteries",
        // Exportacoes 2026-12-25 (frente A): typo de titulo
        // nomeado corrige pro canonico, nunca busca o typo
        // nem deixa o contexto sequestrar a frase.
        "naruto shipuden" to "naruto shippuden",
        "solo leving" to "solo leveling",
        "loid of mysteries" to "lord of mysteries",
        "k on" to "k-on",
    )
    }

    /**
     * Vocabulário de franquias/personagens populares para correção token a
     * token. Não é catálogo: é só o que permite "pragon"->"dragon" e
     * "berus"->"beerus" antes de buscar. Título fora daqui continua
     * buscável pelo termo original e pelo fuzzy da biblioteca/AniList.
     */
    private val TITLE_VOCAB by lazy { setOf(
        "dragon", "ball", "super", "beerus", "goku", "vegeta", "gohan",
        "piccolo", "frieza", "broly", "naruto", "boruto", "shippuden",
        "sasuke", "sakura", "kakashi", "piece", "luffy", "zoro", "sanji",
        "jujutsu", "kaisen", "gojo", "yuji", "itadori", "sukuna",
        "demon", "slayer", "kimetsu", "yaiba", "tanjiro", "nezuko",
        "attack", "titan", "shingeki", "kyojin", "eren", "mikasa", "levi",
        "hero", "academia", "midoriya", "deku", "bakugo", "chainsaw",
        "denji", "makima", "spy", "family", "anya", "loid", "frieren",
        "sousou", "solo", "leveling", "sung", "jinwoo", "death", "note",
        "bleach", "ichigo", "hunter", "gon", "killua", "fullmetal",
        "alchemist", "brotherhood", "evangelion", "cowboy", "bebop",
        "vinland", "saga", "berserk", "vagabond", "monster", "pluto",
        "cyberpunk", "edgerunners", "dungeon", "meshi", "delicious",
        "punch", "saitama", "mob", "psycho", "black", "clover", "asta",
        "fairy", "tail", "natsu", "sword", "online", "kirito", "zero",
        "re", "subaru", "emilia", "rem", "konosuba", "kazuma", "aqua",
        "overlord", "ainz", "slime", "rimuru", "shield", "naofumi",
        "mushoku", "tensei", "rudeus", "oregairu", "toradora", "clannad",
        "violet", "evergarden", "your", "name", "kimi", "weathering",
        "ghibli", "totoro", "spirited", "away", "akira", "ghost", "shell",
        "steins", "gate", "code", "geass", "lelouch", "gundam", "macross",
        "pokemon", "pikachu", "digimon", "yugioh", "beyblade", "inuyasha",
        "ranma", "sailor", "moon", "cardcaptor", "sakura", "doraemon",
        "shinchan", "gintama", "gintoki", "haikyuu", "kuroko", "basket",
        "slam", "dunk", "initial", "hajime", "ippo", "jojo", "bizarre",
        "adventure", "jotaro", "dio", "fist", "north", "star", "kenshiro",
        "saint", "seiya", "knights", "zodiac", "cavaleiros", "zodiaco",
        // Print 2026-12-24: titulo da biblioteca com typo/colado
        // ("TheSeven ... Matrommier Kirgdom") resolve token a token.
        "seven", "marronnier", "kingdom",
        "lord", "mysteries", "oshi",
        "blue", "lock", "tokyo", "revengers", "ghoul",
        "isagi", "takemichi", "kaneki",
    )
    }

    /** Personagem solto -> franquia, só como variante de busca (não substitui). */
    private val CHARACTER_FRANCHISE by lazy { mapOf(
        "beerus" to "dragon ball super beerus",
        "goku" to "dragon ball",
        "vegeta" to "dragon ball",
        "luffy" to "one piece",
        "gojo" to "jujutsu kaisen",
        "tanjiro" to "demon slayer",
        "eren" to "attack on titan",
        "anya" to "spy x family",
        "denji" to "chainsaw man",
        "saitama" to "one punch man",
        "ichigo" to "bleach",
        "pikachu" to "pokemon",
        // Frente C: personagem -> franquia.
        "ainz" to "overlord",
        "sung" to "solo leveling",
        "rimuru" to "tensei shitara slime datta ken",
        "kazuma" to "kono subarashii sekai ni shukufuku wo",
        // Exportacoes frente A: os que faltavam (ainz/sung/
        // rimuru ja estavam no head, sem duplicar chave).
        "isagi" to "blue lock",
        "takemichi" to "tokyo revengers",
        "kaneki" to "tokyo ghoul",
        "rudeus" to "mushoku tensei",
        "jinwoo" to "solo leveling",
    )
    }

    /**
     * p05: alias de título-frase contido na frase, por fronteira de token
     * ("quero comer seu pancreas nota" -> i want to eat your pancreas;
     * "shingeki no kyojin nota" -> attack on titan). Só alias que TRANSFORMA
     * (canônico != chave): "dragon ball super nota" não é truncado pelo
     * alias identidade "dragon ball". Maior alias vence.
     */
    fun aliasInPhrase(q: String): String? {
        val padded = " $q "
        return TITLE_ALIASES.entries
            .filter { it.key.contains(" ") && it.key != it.value }
            .sortedByDescending { it.key.length }
            .firstOrNull { " ${it.key} " in padded }?.value
    }

    /** Titulo conhecido comecando neste token: o
     * primeiro token dele nao e numero de episodio
     * nem funcao ("quantos episodios ele tem one
     * piece" — o "one" perto de "episodios" era
     * mascarado como numero e sobrava "piece"). */
    fun startsKnownTitlePhrase(
        tokens: List<String>,
        index: Int,
    ): Boolean {
        if (index !in tokens.indices) return false
        val rest = tokens.drop(index)
        return (KNOWN_TITLE_PHRASES +
            TITLE_ALIASES.keys).any { phrase ->
            val parts = phrase.split(" ")
            parts.size > 1 && rest.size >= parts.size &&
                rest.take(parts.size) == parts
        }
    }

    // p18: hasTitleVocab — token conhecido de titulo/alias e sinal
    // de dominio pra fronteira ("onde assisto frieren" nunca e
    // assunto fora do mapa, treinopro-r4b N6).
    fun hasTitleVocab(q: String): Boolean =
        q.split(" ").any { it in TITLE_VOCAB || it in TITLE_ALIASES }

    /** Dicionário do segmentador de colados: título + intenção + função. */
    private val GLUE_WORDS by lazy { TITLE_VOCAB + INTENT_FORMS + setOf(
        "qual", "quais", "a", "o", "as", "os", "um", "uma", "de", "do", "da",
        "dos", "das", "em", "no", "na", "nos", "nas", "para", "me", "quero",
        "queria", "tem", "manga", "mangas", "anime", "animes", "capitulo",
        "capitulos", "presta", "bom", "boa", "vale", "pena", "assistir",
        "ver", "galera", "pessoal", "povo", "falando", "comentando", "top",
        "flop", "brabo", "on", "of", "the", "my", "art", "x", "legalmente",
        "onde", "assisto", "leio", "ler", "gratis", "link",
    )
    }

    /**
     * p05: palavra colada fora da lista fixa, por programação dinâmica com
     * cobertura TOTAL do token ("sololeveling" -> solo leveling,
     * "qualanotadefrieren" -> qual a nota de frieren,
     * "reviewsdefrieren" -> reviews de frieren, "frierennota" ->
     * frieren nota). Só aceita se há palavra de intenção/função na
     * decomposição ou se ela é 100% vocabulário de título; token já
     * conhecido (vocabulário/alias/colado fixo/intenção) fica intacto.
     */
    fun unglueIntentPhrase(q: String): String? {
        val token = q.trim()
        if (" " in token || token.length < 7 || token in TITLE_VOCAB ||
            token in TITLE_ALIASES || token in GLUED_TITLES ||
            token in INTENT_FORMS || token in NOT_BARE_TITLE
        ) return null
        val best = arrayOfNulls<List<String>>(token.length + 1)
        best[0] = emptyList()
        for (i in 0 until token.length) {
            val cur = best[i] ?: continue
            for (j in i + 1..token.length) {
                val part = token.substring(i, j)
                if (part !in GLUE_WORDS) continue
                if (part.length == 1 && part !in setOf("a", "e", "o", "x")) continue
                val cand = cur + part
                val old = best[j]
                if (old == null || cand.size < old.size ||
                    (cand.size == old.size &&
                        cand.minOf { it.length } > old.minOf { it.length })
                ) best[j] = cand
            }
        }
        val parts = best[token.length] ?: return null
        if (parts.size !in 2..6) return null
        // p16: vale pena autoriza colado — "frierenvaleapena" segmenta
        // frieren+vale+a+pena; vale/pena/bom/onde ja estavam no
        // dicionario, faltava autorizar (treinopro-r3d#13).
        val hasIntent = parts.any {
            it in INTENT_FORMS ||
                it in setOf(
                    "qual", "quais", "quero", "manga", "anime", "presta",
                    "top", "flop", "vale", "pena", "bom", "boa", "onde",
                    "legalmente", "gratis", "link", "assistir", "galera",
                    "pessoal", "falando", "comentando", "brabo",
                )
        }
        val allTitle = parts.all {
            it in TITLE_VOCAB || it in setOf("on", "x", "of", "the", "my", "art", "a", "e", "o")
        }
        if (!hasIntent && !allTitle) return null
        return parts.joinToString(" ")
    }

    /**
     * Corrige um TERMO DE TÍTULO já extraído (ou título solto) token a
     * token contra o vocabulário. Diferente da intenção, aqui a primeira
     * letra PODE estar errada ("pragon" -> "dragon", distância 1,
     * similaridade 0,69) — por isso isto só roda sobre termo que já se
     * sabe ser título, nunca sobre a frase inteira.
     * Portões: token >= 4, fora da blocklist, distância <= teto pelo
     * comprimento, similaridade >= 0,60, margem >= 0,06 sobre o 2º.
     * "naruto" nunca vira "boruto" (exato no vocabulário; e a
     * similaridade cruzada é 0,54, abaixo do piso).
     */
    fun correctKnownTitle(title: String, floor: Double = 0.60): Correction {
        val normalized = AiLibraryGateway.normalize(title)
        TITLE_ALIASES[normalized]?.let { alias ->
            return Correction(title, alias, alias != normalized, 0.97)
        }
        var tokens = normalized.split(" ").filter { it.isNotEmpty() }
        // p05: token de meio na borda nao entra no score ("berserk manga",
        // "manga berserk", "frieren anime" buscam o anime).
        if (tokens.size > 1 && tokens.first() in setOf("manga", "mangas")) {
            tokens = tokens.drop(1)
        }
        if (tokens.size > 1 && tokens.last() in setOf("manga", "mangas", "anime")) {
            tokens = tokens.dropLast(1)
        }
        // Print 2026-12-24: artigo colado no token seguinte
        // ("theseven" -> "the seven") quando o resto e vocabulario
        // de titulo conhecido; nunca fatia palavra comum.
        tokens = tokens.flatMap { token ->
            val prefix = listOf("the", "of", "a").firstOrNull {
                token.length > it.length + 3 && token.startsWith(it) &&
                    token.removePrefix(it) in TITLE_VOCAB
            }
            if (prefix == null) listOf(token)
            else listOf(prefix, token.removePrefix(prefix))
        }
        if (tokens.isEmpty()) return Correction(title, title, false, 1.0)
        // p05: titulo colado de um token so ("sololeveling") segmenta se a
        // decomposicao for 100% vocabulário de título.
        if (tokens.size == 1) {
            unglueIntentPhrase(tokens[0])?.let { seg ->
                if (seg.split(" ").all {
                        it in TITLE_VOCAB ||
                            it in setOf("on", "x", "of", "the", "my", "art")
                    }
                ) return Correction(title, seg, true, 0.90)
            }
        }
        var changed = false
        var minConfidence = 1.0
        // Exportacoes 2026-12-25 (frente A): typo exato de
        // titulo que a margem fuzzy segurava ("leving"
        // empatava com "levi" e nao corrigia).
        val knownTitleTypos = mapOf(
            "shipuden" to "shippuden",
            "leving" to "leveling",
        )
        val out = tokens.map { token ->
            knownTitleTypos[token]?.let { fixed ->
                changed = true
                return@map fixed
            }
            if (token.length < 4 || token in NEVER_REWRITE || token in TITLE_VOCAB ||
                token.any { it.isDigit() }
            ) {
                return@map token
            }
            val maxEdits = maxEditsForLength(token.length)
            var best: Pair<String, Double>? = null
            var secondScore = 0.0
            for (word in TITLE_VOCAB) {
                if (abs(word.length - token.length) > maxEdits + 1) continue
                val distance = damerauLevenshtein(token, word, maxEdits)
                val squeezed = squeeze(token) == squeeze(word)
                // p12: letra dobrada + troca ("notta" -> "note": distancia
                // crua 2 > teto 1, mas squeeze(notta)=nota x note = 1).
                // So o portao de distancia afrouxa; o piso de similaridade
                // continua mandando (0,586 so passa no resgate 0,55).
                val squeezeDistance = if (distance > maxEdits && !squeezed) {
                    damerauLevenshtein(squeeze(token), squeeze(word), maxEdits)
                } else distance
                if (distance > maxEdits && !squeezed &&
                    squeezeDistance > maxEdits
                ) continue
                val score = similarity(token, word)
                // Print 2026-12-24: token longo com
                // typo pesado ("matrommier") e mesma
                // inicial/final aceita piso menor;
                // margem sobre o 2o continua mandando.
                val piso = if (token.length >= 9 &&
                    word.first() == token.first() &&
                    word.last() == token.last()
                ) minOf(floor, 0.52) else floor
                if (score < piso) continue
                if (best == null || score > best.second) {
                    secondScore = best?.second ?: 0.0
                    best = word to score
                } else if (score > secondScore) {
                    secondScore = score
                }
            }
            val winner = best ?: return@map token
            if (winner.second < 0.90 && winner.second - secondScore < 0.06) {
                return@map token
            }
            changed = true
            minConfidence = min(minConfidence, winner.second)
            winner.first
        }
        val corrected = out.joinToString(" ")
        return Correction(title, corrected, changed, if (changed) minConfidence else 1.0)
    }

    // ------------------------------------------------------------------
    // Título solto: "dragon ball berus" sem verbo nenhum
    // ------------------------------------------------------------------

    /** Verbos/perguntas/conversa que denunciam que NÃO é título solto. */
    private val NOT_BARE_TITLE by lazy { setOf(
        "quero", "queria", "assistir", "recomenda", "recomendar", "indica",
        "sugere", "busca", "buscar", "procura", "procurar", "pesquisa",
        "pesquisar", "mostra", "mostrar", "manda", "qual", "quais", "como",
        "onde", "quando", "porque", "quanto", "quantos", "quantas", "tem",
        "tenho", "fala", "falar", "diz", "conta", "explica", "ajuda",
        "obrigado", "obrigada", "valeu", "tchau", "mais", "continua",
        "outro", "outra", "outros", "outras", "sim", "nao", "pode",
        "guardar", "salva", "salvar", "lembra", "esquece", "cancela",
        "primeiro", "primeira", "segundo", "segunda", "terceiro",
        "terceira", "esse", "essa", "isso", "ele", "ela", "dele", "dela",
        "voce", "eu", "me", "minha", "meu", "seu", "sua", "nome", "chama",
        "chamo", "biblioteca", "anilist", "link", "graca", "gratis", "pirata",
        "favoritado", "marcado", "sumiu", "inteligencia", "artificial",
        "robozinho", "chatbot",
        "nota", "notas", "review", "reviews", "forum", "feed", "comunidade",
        "discussao", "discussoes", "resenha", "resenhas", "topico", "topicos",
        "comentario", "comentarios", "avaliacao", "avaliacoes", "score",
        "popularidade", "atividade", "atividades", "indicacao", "sugestao",
        "recomendacao", "consegue", "galera", "pessoal", "separa", "separar",
        "odiei", "detestei", "assisti", "assistiu", "favorita",
        "episodio", "episodios", "sinopse", "favorito", "favoritos",
        "genero", "temporada", "historico", "colecionador", "memoria",
        "hoje", "agora", "gostei", "gosto", "bom", "boa", "muito",
        "romance", "comedia", "acao", "drama", "fantasia", "terror",
        "aventura", "misterio", "suspense", "curto", "curta", "longo",
        "parecido", "parecida", "semelhante", "igual", "tipo", "que",
        "quem", "cade", "estava", "assistindo", "fazendo", "sabe",
        "tenta", "tentar", "denovo", "novamente", "repete", "repetir", "retry",
        "more", "other", "others", "show", "please", "penultimo", "penultima", "quarto", "quarta", "discussions", "what",
        "people", "about", "say", "tell",
        "more", "other", "others", "show", "please", "penultimo", "penultima", "quarto", "quarta", "discussions", "what",
        "people", "about", "say", "tell",
        "tanto", "surpreende", "surpreenda", "curtinho", "curtinha", "menor",
        "popular", "curtinho", "curtinha", "engracado", "engracada",
        "parecidos", "parecidas", "bora",
        "conhece", "vale", "pena", "sera", "acho", "acha", "acham",
        "minhas", "conquista", "conquistas", "resumo", "historia",
        "historias", "sobre", "opa", "eai", "eae", "salve", "beleza",
        "slice", "isekai", "shounen", "shonen", "shoujo", "seinen",
        "mecha", "escolar", "esporte", "musica", "psicologico",
        "sobrenatural", "ficcao", "triste",
        "novo", "vez", "dois", "duas", "tres", "quatro", "cinco", "seis",
        "sete", "oito", "divertido", "divertida", "fora", "dentro",
        "meus", "minhas", "troca", "muda", "esses", "essas", "nenhum",
        "nenhuma", "quarto", "quarta", "quinto", "quinta", "sexto",
        "sexta", "setimo", "setima", "oitavo", "oitava", "ultimo",
        "ultima", "spoiler", "spoilers", "novidade", "externo",
        // p05 adversarial: meio, acao sobre titulo, opiniao em giria,
        // kind com typo e conversa fora do mapa nunca viram titulo solto.
        "manga", "mangas", "capitulo", "capitulos", "top", "flop", "brabo",
        "braba", "abre", "abrir", "exclui", "excluir", "apaga", "apagar",
        "remove", "remover", "toca", "tocar", "reproduz", "reproduzir",
        "marca", "marcar", "baixa", "baixar", "feedz", "feeds", "piada",
        "piadas", "canta", "cantar", "desenha", "desenhar", "legalmente",
        "gratiz", "arruma", "arrumar", "drive", "mega", "telegram",
        "leio", "ler", "postta", "comentta", "publicca",
    )
    }

    /**
     * A frase é só um nome de anime (1 a 8 tokens, nenhum verbo/pergunta/
     * intenção — nem com typo — e pelo menos um token "de título")?
     * É o caminho que faltava: título solto vira busca, não genérico.
     * Frase com intenção com typo ("reviu dragon ball") NÃO é título
     * solto: o token de intenção é detectado antes e a frase segue para
     * o despachante certo já corrigida.
     */
    fun looksLikeBareTitle(q: String): Boolean {
        var tokens = q.split(" ").filter { it.isNotEmpty() }
        // "anime dragon ball" / "o anime dragon ball": filler na frente.
        if (tokens.firstOrNull() == "o" || tokens.firstOrNull() == "a") {
            tokens = tokens.drop(1)
        }
        if (tokens.firstOrNull() == "anime") tokens = tokens.drop(1)
        // p05: "berserk manga" / "manga berserk" / "frieren anime" sao
        // titulo solto do anime (o cerebro nomeia o meio na resposta);
        // "recomenda um manga de romance" nao, porque o meio nao esta na
        // borda e "recomenda" continua bloqueando abaixo.
        if (tokens.size > 1 && tokens.first() in setOf("manga", "mangas")) {
            tokens = tokens.drop(1)
        }
        if (tokens.size > 1 && tokens.last() in setOf("manga", "mangas", "anime")) {
            tokens = tokens.dropLast(1)
        }
        // Título só número ("86") é título solto.
        if (tokens.size == 1 && tokens[0].all { it.isDigit() } &&
            tokens[0].length in 2..4
        ) return true
        if (tokens.isEmpty() || tokens.size > 20) return false
        // Comando de repetição nunca é título: "tenta de novo" reexecuta
        // o pedido pendente (print 2026-12-22 15:38).
        if (tokens.firstOrNull() in setOf("tenta", "tentar", "repete", "repetir", "retry")) return false
        if (tokens.joinToString(" ") in setOf(
                "de novo", "denovo", "novamente", "outra vez", "mais uma vez",
                "tenta de novo", "tenta denovo", "tenta novamente",
                "tenta outra vez", "try again",
            )
        ) return false
        // Título conhecido que parece frase ("quero comer seu
        // pancreas") é título, mesmo com verbo dentro.
        if (tokens.joinToString(" ") in TITLE_ALIASES) return true
        if (tokens.any { it in NOT_BARE_TITLE }) return false
        if (tokens.any { matchIntentToken(it) != null }) return false
        // Pelo menos um token com cara de título (não só "de/no/x");
        // título curto/numérico ("86", "k on") também é título.
        return tokens.any { it.length >= 3 } ||
            tokens.joinToString("").length >= 2 &&
            tokens.all { it.length <= 2 }
    }

    /**
     * Termo de busca do título solto, já corrigido, ou null se não for
     * título solto. "pragon ball super beerus" -> "dragon ball super beerus";
     * "dragon ball berus" -> "dragon ball beerus".
     */
    fun bareTitleTerm(q: String): String? {
        if (!looksLikeBareTitle(q)) {
            // Resgate: "death notta" é título com letra errada, não nota.
            // Só fecha se o resto é 100% vocabulário de título conhecido;
            // "reviu dragon ball" não fecha e segue intenção.
            val tokens = q.split(" ").filter { it.isNotEmpty() }
            if (tokens.size in 2..8 &&
                tokens.dropLast(1).all { it in TITLE_VOCAB } &&
                matchIntentToken(tokens.last()) != null
            ) {
                val rescued = correctKnownTitle(q, floor = 0.55).corrected
                if (rescued.split(" ").all { it in TITLE_VOCAB }) return rescued
            }
            return null
        }
        var tokens = q.split(" ").filter { it.isNotEmpty() }
        if (tokens.firstOrNull() == "o" || tokens.firstOrNull() == "a") {
            tokens = tokens.drop(1)
        }
        if (tokens.firstOrNull() == "anime") tokens = tokens.drop(1)
        if (tokens.size > 1 && tokens.first() in setOf("manga", "mangas")) {
            tokens = tokens.drop(1)
        }
        if (tokens.size > 1 && tokens.last() in setOf("manga", "mangas", "anime")) {
            tokens = tokens.dropLast(1)
        }
        if (tokens.isEmpty()) return null
        return correctKnownTitle(tokens.joinToString(" ")).corrected
    }

    // ------------------------------------------------------------------
    // Escada de retry de busca (biblioteca e AniList)
    // ------------------------------------------------------------------

    /**
     * Termos para tentar em ordem, do mais fiel ao mais largo, sem repetir.
     * Quem chama só desce a escada quando o degrau anterior volta VAZIO —
     * nunca troca um resultado bom por um mais largo.
     * Ex.: "dragon ball berus" ->
     *   [dragon ball beerus, dragon ball berus, dragon ball]
     * "beerus" -> [beerus, dragon ball super beerus]
     * O último degrau (sem o token final) é o que acha a franquia quando
     * o arco/personagem pedido ainda não existe no catálogo — aí o card
     * volta com score de "parecido" e a resposta diz isso, sem fingir
     * que achou exatamente o pedido.
     */
    fun searchTermVariants(term: String): List<String> {
        val normalized = AiLibraryGateway.normalize(term)
        if (normalized.isBlank()) return emptyList()
        val corrected = correctKnownTitle(normalized).corrected
        val out = LinkedHashSet<String>()
        // Palavra colada conhecida: "dragonball" também tenta separado.
        GLUED_TITLES[normalized.replace(" ", "")]?.let { out.add(it) }
        // Palavra colada genérica também tenta separada na busca.
        // pAS: split so entra se separou — incondicional ele
        // punha o termo cru (berus) antes do corrigido
        // (beerus) e quebrava a escada fiel->largo.
        val pASSplit = splitGluedWords(normalized)
        if (pASSplit != normalized) out.add(pASSplit)
        // p05: colado fora da lista fixa tambem tenta separado primeiro.
        unglueIntentPhrase(normalized)?.let { out.add(it) }
        out.add(corrected)
        out.add(normalized)
        CHARACTER_FRANCHISE[corrected]?.let { out.add(it) }
        val tokens = corrected.split(" ").filter { it.isNotEmpty() }
        if (tokens.size >= 3) out.add(tokens.dropLast(1).joinToString(" "))
        if (tokens.size >= 4) out.add(tokens.take(2).joinToString(" "))
        return out.filter { it.isNotBlank() }.take(4)
    }

    /**
     * Melhor título de uma lista para o termo: índice + score, ou null se
     * nem o melhor chega a 0,50. Para reordenar resultado de busca e para
     * decidir a faixa da resposta (afirma / parecido / não afirma).
     */
    private val GLUED_TITLES by lazy { mapOf(
        "dragonball" to "dragon ball", "deathnote" to "death note",
        "onepiece" to "one piece", "narutoshippuden" to "naruto shippuden",
        "attackontitan" to "attack on titan", "demonslayer" to "demon slayer",
        "jujutsukaisen" to "jujutsu kaisen", "spyxfamily" to "spy x family",
        "chainsawman" to "chainsaw man", "blackclover" to "black clover",
    )
    }

    // ------------------------------------------------------------------
    // Palavra colada genérica: "dabiblioteca", "queroum", "meindica",
    // "qualanota", "vcconsegue", "foradabiblioteca", "reviewsdo"...
    // Segmentação de token INTEIRO contra vocabulário fechado (intenção,
    // função, gênero, fonte). Portões anti-sequestro de título: token
    // 6..30 letras, fora da blocklist, cobertura total, 2..5 peças, pelo
    // menos uma peça com >= 4 letras, no máximo 2 peças curtas (<= 2) e
    // segmentação ótima ÚNICA — empate exato não separa. Título fora do
    // vocabulário não fecha cobertura e fica intacto ("toradora",
    // "evangelion", "konosuba", "mushoku", "steinsgate").
    // ------------------------------------------------------------------

    private val GLUED_EXPLICIT by lazy { mapOf(
        "oque" to "o que", "defora" to "de fora", "tantofaz" to "tanto faz",
        "dragonball" to "dragon ball", "deathnote" to "death note",
        "onepiece" to "one piece", "narutoshippuden" to "naruto shippuden",
        "attackontitan" to "attack on titan", "demonslayer" to "demon slayer",
        "jujutsukaisen" to "jujutsu kaisen", "spyxfamily" to "spy x family",
        "chainsawman" to "chainsaw man", "blackclover" to "black clover",
        "sololeveling" to "solo leveling", "myheroacademia" to "my hero academia",
        "hunterxhunter" to "hunter x hunter", "swordartonline" to "sword art online",
        "fullmetalalchemist" to "fullmetal alchemist",
    )
    }

    /** Palavra real que a segmentação fatiaria errado: nunca separar. */
    private val GLUED_KEEP by lazy { setOf(
        "parada", "paradas", "semana", "semanas", "qualquer", "porque",
        "tambem", "depois", "sempre", "exemplo", "problema", "sistema",
        "cinema", "novidade", "favorita", "favoritas", "querida", "queridas",
        "cadeira", "madeira", "primeira", "segunda", "terceira", "notavel",
        "amarela", "amarelo", "misterioso", "misteriosa", "novamente",
        "demais", "danada", "danado", "contudo",
        // R16: negador nunca fatia ("jamais" ->
        // "ja mais" apagava a negacao do filme).
        "jamais",
        // R16: verbo de pedido nunca fatia
        // ("separa" -> "se para" apagava o
        // verbo e o gate de filme).
        "separa", "separe", "separar",
        "separando", "separem",
    )
    }

    private val GLUED_PIECES by lazy { setOf(
        // função / ligação (peças curtas só encostadas em peça longa)
        "o", "a", "e", "de", "do", "da", "dos", "das", "no", "na", "nos",
        "nas", "um", "uma", "uns", "umas", "me", "te", "se", "eu", "vc",
        "vcs", "pq", "tbm", "hj", "agr", "dps", "msm", "blz", "pfv", "obg",
        "kkk", "ai", "la", "ja", "so", "ne", "ta", "pra", "pro", "para",
        "com", "sem", "por", "pelo", "pela", "que", "qual", "quais",
        "quando", "onde", "como", "quem", "porque", "cade", "sobre",
        "dele", "dela", "esse", "essa", "isso", "esses", "essas", "meu",
        "minha", "meus", "minhas", "seu", "sua", "voce", "voces", "hoje",
        "agora", "depois", "tambem", "ainda", "aqui", "muito", "pouco",
        "mais", "outro", "outra", "outros", "outras", "qualquer",
        // intenção / domínio
        "quero", "queria", "querendo", "recomenda", "recomendar",
        "recomendacao", "indica", "indicar", "sugere", "sugerir", "busca",
        "buscar", "procura", "procurar", "pesquisa", "pesquisar", "mostra",
        "mostrar", "manda", "fala", "conta", "consegue", "sabe", "pode", "lembra", "lembrar",
        "memoria", "historico", "parecido", "parecida", "igual", "tipo",
        "nota", "notas", "review", "reviews", "forum", "discussao",
        "discussoes", "comunidade", "avaliacao", "avaliacoes", "pontuacao",
        "biblioteca", "anilist", "fora", "dentro", "anime", "animes",
        "episodio", "episodios", "temporada", "sinopse", "favorito",
        "favoritos", "genero", "quanto", "quantos", "quantas", "tem",
        "tenho", "assistir", "assistindo", "vale", "pena", "bom", "boa",
        "melhor", "popular", "novo", "nova", "novos", "salvos", "curto",
        "curta", "curtinho", "curtinha", "longo", "longa", "leve",
        "tanto", "faz", "escolhe", "escolher", "decide", "surpreende",
        // gênero / humor
        "romance", "romances", "romantico", "romantica", "comedia",
        "comedias", "acao", "acoes", "drama", "dramas", "fantasia",
        "fantasias", "terror", "terrores", "aventura", "aventuras",
        "misterio", "misterios", "suspense", "suspenses", "esporte",
        "esportes", "musica", "musicas", "psicologico", "psicologicos",
        "sobrenatural", "sobrenaturais", "ficcao", "ficcoes", "escolar",
        "escolares", "shounen", "shounens", "shonen", "shoujo", "shoujos",
        "seinen", "seinens", "josei", "isekai", "isekais", "mecha",
        "mechas", "engracado", "engracada", "engracados", "engracadas",
        "romanticos", "romanticas", "assustador", "assustadora",
        "porradarias", "porradaria", "porrada", "chororo", "gore",
        "fofinhos", "fofinhas", "fofinho", "fofinha", "calminho",
        "calminha", "lutas", "luta", "detetives", "detetive", "policial",
        "policiais", "levinho", "levinha", "leves",
        "triste", "feliz", "cansado", "cansada", "entediado",
        "entediada", "ansioso", "ansiosa", "chorar", "rir",
        // negação / conversa
        "nao", "nunca", "nem", "nenhum", "nenhuma", "nada", "sim",
        "obrigado", "obrigada", "valeu", "beleza", "verdade", "sei",
        "gosto", "gostei", "odeio", "detesto", "evita", "menos", "exceto",
    )
    }

    /** Separa palavra colada de cada token da frase já normalizada. */
    fun splitGluedWords(q: String): String {
        if (q.isBlank()) return q
        return q.split(" ").joinToString(" ") { token -> splitGluedToken(token) }
    }

    private fun splitGluedToken(token: String): String {
        GLUED_EXPLICIT[token]?.let { return it }
        if (token.length !in 6..30 || token in GLUED_PIECES ||
            token in GLUED_KEEP || token in NEVER_REWRITE
        ) return token
        if (!token.all { it in 'a'..'z' }) return token
        // DP do fim para o começo: ótimo = menos peças, depois maior soma
        // de quadrados (prefere peça longa). Empate exato conta 2 caminhos
        // e reprova a separação (ambíguo não mexe).
        val n = token.length
        val bestPieces = IntArray(n + 1) { Int.MAX_VALUE }
        val bestScore = IntArray(n + 1) { Int.MIN_VALUE }
        val ways = IntArray(n + 1)
        val nextCut = IntArray(n + 1) { -1 }
        bestPieces[n] = 0
        bestScore[n] = 0
        ways[n] = 1
        for (i in n - 1 downTo 0) {
            for (j in i + 1..min(n, i + 14)) {
                val piece = token.substring(i, j)
                if (piece !in GLUED_PIECES || bestPieces[j] == Int.MAX_VALUE) continue
                val pieces = bestPieces[j] + 1
                if (pieces > 5) continue
                val score = bestScore[j] + piece.length * piece.length
                when {
                    pieces < bestPieces[i] ||
                        (pieces == bestPieces[i] && score > bestScore[i]) -> {
                        bestPieces[i] = pieces
                        bestScore[i] = score
                        ways[i] = ways[j]
                        nextCut[i] = j
                    }
                    pieces == bestPieces[i] && score == bestScore[i] ->
                        ways[i] = min(2, ways[i] + ways[j])
                }
            }
        }
        if (bestPieces[0] !in 2..5 || ways[0] != 1) return token
        val parts = mutableListOf<String>()
        var i = 0
        while (i < n) {
            val j = nextCut[i]
            if (j <= i) return token
            parts += token.substring(i, j)
            i = j
        }
        if (parts.none { it.length >= 4 }) return token
        if (parts.count { it.length <= 2 } > 2) return token
        return parts.joinToString(" ")
    }

    /** Derivado (Especiais/OVA/recap): so entra se pedido pelo nome. */
    val DERIVATIVE_TOKENS = setOf(
        "especiais", "especial", "special", "specials",
        "ova", "ona", "recap", "recaps",
    )

    /** O pedido nomeou o derivado? ("lord of mysteries especiais" sim;
     * "lord of mysteries" nao — principal vence, frente2 titulo). */
    fun derivativeAsked(term: String): Boolean =
        AiLibraryGateway.normalize(term).split(" ")
            .any { it in DERIVATIVE_TOKENS }

    fun bestTitleMatch(term: String, titles: List<String>): Pair<Int, Double>? {
        // Derivado nao pedido (especiais/ova/recap) perde pro
        // titulo principal: "Lord of Mysteries" nao casa forte
        // com "Lord of Mysteries Especiais" (print 10599).
        // Pediu o derivado pelo nome, sem penalidade. Penalidade
        // UNICA aqui (x0,62): wiring/TitleGate nao reaplicam.
        val derivados = DERIVATIVE_TOKENS
        val qTokens = AiLibraryGateway.normalize(term)
            .split(" ").toSet()
        var bestIdx = -1
        var bestScore = 0.0
        titles.forEachIndexed { index, title ->
            var score = titleScore(term, title)
            val tTokens = AiLibraryGateway.normalize(title)
                .split(" ").toSet()
            if (tTokens.any { it in derivados && it !in qTokens }) {
                score *= 0.62
            }
            if (score > bestScore) { bestScore = score; bestIdx = index }
        }
        return if (bestIdx >= 0 && bestScore >= 0.50) bestIdx to bestScore else null
    }
}

