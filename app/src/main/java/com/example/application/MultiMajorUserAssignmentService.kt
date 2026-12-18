package com.example.application

import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.access.UserRepository
import com.example.domain.shared.MultiMajorScopePolicy

/**
 * Application service untuk penugasan 1 jurusan utama dan filter laboratorium yang kompatibel
 * pada manajemen pengguna non-permanen.
 */
class MultiMajorUserAssignmentService(
    private val userRepository: UserRepository,
    private val auditRepository: AuditRepository
) {
    suspend fun updateMajorAndLabs(
        operator: UserProfile,
        targetUser: UserProfile,
        selectedMajor: SchoolMajor,
        requestedLabCodes: List<String>,
        allLabs: List<Lab>
    ): Result<List<String>> {
        val sanitizedLabs = MultiMajorScopePolicy.filterOutOfMajorLabCodes(
            selectedLabCodes = requestedLabCodes,
            allLabs = allLabs,
            targetMajorId = selectedMajor.id
        )
        val result = userRepository.updateUserMajorAndLabs(
            operatorUserId = operator.id,
            targetUser = targetUser,
            assignedMajorId = selectedMajor.id,
            assignedMajorCode = selectedMajor.code,
            assignedLabs = sanitizedLabs
        )
        return result.map {
            auditRepository.logActivity(
                actorId = operator.id,
                actorName = operator.name.ifBlank { operator.email },
                actorRole = operator.role,
                action = "UPDATE_USER_MAJOR_LABS",
                entityType = "USER",
                entityId = targetUser.id,
                labId = sanitizedLabs.firstOrNull() ?: "ALL",
                majorId = selectedMajor.id,
                majorCode = selectedMajor.code,
                details = "Menetapkan jurusan utama ${selectedMajor.code} dan lab (${sanitizedLabs.joinToString(", ").ifBlank { "-" }}) untuk ${targetUser.email}"
            )
            sanitizedLabs
        }
    }
}
