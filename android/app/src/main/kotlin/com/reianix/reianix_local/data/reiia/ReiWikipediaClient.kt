package com.reianix.reianix_local.data.reiia

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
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

    private const val TIMEOUT_MS = 8_000L
    private const val MAX_CHARS = 700

    // Cache em memoria da sessao: mesmo termo nao
    // paga rede de novo (velocidade, 2026-12-27).
    private val cache =
        java.util.concurrent.ConcurrentHashMap<
            String, String,
            >()

    suspend fun summary(
        term: String,
        fonte: String = "wikipedia",
    ): String? {
        val clean = term.trim().take(120)
        if (clean.isEmpty()) return null
        if (fonte == "ambas") {
            // Ordem do Reinan: fontes em paralelo,
            // nunca uma esperando a outra.
            return coroutineScope {
                val wiki = async {
                    summary(clean, "wikipedia")
                }
                val data = async {
                    summary(clean, "wikidata")
                }
                listOfNotNull(wiki.await(), data.await())
                    .joinToString(" ")
                    .takeIf { it.isNotBlank() }
            }
        }
        cache["$fonte:$clean"]?.let { return it }
        val resultado = withTimeoutOrNull(TIMEOUT_MS) {
            withContext(Dispatchers.IO) {
                // Fonte pedida e ordem: wikidata
                // nao consulta Wikipedia e vice-versa.
                // 1) Titulo exato na Wikipedia pt.
                val exato = if (fonte == "wikidata") {
                    null
                } else seguro {
                    get(
                        "https://pt.wikipedia.org/api/" +
                            "rest_v1/page/summary/" +
                            encode(clean),
                    )?.let { parseWikipedia(it) }
                }
                if (exato != null) return@withContext exato
                // 2) Busca na Wikipedia pt e resumo do
                // primeiro resultado (termo falado nem
                // sempre e o titulo exato da pagina).
                val buscado = if (
                    fonte == "wikidata"
                ) null else seguro {
                    val titulo = get(
                        "https://pt.wikipedia.org/w/" +
                            "api.php?action=query&list=search" +
                            "&srsearch=" + encode(clean) +
                            "&format=json&srlimit=1",
                    )?.let { parseWikipediaSearch(it) }
                    titulo?.let {
                        get(
                            "https://pt.wikipedia.org/api/" +
                                "rest_v1/page/summary/" +
                                encode(it),
                        )?.let { body ->
                            parseWikipedia(body)
                        }
                    }
                }
                if (buscado != null) {
                    return@withContext buscado
                }
                if (fonte == "wikipedia") {
                    return@withContext null
                }
                // 3) Wikidata: busca + entidade, com
                // rotulo/descricao em pt quando houver.
                seguro {
                    val busca = get(
                        "https://www.wikidata.org/w/" +
                            "api.php?action=wbsearchentities" +
                            "&search=" + encode(clean) +
                            "&language=pt&uselang=pt" +
                            "&format=json&limit=1",
                    )
                    val id = busca?.let {
                        parseWikidataId(it)
                    }
                    val entidade = id?.let {
                        get(
                            "https://www.wikidata.org/w/" +
                                "api.php?action=wbgetentities" +
                                "&ids=" + encode(it) +
                                "&languages=pt%7Cen" +
                                "&format=json",
                        )?.let { body ->
                            parseWikidataEntity(body, it)
                        }
                    }
                    entidade ?: busca?.let {
                        parseWikidata(it)
                    }
                }
            }
        }
        if (!resultado.isNullOrBlank()) {
            if (cache.size > 64) cache.clear()
            cache["$fonte:$clean"] = resultado
        }
        return resultado
    }

    private suspend fun <T> seguro(
        block: suspend () -> T?,
    ): T? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            null
        }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8")
            .replace("+", "%20")

    private suspend fun get(url: String): String? {
        val connection = URL(url)
            .openConnection() as HttpURLConnection
        val registro = currentCoroutineContext().job
            .invokeOnCompletion { cause ->
                if (cause != null) {
                    runCatching {
                        connection.disconnect()
                    }
                }
            }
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
            registro.dispose()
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

    /** Primeiro titulo da busca Wikipedia pt. */
    fun parseWikipediaSearch(body: String): String? {
        val root = runCatching { JSONObject(body) }
            .getOrNull() ?: return null
        return root.optJSONObject("query")
            ?.optJSONArray("search")
            ?.optJSONObject(0)
            ?.optString("title")
            ?.trim()?.takeIf { it.isNotBlank() }
    }

    fun parseWikidataId(body: String): String? {
        val root = runCatching { JSONObject(body) }
            .getOrNull() ?: return null
        return root.optJSONArray("search")
            ?.optJSONObject(0)
            ?.optString("id")
            ?.trim()
            ?.takeIf { it.matches(Regex("Q\\d+")) }
    }

    /** Entidade Wikidata: pt primeiro, en depois. */
    fun parseWikidataEntity(
        body: String,
        id: String,
    ): String? {
        val root = runCatching { JSONObject(body) }
            .getOrNull() ?: return null
        val entity = root.optJSONObject("entities")
            ?.optJSONObject(id) ?: return null
        fun campo(nome: String): String? {
            val obj = entity.optJSONObject(nome)
                ?: return null
            return obj.optJSONObject("pt")
                ?.optString("value")?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: obj.optJSONObject("en")
                    ?.optString("value")?.trim()
                    ?.takeIf { it.isNotBlank() }
        }
        val label = campo("labels") ?: return null
        val description = campo("descriptions")
            ?: return null
        return "Segundo o Wikidata: $label — " +
            description.take(MAX_CHARS).trim() + "."
    }
}
