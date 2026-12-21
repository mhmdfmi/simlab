package com.example.ui.components.documents.viewer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.documents.CellCoord
import com.example.domain.documents.SpreadsheetCell
import com.example.domain.documents.SpreadsheetCellAlign
import com.example.domain.documents.SpreadsheetRowStyle
import com.example.domain.documents.SpreadsheetSheet
import kotlin.math.abs
import kotlin.math.max

private enum class SheetDragMode {
    NONE,
    RESIZE_COL,
    RESIZE_ROW,
    PAN,
    PINCH_ZOOM
}

private const val DOUBLE_TAP_TIMEOUT_MS = 320L
private const val DIVIDER_HIT_SLOP_DP = 16f
private const val AUTOFIT_MIN_DP = 42f
private const val AUTOFIT_MAX_DP = 320f

private data class SheetCanvasPalette(
    val isDark: Boolean,
    val background: Color,
    val headerBg: Color,
    val cornerBg: Color,
    val selectedHeaderBg: Color,
    val gridLine: Color,
    val headerBorder: Color,
    val defaultText: Color,
    val headerText: Color,
    val selectedAccent: Color,
    val selectedFillTint: Color,
    val errorBg: Color,
    val errorText: Color,
    val scrollbarThumb: Color,
    val resizePillBg: Color,
    val resizePillText: Color
)

@Composable
fun SpreadsheetCanvas(
    sheet: SpreadsheetSheet,
    state: SpreadsheetCanvasState,
    onCellSelected: (row: Int, col: Int) -> Unit,
    onCellDoubleTap: (row: Int, col: Int) -> Unit,
    onColumnWidthCommitted: (col: Int, widthDp: Float) -> Unit,
    onRowHeightCommitted: (row: Int, heightDp: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 256)

    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f
    val palette = remember(isDark, colorScheme) {
        if (isDark) {
            SheetCanvasPalette(
                isDark = true,
                background = Color(0xFF0C0F12),
                headerBg = Color(0xFF1E2226),
                cornerBg = Color(0xFF272C32),
                selectedHeaderBg = colorScheme.primary.copy(alpha = 0.24f),
                gridLine = Color(0xFF2B3036),
                headerBorder = Color(0xFF3A4149),
                defaultText = Color(0xFFE8EAED),
                headerText = Color(0xFFBDC1C6),
                selectedAccent = colorScheme.primary,
                selectedFillTint = colorScheme.primary.copy(alpha = 0.14f),
                errorBg = Color(0xFF451A1A),
                errorText = Color(0xFFFCA5A5),
                scrollbarThumb = Color(0xFF6B7280).copy(alpha = 0.72f),
                resizePillBg = colorScheme.primary,
                resizePillText = colorScheme.onPrimary
            )
        } else {
            SheetCanvasPalette(
                isDark = false,
                background = colorScheme.surface,
                headerBg = colorScheme.surfaceContainerHigh,
                cornerBg = colorScheme.surfaceContainerHighest,
                selectedHeaderBg = colorScheme.primaryContainer.copy(alpha = 0.85f),
                gridLine = colorScheme.outlineVariant.copy(alpha = 0.75f),
                headerBorder = colorScheme.outlineVariant,
                defaultText = colorScheme.onSurface,
                headerText = colorScheme.onSurfaceVariant,
                selectedAccent = colorScheme.primary,
                selectedFillTint = colorScheme.primaryContainer.copy(alpha = 0.28f),
                errorBg = colorScheme.errorContainer.copy(alpha = 0.6f),
                errorText = colorScheme.error,
                scrollbarThumb = colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                resizePillBg = colorScheme.primary,
                resizePillText = colorScheme.onPrimary
            )
        }
    }

    LaunchedEffect(sheet) {
        state.syncFromSheet(sheet)
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var lastDividerTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastDividerTapCol by remember { mutableStateOf<Int?>(null) }

    val rowHeaderWidthPx = with(density) { SHEET_ROW_HEADER_WIDTH_DP.dp.toPx() }
    val colHeaderHeightPx = with(density) { SHEET_COL_HEADER_HEIGHT_DP.dp.toPx() }
    val halfDividerHitSlopPx = with(density) { (DIVIDER_HIT_SLOP_DP / 2f).dp.toPx() }
    val cellHPaddingPx = with(density) { 6.dp.toPx() }

    val currentSheet by rememberUpdatedState(sheet)
    val currentOnCellSelected by rememberUpdatedState(onCellSelected)
    val currentOnCellDoubleTap by rememberUpdatedState(onCellDoubleTap)
    val currentOnColCommitted by rememberUpdatedState(onColumnWidthCommitted)
    val currentOnRowCommitted by rememberUpdatedState(onRowHeightCommitted)

    fun colWidthPx(col: Int, scale: Float = state.zoomScale): Float =
        with(density) { (state.colWidthDp(col) * scale).dp.toPx() }

    fun rowHeightPx(row: Int, scale: Float = state.zoomScale): Float =
        with(density) { (state.rowHeightDp(row) * scale).dp.toPx() }

    fun displayColCount(scale: Float = state.zoomScale): Int {
        val contentW = (viewportSize.width - rowHeaderWidthPx).coerceAtLeast(1f)
        val minWidth = with(density) { (SHEET_DEFAULT_COL_WIDTH_DP * scale).dp.toPx() }.coerceAtLeast(24f)
        val neededToFill = ((contentW + state.scrollOffsetX) / minWidth).toInt() + 2
        return max(currentSheet.colCount, neededToFill).coerceAtMost(260)
    }

    fun displayRowCount(scale: Float = state.zoomScale): Int {
        val contentH = (viewportSize.height - colHeaderHeightPx).coerceAtLeast(1f)
        val minHeight = with(density) { (SHEET_DEFAULT_ROW_HEIGHT_DP * scale).dp.toPx() }.coerceAtLeast(14f)
        val neededToFill = ((contentH + state.scrollOffsetY) / minHeight).toInt() + 2
        return max(currentSheet.rowCount, neededToFill).coerceAtMost(2000)
    }

    fun totalContentWidthPx(cols: Int, scale: Float = state.zoomScale): Float {
        var sum = 0f
        for (c in 0 until cols) sum += colWidthPx(c, scale)
        return sum
    }

    fun totalContentHeightPx(rows: Int, scale: Float = state.zoomScale): Float {
        var sum = 0f
        for (r in 0 until rows) sum += rowHeightPx(r, scale)
        return sum
    }

    fun colLeftPx(col: Int, scale: Float = state.zoomScale): Float {
        var x = 0f
        for (c in 0 until col) x += colWidthPx(c, scale)
        return x
    }

    fun rowTopPx(row: Int, scale: Float = state.zoomScale): Float {
        var y = 0f
        for (r in 0 until row) y += rowHeightPx(r, scale)
        return y
    }

    fun maxScrollX(cols: Int, scale: Float = state.zoomScale): Float {
        val viewportW = (viewportSize.width - rowHeaderWidthPx).coerceAtLeast(0f)
        val extraRoom = with(density) { 48.dp.toPx() }
        return (totalContentWidthPx(cols, scale) - viewportW + extraRoom).coerceAtLeast(0f)
    }

    fun maxScrollY(rows: Int, scale: Float = state.zoomScale): Float {
        val viewportH = (viewportSize.height - colHeaderHeightPx).coerceAtLeast(0f)
        val extraRoom = with(density) { 64.dp.toPx() }
        return (totalContentHeightPx(rows, scale) - viewportH + extraRoom).coerceAtLeast(0f)
    }

    fun hitTestCol(screenX: Float): Int {
        val contentX = screenX - rowHeaderWidthPx + state.scrollOffsetX
        var cursor = 0f
        val cols = displayColCount()
        for (c in 0 until cols) {
            val w = colWidthPx(c)
            if (contentX < cursor + w) return c
            cursor += w
        }
        return (cols - 1).coerceAtLeast(0)
    }

    fun hitTestRow(screenY: Float): Int {
        val contentY = screenY - colHeaderHeightPx + state.scrollOffsetY
        var cursor = 0f
        val rows = displayRowCount()
        for (r in 0 until rows) {
            val h = rowHeightPx(r)
            if (contentY < cursor + h) return r
            cursor += h
        }
        return (rows - 1).coerceAtLeast(0)
    }

    fun autoFitColumn(col: Int) {
        val activeSheet = currentSheet
        val colCells = activeSheet.cells.entries.filter { it.key.col == col }
        if (colCells.isEmpty()) return

        // Prefer non-overflowing table cells so a long Row-1 report title doesn't bloat Col A
        val nonBannerCells = colCells.filter { (coord, cell) ->
            val text = cell.displayText
            val isBanner = cell.style == SpreadsheetRowStyle.TITLE || cell.style == SpreadsheetRowStyle.META
            val rightEmpty = !isCellNonBlank(activeSheet, coord.row, col + 1)
            !(isBanner && rightEmpty && text.length > 22)
        }.ifEmpty { colCells }

        var maxTextWidthPx = 0f
        val baseStyle = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Normal)
        val boldStyle = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        for ((_, cell) in nonBannerCells) {
            val txt = cell.displayText
            if (txt.isEmpty()) continue
            val isBold = cell.bold || cell.style == SpreadsheetRowStyle.HEADER || cell.style == SpreadsheetRowStyle.SUMMARY
            val measured = textMeasurer.measure(
                text = txt,
                style = if (isBold) boldStyle else baseStyle,
                maxLines = 1,
                softWrap = false
            )
            if (measured.size.width > maxTextWidthPx) {
                maxTextWidthPx = measured.size.width.toFloat()
            }
        }
        val fitDp = with(density) { maxTextWidthPx.toDp().value } + 18f
        val clampedDp = fitDp.coerceIn(AUTOFIT_MIN_DP, AUTOFIT_MAX_DP)
        state.colWidthsDp[col] = clampedDp
        currentOnColCommitted(col, clampedDp)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val touchSlop = viewConfig.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        val downTime = down.uptimeMillis
                        val colsAtDown = displayColCount()
                        val rowsAtDown = displayRowCount()

                        val inColHeader = downPos.y < colHeaderHeightPx && downPos.x >= rowHeaderWidthPx
                        val inRowHeader = downPos.x < rowHeaderWidthPx && downPos.y >= colHeaderHeightPx

                        var dragMode = SheetDragMode.NONE
                        var activeResizeIdx = -1
                        var resizeStartPosPx = 0f
                        var resizeStartDp = 0f
                        var movedBeyondSlop = false
                        var sawMultiTouch = false
                        var lastSinglePos = downPos

                        if (inColHeader) {
                            val hitColDivider = findDividerHitIndex(
                                screenPosPx = downPos.x,
                                headerOriginPx = rowHeaderWidthPx,
                                scrollOffsetPx = state.scrollOffsetX,
                                totalCount = colsAtDown,
                                halfHitSlopPx = halfDividerHitSlopPx,
                                sizePxProvider = { colWidthPx(it) }
                            )
                            if (hitColDivider != null) {
                                if (lastDividerTapCol == hitColDivider &&
                                    (downTime - lastDividerTapTimeMs) <= DOUBLE_TAP_TIMEOUT_MS
                                ) {
                                    autoFitColumn(hitColDivider)
                                    lastDividerTapCol = null
                                    lastDividerTapTimeMs = 0L
                                    down.consume()
                                    return@awaitEachGesture
                                }
                                lastDividerTapCol = hitColDivider
                                lastDividerTapTimeMs = downTime
                                dragMode = SheetDragMode.RESIZE_COL
                                activeResizeIdx = hitColDivider
                                resizeStartPosPx = downPos.x
                                resizeStartDp = state.colWidthDp(hitColDivider)
                                val dividerX = rowHeaderWidthPx + colLeftPx(hitColDivider + 1) - state.scrollOffsetX
                                state.resizingColIndex = hitColDivider
                                state.resizeGuideScreenPosPx = dividerX
                                state.resizeLabelText = "${resizeStartDp.toInt()} dp"
                            }
                        } else if (inRowHeader) {
                            val hitRowDivider = findDividerHitIndex(
                                screenPosPx = downPos.y,
                                headerOriginPx = colHeaderHeightPx,
                                scrollOffsetPx = state.scrollOffsetY,
                                totalCount = rowsAtDown,
                                halfHitSlopPx = halfDividerHitSlopPx,
                                sizePxProvider = { rowHeightPx(it) }
                            )
                            if (hitRowDivider != null) {
                                dragMode = SheetDragMode.RESIZE_ROW
                                activeResizeIdx = hitRowDivider
                                resizeStartPosPx = downPos.y
                                resizeStartDp = state.rowHeightDp(hitRowDivider)
                                val dividerY = colHeaderHeightPx + rowTopPx(hitRowDivider + 1) - state.scrollOffsetY
                                state.resizingRowIndex = hitRowDivider
                                state.resizeGuideScreenPosPx = dividerY
                                state.resizeLabelText = "${resizeStartDp.toInt()} dp"
                            }
                        }

                        var prevCentroid = downPos
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedChanges = event.changes.filter { it.pressed }
                            if (pressedChanges.isEmpty()) break

                            if (pressedChanges.size >= 2 && dragMode != SheetDragMode.RESIZE_COL && dragMode != SheetDragMode.RESIZE_ROW) {
                                sawMultiTouch = true
                                dragMode = SheetDragMode.PINCH_ZOOM
                                val zoomChange = event.calculateZoom()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val prevC = event.calculateCentroid(useCurrent = false)
                                val scaleBefore = state.zoomScale
                                val scaleAfter = (scaleBefore * zoomChange).coerceIn(SHEET_MIN_ZOOM, SHEET_MAX_ZOOM)

                                val focalX = (centroid.x - rowHeaderWidthPx).coerceAtLeast(0f)
                                val focalY = (centroid.y - colHeaderHeightPx).coerceAtLeast(0f)
                                val colsNow = displayColCount(scaleAfter)
                                val rowsNow = displayRowCount(scaleAfter)

                                // Apply focal zoom first, then apply centroid pan delta
                                val panDx = if (prevC != Offset.Unspecified && centroid != Offset.Unspecified) centroid.x - prevC.x else 0f
                                val panDy = if (prevC != Offset.Unspecified && centroid != Offset.Unspecified) centroid.y - prevC.y else 0f

                                state.zoomScale = scaleAfter
                                state.scrollOffsetX = (
                                    computeFocalZoomScroll(
                                        currentScroll = state.scrollOffsetX,
                                        currentScale = scaleBefore,
                                        targetScale = scaleAfter,
                                        focalScreenOffset = focalX,
                                        maxScroll = maxScrollX(colsNow, scaleAfter)
                                    ) - panDx
                                ).coerceIn(0f, maxScrollX(colsNow, scaleAfter))
                                state.scrollOffsetY = (
                                    computeFocalZoomScroll(
                                        currentScroll = state.scrollOffsetY,
                                        currentScale = scaleBefore,
                                        targetScale = scaleAfter,
                                        focalScreenOffset = focalY,
                                        maxScroll = maxScrollY(rowsNow, scaleAfter)
                                    ) - panDy
                                ).coerceIn(0f, maxScrollY(rowsNow, scaleAfter))

                                prevCentroid = centroid
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                continue
                            }

                            val change = pressedChanges.first()
                            when (dragMode) {
                                SheetDragMode.RESIZE_COL -> {
                                    val deltaPx = change.position.x - resizeStartPosPx
                                    val deltaDp = with(density) { (deltaPx / state.zoomScale).toDp().value }
                                    val nextDp = (resizeStartDp + deltaDp).coerceIn(SHEET_MIN_COL_WIDTH_DP, SHEET_MAX_COL_WIDTH_DP)
                                    state.colWidthsDp[activeResizeIdx] = nextDp
                                    val dividerX = rowHeaderWidthPx + colLeftPx(activeResizeIdx + 1) - state.scrollOffsetX
                                    state.resizeGuideScreenPosPx = dividerX
                                    state.resizeLabelText = "${nextDp.toInt()} dp"
                                    movedBeyondSlop = true
                                    change.consume()
                                }
                                SheetDragMode.RESIZE_ROW -> {
                                    val deltaPx = change.position.y - resizeStartPosPx
                                    val deltaDp = with(density) { (deltaPx / state.zoomScale).toDp().value }
                                    val nextDp = (resizeStartDp + deltaDp).coerceIn(SHEET_MIN_ROW_HEIGHT_DP, SHEET_MAX_ROW_HEIGHT_DP)
                                    state.rowHeightsDp[activeResizeIdx] = nextDp
                                    val dividerY = colHeaderHeightPx + rowTopPx(activeResizeIdx + 1) - state.scrollOffsetY
                                    state.resizeGuideScreenPosPx = dividerY
                                    state.resizeLabelText = "${nextDp.toInt()} dp"
                                    movedBeyondSlop = true
                                    change.consume()
                                }
                                SheetDragMode.PINCH_ZOOM -> {
                                    // Transitioned from 2 fingers back to 1: keep absorbing safely until lift
                                    val dx = change.position.x - prevCentroid.x
                                    val dy = change.position.y - prevCentroid.y
                                    prevCentroid = change.position
                                    val colsNow = displayColCount()
                                    val rowsNow = displayRowCount()
                                    state.scrollOffsetX = (state.scrollOffsetX - dx).coerceIn(0f, maxScrollX(colsNow))
                                    state.scrollOffsetY = (state.scrollOffsetY - dy).coerceIn(0f, maxScrollY(rowsNow))
                                    change.consume()
                                }
                                else -> {
                                    val dist = (change.position - downPos).getDistance()
                                    if (!movedBeyondSlop && dist > touchSlop && !sawMultiTouch) {
                                        movedBeyondSlop = true
                                        dragMode = SheetDragMode.PAN
                                    }
                                    if (dragMode == SheetDragMode.PAN) {
                                        val dx = change.position.x - lastSinglePos.x
                                        val dy = change.position.y - lastSinglePos.y
                                        val colsNow = displayColCount()
                                        val rowsNow = displayRowCount()
                                        state.scrollOffsetX = (state.scrollOffsetX - dx).coerceIn(0f, maxScrollX(colsNow))
                                        state.scrollOffsetY = (state.scrollOffsetY - dy).coerceIn(0f, maxScrollY(rowsNow))
                                        change.consume()
                                    }
                                    lastSinglePos = change.position
                                }
                            }
                        }

                        // Gesture ended: commit resize or resolve tap / double-tap
                        when (dragMode) {
                            SheetDragMode.RESIZE_COL -> {
                                if (activeResizeIdx >= 0) {
                                    currentOnColCommitted(activeResizeIdx, state.colWidthDp(activeResizeIdx))
                                }
                                state.clearResizeIndicator()
                            }
                            SheetDragMode.RESIZE_ROW -> {
                                if (activeResizeIdx >= 0) {
                                    currentOnRowCommitted(activeResizeIdx, state.rowHeightDp(activeResizeIdx))
                                }
                                state.clearResizeIndicator()
                            }
                            SheetDragMode.NONE -> {
                                if (!sawMultiTouch && !movedBeyondSlop) {
                                    if (inColHeader) {
                                        val tappedCol = hitTestCol(downPos.x)
                                        state.selectedCol = tappedCol
                                        currentOnCellSelected(state.selectedRow, tappedCol)
                                    } else if (inRowHeader) {
                                        val tappedRow = hitTestRow(downPos.y)
                                        state.selectedRow = tappedRow
                                        currentOnCellSelected(tappedRow, state.selectedCol)
                                    } else if (downPos.x >= rowHeaderWidthPx && downPos.y >= colHeaderHeightPx) {
                                        val tappedRow = hitTestRow(downPos.y)
                                        val tappedCol = hitTestCol(downPos.x)
                                        val tapCoord = tappedRow to tappedCol
                                        val isDoubleTap = lastTapCell == tapCoord &&
                                            (downTime - lastTapTimeMs) <= DOUBLE_TAP_TIMEOUT_MS
                                        state.selectedRow = tappedRow
                                        state.selectedCol = tappedCol
                                        currentOnCellSelected(tappedRow, tappedCol)
                                        if (isDoubleTap) {
                                            lastTapCell = null
                                            lastTapTimeMs = 0L
                                            currentOnCellDoubleTap(tappedRow, tappedCol)
                                        } else {
                                            lastTapCell = tapCoord
                                            lastTapTimeMs = downTime
                                        }
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
        ) {
            val scale = state.zoomScale
            val contentW = (size.width - rowHeaderWidthPx).coerceAtLeast(0f)
            val contentH = (size.height - colHeaderHeightPx).coerceAtLeast(0f)
            if (contentW <= 0f || contentH <= 0f) return@Canvas

            val totalCols = displayColCount(scale)
            val totalRows = displayRowCount(scale)

            val visibleCols = findVisibleIndexRange(totalCols, state.scrollOffsetX, contentW) { colWidthPx(it, scale) }
            val visibleRows = findVisibleIndexRange(totalRows, state.scrollOffsetY, contentH) { rowHeightPx(it, scale) }
            if (visibleCols.isEmpty() || visibleRows.isEmpty()) return@Canvas

            // Precompute cumulative left/top screen coordinates for visible cols & rows
            val colLeftMap = HashMap<Int, Float>(visibleCols.count() + 1)
            val colWidthMap = HashMap<Int, Float>(visibleCols.count())
            var curX = rowHeaderWidthPx - state.scrollOffsetX + colLeftPx(visibleCols.first, scale)
            for (c in visibleCols) {
                val w = colWidthPx(c, scale)
                colLeftMap[c] = curX
                colWidthMap[c] = w
                curX += w
            }

            val rowTopMap = HashMap<Int, Float>(visibleRows.count() + 1)
            val rowHeightMap = HashMap<Int, Float>(visibleRows.count())
            var curY = colHeaderHeightPx - state.scrollOffsetY + rowTopPx(visibleRows.first, scale)
            for (r in visibleRows) {
                val h = rowHeightPx(r, scale)
                rowTopMap[r] = curY
                rowHeightMap[r] = h
                curY += h
            }

            // 1. Fixed viewport background
            drawRect(color = palette.background, size = size)

            // 2. Main grid layer clipped strictly below headers and right of row headers
            clipRect(left = rowHeaderWidthPx, top = colHeaderHeightPx, right = size.width, bottom = size.height) {
                // 2a. Custom cell fills
                for (r in visibleRows) {
                    val y = rowTopMap[r] ?: continue
                    val h = rowHeightMap[r] ?: continue
                    for (c in visibleCols) {
                        val x = colLeftMap[c] ?: continue
                        val w = colWidthMap[c] ?: continue
                        val cell = sheet.cells[CellCoord(r, c)] ?: continue
                        val (bg, _) = resolveAdaptiveCellColors(
                            cell = cell,
                            isDarkMode = palette.isDark,
                            defaultCellBg = palette.background,
                            defaultTextColor = palette.defaultText,
                            errorBgColor = palette.errorBg,
                            errorTextColor = palette.errorText
                        )
                        if (bg != palette.background) {
                            drawRect(color = bg, topLeft = Offset(x, y), size = Size(w, h))
                        }
                    }
                }

                // 2b. Hairline vertical & horizontal grid lines
                val gridStroke = 1f
                val gridBottom = minOf(size.height, curY)
                val gridRight = minOf(size.width, curX)
                for (c in visibleCols) {
                    val x = (colLeftMap[c] ?: continue) + (colWidthMap[c] ?: 0f)
                    drawLine(palette.gridLine, Offset(x, colHeaderHeightPx), Offset(x, gridBottom), strokeWidth = gridStroke)
                }
                for (r in visibleRows) {
                    val y = (rowTopMap[r] ?: continue) + (rowHeightMap[r] ?: 0f)
                    drawLine(palette.gridLine, Offset(rowHeaderWidthPx, y), Offset(gridRight, y), strokeWidth = gridStroke)
                }

                // 2c. Text pass with dynamic rightward overflow across blank neighbor cells
                for (r in visibleRows) {
                    val y = rowTopMap[r] ?: continue
                    val h = rowHeightMap[r] ?: continue

                    // Include any non-blank cell to the left of visibleCols.first that could overflow into view
                    val leftOverflowOrigins = sheet.cells.keys
                        .filter { it.row == r && it.col < visibleCols.first }
                        .map { it.col }
                        .sorted()
                    val colsToDrawText = leftOverflowOrigins + visibleCols.toList()

                    for (c in colsToDrawText) {
                        val cell = sheet.cells[CellCoord(r, c)] ?: continue
                        val text = cell.displayText
                        if (text.isEmpty()) continue

                        val x = if (c in colLeftMap) {
                            colLeftMap[c]!!
                        } else {
                            rowHeaderWidthPx - state.scrollOffsetX + colLeftPx(c, scale)
                        }
                        val w = colWidthMap[c] ?: colWidthPx(c, scale)

                        val isNumericAuto = cell.align == SpreadsheetCellAlign.AUTO &&
                            (cell.numericValue != null || cell.isFormula) &&
                            cell.style != SpreadsheetRowStyle.HEADER
                        val effectiveAlign = when (cell.align) {
                            SpreadsheetCellAlign.LEFT -> SpreadsheetCellAlign.LEFT
                            SpreadsheetCellAlign.CENTER -> SpreadsheetCellAlign.CENTER
                            SpreadsheetCellAlign.RIGHT -> SpreadsheetCellAlign.RIGHT
                            SpreadsheetCellAlign.AUTO -> if (isNumericAuto) SpreadsheetCellAlign.RIGHT else SpreadsheetCellAlign.LEFT
                        }

                        // Expand clipRect rightward for left-aligned text crossing empty cells
                        val clipRight = if (effectiveAlign == SpreadsheetCellAlign.LEFT) {
                            val endCol = resolveTextOverflowEndCol(
                                row = r,
                                startCol = c,
                                maxCol = totalCols - 1,
                                isCellNonBlank = { row, col -> isCellNonBlank(sheet, row, col) }
                            )
                            var overflowRight = x + w
                            for (oc in (c + 1)..endCol) {
                                overflowRight += colWidthMap[oc] ?: colWidthPx(oc, scale)
                            }
                            overflowRight
                        } else {
                            x + w
                        }

                        if (clipRight <= rowHeaderWidthPx || x >= size.width) continue

                        val (_, fgColor) = resolveAdaptiveCellColors(
                            cell = cell,
                            isDarkMode = palette.isDark,
                            defaultCellBg = palette.background,
                            defaultTextColor = palette.defaultText,
                            errorBgColor = palette.errorBg,
                            errorTextColor = palette.errorText
                        )

                        val baseSizeSp = cell.fontSizeSp ?: when (cell.style) {
                            SpreadsheetRowStyle.TITLE -> 13f
                            SpreadsheetRowStyle.HEADER, SpreadsheetRowStyle.SUMMARY -> 11.5f
                            else -> 11.2f
                        }
                        val scaledFontSp = (baseSizeSp * scale).coerceIn(5.0f, 42.0f)
                        val fontWeight = when {
                            cell.bold -> FontWeight.Bold
                            cell.style == SpreadsheetRowStyle.TITLE ||
                                cell.style == SpreadsheetRowStyle.HEADER ||
                                cell.style == SpreadsheetRowStyle.SUMMARY -> FontWeight.Bold
                            else -> FontWeight.Normal
                        }
                        val layoutResult = textMeasurer.measure(
                            text = text,
                            style = TextStyle(
                                color = fgColor,
                                fontSize = scaledFontSp.sp,
                                fontWeight = fontWeight,
                                fontStyle = if (cell.italic) FontStyle.Italic else FontStyle.Normal,
                                fontFeatureSettings = if (cell.numericValue != null || cell.isFormula) "tnum" else null
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )

                        val padX = (cellHPaddingPx * scale).coerceIn(2f, 10f)
                        val drawX = when (effectiveAlign) {
                            SpreadsheetCellAlign.CENTER -> x + (w - layoutResult.size.width) / 2f
                            SpreadsheetCellAlign.RIGHT -> x + w - padX - layoutResult.size.width
                            else -> x + padX
                        }
                        val drawY = y + (h - layoutResult.size.height) / 2f

                        val safeClipLeft = maxOf(x, rowHeaderWidthPx)
                        val safeClipRight = minOf(clipRight, size.width)
                        if (safeClipRight > safeClipLeft && (y + h) > y) {
                            // Clear hairline gridlines underneath overflowing custom banner text if unstyled neighbor
                            clipRect(left = safeClipLeft, top = y, right = safeClipRight, bottom = y + h) {
                                drawText(
                                    textLayoutResult = layoutResult,
                                    topLeft = Offset(drawX, drawY)
                                )
                            }
                        }
                    }
                }

                // 2d. Active cell selection frame + corner fill handle dot
                val selR = state.selectedRow
                val selC = state.selectedCol
                if (selR in visibleRows && selC in visibleCols) {
                    val sx = colLeftMap[selC] ?: 0f
                    val sy = rowTopMap[selR] ?: 0f
                    val sw = colWidthMap[selC] ?: 0f
                    val sh = rowHeightMap[selR] ?: 0f
                    drawRect(
                        color = palette.selectedFillTint,
                        topLeft = Offset(sx, sy),
                        size = Size(sw, sh)
                    )
                    drawRect(
                        color = palette.selectedAccent,
                        topLeft = Offset(sx + 1f, sy + 1f),
                        size = Size((sw - 2f).coerceAtLeast(0f), (sh - 2f).coerceAtLeast(0f)),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = palette.selectedAccent,
                        radius = 3.5.dp.toPx(),
                        center = Offset(sx + sw - 1f, sy + sh - 1f)
                    )
                }
            }

            // 3. Sticky Column Headers (A, B, C...)
            clipRect(left = rowHeaderWidthPx, top = 0f, right = size.width, bottom = colHeaderHeightPx) {
                drawRect(
                    color = palette.headerBg,
                    topLeft = Offset(rowHeaderWidthPx, 0f),
                    size = Size(contentW, colHeaderHeightPx)
                )
                for (c in visibleCols) {
                    val x = colLeftMap[c] ?: continue
                    val w = colWidthMap[c] ?: continue
                    val isColSelected = c == state.selectedCol
                    if (isColSelected) {
                        drawRect(
                            color = palette.selectedHeaderBg,
                            topLeft = Offset(x, 0f),
                            size = Size(w, colHeaderHeightPx)
                        )
                    }
                    val label = CellCoord.columnIndexToLetters(c)
                    val measured = textMeasurer.measure(
                        text = label,
                        style = TextStyle(
                            color = if (isColSelected) palette.selectedAccent else palette.headerText,
                            fontSize = 10.5.sp,
                            fontWeight = if (isColSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    clipRect(left = x, top = 0f, right = x + w, bottom = colHeaderHeightPx) {
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x + (w - measured.size.width) / 2f,
                                (colHeaderHeightPx - measured.size.height) / 2f
                            )
                        )
                    }
                    drawLine(
                        color = if (state.resizingColIndex == c) palette.selectedAccent else palette.headerBorder,
                        start = Offset(x + w, 4f),
                        end = Offset(x + w, colHeaderHeightPx - 4f),
                        strokeWidth = if (state.resizingColIndex == c) 3f else 1.2f
                    )
                }
                drawLine(
                    color = palette.headerBorder,
                    start = Offset(rowHeaderWidthPx, colHeaderHeightPx - 0.5f),
                    end = Offset(size.width, colHeaderHeightPx - 0.5f),
                    strokeWidth = 1.2f
                )
            }

            // 4. Sticky Row Headers (1, 2, 3...)
            clipRect(left = 0f, top = colHeaderHeightPx, right = rowHeaderWidthPx, bottom = size.height) {
                drawRect(
                    color = palette.headerBg,
                    topLeft = Offset(0f, colHeaderHeightPx),
                    size = Size(rowHeaderWidthPx, contentH)
                )
                for (r in visibleRows) {
                    val y = rowTopMap[r] ?: continue
                    val h = rowHeightMap[r] ?: continue
                    val isRowSelected = r == state.selectedRow
                    if (isRowSelected) {
                        drawRect(
                            color = palette.selectedHeaderBg,
                            topLeft = Offset(0f, y),
                            size = Size(rowHeaderWidthPx, h)
                        )
                    }
                    val label = (r + 1).toString()
                    val measured = textMeasurer.measure(
                        text = label,
                        style = TextStyle(
                            color = if (isRowSelected) palette.selectedAccent else palette.headerText,
                            fontSize = 10.sp,
                            fontWeight = if (isRowSelected) FontWeight.Bold else FontWeight.Normal,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1
                    )
                    clipRect(left = 0f, top = y, right = rowHeaderWidthPx, bottom = y + h) {
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                (rowHeaderWidthPx - measured.size.width) / 2f,
                                y + (h - measured.size.height) / 2f
                            )
                        )
                    }
                    drawLine(
                        color = if (state.resizingRowIndex == r) palette.selectedAccent else palette.headerBorder,
                        start = Offset(0f, y + h),
                        end = Offset(rowHeaderWidthPx, y + h),
                        strokeWidth = if (state.resizingRowIndex == r) 3f else 1.2f
                    )
                }
                drawLine(
                    color = palette.headerBorder,
                    start = Offset(rowHeaderWidthPx - 0.5f, colHeaderHeightPx),
                    end = Offset(rowHeaderWidthPx - 0.5f, size.height),
                    strokeWidth = 1.2f
                )
            }

            // 5. Sticky top-left corner box
            drawRect(
                color = palette.cornerBg,
                topLeft = Offset.Zero,
                size = Size(rowHeaderWidthPx, colHeaderHeightPx)
            )
            drawLine(
                color = palette.headerBorder,
                start = Offset(rowHeaderWidthPx - 0.5f, 0f),
                end = Offset(rowHeaderWidthPx - 0.5f, colHeaderHeightPx),
                strokeWidth = 1.2f
            )
            drawLine(
                color = palette.headerBorder,
                start = Offset(0f, colHeaderHeightPx - 0.5f),
                end = Offset(rowHeaderWidthPx, colHeaderHeightPx - 0.5f),
                strokeWidth = 1.2f
            )

            // 6. Live resize guide line & dimension pill
            drawResizeGuide(state, palette, textMeasurer)

            // 7. Subtle Google Sheets-style scrollbars
            drawScrollbars(
                contentW = contentW,
                contentH = contentH,
                rowHeaderWidthPx = rowHeaderWidthPx,
                colHeaderHeightPx = colHeaderHeightPx,
                totalW = totalContentWidthPx(totalCols, scale),
                totalH = totalContentHeightPx(totalRows, scale),
                scrollX = state.scrollOffsetX,
                scrollY = state.scrollOffsetY,
                thumbColor = palette.scrollbarThumb
            )
        }
    }
}

private fun isCellNonBlank(sheet: SpreadsheetSheet, row: Int, col: Int): Boolean {
    val cell = sheet.cells[CellCoord(row, col)] ?: return false
    return cell.rawInput.isNotBlank() || cell.displayText.isNotBlank()
}

private fun DrawScope.drawResizeGuide(
    state: SpreadsheetCanvasState,
    palette: SheetCanvasPalette,
    textMeasurer: TextMeasurer
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
    if (state.resizingColIndex != null) {
        val gx = state.resizeGuideScreenPosPx.coerceIn(0f, size.width)
        drawLine(
            color = palette.selectedAccent,
            start = Offset(gx, 0f),
            end = Offset(gx, size.height),
            strokeWidth = 2.dp.toPx(),
            pathEffect = dash
        )
        drawDimensionPill(state.resizeLabelText, Offset(gx - 28.dp.toPx(), 30.dp.toPx()), palette, textMeasurer)
    } else if (state.resizingRowIndex != null) {
        val gy = state.resizeGuideScreenPosPx.coerceIn(0f, size.height)
        drawLine(
            color = palette.selectedAccent,
            start = Offset(0f, gy),
            end = Offset(size.width, gy),
            strokeWidth = 2.dp.toPx(),
            pathEffect = dash
        )
        drawDimensionPill(state.resizeLabelText, Offset(46.dp.toPx(), (gy - 26.dp.toPx()).coerceAtLeast(4f)), palette, textMeasurer)
    }
}

private fun DrawScope.drawDimensionPill(
    text: String,
    origin: Offset,
    palette: SheetCanvasPalette,
    textMeasurer: TextMeasurer
) {
    if (text.isEmpty()) return
    val measured = textMeasurer.measure(
        text = text,
        style = TextStyle(color = palette.resizePillText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    )
    val padH = 8.dp.toPx()
    val padV = 4.dp.toPx()
    val w = measured.size.width + padH * 2f
    val h = measured.size.height + padV * 2f
    val safeX = origin.x.coerceIn(4f, (size.width - w - 4f).coerceAtLeast(4f))
    val safeY = origin.y.coerceIn(4f, (size.height - h - 4f).coerceAtLeast(4f))
    drawRoundRect(
        color = palette.resizePillBg,
        topLeft = Offset(safeX, safeY),
        size = Size(w, h),
        cornerRadius = CornerRadius(h / 2f, h / 2f)
    )
    drawText(textLayoutResult = measured, topLeft = Offset(safeX + padH, safeY + padV))
}

private fun DrawScope.drawScrollbars(
    contentW: Float,
    contentH: Float,
    rowHeaderWidthPx: Float,
    colHeaderHeightPx: Float,
    totalW: Float,
    totalH: Float,
    scrollX: Float,
    scrollY: Float,
    thumbColor: Color
) {
    val thickness = 3.5.dp.toPx()
    val margin = 3.dp.toPx()
    if (totalW > contentW + 2f) {
        val ratio = (contentW / totalW).coerceIn(0.08f, 1f)
        val thumbW = contentW * ratio
        val maxScrollX = (totalW - contentW).coerceAtLeast(1f)
        val travel = (contentW - thumbW).coerceAtLeast(0f)
        val tx = rowHeaderWidthPx + (scrollX / maxScrollX).coerceIn(0f, 1f) * travel
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(tx, size.height - thickness - margin),
            size = Size(thumbW, thickness),
            cornerRadius = CornerRadius(thickness, thickness)
        )
    }
    if (totalH > contentH + 2f) {
        val ratio = (contentH / totalH).coerceIn(0.08f, 1f)
        val thumbH = contentH * ratio
        val maxScrollY = (totalH - contentH).coerceAtLeast(1f)
        val travel = (contentH - thumbH).coerceAtLeast(0f)
        val ty = colHeaderHeightPx + (scrollY / maxScrollY).coerceIn(0f, 1f) * travel
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(size.width - thickness - margin, ty),
            size = Size(thickness, thumbH),
            cornerRadius = CornerRadius(thickness, thickness)
        )
    }
}
