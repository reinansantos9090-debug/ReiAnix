package com.reianix.reianix_local.data.reiia

import java.lang.reflect.Method
import kotlin.math.max
import kotlin.math.min

/**
 * Pacote C / Frente B (2026-12-25): fuzzy externo atras do
 * toggle Experimentos, permanente.
 *
 * Escolha: FuzzyKot 1.0.0 (com.github.terrakok:fuzzykot),
 * MIT, zero dependencia, AAR Android proprio.
 * Medido no Maven Central em 2026-12-25:
 * - FuzzyKot: AAR 36.163 B, 14 classes, 78.465 B de .class.
 * - kmatch 1.1.0: jar JVM 240.275 B, 38 classes,
 *   436.750 B de .class (tabelas Unicode/Fold sozinhas
 *   passam de 260 KB), sem variante Android (JVM serve),
 *   MIT tambem, mas autor/projeto bem mais novo e menor.
 * Licenca empata (MIT x MIT); tamanho e risco decidem.
 *
 * A dependencia entra so como app normalImplementation (e
 * testImplementation p/ o harness JVM): release/loja nao
 * ganha nem 1 byte de DEX. Por isso a chamada e por
 * reflexao, mesmo padrao do runtime ONNX da mistura:
 * codigo main compila sem a lib e, fora do app normal, a
 * classe nem existe. Falha de reflexao = null = caminho
 * normal, nunca quebra a busca.
 *
 * Portao anti-sequestro (o score externo sozinho e
 * generoso demais: "naruto" x "boruto" pontua alto em
 * qualquer ratio de Levenshtein): ele NUNCA cria
 * candidato sozinho. So reordena quem ja e candidato
 * (atual >= 45, teto de impulso +15) e resgata a faixa
 * quase-candidata (35..44) quando ele tem certeza
 * (>= 88), com teto 60 = faixa "parecido", nao certeza.
 * Desligado o toggle, nem esta funcao e chamada.
 */
object ReiFuzzyExterno {

    private val identidade: Function1<String, String> =
        object : Function1<String, String> {
            override fun invoke(p1: String): String = p1
        }

    // Resolvido uma vez; null = lib ausente (release) ou
    // API mudou: score() devolve null e nada muda.
    private val metodo: Pair<Any, Method>? by lazy {
        runCatching {
            val cls = Class.forName(
                "com.github.terrakok.fuzzykot.Levenshtein",
            )
            val instancia = cls.getField("INSTANCE").get(null)
            val m = cls.getMethod(
                "weightedRatio",
                String::class.java,
                String::class.java,
                Function1::class.java,
            )
            instancia!! to m
        }.getOrNull()
    }

    /** Score 0..100 do FuzzyKot, ou null sem a lib. */
    fun score(needle: String, title: String): Int? {
        if (needle.isBlank() || title.isBlank()) return null
        val (instancia, m) = metodo ?: return null
        return runCatching {
            (m.invoke(instancia, needle, title, identidade)
                as? Number)?.toInt()?.coerceIn(0, 100)
        }.getOrNull()
    }

    /**
     * Combina o score atual da biblioteca (0..100, limiar
     * de candidato 45) com o externo, sem sequestro.
     * Puro p/ teste JVM.
     */
    fun combinar(atual: Int, externo: Int?): Int {
        if (externo == null) return atual
        return when {
            atual >= 45 ->
                max(atual, min(externo, atual + 15))
            atual in 35..44 && externo >= 88 ->
                max(atual, min(externo, 60))
            else -> atual
        }
    }
}
