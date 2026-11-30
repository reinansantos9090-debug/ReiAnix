package com.reianix.reianix_local.ui.shell

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Dedicated capsule glass. Android 13+ can render a narrow refracted rim;
 * older devices use the same Haze backdrop with a cached, drawn rim.
 * The shader is an original ReiAnix implementation, not imported code.
 */
@Composable
internal fun ReiAnixGlassSurface(
    modifier: Modifier,
    backdrop: HazeState?,
    surface: Color,
    rim: Color,
) {
    if (Build.VERSION.SDK_INT >= 33 && backdrop != null) {
        val shader = remember { createGlassShader() }
        if (shader != null) {
            RefractedSurface(modifier, backdrop, surface, shader)
            return
        }
    }
    Box(
        modifier
            .then(if (backdrop != null) Modifier.reiAnixGlassBackdrop(backdrop, surface) else Modifier)
            .drawWithCache {
                val fill = surface.copy(alpha = if (backdrop == null) .82f else .55f)
                val outline = Brush.verticalGradient(listOf(rim.copy(alpha = .27f), rim.copy(alpha = .02f)))
                val stroke = .75.dp.toPx()
                val bounds = Size((size.width - stroke).coerceAtLeast(0f), (size.height - stroke).coerceAtLeast(0f))
                val radius = CornerRadius(bounds.height / 2f)
                onDrawBehind {
                    drawRect(fill)
                    if (bounds.width > 0f && bounds.height > 0f) {
                        drawRoundRect(
                            brush = outline,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = bounds,
                            cornerRadius = radius,
                            style = Stroke(stroke),
                        )
                    }
                }
            },
    )
}

private fun Modifier.reiAnixGlassBackdrop(state: HazeState, color: Color): Modifier =
    hazeEffect(state = state) {
        blurRadius = 24.dp
        backgroundColor = color
        tints = listOf(HazeTint(Color.Transparent))
        noiseFactor = 0f
    }

@RequiresApi(33)
private fun createGlassShader(): RuntimeShader? =
    runCatching { RuntimeShader(CapsuleRefraction) }.getOrNull()

@RequiresApi(33)
@Composable
private fun RefractedSurface(
    modifier: Modifier,
    backdrop: HazeState,
    surface: Color,
    shader: RuntimeShader,
) {
    Box(
        modifier
            .layout { measurable, constraints ->
                // Extra input around the bar allows sampling just outside the rim.
                val margin = 24.dp.roundToPx()
                val child = measurable.measure(constraints.offset(2 * margin, 2 * margin))
                layout(child.width - 2 * margin, child.height - 2 * margin) {
                    child.place(-margin, -margin)
                }
            }
            .graphicsLayer {
                shader.setFloatUniform("extent", size.width, size.height)
                shader.setFloatUniform("pixelRatio", density)
                shader.setFloatUniform("margin", 24.dp.roundToPx().toFloat())
                shader.setFloatUniform("surfaceTone", surface.red, surface.green, surface.blue)
                renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "scene").asComposeRenderEffect()
            }
            .reiAnixGlassBackdrop(backdrop, surface),
    )
}

/* Signed distance to a horizontal capsule; limit extra samples to a thin rim.
 * All coordinates are local to the overscanned glass input. The center uses
 * one sample, while the edge samples a nearby displaced backdrop. */
private const val CapsuleRefraction = """
uniform shader scene;
uniform float2 extent;
uniform float pixelRatio;
uniform float margin;
uniform float3 surfaceTone;

half4 main(float2 point) {
    float2 halfBounds = max(extent * 0.5 - float2(margin), float2(1.0));
    float radius = min(halfBounds.x, halfBounds.y);
    float2 delta = point - extent * 0.5;
    float2 nearest = float2(clamp(delta.x, -halfBounds.x + radius, halfBounds.x - radius), 0.0);
    float2 relative = delta - nearest;
    float dist = length(relative);
    float inside = radius - dist;
    float alpha = smoothstep(-0.6, 0.6, inside);
    if (alpha <= 0.0) return half4(0.0);
    float3 original = float3(scene.eval(point).rgb);
    float3 result = mix(original, surfaceTone, 0.55);
    float rimDepth = max(pixelRatio * 12.0, 1.0);
    if (inside < rimDepth) {
        float2 normal = relative / max(dist, 0.01);
        float edge = 1.0 - smoothstep(0.0, rimDepth, inside);
        float2 displacement = normal * (pixelRatio * 10.0 * edge);
        float3 bent = float3(scene.eval(point - displacement).rgb);
        float top = 0.25 + 0.75 * max(-normal.y, 0.0);
        result = mix(result, mix(bent, surfaceTone, 0.48), edge * 0.5);
        result += float3(0.11) * edge * top;
        result += float3(0.13) * (1.0 - smoothstep(0.0, pixelRatio * 1.4, inside)) * top;
    }
    return half4(half3(clamp(result, 0.0, 1.0) * alpha), half(alpha));
}
"""
