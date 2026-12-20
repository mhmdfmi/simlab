package com.example.domain

import com.example.domain.documents.CellCoord
import com.example.domain.documents.ExcelFormulaEngine
import com.example.domain.documents.SpreadsheetCell
import com.example.domain.documents.SpreadsheetSheet
import com.example.domain.documents.SpreadsheetWorkbook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExcelFormulaEngineTest {

    private fun wbWith(vararg entries: Pair<String, String>): SpreadsheetWorkbook {
        val cells = entries.associate { (ref, raw) ->
            val coord = CellCoord.parseA1(ref)!!
            coord to SpreadsheetCell(rawInput = raw)
        }
        return SpreadsheetWorkbook(sheets = listOf(SpreadsheetSheet(name = "Sheet1", cells = cells)))
    }

    @Test
    fun evaluatesArithmeticAndPrecedence() {
        val wb = ExcelFormulaEngine.recalculate(
            wbWith(
                "A1" to "10",
                "A2" to "3",
                "B1" to "=A1+A2*2",
                "B2" to "=(A1+A2)*2",
                "B3" to "=A2^3-1",
                "B4" to "=-A1+5"
            )
        )
        val sheet = wb.activeSheet
        assertEquals("16", sheet.cellAt(0, 1).displayText)
        assertEquals("26", sheet.cellAt(1, 1).displayText)
        assertEquals("26", sheet.cellAt(2, 1).displayText)
        assertEquals("-5", sheet.cellAt(3, 1).displayText)
    }

    @Test
    fun evaluatesAggregateFunctionsOnRanges() {
        val wb = ExcelFormulaEngine.recalculate(
            wbWith(
                "A1" to "10",
                "A2" to "20",
                "A3" to "30",
                "A4" to "Text",
                "A5" to "",
                "B1" to "=SUM(A1:A5)",
                "B2" to "=AVERAGE(A1:A5)",
                "B3" to "=COUNT(A1:A5)",
                "B4" to "=COUNTA(A1:A5)",
                "B5" to "=MIN(A1:A5)",
                "B6" to "=MAX(A1:A5)"
            )
        )
        val s = wb.activeSheet
        assertEquals("60", s.cellAt(0, 1).displayText)
        assertEquals("20", s.cellAt(1, 1).displayText)
        assertEquals("3", s.cellAt(2, 1).displayText)
        assertEquals("4", s.cellAt(3, 1).displayText)
        assertEquals("10", s.cellAt(4, 1).displayText)
        assertEquals("30", s.cellAt(5, 1).displayText)
    }

    @Test
    fun evaluatesIfSumifAndRoundWithCommaAndSemicolon() {
        val wb = ExcelFormulaEngine.recalculate(
            wbWith(
                "A1" to "Baik",
                "A2" to "Rusak",
                "A3" to "Baik",
                "B1" to "12",
                "B2" to "5",
                "B3" to "8",
                "C1" to "=SUMIF(A1:A3,\"Baik\",B1:B3)",
                "C2" to "=IF(C1>=20,\"Lengkap\",\"Kurang\")",
                "C3" to "=IF(B2>10;\"Tinggi\";\"Rendah\")",
                "C4" to "=ROUND(10/3,2)",
                "C5" to "=SUMIF(B1:B3,\">=8\")"
            )
        )
        val s = wb.activeSheet
        assertEquals("20", s.cellAt(0, 2).displayText)
        assertEquals("Lengkap", s.cellAt(1, 2).displayText)
        assertEquals("Rendah", s.cellAt(2, 2).displayText)
        assertEquals("3.33", s.cellAt(3, 2).displayText)
        assertEquals("20", s.cellAt(4, 2).displayText)
    }

    @Test
    fun evaluatesCrossSheetReferenceAndAbsoluteRef() {
        val s1 = SpreadsheetSheet(
            name = "Data",
            cells = mapOf(
                CellCoord(0, 0) to SpreadsheetCell(rawInput = "25"),
                CellCoord(1, 0) to SpreadsheetCell(rawInput = "75")
            )
        )
        val s2 = SpreadsheetSheet(
            name = "Summary",
            cells = mapOf(
                CellCoord(0, 0) to SpreadsheetCell(rawInput = "=SUM(Data!A1:A2)"),
                CellCoord(0, 1) to SpreadsheetCell(rawInput = "=\$A\$1*2")
            )
        )
        val wb = ExcelFormulaEngine.recalculate(SpreadsheetWorkbook(sheets = listOf(s1, s2), activeSheetIndex = 1))
        assertEquals("100", wb.sheets[1].cellAt(0, 0).displayText)
        assertEquals("200", wb.sheets[1].cellAt(0, 1).displayText)
    }

    @Test
    fun detectsCircularReferenceAndStandardErrors() {
        val wb = ExcelFormulaEngine.recalculate(
            wbWith(
                "A1" to "=B1+1",
                "B1" to "=A1+1",
                "C1" to "=10/0",
                "C2" to "=UNKNOWNFN(1)",
                "C3" to "=MissingSheet!A1"
            )
        )
        val s = wb.activeSheet
        assertEquals("#CYCLE!", s.cellAt(0, 0).errorCode)
        assertEquals("#CYCLE!", s.cellAt(0, 1).errorCode)
        assertEquals("#DIV/0!", s.cellAt(0, 2).errorCode)
        assertEquals("#NAME?", s.cellAt(1, 2).errorCode)
        assertEquals("#REF!", s.cellAt(2, 2).errorCode)
        assertNull(s.cellAt(0, 2).numericValue)
    }

    @Test
    fun rowInsertionAndDeletionMaintainValidCoords() {
        val wb = wbWith("A1" to "Header", "A2" to "10", "A3" to "20")
        val inserted = wb.activeSheet.withInsertedRow(1)
        assertEquals("Header", inserted.cellAt(0, 0).rawInput)
        assertEquals("", inserted.cellAt(1, 0).rawInput)
        assertEquals("10", inserted.cellAt(2, 0).rawInput)
        val deleted = inserted.withDeletedRow(1)
        assertEquals("10", deleted.cellAt(1, 0).rawInput)
        assertTrue(deleted.rowCount >= 20)
    }
}
