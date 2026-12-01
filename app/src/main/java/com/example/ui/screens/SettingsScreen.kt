package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.data.model.UserProfile
import com.example.data.repository.AppLanguage
import com.example.data.repository.AppPreferences
import com.example.data.repository.AuditRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.ReminderPreferences
import com.example.ui.components.BadgeVariant
import com.example.ui.components.LogoutConfirmDialog
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.rememberAsyncBase64ImageBitmap
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.localizedText
import com.example.ui.theme.shortLabelFor
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    authRepository: AuthRepository,
    auditRepository: AuditRepository,
    onOpenProfile: () -> Unit,
    onOpenNotificationSettings: () -> Unit = {},
    onOpenSecuritySettings: () -> Unit = {},
    onOpenPreferencesSettings: () -> Unit = {},
    onOpenSystemSettings: () -> Unit,
    onSignOutComplete: () -> Unit,
    onCheckAppUpdates: () -> Unit = {},
    reminderPreferences: ReminderPreferences = ReminderPreferences(),
    appPreferences: AppPreferences = AppPreferences()
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val avatarBitmap = rememberAsyncBase64ImageBitmap(userProfile?.avatarBase64.orEmpty())
    val accentColor = MaterialTheme.colorScheme.primary
    val paletteLabel = if (appPreferences.language == AppLanguage.ENGLISH) {
        appPreferences.colorPalette.labelEn
    } else {
        appPreferences.colorPalette.labelId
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
            title = localizedText("Pengaturan", "Settings"),
            subtitle = localizedText(
                "Kelola akun, notifikasi, keamanan, dan preferensi aplikasi",
                "Manage account, notifications, security, and app preferences"
            )
        )

        val defaultProfileTitle = localizedText("Profil Saya", "My Profile")
        val defaultProfileSubtitle = localizedText(
            "Biodata, terakhir login & tanggung jawab ruang lab",
            "Profile details, last login & lab room responsibilities"
        )
        SettingsMenuCard(
            title = userProfile?.name?.ifBlank { defaultProfileTitle } ?: defaultProfileTitle,
            subtitle = userProfile?.email?.ifBlank { defaultProfileSubtitle } ?: defaultProfileSubtitle,
            badgeText = userProfile?.userRole?.shortLabelFor(lang) ?: localizedText("Akun", "Account"),
            icon = Icons.Default.AccountCircle,
            accentColor = accentColor,
            leadingContent = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.15f))
                        .border(1.5.dp, accentColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap,
                            contentDescription = localizedText("Foto Profil", "Profile Photo"),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            Icons.Default.AccountCircle,
                            contentDescription = localizedText("Profil", "Profile"),
                            tint = accentColor,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            },
            testTag = "btn_settings_profile",
            onClick = onOpenProfile
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = localizedText("Aplikasi & Keamanan", "Application & Security"),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            SettingsMenuCard(
                title = localizedText("Notifikasi", "Notifications"),
                subtitle = localizedText(
                    "Suara, getar, nada dering, jadwal pengingat & pengaturan OS",
                    "Sound, vibration, ringtone, reminder schedule & OS settings"
                ),
                badgeText = if (reminderPreferences.remindersEnabled) {
                    localizedText("Aktif", "Active")
                } else {
                    localizedText("Nonaktif", "Inactive")
                },
                icon = Icons.Default.Notifications,
                accentColor = accentColor,
                testTag = "btn_settings_notifications",
                onClick = onOpenNotificationSettings
            )

            SettingsMenuCard(
                title = localizedText("Keamanan", "Security"),
                subtitle = localizedText(
                    "PIN aplikasi 6 digit, 5 riwayat login & manajemen sesi",
                    "6-digit app PIN, 5 recent logins & session management"
                ),
                badgeText = if (appPreferences.hasConfiguredPin) localizedText("PIN Aktif", "PIN Active") else null,
                icon = Icons.Default.Security,
                accentColor = Color(0xFF0284C7),
                testTag = "btn_settings_security",
                onClick = onOpenSecuritySettings
            )

            SettingsMenuCard(
                title = localizedText("Preferensi", "Preferences"),
                subtitle = localizedText(
                    "Tema aplikasi, tema warna UI, gaya tampilan & bahasa",
                    "App theme, UI color palette, display density & language"
                ),
                badgeText = paletteLabel,
                icon = Icons.Default.Palette,
                accentColor = Color(0xFF059669),
                testTag = "btn_settings_preferences",
                onClick = onOpenPreferencesSettings
            )

            SettingsMenuCard(
                title = localizedText("Pembaruan Aplikasi", "App Updates"),
                subtitle = localizedText(
                    "Cek rilis terbaru SIMLAB dari GitHub Releases",
                    "Check for the latest SIMLAB release from GitHub Releases"
                ),
                badgeText = "v${BuildConfig.VERSION_NAME}",
                icon = Icons.Default.SystemUpdate,
                accentColor = Color(0xFF2563EB),
                testTag = "btn_settings_check_updates",
                onClick = onCheckAppUpdates
            )
        }

        if (userProfile?.canManageSystemSettings == true) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = localizedText("Sistem", "System"),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                SettingsMenuCard(
                    title = localizedText("Pengaturan Sistem", "System Settings"),
                    subtitle = localizedText(
                        "Informasi umum sekolah, logo, ruang lab, akademik & dokumen",
                        "School info, branding, lab rooms, academics & documents"
                    ),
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
            Text(localizedText("Keluar dari Akun", "Sign Out"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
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
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = localizedText("Buka $title", "Open $title"),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}
