package com.reianix.reianix_local.ui.profile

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.reianix.reianix_local.R
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** PNG artwork is bundled in drawable-nodpi and never fetched from the network.
 * The lightweight animation is only a twinkle of fixed points, not a rotating
 * vector tracing or a moving stripe across the user's face.
 */
internal fun isIllustratedProfileFrame(frame: String): Boolean =
    frame == "gold" || frame == "neon" || frame == "sakura_blossom" || frame == "energy_blue" ||
    frame == "asas_celestiais" || frame == "coroa_de_louros" || frame == "cristal_azul" || frame == "jardim_rosado" || frame == "asas_de_cristal" || frame == "guirlanda_sakura" || frame == "espinhos_rubros" || frame == "nucleo_neon"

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
    // Never silently fall back to the old geometric designs.
    val drawableId = when (frame) {
        "gold" -> R.drawable.profile_frame_gold
        "neon" -> R.drawable.profile_frame_neon
        "sakura_blossom" -> R.drawable.profile_frame_sakura_blossom
        "energy_blue" -> R.drawable.profile_frame_energy_blue
        "asas_celestiais" -> R.drawable.profile_frame_asas_celestiais
        "coroa_de_louros" -> R.drawable.profile_frame_coroa_de_louros
        "cristal_azul" -> R.drawable.profile_frame_cristal_azul
        "jardim_rosado" -> R.drawable.profile_frame_jardim_rosado
        "asas_de_cristal" -> R.drawable.profile_frame_asas_de_cristal
        "guirlanda_sakura" -> R.drawable.profile_frame_guirlanda_sakura
        "espinhos_rubros" -> R.drawable.profile_frame_espinhos_rubros
        "nucleo_neon" -> R.drawable.profile_frame_nucleo_neon
        else -> return
    }

    val transition = rememberInfiniteTransition(label = "illustrated-frame-$frame")
    val light by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (frame == "gold") 2300 else 2900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "fixed-starlight",
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(drawableId),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        Canvas(Modifier.fillMaxSize()) {
            if (size.minDimension < 55.dp.toPx()) return@Canvas
            val radius = size.minDimension * 0.008f
            val tint = when (frame) {
                "gold" -> Color(0xFFFFEEAF)
                "sakura_blossom" -> Color(0xFFFFAFCB)
                "energy_blue" -> Color(0xFF86E9FF)
                "neon" -> Color(0xFF86E9FF)
                else -> Color(0xFF86E9FF)
            }
            val points = when (frame) {
                "gold" -> listOf(0.13f to 0.31f, 0.86f to 0.30f, 0.71f to 0.83f)
                "neon" -> listOf(0.23f to 0.16f, 0.80f to 0.76f, 0.18f to 0.71f)
                else -> listOf(0.23f to 0.16f, 0.80f to 0.76f, 0.18f to 0.71f)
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
