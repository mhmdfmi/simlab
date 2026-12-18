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
import com.example.data.model.documents.LabNotification
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.notification.ReminderPreferences
import com.example.domain.booking.ReminderSummary
import com.example.ui.theme.actionLabelFor
import com.example.ui.theme.actorRoleLabelFor
import com.example.ui.theme.entityLabelFor
import com.example.ui.theme.scopeSummaryFor

object LabReminderNotificationDispatcher {

    const val CHANNEL_LOAN_DUE = "simlab_loan_due_v2"
    const val CHANNEL_KBM_UPCOMING = "simlab_kbm_upcoming_v2"
    const val CHANNEL_TEAM_ACTIVITY = "simlab_team_activity_v1"
    const val CHANNEL_MAINTENANCE = "simlab_maintenance_v1"
    const val EXTRA_NAVIGATE_DESTINATION = "simlab_nav_dest"
    const val EXTRA_ENTITY_TYPE = "simlab_entity_type"
    const val EXTRA_NOTIFICATION_ID = "simlab_notif_id"
    const val NAV_DEST_NOTIFICATIONS = "notifications"

    const val GROUP_TEAM_ACTIVITY = "simlab_group_team_activity"
    const val GROUP_LOAN_DUE = "simlab_group_loan_due"
    const val GROUP_KBM_UPCOMING = "simlab_group_kbm_upcoming"
    const val GROUP_MAINTENANCE = "simlab_group_maintenance"

    private const val LEGACY_CHANNEL_LOAN_DUE = "simlab_loan_due"
    private const val LEGACY_CHANNEL_KBM_UPCOMING = "simlab_kbm_upcoming"
    private const val NOTIFICATION_ID_TEST = 1000
    private const val NOTIFICATION_ID_TEST_SOUND = 1001
    private const val SUMMARY_ID_TEAM = 9101
    private const val SUMMARY_ID_LOAN = 9102
    private const val SUMMARY_ID_KBM = 9103
    private const val SUMMARY_ID_MAINTENANCE = 9104

    fun channelIdForLoan(channelVersion: Int): String =
        if (channelVersion <= 0) CHANNEL_LOAN_DUE else "${CHANNEL_LOAN_DUE}_c$channelVersion"

    fun channelIdForKbm(channelVersion: Int): String =
        if (channelVersion <= 0) CHANNEL_KBM_UPCOMING else "${CHANNEL_KBM_UPCOMING}_c$channelVersion"

    fun channelIdForTeam(channelVersion: Int): String =
        if (channelVersion <= 0) CHANNEL_TEAM_ACTIVITY else "${CHANNEL_TEAM_ACTIVITY}_c$channelVersion"

    fun channelIdForMaintenance(channelVersion: Int): String =
        if (channelVersion <= 0) CHANNEL_MAINTENANCE else "${CHANNEL_MAINTENANCE}_c$channelVersion"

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
        val isEn = AppPreferencesRepository.getCachedLanguageStatic(context) == AppLanguage.ENGLISH
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_LOAN_DUE) }
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_KBM_UPCOMING) }

        val version = preferences.channelVersion.coerceAtLeast(0)
        for (oldVersion in 0 until version) {
            runCatching { manager.deleteNotificationChannel(channelIdForLoan(oldVersion)) }
            runCatching { manager.deleteNotificationChannel(channelIdForKbm(oldVersion)) }
            runCatching { manager.deleteNotificationChannel(channelIdForTeam(oldVersion)) }
            runCatching { manager.deleteNotificationChannel(channelIdForMaintenance(oldVersion)) }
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
            if (isEn) "Equipment Loans Reminders" else "Pengingat Peminjaman Alat",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isEn) {
                "Alerts for lab equipment approaching due date or overdue return."
            } else {
                "Notifikasi alat lab yang mendekati jatuh tempo atau terlambat dikembalikan."
            }
            enableLights(true)
            enableVibration(preferences.vibrationEnabled)
            this.vibrationPattern = vibrationPattern
            setSound(soundUri, audioAttributes)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }

        val kbmChannel = NotificationChannel(
            channelIdForKbm(version),
            if (isEn) "Lab Class Schedule Reminders" else "Pengingat Jadwal KBM Lab",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isEn) {
                "Alerts for upcoming fixed lab class schedules starting soon."
            } else {
                "Notifikasi jadwal praktikum KBM tetap yang akan segera dimulai."
            }
            enableLights(true)
            enableVibration(preferences.vibrationEnabled)
            this.vibrationPattern = vibrationPattern
            setSound(soundUri, audioAttributes)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }

        val teamChannel = NotificationChannel(
            channelIdForTeam(version),
            if (isEn) "Laboratory Team Activity" else "Aktivitas Tim Laboratorium",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isEn) {
                "Real-time alerts for asset, schedule, loan, and document updates in your lab room."
            } else {
                "Notifikasi real-time perubahan inventaris, jadwal, peminjaman, & dokumen pada ruang lab Anda."
            }
            enableLights(true)
            enableVibration(preferences.vibrationEnabled)
            this.vibrationPattern = vibrationPattern
            setSound(soundUri, audioAttributes)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }

        val maintenanceChannel = NotificationChannel(
            channelIdForMaintenance(version),
            if (isEn) "Maintenance & Calibration Schedule" else "Jadwal Perawatan & Kalibrasi",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isEn) {
                "Alerts for scheduled preventive maintenance and lab unit calibration."
            } else {
                "Notifikasi jadwal perawatan rutin dan kalibrasi unit perangkat lab."
            }
            enableLights(true)
            enableVibration(preferences.vibrationEnabled)
            this.vibrationPattern = vibrationPattern
            setSound(soundUri, audioAttributes)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }

        manager.createNotificationChannels(listOf(loanChannel, kbmChannel, teamChannel, maintenanceChannel))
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

        val lang = AppPreferencesRepository.getCachedLanguageStatic(context)
        val isEn = lang == AppLanguage.ENGLISH
        val newlySentKeys = mutableListOf<String>()
        val kbmChannel = channelIdForKbm(preferences.channelVersion)
        val loanChannel = channelIdForLoan(preferences.channelVersion)

        val kbmAlertsToPost = summary.kbmAlerts.filterNot { it.dedupeKey in sentKeys }.take(3)
        kbmAlertsToPost.forEach { alert ->
            val labLabel = alert.booking.labName.ifBlank { alert.booking.labId }
            val subj = alert.booking.subjectName.ifBlank { alert.booking.purpose }.ifBlank {
                if (isEn) "Class Schedule" else "Jadwal KBM"
            }
            postNotification(
                context = context,
                channelId = kbmChannel,
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = if (isEn) "Class Starting Soon ($labLabel)" else "KBM Sebentar Lagi ($labLabel)",
                body = "$subj • ${alert.formattedStartCountdown(lang)}",
                publicTitle = if (isEn) "SIMLAB Lab Schedule Reminder" else "Pengingat Jadwal Lab SIMLAB",
                publicBody = if (isEn) {
                    "An upcoming lab class schedule starts soon. Unlock to view details."
                } else {
                    "Ada jadwal praktikum laboratorium yang segera dimulai. Buka kunci untuk detail."
                },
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
                title = if (isEn) "SIMLAB Class Schedule Reminder" else "Pengingat Jadwal KBM SIMLAB",
                body = if (isEn) {
                    "${kbmAlertsToPost.size} upcoming lab schedule(s) need attention."
                } else {
                    "${kbmAlertsToPost.size} jadwal lab terdekat memerlukan perhatian."
                }
            )
        }

        val loanAlertsToPost = summary.loanAlerts.filterNot { it.dedupeKey in sentKeys }.take(3)
        loanAlertsToPost.forEach { alert ->
            val labLabel = alert.loan.labName.ifBlank { alert.loan.labId }
            val title = if (isEn) {
                if (alert.isOverdue) "Overdue Equipment Return ($labLabel)" else "Equipment Return Due ($labLabel)"
            } else {
                val prefix = if (alert.isOverdue) "Terlambat" else "Jatuh Tempo"
                "$prefix Pengembalian Alat ($labLabel)"
            }
            postNotification(
                context = context,
                channelId = loanChannel,
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = title,
                body = "${alert.loan.borrowerName} (${alert.totalItemCount} ${if (isEn) "items" else "item"}) • ${alert.formattedUrgency(lang)}",
                publicTitle = if (isEn) "SIMLAB Equipment Loans Reminder" else "Pengingat Peminjaman Alat SIMLAB",
                publicBody = if (isEn) {
                    "There is an equipment return status that needs checking. Unlock to view details."
                } else {
                    "Ada status pengembalian peralatan lab yang perlu diperiksa. Buka kunci untuk detail."
                },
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
                title = if (isEn) "SIMLAB Equipment Loans Reminder" else "Pengingat Peminjaman Alat SIMLAB",
                body = if (isEn) {
                    "${loanAlertsToPost.size} equipment loan(s) are approaching or past due."
                } else {
                    "${loanAlertsToPost.size} peminjaman alat mendekati atau melewati jatuh tempo."
                }
            )
        }

        val maintChannel = channelIdForMaintenance(preferences.channelVersion)
        val maintAlertsToPost = summary.maintenanceAlerts.filterNot { it.dedupeKey in sentKeys }.take(3)
        maintAlertsToPost.forEach { alert ->
            val labLabel = alert.task.labName.ifBlank { alert.task.labId }
            val title = if (isEn) {
                if (alert.isOverdue) "Overdue Maintenance ($labLabel)" else "Scheduled Maintenance ($labLabel)"
            } else {
                if (alert.isOverdue) "Lewat Jadwal Perawatan ($labLabel)" else "Jadwal Perawatan ($labLabel)"
            }
            postNotification(
                context = context,
                channelId = maintChannel,
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = title,
                body = "${alert.task.title} • ${alert.task.scopeSummaryFor(lang)} • ${alert.formattedUrgency(lang)}",
                publicTitle = if (isEn) "SIMLAB Maintenance Reminder" else "Pengingat Perawatan SIMLAB",
                publicBody = if (isEn) {
                    "There is a scheduled lab unit maintenance task to review."
                } else {
                    "Ada jadwal perawatan unit laboratorium yang perlu ditangani."
                },
                preferences = preferences,
                navigateDestination = NAV_DEST_NOTIFICATIONS,
                entityType = "MAINTENANCE_TASK",
                groupKey = GROUP_MAINTENANCE
            )
            newlySentKeys.add(alert.dedupeKey)
        }
        if (maintAlertsToPost.isNotEmpty()) {
            postGroupSummary(
                context = context,
                channelId = maintChannel,
                summaryId = SUMMARY_ID_MAINTENANCE,
                groupKey = GROUP_MAINTENANCE,
                title = if (isEn) "SIMLAB Maintenance Reminder" else "Pengingat Perawatan SIMLAB",
                body = if (isEn) {
                    "${maintAlertsToPost.size} maintenance task(s) are due or overdue."
                } else {
                    "${maintAlertsToPost.size} tugas perawatan mendekati atau melewati jadwal."
                }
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
        val lang = AppPreferencesRepository.getCachedLanguageStatic(context)
        val labLabel = notification.labName.ifBlank { notification.labId }.ifBlank { "Lab" }
        return dispatchTeamActivityNotification(
            context = context,
            notificationKey = notification.id.ifBlank { "${notification.actorId}_${notification.labId}_${notification.entityId}" },
            actorName = notification.actorName.ifBlank { if (lang == AppLanguage.ENGLISH) "Lab Manager" else "Pengelola Lab" },
            actorRoleLabel = notification.actorRoleLabelFor(lang),
            actionLabel = notification.actionLabelFor(lang),
            entityLabel = notification.entityLabelFor(lang),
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

        val isEn = AppPreferencesRepository.getCachedLanguageStatic(context) == AppLanguage.ENGLISH
        val cleanLab = labLabel.ifBlank { "Lab" }
        val cleanActor = actorName.ifBlank { if (isEn) "Lab Manager" else "Pengelola Lab" }
        val cleanRole = actorRoleLabel.ifBlank { if (isEn) "Staff" else "Staf" }
        val title = "[$actionLabel] $entityLabel • $cleanLab"
        val fallbackSummary = if (isEn) "$actionLabel $entityLabel in $cleanLab" else "$actionLabel $entityLabel di $cleanLab"
        val body = "$cleanActor ($cleanRole): ${summary.ifBlank { fallbackSummary }}"
        val teamChannel = channelIdForTeam(preferences.channelVersion)

        postNotification(
            context = context,
            channelId = teamChannel,
            notificationId = toPositiveNotificationId("team_$notificationKey"),
            title = title,
            body = body,
            publicTitle = if (isEn) "New SIMLAB Activity" else "Aktivitas Baru SIMLAB",
            publicBody = if (isEn) {
                "There is an update on $entityLabel in your lab. Unlock to view details."
            } else {
                "Ada pembaruan $entityLabel pada laboratorium terkait. Buka kunci untuk detail."
            },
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
            title = if (isEn) "Laboratory Team Activity" else "Aktivitas Tim Laboratorium",
            body = if (isEn) "Latest updates in your lab & major." else "Pembaruan terbaru pada lab & jurusan Anda."
        )
        return true
    }

    @SuppressLint("MissingPermission")
    fun dispatchManualDiagnosticNotification(
        context: Context,
        summary: ReminderSummary,
        preferences: ReminderPreferences = ReminderPreferences(),
        lang: AppLanguage = AppLanguage.INDONESIAN
    ): String {
        val isEn = lang == AppLanguage.ENGLISH
        if (!canPostNotifications(context)) {
            return if (isEn) {
                "Notification permission is not enabled. Enable app notification permission on this device."
            } else {
                "Izin notifikasi belum aktif. Aktifkan izin notifikasi aplikasi di perangkat ini."
            }
        }
        ensureNotificationChannels(context, preferences)

        var postedCount = 0
        summary.kbmAlerts.take(2).forEach { alert ->
            val labLabel = alert.booking.labName.ifBlank { alert.booking.labId }
            val subj = alert.booking.subjectName.ifBlank { alert.booking.purpose }.ifBlank {
                if (isEn) "Class Schedule" else "Jadwal KBM"
            }
            postNotification(
                context = context,
                channelId = channelIdForKbm(preferences.channelVersion),
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = if (isEn) "Class Starting Soon ($labLabel)" else "KBM Sebentar Lagi ($labLabel)",
                body = "$subj • ${alert.formattedStartCountdown(lang)}",
                publicTitle = if (isEn) "SIMLAB Lab Schedule Reminder" else "Pengingat Jadwal Lab SIMLAB",
                publicBody = if (isEn) "An upcoming lab class schedule starts soon. Unlock to view details." else "Ada jadwal praktikum laboratorium yang segera dimulai. Buka kunci untuk detail.",
                preferences = preferences,
                navigateDestination = NAV_DEST_NOTIFICATIONS,
                entityType = "LAB_BOOKING",
                groupKey = GROUP_KBM_UPCOMING
            )
            postedCount++
        }

        summary.loanAlerts.take(2).forEach { alert ->
            val labLabel = alert.loan.labName.ifBlank { alert.loan.labId }
            val title = if (isEn) {
                if (alert.isOverdue) "Overdue Equipment Return ($labLabel)" else "Equipment Return Due ($labLabel)"
            } else {
                val prefix = if (alert.isOverdue) "Terlambat" else "Jatuh Tempo"
                "$prefix Pengembalian Alat ($labLabel)"
            }
            postNotification(
                context = context,
                channelId = channelIdForLoan(preferences.channelVersion),
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = title,
                body = "${alert.loan.borrowerName} (${alert.totalItemCount} ${if (isEn) "items" else "item"}) • ${alert.formattedUrgency(lang)}",
                publicTitle = if (isEn) "SIMLAB Equipment Loans Reminder" else "Pengingat Peminjaman Alat SIMLAB",
                publicBody = if (isEn) "There is an equipment return status that needs checking. Unlock to view details." else "Ada status pengembalian peralatan lab yang perlu diperiksa. Buka kunci untuk detail.",
                preferences = preferences,
                navigateDestination = NAV_DEST_NOTIFICATIONS,
                entityType = "EQUIPMENT_LOAN",
                groupKey = GROUP_LOAN_DUE
            )
            postedCount++
        }

        summary.maintenanceAlerts.take(2).forEach { alert ->
            val labLabel = alert.task.labName.ifBlank { alert.task.labId }
            postNotification(
                context = context,
                channelId = channelIdForMaintenance(preferences.channelVersion),
                notificationId = toPositiveNotificationId(alert.dedupeKey),
                title = if (isEn) "Lab Maintenance ($labLabel)" else "Perawatan Lab ($labLabel)",
                body = "${alert.task.title} • ${alert.formattedUrgency(lang)}",
                publicTitle = if (isEn) "SIMLAB Maintenance Reminder" else "Pengingat Perawatan SIMLAB",
                publicBody = if (isEn) "There is a lab unit maintenance task to review." else "Ada jadwal perawatan unit laboratorium yang perlu dicek.",
                preferences = preferences,
                navigateDestination = NAV_DEST_NOTIFICATIONS,
                entityType = "MAINTENANCE_TASK",
                groupKey = GROUP_MAINTENANCE
            )
            postedCount++
        }

        if (postedCount > 0) {
            return if (isEn) {
                "$postedCount reminder notification(s) sent to the system tray."
            } else {
                "$postedCount notifikasi pengingat berhasil dikirim ke panel sistem."
            }
        }

        postNotification(
            context = context,
            channelId = channelIdForKbm(preferences.channelVersion),
            notificationId = NOTIFICATION_ID_TEST,
            title = if (isEn) "SIMLAB: Reminder System Active" else "SIMLAB: Sistem Pengingat Aktif",
            body = if (isEn) "No upcoming classes or due equipment loans right now. Automatic reminders are ready." else "Tidak ada KBM terdekat atau alat jatuh tempo saat ini. Notifikasi siap berjalan otomatis.",
            publicTitle = if (isEn) "SIMLAB: Reminder System Active" else "SIMLAB: Sistem Pengingat Aktif",
            publicBody = if (isEn) "SIMLAB reminder service is active on this device." else "Layanan pengingat SIMLAB aktif di perangkat ini.",
            preferences = preferences,
            navigateDestination = NAV_DEST_NOTIFICATIONS
        )
        return if (isEn) {
            "Test notification sent! No due loan or upcoming class reminders right now."
        } else {
            "Notifikasi uji terkirim! Belum ada pengingat jatuh tempo/KBM aktif saat ini."
        }
    }

    @SuppressLint("MissingPermission")
    fun dispatchTestSoundNotification(
        context: Context,
        preferences: ReminderPreferences,
        lang: AppLanguage = AppLanguage.INDONESIAN
    ): String {
        val isEn = lang == AppLanguage.ENGLISH
        if (!canPostNotifications(context)) {
            return if (isEn) {
                "Notification permission is not enabled. Enable notification permission first."
            } else {
                "Izin notifikasi belum aktif. Aktifkan izin notifikasi terlebih dahulu."
            }
        }
        ensureNotificationChannels(context, preferences)
        val soundDesc = if (preferences.soundEnabled) {
            preferences.soundLabel.ifBlank { if (isEn) "System Default" else "Default Sistem" }
        } else {
            if (isEn) "Silent" else "Senyap"
        }
        val vibDesc = if (preferences.vibrationEnabled) {
            if (isEn) "Vibration On" else "Getar Aktif"
        } else {
            if (isEn) "No Vibration" else "Tanpa Getar"
        }
        postNotification(
            context = context,
            channelId = channelIdForTeam(preferences.channelVersion),
            notificationId = NOTIFICATION_ID_TEST_SOUND,
            title = if (isEn) "SIMLAB Sound & Team Notification Test" else "Uji Suara & Notifikasi Tim SIMLAB",
            body = if (isEn) {
                "Tone: $soundDesc • $vibDesc. Lab team updates will appear with this profile."
            } else {
                "Nada: $soundDesc • $vibDesc. Perubahan tim lab akan muncul dengan profil ini."
            },
            publicTitle = if (isEn) "SIMLAB Test Notification" else "Uji Notifikasi SIMLAB",
            publicBody = if (isEn) "SIMLAB test notification is active with lock screen privacy." else "Notifikasi uji SIMLAB aktif dengan privasi lock screen.",
            preferences = preferences,
            navigateDestination = NAV_DEST_NOTIFICATIONS
        )
        return if (isEn) {
            "Test notification sent ($soundDesc, $vibDesc)."
        } else {
            "Notifikasi uji dikirim ($soundDesc, $vibDesc)."
        }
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
        val isEn = AppPreferencesRepository.getCachedLanguageStatic(context) == AppLanguage.ENGLISH
        val publicSummary = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (isEn) "SIMLAB Notifications" else "Notifikasi SIMLAB")
            .setContentText(
                if (isEn) "Unlock device to view notification summary."
                else "Buka kunci perangkat untuk melihat ringkasan notifikasi."
            )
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
