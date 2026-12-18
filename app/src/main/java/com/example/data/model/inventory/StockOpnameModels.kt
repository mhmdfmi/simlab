package com.example.data.model.inventory

import androidx.annotation.Keep
import com.example.domain.inventory.AssetStockPolicy
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class OpnameSessionStatus(val code: String, val displayName: String) {
    DRAFT("DRAFT", "Sedang Berjalan"),
    FINALIZED("FINALIZED", "Selesai & Tersinkron");

    companion object {
        fun fromCode(code: String): OpnameSessionStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DRAFT
    }
}

enum class OpnameItemCheckStatus(val code: String, val displayName: String) {
    PENDING("PENDING", "Belum Dicek"),
    MATCH("MATCH", "Sesuai"),
    ADJUSTED("ADJUSTED", "Penyesuaian");

    companion object {
        fun fromCode(code: String): OpnameItemCheckStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class StockOpnameSession(
    @DocumentId val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val title: String = "",
    val periodLabel: String = "",
    val status: String = OpnameSessionStatus.DRAFT.code,
    val notes: String = "",
    val createdBy: String = "",
    val createdByName: String = "",
    val finalizedBy: String = "",
    val finalizedByName: String = "",
    val totalItems: Int = 0,
    val checkedItems: Int = 0,
    val discrepancyItems: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val finalizedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val sessionStatus: OpnameSessionStatus
        get() = OpnameSessionStatus.fromCode(status)
}

@Keep
@IgnoreExtraProperties
data class StockOpnameItem(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val assetId: String = "",
    val assetCode: String = "",
    val assetName: String = "",
    val categoryName: String = "",
    val labId: String = "",
    val systemTotalStock: Int = 0,
    val systemGoodCount: Int = 0,
    val systemMinorCount: Int = 0,
    val systemHeavyCount: Int = 0,
    val systemLostCount: Int = 0,
    val physicalGoodCount: Int = 0,
    val physicalMinorCount: Int = 0,
    val physicalHeavyCount: Int = 0,
    val physicalLostCount: Int = 0,
    val checkStatus: String = OpnameItemCheckStatus.PENDING.code,
    val scannedViaQr: Boolean = false,
    val notes: String = "",
    val checkedByUid: String = "",
    val checkedByName: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val itemStatus: OpnameItemCheckStatus
        get() = OpnameItemCheckStatus.fromCode(checkStatus)

    val physicalTotalStock: Int
        get() = (physicalGoodCount + physicalMinorCount + physicalHeavyCount + physicalLostCount).coerceAtLeast(0)

    val physicalUsableUnits: Int
        get() = (physicalGoodCount + physicalMinorCount).coerceAtLeast(0)

    val physicalNonActiveOrLostUnits: Int
        get() = (physicalHeavyCount + physicalLostCount).coerceAtLeast(0)

    val unitDifference: Int
        get() = physicalTotalStock - systemTotalStock

    val hasAnyBreakdownDifference: Boolean
        get() = physicalTotalStock != systemTotalStock ||
            physicalGoodCount != systemGoodCount ||
            physicalMinorCount != systemMinorCount ||
            physicalHeavyCount != systemHeavyCount ||
            physicalLostCount != systemLostCount

    companion object {
        fun fromAsset(sessionId: String, asset: Asset): StockOpnameItem {
            val good = AssetStockPolicy.goodUnits(asset)
            val minor = AssetStockPolicy.minorDamageUnits(asset)
            val heavy = AssetStockPolicy.heavyDamageUnits(asset)
            val lost = AssetStockPolicy.lostUnits(asset)
            val total = (good + minor + heavy + lost).coerceAtLeast(asset.totalStock.coerceAtLeast(0))
            return StockOpnameItem(
                id = asset.id,
                sessionId = sessionId,
                assetId = asset.id,
                assetCode = asset.code,
                assetName = asset.name,
                categoryName = asset.categoryName,
                labId = asset.labId,
                systemTotalStock = total,
                systemGoodCount = good,
                systemMinorCount = minor,
                systemHeavyCount = heavy,
                systemLostCount = lost,
                physicalGoodCount = good,
                physicalMinorCount = minor,
                physicalHeavyCount = heavy,
                physicalLostCount = lost,
                checkStatus = OpnameItemCheckStatus.PENDING.code,
                scannedViaQr = false
            )
        }
    }
}
