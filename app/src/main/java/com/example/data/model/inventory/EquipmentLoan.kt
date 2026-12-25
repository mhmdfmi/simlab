package com.example.data.model.inventory

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import com.example.data.model.booking.BorrowerType

enum class LoanStatus(val code: String, val displayName: String) {
    BORROWED("BORROWED", "Dipinjam"),
    RETURNED("RETURNED", "Dikembalikan"),
    OVERDUE("OVERDUE", "Terlambat"),
    PARTIALLY_RETURNED("PARTIALLY_RETURNED", "Sebagian Kembali");

    companion object {
        fun fromCode(code: String?): LoanStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: BORROWED
    }
}

@Immutable
data class LoanItem(
    val assetId: String = "",
    val assetName: String = "",
    val quantity: Int = 1,
    val conditionOut: String = "GOOD",
    val conditionIn: String = "GOOD"
)

@Immutable
@IgnoreExtraProperties
data class EquipmentLoan(
    @DocumentId val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val borrowerType: String = BorrowerType.STUDENT.code,
    val borrowerName: String = "",
    val borrowerClass: String = "",
    val loanDate: Timestamp? = null,
    val dueDate: Timestamp? = null,
    val returnedAt: Timestamp? = null,
    val status: String = LoanStatus.BORROWED.code,
    val items: List<LoanItem> = emptyList(),
    val notes: String = "",
    @get:PropertyName("isDummyData") @field:PropertyName("isDummyData")
    val isDummyData: Boolean = false,
    val createdBy: String = "",
    val createdByName: String = "",
    val approvedBy: String = "",
    val approvedByName: String = "",
    val proofPhotoBase64: String = "",
    val proofPhotoCapturedAt: String = "",
    val archivedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val loanStatus: LoanStatus
        get() = LoanStatus.fromCode(status)

    val borrowerTypeEnum: BorrowerType
        get() = BorrowerType.fromCode(borrowerType)
}
