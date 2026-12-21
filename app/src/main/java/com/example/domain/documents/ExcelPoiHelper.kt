package com.example.domain.documents

import android.util.Log
import org.apache.poi.openxml4j.util.ZipSecureFile
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.xssf.usermodel.XSSFCellStyle
import org.apache.poi.xssf.usermodel.XSSFColor
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Pure Apache POI (`XSSFWorkbook`) reader & writer for `.xlsx` files.
 *
 * Completely decoupled from Compose Canvas rendering:
 * - Reads values, formulas (with cached results), bold/italic, font size,
 *   text & solid fill RGB colors, horizontal alignments, number formats,
 *   column widths, and custom row heights into lightweight [SpreadsheetWorkbook].
 * - Recalculates formulas via [ExcelFormulaEngine] before saving back to `.xlsx`.
 */
object ExcelPoiHelper {

    private const val TAG = "ExcelPoiHelper"
    private const val DEFAULT_FONT_SIZE_PT = 11f
    private const val MIN_COL_CHARS = 4.0
    private const val MAX_COL_CHARS = 90.0
    private const val MIN_ROW_HEIGHT_DP = 20f
    private const val MAX_ROW_HEIGHT_DP = 220f
    private const val MAX_STREAM_BUFFER_BYTES = 32 * 1024 * 1024

    fun readXlsxFile(file: File): SpreadsheetWorkbook {
        val poiResult = try {
            Result.success(FileInputStream(file).use { readXlsxWithPoi(it) })
        } catch (t: Throwable) {
            safeLogWarn("Apache POI readXlsxFile failed for ${file.name}, falling back to SpreadsheetCodec", t)
            Result.failure(t)
        }
        return poiResult.getOrElse { SpreadsheetCodec.readXlsxFile(file) }
    }

    fun readXlsx(inputStream: InputStream): SpreadsheetWorkbook {
        val rawBytes = readBytesBounded(inputStream, MAX_STREAM_BUFFER_BYTES)
        return readXlsxWithFallback(
            bytes = rawBytes,
            poiReader = { bytes -> readXlsxWithPoi(ByteArrayInputStream(bytes)) },
            fallbackReader = { bytes -> SpreadsheetCodec.readXlsx(ByteArrayInputStream(bytes)) }
        )
    }

    internal fun readXlsxWithFallback(
        bytes: ByteArray,
        poiReader: (ByteArray) -> SpreadsheetWorkbook,
        fallbackReader: (ByteArray) -> SpreadsheetWorkbook
    ): SpreadsheetWorkbook {
        return try {
            poiReader(bytes)
        } catch (t: Throwable) {
            safeLogWarn("Apache POI XLSX read failed, falling back to SpreadsheetCodec", t)
            fallbackReader(bytes)
        }
    }

    private fun readXlsxWithPoi(inputStream: InputStream): SpreadsheetWorkbook {
        DocxEditableEngine.ensureAndroidStaxConfigured()
        runCatching { ZipSecureFile.setMinInflateRatio(0.001) }
        val sheets = XSSFWorkbook(inputStream).use { xssf ->
            val count = xssf.numberOfSheets
            if (count <= 0) {
                listOf(SpreadsheetSheet(name = "Sheet1"))
            } else {
                (0 until count).map { sIdx ->
                    val poiSheet = xssf.getSheetAt(sIdx)
                    val sheetName = poiSheet.sheetName?.takeIf { it.isNotBlank() } ?: "Sheet${sIdx + 1}"
                    val cells = mutableMapOf<CellCoord, SpreadsheetCell>()
                    val rowHeights = mutableMapOf<Int, Float>()
                    var maxColFound = 0

                    val lastRow = poiSheet.lastRowNum.coerceAtLeast(-1)
                    for (rIdx in 0..lastRow) {
                        val row = poiSheet.getRow(rIdx) ?: continue
                        val heightPt = row.heightInPoints
                        if (heightPt > 0f && kotlin.math.abs(heightPt - poiSheet.defaultRowHeightInPoints) > 1.5f) {
                            rowHeights[rIdx] = (heightPt * 1.38f).coerceIn(MIN_ROW_HEIGHT_DP, MAX_ROW_HEIGHT_DP)
                        }

                        val lastCell = row.lastCellNum.toInt().coerceAtLeast(0)
                        for (cIdx in 0 until lastCell) {
                            val cell = row.getCell(cIdx) ?: continue
                            val parsed = readPoiCell(cell, xssf)
                            if (parsed != null) {
                                cells[CellCoord(rIdx, cIdx)] = parsed
                                if (cIdx > maxColFound) maxColFound = cIdx
                            }
                        }
                    }

                    // Estimate column width array from POI widths (1/256th of char width)
                    val colCount = maxOf(12, maxColFound + 1)
                    val colWidths = (0 until colCount).map { cIdx ->
                        val rawPoiWidth = poiSheet.getColumnWidth(cIdx)
                        val chars = rawPoiWidth / 256.0
                        if (chars <= 0.5) 14.0 else chars.coerceIn(MIN_COL_CHARS, MAX_COL_CHARS)
                    }

                    SpreadsheetSheet(
                        name = sheetName,
                        columnWidths = colWidths,
                        rowHeightsDp = rowHeights,
                        cells = cells,
                        minRows = maxOf(40, lastRow + 15),
                        minCols = maxOf(12, maxColFound + 4)
                    )
                }
            }
        }

        val wb = SpreadsheetWorkbook(
            sheets = sheets.ifEmpty { listOf(SpreadsheetSheet(name = "Sheet1")) },
            activeSheetIndex = 0
        )
        return ExcelFormulaEngine.recalculate(wb)
    }

    fun writeXlsxFile(workbook: SpreadsheetWorkbook, outputFile: File) {
        val recalc = ExcelFormulaEngine.recalculate(workbook)
        outputFile.parentFile?.mkdirs()
        try {
            FileOutputStream(outputFile).use { fos ->
                writeXlsxWithPoi(recalc, fos)
            }
        } catch (t: Throwable) {
            safeLogWarn("Apache POI writeXlsxFile failed for ${outputFile.name}, falling back to SpreadsheetCodec", t)
            SpreadsheetCodec.writeXlsxFile(recalc, outputFile)
        }
    }

    fun writeXlsx(workbook: SpreadsheetWorkbook, outputStream: OutputStream) {
        val recalc = ExcelFormulaEngine.recalculate(workbook)
        try {
            writeXlsxWithPoi(recalc, outputStream)
        } catch (t: Throwable) {
            safeLogWarn("Apache POI writeXlsx failed, falling back to SpreadsheetCodec", t)
            SpreadsheetCodec.writeXlsx(recalc, outputStream)
        }
    }

    private fun writeXlsxWithPoi(recalc: SpreadsheetWorkbook, outputStream: OutputStream) {
        DocxEditableEngine.ensureAndroidStaxConfigured()
        XSSFWorkbook().use { xssf ->
            val styleCache = mutableMapOf<StyleKey, XSSFCellStyle>()
            val dataFormat = xssf.createDataFormat()
            val sheets = recalc.sheets.ifEmpty { listOf(SpreadsheetSheet(name = "Sheet1")) }

            val usedNames = mutableSetOf<String>()
            for (sheetModel in sheets) {
                val safeName = SpreadsheetWorkbook.sanitizeUniqueSheetName(sheetModel.name, usedNames)
                usedNames.add(safeName)
                val poiSheet = xssf.createSheet(safeName)

                // Apply column widths
                val widthCount = maxOf(sheetModel.columnWidths.size, sheetModel.maxColIndex + 1)
                for (cIdx in 0 until widthCount) {
                    val chars = sheetModel.columnWidths.getOrNull(cIdx)
                    if (chars != null && chars > 0.5) {
                        val poiWidth = (chars.coerceIn(MIN_COL_CHARS, MAX_COL_CHARS) * 256.0).toInt().coerceAtMost(255 * 256)
                        poiSheet.setColumnWidth(cIdx, poiWidth)
                    }
                }

                // Group cells by row to avoid repeated getRow/createRow lookups
                val rowsGrouped = sheetModel.cells.entries.groupBy { it.key.row }
                val allRowIndices = (rowsGrouped.keys + sheetModel.rowHeightsDp.keys).toSortedSet()

                for (rIdx in allRowIndices) {
                    val poiRow = poiSheet.createRow(rIdx)
                    val customHeightDp = sheetModel.rowHeightsDp[rIdx]
                    if (customHeightDp != null && customHeightDp > 0f) {
                        poiRow.heightInPoints = (customHeightDp / 1.38f).coerceIn(12f, 200f)
                    }

                    val rowCells = rowsGrouped[rIdx].orEmpty()
                    for ((coord, cellModel) in rowCells) {
                        val poiCell = poiRow.createCell(coord.col)
                        writePoiCellValue(poiCell, cellModel)
                        if (hasAnyStyle(cellModel)) {
                            val key = StyleKey.from(cellModel)
                            val style = styleCache.getOrPut(key) {
                                buildPoiStyle(xssf, dataFormat, cellModel)
                            }
                            poiCell.cellStyle = style
                        }
                    }
                }
            }
            xssf.write(outputStream)
        }
    }

    private fun readPoiCell(cell: Cell, workbook: XSSFWorkbook): SpreadsheetCell? {
        val style = cell.cellStyle as? XSSFCellStyle
        val font = style?.let { workbook.getFontAt(it.fontIndex) }

        val rawInput: String
        val computedText: String
        var numericVal: Double? = null

        when (cell.cellType) {
            CellType.FORMULA -> {
                rawInput = "=${cell.cellFormula.orEmpty()}"
                when (cell.cachedFormulaResultType) {
                    CellType.NUMERIC -> {
                        val d = cell.numericCellValue
                        numericVal = d
                        computedText = formatNumericRaw(d)
                    }
                    CellType.STRING -> computedText = cell.stringCellValue.orEmpty()
                    CellType.BOOLEAN -> computedText = cell.booleanCellValue.toString().uppercase()
                    CellType.ERROR -> computedText = "#ERR"
                    else -> computedText = ""
                }
            }
            CellType.NUMERIC -> {
                val d = cell.numericCellValue
                numericVal = d
                val s = formatNumericRaw(d)
                rawInput = s
                computedText = s
            }
            CellType.BOOLEAN -> {
                val s = cell.booleanCellValue.toString().uppercase()
                rawInput = s
                computedText = s
            }
            CellType.STRING -> {
                val s = cell.stringCellValue.orEmpty()
                rawInput = s
                computedText = s
            }
            CellType.ERROR -> {
                rawInput = "#ERR"
                computedText = "#ERR"
            }
            else -> {
                rawInput = ""
                computedText = ""
            }
        }

        val fillArgb = extractSolidFillArgb(style)
        val textArgb = extractFontColorArgb(font)
        val bold = font?.bold == true
        val italic = font?.italic == true
        val fontSizeSp = font?.fontHeightInPoints?.toFloat()?.takeIf { it > 0f && kotlin.math.abs(it - DEFAULT_FONT_SIZE_PT) > 0.5f }
        val align = when (style?.alignment) {
            HorizontalAlignment.LEFT -> SpreadsheetCellAlign.LEFT
            HorizontalAlignment.CENTER, HorizontalAlignment.CENTER_SELECTION -> SpreadsheetCellAlign.CENTER
            HorizontalAlignment.RIGHT -> SpreadsheetCellAlign.RIGHT
            else -> SpreadsheetCellAlign.AUTO
        }
        val numFmtStr = style?.dataFormatString.orEmpty()
        val numberFormat = inferNumberFormat(numFmtStr)

        // Skip completely empty unstyled cells to keep state compact and virtualization fast
        if (rawInput.isEmpty() && fillArgb == null && !bold && !italic && fontSizeSp == null) {
            return null
        }

        val inferredStyle = when {
            fillArgb != null && bold -> SpreadsheetRowStyle.HEADER
            bold && (fontSizeSp ?: 11f) >= 13f -> SpreadsheetRowStyle.TITLE
            else -> SpreadsheetRowStyle.BODY
        }

        return SpreadsheetCell(
            rawInput = rawInput,
            computedText = computedText,
            numericValue = numericVal,
            isCurrency = numberFormat == SpreadsheetNumberFormat.CURRENCY_IDR,
            style = inferredStyle,
            bold = bold,
            italic = italic,
            align = align,
            textColorArgb = textArgb,
            fillColorArgb = fillArgb,
            fontSizeSp = fontSizeSp,
            numberFormat = numberFormat
        )
    }

    private fun extractSolidFillArgb(style: XSSFCellStyle?): Int? {
        if (style == null || style.fillPattern != FillPatternType.SOLID_FOREGROUND) return null
        val color = style.fillForegroundColorColor ?: return null
        return xssfColorToArgb(color)?.let { argb ->
            // Treat pure white default Excel background as "unstyled" so Dark Mode adapts cleanly
            if ((argb and 0x00FFFFFF) == 0x00FFFFFF) null else argb
        }
    }

    private fun extractFontColorArgb(font: org.apache.poi.xssf.usermodel.XSSFFont?): Int? {
        if (font == null) return null
        val color = font.xssfColor ?: return null
        return xssfColorToArgb(color)?.let { argb ->
            // Treat pure black default Excel text as "unstyled" so Dark Mode adapts cleanly
            if ((argb and 0x00FFFFFF) == 0x000000) null else argb
        }
    }

    private fun xssfColorToArgb(color: XSSFColor): Int? {
        val rgb = runCatching { color.rgbWithTint }.getOrNull()
            ?: runCatching { color.rgb }.getOrNull()
            ?: return null
        return when (rgb.size) {
            3 -> (0xFF shl 24) or
                ((rgb[0].toInt() and 0xFF) shl 16) or
                ((rgb[1].toInt() and 0xFF) shl 8) or
                (rgb[2].toInt() and 0xFF)
            4 -> ((rgb[0].toInt() and 0xFF) shl 24) or
                ((rgb[1].toInt() and 0xFF) shl 16) or
                ((rgb[2].toInt() and 0xFF) shl 8) or
                (rgb[3].toInt() and 0xFF)
            else -> null
        }
    }

    private fun readBytesBounded(inputStream: InputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = inputStream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Ukuran berkas XLSX melebihi batas aman pratinjau (32 MB).")
            }
            baos.write(buffer, 0, read)
        }
        return baos.toByteArray()
    }

    private fun safeLogWarn(message: String, throwable: Throwable) {
        runCatching { Log.w(TAG, "$message (${throwable::class.java.simpleName}: ${throwable.message})", throwable) }
    }

    private fun argbToRgbBytes(argb: Int): ByteArray = byteArrayOf(
        ((argb shr 16) and 0xFF).toByte(),
        ((argb shr 8) and 0xFF).toByte(),
        (argb and 0xFF).toByte()
    )

    private fun inferNumberFormat(fmt: String): SpreadsheetNumberFormat {
        val lower = fmt.lowercase()
        return when {
            lower.contains("rp") || lower.contains("idr") -> SpreadsheetNumberFormat.CURRENCY_IDR
            lower.contains("%") -> SpreadsheetNumberFormat.PERCENT
            lower.contains("#,##0") -> SpreadsheetNumberFormat.NUMBER
            else -> SpreadsheetNumberFormat.GENERAL
        }
    }

    private fun formatNumericRaw(d: Double): String {
        return if (d.isFinite() && d == kotlin.math.floor(d) && kotlin.math.abs(d) < 1e15) {
            d.toLong().toString()
        } else {
            d.toString()
        }
    }

    private fun writePoiCellValue(poiCell: Cell, cellModel: SpreadsheetCell) {
        if (cellModel.isFormula) {
            val formula = cellModel.rawInput.trimStart().removePrefix("=").trim()
            if (formula.isNotEmpty()) {
                poiCell.setCellFormula(formula)
            } else {
                poiCell.setBlank()
            }
            return
        }
        val num = cellModel.numericValue ?: cellModel.rawInput.trim().toDoubleOrNull()
        when {
            cellModel.rawInput.isEmpty() -> poiCell.setBlank()
            num != null && num.isFinite() && !cellModel.rawInput.startsWith("0") -> poiCell.setCellValue(num)
            num != null && num.isFinite() && cellModel.rawInput.trim() == "0" -> poiCell.setCellValue(0.0)
            else -> poiCell.setCellValue(cellModel.rawInput)
        }
    }

    private fun hasAnyStyle(cell: SpreadsheetCell): Boolean =
        cell.bold || cell.italic || cell.textColorArgb != null || cell.fillColorArgb != null ||
            cell.fontSizeSp != null || cell.align != SpreadsheetCellAlign.AUTO ||
            cell.numberFormat != SpreadsheetNumberFormat.GENERAL

    private fun buildPoiStyle(
        xssf: XSSFWorkbook,
        dataFormat: org.apache.poi.ss.usermodel.DataFormat,
        cell: SpreadsheetCell
    ): XSSFCellStyle {
        val style = xssf.createCellStyle()
        if (cell.bold || cell.italic || cell.textColorArgb != null || cell.fontSizeSp != null) {
            val font = xssf.createFont()
            font.bold = cell.bold
            font.italic = cell.italic
            cell.fontSizeSp?.let { font.fontHeightInPoints = it.coerceIn(7f, 36f).toInt().toShort() }
            cell.textColorArgb?.let { font.setColor(XSSFColor(argbToRgbBytes(it), null)) }
            style.setFont(font)
        }
        cell.fillColorArgb?.let { argb ->
            style.setFillForegroundColor(XSSFColor(argbToRgbBytes(argb), null))
            style.fillPattern = FillPatternType.SOLID_FOREGROUND
        }
        style.alignment = when (cell.align) {
            SpreadsheetCellAlign.LEFT -> HorizontalAlignment.LEFT
            SpreadsheetCellAlign.CENTER -> HorizontalAlignment.CENTER
            SpreadsheetCellAlign.RIGHT -> HorizontalAlignment.RIGHT
            SpreadsheetCellAlign.AUTO -> HorizontalAlignment.GENERAL
        }
        when (cell.numberFormat) {
            SpreadsheetNumberFormat.CURRENCY_IDR -> style.dataFormat = dataFormat.getFormat("\"Rp \"#,##0")
            SpreadsheetNumberFormat.PERCENT -> style.dataFormat = dataFormat.getFormat("0.0%")
            SpreadsheetNumberFormat.NUMBER -> style.dataFormat = dataFormat.getFormat("#,##0.##")
            SpreadsheetNumberFormat.GENERAL -> Unit
        }
        return style
    }

    private data class StyleKey(
        val bold: Boolean,
        val italic: Boolean,
        val textColorArgb: Int?,
        val fillColorArgb: Int?,
        val fontSizeSp: Int?,
        val align: SpreadsheetCellAlign,
        val numberFormat: SpreadsheetNumberFormat
    ) {
        companion object {
            fun from(cell: SpreadsheetCell) = StyleKey(
                bold = cell.bold,
                italic = cell.italic,
                textColorArgb = cell.textColorArgb,
                fillColorArgb = cell.fillColorArgb,
                fontSizeSp = cell.fontSizeSp?.toInt(),
                align = cell.align,
                numberFormat = cell.numberFormat
            )
        }
    }
}
