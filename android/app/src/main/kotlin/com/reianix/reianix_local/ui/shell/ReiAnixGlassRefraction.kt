package com.reianix.reianix_local.ui.shell

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer

/** Optional edge refraction of the glass layer only. Text and icons stay sharp.
 * Shader is ours, and unsupported devices keep the existing Haze/fill path. */
@Composable
internal fun Modifier.reiAnixGlassRefraction(enabled: Boolean): Modifier {
    if (!enabled || Build.VERSION.SDK_INT < 33) return this
    return glassLayer33()
}

@RequiresApi(33)
@Composable
private fun Modifier.glassLayer33(): Modifier {
    val lens = remember { runCatching { GlassLens33() }.getOrNull() } ?: return this
    return graphicsLayer {
        if (size.width > 0f && size.height > 0f) {
            lens.resize(size.width, size.height)
            renderEffect = lens.effect
        }
    }
}

@RequiresApi(33)
private class GlassLens33 {
    private val shader = android.graphics.RuntimeShader("""
        uniform shader layer;
        uniform float2 extent;
        half4 main(float2 p) {
            float2 center = extent * 0.5;
            float radius = max(1.0, center.y);
            float2 q = p - center;
            float2 core = float2(clamp(q.x, -max(0.0, center.x-radius), max(0.0, center.x-radius)), 0.0);
            float2 normal = q-core;
            float d = length(normal);
            float rim = smoothstep(0.56, 0.98, d/radius);
            float2 bent = clamp(p - normal/max(1.0,d)*rim*rim*radius*0.09, float2(0.0), extent-float2(1.0));
            half4 base = layer.eval(bent);
            return base;
        }
    """.trimIndent())
    val effect = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "layer").asComposeRenderEffect()
    private var width = -1f
    private var height = -1f
    fun resize(w: Float, h: Float) {
        if (w == width && h == height) return
        width = w; height = h
        shader.setFloatUniform("extent", w, h)
    }
}
