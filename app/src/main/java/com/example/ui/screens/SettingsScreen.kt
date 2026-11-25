package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.data.repository.PushDispatcherConfig
import com.example.data.repository.ReminderPreferences
import com.example.domain.ReminderSummary
import com.example.ui.components.BadgeVariant
import com.example.ui.components.LogoutConfirmDialog
import com.example.ui.components.NotificationSettingsCard
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.rememberAsyncBase64ImageBitmap
import com.example.ui.theme.TealDark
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
    pushConfig: PushDispatcherConfig = PushDispatcherConfig(),
    onToggleReminders: (Boolean) -> Unit = {},
    onToggleTeamActivity: (Boolean) -> Unit = {},
    onToggleSound: (Boolean) -> Unit = {},
    onToggleVibration: (Boolean) -> Unit = {},
    onSelectCustomSound: (uri: String, label: String) -> Unit = { _, _ -> },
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

    val avatarBitmap = rememberAsyncBase64ImageBitmap(userProfile?.avatarBase64.orEmpty())
    val accentColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(title = "Pengaturan")

        SettingsMenuCard(
            title = userProfile?.name?.ifBlank { "Profil Saya" } ?: "Profil Saya",
            subtitle = userProfile?.email?.ifBlank { "Biodata & akses lab" } ?: "Biodata & akses lab",
            badgeText = userProfile?.userRole?.shortName ?: "Akun",
            icon = Icons.Default.AccountCircle,
            accentColor = accentColor,
            leadingContent = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(TealDark.copy(alpha = 0.15f))
                        .border(1.5.dp, accentColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBitmap != null) {
                        Image(bitmap = avatarBitmap, contentDescription = "Foto Profil", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Icon(Icons.Default.AccountCircle, contentDescription = "Profil", tint = accentColor, modifier = Modifier.size(32.dp))
                    }
                }
            },
            testTag = "btn_settings_profile",
            onClick = onOpenProfile
        )

        NotificationSettingsCard(
            preferences = reminderPreferences,
            hasNotificationPermission = hasNotificationPermission,
            pushConfig = pushConfig,
            onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    hasNotificationPermission = LabReminderNotificationDispatcher.canPostNotifications(context)
                }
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
            onToggleTeamActivity = onToggleTeamActivity,
            onToggleSound = onToggleSound,
            onToggleVibration = onToggleVibration,
            onSelectCustomSound = onSelectCustomSound,
            onToggleLoan = onToggleLoanReminder,
            onToggleKbm = onToggleKbmReminder,
            onSelectLeadMinutes = onChangeKbmLeadMinutes,
            onTestSoundNotification = {
                val msg = LabReminderNotificationDispatcher.dispatchTestSoundNotification(
                    context = context,
                    preferences = reminderPreferences
                )
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            },
            onTestReminderNow = {
                onRunReminderCheckNow()
                val statusMsg = LabReminderNotificationDispatcher.dispatchManualDiagnosticNotification(
                    context = context,
                    summary = reminderSummary,
                    preferences = reminderPreferences
                )
                Toast.makeText(context, statusMsg, Toast.LENGTH_LONG).show()
            },
            onSyncFcmNow = {
                com.example.application.ReminderSyncCoordinator.scheduleFcmTopicSync(context, expedited = true)
                Toast.makeText(context, "Sinkronisasi ulang saluran FCM dijadwalkan.", Toast.LENGTH_SHORT).show()
            }
        )

        if (userProfile?.canManageSystemSettings == true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sistem", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accentColor, modifier = Modifier.padding(horizontal = 4.dp))
                SettingsMenuCard(
                    title = "Pengaturan Sistem",
                    subtitle = "Logo, ruang lab, kategori, akademik & dokumen",
                    badgeText = "Creator Web",
                    icon = Icons.Default.AdminPanelSettings,
                    accentColor = Color(0xFF7C3AED),
                    testTag = "btn_settings_system",
                    onClick = onOpenSystemSettings
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = { showLogoutConfirm = true },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_settings_sign_out")
        ) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Keluar dari Akun", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Text(
            text = "SIMLAB v${BuildConfig.VERSION_NAME}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(modifier = Modifier.height(16.dp))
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
                    authRepository.signOut(credentialManager = credentialManager, scope = coroutineScope, context = context, onComplete = onSignOutComplete)
                }
            }
        )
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leadingContent != null) {
            leadingContent()
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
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
