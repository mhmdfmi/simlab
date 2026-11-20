package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.UserProfile
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.ReminderPreferencesRepository
import com.example.data.repository.SystemConfigRepository
import com.example.domain.LabReminderEvaluator
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await

class LabReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success()
        val prefsRepo = ReminderPreferencesRepository(applicationContext)
        val prefs = prefsRepo.getPreferencesOnce()
        if (!prefs.remindersEnabled) return Result.success()

        return try {
            val db = FirestoreProvider.getFirestore(applicationContext)
            val userSnap = db.collection("users").document(uid).get().await()
            val userProfile = userSnap.toObject(UserProfile::class.java)?.copy(id = userSnap.id)
                ?: return Result.success()
            if (userProfile.banned) return Result.success()

            val labs = db.collection("labs").get().await()
                .documents.mapNotNull { doc -> doc.toObject(Lab::class.java)?.copy(id = doc.id) }
            val loans = db.collection("equipment_loans").get().await()
                .documents.mapNotNull { doc -> doc.toObject(EquipmentLoan::class.java)?.copy(id = doc.id) }
            val bookings = db.collection("lab_bookings").get().await()
                .documents.mapNotNull { doc -> doc.toObject(LabBooking::class.java)?.copy(id = doc.id) }
            val schoolHours = SystemConfigRepository(db).getSchoolOperationalHoursOnce()

            val summary = LabReminderEvaluator.evaluate(
                user = userProfile,
                labs = labs,
                loans = loans,
                bookings = bookings,
                schoolHours = schoolHours,
                preferences = prefs
            )

            if (!summary.hasAnyAlert || !canPostNotifications()) {
                return Result.success()
            }

            ensureNotificationChannels()
            val newlySentKeys = mutableListOf<String>()

            summary.kbmAlerts.filterNot { it.dedupeKey in prefs.sentReminderKeys }.take(2).forEach { alert ->
                val labLabel = alert.booking.labName.ifBlank { alert.booking.labId }
                val subj = alert.booking.subjectName.ifBlank { alert.booking.purpose }.ifBlank { "Jadwal KBM" }
                postNotification(
                    channelId = CHANNEL_KBM_UPCOMING,
                    notificationId = alert.dedupeKey.hashCode(),
                    title = "KBM Sebentar Lagi ($labLabel)",
                    body = "$subj • ${alert.formattedStartCountdown()}"
                )
                newlySentKeys.add(alert.dedupeKey)
            }

            summary.loanAlerts.filterNot { it.dedupeKey in prefs.sentReminderKeys }.take(2).forEach { alert ->
                val labLabel = alert.loan.labName.ifBlank { alert.loan.labId }
                val prefix = if (alert.isOverdue) "Terlambat" else "Jatuh Tempo"
                postNotification(
                    channelId = CHANNEL_LOAN_DUE,
                    notificationId = alert.dedupeKey.hashCode(),
                    title = "$prefix Pengembalian Alat ($labLabel)",
                    body = "${alert.loan.borrowerName} (${alert.totalItemCount} item) • ${alert.formattedUrgency()}"
                )
                newlySentKeys.add(alert.dedupeKey)
            }

            prefsRepo.markRemindersSent(newlySentKeys)
            Result.success()
        } catch (e: Exception) {
            Log.w("LabReminderWorker", "Evaluasi pengingat dilewati: ${e.message}")
            Result.success()
        }
    }

    private fun canPostNotifications(): Boolean {
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val loanChannel = NotificationChannel(
            CHANNEL_LOAN_DUE,
            "Pengingat Peminjaman Alat",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifikasi alat lab yang mendekati jatuh tempo atau terlambat dikembalikan."
        }
        val kbmChannel = NotificationChannel(
            CHANNEL_KBM_UPCOMING,
            "Pengingat Jadwal KBM Lab",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifikasi jadwal praktikum KBM tetap yang akan segera dimulai."
        }
        manager.createNotificationChannels(listOf(loanChannel, kbmChannel))
    }

    private fun postNotification(
        channelId: String,
        notificationId: Int,
        title: String,
        body: String
    ) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        if (canPostNotifications()) {
            NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
        }
    }

    companion object {
        const val CHANNEL_LOAN_DUE = "simlab_loan_due"
        const val CHANNEL_KBM_UPCOMING = "simlab_kbm_upcoming"
    }
}
