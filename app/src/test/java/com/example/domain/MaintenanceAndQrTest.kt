package com.example.domain

import com.example.data.model.inventory.Asset
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.MaintenanceScope
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.notification.ReminderPreferences
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.util.QrCodeUtils
import com.example.util.ScheduleTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit
import com.example.domain.booking.LabReminderEvaluator

class MaintenanceAndQrTest {

    private val labTkj1 = Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "major_tkj", majorCode = "TKJ")
    private val labTkr1 = Lab(id = "TKR1", code = "TKR1", name = "Bengkel TKR 1", majorId = "major_tkr", majorCode = "TKR")
    private val labs = listOf(labTkj1, labTkr1)

    private val stafTkj = UserProfile(
        id = "uid-staf",
        email = "staf@school.sch.id",
        role = UserRole.STAF_LAB.code,
        assignedMajorId = "major_tkj",
        assignedMajorCode = "TKJ",
        assignedLabIds = listOf("TKJ1")
    )

    private val nowMillis: Long = Calendar.getInstance().apply {
        set(2026, Calendar.NOVEMBER, 18, 9, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun maintenanceTask_handlesAllThreeScopesAndOverdueStatus() {
        val perPc = MaintenanceTask(
            id = "mt-1",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            assetId = "ast-pc",
            assetName = "PC Praktikum",
            scopeType = MaintenanceScope.SPECIFIC_UNITS.code,
            targetUnitLabels = listOf("PC-01", "PC-04", "PC-09", "PC-12"),
            title = "Pembersihan Pasta & PSU",
            scheduledAtMs = nowMillis - TimeUnit.DAYS.toMillis(2),
            status = MaintenanceStatus.SCHEDULED.code
        )
        assertEquals(MaintenanceScope.SPECIFIC_UNITS, perPc.scope)
        assertEquals(MaintenanceStatus.OVERDUE, perPc.effectiveStatus(nowMillis))
        assertTrue(perPc.scopeSummary().contains("PC-01, PC-04, PC-09 +1"))

        val allUnits = MaintenanceTask(
            id = "mt-2",
            labId = "TKJ1",
            assetId = "ast-sw",
            assetName = "Switch Cisco",
            scopeType = MaintenanceScope.ALL_UNITS.code,
            scheduledAtMs = nowMillis + TimeUnit.DAYS.toMillis(2),
            status = MaintenanceStatus.SCHEDULED.code
        )
        assertEquals(MaintenanceScope.ALL_UNITS, allUnits.scope)
        assertEquals(MaintenanceStatus.SCHEDULED, allUnits.effectiveStatus(nowMillis))
        assertEquals("Switch Cisco (Semua Unit)", allUnits.scopeSummary())

        val labWide = MaintenanceTask(
            id = "mt-3",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            scopeType = MaintenanceScope.LAB_WIDE.code,
            status = MaintenanceStatus.COMPLETED.code
        )
        assertEquals(MaintenanceScope.LAB_WIDE, labWide.scope)
        assertEquals(MaintenanceStatus.COMPLETED, labWide.effectiveStatus(nowMillis))
        assertEquals("Seluruh Lab TKJ 1", labWide.scopeSummary())
    }

    @Test
    fun labReminderEvaluator_detectsOverdueAndDueSoonMaintenanceWithinThreeDaysInMajorScopeOnly() {
        val overdueTkj = MaintenanceTask(
            id = "mt-overdue",
            labId = "TKJ1",
            title = "Ganti Pasta PC-02",
            scopeType = MaintenanceScope.SPECIFIC_UNITS.code,
            targetUnitLabels = listOf("PC-02"),
            scheduledAtMs = nowMillis - TimeUnit.DAYS.toMillis(1),
            status = MaintenanceStatus.SCHEDULED.code
        )
        val dueInTwoDaysTkj = MaintenanceTask(
            id = "mt-soon",
            labId = "TKJ1",
            title = "Kalibrasi Splicer",
            scopeType = MaintenanceScope.ALL_UNITS.code,
            scheduledAtMs = nowMillis + TimeUnit.DAYS.toMillis(2),
            status = MaintenanceStatus.SCHEDULED.code
        )
        val tooFarTkj = MaintenanceTask(
            id = "mt-far",
            labId = "TKJ1",
            title = "Audit Bulan Depan",
            scheduledAtMs = nowMillis + TimeUnit.DAYS.toMillis(10),
            status = MaintenanceStatus.SCHEDULED.code
        )
        val completedTkj = MaintenanceTask(
            id = "mt-done",
            labId = "TKJ1",
            title = "Sudah Selesai",
            scheduledAtMs = nowMillis - TimeUnit.DAYS.toMillis(1),
            status = MaintenanceStatus.COMPLETED.code
        )
        val overdueOtherMajor = MaintenanceTask(
            id = "mt-tkr",
            labId = "TKR1",
            title = "Servis Kompresor",
            scheduledAtMs = nowMillis - TimeUnit.DAYS.toMillis(1),
            status = MaintenanceStatus.SCHEDULED.code
        )

        val summary = LabReminderEvaluator.evaluate(
            user = stafTkj,
            labs = labs,
            loans = emptyList(),
            bookings = emptyList(),
            schoolHours = SchoolOperationalHours("07:00", "16:00", ScheduleTimeUtils.WORK_DAYS),
            preferences = ReminderPreferences(
                remindersEnabled = true,
                loanReminderEnabled = false,
                kbmReminderEnabled = false,
                maintenanceReminderEnabled = true
            ),
            nowMillis = nowMillis,
            maintenanceTasks = listOf(dueInTwoDaysTkj, overdueTkj, tooFarTkj, completedTkj, overdueOtherMajor)
        )

        assertEquals(2, summary.maintenanceAlerts.size)
        assertEquals(1, summary.overdueMaintenanceCount)
        assertEquals(listOf("mt-overdue", "mt-soon"), summary.maintenanceAlerts.map { it.task.id })
        assertTrue(summary.maintenanceAlerts[0].isOverdue)
        assertTrue(summary.maintenanceAlerts[0].formattedUrgency().contains("Lewat jadwal"))
        assertEquals(2L, summary.maintenanceAlerts[1].daysDelta)
        assertTrue(summary.maintenanceAlerts[1].formattedUrgency().contains("2 hari lagi"))
    }

    @Test
    fun qrCodeUtils_encodesParsesAndMatchesAssetsIncludingManualCodeFallback() {
        val pc = Asset(id = "doc-pc-1", labId = "TKJ1", code = "AST-TKJ1-001", name = "PC Lab 1")
        val sw = Asset(id = "doc-sw-1", labId = "TKJ2", code = "AST-TKJ2-001", name = "Switch Cisco")
        val assets = listOf(pc, sw)

        val payload = QrCodeUtils.encodeAssetQrPayload(pc)
        assertEquals("SIMLAB:AST:doc-pc-1|AST-TKJ1-001|TKJ1|1|1||AST-TKJ1-001-U01", payload)

        val parsed = QrCodeUtils.parseQrPayload(payload)
        assertEquals("doc-pc-1", parsed.assetId)
        assertEquals("AST-TKJ1-001", parsed.assetCode)
        assertEquals("TKJ1", parsed.labId)
        assertEquals(1, parsed.unitIndex)
        assertEquals(1, parsed.totalUnits)
        assertEquals("AST-TKJ1-001-U01", parsed.uniqueUnitId)

        // Legacy 3-part payload backward compatibility
        val legacyPayload = "SIMLAB:AST:doc-pc-1|AST-TKJ1-001|TKJ1"
        val parsedLegacy = QrCodeUtils.parseQrPayload(legacyPayload)
        assertEquals("doc-pc-1", parsedLegacy.assetId)
        assertEquals("AST-TKJ1-001", parsedLegacy.assetCode)
        assertEquals("TKJ1", parsedLegacy.labId)
        assertEquals(pc, QrCodeUtils.findMatchingAsset(legacyPayload, assets))

        assertEquals(pc, QrCodeUtils.findMatchingAsset(payload, assets))
        // Fallback manual code lookup (case-insensitive)
        assertEquals(sw, QrCodeUtils.findMatchingAsset("ast-tkj2-001", assets))
        assertNull(QrCodeUtils.findMatchingAsset("AST-UNKNOWN-999", assets))

        val parsedManual = QrCodeUtils.parseQrPayload("AST-TKJ2-001")
        assertNull(parsedManual.assetId)
        assertEquals("AST-TKJ2-001", parsedManual.assetCode)

        val writer = com.google.zxing.qrcode.QRCodeWriter()
        val matrix = writer.encode(payload, com.google.zxing.BarcodeFormat.QR_CODE, 256, 256)
        assertEquals(256, matrix.width)
        assertEquals(256, matrix.height)
    }
}
