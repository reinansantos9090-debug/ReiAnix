package com.reianix.reianix_local.ui.details

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.anilist.ReiAnixTmdbSynopsis
import com.reianix.reianix_local.data.translation.ReiAnixOnDeviceTranslation
import com.reianix.reianix_local.ui.settings.ReiAnixAppLocales
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class LocalizedSynopsis(val text: String, val google: Boolean = false)

private suspend fun <T> optional(block: suspend () -> T?): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
} catch (_: LinkageError) {
    null
}

/** Visible anime only; no player, subtitle, SQLite or artwork updates. */
@Composable
internal fun rememberLocalizedSynopsis(original: String?, persisted: String?, anilistId: Int?): LocalizedSynopsis? {
    val source = original?.trim()?.takeIf(String::isNotBlank)
    val fallback = persisted?.trim()?.takeIf(String::isNotBlank)
    if (source == null) return fallback?.let { LocalizedSynopsis(it) }
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val target = remember(context, configuration) { ReiAnixAppLocales.selected(context) }
    val localizer = remember(context) {
        ReiAnixAppDependencies.existingOrNull(context)?.synopsisLocalizer
    } ?: return LocalizedSynopsis(fallback ?: source)
    var shown by remember(source, fallback, target, anilistId) { mutableStateOf(LocalizedSynopsis(source)) }

    LaunchedEffect(localizer, source, fallback, target, anilistId) {
        val normalized = withContext(Dispatchers.IO) { localizer.normalizeDescription(source).ifBlank { source } }
        val device = ReiAnixOnDeviceTranslation.from(context)
        val tmdb = ReiAnixTmdbSynopsis(context)
        val heuristic = withContext(Dispatchers.IO) { localizer.detectDescriptionLanguage(normalized).first }
        // Existing valid Portuguese cache is used even while the language detector loads.
        if (target == "pt-BR" && fallback != null) {
            val valid = withContext(Dispatchers.IO) {
                localizer.isPtBrDescription(fallback) &&
                    localizer.isValidTranslation(normalized, fallback)
            }
            if (valid) {
                shown = LocalizedSynopsis(fallback)
                return@LaunchedEffect
            }
        }
        val sourceLanguage = withTimeoutOrNull(1500L) { optional { device.identify(normalized) } }
            ?: heuristic.takeUnless { it == "unknown" } ?: "en"
        val sourceBase = sourceLanguage.substringBefore('-')
        val targetBase = target.substringBefore('-')
        if (sourceBase == targetBase || (targetBase == "nb" && sourceBase == "no") ||
            (targetBase == "fil" && sourceBase == "tl")) {
            shown = LocalizedSynopsis(normalized)
            return@LaunchedEffect
        }
        val cached = optional { localizer.getCachedDescription(normalized, target, sourceLanguage) }
        if (!cached.isNullOrBlank()) {
            shown = LocalizedSynopsis(cached)
            return@LaunchedEffect
        }
        shown = LocalizedSynopsis(normalized)
        val catalog = withTimeoutOrNull(3500L) { optional { tmdb.fetch(anilistId, target) } }
        if (!catalog.isNullOrBlank()) {
            shown = LocalizedSynopsis(catalog)
            return@LaunchedEffect
        }
        while (true) {
            val result = coroutineScope {
                val google = async {
                    withTimeoutOrNull(120_000L) {
                        optional { device.translate(normalized, target, sourceLanguage) }
                            ?.takeIf { withContext(Dispatchers.IO) { localizer.isValidTranslation(normalized, it) } }
                            ?.let { LocalizedSynopsis(it, google = true) }
                    }
                }
                // Prefer the offline model; race the fallback only if necessary.
                val immediate = withTimeoutOrNull(6_000L) { google.await() }
                if (immediate != null) return@coroutineScope immediate
                val remote = async {
                    optional { localizer.localize(normalized, target, sourceLanguage) }
                        ?.takeIf { withContext(Dispatchers.IO) { localizer.isValidTranslation(normalized, it) } }
                        ?.let { LocalizedSynopsis(it) }
                }
                val first = select<LocalizedSynopsis?> {
                    google.onAwait { it ?: remote.await() }
                    remote.onAwait { it ?: google.await() }
                }
                google.cancel()
                remote.cancel()
                first
            }
            if (result != null) {
                shown = result
                break
            }
            // MyMemory continues to enforce its persisted quota and server pause.
            delay(45_000L)
        }
    }
    return shown
}

@Composable
internal fun SynopsisGoogleAttribution() {
    Image(
        painter = painterResource(R.drawable.synopsis_google_attribution),
        contentDescription = "Translated by Google",
        modifier = Modifier.padding(top = 4.dp)
            .width(122.dp).height(16.dp).background(Color.White),
    )
}
