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
    val reportType: String = "", // INVENTORY | PROCUREMENT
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
    @ServerTimestamp val createdAt: Timestamp? = null
)
