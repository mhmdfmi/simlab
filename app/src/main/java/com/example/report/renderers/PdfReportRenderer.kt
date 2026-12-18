package com.example.report.renderers

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.example.report.shared.CellAlign
import com.example.report.shared.CellParagraph
import com.example.report.shared.InfoGridRow
import com.example.report.shared.Orientation
import com.example.report.shared.ReportBlock
import com.example.report.shared.ReportCell
import com.example.report.shared.ReportDocument
import com.example.report.shared.ReportPalette
import com.example.report.shared.SignerMode
import com.example.report.shared.TableRow
import com.example.report.shared.VerticalAlign

object PdfReportRenderer {

    private const val PT_PER_CM = 28.346457f
    private const val PAGE_SHORT_PT = 595
    private const val PAGE_LONG_PT = 842
    private const val CELL_PAD_H_PT = 4.5f
    private const val CELL_PAD_V_PT = 3.5f
    private const val FOOTER_RESERVE_PT = 22f

    private data class GridPlacedCell(
        val rowIdx: Int,
        val colStart: Int,
        val rowSpan: Int,
        val colSpan: Int,
        val cell: ReportCell
    )

    private data class PreparedRow(
        val tableRow: TableRow,
        val colWidthsPt: List<Float>,
        val heightPt: Float,
        val layouts: List<Pair<Int, StaticLayout?>> // (colStartIndex, StaticLayout) or colSpan handled per cell
    )

    suspend fun render(document: ReportDocument, outFile: File): Int = withContext(Dispatchers.Default) {
        val decodedBitmaps = linkedMapOf<String, Bitmap>()
        val pdfDocument = PdfDocument()
        try {
            for ((key, bytes) in document.images) {
                if (bytes.isNotEmpty()) {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bmp ->
                        decodedBitmaps[key] = bmp
                    }
                }
            }

            val pageWidthPt = if (document.orientation == Orientation.LANDSCAPE) PAGE_LONG_PT else PAGE_SHORT_PT
            val pageHeightPt = if (document.orientation == Orientation.LANDSCAPE) PAGE_SHORT_PT else PAGE_LONG_PT

            // Pass 1: count total pages using exact layout pass
            val totalPages = runPaginationPass(
                document = document,
                bitmaps = decodedBitmaps,
                pageWidthPt = pageWidthPt,
                pageHeightPt = pageHeightPt,
                totalPagesKnown = 1,
                pdfDocument = null
            ).coerceAtLeast(1)

            // Pass 2: draw onto PdfDocument with known totalPages
            val actualPages = runPaginationPass(
                document = document,
                bitmaps = decodedBitmaps,
                pageWidthPt = pageWidthPt,
                pageHeightPt = pageHeightPt,
                totalPagesKnown = totalPages,
                pdfDocument = pdfDocument
            )

            outFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
            FileOutputStream(outFile).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }
            actualPages
        } finally {
            runCatching { pdfDocument.close() }
            decodedBitmaps.values.forEach { bmp ->
                runCatching { if (!bmp.isRecycled) bmp.recycle() }
            }
        }
    }

    internal fun cm(cmVal: Float): Float = cmVal * PT_PER_CM

    internal fun parseColor(hex: String, fallback: Int = Color.parseColor("#111111")): Int =
        try {
            val clean = if (hex.startsWith("#")) hex else "#$hex"
            Color.parseColor(clean)
        } catch (_: Throwable) {
            fallback
        }

    private fun runPaginationPass(
        document: ReportDocument,
        bitmaps: Map<String, Bitmap>,
        pageWidthPt: Int,
        pageHeightPt: Int,
        totalPagesKnown: Int,
        pdfDocument: PdfDocument?
    ): Int {
        val leftX = cm(document.marginsCm.leftCm)
        val rightX = pageWidthPt.toFloat() - cm(document.marginsCm.rightCm)
        val contentWidth = (rightX - leftX).coerceAtLeast(100f)
        val topY = cm(document.marginsCm.topCm)
        val bottomMarginY = pageHeightPt.toFloat() - cm(document.marginsCm.bottomCm)
        val contentBottomY = (bottomMarginY - 6f).coerceAtLeast(topY + 120f)

        var currentPageNum = 1
        var currentPdfPage: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var cursorY = topY

        fun startPage(pageNum: Int) {
            currentPdfPage?.let { pdfDocument?.finishPage(it) }
            if (pdfDocument != null) {
                val info = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageNum).create()
                val page = pdfDocument.startPage(info)
                page.canvas.drawColor(Color.WHITE)
                currentPdfPage = page
                canvas = page.canvas
            } else {
                canvas = null
            }
            cursorY = topY
        }

        fun drawCurrentFooter() {
            val c = canvas ?: return
            drawFooter(
                canvas = c,
                leftX = leftX,
                rightX = rightX,
                footerTopY = bottomMarginY + 4f,
                footerLeftText = document.footerLeft,
                pageNum = currentPageNum,
                totalPages = totalPagesKnown
            )
        }

        fun nextPage() {
            drawCurrentFooter()
            currentPageNum++
            startPage(currentPageNum)
        }

        startPage(1)

        val blocks = document.blocks
        var idx = 0
        while (idx < blocks.size) {
            val block = blocks[idx]

            // Check keepWithNext chains (SectionTitle -> Spacer -> Table or Riwayat -> Signature)
            if (block is ReportBlock.SectionTitleBlock && block.keepWithNext) {
                val chainHeight = measureKeepChainMinHeight(blocks, idx, contentWidth)
                if (cursorY > topY && cursorY + chainHeight > contentBottomY) {
                    nextPage()
                }
            }

            when (block) {
                is ReportBlock.PageBreakBlock -> {
                    if (cursorY > topY) nextPage()
                }

                is ReportBlock.SpacerBlock -> {
                    val h = cm(block.heightCm)
                    if (cursorY + h <= contentBottomY) {
                        cursorY += h
                    }
                }

                is ReportBlock.KopBlock -> {
                    val h = measureKopHeight(block, contentWidth)
                    if (cursorY > topY && cursorY + h > contentBottomY) nextPage()
                    canvas?.let { drawKop(it, block, bitmaps, leftX, cursorY, contentWidth) }
                    cursorY += h
                }

                is ReportBlock.TitleBlock -> {
                    val h = measureTitleHeight(block, contentWidth)
                    if (cursorY > topY && cursorY + h > contentBottomY) nextPage()
                    canvas?.let { drawTitle(it, block, leftX, cursorY, contentWidth) }
                    cursorY += h
                }

                is ReportBlock.NoticeBlock -> {
                    val layout = buildSingleParagraphLayout(
                        text = block.text,
                        widthPt = contentWidth,
                        fontSizePt = block.fontSizePt,
                        bold = false,
                        italic = block.italic,
                        colorHex = ReportPalette.TEXT_DARK,
                        align = block.align
                    )
                    val h = layout.height.toFloat() + 4f
                    if (cursorY > topY && cursorY + h > contentBottomY) nextPage()
                    canvas?.let {
                        it.save()
                        it.translate(leftX, cursorY + 2f)
                        layout.draw(it)
                        it.restore()
                    }
                    cursorY += h
                }

                is ReportBlock.InfoGridBlock -> {
                    val h = measureInfoGridHeight(block, contentWidth)
                    if (cursorY > topY && cursorY + h > contentBottomY) nextPage()
                    canvas?.let { drawInfoGrid(it, block, leftX, cursorY, contentWidth) }
                    cursorY += h
                }

                is ReportBlock.SectionTitleBlock -> {
                    val layout = buildSingleParagraphLayout(
                        text = block.text,
                        widthPt = contentWidth,
                        fontSizePt = block.fontSizePt,
                        bold = true,
                        italic = false,
                        colorHex = ReportPalette.TEXT_DARK,
                        align = CellAlign.LEFT
                    )
                    val h = layout.height.toFloat() + 2f
                    if (cursorY > topY && cursorY + h > contentBottomY) nextPage()
                    canvas?.let {
                        it.save()
                        it.translate(leftX, cursorY)
                        layout.draw(it)
                        it.restore()
                    }
                    cursorY += h
                }

                is ReportBlock.NoteBlock -> {
                    val layout = buildNoteLayout(block, contentWidth)
                    val h = layout.height.toFloat() + 2f
                    if (cursorY > topY && cursorY + h > contentBottomY) nextPage()
                    canvas?.let {
                        it.save()
                        it.translate(leftX, cursorY)
                        layout.draw(it)
                        it.restore()
                    }
                    cursorY += h
                }

                is ReportBlock.TableBlock -> {
                    cursorY = renderTableBlock(
                        block = block,
                        leftX = leftX,
                        topY = topY,
                        startY = cursorY,
                        contentBottomY = contentBottomY,
                        contentWidth = contentWidth,
                        getCanvas = { canvas },
                        onPageBreak = { nextPage() }
                    )
                }

                is ReportBlock.SignatureBlock -> {
                    val h = measureSignatureBlockHeight(block, contentWidth)
                    if (cursorY > topY && cursorY + h > contentBottomY) {
                        nextPage()
                    }
                    canvas?.let { drawSignatureBlock(it, block, bitmaps, leftX, cursorY, contentWidth) }
                    cursorY += h
                }

                is ReportBlock.VerificationBlock -> {
                    val h = measureVerificationBlockHeight(block, contentWidth)
                    if (cursorY > topY && cursorY + h > contentBottomY) {
                        nextPage()
                    }
                    canvas?.let { drawVerificationBlock(it, block, bitmaps, leftX, cursorY, contentWidth) }
                    cursorY += h
                }
            }
            idx++
        }

        drawCurrentFooter()
        currentPdfPage?.let { pdfDocument?.finishPage(it) }
        return currentPageNum
    }

    private fun measureKeepChainMinHeight(
        blocks: List<ReportBlock>,
        startIdx: Int,
        contentWidth: Float
    ): Float {
        var total = 0f
        var i = startIdx
        while (i < blocks.size) {
            when (val b = blocks[i]) {
                is ReportBlock.SectionTitleBlock -> {
                    val l = buildSingleParagraphLayout(b.text, contentWidth, b.fontSizePt, bold = true, italic = false, ReportPalette.TEXT_DARK, CellAlign.LEFT)
                    total += l.height.toFloat() + 2f
                    if (!b.keepWithNext) return total
                }
                is ReportBlock.SpacerBlock -> {
                    total += cm(b.heightCm)
                }
                is ReportBlock.TableBlock -> {
                    val colWidthsPt = scaledColWidths(b.colWidthsCm, contentWidth)
                    val headerH = measureHeaderHeight(b, colWidthsPt)
                    total += headerH
                    if (b.keepWithNext) {
                        // Entire table + following blocks (e.g. Riwayat + Signature)
                        for (row in b.dataRows) {
                            total += measureDataRowHeight(row, colWidthsPt, b.defaultFontSizePt)
                        }
                    } else {
                        // Just header + consecutive keepWithNext data rows + first non-keep row
                        for (rIdx in b.dataRows.indices) {
                            val row = b.dataRows[rIdx]
                            total += measureDataRowHeight(row, colWidthsPt, b.defaultFontSizePt)
                            if (!row.keepWithNext) break
                        }
                        return total
                    }
                }
                is ReportBlock.SignatureBlock -> {
                    total += measureSignatureBlockHeight(b, contentWidth)
                    return total
                }
                else -> return total
            }
            i++
        }
        return total
    }

    // --- KOP ---
    private fun measureKopHeight(block: ReportBlock.KopBlock, contentWidth: Float): Float {
        val hasAnyLogo = block.logoImageKey != null || block.rightLogoImageKey != null
        val textWidth = if (hasAnyLogo) (contentWidth - cm(2.3f) * 2f).coerceAtLeast(100f) else contentWidth
        val schoolH = buildSingleParagraphLayout(block.schoolName, textWidth, 15f, true, false, ReportPalette.TEXT_DARK, CellAlign.CENTER).height
        val unitH = if (block.unitLine.isNotBlank()) {
            buildSingleParagraphLayout(block.unitLine, textWidth, 11f, true, false, ReportPalette.TEXT_DARK, CellAlign.CENTER).height + 2
        } else 0
        val contactH = if (block.contactLine.isNotBlank()) {
            buildSingleParagraphLayout(block.contactLine, textWidth, 9f, false, false, ReportPalette.TEXT_CONTACT, CellAlign.CENTER).height + 2
        } else 0
        val textTotal = (schoolH + unitH + contactH).toFloat()
        val logoTotal = if (hasAnyLogo) cm(2.1f) else 0f
        return max(textTotal, logoTotal) + 12f // + spacing & double rule
    }

    private fun drawKop(
        canvas: Canvas,
        block: ReportBlock.KopBlock,
        bitmaps: Map<String, Bitmap>,
        leftX: Float,
        startY: Float,
        contentWidth: Float
    ) {
        val hasLeftLogo = block.logoImageKey != null
        val hasRightLogo = block.rightLogoImageKey != null
        val hasAnyLogo = hasLeftLogo || hasRightLogo
        val logoSlotW = if (hasAnyLogo) cm(2.3f) else 0f
        val textLeft = leftX + logoSlotW
        val textWidth = (contentWidth - logoSlotW * 2f).coerceAtLeast(100f)

        val schoolLayout = buildSingleParagraphLayout(block.schoolName, textWidth, 15f, true, false, ReportPalette.TEXT_DARK, CellAlign.CENTER)
        val unitLayout = if (block.unitLine.isNotBlank()) {
            buildSingleParagraphLayout(block.unitLine, textWidth, 11f, true, false, ReportPalette.TEXT_DARK, CellAlign.CENTER)
        } else null
        val contactLayout = if (block.contactLine.isNotBlank()) {
            buildSingleParagraphLayout(block.contactLine, textWidth, 9f, false, false, ReportPalette.TEXT_CONTACT, CellAlign.CENTER)
        } else null

        val textTotalH = schoolLayout.height +
            (unitLayout?.let { it.height + 2 } ?: 0) +
            (contactLayout?.let { it.height + 2 } ?: 0)
        val blockInnerH = max(textTotalH.toFloat(), if (hasAnyLogo) cm(2.1f) else 0f)
        val logoBoxSize = cm(2.1f)
        val logoTop = startY + (blockInnerH - logoBoxSize) / 2f

        if (hasLeftLogo) {
            val bmp = bitmaps[block.logoImageKey]
            if (bmp != null && !bmp.isRecycled) {
                drawBitmapFitCenter(canvas, bmp, RectF(leftX, logoTop, leftX + logoBoxSize, logoTop + logoBoxSize))
            }
        }
        if (hasRightLogo) {
            val rightBmp = bitmaps[block.rightLogoImageKey]
            if (rightBmp != null && !rightBmp.isRecycled) {
                val rightBoxLeft = leftX + contentWidth - logoBoxSize
                drawBitmapFitCenter(canvas, rightBmp, RectF(rightBoxLeft, logoTop, rightBoxLeft + logoBoxSize, logoTop + logoBoxSize))
            }
        }

        var ty = startY + ((blockInnerH - textTotalH) / 2f).coerceAtLeast(0f)
        canvas.save()
        canvas.translate(textLeft, ty)
        schoolLayout.draw(canvas)
        canvas.restore()
        ty += schoolLayout.height

        if (unitLayout != null) {
            ty += 2f
            canvas.save()
            canvas.translate(textLeft, ty)
            unitLayout.draw(canvas)
            canvas.restore()
            ty += unitLayout.height
        }
        if (contactLayout != null) {
            ty += 2f
            canvas.save()
            canvas.translate(textLeft, ty)
            contactLayout.draw(canvas)
            canvas.restore()
        }

        val ruleY = startY + blockInnerH + 5f
        val thickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 1.6f
        }
        val thinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 0.7f
        }
        canvas.drawLine(leftX, ruleY, leftX + contentWidth, ruleY, thickPaint)
        canvas.drawLine(leftX, ruleY + 2.5f, leftX + contentWidth, ruleY + 2.5f, thinPaint)
    }

    // --- TITLE ---
    private fun measureTitleHeight(block: ReportBlock.TitleBlock, contentWidth: Float): Float {
        val tH = buildSingleParagraphLayout(block.title, contentWidth, 13f, true, false, ReportPalette.TEXT_DARK, CellAlign.CENTER).height
        val sH = if (block.subtitle.isNotBlank()) {
            buildSingleParagraphLayout(block.subtitle, contentWidth, 13f, true, false, ReportPalette.TEXT_DARK, CellAlign.CENTER).height + 2
        } else 0
        return (tH + sH + 2).toFloat()
    }

    private fun drawTitle(canvas: Canvas, block: ReportBlock.TitleBlock, leftX: Float, startY: Float, contentWidth: Float) {
        val tLayout = buildSingleParagraphLayout(block.title, contentWidth, 13f, true, false, ReportPalette.TEXT_DARK, CellAlign.CENTER)
        canvas.save()
        canvas.translate(leftX, startY)
        tLayout.draw(canvas)
        canvas.restore()
        if (block.subtitle.isNotBlank()) {
            val sLayout = buildSingleParagraphLayout(block.subtitle, contentWidth, 13f, true, false, ReportPalette.TEXT_DARK, CellAlign.CENTER)
            canvas.save()
            canvas.translate(leftX, startY + tLayout.height + 2f)
            sLayout.draw(canvas)
            canvas.restore()
        }
    }

    // --- INFO GRID ---
    private fun measureInfoGridHeight(block: ReportBlock.InfoGridBlock, contentWidth: Float): Float {
        val colW = scaledColWidths(block.colWidthsCm, contentWidth)
        var total = 0f
        for (row in block.rows) {
            total += measureInfoRowHeight(row, colW, block.fontSizePt)
        }
        return total
    }

    private fun measureInfoRowHeight(row: InfoGridRow, colW: List<Float>, fontSizePt: Float): Float {
        var maxH = 0f
        var cIdx = 0
        for (item in row.items) {
            if (cIdx + 1 >= colW.size) break
            val labelW = colW[cIdx].coerceAtLeast(24f)
            val span = item.valueColSpan.coerceAtLeast(1)
            var valueW = 0f
            for (k in 1..span) {
                if (cIdx + k < colW.size) valueW += colW[cIdx + k]
            }
            valueW = valueW.coerceAtLeast(40f)
            val lLay = buildSingleParagraphLayout(item.label, labelW - 4f, fontSizePt, true, false, ReportPalette.TEXT_DARK, CellAlign.LEFT)
            val vLay = buildSingleParagraphLayout(": ${item.value}", valueW - 4f, fontSizePt, false, false, ReportPalette.TEXT_DARK, CellAlign.LEFT)
            maxH = max(maxH, max(lLay.height, vLay.height).toFloat() + 3f)
            cIdx += 1 + span
        }
        return maxH
    }

    private fun drawInfoGrid(canvas: Canvas, block: ReportBlock.InfoGridBlock, leftX: Float, startY: Float, contentWidth: Float) {
        val colW = scaledColWidths(block.colWidthsCm, contentWidth)
        var y = startY
        for (row in block.rows) {
            val rowH = measureInfoRowHeight(row, colW, block.fontSizePt)
            var x = leftX
            var cIdx = 0
            for (item in row.items) {
                if (cIdx + 1 >= colW.size) break
                val labelW = colW[cIdx]
                val span = item.valueColSpan.coerceAtLeast(1)
                var valueW = 0f
                for (k in 1..span) {
                    if (cIdx + k < colW.size) valueW += colW[cIdx + k]
                }
                val lLay = buildSingleParagraphLayout(item.label, (labelW - 4f).coerceAtLeast(20f), block.fontSizePt, true, false, ReportPalette.TEXT_DARK, CellAlign.LEFT)
                val vLay = buildSingleParagraphLayout(": ${item.value}", (valueW - 4f).coerceAtLeast(30f), block.fontSizePt, false, false, ReportPalette.TEXT_DARK, CellAlign.LEFT)

                canvas.save()
                canvas.translate(x, y)
                lLay.draw(canvas)
                canvas.restore()

                canvas.save()
                canvas.translate(x + labelW, y)
                vLay.draw(canvas)
                canvas.restore()

                x += labelW + valueW
                cIdx += 1 + span
            }
            y += rowH
        }
    }

    // --- TABLES ---
    private fun scaledColWidths(colWidthsCm: List<Float>, contentWidthPt: Float): List<Float> {
        if (colWidthsCm.isEmpty()) return listOf(contentWidthPt)
        val sumCm = colWidthsCm.sum().coerceAtLeast(0.1f)
        return colWidthsCm.map { (it / sumCm) * contentWidthPt }
    }

    private fun buildHeaderPlacement(headerRows: List<TableRow>, numCols: Int): Pair<List<GridPlacedCell>, Int> {
        val numRows = headerRows.size
        val occupied = Array(numRows) { BooleanArray(numCols) }
        val placed = mutableListOf<GridPlacedCell>()
        for (r in 0 until numRows) {
            var c = 0
            for (cell in headerRows[r].cells) {
                while (c < numCols && occupied[r][c]) c++
                if (c >= numCols) break
                val rSpan = cell.rowSpan.coerceIn(1, numRows - r)
                val cSpan = cell.colSpan.coerceIn(1, numCols - c)
                for (rr in r until r + rSpan) {
                    for (cc in c until c + cSpan) {
                        occupied[rr][cc] = true
                    }
                }
                placed += GridPlacedCell(r, c, rSpan, cSpan, cell)
                c += cSpan
            }
        }
        return placed to numRows
    }

    private fun measureHeaderHeight(block: ReportBlock.TableBlock, colWidthsPt: List<Float>): Float {
        if (block.headerRows.isEmpty()) return 0f
        val (placed, numRows) = buildHeaderPlacement(block.headerRows, colWidthsPt.size)
        val rowHeights = FloatArray(numRows) { 18f }
        // First satisfy single-row cells
        for (p in placed.filter { it.rowSpan == 1 }) {
            val w = colWidthsPt.subList(p.colStart, p.colStart + p.colSpan).sum()
            val h = measureCellHeight(p.cell, w, block.defaultFontSizePt)
            rowHeights[p.rowIdx] = max(rowHeights[p.rowIdx], h)
        }
        // Then expand bottom row if multi-row span needs more space
        for (p in placed.filter { it.rowSpan > 1 }) {
            val w = colWidthsPt.subList(p.colStart, p.colStart + p.colSpan).sum()
            val needed = measureCellHeight(p.cell, w, block.defaultFontSizePt)
            var currentSpanH = 0f
            for (rr in p.rowIdx until p.rowIdx + p.rowSpan) currentSpanH += rowHeights[rr]
            if (needed > currentSpanH) {
                rowHeights[p.rowIdx + p.rowSpan - 1] += (needed - currentSpanH)
            }
        }
        return rowHeights.sum()
    }

    private fun drawTableHeaders(
        canvas: Canvas?,
        block: ReportBlock.TableBlock,
        colWidthsPt: List<Float>,
        leftX: Float,
        startY: Float
    ): Float {
        if (block.headerRows.isEmpty()) return 0f
        val (placed, numRows) = buildHeaderPlacement(block.headerRows, colWidthsPt.size)
        val rowHeights = FloatArray(numRows) { 18f }
        for (p in placed.filter { it.rowSpan == 1 }) {
            val w = colWidthsPt.subList(p.colStart, p.colStart + p.colSpan).sum()
            val h = measureCellHeight(p.cell, w, block.defaultFontSizePt)
            rowHeights[p.rowIdx] = max(rowHeights[p.rowIdx], h)
        }
        for (p in placed.filter { it.rowSpan > 1 }) {
            val w = colWidthsPt.subList(p.colStart, p.colStart + p.colSpan).sum()
            val needed = measureCellHeight(p.cell, w, block.defaultFontSizePt)
            var currentSpanH = 0f
            for (rr in p.rowIdx until p.rowIdx + p.rowSpan) currentSpanH += rowHeights[rr]
            if (needed > currentSpanH) {
                rowHeights[p.rowIdx + p.rowSpan - 1] += (needed - currentSpanH)
            }
        }
        val totalH = rowHeights.sum()
        if (canvas == null) return totalH

        val colOffsets = FloatArray(colWidthsPt.size + 1)
        for (i in colWidthsPt.indices) colOffsets[i + 1] = colOffsets[i] + colWidthsPt[i]
        val rowOffsets = FloatArray(numRows + 1)
        for (i in 0 until numRows) rowOffsets[i + 1] = rowOffsets[i] + rowHeights[i]

        for (p in placed) {
            val cellLeft = leftX + colOffsets[p.colStart]
            val cellRight = leftX + colOffsets[p.colStart + p.colSpan]
            val cellTop = startY + rowOffsets[p.rowIdx]
            val cellBottom = startY + rowOffsets[p.rowIdx + p.rowSpan]
            drawTableCell(canvas, p.cell, RectF(cellLeft, cellTop, cellRight, cellBottom), block.defaultFontSizePt)
        }
        return totalH
    }

    private fun measureDataRowHeight(row: TableRow, colWidthsPt: List<Float>, defaultFontSizePt: Float): Float {
        var maxH = 16f
        var cIdx = 0
        for (cell in row.cells) {
            if (cIdx >= colWidthsPt.size) break
            val span = cell.colSpan.coerceIn(1, colWidthsPt.size - cIdx)
            val w = colWidthsPt.subList(cIdx, cIdx + span).sum()
            maxH = max(maxH, measureCellHeight(cell, w, defaultFontSizePt))
            cIdx += span
        }
        return maxH
    }

    private fun renderTableBlock(
        block: ReportBlock.TableBlock,
        leftX: Float,
        topY: Float,
        startY: Float,
        contentBottomY: Float,
        contentWidth: Float,
        getCanvas: () -> Canvas?,
        onPageBreak: () -> Unit
    ): Float {
        val colWidthsPt = scaledColWidths(block.colWidthsCm, contentWidth)
        val headerH = measureHeaderHeight(block, colWidthsPt)
        var y = startY

        // Ensure header + first keep chain fits on current page if we're not at top of page
        val firstRowChainH = if (block.dataRows.isNotEmpty()) {
            var h = 0f
            for (rIdx in block.dataRows.indices) {
                h += measureDataRowHeight(block.dataRows[rIdx], colWidthsPt, block.defaultFontSizePt)
                if (!block.dataRows[rIdx].keepWithNext) break
            }
            h
        } else 0f

        if (y > topY && y + headerH + firstRowChainH > contentBottomY) {
            onPageBreak()
            y = topY
        }

        y += drawTableHeaders(getCanvas(), block, colWidthsPt, leftX, y)

        var rIdx = 0
        while (rIdx < block.dataRows.size) {
            val row = block.dataRows[rIdx]
            val rowH = measureDataRowHeight(row, colWidthsPt, block.defaultFontSizePt)

            // Look ahead through keepWithNext chain so banners & parents stay with their next row
            var lookaheadH = rowH
            if (row.keepWithNext) {
                var k = rIdx + 1
                while (k < block.dataRows.size) {
                    lookaheadH += measureDataRowHeight(block.dataRows[k], colWidthsPt, block.defaultFontSizePt)
                    if (!block.dataRows[k].keepWithNext) break
                    k++
                }
            }

            if (y > topY + headerH + 2f && y + lookaheadH > contentBottomY) {
                onPageBreak()
                y = topY
                if (block.repeatHeader) {
                    y += drawTableHeaders(getCanvas(), block, colWidthsPt, leftX, y)
                }
            }

            getCanvas()?.let { c ->
                var cx = leftX
                var cIdx = 0
                for (cell in row.cells) {
                    if (cIdx >= colWidthsPt.size) break
                    val span = cell.colSpan.coerceIn(1, colWidthsPt.size - cIdx)
                    val w = colWidthsPt.subList(cIdx, cIdx + span).sum()
                    drawTableCell(c, cell, RectF(cx, y, cx + w, y + rowH), block.defaultFontSizePt)
                    cx += w
                    cIdx += span
                }
            }
            y += rowH
            rIdx++
        }
        return y
    }

    private fun measureCellHeight(cell: ReportCell, cellWidthPt: Float, defaultFontSizePt: Float): Float {
        var total = CELL_PAD_V_PT * 2f
        cell.paragraphs.forEachIndexed { idx, para ->
            val availW = (cellWidthPt - CELL_PAD_H_PT * 2f - cm(para.indentCm)).coerceAtLeast(12f)
            val lay = buildParagraphLayout(para, availW, defaultFontSizePt)
            total += para.spaceBeforePt + lay.height.toFloat() + para.spaceAfterPt
            if (idx < cell.paragraphs.lastIndex) total += 1.5f
        }
        return total
    }

    private fun drawTableCell(canvas: Canvas, cell: ReportCell, rect: RectF, defaultFontSizePt: Float) {
        if (!cell.fillHex.isNullOrBlank()) {
            val fillPaint = Paint().apply {
                style = Paint.Style.FILL
                color = parseColor(cell.fillHex)
            }
            canvas.drawRect(rect, fillPaint)
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.BLACK
            strokeWidth = 0.5f
        }
        canvas.drawRect(rect, borderPaint)

        val layouts = cell.paragraphs.map { para ->
            val availW = (rect.width() - CELL_PAD_H_PT * 2f - cm(para.indentCm)).coerceAtLeast(12f)
            para to buildParagraphLayout(para, availW, defaultFontSizePt)
        }
        val contentH = layouts.sumOf { (p, l) ->
            (p.spaceBeforePt + l.height.toFloat() + p.spaceAfterPt).toDouble()
        }.toFloat() + ((layouts.size - 1).coerceAtLeast(0) * 1.5f)

        var py = when (cell.vAlign) {
            VerticalAlign.TOP -> rect.top + CELL_PAD_V_PT
            VerticalAlign.BOTTOM -> (rect.bottom - CELL_PAD_V_PT - contentH).coerceAtLeast(rect.top + CELL_PAD_V_PT)
            VerticalAlign.CENTER -> rect.top + ((rect.height() - contentH) / 2f).coerceAtLeast(CELL_PAD_V_PT)
        }

        layouts.forEachIndexed { idx, (para, lay) ->
            py += para.spaceBeforePt
            val px = rect.left + CELL_PAD_H_PT + cm(para.indentCm)
            canvas.save()
            canvas.translate(px, py)
            lay.draw(canvas)
            canvas.restore()
            py += lay.height.toFloat() + para.spaceAfterPt
            if (idx < layouts.lastIndex) py += 1.5f
        }
    }

    // --- DELEGATED SIGNATURE, VERIFICATION, FOOTER & LAYOUT HELPERS ---
    internal fun measureSignatureBlockHeight(
        block: ReportBlock.SignatureBlock,
        contentWidth: Float
    ): Float = PdfReportSignatureAndLayout.measureSignatureBlockHeight(block, contentWidth)

    private fun drawSignatureBlock(
        canvas: Canvas,
        block: ReportBlock.SignatureBlock,
        bitmaps: Map<String, Bitmap>,
        leftX: Float,
        startY: Float,
        contentWidth: Float
    ) = PdfReportSignatureAndLayout.drawSignatureBlock(canvas, block, bitmaps, leftX, startY, contentWidth)

    private fun measureVerificationBlockHeight(
        block: ReportBlock.VerificationBlock,
        contentWidth: Float
    ): Float = PdfReportSignatureAndLayout.measureVerificationBlockHeight(block, contentWidth)

    private fun drawVerificationBlock(
        canvas: Canvas,
        block: ReportBlock.VerificationBlock,
        bitmaps: Map<String, Bitmap>,
        leftX: Float,
        startY: Float,
        contentWidth: Float
    ) = PdfReportSignatureAndLayout.drawVerificationBlock(canvas, block, bitmaps, leftX, startY, contentWidth)

    private fun drawFooter(
        canvas: Canvas,
        leftX: Float,
        rightX: Float,
        footerTopY: Float,
        footerLeftText: String,
        pageNum: Int,
        totalPages: Int
    ) = PdfReportSignatureAndLayout.drawFooter(canvas, leftX, rightX, footerTopY, footerLeftText, pageNum, totalPages)

    private fun buildNoteLayout(block: ReportBlock.NoteBlock, widthPt: Float): StaticLayout =
        PdfReportSignatureAndLayout.buildNoteLayout(block, widthPt)

    private fun buildParagraphLayout(
        para: CellParagraph,
        widthPt: Float,
        defaultFontSizePt: Float
    ): StaticLayout = PdfReportSignatureAndLayout.buildParagraphLayout(para, widthPt, defaultFontSizePt)

    private fun buildSingleParagraphLayout(
        text: String,
        widthPt: Float,
        fontSizePt: Float,
        bold: Boolean,
        italic: Boolean,
        colorHex: String,
        align: CellAlign,
        underline: Boolean = false
    ): StaticLayout = PdfReportSignatureAndLayout.buildSingleParagraphLayout(
        text, widthPt, fontSizePt, bold, italic, colorHex, align, underline
    )

    private fun drawBitmapFitCenter(canvas: Canvas, bmp: Bitmap, bounds: RectF) =
        PdfReportSignatureAndLayout.drawBitmapFitCenter(canvas, bmp, bounds)
}
