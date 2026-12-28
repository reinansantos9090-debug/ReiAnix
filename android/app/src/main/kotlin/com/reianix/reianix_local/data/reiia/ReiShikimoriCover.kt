package com.reianix.reianix_local.data.reiia

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Capa Shikimori na corrida (Reinan
 * 2026-12-28: "Sim" adicionar): API
 * publica sem chave, direto do celular,
 * User-Agent ReiAnix obrigatorio, limite
 * respeitado (intervalo minimo entre
 * chamadas + cache por titulo). So capa
 * de titulo EXATO normalizado e mesmo
 * ano quando os dois tem ano: sem capa
 * errada. Falha/limite = null, AniList e
 * Kitsu seguem na corrida sem travar.
 */
object ReiShikimoriCover {

    private const val INTERVALO_MS = 220L
    private val ultimaChamadaMs = AtomicLong(0L)
    private val cache =
        ConcurrentHashMap<String, String>()

    fun chaveTitulo(titulo: String): String =
        ReiRespostaCurta.norm(titulo)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /** URL preview/original do resultado
     * de titulo exato, ou null. Puro e
     * testavel a partir do JSON. */
    fun capaDoJson(
        json: String,
        titulo: String,
        ano: Int?,
    ): String? {
        val alvo = chaveTitulo(titulo)
        if (alvo.isBlank()) return null
        val arr = runCatching {
            JSONArray(json)
        }.getOrNull() ?: return null
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i)
                ?: continue
            val nome = item.optString("name")
            val ingles =
                item.optString("english")
            if (chaveTitulo(nome) != alvo &&
                chaveTitulo(ingles) != alvo
            ) continue
            val aired =
                item.optString("aired_on")
            val anoItem = aired.take(4)
                .toIntOrNull()
            if (ano != null && anoItem != null &&
                ano != anoItem
            ) continue
            val image =
                item.optJSONObject("image")
                    ?: continue
            val preview =
                image.optString("preview")
            val original =
                image.optString("original")
            val caminho = preview
                .takeIf { it.isNotBlank() }
                ?: original.takeIf {
                    it.isNotBlank()
                } ?: continue
            return if (
                caminho.startsWith("https://")
            ) {
                caminho
            } else {
                "https://shikimori.one" +
                    if (caminho.startsWith("/")) {
                        caminho
                    } else {
                        "/$caminho"
                    }
            }
        }
        return null
    }

    suspend fun capa(
        titulo: String,
        ano: Int?,
    ): String? {
        val chave = chaveTitulo(titulo) +
            "|" + (ano ?: 0)
        cache[chave]?.let { return it }
        // Limite: intervalo minimo global
        // entre chamadas (5/s e o teto da
        // API; ficamos abaixo dele).
        while (true) {
            val agora =
                System.currentTimeMillis()
            val ultima = ultimaChamadaMs.get()
            val espera =
                INTERVALO_MS - (agora - ultima)
            if (espera <= 0) {
                if (ultimaChamadaMs
                        .compareAndSet(ultima, agora)
                ) break
            } else {
                delay(espera)
            }
        }
        val url = withContext(Dispatchers.IO) {
            runCatching {
                val busca = URLEncoder.encode(
                    titulo, "UTF-8",
                )
                val conn = URL(
                    "https://shikimori.one" +
                        "/api/animes?search=" +
                        busca + "&limit=5",
                ).openConnection()
                    as HttpURLConnection
                conn.connectTimeout = 3_000
                conn.readTimeout = 3_000
                conn.instanceFollowRedirects =
                    false
                conn.setRequestProperty(
                    "User-Agent", "ReiAnix",
                )
                conn.setRequestProperty(
                    "Accept", "application/json",
                )
                if (conn.responseCode != 200) {
                    conn.disconnect()
                    return@runCatching null
                }
                val texto = conn.inputStream
                    .bufferedReader()
                    .use { it.readText() }
                conn.disconnect()
                capaDoJson(texto, titulo, ano)
            }.getOrNull()
        }
        if (url != null) cache[chave] = url
        return url
    }
}
