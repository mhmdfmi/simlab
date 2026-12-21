package com.example.data.repository.shared

import android.content.Context
import com.example.R
import com.example.util.LocalCrashRecorder
import com.example.worker.NetworkConnectivityMonitor
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

enum class FirestoreWriteOutcome {
    SYNCED_SERVER,
    QUEUED_OFFLINE
}

object FirestoreProvider {
    private const val PREFS_NAME = "simlab_firestore_prefs"
    private const val KEY_PENDING_CACHE_WIPE = "pending_firestore_cache_wipe"
    private const val KEY_LAST_REPAIRED_CRASH_STAMP = "last_repaired_sqlite_crash_stamp"
    const val MAX_LOCAL_CACHE_BYTES = 40L * 1024L * 1024L

    @Volatile
    private var firestoreInstance: FirebaseFirestore? = null

    private val clearMutex = Mutex()

    private val _instanceGeneration = MutableStateFlow(0L)
    val instanceGeneration: StateFlow<Long> = _instanceGeneration.asStateFlow()

    fun getFirestore(context: Context): FirebaseFirestore {
        return firestoreInstance ?: synchronized(this) {
            firestoreInstance ?: run {
                val appCtx = context.applicationContext
                wipeFirestoreSqliteIfPendingLocked(appCtx)
                val dbId = appCtx.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(dbId).also { db ->
                    runCatching {
                        val settings = FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(
                                PersistentCacheSettings.newBuilder()
                                    .setSizeBytes(MAX_LOCAL_CACHE_BYTES)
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

    fun markCacheWipeOnNextLaunch(context: Context) {
        val appCtx = context.applicationContext ?: context
        runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_PENDING_CACHE_WIPE, true)
                .commit()
        }
    }

    fun cancelPendingCacheWipe(context: Context) {
        val appCtx = context.applicationContext ?: context
        runCatching {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getBoolean(KEY_PENDING_CACHE_WIPE, false)) {
                prefs.edit().putBoolean(KEY_PENDING_CACHE_WIPE, false).apply()
            }
        }
    }

    internal fun isPendingCacheWipeMarked(context: Context): Boolean {
        val appCtx = context.applicationContext ?: context
        return runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_PENDING_CACHE_WIPE, false)
        }.getOrDefault(false)
    }

    internal fun deleteFirestoreSqliteFiles(dbDir: File?): Int {
        if (dbDir == null || !dbDir.isDirectory) return 0
        var deleted = 0
        dbDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("firestore", ignoreCase = true)) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    deleted++
                }
            }
        }
        return deleted
    }

    private fun wipeFirestoreSqliteIfPendingLocked(appCtx: Context) {
        runCatching {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val pendingWipe = prefs.getBoolean(KEY_PENDING_CACHE_WIPE, false)
            val crashStamp = LocalCrashRecorder.findDatabaseMovedCrashStamp(appCtx)
            val needsCrashRepair = crashStamp != null &&
                crashStamp != prefs.getLong(KEY_LAST_REPAIRED_CRASH_STAMP, -1L)

            if (pendingWipe || needsCrashRepair) {
                val dbDir = appCtx.getDatabasePath("firestore")?.parentFile
                deleteFirestoreSqliteFiles(dbDir)
                prefs.edit().apply {
                    putBoolean(KEY_PENDING_CACHE_WIPE, false)
                    if (needsCrashRepair) {
                        putLong(KEY_LAST_REPAIRED_CRASH_STAMP, crashStamp)
                    }
                }.commit()
            }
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

    /**
     * Schedules safe SQLite cache cleanup for the next cold process launch instead of calling
     * live `terminate()` + `clearPersistence()`, which races with WorkManager/AuthScreen and causes
     * `SQLITE_READONLY_DBMOVED` crashes.
     */
    suspend fun clearLocalPersistenceCache(context: Context) {
        val appCtx = context.applicationContext ?: context
        clearMutex.withLock {
            markCacheWipeOnNextLaunch(appCtx)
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
