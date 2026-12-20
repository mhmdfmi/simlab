package com.example.domain.documents

import com.example.util.XlsxExportWriter
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

/**
 * Pure-Kotlin XLSX & CSV/TSV reader and writer.
 * - Safe bounded ZIP decompression against zip bombs
 * - Rejects XML DOCDECL to mitigate XXE attacks
 * - Preserves formulas + updates cached values on XLSX save using [XlsxExportWriter]
 */
object SpreadsheetCodec {

    private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 32 * 1024 * 1024

    fun readXlsxFile(file: File): SpreadsheetWorkbook = FileInputStream(file).use { readXlsx(it) }

    fun readXlsx(inputStream: InputStream): SpreadsheetWorkbook {
        val entries = mutableMapOf<String, ByteArray>()
        var totalRead = 0
        ZipInputStream(inputStream).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val normalized = entry.name.replace('\\', '/').trimStart('/')
                val lower = normalized.lowercase()
                val shouldKeep = lower == "xl/workbook.xml" ||
                    lower == "xl/_rels/workbook.xml.rels" ||
                    lower == "xl/sharedstrings.xml" ||
                    lower == "xl/styles.xml" ||
                    (lower.startsWith("xl/worksheets/") && lower.endsWith(".xml"))
                if (!entry.isDirectory && shouldKeep) {
                    val bytes = readEntryBounded(zip, MAX_ENTRY_BYTES)
                    totalRead += bytes.size
                    if (totalRead > MAX_TOTAL_BYTES) {
                        throw IllegalArgumentException("Ukuran isi XML XLSX melebihi batas aman pratinjau (32 MB).")
                    }
                    entries[normalized] = bytes
                }
                zip.closeEntry()
            }
        }

        val sharedStrings = entries.entries.firstOrNull { it.key.equals("xl/sharedStrings.xml", true) }
            ?.value?.let(::parseSharedStrings).orEmpty()

        val currencyStyleIndices = entries.entries.firstOrNull { it.key.equals("xl/styles.xml", true) }
            ?.value?.let(::parseCurrencyStyleIndices).orEmpty()

        val relsMap = entries.entries.firstOrNull { it.key.equals("xl/_rels/workbook.xml.rels", true) }
            ?.value?.let(::parseWorkbookRels).orEmpty()

        val sheetMeta = entries.entries.firstOrNull { it.key.equals("xl/workbook.xml", true) }
            ?.value?.let(::parseWorkbookSheets).orEmpty()

        val sheets = if (sheetMeta.isNotEmpty()) {
            sheetMeta.mapIndexed { idx, (name, rId) ->
                val relTarget = relsMap[rId]?.trimStart('/') ?: "worksheets/sheet${idx + 1}.xml"
                val fullPath = if (relTarget.startsWith("xl/", ignoreCase = true)) relTarget else "xl/$relTarget"
                val sheetBytes = entries.entries.firstOrNull { it.key.equals(fullPath, true) }?.value
                if (sheetBytes != null) {
                    parseWorksheet(name, sheetBytes, sharedStrings, currencyStyleIndices)
                } else {
                    SpreadsheetSheet(name = name)
                }
            }
        } else {
            val fallbackSheets = entries.entries
                .filter { it.key.startsWith("xl/worksheets/", true) && it.key.endsWith(".xml", true) }
                .sortedBy { it.key }
            fallbackSheets.mapIndexed { idx, entry ->
                parseWorksheet("Sheet${idx + 1}", entry.value, sharedStrings, currencyStyleIndices)
            }
        }

        val workbook = SpreadsheetWorkbook(
            sheets = sheets.ifEmpty { listOf(SpreadsheetSheet(name = "Sheet1")) },
            activeSheetIndex = 0
        )
        return ExcelFormulaEngine.recalculate(workbook)
    }

    fun writeXlsxFile(workbook: SpreadsheetWorkbook, outputFile: File) {
        val recalc = ExcelFormulaEngine.recalculate(workbook)
        FileOutputStream(outputFile).use { fos ->
            writeXlsx(recalc, fos)
            fos.flush()
        }
    }

    fun writeXlsx(workbook: SpreadsheetWorkbook, outputStream: OutputStream) {
        val recalc = ExcelFormulaEngine.recalculate(workbook)
        val outSheets = recalc.sheets.map { sheet ->
            val maxR = sheet.cells.keys.maxOfOrNull { it.row } ?: -1
            val maxC = sheet.cells.keys.maxOfOrNull { it.col } ?: 0
            val rows = if (maxR < 0) {
                emptyList()
            } else {
                (0..maxR).map { rIdx ->
                    val rowCellsInSheet = sheet.cells.filterKeys { it.row == rIdx }
                    val rowStyle = inferRowStyle(rowCellsInSheet.values)
                    val lastColInRow = rowCellsInSheet.keys.maxOfOrNull { it.col } ?: -1
                    val cellValues = if (lastColInRow < 0) {
                        emptyList()
                    } else {
                        (0..lastColInRow).map { cIdx ->
                            val cell = rowCellsInSheet[CellCoord(rIdx, cIdx)] ?: SpreadsheetCell()
                            when {
                                cell.isFormula -> XlsxExportWriter.CellValue.Formula(
                                    formula = cell.rawInput.trim().removePrefix("="),
                                    cachedNumericValue = cell.numericValue,
                                    isCurrency = cell.isCurrency
                                )
                                cell.rawInput.isNotBlank() && cell.rawInput.trim().toDoubleOrNull() != null &&
                                    cell.rawInput.trim().matches(Regex("""^[+-]?\d+(\.\d+)?$""")) -> {
                                    XlsxExportWriter.CellValue.Number(
                                        value = cell.rawInput.trim().toDouble(),
                                        isCurrency = cell.isCurrency
                                    )
                                }
                                else -> XlsxExportWriter.CellValue.Text(cell.rawInput)
                            }
                        }
                    }
                    XlsxExportWriter.SheetRow(
                        cells = cellValues,
                        style = mapToExportStyle(rowStyle)
                    )
                }
            }
            val widths = (0..maxC).map { cIdx ->
                sheet.columnWidths.getOrNull(cIdx) ?: 16.0
            }
            XlsxExportWriter.WorkbookSheet(
                name = sheet.name,
                columnWidths = widths,
                rows = rows
            )
        }
        XlsxExportWriter.writeMultiSheetXlsx(outputStream, outSheets)
    }

    fun readCsvFile(file: File): SpreadsheetWorkbook {
        val text = file.readText(StandardCharsets.UTF_8)
        return readDelimitedText(text, file.nameWithoutExtension.ifBlank { "Data" })
    }

    fun readDelimitedText(raw: String, sheetName: String = "Data"): SpreadsheetWorkbook {
        val normalized = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val lines = parseCsvLines(normalized)
        val delimiter = detectDelimiter(lines.firstOrNull().orEmpty())
        val cells = mutableMapOf<CellCoord, SpreadsheetCell>()
        var maxCols = 0
        lines.forEachIndexed { rIdx, line ->
            val fields = splitCsvLine(line, delimiter)
            if (fields.size > maxCols) maxCols = fields.size
            fields.forEachIndexed { cIdx, field ->
                if (field.isNotEmpty()) {
                    val style = if (rIdx == 0) SpreadsheetRowStyle.HEADER else SpreadsheetRowStyle.BODY
                    val numVal = if (!field.trimStart().startsWith("=")) field.trim().toDoubleOrNull() else null
                    cells[CellCoord(rIdx, cIdx)] = SpreadsheetCell(
                        rawInput = field,
                        computedText = field,
                        numericValue = numVal,
                        style = style
                    )
                }
            }
        }
        val widths = List(maxCols.coerceAtLeast(1)) { 18.0 }
        val wb = SpreadsheetWorkbook(
            sheets = listOf(
                SpreadsheetSheet(
                    name = SpreadsheetWorkbook.sanitizeUniqueSheetName(sheetName, emptySet()),
                    columnWidths = widths,
                    cells = cells,
                    minRows = maxOf(20, lines.size + 4),
                    minCols = maxOf(8, maxCols)
                )
            )
        )
        return ExcelFormulaEngine.recalculate(wb)
    }

    fun writeCsvFile(workbook: SpreadsheetWorkbook, outputFile: File, delimiter: Char = ',') {
        val recalc = ExcelFormulaEngine.recalculate(workbook)
        val sheet = recalc.activeSheet
        val maxR = sheet.cells.keys.maxOfOrNull { it.row } ?: -1
        val maxC = sheet.cells.keys.maxOfOrNull { it.col } ?: -1
        val sb = StringBuilder()
        if (maxR >= 0 && maxC >= 0) {
            for (r in 0..maxR) {
                val lineFields = (0..maxC).map { c ->
                    val cell = sheet.cells[CellCoord(r, c)]
                    val text = if (cell != null && cell.isFormula && cell.errorCode == null) {
                        cell.computedText
                    } else {
                        cell?.rawInput.orEmpty()
                    }
                    escapeCsvField(text, delimiter)
                }
                sb.append(lineFields.joinToString(delimiter.toString()))
                if (r < maxR) sb.append('\n')
            }
        }
        outputFile.writeText(sb.toString(), StandardCharsets.UTF_8)
    }

    private fun readEntryBounded(zip: ZipInputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = zip.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Ukuran berkas XML dalam arsip XLSX melebihi batas aman.")
            }
            baos.write(buf, 0, read)
        }
        return baos.toByteArray()
    }

    private fun createSafeParser(bytes: ByteArray): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false) }
        parser.setInput(bytes.inputStream(), "UTF-8")
        return parser
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = createSafeParser(bytes)
        var inSi = false
        var inT = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.DOCDECL) {
                throw SecurityException("XML DOCDECL tidak diizinkan.")
            }
            val local = parser.name?.substringAfter(':').orEmpty()
            when (event) {
                XmlPullParser.START_TAG -> when (local) {
                    "si" -> { inSi = true; current.setLength(0) }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inSi && inT) current.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> when (local) {
                    "t" -> inT = false
                    "si" -> {
                        result += current.toString()
                        inSi = false
                    }
                }
            }
            event = parser.nextToken()
        }
        return result
    }

    private fun parseCurrencyStyleIndices(bytes: ByteArray): Set<Int> {
        val customCurrencyFmtIds = mutableSetOf(3, 4, 5, 6, 7, 8, 41, 42, 43, 44)
        val currencyXfs = mutableSetOf<Int>()
        val parser = createSafeParser(bytes)
        var inCellXfs = false
        var xfIdx = 0
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.DOCDECL) throw SecurityException("XML DOCDECL tidak diizinkan.")
            val local = parser.name?.substringAfter(':').orEmpty()
            when (event) {
                XmlPullParser.START_TAG -> when (local) {
                    "numFmt" -> {
                        val id = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull()
                        val code = parser.getAttributeValue(null, "formatCode").orEmpty()
                        if (id != null && (code.contains("Rp", true) || code.contains("#,##0") || code.contains("$"))) {
                            customCurrencyFmtIds += id
                        }
                    }
                    "cellXfs" -> { inCellXfs = true; xfIdx = 0 }
                    "xf" -> if (inCellXfs) {
                        val numFmtId = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull() ?: 0
                        if (numFmtId in customCurrencyFmtIds) currencyXfs += xfIdx
                        xfIdx++
                    }
                }
                XmlPullParser.END_TAG -> if (local == "cellXfs") inCellXfs = false
            }
            event = parser.nextToken()
        }
        return currencyXfs
    }

    private fun parseWorkbookRels(bytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = createSafeParser(bytes)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.DOCDECL) throw SecurityException("XML DOCDECL tidak diizinkan.")
            if (event == XmlPullParser.START_TAG && parser.name?.substringAfter(':') == "Relationship") {
                val id = parser.getAttributeValue(null, "Id").orEmpty()
                val target = parser.getAttributeValue(null, "Target").orEmpty()
                if (id.isNotBlank() && target.isNotBlank()) map[id] = target
            }
            event = parser.nextToken()
        }
        return map
    }

    private fun parseWorkbookSheets(bytes: ByteArray): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val parser = createSafeParser(bytes)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.DOCDECL) throw SecurityException("XML DOCDECL tidak diizinkan.")
            if (event == XmlPullParser.START_TAG && parser.name?.substringAfter(':') == "sheet") {
                val name = parser.getAttributeValue(null, "name").orEmpty().ifBlank { "Sheet${list.size + 1}" }
                val rId = parser.getAttributeValue(null, "r:id")
                    ?: parser.getAttributeValue(null, "id").orEmpty()
                list += name to rId
            }
            event = parser.nextToken()
        }
        return list
    }

    private fun parseWorksheet(
        sheetName: String,
        bytes: ByteArray,
        sharedStrings: List<String>,
        currencyStyleIndices: Set<Int>
    ): SpreadsheetSheet {
        val cells = mutableMapOf<CellCoord, SpreadsheetCell>()
        val widths = mutableListOf<Double>()
        val parser = createSafeParser(bytes)

        var currentRow = -1
        var currentCol = -1
        var currentRef: String? = null
        var currentType: String? = null
        var currentStyleIdx = 0
        var inCell = false
        var inFormula = false
        var inValue = false
        var inInlineText = false
        val fBuf = StringBuilder()
        val vBuf = StringBuilder()
        val tBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.DOCDECL) throw SecurityException("XML DOCDECL tidak diizinkan.")
            val local = parser.name?.substringAfter(':').orEmpty()
            when (event) {
                XmlPullParser.START_TAG -> when (local) {
                    "col" -> {
                        val minC = parser.getAttributeValue(null, "min")?.toIntOrNull() ?: 1
                        val maxC = parser.getAttributeValue(null, "max")?.toIntOrNull() ?: minC
                        val w = parser.getAttributeValue(null, "width")?.toDoubleOrNull()?.coerceIn(6.0, 60.0) ?: 16.0
                        for (c in minC..maxC.coerceAtMost(200)) {
                            while (widths.size < c) widths += 16.0
                            widths[c - 1] = w
                        }
                    }
                    "row" -> {
                        val rAttr = parser.getAttributeValue(null, "r")?.toIntOrNull()
                        currentRow = if (rAttr != null) rAttr - 1 else currentRow + 1
                        currentCol = -1
                    }
                    "c" -> {
                        inCell = true
                        currentRef = parser.getAttributeValue(null, "r")
                        currentType = parser.getAttributeValue(null, "t")
                        currentStyleIdx = parser.getAttributeValue(null, "s")?.toIntOrNull() ?: 0
                        fBuf.setLength(0)
                        vBuf.setLength(0)
                        tBuf.setLength(0)
                    }
                    "f" -> if (inCell) inFormula = true
                    "v" -> if (inCell) inValue = true
                    "t" -> if (inCell) inInlineText = true
                }
                XmlPullParser.TEXT -> {
                    val txt = parser.text.orEmpty()
                    when {
                        inFormula -> fBuf.append(txt)
                        inValue -> vBuf.append(txt)
                        inInlineText -> tBuf.append(txt)
                    }
                }
                XmlPullParser.END_TAG -> when (local) {
                    "f" -> inFormula = false
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "c" -> {
                        if (inCell) {
                            val coord = currentRef?.let(CellCoord::parseA1)
                                ?: CellCoord(currentRow.coerceAtLeast(0), currentCol + 1)
                            currentRow = coord.row
                            currentCol = coord.col
                            val formulaStr = fBuf.toString().trim()
                            val valueStr = vBuf.toString()
                            val inlineStr = tBuf.toString()
                            val isCurr = currentStyleIdx in currencyStyleIndices
                            val styleGuess = inferStyleFromIndex(currentStyleIdx)

                            val raw = when {
                                formulaStr.isNotEmpty() -> "=$formulaStr"
                                currentType == "s" -> {
                                    val idx = valueStr.trim().toIntOrNull() ?: -1
                                    sharedStrings.getOrElse(idx) { "" }
                                }
                                currentType == "inlineStr" -> inlineStr
                                currentType == "b" -> if (valueStr.trim() == "1") "TRUE" else "FALSE"
                                else -> if (valueStr.isNotEmpty()) valueStr else inlineStr
                            }
                            if (raw.isNotEmpty()) {
                                val parsedNum = if (!raw.trimStart().startsWith("=")) raw.trim().toDoubleOrNull() else null
                                cells[coord] = SpreadsheetCell(
                                    rawInput = raw,
                                    computedText = if (formulaStr.isNotEmpty()) valueStr else raw,
                                    numericValue = parsedNum ?: valueStr.trim().toDoubleOrNull(),
                                    isCurrency = isCurr,
                                    style = styleGuess
                                )
                            }
                        }
                        inCell = false
                    }
                }
            }
            event = parser.nextToken()
        }

        val maxR = cells.keys.maxOfOrNull { it.row } ?: 0
        val maxC = maxOf(cells.keys.maxOfOrNull { it.col } ?: 0, widths.lastIndex.coerceAtLeast(0))
        return SpreadsheetSheet(
            name = sheetName,
            columnWidths = widths,
            cells = cells,
            minRows = maxOf(20, maxR + 3),
            minCols = maxOf(8, maxC + 1)
        )
    }

    private fun inferStyleFromIndex(styleIdx: Int): SpreadsheetRowStyle = when (styleIdx) {
        1 -> SpreadsheetRowStyle.TITLE
        2 -> SpreadsheetRowStyle.META
        3 -> SpreadsheetRowStyle.HEADER
        6, 7, 12 -> SpreadsheetRowStyle.SUMMARY
        8, 9, 11 -> SpreadsheetRowStyle.BODY_ALT
        else -> SpreadsheetRowStyle.BODY
    }

    private fun inferRowStyle(cells: Collection<SpreadsheetCell>): SpreadsheetRowStyle {
        val styles = cells.map { it.style }.toSet()
        return when {
            SpreadsheetRowStyle.HEADER in styles -> SpreadsheetRowStyle.HEADER
            SpreadsheetRowStyle.SUMMARY in styles -> SpreadsheetRowStyle.SUMMARY
            SpreadsheetRowStyle.TITLE in styles -> SpreadsheetRowStyle.TITLE
            SpreadsheetRowStyle.META in styles -> SpreadsheetRowStyle.META
            SpreadsheetRowStyle.BODY_ALT in styles -> SpreadsheetRowStyle.BODY_ALT
            cells.isEmpty() -> SpreadsheetRowStyle.BLANK
            else -> SpreadsheetRowStyle.BODY
        }
    }

    private fun mapToExportStyle(style: SpreadsheetRowStyle): XlsxExportWriter.RowStyle = when (style) {
        SpreadsheetRowStyle.TITLE -> XlsxExportWriter.RowStyle.TITLE
        SpreadsheetRowStyle.META -> XlsxExportWriter.RowStyle.META
        SpreadsheetRowStyle.BLANK -> XlsxExportWriter.RowStyle.BLANK
        SpreadsheetRowStyle.HEADER -> XlsxExportWriter.RowStyle.HEADER
        SpreadsheetRowStyle.BODY -> XlsxExportWriter.RowStyle.BODY
        SpreadsheetRowStyle.BODY_ALT -> XlsxExportWriter.RowStyle.BODY_ALT
        SpreadsheetRowStyle.SUMMARY -> XlsxExportWriter.RowStyle.SUMMARY
    }

    private fun parseCsvLines(text: String): List<String> {
        val lines = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '"') {
                current.append(ch)
                if (inQuotes && text.getOrNull(i + 1) == '"') {
                    current.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (ch == '\n' && !inQuotes) {
                lines += current.toString()
                current.setLength(0)
            } else {
                current.append(ch)
            }
            i++
        }
        if (current.isNotEmpty() || lines.isEmpty()) lines += current.toString()
        return lines
    }

    private fun detectDelimiter(firstLine: String): Char {
        val tabs = firstLine.count { it == '\t' }
        val semis = firstLine.count { it == ';' }
        val commas = firstLine.count { it == ',' }
        return when {
            tabs > semis && tabs > commas -> '\t'
            semis > commas -> ';'
            else -> ','
        }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (inQuotes && line.getOrNull(i + 1) == '"') {
                    current.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (ch == delimiter && !inQuotes) {
                fields += current.toString()
                current.setLength(0)
            } else {
                current.append(ch)
            }
            i++
        }
        fields += current.toString()
        return fields
    }

    private fun escapeCsvField(raw: String, delimiter: Char): String {
        val needsQuote = raw.contains(delimiter) || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        return if (!needsQuote) raw else "\"${raw.replace("\"", "\"\"")}\""
    }
}
