package com.reianix.reianix_local.data.reiia

/** Acao real preparada pelo Rei: so executa
 * apos confirmacao do usuario na tela, com
 * verificacao do resultado. Nunca fingida. */
data class ReiAcaoPreparada(
    val tipo: String,
    val animeId: Long,
    val titulo: String,
) {
    val favoritar: Boolean
        get() = tipo == TIPO_FAVORITAR

    companion object {
        const val TIPO_FAVORITAR = "favoritar"
        const val TIPO_DESFAVORITAR = "desfavoritar"
    }
}

/** Pedido de acao reconhecido na fala. */
data class ReiPedidoAcao(
    val favoritar: Boolean,
    val termo: String?,
)

object ReiAcao {

    /**
     * "favorita X", "adiciona X aos favoritos",
     * "remove X dos favoritos", "desfavorita
     * esse" etc. Pergunta sobre favoritos
     * ("quais sao meus favoritos") nao e acao.
     * Recebe a pergunta normalizada.
     */
    /**
     * Multi-pedido (QA 2026-12-27): acao junto
     * de outro pedido nao sequestra a
     * mensagem; quem responde e o fluxo multi
     * (numerada prepara a acao no item dela).
     */
    fun ehMultiPedido(qNorm: String): Boolean {
        val q = qNorm.trim()
        if (ReiRespostaCurta
                .segmentarNumeradas(q).size >= 2 ||
            Regex(
                "(?:^|\\s)\\d{1,2}[.)]\\s+",
            ).findAll(q).count() >= 2
        ) return true
        // Acao + outro pedido na mesma frase:
        // "favorita X e recomenda romance",
        // "remove Y e me fala a nota de Z".
        return Regex(
            "\\b(e|tambem|depois|alem disso)\\b" +
                "[^.?!]{0,30}\\b(recomenda|" +
                "recomendar|indica|indicar|" +
                "sugere|sugerir|nota|sinopse|" +
                "quantos|quantas|qual|quais|" +
                "o que|me fala|fala sobre|" +
                "procura|buscar|busca|pesquisa|" +
                "vale a pena|generos?)\\b",
        ).containsMatchIn(q) ||
            Regex(
                "\\b(recomenda|indica|sugere|" +
                    "me fala|qual|quais|quantos|" +
                    "quantas|o que)\\b[^.?!]{0,60}" +
                    "\\b(e|tambem|depois)\\b" +
                    "[^.?!]{0,30}\\b(favorita|" +
                    "favoritar|desfavorita|" +
                    "adiciona|remove|tira)\\b",
            ).containsMatchIn(q)
    }

    private val verboAcao =
        "(favorita|favoritar|desfavorita|" +
            "desfavoritar|adiciona|adicionar|" +
            "coloca|colocar|remove|remover|" +
            "tira|tirar|exclui|excluir|salva|" +
            "salvar|poe)"

    /**
     * Acao negada (QA 10829): negacao antes
     * ("nao favorita X") E depois do verbo
     * ("favorita Horimiya nao", "adiciona X
     * aos favoritos nao", "favorita nao").
     * "Nao esquece de favoritar" e positivo.
     */
    fun acaoNegada(qNorm: String): Boolean {
        val q = qNorm.trim()
        if (Regex(
                "\\bnao (esquece|esqueca) de\\b",
            ).containsMatchIn(q)
        ) return false
        if (Regex(
                "\\b(nao|nunca|jamais|nem|sem|" +
                    "para de|pare de)\\b" +
                    "[^.?!]{0,25}\\b" +
                    verboAcao + "\\b",
            ).containsMatchIn(q)
        ) return true
        return Regex(
            "\\b" + verboAcao +
                "\\b[^.?!]{0,40}" +
                "\\b(nao|nunca|jamais)\\b",
        ).containsMatchIn(q)
    }

    /**
     * Negacao de acao de FAVORITO (QA 10829):
     * so essa intercepta com ack local. "Nao
     * quero que tira o segundo" e lote/lista
     * e segue o fluxo proprio dele.
     */
    fun acaoFavoritoNegada(qNorm: String): Boolean {
        val q = qNorm.trim()
        if (!acaoNegada(q)) return false
        if (Regex(
                "\\b(primeiro|segundo|terceiro|" +
                    "quarto|quinto|ultimo)\\b",
            ).containsMatchIn(q)
        ) return false
        return Regex(
            "\\b(favorita|favoritar|" +
                "desfavorita|desfavoritar|" +
                "favoritos?)\\b",
        ).containsMatchIn(q)
    }

    /**
     * Clausula de acao dentro de multi-clausula
     * (QA 10829): "favorita horimiya e
     * recomenda romance" -> "favorita
     * horimiya"; "recomenda romance, depois
     * remove toradora dos favoritos" -> a
     * segunda. Null sem acao ou com negacao.
     */
    fun clausulaAcao(qNorm: String): String? {
        val partes = qNorm.split(
            Regex(
                "\\s*(?:,|;|\\be\\b|\\btambem\\b|" +
                    "\\bdepois\\b|\\balem disso\\b)" +
                    "\\s*",
            ),
        ).map { it.trim() }
            .filter { it.isNotBlank() }
        if (partes.size < 2) return null
        return partes.firstOrNull {
            pedido(it) != null
        }
    }

    /**
     * Tira alegacao de acao do texto do
     * provedor (QA 10829): "preparei, confirma
     * no botao"/"ja favoritei" sem botao real
     * nunca fica na mensagem final. Quem
     * afirma acao e so o texto local com
     * acaoPreparada anexada.
     */
    fun semAlegacaoAcao(texto: String): String {
        fun alega(frase: String): Boolean =
            Regex(
                "\\b(preparei|confirma no botao|" +
                    "confirme no botao|" +
                    "ja favoritei|favoritei|" +
                    "desfavoritei|" +
                    "adicionei aos favoritos|" +
                    "tirei dos favoritos|" +
                    "removi dos favoritos)\\b",
            ).containsMatchIn(
                ReiRespostaCurta.norm(frase),
            )
        if (!alega(texto)) return texto
        // Preserva linhas/markdown: limpa so a
        // frase que alega, linha a linha.
        return texto.lineSequence().map { linha ->
            linha.split(Regex("(?<=[.!?])\\s+"))
                .filter { !alega(it) }
                .joinToString(" ").trim()
        }.filter { it.isNotBlank() }
            .joinToString("\n").trim()
    }

    fun pedido(qNorm: String): ReiPedidoAcao? {
        val q = qNorm.trim()
        // Negacao nao vira acao (QA 10829):
        // antes ("nao favorita X") e depois do
        // verbo ("favorita Horimiya nao").
        // Excecao: "nao esquece de favoritar"
        // e pedido positivo.
        if (acaoNegada(q)) return null
        // Interrogativa de informacao nao vira
        // acao: passado ("voce favoritou X?"),
        // hipotese ("se eu favoritar..."),
        // consequencia/capacidade ("o que
        // acontece se...", "da pra favoritar?")
        // e pergunta com "?" fora da forma
        // educada de pedido (pode/consegue/
        // quer + verbo). "Pode favoritar X?"
        // continua pedido.
        if (Regex(
                "\\b(favoritou|desfavoritou|" +
                    "adicionou|removeu|tirou|" +
                    "ja favoritou|ta favoritado|" +
                    "esta favoritado|esta nos " +
                    "favoritos|se eu favoritar|" +
                    "se eu adicionar|se eu remover|" +
                    "o que acontece|da pra " +
                    "favoritar|e possivel favoritar|" +
                    "por que favoritar|pra que " +
                    "favoritar|para que favoritar)\\b",
            ).containsMatchIn(q)
        ) return null
        val pedidoEducado = Regex(
            "\\b(pode|consegue|quer|quero)\\b" +
                "[^.?!]{0,20}\\b(favorita|" +
                "favoritar|desfavorita|" +
                "adiciona|remove|tira)\\b",
        ).containsMatchIn(q)
        if ("?" in q && !pedidoEducado) {
            return null
        }
        if (Regex(
                "^(qual|quais|quando|onde|como|" +
                    "por que|porque|quem|sera que|" +
                    "o que)\\b",
            ).containsMatchIn(q)
        ) return null
        if (q.contains("quais") ||
            q.contains("qual ") ||
            q.startsWith("qual") ||
            q.contains("quantos") ||
            q.contains("meus favoritos?") ||
            q.contains("minha obra favorita") ||
            q.contains("meu anime favorito") ||
            q.startsWith("o que") ||
            q.startsWith("quem")
        ) return null
        val remover = Regex(
            "\\b(desfavorita|desfavoritar|" +
                "remove|remover|tira|tirar|exclui|" +
                "excluir)\\b[^.?!]{0,40}" +
                "\\b(favoritos?|minha lista)\\b|" +
                "\\b(desfavorita|desfavoritar)\\b",
        )
        val adicionar = Regex(
            "\\b(favorita|favoritar|adiciona|" +
                "adicionar|coloca|colocar|poe|por|" +
                "salva|salvar)\\b[^.?!]{0,40}" +
                "\\b(favoritos?|minha lista)\\b|" +
                "\\b(favorita|favoritar)\\b",
        )
        val favoritar = when {
            remover.containsMatchIn(q) -> false
            adicionar.containsMatchIn(q) -> true
            else -> return null
        }
        var termo = q
            .replace(
                Regex(
                    "\\b(favorita|favoritar|" +
                        "desfavorita|desfavoritar|" +
                        "adiciona|adicionar|coloca|" +
                        "colocar|remove|remover|" +
                        "tira|tirar|exclui|excluir|" +
                        "salva|salvar|poe)\\b",
                ),
                " ",
            )
            .replace(
                Regex(
                    "\\b(aos|nos|na|da|de|dos|das|" +
                        "o|a|os|as|um|uma|esse|essa|" +
                        "este|esta|aquele|aquela|ele|" +
                        "ela|pra mim|para mim|por favor|" +
                        "favoritos?|minha lista|anime|" +
                        "voce|consegue|pode|quer|quero|nao|esquece|esqueca)\\b",
                ),
                " ",
            )
            .replace(Regex("[?.!,]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (termo.length < 2) termo = ""
        return ReiPedidoAcao(
            favoritar = favoritar,
            termo = termo.takeIf { it.isNotBlank() },
        )
    }
}
