package com.reianix.reianix_local.ui.details

import android.text.Html
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.reianix.reianix_local.data.translation.ReiAnixOnDeviceTranslation
import com.reianix.reianix_local.ui.settings.ReiAnixAppLocales
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class OnDeviceSynopsis(val text: String, val translated: Boolean = false)

/** Only visible remote descriptions are translated. Manual descriptions remain intact. */
@Composable
internal fun rememberOnDeviceSynopsis(original: String?, persisted: String?): OnDeviceSynopsis? {
    val source = original?.trim()?.takeIf(String::isNotBlank)
    val fallback = persisted?.trim()?.takeIf(String::isNotBlank)
    if (source == null) return fallback?.let { OnDeviceSynopsis(it) }
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val language = remember(context, config) { ReiAnixAppLocales.selected(context) }
    var shown by remember(source, language) { mutableStateOf(OnDeviceSynopsis(source)) }
    LaunchedEffect(source, language) {
        val service = ReiAnixOnDeviceTranslation.from(context)
        val normalized = withContext(Dispatchers.IO) {
            Html.fromHtml(source, Html.FROM_HTML_MODE_LEGACY).toString().trim().ifBlank { source }
        }
        shown = OnDeviceSynopsis(normalized)
        while (true) {
            val result = try {
                service.translate(normalized, language)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } catch (_: LinkageError) {
                return@LaunchedEffect
            }
            if (result != null) {
                shown = OnDeviceSynopsis(result, result != normalized)
                break
            }
            delay(60_000L)
        }
    }
    return shown
}

@Composable
internal fun GoogleTranslationAttribution() {
    Text(
        text = "Powered by Google Translate",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}
