package com.example.ui.components.documents.viewer

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.domain.documents.SpreadsheetCell
import com.example.domain.documents.SpreadsheetSheet

internal const val SHEET_MIN_ZOOM = 0.35f
internal const val SHEET_MAX_ZOOM = 3.0f
internal const val SHEET_DEFAULT_COL_WIDTH_DP = 104f
internal const val SHEET_DEFAULT_ROW_HEIGHT_DP = 28f
internal const val SHEET_MIN_COL_WIDTH_DP = 32f
internal const val SHEET_MAX_COL_WIDTH_DP = 480f
internal const val SHEET_MIN_ROW_HEIGHT_DP = 18f
internal const val SHEET_MAX_ROW_HEIGHT_DP = 220f
internal const val SHEET_COL_HEADER_HEIGHT_DP = 26f
internal const val SHEET_ROW_HEADER_WIDTH_DP = 40f
internal const val SHEET_CHAR_TO_DP_FACTOR = 7.5

@Stable
class SpreadsheetCanvasState {
    val colWidthsDp = mutableStateMapOf<Int, Float>()
    val rowHeightsDp = mutableStateMapOf<Int, Float>()

    var scrollOffsetX by mutableFloatStateOf(0f)
    var scrollOffsetY by mutableFloatStateOf(0f)
    var zoomScale by mutableFloatStateOf(1f)

    var selectedRow by mutableIntStateOf(0)
    var selectedCol by mutableIntStateOf(0)

    var resizingColIndex by mutableStateOf<Int?>(null)
    var resizingRowIndex by mutableStateOf<Int?>(null)
    var resizeGuideScreenPosPx by mutableFloatStateOf(0f)
    var resizeLabelText by mutableStateOf("")

    fun syncFromSheet(sheet: SpreadsheetSheet) {
        for (c in sheet.columnWidths.indices) {
            val dp = charsToColWidthDp(sheet.columnWidths[c])
            if (colWidthsDp[c] != dp) {
                colWidthsDp[c] = dp
            }
        }
        // Only update row heights that differ from stored map while not actively dragging
        if (resizingRowIndex == null) {
            for ((r, hDp) in sheet.rowHeightsDp) {
                val clamped = hDp.coerceIn(SHEET_MIN_ROW_HEIGHT_DP, SHEET_MAX_ROW_HEIGHT_DP)
                if (rowHeightsDp[r] != clamped) {
                    rowHeightsDp[r] = clamped
                }
            }
        }
    }

    fun colWidthDp(col: Int): Float =
        (colWidthsDp[col] ?: SHEET_DEFAULT_COL_WIDTH_DP)
            .coerceIn(SHEET_MIN_COL_WIDTH_DP, SHEET_MAX_COL_WIDTH_DP)

    fun rowHeightDp(row: Int): Float =
        (rowHeightsDp[row] ?: SHEET_DEFAULT_ROW_HEIGHT_DP)
            .coerceIn(SHEET_MIN_ROW_HEIGHT_DP, SHEET_MAX_ROW_HEIGHT_DP)

    fun resetView() {
        zoomScale = 1f
        scrollOffsetX = 0f
        scrollOffsetY = 0f
    }

    fun clearResizeIndicator() {
        resizingColIndex = null
        resizingRowIndex = null
        resizeLabelText = ""
    }
}

internal fun charsToColWidthDp(chars: Double): Float {
    if (!chars.isFinite() || chars <= 0.5) return SHEET_DEFAULT_COL_WIDTH_DP
    return (chars * SHEET_CHAR_TO_DP_FACTOR).toFloat().coerceIn(SHEET_MIN_COL_WIDTH_DP, SHEET_MAX_COL_WIDTH_DP)
}

internal fun colWidthDpToChars(dp: Float): Double =
    (dp / SHEET_CHAR_TO_DP_FACTOR).coerceIn(4.0, 90.0)

/**
 * Pure viewport virtualization helper: returns the inclusive range of row or column
 * indices that intersect `[scrollOffsetPx, scrollOffsetPx + viewportSizePx]`.
 */
internal fun findVisibleIndexRange(
    totalCount: Int,
    scrollOffsetPx: Float,
    viewportSizePx: Float,
    sizePxProvider: (Int) -> Float
): IntRange {
    if (totalCount <= 0 || viewportSizePx <= 0f) return IntRange.EMPTY
    val safeScroll = scrollOffsetPx.coerceAtLeast(0f)
    val viewportEnd = safeScroll + viewportSizePx

    var cursor = 0f
    var startIdx = -1
    var endIdx = totalCount - 1

    for (i in 0 until totalCount) {
        val itemSize = sizePxProvider(i).coerceAtLeast(1f)
        val itemEnd = cursor + itemSize
        if (startIdx < 0 && itemEnd > safeScroll) {
            startIdx = i
        }
        if (cursor >= viewportEnd) {
            endIdx = (i - 1).coerceAtLeast(0)
            break
        }
        cursor = itemEnd
    }

    return if (startIdx < 0) IntRange.EMPTY else startIdx..endIdx.coerceAtLeast(startIdx)
}

/**
 * Computes the new scroll offset so that the content coordinate under the pinch
 * focal point stays visually stationary while zooming. Always clamped to `>= 0f`.
 */
internal fun computeFocalZoomScroll(
    currentScroll: Float,
    currentScale: Float,
    targetScale: Float,
    focalScreenOffset: Float,
    maxScroll: Float = Float.MAX_VALUE
): Float {
    if (currentScale <= 0f || targetScale <= 0f) return currentScroll.coerceAtLeast(0f)
    val contentCoordAtFocal = (currentScroll + focalScreenOffset) / currentScale
    val nextScroll = contentCoordAtFocal * targetScale - focalScreenOffset
    val upper = maxScroll.coerceAtLeast(0f)
    return nextScroll.coerceIn(0f, upper)
}

/**
 * Extends a cell's horizontal clip range to the right while adjacent cells are blank.
 * Stops at the last column before the first non-blank neighbor cell (or [maxCol]).
 */
internal fun resolveTextOverflowEndCol(
    row: Int,
    startCol: Int,
    maxCol: Int,
    isCellNonBlank: (row: Int, col: Int) -> Boolean
): Int {
    if (startCol >= maxCol) return startCol.coerceAtLeast(0)
    var endCol = startCol
    for (c in (startCol + 1)..maxCol) {
        if (isCellNonBlank(row, c)) break
        endCol = c
    }
    return endCol
}

/**
 * Computes readable background and foreground colors for a cell, honoring explicit
 * Excel colors while automatically adapting unstyled cells to Light/Dark app themes.
 */
internal fun resolveAdaptiveCellColors(
    cell: SpreadsheetCell,
    isDarkMode: Boolean,
    defaultCellBg: Color,
    defaultTextColor: Color,
    errorBgColor: Color,
    errorTextColor: Color
): Pair<Color, Color> {
    val bgColor = when {
        cell.fillColorArgb != null -> Color(cell.fillColorArgb)
        cell.errorCode != null -> errorBgColor
        else -> defaultCellBg
    }

    val fgColor = when {
        cell.errorCode != null -> errorTextColor
        cell.textColorArgb != null -> {
            val raw = Color(cell.textColorArgb)
            // If an explicit dark text color would become unreadable on an unstyled dark bg, adapt it
            if (cell.fillColorArgb == null && isDarkMode && raw.luminance() < 0.08f) {
                defaultTextColor
            } else if (cell.fillColorArgb == null && !isDarkMode && raw.luminance() > 0.92f) {
                defaultTextColor
            } else {
                raw
            }
        }
        cell.fillColorArgb != null -> {
            if (bgColor.luminance() > 0.45f) Color(0xFF0F172A) else Color(0xFFF8FAFC)
        }
        else -> defaultTextColor
    }

    return bgColor to fgColor
}

/**
 * Returns the column/row index whose trailing divider is closest to [screenPosPx]
 * within `[0, hitSlopPx / 2]`, or `null` if no divider is hit.
 */
internal fun findDividerHitIndex(
    screenPosPx: Float,
    headerOriginPx: Float,
    scrollOffsetPx: Float,
    totalCount: Int,
    halfHitSlopPx: Float,
    sizePxProvider: (Int) -> Float
): Int? {
    var cursor = headerOriginPx - scrollOffsetPx
    var bestIndex: Int? = null
    var bestDist = halfHitSlopPx

    for (i in 0 until totalCount) {
        val itemSize = sizePxProvider(i).coerceAtLeast(1f)
        cursor += itemSize
        if (cursor < headerOriginPx - halfHitSlopPx) continue
        val dist = kotlin.math.abs(screenPosPx - cursor)
        if (dist <= bestDist) {
            bestDist = dist
            bestIndex = i
        }
        if (cursor > screenPosPx + halfHitSlopPx) break
    }
    return bestIndex
}
