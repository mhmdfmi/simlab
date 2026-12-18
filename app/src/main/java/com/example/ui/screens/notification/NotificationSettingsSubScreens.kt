package com.example.ui.screens.notification

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.notification.ReminderPreferences
import com.example.domain.booking.QuietHoursPolicy
import com.example.domain.booking.ReminderSummary
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabEqualHeightRow
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.worker.LabReminderNotificationDispatcher
import com.example.ui.screens.settings.SettingsMenuCard

@Composable
fun NotificationSoundSubScreen(
    preferences: ReminderPreferences,
    onToggleTeamActivity: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onSelectCustomSound: (uri: String, label: String) -> Unit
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = SimlabStrings.pick(lang, "Suara, Getar & Nada", "Sound, Vibration & Ringtone"),
            subtitle = SimlabStrings.pick(
                lang,
                "Preferensi alert aktivitas tim dan nada notifikasi",
                "Team activity alert preferences and notification tone"
            ),
            leadingIcon = Icons.AutoMirrored.Filled.VolumeUp
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Aktivitas Tim", "Team Activity"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Pembaruan inventaris, peminjaman & laporan rekan satu lab/jurusan",
                            "Inventory updates, loans & reports from lab/major teammates"
                        ),
                        fontSize = 11.sp,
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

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
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            SimlabStrings.pick(lang, "Suara Notifikasi", "Notification Sound"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            SimlabStrings.pick(
                                lang,
                                "Putar nada peringatan saat notifikasi masuk",
                                "Play alert tone when notifications arrive"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = preferences.soundEnabled,
                    onCheckedChange = onToggleSound,
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_notification_sound")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Vibration, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            SimlabStrings.pick(lang, "Getar Perangkat", "Device Vibration"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            SimlabStrings.pick(
                                lang,
                                "Getar singkat pada pengingat & aktivitas baru",
                                "Short vibration on reminders & new activity"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = preferences.vibrationEnabled,
                    onCheckedChange = onToggleVibration,
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_notification_vibration")
                )
            }

            if (preferences.soundEnabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                SimlabStrings.pick(lang, "Nada Dering Notifikasi", "Notification Ringtone"),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = preferences.soundLabel.ifBlank { SimlabStrings.pick(lang, "Default Sistem", "System Default") },
                                fontSize = 13.sp,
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
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_reset_notification_sound")
                            ) {
                                Text(SimlabStrings.pick(lang, "Reset", "Reset"), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_pick_notification_sound")
                        ) {
                            Text(SimlabStrings.pick(lang, "Ubah Nada", "Change Tone"), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = primary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationScheduleSubScreen(
    preferences: ReminderPreferences,
    onToggleLoan: (Boolean) -> Unit,
    onToggleKbm: (Boolean) -> Unit,
    onSelectLeadMinutes: (Int) -> Unit,
    onToggleMaintenance: (Boolean) -> Unit = {},
    onToggleDamageReport: (Boolean) -> Unit = {},
    onToggleConsumableStock: (Boolean) -> Unit = {}
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = SimlabStrings.pick(lang, "Jadwal Pengingat", "Reminder Schedules"),
            subtitle = SimlabStrings.pick(
                lang,
                "Atur pengingat jatuh tempo pinjaman, KBM, & perawatan lab",
                "Configure loan due dates, class, & lab maintenance reminders"
            ),
            leadingIcon = Icons.Default.Schedule
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Pengingat Jatuh Tempo Peminjaman Alat", "Equipment Loan Due Reminders"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Peringatan saat batas waktu pengembalian alat mendekat atau lewat",
                            "Alert when equipment return deadlines are approaching or overdue"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.loanReminderEnabled,
                    onCheckedChange = onToggleLoan,
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_reminders_loan")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Pengingat Jadwal KBM Tetap", "Fixed Class Schedule Reminders"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Notifikasi sebelum jam pelajaran praktik ruang lab dimulai",
                            "Notification before lab room practical class sessions begin"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.kbmReminderEnabled,
                    onCheckedChange = onToggleKbm,
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_reminders_kbm")
                )
            }

            if (preferences.kbmReminderEnabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                Text(
                    text = SimlabStrings.pick(lang, "Waktu Pengingat Sebelum KBM Dimulai:", "Lead Time Before Class Starts:"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45).forEach { minutes ->
                        FilterChip(
                            selected = preferences.kbmLeadMinutes == minutes,
                            onClick = { onSelectLeadMinutes(minutes) },
                            label = {
                                Text(
                                    SimlabStrings.pick(lang, "$minutes Menit", "$minutes Mins"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = primary,
                                selectedLabelColor = onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 40.dp).testTag("chip_kbm_lead_$minutes")
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Pengingat Jadwal Perawatan", "Maintenance Schedule Reminders"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Notifikasi saat jadwal perawatan PC / ruang lab H-3 atau lewat tenggat",
                            "Notification when PC / lab room maintenance is due within 3 days or overdue"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.maintenanceReminderEnabled,
                    onCheckedChange = onToggleMaintenance,
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_reminders_maintenance")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Laporan Kerusakan Baru", "New Damage Reports"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Pemberitahuan ketika ada laporan kerusakan aset lab yang masuk atau diperbarui",
                            "Alerts when new lab asset damage reports are submitted or updated"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.damageReportReminderEnabled,
                    onCheckedChange = onToggleDamageReport,
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_reminders_damage")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Peringatan Stok Minimum BHP", "Low Consumable Stock Alerts"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Notifikasi saat bahan habis pakai mendekati atau berada di bawah batas minimum",
                            "Notifications when lab consumables reach or fall below minimum threshold"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.consumableStockReminderEnabled,
                    onCheckedChange = onToggleConsumableStock,
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_reminders_consumable")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationDiagnosticsSubScreen(
    userProfile: UserProfile?,
    preferences: ReminderPreferences,
    reminderSummary: ReminderSummary,
    pushConfig: PushDispatcherConfig,
    onRunReminderCheckNow: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    if (userProfile?.isPermanentCreatorWeb != true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = SimlabStrings.pick(
                    lang,
                    "Akses ditolak. Menu diagnosa & uji notifikasi hanya tersedia untuk Creator Web Permanen.",
                    "Access denied. Diagnostics & notification tests are only available to Permanent Web Creators."
                ),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
        return
    }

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
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = SimlabStrings.pick(lang, "Diagnosa & Push Server", "Diagnostics & Push Server"),
            subtitle = SimlabStrings.pick(
                lang,
                "Alat uji notifikasi & sinkronisasi FCM khusus Creator Web",
                "Notification test & FCM topic sync tools for Web Creator"
            ),
            leadingIcon = Icons.Default.CloudQueue,
            trailingContent = {
                SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = SimlabStrings.pick(lang, "Uji Notifikasi Lokal & Pengingat", "Test Local Notifications & Reminders"),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedButton(
                onClick = {
                    val msg = LabReminderNotificationDispatcher.dispatchTestSoundNotification(
                        context = context,
                        preferences = preferences,
                        lang = lang
                    )
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_test_sound_notification")
            ) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    SimlabStrings.pick(lang, "Uji Suara & Notifikasi Tim", "Test Sound & Team Notification"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primary
                )
            }

            OutlinedButton(
                onClick = {
                    onRunReminderCheckNow()
                    val statusMsg = LabReminderNotificationDispatcher.dispatchManualDiagnosticNotification(
                        context = context,
                        summary = reminderSummary,
                        preferences = preferences,
                        lang = lang
                    )
                    Toast.makeText(context, statusMsg, Toast.LENGTH_LONG).show()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_test_reminder_now")
            ) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    SimlabStrings.pick(lang, "Uji & Cek Pengingat Sekarang", "Test & Check Reminders Now"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primary
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = SimlabStrings.pick(lang, "Status Saluran FCM & Push Server", "FCM Topics & Push Server Status"),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                val preview = preferences.subscribedFcmTopics.sorted().take(5).joinToString(", ")
                val suffix = if (preferences.subscribedFcmTopics.size > 5) {
                    SimlabStrings.pick(
                        lang,
                        " (+${preferences.subscribedFcmTopics.size - 5} lainnya)",
                        " (+${preferences.subscribedFcmTopics.size - 5} more)"
                    )
                } else {
                    ""
                }
                Text(
                    text = SimlabStrings.pick(lang, "Saluran terdaftar: $preview$suffix", "Subscribed topics: $preview$suffix"),
                    fontSize = 11.sp,
                    color = primary
                )
            }

            if (preferences.lastFcmSyncError.isNotBlank()) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Sinkronisasi terakhir bermasalah: ${preferences.lastFcmSyncError}",
                        "Last sync error: ${SimlabStrings.localizeMessage(preferences.lastFcmSyncError, lang)}"
                    ),
                    fontSize = 11.sp,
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
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    ReminderSyncCoordinator.scheduleFcmTopicSync(context, expedited = true)
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Sinkronisasi ulang saluran FCM dijadwalkan.",
                            "FCM topic resync scheduled."
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_resync_fcm_topics")
            ) {
                Icon(Icons.Default.CloudQueue, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    SimlabStrings.pick(lang, "Sinkronkan Ulang FCM", "Resync FCM"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

