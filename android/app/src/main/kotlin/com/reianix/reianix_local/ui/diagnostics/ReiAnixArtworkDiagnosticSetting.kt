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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.reianix.reianix_local.data.artwork.ArtworkDiagnosticMode
import com.reianix.reianix_local.data.artwork.ReiAnixArtworkDiagnostic
import com.reianix.reianix_local.ui.settings.ReiAnixSettingsRow

@Composable
internal fun ReiAnixArtworkDiagnosticSetting() {
    val mode by ReiAnixArtworkDiagnostic.mode.collectAsState()
    var open by remember { mutableStateOf(false) }
    ReiAnixSettingsRow(
        icon = Icons.Filled.BugReport,
        title = "Diagnóstico de capas",
        description = mode.label,
        onClick = { open = true },
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Diagnóstico de capas") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "Espere os carregamentos anteriores terminarem. Escolha um modo, limpe o cache de capas pela opção existente e volte à Biblioteca. Compare FPS, CPU, GPU e tempo das capas. Reiniciar o processo restaura A.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    ArtworkDiagnosticMode.values().forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = mode == option,
                                role = Role.RadioButton,
                                onClick = {
                                    ReiAnixArtworkDiagnostic.select(option)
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
