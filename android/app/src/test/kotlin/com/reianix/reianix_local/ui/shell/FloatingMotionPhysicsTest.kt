package com.reianix.reianix_local.ui.shell

import org.junit.Assert.*
import org.junit.Test

class FloatingMotionPhysicsTest {
    @Test fun sameElapsedTimeIsIndependentOfFrameRate() {
        for (damping in listOf(.6f, 1f, 1.4f)) {
            fun sample(hz: Int): DampedMotionChannel {
                val channel = DampedMotionChannel(0f, 250f, damping)
                repeat(hz / 5) { channel.tick(3f, 1f / hz) }
                return channel
            }
            val reference = sample(60)
            val highRefresh = sample(120)
            assertEquals(reference.value, highRefresh.value, .0001f)
            assertEquals(reference.speed, highRefresh.speed, .001f)
        }
    }

    @Test fun criticallyDampedTravelNeverOvershootsAndStops() {
        val channel = DampedMotionChannel(0f, 1000f, 1f)
        var last = 0f
        repeat(360) {
            channel.tick(3f, 1f / 120f)
            assertTrue(channel.value >= last - .0001f)
            assertTrue(channel.value <= 3.0001f)
            last = channel.value
        }
        assertTrue(channel.atRest(3f))
    }

    @Test fun dragReversalSettlesAtLatestSelectedTab() {
        val motion = FloatingIndicatorMotion(0, 4)
        motion.begin(3, .9f, .5f, true)
        repeat(12) { motion.advance(1f / 120f) }
        assertTrue(motion.frame.index > 0f)
        assertTrue(motion.frame.widthScale > 1f)
        motion.move(.2f, .1f, .8f, .3f, true)
        motion.release(0, true)
        repeat(360) { motion.advance(1f / 120f) }
        assertEquals(0f, motion.frame.index, .001f)
        assertEquals(1f, motion.frame.widthScale, .001f)
        assertEquals(0f, motion.frame.glow, .001f)
        assertFalse(motion.running)
    }

    @Test fun disabledAnimationsSnapAndStopEveryChannel() {
        val motion = FloatingIndicatorMotion(0, 4)
        motion.begin(2, .6f, .4f, true)
        repeat(5) { motion.advance(1f / 60f) }
        motion.select(3, false)
        assertEquals(FloatingIndicatorFrame(3f), motion.frame)
        assertFalse(motion.running)
    }
}
