package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.notification.PushDispatchResult
import com.example.data.repository.notification.PushDispatcherClient

class PushDispatchWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val notifId = inputData.getString(KEY_NOTIF_ID).orEmpty().trim()
        if (notifId.isBlank()) return Result.success()

        val db = FirestoreProvider.getFirestore(applicationContext)
        return when (val outcome = PushDispatcherClient.dispatchNotification(applicationContext, notifId, db)) {
            is PushDispatchResult.Success -> Result.success()
            PushDispatchResult.NotConfigured -> Result.success()
            is PushDispatchResult.NonRetryableFailure -> {
                Log.w(TAG, "Dispatch push dihentikan ($notifId): ${outcome.reason}")
                Result.success()
            }
            is PushDispatchResult.RetryableFailure -> {
                Log.w(TAG, "Dispatch push gagal sementara ($notifId): ${outcome.reason}")
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        private const val TAG = "PushDispatchWorker"
        private const val MAX_RETRY_ATTEMPTS = 5
        const val KEY_NOTIF_ID = "notif_id"
    }
}
