package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.application.ReminderSyncCoordinator

class LabReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        ReminderSyncCoordinator.runImmediateCheck(context.applicationContext)
    }
}
