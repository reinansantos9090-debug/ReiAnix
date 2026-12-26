package com.reianix.reianix_local.ui.reiia

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reianix.reianix_local.data.reiia.AiAnimeCard
import com.reianix.reianix_local.data.reiia.ReiIaHistoryWindow
import com.reianix.reianix_local.data.reiia.ReiLinkBox
import com.reianix.reianix_local.data.reiia.ReiLinkKind

/**
 * Caixinha pequena estilo Nyx (ordem 2026-12-25): na conversa vai so o
 * chip com titulo + seta, sem capa grande e sem texto embaixo. Tocar
 * abre so o item pedido (detalhes daquele anime ou so aquele
 * topico/review/atividade na tela interna); nada abre sozinho e o
 * AniList e so fallback do EXTERNAL. O titulo visivel e sempre pt-BR:
 * titulo de terceiro em ingles nao vai cru pro chip (ultima defesa,
 * vale tambem pra historico antigo) — vira titulo generico em pt ou
 * "Discussao do episodio N". Nome proprio de anime fica como esta.
 * Arquivo proprio e composables pequenos de proposito
 * (anti-VerifyError: nada de crescer MessageBubble nem o Brain).
 */
@Composable
private fun ReiSmallChip(
    title: String,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable { onClick() },
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                fontFamily = FontFamily.SansSerif,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Chip de anime da conversa: titulo + seta, sem capa. */
@Composable
internal fun ReiTitleChip(
    card: AiAnimeCard,
    onOpen: (AiAnimeCard) -> Unit,
) {
    ReiSmallChip(
        title = card.title,
        label = reiTitleChipLabel(card.title, card.year, card.scoreLabel),
    ) { onOpen(card) }
}

/** Rotulo do chip de anime (puro, testavel): titulo + ano/nota se houver. */
internal fun reiTitleChipLabel(
    title: String,
    year: Int?,
    scoreLabel: String?,
): String {
    val meta = listOfNotNull(
        year?.toString(),
        scoreLabel?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    return if (meta.isBlank()) {
        "Abrir só os detalhes deste anime: $title"
    } else {
        "Abrir só os detalhes deste anime: $title, $meta"
    }
}

/**
 * Caixinha da comunidade: tocar abre so aquele item na tela interna do
 * ReiAnix; o link do AniList e so fallback. Mesmo chip pequeno do
 * anime: titulo pt-BR + seta, sem capa e sem linha "Abrir aqui/no
 * AniList" (a promessa "so este" fica no rotulo de acessibilidade).
 */
@Composable
internal fun ReiLinkBoxCard(
    box: ReiLinkBox,
    onOpen: (ReiLinkBox) -> Unit,
) {
    val safe = ReiIaHistoryWindow.capLinkBoxes(listOf(box)).first()
    val internal = ReiIaHistoryWindow.isInternal(safe)
    ReiSmallChip(
        title = reiChipTitlePt(safe),
        label = reiLinkBoxLabel(safe, internal),
    ) { onOpen(safe) }
}

/** Titulo generico pt-BR por tipo, quando o titulo real nao pode ir cru. */
internal fun reiChipGenericTitlePt(kind: ReiLinkKind): String = when (kind) {
    ReiLinkKind.THREAD -> "Tópico da comunidade do AniList"
    ReiLinkKind.FORUM -> "Tópicos da comunidade do AniList"
    ReiLinkKind.REVIEW -> "Review da comunidade do AniList"
    ReiLinkKind.REVIEWS -> "Reviews da comunidade do AniList"
    ReiLinkKind.ACTIVITY -> "Atividade da comunidade do AniList"
    ReiLinkKind.EXTERNAL -> "Abrir no AniList"
}

private val reiChipLangMarker = Regex(
    """\s*\((em inglês|in english|em português|in portuguese)\)\s*$""",
    RegexOption.IGNORE_CASE,
)
private val reiChipEpisodeDiscussion = Regex(
    """(?i)^episode\s+(\d+)\s+discussion$""",
)
private val reiChipEpisodeOnly = Regex("""(?i)^episode\s+(\d+)$""")

private val reiChipPtWords = setOf(
    "de", "do", "da", "dos", "das", "que", "com", "para", "pra", "não",
    "nao", "uma", "um", "os", "as", "no", "na", "nos", "nas", "episódio",
    "episodio", "discussão", "discussao", "tópico", "topico", "sobre",
    "muito", "mais", "esse", "essa", "este", "esta", "foi", "é", "e",
)
private val reiChipEnWords = setOf(
    "the", "of", "and", "is", "are", "was", "were", "with", "for",
    "this", "that", "what", "why", "how", "when", "discussion",
    "episode", "thread", "thoughts", "about", "your", "you", "best",
    "worst", "underrated", "overrated", "ending", "season",
)

/**
 * Texto de terceiro parece ingles cru? Conservador de proposito:
 * nome proprio sozinho (sem palavra de ligacao) passa; titulo pt com
 * qualquer marcador pt passa; so reprova com 2+ marcadores ingleses
 * e nenhum pt. A traducao de verdade e do Brain (frente pt-BR);
 * aqui e so a ultima defesa do chip, inclusive historico antigo.
 */
internal fun reiChipLooksEnglish(text: String): Boolean {
    val words = text.lowercase()
        .split(Regex("""[^a-zà-ÿ']+"""))
        .filter { it.isNotBlank() }
    if (words.any { it in reiChipPtWords }) return false
    return words.count { it in reiChipEnWords } >= 2
}

/**
 * Titulo visivel do chip, sempre pt-BR (puro, testavel): tira o
 * rotulo de idioma, converte "Episode N Discussion", e titulo de
 * terceiro em ingles vira o generico pt do tipo — nunca cru, nunca
 * "(em inglês)" no chip.
 */
internal fun reiChipTitlePt(box: ReiLinkBox): String {
    val raw = box.title.trim()
    val hadMarker = reiChipLangMarker.containsMatchIn(raw)
    val clean = raw.replace(reiChipLangMarker, "").trim()
    reiChipEpisodeDiscussion.matchEntire(clean)?.let {
        return "Discussão do episódio ${it.groupValues[1]}"
    }
    reiChipEpisodeOnly.matchEntire(clean)?.let {
        return "Episódio ${it.groupValues[1]}"
    }
    if (clean.isBlank() || hadMarker || reiChipLooksEnglish(clean)) {
        return reiChipGenericTitlePt(box.kind)
    }
    return clean
}

/**
 * Rotulo de acessibilidade (puro, testavel): promete so o item
 * pedido, no lugar certo, com o mesmo titulo pt do chip. Subtitulo
 * so entra se nao for ingles cru; EXTERNAL e honesto (sai pro
 * AniList), nunca promete tela interna que nao vai abrir.
 */
internal fun reiLinkBoxLabel(box: ReiLinkBox, internal: Boolean): String {
    val title = reiChipTitlePt(box)
    val sub = box.subtitle?.trim()?.takeIf { it.isNotBlank() }
        ?.replace(reiChipLangMarker, "")?.trim()
        ?.takeIf { it.isNotBlank() && !reiChipLooksEnglish(it) }
        ?.let { ", $it" }.orEmpty()
    if (!internal || box.kind == ReiLinkKind.EXTERNAL) {
        return "Abrir no AniList: $title$sub"
    }
    val what = when (box.kind) {
        ReiLinkKind.THREAD -> "só este tópico"
        ReiLinkKind.FORUM -> "só os tópicos pedidos"
        ReiLinkKind.REVIEW -> "só esta review"
        ReiLinkKind.REVIEWS -> "só as reviews pedidas"
        ReiLinkKind.ACTIVITY -> "só esta atividade"
        ReiLinkKind.EXTERNAL -> "este link"
    }
    return "Abrir $what aqui no ReiAnix: $title$sub"
}
