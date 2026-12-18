package com.example.domain

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.LoanItem
import com.example.data.model.shared.SchoolMajor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.domain.governance.DataHealthAnalyzer
import com.example.domain.governance.DataHealthFixAction
import com.example.domain.governance.DataHealthIssueType
import com.example.domain.governance.DataHealthSeverity

class DataHealthAnalyzerExtendedTest {

    private val majors = listOf(
        SchoolMajor(id = "maj_tkj", code = "TKJ", name = "TKJ")
    )
    private val labs = listOf(
        Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "maj_tkj", majorCode = "TKJ")
    )
    private val categories = listOf(
        AssetCategory(id = "cat_bhp_1", name = "Kabel & Konektor", scope = CategoryScope.CONSUMABLE.code)
    )
    private val assets = listOf(
        Asset(
            id = "ast_1", labId = "TKJ1", majorId = "maj_tkj", majorCode = "TKJ",
            code = "AST-1", name = "MikroTik", totalStock = 5, availableStock = 5,
            goodCount = 5, minorDamageCount = 0, heavyDamageCount = 0, lostCount = 0
        )
    )

    @Test
    fun analyze_flagsConsumableNegativeStockAndCategoryLinkWithSafeAutoFix() {
        val consumables = listOf(
            ConsumableItem(
                id = "bhp_neg", labId = "TKJ1", majorId = "maj_tkj", majorCode = "TKJ",
                code = "BHP-1", name = "RJ45", category = "Kabel & Konektor", currentStock = -3
            ),
            ConsumableItem(
                id = "bhp_cat", labId = "TKJ1", majorId = "", majorCode = "",
                code = "BHP-2", name = "Kabel UTP", category = "Kabel & Konektor", currentStock = 10
            )
        )

        val report = DataHealthAnalyzer.analyze(
            assets = assets,
            loans = emptyList(),
            maintenanceTasks = emptyList(),
            labs = labs,
            majors = majors,
            workstations = emptyList(),
            consumables = consumables,
            categories = categories
        )

        val negIssue = report.issues.first { it.entityId == "bhp_neg" }
        assertEquals(DataHealthSeverity.CRITICAL, negIssue.severity)
        val negFix = negIssue.fixAction as DataHealthFixAction.NormalizeConsumable
        assertEquals(0, negFix.targetCurrentStock)
        assertEquals("cat_bhp_1", negFix.targetCategoryId)

        val catIssue = report.issues.first { it.entityId == "bhp_cat" }
        val catFix = catIssue.fixAction as DataHealthFixAction.NormalizeConsumable
        assertNull(catFix.targetCurrentStock)
        assertEquals("maj_tkj", catFix.targetMajorId)
        assertEquals("TKJ", catFix.targetMajorCode)
        assertEquals("cat_bhp_1", catFix.targetCategoryId)
    }

    @Test
    fun analyze_reportsOrphanedRefsAsReadOnlyAndBackfillsMissingMajorMetadata() {
        val consumables = listOf(
            ConsumableItem(id = "bhp_ok", labId = "TKJ1", majorId = "maj_tkj", majorCode = "TKJ", name = "RJ45", categoryId = "cat_bhp_1", category = "Kabel & Konektor")
        )
        val logs = listOf(
            ConsumableTransaction(id = "log_1", consumableId = "bhp_deleted", consumableName = "Old", labId = "TKJ1", majorId = "", majorCode = "")
        )
        val loans = listOf(
            EquipmentLoan(
                id = "loan_1", labId = "TKJ1", majorId = "", majorCode = "", borrowerName = "Siswa",
                items = listOf(LoanItem(assetId = "ast_deleted", assetName = "Hilang", quantity = 1))
            )
        )
        val reports = listOf(
            DamageReport(id = "dmg_1", labId = "TKJ1", majorId = "maj_tkj", majorCode = "TKJ", assetId = "ast_deleted", reporterName = "Guru")
        )
        val bookings = listOf(
            LabBooking(id = "bkg_all", labId = "ALL", scopeType = LabBooking.SCOPE_SHARED_GLOBAL, subjectName = "Upacara"),
            LabBooking(id = "bkg_missing_maj", labId = "TKJ1", scopeType = LabBooking.SCOPE_LAB, majorId = "", majorCode = "", subjectName = "ASJ")
        )
        val shiftLogs = listOf(
            LabShiftLog(id = "shift_1", labId = "TKJ1", majorId = "", majorCode = "", dateString = "2026-12-18")
        )

        val health = DataHealthAnalyzer.analyze(
            assets = assets,
            loans = loans,
            maintenanceTasks = emptyList(),
            labs = labs,
            majors = majors,
            workstations = emptyList(),
            consumables = consumables,
            consumableLogs = logs,
            damageReports = reports,
            bookings = bookings,
            shiftLogs = shiftLogs,
            categories = categories
        )

        val orphanLog = health.issues.first { it.id == "clog_ref_log_1" }
        assertNull(orphanLog.fixAction)
        assertEquals(DataHealthIssueType.ORPHANED_ENTITY_REF, orphanLog.type)

        val orphanLoan = health.issues.first { it.id == "loan_ast_loan_1" }
        assertNull(orphanLoan.fixAction)

        val orphanDmg = health.issues.first { it.id == "dmg_ast_dmg_1" }
        assertNull(orphanDmg.fixAction)

        assertTrue(health.issues.none { it.entityId == "bkg_all" })

        listOf("clog_maj_log_1", "loan_maj_loan_1", "bkg_maj_bkg_missing_maj", "shift_maj_shift_1").forEach { id ->
            val issue = health.issues.first { it.id == id }
            val action = issue.fixAction as? DataHealthFixAction.UpdateMajorMetadata
            assertNotNull("Expected UpdateMajorMetadata for $id", action)
            assertEquals("maj_tkj", action?.targetMajorId)
            assertEquals("TKJ", action?.targetMajorCode)
        }
    }
}
