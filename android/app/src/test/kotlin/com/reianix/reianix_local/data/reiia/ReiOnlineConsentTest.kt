package com.reianix.reianix_local.data.reiia

import java.io.File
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
                biblioteca.cards.isNotEmpty(),
            )
            assertTrue(
                opiniao.text,
                opiniao.text.contains("sem dado aqui"),
            )
            val recomendacao = pergunta(
                "me recomenda 4 animes de comédia romântica",
            )
            assertEquals(4, recomendacao.cards.size)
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

    // Texto exato aprovado pelo Rei (print build
    // 11031) + botao Cancelar, travados na fonte.
    @Test
    fun dialogoTextoCurtoECancelar() {
        fun fonte(rel: String): String {
            var dir: File? =
                File(System.getProperty("user.dir"))
            while (dir != null) {
                for (candidate in listOf(
                    File(dir, rel),
                    File(dir, "android/$rel"),
                )) {
                    if (candidate.isFile) {
                        return candidate.readText()
                    }
                }
                dir = dir.parentFile
            }
            throw AssertionError("fonte nao encontrada: $rel")
        }
        val exact = "Pra responder, o Rei envia sua " +
            "pergunta e um contexto mínimo a " +
            "provedores de IA externos, que podem " +
            "registrar esse texto. A sua biblioteca, " +
            "histórico e arquivos não saem do aparelho."
        for (rel in listOf(
            "app/src/main/res/values/strings.xml",
            "app/src/main/res/values-pt-rBR/strings.xml",
        )) {
            val strings = fonte(rel)
            assertTrue(
                rel,
                strings.contains(
                    "<string name=\"rei_online_consent_body\">" +
                        exact + "</string>",
                ),
            )
            assertFalse(
                rel,
                strings.contains("rei_online_off_body"),
            )
            // Descricao do interruptor exata
            // aprovada pelo Rei, titulo igual.
            assertTrue(
                rel,
                strings.contains(
                    "<string name=\"pref_rei_online\">" +
                        "Rei online</string>",
                ),
            )
            assertTrue(
                rel,
                strings.contains(
                    "<string name=\"pref_rei_online_desc\">" +
                        "Autorizar o envio de " +
                        "perguntas a provedores " +
                        "externos.</string>",
                ),
            )
        }
        val dialogo = fonte(
            "app/src/main/kotlin/com/reianix/" +
                "reianix_local/ui/privacy/" +
                "ReiOnlineConsentDialog.kt",
        )
        assertTrue(dialogo.contains("R.string.locale_cancel"))
        assertTrue(dialogo.contains("R.string.more_authorize"))
        assertFalse(
            dialogo.contains("more_deny_authorize"),
        )
    }
}
