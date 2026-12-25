package com.example.data.model.inventory

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class DamageSeverity(val code: String, val displayName: String) {
    LOW("LOW", "Ringan"),
    MEDIUM("MEDIUM", "Sedang"),
    HIGH("HIGH", "Berat"),
    CRITICAL("CRITICAL", "Kritis / Bahaya");

    companion object {
        fun fromCode(code: String?): DamageSeverity =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: MEDIUM
    }
}

enum class DamageReportStatus(val code: String, val displayName: String) {
    PENDING("PENDING", "Menunggu"),
    VERIFIED("VERIFIED", "Diverifikasi"),
    IN_REPAIR("IN_REPAIR", "Dalam Perbaikan"),
    RESOLVED("RESOLVED", "Selesai"),
    REJECTED("REJECTED", "Ditolak");

    companion object {
        fun fromCode(code: String?): DamageReportStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PENDING
    }
}

@Immutable
@IgnoreExtraProperties
data class DamageReport(
    @DocumentId val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val assetId: String = "",
    val assetName: String = "",
    val reporterName: String = "",
    val description: String = "",
    val severity: String = DamageSeverity.MEDIUM.code,
    val status: String = DamageReportStatus.PENDING.code,
    val reportedBy: String = "",
    val actionTaken: String = "",
    val reportedCondition: String = "",
    val affectedQuantity: Int = 1,
    val targetUnitLabels: List<String> = emptyList(),
    val priorUnitConditions: Map<String, String> = emptyMap(),
    val priorMinorDeducted: Int = 0,
    val stockSyncState: String = "",
    val sourceLoanId: String = "",
    @get:PropertyName("isDummyData") @field:PropertyName("isDummyData")
    val isDummyData: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val damageSeverity: DamageSeverity
        get() = DamageSeverity.fromCode(severity)

    val reportStatus: DamageReportStatus
        get() = DamageReportStatus.fromCode(status)

    val effectiveReportedCondition: AssetCondition?
        get() = reportedCondition.trim().takeIf { it.isNotBlank() }?.let { AssetCondition.fromCode(it) }

    val hasAutomaticStockSync: Boolean
        get() = reportedCondition.isNotBlank() && assetId.isNotBlank()

    companion object {
        const val SYNC_NONE = "NONE"
        const val SYNC_APPLIED = "APPLIED"
        const val SYNC_RESTORED = "RESTORED"
        const val SYNC_KEPT_DAMAGED = "KEPT_DAMAGED"
    }
}

@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
