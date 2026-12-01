package com.reianix.reianix_local.ui.home

import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import kotlin.math.tan

/**
 * Compose rendering of CloudStream's Home loading layout and alpha shimmer:
 * fragment_home.xml, loading_list.xml, loading_line_short.xml, loading_poster.xml.
 * The dimensions follow the existing ReiAnix responsive density. No image
 * requests, extra dependencies or content fade; removed as soon as Home is ready.
 */
@Composable
internal fun ReiAnixCloudStreamHomeShimmer(modifier: Modifier = Modifier) {
    val active = LocalReiAnixDestinationActive.current
    val animated = active && ReiAnixMotionPolicy.systemAnimationsEnabled()
    val phase = remember { Animatable(0f) }

    LaunchedEffect(animated) {
        phase.snapTo(0f)
        if (animated) {
            while (true) {
                phase.animateTo(1f, tween(durationMillis = 2_000, easing = LinearEasing))
                phase.snapTo(0f)
            }
        }
    }

    Box(
        modifier = modifier.clearAndSetSemantics {}.drawWithCache {
            val heroHeight = 500.dp.toPx()
            val margin = 15.dp.toPx()
            val rowHeight = 200.dp.toPx()
            val lineWidth = 120.dp.toPx()
            val lineHeight = 15.dp.toPx()
            val posterWidth = 100.dp.toPx()
            val posterHeight = 140.dp.toPx()
            val radius = 3.dp.toPx()
            val width = size.width.coerceAtLeast(1f)
            val height = size.height.coerceAtLeast(1f)
            // CloudStream grayShimmer (#DCDCDC), base alpha .2, highlight .3.
            // The four stops, 20-degree tilt and linear sweep match the
            // Facebook alpha-shimmer defaults used by its XML layout.
            val base = 0x33DCDCDC
            val highlight = 0x4CDCDCDC
            val shader = LinearGradient(
                0f, 0f, width, 0f,
                intArrayOf(base, highlight, highlight, base),
                floatArrayOf(.25f, .4995f, .5005f, .75f),
                Shader.TileMode.CLAMP,
            )
            val matrix = Matrix()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
            val travel = width + tan(Math.toRadians(20.0)).toFloat() * height

            onDrawBehind {
                val dx = -travel + 2f * travel * phase.value
                matrix.setRotate(20f, width / 2f, height / 2f)
                matrix.preTranslate(dx, 0f)
                shader.setLocalMatrix(matrix)

                drawIntoCanvas { composeCanvas ->
                    val canvas = composeCanvas.nativeCanvas
                    val saved = canvas.save()
                    canvas.clipRect(0f, 0f, size.width, size.height)
                    // The full-width banner has an extra .25 view alpha in CloudStream.
                    paint.alpha = 64
                    canvas.drawRect(0f, 0f, width, heroHeight, paint)
                    paint.alpha = 255

                    repeat(3) { row ->
                        val top = heroHeight + margin + row * rowHeight + margin
                        if (top < height) {
                            canvas.drawRoundRect(
                                margin, top, margin + lineWidth, top + lineHeight,
                                radius, radius, paint,
                            )
                            val posterTop = top + lineHeight + margin
                            repeat(8) { index ->
                                val left = margin + index * (posterWidth + margin)
                                if (left < width - margin && posterTop < height) {
                                    val clip = canvas.save()
                                    canvas.clipRect(margin, 0f, (width - margin).coerceAtLeast(margin), height)
                                    canvas.drawRoundRect(
                                        left, posterTop, left + posterWidth, posterTop + posterHeight,
                                        radius, radius, paint,
                                    )
                                    canvas.restoreToCount(clip)
                                }
                            }
                        }
                    }
                    canvas.restoreToCount(saved)
                }
            }
        },
    )
}
