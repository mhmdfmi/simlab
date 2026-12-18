package com.example.domain

import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.ReportSignatoryPerson
import com.example.data.repository.governance.SystemReportSignatory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.domain.reporting.ReportSignatoryLinker

class ReportSignatoryLinkerTest {

    private fun user(
        id: String,
        name: String,
        role: UserRole,
        status: String = UserProfile.STATUS_ACTIVE,
        banned: Boolean = false,
        majorId: String = "",
        majorCode: String = "",
        labs: List<String> = emptyList(),
        nip: String = "NIP-$id",
        position: String = ""
    ) = UserProfile(
        id = id,
        email = "$id@smk.sch.id",
        name = name,
        role = role.code,
        status = status,
        banned = banned,
        assignedMajorId = majorId,
        assignedMajorCode = majorCode,
        assignedLabIds = labs,
        nipNim = nip,
        position = position
    )

    @Test
    fun `staffCandidatesForLab only includes active approved staf_lab assigned to target lab`() {
        val users = listOf(
            user("s1", "Staf TKJ 1", UserRole.STAF_LAB, labs = listOf("TKJ1")),
            user("s2", "Staf TKJ 2", UserRole.STAF_LAB, labs = listOf("TKJ2")),
            user("s_pend", "Staf Pending", UserRole.STAF_LAB, status = UserProfile.STATUS_PENDING_APPROVAL, labs = listOf("TKJ1")),
            user("s_ban", "Staf Banned", UserRole.STAF_LAB, banned = true, labs = listOf("TKJ1")),
            user("k1", "Kepala Lab", UserRole.KEPALA_LAB_TIK, labs = listOf("TKJ1")),
            user("kp1", "Kaprog TKJ", UserRole.KAPROG, majorId = "m_tkj", majorCode = "TKJ", labs = listOf("TKJ1"))
        )

        val candidates = ReportSignatoryLinker.staffCandidatesForLab("tkj1", users)
        assertEquals(listOf("s1"), candidates.map { it.id })
    }

    @Test
    fun `kepalaLabCandidates and kaprogCandidatesForMajor filter strictly by role and major`() {
        val majorTkj = SchoolMajor(id = "m_tkj", code = "TKJ", name = "Teknik Komputer dan Jaringan")
        val majorRpl = SchoolMajor(id = "m_rpl", code = "RPL", name = "Rekayasa Perangkat Lunak")

        val users = listOf(
            user("klab", "Kepala Lab", UserRole.KEPALA_LAB_TIK),
            user("kp_tkj", "Kaprog TKJ", UserRole.KAPROG, majorId = "m_tkj", majorCode = "TKJ"),
            user("kp_rpl", "Kaprog RPL", UserRole.KAPROG, majorId = "m_rpl", majorCode = "RPL"),
            user("staf_tkj", "Staf TKJ", UserRole.STAF_LAB, majorId = "m_tkj", majorCode = "TKJ", labs = listOf("TKJ1")),
            user("cw", "Creator", UserRole.CREATOR_WEB)
        )

        assertEquals(listOf("klab"), ReportSignatoryLinker.kepalaLabCandidates(users).map { it.id })
        assertEquals(listOf("kp_tkj"), ReportSignatoryLinker.kaprogCandidatesForMajor(majorTkj, users).map { it.id })
        assertEquals(listOf("kp_rpl"), ReportSignatoryLinker.kaprogCandidatesForMajor(majorRpl, users).map { it.id })
    }

    @Test
    fun `reconcileSignatory auto-links blank slots, replaces mismatched-role UIDs, and preserves valid linked accounts`() {
        val majorTkj = SchoolMajor(id = "m_tkj", code = "TKJ", name = "TKJ")
        val majorRpl = SchoolMajor(id = "m_rpl", code = "RPL", name = "RPL")
        val users = listOf(
            user("klab_real", "Bpk. Kepala Lab", UserRole.KEPALA_LAB_TIK, nip = "198001", position = "Kepala Lab TIK"),
            user("kp_tkj", "Ibu Kaprog TKJ", UserRole.KAPROG, majorId = "m_tkj", majorCode = "TKJ", nip = "198502", position = "Kaprog TKJ"),
            user("staf_wrong", "Staf Nyasar", UserRole.STAF_LAB, majorId = "m_rpl", majorCode = "RPL", labs = listOf("RPL1"))
        )

        val current = SystemReportSignatory(
            headOfLabUid = "", // blank -> auto-link to klab_real
            kaprogSignatories = mapOf(
                "m_tkj" to ReportSignatoryPerson(uid = "", name = "Manual Lama", nip = ""), // blank -> auto-link to kp_tkj
                "m_rpl" to ReportSignatoryPerson(uid = "staf_wrong", name = "Staf Nyasar", nip = "999") // wrong role -> cleared since no RPL Kaprog exists
            )
        )

        val reconciled = ReportSignatoryLinker.reconcileSignatory(current, listOf(majorTkj, majorRpl), users)
        assertTrue(ReportSignatoryLinker.hasSignatoryChanges(current, reconciled))

        assertEquals("klab_real", reconciled.headOfLabUid)
        assertEquals("Bpk. Kepala Lab", reconciled.headOfLabName)
        assertEquals("198001", reconciled.headOfLabNip)

        val tkjLinked = reconciled.kaprogSignatories["m_tkj"]!!
        assertEquals("kp_tkj", tkjLinked.uid)
        assertEquals("Ibu Kaprog TKJ", tkjLinked.name)
        assertEquals("198502", tkjLinked.nip)

        val rplCleared = reconciled.kaprogSignatories["m_rpl"]!!
        assertEquals("", rplCleared.uid)

        // Running again on already-reconciled signatory is idempotent
        val secondPass = ReportSignatoryLinker.reconcileSignatory(reconciled, listOf(majorTkj, majorRpl), users)
        assertFalse(ReportSignatoryLinker.hasSignatoryChanges(reconciled, secondPass))
    }

    @Test
    fun `reconcileLabManager auto-links assigned staf_lab and clears invalid role UIDs`() {
        val users = listOf(
            user("staf_tkj1", "Adi Staf", UserRole.STAF_LAB, labs = listOf("TKJ1"), nip = "199201", position = "Staf Lab TKJ 1"),
            user("klab", "Kepala", UserRole.KEPALA_LAB_TIK, labs = listOf("TKJ1", "TKJ2"))
        )

        val unlinkedLab = Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", picUserId = "")
        val linked = ReportSignatoryLinker.reconcileLabManager(unlinkedLab, users)
        assertTrue(ReportSignatoryLinker.hasLabManagerChanges(unlinkedLab, linked))
        assertEquals("staf_tkj1", linked.picUserId)
        assertEquals("Adi Staf", linked.picName)
        assertEquals("199201", linked.picNip)

        // Lab with a Kepala Lab erroneously saved as picUserId & no staf_lab assigned to TKJ2 -> clears picUserId
        val mismatchedLab = Lab(id = "TKJ2", code = "TKJ2", name = "Lab TKJ 2", picUserId = "klab", picName = "Kepala")
        val cleared = ReportSignatoryLinker.reconcileLabManager(mismatchedLab, users)
        assertEquals("", cleared.picUserId)
    }

    @Test
    fun `reconcile functions are safe no-ops when user list is empty`() {
        val currentSig = SystemReportSignatory(headOfLabUid = "existing_uid", headOfLabName = "Existing")
        val currentLab = Lab(id = "TKJ1", code = "TKJ1", picUserId = "existing_staf")

        assertEquals(currentSig, ReportSignatoryLinker.reconcileSignatory(currentSig, emptyList(), emptyList()))
        assertEquals(currentLab, ReportSignatoryLinker.reconcileLabManager(currentLab, emptyList()))
    }
}
