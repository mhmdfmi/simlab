package com.example.domain

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.AuditLog
import com.example.data.model.booking.BookingStatus
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.DamageSeverity
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.LoanStatus
import com.example.util.AssetSortOption
import com.example.util.OperationalSortOption
import com.example.util.RecordSortUtils
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import com.example.domain.inventory.AssetStockPolicy

class AssetStockPolicyAndSortTest {

    @Test
    fun mixedConditionCounts_followSingleSourceOfTruthMathAndFilters() {
        // 36 PCs: 28 Good + 3 Minor + 4 Heavy + 1 Lost = 36 Total
        // Usable = 28 + 3 = 31. Nonaktif/Hilang = 4 + 1 = 5.
        val pcLab = Asset(
            id = "ast-pc-1",
            labId = "TKJ1",
            code = "AST-TKJ1-001",
            name = "PC Client Praktikum",
            condition = AssetCondition.GOOD.code,
            status = AssetStatus.AVAILABLE.code,
            totalStock = 36,
            availableStock = 31,
            goodCount = 28,
            minorDamageCount = 3,
            heavyDamageCount = 4,
            lostCount = 1
        )

        assertEquals(28, AssetStockPolicy.goodUnits(pcLab))
        assertEquals(3, AssetStockPolicy.minorDamageUnits(pcLab))
        assertEquals(4, AssetStockPolicy.heavyDamageUnits(pcLab))
        assertEquals(1, AssetStockPolicy.lostUnits(pcLab))
        assertEquals(31, AssetStockPolicy.usableUnits(pcLab))
        assertEquals(5, AssetStockPolicy.nonActiveOrLostUnits(pcLab))
        assertEquals(31, AssetStockPolicy.maxAvailableStock(pcLab, loanedQuantity = 0))
        assertEquals(31, AssetStockPolicy.effectiveAvailableStock(pcLab))

        // Must surface in Good, Perlu Perbaikan (minor damage), Heavy Damage, Lost, Nonaktif/Hilang, and Available
        assertTrue(AssetStockPolicy.hasGoodUnits(pcLab))
        assertTrue(AssetStockPolicy.needsRepairOrMinorDamage(pcLab))
        assertTrue(AssetStockPolicy.hasHeavyDamage(pcLab))
        assertTrue(AssetStockPolicy.hasLostUnits(pcLab))
        assertTrue(AssetStockPolicy.isNonActiveOrLost(pcLab))
        assertTrue(AssetStockPolicy.isActuallyAvailable(pcLab))
    }

    @Test
    fun allHeavyOrLostUnits_autoResolvesDisposedAndZeroAvailable() {
        val deadSwitch = Asset(
            id = "ast-dead",
            labId = "TKJ2",
            code = "AST-TKJ2-009",
            name = "Switch Rusak Total",
            condition = AssetCondition.HEAVY_DAMAGE.code,
            status = AssetStatus.AVAILABLE.code, // stale/erroneous incoming status
            totalStock = 4,
            availableStock = 4,
            goodCount = 0,
            minorDamageCount = 0,
            heavyDamageCount = 3,
            lostCount = 1
        )

        val normalized = AssetStockPolicy.normalizeForSave(deadSwitch, loanedQuantity = 0)
        assertEquals(0, normalized.usableUnits)
        assertEquals(4, normalized.nonActiveOrLostUnits)
        assertEquals(0, normalized.availableStock)
        assertEquals(AssetStatus.DISPOSED.code, normalized.resolvedStatus)
        assertEquals(AssetCondition.HEAVY_DAMAGE.code, normalized.summaryCondition)
        assertEquals(0, AssetStockPolicy.effectiveAvailableStock(deadSwitch.copy(status = normalized.resolvedStatus)))
        assertFalse(AssetStockPolicy.isActuallyAvailable(deadSwitch.copy(status = normalized.resolvedStatus)))
        assertTrue(AssetStockPolicy.isUnusableOnly(deadSwitch))
    }

    @Test
    fun effectiveAvailableStock_capsByActiveLoansAndUsableUnits() {
        // 10 total: 7 good, 1 minor, 2 heavy -> 8 usable.
        // Active loan borrows 5 -> max effective available = 3 (even if stored availableStock is stale at 8).
        val router = Asset(
            id = "ast-router",
            labId = "TKJ1",
            code = "AST-TKJ1-002",
            name = "Mikrotik RB750",
            totalStock = 10,
            availableStock = 8,
            goodCount = 7,
            minorDamageCount = 1,
            heavyDamageCount = 2,
            lostCount = 0
        )
        val activeLoans = listOf(
            EquipmentLoan(
                id = "loan-1",
                labId = "TKJ1",
                status = LoanStatus.BORROWED.code,
                items = listOf(LoanItem(assetId = "ast-router", assetName = "Mikrotik RB750", quantity = 5))
            ),
            EquipmentLoan(
                id = "loan-returned",
                labId = "TKJ1",
                status = LoanStatus.RETURNED.code,
                items = listOf(LoanItem(assetId = "ast-router", assetName = "Mikrotik RB750", quantity = 3))
            )
        )

        assertEquals(3, AssetStockPolicy.maxAvailableStock(router, activeLoans))
        assertEquals(3, AssetStockPolicy.effectiveAvailableStock(router, activeLoans))
    }

    @Test(expected = IllegalArgumentException::class)
    fun normalizeForSave_rejectsMismatchedBreakdownSum() {
        val invalid = Asset(
            id = "bad-sum",
            labId = "TKJ1",
            code = "AST-1",
            name = "Aset",
            totalStock = 10,
            availableStock = 5,
            goodCount = 5,
            minorDamageCount = 2,
            heavyDamageCount = 1,
            lostCount = 0 // sum = 8 != 10
        )
        AssetStockPolicy.normalizeForSave(invalid)
    }

    @Test
    fun sortAssets_supportsAllNineSortOptions() {
        val tOld = Timestamp(Date(1_000_000L))
        val tMid = Timestamp(Date(2_000_000L))
        val tNew = Timestamp(Date(3_000_000L))

        val a = Asset(
            id = "a", code = "AST-B", name = "Crimping Tool", totalStock = 10, availableStock = 8,
            goodCount = 5, minorDamageCount = 4, heavyDamageCount = 1, lostCount = 0, createdAt = tOld
        )
        val b = Asset(
            id = "b", code = "AST-A", name = "Access Point", totalStock = 6, availableStock = 2,
            goodCount = 2, minorDamageCount = 1, heavyDamageCount = 2, lostCount = 1, createdAt = tNew
        )
        val c = Asset(
            id = "c", code = "AST-C", name = "Multimeter", totalStock = 12, availableStock = 10,
            goodCount = 10, minorDamageCount = 0, heavyDamageCount = 2, lostCount = 0, createdAt = tMid
        )
        val list = listOf(a, b, c)

        assertEquals(listOf("b", "c", "a"), RecordSortUtils.sortAssets(list, AssetSortOption.NEWEST).map { it.id })
        assertEquals(listOf("a", "c", "b"), RecordSortUtils.sortAssets(list, AssetSortOption.OLDEST).map { it.id })
        assertEquals(listOf("b", "a", "c"), RecordSortUtils.sortAssets(list, AssetSortOption.NAME_ASC).map { it.id })
        assertEquals(listOf("b", "a", "c"), RecordSortUtils.sortAssets(list, AssetSortOption.CODE_ASC).map { it.id })
        assertEquals(listOf("c", "a", "b"), RecordSortUtils.sortAssets(list, AssetSortOption.AVAILABLE_DESC).map { it.id })
        assertEquals(listOf("b", "a", "c"), RecordSortUtils.sortAssets(list, AssetSortOption.AVAILABLE_ASC).map { it.id })
        // Heavy damage: b=2 (nonActive=3), c=2 (nonActive=2), a=1 (nonActive=1) -> b, c, a
        assertEquals(listOf("b", "c", "a"), RecordSortUtils.sortAssets(list, AssetSortOption.HEAVY_DAMAGE_DESC).map { it.id })
        assertEquals(listOf("a", "b", "c"), RecordSortUtils.sortAssets(list, AssetSortOption.MINOR_DAMAGE_DESC).map { it.id })
        // NonActive: b=3, c=2, a=1
        assertEquals(listOf("b", "c", "a"), RecordSortUtils.sortAssets(list, AssetSortOption.NONACTIVE_DESC).map { it.id })
    }

    @Test
    fun sortOperationalMenus_prioritizeUrgentItemsCorrectly() {
        val oldTs = Timestamp(Date(1_000_000L))
        val newTs = Timestamp(Date(2_000_000L))

        val bookings = listOf(
            LabBooking(id = "bk1", labId = "TKJ2", borrowerName = "Zaki", status = BookingStatus.APPROVED.code, dateString = "2026-11-20", createdAt = newTs),
            LabBooking(id = "bk2", labId = "TKJ1", borrowerName = "Andi", status = BookingStatus.PENDING.code, dateString = "2026-11-19", createdAt = oldTs)
        )
        assertEquals(listOf("bk2", "bk1"), RecordSortUtils.sortBookings(bookings, OperationalSortOption.URGENT_FIRST).map { it.id })
        assertEquals(listOf("bk2", "bk1"), RecordSortUtils.sortBookings(bookings, OperationalSortOption.LAB_ASC).map { it.id })

        val loans = listOf(
            EquipmentLoan(id = "l1", labId = "TKJ2", borrowerName = "Rina", status = LoanStatus.RETURNED.code, createdAt = newTs),
            EquipmentLoan(id = "l2", labId = "TKJ1", borrowerName = "Budi", status = LoanStatus.OVERDUE.code, createdAt = oldTs)
        )
        assertEquals(listOf("l2", "l1"), RecordSortUtils.sortLoans(loans, OperationalSortOption.URGENT_FIRST).map { it.id })
        assertEquals(listOf("l2", "l1"), RecordSortUtils.sortLoans(loans, OperationalSortOption.NAME_ASC).map { it.id })

        val reports = listOf(
            DamageReport(id = "r1", labId = "TKJ2", assetName = "Switch", status = DamageReportStatus.RESOLVED.code, severity = DamageSeverity.LOW.code, createdAt = newTs),
            DamageReport(id = "r2", labId = "TKJ1", assetName = "Router", status = DamageReportStatus.PENDING.code, severity = DamageSeverity.CRITICAL.code, createdAt = oldTs)
        )
        assertEquals(listOf("r2", "r1"), RecordSortUtils.sortReports(reports, OperationalSortOption.URGENT_FIRST).map { it.id })

        val logs = listOf(
            AuditLog(id = "a1", labId = "TKJ2", actorName = "Siti", action = "CREATE_ASSET", createdAt = newTs),
            AuditLog(id = "a2", labId = "TKJ1", actorName = "Adi", action = "DELETE_ASSET", createdAt = oldTs)
        )
        assertEquals(listOf("a2", "a1"), RecordSortUtils.sortAuditLogs(logs, OperationalSortOption.URGENT_FIRST).map { it.id })
        assertEquals(listOf("a2", "a1"), RecordSortUtils.sortAuditLogs(logs, OperationalSortOption.NAME_ASC).map { it.id })
    }
}
