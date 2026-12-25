package com.example.data.model.shared

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Immutable
@IgnoreExtraProperties
data class Lab(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    @get:PropertyName("isSharedRoom") @field:PropertyName("isSharedRoom")
    val isSharedRoom: Boolean = false,
    val capacity: Int = 36,
    val location: String = "Gedung A Lt. 2",
    @get:PropertyName("isActive") @field:PropertyName("isActive")
    val isActive: Boolean = true,
    val picName: String = "",
    val picUserId: String = "",
    val picNip: String = "",
    val picPosition: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveMajorCode(): String =
        if (isSharedRoom || majorId.equals(SHARED_MAJOR_ID, ignoreCase = true)) SHARED_MAJOR_CODE
        else majorCode.trim().uppercase().ifBlank { SHARED_MAJOR_CODE }

    fun effectiveMajorId(): String =
        if (isSharedRoom) SHARED_MAJOR_ID
        else majorId.trim().ifBlank { SHARED_MAJOR_ID }

    companion object {
        const val SHARED_MAJOR_ID = "UMUM"
        const val SHARED_MAJOR_CODE = "UMUM"
    }
}
