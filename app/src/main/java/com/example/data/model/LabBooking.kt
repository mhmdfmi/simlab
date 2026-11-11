package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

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

@IgnoreExtraProperties
data class LabBooking(
    @DocumentId val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val borrowerType: String = BorrowerType.TEACHER.code,
    val borrowerName: String = "",
    val borrowerClass: String = "",
    val purpose: String = "",
    val startTime: Timestamp? = null,
    val endTime: Timestamp? = null,
    val status: String = BookingStatus.PENDING.code,
    val createdBy: String = "",
    val createdByName: String = "",
    val decidedBy: String = "",
    val decidedByName: String = "",
    val rejectionReason: String = "",
    val archivedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val bookingStatus: BookingStatus
        get() = BookingStatus.fromCode(status)

    val borrowerTypeEnum: BorrowerType
        get() = BorrowerType.fromCode(borrowerType)
}
