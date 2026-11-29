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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationSettled
import com.reianix.reianix_local.ui.motion.LocalRetainedPosterVisibility

internal val retainedPrimaryRoutes = setOf(ReiAnixRoutes.HOME, ReiAnixRoutes.LIBRARY, ReiAnixRoutes.SEARCH)

/**
 * The controller still owns route history and deep links; the visual roots own
 * their composition independently. Only the foreground root is measured and
 * placed. No offscreen precomposition of tabs that have never been opened.
 * Settings intentionally remains in its original NavHost.
 */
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
                val owner = rememberLifecycleOwner(maxLifecycle = if (active) Lifecycle.State.RESUMED else Lifecycle.State.CREATED)
                val models = remember {
                    object : ViewModelStoreOwner {
                        override val viewModelStore = ViewModelStore()
                    }
                }
                DisposableEffect(models) { onDispose { models.viewModelStore.clear() } }
                CompositionLocalProvider(
                    LocalLifecycleOwner provides owner,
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
        val index = panes.indexOf(route)
        val visible = children.getOrNull(index)?.measure(limits)
        val width = visible?.width ?: limits.minWidth
        val height = visible?.height ?: limits.minHeight
        layout(width, height) { visible?.placeRelative(0, 0) }
    }
}
