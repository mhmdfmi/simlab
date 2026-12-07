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
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

enum class FirestoreWriteOutcome {
    SYNCED_SERVER,
    QUEUED_OFFLINE
}

object FirestoreProvider {
    @Volatile
    private var firestoreInstance: FirebaseFirestore? = null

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
        val current = getFirestore(context)
        try {
            current.terminate().await()
        } catch (_: Exception) {
        }
        try {
            current.clearPersistence().await()
        } catch (_: Exception) {
        }
        synchronized(this) {
            firestoreInstance = null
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
