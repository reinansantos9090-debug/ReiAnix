package com.reianix.reianix_local.ui.shell

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Exact state transition for a damped oscillator. No fixed integration step:
 * the same elapsed time gives the same answer at 60, 90 or 120 Hz. */
internal class DampedMotionChannel(initial: Float, stiffness: Float, dampingRatio: Float) {
    private val frequency = sqrt(stiffness.toDouble())
    private val decayRate = frequency * dampingRatio
    private val frequencySquared = frequency * frequency
    private var displacementValue = initial.toDouble()
    private var velocityValue = 0.0
    val value: Float get() = displacementValue.toFloat()
    val speed: Float get() = velocityValue.toFloat()

    fun settle(target: Float) {
        displacementValue = target.toDouble()
        velocityValue = 0.0
    }

    fun tick(target: Float, elapsed: Float) {
        if (elapsed <= 0f) return
        val time = elapsed.toDouble()
        val delta = displacementValue - target
        val decay = exp(-decayRate * time)
        val discriminant = frequencySquared - decayRate * decayRate
        val c: Double
        val s: Double
        if (discriminant > 1e-8) {
            val wave = sqrt(discriminant)
            c = cos(wave * time)
            s = sin(wave * time) / wave
        } else if (discriminant < -1e-8) {
            val wave = sqrt(-discriminant)
            c = kotlin.math.cosh(wave * time)
            s = kotlin.math.sinh(wave * time) / wave
        } else {
            c = 1.0
            s = time
        }
        val nextPosition = decay * ((c + decayRate * s) * delta + s * velocityValue)
        val nextVelocity = decay * ((c - decayRate * s) * velocityValue - frequencySquared * s * delta)
        displacementValue = target + nextPosition
        velocityValue = nextVelocity
        if (abs(nextPosition) < .0001 && abs(nextVelocity) < .0001) settle(target)
    }
    fun atRest(target: Float): Boolean = displacementValue == target.toDouble() && velocityValue == 0.0
}
