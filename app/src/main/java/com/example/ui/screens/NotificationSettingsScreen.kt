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
import com.example.data.model.UserProfile
import com.example.data.repository.PushDispatcherConfig
import com.example.data.repository.ReminderPreferences
import com.example.domain.QuietHoursPolicy
import com.example.domain.ReminderSummary
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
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
    onOpenQuietHoursSubMenu: () -> Unit = {},
    onOpenDiagnosticsSubMenu: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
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
            Toast.makeText(
                context,
                SimlabStrings.pick(lang, "Izin notifikasi diaktifkan", "Notification permission enabled"),
                Toast.LENGTH_SHORT
            ).show()
        } else {
            Toast.makeText(
                context,
                SimlabStrings.pick(
                    lang,
                    "Izin notifikasi ditolak; pengingat hanya tampil di Dashboard.",
                    "Notification permission denied; reminders will only appear on the Dashboard."
                ),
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
                    text = if (hasNotificationPermission) {
                        SimlabStrings.pick(lang, "Izin Notifikasi OS: Aktif", "OS Notification Permission: Granted")
                    } else {
                        SimlabStrings.pick(lang, "Izin Notifikasi OS: Tidak Aktif", "OS Notification Permission: Denied")
                    },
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
                        Text(
                            SimlabStrings.pick(lang, "Aktifkan Izin", "Grant Permission"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary
                        )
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
                append(
                    if (preferences.soundEnabled) {
                        SimlabStrings.pick(lang, "Suara aktif", "Sound on")
                    } else {
                        SimlabStrings.pick(lang, "Hening", "Muted")
                    }
                )
                append(" • ")
                append(
                    if (preferences.vibrationEnabled) {
                        SimlabStrings.pick(lang, "Getar aktif", "Vibrate on")
                    } else {
                        SimlabStrings.pick(lang, "Tanpa getar", "No vibrate")
                    }
                )
                append(" • ")
                append(preferences.soundLabel.ifBlank { SimlabStrings.pick(lang, "Default Sistem", "System Default") })
            },
            badgeText = if (preferences.teamActivityEnabled) {
                SimlabStrings.pick(lang, "Tim Aktif", "Team On")
            } else {
                SimlabStrings.pick(lang, "Tim Nonaktif", "Team Off")
            },
            icon = Icons.AutoMirrored.Filled.VolumeUp,
            accentColor = primary,
            testTag = "btn_notif_sub_sound",
            onClick = onOpenSoundSubMenu
        )

        SettingsMenuCard(
            title = localizedText("Jadwal & Filter Kategori", "Reminder & Category Filters"),
            subtitle = buildString {
                append(
                    if (preferences.loanReminderEnabled) {
                        SimlabStrings.pick(lang, "Peminjaman aktif", "Loans on")
                    } else {
                        SimlabStrings.pick(lang, "Peminjaman nonaktif", "Loans off")
                    }
                )
                append(" • ")
                append(
                    if (preferences.kbmReminderEnabled) {
                        SimlabStrings.pick(
                            lang,
                            "KBM ${preferences.kbmLeadMinutes}m",
                            "Class ${preferences.kbmLeadMinutes}m"
                        )
                    } else {
                        SimlabStrings.pick(lang, "KBM off", "Class off")
                    }
                )
                append(" • ")
                append(
                    SimlabStrings.pick(
                        lang,
                        "Kerusakan & BHP",
                        "Damage & Stock"
                    )
                )
            },
            badgeText = if (
                preferences.loanReminderEnabled ||
                preferences.kbmReminderEnabled ||
                preferences.maintenanceReminderEnabled ||
                preferences.damageReportReminderEnabled ||
                preferences.consumableStockReminderEnabled
            ) {
                SimlabStrings.pick(lang, "Aktif", "Active")
            } else {
                SimlabStrings.pick(lang, "Nonaktif", "Off")
            },
            icon = Icons.Default.Schedule,
            accentColor = Color(0xFF0284C7),
            testTag = "btn_notif_sub_reminders",
            onClick = onOpenRemindersSubMenu
        )

        val quietRangeLabel = "${QuietHoursPolicy.formatMinutes(preferences.quietStartMinutes)}–${QuietHoursPolicy.formatMinutes(preferences.quietEndMinutes)}"
        SettingsMenuCard(
            title = localizedText("Jam Tenang & Hari Libur", "Quiet Hours & Holidays"),
            subtitle = if (preferences.quietHoursEnabled) {
                SimlabStrings.pick(
                    lang,
                    "Jadwal malam $quietRangeLabel • Libur lab disenyapkan",
                    "Nightly $quietRangeLabel • Lab holidays silenced"
                )
            } else {
                SimlabStrings.pick(
                    lang,
                    "Atur rentang jam hening malam & hari libur lab",
                    "Configure nightly quiet schedule & lab holidays"
                )
            },
            badgeText = if (preferences.quietHoursEnabled) {
                SimlabStrings.pick(lang, "Aktif", "Active")
            } else {
                SimlabStrings.pick(lang, "Nonaktif", "Off")
            },
            icon = Icons.Default.NotificationsPaused,
            accentColor = Color(0xFF6D28D9),
            testTag = "btn_notif_sub_quiet_hours",
            onClick = onOpenQuietHoursSubMenu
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
                        title = SimlabStrings.pick(lang, "Pengaturan Notifikasi OS", "OS Notification Settings"),
                        subtitle = SimlabStrings.pick(
                            lang,
                            "Atur saluran & prioritas notifikasi sistem Android",
                            "Configure Android system notification channels & priority"
                        ),
                        icon = Icons.Default.PhoneAndroid,
                        accentColor = primary,
                        testTag = "btn_open_os_notification_settings",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { openOsNotificationSettings(context) }
                    )
                    DeviceSettingActionCard(
                        title = SimlabStrings.pick(lang, "Pengaturan Baterai", "Battery Settings"),
                        subtitle = SimlabStrings.pick(
                            lang,
                            "Pilih Tanpa Pembatasan agar pengingat tepat waktu",
                            "Select Unrestricted for timely background reminders"
                        ),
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
                        title = SimlabStrings.pick(lang, "Pengaturan Notifikasi OS", "OS Notification Settings"),
                        subtitle = SimlabStrings.pick(
                            lang,
                            "Atur saluran & prioritas notifikasi sistem Android",
                            "Configure Android system notification channels & priority"
                        ),
                        icon = Icons.Default.PhoneAndroid,
                        accentColor = primary,
                        testTag = "btn_open_os_notification_settings",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { openOsNotificationSettings(context) }
                    )
                    DeviceSettingActionCard(
                        title = SimlabStrings.pick(lang, "Pengaturan Baterai", "Battery Settings"),
                        subtitle = SimlabStrings.pick(
                            lang,
                            "Pilih Tanpa Pembatasan agar pengingat tepat waktu",
                            "Select Unrestricted for timely background reminders"
                        ),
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
            contentDescription = localizedText("Buka $title", "Open $title"),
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
