package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val code: String, val displayName: String, val shortName: String) {
    CREATOR_WEB("creator_web", "Creator Web (Super Admin)", "Creator Web"),
    KAPROG("kaprog", "Kaprog (Kepala Program TKJ)", "Kaprog"),
    KEPALA_LAB_TIK("kepala_lab_tik", "Kepala Lab TIK & TKJ 2", "Kepala Lab"),
    STAF_LAB("staf_lab", "Staf Laboratorium", "Staf Lab");

    companion object {
        fun fromCode(code: String?): UserRole {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: STAF_LAB
        }
    }
}

@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val email: String = "",
    val name: String = "",
    val role: String = UserRole.STAF_LAB.code,
    val assignedLabIds: List<String> = emptyList(),
    val phone: String = "",
    val position: String = "",
    val banned: Boolean = false,
    val isSystemOwner: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val userRole: UserRole
        get() = UserRole.fromCode(role)

    fun hasLabScope(labId: String): Boolean {
        if (userRole == UserRole.CREATOR_WEB || userRole == UserRole.KAPROG) return true
        return assignedLabIds.contains(labId)
    }

    val canManageRooms: Boolean
        get() = userRole == UserRole.CREATOR_WEB

    val canManageUsers: Boolean
        get() = userRole == UserRole.CREATOR_WEB
}
