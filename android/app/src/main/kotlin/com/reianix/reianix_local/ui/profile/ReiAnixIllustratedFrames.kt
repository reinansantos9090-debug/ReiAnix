package com.reianix.reianix_local.ui.profile

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.reianix.reianix_local.R
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

/** PNG artwork is bundled in drawable-nodpi and never fetched from the network.
 * The lightweight animation is only a twinkle of fixed points, not a rotating
 * vector tracing or a moving stripe across the user's face.
 */
internal fun isIllustratedProfileFrame(frame: String): Boolean =
    frame == "gold" || frame == "neon" || frame == "sakura_blossom" || frame == "energy_blue"

/** Placement shared with the portrait compositor: the accessory ACTUALLY touches
 * the upper edge of the circular photo, rather than centering a padded PNG. */
internal data class TopAccessoryGeometry(
    val portraitDiameter: Float,
    val portraitOffsetY: Float,
    val artworkTop: Float,
    val artworkHeight: Float,
) {
    val portraitTop: Float get() = (1f - portraitDiameter) / 2f + portraitOffsetY
    val artworkBottom: Float get() = artworkTop + artworkHeight
}

internal fun topAccessoryGeometry(frame: String): TopAccessoryGeometry? = when (frame) {
    "gold" -> TopAccessoryGeometry(0.72f, 0.13f, 0.06f, 0.28f)
    else -> null
}

/** Crop the approved crown illustration without transparent sheet margins,
 * keeping the crown seated on the avatar's upper circular edge. */
@Composable
private fun TopAccessoryArtwork(frame: String, modifier: Modifier = Modifier) {
    if (frame != "gold") return
    val drawableId = R.drawable.profile_frame_gold
    val bitmap = ImageBitmap.imageResource(drawableId)
    Canvas(modifier.testTag("profile-frame-top-accessory-$frame")) {
        fun drawPart(
            srcX: Float, srcY: Float, srcW: Float, srcH: Float,
            destX: Float, destY: Float, destW: Float, destH: Float,
        ) {
            drawImage(
                image = bitmap,
                srcOffset = IntOffset((bitmap.width * srcX).roundToInt(), (bitmap.height * srcY).roundToInt()),
                srcSize = IntSize((bitmap.width * srcW).roundToInt(), (bitmap.height * srcH).roundToInt()),
                dstOffset = IntOffset((size.width * destX).roundToInt(), (size.height * destY).roundToInt()),
                dstSize = IntSize((size.width * destW).roundToInt(), (size.height * destH).roundToInt()),
            )
        }

        // The crown base slightly overlaps the top of the circular photograph.
        drawPart(
            75f / 320f, 30f / 320f, 170f / 320f, 93f / 320f,
            0.22f, 0.06f, 0.56f, 0.28f,
        )
    }
}

@Composable
internal fun IllustratedProfileFrame(
    frame: String,
    modifier: Modifier = Modifier,
) {
    if (!isIllustratedProfileFrame(frame)) return
    if (topAccessoryGeometry(frame) != null) {
        TopAccessoryArtwork(frame, modifier)
        return
    }
    // Static resource references guarantee these illustrated frames survive APK shrinking.
    // All frame effects stay in this overlay, never on the user's portrait.
    val drawableId = when (frame) {
        "gold" -> R.drawable.profile_frame_gold
        "neon" -> R.drawable.profile_frame_neon
        "sakura_blossom" -> R.drawable.profile_frame_sakura_blossom
        "energy_blue" -> R.drawable.profile_frame_energy_blue
        else -> return
    }

    val transition = rememberInfiniteTransition(label = "illustrated-frame-$frame")
    val light by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (frame) {
                    "sakura_blossom" -> 2400
                    "energy_blue" -> 780
                    else -> 2900
                },
                easing = LinearEasing,
            ),
            repeatMode = if (frame == "energy_blue") RepeatMode.Restart else RepeatMode.Reverse,
        ),
        label = "frame-light-pulse",
    )
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (frame == "energy_blue") 1650 else 5200,
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "frame-effect-motion",
    )
    // Sakura breathes between natural and richer color saturation. The filter is
    // applied only to the frame artwork, not to the portrait below it.
    val saturation = if (frame == "sakura_blossom") {
        0.92f + light * 0.48f
    } else 1f
    val saturationMatrix = remember(saturation) {
        ColorMatrix().apply { setToSaturation(saturation) }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(drawableId),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
            colorFilter = if (frame == "sakura_blossom") {
                ColorFilter.colorMatrix(saturationMatrix)
            } else null,
        )
        Canvas(Modifier.fillMaxSize()) {
            if (size.minDimension < 55.dp.toPx()) return@Canvas
            val min = size.minDimension
            val radius = min * 0.008f

            if (frame == "sakura_blossom") {
                // A soft breathing halo and a moving highlight travel around the blossom ring.
                val outerRadius = min * 0.472f
                val ringTopLeft = Offset(center.x - outerRadius, center.y - outerRadius)
                val ringSize = Size(outerRadius * 2f, outerRadius * 2f)
                drawCircle(
                    color = Color(0xFFFF83B7).copy(alpha = 0.035f + light * 0.075f),
                    radius = outerRadius,
                    center = center,
                    style = Stroke(width = min * (0.012f + light * 0.009f)),
                )
                drawArc(
                    color = Color.White.copy(alpha = 0.10f + light * 0.40f),
                    startAngle = phase,
                    sweepAngle = 34f,
                    useCenter = false,
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = min * 0.009f, cap = StrokeCap.Round),
                )
            }

            if (frame == "energy_blue") {
                // A traveling electric arc and short lightning forks flash around
                // the outside of the ring, leaving the transparent portrait opening clear.
                val ringRadius = min * 0.405f
                val ringTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val ringSize = Size(ringRadius * 2f, ringRadius * 2f)
                val line = (min * 0.012f).coerceAtLeast(0.9.dp.toPx())
                drawArc(
                    color = Color(0xFF4FCBFF).copy(alpha = 0.28f + light * 0.55f),
                    startAngle = phase,
                    sweepAngle = 48f,
                    useCenter = false,
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = line * 1.8f, cap = StrokeCap.Round),
                )
                val boltCount = 7
                repeat(boltCount) { index ->
                    val radians = (phase * 1.15f + index * (360f / boltCount)) * PI / 180.0
                    val radialX = cos(radians).toFloat()
                    val radialY = sin(radians).toFloat()
                    val tangentX = -radialY
                    val tangentY = radialX
                    fun boltPoint(distance: Float, side: Float): Offset = Offset(
                        center.x + radialX * min * distance + tangentX * min * side,
                        center.y + radialY * min * distance + tangentY * min * side,
                    )
                    val bolt = Path().apply {
                        moveTo(boltPoint(0.315f, 0f).x, boltPoint(0.315f, 0f).y)
                        val p1 = boltPoint(0.355f, 0.018f)
                        val p2 = boltPoint(0.382f, -0.012f)
                        val p3 = boltPoint(0.432f, 0.020f)
                        val p4 = boltPoint(0.475f, -0.006f)
                        lineTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        lineTo(p3.x, p3.y)
                        lineTo(p4.x, p4.y)
                    }
                    val flash = (0.22f + ((sin(radians * 2.0) + 1.0) * 0.39f).toFloat())
                        .coerceIn(0.12f, 1f) * light
                    drawPath(
                        path = bolt,
                        color = Color(0xFF258CFF).copy(alpha = 0.32f + flash * 0.42f),
                        style = Stroke(width = line * 2.5f, cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = bolt,
                        color = Color(0xFFE6FAFF).copy(alpha = 0.30f + flash * 0.68f),
                        style = Stroke(width = line * 0.72f, cap = StrokeCap.Round),
                    )
                    val spark = boltPoint(0.475f, -0.006f)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.20f + flash * 0.70f),
                        radius = line * (0.65f + light * 0.30f),
                        center = spark,
                    )
                }
            }

            val tint = when (frame) {
                "gold" -> Color(0xFFFFEEAF)
                "sakura_blossom" -> Color(0xFFFFAFCB)
                "energy_blue", "neon" -> Color(0xFF86E9FF)
                else -> Color(0xFF86E9FF)
            }
            val points = when (frame) {
                "gold" -> listOf(0.13f to 0.31f, 0.86f to 0.30f, 0.71f to 0.83f)
                "sakura_blossom" -> listOf(
                    0.20f to 0.15f, 0.50f to 0.07f, 0.81f to 0.22f,
                    0.91f to 0.54f, 0.75f to 0.84f, 0.30f to 0.89f,
                    0.08f to 0.58f,
                )
                "neon" -> listOf(0.23f to 0.16f, 0.80f to 0.76f, 0.18f to 0.71f)
                else -> emptyList()
            }
            points.forEachIndexed { index, pair ->
                drawTinyFixedStar(
                    Offset(size.width * pair.first, size.height * pair.second),
                    radius,
                    tint,
                    if (index % 2 == 0) light else (0.96f - light * 0.50f),
                )
            }
        }
    }
}

private fun DrawScope.drawTinyFixedStar(
    at: Offset,
    radius: Float,
    color: Color,
    alpha: Float,
) {
    val a = alpha.coerceIn(0f, 1f)
    drawCircle(color.copy(alpha = 0.12f + a * 0.10f), radius = radius * 3f, center = at)
    drawLine(
        color.copy(alpha = 0.22f + a * 0.72f),
        Offset(at.x - radius * 1.65f, at.y),
        Offset(at.x + radius * 1.65f, at.y),
        strokeWidth = radius * 0.45f,
        cap = StrokeCap.Round,
    )
    drawLine(
        Color.White.copy(alpha = 0.10f + a * 0.75f),
        Offset(at.x, at.y - radius * 1.65f),
        Offset(at.x, at.y + radius * 1.65f),
        strokeWidth = radius * 0.45f,
        cap = StrokeCap.Round,
    )
}
