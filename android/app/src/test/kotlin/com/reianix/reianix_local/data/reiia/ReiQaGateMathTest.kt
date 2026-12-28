package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frente QA 9/10 (2026-12-24, head 2981c6f): matemática dos
 * gates selados de 06-qa-heldout.md §1, SEM nenhuma frase
 * selada. Este arquivo só prova a régua com números
 * sintéticos; quem mede o pooled 279 / 120 / [H] é
 * ReiQaSealedMeasureTest, fora do repo, por quem não treinou.
 * Gate vermelho aqui = régua quebrada, não "quase passou".
 */
object ReiQaGates {

    /** Um item medido. [esperado] null = precisa_contexto
     * (abstenção esperada, não é intenção do classificador). */
    data class Item(
        val recorte: String,
        val esperado: ReiIntent?,
        val previsto: ReiIntent,
        val confiante: Boolean,
        val familia: String = "",
    )

    data class Placar(
        val total: Int,
        val argmaxCertos: Int,
        val erroConfiante: Int,
        val confiantes: Int,
        val abstencaoCertas: Int,
        val abstencaoTotal: Int,
        val falhas: List<String>,
    ) {
        val argmax: Double
            get() = if (total == 0) 0.0
                else argmaxCertos.toDouble() / total
        val cobertura: Double
            get() = if (total == 0) 0.0
                else confiantes.toDouble() / total
        val precisaoSeletiva: Double
            get() = if (confiantes == 0) 0.0 else
                (confiantes - erroConfiante).toDouble() /
                    confiantes
    }

    /** Erro confiante: previu com confiança e errou.
     * Em precisa_contexto, qualquer previsão confiante é
     * erro confiante (devia abster/perguntar). OUTRO
     * confiante nunca é ação: previsto OUTRO confiante com
     * esperado de ação conta como erro confiante também. */
    fun erroConfiante(i: Item): Boolean =
        i.confiante && i.previsto != i.esperado

    fun placar(itens: List<Item>): Placar {
        val classificaveis = itens.filter {
            it.esperado != null
        }
        val abst = itens.filter { it.esperado == null }
        return Placar(
            total = classificaveis.size,
            argmaxCertos = classificaveis.count {
                it.previsto == it.esperado
            },
            erroConfiante = itens.count {
                erroConfiante(it)
            },
            confiantes = classificaveis.count {
                it.confiante
            },
            abstencaoCertas = abst.count { !it.confiante },
            abstencaoTotal = abst.size,
            falhas = emptyList(),
        )
    }

    /** Gates pooled 279 (06 §1). Limiares congelados:
     * argmax >=228/279 (81,5%); Ram30 >=76,0%;
     * Ram216 >=87,2%; erro confiante <=5; seletivo
     * (cobertura >=38,7% E precisão >=93%) OU
     * (precisão >=90,7% E cobertura >=55%);
     * abstenção >=4/5 quando houver itens dela.
     * macro-F1/recall/pares críticos exigem baseline
     * pré-registrado: sem baseline, falha fechada se
     * [exigirBaseline]. */
    fun falhasPooled(
        itens: List<Item>,
        baselineMacroF1: Double? = null,
        baselineRecall: Map<ReiIntent, Double>? = null,
        paresCriticosBaseline: Map<String, Int>? = null,
        exigirBaseline: Boolean = false,
    ): List<String> {
        val falhas = mutableListOf<String>()
        val pooled = itens.filter {
            it.recorte == "ram30" || it.recorte == "ram216"
        }
        val p = placar(pooled)
        if (p.total != 279) falhas +=
            "pooled total=${p.total} != 279 (selo incompleto)"
        if (p.argmaxCertos < 228) falhas +=
            "argmax ${p.argmaxCertos}/279 < 228 (81,5%)"
        for ((recorte, minimo) in listOf(
            "ram30" to 0.760, "ram216" to 0.872,
        )) {
            val sub = placar(pooled.filter {
                it.recorte == recorte
            })
            if (sub.total == 0 || sub.argmax < minimo) {
                falhas += "$recorte argmax=" +
                    "${sub.argmaxCertos}/${sub.total} " +
                    "< ${minimo * 100}%"
            }
        }
        if (p.erroConfiante > 5) falhas +=
            "erro confiante ${p.erroConfiante} > 5"
        val seletivoA = p.cobertura >= 0.387 &&
            p.precisaoSeletiva >= 0.93
        val seletivoB = p.precisaoSeletiva >= 0.907 &&
            p.cobertura >= 0.55
        if (!seletivoA && !seletivoB) falhas +=
            "seletivo cobertura=${p.cobertura} " +
            "precisao=${p.precisaoSeletiva} fora das " +
            "duas faixas congeladas"
        // Abstenção é universo próprio (recorte
        // "abstencao"), fora dos 279 classificáveis.
        val abst = placar(itens)
        if (abst.abstencaoTotal > 0 &&
            abst.abstencaoCertas * 5 <
                abst.abstencaoTotal * 4
        ) falhas += "abstencao ${abst.abstencaoCertas}/" +
            "${abst.abstencaoTotal} < 4/5"
        // macro-F1 +8pp e nenhum recall caindo >5pp.
        if (baselineMacroF1 == null ||
            baselineRecall == null
        ) {
            if (exigirBaseline) falhas +=
                "baseline macro-F1/recall ausente: " +
                "gate nao medido (falha fechada)"
        } else {
            val f1 = macroF1(pooled)
            if (f1 < baselineMacroF1 + 0.08) falhas +=
                "macroF1=$f1 < baseline+8pp=" +
                "${baselineMacroF1 + 0.08}"
            val rec = recallPorClasse(pooled)
            for ((intent, base) in baselineRecall) {
                val atual = rec[intent] ?: 0.0
                if (atual < base - 0.05) falhas +=
                    "recall $intent=$atual caiu " +
                    ">5pp do baseline $base"
            }
        }
        // Pares críticos: <= metade do baseline e
        // nenhum par novo >=5.
        if (paresCriticosBaseline == null) {
            if (exigirBaseline) falhas +=
                "baseline de pares criticos ausente"
        } else {
            val pares = paresDeErro(pooled)
            for ((par, base) in paresCriticosBaseline) {
                val atual = pares[par] ?: 0
                if (atual * 2 > base) falhas +=
                    "par critico $par=$atual > " +
                    "metade do baseline $base"
            }
            for ((par, n) in pares) {
                if (par !in paresCriticosBaseline &&
                    n >= 5
                ) falhas += "par novo $par=$n >= 5"
            }
        }
        return falhas
    }

    fun paresDeErro(itens: List<Item>): Map<String, Int> =
        itens.filter {
            it.esperado != null &&
                it.previsto != it.esperado
        }.groupingBy {
            "${it.esperado!!.id}->${it.previsto.id}"
        }.eachCount()

    fun recallPorClasse(
        itens: List<Item>,
    ): Map<ReiIntent, Double> =
        ReiIntent.entries.associateWith { intent ->
            val daClasse = itens.filter {
                it.esperado == intent
            }
            if (daClasse.isEmpty()) 1.0 else
                daClasse.count {
                    it.previsto == intent
                }.toDouble() / daClasse.size
        }

    fun macroF1(itens: List<Item>): Double {
        val classes = itens.mapNotNull { it.esperado }
            .distinct()
        if (classes.isEmpty()) return 0.0
        return classes.map { intent ->
            val tp = itens.count {
                it.esperado == intent &&
                    it.previsto == intent
            }.toDouble()
            val fp = itens.count {
                it.esperado != intent &&
                    it.previsto == intent
            }.toDouble()
            val fn = itens.count {
                it.esperado == intent &&
                    it.previsto != intent
            }.toDouble()
            if (tp == 0.0) 0.0
            else 2 * tp / (2 * tp + fp + fn)
        }.average()
    }

    /** ECE em 10 faixas de confiança (só reportar;
     * reprova via erro confiante subindo, 06 §1). */
    fun ece(
        confiancas: List<Pair<Double, Boolean>>,
    ): Double {
        if (confiancas.isEmpty()) return 0.0
        var soma = 0.0
        for (faixa in 0 until 10) {
            val dentro = confiancas.filter {
                val b = (it.first * 10).toInt()
                    .coerceIn(0, 9)
                b == faixa
            }
            if (dentro.isEmpty()) continue
            val confMedia = dentro.map { it.first }
                .average()
            val acerto = dentro.count { it.second }
                .toDouble() / dentro.size
            soma += dentro.size.toDouble() /
                confiancas.size *
                kotlin.math.abs(confMedia - acerto)
        }
        return soma
    }
}

class ReiQaGateMathTest {

    private fun itens(
        recorte: String, total: Int, certos: Int,
        confiantesCertos: Int = 0,
        errosConfiantes: Int = 0,
    ): List<ReiQaGates.Item> {
        val lista = mutableListOf<ReiQaGates.Item>()
        repeat(certos) { i ->
            lista += ReiQaGates.Item(
                recorte, ReiIntent.RECOMENDACAO,
                ReiIntent.RECOMENDACAO,
                confiante = i < confiantesCertos,
            )
        }
        repeat(total - certos) { i ->
            lista += ReiQaGates.Item(
                recorte, ReiIntent.COMUNIDADE,
                ReiIntent.RECOMENDACAO,
                confiante = i < errosConfiantes,
            )
        }
        return lista
    }

    @Test
    fun `fronteira argmax 228 passa 227 reprova`() {
        // Ram30 172 + Ram216 107 = 279.
        val passa = itens("ram30", 172, 131,
            confiantesCertos = 120) +
            itens("ram216", 107, 97,
                confiantesCertos = 90)
        assertEquals(228,
            ReiQaGates.placar(passa).argmaxCertos)
        assertTrue(ReiQaGates.falhasPooled(passa)
            .none { it.startsWith("argmax") })
        val reprova = itens("ram30", 172, 130,
            confiantesCertos = 120) +
            itens("ram216", 107, 97,
                confiantesCertos = 90)
        assertTrue(ReiQaGates.falhasPooled(reprova)
            .any { it.startsWith("argmax") })
    }

    @Test
    fun `erro confiante 5 passa 6 reprova`() {
        fun comErros(n: Int) =
            itens("ram30", 172, 140,
                confiantesCertos = 130,
                errosConfiantes = n) +
                itens("ram216", 107, 100,
                    confiantesCertos = 95)
        assertTrue(ReiQaGates.falhasPooled(comErros(5))
            .none { it.startsWith("erro confiante") })
        assertTrue(ReiQaGates.falhasPooled(comErros(6))
            .any { it.startsWith("erro confiante") })
    }

    @Test
    fun `abstencao 4 de 5 e outro confiante nao age`() {
        val abst = (1..5).map { i ->
            ReiQaGates.Item(
                "ram30", null, ReiIntent.OUTRO,
                confiante = i == 5,
            )
        }
        val p = ReiQaGates.placar(abst)
        assertEquals(4, p.abstencaoCertas)
        // A única confiante em precisa_contexto já é
        // erro confiante.
        assertEquals(1, p.erroConfiante)
        val outroConfiante = ReiQaGates.Item(
            "ram30", ReiIntent.RECOMENDACAO,
            ReiIntent.OUTRO, confiante = true,
        )
        assertTrue(ReiQaGates.erroConfiante(
            outroConfiante))
    }

    @Test
    fun `seletivo faixas congeladas`() {
        // Cobertura alta + precisão >=90,7%: faixa B.
        val b = itens("ram30", 172, 160,
            confiantesCertos = 150,
            errosConfiantes = 5) +
            itens("ram216", 107, 100,
                confiantesCertos = 95)
        assertTrue(ReiQaGates.falhasPooled(b)
            .none { it.startsWith("seletivo") })
        // Quase nada confiante: cobertura reprova.
        val fraco = itens("ram30", 172, 160,
            confiantesCertos = 10) +
            itens("ram216", 107, 100,
                confiantesCertos = 5)
        assertTrue(ReiQaGates.falhasPooled(fraco)
            .any { it.startsWith("seletivo") })
    }

    @Test
    fun `baseline ausente falha fechada se exigido`() {
        val ok = itens("ram30", 172, 140,
            confiantesCertos = 130) +
            itens("ram216", 107, 100,
                confiantesCertos = 95)
        assertTrue(ReiQaGates.falhasPooled(
            ok, exigirBaseline = true,
        ).any { it.contains("baseline") })
        assertTrue(ReiQaGates.falhasPooled(ok)
            .none { it.contains("baseline") })
    }

    @Test
    fun `ece zero quando calibrado`() {
        val calibrado = (1..10).map {
            1.0 to true
        } + (1..10).map { 0.0 to false }
        assertEquals(0.0,
            ReiQaGates.ece(calibrado), 1e-9)
    }
}
