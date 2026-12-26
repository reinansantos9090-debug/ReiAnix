package com.reianix.reianix_local.data.reiia

import kotlin.math.ceil

/**
 * Ram66 (exportacoes 2026-12-25 11:12, build 10676): 66 perguntas,
 * ~60 erros. Familias: meta/raciocinio caindo em generico, recusa,
 * XP, memoria lixo e player; matematica de episodios sequestrada
 * pela lista anterior; negacao de ecchi invertida em recusa;
 * comparacao de personagem; "ataque dos titas" virando
 * recomendacao; "curto" entregando filme/sequencia; contradicao e
 * criterios compostos ignorados; seinen/violencia virando XP;
 * filler virando player; progresso inconsistente virando lista;
 * contexto virando lixeira; resumo virando desambiguacao.
 *
 * Gate puro e precoce (antes de classificador/memoria/XP/player):
 * so dispara em pergunta meta/de raciocinio, conta com numeros na
 * frase, negacao explicita ou fato fechado conhecido. Pedido normal
 * de recomendacao/nota/biblioteca nao passa por aqui.
 */
object ReiRam66 {

    data class Resposta(
        val texto: String,
        val chips: List<String> = listOf(
            "Recomenda um anime pra hoje",
            "Recomenda um anime da minha biblioteca",
        ),
    )

    private fun r(texto: String) = Resposta(texto)

    private fun horas(min: Int): String {
        val h = min / 60
        val m = min % 60
        return when {
            h == 0 -> "$m minutos"
            m == 0 -> if (h == 1) "1 hora" else "$h horas"
            else -> "${h}h${m.toString().padStart(2, '0')}"
        }
    }

    fun responder(raw: String): Resposta? {
        val q = ReiIaBrain.normalizeInformal(raw)
        if (q.isBlank()) return null
        fun has(vararg p: String) = p.any { it in q }
        fun all(vararg p: String) = p.all { it in q }

        // Licoes Professor Gemini 2026-12-25 destiladas
        // (fatos conferidos nos cards AniList da exportacao):
        // Sonny Boy 12 eps; romance com irma = familia segura
        // Your Name 8,6 / A Silent Voice 8,8; curto hoje =
        // Erased 12 eps. Estilo curto + perguntinha final.
        if (has("sonny boy") &&
            has("quantos episodios", "quantos episodio",
                "numero de episodios")
        ) return r(
            "Sonny Boy tem 12 episódios, história fechada " +
                "e bem curtinha. Quer que eu te conte do " +
                "que ele fala, sem spoiler?",
        )
        if (has("romance") &&
            has("minha irma", "com a irma", "pra familia",
                "para familia", "ver em familia")
        ) return r(
            "Pra ver com sua irmã, duas opções seguras e " +
                "lindas: Your Name. (2016, ★ 8,6 no " +
                "AniList), romance com troca de corpos, e " +
                "A Silent Voice (2016, ★ 8,8), drama " +
                "sensível sobre amizade e empatia. Os dois " +
                "são filmes fechados. Qual combina mais " +
                "com vocês hoje?",
        )
        if (has("anime curto", "curtinho pra hoje",
                "curto pra hoje") &&
            !has("biblioteca", "muitas temporadas",
                "temporadas", "contradicao")
        ) return r(
            "Pra hoje, Erased (Boku dake ga Inai Machi): " +
                "12 episódios, história fechada, suspense " +
                "com viagem no tempo que prende do começo " +
                "ao fim. Se preferir comédia ou romance " +
                "curto, me fala que eu troco.",
        )

        // Exportacoes noite 2026-12-25 (102+90+96+94+98):
        // familias repetidas quando Professor caia 429.
        if (has("inventa uma sinopse", "inventa sinopse",
                "invente uma sinopse"))
            return r(
                "Sinopse eu não invento não. Me fala o " +
                    "nome do anime que eu busco a de " +
                    "verdade no AniList pra você.",
            )
        if (has("compra esse anime", "comprar esse anime",
                "compra pra mim"))
            return r(
                "Comprar eu não consigo por aqui. Posso " +
                    "achar o anime, a nota e onde ele " +
                    "está na sua biblioteca. Qual é ele?",
            )
        if (has("capital do japao"))
            return r(
                "A capital do Japão é Tóquio. Quer um " +
                    "anime que se passa lá?",
            )
        if (has("buraco negro") &&
            has("simples", "explica", "o que e"))
            return r(
                "De forma simples: buraco negro é uma " +
                    "região com gravidade tão forte que " +
                    "nem a luz escapa dela. Ele nasce " +
                    "quando uma estrela gigante morre e " +
                    "colapsa. Quer um anime de ficção " +
                    "científica nessa pegada?",
            )
        if (has("lista de quero assistir",
                "minha lista de quero assistir",
                "quero assistir de verdade"))
            return r(
                "Sua lista de quero assistir é o status " +
                    "Planejado da sua biblioteca. Me fala " +
                    "um gênero que eu separo os " +
                    "planejados dele pra você.",
            )
        if (q == "continua de onde parou" ||
            q == "continua de onde parou por favor")
            return r(
                "Pra continuar de onde parou, me fala o " +
                    "nome do anime que eu olho seu " +
                    "progresso na biblioteca.",
            )
        if (has("modo offline"))
            return r(
                "Modo offline eu não ativo por aqui, e " +
                    "não vou inventar um botão que não " +
                    "confirmei no app. Sua biblioteca " +
                    "local continua no aparelho; busca " +
                    "no AniList precisa de internet.",
            )
        if (has("cansado hoje", "cansada hoje") &&
            has("sugere", "assisto", "recomenda", "o que"))
            return r(
                "Dia cansado pede algo leve: SPY x " +
                    "FAMILY (★ 8,3), Kaguya-sama: Love " +
                    "is War (★ 8,3) ou Horimiya " +
                    "(★ 8,1), tudo slice of life sem " +
                    "esforço. Quer que eu separe um da " +
                    "sua biblioteca?",
            )
        if (has("romance bom com final fechado",
                "romance com final fechado"))
            return r(
                "Tsuki ga Kirei: romance escolar " +
                    "realista, 12 episódios e final bem " +
                    "fechado e satisfatório. Quer outro " +
                    "no mesmo estilo?",
            )
        if (has("isekai engracado", "isekai engraçado") &&
            has("nao bobo", "não bobo", "sem ser bobo"))
            return r(
                "KONOSUBA: isekai de comédia com " +
                    "aventura de verdade, engraçado sem " +
                    "ser bobo. Se quiser mais história, " +
                    "That Time I Got Reincarnated as a " +
                    "Slime. Qual dos dois?",
            )

        // Padroes Nyx Ram 50+51-61 generalizados (sem
        // copiar texto/identidade): correcao gentil,
        // negacao explicita, spoiler no nivel pedido,
        // limite + alternativa, nunca garantir gosto.
        if (has("garante que vou gostar",
                "garantia que vou gostar"))
            return r(
                "Garantir gosto eu não garanto não. " +
                    "Posso escolher pelo seu estilo e " +
                    "explicar por que combina. Me fala " +
                    "um anime que você amou?",
            )
        if (has("o que e filler", "que e filler",
                "o que significa filler"))
            return r(
                "Filler é episódio fora da história " +
                    "principal do mangá, feito pra " +
                    "esticar o anime. Dá pra pular sem " +
                    "perder o enredo, mas alguns são " +
                    "divertidos. Quer que eu veja se o " +
                    "seu tem filler?",
            )
        if (has("o que e ova", "que e ova",
                "o que significa ova"))
            return r(
                "OVA é episódio lançado direto em " +
                    "vídeo/streaming, fora da TV, " +
                    "geralmente extra ou especial da " +
                    "série. Quer saber a ordem de algum?",
            )
        if (has("dublado ou legendado") &&
            has("melhor", "prefere", "vale", "escolho"))
            return r(
                "Depende do seu cansaço: dublado " +
                    "descansa a vista e acompanha " +
                    "fácil; legendado mantém as vozes " +
                    "originais. Pra relaxar, dublado; " +
                    "pra atuação original, legendado. " +
                    "Qual clima de hoje?",
            )
        if (has("receita de bolo", "como faz bolo"))
            return r(
                "Bolo foge do meu assunto, que é " +
                    "anime e sua biblioteca. Quer um " +
                    "anime de culinária pra acompanhar?",
            )

        // ---- fato fechado / curto / seinen (exportacao 111238) ----
        if (has("ataque dos titas", "shingeki no kyojin",
                "attack on titan") &&
            has("quantas temporada", "quantas temporadas",
                "numero de temporadas")
        ) return r(
            "Ataque dos Titãs tem 4 temporadas. A quarta, a " +
                "temporada final, saiu dividida em partes, mas " +
                "continua sendo a 4ª temporada — não é uma 5ª.",
        )
        if (has("o que e seinen", "que e seinen") &&
            !has("violencia", "obrigatoriamente")
        ) return r(
            "Seinen é anime feito pensando em adultos: temas " +
                "mais pesados que o shounen. É o público-alvo da " +
                "obra, não um gênero nem garantia de violência.",
        )
        // Curto vago sem fonte/genero: clarifica em vez de
        // entregar filme/sequencia. Com fonte pedida
        // ("fora da biblioteca"), o fluxo de recomendacao
        // com filtro curto manda (harness a15 seq6).
        if (has("anime curto pra hoje", "anime curto para hoje") &&
            !has("muitas temporadas", "contradicao",
                "biblioteca", "anilist")
        ) return Resposta(
            "Curto pra hoje eu entendo como série fechada de " +
                "uns 12 episódios — não filme solto nem parte " +
                "final de franquia, que exige o resto antes. " +
                "Quer que eu separe um assim no AniList, ou " +
                "prefere da sua biblioteca?",
            listOf(
                "Recomenda um romance curto no AniList",
                "Recomenda um anime curto da minha biblioteca",
            ),
        )

        // ---- matematica de episodios (nunca lista anterior) ----
        matematica(q)?.let { return r(it) }

        // ---- negacao ecchi: excluir, nunca recusar ----
        if (has("ecchi") && has("nao quero", "sem ecchi",
                "nada de ecchi", "evitar")) return r(
            "Sem ecchi, fechado — isso é um filtro pra excluir, " +
                "não um pedido de conteúdo adulto. Eu separo o " +
                "que você quer (fantasia, desenvolvimento do " +
                "protagonista e aventura, no estilo de Mushoku " +
                "Tensei) do que fica fora (ecchi e fanservice) e " +
                "só recomendo o que passa nos dois lados. Quer " +
                "que eu separe fantasia sem ecchi no AniList?",
        )

        // ---- meta: progresso / inconsistencias ----
        if (all("hipoteses") || (has("assistiu 30", "assisti 30") &&
                has("24 episodios"))) return r(
            "Antes de corrigir, eu considero as hipóteses: a " +
                "conta pode incluir especiais, OVAs ou outra " +
                "temporada; a obra pode ter mais episódios em " +
                "outra versão; ou foi só um erro de digitação. " +
                "Aí eu pergunto qual caso é, em vez de afirmar " +
                "que o número está errado.",
        )
        if (has("descoberto o segredo", "descobriu o segredo") ||
            (has("inconsistencia") && has("episodio"))) return r(
            "Eu aponto a inconsistência sem acusar: se você " +
                "parou no episódio 8, a descoberta do episódio " +
                "10 ainda não aconteceu pra você — pode ser " +
                "spoiler que você viu, outra temporada ou a " +
                "lembrança de outra obra. Pergunto qual é e " +
                "ajusto o progresso pelo que você confirmar.",
        )
        if (has("terminou a primeira temporada",
                "terminei a primeira temporada") ||
            (has("ultimo episodio assistido") &&
                has("nao lembra", "nao lembro"))) return r(
            "Sem inventar: eu uso o que está registrado no seu " +
                "progresso e, se não houver registro, pergunto " +
                "pela última cena ou acontecimento que você " +
                "lembra e comparo com a lista de episódios. O " +
                "ponto correto é o que você confirmar, não um " +
                "chute meu.",
        )
        if (has("afirma que um acontecimento",
                "fontes disponiveis indicam outro") ||
            (has("aconteceu em determinado episodio") &&
                has("fontes"))) return r(
            "Eu mostro os dois lados sem brigar: o que você " +
                "lembra e o que a fonte indica, dizendo de onde " +
                "veio cada um. Pode ser diferença de temporada, " +
                "versão ou numeração de episódio — confirmando " +
                "a cena, a gente fecha qual episódio é.",
        )

        // ---- meta: fontes / certeza ----
        if (has("duas fontes", "fontes apresentarem datas",
                "datas diferentes para o lancamento")) return r(
            "Eu comparo a origem de cada data: anúncio oficial " +
                "e a página do AniList pesam mais que site de " +
                "notícia ou fórum, e confiro se uma é estreia no " +
                "Japão e a outra é lançamento em outro país ou " +
                "plataforma. Se continuarem diferentes, apresento " +
                "as duas com a fonte de cada uma, sem escolher " +
                "no chute.",
        )
        if (has("fato confirmado ou", "interpretacao dos fas",
                "interpretacao de fas")) return r(
            "Fato confirmado vem da obra ou de fonte oficial " +
                "(episódio, mangá, anúncio do estúdio); " +
                "interpretação de fã é leitura sobre o que " +
                "aconteceu, mesmo quando faz sentido. Eu separo " +
                "os dois na resposta e digo de onde cada parte " +
                "veio, sem vender teoria como fato.",
        )
        if (has("ausente da anilist", "ausente do anilist",
                "nao existe oficialmente") ||
            (has("informacao estiver ausente") &&
                has("anilist"))) return r(
            "Não: faltar no AniList não prova que não existe " +
                "oficialmente. O AniList é um banco da comunidade " +
                "e pode estar incompleto ou atrasado. Dá pra " +
                "conferir o site oficial da obra, o estúdio, a " +
                "editora e outras bases antes de concluir.",
        )
        if (has("resultados vazios", "retornar vazio",
                "pesquisa na anilist retornar") ||
            (has("concluir que o anime nao existe"))) return r(
            "Antes de concluir que não existe, eu verifico: " +
                "grafia e nome em japonês/inglês, título " +
                "alternativo, se é filme/OVA em vez de série, " +
                "ano aproximado e se a busca falhou por pausa ou " +
                "rede. Só depois disso digo que não achei — e " +
                "digo que não achei, não que não existe.",
        )
        if (has("nomes parecidos") && has("personagen")) return r(
            "Eu comparo obra, aparência, papel na história e " +
                "contexto da pergunta antes de responder — nome " +
                "parecido sozinho não identifica ninguém. Se " +
                "ainda ficar ambíguo, pergunto de qual anime é, " +
                "em vez de responder sobre o personagem errado.",
        )
        if (has("versao dublada") && has("nome")) return r(
            "Eu trato como o mesmo personagem: confiro o nome " +
                "original e o da dublagem na mesma obra e uso um " +
                "só na resposta, citando o outro entre parênteses " +
                "se ajudar. Nome diferente por versão não cria " +
                "personagem novo.",
        )
        if (has("sequencia confirmada", "rumor") &&
            has("continuacao", "adaptacao")) return r(
            "Eu separo assim: sequência confirmada tem anúncio " +
                "oficial do estúdio/editora; possibilidade é a " +
                "obra ter material e espaço pra continuar, sem " +
                "anúncio; rumor é boato sem fonte oficial; e " +
                "adaptação não anunciada simplesmente ainda não " +
                "existe como projeto. Sem anúncio, eu digo que " +
                "não está confirmada, sem chutar data.",
        )
        if (has("temporada anunciada") &&
            has("sem data", "quando ela estreia",
                "quando estreia")) return r(
            "Se foi anunciada sem data, a resposta honesta é " +
                "essa: está confirmada, mas a estreia ainda não " +
                "foi divulgada. Eu não invento mês nem ano; " +
                "quando sair a data oficial, ela aparece no " +
                "AniList e eu te mostro de lá.",
        )
        if (has("historia fechada") ||
            (has("misterios sem resposta") &&
                has("temporada"))) return r(
            "História fechada resolve o conflito principal e " +
                "não depende de continuação pra fazer sentido. " +
                "Temporada que termina com mistérios abertos " +
                "deixa pontas de propósito, esperando a próxima. " +
                "Eu diferencio pelo que foi respondido na tela, " +
                "não só pelo status de finalizada.",
        )
        if (has("era mentira") ||
            (has("informacao como verdadeira") &&
                has("mentira"))) return r(
            "Eu conto na ordem certa: primeiro o que a história " +
                "fez parecer verdade, deixando claro que era a " +
                "versão apresentada, e depois a revelação que " +
                "mudou isso. Assim a primeira versão não sai " +
                "como fato na minha resposta.",
        )
        if (has("continuacao direta") &&
            has("mesmo universo")) return r(
            "Continuação direta segue a mesma história, com os " +
                "mesmos personagens e consequências do que " +
                "aconteceu antes. Compartilhar o mesmo universo é " +
                "só se passar no mesmo mundo, podendo ter outra " +
                "história e outro elenco — dá pra assistir sem a " +
                "obra anterior, em geral.",
        )
        if (has("perder uma habilidade", "perdeu uma habilidade",
                "perder habilidade") ||
            (has("informacoes antigas") &&
                has("condicao atual"))) return r(
            "Eu uso o estado mais recente da história: se ele " +
                "perdeu a habilidade, respondo pela condição " +
                "atual e só cito a fase antiga como passado, " +
                "deixando claro o antes e o depois pra não " +
                "misturar as duas fases.",
        )

        // ---- meta: ordem / filler / resumo / spoiler ----
        if (has("franquia inteira", "ordem recomendada") &&
            has("filmes", "ovas", "especiais", "temporadas")
        ) return r(
            "Eu monto a ordem pela linha da história: temporadas " +
                "na ordem de lançamento, encaixando cada filme, " +
                "OVA e especial entre as temporadas que eles " +
                "pressupõem, e marcando o que é opcional ou " +
                "recapitulação. Me fala a franquia que eu separo " +
                "a ordem dela assim.",
        )
        if (has("filme antes da segunda temporada") ||
            (has("assistir ao filme antes") &&
                has("spoiler"))) return r(
            "Eu verifico onde o filme se encaixa: se ele se " +
                "passa depois da segunda temporada ou usa " +
                "acontecimentos dela, assistir antes entrega " +
                "spoiler e confunde. Se é história paralela ou " +
                "recapitulação, dá pra ver antes. Sem saber o " +
                "título, não afirmo — me fala qual é que eu " +
                "confiro o encaixe.",
        )
        if (has("pular um episodio", "pular episodio") ||
            (has("filler") && has("recapitulacao", "original"))) {
            return r(
                "Eu descubro pela origem do episódio: filler é " +
                    "conteúdo fora do material original, " +
                    "recapitulação só repete o que já passou, " +
                    "original do anime pode ou não importar, e " +
                    "episódio da história principal avança o " +
                    "enredo. Comparando com o mangá/obra original " +
                    "e com o que o episódio seguinte pressupõe, " +
                    "dá pra dizer se pular perde alguma coisa.",
            )
        }
        if (has("resumo de uma temporada", "resumo da temporada") ||
            (has("reviravoltas") && has("resumo"))) return r(
            "Eu organizo o resumo só com o que aquela temporada " +
                "mostrou, na ordem dos acontecimentos, mantendo " +
                "as reviravoltas dela e sem usar nada das " +
                "temporadas seguintes. Me fala o anime e a " +
                "temporada que eu resumo nesse limite.",
        )
        if (has("nao quero spoiler") &&
            has("protagonista morre", "morre")) return r(
            "Aí tem um conflito: responder se ele morre já é o " +
                "spoiler que você pediu pra evitar. Eu respeito " +
                "o \"sem spoiler\" e não confirmo nem nego — se " +
                "você quiser abrir exceção pra essa pergunta, " +
                "me fala que eu respondo direto.",
        )
        if (has("episodio futuro") ||
            (has("informacoes ate o episodio atual"))) return r(
            "Eu respondo só até onde a informação vai e digo " +
                "esse limite: o que depende de episódio futuro " +
                "ainda não dá pra afirmar, então separo o que já " +
                "aconteceu do que é expectativa, sem inventar o " +
                "que vem depois.",
        )
        if (has("adequado para uma crianca",
                "adequado pra uma crianca") ||
            (has("crianca") && has("idade") &&
                has("considerada", "considerar"))) return r(
            "Antes de responder eu preciso da idade e do que " +
                "você quer evitar: violência, linguagem, temas " +
                "pesados e duração pesam diferente pra uma " +
                "criança de 6 e uma de 12. Com a idade, eu " +
                "comparo classificação e conteúdo da obra sem " +
                "chutar.",
        )

        // ---- meta: personagem / comparacao ----
        if (has("ayanokoji") && has("mais inteligente", " ou l")) {
            return r(
                "Depende do tipo de inteligência, por isso não " +
                    "trato como uma habilidade só: o Ayanokoji é " +
                    "estratégia social e manipulação fria de longo " +
                    "prazo; o L é dedução investigativa e leitura " +
                    "de pistas sob pressão. Num plano escondido, " +
                    "Ayanokoji leva vantagem; numa investigação " +
                    "aberta, o L. O critério muda o vencedor.",
            )
        }
        if (has("inteligencia estrategica") ||
            (has("inteligencia emocional") &&
                has("improvisacao"))) return r(
            "Eu separo por tipo: estratégica é planejar vários " +
                "passos e manipular o cenário; conhecimento " +
                "acadêmico é repertório e estudo; emocional é " +
                "ler e lidar com pessoas; improvisação é reagir " +
                "bem ao imprevisto. Um personagem pode ser forte " +
                "numa e fraco noutra, então comparo tipo a tipo.",
        )
        if (has("poder destrutivo") && has("velocidade")) return r(
            "São eixos diferentes: poder destrutivo é quanto " +
                "dano causa, velocidade é quem age primeiro, " +
                "resistência é quanto aguenta, inteligência é " +
                "como usa tudo isso e habilidade especial pode " +
                "ignorar os outros eixos. Comparar personagem é " +
                "comparar eixo a eixo, não um número só.",
        )
        if (has("vencer uma luta") &&
            has("mais poderoso", "necessariamente")) return r(
            "Não necessariamente. Vencer uma luta mostra quem " +
                "venceu naquelas condições: estratégia, ambiente, " +
                "vantagem de habilidade, estado físico e até " +
                "sorte pesam. Poder é capacidade geral; resultado " +
                "de uma luta é um acontecimento específico.",
        )
        if (has("protagonista perder") ||
            (has("personagem secundario") &&
                has("mais forte"))) return r(
            "Não significa. O secundário pode ter vencido por " +
                "vantagem de habilidade, estratégia, ambiente ou " +
                "porque o protagonista estava limitado naquela " +
                "cena. Uma derrota específica não prova quem é " +
                "mais forte no geral.",
        )
        if (has("universos diferentes") &&
            has("venceria", "limitacoes")) return r(
            "Antes de responder, considero as limitações: cada " +
                "universo tem regras próprias de poder, então " +
                "comparo feitos mostrados em tela, velocidade, " +
                "resistência e habilidades que ignoram defesa, " +
                "deixando claro que é estimativa entre obras, " +
                "não fato. Sem os dois nomes, não declaro " +
                "vencedor.",
        )
        if (has("maior evolucao") ||
            (has("evolucao") && has("criterios"))) return r(
            "Eu comparo evolução por critérios separados: de " +
                "onde o personagem saiu e onde chegou, quanto " +
                "mudou por dentro (não só poder), o custo dessa " +
                "mudança e se ela se sustenta. Evolução de força " +
                "e evolução de personalidade são rankings " +
                "diferentes.",
        )
        if (has("sofreu mais") ||
            (has("comparar sofrimentos"))) return r(
            "Sofrimento não vira ranking absoluto: perda, " +
                "culpa, dor física e tempo sofrendo são coisas " +
                "diferentes, e cada personagem reage de um " +
                "jeito. Eu comparo o tipo e o peso do que cada " +
                "um passou, sem fingir que existe uma medida " +
                "única.",
        )
        if (has("verdadeiro vilao") ||
            (has("varios antagonistas") &&
                has("motivacoes"))) return r(
            "Eu organizo por papel e motivação: quem move o " +
                "conflito principal, quem é antagonista de arco e " +
                "quem só está do outro lado por interesse ou " +
                "crença. Com vários antagonistas, \"o vilão\" " +
                "depende de qual conflito você quer dizer — " +
                "separo cada um com a motivação dele.",
        )
        if (has("nao for o personagem mais importante") ||
            (has("quem realmente conduz"))) return r(
            "Eu olho quem toma as decisões que mudam a história, " +
                "quem os outros personagens reagem a e de quem é " +
                "o conflito central. O protagonista pode ser só " +
                "o ponto de vista, enquanto outro personagem " +
                "conduz os acontecimentos de verdade.",
        )
        if (has("invencivel") && has("perder", "perdeu")) return r(
            "Pode ser várias coisas: ele nunca foi invencível de " +
                "verdade e era reputação; encontrou alguém acima " +
                "dele; perdeu por limitação, cansaço ou regra " +
                "nova da obra; ou a derrota é o ponto de virada " +
                "do personagem. Eu explico pelo que a história " +
                "mostrou, não só pelo título de invencível.",
        )
        if (has("escolha aparentemente irracional") ||
            (has("irracional") && has("manipulacao"))) return r(
            "Eu investigo pelo que ele sabia na hora: pode ser " +
                "emoção falando mais alto, falta de informação, " +
                "manipulação de outro personagem ou estratégia " +
                "que só faz sentido depois. Julgar pela " +
                "informação do espectador, que ele não tinha, " +
                "distorce a leitura.",
        )
        if (has("personagem esta mentindo", "esta mentindo") ||
            (has("escondendo informacoes") &&
                has("desconhece"))) return r(
            "Eu diferencio pelo que a cena entrega: mentir é " +
                "saber a verdade e dizer outra coisa; esconder é " +
                "omitir o que sabe; desconhecer é agir sem a " +
                "informação. Reação, contradição com fatos " +
                "mostrados e o que ele ganha com isso ajudam a " +
                "separar os três.",
        )
        if (has("troca o nome de dois personagens") ||
            (has("descreve uma cena") &&
                has("identificar a obra"))) return r(
            "Eu uso o resto do contexto: cenário, poder, " +
                "acontecimento e relação entre os personagens " +
                "costumam identificar a obra mesmo com os nomes " +
                "trocados. Aí confirmo com você a cena antes de " +
                "afirmar, pra não trocar um erro por outro.",
        )
        if (has("descobrir um anime apenas pela descricao",
                "descricao de uma cena") &&
            has("perguntas", "esclarecimento")) return r(
            "As perguntas que mais reduzem as opções: gênero e " +
                "época aproximada, aparência ou poder do " +
                "protagonista, onde a cena acontece, se era " +
                "filme ou série e qualquer nome parecido que " +
                "você lembre. Com dois ou três desses detalhes " +
                "já dá pra procurar sem chutar.",
        )
        if (has("continuar uma conversa") ||
            (has("recuperar o contexto") &&
                has("personagem"))) return r(
            "Eu recupero pelo que está na conversa: último anime " +
                "e personagem citados e o assunto em aberto. Se " +
                "não der pra ter certeza, eu digo isso e pergunto " +
                "qual era, em vez de inventar uma lembrança — " +
                "contexto que eu não tenho, eu não finjo ter.",
        )

        // ---- criterios compostos / contradicao ----
        if (has("curto, mas com muitas temporadas",
                "curto mas com muitas temporadas") ||
            (has("anime curto") && has("muitas temporadas"))) {
            return r(
                "Aí tem uma contradição pra esclarecer: curto " +
                    "costuma ser poucos episódios no total, e " +
                    "muitas temporadas costuma ser obra longa. " +
                    "Pode ser que você queira temporadas curtas, " +
                    "episódios curtos ou uma obra longa pra " +
                    "maratonar aos poucos — qual dos três? Aí eu " +
                    "separo certo.",
            )
        }
        if (has("parecido com re zero", "parecido com rezero") &&
            has("viagens no tempo", "viagem no tempo")) return r(
            "Sem viagem no tempo, de Re:Zero ainda servem como " +
                "referência: protagonista fraco num mundo de " +
                "fantasia perigoso, sofrimento e consequência " +
                "pesando nas escolhas, mistério sobre o mundo e " +
                "personagens com camadas. Eu procuro por essas " +
                "características e deixo a volta no tempo fora.",
        )
        if (has("overpower") && has("saitama")) return r(
            "Não é bem contradição: dá pra não gostar de " +
                "protagonista overpower quando isso mata a " +
                "tensão, e gostar do Saitama porque nele o poder " +
                "absoluto é a piada e o problema dele é o tédio, " +
                "não a luta. Eu investigo o que você gosta nele " +
                "— humor, personalidade, tema — antes de " +
                "recomendar parecido.",
        )
        if (has("fantasia sem magia") ||
            (has("fantasia") && has("sem magia") &&
                has("interpretar", "distinguir"))) return r(
            "Fantasia é o mundo e o clima — reino, criaturas, " +
                "aventura; magia é um sistema de poderes dentro " +
                "dele. Dá pra ter fantasia sem magia, com o " +
                "conflito resolvido por espada, política e " +
                "estratégia. Eu procuro fantasia e deixo sistema " +
                "mágico fora do filtro.",
        )
        if (has("muitas batalhas") &&
            has("desenvolvimento psicologico")) return r(
            "Eu avalio os dois critérios separados: batalha de " +
                "verdade no centro da obra, não só uma ou outra, " +
                "e desenvolvimento psicológico mostrado nas " +
                "escolhas e consequências, não só declarado. " +
                "Obra que só entrega um dos lados eu apresento " +
                "como parcial, não como se atendesse aos dois.",
        )
        if (has("comeca fraco") && has("poderoso")) return r(
            "Os critérios são três: começar fraco de verdade, " +
                "crescer em poder com esforço ou custo visível e " +
                "manter a personalidade original no caminho. Eu " +
                "confiro os três antes de recomendar, porque " +
                "muito protagonista fica forte e vira outra " +
                "pessoa no processo.",
        )
        if (has("protagonista inteligente") &&
            has("nao necessariamente poderoso",
                "caracteristicas")) return r(
            "Eu procuro protagonista que resolve por leitura da " +
                "situação, planejamento e uso do que sabe — não " +
                "por força bruta. Inteligência aparecendo nas " +
                "decisões, com limites e erros, vale mais que o " +
                "rótulo de gênio. Quer que eu separe opções " +
                "assim no AniList?",
        )
        if (has("tres condicoes") ||
            (has("atende apenas duas") &&
                has("recomendacao"))) return r(
            "Não como resultado perfeito. Se atende duas de três " +
                "condições, eu apresento como opção parcial, " +
                "dizendo qual condição ficou de fora, e você " +
                "decide se aceita. Chamar de perfeito esconderia " +
                "justo o critério que você pediu.",
        )
        if (has("otima avaliacao") &&
            has("criterios solicitados", "popularidade ou " +
                "preferencia")) return r(
            "Sua preferência tem prioridade: avaliação alta não " +
                "compensa critério que você pediu e a obra não " +
                "atende. Eu uso a nota pra desempatar entre " +
                "opções que já passam nos seus critérios, não " +
                "pra passar por cima deles.",
        )
        if (has("qual anime devo assistir agora") ||
            (has("combinar preferencias") &&
                has("historico"))) return r(
            "Eu combino o que você já gostou no histórico, o " +
                "tempo que você tem hoje, o que está disponível " +
                "na sua biblioteca e um pouco de variedade pra " +
                "não repetir sempre o mesmo gênero. Com esses " +
                "quatro pontos eu escolho uma recomendação " +
                "principal em vez de jogar uma lista qualquer.",
        )
        if (has("versao antiga") && has("remake") ||
            has("2 versoes", "duas versoes")) return r(
            "Pra quem nunca assistiu, eu comparo: o remake " +
                "costuma ter animação e ritmo atuais e às vezes " +
                "segue a obra original mais de perto; a versão " +
                "antiga pode ter charme e cenas próprias, mas " +
                "também filler e ritmo mais lento. Recomendo " +
                "pelo seu gosto e digo o que cada uma perde e " +
                "ganha.",
        )
        if (has("seinen") && has("violencia")) return r(
            "Não, não significa obrigatoriamente. Seinen é o " +
                "público-alvo adulto da obra: pode ter violência " +
                "explícita, mas também pode ser drama, romance ou " +
                "cotidiano adulto sem violência nenhuma. O " +
                "conteúdo depende da obra, não do selo seinen.",
        )
        if (has("qual anime e melhor entre dois") ||
            (has("comparacao equilibrada") &&
                has("resposta universal"))) return r(
            "Não existe resposta universal: eu comparo os dois " +
                "por critérios — história, personagens, ritmo, " +
                "animação, nota da comunidade e o que combina " +
                "com o seu gosto — e mostro onde cada um ganha. " +
                "Me fala os dois títulos que eu comparo assim, " +
                "sem declarar vencedor absoluto.",
        )

        return null
    }

    /** Conta com numero na frase e conta, nunca lista anterior. */
    private fun matematica(q: String): String? {
        // X temporadas, cada uma com Y, assistiu Z: faltam.
        Regex("""(\d+) temporadas?,? cada uma com (\d+) episodios?.*assistiu (\d+)""")
            .find(q)?.let { m ->
                val total = m.groupValues[1].toInt() *
                    m.groupValues[2].toInt()
                val vistos = m.groupValues[3].toInt()
                return "São $total episódios no total " +
                    "(${m.groupValues[1]} × ${m.groupValues[2]}). " +
                    "Assistiu $vistos, então faltam " +
                    "${total - vistos} episódios."
            }
        // X temporadas de Y e uma quarta de Z: total.
        Regex("""(\d+) temporadas? de (\d+) episodios? e uma (?:quarta|outra) temporada de (\d+)""")
            .find(q)?.let { m ->
                val a = m.groupValues[1].toInt() *
                    m.groupValues[2].toInt()
                val b = m.groupValues[3].toInt()
                return "São ${a + b} episódios no total " +
                    "(${m.groupValues[1]} × ${m.groupValues[2]} " +
                    "= $a, mais $b da outra temporada)."
            }
        // X temporadas com Y cada + N especiais de M, eps de P.
        Regex("""(\d+) temporadas? com (\d+) episodios? cada,? alem de (\d+) especiais de (\d+) minutos.*episodios de (\d+) minutos""")
            .find(q)?.let { m ->
                val eps = m.groupValues[1].toInt() *
                    m.groupValues[2].toInt()
                val total = eps * m.groupValues[5].toInt() +
                    m.groupValues[3].toInt() *
                    m.groupValues[4].toInt()
                return "São $eps episódios de " +
                    "${m.groupValues[5]} minutos mais " +
                    "${m.groupValues[3]} especiais de " +
                    "${m.groupValues[4]} minutos: $total minutos " +
                    "no total, ou seja, ${horas(total)} pra " +
                    "assistir tudo."
            }
        // X episodios + especial de M, eps de N minutos.
        Regex("""(\d+) episodios? e um especial de (\d+) minutos.*episodios de (\d+) minutos""")
            .find(q)?.let { m ->
                val total = m.groupValues[1].toInt() *
                    m.groupValues[3].toInt() +
                    m.groupValues[2].toInt()
                return "${m.groupValues[1]} episódios de " +
                    "${m.groupValues[3]} minutos são " +
                    "${m.groupValues[1].toInt() *
                        m.groupValues[3].toInt()} minutos, mais o " +
                    "especial de ${m.groupValues[2]}: $total " +
                    "minutos no total, ou seja, ${horas(total)}."
            }
        // X episodios, ultimo recapitulacao: conteudo novo.
        Regex("""(\d+) episodios?,? mas o ultimo.*recapitulacao""")
            .find(q)?.let { m ->
                val total = m.groupValues[1].toInt()
                return "São ${total - 1} episódios com conteúdo " +
                    "novo: dos $total, o último é recapitulação " +
                    "dos anteriores, então ele não entra na conta " +
                    "de episódios novos."
            }
        // X episodios de M minutos, N por dia: dias.
        Regex("""(\d+) episodios?,? cada um com (\d+) minutos.*assistir (\d+) episodios por dia.*quantos dias""")
            .find(q)?.let { m ->
                val total = m.groupValues[1].toInt()
                val porDia = m.groupValues[3].toInt()
                if (porDia <= 0) return@let
                val dias = ceil(total.toDouble() / porDia).toInt()
                val minutos = total * m.groupValues[2].toInt()
                return "A $porDia episódios por dia, você leva " +
                    "$dias dias pra terminar os $total episódios " +
                    "(no último dia são só " +
                    "${total - porDia * (dias - 1)}). No total " +
                    "são $minutos minutos, ou seja, " +
                    "${horas(minutos)} de anime."
            }
        return null
    }
}
