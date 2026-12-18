package com.example.report

import com.example.data.model.inventory.Asset
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.reporting.ReportSignature
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemReportSignatory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import com.example.report.builders.InventoryReportBuilder
import com.example.report.builders.InventoryReportInput
import com.example.report.builders.ProcurementReportBuilder
import com.example.report.builders.ProcurementReportInput
import com.example.report.renderers.DocxReportWriter
import com.example.report.shared.LoadedSignatureAsset
import com.example.report.shared.SignerKey
import com.example.report.shared.SignerMode
import com.example.report.shared.SignerOption
import com.example.report.shared.SignerResolver
import com.example.report.shared.defaultSignerOptions

class DocxReportWriterTest {

    // Minimal valid 1x1 PNG bytes with IHDR (width=200, height=100)
    private val samplePng = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x00, 0x00, 0x00, 0xC8.toByte(), // 200 px
        0x00, 0x00, 0x00, 0x64,          // 100 px
        0x08, 0x06, 0x00, 0x00, 0x00,
        0x00, 0x00, 0x00, 0x00
    )

    private fun readZip(bytes: ByteArray): Map<String, ByteArray> {
        val map = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                map[e.name] = zis.readBytes()
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        return map
    }

    private fun parseXml(bytes: ByteArray): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private fun assertAllTablesGridSumMatches(doc: org.w3c.dom.Document, expectedContentTwips: Int) {
        val grids = doc.getElementsByTagNameNS("*", "tblGrid")
        assertTrue("Expected at least one w:tblGrid", grids.length > 0)
        for (i in 0 until grids.length) {
            val grid = grids.item(i) as Element
            val cols = grid.getElementsByTagNameNS("*", "gridCol")
            var sum = 0
            for (c in 0 until cols.length) {
                val colEl = cols.item(c) as Element
                val wAttr = colEl.getAttributeNS("http://schemas.openxmlformats.org/wordprocessingml/2006/main", "w")
                    .ifBlank { colEl.getAttribute("w:w") }
                sum += wAttr.toInt()
            }
            assertEquals("Grid #$i width sum must equal $expectedContentTwips", expectedContentTwips, sum)
        }
    }

    @Test
    fun `inventory docx is valid zip, well-formed XML, landscape, exact grid sums, and embeds digital signature`() {
        val lab = Lab(
            id = "TKJ2",
            code = "TKJ2",
            name = "Lab TKJ <2 & Utama>",
            majorId = "tkj",
            majorCode = "TKJ",
            picUserId = "u1",
            picName = "Pengelola"
        )
        val assets = listOf(
            Asset(id = "a1", labId = "TKJ2", categoryName = "Hardware", code = "AST-1", name = "PC", brand = "DELL", totalStock = 5, goodCount = 5),
            Asset(id = "a2", labId = "TKJ2", categoryName = "Hardware", code = "AST-2", name = "PC", brand = "HP", totalStock = 2, heavyDamageCount = 2)
        )
        val options = mapOf(
            SignerKey.PENGELOLA to SignerOption(enabled = true, mode = SignerMode.DIGITAL),
            SignerKey.KEPALA_LAB to SignerOption(enabled = false),
            SignerKey.KAPROG to SignerOption(enabled = false)
        )
        val resolved = SignerResolver.resolveForInventory(
            lab = lab,
            signatory = SystemReportSignatory(),
            options = options,
            signaturesByUid = mapOf("u1" to LoadedSignatureAsset(ReportSignature(uid = "u1", allowReportUse = true), samplePng))
        )
        val reportDoc = InventoryReportBuilder.build(
            InventoryReportInput(
                generalInfo = SystemGeneralInfo(schoolName = "SMK & Lab <Uji>"),
                schoolLogoBytes = samplePng,
                majorLogoBytes = samplePng,
                lab = lab,
                majorName = "TKJ",
                assets = assets,
                options = options,
                resolvedSigners = resolved,
                printedByName = "Tester",
                verificationCode = "SLV-AB12CD34",
                verificationQrBytes = samplePng
            )
        )

        val bytes = DocxReportWriter.writeToBytes(reportDoc)
        val entries = readZip(bytes)

        val requiredParts = listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "word/document.xml",
            "word/styles.xml",
            "word/_rels/document.xml.rels",
            "word/footer1.xml"
        )
        for (part in requiredParts) {
            assertTrue("Missing required part $part", entries.containsKey(part))
        }
        assertTrue(entries.keys.any { it.startsWith("word/media/") })

        // Parse every XML/.rels part with JVM DOM parser
        for ((name, raw) in entries) {
            if (name.endsWith(".xml") || name.endsWith(".rels")) {
                parseXml(raw)
            }
        }

        val docXmlBytes = entries.getValue("word/document.xml")
        val docXml = String(docXmlBytes, StandardCharsets.UTF_8)
        val footerXml = String(entries.getValue("word/footer1.xml"), StandardCharsets.UTF_8)
        assertTrue(docXml.contains("""w:orient="landscape""""))
        assertTrue(docXml.contains("SMK &amp; LAB &lt;UJI&gt;"))
        assertTrue(docXml.contains("Times New Roman"))
        assertTrue(docXml.contains("SLV-AB12CD34"))
        assertTrue(footerXml.contains("Verifikasi: SLV-AB12CD34"))

        val parsedDoc = parseXml(docXmlBytes)
        // Landscape content width = 16838 - 1134*2 = 14570 twips
        assertAllTablesGridSumMatches(parsedDoc, 14570)
    }

    @Test
    fun `procurement docx is portrait, well-formed XML, escapes angle brackets, and exact grid sums`() {
        val req = ProcurementRequest(
            id = "p1",
            requestNo = "PGJ-1",
            labId = "TKJ2",
            labName = "Lab TKJ 2",
            majorId = "tkj",
            majorCode = "TKJ",
            title = "Pengadaan & Pembaruan <Alat>\u0007",
            status = ProcurementStatus.SCREENED.code,
            items = listOf(
                ProcurementItem("Air duster", ProcurementItemType.SUPPLY.code, "Perawatan", 1, "unit", 95_000L, ">>>80.000rpm & <clean>")
            ),
            createdBy = "u1",
            createdByName = "Staf",
            createdByRole = UserRole.STAF_LAB.code
        )
        val resolved = SignerResolver.resolveForProcurement(req, SystemReportSignatory(), defaultSignerOptions(), emptyMap())
        val reportDoc = ProcurementReportBuilder.build(
            ProcurementReportInput(
                generalInfo = SystemGeneralInfo(),
                schoolLogoBytes = samplePng,
                majorLogoBytes = samplePng,
                request = req,
                majorName = "TKJ",
                resolvedSigners = resolved,
                printedByName = "Admin",
                verificationCode = "SLV-XY98ZW76",
                verificationQrBytes = samplePng
            )
        )

        val bytes = DocxReportWriter.writeToBytes(reportDoc)
        val entries = readZip(bytes)
        for ((name, raw) in entries) {
            if (name.endsWith(".xml") || name.endsWith(".rels")) {
                parseXml(raw)
            }
        }

        val docXmlBytes = entries.getValue("word/document.xml")
        val docXml = String(docXmlBytes, StandardCharsets.UTF_8)
        assertFalse(docXml.contains("""w:orient="landscape""""))
        assertTrue(docXml.contains("&gt;&gt;&gt;80.000rpm &amp; &lt;clean&gt;"))
        assertTrue(docXml.contains("Pengadaan &amp; Pembaruan &lt;Alat&gt;"))
        assertTrue(docXml.contains("SLV-XY98ZW76"))

        val parsedDoc = parseXml(docXmlBytes)
        // Portrait content width = 11906 - 1134*2 = 9638 twips
        assertAllTablesGridSumMatches(parsedDoc, 9638)
    }
}
