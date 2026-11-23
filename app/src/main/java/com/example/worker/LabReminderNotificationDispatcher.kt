package com.example.worker

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.LabNotification
import com.example.data.repository.ReminderPreferences
import com.example.domain.ReminderSummary

object LabReminderNotificationDispatcher {

    const val CHANNEL_LOAN_DUE = "simlab_loan_due_v2"
    const val CHANNEL_KBM_UPCOMING = "simlab_kbm_upcoming_v2"
    const val CHANNEL_TEAM_ACTIVITY = "simlab_team_activity_v1"
    const val EXTRA_NAVIGATE_DESTINATION = "simlab_nav_dest"
    const val EXTRA_ENTITY_TYPE = "simlab_entity_type"
    const val EXTRA_NOTIFICATION_ID = "simlab_notif_id"
    const val NAV_DEST_NOTIFICATIONS = "notifications"

    const val GROUP_TEAM_ACTIVITY = "simlab_group_team_activity"
    const val GROUP_LOAN_DUE = "simlab_group_loan_due"
    const val GROUP_KBM_UPCOMING = "simlab_group_kbm_upcoming"

    private const val LEGACY_CHANNEL_LOAN_DUE = "simlab_loan_due"
    private const val LEGACY_CHANNEL_KBM_UPCOMING = "simlab_kbm_upcoming"
    private const val NOTIFICATION_ID_TEST = 1000
    private const val NOTIFICATION_ID_TEST_SOUND = 1001
    private const val SUMMARY_ID_TEAM = 9101
    private const val SUMMARY_ID_LOAN = 9102
    private const val SUMMARY_ID_KBM = 9103

    fun channelIdForLoan(channelVersion: Int): String =
        if (channelVersion <= 0) CHANNEL_LOAN_DUE else "${CHANNEL_LOAN_DUE}_c$channelVersion"

    fun channelIdForKbm(channelVersion: Int): String =
        if (channelVersion <= 0) CHANNEL_KBM_UPCOMING else "${CHANNEL_KBM_UPCOMING}_c$channelVersion"

    fun channelIdForTeam(channelVersion: Int): String =
        if (channelVersion <= 0) CHANNEL_TEAM_ACTIVITY else "${CHANNEL_TEAM_ACTIVITY}_c$channelVersion"

    fun toPositiveNotificationId(key: String): Int {
        return (key.hashCode() and 0x7FFFFFFF).coerceAtLeast(1002)
    }

    fun resolveSoundUri(preferences: ReminderPreferences): Uri? {
        if (!preferences.soundEnabled) return null
        val custom = preferences.soundUri.trim()
        if (custom.isNotBlank()) {
            return runCatching { Uri.parse(custom) }.getOrNull()
        }
        return runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }.getOrNull()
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

    fun ensureNotificationChannels(
        context: Context,
        preferences: ReminderPreferences = ReminderPreferences()
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_LOAN_DUE) }
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_KBM_UPCOMING) }

        val version = preferences.channelVersion.coerceAtLeast(0)
        for (oldVersion in 0 until version) {
            runCatching { manager.deleteNotificationChannel(channelIdForLoan(oldVersion)) }
            runCatching { manager.deleteNotificationChannel(channelIdForKbm(oldVersion)) }
            runCatching { manager.deleteNotificationChannel(channelIdForTeam(oldVersion)) }
        }

        val soundUri = resolveSoundUri(preferences)
        val audioAttributes = if (soundUri != null) {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        } else {
            null
        }
        val vibrationPattern = if (preferences.vibrationEnabled) longArrayOf(0L, 180L, 90L, 180L) else null

        val loanChannel = NotificationChannel(
            channelIdForLoan(version),
            "Pengingat Peminjaman Alat",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi alat lab yang mendekati jatuh tempo atau terlambat dikembalikan."
            enableLights(true)
            enableVibration(preferences.vibrationEnabled)
            this.vibrationPattern = vibrationPattern
            setSound(soundUri, audioAttributes)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }

        val kbmChannel = NotificationChannel(
            channelIdForKbm(version),
            "Pengingat Jadwal KBM Lab",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi jadwal praktikum KBM tetap yang akan segera dimulai."
            enableLights(true)
            enableVibration(preferences.vibrationEnabled)
            this.vibrationPattern = vibrationPattern
            setSound(soundUri, audioAttributes)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }

        val teamChannel = NotificationChannel(
            channelIdForTeam(version),
            "Aktivitas Tim Laboratorium",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi real-time perubahan inventaris, jadwal, peminjaman, & dokumen pada lab Anda."
            enableLights(true)
            enableVibration(preferences.vibrationEnabled)
            this.vibrationPattern = vibrationPattern
            setSound(soundUri, audioAttributes)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }

        manager.createNotificationChannels(listOf(loanChannel, kbmChannel, teamChannel))
    }

    @SuppressLint("MissingPermission")
    fun dispatchSummaryNotifications(
        context: Context,
        summary: ReminderSummary,
        sentKeys: Set<String>,
        preferences: ReminderPreferences = ReminderPreferences()
    ): List<String> {
        if (!summary.hasAnyAlert || !canPostNotifications(context)) return emptyList()
        ensureNotificationChannels(context, preferences)

        val newlySentKeys = mutableListOf<String>()
        val kbmChannel = channelIdForKbm(preferences.channelVersion)
        val loanChannel = channelIdForLoan(preferences.channelVersion)

        val kbmAlertsToPost = summary.kbmAlerts.filterNot { it.dedupeKey in sentKeys }.take(3)
        kbmAlertsToPost.forEach { alert ->
            val labLabel = alert.booking.labName.ifBlank { alert.booking.labId }
            val subj = alert.booking.subjectName.ifBlank { alert.booking.purpose }.ifBlank { "Jadwal KBM" }
            postNotification(
                context = context,
                channelId = kbmChannel,
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = "KBM Sebentar Lagi ($labLabel)",
                body = "$subj • ${alert.formattedStartCountdown()}",
                publicTitle = "Pengingat Jadwal Lab SIMLAB",
                publicBody = "Ada jadwal praktikum laboratorium yang segera dimulai. Buka kunci untuk detail.",
                preferences = preferences,
                navigateDestination = NAV_DEST_NOTIFICATIONS,
                entityType = "LAB_BOOKING",
                groupKey = GROUP_KBM_UPCOMING
            )
            newlySentKeys.add(alert.dedupeKey)
        }
        if (kbmAlertsToPost.isNotEmpty()) {
            postGroupSummary(
                context = context,
                channelId = kbmChannel,
                summaryId = SUMMARY_ID_KBM,
                groupKey = GROUP_KBM_UPCOMING,
                title = "Pengingat Jadwal KBM SIMLAB",
                body = "${kbmAlertsToPost.size} jadwal lab terdekat memerlukan perhatian."
            )
        }

        val loanAlertsToPost = summary.loanAlerts.filterNot { it.dedupeKey in sentKeys }.take(3)
        loanAlertsToPost.forEach { alert ->
            val labLabel = alert.loan.labName.ifBlank { alert.loan.labId }
            val prefix = if (alert.isOverdue) "Terlambat" else "Jatuh Tempo"
            postNotification(
                context = context,
                channelId = loanChannel,
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = "$prefix Pengembalian Alat ($labLabel)",
                body = "${alert.loan.borrowerName} (${alert.totalItemCount} item) • ${alert.formattedUrgency()}",
                publicTitle = "Pengingat Peminjaman SIMLAB",
                publicBody = "Ada status pengembalian peralatan lab yang perlu diperiksa. Buka kunci untuk detail.",
                preferences = preferences,
                navigateDestination = NAV_DEST_NOTIFICATIONS,
                entityType = "EQUIPMENT_LOAN",
                groupKey = GROUP_LOAN_DUE
            )
            newlySentKeys.add(alert.dedupeKey)
        }
        if (loanAlertsToPost.isNotEmpty()) {
            postGroupSummary(
                context = context,
                channelId = loanChannel,
                summaryId = SUMMARY_ID_LOAN,
                groupKey = GROUP_LOAN_DUE,
                title = "Pengingat Peminjaman Alat SIMLAB",
                body = "${loanAlertsToPost.size} peminjaman mendekati atau melewati jatuh tempo."
            )
        }

        return newlySentKeys
    }

    @SuppressLint("MissingPermission")
    fun dispatchTeamActivityNotification(
        context: Context,
        notification: LabNotification,
        preferences: ReminderPreferences,
        bypassPreferencesGate: Boolean = false
    ): Boolean {
        val labLabel = notification.labName.ifBlank { notification.labId }.ifBlank { "Lab" }
        return dispatchTeamActivityNotification(
            context = context,
            notificationKey = notification.id.ifBlank { "${notification.actorId}_${notification.labId}_${notification.entityId}" },
            actorName = notification.actorName.ifBlank { "Pengelola Lab" },
            actorRoleLabel = notification.actorRoleLabel,
            actionLabel = notification.actionLabel,
            entityLabel = notification.entityLabel,
            entityType = notification.entityType,
            summary = notification.summary,
            labLabel = labLabel,
            preferences = preferences,
            bypassPreferencesGate = bypassPreferencesGate
        )
    }

    @SuppressLint("MissingPermission")
    fun dispatchTeamActivityNotification(
        context: Context,
        notificationKey: String,
        actorName: String,
        actorRoleLabel: String,
        actionLabel: String,
        entityLabel: String,
        summary: String,
        labLabel: String,
        preferences: ReminderPreferences,
        entityType: String = "",
        bypassPreferencesGate: Boolean = false
    ): Boolean {
        if (!bypassPreferencesGate && (!preferences.remindersEnabled || !preferences.teamActivityEnabled)) return false
        if (!canPostNotifications(context)) return false
        ensureNotificationChannels(context, preferences)

        val cleanLab = labLabel.ifBlank { "Lab" }
        val cleanActor = actorName.ifBlank { "Pengelola Lab" }
        val cleanRole = actorRoleLabel.ifBlank { "Staf" }
        val title = "[$actionLabel] $entityLabel • $cleanLab"
        val body = "$cleanActor ($cleanRole): ${summary.ifBlank { "$actionLabel $entityLabel di $cleanLab" }}"
        val teamChannel = channelIdForTeam(preferences.channelVersion)

        postNotification(
            context = context,
            channelId = teamChannel,
            notificationId = toPositiveNotificationId("team_$notificationKey"),
            title = title,
            body = body,
            publicTitle = "Aktivitas Baru SIMLAB TKJ",
            publicBody = "Ada pembaruan $entityLabel pada laboratorium terkait. Buka kunci untuk detail.",
            preferences = preferences,
            navigateDestination = NAV_DEST_NOTIFICATIONS,
            entityType = entityType.ifBlank { null },
            notifDocId = notificationKey.takeIf { it.isNotBlank() },
            groupKey = GROUP_TEAM_ACTIVITY
        )
        postGroupSummary(
            context = context,
            channelId = teamChannel,
            summaryId = SUMMARY_ID_TEAM,
            groupKey = GROUP_TEAM_ACTIVITY,
            title = "Aktivitas Tim Laboratorium",
            body = "Pembaruan terbaru pada lab & jurusan Anda."
        )
        return true
    }

    @SuppressLint("MissingPermission")
    fun dispatchManualDiagnosticNotification(
        context: Context,
        summary: ReminderSummary,
        preferences: ReminderPreferences = ReminderPreferences()
    ): String {
        if (!canPostNotifications(context)) {
            return "Izin notifikasi belum aktif. Aktifkan izin notifikasi aplikasi di perangkat ini."
        }
        ensureNotificationChannels(context, preferences)

        var postedCount = 0
        summary.kbmAlerts.take(2).forEach { alert ->
            val labLabel = alert.booking.labName.ifBlank { alert.booking.labId }
            val subj = alert.booking.subjectName.ifBlank { alert.booking.purpose }.ifBlank { "Jadwal KBM" }
            postNotification(
                context = context,
                channelId = channelIdForKbm(preferences.channelVersion),
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = "KBM Sebentar Lagi ($labLabel)",
                body = "$subj • ${alert.formattedStartCountdown()}",
                publicTitle = "Pengingat Jadwal Lab SIMLAB",
                publicBody = "Ada jadwal praktikum laboratorium yang segera dimulai. Buka kunci untuk detail.",
                preferences = preferences,
                navigateDestination = NAV_DEST_NOTIFICATIONS,
                entityType = "LAB_BOOKING",
                groupKey = GROUP_KBM_UPCOMING
            )
            postedCount++
        }

        summary.loanAlerts.take(2).forEach { alert ->
            val labLabel = alert.loan.labName.ifBlank { alert.loan.labId }
            val prefix = if (alert.isOverdue) "Terlambat" else "Jatuh Tempo"
            postNotification(
                context = context,
                channelId = channelIdForLoan(preferences.channelVersion),
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = "$prefix Pengembalian Alat ($labLabel)",
                body = "${alert.loan.borrowerName} (${alert.totalItemCount} item) • ${alert.formattedUrgency()}",
                publicTitle = "Pengingat Peminjaman SIMLAB",
                publicBody = "Ada status pengembalian peralatan lab yang perlu diperiksa. Buka kunci untuk detail.",
                preferences = preferences,
                navigateDestination = NAV_DEST_NOTIFICATIONS,
                entityType = "EQUIPMENT_LOAN",
                groupKey = GROUP_LOAN_DUE
            )
            postedCount++
        }

        if (postedCount > 0) {
            return "$postedCount notifikasi pengingat berhasil dikirim ke panel sistem."
        }

        postNotification(
            context = context,
            channelId = channelIdForKbm(preferences.channelVersion),
            notificationId = NOTIFICATION_ID_TEST,
            title = "SIMLAB: Sistem Pengingat Aktif",
            body = "Tidak ada KBM terdekat atau alat jatuh tempo saat ini. Notifikasi siap berjalan otomatis.",
            publicTitle = "SIMLAB: Sistem Pengingat Aktif",
            publicBody = "Layanan pengingat SIMLAB aktif di perangkat ini.",
            preferences = preferences,
            navigateDestination = NAV_DEST_NOTIFICATIONS
        )
        return "Notifikasi uji terkirim! Belum ada pengingat jatuh tempo/KBM aktif saat ini."
    }

    @SuppressLint("MissingPermission")
    fun dispatchTestSoundNotification(
        context: Context,
        preferences: ReminderPreferences
    ): String {
        if (!canPostNotifications(context)) {
            return "Izin notifikasi belum aktif. Aktifkan izin notifikasi terlebih dahulu."
        }
        ensureNotificationChannels(context, preferences)
        val soundDesc = if (preferences.soundEnabled) preferences.soundLabel else "Senyap"
        val vibDesc = if (preferences.vibrationEnabled) "Getar Aktif" else "Tanpa Getar"
        postNotification(
            context = context,
            channelId = channelIdForTeam(preferences.channelVersion),
            notificationId = NOTIFICATION_ID_TEST_SOUND,
            title = "Uji Suara & Notifikasi Tim SIMLAB",
            body = "Nada: $soundDesc • $vibDesc. Perubahan tim lab akan muncul dengan profil ini.",
            publicTitle = "Uji Notifikasi SIMLAB",
            publicBody = "Notifikasi uji SIMLAB aktif dengan privasi lock screen.",
            preferences = preferences,
            navigateDestination = NAV_DEST_NOTIFICATIONS
        )
        return "Notifikasi uji dikirim ($soundDesc, $vibDesc)."
    }

    internal fun buildNotificationPairForTest(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        publicTitle: String,
        publicBody: String,
        preferences: ReminderPreferences,
        navigateDestination: String? = NAV_DEST_NOTIFICATIONS,
        entityType: String? = null,
        notifDocId: String? = null,
        groupKey: String? = null
    ): android.app.Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!navigateDestination.isNullOrBlank()) {
                putExtra(EXTRA_NAVIGATE_DESTINATION, navigateDestination)
            }
            if (!entityType.isNullOrBlank()) {
                putExtra(EXTRA_ENTITY_TYPE, entityType)
            }
            if (!notifDocId.isNullOrBlank()) {
                putExtra(EXTRA_NOTIFICATION_ID, notifDocId)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicVersion = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(publicTitle)
            .setContentText(publicBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .build()

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!groupKey.isNullOrBlank()) {
            builder.setGroup(groupKey)
        }

        val soundUri = resolveSoundUri(preferences)
        if (soundUri != null) {
            builder.setSound(soundUri)
        } else {
            builder.setSilent(true)
        }
        if (preferences.vibrationEnabled) {
            builder.setVibrate(longArrayOf(0L, 180L, 90L, 180L))
        }

        return builder.build()
    }

    @SuppressLint("MissingPermission")
    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        publicTitle: String,
        publicBody: String,
        preferences: ReminderPreferences,
        navigateDestination: String? = null,
        entityType: String? = null,
        notifDocId: String? = null,
        groupKey: String? = null
    ) {
        if (!canPostNotifications(context)) return
        val notification = buildNotificationPairForTest(
            context = context,
            channelId = channelId,
            notificationId = notificationId,
            title = title,
            body = body,
            publicTitle = publicTitle,
            publicBody = publicBody,
            preferences = preferences,
            navigateDestination = navigateDestination,
            entityType = entityType,
            notifDocId = notifDocId,
            groupKey = groupKey
        )
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    @SuppressLint("MissingPermission")
    private fun postGroupSummary(
        context: Context,
        channelId: String,
        summaryId: Int,
        groupKey: String,
        title: String,
        body: String
    ) {
        if (!canPostNotifications(context)) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAVIGATE_DESTINATION, NAV_DEST_NOTIFICATIONS)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            summaryId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val publicSummary = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Notifikasi SIMLAB TKJ")
            .setContentText("Buka kunci perangkat untuk melihat ringkasan notifikasi.")
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .build()

        val summaryNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setSilent(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicSummary)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(summaryId, summaryNotification)
    }
}
