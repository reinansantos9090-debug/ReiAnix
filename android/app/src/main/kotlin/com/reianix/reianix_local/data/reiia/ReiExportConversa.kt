package com.reianix.reianix_local.data.reiia

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exportação da conversa do Rei (ideia do Reinan, 2026-12-25): arquivo
 * markdown completo com perguntas, respostas, cards e caixinhas, para
 * ele mandar para a Rem conferir tudo quando o retorno automático do
 * modo teste falhar. Formatador puro, sem Android: quem escreve o
 * arquivo e abre o compartilhamento é a tela.
 */
object ReiExportConversa {

    fun markdown(
        messages: List<ReiIaMessage>,
        build: Int,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("pt", "BR"))
        val sb = StringBuilder()
        sb.appendLine("# Conversa com o Rei — ReiAnix")
        sb.appendLine()
        sb.appendLine("- Exportado em: ${fmt.format(Date(exportedAtMs))}")
        sb.appendLine("- Build: $build")
        sb.appendLine("- Mensagens: ${messages.size}")
        sb.appendLine()
        if (messages.isEmpty()) {
            sb.appendLine("(conversa vazia)")
            return sb.toString()
        }
        messages.forEachIndexed { index, msg ->
            val who = if (msg.fromUser) "Você" else "Rei"
            sb.appendLine("## ${index + 1}. $who — ${fmt.format(Date(msg.createdAtMs))}")
            sb.appendLine()
            sb.appendLine(msg.text)
            msg.sourceLabel?.takeIf { it.isNotBlank() }?.let {
                sb.appendLine()
                sb.appendLine("- Fonte: $it")
            }
            msg.originLabel?.takeIf { it.isNotBlank() }?.let {
                sb.appendLine("- Origem: $it")
            }
            if (msg.cards.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("Cards:")
                msg.cards.forEach { card ->
                    val parts = mutableListOf(card.title)
                    card.year?.let { parts += it.toString() }
                    card.scoreLabel?.takeIf { it.isNotBlank() }?.let { parts += it }
                    card.episodesOrDetail?.let { parts += "$it episódios" }
                    if (card.genres.isNotEmpty()) parts += ReiExportFixB.generosPt(card.genres)
                    ReiExportFixB.cardLimpo(card).detail?.takeIf { it.isNotBlank() }?.let { parts += it }
                    card.aniListId?.let { parts += "AniList $it" }
                    sb.appendLine("- ${parts.joinToString(" · ")}")
                }
            }
            if (msg.linkBoxes.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("Caixinhas:")
                msg.linkBoxes.forEach { box ->
                    val parts = mutableListOf(box.title)
                    box.subtitle?.takeIf { it.isNotBlank() }?.let { parts += it }
                    box.mediaTitle?.takeIf { it.isNotBlank() }?.let { parts += it }
                    parts += ReiExportFixB.kindPt(box.kind)
                    sb.appendLine("- ${parts.joinToString(" · ")}")
                }
            }
            if (msg.chips.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("Sugestões: ${msg.chips.joinToString(" | ")}")
            }
            sb.appendLine()
        }
        return sb.toString()
    }

    fun fileName(exportedAtMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
        return "conversa-rei-${fmt.format(Date(exportedAtMs))}.md"
    }

    private fun esc(raw: String): String = raw
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;")

    /**
     * Exportação visual completa (complemento do Reinan, 2026-12-25):
     * HTML compartilhável com capa de cada card, título/ano/nota,
     * caixinhas com título e destino, chips e ordem/tamanho dos cards
     * (150x216dp na tela), para a Rem conferir se está igual à Nyx.
     */
    fun html(
        messages: List<ReiIaMessage>,
        build: Int,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("pt", "BR"))
        val sb = StringBuilder()
        sb.appendLine("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\">")
        sb.appendLine("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        sb.appendLine("<title>Conversa com o Rei — ReiAnix</title><style>")
        sb.appendLine("body{background:#000;color:#fff;font-family:sans-serif;margin:16px}")
        sb.appendLine(".user{background:#1d4ed8;border-radius:16px;padding:10px 14px;margin:12px 0 12px auto;max-width:85%;width:fit-content}")
        sb.appendLine(".rei{margin:12px 0;max-width:95%}")
        sb.appendLine(".meta{color:#9ca3af;font-size:12px}")
        sb.appendLine(".cards{display:flex;gap:12px;overflow-x:auto;padding:8px 0}")
        sb.appendLine(".card{flex:0 0 150px}.card img{width:150px;height:216px;object-fit:cover;border-radius:12px;background:#26262A}")
        sb.appendLine(".card .t{font-size:14px;margin-top:6px}.card .d{color:#9ca3af;font-size:12px}")
        sb.appendLine(".box{display:block;background:#26262A;color:#fff;border-radius:12px;padding:10px 14px;margin:8px 0;text-decoration:none}")
        sb.appendLine(".chip{display:inline-block;border:1px solid #4b5563;border-radius:999px;padding:4px 10px;margin:4px 4px 0 0;font-size:13px}")
        sb.appendLine("a{color:#93c5fd}</style></head><body>")
        sb.appendLine("<h1>Conversa com o Rei — ReiAnix</h1>")
        sb.appendLine("<p class=\"meta\">Exportado em ${fmt.format(Date(exportedAtMs))} · build $build · ${messages.size} mensagens · cards 150x216dp</p>")
        if (messages.isEmpty()) sb.appendLine("<p>(conversa vazia)</p>")
        messages.forEachIndexed { index, msg ->
            val who = if (msg.fromUser) "Você" else "Rei"
            val cls = if (msg.fromUser) "user" else "rei"
            sb.appendLine("<div class=\"$cls\">")
            sb.appendLine("<div class=\"meta\">${index + 1}. $who — ${fmt.format(Date(msg.createdAtMs))}</div>")
            sb.appendLine("<p>${esc(msg.text).replace("\n", "<br>")}</p>")
            msg.sourceLabel?.takeIf { it.isNotBlank() }?.let {
                sb.appendLine("<div class=\"meta\">Fonte: ${esc(it)}</div>")
            }
            msg.originLabel?.takeIf { it.isNotBlank() }?.let {
                sb.appendLine("<div class=\"meta\">Origem: ${esc(it)}</div>")
            }
            if (msg.cards.isNotEmpty()) {
                sb.appendLine("<div class=\"cards\">")
                msg.cards.forEach { card ->
                    val cover = card.coverUrls.firstOrNull() ?: card.coverUrl
                    sb.appendLine("<div class=\"card\">")
                    if (!cover.isNullOrBlank()) {
                        sb.appendLine("<img src=\"${esc(cover)}\" alt=\"Capa de ${esc(card.title)}\">")
                    } else if (!card.coverPath.isNullOrBlank()) {
                        sb.appendLine("<div class=\"meta\">Capa local: ${esc((card.coverPath ?: "").substringAfterLast('/'))}</div>")
                    }
                    val detail = listOfNotNull(
                        card.year?.toString(),
                        card.scoreLabel?.takeIf { it.isNotBlank() },
                        card.episodesOrDetail?.let { "$it episódios" },
                        card.genres.takeIf { it.isNotEmpty() }?.let { ReiExportFixB.generosPt(it) },
                        ReiExportFixB.cardLimpo(card).detail?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    sb.appendLine("<div class=\"t\">${esc(card.title)}</div>")
                    if (detail.isNotBlank()) sb.appendLine("<div class=\"d\">${esc(detail)}</div>")
                    card.aniListId?.let {
                        sb.appendLine("<div class=\"d\"><a href=\"https://anilist.co/anime/$it\">AniList $it</a></div>")
                    }
                    sb.appendLine("</div>")
                }
                sb.appendLine("</div>")
            }
            msg.linkBoxes.forEach { box ->
                val cover = box.coverUrl
                sb.appendLine("<a class=\"box\" href=\"${esc(box.url)}\">")
                if (!cover.isNullOrBlank()) {
                    sb.appendLine("<img src=\"${esc(cover)}\" alt=\"\" style=\"width:56px;height:80px;object-fit:cover;border-radius:8px;vertical-align:middle\"> ")
                }
                sb.appendLine("${esc(box.title)}")
                val sub = listOfNotNull(
                    box.subtitle?.takeIf { it.isNotBlank() },
                    box.mediaTitle?.takeIf { it.isNotBlank() },
                    box.scoreLabel?.takeIf { it.isNotBlank() },
                    ReiExportFixB.kindPt(box.kind),
                ).joinToString(" · ")
                sb.appendLine("<div class=\"meta\">${esc(sub)}<br>${esc(box.url)}</div></a>")
            }
            msg.chips.forEach { chip ->
                sb.appendLine("<span class=\"chip\">${esc(chip)}</span>")
            }
            sb.appendLine("</div>")
        }
        sb.appendLine("</body></html>")
        return sb.toString()
    }

    fun fileNameHtml(exportedAtMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
        return "conversa-rei-${fmt.format(Date(exportedAtMs))}.html"
    }
}
