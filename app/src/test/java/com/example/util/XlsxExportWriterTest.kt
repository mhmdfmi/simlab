package com.example.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

class XlsxExportWriterTest {

    private fun readZipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                result[entry.name] = zis.readBytes()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return result
    }

    @Test
    fun columnLetter_convertsZeroBasedIndicesProperly() {
        assertEquals("A", XlsxExportWriter.columnLetter(0))
        assertEquals("Z", XlsxExportWriter.columnLetter(25))
        assertEquals("AA", XlsxExportWriter.columnLetter(26))
        assertEquals("AB", XlsxExportWriter.columnLetter(27))
    }

    @Test
    fun writeXlsx_withoutImages_createsValidStyledWorkbookWithSummaryAndEscapedXml() {
        val rows = listOf(
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("LAPORAN INVENTARIS <TKJ & TIK>")),
                style = XlsxExportWriter.RowStyle.TITLE
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Text("No"),
                    XlsxExportWriter.CellValue.Text("Nama Barang"),
                    XlsxExportWriter.CellValue.Text("Baik"),
                    XlsxExportWriter.CellValue.Text("Rusak")
                ),
                style = XlsxExportWriter.RowStyle.HEADER
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Number(1),
                    XlsxExportWriter.CellValue.Text("Router \"MikroTik\" & Switch"),
                    XlsxExportWriter.CellValue.Number(10),
                    XlsxExportWriter.CellValue.Number(2)
                ),
                style = XlsxExportWriter.RowStyle.BODY
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Text("TOTAL"),
                    XlsxExportWriter.CellValue.Text("1 Item"),
                    XlsxExportWriter.CellValue.Number(10),
                    XlsxExportWriter.CellValue.Number(2)
                ),
                style = XlsxExportWriter.RowStyle.SUMMARY
            )
        )

        val baos = ByteArrayOutputStream()
        XlsxExportWriter.writeXlsx(
            outputStream = baos,
            sheetName = "Inventaris/Lab:TKJ",
            columnWidths = listOf(8.0, 28.0, 12.0, 12.0),
            rows = rows
        )

        val entries = readZipEntries(baos.toByteArray())
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/_rels/workbook.xml.rels"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertFalse(entries.containsKey("xl/drawings/drawing1.xml"))

        val sheetXml = String(entries.getValue("xl/worksheets/sheet1.xml"), StandardCharsets.UTF_8)
        assertTrue(sheetXml.contains("LAPORAN INVENTARIS &lt;TKJ &amp; TIK&gt;"))
        assertTrue(sheetXml.contains("Router &quot;MikroTik&quot; &amp; Switch"))
        assertTrue(sheetXml.contains("""<c r="C3" s="5"><v>10</v></c>"""))
        assertTrue(sheetXml.contains("""<c r="D4" s="7"><v>2</v></c>"""))
    }

    @Test
    fun writeXlsx_withEmbeddedJpeg_writesDrawingsAndPreservesExactImageBytes() {
        val fakeJpeg1 = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x11, 0x22, 0xFF.toByte(), 0xD9.toByte())
        val fakeJpeg2 = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x33, 0x44, 0xFF.toByte(), 0xD9.toByte())

        val rows = listOf(
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("Peminjam"), XlsxExportWriter.CellValue.Text("Foto Bukti")),
                style = XlsxExportWriter.RowStyle.HEADER
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("Rizky"), XlsxExportWriter.CellValue.Text("")),
                style = XlsxExportWriter.RowStyle.BODY
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("Siti"), XlsxExportWriter.CellValue.Text("")),
                style = XlsxExportWriter.RowStyle.BODY_ALT
            )
        )

        val images = listOf(
            XlsxExportWriter.EmbeddedImage(colIndex = 1, rowIndex = 1, jpegBytes = fakeJpeg1),
            XlsxExportWriter.EmbeddedImage(colIndex = 1, rowIndex = 2, jpegBytes = fakeJpeg2)
        )

        val baos = ByteArrayOutputStream()
        XlsxExportWriter.writeXlsx(
            outputStream = baos,
            sheetName = "Peminjaman Alat",
            columnWidths = listOf(20.0, 24.0),
            rows = rows,
            images = images
        )

        val entries = readZipEntries(baos.toByteArray())
        assertTrue(entries.containsKey("xl/worksheets/_rels/sheet1.xml.rels"))
        assertTrue(entries.containsKey("xl/drawings/_rels/drawing1.xml.rels"))
        assertTrue(entries.containsKey("xl/drawings/drawing1.xml"))
        assertTrue(entries.containsKey("xl/media/image1.jpg"))
        assertTrue(entries.containsKey("xl/media/image2.jpg"))

        assertArrayEquals(fakeJpeg1, entries.getValue("xl/media/image1.jpg"))
        assertArrayEquals(fakeJpeg2, entries.getValue("xl/media/image2.jpg"))

        val contentTypes = String(entries.getValue("[Content_Types].xml"), StandardCharsets.UTF_8)
        assertTrue(contentTypes.contains("""Extension="jpg" ContentType="image/jpeg""""))
        assertTrue(contentTypes.contains("""/xl/drawings/drawing1.xml"""))

        val drawingXml = String(entries.getValue("xl/drawings/drawing1.xml"), StandardCharsets.UTF_8)
        assertTrue(drawingXml.contains("""<xdr:col>1</xdr:col>"""))
        assertTrue(drawingXml.contains("""<xdr:row>1</xdr:row>"""))
        assertTrue(drawingXml.contains("""<xdr:row>2</xdr:row>"""))
        assertTrue(drawingXml.contains("""r:embed="rId1""""))
        assertTrue(drawingXml.contains("""r:embed="rId2""""))
    }

    @Test
    fun writeXlsx_withFormulasAndCurrency_writesOoxmlFormulaElementsAndCalcPr() {
        val rows = listOf(
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Text("Qty"),
                    XlsxExportWriter.CellValue.Text("Harga"),
                    XlsxExportWriter.CellValue.Text("Subtotal")
                ),
                style = XlsxExportWriter.RowStyle.HEADER
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Number(4),
                    XlsxExportWriter.CellValue.Number(25000.0, isCurrency = true),
                    XlsxExportWriter.CellValue.Formula("=A2*B2", cachedNumericValue = 100000.0, isCurrency = true)
                ),
                style = XlsxExportWriter.RowStyle.BODY
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Formula("SUM(A2:A2)", cachedNumericValue = 4.0),
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Formula("SUM(C2:C2)", cachedNumericValue = 100000.0, isCurrency = true)
                ),
                style = XlsxExportWriter.RowStyle.SUMMARY
            )
        )

        val baos = ByteArrayOutputStream()
        XlsxExportWriter.writeXlsx(
            outputStream = baos,
            sheetName = "Pengajuan",
            columnWidths = listOf(10.0, 18.0, 18.0),
            rows = rows
        )

        val entries = readZipEntries(baos.toByteArray())
        val workbookXml = String(entries.getValue("xl/workbook.xml"), StandardCharsets.UTF_8)
        assertTrue(workbookXml.contains("""<calcPr fullCalcOnLoad="1"/>"""))

        val stylesXml = String(entries.getValue("xl/styles.xml"), StandardCharsets.UTF_8)
        assertTrue(stylesXml.contains("""numFmtId="3""""))

        val sheetXml = String(entries.getValue("xl/worksheets/sheet1.xml"), StandardCharsets.UTF_8)
        assertTrue(sheetXml.contains("""<c r="B2" s="10"><v>25000</v></c>"""))
        assertTrue(sheetXml.contains("""<c r="C2" s="10"><f>A2*B2</f><v>100000</v></c>"""))
        assertTrue(sheetXml.contains("""<c r="A3" s="7"><f>SUM(A2:A2)</f><v>4</v></c>"""))
        assertTrue(sheetXml.contains("""<c r="C3" s="12"><f>SUM(C2:C2)</f><v>100000</v></c>"""))
        assertFalse(sheetXml.contains("<f>=A2*B2</f>"))
    }
}
