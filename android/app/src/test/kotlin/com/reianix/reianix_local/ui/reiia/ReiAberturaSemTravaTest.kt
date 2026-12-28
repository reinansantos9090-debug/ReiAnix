package com.reianix.reianix_local.ui.reiia

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Video 2026-12-27 (build 10771): tocar no flutuante
 * escondia os icones e travava segundos antes da tela
 * do Rei. Causa: hibrido/neural carregando sincronos
 * na main dentro do remember da abertura e classify
 * do envio tambem na main. Contrato: abertura e envio
 * sem trabalho pesado na main, pre-aquecimento pelo
 * flutuante, visual/comportamento iguais.
 */
class ReiAberturaSemTravaTest {

    private fun fonte(nome: String): String {
        var dir: File? = File(System.getProperty("user.dir"))
        val rel = "app/src/main/kotlin/com/reianix/" +
            "reianix_local/ui/reiia/$nome"
        while (dir != null) {
            for (candidate in listOf(
                File(dir, rel), File(dir, "android/$rel"),
            )) {
                if (candidate.isFile) {
                    return candidate.readText()
                }
            }
            dir = dir.parentFile
        }
        fail("fonte nao encontrada: $nome")
        return ""
    }

    @Test
    fun aberturaNaoCarregaPesadoNaMain() {
        val tela = fonte("ReiIaScreen.kt")
        assertFalse(tela.contains("ReiParaphraseHybrid.init("))
        assertFalse(tela.contains("ReiNeural.init("))
        assertTrue(tela.contains("ReiParaphraseHybrid.initAsync("))
        assertTrue(tela.contains("ReiNeural.initAsync("))
        // Cerebro construido fora da main; envio aguarda.
        assertTrue(tela.contains("scope.async(Dispatchers.Default)"))
        assertTrue(tela.contains("brainDeferred.await().reply("))
        // Envio inteiro fora da main (classify/regex).
        assertTrue(tela.contains("withContext(Dispatchers.Default)"))
    }

    @Test
    fun flutuantePreAqueceEmBackground() {
        val flutuante = fonte("ReiFloatingButton.kt")
        assertTrue(flutuante.contains("initAsync("))
    }

    @Test
    fun capaSemStatDeDiscoNaMain() {
        val capa = fonte("ReiCoverImage.kt")
        assertFalse(capa.contains("isFile"))
        assertFalse(capa.contains(".length()"))
    }
}
