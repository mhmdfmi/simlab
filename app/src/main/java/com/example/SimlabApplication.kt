package com.example

import android.app.Application
import com.example.data.repository.ReminderPreferencesRepository
import com.example.worker.LabReminderNotificationDispatcher
import com.example.worker.NetworkConnectivityMonitor
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.initialize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SimlabApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        runCatching { Firebase.initialize(this) }
        if (BuildConfig.DEBUG) {
            runCatching {
                Firebase.appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
            }
        }

        NetworkConnectivityMonitor.register(this)

        appScope.launch {
            val prefs = ReminderPreferencesRepository(applicationContext).getPreferencesOnce()
            LabReminderNotificationDispatcher.ensureNotificationChannels(applicationContext, prefs)
        }
    }
}
