package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Frente B: frases EXATAS das exportações de 2026-12-25
 * (build 10676, conversa-rei-*.html) que o Rei errou —
 * contexto o outro/aquele, negação invertida, matemática,
 * comparação, loop de retry e caixinha em inglês/não pedida.
 * Gateway falso determinístico do harness principal.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiExportFixBHarnessTest {

    private fun ask(
        gw: ReiIaBrainHarnessTest.FakeGateway,
        q: String,
        session: ReiIaSession = ReiIaSession(),
    ): ReiIaReply = runBlocking {
        ReiIaBrain(
            gw,
            ReiIaKnowledge(RuntimeEnvironment.getApplication()),
        ).reply(q, ReiIaPersonality.AMIGAVEL, session, emptyList(), true)
    }

    private fun gwVariado(): ReiIaBrainHarnessTest.FakeGateway {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        gw.ani = listOf(
            AiAnimeCard(0, "Obra Romance", 2021,
                listOf("Romance"), "8.1", aniListId = 101),
            AiAnimeCard(0, "Obra Acao", 2022,
                listOf("Action"), "8.2", aniListId = 102),
            AiAnimeCard(0, "Obra Comedia", 2023,
                listOf("Comedy"), "8.3", aniListId = 103),
            AiAnimeCard(0, "One Piece", 1999,
                listOf("Adventure"), "8.7", aniListId = 21),
            AiAnimeCard(0, "Obra Aventura", 2020,
                listOf("Adventure"), "8.0", aniListId = 104),
        )
        return gw
    }

    @Test
    fun matematicaDasExportacoes() {
        val gw = gwVariado()
        val casos = mapOf(
            "Tenho 30 episódios e já assisti 18. Quantos faltam?"
                to "Faltam 12",
            "Se comecei um anime com 48 episódios e assisti 17, quantos faltam?"
                to "Faltam 31",
            "Se uma temporada tem 24 episódios e eu assisti 9, quantos faltam?"
                to "Faltam 15",
            "Rei, se eu assistir 5 episódios por dia, quantos episódios vejo em uma semana?"
                to "35 episódios",
            "Se eu assistir 4 episódios por dia durante 15 dias, quantos episódios terei assistido?"
                to "60 episódios",
            "Se eu começar às 20h e assistir até meia-noite, quantos episódios de 24 minutos cabem?"
                to "cabem 10 episódios",
            "Se assistir 2 horas por dia, quantos episódios de 20 minutos consigo ver?"
                to "cabem 6 episódios",
            "Tenho 36 episódios para assistir em 6 dias. Quantos preciso assistir por dia?"
                to "6 episódios por dia",
            "Se um anime tem 3 temporadas de 12 episódios, quantos episódios são no total?"
                to "36 episódios no total",
            "Se assistir 10 episódios hoje e 8 amanhã, quantos terei assistido?"
                to "18 episódios",
            "Se eu assistir três episódios por dia, quantos dias preciso para ver 60 episódios?"
                to "20 dias",
        )
        for ((q, esperado) in casos) {
            val r = ask(gw, q)
            assertTrue("$q -> ${r.text}", esperado in r.text)
            assertFalse("$q buscou título", gw.calls.any {
                it.startsWith("buscarAniList:")
            })
            gw.calls.clear()
        }
        println("HARNESS expB matematica PASS")
    }

    @Test
    fun negacaoInvertidaDasExportacoes() {
        val gw = gwVariado()
        val r1 = ask(gw,
            "Não gosto muito de romance. Pode recomendar outro gênero?")
        assertTrue(r1.text, "Sem romance" in r1.text)
        assertTrue("avoid Romance: ${gw.calls}",
            gw.calls.any { it.startsWith("avoidAni:") &&
                "Romance" in it })
        assertTrue(r1.cards.none { "Romance" in it.genres })

        val r2 = ask(gwVariado(),
            "Quero assistir um anime sobre piratas, mas não quero One Piece.")
        assertFalse(r2.text, "não passo" in r2.text)
        assertTrue(r2.cards.none { it.title == "One Piece" })
        assertTrue(r2.cards.isNotEmpty())

        val r3 = ask(gwVariado(), "Hoje não quero assistir nada triste.")
        assertTrue(r3.text, "nada triste" in r3.text)
        assertTrue(r3.cards.none { "Drama" in it.genres })

        val r4 = ask(gwVariado(), "Não quero romance como foco principal.")
        assertTrue(r4.text, "foco principal fica fora" in r4.text)
        assertFalse(r4.text, "não indico esse" in r4.text)

        val r5 = ask(gwVariado(), "Me indica terror, mas sem terror")
        assertTrue(r5.text, "qual dos dois vale" in r5.text)
        println("HARNESS expB negacao PASS")
    }

    @Test
    fun contextoOutroEAqueleDasExportacoes() {
        val gw = gwVariado()
        val sessao = ReiIaSession(
            focusTitle = "Naruto",
            context = ReiConversationContext(
                communityTitle = "Naruto"),
            history = listOf(
                ReiIaMessage("u1", true,
                    "Você conhece naruto shipuden? Quero salvar esse"),
                ReiIaMessage("r1", false, "Naruto tem 220 episódios.",
                    cards = listOf(
                        AiAnimeCard(0, "Naruto", aniListId = 20),
                        AiAnimeCard(0, "Naruto Shippuden",
                            aniListId = 1735),
                    )),
            ),
        )
        val r = ask(gw, "Não, eu quis dizer o outro", sessao)
        assertTrue(r.text, "Naruto Shippuden" in r.text)
        assertFalse(r.chips.toString(),
            r.chips.any { "\"o outro\"" in it })

        val meta = ask(gw,
            "Se eu falar \"aquele lá\", você consegue entender pelo contexto?")
        assertTrue(meta.text, "Consigo" in meta.text)

        val muralha = ask(gw,
            "Qual é aquele anime em que as pessoas vivem dentro de muralhas?")
        assertTrue(muralha.text, "Shingeki no Kyojin" in muralha.text)

        val slime = ask(gw,
            "Você conhece aquele anime em que o protagonista vira um slime?")
        assertTrue(slime.text,
            "Tensei Shitara Slime Datta Ken" in slime.text)

        val personagem = ask(gw,
            "O que aconteceu com aquele personagem que desapareceu?")
        assertTrue(personagem.text, "Qual anime?" in personagem.text)
        println("HARNESS expB contexto PASS")
    }

    @Test
    fun comparacaoDasExportacoes() {
        val gw = gwVariado()
        gw.factualCards = listOf(
            AiAnimeCard(0, "Bleach", 2004, listOf("Action"),
                "7.8", aniListId = 269, episodes = 366),
            AiAnimeCard(0, "Hunter x Hunter", 2011,
                listOf("Action", "Adventure"), "9.0",
                aniListId = 11061, episodes = 148),
        )
        val r = ask(gw,
            "Qual é melhor pra começar: Bleach ou Hunter x Hunter?")
        assertTrue(r.text, "Bleach" in r.text &&
            "Hunter x Hunter" in r.text)
        assertFalse(r.text, "Me pede de novo" in r.text)
        assertTrue(r.text, "mais curto" in r.text)

        val neutro = ask(gw,
            "Você consegue comparar dois animes sem dizer qual é melhor?")
        assertTrue(neutro.text, "Consigo sim" in neutro.text)

        val conceito = ask(gw,
            "Qual é a diferença entre mangá e manhwa?")
        assertTrue(conceito.text, "coreano" in conceito.text)
        println("HARNESS expB comparacao PASS")
    }

    @Test
    fun retryNaoRepeteLoop() {
        val gw = gwVariado()
        val falha = "Achei Sousou no Frieren 3rd Season e " +
            "deixei o card, mas não consegui traduzir a " +
            "sinopse pra português agora — não vou colar em " +
            "inglês nem inventar. Fala ‘tenta de novo’ que " +
            "eu busco outra vez."
        val sessao = ReiIaSession(
            context = ReiConversationContext(
                communityTitle = "Sousou no Frieren 3rd Season",
                pendingRequest =
                    "Qual é a história de Sousou no Frieren?",
            ),
            history = listOf(
                ReiIaMessage("u1", true,
                    "Qual é a história de Sousou no Frieren?"),
                ReiIaMessage("r1", false, falha,
                    cards = listOf(AiAnimeCard(0,
                        "Sousou no Frieren 3rd Season",
                        aniListId = 209939))),
            ),
        )
        // Unidade do quebra-loop com a resposta repetida exata.
        val repetida = ReiIaReply(falha,
            cards = listOf(AiAnimeCard(0,
                "Sousou no Frieren 3rd Season", aniListId = 209939)),
            chips = listOf("Tenta de novo"))
        val quebrada = ReiExportFixB.quebraLoopRetry(
            "tenta de novo", sessao, repetida)
        assertTrue(quebrada.text, "Tentei de novo" in quebrada.text)
        assertFalse(quebrada.chips.toString(),
            "Tenta de novo" in quebrada.chips)
        println("HARNESS expB retry PASS")
    }

    @Test
    fun caixinhaSoPedidaEmPtBr() {
        val card = AiAnimeCard(0, "Frieren", 2023,
            listOf("Adventure", "Drama", "Fantasy"), "9.0",
            detail = "28 episódios · TV · Fora da sua biblioteca" +
                "\nSinopse do AniList (em inglês): The adventure " +
                "is over but life goes on for an elf mage.",
            aniListId = 154587, episodes = 28)
        val limpo = ReiExportFixB.cardLimpo(card)
        assertFalse(limpo.detail ?: "", "em inglês" in (limpo.detail ?: ""))
        assertFalse(limpo.detail ?: "", "The adventure" in (limpo.detail ?: ""))
        assertTrue(limpo.detail ?: "", "Série" in (limpo.detail ?: ""))
        assertTrue(ReiExportFixB.generosPt(card.genres)
            .contains("Aventura"))

        val boxes = listOf(
            ReiLinkBox("Topico", null, "https://anilist.co/forum/thread/1",
                ReiLinkKind.THREAD, itemId = 1),
            ReiLinkBox("Review", null, "https://anilist.co/review/1",
                ReiLinkKind.REVIEW, itemId = 1),
            ReiLinkBox("Atividade", null, "https://anilist.co/activity/1",
                ReiLinkKind.ACTIVITY, itemId = 1),
        )
        assertTrue(ReiExportFixB.caixinhasPedidas(
            "Qual a nota dele?", boxes).isEmpty())
        assertTrue(ReiExportFixB.caixinhasPedidas(
            "E as reviews?", boxes)
            .all { it.kind == ReiLinkKind.REVIEW })
        assertTrue(ReiExportFixB.caixinhasPedidas(
            "E no fórum?", boxes)
            .all { it.kind == ReiLinkKind.THREAD })

        val exportado = ReiExportConversa.html(
            listOf(ReiIaMessage("r1", false, "Nota dele.",
                cards = listOf(card), linkBoxes = boxes)), 10676)
        assertFalse(exportado, "Sinopse do AniList (em inglês)" in exportado)
        assertFalse(exportado, "Adventure, Drama" in exportado)
        assertFalse(exportado, "THREAD" in exportado)
        assertTrue(exportado, "Tópico do fórum" in exportado)
        println("HARNESS expB caixinha PASS")
    }
}
