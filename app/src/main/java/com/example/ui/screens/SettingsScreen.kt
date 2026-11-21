package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.ReminderPreferences
import com.example.domain.ReminderSummary
import com.example.ui.components.BadgeVariant
import com.example.ui.components.LogoutConfirmDialog
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.worker.LabReminderNotificationDispatcher
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    authRepository: AuthRepository,
    auditRepository: AuditRepository,
    onOpenProfile: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onSignOutComplete: () -> Unit,
    reminderPreferences: ReminderPreferences = ReminderPreferences(),
    reminderSummary: ReminderSummary = ReminderSummary(),
    onToggleReminders: (Boolean) -> Unit = {},
    onToggleLoanReminder: (Boolean) -> Unit = {},
    onToggleKbmReminder: (Boolean) -> Unit = {},
    onChangeKbmLeadMinutes: (Int) -> Unit = {},
    onRunReminderCheckNow: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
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
            onToggleReminders(true)
            Toast.makeText(context, "Izin notifikasi diaktifkan", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Izin notifikasi ditolak; pengingat hanya tampil di Dashboard.", Toast.LENGTH_LONG).show()
        }
    }

    val avatarBitmap = remember(userProfile?.avatarBase64) {
        if (!userProfile?.avatarBase64.isNullOrBlank()) {
            runCatching {
                val decoded = Base64.decode(userProfile!!.avatarBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
            }.getOrNull()
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("Pengaturan", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text("Kelola profil akun, pengingat notifikasi, dan konfigurasi sistem", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SettingsMenuCard(
            title = userProfile?.name?.ifBlank { "Profil & Biodata Saya" } ?: "Profil & Biodata Saya",
            subtitle = if (!userProfile?.email.isNullOrBlank()) {
                "${userProfile!!.email} • Ketuk untuk lihat & edit profil"
            } else {
                "Lihat biodata, foto profil, & cakupan lab Anda"
            },
            badgeText = userProfile?.userRole?.shortName ?: "Akun",
            icon = Icons.Default.AccountCircle,
            accentColor = TealDark,
            leadingContent = {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(TealDark.copy(alpha = 0.15f))
                        .border(1.5.dp, TealLight, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBitmap != null) {
                        Image(bitmap = avatarBitmap.asImageBitmap(), contentDescription = "Foto Profil", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Icon(Icons.Default.AccountCircle, contentDescription = "Profil", tint = TealDark, modifier = Modifier.size(32.dp))
                    }
                }
            },
            testTag = "btn_settings_profile",
            onClick = onOpenProfile
        )

        ReminderSettingsCard(
            preferences = reminderPreferences,
            hasNotificationPermission = hasNotificationPermission,
            onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    hasNotificationPermission = LabReminderNotificationDispatcher.canPostNotifications(context)
                }
            },
            onTestReminderNow = {
                onRunReminderCheckNow()
                val statusMsg = LabReminderNotificationDispatcher.dispatchManualDiagnosticNotification(
                    context = context,
                    summary = reminderSummary
                )
                Toast.makeText(context, statusMsg, Toast.LENGTH_LONG).show()
            },
            onToggleMaster = { enabled ->
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        hasNotificationPermission = LabReminderNotificationDispatcher.canPostNotifications(context)
                        onToggleReminders(true)
                    }
                } else {
                    onToggleReminders(enabled)
                }
            },
            onToggleLoan = onToggleLoanReminder,
            onToggleKbm = onToggleKbmReminder,
            onSelectLeadMinutes = onChangeKbmLeadMinutes
        )

        if (userProfile?.canManageSystemSettings == true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ADMINISTRASI SISTEM (CREATOR WEB)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp))
                SettingsMenuCard(
                    title = "Pengaturan Sistem",
                    subtitle = "Logo sekolah, manajemen ruangan lab, jurusan, kategori aset, & dokumen",
                    badgeText = "Creator Web",
                    icon = Icons.Default.AdminPanelSettings,
                    accentColor = Color(0xFF7C3AED),
                    testTag = "btn_settings_system",
                    onClick = onOpenSystemSettings
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Keamanan & Informasi Aplikasi", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                Text("• Otentikasi: Google Sign-In (Credential Manager SSO)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("• Enkripsi & Isolasi Multi-Jurusan: Firebase Firestore Rules", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Versi Aplikasi v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = { showLogoutConfirm = true },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_settings_sign_out")
        ) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Keluar dari Akun", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showLogoutConfirm) {
        LogoutConfirmDialog(
            userEmail = userProfile?.email,
            onDismiss = { showLogoutConfirm = false },
            onConfirmLogout = {
                showLogoutConfirm = false
                coroutineScope.launch {
                    if (userProfile != null) {
                        auditRepository.logActivity(userProfile.id, userProfile.name, userProfile.role, "LOGOUT", "AUTH", userProfile.id, "GLOBAL", "Keluar dari akun (${userProfile.email})")
                    }
                    authRepository.signOut(credentialManager = credentialManager, scope = coroutineScope, onComplete = onSignOutComplete)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderSettingsCard(
    preferences: ReminderPreferences,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onTestReminderNow: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleLoan: (Boolean) -> Unit,
    onToggleKbm: (Boolean) -> Unit,
    onSelectLeadMinutes: (Int) -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(16.dp)
            .testTag("card_reminder_preferences")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = TealDark, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Pengingat Otomatis Lab", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("Notifikasi jatuh tempo alat & jadwal KBM terdekat", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Switch(
                    checked = preferences.remindersEnabled,
                    onCheckedChange = onToggleMaster,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = TealDark),
                    modifier = Modifier.testTag("switch_reminders_master")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SimlabStatusBadge(
                    text = if (hasNotificationPermission) "Izin Notifikasi: Aktif" else "Izin Notifikasi: Tidak Aktif",
                    variant = if (hasNotificationPermission) BadgeVariant.SUCCESS else BadgeVariant.WARNING
                )
                if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    TextButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.testTag("btn_request_notification_perm")
                    ) {
                        Text("Aktifkan Izin", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealDark)
                    }
                }
            }

            if (preferences.remindersEnabled) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pengingat Jatuh Tempo Pinjam Alat", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Switch(
                        checked = preferences.loanReminderEnabled,
                        onCheckedChange = onToggleLoan,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = TealDark),
                        modifier = Modifier.testTag("switch_reminders_loan")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pengingat Jadwal KBM Tetap", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Switch(
                        checked = preferences.kbmReminderEnabled,
                        onCheckedChange = onToggleKbm,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = TealDark),
                        modifier = Modifier.testTag("switch_reminders_kbm")
                    )
                }
                if (preferences.kbmReminderEnabled) {
                    Text("Waktu Pengingat Sebelum KBM Dimulai:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 45).forEach { minutes ->
                            FilterChip(
                                selected = preferences.kbmLeadMinutes == minutes,
                                onClick = { onSelectLeadMinutes(minutes) },
                                label = { Text("$minutes Menit", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealDark, selectedLabelColor = Color.White)
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onTestReminderNow,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("btn_test_reminder_now")
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Uji & Cek Pengingat Sekarang", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
                }
            }
        }
    }
}

@Composable
internal fun SettingsMenuCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    badgeText: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(14.dp).testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leadingContent != null) {
            leadingContent()
        } else {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(22.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                if (!badgeText.isNullOrBlank()) SimlabStatusBadge(text = badgeText, variant = BadgeVariant.INFO)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Buka $title", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
    }
}
