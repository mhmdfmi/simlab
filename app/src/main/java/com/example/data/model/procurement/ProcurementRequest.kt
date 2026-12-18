package com.example.data.model.procurement

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProcurementItemType(val code: String) {
    EQUIPMENT("EQUIPMENT"),
    SUPPLY("SUPPLY");

    companion object {
        fun fromCode(code: String?): ProcurementItemType =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: EQUIPMENT
    }
}

enum class ProcurementPriority(val code: String) {
    LOW("LOW"),
    NORMAL("NORMAL"),
    HIGH("HIGH"),
    URGENT("URGENT");

    companion object {
        fun fromCode(code: String?): ProcurementPriority =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: NORMAL
    }
}

enum class ProcurementStatus(val code: String) {
    DRAFT("DRAFT"),
    SUBMITTED("SUBMITTED"),
    REVISION_REQUESTED("REVISION_REQUESTED"),
    REJECTED("REJECTED"),
    CANCELLED("CANCELLED"),
    APPROVED("APPROVED"),
    SCREENED("SCREENED");

    companion object {
        fun fromCode(code: String?): ProcurementStatus =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: DRAFT
    }
}

enum class ProcurementStageState(val code: String) {
    PENDING("PENDING"),
    APPROVED("APPROVED"),
    REJECTED("REJECTED"),
    REVISION("REVISION"),
    SKIPPED("SKIPPED"),
    AUTO_PASSED_24H("AUTO_PASSED_24H");

    companion object {
        fun fromCode(code: String?): ProcurementStageState =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: PENDING
    }
}

enum class ProcurementDecision(val code: String) {
    ACCEPTED("ACCEPTED"),
    REJECTED("REJECTED");

    companion object {
        fun fromCode(code: String?): ProcurementDecision? =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) }
    }
}

enum class ProcurementApprovalMode(val code: String) {
    REQUIRED_BOTH("REQUIRED_BOTH"),
    EITHER_ONE("EITHER_ONE"),
    NONE("NONE");

    companion object {
        fun fromCode(code: String?): ProcurementApprovalMode =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: REQUIRED_BOTH
    }
}

data class ProcurementItem(
    val name: String = "",
    val itemType: String = ProcurementItemType.EQUIPMENT.code,
    val category: String = "",
    val quantity: Int = 1,
    val unit: String = "unit",
    val estUnitPrice: Long = 0L,
    val specification: String = "",
    val storeLocation: String = "",
    val notes: String = "",
    val categoryId: String = ""
) {
    @get:Exclude
    val subtotalEstimate: Long
        get() = estUnitPrice.coerceAtLeast(0L) * quantity.coerceAtLeast(0).toLong()

    @get:Exclude
    val itemTypeEnum: ProcurementItemType
        get() = ProcurementItemType.fromCode(itemType)
}

data class ProcurementStage(
    val state: String = ProcurementStageState.PENDING.code,
    val byUid: String = "",
    val byName: String = "",
    val byRole: String = "",
    val at: Timestamp? = null,
    val note: String = "",
    val byNip: String = "",
    val byPosition: String = ""
) {
    @get:Exclude
    val stageState: ProcurementStageState
        get() = ProcurementStageState.fromCode(state)
}

data class ProcurementItemDecision(
    val decision: String = "",
    val note: String = ""
)

data class ProcurementTimelineEntry(
    val action: String = "",
    val byUid: String = "",
    val byName: String = "",
    val byRole: String = "",
    val at: Timestamp? = null,
    val note: String = ""
)

@IgnoreExtraProperties
data class ProcurementRequest(
    @DocumentId val id: String = "",
    val requestNo: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val title: String = "",
    val reason: String = "",
    val priority: String = ProcurementPriority.NORMAL.code,
    val neededBy: Timestamp? = null,
    val items: List<ProcurementItem> = emptyList(),
    val status: String = ProcurementStatus.DRAFT.code,
    val approvalMode: String = ProcurementApprovalMode.REQUIRED_BOTH.code,
    val approvals: Map<String, ProcurementStage> = mapOf(
        "kepalaLab" to ProcurementStage(),
        "kaprog" to ProcurementStage()
    ),
    val itemDecisions: Map<String, ProcurementItemDecision> = emptyMap(),
    val creatorReview: ProcurementStage = ProcurementStage(state = ""),
    val timeline: List<ProcurementTimelineEntry> = emptyList(),
    val revisionCount: Int = 0,
    val createdBy: String = "",
    val createdByName: String = "",
    val createdByRole: String = "",
    val submittedAt: Timestamp? = null,
    val approvedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val createdByNip: String = "",
    val createdByPosition: String = ""
) {
    @get:Exclude
    val statusEnum: ProcurementStatus
        get() = ProcurementStatus.fromCode(status)

    @get:Exclude
    val approvalModeEnum: ProcurementApprovalMode
        get() = ProcurementApprovalMode.fromCode(approvalMode)

    @get:Exclude
    val priorityEnum: ProcurementPriority
        get() = ProcurementPriority.fromCode(priority)

    @get:Exclude
    val totalEstimatedCost: Long
        get() = items.sumOf { it.subtotalEstimate }
}
