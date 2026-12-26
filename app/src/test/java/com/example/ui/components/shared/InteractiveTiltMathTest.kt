package com.example.ui.components.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractiveTiltMathTest {

    @Test
    fun clampTilt_handlesFiniteValuesAndBounds() {
        assertEquals(0f, InteractiveTiltMath.clampTilt(0f), 0.0001f)
        assertEquals(18.5f, InteractiveTiltMath.clampTilt(18.5f), 0.0001f)
        assertEquals(-21.25f, InteractiveTiltMath.clampTilt(-21.25f), 0.0001f)
        assertEquals(InteractiveTiltMath.MAX_DRAG_TILT_DEG, InteractiveTiltMath.clampTilt(90f), 0.0001f)
        assertEquals(-InteractiveTiltMath.MAX_DRAG_TILT_DEG, InteractiveTiltMath.clampTilt(-120f), 0.0001f)
    }

    @Test
    fun clampTilt_handlesNonFiniteInputsSafely() {
        assertEquals(0f, InteractiveTiltMath.clampTilt(Float.NaN), 0.0001f)
        assertEquals(0f, InteractiveTiltMath.clampTilt(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(0f, InteractiveTiltMath.clampTilt(Float.NEGATIVE_INFINITY), 0.0001f)
        assertEquals(0f, InteractiveTiltMath.clampTilt(10f, maxAbsDegrees = 0f), 0.0001f)
        assertEquals(0f, InteractiveTiltMath.clampTilt(10f, maxAbsDegrees = -5f), 0.0001f)
    }

    @Test
    fun applyDragDelta_movesSmoothlyFromCenterAndResistsNearEdges() {
        val deltaFromCenter = InteractiveTiltMath.applyDragDelta(currentDeg = 0f, deltaPx = 20f)
        val deltaNearPositiveEdge = InteractiveTiltMath.applyDragDelta(currentDeg = 28f, deltaPx = 20f) - 28f
        val deltaNearNegativeEdge = -28f - InteractiveTiltMath.applyDragDelta(currentDeg = -28f, deltaPx = -20f)

        assertEquals(
            20f * InteractiveTiltMath.DEFAULT_SENSITIVITY_DEG_PER_PX,
            deltaFromCenter,
            0.0001f
        )
        assertTrue(deltaNearPositiveEdge > 0f && deltaNearPositiveEdge < deltaFromCenter)
        assertTrue(deltaNearNegativeEdge > 0f && deltaNearNegativeEdge < deltaFromCenter)
    }

    @Test
    fun applyDragDelta_neverExceedsBoundsAndHandlesNonFiniteInputs() {
        assertEquals(
            InteractiveTiltMath.MAX_DRAG_TILT_DEG,
            InteractiveTiltMath.applyDragDelta(currentDeg = 30f, deltaPx = 500f),
            0.0001f
        )
        assertEquals(
            -InteractiveTiltMath.MAX_DRAG_TILT_DEG,
            InteractiveTiltMath.applyDragDelta(currentDeg = -30f, deltaPx = -500f),
            0.0001f
        )
        assertEquals(12f, InteractiveTiltMath.applyDragDelta(currentDeg = 12f, deltaPx = Float.NaN), 0.0001f)
        assertEquals(0f, InteractiveTiltMath.applyDragDelta(currentDeg = Float.NaN, deltaPx = 15f), 0.0001f)
        assertEquals(
            InteractiveTiltMath.MAX_DRAG_TILT_DEG,
            InteractiveTiltMath.applyDragDelta(currentDeg = 99f, deltaPx = Float.POSITIVE_INFINITY),
            0.0001f
        )
    }
}
