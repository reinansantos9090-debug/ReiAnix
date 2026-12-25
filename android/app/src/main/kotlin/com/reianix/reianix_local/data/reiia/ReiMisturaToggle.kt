package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Liga/desliga da "mistura" (cerebro atual + segundo cerebro em
 * cascata) SO para comparacao no build reiTest. Fora do reiTest
 * [ativa] e sempre false, mesmo que alguem chame [definir]: a
 * interface e o comportamento normais (loja/release) nao mudam.
 *
 * Padrao DESLIGADO = comportamento normal de hoje, que e a linha
 * de base da comparacao. Estado so em memoria de proposito: o
 * processo morreu, volta desligado — nunca fica ligado esquecido
 * contaminando uma bateria "normal". Antes de cada bateria,
 * conferir o rotulo visivel na faixa do reiTest.
 *
 * Contrato p/ a frente da mistura: UMA chamada de [ativa] na
 * entrada do estagio extra da cascata (depois do classificador
 * incerto), nunca nas regras/fonte/slots. Desligado ou fora do
 * reiTest, o caminho e exatamente o de hoje.
 */
object ReiMisturaToggle {
    private val _ligada = MutableStateFlow(false)

    /** Estado bruto do interruptor (a UI do reiTest observa isto). */
    val ligada: StateFlow<Boolean> = _ligada.asStateFlow()

    fun definir(valor: Boolean) {
        _ligada.value = valor
    }

    /**
     * true so no build reiTest com o interruptor ligado.
     * [buildType] injetavel p/ teste JVM; producao usa o real.
     */
    fun ativa(buildType: String = BuildConfig.BUILD_TYPE): Boolean =
        buildType == "reiTest" && _ligada.value
}
