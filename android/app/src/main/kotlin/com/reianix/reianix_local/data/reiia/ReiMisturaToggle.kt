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
enum class ReiMisturaStatusKind {
    DESLIGADA, BAIXANDO, CONFERINDO, ABRINDO,
    PREPARANDO, PRONTA, ERRO
}

/** Motivo especifico em pt-BR por etapa do preparo da mistura.
 *  Puro p/ teste JVM: nunca apagar a causa num generico. */
object ReiMisturaErro {
    fun mensagem(etapa: String, t: Throwable): String {
        val nome = t.javaClass.simpleName
        val detalhe = t.message?.takeIf { it.isNotBlank() }
        return when {
            nome == "UnknownHostException" ->
                "sem internet pra baixar o modelo"
            nome == "SocketTimeoutException" ->
                "tempo esgotado no $etapa; Wi-Fi lento"
            nome == "ConnectException" ->
                "nao consegui conectar pra baixar o modelo"
            etapa == "download" ->
                "download interrompido" +
                    (detalhe?.let { " ($it)" } ?: "")
            etapa == "conferencia" ->
                "arquivo do modelo conferiu errado"
            etapa == "abertura" ->
                "modelo nao abriu neste aparelho ($nome)"
            else -> "falha no $etapa ($nome)"
        }
    }
}

data class ReiMisturaStatus(
    val kind: ReiMisturaStatusKind =
        ReiMisturaStatusKind.DESLIGADA,
    val percent: Int = 0,
    val message: String = "",
)

object ReiMisturaToggle {
    private val _ligada = MutableStateFlow(false)
    private val _status = MutableStateFlow(ReiMisturaStatus())

    /** Estado bruto do interruptor (a UI do reiTest observa isto). */
    val ligada: StateFlow<Boolean> = _ligada.asStateFlow()

    /** Download/preparo do modelo: nunca "ligada" fingindo pronta. */
    val status: StateFlow<ReiMisturaStatus> =
        _status.asStateFlow()

    fun atualizarStatus(status: ReiMisturaStatus) {
        _status.value = status.copy(
            percent = status.percent.coerceIn(0, 100),
        )
    }

    fun definir(valor: Boolean) {
        _ligada.value = valor
        if (valor) {
            // Ligar dispara o preparo na UI; ate o motor confirmar
            // pronta, o rotulo honesto e baixando/preparando.
            if (_status.value.kind !=
                ReiMisturaStatusKind.PRONTA
            ) {
                atualizarStatus(
                    ReiMisturaStatus(
                        ReiMisturaStatusKind.BAIXANDO, 0,
                    ),
                )
            }
        } else if (_status.value.kind ==
            ReiMisturaStatusKind.BAIXANDO ||
            _status.value.kind ==
            ReiMisturaStatusKind.CONFERINDO ||
            _status.value.kind ==
            ReiMisturaStatusKind.ABRINDO ||
            _status.value.kind ==
            ReiMisturaStatusKind.PREPARANDO
        ) {
            atualizarStatus(ReiMisturaStatus())
        }
    }

    /**
     * true so no build reiTest com o interruptor ligado.
     * [buildType] injetavel p/ teste JVM; producao usa o real.
     */
    fun ativa(buildType: String = BuildConfig.BUILD_TYPE): Boolean =
        buildType == "reiTest" && _ligada.value
}
