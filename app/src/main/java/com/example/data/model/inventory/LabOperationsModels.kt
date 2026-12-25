package com.example.data.model.inventory

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import com.example.data.model.access.UserProfile

@Keep
@Immutable
@IgnoreExtraProperties
data class WorkstationUnit(
    @DocumentId val id: String = "",
    val assetId: String = "",
    val assetCode: String = "",
    val assetName: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val unitLabel: String = "",
    val serialNumber: String = "",
    val specsSummary: String = "",
    val condition: String = AssetCondition.GOOD.code,
    val notes: String = "",
    val lastMaintenanceAtMs: Long = 0L,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val unitCondition: AssetCondition
        get() = AssetCondition.fromCode(condition)

    fun toCreateMap(serverCreatedAt: Any, serverUpdatedAt: Any): Map<String, Any> = linkedMapOf(
        "assetId" to assetId,
        "assetCode" to assetCode,
        "assetName" to assetName,
        "labId" to labId,
        "majorId" to majorId,
        "majorCode" to majorCode,
        "unitLabel" to unitLabel,
        "serialNumber" to serialNumber,
        "specsSummary" to specsSummary,
        "condition" to AssetCondition.fromCode(condition).code,
        "notes" to notes,
        "lastMaintenanceAtMs" to lastMaintenanceAtMs.coerceAtLeast(0L),
        "createdBy" to createdBy,
        "createdAt" to serverCreatedAt,
        "updatedAt" to serverUpdatedAt
    )
}

enum class ConsumableTxType(val code: String) {
    IN("IN"),
    OUT("OUT");

    companion object {
        fun fromCode(code: String?): ConsumableTxType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: OUT
    }
}

@Keep
@Immutable
@IgnoreExtraProperties
data class ConsumableItem(
    @DocumentId val id: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val code: String = "",
    val name: String = "",
    val category: String = "",
    val unit: String = "pcs",
    val currentStock: Int = 0,
    val minStock: Int = 5,
    val notes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val categoryId: String = ""
) {
    val isLowStock: Boolean
        get() = currentStock <= minStock

    val isOutOfStock: Boolean
        get() = currentStock <= 0

    fun toCreateMap(serverCreatedAt: Any, serverUpdatedAt: Any): Map<String, Any> = linkedMapOf(
        "labId" to labId,
        "majorId" to majorId,
        "majorCode" to majorCode,
        "code" to code,
        "name" to name,
        "categoryId" to categoryId,
        "category" to category,
        "unit" to unit,
        "currentStock" to currentStock.coerceAtLeast(0),
        "minStock" to minStock.coerceAtLeast(0),
        "notes" to notes,
        "createdBy" to createdBy,
        "createdAt" to serverCreatedAt,
        "updatedAt" to serverUpdatedAt
    )
}

@Keep
@Immutable
@IgnoreExtraProperties
data class ConsumableTransaction(
    @DocumentId val id: String = "",
    val consumableId: String = "",
    val consumableName: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val txType: String = ConsumableTxType.OUT.code,
    val quantity: Int = 0,
    val beforeStock: Int = 0,
    val afterStock: Int = 0,
    val purposeOrSource: String = "",
    val actorId: String = "",
    val actorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val typeEnum: ConsumableTxType
        get() = ConsumableTxType.fromCode(txType)

    fun toCreateMap(serverCreatedAt: Any): Map<String, Any> = linkedMapOf(
        "consumableId" to consumableId,
        "consumableName" to consumableName,
        "labId" to labId,
        "majorId" to majorId,
        "majorCode" to majorCode,
        "txType" to ConsumableTxType.fromCode(txType).code,
        "quantity" to quantity.coerceAtLeast(1),
        "beforeStock" to beforeStock.coerceAtLeast(0),
        "afterStock" to afterStock.coerceAtLeast(0),
        "purposeOrSource" to purposeOrSource,
        "actorId" to actorId,
        "actorName" to actorName,
        "createdAt" to serverCreatedAt
    )
}

enum class ShiftPeriod(val code: String) {
    MORNING("MORNING"),
    AFTERNOON("AFTERNOON"),
    EVENING("EVENING");

    companion object {
        fun fromCode(code: String?): ShiftPeriod =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: MORNING
    }
}

@Keep
@Immutable
@IgnoreExtraProperties
data class LabShiftLog(
    @DocumentId val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val dateString: String = "",
    val shiftPeriod: String = ShiftPeriod.MORNING.code,
    val powerOk: Boolean = true,
    val networkOk: Boolean = true,
    val acOk: Boolean = true,
    val cleanlinessOk: Boolean = true,
    val securityLockOk: Boolean = true,
    val summaryNotes: String = "",
    val handoverNotes: String = "",
    val createdBy: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val shiftEnum: ShiftPeriod
        get() = ShiftPeriod.fromCode(shiftPeriod)

    val allChecksPassed: Boolean
        get() = powerOk && networkOk && acOk && cleanlinessOk && securityLockOk

    val passedChecklistCount: Int
        get() = listOf(powerOk, networkOk, acOk, cleanlinessOk, securityLockOk).count { it }

    fun toCreateMap(serverCreatedAt: Any, serverUpdatedAt: Any): Map<String, Any> = linkedMapOf(
        "labId" to labId,
        "labName" to labName,
        "majorId" to majorId,
        "majorCode" to majorCode,
        "dateString" to dateString,
        "shiftPeriod" to ShiftPeriod.fromCode(shiftPeriod).code,
        "powerOk" to powerOk,
        "networkOk" to networkOk,
        "acOk" to acOk,
        "cleanlinessOk" to cleanlinessOk,
        "securityLockOk" to securityLockOk,
        "summaryNotes" to summaryNotes,
        "handoverNotes" to handoverNotes,
        "createdBy" to createdBy,
        "createdByName" to createdByName,
        "createdAt" to serverCreatedAt,
        "updatedAt" to serverUpdatedAt
    )
}

enum class AnnouncementPriority(val code: String) {
    INFO("INFO"),
    WARNING("WARNING"),
    URGENT("URGENT");

    companion object {
        fun fromCode(code: String?): AnnouncementPriority =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: INFO
    }
}

enum class AnnouncementScope(val code: String) {
    ALL("ALL"),
    MAJOR("MAJOR"),
    LAB("LAB");

    companion object {
        fun fromCode(code: String?): AnnouncementScope =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ALL
    }
}

@Keep
@IgnoreExtraProperties
data class GlobalAnnouncement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val priority: String = AnnouncementPriority.INFO.code,
    val targetScope: String = AnnouncementScope.ALL.code,
    val targetId: String = "",
    val targetLabel: String = "",
    @get:PropertyName("isPinned") @field:PropertyName("isPinned")
    val isPinned: Boolean = false,
    @get:PropertyName("isActive") @field:PropertyName("isActive")
    val isActive: Boolean = true,
    val expiresAtMs: Long = 0L,
    val createdBy: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val priorityEnum: AnnouncementPriority
        get() = AnnouncementPriority.fromCode(priority)

    val scopeEnum: AnnouncementScope
        get() = AnnouncementScope.fromCode(targetScope)

    fun isVisibleToUser(
        user: UserProfile?,
        scopedLabCodes: Set<String>,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!isActive) return false
        if (expiresAtMs > 0L && expiresAtMs < nowMs) return false
        if (user?.isPermanentCreatorWeb == true) return true
        return when (scopeEnum) {
            AnnouncementScope.ALL -> true
            AnnouncementScope.MAJOR -> {
                val userMajorId = user?.assignedMajorId.orEmpty()
                val userMajorCode = user?.assignedMajorCode.orEmpty()
                targetId.isBlank() ||
                    targetId.equals(userMajorId, ignoreCase = true) ||
                    targetId.equals(userMajorCode, ignoreCase = true)
            }
            AnnouncementScope.LAB -> {
                targetId.isBlank() || scopedLabCodes.any { it.equals(targetId, ignoreCase = true) }
            }
        }
    }

    fun toCreateMap(serverCreatedAt: Any, serverUpdatedAt: Any): Map<String, Any> = linkedMapOf(
        "title" to title,
        "message" to message,
        "priority" to AnnouncementPriority.fromCode(priority).code,
        "targetScope" to AnnouncementScope.fromCode(targetScope).code,
        "targetId" to targetId,
        "targetLabel" to targetLabel,
        "isPinned" to isPinned,
        "isActive" to isActive,
        "expiresAtMs" to expiresAtMs.coerceAtLeast(0L),
        "createdBy" to createdBy,
        "createdByName" to createdByName,
        "createdAt" to serverCreatedAt,
        "updatedAt" to serverUpdatedAt
    )
}
