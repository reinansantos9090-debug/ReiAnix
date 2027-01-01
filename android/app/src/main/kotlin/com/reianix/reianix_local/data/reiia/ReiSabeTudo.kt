package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.data.profile.ReiAnixArtPack

/**
 * Rei sabe-tudo (pedido do Reinan, 2026-12-29):
 * logica pura dos poderes aprovados e das
 * perguntas sobre os dados do usuario no app.
 * Catalogos conferidos no codigo: wallpapers
 * de ReiAnixArtPack, avatares/molduras das
 * telas de perfil e os 30 idiomas de
 * ReiAnixAppLocales. Nada aqui chama rede:
 * dado do usuario e poder sao locais, a
 * pergunta nem sai do aparelho.
 */
object ReiSabeTudo {

    const val TIPO_ESCOLHA = "escolha"
    const val TIPO_WALLPAPER = "wallpaper"
    const val TIPO_AVATAR = "avatar"
    const val TIPO_MOLDURA = "moldura"

    data class CardPersonalizacao(
        val tipo: String,
        val id: String,
        val nome: String,
        val imagem: String = "",
    ) {
        val chave: String get() = "$tipo:$id"
    }

    /** Avatares reais do perfil (id -> nome). */
    val AVATARES: List<CardPersonalizacao> =
        listOf(
            "pow" to "Fofinho",
            "moon" to "Feliz",
            "bolt" to "Amoroso",
            "game" to "Divertido",
            "cinema_raposa" to "Assistindo",
            "dormindo_tablet" to "Dorminhoco",
            "pipoca_gamer" to "Apaixonado",
            "filmando" to "Filmando",
            "fire" to "Estiloso",
            "apaixonado" to "Sonhando",
        ).map { (id, nome) ->
            CardPersonalizacao(
                TIPO_AVATAR, id, nome,
            )
        }

    /** Molduras reais do perfil (id -> nome). */
    val MOLDURAS: List<CardPersonalizacao> =
        listOf(
            "none" to "Sem moldura",
            "sakura" to "Sakura mágica",
            "gold" to "Dourada royal",
            "jardim_rosado" to "Jardim de sakura",
            "guirlanda_sakura" to
                "Guirlanda sakura",
            "dragao_tinta" to "Dragão negro",
        ).map { (id, nome) ->
            CardPersonalizacao(
                TIPO_MOLDURA, id, nome,
            )
        }

    /** Wallpapers reais do pacote de artes. */
    val WALLPAPERS: List<CardPersonalizacao>
        get() = ReiAnixArtPack.wallpapers.map {
            CardPersonalizacao(
                TIPO_WALLPAPER, it.id, it.title,
                ReiAnixArtPack.model(it),
            )
        }

    fun catalogo(
        tipo: String,
    ): List<CardPersonalizacao> = when (tipo) {
        TIPO_WALLPAPER -> WALLPAPERS
        TIPO_AVATAR -> AVATARES
        TIPO_MOLDURA -> MOLDURAS
        else -> emptyList()
    }

    fun nomeAvatar(id: String?): String? =
        AVATARES.firstOrNull { it.id == id }?.nome

    fun nomeMoldura(id: String?): String? =
        MOLDURAS.firstOrNull { it.id == id }?.nome

    fun nomeWallpaper(id: String?): String? =
        WALLPAPERS.firstOrNull {
            it.id == id
        }?.nome

    /**
     * Proximos cards sem repetir os ja
     * mostrados neste fluxo ("tem mais").
     * Vazio = ja mostrou o catalogo inteiro.
     */
    fun proximosCards(
        tipo: String,
        mostrados: Set<String>,
        quantidade: Int = 3,
    ): List<CardPersonalizacao> =
        catalogo(tipo)
            .filter { it.chave !in mostrados }
            .take(quantidade.coerceIn(1, 6))

    fun cardsEscolha(
    ): List<CardPersonalizacao> = listOf(
        CardPersonalizacao(
            TIPO_ESCOLHA, TIPO_WALLPAPER,
            "Wallpaper",
        ),
        CardPersonalizacao(
            TIPO_ESCOLHA, TIPO_AVATAR, "Avatar",
        ),
        CardPersonalizacao(
            TIPO_ESCOLHA, TIPO_MOLDURA, "Moldura",
        ),
    )

    /** 30 idiomas reais do app: tag -> nome. */
    val IDIOMAS: Map<String, String> = linkedMapOf(
        "pt-BR" to "português (Brasil)",
        "en" to "inglês",
        "es" to "espanhol",
        "ru" to "russo",
        "ja" to "japonês",
        "de" to "alemão",
        "ko" to "coreano",
        "zh-Hans" to "chinês simplificado",
        "it" to "italiano",
        "fr" to "francês",
        "id" to "indonésio",
        "pl" to "polonês",
        "tr" to "turco",
        "vi" to "vietnamita",
        "nb" to "norueguês",
        "th" to "tailandês",
        "uk" to "ucraniano",
        "fil" to "filipino",
        "nl" to "holandês",
        "ro" to "romeno",
        "cs" to "tcheco",
        "sv" to "sueco",
        "hi" to "hindi",
        "bn" to "bengali",
        "fi" to "finlandês",
        "el" to "grego",
        "ms" to "malaio",
        "hu" to "húngaro",
        "da" to "dinamarquês",
        "bg" to "búlgaro",
    )

    fun nomeIdioma(tag: String?): String? =
        IDIOMAS[tag] ?: IDIOMAS.entries
            .firstOrNull {
                it.key.equals(tag, true)
            }?.value

    private fun norm(q: String): String =
        ReiRespostaCurta.norm(q)
            .replace(Regex("[?!.,;:]+"), " ")
            .replace(Regex("\\s+"), " ").trim()

    private fun tem(
        q: String,
        vararg trechos: String,
    ): Boolean = trechos.any { it in q }

    private val VERBO_TROCA = listOf(
        "muda", "mudar", "troca", "trocar",
        "altera", "alterar", "coloca", "colocar",
        "poe", "por", "quero", "queria",
        "escolhe", "escolher", "usa", "usar",
        "aplica", "aplicar", "define", "definir",
    )

    private fun querTrocar(q: String): Boolean =
        VERBO_TROCA.any {
            Regex("\\b$it\\b").containsMatchIn(q)
        }

    /**
     * Pedido de personalizacao: "escolha"
     * (sem especificar), tipo direto, ou
     * item pelo nome real ("avatar fofinho").
     * Pergunta de opiniao ("Avatar e bom?")
     * nao entra: sem verbo de troca nem nome
     * de item com tipo, nao e pedido.
     */
    data class PedidoPersonalizacao(
        val tipo: String,
        val item: CardPersonalizacao? = null,
    )

    fun pedidoPersonalizacao(
        pergunta: String,
    ): PedidoPersonalizacao? {
        val q = norm(pergunta)
        if (q.isBlank()) return null
        val tipo = when {
            tem(
                q, "wallpaper", "papel de parede",
                "papeis de parede", "fundo do app",
                "fundo da tela",
            ) -> TIPO_WALLPAPER
            tem(q, "avatar", "foto de perfil",
                "foto do perfil") -> TIPO_AVATAR
            tem(q, "moldura") -> TIPO_MOLDURA
            else -> null
        }
        // Item pelo nome real, com ou sem o
        // tipo escrito ("avatar fofinho",
        // "quero o castelo violeta").
        val item = listOf(
            TIPO_AVATAR, TIPO_MOLDURA,
            TIPO_WALLPAPER,
        ).firstNotNullOfOrNull { t ->
            if (tipo != null && tipo != t) {
                null
            } else {
                catalogo(t).firstOrNull { card ->
                    val nome = norm(card.nome)
                    nome.length >= 4 && nome in q &&
                        !(tipo == null && nome in setOf(
                            "feliz", "assistindo",
                            "triste", "cinema",
                            "noite", "dia", "lua",
                        )) &&
                        (tipo == t || tem(
                            q, "troca", "trocar",
                            "muda", "mudar",
                            "coloca", "colocar",
                            "usa esse", "usar esse",
                            "poe esse", "quero esse",
                            "quero o", "quero a",
                        ))
                }
            }
        }
        if (item != null) {
            return PedidoPersonalizacao(
                item.tipo, item,
            )
        }
        if (tipo != null && querTrocar(q)) {
            return PedidoPersonalizacao(tipo)
        }
        // Sem especificar: "quero mudar meu
        // perfil", "muda minha personalizacao".
        if (querTrocar(q) && tem(
                q, "personalizacao",
                "meu perfil", "minha foto",
                "visual do app", "aparencia do perfil",
            )
        ) {
            return PedidoPersonalizacao(TIPO_ESCOLHA)
        }
        return null
    }

    /** "tem mais", "quero ver outro" no fluxo. */
    fun pedeMais(pergunta: String): Boolean {
        val q = norm(pergunta)
        return tem(
            q, "tem mais", "mostra mais",
            "mostrar mais", "quero ver outro",
            "quero ver outros", "ver outro",
            "ver outros", "outro ai", "mais opcoes",
            "outras opcoes", "quero outro",
            "quero outros", "mais um", "proximo",
            "proximos",
        )
    }

    /** Idioma pedido: "muda o app pra ingles". */
    fun pedidoIdioma(pergunta: String): String? {
        val q = norm(pergunta)
        if (!tem(
                q, "idioma", "lingua", "app pra",
                "app para", "traduz o app",
                "muda pra", "mudar pra", "muda para",
                "mudar para",
            )
        ) return null
        if (!querTrocar(q) && "idioma" !in q) {
            return null
        }
        return IDIOMAS.entries.firstOrNull {
            (_, nome) ->
            val n = norm(nome)
                .substringBefore(" (")
            Regex("\\b${Regex.escape(n)}\\b")
                .containsMatchIn(q)
        }?.key
    }

    /**
     * Nome novo do perfil: "muda meu nome
     * pra Rei", "meu nome agora e X".
     * Devolve o nome como a pessoa escreveu.
     */
    fun pedidoNomePerfil(
        pergunta: String,
    ): String? {
        val bruto = pergunta.trim()
        val q = norm(bruto)
        // "me chama de X, não de Y" corrige a forma
        // de tratamento na conversa; não é alteração do perfil.
        if (tem(q, "me chama de", "me chame de") &&
            tem(q, "nao de", "em vez de", "em vez")
        ) return null
        if (!tem(
                q, "meu nome", "nome do perfil",
                "nome no perfil", "me chama de",
                "me chame de",
            ) || !querTrocar(q) &&
            !tem(q, "me chama de", "me chame de",
                "agora e")
        ) return null
        val padroes = listOf(
            Regex(
                "(?i)(?:meu nome|nome do perfil|" +
                    "nome no perfil)\\s+" +
                    "(?:agora\\s+)?(?:é|e|pra|para|p/" +
                    "|vai ser|fica|será|sera)\\s+" +
                    "(.+)$",
            ),
            Regex(
                "(?i)(?:muda|mudar|troca|trocar|" +
                    "altera|alterar|coloca|colocar)" +
                    "\\s+(?:o\\s+)?(?:meu\\s+)?" +
                    "nome\\s+(?:pra|para|p/)\\s+(.+)$",
            ),
            Regex(
                "(?i)me\\s+cham[ae]\\s+de\\s+(.+)$",
            ),
        )
        val nome = padroes.firstNotNullOfOrNull {
            it.find(bruto)?.groupValues?.get(1)
        }?.trim()?.trim('.', '!', '?', '"', '\'')
            ?.take(40)?.trim()
        return nome?.takeIf { it.isNotBlank() }
    }

    data class PedidoAssistido(
        val episodio: Int?,
        val temporada: Int?,
    )

    /**
     * "marca o episodio 5 como assistido",
     * "ja assisti o ep 3 de X". Sem numero,
     * episodio null: o cerebro resolve pelo
     * contexto ou pergunta, sem inventar.
     */
    fun pedidoMarcarAssistido(
        pergunta: String,
    ): PedidoAssistido? {
        val q = norm(pergunta)
        // Pergunta comparativa de status ("já assisti X ou só
        // coloquei na lista?") consulta o progresso, não pede
        // para alterar o estado assistido.
        val consultaStatus = tem(
            q, "ou so coloquei na lista",
            "ou coloquei na lista",
            "ou so esta na lista",
            "ou so ta na lista",
            "ou apenas coloquei na lista",
            "ou so esta na biblioteca",
            "ou so ta na biblioteca",
        )
        if (consultaStatus) return null
        // "Nada que eu ja assisti" e filtro de recomendacao,
        // nao ordem para marcar um episodio como assistido.
        // Impede que o verbo "assisti" dentro da exclusao
        // transforme a recomendacao em acao local pendente.
        val recomendacaoExcluindoAssistidos = tem(
            q, "recomenda", "recomendar", "indica",
            "indicar", "sugere", "sugerir",
        ) && tem(
            q, "nada que eu ja assisti",
            "nada que eu ja vi",
            "que eu nao assisti",
            "que eu nao vi",
            "que nao tenha",
        )
        if (recomendacaoExcluindoAssistidos) return null
        val marca = tem(
            q, "marca como assistido",
            "marcar como assistido",
            "marca assistido", "marcar assistido",
            "marca que assisti", "marca que vi",
            "ja assisti", "ja vi o episodio",
            "ja vi o ep", "assisti o episodio",
            "assisti o ep", "terminei o episodio",
            "terminei o ep",
        ) || (tem(q, "assistido") &&
            tem(q, "marca", "marcar"))
        if (!marca) return null
        val ep = Regex(
            "\\b(?:episodio|ep)\\s*(\\d{1,4})\\b",
        ).find(q)?.groupValues?.get(1)?.toIntOrNull()
        val temp = Regex(
            "\\b(?:temporada|temp|t)\\s*(\\d{1,2})\\b",
        ).find(q)?.groupValues?.get(1)?.toIntOrNull()
        return PedidoAssistido(ep, temp)
    }

    /**
     * Adicionar/remover da Minha Lista pelo
     * nome: devolve true=adicionar. O titulo
     * e resolvido no cerebro (contexto ou
     * busca local), nunca chutado aqui.
     */
    fun pedidoMinhaLista(
        pergunta: String,
    ): Boolean? {
        val q = norm(pergunta)
        if (!tem(
                q, "minha lista", "favoritos",
                "favorito",
            )
        ) return null
        return when {
            tem(
                q, "tira", "tirar", "remove",
                "remover", "exclui", "excluir",
                "desfavorita", "desfavoritar",
            ) -> false
            tem(
                q, "adiciona", "adicionar",
                "coloca", "colocar", "poe",
                "favorita", "favoritar", "salva",
                "salvar", "guarda", "guardar",
            ) -> true
            else -> null
        }
    }

    /**
     * Titulo dito no pedido ("adiciona
     * Horimiya na minha lista", "ja assisti
     * o ep 3 de Horimiya"): resto da frase
     * sem verbo/objeto. Null = usar contexto.
     */
    fun tituloDoPedido(pergunta: String): String? {
        var q = norm(pergunta)
        q = q.replace(
            Regex(
                "\\b(adiciona|adicionar|coloca|" +
                    "colocar|poe|tira|tirar|" +
                    "remove|remover|exclui|" +
                    "excluir|favorita|favoritar|" +
                    "desfavorita|desfavoritar|" +
                    "salva|salvar|guarda|guardar|" +
                    "marca|marcar|como assistido|" +
                    "assistido|ja assisti|" +
                    "assisti|ja vi|terminei|" +
                    "minha lista|favoritos|" +
                    "favorito|episodio \\d+|" +
                    "ep \\d+|temporada \\d+|" +
                    "na|no|da|do|de|pra|para|" +
                    "o|a|os|as|um|uma|isso|esse|" +
                    "essa|ele|ela)\\b",
            ),
            " ",
        ).replace(Regex("\\s+"), " ").trim()
        return q.takeIf { it.length >= 2 }
    }

    /**
     * Poderes que o Reinan disse NAO criar:
     * o Rei responde a verdade curta e nao
     * promete executar. Devolve o nome do
     * poder pedido, ou null.
     */
    fun poderNaoAprovado(
        pergunta: String,
    ): String? {
        val q = norm(pergunta)
        if (!querTrocar(q) && !tem(
                q, "liga", "ligar", "desliga",
                "desligar", "ativa", "ativar",
                "abre", "abrir", "toca", "tocar",
                "reproduz", "da play", "aumenta",
                "diminui", "ajusta", "ajustar",
            )
        ) return null
        return when {
            tem(q, "tema claro", "tema escuro",
                "modo claro", "modo escuro") ->
                "o tema claro/escuro"
            tem(q, "notificacao",
                "notificacoes") &&
                tem(q, "episodio", "novo") ->
                "a notificação de novos episódios"
            tem(q, "autoplay",
                "proximo episodio automatico") ->
                "o autoplay do próximo episódio"
            tem(q, "velocidade") &&
                tem(q, "player", "video",
                    "episodio", "reproducao") ->
                "a velocidade do player"
            tem(q, "timer de sono",
                "temporizador de sono") ->
                "o timer de sono"
            tem(q, "tamanho da legenda",
                "legenda maior", "legenda menor") ->
                "o tamanho da legenda"
            tem(q, "minha nota", "nota pessoal",
                "dar nota", "da nota") ->
                "a nota pessoal"
            tem(
                q, "status assistindo",
                "marca como concluido",
                "marca como pausado",
                "marca como quero assistir",
                "status pra", "status para",
            ) -> "o status de acompanhamento"
            else -> null
        }
    }

    /**
     * Categoria de dado do usuario no app, ou
     * null. So com marca de posse/perfil:
     * opiniao e recomendacao de anime nao
     * sao sequestradas.
     */
    fun categoriaDadoUsuario(
        pergunta: String,
    ): String? {
        val q = norm(pergunta)
        if (q.isBlank()) return null
        // Recomendacao usando a biblioteca/
        // favoritos como fonte nao e pergunta
        // de dado: segue o fluxo de sempre.
        if (tem(
                q, "recomenda", "recomendar",
                "indica", "indicar", "sugere",
                "sugerir", "parecido com",
                "parecidos com",
            )
        ) return null
        // Onde fica/como usa e pergunta do app
        // (ficha), nao dado do usuario.
        if (tem(
                q, "onde fica", "onde ficam",
                "onde acho", "como uso",
                "como usar", "como faco",
                "como funciona", "como troco",
                "como mudo", "como adiciono",
                "como apago", "como excluo",
                "como tiro", "como continuo",
                "exporta", "publica",
                "manda pro grupo", "nota de",
                "ta na minha biblioteca",
                "esta na minha biblioteca",
            )
        ) return null
        val categoria = when {
            tem(
                q, "meu nome", "minha bio",
                "meu avatar", "minha moldura",
                "meu wallpaper", "meu papel de parede",
                "meu perfil", "minha foto de perfil",
                "qual meu nome", "como eu me chamo",
            ) -> "perfil"
            tem(
                q, "minhas estatisticas",
                "meu tempo assistido",
                "tempo que assisti",
                "horas assistidas",
                "quantos episodios eu assisti",
                "quantos episodios assisti",
                "quantos animes assisti",
                "minhas estatistica",
            ) -> "estatisticas"
            tem(
                q, "cenas favoritas",
                "minhas cenas", "cena favorita",
            ) -> "cenas"
            tem(
                q, "listas de acompanhamento",
                "lista de acompanhamento",
                "quero assistir", "estou assistindo",
                "animes pausados", "animes concluidos",
                "minha lista de assistindo",
            ) && tem(
                q, "minha", "meus", "minhas", "eu",
                "quais", "quantos",
            ) -> "acompanhamento" /* rota antiga com cards */
            tem(
                q, "minhas colecoes",
                "minha colecao", "colecoes que",
                "quais colecoes",
            ) -> "colecoes" /* rota antiga com cards */
            tem(
                q, "minhas conquistas",
                "meu nivel", "meu xp",
                "conquistas que", "meus trofeus",
            ) -> "conquistas"
            tem(
                q, "meu historico",
                "historico de reproducao",
                "o que eu assisti", "o que assisti",
                "ultimo anime que vi",
                "ultimo que assisti",
            ) -> "historico" /* rota antiga com cards */
            tem(
                q, "continuar assistindo",
                "onde eu parei", "onde parei",
            ) -> "continuar" /* rota antiga com cards */
            tem(
                q, "meus favoritos",
                "minha lista", "favoritos que tenho",
            ) && !tem(
                q, "adiciona", "adicionar", "tira",
                "tirar", "remove", "remover",
                "coloca", "colocar",
            ) -> "favoritos" /* rota antiga com cards */
            tem(
                q, "minha biblioteca",
                "animes da minha biblioteca",
                "o que tem na minha biblioteca",
                "quantos animes na biblioteca",
            ) -> "biblioteca" /* rota antiga com cards */
            tem(
                q, "idioma atual", "idioma do app agora",
                "qual idioma", "rei online esta",
                "rei online ta", "meus ajustes",
                "minhas configuracoes",
            ) -> "ajustes"
            else -> null
        }
        // Categorias que a rota antiga ja
        // responde com cards (biblioteca,
        // favoritos, colecoes, historico,
        // continuar, acompanhamento) nao
        // sao sequestradas pelo snapshot:
        // so o que faltava (perfil, tempo,
        // cenas, conquistas, ajustes).
        return categoria?.takeIf {
            it in setOf(
                "perfil", "estatisticas",
                "cenas", "conquistas",
                "ajustes",
            )
        }
    }

    /** Snapshot local, so dado real do aparelho. */
    data class DadosUsuario(
        val nome: String = "",
        val bio: String = "",
        val avatarNome: String? = null,
        val fotoPropria: Boolean = false,
        val molduraNome: String? = null,
        val wallpaperNome: String? = null,
        val wallpaperAplicado: Boolean = false,
        val animes: Int = 0,
        val episodiosDisponiveis: Int = 0,
        val episodiosConcluidos: Int = 0,
        val tempoAssistidoSegundos: Long = 0,
        val favoritos: List<String> = emptyList(),
        val colecoes: List<Pair<String, Int>> =
            emptyList(),
        val cenas: List<String> = emptyList(),
        val acompanhamento:
            Map<String, List<String>> = emptyMap(),
        val nivel: Int = 0,
        val xp: Int = 0,
        val conquistasDesbloqueadas: Int = 0,
        val conquistasTotal: Int = 0,
        val historico: List<String> = emptyList(),
        val continuar: List<String> = emptyList(),
        val biblioteca: List<String> = emptyList(),
        val idiomaTag: String? = null,
        val reiOnlineLigado: Boolean = false,
    )

    fun formatarTempo(segundos: Long): String {
        if (segundos <= 0) return "0 minutos"
        val horas = segundos / 3600
        val minutos = (segundos % 3600) / 60
        return when {
            horas > 0 && minutos > 0 ->
                "${horas}h ${minutos}min"
            horas > 0 -> "${horas}h"
            minutos > 0 -> "${minutos} minutos"
            else -> "menos de 1 minuto"
        }
    }

    private fun listaCurta(
        itens: List<String>,
        max: Int = 5,
    ): String {
        val mostrados = itens.take(max)
        val resto = itens.size - mostrados.size
        return mostrados.joinToString(", ") +
            if (resto > 0) {
                " e mais $resto"
            } else {
                ""
            }
    }

    /** Resposta factual curta, so o perguntado. */
    fun responderDado(
        categoria: String,
        d: DadosUsuario,
    ): String = when (categoria) {
        "perfil" -> buildString {
            append(
                if (d.nome.isNotBlank()) {
                    "Seu nome no perfil é ${d.nome}."
                } else {
                    "Você ainda não colocou nome " +
                        "no perfil."
                },
            )
            if (d.bio.isNotBlank()) {
                append(" Sua bio é: ${d.bio}")
            }
            append(
                when {
                    d.fotoPropria ->
                        " Seu avatar é uma foto sua."
                    d.avatarNome != null ->
                        " Seu avatar é o " +
                            "${d.avatarNome}."
                    else -> ""
                },
            )
            if (d.molduraNome != null) {
                append(
                    " Moldura: ${d.molduraNome}.",
                )
            }
            append(
                when {
                    d.wallpaperNome != null ->
                        " Wallpaper: " +
                            "${d.wallpaperNome}."
                    d.wallpaperAplicado ->
                        " Você tem um wallpaper " +
                            "aplicado."
                    else ->
                        " Você não tem wallpaper " +
                            "aplicado."
                },
            )
        }
        "estatisticas" ->
            "Você tem ${d.animes} animes e " +
                "${d.episodiosDisponiveis} " +
                "episódios na biblioteca, " +
                "${d.episodiosConcluidos} " +
                "episódios concluídos e " +
                "${formatarTempo(d.tempoAssistidoSegundos)} " +
                "assistidas."
        "favoritos" ->
            if (d.favoritos.isEmpty()) {
                "Sua Minha Lista está vazia: " +
                    "nenhum anime favoritado ainda."
            } else {
                "Na sua Minha Lista tem " +
                    "${d.favoritos.size}: " +
                    "${listaCurta(d.favoritos)}."
            }
        "colecoes" ->
            if (d.colecoes.isEmpty()) {
                "Você ainda não tem coleções."
            } else {
                "Você tem ${d.colecoes.size} " +
                    "coleções: " + d.colecoes
                    .take(6).joinToString(", ") {
                        "${it.first} (${it.second})"
                    } + "."
            }
        "cenas" ->
            if (d.cenas.isEmpty()) {
                "Você ainda não salvou nenhuma " +
                    "cena favorita."
            } else {
                "Você tem ${d.cenas.size} cenas " +
                    "favoritas: " +
                    "${listaCurta(d.cenas)}."
            }
        "acompanhamento" -> {
            val partes = d.acompanhamento
                .filterValues { it.isNotEmpty() }
                .map { (status, titulos) ->
                    "$status: ${titulos.size} " +
                        "(${listaCurta(titulos, 3)})"
                }
            if (partes.isEmpty()) {
                "Suas listas de acompanhamento " +
                    "estão vazias."
            } else {
                partes.joinToString(". ") + "."
            }
        }
        "conquistas" ->
            "Você está no nível ${d.nivel}, " +
                "com ${d.xp} de XP e " +
                "${d.conquistasDesbloqueadas} de " +
                "${d.conquistasTotal} conquistas " +
                "desbloqueadas."
        "historico" ->
            if (d.historico.isEmpty()) {
                "Seu histórico está vazio: nada " +
                    "reproduzido ainda."
            } else {
                "No seu histórico, o mais " +
                    "recente é: " +
                    "${listaCurta(d.historico)}."
            }
        "continuar" ->
            if (d.continuar.isEmpty()) {
                "Não tem nada em Continuar " +
                    "Assistindo agora."
            } else {
                "Em Continuar Assistindo tem: " +
                    "${listaCurta(d.continuar)}."
            }
        "biblioteca" ->
            if (d.animes == 0) {
                "Sua biblioteca está vazia: " +
                    "nenhum anime ainda."
            } else {
                "Sua biblioteca tem ${d.animes} " +
                    "animes e " +
                    "${d.episodiosDisponiveis} " +
                    "episódios" +
                    if (d.biblioteca.isNotEmpty()) {
                        ", como " +
                            "${listaCurta(d.biblioteca)}."
                    } else {
                        "."
                    }
            }
        "ajustes" ->
            "O idioma do app está em " +
                "${nomeIdioma(d.idiomaTag) ?: d.idiomaTag ?: "português (Brasil)"}" +
                " e o Rei online está " +
                if (d.reiOnlineLigado) {
                    "ligado."
                } else {
                    "desligado."
                }
        else -> ""
    }
}
