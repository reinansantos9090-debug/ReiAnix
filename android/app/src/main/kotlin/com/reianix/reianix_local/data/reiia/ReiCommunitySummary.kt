package com.reianix.reianix_local.data.reiia

import java.util.Locale

/**
 * Resumo pt-BR da tela interna da comunidade (frente 5/10): montado so
 * de dado real retornado — sem modelo novo, sem numero inventado, sem
 * ingles cru sem rotulo. Funcao pura (JVM) de proposito: a tela so
 * exibe as linhas, quem decide o texto e isto aqui, com teste.
 */
object ReiCommunitySummary {

    /** Nota 0..100 do AniList como "8,4" (pt) — null fora da faixa. */
    fun scoreLabel(score: Int?, en: Boolean = false): String? {
        val s = score?.takeIf { it in 1..100 } ?: return null
        return String.format(
            Locale(if (en) "en" else "pt", if (en) "US" else "BR"),
            "%.1f",
            s / 10.0,
        )
    }

    /** Rotulo de idioma: texto nao traduzido nunca entra calado. */
    fun languageSuffix(translated: Boolean, en: Boolean): String =
        if (translated) "" else if (en) " (in Portuguese)" else " (em inglês)"

    /**
     * Linhas do Resumo. [averageScore] null => sem veredito de nota;
     * contagens null => nao afirma quantidade; trechos ja vem limpos/
     * traduzidos do gateway, aqui so teto + rotulo.
     */
    fun lines(
        mediaTitle: String?,
        averageScore: Int?,
        reviewCount: Int?,
        threadCount: Int?,
        topReview: AiCommunityReview?,
        topThread: AiCommunityThread?,
        activityLine: String?,
        en: Boolean = false,
    ): List<String> {
        val out = mutableListOf<String>()
        scoreLabel(averageScore, en)?.let { nota ->
            out += if (en) {
                "★ $nota in the AniList community."
            } else {
                "★ $nota na comunidade do AniList."
            }
        }
        val counts = listOfNotNull(
            reviewCount?.takeIf { it > 0 }?.let {
                if (en) {
                    "$it of the most voted reviews"
                } else {
                    "$it das reviews mais votadas"
                }
            },
            threadCount?.takeIf { it > 0 }?.let {
                if (en) "$it forum topics" else "$it tópicos do fórum"
            },
        )
        if (counts.isNotEmpty()) {
            out += if (en) {
                "What I found: " + counts.joinToString(" and ") + "."
            } else {
                "O que achei: " + counts.joinToString(" e ") + "."
            }
        }
        topReview?.let { review ->
            val trecho = review.summary.trim().take(220)
            if (trecho.isNotBlank()) {
                val autor = review.userName
                    ?.takeIf { it.isNotBlank() }
                    ?.let { " — $it" }.orEmpty()
                val nota = scoreLabel(review.score, en)
                    ?.let {
                        if (en) ", score $it" else ", nota $it"
                    }.orEmpty()
                out += "“$trecho”$autor$nota" +
                    languageSuffix(review.translated, en)
            }
        }
        topThread?.let { thread ->
            val titulo = thread.title.trim().take(160)
            if (titulo.isNotBlank()) {
                val respostas = thread.replyCount
                    ?.takeIf { it >= 0 }
                    ?.let {
                        if (en) " — $it replies" else " — $it respostas"
                    }.orEmpty()
                out += (if (en) {
                    "Busy topic: “$titulo”"
                } else {
                    "Tópico movimentado: “$titulo”"
                }) + respostas + languageSuffix(thread.translated, en)
            }
        }
        activityLine?.trim()?.takeIf { it.isNotBlank() }?.let {
            out += it.take(220)
        }
        if (out.isEmpty()) {
            val nome = mediaTitle?.trim()?.takeIf { it.isNotBlank() }
            out += if (en) {
                "I found no public community data" +
                    (nome?.let { " about $it" } ?: "") +
                    " on AniList right now, so I will not make one up."
            } else {
                "Não achei dado público da comunidade" +
                    (nome?.let { " sobre $it" } ?: "") +
                    " no AniList agora, então não vou inventar."
            }
        }
        return out.take(5)
    }
}
