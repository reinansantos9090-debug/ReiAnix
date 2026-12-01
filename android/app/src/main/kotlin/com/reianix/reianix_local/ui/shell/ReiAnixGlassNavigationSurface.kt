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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * ReiAnix's own capsule optics. Only the bar backdrop enters the GPU effect;
 * icon/label display lists and elastic transforms are independent layers.
 * No bitmap readback, continuous shader clock, or new graphics dependency.
 */
@Composable
internal fun ReiAnixGlassNavigationSurface(
    backdrop: HazeState?,
    surface: Color,
    edge: Color,
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT >= 33 && backdrop?.blurEnabled == true) {
        val shader = remember { runCatching { RuntimeShader(CAPSULE_OPTICS) }.getOrNull() }
        if (shader != null) {
            RefractingBackdrop(shader, backdrop, surface, edge, modifier)
            return
        }
    }
    // Android 12 keeps ordinary Haze blur; older devices get translucent glass.
    Box(
        modifier
            .then(if (backdrop != null) Modifier.glassBlur(backdrop, surface) else Modifier)
            .drawWithCache {
                val fill = surface.copy(alpha = if (backdrop != null) 0.55f else 0.82f)
                val rim = Brush.verticalGradient(listOf(edge.copy(alpha = 0.27f), edge.copy(alpha = 0.02f)))
                val stroke = Stroke(0.75.dp.toPx())
                val radius = CornerRadius(size.height / 2f)
                onDrawBehind {
                    drawRoundRect(fill, cornerRadius = radius)
                    drawRoundRect(brush = rim, cornerRadius = radius, style = stroke)
                }
            },
    )
}

@RequiresApi(33)
@Composable
private fun RefractingBackdrop(
    shader: RuntimeShader,
    backdrop: HazeState,
    surface: Color,
    edge: Color,
    modifier: Modifier,
) {
    // This layer reads size and theme only. Moving the indicator, the entire
    // bar, or scrolling the backdrop doesn't rebuild the RuntimeShader.
    Box(
        modifier
            .graphicsLayer {
                if (size.width > 0f && size.height > 0f) {
                    shader.setFloatUniform("bounds", size.width, size.height)
                    shader.setFloatUniform("pixelScale", density)
                    shader.setFloatUniform("glassColor", surface.red, surface.green, surface.blue)
                    shader.setFloatUniform("rimColor", edge.red, edge.green, edge.blue)
                    renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "scene").asComposeRenderEffect()
                }
            }
            .glassBlur(backdrop, surface),
    )
}

private fun Modifier.glassBlur(state: HazeState, surface: Color): Modifier = hazeEffect(state = state) {
    blurRadius = 24.dp
    backgroundColor = surface
    tints = listOf(HazeTint(Color.Transparent))
    noiseFactor = 0f
}

// Original analytic capsule normal. The center uses one texture sample;
// refraction and chromatic separation are evaluated only in the narrow rim.
// Coordinates clamp to the retained backdrop; no sampling outside the layer.
private const val CAPSULE_OPTICS = """
    uniform shader scene;
    uniform float2 bounds;
    uniform float pixelScale;
    uniform float3 glassColor;
    uniform float3 rimColor;

    float2 bounded(float2 p) {
        return clamp(p, float2(0.5), max(bounds - float2(0.5), float2(0.5)));
    }

    half4 main(float2 p) {
        float radius = min(bounds.x, bounds.y) * 0.5;
        float2 middle = bounds * 0.5;
        float axis = max(0.0, middle.x - radius);
        float2 point = p - middle;
        float2 radial = point - float2(clamp(point.x, -axis, axis), 0.0);
        float distance = length(radial);
        float inside = radius - distance;
        float coverage = smoothstep(-0.75, 0.75, inside);
        if (coverage <= 0.0) return half4(0.0);
        float rim = 1.0 - smoothstep(0.0, 12.0 * pixelScale, inside);
        half3 base = scene.eval(bounded(p)).rgb;
        half3 optics = base;
        if (rim > 0.01 && distance > 0.001) {
            float2 normal = radial / distance;
            float2 bend = normal * (rim * rim * 9.0 * pixelScale);
            float2 lens = p - bend;
            half3 middleSample = scene.eval(bounded(lens)).rgb;
            half red = scene.eval(bounded(lens + bend * 0.30)).r;
            half blue = scene.eval(bounded(lens - bend * 0.30)).b;
            optics = mix(base, half3(red, middleSample.g, blue), half(rim));
        }
        half3 colored = mix(optics, half3(glassColor), half(0.55));
        float lighting = rim * rim * (0.12 + 0.18 * clamp(-radial.y / max(distance, 0.001), 0.0, 1.0));
        colored = mix(colored, half3(rimColor), half(lighting));
        return half4(colored * half(coverage), half(coverage));
    }
"""
