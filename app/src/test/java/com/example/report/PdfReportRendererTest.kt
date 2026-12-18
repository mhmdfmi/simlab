package com.example.report

import com.example.data.model.inventory.Asset
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemReportSignatory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import com.example.report.builders.InventoryReportBuilder
import com.example.report.builders.InventoryReportInput
import com.example.report.builders.ProcurementReportBuilder
import com.example.report.builders.ProcurementReportInput
import com.example.report.renderers.PdfReportRenderer
import com.example.report.shared.ReportBlock
import com.example.report.shared.SignatureColumn
import com.example.report.shared.SignerKey
import com.example.report.shared.SignerMode
import com.example.report.shared.SignerResolver
import com.example.report.shared.defaultSignerOptions

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfReportRendererTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `render produces non-empty PDF for both portrait procurement and landscape inventory when supported`() = runBlocking {
        val invDoc = InventoryReportBuilder.build(
            InventoryReportInput(
                generalInfo = SystemGeneralInfo(),
                lab = Lab(id = "TKJ2", code = "TKJ2", name = "Lab TKJ 2", majorId = "tkj", majorCode = "TKJ"),
                majorName = "TKJ",
                assets = listOf(Asset(id = "a1", labId = "TKJ2", categoryName = "Hardware", code = "AST-1", name = "PC", totalStock = 3, goodCount = 3)),
                resolvedSigners = SignerResolver.resolveForInventory(
                    Lab(id = "TKJ2", code = "TKJ2", majorId = "tkj", majorCode = "TKJ"),
                    SystemReportSignatory(),
                    defaultSignerOptions(),
                    emptyMap()
                )
            )
        )
        val procDoc = ProcurementReportBuilder.build(
            ProcurementReportInput(
                generalInfo = SystemGeneralInfo(),
                request = ProcurementRequest(
                    id = "p1",
                    requestNo = "PGJ-1",
                    labId = "TKJ2",
                    labName = "Lab TKJ 2",
                    majorId = "tkj",
                    majorCode = "TKJ",
                    title = "Pengadaan",
                    status = ProcurementStatus.APPROVED.code,
                    items = listOf(ProcurementItem(name = "Switch", quantity = 1, estUnitPrice = 500_000L)),
                    createdBy = "u1",
                    createdByName = "Staf",
                    createdByRole = UserRole.STAF_LAB.code
                ),
                majorName = "TKJ",
                resolvedSigners = SignerResolver.resolveForProcurement(
                    ProcurementRequest(id = "p1"),
                    SystemReportSignatory(),
                    defaultSignerOptions(),
                    emptyMap()
                )
            )
        )

        val invFile = File(tempFolder.root, "inv.pdf")
        val procFile = File(tempFolder.root, "proc.pdf")

        val invPages = try {
            PdfReportRenderer.render(invDoc, invFile)
        } catch (t: Throwable) {
            Assume.assumeNoException("PdfDocument unsupported in current Robolectric runner", t)
            return@runBlocking
        }
        val procPages = PdfReportRenderer.render(procDoc, procFile)

        assertTrue(invPages >= 1)
        assertTrue(procPages >= 1)
        assertTrue(invFile.exists() && invFile.length() > 500L)
        assertTrue(procFile.exists() && procFile.length() > 500L)
    }

    @Test
    fun `measureSignatureBlockHeight grows for multi-line signer names so NIP and NBM never overlap`() = runBlocking {
        val shortBlock = ReportBlock.SignatureBlock(
            columns = listOf(
                SignatureColumn(
                    key = SignerKey.PENGELOLA,
                    dateLine = "",
                    preText = "Pemohon,",
                    roleTitle = "Pengelola Laboratorium",
                    mode = SignerMode.MANUAL,
                    signatureImageKey = null,
                    captionText = "",
                    nameText = "Budi Santoso",
                    nipText = "NIP/NBM. 123456"
                ),
                SignatureColumn(
                    key = SignerKey.KEPALA_LAB,
                    dateLine = "",
                    preText = "Menyetujui,",
                    roleTitle = "Kepala Laboratorium",
                    mode = SignerMode.MANUAL,
                    signatureImageKey = null,
                    captionText = "",
                    nameText = "Siti Aminah",
                    nipText = "NIP/NBM. 654321"
                ),
                SignatureColumn(
                    key = SignerKey.KAPROG,
                    dateLine = "Cileungsi, 18 Desember 2026",
                    preText = "Mengetahui,",
                    roleTitle = "Kaprog TKJ",
                    mode = SignerMode.MANUAL,
                    signatureImageKey = null,
                    captionText = "",
                    nameText = "Ahmad",
                    nipText = "NIP/NBM. 111222"
                )
            )
        )
        val longNameBlock = shortBlock.copy(
            columns = listOf(
                shortBlock.columns[0].copy(nameText = "Muhammad Assad Al Ghanie\nTaqiyudin"),
                shortBlock.columns[1],
                shortBlock.columns[2]
            )
        )

        val contentWidth = 481.89f // A4 portrait minus 2cm left/right margins
        val shortH = PdfReportRenderer.measureSignatureBlockHeight(shortBlock, contentWidth)
        val longH = PdfReportRenderer.measureSignatureBlockHeight(longNameBlock, contentWidth)
        assertTrue("Expected long wrapped signer name height ($longH) > short name height ($shortH)", longH > shortH + 6f)
    }
}
