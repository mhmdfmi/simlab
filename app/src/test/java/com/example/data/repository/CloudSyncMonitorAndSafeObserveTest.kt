package com.example.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.FirestoreQueryUtils.safeObserve
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudSyncMonitorAndSafeObserveTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        com.example.worker.NetworkConnectivityMonitor.setOnlineOverrideForTesting(true)
        CloudSyncMonitor.resetForTesting()
        CloudSyncMonitor.disableFirestoreCallsForTesting = true
        CloudSyncMonitor.authStateProvider = { false }
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        CloudSyncMonitor.resetForTesting()
        com.example.worker.NetworkConnectivityMonitor.setOnlineOverrideForTesting(null)
    }

    @Test
    fun signOutSuppressesPermissionDenied_and_reloginStartsCleanSession() {
        CloudSyncMonitor.authStateProvider = { true }
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_user_a")
        val epochAfterLoginA = CloudSyncMonitor.resyncEpoch.value
        assertEquals(CloudSyncState.ONLINE_SYNCED, CloudSyncMonitor.status.value.state)
        assertFalse(CloudSyncMonitor.isSigningOutFlow.value)

        // User begins sign out -> teardown errors must NOT poison CloudSyncState with SERVER_ERROR
        CloudSyncMonitor.beginSignOut()
        CloudSyncMonitor.authStateProvider = { false }
        assertTrue(CloudSyncMonitor.isSigningOutFlow.value)

        CloudSyncMonitor.reportServerError(
            FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        )
        assertEquals("", CloudSyncMonitor.status.value.lastError)
        assertEquals(CloudSyncState.ONLINE_SYNCED, CloudSyncMonitor.status.value.state)

        CloudSyncMonitor.onSignedOut()
        assertFalse(CloudSyncMonitor.isSigningOutFlow.value)

        // Same or different account logs back in -> clean state & incremented resyncEpoch
        CloudSyncMonitor.authStateProvider = { true }
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_user_a")
        assertTrue(CloudSyncMonitor.resyncEpoch.value > epochAfterLoginA)
        assertEquals("", CloudSyncMonitor.status.value.lastError)
        assertEquals(CloudSyncState.ONLINE_SYNCED, CloudSyncMonitor.status.value.state)
    }

    @Test
    fun staleSessionErrorIsIgnored_and_backgroundResyncClearsServerError() {
        CloudSyncMonitor.authStateProvider = { true }
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_user_a")
        val oldSessionEpoch = CloudSyncMonitor.currentSessionEpoch()

        // Switch account
        CloudSyncMonitor.beginSignOut()
        CloudSyncMonitor.onSignedOut()
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_user_b")

        // Stale listener error tagged with old session epoch must be ignored
        CloudSyncMonitor.reportServerError(
            FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            expectedSessionEpoch = oldSessionEpoch
        )
        assertEquals("", CloudSyncMonitor.status.value.lastError)

        // Active session transient server error -> enters SERVER_ERROR
        CloudSyncMonitor.reportServerError(
            FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        )
        assertEquals(CloudSyncState.SERVER_ERROR, CloudSyncMonitor.status.value.state)
        val epochBeforeRecovery = CloudSyncMonitor.resyncEpoch.value

        // Periodic/background resync succeeds -> recovers ONLINE_SYNCED and bumps resyncEpoch
        CloudSyncMonitor.reportBackgroundSyncSucceeded(context)
        assertEquals("", CloudSyncMonitor.status.value.lastError)
        assertEquals(CloudSyncState.ONLINE_SYNCED, CloudSyncMonitor.status.value.state)
        assertTrue(CloudSyncMonitor.resyncEpoch.value > epochBeforeRecovery)
    }

    @Test
    fun safeObserve_retriesAuthPropagationPermissionDenied_thenSucceedsWithoutServerError() = runTest {
        CloudSyncMonitor.authStateProvider = { true }
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_auth_race")

        var attempts = 0
        var tokenRefreshes = 0
        val value = flow {
            attempts++
            if (attempts <= 2) {
                throw FirebaseFirestoreException(
                    "Missing or insufficient permissions.",
                    FirebaseFirestoreException.Code.PERMISSION_DENIED
                )
            }
            emit(listOf("Lab TKJ 1"))
        }.safeObserve(
            fallback = emptyList(),
            logTag = "TestRace",
            isAuthenticatedProvider = { true },
            tokenRefreshAction = {
                tokenRefreshes++
                true
            }
        ).first()

        assertEquals(listOf("Lab TKJ 1"), value)
        assertEquals(3, attempts)
        assertEquals(2, tokenRefreshes)
        assertEquals("", CloudSyncMonitor.status.value.lastError)
    }

    @Test
    fun safeObserve_whenSignedOut_doesNotRetryAndDoesNotReportServerError() = runTest {
        CloudSyncMonitor.authStateProvider = { false }
        var attempts = 0
        var tokenRefreshes = 0

        val value = flow<List<String>> {
            attempts++
            throw FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        }.safeObserve(
            fallback = emptyList(),
            logTag = "TestSignedOut",
            isAuthenticatedProvider = { false },
            tokenRefreshAction = {
                tokenRefreshes++
                true
            }
        ).first()

        assertEquals(emptyList<String>(), value)
        assertEquals(1, attempts)
        assertEquals(0, tokenRefreshes)
        assertEquals("", CloudSyncMonitor.status.value.lastError)
    }
}
