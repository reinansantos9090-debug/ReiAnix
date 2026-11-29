package com.reianix.reianix_local.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationSettled
import com.reianix.reianix_local.ui.motion.LocalRetainedPosterVisibility

internal val retainedPrimaryRoutes = setOf(ReiAnixRoutes.HOME, ReiAnixRoutes.LIBRARY, ReiAnixRoutes.SEARCH)

/** Retain composition and scroll state. Visited panes inherit the host lifecycle
 * and all are measured; placement hides inactive input targets. Settings stays
 * in the original NavHost. */
@Composable
internal fun RetainedPrimaryTabs(
    activeRoute: String?,
    displayedRoute: String?,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit,
) {
    val visited = remember { mutableStateListOf<String>() }
    val route = displayedRoute?.takeIf { it in retainedPrimaryRoutes }
    val panes = if (route != null && route !in visited) visited.toList() + route else visited.toList()
    SideEffect { if (route != null && route !in visited) visited.add(route) }
    val saved = rememberSaveableStateHolder()
    Layout(modifier = modifier.fillMaxSize(), content = {
        panes.forEach { id ->
            key(id) {
                val active = id == activeRoute
                val models = remember {
                    object : ViewModelStoreOwner {
                        override val viewModelStore = ViewModelStore()
                    }
                }
                DisposableEffect(models) { onDispose { models.viewModelStore.clear() } }
                CompositionLocalProvider(
                    LocalViewModelStoreOwner provides models,
                    LocalReiAnixDestinationActive provides active,
                    LocalReiAnixDestinationSettled provides active,
                    LocalRetainedPosterVisibility provides active,
                ) {
                    saved.SaveableStateProvider(id) {
                        Box(Modifier.fillMaxSize()
                            .focusProperties { canFocus = active }
                            .then(if (active) Modifier else Modifier.clearAndSetSemantics {})) {
                            content(id)
                        }
                    }
                }
            }
        }
    }) { children, limits ->
        val measured = children.map { it.measure(limits) }
        val visible = measured.getOrNull(panes.indexOf(route))
        layout(visible?.width ?: limits.minWidth, visible?.height ?: limits.minHeight) {
            visible?.placeRelative(0, 0)
        }
    }
}
