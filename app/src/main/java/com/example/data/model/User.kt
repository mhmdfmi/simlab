package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val code: String, val displayName: String, val shortName: String) {
    CREATOR_WEB("creator_web", "Creator Web (Super Admin)", "Creator Web"),
    KAPROG("kaprog", "Kaprog (Kepala Program Jurusan)", "Kaprog"),
    KEPALA_LAB_TIK("kepala_lab_tik", "Kepala Lab", "Kepala Lab"),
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
    val assignedMajorId: String = "",
    val assignedMajorCode: String = "",
    val assignedLabIds: List<String> = emptyList(),
    val phone: String = "",
    val position: String = "",
    val nipNim: String = "",
    val username: String = "",
    val address: String = "",
    val avatarBase64: String = "",
    val banned: Boolean = false,
    @get:PropertyName("isSystemOwner") @field:PropertyName("isSystemOwner") val isSystemOwner: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val userRole: UserRole
        get() = UserRole.fromCode(role)

    val isPermanentCreatorWeb: Boolean
        get() = email.equals("muhamadfahmi3240@gmail.com", ignoreCase = true) ||
            email.equals("who.am.i1636@gmail.com", ignoreCase = true)

    val isCreatorWeb: Boolean
        get() = userRole == UserRole.CREATOR_WEB || isSystemOwner || isPermanentCreatorWeb

    val hasGlobalLabAccess: Boolean
        get() = !banned && isPermanentCreatorWeb

    val isProgramAdmin: Boolean
        get() = !banned && (isCreatorWeb || userRole == UserRole.KAPROG)

    fun effectiveMajorLabel(): String {
        if (isPermanentCreatorWeb) return "Lintas Jurusan (Global)"
        val code = assignedMajorCode.trim().uppercase()
        return if (code.isNotBlank()) code else "Belum Diatur"
    }

    fun hasLabScope(lab: Lab): Boolean {
        if (banned) return false
        if (isPermanentCreatorWeb) return true
        if (userRole == UserRole.KAPROG) {
            return if (assignedMajorId.isNotBlank()) {
                lab.isSharedRoom || lab.majorId == assignedMajorId ||
                    (assignedMajorCode.isNotBlank() && lab.majorCode.equals(assignedMajorCode, ignoreCase = true))
            } else {
                assignedLabIds.any { it.equals(lab.code, ignoreCase = true) }
            }
        }
        val assigned = assignedLabIds.any { it.equals(lab.code, ignoreCase = true) }
        if (!assigned) return false
        return assignedMajorId.isBlank() ||
            lab.isSharedRoom ||
            lab.majorId == assignedMajorId ||
            (assignedMajorCode.isNotBlank() && lab.majorCode.equals(assignedMajorCode, ignoreCase = true))
    }

    fun canAdminLab(lab: Lab): Boolean {
        if (banned) return false
        if (isPermanentCreatorWeb) return true
        if (userRole == UserRole.KAPROG) {
            return hasLabScope(lab) && (
                assignedMajorId.isBlank() ||
                    lab.majorId == assignedMajorId ||
                    lab.isSharedRoom ||
                    (assignedMajorCode.isNotBlank() && lab.majorCode.equals(assignedMajorCode, ignoreCase = true))
                )
        }
        return (isCreatorWeb || userRole == UserRole.KEPALA_LAB_TIK) && hasLabScope(lab)
    }

    fun hasLabScope(labId: String): Boolean {
        if (banned) return false
        if (hasGlobalLabAccess) return true
        return assignedLabIds.any { it.equals(labId, ignoreCase = true) }
    }

    fun canAdminLab(labId: String): Boolean {
        if (banned) return false
        if (hasGlobalLabAccess) return true
        if (userRole == UserRole.KAPROG && assignedMajorId.isBlank()) {
            return assignedLabIds.any { it.equals(labId, ignoreCase = true) }
        }
        return (isCreatorWeb || userRole == UserRole.KEPALA_LAB_TIK || userRole == UserRole.KAPROG) &&
            assignedLabIds.any { it.equals(labId, ignoreCase = true) }
    }

    val canManageRooms: Boolean
        get() = !banned && isPermanentCreatorWeb

    val canManageUsers: Boolean
        get() = !banned && isPermanentCreatorWeb

    val canManageCategories: Boolean
        get() = !banned && isPermanentCreatorWeb

    val canManageDocumentSettings: Boolean
        get() = !banned && isPermanentCreatorWeb

    val canManageSystemSettings: Boolean
        get() = !banned && isPermanentCreatorWeb

    val canManageAcademicMaster: Boolean
        get() = !banned && isPermanentCreatorWeb

    val canClearDummyData: Boolean
        get() = !banned && isPermanentCreatorWeb
}
