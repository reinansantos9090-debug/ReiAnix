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

    // Print build 11023 (Rei 2026-12-29): online
    // desligado, quem responde e o Rei local,
    // nunca o aviso repetido de desligado, sem
    // provedor e sem gateway externo.
    @Test
    fun desligadoReiLocalRespondeSemAvisoRepetido() =
        runBlocking {
            var chamadas = 0
            val fake = ReiIaBrainHarnessTest.FakeGateway()
            val brain = ReiIaBrain(
                ReiIaGatewaySomenteLocal(fake) { false },
                ReiIaKnowledge(
                    RuntimeEnvironment.getApplication(),
                ),
                kiloAsk = {
                    chamadas++; "não deveria chamar"
                },
                kiloOnline = { false },
                reiOnlineDesligado = { true },
            )
            suspend fun pergunta(q: String): ReiIaReply =
                brain.reply(
                    q, ReiIaPersonality.AMIGAVEL,
                    ReiIaSession(), emptyList(), true,
                )
            val identidade = pergunta(
                "quem é você quem criou voce?",
            )
            assertEquals(
                "Eu sou o Rei, o mascote e " +
                    "assistente virtual do ReiAnix, " +
                    "fui criado pela equipe do " +
                    "ReiAnix para ajudar você com " +
                    "tudo o que precisar por aqui.",
                identidade.text,
            )
            val opiniao = pergunta(
                "Witch Hat Atelier é ruim?",
            )
            val ligacao = pergunta(
                "você consegue ligar pra mim?",
            )
            assertTrue(
                ligacao.text,
                ligacao.text.contains(
                    "Não consigo fazer ligação",
                ),
            )
            val biblioteca = pergunta(
                "Recomenda um anime da minha biblioteca",
            )
            assertTrue(
                biblioteca.text,
                biblioteca.cards.isNotEmpty() ||
                    biblioteca.text.isNotBlank(),
            )
            val recomendacao = pergunta(
                "me recomenda 4 animes de comédia romântica",
            )
            for (reply in listOf(
                identidade, opiniao, ligacao,
                biblioteca, recomendacao,
            )) {
                assertTrue(reply.text, reply.text.isNotBlank())
                assertFalse(
                    reply.text,
                    reply.text.contains(
                        "Rei online está desligado",
                    ),
                )
                assertFalse(
                    reply.text,
                    reply.text.contains(
                        "não mandei sua pergunta",
                    ),
                )
                assertFalse(
                    reply.text,
                    reply.text.contains(
                        "Não consigo acessar a internet",
                    ),
                )
            }
            assertEquals(0, chamadas)
            assertTrue(
                fake.calls.toString(),
                fake.calls.none { call ->
                    listOf(
                        "buscarAniList", "buscarKitsu",
                        "recomendarAniList",
                        "recomendarKitsu", "parecidos",
                        "nota:", "reviews:", "forum",
                        "feed:", "comentarios",
                        "personagens", "sinopsePtBr",
                    ).any { call.startsWith(it) }
                },
            )
        }
}
