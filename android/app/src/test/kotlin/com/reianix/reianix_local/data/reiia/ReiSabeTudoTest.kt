package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rei sabe-tudo (2026-12-29): catalogos
 * reais, poderes aprovados, tem mais sem
 * repetir, dados do usuario e negados. */
class ReiSabeTudoTest {

    @Test
    fun catalogosReais() {
        assertEquals(15, ReiSabeTudo.WALLPAPERS.size)
        assertEquals(10, ReiSabeTudo.AVATARES.size)
        assertEquals(6, ReiSabeTudo.MOLDURAS.size)
        assertEquals(30, ReiSabeTudo.IDIOMAS.size)
        assertEquals(
            "Fofinho", ReiSabeTudo.nomeAvatar("pow"),
        )
        assertEquals(
            "Castelo violeta",
            ReiSabeTudo.nomeWallpaper(
                "castelo_violeta",
            ),
        )
    }

    @Test
    fun escolhaSemEspecificar() {
        val pedido = ReiSabeTudo
            .pedidoPersonalizacao(
                "quero mudar meu perfil",
            )
        assertEquals(
            ReiSabeTudo.TIPO_ESCOLHA, pedido?.tipo,
        )
        assertEquals(
            3, ReiSabeTudo.cardsEscolha().size,
        )
    }

    @Test
    fun avatarFofinhoEhItemReal() {
        val pedido = ReiSabeTudo
            .pedidoPersonalizacao("avatar fofinho")
        assertEquals(
            ReiSabeTudo.TIPO_AVATAR, pedido?.tipo,
        )
        assertEquals("pow", pedido?.item?.id)
        // Opiniao de anime nao e pedido.
        assertNull(
            ReiSabeTudo.pedidoPersonalizacao(
                "Avatar é bom?",
            ),
        )
    }

    @Test
    fun temMaisSemRepetir() {
        val primeiros = ReiSabeTudo.proximosCards(
            ReiSabeTudo.TIPO_WALLPAPER, emptySet(),
        )
        val segundos = ReiSabeTudo.proximosCards(
            ReiSabeTudo.TIPO_WALLPAPER,
            primeiros.map { it.chave }.toSet(),
        )
        assertTrue(primeiros.isNotEmpty())
        assertTrue(segundos.isNotEmpty())
        assertTrue(
            primeiros.map { it.id }
                .intersect(segundos.map { it.id })
                .isEmpty(),
        )
        assertTrue(ReiSabeTudo.pedeMais("tem mais?"))
        assertTrue(
            ReiSabeTudo.pedeMais(
                "quero ver outro",
            ),
        )
    }

    @Test
    fun poderesAprovados() {
        assertEquals(
            "en",
            ReiSabeTudo.pedidoIdioma(
                "muda o idioma do app pra inglês",
            ),
        )
        assertEquals(
            "Rei",
            ReiSabeTudo.pedidoNomePerfil(
                "muda meu nome pra Rei",
            ),
        )
        assertEquals(
            5,
            ReiSabeTudo.pedidoMarcarAssistido(
                "marca o episódio 5 como assistido",
            )?.episodio,
        )
        assertNull(
            ReiSabeTudo.pedidoMarcarAssistido(
                "Eu já assisti Made in Abyss ou só coloquei na lista?",
            ),
        )
        assertNull(
            ReiSabeTudo.pedidoNomePerfil(
                "na verdade me chama de Rei, não de mano",
            ),
        )
        assertEquals(
            true,
            ReiSabeTudo.pedidoMinhaLista(
                "adiciona isso na minha lista",
            ),
        )
        assertEquals(
            false,
            ReiSabeTudo.pedidoMinhaLista(
                "tira isso da minha lista",
            ),
        )
    }

    @Test
    fun poderesNegadosFora() {
        assertNotNull(
            ReiSabeTudo.poderNaoAprovado(
                "muda pro tema escuro",
            ),
        )
        assertNotNull(
            ReiSabeTudo.poderNaoAprovado(
                "liga a notificação de novos " +
                    "episódios",
            ),
        )
        assertNotNull(
            ReiSabeTudo.poderNaoAprovado(
                "ativa o autoplay do próximo " +
                    "episódio",
            ),
        )
        assertNotNull(
            ReiSabeTudo.poderNaoAprovado(
                "ajusta a velocidade do player",
            ),
        )
        assertNotNull(
            ReiSabeTudo.poderNaoAprovado(
                "muda o tamanho da legenda",
            ),
        )
        assertNotNull(
            ReiSabeTudo.poderNaoAprovado(
                "liga o timer de sono",
            ),
        )
        // Aprovado nao cai no negado.
        assertNull(
            ReiSabeTudo.poderNaoAprovado(
                "muda meu wallpaper",
            ),
        )
    }

    @Test
    fun dadoUsuarioCategoriaEresposta() {
        assertEquals(
            "perfil",
            ReiSabeTudo.categoriaDadoUsuario(
                "qual meu nome no perfil?",
            ),
        )
        assertEquals(
            "cenas",
            ReiSabeTudo.categoriaDadoUsuario(
                "quais minhas cenas favoritas?",
            ),
        )
        // Opiniao nao e sequestrada.
        assertNull(
            ReiSabeTudo.categoriaDadoUsuario(
                "Horimiya é bom?",
            ),
        )
        val vazio = ReiSabeTudo.responderDado(
            "favoritos", ReiSabeTudo.DadosUsuario(),
        )
        assertTrue("vazia" in vazio)
        val stats = ReiSabeTudo.responderDado(
            "estatisticas",
            ReiSabeTudo.DadosUsuario(
                animes = 20,
                episodiosDisponiveis = 106,
                tempoAssistidoSegundos = 0,
            ),
        )
        assertTrue("20 animes" in stats)
        assertTrue("0 minutos" in stats)
        assertFalse("não sei" in stats.lowercase())
    }

    @Test
    fun rotaPrivadaCobreDadoEPoder() {
        assertTrue(
            ReiFontes.rotaPrivada(
                "qual meu avatar atual?",
            ),
        )
        assertTrue(
            ReiFontes.rotaPrivada(
                "quais minhas conquistas?",
            ),
        )
        assertTrue(
            ReiFontes.rotaPrivada(
                "muda meu wallpaper",
            ),
        )
        assertFalse(
            ReiFontes.rotaPrivada(
                "Horimiya é bom?",
            ),
        )
    }

    @Test
    fun fichaCobreTelasEAjustes() {
        assertTrue(
            ReiKiloClient.perguntaSobreReiAnix(
                "onde fica o Rei online?",
            ),
        )
        assertTrue(
            ReiKiloClient.perguntaSobreReiAnix(
                "como uso as coleções do app?",
            ),
        )
        assertFalse(
            ReiKiloClient.perguntaSobreReiAnix(
                "Horimiya é bom?",
            ),
        )
        assertTrue(
            ReiKiloClient.FICHA_REI_REIANIX
                .contains("30 idiomas"),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Não sei se o ReiAnix tem " +
                    "coleções, isso não " +
                    "menciona. Entre em " +
                    "contato com o suporte " +
                    "do ReiAnix.",
                "o app tem coleções?",
            ),
        )
    }

    @Test
    fun tituloDitoNoPedido() {
        assertEquals(
            "horimiya",
            ReiSabeTudo.tituloDoPedido(
                "adiciona Horimiya na minha lista",
            ),
        )
        assertNull(
            ReiSabeTudo.tituloDoPedido(
                "adiciona isso na minha lista",
            ),
        )
    }
}
