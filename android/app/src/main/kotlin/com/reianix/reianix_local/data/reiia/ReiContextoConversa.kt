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
        if (ultima.cards.any {
                it.animeId > 0 && !cardPublico(it)
            }
        ) return null
        // Allowlist de verdade (QA 10834): a
        // fala so sai com prova publica —
        // (a) fala de anime/recomendacao sem
        // marcador privado nem fato pessoal
        // ("voce terminou X e deu nota 9",
        // "guardei aqui na conversa: ...",
        // "sua biblioteca: X e Y" nunca saem,
        // mesmo com vocabulario de anime), ou
        // (b) capacidade/ajuda generica segura.
        // Qualquer outra fala fica no aparelho:
        // sem prova publica, null.
        val publica = (
            falaPermitida(ultima) &&
                !fatoPessoal.containsMatchIn(t)
            ) || capacidadeSegura(t)
        if (!publica) return null
        return ultima.text.trim()
            .takeIf { it.isNotBlank() }
    }

    /** Fato pessoal da pessoa (QA 10834):
     * progresso, nota dada, gosto, memoria
     * guardada ou posse — veto sobre a fala
     * de anime, que sozinha nao prova que a
     * fala e publica. */
    private val fatoPessoal = Regex(
        "\\b(guardei|anotei|salvei|lembrei|" +
            "registrei|memorizei|aqui na conversa|" +
            "na nossa conversa|voce (terminou|" +
            "assistiu|viu|deu|gosta|prefere|" +
            "adora|odeia|queria|pediu|falou|" +
            "disse|mencionou|comentou|esta no|" +
            "ta no|parou|mora|tem))\\b|" +
            "\\b(seu|sua|seus|suas) (anime|" +
            "biblioteca|lista|colecao|favorito|" +
            "favoritos|historico|progresso|" +
            "nome|idade|nota|avaliacao|" +
            "preferido|preferida)\\b|" +
            "\\bdeu nota\\b|\\bnota que voce\\b",
    )

    /** Capacidade/ajuda generica segura
     * (QA 10834): identidade, saudacao com
     * oferta de ajuda e lista do que o Rei
     * consegue — sem fato da pessoa, sem
     * marcador privado e sem card local. */
    private fun capacidadeSegura(t: String): Boolean {
        // Capacidade generica pode citar
        // biblioteca/favoritos pelo nome; o
        // que nunca entra e fato da pessoa
        // (progresso, nota dada, memoria
        // guardada, nome/idade) na mesma fala.
        if (Regex(
                "\\b(guardei|anotei|salvei|" +
                    "lembrei|aqui na conversa|" +
                    "voce (terminou|assistiu|viu|" +
                    "deu|gosta|prefere|mora))\\b|" +
                    "\\bdeu nota\\b|" +
                    "\\b(seu nome|sua idade)\\b",
            ).containsMatchIn(t)
        ) return false
        return Regex(
            "\\b(consigo|posso) (te )?" +
                "(ajudar|recomendar|indicar|" +
                "sugerir|pesquisar|buscar|" +
                "explicar|mostrar|falar|contar|" +
                "ler|ver|consultar|acessar|" +
                "preparar)\\b|" +
                "\\beu (ajudo|recomendo|indico|" +
                "pesquiso|explico|leio|vejo|" +
                "consulto|acesso)\\b|" +
                "\\bsou o rei\\b|" +
                "\\bcriado pela equipe\\b|" +
                "^(oi|ola|claro|entendido|beleza)" +
                "\\b[^.?!]{0,40}\\b(ajudar|ajuda|" +
                "anime|recomenda\\w*)\\b",
        ).containsMatchIn(t)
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
        // Allowlist de verdade (QA 10834):
        // sem prova publica no historico, o
        // foco nao sai — foco privado sem
        // rastro (biblioteca/favoritos/
        // memoria) fica no aparelho. Prova:
        // titulo em fala permitida do Rei, em
        // card publico do historico, ou dito
        // pela pessoa em pedido de anime sem
        // posse privada ("Witch Hat Atelier
        // minha irma queria assistir vale
        // apena?" prova o titulo, nao a irma).
        val provaPublica = historico.any { msg ->
            val texto = ReiRespostaCurta.norm(
                msg.text,
            )
            val citado = alvo in texto ||
                msg.cards.any {
                    ReiRespostaCurta.norm(
                        it.title,
                    ) == alvo
                }
            if (!citado) {
                false
            } else if (msg.cards.any {
                    cardPublico(it) &&
                        ReiRespostaCurta.norm(
                            it.title,
                        ) == alvo
                }
            ) {
                true
            } else if (!msg.fromUser) {
                falaPermitida(msg) &&
                    !fatoPessoal.containsMatchIn(
                        texto,
                    )
            } else {
                vocabAnime.containsMatchIn(texto) &&
                    !marcadorPosse.containsMatchIn(
                        texto,
                    ) &&
                    !ReiFontes.rotaPrivada(texto)
            }
        }
        return limpo.takeIf { provaPublica }
    }

    /** Posse privada do titulo (QA 10834):
     * favoritos/biblioteca/memoria/progresso
     * da pessoa. Parente citado num pedido
     * de anime nao e posse do titulo. */
    private val marcadorPosse = Regex(
        "\\b(favoritos?|biblioteca|historico|" +
            "memoria|guardad[oa]s?|guardei|" +
            "minha lista|minha colecao|" +
            "meus animes|meu progresso|" +
            "onde parei|onde eu parei|" +
            "estava assistindo|tava assistindo|" +
            "na sua lista|ja esta na)\\b",
    )

    private val marcadorPrivado = Regex(
        "\\b(favoritos?|biblioteca|historico|" +
            "memoria|guardad[oa]s?|guardei|anotei|" +
            "salvei|lembrei|registrei|memorizei|" +
            "aqui na conversa|salv[oa]s?|" +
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
        // Fato pessoal nao entra nem com
        // vocabulario de anime (QA 10834):
        // "voce terminou o anime X ontem".
        if (fatoPessoal.containsMatchIn(t)) {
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
