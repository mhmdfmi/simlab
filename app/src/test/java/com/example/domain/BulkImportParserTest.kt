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
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.CategoryScope
import com.example.domain.governance.BulkImportParser
import com.example.domain.governance.BulkImportType
import com.example.domain.inventory.AssetStockPolicy
import java.io.File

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

    @Test
    fun validateAssetsMatrix_resolvesCategoryIdAndSkipsDuplicates() {
        val categories = listOf(
            AssetCategory(id = "cat_komputer", name = "KOMPUTER", scope = CategoryScope.INVENTORY.code),
            AssetCategory(id = "cat_jaringan", name = "JARINGAN", scope = CategoryScope.INVENTORY.code),
            AssetCategory(id = "cat_lainnya", name = "LAINNYA", scope = CategoryScope.INVENTORY.code)
        )
        val labs = listOf(Lab(id = "LAB-TIK", code = "LAB-TIK", name = "Lab TIK", majorId = "m_tik", majorCode = "TIK"))
        val existingCodes = setOf("AST-LAB-TIK-016")
        val existingIdentities = setOf(
            "lab-tik|${AssetStockPolicy.assetIdentityKey("MONITOR", "", "")}"
        )
        val csv = """
            code,name,labId,categoryName,brand,model,goodCount,minorDamageCount,heavyDamageCount,lostCount,notes
            AST-LAB-TIK-016,PC,LAB-TIK,komputer,,,30,0,1,0,Duplikat kode
            AST-LAB-TIK-018,MONITOR,LAB-TIK,KOMPUTER,,,31,0,0,0,Duplikat identitas
            AST-LAB-TIK-030,KABEL VGA,LAB-TIK,komputer,,,0,12,0,0,"RUSAK (TERKADANG BISA)"
            AST-LAB-TIK-021,SWITCH,LAB-TIK,jaringan,,,4,0,0,0,
            AST-LAB-TIK-032,"KABEL USB A ( MALE & FEMALE )",LAB-TIK,KOMPUTER,,,0,0,1,0,RUSAK
        """.trimIndent()
        val matrix = BulkImportParser.parseCsvMatrix(csv)
        val preview = BulkImportParser.validateAssetsMatrix(
            rawMatrix = matrix,
            labs = labs,
            existingAssetCodes = existingCodes,
            existingAssetIdentitiesByLab = existingIdentities,
            categories = categories
        )
        assertEquals(2, preview.errors.size)
        assertEquals(3, preview.validRows.size)

        val vga = preview.validRows.first { it.code == "AST-LAB-TIK-030" }
        assertEquals("cat_komputer", vga.categoryId)
        assertEquals("KOMPUTER", vga.categoryName)
        assertEquals(12, vga.totalStock)
        assertEquals(12, vga.availableStock)
        assertEquals(AssetCondition.MINOR_DAMAGE.code, vga.condition)
        assertEquals(AssetStatus.AVAILABLE.code, vga.status)

        val sw = preview.validRows.first { it.code == "AST-LAB-TIK-021" }
        assertEquals("cat_jaringan", sw.categoryId)
        assertEquals("JARINGAN", sw.categoryName)

        val usb = preview.validRows.first { it.code == "AST-LAB-TIK-032" }
        assertEquals("KABEL USB A ( MALE & FEMALE )", usb.name)
        assertEquals(0, usb.availableStock)
        assertEquals(AssetCondition.HEAVY_DAMAGE.code, usb.condition)
        assertEquals(AssetStatus.DISPOSED.code, usb.status)
    }

    @Test
    fun labTikBulkImportCsv_parsesAll26RowsStartingAt016() {
        val candidates = listOf(
            File("../docs/inventaris_lab_tik_bulk_import.csv"),
            File("docs/inventaris_lab_tik_bulk_import.csv")
        )
        val csvFile = candidates.firstOrNull { it.exists() } ?: return
        val matrix = BulkImportParser.parseCsvMatrix(csvFile.readText(Charsets.UTF_8))
        val categories = listOf(
            AssetCategory(id = "cat_komputer", name = "KOMPUTER", scope = CategoryScope.INVENTORY.code),
            AssetCategory(id = "cat_jaringan", name = "JARINGAN", scope = CategoryScope.INVENTORY.code),
            AssetCategory(id = "cat_lainnya", name = "LAINNYA", scope = CategoryScope.INVENTORY.code)
        )
        val labs = listOf(Lab(id = "TIK", code = "TIK", name = "Lab TIK Bersama", majorId = Lab.SHARED_MAJOR_ID, majorCode = Lab.SHARED_MAJOR_CODE, isSharedRoom = true))
        val preview = BulkImportParser.validateAssetsMatrix(
            rawMatrix = matrix,
            labs = labs,
            existingAssetCodes = emptySet(),
            existingAssetIdentitiesByLab = emptySet(),
            categories = categories
        )
        assertTrue("Errors: ${preview.errors}", preview.errors.isEmpty())
        assertEquals(26, preview.validRows.size)
        assertEquals("AST-TIK-016", preview.validRows.first().code)
        assertEquals("AST-TIK-041", preview.validRows.last().code)
        assertEquals(367, preview.validRows.sumOf { it.totalStock })
        assertEquals(323, preview.validRows.sumOf { it.goodCount })
        assertEquals(12, preview.validRows.sumOf { it.minorDamageCount })
        assertEquals(32, preview.validRows.sumOf { it.heavyDamageCount })
        assertEquals(0, preview.validRows.sumOf { it.lostCount })
        assertTrue(preview.validRows.all { it.categoryId.isNotBlank() && it.labId == "TIK" })
    }
}
