package com.example.data.repository

import androidx.credentials.CredentialManager
import androidx.test.core.app.ApplicationProvider
import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.ProcurementItem
import com.example.data.model.ProcurementPriority
import com.example.data.model.ProcurementRequest
import com.example.data.model.ProcurementStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.firebase.Timestamp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date

@Config(sdk = [34])
class ProcurementRepositoryAuthorizationTest : FirestoreEmulatorTestBase() {

    private val permCreatorEmail = "muhamadfahmi3240@gmail.com"
    private val stafTkjEmail = "staf.proc.auth@smk.sch.id"
    private val forgedCreatorEmail = "forged.sysadmin@smk.sch.id"

    @Before
    fun resetCloudSyncBefore() {
        CloudSyncMonitor.resetForTesting()
        CloudSyncMonitor.disableFirestoreCallsForTesting = true
        CloudSyncMonitor.authStateProvider = { auth.currentUser != null }
    }

    @After
    fun resetCloudSyncAfter() {
        CloudSyncMonitor.resetForTesting()
    }

    private suspend fun seedProcurementFixtures(creatorUid: String, suffix: String): Pair<String, String> {
        val now = Timestamp(Date(System.currentTimeMillis() - 3_000L))
        val tkjId = "proc_auth_${suffix}_tkj"
        val tkrId = "proc_auth_${suffix}_tkr"
        val tkjReq = ProcurementRequest(
            id = tkjId,
            requestNo = "PGJ-20261210-${suffix.take(4).uppercase()}1",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            majorId = "MAJOR_TKJ",
            majorCode = "TKJ",
            title = "Pengadaan Router TKJ $suffix",
            reason = "Praktikum routing",
            priority = ProcurementPriority.HIGH.code,
            items = listOf(
                ProcurementItem(
                    name = "MikroTik",
                    category = "Jaringan",
                    quantity = 2,
                    unit = "unit",
                    estUnitPrice = 1_000_000L
                )
            ),
            status = ProcurementStatus.SUBMITTED.code,
            createdBy = creatorUid,
            createdByName = "Creator",
            createdByRole = UserRole.CREATOR_WEB.code,
            submittedAt = now,
            createdAt = now,
            updatedAt = now
        )
        val tkrReq = tkjReq.copy(
            id = tkrId,
            requestNo = "PGJ-20261210-${suffix.take(4).uppercase()}2",
            labId = "TKR1",
            labName = "Lab TKR 1",
            majorId = "MAJOR_TKR",
            majorCode = "TKR",
            title = "Pengadaan Scanner TKR $suffix",
            status = ProcurementStatus.SUBMITTED.code
        )
        firestore.collection("labs").document("TKJ1").set(
            mapOf(
                "code" to "TKJ1",
                "name" to "Lab TKJ 1",
                "capacity" to 36,
                "majorId" to "MAJOR_TKJ",
                "majorCode" to "TKJ",
                "isSharedRoom" to false,
                "isActive" to true
            )
        ).await()
        firestore.collection("labs").document("TKR1").set(
            mapOf(
                "code" to "TKR1",
                "name" to "Lab TKR 1",
                "capacity" to 30,
                "majorId" to "MAJOR_TKR",
                "majorCode" to "TKR",
                "isSharedRoom" to false,
                "isActive" to true
            )
        ).await()
        firestore.collection("procurement_requests").document(tkjId).set(tkjReq).await()
        firestore.collection("procurement_requests").document(tkrId).set(tkrReq).await()
        return tkjId to tkrId
    }

    private fun setEmailVerifiedInEmulator(uid: String, verified: Boolean) {
        val url = URL(
            "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/projects/demo-no-project/accounts:update?key=fake-api-key-for-emulator"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 3000
            readTimeout = 3000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer owner")
        }
        val payload = """{"localId":"$uid","emailVerified":$verified}"""
        conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        val status = conn.responseCode
        conn.disconnect()
        check(status in 200..299) { "Failed to update emailVerified=$verified for $uid (HTTP $status)" }
    }

    @Test
    fun verifiedPermanentCreator_observeRecentAndObserveForUser_succeedsAcrossLabsWithoutSyncError() = runBlocking {
        val creatorUid = signInTestUser(permCreatorEmail)
        val authRepo = AuthRepository(firestore)
        val syncResult = withTimeout(TIMEOUT_MS) { authRepo.syncUserProfileWithResult() }
        assertTrue(syncResult is ProfileSyncResult.Success)
        val profile = (syncResult as ProfileSyncResult.Success).profile
        assertTrue(profile.isPermanentCreatorWeb)
        assertTrue(profile.hasVerifiedGlobalCreatorToken)

        val (tkjId, tkrId) = withTimeout(TIMEOUT_MS) { seedProcurementFixtures(creatorUid, "t1") }

        val repo = ProcurementRepository(firestore)
        assertTrue(repo.canExecuteGlobalProcurementQuery(profile))

        val recent = withTimeout(TIMEOUT_MS) {
            repo.observeRecentForCreator().first { list ->
                list.any { it.id == tkjId } && list.any { it.id == tkrId }
            }
        }
        assertTrue(recent.any { it.labId == "TKJ1" })
        assertTrue(recent.any { it.labId == "TKR1" })

        val forUser = withTimeout(TIMEOUT_MS) {
            repo.observeForUser(profile, allowedLabIds = listOf("ALL"), labIdFilter = "ALL").first { list ->
                list.any { it.id == tkjId } && list.any { it.id == tkrId }
            }
        }
        assertTrue(forUser.size >= 2)
        assertFalse(CloudSyncMonitor.hasStreamError("ProcurementRepo_CreatorRecent"))
        assertEquals("", CloudSyncMonitor.status.value.lastError)
    }

    @Test
    fun unverifiedPermanentCreator_blockedFromGlobalQuery_andSyncReportsDenied() = runBlocking {
        val creatorUid = signInTestUser(permCreatorEmail)
        setEmailVerifiedInEmulator(creatorUid, false)
        val user = checkNotNull(auth.currentUser)
        user.reload().await()
        user.getIdToken(true).await()
        assertFalse(user.isEmailVerified)

        val unverifiedProfile = UserProfile(
            id = creatorUid,
            email = permCreatorEmail,
            role = UserRole.CREATOR_WEB.code,
            status = UserProfile.STATUS_ACTIVE,
            isAuthTokenVerified = true,
            authTokenEmail = permCreatorEmail,
            isAuthEmailVerified = false
        )
        assertFalse(unverifiedProfile.isPermanentCreatorWeb)
        assertFalse(unverifiedProfile.hasVerifiedGlobalCreatorToken)

        val repo = ProcurementRepository(firestore)
        assertFalse(repo.canExecuteGlobalProcurementQuery(unverifiedProfile))

        val recent = withTimeout(TIMEOUT_MS) { repo.observeRecentForCreator().first() }
        assertTrue(recent.isEmpty())
        assertTrue(CloudSyncMonitor.hasStreamError("ProcurementRepo_CreatorRecent"))
        assertTrue(CloudSyncMonitor.status.value.lastError.contains("PERMISSION_DENIED"))

        val forUser = withTimeout(TIMEOUT_MS) {
            repo.observeForUser(unverifiedProfile, allowedLabIds = listOf("TKJ1"), labIdFilter = "ALL").first()
        }
        assertTrue(forUser.isEmpty())

        // Restore verified state for any subsequent test user reuse
        setEmailVerifiedInEmulator(creatorUid, true)
    }

    @Test
    fun localForgedSysadminClaim_cannotExecuteGlobalProcurementQuery() = runBlocking {
        val forgedUid = signInTestUser(forgedCreatorEmail)
        val forgedProfile = UserProfile(
            id = forgedUid,
            email = permCreatorEmail, // Spoofed email field in Firestore document
            role = UserRole.CREATOR_WEB.code,
            status = UserProfile.STATUS_ACTIVE,
            assignedLabIds = listOf("ALL"),
            hasSysadminClaim = true,
            isAuthTokenVerified = true,
            authTokenEmail = forgedCreatorEmail,
            isAuthEmailVerified = true
        )
        assertFalse(forgedProfile.isPermanentCreatorWeb)
        assertFalse(forgedProfile.hasVerifiedGlobalCreatorToken)

        val repo = ProcurementRepository(firestore)
        assertFalse(repo.canExecuteGlobalProcurementQuery(forgedProfile))

        val recent = withTimeout(TIMEOUT_MS) { repo.observeRecentForCreator().first() }
        assertTrue(recent.isEmpty())
        assertTrue(CloudSyncMonitor.hasStreamError("ProcurementRepo_CreatorRecent"))

        val scoped = withTimeout(TIMEOUT_MS) {
            repo.observeForUser(forgedProfile, allowedLabIds = listOf("ALL"), labIdFilter = "ALL").first()
        }
        assertTrue(scoped.isEmpty())
    }

    @Test
    fun nonPermanentUsers_scopedToAssignedLabsOnly_andAccountSwitchDropsGlobalAccess() = runBlocking {
        // 1. Ensure non-permanent user exists in Auth emulator, then provision Firestore profile as Permanent Creator
        val stafUid = signInTestUser(stafTkjEmail)
        auth.signOut()

        val creatorUid = signInTestUser(permCreatorEmail)
        val authRepo = AuthRepository(firestore)
        val creatorProfile = withTimeout(TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertTrue(creatorProfile.isPermanentCreatorWeb)
        val suffix = java.util.UUID.randomUUID().toString().take(6)
        val (tkjId, tkrId) = withTimeout(TIMEOUT_MS) { seedProcurementFixtures(creatorUid, suffix) }
        firestore.collection("users").document(stafUid).set(
            mapOf(
                "email" to stafTkjEmail,
                "name" to "Staf TKJ Auth",
                "role" to UserRole.STAF_LAB.code,
                "status" to UserProfile.STATUS_ACTIVE,
                "assignedMajorId" to "MAJOR_TKJ",
                "assignedMajorCode" to "TKJ",
                "assignedLabIds" to listOf("TKJ1"),
                "banned" to false
            )
        ).await()

        val repo = ProcurementRepository(firestore)
        val creatorDocs = withTimeout(TIMEOUT_MS) {
            repo.observeForUser(creatorProfile, allowedLabIds = emptyList(), labIdFilter = "ALL").first { list ->
                list.any { it.id == tkjId } && list.any { it.id == tkrId }
            }
        }
        assertTrue(creatorDocs.any { it.labId == "TKR1" })

        // 2. Account switch: sign out & sign in as non-permanent active staf_lab assigned to TKJ1 only
        val credentialManager = CredentialManager.create(ApplicationProvider.getApplicationContext())
        val signedOut = CompletableDeferred<Unit>()
        authRepo.signOut(credentialManager = credentialManager, scope = this, context = null) {
            signedOut.complete(Unit)
        }
        withTimeout(TIMEOUT_MS) { signedOut.await() }
        signInTestUser(stafTkjEmail)

        val stafSync = withTimeout(TIMEOUT_MS) { authRepo.syncUserProfileWithResult() }
        assertTrue(stafSync is ProfileSyncResult.Success)
        val stafProfile = (stafSync as ProfileSyncResult.Success).profile
        assertFalse(stafProfile.isPermanentCreatorWeb)
        assertFalse(repo.canExecuteGlobalProcurementQuery(stafProfile))

        // Allowed lab (case-insensitive filter) succeeds and returns only TKJ1
        val stafDocs = withTimeout(TIMEOUT_MS) {
            repo.observeForUser(stafProfile, allowedLabIds = listOf("TKJ1", "TKR1"), labIdFilter = "tkj1").first {
                it.any { req -> req.id == tkjId }
            }
        }
        assertTrue(stafDocs.all { it.labId == "TKJ1" })
        assertFalse(stafDocs.any { it.labId == "TKR1" })

        // Requesting unassigned lab returns emptyList without hitting Firestore with TKR1 query
        val unassignedFilterDocs = withTimeout(TIMEOUT_MS) {
            repo.observeForUser(stafProfile, allowedLabIds = listOf("TKJ1"), labIdFilter = "TKR1").first()
        }
        assertTrue(unassignedFilterDocs.isEmpty())

        // Unapproved / empty / ALL / banned profiles receive emptyList safely without Firestore errors
        val blockedProfiles = listOf(
            stafProfile.copy(assignedLabIds = emptyList()),
            stafProfile.copy(assignedLabIds = listOf("ALL")),
            stafProfile.copy(status = UserProfile.STATUS_PENDING_APPROVAL),
            stafProfile.copy(status = UserProfile.STATUS_REJECTED),
            stafProfile.copy(banned = true)
        )
        for (blocked in blockedProfiles) {
            val result = withTimeout(TIMEOUT_MS) {
                repo.observeForUser(blocked, allowedLabIds = listOf("TKJ1"), labIdFilter = "TKJ1").first()
            }
            assertTrue("Expected emptyList for blocked profile $blocked", result.isEmpty())
        }
        assertEquals("", CloudSyncMonitor.status.value.lastError)
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
