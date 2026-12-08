package com.example.data.repository

import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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
}
