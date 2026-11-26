package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class UserInvitation(
    @DocumentId val id: String = "",
    val email: String = "",
    val role: String = UserRole.STAF_LAB.code,
    val assignedMajorId: String = "",
    val assignedMajorCode: String = "",
    val assignedLabIds: List<String> = emptyList(),
    val positionHint: String = "",
    val status: String = STATUS_INVITED,
    val invitedByUid: String = "",
    val invitedByName: String = "",
    val inviteUrl: String = "",
    val claimedUid: String = "",
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        return expiresAtMs > 0L && nowMs > expiresAtMs && status == STATUS_INVITED
    }

    companion object {
        const val STATUS_INVITED = "INVITED"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_REVOKED = "REVOKED"
        const val STATUS_EXPIRED = "EXPIRED"
        const val INVITE_VALIDITY_MS = 7L * 24L * 60L * 60L * 1000L
    }
}

@IgnoreExtraProperties
data class AccessRequest(
    @DocumentId val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val status: String = STATUS_PENDING,
    val requestedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val decidedByUid: String = "",
    val decidedByName: String = "",
    val rejectionReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun remainingMillis(nowMs: Long = System.currentTimeMillis()): Long {
        if (expiresAtMs <= 0L) return 0L
        return (expiresAtMs - nowMs).coerceAtLeast(0L)
    }

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        return expiresAtMs > 0L && nowMs >= expiresAtMs
    }

    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_APPROVED = "APPROVED"
        const val STATUS_REJECTED = "REJECTED"
        const val STATUS_EXPIRED_DELETED = "EXPIRED_DELETED"
    }
}
