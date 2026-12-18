package com.example.data.repository.shared

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.example.worker.NetworkConnectivityMonitor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class CloudSyncState {
    ONLINE_SYNCED,
    SYNCING_PENDING_WRITES,
    OFFLINE_CACHE,
    SERVER_ERROR
}

enum class SyncErrorCategory {
    NONE,
    PERMISSION_DENIED,
    UNAUTHENTICATED,
    UNAVAILABLE,
    NETWORK,
    UNKNOWN;

    val isAuthOrPermission: Boolean
        get() = this == PERMISSION_DENIED || this == UNAUTHENTICATED
}

data class CloudSyncStatus(
    val isNetworkOnline: Boolean = true,
    val isServingFromCache: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val lastServerSyncAtMs: Long = 0L,
    val pendingWriteCountEstimate: Int = 0,
    val lastError: String = "",
    val errorCode: String = "",
    val errorCategory: SyncErrorCategory = SyncErrorCategory.NONE,
    val errorOperation: String = "",
    val errorDocumentPath: String = "",
    val errorSourceKey: String = "",
    val heartbeatAuthHalted: Boolean = false
) {
    val state: CloudSyncState
        get() = when {
            !isNetworkOnline -> CloudSyncState.OFFLINE_CACHE
            lastError.isNotBlank() -> CloudSyncState.SERVER_ERROR
            hasPendingWrites || pendingWriteCountEstimate > 0 -> CloudSyncState.SYNCING_PENDING_WRITES
            isServingFromCache && lastServerSyncAtMs == 0L -> CloudSyncState.OFFLINE_CACHE
            else -> CloudSyncState.ONLINE_SYNCED
        }

    val isOnlineRealtime: Boolean
        get() = state == CloudSyncState.ONLINE_SYNCED

    val isPendingUpload: Boolean
        get() = hasPendingWrites || pendingWriteCountEstimate > 0
}

/**
 * Monitors real-time Firebase Firestore connection & pending offline write queue status
 * alongside [NetworkConnectivityMonitor], cleanly scoped to Firebase Auth session transitions
 * with bounded exponential-backoff auto-recovery and foreground watchdog resync.
 */
object CloudSyncMonitor {

    private const val TAG = "CloudSyncMonitor"
    private const val KEY_DEFAULT = "default"
    private const val KEY_HEARTBEAT = "heartbeat"
    internal const val KEY_WORKER = "CloudSyncWorker"
    private const val PATH_HEARTBEAT_DOC = "system_config/app_state"
    private const val AUTO_RESYNC_WATCHDOG_INTERVAL_MS = 120_000L
    private const val AUTO_RESYNC_ERROR_INTERVAL_MS = 20_000L
    private const val MAX_AUTO_RECOVERY_ATTEMPTS = 5
    private val RECOVERY_BACKOFF_MS = longArrayOf(1_000L, 3_000L, 8_000L, 20_000L, 45_000L)

    private data class StreamErrorEntry(
        val message: String,
        val isPermissionDenied: Boolean,
        val category: SyncErrorCategory,
        val codeName: String,
        val operation: String,
        val documentPath: String,
        val recordedAtMs: Long
    ) {
        val isAuthOrPermission: Boolean
            get() = category.isAuthOrPermission || isPermissionDenied
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeStreamErrors = ConcurrentHashMap<String, StreamErrorEntry>()

    private val _status = MutableStateFlow(
        CloudSyncStatus(isNetworkOnline = NetworkConnectivityMonitor.isOnline.value)
    )
    val status: StateFlow<CloudSyncStatus> = _status.asStateFlow()

    private val _isSigningOutFlow = MutableStateFlow(false)
    val isSigningOutFlow: StateFlow<Boolean> = _isSigningOutFlow.asStateFlow()

    private val _resyncEpoch = MutableStateFlow(0L)
    val resyncEpoch: StateFlow<Long> = _resyncEpoch.asStateFlow()

    private val sessionEpoch = AtomicLong(0L)

    @Volatile
    private var started = false

    @Volatile
    private var authListenerRegistered = false

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var activeSessionUid: String? = null

    @Volatile
    private var heartbeatHealthy = false

    @Volatile
    private var heartbeatAuthRefreshAttempted = false

    @Volatile
    private var heartbeatAuthHalted = false

    @Volatile
    private var heartbeatRegistration: ListenerRegistration? = null

    @Volatile
    private var recoveryJob: Job? = null

    @Volatile
    private var watchdogJob: Job? = null

    @Volatile
    private var connectivityJob: Job? = null

    @Volatile
    @VisibleForTesting
    internal var authStateProvider: () -> Boolean = {
        runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
    }

    @Volatile
    @VisibleForTesting
    internal var disableFirestoreCallsForTesting: Boolean = false

    fun currentSessionEpoch(): Long = sessionEpoch.get()

    fun isSessionCurrentlyAuthenticated(): Boolean {
        if (_isSigningOutFlow.value) return false
        return !activeSessionUid.isNullOrBlank() || authStateProvider()
    }

    fun hasStreamError(sourceKey: String): Boolean {
        val cleanKey = sourceKey.trim()
        if (cleanKey.isBlank()) return false
        return activeStreamErrors.containsKey(cleanKey)
    }

    fun start(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }

        NetworkConnectivityMonitor.register(appCtx)
        registerFirebaseAuthListener(appCtx)

        connectivityJob?.cancel()
        connectivityJob = scope.launch {
            NetworkConnectivityMonitor.isOnline.collect { online ->
                if (online) {
                    activeStreamErrors.entries.removeIf { (_, entry) ->
                        entry.message.contains("offline", ignoreCase = true)
                    }
                }
                _status.update { current ->
                    current.withSyncedDiagnostics(isNetworkOnline = online)
                }
                if (online &&
                    isSessionCurrentlyAuthenticated() &&
                    !heartbeatAuthHalted &&
                    (!heartbeatHealthy || hasTransientOrHeartbeatError())
                ) {
                    scheduleAutoRecovery(appCtx, immediate = true)
                }
            }
        }

        startAutoResyncWatchdog(appCtx)

        val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        if (!currentUid.isNullOrBlank()) {
            onAuthenticatedSessionStarted(appCtx, currentUid)
        }
    }

    private fun registerFirebaseAuthListener(appCtx: Context) {
        if (authListenerRegistered) return
        runCatching {
            val auth = Firebase.auth
            authListenerRegistered = true
            auth.addAuthStateListener { firebaseAuth ->
                val user = firebaseAuth.currentUser
                if (user == null) {
                    onSignedOut()
                } else if (!_isSigningOutFlow.value &&
                    activeSessionUid == user.uid &&
                    !heartbeatHealthy &&
                    !heartbeatAuthHalted
                ) {
                    onAuthenticatedSessionStarted(appCtx, user.uid)
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "AuthStateListener belum dapat didaftarkan: ${err.message}")
        }
    }

    private fun startAutoResyncWatchdog(appCtx: Context) {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (true) {
                val hasRecoverableIssue = (!heartbeatHealthy || hasTransientOrHeartbeatError()) && !heartbeatAuthHalted
                val intervalMs = if (isSessionCurrentlyAuthenticated() && hasRecoverableIssue) {
                    AUTO_RESYNC_ERROR_INTERVAL_MS
                } else {
                    AUTO_RESYNC_WATCHDOG_INTERVAL_MS
                }
                delay(intervalMs)

                if (!isSessionCurrentlyAuthenticated() || !NetworkConnectivityMonitor.isOnline.value) {
                    continue
                }
                if (heartbeatAuthHalted) {
                    continue
                }
                val current = _status.value
                val staleSync = current.lastServerSyncAtMs == 0L ||
                    (System.currentTimeMillis() - current.lastServerSyncAtMs) >= AUTO_RESYNC_WATCHDOG_INTERVAL_MS
                if (hasTransientOrHeartbeatError() || !heartbeatHealthy || current.hasPendingWrites || staleSync) {
                    val forceRefresh = (activeStreamErrors[KEY_HEARTBEAT]?.isAuthOrPermission == true && !heartbeatAuthRefreshAttempted)
                    runRecoveryAttempt(
                        context = appCtx,
                        attempt = 0,
                        forceTokenRefresh = forceRefresh
                    )
                }
            }
        }
    }

    /**
     * Dipanggil tepat SEBELUM `FirebaseAuth.signOut()` agar seluruh listener Firestore
     * dihentikan terlebih dahulu dan tidak memicu false-positive `PERMISSION_DENIED`.
     */
    fun beginSignOut() {
        _isSigningOutFlow.value = true
        activeSessionUid = null
        heartbeatHealthy = false
        heartbeatAuthRefreshAttempted = false
        heartbeatAuthHalted = false
        sessionEpoch.incrementAndGet()
        activeStreamErrors.clear()
        recoveryJob?.cancel()
        recoveryJob = null
        detachHeartbeatListener()
        _status.update { current ->
            current.copy(
                isServingFromCache = false,
                hasPendingWrites = false,
                pendingWriteCountEstimate = 0
            ).withSyncedDiagnostics()
        }
    }

    fun onSignedOut() {
        _isSigningOutFlow.value = false
        activeSessionUid = null
        heartbeatHealthy = false
        heartbeatAuthRefreshAttempted = false
        heartbeatAuthHalted = false
        sessionEpoch.incrementAndGet()
        activeStreamErrors.clear()
        recoveryJob?.cancel()
        recoveryJob = null
        detachHeartbeatListener()
        _status.update { current ->
            current.copy(
                isServingFromCache = false,
                hasPendingWrites = false,
                pendingWriteCountEstimate = 0
            ).withSyncedDiagnostics()
        }
    }

    fun onAuthenticatedSessionStarted(context: Context, uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val appCtx = context.applicationContext
        appContextRef = appCtx

        val uidChanged = activeSessionUid != cleanUid
        if (!uidChanged && heartbeatAuthHalted) {
            return
        }

        val wasSameHealthyOrStartingSession = !_isSigningOutFlow.value &&
            !uidChanged &&
            (heartbeatHealthy || heartbeatRegistration != null) &&
            activeStreamErrors.isEmpty() &&
            _status.value.lastError.isBlank()

        _isSigningOutFlow.value = false
        FirestoreProvider.cancelPendingCacheWipe(appCtx)
        activeSessionUid = cleanUid

        if (!wasSameHealthyOrStartingSession || uidChanged) {
            heartbeatHealthy = false
            heartbeatAuthRefreshAttempted = false
            heartbeatAuthHalted = false
            activeStreamErrors.clear()
            sessionEpoch.incrementAndGet()
            _resyncEpoch.update { it + 1L }
            _status.update { current ->
                current.copy(isServingFromCache = false).withSyncedDiagnostics()
            }
            attachHeartbeatListener(appCtx)
            if (NetworkConnectivityMonitor.isOnline.value) {
                scheduleAutoRecovery(appCtx, immediate = true)
            }
        }
    }

    fun onAppForegrounded(context: Context, uid: String) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (_isSigningOutFlow.value) return
        if (activeSessionUid == uid && heartbeatAuthHalted) {
            // Do not re-enter endless retry loops on foreground when app_state auth denial already halted retries.
            return
        }
        if (activeSessionUid != uid || !heartbeatHealthy || _status.value.lastError.isNotBlank()) {
            activeStreamErrors.clear()
            onAuthenticatedSessionStarted(appCtx, uid)
        } else if (NetworkConnectivityMonitor.isOnline.value) {
            scheduleAutoRecovery(appCtx, immediate = true)
        }
    }

    fun onNetworkRestored(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (!isSessionCurrentlyAuthenticated()) return
        activeStreamErrors.entries.removeIf { (_, entry) ->
            entry.category == SyncErrorCategory.UNAVAILABLE ||
                entry.category == SyncErrorCategory.NETWORK ||
                entry.message.contains("offline", ignoreCase = true) ||
                entry.message.contains("UNAVAILABLE", ignoreCase = true)
        }
        _status.update { current ->
            current.copy(isNetworkOnline = true).withSyncedDiagnostics()
        }
        if (!heartbeatAuthHalted && (!heartbeatHealthy || hasTransientOrHeartbeatError())) {
            scheduleAutoRecovery(appCtx, immediate = true)
        }
    }

    fun attachHeartbeatListener(context: Context) {
        if (disableFirestoreCallsForTesting) return
        if (!isSessionCurrentlyAuthenticated()) {
            detachHeartbeatListener()
            return
        }
        val appCtx = context.applicationContext
        val expectedEpoch = sessionEpoch.get()

        runCatching {
            val db = FirestoreProvider.getFirestore(appCtx)
            detachHeartbeatListener()
            heartbeatRegistration = db.collection("system_config")
                .document("app_state")
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (sessionEpoch.get() != expectedEpoch || !isSessionCurrentlyAuthenticated()) {
                        detachHeartbeatListener()
                        return@addSnapshotListener
                    }
                    if (error != null) {
                        heartbeatHealthy = false
                        val (category, codeName) = classifyFirestoreError(error)
                        val message = error.localizedMessage ?: error.message.orEmpty()
                        Log.w(
                            TAG,
                            "Firestore heartbeat failed [source=$KEY_HEARTBEAT, code=$codeName, category=$category, op=LISTEN, path=$PATH_HEARTBEAT_DOC]: $message"
                        )
                        activeStreamErrors[KEY_HEARTBEAT] = StreamErrorEntry(
                            message = message,
                            isPermissionDenied = category.isAuthOrPermission,
                            category = category,
                            codeName = codeName,
                            operation = "LISTEN",
                            documentPath = PATH_HEARTBEAT_DOC,
                            recordedAtMs = System.currentTimeMillis()
                        )
                        if (category.isAuthOrPermission) {
                            if (heartbeatAuthRefreshAttempted) {
                                heartbeatAuthHalted = true
                            }
                            _status.update { current ->
                                current.copy(isServingFromCache = false).withSyncedDiagnostics()
                            }
                            if (!heartbeatAuthHalted && !heartbeatAuthRefreshAttempted && NetworkConnectivityMonitor.isOnline.value) {
                                scheduleAutoRecovery(appCtx, immediate = true)
                            }
                        } else {
                            _status.update { current ->
                                current.copy(isServingFromCache = true).withSyncedDiagnostics()
                            }
                            if (NetworkConnectivityMonitor.isOnline.value) {
                                scheduleAutoRecovery(appCtx, immediate = false)
                            }
                        }
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        applyHeartbeatSnapshot(
                            fromCache = snapshot.metadata.isFromCache,
                            pending = snapshot.metadata.hasPendingWrites()
                        )
                    }
                }
        }.onFailure { e ->
            heartbeatHealthy = false
            Log.w(TAG, "Unable to attach Firestore heartbeat listener: ${e.message}")
        }
    }

    @VisibleForTesting
    internal fun applyHeartbeatSnapshot(fromCache: Boolean, pending: Boolean) {
        heartbeatHealthy = true
        heartbeatAuthRefreshAttempted = false
        heartbeatAuthHalted = false
        clearTransientAndHeartbeatErrors()
        val now = System.currentTimeMillis()
        _status.update { current ->
            current.copy(
                isServingFromCache = fromCache,
                hasPendingWrites = pending || current.pendingWriteCountEstimate > 0,
                lastServerSyncAtMs = if (!fromCache) now else current.lastServerSyncAtMs
            ).withSyncedDiagnostics()
        }
    }

    private fun detachHeartbeatListener() {
        runCatching { heartbeatRegistration?.remove() }
        heartbeatRegistration = null
    }

    fun reportLocalWriteQueued() {
        if (!isSessionCurrentlyAuthenticated()) return
        _status.update { current ->
            current.copy(
                hasPendingWrites = true,
                pendingWriteCountEstimate = current.pendingWriteCountEstimate + 1
            )
        }
    }

    fun reportServerWriteSucceeded() {
        val now = System.currentTimeMillis()
        heartbeatAuthRefreshAttempted = false
        heartbeatAuthHalted = false
        clearTransientAndHeartbeatErrors()
        _status.update { current ->
            current.copy(
                isServingFromCache = false,
                hasPendingWrites = false,
                pendingWriteCountEstimate = 0,
                lastServerSyncAtMs = now
            ).withSyncedDiagnostics()
        }
    }

    fun reportStreamRecovered(sourceKey: String) {
        val cleanKey = sourceKey.trim()
        if (cleanKey.isBlank()) return
        val removed = activeStreamErrors.remove(cleanKey) ?: return
        if (cleanKey == KEY_HEARTBEAT) {
            heartbeatAuthRefreshAttempted = false
            heartbeatAuthHalted = false
        }
        Log.d(TAG, "Stream recovered for $cleanKey (cleared: ${removed.message})")
        _status.update { current ->
            current.withSyncedDiagnostics()
        }
    }

    fun reportBackgroundSyncSucceeded(context: Context? = null, forceRestartUiStreams: Boolean = false) {
        if (!isSessionCurrentlyAuthenticated()) return
        val hadSyncOrTransientError = activeStreamErrors.any { (key, entry) ->
            key == KEY_HEARTBEAT || key == KEY_WORKER || key == KEY_DEFAULT || !entry.isAuthOrPermission
        } || _status.value.lastError.isNotBlank()

        // Clear heartbeat, worker, default, and transient network errors while preserving
        // any named non-heartbeat PERMISSION_DENIED/UNAUTHENTICATED stream failures.
        activeStreamErrors.entries.removeIf { (key, entry) ->
            key == KEY_HEARTBEAT || key == KEY_WORKER || key == KEY_DEFAULT || !entry.isAuthOrPermission
        }
        heartbeatHealthy = true
        heartbeatAuthRefreshAttempted = false
        heartbeatAuthHalted = false
        val now = System.currentTimeMillis()
        _status.update { current ->
            current.copy(
                isServingFromCache = false,
                hasPendingWrites = false,
                pendingWriteCountEstimate = 0,
                lastServerSyncAtMs = now
            ).withSyncedDiagnostics()
        }
        val appCtx = context?.applicationContext ?: appContextRef
        if (appCtx != null && heartbeatRegistration == null) {
            attachHeartbeatListener(appCtx)
        }
        if (hadSyncOrTransientError || forceRestartUiStreams) {
            _resyncEpoch.update { it + 1L }
        }
    }

    fun reportServerError(
        error: Throwable,
        expectedSessionEpoch: Long? = null,
        sourceKey: String? = null,
        operation: String = "",
        documentPath: String = ""
    ) {
        if (expectedSessionEpoch != null && expectedSessionEpoch != sessionEpoch.get()) {
            Log.d(TAG, "Suppressed stale-session sync error: ${error.message}")
            return
        }
        val msg = error.localizedMessage ?: error.message.orEmpty()
        val (category, codeName) = classifyFirestoreError(error)
        val isAuthOrPerm = category.isAuthOrPermission

        if (!isSessionCurrentlyAuthenticated() && isAuthOrPerm) {
            Log.d(TAG, "Suppressed unauthenticated/sign-out listener error: $msg")
            return
        }

        val cleanKey = sourceKey?.trim()?.takeIf { it.isNotBlank() } ?: KEY_DEFAULT
        val resolvedOp = operation.trim().ifBlank { "LISTEN" }
        val resolvedPath = documentPath.trim()
        Log.w(
            TAG,
            "Firestore sync error [source=$cleanKey, code=$codeName, category=$category, op=$resolvedOp, path=${resolvedPath.ifBlank { "-" }}]: $msg"
        )

        activeStreamErrors[cleanKey] = StreamErrorEntry(
            message = msg,
            isPermissionDenied = isAuthOrPerm,
            category = category,
            codeName = codeName,
            operation = resolvedOp,
            documentPath = resolvedPath,
            recordedAtMs = System.currentTimeMillis()
        )

        if (cleanKey == KEY_HEARTBEAT && isAuthOrPerm) {
            heartbeatHealthy = false
            if (heartbeatAuthRefreshAttempted) {
                heartbeatAuthHalted = true
            }
        }

        _status.update { current ->
            val updatedCache = if ((cleanKey == KEY_HEARTBEAT || cleanKey == KEY_WORKER) && isAuthOrPerm) {
                false
            } else {
                current.isServingFromCache
            }
            current.copy(isServingFromCache = updatedCache).withSyncedDiagnostics()
        }

        // Prevent infinite _resyncEpoch++ loops when heartbeat (system_config/app_state) is already
        // healthy and a non-heartbeat stream persistently fails with PERMISSION_DENIED, or when
        // app_state auth retry has already been exhausted once.
        val shouldScheduleRecovery = !heartbeatAuthHalted &&
            (!isAuthOrPerm || cleanKey == KEY_HEARTBEAT || !heartbeatHealthy)
        val appCtx = appContextRef
        if (shouldScheduleRecovery &&
            appCtx != null &&
            isSessionCurrentlyAuthenticated() &&
            NetworkConnectivityMonitor.isOnline.value
        ) {
            scheduleAutoRecovery(appCtx, immediate = false)
        }
    }

    internal fun reportHeartbeatAuthFailureAfterRefresh(
        error: Throwable,
        sourceKey: String = KEY_WORKER,
        operation: String = "GET",
        documentPath: String = PATH_HEARTBEAT_DOC
    ) {
        if (!isSessionCurrentlyAuthenticated()) return
        val (category, codeName) = classifyFirestoreError(error)
        val msg = error.localizedMessage ?: error.message.orEmpty()
        Log.e(
            TAG,
            "Auth/permission failure persisted after token refresh; halting automatic retry " +
                "[source=$sourceKey, code=$codeName, category=$category, op=$operation, path=$documentPath]: $msg"
        )
        heartbeatHealthy = false
        heartbeatAuthRefreshAttempted = true
        heartbeatAuthHalted = true
        recoveryJob?.cancel()
        recoveryJob = null
        activeStreamErrors[sourceKey] = StreamErrorEntry(
            message = msg,
            isPermissionDenied = category.isAuthOrPermission,
            category = category,
            codeName = codeName,
            operation = operation,
            documentPath = documentPath,
            recordedAtMs = System.currentTimeMillis()
        )
        _status.update { current ->
            current.copy(isServingFromCache = false).withSyncedDiagnostics()
        }
    }

    fun forceRefreshFromNetwork(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (!isSessionCurrentlyAuthenticated()) return
        heartbeatAuthRefreshAttempted = false
        heartbeatAuthHalted = false
        activeStreamErrors.clear()
        _status.update { it.copy(isServingFromCache = false).withSyncedDiagnostics() }
        _resyncEpoch.update { it + 1L }
        attachHeartbeatListener(appCtx)
        scheduleAutoRecovery(appCtx, immediate = true)
    }

    suspend fun forceRefreshFromNetworkAsync(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (!isSessionCurrentlyAuthenticated()) return
        heartbeatAuthRefreshAttempted = false
        heartbeatAuthHalted = false
        activeStreamErrors.clear()
        _status.update { it.copy(isServingFromCache = false).withSyncedDiagnostics() }
        _resyncEpoch.update { it + 1L }
        runRecoveryAttempt(appCtx, attempt = 0, forceTokenRefresh = true)
    }

    private fun scheduleAutoRecovery(appCtx: Context, immediate: Boolean) {
        if (disableFirestoreCallsForTesting) return
        if (heartbeatAuthHalted) return
        val currentJob = recoveryJob
        if (currentJob?.isActive == true && !immediate) return
        currentJob?.cancel()
        val targetEpoch = sessionEpoch.get()
        recoveryJob = scope.launch {
            val startDelay = if (immediate) 150L else RECOVERY_BACKOFF_MS[0]
            delay(startDelay)
            for (attempt in 0 until MAX_AUTO_RECOVERY_ATTEMPTS) {
                if (sessionEpoch.get() != targetEpoch ||
                    !isSessionCurrentlyAuthenticated() ||
                    !NetworkConnectivityMonitor.isOnline.value ||
                    heartbeatAuthHalted
                ) {
                    return@launch
                }
                val heartbeatAuthError = activeStreamErrors[KEY_HEARTBEAT]?.isAuthOrPermission == true
                if (heartbeatAuthError && heartbeatAuthRefreshAttempted) {
                    heartbeatAuthHalted = true
                    _status.update { it.withSyncedDiagnostics() }
                    return@launch
                }
                val forceRefresh = attempt > 0 || heartbeatAuthError || !heartbeatHealthy
                val ok = runRecoveryAttempt(appCtx, attempt = attempt, forceTokenRefresh = forceRefresh)
                if (ok || heartbeatAuthHalted) return@launch
                if (attempt + 1 < MAX_AUTO_RECOVERY_ATTEMPTS) {
                    delay(RECOVERY_BACKOFF_MS[(attempt + 1).coerceAtMost(RECOVERY_BACKOFF_MS.lastIndex)])
                }
            }
        }
    }

    private suspend fun runRecoveryAttempt(
        context: Context,
        attempt: Int,
        forceTokenRefresh: Boolean
    ): Boolean {
        if (disableFirestoreCallsForTesting) return true
        if (!isSessionCurrentlyAuthenticated() || heartbeatAuthHalted) return false
        val appCtx = context.applicationContext

        return try {
            if (forceTokenRefresh) {
                heartbeatAuthRefreshAttempted = true
                runCatching {
                    Firebase.auth.currentUser?.getIdToken(true)?.await()
                }
            }
            val db = FirestoreProvider.getFirestore(appCtx)
            withTimeoutOrNull(4_500L) {
                db.waitForPendingWrites().await()
            }
            val probeSnap = withTimeoutOrNull(5_500L) {
                db.collection("system_config").document("app_state").get(Source.SERVER).await()
            }
            if (probeSnap != null) {
                val hadRecoverableError = hasTransientOrHeartbeatError() || !heartbeatHealthy
                clearTransientAndHeartbeatErrors()
                heartbeatHealthy = true
                heartbeatAuthRefreshAttempted = false
                heartbeatAuthHalted = false
                attachHeartbeatListener(appCtx)
                val now = System.currentTimeMillis()
                _status.update { current ->
                    current.copy(
                        isServingFromCache = false,
                        hasPendingWrites = false,
                        pendingWriteCountEstimate = 0,
                        lastServerSyncAtMs = now
                    ).withSyncedDiagnostics()
                }
                if (hadRecoverableError) {
                    _resyncEpoch.update { it + 1L }
                }
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isSessionCurrentlyAuthenticated()) return false
            val (category, codeName) = classifyFirestoreError(e)
            val errMsg = FirestoreQueryUtils.unwrapFirestoreException(e)?.localizedMessage
                ?: e.localizedMessage
                ?: e.message.orEmpty()
            Log.w(
                TAG,
                "Auto-resync attempt ${attempt + 1} failed [source=$KEY_HEARTBEAT, code=$codeName, category=$category, op=GET, path=$PATH_HEARTBEAT_DOC]: $errMsg"
            )
            activeStreamErrors[KEY_HEARTBEAT] = StreamErrorEntry(
                message = errMsg,
                isPermissionDenied = category.isAuthOrPermission,
                category = category,
                codeName = codeName,
                operation = "GET",
                documentPath = PATH_HEARTBEAT_DOC,
                recordedAtMs = System.currentTimeMillis()
            )
            if (category.isAuthOrPermission) {
                // Only one token refresh attempt is permitted on auth/permission error; halt further auto-retries if it still fails.
                if (forceTokenRefresh || heartbeatAuthRefreshAttempted) {
                    heartbeatAuthHalted = true
                }
                _status.update { current ->
                    current.copy(isServingFromCache = false).withSyncedDiagnostics()
                }
            } else {
                _status.update { current ->
                    current.copy(isServingFromCache = true).withSyncedDiagnostics()
                }
            }
            false
        }
    }

    internal fun classifyFirestoreError(error: Throwable): Pair<SyncErrorCategory, String> {
        val fsEx = FirestoreQueryUtils.unwrapFirestoreException(error)
        val code = fsEx?.code
        val msg = fsEx?.message ?: error.message.orEmpty()
        return when {
            code == FirebaseFirestoreException.Code.PERMISSION_DENIED || msg.isPermissionDeniedMessage() ->
                SyncErrorCategory.PERMISSION_DENIED to FirebaseFirestoreException.Code.PERMISSION_DENIED.name

            code == FirebaseFirestoreException.Code.UNAUTHENTICATED || msg.contains("UNAUTHENTICATED", ignoreCase = true) ->
                SyncErrorCategory.UNAUTHENTICATED to FirebaseFirestoreException.Code.UNAUTHENTICATED.name

            code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                msg.contains("UNAVAILABLE", ignoreCase = true) ||
                msg.contains("offline", ignoreCase = true) ->
                SyncErrorCategory.UNAVAILABLE to FirebaseFirestoreException.Code.UNAVAILABLE.name

            code in setOf(
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                FirebaseFirestoreException.Code.ABORTED,
                FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
            ) || error is java.io.IOException ||
                msg.contains("network", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true) ||
                msg.contains("Unable to resolve host", ignoreCase = true) ->
                SyncErrorCategory.NETWORK to (code?.name ?: "NETWORK_ERROR")

            else ->
                SyncErrorCategory.UNKNOWN to (code?.name ?: error::class.java.simpleName.ifBlank { "UNKNOWN" })
        }
    }

    private fun clearTransientAndHeartbeatErrors() {
        activeStreamErrors.entries.removeIf { (key, entry) ->
            key == KEY_HEARTBEAT || key == KEY_WORKER || !entry.isAuthOrPermission
        }
    }

    private fun hasTransientOrHeartbeatError(): Boolean =
        activeStreamErrors.any { (key, entry) -> key == KEY_HEARTBEAT || key == KEY_WORKER || !entry.isAuthOrPermission }

    private fun selectPrimaryError(): Map.Entry<String, StreamErrorEntry>? {
        if (activeStreamErrors.isEmpty()) return null
        return activeStreamErrors.entries
            .sortedWith(
                compareBy<Map.Entry<String, StreamErrorEntry>> { !it.value.isAuthOrPermission }
                    .thenBy { it.value.recordedAtMs }
                    .thenBy { it.key }
            )
            .lastOrNull()
    }

    private fun CloudSyncStatus.withSyncedDiagnostics(
        isNetworkOnline: Boolean = this.isNetworkOnline
    ): CloudSyncStatus {
        val selected = selectPrimaryError()
        val entry = selected?.value
        val summary = if (selected == null || entry == null || entry.message.isBlank()) {
            ""
        } else {
            val key = selected.key
            if (key == KEY_DEFAULT || key == KEY_HEARTBEAT || entry.message.startsWith("[$key]")) {
                entry.message
            } else {
                "[$key] ${entry.message}"
            }
        }
        return copy(
            isNetworkOnline = isNetworkOnline,
            lastError = summary,
            errorCode = entry?.codeName.orEmpty(),
            errorCategory = entry?.category ?: SyncErrorCategory.NONE,
            errorOperation = entry?.operation.orEmpty(),
            errorDocumentPath = entry?.documentPath.orEmpty(),
            errorSourceKey = selected?.key.orEmpty(),
            heartbeatAuthHalted = this@CloudSyncMonitor.heartbeatAuthHalted
        )
    }

    private fun String.isPermissionDeniedMessage(): Boolean =
        contains("PERMISSION_DENIED", ignoreCase = true) ||
            contains("Missing or insufficient permissions", ignoreCase = true)

    @VisibleForTesting
    internal fun resetForTesting() {
        recoveryJob?.cancel()
        recoveryJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        connectivityJob?.cancel()
        connectivityJob = null
        detachHeartbeatListener()
        activeStreamErrors.clear()
        started = false
        authListenerRegistered = false
        appContextRef = null
        activeSessionUid = null
        heartbeatHealthy = false
        heartbeatAuthRefreshAttempted = false
        heartbeatAuthHalted = false
        disableFirestoreCallsForTesting = false
        authStateProvider = { runCatching { Firebase.auth.currentUser != null }.getOrDefault(false) }
        _isSigningOutFlow.value = false
        _resyncEpoch.value = 0L
        sessionEpoch.set(0L)
        _status.value = CloudSyncStatus(isNetworkOnline = NetworkConnectivityMonitor.isOnline.value)
    }
}
