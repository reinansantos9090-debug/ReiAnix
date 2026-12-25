package com.reianix.reianix_local.ui.reiia

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.data.reiia.ReiMiniLmEngine
import com.reianix.reianix_local.data.reiia.ReiMisturaStatusKind
import com.reianix.reianix_local.data.reiia.ReiClfV2Status
import com.reianix.reianix_local.data.reiia.ReiClfV2Toggle
import com.reianix.reianix_local.data.reiia.ReiDestilacaoStatus
import com.reianix.reianix_local.data.reiia.ReiDestilacaoToggle
import com.reianix.reianix_local.data.reiia.ReiExperimentosToggle
import com.reianix.reianix_local.data.reiia.ReiKitsuToggle
import com.reianix.reianix_local.data.reiia.ReiProfessorGeminiToggle
import com.reianix.reianix_local.data.reiia.ReiIntentClassifier
import com.reianix.reianix_local.data.reiia.ReiMisturaToggle
import com.reianix.reianix_local.data.reiia.ReiTesteBus
import com.reianix.reianix_local.data.reiia.ReiTesteRequest
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToReiIaTeste

/**
 * Lado UI do modo teste do Rei, em composables pequenos de
 * proposito (anti-VerifyError): ReiIaRoute e o setContent do
 * host ja sao metodos enormes; coletar a fila e rodar efeitos
 * inline neles aumenta pressao de registradores e faz cada
 * mudanca da fila recompor a tela/raiz inteira. Aqui a coleta
 * fica confinada nestes dois composables e os call sites sao
 * de 1 chamada. Nenhum dos dois desenha nada: interface normal
 * identica, sem fila = sem efeito.
 */

/**
 * Pedido enfileirado (chave ja validada na MainActivity) abre a
 * conversa existente sozinho. Re-dispara ao trocar de rota se a
 * 1a tentativa foi cedo demais (grafo ainda montando). Player e
 * recuperacao nao sao interrompidos: a fila espera o usuario
 * sair dessas telas. Quem envia e o ReiTesteSender.
 */
@Composable
fun ReiTesteNavigator(
    navController: NavHostController,
    television: Boolean,
) {
    val queue by ReiTesteBus.queue.collectAsStateWithLifecycle()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    LaunchedEffect(queue.firstOrNull()?.id, route, television) {
        if (television || queue.isEmpty()) return@LaunchedEffect
        if (route == ReiAnixRoutes.PLAYER ||
            route == ReiAnixRoutes.RECOVERY
        ) {
            return@LaunchedEffect
        }
        runCatching { navController.navigateToReiIaTeste() }
    }
}

/**
 * Consome a fila um pedido por vez, so com a conversa carregada
 * (ready) e o Rei livre (!busy). Sessao nova sinaliza conversa
 * nova (a anterior e arquivada no historico); mesma sessao
 * continua, p/ testar contexto. Consome antes de entregar:
 * recomposicao nunca envia a mesma pergunta duas vezes.
 */
@Composable
fun ReiTesteSender(
    ready: Boolean,
    busy: Boolean,
    onAsk: (request: ReiTesteRequest, newSession: Boolean) -> Unit,
) {
    val queue by ReiTesteBus.queue.collectAsStateWithLifecycle()
    var lastSession by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(queue.firstOrNull()?.id, ready, busy) {
        val head = queue.firstOrNull() ?: return@LaunchedEffect
        if (!ready || busy) return@LaunchedEffect
        ReiTesteBus.consume(head.id)
        val newSession = head.session != lastSession
        if (newSession) lastSession = head.session
        onAsk(head, newSession)
    }
}

/**
 * Faixa fina liga/desliga da mistura, SO no build reiTest:
 * fora dele retorna sem desenhar nada (interface normal
 * identica, menu de 4 itens intacto em todo build). Fica
 * visivel abaixo do cabecalho de proposito: comparando
 * normal x mistura, o estado atual tem que estar na tela,
 * nao escondido num menu. Desligado = normal de hoje.
 */
@Composable
fun ReiMisturaToggleBar() {
    if (BuildConfig.BUILD_TYPE != "reiTest") return
    val ligada by ReiMisturaToggle.ligada.collectAsStateWithLifecycle()
    val status by ReiMisturaToggle.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(ligada) {
        if (ligada &&
            status.kind != ReiMisturaStatusKind.PRONTA
        ) {
            ReiMiniLmEngine(context.applicationContext)
                .prepare()
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    !ligada &&
                        status.kind ==
                        ReiMisturaStatusKind.PRONTA ->
                        "Mistura (teste): desligada — normal " +
                            "(modelo pronto guardado)"
                    !ligada ->
                        "Mistura (teste): desligada — normal " +
                            "(ligar baixa 23 MB)"
                    status.kind ==
                        ReiMisturaStatusKind.BAIXANDO ->
                        "Mistura (teste): baixando modelo " +
                            "23 MB… ${status.percent}%"
                    status.kind ==
                        ReiMisturaStatusKind.CONFERINDO ->
                        "Mistura (teste): conferindo modelo…"
                    status.kind ==
                        ReiMisturaStatusKind.ABRINDO ->
                        "Mistura (teste): abrindo modelo…"
                    status.kind ==
                        ReiMisturaStatusKind.PREPARANDO ->
                        "Mistura (teste): preparando modelo…"
                    status.kind ==
                        ReiMisturaStatusKind.PRONTA ->
                        "Mistura (teste): ligada e pronta"
                    status.kind ==
                        ReiMisturaStatusKind.ERRO ->
                        "Mistura (teste): erro — " +
                            "${status.message}. Desliga e liga " +
                            "pra tentar de novo; normal segue"
                    else ->
                        "Mistura (teste): preparando modelo…"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (ligada &&
                status.kind == ReiMisturaStatusKind.BAIXANDO
            ) {
                LinearProgressIndicator(
                    progress = { status.percent / 100f },
                    modifier = Modifier.fillMaxWidth()
                        .padding(top = 2.dp),
                )
            }
        }
        Switch(
            checked = ligada,
            onCheckedChange = { ReiMisturaToggle.definir(it) },
        )
    }
    val exp by ReiExperimentosToggle.ligado
        .collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (exp) {
                "Experimentos (teste): ligados — fuzzy " +
                    "forte + FTS5 + classificador solto"
            } else {
                "Experimentos (teste): desligados — normal"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = exp,
            onCheckedChange = {
                ReiExperimentosToggle.definir(it)
            },
        )
    }
    val kitsu by ReiKitsuToggle.ligado
        .collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (kitsu) {
                "Kitsu (teste): ligado — segunda fonte " +
                    "quando AniList falhar/vazio"
            } else {
                "Kitsu (teste): desligado — só AniList"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = kitsu,
            onCheckedChange = { ReiKitsuToggle.definir(it) },
        )
    }
    val clfV2 by ReiClfV2Toggle.ligado
        .collectAsStateWithLifecycle()
    val clfStatus by ReiClfV2Toggle.status
        .collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                !clfV2 &&
                    clfStatus == ReiClfV2Status.PRONTO ->
                    "Classificador 50MB (teste): " +
                        "desligado — atual 20MB " +
                        "(v2 pronto guardado)"
                !clfV2 ->
                    "Classificador 50MB (teste): " +
                        "desligado — atual 20MB"
                clfStatus == ReiClfV2Status.PRONTO ->
                    "Classificador 50MB (teste): " +
                        "ligado e pronto — corpus v2 51MB"
                clfStatus == ReiClfV2Status.ERRO ->
                    "Classificador 50MB (teste): erro — " +
                        "desliga e liga pra tentar de " +
                        "novo; atual segue"
                else ->
                    "Classificador 50MB (teste): " +
                        "preparando corpus v2 51MB…"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = clfV2,
            onCheckedChange = { valor ->
                ReiClfV2Toggle.definir(valor)
                if (valor) {
                    ReiIntentClassifier.initV2(
                        context.applicationContext,
                    )
                }
            },
        )
    }
    val dest by ReiDestilacaoToggle.ligado
        .collectAsStateWithLifecycle()
    val destStatus by ReiDestilacaoToggle.status
        .collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                !dest &&
                    destStatus ==
                    ReiDestilacaoStatus.PRONTO ->
                    "Destilação (teste): desligada — " +
                        "normal (aluno pronto guardado)"
                !dest ->
                    "Destilação (teste): desligada — normal"
                destStatus == ReiDestilacaoStatus.PRONTO ->
                    "Destilação (teste): ligada e pronta"
                destStatus == ReiDestilacaoStatus.ERRO ->
                    "Destilação (teste): erro — desliga " +
                        "e liga pra tentar de novo; " +
                        "normal segue"
                else ->
                    "Destilação (teste): preparando aluno…"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = dest,
            onCheckedChange = { valor ->
                ReiDestilacaoToggle.definir(valor)
                if (valor) {
                    ReiIntentClassifier.initDestilacao(
                        context.applicationContext,
                    )
                }
            },
        )
    }
    ReiProfessorGeminiBar()
}

/** Professor Gemini: chave so neste aparelho (prefs
 * privadas), campo mascarado, nunca exportada. */
@Composable
private fun ReiProfessorGeminiBar() {
    val context = LocalContext.current
    val ligado by ReiProfessorGeminiToggle.ligado
        .collectAsStateWithLifecycle()
    val status by ReiProfessorGeminiToggle.status
        .collectAsStateWithLifecycle()
    var chave by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences(
            "rei_professor_teste", android.content.Context.MODE_PRIVATE,
        )
        ReiProfessorGeminiToggle.chave =
            prefs.getString("chave", "").orEmpty()
        ReiProfessorGeminiToggle.persistirLicoes = { lista ->
            prefs.edit().putString(
                "licoes", lista.joinToString("\n"),
            ).apply()
        }
        ReiProfessorGeminiToggle.carregarLicoes(
            prefs.getString("licoes", "").orEmpty().lines(),
        )
    }
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (ligado) {
                "Professor Gemini (teste): ligado — $status"
            } else {
                "Professor Gemini (teste): desligado — local"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = ligado,
            onCheckedChange = {
                ReiProfessorGeminiToggle.definir(it)
                ReiProfessorGeminiToggle.definirStatus(
                    if (!it) "desligado"
                    else if (ReiProfessorGeminiToggle.chave
                            .isNotBlank()
                    ) "Gemini no controle neste aparelho"
                    else "cole a chave pra assumir",
                )
            },
        )
    }
    if (ligado) {
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = chave,
                onValueChange = { chave = it },
                label = { Text("Chave Gemini (só aqui)") },
                visualTransformation =
                    PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = {
                ReiProfessorGeminiToggle.chave = chave.trim()
                context.getSharedPreferences(
                    "rei_professor_teste",
                    android.content.Context.MODE_PRIVATE,
                ).edit().putString(
                    "chave", chave.trim(),
                ).apply()
                chave = ""
                ReiProfessorGeminiToggle.definirStatus(
                    "Gemini no controle, chave guardada",
                )
            }) { Text("Guardar") }
        }
        Button(
            onClick = {
                // Exporta TODAS as licoes acumuladas
                // (dedup) + diagnosticos; prefs guardam so
                // licoes, gravadas a cada registro.
                val licoes =
                    ReiProfessorGeminiToggle.exportarLicoes()
                val intent = android.content.Intent(
                    android.content.Intent.ACTION_SEND,
                ).setType("text/plain").putExtra(
                    android.content.Intent.EXTRA_TEXT,
                    licoes.ifBlank { "Sem lições ainda." },
                )
                context.startActivity(
                    android.content.Intent.createChooser(
                        intent, "Exportar lições do professor",
                    ),
                )
            },
            modifier = Modifier.padding(horizontal = 16.dp),
        ) { Text("Exportar lições") }
    }
}
