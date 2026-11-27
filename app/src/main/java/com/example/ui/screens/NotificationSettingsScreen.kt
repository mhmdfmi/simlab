package com.example.ui.screens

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
import com.example.data.model.UserProfile
import com.example.data.repository.PushDispatcherConfig
import com.example.data.repository.ReminderPreferences
import com.example.domain.ReminderSummary
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.localizedText
import com.example.worker.LabReminderNotificationDispatcher

private fun openOsNotificationSettings(context: Context) {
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
}

private fun openBatteryOptimizationSettings(context: Context) {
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
}

@Composable
fun NotificationSettingsHubScreen(
    userProfile: UserProfile?,
    preferences: ReminderPreferences,
    pushConfig: PushDispatcherConfig,
    onToggleMaster: (Boolean) -> Unit,
    onOpenSoundSubMenu: () -> Unit,
    onOpenRemindersSubMenu: () -> Unit,
    onOpenDiagnosticsSubMenu: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val isCreator = userProfile?.isPermanentCreatorWeb == true

    var hasNotificationPermission by remember(context) {
        mutableStateOf(LabReminderNotificationDispatcher.canPostNotifications(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = LabReminderNotificationDispatcher.canPostNotifications(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted && LabReminderNotificationDispatcher.canPostNotifications(context)
        if (granted) {
            onToggleMaster(true)
            Toast.makeText(context, "Izin notifikasi diaktifkan", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                context,
                "Izin notifikasi ditolak; pengingat hanya tampil di Dashboard.",
                Toast.LENGTH_LONG
            ).show()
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
            title = localizedText("Pengaturan Notifikasi", "Notification Settings"),
            subtitle = localizedText(
                "Kelola suara, pengingat otomatis, & izin perangkat",
                "Manage sounds, automatic reminders, & OS permissions"
            ),
            leadingIcon = Icons.Default.Notifications
        )

        // Master Toggle & Permission Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp)
                .testTag("card_notification_master"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = localizedText("Notifikasi & Pengingat", "Notifications & Reminders"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (preferences.remindersEnabled) {
                                localizedText("Semua pengingat & aktivitas tim aktif", "Reminders & team updates active")
                            } else {
                                localizedText("Notifikasi dinonaktifkan sementara", "Notifications paused")
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = preferences.remindersEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                hasNotificationPermission = LabReminderNotificationDispatcher.canPostNotifications(context)
                                onToggleMaster(true)
                            }
                        } else {
                            onToggleMaster(enabled)
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_reminders_master")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SimlabStatusBadge(
                    text = if (hasNotificationPermission) "Izin Notifikasi OS: Aktif" else "Izin Notifikasi OS: Tidak Aktif",
                    variant = if (hasNotificationPermission) BadgeVariant.SUCCESS else BadgeVariant.WARNING
                )
                if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    TextButton(
                        onClick = {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_request_notification_perm")
                    ) {
                        Text("Aktifkan Izin", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = primary)
                    }
                }
            }
        }

        // Sub-menu Section
        Text(
            text = localizedText("Sub-Menu Notifikasi", "Notification Categories"),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        SettingsMenuCard(
            title = localizedText("Suara, Getar & Nada", "Sound, Vibration & Ringtone"),
            subtitle = buildString {
                append(if (preferences.soundEnabled) "Suara aktif" else "Hening")
                append(" • ")
                append(if (preferences.vibrationEnabled) "Getar aktif" else "Tanpa getar")
                append(" • ")
                append(preferences.soundLabel.ifBlank { "Default Sistem" })
            },
            badgeText = if (preferences.teamActivityEnabled) "Tim Aktif" else "Tim Off",
            icon = Icons.AutoMirrored.Filled.VolumeUp,
            accentColor = primary,
            testTag = "btn_notif_sub_sound",
            onClick = onOpenSoundSubMenu
        )

        SettingsMenuCard(
            title = localizedText("Jadwal Pengingat", "Reminder Schedules"),
            subtitle = buildString {
                append(if (preferences.loanReminderEnabled) "Pinjam alat aktif" else "Pinjam alat nonaktif")
                append(" • ")
                append(if (preferences.kbmReminderEnabled) "KBM ${preferences.kbmLeadMinutes} mnt sebelum mulai" else "KBM nonaktif")
            },
            badgeText = if (preferences.loanReminderEnabled || preferences.kbmReminderEnabled) "Aktif" else "Nonaktif",
            icon = Icons.Default.Schedule,
            accentColor = Color(0xFF0284C7),
            testTag = "btn_notif_sub_reminders",
            onClick = onOpenRemindersSubMenu
        )

        // Diagnostics & Push Server strictly visible ONLY for Permanent Creator Web
        if (isCreator) {
            SettingsMenuCard(
                title = localizedText("Diagnosa & Push Server", "Diagnostics & Push Server"),
                subtitle = localizedText(
                    "Uji suara, cek pengingat, status FCM & sinkronisasi saluran",
                    "Test sound, check reminders, FCM status & topic sync"
                ),
                badgeText = "Creator Web",
                icon = Icons.Default.CloudQueue,
                accentColor = Color(0xFF7C3AED),
                testTag = "btn_notif_sub_diagnostics",
                onClick = onOpenDiagnosticsSubMenu
            )
        }

        // Dedicated Device System Settings Section (2 separate aligned controls for all users)
        Text(
            text = localizedText("Pengaturan Sistem Perangkat", "Device System Settings"),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sideBySide = maxWidth >= 560.dp
            if (sideBySide) {
                SimlabEqualHeightRow(horizontalSpacing = 10.dp) {
                    DeviceSettingActionCard(
                        title = "Pengaturan Notifikasi OS",
                        subtitle = "Atur saluran & prioritas notifikasi sistem Android",
                        icon = Icons.Default.PhoneAndroid,
                        accentColor = primary,
                        testTag = "btn_open_os_notification_settings",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { openOsNotificationSettings(context) }
                    )
                    DeviceSettingActionCard(
                        title = "Pengaturan Baterai",
                        subtitle = "Pilih Tanpa Pembatasan agar pengingat tepat waktu",
                        icon = Icons.Default.BatteryChargingFull,
                        accentColor = Color(0xFFD97706),
                        testTag = "btn_open_battery_settings",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { openBatteryOptimizationSettings(context) }
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DeviceSettingActionCard(
                        title = "Pengaturan Notifikasi OS",
                        subtitle = "Atur saluran & prioritas notifikasi sistem Android",
                        icon = Icons.Default.PhoneAndroid,
                        accentColor = primary,
                        testTag = "btn_open_os_notification_settings",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { openOsNotificationSettings(context) }
                    )
                    DeviceSettingActionCard(
                        title = "Pengaturan Baterai",
                        subtitle = "Pilih Tanpa Pembatasan agar pengingat tepat waktu",
                        icon = Icons.Default.BatteryChargingFull,
                        accentColor = Color(0xFFD97706),
                        testTag = "btn_open_battery_settings",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { openBatteryOptimizationSettings(context) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun DeviceSettingActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(22.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Buka $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun NotificationSoundSubScreen(
    preferences: ReminderPreferences,
    onToggleTeamActivity: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onSelectCustomSound: (uri: String, label: String) -> Unit
) {
    val context = LocalContext.current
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
            onSelectCustomSound("", "Default Sistem")
        } else {
            val title = runCatching {
                RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context)
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Nada Sistem"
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
            title = "Suara, Getar & Nada",
            subtitle = "Preferensi alert aktivitas tim dan nada notifikasi",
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
                        text = "Aktivitas Tim",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Pembaruan inventaris, peminjaman & laporan rekan satu lab/jurusan",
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
                        Text("Suara Notifikasi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text("Putar nada peringatan saat notifikasi masuk", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Text("Getar Perangkat", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text("Getar singkat pada pengingat & aktivitas baru", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            Text("Nada Dering Notifikasi", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = preferences.soundLabel.ifBlank { "Default Sistem" },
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
                                onClick = { onSelectCustomSound("", "Default Sistem") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_reset_notification_sound")
                            ) {
                                Text("Reset", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Pilih Nada Notifikasi SIMLAB")
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                                }
                                ringtonePickerLauncher.launch(intent)
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_pick_notification_sound")
                        ) {
                            Text("Ubah Nada", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = primary)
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
    onSelectLeadMinutes: (Int) -> Unit
) {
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
            title = "Jadwal Pengingat",
            subtitle = "Atur pengingat jatuh tempo pinjaman alat & KBM lab",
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
                        text = "Pengingat Jatuh Tempo Pinjam Alat",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Peringatan saat batas waktu pengembalian alat mendekat atau lewat",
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
                        text = "Pengingat Jadwal KBM Tetap",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Notifikasi sebelum jam pelajaran praktik laboratorium dimulai",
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
                    text = "Waktu Pengingat Sebelum KBM Dimulai:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45).forEach { minutes ->
                        FilterChip(
                            selected = preferences.kbmLeadMinutes == minutes,
                            onClick = { onSelectLeadMinutes(minutes) },
                            label = { Text("$minutes Menit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = primary,
                                selectedLabelColor = onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 40.dp).testTag("chip_kbm_lead_$minutes")
                        )
                    }
                }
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
                text = "Akses ditolak. Menu diagnosa & uji notifikasi hanya tersedia untuk Creator Web Permanen.",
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
        preferences.fcmSyncPending -> "Push FCM: Menunggu Koneksi"
        topicCount > 0 -> "Push FCM: Aktif ($topicCount saluran)"
        else -> "Push FCM: Belum Tersinkron"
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
            title = "Diagnosa & Push Server",
            subtitle = "Alat uji notifikasi & sinkronisasi FCM khusus Creator Web",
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
                text = "Uji Notifikasi Lokal & Pengingat",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedButton(
                onClick = {
                    val msg = LabReminderNotificationDispatcher.dispatchTestSoundNotification(
                        context = context,
                        preferences = preferences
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
                Text("Uji Suara & Notifikasi Tim", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = primary)
            }

            OutlinedButton(
                onClick = {
                    onRunReminderCheckNow()
                    val statusMsg = LabReminderNotificationDispatcher.dispatchManualDiagnosticNotification(
                        context = context,
                        summary = reminderSummary,
                        preferences = preferences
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
                Text("Uji & Cek Pengingat Sekarang", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = primary)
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
                text = "Status Saluran FCM & Push Server",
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
                    text = if (pushConfig.isConfigured) "Server Push Vercel: Aktif" else "Server Push Vercel: Belum Diatur",
                    variant = if (pushConfig.isConfigured) BadgeVariant.SUCCESS else BadgeVariant.WARNING
                )
            }

            if (preferences.subscribedFcmTopics.isNotEmpty()) {
                val preview = preferences.subscribedFcmTopics.sorted().take(5).joinToString(", ")
                val suffix = if (preferences.subscribedFcmTopics.size > 5) {
                    " (+${preferences.subscribedFcmTopics.size - 5} lainnya)"
                } else {
                    ""
                }
                Text(
                    text = "Saluran terdaftar: $preview$suffix",
                    fontSize = 11.sp,
                    color = primary
                )
            }

            if (preferences.lastFcmSyncError.isNotBlank()) {
                Text(
                    text = "Sinkronisasi terakhir bermasalah: ${preferences.lastFcmSyncError}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (!preferences.lastPushDispatchOk && preferences.lastPushDispatchDetail.isNotBlank()) {
                Text(
                    text = "Push terakhir: ${preferences.lastPushDispatchDetail}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    ReminderSyncCoordinator.scheduleFcmTopicSync(context, expedited = true)
                    Toast.makeText(context, "Sinkronisasi ulang saluran FCM dijadwalkan.", Toast.LENGTH_SHORT).show()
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
                Text("Sinkronkan Ulang FCM", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
