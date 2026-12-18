package com.example.ui.components.notification

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.provider.Settings
import androidx.core.content.IntentCompat
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.notification.ReminderPreferences
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationSettingsCard(
    preferences: ReminderPreferences,
    hasNotificationPermission: Boolean,
    pushConfig: PushDispatcherConfig = PushDispatcherConfig(),
    showCreatorDiagnostics: Boolean = true,
    onRequestNotificationPermission: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleTeamActivity: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onSelectCustomSound: (uri: String, label: String) -> Unit,
    onToggleLoan: (Boolean) -> Unit,
    onToggleKbm: (Boolean) -> Unit,
    onSelectLeadMinutes: (Int) -> Unit,
    onTestSoundNotification: () -> Unit,
    onTestReminderNow: () -> Unit,
    onSyncFcmNow: () -> Unit = {},
    onToggleMaintenance: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val data = result.data ?: return@rememberLauncherForActivityResult
        val pickedUri = IntentCompat.getParcelableExtra(
            data,
            RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
            Uri::class.java
        )
        if (pickedUri == null) {
            onSelectCustomSound("", SimlabStrings.pick(lang, "Default Sistem", "System Default"))
        } else {
            val title = runCatching {
                RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context)
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: SimlabStrings.pick(lang, "Nada Sistem", "System Tone")
            onSelectCustomSound(pickedUri.toString(), title)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(12.dp)
            .testTag("card_reminder_preferences")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Notifikasi & Pengingat", "Notifications & Reminders"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Switch(
                    checked = preferences.remindersEnabled,
                    onCheckedChange = onToggleMaster,
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_reminders_master")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SimlabStatusBadge(
                    text = if (hasNotificationPermission) {
                        SimlabStrings.pick(lang, "Izin Notifikasi: Aktif", "Notification Permission: Granted")
                    } else {
                        SimlabStrings.pick(lang, "Izin Notifikasi: Tidak Aktif", "Notification Permission: Off")
                    },
                    variant = if (hasNotificationPermission) BadgeVariant.SUCCESS else BadgeVariant.WARNING
                )
                if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    TextButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.testTag("btn_request_notification_perm")
                    ) {
                        Text(
                            SimlabStrings.pick(lang, "Aktifkan Izin", "Enable Permission"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary
                        )
                    }
                }
            }

            if (preferences.remindersEnabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = SimlabStrings.pick(lang, "Aktivitas Tim", "Team Activity"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Pembaruan data rekan satu Ruang Lab/jurusan",
                                "Updates from teammates in your Lab Room/major"
                            ),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.teamActivityEnabled,
                        onCheckedChange = onToggleTeamActivity,
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_team_notifications")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (preferences.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            SimlabStrings.pick(lang, "Suara Notifikasi", "Notification Sound"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Switch(
                        checked = preferences.soundEnabled,
                        onCheckedChange = onToggleSound,
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_notification_sound")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Vibration,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            SimlabStrings.pick(lang, "Getar Perangkat", "Device Vibration"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Switch(
                        checked = preferences.vibrationEnabled,
                        onCheckedChange = onToggleVibration,
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_notification_vibration")
                    )
                }

                if (preferences.soundEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    SimlabStrings.pick(lang, "Nada Dering Notifikasi", "Notification Ringtone"),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = preferences.soundLabel.ifBlank { SimlabStrings.pick(lang, "Default Sistem", "System Default") },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("text_selected_sound_label")
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (preferences.soundUri.isNotBlank()) {
                                TextButton(
                                    onClick = { onSelectCustomSound("", SimlabStrings.pick(lang, "Default Sistem", "System Default")) },
                                    modifier = Modifier.testTag("btn_reset_notification_sound")
                                ) {
                                    Text(SimlabStrings.pick(lang, "Reset", "Reset"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            TextButton(
                                onClick = {
                                    val existingUri = preferences.soundUri.takeIf { it.isNotBlank() }?.let {
                                        runCatching { Uri.parse(it) }.getOrNull()
                                    } ?: runCatching {
                                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                                    }.getOrNull()
                                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                        putExtra(
                                            RingtoneManager.EXTRA_RINGTONE_TITLE,
                                            SimlabStrings.pick(lang, "Pilih Nada Notifikasi SIMLAB", "Choose SIMLAB Notification Tone")
                                        )
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                                    }
                                    ringtonePickerLauncher.launch(intent)
                                },
                                modifier = Modifier.testTag("btn_pick_notification_sound")
                            ) {
                                Text(SimlabStrings.pick(lang, "Ubah Nada", "Change Tone"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primary)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        SimlabStrings.pick(lang, "Pengingat Jatuh Tempo Peminjaman Alat", "Equipment Loan Due Reminders"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = preferences.loanReminderEnabled,
                        onCheckedChange = onToggleLoan,
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_reminders_loan")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        SimlabStrings.pick(lang, "Pengingat Jadwal KBM Tetap", "Fixed Class Schedule Reminders"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = preferences.kbmReminderEnabled,
                        onCheckedChange = onToggleKbm,
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_reminders_kbm")
                    )
                }

                if (preferences.kbmReminderEnabled) {
                    Text(
                        SimlabStrings.pick(lang, "Waktu Pengingat Sebelum KBM Dimulai:", "Lead Time Before Class Starts:"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 45).forEach { minutes ->
                            FilterChip(
                                selected = preferences.kbmLeadMinutes == minutes,
                                onClick = { onSelectLeadMinutes(minutes) },
                                label = {
                                    Text(
                                        SimlabStrings.pick(lang, "$minutes Menit", "$minutes Mins"),
                                        fontSize = 11.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = primary, selectedLabelColor = onPrimary)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        SimlabStrings.pick(lang, "Pengingat Jadwal Perawatan", "Maintenance Schedule Reminders"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = preferences.maintenanceReminderEnabled,
                        onCheckedChange = onToggleMaintenance,
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_reminders_maintenance")
                    )
                }

                if (showCreatorDiagnostics) {
                    OutlinedButton(
                        onClick = onTestSoundNotification,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("btn_test_sound_notification")
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            SimlabStrings.pick(lang, "Uji Suara & Notifikasi Tim", "Test Sound & Team Notification"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primary
                        )
                    }

                    OutlinedButton(
                        onClick = onTestReminderNow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("btn_test_reminder_now")
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            SimlabStrings.pick(lang, "Uji & Cek Pengingat Sekarang", "Test & Check Reminders Now"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primary
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                val topicCount = preferences.subscribedFcmTopics.size
                val syncVariant = when {
                    preferences.fcmSyncPending -> BadgeVariant.WARNING
                    topicCount > 0 -> BadgeVariant.SUCCESS
                    else -> BadgeVariant.INFO
                }
                val syncLabel = when {
                    preferences.fcmSyncPending -> SimlabStrings.pick(lang, "Push FCM: Menunggu Koneksi", "FCM Push: Waiting for Network")
                    topicCount > 0 -> SimlabStrings.pick(lang, "Push FCM: Aktif ($topicCount saluran)", "FCM Push: Active ($topicCount topics)")
                    else -> SimlabStrings.pick(lang, "Push FCM: Belum Tersinkron", "FCM Push: Not Synced")
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showCreatorDiagnostics) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SimlabStatusBadge(text = syncLabel, variant = syncVariant)
                            SimlabStatusBadge(
                                text = if (pushConfig.isConfigured) {
                                    SimlabStrings.pick(lang, "Server Push Vercel: Aktif", "Vercel Push Server: Active")
                                } else {
                                    SimlabStrings.pick(lang, "Server Push Vercel: Belum Diatur", "Vercel Push Server: Not Configured")
                                },
                                variant = if (pushConfig.isConfigured) BadgeVariant.SUCCESS else BadgeVariant.WARNING
                            )
                        }
                        if (preferences.subscribedFcmTopics.isNotEmpty()) {
                            val preview = preferences.subscribedFcmTopics.sorted().take(3).joinToString(", ")
                            val suffix = if (preferences.subscribedFcmTopics.size > 3) {
                                SimlabStrings.pick(
                                    lang,
                                    " (+${preferences.subscribedFcmTopics.size - 3} lainnya)",
                                    " (+${preferences.subscribedFcmTopics.size - 3} more)"
                                )
                            } else {
                                ""
                            }
                            Text(
                                text = SimlabStrings.pick(lang, "Saluran: $preview$suffix", "Topics: $preview$suffix"),
                                fontSize = 10.sp,
                                color = primary
                            )
                        }
                        if (preferences.lastFcmSyncError.isNotBlank()) {
                            Text(
                                text = SimlabStrings.pick(
                                    lang,
                                    "Sinkronisasi: ${preferences.lastFcmSyncError}",
                                    "Sync: ${SimlabStrings.localizeMessage(preferences.lastFcmSyncError, lang)}"
                                ),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (!preferences.lastPushDispatchOk && preferences.lastPushDispatchDetail.isNotBlank()) {
                            Text(
                                text = SimlabStrings.pick(
                                    lang,
                                    "Push terakhir: ${preferences.lastPushDispatchDetail}",
                                    "Last push: ${SimlabStrings.localizeMessage(preferences.lastPushDispatchDetail, lang)}"
                                ),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Atur baterai ke Tanpa Pembatasan agar notifikasi lancar.",
                            "Set battery usage to Unrestricted for reliable notifications."
                        ),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        if (showCreatorDiagnostics) {
                            TextButton(
                                onClick = onSyncFcmNow,
                                modifier = Modifier.testTag("btn_resync_fcm_topics")
                            ) {
                                Text(
                                    SimlabStrings.pick(lang, "Sinkronkan Ulang FCM", "Resync FCM"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primary
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                val intent = Intent().apply {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    } else {
                                        action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.testTag("btn_open_os_notification_settings")
                        ) {
                            Text(
                                SimlabStrings.pick(lang, "Pengaturan OS", "OS Settings"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primary
                            )
                        }
                        TextButton(
                            onClick = {
                                val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                val launched = runCatching { context.startActivity(batteryIntent) }.isSuccess
                                if (!launched) {
                                    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(fallbackIntent) }
                                }
                            },
                            modifier = Modifier.testTag("btn_open_battery_settings")
                        ) {
                            Text(
                                SimlabStrings.pick(lang, "Pengaturan Baterai", "Battery Settings"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primary
                            )
                        }
                    }
                }
            }
        }
    }
}
