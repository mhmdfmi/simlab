package com.example.data.repository

import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.example.data.repository.access.AuthRepository
import com.example.data.repository.access.ProfileSyncResult
import com.example.data.repository.shared.FirestoreProvider

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuthProfileSyncResultTest {

    private fun sampleProfile(): UserProfile = UserProfile(
        id = "uid_123",
        email = "staf@smk.sch.id",
        name = "Staf Lab",
        role = UserRole.STAF_LAB.code,
        status = UserProfile.STATUS_ACTIVE,
        assignedMajorId = "MAJOR_TKJ",
        assignedMajorCode = "TKJ",
        assignedLabIds = listOf("TKJ1")
    )

    @Test
    fun runSyncWithRetries_returnsSuccessImmediately() = runTest {
        val profile = sampleProfile()
        val result = AuthRepository.runSyncWithRetries(timeoutMs = 5_000L) {
            profile
        }
        assertEquals(ProfileSyncResult.Success(profile), result)
    }

    @Test
    fun runSyncWithRetries_retriesTransientFailureThenSucceeds() = runTest {
        val profile = sampleProfile()
        var refreshCalls = 0
        var attempts = 0

        val result = AuthRepository.runSyncWithRetries(
            timeoutMs = 5_000L,
            maxAttempts = 3,
            onRetryRefreshToken = { _, _ -> refreshCalls++ },
            attemptBlock = { attempt ->
                attempts = attempt
                if (attempt < 2) {
                    throw FirebaseFirestoreException(
                        "Server unavailable",
                        FirebaseFirestoreException.Code.UNAVAILABLE
                    )
                }
                profile
            }
        )

        assertEquals(ProfileSyncResult.Success(profile), result)
        assertEquals(2, attempts)
        assertEquals(1, refreshCalls)
    }

    @Test
    fun runSyncWithRetries_returnsFailureAfterExhaustingPermissionDeniedRetries() = runTest {
        var attempts = 0
        var refreshCalls = 0

        val result = AuthRepository.runSyncWithRetries(
            timeoutMs = 5_000L,
            maxAttempts = 3,
            onRetryRefreshToken = { _, _ -> refreshCalls++ },
            attemptBlock = { attempt ->
                attempts = attempt
                throw FirebaseFirestoreException(
                    "Missing or insufficient permissions.",
                    FirebaseFirestoreException.Code.PERMISSION_DENIED
                )
            }
        )

        assertTrue(result is ProfileSyncResult.Failure)
        val failure = result as ProfileSyncResult.Failure
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, failure.firestoreCode)
        assertTrue(failure.reason.contains("PERMISSION_DENIED"))
        assertEquals(3, attempts)
        assertEquals(2, refreshCalls)
    }

    @Test
    fun runSyncWithRetries_returnsTimeoutWhenOperationExceedsLimitWithoutNonCancellableBlock() = runTest {
        val result = AuthRepository.runSyncWithRetries(
            timeoutMs = 150L,
            maxAttempts = 3,
            attemptBlock = {
                delay(5_000L)
                sampleProfile()
            }
        )

        assertEquals(ProfileSyncResult.Timeout, result)
    }

    @Test
    fun runSyncWithRetries_recoversFromTerminatedFirestoreClientError() = runTest {
        val profile = sampleProfile()
        var attempts = 0
        var terminatedRecoverCalls = 0
        var tokenRefreshCalls = 0

        val result = AuthRepository.runSyncWithRetries(
            timeoutMs = 5_000L,
            maxAttempts = 3,
            onRetryRefreshToken = { _, _ -> tokenRefreshCalls++ },
            onRetryTerminatedClient = { terminatedRecoverCalls++ },
            attemptBlock = { attempt ->
                attempts = attempt
                if (attempt == 1) {
                    throw RuntimeException(
                        IllegalStateException("The client has already been terminated")
                    )
                }
                profile
            }
        )

        assertEquals(ProfileSyncResult.Success(profile), result)
        assertEquals(2, attempts)
        assertEquals(1, terminatedRecoverCalls)
        assertEquals(0, tokenRefreshCalls)
        assertTrue(
            FirestoreProvider.isTerminatedClientError(
                RuntimeException(IllegalStateException("The client has already been terminated"))
            )
        )
    }

    @Test
    fun runBoundedSignOutCleanup_boundsHangingCallbacksAndContinuesOnFailures() = runTest {
        var localStateCleared = false
        AuthRepository.runBoundedSignOutCleanup(
            stepTimeoutMs = 100L,
            clearSubscriptions = {
                delay(10_000L)
            },
            clearCredentials = {
                throw IllegalStateException("Play Services unavailable")
            },
            clearLocalState = {
                localStateCleared = true
            }
        )
        assertTrue(localStateCleared)
    }

    @Test
    fun deferredFirestoreCacheWipe_marksCancelsAndDeletesOnlyFirestoreFiles() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        FirestoreProvider.markCacheWipeOnNextLaunch(context)
        assertTrue(FirestoreProvider.isPendingCacheWipeMarked(context))

        FirestoreProvider.cancelPendingCacheWipe(context)
        assertTrue(!FirestoreProvider.isPendingCacheWipeMarked(context))

        val tempDir = java.nio.file.Files.createTempDirectory("simlab_db_test").toFile()
        try {
            val fsMain = java.io.File(tempDir, "firestore.%2Fprojects%2Fp%2Fdatabases%2Fd").apply { writeText("x") }
            val fsWal = java.io.File(tempDir, "firestore.%2Fprojects%2Fp%2Fdatabases%2Fd-wal").apply { writeText("x") }
            val workDb = java.io.File(tempDir, "androidx.work.workdb").apply { writeText("keep") }

            val deleted = FirestoreProvider.deleteFirestoreSqliteFiles(tempDir)
            assertEquals(2, deleted)
            assertTrue(!fsMain.exists())
            assertTrue(!fsWal.exists())
            assertTrue(workDb.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun localCrashRecorder_detectsSqliteReadonlyDbMovedReports() {
        val sample = """
            === SIMLAB CRASH REPORT ===
            Summary: java.lang.RuntimeException: Internal error in Cloud Firestore (26.5.0).
            Caused by: android.database.sqlite.SQLiteReadOnlyDatabaseException: attempt to write a readonly database (code 1032 SQLITE_READONLY_DBMOVED)
        """.trimIndent()
        assertTrue(com.example.util.LocalCrashRecorder.isDatabaseMovedOrReadOnlyReport(sample))
        assertTrue(!com.example.util.LocalCrashRecorder.isDatabaseMovedOrReadOnlyReport("NullPointerException"))
    }
}
