package com.example.ui.components.documents.viewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomScrollRoutingTest {

    @Test
    fun routeZoomVerticalDelta_passesThroughWhenNotZoomed() {
        var called = false
        val remaining = routeZoomVerticalDelta(
            panDeltaY = -120f,
            scale = 1.0f,
            consumeListDelta = {
                called = true
                it
            }
        )
        assertEquals(-120f, remaining, 0.001f)
        assertEquals(false, called)
    }

    @Test
    fun routeZoomVerticalDelta_scrollsDownFullyWhenListConsumesAll() {
        var receivedListDelta = 0f
        val remaining = routeZoomVerticalDelta(
            panDeltaY = -200f,
            scale = 2.0f,
            consumeListDelta = { requested ->
                receivedListDelta = requested
                requested
            }
        )
        assertEquals(100f, receivedListDelta, 0.001f)
        assertEquals(0f, remaining, 0.001f)
    }

    @Test
    fun routeZoomVerticalDelta_returnsRemainderWhenListHitsBottom() {
        val remaining = routeZoomVerticalDelta(
            panDeltaY = -200f,
            scale = 2.0f,
            consumeListDelta = { 40f }
        )
        assertEquals(-120f, remaining, 0.001f)
    }

    @Test
    fun routeZoomVerticalDelta_scrollsUpAndReturnsRemainderAtTop() {
        var receivedListDelta = 0f
        val remaining = routeZoomVerticalDelta(
            panDeltaY = 180f,
            scale = 3.0f,
            consumeListDelta = { requested ->
                receivedListDelta = requested
                -20f
            }
        )
        assertEquals(-60f, receivedListDelta, 0.001f)
        assertEquals(120f, remaining, 0.001f)
    }

    @Test
    fun zoomController_singleFingerPanRoutesVerticalToListAndClampsHorizontal() {
        val controller = DocumentZoomController(minScale = 0.5f, maxScale = 4.0f, initialScale = 2.0f)
        assertEquals(1.0f, controller.minScale, 0.001f)
        controller.containerSize = IntSize(width = 1000, height = 2000)

        var totalScrolled = 0f
        controller.applySingleFingerPan(
            panChange = Offset(x = -900f, y = -400f),
            verticalScrollConsumer = { req ->
                totalScrolled += req
                req
            }
        )
        assertEquals(200f, totalScrolled, 0.001f)
        assertEquals(0f, controller.offset.y, 0.001f)
        assertTrue(controller.offset.x >= -520.01f && controller.offset.x < 0f)
    }
}
