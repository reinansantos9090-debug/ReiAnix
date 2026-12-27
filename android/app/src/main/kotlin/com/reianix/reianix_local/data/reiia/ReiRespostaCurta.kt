package com.reianix.reianix_local.data.reiia

import java.text.Normalizer

/**
 * Resposta curta e multi-numerada (prints do
 * Reinan, 2026-12-27): o Rei respondia longo
 * citando pesquisa paralela/fonte, oferecia
 * alternativa violenta quando a pessoa disse
 * sem violencia e, numa multi-pergunta
 * numerada, respondia so um item. Aqui ficam
 * as regras puras e testaveis: segmentar os
 * itens preservando numero/ordem, filtro real
 * de sem-violencia so quando pedido, tetos
 * baixos por padrao e completar a saida
 * numerada sem vazar item no outro.
 */
object ReiRespostaCurta {

    data class ItemNumerado(
        val numero: Int,
        val texto: String,
    )

    const val TETO_TOKENS_PADRAO = 900
    const val TETO_CHARS_PADRAO = 1100
    const val TETO_TOKENS_DETALHE = 1600
    const val TETO_CHARS_DETALHE = 1500

    /** Minusculas sem acento, espacos simples. */
    fun norm(texto: String): String =
        Normalizer.normalize(
            texto.lowercase(),
            Normalizer.Form.NFD,
        ).replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("\\s+"), " ").trim()

    /**
     * Segmenta multi-pergunta numerada ("2. ...
     * 3. ...") preservando numero e ordem.
     * Item unico ("1. quero romance") nao e
     * multi. Numeros precisam crescer; texto
     * antes do primeiro item so vale se for
     * intro curta sem pergunta propria.
     */
    fun segmentarNumeradas(
        raw: String,
    ): List<ItemNumerado> {
        val marcador = Regex(
            "(?m)(?:^|\\n)\\s*(\\d{1,2})[.)]\\s+",
        )
        var achados = marcador.findAll(raw).toList()
        if (achados.size < 2) {
            // Forma colada numa linha so:
            // "2. ...? 3. ...? 4. ...?"
            val inline = Regex(
                "(?:^|(?<=[?.!])\\s+)" +
                    "(\\d{1,2})[.)]\\s+",
            )
            achados = inline.findAll(raw).toList()
        }
        if (achados.size < 2) return emptyList()
        val antes = raw.substring(
            0, achados.first().range.first,
        ).trim()
        if (antes.contains('?') ||
            antes.length > 80
        ) return emptyList()
        val itens = achados.mapIndexed { i, m ->
            val inicio = m.range.last + 1
            val fim = achados.getOrNull(i + 1)
                ?.range?.first ?: raw.length
            ItemNumerado(
                numero = m.groupValues[1].toInt(),
                texto = raw.substring(inicio, fim)
                    .trim().replace(
                        Regex("\\s+"), " ",
                    ),
            )
        }
        if (itens.any { it.texto.isBlank() }) {
            return emptyList()
        }
        val numeros = itens.map { it.numero }
        if (numeros.zipWithNext().any {
                (a, b) -> b <= a
            }
        ) return emptyList()
        return itens
    }

    /**
     * "Sem violencia/gore/sangue" vira filtro
     * real SO quando a pessoa pedir (nao gosta,
     * nao quer, sem, nada de, odeia). Pedir
     * pesada/gore nao dispara; nao ha proibicao
     * geral de violencia.
     */
    fun pedeSemViolencia(texto: String): Boolean {
        val q = norm(texto)
        if (Regex(
                "\\b(quero|manda|recomenda|indica|" +
                    "gosto|adoro|curto)\\b[^.?!]{0,30}" +
                    "\\b(violencia|gore|sangue|" +
                    "pesado|pesada)\\b",
            ).containsMatchIn(q) &&
            !Regex(
                "\\b(sem|nao|nada de|odeia|odeio)\\b" +
                    "[^.?!]{0,20}\\b(violencia|gore|" +
                    "sangue)\\b",
            ).containsMatchIn(q)
        ) return false
        return Regex(
            "\\b(sem|nada de|nenhuma|nenhum|" +
                "nao gosta de|nao gosto de|" +
                "nao quer|nao quero|nao curte|" +
                "nao curto|odeia|odeio|detesta|" +
                "detesto|evita|evitar|dispensa|" +
                "longe de)\\b[^.?!]{0,25}" +
                "\\b(violencia|violento|violenta|" +
                "gore|sangue|sangrento|" +
                "sangrenta|porradaria)\\b",
        ).containsMatchIn(q) ||
            Regex(
                "\\b(violencia|gore|sangue)\\b" +
                    "\\s+(nao|nunca|jamais)\\b",
            ).containsMatchIn(q)
    }

    /** Generos que saem do card quando a pessoa
     * pediu sem violencia. */
    val GENEROS_VIOLENTOS = setOf("Action", "Horror")

    /**
     * Card violento pelo genero ou pelo detalhe
     * (gore/sangue/violencia explicitos). Sem
     * dado nenhum nao afirma nada: quem chama
     * decide dizer curto que nao confirma.
     */
    fun cardViolento(
        generos: List<String>,
        detalhe: String?,
    ): Boolean {
        if (generos.any { g ->
                GENEROS_VIOLENTOS.any {
                    it.equals(g.trim(), true)
                }
            }
        ) return true
        val d = norm(detalhe.orEmpty())
        return Regex(
            "\\b(gore|sangue|violencia|" +
                "violento|violenta|sangrento)\\b",
        ).containsMatchIn(d)
    }

    /** Detalhe pedido de verdade (excecao do
     * teto curto), nao o "por que" comum. */
    fun pedeDetalhe(texto: String): Boolean {
        val q = norm(texto)
        return Regex(
            "\\b(detalhado|detalhada|detalhes|" +
                "explica tudo|explicacao completa|" +
                "resposta completa|bem explicado|" +
                "aprofund|passo a passo|" +
                "tudo que voce consegue|" +
                "todas as coisas que voce|" +
                "lista completa|completo|completa)\\b",
        ).containsMatchIn(q)
    }

    /**
     * Pergunta que pede explicacao por natureza
     * (por que, diferenca, como funciona): o Rei
     * explica mesmo sem pedirem explicacao, e o
     * tamanho acompanha a explicacao necessaria
     * em vez de regra fixa engessar o modelo.
     */
    fun precisaExplicacao(texto: String): Boolean {
        val q = norm(texto)
        return Regex(
            "\\b(por que|porque|qual a diferenca|" +
                "diferenca entre|como funciona|" +
                "o que significa|o que e|explica|" +
                "vale a pena|compensa|melhor que|" +
                "sempre melhor)\\b",
        ).containsMatchIn(q)
    }

    /** Fonte citada so quando pedida pelo nome
     * ou com "so pelo/usa so o". */
    fun pedeFonte(texto: String): Boolean {
        val q = norm(texto)
        return Regex(
            "\\b(anilist|kitsu|wikipedia|" +
                "wikidata|fonte|fontes)\\b",
        ).containsMatchIn(q)
    }

    /** Teto de tokens da chamada pelo prompt:
     * padrao baixo; detalhe/capacidades e
     * multi-numerada sao a excecao. */
    fun tetoTokens(prompt: String): Int {
        val itens = segmentarNumeradas(prompt)
        return when {
            itens.size >= 2 ->
                (500 + itens.size * 220)
                    .coerceAtMost(2200)
            pedeDetalhe(prompt) ||
                precisaExplicacao(prompt) ->
                TETO_TOKENS_DETALHE
            else -> TETO_TOKENS_PADRAO
        }
    }

    /** Teto de caracteres da resposta final. */
    fun tetoCaracteres(prompt: String): Int {
        val itens = segmentarNumeradas(prompt)
        return when {
            itens.size >= 2 ->
                (400 + itens.size * 320)
                    .coerceAtMost(2800)
            pedeDetalhe(prompt) ||
                precisaExplicacao(prompt) ->
                TETO_CHARS_DETALHE
            else -> TETO_CHARS_PADRAO
        }
    }

    /**
     * Instrucao do turno (prompt online e
     * ferramenta): curto natural sem engessar,
     * responde tudo, explica sem pedirem,
     * tamanho conforme a explicacao, sem
     * alternativa nao pedida e sem citar
     * fonte/pesquisa paralela sem pedido.
     */
    fun instrucaoCurta(pergunta: String): String {
        // Regra que ajuda, sem engessar modelo
        // inteligente (ordem do Reinan): curto e
        // natural por padrao, responde tudo que
        // foi perguntado, explica o porque mesmo
        // sem pedirem explicacao, e o tamanho e
        // curto ou grande dependendo da
        // explicacao necessaria.
        val base = "Responda curto e natural por " +
            "padrao, do seu jeito variado de " +
            "falar (eu sugiro, eu indico, eu " +
            "recomendo), sem template fixo e sem " +
            "regra de tamanho engessando: o " +
            "tamanho e curto ou grande " +
            "dependendo da explicacao " +
            "necessaria. Responda tudo " +
            "que foi perguntado e explique o " +
            "porque mesmo sem pedirem explicacao, " +
            "sem enrolar. Pergunta de sim ou nao, " +
            "vale a pena ou indicar: seja direto " +
            "primeiro (sim ou nao) e explique o " +
            "motivo. Nao ofereca alternativa que " +
            "nao foi pedida nem que fira o que a " +
            "pessoa disse que nao gosta. Nao cite " +
            "fonte nem pesquisa paralela se a " +
            "pessoa nao pediu a fonte. " +
            "Recomendacao: motivo de cada titulo, " +
            "curto e ligado ao criterio da " +
            "pessoa. Conteudo adulto explicito: " +
            "recusa curta, sem alternativa " +
            "inventada. Se pedirem anime pesado, " +
            "gore ou terror, recomende normal, " +
            "sem sermao e sem recusar."
        return if (pedeSemViolencia(pergunta)) {
            base + " A pessoa pediu sem " +
                "violencia: nao indique titulo " +
                "violento nem com gore/sangue; " +
                "se o titulo citado tem " +
                "violencia, seja direto com nao " +
                "e explique o motivo, sem " +
                "oferecer alternativa nao " +
                "pedida; se nao der para " +
                "confirmar, diga curto que nao " +
                "confirma."
        } else {
            base
        }
    }

    /**
     * Tira frase que cita fonte/pesquisa
     * paralela quando a fonte nao foi pedida.
     * Fonte pedida fica intacta.
     */
    fun limparFonteNaoPedida(
        texto: String,
        pergunta: String,
    ): String {
        if (pedeFonte(pergunta)) return texto
        val frases = texto.split(
            Regex("(?<=[.!?])\\s+|\\n+"),
        ).map { it.trim() }.filter {
            it.isNotBlank()
        }
        val limpas = frases.filterNot { frase ->
            val f = norm(frase)
            "pesquisa paralela" in f ||
                Regex(
                    "\\b(segundo|de acordo com|" +
                        "pesquisei|achei|busquei|" +
                        "consultei|na fonte|" +
                        "fonte:)\\b[^.?!]{0,30}" +
                        "\\b(anilist|kitsu|" +
                        "wikipedia|wikidata)\\b",
                ).containsMatchIn(f)
        }
        return if (limpas.isEmpty()) {
            texto
        } else {
            limpas.joinToString(" ")
        }
    }

    /**
     * Confere a saida multi-numerada: reconstrói
     * na mesma ordem/numeros, 1-2 frases por
     * item, item faltante/falho vira aviso
     * curto no numero dele (nunca some nem
     * vaza pro item vizinho).
     */
    fun completarNumeradas(
        resposta: String?,
        itens: List<ItemNumerado>,
        falhas: Map<Int, String> = emptyMap(),
    ): String {
        val blocos = mutableMapOf<Int, String>()
        val texto = resposta.orEmpty()
        val marcador = Regex(
            "(?m)(?:^|\\n)\\s*(\\d{1,2})[.)]\\s+",
        )
        val achados = marcador.findAll(texto).toList()
        achados.forEachIndexed { i, m ->
            val numero = m.groupValues[1].toInt()
            val inicio = m.range.last + 1
            val fim = achados.getOrNull(i + 1)
                ?.range?.first ?: texto.length
            val bloco = texto.substring(inicio, fim)
                .trim().replace(Regex("\\s+"), " ")
            if (bloco.isNotBlank() &&
                numero !in blocos
            ) {
                blocos[numero] = bloco
            }
        }
        return itens.joinToString("\n") { item ->
            val bruto = blocos[item.numero]
            val corpo = when {
                !bruto.isNullOrBlank() ->
                    limitarFrases(bruto, 3)
                falhas[item.numero] != null ->
                    falhas.getValue(item.numero)
                else ->
                    "Não consegui responder esse " +
                        "item agora."
            }
            "${item.numero}. $corpo"
        }
    }

    /** Corta em no maximo [max] frases completas. */
    fun limitarFrases(
        texto: String,
        max: Int,
    ): String {
        val frases = texto.split(
            Regex("(?<=[.!?])\\s+"),
        ).map { it.trim() }.filter {
            it.isNotBlank()
        }
        if (frases.size <= max) return texto.trim()
        return frases.take(max).joinToString(" ")
    }
}
