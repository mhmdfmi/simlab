package com.example.data.model.access

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class LoginHistoryEntry(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val deviceName: String = "",
    val osVersion: String = "",
    val appVersion: String = "",
    val provider: String = "Google",
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class UserSession(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val deviceName: String = "",
    val osVersion: String = "",
    val appVersion: String = "",
    val lastActiveMs: Long = 0L,
    @get:PropertyName("isActive") @field:PropertyName("isActive") val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
