package com.example.domain

import com.example.data.model.Lab
import com.example.data.model.ProcurementItem
import com.example.data.model.ProcurementItemType
import com.example.data.model.ProcurementRequest
import com.example.data.model.ProcurementStage
import com.example.data.model.ProcurementStageState
import com.example.data.model.ProcurementStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

object ProcurementWorkflow {
    const val STAGE_KEPALA_LAB = "kepalaLab"
    const val STAGE_KAPROG = "kaprog"

    const val MIN_ITEMS = 1
    const val MAX_ITEMS = 30
    const val MIN_QTY = 1
    const val MAX_QTY = 100_000
    const val MIN_TITLE_LEN = 3
    const val MAX_TITLE_LEN = 120
    const val MAX_REASON_LEN = 1000
    const val MIN_REJECT_REVISION_NOTE_LEN = 5
    const val MAX_TIMELINE_ENTRIES = 60

    private val REQUEST_NO_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun stageForRole(role: String?): String? {
        return when (role?.trim()?.lowercase()) {
            UserRole.KEPALA_LAB_TIK.code -> STAGE_KEPALA_LAB
            UserRole.KAPROG.code -> STAGE_KAPROG
            else -> null
        }
    }

    fun expectedStatus(approvals: Map<String, ProcurementStage>): String {
        val k = approvals[STAGE_KEPALA_LAB]?.state?.trim()?.uppercase() ?: ProcurementStageState.PENDING.code
        val g = approvals[STAGE_KAPROG]?.state?.trim()?.uppercase() ?: ProcurementStageState.PENDING.code
        return when {
            k == ProcurementStageState.REJECTED.code || g == ProcurementStageState.REJECTED.code ->
                ProcurementStatus.REJECTED.code
            k == ProcurementStageState.REVISION.code || g == ProcurementStageState.REVISION.code ->
                ProcurementStatus.REVISION_REQUESTED.code
            k == ProcurementStageState.APPROVED.code && g == ProcurementStageState.APPROVED.code ->
                ProcurementStatus.APPROVED.code
            else ->
                ProcurementStatus.SUBMITTED.code
        }
    }

    fun initialApprovals(
        creatorRole: String,
        uid: String,
        name: String,
        nip: String = "",
        position: String = ""
    ): Map<String, ProcurementStage> {
        val ownStage = stageForRole(creatorRole)
        val approvedStage = ProcurementStage(
            state = ProcurementStageState.APPROVED.code,
            byUid = uid.trim(),
            byName = name.trim(),
            byRole = creatorRole.trim().lowercase(),
            at = null,
            note = "",
            byNip = nip.trim(),
            byPosition = position.trim()
        )
        return mapOf(
            STAGE_KEPALA_LAB to if (ownStage == STAGE_KEPALA_LAB) approvedStage else ProcurementStage(),
            STAGE_KAPROG to if (ownStage == STAGE_KAPROG) approvedStage else ProcurementStage()
        )
    }

    fun canApprove(
        user: UserProfile?,
        request: ProcurementRequest,
        stage: String,
        labs: List<Lab> = emptyList()
    ): Boolean {
        if (user == null || !user.isActiveApproved) return false
        if (user.isPermanentCreatorWeb || user.userRole == UserRole.CREATOR_WEB) return false
        val userStage = stageForRole(user.role) ?: return false
        if (userStage != stage) return false
        if (request.status != ProcurementStatus.SUBMITTED.code) return false
        val currentStageState = request.approvals[stage]?.state ?: ProcurementStageState.PENDING.code
        if (currentStageState != ProcurementStageState.PENDING.code) return false
        return hasScopedLab(user, request.labId, labs)
    }

    fun canEdit(
        user: UserProfile?,
        request: ProcurementRequest,
        labs: List<Lab> = emptyList()
    ): Boolean {
        if (user == null || !user.isActiveApproved) return false
        if (request.createdBy != user.id || user.id.isBlank()) return false
        if (request.status !in setOf(ProcurementStatus.DRAFT.code, ProcurementStatus.REVISION_REQUESTED.code)) {
            return false
        }
        return user.isPermanentCreatorWeb || hasScopedLab(user, request.labId, labs)
    }

    fun canCancel(
        user: UserProfile?,
        request: ProcurementRequest,
        labs: List<Lab> = emptyList()
    ): Boolean {
        if (user == null || !user.isActiveApproved) return false
        if (request.createdBy != user.id || user.id.isBlank()) return false
        if (request.status !in setOf(
                ProcurementStatus.DRAFT.code,
                ProcurementStatus.SUBMITTED.code,
                ProcurementStatus.REVISION_REQUESTED.code
            )
        ) {
            return false
        }
        return user.isPermanentCreatorWeb || hasScopedLab(user, request.labId, labs)
    }

    fun canDelete(
        user: UserProfile?,
        request: ProcurementRequest,
        labs: List<Lab> = emptyList()
    ): Boolean {
        if (user == null || !user.isActiveApproved) return false
        if (user.isPermanentCreatorWeb) return true
        return request.createdBy == user.id &&
            user.id.isNotBlank() &&
            request.status == ProcurementStatus.DRAFT.code &&
            hasScopedLab(user, request.labId, labs)
    }

    fun canScreen(user: UserProfile?, request: ProcurementRequest): Boolean {
        if (user == null || !user.isActiveApproved || !user.isPermanentCreatorWeb) return false
        return request.status == ProcurementStatus.APPROVED.code
    }

    fun totalEstimatedCost(items: List<ProcurementItem>): Long =
        items.sumOf { it.estUnitPrice.coerceAtLeast(0L) * it.quantity.coerceAtLeast(0).toLong() }

    fun validateDecisionNote(decisionState: String, note: String): Boolean {
        val norm = decisionState.trim().uppercase()
        return if (norm == ProcurementStageState.REJECTED.code || norm == ProcurementStageState.REVISION.code) {
            note.trim().length >= MIN_REJECT_REVISION_NOTE_LEN
        } else {
            note.trim().length <= 500
        }
    }

    fun validateRequestInput(
        labId: String,
        title: String,
        reason: String,
        items: List<ProcurementItem>
    ): String? {
        val cleanLab = labId.trim()
        if (cleanLab.isBlank() || cleanLab.equals("ALL", ignoreCase = true) || cleanLab.equals("GLOBAL", ignoreCase = true)) {
            return "LAB_REQUIRED"
        }
        val cleanTitle = title.trim()
        if (cleanTitle.length !in MIN_TITLE_LEN..MAX_TITLE_LEN) {
            return "TITLE_INVALID"
        }
        if (reason.trim().length > MAX_REASON_LEN) {
            return "REASON_TOO_LONG"
        }
        if (items.size !in MIN_ITEMS..MAX_ITEMS) {
            return "ITEMS_COUNT_INVALID"
        }
        items.forEachIndexed { idx, item ->
            if (item.name.trim().isEmpty() || item.name.trim().length > 120) {
                return "ITEM_NAME_INVALID:$idx"
            }
            if (item.itemType.trim().uppercase() !in setOf(
                    ProcurementItemType.EQUIPMENT.code,
                    ProcurementItemType.SUPPLY.code
                )
            ) {
                return "ITEM_TYPE_INVALID:$idx"
            }
            if (item.quantity !in MIN_QTY..MAX_QTY) {
                return "ITEM_QTY_INVALID:$idx"
            }
            if (item.unit.trim().isEmpty() || item.unit.trim().length > 30) {
                return "ITEM_UNIT_INVALID:$idx"
            }
            if (item.estUnitPrice < 0L) {
                return "ITEM_PRICE_INVALID:$idx"
            }
        }
        return null
    }

    fun generateRequestNo(
        epochMillis: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ): String {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(epochMillis))
        val suffix = buildString(4) {
            repeat(4) {
                append(REQUEST_NO_CHARS[random.nextInt(REQUEST_NO_CHARS.length)])
            }
        }
        return "PGJ-$datePart-$suffix"
    }

    private fun hasScopedLab(user: UserProfile, labId: String, labs: List<Lab>): Boolean {
        val clean = labId.trim()
        if (clean.isBlank() || clean.equals("ALL", ignoreCase = true)) return false
        val matched = labs.firstOrNull { it.code.equals(clean, ignoreCase = true) }
        return if (matched != null) user.hasLabScope(matched) else user.hasLabScope(clean)
    }
}
