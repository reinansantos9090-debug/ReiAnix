package com.reianix.reianix_local.ui.reiia

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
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
        shape = RoundedCornerShape(16.dp),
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
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            var coverFailed by remember(safe.coverUrl) {
                mutableStateOf(false)
            }
            safe.coverUrl?.takeIf { !coverFailed }?.let { cover ->
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    modifier = Modifier
                        .size(width = 44.dp, height = 64.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop,
                    onError = { coverFailed = true },
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    safe.title,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                safe.subtitle?.let {
                    Text(
                        it,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    if (internal) {
                        "Abrir aqui no ReiAnix"
                    } else {
                        "Abrir no AniList"
                    },
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
