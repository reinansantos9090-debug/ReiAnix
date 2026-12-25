package com.reianix.reianix_local.ui.reiia

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import com.reianix.reianix_local.data.reiia.ReiIaHistoryWindow
import com.reianix.reianix_local.data.reiia.ReiLinkBox
import com.reianix.reianix_local.data.reiia.ReiLinkKind

/**
 * Caixinha da comunidade (frente 5/10, ordem 2026-12-24): tocar abre a
 * tela interna do ReiAnix; o link do AniList e so fallback. Arquivo
 * proprio e composable pequeno de proposito (anti-VerifyError: nada de
 * crescer MessageBubble). Sem capa real, sem imagem — nunca retangulo
 * preto nem capa de outro anime.
 */
@Composable
internal fun ReiLinkBoxCard(
    box: ReiLinkBox,
    onOpen: (ReiLinkBox) -> Unit,
) {
    val safe = ReiIaHistoryWindow.capLinkBoxes(listOf(box)).first()
    val internal = ReiIaHistoryWindow.isInternal(safe)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = reiLinkBoxLabel(safe, internal)
            }
            .clickable { onOpen(safe) },
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                safe.title,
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
            )
        }
    }
}

private fun reiLinkBoxLabel(box: ReiLinkBox, internal: Boolean): String {
    val what = when (box.kind) {
        ReiLinkKind.THREAD, ReiLinkKind.FORUM ->
            "tópico da comunidade do AniList"
        ReiLinkKind.REVIEW, ReiLinkKind.REVIEWS ->
            "review da comunidade do AniList"
        ReiLinkKind.ACTIVITY -> "atividade da comunidade do AniList"
        ReiLinkKind.EXTERNAL -> "link do AniList"
    }
    val where = if (internal) "dentro do ReiAnix" else "no AniList"
    val sub = box.subtitle?.takeIf { it.isNotBlank() }
        ?.let { ", $it" }.orEmpty()
    return "Abrir $what $where: ${box.title}$sub"
}
