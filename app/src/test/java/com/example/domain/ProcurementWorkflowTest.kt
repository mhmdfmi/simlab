package com.example.domain

import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.domain.procurement.ProcurementWorkflow

class ProcurementWorkflowTest {

    private fun activeUser(
        uid: String,
        role: UserRole,
        labs: List<String> = listOf("TKJ1"),
        email: String = "$uid@school.sch.id",
        status: String = "ACTIVE",
        banned: Boolean = false
    ) = UserProfile(
        id = uid,
        email = email,
        name = "User $uid",
        role = role.code,
        status = status,
        banned = banned,
        assignedMajorId = "MAJOR_TKJ",
        assignedMajorCode = "TKJ",
        assignedLabIds = labs
    )

    private fun permanentCreator(uid: String = "perm_1") = activeUser(
        uid = uid,
        role = UserRole.CREATOR_WEB,
        email = "muhamadfahmi3240@gmail.com",
        labs = emptyList()
    )

    private fun stage(state: String, uid: String = "") = ProcurementStage(
        state = state,
        byUid = uid,
        byName = if (uid.isBlank()) "" else "User $uid"
    )

    private fun baseRequest(
        status: String = ProcurementStatus.SUBMITTED.code,
        labId: String = "TKJ1",
        createdBy: String = "staf_1",
        kepalaState: String = ProcurementStageState.PENDING.code,
        kaprogState: String = ProcurementStageState.PENDING.code
    ) = ProcurementRequest(
        id = "req_1",
        requestNo = "PGJ-20261209-A7K2",
        labId = labId,
        title = "Pengadaan Switch & Kabel UTP",
        items = listOf(ProcurementItem(name = "Switch 24 Port", quantity = 2, estUnitPrice = 1_500_000)),
        status = status,
        approvals = mapOf(
            ProcurementWorkflow.STAGE_KEPALA_LAB to stage(kepalaState),
            ProcurementWorkflow.STAGE_KAPROG to stage(kaprogState)
        ),
        createdBy = createdBy,
        createdByName = "Staf Satu",
        createdByRole = UserRole.STAF_LAB.code
    )

    @Test
    fun stageForRole_mapsKepalaLabAndKaprogOnly() {
        assertEquals(ProcurementWorkflow.STAGE_KEPALA_LAB, ProcurementWorkflow.stageForRole(UserRole.KEPALA_LAB_TIK.code))
        assertEquals(ProcurementWorkflow.STAGE_KAPROG, ProcurementWorkflow.stageForRole(UserRole.KAPROG.code))
        assertNull(ProcurementWorkflow.stageForRole(UserRole.STAF_LAB.code))
        assertNull(ProcurementWorkflow.stageForRole(UserRole.CREATOR_WEB.code))
    }

    @Test
    fun expectedStatus_coversAllStageCombinations() {
        val states = listOf("PENDING", "APPROVED", "REJECTED", "REVISION")
        for (k in states) {
            for (g in states) {
                val expected = when {
                    k == "REJECTED" || g == "REJECTED" -> "REJECTED"
                    k == "REVISION" || g == "REVISION" -> "REVISION_REQUESTED"
                    k == "APPROVED" && g == "APPROVED" -> "APPROVED"
                    else -> "SUBMITTED"
                }
                val actual = ProcurementWorkflow.expectedStatus(
                    mapOf(
                        ProcurementWorkflow.STAGE_KEPALA_LAB to stage(k),
                        ProcurementWorkflow.STAGE_KAPROG to stage(g)
                    )
                )
                assertEquals("Mismatch for kepala=$k, kaprog=$g", expected, actual)
            }
        }
    }

    @Test
    fun initialApprovals_autoApprovesOwnStageForKepalaLabAndKaprogOnly() {
        val stafInit = ProcurementWorkflow.initialApprovals(UserRole.STAF_LAB.code, "u1", "Staf")
        assertEquals("PENDING", stafInit[ProcurementWorkflow.STAGE_KEPALA_LAB]?.state)
        assertEquals("PENDING", stafInit[ProcurementWorkflow.STAGE_KAPROG]?.state)
        assertEquals("SUBMITTED", ProcurementWorkflow.expectedStatus(stafInit))

        val creatorInit = ProcurementWorkflow.initialApprovals(UserRole.CREATOR_WEB.code, "u2", "Creator")
        assertEquals("PENDING", creatorInit[ProcurementWorkflow.STAGE_KEPALA_LAB]?.state)
        assertEquals("PENDING", creatorInit[ProcurementWorkflow.STAGE_KAPROG]?.state)
        assertEquals("SUBMITTED", ProcurementWorkflow.expectedStatus(creatorInit))

        val kepalaInit = ProcurementWorkflow.initialApprovals(UserRole.KEPALA_LAB_TIK.code, "u3", "Kepala")
        assertEquals("APPROVED", kepalaInit[ProcurementWorkflow.STAGE_KEPALA_LAB]?.state)
        assertEquals("u3", kepalaInit[ProcurementWorkflow.STAGE_KEPALA_LAB]?.byUid)
        assertEquals("PENDING", kepalaInit[ProcurementWorkflow.STAGE_KAPROG]?.state)
        assertEquals("SUBMITTED", ProcurementWorkflow.expectedStatus(kepalaInit))

        val kaprogInit = ProcurementWorkflow.initialApprovals(UserRole.KAPROG.code, "u4", "Kaprog")
        assertEquals("PENDING", kaprogInit[ProcurementWorkflow.STAGE_KEPALA_LAB]?.state)
        assertEquals("APPROVED", kaprogInit[ProcurementWorkflow.STAGE_KAPROG]?.state)
        assertEquals("u4", kaprogInit[ProcurementWorkflow.STAGE_KAPROG]?.byUid)
        assertEquals("SUBMITTED", ProcurementWorkflow.expectedStatus(kaprogInit))
    }

    @Test
    fun canApprove_enforcesRoleStageScopeAndPendingState() {
        val staf = activeUser("staf_1", UserRole.STAF_LAB)
        val kepala = activeUser("kep_1", UserRole.KEPALA_LAB_TIK)
        val kepalaOtherLab = activeUser("kep_2", UserRole.KEPALA_LAB_TIK, labs = listOf("TKR1"))
        val kaprog = activeUser("kap_1", UserRole.KAPROG)
        val permCreator = permanentCreator()
        val req = baseRequest(status = "SUBMITTED")

        assertFalse(ProcurementWorkflow.canApprove(staf, req, ProcurementWorkflow.STAGE_KEPALA_LAB))
        assertFalse(ProcurementWorkflow.canApprove(staf, req, ProcurementWorkflow.STAGE_KAPROG))
        assertFalse(ProcurementWorkflow.canApprove(permCreator, req, ProcurementWorkflow.STAGE_KEPALA_LAB))
        assertFalse(ProcurementWorkflow.canApprove(permCreator, req, ProcurementWorkflow.STAGE_KAPROG))

        assertTrue(ProcurementWorkflow.canApprove(kepala, req, ProcurementWorkflow.STAGE_KEPALA_LAB))
        assertFalse(ProcurementWorkflow.canApprove(kepala, req, ProcurementWorkflow.STAGE_KAPROG))
        assertFalse(ProcurementWorkflow.canApprove(kepalaOtherLab, req, ProcurementWorkflow.STAGE_KEPALA_LAB))

        assertTrue(ProcurementWorkflow.canApprove(kaprog, req, ProcurementWorkflow.STAGE_KAPROG))
        assertFalse(ProcurementWorkflow.canApprove(kaprog, req, ProcurementWorkflow.STAGE_KEPALA_LAB))

        val alreadyApprovedKepala = baseRequest(kepalaState = "APPROVED")
        assertFalse(ProcurementWorkflow.canApprove(kepala, alreadyApprovedKepala, ProcurementWorkflow.STAGE_KEPALA_LAB))
        assertTrue(ProcurementWorkflow.canApprove(kaprog, alreadyApprovedKepala, ProcurementWorkflow.STAGE_KAPROG))
    }

    @Test
    fun canScreen_isCreatorOnlyOnApprovedStatus() {
        val creator = permanentCreator()
        val kaprog = activeUser("kap_1", UserRole.KAPROG)
        val nonPermCreator = activeUser("nonperm", UserRole.CREATOR_WEB, email = "otheradmin@school.sch.id")

        assertTrue(ProcurementWorkflow.canScreen(creator, baseRequest(status = "APPROVED")))
        assertFalse(ProcurementWorkflow.canScreen(creator, baseRequest(status = "SUBMITTED")))
        assertFalse(ProcurementWorkflow.canScreen(creator, baseRequest(status = "SCREENED")))
        assertFalse(ProcurementWorkflow.canScreen(kaprog, baseRequest(status = "APPROVED")))
        assertFalse(ProcurementWorkflow.canScreen(nonPermCreator, baseRequest(status = "APPROVED")))
    }

    @Test
    fun canCancel_isOwnerOnlyBeforeApprovedStatus() {
        val owner = activeUser("staf_1", UserRole.STAF_LAB)
        val other = activeUser("staf_2", UserRole.STAF_LAB)

        assertTrue(ProcurementWorkflow.canCancel(owner, baseRequest(status = "DRAFT")))
        assertTrue(ProcurementWorkflow.canCancel(owner, baseRequest(status = "SUBMITTED")))
        assertTrue(ProcurementWorkflow.canCancel(owner, baseRequest(status = "REVISION_REQUESTED")))
        assertFalse(ProcurementWorkflow.canCancel(owner, baseRequest(status = "APPROVED")))
        assertFalse(ProcurementWorkflow.canCancel(owner, baseRequest(status = "SCREENED")))
        assertFalse(ProcurementWorkflow.canCancel(owner, baseRequest(status = "REJECTED")))
        assertFalse(ProcurementWorkflow.canCancel(owner, baseRequest(status = "CANCELLED")))
        assertFalse(ProcurementWorkflow.canCancel(other, baseRequest(status = "SUBMITTED")))
    }

    @Test
    fun canEditAndDelete_andValidationRules() {
        val owner = activeUser("staf_1", UserRole.STAF_LAB)
        val creator = permanentCreator()

        assertTrue(ProcurementWorkflow.canEdit(owner, baseRequest(status = "DRAFT")))
        assertTrue(ProcurementWorkflow.canEdit(owner, baseRequest(status = "REVISION_REQUESTED")))
        assertFalse(ProcurementWorkflow.canEdit(owner, baseRequest(status = "SUBMITTED")))
        assertFalse(ProcurementWorkflow.canEdit(creator, baseRequest(status = "DRAFT", createdBy = "staf_1")))

        assertTrue(ProcurementWorkflow.canDelete(owner, baseRequest(status = "DRAFT")))
        assertFalse(ProcurementWorkflow.canDelete(owner, baseRequest(status = "SUBMITTED")))
        assertTrue(ProcurementWorkflow.canDelete(creator, baseRequest(status = "SUBMITTED")))

        assertFalse(ProcurementWorkflow.validateDecisionNote("REJECTED", "abcd"))
        assertTrue(ProcurementWorkflow.validateDecisionNote("REJECTED", "Harga terlalu tinggi"))
        assertFalse(ProcurementWorkflow.validateDecisionNote("REVISION", "kur"))
        assertTrue(ProcurementWorkflow.validateDecisionNote("REVISION", "Lengkapi spesifikasi"))
        assertTrue(ProcurementWorkflow.validateDecisionNote("APPROVED", ""))

        val validItem = ProcurementItem(name = "Mikrotik RB750", quantity = 3, unit = "unit", estUnitPrice = 850_000)
        assertNull(ProcurementWorkflow.validateRequestInput("TKJ1", "Pengadaan Router", "Praktikum", listOf(validItem)))
        assertEquals("ITEMS_COUNT_INVALID", ProcurementWorkflow.validateRequestInput("TKJ1", "Pengadaan", "", emptyList()))
        assertEquals("TITLE_INVALID", ProcurementWorkflow.validateRequestInput("TKJ1", "AB", "", listOf(validItem)))
    }

    @Test
    fun eitherOneAndNoneModes_handleApprovalsAndRejectionPrecedence() {
        val eitherApprovedByKep = mapOf(
            ProcurementWorkflow.STAGE_KEPALA_LAB to stage("APPROVED", "kep_1"),
            ProcurementWorkflow.STAGE_KAPROG to stage("PENDING")
        )
        assertEquals(
            "APPROVED",
            ProcurementWorkflow.expectedStatus(eitherApprovedByKep, com.example.data.model.procurement.ProcurementApprovalMode.EITHER_ONE)
        )
        assertEquals(
            "SUBMITTED",
            ProcurementWorkflow.expectedStatus(eitherApprovedByKep, com.example.data.model.procurement.ProcurementApprovalMode.REQUIRED_BOTH)
        )

        val eitherConflict = mapOf(
            ProcurementWorkflow.STAGE_KEPALA_LAB to stage("APPROVED", "kep_1"),
            ProcurementWorkflow.STAGE_KAPROG to stage("REJECTED", "kap_1")
        )
        assertEquals(
            "REJECTED",
            ProcurementWorkflow.expectedStatus(eitherConflict, com.example.data.model.procurement.ProcurementApprovalMode.EITHER_ONE)
        )

        val noneApprovals = ProcurementWorkflow.initialApprovalsForMode(
            creatorRole = UserRole.STAF_LAB.code,
            uid = "staf_1",
            name = "Staf",
            approvalMode = com.example.data.model.procurement.ProcurementApprovalMode.NONE
        )
        assertEquals("SKIPPED", noneApprovals[ProcurementWorkflow.STAGE_KEPALA_LAB]?.state)
        assertEquals("SKIPPED", noneApprovals[ProcurementWorkflow.STAGE_KAPROG]?.state)
        assertEquals(
            "SCREENED",
            ProcurementWorkflow.expectedStatus(noneApprovals, com.example.data.model.procurement.ProcurementApprovalMode.NONE)
        )

        val kaprog = activeUser("kap_1", UserRole.KAPROG)
        val approvedEitherReq = baseRequest(
            status = "APPROVED",
            kepalaState = "APPROVED",
            kaprogState = "PENDING"
        ).copy(approvalMode = com.example.data.model.procurement.ProcurementApprovalMode.EITHER_ONE.code)
        assertTrue(ProcurementWorkflow.canRejectOnApprovedEitherOne(kaprog, approvedEitherReq, ProcurementWorkflow.STAGE_KAPROG))
        assertFalse(ProcurementWorkflow.canRejectOnApprovedEitherOne(activeUser("kep_1", UserRole.KEPALA_LAB_TIK), approvedEitherReq, ProcurementWorkflow.STAGE_KEPALA_LAB))

        val noneReq = baseRequest(status = "SUBMITTED").copy(approvalMode = com.example.data.model.procurement.ProcurementApprovalMode.NONE.code)
        assertFalse(ProcurementWorkflow.canApprove(kaprog, noneReq, ProcurementWorkflow.STAGE_KAPROG))
    }
}
