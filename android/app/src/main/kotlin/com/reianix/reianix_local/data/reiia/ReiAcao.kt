package com.reianix.reianix_local.data.reiia

/** Acao real preparada pelo Rei: so executa
 * apos confirmacao do usuario na tela, com
 * verificacao do resultado. Nunca fingida. */
data class ReiAcaoPreparada(
    val tipo: String,
    val animeId: Long,
    val titulo: String,
    /** Valor do poder: id do item, tag do
     * idioma, nome novo ou "temp:ep". */
    val valor: String = "",
) {
    val favoritar: Boolean
        get() = tipo == TIPO_FAVORITAR

    /** Rotulo do botao de confirmacao. */
    val rotuloConfirmar: String
        get() = when (tipo) {
            TIPO_FAVORITAR -> "Confirmar favoritar"
            TIPO_DESFAVORITAR ->
                "Confirmar tirar dos favoritos"
            TIPO_WALLPAPER ->
                "Confirmar trocar wallpaper"
            TIPO_AVATAR -> "Confirmar trocar avatar"
            TIPO_MOLDURA ->
                "Confirmar trocar moldura"
            TIPO_IDIOMA -> "Confirmar trocar idioma"
            TIPO_NOME_PERFIL ->
                "Confirmar trocar nome"
            TIPO_MARCAR_ASSISTIDO ->
                "Confirmar marcar assistido"
            TIPO_MINHA_LISTA_ADD ->
                "Confirmar adicionar à Minha Lista"
            TIPO_MINHA_LISTA_REMOVE ->
                "Confirmar tirar da Minha Lista"
            else -> "Confirmar"
        }

    companion object {
        const val TIPO_FAVORITAR = "favoritar"
        const val TIPO_DESFAVORITAR = "desfavoritar"
        const val TIPO_WALLPAPER = "wallpaper"
        const val TIPO_AVATAR = "avatar"
        const val TIPO_MOLDURA = "moldura"
        const val TIPO_IDIOMA = "idioma"
        const val TIPO_NOME_PERFIL = "nome_perfil"
        const val TIPO_MARCAR_ASSISTIDO =
            "marcar_assistido"
        const val TIPO_MINHA_LISTA_ADD =
            "minha_lista_add"
        const val TIPO_MINHA_LISTA_REMOVE =
            "minha_lista_remove"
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
                    "de forma alguma|de maneira " +
                    "alguma|de jeito algum|de " +
                    "hipotese alguma|em hipotese " +
                    "alguma|nem pensar)\\b",
            ).containsMatchIn(q)
        ) return false
        val sinonimo = Regex(
            "\\b(de jeito nenhum|de forma " +
                "nenhuma|de maneira nenhuma|" +
                "de forma alguma|de maneira " +
                "alguma|de jeito algum|de " +
                "hipotese alguma|em hipotese " +
                "alguma|forma alguma|maneira " +
                "alguma|hipotese alguma|nem " +
                "pensar|nem a pau|nem " +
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
            // Sinonimo forte no escopo do
            // verbo nega: colado antes ("de
            // forma alguma favorita", "em
            // hipotese alguma favorita",
            // "nem pensar em favoritar") ou
            // rabo depois ("favorita Horimiya
            // de jeito nenhum"). Sinonimo de
            // outro objeto nao nega a acao.
            val sinonimoPat =
                "(de jeito nenhum|de forma " +
                    "nenhuma|de maneira " +
                    "nenhuma|de forma alguma|" +
                    "de maneira alguma|de " +
                    "jeito algum|de hipotese " +
                    "alguma|em hipotese alguma|" +
                    "forma alguma|maneira " +
                    "alguma|hipotese alguma|" +
                    "nem pensar|nem a pau|nem " +
                    "sonhando|nao mesmo|jamais|" +
                    "nunca)"
            if (Regex(
                    "\\b" + sinonimoPat +
                        " (em |mais |quero |" +
                        "queria )?(voce )?" +
                        verboAcao + "\\b|" +
                        "\\b" + verboAcao +
                        "\\b.*\\b" + sinonimoPat +
                        "( isso| esse| essa)?$",
                ).containsMatchIn(clausula)
            ) return true
            // Negacao antes do verbo so na
            // frase verbal (QA 10837 B2: o
            // norm do cerebro apaga a virgula,
            // entao "nao quero romance
            // favorita Horimiya" e negacao de
            // romance + acao positiva, nao
            // negacao da acao). Nega: "nao
            // favorita", "nao quero que voce
            // favorita", "nao quero favoritar",
            // "nao vai/pode favoritar", "para
            // de favoritar", "sem favoritar".
            if (Regex(
                    "\\b(nao|nem|nunca|jamais) " +
                        "(quero que (voce )?|" +
                        "queria que (voce )?|" +
                        "quero |queria |vai |pode |" +
                        "deve |precisa |faz |faca |" +
                        "e (pra|para) |(pra|para) )?" +
                        "(voce )?" + verboAcao +
                        "\\b|" +
                        "\\b(para de|pare de|" +
                        "nada de|sem) " +
                        verboAcao + "\\b",
                ).containsMatchIn(clausula)
            ) return true
            // Negacao depois do verbo: rabo
            // negado a qualquer distancia
            // ("favorita ... Horimiya, nao",
            // "favorita Horimiya nao quero"),
            // mas "nao" + outro titulo/objeto
            // nao nega ("favorita Horimiya
            // nao Toradora" prepara Horimiya).
            if (Regex(
                    "\\b" + verboAcao +
                        "\\b.*\\bnao( mesmo)?$|" +
                        "\\b" + verboAcao +
                        "\\b.*\\bnao quero" +
                        "( isso| esse| essa)?$|" +
                        "\\b" + verboAcao +
                        "\\b.*\\bnao (faz|faca|" +
                        "vai|pode|deve|precisa)" +
                        "( isso)?$|" +
                        "\\b" + verboAcao +
                        "\\b.*\\bnao " +
                        "(obrigado|valeu)$",
                ).containsMatchIn(clausula)
            ) return true
            // Cancelamento depois do verbo no
            // fluxo real sem pontuacao (QA
            // 10837 B2): "favorita Horimiya
            // esquece isso", "deixa pra/para
            // la", "cancela isso" negam a
            // acao. "Esquece o romance" (outro
            // objeto) nao cancela a acao.
            if (Regex(
                    "\\b" + verboAcao +
                        "\\b.*\\b(esquece isso|" +
                        "esquece esse pedido|" +
                        "cancela isso|cancela esse " +
                        "pedido|desconsidera isso|" +
                        "ignora isso|deixa (pra|para) " +
                        "la|deixa quieto|para com " +
                        "isso)\\b|" +
                        "\\b" + verboAcao +
                        "\\b.*\\b(esquece|cancela|" +
                        "desconsidera)$|" +
                        // Rabo amplo (QA 10839 B2):
                        // "cancela ai", "esquece ai",
                        // "mudei de ideia", "deixa
                        // isso pra la", "nao quero
                        // mais" depois do verbo.
                        "\\b" + verboAcao +
                        "\\b.*\\b((cancela|esquece|" +
                        "desconsidera|ignora|anula) " +
                        "ai|mudei de ideia|deixa " +
                        "isso (pra|para) la|deixa " +
                        "isso quieto|deixa ai|" +
                        "desisti|nao quero mais" +
                        "( isso| esse| essa)?$)",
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
                if (Regex(
                        "^" + sinonimo.pattern +
                            "( mesmo| quero)?$",
                    ).containsMatchIn(trecho) ||
                    Regex(
                        "^(nao|nem|nunca|jamais)" +
                            "( mesmo| quero| faz|" +
                            " faca| vai| pode|" +
                            " deve| precisa|" +
                            " obrigado| valeu)?$|" +
                            "^(esquece|cancela|" +
                            "desconsidera|ignora|anula)" +
                            "( ai| isso| esse pedido)?$|" +
                            "^deixa( isso)?( pra la|" +
                            " para la| quieto| ai)?$|" +
                            "^mudei de ideia$|" +
                            "^nao quero mais" +
                            "( isso| esse| essa)?$|" +
                            "^desisti$|" +
                            "^para com isso$",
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
                        "tirei|removi|deixei|" +
                        "coloquei|marquei|registrei|" +
                        "salvei|retirei)\\b|" +
                        "\\bainda nao (foi|esta|ta) " +
                        "(favoritado|nos favoritos|" +
                        "entre (os|seus) favoritos)\\b",
                ).containsMatchIn(f) &&
                !Regex(
                    "\\b(ja (favoritei|ta|esta)|" +
                        "deixei preparado|" +
                        "ta nos favoritos)\\b",
                ).containsMatchIn(f)
            ) return false
            if (Regex(
                    "\\b(posso|consigo) (preparar|" +
                        "favoritar|adicionar|tirar|" +
                        "remover|colocar|deixar|" +
                        "marcar)\\b|" +
                        "\\bquer que eu (prepare|" +
                        "favorite|adicione|coloque|" +
                        "tire|remova|deixe|marque)\\b|" +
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
                    "dos fas)\\b",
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
                    "desfavoritei|" +
                    // Sinonimos QA 10837 B3:
                    // "Adicionei Horimiya pra
                    // voce", "Deixei/Coloquei
                    // Horimiya nos favoritos/
                    // como favorito", "foi
                    // favoritado", "ja esta
                    // entre seus favoritos",
                    // "agora faz parte dos
                    // favoritos", "e so
                    // confirmar no botao".
                    "(adicionei|coloquei|deixei|" +
                    "marquei|registrei|salvei) " +
                    "[^.?!]{0,60}(pra voce|" +
                    "para voce|nos favoritos|" +
                    "aos favoritos|nos seus " +
                    "favoritos|como favorito|" +
                    "na sua lista|na lista)|" +
                    "(adicionei|coloquei|tirei|" +
                    "removi|retirei|marquei)|" +
                    "ja (adicionei|coloquei|" +
                    "deixei|marquei|tirei|" +
                    "removi)|" +
                    "marquei como favorito|" +
                    "(tirei|removi|exclui|" +
                    "retirei) [^.?!]{0,60}" +
                    "(dos favoritos|da sua " +
                    "lista|pra voce|para voce)|" +
                    "saiu dos favoritos|entrou " +
                    "(pros|para os|nos|para os " +
                    "seus) favoritos|" +
                    "(ta|esta|ficou|foi) (nos|na " +
                    "lista de) favoritos|" +
                    "ja (ta|esta) nos favoritos|" +
                    "(foi|esta|ta|ficou|ja foi|" +
                    "ja esta) favoritado|" +
                    "(ja )?(esta|ta|ficou|foi|" +
                    "entrou) entre (os|seus) " +
                    "favoritos|entre seus " +
                    "favoritos|" +
                    "(agora )?faz parte (dos " +
                    "favoritos|dos seus " +
                    "favoritos|da sua lista)|" +
                    "(e so|so) (confirmar|" +
                    "clicar|apertar) (no|o) " +
                    "botao|confirmar no botao|" +
                    "nao (ta|esta) mais nos " +
                    "favoritos|" +
                    // QA 10839 B3: "agora e um
                    // dos seus favoritos", "ficou
                    // como favorito", "Pronto, X
                    // nos favoritos", "ja entrou
                    // na sua lista".
                    "um dos seus favoritos|" +
                    "(ficou|esta|ta|virou) como " +
                    "favorito|" +
                    "pronto[^.?!]{0,60}(nos " +
                    "favoritos|na sua lista)|" +
                    "nos (seus )?favoritos|" +
                    "(ja )?entrou [^.?!]{0,30}" +
                    "(na sua lista|nos seus " +
                    "favoritos)|" +
                    "(ja )?(esta|ta|ficou) na " +
                    "sua lista)\\b",
            ).containsMatchIn(f) && !(
                publico && !Regex(
                    "\\b(preparei|favoritei|" +
                        "deixei|confirma|adicionei|" +
                        "coloquei|marquei|seus " +
                        "favoritos|confirmar)\\b",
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
