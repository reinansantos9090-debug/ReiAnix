package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Classificador de intenção leve (sinal auxiliar do Brain).
 * Casos são paráfrases FORA dos exemplos embutidos — se um caso
 * daqui virar exemplo de treino, troque-o por paráfrase nova,
 * senão o teste vira decoreba. Teste JVM manual (regra do
 * AGENTS.md): não dispara sozinho no CI.
 */
class ReiIntentClassifierTest {

    private fun intentOf(q: String): ReiIntent =
        ReiIntentClassifier.classify(q).intent

    @Test
    fun `parafrases de cada intencao classificam certo`() {
        val cases = mapOf(
            ReiIntent.RECOMENDACAO to listOf(
                "me arruma alguma coisa legal pra ver essa noite",
                "quero um romance bem fofinho pra assistir com calma",
                "to sem nada pra assistir me ajuda ai",
            ),
            ReiIntent.COMUNIDADE to listOf(
                "o que o pessoal ta achando do episodio novo",
                "como ta a nota dele la no anilist",
                "mais topicos dele ai por favor",
            ),
            ReiIntent.CONTEXTO_CONTINUACAO to listOf(
                "manda mais uns ai por favor",
                "e o terceiro daquela lista",
                "volta pra lista que voce mostrou antes",
            ),
            ReiIntent.CAPACIDADE to listOf(
                "o que voce consegue fazer aqui dentro do app",
                "sem internet voce ainda responde",
                "voce consegue me recomendar um romance",
            ),
            ReiIntent.FACTUAL to listOf(
                "quantos episodios faltam pra terminar esse anime",
                "em que ano esse anime foi lancado",
                "quem e o autor da obra original",
            ),
            ReiIntent.OPINIAO to listOf(
                "na sua opiniao esse anime vale meu tempo",
                "esse anime merece todo esse hype",
                "mais ou menos esse anime ne",
            ),
            ReiIntent.SOCIAL to listOf(
                "oi rei tudo bem por ai",
                "valeu demais pela ajuda de hoje",
                "boa noite rei ate amanha",
            ),
            ReiIntent.AJUDA_APP to listOf(
                "como eu adiciono uma pasta nova no app",
                "onde eu acho os animes que ja vi",
                "o video nao ta abrindo aqui o que eu faco",
            ),
            ReiIntent.MEMORIA to listOf(
                "guarda ai que eu prefiro anime dublado",
                "apaga tudo que voce guardou de mim",
                "nao esquece que eu odeio spoiler",
            ),
            ReiIntent.OUTRO to listOf(
                "qual a capital da italia",
                "me passa uma receita de bolo",
                "meu bolo de romance deu errado de novo",
            ),
        )
        for ((expected, questions) in cases) {
            for (q in questions) {
                assertEquals("$q -> $expected", expected, intentOf(q))
            }
        }
    }

    @Test
    fun `confiante so acima do limiar e da margem`() {
        val strong = ReiIntentClassifier.classify(
            "me recomenda um romance de fora da biblioteca",
        )
        assertEquals(ReiIntent.RECOMENDACAO, strong.intent)
        assertTrue("conf=${strong.confidence}", strong.isConfident)
        assertEquals(
            ReiIntent.RECOMENDACAO,
            ReiIntentClassifier.classifyOrNull(
                "me recomenda um romance de fora da biblioteca",
            ),
        )
        // Forma capacidade + tema comunidade: ambíguo de propósito,
        // confiança baixa devolve null e a regra atual decide.
        assertNull(
            ReiIntentClassifier.classifyOrNull(
                "vc consegue ver as reviews dele",
            ),
        )
    }

    @Test
    fun `vazio titulo solto e gibberish nao chutam`() {
        for (q in listOf("", "   ", "xyzqw blorpt", "frieren")) {
            val result = ReiIntentClassifier.classify(q)
            assertTrue("$q conf=${result.confidence}", !result.isConfident)
            assertNull(ReiIntentClassifier.classifyOrNull(q))
        }
        assertEquals(
            0.0,
            ReiIntentClassifier.classify("").confidence,
            0.0,
        )
    }

    @Test
    fun `entrada crua com acento caixa e giria normaliza`() {
        assertEquals(
            ReiIntent.RECOMENDACAO,
            intentOf("Me recomenda um ROMANCE de fora!!"),
        )
        assertEquals(
            ReiIntent.COMUNIDADE,
            intentOf("Qual a nota dele?"),
        )
        assertEquals(
            ReiIntent.MEMORIA,
            intentOf("lembra que eu gosto de comédia"),
        )
        assertEquals(
            ReiIntent.CONTEXTO_CONTINUACAO,
            intentOf("manda mais ai"),
        )
    }

    @Test
    fun `orcamento de tamanho leve`() {
        // Embutido continua leve (fonte); o corpus podado de ate 5 MB vive
        // no asset clf-corpus.txt podado (<=5 MB crus) e só entra
        // via init(context), que o teste JVM não chama — aqui o
        // modelo ativo é o embutido.
        assertTrue(
            "embutidos=${ReiIntentClassifier.embeddedExampleCount}",
            ReiIntentClassifier.embeddedExampleCount in 400..900,
        )
        if (!ReiIntentClassifier.corpusLoaded) {
            assertEquals(
                ReiIntentClassifier.embeddedExampleCount,
                ReiIntentClassifier.exampleCount,
            )
            assertTrue(
                "vocab=${ReiIntentClassifier.vocabularySize}",
                ReiIntentClassifier.vocabularySize in 1_000..6_000,
            )
        }
    }

    @Test
    fun `parse do corpus respeita peso por secao e pula lixo`() {
        val docs = ReiIntentClassifier.parseCorpus(
            sequenceOf(
                "# rei-clf-corpus v1",
                "",
                "recomendacao|sem cabecalho peso um",
                "# peso=1.0",
                "social|oi rei",
                "# peso=0.1",
                "factual|quantos episodios tem | serio",
                "# peso=abc",
                "opiniao|vale a pena",
                "# peso=0",
                "memoria|lembra do meu gosto",
                "intencao_que_nao_existe|lixo",
                "sem separador nenhum",
                "social|",
                "|frase sem intencao",
            ),
        ).toList()
        assertEquals(5, docs.size)
        assertEquals(
            listOf(1.0, 1.0, 0.1, 0.1, 0.1),
            docs.map { it.weight },
        )
        assertEquals(ReiIntent.FACTUAL, docs[2].intent)
        // `|` dentro da frase fica na frase.
        assertEquals(
            "quantos episodios tem | serio", docs[2].text,
        )
    }

    @Test
    fun `peso inteiro equivale a repetir o doc`() {
        // Matemática do treino ponderado (medicao-clf-5mb.md):
        // peso k == doc repetido k vezes, df/n/prior inclusive.
        val base = listOf(
            ReiIntentClassifier.WeightedExample(
                ReiIntent.RECOMENDACAO,
                "me recomenda um romance", 1.0,
            ),
            ReiIntentClassifier.WeightedExample(
                ReiIntent.SOCIAL, "oi rei tudo bem", 1.0,
            ),
            ReiIntentClassifier.WeightedExample(
                ReiIntent.FACTUAL,
                "quantos episodios tem esse anime", 1.0,
            ),
        )
        val ponderado = ReiIntentClassifier.trainWeighted {
            base.map { it.copy(weight = 5.0) }.asSequence()
        }
        val repetido = ReiIntentClassifier.trainWeighted {
            (base + base + base + base + base).asSequence()
        }
        for (q in listOf(
            "recomenda romance ai",
            "oi tudo bem",
            "quantos episodios",
        )) {
            val a = ReiIntentClassifier.classifyWith(ponderado, q)
            val b = ReiIntentClassifier.classifyWith(repetido, q)
            assertEquals(q, a.intent, b.intent)
            assertEquals(q, a.confidence, b.confidence, 1e-9)
            for (intent in ReiIntent.entries) {
                assertEquals(
                    "$q $intent",
                    a.scores.getValue(intent),
                    b.scores.getValue(intent),
                    1e-9,
                )
            }
        }
    }

    @Test
    fun `peso fracionario amortece o corpus sintetico`() {
        // Mesmo doc, peso 0.1 x peso 10: quem pesa mais puxa a
        // classificação da frase disputada.
        fun modelo(pesoSocial: Double) =
            ReiIntentClassifier.trainWeighted {
                sequenceOf(
                    ReiIntentClassifier.WeightedExample(
                        ReiIntent.SOCIAL,
                        "banana azul voadora", pesoSocial,
                    ),
                    ReiIntentClassifier.WeightedExample(
                        ReiIntent.OUTRO,
                        "banana azul voadora", 1.0,
                    ),
                )
            }
        val leve = ReiIntentClassifier.classifyWith(
            modelo(0.1), "banana azul voadora",
        )
        val pesado = ReiIntentClassifier.classifyWith(
            modelo(10.0), "banana azul voadora",
        )
        assertEquals(ReiIntent.OUTRO, leve.intent)
        assertEquals(ReiIntent.SOCIAL, pesado.intent)
    }

    @Test
    fun `guarda memoria e poda feature rara`() {
        assertTrue(
            ReiIntentClassifier.shouldTrainCorpus(
                512L * 1024 * 1024, false,
                256L * 1024 * 1024,
            ),
        )
        assertFalse(
            ReiIntentClassifier.shouldTrainCorpus(
                512L * 1024 * 1024, true,
                256L * 1024 * 1024,
            ),
        )
        assertFalse(
            ReiIntentClassifier.shouldTrainCorpus(
                100L * 1024 * 1024, false,
                256L * 1024 * 1024,
            ),
        )
        val modelo = ReiIntentClassifier.trainWeighted {
            sequenceOf(
                ReiIntentClassifier.WeightedExample(
                    ReiIntent.SOCIAL,
                    "oi tudo bem", 1.0,
                ),
                ReiIntentClassifier.WeightedExample(
                    ReiIntent.OUTRO,
                    "xilofone roxo unico", 0.05,
                ),
            )
        }
        assertFalse("xilofone" in modelo.idf)
        assertTrue("oi" in modelo.idf)
    }

    @Test
    fun `loadCorpus vazio degrada pro embutido e valido troca`() {
        ReiIntentClassifier.resetForTest()
        try {
            val antes = ReiIntentClassifier.exampleCount
            assertFalse(
                ReiIntentClassifier.loadCorpus {
                    sequenceOf("# so comentario", "lixo")
                },
            )
            assertFalse(ReiIntentClassifier.corpusLoaded)
            assertEquals(antes, ReiIntentClassifier.exampleCount)

            assertTrue(
                ReiIntentClassifier.loadCorpus {
                    sequenceOf(
                        "# peso=0.1",
                        "social|zumbido quantico roxo",
                    )
                },
            )
            assertTrue(ReiIntentClassifier.corpusLoaded)
            assertEquals(
                ReiIntentClassifier.embeddedExampleCount + 1,
                ReiIntentClassifier.exampleCount,
            )
        } finally {
            ReiIntentClassifier.resetForTest()
        }
        assertFalse(ReiIntentClassifier.corpusLoaded)
    }

    // pBB juiz6: bateria seletiva held-out (frases que NAO
    // sao exemplo de treino): confiante => intencao certa;
    // ambiguo/cobertura baixa/en => null (regra decide).
    @Test
    fun `seletiva held-out confiante certo ambiguo null`() {
        val confiantes = mapOf(
            ReiIntent.RECOMENDACAO to listOf(
                "quero um drama pra chorar hoje a noite",
                "me indica algo",
            ),
            ReiIntent.COMUNIDADE to listOf(
                "o pessoal gostou do final desse anime",
                "qual nota dele",
            ),
            ReiIntent.CONTEXTO_CONTINUACAO to listOf(
                "e os proximos da lista",
                "segue a lista",
            ),
            ReiIntent.CAPACIDADE to listOf(
                "voce funciona sem wifi",
                "sem internet funciona",
            ),
            ReiIntent.FACTUAL to listOf(
                "quantas temporadas esse anime tem",
            ),
            ReiIntent.OPINIAO to listOf(
                "esse anime e bom mesmo",
                "vale a pena ver",
            ),
            ReiIntent.SOCIAL to listOf("oi rei sumiu"),
            ReiIntent.AJUDA_APP to listOf(
                "onde ficam meus favoritos no app",
            ),
            ReiIntent.MEMORIA to listOf(
                "lembra que eu prefiro dublado",
            ),
            ReiIntent.OUTRO to listOf(
                "qual o maior pais do mundo",
                "capital da franca",
            ),
        )
        for ((esperada, frases) in confiantes) {
            for (q in frases) {
                val r = ReiIntentClassifier.classify(q)
                assertEquals("$q intencao", esperada, r.intent)
                assertTrue(
                    "$q conf=${r.confidence} " +
                        "margem=${r.margin} " +
                        "cobertura=${r.coverage}",
                    r.isConfident,
                )
            }
        }
        // Ambiguo de forma, genero solto e ingles curto:
        // nunca confiante (regra/idioma decidem).
        for (q in listOf(
            "vc consegue ver as reviews dele",
            "romance",
            "recommend me a romance anime please",
        )) {
            assertNull(
                "$q nao pode ser confiante",
                ReiIntentClassifier.classifyOrNull(q),
            )
        }
        // Cobertura: 1 palavra conhecida em frase longa
        // fora do dominio nao vira confianca da palavra
        // sozinha (juiz6 portao de cobertura).
        for (q in listOf(
            "recomenda blorpt xyzqw zzzqq wwww",
            "nota blorpt xyzqw zzzqq wwww",
        )) {
            val r = ReiIntentClassifier.classify(q)
            assertTrue(
                "$q cobertura=${r.coverage}",
                r.coverage <
                    ReiIntentClassifier.COVERAGE_THRESHOLD,
            )
            assertFalse("$q confiante", r.isConfident)
            assertNull(ReiIntentClassifier.classifyOrNull(q))
        }
        // Espanhol de recomendacao classifica a intencao
        // (idioma da resposta e do Brain, nao daqui).
        assertEquals(
            ReiIntent.RECOMENDACAO,
            intentOf("dame dos animes de terror por favor"),
        )
    }

    // pBB juiz6-3: alongamento colapsa de verdade
    // ("maisss" -> "mais"); byte de controle nao volta.
    @Test
    fun `alongamento colapsa no classificador cru`() {
        val r = ReiIntentClassifier.classify("manda maisss ai")
        assertEquals(
            ReiIntent.CONTEXTO_CONTINUACAO, r.intent,
        )
        assertTrue("conf=${r.confidence}", r.isConfident)
        assertEquals(
            ReiIntent.SOCIAL,
            intentOf("muitooo obrigado rei"),
        )
    }

    // R17: bateria held-out do gerente
    // (123 frases exatas, NAO sao treino;
    // erro inspira padrao geral, nunca
    // decorar). Placar minimo trava
    // regressao: argmax, precisao seletiva
    // e memoria (pior familia: 2/15).
    // Nota AniList segue COMUNIDADE no
    // roteamento do Rei, mesmo rotulada
    // factual na bateria: placar, nao
    // assert frase a frase.
    @Test
    fun `bateria gerente held-out placar`() {
        val casos = listOf(
            "to sem ideia do q assistir hj" to
                ReiIntent.RECOMENDACAO,
            "manda um anime curtinho pra maratonar no fds" to
                ReiIntent.RECOMENDACAO,
            "qro algo na vibe de dungeon meshi, mas menos conhecido" to
                ReiIntent.RECOMENDACAO,
            "tem algum shounen q n seja só porrada sem parar?" to
                ReiIntent.RECOMENDACAO,
            "me indica um filme pra ver com minha irmã, sem ser pesado" to
                ReiIntent.RECOMENDACAO,
            "qual vc escolheria pra quem curtiu frieren?" to
                ReiIntent.RECOMENDACAO,
            "o pessoal costuma gostar desse final?" to
                ReiIntent.COMUNIDADE,
            "a galera fala bem desse anime ou é só hype?" to
                ReiIntent.COMUNIDADE,
            "tem gente comentando esse ep em algum lugar?" to
                ReiIntent.COMUNIDADE,
            "esse é daqueles q divide a comunidade no meio?" to
                ReiIntent.COMUNIDADE,
            "o fandom desse aí é tranquilo ou é treta pura?" to
                ReiIntent.COMUNIDADE,
            "o q andam falando do lançamento dessa temporada?" to
                ReiIntent.COMUNIDADE,
            "e o outro q vc falou antes?" to
                ReiIntent.CONTEXTO_CONTINUACAO,
            "continua da parte q vc tava explicando" to
                ReiIntent.CONTEXTO_CONTINUACAO,
            "esse segundo aí tem quantas temporadas?" to
                ReiIntent.CONTEXTO_CONTINUACAO,
            "e ele aparece de novo depois?" to
                ReiIntent.CONTEXTO_CONTINUACAO,
            "fala mais desse q vc acabou de citar" to
                ReiIntent.CONTEXTO_CONTINUACAO,
            "pera, volta naquilo do protagonista" to
                ReiIntent.CONTEXTO_CONTINUACAO,
            "vc consegue lembrar do q a gente conversou?" to
                ReiIntent.CAPACIDADE,
            "tu sabe pesquisar anime pelo nome?" to
                ReiIntent.CAPACIDADE,
            "dá pra vc comparar dois animes pra mim?" to
                ReiIntent.CAPACIDADE,
            "vc entende se eu escrever tudo errado assim?" to
                ReiIntent.CAPACIDADE,
            "consegue me explicar sem dar spoiler?" to
                ReiIntent.CAPACIDADE,
            "vc só fala de anime ou manja de mangá tbm?" to
                ReiIntent.CAPACIDADE,
            "quantos eps tem a segunda temporada disso?" to
                ReiIntent.FACTUAL,
            "esse anime saiu em q ano msm?" to
                ReiIntent.FACTUAL,
            "quem dubla o protagonista na versão japonesa?" to
                ReiIntent.FACTUAL,
            "o mangá já acabou ou ainda tá saindo?" to
                ReiIntent.FACTUAL,
            "qual estudio fez essa adaptação?" to
                ReiIntent.FACTUAL,
            "a nota dele no anilist ta quanto hj?" to
                ReiIntent.FACTUAL,
            "sinceramente, vc acha esse final bom?" to
                ReiIntent.OPINIAO,
            "esse anime é tudo isso q falam ou é exagero?" to
                ReiIntent.OPINIAO,
            "na sua opinião, o vilão convence?" to
                ReiIntent.OPINIAO,
            "vc prefere a primeira ou a segunda temporada?" to
                ReiIntent.OPINIAO,
            "acha q o ritmo fica arrastado no meio?" to
                ReiIntent.OPINIAO,
            "esse personagem é bem escrito ou só é bonitão?" to
                ReiIntent.OPINIAO,
            "oi rei, sumiu pq kkk" to
                ReiIntent.SOCIAL,
            "boa noite, dormiu bem?" to
                ReiIntent.SOCIAL,
            "vlw pela ajuda de ontem" to
                ReiIntent.SOCIAL,
            "to entediado hj, conversa cmg um pouco" to
                ReiIntent.SOCIAL,
            "vc é gente boa, sabia?" to
                ReiIntent.SOCIAL,
            "fala tu, qual foi a boa de hj?" to
                ReiIntent.SOCIAL,
            "onde q eu vejo os animes q salvei?" to
                ReiIntent.AJUDA_APP,
            "como faço pra trocar a legenda aqui no app?" to
                ReiIntent.AJUDA_APP,
            "n to achando o historico, fica onde?" to
                ReiIntent.AJUDA_APP,
            "tem como deixar a tela só com os q n terminei?" to
                ReiIntent.AJUDA_APP,
            "pra q serve esse botão do lado da capa?" to
                ReiIntent.AJUDA_APP,
            "como eu tiro um anime da minha lista?" to
                ReiIntent.AJUDA_APP,
            "lembra qual foi o ultimo anime q eu terminei?" to
                ReiIntent.MEMORIA,
            "vc sabe q eu n curto terror, né?" to
                ReiIntent.MEMORIA,
            "qual genero eu mais assisto aqui?" to
                ReiIntent.MEMORIA,
            "eu já vi esse ou to confundindo?" to
                ReiIntent.MEMORIA,
            "guarda aí q prefiro anime dublado" to
                ReiIntent.MEMORIA,
            "o q eu tava assistindo antes desse?" to
                ReiIntent.MEMORIA,
            "vai chover amanhã aqui na minha cidade?" to
                ReiIntent.OUTRO,
            "resolve essa conta pra mim: 37 x 48" to
                ReiIntent.OUTRO,
            "baixa esse episódio agora pra mim" to
                ReiIntent.OUTRO,
            "apaga esse arquivo do meu celular" to
                ReiIntent.OUTRO,
            "me ajuda a escrever um currículo" to
                ReiIntent.OUTRO,
            "qual o placar do jogo de hj?" to
                ReiIntent.OUTRO,
            "me fala um anime de romance" to
                ReiIntent.RECOMENDACAO,
            "me fala um anime de terror" to
                ReiIntent.RECOMENDACAO,
            "me fala um anime de esporte" to
                ReiIntent.RECOMENDACAO,
            "romance é um gênero bom pra começar?" to
                ReiIntent.OPINIAO,
            "terror é um gênero bom pra começar?" to
                ReiIntent.OPINIAO,
            "esporte é um gênero bom pra começar?" to
                ReiIntent.OPINIAO,
            "quantos episódios tem esse romance?" to
                ReiIntent.FACTUAL,
            "quantos episódios tem esse terror?" to
                ReiIntent.FACTUAL,
            "quantos episódios tem esse anime de esporte?" to
                ReiIntent.FACTUAL,
            "quero um romance pra chorar um pouquinho" to
                ReiIntent.RECOMENDACAO,
            "esse romance tem quantos episódios?" to
                ReiIntent.FACTUAL,
            "vc acha esse romance bem escrito?" to
                ReiIntent.OPINIAO,
            "o pessoal gostou do final desse romance?" to
                ReiIntent.COMUNIDADE,
            "lembra se eu já assisti algum romance esse mês?" to
                ReiIntent.MEMORIA,
            "onde ficam os romances que salvei no app?" to
                ReiIntent.AJUDA_APP,
            "me indica algo parecido com Frieren" to
                ReiIntent.RECOMENDACAO,
            "Frieren tem quantos episódios?" to
                ReiIntent.FACTUAL,
            "vc acha Frieren lento demais?" to
                ReiIntent.OPINIAO,
            "a comunidade recebeu bem Frieren?" to
                ReiIntent.COMUNIDADE,
            "eu já terminei Frieren?" to
                ReiIntent.MEMORIA,
            "e aquela personagem que vc citou de Frieren?" to
                ReiIntent.CONTEXTO_CONTINUACAO,
            "qual anime de ação vc recomenda?" to
                ReiIntent.RECOMENDACAO,
            "qual anime de ação tem a maior nota?" to
                ReiIntent.FACTUAL,
            "qual anime de ação vc acha melhor?" to
                ReiIntent.OPINIAO,
            "qual anime de ação a galera mais comenta?" to
                ReiIntent.COMUNIDADE,
            "qual anime de ação eu vi por último?" to
                ReiIntent.MEMORIA,
            "não quero romance dessa vez, manda outra coisa" to
                ReiIntent.RECOMENDACAO,
            "sem ação dessa vez, quero algo mais calmo" to
                ReiIntent.RECOMENDACAO,
            "me indica um terror, mas nada de gore pesado" to
                ReiIntent.RECOMENDACAO,
            "não precisa ser famoso, pode ser bem escondido" to
                ReiIntent.RECOMENDACAO,
            "não me recomenda nada agora, só me diz quantos eps tem" to
                ReiIntent.FACTUAL,
            "não quero sua opinião, só a nota dele" to
                ReiIntent.FACTUAL,
            "não é esse q vc falou, é o outro" to
                ReiIntent.CONTEXTO_CONTINUACAO,
            "não lembro se já vi esse, vc sabe?" to
                ReiIntent.MEMORIA,
            "não quero saber da comunidade, quero saber o q vc acha" to
                ReiIntent.OPINIAO,
            "sem spoiler, só me fala se vale a pena" to
                ReiIntent.OPINIAO,
            "não to achando onde muda a legenda" to
                ReiIntent.AJUDA_APP,
            "não conversa comigo agora não, só me ajuda no app" to
                ReiIntent.AJUDA_APP,
            "me indica um de ação da minha biblioteca" to
                ReiIntent.RECOMENDACAO,
            "me indica um de ação de fora da biblioteca" to
                ReiIntent.RECOMENDACAO,
            "procura no anilist um romance q eu ainda n tenho" to
                ReiIntent.RECOMENDACAO,
            "dos q eu já tenho aqui, qual vc recomenda hj?" to
                ReiIntent.RECOMENDACAO,
            "o q eu tenho salvo de terror na biblioteca?" to
                ReiIntent.MEMORIA,
            "esse anime tá na minha biblioteca?" to
                ReiIntent.MEMORIA,
            "qual a nota dele no anilist?" to
                ReiIntent.FACTUAL,
            "esse aí existe no anilist ou é só arquivo meu?" to
                ReiIntent.FACTUAL,
            "compara a nota do anilist com o q a galera daqui acha" to
                ReiIntent.COMUNIDADE,
            "da minha biblioteca, qual eu comecei e n terminei?" to
                ReiIntent.MEMORIA,
            "recommend me something cozy pra hj a noite" to
                ReiIntent.RECOMENDACAO,
            "esse anime is actually good ou é só hype?" to
                ReiIntent.OPINIAO,
            "how many episodes tem isso aqui?" to
                ReiIntent.FACTUAL,
            "what do people think desse final?" to
                ReiIntent.COMUNIDADE,
            "where do i change a legenda nesse app?" to
                ReiIntent.AJUDA_APP,
            "do you remember o q eu assisti ontem?" to
                ReiIntent.MEMORIA,
            "bro, esse ep foi insano dms" to
                ReiIntent.SOCIAL,
            "sei lá man, escolhe um pra mim aí" to
                ReiIntent.RECOMENDACAO,
            "n tankei esse final n kkkk, vc tankou?" to
                ReiIntent.OPINIAO,
            "tmj rei, depois a gente fala" to
                ReiIntent.SOCIAL,
            "qro um anime d luta bom d vdd" to
                ReiIntent.RECOMENDACAO,
            "esse ai tm qnts temp?" to
                ReiIntent.FACTUAL,
            "vc lembra c eu ja vi esse?" to
                ReiIntent.MEMORIA,
            "ond fica meus salvo no app?" to
                ReiIntent.AJUDA_APP,
            "a galera curtiu ou odiou esse final?" to
                ReiIntent.COMUNIDADE,
        )
        var argmax = 0
        var confOk = 0
        var confTotal = 0
        var memoriaOk = 0
        var memoriaTotal = 0
        for ((q, esperada) in casos) {
            val r =
                ReiIntentClassifier.classify(q)
            if (r.intent == esperada) argmax++
            if (r.isConfident) {
                confTotal++
                if (r.intent == esperada) {
                    confOk++
                }
            }
            if (esperada ==
                ReiIntent.MEMORIA
            ) {
                memoriaTotal++
                if (r.intent == esperada) {
                    memoriaOk++
                }
            }
        }
        println(
            "GERENTE argmax=$argmax/" +
                "${casos.size} seletiva=" +
                "$confOk/$confTotal " +
                "memoria=$memoriaOk/" +
                "$memoriaTotal",
        )
        assertTrue("argmax=$argmax",
            argmax >= 100)
        assertTrue("seletiva=$confOk/" +
            "$confTotal",
            confTotal > 0 &&
                confOk * 100 >= confTotal * 88)
        assertTrue("memoria=$memoriaOk/" +
            "$memoriaTotal",
            memoriaOk >= 12)
    }
}
