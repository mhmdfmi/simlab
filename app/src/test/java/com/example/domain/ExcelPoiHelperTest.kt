package com.example.domain

import com.example.domain.documents.CellCoord
import com.example.domain.documents.ExcelPoiHelper
import com.example.domain.documents.SpreadsheetCell
import com.example.domain.documents.SpreadsheetCellAlign
import com.example.domain.documents.SpreadsheetNumberFormat
import com.example.domain.documents.SpreadsheetSheet
import com.example.domain.documents.SpreadsheetWorkbook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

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
}
