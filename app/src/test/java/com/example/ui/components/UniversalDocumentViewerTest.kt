package com.example.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.example.domain.documents.CellCoord
import com.example.domain.documents.DocxEditableBlock
import com.example.domain.documents.DocxEditableDocument
import com.example.domain.documents.ExcelFormulaEngine
import com.example.domain.documents.SpreadsheetCell
import com.example.domain.documents.SpreadsheetSheet
import com.example.domain.documents.SpreadsheetWorkbook
import com.example.ui.components.documents.viewer.DocxViewerEditor
import com.example.ui.components.documents.viewer.SpreadsheetViewerEditor
import com.example.ui.theme.SimlabTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UniversalDocumentViewerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun spreadsheetEditorRecalculatesFormulaWhenApplied() {
        var latestWorkbook = ExcelFormulaEngine.recalculate(
            SpreadsheetWorkbook(
                sheets = listOf(
                    SpreadsheetSheet(
                        name = "Sheet1",
                        cells = mapOf(
                            CellCoord(0, 0) to SpreadsheetCell(rawInput = "10"),
                            CellCoord(0, 1) to SpreadsheetCell(rawInput = "20")
                        )
                    )
                )
            )
        )

        composeRule.setContent {
            SimlabTheme {
                SpreadsheetViewerEditor(
                    workbook = latestWorkbook,
                    isEditMode = true,
                    onWorkbookChange = { latestWorkbook = it }
                )
            }
        }

        composeRule.onNodeWithTag("spreadsheet_formula_input").performTextReplacement("=B1*3")
        composeRule.onNodeWithTag("btn_apply_formula").performClick()
        composeRule.waitForIdle()

        assertEquals("=B1*3", latestWorkbook.activeSheet.cellAt(0, 0).rawInput)
        assertEquals("60", latestWorkbook.activeSheet.cellAt(0, 0).displayText)
        composeRule.onNodeWithTag("viewer_two_finger_zoom_box").assertIsDisplayed()
    }

    @Test
    fun docxEditorAddsParagraphBlockInEditMode() {
        var latestDoc = DocxEditableDocument(
            blocks = listOf(DocxEditableBlock.Paragraph(text = "Isi awal dokumen"))
        )

        composeRule.setContent {
            SimlabTheme {
                DocxViewerEditor(
                    document = latestDoc,
                    isEditMode = true,
                    onDocumentChange = { latestDoc = it }
                )
            }
        }

        composeRule.onNodeWithTag("btn_docx_add_paragraph").performClick()
        composeRule.waitForIdle()

        assertEquals(2, latestDoc.blocks.size)
        assertTrue(latestDoc.blocks.last() is DocxEditableBlock.Paragraph)
    }

    @Test
    fun docxPreviewRendersPaperContent() {
        val doc = DocxEditableDocument(
            blocks = listOf(
                DocxEditableBlock.Paragraph(text = "SOP Lab TKJ", isHeading = true, bold = true),
                DocxEditableBlock.Paragraph(text = "Matikan seluruh PC setelah selesai.")
            )
        )

        composeRule.setContent {
            SimlabTheme {
                DocxViewerEditor(
                    document = doc,
                    isEditMode = false,
                    onDocumentChange = {}
                )
            }
        }

        composeRule.onNodeWithText("SOP Lab TKJ").assertIsDisplayed()
        composeRule.onNodeWithText("Matikan seluruh PC setelah selesai.").assertIsDisplayed()
    }
}
