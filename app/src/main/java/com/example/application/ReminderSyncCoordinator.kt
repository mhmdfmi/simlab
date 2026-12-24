package com.example.application

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.worker.CloudSyncWorker
import com.example.worker.FcmSyncWorker
import com.example.worker.LabReminderReceiver
import com.example.worker.LabReminderWorker
import com.example.worker.PushDispatchWorker
import java.util.concurrent.TimeUnit

object ReminderSyncCoordinator {

    const val UNIQUE_PERIODIC_WORK = "simlab_periodic_lab_reminders"
    const val UNIQUE_PERIODIC_CLOUD_SYNC_WORK = "simlab_periodic_cloud_resync"
    const val UNIQUE_IMMEDIATE_CLOUD_SYNC_WORK = "simlab_immediate_cloud_resync"
    const val UNIQUE_IMMEDIATE_WORK = "simlab_immediate_lab_reminder"
    const val UNIQUE_WINDOW_WORK = "simlab_window_lab_reminder"
    const val UNIQUE_FCM_SYNC_WORK = "simlab_fcm_topic_token_sync"
    const val UNIQUE_NETWORK_RECOVERY_WORK = "simlab_network_recovery_sync"
    private const val ALARM_REQUEST_CODE = 4201
    private const val MIN_DELAY_MS = 15_000L
    internal const val REMINDER_PERIODIC_INTERVAL_HOURS = 3L

    private fun connectedConstraints(): Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedulePeriodicCloudSync(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        val workManager = runCatching { WorkManager.getInstance(appContext) }.getOrNull() ?: return
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_CLOUD_SYNC_WORK)
            workManager.cancelUniqueWork(UNIQUE_IMMEDIATE_CLOUD_SYNC_WORK)
            return
        }

        val periodicCloudRequest = PeriodicWorkRequestBuilder<CloudSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_CLOUD_SYNC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicCloudRequest
        )
    }

    fun triggerImmediateCloudSync(context: Context) {
        val appContext = context.applicationContext
        val workManager = runCatching { WorkManager.getInstance(appContext) }.getOrNull() ?: return
        val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_IMMEDIATE_CLOUD_SYNC_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun schedulePeriodicAndCheckNow(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            workManager.cancelUniqueWork(UNIQUE_IMMEDIATE_WORK)
            workManager.cancelUniqueWork(UNIQUE_WINDOW_WORK)
            cancelWindowAlarm(appContext)
            return
        }

        val periodicRequest = PeriodicWorkRequestBuilder<LabReminderWorker>(
            REMINDER_PERIODIC_INTERVAL_HOURS,
            TimeUnit.HOURS
        )
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicRequest
        )

        runImmediateCheck(appContext, fromFcmSync = false, expedited = false)
    }

    fun runImmediateCheck(
        context: Context,
        fromFcmSync: Boolean = false,
        expedited: Boolean = false
    ) {
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)
        val builder = OneTimeWorkRequestBuilder<LabReminderWorker>()
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(LabReminderWorker.KEY_FROM_FCM_SYNC to fromFcmSync))

        if (expedited) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }

        workManager.enqueueUniqueWork(
            UNIQUE_IMMEDIATE_WORK,
            ExistingWorkPolicy.REPLACE,
            builder.build()
        )
    }

    fun enqueuePushDispatch(context: Context, notifId: String) {
        val cleanId = notifId.trim()
        if (cleanId.isBlank()) return
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)
        val request = OneTimeWorkRequestBuilder<PushDispatchWorker>()
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf(PushDispatchWorker.KEY_NOTIF_ID to cleanId))
            .build()

        workManager.enqueueUniqueWork(
            "simlab_push_dispatch_$cleanId",
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun enqueueProcurementEventDispatch(
        context: Context,
        requestId: String,
        event: String,
        eventKey: String,
        note: String = ""
    ) {
        val cleanReqId = requestId.trim()
        val cleanEvent = event.trim().uppercase()
        val cleanKey = eventKey.trim().ifBlank { "${cleanReqId}_$cleanEvent" }
        if (cleanReqId.isBlank() || cleanEvent.isBlank()) return
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)
        val request = OneTimeWorkRequestBuilder<PushDispatchWorker>()
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(
                workDataOf(
                    PushDispatchWorker.KEY_MODE to PushDispatchWorker.MODE_PROCUREMENT_EVENT,
                    PushDispatchWorker.KEY_REQUEST_ID to cleanReqId,
                    PushDispatchWorker.KEY_EVENT to cleanEvent,
                    PushDispatchWorker.KEY_EVENT_KEY to cleanKey,
                    PushDispatchWorker.KEY_NOTE to note.trim().take(300)
                )
            )
            .build()

        workManager.enqueueUniqueWork(
            "simlab_proc_push_$cleanKey",
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun scheduleFcmTopicSync(context: Context, expedited: Boolean = false) {
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)
        val builder = OneTimeWorkRequestBuilder<FcmSyncWorker>()
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)

        if (expedited) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }

        workManager.enqueueUniqueWork(
            UNIQUE_FCM_SYNC_WORK,
            ExistingWorkPolicy.REPLACE,
            builder.build()
        )
    }

    fun onNetworkRestored(context: Context) {
        val appContext = context.applicationContext
        CloudSyncMonitor.onNetworkRestored(appContext)
        val workManager = runCatching { WorkManager.getInstance(appContext) }.getOrNull() ?: return

        val cloudSync = OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_IMMEDIATE_CLOUD_SYNC_WORK,
            ExistingWorkPolicy.REPLACE,
            cloudSync
        )

        val fcmSync = OneTimeWorkRequestBuilder<FcmSyncWorker>()
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_FCM_SYNC_WORK,
            ExistingWorkPolicy.KEEP,
            fcmSync
        )

        val dataSync = OneTimeWorkRequestBuilder<LabReminderWorker>()
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(LabReminderWorker.KEY_FROM_FCM_SYNC to true))
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_NETWORK_RECOVERY_WORK,
            ExistingWorkPolicy.REPLACE,
            dataSync
        )
    }

    fun scheduleWindowWakeup(
        context: Context,
        enabled: Boolean,
        delayMillis: Long?
    ) {
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)
        if (!enabled || delayMillis == null) {
            workManager.cancelUniqueWork(UNIQUE_WINDOW_WORK)
            cancelWindowAlarm(appContext)
            return
        }

        val safeDelayMs = delayMillis.coerceAtLeast(MIN_DELAY_MS)
        val delayedWork = OneTimeWorkRequestBuilder<LabReminderWorker>()
            .setInitialDelay(safeDelayMs, TimeUnit.MILLISECONDS)
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_WINDOW_WORK,
            ExistingWorkPolicy.REPLACE,
            delayedWork
        )

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMs = System.currentTimeMillis() + safeDelayMs
        val pendingIntent = buildAlarmPendingIntent(appContext)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            }
        }
    }

    private fun cancelWindowAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(context)
        runCatching { alarmManager.cancel(pendingIntent) }
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, LabReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
