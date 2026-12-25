package com.example.ui.components.shared

import org.junit.Assert.assertEquals
import org.junit.Test

class SimlabOperationalScrollAndPrefetchTest {

    @Test
    fun computePrefetchIndices_atCardOne_prefetchesFiveCardsBelow() {
        val result = computePrefetchIndices(
            firstVisibleIndex = 0,
            lastVisibleIndex = 0,
            totalItemsCount = 20,
            aheadCount = 5,
            behindCount = 2,
            scrollingForward = true
        )
        assertEquals(listOf(1, 2, 3, 4, 5), result)
    }

    @Test
    fun computePrefetchIndices_midList_prioritizesScrollDirectionAndBoundsWindow() {
        val forward = computePrefetchIndices(
            firstVisibleIndex = 4,
            lastVisibleIndex = 6,
            totalItemsCount = 20,
            aheadCount = 5,
            behindCount = 2,
            scrollingForward = true
        )
        assertEquals(listOf(7, 8, 9, 10, 11, 3, 2), forward)

        val backward = computePrefetchIndices(
            firstVisibleIndex = 4,
            lastVisibleIndex = 6,
            totalItemsCount = 20,
            aheadCount = 5,
            behindCount = 2,
            scrollingForward = false
        )
        assertEquals(listOf(3, 2, 7, 8, 9, 10, 11), backward)
    }

    @Test
    fun computePrefetchIndices_clampsToListBoundsAndHandlesEmpty() {
        assertEquals(
            emptyList<Int>(),
            computePrefetchIndices(0, 0, totalItemsCount = 0)
        )
        assertEquals(
            emptyList<Int>(),
            computePrefetchIndices(-1, 2, totalItemsCount = 10)
        )
        assertEquals(
            emptyList<Int>(),
            computePrefetchIndices(0, 2, totalItemsCount = 3)
        )
        assertEquals(
            listOf(9, 6, 5),
            computePrefetchIndices(
                firstVisibleIndex = 7,
                lastVisibleIndex = 8,
                totalItemsCount = 10,
                aheadCount = 5,
                behindCount = 2,
                scrollingForward = true
            )
        )
    }

    @Test
    fun collapseHeader_preScrollCollapsesUntilStuckThenPassesToList() {
        // Start expanding -> scroll up by 40px
        val step1 = consumePreScrollForCollapsibleHeader(
            availableY = -40f,
            currentOffsetPx = 0f,
            maxCollapsePx = 200f
        )
        assertEquals(40f, step1.newOffsetPx, 0.001f)
        assertEquals(-40f, step1.consumedY, 0.001f)

        // Partial consume when hitting sticky threshold
        val step2 = consumePreScrollForCollapsibleHeader(
            availableY = -40f,
            currentOffsetPx = 190f,
            maxCollapsePx = 200f
        )
        assertEquals(200f, step2.newOffsetPx, 0.001f)
        assertEquals(-10f, step2.consumedY, 0.001f)

        // Already stuck -> consumes 0 so only cards/table scroll
        val step3 = consumePreScrollForCollapsibleHeader(
            availableY = -40f,
            currentOffsetPx = 200f,
            maxCollapsePx = 200f
        )
        assertEquals(200f, step3.newOffsetPx, 0.001f)
        assertEquals(0f, step3.consumedY, 0.001f)

        // Scrolling down does not pre-consume before list returns to top
        val scrollDownPre = consumePreScrollForCollapsibleHeader(
            availableY = 40f,
            currentOffsetPx = 200f,
            maxCollapsePx = 200f
        )
        assertEquals(200f, scrollDownPre.newOffsetPx, 0.001f)
        assertEquals(0f, scrollDownPre.consumedY, 0.001f)
    }

    @Test
    fun collapseHeader_postScrollExpandsOnlyAfterListReachesTop() {
        val expand = consumePostScrollForCollapsibleHeader(
            availableY = 40f,
            currentOffsetPx = 200f,
            maxCollapsePx = 200f
        )
        assertEquals(160f, expand.newOffsetPx, 0.001f)
        assertEquals(40f, expand.consumedY, 0.001f)

        val clampZero = consumePostScrollForCollapsibleHeader(
            availableY = 80f,
            currentOffsetPx = 30f,
            maxCollapsePx = 200f
        )
        assertEquals(0f, clampZero.newOffsetPx, 0.001f)
        assertEquals(30f, clampZero.consumedY, 0.001f)

        val unmeasured = consumePostScrollForCollapsibleHeader(
            availableY = 40f,
            currentOffsetPx = 0f,
            maxCollapsePx = 0f
        )
        assertEquals(0f, unmeasured.newOffsetPx, 0.001f)
        assertEquals(0f, unmeasured.consumedY, 0.001f)
    }
}
