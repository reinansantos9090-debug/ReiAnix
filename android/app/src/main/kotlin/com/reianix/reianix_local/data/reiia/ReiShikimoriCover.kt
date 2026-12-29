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

    /**
     * Capa + prova de nao-adulto (QA/Juiz
     * 2026-12-28): [ratingNaoAdultoConfirmado]
     * so e true quando o JSON traz rating
     * conhecido nao-adulto (g/pg/pg_13/r).
     * Rating adulto (r_plus/rx) nem vira
     * capa. Rating ausente/desconhecido =
     * capa sem prova: quem chama so pode
     * vesti-la depois que AniList/Kitsu
     * confirmarem identidade nao-adulta.
     */
    data class CapaShikimori(
        val url: String,
        val ratingNaoAdultoConfirmado: Boolean,
        // Cadeia completa (Grupo 3 E):
        // original antes do preview.
        val urls: List<String> = listOf(url),
    )

    private const val INTERVALO_MS = 220L
    private val ultimaChamadaMs = AtomicLong(0L)
    private val cache =
        ConcurrentHashMap<String, CapaShikimori>()

    fun chaveTitulo(titulo: String): String =
        ReiRespostaCurta.norm(titulo)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /** URL preview/original do resultado
     * de titulo exato, ou null. Puro e
     * testavel a partir do JSON. Rating
     * adulto no JSON barra a capa aqui,
     * mesmo pra card ja identificado. */
    fun capaDoJson(
        json: String,
        titulo: String,
        ano: Int?,
    ): String? =
        capaComRatingDoJson(json, titulo, ano)?.url

    /** Capa de titulo exato com o rating
     * do JSON: adulto (r_plus/rx) = null;
     * rating nao-adulto conhecido confirma;
     * ausente/desconhecido nao confirma. */
    fun capaComRatingDoJson(
        json: String,
        titulo: String,
        ano: Int?,
    ): CapaShikimori? {
        val alvo = chaveTitulo(titulo)
        if (alvo.isBlank()) return null
        val arr = runCatching {
            JSONArray(json)
        }.getOrNull() ?: return null
        data class Candidato(
            val anoItem: Int?,
            val capa: CapaShikimori,
        )
        val candidatos = mutableListOf<Candidato>()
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
            // Rating adulto barra a capa;
            // rating nao-adulto conhecido e a
            // unica prova que dispensa a
            // identidade AniList/Kitsu.
            val rating = item.optString("rating")
                .trim().lowercase()
            if (rating in setOf("r_plus", "rx")) {
                continue
            }
            val image =
                item.optJSONObject("image")
                    ?: continue
            // Original antes do preview
            // (Grupo 3 E): cadeia completa,
            // nunca so a miniatura.
            fun absoluta(caminho: String): String? {
                val c = caminho.trim()
                if (c.isBlank()) return null
                return if (
                    c.startsWith("https://")
                ) {
                    c
                } else {
                    "https://shikimori.one" +
                        if (c.startsWith("/")) {
                            c
                        } else {
                            "/$c"
                        }
                }
            }
            val urls = listOfNotNull(
                absoluta(
                    image.optString("original"),
                ),
                absoluta(
                    image.optString("preview"),
                ),
            ).distinct()
            if (urls.isEmpty()) continue
            candidatos += Candidato(
                anoItem,
                CapaShikimori(
                    url = urls.first(),
                    ratingNaoAdultoConfirmado =
                        rating in setOf(
                            "g", "pg", "pg_13", "r",
                        ),
                    urls = urls,
                ),
            )
        }
        if (candidatos.isEmpty()) return null
        // Ambiguidade de ano (Grupo 3 E):
        // mesmo titulo exato em anos
        // diferentes e busca sem ano =
        // null, nunca capa da obra errada.
        if (ano == null &&
            candidatos.mapNotNull { it.anoItem }
                .distinct().size > 1
        ) return null
        return candidatos.firstOrNull {
            ano != null && it.anoItem == ano
        }?.capa ?: candidatos.first().capa
    }

    suspend fun capa(
        titulo: String,
        ano: Int?,
    ): String? = capaComRating(titulo, ano)?.url

    /** Capa com prova de rating, pro
     * resolvedor de placeholder. Cache
     * guarda a prova junto (chave titulo+ano). */
    suspend fun capaComRating(
        titulo: String,
        ano: Int?,
    ): CapaShikimori? {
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
                capaComRatingDoJson(
                    texto, titulo, ano,
                )
            }.getOrNull()
        }
        if (url != null) cache[chave] = url
        return url
    }
}
