package com.example.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.example.data.repository.shared.FirestoreQueryUtils.safeObserve
import com.example.worker.CloudSyncWorker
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
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.shared.CloudSyncState
import com.example.data.repository.shared.SyncErrorCategory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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

    @Test
    fun nonHeartbeatPermissionDenied_survivesHeartbeatAndWriteAck_whileTransientClears() {
        CloudSyncMonitor.authStateProvider = { true }
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_sync_isolated")
        CloudSyncMonitor.applyHeartbeatSnapshot(fromCache = false, pending = false)
        val epochBeforeErrors = CloudSyncMonitor.resyncEpoch.value

        // 1) Transient UNAVAILABLE error enters SERVER_ERROR and clears when heartbeat recovers
        CloudSyncMonitor.reportServerError(
            error = FirebaseFirestoreException(
                "Service unavailable",
                FirebaseFirestoreException.Code.UNAVAILABLE
            ),
            sourceKey = "BookingRepo_Active"
        )
        assertEquals(CloudSyncState.SERVER_ERROR, CloudSyncMonitor.status.value.state)
        assertTrue(CloudSyncMonitor.status.value.lastError.contains("[BookingRepo_Active]"))

        CloudSyncMonitor.applyHeartbeatSnapshot(fromCache = false, pending = false)
        assertEquals(CloudSyncState.ONLINE_SYNCED, CloudSyncMonitor.status.value.state)
        assertEquals("", CloudSyncMonitor.status.value.lastError)

        // 2) Persistent non-heartbeat PERMISSION_DENIED must stay SERVER_ERROR across heartbeat & write acks
        CloudSyncMonitor.reportServerError(
            error = FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            sourceKey = "ProcurementRepo_CreatorRecent"
        )
        assertEquals(CloudSyncState.SERVER_ERROR, CloudSyncMonitor.status.value.state)
        assertEquals(
            "[ProcurementRepo_CreatorRecent] Missing or insufficient permissions.",
            CloudSyncMonitor.status.value.lastError
        )

        CloudSyncMonitor.applyHeartbeatSnapshot(fromCache = false, pending = false)
        CloudSyncMonitor.reportServerWriteSucceeded()
        assertEquals(CloudSyncState.SERVER_ERROR, CloudSyncMonitor.status.value.state)
        assertTrue(CloudSyncMonitor.status.value.lastError.contains("[ProcurementRepo_CreatorRecent]"))
        assertEquals(epochBeforeErrors, CloudSyncMonitor.resyncEpoch.value)

        // 3) When that specific stream emits data, reportStreamRecovered clears it without epoch thrash
        CloudSyncMonitor.reportStreamRecovered("ProcurementRepo_CreatorRecent")
        assertFalse(CloudSyncMonitor.hasStreamError("ProcurementRepo_CreatorRecent"))
        assertEquals(CloudSyncState.ONLINE_SYNCED, CloudSyncMonitor.status.value.state)
        assertEquals("", CloudSyncMonitor.status.value.lastError)
        assertEquals(epochBeforeErrors, CloudSyncMonitor.resyncEpoch.value)
    }

    @Test
    fun safeObserve_emissionClearsStreamError_and_duplicateSessionStartDoesNotBumpResyncEpoch() = runTest {
        CloudSyncMonitor.authStateProvider = { true }
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_user_stable")
        CloudSyncMonitor.applyHeartbeatSnapshot(fromCache = false, pending = false)
        val stableEpoch = CloudSyncMonitor.resyncEpoch.value

        // Calling onAuthenticatedSessionStarted again for same healthy session must NOT bump resyncEpoch
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_user_stable")
        assertEquals(stableEpoch, CloudSyncMonitor.resyncEpoch.value)

        // Pre-existing error on sourceKey is cleared cleanly when safeObserve emits
        CloudSyncMonitor.reportServerError(
            error = FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            sourceKey = "LabRepo_List"
        )
        assertTrue(CloudSyncMonitor.hasStreamError("LabRepo_List"))
        assertEquals(CloudSyncState.SERVER_ERROR, CloudSyncMonitor.status.value.state)

        val emitted = flow { emit(listOf("TKJ1")) }
            .safeObserve(
                fallback = emptyList(),
                logTag = "LabRepo_List",
                isAuthenticatedProvider = { true },
                tokenRefreshAction = { true }
            )
            .first()

        assertEquals(listOf("TKJ1"), emitted)
        assertFalse(CloudSyncMonitor.hasStreamError("LabRepo_List"))
        assertEquals(CloudSyncState.ONLINE_SYNCED, CloudSyncMonitor.status.value.state)
        assertEquals("", CloudSyncMonitor.status.value.lastError)
        assertEquals(stableEpoch, CloudSyncMonitor.resyncEpoch.value)
    }

    @Test
    fun safeFirestoreList_reportToSyncMonitorFalse_suppressesCloudSyncError_whileDefaultReports() = runTest {
        CloudSyncMonitor.authStateProvider = { true }
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_proc_isolation")
        CloudSyncMonitor.applyHeartbeatSnapshot(fromCache = false, pending = false)

        // (a) reportToSyncMonitor = false -> PERMISSION_DENIED emits emptyList(), calls onError, does NOT pollute CloudSyncMonitor
        var isolatedError: Throwable? = null
        val isolatedResult = flow<List<String>> {
            throw FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        }.safeFirestoreList(
            logTag = "ProcurementRepo_AwaitingScreen",
            maxRetries = 0L,
            reportToSyncMonitor = false,
            onError = { err -> isolatedError = err }
        ).first()

        assertEquals(emptyList<String>(), isolatedResult)
        assertTrue(isolatedError is FirebaseFirestoreException)
        assertEquals("", CloudSyncMonitor.status.value.lastError)
        assertFalse(CloudSyncMonitor.hasStreamError("ProcurementRepo_AwaitingScreen"))
        assertEquals(CloudSyncState.ONLINE_SYNCED, CloudSyncMonitor.status.value.state)

        // (b) Default parameter (reportToSyncMonitor = true) continues reporting to CloudSyncMonitor for other collections
        val defaultResult = flow<List<String>> {
            throw FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        }.safeFirestoreList(
            logTag = "InventoryRepo_Assets",
            maxRetries = 0L
        ).first()

        assertEquals(emptyList<String>(), defaultResult)
        assertTrue(CloudSyncMonitor.hasStreamError("InventoryRepo_Assets"))
        assertTrue(CloudSyncMonitor.status.value.lastError.contains("[InventoryRepo_Assets]"))
        assertEquals(CloudSyncState.SERVER_ERROR, CloudSyncMonitor.status.value.state)
    }

    @Test
    fun heartbeatAuthFailureAfterRefresh_haltsRetryLoops_preservesNonCache_and_capturesDiagnostics() {
        CloudSyncMonitor.authStateProvider = { true }
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_denied_user")
        val epochBeforeHalt = CloudSyncMonitor.resyncEpoch.value

        CloudSyncMonitor.reportHeartbeatAuthFailureAfterRefresh(
            error = FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            sourceKey = CloudSyncMonitor.KEY_WORKER,
            operation = "GET",
            documentPath = "system_config/app_state"
        )

        val status = CloudSyncMonitor.status.value
        assertEquals(CloudSyncState.SERVER_ERROR, status.state)
        assertFalse(status.isServingFromCache)
        assertTrue(status.heartbeatAuthHalted)
        assertEquals(SyncErrorCategory.PERMISSION_DENIED, status.errorCategory)
        assertEquals("PERMISSION_DENIED", status.errorCode)
        assertEquals("GET", status.errorOperation)
        assertEquals("system_config/app_state", status.errorDocumentPath)
        assertEquals(CloudSyncMonitor.KEY_WORKER, status.errorSourceKey)

        // Foregrounding or re-calling onAuthenticatedSessionStarted with the SAME UID must NOT wipe diagnostics or restart retry loops
        CloudSyncMonitor.onAppForegrounded(context, "uid_denied_user")
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_denied_user")
        assertTrue(CloudSyncMonitor.status.value.heartbeatAuthHalted)
        assertEquals(epochBeforeHalt, CloudSyncMonitor.resyncEpoch.value)
        assertEquals("system_config/app_state", CloudSyncMonitor.status.value.errorDocumentPath)

        // Switching to a different UID resets the auth halt cleanly
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_other_user")
        assertFalse(CloudSyncMonitor.status.value.heartbeatAuthHalted)
        assertEquals("", CloudSyncMonitor.status.value.lastError)
    }

    @Test
    fun backgroundSyncSuccess_clearsWorkerAndTransientErrors_butPreservesNamedNonHeartbeatPermissionDenied() {
        CloudSyncMonitor.authStateProvider = { true }
        CloudSyncMonitor.onAuthenticatedSessionStarted(context, "uid_mixed_errors")

        CloudSyncMonitor.reportServerError(
            error = FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            sourceKey = "InventoryRepo_Assets",
            operation = "LISTEN",
            documentPath = "assets"
        )
        CloudSyncMonitor.reportServerError(
            error = FirebaseFirestoreException(
                "Service unavailable",
                FirebaseFirestoreException.Code.UNAVAILABLE
            ),
            sourceKey = "BookingRepo_Active",
            operation = "LISTEN",
            documentPath = "bookings"
        )
        CloudSyncMonitor.reportHeartbeatAuthFailureAfterRefresh(
            error = FirebaseFirestoreException(
                "Auth expired",
                FirebaseFirestoreException.Code.UNAUTHENTICATED
            ),
            sourceKey = CloudSyncMonitor.KEY_WORKER,
            operation = "GET",
            documentPath = "system_config/app_state"
        )

        CloudSyncMonitor.reportBackgroundSyncSucceeded(context)

        assertFalse(CloudSyncMonitor.hasStreamError(CloudSyncMonitor.KEY_WORKER))
        assertFalse(CloudSyncMonitor.hasStreamError("BookingRepo_Active"))
        assertTrue(CloudSyncMonitor.hasStreamError("InventoryRepo_Assets"))
        assertEquals(CloudSyncState.SERVER_ERROR, CloudSyncMonitor.status.value.state)
        assertEquals("InventoryRepo_Assets", CloudSyncMonitor.status.value.errorSourceKey)
        assertEquals("PERMISSION_DENIED", CloudSyncMonitor.status.value.errorCode)
        assertEquals("assets", CloudSyncMonitor.status.value.errorDocumentPath)
    }

    @Test
    fun workerFailureDisposition_neverRetriesAuthOrPermission_and_retriesTransientWithinBound() {
        val permErr = FirebaseFirestoreException(
            "Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val unauthErr = FirebaseFirestoreException(
            "Unauthenticated",
            FirebaseFirestoreException.Code.UNAUTHENTICATED
        )
        val unavailableErr = FirebaseFirestoreException(
            "Unavailable",
            FirebaseFirestoreException.Code.UNAVAILABLE
        )

        assertEquals(
            CloudSyncWorker.WorkerFailureDisposition.FAIL_AUTH_OR_PERMISSION,
            CloudSyncWorker.classifyWorkerFailure(permErr, runAttemptCount = 0, isSignedIn = true)
        )
        assertEquals(
            CloudSyncWorker.WorkerFailureDisposition.FAIL_AUTH_OR_PERMISSION,
            CloudSyncWorker.classifyWorkerFailure(unauthErr, runAttemptCount = 0, isSignedIn = true)
        )
        assertEquals(
            CloudSyncWorker.WorkerFailureDisposition.RETRY_TRANSIENT,
            CloudSyncWorker.classifyWorkerFailure(unavailableErr, runAttemptCount = 1, isSignedIn = true)
        )
        assertEquals(
            CloudSyncWorker.WorkerFailureDisposition.FAIL_MAX_ATTEMPTS,
            CloudSyncWorker.classifyWorkerFailure(unavailableErr, runAttemptCount = 4, isSignedIn = true)
        )
        assertEquals(
            CloudSyncWorker.WorkerFailureDisposition.SUCCEED_SIGNED_OUT,
            CloudSyncWorker.classifyWorkerFailure(permErr, runAttemptCount = 0, isSignedIn = false)
        )
    }
}

