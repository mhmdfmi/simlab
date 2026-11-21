package com.example.worker

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.ReminderSummary

object LabReminderNotificationDispatcher {

    const val CHANNEL_LOAN_DUE = "simlab_loan_due_v2"
    const val CHANNEL_KBM_UPCOMING = "simlab_kbm_upcoming_v2"
    private const val LEGACY_CHANNEL_LOAN_DUE = "simlab_loan_due"
    private const val LEGACY_CHANNEL_KBM_UPCOMING = "simlab_kbm_upcoming"
    private const val NOTIFICATION_ID_TEST = 1000

    fun toPositiveNotificationId(key: String): Int {
        return (key.hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)
    }

    fun hasNotificationPermissionGrant(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        if (!hasNotificationPermissionGrant(context)) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_LOAN_DUE) }
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_KBM_UPCOMING) }

        val loanChannel = NotificationChannel(
            CHANNEL_LOAN_DUE,
            "Pengingat Peminjaman Alat",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi alat lab yang mendekati jatuh tempo atau terlambat dikembalikan."
            enableLights(true)
            enableVibration(true)
        }
        val kbmChannel = NotificationChannel(
            CHANNEL_KBM_UPCOMING,
            "Pengingat Jadwal KBM Lab",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi jadwal praktikum KBM tetap yang akan segera dimulai."
            enableLights(true)
            enableVibration(true)
        }
        manager.createNotificationChannels(listOf(loanChannel, kbmChannel))
    }

    @SuppressLint("MissingPermission")
    fun dispatchSummaryNotifications(
        context: Context,
        summary: ReminderSummary,
        sentKeys: Set<String>
    ): List<String> {
        if (!summary.hasAnyAlert || !canPostNotifications(context)) return emptyList()
        ensureNotificationChannels(context)

        val newlySentKeys = mutableListOf<String>()

        summary.kbmAlerts
            .filterNot { it.dedupeKey in sentKeys }
            .take(3)
            .forEach { alert ->
                val labLabel = alert.booking.labName.ifBlank { alert.booking.labId }
                val subj = alert.booking.subjectName.ifBlank { alert.booking.purpose }.ifBlank { "Jadwal KBM" }
                postNotification(
                    context = context,
                    channelId = CHANNEL_KBM_UPCOMING,
                    notificationId = toPositiveNotificationId(alert.dedupeKey),
                    title = "KBM Sebentar Lagi ($labLabel)",
                    body = "$subj • ${alert.formattedStartCountdown()}"
                )
                newlySentKeys.add(alert.dedupeKey)
            }

        summary.loanAlerts
            .filterNot { it.dedupeKey in sentKeys }
            .take(3)
            .forEach { alert ->
                val labLabel = alert.loan.labName.ifBlank { alert.loan.labId }
                val prefix = if (alert.isOverdue) "Terlambat" else "Jatuh Tempo"
                postNotification(
                    context = context,
                    channelId = CHANNEL_LOAN_DUE,
                    notificationId = toPositiveNotificationId(alert.dedupeKey),
                    title = "$prefix Pengembalian Alat ($labLabel)",
                    body = "${alert.loan.borrowerName} (${alert.totalItemCount} item) • ${alert.formattedUrgency()}"
                )
                newlySentKeys.add(alert.dedupeKey)
            }

        return newlySentKeys
    }

    @SuppressLint("MissingPermission")
    fun dispatchManualDiagnosticNotification(
        context: Context,
        summary: ReminderSummary
    ): String {
        if (!canPostNotifications(context)) {
            return "Izin notifikasi belum aktif. Aktifkan izin notifikasi aplikasi di perangkat ini."
        }
        ensureNotificationChannels(context)

        var postedCount = 0
        summary.kbmAlerts.take(2).forEach { alert ->
            val labLabel = alert.booking.labName.ifBlank { alert.booking.labId }
            val subj = alert.booking.subjectName.ifBlank { alert.booking.purpose }.ifBlank { "Jadwal KBM" }
            postNotification(
                context = context,
                channelId = CHANNEL_KBM_UPCOMING,
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = "KBM Sebentar Lagi ($labLabel)",
                body = "$subj • ${alert.formattedStartCountdown()}"
            )
            postedCount++
        }

        summary.loanAlerts.take(2).forEach { alert ->
            val labLabel = alert.loan.labName.ifBlank { alert.loan.labId }
            val prefix = if (alert.isOverdue) "Terlambat" else "Jatuh Tempo"
            postNotification(
                context = context,
                channelId = CHANNEL_LOAN_DUE,
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = "$prefix Pengembalian Alat ($labLabel)",
                body = "${alert.loan.borrowerName} (${alert.totalItemCount} item) • ${alert.formattedUrgency()}"
            )
            postedCount++
        }

        if (postedCount > 0) {
            return "$postedCount notifikasi pengingat berhasil dikirim ke panel sistem."
        }

        postNotification(
            context = context,
            channelId = CHANNEL_KBM_UPCOMING,
            notificationId = NOTIFICATION_ID_TEST,
            title = "SIMLAB: Sistem Pengingat Aktif",
            body = "Tidak ada KBM terdekat atau alat jatuh tempo saat ini. Notifikasi siap berjalan otomatis."
        )
        return "Notifikasi uji terkirim! Belum ada pengingat jatuh tempo/KBM aktif saat ini."
    }

    @SuppressLint("MissingPermission")
    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (!canPostNotifications(context)) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
