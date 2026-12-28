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
    fun pedido(qNorm: String): ReiPedidoAcao? {
        val q = qNorm.trim()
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
                        "voce|consegue|pode|quer|quero)\\b",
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
