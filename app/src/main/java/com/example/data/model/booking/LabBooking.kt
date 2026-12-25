package com.example.data.model.booking

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import com.example.data.model.shared.Lab

enum class BorrowerType(val code: String, val displayName: String) {
    TEACHER("TEACHER", "Guru"),
    STUDENT("STUDENT", "Siswa");

    companion object {
        fun fromCode(code: String?): BorrowerType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: TEACHER
    }
}

enum class BookingStatus(val code: String, val displayName: String) {
    PENDING("PENDING", "Menunggu"),
    APPROVED("APPROVED", "Disetujui / Aktif"),
    REJECTED("REJECTED", "Ditolak"),
    COMPLETED("COMPLETED", "Selesai"),
    CANCELLED("CANCELLED", "Dibatalkan");

    companion object {
        fun fromCode(code: String?): BookingStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PENDING
    }
}

@Immutable
@IgnoreExtraProperties
data class LabBooking(
    @DocumentId val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val scopeType: String = SCOPE_LAB, // "LAB", "MAJOR_ALL", "SHARED_GLOBAL"
    val borrowerType: String = BorrowerType.TEACHER.code,
    val borrowerName: String = "",
    val borrowerClass: String = "",
    val purpose: String = "",
    val bookingType: String = "REGULAR", // "KBM_TETAP" or "REGULAR"
    val dayOfWeek: String = "",
    val dateString: String = "",
    val lessonHour: String = "",
    val subjectName: String = "",
    val teacherName: String = "",
    @get:PropertyName("isRecurringKBM") @field:PropertyName("isRecurringKBM")
    val isRecurringKBM: Boolean = false,
    @get:PropertyName("isFullDay") @field:PropertyName("isFullDay")
    val isFullDay: Boolean = false,
    val overrideKbm: Boolean = false,
    val transitionMinutes: Int = 0,
    val applyToAllLabs: Boolean = false,
    @get:PropertyName("isDummyData") @field:PropertyName("isDummyData")
    val isDummyData: Boolean = false,
    val startTime: Timestamp? = null,
    val endTime: Timestamp? = null,
    val status: String = BookingStatus.PENDING.code,
    val createdBy: String = "",
    val createdByName: String = "",
    val decidedBy: String = "",
    val decidedByName: String = "",
    val rejectionReason: String = "",
    val proofPhotoBase64: String = "",
    val proofPhotoCapturedAt: String = "",
    val archivedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val bookingStatus: BookingStatus
        get() = BookingStatus.fromCode(status)

    val borrowerTypeEnum: BorrowerType
        get() = BorrowerType.fromCode(borrowerType)

    fun isKbmSchedule(): Boolean =
        isRecurringKBM || bookingType.equals("KBM_TETAP", ignoreCase = true)

    fun effectiveScopeType(): String = when {
        scopeType.isNotBlank() -> scopeType
        labId == "ALL" && majorId.isNotBlank() && majorId != Lab.SHARED_MAJOR_ID -> SCOPE_MAJOR_ALL
        labId == "ALL" -> SCOPE_SHARED_GLOBAL
        else -> SCOPE_LAB
    }

    companion object {
        const val SCOPE_LAB = "LAB"
        const val SCOPE_MAJOR_ALL = "MAJOR_ALL"
        const val SCOPE_SHARED_GLOBAL = "SHARED_GLOBAL"
    }
}
