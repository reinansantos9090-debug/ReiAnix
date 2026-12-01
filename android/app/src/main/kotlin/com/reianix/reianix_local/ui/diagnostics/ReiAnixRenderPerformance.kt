package com.reianix.reianix_local.ui.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.reianix.reianix_local.ui.settings.ReiAnixSettingsRow

internal enum class AnimeCardRenderStyle { ORIGINAL, LIGHT, FLAT }
internal val LocalAnimeCardRenderStyle = staticCompositionLocalOf { AnimeCardRenderStyle.ORIGINAL }

internal enum class RenderPerformanceMode(val label: String, val description: String) {
    GLASS("Vidro (padrão)", "Cards leves e barra flutuante com refração, brilho e animações elásticas."),
    LIGHT("Otimizado sem vidro", "Cards leves com um recorte arredondado e barra leve."),
    ORIGINAL("Original", "Referência da main: cards e barra anteriores."),
    FLAT_CARDS("Otimizado sem recortes", "Cards sem recortes decorativos, com barra leve."),
    NO_BAR_HOME("Cards sem efeitos + sem barra (Início)", "Comparação C + E na Home, com imagens reais."),
    NO_BAR_LIBRARY("Cards sem efeitos + sem barra (Biblioteca)", "Comparação C + E na Biblioteca, com imagens reais."),
}

/** Temporary session comparison; never changes persistent user settings. */
internal object ReiAnixRenderPerformance {
    // Enable temporarily in development builds to restore the comparison tool.
    const val COMPARISON_ENABLED = false

    var mode by mutableStateOf(RenderPerformanceMode.GLASS)
        private set

    fun select(value: RenderPerformanceMode) {
        mode = if (COMPARISON_ENABLED) value else RenderPerformanceMode.GLASS
    }
}

@Composable
internal fun ReiAnixRenderPerformanceSetting() {
    if (!ReiAnixRenderPerformance.COMPARISON_ENABLED) return
    val mode = ReiAnixRenderPerformance.mode
    var open by remember { mutableStateOf(false) }
    ReiAnixSettingsRow(
        icon = Icons.Filled.BugReport,
        title = "Comparar renderização",
        description = mode.label,
        onClick = { open = true },
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Comparar renderização") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "Compare Início e Biblioteca com o HWUI. Os modos sem barra afetam apenas a tela indicada; " +
                            "Voltar do Android restaura o modo otimizado. Reiniciar o processo também restaura o padrão.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    RenderPerformanceMode.values().forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = mode == option,
                                role = Role.RadioButton,
                                onClick = {
                                    ReiAnixRenderPerformance.select(option)
                                    open = false
                                },
                            ).padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(selected = mode == option, onClick = null)
                            Column {
                                Text(option.label, style = MaterialTheme.typography.bodyMedium)
                                Text(option.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text("Fechar") }
            },
        )
    }
}
