package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Frente 6 — QA harness das caixinhas (2026-12-25, PR #673).
 * Destino no repo: android/app/src/test/kotlin/com/reianix/
 * reianix_local/data/reiia/ReiCaixinhaQaHarnessTest.kt
 *
 * Comportamental: Brain REAL + FakeGateway deterministico do
 * ReiIaBrainHarnessTest (sem rede, sem AniList real). Cobre:
 * chip pequeno/curto, caixinha so abre a pedido (nada executa
 * sozinho), pt-BR sem ingles cru, resposta sem repeticao
 * (dentro da resposta, entre turnos e no "mais") e a fila do
 * modo de teste entrando pelo mesmo caminho de uma pergunta
 * digitada (falha num caso nao trava a bateria).
 * Contrato de tela (chip renderizado pequeno, navegacao so no
 * clique, entrada do modo teste) fica em ReiCaixinhaUiContractTest.
 */
private typealias Gw = ReiIaBrainHarnessTest.FakeGateway

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiCaixinhaQaHarnessTest {

    private fun brain(
        gw: Gw,
        kiloAsk: (suspend (String) -> String?)? = null,
    ) = ReiIaBrain(
        gw,
        ReiIaKnowledge(RuntimeEnvironment.getApplication()),
        kiloAsk = kiloAsk,
    )

    private fun ask(
        gw: Gw, q: String,
        session: ReiIaSession = ReiIaSession(),
        kiloAsk: (suspend (String) -> String?)? = null,
    ): ReiIaReply = runBlocking {
        brain(gw, kiloAsk).reply(
            q, ReiIaPersonality.AMIGAVEL,
            session, emptyList(), true)
    }

    /** Turno igual ao da tela: contexto/foco da resposta +
     * historico com pergunta e resposta (cards e chips). */
    private fun turn(
        gw: Gw, q: String, session: ReiIaSession,
        kiloAsk: (suspend (String) -> String?)? = null,
    ): Pair<ReiIaReply, ReiIaSession> {
        val r = ask(gw, q, session, kiloAsk)
        val next = ReiIaSession(
            focusAnimeId = if (r.clearFocus) null
                else r.focusAnimeId ?: session.focusAnimeId,
            focusTitle = if (r.clearFocus) null
                else r.focusTitle ?: session.focusTitle,
            pendingCandidates = r.pendingCandidates,
            context = r.context ?: session.context,
            history = session.history + listOf(
                ReiIaMessage("u-${session.history.size}",
                    true, q),
                ReiIaMessage("r-${session.history.size}",
                    false, r.text, cards = r.cards,
                    chips = r.chips),
            ),
        )
        return r to next
    }

    private fun assertSemTravei(q: String, r: ReiIaReply) {
        assertTrue("texto vazio: $q", r.text.isNotBlank())
        assertFalse("Travei: $q -> ${r.text}",
            r.text.startsWith("Travei"))
        assertFalse("nesta fase: $q",
            r.text.contains("nesta fase", true))
        assertFalse("generico: $q -> ${r.text}",
            r.text.contains("não entendi", true) ||
                r.text.contains("nao entendi", true))
    }

    // ---------- caixinha: chip pequeno (texto curto) ----------

    @Test
    fun `chip pequeno curto sem duplicar e em portugues`() {
        val perguntas = listOf(
            "oi",
            "quantos animes eu tenho?",
            "o que você consegue fazer?",
            "recomenda 3 de romance de fora da biblioteca",
            "me recomenda um anime da minha biblioteca",
        )
        var algumComChip = false
        for (q in perguntas) {
            val r = ask(Gw(), q)
            assertSemTravei(q, r)
            if (r.chips.isNotEmpty()) algumComChip = true
            assertTrue("chips demais ($q): ${r.chips}",
                r.chips.size <= 6)
            val normalizados = r.chips.map {
                it.trim().lowercase()
            }
            assertEquals("chip duplicado ($q): ${r.chips}",
                normalizados.size,
                normalizados.distinct().size)
            for (chip in r.chips) {
                assertTrue("chip vazio ($q)", chip.isNotBlank())
                // Chip pequeno estilo Nyx: rotulo curto, uma
                // linha so — frase longa nao e caixinha.
                assertTrue(
                    "chip longo (${chip.length} chars): $chip",
                    chip.length <= 48)
                assertFalse("chip com quebra de linha: $chip",
                    chip.contains("\n"))
                assertFalse("chip em ingles: $chip",
                    Regex(
                        "\\b(the|what|which|show me|recommend|" +
                            "library|watching|score)\\b",
                        RegexOption.IGNORE_CASE,
                    ).containsMatchIn(chip))
            }
        }
        assertTrue("nenhuma resposta trouxe chip",
            algumComChip)
        println("QA6 chip-pequeno PASS")
    }

    // ---------- abre so a pedido ----------

    @Test
    fun `chip nao executa sozinho so quando pedido`() {
        val gw = Gw()
        val r = ask(gw, "oi")
        assertSemTravei("oi", r)
        assertTrue("sem chip pra testar: ${r.text}",
            r.chips.isNotEmpty())
        // Mostrar a caixinha nao pode ter disparado o pedido
        // dela: nenhuma chamada do gateway e o texto do chip.
        for (chip in r.chips) {
            assertFalse(
                "chip executou sozinho: $chip calls=${gw.calls}",
                gw.calls.any {
                    it.contains(chip, ignoreCase = true)
                })
        }
        // Pedido explicito (toque = enviar o texto do chip)
        // entra como pergunta normal e responde sem travar.
        val chipContagem = r.chips.firstOrNull {
            it.contains("quantos", true)
        }
        if (chipContagem != null) {
            val antes = gw.calls.size
            val r2 = ask(gw, chipContagem)
            assertSemTravei(chipContagem, r2)
            assertTrue(
                "chip tocado nao consultou: calls=${gw.calls}",
                gw.calls.size > antes)
        }
        println("QA6 chip-so-a-pedido PASS")
    }

    @Test
    fun `card da caixinha abre so item valido`() {
        // Todo card mostrado tem destino interno valido
        // (AniList ou biblioteca) e nao esta marcado como
        // sumido: tocar nunca abre tela vazia/errada.
        val gw = Gw()
        val r = ask(gw,
            "recomenda 3 de romance de fora da biblioteca")
        assertSemTravei("recomenda fora", r)
        assertTrue("sem cards: ${r.text}", r.cards.isNotEmpty())
        for (card in r.cards) {
            assertTrue("card sem destino: $card",
                (card.aniListId ?: 0) > 0 || card.animeId > 0)
            assertFalse("card sumido clicavel: $card", card.gone)
            assertTrue("card sem titulo: $card",
                card.title.isNotBlank())
        }
        val ids = r.cards.map { it.aniListId ?: it.animeId }
        assertEquals("card repetido na mesma caixinha: $ids",
            ids.size, ids.distinct().size)
        println("QA6 card-destino-valido PASS")
    }

    // ---------- pt-BR sem ingles ----------

    @Test
    fun `pt-BR pergunta em ingles e sem ingles nao vaza cru`() {
        // Pedido em ingles que ele entende: responde em pt.
        val rEn = ask(Gw(),
            "what is the score of frieren in english?")
        assertSemTravei("score frieren", rEn)
        assertFalse("respondeu em ingles: ${rEn.text}",
            rEn.text.contains("score", true))
        assertTrue("sem nota na resposta: ${rEn.text}",
            rEn.text.contains("nota", true) ||
                rEn.text.contains("★"))

        // "sem ingles": review crua em ingles nao cola na
        // resposta; ele declara que nao colou/traduziu.
        val gw = Gw().apply {
            reviewSummary = "the ending song hits different"
            reviewTranslated = false
        }
        val rSem = ask(gw,
            "me resume as reviews de frieren sem ingles")
        assertSemTravei("reviews sem ingles", rSem)
        assertFalse("ingles cru vazou: ${rSem.text}",
            rSem.text.contains("ending song", true))
        assertTrue("nao declarou o sem-ingles: ${rSem.text}",
            rSem.text.contains("sem inglês", true) ||
                rSem.text.contains("traduzida", true) ||
                rSem.text.contains("português", true))

        // Traduzindo tudo: idem, nada de frase crua.
        val gw2 = Gw().apply {
            reviewSummary =
                "the pacing is amazing and emotional"
            reviewTranslated = false
        }
        val rTrad = ask(gw2,
            "resume as reviews de Mob Psycho " +
                "traduzindo tudo pra português")
        assertSemTravei("reviews traduzindo", rTrad)
        assertFalse("ingles cru vazou: ${rTrad.text}",
            rTrad.text.contains("pacing is amazing", true))
        println("QA6 pt-BR-sem-ingles PASS")
    }

    // ---------- resposta sem repeticao ----------

    @Test
    fun `resposta sem frase repetida dentro dela`() {
        val perguntas = listOf(
            "oi",
            "quem é você?",
            "quantos animes eu tenho?",
            "recomenda 3 de romance de fora da biblioteca",
            "o que você consegue fazer?",
        )
        for (q in perguntas) {
            val r = ask(Gw(), q)
            assertSemTravei(q, r)
            val frases = r.text
                .split(Regex("[.!?\\n]+"))
                .map { it.trim().lowercase() }
                .filter { it.length >= 12 }
            assertEquals(
                "frase repetida ($q): ${r.text}",
                frases.size, frases.distinct().size)
            assertFalse("palavra presta ($q): ${r.text}",
                Regex("\\bpresta\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn(r.text))
        }
        println("QA6 sem-repeticao-dentro PASS")
    }

    @Test
    fun `mesma pergunta em seguida nao repete a resposta`() {
        val gw = Gw()
        var s = ReiIaSession()
        val (r1, s1) = turn(gw, "quantos animes eu tenho?", s)
        s = s1
        assertSemTravei("quantos 1", r1)
        val (r2, _) = turn(gw, "quantos animes eu tenho?", s)
        assertSemTravei("quantos 2", r2)
        // Fato pode repetir; a frase, nao (regra do dono).
        assertFalse(
            "resposta identica em sequencia: ${r2.text}",
            r1.text.trim() == r2.text.trim())
        println("QA6 sem-repeticao-turnos PASS")
    }

    @Test
    fun `mais nao repete card ja mostrado`() {
        val gw = Gw()
        var s = ReiIaSession()
        val (r1, s1) = turn(gw,
            "recomenda 3 de romance de fora da biblioteca", s)
        s = s1
        assertSemTravei("recomenda 3 fora", r1)
        assertEquals("3 cards: ${r1.text}", 3, r1.cards.size)
        val (r2, _) = turn(gw, "mais", s)
        assertSemTravei("mais", r2)
        assertTrue("mais sem cards: ${r2.text}",
            r2.cards.isNotEmpty())
        val ids1 = r1.cards.map { it.aniListId }.toSet()
        val ids2 = r2.cards.map { it.aniListId }.toSet()
        assertTrue(
            "mais repetiu card: $ids1 x $ids2 texto=${r2.text}",
            ids1.intersect(ids2).isEmpty())
        println("QA6 mais-sem-repetir PASS")
    }

    // ---------- modo teste: pergunta entra ----------

    @Test
    fun `modo teste fila entra pergunta e falha nao trava`() {
        // Contrato da bateria automatizada: cada pergunta da
        // fila entra pelo MESMO caminho da digitada (turno com
        // historico/contexto), gera par pergunta+resposta, e
        // um caso que falha (AniList fora) nao trava os
        // seguintes nem vira Travei/crash.
        val gw = Gw()
        var s = ReiIaSession()
        val fila = listOf(
            "quantos animes eu tenho?",
            "recomenda 2 de romance de fora da biblioteca",
            "e a nota dele?",
        )
        for (q in fila) {
            val (r, next) = turn(gw, q, s)
            s = next
            assertSemTravei("modo teste: $q", r)
        }
        assertEquals("historico da bateria",
            fila.size * 2, s.history.size)
        assertEquals("perguntas na ordem da fila", fila,
            s.history.filter { it.fromUser }.map { it.text })

        // Caso com AniList fora no meio: registra e segue.
        val gwFalha = Gw().apply { failAni = true }
        var sf = ReiIaSession()
        val (rFalha, sf1) = turn(gwFalha,
            "recomenda 2 de romance de fora da biblioteca", sf)
        sf = sf1
        assertTrue("falha sem texto: ${rFalha.text}",
            rFalha.text.isNotBlank())
        assertFalse("falha virou Travei: ${rFalha.text}",
            rFalha.text.startsWith("Travei"))
        val (rDepois, _) = turn(gwFalha,
            "quantos animes eu tenho?", sf)
        assertSemTravei("depois da falha", rDepois)
        println("QA6 modo-teste-fila PASS")
    }

    // ---------- build 10930: Horimiya apos Witch ----------

    @Test
    fun `horimiya opiniao episodios nao volta witch`() {
        // Print exato: "Witch Hat Atelier é bom?"
        // (card Witch) -> "e o Horimiya é bom? ele
        // tem quantos episodios?" respondia so
        // "Tem 13 episódios no total!", com card e
        // sugestoes Witch repetidos. O "ele" e o
        // Horimiya do item 1, nao o foco anterior.
        val gw = Gw().apply {
            factualCards = listOf(
                AiAnimeCard(
                    0, "Witch Hat Atelier", 2026,
                    listOf("Fantasy"), "★ 8,5",
                    aniListId = 999001, episodes = 12,
                ),
                AiAnimeCard(
                    0, "Horimiya", 2021,
                    listOf("Romance", "Drama"),
                    "★ 8,2",
                    aniListId = 124080, episodes = 13,
                ),
            )
        }
        val prompts = mutableListOf<String>()
        val kiloAsk: suspend (String) -> String? =
            { prompt ->
                prompts += prompt
                when {
                    "perguntas numeradas" in prompt ->
                        "1. Vale a pena, sim: romance " +
                            "leve e direto ao ponto.\n" +
                            "2. Tem 13 episódios no total!"
                    // Modelo responde tambem no
                    // factual com pronome, lendo
                    // foco e card do prompt (atalho
                    // local e so fallback).
                    "Pergunta atual: e quantos " +
                        "episódios ele tem?" in prompt ->
                        "Horimiya tem 13 episódios " +
                            "no total, então é " +
                            "curtinho e dá pra " +
                            "maratonar sem cansar."
                    else ->
                        "Vale a pena, sim: fantasia " +
                            "bonita e bem feita."
                }
            }
        var s = ReiIaSession()
        val (r1, s1) = turn(
            gw, "Witch Hat Atelier é bom?", s,
            kiloAsk,
        )
        s = s1
        assertSemTravei("witch bom", r1)
        assertEquals(
            listOf("Witch Hat Atelier"),
            r1.cards.map { it.title },
        )
        assertEquals("Witch Hat Atelier", s.focusTitle)

        val callsAntes = gw.calls.size
        val (r2, s2) = turn(
            gw,
            "e o Horimiya é bom? ele tem quantos episodios?",
            s, kiloAsk,
        )
        s = s2
        assertSemTravei("horimiya bom episodios", r2)
        // Opiniao E total, sem Witch/12.
        assertTrue(
            "opiniao no texto: ${r2.text}",
            r2.text.contains("Vale a pena", true),
        )
        assertTrue(
            "13 episodios no texto: ${r2.text}",
            r2.text.contains("13 episódios", true),
        )
        assertFalse(
            "witch vazou no texto: ${r2.text}",
            r2.text.contains("Witch", true) ||
                r2.text.contains("12 episódios", true),
        )
        // Card so Horimiya.
        assertEquals(
            "cards turno2: ${r2.cards}",
            listOf("Horimiya"),
            r2.cards.map { it.title },
        )
        // Chips sem Witch, sem repetir turno1 e
        // sem reoferecer opiniao/episodios.
        assertTrue(
            "chips witch: ${r2.chips}",
            r2.chips.none {
                it.contains("Witch", true)
            },
        )
        assertTrue(
            "chips repetiram turno1: " +
                "${r1.chips} x ${r2.chips}",
            r1.chips.intersect(r2.chips.toSet())
                .isEmpty(),
        )
        assertTrue(
            "chip opiniao/episodios repetido: " +
                "${r2.chips}",
            r2.chips.none {
                it.contains("vale a pena", true) ||
                    it.contains(
                        "quantos episódios", true,
                    ) ||
                    it.contains(
                        "quantos episodios", true,
                    )
            },
        )
        // Gateway do turno2 nunca buscou Witch;
        // buscou Horimiya com titulo limpo.
        val calls2 = gw.calls.drop(callsAntes)
        assertTrue(
            "calls turno2 com witch: $calls2",
            calls2.none {
                it.contains("witch", true)
            },
        )
        assertTrue(
            "calls turno2 sem horimiya: $calls2",
            calls2.any {
                it.contains("horimiya", true)
            },
        )
        assertTrue(
            "titulo sujo na busca: $calls2",
            calls2.none {
                it.contains("e o horimiya", true)
            },
        )
        // Dados por item do prompt: Horimiya/13,
        // sem Witch.
        val prompt2 = prompts.last()
        val dados = prompt2
            .substringAfter("Dados por item", "")
        assertTrue(
            "sem secao dados: $prompt2",
            dados.isNotBlank(),
        )
        assertTrue(
            "dados sem horimiya/13: $dados",
            dados.contains("Horimiya") &&
                dados.contains("13"),
        )
        assertFalse(
            "dados com witch: $dados",
            dados.contains("Witch", true),
        )
        // Foco virou Horimiya (sessao e contexto),
        // Witch foi pra pilha de focos anteriores.
        assertEquals("Horimiya", r2.focusTitle)
        assertEquals("Horimiya", s.focusTitle)
        assertEquals(
            "Horimiya", s.context.focusTitle,
        )
        assertEquals(
            "Horimiya", s.context.communityTitle,
        )
        assertEquals("Horimiya", s.context.seedTitle)
        assertTrue(
            "witch fora da pilha: " +
                "${s.context.previousFocusTitles}",
            s.context.previousFocusTitles.any {
                it.contains("Witch", true)
            },
        )
        // Controle: pronome no turno seguinte
        // continua Horimiya.
        val callsAntes3 = gw.calls.size
        val (r3, _) = turn(
            gw, "e quantos episódios ele tem?", s,
            kiloAsk,
        )
        assertSemTravei("pronome horimiya", r3)
        // Prompt do turno3: foco e card sao
        // Horimiya/13 (historico pode citar
        // Witch, foco e dados nao).
        val prompt3 = prompts.last()
        assertTrue(
            "foco prompt3: $prompt3",
            prompt3.contains("em foco é Horimiya"),
        )
        assertTrue(
            "card prompt3: $prompt3",
            prompt3.contains(
                "Horimiya (2021), 13 episodios",
            ),
        )
        assertFalse(
            "witch/fantasia no texto3: ${r3.text}",
            r3.text.contains("Witch", true) ||
                r3.text.contains("fantasia", true) ||
                r3.text.contains("12 episódios", true),
        )
        assertTrue(
            "pronome perdeu horimiya: ${r3.text} " +
                "${r3.cards}",
            r3.text.contains("13 episódios", true) &&
                r3.cards.map { it.title } ==
                listOf("Horimiya"),
        )
        assertTrue(
            "calls turno3 com witch: " +
                "${gw.calls.drop(callsAntes3)}",
            gw.calls.drop(callsAntes3).none {
                it.contains("witch", true)
            },
        )
        println("QA6 horimiya-10930 PASS")
    }
}
