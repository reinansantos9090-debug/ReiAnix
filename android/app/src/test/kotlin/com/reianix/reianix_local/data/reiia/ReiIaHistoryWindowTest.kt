package com.reianix.reianix_local.data.reiia

import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Regressao A15: historico real grande (50 conversas x 200
 * mensagens, cards e caixinhas) nao pode estourar a abertura.
 * Load retem so ativa inteira + resumos; janela inicial 30;
 * tetos valem; save nao apaga conversa resumida.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReiIaHistoryWindowTest {

    private fun messageJson(
        id: String,
        fromUser: Boolean,
        heavy: Boolean,
    ): JSONObject {
        val cards = JSONArray()
        repeat(if (heavy) 8 else 1) { i ->
            cards.put(
                JSONObject()
                    .put("animeId", i + 1)
                    .put("title", "T".repeat(500))
                    .put("detail", "D".repeat(900))
                    .put("coverUrl", "https://example.invalid/c.jpg"),
            )
        }
        val boxes = JSONArray()
        repeat(if (heavy) 8 else 1) {
            boxes.put(
                JSONObject()
                    .put("t", "B".repeat(600))
                    .put("s", "S".repeat(300))
                    .put("u", "https://anilist.co/forum/thread/1"),
            )
        }
        return JSONObject()
            .put("id", id)
            .put("fromUser", fromUser)
            .put("text", "x".repeat(if (heavy) 2000 else 200))
            .put("cards", cards)
            .put("chips", JSONArray(listOf("c".repeat(300))))
            .put("linkBoxes", boxes)
            .put("at", 1L)
    }

    @Test
    fun historicoGrandeAbreLeveESavePreserva() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val dir = File(context.filesDir, "reiia")
        dir.mkdirs()
        val file = File(dir, "rei_ia_state_v1.json")
        val conversations = JSONArray()
        for (c in 0 until 50) {
            val messages = JSONArray()
            for (m in 0 until 200) {
                // IDs duplicados na ativa de proposito.
                val id = if (c == 49 && m % 50 == 0) {
                    "dup"
                } else {
                    "c$c-m$m"
                }
                messages.put(
                    messageJson(id, m % 2 == 0, c == 49),
                )
            }
            conversations.put(
                JSONObject()
                    .put("id", "conv-$c")
                    .put("updatedAt", c.toLong())
                    .put("context", JSONObject())
                    .put("messages", messages),
            )
        }
        // Raiz duplicada antiga tambem presente.
        val root = JSONObject()
            .put("messages", JSONArray().put(
                messageJson("raiz", true, false),
            ))
            .put("conversations", conversations)
            .put("activeConversationId", "conv-49")
            .put("memories", JSONArray(listOf("fato")))
            .put("settings", JSONObject())
        file.writeText(root.toString())

        val store = ReiIaStore(context)
        val loaded = store.load()

        assertEquals("conv-49", loaded.activeConversationId)
        assertEquals(200, loaded.messages.size)
        assertEquals(
            200,
            loaded.messages.map { it.id }.distinct().size,
        )
        assertEquals(50, loaded.conversations.size)
        val summaries = loaded.conversations
            .filter { it.id != "conv-49" }
        assertEquals(49, summaries.size)
        assertTrue(summaries.all { it.truncated })
        assertTrue(
            summaries.all { it.messages.size <= 2 },
        )
        assertTrue(
            summaries.all {
                it.effectiveMessageCount == 200
            },
        )
        // Retido na abertura: ativa + resumos, nao 10 mil.
        val retained = loaded.conversations
            .sumOf { it.messages.size }
        assertTrue("retained=$retained", retained <= 300)
        // Tetos na ativa pesada.
        val heavy = loaded.messages.last()
        assertTrue(heavy.text.length <= 4000)
        assertTrue(heavy.cards.size <= REI_MAX_CARDS)
        assertTrue(
            heavy.cards.all { it.title.length <= 160 },
        )
        assertTrue(heavy.linkBoxes.size <= 8)
        assertTrue(
            heavy.linkBoxes.all {
                it.title.length <= 160 &&
                    (it.subtitle?.length ?: 0) <= 80
            },
        )
        assertTrue(
            heavy.chips.all { it.length <= 120 },
        )

        // Janela inicial + expandir + alvo de scroll.
        val window = ReiIaHistoryWindow.window(
            loaded.messages, ReiIaHistoryWindow.INITIAL,
        )
        assertEquals(30, window.messages.size)
        assertEquals(170, window.hiddenCount)
        assertEquals(
            90,
            ReiIaHistoryWindow.expanded(
                30, window.totalDistinct,
            ),
        )
        assertEquals(
            30,
            ReiIaHistoryWindow.scrollTargetIndex(
                windowSize = 30,
                hasEarlierButton = true,
                busy = false,
            ),
        )
        assertEquals(
            29,
            ReiIaHistoryWindow.scrollTargetIndex(
                windowSize = 30,
                hasEarlierButton = false,
                busy = false,
            ),
        )

        // Save com resumos nao apaga historico do disco.
        store.save(loaded)
        val reopened = store.loadConversation("conv-0")
        assertEquals(200, reopened?.messages?.size)
        assertFalse(reopened!!.truncated)
        val reloaded = store.load()
        assertEquals(200, reloaded.messages.size)
        assertEquals(50, reloaded.conversations.size)
    }

    @Test
    fun janelaComDuplicadosETetosPuros() {
        val messages = (0 until 200).map { i ->
            ReiIaMessage(
                id = if (i % 40 == 0) "dup" else "m$i",
                fromUser = i % 2 == 0,
                text = "x".repeat(9000),
                cards = List(20) {
                    AiAnimeCard(animeId = it.toLong(), title = "t")
                },
                linkBoxes = List(20) {
                    ReiLinkBox(
                        "T".repeat(500),
                        "S".repeat(500),
                        "https://anilist.co/" +
                            "u".repeat(500),
                    )
                },
            )
        }
        val window = ReiIaHistoryWindow.window(messages, 30)
        assertEquals(30, window.messages.size)
        assertEquals(
            window.messages.size,
            window.messages.map { it.id }.distinct().size,
        )
        val capped = ReiIaHistoryWindow.capMessage(
            messages.first(),
        )
        assertEquals(4000, capped.text.length)
        assertEquals(REI_MAX_CARDS, capped.cards.size)
        assertEquals(8, capped.linkBoxes.size)
        assertTrue(
            capped.linkBoxes.all {
                it.title.length <= 160 &&
                    (it.subtitle?.length ?: 0) <= 80 &&
                    it.url.length <= 200
            },
        )
    }

    @Test
    fun corpusSoComMemoriaFolgada() {
        val mb = 1024L * 1024
        assertTrue(
            ReiIntentClassifier.shouldTrainCorpus(
                512 * mb, false, 256 * mb, 128 * mb,
            ),
        )
        assertFalse(
            ReiIntentClassifier.shouldTrainCorpus(
                512 * mb, false, 256 * mb, 64 * mb,
            ),
        )
        assertFalse(
            ReiIntentClassifier.shouldTrainCorpus(
                512 * mb, false, 192 * mb, 512 * mb,
            ),
        )
        assertFalse(
            ReiIntentClassifier.shouldTrainCorpus(
                384 * mb, false, 256 * mb, 512 * mb,
            ),
        )
    }
}
