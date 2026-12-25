package com.reianix.reianix_local.ui.reiia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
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
