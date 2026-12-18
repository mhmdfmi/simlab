package com.example.domain.shared

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.DamageReport
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabDocument
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole

data class ResolvedScopeMetadata(
    val majorId: String,
    val majorCode: String,
    val scopeType: String
)

/**
 * Kebijakan otorisasi dan relasi cakupan multi-jurusan murni di Domain Layer.
 * Memastikan seluruh peran non-permanen (termasuk Kaprog) terisolasi pada jurusannya + Ruang Bersama.
 */
object MultiMajorScopePolicy {

    fun scopedLabsForUser(user: UserProfile?, allLabs: List<Lab>): List<Lab> {
        if (user == null || !user.isActiveApproved) return emptyList()
        if (user.isPermanentCreatorWeb) return allLabs
        return allLabs.filter { user.hasLabScope(it) }
    }

    fun scopedLabCodesForUser(user: UserProfile?, allLabs: List<Lab>): List<String>? {
        if (user == null || !user.isActiveApproved) return emptyList()
        if (user.isPermanentCreatorWeb) return null
        if (allLabs.isEmpty()) {
            return user.assignedLabIds
                .map { it.trim().uppercase() }
                .filter { it.isNotBlank() && it != "ALL" }
                .distinct()
        }
        return scopedLabsForUser(user, allLabs)
            .map { it.code.trim().uppercase() }
            .filter { it.isNotBlank() && it != "ALL" }
            .distinct()
    }

    fun assignableLabsForMajor(allLabs: List<Lab>, majorId: String): List<Lab> {
        val cleanMajor = majorId.trim()
        if (cleanMajor.isBlank() || cleanMajor.equals("ALL", ignoreCase = true)) {
            return allLabs
        }
        return allLabs.filter { lab ->
            lab.isSharedRoom ||
                lab.majorId.isBlank() ||
                lab.majorId == Lab.SHARED_MAJOR_ID ||
                lab.majorId == cleanMajor
        }
    }

    fun defaultLabCodesForRole(
        role: String,
        majorId: String,
        allLabs: List<Lab>
    ): List<String> {
        val cleanMajor = majorId.trim()
        if (cleanMajor.isBlank()) return emptyList()
        if (!role.equals(UserRole.KAPROG.code, ignoreCase = true)) return emptyList()
        return assignableLabsForMajor(allLabs, cleanMajor)
            .map { it.code.trim().uppercase() }
            .filter { it.isNotBlank() && it != "ALL" }
            .distinct()
    }

    fun filterOutOfMajorLabCodes(
        selectedLabCodes: List<String>,
        allLabs: List<Lab>,
        targetMajorId: String
    ): List<String> {
        val validCodes = assignableLabsForMajor(allLabs, targetMajorId)
            .map { it.code.trim().uppercase() }
            .toSet()
        return selectedLabCodes
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() && it in validCodes }
            .distinct()
    }

    fun resolveRecordScopeMetadata(
        labId: String,
        labs: List<Lab>,
        actor: UserProfile?,
        preferGlobalShared: Boolean = false
    ): ResolvedScopeMetadata {
        val cleanLab = labId.trim().uppercase()
        if (cleanLab.isBlank() || cleanLab == "ALL") {
            val isPermGlobal = actor?.isPermanentCreatorWeb == true &&
                (preferGlobalShared || actor.assignedMajorId.isBlank() || actor.assignedMajorId == "ALL")
            return if (isPermGlobal) {
                ResolvedScopeMetadata(
                    majorId = Lab.SHARED_MAJOR_ID,
                    majorCode = Lab.SHARED_MAJOR_CODE,
                    scopeType = LabBooking.SCOPE_SHARED_GLOBAL
                )
            } else {
                ResolvedScopeMetadata(
                    majorId = actor?.assignedMajorId?.ifBlank { Lab.SHARED_MAJOR_ID } ?: Lab.SHARED_MAJOR_ID,
                    majorCode = actor?.assignedMajorCode?.ifBlank { Lab.SHARED_MAJOR_CODE } ?: Lab.SHARED_MAJOR_CODE,
                    scopeType = LabBooking.SCOPE_MAJOR_ALL
                )
            }
        }
        val matchedLab = labs.firstOrNull { it.code.equals(cleanLab, ignoreCase = true) }
        return if (matchedLab != null) {
            ResolvedScopeMetadata(
                majorId = matchedLab.effectiveMajorId(),
                majorCode = matchedLab.effectiveMajorCode(),
                scopeType = LabBooking.SCOPE_LAB
            )
        } else {
            ResolvedScopeMetadata(
                majorId = actor?.assignedMajorId.orEmpty(),
                majorCode = actor?.assignedMajorCode.orEmpty(),
                scopeType = LabBooking.SCOPE_LAB
            )
        }
    }

    fun filterScopedBookings(
        bookings: List<LabBooking>,
        user: UserProfile?,
        labs: List<Lab>
    ): List<LabBooking> {
        val distinct = bookings.distinctBy { it.id }
        if (user == null || !user.isActiveApproved) return emptyList()
        if (user.isPermanentCreatorWeb) return distinct
        val labMap = labs.associateBy { it.code.trim().uppercase() }
        return distinct.filter { booking ->
            val cleanLab = booking.labId.trim().uppercase()
            if (cleanLab == "ALL") {
                when (booking.effectiveScopeType()) {
                    LabBooking.SCOPE_SHARED_GLOBAL -> true
                    LabBooking.SCOPE_MAJOR_ALL -> user.assignedMajorId.isNotBlank() && booking.majorId == user.assignedMajorId
                    else -> booking.majorId.isBlank() || (user.assignedMajorId.isNotBlank() && booking.majorId == user.assignedMajorId)
                }
            } else {
                val labObj = labMap[cleanLab]
                if (labObj != null) user.hasLabScope(labObj) else user.hasLabScope(cleanLab)
            }
        }
    }

    fun filterScopedAssets(
        assets: List<Asset>,
        user: UserProfile?,
        labs: List<Lab>
    ): List<Asset> {
        val distinct = assets.distinctBy { it.id }
        if (user == null || !user.isActiveApproved) return emptyList()
        if (user.isPermanentCreatorWeb) return distinct
        val labMap = labs.associateBy { it.code.trim().uppercase() }
        return distinct.filter { asset ->
            val labObj = labMap[asset.labId.trim().uppercase()]
            if (labObj != null) user.hasLabScope(labObj) else user.hasLabScope(asset.labId)
        }
    }

    fun filterScopedLoans(
        loans: List<EquipmentLoan>,
        user: UserProfile?,
        labs: List<Lab>
    ): List<EquipmentLoan> {
        val distinct = loans.distinctBy { it.id }
        if (user == null || !user.isActiveApproved) return emptyList()
        if (user.isPermanentCreatorWeb) return distinct
        val labMap = labs.associateBy { it.code.trim().uppercase() }
        return distinct.filter { loan ->
            val labObj = labMap[loan.labId.trim().uppercase()]
            if (labObj != null) user.hasLabScope(labObj) else user.hasLabScope(loan.labId)
        }
    }

    fun filterScopedReports(
        reports: List<DamageReport>,
        user: UserProfile?,
        labs: List<Lab>
    ): List<DamageReport> {
        val distinct = reports.distinctBy { it.id }
        if (user == null || !user.isActiveApproved) return emptyList()
        if (user.isPermanentCreatorWeb) return distinct
        val labMap = labs.associateBy { it.code.trim().uppercase() }
        return distinct.filter { report ->
            val labObj = labMap[report.labId.trim().uppercase()]
            if (labObj != null) user.hasLabScope(labObj) else user.hasLabScope(report.labId)
        }
    }

    fun filterScopedOpnameSessions(
        sessions: List<StockOpnameSession>,
        user: UserProfile?,
        labs: List<Lab>
    ): List<StockOpnameSession> {
        val distinct = sessions.distinctBy { it.id }
        if (user == null || !user.isActiveApproved) return emptyList()
        if (user.isPermanentCreatorWeb) return distinct
        val labMap = labs.associateBy { it.code.trim().uppercase() }
        return distinct.filter { session ->
            val labObj = labMap[session.labId.trim().uppercase()]
            if (labObj != null) user.hasLabScope(labObj) else user.hasLabScope(session.labId)
        }
    }

    fun filterScopedMaintenanceTasks(
        tasks: List<MaintenanceTask>,
        user: UserProfile?,
        labs: List<Lab>
    ): List<MaintenanceTask> {
        val distinct = tasks.distinctBy { it.id }
        if (user == null || !user.isActiveApproved) return emptyList()
        if (user.isPermanentCreatorWeb) return distinct
        val labMap = labs.associateBy { it.code.trim().uppercase() }
        return distinct.filter { task ->
            val labObj = labMap[task.labId.trim().uppercase()]
            if (labObj != null) user.hasLabScope(labObj) else user.hasLabScope(task.labId)
        }
    }

    fun filterScopedFolders(
        folders: List<DocumentFolder>,
        user: UserProfile?,
        labs: List<Lab>
    ): List<DocumentFolder> {
        val distinct = folders.distinctBy { it.id }
        return distinct.filter { it.canUserAccess(user, labs) }
    }

    fun filterScopedDocuments(
        documents: List<LabDocument>,
        user: UserProfile?,
        labs: List<Lab>
    ): List<LabDocument> {
        val distinct = documents.distinctBy { it.id }
        if (user == null || !user.isActiveApproved) return emptyList()
        if (user.isPermanentCreatorWeb) return distinct
        val labMap = labs.associateBy { it.code.trim().uppercase() }
        return distinct.filter { doc ->
            val cleanLab = doc.labId.trim().uppercase()
            if (cleanLab == "ALL") {
                doc.scopeType == LabBooking.SCOPE_SHARED_GLOBAL ||
                    doc.majorId.isBlank() ||
                    doc.majorId == Lab.SHARED_MAJOR_ID ||
                    doc.majorId == user.assignedMajorId
            } else {
                val labObj = labMap[cleanLab]
                if (labObj != null) user.hasLabScope(labObj) else user.hasLabScope(cleanLab)
            }
        }
    }

    fun filterScopedClassesForUser(
        classes: List<SchoolClass>,
        user: UserProfile?
    ): List<SchoolClass> {
        val distinct = classes.distinctBy { it.id }
        if (user == null || user.isPermanentCreatorWeb || user.assignedMajorId.isBlank()) {
            return distinct
        }
        return distinct.filter {
            it.majorId == user.assignedMajorId ||
                (user.assignedMajorCode.isNotBlank() && it.majorCode.equals(user.assignedMajorCode, ignoreCase = true))
        }
    }

    fun selectableMajorsForFilter(
        allMajors: List<SchoolMajor>,
        user: UserProfile?
    ): List<SchoolMajor> {
        val distinct = allMajors.distinctBy { it.id }
        if (user == null || user.isPermanentCreatorWeb || user.assignedMajorId.isBlank()) {
            return distinct
        }
        return distinct.filter { it.id == user.assignedMajorId }
    }

    fun inferMajorCodeForLegacyLab(labCode: String, allMajors: List<SchoolMajor>): Pair<String, Boolean> {
        val upper = labCode.trim().uppercase()
        if (upper == "TIK") return Lab.SHARED_MAJOR_ID to true
        val matched = allMajors.firstOrNull { m ->
            val code = m.code.trim().uppercase()
            code.isNotBlank() && upper.startsWith(code)
        }
        return if (matched != null) matched.id to false else Lab.SHARED_MAJOR_ID to true
    }

    fun canUserApproveInLab(user: UserProfile?, lab: Lab?): Boolean {
        if (user == null || !user.isActiveApproved) return false
        if (user.isPermanentCreatorWeb) return true
        if (lab != null) return user.canAdminLab(lab)
        return false
    }
}
