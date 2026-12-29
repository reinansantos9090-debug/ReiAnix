package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Velocidade multi (print build 10840,
 * Reinan: pensando >1min, Nyx em segundos;
 * resposta boa, demora atras das capas).
 * Item conceitual/opiniao nao busca wiki
 * nem ferramenta serial; teto de geracao
 * do multi nao convida textao.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiVelocidadeMultiTest {

    @Test
    fun conceitualNaoBuscaWikiNoMulti() {
        val prompts = mutableListOf<String>()
        val wiki = mutableListOf<Pair<String, String>>()
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val r = runBlocking {
            ReiIaBrain(
                gw,
                ReiIaKnowledge(
                    RuntimeEnvironment.getApplication(),
                ),
                kiloAsk = { pergunta ->
                    prompts += pergunta
                    "3. Melhor um anime fechado " +
                        "pelo seu tempo.\n" +
                        "4. Shounen e pra garotos, " +
                        "seinen pra adultos e " +
                        "shoujo pra garotas.\n" +
                        "5. Nao sempre: nota e " +
                        "media de quem assistiu.\n" +
                        "8. Nao some nao: o " +
                        "arquivo continua no " +
                        "celular."
                },
                kiloOnline = { true },
                wikiAsk = { termo, fonte ->
                    wiki.add(termo to fonte)
                    "Fato da wiki sobre $termo."
                },
            ).reply(
                "3. Se eu só tenho uma hora " +
                    "por dia, compensa começar " +
                    "One Piece ou melhor pegar " +
                    "um anime fechado? Me " +
                    "responde pensando no meu " +
                    "tempo.\n" +
                    "4. Qual a diferença entre " +
                    "shounen, seinen e shoujo? " +
                    "Me dá um exemplo de cada " +
                    "sem enrolar.\n" +
                    "5. Um anime com nota 8,5 é " +
                    "sempre melhor que um com " +
                    "nota 7,8? Por quê?\n" +
                    "8. Se eu apagar um anime da " +
                    "biblioteca, o arquivo some " +
                    "do celular também?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(
            "uma chamada so: $prompts",
            1, prompts.size,
        )
        assertEquals(
            "conceitual nao busca wiki: $wiki",
            0, wiki.size,
        )
        assertTrue(r.text.contains("3."))
        assertTrue(r.text.contains("8."))
        assertTrue(
            prompts.single().contains(
                "1 a 2 frases",
            ),
        )
    }

    @Test
    fun negacaoIrmaNaoSomeDoContexto() {
        // Print 2026-12-28: pessoa disse que
        // a irma NAO gostou muito e o Rei
        // entendeu que gostou, porque o
        // marcador privado apagava a fala
        // do resumo. Negacao preservada,
        // parente anonimizado.
        val hist = listOf(
            ReiIaMessage(
                "1", true,
                "minha irmã não gostou " +
                    "muito desse anime",
            ),
        )
        val resumo = ReiContextoConversa
            .resumoMinimo(
                hist, "e agora?", null,
            )
        assertTrue(
            "negacao no resumo: $resumo",
            resumo.contains("não gostou"),
        )
        assertTrue(
            "sem parente cru: $resumo",
            !resumo.contains("irmã"),
        )
    }

    @Test
    fun shikimoriSoTituloExatoEAno() {
        val json = """[
          {"name":"Horimiya: Piece",
           "aired_on":"2023-07-01",
           "image":{"preview":
             "/system/animes/preview/1.jpg"}},
          {"name":"Horimiya",
           "aired_on":"2021-01-10",
           "image":{"preview":
             "/system/animes/preview/2.jpg",
             "original":
             "/system/animes/original/2.jpg"}}
        ]"""
        // Cadeia completa: original antes
        // do preview, titulo exato e ano.
        assertEquals(
            "https://shikimori.one" +
                "/system/animes/original/2.jpg",
            ReiShikimoriCover.capaDoJson(
                json, "Horimiya", 2021,
            ),
        )
        // Ano diferente: sem capa errada.
        assertEquals(
            null,
            ReiShikimoriCover.capaDoJson(
                json, "Horimiya", 1999,
            ),
        )
    }

    @Test
    fun tetoTokensMultiSemTextao() {
        val prompt = "Pergunta atual: são 7 " +
            "perguntas numeradas numa " +
            "mensagem so.\n" +
            (2..8).joinToString("\n") {
                "$it. pergunta numero $it?"
            }
        assertEquals(
            3000,
            ReiRespostaCurta.tetoTokens(prompt),
        )
    }

    @Test
    fun prefetchSoPrimeiraCapaDoCard() {
        // Build 10852: prefetch baixa so o 1o
        // modelo (large, menor adequada), nao
        // todas as variantes competindo.
        val card = AiAnimeCard(
            animeId = 0,
            title = "Horimiya",
            aniListId = 124080,
            coverUrl = "https://cdn.example/large.jpg",
            coverUrls = listOf(
                "https://cdn.example/large.jpg",
                "https://cdn.example/xl.jpg",
                "https://cdn.example/banner.jpg",
            ),
        )
        assertEquals(
            "https://cdn.example/large.jpg",
            reiModeloPrefetchCapa(card),
        )
        assertEquals(
            3, reiModelosCapa(card).size,
        )
        // Local manda no prefetch; gone nao
        // baixa nada; http antigo nao entra.
        val local = card.copy(
            animeId = 7,
            coverPath = "/tmp/capa.jpg",
        )
        assertEquals(
            File("/tmp/capa.jpg"),
            reiModeloPrefetchCapa(local),
        )
        assertEquals(
            null,
            reiModeloPrefetchCapa(
                card.copy(gone = true),
            ),
        )
        assertEquals(
            null,
            reiModeloPrefetchCapa(
                card.copy(
                    coverUrl =
                        "http://cdn.example/l.jpg",
                    coverUrls = listOf(
                        "http://cdn.example/l.jpg",
                    ),
                ),
            ),
        )
    }

    @Test
    fun shikimoriSoExternoSemFonteExclusiva() {
        // Pergunta sem ordem: corrida liberada.
        assertTrue(
            ReiFontes.shikimoriPermitido(
                "recomenda um romance",
            ),
        )
        // Fonte exclusiva e ordem: sem
        // Shikimori por tras, em qualquer forma.
        assertFalse(
            ReiFontes.shikimoriPermitido(
                "recomenda romance so do anilist",
            ),
        )
        assertFalse(
            ReiFontes.shikimoriPermitido(
                "so pelo kitsu, um romance",
            ),
        )
        assertFalse(
            ReiFontes.shikimoriPermitido(
                "romance sem shikimori",
            ),
        )
        // QA B1: "sem Kitsu" barra a fonte
        // complementar; Shikimori nao entra
        // por tras no enrich.
        assertFalse(
            ReiFontes.shikimoriPermitido(
                "recomenda romance sem kitsu",
            ),
        )
        assertFalse(
            ReiFontes.shikimoriPermitido(
                "romance, nao usa kitsu",
            ),
        )
        assertFalse(
            ReiFontes.shikimoriPermitido(
                "so da wikipedia, um romance",
            ),
        )
        // Card externo AniList/Kitsu entra;
        // local, gone e sem fonte nao.
        val ani = AiAnimeCard(
            animeId = 0, title = "Horimiya",
            aniListId = 124080,
        )
        assertTrue(
            ReiFontes.cardExternoParaShikimori(
                ani,
            ),
        )
        assertTrue(
            ReiFontes.cardExternoParaShikimori(
                AiAnimeCard(
                    animeId = 0,
                    title = "Horimiya",
                    detail = "Fonte: Kitsu",
                ),
            ),
        )
        assertFalse(
            ReiFontes.cardExternoParaShikimori(
                ani.copy(animeId = 7),
            ),
        )
        assertFalse(
            ReiFontes.cardExternoParaShikimori(
                ani.copy(gone = true),
            ),
        )
        assertFalse(
            ReiFontes.cardExternoParaShikimori(
                AiAnimeCard(
                    animeId = 0,
                    title = "Topico do forum",
                ),
            ),
        )
        // QA B2: adulto bloqueado nunca
        // ganha capa do Shikimori no enrich.
        assertFalse(
            ReiFontes.cardExternoParaShikimori(
                ani.copy(
                    genres = listOf("Hentai"),
                ),
            ),
        )
    }
}
