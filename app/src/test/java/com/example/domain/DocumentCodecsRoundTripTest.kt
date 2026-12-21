package com.example.domain

import com.example.domain.documents.CellCoord
import com.example.domain.documents.DocxEditableBlock
import com.example.domain.documents.DocxEditableDocument
import com.example.domain.documents.DocxEditableEngine
import com.example.domain.documents.DocxTextAlign
import com.example.domain.documents.NormalizedPoint
import com.example.domain.documents.PdfAnnotationDocument
import com.example.domain.documents.PdfPageAnnotation
import com.example.domain.documents.SpreadsheetCell
import com.example.domain.documents.SpreadsheetCodec
import com.example.domain.documents.SpreadsheetRowStyle
import com.example.domain.documents.SpreadsheetSheet
import com.example.domain.documents.SpreadsheetWorkbook
import com.example.util.XlsxExportWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DocumentCodecsRoundTripTest {

    @Test
    fun xlsxRoundTripPreservesFormulasAndRecalculates() {
        val originalBaos = ByteArrayOutputStream()
        XlsxExportWriter.writeXlsx(
            outputStream = originalBaos,
            sheetName = "Inventaris",
            columnWidths = listOf(18.0, 14.0),
            rows = listOf(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text("Item"),
                        XlsxExportWriter.CellValue.Text("Qty")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text("PC"),
                        XlsxExportWriter.CellValue.Number(15)
                    )
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text("Monitor"),
                        XlsxExportWriter.CellValue.Number(20)
                    )
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text("Total"),
                        XlsxExportWriter.CellValue.Formula("SUM(B2:B3)", cachedNumericValue = 35.0)
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            )
        )

        val loaded = SpreadsheetCodec.readXlsx(ByteArrayInputStream(originalBaos.toByteArray()))
        assertEquals("Inventaris", loaded.activeSheet.name)
        assertEquals("=SUM(B2:B3)", loaded.activeSheet.cellAt(3, 1).rawInput)
        assertEquals("35", loaded.activeSheet.cellAt(3, 1).displayText)

        // Edit B2 from 15 -> 25 and round-trip save
        val edited = loaded.updateActiveSheet { it.withCell(1, 1, "25") }
        val savedBaos = ByteArrayOutputStream()
        SpreadsheetCodec.writeXlsx(edited, savedBaos)

        val reloaded = SpreadsheetCodec.readXlsx(ByteArrayInputStream(savedBaos.toByteArray()))
        assertEquals("=SUM(B2:B3)", reloaded.activeSheet.cellAt(3, 1).rawInput)
        assertEquals("45", reloaded.activeSheet.cellAt(3, 1).displayText)
    }

    @Test
    fun csvAutoDetectsSemicolonAndEvaluatesFormulas() {
        val raw = "Nama;Jumlah\nMouse;4\nKeyboard;6\nTotal;=SUM(B2:B3)"
        val wb = SpreadsheetCodec.readDelimitedText(raw, "CSVTest")
        assertEquals("10", wb.activeSheet.cellAt(3, 1).displayText)

        val tempOut = File.createTempFile("simlab_csv_test", ".csv")
        try {
            SpreadsheetCodec.writeCsvFile(wb, tempOut, ',')
            val content = tempOut.readText()
            assertTrue(content.contains("Total,10"))
        } finally {
            tempOut.delete()
        }
    }

    @Test
    fun docxRoundTripPreservesHeadingsParagraphsAndTables() {
        val doc = DocxEditableDocument(
            isLandscape = false,
            footerText = "SIMLAB Footer",
            blocks = listOf(
                DocxEditableBlock.Paragraph(
                    text = "SOP Penggunaan Lab",
                    bold = true,
                    isHeading = true,
                    align = DocxTextAlign.CENTER,
                    fontSizePt = 14f
                ),
                DocxEditableBlock.Paragraph(
                    text = "Pastikan komputer dimatikan setelah praktikum.",
                    italic = true
                ),
                DocxEditableBlock.Table(
                    rows = listOf(
                        listOf("No", "Langkah"),
                        listOf("1", "Periksa kabel daya")
                    ),
                    hasHeaderRow = true
                )
            )
        )
        val tempFile = File.createTempFile("simlab_docx_test", ".docx")
        try {
            DocxEditableEngine.writeFile(doc, tempFile)
            val parsed = DocxEditableEngine.parseFile(tempFile)
            assertEquals(3, parsed.blocks.size)
            val heading = parsed.blocks[0] as DocxEditableBlock.Paragraph
            assertEquals("SOP Penggunaan Lab", heading.text)
            assertTrue(heading.isHeading)
            assertEquals(DocxTextAlign.CENTER, heading.align)
            val table = parsed.blocks[2] as DocxEditableBlock.Table
            assertEquals("Periksa kabel daya", table.rows[1][1])
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun docxRoundTripPreservesRunsJustifyShadingAndPaperSize() {
        val doc = DocxEditableDocument(
            paperSize = com.example.domain.documents.DocxPaperSize.F4_FOLIO,
            isLandscape = false,
            headerText = "SIMLAB Header",
            footerText = "SIMLAB Footer",
            blocks = listOf(
                DocxEditableBlock.Paragraph(
                    text = "EDUKASI JUDI ONLINE BAGI PELAJAR",
                    align = DocxTextAlign.CENTER,
                    runs = listOf(
                        com.example.domain.documents.DocxTextRun(text = "EDUKASI JUDI ", bold = true, fontSizePt = 13f, fontFamily = "Times New Roman"),
                        com.example.domain.documents.DocxTextRun(text = "ONLINE", bold = true, italic = true, fontSizePt = 13f, fontFamily = "Times New Roman"),
                        com.example.domain.documents.DocxTextRun(text = " BAGI PELAJAR", bold = true, fontSizePt = 13f, fontFamily = "Times New Roman")
                    )
                ),
                DocxEditableBlock.Paragraph(
                    text = "Proposal kegiatan ini telah disetujui dan disahkan oleh pembimbing.",
                    align = DocxTextAlign.JUSTIFY,
                    lineSpacingMultiple = 1.5f
                ),
                DocxEditableBlock.Table(
                    rows = listOf(
                        listOf("Nama", "NIM"),
                        listOf("Fahmi", "2026001")
                    ),
                    hasHeaderRow = true,
                    columnWeights = listOf(0.7f, 0.3f)
                )
            )
        )
        val tempFile = File.createTempFile("simlab_docx_rich_test", ".docx")
        try {
            DocxEditableEngine.writeFile(doc, tempFile)
            val parsed = DocxEditableEngine.parseFile(tempFile)
            assertEquals(12240, parsed.customWidthTwips)
            assertEquals(18720, parsed.customHeightTwips)
            assertEquals("SIMLAB Header", parsed.headerText)
            assertEquals("SIMLAB Footer", parsed.footerText)

            val titleP = parsed.blocks[0] as DocxEditableBlock.Paragraph
            assertEquals(DocxTextAlign.CENTER, titleP.align)
            assertTrue(titleP.runs.any { it.text.contains("ONLINE") && it.italic && it.bold })

            val bodyP = parsed.blocks[1] as DocxEditableBlock.Paragraph
            assertEquals(DocxTextAlign.JUSTIFY, bodyP.align)

            val tbl = parsed.blocks[2] as DocxEditableBlock.Table
            assertEquals("D9D9D9", tbl.richRows[0][0].shadingHex)
            assertTrue(tbl.columnWeights.size == 2 && tbl.columnWeights[0] > tbl.columnWeights[1])
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun pdfAnnotationUndoRedoAndClearWorkPerPage() {
        val stroke = PdfPageAnnotation.Stroke(
            pageIndex = 0,
            colorArgb = 0xFFDC2626.toInt(),
            points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.3f, 0.3f))
        )
        var doc = PdfAnnotationDocument()
        assertFalse(doc.hasAnyAnnotations)
        doc = doc.addAnnotation(stroke)
        assertTrue(doc.canUndo(0))
        assertFalse(doc.canRedo(0))

        doc = doc.undo(0)
        assertFalse(doc.hasAnyAnnotations)
        assertTrue(doc.canRedo(0))

        doc = doc.redo(0)
        assertEquals(1, doc.annotationsForPage(0).size)

        doc = doc.clearPage(0)
        assertFalse(doc.hasAnyAnnotations)
    }

    @Test
    fun spreadsheetModelHandlesCurrencyFlag() {
        val sheet = SpreadsheetSheet(
            name = "Biaya",
            cells = mapOf(
                CellCoord(0, 0) to SpreadsheetCell(
                    rawInput = "150000",
                    isCurrency = true,
                    style = SpreadsheetRowStyle.SUMMARY
                )
            )
        )
        val wb = SpreadsheetWorkbook(sheets = listOf(sheet))
        assertEquals("150000", wb.activeSheet.cellAt(0, 0).displayText)
    }
}
