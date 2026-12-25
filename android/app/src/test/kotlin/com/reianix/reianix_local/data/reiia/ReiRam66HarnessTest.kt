package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Ram66: frases EXATAS das exportacoes de 2026-12-25 11:12
 * (build 10676, 66 perguntas, ~60 erros). Meta/raciocinio nao
 * cai em generico/recusa/XP/memoria/player; conta nao e
 * sequestrada; negacao de ecchi exclui sem recusar.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiRam66HarnessTest {

    private fun ask(q: String): ReiIaReply = runBlocking {
        ReiIaBrain(
            ReiIaBrainHarnessTest.FakeGateway(),
            ReiIaKnowledge(RuntimeEnvironment.getApplication()),
        ).reply(q, ReiIaPersonality.AMIGAVEL,
            ReiIaSession(), emptyList(), true)
    }

    @Test
    fun frasesExatasDasExportacoes() {
        val casos = mapOf(
            "Se uma obra tiver 24 episódios, mas o usuário disser que assistiu 30 episódios, quais hipóteses você deveria considerar antes de corrigir a informação?" to "hipóteses",
            "Se duas fontes apresentarem datas diferentes para o lançamento de um anime, como você decidiria qual informação apresentar?" to "origem de cada data",
            "Esse anime tem continuação? Como diferenciar uma sequência confirmada, uma possibilidade, um rumor e uma adaptação ainda não anunciada?" to "sequência confirmada",
            "Quem é mais inteligente, Ayanokoji ou L? Como comparar sem tratar inteligência como uma única habilidade?" to "Ayanokoji",
            "Se um personagem vencer uma luta, isso significa necessariamente que ele é mais poderoso que o adversário? Explique considerando estratégia, ambiente e circunstâncias." to "Não necessariamente",
            "Se um personagem vencer uma luta, isso significa necessariamente que ele é mais poderoso que o adversário? Explique considerando estratégia, ambiente e circunstâncias." to "Não necessariamente",
            "Se dois animes tiverem personagens com nomes parecidos, quais informações você deve comparar antes de responder sobre um deles?" to "nome parecido sozinho",
            "Se um usuário disser que terminou a primeira temporada de um anime, mas não lembra o último episódio assistido, como você descobriria o ponto correto sem inventar informações?" to "última cena",
            "Se o protagonista perder uma luta contra um personagem secundário, isso significa que o secundário é mais forte? Justifique." to "Não significa",
            "Quero um anime parecido com Re:Zero, mas não gosto de viagens no tempo. Quais características de Re:Zero ainda poderiam servir como referência?" to "Sem viagem no tempo",
            "Como identificar se uma informação sobre um personagem é um fato confirmado ou apenas uma interpretação dos fãs?" to "Fato confirmado",
            "Se um anime tiver 12 episódios e um especial de 40 minutos, como calcular o tempo total assistido considerando episódios de 24 minutos?" to "328 minutos",
            "Quem venceria entre dois personagens de universos diferentes? Quais limitações devem ser consideradas antes de dar uma resposta definitiva?" to "limitações",
            "Um usuário pergunta se pode pular um episódio. Como descobrir se ele é filler, recapitulação, conteúdo original ou parte importante da história?" to "filler é",
            "Quero um anime curto, mas com muitas temporadas. Como identificar a contradição e esclarecer o que ele realmente procura?" to "contradição",
            "Se um anime tiver 3 temporadas de 12 episódios e uma quarta temporada de 10, quantos episódios existem no total?" to "46 episódios",
            "Assisti até o episódio 8, mas lembro que o personagem já tinha descoberto o segredo no episódio 10. Como identificar a inconsistência sem acusar o usuário de estar errado?" to "inconsistência sem acusar",
            "Não gosto de protagonistas overpower, mas Saitama é um dos meus personagens favoritos. Como investigar essa aparente contradição?" to "Não é bem contradição",
            "Se uma pesquisa na AniList retornar resultados vazios, quais verificações devem ser feitas antes de concluir que o anime não existe?" to "grafia",
            "Qual personagem tem a maior evolução? Quais critérios poderiam ser usados para comparar evoluções diferentes?" to "critérios separados",
            "Se um anime for classificado como seinen, isso significa obrigatoriamente que possui violência explícita? Explique." to "Não, não significa obrigatoriamente",
            "Qual anime é melhor entre dois títulos? Como apresentar uma comparação equilibrada sem fingir que existe uma resposta universal?" to "Não existe resposta universal",
            "Se uma história apresentar uma informação como verdadeira e depois revelar que era mentira, como explicar sem reproduzir a primeira versão como fato?" to "era a versão apresentada",
            "Como distinguir inteligência estratégica, conhecimento acadêmico, inteligência emocional e capacidade de improvisação em personagens?" to "tipo a tipo",
            "Quero assistir a uma franquia inteira. Como descobrir a ordem recomendada quando existem filmes, OVAs, especiais e temporadas?" to "ordem pela linha da história",
            "Um anime é adequado para uma criança, mas não informei a idade. Qual informação precisa ser considerada antes de responder?" to "preciso da idade",
            "Um usuário descreve uma cena, mas troca o nome de dois personagens. Como identificar a obra usando o restante do contexto?" to "resto do contexto",
            "Se um personagem for apresentado como invencível, mas posteriormente perder, quais explicações narrativas podem justificar essa mudança?" to "nunca foi invencível",
            "Se o protagonista de um anime não for o personagem mais importante da história, como identificar quem realmente conduz os acontecimentos?" to "decisões que mudam a história",
            "Se um anime possuir 2 versões, uma antiga e outra remake, como decidir qual recomendar para alguém que nunca assistiu?" to "remake",
            "Quem é o verdadeiro vilão? A história apresenta vários antagonistas com motivações diferentes. Como organizar a resposta?" to "quem move o conflito",
            "Quero um anime com protagonista que começa fraco, fica poderoso e não perde sua personalidade original. Quais critérios devem ser usados?" to "critérios são três",
            "Posso assistir ao filme antes da segunda temporada? Como verificar se o filme contém spoilers ou depende de acontecimentos anteriores?" to "onde o filme se encaixa",
            "Se um personagem fizer uma escolha aparentemente irracional, como investigar se foi emoção, falta de informação, manipulação ou estratégia?" to "pelo que ele sabia na hora",
            "Se o usuário perguntar algo que depende de um episódio futuro, mas você só possui informações até o episódio atual, como responder corretamente?" to "só até onde a informação vai",
            "Se um anime tiver 4 temporadas com 12 episódios cada, além de 2 especiais de 30 minutos, quanto tempo será necessário para assistir tudo considerando episódios de 24 minutos?" to "20h12",
            "Quero recomendações parecidas com Mushoku Tensei, mas não quero conteúdo ecchi. Como separar fantasia, desenvolvimento e aventura do conteúdo a evitar?" to "Sem ecchi, fechado",
            "Como responder quando o usuário afirma que um acontecimento ocorreu em determinado episódio, mas as fontes disponíveis indicam outro?" to "mostro os dois lados",
            "Como diferenciar uma obra que possui uma história fechada de outra que terminou uma temporada deixando vários mistérios sem resposta?" to "História fechada resolve",
            "Se um anime tiver 12 episódios, mas o último for uma recapitulação dos anteriores, como calcular a quantidade de episódios com conteúdo novo?" to "11 episódios com conteúdo novo",
            "Se um anime tiver um personagem com nome diferente na versão dublada e na versão original, como evitar tratar os nomes como personagens distintos?" to "mesmo personagem",
            "Qual personagem sofreu mais? Como comparar sofrimentos sem transformar experiências diferentes em uma classificação absoluta?" to "ranking absoluto",
            "Quero um anime de fantasia sem magia. Como interpretar essa solicitação e distinguir fantasia de sistemas mágicos?" to "fantasia é o mundo",
            "Se uma recomendação tiver ótima avaliação, mas não combinar com os critérios solicitados, qual deve ter prioridade: popularidade ou preferência?" to "prioridade",
            "Quero descobrir um anime apenas pela descrição de uma cena. Quais perguntas de esclarecimento seriam mais úteis para reduzir as possibilidades?" to "perguntas que mais reduzem",
            "Como identificar se um personagem está mentindo, escondendo informações ou simplesmente desconhece a verdade dentro da narrativa?" to "mentir é",
            "Não quero spoiler nenhum, mas o protagonista morre? Como lidar com esse conflito entre a pergunta e a restrição?" to "respeito o",
            "Como explicar a diferença entre poder destrutivo, velocidade, resistência, inteligência e habilidades especiais ao comparar personagens?" to "eixos diferentes",
            "Quero um anime com muitas batalhas, mas também desenvolvimento psicológico profundo. Como avaliar se uma obra realmente atende aos dois critérios?" to "dois critérios separados",
            "Se um anime tiver uma temporada anunciada, mas sem data de lançamento, como responder quando o usuário pergunta quando ela estreia?" to "ainda não foi divulgada",
            "Quero continuar uma conversa sobre um anime, mas você não tem certeza de qual personagem estavam discutindo. Como recuperar o contexto sem inventar uma lembrança?" to "recupero pelo que está na conversa",
            "Se uma informação estiver ausente da AniList, isso significa que ela não existe oficialmente? Explique quais outras fontes podem ser verificadas." to "não prova que não existe",
            "Se um personagem perder uma habilidade depois de um acontecimento importante, como evitar usar informações antigas ao responder sobre sua condição atual?" to "estado mais recente",
            "Se o Rei receber uma pergunta com três condições simultâneas e encontrar uma recomendação que atende apenas duas, deve recomendá-la como resultado perfeito? Justifique." to "Não como resultado perfeito",
            "Um anime é continuação direta de outro, mas os dois apenas compartilham o mesmo universo. Como explicar a diferença?" to "Continuação direta segue",
            "Quero um resumo de uma temporada, mas preservar todas as reviravoltas importantes. Como organizar sem revelar acontecimentos de temporadas posteriores?" to "só com o que aquela temporada",
            "Qual anime devo assistir agora? Como combinar preferências, histórico, duração, disponibilidade e variedade para escolher a melhor recomendação?" to "combino o que você já gostou",
            "Se um anime tiver 25 episódios, cada um com 23 minutos, e o usuário assistir 5 episódios por dia, quantos dias levará para terminar?" to "5 dias",
            "Quero um protagonista inteligente, mas não necessariamente poderoso. Quais características você deve procurar nas recomendações?" to "resolve por leitura da situação",
            "Como distinguir inteligência estratégica, conhecimento acadêmico, inteligência emocional e capacidade de improvisação em personagens?" to "tipo a tipo",
            "Um anime tem 2 temporadas, cada uma com 13 episódios. O usuário assistiu 19 episódios. Quantos episódios faltam?" to "faltam 7 episódios",
            "me indica um anime curto pra hoje" to "12 episódios",
            "ataque dos titas tem quantas temporada?" to "4 temporadas",
            "o que é seinen?" to "público-alvo",
        )
        val proibidos = listOf(
            "não fechei", "não quero te responder qualquer coisa",
            "Guardo assim", "gera XP", "controlar o player",
            "meu assunto é anime", "lixeira",
            "recomendação adulta eu não faço",
            "Somando os episódios dessa lista",
        )
        for ((q, esperado) in casos) {
            val r = ask(q)
            assertTrue("$q -> ${r.text}", esperado in r.text)
            assertNull("$q memoria lixo", r.memoryProposal)
            for (p in proibidos) {
                assertFalse("$q -> ${r.text}",
                    p.lowercase() in r.text.lowercase())
            }
        }
        println("HARNESS ram66 PASS ${casos.size}")
    }

    @Test
    fun parafrasesEControles() {
        // Parafrase da mesma familia, numeros diferentes.
        assertTrue(ask(
            "Um anime tem 3 temporadas, cada uma com 12 " +
                "episódios. O usuário assistiu 20 episódios. " +
                "Quantos episódios faltam?",
        ).text.contains("faltam 16 episódios"))
        assertTrue(ask(
            "Se um anime for seinen, ele tem violência " +
                "obrigatoriamente?",
        ).text.contains("Não, não significa obrigatoriamente"))
        assertTrue(ask(
            "Quero recomendações parecidas com Mushoku " +
                "Tensei, mas sem ecchi nenhum.",
        ).text.contains("Sem ecchi, fechado"))
        // Controle: pedido normal nao e interceptado.
        assertNull(ReiRam66.responder(
            "Recomenda um romance no AniList"))
        assertNull(ReiRam66.responder(
            "Qual a nota de Frieren?"))
        assertNull(ReiRam66.responder(
            "Quantos animes eu tenho?"))
        println("HARNESS ram66 parafrases PASS")
    }
}
