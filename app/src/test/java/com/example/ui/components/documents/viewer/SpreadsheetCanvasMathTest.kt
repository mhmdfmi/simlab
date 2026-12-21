package com.example.ui.components.documents.viewer

import androidx.compose.ui.graphics.Color
import com.example.domain.documents.SpreadsheetCell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpreadsheetCanvasMathTest {

    @Test
    fun findVisibleIndexRange_returnsOnlyIntersectingIndices() {
        val range = findVisibleIndexRange(
            totalCount = 100,
            scrollOffsetPx = 250f,
            viewportSizePx = 300f,
            sizePxProvider = { 100f }
        )
        // [250, 550) intersects indices 2 (200..300), 3 (300..400), 4 (400..500), 5 (500..600)
        assertEquals(2..5, range)
    }

    @Test
    fun findVisibleIndexRange_emptyWhenScrollBeyondContentOrZeroViewport() {
        assertTrue(findVisibleIndexRange(0, 0f, 300f) { 50f }.isEmpty())
        assertTrue(findVisibleIndexRange(10, 0f, 0f) { 50f }.isEmpty())
        assertTrue(findVisibleIndexRange(5, 600f, 300f) { 100f }.isEmpty())
    }

    @Test
    fun computeFocalZoomScroll_keepsFocalPointAnchoredAndClampsAtZero() {
        // Content point at focal screen 200px with scroll=100px at scale=1.0 is 300px
        val zoomedIn = computeFocalZoomScroll(
            currentScroll = 100f,
            currentScale = 1.0f,
            targetScale = 2.0f,
            focalScreenOffset = 200f,
            maxScroll = 2000f
        )
        // (100 + 200)/1 * 2 - 200 = 400
        assertEquals(400f, zoomedIn, 0.01f)

        // Zooming out to 0.35x near origin must clamp to >= 0f (never negative)
        val zoomedOut = computeFocalZoomScroll(
            currentScroll = 20f,
            currentScale = 1.0f,
            targetScale = 0.35f,
            focalScreenOffset = 150f,
            maxScroll = 2000f
        )
        assertEquals(0f, zoomedOut, 0.001f)
    }

    @Test
    fun resolveTextOverflowEndCol_expandsAcrossBlankCellsAndStopsAtNonBlank() {
        val populated = setOf(0 to 0, 0 to 3, 0 to 5)
        val endCol = resolveTextOverflowEndCol(
            row = 0,
            startCol = 0,
            maxCol = 10,
            isCellNonBlank = { r, c -> (r to c) in populated }
        )
        // Col 1 and 2 are blank; Col 3 has data -> stop at Col 2
        assertEquals(2, endCol)

        val endToEdge = resolveTextOverflowEndCol(
            row = 0,
            startCol = 5,
            maxCol = 8,
            isCellNonBlank = { r, c -> (r to c) in populated }
        )
        assertEquals(8, endToEdge)
    }

    @Test
    fun resolveAdaptiveCellColors_respectsCustomFillContrastAndDarkModeAdaptation() {
        val defaultBg = Color(0xFF0C0F12)
        val defaultFg = Color(0xFFE8EAED)
        val errorBg = Color(0xFF451A1A)
        val errorFg = Color(0xFFFCA5A5)

        // Light teal fill with no explicit text color should automatically use dark readable text
        val lightHeader = SpreadsheetCell(rawInput = "Asset Code", fillColorArgb = 0xFF99F6E4.toInt())
        val (hBg, hFg) = resolveAdaptiveCellColors(lightHeader, true, defaultBg, defaultFg, errorBg, errorFg)
        assertEquals(Color(0xFF99F6E4), hBg)
        assertEquals(Color(0xFF0F172A), hFg)

        // Dark emerald fill with no explicit text color should use crisp light text
        val summaryRow = SpreadsheetCell(rawInput = "GRAND TOTAL", fillColorArgb = 0xFF064E3B.toInt())
        val (_, sFg) = resolveAdaptiveCellColors(summaryRow, true, defaultBg, defaultFg, errorBg, errorFg)
        assertEquals(Color(0xFFF8FAFC), sFg)

        // Explicit pure-black text on unstyled cell in Dark Mode adapts to default light text
        val darkTextUnstyled = SpreadsheetCell(rawInput = "Keyboard", textColorArgb = 0xFF000000.toInt())
        val (_, dFg) = resolveAdaptiveCellColors(darkTextUnstyled, true, defaultBg, defaultFg, errorBg, errorFg)
        assertEquals(defaultFg, dFg)
    }

    @Test
    fun findDividerHitIndex_respectsHitSlopAroundTrailingBorder() {
        // 3 columns of width 100px starting at headerOrigin 40px, scroll 0 -> dividers at 140, 240, 340
        assertEquals(0, findDividerHitIndex(146f, 40f, 0f, 3, 12f) { 100f })
        assertEquals(1, findDividerHitIndex(232f, 40f, 0f, 3, 12f) { 100f })
        assertNull(findDividerHitIndex(190f, 40f, 0f, 3, 12f) { 100f })
    }
}
