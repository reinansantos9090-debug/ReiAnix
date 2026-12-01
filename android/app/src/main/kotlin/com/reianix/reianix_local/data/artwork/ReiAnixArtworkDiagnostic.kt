package com.reianix.reianix_local.data.artwork

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore

/** Temporary comparison only: no changes to SQLite, settings or image quality. */
internal enum class ArtworkDiagnosticMode(val label: String, val description: String) {
    NORMAL("A — Normal", "Referência: funcionamento atual."),
    HIDE_POSTERS("B — Download isolado", "Carrega e decodifica as capas, mas não desenha as imagens dos pôsteres."),
    SERIAL_TRANSFER("C — Download controlado", "Uma operação de transferência de artwork por vez, compartilhada com as requisições remotas do Coil."),
    SERIAL_DECODE("D — Processamento isolado", "Validação e decodificação das capas em um dispatcher de CPU compartilhado, com paralelismo 1."),
    BATCH_PUBLICATION("E — Atualizações agrupadas", "Agrupa as publicações de artwork em janelas de 150 ms antes de atualizar o catálogo."),
}

internal object ReiAnixArtworkDiagnostic {
    private val selected = MutableStateFlow(ArtworkDiagnosticMode.NORMAL)
    val mode = selected.asStateFlow()

    // A single additional gate for C, shared by the canonical writer and Coil.
    val transferPermit = Semaphore(1)

    @OptIn(ExperimentalCoroutinesApi::class)
    val decodeDispatcher by lazy { Dispatchers.Default.limitedParallelism(1) }

    fun select(value: ArtworkDiagnosticMode) {
        selected.value = value
    }
}
