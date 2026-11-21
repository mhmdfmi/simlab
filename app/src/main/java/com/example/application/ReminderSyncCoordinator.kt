package com.example.application

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.worker.LabReminderReceiver
import com.example.worker.LabReminderWorker
import java.util.concurrent.TimeUnit

object ReminderSyncCoordinator {

    private const val UNIQUE_PERIODIC_WORK = "simlab_periodic_lab_reminders"
    private const val UNIQUE_IMMEDIATE_WORK = "simlab_immediate_lab_reminder"
    private const val UNIQUE_WINDOW_WORK = "simlab_window_lab_reminder"
    private const val ALARM_REQUEST_CODE = 4201
    private const val MIN_DELAY_MS = 15_000L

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

        val periodicRequest = PeriodicWorkRequestBuilder<LabReminderWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.NONE)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicRequest
        )

        runImmediateCheck(appContext)
    }

    fun runImmediateCheck(context: Context) {
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)
        val immediateCheck = OneTimeWorkRequestBuilder<LabReminderWorker>()
            .setConstraints(Constraints.NONE)
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_IMMEDIATE_WORK,
            ExistingWorkPolicy.REPLACE,
            immediateCheck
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
            .setConstraints(Constraints.NONE)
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
