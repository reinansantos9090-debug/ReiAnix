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
                    if (card.genres.isNotEmpty()) parts += card.genres.joinToString(", ")
                    card.detail?.takeIf { it.isNotBlank() }?.let { parts += it }
                    card.aniListId?.let { parts += "AniList $it" }
                    sb.appendLine("- ${parts.joinToString(" · ")}")
                }
            }
            if (msg.linkBoxes.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("Caixinhas:")
                msg.linkBoxes.forEach { box ->
                    val parts = mutableListOf(box.title)
                    box.subtitle.takeIf { it.isNotBlank() }?.let { parts += it }
                    box.mediaTitle?.takeIf { it.isNotBlank() }?.let { parts += it }
                    parts += box.kind.name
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
}
