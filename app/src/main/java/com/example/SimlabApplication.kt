package com.example

import android.app.Application
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.notification.ReminderPreferencesRepository
import com.example.util.LocalCrashRecorder
import com.example.util.StartupBreadcrumbs
import com.example.worker.LabReminderNotificationDispatcher
import com.example.worker.NetworkConnectivityMonitor
import com.google.firebase.Firebase
import com.google.firebase.initialize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SimlabApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        LocalCrashRecorder.install(this)
        StartupBreadcrumbs.record("SimlabApplication.onCreate")
        val fbOk = runCatching { Firebase.initialize(this) }.isSuccess
        StartupBreadcrumbs.record("Firebase.initialize=${if (fbOk) "ok" else "failed"}")

        NetworkConnectivityMonitor.register(this)
        CloudSyncMonitor.start(this)

        appScope.launch {
            val prefs = ReminderPreferencesRepository(applicationContext).getPreferencesOnce()
            LabReminderNotificationDispatcher.ensureNotificationChannels(applicationContext, prefs)
        }
    }
}
