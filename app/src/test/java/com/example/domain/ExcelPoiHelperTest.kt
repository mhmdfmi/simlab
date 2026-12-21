package com.example.domain

import com.example.domain.documents.CellCoord
import com.example.domain.documents.ExcelPoiHelper
import com.example.domain.documents.SpreadsheetCell
import com.example.domain.documents.SpreadsheetCellAlign
import com.example.domain.documents.SpreadsheetNumberFormat
import com.example.domain.documents.SpreadsheetSheet
import com.example.domain.documents.SpreadsheetWorkbook
import com.example.util.XlsxExportWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExcelPoiHelperTest {

    @Test
    fun writeAndReadXlsx_preservesValuesFormulasStylesDimensionsAndSheets() {
        val wb = SpreadsheetWorkbook(
            sheets = listOf(
                SpreadsheetSheet(
                    name = "Asset Inventory",
                    columnWidths = listOf(8.0, 20.0, 32.0),
                    rowHeightsDp = mapOf(0 to 44f, 2 to 36f),
                    cells = mapOf(
                        CellCoord(0, 0) to SpreadsheetCell(
                            rawInput = "INTEGRATED LABORATORY MANAGEMENT",
                            bold = true,
                            fontSizeSp = 15f,
                            textColorArgb = 0xFF4ADE80.toInt()
                        ),
                        CellCoord(1, 0) to SpreadsheetCell(
                            rawInput = "Asset Name",
                            bold = true,
                            fillColorArgb = 0xFF99F6E4.toInt(),
                            align = SpreadsheetCellAlign.CENTER
                        ),
                        CellCoord(1, 1) to SpreadsheetCell(
                            rawInput = "Qty",
                            bold = true,
                            fillColorArgb = 0xFFFFFFFF.toInt(), // Should normalize to null on read
                            textColorArgb = 0xFF000000.toInt()  // Should normalize to null on read
                        ),
                        CellCoord(2, 0) to SpreadsheetCell(rawInput = "Keyboard", italic = true),
                        CellCoord(2, 1) to SpreadsheetCell(rawInput = "12", numericValue = 12.0, numberFormat = SpreadsheetNumberFormat.NUMBER),
                        CellCoord(3, 1) to SpreadsheetCell(rawInput = "8", numericValue = 8.0),
                        CellCoord(4, 1) to SpreadsheetCell(rawInput = "=SUM(B3:B4)", bold = true)
                    )
                ),
                SpreadsheetSheet(
                    name = "Summary",
                    cells = mapOf(
                        CellCoord(0, 0) to SpreadsheetCell(rawInput = "Total", bold = true),
                        CellCoord(0, 1) to SpreadsheetCell(rawInput = "150000", numericValue = 150000.0, numberFormat = SpreadsheetNumberFormat.CURRENCY_IDR)
                    )
                )
            )
        )

        val out = ByteArrayOutputStream()
        ExcelPoiHelper.writeXlsx(wb, out)
        val roundTripped = ExcelPoiHelper.readXlsx(ByteArrayInputStream(out.toByteArray()))

        assertEquals(2, roundTripped.sheets.size)
        val inv = roundTripped.sheets[0]
        assertEquals("Asset Inventory", inv.name)
        assertEquals(20.0, inv.columnWidths[1], 1.0)
        assertEquals(44f, inv.rowHeightsDp[0] ?: 0f, 3.0f)

        val titleCell = inv.cellAt(0, 0)
        assertEquals("INTEGRATED LABORATORY MANAGEMENT", titleCell.rawInput)
        assertTrue(titleCell.bold)
        assertEquals(15f, titleCell.fontSizeSp ?: 0f, 0.5f)
        assertEquals(0xFF4ADE80.toInt(), titleCell.textColorArgb)

        val headerCell = inv.cellAt(1, 0)
        assertEquals(0xFF99F6E4.toInt(), headerCell.fillColorArgb)
        assertEquals(SpreadsheetCellAlign.CENTER, headerCell.align)

        // Pure white fill & pure black text normalized to null for automatic Dark Mode readability
        val unstyledHeader = inv.cellAt(1, 1)
        assertNull(unstyledHeader.fillColorArgb)
        assertNull(unstyledHeader.textColorArgb)

        assertTrue(inv.cellAt(2, 0).italic)
        assertEquals("=SUM(B3:B4)", inv.cellAt(4, 1).rawInput)
        assertEquals("20", inv.cellAt(4, 1).displayText)

        val summary = roundTripped.sheets[1]
        assertEquals("Summary", summary.name)
        assertEquals(SpreadsheetNumberFormat.CURRENCY_IDR, summary.cellAt(0, 1).numberFormat)
        assertEquals("Rp 150.000", summary.cellAt(0, 1).displayText)
    }

    @Test
    fun readXlsx_opensXlsxExportWriterInventoryReportWithEmbeddedImage() {
        val out = ByteArrayOutputStream()
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        XlsxExportWriter.writeXlsx(
            outputStream = out,
            sheetName = "Asset Inventory",
            columnWidths = listOf(6.0, 18.0, 26.0, 14.0),
            rows = listOf(
                XlsxExportWriter.SheetRow(
                    cells = listOf(XlsxExportWriter.CellValue.Text("LAPORAN INVENTARIS ASET")),
                    style = XlsxExportWriter.RowStyle.TITLE
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(XlsxExportWriter.CellValue.Text("SMK Muhammadiyah 2 Cileungsi")),
                    style = XlsxExportWriter.RowStyle.META
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text("No"),
                        XlsxExportWriter.CellValue.Text("Kode"),
                        XlsxExportWriter.CellValue.Text("Nama"),
                        XlsxExportWriter.CellValue.Text("Total")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Number(1),
                        XlsxExportWriter.CellValue.Text("AST-001"),
                        XlsxExportWriter.CellValue.Text("Komputer Lab"),
                        XlsxExportWriter.CellValue.Number(15.0, isCurrency = true)
                    ),
                    style = XlsxExportWriter.RowStyle.BODY
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text("GRAND TOTAL"),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Formula("SUM(D4:D4)", cachedNumericValue = 15.0, isCurrency = true)
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            ),
            images = listOf(XlsxExportWriter.EmbeddedImage(colIndex = 2, rowIndex = 3, jpegBytes = fakeJpeg))
        )

        val wb = ExcelPoiHelper.readXlsx(ByteArrayInputStream(out.toByteArray()))
        assertEquals(1, wb.sheets.size)
        val sheet = wb.activeSheet
        assertEquals("Asset Inventory", sheet.name)
        assertEquals("LAPORAN INVENTARIS ASET", sheet.cellAt(0, 0).displayText)
        assertEquals("Komputer Lab", sheet.cellAt(3, 2).displayText)
        assertEquals("=SUM(D4:D4)", sheet.cellAt(4, 3).rawInput)
        assertEquals("15", sheet.cellAt(4, 3).computedText)
    }

    @Test
    fun readXlsxWithFallback_usesSpreadsheetCodecWhenPoiThrowsLinkageError() {
        val out = ByteArrayOutputStream()
        XlsxExportWriter.writeXlsx(
            outputStream = out,
            sheetName = "Asset Inventory",
            columnWidths = listOf(8.0, 20.0),
            rows = listOf(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text("No"),
                        XlsxExportWriter.CellValue.Text("Asset")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Number(1),
                        XlsxExportWriter.CellValue.Text("Router MikroTik")
                    ),
                    style = XlsxExportWriter.RowStyle.BODY
                )
            )
        )

        var fallbackCalled = false
        val wb = ExcelPoiHelper.readXlsxWithFallback(
            bytes = out.toByteArray(),
            poiReader = { throw NoClassDefFoundError("Simulated R8 stripped XSSFWorkbook") },
            fallbackReader = { bytes ->
                fallbackCalled = true
                com.example.domain.documents.SpreadsheetCodec.readXlsx(ByteArrayInputStream(bytes))
            }
        )

        assertTrue(fallbackCalled)
        assertEquals("Asset Inventory", wb.activeSheet.name)
        assertEquals("Router MikroTik", wb.activeSheet.cellAt(1, 1).displayText)
    }
}
