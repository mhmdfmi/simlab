package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.application.ReminderSyncCoordinator
import com.example.data.repository.notification.ReminderPreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefsRepo = ReminderPreferencesRepository(appContext)
                val prefs = prefsRepo.getPreferencesOnce()
                LabReminderNotificationDispatcher.ensureNotificationChannels(appContext, prefs)

                val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: prefs.activeUserId.takeIf { it.isNotBlank() }

                if (!uid.isNullOrBlank()) {
                    ReminderSyncCoordinator.scheduleFcmTopicSync(appContext)
                    if (prefs.remindersEnabled) {
                        ReminderSyncCoordinator.schedulePeriodicAndCheckNow(appContext, true)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
