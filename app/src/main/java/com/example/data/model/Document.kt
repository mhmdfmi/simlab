package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DocumentCategory(val code: String, val displayName: String) {
    SOP("SOP", "Standar Operasional Prosedur"),
    BERITA_ACARA("BERITA_ACARA", "Berita Acara"),
    PANDUAN("PANDUAN", "Buku Panduan / Modul"),
    TATA_TERTIB("TATA_TERTIB", "Tata Tertib & Keselamatan");

    companion object {
        fun fromCode(code: String?): DocumentCategory =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SOP
    }
}

@IgnoreExtraProperties
data class LabDocument(
    @DocumentId val id: String = "",
    val labId: String = "",
    val title: String = "",
    val category: String = DocumentCategory.SOP.code,
    val description: String = "",
    val fileUrl: String = "",
    val fileSize: String = "1.2 MB",
    val uploadedBy: String = "",
    val uploadedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val documentCategory: DocumentCategory
        get() = DocumentCategory.fromCode(category)
}
