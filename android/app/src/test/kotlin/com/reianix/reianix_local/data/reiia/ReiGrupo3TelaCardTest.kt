package com.reianix.reianix_local.data.reiia

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Grupo 3 tela/card (2026-12-28): modelos
 * entendem e respondem sempre — publicar
 * primeiro sem esperar enrich, apoio da tela
 * (dedup/normalize/gates/classify/sugestoes/
 * linkBoxes) isolado sem apagar a resposta,
 * enrich isolado por card e card com titulo
 * sem id local/AniList resolvido por titulo
 * mesmo com metadados do modelo, fundindo so
 * id/capa/ano. Patch so troca cards, nunca o
 * texto. Sem ui-test no unit test: logica
 * pura aqui + contrato de fonte da tela.
 */
class ReiGrupo3TelaCardTest {

    private val cardModelo = AiAnimeCard(
        animeId = 0,
        title = "Horimiya",
        genres = listOf("Romance"),
        scoreLabel = "★ 8.2",
        detail = "12 episódios • Romance",
        episodes = 12,
    )

    @Test
    fun textoMantidoComESemCard() {
        val comCard = reiMensagemResgate(
            "m1",
            ReiIaReply(
                text = "Horimiya é ótimo, Rei.",
                cards = listOf(cardModelo),
                chips = listOf("E a 2ª temporada?"),
            ),
            parcial = "",
        )
        assertEquals(
            "Horimiya é ótimo, Rei.", comCard?.text,
        )
        assertEquals(
            listOf(cardModelo), comCard?.cards,
        )
        assertEquals(
            listOf("E a 2ª temporada?"),
            comCard?.chips,
        )
        val semCard = reiMensagemResgate(
            "m2",
            ReiIaReply(text = "Resposta sem card."),
            parcial = "",
        )
        assertEquals("Resposta sem card.", semCard?.text)
        assertTrue(semCard!!.cards.isEmpty())
        val parcial = reiMensagemResgate(
            "m3", null, parcial = "Texto parcial do modelo",
        )
        assertEquals(
            "Texto parcial do modelo", parcial?.text,
        )
        assertNull(reiMensagemResgate("m4", null, ""))
        assertNull(
            reiMensagemResgate(
                "m5", ReiIaReply(text = "  "), "",
            ),
        )
    }

    @Test
    fun sugestoesLancandoNaoApagaResposta() {
        val chipsReply = listOf("chip do reply")
        val chips = reiApoioSeguro(chipsReply) {
            throw IllegalStateException("sugestoes")
        }
        assertEquals(chipsReply, chips)
        val cards = reiApoioSeguro(
            listOf(cardModelo),
        ) {
            throw IllegalStateException("dedup")
        }
        assertEquals(listOf(cardModelo), cards)
        val gate = reiApoioSeguro(false) {
            throw IllegalStateException("gate")
        }
        assertFalse(gate)
        val msg = reiMensagemResgate(
            "m1",
            ReiIaReply(
                text = "Texto do modelo.",
                cards = cards,
                chips = chips,
            ),
            parcial = "",
        )
        assertEquals("Texto do modelo.", msg?.text)
        assertEquals(chipsReply, msg?.chips)
    }

    @Test
    fun umCardEnrichLancandoNaoDerrubaOutros() {
        val a = AiAnimeCard(0, "A")
        val ruim = AiAnimeCard(0, "Ruim")
        val b = AiAnimeCard(0, "B")
        val resultado = runBlocking {
            AiLibraryGateway.enrichCardsSeguro(
                listOf(a, ruim, b),
            ) { card ->
                if (card.title == "Ruim") {
                    throw IllegalStateException("card ruim")
                }
                card.copy(
                    coverUrl = "https://cdn.example/" +
                        card.title + ".jpg",
                )
            }
        }
        assertEquals(3, resultado.size)
        assertEquals(
            "https://cdn.example/A.jpg",
            resultado[0].coverUrl,
        )
        assertEquals(ruim, resultado[1])
        assertEquals(
            "https://cdn.example/B.jpg",
            resultado[2].coverUrl,
        )
    }

    @Test
    fun placeholderComDetailEpisodiosResolve() {
        assertFalse(
            cardModelo.ehPlaceholderReiResolvivel(),
        )
        assertTrue(cardModelo.ehCardReiSemIdentidade())
        assertFalse(ReiFontes.cardPublico(cardModelo))
        val resolvido = AiAnimeCard(
            animeId = 0,
            title = "Horimiya (2021)",
            year = 2021,
            genres = listOf("Comedy"),
            scoreLabel = "★ 8.5",
            detail = "Fonte: AniList",
            aniListId = 124080,
            coverUrl = "https://cdn.example/h.jpg",
            coverUrls = listOf(
                "https://cdn.example/h.jpg",
            ),
            episodes = 13,
        )
        val fundido = reiFundirIdentidadeCard(
            cardModelo, resolvido,
            adultoBloqueado = false,
        )
        assertEquals(124080, fundido.aniListId)
        assertEquals(2021, fundido.year)
        assertEquals(
            "https://cdn.example/h.jpg",
            fundido.coverUrl,
        )
        assertEquals("Horimiya", fundido.title)
        assertEquals(
            "12 episódios • Romance", fundido.detail,
        )
        assertEquals(12, fundido.episodes)
        assertEquals(listOf("Romance"), fundido.genres)
        assertEquals("★ 8.2", fundido.scoreLabel)
        val adulto = reiFundirIdentidadeCard(
            cardModelo, resolvido,
            adultoBloqueado = true,
        )
        assertEquals(124080, adulto.aniListId)
        assertNull(adulto.coverUrl)
        assertTrue(adulto.coverUrls.isEmpty())
        val comCapa = cardModelo.copy(
            coverUrl = "https://cdn.example/modelo.jpg",
            coverUrls = listOf(
                "https://cdn.example/modelo.jpg",
            ),
        )
        val semIdentidade = reiFundirIdentidadeCard(
            comCapa,
            cardModelo,
            adultoBloqueado = false,
        )
        assertEquals(
            "https://cdn.example/modelo.jpg",
            semIdentidade.coverUrl,
        )
        val kitsu = cardModelo.copy(
            detail = "Fonte: Kitsu",
        )
        assertFalse(kitsu.ehCardReiSemIdentidade())
        assertTrue(ReiFontes.cardPublico(kitsu))
        assertFalse(
            AiAnimeCard(7, "Horimiya")
                .ehCardReiSemIdentidade(),
        )
        assertFalse(
            cardModelo.copy(aniListId = 1)
                .ehCardReiSemIdentidade(),
        )
    }

    @Test
    fun patchTrocaCapaSemTocarTexto() {
        val message = ReiIaMessage(
            id = "m1",
            fromUser = false,
            text = "Voz do modelo, intacta.",
            cards = listOf(cardModelo),
            chips = listOf("chip"),
        )
        val enriched = reiFundirIdentidadeCard(
            cardModelo,
            AiAnimeCard(
                animeId = 0,
                title = "Horimiya",
                year = 2021,
                aniListId = 124080,
                coverUrl = "https://cdn.example/h.jpg",
                coverUrls = listOf(
                    "https://cdn.example/h.jpg",
                ),
            ),
            adultoBloqueado = false,
        )
        val patched = reiPatchCardsMensagem(
            message, 0, cardModelo, enriched,
        )
        assertEquals(
            "Voz do modelo, intacta.", patched.text,
        )
        assertEquals(listOf("chip"), patched.chips)
        assertEquals(
            124080, patched.cards.single().aniListId,
        )
        assertEquals(
            "https://cdn.example/h.jpg",
            patched.cards.single().coverUrl,
        )
        assertEquals(
            "12 episódios • Romance",
            patched.cards.single().detail,
        )
        val local = AiAnimeCard(
            animeId = 7,
            title = "Local",
            detail = "detail local",
        )
        val msgLocal = message.copy(
            cards = listOf(local),
        )
        val patchedLocal = reiPatchCardsMensagem(
            msgLocal, 0, local,
            local.copy(
                detail = "outro",
                coverUrl = "https://cdn.example/l.jpg",
                coverUrls = listOf(
                    "https://cdn.example/l.jpg",
                ),
            ),
        )
        assertEquals(message.text, patchedLocal.text)
        assertEquals(
            "detail local",
            patchedLocal.cards.single().detail,
        )
        assertEquals(
            "https://cdn.example/l.jpg",
            patchedLocal.cards.single().coverUrl,
        )
        val gone = message.copy(
            cards = listOf(cardModelo.copy(gone = true)),
        )
        assertEquals(
            gone,
            reiPatchCardsMensagem(
                gone, 0, cardModelo, enriched,
            ),
        )
    }

    @Test
    fun publicarPrimeiroSemEsperaDeEnrich() {
        var dir: File? =
            File(System.getProperty("user.dir"))
        val rel = "app/src/main/kotlin/com/reianix/" +
            "reianix_local/ui/reiia/ReiIaScreen.kt"
        var fonte = ""
        while (dir != null && fonte.isEmpty()) {
            for (candidate in listOf(
                File(dir, rel), File(dir, "android/$rel"),
            )) {
                if (candidate.isFile) {
                    fonte = candidate.readText()
                }
            }
            dir = dir.parentFile
        }
        if (fonte.isEmpty()) {
            fail("ReiIaScreen.kt nao encontrado")
        }
        assertFalse(
            "sem espera 1,2s pre-publicacao",
            fonte.contains("1_200L"),
        )
        val send = fonte.substring(
            fonte.indexOf("fun send(text: String)"),
        )
        val mensagem = send.indexOf(
            "val assistantMessage = ReiIaMessage(",
        )
        val enrich = send.indexOf(".enrichCards(")
        assertTrue(
            "mensagem nasce antes do enrich",
            mensagem >= 0 && enrich > mensagem,
        )
        assertTrue(
            "resgate no catch do send",
            send.contains("publicarResgateOuErro()") &&
                send.contains("reiMensagemResgate"),
        )
        assertTrue(
            "publicado nao duplica no catch",
            send.contains("if (publicado) return"),
        )
    }
}
