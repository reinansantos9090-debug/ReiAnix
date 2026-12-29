package com.reianix.reianix_local.data.reiia

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class ReiOnlineConsentTest {

    @Test
    fun consentimentoEInterruptorBarramEnvio() {
        val context = RuntimeEnvironment.getApplication()
        assertFalse(ReiOnlineConsent.decidido(context))
        assertFalse(ReiOnlineConsent.podeEnviar(context))
        assertTrue(ReiOnlineConsent.recusar(context))
        assertTrue(ReiOnlineConsent.decidido(context))
        assertFalse(ReiOnlineConsent.podeEnviar(context))
        assertTrue(ReiOnlineConsent.aceitar(context))
        assertTrue(ReiOnlineConsent.podeEnviar(context))
        assertTrue(ReiOnlineConsent.definirLigado(context, false))
        assertFalse(ReiOnlineConsent.podeEnviar(context))
        assertTrue(ReiOnlineConsent.definirLigado(context, true))
        assertTrue(ReiOnlineConsent.podeEnviar(context))
    }

    @Test
    fun desligadoMensagemHonestaSemChamarProvedor() = runBlocking {
        var chamadas = 0
        val brain = ReiIaBrain(
            ReiIaBrainHarnessTest.FakeGateway(),
            ReiIaKnowledge(RuntimeEnvironment.getApplication()),
            kiloAsk = { chamadas++; "não deveria chamar" },
            kiloOnline = { false },
            reiOnlineDesligado = { true },
        )
        val reply = brain.reply(
            "me recomenda 4 animes de comédia romântica",
            ReiIaPersonality.AMIGAVEL,
            ReiIaSession(),
            emptyList(),
            true,
        )
        assertEquals(0, chamadas)
        assertTrue(reply.text, reply.text.contains("Rei online está desligado"))
        assertTrue(reply.text, reply.text.contains("não mandei sua pergunta"))
        assertFalse(reply.text, reply.text.contains("Não consigo acessar a internet"))
    }
}
