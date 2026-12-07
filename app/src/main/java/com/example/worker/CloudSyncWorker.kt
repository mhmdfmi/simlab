package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.repository.CloudSyncMonitor
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.ReminderPreferencesRepository
import com.example.data.repository.SystemConfigRepository
import com.example.data.repository.SystemPoliciesRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Periodic and recovery background worker (WorkManager) that verifies Firebase Auth session
 * tokens, flushes pending offline Firestore writes, checks server reachability, and heals
 * [CloudSyncMonitor] / UI listeners automatically when connectivity or auth state recovers.
 */
class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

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

            // Load user profile first so pending/rejected/banned accounts never probe protected system_config docs.
            val userSnap = runCatching {
                db.collection("users").document(currentUser.uid).get(Source.SERVER).await()
            }.getOrElse {
                runCatching { db.collection("users").document(currentUser.uid).get().await() }.getOrNull()
            }
            val userProfile = userSnap?.toObject(com.example.data.model.UserProfile::class.java)
                ?.copy(id = userSnap.id)
            val isPermEmail = currentUser.email?.trim()?.lowercase() in setOf(
                "muhamadfahmi3240@gmail.com",
                "who.am.i1636@gmail.com"
            )
            if (!isPermEmail && (userProfile == null || !userProfile.isActiveApproved)) {
                return Result.success()
            }

            // Probe server connectivity & rules authorization; on auth/permission error force refresh token once.
            val probeOutcome = runCatching {
                db.collection("system_config").document("app_state").get(Source.SERVER).await()
            }
            if (probeOutcome.isFailure) {
                val err = probeOutcome.exceptionOrNull()
                val fsCode = com.example.data.repository.FirestoreQueryUtils.unwrapFirestoreException(err)?.code
                if (fsCode == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                    fsCode == FirebaseFirestoreException.Code.UNAUTHENTICATED
                ) {
                    runCatching { currentUser.getIdToken(true).await() }
                    db.collection("system_config").document("app_state").get(Source.SERVER).await()
                } else if (err != null) {
                    throw err
                }
            }

            // Keep core system metadata & user scope warm in local cache while syncing
            val sysConfigRepo = SystemConfigRepository(db)
            val sysPoliciesRepo = SystemPoliciesRepository(db)
            coroutineScope {
                val labsTask = async { runCatching { db.collection("labs").get(Source.SERVER).await() } }
                val hoursTask = async { runCatching { sysConfigRepo.getSchoolOperationalHoursOnce() } }
                val opTask = async { runCatching { sysPoliciesRepo.getOperationalPolicyOnce(applicationContext) } }
                labsTask.await()
                hoursTask.await()
                opTask.await()
            }

            ReminderPreferencesRepository(applicationContext).setActiveUserId(currentUser.uid)
            CloudSyncMonitor.onAuthenticatedSessionStarted(applicationContext, currentUser.uid)
            CloudSyncMonitor.reportBackgroundSyncSucceeded(applicationContext)
            Result.success()
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: e.message.orEmpty()
            Log.w(TAG, "Sinkronisasi periodik cloud tertunda: $msg")
            if (FirebaseAuth.getInstance().currentUser == null) {
                Result.success()
            } else if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
    }

    companion object {
        private const val TAG = "CloudSyncWorker"
        private const val MAX_RETRY_ATTEMPTS = 4
    }
}
