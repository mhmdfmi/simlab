package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.worker.NetworkConnectivityMonitor
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CloudSyncState {
    ONLINE_SYNCED,
    SYNCING_PENDING_WRITES,
    OFFLINE_CACHE,
    SERVER_ERROR
}

data class CloudSyncStatus(
    val isNetworkOnline: Boolean = true,
    val isServingFromCache: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val lastServerSyncAtMs: Long = 0L,
    val pendingWriteCountEstimate: Int = 0,
    val lastError: String = ""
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
 * alongside [NetworkConnectivityMonitor].
 */
object CloudSyncMonitor {

    private const val TAG = "CloudSyncMonitor"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(
        CloudSyncStatus(isNetworkOnline = NetworkConnectivityMonitor.isOnline.value)
    )
    val status: StateFlow<CloudSyncStatus> = _status.asStateFlow()

    @Volatile
    private var started = false

    @Volatile
    private var heartbeatRegistration: ListenerRegistration? = null

    fun start(context: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }

        val appCtx = context.applicationContext
        NetworkConnectivityMonitor.register(appCtx)

        scope.launch {
            NetworkConnectivityMonitor.isOnline.collect { online ->
                _status.update { current ->
                    current.copy(
                        isNetworkOnline = online,
                        lastError = if (online && current.lastError.contains("offline", ignoreCase = true)) {
                            ""
                        } else {
                            current.lastError
                        }
                    )
                }
                if (online) {
                    waitForServerFlush(appCtx)
                }
            }
        }

        attachHeartbeatListener(appCtx)
    }

    fun attachHeartbeatListener(context: Context) {
        runCatching {
            val db = FirestoreProvider.getFirestore(context)
            heartbeatRegistration?.remove()
            heartbeatRegistration = db.collection("system_config")
                .document("app_state")
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Firestore sync heartbeat warning: ${error.message}")
                        _status.update { current ->
                            current.copy(
                                isServingFromCache = true,
                                lastError = error.localizedMessage ?: error.message.orEmpty()
                            )
                        }
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val fromCache = snapshot.metadata.isFromCache
                        val pending = snapshot.metadata.hasPendingWrites()
                        val now = System.currentTimeMillis()
                        _status.update { current ->
                            current.copy(
                                isServingFromCache = fromCache,
                                hasPendingWrites = pending || current.pendingWriteCountEstimate > 0,
                                lastServerSyncAtMs = if (!fromCache) now else current.lastServerSyncAtMs,
                                lastError = ""
                            )
                        }
                    }
                }
        }.onFailure { e ->
            Log.w(TAG, "Unable to attach Firestore heartbeat listener: ${e.message}")
        }
    }

    fun reportLocalWriteQueued() {
        _status.update { current ->
            current.copy(
                hasPendingWrites = true,
                pendingWriteCountEstimate = current.pendingWriteCountEstimate + 1
            )
        }
    }

    fun reportServerWriteSucceeded() {
        val now = System.currentTimeMillis()
        _status.update { current ->
            current.copy(
                isServingFromCache = false,
                hasPendingWrites = false,
                pendingWriteCountEstimate = 0,
                lastServerSyncAtMs = now,
                lastError = ""
            )
        }
    }

    fun reportServerError(error: Throwable) {
        _status.update { current ->
            current.copy(
                lastError = error.localizedMessage ?: error.message.orEmpty()
            )
        }
    }

    fun forceRefreshFromNetwork(context: Context) {
        val appCtx = context.applicationContext
        _status.update { it.copy(lastError = "") }
        waitForServerFlush(appCtx)
    }

    private fun waitForServerFlush(context: Context) {
        runCatching {
            val db = FirestoreProvider.getFirestore(context)
            db.waitForPendingWrites()
                .addOnSuccessListener {
                    val now = System.currentTimeMillis()
                    _status.update { current ->
                        current.copy(
                            hasPendingWrites = false,
                            pendingWriteCountEstimate = 0,
                            isServingFromCache = !current.isNetworkOnline,
                            lastServerSyncAtMs = if (current.isNetworkOnline) now else current.lastServerSyncAtMs,
                            lastError = ""
                        )
                    }
                }
                .addOnFailureListener { err ->
                    Log.w(TAG, "waitForPendingWrites failed: ${err.message}")
                }
        }
    }
}
