package com.reianix.reianix_local.ui.reiia

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Frente 6 — QA contrato de tela das caixinhas (2026-12-25,
 * PR #673). Destino no repo: android/app/src/test/kotlin/com/
 * reianix/reianix_local/ui/reiia/ReiCaixinhaUiContractTest.kt
 *
 * Sem ui-test no unit test (so androidTest), o contrato de
 * tela e verificado na fonte de ReiIaScreen.kt, tolerante a
 * implementacao: nao exige nome de composable novo, exige o
 * comportamento — chip da mensagem RENDERIZADO (hoje ele so e
 * guardado em chips = reply.chips e nunca aparece), chip
 * PEQUENO (altura <= 40dp ou chip do Material, fonte <= 14sp),
 * navegacao SO a pedido (clique no card; nunca automatica ao
 * responder), toque no chip envia o texto do chip, destino
 * interno (nada de sair pro AniList/navegador) e entrada do
 * modo de teste injetando pergunta pelo send() normal,
 * protegida por flag. Comportamento do Brain fica em
 * ReiCaixinhaQaHarnessTest.
 */
class ReiCaixinhaUiContractTest {

    private fun fonteReiIa(): Map<String, String> {
        // user.dir no gradle test = android/app (ou raiz do
        // repo no CI): sobe ate achar a pasta ui/reiia.
        var dir: File? = File(System.getProperty("user.dir"))
        val rel = "app/src/main/kotlin/com/reianix/" +
            "reianix_local/ui/reiia"
        val relAndroid = "android/$rel"
        while (dir != null) {
            for (candidate in listOf(
                File(dir, rel), File(dir, relAndroid),
            )) {
                if (candidate.isDirectory) {
                    return candidate.walkTopDown()
                        .filter { it.extension == "kt" }
                        .associate { it.name to it.readText() }
                }
            }
            dir = dir.parentFile
        }
        fail("pasta ui/reiia nao encontrada de " +
            System.getProperty("user.dir"))
        return emptyMap()
    }

    private fun tela(): String {
        val fontes = fonteReiIa()
        return fontes["ReiIaScreen.kt"]
            ?: fail("ReiIaScreen.kt nao encontrado: " +
                fontes.keys).let { "" }
    }

    /** Janela de codigo ao redor da 1a ocorrencia. */
    private fun janela(
        fonte: String, ancora: String,
        antes: Int = 400, depois: Int = 2400,
    ): String {
        val i = fonte.indexOf(ancora)
        assertTrue("ancora nao encontrada: $ancora", i >= 0)
        return fonte.substring(
            maxOf(0, i - antes),
            minOf(fonte.length, i + depois))
    }

    @Test
    fun `chip da mensagem e renderizado nao so guardado`() {
        val fonte = tela()
        // Guardar (chips = reply.chips) nao basta: a tela tem
        // que LER os chips da mensagem pra desenhar a
        // caixinha embaixo da resposta, estilo Nyx.
        assertTrue(
            "chips nunca renderizados: falta ler " +
                "message.chips na tela",
            fonte.contains("message.chips"))
        println("QA6-UI chip-renderizado PASS")
    }

    @Test
    fun `chip renderizado e pequeno`() {
        val fonte = tela()
        val bloco = janela(fonte, "message.chips")
        val alturas = Regex(
            "(?:height|heightIn|size)\\s*\\([^)]*?" +
                "(\\d+)\\.dp")
            .findAll(bloco)
            .map { it.groupValues[1].toInt() }
            .toList()
        val chipMaterial = bloco.contains("SuggestionChip") ||
            bloco.contains("AssistChip") ||
            bloco.contains("FilterChip")
        assertTrue(
            "chip sem tamanho pequeno declarado " +
                "(alturas=$alturas): caixinha tem que ser " +
                "chip pequeno, altura <= 40dp",
            chipMaterial || alturas.any { it in 24..40 })
        val fontes = Regex("(\\d+)\\.sp")
            .findAll(bloco)
            .map { it.groupValues[1].toInt() }
            .toList()
        assertTrue(
            "fonte do chip grande demais: $fontes sp " +
                "(max 14sp)",
            fontes.all { it <= 14 })
        println("QA6-UI chip-pequeno PASS")
    }

    @Test
    fun `toque no chip envia o texto do chip`() {
        val fonte = tela()
        val bloco = janela(fonte, "message.chips")
        assertTrue(
            "chip sem acao de enviar: toque tem que " +
                "chamar send(<texto do chip>)",
            Regex("send\\s*\\(").containsMatchIn(bloco))
        println("QA6-UI chip-envia PASS")
    }

    @Test
    fun `navegacao so a pedido nunca automatica`() {
        val fonte = tela()
        // Nenhum LaunchedEffect pode navegar: responder nao
        // abre caixinha/detalhe sozinho.
        var idx = fonte.indexOf("LaunchedEffect")
        while (idx >= 0) {
            val bloco = fonte.substring(
                idx, minOf(fonte.length, idx + 1200))
            assertFalse(
                "LaunchedEffect navegando sozinho: " +
                    bloco.take(200),
                bloco.contains(".navigate("))
            idx = fonte.indexOf("LaunchedEffect", idx + 1)
        }
        // Toda navegacao nasce de clique/pedido: janela
        // anterior contem onOpenCard/clickable/onClick.
        var nav = fonte.indexOf(".navigate(")
        assertTrue("sem navegacao de card na tela", nav >= 0)
        while (nav >= 0) {
            val antes = fonte.substring(
                maxOf(0, nav - 900), nav)
            assertTrue(
                "navigate fora de clique/pedido: ..." +
                    fonte.substring(nav, minOf(
                        fonte.length, nav + 120)),
                antes.contains("onOpenCard") ||
                    antes.contains("clickable") ||
                    antes.contains("onClick"))
            nav = fonte.indexOf(".navigate(", nav + 1)
        }
        println("QA6-UI abre-so-pedido PASS")
    }

    @Test
    fun `caixinha abre destino interno nao sai do app`() {
        val fonte = tela()
        assertFalse("saiu pro navegador/AniList direto",
            fonte.contains("ACTION_VIEW") ||
                fonte.contains("anilist.co"))
        val bloco = janela(fonte, "onOpenCard = {",
            antes = 0, depois = 900)
        assertTrue(
            "onOpenCard sem rota interna de detalhe: $bloco",
            Regex(
                "aniListDetails|\\.details\\(|detalhe|" +
                    "interna|internal",
                RegexOption.IGNORE_CASE,
            ).containsMatchIn(bloco))
        println("QA6-UI destino-interno PASS")
    }

    @Test
    fun `modo teste entra pergunta pelo send normal`() {
        val fontes = fonteReiIa()
        val tudo = fontes.values.joinToString("\n")
        val flag = Regex(
            "modoTeste|testMode|autoTeste|" +
                "testeAutomatizado|modoDeTeste",
            RegexOption.IGNORE_CASE)
        assertTrue(
            "modo de teste nao existe na tela do Rei: " +
                "falta flag/entrada (modoTeste/testMode/...)",
            flag.containsMatchIn(tudo))
        // A pergunta da bateria entra pelo mesmo send() da
        // digitada (mesmo Brain/historico), nao por caminho
        // paralelo que nao e o Rei de verdade.
        val m = flag.find(tudo)!!
        val bloco = tudo.substring(
            maxOf(0, m.range.first - 400),
            minOf(tudo.length, m.range.first + 3000))
        assertTrue(
            "modo teste nao injeta pergunta via send(): " +
                bloco.take(300),
            Regex("send\\s*\\(").containsMatchIn(bloco))
        println("QA6-UI modo-teste-entra PASS")
    }

    @Test
    fun `tela do Rei sem string de interface em ingles`() {
        val fonte = tela()
        val ingles = Regex(
            "\"(Send|Stop|New conversation|Delete|" +
                "History|Memory|Thinking|Loading|" +
                "Search|Settings)\"")
        assertFalse(
            "string de UI em ingles na tela do Rei: " +
                ingles.find(fonte)?.value,
            ingles.containsMatchIn(fonte))
        println("QA6-UI pt-BR-tela PASS")
    }
}
