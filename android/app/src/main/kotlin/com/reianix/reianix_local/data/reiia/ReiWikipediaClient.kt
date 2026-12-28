package com.reianix.reianix_local.data.reiia

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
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
                    )?.let { parseWikipedia(it, clean) }
                }
                if (exato != null) return@withContext exato
                // 2) Busca na Wikipedia pt: varios
                // candidatos pontuados pelo termo,
                // nunca so o primeiro resultado.
                val buscado = if (
                    fonte == "wikidata"
                ) null else seguro {
                    val titulo = get(
                        "https://pt.wikipedia.org/w/" +
                            "api.php?action=query&list=search" +
                            "&srsearch=" + encode(clean) +
                            "&format=json&srlimit=7" +
                            "&srprop=snippet",
                    )?.let {
                        parseWikipediaSearch(it, clean)
                    }
                    titulo?.let {
                        get(
                            "https://pt.wikipedia.org/api/" +
                                "rest_v1/page/summary/" +
                                encode(it),
                        )?.let { body ->
                            parseWikipedia(body, it)
                        }
                    }
                }
                if (buscado != null) {
                    return@withContext buscado
                }
                if (fonte == "wikipedia") {
                    return@withContext null
                }
                // 3) Wikidata: candidatos pontuados,
                // entidades em lote (claims reais de
                // autor/criador/data) e rotulos das
                // pessoas citadas nas claims.
                seguro {
                    val busca = get(
                        "https://www.wikidata.org/w/" +
                            "api.php?action=wbsearchentities" +
                            "&search=" + encode(clean) +
                            "&language=pt&uselang=pt" +
                            "&format=json&type=item&limit=7",
                    )
                    if (busca == null) {
                        null
                    } else {
                        val ids = parseWikidataIds(
                            busca, clean,
                        )
                        val entidades = if (
                            ids.isEmpty()
                        ) null else get(
                            "https://www.wikidata.org/w/" +
                                "api.php?action=wbgetentities" +
                                "&ids=" + encode(
                                    ids.joinToString("|"),
                                ) +
                                "&props=labels%7Cdescriptions" +
                                "%7Caliases%7Cclaims%7Csitelinks" +
                                "&languages=pt%7Cen" +
                                "&format=json",
                            384_000,
                        )
                        val id = entidades?.let {
                            selecionarWikidata(
                                busca, it, clean,
                            )
                        }
                        when {
                            // Entidades vieram mas nenhum
                            // candidato venceu com margem:
                            // ambiguidade honesta, sem
                            // chutar a primeira entidade.
                            entidades != null &&
                                id == null -> null
                            id == null || entidades == null ->
                                parseWikidata(busca, clean)
                            else -> {
                                val pessoas =
                                    wikidataClaimIds(
                                        entidades, id,
                                    )
                                val rotulos = if (
                                    pessoas.isEmpty()
                                ) emptyMap() else get(
                                    "https://www.wikidata.org/w/" +
                                        "api.php?action=wbgetentities" +
                                        "&ids=" + encode(
                                            pessoas.take(20)
                                                .joinToString("|"),
                                        ) +
                                        "&props=labels" +
                                        "&languages=pt%7Cen" +
                                        "&format=json",
                                )?.let {
                                    parseWikidataLabels(it)
                                } ?: emptyMap()
                                parseWikidataEntity(
                                    entidades, id, rotulos,
                                ) ?: parseWikidata(
                                    busca, clean,
                                )
                            }
                        }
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

    private suspend fun get(url: String, maxChars: Int = 64_000): String? {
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
                .take(maxChars)
        } finally {
            registro.dispose()
            connection.disconnect()
        }
    }

    private data class CandidatoWiki(
        val id: String,
        val titulo: String,
        val descricao: String,
        val score: Int,
        val indice: Int,
    )

    private fun normalizarWiki(s: String): String =
        Normalizer.normalize(
            s.lowercase(), Normalizer.Form.NFD,
        ).replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private fun tokensWiki(s: String): List<String> =
        s.split(" ").filter {
            it.length > 1 && it !in setOf(
                "de", "da", "do", "das", "dos", "e",
                "a", "o", "the", "of",
            )
        }

    /**
     * Pontua candidato contra o termo: titulo exato
     * vence, desambiguacao nunca vira fato e o
     * primeiro resultado nao ganha so por ser o
     * primeiro (posicao so desempata score igual
     * antes da margem de ambiguidade).
     */
    private fun pontuarCandidato(
        termo: String,
        titulo: String,
        contexto: String,
        matchTexto: String = "",
    ): Int {
        val t = normalizarWiki(termo)
        val c = normalizarWiki(titulo)
        val ctx = normalizarWiki(contexto)
        if (t.isBlank() || c.isBlank()) return -100
        if ("desambiguacao" in c ||
            "desambiguacao" in ctx ||
            "disambiguation" in ctx ||
            "pode referir se" in ctx
        ) return -100
        val tokensT = tokensWiki(t)
        val tokensC = tokensWiki(c).toSet()
        var base = when {
            c == t -> 100
            c.startsWith("$t ") -> 80
            tokensT.isNotEmpty() &&
                tokensT.all { it in tokensC } -> 60
            tokensT.isNotEmpty() ->
                40 * tokensT.count { it in tokensC } /
                    tokensT.size
            else -> 0
        }
        if (t.isNotBlank() &&
            normalizarWiki(matchTexto) == t
        ) base = maxOf(base, 90)
        var total = base
        if (base < 60 && t in ctx) total += 35
        if (listOf(
                "manga", "anime", "filme", "serie",
                "livro", "genero", "obra", "franquia",
                "jogo", "album", "banda",
            ).any { it in ctx }
        ) total += 8
        if ("(" in titulo && "(" !in termo) total -= 6
        return if (base >= 100) total
        else minOf(total, 94)
    }

    /** Melhor candidato so com score e margem. */
    private fun melhorCandidato(
        candidatos: List<CandidatoWiki>,
    ): CandidatoWiki? {
        val ordenados = candidatos.sortedWith(
            compareByDescending<CandidatoWiki> {
                it.score
            }.thenBy { it.indice },
        )
        val melhor = ordenados.firstOrNull()
            ?: return null
        if (melhor.score < 45) return null
        val segundo = ordenados.getOrNull(1)
        if (segundo != null &&
            melhor.score - segundo.score < 10
        ) return null
        return melhor
    }

    private fun org.json.JSONArray?.objetos(
    ): List<JSONObject> =
        if (this == null) emptyList()
        else (0 until length()).mapNotNull {
            optJSONObject(it)
        }

    /** Resumo Wikipedia; desambiguacao nao vira fato. */
    fun parseWikipedia(
        body: String,
        esperado: String = "",
    ): String? {
        val root = runCatching { JSONObject(body) }
            .getOrNull() ?: return null
        if (root.optString("type") == "disambiguation") {
            return null
        }
        val extract = root.optString("extract").trim()
        if (extract.isBlank()) return null
        if ("pode referir se" in
            normalizarWiki(extract)
        ) return null
        val titulo = root.optString("title").trim()
        if (esperado.isNotBlank() &&
            titulo.isNotBlank() &&
            pontuarCandidato(
                esperado, titulo, extract,
            ) < 45 &&
            normalizarWiki(esperado) !in
            normalizarWiki(extract)
        ) return null
        return "Segundo a Wikipedia: " +
            extract.take(MAX_CHARS).trim()
    }

    private fun candidatosWikidata(
        body: String,
        termo: String,
    ): List<CandidatoWiki> {
        val root = runCatching { JSONObject(body) }
            .getOrNull() ?: return emptyList()
        return root.optJSONArray("search").objetos()
            .mapIndexedNotNull { indice, obj ->
                val id = obj.optString("id").trim()
                val label = obj.optString("label").trim()
                if (!id.matches(Regex("Q\\d+")) ||
                    label.isBlank()
                ) null else CandidatoWiki(
                    id = id,
                    titulo = label,
                    descricao = obj
                        .optString("description").trim(),
                    score = pontuarCandidato(
                        termo, label,
                        obj.optString("description"),
                        obj.optJSONObject("match")
                            ?.optString("text").orEmpty(),
                    ),
                    indice = indice,
                )
            }
    }

    /** Ids candidatos (ate 5) pra lote de entidades. */
    fun parseWikidataIds(
        body: String,
        termo: String,
    ): List<String> = candidatosWikidata(body, termo)
        .filter { it.score >= 45 }
        .sortedWith(
            compareByDescending<CandidatoWiki> {
                it.score
            }.thenBy { it.indice },
        )
        .take(5)
        .map { it.id }

    fun parseWikidataId(
        body: String,
        termo: String = "",
    ): String? {
        if (termo.isBlank()) {
            val root = runCatching { JSONObject(body) }
                .getOrNull() ?: return null
            return root.optJSONArray("search")
                ?.optJSONObject(0)
                ?.optString("id")
                ?.trim()
                ?.takeIf { it.matches(Regex("Q\\d+")) }
        }
        return melhorCandidato(
            candidatosWikidata(body, termo),
        )?.id
    }

    /** Wikidata busca: candidato pontuado, nao o 1o. */
    fun parseWikidata(
        body: String,
        termo: String = "",
    ): String? {
        val root = runCatching { JSONObject(body) }
            .getOrNull() ?: return null
        val escolhido = if (termo.isBlank()) {
            root.optJSONArray("search")
                ?.optJSONObject(0)?.let {
                    CandidatoWiki(
                        id = it.optString("id"),
                        titulo = it.optString("label")
                            .trim(),
                        descricao = it
                            .optString("description")
                            .trim(),
                        score = 0,
                        indice = 0,
                    )
                }
        } else melhorCandidato(
            candidatosWikidata(body, termo),
        )
        val label = escolhido?.titulo.orEmpty()
        val description = escolhido?.descricao.orEmpty()
        if (label.isBlank() || description.isBlank()) {
            return null
        }
        return "Segundo o Wikidata: $label — " +
            description.take(MAX_CHARS).trim() + "."
    }

    /** Titulo da busca Wikipedia pontuado pelo termo. */
    fun parseWikipediaSearch(
        body: String,
        termo: String = "",
    ): String? {
        val root = runCatching { JSONObject(body) }
            .getOrNull() ?: return null
        val resultados = root.optJSONObject("query")
            ?.optJSONArray("search").objetos()
        if (termo.isBlank()) {
            return resultados.firstOrNull()
                ?.optString("title")
                ?.trim()?.takeIf { it.isNotBlank() }
        }
        val candidatos =
            resultados.mapIndexedNotNull { indice, obj ->
                val titulo = obj.optString("title").trim()
                if (titulo.isBlank()) null
                else {
                    val snippet = obj
                        .optString("snippet")
                        .replace(Regex("<[^>]+>"), " ")
                    CandidatoWiki(
                        id = "",
                        titulo = titulo,
                        descricao = snippet,
                        score = pontuarCandidato(
                            termo, titulo, snippet,
                        ),
                        indice = indice,
                    )
                }
            }
        return melhorCandidato(candidatos)?.titulo
    }

    private fun entidade(
        body: String,
        id: String,
    ): JSONObject? =
        runCatching { JSONObject(body) }.getOrNull()
            ?.optJSONObject("entities")
            ?.optJSONObject(id)

    private fun campoEntidade(
        entity: JSONObject,
        nome: String,
    ): String? {
        val obj = entity.optJSONObject(nome)
            ?: return null
        return obj.optJSONObject("pt")
            ?.optString("value")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: obj.optJSONObject("en")
                ?.optString("value")?.trim()
                ?.takeIf { it.isNotBlank() }
    }

    /**
     * Claims validas de uma propriedade: deprecated
     * fora, somevalue/novalue fora e, havendo
     * preferred, so as preferred contam.
     */
    private fun claims(
        entity: JSONObject,
        propriedade: String,
    ): List<JSONObject> {
        val validas = entity.optJSONObject("claims")
            ?.optJSONArray(propriedade).objetos()
            .filter {
                it.optString("rank") != "deprecated" &&
                    it.optJSONObject("mainsnak")
                        ?.optString("snaktype") == "value"
            }
        val preferidas = validas.filter {
            it.optString("rank") == "preferred"
        }
        return preferidas.ifEmpty { validas }
    }

    private fun valoresItem(
        entity: JSONObject,
        propriedade: String,
    ): List<String> = claims(entity, propriedade)
        .mapNotNull {
            it.optJSONObject("mainsnak")
                ?.optJSONObject("datavalue")
                ?.optJSONObject("value")
                ?.optString("id")?.trim()
                ?.takeIf { id ->
                    id.matches(Regex("Q\\d+"))
                }
        }.distinct()

    private fun valoresTexto(
        entity: JSONObject,
        propriedade: String,
    ): List<String> = claims(entity, propriedade)
        .mapNotNull {
            val valor = it.optJSONObject("mainsnak")
                ?.optJSONObject("datavalue")
                ?.opt("value")
            (valor as? String)?.trim()
                ?.takeIf { texto -> texto.isNotBlank() }
        }.distinct()

    /** Datas formatadas pela precisao real da claim. */
    private fun datas(
        entity: JSONObject,
        propriedade: String,
    ): List<Pair<String, String>> =
        claims(entity, propriedade).mapNotNull {
            val valor = it.optJSONObject("mainsnak")
                ?.optJSONObject("datavalue")
                ?.optJSONObject("value")
                ?: return@mapNotNull null
            val precisao = valor.optInt("precision", 0)
            val partes = Regex(
                """^\+(\d+)-(\d{2})-(\d{2})T""",
            ).find(valor.optString("time"))
                ?: return@mapNotNull null
            val ano = partes.groupValues[1]
                .toIntOrNull() ?: return@mapNotNull null
            val mes = partes.groupValues[2]
            val dia = partes.groupValues[3]
            val texto = when {
                precisao >= 11 && mes != "00" &&
                    dia != "00" -> "$dia/$mes/$ano"
                precisao == 10 && mes != "00" ->
                    "$mes/$ano"
                precisao == 9 -> "$ano"
                else -> return@mapNotNull null
            }
            "%04d-%s-%s".format(ano, mes, dia) to texto
        }

    /** QIDs de pessoas das claims autor/criador/etc. */
    fun wikidataClaimIds(
        body: String,
        id: String,
    ): List<String> {
        val entity = entidade(body, id)
            ?: return emptyList()
        return listOf(
            "P50", "P170", "P110", "P57", "P58",
        ).flatMap { valoresItem(entity, it) }
            .distinct()
    }

    /** Rotulos pt/en das entidades do lote. */
    fun parseWikidataLabels(
        body: String,
    ): Map<String, String> {
        val entidades = runCatching { JSONObject(body) }
            .getOrNull()
            ?.optJSONObject("entities")
            ?: return emptyMap()
        val rotulos = mutableMapOf<String, String>()
        val chaves = entidades.keys()
        while (chaves.hasNext()) {
            val id = chaves.next()
            val entity = entidades.optJSONObject(id)
                ?: continue
            campoEntidade(entity, "labels")?.let {
                rotulos[id] = it
            }
        }
        return rotulos
    }

    /**
     * Escolhe a entidade entre os candidatos:
     * score da busca + claims de autor/data +
     * sitelink pt + alias exato. Empate sem margem
     * vira null (nao chuta entidade errada).
     */
    fun selecionarWikidata(
        buscaBody: String,
        entidadesBody: String,
        termo: String,
    ): String? {
        val pontuados = candidatosWikidata(
            buscaBody, termo,
        ).filter { it.score >= 45 }.map { candidato ->
            val entity = entidade(
                entidadesBody, candidato.id,
            ) ?: return@map candidato.copy(score = -100)
            var score = candidato.score
            if (listOf(
                    "P50", "P170", "P110", "P57",
                    "P58", "P2093",
                ).any { claims(entity, it).isNotEmpty() }
            ) score += 6
            if (listOf("P577", "P571", "P580").any {
                    claims(entity, it).isNotEmpty()
                }
            ) score += 6
            if (entity.optJSONObject("sitelinks")
                    ?.optJSONObject("ptwiki") != null
            ) score += 4
            val descricoes =
                entity.optJSONObject("descriptions")
            if (descricoes?.has("pt") == true ||
                descricoes?.has("en") == true
            ) score += 2
            val aliases = entity.optJSONObject("aliases")
            val aliasExato = listOf("pt", "en").any {
                lang ->
                aliases?.optJSONArray(lang).objetos()
                    .any {
                        normalizarWiki(
                            it.optString("value"),
                        ) == normalizarWiki(termo)
                    }
            }
            if (aliasExato) score += 6
            candidato.copy(score = score)
        }
        return melhorCandidato(pontuados)?.id
    }

    /**
     * Entidade Wikidata: rotulo/descricao pt>en mais
     * claims reais — autor (P50/P2093), criador
     * (P170), ilustrador (P110), diretor (P57),
     * roteirista (P58), publicacao (P577, a mais
     * antiga), inicio (P571/P580). Sem rotulo da
     * pessoa, o nome nao e inventado nem vira QID.
     */
    fun parseWikidataEntity(
        body: String,
        id: String,
        rotulos: Map<String, String> = emptyMap(),
    ): String? {
        val entity = entidade(body, id) ?: return null
        val label = campoEntidade(entity, "labels")
            ?: return null
        val description =
            campoEntidade(entity, "descriptions")

        fun nomes(
            propriedade: String,
            excluir: Set<String> = emptySet(),
        ): List<String> =
            valoresItem(entity, propriedade)
                .filter { it !in excluir }
                .mapNotNull { rotulos[it] }
                .distinct()
                .take(4)

        val autorIds = valoresItem(entity, "P50")
            .toSet()
        val segmentos = mutableListOf<String>()
        val autores = (
            nomes("P50") + valoresTexto(entity, "P2093")
            ).distinct().take(4)
        if (autores.isNotEmpty()) {
            segmentos += "Autor: " +
                autores.joinToString(", ")
        }
        val criadores = nomes("P170", autorIds)
        if (criadores.isNotEmpty()) {
            segmentos += "Criador: " +
                criadores.joinToString(", ")
        }
        val ilustradores = nomes("P110")
        if (ilustradores.isNotEmpty()) {
            segmentos += "Ilustrador: " +
                ilustradores.joinToString(", ")
        }
        val diretores = nomes("P57")
        if (diretores.isNotEmpty()) {
            segmentos += "Diretor: " +
                diretores.joinToString(", ")
        }
        val roteiristas = nomes("P58")
        if (roteiristas.isNotEmpty()) {
            segmentos += "Roteirista: " +
                roteiristas.joinToString(", ")
        }
        val publicado = datas(entity, "P577")
            .minByOrNull { it.first }?.second
        if (publicado != null) {
            segmentos += "Publicado em $publicado"
        }
        val inicio = datas(entity, "P571")
            .minByOrNull { it.first }?.second
            ?: if (publicado == null) {
                datas(entity, "P580")
                    .minByOrNull { it.first }?.second
            } else null
        if (inicio != null && inicio != publicado) {
            segmentos += "Início em $inicio"
        }
        if (description.isNullOrBlank() &&
            segmentos.isEmpty()
        ) return null
        val base = if (description.isNullOrBlank()) {
            "Segundo o Wikidata: $label."
        } else {
            val curta = description.take(
                if (segmentos.isEmpty()) MAX_CHARS
                else 280,
            ).trim().trimEnd('.')
            "Segundo o Wikidata: $label — $curta."
        }
        return if (segmentos.isEmpty()) base
        else base + " " +
            segmentos.joinToString(". ") + "."
    }
}
