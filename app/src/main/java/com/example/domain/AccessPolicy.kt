package com.example.domain

import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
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
    MANAGE_GLOBAL_ANNOUNCEMENTS
}

object AccessPolicy {

    private val STAF_HIDDEN_DESTINATIONS = setOf(
        SimlabNavDestination.ANALYTICS,
        SimlabNavDestination.STOCK_OPNAME,
        SimlabNavDestination.MAINTENANCE
    )

    fun canSee(destination: SimlabNavDestination, userProfile: UserProfile?): Boolean {
        if (userProfile == null || !userProfile.isActiveApproved) return false
        if (userProfile.isPermanentCreatorWeb) return true
        if (destination.requiresCreatorWeb) return false
        if (userProfile.userRole == UserRole.STAF_LAB && destination in STAF_HIDDEN_DESTINATIONS) {
            return false
        }
        return true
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

            AccessAction.VIEW_ANALYTICS,
            AccessAction.MANAGE_STOCK_OPNAME,
            AccessAction.MANAGE_MAINTENANCE -> {
                isCreator || (userProfile.userRole != UserRole.STAF_LAB && inLabScope)
            }

            AccessAction.VIEW_OWN_AUDIT_ONLY -> true

            AccessAction.VIEW_LAB_AUDIT,
            AccessAction.EXPORT_AUDIT_LOGS -> isCreator || userProfile.userRole != UserRole.STAF_LAB

            AccessAction.APPROVE_BOOKING,
            AccessAction.APPROVE_LOAN,
            AccessAction.APPROVE_DAMAGE_REPORT,
            AccessAction.DELETE_ASSET,
            AccessAction.DELETE_DOCUMENT -> isLabAdmin

            AccessAction.MANAGE_ASSETS -> {
                isCreator || (userProfile.userRole != UserRole.STAF_LAB && inLabScope)
            }

            AccessAction.UPLOAD_DOCUMENT -> inLabScope
        }
    }
}
