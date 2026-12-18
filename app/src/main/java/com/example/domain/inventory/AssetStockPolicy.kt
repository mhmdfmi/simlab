package com.example.domain.inventory

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.EquipmentLoan

data class NormalizedAssetState(
    val goodCount: Int,
    val minorDamageCount: Int,
    val heavyDamageCount: Int,
    val lostCount: Int,
    val totalStock: Int,
    val usableUnits: Int,
    val nonActiveOrLostUnits: Int,
    val maxAvailableStock: Int,
    val availableStock: Int,
    val summaryCondition: String,
    val resolvedStatus: String
)

/**
 * Single Source of Truth untuk seluruh perhitungan stok, rincian kondisi unit,
 * batas stok tersedia, dan klasifikasi filter Inventaris SIMLAB.
 *
 * Aturan utama:
 * - Total Stok = Baik + Rusak Ringan + Rusak Berat + Hilang
 * - Rusak Ringan masih dapat digunakan (usable), sehingga masuk hitungan tersedia (kecuali sedang dipinjam / maintenance)
 *   dan wajib tampil di kartu/filter "Perlu Perbaikan".
 * - Rusak Berat & Hilang tidak dapat digunakan, sehingga masuk kartu/filter "Nonaktif / Hilang"
 *   dan mengurangi batas maksimum Stok Tersedia.
 * - Stok Tersedia = (Total Stok - Rusak Berat - Hilang - Dipinjam), dibatasi [0..usableUnits - borrowed].
 */
object AssetStockPolicy {

    fun goodUnits(asset: Asset): Int = asset.effectiveGoodCount()

    fun minorDamageUnits(asset: Asset): Int = asset.effectiveMinorDamageCount()

    fun heavyDamageUnits(asset: Asset): Int = asset.effectiveHeavyDamageCount()

    fun lostUnits(asset: Asset): Int = asset.effectiveLostCount()

    fun usableUnits(asset: Asset): Int =
        (goodUnits(asset) + minorDamageUnits(asset)).coerceAtMost(asset.totalStock.coerceAtLeast(0))

    fun nonActiveOrLostUnits(asset: Asset): Int =
        heavyDamageUnits(asset) + lostUnits(asset)

    fun isUnusableOnly(asset: Asset): Boolean =
        asset.totalStock > 0 && usableUnits(asset) <= 0

    fun maxAvailableStock(asset: Asset, loanedQuantity: Int = 0): Int {
        if (asset.assetStatus == AssetStatus.DISPOSED) return 0
        val usable = usableUnits(asset)
        if (usable <= 0) return 0
        return (usable - loanedQuantity.coerceAtLeast(0)).coerceAtLeast(0)
    }

    fun maxAvailableStock(asset: Asset, activeLoans: List<EquipmentLoan>): Int {
        val loaned = asset.activeLoanedQuantity(activeLoans)
        return maxAvailableStock(asset, loaned)
    }

    fun effectiveAvailableStock(asset: Asset, activeLoans: List<EquipmentLoan>? = null): Int {
        if (asset.assetStatus == AssetStatus.DISPOSED) return 0
        val usable = usableUnits(asset)
        if (usable <= 0) return 0
        return if (activeLoans != null) {
            val loaned = asset.activeLoanedQuantity(activeLoans)
            val theoreticalMax = (usable - loaned).coerceAtLeast(0)
            asset.availableStock.coerceIn(0, theoreticalMax)
        } else {
            asset.availableStock.coerceIn(0, usable)
        }
    }

    fun hasGoodUnits(asset: Asset): Boolean = goodUnits(asset) > 0

    fun needsRepairOrMinorDamage(asset: Asset): Boolean =
        minorDamageUnits(asset) > 0 || asset.assetStatus == AssetStatus.UNDER_REPAIR

    fun hasHeavyDamage(asset: Asset): Boolean =
        heavyDamageUnits(asset) > 0

    fun hasLostUnits(asset: Asset): Boolean =
        lostUnits(asset) > 0

    fun isNonActiveOrLost(asset: Asset): Boolean =
        heavyDamageUnits(asset) > 0 ||
            lostUnits(asset) > 0 ||
            asset.assetStatus == AssetStatus.DISPOSED

    fun isActuallyAvailable(asset: Asset, activeLoans: List<EquipmentLoan>? = null): Boolean =
        asset.assetStatus != AssetStatus.DISPOSED &&
            usableUnits(asset) > 0 &&
            effectiveAvailableStock(asset, activeLoans) > 0

    fun resolveSummaryCondition(
        good: Int,
        minorDamage: Int,
        heavyDamage: Int,
        lost: Int,
        fallbackCondition: String = AssetCondition.GOOD.code
    ): String {
        return when {
            good > 0 && minorDamage == 0 && heavyDamage == 0 && lost == 0 -> AssetCondition.GOOD.code
            good > 0 -> AssetCondition.GOOD.code
            minorDamage > 0 -> AssetCondition.MINOR_DAMAGE.code
            heavyDamage > 0 -> AssetCondition.HEAVY_DAMAGE.code
            lost > 0 -> AssetCondition.LOST.code
            else -> AssetCondition.fromCode(fallbackCondition).code
        }
    }

    fun resolveOperationalStatus(
        requestedStatus: String,
        totalStock: Int,
        usableUnits: Int,
        availableStock: Int,
        loanedQuantity: Int
    ): String {
        if (totalStock > 0 && usableUnits <= 0) {
            return AssetStatus.DISPOSED.code
        }
        val parsed = AssetStatus.fromCode(requestedStatus)
        if (parsed == AssetStatus.DISPOSED && usableUnits <= 0) {
            return AssetStatus.DISPOSED.code
        }
        if (parsed == AssetStatus.DISPOSED && usableUnits > 0) {
            return if (availableStock > 0) AssetStatus.AVAILABLE.code else AssetStatus.IN_USE.code
        }
        if (parsed == AssetStatus.UNDER_REPAIR && availableStock <= 0 && loanedQuantity == 0) {
            return AssetStatus.UNDER_REPAIR.code
        }
        if (loanedQuantity > 0 && availableStock == 0 && parsed != AssetStatus.UNDER_REPAIR) {
            return AssetStatus.IN_USE.code
        }
        return parsed.code
    }

    fun normalizeForSave(
        asset: Asset,
        loanedQuantity: Int = 0,
        desiredAvailableStock: Int? = null,
        strictBreakdownSum: Boolean = true
    ): NormalizedAssetState {
        require(asset.totalStock >= 0) { "Total stok tidak boleh negatif." }
        val rawSum = asset.goodCount + asset.minorDamageCount + asset.heavyDamageCount + asset.lostCount
        val good: Int
        val minor: Int
        val heavy: Int
        val lost: Int

        if (rawSum > 0) {
            require(
                asset.goodCount >= 0 &&
                    asset.minorDamageCount >= 0 &&
                    asset.heavyDamageCount >= 0 &&
                    asset.lostCount >= 0
            ) {
                "Rincian jumlah kondisi aset tidak boleh negatif."
            }
            if (strictBreakdownSum) {
                require(rawSum == asset.totalStock) {
                    "Total rincian kondisi ($rawSum unit) harus sama dengan Total Stok (${asset.totalStock} unit)."
                }
            }
            good = asset.goodCount
            minor = asset.minorDamageCount
            heavy = asset.heavyDamageCount
            lost = asset.lostCount
        } else {
            when (AssetCondition.fromCode(asset.condition)) {
                AssetCondition.GOOD -> {
                    good = asset.totalStock; minor = 0; heavy = 0; lost = 0
                }
                AssetCondition.MINOR_DAMAGE -> {
                    good = 0; minor = asset.totalStock; heavy = 0; lost = 0
                }
                AssetCondition.HEAVY_DAMAGE -> {
                    good = 0; minor = 0; heavy = asset.totalStock; lost = 0
                }
                AssetCondition.LOST -> {
                    good = 0; minor = 0; heavy = 0; lost = asset.totalStock
                }
            }
        }

        val total = if (strictBreakdownSum) asset.totalStock else (good + minor + heavy + lost)
        val usable = (good + minor).coerceAtLeast(0)
        val nonActive = (heavy + lost).coerceAtLeast(0)
        val summaryCondition = resolveSummaryCondition(good, minor, heavy, lost, asset.condition)
        val requestedStatus = when {
            usable <= 0 && total > 0 -> AssetStatus.DISPOSED.code
            AssetStatus.fromCode(asset.status) == AssetStatus.DISPOSED && usable > 0 -> AssetStatus.AVAILABLE.code
            else -> asset.status
        }
        val maxAvail = if (usable <= 0) {
            0
        } else {
            (usable - loanedQuantity.coerceAtLeast(0)).coerceAtLeast(0)
        }

        val targetAvail = desiredAvailableStock ?: asset.availableStock
        val clampedAvail = if (usable <= 0) {
            0
        } else {
            require(targetAvail in 0..maxAvail) {
                buildString {
                    append("Stok tersedia harus berada di antara 0 dan $maxAvail unit ")
                    append("(Total $total - Rusak Berat $heavy - Hilang $lost")
                    if (loanedQuantity > 0) append(" - Dipinjam $loanedQuantity")
                    append(").")
                }
            }
            targetAvail
        }

        val resolvedStatus = resolveOperationalStatus(
            requestedStatus = requestedStatus,
            totalStock = total,
            usableUnits = usable,
            availableStock = clampedAvail,
            loanedQuantity = loanedQuantity
        )

        return NormalizedAssetState(
            goodCount = good,
            minorDamageCount = minor,
            heavyDamageCount = heavy,
            lostCount = lost,
            totalStock = total,
            usableUnits = usable,
            nonActiveOrLostUnits = nonActive,
            maxAvailableStock = maxAvail,
            availableStock = clampedAvail,
            summaryCondition = summaryCondition,
            resolvedStatus = resolvedStatus
        )
    }

    fun assetIdentityKey(name: String, brand: String, model: String): String =
        listOf(name, brand, model).joinToString("|") { part ->
            part.trim().lowercase().replace(Regex("\\s+"), " ")
        }
}
