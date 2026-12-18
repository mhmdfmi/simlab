package com.example.domain

import com.example.data.model.shared.Lab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.example.domain.governance.BulkImportParser
import com.example.domain.governance.BulkImportType

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BulkImportParserTest {

    @Test
    fun xlsxTemplate_roundTripsCleanly() {
        val bytes = BulkImportParser.generateXlsxTemplate(BulkImportType.ASSETS, "LAB-TKJ-1")
        val matrix = BulkImportParser.parseXlsxMatrix(ByteArrayInputStream(bytes))
        val preview = BulkImportParser.validateAssetsMatrix(
            rawMatrix = matrix,
            labs = listOf(Lab(id = "LAB-TKJ-1", code = "LAB-TKJ-1", name = "Lab TKJ 1")),
            existingAssetCodes = emptySet()
        )
        assertTrue(preview.errors.isEmpty())
        assertEquals(1, preview.validRows.size)
        assertEquals("PC-TMP-01", preview.validRows.first().code)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseXlsxMatrix_rejectsXmlWithDoctype() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val evilXml = """<?xml version="1.0"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><worksheet><sheetData/></worksheet>"""
            zip.write(evilXml.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }
        BulkImportParser.parseXlsxMatrix(ByteArrayInputStream(baos.toByteArray()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseXlsxMatrix_rejectsEntryLargerThan5Mb() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val chunk = ByteArray(1024 * 1024) { 'A'.code.toByte() }
            repeat(6) { zip.write(chunk) }
            zip.closeEntry()
        }
        BulkImportParser.parseXlsxMatrix(ByteArrayInputStream(baos.toByteArray()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseXlsxMatrix_rejectsExcessiveRowCount() {
        val xml = buildString {
            append("<?xml version=\"1.0\"?><worksheet><sheetData>")
            for (r in 1..2050) {
                append("<row r=\"$r\"><c r=\"A$r\" t=\"inlineStr\"><is><t>ROW$r</t></is></c></row>")
            }
            append("</sheetData></worksheet>")
        }
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write(xml.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }
        BulkImportParser.parseXlsxMatrix(ByteArrayInputStream(baos.toByteArray()))
    }
}
