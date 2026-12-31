package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Harness PURO do portão de slots (frente 01, 2026-12-24): decisão
 * extrair+decidir sem Android/Robolectric, extratores do cérebro
 * substituídos por stubs determinísticos. Casos = prints reais já no
 * repo + paráfrases novas de treino + controles negativos do §4 de
 * 01-slots.md. Nenhuma frase de held-out aqui.
 *
 * Destino no repo: android/app/src/test/kotlin/com/reianix/
 * reianix_local/data/reiia/ReiIaSlotGateTest.kt
 * A prova de ROTA (calls do FakeGateway) fica no snippet
 * harness-slots-snippet.kt, p/ colar em ReiIaBrainHarnessTest.kt.
 * Cada família imprime HARNESS slots-<familia> PASS.
 */
class ReiIaSlotGateTest {

    private fun gate(
        q: String,
        raw: String = q,
        quoted: String? = null,
        alias: String? = null,
        padrao: String? = null,
        residual: String? = null,
        ctx: String? = null,
        ambiguos: List<String> = emptyList(),
    ): Pair<SlotsExplicitos, DecisaoPortao> {
        val slots = ReiIaSlotGate.extrair(
            q = q,
            raw = raw,
            quotedTitle = quoted,
            alias = alias,
            tituloPadrao = { padrao },
            tituloResidual = residual,
            ctxTitulo = ctx,
            candidatosAmbiguos = ambiguos,
        )
        return slots to ReiIaSlotGate.decidir(slots)
    }

    private fun executa(
        caso: String,
        decisao: DecisaoPortao,
        rota: Rota,
    ): SlotsExplicitos {
        assertTrue("$caso: esperava Executar, veio $decisao",
            decisao is DecisaoPortao.Executar)
        val e = decisao as DecisaoPortao.Executar
        assertEquals("$caso rota", rota, e.rota)
        return e.slots
    }

    private fun passa(caso: String, decisao: DecisaoPortao) {
        assertEquals("$caso: esperava Passar", DecisaoPortao.Passar,
            decisao)
    }

    private fun clarifica(
        caso: String,
        decisao: DecisaoPortao,
    ): DecisaoPortao.Clarificar {
        assertTrue("$caso: esperava Clarificar, veio $decisao",
            decisao is DecisaoPortao.Clarificar)
        val c = decisao as DecisaoPortao.Clarificar
        assertFalse("$caso generico", c.pergunta.contains(
            "não entendi", true))
        assertTrue("$caso chips canonicos", c.chips.isNotEmpty())
        return c
    }

    @Test
    fun `slots print pessoal fala titulo novo vence contexto`() {
        // Print build 10595/10599: contexto Oshi no Ko, título novo
        // Lord of Mysteries, "o que o pessoal fala a respeito" é
        // comunidade/geral, nunca biblioteca nem derivado Especiais.
        val (slots, d) = gate(
            "lord of mysteries me oque fala a respeito dele",
            alias = "Lord of Mysteries", ctx = "Oshi no Ko",
        )
        val s = executa("pessoal-fala", d, Rota.COMUNIDADE)
        assertTrue(SlotKind.GERAL in slots.kinds)
        assertTrue(s.tituloNovo)
        assertEquals("lord of mysteries", s.titulo)
        val (_, d2) = gate(
            "lord of mysteries oque o pessoal fala a respeito",
            alias = "Lord of Mysteries", ctx = "Oshi no Ko",
        )
        executa("pessoal-fala-2", d2, Rota.COMUNIDADE)
        val (_, d3) = gate(
            "o que o pessoal fala de lord of mysteries",
            alias = "Lord of Mysteries",
        )
        executa("pessoal-fala-3", d3, Rota.COMUNIDADE)
        println("HARNESS slots-pessoal-fala PASS")
    }

    @Test
    fun `slots reconhece pessoal anda falando como comunidade`() {
        val (semFonte, d1) = gate(
            "black clover o que o pessoal anda falando",
            alias = "Black Clover",
        )
        assertTrue(SlotKind.FORUM in semFonte.kinds)
        val s1 = executa("pessoal-anda-falando", d1, Rota.COMUNIDADE)
        assertEquals("black clover", s1.titulo)

        val (comFonte, d2) = gate(
            "black clover season 2 oque o pessoal anda falando na comunidade",
            alias = "Black Clover",
        )
        assertTrue(SlotKind.FORUM in comFonte.kinds)
        val s2 = executa("pessoal-anda-falando-comunidade", d2, Rota.COMUNIDADE)
        assertEquals("black clover", s2.titulo)
        println("HARNESS slots-pessoal-anda-falando PASS")
    }

    @Test
    fun `slots kind trocado mesmo titulo e multi kind`() {
        val (_, d1) = gate(
            "e as reviews de lord of mysteries o que dizem",
            alias = "Lord of Mysteries",
        )
        val s1 = executa("reviews", d1, Rota.COMUNIDADE)
        assertTrue(SlotKind.REVIEW in s1.kinds)
        val (_, d2) = gate(
            "qual a nota de oshi no ko na comunidade do anilist",
            alias = "Oshi no Ko",
        )
        val s2 = executa("nota", d2, Rota.COMUNIDADE)
        assertTrue(SlotKind.NOTA in s2.kinds)
        assertEquals(SlotFonte.COMUNIDADE_ANILIST, s2.fonte)
        val (_, d3) = gate(
            "tem discussao do episodio final de frieren no forum",
            alias = "Frieren",
        )
        val s3 = executa("episodio", d3, Rota.COMUNIDADE)
        assertTrue(SlotKind.EPISODIO in s3.kinds)
        assertTrue(SlotKind.FORUM in s3.kinds)
        // Multi-kind positivo executa igual (quem compõe é a rota),
        // não é multi-intenção.
        val (_, d4) = gate(
            "nota e reviews de frieren", alias = "Frieren",
        )
        val s4 = executa("multi-kind", d4, Rota.COMUNIDADE)
        assertTrue(SlotKind.NOTA in s4.kinds)
        assertTrue(SlotKind.REVIEW in s4.kinds)
        assertFalse(s4.multiIntencao)
        println("HARNESS slots-kinds PASS")
    }

    @Test
    fun `slots opiniao titulo novo e negacao de kind`() {
        val (_, d1) = gate(
            "oshi no ko presta", alias = "Oshi no Ko",
            ctx = "Frieren",
        )
        val s1 = executa("opiniao", d1, Rota.OPINIAO)
        assertTrue(s1.tituloNovo)
        val (_, d2) = gate(
            "oshi no ko e bom mesmo", alias = "Oshi no Ko",
            ctx = "Frieren",
        )
        executa("opiniao-2", d2, Rota.OPINIAO)
        // Kind negado sai, opinião executa.
        val (slots3, d3) = gate(
            "nao quero nota so me diz se frieren presta",
            alias = "Frieren",
        )
        assertTrue(SlotKind.NOTA in slots3.kindsNegados)
        assertFalse(SlotKind.NOTA in slots3.kinds)
        executa("negacao-opiniao", d3, Rota.OPINIAO)
        // "sem spoiler" não nega kind.
        val (_, d4) = gate(
            "reviews sem spoiler de frieren", alias = "Frieren",
        )
        val s4 = executa("sem-spoiler", d4, Rota.COMUNIDADE)
        assertTrue(SlotKind.REVIEW in s4.kinds)
        println("HARNESS slots-opiniao-negacao PASS")
    }

    @Test
    fun `slots fonte explicita e contradicao`() {
        val (_, d1) = gate(
            "sem olhar minha biblioteca qual a nota de frieren",
            alias = "Frieren",
        )
        val s1 = executa("sem-biblioteca", d1, Rota.COMUNIDADE)
        assertEquals(SlotFonte.COMUNIDADE_ANILIST, s1.fonte)
        // Biblioteca pura sem kind de comunidade: portão não rouba.
        val (_, d2) = gate(
            "frieren ta na minha biblioteca", alias = "Frieren",
        )
        passa("biblioteca-pura", d2)
        // Contradição: clarifica nomeando as duas fontes, chips
        // canônicos, nenhuma execução nesse turno.
        val (_, d3) = gate(
            "qual a nota de frieren na minha biblioteca",
            alias = "Frieren",
        )
        val c = clarifica("contradicao", d3)
        assertTrue(c.pergunta.contains("comunidade do AniList"))
        assertTrue(c.pergunta.contains("biblioteca"))
        assertTrue(c.chips.any { it.contains("comunidade do AniList") })
        assertTrue(c.chips.any { it.contains("minha biblioteca") })
        println("HARNESS slots-fonte PASS")
    }

    @Test
    fun `slots correcao de entidade`() {
        val (_, d1) = gate(
            "falei lord of mysteries nao loid of mysteries",
            alias = "Lord of Mysteries", ctx = "Loid of Mysteries",
        )
        val s1 = executa("correcao", d1, Rota.COMUNIDADE)
        assertEquals("lord of mysteries", s1.correcao?.certo)
        assertEquals("loid of mysteries", s1.correcao?.errado)
        val (_, d2) = gate(
            "corrige ai era o loid forger o espiao",
        )
        val s2 = executa("correcao-personagem", d2, Rota.COMUNIDADE)
        assertTrue(s2.correcao!!.certo.contains("loid forger"))
        // Troca de gênero não é frame de entidade.
        val (slots3, d3) = gate("troca romance por acao")
        assertTrue(slots3.correcao == null)
        passa("troca-genero", d3)
        // Opinião errada não vira correção.
        val (slots4, _) = gate("nao e bom e otimo")
        assertTrue(slots4.correcao == null)
        println("HARNESS slots-correcao PASS")
    }

    @Test
    fun `slots controles negativos nao rouba`() {
        // Substring: "nota" dentro de "anotei" não vira kind.
        val (slots1, d1) = gate(
            "anotei aqui depois vejo frieren",
            residual = "frieren",
        )
        assertFalse(SlotKind.NOTA in slots1.kinds)
        passa("anotei", d1)
        // Multi-intenção: multi entrega as duas partes.
        val (_, d2) = gate(
            "manda 3 romances de fora e me diz a nota de frieren",
            alias = "Frieren",
        )
        passa("multi", d2)
        // Recomendação com gênero: residual gênero não vira título.
        val (_, d3) = gate(
            "me indica um romance curtinho", residual = "romance",
        )
        passa("recomendacao-genero", d3)
        // Escrita: recusa de fase 1 continua dona.
        val (_, d4) = gate(
            "posta no forum que frieren e bom", alias = "Frieren",
        )
        passa("escrita", d4)
        // Factual sem kind: contagem de episódios não é EPISODIO.
        val (_, d5) = gate(
            "quantos episodios tem frieren", alias = "Frieren",
        )
        passa("factual-episodios", d5)
        println("HARNESS slots-negativos PASS")
    }

    @Test
    fun `slots continuacao sem titulo e titulo baixo`() {
        // Continuação legítima com foco: não pede título de novo.
        val (_, d1) = gate("e as reviews", ctx = "Frieren")
        passa("continuacao", d1)
        val (_, d2) = gate("qual a nota dele", ctx = "Frieren")
        passa("continuacao-dele", d2)
        // Kind sem título e sem foco: clarifica pedindo o anime.
        val (_, d3) = gate("qual a nota")
        val c3 = clarifica("sem-titulo", d3)
        assertTrue(c3.pergunta.contains("qual anime", true))
        // Residual gênero com kind: BAIXA clarifica nomeando.
        val (slots4, d4) = gate(
            "qual a nota de romance", residual = "romance",
        )
        assertEquals(TituloConfianca.BAIXA, slots4.tituloConfianca)
        clarifica("titulo-genero", d4)
        // Residual nome próprio: MEDIA limpa executa.
        val (_, d5) = gate(
            "qual a nota de frieren", residual = "frieren",
        )
        val s5 = executa("residual-media", d5, Rota.COMUNIDADE)
        assertEquals(TituloConfianca.MEDIA, s5.tituloConfianca)
        println("HARNESS slots-continuacao PASS")
    }

    @Test
    fun `slots titulo aspas mascara kind e ambiguidade`() {
        // Palavra de kind dentro do título entre aspas não vira kind
        // extra; título citado é ALTA.
        val (_, d1) = gate(
            "qual a nota de nota de amor",
            quoted = "Nota de Amor",
        )
        val s1 = executa("aspas", d1, Rota.COMUNIDADE)
        assertEquals("nota de amor", s1.titulo)
        assertEquals(TituloConfianca.ALTA, s1.tituloConfianca)
        // Dois candidatos fuzzy próximos + MEDIA: desambigua, não chuta.
        val slots = SlotsExplicitos(
            kinds = setOf(SlotKind.NOTA),
            titulo = "lord",
            tituloConfianca = TituloConfianca.MEDIA,
            candidatosAmbiguos = listOf(
                "Lord of Mysteries", "Loid Forger",
            ),
        )
        val c = clarifica(
            "ambiguo", ReiIaSlotGate.decidir(slots),
        )
        assertTrue(c.pergunta.contains("Lord of Mysteries"))
        assertTrue(c.pergunta.contains("Loid Forger"))
        // Chip canônico fecha o slot: a frase do chip, normalizada,
        // executa pelo próprio portão no turno seguinte.
        val chip = ReiIaSlotGate.fraseCanonica(
            SlotKind.NOTA, "Lord of Mysteries", aspas = true,
        )
        val (_, dChip) = gate(
            "qual a nota de \"lord of mysteries\" " +
                "na comunidade do anilist",
            quoted = "Lord of Mysteries",
        )
        executa("chip-canonico $chip", dChip, Rota.COMUNIDADE)
        println("HARNESS slots-aspas-ambiguidade PASS")
    }
}
