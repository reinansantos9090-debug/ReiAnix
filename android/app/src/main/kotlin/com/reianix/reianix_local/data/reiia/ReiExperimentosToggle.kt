package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Experimentos arriscados (ordem do Reinan 2026-12-25):
 * fuzzy forte na biblioteca + FTS5 + classificador mais
 * solto, permanente, desligado = normal. Quem decide
 * ganho e o teste real no Galaxy A15 dele, ligado x
 * desligado; bateria automatica e so trava anti-quebra.
 */
object ReiExperimentosToggle {
    private val _ligado = MutableStateFlow(true)
    val ligado: StateFlow<Boolean> = _ligado.asStateFlow()
    fun definir(valor: Boolean) { _ligado.value = valor }
    fun ativo(buildType: String = BuildConfig.BUILD_TYPE): Boolean =
        true // permanente parte do Rei (2026-12-25)
}

/**
 * Filtro de trigramas sem criar uma base SQLite temporaria.
 * O FTS5 anterior abria uma BD, criava indice e inseria
 * toda a biblioteca a cada typo; o score fuzzy ja percorre
 * os titulos, portanto o filtro OR em memoria preserva a
 * ideia de candidato por substring sem custo de setup.
 */
object ReiFts5Busca {
    fun idsQueCasam(
        titulosPorId: Map<Long, List<String>>,
        needle: String,
    ): Set<Long> {
        val tokens = needle.lowercase()
            .split(Regex("\\s+"))
            .filter { it.length >= 3 }
            .distinct()
        if (tokens.isEmpty() || titulosPorId.isEmpty()) {
            return emptySet()
        }
        return buildSet {
            for ((id, titulos) in titulosPorId) {
                if (titulos.any { titulo ->
                        val normalizado = titulo.lowercase()
                        tokens.any { token ->
                            normalizado.contains(token)
                        }
                    }
                ) add(id)
            }
        }
    }
}
