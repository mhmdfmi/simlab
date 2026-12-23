package com.example.data.model.reporting

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ReportVerificationRecord(
    @DocumentId val id: String = "",
    val verificationCode: String = "",
    val docNo: String = "",
    val reportType: String = "", // INVENTORY | PROCUREMENT | ...
    val format: String = "", // PDF | DOCX
    val fileName: String = "",
    val fileSha256: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val title: String = "",
    val issuedByUid: String = "",
    val issuedByName: String = "",
    val issuedByRole: String = "",
    val issuedAtMs: Long = 0L,
    val signerSummary: String = "",
    val itemCount: Int = 0,
    val verificationStatus: String = STATUS_ACTIVE, // PENDING | ACTIVE | REVOKED
    val savedToDevice: Boolean = false,
    val sharedConfirmed: Boolean = false,
    val openedExternally: Boolean = false,
    val deliveryTarget: String = "",
    val deliveryConfirmedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isConfirmedActive(): Boolean {
        val status = verificationStatus.trim().uppercase()
        return status.isEmpty() || status == STATUS_ACTIVE
    }

    fun isPending(): Boolean = verificationStatus.trim().equals(STATUS_PENDING, ignoreCase = true)

    fun isRevoked(): Boolean = verificationStatus.trim().equals(STATUS_REVOKED, ignoreCase = true)

    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_REVOKED = "REVOKED"
        const val TARGET_DEVICE_STORAGE = "DEVICE_STORAGE"
    }
}
