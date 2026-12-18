package com.example.util

import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin OOXML (.xlsx) workbook writer supporting:
 * - Single-sheet or Multi-sheet workbooks
 * - Styled titles, headers, borders, zebra rows, numeric cells, and summary/total rows
 * - Embedded JPEG images anchored cleanly inside target cells (Excel, LibreOffice, Google Sheets)
 */
object XlsxExportWriter {

    sealed interface CellValue {
        data class Text(val value: String) : CellValue
        data class Number(
            val value: Double,
            val isCurrency: Boolean = false
        ) : CellValue {
            constructor(intVal: Int, isCurrency: Boolean = false) : this(intVal.toDouble(), isCurrency)
        }
        data class Formula(
            val formula: String,
            val cachedNumericValue: Double? = null,
            val isCurrency: Boolean = false
        ) : CellValue
    }

    enum class RowStyle {
        TITLE,
        META,
        BLANK,
        HEADER,
        BODY,
        BODY_ALT,
        SUMMARY
    }

    data class SheetRow(
        val cells: List<CellValue>,
        val style: RowStyle = RowStyle.BODY,
        val customHeightPt: Double? = null
    )

    /**
     * @param colIndex 0-based column index
     * @param rowIndex 0-based row index (matching SheetRow list index)
     * @param jpegBytes Raw JPEG bytes
     */
    data class EmbeddedImage(
        val colIndex: Int,
        val rowIndex: Int,
        val jpegBytes: ByteArray
    )

    data class WorkbookSheet(
        val name: String,
        val columnWidths: List<Double>,
        val rows: List<SheetRow>
    )

    fun writeXlsx(
        outputStream: OutputStream,
        sheetName: String,
        columnWidths: List<Double>,
        rows: List<SheetRow>,
        images: List<EmbeddedImage> = emptyList()
    ) {
        val safeSheetName = sanitizeSheetName(sheetName, emptySet())
        val hasImages = images.isNotEmpty()
        val imageRowIndices = images.map { it.rowIndex }.toSet()

        ZipOutputStream(outputStream).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", buildContentTypesXml(1, hasImages))
            writeZipEntry(zip, "_rels/.rels", buildRootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", buildWorkbookXml(listOf(safeSheetName)))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(1))
            writeZipEntry(zip, "xl/styles.xml", buildStylesXml())
            writeZipEntry(
                zip,
                "xl/worksheets/sheet1.xml",
                buildWorksheetXml(columnWidths, rows, imageRowIndices, hasImages)
            )

            if (hasImages) {
                writeZipEntry(zip, "xl/worksheets/_rels/sheet1.xml.rels", buildWorksheetRelsXml())
                writeZipEntry(zip, "xl/drawings/_rels/drawing1.xml.rels", buildDrawingRelsXml(images.size))
                writeZipEntry(zip, "xl/drawings/drawing1.xml", buildDrawingXml(images))
                images.forEachIndexed { idx, img ->
                    zip.putNextEntry(ZipEntry("xl/media/image${idx + 1}.jpg"))
                    zip.write(img.jpegBytes)
                    zip.closeEntry()
                }
            }
        }
    }

    fun writeMultiSheetXlsx(
        outputStream: OutputStream,
        sheets: List<WorkbookSheet>
    ) {
        val effectiveSheets = if (sheets.isEmpty()) {
            listOf(WorkbookSheet("Summary", listOf(20.0), emptyList()))
        } else {
            sheets
        }
        val usedNames = mutableSetOf<String>()
        val safeNames = effectiveSheets.map { sheet ->
            val unique = sanitizeSheetName(sheet.name, usedNames)
            usedNames.add(unique.lowercase())
            unique
        }

        ZipOutputStream(outputStream).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", buildContentTypesXml(effectiveSheets.size, hasImages = false))
            writeZipEntry(zip, "_rels/.rels", buildRootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", buildWorkbookXml(safeNames))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(effectiveSheets.size))
            writeZipEntry(zip, "xl/styles.xml", buildStylesXml())
            effectiveSheets.forEachIndexed { index, sheet ->
                val sheetFile = "xl/worksheets/sheet${index + 1}.xml"
                writeZipEntry(
                    zip,
                    sheetFile,
                    buildWorksheetXml(sheet.columnWidths, sheet.rows, emptySet(), hasImages = false)
                )
            }
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    internal fun columnLetter(colIndex: Int): String {
        var n = colIndex
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    internal fun sanitizeSheetName(name: String, usedLower: Set<String>): String {
        val cleaned = name.replace(Regex("[:\\\\/?*\\[\\]]"), " ").trim().ifBlank { "Report" }
        val base = if (cleaned.length > 31) cleaned.take(31) else cleaned
        if (base.lowercase() !in usedLower) return base
        var suffix = 2
        while (true) {
            val tag = " $suffix"
            val candidate = (base.take(31 - tag.length) + tag).trim()
            if (candidate.lowercase() !in usedLower) return candidate
            suffix++
        }
    }

    private fun formatNumericValue(value: Double): String {
        if (!value.isFinite()) return "0"
        return if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            value.toString()
        }
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val code = ch.code
            val isValidXmlChar = code == 0x9 || code == 0xA || code == 0xD ||
                (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (!isValidXmlChar) continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun buildContentTypesXml(sheetCount: Int, hasImages: Boolean): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        if (hasImages) {
            append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
        }
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        for (idx in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$idx.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        if (hasImages) {
            append("""<Override PartName="/xl/drawings/drawing1.xml" ContentType="application/vnd.openxmlformats-officedocument.drawing+xml"/>""")
        }
        append("</Types>")
    }

    private fun buildRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun buildWorkbookXml(sheetNames: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        sheetNames.forEachIndexed { idx, name ->
            val id = idx + 1
            append("""<sheet name="${escapeXml(name)}" sheetId="$id" r:id="rId$id"/>""")
        }
        append("</sheets>")
        append("""<calcPr fullCalcOnLoad="1"/>""")
        append("</workbook>")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (idx in 1..sheetCount) {
            append("""<Relationship Id="rId$idx" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$idx.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<fonts count="5">
<font><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
<font><b/><sz val="13"/><color rgb="FF0F766E"/><name val="Calibri"/></font>
<font><sz val="10"/><color rgb="FF475569"/><name val="Calibri"/></font>
<font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
<font><b/><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
</fonts>
<fills count="5">
<fill><patternFill patternType="none"/></fill>
<fill><patternFill patternType="gray125"/></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FF0F766E"/><bgColor indexed="64"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFCCFBF1"/><bgColor indexed="64"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/><bgColor indexed="64"/></patternFill></fill>
</fills>
<borders count="2">
<border><left/><right/><top/><bottom/><diagonal/></border>
<border>
<left style="thin"><color rgb="FFCBD5E1"/></left>
<right style="thin"><color rgb="FFCBD5E1"/></right>
<top style="thin"><color rgb="FFCBD5E1"/></top>
<bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
<diagonal/>
</border>
</borders>
<cellStyleXfs count="1">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
</cellStyleXfs>
<cellXfs count="13">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>
<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="top" wrapText="1"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="0" fontId="4" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
<xf numFmtId="0" fontId="4" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="top" wrapText="1"/></xf>
<xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="3" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="3" fontId="0" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="3" fontId="4" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
</cellXfs>
</styleSheet>"""

    private fun buildWorksheetXml(
        columnWidths: List<Double>,
        rows: List<SheetRow>,
        imageRowIndices: Set<Int>,
        hasImages: Boolean
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        if (columnWidths.isNotEmpty()) {
            append("<cols>")
            columnWidths.forEachIndexed { idx, w ->
                val colNum = idx + 1
                append("""<col min="$colNum" max="$colNum" width="$w" customWidth="1"/>""")
            }
            append("</cols>")
        }
        append("<sheetData>")
        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            val height = row.customHeightPt ?: when {
                rIdx in imageRowIndices -> 96.0
                row.style == RowStyle.HEADER -> 28.0
                row.style == RowStyle.SUMMARY -> 24.0
                else -> null
            }
            if (height != null) {
                append("""<row r="$rowNum" ht="$height" customHeight="1">""")
            } else {
                append("""<row r="$rowNum">""")
            }
            row.cells.forEachIndexed { cIdx, cell ->
                val ref = "${columnLetter(cIdx)}$rowNum"
                val isNum = cell is CellValue.Number || cell is CellValue.Formula
                val isCurr = (cell as? CellValue.Number)?.isCurrency == true ||
                    (cell as? CellValue.Formula)?.isCurrency == true
                val styleIdx = when (row.style) {
                    RowStyle.TITLE -> 1
                    RowStyle.META -> 2
                    RowStyle.BLANK -> 0
                    RowStyle.HEADER -> 3
                    RowStyle.BODY -> if (isCurr) 10 else if (isNum) 5 else 4
                    RowStyle.BODY_ALT -> if (isCurr) 11 else if (isNum) 9 else 8
                    RowStyle.SUMMARY -> if (isCurr) 12 else if (isNum) 7 else 6
                }
                when (cell) {
                    is CellValue.Number -> {
                        val numText = formatNumericValue(cell.value)
                        append("""<c r="$ref" s="$styleIdx"><v>$numText</v></c>""")
                    }
                    is CellValue.Formula -> {
                        val cleanFormula = cell.formula.trim().removePrefix("=")
                        append("""<c r="$ref" s="$styleIdx"><f>${escapeXml(cleanFormula)}</f>""")
                        if (cell.cachedNumericValue != null) {
                            append("<v>${formatNumericValue(cell.cachedNumericValue)}</v>")
                        }
                        append("</c>")
                    }
                    is CellValue.Text -> {
                        append("""<c r="$ref" t="inlineStr" s="$styleIdx"><is><t xml:space="preserve">${escapeXml(cell.value)}</t></is></c>""")
                    }
                }
            }
            append("</row>")
        }
        append("</sheetData>")
        if (hasImages) {
            append("""<drawing r:id="rId1"/>""")
        }
        append("</worksheet>")
    }

    private fun buildWorksheetRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing1.xml"/>
</Relationships>"""

    private fun buildDrawingRelsXml(imageCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..imageCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/image$i.jpg"/>""")
        }
        append("</Relationships>")
    }

    private fun buildDrawingXml(images: List<EmbeddedImage>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        images.forEachIndexed { idx, img ->
            val id = idx + 1
            append("""<xdr:twoCellAnchor editAs="oneCell">""")
            append("""<xdr:from><xdr:col>${img.colIndex}</xdr:col><xdr:colOff>25400</xdr:colOff><xdr:row>${img.rowIndex}</xdr:row><xdr:rowOff>25400</xdr:rowOff></xdr:from>""")
            append("""<xdr:to><xdr:col>${img.colIndex + 1}</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>${img.rowIndex + 1}</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:to>""")
            append("<xdr:pic>")
            append("<xdr:nvPicPr>")
            append("""<xdr:cNvPr id="$id" name="ProofPhoto$id"/>""")
            append("""<xdr:cNvPicPr><a:picLocks noChangeAspect="1"/></xdr:cNvPicPr>""")
            append("</xdr:nvPicPr>")
            append("<xdr:blipFill>")
            append("""<a:blip r:embed="rId$id"/>""")
            append("<a:stretch><a:fillRect/></a:stretch>")
            append("</xdr:blipFill>")
            append("<xdr:spPr>")
            append("""<a:xfrm><a:off x="0" y="0"/><a:ext cx="1100000" cy="1100000"/></a:xfrm>""")
            append("""<a:prstGeom prst="rect"><a:avLst/></a:prstGeom>""")
            append("</xdr:spPr>")
            append("</xdr:pic>")
            append("<xdr:clientData/>")
            append("</xdr:twoCellAnchor>")
        }
        append("</xdr:wsDr>")
    }
}
