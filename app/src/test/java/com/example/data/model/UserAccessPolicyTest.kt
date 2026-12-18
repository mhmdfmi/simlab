package com.example.data.model

import com.example.domain.shared.MultiMajorScopePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.data.model.access.AccessRequest
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.model.shared.Lab

class UserAccessPolicyTest {

    @Test
    fun `permanent creator web is always active approved with global access`() {
        val creator = UserProfile(
            id = "creator-1",
            email = "muhamadfahmi3240@gmail.com",
            name = "Fahmi",
            role = UserRole.CREATOR_WEB.code,
            status = "",
            isSystemOwner = true
        )

        assertTrue(creator.isPermanentCreatorWeb)
        assertTrue(creator.isActiveApproved)
        assertFalse(creator.isPendingApproval)
        assertFalse(creator.isRejected)
        assertEquals(UserProfile.STATUS_ACTIVE, creator.effectiveStatus)
        assertTrue(creator.hasGlobalLabAccess)
        assertTrue(creator.canManageUsers)
        val tkjLab = Lab(id = "TKJ1", code = "TKJ1", majorId = "MAJOR_TKJ", majorCode = "TKJ")
        assertTrue(creator.hasLabScope(tkjLab))
        assertEquals(listOf(tkjLab), MultiMajorScopePolicy.scopedLabsForUser(creator, listOf(tkjLab)))
        assertEquals(null, MultiMajorScopePolicy.scopedLabCodesForUser(creator, listOf(tkjLab)))
        assertTrue(MultiMajorScopePolicy.canUserApproveInLab(creator, tkjLab))
    }

    @Test
    fun `pending approval stranger is isolated from all admin and lab scopes`() {
        val stranger = UserProfile(
            id = "stranger-1",
            email = "asing@gmail.com",
            name = "Pemohon",
            role = UserProfile.ROLE_PENDING,
            status = UserProfile.STATUS_PENDING_APPROVAL,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1"),
            requestedAtMs = 1_000L,
            expiresAtMs = 1_000L + UserProfile.APPROVAL_WINDOW_MS
        )

        assertTrue(stranger.isPendingApproval)
        assertFalse(stranger.isActiveApproved)
        assertFalse(stranger.isRejected)
        assertFalse(stranger.canManageUsers)
        assertFalse(stranger.hasLabScope("TKJ1"))
        assertFalse(stranger.canAdminLab("TKJ1"))
        assertEquals("Menunggu ACC", stranger.effectiveRoleShortLabel())

        val tkjLab = Lab(id = "TKJ1", code = "TKJ1", majorId = "MAJOR_TKJ", majorCode = "TKJ")
        assertFalse(stranger.hasLabScope(tkjLab))
        assertFalse(MultiMajorScopePolicy.canUserApproveInLab(stranger, tkjLab))
        assertTrue(MultiMajorScopePolicy.scopedLabsForUser(stranger, listOf(tkjLab)).isEmpty())
        assertTrue(MultiMajorScopePolicy.scopedLabCodesForUser(stranger, listOf(tkjLab))!!.isEmpty())
    }

    @Test
    fun `legacy active staff without status field retains scoped lab access`() {
        val legacyStaff = UserProfile(
            id = "legacy-1",
            email = "staf.tkj@smk.sch.id",
            name = "Staf Legacy",
            role = UserRole.STAF_LAB.code,
            status = "",
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )

        assertTrue(legacyStaff.isActiveApproved)
        assertFalse(legacyStaff.isPendingApproval)
        assertEquals(UserProfile.STATUS_ACTIVE, legacyStaff.effectiveStatus)
        assertTrue(legacyStaff.hasLabScope("TKJ1"))
        assertFalse(legacyStaff.hasLabScope("TKR1"))

        val tkjLab = Lab(id = "TKJ1", code = "TKJ1", majorId = "MAJOR_TKJ", majorCode = "TKJ")
        val tkrLab = Lab(id = "TKR1", code = "TKR1", majorId = "MAJOR_TKR", majorCode = "TKR")
        assertTrue(legacyStaff.hasLabScope(tkjLab))
        assertFalse(legacyStaff.hasLabScope(tkrLab))
        assertEquals(listOf(tkjLab), MultiMajorScopePolicy.scopedLabsForUser(legacyStaff, listOf(tkjLab, tkrLab)))
    }

    @Test
    fun `rejected or banned user loses all active privileges`() {
        val rejected = UserProfile(
            id = "rej-1",
            email = "rejected@gmail.com",
            role = UserRole.KAPROG.code,
            status = UserProfile.STATUS_REJECTED,
            assignedMajorId = "MAJOR_TKJ",
            assignedLabIds = listOf("TKJ1")
        )
        val banned = UserProfile(
            id = "ban-1",
            email = "banned@gmail.com",
            role = UserRole.KAPROG.code,
            status = UserProfile.STATUS_ACTIVE,
            banned = true,
            assignedMajorId = "MAJOR_TKJ",
            assignedLabIds = listOf("TKJ1")
        )

        assertTrue(rejected.isRejected)
        assertFalse(rejected.isActiveApproved)
        assertFalse(rejected.hasLabScope("TKJ1"))

        assertEquals(UserProfile.STATUS_BANNED, banned.effectiveStatus)
        assertFalse(banned.isActiveApproved)
        assertFalse(banned.hasLabScope("TKJ1"))
    }

    @Test
    fun `access request countdown and expiration helpers clamp cleanly`() {
        val req = AccessRequest(
            uid = "u1",
            email = "u1@gmail.com",
            displayName = "User 1",
            status = AccessRequest.STATUS_PENDING,
            requestedAtMs = 1_000_000L,
            expiresAtMs = 1_000_000L + 3_600_000L
        )
        assertEquals(3_600_000L, req.remainingMillis(1_000_000L))
        assertFalse(req.isExpired(1_000_000L))
        assertEquals(0L, req.remainingMillis(5_000_000L))
        assertTrue(req.isExpired(4_600_000L))
    }
}
