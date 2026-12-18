package com.example.domain.inventory

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.DamageSeverity

data class DamageApplyResult(
    val normalizedAsset: NormalizedAssetState,
    val deductedFromGood: Int,
    val deductedFromMinor: Int
)

data class DamageRestoreResult(
    val normalizedAsset: NormalizedAssetState,
    val restoredQuantity: Int,
    val restoredToGood: Int,
    val restoredToMinor: Int
)

data class LoanReturnBreakdownResult(
    val normalizedAsset: NormalizedAssetState,
    val usableReturned: Int,
    val heavyDeductedFromMinor: Int = 0,
    val lostDeductedFromMinor: Int = 0
)

/**
 * Single Source of Truth untuk sinkronisasi stok & rincian kondisi unit aset akibat
 * Laporan Kerusakan maupun Pengembalian Peminjaman Alat.
 */
object AssetDamageSyncPolicy {

    val reportableConditions: List<AssetCondition> = listOf(
        AssetCondition.MINOR_DAMAGE,
        AssetCondition.HEAVY_DAMAGE,
        AssetCondition.LOST
    )

    fun defaultSeverityForCondition(condition: AssetCondition): DamageSeverity = when (condition) {
        AssetCondition.MINOR_DAMAGE -> DamageSeverity.LOW
        AssetCondition.HEAVY_DAMAGE -> DamageSeverity.HIGH
        AssetCondition.LOST -> DamageSeverity.CRITICAL
        AssetCondition.GOOD -> DamageSeverity.MEDIUM
    }

    fun fallbackConditionForSeverity(severity: DamageSeverity): AssetCondition = when (severity) {
        DamageSeverity.LOW -> AssetCondition.MINOR_DAMAGE
        DamageSeverity.MEDIUM, DamageSeverity.HIGH, DamageSeverity.CRITICAL -> AssetCondition.HEAVY_DAMAGE
    }

    fun maxReportableQuantity(
        asset: Asset,
        reportedCondition: AssetCondition,
        loanedQuantity: Int = 0
    ): Int {
        val cleanLoaned = loanedQuantity.coerceAtLeast(0)
        return when (reportedCondition) {
            AssetCondition.MINOR_DAMAGE -> AssetStockPolicy.goodUnits(asset)
            AssetCondition.HEAVY_DAMAGE, AssetCondition.LOST ->
                (AssetStockPolicy.usableUnits(asset) - cleanLoaned).coerceAtLeast(0)
            AssetCondition.GOOD -> 0
        }
    }

    fun isWorkstationUnitEligible(
        unitCondition: AssetCondition,
        reportedCondition: AssetCondition
    ): Boolean = when (reportedCondition) {
        AssetCondition.MINOR_DAMAGE -> unitCondition == AssetCondition.GOOD
        AssetCondition.HEAVY_DAMAGE, AssetCondition.LOST ->
            unitCondition == AssetCondition.GOOD || unitCondition == AssetCondition.MINOR_DAMAGE
        AssetCondition.GOOD -> false
    }

    fun applyDamage(
        asset: Asset,
        reportedCondition: AssetCondition,
        affectedQuantity: Int,
        loanedQuantity: Int = 0
    ): DamageApplyResult {
        require(reportedCondition in reportableConditions) {
            "Kondisi laporan kerusakan harus Rusak Ringan, Rusak Berat, atau Hilang."
        }
        require(affectedQuantity > 0) {
            "Jumlah unit terdampak harus minimal 1."
        }
        val cleanLoaned = loanedQuantity.coerceAtLeast(0)
        val maxReportable = maxReportableQuantity(asset, reportedCondition, cleanLoaned)
        require(affectedQuantity <= maxReportable) {
            "Jumlah unit ($affectedQuantity) melebihi batas yang dapat dilaporkan ($maxReportable unit) untuk kondisi ${reportedCondition.displayName}."
        }

        val good = AssetStockPolicy.goodUnits(asset)
        val minor = AssetStockPolicy.minorDamageUnits(asset)
        val heavy = AssetStockPolicy.heavyDamageUnits(asset)
        val lost = AssetStockPolicy.lostUnits(asset)

        val deductedFromGood: Int
        val deductedFromMinor: Int
        val newGood: Int
        val newMinor: Int
        val newHeavy: Int
        val newLost: Int

        when (reportedCondition) {
            AssetCondition.MINOR_DAMAGE -> {
                deductedFromGood = affectedQuantity
                deductedFromMinor = 0
                newGood = good - deductedFromGood
                newMinor = minor + deductedFromGood
                newHeavy = heavy
                newLost = lost
            }
            AssetCondition.HEAVY_DAMAGE -> {
                deductedFromGood = minOf(good, affectedQuantity)
                deductedFromMinor = affectedQuantity - deductedFromGood
                newGood = good - deductedFromGood
                newMinor = minor - deductedFromMinor
                newHeavy = heavy + affectedQuantity
                newLost = lost
            }
            AssetCondition.LOST -> {
                deductedFromGood = minOf(good, affectedQuantity)
                deductedFromMinor = affectedQuantity - deductedFromGood
                newGood = good - deductedFromGood
                newMinor = minor - deductedFromMinor
                newHeavy = heavy
                newLost = lost + affectedQuantity
            }
            AssetCondition.GOOD -> error("Unreachable")
        }

        val newTotal = newGood + newMinor + newHeavy + newLost
        val newUsable = newGood + newMinor
        val maxAvailAfter = (newUsable - cleanLoaned).coerceAtLeast(0)
        val oldAvail = asset.availableStock.coerceAtLeast(0)
        val newAvail = if (reportedCondition == AssetCondition.MINOR_DAMAGE) {
            oldAvail.coerceIn(0, maxAvailAfter)
        } else {
            minOf(oldAvail, maxAvailAfter).coerceAtLeast(0)
        }

        val normalized = AssetStockPolicy.normalizeForSave(
            asset = asset.copy(
                goodCount = newGood,
                minorDamageCount = newMinor,
                heavyDamageCount = newHeavy,
                lostCount = newLost,
                totalStock = newTotal,
                availableStock = newAvail
            ),
            loanedQuantity = cleanLoaned,
            desiredAvailableStock = newAvail
        )
        return DamageApplyResult(
            normalizedAsset = normalized,
            deductedFromGood = deductedFromGood,
            deductedFromMinor = deductedFromMinor
        )
    }

    fun restoreDamage(
        asset: Asset,
        reportedCondition: AssetCondition,
        affectedQuantity: Int,
        loanedQuantity: Int = 0,
        restoreToOriginalSplit: Boolean = true,
        priorMinorDeducted: Int = 0
    ): DamageRestoreResult {
        val cleanLoaned = loanedQuantity.coerceAtLeast(0)
        val good = AssetStockPolicy.goodUnits(asset)
        val minor = AssetStockPolicy.minorDamageUnits(asset)
        val heavy = AssetStockPolicy.heavyDamageUnits(asset)
        val lost = AssetStockPolicy.lostUnits(asset)

        val currentInReported = when (reportedCondition) {
            AssetCondition.MINOR_DAMAGE -> minor
            AssetCondition.HEAVY_DAMAGE -> heavy
            AssetCondition.LOST -> lost
            AssetCondition.GOOD -> 0
        }
        val restorable = affectedQuantity.coerceAtLeast(0).coerceAtMost(currentInReported)
        if (restorable == 0) {
            val currentTotal = good + minor + heavy + lost
            val currentUsable = good + minor
            val maxAvail = (currentUsable - cleanLoaned).coerceAtLeast(0)
            val safeAvail = asset.availableStock.coerceIn(0, maxAvail)
            val unchanged = AssetStockPolicy.normalizeForSave(
                asset = asset.copy(
                    goodCount = good,
                    minorDamageCount = minor,
                    heavyDamageCount = heavy,
                    lostCount = lost,
                    totalStock = currentTotal,
                    availableStock = safeAvail
                ),
                loanedQuantity = cleanLoaned,
                desiredAvailableStock = safeAvail
            )
            return DamageRestoreResult(
                normalizedAsset = unchanged,
                restoredQuantity = 0,
                restoredToGood = 0,
                restoredToMinor = 0
            )
        }

        val toMinor = if (restoreToOriginalSplit &&
            (reportedCondition == AssetCondition.HEAVY_DAMAGE || reportedCondition == AssetCondition.LOST) &&
            priorMinorDeducted > 0
        ) {
            minOf(restorable, priorMinorDeducted.coerceAtLeast(0))
        } else {
            0
        }
        val toGood = restorable - toMinor

        val newGood = good + toGood
        val newMinor = if (reportedCondition == AssetCondition.MINOR_DAMAGE) {
            (minor - restorable).coerceAtLeast(0)
        } else {
            minor + toMinor
        }
        val newHeavy = if (reportedCondition == AssetCondition.HEAVY_DAMAGE) (heavy - restorable).coerceAtLeast(0) else heavy
        val newLost = if (reportedCondition == AssetCondition.LOST) (lost - restorable).coerceAtLeast(0) else lost

        val usableGain = if (reportedCondition == AssetCondition.HEAVY_DAMAGE || reportedCondition == AssetCondition.LOST) {
            restorable
        } else {
            0
        }
        val newTotal = newGood + newMinor + newHeavy + newLost
        val newUsable = newGood + newMinor
        val maxAvailAfter = (newUsable - cleanLoaned).coerceAtLeast(0)
        val newAvail = (asset.availableStock.coerceAtLeast(0) + usableGain).coerceIn(0, maxAvailAfter)

        val normalized = AssetStockPolicy.normalizeForSave(
            asset = asset.copy(
                goodCount = newGood,
                minorDamageCount = newMinor,
                heavyDamageCount = newHeavy,
                lostCount = newLost,
                totalStock = newTotal,
                availableStock = newAvail
            ),
            loanedQuantity = cleanLoaned,
            desiredAvailableStock = newAvail
        )

        return DamageRestoreResult(
            normalizedAsset = normalized,
            restoredQuantity = restorable,
            restoredToGood = toGood,
            restoredToMinor = toMinor
        )
    }

    fun applyLoanReturnBreakdown(
        asset: Asset,
        goodReturned: Int,
        minorReturned: Int,
        heavyReturned: Int,
        lostReturned: Int,
        otherLoanedQuantity: Int = 0
    ): LoanReturnBreakdownResult {
        require(goodReturned >= 0 && minorReturned >= 0 && heavyReturned >= 0 && lostReturned >= 0) {
            "Jumlah kondisi pengembalian tidak boleh negatif."
        }
        val cleanOtherLoaned = otherLoanedQuantity.coerceAtLeast(0)

        var remGood = AssetStockPolicy.goodUnits(asset)
        var remMinor = AssetStockPolicy.minorDamageUnits(asset)
        var newHeavy = AssetStockPolicy.heavyDamageUnits(asset)
        var newLost = AssetStockPolicy.lostUnits(asset)

        // Heavy damage & lost units leave usable stock (GOOD first, then MINOR_DAMAGE)
        val totalUnusableNew = heavyReturned + lostReturned
        val usableAvailableToConvert = minOf(remGood + remMinor, totalUnusableNew)
        val takeGoodForUnusable = minOf(remGood, usableAvailableToConvert)
        val takeMinorForUnusable = (usableAvailableToConvert - takeGoodForUnusable).coerceAtMost(remMinor)
        remGood -= takeGoodForUnusable
        remMinor -= takeMinorForUnusable

        // Proportionally allocate converted usable units to heavy vs lost so total never drifts
        val addedHeavy = minOf(heavyReturned, usableAvailableToConvert)
        val addedLost = minOf(lostReturned, (usableAvailableToConvert - addedHeavy).coerceAtLeast(0))
        newHeavy += addedHeavy
        newLost += addedLost

        // Track how many converted unusable units came from existing MINOR_DAMAGE pool
        // so rejecting auto-generated damage reports can restore exact split cleanly.
        val heavyDeductedFromMinor: Int
        val lostDeductedFromMinor: Int
        if (takeMinorForUnusable > 0 && (addedHeavy + addedLost) > 0) {
            val fromGoodRemaining = takeGoodForUnusable
            val heavyFromGood = minOf(addedHeavy, fromGoodRemaining)
            val heavyFromMinor = (addedHeavy - heavyFromGood).coerceAtMost(takeMinorForUnusable)
            val minorAfterHeavy = (takeMinorForUnusable - heavyFromMinor).coerceAtLeast(0)
            heavyDeductedFromMinor = heavyFromMinor
            lostDeductedFromMinor = minOf(addedLost, minorAfterHeavy)
        } else {
            heavyDeductedFromMinor = 0
            lostDeductedFromMinor = 0
        }

        // Minor damage returned shifts from GOOD -> MINOR_DAMAGE (capped by remaining GOOD)
        val shiftToMinor = minOf(remGood, minorReturned)
        remGood -= shiftToMinor
        remMinor += shiftToMinor

        val usableReturned = goodReturned + minorReturned
        val newTotal = remGood + remMinor + newHeavy + newLost
        val newUsable = remGood + remMinor
        val maxAvailAfter = (newUsable - cleanOtherLoaned).coerceAtLeast(0)
        val newAvail = (asset.availableStock.coerceAtLeast(0) + usableReturned).coerceIn(0, maxAvailAfter)

        val normalized = AssetStockPolicy.normalizeForSave(
            asset = asset.copy(
                goodCount = remGood,
                minorDamageCount = remMinor,
                heavyDamageCount = newHeavy,
                lostCount = newLost,
                totalStock = newTotal,
                availableStock = newAvail
            ),
            loanedQuantity = cleanOtherLoaned,
            desiredAvailableStock = newAvail
        )

        return LoanReturnBreakdownResult(
            normalizedAsset = normalized,
            usableReturned = usableReturned,
            heavyDeductedFromMinor = heavyDeductedFromMinor,
            lostDeductedFromMinor = lostDeductedFromMinor
        )
    }
}
