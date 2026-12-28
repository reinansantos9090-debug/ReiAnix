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
     * Acao negada (QA 10829/10834): negacao
     * na CLAUSULA INTEIRA do verbo, sem
     * janela de caracteres — antes ("nao
     * favorita X", "de jeito nenhum
     * favorita X"), depois a qualquer
     * distancia ("favorita aquele anime de
     * romance que eu te falei ontem,
     * Horimiya, nao", "favorita Horimiya de
     * jeito nenhum") e sinonimos (nem
     * pensar, de forma/maneira nenhuma, nem
     * a pau, nao mesmo). Negacao em outra
     * clausula nao bloqueia ("nao quero
     * romance, favorita Horimiya";
     * "favorita Horimiya, nao Toradora").
     * "Nao esquece de favoritar" e positivo.
     */
    fun acaoNegada(qNorm: String): Boolean {
        val q = qNorm.trim()
        if (Regex(
                "\\bnao (esquece|esqueca|" +
                    "deixa|deixe) de\\b",
            ).containsMatchIn(q) &&
            !Regex(
                "\\b(de jeito nenhum|de forma " +
                    "nenhuma|de maneira nenhuma|" +
                    "nem pensar)\\b",
            ).containsMatchIn(q)
        ) return false
        val sinonimo = Regex(
            "\\b(de jeito nenhum|de forma " +
                "nenhuma|de maneira nenhuma|" +
                "nem pensar|nem a pau|nem " +
                "sonhando|nao mesmo|jamais|" +
                "nunca)\\b",
        )
        val clausulas = q.split(
            Regex(
                "\\s*(?:,|;|\\.|\\?|!|\\be\\b|" +
                    "\\btambem\\b|\\bdepois\\b|" +
                    "\\bmas\\b)\\s*",
            ),
        ).map { it.trim() }
            .filter { it.isNotBlank() }
        for ((i, clausula) in
            clausulas.withIndex()) {
            if (!Regex(
                    "\\b" + verboAcao + "\\b",
                ).containsMatchIn(clausula)
            ) continue
            // Sinonimo forte em qualquer ponto
            // da clausula do verbo nega.
            if (sinonimo.containsMatchIn(clausula)) {
                return true
            }
            // Negacao antes do verbo, clausula
            // inteira (sem janela).
            if (Regex(
                    "\\b(nao|nem|sem|para de|" +
                        "pare de|nada de)\\b" +
                        "[^.?!]*\\b" +
                        verboAcao + "\\b",
                ).containsMatchIn(clausula)
            ) return true
            // Negacao depois do verbo na mesma
            // clausula, qualquer distancia.
            if (Regex(
                    "\\b" + verboAcao +
                        "\\b[^.?!]*\\bnao\\b",
                ).containsMatchIn(clausula)
            ) return true
            // Rabo negado logo apos a clausula
            // do verbo: ", Horimiya, nao" /
            // ", nao quero" / ", esquece isso".
            // "nao Toradora" (outro titulo) nao
            // nega a acao pedida.
            val rabo = clausulas
                .drop(i + 1).take(2)
            for (trecho in rabo) {
                if (sinonimo.containsMatchIn(
                        trecho,
                    ) || Regex(
                        "^(nao|nem|nunca|jamais)" +
                            "( mesmo| quero| faz|" +
                            " faca| vai| pode|" +
                            " deve| precisa|" +
                            " obrigado| valeu)?$|" +
                            "^esquece( isso)?$|" +
                            "^deixa( pra la| quieto)?$",
                    ).containsMatchIn(trecho)
                ) return true
                // Titulo solto entre verbo e
                // negacao (", Horimiya, nao")
                // nao quebra o rabo; clausula
                // com outro pedido quebra.
                if (Regex(
                        "\\b(recomenda|indica|" +
                            "sugere|nota|sinopse|" +
                            "quantos|qual|quais)\\b",
                    ).containsMatchIn(trecho)
                ) break
            }
        }
        return false
    }

    /**
     * Negacao de acao de FAVORITO (QA
     * 10829/10834): so essa intercepta com
     * ack local — verbo de favorito ou
     * adicionar/remover ligado a favoritos/
     * minha lista, negado na clausula
     * inteira. "Nao quero que tira o
     * segundo" e lote/lista e segue o
     * fluxo proprio dele.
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
        ).containsMatchIn(q) || Regex(
            "\\b(adiciona|adicionar|coloca|" +
                "colocar|remove|remover|tira|" +
                "tirar|salva|salvar|poe)\\b" +
                "[^.?!]*\\b(minha lista)\\b",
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
        // Rabo negado depois da clausula
        // (", Horimiya, nao") nega a acao
        // mesmo separada por virgula
        // (QA 10834): confere a clausula
        // junto das duas seguintes.
        return partes.withIndex()
            .firstOrNull { (i, parte) ->
                pedido(parte) != null &&
                    !acaoNegada(
                        partes.drop(i).take(3)
                            .joinToString(", "),
                    )
            }?.value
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
        fun alega(frase: String): Boolean {
            val f = ReiRespostaCurta.norm(frase)
            // Negacao honesta e capacidade/
            // condicional nao sao alegacao:
            // "ainda nao favoritei", "nao mexi
            // nos favoritos", "posso preparar
            // pra voce confirmar", "se voce
            // confirmar no botao, eu favorito".
            if (Regex(
                    "\\b(ainda nao|nao|nunca) " +
                        "(favoritei|desfavoritei|" +
                        "preparei|mexi|adicionei|" +
                        "tirei|removi|deixei)\\b",
                ).containsMatchIn(f) &&
                !Regex(
                    "\\b(ja (favoritei|ta|esta)|" +
                        "deixei preparado|" +
                        "ta nos favoritos)\\b",
                ).containsMatchIn(f)
            ) return false
            if (Regex(
                    "\\b(posso|consigo|quer que " +
                        "eu) (preparar|favoritar|" +
                        "adicionar|tirar|remover)\\b|" +
                        "\\b(se|quando) voce " +
                        "confirmar\\b",
                ).containsMatchIn(f) &&
                !Regex(
                    "\\b(preparei|deixei|" +
                        "favoritei|ja ta|ja esta)\\b",
                ).containsMatchIn(f)
            ) return false
            // Favorito do publico/comunidade e
            // fato legitimo, nao acao no app.
            val publico = Regex(
                "\\bfavoritos? (do publico|da " +
                    "comunidade|de muita gente|" +
                    "dos fas)\\b|" +
                    "\\bentre os favoritos\\b",
            ).containsMatchIn(f)
            return Regex(
                "\\b(preparei|deixei (preparado|" +
                    "preparada|pronto|pronta|a " +
                    "acao)|ta preparado|esta " +
                    "preparado|ficou preparado|" +
                    "acao (preparada|pronta)|" +
                    "confirma (ai(?! se| qual)|" +
                    "no botao|na tela|pra " +
                    "executar|para executar)|" +
                    "confirme (ai|no botao|na " +
                    "tela)|clica(r)? no botao " +
                    "(de confirmar|que aparece)|" +
                    "aperta(r)? o botao (de " +
                    "confirmar|que aparece)|" +
                    "botao de confirmar|ja " +
                    "favoritei|favoritei|" +
                    "desfavoritei|(adicionei|" +
                    "coloquei) (aos|nos|na|pra " +
                    "voce)[^.?!]{0,20}" +
                    "(favoritos|lista|voce)|" +
                    "marquei como favorito|" +
                    "(tirei|removi|exclui) (dos|" +
                    "da|de)[^.?!]{0,20}" +
                    "(favoritos|lista)|" +
                    "saiu dos favoritos|entrou " +
                    "(pros|para os|nos) favoritos|" +
                    "(ta|esta|ficou|foi) (nos|na " +
                    "lista de) favoritos|" +
                    "ja (ta|esta) nos favoritos|" +
                    "nao (ta|esta) mais nos " +
                    "favoritos)\\b",
            ).containsMatchIn(f) && !(
                publico && !Regex(
                    "\\b(preparei|favoritei|" +
                        "deixei|confirma)\\b",
                ).containsMatchIn(f)
                )
        }
        if (!alega(texto)) return texto
        // Preserva linhas/markdown e o trecho
        // legitimo da frase: limpa so a
        // clausula que alega ("Deixei
        // preparado, confirma ai" sai inteiro;
        // "- **Horimiya**: ta nos favoritos
        // ja, indico pelo romance" mantem o
        // titulo e o motivo).
        return texto.lineSequence().map { linha ->
            linha.split(Regex("(?<=[.!?])\\s+"))
                .mapNotNull { frase ->
                    if (!alega(frase)) {
                        frase.trim()
                    } else {
                        val partes = frase.split(
                            Regex(
                                "\\s*(?:,|;|—|–)\\s*|:\\s+|" +
                                    "\\s+\\be\\b\\s+",
                            ),
                        ).map { it.trim() }
                            .filter {
                                it.isNotBlank() &&
                                    !alega(it)
                            }
                        partes.joinToString(", ")
                            .trim()
                            .takeIf {
                                it.isNotBlank()
                            }
                    }
                }.joinToString(" ").trim()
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
