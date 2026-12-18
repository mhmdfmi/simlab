package com.example.domain.reporting

import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.ReportSignatoryPerson
import com.example.data.repository.governance.SystemReportSignatory

/**
 * Pure domain helper that enforces strict role matching and automatic account linking
 * for report signatories:
 * - Pengelola Lab -> active UserRole.STAF_LAB assigned to that lab
 * - Kepala Lab    -> active UserRole.KEPALA_LAB_TIK
 * - Kaprog        -> active UserRole.KAPROG assigned to that major
 */
object ReportSignatoryLinker {

    fun activeApprovedUsers(users: List<UserProfile>): List<UserProfile> =
        users.filter { it.isActiveApproved && !it.banned }

    fun staffCandidatesForLab(labCode: String, users: List<UserProfile>): List<UserProfile> {
        val normalizedLab = labCode.trim()
        return activeApprovedUsers(users)
            .filter { u ->
                u.userRole == UserRole.STAF_LAB &&
                    (normalizedLab.isBlank() || u.assignedLabIds.any { it.equals(normalizedLab, ignoreCase = true) })
            }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.email.lowercase() }))
    }

    fun kepalaLabCandidates(users: List<UserProfile>): List<UserProfile> {
        return activeApprovedUsers(users)
            .filter { it.userRole == UserRole.KEPALA_LAB_TIK }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.email.lowercase() }))
    }

    fun kaprogCandidatesForMajor(major: SchoolMajor, users: List<UserProfile>): List<UserProfile> {
        val majorId = major.id.trim()
        val majorCode = major.code.trim()
        return activeApprovedUsers(users)
            .filter { u ->
                u.userRole == UserRole.KAPROG && (
                    (majorId.isNotBlank() && u.assignedMajorId.equals(majorId, ignoreCase = true)) ||
                        (majorCode.isNotBlank() && u.assignedMajorCode.equals(majorCode, ignoreCase = true))
                    )
            }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.email.lowercase() }))
    }

    fun allOperatorSigners(users: List<UserProfile>): List<UserProfile> {
        return activeApprovedUsers(users)
            .sortedWith(
                compareBy<UserProfile>(
                    {
                        when (it.userRole) {
                            UserRole.KEPALA_LAB_TIK -> 0
                            UserRole.KAPROG -> 1
                            UserRole.STAF_LAB -> 2
                            UserRole.CREATOR_WEB -> 3
                        }
                    },
                    { it.assignedMajorCode.lowercase() },
                    { it.name.lowercase() },
                    { it.email.lowercase() }
                )
            )
    }

    fun reconcileSignatory(
        current: SystemReportSignatory,
        majors: List<SchoolMajor>,
        users: List<UserProfile>
    ): SystemReportSignatory {
        if (users.isEmpty()) return current

        val headCandidates = kepalaLabCandidates(users)
        val currentHeadUid = current.headOfLabUid.trim()
        val matchedHead = headCandidates.firstOrNull { it.id == currentHeadUid }
            ?: headCandidates.firstOrNull()

        val nextHeadUid = matchedHead?.id.orEmpty()
        val nextHeadName = when {
            matchedHead == null -> current.headOfLabName
            matchedHead.id != currentHeadUid -> matchedHead.name.ifBlank { current.headOfLabName }
            else -> current.headOfLabName.ifBlank { matchedHead.name }
        }
        val nextHeadNip = when {
            matchedHead == null -> current.headOfLabNip
            matchedHead.id != currentHeadUid -> matchedHead.nipNim.ifBlank { current.headOfLabNip }
            else -> current.headOfLabNip.ifBlank { matchedHead.nipNim }
        }
        val nextHeadTitle = when {
            matchedHead == null -> current.headOfLabTitle.ifBlank { "Kepala Laboratorium" }
            matchedHead.id != currentHeadUid -> matchedHead.position.ifBlank {
                current.headOfLabTitle.ifBlank { "Kepala Laboratorium" }
            }
            else -> current.headOfLabTitle.ifBlank { matchedHead.position.ifBlank { "Kepala Laboratorium" } }
        }

        val nextKaprogMap = current.kaprogSignatories.toMutableMap()
        for (major in majors) {
            val majorId = major.id.trim()
            if (majorId.isBlank()) continue
            val existing = nextKaprogMap[majorId]
                ?: nextKaprogMap.entries.firstOrNull { it.key.equals(major.code, ignoreCase = true) }?.value
            val candidates = kaprogCandidatesForMajor(major, users)
            val existingUid = existing?.uid?.trim().orEmpty()
            val matchedKaprog = candidates.firstOrNull { it.id == existingUid }
                ?: candidates.firstOrNull()
            val defaultPos = "Kepala Program Jurusan ${major.code}"
            val updatedPerson = if (matchedKaprog != null) {
                val switchingAccount = matchedKaprog.id != existingUid
                ReportSignatoryPerson(
                    uid = matchedKaprog.id,
                    name = if (switchingAccount) {
                        matchedKaprog.name.ifBlank { existing?.name.orEmpty() }
                    } else {
                        existing?.name.orEmpty().ifBlank { matchedKaprog.name }
                    },
                    nip = if (switchingAccount) {
                        matchedKaprog.nipNim.ifBlank { existing?.nip.orEmpty() }
                    } else {
                        existing?.nip.orEmpty().ifBlank { matchedKaprog.nipNim }
                    },
                    position = if (switchingAccount) {
                        matchedKaprog.position.ifBlank { existing?.position.orEmpty().ifBlank { defaultPos } }
                    } else {
                        existing?.position.orEmpty().ifBlank { matchedKaprog.position.ifBlank { defaultPos } }
                    }
                )
            } else {
                ReportSignatoryPerson(
                    uid = "",
                    name = existing?.name.orEmpty(),
                    nip = existing?.nip.orEmpty(),
                    position = existing?.position.orEmpty().ifBlank { defaultPos }
                )
            }
            nextKaprogMap[majorId] = updatedPerson
        }

        return current.copy(
            headOfLabUid = nextHeadUid,
            headOfLabName = nextHeadName,
            headOfLabNip = nextHeadNip,
            headOfLabTitle = nextHeadTitle,
            kaprogSignatories = nextKaprogMap
        )
    }

    fun reconcileLabManager(
        lab: Lab,
        users: List<UserProfile>
    ): Lab {
        if (users.isEmpty()) return lab
        val candidates = staffCandidatesForLab(lab.code, users)
        val existingUid = lab.picUserId.trim()
        val matched = candidates.firstOrNull { it.id == existingUid }
            ?: candidates.firstOrNull()

        if (matched == null) {
            return if (existingUid.isNotBlank()) lab.copy(picUserId = "") else lab
        }
        val switchingAccount = matched.id != existingUid
        return lab.copy(
            picUserId = matched.id,
            picName = if (switchingAccount) matched.name.ifBlank { lab.picName } else lab.picName.ifBlank { matched.name },
            picNip = if (switchingAccount) matched.nipNim.ifBlank { lab.picNip } else lab.picNip.ifBlank { matched.nipNim },
            picPosition = if (switchingAccount) {
                matched.position.ifBlank { lab.picPosition.ifBlank { "Staf Laboratorium" } }
            } else {
                lab.picPosition.ifBlank { matched.position.ifBlank { "Staf Laboratorium" } }
            }
        )
    }

    fun hasSignatoryChanges(before: SystemReportSignatory, after: SystemReportSignatory): Boolean {
        return before.headOfLabUid != after.headOfLabUid ||
            before.headOfLabName != after.headOfLabName ||
            before.headOfLabNip != after.headOfLabNip ||
            before.headOfLabTitle != after.headOfLabTitle ||
            before.kaprogSignatories != after.kaprogSignatories
    }

    fun hasLabManagerChanges(before: Lab, after: Lab): Boolean {
        return before.picUserId != after.picUserId ||
            before.picName != after.picName ||
            before.picNip != after.picNip ||
            before.picPosition != after.picPosition
    }
}
