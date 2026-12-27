package com.reianix.reianix_local.data.reiia

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Wikipedia/Wikidata (desenho Kai aprovado pelo
 * Reinan, 2026-12-27): fonte pronta e gratuita de
 * fato enciclopedico, chamada direto do celular,
 * sem conta e sem chave. AniList/Kitsu continuam
 * sendo a fonte de fato de anime (nota, episodios,
 * lancamento); Wikipedia/Wikidata entram quando o
 * usuario pede a fonte ou quando AniList/Kitsu nao
 * confirmam, sempre nomeando a fonte e sem
 * inventar. So o termo pesquisado sai do aparelho.
 */
object ReiWikipediaClient {

    private const val TIMEOUT_MS = 15_000L
    private const val MAX_CHARS = 700

    suspend fun summary(term: String): String? {
        val clean = term.trim().take(120)
        if (clean.isEmpty()) return null
        return withTimeoutOrNull(TIMEOUT_MS) {
            withContext(Dispatchers.IO) {
                val wiki = try {
                    get(
                        "https://pt.wikipedia.org/api/" +
                            "rest_v1/page/summary/" +
                            URLEncoder.encode(
                                clean, "UTF-8",
                            ).replace("+", "%20"),
                    )?.let { parseWikipedia(it) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    null
                }
                wiki ?: try {
                    get(
                        "https://www.wikidata.org/w/" +
                            "api.php?action=" +
                            "wbsearchentities&search=" +
                            URLEncoder.encode(clean, "UTF-8") +
                            "&language=pt&format=json&limit=1",
                    )?.let { parseWikidata(it) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    private fun get(url: String): String? {
        val connection = URL(url)
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.setRequestProperty(
                "User-Agent",
                "ReiAnix/Rei (assistente do ReiAnix)",
            )
            connection.setRequestProperty(
                "Accept", "application/json",
            )
            if (connection.responseCode != 200) {
                return null
            }
            return connection.inputStream
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
                .take(64_000)
        } finally {
            connection.disconnect()
        }
    }

    /** Resumo Wikipedia; desambiguacao nao vira fato. */
    fun parseWikipedia(body: String): String? {
        val root = runCatching { JSONObject(body) }
            .getOrNull() ?: return null
        if (root.optString("type") == "disambiguation") {
            return null
        }
        val extract = root.optString("extract").trim()
        if (extract.isBlank()) return null
        return "Segundo a Wikipedia: " +
            extract.take(MAX_CHARS).trim()
    }

    /** Wikidata: rotulo + descricao curta em pt. */
    fun parseWikidata(body: String): String? {
        val root = runCatching { JSONObject(body) }
            .getOrNull() ?: return null
        val first = root.optJSONArray("search")
            ?.optJSONObject(0) ?: return null
        val label = first.optString("label").trim()
        val description =
            first.optString("description").trim()
        if (label.isBlank() || description.isBlank()) {
            return null
        }
        return "Segundo o Wikidata: $label — " +
            description.take(MAX_CHARS).trim() + "."
    }
}
