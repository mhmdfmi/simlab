package com.example.data.model.reporting

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ReportSignature(
    @DocumentId val id: String = "",
    val uid: String = "",
    val name: String = "",
    val nip: String = "",
    val role: String = "",
    val signatureBase64: String = "", // PNG, maks 60 KB sebelum base64
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val allowReportUse: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
