package com.example.data.model.booking

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import com.example.data.model.shared.Lab

/**
 * Date-range rule marking days when fixed KBM schedules are suspended
 * (e.g. school events, report card day, exams, or holidays where school is open
 * but no regular KBM runs). Excluded KBM sessions are not recorded in schedule
 * or semester reports while preserving the master KBM schedules.
 */
@IgnoreExtraProperties
data class KbmExclusion(
    @DocumentId val id: String = "",
    val title: String = "",
    val reason: String = "",
    val scopeType: String = "",
    val labId: String = "ALL",
    val labName: String = "",
    val majorId: String = Lab.SHARED_MAJOR_ID,
    val majorCode: String = Lab.SHARED_MAJOR_CODE,
    val startDateIso: String = "",
    val endDateIso: String = "",
    @get:PropertyName("isActive") @field:PropertyName("isActive")
    val isActive: Boolean = true,
    val createdBy: String = "",
    val createdByName: String = "",
    val createdRole: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedScopeType(): String {
        val clean = scopeType.trim().uppercase()
        if (clean == SCOPE_SCHOOL || clean == SCOPE_MAJOR || clean == SCOPE_LAB) return clean
        if (isAllLabs()) {
            val cleanMajor = majorId.trim().uppercase()
            return if (cleanMajor.isNotBlank() && cleanMajor != Lab.SHARED_MAJOR_ID && cleanMajor != "ALL") {
                SCOPE_MAJOR
            } else {
                SCOPE_SCHOOL
            }
        }
        return SCOPE_LAB
    }

    fun isSchoolWide(): Boolean = resolvedScopeType() == SCOPE_SCHOOL

    fun isMajorWide(): Boolean = resolvedScopeType() == SCOPE_MAJOR

    fun isAllLabs(): Boolean = labId.isBlank() || labId.equals("ALL", ignoreCase = true)

    fun coversDate(isoDate: String): Boolean {
        val target = isoDate.trim()
        if (!isActive || target.isBlank() || startDateIso.isBlank() || endDateIso.isBlank()) {
            return false
        }
        return target >= startDateIso && target <= endDateIso
    }

    fun appliesToLab(
        targetLabId: String,
        targetMajorId: String? = null,
        targetMajorCode: String? = null
    ): Boolean {
        return when (resolvedScopeType()) {
            SCOPE_SCHOOL -> true
            SCOPE_MAJOR -> {
                val cleanTargetLab = targetLabId.trim()
                val cleanTargetMajorId = targetMajorId?.trim().orEmpty()
                val cleanTargetMajorCode = targetMajorCode?.trim().orEmpty()
                if (cleanTargetMajorId.isBlank() && cleanTargetMajorCode.isBlank()) {
                    cleanTargetLab.isBlank() || cleanTargetLab.equals("ALL", ignoreCase = true)
                } else {
                    (majorId.isNotBlank() && majorId.equals(cleanTargetMajorId, ignoreCase = true)) ||
                        (majorCode.isNotBlank() && majorCode.equals(cleanTargetMajorCode, ignoreCase = true))
                }
            }
            else -> {
                if (isAllLabs()) return true
                val cleanTarget = targetLabId.trim()
                if (cleanTarget.isBlank() || cleanTarget.equals("ALL", ignoreCase = true)) return true
                labId.equals(cleanTarget, ignoreCase = true)
            }
        }
    }

    fun intersectsRange(rangeStartIso: String, rangeEndIso: String): Boolean {
        if (startDateIso.isBlank() || endDateIso.isBlank()) return false
        return endDateIso >= rangeStartIso && startDateIso <= rangeEndIso
    }

    companion object {
        const val SCOPE_SCHOOL = "SCHOOL"
        const val SCOPE_MAJOR = "MAJOR"
        const val SCOPE_LAB = "LAB"
    }
}

