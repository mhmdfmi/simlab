package com.example.domain

import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.ui.navigation.SimlabNavDestination
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.domain.shared.AccessAction
import com.example.domain.shared.AccessPolicy

class AccessPolicyTest {

    private fun activeUser(
        role: UserRole,
        email: String = "user@smk.sch.id",
        assignedMajorId: String = "MAJOR_TKJ",
        assignedMajorCode: String = "TKJ",
        assignedLabIds: List<String> = listOf("TKJ1"),
        banned: Boolean = false,
        status: String = UserProfile.STATUS_ACTIVE,
        hasSysadminClaim: Boolean = false
    ) = UserProfile(
        id = "uid-${role.code}",
        email = email,
        name = "Test User",
        role = role.code,
        status = status,
        assignedMajorId = assignedMajorId,
        assignedMajorCode = assignedMajorCode,
        assignedLabIds = assignedLabIds,
        banned = banned,
        hasSysadminClaim = hasSysadminClaim
    )

    @Test
    fun `unauthenticated banned or pending users are denied all destinations and actions`() {
        val pendingUser = activeUser(
            role = UserRole.STAF_LAB,
            status = UserProfile.STATUS_PENDING_APPROVAL
        )
        val bannedUser = activeUser(
            role = UserRole.KEPALA_LAB_TIK,
            banned = true
        )

        listOf(null, pendingUser, bannedUser).forEach { user ->
            SimlabNavDestination.entries.forEach { dest ->
                assertFalse("Expected $dest hidden for $user", AccessPolicy.canSee(dest, user))
            }
            AccessAction.entries.forEach { action ->
                assertFalse("Expected $action denied for $user", AccessPolicy.canAct(action, user, "TKJ1"))
            }
            assertFalse(AccessPolicy.isPersonalAuditOnly(user))
        }
    }

    @Test
    fun `sysadmin claim or permanent email grants full destinations and actions`() {
        val claimSysadmin = activeUser(
            role = UserRole.CREATOR_WEB,
            email = "sysadmin-claim@smk.sch.id",
            assignedMajorId = "",
            assignedMajorCode = "",
            assignedLabIds = emptyList(),
            hasSysadminClaim = true
        )
        val permEmailSysadmin = activeUser(
            role = UserRole.STAF_LAB,
            email = "muhamadfahmi3240@gmail.com",
            assignedLabIds = emptyList()
        )

        listOf(claimSysadmin, permEmailSysadmin).forEach { admin ->
            SimlabNavDestination.entries.forEach { dest ->
                assertTrue("Expected $dest visible for sysadmin", AccessPolicy.canSee(dest, admin))
            }
            AccessAction.entries.forEach { action ->
                if (action == AccessAction.APPROVE_PROCUREMENT) {
                    assertFalse("Creator should NOT approve stage 1/2 ($action)", AccessPolicy.canAct(action, admin, "TKR1"))
                } else {
                    assertTrue("Expected $action allowed for sysadmin", AccessPolicy.canAct(action, admin, "TKR1"))
                }
            }
            assertFalse(AccessPolicy.isPersonalAuditOnly(admin))
        }
    }

    @Test
    fun `creator web role without sysadmin claim or permanent email cannot access admin screens`() {
        val unprivilegedCreator = activeUser(
            role = UserRole.CREATOR_WEB,
            email = "fake-creator@smk.sch.id",
            assignedLabIds = listOf("TKJ1"),
            hasSysadminClaim = false
        )

        assertFalse(AccessPolicy.canSee(SimlabNavDestination.USERS, unprivilegedCreator))
        assertFalse(AccessPolicy.canSee(SimlabNavDestination.SYSTEM_SETTINGS, unprivilegedCreator))
        assertFalse(AccessPolicy.canSee(SimlabNavDestination.BACKUP_RESTORE, unprivilegedCreator))
        assertTrue(AccessPolicy.canSee(SimlabNavDestination.DASHBOARD, unprivilegedCreator))

        assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_USERS, unprivilegedCreator))
        assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_CATEGORIES, unprivilegedCreator))
        assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_SYSTEM, unprivilegedCreator))
        assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_GLOBAL_ANNOUNCEMENTS, unprivilegedCreator))
    }

    @Test
    fun `staf lab has full operational CRUD and scoped analytics while document delete and lab audit stay restricted`() {
        val labs = listOf(
            Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "MAJOR_TKJ", majorCode = "TKJ"),
            Lab(id = "TKR1", code = "TKR1", name = "Lab TKR 1", majorId = "MAJOR_TKR", majorCode = "TKR")
        )
        val staf = activeUser(
            role = UserRole.STAF_LAB,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )

        assertTrue(AccessPolicy.canSee(SimlabNavDestination.ANALYTICS, staf))
        assertFalse(AccessPolicy.canSee(SimlabNavDestination.USERS, staf))
        assertFalse(AccessPolicy.canSee(SimlabNavDestination.SYSTEM_SETTINGS, staf))

        assertTrue(AccessPolicy.canSee(SimlabNavDestination.DASHBOARD, staf))
        assertTrue(AccessPolicy.canSee(SimlabNavDestination.INVENTORY, staf))
        assertTrue(AccessPolicy.canSee(SimlabNavDestination.BOOKING, staf))
        assertTrue(AccessPolicy.canSee(SimlabNavDestination.LOAN, staf))
        assertTrue(AccessPolicy.canSee(SimlabNavDestination.DOCUMENTS, staf))
        assertTrue(AccessPolicy.canSee(SimlabNavDestination.REPORTS, staf))
        assertTrue(AccessPolicy.canSee(SimlabNavDestination.STOCK_OPNAME, staf))
        assertTrue(AccessPolicy.canSee(SimlabNavDestination.MAINTENANCE, staf))
        assertTrue(AccessPolicy.canSee(SimlabNavDestination.AUDIT, staf))

        assertTrue(AccessPolicy.isPersonalAuditOnly(staf))

        assertTrue(AccessPolicy.canAct(AccessAction.VIEW_OWN_AUDIT_ONLY, staf))
        assertTrue(AccessPolicy.canAct(AccessAction.UPLOAD_DOCUMENT, staf, "TKJ1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.UPLOAD_DOCUMENT, staf, "TKR1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.UPLOAD_DOCUMENT, staf, "ALL", labs))

        assertFalse(AccessPolicy.canAct(AccessAction.VIEW_LAB_AUDIT, staf))
        assertFalse(AccessPolicy.canAct(AccessAction.EXPORT_AUDIT_LOGS, staf))
        assertTrue(AccessPolicy.canAct(AccessAction.VIEW_ANALYTICS, staf, "TKJ1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.VIEW_ANALYTICS, staf, "TKR1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.VIEW_ANALYTICS, staf, "ALL", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.DELETE_DOCUMENT, staf, "TKJ1", labs))

        val operationalActions = listOf(
            AccessAction.MANAGE_STOCK_OPNAME,
            AccessAction.MANAGE_MAINTENANCE,
            AccessAction.APPROVE_BOOKING,
            AccessAction.APPROVE_LOAN,
            AccessAction.APPROVE_DAMAGE_REPORT,
            AccessAction.MANAGE_ASSETS,
            AccessAction.DELETE_ASSET
        )
        operationalActions.forEach { action ->
            assertTrue("Expected $action allowed for Staf in TKJ1", AccessPolicy.canAct(action, staf, "TKJ1", labs))
            assertFalse("Expected $action denied for Staf in TKR1", AccessPolicy.canAct(action, staf, "TKR1", labs))
            assertFalse("Expected $action denied for Staf on ALL", AccessPolicy.canAct(action, staf, "ALL", labs))
        }
    }

    @Test
    fun `canOperateLab enforces role status scope and blocks global or unassigned labs`() {
        val tkjLab = Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "MAJOR_TKJ", majorCode = "TKJ")
        val tkrLab = Lab(id = "TKR1", code = "TKR1", name = "Lab TKR 1", majorId = "MAJOR_TKR", majorCode = "TKR")
        val labs = listOf(tkjLab, tkrLab)

        listOf(UserRole.STAF_LAB, UserRole.KEPALA_LAB_TIK, UserRole.KAPROG, UserRole.CREATOR_WEB).forEach { role ->
            val user = activeUser(role = role, assignedLabIds = listOf("TKJ1"))
            assertTrue(AccessPolicy.canOperateLab(user, tkjLab))
            assertTrue(AccessPolicy.canOperateLab(user, "TKJ1", labs))
            assertFalse(AccessPolicy.canOperateLab(user, tkrLab))
            assertFalse(AccessPolicy.canOperateLab(user, "TKR1", labs))
            assertFalse(AccessPolicy.canOperateLab(user, "ALL", labs))
            assertFalse(AccessPolicy.canOperateLab(user, "GLOBAL", labs))
        }

        val pendingStaf = activeUser(role = UserRole.STAF_LAB, status = UserProfile.STATUS_PENDING_APPROVAL)
        val bannedKepala = activeUser(role = UserRole.KEPALA_LAB_TIK, banned = true)
        val permCreator = activeUser(
            role = UserRole.CREATOR_WEB,
            email = "muhamadfahmi3240@gmail.com",
            assignedLabIds = emptyList()
        )
        assertFalse(AccessPolicy.canOperateLab(pendingStaf, tkjLab))
        assertFalse(AccessPolicy.canOperateLab(bannedKepala, tkjLab))
        assertTrue(AccessPolicy.canOperateLab(permCreator, tkrLab))
        assertTrue(AccessPolicy.canOperateLab(permCreator, "ALL", labs))

        val staf = activeUser(role = UserRole.STAF_LAB, assignedLabIds = listOf("TKJ1"))
        val attributed = AccessPolicy.withNonAdminOwnerAttribution(
            baseDetails = "Menghapus log shift",
            actor = staf,
            ownerUid = "other-uid",
            ownerName = "Budi"
        )
        assertTrue(attributed.contains("dilakukan oleh Test User (staf_lab) pada rekaman milik Budi"))
    }

    @Test
    fun `kepala lab and kaprog can manage scoped lab operations and analytics but not global admin`() {
        val labs = listOf(
            Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "MAJOR_TKJ", majorCode = "TKJ"),
            Lab(id = "TKR1", code = "TKR1", name = "Lab TKR 1", majorId = "MAJOR_TKR", majorCode = "TKR"),
            Lab(id = "AULA", code = "AULA", name = "Aula Bersama", majorId = Lab.SHARED_MAJOR_ID, majorCode = Lab.SHARED_MAJOR_CODE, isSharedRoom = true)
        )

        listOf(UserRole.KEPALA_LAB_TIK, UserRole.KAPROG).forEach { role ->
            val admin = activeUser(
                role = role,
                assignedMajorId = "MAJOR_TKJ",
                assignedMajorCode = "TKJ",
                assignedLabIds = listOf("TKJ1", "AULA")
            )

            assertTrue(AccessPolicy.canSee(SimlabNavDestination.ANALYTICS, admin))
            assertTrue(AccessPolicy.canSee(SimlabNavDestination.STOCK_OPNAME, admin))
            assertTrue(AccessPolicy.canSee(SimlabNavDestination.MAINTENANCE, admin))
            assertTrue(AccessPolicy.canSee(SimlabNavDestination.AUDIT, admin))
            assertFalse(AccessPolicy.canSee(SimlabNavDestination.USERS, admin))
            assertFalse(AccessPolicy.isPersonalAuditOnly(admin))

            assertTrue(AccessPolicy.canAct(AccessAction.VIEW_LAB_AUDIT, admin))
            assertTrue(AccessPolicy.canAct(AccessAction.EXPORT_AUDIT_LOGS, admin))
            assertTrue(AccessPolicy.canAct(AccessAction.APPROVE_BOOKING, admin, "TKJ1", labs))
            assertTrue(AccessPolicy.canAct(AccessAction.APPROVE_LOAN, admin, "TKJ1", labs))
            assertTrue(AccessPolicy.canAct(AccessAction.APPROVE_DAMAGE_REPORT, admin, "TKJ1", labs))
            assertTrue(AccessPolicy.canAct(AccessAction.MANAGE_ASSETS, admin, "TKJ1", labs))
            assertTrue(AccessPolicy.canAct(AccessAction.DELETE_ASSET, admin, "TKJ1", labs))
            assertTrue(AccessPolicy.canAct(AccessAction.DELETE_DOCUMENT, admin, "TKJ1", labs))
            assertTrue(AccessPolicy.canAct(AccessAction.VIEW_ANALYTICS, admin, "TKJ1", labs))

            // Cross-major/unassigned lab denied
            assertFalse(AccessPolicy.canAct(AccessAction.APPROVE_BOOKING, admin, "TKR1", labs))
            assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_ASSETS, admin, "TKR1", labs))
            assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_STOCK_OPNAME, admin, "TKR1", labs))

            // Shared room assigned to user is allowed
            assertTrue(AccessPolicy.canAct(AccessAction.APPROVE_BOOKING, admin, "AULA", labs))

            // Global sysadmin actions denied
            assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_USERS, admin))
            assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_SYSTEM, admin))
            assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_CATEGORIES, admin))
            assertFalse(AccessPolicy.canAct(AccessAction.MANAGE_GLOBAL_ANNOUNCEMENTS, admin))
        }
    }

    @Test
    fun `procurement access matrix enforces submit approve and screen separation across roles`() {
        val labs = listOf(
            Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "MAJOR_TKJ", majorCode = "TKJ"),
            Lab(id = "TKR1", code = "TKR1", name = "Lab TKR 1", majorId = "MAJOR_TKR", majorCode = "TKR")
        )
        val staf = activeUser(role = UserRole.STAF_LAB, assignedLabIds = listOf("TKJ1"))
        val kepala = activeUser(role = UserRole.KEPALA_LAB_TIK, assignedLabIds = listOf("TKJ1"))
        val kaprog = activeUser(role = UserRole.KAPROG, assignedLabIds = listOf("TKJ1"))
        val creator = activeUser(
            role = UserRole.CREATOR_WEB,
            email = "muhamadfahmi3240@gmail.com",
            assignedLabIds = emptyList()
        )
        val pending = activeUser(role = UserRole.STAF_LAB, status = UserProfile.STATUS_PENDING_APPROVAL)
        val banned = activeUser(role = UserRole.KAPROG, banned = true)

        // Screen visibility
        listOf(staf, kepala, kaprog, creator).forEach { user ->
            assertTrue(AccessPolicy.canSee(SimlabNavDestination.PROCUREMENT, user))
        }
        listOf(null, pending, banned).forEach { user ->
            assertFalse(AccessPolicy.canSee(SimlabNavDestination.PROCUREMENT, user))
        }

        // SUBMIT_PROCUREMENT: all 4 active roles in scoped lab; denied out-of-scope for non-creator
        listOf(staf, kepala, kaprog).forEach { op ->
            assertTrue(AccessPolicy.canAct(AccessAction.SUBMIT_PROCUREMENT, op, "TKJ1", labs))
            assertFalse(AccessPolicy.canAct(AccessAction.SUBMIT_PROCUREMENT, op, "TKR1", labs))
        }
        assertTrue(AccessPolicy.canAct(AccessAction.SUBMIT_PROCUREMENT, creator, "TKR1", labs))

        // APPROVE_PROCUREMENT: ONLY Kepala Lab & Kaprog in scoped lab (NOT Staf, NOT Creator!)
        assertTrue(AccessPolicy.canAct(AccessAction.APPROVE_PROCUREMENT, kepala, "TKJ1", labs))
        assertTrue(AccessPolicy.canAct(AccessAction.APPROVE_PROCUREMENT, kaprog, "TKJ1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.APPROVE_PROCUREMENT, kepala, "TKR1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.APPROVE_PROCUREMENT, kaprog, "TKR1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.APPROVE_PROCUREMENT, staf, "TKJ1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.APPROVE_PROCUREMENT, creator, "TKJ1", labs))

        // SCREEN_PROCUREMENT: ONLY permanent Creator Web
        assertTrue(AccessPolicy.canAct(AccessAction.SCREEN_PROCUREMENT, creator, "TKJ1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.SCREEN_PROCUREMENT, staf, "TKJ1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.SCREEN_PROCUREMENT, kepala, "TKJ1", labs))
        assertFalse(AccessPolicy.canAct(AccessAction.SCREEN_PROCUREMENT, kaprog, "TKJ1", labs))
    }
}
