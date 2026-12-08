package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LoginHistoryEntry
import com.example.data.model.UserProfile
import com.example.data.model.UserSession
import com.example.data.repository.AppPreferences
import com.example.data.repository.AppPreferencesRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.SecuritySessionRepository
import com.example.data.repository.SystemConfigRepository
import com.example.data.repository.SystemGeneralInfo
import com.example.ui.components.BadgeVariant
import com.example.ui.components.DetailRow
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.effectiveRoleShortLabelFor
import com.example.ui.theme.localizedText
import com.example.ui.theme.shortLabelFor
import com.example.util.AppIntegrityGuard
import com.example.util.BiometricAvailability
import com.example.util.BiometricLockHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsScreen(
    userProfile: UserProfile?,
    appPreferences: AppPreferences,
    appPreferencesRepository: AppPreferencesRepository,
    securitySessionRepository: SecuritySessionRepository,
    auditRepository: AuditRepository,
    generalInfo: SystemGeneralInfo,
    recentLoginHistory: List<LoginHistoryEntry>,
    activeSessions: List<UserSession>
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val integrityStatus = remember { AppIntegrityGuard.verifyAppSigningIntegrity(context) }
    val biometricAvailability = remember(context) { BiometricLockHelper.checkAvailability(context) }

    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showDisablePinDialog by remember { mutableStateOf(false) }
    var selectedHistoryDetail by remember { mutableStateOf<LoginHistoryEntry?>(null) }
    var sessionToRevoke by remember { mutableStateOf<UserSession?>(null) }
    var showRevokeAllConfirm by remember { mutableStateOf(false) }
    var isProcessingSession by remember { mutableStateOf(false) }

    val otherSessionsCount = remember(activeSessions, appPreferences.deviceSessionId) {
        activeSessions.count { it.sessionId != appPreferences.deviceSessionId && it.isActive }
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
            title = localizedText("Keamanan Akun", "Account Security"),
            subtitle = localizedText(
                "PIN aplikasi, 5 riwayat login terbaru, & manajemen sesi",
                "App PIN, 5 recent logins, & active session management"
            ),
            leadingIcon = Icons.Default.Security
        )

        // Section 1: Account Security Overview
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    text = localizedText("Status Keamanan Akun", "Account Security Status"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            DetailRow(
                label = SimlabStrings.pick(lang, "Email Terdaftar", "Registered Email"),
                value = userProfile?.email?.ifBlank { "-" } ?: "-"
            )
            DetailRow(
                label = SimlabStrings.pick(lang, "Peran Akses", "Access Role"),
                value = userProfile?.effectiveRoleShortLabelFor(lang) ?: "-"
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SimlabStatusBadge(
                    text = SimlabStrings.pick(lang, "Autentikasi Google: Aktif", "Google Auth: Active"),
                    variant = BadgeVariant.SUCCESS
                )
                SimlabStatusBadge(
                    text = if (integrityStatus.isTrusted) {
                        SimlabStrings.pick(lang, "Integritas Aplikasi: Terverifikasi", "App Integrity: Verified")
                    } else {
                        SimlabStrings.pick(lang, "Integritas: Perlu Periksa", "App Integrity: Check Required")
                    },
                    variant = if (integrityStatus.isTrusted) BadgeVariant.SUCCESS else BadgeVariant.DANGER
                )
                SimlabStatusBadge(
                    text = if (appPreferences.hasConfiguredPin) {
                        SimlabStrings.pick(lang, "PIN Aplikasi: Aktif", "App PIN: Active")
                    } else {
                        SimlabStrings.pick(lang, "PIN Aplikasi: Nonaktif", "App PIN: Disabled")
                    },
                    variant = if (appPreferences.hasConfiguredPin) BadgeVariant.INFO else BadgeVariant.NEUTRAL
                )
            }
        }

        // Section 2: App PIN / Sandi Aplikasi
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Pin, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = localizedText("PIN / Sandi Aplikasi (6 Digit)", "App PIN Lock (6 Digits)"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizedText(
                                "Lindungi akses aplikasi di perangkat ini dengan PIN",
                                "Protect app access on this device using a 6-digit PIN"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = appPreferences.hasConfiguredPin,
                    onCheckedChange = { wantEnabled ->
                        if (wantEnabled) {
                            showPinSetupDialog = true
                        } else {
                            showDisablePinDialog = true
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_app_pin")
                )
            }

            if (appPreferences.hasConfiguredPin) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = SimlabStrings.pick(lang, "Kunci saat aplikasi di latar belakang", "Lock when app goes to background"),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = SimlabStrings.pick(lang, "Minta PIN kembali saat aplikasi dibuka ulang", "Require PIN again when reopening the app"),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = appPreferences.lockOnBackground,
                        onCheckedChange = { lock ->
                            coroutineScope.launch { appPreferencesRepository.setLockOnBackground(lock) }
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_lock_on_background")
                    )
                }

                if (appPreferences.lockOnBackground) {
                    Text(
                        text = SimlabStrings.pick(lang, "Batas Waktu Kunci PIN Otomatis:", "Auto-Lock PIN Timeout:"),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            0 to SimlabStrings.pick(lang, "Segera", "Immediate"),
                            60 to SimlabStrings.pick(lang, "1 Menit", "1 Min"),
                            300 to SimlabStrings.pick(lang, "5 Menit", "5 Mins")
                        ).forEach { (sec, label) ->
                            FilterChip(
                                selected = appPreferences.pinTimeoutSeconds == sec,
                                onClick = {
                                    coroutineScope.launch { appPreferencesRepository.setPinTimeoutSeconds(sec) }
                                },
                                label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primary,
                                    selectedLabelColor = onPrimary
                                ),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("chip_pin_timeout_$sec")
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                        Column {
                            Text(
                                text = SimlabStrings.pick(lang, "Buka Kunci Biometrik", "Biometric Unlock"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when (biometricAvailability) {
                                    BiometricAvailability.AVAILABLE -> SimlabStrings.pick(
                                        lang,
                                        "Gunakan sidik jari/wajah dengan PIN sebagai cadangan",
                                        "Use fingerprint or face unlock with 6-digit PIN as fallback"
                                    )
                                    BiometricAvailability.NONE_ENROLLED -> SimlabStrings.pick(
                                        lang,
                                        "Belum ada sidik jari/biometrik yang didaftarkan di Pengaturan Android",
                                        "No fingerprint or biometrics enrolled in Android device settings"
                                    )
                                    BiometricAvailability.UNAVAILABLE -> SimlabStrings.pick(
                                        lang,
                                        "Sensor biometrik tidak tersedia pada perangkat ini",
                                        "Biometric hardware is unavailable on this device"
                                    )
                                },
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = appPreferences.biometricUnlockEnabled && biometricAvailability == BiometricAvailability.AVAILABLE,
                        onCheckedChange = { enabled ->
                            coroutineScope.launch { appPreferencesRepository.setBiometricUnlockEnabled(enabled) }
                        },
                        enabled = biometricAvailability == BiometricAvailability.AVAILABLE,
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_biometric_unlock")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Lindungi Layar Sensitif (Blokir Screenshot)",
                                "Protect Sensitive Screens (Block Screenshots)"
                            ),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Mencegah tangkapan layar & pratinjau Recent Apps pada layar pengguna, audit, backup, dan profil",
                                "Prevents screenshots and Recent Apps previews on user management, audit, backup, and profile screens"
                            ),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = appPreferences.screenCaptureProtectionEnabled,
                    onCheckedChange = { enabled ->
                        coroutineScope.launch {
                            appPreferencesRepository.setScreenCaptureProtectionEnabled(enabled)
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_screen_capture_protection")
                )
            }

            OutlinedButton(
                onClick = { showPinSetupDialog = true },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_configure_app_pin")
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (appPreferences.hasConfiguredPin) {
                        SimlabStrings.pick(lang, "Ubah PIN Aplikasi", "Change App PIN")
                    } else {
                        SimlabStrings.pick(lang, "Atur PIN 6 Digit", "Set 6-Digit PIN")
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
            }
        }

        // Section 3: 5 Recent Login History
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.History, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = localizedText("5 Riwayat Login Terbaru", "5 Recent Logins"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                val entryCount = recentLoginHistory.take(5).size
                SimlabStatusBadge(
                    text = SimlabStrings.pick(lang, "$entryCount Catatan", "$entryCount Record(s)"),
                    variant = BadgeVariant.INFO
                )
            }

            if (recentLoginHistory.isEmpty()) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Belum ada riwayat login tercatat untuk sesi saat ini.",
                        "No login history recorded for the current session yet."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                recentLoginHistory.take(5).forEachIndexed { idx, entry ->
                    val timeLabel = remember(entry.timestampMs, generalInfo.timeZoneId) {
                        SystemConfigRepository.formatTimestampInZone(entry.timestampMs, generalInfo.timeZoneId)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .clickable { selectedHistoryDetail = entry }
                            .padding(12.dp)
                            .testTag("login_history_item_$idx"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = entry.deviceName.ifBlank { SimlabStrings.pick(lang, "Perangkat Android", "Android Device") },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = timeLabel,
                                fontSize = 11.sp,
                                color = primary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${entry.osVersion.ifBlank { "Android" }} • ${entry.provider.ifBlank { "Google" }} • ${SimlabStrings.pick(lang, "Ketuk untuk detail", "Tap for details")}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Section 4: Active Sessions Management
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Devices, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = localizedText("Manajemen Sesi Login", "Active Sessions"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                SimlabStatusBadge(
                    text = SimlabStrings.pick(lang, "${activeSessions.size} Sesi", "${activeSessions.size} Session(s)"),
                    variant = BadgeVariant.SUCCESS
                )
            }

            if (activeSessions.isEmpty()) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Belum ada sesi perangkat aktif yang tersinkronisasi.",
                        "No active device sessions synchronized yet."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                activeSessions.forEach { session ->
                    val isCurrentDevice = session.sessionId == appPreferences.deviceSessionId
                    val activeTime = remember(session.lastActiveMs, generalInfo.timeZoneId) {
                        SystemConfigRepository.formatTimestampInZone(session.lastActiveMs, generalInfo.timeZoneId)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isCurrentDevice) primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.background
                            )
                            .border(
                                width = 1.dp,
                                color = if (isCurrentDevice) primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                            .testTag("session_item_${session.sessionId}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = session.deviceName.ifBlank { SimlabStrings.pick(lang, "Perangkat", "Device") },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isCurrentDevice) {
                                    SimlabStatusBadge(
                                        text = SimlabStrings.pick(lang, "Perangkat Ini • Aktif", "This Device • Active"),
                                        variant = BadgeVariant.SUCCESS,
                                        fontSize = 9.5.sp
                                    )
                                }
                            }
                            Text(
                                text = SimlabStrings.pick(lang, "Aktif: $activeTime", "Active: $activeTime"),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${session.osVersion.ifBlank { "Android" }} • ${session.appVersion.ifBlank { "SIMLAB" }}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!isCurrentDevice) {
                            TextButton(
                                onClick = { sessionToRevoke = session },
                                enabled = !isProcessingSession,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_revoke_session_${session.sessionId}")
                            ) {
                                Text(
                                    SimlabStrings.pick(lang, "Akhiri", "Revoke"),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFDC2626)
                                )
                            }
                        }
                    }
                }
            }

            if (otherSessionsCount > 0) {
                OutlinedButton(
                    onClick = { showRevokeAllConfirm = true },
                    enabled = !isProcessingSession,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_revoke_other_sessions")
                ) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Keluar dari Semua Sesi Lain ($otherSessionsCount)",
                            "Sign Out of All Other Sessions ($otherSessionsCount)"
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFDC2626)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    // Dialog: Setup or Change 6-Digit PIN
    if (showPinSetupDialog) {
        SetupAppPinDialog(
            hasExistingPin = appPreferences.hasConfiguredPin,
            onVerifyCurrent = { current -> appPreferencesRepository.verifyPin(current) },
            onSaveNewPin = { newPin ->
                val res = appPreferencesRepository.enableOrUpdatePin(newPin)
                res.onSuccess {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(lang, "PIN aplikasi 6 digit berhasil disimpan.", "6-digit app PIN saved."),
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        SimlabStrings.localizeMessage(err.message, lang, "Gagal menyimpan PIN.", "Failed to save PIN."),
                        Toast.LENGTH_LONG
                    ).show()
                }
                res.isSuccess
            },
            onDismiss = { showPinSetupDialog = false }
        )
    }

    // Dialog: Disable PIN (requires verification)
    if (showDisablePinDialog) {
        DisableAppPinDialog(
            onVerifyAndDisable = { pin ->
                if (appPreferencesRepository.verifyPin(pin)) {
                    appPreferencesRepository.disablePin()
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(lang, "PIN aplikasi dinonaktifkan.", "App PIN disabled."),
                        Toast.LENGTH_SHORT
                    ).show()
                    true
                } else {
                    false
                }
            },
            onDismiss = { showDisablePinDialog = false }
        )
    }

    // Dialog: Login History Entry Detail
    selectedHistoryDetail?.let { entry ->
        val formattedTime = SystemConfigRepository.formatTimestampInZone(entry.timestampMs, generalInfo.timeZoneId)
        AlertDialog(
            onDismissRequest = { selectedHistoryDetail = null },
            title = {
                Text(
                    SimlabStrings.pick(lang, "Detail Riwayat Login", "Login History Details"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailRow(label = SimlabStrings.pick(lang, "Perangkat", "Device"), value = entry.deviceName.ifBlank { "-" })
                    DetailRow(label = SimlabStrings.pick(lang, "Sistem Operasi", "Operating System"), value = entry.osVersion.ifBlank { "-" })
                    DetailRow(label = SimlabStrings.pick(lang, "Versi Aplikasi", "App Version"), value = entry.appVersion.ifBlank { "-" })
                    DetailRow(label = SimlabStrings.pick(lang, "Metode Masuk", "Sign-In Method"), value = entry.provider.ifBlank { "Google" })
                    DetailRow(label = SimlabStrings.pick(lang, "Waktu Login", "Login Time"), value = formattedTime)
                    DetailRow(label = SimlabStrings.pick(lang, "ID Sesi", "Session ID"), value = entry.sessionId.ifBlank { "-" })
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedHistoryDetail = null }) {
                    Text(SimlabStrings.close(lang))
                }
            }
        )
    }

    // Dialog: Confirm Revoke Single Remote Session
    sessionToRevoke?.let { target ->
        val targetDevice = target.deviceName.ifBlank { SimlabStrings.pick(lang, "Lainnya", "Other") }
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Akhiri Sesi Perangkat?", "Revoke Device Session?"),
            message = SimlabStrings.pick(
                lang,
                "Perangkat \"$targetDevice\" akan otomatis keluar dari akun SIMLAB Anda.",
                "Device \"$targetDevice\" will be signed out of your SIMLAB account automatically."
            ),
            confirmText = SimlabStrings.pick(lang, "Akhiri Sesi", "Revoke Session"),
            icon = Icons.Default.Devices,
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_revoke_session",
            onDismiss = { sessionToRevoke = null },
            onConfirm = {
                val uid = userProfile?.id.orEmpty()
                val targetId = target.sessionId
                sessionToRevoke = null
                coroutineScope.launch {
                    isProcessingSession = true
                    val res = securitySessionRepository.revokeSession(uid, targetId)
                    isProcessingSession = false
                    res.onSuccess {
                        if (userProfile != null) {
                            auditRepository.logActivity(
                                actorId = userProfile.id,
                                actorName = userProfile.name,
                                actorRole = userProfile.role,
                                action = "REVOKE_SESSION",
                                entityType = "SECURITY",
                                entityId = targetId,
                                labId = "GLOBAL",
                                details = "Mengakhiri sesi perangkat ${target.deviceName}"
                            )
                        }
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Sesi perangkat berhasil diakhiri.", "Device session revoked."),
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        val msg = SimlabStrings.localizeMessage(err.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal mengakhiri sesi: $msg", "Failed to revoke session: $msg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    // Dialog: Confirm Revoke All Other Sessions
    if (showRevokeAllConfirm) {
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Keluar dari Semua Sesi Lain?", "Sign Out of All Other Sessions?"),
            message = SimlabStrings.pick(
                lang,
                "Semua sesi perangkat lain selain perangkat yang sedang Anda gunakan akan dihentikan.",
                "All other device sessions except the one you are currently using will be terminated."
            ),
            confirmText = SimlabStrings.pick(lang, "Akhiri Semua Sesi Lain", "Revoke All Other Sessions"),
            icon = Icons.Default.Devices,
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_revoke_other_sessions",
            onDismiss = { showRevokeAllConfirm = false },
            onConfirm = {
                val uid = userProfile?.id.orEmpty()
                showRevokeAllConfirm = false
                coroutineScope.launch {
                    isProcessingSession = true
                    val res = securitySessionRepository.revokeOtherSessions(uid, appPreferences.deviceSessionId)
                    isProcessingSession = false
                    res.onSuccess { count ->
                        if (userProfile != null && count > 0) {
                            auditRepository.logActivity(
                                actorId = userProfile.id,
                                actorName = userProfile.name,
                                actorRole = userProfile.role,
                                action = "REVOKE_OTHER_SESSIONS",
                                entityType = "SECURITY",
                                entityId = uid,
                                labId = "GLOBAL",
                                details = "Mengakhiri $count sesi login perangkat lain"
                            )
                        }
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "$count sesi lain berhasil diakhiri.", "$count other session(s) revoked."),
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        val msg = SimlabStrings.localizeMessage(err.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal mengakhiri sesi lain: $msg", "Failed to revoke other sessions: $msg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }
}

@Composable
private fun SetupAppPinDialog(
    hasExistingPin: Boolean,
    onVerifyCurrent: suspend (String) -> Boolean,
    onSaveNewPin: suspend (String) -> Boolean,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = if (hasExistingPin) {
                    SimlabStrings.pick(lang, "Ubah PIN Aplikasi", "Change App PIN")
                } else {
                    SimlabStrings.pick(lang, "Atur PIN Aplikasi (6 Digit)", "Set App PIN (6 Digits)")
                },
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasExistingPin) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { currentPin = it; errorMsg = null } },
                        label = { Text(SimlabStrings.pick(lang, "PIN Saat Ini", "Current PIN")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("input_current_pin")
                    )
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { newPin = it; errorMsg = null } },
                    label = { Text(SimlabStrings.pick(lang, "PIN Baru (6 digit angka)", "New PIN (6 digits)")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("input_new_pin")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { confirmPin = it; errorMsg = null } },
                    label = { Text(SimlabStrings.pick(lang, "Konfirmasi PIN Baru", "Confirm New PIN")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("input_confirm_pin")
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newPin.length != 6) {
                        errorMsg = SimlabStrings.pick(lang, "PIN baru harus tepat 6 digit angka.", "New PIN must be exactly 6 digits.")
                        return@Button
                    }
                    if (newPin != confirmPin) {
                        errorMsg = SimlabStrings.pick(lang, "Konfirmasi PIN tidak cocok.", "PIN confirmation does not match.")
                        return@Button
                    }
                    coroutineScope.launch {
                        isSaving = true
                        if (hasExistingPin && !onVerifyCurrent(currentPin)) {
                            isSaving = false
                            errorMsg = SimlabStrings.pick(lang, "PIN saat ini salah.", "Current PIN is incorrect.")
                            return@launch
                        }
                        val ok = onSaveNewPin(newPin)
                        isSaving = false
                        if (ok) onDismiss()
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("btn_save_app_pin")
            ) {
                Text(if (isSaving) SimlabStrings.saving(lang) else SimlabStrings.pick(lang, "Simpan PIN", "Save PIN"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}

@Composable
private fun DisableAppPinDialog(
    onVerifyAndDisable: suspend (String) -> Boolean,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        title = {
            Text(
                SimlabStrings.pick(lang, "Nonaktifkan PIN Aplikasi?", "Disable App PIN?"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Masukkan PIN 6 digit saat ini untuk menonaktifkan kunci aplikasi.",
                        "Enter your current 6-digit PIN to disable the app lock."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin = it; errorMsg = null } },
                    label = { Text(SimlabStrings.pick(lang, "PIN Saat Ini", "Current PIN")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("input_disable_pin")
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pin.length != 6) {
                        errorMsg = SimlabStrings.pick(lang, "Masukkan 6 digit PIN Anda.", "Enter your 6-digit PIN.")
                        return@Button
                    }
                    coroutineScope.launch {
                        isProcessing = true
                        val ok = onVerifyAndDisable(pin)
                        isProcessing = false
                        if (ok) onDismiss() else errorMsg = SimlabStrings.pick(lang, "PIN salah. Coba lagi.", "Incorrect PIN. Try again.")
                    }
                },
                enabled = !isProcessing,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                modifier = Modifier.testTag("btn_confirm_disable_pin")
            ) {
                Text(if (isProcessing) SimlabStrings.pick(lang, "Memproses...", "Processing...") else SimlabStrings.pick(lang, "Nonaktifkan", "Disable"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isProcessing) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}
