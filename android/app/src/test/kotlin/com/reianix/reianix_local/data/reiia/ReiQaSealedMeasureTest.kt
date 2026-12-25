package com.reianix.reianix_local.data.reiia

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.app.Application

/**
 * Frente QA 9/10: medição SELADA, só medir (06 §1/§3).
 * NENHUMA frase selada vive neste arquivo nem no repo:
 * o TSV fica FORA do repo e só quem NÃO treinou roda.
 *
 * Uso (coordenador/medidor, nunca quem treinou):
 *   -Drei.qa.sealed.tsv=/caminho/fora-do-repo.tsv
 *   [-Drei.qa.baseline.macroF1=0.00]
 *   [-Drei.qa.exigirBaseline=true]
 * TSV UTF-8, uma linha por item, TAB entre campos:
 *   recorte <TAB> esperado <TAB> familia <TAB> frase
 * recorte: ram30 | ram216 | abstencao | held120 | h
 * esperado: id de ReiIntent ou precisa_contexto.
 * Sem a propriedade/arquivo o teste é PULADO (Assume),
 * nunca verde fingido. Saída: só placar agregado por
 * recorte/família — frase selada nunca é impressa,
 * nem em mensagem de falha. Uma medição por head;
 * reprovou = corrigir família com frase NOVA de
 * [T]/print, nunca ajustar até passar no selo.
 * [H] e held120 aqui são proxy de classificador
 * (erro confiante = 0 necessário, não suficiente):
 * zero erro crítico ponta a ponta se prova no harness
 * de sequência + roteiro Galaxy A15 (08 §3).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiQaSealedMeasureTest {

    @Test
    fun `medicao selada pooled 279 abstencao h held120`() {
        val path = System.getProperty("rei.qa.sealed.tsv")
        assumeTrue(
            "sem -Drei.qa.sealed.tsv: medicao selada " +
                "nao rodada (skip, nao verde)",
            !path.isNullOrBlank(),
        )
        val file = File(path!!)
        assumeTrue(
            "TSV selado nao encontrado fora do repo",
            file.isFile,
        )
        val itens = mutableListOf<ReiQaGates.Item>()
        val confiancas =
            mutableListOf<Pair<Double, Boolean>>()
        file.readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() }
            .forEach { linha ->
                val partes = linha.split("\t", limit = 4)
                require(partes.size == 4) {
                    "linha TSV sem 4 campos (frase " +
                        "omitida de proposito)"
                }
                val (recorte, esperadoId, familia,
                    frase) = partes
                val esperado =
                    if (esperadoId == "precisa_contexto") {
                        null
                    } else {
                        ReiIntent.entries.firstOrNull {
                            it.id == esperadoId
                        } ?: error(
                            "esperado desconhecido: " +
                                esperadoId,
                        )
                    }
                val r = ReiIntentClassifier.classify(frase)
                itens += ReiQaGates.Item(
                    recorte = recorte.trim(),
                    esperado = esperado,
                    previsto = r.intent,
                    confiante = r.isConfident,
                    familia = familia.trim(),
                )
                if (esperado != null) {
                    confiancas += r.confidence to
                        (r.intent == esperado)
                }
            }

        // Placar agregado, sem frases.
        for (recorte in itens.map { it.recorte }
            .distinct().sorted()
        ) {
            val doRecorte = itens.filter {
                it.recorte == recorte
            }
            val p = ReiQaGates.placar(doRecorte)
            println(
                "QA-SELADO $recorte total=${p.total} " +
                    "argmax=${p.argmaxCertos}/${p.total} " +
                    "erroConfiante=${p.erroConfiante} " +
                    "cobertura=${p.cobertura} " +
                    "precisaoSeletiva=" +
                    "${p.precisaoSeletiva} " +
                    "abstencao=${p.abstencaoCertas}/" +
                    "${p.abstencaoTotal}",
            )
            // Pooled nao esconde familia (06 §1).
            for (familia in doRecorte.map { it.familia }
                .distinct().sorted()
            ) {
                val pf = ReiQaGates.placar(
                    doRecorte.filter {
                        it.familia == familia
                    },
                )
                println(
                    "QA-SELADO $recorte/$familia " +
                        "argmax=${pf.argmaxCertos}/" +
                        "${pf.total} erroConfiante=" +
                        "${pf.erroConfiante}",
                )
            }
        }
        println(
            "QA-SELADO ece=" +
                ReiQaGates.ece(confiancas) +
                " macroF1pooled=" +
                ReiQaGates.macroF1(itens.filter {
                    it.recorte == "ram30" ||
                        it.recorte == "ram216"
                }),
        )

        // Baseline pre-registrado (06 §1), via props:
        // macroF1=0.00 recall=id:0.0,id:0.0
        // pares=esperado->previsto:n,...
        val baselineRecall = System.getProperty(
            "rei.qa.baseline.recall",
        )?.split(",")?.mapNotNull { par ->
            val kv = par.split(":", limit = 2)
            val intent = ReiIntent.entries
                .firstOrNull { it.id == kv[0].trim() }
            val valor = kv.getOrNull(1)
                ?.toDoubleOrNull()
            if (intent == null || valor == null) {
                null
            } else {
                intent to valor
            }
        }?.toMap()
        val baselinePares = System.getProperty(
            "rei.qa.baseline.pares",
        )?.split(",")?.mapNotNull { par ->
            val kv = par.split(":", limit = 2)
            val valor = kv.getOrNull(1)?.toIntOrNull()
            if (valor == null) null
            else kv[0].trim() to valor
        }?.toMap()
        val falhas = mutableListOf<String>()
        falhas += ReiQaGates.falhasPooled(
            itens,
            baselineMacroF1 = System.getProperty(
                "rei.qa.baseline.macroF1",
            )?.toDoubleOrNull(),
            baselineRecall = baselineRecall,
            paresCriticosBaseline = baselinePares,
            exigirBaseline = System.getProperty(
                "rei.qa.exigirBaseline",
            ) == "true",
        )
        // [H]/held120: so medir; proxy necessario de
        // zero erro critico = zero erro confiante.
        for (recorte in listOf("h", "held120")) {
            val doRecorte = itens.filter {
                it.recorte == recorte
            }
            if (doRecorte.isEmpty()) continue
            val p = ReiQaGates.placar(doRecorte)
            if (p.erroConfiante > 0) falhas +=
                "$recorte erroConfiante=" +
                    "${p.erroConfiante} > 0 (proxy; " +
                    "critico ponta a ponta e no " +
                    "harness/A15)"
        }
        assertTrue(
            "gates selados reprovados: " +
                falhas.joinToString(" | "),
            falhas.isEmpty(),
        )
        println("QA-SELADO gates PASS (pronto para " +
            "testar no A15, nao resolvido)")
    }
}
