package com.reianix.reianix_local.ui.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class FloatingIndicatorFrame(
    val index: Float,
    val widthScale: Float = 1f,
    val heightScale: Float = 1f,
    val contentScale: Float = 1f,
    val barScale: Float = 1f,
    val barShift: Float = 0f,
    val barWidthScale: Float = 1f,
    val panelShift: Float = 0f,
    val glow: Float = 0f,
    val touchX: Float = 0.5f,
    val touchY: Float = 0.5f,
)

/** One frame drives every visual layer; only input/route changes start motion. */
internal class FloatingIndicatorMotion(initialIndex: Int, private val count: Int) {
    private val center = DampedMotionChannel(initialIndex.toFloat(), 1000f, 1f)
    private val width = DampedMotionChannel(1f, 250f, 0.6f)
    private val height = DampedMotionChannel(1f, 250f, 0.7f)
    private val content = DampedMotionChannel(1f, 1000f, 1f)
    private val track = DampedMotionChannel(1f, 267f, 0.61f)
    private val shift = DampedMotionChannel(0f, 267f, 0.61f)
    private val light = DampedMotionChannel(0f, 267f, 0.61f)
    private val momentum = DampedMotionChannel(0f, 300f, 0.5f)
    private var destination = initialIndex.toFloat()
    private var held = false
    private var releasing = false
    private var releaseAge = 0f
    private var horizontalTravel = 0f
    private var verticalTravel = 0f
    private var downX = 0.5f
     private val panel = DampedMotionChannel(0f, 300f, 1f)
    private val squeeze = DampedMotionChannel(1f, 267f, .61f)
    private var shiftTarget = 0f
    private var x = 0.5f
    private var y = 0.5f
    var running by mutableStateOf(false)
        private set
    var frame by mutableStateOf(FloatingIndicatorFrame(initialIndex.toFloat()))
        private set

    fun begin(index: Int, touchX: Float, touchY: Float, animate: Boolean) {
        destination = index.toFloat()
        held = true
        releasing = false
        releaseAge = 0f
        x = touchX.coerceIn(0f, 1f)
        y = touchY.coerceIn(0f, 1f)
        downX = x
        horizontalTravel = 0f; verticalTravel = 0f
        if (animate) running = true else immediate(index)
    }

    fun move(index: Float, touchX: Float, touchY: Float, vertical: Float, animate: Boolean) {
        destination = index.coerceIn(0f, (count - 1).toFloat())
        x = touchX.coerceIn(0f, 1f)
        y = touchY.coerceIn(0f, 1f)
        horizontalTravel = x - downX
        verticalTravel = vertical
        // Saturating response: gently resist large drags, never run off screen.
        shiftTarget = .25f * vertical / (1f + 7f * abs(vertical))
        panel.settle(horizontalTravel * .012f / (1f + abs(horizontalTravel)))
        squeeze.settle(1f - .08f * (abs(verticalTravel) / (1f + abs(verticalTravel))))
        if (animate) running = true else immediate(destination.roundToInt())
    }

    fun release(index: Int, animate: Boolean) {
        destination = index.coerceIn(0, count - 1).toFloat()
        held = false
        releasing = true
        releaseAge = 0f
        shiftTarget = 0f
        if (animate) running = true else immediate(index)
    }

    fun select(index: Int, animate: Boolean) {
        if (index < 0) return
        if (held && animate) return
        if (!animate) {
            immediate(index)
        } else if (destination != index.toFloat()) {
            destination = index.toFloat()
            releasing = false
            running = true
        }
    }

    private fun immediate(index: Int) {
        destination = index.coerceIn(0, count - 1).toFloat()
        held = false
        releasing = false
        releaseAge = 0f
        shiftTarget = 0f
        center.settle(destination)
        width.settle(1f)
        height.settle(1f)
        content.settle(1f)
        track.settle(1f)
        shift.settle(0f)
        light.settle(0f)
        panel.settle(0f); squeeze.settle(1f)
        momentum.settle(0f)
        frame = FloatingIndicatorFrame(destination)
        running = false
    }

    fun advance(elapsed: Float) {
        val dt = elapsed.coerceIn(0f, 0.064f)
        center.tick(destination, dt)
        if (releasing) {
            releaseAge += dt
            // A quick tap must still produce the expansion before settling.
            if (releaseAge >= 0.045f && abs(center.value - destination) < 0.025f * (count - 1).coerceAtLeast(1)) releasing = false
        }
        val elastic = held || releasing
        val shape = if (elastic) 1.30f else 1f
        val icon = if (elastic) 1.20f else 1f
        val bar = if (held) 1.025f else 1f
        val shine = if (held || (releasing && releaseAge < 0.09f)) 1f else 0f
        width.tick(shape, dt)
        height.tick(shape, dt)
        content.tick(icon, dt)
        track.tick(bar, dt)
        shift.tick(shiftTarget, dt)
        light.tick(shine, dt)
        momentum.tick(if (held) center.speed / (count - 1).coerceAtLeast(1) else 0f, dt)
        if (!held) { panel.tick(0f, dt); squeeze.tick(1f, dt) }
        val stretch = (abs(momentum.value) * .075f).coerceIn(0f, .20f)
        frame = FloatingIndicatorFrame(
            index = center.value.coerceIn(0f, (count - 1).toFloat()),
            widthScale = (width.value / (1f - stretch)).coerceIn(0.85f, 1.55f),
            heightScale = (height.value * (1f - stretch / 3f)).coerceIn(0.85f, 1.45f),
            contentScale = content.value.coerceIn(0.95f, 1.25f),
            barScale = track.value.coerceIn(0.99f, 1.04f),
            barShift = shift.value,
            barWidthScale = squeeze.value,
            panelShift = panel.value,
            glow = light.value.coerceIn(0f, 1f),
            touchX = x,
            touchY = y,
        )
        running = elastic || !center.atRest(destination) || !width.atRest(1f) ||
            !height.atRest(1f) || !content.atRest(1f) || !track.atRest(1f) ||
            !shift.atRest(0f) || !light.atRest(0f) || !momentum.atRest(0f) || !panel.atRest(0f) || !squeeze.atRest(1f)
    }
}

