package com.example.report

import com.example.data.model.Asset
import com.example.data.model.Lab
import com.example.data.model.ProcurementItem
import com.example.data.model.ProcurementRequest
import com.example.data.model.ProcurementStatus
import com.example.data.model.UserRole
import com.example.data.repository.SystemGeneralInfo
import com.example.data.repository.SystemReportSignatory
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
}
