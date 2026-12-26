package com.example.ui.components.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimlabMotionMathTest {

    @Test
    fun staggerDelayMs_capsIndexAndHandlesEdgeCases() {
        assertEquals(0, SimlabMotionMath.staggerDelayMs(0))
        assertEquals(0, SimlabMotionMath.staggerDelayMs(-4))
        assertEquals(3 * SimlabMotionMath.DEFAULT_STAGGER_STEP_MS, SimlabMotionMath.staggerDelayMs(3))
        assertEquals(
            SimlabMotionMath.MAX_STAGGER_INDEX * SimlabMotionMath.DEFAULT_STAGGER_STEP_MS,
            SimlabMotionMath.staggerDelayMs(99)
        )
        assertEquals(0, SimlabMotionMath.staggerDelayMs(5, stepMs = -10))
        assertEquals(0, SimlabMotionMath.staggerDelayMs(5, maxIndex = 0))
    }

    @Test
    fun waveDotOffsetFraction_producesBoundedPhasedWaveAndHandlesInvalidInputs() {
        val d0 = SimlabMotionMath.waveDotOffsetFraction(cycleProgress = 0.1f, dotIndex = 0, dotCount = 3)
        val d1 = SimlabMotionMath.waveDotOffsetFraction(cycleProgress = 0.1f, dotIndex = 1, dotCount = 3)
        val d2 = SimlabMotionMath.waveDotOffsetFraction(cycleProgress = 0.1f, dotIndex = 2, dotCount = 3)

        assertTrue(d0 in -1f..1f)
        assertTrue(d1 in -1f..1f)
        assertTrue(d2 in -1f..1f)
        assertTrue("Dots should be out of phase", d0 != d1 && d1 != d2)

        assertEquals(0f, SimlabMotionMath.waveDotOffsetFraction(Float.NaN, 0, 3), 0.0001f)
        assertEquals(0f, SimlabMotionMath.waveDotOffsetFraction(Float.POSITIVE_INFINITY, 1, 3), 0.0001f)
        assertEquals(0f, SimlabMotionMath.waveDotOffsetFraction(0.4f, 0, 0), 0.0001f)
    }

    @Test
    fun waveDotAlpha_isBoundedBetweenMinAndOne() {
        assertEquals(0.45f, SimlabMotionMath.waveDotAlpha(-1f), 0.0001f)
        assertEquals(1f, SimlabMotionMath.waveDotAlpha(1f), 0.0001f)
        assertEquals(0.725f, SimlabMotionMath.waveDotAlpha(0f), 0.0001f)
        assertEquals(0.7f, SimlabMotionMath.waveDotAlpha(Float.NaN), 0.0001f)
    }

    @Test
    fun shimmerFraction_clampsProgressSafely() {
        assertEquals(0f, SimlabMotionMath.shimmerFraction(-0.5f), 0.0001f)
        assertEquals(0.5f, SimlabMotionMath.shimmerFraction(0.5f), 0.0001f)
        assertEquals(1f, SimlabMotionMath.shimmerFraction(2.0f), 0.0001f)
        assertEquals(0f, SimlabMotionMath.shimmerFraction(Float.NaN), 0.0001f)
    }
}
