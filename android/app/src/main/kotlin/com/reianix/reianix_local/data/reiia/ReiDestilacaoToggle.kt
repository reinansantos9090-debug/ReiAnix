package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Liga/desliga da destilacao professor-aluno (ordem do
 * Reinan 2026-12-25), SO no reiTest. Desligado =
 * classificador atual/v2 identico; ligado = aluno
 * treinado com o suplemento de frases dificeis das
 * familias de erro seq1-52 (peso 2.0 + margem de
 * preferencia certo x errado) sobre a base ativa.
 * Fora do reiTest [ativo] e sempre false e o asset
 * nem entra no bundle da loja. Quem decide ganho e
 * o teste no Galaxy A15, ligado x desligado.
 */
enum class ReiDestilacaoStatus {
    DESLIGADO, PREPARANDO, PRONTO, ERRO
}

object ReiDestilacaoToggle {
    private val _ligado = MutableStateFlow(false)
    private val _status =
        MutableStateFlow(ReiDestilacaoStatus.DESLIGADO)

    val ligado: StateFlow<Boolean> = _ligado.asStateFlow()
    val status: StateFlow<ReiDestilacaoStatus> =
        _status.asStateFlow()

    fun definir(valor: Boolean) {
        _ligado.value = valor
        if (!valor &&
            _status.value != ReiDestilacaoStatus.PRONTO
        ) {
            _status.value = ReiDestilacaoStatus.DESLIGADO
        }
    }

    fun atualizarStatus(status: ReiDestilacaoStatus) {
        _status.value = status
    }

    fun ativo(
        buildType: String = BuildConfig.BUILD_TYPE,
    ): Boolean = buildType == "reiTest" && _ligado.value
}
