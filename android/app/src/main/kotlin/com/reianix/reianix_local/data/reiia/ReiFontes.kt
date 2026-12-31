package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy

/**
 * Regras puras de fonte do Rei online (rodada 2,
 * bloqueantes B3/B4/B5/B6): fonte unica pedida,
 * exclusao por fonte, quando Wikipedia/Wikidata
 * precisa entrar, termo da wiki, pesquisa externa
 * de anime e rota privada. Recebe a pergunta ja
 * normalizada (sem acento, minuscula) do cerebro
 * e nao toca rede nem estado: testavel na JVM.
 *
 * Ordem do Reinan (2026-12-27, outra IA sem
 * excecoes): AniList e Kitsu complementares,
 * AniList com prioridade e card/capa principal,
 * fallback AniList->Kitsu (e vice-versa quando
 * fizer sentido) sem Kitsu travar/atrasar o
 * AniList; Wikipedia/Wikidata quando precisar
 * ou pedidas; fonte exclusiva pedida ("so X")
 * e respeitada sem fallback nenhum.
 */
object ReiFontes {

    enum class FonteUnica {
        ANILIST, KITSU, WIKIPEDIA, WIKIDATA,
    }

    private fun norm(q: String): String = q
        .replace("wikimedia", "wikipedia")
        .replace("wiki midia", "wikipedia")
        .replace("wiki pedia", "wikipedia")
        .replace("wiki data", "wikidata")

    private fun contem(
        q: String,
        vararg partes: String,
    ): Boolean = partes.any { it in q }

    private val fontesPorNome = listOf(
        "anilist" to FonteUnica.ANILIST,
        "kitsu" to FonteUnica.KITSU,
        "wikipedia" to FonteUnica.WIKIPEDIA,
        "wikidata" to FonteUnica.WIKIDATA,
    )

    /**
     * Fonte unica pedida em todas as formas (B4):
     * "so anilist", "so pelo kitsu", "usa so o
     * anilist", "somente pelo kitsu", "apenas na
     * wikipedia", "so quero do kitsu", "kitsu
     * somente". "Nao so anilist" nao restringe.
     */
    private fun ocorrenciasFonteUnica(
        qBruta: String,
    ): List<Pair<Int, FonteUnica>> {
        val q = norm(qBruta)
        val padroes = listOf(
            Regex(
                """\b(so|somente|apenas|""" +
                    """exclusivamente|unicamente)""" +
                    """\s+(?:quero\s+|usa\s+|""" +
                    """usar\s+|usando\s+|""" +
                    """pesquisa\s+|pesquisar\s+|""" +
                    """busca\s+|buscar\s+|""" +
                    """recomenda\s+|recomendar\s+)?""" +
                    """(?:pelo|pela|no|na|do|da|o|a|""" +
                    """em|com|via)?""" +
                    """\s*(anilist|kitsu|wikipedia|wikidata)\b""",
            ),
            Regex(
                """\b(?:usa|usar|pesquisa|pesquisar|""" +
                    """busca|buscar|procura|procurar|""" +
                    """recomenda|recomendar|quero)\s+""" +
                    """(so|somente|apenas)\s+""" +
                    """(?:pelo|pela|no|na|do|da|o|a|em)?""" +
                    """\s*(anilist|kitsu|wikipedia|wikidata)\b""",
            ),
            Regex(
                """\b(anilist|kitsu|wikipedia|wikidata)""" +
                    """\s+(somente|apenas|""" +
                    """exclusivamente|unicamente)\b""",
            ),
        )
        val achadas = mutableListOf<Pair<Int, FonteUnica>>()
        for (padrao in padroes) {
            for (m in padrao.findAll(q)) {
                // Negacao com janela maior (rodada 3):
                // "nao quero so anilist", "sem ser so
                // kitsu", "nao e apenas kitsu" nao
                // restringem. A janela e a clausula
                // antes do match (depois da ultima
                // virgula/ponto), ate 32 chars: "nao
                // quero romance, so anilist" continua
                // restringindo porque a negacao ficou
                // na clausula anterior.
                val antesBruto = q.substring(
                    maxOf(0, m.range.first - 32),
                    m.range.first,
                )
                val antes = antesBruto
                    .substringAfterLast(',')
                    .substringAfterLast(';')
                    .substringAfterLast('.')
                if (Regex(
                        """\b(nao|nunca|sem ser|""" +
                            """nada de ser)\b""",
                    ).containsMatchIn(antes)
                ) continue
                // Grupo da fonte: no padrao posposto
                // ("kitsu somente"/"anilist apenas")
                // a fonte e o PRIMEIRO grupo, nao o
                // ultimo (rodada 3, juiz 1).
                val nome = m.groupValues.firstOrNull {
                    it in fontesPorNome.map { f ->
                        f.first
                    }
                } ?: continue
                val fonte = fontesPorNome
                    .firstOrNull { it.first == nome }
                    ?.second ?: continue
                achadas += m.range.first to fonte
            }
        }
        return achadas.sortedBy { it.first }
            .distinctBy { it.second }
    }

    /**
     * Todas as fontes exclusivas distintas pedidas,
     * na ordem em que foram ditas. Multi com "so
     * Wikipedia" num item e "so Wikidata" noutro tem
     * as duas aqui — nenhuma pode vazar pros itens
     * neutros como se fosse ordem global.
     */
    fun fontesUnicas(
        qBruta: String,
    ): Set<FonteUnica> = ocorrenciasFonteUnica(qBruta)
        .map { it.second }
        .toSet()

    fun fonteUnica(qBruta: String): FonteUnica? =
        fontesUnicas(qBruta).firstOrNull()


    /**
     * Identidade real do card (QA 10829): card
     * AniList nunca traz "Fonte: AniList" no
     * detail (traz aniListId e, quando tem,
     * "Sinopse do AniList"); filtrar so pelo
     * texto deixava card AniList passar em
     * "sem AniList"/"so Kitsu". Card Kitsu traz
     * "Fonte: Kitsu"/"Source: Kitsu".
     */
    fun cardEhAniList(card: AiAnimeCard): Boolean =
        (card.aniListId ?: 0) > 0 ||
            card.detail?.contains(
                "Fonte: AniList", true,
            ) == true ||
            card.detail?.contains(
                "Source: AniList", true,
            ) == true ||
            card.detail?.contains(
                "Sinopse do AniList", true,
            ) == true ||
            card.detail?.contains(
                "AniList synopsis", true,
            ) == true

    fun cardEhKitsu(card: AiAnimeCard): Boolean =
        card.detail?.contains(
            "Fonte: Kitsu", true,
        ) == true ||
            card.detail?.contains(
                "Source: Kitsu", true,
            ) == true ||
            card.detail?.contains(
                "Sinopse do Kitsu", true,
            ) == true ||
            card.detail?.contains(
                "Kitsu synopsis", true,
            ) == true

    /** Card publico de fonte externa (nunca
     * card local da biblioteca/favoritos). */
    fun cardPublico(card: AiAnimeCard): Boolean =
        cardEhAniList(card) || cardEhKitsu(card)

    /**
     * Gate unico do Shikimori (QA B1): ele so
     * entra no enrich pos-publicacao, nunca
     * no caminho critico de busca/recomendacao
     * do gateway. Fonte exclusiva pedida
     * ("so AniList/Kitsu/Wikipedia/Wikidata"),
     * "sem Kitsu" (fonte complementar barrada
     * pelo nome nao ganha outra por tras) ou
     * "sem shikimori" dito pelo nome barra;
     * sem ordem, a capa dele e so mais um
     * degrau da cadeia, nunca fonte de busca.
     * Recebe a pergunta ja normalizada, igual
     * as outras regras deste arquivo.
     */
    fun shikimoriPermitido(qBruta: String): Boolean {
        val q = norm(qBruta)
        if (fonteUnica(q) != null) return false
        if (excluida(q, FonteUnica.KITSU)) {
            return false
        }
        return !contem(
            q,
            "sem shikimori", "sem o shikimori",
            "nada de shikimori",
            "nao quero shikimori",
            "nao usa shikimori",
            "nao usar shikimori",
            "sem usar shikimori",
        )
    }

    /**
     * Card que pode ganhar capa do Shikimori
     * no enrich: externo de verdade (AniList
     * pelo id ou Kitsu pelo detail), nunca
     * card local da biblioteca/favoritos
     * (animeId > 0 nao dispara busca externa
     * nova), nunca gone e nunca card sem
     * fonte identificavel (ex.: forum) e
     * nunca card adulto bloqueado (QA B2:
     * enrich nao devolve capa a quem a
     * politica de arte adulta barrou). A
     * fonte exclusiva nao fica gravada no
     * card: quem chama combina isto com
     * [shikimoriPermitido] da pergunta do
     * turno; historico sem pergunta nao
     * chama (padrao desligado no enrich).
     */
    fun cardExternoParaShikimori(
        card: AiAnimeCard,
    ): Boolean =
        !card.gone && card.animeId == 0L &&
            cardPublico(card) &&
            !ReiAnixAdultArtworkPolicy
                .blocked(card.genres)

    /**
     * Wikipedia/Wikidata por item da multi
     * (QA 10829): "so Wikipedia"/"sem
     * Wikipedia" ditos em qualquer item valem
     * pros itens sem fonte propria, igual
     * AniList/Kitsu. Item com fonte exclusiva
     * propria manda nele.
     */
    /** Item ja traz ordem de fonte propria? */
    private fun mencionaOrdemFonte(
        q: String,
    ): Boolean = fontesUnicas(q).isNotEmpty() ||
        listOf(
            FonteUnica.ANILIST, FonteUnica.KITSU,
            FonteUnica.WIKIPEDIA, FonteUnica.WIKIDATA,
        ).any { excluida(q, it) }

    /**
     * Exclusao por item sem vazar: a do proprio item
     * sempre vale; a da mensagem toda so propaga
     * pro item sem ordem nenhuma. Item com ordem
     * propria ("sem Wikidata") nao herda a exclusao
     * dita em outro item ("sem Wikipedia").
     */
    private fun excluidaItem(
        item: String,
        mensagemToda: String,
        fonte: FonteUnica,
    ): Boolean = excluida(item, fonte) ||
        (!mencionaOrdemFonte(item) &&
            excluida(mensagemToda, fonte))

    fun wikipediaPermitidaItem(
        item: String,
        mensagemToda: String,
    ): Boolean {
        val unica = fonteUnicaItem(
            item, mensagemToda,
        )
        if (unica != null &&
            unica != FonteUnica.WIKIPEDIA
        ) return false
        return !excluidaItem(
            item, mensagemToda,
            FonteUnica.WIKIPEDIA,
        )
    }

    fun wikidataPermitidaItem(
        item: String,
        mensagemToda: String,
    ): Boolean {
        val unica = fonteUnicaItem(
            item, mensagemToda,
        )
        if (unica != null &&
            unica != FonteUnica.WIKIDATA
        ) return false
        return !excluidaItem(
            item, mensagemToda,
            FonteUnica.WIKIDATA,
        )
    }

    /**
     * Sufixo de fonte propagado pro item da
     * multi sem ordem propria: so quando a
     * mensagem tem UMA exclusiva distinta
     * (ordem global). Com exclusivas distintas
     * por item, nada vaza pro item neutro.
     */
    fun sufixoFonteItem(
        item: String,
        mensagemToda: String,
    ): String {
        if (mencionaOrdemFonte(item)) return ""
        return when (fonteUnicaItem(
            item, mensagemToda,
        )) {
            FonteUnica.ANILIST -> " so do AniList"
            FonteUnica.KITSU -> " so do Kitsu"
            FonteUnica.WIKIPEDIA ->
                " so da Wikipedia"
            FonteUnica.WIKIDATA ->
                " so do Wikidata"
            null -> buildString {
                if (excluida(
                        mensagemToda,
                        FonteUnica.ANILIST,
                    )
                ) append(" sem AniList")
                if (excluida(
                        mensagemToda,
                        FonteUnica.KITSU,
                    )
                ) append(" sem Kitsu")
                // Wikipedia/Wikidata pelo gate
                // por item (QA 10834): exclusao
                // composta ("sem Wikipedia nem
                // Wikidata") propaga as duas pro
                // item neutro.
                if (!wikipediaPermitidaItem(
                        item, mensagemToda,
                    )
                ) append(" sem Wikipedia")
                if (!wikidataPermitidaItem(
                        item, mensagemToda,
                    )
                ) append(" sem Wikidata")
            }
        }
    }

    /** Fallback Kitsu permitido: so bloqueia
     * fonte exclusiva de outra fonte ou Kitsu
     * excluido pelo nome. */
    fun fallbackKitsuPermitido(qBruta: String): Boolean {
        val unica = fonteUnica(qBruta)
        return (unica == null ||
            unica == FonteUnica.KITSU) &&
            !excluida(qBruta, FonteUnica.KITSU)
    }

    /** Fallback AniList permitido (vice-versa):
     * so bloqueia fonte exclusiva de outra fonte
     * ou AniList excluido pelo nome. */
    fun fallbackAniListPermitido(qBruta: String): Boolean {
        val unica = fonteUnica(qBruta)
        return (unica == null ||
            unica == FonteUnica.ANILIST) &&
            !excluida(qBruta, FonteUnica.ANILIST)
    }

    /**
     * Gate de fallback por item da multi
     * (QA 2026-12-27): fonte exclusiva ou
     * exclusao dita em qualquer item propaga
     * pros itens sem fonte propria; item com
     * fonte exclusiva propria manda nele.
     */
    /**
     * Fonte exclusiva do item sem vazar entre
     * itens da multi: exclusiva propria manda;
     * item com ordem propria nao herda a de
     * outro item; exclusiva da mensagem so
     * propaga quando e UMA distinta (ordem
     * global). Duas exclusivas distintas na
     * mensagem = ordens por item, item neutro
     * fica sem exclusiva em vez de herdar a
     * primeira que aparece.
     */
    fun fonteUnicaItem(
        item: String,
        mensagemToda: String,
    ): FonteUnica? {
        val proprias = fontesUnicas(item)
        if (proprias.size == 1) {
            return proprias.first()
        }
        if (proprias.size > 1) return null
        if (mencionaOrdemFonte(item)) return null
        val globais = fontesUnicas(mensagemToda)
        if (globais.size != 1) return null
        return globais.first()
    }

    fun fallbackKitsuPermitidoItem(
        item: String,
        mensagemToda: String,
    ): Boolean {
        val unica = fonteUnicaItem(
            item, mensagemToda,
        )
        return (unica == null ||
            unica == FonteUnica.KITSU) &&
            !excluidaItem(
                item, mensagemToda,
                FonteUnica.KITSU,
            )
    }

    fun fallbackAniListPermitidoItem(
        item: String,
        mensagemToda: String,
    ): Boolean {
        val unica = fonteUnicaItem(
            item, mensagemToda,
        )
        return (unica == null ||
            unica == FonteUnica.ANILIST) &&
            !excluidaItem(
                item, mensagemToda,
                FonteUnica.ANILIST,
            )
    }

    /** Fonte excluida pelo nome (B3/B4): "sem
     * wikipedia" exclui so a Wikipedia, Wikidata
     * continua podendo entrar, e vice-versa. */
    fun excluida(
        qBruta: String,
        fonte: FonteUnica,
    ): Boolean {
        val q = norm(qBruta)
        val nome = fontesPorNome
            .first { it.second == fonte }.first
        if (contem(
                q,
                "sem $nome", "sem o $nome",
                "sem a $nome", "nada de $nome",
                "nao quero $nome", "nao quero o $nome",
                "nao quero a $nome",
                "nao pesquisa no $nome",
                "nao pesquisar no $nome",
                "nao pesquisa na $nome",
                "nao pesquisar na $nome",
                "sem pesquisar no $nome",
                "sem pesquisar na $nome",
                "nao recomenda do $nome",
                "nao recomenda da $nome",
                "nao busca no $nome",
                "nao busca na $nome",
                "nao usa $nome", "nao usar $nome",
                "nao usa o $nome", "nao usa a $nome",
                "sem usar $nome", "sem usar o $nome",
                "sem usar a $nome",
                "nao quero usar $nome",
                "nao quero usar o $nome",
                "nao quero usar a $nome",
                "nunca usa $nome", "nunca usar $nome",
                "$nome nao quero",
            )
        ) return true
        // Exclusao composta estrutural (QA
        // 10834/10837 B4): operador de
        // exclusao vale pra lista inteira de
        // fontes ligadas por nem/e/ou/
        // virgula/barra ou adjacencia do
        // norm sem pontuacao — "sem
        // Wikipedia nem de Wikidata", "sem
        // Wikipedia/Wikidata" (norm: "sem
        // wikipedia wikidata"), "tira
        // Wikipedia e Wikidata", "nem
        // AniList nem Kitsu". Fonte depois
        // de outro verbo nao entra na lista
        // ("sem Wikipedia, recomenda pelo
        // Wikidata" so exclui a Wikipedia:
        // "recomenda" quebra a lista).
        val fontes = "(?:anilist|kitsu|" +
            "wikipedia|wikidata)"
        val prep = "(?:o|a|os|as|no|na|" +
            "do|da|de|pelo|pela)"
        val listaFontes = prep + "?\\s*" +
            fontes + "(?:\\s*(?:,|/|nem|e|" +
            "ou)?\\s*(?:sem\\s+)?" + prep +
            "?\\s*" + fontes + ")*"
        val preposta = Regex(
            "\\b(?:sem(?: usar| pesquisar|" +
                " buscar)?|nada de|nao quero" +
                "(?: usar)?|nao usa|nao usar|" +
                "nunca usa|nunca usar|nao " +
                "pesquisa(?:r)?|nao busca" +
                "(?:r)?|nao recomenda|nem|" +
                "exclui|excluir|dispensa|" +
                "dispensar|evita|evitar|" +
                "ignora|ignorar|tira|tirar|" +
                "remove|remover|retira|" +
                "retirar)\\s+" + listaFontes +
                "\\b",
        )
        if (preposta.findAll(q).any { m ->
                Regex("\\b$nome\\b")
                    .containsMatchIn(m.value)
            }
        ) return true
        // Posposta (QA 10837 B4): lista de
        // fontes + "nao" no fim ou "nao
        // quero/usa" — "Wikipedia e
        // Wikidata nao" exclui as duas.
        // Fato ("Wikidata nao e a
        // Wikipedia") nao exclui.
        val posposta = Regex(
            "\\b" + listaFontes +
                "\\s+(?:nao(?: (?:quero|usa|" +
                "usar|pesquisa|busca|" +
                "precisa|obrigado|valeu))?|" +
                // QA 10839 B4: "Wikipedia e
                // Wikidata nem pensar".
                "nem pensar(?: nisso)?|" +
                "de jeito nenhum|nem a pau)" +
                "\\s*(?:$|[,.!?])",
        )
        return posposta.findAll(q).any { m ->
            Regex("\\b$nome\\b")
                .containsMatchIn(m.value)
        }
    }

    /**
     * "o que e bom/boa/melhor/legal pra/para
     * assistir" e pedido de recomendacao, nao
     * definicao enciclopedica (B3). Os portoes
     * antigos de "o que e ..." consultam isto
     * para nao pesquisar o termo na wiki.
     */
    fun recomendacaoAssistir(qBruta: String): Boolean =
        Regex(
            """\bo que e (?:bom|boa|melhor|legal)""" +
                """ (?:pra|para) assistir\b""",
        ).containsMatchIn(norm(qBruta))

    /**
     * Wikipedia/Wikidata so quando precisar (B3):
     * pedida pelo nome, definicao, autor/criador,
     * data ou fato geral — inclusive as formas
     * "autor do manga", "em que ano saiu", "explica
     * isekai" e "quem fez". Recomendacao comum e
     * "o que e bom pra assistir" nao disparam.
     * Identidade do Rei/ReiAnix nao e fato
     * enciclopedico. Exclusao de uma wiki nao mata
     * a outra; as duas excluidas mata as duas.
     */
    fun precisaWikipedia(qBruta: String): Boolean {
        val q = norm(qBruta)
        val unicas = fontesUnicas(q)
        if (unicas.any {
                it == FonteUnica.WIKIPEDIA ||
                    it == FonteUnica.WIKIDATA
            }
        ) return true
        if (unicas.isNotEmpty()) return false
        if (excluida(q, FonteUnica.WIKIPEDIA) &&
            excluida(q, FonteUnica.WIKIDATA)
        ) return false
        if (contem(
                q,
                "quem criou voce", "quem te criou",
                "quem fez voce", "quem e voce",
                "o que e voce", "o que e o reianix",
                "o que e esse anime",
                "o que e essa anime",
                "o que voce consegue",
            )
        ) return false
        if (("wikipedia" in q &&
                !excluida(q, FonteUnica.WIKIPEDIA)) ||
            ("wikidata" in q &&
                !excluida(q, FonteUnica.WIKIDATA))
        ) return true
        // Fato de titulo (rodada 3, juiz 3):
        // protagonista/personagem/estudio/nota/
        // sinopse/episodios/genero sao fato
        // AniList/Kitsu, nao enciclopedia — mesmo
        // com "quem e" na frente ("quem e o
        // protagonista de frieren"). Autor/criador
        // continua wiki (nao entra nesta lista).
        if (contem(
                q,
                "protagonista", "personagem",
                "personagens", "estudio",
                "qual a nota", "nota de", "nota do",
                "nota da", "sinopse",
                "quantos episodios",
                "quantas temporadas",
                "generos de", "genero de",
                "generos do", "genero do",
                "dublador", "dubladora",
                "comunidade", "review", "forum",
            ) && !contem(
                q, "autor", "autora", "criador",
                "criadora", "mangaka",
            )
        ) return false
        // "o que e bom/boa/melhor pra assistir" e
        // pedido de recomendacao, nao definicao.
        val semRecomendacao = q.replace(
            Regex(
                """o que e (bom|boa|melhor|legal)""" +
                    """ (pra|para) assistir""",
            ),
            "recomenda",
        )
        if (contem(
                semRecomendacao,
                "o que e ", "o que significa",
                "o que quer dizer", "significado de",
                "significado do", "significado da",
                "qual o significado",
                "definicao de", "definicao do",
                "definicao da", "quem e ", "quem foi ",
                "quem criou", "quem fez",
                "quem escreveu", "quem desenhou",
                "quem ilustrou", "autor de",
                "autor do", "autor da", "autora de",
                "autora do", "autora da",
                "criador de", "criador do",
                "criador da", "criadora de",
                "mangaka de", "mangaka do",
                "data de lancamento",
                "data de estreia", "ano de lancamento",
                "ano de estreia", "ano que saiu",
                "ano que lancou", "ano que estreou",
                "quando foi criado",
                "quando foi criada", "quando lancou",
                "quando foi lancado",
                "quando foi lancada",
                "quando estreou", "quando saiu",
                "em que ano saiu", "em que ano lancou",
                "em que ano estreou",
                "em que ano foi criado",
                "em que ano foi criada",
                "em que ano foi lancado",
                "em que ano foi lancada",
                "que ano saiu", "que ano lancou",
                "historia de", "historia do",
                "historia da", "fato geral",
            )
        ) return true
        // "explica isekai" / "me explica o que e
        // isekai": definicao pedida sem "o que e".
        // "explica porque/esse anime/isso" nao.
        val explica = Regex(
            """\b(?:me )?explica(?:r)?\s+""" +
                """(?:o que e\s+)?(.+)$""",
        ).find(semRecomendacao)
            ?.groupValues?.get(1)?.trim()
        if (!explica.isNullOrBlank() &&
            !contem(
                explica,
                "porque", "por que", "esse anime",
                "essa anime", "isso", "ele", "ela",
                "voce", "sua resposta",
            ) && explica.split(" ").size <= 6
        ) return true
        return false
    }

    private fun limparTermo(
        termo: String?,
        focoTitulo: String?,
    ): String? {
        var t = termo?.trim().orEmpty()
        // Corta clausula seguinte e pedido de fonte.
        t = t.split(
            Regex(
                """\s+e (?:me |recomenda|indica|""" +
                    """sugere|tambem)\b""",
            ),
        ).first().trim()
        t = t.replace(
            Regex(
                """\s+(?:so|somente|apenas)\s+""" +
                    """(?:pelo|pela|no|na|do|da|o|a)?""" +
                    """\s*(?:anilist|kitsu|wikipedia|""" +
                    """wikidata)$""",
            ),
            "",
        ).trim()
        // Sufixo de exclusao/fonte posposta nao e
        // parte do termo: "frieren sem kitsu",
        // "frieren kitsu somente".
        t = t.replace(
            Regex(
                """\s+(?:sem|nada de)\s+""" +
                    """(?:o |a )?(?:anilist|kitsu|""" +
                    """wikipedia|wikidata)""" +
                    """(?:\s*(?:,|nem|e|ou)\s*""" +
                    """(?:sem\s+)?(?:o |a )?""" +
                    """(?:anilist|kitsu|wikipedia|""" +
                    """wikidata))*$""",
            ),
            "",
        ).trim()
        t = t.replace(
            Regex(
                """\s+(?:anilist|kitsu|wikipedia|""" +
                    """wikidata)\s+(?:somente|apenas)$""",
            ),
            "",
        ).trim()
        t = t.replace(
            Regex(
                """\s+(?:no|na|do|da|pelo|pela)""" +
                    """\s+(?:anilist|kitsu|wikipedia|""" +
                    """wikidata)$""",
            ),
            "",
        ).trim()
        t = t.removeSuffix("pra mim")
            .removeSuffix("para mim").trim()
        t = t.removePrefix("um ").removePrefix("uma ")
            .removePrefix("o ").removePrefix("a ")
            .trim()
        if (contem(
                t, "desse", "dessa", "nesse", "nessa",
            )
        ) {
            return focoTitulo?.trim()
                ?.takeIf { it.isNotBlank() }
        }
        if (t.length < 2 ||
            t.split(" ").size > 8 ||
            contem(
                t,
                "esse anime", "essa anime", "esse manga",
                "esse", "essa", "ele", "ela", "isso",
                "voce", "reianix",
            ) && t.split(" ").size <= 2
        ) {
            return focoTitulo?.trim()
                ?.takeIf { it.isNotBlank() }
        }
        return t
    }

    /**
     * Termo da wiki (B3): o termo explicito da
     * pergunta vence o titulo em foco; autor/data
     * extraem a obra ("autor do manga de berserk"
     * -> berserk, "em que ano saiu frieren" ->
     * frieren). Sem termo explicito nem foco,
     * null: wiki nao pesquisa genero nem a
     * pergunta inteira no escuro.
     */
    fun termoWiki(
        qBruta: String,
        focoTitulo: String?,
    ): String? {
        val q = norm(qBruta)
        val padroes = listOf(
            Regex(
                """^(?:pesquisa|procura|busca) (.+?)""" +
                    """ (?:na|no) (?:wikipedia|wikidata)$""",
            ),
            Regex(
                """(?:na|no) (?:wikipedia|wikidata)""" +
                    """ (?:sobre |o que e |quem e |""" +
                    """quem foi )?(.+)$""",
            ),
            Regex(
                """(?:o que diz|que diz) (?:a|o)""" +
                    """ (?:wikipedia|wikidata)""" +
                    """ (?:sobre|de|do|da) (.+)$""",
            ),
            // Significado/definicao (rodada 3):
            // "qual o significado de isekai".
            Regex(
                """(?:significado|definicao)""" +
                    """ (?:de|do|da) (?:um |uma |o |a )?""" +
                    """(.+)$""",
            ),
            Regex(
                """o que (?:significa|quer dizer)""" +
                    """ (?:um |uma |o |a )?(.+)$""",
            ),
            // Historia da obra (rodada 3):
            // "qual a historia de frieren",
            // "historia do anime frieren".
            Regex(
                """historia (?:de|do|da)""" +
                    """ (?:o |a )?(?:anime |manga )?""" +
                    """(.+)$""",
            ),
            // Ano/data de lancamento (rodada 3):
            // "qual o ano de lancamento de
            // frieren", "ano que saiu frieren".
            Regex(
                """(?:ano|data) de""" +
                    """ (?:lancamento|estreia)""" +
                    """ (?:de|do|da) (?:o |a )?(.+)$""",
            ),
            Regex(
                """ano que (?:saiu|lancou|estreou)""" +
                    """ (?:o |a )?(.+)$""",
            ),
            Regex(
                """(?:autor|autora|criador|criadora|""" +
                    """mangaka)(?: do manga| da obra)?""" +
                    """ (?:de|do|da) (.+)$""",
            ),
            Regex(
                """em que ano (?:saiu|lancou|estreou|""" +
                    """foi criado|foi criada|""" +
                    """foi lancado|foi lancada)""" +
                    """ (?:o |a )?(.+)$""",
            ),
            Regex(
                """quando (?:saiu|lancou|estreou|""" +
                    """foi criado|foi criada|""" +
                    """foi lancado|foi lancada)""" +
                    """ (?:o |a )?(.+)$""",
            ),
            Regex(
                """quem (?:fez|criou|escreveu|""" +
                    """desenhou|ilustrou)""" +
                    """ (?:o |a )?(.+)$""",
            ),
            Regex(
                """(?:o que e|que e|quem foi|quem e)""" +
                    """ (?:um |uma |o |a )?(.+)$""",
            ),
            Regex(
                """\b(?:me )?explica(?:r)?\s+""" +
                    """(?:o que e\s+)?""" +
                    """(?:um |uma |o |a )?(.+)$""",
            ),
        )
        for (padrao in padroes) {
            val termo = padrao.find(q)
                ?.groupValues?.get(1)
                ?.removePrefix("sobre ")?.trim()
            if (!termo.isNullOrBlank()) {
                return limparTermo(termo, focoTitulo)
            }
        }
        return focoTitulo?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    /**
     * Rota privada (B6): memoria, biblioteca,
     * favoritos, historico, progresso e contagens
     * do aparelho. Nessas rotas texto de ferramenta
     * e ultima fala nunca vao ao provedor.
     */
    fun rotaPrivada(qBruta: String): Boolean {
        val q = norm(qBruta)
        // A exclusao do que ja foi assistido e filtro de descoberta,
        // exceto quando a pessoa pediu explicitamente a propria biblioteca.
        val pedidoDeRecomendacao = contem(
            q, "recomenda", "recomendar", "indica",
            "indicar", "sugere", "sugerir",
        )
        val excluiAssistidos = contem(
            q, "que eu nao tenha", "que nao tenha",
            "nada que eu ja assisti", "nada que eu ja vi",
            "que eu nao assisti", "que eu nao vi",
        )
        val foraDaBiblioteca = contem(
            q, "de fora da biblioteca", "fora da biblioteca",
            "fora da minha biblioteca",
        )
        val bibliotecaPedida = contem(
            q, "da biblioteca", "na biblioteca",
            "minha biblioteca",
        ) && !foraDaBiblioteca
        if (pedidoDeRecomendacao && excluiAssistidos &&
            !bibliotecaPedida
        ) return false
        // Sabe-tudo (2026-12-29): perfil, cenas,
        // conquistas, acompanhamento, ajustes e
        // poderes aprovados sao dado/acao do
        // aparelho: a pergunta nem sai, igual
        // biblioteca/historico ja eram.
        if (ReiSabeTudo.categoriaDadoUsuario(
                qBruta,
            ) != null ||
            ReiSabeTudo.pedidoPersonalizacao(
                qBruta,
            ) != null ||
            ReiSabeTudo.pedidoNomePerfil(
                qBruta,
            ) != null ||
            ReiSabeTudo.pedidoMarcarAssistido(
                qBruta,
            ) != null
        ) return true
        // "Fora da (minha) biblioteca" e pedido
        // externo, nao rota privada: o "minha"
        // ali nao sequestra a recomendacao.
        if (contem(
                q, "de fora da biblioteca",
                "fora da biblioteca",
                "fora da minha biblioteca",
            ) && !contem(
                q, "meus favoritos",
                "meu historico",
                "meu anime favorito",
                "minha obra favorita",
            )
        ) return false
        // "historico" exato e o gatilho local de
        // onde parou (isWatchingQuestion); solto
        // em frase ("anime historico romance")
        // continua genero externo, abaixo.
        if (q.trim() == "historico") return true
        // "historico"/"favoritos" soltos NAO sao
        // rota privada (rodada 3, QA): "anime
        // historico romance" e genero externo.
        // Privado e o historico/favoritos DA
        // pessoa, com possessivo ou contexto do
        // aparelho.
        return contem(
            q,
            "minha biblioteca", "da biblioteca",
            "na biblioteca", "minha colecao",
            "minha lista", "meus favoritos",
            "meu favorito", "meus favorito",
            "meus animes favoritos",
            // Rodada 4 (QA): gatilho local de
            // favorito singular da biblioteca;
            // sem isto caia no provedor.
            "meu anime favorito",
            "minha obra favorita",
            "minhas colecoes", "quais colecoes",
            "lista de favoritos",
            "nos favoritos", "dos favoritos",
            "favoritos da biblioteca",
            "quais favoritos eu", "quais favoritos",
            "mostra favoritos",
            "mostrar favoritos",
            "quantos favoritos",
            "meu historico",
            "historico de assistidos",
            "historico do app",
            "historico de reproducao",
            "historico inteiro",
            "historico completo",
            "mostra o historico",
            "mostrar o historico",
            "mostra historico", "ver historico",
            "no historico do app",
            "ultimos assistidos",
            "o que eu assisti", "o que assisti",
            "assisti recentemente",
            "ultimo que assisti",
            "onde parei", "onde eu parei",
            "onde eu tava", "onde eu estava",
            "o que eu estava assistindo",
            "estava assistindo", "tava assistindo",
            "o que estou assistindo",
            "quais eu estou assistindo",
            "o que eu tava vendo",
            "o que eu estava vendo",
            "continuar assistindo",
            "continuo de onde", "continuar de onde",
            "retomar de onde", "voltar a assistir",
            "como continuo",
            "como faco pra continuar",
            "como faco para continuar",
            "em que episodio", "qual episodio eu",
            "episodio que eu parei",
            "parei mesmo", "eu parei",
            "quantos animes eu tenho",
            "quantos eu tenho", "meu progresso",
            "meu acervo", "meus animes",
            "guarda que", "lembra que",
            "salva que", "esquece que", "apaga o fato",
            "guarda isso", "lembra disso",
            "salva isso", "guarda pra mim",
            "guarda para mim", "memoriza",
            "anota que", "nao esquece que",
            "o que voce lembra", "o que vc lembra",
            "minha preferencia", "na sua memoria",
            "na tua memoria", "suas memorias",
            "minhas memorias", "memoria salva",
            "fatos salvos", "o que eu te falei",
            "meu nome", "minha bio", "meu perfil",
            "meu avatar", "minha moldura",
            "meu wallpaper", "cenas favoritas",
            "minhas cenas", "minhas conquistas",
            "meu nivel", "meu xp", "meus trofeus",
            "listas de acompanhamento",
            "meu tempo assistido",
            "horas assistidas",
            "minhas estatisticas",
            "idioma atual", "rei online esta",
            "meus ajustes",
            "minhas configuracoes",
        )
    }

    /**
     * Pesquisa externa de anime (B5): recomendacao,
     * fato de titulo ou comunidade. Biblioteca,
     * memoria, ajuda local do app e definicao pura
     * nao sao: extra do Kitsu nao entra nelas.
     */
    fun pesquisaExternaAnime(qBruta: String): Boolean {
        val q = norm(qBruta)
        if (rotaPrivada(q)) return false
        if (contem(
                q,
                "como adiciono", "como adicionar",
                "como coloco", "como importo",
                "como configuro", "onde fica",
                "configuracao do app",
                "apagar um anime da biblioteca",
                "remover da biblioteca",
                "baixar episodio", "adicionar uma pasta",
                "quem criou voce", "quem e voce",
                "o que voce consegue",
            )
        ) return false
        return contem(
            q,
            "recomenda", "recomendar", "indica",
            "indicar", "sugere", "sugerir",
            "quero um anime", "quero uma anime",
            "quero ver um anime", "algo pra assistir",
            "algo para assistir", "anime de",
            "animes de", "nota de", "nota do",
            "nota da", "qual a nota", "sinopse",
            "quantos episodios", "quantas temporadas",
            "generos de", "genero de", "vale a pena",
            "vale apena", "compensa assistir",
            "me fala sobre", "fala sobre",
            "voce conhece", "conhece o anime",
            "conhece esse anime", "comunidade",
            "review", "reviews", "forum", "feed",
            "parecido com", "parecida com",
            "estilo de", "quando sai", "quando lanca",
            "ja saiu", "foi lancado", "protagonista de",
            "protagonista do", "protagonista da",
            "quem e o protagonista",
            "personagem chamado", "personagens de",
            "personagens do", "qual o estudio",
            "estudio de", "estudio do", "estudio da",
            "anime historico", "animes historicos",
            "pesquisa no anilist", "pesquisa no kitsu",
            "busca no anilist", "busca no kitsu",
            "procura no anilist", "procura no kitsu",
        )
    }

    /**
     * Titulo explicito de fato/comunidade
     * (rodada 3, juiz 2/QA): extra sem genero
     * so entra com titulo extraido da pergunta
     * ("nota de frieren", "comunidade de
     * frieren", "frieren vale a pena",
     * "protagonista de frieren"); sem genero e
     * sem titulo, extra nao entra (nada de
     * trending no escuro). Genero solto nao e
     * titulo: quem chama confere genero antes.
     */
    fun tituloFato(qBruta: String): String? {
        val q = norm(qBruta)
        val padroes = listOf(
            Regex(
                """(?:nota|sinopse|generos|genero|""" +
                    """protagonista|personagens|""" +
                    """estudio|comunidade|reviews|""" +
                    """review|forum|feed)""" +
                    """ (?:de|do|da) (?:o |a )?(.+)$""",
            ),
            Regex(
                """quantos episodios (?:tem |de |do |""" +
                    """da )?(?:o |a )?(.+)$""",
            ),
            Regex(
                """quantas temporadas (?:tem |de |""" +
                    """do |da )?(?:o |a )?(.+)$""",
            ),
            Regex(
                """(?:me fala|fala|me diz) sobre""" +
                    """ (?:o |a )?(.+)$""",
            ),
            Regex(
                """(?:parecido|parecida|estilo)""" +
                    """ (?:com|de) (?:o |a )?(.+)$""",
            ),
            Regex(
                """(?:pesquisa|procura|busca)(?:r)?""" +
                    """ (?:no (?:anilist|kitsu) )?""" +
                    """(?:sobre |um anime chamado |""" +
                    """o anime )?(.+)$""",
            ),
            Regex(
                """^(.+?) (?:vale a pena|vale apena|""" +
                    """compensa assistir|e bom mesmo)""",
            ),
            Regex(
                """(?:vale a pena|vale apena)""" +
                    """ (?:assistir )?(?:o |a )?(.+)$""",
            ),
        )
        for (padrao in padroes) {
            val bruto = padrao.find(q)
                ?.groupValues?.get(1)?.trim()
                ?: continue
            val titulo = limparTermo(bruto, null)
                ?: continue
            if (titulo.length < 3 ||
                titulo.split(" ").size > 10 ||
                contem(
                    titulo,
                    "recomenda", "indica", "sugere",
                    "um anime", "uma anime",
                ) || contem(
                    titulo,
                    "esse anime", "essa anime",
                    "esse", "essa", "ele", "ela",
                    "isso", "voce", "comunidade",
                ) && titulo.split(" ").size <= 3
            ) continue
            return titulo
        }
        return null
    }

    /**
     * Detail do card sem status de biblioteca
     * (rodada 3, Rei/QA): "Ja esta na sua
     * biblioteca"/"Fora da sua biblioteca"/
     * "Already in your library" e progresso
     * pessoal nunca vao no resumo ao provedor,
     * nem em card publico de rota privada. O
     * resto do detail (episodios/formato/fonte)
     * fica.
     */
    fun detalheSemBiblioteca(
        detail: String?,
    ): String? {
        val bruto = detail?.trim().orEmpty()
        if (bruto.isBlank()) return null
        val limpo = bruto.lineSequence()
            .map { linha ->
                linha.split("·", "•", "|")
                    .map { it.trim() }
                    .filter { parte ->
                        val p = parte.lowercase()
                        "biblioteca" !in p &&
                            "your library" !in p &&
                            "na sua lista" !in p &&
                            !p.startsWith("seu status") &&
                            !p.startsWith("progresso") &&
                            !Regex(
                                """^ep\.?\s*\d+\s*/""",
                            ).containsMatchIn(p)
                    }
                    .joinToString(" · ")
            }
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .trim()
        return limpo.takeIf { it.isNotBlank() }
    }
}
