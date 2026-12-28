package com.reianix.reianix_local.ui.reiia

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import com.reianix.reianix_local.data.artwork.validReiAnixArtworkHttpUrl
import com.reianix.reianix_local.data.reiia.AiAnimeCard
import java.io.File

/**
 * Capa do card do Rei com queda em cadeia: arquivo local -> extraLarge ->
 * large -> banner -> coverUrl legado. Icone so quando a cadeia inteira
 * esgota (ultimo caso) ou o card esta gone. Falha remota evicta so
 * aquela entrada do cache do Coil (autocorrecao pontual; nunca limpa o
 * cache inteiro nem dados do usuario). Arquivo que decodifica preto sem
 * erro nao e detectavel aqui: quem fecha esse caso e a validacao na
 * origem (gateway) + enrich do historico.
 */
@Composable
internal fun ReiCoverImage(card: AiAnimeCard, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val models = remember(card.coverPath, card.coverUrl, card.coverUrls, card.gone) {
        if (card.gone) {
            emptyList()
        } else {
            buildList<Any> {
                // Sem stat de disco na main (rolagem sem
                // trava): arquivo ausente/vazio cai no
                // onError do Coil e avanca a cadeia.
                card.coverPath?.takeIf { it.isNotBlank() }
                    ?.let { File(it) }
                    ?.let(::add)
                (card.coverUrls + listOfNotNull(card.coverUrl))
                    // Mata http:// de historico antigo sem derrubar os
                    // degraus seguintes.
                    .mapNotNull(::validReiAnixArtworkHttpUrl)
                    .distinct()
                    .forEach(::add)
            }
        }
    }
    // remember(models): trocar de card no LazyRow nao herda a falha do
    // card anterior; o indice so avanca, sem loop de onError.
    var index by remember(models) { mutableIntStateOf(0) }
    val model = models.getOrNull(index)
    if (model == null) {
        Icon(
            Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(model)
                .size(450, 648)
                .build(),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
            onError = {
                if (model is String) {
                    // Entrada ruim no cache nao pode prender a URL para
                    // sempre: evicta so ela; a proxima exibicao re-busca.
                    // Chave ausente (offline sem cache) e no-op.
                    runCatching {
                        val loader = SingletonImageLoader.get(context)
                        loader.memoryCache?.remove(MemoryCache.Key(model))
                        loader.diskCache?.remove(model)
                    }
                }
                index++
            },
        )
    }
}
