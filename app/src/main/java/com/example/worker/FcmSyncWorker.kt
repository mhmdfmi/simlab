package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.notification.ReminderPreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

class FcmSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = ReminderPreferencesRepository(applicationContext)
        val prefs = prefsRepo.getPreferencesOnce()
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: prefs.activeUserId.takeIf { it.isNotBlank() }
            ?: return Result.success()

        return try {
            val db = FirestoreProvider.getFirestore(applicationContext)
            val userSnap = runCatching {
                db.collection("users").document(uid).get(Source.SERVER).await()
            }.getOrElse {
                db.collection("users").document(uid).get().await()
            }
            val userProfile = userSnap.toObject(UserProfile::class.java)?.copy(id = userSnap.id)
                ?: return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()

            val labsSnap = runCatching {
                db.collection("labs").get(Source.SERVER).await()
            }.getOrElse {
                db.collection("labs").get().await()
            }
            val labs = labsSnap.documents.mapNotNull { doc ->
                doc.toObject(Lab::class.java)?.copy(id = doc.id)
            }

            val outcome = FcmTopicSyncManager.syncSubscriptions(
                context = applicationContext,
                user = userProfile,
                labs = labs,
                db = db
            )

            if (outcome.fullySynced || userProfile.banned) {
                Result.success()
            } else if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Log.w(TAG, "Sinkronisasi FCM belum lengkap (${outcome.lastError}); menjadwalkan retry.")
                Result.retry()
            } else {
                Result.failure()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Gagal sinkronisasi FCM di background: ${e.message}")
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "FcmSyncWorker"
        private const val MAX_RETRY_ATTEMPTS = 5
    }
}
