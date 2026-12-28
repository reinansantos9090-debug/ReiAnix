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

    fun pedido(qNorm: String): ReiPedidoAcao? {
        val q = qNorm.trim()
        // Negacao nao vira acao (QA): "nao
        // favorita X", "nunca remove Y dos
        // favoritos", "sem favoritar".
        // Excecao: "nao esquece de favoritar"
        // e pedido positivo.
        val naoEsquece = Regex(
            "\\bnao (esquece|esqueca) de\\b",
        ).containsMatchIn(q)
        if (!naoEsquece && Regex(
                "\\b(nao|nunca|jamais|nem|sem|" +
                    "para de|pare de)\\b" +
                    "[^.?!]{0,25}\\b(favorita|" +
                    "favoritar|desfavorita|" +
                    "desfavoritar|adiciona|" +
                    "adicionar|coloca|colocar|" +
                    "remove|remover|tira|tirar|" +
                    "exclui|excluir|salva|salvar|" +
                    "poe)\\b",
            ).containsMatchIn(q)
        ) return null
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
