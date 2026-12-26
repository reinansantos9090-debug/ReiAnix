package com.reianix.reianix_local.data.reiia

import kotlin.math.ceil

/**
 * Frente B (exportações 2026-12-25, build 10676): correções
 * estreitas e puras para os erros que as exportações provaram —
 * contexto "o outro/aquele", negação invertida, matemática,
 * comparação, loop de retry e caixinha em inglês/não pedida.
 * Sem Android e sem rede: quem chama o gateway é o Brain.
 * Frases exatas das exportações viram harness em
 * ReiExportFixBHarnessTest.
 */
object ReiExportFixB {

    fun norm(raw: String): String =
        ReiIaBrain.normalizeInformal(raw)

    // ---------- matemática de episódios ----------
    // Exportações: "Tenho 30 episódios e já assisti 18. Quantos
    // faltam?" virou recomendação de ação; "5 episódios por dia,
    // quantos vejo em uma semana?" virou busca de "semana" no
    // AniList. Conta com número na frase é conta, nunca título.
    private val palavrasNumero = mapOf(
        "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2,
        "tres" to 3, "quatro" to 4, "cinco" to 5, "seis" to 6,
        "sete" to 7, "oito" to 8, "nove" to 9, "dez" to 10,
    )

    private fun num(s: String): Int? =
        s.toIntOrNull() ?: palavrasNumero[s]

    private fun horas(min: Int): String {
        val h = min / 60
        val m = min % 60
        return when {
            h == 0 -> "$m minutos"
            m == 0 -> if (h == 1) "1 hora" else "$h horas"
            else -> "${h}h${m.toString().padStart(2, '0')}"
        }
    }

    fun mathText(raw: String): String? {
        val q = norm(raw)
        // Total e assistidos -> faltam (ordens das exportações).
        val faltam = listOf(
            Regex("""(?:tenho|temporada tem|anime com|com) (\d+) episodios? e (?:ja )?assisti (\d+)"""),
            Regex("""temporada tem (\d+) episodios? e eu assisti (\d+)"""),
            Regex("""comecei (?:um anime )?com (\d+) episodios? e assisti (\d+)"""),
            Regex("""assisti (\d+) de (\d+) episodios?"""),
        )
        for ((i, rx) in faltam.withIndex()) {
            val m = rx.find(q) ?: continue
            if ("faltam" !in q && i != 3) continue
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            val total = if (i == 3) b else a
            val vistos = if (i == 3) a else b
            return when {
                vistos > total ->
                    "A conta não fecha: você assistiu $vistos de " +
                        "$total episódios, ou seja, passou do total. " +
                        "Confere os números que eu refaço."
                vistos == total ->
                    "Não falta nenhum: $vistos de $total, você já " +
                        "terminou."
                else ->
                    "Faltam ${total - vistos} episódios " +
                        "($total − $vistos)."
            }
        }
        // Ritmo por dia x dias/semana.
        Regex("""(\d+|um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito|nove|dez) episodios? por dia""")
            .find(q)?.let { m ->
                val porDia = num(m.groupValues[1]) ?: return@let
                Regex("""durante (\d+) dias""").find(q)?.let { d ->
                    val dias = d.groupValues[1].toInt()
                    return "Em $dias dias, a $porDia por dia, você " +
                        "assiste ${porDia * dias} episódios " +
                        "($porDia × $dias)."
                }
                if ("semana" in q) {
                    return "Em uma semana você vê ${porDia * 7} " +
                        "episódios ($porDia por dia × 7 dias)."
                }
                Regex("""(?:ver|assistir|terminar) (\d+) episodios""")
                    .find(q)?.let { t ->
                        val total = t.groupValues[1].toInt()
                        val dias = ceil(total.toDouble() / porDia).toInt()
                        return "Você precisa de $dias dias pra ver " +
                            "$total episódios a $porDia por dia."
                    }
            }
        // Total em dias -> por dia.
        Regex("""tenho (\d+) episodios? para assistir em (\d+) dias""")
            .find(q)?.let { m ->
                val total = m.groupValues[1].toInt()
                val dias = m.groupValues[2].toInt()
                if (dias <= 0) return@let
                val porDia = ceil(total.toDouble() / dias).toInt()
                return "Você precisa assistir $porDia episódios " +
                    "por dia pra fechar $total em $dias dias."
            }
        // Janela de horário -> episódios que cabem.
        Regex("""comecar as (\d+)h e assistir ate meia noite,? quantos episodios de (\d+) minutos""")
            .find(q)?.let { m ->
                val inicio = m.groupValues[1].toInt()
                val min = m.groupValues[2].toInt()
                if (inicio in 0..23 && min > 0) {
                    val janela = (24 - inicio) * 60
                    val cabem = janela / min
                    val resto = janela - cabem * min
                    return "Das ${inicio}h à meia-noite são " +
                        "${horas(janela)}: cabem $cabem episódios " +
                        "de $min minutos" +
                        if (resto > 0) ", e sobram $resto minutos."
                        else ", certinho."
                }
            }
        // Horas por dia -> episódios.
        Regex("""assistir (\d+) horas? por dia,? quantos episodios de (\d+) minutos""")
            .find(q)?.let { m ->
                val totalMin = m.groupValues[1].toInt() * 60
                val min = m.groupValues[2].toInt()
                if (min > 0) {
                    val cabem = totalMin / min
                    val resto = totalMin - cabem * min
                    return "Em ${horas(totalMin)} cabem $cabem " +
                        "episódios de $min minutos" +
                        if (resto > 0) ", e sobram $resto minutos."
                        else ", certinho."
                }
            }
        // Temporadas x episódios.
        Regex("""(\d+) temporadas? de (\d+) episodios""")
            .find(q)?.let { m ->
                val t = m.groupValues[1].toInt()
                val e = m.groupValues[2].toInt()
                return "São ${t * e} episódios no total " +
                    "($t temporadas × $e episódios)."
            }
        // N episódios de M minutos -> tempo total.
        Regex("""(\d+) episodios? de (\d+) minutos""").find(q)?.let { m ->
            if ("quanto tempo" in q || "preciso para assistir" in q ||
                "levo para assistir" in q
            ) {
                val total = m.groupValues[1].toInt() *
                    m.groupValues[2].toInt()
                return "${m.groupValues[1]} episódios de " +
                    "${m.groupValues[2]} minutos são $total " +
                    "minutos no total, ou seja, ${horas(total)} " +
                    "pra assistir tudo."
            }
        }
        // Hoje + amanhã.
        Regex("""assistir (\d+) episodios? hoje e (\d+) amanha""")
            .find(q)?.let { m ->
                val a = m.groupValues[1].toInt()
                val b = m.groupValues[2].toInt()
                return "Você terá assistido ${a + b} episódios " +
                    "($a hoje + $b amanhã)."
            }
        return null
    }

    // ---------- negação invertida ----------
    // Exportações: "Não gosto muito de romance. Pode recomendar
    // outro gênero?" entregou romance; "mas não quero One Piece"
    // virou recusa de pirataria. Gênero negado NUNCA é o gênero
    // pedido: vira avoidGenres no gateway.
    val generosNegaveis = mapOf(
        "romance" to "Romance", "terror" to "Horror",
        "comedia" to "Comedy", "acao" to "Action",
        "drama" to "Drama", "fantasia" to "Fantasy",
        "aventura" to "Adventure", "ficcao" to "Sci-Fi",
        "misterio" to "Mystery", "esporte" to "Sports",
    )

    /** Gênero negado na frase ("não gosto/quero de X", "sem X"). */
    fun generoNegado(raw: String): Pair<String, String>? {
        val q = norm(raw)
        for ((pt, en) in generosNegaveis) {
            val negado = Regex(
                """\b(nao gosto( muito)? de|nao quero|nao curto|sem|nada de) $pt\b""",
            ).containsMatchIn(q)
            if (negado) return pt to en
        }
        return null
    }

    fun pedeRecomendacao(raw: String): Boolean {
        val q = norm(raw)
        return listOf(
            "recomend", "indica", "sugere", "sugestao",
            "outro genero", "alguma recomendacao",
            "quero assistir", "me mostra", "separa",
        ).any { it in q }
    }

    // ---------- contexto: aquele / o outro ----------
    /** Descrição conhecida -> título. Só descrições fechadas das
     * exportações; descrição genérica ("acorda em outro mundo")
     * NÃO vira chute: pede um detalhe a mais. */
    fun tituloPorDescricao(raw: String): String? {
        val q = norm(raw)
        return when {
            "vivem dentro de muralhas" in q ||
                "dentro de muralhas" in q ->
                "Shingeki no Kyojin"
            "farmacia imperial" in q ->
                "Kusuriya no Hitorigoto"
            // Slime fica com o frenteCReply do head
            // (explicacao + card), sem duplicar aqui.
            "mundo inteiro vira pedra" in q -> "Dr. Stone"
            else -> null
        }
    }

    fun descricaoGenerica(raw: String): Boolean {
        val q = norm(raw)
        return "acorda em outro mundo" in q &&
            tituloPorDescricao(raw) == null
    }

    /** Candidatos a "o outro": títulos já mostrados/citados,
     * distintos do foco atual, do mais recente pro mais antigo. */
    fun candidatosOutro(session: ReiIaSession): List<String> {
        val foco = norm(
            session.context.communityTitle
                ?: session.focusTitle ?: "",
        )
        val vistos = mutableListOf<String>()
        fun add(titulo: String?) {
            val t = titulo?.trim().orEmpty()
            if (t.length < 2) return
            if (norm(t) == foco) return
            if (vistos.none { norm(it) == norm(t) }) vistos += t
        }
        session.pendingCandidates.forEach { add(it.title) }
        session.context.pendingCandidates.forEach { add(it.title) }
        session.context.previousFocusTitles.forEach { add(it) }
        session.history.asReversed().forEach { msg ->
            msg.cards.forEach { add(it.title) }
        }
        return vistos.take(3)
    }

    fun ehCorrecaoOutro(raw: String): Boolean {
        val q = norm(raw).trim()
        return q in setOf(
            "nao eu quis dizer o outro", "eu quis dizer o outro",
            "quis dizer o outro", "o outro", "a outra",
            "nao o outro", "era o outro", "o outro anime",
        ) || Regex("""^(nao,? )?(eu )?(quis dizer|queria) (o outro|a outra)$""")
            .matches(q)
    }

    // ---------- comparação ----------
    /** Par (A, B) de "qual é melhor pra começar: A ou B?" e
     * "A ou B, qual você recomenda para começar?". */
    fun parComparacao(raw: String): Pair<String, String>? {
        val texto = raw.trim().trimEnd('?', '!', '.')
        val padroes = listOf(
            Regex(
                """(?i)melhor pra começar:?\s+(.+?)\s+ou\s+(.+)$""",
            ),
            Regex(
                """(?i)melhor para começar:?\s+(.+?)\s+ou\s+(.+)$""",
            ),
            Regex(
                """(?i)^(.+?)\s+ou\s+(.+?),?\s+qual você recomenda para começar$""",
            ),
            Regex(
                """(?i)^(.+?)\s+ou\s+(.+?),?\s+qual você recomenda pra começar$""",
            ),
        )
        for (rx in padroes) {
            val m = rx.find(texto) ?: continue
            val a = m.groupValues[1].trim().trim(',')
            val b = m.groupValues[2].trim().trim(',')
            if (a.length >= 2 && b.length >= 2 &&
                a.split(" ").size <= 6 && b.split(" ").size <= 6
            ) return a to b
        }
        return null
    }

    /** "Qual é a diferença entre A e B?" com títulos (conceitos
     * fechados são respondidos antes, sem gateway). */
    fun parDiferenca(raw: String): Pair<String, String>? {
        val q = norm(raw)
        if (!q.startsWith("qual e a diferenca entre ")) return null
        val resto = raw.trim().trimEnd('?', '!', '.')
            .substringAfter("entre ", "")
        val partes = resto.split(Regex("""(?i)\s+e\s+"""), limit = 2)
        if (partes.size != 2) return null
        val a = partes[0].trim()
        val b = partes[1].trim()
        val conceitos = setOf(
            "protagonista", "antagonista", "manga", "manhwa",
            "shounen", "seinen", "anime original", "adaptacao",
            "data de estreia", "data de lancamento",
        )
        if (norm(a) in conceitos || norm(b) in conceitos) {
            return null
        }
        // Conhecimento (cerebro/AniList/Kitsu/memoria/
        // biblioteca) responde a frente C, nunca vira
        // comparacao de titulos no AniList.
        val conhecimento = listOf(
            "cerebro", "modelo de linguagem", "anilist",
            "kitsu", "reianix", "memoria", "biblioteca",
            "integracao", "offline", "streaming",
        )
        if (conhecimento.any {
                it in norm(a) || it in norm(b)
            }
        ) {
            return null
        }
        if (a.split(" ").size > 6 || b.split(" ").size > 6) {
            return null
        }
        return a to b
    }

    /** Conceitos comparados nas exportações que o Rei errou ou
     * buscou como título no AniList. Resposta direta em pt-BR. */
    fun conceitoComparado(raw: String): String? {
        val q = norm(raw)
        return when {
            "diferenca entre manga e manhwa" in q ->
                "Mangá é o quadrinho japonês, geralmente em " +
                    "preto e branco e lido da direita pra " +
                    "esquerda. Manhwa é o coreano, muitas vezes " +
                    "colorido e feito pra ler rolando a tela do " +
                    "celular."
            "diferenca entre protagonista e antagonista" in q ->
                "O protagonista é o personagem central da " +
                    "história, quem a gente acompanha. O " +
                    "antagonista é quem se opõe a ele — nem " +
                    "sempre é um vilão, pode ser um rival ou um " +
                    "obstáculo."
            "diferenca entre anime original e adaptacao" in q ->
                "Anime original nasce direto como anime, sem " +
                    "obra anterior. Adaptação vem de outra obra, " +
                    "como mangá, light novel ou jogo."
            "diferenca entre anime em lancamento e anime finalizado" in q ->
                "Em lançamento ainda está saindo episódio novo. " +
                    "Finalizado já teve todos os episódios " +
                    "exibidos, dá pra maratonar sem esperar."
            "diferenca entre naruto e naruto shippuden" in q ->
                "Naruto é a primeira fase, com ele criança na " +
                    "vila. Naruto Shippuden é a continuação, " +
                    "depois de um salto de tempo, com ele mais " +
                    "velho e a história mais pesada. Pra " +
                    "entender tudo, começa pelo Naruto."
            else -> null
        }
    }

    // ---------- caixinha só pedida, em pt-BR ----------
    val generoPt = mapOf(
        "Action" to "Ação", "Adventure" to "Aventura",
        "Comedy" to "Comédia", "Drama" to "Drama",
        "Fantasy" to "Fantasia", "Horror" to "Terror",
        "Romance" to "Romance", "Sci-Fi" to "Ficção científica",
        "Slice of Life" to "Cotidiano", "Sports" to "Esporte",
        "Mystery" to "Mistério", "Supernatural" to "Sobrenatural",
        "Psychological" to "Psicológico",
        "Thriller" to "Suspense", "Mecha" to "Mecha",
        "Music" to "Música",
    )

    fun generosPt(genres: List<String>): String =
        genres.joinToString(", ") { generoPt[it] ?: it }

    fun formatoPt(format: String?): String? = when (
        format?.uppercase()
    ) {
        "MOVIE" -> "Filme"
        "TV" -> "Série"
        "TV_SHORT" -> "Série curta"
        "OVA" -> "OVA"
        "ONA" -> "ONA"
        "SPECIAL" -> "Especial"
        "MUSIC" -> "Música"
        else -> format
    }

    fun statusPt(status: String?): String? = when (
        status?.uppercase()
    ) {
        "FINISHED" -> "Finalizado"
        "RELEASING" -> "Em lançamento"
        "NOT_YET_RELEASED" -> "Ainda não estreou"
        "CANCELLED" -> "Cancelado"
        "HIATUS" -> "Em pausa"
        else -> status
    }

    fun kindPt(kind: ReiLinkKind): String = when (kind) {
        ReiLinkKind.THREAD -> "Tópico do fórum"
        ReiLinkKind.FORUM -> "Fórum"
        ReiLinkKind.REVIEW -> "Review"
        ReiLinkKind.REVIEWS -> "Reviews"
        ReiLinkKind.ACTIVITY -> "Atividade"
        ReiLinkKind.EXTERNAL -> "Link"
    }

    /** Card da resposta: sem sinopse em inglês colada (só sai
     * quando o usuário pediu sinopse/história — e aí quem
     * traduz é o fluxo de sinopse pt-BR, nunca o texto cru),
     * formato/status em pt-BR. Gêneros internos ficam como
     * estão (filtro), a exibição traduz via [generosPt]. */
    fun cardLimpo(card: AiAnimeCard): AiAnimeCard {
        val detail = card.detail
            ?.substringBefore("\nSinopse do AniList (em inglês):")
            ?.substringBefore("\nAniList synopsis (in English):")
            ?.replace(" · MOVIE", " · Filme")
            ?.replace(" · TV_SHORT", " · Série curta")
            ?.replace(" · TV", " · Série")
            ?.replace(" · SPECIAL", " · Especial")
            ?.takeIf { it.isNotBlank() }
        // statusLabel é código interno (FINISHED/RELEASING):
        // quem exibe traduz com statusPt, aqui não mexe.
        return card.copy(detail = detail)
    }

    /** Caixinhas só do tipo pedido: nota não traz fórum/review,
     * reviews não traz feed, e assim por diante. Sem pedido de
     * comunidade, nenhuma caixinha nova aparece. */
    fun caixinhasPedidas(
        raw: String,
        boxes: List<ReiLinkBox>,
    ): List<ReiLinkBox> {
        if (boxes.isEmpty()) return boxes
        val q = norm(raw)
        val querForum = listOf(
            "forum", "topico", "discussao", "discussoes",
            "o que a galera achou", "o que o pessoal achou",
            "comentarios", "comentando", "galera", "pessoal",
            "curtiu", "achando", "comunidade",
        ).any { it in q }
        val querReview = "review" in q || "resenha" in q
        val querFeed = "feed" in q || "atividade" in q
        if (!querForum && !querReview && !querFeed) {
            // Nota/episódios/recomendação: caixinha de
            // comunidade não foi pedida, não aparece.
            return boxes.filter {
                it.kind == ReiLinkKind.EXTERNAL
            }
        }
        return boxes.filter { box ->
            when (box.kind) {
                ReiLinkKind.THREAD, ReiLinkKind.FORUM -> querForum
                ReiLinkKind.REVIEW, ReiLinkKind.REVIEWS -> querReview
                ReiLinkKind.ACTIVITY -> querFeed
                ReiLinkKind.EXTERNAL -> true
            }
        }
    }

    // ---------- loop de retry ----------
    fun ehRetry(raw: String): Boolean =
        norm(raw).trim() in setOf(
            "tenta de novo", "tentar de novo", "tenta ai",
            "tenta outra vez", "de novo",
        )

    /** Retry que devolve a MESMA falha não oferece retry de
     * novo: reconhece que já tentou, mantém o card sem inglês
     * e oferece outro caminho (nota/reviews). */
    fun quebraLoopRetry(
        raw: String,
        session: ReiIaSession,
        reply: ReiIaReply,
    ): ReiIaReply {
        if (!ehRetry(raw)) return reply
        // Pausa do AniList e pendencia viva: tentar de
        // novo e a acao certa, nao loop pra quebrar.
        if ("pediu uma pausa" in norm(reply.text) ||
            reply.context?.pendingSlotRequest != null
        ) {
            return reply
        }
        val ultima = session.history.lastOrNull { !it.fromUser }
            ?: return reply
        val mesmaFalha = listOf(
            "nao consegui traduzir a sinopse",
            "nao consegui comparar",
            "nao achei",
        ).any { trecho ->
            trecho in norm(reply.text) && trecho in norm(ultima.text)
        } || norm(reply.text).take(80) == norm(ultima.text).take(80)
        if (!mesmaFalha) return reply
        val titulo = reply.cards.firstOrNull()?.title
            ?: session.context.communityTitle
            ?: session.focusTitle
        val texto = if ("traduzir a sinopse" in norm(reply.text)) {
            "Tentei de novo e continua sem tradução da sinopse" +
                (titulo?.let { " de $it" } ?: "") +
                " — não vou colar em inglês nem inventar. " +
                "O card fica aí; quer a nota ou as reviews dele?"
        } else {
            "Tentei de novo e deu no mesmo resultado, então " +
                "não vou ficar repetindo. Me fala o nome de " +
                "outro jeito, ou pede a nota ou as reviews" +
                (titulo?.let { " de $it" } ?: "") + "."
        }
        return reply.copy(
            text = texto,
            chips = if (titulo != null) {
                listOf(
                    "Qual a nota de $titulo?",
                    "Reviews de $titulo",
                )
            } else {
                listOf("Recomenda um anime pra hoje")
            },
        )
    }
}
