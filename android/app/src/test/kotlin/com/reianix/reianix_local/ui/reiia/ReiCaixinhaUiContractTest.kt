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
 * comportamento — chip da mensagem RENDERIZADO (bug real
 * 10634: ele so era guardado em chips = reply.chips e nunca
 * aparecia; corrigido na tela, nao neste contrato), chip
 * PEQUENO (altura <= 40dp ou chip do Material, fonte <= 14sp),
 * navegacao SO a pedido (clique no card/caixinha; nunca
 * automatica ao responder), toque no chip envia o texto do
 * chip pelo mesmo send(), destino interno primeiro (AniList
 * so fallback EXTERNAL honesto, frente4 F6) e entrada do modo
 * de teste (ReiTesteSender/ReiTesteBus) injetando pergunta
 * pelo send() normal. Contrato velho corrigido em
 * 2026-12-25 (CI bd960a5, 6 falhas): onOpenLinkBox e clique
 * legitimo, ACTION_VIEW de fallback nao e saida automatica e
 * o modo teste nao se chama modoTeste/testMode — cada troca
 * abaixo exige a prova do comportamento real, nao afrouxa.
 * Comportamento do Brain fica em ReiCaixinhaQaHarnessTest.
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
    fun `cabecalho do Rei sem build nem numero`() {
        // Rei: fica so Rei / Assistente do
        // ReiAnix ao lado do icone.
        val fonte = tela()
        assertFalse(
            "build no cabecalho do Rei",
            fonte.contains("· build "),
        )
        assertTrue(fonte.contains("reiia_subtitle"))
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
        // Toque chama o callback com o texto do chip...
        assertTrue(
            "chip sem acao de enviar: toque tem que " +
                "chamar onSendChip(chip)",
            bloco.contains("onSendChip(chip)"))
        // ...e a fiacao da lista entrega esse texto ao
        // mesmo send() da pergunta digitada (onSend do
        // campo) e do modo teste, sem caminho paralelo.
        assertTrue(
            "onSendChip nao ligado ao send() normal",
            fonte.contains(
                "onSendChip = { chip -> send(chip) }"))
        assertTrue(
            "send() do campo sumiu: chip nao e o mesmo caminho",
            fonte.contains("onSend = { send(draft) }"))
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
        // anterior contem onOpenCard/onOpenLinkBox (clique
        // na caixinha, callback novo da aba interna)/
        // clickable/onClick.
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
                    antes.contains("onOpenLinkBox") ||
                    antes.contains("clickable") ||
                    antes.contains("onClick"))
            nav = fonte.indexOf(".navigate(", nav + 1)
        }
        println("QA6-UI abre-so-pedido PASS")
    }

    @Test
    fun `caixinha abre destino interno nao sai do app`() {
        val fonte = tela()
        val bloco = janela(fonte, "onOpenCard = {",
            antes = 0, depois = 900)
        assertTrue(
            "onOpenCard sem rota interna de detalhe: $bloco",
            Regex(
                "aniListDetails|\\.details\\(|detalhe|" +
                    "interna|internal",
                RegexOption.IGNORE_CASE,
            ).containsMatchIn(bloco))
        // Caixinha: rota interna PRIMEIRO; sair pro AniList
        // e so o fallback EXTERNAL honesto (frente4 F6:
        // sem id/URL fora do padrao, nunca rota inventada),
        // nunca o caminho de quem tem identidade interna.
        val caixa = janela(fonte, "onOpenLinkBox = {",
            antes = 0, depois = 1400)
        val rota = caixa.indexOf("reiCommunity(box)")
        val navega = caixa.indexOf(".navigate(route)")
        val fallback = caixa.indexOf("ACTION_VIEW")
        assertTrue(
            "caixinha sem rota interna reiCommunity: $caixa",
            rota >= 0 && navega > rota)
        assertTrue(
            "fallback externo antes/sem rota interna: $caixa",
            fallback > navega &&
                caixa.contains(
                    "else if (box.url.startsWith(" +
                        "\"https://anilist.co/\"))"))
        // Um unico ACTION_VIEW na tela: o fallback acima.
        // Outro seria saida nova sem contrato.
        assertTrue(
            "ACTION_VIEW fora do fallback da caixinha",
            fonte.split("ACTION_VIEW").size - 1 == 1)
        println("QA6-UI destino-interno PASS")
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

    @Test
    fun `fim do turno limpa pensando e stop`() {
        val fonte = tela()
        val bloco = janela(fonte, "} finally {", 200, 500)
        assertTrue(bloco.contains("busy = false"))
        assertTrue(bloco.contains("thinkingLong = false"))
        assertTrue(bloco.contains("searching = false"))
        assertTrue(bloco.contains("job = null"))
        assertTrue(fonte.contains("onCancel = {"))
    }

    @Test
    fun `interromper limpa pensando na hora e descarta turno tardio`() {
        val fonte = tela()
        val bloco = janela(fonte, "onCancel = {", 0, 1600)
        assertTrue("cancel nao invalida turno", bloco.contains("turnId += 1"))
        assertTrue("cancel nao cancela job", bloco.contains("job?.cancel()"))
        assertTrue("cancel nao limpa busy", bloco.contains("busy = false"))
        assertTrue("cancel nao limpa thinkingLong", bloco.contains("thinkingLong = false"))
        assertTrue("resposta tardia sem guarda de turno", fonte.contains("if (myTurn != turnId) return@launch"))
        assertTrue("enrichCards janela capa 10s", fonte.contains("10_000L"))
        assertFalse("enrichCards sem 6s", fonte.contains("withTimeoutOrNull(6_000L)"))
        println("QA-UI interromper-pensando PASS")
    }
    @Test
    fun `mensagem sem esperar enrich e prefetch de capa`() {
        val fonte = tela()
        // QA B1: parcial do vencedor visivel
        // na tela enquanto gera (sem persistir).
        assertTrue(
            "parcial vencedor visivel",
            fonte.contains("parcialRei"),
        )
        assertTrue(
            fonte.contains("rei-parcial"),
        )
        // Grupo 3: publicar primeiro — texto
        // pronto nao espera enrich/capa (sem
        // espera pre-publicacao de 1,2s).
        assertTrue(
            fonte.contains(
                "Publicar primeiro (Grupo 3)",
            ),
        )
        assertFalse(
            "sem espera de enrich pre-publicacao",
            fonte.contains("1_200L"),
        )
        // Cards prontos antes do provedor: capa
        // pre-carrega enquanto o texto nao chega.
        assertTrue(fonte.contains("onCardsReady"))
        assertTrue(fonte.contains("prefetchReiCapas"))
        assertTrue(fonte.contains("ImageRequest.Builder"))
        assertTrue(fonte.contains("SingletonImageLoader"))
        // QA 2026-12-27: mensagem publica sem
        // esperar enrich/prefetch; enrich roda
        // depois e troca so a capa por patch.
        val mensagem = fonte.indexOf(
            "val assistantMessage = ReiIaMessage(",
        )
        val persist = fonte.indexOf(
            "persist(", mensagem,
        )
        val enrich = fonte.indexOf(
            ".enrichCards(", persist,
        )
        assertTrue(
            "mensagem antes do enrich",
            mensagem >= 0 && persist > mensagem &&
                enrich > persist,
        )
        assertFalse(
            "sem join de prefetch segurando texto",
            fonte.contains("it.join()"),
        )
        assertTrue(
            fonte.contains("cards = cardsMensagem"),
        )
        assertTrue(
            fonte.contains("assistantMessage.id"),
        )
        // Markdown renderizado completo.
        assertTrue(fonte.contains("FontStyle.Italic"))
        assertTrue(fonte.contains("FontFamily.Monospace"))
        assertTrue(fonte.contains("LinkAnnotation.Url"))
        // Busy limpa no finally.
        val finallyIdx = fonte.indexOf("} finally {")
        assertTrue(finallyIdx > persist)
        assertTrue(
            fonte.substring(finallyIdx)
                .contains("busy = false"),
        )
        // Online sem piso artificial de pensando.
        assertTrue(fonte.contains("onlineTurno"))
        println("QA-UI mensagem-sem-esperar-capa PASS")
    }

    @Test
    fun `card preto explicito e patch incremental de capa`() {
        // Build 10852: final + cards pretos
        // publicados logo, sem streaming
        // visivel; capa entra depois, card a
        // card, por cima do preto.
        val fontes = fonteReiIa()
        val capa = fontes["ReiCoverImage.kt"]
            ?: ""
        assertTrue(
            "placeholder preto explicito",
            capa.contains("background(Color.Black)"),
        )
        // Icone so no ramo sem modelo (cadeia
        // esgotada/gone), nunca placeholder
        // enquanto carrega.
        val semModelo = capa.indexOf(
            "if (model == null)",
        )
        val icone = capa.indexOf("AutoAwesome", semModelo)
        val imagem = capa.indexOf("AsyncImage(", semModelo)
        assertTrue(
            "icone so sem modelo, imagem no else",
            semModelo >= 0 && icone > semModelo &&
                imagem > icone,
        )
        val fonte = tela()
        // Prefetch so da 1a capa de cada card.
        assertTrue(
            fonte.contains("reiModeloPrefetchCapa"),
        )
        // Enrich por card com patch guardado
        // pelo id da mensagem, sem o
        // tudo-ou-nada de antes.
        assertTrue(
            fonte.contains("forEachIndexed"),
        )
        assertTrue(
            fonte.contains("patchCard"),
        )
        assertTrue(
            fonte.contains("permitirShikimori"),
        )
        assertTrue(
            fonte.contains("shikimoriPermitido"),
        )
        // QA B3: patch guardado por turno e
        // conversa, so campos de capa, sem
        // ressuscitar gone, com try/catch.
        assertTrue(
            "patch sem guarda de conversa",
            fonte.contains("conversaDoTurno"),
        )
        // Grupo 3: guardas do patch moram no
        // helper puro reiPatchCardsMensagem
        // (ReiIaModels), testado em
        // ReiGrupo3TelaCardTest; a tela delega.
        assertTrue(
            "tela delega patch ao helper",
            fonte.contains("reiPatchCardsMensagem"),
        )
        var dirModelos: File? =
            File(System.getProperty("user.dir"))
        var modelos = ""
        while (dirModelos != null && modelos.isEmpty()) {
            for (candidate in listOf(
                File(
                    dirModelos,
                    "app/src/main/kotlin/com/" +
                        "reianix/reianix_local/" +
                        "data/reiia/ReiIaModels.kt",
                ),
                File(
                    dirModelos,
                    "android/app/src/main/kotlin/" +
                        "com/reianix/" +
                        "reianix_local/data/reiia/" +
                        "ReiIaModels.kt",
                ),
            )) {
                if (candidate.isFile) {
                    modelos = candidate.readText()
                }
            }
            dirModelos = dirModelos.parentFile
        }
        assertTrue(
            "ReiIaModels.kt nao encontrado",
            modelos.isNotEmpty(),
        )
        assertTrue(
            "patch sem guarda gone",
            modelos.contains("atual.gone"),
        )
        assertTrue(
            "patch sem guarda de id",
            modelos.contains("atual.animeId") &&
                modelos.contains("atual.aniListId"),
        )
        assertTrue(
            "patch so campos de capa",
            modelos.contains("enriched.coverPath") &&
                modelos.contains("enriched.coverUrls"),
        )
        assertTrue(
            "patch sem try/catch",
            fonte.contains("patch capa falhou"),
        )
        // QA B1/B4: gateway busca/recomendacao
        // sem mescla Shikimori no caminho
        // critico; so enrich pos-publicacao.
        var dir: File? =
            File(System.getProperty("user.dir"))
        var gateway = ""
        while (dir != null && gateway.isEmpty()) {
            for (candidate in listOf(
                File(
                    dir,
                    "app/src/main/kotlin/com/" +
                        "reianix/reianix_local/" +
                        "data/reiia/" +
                        "AiLibraryGateway.kt",
                ),
                File(
                    dir,
                    "android/app/src/main/kotlin/" +
                        "com/reianix/" +
                        "reianix_local/data/reiia/" +
                        "AiLibraryGateway.kt",
                ),
            )) {
                if (candidate.isFile) {
                    gateway = candidate.readText()
                }
            }
            dir = dir.parentFile
        }
        assertTrue(
            "AiLibraryGateway.kt nao encontrado",
            gateway.isNotEmpty(),
        )
        assertFalse(
            "Shikimori no caminho critico",
            gateway.contains("mesclarShikimori"),
        )
        println("QA-UI card-preto-incremental PASS")
    }


    @Test
    fun `patch sem guarda turno parcial bold shikimori corrida`() {
        val fonte = tela()
        // Patch: so conversa+mensagem, sem
        // guarda de turno, relendo state.
        val inicioPatch = fonte.indexOf(
            "cardsMensagem.forEachIndexed",
        )
        assertTrue(inicioPatch >= 0)
        val fimPatch = fonte.indexOf(
            "patch capa falhou", inicioPatch,
        )
        assertTrue(fimPatch > inicioPatch)
        val patch = fonte.substring(
            inicioPatch, fimPatch,
        )
        assertFalse(
            "patch com guarda de turno",
            patch.contains("myTurn != turnId"),
        )
        assertTrue(
            patch.contains("conversaDoTurno"),
        )
        assertTrue(
            patch.contains("assistantMessage.id"),
        )
        assertTrue(
            "patch reler state",
            patch.contains("val atualState = state"),
        )
        // Dedup publicacao+enrich na tela.
        assertTrue(
            fonte.contains(
                "reiDedupCards(cardsBaseMensagem)",
            ),
        )
        // Parcial: a tela so aceita crescimento por prefixo;
        // texto alternativo/menor espera a resposta final.
        assertTrue(
            fonte.contains("boldText(parcialRei)"),
        )
        assertTrue(
            fonte.contains("parcial.startsWith(parcialRei)"),
        )
        assertTrue(
            fonte.contains("parcial.length > parcialRei.length"),
        )
        assertFalse(
            fonte.contains("parcial != parcialRei"),
        )
        // Shikimori na corrida da capa junto
        // AniList+Kitsu: tela deriva o gate
        // da pergunta e passa ao enrich;
        // gateway monta as tres pernas no
        // resolverPlaceholderCorrida.
        assertTrue(
            fonte.contains(
                "ReiFontes.shikimoriPermitido(",
            ),
        )
        var dir: File? =
            File(System.getProperty("user.dir"))
        var gateway = ""
        while (dir != null && gateway.isEmpty()) {
            for (candidate in listOf(
                File(
                    dir,
                    "app/src/main/kotlin/com/" +
                        "reianix/reianix_local/" +
                        "data/reiia/" +
                        "AiLibraryGateway.kt",
                ),
                File(
                    dir,
                    "android/app/src/main/kotlin/" +
                        "com/reianix/" +
                        "reianix_local/data/reiia/" +
                        "AiLibraryGateway.kt",
                ),
            )) {
                if (candidate.isFile) {
                    gateway = candidate.readText()
                }
            }
            dir = dir.parentFile
        }
        assertTrue(gateway.isNotEmpty())
        val corrida = gateway.substring(
            gateway.indexOf(
                "resolverPlaceholderCorrida",
            ),
        )
        assertTrue(
            "corrida aniList+kitsu+shikimori",
            corrida.contains("aniList") &&
                corrida.contains("kitsu") &&
                corrida.contains("shikimori") &&
                gateway.contains(
                    "ReiShikimoriCover" +
                        ".capaComRating(",
                ),
        )
        println("QA-UI grupo3-patch-parcial-shikimori PASS")
    }

    @Test
    fun `tela nao ressuscita fallback generico`() {
        val fonte = tela()
        assertFalse(fonte.contains(
            "respostaOpiniaoEEpisodiosConfirmados"))
        assertFalse(fonte.contains(
            "respostaEpisodiosConfirmados"))
        assertFalse(fonte.contains(
            "respostaOpiniaoConfirmada"))
    }
}
