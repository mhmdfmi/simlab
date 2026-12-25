package com.example.data.model.inventory

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class AssetCondition(val code: String, val displayName: String) {
    GOOD("GOOD", "Baik"),
    MINOR_DAMAGE("MINOR_DAMAGE", "Rusak Ringan"),
    HEAVY_DAMAGE("HEAVY_DAMAGE", "Rusak Berat"),
    LOST("LOST", "Hilang");

    companion object {
        fun fromCode(code: String?): AssetCondition =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: GOOD
    }
}

enum class AssetStatus(val code: String, val displayName: String) {
    AVAILABLE("AVAILABLE", "Tersedia"),
    IN_USE("IN_USE", "Sedang Dipakai"),
    UNDER_REPAIR("UNDER_REPAIR", "Dalam Perbaikan"),
    DISPOSED("DISPOSED", "Dihapus / Afkir");

    companion object {
        fun fromCode(code: String?): AssetStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AVAILABLE
    }
}

enum class CategoryScope(val code: String) {
    INVENTORY("INVENTORY"),
    CONSUMABLE("CONSUMABLE"),
    PROCUREMENT("PROCUREMENT");

    companion object {
        fun fromCode(code: String?): CategoryScope =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: INVENTORY
    }
}

@Immutable
@IgnoreExtraProperties
data class AssetCategory(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val scope: String = CategoryScope.INVENTORY.code,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveScope(): CategoryScope = CategoryScope.fromCode(scope)
}

@Immutable
@IgnoreExtraProperties
data class Asset(
    @DocumentId val id: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val code: String = "",
    val name: String = "",
    val brand: String = "",
    val model: String = "",
    val condition: String = AssetCondition.GOOD.code,
    val status: String = AssetStatus.AVAILABLE.code,
    val totalStock: Int = 1,
    val availableStock: Int = 1,
    val goodCount: Int = 0,
    val minorDamageCount: Int = 0,
    val heavyDamageCount: Int = 0,
    val lostCount: Int = 0,
    val notes: String = "",
    @get:PropertyName("isDummyData") @field:PropertyName("isDummyData")
    val isDummyData: Boolean = false,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val assetCondition: AssetCondition
        get() = AssetCondition.fromCode(condition)

    val assetStatus: AssetStatus
        get() = AssetStatus.fromCode(status)

    fun hasDetailedConditionBreakdown(): Boolean =
        (goodCount + minorDamageCount + heavyDamageCount + lostCount) > 0

    fun effectiveGoodCount(): Int = when {
        hasDetailedConditionBreakdown() -> goodCount.coerceAtLeast(0)
        assetCondition == AssetCondition.GOOD -> totalStock.coerceAtLeast(0)
        else -> 0
    }

    fun effectiveMinorDamageCount(): Int = when {
        hasDetailedConditionBreakdown() -> minorDamageCount.coerceAtLeast(0)
        assetCondition == AssetCondition.MINOR_DAMAGE -> totalStock.coerceAtLeast(0)
        else -> 0
    }

    fun effectiveHeavyDamageCount(): Int = when {
        hasDetailedConditionBreakdown() -> heavyDamageCount.coerceAtLeast(0)
        assetCondition == AssetCondition.HEAVY_DAMAGE -> totalStock.coerceAtLeast(0)
        else -> 0
    }

    fun effectiveLostCount(): Int = when {
        hasDetailedConditionBreakdown() -> lostCount.coerceAtLeast(0)
        assetCondition == AssetCondition.LOST -> totalStock.coerceAtLeast(0)
        else -> 0
    }

    fun usableUnits(): Int =
        (effectiveGoodCount() + effectiveMinorDamageCount()).coerceAtMost(totalStock.coerceAtLeast(0))

    fun nonActiveOrLostCount(): Int =
        effectiveHeavyDamageCount() + effectiveLostCount()

    fun damagedOrLostCount(): Int =
        effectiveMinorDamageCount() + effectiveHeavyDamageCount() + effectiveLostCount()

    fun activeLoanedQuantity(activeLoans: List<EquipmentLoan>): Int {
        val activeStatuses = setOf(
            LoanStatus.BORROWED.code,
            LoanStatus.OVERDUE.code,
            LoanStatus.PARTIALLY_RETURNED.code
        )
        return activeLoans
            .asSequence()
            .filter { it.status in activeStatuses }
            .sumOf { loan ->
                loan.items.filter { item ->
                    if (item.assetId.isNotBlank()) {
                        item.assetId == id
                    } else {
                        name.isNotBlank() &&
                            loan.labId.equals(labId, ignoreCase = true) &&
                            item.assetName.equals(name, ignoreCase = true)
                    }
                }.sumOf { it.quantity.coerceAtLeast(0) }
            }
    }

    fun borrowedCount(activeLoans: List<EquipmentLoan>? = null): Int {
        if (activeLoans != null) return activeLoanedQuantity(activeLoans)
        if (status == AssetStatus.UNDER_REPAIR.code || status == AssetStatus.DISPOSED.code) return 0
        return (usableUnits() - availableStock.coerceAtLeast(0)).coerceAtLeast(0)
    }
}
