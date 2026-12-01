package com.reianix.reianix_local.ui.artwork

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.reianix.reianix_local.data.artwork.ReiAnixArtworkWorkPolicy
import kotlinx.coroutines.flow.collect

/** Report viewport membership/scroll transitions, never per-pixel state to UI. */
@Composable
internal fun ObserveCoverViewport(
    identity: Any,
    active: Boolean,
    scrolling: () -> Boolean,
    keys: () -> List<Any>,
) {
    val owner = remember(identity) { Any() }
    val latestScrolling = rememberUpdatedState(scrolling)
    val latestKeys = rememberUpdatedState(keys)
    LaunchedEffect(owner, active) {
        if (!active) return@LaunchedEffect
        try {
            snapshotFlow {
                val ids = latestKeys.value().mapNotNull { key ->
                    val text = key as? String ?: return@mapNotNull null
                    if (!text.startsWith("anime:")) return@mapNotNull null
                    text.removePrefix("anime:").toLongOrNull()?.takeIf { it > 0L }
                }.toSet()
                latestScrolling.value() to ids
            }.collect { (isScrolling, ids) ->
                ReiAnixArtworkWorkPolicy.updateViewport(owner, isScrolling, ids)
            }
        } finally {
            ReiAnixArtworkWorkPolicy.removeViewport(owner)
        }
    }
}
