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

    /**
     * Corta no meio preservando cabeca e
     * cauda (o fim costuma trazer a
     * restricao/foco, ex. "so pelo kitsu",
     * "sem spoiler"), com marcador e teto
     * respeitado.
     */
    fun truncarCabecaCauda(
        texto: String,
        teto: Int,
    ): String {
        if (teto <= 0) return ""
        if (texto.length <= teto) return texto
        val marcador = " … "
        if (teto <= marcador.length) {
            return texto.take(teto)
        }
        val disponivel = teto - marcador.length
        val cabeca = disponivel * 3 / 5
        val cauda = disponivel - cabeca
        return texto.take(cabeca).trimEnd() +
            marcador +
            texto.takeLast(cauda).trimStart()
    }

    /**
     * Restricao ou correcao da pessoa entra
     * no resumo mesmo sem vocabulario de
     * anime ("nao quero nada triste", "sem
     * spoiler", "na verdade prefiro o
     * outro"), mas os vetos de privacidade
     * existentes continuam valendo: rota
     * privada, marcador privado, fato
     * pessoal e card local vetam a fala.
     */
    fun restricaoOuCorrecaoPermitida(
        mensagem: ReiIaMessage,
    ): Boolean {
        if (!mensagem.fromUser) return false
        val t = ReiRespostaCurta.norm(
            mensagem.text,
        )
        if (t.isBlank()) return false
        if (ReiFontes.rotaPrivada(t)) return false
        if (marcadorPrivado.containsMatchIn(t)) {
            return false
        }
        if (fatoPessoal.containsMatchIn(t)) {
            return false
        }
        if (mensagem.cards.any {
                it.animeId > 0 && !cardPublico(it)
            }
        ) return false
        return Regex(
            "\\b(nao (quero|gosto|curto|curti|" +
                "gostei|gostou|quer|gosta|curte|" +
                "indica|recomenda|manda|coloca|" +
                "traz|era|e esse)|esse nao|" +
                "sem \\w+|nada de|nenhum|nenhuma|" +
                "nunca|jamais|evita\\w*|prefiro|" +
                "na verdade|quis dizer|corrige|" +
                "correcao|mudou de ideia|" +
                "agora (quero|prefiro|nao))\\b",
        ).containsMatchIn(t)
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
            ) || capacidadeSegura(t, ultima.text)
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
            "na nossa conversa|sei que voce|" +
            "lembro que voce)\\b|" +
            "\\bvoce (mais )?(terminou|acabou|" +
            "assistiu|viu|maratonou|deu|gosta|" +
            "prefere|adora|odeia|ama|curte|" +
            "queria|pediu|falou|disse|mencionou|" +
            "comentou|esta no|ta no|parou|mora|" +
            "tem|avaliou|favoritou|salvou|" +
            "guardou|leu|comecou|dropou|" +
            "abandonou)\\b|" +
            "\\b(seu|sua|seus|suas) (anime|" +
            "biblioteca|lista|colecao|favorito|" +
            "favoritos|historico|progresso|" +
            "nome|idade|nota|avaliacao|" +
            "preferido|preferida|genero|" +
            "aniversario|endereco|casa)\\b|" +
            "\\bdeu nota\\b|\\bnota que voce\\b|" +
            "\\bsua nota (foi|e)\\b|" +
            "\\b(anime|obra|titulo) que voce\\b|" +
            "\\bo que voce (mais )?(ama|adora|" +
            "odeia|gosta|prefere|curte)\\b|" +
            // Progresso pessoal (QA 10839 B1):
            // "continua parado no episodio 5
            // desde ontem, quer retomar",
            // "parei no episodio 5 de X" nunca
            // saem (fala/foco/resumo).
            "\\b(parei|parou|parando|retomar|" +
            "retomando|retoma)\\b|" +
            "\\b(continua|segue|ficou|esta|ta|" +
            "tava|estava) (parad[oa]|no " +
            "episodio \\d+|na temporada " +
            "\\d+)\\b|" +
            "\\bparad[oa] (no|na|em|desde|nesse|" +
            "neste)\\b|" +
            "\\bepisodio \\d+ desde (ontem|" +
            "anteontem|semana)\\b|" +
            "\\b(assisti|vi|cheguei) ate (o )?" +
            "episodio \\d+\\b|" +
            "\\bcontinuar (de onde|assistindo)\\b",
    )

    /** Capacidade/ajuda generica segura
     * (QA 10834): identidade, saudacao com
     * oferta de ajuda e lista do que o Rei
     * consegue — sem fato da pessoa, sem
     * marcador privado e sem card local. */
    private fun capacidadeSegura(
        t: String,
        original: String,
    ): Boolean {
        // Estrutural (QA 10837 B1): capacidade
        // so sai se a FALA INTEIRA for
        // capacidade/identidade generica.
        // Fato pessoal em qualquer clausula
        // nega a fala toda ("Consigo
        // recomendar anime. Seu anime
        // preferido e X e voce odeia Y",
        // "Eu recomendo: sua biblioteca tem
        // X", "Posso te ajudar a escolher:
        // X e o anime que voce acabou ontem
        // e sua nota foi 9" nunca saem).
        // Posse generica como objeto da
        // capacidade ("eu leio sua
        // biblioteca local", "consigo ver
        // seus favoritos") nao e fato: sem
        // valor/titulo junto, sai. Com
        // valor ("sua biblioteca tem X")
        // o vocabulario generico abaixo
        // nega a clausula.
        val tSemPosseGenerica = t.replace(
            Regex(
                "\\b(seu|sua|seus|suas) " +
                    "(biblioteca|favoritos|" +
                    "lista|historico|colecao)" +
                    "( local)?\\b",
            ),
            "biblioteca",
        )
        if (fatoPessoal.containsMatchIn(
                tSemPosseGenerica,
            )
        ) {
            return false
        }
        // Nome proprio fora da identidade/
        // fontes e titulo pessoal ou de obra:
        // capacidade generica nao cita obra.
        val propriosOk = setOf(
            "rei", "reinan", "reianix",
            "anilist", "kitsu", "wikipedia",
            "wikidata",
        )
        val palavras = original
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotBlank() }
        for ((i, palavra) in
            palavras.withIndex()) {
            val normPalavra =
                ReiRespostaCurta.norm(palavra)
            if (i > 0 &&
                palavra.first().isUpperCase() &&
                normPalavra !in propriosOk
            ) return false
        }
        // Cada clausula so com vocabulario
        // generico de capacidade/anime e com
        // marcador de capacidade, identidade
        // ou saudacao acompanhada. Token fora
        // da lista (titulo, fato, dado da
        // pessoa) nega a fala inteira: sem
        // prova de capacidade pura, nao sai.
        val generico = setOf(
            "eu", "voce", "te", "me", "se",
            "seu", "sua", "seus", "suas",
            "a", "o", "as", "os", "um", "uma",
            "uns", "umas", "de", "do", "da",
            "dos", "das", "em", "no", "na",
            "nos", "nas", "por", "pelo",
            "pela", "para", "pra", "com",
            "sem", "e", "ou", "mas", "que",
            "como", "quando", "onde", "quem",
            "qual", "quais", "isso", "esse",
            "essa", "este", "esta", "aqui",
            "ai", "hoje", "agora", "ja",
            "tambem", "so", "apenas", "muito",
            "mais", "menos", "bem", "mal",
            "tudo", "nada", "algo", "alguma",
            "algum", "qualquer", "outro",
            "outra", "outros", "outras",
            "mesmo", "mesma", "assim", "entao",
            "claro", "beleza", "entendido",
            "obrigado", "oi", "ola", "tchau",
            "sou", "rei", "mascote",
            "assistente", "virtual",
            "reianix", "criado", "criada",
            "equipe", "reinan", "consigo",
            "posso", "sei", "ajudo", "ajudar",
            "ajuda", "recomendo", "recomendar",
            "recomendacao", "recomendacoes",
            "indico", "indicar", "indicacao",
            "sugiro", "sugerir", "sugestao",
            "pesquiso", "pesquisar", "busco",
            "buscar", "procuro", "procurar",
            "explico", "explicar", "mostro",
            "mostrar", "falo", "falar",
            "conto", "contar", "leio", "ler",
            "vejo", "ver", "consulto",
            "consultar", "acesso", "acessar",
            "preparo", "preparar", "acho",
            "achar", "encontro", "encontrar",
            "escolho", "escolher", "quero",
            "quer", "pode", "consegue", "da",
            "anime", "animes", "manga",
            "romance", "comedia", "drama",
            "terror", "fantasia", "aventura",
            "ficcao", "esporte", "musica",
            "misterio", "suspense", "shounen",
            "shoujo", "seinen", "josei",
            "isekai", "mecha", "genero",
            "generos", "titulo", "titulos",
            "obra", "obras", "nome", "nomes",
            "nota", "notas", "sinopse",
            "sinopses", "episodio",
            "episodios", "temporada",
            "temporadas", "protagonista",
            "personagens", "estudio",
            "dublado", "dublada", "legendado",
            "capa", "capas", "card", "cards",
            "lista", "listas", "biblioteca",
            "favoritos", "favorito",
            "historico", "colecao",
            "comunidade",
            "review", "reviews", "forum",
            "feed", "anilist", "kitsu",
            "wikipedia", "wikidata", "fonte",
            "fontes", "fora", "dentro",
            "local", "locais", "novo", "nova",
            "novos", "boas", "bom", "boa",
            "legal", "curto", "curta",
            "longo", "longa", "parecido",
            "parecida", "vale", "pena",
            "assistir", "testar", "fala",
            "genero", "nome",
        )
        val marcador = Regex(
            "\\b(consigo|posso|ajudo|ajudar|" +
                "recomendo|recomendar|indico|" +
                "indicar|sugiro|sugerir|" +
                "pesquiso|pesquisar|busco|" +
                "buscar|explico|explicar|" +
                "mostro|mostrar|leio|vejo|" +
                "consulto|acesso|preparo|" +
                "acho|escolher|sou o rei|" +
                "criado pela equipe)\\b",
        )
        val clausulas = t.split(
            Regex("[.!?;:\\n•,]+"),
        ).map { it.trim() }
            .filter { it.isNotBlank() }
        if (clausulas.isEmpty()) return false
        var temCapacidade = false
        for (clausula in clausulas) {
            val tokens = clausula
                .split(Regex("[^a-z0-9]+"))
                .filter { it.isNotBlank() }
            if (tokens.isEmpty()) continue
            if (tokens.any {
                    it !in generico &&
                        it.toIntOrNull() == null
                }
            ) return false
            val saudacao = tokens.all {
                it in setOf(
                    "oi", "ola", "claro",
                    "beleza", "entendido",
                    "tudo", "bem", "por", "ai",
                    "hoje", "obrigado", "tchau",
                )
            }
            if (marcador.containsMatchIn(
                    clausula,
                )
            ) {
                temCapacidade = true
            } else if (!saudacao) {
                return false
            }
        }
        return temCapacidade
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
            "onde parei|onde eu parei|parei|" +
            "retomar|parad[oa] no|parad[oa] na|" +
            "continua parado|continua parada|" +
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
            "onde parei|onde eu parei|parei|" +
            "retomar|parad[oa] no|parad[oa] na|" +
            "continua parado|continua parada|" +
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

    /** Contexto familiar anonimo (print
     * 2026-12-28: "minha irma nao gostou
     * muito" sumia do resumo pelo marcador
     * privado e o modelo entendeu o
     * contrario, que ela gostou). Fala da
     * pessoa sobre parente + anime entra
     * anonimizada (ela/ele), negacao
     * preservada; biblioteca/favoritos/
     * memoria continuam fora. */
    private fun contextoFamiliarAnonimo(
        mensagem: ReiIaMessage,
    ): Boolean {
        if (!mensagem.fromUser) return false
        val t = ReiRespostaCurta.norm(
            mensagem.text,
        )
        if (t.isBlank()) return false
        if (ReiFontes.rotaPrivada(t)) {
            return false
        }
        if (fatoPessoal.containsMatchIn(t)) {
            return false
        }
        if (!vocabAnime.containsMatchIn(t) &&
            !Regex(
                "\\b(gostou|gosta|curtiu|" +
                    "adorou|odiou|assistiu|viu)\\b",
            ).containsMatchIn(t)
        ) return false
        // So marcador familiar passa; outro
        // marcador privado continua vetando.
        val semFamilia = t
            .replace("minha irma", "ela")
            .replace("meu irmao", "ele")
            .replace("minha mae", "ela")
            .replace("meu pai", "ele")
            .replace("minha familia", "eles")
        if (semFamilia == t) return false
        return !marcadorPrivado
            .containsMatchIn(semFamilia)
    }

    private fun anonimizarFamilia(
        texto: String,
    ): String = texto
        .replace(
            Regex("(?i)minha irm[aã]"), "ela",
        )
        .replace(
            Regex("(?i)meu irm[aã]o"), "ele",
        )
        .replace(
            Regex("(?i)minha m[aã]e"), "ela",
        )
        .replace(
            Regex("(?i)meu pai"), "ele",
        )
        .replace(
            Regex("(?i)minha fam[ií]lia"),
            "eles",
        )

    /**
     * Respostas curtas de continuidade nao carregam
     * informacao privada sozinhas: preserva "sim",
     * "nao", "gostei" etc. somente quando respondem
     * imediatamente a uma fala publica do Rei.
     */
    private val respostasCurtasDeContinuidade = setOf(
        "sim", "nao", "gostei", "nao gostei",
        "gostei muito", "nao gostei muito",
        "curti", "nao curti", "adorei", "nao adorei",
        "legal", "entendi", "isso", "isso mesmo",
        "claro", "pode", "pode sim", "pode ser",
        "quero", "quero sim", "nao quero",
        "nenhum", "nenhuma", "os dois", "as duas",
        "a segunda", "o segundo", "a terceira",
        "o terceiro", "a primeira", "o primeiro",
        "essa", "esse", "aquele", "aquela",
        "prefiro essa", "prefiro esse",
        "prefiro a segunda", "prefiro o segundo",
        "prefiro a primeira", "prefiro o primeiro",
        "mais", "outro", "outra",
    )

    private val marcadorPerguntaPrivada = Regex(
        "\\b(guardar|guarde|guarda|salvar|salve|" +
            "anotar|anote|memoria|lembrar|lembre|" +
            "favoritos?|biblioteca|historico|" +
            "progresso)\\b",
    )

    private fun respostaCurtaContinuaTurno(
        historico: List<ReiIaMessage>,
        indice: Int,
    ): Boolean {
        val atual = historico[indice]
        if (!atual.fromUser) return false
        val texto = ReiRespostaCurta.norm(atual.text)
        if (texto !in respostasCurtasDeContinuidade) {
            return false
        }
        val anterior = historico.subList(0, indice)
            .asReversed()
            .firstOrNull { it.text.isNotBlank() }
            ?: return false
        if (anterior.fromUser) return false
        val falaAnterior = ReiRespostaCurta.norm(
            anterior.text,
        )
        // "sim" a uma pergunta sobre memoria,
        // favoritos ou dados locais continua privado.
        if (marcadorPerguntaPrivada.containsMatchIn(
                falaAnterior,
            )
        ) return false
        return falaPermitida(anterior)
    }

    /**
     * Resumo minimo orcado em 2200: linhas
     * "Contexto da conversa:" + foco/opcoes
     * + falas, com o orcamento gasto nas
     * falas recentes primeiro (a ultima
     * negacao/restricao nunca e a parte
     * cortada, mesmo fora das ultimas 6) e
     * saida em ordem cronologica. Vazio sem
     * historico util.
     */
    fun resumoMinimo(
        historico: List<ReiIaMessage>,
        perguntaAtual: String,
        focoTitulo: String?,
    ): String {
        val permitidas = historico
            .mapIndexedNotNull { indice, mensagem ->
                mensagem.takeIf {
                    it.text.isNotBlank() && (
                        falaPermitida(it) ||
                            contextoFamiliarAnonimo(it) ||
                            respostaCurtaContinuaTurno(
                                historico, indice,
                            ) ||
                            restricaoOuCorrecaoPermitida(it)
                        )
                }?.let { indice to it }
            }
        if (permitidas.isEmpty()) return ""
        val ultimaRestricao = permitidas
            .lastOrNull {
                restricaoOuCorrecaoPermitida(it.second)
            }?.first
        val indices = (
            permitidas.takeLast(6).map { it.first } +
                listOfNotNull(ultimaRestricao)
            ).distinct().sorted()
        val selecionadas = permitidas.filter {
            it.first in indices
        }
        val cabecalho = mutableListOf(
            "Contexto da conversa:",
        )
        val ordinal = referenciaOrdinal(perguntaAtual)
        if (ordinal != null) {
            val opcoes = opcoesDaUltimaFala(historico)
            opcoes.getOrNull(ordinal - 1)?.let {
                cabecalho += "A opcao $ordinal citada " +
                    "e: $it."
            }
            if (opcoes.size >= 2) {
                cabecalho += "Opcoes ja mostradas, " +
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
            cabecalho += "Aquele/esse anime e " +
                "$focoTitulo."
        }
        val teto = 2200
        val cabecalhoTexto = truncarCabecaCauda(
            cabecalho.joinToString("\n"), 600,
        )
        val linhas = selecionadas.associate {
            (indice, mensagem) ->
            val quem = if (mensagem.fromUser) {
                "Pessoa"
            } else {
                "Rei"
            }
            indice to truncarCabecaCauda(
                "$quem: " + anonimizarFamilia(
                    mensagem.text,
                ).replace(
                    Regex("\\s+"), " ",
                ).trim(),
                520,
            )
        }
        // Orcamento nas recentes primeiro, com
        // a ultima restricao na frente da fila.
        var restante = teto - cabecalhoTexto.length - 1
        val prioridade = (
            listOfNotNull(ultimaRestricao) +
                selecionadas.map { it.first }
                    .asReversed()
            ).distinct()
        val alocadas = mutableMapOf<Int, String>()
        for (indice in prioridade) {
            val linha = linhas[indice] ?: continue
            if (restante < 60) break
            val alocacao = minOf(
                linha.length, restante - 1,
            )
            alocadas[indice] = truncarCabecaCauda(
                linha, alocacao,
            )
            restante -= alocadas.getValue(indice)
                .length + 1
        }
        val partes = mutableListOf(cabecalhoTexto)
        for ((indice, _) in selecionadas) {
            alocadas[indice]?.let { partes += it }
        }
        return partes.joinToString("\n")
            .take(teto)
    }
}
