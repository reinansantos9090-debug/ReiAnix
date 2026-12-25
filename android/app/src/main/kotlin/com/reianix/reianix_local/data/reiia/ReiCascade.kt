package com.reianix.reianix_local.data.reiia

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Cascata mistura do Rei (frente 2, 2026-12-25): o Naive Bayes atual
 * MANDA e o encoder só desempata o incerto.
 *
 * Desenho medido offline em `rei-encoder-ram/10-candidato2-cascata.md`
 * (dev autoral, selo NÃO medido): NB confiante (conf >= 0,45, margem
 * >= 0,15, cobertura >= 0,5) decide sozinho e o encoder nem é
 * chamado — no dev ele acertava 96,6% nesse subconjunto contra 83,6%
 * do encoder, derrubar confiante destruiria o ganho. NB incerto:
 * mistura ponderada das probabilidades, (1 - alfa) * NB + alfa *
 * encoder, só nesse subconjunto (dev B: 89,7-90,5% contra 83,6% do
 * NB sozinho; dev fácil, promessa no selo abaixo de +8 pp — ver o
 * documento antes de ligar qualquer coisa).
 *
 * Contrato de segurança (igual ao do classificador: sinal AUXILIAR):
 * - Toggle desligado (padrão), engine ausente, erro, timeout ou
 *   probabilidade inválida = devolve o resultado do NB intacto, ou
 *   seja, comportamento exatamente igual ao de hoje.
 * - A saída continua fechada nas 10 intenções: encoder não emite
 *   slot, fonte, quantidade nem texto; quem monta a tentativa e
 *   valida fonte/negação/fechamento continua sendo o [ReiIaBrain].
 * - Mistura fraca não vira certeza: o resultado misturado ainda
 *   precisa passar no mesmo portão de confiança/margem do NB para o
 *   Brain agir ([ReiIntentResult.isConfident]); abaixo dele, regras
 *   atuais e abstenção, como hoje. A cobertura de tokens do NB não
 *   barra a mistura — paráfrase fora do vocabulário é justamente o
 *   caso que o encoder existe para desempatar.
 * - Nenhum texto do usuário sai do aparelho nem vai para log.
 */

/**
 * Motor do encoder (runtime nativo + pacote baixado). A implementação
 * real é frente separada (pacote/hash/download); até ela existir o
 * Brain recebe engine nulo e a cascata é no-op mesmo com toggle ligado.
 */
interface ReiEncoderEngine {
    /**
     * Peso do encoder na mistura, 0 < alfa < 1. É parte do modelo,
     * não constante do código: no dev, alfa 0,7 com a cabeça do
     * candidato 1 e 0,2 com a cabeça mascarada — trocou cabeça,
     * recalibra alfa/temperatura fora do selo e troca junto.
     */
    val alpha: Double

    /**
     * Probabilidades JÁ calibradas (temperatura aplicada) das 10
     * intenções para o texto já normalizado pelo Brain, somando ~1.
     * Nulo = pacote ausente/corrompido/erro: "sem sinal", nunca erro
     * do usuário. Não deve lançar; se lançar, a cascata trata como
     * sem sinal. Respeita cancelamento.
     */
    suspend fun probabilities(
        normalizedText: String,
    ): Map<ReiIntent, Double>?
}

/**
 * Roteador da cascata: único ponto que o Brain chama, e só quando as
 * regras já responderam incerto e o NB não passou no portão.
 */
class ReiIntentCascade(
    private val engine: ReiEncoderEngine?,
    /** Toggle lido a cada chamada: virar a chave vale sem recriar o Brain. */
    private val enabled: () -> Boolean,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val maxConsecutiveFailures: Int = DEFAULT_MAX_FAILURES,
) {
    // Disjuntor: encoder que falha repetido sai da cascata até o
    // próximo processo, sem tentar de novo a cada mensagem.
    private var consecutiveFailures = 0

    /**
     * Devolve [nb] intacto sempre que o encoder não deve ou não pode
     * desempatar; senão devolve a mistura marcada `viaEncoder`.
     * NB confiante nunca é reaberto aqui — e o Brain nem chama neste
     * caso; a guarda é cinto e suspensório.
     */
    suspend fun resolve(
        normalizedText: String,
        nb: ReiIntentResult,
    ): ReiIntentResult {
        val motor = engine ?: return nb
        if (nb.isConfident) return nb
        if (consecutiveFailures >= maxConsecutiveFailures) return nb
        if (normalizedText.length !in MIN_TEXT_LENGTH..MAX_TEXT_LENGTH) {
            return nb
        }
        if (!enabled()) return nb

        val alfa = motor.alpha
        if (alfa <= 0.0 || alfa >= 1.0 || !alfa.isFinite()) {
            return registerFailure(nb)
        }
        val enc = try {
            withTimeoutOrNull(timeoutMs) {
                motor.probabilities(normalizedText)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return registerFailure(nb)

        val mixed = mix(nb.scores, enc, alfa)
            ?: return registerFailure(nb)
        consecutiveFailures = 0
        val ranked = mixed.entries.sortedByDescending { it.value }
        return ReiIntentResult(
            intent = ranked[0].key,
            confidence = ranked[0].value,
            margin = ranked[0].value - ranked[1].value,
            scores = mixed,
            coverage = nb.coverage,
            viaEncoder = true,
        )
    }

    private fun registerFailure(nb: ReiIntentResult): ReiIntentResult {
        consecutiveFailures++
        return nb
    }

    companion object {
        /** Orçamento duro por inferência; estourou = sem sinal. */
        const val DEFAULT_TIMEOUT_MS = 800L
        const val DEFAULT_MAX_FAILURES = 3
        const val MIN_TEXT_LENGTH = 2
        const val MAX_TEXT_LENGTH = 280

        /**
         * Mistura (1 - alfa) * NB + alfa * encoder sobre as 10
         * intenções. Nulo se o encoder devolver distribuição inválida
         * (chave faltando, NaN/infinito, fora de 0..1, soma longe de
         * 1): probabilidade quebrada não desempata nada.
         */
        internal fun mix(
            nb: Map<ReiIntent, Double>,
            enc: Map<ReiIntent, Double>,
            alfa: Double,
        ): Map<ReiIntent, Double>? {
            var sum = 0.0
            for (intent in ReiIntent.entries) {
                val p = enc[intent] ?: return null
                if (!p.isFinite() || p < 0.0 || p > 1.0) return null
                sum += p
            }
            if (sum < 0.9 || sum > 1.1) return null
            return ReiIntent.entries.associateWith { intent ->
                (1.0 - alfa) * (nb[intent] ?: 0.0) +
                    alfa * (enc.getValue(intent) / sum)
            }
        }
    }
}

/**
 * Toggle da cascata mistura. Desligado por padrão e continua
 * desligado até o Reinan autorizar ligar com pacote medido — ligar a
 * chave sem engine instalado não muda resposta nenhuma.
 */
object ReiEncoderToggle {
    private const val PREFS = "rei_encoder_v1"
    private const val KEY_CASCATA_MISTURA = "cascata_mistura"

    fun isEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_CASCATA_MISTURA, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CASCATA_MISTURA, enabled)
            .apply()
    }
}
