package com.example.worker

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils
import com.example.data.repository.notification.ReminderPreferencesRepository
import com.example.data.repository.shared.SyncErrorCategory
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemPoliciesRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Periodic and recovery background worker (WorkManager) that verifies Firebase Auth session
 * tokens, checks user authorization & server reachability without masking rules denials with cache,
 * refreshes tokens at most once per auth failure, and halts retries on persistent PERMISSION_DENIED.
 */
class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @VisibleForTesting
    internal enum class WorkerFailureDisposition {
        SUCCEED_SIGNED_OUT,
        RETRY_TRANSIENT,
        FAIL_AUTH_OR_PERMISSION,
        FAIL_MAX_ATTEMPTS
    }

    private class PersistentWorkerAuthException(
        val documentPath: String,
        val operation: String,
        cause: Throwable
    ) : Exception(cause.localizedMessage ?: cause.message ?: "Authorization error at $documentPath", cause)

    override suspend fun doWork(): Result {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        if (currentUser == null || CloudSyncMonitor.isSigningOutFlow.value) {
            return Result.success()
        }

        return try {
            val db = FirestoreProvider.getFirestore(applicationContext)
            withTimeoutOrNull(5_000L) {
                db.waitForPendingWrites().await()
            }

            val authEmail = currentUser.email.orEmpty().trim().lowercase()
            val isPermEmail = UserProfile.isPermanentCreatorEmailAddress(authEmail)
            if (isPermEmail && !currentUser.isEmailVerified) {
                val verificationErr = FirebaseFirestoreException(
                    "Email akun Creator Web belum terverifikasi di Firebase Auth.",
                    FirebaseFirestoreException.Code.UNAUTHENTICATED
                )
                CloudSyncMonitor.reportHeartbeatAuthFailureAfterRefresh(
                    error = verificationErr,
                    sourceKey = WORKER_SOURCE_KEY,
                    operation = "AUTH_CHECK",
                    documentPath = "users/${currentUser.uid}"
                )
                return Result.failure()
            }

            // Load /users/{uid} from server first; cache fallback ONLY on transient/UNAVAILABLE network error.
            val userPath = "users/${currentUser.uid}"
            val userDocRef = db.collection("users").document(currentUser.uid)
            val userSnap = fetchServerDocWithSingleAuthRetry(
                ref = userDocRef,
                currentUser = currentUser,
                documentPath = userPath,
                allowTransientCacheFallback = true
            )

            val userProfile = userSnap?.toObject(UserProfile::class.java)?.copy(id = userSnap.id)
            if (userProfile != null && authEmail.isNotBlank() && userProfile.email.isNotBlank()) {
                val docEmail = userProfile.email.trim().lowercase()
                if (docEmail != authEmail) {
                    Log.w(
                        TAG,
                        "Email mismatch antara Firebase Auth dan profil Firestore [source=$WORKER_SOURCE_KEY, path=$userPath]"
                    )
                }
            }

            if (!isPermEmail) {
                if (userSnap == null || !userSnap.exists() || userProfile == null ||
                    userProfile.banned || !userProfile.isActiveApproved
                ) {
                    // Akun pending/banned/belum aktif: hentikan tanpa polling system_config atau mengotori status error.
                    Log.i(
                        TAG,
                        "Melewati sinkronisasi system_config karena profil belum aktif/disetujui [path=$userPath, exists=${userSnap?.exists() == true}, banned=${userProfile?.banned}, activeApproved=${userProfile?.isActiveApproved}]"
                    )
                    return Result.success()
                }
            }

            // Probe system_config/app_state strictly on SERVER; never fall back to cache on permission/auth error.
            fetchServerDocWithSingleAuthRetry(
                ref = db.collection("system_config").document("app_state"),
                currentUser = currentUser,
                documentPath = APP_STATE_PATH,
                allowTransientCacheFallback = false
            )

            // Warm core metadata and capture subtask diagnostics cleanly without swallowing auth denials.
            val sysConfigRepo = SystemConfigRepository(db)
            val sysPoliciesRepo = SystemPoliciesRepository(db)
            val subtaskFailure = coroutineScope {
                val labsTask = async {
                    runCatching { db.collection("labs").get(Source.SERVER).await() }
                        .onFailure { err ->
                            val (cat, code) = CloudSyncMonitor.classifyFirestoreError(err)
                            Log.w(TAG, "Warm sync gagal [source=$WORKER_SOURCE_KEY, code=$code, cat=$cat, op=LIST, path=labs]: ${err.message}")
                        }
                }
                val hoursTask = async {
                    runCatching { sysConfigRepo.getSchoolOperationalHoursOnce(throwOnAuthError = true) }
                        .onFailure { err ->
                            val (cat, code) = CloudSyncMonitor.classifyFirestoreError(err)
                            Log.w(TAG, "Warm sync gagal [source=$WORKER_SOURCE_KEY, code=$code, cat=$cat, op=GET, path=$APP_STATE_PATH]: ${err.message}")
                        }
                }
                val opTask = async {
                    runCatching { sysPoliciesRepo.getOperationalPolicyOnce(applicationContext, throwOnAuthError = true) }
                        .onFailure { err ->
                            val (cat, code) = CloudSyncMonitor.classifyFirestoreError(err)
                            Log.w(TAG, "Warm sync gagal [source=$WORKER_SOURCE_KEY, code=$code, cat=$cat, op=GET, path=system_config/operational_policy]: ${err.message}")
                        }
                }
                val results = listOf(
                    "labs" to labsTask.await(),
                    APP_STATE_PATH to hoursTask.await(),
                    "system_config/operational_policy" to opTask.await()
                )
                results.firstOrNull { (_, res) ->
                    val err = res.exceptionOrNull() ?: return@firstOrNull false
                    CloudSyncMonitor.classifyFirestoreError(err).first.isAuthOrPermission
                }
            }

            if (subtaskFailure != null) {
                val (path, res) = subtaskFailure
                val err = res.exceptionOrNull()!!
                CloudSyncMonitor.reportServerError(
                    error = err,
                    sourceKey = WORKER_SOURCE_KEY,
                    operation = "GET",
                    documentPath = path
                )
                return Result.failure()
            }

            ReminderPreferencesRepository(applicationContext).setActiveUserId(currentUser.uid)
            CloudSyncMonitor.onAuthenticatedSessionStarted(applicationContext, currentUser.uid)
            CloudSyncMonitor.reportBackgroundSyncSucceeded(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: PersistentWorkerAuthException) {
            val underlying = e.cause ?: e
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(underlying)
            Log.e(
                TAG,
                "Auth/permission gagal setelah token refresh; retry dihentikan [source=$WORKER_SOURCE_KEY, code=$codeName, cat=$category, op=${e.operation}, path=${e.documentPath}]: ${underlying.message}"
            )
            CloudSyncMonitor.reportHeartbeatAuthFailureAfterRefresh(
                error = underlying,
                sourceKey = WORKER_SOURCE_KEY,
                operation = e.operation,
                documentPath = e.documentPath
            )
            Result.failure()
        } catch (e: Exception) {
            val isSignedIn = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
            val disposition = classifyWorkerFailure(
                error = e,
                runAttemptCount = runAttemptCount,
                isSignedIn = isSignedIn
            )
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(e)
            val msg = e.localizedMessage ?: e.message.orEmpty()
            Log.w(
                TAG,
                "Sinkronisasi worker gagal [source=$WORKER_SOURCE_KEY, code=$codeName, cat=$category, attempt=$runAttemptCount, disposition=$disposition]: $msg"
            )
            when (disposition) {
                WorkerFailureDisposition.SUCCEED_SIGNED_OUT -> Result.success()
                WorkerFailureDisposition.FAIL_AUTH_OR_PERMISSION -> {
                    CloudSyncMonitor.reportHeartbeatAuthFailureAfterRefresh(
                        error = e,
                        sourceKey = WORKER_SOURCE_KEY,
                        operation = "GET",
                        documentPath = APP_STATE_PATH
                    )
                    Result.failure()
                }
                WorkerFailureDisposition.RETRY_TRANSIENT -> Result.retry()
                WorkerFailureDisposition.FAIL_MAX_ATTEMPTS -> {
                    CloudSyncMonitor.reportServerError(
                        error = e,
                        sourceKey = WORKER_SOURCE_KEY,
                        operation = "GET",
                        documentPath = APP_STATE_PATH
                    )
                    Result.failure()
                }
            }
        }
    }

    private suspend fun fetchServerDocWithSingleAuthRetry(
        ref: DocumentReference,
        currentUser: FirebaseUser,
        documentPath: String,
        allowTransientCacheFallback: Boolean
    ): DocumentSnapshot? {
        return try {
            ref.get(Source.SERVER).await()
        } catch (firstErr: Exception) {
            if (firstErr is CancellationException) throw firstErr
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(firstErr)
            when {
                category.isAuthOrPermission -> {
                    Log.w(
                        TAG,
                        "Auth/permission error membaca $documentPath [source=$WORKER_SOURCE_KEY, code=$codeName, op=GET]; menyegarkan ID token sekali..."
                    )
                    runCatching { currentUser.getIdToken(true).await() }
                    try {
                        ref.get(Source.SERVER).await()
                    } catch (retryErr: Exception) {
                        if (retryErr is CancellationException) throw retryErr
                        val (retryCat, _) = CloudSyncMonitor.classifyFirestoreError(retryErr)
                        if (retryCat.isAuthOrPermission) {
                            throw PersistentWorkerAuthException(documentPath, "GET", retryErr)
                        }
                        if (allowTransientCacheFallback && isTransientOrNetworkCategory(retryCat)) {
                            Log.w(TAG, "Server tidak terjangkau saat retry $documentPath, membaca cache lokal.")
                            runCatching { ref.get(Source.CACHE).await() }.getOrNull()
                        } else {
                            throw retryErr
                        }
                    }
                }
                allowTransientCacheFallback && isTransientOrNetworkCategory(category) -> {
                    Log.w(
                        TAG,
                        "Gangguan jaringan sementara ($codeName) membaca $documentPath, memakai fallback cache lokal."
                    )
                    runCatching { ref.get(Source.CACHE).await() }.getOrNull()
                }
                else -> throw firstErr
            }
        }
    }

    companion object {
        private const val TAG = "CloudSyncWorker"
        private const val WORKER_SOURCE_KEY = "CloudSyncWorker"
        private const val APP_STATE_PATH = "system_config/app_state"
        private const val MAX_RETRY_ATTEMPTS = 4

        private fun isTransientOrNetworkCategory(category: SyncErrorCategory): Boolean =
            category == SyncErrorCategory.UNAVAILABLE || category == SyncErrorCategory.NETWORK

        @VisibleForTesting
        internal fun classifyWorkerFailure(
            error: Throwable,
            runAttemptCount: Int,
            isSignedIn: Boolean
        ): WorkerFailureDisposition {
            if (!isSignedIn) return WorkerFailureDisposition.SUCCEED_SIGNED_OUT
            val (category, _) = CloudSyncMonitor.classifyFirestoreError(error)
            if (category.isAuthOrPermission) {
                return WorkerFailureDisposition.FAIL_AUTH_OR_PERMISSION
            }
            return if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                WorkerFailureDisposition.RETRY_TRANSIENT
            } else {
                WorkerFailureDisposition.FAIL_MAX_ATTEMPTS
            }
        }
    }
}

