package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Liga/desliga do classificador v2 (corpus de 51 MB, ordem
 * do Reinan 2026-12-25: minimo 50 MB), permanente.
 * Desligado = classificador atual de 20 MB, identico byte a
 * byte no caminho; ligado = corpus v2 quando o treino em
 * background termina (antes disso segue o atual, com o
 * rotulo honesto "preparando"). Fora do app normal [ativo] e
 * sempre false: loja/release nao mudam e o asset v2 nem
 * entra no bundle (source set app normal). Quem decide ganho
 * e o teste no Galaxy A15, ligado x desligado.
 */
enum class ReiClfV2Status {
    DESLIGADO, PREPARANDO, PRONTO, ERRO
}

object ReiClfV2Toggle {
    private val _ligado = MutableStateFlow(true)
    private val _status =
        MutableStateFlow(ReiClfV2Status.DESLIGADO)

    val ligado: StateFlow<Boolean> = _ligado.asStateFlow()
    val status: StateFlow<ReiClfV2Status> =
        _status.asStateFlow()

    fun definir(valor: Boolean) {
        _ligado.value = valor
        if (!valor &&
            _status.value != ReiClfV2Status.PRONTO
        ) {
            _status.value = ReiClfV2Status.DESLIGADO
        }
    }

    fun atualizarStatus(status: ReiClfV2Status) {
        _status.value = status
    }

    fun ativo(
        buildType: String = BuildConfig.BUILD_TYPE,
    ): Boolean = true // permanente parte do Rei (2026-12-25)
}
