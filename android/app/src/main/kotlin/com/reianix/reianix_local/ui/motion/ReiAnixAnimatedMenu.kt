package com.reianix.reianix_local.ui.motion

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalView

@Composable
internal fun ReiAnixAnimatedMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val parent = LocalView.current
    DisposableEffect(parent, expanded) {
        val blur = expanded && android.os.Build.VERSION.SDK_INT >= 31 && parent.isHardwareAccelerated
        if (blur && android.os.Build.VERSION.SDK_INT >= 31) {
            parent.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(4f, 4f, android.graphics.Shader.TileMode.CLAMP))
        }
        onDispose { if (blur && android.os.Build.VERSION.SDK_INT >= 31) parent.setRenderEffect(null) }
    }
    val reveal = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(expanded) {
        if (expanded && ReiAnixMotionPolicy.systemAnimationsEnabled()) {
            reveal.snapTo(.15f)
            reveal.animateTo(1f, reiAnixPrimaryTabMotionSpec())
        }
    }
    DropdownMenu(expanded, onDismissRequest, containerColor = containerColor,
        modifier = Modifier.drawWithContent {
            clipRect(bottom = size.height * reveal.value) { this@drawWithContent.drawContent() }
        }, content = content)
}
