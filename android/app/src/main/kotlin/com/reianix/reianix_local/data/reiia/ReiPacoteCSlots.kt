package com.reianix.reianix_local.data.reiia

import java.text.Normalizer

/**
 * Pacote C / Frente A (2026-12-25): camada de SLOTS antes do
 * despachante, atras do permanente (ReiExperimentosToggle).
 *
 * Parser PURO, sem Android, sem rede, sem efeito colateral:
 * extrai intencao / entidade / negacao com escopo / quantidade /
 * fonte ANTES de qualquer rota do Brain decidir. Quem executa
 * continua sendo a rota canonica (synthesizeRecommend, comunidade,
 * busca AniList); esta camada so fecha os slots que as exportacoes
 * mostraram vazando:
 *
 *  - "nao gosto de romance, recomenda 3 de acao" recomendava
 *    romance (negacao sem escopo: o genero negado virava o pedido);
 *  - "de que anime e o Gojo / o Kaneki?" nao tinha rota
 *    personagem -> anime (so mapa fixo pequeno de franquia);
 *  - "aquele anime do slime / da farmacia" nao resolvia descricao
 *    para titulo (buscava a descricao como se fosse nome);
 *  - "e o outro?" dependia de foco solto, sem pilha de entidades
 *    com troca (o outro de novo alterna de volta).
 *
 * Regra de ouro igual ao resto do Rei: slot incerto nao inventa.
 * Descricao ambigua e "o outro" sem pilha devolvem o motivo para
 * o Brain clarificar nomeando o que entendeu.
 */

enum class ReiPacoteCIntent {
    RECOMMEND, SEARCH_TITLE, RATING, REVIEWS, FORUM, FEED,
    SYNOPSIS, CHARACTER_ANIME, DESCRIPTION_ID, OTHER_REFERENCE,
    MORE, UNKNOWN,
}

enum class ReiPacoteCSource { LIBRARY, ANILIST, COMMUNITY, UNSPECIFIED }

data class ReiPacoteCSlots(
    val intent: ReiPacoteCIntent,
    /** Titulo/entidade explicita (aspas vencem), normalizado. */
    val entity: String? = null,
    /** Nome do personagem quando intent = CHARACTER_ANIME. */
    val character: String? = null,
    /** Titulo resolvido pelo dicionario de descricao. */
    val descriptionTitle: String? = null,
    /** 0..1; abaixo de 0.7 o Brain clarifica, nao executa. */
    val descriptionConfidence: Double = 0.0,
    /** Generos canonicos AniList ("Action", "Romance", ...). */
    val positiveGenres: List<String> = emptyList(),
    val negativeGenres: List<String> = emptyList(),
    /** 1..8 (teto do Rei); null = nao pediu quantidade. */
    val quantity: Int? = null,
    val source: ReiPacoteCSource = ReiPacoteCSource.UNSPECIFIED,
    val negatedSources: Set<ReiPacoteCSource> = emptySet(),
    /** "o outro" / "volta pro outro": resolver na pilha. */
    val otherReference: Boolean = false,
    /** Ordinal de lista ("o segundo"), 1-based. */
    val ordinal: Int? = null,
    val normalized: String = "",
    /** Motivos curtos p/ harness/log; nunca vao pro usuario. */
    val reasons: List<String> = emptyList(),
)

/** Entidade da pilha de contexto (titulo + ids quando conhecidos). */
data class ReiEntityRef(
    val title: String,
    val aniListId: Int? = null,
    val localId: Long? = null,
)

/**
 * Pilha de entidades da conversa, mais recente primeiro.
 * "o outro" = segundo item, e TROCA os dois primeiros: repetir
 * "o outro" alterna de volta (A -> B -> A), igual a conversa real.
 * Titulo novo empurra e mata duplicata antiga; teto 8.
 */
data class ReiEntityStack(
    val items: List<ReiEntityRef> = emptyList(),
) {
    val current: ReiEntityRef? get() = items.firstOrNull()

    fun push(ref: ReiEntityRef): ReiEntityStack {
        val key = ReiPacoteCSlotsParser.normalize(ref.title)
        if (key.isBlank()) return this
        val rest = items.filter {
            ReiPacoteCSlotsParser.normalize(it.title) != key
        }
        return ReiEntityStack((listOf(ref) + rest).take(MAX))
    }

    fun pushAll(refs: List<ReiEntityRef>): ReiEntityStack =
        refs.fold(this) { acc, ref -> acc.push(ref) }

    /** "o outro": null quando nao ha segundo (clarificar). */
    fun other(): Pair<ReiEntityStack, ReiEntityRef>? {
        if (items.size < 2) return null
        val swapped = listOf(items[1], items[0]) + items.drop(2)
        return ReiEntityStack(swapped) to items[1]
    }

    fun ordinal(n: Int): ReiEntityRef? = items.getOrNull(n - 1)

    companion object {
        const val MAX = 8

        /** Monta a pilha do que a sessao ja guarda hoje. */
        fun fromTitles(
            focusTitle: String?,
            previousFocusTitles: List<String>,
            historyCardTitles: List<String> = emptyList(),
        ): ReiEntityStack {
            var stack = ReiEntityStack()
            // Mais antigo primeiro no push: o foco entra por ultimo
            // e fica no topo.
            for (t in historyCardTitles.asReversed()) {
                stack = stack.push(ReiEntityRef(t))
            }
            for (t in previousFocusTitles.asReversed()) {
                stack = stack.push(ReiEntityRef(t))
            }
            if (!focusTitle.isNullOrBlank()) {
                stack = stack.push(ReiEntityRef(focusTitle))
            }
            return stack
        }
    }
}

/** Candidato personagem -> midia, ja achatado do AniList. */
data class ReiCharacterMediaCandidate(
    val characterName: String,
    val characterAliases: List<String> = emptyList(),
    val mediaTitle: String,
    val aniListId: Int,
    /** MAIN / SUPPORTING / BACKGROUND (cru do AniList). */
    val role: String? = null,
    val popularity: Int = 0,
    val isAdult: Boolean = false,
    val format: String? = null,
)

object ReiPacoteCSlotsParser {

    fun normalize(raw: String): String {
        val noAccent = Normalizer.normalize(
            raw.lowercase(), Normalizer.Form.NFD,
        ).replace(Regex("\\p{Mn}+"), "")
        return noAccent
            .replace(Regex("[^a-z0-9 ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    // ---- Generos: alias pt/en -> canonico AniList (mesmos valores
    // que genrePt/genreOf do Brain usam). -------------------------
    private val GENRE_ALIASES: List<Pair<String, String>> = listOf(
        "ficcao cientifica" to "Sci-Fi",
        "slice of life" to "Slice of Life",
        "romance" to "Romance", "romances" to "Romance",
        "romantico" to "Romance", "romantica" to "Romance",
        "romanticos" to "Romance", "romanticas" to "Romance",
        "acao" to "Action", "acoes" to "Action", "action" to "Action",
        "comedia" to "Comedy", "comedias" to "Comedy",
        "engracado" to "Comedy", "engracada" to "Comedy",
        "engracados" to "Comedy", "engracadas" to "Comedy",
        "drama" to "Drama", "dramas" to "Drama",
        "fantasia" to "Fantasy", "fantasias" to "Fantasy",
        "terror" to "Horror", "terrores" to "Horror",
        "horror" to "Horror",
        "aventura" to "Adventure", "aventuras" to "Adventure",
        "misterio" to "Mystery", "misterios" to "Mystery",
        "suspense" to "Thriller", "thriller" to "Thriller",
        "esporte" to "Sports", "esportes" to "Sports",
        "musica" to "Music", "musical" to "Music",
        "sobrenatural" to "Supernatural",
        "psicologico" to "Psychological",
        "ficcao" to "Sci-Fi", "sci fi" to "Sci-Fi",
    ).sortedByDescending { it.first.length }

    private val NEGATION_MARKERS = setOf(
        "nao", "nunca", "jamais", "sem", "odeio", "detesto",
        "evito", "evita", "menos", "exceto", "tirando", "nada",
    )

    /** Verbos de pedido positivo: fecham o escopo da negacao. */
    private val POSITIVE_RESET = setOf(
        "recomenda", "recomende", "manda", "mande", "indica",
        "indique", "sugere", "sugira", "separa", "separe",
        "mostra", "mostre", "quero", "queria", "prefiro",
        "mas", "porem", "entretanto", "so", "apenas",
    )

    /**
     * Polaridade de genero com ESCOPO: a negacao vale da marca ate
     * o fim da clausula ou ate um verbo de pedido positivo.
     * "nao gosto de romance, recomenda acao" -> neg Romance,
     * pos Action. "romance sem drama" -> pos Romance, neg Drama.
     * "sem romance nem drama" -> neg os dois. Ultima mencao vence
     * ("nao quero romance... na verdade romance pode" nao e caso
     * aqui; correcao explicita continua dona no Brain).
     */
    fun genrePolarity(
        raw: String,
    ): Pair<List<String>, List<String>> {
        val q = normalize(raw)
        // Dupla negacao coloquial: "nao e que eu nao goste de
        // romance" = gosta. Remove a moldura e le positivo.
        val doubleNeg = Regex(
            "\\bnao e que (eu )?nao (goste|gosto|curta|curto|queira|quero) de\\b",
        ).containsMatchIn(q)
        // "odeio quando nao tem terror" = QUER terror.
        val wantsDespite = Regex(
            "\\b(odeio|detesto|nao gosto) quando nao tem\\b",
        ).containsMatchIn(q)

        val polarity = LinkedHashMap<String, Boolean>()
        // Clausulas: virgula/ponto-e-virgula do texto CRU sao
        // fronteira de escopo; sem pontuacao, o reset verbal fecha.
        val clauses = raw.split(Regex("[,;]"))
            .map { normalize(it) }.filter { it.isNotBlank() }
            .ifEmpty { listOf(q) }
        for (clause in clauses) {
            var negating = false
            var i = 0
            val tokens = clause.split(" ")
            while (i < tokens.size) {
                val tok = tokens[i]
                // Genero (multi-palavra primeiro).
                val genreHit = GENRE_ALIASES.firstOrNull { (alias, _) ->
                    val parts = alias.split(" ")
                    i + parts.size <= tokens.size &&
                        tokens.subList(i, i + parts.size) == parts
                }
                if (genreHit != null) {
                    val neg = when {
                        doubleNeg -> false
                        wantsDespite && negating -> false
                        else -> negating
                    }
                    polarity[genreHit.second] = !neg
                    i += genreHit.first.split(" ").size
                    continue
                }
                when {
                    tok in NEGATION_MARKERS -> negating = true
                    tok in POSITIVE_RESET -> negating = false
                    // "nem" mantem a negacao da lista; "e/ou" nao
                    // reabrem sozinhos ("sem romance e drama").
                }
                i++
            }
        }
        val pos = polarity.filterValues { it }.keys.toList()
        val neg = polarity.filterValues { !it }.keys.toList()
        return pos to neg
    }

    private val QUANTITY_WORDS = mapOf(
        "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2,
        "tres" to 3, "quatro" to 4, "cinco" to 5, "seis" to 6,
        "sete" to 7, "oito" to 8, "nove" to 9, "dez" to 10,
    )

    /**
     * Quantidade do pedido (1..8). Numero de episodio/temporada/
     * ano nao e quantidade: "nota do episodio 6 de X" -> null.
     */
    fun quantityOf(q: String): Int? {
        val tokens = q.split(" ")
        for ((i, tok) in tokens.withIndex()) {
            val n = tok.toIntOrNull() ?: QUANTITY_WORDS[tok]
                ?: continue
            val prev = tokens.getOrNull(i - 1)
            val next = tokens.getOrNull(i + 1)
            if (prev in setOf(
                    "episodio", "ep", "temporada", "ano", "nota",
                )
            ) continue
            if (next in setOf(
                    "episodios", "eps", "temporadas", "anos",
                )
            ) continue
            if (n in 1900..2100) continue
            // Quantidade cola em verbo de pedido, "animes" ou
            // genero; numero solto em titulo nao vira qty.
            val near = listOfNotNull(prev, next)
            val genreNear = GENRE_ALIASES.any { (alias, _) ->
                alias in near || alias.split(" ").first() in near
            }
            if (genreNear || near.any {
                    it in setOf(
                        "recomenda", "manda", "indica", "sugere",
                        "separa", "mostra", "quero", "animes",
                        "anime", "opcoes", "de",
                    )
                }
            ) return n.coerceIn(1, 8)
        }
        return null
    }

    fun sourceOf(
        q: String,
    ): Pair<ReiPacoteCSource, Set<ReiPacoteCSource>> {
        val negated = mutableSetOf<ReiPacoteCSource>()
        val foraBiblioteca = Regex(
            "\\b(?:de )?(?:fora da|fora de|sem|nada da|nao quero da|longe da) (?:minha )?biblioteca\\b",
        ).containsMatchIn(q)
        val biblioteca = Regex(
            "\\b(biblioteca|meus animes|dos meus|salvos|baixados|meu acervo|minha colecao)\\b",
        ).containsMatchIn(q)
        val excluiConteudo = Regex(
            "\\b(que eu nao tenha|que nao tenha|nada que eu ja (assisti|vi)|que eu nao (assisti|vi))\\b",
        ).containsMatchIn(q)
        val anilist = Regex(
            "\\b(anilist|de fora|fora da biblioteca|externo|externa)\\b",
        ).containsMatchIn(q) || (excluiConteudo && !biblioteca)
        val comunidade = Regex(
            "\\b(comunidade|pessoal fala|povo fala|galera fala|reviews|forum|feed)\\b",
        ).containsMatchIn(q)
        if (foraBiblioteca) negated += ReiPacoteCSource.LIBRARY
        val source = when {
            comunidade -> ReiPacoteCSource.COMMUNITY
            foraBiblioteca -> ReiPacoteCSource.ANILIST
            biblioteca -> ReiPacoteCSource.LIBRARY
            anilist -> ReiPacoteCSource.ANILIST
            else -> ReiPacoteCSource.UNSPECIFIED
        }
        return source to negated
    }

    // ---- Dicionario descricao -> titulo --------------------------
    // Entrada: grupos de tokens (AND entre grupos, OR dentro) ->
    // titulo de busca AniList. Distintivo sozinho (slime,
    // apotecaria) resolve; generico (pirata, ninja) exige par.
    private data class DescriptionEntry(
        val groups: List<Set<String>>,
        val searchTitle: String,
        val distinctive: Boolean = false,
    )

    private val DESCRIPTIONS: List<DescriptionEntry> = listOf(
        DescriptionEntry(
            listOf(setOf("slime")),
            "That Time I Got Reincarnated as a Slime",
            distinctive = true,
        ),
        DescriptionEntry(
            listOf(setOf("farmacia", "apotecaria", "boticaria", "ervas", "veneno")),
            "The Apothecary Diaries",
            distinctive = true,
        ),
        DescriptionEntry(
            listOf(setOf("pirata", "piratas"), setOf("borracha", "chapeu de palha", "luffy")),
            "One Piece",
        ),
        DescriptionEntry(
            listOf(setOf("ninja"), setOf("loiro", "raposa", "vila da folha")),
            "Naruto",
        ),
        DescriptionEntry(
            listOf(setOf("cacador", "cacadores"), setOf("demonio", "demonios", "irma")),
            "Demon Slayer",
        ),
        DescriptionEntry(
            listOf(setOf("titas", "titans", "gigantes"), setOf("muralha", "muralhas")),
            "Attack on Titan",
        ),
        DescriptionEntry(
            listOf(setOf("feiticeiro", "professor"), setOf("olhos vendados", "venda nos olhos", "mais forte")),
            "Jujutsu Kaisen",
        ),
        DescriptionEntry(
            listOf(setOf("ghoul", "ghouls"), setOf("cafe", "olho", "mascara")),
            "Tokyo Ghoul",
        ),
        DescriptionEntry(
            listOf(setOf("alquimista", "alquimia"), setOf("irmao", "armadura")),
            "Fullmetal Alchemist Brotherhood",
        ),
        DescriptionEntry(
            listOf(setOf("caderno"), setOf("morte", "shinigami", "nome")),
            "Death Note",
        ),
        DescriptionEntry(
            listOf(setOf("elfa", "elfo"), setOf("maga", "mago", "mil anos", "imortal")),
            "Frieren Beyond Journey's End",
        ),
        DescriptionEntry(
            listOf(setOf("careca"), setOf("um soco", "soco so", "heroi")),
            "One Punch Man",
        ),
        DescriptionEntry(
            listOf(setOf("jogo", "realidade virtual"), setOf("espadachim", "preso", "morre de verdade")),
            "Sword Art Online",
        ),
        DescriptionEntry(
            listOf(setOf("vampiro", "vampiros"), setOf("escola", "academia")),
            "Vampire Knight",
        ),
        DescriptionEntry(
            listOf(setOf("garota", "menina"), setOf("ve espiritos", "espiritos", "yokai")),
            "Natsume's Book of Friends",
        ),
        DescriptionEntry(
            listOf(setOf("reencarnou", "reencarnado", "reencarnada"), setOf("outro mundo", "isekai", "bebe", "crianca")),
            "Mushoku Tensei",
        ),
        DescriptionEntry(
            listOf(setOf("detetive"), setOf("crianca", "encolheu", "menino")),
            "Detective Conan",
        ),
        DescriptionEntry(
            listOf(setOf("robos gigantes", "mecha"), setOf("evangelion", "anjo", "anjos")),
            "Neon Genesis Evangelion",
        ),
        DescriptionEntry(
            listOf(setOf("cozinheiro", "chef"), setOf("escola de culinaria", "batalha de comida", "comida")),
            "Food Wars",
        ),
        DescriptionEntry(
            listOf(setOf("volei", "voleibol"), setOf("escola", "time", "torneio")),
            "Haikyu",
        ),
        DescriptionEntry(
            listOf(setOf("futebol"), setOf("escola", "prisao", "projeto", "egoista")),
            "Blue Lock",
        ),
        DescriptionEntry(
            listOf(setOf("magia", "mago"), setOf("trevo", "grimorio", "sem magia")),
            "Black Clover",
        ),
        DescriptionEntry(
            listOf(setOf("herois", "super heroi"), setOf("escola de herois", "individualidade", "quirk")),
            "My Hero Academia",
        ),
        DescriptionEntry(
            listOf(setOf("saiyajin", "guerreiro"), setOf("esferas do dragao", "dragao", "cabelo loiro")),
            "Dragon Ball Z",
        ),
        DescriptionEntry(
            listOf(setOf("piano", "violino"), setOf("musica classica", "primavera", "doente")),
            "Your Lie in April",
        ),
        DescriptionEntry(
            listOf(setOf("bibliotecaria", "livros"), setOf("reencarnou", "outro mundo")),
            "Ascendance of a Bookworm",
        ),
        DescriptionEntry(
            listOf(setOf("fazendeiro", "fazenda"), setOf("outro mundo", "isekai", "ferramenta")),
            "Farming Life in Another World",
        ),
        DescriptionEntry(
            listOf(setOf("assassino", "assassina"), setOf("reencarnou", "deusa", "outro mundo")),
            "The World's Finest Assassin Gets Reincarnated",
        ),
    )

    /**
     * Descricao -> titulo. Devolve (titulo, confianca) ou null.
     * Dois titulos empatados = null (ambiguo, clarificar), nunca
     * chute silencioso.
     */
    fun descriptionTitle(q: String): Pair<String, Double>? {
        val hits = DESCRIPTIONS.mapNotNull { entry ->
            val matched = entry.groups.all { group ->
                group.any { phrase ->
                    Regex("\\b" + Regex.escape(phrase) + "\\b")
                        .containsMatchIn(q)
                }
            }
            if (!matched) return@mapNotNull null
            val conf = when {
                entry.distinctive && entry.groups.size == 1 -> 0.85
                entry.groups.size >= 2 -> 0.9
                else -> 0.75
            }
            entry.searchTitle to conf
        }.sortedByDescending { it.second }
        val best = hits.firstOrNull() ?: return null
        val second = hits.getOrNull(1)
        if (second != null && second.second >= best.second &&
            second.first != best.first
        ) return null
        return best
    }

    // ---- Personagem -> anime -------------------------------------
    private val CHARACTER_STOP = setOf(
        "protagonista", "personagem", "autor", "autora", "criador",
        "rei", "voce", "ele", "ela", "isso", "esse", "essa",
        "biblioteca", "minha", "meu", "minhas", "meus",
        "fantasia", "romance", "acao", "comedia",
        "terror", "drama", "aventura", "misterio", "suspense",
    )

    fun characterOf(q: String): String? {
        val patterns = listOf(
            Regex("\\b(?:de que|qual|que) anime (?:e|eh) (?:o |a )?(.+)$"),
            Regex("\\b(.+?) (?:e|eh) (?:personagem )?de (?:que|qual) anime\\b"),
            Regex("\\bpersonagem (.+?) (?:e|eh) de (?:que|qual) anime\\b"),
            Regex("\\banime (?:do|da) (.+)$"),
            Regex("\\bquem (?:e|eh) (?:o |a )?(.+)$"),
        )
        for ((idx, re) in patterns.withIndex()) {
            val m = re.find(q) ?: continue
            var name = m.groupValues[1].trim()
            // Corta rabo de pedido: "gojo me manda a nota dele".
            name = name.split(
                Regex("\\b(me|manda|quero|nota|reviews|forum|sinopse)\\b"),
            ).first().trim()
            val tokens = name.split(" ").filter { it.isNotBlank() }
            if (tokens.isEmpty() || tokens.size > 4) continue
            if (tokens.any { it in CHARACTER_STOP }) continue
            // "anime do slime/da farmacia" e descricao, nao nome.
            if (idx == 3 && descriptionTitle(q) != null) continue
            // "quem e voce/o rei" nao e personagem.
            if (idx == 4 && tokens.size > 3) continue
            return name
        }
        return null
    }

    /**
     * Ranking personagem -> midia sobre candidatos AniList
     * (Character.search). Nome exato vence; papel MAIN vence
     * SUPPORTING; popularidade desempata; adulto/PV fora.
     */
    fun rankCharacterMedia(
        query: String,
        candidates: List<ReiCharacterMediaCandidate>,
    ): List<ReiCharacterMediaCandidate> {
        val q = normalize(query)
        fun score(c: ReiCharacterMediaCandidate): Int {
            var s = 0
            val names = listOf(c.characterName) + c.characterAliases
            val norm = names.map { normalize(it) }
            when {
                q in norm -> s += 100
                norm.any { it.startsWith("$q ") || it.endsWith(" $q") } ->
                    s += 70
                norm.any { q in it } -> s += 40
            }
            s += when (c.role?.uppercase()) {
                "MAIN" -> 30
                "SUPPORTING" -> 10
                else -> 0
            }
            s += (c.popularity / 10000).coerceAtMost(20)
            return s
        }
        return candidates
            .filter { !it.isAdult }
            .filter {
                it.format?.uppercase() !in
                    setOf("MUSIC", "MANGA", "NOVEL", "ONE_SHOT")
            }
            .distinctBy { it.aniListId }
            .sortedByDescending { score(it) }
    }

    // ---- Parse principal -----------------------------------------
    fun parse(raw: String): ReiPacoteCSlots {
        val q = normalize(raw)
        val reasons = mutableListOf<String>()
        val quoted = Regex("[\"“](.+?)[\"”]").find(raw)
            ?.groupValues?.get(1)?.let { normalize(it) }
            ?.takeIf { it.isNotBlank() }
        val (posGenres, negGenres) = genrePolarity(raw)
        val quantity = quantityOf(q)
        val (source, negatedSources) = sourceOf(q)
        val ordinal = Regex(
            "\\b(primeiro|primeira|segundo|segunda|terceiro|terceira|quarto|quarta)\\b",
        ).find(q)?.groupValues?.get(1)?.let {
            mapOf(
                "primeiro" to 1, "primeira" to 1, "segundo" to 2,
                "segunda" to 2, "terceiro" to 3, "terceira" to 3,
                "quarto" to 4, "quarta" to 4,
            )[it]
        }

        val other = Regex(
            "^(e )?(o outro|a outra|volta pro outro|volta pra outra|volta para o outro|o outro de novo)( por favor)?$",
        ).matches(q) || Regex(
            "\\b(volta pro outro|e o outro|o outro de novo)\\b",
        ).containsMatchIn(q)
        if (other) {
            return ReiPacoteCSlots(
                intent = ReiPacoteCIntent.OTHER_REFERENCE,
                positiveGenres = posGenres,
                negativeGenres = negGenres,
                quantity = quantity, source = source,
                negatedSources = negatedSources,
                otherReference = true, ordinal = ordinal,
                normalized = q, reasons = listOf("outro-pilha"),
            )
        }

        val description = descriptionTitle(q)
        val descriptionAsked = description != null && Regex(
            "\\b(aquele|aquela|anime|qual|esqueci o nome|nome do anime|como chama)\\b",
        ).containsMatchIn(q)
        val character = characterOf(q)

        val intent = when {
            character != null &&
                Regex("\\b(anime|personagem)\\b").containsMatchIn(q) ->
                ReiPacoteCIntent.CHARACTER_ANIME
            descriptionAsked -> ReiPacoteCIntent.DESCRIPTION_ID
            Regex("\\b(nota|avaliacao|score)\\b").containsMatchIn(q) ->
                ReiPacoteCIntent.RATING
            Regex("\\b(reviews|resenhas)\\b").containsMatchIn(q) ->
                ReiPacoteCIntent.REVIEWS
            Regex("\\b(forum|topicos|discussao|discussoes)\\b")
                .containsMatchIn(q) -> ReiPacoteCIntent.FORUM
            Regex("\\b(feed|atividades)\\b").containsMatchIn(q) ->
                ReiPacoteCIntent.FEED
            Regex("\\b(sinopse|resumo|premissa|sobre o que)\\b")
                .containsMatchIn(q) -> ReiPacoteCIntent.SYNOPSIS
            Regex(
                "\\b(recomenda|recomende|indica|indique|sugere|sugira|manda|separa|quero|queria)\\b",
            ).containsMatchIn(q) &&
                (posGenres.isNotEmpty() || quantity != null ||
                    "anime" in q) ->
                ReiPacoteCIntent.RECOMMEND
            Regex("^mais( por favor)?$").matches(q) ->
                ReiPacoteCIntent.MORE
            quoted != null -> ReiPacoteCIntent.SEARCH_TITLE
            else -> ReiPacoteCIntent.UNKNOWN
        }
        if (negGenres.isNotEmpty()) reasons += "negacao-escopo"
        if (description != null) reasons += "descricao-dicionario"
        if (character != null) reasons += "personagem"

        // Entidade explicita: aspas vencem; senao residual apos
        // "de/do/da" nos kinds de titulo (sem rabo de fonte/qty).
        val entity = quoted ?: when (intent) {
            ReiPacoteCIntent.RATING, ReiPacoteCIntent.REVIEWS,
            ReiPacoteCIntent.FORUM, ReiPacoteCIntent.SYNOPSIS,
            ReiPacoteCIntent.SEARCH_TITLE,
            -> Regex("\\b(?:de|do|da|sobre) (.+)$").find(q)
                ?.groupValues?.get(1)
                ?.replace(
                    Regex(
                        "\\b(no anilist|da biblioteca|de fora|pra mim|por favor)\\b.*$",
                    ), "",
                )?.trim()?.takeIf { it.isNotBlank() }
            else -> null
        }

        return ReiPacoteCSlots(
            intent = intent,
            entity = entity,
            character = character,
            descriptionTitle = description?.first,
            descriptionConfidence = description?.second ?: 0.0,
            positiveGenres = posGenres,
            negativeGenres = negGenres,
            quantity = quantity,
            source = source,
            negatedSources = negatedSources,
            otherReference = false,
            ordinal = ordinal,
            normalized = q,
            reasons = reasons,
        )
    }
}
