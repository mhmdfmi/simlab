package com.example.domain

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.AuditLog
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserRole
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizeConditionString
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import com.example.domain.governance.BackupSerializer
import com.example.domain.governance.BulkImportParser
import com.example.domain.governance.DataHealthAnalyzer
import com.example.domain.governance.DataHealthIssueType
import com.example.domain.inventory.AssetStockPolicy
import com.example.domain.inventory.AssetTimelineAggregator
import com.example.domain.inventory.TimelineEventCategory

class SimlabSuiteIntegrityAndLocalizationTest {

    @Test
    fun bulkImportParser_parsesFloatEncodedWholeNumbersFromXlsxAndRejectsMalformedCells() {
        assertEquals(0, BulkImportParser.parseWholeIntCell("0"))
        assertEquals(20, BulkImportParser.parseWholeIntCell("20.0"))
        assertEquals(20, BulkImportParser.parseWholeIntCell("20,0"))
        assertEquals(-5, BulkImportParser.parseWholeIntCell("-5"))
        assertNull(BulkImportParser.parseWholeIntCell("3.5"))
        assertNull(BulkImportParser.parseWholeIntCell("abc"))
        assertNull(BulkImportParser.parseWholeIntCell(""))

        val labs = listOf(Lab(code = "TKJ1", name = "Lab TKJ 1", majorId = "m_tkj", majorCode = "TKJ"))
        val matrix = listOf(
            listOf("code", "name", "labId", "goodCount", "minorDamageCount", "heavyDamageCount", "lostCount"),
            listOf("PC-001", "PC Client", "TKJ1", "20.0", "2.0", "1.0", "0.0"),
            listOf("PC-002", "Switch", "TKJ1", "abc", "0", "0", "0"),
            listOf("PC-003", "Router", "TKJ1", "2.5", "0", "0", "0")
        )
        val preview = BulkImportParser.validateAssetsMatrix(matrix, labs, emptySet())
        assertEquals(1, preview.validRows.size)
        val valid = preview.validRows.first()
        assertEquals(20, valid.goodCount)
        assertEquals(2, valid.minorDamageCount)
        assertEquals(1, valid.heavyDamageCount)
        assertEquals(0, valid.lostCount)
        assertEquals(23, valid.totalStock)
        assertEquals(22, valid.availableStock)

        assertEquals(2, preview.errors.size)
        assertTrue(preview.errors.all { it.columnHint == "stock" })
    }

    @Test
    fun assetTimelineAggregator_includesReturnedLoansAndLocalizesConditionAndRoleInEnglish() {
        val asset = Asset(
            id = "ast-1",
            labId = "TKJ1",
            code = "AST-TKJ1-001",
            name = "MikroTik Router",
            totalStock = 5,
            availableStock = 5
        )
        val loans = listOf(
            EquipmentLoan(
                id = "loan-ret",
                labId = "TKJ1",
                borrowerName = "Budi",
                borrowerClass = "XI TKJ 1",
                status = LoanStatus.RETURNED.code,
                returnedAt = Timestamp(Date(5_000_000L)),
                items = listOf(
                    LoanItem(
                        assetId = "ast-1",
                        assetName = "MikroTik Router",
                        quantity = 2,
                        conditionOut = "RUSAK RINGAN"
                    )
                )
            )
        )
        val logs = listOf(
            AuditLog(
                id = "audit-1",
                labId = "TKJ1",
                entityId = "ast-1",
                actorName = "Siti",
                actorRole = UserRole.STAF_LAB.code,
                action = "UPDATE_ASSET",
                entityType = "ASSET",
                details = "Updated AST-TKJ1-001",
                createdAt = Timestamp(Date(4_000_000L))
            )
        )

        val events = AssetTimelineAggregator.aggregate(
            asset = asset,
            loans = loans,
            reports = emptyList(),
            maintenanceTasks = emptyList(),
            workstations = emptyList(),
            auditLogs = logs,
            opnameSessions = emptyList(),
            lang = AppLanguage.ENGLISH
        )

        val loanEvent = events.first { it.category == TimelineEventCategory.LOAN }
        assertEquals("Returned", loanEvent.badgeText)
        assertTrue(loanEvent.subtitle.contains("Minor Damage"))

        val auditEvent = events.first { it.category == TimelineEventCategory.AUDIT }
        assertEquals("Lab Staff", auditEvent.badgeText)
    }

    @Test
    fun simlabStringsLocalizeMessage_translatesRepositoryAndBackupValidationMessagesInEnglish() {
        assertEquals(
            "Ruang Lab wajib dipilih.",
            SimlabStrings.localizeMessage("Ruang Lab wajib dipilih.", AppLanguage.INDONESIAN)
        )
        assertEquals(
            "Lab Room must be selected.",
            SimlabStrings.localizeMessage("Ruang Lab wajib dipilih.", AppLanguage.ENGLISH)
        )
        assertEquals(
            "Only Permanent Creator Web can execute global data restore.",
            SimlabStrings.localizeMessage(
                "Hanya Creator Web Permanen yang dapat menjalankan restore data global.",
                AppLanguage.ENGLISH
            )
        )
        assertEquals(
            "Usable stock (2 units) is lower than currently borrowed (3 units).",
            SimlabStrings.localizeMessage(
                "Stok siap pakai (2 unit) lebih kecil dari yang sedang dipinjam (3 unit).",
                AppLanguage.ENGLISH
            )
        )
        assertEquals(
            "Workstation unit cannot be deleted because 2 units of asset 'PC Client' are currently borrowed.",
            SimlabStrings.localizeMessage(
                "Unit workstation tidak dapat dihapus karena 2 unit aset 'PC Client' sedang dipinjam.",
                AppLanguage.ENGLISH
            )
        )
    }

    @Test
    fun backupSerializer_roundTripPreservesCollections() {
        val bundle = BackupSerializer.buildBundle(
            exportedBy = "creator@simlab.test",
            labs = listOf(Lab(code = "TKJ1", name = "Lab TKJ 1", majorId = "m1", majorCode = "TKJ")),
            assets = listOf(Asset(id = "a1", labId = "TKJ1", code = "AST-1", name = "Switch", totalStock = 4, availableStock = 4, goodCount = 4)),
            workstations = listOf(WorkstationUnit(id = "w1", assetId = "a1", labId = "TKJ1", unitLabel = "PC-01", condition = AssetCondition.GOOD.code))
        )
        val json = BackupSerializer.toJson(bundle)
        val decoded = BackupSerializer.fromJson(json).getOrThrow()
        assertEquals(bundle.schemaVersion, decoded.schemaVersion)
        assertEquals(1, decoded.labs.size)
        assertEquals(1, decoded.assets.size)
        assertEquals(1, decoded.workstations.size)
        assertEquals("PC-01", decoded.workstations.first().unitLabel)
    }

    @Test
    fun dataHealthAnalyzer_detectsStockWorkstationAndOverdueMaintenanceIssues() {
        val labs = listOf(Lab(code = "TKJ1", name = "Lab TKJ 1", majorId = "m_tkj", majorCode = "TKJ"))
        val majors = listOf(SchoolMajor(id = "m_tkj", code = "TKJ", name = "TKJ"))
        val assets = listOf(
            Asset(
                id = "a1",
                labId = "TKJ1",
                majorId = "m_tkj",
                majorCode = "TKJ",
                code = "AST-1",
                name = "PC Praktikum",
                totalStock = 2,
                availableStock = 2,
                goodCount = 2,
                status = AssetStatus.AVAILABLE.code
            )
        )
        val workstations = listOf(
            WorkstationUnit(id = "w1", assetId = "a1", labId = "TKJ1", unitLabel = "PC-01", condition = AssetCondition.GOOD.code),
            WorkstationUnit(id = "w2", assetId = "a1", labId = "TKJ1", unitLabel = "PC-02", condition = AssetCondition.HEAVY_DAMAGE.code),
            WorkstationUnit(id = "w3", assetId = "a1", labId = "TKJ1", unitLabel = "PC-03", condition = AssetCondition.GOOD.code)
        )
        val tasks = listOf(
            MaintenanceTask(
                id = "t1",
                labId = "TKJ1",
                title = "Cek Berkala",
                status = MaintenanceStatus.SCHEDULED.code,
                scheduledAtMs = 1_000L
            )
        )

        val requests = listOf(
            ProcurementRequest(
                id = "proc_bad_lab",
                requestNo = "PGJ-20261209-AAAA",
                labId = "UNKNOWN_LAB",
                title = "Switch Lab",
                items = listOf(ProcurementItem(name = "Switch")),
                status = ProcurementStatus.SUBMITTED.code,
                approvals = mapOf(
                    "kepalaLab" to ProcurementStage(state = ProcurementStageState.APPROVED.code),
                    "kaprog" to ProcurementStage(state = ProcurementStageState.APPROVED.code)
                )
            )
        )

        val report = DataHealthAnalyzer.analyze(
            assets = assets,
            loans = emptyList(),
            maintenanceTasks = tasks,
            labs = labs,
            majors = majors,
            workstations = workstations,
            nowMs = 5_000L,
            procurementRequests = requests
        )
        assertTrue(report.issues.any { it.type == DataHealthIssueType.WORKSTATION_COUNT_MISMATCH })
        assertTrue(report.issues.any { it.type == DataHealthIssueType.OVERDUE_MAINTENANCE_TASK })
        assertTrue(report.issues.any { it.entityType == "PROCUREMENT_REQUEST" && it.type == DataHealthIssueType.BROKEN_LAB_OR_MAJOR_REF })
        assertTrue(report.issues.any { it.entityType == "PROCUREMENT_REQUEST" && it.type == DataHealthIssueType.PROCUREMENT_STATE_OR_REF_ISSUE })
    }

    @Test
    fun bulkImportParser_rejectsDuplicateNameBrandModelWithinSameLab() {
        val labs = listOf(Lab(code = "TKJ1", name = "Lab TKJ 1", majorId = "m_tkj", majorCode = "TKJ"))
        val existingIdentities = setOf(
            "TKJ1|${AssetStockPolicy.assetIdentityKey("MikroTik Router", "MikroTik", "RB750")}"
        )
        val matrix = listOf(
            listOf("code", "name", "labId", "brand", "model", "goodCount", "minorDamageCount", "heavyDamageCount", "lostCount"),
            listOf("AST-NEW-1", "  mikrotik   router ", "TKJ1", "MIKROTIK", "rb750", "5", "0", "0", "0"),
            listOf("AST-NEW-2", "Switch Manageable", "TKJ1", "TP-Link", "SG108", "3", "0", "0", "0"),
            listOf("AST-NEW-3", "Switch Manageable", "TKJ1", "TP-Link", "SG108", "2", "0", "0", "0")
        )
        val preview = BulkImportParser.validateAssetsMatrix(
            rawMatrix = matrix,
            labs = labs,
            existingAssetCodes = emptySet(),
            existingAssetIdentitiesByLab = existingIdentities
        )
        assertEquals(1, preview.validRows.size)
        assertEquals("AST-NEW-2", preview.validRows.first().code)
        assertEquals(2, preview.errors.size)
        assertTrue(preview.errors.all { it.columnHint == "name" && it.messageEn.contains("identical name, brand, and model") })
    }

    @Test
    fun localizeConditionString_and_localizeMessage_handleMixedReturnAndAuditMessages() {
        assertEquals(
            "Mixed (Good:1, Minor:1, Heavy:0, Lost:1)",
            localizeConditionString("MIXED (G:1, M:1, H:0, L:1)", AppLanguage.ENGLISH)
        )
        assertEquals(
            "Campuran (Baik:1, R.Ringan:1, R.Berat:0, Hilang:1)",
            localizeConditionString("MIXED (G:1, M:1, H:0, L:1)", AppLanguage.INDONESIAN)
        )
        assertEquals(
            "Inventory asset must be selected.",
            SimlabStrings.localizeMessage("Aset inventaris wajib dipilih.", AppLanguage.ENGLISH)
        )
        assertTrue(
            SimlabStrings.localizeMessage(
                "Kode bahan 'CBL-1' sudah digunakan oleh bahan lain di TKJ1.",
                AppLanguage.ENGLISH
            ).contains("already used by another consumable")
        )
    }
}
