package com.example.domain

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.domain.inventory.AssetDamageSyncPolicy

class AssetDamageSyncPolicyTest {

    @Test
    fun applyAndRestoreHeavyDamage_scenario1And2_preservesStockAndRestoresCleanly() {
        // Skenario 1: Aset 10 unit (8 baik, 1 ringan, 1 berat, tersedia 6 karena 3 dipinjam)
        val asset = Asset(
            id = "ast-1",
            labId = "TKJ1",
            code = "AST-TKJ1-001",
            name = "MikroTik Router",
            totalStock = 10,
            availableStock = 6,
            goodCount = 8,
            minorDamageCount = 1,
            heavyDamageCount = 1,
            lostCount = 0,
            status = AssetStatus.IN_USE.code
        )
        assertEquals(6, AssetDamageSyncPolicy.maxReportableQuantity(asset, AssetCondition.HEAVY_DAMAGE, loanedQuantity = 3))

        val applied = AssetDamageSyncPolicy.applyDamage(
            asset = asset,
            reportedCondition = AssetCondition.HEAVY_DAMAGE,
            affectedQuantity = 3,
            loanedQuantity = 3
        )
        assertEquals(3, applied.deductedFromGood)
        assertEquals(0, applied.deductedFromMinor)
        assertEquals(5, applied.normalizedAsset.goodCount)
        assertEquals(1, applied.normalizedAsset.minorDamageCount)
        assertEquals(4, applied.normalizedAsset.heavyDamageCount)
        assertEquals(0, applied.normalizedAsset.lostCount)
        assertEquals(3, applied.normalizedAsset.availableStock)
        assertEquals(10, applied.normalizedAsset.totalStock)

        // Skenario 2: Tolak laporan -> kembali ke Baik 8, Berat 1, Tersedia 6
        val damagedAsset = asset.copy(
            goodCount = applied.normalizedAsset.goodCount,
            minorDamageCount = applied.normalizedAsset.minorDamageCount,
            heavyDamageCount = applied.normalizedAsset.heavyDamageCount,
            lostCount = applied.normalizedAsset.lostCount,
            totalStock = applied.normalizedAsset.totalStock,
            availableStock = applied.normalizedAsset.availableStock,
            status = applied.normalizedAsset.resolvedStatus
        )
        val restored = AssetDamageSyncPolicy.restoreDamage(
            asset = damagedAsset,
            reportedCondition = AssetCondition.HEAVY_DAMAGE,
            affectedQuantity = 3,
            loanedQuantity = 3,
            restoreToOriginalSplit = true,
            priorMinorDeducted = applied.deductedFromMinor
        )
        assertEquals(3, restored.restoredQuantity)
        assertEquals(8, restored.normalizedAsset.goodCount)
        assertEquals(1, restored.normalizedAsset.minorDamageCount)
        assertEquals(1, restored.normalizedAsset.heavyDamageCount)
        assertEquals(6, restored.normalizedAsset.availableStock)
    }

    @Test
    fun applyMinorDamage_shiftsGoodToMinorWithoutReducingAvailableStock() {
        val asset = Asset(
            id = "ast-2",
            labId = "TKJ1",
            name = "Switch",
            totalStock = 5,
            availableStock = 5,
            goodCount = 5
        )
        val applied = AssetDamageSyncPolicy.applyDamage(
            asset = asset,
            reportedCondition = AssetCondition.MINOR_DAMAGE,
            affectedQuantity = 2,
            loanedQuantity = 0
        )
        assertEquals(3, applied.normalizedAsset.goodCount)
        assertEquals(2, applied.normalizedAsset.minorDamageCount)
        assertEquals(5, applied.normalizedAsset.availableStock)
        assertEquals(AssetCondition.GOOD.code, applied.normalizedAsset.summaryCondition)
    }

    @Test
    fun applyLostAcrossGoodAndMinor_rejectRestoresExactSplit_whileRepairedPutsIntoGood() {
        val asset = Asset(
            id = "ast-3",
            labId = "TKJ1",
            name = "Crimping Tool",
            totalStock = 4,
            availableStock = 4,
            goodCount = 2,
            minorDamageCount = 2,
            heavyDamageCount = 0,
            lostCount = 0
        )
        val applied = AssetDamageSyncPolicy.applyDamage(
            asset = asset,
            reportedCondition = AssetCondition.LOST,
            affectedQuantity = 3,
            loanedQuantity = 0
        )
        assertEquals(2, applied.deductedFromGood)
        assertEquals(1, applied.deductedFromMinor)
        assertEquals(0, applied.normalizedAsset.goodCount)
        assertEquals(1, applied.normalizedAsset.minorDamageCount)
        assertEquals(3, applied.normalizedAsset.lostCount)
        assertEquals(1, applied.normalizedAsset.availableStock)

        val afterLost = asset.copy(
            goodCount = applied.normalizedAsset.goodCount,
            minorDamageCount = applied.normalizedAsset.minorDamageCount,
            heavyDamageCount = applied.normalizedAsset.heavyDamageCount,
            lostCount = applied.normalizedAsset.lostCount,
            totalStock = applied.normalizedAsset.totalStock,
            availableStock = applied.normalizedAsset.availableStock
        )

        // Reject restores original split (2 Good, 1 Minor)
        val rejected = AssetDamageSyncPolicy.restoreDamage(
            asset = afterLost,
            reportedCondition = AssetCondition.LOST,
            affectedQuantity = 3,
            loanedQuantity = 0,
            restoreToOriginalSplit = true,
            priorMinorDeducted = applied.deductedFromMinor
        )
        assertEquals(2, rejected.normalizedAsset.goodCount)
        assertEquals(2, rejected.normalizedAsset.minorDamageCount)
        assertEquals(0, rejected.normalizedAsset.lostCount)
        assertEquals(4, rejected.normalizedAsset.availableStock)

        // Resolved with repair/replacement puts all 3 into Good
        val repaired = AssetDamageSyncPolicy.restoreDamage(
            asset = afterLost,
            reportedCondition = AssetCondition.LOST,
            affectedQuantity = 3,
            loanedQuantity = 0,
            restoreToOriginalSplit = false,
            priorMinorDeducted = applied.deductedFromMinor
        )
        assertEquals(3, repaired.normalizedAsset.goodCount)
        assertEquals(1, repaired.normalizedAsset.minorDamageCount)
        assertEquals(0, repaired.normalizedAsset.lostCount)
        assertEquals(4, repaired.normalizedAsset.availableStock)
    }

    @Test
    fun disposedAssetRecoveringUsableUnits_unlocksStatusAndAvailableStock_fix5() {
        val disposed = Asset(
            id = "ast-disposed",
            labId = "TKJ1",
            name = "Projector",
            totalStock = 2,
            availableStock = 0,
            goodCount = 0,
            minorDamageCount = 0,
            heavyDamageCount = 2,
            lostCount = 0,
            status = AssetStatus.DISPOSED.code
        )
        val restored = AssetDamageSyncPolicy.restoreDamage(
            asset = disposed,
            reportedCondition = AssetCondition.HEAVY_DAMAGE,
            affectedQuantity = 1,
            loanedQuantity = 0,
            restoreToOriginalSplit = false
        )
        assertEquals(1, restored.normalizedAsset.goodCount)
        assertEquals(1, restored.normalizedAsset.heavyDamageCount)
        assertEquals(1, restored.normalizedAsset.availableStock)
        assertEquals(AssetStatus.AVAILABLE.code, restored.normalizedAsset.resolvedStatus)
    }

    @Test
    fun restoreDamageAfterStockOpnameReduction_clampsAtCurrentCountWithoutNegative() {
        // Opname corrected heavyDamageCount down from 3 to 1
        val postOpname = Asset(
            id = "ast-opn",
            labId = "TKJ1",
            name = "Monitor",
            totalStock = 5,
            availableStock = 4,
            goodCount = 4,
            minorDamageCount = 0,
            heavyDamageCount = 1,
            lostCount = 0
        )
        val restored = AssetDamageSyncPolicy.restoreDamage(
            asset = postOpname,
            reportedCondition = AssetCondition.HEAVY_DAMAGE,
            affectedQuantity = 3,
            loanedQuantity = 0,
            restoreToOriginalSplit = true
        )
        assertEquals(1, restored.restoredQuantity)
        assertEquals(0, restored.normalizedAsset.heavyDamageCount)
        assertEquals(5, restored.normalizedAsset.goodCount)
        assertEquals(5, restored.normalizedAsset.availableStock)
    }

    @Test
    fun applyLoanReturnBreakdown_updatesStockAndConditionCountsAccurately() {
        // 5 total, 3 borrowed (availableStock = 2), returning 1 Good, 1 Minor, 1 Lost
        val loanedAsset = Asset(
            id = "ast-loan",
            labId = "TKJ1",
            name = "LAN Tester",
            totalStock = 5,
            availableStock = 2,
            goodCount = 5
        )
        val res = AssetDamageSyncPolicy.applyLoanReturnBreakdown(
            asset = loanedAsset,
            goodReturned = 1,
            minorReturned = 1,
            heavyReturned = 0,
            lostReturned = 1,
            otherLoanedQuantity = 0
        )
        assertEquals(2, res.usableReturned)
        assertEquals(3, res.normalizedAsset.goodCount)
        assertEquals(1, res.normalizedAsset.minorDamageCount)
        assertEquals(0, res.normalizedAsset.heavyDamageCount)
        assertEquals(1, res.normalizedAsset.lostCount)
        assertEquals(4, res.normalizedAsset.availableStock)
        assertEquals(5, res.normalizedAsset.totalStock)
    }

    @Test
    fun workstationEligibility_matchesConditionRules() {
        assertTrue(AssetDamageSyncPolicy.isWorkstationUnitEligible(AssetCondition.GOOD, AssetCondition.MINOR_DAMAGE))
        assertFalse(AssetDamageSyncPolicy.isWorkstationUnitEligible(AssetCondition.MINOR_DAMAGE, AssetCondition.MINOR_DAMAGE))
        assertTrue(AssetDamageSyncPolicy.isWorkstationUnitEligible(AssetCondition.MINOR_DAMAGE, AssetCondition.HEAVY_DAMAGE))
        assertFalse(AssetDamageSyncPolicy.isWorkstationUnitEligible(AssetCondition.HEAVY_DAMAGE, AssetCondition.LOST))
    }

    @Test
    fun applyAndRestoreMinorDamage_keepsTotalStockInvariant_t01() {
        val asset = Asset(
            id = "ast-minor",
            labId = "TKJ1",
            name = "Patch Cord Tester",
            totalStock = 6,
            availableStock = 5,
            goodCount = 5,
            minorDamageCount = 1,
            heavyDamageCount = 0,
            lostCount = 0
        )
        val applied = AssetDamageSyncPolicy.applyDamage(
            asset = asset,
            reportedCondition = AssetCondition.MINOR_DAMAGE,
            affectedQuantity = 2,
            loanedQuantity = 1
        )
        assertEquals(3, applied.normalizedAsset.goodCount)
        assertEquals(3, applied.normalizedAsset.minorDamageCount)
        assertEquals(6, applied.normalizedAsset.totalStock)
        assertEquals(5, applied.normalizedAsset.availableStock)

        val postMinor = asset.copy(
            goodCount = applied.normalizedAsset.goodCount,
            minorDamageCount = applied.normalizedAsset.minorDamageCount,
            totalStock = applied.normalizedAsset.totalStock,
            availableStock = applied.normalizedAsset.availableStock
        )

        // Both REJECTED (restoreToOriginalSplit=true) and RESOLVED repaired (restoreToOriginalSplit=false)
        // must move units back from minorDamageCount -> goodCount without inflating totalStock.
        val rejected = AssetDamageSyncPolicy.restoreDamage(
            asset = postMinor,
            reportedCondition = AssetCondition.MINOR_DAMAGE,
            affectedQuantity = 2,
            loanedQuantity = 1,
            restoreToOriginalSplit = true
        )
        assertEquals(5, rejected.normalizedAsset.goodCount)
        assertEquals(1, rejected.normalizedAsset.minorDamageCount)
        assertEquals(6, rejected.normalizedAsset.totalStock)
        assertEquals(5, rejected.normalizedAsset.availableStock)

        val repaired = AssetDamageSyncPolicy.restoreDamage(
            asset = postMinor,
            reportedCondition = AssetCondition.MINOR_DAMAGE,
            affectedQuantity = 2,
            loanedQuantity = 1,
            restoreToOriginalSplit = false
        )
        assertEquals(5, repaired.normalizedAsset.goodCount)
        assertEquals(1, repaired.normalizedAsset.minorDamageCount)
        assertEquals(6, repaired.normalizedAsset.totalStock)
        assertEquals(5, repaired.normalizedAsset.availableStock)
    }
}
