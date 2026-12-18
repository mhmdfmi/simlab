package com.example.report

import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.ConsumableTxType
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.DamageSeverity
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.OpnameItemCheckStatus
import com.example.data.model.inventory.OpnameSessionStatus
import com.example.data.model.inventory.ShiftPeriod
import com.example.data.model.inventory.StockOpnameItem
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.repository.governance.ReportSignatoryPerson
import com.example.data.repository.governance.ReportTypeSignatoryConfig
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemReportSignatory
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import com.example.report.builders.CombinedReportBuilder
import com.example.report.builders.CombinedReportInput
import com.example.report.builders.CombinedReportSection
import com.example.report.builders.ConsumableReportBuilder
import com.example.report.builders.ConsumableReportInput
import com.example.report.builders.DamageReportOfficialBuilder
import com.example.report.builders.DamageReportOfficialInput
import com.example.report.builders.EquipmentLoanReportBuilder
import com.example.report.builders.EquipmentLoanReportInput
import com.example.report.builders.MaintenanceMonthlyReportBuilder
import com.example.report.builders.MaintenanceMonthlyReportInput
import com.example.report.builders.ShiftLogbookReportBuilder
import com.example.report.builders.ShiftLogbookReportInput
import com.example.report.builders.StockOpnameReportBuilder
import com.example.report.builders.StockOpnameReportInput
import com.example.report.shared.ReportBlock
import com.example.report.shared.ReportType
import com.example.report.shared.SignerKey
import com.example.report.shared.SignerResolver
import com.example.report.shared.defaultSignerOptions

class OperationalReportBuildersTest {

    private fun tz() = TimeZone.getTimeZone("Asia/Jakarta")

    private fun epochMs(year: Int, month1To12: Int, day: Int, hour: Int = 9): Long {
        val cal = Calendar.getInstance(tz()).apply {
            clear()
            set(year, month1To12 - 1, day, hour, 0, 0)
        }
        return cal.timeInMillis
    }

    private fun sampleLab() = Lab(
        id = "TKJ1",
        code = "TKJ1",
        name = "Lab TKJ 1",
        majorId = "tkj",
        majorCode = "TKJ",
        picUserId = "uid-staf",
        picName = "Ahmad Staf",
        picNip = "19850101",
        picPosition = "Pengelola Lab TKJ"
    )

    private fun sampleGeneralInfo() = SystemGeneralInfo(
        schoolName = "SMK Muhammadiyah 2 Cileungsi",
        city = "Cileungsi, Kab. Bogor",
        academicYear = "2026/2027",
        semester = "Ganjil",
        timeZoneId = "Asia/Jakarta"
    )

    private fun sampleSignatory() = SystemReportSignatory(
        headOfLabUid = "uid-head",
        headOfLabName = "Budi Kepala",
        headOfLabNip = "19770202",
        headOfLabTitle = "Kepala Laboratorium",
        kaprogSignatories = mapOf(
            "tkj" to ReportSignatoryPerson(
                uid = "uid-kaprog",
                name = "Citra Kaprog",
                nip = "19800303",
                position = "Kepala Program TKJ"
            )
        ),
        perReportSignatories = mapOf(
            ReportType.MAINTENANCE.code to ReportTypeSignatoryConfig(
                useDefault = false,
                enablePengelola = true,
                enableKepalaLab = true,
                enableKaprog = false,
                headOfLabUid = "uid-custom-head",
                headOfLabName = "Dedi Koordinator Servis",
                headOfLabNip = "19820404",
                headOfLabTitle = "Koordinator Maintenance"
            )
        )
    )

    private fun collectAllText(blocks: List<ReportBlock>): String {
        val sb = StringBuilder()
        blocks.forEach { block ->
            when (block) {
                is ReportBlock.TitleBlock -> sb.appendLine("${block.title} ${block.subtitle}")
                is ReportBlock.SectionTitleBlock -> sb.appendLine(block.text)
                is ReportBlock.NoteBlock -> sb.appendLine(block.text)
                is ReportBlock.InfoGridBlock -> block.rows.forEach { row ->
                    row.items.forEach { c -> sb.appendLine("${c.label}: ${c.value}") }
                }
                is ReportBlock.TableBlock -> (block.headerRows + block.dataRows).forEach { row ->
                    row.cells.forEach { cell ->
                        cell.paragraphs.forEach { p ->
                            p.spans.forEach { sb.append(it.text).append(' ') }
                        }
                    }
                    sb.appendLine()
                }
                is ReportBlock.SignatureBlock -> block.columns.forEach { col ->
                    sb.appendLine("${col.roleTitle} ${col.nameText}")
                }
                is ReportBlock.VerificationBlock -> sb.appendLine("${block.verificationCode} ${block.docNo}")
                else -> Unit
            }
        }
        return sb.toString()
    }

    @Test
    fun `maintenance monthly builder filters month and carries prior open tasks`() {
        val novTaskDone = MaintenanceTask(
            id = "m-nov-done",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            assetName = "PC Lab Nov",
            title = "Ganti Pasta Termal",
            scheduledAtMs = epochMs(2026, 11, 10),
            completedAtMs = epochMs(2026, 11, 11),
            status = MaintenanceStatus.COMPLETED.code
        )
        val novTaskOpenCarryOver = MaintenanceTask(
            id = "m-nov-open",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            assetName = "Switch Core",
            title = "Cek Port SFP",
            scheduledAtMs = epochMs(2026, 11, 25),
            status = MaintenanceStatus.SCHEDULED.code
        )
        val decTaskDone = MaintenanceTask(
            id = "m-dec-done",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            assetName = "PC Client 01..10",
            title = "Update Windows & Antivirus",
            scheduledAtMs = epochMs(2026, 12, 5),
            completedAtMs = epochMs(2026, 12, 6),
            status = MaintenanceStatus.COMPLETED.code,
            completedByName = "Teknisi Andi",
            technicianNotes = "Semua unit selesai diperbarui"
        )

        val filtered = MaintenanceMonthlyReportBuilder.filterTasksForMonth(
            tasks = listOf(novTaskDone, novTaskOpenCarryOver, decTaskDone),
            lab = sampleLab(),
            month1To12 = 12,
            year = 2026,
            timeZoneId = "Asia/Jakarta"
        )
        assertEquals(listOf("m-dec-done", "m-nov-open"), filtered.map { it.id })

        val doc = MaintenanceMonthlyReportBuilder.build(
            MaintenanceMonthlyReportInput(
                generalInfo = sampleGeneralInfo(),
                lab = sampleLab(),
                majorName = "TKJ",
                month1To12 = 12,
                year = 2026,
                tasks = listOf(novTaskDone, novTaskOpenCarryOver, decTaskDone),
                verificationCode = "SLV-MNT12345"
            )
        )
        val text = collectAllText(doc.blocks)
        assertTrue(text.contains("DESEMBER 2026"))
        assertTrue(text.contains("Update Windows & Antivirus"))
        assertTrue(text.contains("Semua unit selesai diperbarui"))
        assertTrue(text.contains("Cek Port SFP"))
        assertFalse(text.contains("Ganti Pasta Termal"))
    }

    @Test
    fun `equipment loan report counts borrowed partially returned and overdue as active loaned units`() {
        val ts = Timestamp(epochMs(2026, 12, 4) / 1000L, 0)
        val loans = listOf(
            EquipmentLoan(
                id = "l1",
                labId = "TKJ1",
                borrowerName = "Siswa A",
                status = LoanStatus.BORROWED.code,
                loanDate = ts,
                items = listOf(LoanItem(assetName = "Crimping Tool", quantity = 3))
            ),
            EquipmentLoan(
                id = "l2",
                labId = "TKJ1",
                borrowerName = "Siswa B",
                status = LoanStatus.PARTIALLY_RETURNED.code,
                loanDate = ts,
                items = listOf(LoanItem(assetName = "LAN Tester", quantity = 2))
            ),
            EquipmentLoan(
                id = "l3",
                labId = "TKJ1",
                borrowerName = "Siswa C",
                status = LoanStatus.OVERDUE.code,
                loanDate = ts,
                items = listOf(LoanItem(assetName = "Mikrotik RB941", quantity = 4))
            ),
            EquipmentLoan(
                id = "l4",
                labId = "TKJ1",
                borrowerName = "Siswa D",
                status = LoanStatus.RETURNED.code,
                loanDate = ts,
                items = listOf(LoanItem(assetName = "Switch", quantity = 10))
            )
        )

        val doc = EquipmentLoanReportBuilder.build(
            EquipmentLoanReportInput(
                generalInfo = sampleGeneralInfo(),
                lab = sampleLab(),
                majorName = "TKJ",
                startDateIso = "2026-12-01",
                endDateIso = "2026-12-15",
                loans = loans
            )
        )
        val text = collectAllText(doc.blocks)
        assertTrue("Expected 9 active loaned units (3+2+4), got:\n$text", text.contains("9 unit (termasuk sebagian & terlambat)"))
        assertTrue(text.contains("4 transaksi peminjaman"))
        assertTrue(text.contains("Terlambat"))
    }

    @Test
    fun `damage report official builder includes rejected reports`() {
        val ts = Timestamp(epochMs(2026, 12, 3) / 1000L, 0)
        val reports = listOf(
            DamageReport(
                id = "d1",
                labId = "TKJ1",
                assetName = "Monitor 24\"",
                reporterName = "Guru Rina",
                severity = DamageSeverity.HIGH.code,
                status = DamageReportStatus.IN_REPAIR.code,
                description = "Layar berkedip",
                createdAt = ts
            ),
            DamageReport(
                id = "d2",
                labId = "TKJ1",
                assetName = "Mouse USB",
                reporterName = "Siswa Toni",
                severity = DamageSeverity.LOW.code,
                status = DamageReportStatus.REJECTED.code,
                description = "Hanya kabel tercabut",
                actionTaken = "Ditolak karena unit normal",
                createdAt = ts
            )
        )

        val doc = DamageReportOfficialBuilder.build(
            DamageReportOfficialInput(
                generalInfo = sampleGeneralInfo(),
                lab = sampleLab(),
                majorName = "TKJ",
                startDateIso = "2026-12-01",
                endDateIso = "2026-12-10",
                reports = reports
            )
        )
        val text = collectAllText(doc.blocks)
        assertTrue(text.contains("0 selesai • 1 ditolak"))
        assertTrue(text.contains("Ditolak karena unit normal"))
    }

    @Test
    fun `consumable stock opname and shift logbook builders generate complete tables`() {
        val ts = Timestamp(epochMs(2026, 12, 5) / 1000L, 0)
        val consumableDoc = ConsumableReportBuilder.build(
            ConsumableReportInput(
                generalInfo = sampleGeneralInfo(),
                lab = sampleLab(),
                majorName = "TKJ",
                startDateIso = "2026-12-01",
                endDateIso = "2026-12-10",
                items = listOf(
                    ConsumableItem(id = "c1", labId = "TKJ1", code = "BHP-RJ45", name = "Konektor RJ45", category = "Jaringan", unit = "pcs", currentStock = 40, minStock = 50)
                ),
                transactions = listOf(
                    ConsumableTransaction(id = "tx1", labId = "TKJ1", consumableName = "Konektor RJ45", txType = ConsumableTxType.OUT.code, quantity = 10, beforeStock = 50, afterStock = 40, purposeOrSource = "Praktikum LAN", actorName = "Ahmad", createdAt = ts)
                )
            )
        )
        assertTrue(collectAllText(consumableDoc.blocks).contains("BHP-RJ45"))
        assertTrue(collectAllText(consumableDoc.blocks).contains("Praktikum LAN"))

        val opnameDoc = StockOpnameReportBuilder.build(
            StockOpnameReportInput(
                generalInfo = sampleGeneralInfo(),
                lab = sampleLab(),
                majorName = "TKJ",
                startDateIso = "2026-12-01",
                endDateIso = "2026-12-10",
                sessions = listOf(
                    StockOpnameSession(id = "op1", labId = "TKJ1", title = "Opname Akhir Semester", periodLabel = "Desember 2026", status = OpnameSessionStatus.FINALIZED.code, totalItems = 12, checkedItems = 12, discrepancyItems = 1, finalizedAt = ts)
                ),
                itemsBySession = mapOf(
                    "op1" to listOf(
                        StockOpnameItem(id = "oi1", sessionId = "op1", labId = "TKJ1", assetName = "Router Mikrotik", systemTotalStock = 10, physicalGoodCount = 9, checkStatus = OpnameItemCheckStatus.ADJUSTED.code, notes = "1 unit dipinjam")
                    )
                )
            )
        )
        val opnameText = collectAllText(opnameDoc.blocks)
        assertTrue(opnameText.contains("Opname Akhir Semester"))
        assertTrue(opnameText.contains("Router Mikrotik"))

        val shiftDoc = ShiftLogbookReportBuilder.build(
            ShiftLogbookReportInput(
                generalInfo = sampleGeneralInfo(),
                lab = sampleLab(),
                majorName = "TKJ",
                startDateIso = "2026-12-01",
                endDateIso = "2026-12-10",
                logs = listOf(
                    LabShiftLog(id = "s1", labId = "TKJ1", dateString = "2026-12-05", shiftPeriod = ShiftPeriod.MORNING.code, acOk = false, summaryNotes = "AC ruang agak panas", createdByName = "Ahmad")
                )
            )
        )
        val shiftText = collectAllText(shiftDoc.blocks)
        assertTrue(shiftText.contains("0 sesuai • 1 ada kendala"))
        assertTrue(shiftText.contains("Kendala: AC"))
        assertTrue(shiftText.contains("AC ruang agak panas"))
    }

    @Test
    fun `combined report merges multiple sections with single verification and signature`() {
        val mDoc = MaintenanceMonthlyReportBuilder.build(
            MaintenanceMonthlyReportInput(
                generalInfo = sampleGeneralInfo(),
                lab = sampleLab(),
                majorName = "TKJ",
                month1To12 = 12,
                year = 2026,
                tasks = emptyList(),
                verificationCode = "SHOULD-BE-STRIPPED"
            )
        )
        val cDoc = ConsumableReportBuilder.build(
            ConsumableReportInput(
                generalInfo = sampleGeneralInfo(),
                lab = sampleLab(),
                majorName = "TKJ",
                items = listOf(ConsumableItem(id = "c1", labId = "TKJ1", code = "BHP-UTP", name = "Kabel UTP", currentStock = 2, minStock = 5)),
                verificationCode = "SHOULD-BE-STRIPPED"
            )
        )
        val resolvedSigners = SignerResolver.resolveForReportType(
            reportType = ReportType.COMBINED,
            lab = sampleLab(),
            signatory = sampleSignatory(),
            options = defaultSignerOptions(),
            signaturesByUid = emptyMap()
        )
        val combined = CombinedReportBuilder.build(
            CombinedReportInput(
                generalInfo = sampleGeneralInfo(),
                lab = sampleLab(),
                majorName = "TKJ",
                periodLabel = "Desember 2026",
                sections = listOf(
                    CombinedReportSection(ReportType.MAINTENANCE, ReportType.MAINTENANCE.titleId(), 0, mDoc),
                    CombinedReportSection(ReportType.CONSUMABLE, ReportType.CONSUMABLE.titleId(), 1, cDoc)
                ),
                resolvedSigners = resolvedSigners,
                printedByName = "Creator Admin",
                verificationCode = "SLV-COMB9999"
            )
        )

        assertEquals(1, combined.blocks.count { it is ReportBlock.KopBlock })
        assertEquals(1, combined.blocks.count { it is ReportBlock.VerificationBlock })
        assertEquals(1, combined.blocks.count { it is ReportBlock.SignatureBlock })
        assertEquals(2, combined.blocks.count { it is ReportBlock.PageBreakBlock })
        val verifyBlock = combined.blocks.filterIsInstance<ReportBlock.VerificationBlock>().single()
        assertEquals("SLV-COMB9999", verifyBlock.verificationCode)
    }

    @Test
    fun `signer resolver honors per-report custom visibility and overrides`() {
        val signatory = sampleSignatory()
        val maintOpts = SignerResolver.defaultOptionsForReport(ReportType.MAINTENANCE, signatory)
        assertTrue(maintOpts[SignerKey.PENGELOLA]?.enabled == true)
        assertTrue(maintOpts[SignerKey.KEPALA_LAB]?.enabled == true)
        assertFalse(maintOpts[SignerKey.KAPROG]?.enabled == true)

        val resolved = SignerResolver.resolveForReportType(
            reportType = ReportType.MAINTENANCE,
            lab = sampleLab(),
            signatory = signatory,
            options = maintOpts,
            signaturesByUid = emptyMap()
        )
        val head = resolved.first { it.key == SignerKey.KEPALA_LAB }
        val kaprog = resolved.first { it.key == SignerKey.KAPROG }
        assertEquals("Dedi Koordinator Servis", head.name)
        assertEquals("Koordinator Maintenance,", head.roleTitle)
        assertFalse(kaprog.enabled)
    }

    @Test
    fun `verification valid report types cover every ReportType code`() {
        ReportType.entries.forEach { type ->
            assertTrue(
                "Missing ${type.code} in VALID_REPORT_TYPES",
                type.code in ReportVerificationRepository.VALID_REPORT_TYPES
            )
        }
    }
}
