package com.example.domain.documents

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.example.ui.components.documents.viewer.DocumentZoomController
import com.example.ui.components.documents.viewer.calculateFocalZoomOffset
import com.example.ui.components.documents.viewer.clampZoomOffset
import com.example.ui.components.documents.viewer.computePdfViewportCropNorm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentViewerWpsEnginesTest {

    @Test
    fun focalZoom_keepsCentroidStationaryOnZoomInAndResetsOnZoomOut() {
        val size = IntSize(1000, 1600)
        val centroid = Offset(800f, 800f) // +300px right of center (500, 800)

        val zoomedInOffset = calculateFocalZoomOffset(
            currentOffset = Offset.Zero,
            currentScale = 1.0f,
            targetScale = 2.0f,
            centroid = centroid,
            containerSize = size
        )
        // Content point at +300 from center shifts by -300 so it remains under centroid
        assertEquals(-300f, zoomedInOffset.x, 0.5f)
        assertEquals(0f, zoomedInOffset.y, 0.5f)

        val resetOffset = clampZoomOffset(zoomedInOffset, targetScale = 1.0f, containerSize = size)
        assertEquals(Offset.Zero, resetOffset)
    }

    @Test
    fun zoomController_locksMinScaleAtOneHundredPercent() {
        val ctrl = DocumentZoomController(minScale = 0.5f, maxScale = 4.0f)
        assertEquals(1.0f, ctrl.minScale, 0.0001f)
        ctrl.setZoomPreset(0.75f)
        assertEquals(1.0f, ctrl.scale, 0.0001f)
        assertEquals(Offset.Zero, ctrl.offset)
        ctrl.setZoomPreset(2.0f)
        assertEquals(2.0f, ctrl.scale, 0.0001f)
        ctrl.setZoomPreset(5.5f)
        assertEquals(4.0f, ctrl.scale, 0.0001f)
    }

    @Test
    fun pdfViewportCrop_onlyTriggersAboveOnePointFiveZoom() {
        val container = IntSize(1000, 1500)
        assertNull(computePdfViewportCropNorm(1.0f, Offset.Zero, container, 0f, 1400f))
        assertNull(computePdfViewportCropNorm(1.5f, Offset.Zero, container, 0f, 1400f))

        val crop = computePdfViewportCropNorm(2.0f, Offset.Zero, container, 0f, 1500f)
        assertNotNull(crop)
        assertEquals(0.25f, crop!!.left, 0.02f)
        assertEquals(0.75f, crop.right, 0.02f)
        assertEquals(0.25f, crop.top, 0.02f)
        assertEquals(0.75f, crop.bottom, 0.02f)
    }

    @Test
    fun pdfAnnotation_eraseNearRemovesClosestItemAndSupportsUndoRedo() {
        val stroke1 = PdfPageAnnotation.Stroke(
            pageIndex = 0,
            colorArgb = 0xFFDC2626.toInt(),
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.3f, 0.2f))
        )
        val stroke2 = PdfPageAnnotation.Stroke(
            pageIndex = 0,
            colorArgb = 0xFF2563EB.toInt(),
            points = listOf(NormalizedPoint(0.7f, 0.7f), NormalizedPoint(0.8f, 0.7f))
        )
        var doc = PdfAnnotationDocument()
            .addAnnotation(stroke1)
            .addAnnotation(stroke2)
        assertEquals(2, doc.annotationsForPage(0).size)

        doc = doc.eraseNear(pageIndex = 0, xRatio = 0.71f, yRatio = 0.71f)
        assertEquals(1, doc.annotationsForPage(0).size)
        assertEquals(stroke1.id, doc.annotationsForPage(0).first().id)
        assertTrue(doc.canRedo(0))

        doc = doc.redo(0)
        assertEquals(2, doc.annotationsForPage(0).size)
    }

    @Test
    fun pdfCoordinateMapping_flipsTopDownYForDefaultAndRotatedPages() {
        val (x0, y0) = PdfAnnotationEngine.normalizedToPdfPoint(
            nx = 0.25f, ny = 0.25f,
            boxX = 0f, boxY = 0f, boxW = 600f, boxH = 800f,
            rotationDeg = 0
        )
        assertEquals(150f, x0, 0.1f)
        assertEquals(600f, y0, 0.1f)

        val (x90, y90) = PdfAnnotationEngine.normalizedToPdfPoint(
            nx = 0f, ny = 0f,
            boxX = 0f, boxY = 0f, boxW = 600f, boxH = 800f,
            rotationDeg = 90
        )
        assertEquals(600f, x90, 0.1f)
        assertEquals(800f, y90, 0.1f)
    }

    @Test
    fun docxDocument_paginateRespectsExplicitPageBreaksAndPaperSize() {
        val doc = DocxEditableDocument(
            blocks = listOf(
                DocxEditableBlock.Paragraph(text = "Halaman 1", isHeading = true),
                DocxEditableBlock.PageBreak(),
                DocxEditableBlock.Paragraph(text = "Halaman 2")
            )
        )
        val pages = doc.paginateIntoPages()
        assertEquals(2, pages.size)
        assertEquals("Halaman 1", (pages[0].first() as DocxEditableBlock.Paragraph).text)
        assertEquals("Halaman 2", (pages[1].first() as DocxEditableBlock.Paragraph).text)

        val longBlocks = List(40) { i ->
            DocxEditableBlock.Paragraph(
                text = "Paragraf ke-$i berisi penjelasan dampak negatif dan rencana kerja laboratorium TKJ.",
                fontSizePt = 12f,
                spaceAfterPt = 6f
            )
        }
        val a5Pages = DocxEditableDocument(paperSize = DocxPaperSize.A5, blocks = longBlocks).paginateIntoPages()
        val f4Pages = DocxEditableDocument(paperSize = DocxPaperSize.F4_FOLIO, blocks = longBlocks).paginateIntoPages()
        assertTrue(a5Pages.size > f4Pages.size)
    }

    @Test
    fun docxParagraph_withUpdatedTextPreservesMixedInlineRuns() {
        val para = DocxEditableBlock.Paragraph(
            text = "JUDI ONLINE BAGI PELAJAR",
            runs = listOf(
                DocxTextRun(text = "JUDI ", bold = true),
                DocxTextRun(text = "ONLINE", bold = true, italic = true),
                DocxTextRun(text = " BAGI PELAJAR", bold = true)
            )
        )
        val updated = para.withUpdatedText("JUDI ONLINE BAGI SISWA")
        assertEquals("JUDI ONLINE BAGI SISWA", updated.text)
        assertTrue(updated.runs.any { it.text.contains("ONLINE") && it.italic && it.bold })
    }

    @Test
    fun docxPaperSize_resolvesPortraitAndLandscapeCorrectly() {
        val a4Portrait = DocxEditableDocument(paperSize = DocxPaperSize.A4, isLandscape = false).resolvedPageSizePt()
        assertEquals(595.3f, a4Portrait.first, 0.2f)
        assertEquals(841.9f, a4Portrait.second, 0.2f)

        val a4Landscape = DocxEditableDocument(paperSize = DocxPaperSize.A4, isLandscape = true).resolvedPageSizePt()
        assertEquals(841.9f, a4Landscape.first, 0.2f)
        assertEquals(595.3f, a4Landscape.second, 0.2f)
        assertEquals(DocxPaperSize.LETTER, DocxPaperSize.detectClosest(12240, 15840))
    }

    @Test
    fun spreadsheetCell_formatsCurrencyPercentAndNumber() {
        val currency = SpreadsheetCell(rawInput = "25000", numericValue = 25000.0, numberFormat = SpreadsheetNumberFormat.CURRENCY_IDR)
        assertTrue(currency.displayText.startsWith("Rp"))
        assertTrue(currency.displayText.contains("25"))

        val percent = SpreadsheetCell(rawInput = "0.425", numericValue = 0.425, numberFormat = SpreadsheetNumberFormat.PERCENT)
        assertEquals("42.5%", percent.displayText)

        val plain = SpreadsheetCell(rawInput = "ABC", numberFormat = SpreadsheetNumberFormat.CURRENCY_IDR)
        assertEquals("ABC", plain.displayText)
        assertFalse(plain.isFormula)
    }
}
