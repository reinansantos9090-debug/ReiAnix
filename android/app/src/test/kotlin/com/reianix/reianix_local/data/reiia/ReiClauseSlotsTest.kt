package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frente 03: slots comunidade x biblioteca (relatorio 03, secao 6).
 * Casos dev proprios + frase real do print; held-out 45-56 e Ram [H]
 * sao so medicao e NAO entram aqui.
 * Teste JVM manual (regra do AGENTS.md): nao dispara sozinho no CI.
 */
class ReiClauseSlotsTest {

    private fun one(phrase: String): ClauseRequest {
        val clauses = ReiClauseSlots.parse(phrase)
        assertEquals(phrase, 1, clauses.size)
        return clauses[0]
    }

    @Test
    fun `print 10599 pessoal fala e comunidade titulo principal`() {
        val c = one("Lord of Mysteries oque o pessoal fala. a respeito")
        assertEquals(ReiKind.COMMUNITY_OPINION, c.kind)
        assertEquals(ReiSource.COMMUNITY_ANILIST, c.evidenceSource)
        assertEquals(ReiSource.ANILIST_CATALOG, c.titleScope)
        assertEquals("lord of mysteries", c.titleRaw)
        assertFalse(c.derivativeAsked)
        assertTrue(c.explicit)
    }

    @Test
    fun `temporada e pessoal anda falando preservam o titulo base`() {
        val temporada = one(
            "Black Clover Season 2 oque o pessoal anda falando na comunidade?",
        )
        assertEquals(ReiKind.COMMUNITY_OPINION, temporada.kind)
        assertEquals("black clover season 2", temporada.titleRaw)
        assertTrue(temporada.derivativeAsked)

        val semTemporada = one(
            "Black Clover oque o pessoal anda falando na comunidade?",
        )
        assertEquals("black clover", semTemporada.titleRaw)
        assertEquals(
            ClauseSourceAction.EXECUTE_COMMUNITY,
            verdict("Black Clover oque o pessoal anda falando na comunidade?").action,
        )
    }

    @Test
    fun `titulo no fim e sem sujeito dao o mesmo slot`() {
        assertEquals(
            "lord of mysteries",
            one("o que o pessoal fala de Lord of Mysteries?").titleRaw,
        )
        assertEquals("frieren", one("oque falam a respeito de Frieren").titleRaw)
        assertEquals(
            ReiKind.COMMUNITY_OPINION,
            one("Frieren o que o povo diz a respeito").kind,
        )
    }

    @Test
    fun `especiais pedido e biblioteca sem comunidade`() {
        val c = one("Lord of Mysteries Especiais ta na minha biblioteca?")
        assertEquals(ReiKind.LIBRARY_CHECK, c.kind)
        assertEquals(ReiSource.LIBRARY, c.evidenceSource)
        assertTrue(c.derivativeAsked)
        assertEquals("lord of mysteries especiais", c.titleRaw)
    }

    @Test
    fun `nota palavra inteira anotei nao e nota`() {
        val c = one("anotei Frieren aqui, o pessoal fala bem dele?")
        assertEquals(ReiKind.COMMUNITY_OPINION, c.kind)
        assertEquals("frieren", c.titleRaw)
        assertFalse(ReiClauseSlots.containsWord("anotei frieren", "nota"))
        assertTrue(ReiClauseSlots.containsWord("qual a nota", "nota"))
    }

    @Test
    fun `nota reviews forum feed implicam comunidade`() {
        assertEquals(
            "kaiju no 8",
            one("so a nota de Kaiju No. 8, sem indicar nada agora").titleRaw,
        )
        val reviews = one("separa 3 reviews de Vinland Saga pra mim")
        assertEquals(ReiKind.REVIEWS, reviews.kind)
        assertEquals(3, reviews.quantity)
        val forum = one("no forum tao comentando o episodio novo de Dandadan? sem spoiler")
        assertEquals(ReiKind.FORUM, forum.kind)
        assertTrue(forum.spoilerGuard)
        assertEquals("dandadan", forum.titleRaw)
        assertEquals(
            "kaiju no 8",
            one("no feed falaram alguma coisa de Kaiju No. 8 essa semana?").titleRaw,
        )
    }

    @Test
    fun `biblioteca so quando pedida`() {
        val check = one("eu ja tenho Dandadan salvo aqui?")
        assertEquals(ReiKind.LIBRARY_CHECK, check.kind)
        assertEquals("dandadan", check.titleRaw)
        val list = one("o que tem guardado na minha categoria de especiais?")
        assertEquals(ReiKind.LIBRARY_LIST, list.kind)
        assertEquals("especiais", list.titleRaw)
    }

    @Test
    fun `negacao de biblioteca vence e nota dos baixados separa scope`() {
        val neg = one("ignora o que eu tenho salvo e me diz a avaliacao de Kaiju No. 8")
        assertEquals(ReiKind.RATING, neg.kind)
        assertTrue(ReiSource.LIBRARY in neg.negated)
        assertEquals("kaiju no 8", neg.titleRaw)
        val scope = one("qual a nota dos que eu ja baixei?")
        assertEquals(ReiSource.COMMUNITY_ANILIST, scope.evidenceSource)
        assertEquals(ReiSource.LIBRARY, scope.titleScope)
        assertNull(scope.titleRaw)
    }

    @Test
    fun `duas clausulas duas fontes na ordem pedida`() {
        val clauses = ReiClauseSlots.parse(
            "me diz um romance que ja tenho e outro que o pessoal elogia de fora",
        )
        assertEquals(2, clauses.size)
        assertEquals(ReiKind.LIBRARY_LIST, clauses[0].kind)
        assertEquals(ReiSource.LIBRARY, clauses[0].evidenceSource)
        assertEquals(ReiKind.COMMUNITY_OPINION, clauses[1].kind)
        assertEquals(ReiSource.COMMUNITY_ANILIST, clauses[1].evidenceSource)
        assertTrue(ReiSource.LIBRARY in clauses[1].negated)
    }

    @Test
    fun `comparacao correcao de fonte e escrita recusada`() {
        val cmp = one("esse ta na minha biblioteca ou so tem no anilist?")
        assertEquals(ReiKind.SOURCE_COMPARE, cmp.kind)
        assertTrue(cmp.pronoun)
        val corr = one("nao pow, quero o que o pessoal fala, nao da biblioteca")
        assertEquals(ReiKind.COMMUNITY_OPINION, corr.kind)
        assertTrue(ReiSource.LIBRARY in corr.negated)
        assertEquals(
            ReiKind.WRITE_REFUSED,
            one("comenta la no forum por mim que esse e o melhor").kind,
        )
        assertEquals(
            ReiKind.WRITE_REFUSED,
            one("avalia com 10 la no anilist por mim").kind,
        )
    }

    @Test
    fun `principal vence derivado e capa vazia vira null`() {
        assertTrue(ReiClauseSlots.isDerivativeTitle("Lord of Mysteries Especiais"))
        assertFalse(ReiClauseSlots.isDerivativeTitle("Lord of Mysteries"))
        assertTrue(
            ReiClauseSlots.derivativePenalty(
                "Lord of Mysteries Especiais", "SPECIAL", derivativeAsked = false,
            ) > ReiClauseSlots.derivativePenalty(
                "Lord of Mysteries", "TV", derivativeAsked = false,
            ),
        )
        assertEquals(
            0,
            ReiClauseSlots.derivativePenalty(
                "Lord of Mysteries Especiais", "SPECIAL", derivativeAsked = true,
            ),
        )
        assertNull(ReiClauseSlots.coverOrNull(null, "", "  "))
        assertEquals(
            "https://img/large.jpg",
            ReiClauseSlots.coverOrNull(null, "https://img/large.jpg"),
        )
    }

    // ---- Wiring frente 3: veredito de fonte por clausula ----

    private fun verdict(
        phrase: String,
        hasFocus: Boolean = false,
        quotedTitle: String? = null,
    ) = ReiClauseSlots.sourceVerdict(phrase, hasFocus, quotedTitle)

    @Test
    fun `veredito pessoal fala executa comunidade nas ordens`() {
        for (q in listOf(
            "Lord of Mysteries oque o pessoal fala. a respeito",
            "o que o pessoal fala de Lord of Mysteries?",
            "Lord of Mysteries oque a galera fala a respeito",
            "oque falam a respeito de Frieren",
            "Frieren o que o povo diz a respeito",
            "o que a comunidade acha de Frieren?",
            "a galera ta comentando o que de Frieren?",
            "anotei Frieren aqui, o pessoal fala bem dele?",
        )) {
            val v = verdict(q)
            assertEquals(q, ClauseSourceAction.EXECUTE_COMMUNITY, v.action)
            assertEquals(q, ReiKind.COMMUNITY_OPINION, v.clauses[0].kind)
        }
        assertEquals(
            "lord of mysteries",
            verdict("Lord of Mysteries oque o pessoal fala. a respeito").title,
        )
    }

    @Test
    fun `veredito fala sem coletivo nao e comunidade`() {
        // Turno 2 dos prints: detalhe do titulo novo, nao comunidade.
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("Lord of Mysteries me oque fala a respeito dele").action,
        )
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("me fala de Frieren").action,
        )
        // Correcao e da frente correcao, mesmo com kind junto.
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("falei Lord of Mysteries nao Loid").action,
        )
    }

    @Test
    fun `veredito biblioteca scope e contradicao`() {
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("Lord of Mysteries Especiais ta na minha biblioteca?")
                .action,
        )
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("qual a nota dos que eu ja baixei?").action,
        )
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("esse ta na minha biblioteca ou so tem no anilist?")
                .action,
        )
        val contra = verdict("qual a nota de Frieren na minha biblioteca?")
        assertEquals(ClauseSourceAction.CLARIFY_SOURCE, contra.action)
        assertEquals("frieren", contra.title)
        assertEquals(ReiKind.RATING, contra.clarifyKind)
        // Negacao de biblioteca e ordem p/ comunidade.
        assertEquals(
            ClauseSourceAction.EXECUTE_COMMUNITY,
            verdict("sem olhar minha biblioteca, qual a nota de Frieren?")
                .action,
        )
    }

    @Test
    fun `veredito negacao de fonte e de kind veta`() {
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("nao quero anilist, qual a nota de Frieren?").action,
        )
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("nao quero nota, so me diz se Frieren presta").action,
        )
        val soReviews = verdict("nao quero nota, so reviews de Frieren")
        assertEquals(ClauseSourceAction.EXECUTE_COMMUNITY, soReviews.action)
        assertEquals(
            listOf(ReiKind.REVIEWS),
            soReviews.clauses.map { it.kind },
        )
        // Sem spoiler nao nega kind.
        assertEquals(
            ClauseSourceAction.EXECUTE_COMMUNITY,
            verdict("reviews sem spoiler de Frieren").action,
        )
    }

    @Test
    fun `veredito continuacao escrita e multi passam`() {
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("e as reviews?", hasFocus = true).action,
        )
        assertEquals(
            ClauseSourceAction.PASS,
            verdict(
                "resume esse topico e me fala se o pessoal ta " +
                    "gostando ou reclamando",
                hasFocus = true,
            ).action,
        )
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("comenta la no forum por mim que Frieren e o melhor")
                .action,
        )
        assertEquals(
            ClauseSourceAction.PASS,
            verdict("manda 3 romances de fora e me diz a nota de Frieren")
                .action,
        )
        assertEquals(
            ClauseSourceAction.PASS,
            verdict(
                "me diz um romance que ja tenho e outro que o " +
                    "pessoal elogia de fora",
            ).action,
        )
    }

    @Test
    fun `veredito multi comunidade mantem ordem pedida`() {
        val mesmo = verdict("nota e reviews de Frieren")
        assertEquals(ClauseSourceAction.EXECUTE_COMMUNITY, mesmo.action)
        assertEquals("frieren", mesmo.title)
        val dois = verdict(
            "qual a nota de Frieren e o que o pessoal fala " +
                "de Lord of Mysteries",
        )
        assertEquals(ClauseSourceAction.EXECUTE_COMMUNITY, dois.action)
        assertEquals(
            listOf("frieren", "lord of mysteries"),
            dois.clauses.map { it.titleRaw },
        )
        // Derivado pedido pelo nome continua derivado.
        val derivado = verdict(
            "o que o pessoal fala de Lord of Mysteries Especiais?",
        )
        assertEquals(ClauseSourceAction.EXECUTE_COMMUNITY, derivado.action)
        assertTrue(derivado.clauses[0].derivativeAsked)
    }
}
