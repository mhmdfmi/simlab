package com.example.application

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.worker.LabReminderWorker
import java.util.concurrent.TimeUnit

object ReminderSyncCoordinator {

    private const val UNIQUE_PERIODIC_WORK = "simlab_periodic_lab_reminders"

    fun schedulePeriodicAndCheckNow(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<LabReminderWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicRequest
        )

        val immediateCheck = OneTimeWorkRequestBuilder<LabReminderWorker>()
            .setConstraints(constraints)
            .build()
        workManager.enqueue(immediateCheck)
    }
}
