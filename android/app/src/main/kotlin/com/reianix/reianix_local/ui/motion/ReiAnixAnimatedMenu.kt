package com.reianix.reianix_local.ui.motion

import android.os.Build
import android.view.View
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

/** Share ownership of the optional blur so overlapping menus cannot clear
 * each other's effect, and never keep it installed on an inactive screen. */
private object MenuBackdrop {
    private val users = java.util.WeakHashMap<View, Int>()
    fun acquire(view: View, radius: Float) {
        if (Build.VERSION.SDK_INT < 31) return
        val count = users[view] ?: 0
        if (count == 0) view.setRenderEffect(
            android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP)
        )
        users[view] = count + 1
    }
    fun release(view: View) {
        if (Build.VERSION.SDK_INT < 31) return
        val count = users[view] ?: return
        if (count <= 1) {
            users.remove(view)
            view.setRenderEffect(null)
        } else users[view] = count - 1
    }
}

@Composable
internal fun ReiAnixAnimatedMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val parent = LocalView.current
    val active = LocalReiAnixDestinationActive.current
    val motion = ReiAnixMotionPolicy.systemAnimationsEnabled()
    val radius = with(LocalDensity.current) { 6.dp.toPx() }
    DisposableEffect(parent, expanded, active, radius) {
        val blur = expanded && active && Build.VERSION.SDK_INT >= 31 && parent.isHardwareAccelerated
        if (blur) MenuBackdrop.acquire(parent, radius)
        onDispose { if (blur) MenuBackdrop.release(parent) }
    }
    val reveal = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(expanded, motion) {
        if (expanded && motion) {
            reveal.snapTo(.82f)
            reveal.animateTo(1f, androidx.compose.animation.core.tween(
                ReiAnixMotionTokens.FAST, easing = ReiAnixMotionTokens.standard))
        } else reveal.snapTo(1f)
    }
    DropdownMenu(expanded, onDismissRequest, containerColor = containerColor,
        modifier = Modifier.graphicsLayer {
            alpha = reveal.value
            translationY = (1f - reveal.value) * 8.dp.toPx()
        }, content = content)
}
