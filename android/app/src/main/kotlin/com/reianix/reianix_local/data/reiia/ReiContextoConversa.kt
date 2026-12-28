package com.reianix.reianix_local.data.reiia

/**
 * Memoria/contexto de conversa pro cerebro
 * online (outra IA sem excecoes, 2026-12-27):
 * ultimas trocas truncadas + referencias
 * resolvidas (aquele anime, segunda opcao,
 * como falei antes), sem enviar historico
 * privado inteiro, biblioteca ou memorias.
 * Quem chama ja aplicou o gate de rota
 * privada; aqui ainda saem falas privadas
 * pelo nome (favoritos/historico/memoria).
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
        val cards = ultima.cards.map { it.title }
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

    private fun falaPrivada(texto: String): Boolean {
        val t = ReiRespostaCurta.norm(texto)
        if (ReiFontes.rotaPrivada(t)) return true
        // Dado pessoal/familiar nao sai do
        // aparelho no resumo da conversa.
        return Regex(
            "\\b(minha irma|meu irmao|minha mae|" +
                "meu pai|minha familia|moro em|" +
                "meu nome|minha idade|meu aniversario|" +
                "minha casa|meu endereco)\\b",
        ).containsMatchIn(t)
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
            .filter { !falaPrivada(it.text) }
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
