package com.example.domain.shared

import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.ui.navigation.SimlabNavDestination

enum class AccessAction {
    VIEW_ANALYTICS,
    VIEW_OWN_AUDIT_ONLY,
    VIEW_LAB_AUDIT,
    EXPORT_AUDIT_LOGS,
    MANAGE_STOCK_OPNAME,
    MANAGE_MAINTENANCE,
    APPROVE_BOOKING,
    APPROVE_LOAN,
    APPROVE_DAMAGE_REPORT,
    MANAGE_ASSETS,
    DELETE_ASSET,
    UPLOAD_DOCUMENT,
    DELETE_DOCUMENT,
    MANAGE_CATEGORIES,
    MANAGE_USERS,
    MANAGE_SYSTEM,
    MANAGE_GLOBAL_ANNOUNCEMENTS,
    SUBMIT_PROCUREMENT,
    APPROVE_PROCUREMENT,
    SCREEN_PROCUREMENT,
    MANAGE_KBM_EXCLUSIONS
}

object AccessPolicy {

    private val OPERATOR_ROLES = setOf(
        UserRole.STAF_LAB,
        UserRole.KEPALA_LAB_TIK,
        UserRole.KAPROG,
        UserRole.CREATOR_WEB
    )

    fun canSee(destination: SimlabNavDestination, userProfile: UserProfile?): Boolean {
        if (userProfile == null || !userProfile.isActiveApproved) return false
        if (userProfile.isPermanentCreatorWeb) return true
        if (destination == SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY) {
            return userProfile.userRole in setOf(UserRole.KEPALA_LAB_TIK, UserRole.STAF_LAB)
        }
        if (destination.requiresCreatorWeb) return false
        return true
    }

    /**
     * Operator lab = siapa pun yang boleh CRUD di 9 modul operasional
     * (termasuk Opname dan Perawatan) pada lab dalam scope-nya.
     */
    fun canOperateLab(userProfile: UserProfile?, lab: Lab?): Boolean {
        if (userProfile == null || !userProfile.isActiveApproved || lab == null) return false
        if (userProfile.isPermanentCreatorWeb) return true
        return userProfile.userRole in OPERATOR_ROLES && userProfile.hasLabScope(lab)
    }

    fun canOperateLab(
        userProfile: UserProfile?,
        labId: String,
        labs: List<Lab> = emptyList()
    ): Boolean {
        if (userProfile == null || !userProfile.isActiveApproved) return false
        if (userProfile.isPermanentCreatorWeb) return true
        val clean = labId.trim()
        if (clean.isBlank() || clean.equals("ALL", true) || clean.equals("GLOBAL", true)) return false
        val matched = labs.firstOrNull { it.code.equals(clean, ignoreCase = true) }
        val inScope = if (matched != null) userProfile.hasLabScope(matched) else userProfile.hasLabScope(clean)
        return userProfile.userRole in OPERATOR_ROLES && inScope
    }

    fun withNonAdminOwnerAttribution(
        baseDetails: String,
        actor: UserProfile?,
        ownerUid: String,
        ownerName: String
    ): String {
        val cleanOwnerUid = ownerUid.trim()
        val cleanActorUid = actor?.id?.trim().orEmpty()
        if (actor == null || actor.isPermanentCreatorWeb || actor.userRole != UserRole.STAF_LAB) {
            return baseDetails
        }
        if (cleanOwnerUid.isBlank() || cleanOwnerUid == cleanActorUid) {
            return baseDetails
        }
        val actorLabel = actor.name.trim().ifBlank { actor.email.ifBlank { "Pengguna" } }
        val roleLabel = actor.role.trim().ifBlank { "staf_lab" }
        val ownerLabel = ownerName.trim().ifBlank { cleanOwnerUid }
        return "$baseDetails — dilakukan oleh $actorLabel ($roleLabel) pada rekaman milik $ownerLabel"
    }

    fun isPersonalAuditOnly(userProfile: UserProfile?): Boolean {
        return userProfile != null &&
            userProfile.isActiveApproved &&
            !userProfile.isPermanentCreatorWeb &&
            userProfile.userRole == UserRole.STAF_LAB
    }

    fun canAct(
        action: AccessAction,
        userProfile: UserProfile?,
        targetLabId: String? = null,
        labs: List<Lab> = emptyList()
    ): Boolean {
        if (userProfile == null || !userProfile.isActiveApproved) return false
        val isCreator = userProfile.isPermanentCreatorWeb
        val cleanLab = targetLabId?.trim().orEmpty()
        val hasLabTarget = cleanLab.isNotBlank()

        val inLabScope = when {
            isCreator -> true
            !hasLabTarget -> true
            cleanLab.equals("ALL", ignoreCase = true) || cleanLab.equals("GLOBAL", ignoreCase = true) -> false
            else -> {
                val matchedLab = labs.firstOrNull { it.code.equals(cleanLab, ignoreCase = true) }
                if (matchedLab != null) userProfile.hasLabScope(matchedLab) else userProfile.hasLabScope(cleanLab)
            }
        }

        val isLabAdmin = when {
            isCreator -> true
            !hasLabTarget -> userProfile.userRole in setOf(
                UserRole.KEPALA_LAB_TIK,
                UserRole.KAPROG,
                UserRole.CREATOR_WEB
            )
            cleanLab.equals("ALL", ignoreCase = true) || cleanLab.equals("GLOBAL", ignoreCase = true) -> false
            else -> {
                val matchedLab = labs.firstOrNull { it.code.equals(cleanLab, ignoreCase = true) }
                if (matchedLab != null) {
                    MultiMajorScopePolicy.canUserApproveInLab(userProfile, matchedLab)
                } else {
                    userProfile.canAdminLab(cleanLab)
                }
            }
        }

        return when (action) {
            AccessAction.MANAGE_USERS,
            AccessAction.MANAGE_CATEGORIES,
            AccessAction.MANAGE_SYSTEM,
            AccessAction.MANAGE_GLOBAL_ANNOUNCEMENTS -> isCreator

            AccessAction.VIEW_ANALYTICS -> {
                isCreator || inLabScope
            }

            AccessAction.MANAGE_STOCK_OPNAME,
            AccessAction.MANAGE_MAINTENANCE -> {
                isCreator || (userProfile.userRole in OPERATOR_ROLES && inLabScope)
            }

            AccessAction.VIEW_OWN_AUDIT_ONLY -> true

            AccessAction.VIEW_LAB_AUDIT,
            AccessAction.EXPORT_AUDIT_LOGS -> isCreator || userProfile.userRole != UserRole.STAF_LAB

            AccessAction.APPROVE_BOOKING,
            AccessAction.APPROVE_LOAN,
            AccessAction.APPROVE_DAMAGE_REPORT,
            AccessAction.DELETE_ASSET,
            AccessAction.MANAGE_ASSETS -> {
                isCreator || (userProfile.userRole in OPERATOR_ROLES && inLabScope)
            }

            AccessAction.DELETE_DOCUMENT -> isLabAdmin

            AccessAction.UPLOAD_DOCUMENT -> inLabScope

            AccessAction.SUBMIT_PROCUREMENT -> {
                isCreator || (userProfile.userRole in OPERATOR_ROLES && inLabScope)
            }

            AccessAction.APPROVE_PROCUREMENT -> {
                !isCreator && userProfile.userRole in setOf(UserRole.KEPALA_LAB_TIK, UserRole.KAPROG) && inLabScope
            }

            AccessAction.SCREEN_PROCUREMENT -> isCreator

            AccessAction.MANAGE_KBM_EXCLUSIONS -> {
                isCreator || userProfile.userRole in setOf(UserRole.KEPALA_LAB_TIK, UserRole.STAF_LAB)
            }
        }
    }
}
