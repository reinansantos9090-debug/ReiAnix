package com.reianix.reianix_local.data.reiia

/*
 * Portão de slots explícitos (kind + título + fonte) — frente 01 do
 * treinamento máximo do Rei (2026-12-24), desenho em
 * rei-treino-max-20261224/01-slots.md.
 *
 * Arquivo PURO: sem Android, sem rede, sem efeito colateral, testável na
 * JVM sem Robolectric. O portão só DECIDE prioridade; quem executa continua
 * sendo a rota canônica atual (communityReply / opinionReply) com a frase
 * ORIGINAL. Ele não gera texto de conteúdo, não busca nada e nunca inventa
 * título, fonte ou kind: na dúvida real, clarifica nomeando a interpretação
 * (erro silencioso ≈ 0). Classificador (TF-IDF/logreg ou o NB atual) entra
 * só como segundo sinal atrás de Passar, nunca por cima de slot explícito.
 *
 * Destino no repo: android/app/src/main/kotlin/com/reianix/
 * reianix_local/data/reiia/ReiIaSlotGate.kt
 * Chamada fina: ver integracao-slotGateReply.kt (após o bloco b3 de
 * fórum geral em replyDispatchInner, antes de dispatchMeio()).
 *
 * Entrada `q` é a frase já normalizada/fuzzy-corrigida pelo cérebro
 * (minúsculas, sem acento); `raw` é a fala original (só p/ capitalização).
 * Extratores existentes (alias/extractCommunityTitle/extractTitleResidual)
 * entram como parâmetro para este arquivo não arrastar o cérebro inteiro.
 */

enum class SlotKind {
    NOTA, REVIEW, FORUM, FEED, GERAL, EPISODIO, OPINIAO_TITULO
}

enum class SlotFonte { COMUNIDADE_ANILIST, BIBLIOTECA, NEUTRA }

enum class TituloConfianca { ALTA, MEDIA, BAIXA }

enum class Rota { COMUNIDADE, OPINIAO }

data class CorrecaoFrame(val errado: String?, val certo: String)

data class SlotsExplicitos(
    /** Só kinds positivos (kind negado sai daqui). */
    val kinds: Set<SlotKind> = emptySet(),
    val kindsNegados: Set<SlotKind> = emptySet(),
    /** Título como extraído (normalizado), ou null se nenhum explícito. */
    val titulo: String? = null,
    val tituloConfianca: TituloConfianca? = null,
    /** Título explícito diferente do foco/contexto: mata o anime velho. */
    val tituloNovo: Boolean = false,
    val fonte: SlotFonte = SlotFonte.NEUTRA,
    val correcao: CorrecaoFrame? = null,
    /** Recomendação/busca/quantidade junto, ou duas fontes: multi é dono. */
    val multiIntencao: Boolean = false,
    /** Postar/comentar/curtir/dar nota: fase 1 nunca executa escrita. */
    val escrita: Boolean = false,
    /** Dois títulos comparados: executa igual, quem compõe é a rota. */
    val comparacao: Boolean = false,
    /** Frase curta de continuação ("e as reviews?", "e a nota dele?"). */
    val continuacao: Boolean = false,
    /** Há foco vivo no contexto p/ a continuação resolver sozinha. */
    val temFoco: Boolean = false,
    /** Dois candidatos fuzzy próximos p/ título MEDIA: desambiguar. */
    val candidatosAmbiguos: List<String> = emptyList(),
)

sealed interface DecisaoPortao {
    /** Rota direta: executar a frase ORIGINAL na rota canônica. */
    data class Executar(
        val rota: Rota,
        val slots: SlotsExplicitos,
    ) : DecisaoPortao

    /** Dúvida real: perguntar nomeando a interpretação, chips canônicos. */
    data class Clarificar(
        val pergunta: String,
        val chips: List<String>,
    ) : DecisaoPortao

    /** Não é caso do portão: dispatch atual segue intacto. */
    data object Passar : DecisaoPortao
}

object ReiIaSlotGate {

    private val kindsComunidade = setOf(
        SlotKind.NOTA, SlotKind.REVIEW, SlotKind.FORUM,
        SlotKind.FEED, SlotKind.GERAL, SlotKind.EPISODIO,
    )

    // ---- Tabela de kind: fronteira de palavra SEMPRE (nunca substring
    // crua de token curto: "nota" não casa dentro de "anotei"). ----
    private val reNota = Regex(
        """\b(notas?|avaliacao|avaliacoes|score|pontuacao|""" +
            """classificacao|bem avaliado|bem avaliada|avaliado|""" +
            """avaliada|avaliaram|estrelas?|nota media|qual a media|""" +
            """media (de|do|da))\b""",
    )
    private val reReview = Regex(
        """\b(reviews?|revil|resenhas?|criticas? do pessoal|""" +
            """opiniao escrita|opiniao do pessoal)\b""",
    )
    private val reForum = Regex(
        """\b(forum|forun|discussoes|discussao|topicos?|""" +
            """comentarios?)\b""",
    )

    // Sentimento coletivo ancorado (sujeito coletivo + verbo de fala/
    // opinião): extraído do hasForum de communityReplyInner. Numa segunda
    // passada a rota deve chamar coletivoForum() daqui, p/ kind não
    // divergir entre portão e rota (não duplicar a lista lá).
    private val reColetivo = Regex(
        """\b(galera|pessoal|povo|comunidade|gente) """ +
            """((esta|estao|ta|tao|anda|andam|vem) )?""" +
            """(falando|comentando|achando|gostando|reclamando|""" +
            """amando|odiando|adorando|detestando|curtindo|curtiu|""" +
            """curtiram|recomenda|recomendam|recomendou|""" +
            """recomendaram|gostou|gostaram|aprovou|aprovaram|""" +
            """odiou|odiaram|amou|amaram|elogiou|elogiaram|""" +
            """criticou|criticaram|reprovou|reprovaram|adorou|""" +
            """adoraram|detestou|detestaram|hypando|flopando|""" +
            """elogiando|criticando|bombando|fala|falam|comenta|""" +
            """comentam|acha|acham)\b""",
    )
    private val reFeed = Regex(
        """\b(feed|atividades|atividade recente|""" +
            """o que ta rolando na comunidade|""" +
            """o que esta rolando na comunidade|""" +
            """rolando na comunidade|novidades da comunidade|""" +
            """novidades do anilist)\b""",
    )
    private val reGeral = Regex(
        """\b(o ?que|oque) (o |a )?(pessoal|galera|comunidade|""" +
            """gente|povo) (fala|falam|falou|falaram|acha|acham|""" +
            """achou|diz|dizem|disse|comenta|comentam)\b""" +
            """|\bfala a respeito\b""" +
            """|\bme fala (dele|dela|disso)\b""" +
            """|\bo que acham (de|do|da)\b""",
    )
    private val reEpisodioAlvo = Regex(
        """\b(episodio (final|ultimo|\d+)|""" +
            """(primeiro|segundo|terceiro|quarto|quinto|sexto|""" +
            """setimo|oitavo|nono|decimo|ultimo|final) episodio)\b""",
    )
    private val reEpisodioDiscussao = Regex(
        """\b(discussao|discussoes|forum|comentarios?|falam|""" +
            """falaram|gostou|gostaram|pessoal|galera|achou|""" +
            """acharam|comentando)\b""",
    )
    private val reOpiniao = Regex(
        // seq11: compensa/vale assistir e a mesma
        // opiniao de vale a pena (nunca busca/cards).
        """\b(presta|vale a pena|vale assistir|vale ver|""" +
            """compensa assistir|compensa ver|compensa|""" +
            """e bom mesmo|bom mesmo|e bom|e boa|vale o hype)\b""",
    )
    private val reEntrega = Regex(
        """\b(manda|mandar|recomenda|recomendar|indica|indicar|""" +
            """sugere|sugerir|lista|listar|busca|buscar|procura|""" +
            """procurar|mostra|mostrar)\b""",
    )
    private val reEscrita = Regex(
        """\b(posta|postar|publica|publicar|comenta|comentar|""" +
            """escreve|escrever|deixa|deixar) (um |uma |no |na |""" +
            """isso )?(comentario|review|resenha|forum|comunidade|""" +
            """anilist)\b""" +
            """|\b(curte|curtir|da uma nota|dar nota|dar uma nota|""" +
            """avalia com nota)\b""",
    )
    private val reComparacao = Regex(
        """\b(compara|comparando|versus|vs|qual (e )?melhor|""" +
            """melhor que|pior que)\b""",
    )
    private val reFonteComunidade = Regex(
        """\b(comunidade do anilist|no anilist|do anilist|""" +
            """da comunidade|na comunidade|comunidade|de fora)\b""",
    )
    private val reFonteBibliotecaNegada = Regex(
        """\b(sem olhar|nao olha|nao olhar|ignora|esquece) """ +
            """(a |minha )?biblioteca\b|\bfora da biblioteca\b""",
    )
    private val reFonteBiblioteca = Regex(
        """\b(minha biblioteca|na biblioteca|da biblioteca|""" +
            """na minha lista|que eu tenho|meus animes|nos meus|""" +
            """na minha colecao)\b""",
    )

    private val generos = setOf(
        "romance", "comedia", "acao", "terror", "drama", "fantasia",
        "ficcao", "aventura", "misterio", "suspense", "shounen",
        "shoujo", "seinen", "josei", "isekai", "mecha", "esporte",
        "musica", "escolar", "psicologico", "sobrenatural",
        "historico", "militar", "espacial", "gore", "ecchi", "harem",
        "mahou", "slice", "cyberpunk", "policial", "guerra",
    )

    // Vocabulário pt comum: residual só disso não é nome próprio.
    private val vocabComum = setOf(
        "o", "a", "os", "as", "um", "uma", "de", "do", "da", "dos",
        "das", "em", "no", "na", "nos", "nas", "e", "ou", "que",
        "qual", "quais", "quanto", "quantos", "quantas", "como",
        "quando", "onde", "porque", "por", "para", "pra", "com",
        "sem", "me", "te", "se", "ele", "ela", "dele", "dela",
        "esse", "essa", "isso", "este", "esta", "aquele", "aquela",
        "quero", "queria", "manda", "mostra", "diz", "fala", "falar",
        "ver", "saber", "tem", "tinha", "foi", "era", "sao", "esta",
        "estao", "ta", "tao", "bom", "boa", "otimo", "ruim", "legal",
        "muito", "mais", "menos", "bem", "mal", "ai", "aqui", "la",
        "depois", "antes", "agora", "hoje", "ontem", "amanha",
        "anime", "animes", "episodio", "episodios", "temporada",
        "pessoal", "galera", "gente", "comunidade", "biblioteca",
        "anilist", "nota", "review", "reviews", "forum", "feed",
        "spoiler", "spoilers", "curtinho", "curto", "longo",
        "novo", "nova", "velho", "primeiro", "segundo", "ultimo",
        "final", "vez", "coisa", "negocio", "tipo", "assim",
    )

    private val verbosPedido = setOf(
        "manda", "mandar", "recomenda", "recomendar", "indica",
        "indicar", "sugere", "sugerir", "busca", "buscar", "procura",
        "procurar", "mostra", "mostrar", "lista", "listar", "quero",
        "queria", "diz", "fala", "me",
    )

    private val palavrasKind = setOf(
        "nota", "notas", "review", "reviews", "resenha", "resenhas",
        "forum", "discussao", "discussoes", "topico", "topicos",
        "comentario", "comentarios", "feed", "atividades",
        "avaliacao", "score",
    )

    /** Sentimento coletivo = fórum/comentários (compartilhado com a rota). */
    fun coletivoForum(q: String): Boolean =
        reColetivo.containsMatchIn(q)

    /**
     * Kind negado, lógica extraída do negKind de communityReplyInner:
     * "sem spoiler" é modificador e nunca nega kind; "quero sim" reafirma.
     * Compartilhado: a rota deve chamar daqui na segunda passada.
     */
    fun negado(q: String, kind: SlotKind): Boolean {
        val palavras = when (kind) {
            SlotKind.NOTA -> listOf("nota", "avaliacao", "score")
            SlotKind.REVIEW ->
                listOf("review", "reviews", "resenha", "resenhas")
            SlotKind.FORUM ->
                listOf("forum", "discussao", "discussoes", "topico", "topicos")
            SlotKind.FEED -> listOf("feed", "atividades")
            SlotKind.EPISODIO -> listOf("episodio")
            SlotKind.GERAL, SlotKind.OPINIAO_TITULO -> return false
        }
        var base = q.replace(
            Regex("""\b(nao quero|nada de|sem|no) (spoiler|spoilers|spoiller)\b"""),
            " ",
        )
        if ("quero sim" in base) {
            base = base
                .replace(Regex("""\bnao nao quero\b"""), "quero")
                .replace(Regex("""\bnao quero nao\b"""), "quero")
        }
        return palavras.any { w ->
            Regex(
                """(nao quero|nao|nem|sem|nada de|evita|dispensa|""" +
                    """esquece|ignora)( [a-z]+){0,2} $w\b""",
            ).containsMatchIn(base) ||
                Regex("""\b$w nao\b(?! e\b)""").containsMatchIn(base)
        }
    }

    /** Kinds brutos (antes de negação e do gate de título da opinião). */
    fun kindsBrutos(q: String): Set<SlotKind> {
        val kinds = mutableSetOf<SlotKind>()
        if (reNota.containsMatchIn(q)) kinds += SlotKind.NOTA
        if (reReview.containsMatchIn(q)) kinds += SlotKind.REVIEW
        if (reForum.containsMatchIn(q) || coletivoForum(q)) {
            kinds += SlotKind.FORUM
        }
        if (reFeed.containsMatchIn(q)) kinds += SlotKind.FEED
        if (reGeral.containsMatchIn(q)) kinds += SlotKind.GERAL
        // EPISODIO só com número/ordinal + discussão; "quantos
        // episódios tem" é factual e nunca entra aqui.
        if (reEpisodioAlvo.containsMatchIn(q) &&
            reEpisodioDiscussao.containsMatchIn(q)
        ) {
            kinds += SlotKind.EPISODIO
        }
        return kinds
    }

    private fun limparTitulo(bruto: String?): String? {
        var t = bruto?.trim()?.trim(',', '.', '?', '!', ':', ';')
            ?.replace(Regex("""\s+"""), " ")?.trim()
            ?: return null
        t = t.replace(
            Regex(
                """\s+(na comunidade do anilist|no anilist|""" +
                    """na minha biblioteca|sem spoiler|sem spoilers)$""",
            ),
            "",
        ).trim()
        // seq11: cauda temporal nao e titulo ("bleach
        // hoje em dia" busca bleach, nunca o rabo).
        t = t.replace(
            Regex(
                """\s+(hoje em dia|ainda hoje|hoje|ainda|""" +
                    """atualmente|nos dias de hoje)$""",
            ),
            "",
        ).trim()
        if (t.length < 2) return null
        val tokens = t.split(" ")
        // Residual só de pronome/palavra de kind não é título.
        if (tokens.all { it in vocabComum && it !in generos } &&
            tokens.any { it in palavrasKind }
        ) {
            return null
        }
        if (tokens.all {
                it in setOf(
                    "dele", "dela", "disso", "desse", "dessa",
                    "esse", "essa", "isso", "ele", "ela",
                )
            }
        ) {
            return null
        }
        return t
    }

    private fun soGeneroOuComum(titulo: String): Boolean =
        titulo.split(" ").all { it in generos || it in vocabComum }

    private fun temTokenForaDoComum(titulo: String): Boolean =
        titulo.split(" ").any {
            it !in vocabComum && it !in generos && it.length >= 3
        }

    private fun capitalizadoNoRaw(raw: String, titulo: String): Boolean {
        val tokensTitulo = titulo.split(" ").toSet()
        return raw.split(Regex("""\s+""")).drop(1).any { tok ->
            val limpo = tok.trim(',', '.', '?', '!', '"', '\'')
            limpo.firstOrNull()?.isUpperCase() == true &&
                limpo.lowercase() in tokensTitulo
        }
    }

    /** Entidade plausível p/ frame de correção (nunca gênero/comum). */
    private fun entidadePlausivel(texto: String?): Boolean {
        val t = limparTitulo(texto) ?: return false
        if (t in generos) return false
        return temTokenForaDoComum(t)
    }

    private fun cortarCaudaDePedido(texto: String): String =
        texto.replace(
            Regex(
                """\s+(qual a nota|e a nota|e as reviews|""" +
                    """e o forum|e o feed).*$""",
            ),
            "",
        ).trim()

    /**
     * Frame de correção de entidade/título (antes do kind). Só entidade:
     * correção de fonte/gênero/quantidade/áudio tem família própria e
     * não entra aqui ("troca romance por ação" não é frame).
     */
    fun correcaoFrame(q: String): CorrecaoFrame? {
        fun frame(errado: String?, certo: String?): CorrecaoFrame? {
            val c = certo?.let { cortarCaudaDePedido(it) }
            val e = errado?.let { cortarCaudaDePedido(it) }
            if (!entidadePlausivel(c)) return null
            if (e != null && !entidadePlausivel(e)) return null
            if (e != null && e.equals(c, true)) return null
            return CorrecaoFrame(
                errado = e?.let { limparTitulo(it) },
                certo = limparTitulo(c)!!,
            )
        }
        Regex("""\bfalei (.+?) nao (.+)$""").find(q)?.let {
            return frame(it.groupValues[2], it.groupValues[1])
        }
        Regex("""\bera (.+?) nao (.+)$""").find(q)?.let {
            return frame(it.groupValues[2], it.groupValues[1])
        }
        Regex("""\bnao e (.+?) e (.+)$""").find(q)?.let {
            return frame(it.groupValues[1], it.groupValues[2])
        }
        Regex("""\btroca (.+?) por (.+)$""").find(q)?.let {
            return frame(it.groupValues[1], it.groupValues[2])
        }
        Regex("""\b(quis dizer|corrige|corrigindo)[: ]+(.+)$""")
            .find(q)?.let { m ->
                var certo = m.groupValues[2].trim()
                // "corrige ai era o loid forger o espiao": tira o
                // andaime da correção, fica a entidade (+ descritor).
                certo = certo.replace(
                    Regex("""^(ai|aqui) """), "",
                ).replace(
                    Regex("""^(era|foi) """), "",
                )
                val tokens = certo.split(" ")
                if (tokens.size >= 3 &&
                    tokens[0] in setOf("o", "a", "um", "uma")
                ) {
                    certo = tokens.drop(1).joinToString(" ")
                }
                return frame(null, certo)
            }
        return null
    }

    private fun kindParaExtrator(kind: SlotKind): String = when (kind) {
        SlotKind.NOTA -> "nota"
        SlotKind.REVIEW -> "review"
        SlotKind.FORUM -> "forum"
        SlotKind.FEED -> "feed"
        SlotKind.GERAL -> "geral"
        SlotKind.EPISODIO -> "episodio"
        SlotKind.OPINIAO_TITULO -> "geral"
    }

    /**
     * Extrai os slots. [tituloPadrao] é o extractCommunityTitle atual
     * (kind como string), [tituloResidual] o extractTitleResidual atual,
     * [alias] o ReiIaFuzzy.aliasInPhrase(q), [ctxTitulo] o
     * communityTitle/focusTitle da sessão. [candidatosAmbiguos] vem do
     * fuzzy quando há dois vizinhos próximos (desambiguação).
     */
    fun extrair(
        q: String,
        raw: String,
        quotedTitle: String?,
        alias: String?,
        tituloPadrao: (String) -> String?,
        tituloResidual: String?,
        ctxTitulo: String?,
        candidatosAmbiguos: List<String> = emptyList(),
    ): SlotsExplicitos {
        val correcao = correcaoFrame(q)

        // Título entre aspas é mascarado antes de procurar kind no
        // resto: palavra de kind dentro do título não vira kind.
        val quotedLimpo = limparTitulo(quotedTitle?.lowercase())
        val qSemTitulo = if (quotedLimpo != null) {
            q.replace(quotedLimpo, " ")
        } else {
            q
        }

        val brutos = kindsBrutos(qSemTitulo).toMutableSet()

        // Fonte como slot de cláusula, nunca última menção. Biblioteca
        // negada ("sem olhar minha biblioteca", "fora da biblioteca")
        // é fonte comunidade e sai da frase antes do teste positivo.
        val biblioNegada = reFonteBibliotecaNegada.containsMatchIn(q)
        val qFonte = q.replace(reFonteBibliotecaNegada, " ")
        val fonteComunidade = biblioNegada ||
            reFonteComunidade.containsMatchIn(qFonte)
        val fonteBiblioteca =
            reFonteBiblioteca.containsMatchIn(qFonte)
        val duasFontes = fonteComunidade && fonteBiblioteca
        val fonte = when {
            duasFontes -> SlotFonte.NEUTRA
            fonteBiblioteca -> SlotFonte.BIBLIOTECA
            fonteComunidade -> SlotFonte.COMUNIDADE_ANILIST
            else -> SlotFonte.NEUTRA
        }

        val escrita = reEscrita.containsMatchIn(qSemTitulo)
        val comparacao = reComparacao.containsMatchIn(qSemTitulo)
        val multi = duasFontes || (
            reEntrega.containsMatchIn(qSemTitulo) &&
                (
                    Regex("""\b\d+\b""").containsMatchIn(qSemTitulo) ||
                        qSemTitulo.split(" ").any { it in generos } ||
                        Regex(
                            """\b(animes|uns|umas|alguns|algumas)\b""",
                        ).containsMatchIn(qSemTitulo)
                    )
            )

        // Título com confiança declarada: aspas > alias > padrão
        // ancorado > residual. Residual que só repete o contexto é
        // continuação, não título novo.
        var titulo: String? = null
        var confianca: TituloConfianca? = null
        when {
            quotedLimpo != null -> {
                titulo = quotedLimpo
                confianca = TituloConfianca.ALTA
            }
            !alias.isNullOrBlank() -> {
                titulo = limparTitulo(alias.lowercase())
                confianca = TituloConfianca.ALTA
            }
            else -> {
                val prioridade = listOf(
                    SlotKind.NOTA, SlotKind.REVIEW, SlotKind.FORUM,
                    SlotKind.FEED, SlotKind.EPISODIO, SlotKind.GERAL,
                )
                var padrao: String? = null
                for (kind in prioridade) {
                    if (kind in brutos) {
                        padrao = limparTitulo(
                            tituloPadrao(kindParaExtrator(kind))
                                ?.lowercase(),
                        )
                        if (padrao != null) break
                    }
                }
                if (padrao != null) {
                    titulo = padrao
                    confianca = when {
                        // Gênero/comum sozinho nunca executa calado,
                        // mesmo vindo de padrão ancorado.
                        soGeneroOuComum(padrao) ->
                            TituloConfianca.BAIXA
                        padrao.split(" ").any {
                            it in verbosPedido || it in generos
                        } -> TituloConfianca.MEDIA
                        else -> TituloConfianca.ALTA
                    }
                } else {
                    val residual = limparTitulo(
                        tituloResidual?.lowercase(),
                    )
                    if (residual != null &&
                        !residual.equals(ctxTitulo, true)
                    ) {
                        titulo = residual
                        confianca = if (
                            temTokenForaDoComum(residual) ||
                            capitalizadoNoRaw(raw, residual)
                        ) {
                            TituloConfianca.MEDIA
                        } else {
                            TituloConfianca.BAIXA
                        }
                    }
                }
            }
        }
        if (correcao != null && titulo == null) {
            titulo = correcao.certo
            confianca = TituloConfianca.ALTA
        }

        // Negação sai antes dos gates abaixo: "não quero nota, só me
        // diz se Frieren presta" é opinião, o NOTA negado não bloqueia.
        val negados = brutos.filter { negado(qSemTitulo, it) }.toSet()
        val positivos = (brutos - negados).toMutableSet()

        // Opinião de título só com título explícito e sem verbo de
        // recomendação; com kind de comunidade positivo presente, quem
        // manda é a comunidade ("vale a pena segundo o pessoal" não é
        // opinião minha solta).
        if (titulo != null &&
            positivos.none { it in kindsComunidade } &&
            reOpiniao.containsMatchIn(qSemTitulo) &&
            !Regex(
                """\b(recomenda|recomendar|indica|indicar|sugere|""" +
                    """sugerir)\b""",
            ).containsMatchIn(qSemTitulo)
        ) {
            positivos += SlotKind.OPINIAO_TITULO
        }
        // "Frieren na comunidade do AniList" sem outro kind: geral da
        // comunidade, nunca biblioteca.
        if (titulo != null && !multi && !escrita &&
            fonte == SlotFonte.COMUNIDADE_ANILIST &&
            positivos.none { it in kindsComunidade } &&
            SlotKind.OPINIAO_TITULO !in positivos
        ) {
            positivos += SlotKind.GERAL
        }

        val kinds: Set<SlotKind> = positivos

        val tokens = q.split(" ").filter { it.isNotBlank() }
        val continuacao = titulo == null && (
            tokens.size <= 7 || q.startsWith("e ") ||
                Regex(
                    """\b(dele|dela|disso|desse|dessa|esse anime)\b""",
                ).containsMatchIn(q) ||
                // Anafora de topico em foco, mesmo em
                // frase longa ("resume esse topico e me
                // fala se o pessoal ta gostando ou
                // reclamando"): sem titulo explicito, o
                // referente e o topico do contexto —
                // clarificar aqui apaga a continuacao.
                Regex(
                    """\b(esse|essa|este|esta|nesse|nessa|""" +
                        """desse|dessa) (topico|topicos|forum|""" +
                        """discussao|discussoes|thread|""" +
                        """comentarios?)\b""",
                ).containsMatchIn(q) ||
                Regex(
                    """\b(resume|resumo|resumir|resumindo)\b""" +
                        """.*\b(topico|topicos|thread)\b""",
                ).containsMatchIn(q)
            )

        return SlotsExplicitos(
            kinds = kinds,
            kindsNegados = negados,
            titulo = titulo,
            tituloConfianca = confianca,
            tituloNovo = titulo != null &&
                !titulo.equals(ctxTitulo, true),
            fonte = fonte,
            correcao = correcao,
            multiIntencao = multi,
            escrita = escrita,
            comparacao = comparacao,
            continuacao = continuacao,
            temFoco = !ctxTitulo.isNullOrBlank(),
            candidatosAmbiguos = candidatosAmbiguos,
        )
    }

    private fun rotuloKind(kind: SlotKind): String = when (kind) {
        SlotKind.NOTA -> "a nota"
        SlotKind.REVIEW -> "as reviews"
        SlotKind.FORUM -> "as discussões"
        SlotKind.FEED -> "o feed"
        SlotKind.GERAL -> "o que o pessoal fala"
        SlotKind.EPISODIO -> "a discussão do episódio"
        SlotKind.OPINIAO_TITULO -> "se vale a pena"
    }

    /**
     * Frase canônica completa p/ chip: fecha kind+título+fonte e o
     * próprio portão executa no turno seguinte (zero estado novo).
     * [aspas] garante título ALTA p/ candidato desconhecido.
     */
    fun fraseCanonica(
        kind: SlotKind,
        titulo: String,
        aspas: Boolean = false,
    ): String {
        val t = if (aspas) "\"$titulo\"" else titulo
        return when (kind) {
            SlotKind.NOTA ->
                "Qual a nota de $t na comunidade do AniList?"
            SlotKind.REVIEW ->
                "Reviews de $t na comunidade do AniList"
            SlotKind.FORUM ->
                "Discussões de $t no fórum da comunidade do AniList"
            SlotKind.FEED ->
                "Feed de $t na comunidade do AniList"
            SlotKind.GERAL ->
                "O que o pessoal fala de $t na comunidade do AniList?"
            SlotKind.EPISODIO ->
                "Discussões do episódio final de $t " +
                    "no fórum da comunidade do AniList"
            SlotKind.OPINIAO_TITULO -> "vale a pena assistir $t?"
        }
    }

    private fun kindPrincipal(slots: SlotsExplicitos): SlotKind =
        listOf(
            SlotKind.NOTA, SlotKind.REVIEW, SlotKind.FORUM,
            SlotKind.FEED, SlotKind.EPISODIO, SlotKind.GERAL,
            SlotKind.OPINIAO_TITULO,
        ).firstOrNull { it in slots.kinds } ?: SlotKind.GERAL

    /**
     * Regra de decisão (erro silencioso ≈ 0). Executar roda a frase
     * original na rota canônica; se a rota devolver null, o dispatch
     * normal segue (o portão nunca inventa resposta).
     */
    fun decidir(slots: SlotsExplicitos): DecisaoPortao {
        // Frame de correção manda antes de tudo: nunca executar o
        // título errado com confiança. A integração reexecuta o
        // pedido anterior trocando a entidade (ver snippet).
        if (slots.correcao != null) {
            val rota = if (
                slots.kinds == setOf(SlotKind.OPINIAO_TITULO)
            ) {
                Rota.OPINIAO
            } else {
                Rota.COMUNIDADE
            }
            return DecisaoPortao.Executar(rota, slots)
        }
        if (slots.escrita || slots.multiIntencao) {
            return DecisaoPortao.Passar
        }
        if (slots.kinds.isEmpty()) return DecisaoPortao.Passar

        val temComunidade = slots.kinds.any { it in kindsComunidade }
        val principal = kindPrincipal(slots)

        // Contradição de fonte: clarificar nomeando as duas, nunca
        // executar calado numa delas.
        if (slots.fonte == SlotFonte.BIBLIOTECA && temComunidade) {
            val t = slots.titulo
            return if (t != null) {
                DecisaoPortao.Clarificar(
                    pergunta = "Você quer ${rotuloKind(principal)} " +
                        "de $t na comunidade do AniList ou quer ver " +
                        "se ele tá na sua biblioteca?",
                    chips = listOf(
                        fraseCanonica(principal, t),
                        "$t tá na minha biblioteca?",
                    ),
                )
            } else {
                DecisaoPortao.Clarificar(
                    pergunta = "Você quer ${rotuloKind(principal)} " +
                        "na comunidade do AniList ou ver na sua " +
                        "biblioteca? De qual anime?",
                    chips = listOf(
                        fraseCanonica(principal, "Frieren"),
                        "Frieren tá na minha biblioteca?",
                    ),
                )
            }
        }
        // Opinião com fonte biblioteca explícita: biblioteca/opinião
        // atual é dona, o portão não rouba.
        if (!temComunidade &&
            slots.fonte == SlotFonte.BIBLIOTECA
        ) {
            return DecisaoPortao.Passar
        }

        if (slots.titulo == null) {
            // fix-gates: foco vivo = continuacao, qualquer
            // tamanho; clarificar apagava contexto/template.
            if (slots.temFoco) {
                return DecisaoPortao.Passar
            }
            // Multi-kind sem titulo arma template __titulo__
            // no dispatch; clarificar seco matava o pedido.
            if (slots.kinds.size >= 2) {
                return DecisaoPortao.Passar
            }
            return DecisaoPortao.Clarificar(
                pergunta = "De qual anime você quer " +
                    "${rotuloKind(principal)}?",
                chips = listOf(
                    fraseCanonica(principal, "Frieren"),
                    fraseCanonica(principal, "Oshi no Ko"),
                ),
            )
        }

        if (slots.tituloConfianca == TituloConfianca.BAIXA) {
            return DecisaoPortao.Clarificar(
                pergunta = "Você quer ${rotuloKind(principal)} de " +
                    "qual anime? Entendi \"${slots.titulo}\", mas " +
                    "isso parece gênero ou palavra comum, não título.",
                chips = listOf(
                    fraseCanonica(principal, slots.titulo, aspas = true),
                    fraseCanonica(principal, "Frieren"),
                ),
            )
        }
        if (slots.tituloConfianca == TituloConfianca.MEDIA &&
            slots.candidatosAmbiguos.size >= 2
        ) {
            val a = slots.candidatosAmbiguos[0]
            val b = slots.candidatosAmbiguos[1]
            return DecisaoPortao.Clarificar(
                pergunta = "Você quis dizer $a ou $b?",
                chips = listOf(
                    fraseCanonica(principal, a, aspas = true),
                    fraseCanonica(principal, b, aspas = true),
                ),
            )
        }

        // Kind + título ALTA/MEDIA limpa + fonte compatível. Kind de
        // comunidade implica fonte comunidade quando NEUTRA. Multi-kind
        // positivo executa igual: quem compõe é a rota canônica.
        return if (temComunidade) {
            DecisaoPortao.Executar(Rota.COMUNIDADE, slots)
        } else {
            DecisaoPortao.Executar(Rota.OPINIAO, slots)
        }
    }
}
