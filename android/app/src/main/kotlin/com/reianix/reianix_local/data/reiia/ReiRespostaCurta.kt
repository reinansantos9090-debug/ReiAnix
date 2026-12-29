package com.reianix.reianix_local.data.reiia

import java.text.Normalizer

/**
 * Resposta curta e multi-numerada (prints do
 * Reinan, 2026-12-27): o Rei respondia longo
 * citando pesquisa paralela/fonte, oferecia
 * alternativa violenta quando a pessoa disse
 * sem violencia e, numa multi-pergunta
 * numerada, respondia so um item. Aqui ficam
 * as regras puras e testaveis: segmentar os
 * itens preservando numero/ordem, filtro real
 * de sem-violencia so quando pedido, tetos
 * generosos por padrao (verdade no prompt
 * igual ao codigo) e completar a saida
 * numerada sem vazar item no outro.
 */
object ReiRespostaCurta {

    // Dica de card/fallback, nunca portao do
    // modelo (Grupo 2): aceita a fala natural
    // sem pontuacao e com quanto/qnt/eps
    // ("Horimiya e bom tem quanto episodios").
    private val REGEX_TOTAL_EPISODIOS = Regex(
        """\b(?:quantos?|quantas?|qnt|qtos)\s+(?:episodios?|eps?)\b|\b(?:numero|total|quantidade)\s+de\s+(?:episodios?|eps?)\b|\b(?:episodios?|eps?)\s+tem\b|\btem\s+(?:quantos?|qnt|qtos)\s+(?:episodios?|eps?)\b""",
    )

    data class ItemNumerado(
        val numero: Int,
        val texto: String,
    )

    // Tetos por tipo de pergunta (Grupo 2):
    // curto/direto nao e o mais curto
    // possivel. Factual e frase completa
    // natural, padrao geralmente 2 frases
    // medias e opiniao 2-3, sem textao;
    // explicacao um pouco maior e detalhe/
    // multi mantem os tetos deles. Teto e
    // limite, nao meta: nao atrasa a corrida.
    const val TETO_TOKENS_FACTUAL = 450
    const val TETO_CHARS_FACTUAL = 900
    const val TETO_TOKENS_PADRAO = 650
    const val TETO_CHARS_PADRAO = 1800
    const val TETO_TOKENS_EXPLICACAO = 800
    const val TETO_CHARS_EXPLICACAO = 2500
    const val TETO_TOKENS_DETALHE = 6000
    const val TETO_CHARS_DETALHE = 16000
    const val TETO_TOKENS_MULTI_BASE = 600
    const val TETO_TOKENS_MULTI_ITEM = 350
    const val TETO_TOKENS_MULTI_MAX = 3000
    const val TETO_CHARS_MULTI_BASE = 3000
    const val TETO_CHARS_MULTI_ITEM = 700
    const val TETO_CHARS_MULTI_MAX = 24000

    /** Minusculas sem acento, espacos simples. */
    fun norm(texto: String): String =
        Normalizer.normalize(
            texto.lowercase(),
            Normalizer.Form.NFD,
        ).replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("\\s+"), " ").trim()

    /**
     * Segmenta multi-pergunta numerada ("2. ...
     * 3. ...") preservando numero e ordem.
     * Item unico ("1. quero romance") nao e
     * multi. Numeros precisam crescer; texto
     * antes do primeiro item so vale se for
     * intro curta sem pergunta propria.
     */
    fun segmentarNumeradas(
        raw: String,
    ): List<ItemNumerado> {
        val marcador = Regex(
            "(?m)(?:^|\\n)\\s*(\\d{1,2})[.)]\\s+",
        )
        var achados = marcador.findAll(raw).toList()
        if (achados.size < 2) {
            // Forma colada numa linha so:
            // "2. ...? 3. ...? 4. ...?"
            val inline = Regex(
                "(?:^|(?<=[?.!])\\s+)" +
                    "(\\d{1,2})[.)]\\s+",
            )
            achados = inline.findAll(raw).toList()
        }
        if (achados.size < 2) return emptyList()
        val antes = raw.substring(
            0, achados.first().range.first,
        ).trim()
        if (antes.contains('?') ||
            antes.length > 80
        ) return emptyList()
        val itens = achados.mapIndexed { i, m ->
            val inicio = m.range.last + 1
            val fim = achados.getOrNull(i + 1)
                ?.range?.first ?: raw.length
            ItemNumerado(
                numero = m.groupValues[1].toInt(),
                texto = raw.substring(inicio, fim)
                    .trim().replace(
                        Regex("\\s+"), " ",
                    ),
            )
        }
        if (itens.any { it.texto.isBlank() }) {
            return emptyList()
        }
        val numeros = itens.map { it.numero }
        if (numeros.zipWithNext().any {
                (a, b) -> b <= a
            }
        ) return emptyList()
        return itens
    }

    /**
     * Multi de verdade sem numeros (Grupo 3
     * D): numerada manda; senao perguntas
     * com "?" ou frases de pedido em
     * sequencia viram itens 1..n na ordem,
     * reusando completarNumeradas na saida.
     * Frase solta de conversa/preferencia no
     * meio barra (nao e multi): "quero
     * romance. gosto de comedia" e um pedido
     * so, e saudacao inicial curta sai.
     */
    fun segmentarTodas(
        raw: String,
    ): List<ItemNumerado> {
        val numeradas = segmentarNumeradas(raw)
        if (numeradas.size >= 2) return numeradas
        // Item unico numerado ("1. quero
        // romance... O que voce indica?") nao
        // e multi: o marcador quebrava a frase
        // e o resto virava 2 itens falsos,
        // sequestrando o turno simples (kilo
        // online, rotacao e fonte padrao).
        if (Regex("^\\s*\\d{1,2}[.)]\\s+")
                .containsMatchIn(raw)
        ) return emptyList()
        // Frases com terminador preservado;
        // quebra de linha tambem separa.
        val frases = Regex(
            """[^?.!;\n]+[?.!;]?""",
        ).findAll(raw).map {
            it.value.trim().replace(
                Regex("\\s+"), " ",
            )
        }.filter { it.isNotBlank() }.toList()
        if (frases.size < 2) return emptyList()
        // Reformulacao da mesma pergunta
        // ("...entao? significa que...?") e
        // um pedido so, nao multi.
        if (frases.drop(1).any {
                val q = norm(it)
                q.startsWith("significa que") ||
                    q.startsWith("quer dizer") ||
                    q.startsWith("isso quer dizer") ||
                    q.startsWith("ou seja")
            }
        ) return emptyList()
        fun pedido(frase: String): Boolean {
            if (frase.endsWith("?")) return true
            val q = norm(frase)
            return Regex(
                "\\b(recomenda\\w*|indica\\w*|" +
                    "sugere|sugira|" +
                    "quero (um|uma|anime|animes)|" +
                    "queria (um|uma|anime|animes)|" +
                    "me passa|me manda|" +
                    "me da|me fala|me conta|" +
                    "mostra|traz|arruma|separa|" +
                    "lista|vale a pena|compensa|" +
                    "quantos|quanto|quantas|qnt|qual|quais|" +
                    "quem|quando|onde|como|" +
                    "por que|o que|explica|" +
                    "compara|favorita\\w*|" +
                    "segundo da lista|" +
                    "terceiro da lista)\\b",
            ).containsMatchIn(q)
        }
        var itens = frases
        // Saudacao/intro curta sem pedido na
        // frente nao vira item ("oi rei. ...").
        if (itens.size >= 3 && !pedido(itens.first()) &&
            itens.first().length <= 40
        ) {
            itens = itens.drop(1)
        }
        if (itens.size < 2 || itens.size > 8) {
            return emptyList()
        }
        val perguntas = itens.count {
            it.endsWith("?")
        }
        val pedidos = itens.count(::pedido)
        // Perguntas "?" em sequencia ou frases
        // todas de pedido; mistura com frase
        // de conversa nao segmenta.
        if (pedidos != itens.size) {
            return emptyList()
        }
        if (perguntas == 0 && itens.size < 2) {
            return emptyList()
        }
        return itens.mapIndexed { i, texto ->
            ItemNumerado(i + 1, texto)
        }
    }

    /**
     * "Sem violencia/gore/sangue" vira filtro
     * real SO quando a pessoa pedir (nao gosta,
     * nao quer, sem, nada de, odeia). Pedir
     * pesada/gore nao dispara; nao ha proibicao
     * geral de violencia.
     */
    fun pedeSemViolencia(texto: String): Boolean {
        val q = norm(texto)
        if (Regex(
                "\\b(quero|manda|recomenda|indica|" +
                    "gosto|adoro|curto)\\b[^.?!]{0,30}" +
                    "\\b(violencia|gore|sangue|" +
                    "pesado|pesada)\\b",
            ).containsMatchIn(q) &&
            !Regex(
                "\\b(sem|nao|nada de|odeia|odeio)\\b" +
                    "[^.?!]{0,20}\\b(violencia|gore|" +
                    "sangue)\\b",
            ).containsMatchIn(q)
        ) return false
        return Regex(
            "\\b(sem|nada de|nenhuma|nenhum|" +
                "nao gosta de|nao gosto de|" +
                "nao quer|nao quero|nao curte|" +
                "nao curto|odeia|odeio|detesta|" +
                "detesto|evita|evitar|dispensa|" +
                "longe de)\\b[^.?!]{0,25}" +
                "\\b(violencia|violento|violenta|" +
                "gore|sangue|sangrento|" +
                "sangrenta|porradaria)\\b",
        ).containsMatchIn(q) ||
            Regex(
                "\\b(violencia|gore|sangue)\\b" +
                    "\\s+(nao|nunca|jamais)\\b",
            ).containsMatchIn(q)
    }

    /** Generos que saem do card quando a pessoa
     * pediu sem violencia. */
    val GENEROS_VIOLENTOS = setOf("Action", "Horror")

    /**
     * Card violento pelo genero ou pelo detalhe
     * (gore/sangue/violencia explicitos). Sem
     * dado nenhum nao afirma nada: quem chama
     * decide dizer curto que nao confirma.
     */
    fun cardViolento(
        generos: List<String>,
        detalhe: String?,
    ): Boolean {
        if (generos.any { g ->
                GENEROS_VIOLENTOS.any {
                    it.equals(g.trim(), true)
                }
            }
        ) return true
        val d = norm(detalhe.orEmpty())
        return Regex(
            "\\b(gore|sangue|violencia|" +
                "violento|violenta|sangrento)\\b",
        ).containsMatchIn(d)
    }

    /** Detalhe pedido de verdade (excecao do
     * teto curto), nao o "por que" comum. */
    fun pedeDetalhe(texto: String): Boolean {
        val q = norm(texto)
        return Regex(
            "\\b(detalhado|detalhada|detalhes|" +
                "explica tudo|explicacao completa|" +
                "resposta completa|bem explicado|" +
                "aprofund|passo a passo|" +
                "tudo que voce consegue|" +
                "todas as coisas que voce|" +
                "lista completa|completo|completa)\\b",
        ).containsMatchIn(q)
    }

    /**
     * Pergunta que pede explicacao por natureza
     * (por que, diferenca, como funciona): o Rei
     * explica mesmo sem pedirem explicacao, e o
     * tamanho acompanha a explicacao necessaria
     * em vez de regra fixa engessar o modelo.
     */
    fun precisaExplicacao(texto: String): Boolean {
        val q = norm(texto)
        return Regex(
            "\\b(por que|porque|qual a diferenca|" +
                "diferenca entre|como funciona|" +
                "o que significa|o que e|explica|" +
                "vale a pena|compensa|melhor que|" +
                "sempre melhor)\\b",
        ).containsMatchIn(q)
    }

    /** Fonte citada so quando pedida pelo nome
     * ou com "so pelo/usa so o". */
    fun pedeFonte(texto: String): Boolean {
        val q = norm(texto)
        return Regex(
            "\\b(anilist|kitsu|wikipedia|" +
                "wikidata|fonte|fontes)\\b",
        ).containsMatchIn(q)
    }

    /**
     * Pergunta crua dentro do prompt montado
     * (QA/Juiz 2026-12-27): teto calculado pelo
     * prompt inteiro sempre caia em explicacao
     * (a instrucaoCurta manda explicar) e a
     * multi nao segmentava (cabecalho longo
     * antes dos itens). Aqui sai so o que a
     * pessoa perguntou: na multi, as linhas
     * dos itens segmentados; na simples, o
     * texto depois de "Pergunta atual:" ate os
     * dados de ferramenta/fonte/cards. Sem o
     * marcador, o texto ja e a pergunta crua.
     */
    fun perguntaCruaDoPrompt(
        prompt: String,
    ): String {
        val marcador = "Pergunta atual:"
        val idx = prompt.lastIndexOf(marcador)
        if (idx < 0) return prompt
        val depois = prompt.substring(
            idx + marcador.length,
        ).trimStart()
        val primeiraLinha = depois.lineSequence()
            .firstOrNull().orEmpty()
        if ("perguntas numeradas" in
            norm(primeiraLinha)
        ) {
            // Itens na ordem crescente, primeira
            // ocorrencia de cada numero: dados
            // por item ([6] Cards, "- 1. titulo")
            // e repeticoes do enxugar nao entram.
            val itens = mutableListOf<String>()
            var ultimo = 0
            val linhaItem = Regex(
                "^(\\d{1,2})[.)]\\s+.*",
            )
            for (linha in prompt.lineSequence()) {
                val limpa = linha.trim()
                val m = linhaItem.matchEntire(limpa)
                    ?: continue
                val numero = m.groupValues[1].toInt()
                if (numero > ultimo) {
                    itens += limpa
                    ultimo = numero
                }
            }
            if (itens.size >= 2) {
                return itens.joinToString("\n")
            }
        }
        var fim = depois.length
        for (corte in listOf(
            "\n\nDados de ferramenta",
            "\nDados de ferramenta",
            "\n\nDados por item",
            "\nDados por item",
            "\nFontes e extras",
            "\nCards anexados",
            "\nCards que ja",
        )) {
            val i = depois.indexOf(corte)
            if (i >= 0) fim = minOf(fim, i)
        }
        return depois.substring(0, fim).trim()
    }

    /**
     * Pergunta factual simples: um dado
     * objetivo (quantos/quando/ano/nota/
     * estudio/autor/genero/duracao/status/
     * data/quem fez/criou/escreveu/dubla/
     * onde assistir/temporadas/episodios
     * tem). Multi, detalhe, explicacao e
     * opiniao/recomendacao/sinopse/resumo
     * nunca sao factual simples, mesmo
     * citando nota ou ano no meio.
     */
    fun ehFactualSimples(texto: String): Boolean {
        val pergunta = perguntaCruaDoPrompt(texto)
        if (segmentarTodas(pergunta).size >= 2) {
            return false
        }
        if (pedeDetalhe(pergunta) ||
            precisaExplicacao(pergunta)
        ) return false
        val q = norm(pergunta)
        // Identidade nao e factual de 1
        // frase (print 10961): teto padrao
        // e temperatura natural pra fala
        // media completa. Criador de anime
        // ("quem criou Witch...") segue
        // factual.
        if (listOf(
                "quem e voce", "quem voce e",
                "quem criou voce",
                "quem te criou", "quem fez voce",
                "quem e o rei", "se apresenta",
                "me apresenta",
            ).any { it in q }
        ) return false
        if (Regex(
                "\\b(vale a pena|e bom|e boa|" +
                    "recomenda\\w*|indica\\w*|" +
                    "sugere|sugestao|opiniao|acha|" +
                    "sinopse|resume|resumir|resumo)\\b",
            ).containsMatchIn(q)
        ) return false
        return Regex(
            "\\b(quantos?|quantas?|qnt|quando|ano|" +
                "nota|estudio|autor|autora|" +
                "generos?|duracao|status|data|" +
                "quem fez|quem criou|criou|" +
                "escreveu|dubla|dublador|" +
                "dubladora|onde assistir|" +
                "temporadas?|episodios tem|eps tem)\\b",
        ).containsMatchIn(q)
    }

    /** Teto de tokens pela pergunta crua:
     * multi intacta; depois detalhe >
     * factual > explicacao > padrao. */
    fun tetoTokens(prompt: String): Int {
        val pergunta = perguntaCruaDoPrompt(prompt)
        val itens = segmentarTodas(pergunta)
        return when {
            itens.size >= 2 -> (
                TETO_TOKENS_MULTI_BASE +
                    itens.size *
                    TETO_TOKENS_MULTI_ITEM
                ).coerceAtMost(
                    TETO_TOKENS_MULTI_MAX,
                )
            pedeDetalhe(pergunta) ->
                TETO_TOKENS_DETALHE
            ehFactualSimples(pergunta) ->
                TETO_TOKENS_FACTUAL
            precisaExplicacao(pergunta) ->
                TETO_TOKENS_EXPLICACAO
            else -> TETO_TOKENS_PADRAO
        }
    }

    /** Teto de caracteres da resposta final,
     * tambem pela pergunta crua e na mesma
     * ordem de ramos do teto de tokens. */
    fun tetoCaracteres(prompt: String): Int {
        val pergunta = perguntaCruaDoPrompt(prompt)
        val itens = segmentarTodas(pergunta)
        return when {
            itens.size >= 2 -> (
                TETO_CHARS_MULTI_BASE +
                    itens.size *
                    TETO_CHARS_MULTI_ITEM
                ).coerceAtMost(
                    TETO_CHARS_MULTI_MAX,
                )
            pedeDetalhe(pergunta) ->
                TETO_CHARS_DETALHE
            ehFactualSimples(pergunta) ->
                TETO_CHARS_FACTUAL
            precisaExplicacao(pergunta) ->
                TETO_CHARS_EXPLICACAO
            else -> TETO_CHARS_PADRAO
        }
    }

    /**
     * Delta do turno: a voz e as regras ja
     * estao no SYSTEM_PROMPT unico, entao
     * aqui so entra o que muda neste turno
     * (filtro sem violencia quando pedido);
     * sem delta, vazio.
     */
    fun instrucaoCurta(pergunta: String): String =
        if (pedeSemViolencia(pergunta)) {
            "A pessoa pediu sem violencia: nao " +
                "indique titulo violento nem com " +
                "gore/sangue; se nao puder " +
                "confirmar, diga isso sem chutar " +
                "e sem sermao."
        } else {
            ""
        }

    /** Detecta pergunta objetiva sobre o total de episodios. */
    fun perguntaTotalEpisodios(pergunta: String): Boolean {
        val q = norm(pergunta)
        return REGEX_TOTAL_EPISODIOS.containsMatchIn(q)
    }

    /** Marcador de opiniao ("e bom?", "vale a pena?"). */
    fun perguntaDeOpiniao(pergunta: String): Boolean {
        val q = norm(pergunta)
        return listOf(
            "vale a pena", "vale assistir", "vale ver",
            "e bom", "eh bom", "e boa", "eh boa",
            "compensa assistir", "compensa ver",
            "presta", "o que acha", "o que voce acha",
            "o que vc acha",
        ).any { it in q }
    }

    // Outro pedido junto (alem do fato/opiniao em
    // questao): atalho de um fato so nao pode
    // apagar o resto da pergunta (build 10930:
    // opiniao + episodios virou so episodios).
    private fun temOutroPedido(q: String): Boolean =
        listOf(
            "onde assistir", "onde ver",
            "onde posso assistir", "personagem",
            "sinopse", "temporada", "qual a nota",
            "nota de", "nota do", "nota da",
            "nota dele", "nota dela", "parecido",
            "parecida", "semelhante", "quem e",
            "quem sao", "quem fez", "quem criou",
            "quando", "estudio", "autor", "criador",
            "dublad", "de que ano", "qual o ano",
            "ano de lancamento", "genero de",
            "quais os generos", "recomenda um",
            "recomenda uma", "sugere um",
            "sugere uma", "me recomenda",
            "me indica", "me sugere",
        ).any { it in q }

    // Cards de UM titulo so: titulo explicito na
    // pergunta manda (o mais especifico, quando um
    // titulo contem o outro); dois titulos
    // explicitos diferentes = vazio, nunca escolhe
    // o mais longo. Sem explicito, so vale se
    // todos os candidatos sao a mesma obra
    // (pronome com card unico); combinado exige
    // explicito, pra card velho de outro titulo
    // nao responder pela obra nova.
    private fun cardsDoTituloUnico(
        candidatos: List<AiAnimeCard>,
        q: String,
        exigirExplicito: Boolean,
    ): List<AiAnimeCard> {
        val explicitos = candidatos.filter {
            val titulo = norm(it.title)
            titulo.length >= 4 && titulo in q
        }
        if (explicitos.isNotEmpty()) {
            val titulos = explicitos
                .map { norm(it.title) }.distinct()
            val maximos = titulos.filter { titulo ->
                titulos.none { outro ->
                    outro != titulo && titulo in outro
                }
            }
            if (maximos.size != 1) return emptyList()
            return explicitos.filter {
                norm(it.title) == maximos.single()
            }
        }
        if (exigirExplicito) return emptyList()
        val titulos = candidatos
            .map { norm(it.title) }.distinct()
        return if (titulos.size == 1) {
            candidatos
        } else {
            emptyList()
        }
    }

    // AniList e Kitsu podem aparecer juntos para a
    // mesma obra. So responde quando todos os
    // cards do titulo concordam no total; nunca
    // escolhe um valor conflitante.
    private fun totalEpisodiosConfirmado(
        correspondentes: List<AiAnimeCard>,
    ): Int? = correspondentes.mapNotNull {
        it.episodesOrDetail
    }.distinct().singleOrNull()

    private fun textoTotalEpisodios(total: Int): String =
        if (total == 1) {
            "Tem 1 episódio no total!"
        } else {
            "Tem $total episódios no total!"
        }

    private fun cardsPublicosComTotal(
        cards: List<AiAnimeCard>,
    ): List<AiAnimeCard> = cards.filter {
        !it.gone && it.animeId == 0L &&
            ReiFontes.cardPublico(it) &&
            (it.episodesOrDetail ?: 0) > 0
    }

    /**
     * Resposta factual fechada a partir do card publico ja
     * anexado/enriquecido. AniList e Kitsu sao fontes validas:
     * Kitsu nao possui aniListId, por isso a origem e identificada
     * pelo marcador de fonte no detail. Nao consulta rede nem espera.
     * Fato UNICO: multi, opiniao ou outro pedido junto
     * retorna null e a resposta completa fica de pe
     * (nunca troca o texto inteiro so pelo total).
     */
    fun respostaEpisodiosConfirmados(
        pergunta: String,
        cards: List<AiAnimeCard>,
    ): String? {
        if (!perguntaTotalEpisodios(pergunta)) return null
        if (segmentarTodas(pergunta).size >= 2) return null
        if (perguntaDeOpiniao(pergunta)) return null
        // Formas de opiniao fora do atalho tambem
        // barram o fato unico.
        val q = norm(pergunta)
        if (listOf(
                "vale indicar", "compensa comecar",
                "devo assistir", "devo ver",
            ).any { it in q }
        ) return null
        if (temOutroPedido(q)) return null
        val correspondentes = cardsDoTituloUnico(
            cardsPublicosComTotal(cards),
            norm(pergunta),
            exigirExplicito = false,
        )
        if (correspondentes.isEmpty()) return null
        val total = totalEpisodiosConfirmado(
            correspondentes,
        ) ?: return null
        return textoTotalEpisodios(total)
    }

    // Nucleo da opiniao pelo card: genero/nota
    // confirmados, sem inventar personagem/sinopse.
    // Sem genero e sem nota = null (quem chama
    // mantem a resposta completa, nunca so fato).
    private fun opiniaoDoCard(
        pergunta: String,
        card: AiAnimeCard,
    ): String? {
        // Sentido exato da pergunta (Rei,
        // print 10964): "vale a pena" so
        // se perguntaram isso; "e bom"
        // abre "E bom, sim"; compensa abre
        // "Compensa, sim"; acha/presta sem
        // template forcado (modelo
        // responde).
        val q = norm(pergunta)
        val abertura = when {
            "vale a pena" in q ||
                "vale assistir" in q ||
                "vale ver" in q -> "Vale a pena, sim"
            "compensa" in q -> "Compensa, sim"
            "e boa" in q || "eh boa" in q ->
                "É boa, sim"
            "e bom" in q || "eh bom" in q ->
                "É bom, sim"
            else -> return null
        }
        val generos = card.genres.take(2)
            .map { ReiExportFixB.generosPt(listOf(it)) }
            .filter { it.isNotBlank() }
        val nota = Regex("""([0-9]+[,.][0-9]+)""")
            .find(card.scoreLabel.orEmpty())
            ?.groupValues?.get(1)
        if (generos.isNotEmpty()) {
            val lista = when (generos.size) {
                1 -> generos.single()
                else -> generos.joinToString(" e ")
            }
            // Nota confirmada do card entra na
            // segunda frase (Your Lie 8.6):
            // opiniao 2 frases, sem inventar
            // personagem/sinopse.
            return if (nota != null) {
                "$abertura, se você " +
                    "curte $lista. A nota no " +
                    "catálogo é $nota, então é " +
                    "bem avaliado pra quem " +
                    "gosta do tema."
            } else {
                "$abertura, se você " +
                    "curte $lista. É uma boa " +
                    "pedida pra quem gosta " +
                    "desse tema."
            }
        }
        return nota?.let {
            "$abertura, se o " +
                "tema te interessa. A nota " +
                "no catálogo é $it, então é " +
                "bem avaliado por quem " +
                "assistiu."
        }
    }

    // Exclusoes da opiniao simples: preferencia/
    // restricao e outro pedido ficam no fluxo
    // normal. No combinado, "episodio" nao barra
    // (e justamente o segundo pedido); o resto
    // continua barrando igual.
    private fun opiniaoBarrada(
        q: String,
        permitirEpisodio: Boolean,
    ): Boolean {
        val exclusoes = listOf(
            "nao gosto", "nao quero", "nao curto",
            "sem romance", "sem violencia",
            "sem gore", "sem ecchi", "sem harem",
            "sem terror", "evita", "prefiro",
            "gosto de", "personagem", "sinopse",
            "temporada", "onde assistir",
            "qual a nota", "por que", "porque",
            "mas ",
        ) + if (permitirEpisodio) {
            emptyList()
        } else {
            listOf("episodio")
        }
        return exclusoes.any { it in q }
    }

    /**
     * Resposta curta para uma opiniao simples quando o card ja traz
     * metadados publicos. Evita o modelo acrescentar personagens,
     * sinopse ou outros detalhes que nao foram pedidos. Nao faz rede.
     * Pedidos com preferencias/restricoes ou varias perguntas ficam
     * no fluxo normal para preservar contexto e raciocinio.
     */
    fun respostaOpiniaoConfirmada(
        pergunta: String,
        cards: List<AiAnimeCard>,
    ): String? {
        if (!perguntaDeOpiniao(pergunta)) return null
        if (segmentarTodas(pergunta).size >= 2) return null
        val q = norm(pergunta)
        if (opiniaoBarrada(q, permitirEpisodio = false)) {
            return null
        }
        val candidatos = cards.filter {
            !it.gone && it.animeId == 0L &&
                ReiFontes.cardPublico(it)
        }
        val correspondentes = cardsDoTituloUnico(
            candidatos, q, exigirExplicito = false,
        )
        return correspondentes.firstNotNullOfOrNull {
            opiniaoDoCard(pergunta, it)
        }
    }

    /**
     * Opiniao + total de episodios da MESMA obra
     * (build 10930: "e o Horimiya e bom? ele tem
     * quantos episodios?" respondia so o total,
     * com card/sugestoes da obra anterior).
     * Exige os dois pedidos, titulo explicito
     * unico casando com o card e genero/nota pra
     * opiniao; titulos diferentes, terceiro item
     * ou outro pedido = null (multi numerada e
     * resposta completa preservadas). Compoe
     * curto, 2-3 frases, sem rede.
     */
    fun respostaOpiniaoEEpisodiosConfirmados(
        pergunta: String,
        cards: List<AiAnimeCard>,
    ): String? {
        if (!perguntaDeOpiniao(pergunta)) return null
        if (!perguntaTotalEpisodios(pergunta)) return null
        val itens = segmentarTodas(pergunta)
        if (itens.size > 2) return null
        if (itens.size == 2 &&
            !(itens.any { perguntaDeOpiniao(it.texto) } &&
                itens.any {
                    perguntaTotalEpisodios(it.texto)
                })
        ) return null
        val q = norm(pergunta)
        if (opiniaoBarrada(q, permitirEpisodio = true)) {
            return null
        }
        if (temOutroPedido(q)) return null
        val correspondentes = cardsDoTituloUnico(
            cardsPublicosComTotal(cards), q,
            exigirExplicito = true,
        )
        if (correspondentes.isEmpty()) return null
        val total = totalEpisodiosConfirmado(
            correspondentes,
        ) ?: return null
        val opiniao = correspondentes
            .firstNotNullOfOrNull { opiniaoDoCard(pergunta, it) }
            ?: return null
        return opiniao + " " + textoTotalEpisodios(total)
    }

    /**
     * Sugestoes locais baseadas no historico recente. Remove
     * assuntos ja perguntados (inclusive formulacoes equivalentes)
     * antes de mostrar chips; nao faz pesquisa nem acessa rede.
     */
    fun sugestoesContextuais(
        pergunta: String,
        historico: List<ReiIaMessage>,
        cards: List<AiAnimeCard>,
        fallback: List<String>,
    ): List<String> {
        val perguntas = (historico.filter { it.fromUser }.takeLast(12)
            .map { norm(it.text) } + norm(pergunta))
            .filter { it.isNotBlank() }

        fun jaPerguntou(vararg termos: String): Boolean =
            perguntas.any { q -> termos.any { termo -> termo in q } }

        val onde = jaPerguntou(
            "onde assistir", "onde posso assistir", "onde ver",
            "onde passa", "em qual plataforma", "em que plataforma",
            "qual plataforma", "qual servico", "qual serviço",
            "onde eu vejo", "como assistir", "streaming",
            "disponivel em",
        )
        val parecido = jaPerguntou(
            "parecido", "parecida", "parecidos", "parecidas",
            "semelhante", "semelhantes", "similar",
        )
        val personagens = jaPerguntou(
            "personagem", "personagens", "elenco",
            "protagonista", "protagonistas",
        )
        val episodios = jaPerguntou(
            "episodio", "episodios", "quantos ep",
            "quanto ep", "quantas ep", "qnt ep",
            "quantos eps", "quanto eps", "qnt eps",
        )
        val historia = jaPerguntou(
            "me conta mais", "conta mais", "me fala sobre",
            "fala sobre", "me explica sobre", "me explica a historia",
            "sinopse", "historia", "enredo", "sobre o anime",
            "detalhes do anime", "o que acontece em",
        )
        val opiniao = jaPerguntou(
            "vale a pena", "vale assistir", "e bom", "eh bom",
            "e boa", "eh boa", "compensa", "presta",
            "o que acha", "o que voce acha", "o que vc acha",
            "devo assistir", "devo ver", "acha que devo",
            "melhor eu assistir", "melhor assistir",
        )

        val disponiveis = cards.filterNot { it.gone }
        val sugestoes = mutableListOf<String>()
        if (disponiveis.size == 1) {
            val titulo = disponiveis.single().title.trim()
            if (titulo.isNotBlank()) {
                if (!onde) sugestoes += "Onde assistir $titulo?"
                if (!parecido) sugestoes += "Animes parecidos com $titulo"
                if (!personagens) {
                    sugestoes += "Quem são os personagens principais de $titulo?"
                }
                if (!episodios) sugestoes += "Quantos episódios tem $titulo?"
                if (!historia) sugestoes += "Como é a história de $titulo?"
                if (!opiniao) sugestoes += "Vale a pena assistir $titulo?"
            }
            return sugestoes.distinct().take(3)
        }
        if (disponiveis.size > 1) {
            if (!onde) sugestoes += "Onde assistir ${disponiveis.first().title}?"
            if (!parecido) sugestoes += "Animes parecidos com esses"
            if (!episodios) sugestoes += "Quantos episódios tem ${disponiveis.first().title}?"
            return sugestoes.distinct().take(3)
        }

        // Sem cartao, conserva somente chips cujo assunto ainda
        // nao foi abordado; melhor nenhum chip do que repetir.
        return fallback.map { it.trim() }.filter { it.isNotBlank() }
            .filterNot { chip ->
                val c = norm(chip)
                (onde && (c.contains("onde assistir") || c.contains("onde ver"))) ||
                    (parecido && listOf("parecido", "semelhante", "similar", "mais opcoes").any { it in c }) ||
                    (personagens && listOf("personagem", "elenco", "protagonista").any { it in c }) ||
                    (episodios && listOf(
                        "episodio", "quantos ep",
                        "quanto ep", "qnt ep",
                    ).any { it in c }) ||
                    (historia && listOf("me conta mais", "conta mais", "sinopse", "historia", "enredo").any { it in c }) ||
                    (opiniao && listOf("vale a pena", "e bom", "compensa").any { it in c })
            }.distinct().take(3)
    }

    /**
     * Tira a clausula que cita fonte/pesquisa
     * paralela quando a fonte nao foi pedida,
     * sem apagar o conteudo da frase nem
     * esvaziar item com resposta.
     * Fonte pedida fica intacta. Limpa por
     * linha/bloco preservando as quebras e os
     * marcadores numerados (QA/Juiz
     * 2026-12-27): achatar tudo numa linha so
     * apagava os "3."-"8." da multi e os itens
     * viravam "Nao consegui" no completar.
     */
    fun limparFonteNaoPedida(
        texto: String,
        pergunta: String,
    ): String {
        if (pedeFonte(pergunta)) return texto
        val fontes =
            "(?:anilist|kitsu|wikipedia|wikidata)"
        fun citaFonte(frase: String): Boolean {
            val f = norm(frase)
            return "pesquisa paralela" in f ||
                Regex(
                    "\\b(segundo|de acordo com|" +
                        "pesquisei|achei|busquei|" +
                        "consultei|na fonte|" +
                        "fonte:)\\b[^.?!]{0,30}" +
                        "\\b(anilist|kitsu|" +
                        "wikipedia|wikidata)\\b",
                ).containsMatchIn(f)
        }
        // Tira SO a clausula/mencao da fonte e
        // guarda o resto da frase (QA/Juiz
        // bloqueante A): "Segundo o AniList,
        // Made in Abyss tem violencia pesada,
        // entao nao indico pra ela." e frase
        // unica do item; apagar a frase inteira
        // apagava o item e o completar punha
        // "Nao consegui" no lugar da resposta.
        fun semClausulaFonte(frase: String): String {
            var t = frase.trim()
            // Parentese "(fonte: AniList)".
            t = t.replace(
                Regex(
                    "(?i)\\s*\\(\\s*(?:fonte\\s*:" +
                        "\\s*)?$fontes\\b[^)]*\\)",
                ),
                "",
            )
            // Prefixo adjunto "Segundo o AniList, "
            // / "De acordo com o Kitsu: ".
            t = t.replace(
                Regex(
                    "(?i)^(segundo|de acordo com|" +
                        "conforme)\\s+(o\\s+|a\\s+)?" +
                        "$fontes\\b\\s*[,;:\\-–—]\\s*",
                ),
                "",
            )
            // "Pesquisa paralela no Kitsu achou X"
            // vira "X" (resgate de item unico).
            t = t.replace(
                Regex(
                    "(?i)^pesquisa paralela\\s+" +
                        "(no\\s+|na\\s+)?$fontes\\b" +
                        "\\s+(achou|trouxe|mostrou|" +
                        "indicou)\\s+",
                ),
                "",
            )
            // Prefixo de pesquisa "Pesquisei no
            // AniList e/que/: ...".
            t = t.replace(
                Regex(
                    "(?i)^(pesquisa paralela|" +
                        "pesquisei|achei|busquei|" +
                        "consultei|vi|olhei)\\s+" +
                        "(no\\s+|na\\s+|em\\s+|" +
                        "pelo\\s+|pela\\s+)?" +
                        "$fontes\\b\\s*" +
                        "(e\\s+|que\\s+|[,;:]\\s*)?",
                ),
                "",
            )
            // Adjunto no meio ", segundo o
            // AniList, " e no fim " segundo o
            // AniList.".
            t = t.replace(
                Regex(
                    "(?i),\\s*(segundo|de acordo " +
                        "com|conforme)\\s+" +
                        "(o\\s+|a\\s+)?$fontes\\b\\s*,",
                ),
                ",",
            )
            t = t.replace(
                Regex(
                    "(?i)\\s*,?\\s*(segundo|de " +
                        "acordo com|conforme)\\s+" +
                        "(o\\s+|a\\s+)?$fontes\\b" +
                        "\\s*(?=[.!?]|$)",
                ),
                "",
            )
            // Prefixo "Na fonte AniList, " /
            // "Fonte: AniList, ".
            t = t.replace(
                Regex(
                    "(?i)^(na\\s+fonte|fonte)\\s*:?" +
                        "\\s*$fontes\\b\\s*[,;:]\\s*",
                ),
                "",
            )
            // Ultimo recurso ("segundo os dados
            // do AniList, ..."): sai o trecho da
            // fonte, fica o conteudo.
            if (Regex("(?i)\\b$fontes\\b")
                    .containsMatchIn(t)
            ) {
                t = t.replace(
                    Regex(
                        "(?i)\\b(segundo|de acordo " +
                            "com|conforme|pesquisa " +
                            "paralela|pesquisei|" +
                            "achei|busquei|" +
                            "consultei)\\b" +
                            "[^.!?]{0,30}?" +
                            "\\b$fontes\\b\\s*[,;:]?\\s*",
                    ),
                    "",
                )
                t = t.replace(
                    Regex("(?i)\\b$fontes\\b"), "",
                )
            }
            t = t.replace(Regex("\\s+"), " ")
                .replace(
                    Regex("\\s+([,.;!?])"), "$1",
                )
                .replace(Regex("^[,;:]\\s*"), "")
                .trim()
            if (t.isNotEmpty() &&
                t.first().isLowerCase()
            ) {
                t = t.first().uppercaseChar() +
                    t.drop(1)
            }
            return t
        }
        fun palavras(frase: String): Int =
            frase.split(Regex("\\s+")).count {
                palavra ->
                palavra.any { it.isLetterOrDigit() }
            }
        // Marcador da linha ("2. ", "- 1. ",
        // "- ") fica fora da limpeza de frases:
        // "2." nao e frase e nao pode sumir.
        val marcadorLinha = Regex(
            "^\\s*(?:[-•]\\s*|\\*(?!\\*)\\s*)?" +
                "(?:\\d{1,2}[.)]\\s+)?",
        )
        val linhasLimpas = texto.lineSequence()
            .mapNotNull { linha ->
                if (linha.isBlank()) {
                    return@mapNotNull null
                }
                val prefixo = marcadorLinha
                    .find(linha)?.value.orEmpty()
                val resto = linha
                    .substring(prefixo.length)
                val frasesBrutas = resto.split(
                    Regex("(?<=[.!?])\\s+"),
                ).map { it.trim() }.filter {
                    it.isNotBlank()
                }
                val frases = mutableListOf<String>()
                for (frase in frasesBrutas) {
                    if (!citaFonte(frase)) {
                        frases += frase
                        continue
                    }
                    val sem = semClausulaFonte(frase)
                    val adjunto = Regex(
                        "(?i)(^|,\\s*)(segundo|de " +
                            "acordo com|conforme)\\b",
                    ).containsMatchIn(frase) ||
                        frase.contains("(")
                    // Conteudo de verdade fica sem a
                    // clausula da fonte; anuncio de
                    // pesquisa sem conteudo ("achou
                    // isso/outro titulo") sai quando
                    // a linha ja tem outra frase.
                    if (palavras(sem) >= 2 &&
                        (adjunto || palavras(sem) >= 3)
                    ) {
                        frases += sem
                    }
                }
                if (frases.isEmpty() &&
                    resto.isNotBlank()
                ) {
                    // Nunca esvaziar item/linha com
                    // conteudo: resgata o resto sem
                    // a mencao da fonte.
                    frases += frasesBrutas.map {
                        semClausulaFonte(it)
                    }.filter { it.isNotBlank() }
                        .ifEmpty {
                            listOf(resto.trim())
                        }
                }
                if (frases.isEmpty()) {
                    null
                } else {
                    prefixo.trim() +
                        (if (prefixo.isBlank()) {
                            ""
                        } else {
                            " "
                        }) +
                        frases.joinToString(" ")
                }
            }.toList()
        return if (linhasLimpas.isEmpty()) {
            texto
        } else {
            linhasLimpas.joinToString("\n")
        }
    }

    /** Item que pede lista/recomendacao: a
     * resposta dele e a lista de titulos com
     * motivo, nao 1-3 frases. Redacoes reais
     * (held-out QA/Juiz): "me passa 5...",
     * "quais 5 animes...?", "me da 5...". */
    fun pedeLista(texto: String): Boolean {
        val q = norm(texto)
        return Regex(
            "\\b(recomenda|recomende|indica|" +
                "indique|sugere|sugira|lista|" +
                "listar|top|quais)\\b",
        ).containsMatchIn(q) ||
            Regex(
                "\\bme\\s+(passa|passar|da|dar|" +
                    "manda|mandar|traz|trazer|" +
                    "mostra|mostrar)\\b",
            ).containsMatchIn(q) ||
            Regex("\\b(passa|manda)\\s+ai\\b")
                .containsMatchIn(q)
    }

    /** Quantidade pedida no item de lista
     * (digito ou extenso, 2-8); null sem
     * quantidade clara. Um/uma nao abre
     * sublista: quantidade 1 marcaria a
     * sublista completa no primeiro titulo e
     * o numero seguinte colidiria com o item
     * vizinho. */
    fun quantidadeLista(texto: String): Int? {
        val q = norm(texto)
        // Quantidade colada no pedido de lista
        // ("me passa 5") vence digito solto
        // anterior ("nota 8, me passa 5").
        Regex(
            "\\b(me\\s+(passa|passar|da|dar|" +
                "manda|mandar|traz|trazer|" +
                "mostra|mostrar)|recomenda|" +
                "recomende|indica|indique|" +
                "sugere|sugira|quais|top|lista)" +
                "\\b[^.?!]{0,20}\\b([2-8])\\b",
        ).find(q)?.let {
            return it.groupValues[3].toInt()
        }
        Regex("\\b([2-8])\\b").find(q)?.let {
            return it.groupValues[1].toInt()
        }
        val extensos = mapOf(
            "dois" to 2, "duas" to 2, "tres" to 3,
            "quatro" to 4, "cinco" to 5,
            "seis" to 6, "sete" to 7, "oito" to 8,
        )
        // Extenso que aparece primeiro no
        // pedido ("cinco, nao dois" e cinco).
        return extensos.entries.mapNotNull {
            (palavra, valor) ->
            Regex("\\b$palavra\\b").find(q)
                ?.let { it.range.first to valor }
        }.minByOrNull { it.first }?.second
    }

    /**
     * Confere a saida multi-numerada: reconstrói
     * na mesma ordem/numeros, item faltante/
     * falho vira aviso curto no numero dele
     * (nunca some nem vaza pro vizinho).
     * Sublista do item de recomendacao (1.-5.
     * titulos, com ou sem indentacao/bullet)
     * fica DENTRO do item dela: nao colide com
     * os numeros dos itens nem e cortada por
     * limite de frases (QA/Juiz 2026-12-27:
     * limitarFrases 3 apagava titulo 4-5 e a
     * explicacao de 6 frases do item 4).
     */
    fun completarNumeradas(
        resposta: String?,
        itens: List<ItemNumerado>,
        falhas: Map<Int, String> = emptyMap(),
    ): String {
        val texto = resposta.orEmpty()
        val numerosItens = itens.map {
            it.numero
        }.toSet()
        val itemPorNumero = itens.associateBy {
            it.numero
        }
        // Marcador no inicio da linha ou colado
        // depois de fim de frase (saida numa
        // linha so tambem segmenta).
        // Lista inline depois de dois-pontos
        // ("Indico: 1. Alfa... 2. Beta...")
        // tambem e sublista: sem o ":" no
        // lookbehind o titulo 1 nao contava e
        // o item seguinte (quantidade + 1)
        // era engolido como titulo da lista.
        val marcador = Regex(
            "(?m)(?:^|\\n)([ \\t]*)(\\d{1,2})[.)]" +
                "\\s+|(?<=[.!?:;])\\s+(\\d{1,2})[.)]" +
                "\\s+",
        )
        // Fronteiras de bloco top-level:
        // (numero, inicio do conteudo, inicio
        // do marcador). Numero -1 = trecho
        // descartado (item repetido).
        data class Fronteira(
            val numero: Int,
            val inicioConteudo: Int,
            val inicioMarcador: Int,
        )
        val fronteiras = mutableListOf<Fronteira>()
        val vistos = mutableSetOf<Int>()
        var atual: Int? = null
        var descartando = false
        var proximoSub: Int? = null
        var contaSub = 0
        fun proximoEsperado(): Int? {
            val indiceAtual = atual?.let { a ->
                itens.indexOfFirst {
                    it.numero == a
                }
            } ?: -1
            return itens.drop(indiceAtual + 1)
                .firstOrNull {
                    it.numero !in vistos
                }?.numero
        }
        for (m in marcador.findAll(texto)) {
            val indentado = m.groupValues[1]
                .length >= 2
            val numero = (m.groupValues[2]
                .ifBlank { m.groupValues[3] })
                .toInt()
            val itemAtual = atual?.let {
                itemPorNumero[it]
            }
            val quantidadeAtual = itemAtual
                ?.takeIf { pedeLista(it.texto) }
                ?.let { quantidadeLista(it.texto) }
            val subCompleta = quantidadeAtual
                ?.let { contaSub >= it } ?: false
            when {
                // Sublista indentada nunca e item.
                indentado && atual != null &&
                    !descartando -> {
                    proximoSub = numero + 1
                    contaSub++
                }
                // Proximo item esperado (ordem da
                // pergunta), com a sublista ja
                // completa ou sem sublista aberta.
                numero == proximoEsperado() &&
                    (proximoSub == null ||
                        numero != proximoSub ||
                        subCompleta) -> {
                    fronteiras += Fronteira(
                        numero, m.range.last + 1,
                        m.range.first,
                    )
                    vistos += numero
                    atual = numero
                    descartando = false
                    proximoSub = null
                    contaSub = 0
                }
                // Sequencia da sublista aberta
                // (1,2,3... dentro do item): fica
                // no bloco mesmo se o numero
                // coincide com item ja visto ou
                // ainda nao visto.
                atual != null && !descartando &&
                    proximoSub != null &&
                    numero == proximoSub -> {
                    proximoSub = numero + 1
                    contaSub++
                }
                // Item fora de ordem ou pulado:
                // numero da pergunta ainda nao
                // visto vira bloco dele.
                numero in numerosItens &&
                    numero !in vistos -> {
                    fronteiras += Fronteira(
                        numero, m.range.last + 1,
                        m.range.first,
                    )
                    vistos += numero
                    atual = numero
                    descartando = false
                    proximoSub = null
                    contaSub = 0
                }
                // Reinicio de sublista dentro do
                // item (1. de novo, ou numero
                // menor que o item atual): abre
                // a sequencia e fica no bloco.
                atual != null && !descartando &&
                    (numero == 1 ||
                        (itemAtual != null &&
                            pedeLista(itemAtual.texto))) -> {
                    proximoSub = numero + 1
                    contaSub = 1
                }
                // Item repetido pelo provedor: o
                // primeiro bloco fica, o trecho
                // repetido sai sem vazar.
                numero in numerosItens &&
                    numero in vistos -> {
                    fronteiras += Fronteira(
                        -1, m.range.last + 1,
                        m.range.first,
                    )
                    descartando = true
                    proximoSub = null
                    contaSub = 0
                }
                // Marcador estranho antes do
                // primeiro item: intro, ignora.
                else -> Unit
            }
        }
        val blocos = mutableMapOf<Int, String>()
        fronteiras.forEachIndexed { i, f ->
            if (f.numero < 0) return@forEachIndexed
            val fim = fronteiras.getOrNull(i + 1)
                ?.inicioMarcador ?: texto.length
            val bloco = texto.substring(
                f.inicioConteudo, fim,
            ).lineSequence().map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString("\n").trim()
            if (bloco.isNotBlank() &&
                f.numero !in blocos
            ) {
                blocos[f.numero] = bloco
            }
        }
        return itens.joinToString("\n") { item ->
            val bruto = blocos[item.numero]
            // Sem teto de 3 frases (bloqueante B
            // QA/Juiz + ordem do Reinan: regra
            // nao pode engessar modelo
            // inteligente): explicacao do item 4
            // precisa de 6 frases e lista inline
            // tem uma frase por titulo; cortar
            // em 3 apagava explicacao/titulo e
            // fazia o Rei parecer burro. O
            // tamanho total ja e limitado pelo
            // teto da multi (tokens/caracteres)
            // e pela instrucao curta natural;
            // curto ou grande conforme a
            // explicacao necessaria, mesmo sem
            // pedirem explicacao.
            val corpo = if (bruto.isNullOrBlank()) {
                falhas[item.numero]
                    ?: "Não consegui responder " +
                    "esse item agora."
            } else {
                bruto
            }
            "${item.numero}. $corpo"
        }
    }

    /**
     * Corta em no maximo [max] frases
     * completas, mas nunca apaga uma
     * resposta media valida (Grupo 2):
     * dentro do teto padrao de caracteres
     * o texto fica inteiro, mesmo com uma
     * frase a mais que [max].
     */
    fun limitarFrases(
        texto: String,
        max: Int,
    ): String {
        if (texto.trim().length <=
            TETO_CHARS_PADRAO
        ) return texto.trim()
        val frases = texto.split(
            Regex("(?<=[.!?])\\s+"),
        ).map { it.trim() }.filter {
            it.isNotBlank()
        }
        if (frases.size <= max) return texto.trim()
        return frases.take(max).joinToString(" ")
    }
}
