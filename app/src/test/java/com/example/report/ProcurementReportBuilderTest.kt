package com.example.report

import com.example.data.model.ProcurementDecision
import com.example.data.model.ProcurementItem
import com.example.data.model.ProcurementItemDecision
import com.example.data.model.ProcurementItemType
import com.example.data.model.ProcurementRequest
import com.example.data.model.ProcurementStage
import com.example.data.model.ProcurementStageState
import com.example.data.model.ProcurementStatus
import com.example.data.model.UserRole
import com.example.data.repository.SystemGeneralInfo
import com.example.data.repository.SystemReportSignatory
import com.example.domain.ProcurementWorkflow
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ProcurementReportBuilderTest {

    private val generalInfo = SystemGeneralInfo(
        schoolName = "SMK Muhammadiyah 2 Cileungsi",
        city = "Cileungsi, Kab. Bogor"
    )

    private fun sampleItems(): List<ProcurementItem> = listOf(
        ProcurementItem("RAM", ProcurementItemType.EQUIPMENT.code, "Komponen PC", 8, "set", 280_000L, "DDR3 8GB"), // 2.240.000
        ProcurementItem("Thermal paste", ProcurementItemType.SUPPLY.code, "Perawatan PC", 3, "unit", 35_000L, "8.5W/mK"), // 105.000
        ProcurementItem("Kabel UTP", ProcurementItemType.SUPPLY.code, "Jaringan", 2, "unit", 1_350_000L, "UTP CAT 6"), // 2.700.000
        ProcurementItem("RJ45", ProcurementItemType.SUPPLY.code, "Jaringan", 5, "pack", 85_000L, "RJ45 CAT 6"), // 425.000
        ProcurementItem("Kabel fiber optic", ProcurementItemType.SUPPLY.code, "Jaringan", 2, "roll", 650_000L, "1 core"), // 1.300.000
        ProcurementItem("SSD Sata", ProcurementItemType.EQUIPMENT.code, "Penyimpanan", 4, "unit", 320_000L, "256GB"), // 1.280.000
        ProcurementItem("UPS", ProcurementItemType.EQUIPMENT.code, "Daya", 1, "unit", 1_650_000L, "1200VA"), // 1.650.000 (rejected)
        ProcurementItem("Air duster", ProcurementItemType.SUPPLY.code, "Perawatan PC", 1, "unit", 95_000L, ">>>80.000rpm") // 95.000
    )

    private fun cellText(cell: ReportCell): String =
        cell.paragraphs.joinToString("\n") { p -> p.spans.joinToString("") { it.text } }

    @Test
    fun `screened request shows 7 columns, approved totals, creator review row, and terbilang disetujui`() {
        val req = ProcurementRequest(
            id = "r1",
            requestNo = "PGJ-20261208-K7QM",
            labId = "TKJ2",
            labName = "Lab TKJ 2",
            majorId = "tkj",
            majorCode = "TKJ",
            title = "Pengadaan alat jaringan",
            reason = "Untuk praktik siswa",
            status = ProcurementStatus.SCREENED.code,
            items = sampleItems(),
            itemDecisions = mapOf(
                "6" to ProcurementItemDecision(ProcurementDecision.REJECTED.code, "Ditunda ke anggaran berikutnya")
            ),
            approvals = mapOf(
                ProcurementWorkflow.STAGE_KEPALA_LAB to ProcurementStage(
                    state = ProcurementStageState.APPROVED.code,
                    byUid = "u-kepala",
                    byName = "Kepala Lab",
                    byRole = UserRole.KEPALA_LAB_TIK.code,
                    at = Timestamp(Date(1797044700000L))
                ),
                ProcurementWorkflow.STAGE_KAPROG to ProcurementStage(
                    state = ProcurementStageState.APPROVED.code,
                    byUid = "u-kaprog",
                    byName = "Kaprog TKJ",
                    byRole = UserRole.KAPROG.code,
                    at = Timestamp(Date(1797048000000L))
                )
            ),
            creatorReview = ProcurementStage(
                state = ProcurementStageState.APPROVED.code,
                byUid = "u-creator",
                byName = "Creator",
                byRole = UserRole.CREATOR_WEB.code,
                at = Timestamp(Date(1797051600000L))
            ),
            createdBy = "u-staf",
            createdByName = "Staf Lab",
            createdByRole = UserRole.STAF_LAB.code,
            submittedAt = Timestamp(Date(1796950000000L))
        )

        val resolved = SignerResolver.resolveForProcurement(req, SystemReportSignatory(), defaultSignerOptions(), emptyMap())
        val doc = ProcurementReportBuilder.build(
            ProcurementReportInput(
                generalInfo = generalInfo,
                request = req,
                majorName = "Teknik Komputer dan Jaringan",
                resolvedSigners = resolved,
                printedAtMs = 1797055200000L,
                printedByName = "Admin"
            )
        )

        assertEquals(Orientation.PORTRAIT, doc.orientation)
        // SCREENED is final -> no "belum final" NoticeBlock
        assertTrue(doc.blocks.filterIsInstance<ReportBlock.NoticeBlock>().isEmpty())

        val tables = doc.blocks.filterIsInstance<ReportBlock.TableBlock>()
        val itemsTable = tables[0]
        val historyTable = tables[1]

        assertEquals(7, itemsTable.colWidthsCm.size)
        val totalSubmittedRow = itemsTable.dataRows[itemsTable.dataRows.size - 2]
        val totalApprovedRow = itemsTable.dataRows.last()
        assertEquals("9.795.000", cellText(totalSubmittedRow.cells[1]))
        assertEquals("Total estimasi disetujui (7 dari 8 item diterima)", cellText(totalApprovedRow.cells[0]))
        assertEquals("8.145.000", cellText(totalApprovedRow.cells[1]))

        val terbilangNote = doc.blocks.filterIsInstance<ReportBlock.NoteBlock>().first()
        assertEquals("Terbilang (disetujui): ", terbilangNote.boldPrefix)
        assertEquals("Delapan juta seratus empat puluh lima ribu rupiah", terbilangNote.text)

        // History has 3 rows including Penyaringan Creator and keeps with signature block
        assertEquals(3, historyTable.dataRows.size)
        assertEquals("Penyaringan Creator", cellText(historyTable.dataRows[2].cells[0]))
        assertTrue(historyTable.keepWithNext)
    }

    @Test
    fun `submitted request has 6 columns, belum final notice, no creator screening row, and pending stages show Menunggu`() {
        val req = ProcurementRequest(
            id = "r2",
            requestNo = "PGJ-20261209-AAAA",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            majorId = "tkj",
            majorCode = "TKJ",
            title = "Pengadaan rutin",
            status = ProcurementStatus.SUBMITTED.code,
            items = listOf(ProcurementItem("Kabel LAN", ProcurementItemType.SUPPLY.code, "Jaringan", 2, "box", 500_000L, "Cat6")),
            approvals = mapOf(
                ProcurementWorkflow.STAGE_KEPALA_LAB to ProcurementStage(state = ProcurementStageState.PENDING.code),
                ProcurementWorkflow.STAGE_KAPROG to ProcurementStage(state = ProcurementStageState.PENDING.code)
            ),
            createdBy = "u-staf",
            createdByName = "Staf Lab",
            createdByRole = UserRole.STAF_LAB.code
        )

        val resolved = SignerResolver.resolveForProcurement(req, SystemReportSignatory(), defaultSignerOptions(), emptyMap())
        val doc = ProcurementReportBuilder.build(
            ProcurementReportInput(
                generalInfo = generalInfo,
                request = req,
                majorName = "TKJ",
                resolvedSigners = resolved,
                printedAtMs = 1797055200000L,
                printedByName = "Admin"
            )
        )

        val notices = doc.blocks.filterIsInstance<ReportBlock.NoticeBlock>()
        assertEquals(1, notices.size)
        assertTrue(notices[0].text.contains("Dokumen ini belum final"))

        val tables = doc.blocks.filterIsInstance<ReportBlock.TableBlock>()
        val itemsTable = tables[0]
        val historyTable = tables[1]

        assertEquals(6, itemsTable.colWidthsCm.size)
        assertEquals(2, historyTable.dataRows.size)
        assertFalse(historyTable.dataRows.any { cellText(it.cells[0]).contains("Penyaringan Creator") })
        assertEquals("-", cellText(historyTable.dataRows[0].cells[1]))
        assertEquals("Menunggu", cellText(historyTable.dataRows[0].cells[2]))
        assertEquals("-", cellText(historyTable.dataRows[0].cells[3]))
    }
}
