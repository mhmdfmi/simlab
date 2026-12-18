package com.example.report

import com.example.data.model.inventory.Asset
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemReportSignatory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileOutputStream
import com.example.report.builders.InventoryReportBuilder
import com.example.report.builders.InventoryReportInput
import com.example.report.builders.ProcurementReportBuilder
import com.example.report.builders.ProcurementReportInput
import com.example.report.renderers.DocxFallbackNode
import com.example.report.renderers.DocxReportWriter
import com.example.report.renderers.DocxXmlExtractor
import com.example.report.shared.SignerResolver
import com.example.report.shared.defaultSignerOptions

class DocxXmlExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `extractPreview reads landscape inventory docx title and asset rows`() {
        val lab = Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "tkj", majorCode = "TKJ", picName = "Adi Staf")
        val doc = InventoryReportBuilder.build(
            InventoryReportInput(
                generalInfo = SystemGeneralInfo(schoolName = "SMK Uji Simlab"),
                lab = lab,
                majorName = "Teknik Komputer dan Jaringan",
                assets = listOf(
                    Asset(id = "a1", labId = "TKJ1", categoryName = "Jaringan", code = "AST-001", name = "MikroTik RB750", brand = "MikroTik", totalStock = 10, goodCount = 10)
                ),
                resolvedSigners = SignerResolver.resolveForInventory(lab, SystemReportSignatory(), defaultSignerOptions(), emptyMap()),
                printedByName = "Adi Staf"
            )
        )

        val outFile = tempFolder.newFile("inventory_preview.docx")
        FileOutputStream(outFile).use { DocxReportWriter.write(doc, it) }

        val preview = DocxXmlExtractor.extractPreview(outFile)
        assertTrue(preview.isLandscape)
        val allText = preview.nodes.joinToString("\n") { node ->
            when (node) {
                is DocxFallbackNode.Paragraph -> node.text
                is DocxFallbackNode.Table -> node.rows.flatten().joinToString(" | ")
            }
        }

        assertTrue(allText.contains("SMK UJI SIMLAB"))
        assertTrue(allText.contains("MikroTik RB750"))
    }

    @Test
    fun `extractPreview reads portrait procurement docx request number and items`() {
        val req = ProcurementRequest(
            id = "req-1",
            requestNo = "PGJ-TKJ1-2026-001",
            title = "Pengadaan Kabel LAN",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            majorId = "tkj",
            majorCode = "TKJ",
            status = ProcurementStatus.SUBMITTED.code,
            createdBy = "u1",
            createdByName = "Adi Staf",
            items = listOf(
                ProcurementItem(
                    name = "Kabel UTP Cat6",
                    itemType = ProcurementItemType.SUPPLY.code,
                    category = "Jaringan",
                    quantity = 2,
                    unit = "Roll",
                    estUnitPrice = 1_200_000L
                )
            )
        )
        val doc = ProcurementReportBuilder.build(
            ProcurementReportInput(
                generalInfo = SystemGeneralInfo(schoolName = "SMK Uji Simlab"),
                request = req,
                majorName = "TKJ",
                resolvedSigners = SignerResolver.resolveForProcurement(req, SystemReportSignatory(), defaultSignerOptions(), emptyMap()),
                printedByName = "Adi Staf"
            )
        )

        val outFile = tempFolder.newFile("procurement_preview.docx")
        FileOutputStream(outFile).use { DocxReportWriter.write(doc, it) }

        val preview = DocxXmlExtractor.extractPreview(outFile)
        assertFalse(preview.isLandscape)
        val allText = preview.nodes.joinToString("\n") { node ->
            when (node) {
                is DocxFallbackNode.Paragraph -> node.text
                is DocxFallbackNode.Table -> node.rows.flatten().joinToString(" | ")
            }
        }
        assertTrue(allText.contains("PGJ-TKJ1-2026-001"))
        assertTrue(allText.contains("Kabel UTP Cat6"))
    }
}
