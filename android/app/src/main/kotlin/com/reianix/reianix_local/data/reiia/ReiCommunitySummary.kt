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

    /**
     * frente3 pt-BR: em pt nao existe rotulo de idioma —
     * texto em ingles nao sai cru, vira resumo/abstencao
     * (displayTextPt/displayTitlePt). Rotulo so no en.
     */
    fun languageSuffix(translated: Boolean, en: Boolean): String =
        if (translated || !en) "" else " (in Portuguese)"

    /** Markup AniList/spoiler nunca sai cru na aba interna. */
    fun cleanMarkup(raw: String): String = raw
        .replace(Regex("""~!.*?!~""", RegexOption.DOT_MATCHES_ALL), " ")
        .replace(Regex("""\|\|.*?\|\|""", RegexOption.DOT_MATCHES_ALL), " ")
        .replace(Regex("""~!.*$""", RegexOption.DOT_MATCHES_ALL), " ")
        .replace(Regex("""\|\|.*$""", RegexOption.DOT_MATCHES_ALL), " ")
        .replace(
            Regex(
                """\b(?:img|youtube|webm|video)\d*\s*\([^)]*\)""",
                RegexOption.IGNORE_CASE,
            ),
            " ",
        ).replace(Regex("""!\[[^]]*]\([^)]*\)"""), " ")
        .replace(
            Regex(
                """\b(?:img\d*|youtube|webm|video)\s*\([^)]*$""",
                RegexOption.IGNORE_CASE,
            ),
            " ",
        ).replace(Regex("""\bimg\d+\b""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""\[(.*?)]\([^)]*\)"""), "$1")
        .replace(Regex("""https?://\S+"""), " ")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&apos;", "'").replace("&lt;", "<")
        .replace("&gt;", ">").replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace(Regex("""&#[0-9]+;|&#[xX][0-9a-fA-F]+;"""), " ")
        .replace(Regex("""&[a-zA-Z]+;"""), " ")
        .replace(
            Regex("""(?m)^\s{0,3}(?:#{1,6}|>|[-*+]|\d+[.)])\s+"""),
            " ",
        ).replace("~~~", " ").replace("~~", "")
        .replace("**", "").replace("__", "").replace("`", "")
        .replace(Regex("""\s+"""), " ")
        .trim()

    private fun norm(text: String): String =
        java.text.Normalizer.normalize(
            cleanMarkup(text).lowercase(),
            java.text.Normalizer.Form.NFD,
        ).replace(Regex("""\p{Mn}+"""), "")

    /**
     * Ingles de verdade (flag errada inclusa) ou original
     * sem marca de portugues. Original pt sem traducao
     * nao e ingles: nao some nem ganha rotulo.
     */
    fun looksEnglish(text: String, translated: Boolean): Boolean {
        val toks = norm(text).split(" ").filter { it.isNotBlank() }
        if (toks.isEmpty()) return false
        val enHits = toks.count {
            it in setOf(
                "the", "this", "that", "with", "without", "really",
                "about", "after", "before", "when", "where", "who",
                "what", "why", "how", "you", "your", "not", "never",
                "thanks", "please", "season", "episode", "discussion",
                "ending", "song", "opening", "music", "story",
                "characters", "character", "scene", "moment", "great",
                "good", "bad", "best", "worst", "beautiful", "perfect",
                "amazing", "loved", "love", "hate", "boring", "peak",
                "masterpiece", "finally", "just", "very", "much",
                "more", "and", "but", "because", "from", "into",
                "watch", "watched", "people", "everyone", "thanks",
            )
        }
        val ptHits = toks.count {
            it in setOf(
                "que", "como", "porque", "isso", "esse", "essa",
                "com", "sem", "muito", "bom", "ruim", "melhor",
                "temporada", "episodio", "discussao", "topico",
                "sobre", "depois", "antes", "quando", "onde",
                "quem", "voce", "nao", "nunca", "obrigado",
                "gostei", "lindo", "perfeito", "obra", "historia",
                "personagem", "cena", "momento", "foi", "achei",
                "acho", "pra", "para", "uma", "amei", "musica",
                "abertura", "final", "chorei", "encerramento",
            )
        }
        if (enHits >= 2 && enHits > ptHits) return true
        if (translated) return false
        return ptHits < 2
    }

    /** Resumo local pt-BR (temas/veredito), sem inventar. */
    fun resumoPt(
        text: String,
        score: Int? = null,
        sujeito: String? = null,
    ): String {
        val n = norm(text)
        val temas = mutableListOf<String>()
        fun tema(rotulo: String, vararg chaves: String) {
            if (chaves.any { it in n } && rotulo !in temas) {
                temas += rotulo
            }
        }
        tema("a música de encerramento", "ending song", "ending theme")
        tema("a abertura", "opening")
        tema("a trilha sonora", "soundtrack", "music")
        tema("o ritmo", "pacing", "rhythm")
        tema("a história", "story", "plot", "storytelling", "mystery")
        tema("os personagens", "characters", "character")
        tema("a animação", "animation", "visual", "art style")
        tema("o lado emocionante", "emotional", "cry", "tears", "sad")
        tema("o humor", "funny", "comedy", "laugh")
        tema("as lutas", "fight", "battle", "action")
        tema("o romance", "romance", "love story")
        val elogio = (score ?: 0) >= 80 || listOf(
            "masterpiece", "perfect", "amazing", "great", "best",
            "good", "loved", "beautiful", "excellent", "awesome",
            "peak", "enjoyed", "liked", "goated",
        ).any { it in n }
        val critica = (score != null && score < 60) || listOf(
            "boring", "worst", "terrible", "awful",
            "disappointing", "hate", "bad", "overrated", "mid",
            "meh", "trash",
        ).any { it in n }
        val veredito = when {
            elogio && !critica -> "elogia a obra"
            critica && !elogio -> "critica a obra"
            score != null && score >= 60 ->
                "acha a obra ok, sem empolgar tanto"
            else -> "fica no meio do caminho"
        }
        val destaque = temas.take(2)
        return "Resumindo em português: " +
            (sujeito?.let { "$it " } ?: "") + veredito +
            if (destaque.isEmpty()) "." else {
                ", destacando " + destaque.joinToString(" e ") + "."
            }
    }

    /** Titulo exibivel em pt; ingles vira generico honesto. */
    fun displayTitlePt(title: String, translated: Boolean): String =
        if (looksEnglish(title, translated)) {
            "Tópico no fórum do AniList — título não " +
                "traduzido, não colei cru"
        } else {
            cleanMarkup(title)
        }

    /**
     * Texto de terceiro em pt: traduzido/pt limpo; ingles
     * resumido (review/comentario/corpo) ou abstencao —
     * nunca cru, nunca rotulado.
     */
    fun displayTextPt(
        text: String,
        translated: Boolean,
        score: Int? = null,
        sujeito: String? = null,
    ): String {
        val clean = cleanMarkup(text)
        if (clean.isBlank()) return ""
        if (!looksEnglish(text, translated)) return clean
        return resumoPt(text, score, sujeito) +
            " Não colei o texto cru."
    }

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
            val trecho = if (en) {
                cleanMarkup(review.summary).take(220)
            } else {
                displayTextPt(
                    review.summary, review.translated,
                    review.score, "a review",
                )
            }
            if (trecho.isNotBlank()) {
                val autor = review.userName
                    ?.takeIf { it.isNotBlank() }
                    ?.let { " — $it" }.orEmpty()
                val nota = scoreLabel(review.score, en)
                    ?.let {
                        if (en) ", score $it" else ", nota $it"
                    }.orEmpty()
                out += (if (en) "“$trecho”" else trecho) +
                    autor + nota +
                    languageSuffix(review.translated, en)
            }
        }
        topThread?.let { thread ->
            val titulo = (if (en) {
                cleanMarkup(thread.title)
            } else {
                displayTitlePt(thread.title, thread.translated)
            }).take(160)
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
        activityLine?.let { cleanMarkup(it) }
            ?.takeIf { it.isNotBlank() }?.let {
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
