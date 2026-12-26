package com.example.data.model.access

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import com.example.data.model.shared.Lab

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
data class AddressDetail(
    val provinceId: String = "",
    val provinceName: String = "",
    val regencyId: String = "",
    val regencyName: String = "",
    val districtId: String = "",
    val districtName: String = "",
    val villageId: String = "",
    val villageName: String = "",
    val postalCode: String = "",
    val street: String = "",
    val houseNumber: String = "",
    val rt: String = "",
    val rw: String = "",
    val notes: String = ""
) {
    val hasAnyContent: Boolean
        get() = listOf(
            provinceId, provinceName, regencyId, regencyName,
            districtId, districtName, villageId, villageName,
            postalCode, street, houseNumber, rt, rw, notes
        ).any { it.isNotBlank() }

    val isComplete: Boolean
        get() = provinceId.isNotBlank() &&
            provinceName.isNotBlank() &&
            regencyId.isNotBlank() &&
            regencyName.isNotBlank() &&
            districtId.isNotBlank() &&
            districtName.isNotBlank() &&
            villageId.isNotBlank() &&
            villageName.isNotBlank() &&
            postalCode.trim().matches(Regex("^[0-9]{5}$")) &&
            street.trim().length >= 2 &&
            rt.trim().matches(Regex("^[0-9]{1,3}$")) &&
            rw.trim().matches(Regex("^[0-9]{1,3}$"))

    fun toFormattedAddress(maxLength: Int = 400): String {
        val cleanStreet = street.trim()
        val cleanHouse = houseNumber.trim()
        val streetPart = when {
            cleanStreet.isNotBlank() && cleanHouse.isNotBlank() -> "$cleanStreet No. $cleanHouse"
            cleanStreet.isNotBlank() -> cleanStreet
            else -> ""
        }
        val rtClean = rt.trim().filter { it.isDigit() }.take(3).let { if (it.isNotEmpty()) it.padStart(3, '0') else "" }
        val rwClean = rw.trim().filter { it.isDigit() }.take(3).let { if (it.isNotEmpty()) it.padStart(3, '0') else "" }
        val rtRwPart = if (rtClean.isNotEmpty() || rwClean.isNotEmpty()) {
            "RT ${rtClean.ifEmpty { "-" }}/RW ${rwClean.ifEmpty { "-" }}"
        } else {
            ""
        }
        val provPostalPart = listOf(provinceName.trim(), postalCode.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val parts = listOf(
            streetPart,
            rtRwPart,
            villageName.trim().takeIf { it.isNotBlank() }?.let { "Kel. $it" }.orEmpty(),
            districtName.trim().takeIf { it.isNotBlank() }?.let { "Kec. $it" }.orEmpty(),
            regencyName.trim(),
            provPostalPart
        ).filter { it.isNotBlank() }
        var formatted = parts.joinToString(", ")
        val cleanNotes = notes.trim()
        if (cleanNotes.isNotBlank()) {
            formatted += " (Patokan: $cleanNotes)"
        }
        return formatted.take(maxLength)
    }

    fun toFirestoreMap(): Map<String, String> = mapOf(
        "provinceId" to provinceId.trim(),
        "provinceName" to provinceName.trim(),
        "regencyId" to regencyId.trim(),
        "regencyName" to regencyName.trim(),
        "districtId" to districtId.trim(),
        "districtName" to districtName.trim(),
        "villageId" to villageId.trim(),
        "villageName" to villageName.trim(),
        "postalCode" to postalCode.trim(),
        "street" to street.trim(),
        "houseNumber" to houseNumber.trim(),
        "rt" to rt.trim().let { if (it.isNotEmpty()) it.padStart(3, '0') else "" },
        "rw" to rw.trim().let { if (it.isNotEmpty()) it.padStart(3, '0') else "" },
        "notes" to notes.trim()
    )
}

@Immutable
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val email: String = "",
    val name: String = "",
    val role: String = UserRole.STAF_LAB.code,
    val status: String = "",
    val inviteId: String = "",
    val approvedBy: String = "",
    val requestedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val assignedMajorId: String = "",
    val assignedMajorCode: String = "",
    val assignedLabIds: List<String> = emptyList(),
    val phone: String = "",
    val position: String = "",
    val nipNim: String = "",
    val username: String = "",
    val address: String = "",
    val addressDetail: AddressDetail? = null,
    val avatarBase64: String = "",
    val banned: Boolean = false,
    @get:PropertyName("isSystemOwner") @field:PropertyName("isSystemOwner") val isSystemOwner: Boolean = false,
    val lastLoginAtMs: Long = 0L,
    val lastLoginDevice: String = "",
    val legalAcceptedVersion: Int = 0,
    val acceptedTermsVersion: String = "",
    val acceptedPrivacyVersion: String = "",
    val legalAcceptedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val hasSysadminClaim: Boolean = false,
    @get:Exclude val isAuthTokenVerified: Boolean = false,
    @get:Exclude val authTokenEmail: String = "",
    @get:Exclude val isAuthEmailVerified: Boolean = false
) {
    val userRole: UserRole
        get() = UserRole.fromCode(role)

    fun hasAcceptedCurrentLegal(
        requiredVersion: Int = com.example.domain.legal.SimlabLegalPolicies.CURRENT_LEGAL_VERSION
    ): Boolean = legalAcceptedVersion >= requiredVersion &&
        acceptedTermsVersion.isNotBlank() &&
        acceptedPrivacyVersion.isNotBlank()

    /**
     * Selaras dengan `isPermanentCreatorEmail()` pada firestore.rules:
     * saat token Firebase Auth sudah diverifikasi/dibaca (`isAuthTokenVerified == true`),
     * status Creator Permanen HANYA ditentukan oleh `email_verified == true` dan email token resmi
     * (tidak mempercayai field `email` dokumen Firestore atau flag lokal `hasSysadminClaim` saja).
     */
    val isPermanentCreatorWeb: Boolean
        get() = if (isAuthTokenVerified) {
            isAuthEmailVerified && isPermanentCreatorEmailAddress(authTokenEmail)
        } else {
            hasSysadminClaim || isPermanentCreatorEmailAddress(email)
        }

    val hasVerifiedGlobalCreatorToken: Boolean
        get() = !banned &&
            isActiveApproved &&
            isAuthTokenVerified &&
            isAuthEmailVerified &&
            isPermanentCreatorEmailAddress(authTokenEmail)

    val effectiveStatus: String
        get() = when {
            banned -> STATUS_BANNED
            isPermanentCreatorWeb -> STATUS_ACTIVE
            status.isNotBlank() -> status.trim().uppercase()
            role.equals(ROLE_PENDING, ignoreCase = true) -> STATUS_PENDING_APPROVAL
            assignedMajorId.isNotBlank() || assignedLabIds.isNotEmpty() -> STATUS_ACTIVE
            else -> STATUS_PENDING_APPROVAL
        }

    val isActiveApproved: Boolean
        get() = !banned && (isPermanentCreatorWeb || effectiveStatus == STATUS_ACTIVE)

    val isPendingApproval: Boolean
        get() = !banned && !isPermanentCreatorWeb && effectiveStatus == STATUS_PENDING_APPROVAL

    val isRejected: Boolean
        get() = !banned && !isPermanentCreatorWeb && effectiveStatus == STATUS_REJECTED

    val isCreatorWeb: Boolean
        get() = isActiveApproved && (userRole == UserRole.CREATOR_WEB || isSystemOwner || isPermanentCreatorWeb)

    val hasGlobalLabAccess: Boolean
        get() = isActiveApproved && isPermanentCreatorWeb

    val isProgramAdmin: Boolean
        get() = isActiveApproved && (isCreatorWeb || userRole == UserRole.KAPROG)

    fun effectiveRoleShortLabel(): String {
        return if (isPendingApproval) "Menunggu ACC" else userRole.shortName
    }

    fun effectiveMajorLabel(): String {
        if (isPermanentCreatorWeb) return "Lintas Jurusan (Global)"
        val code = assignedMajorCode.trim().uppercase()
        return if (code.isNotBlank()) code else "Belum Diatur"
    }

    fun hasLabScope(lab: Lab): Boolean {
        if (!isActiveApproved) return false
        if (isPermanentCreatorWeb) return true
        val assigned = assignedLabIds.any { it.equals(lab.code, ignoreCase = true) }
        if (!assigned) return false
        return assignedMajorId.isBlank() ||
            lab.isSharedRoom ||
            lab.majorId == assignedMajorId ||
            (assignedMajorCode.isNotBlank() && lab.majorCode.equals(assignedMajorCode, ignoreCase = true))
    }

    fun canAdminLab(lab: Lab): Boolean {
        if (!isActiveApproved) return false
        if (isPermanentCreatorWeb) return true
        return (isCreatorWeb || userRole == UserRole.KAPROG || userRole == UserRole.KEPALA_LAB_TIK) &&
            hasLabScope(lab)
    }

    fun hasLabScope(labId: String): Boolean {
        if (!isActiveApproved) return false
        if (hasGlobalLabAccess) return true
        val cleanLab = labId.trim()
        if (cleanLab.isBlank() || cleanLab.equals("ALL", ignoreCase = true) || cleanLab.equals("GLOBAL", ignoreCase = true)) {
            return false
        }
        return assignedLabIds.any { it.equals(cleanLab, ignoreCase = true) }
    }

    fun canAdminLab(labId: String): Boolean {
        if (!isActiveApproved) return false
        if (hasGlobalLabAccess) return true
        val cleanLab = labId.trim()
        if (cleanLab.isBlank() || cleanLab.equals("ALL", ignoreCase = true) || cleanLab.equals("GLOBAL", ignoreCase = true)) {
            return false
        }
        return (isCreatorWeb || userRole == UserRole.KEPALA_LAB_TIK || userRole == UserRole.KAPROG) &&
            assignedLabIds.any { it.equals(cleanLab, ignoreCase = true) }
    }

    val canManageRooms: Boolean
        get() = isActiveApproved && isPermanentCreatorWeb

    val canManageUsers: Boolean
        get() = isActiveApproved && isPermanentCreatorWeb

    val canManageCategories: Boolean
        get() = isActiveApproved && isPermanentCreatorWeb

    val canManageDocumentSettings: Boolean
        get() = isActiveApproved && isPermanentCreatorWeb

    val canManageSystemSettings: Boolean
        get() = isActiveApproved && isPermanentCreatorWeb

    val canManageAcademicMaster: Boolean
        get() = isActiveApproved && isPermanentCreatorWeb

    val canClearDummyData: Boolean
        get() = isActiveApproved && isPermanentCreatorWeb

    companion object {
        val PERMANENT_CREATOR_EMAILS = setOf(
            "muhamadfahmi3240@gmail.com",
            "who.am.i1636@gmail.com"
        )

        fun isPermanentCreatorEmailAddress(email: String?): Boolean {
            val normalized = email?.trim()?.lowercase().orEmpty()
            return normalized in PERMANENT_CREATOR_EMAILS
        }

        const val ROLE_PENDING = "pending"
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_PENDING_APPROVAL = "PENDING_APPROVAL"
        const val STATUS_REJECTED = "REJECTED"
        const val STATUS_BANNED = "BANNED"
        const val APPROVAL_WINDOW_MS = 24L * 60L * 60L * 1000L
    }
}
