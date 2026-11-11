package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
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

@IgnoreExtraProperties
data class AssetCategory(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Asset(
    @DocumentId val id: String = "",
    val labId: String = "",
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
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val assetCondition: AssetCondition
        get() = AssetCondition.fromCode(condition)

    val assetStatus: AssetStatus
        get() = AssetStatus.fromCode(status)
}
