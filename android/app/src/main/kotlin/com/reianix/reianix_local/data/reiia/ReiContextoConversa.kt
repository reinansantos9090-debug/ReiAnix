package com.reianix.reianix_local.data.reiia

/**
 * Memoria/contexto de conversa pro cerebro
 * online (outra IA sem excecoes, 2026-12-27):
 * ultimas trocas truncadas + referencias
 * resolvidas (aquele anime, segunda opcao,
 * como falei antes), sem enviar historico
 * privado inteiro, biblioteca ou memorias.
 * Lista de permissao (QA 2026-12-27): so
 * fala de anime/recomendacao entra no
 * resumo; fala do Rei listando favoritos,
 * biblioteca ou memoria guardada nunca
 * entra nem resolve ordinal.
 */
object ReiContextoConversa {

    private val ordinais = mapOf(
        "primeira" to 1, "primeiro" to 1,
        "segunda" to 2, "segundo" to 2,
        "terceira" to 3, "terceiro" to 3,
        "quarta" to 4, "quarto" to 4,
        "quinta" to 5, "quinto" to 5,
        "sexta" to 6, "sexto" to 6,
        "setima" to 7, "setimo" to 7,
        "oitava" to 8, "oitavo" to 8,
    )

    fun referenciaOrdinal(pergunta: String): Int? {
        val q = ReiRespostaCurta.norm(pergunta)
        for ((palavra, n) in ordinais) {
            if (Regex(
                    "\\b$palavra\\s+" +
                        "(opcao|opcoes|anime|titulo|" +
                        "indicacao|recomendacao|um|uma)\\b",
                ).containsMatchIn(q)
            ) return n
        }
        return Regex(
            "\\bopcao\\s+(\\d{1,2})\\b",
        ).find(q)?.groupValues?.get(1)?.toIntOrNull()
    }

    /** Opcoes listadas na ultima fala do Rei
     * (numeradas ou com marcador), na ordem. */
    fun opcoesDaUltimaFala(
        historico: List<ReiIaMessage>,
    ): List<String> {
        val ultima = historico.asReversed()
            .firstOrNull { !it.fromUser }
            ?: return emptyList()
        // Ordinal nao resolve fala privada:
        // lista de favoritos/biblioteca/memoria
        // nao vira opcao pro provedor.
        if (!falaPermitida(ultima)) {
            return emptyList()
        }
        val cardsPublicos = ultima.cards
            .filter { cardPublico(it) }
        val cards = if (
            cardsPublicos.size ==
            ultima.cards.size
        ) {
            ultima.cards.map { it.title }
        } else {
            cardsPublicos.map { it.title }
        }
            .filter { it.isNotBlank() }
        if (cards.size >= 2) return cards
        return ultima.text.lineSequence()
            .map { it.trim() }
            .mapNotNull { linha ->
                Regex(
                    "^(?:\\d{1,2}[.)]|[-•*])\\s+(.+)$",
                ).find(linha)?.groupValues?.get(1)
            }
            .map {
                it.replace("**", "")
                    .substringBefore(" — ")
                    .substringBefore(" - ")
                    .substringBefore(":")
                    .trim()
            }
            .filter { it.isNotBlank() }
            .take(8)
            .toList()
    }

    private fun cardPublico(
        card: AiAnimeCard,
    ): Boolean = ReiFontes.cardPublico(card)

    /**
     * Ultima fala do Rei pro provedor (QA
     * 10829): so entra se passar na mesma
     * allowlist do resumo. Lista de
     * favoritos/biblioteca/memoria guardada
     * nunca sai, nem como "sua ultima fala
     * foi". Sem fala permitida, null (nao
     * volta pra fala antiga).
     */
    fun ultimaFalaPermitida(
        historico: List<ReiIaMessage>,
    ): String? {
        val ultima = historico.asReversed()
            .firstOrNull { !it.fromUser }
            ?: return null
        val t = ReiRespostaCurta.norm(ultima.text)
        if (t.isBlank()) return null
        // Lista privada nunca sai: favoritos,
        // biblioteca com titulos, memoria
        // guardada, historico/progresso ou card
        // local da biblioteca na fala.
        if (ultima.cards.any {
                it.animeId > 0 && !cardPublico(it)
            }
        ) return null
        if (Regex(
                "\\b(favoritos?|memoria|" +
                    "guardad[oa]s?|historico|" +
                    "progresso|onde parei|" +
                    "estava assistindo|" +
                    "tava assistindo|minha lista|" +
                    "minha colecao|meus animes|" +
                    "meu nome|minha idade|" +
                    "minha irma|meu irmao|" +
                    "minha mae|meu pai|moro em)\\b",
            ).containsMatchIn(t) ||
            Regex(
                "biblioteca (tem|com)|" +
                    "tem na (sua )?biblioteca|" +
                    "na sua biblioteca tem",
            ).containsMatchIn(t)
        ) return null
        // Fala de anime/recomendacao (allowlist)
        // ou fala generica sem conteudo privado
        // (capacidade/ajuda) pode explicar.
        return ultima.text.trim()
            .takeIf { it.isNotBlank() }
    }

    /**
     * Titulo em foco pro provedor (QA 10829):
     * foco vindo de card privado
     * (biblioteca/favoritos) ou de fala
     * privada nao sai. So sai titulo que ja
     * apareceu em fala permitida ou em card
     * publico da ferramenta deste turno.
     */
    fun tituloFocoPermitido(
        historico: List<ReiIaMessage>,
        titulo: String?,
        cardsFerramenta: List<AiAnimeCard> =
            emptyList(),
    ): String? {
        val limpo = titulo?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val alvo = ReiRespostaCurta.norm(limpo)
        // Foco de card privado da ferramenta
        // (biblioteca/favoritos) nao sai.
        if (cardsFerramenta.any {
                ReiRespostaCurta.norm(it.title) ==
                    alvo && !cardPublico(it)
            }
        ) return null
        if (cardsFerramenta.any {
                cardPublico(it) &&
                    ReiRespostaCurta.norm(
                        it.title,
                    ) == alvo
            }
        ) return limpo
        // Titulo que so apareceu em fala privada
        // (lista de favoritos/biblioteca/
        // memoria) nao sai; titulo de conversa
        // publica ou sem rastro privado sai.
        val soPrivado = historico.any { msg ->
            !msg.fromUser &&
                !falaPermitida(msg) && (
                alvo in ReiRespostaCurta.norm(
                    msg.text,
                ) || msg.cards.any {
                    ReiRespostaCurta.norm(
                        it.title,
                    ) == alvo
                }
                )
        } && historico.none { msg ->
            falaPermitida(msg) && (
                alvo in ReiRespostaCurta.norm(
                    msg.text,
                ) || msg.cards.any {
                    cardPublico(it) &&
                        ReiRespostaCurta.norm(
                            it.title,
                        ) == alvo
                }
                )
        }
        return limpo.takeIf { !soPrivado }
    }

    private val marcadorPrivado = Regex(
        "\\b(favoritos?|biblioteca|historico|" +
            "memoria|guardad[oa]s?|salv[oa]s?|" +
            "minha lista|minha colecao|" +
            "meus animes|meu progresso|" +
            "onde parei|onde eu parei|" +
            "estava assistindo|tava assistindo|" +
            "voce lembra|o que voce lembra|" +
            "fato salvo|fatos salvos|" +
            "na sua lista|ja esta na|" +
            "minha irma|meu irmao|minha mae|" +
            "meu pai|minha familia|moro em|" +
            "meu nome|minha idade|" +
            "meu aniversario|minha casa|" +
            "meu endereco)\\b",
    )

    private val vocabAnime = Regex(
        "\\b(anime|animes|recomenda\\w*|" +
            "indica\\w*|sugere|sugestao|" +
            "romance|comedia|drama|terror|" +
            "fantasia|aventura|ficcao|" +
            "esporte|musica|misterio|" +
            "suspense|shounen|shoujo|seinen|" +
            "josei|isekai|mecha|slice of life|" +
            "episodios?|temporadas?|manga|" +
            "protagonista|personagens?|" +
            "sinopse|estudio|dublad\\w*|" +
            "assistir|vale a pena|opcao|" +
            "opcoes|generos?|titulo|obra|" +
            "anilist|kitsu|nota do|nota da|" +
            "nota de)\\b",
    )

    /**
     * Lista de permissao: a fala so entra no
     * resumo online se for de anime ou
     * recomendacao E nao tiver marcador
     * privado (favoritos/biblioteca/memoria
     * guardada/historico/dado pessoal), nem
     * card local da biblioteca. Fala generica
     * ou pessoal fica no aparelho.
     */
    fun falaPermitida(
        mensagem: ReiIaMessage,
    ): Boolean {
        val t = ReiRespostaCurta.norm(
            mensagem.text,
        )
        if (t.isBlank()) return false
        if (ReiFontes.rotaPrivada(t)) return false
        if (marcadorPrivado.containsMatchIn(t)) {
            return false
        }
        if (mensagem.cards.any {
                it.animeId > 0 && !cardPublico(it)
            }
        ) return false
        if (vocabAnime.containsMatchIn(t)) {
            return true
        }
        // Lista de cards publicos do Rei e
        // recomendacao mesmo sem a palavra.
        return !mensagem.fromUser &&
            mensagem.cards.size >= 2 &&
            mensagem.cards.all { cardPublico(it) }
    }

    /**
     * Resumo minimo: ultimas 3 trocas (ate 6
     * falas, truncadas), opcao ordinal resolvida
     * quando a pergunta usa referencia, e a
     * instrucao de nao repetir pergunta ja
     * respondida. Vazio sem historico util.
     */
    fun resumoMinimo(
        historico: List<ReiIaMessage>,
        perguntaAtual: String,
        focoTitulo: String?,
    ): String {
        val uteis = historico
            .filter { it.text.isNotBlank() }
            .filter { falaPermitida(it) }
            .takeLast(6)
        if (uteis.isEmpty()) return ""
        val partes = mutableListOf<String>()
        val ordinal = referenciaOrdinal(perguntaAtual)
        if (ordinal != null) {
            val opcoes = opcoesDaUltimaFala(historico)
            opcoes.getOrNull(ordinal - 1)?.let {
                partes += "A opcao $ordinal citada " +
                    "e: $it."
            }
            if (opcoes.size >= 2) {
                partes += "Opcoes ja mostradas, " +
                    "na ordem: " +
                    opcoes.joinToString("; ") + "."
            }
        }
        val q = ReiRespostaCurta.norm(perguntaAtual)
        if (!focoTitulo.isNullOrBlank() &&
            Regex(
                "\\b(aquele|aquela|esse|essa|ele|ela|dele|dela)\\b",
            ).containsMatchIn(q)
        ) {
            partes += "Aquele/esse anime e " +
                "$focoTitulo."
        }
        partes += "Ultimas trocas da conversa " +
            "(resumo, use como memoria e nao " +
            "repita pergunta ja respondida):"
        for (m in uteis) {
            val quem = if (m.fromUser) {
                "Pessoa"
            } else {
                "Rei"
            }
            partes += "$quem: " +
                m.text.replace(
                    Regex("\\s+"), " ",
                ).trim().take(280)
        }
        return partes.joinToString(" ")
            .take(2200)
    }
}
