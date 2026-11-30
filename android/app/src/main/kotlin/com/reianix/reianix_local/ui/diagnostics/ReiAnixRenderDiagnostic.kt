package com.reianix.reianix_local.ui.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.settings.ReiAnixSettingsRow

/** Temporary manual rendering controls; no persistent settings or data changes. */
enum class RenderDiagnosticMode(val label: String) {
    A("A — Normal"),
    B("B — Sem imagens"),
    C("C — Sem efeitos dos cards"),
    D("D — Sem desfoque da barra"),
    E("E — Sem barra inferior"),
    F("F — Sem efeitos de fundo"),
    G("G — Tudo desativado");

    val hideImages: Boolean get() = this == B || this == G
    val hideCardEffects: Boolean get() = this == C || this == G
    val hideBlur: Boolean get() = this == D || hideNavigation
    val hideNavigation: Boolean get() = this == E || this == G
    val hideBackgroundEffects: Boolean get() = this == F || this == G
}

internal val LocalRenderDiagnosticMode = staticCompositionLocalOf { RenderDiagnosticMode.A }

internal data class RenderDiagnosticSelection(
    val mode: RenderDiagnosticMode = RenderDiagnosticMode.A,
    val target: String? = null,
)

/** Session-only. Hidden-bar modes target one tab so the other remains navigable. */
internal object ReiAnixRenderDiagnostic {
    var selection by mutableStateOf(RenderDiagnosticSelection())
        private set

    fun select(mode: RenderDiagnosticMode, target: String? = null) {
        require(!mode.hideNavigation || target == ReiAnixRoutes.HOME || target == ReiAnixRoutes.LIBRARY)
        selection = RenderDiagnosticSelection(mode, target)
    }

    fun reset() = select(RenderDiagnosticMode.A)

    fun activeFor(route: String?): RenderDiagnosticMode {
        val current = selection
        if (route != ReiAnixRoutes.HOME && route != ReiAnixRoutes.LIBRARY) return RenderDiagnosticMode.A
        if (current.mode.hideNavigation && current.target != route) return RenderDiagnosticMode.A
        return current.mode
    }
}

@Composable
internal fun ReiAnixRenderDiagnosticSetting() {
    val selection = ReiAnixRenderDiagnostic.selection
    val targetLabel = when (selection.target) {
        ReiAnixRoutes.HOME -> " · Início"
        ReiAnixRoutes.LIBRARY -> " · Biblioteca"
        else -> ""
    }
    var open by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<RenderDiagnosticMode?>(null) }
    ReiAnixSettingsRow(
        icon = Icons.Filled.BugReport,
        title = "Diagnóstico de renderização",
        description = selection.mode.label + targetLabel,
        onClick = { pending = null; open = true },
    )
    if (open) {
        val hiddenMode = pending
        AlertDialog(
            onDismissRequest = { open = false; pending = null },
            title = { Text(if (hiddenMode == null) "Modo de diagnóstico" else "Escolha a tela") },
            text = {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (hiddenMode == null) {
                        Text(
                            "Apenas Início e Biblioteca. O modo A restaura o original. " +
                                "E e G ocultam a barra; use Voltar do Android para restaurar A. " +
                                "Fechar o processo também restaura A.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        RenderDiagnosticMode.values().forEach { mode ->
                            DiagnosticChoice(
                                label = mode.label,
                                selected = selection.mode == mode,
                                onClick = {
                                    if (mode.hideNavigation) {
                                        pending = mode
                                    } else {
                                        ReiAnixRenderDiagnostic.select(mode)
                                        open = false
                                    }
                                },
                            )
                        }
                    } else {
                        Text(
                            "Abra a tela escolhida pela navegação normal. Para sair do teste, use Voltar do Android.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        DiagnosticChoice("Início", false) {
                            ReiAnixRenderDiagnostic.select(hiddenMode, ReiAnixRoutes.HOME)
                            open = false
                            pending = null
                        }
                        DiagnosticChoice("Biblioteca", false) {
                            ReiAnixRenderDiagnostic.select(hiddenMode, ReiAnixRoutes.LIBRARY)
                            open = false
                            pending = null
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false; pending = null }) { Text("Fechar") }
            },
        )
    }
}

@Composable
private fun DiagnosticChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
