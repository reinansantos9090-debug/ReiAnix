package com.reianix.reianix_local.ui.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import kotlin.math.roundToInt
import kotlin.math.sin

/** Shared brand palette for the startup and Home wordmarks. */
internal object ReiAnixWordmarkColors {
    const val white = Color.WHITE
    val lightBlue = Color.rgb(144, 182, 242)
    val blue = Color.rgb(37, 121, 255)
    const val middleStop = 0.52f
}

/**
 * One-shot startup wordmark: the original launcher icon, beside bold ReiAnix
 * lettering with the approved white-to-blue gradient. No image requests or
 * Compose tree while bootstrap is still loading the persisted catalogue.
 */
internal class ReiAnixStartupBrandView(context: Context) : View(context) {
    private val icon = context.getDrawable(R.mipmap.ic_launcher)?.mutate()
    private val wordmark = "ReiAnix"
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        color = Color.WHITE
    }
    private val shaderMatrix = Matrix()
    private var gradient: LinearGradient? = null
    private var textX = 0f
    private var baseline = 0f
    private var textWidth = 0f
    private var animator: ValueAnimator? = null
    private var stopped = false

    init {
        setBackgroundColor(Color.BLACK)
        contentDescription = wordmark
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isClickable = false
        isFocusable = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val density = resources.displayMetrics.density
        // Match Nuvio's 44 dp overall wordmark height. Preserve proportions
        // on compact windows, with no forced device DPI or font-scale override.
        textPaint.textSize = 38f * density
        val naturalWidth = 44f * density + 10f * density + textPaint.measureText(wordmark)
        val scale = ((w - 32f * density).coerceAtLeast(1f) / naturalWidth).coerceAtMost(1f)
        val iconSize = 44f * density * scale
        val gap = 10f * density * scale
        textPaint.textSize *= scale
        textWidth = textPaint.measureText(wordmark)
        val left = (w - iconSize - gap - textWidth) / 2f
        val top = (h - iconSize) / 2f
        icon?.setBounds(left.roundToInt(), top.roundToInt(),
            (left + iconSize).roundToInt(), (top + iconSize).roundToInt())
        textX = left + iconSize + gap
        val metrics = textPaint.fontMetrics
        baseline = h / 2f - (metrics.ascent + metrics.descent) / 2f
        gradient = LinearGradient(
            textX, 0f, textX + textWidth.coerceAtLeast(1f), 0f,
            intArrayOf(ReiAnixWordmarkColors.white, ReiAnixWordmarkColors.lightBlue, ReiAnixWordmarkColors.blue),
            floatArrayOf(0f, ReiAnixWordmarkColors.middleStop, 1f), Shader.TileMode.CLAMP,
        )
        textPaint.shader = gradient
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (textWidth <= 0f) return
        icon?.draw(canvas)
        canvas.drawText(wordmark, textX, baseline, textPaint)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateAnimation()
    }

    private fun updateAnimation() {
        if (stopped || !isAttachedToWindow || windowVisibility != VISIBLE ||
            !ReiAnixMotionPolicy.systemAnimationsEnabled()
        ) {
            animator?.cancel()
            animator = null
            shaderMatrix.reset()
            gradient?.setLocalMatrix(shaderMatrix)
            invalidate()
            return
        }
        if (animator != null) return
        // Subtle moving blue highlight, always retaining the approved white-to-blue
        // direction; no text opacity pulse and no minimum display duration.
        val nextAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1800L
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { animation ->
                val phase = animation.animatedValue as Float
                val shift = (sin(phase * 2.0 * Math.PI).toFloat() * textWidth * .07f)
                shaderMatrix.setTranslate(shift, 0f)
                gradient?.setLocalMatrix(shaderMatrix)
                invalidate()
            }
        }
        // Publish before starting so callbacks cancel the correct instance.
        animator = nextAnimator
        nextAnimator.start()
    }

    internal fun stopAnimation() {
        stopped = true
        animator?.cancel()
        animator = null
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        shaderMatrix.reset()
        gradient?.setLocalMatrix(shaderMatrix)
        super.onDetachedFromWindow()
    }
}
