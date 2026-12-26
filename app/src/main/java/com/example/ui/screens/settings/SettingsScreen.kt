package com.example.ui.screens.settings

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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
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
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.domain.legal.SimlabLegalPolicies
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.AppPreferences
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.access.AuthRepository
import com.example.data.repository.shared.CloudSyncState
import com.example.data.repository.shared.CloudSyncStatus
import com.example.data.repository.notification.ReminderPreferences
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.LogoutConfirmDialog
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.rememberAsyncBase64ImageBitmap
import com.example.ui.components.shared.simlabPressScale
import com.example.ui.components.shared.simlabStaggeredReveal
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.localizedText
import com.example.ui.theme.shortLabelFor
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    authRepository: AuthRepository,
    auditRepository: AuditRepository,
    onOpenProfile: () -> Unit,
    onOpenNotificationSettings: () -> Unit = {},
    onOpenSecuritySettings: () -> Unit = {},
    onOpenPreferencesSettings: () -> Unit = {},
    onOpenStorageSync: () -> Unit = {},
    onOpenAboutGuides: () -> Unit = {},
    onOpenLegalPolicies: () -> Unit = {},
    onOpenOperationalPolicy: () -> Unit = {},
    onOpenSystemSettings: () -> Unit,
    onSignOutComplete: () -> Unit,
    onCheckAppUpdates: () -> Unit = {},
    reminderPreferences: ReminderPreferences = ReminderPreferences(),
    appPreferences: AppPreferences = AppPreferences(),
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus()
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var isSigningOut by remember { mutableStateOf(false) }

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
            revealIndex = 0,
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
                    "Suara, getar, jam tenang, filter kategori & pengaturan OS",
                    "Sound, vibration, quiet hours, category filters & OS settings"
                ),
                badgeText = if (reminderPreferences.remindersEnabled) {
                    localizedText("Aktif", "Active")
                } else {
                    localizedText("Nonaktif", "Inactive")
                },
                icon = Icons.Default.Notifications,
                accentColor = accentColor,
                testTag = "btn_settings_notifications",
                revealIndex = 1,
                onClick = onOpenNotificationSettings
            )

            SettingsMenuCard(
                title = localizedText("Keamanan", "Security"),
                subtitle = localizedText(
                    "PIN 6 digit, biometrik, timeout kunci & manajemen sesi",
                    "6-digit PIN, biometrics, lock timeout & session management"
                ),
                badgeText = if (appPreferences.hasConfiguredPin) localizedText("PIN Aktif", "PIN Active") else null,
                icon = Icons.Default.Security,
                accentColor = Color(0xFF0284C7),
                testTag = "btn_settings_security",
                revealIndex = 2,
                onClick = onOpenSecuritySettings
            )

            SettingsMenuCard(
                title = localizedText("Preferensi", "Preferences"),
                subtitle = localizedText(
                    "Tema, warna UI, halaman awal, lab default & aksesibilitas",
                    "Theme, color palette, startup screen, default lab & accessibility"
                ),
                badgeText = paletteLabel,
                icon = Icons.Default.Palette,
                accentColor = Color(0xFF059669),
                testTag = "btn_settings_preferences",
                revealIndex = 3,
                onClick = onOpenPreferencesSettings
            )

            val syncBadgeText = when (cloudSyncStatus.state) {
                CloudSyncState.ONLINE_SYNCED -> localizedText("Tersinkron", "Synced")
                CloudSyncState.SYNCING_PENDING_WRITES -> localizedText("Antrean", "Queued")
                CloudSyncState.OFFLINE_CACHE -> localizedText("Offline", "Offline")
                CloudSyncState.SERVER_ERROR -> localizedText("Gangguan", "Error")
            }
            SettingsMenuCard(
                title = localizedText("Penyimpanan & Sinkronisasi Offline", "Storage & Offline Sync"),
                subtitle = localizedText(
                    "Antrean sync Firebase Cloud, cache lokal & alat diagnostik",
                    "Firebase Cloud sync queue, local caches & diagnostics"
                ),
                badgeText = syncBadgeText,
                icon = Icons.Default.CloudSync,
                accentColor = Color(0xFF0E7490),
                testTag = "btn_settings_storage_sync",
                revealIndex = 4,
                onClick = onOpenStorageSync
            )

            SettingsMenuCard(
                title = localizedText("Tentang, Changelog & Panduan Peran", "About, Changelog & Role Guides"),
                subtitle = localizedText(
                    "Info versi aplikasi, riwayat rilis GitHub & matriks hak akses",
                    "App version details, GitHub changelog & role access matrix"
                ),
                badgeText = "v${BuildConfig.VERSION_NAME}",
                icon = Icons.Default.Info,
                accentColor = Color(0xFF4F46E5),
                testTag = "btn_settings_about_guides",
                revealIndex = 5,
                onClick = onOpenAboutGuides
            )

            SettingsMenuCard(
                title = localizedText("Hak Cipta, Kebijakan & Legal", "Copyright, Policies & Legal"),
                subtitle = localizedText(
                    "Syarat & Ketentuan, Kebijakan Privasi (UU PDP) & © ${SimlabLegalPolicies.DEVELOPER_NAME}",
                    "Terms & Conditions, Privacy Policy (PDP Law) & © ${SimlabLegalPolicies.DEVELOPER_NAME}"
                ),
                badgeText = "v${SimlabLegalPolicies.TERMS_VERSION}",
                icon = Icons.Default.Gavel,
                accentColor = Color(0xFF0F766E),
                testTag = "btn_settings_legal_policies",
                revealIndex = 6,
                onClick = onOpenLegalPolicies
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
                revealIndex = 7,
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
        } else if (userProfile != null && userProfile.isActiveApproved && userProfile.userRole in setOf(UserRole.KEPALA_LAB_TIK, UserRole.STAF_LAB)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = localizedText("Manajemen Lab", "Lab Management"),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                SettingsMenuCard(
                    title = localizedText("Kebijakan Lab & Tanpa KBM", "Lab Policy & No-KBM"),
                    subtitle = localizedText(
                        "Atur rentang tanggal Tanpa KBM (event, rapor) & lihat kebijakan operasional lab",
                        "Manage No-KBM date ranges (events, report card day) & view lab operational policy"
                    ),
                    badgeText = userProfile.userRole.shortName,
                    icon = Icons.Default.EventBusy,
                    accentColor = Color(0xFF0E7490),
                    testTag = "btn_settings_operational_policy",
                    onClick = onOpenOperationalPolicy
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        val signOutInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Button(
            onClick = { showLogoutConfirm = true },
            interactionSource = signOutInteraction,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .simlabPressScale(signOutInteraction, pressedScale = 0.96f)
                .testTag("btn_settings_sign_out")
        ) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(localizedText("Keluar dari Akun", "Sign Out"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Text(
            text = "SIMLAB v${BuildConfig.VERSION_NAME} • © ${SimlabLegalPolicies.COPYRIGHT_YEAR} ${SimlabLegalPolicies.DEVELOPER_NAME}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showLogoutConfirm) {
        LogoutConfirmDialog(
            userEmail = userProfile?.email,
            hasPendingWrites = cloudSyncStatus.isPendingUpload,
            pendingWriteCount = cloudSyncStatus.pendingWriteCountEstimate,
            isSigningOut = isSigningOut,
            onDismiss = {
                if (!isSigningOut) showLogoutConfirm = false
            },
            onConfirmLogout = {
                if (isSigningOut) return@LogoutConfirmDialog
                isSigningOut = true
                coroutineScope.launch {
                    if (userProfile != null) {
                        withTimeoutOrNull(600L) {
                            auditRepository.logActivity(
                                userProfile.id,
                                userProfile.name,
                                userProfile.role,
                                "LOGOUT",
                                "AUTH",
                                userProfile.id,
                                "GLOBAL",
                                "Keluar dari akun (${userProfile.email})"
                            )
                        }
                    }
                    authRepository.signOut(
                        credentialManager = credentialManager,
                        scope = coroutineScope,
                        context = context,
                        onComplete = {
                            isSigningOut = false
                            showLogoutConfirm = false
                            onSignOutComplete()
                        }
                    )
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
    revealIndex: Int = -1,
    onClick: () -> Unit
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(if (revealIndex >= 0) Modifier.simlabStaggeredReveal(revealIndex) else Modifier)
            .simlabPressScale(interactionSource, pressedScale = 0.975f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            )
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
