package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.worker.NetworkConnectivityMonitor
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class FirestoreWriteOutcome {
    SYNCED_SERVER,
    QUEUED_OFFLINE
}

object FirestoreProvider {
    @Volatile
    private var firestoreInstance: FirebaseFirestore? = null

    private val clearMutex = Mutex()

    private val _instanceGeneration = MutableStateFlow(0L)
    val instanceGeneration: StateFlow<Long> = _instanceGeneration.asStateFlow()

    fun getFirestore(context: Context): FirebaseFirestore {
        return firestoreInstance ?: synchronized(this) {
            firestoreInstance ?: run {
                val appCtx = context.applicationContext
                val dbId = appCtx.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(dbId).also { db ->
                    runCatching {
                        val settings = FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(
                                PersistentCacheSettings.newBuilder()
                                    .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                                    .build()
                            )
                            .build()
                        db.firestoreSettings = settings
                    }
                    firestoreInstance = db
                }
            }
        }
    }

    suspend fun awaitReadyFirestore(context: Context): FirebaseFirestore {
        val appCtx = context.applicationContext
        return clearMutex.withLock {
            getFirestore(appCtx)
        }
    }

    fun isTerminatedClientError(error: Throwable?): Boolean {
        var cursor: Throwable? = error
        var depth = 0
        while (cursor != null && depth < 8) {
            val msg = cursor.message.orEmpty()
            if (msg.contains("already been terminated", ignoreCase = true) ||
                msg.contains("client has already been terminated", ignoreCase = true)
            ) {
                return true
            }
            cursor = cursor.cause
            depth++
        }
        return false
    }

    fun invalidateIfTerminated(instance: FirebaseFirestore) {
        var invalidated = false
        synchronized(this) {
            if (firestoreInstance === instance) {
                firestoreInstance = null
                invalidated = true
            }
        }
        if (invalidated) {
            _instanceGeneration.update { it + 1L }
        }
    }

    /**
     * Executes a standard non-transactional Firestore write cleanly:
     * - When online, awaits server acknowledgement cleanly (and marks [CloudSyncMonitor] synced).
     * - When offline (or if server ACK does not arrive within [offlineEnqueueGraceMs]),
     *   lets Firestore SQLite cache hold the mutation in its offline queue and returns
     *   [FirestoreWriteOutcome.QUEUED_OFFLINE] so UI doesn't freeze indefinitely offline.
     */
    suspend fun awaitOnlineOrQueued(
        task: Task<Void>,
        offlineEnqueueGraceMs: Long = 350L
    ): FirestoreWriteOutcome {
        val onlineNow = NetworkConnectivityMonitor.isOnline.value
        if (!onlineNow) {
            CloudSyncMonitor.reportLocalWriteQueued()
            val earlyDone = withTimeoutOrNull(offlineEnqueueGraceMs) {
                task.await()
                true
            }
            return if (earlyDone == true) {
                CloudSyncMonitor.reportServerWriteSucceeded()
                FirestoreWriteOutcome.SYNCED_SERVER
            } else {
                FirestoreWriteOutcome.QUEUED_OFFLINE
            }
        }

        val completedQuickly = withTimeoutOrNull(4_500L) {
            task.await()
            true
        }
        return if (completedQuickly == true) {
            CloudSyncMonitor.reportServerWriteSucceeded()
            FirestoreWriteOutcome.SYNCED_SERVER
        } else {
            CloudSyncMonitor.reportLocalWriteQueued()
            FirestoreWriteOutcome.QUEUED_OFFLINE
        }
    }

    fun requireOnlineForAtomicTransaction(operationLabelId: String) {
        if (!NetworkConnectivityMonitor.isOnline.value) {
            throw IllegalStateException(
                "Perangkat sedang offline. $operationLabelId membutuhkan koneksi server aktif agar stok & validasi tetap akurat."
            )
        }
    }

    suspend fun clearLocalPersistenceCache(context: Context) {
        val appCtx = context.applicationContext
        clearMutex.withLock {
            withContext(NonCancellable) {
                try {
                    val current = synchronized(this@FirestoreProvider) {
                        val existing = firestoreInstance
                        firestoreInstance = null
                        existing
                    } ?: run {
                        val dbId = appCtx.getString(R.string.firestore_database_id)
                        runCatching { FirebaseFirestore.getInstance(dbId) }.getOrNull()
                    }
                    if (current != null) {
                        runCatching { current.terminate().await() }
                        runCatching { current.clearPersistence().await() }
                    }
                } finally {
                    synchronized(this@FirestoreProvider) {
                        firestoreInstance = null
                    }
                    _instanceGeneration.update { it + 1L }
                }
            }
        }
    }

    suspend fun resetNetworkAndWait(context: Context) {
        val current = getFirestore(context)
        runCatching { current.disableNetwork().await() }
        runCatching { current.enableNetwork().await() }
        CloudSyncMonitor.forceRefreshFromNetworkAsync(context)
    }

    val auth: FirebaseAuth
        get() = Firebase.auth

    fun currentUserId(): String? = auth.currentUser?.uid

    fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk terlebih dahulu.")
    }
}
