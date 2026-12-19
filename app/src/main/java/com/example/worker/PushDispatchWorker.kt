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
        val db = FirestoreProvider.getFirestore(applicationContext)
        val mode = inputData.getString(KEY_MODE).orEmpty().trim()
        val outcome = if (mode == MODE_PROCUREMENT_EVENT) {
            val requestId = inputData.getString(KEY_REQUEST_ID).orEmpty().trim()
            val event = inputData.getString(KEY_EVENT).orEmpty().trim()
            val eventKey = inputData.getString(KEY_EVENT_KEY).orEmpty().trim()
            val note = inputData.getString(KEY_NOTE).orEmpty().trim()
            if (requestId.isBlank() || event.isBlank()) return Result.success()
            PushDispatcherClient.dispatchProcurementEvent(
                context = applicationContext,
                requestId = requestId,
                event = event,
                eventKey = eventKey,
                note = note,
                db = db
            )
        } else {
            val notifId = inputData.getString(KEY_NOTIF_ID).orEmpty().trim()
            if (notifId.isBlank()) return Result.success()
            PushDispatcherClient.dispatchNotification(applicationContext, notifId, db)
        }

        val logKey = inputData.getString(KEY_EVENT_KEY)
            ?: inputData.getString(KEY_NOTIF_ID)
            ?: mode
        return when (outcome) {
            is PushDispatchResult.Success -> Result.success()
            PushDispatchResult.NotConfigured -> Result.success()
            is PushDispatchResult.NonRetryableFailure -> {
                Log.w(TAG, "Dispatch push dihentikan ($logKey): ${outcome.reason}")
                Result.success()
            }
            is PushDispatchResult.RetryableFailure -> {
                Log.w(TAG, "Dispatch push gagal sementara ($logKey): ${outcome.reason}")
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        private const val TAG = "PushDispatchWorker"
        private const val MAX_RETRY_ATTEMPTS = 5
        const val KEY_NOTIF_ID = "notif_id"
        const val KEY_MODE = "mode"
        const val MODE_PROCUREMENT_EVENT = "procurement_event"
        const val KEY_REQUEST_ID = "request_id"
        const val KEY_EVENT = "event"
        const val KEY_EVENT_KEY = "event_key"
        const val KEY_NOTE = "note"
    }
}
