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
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.ui.theme.localizedText
import com.example.util.AppIntegrityGuard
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
    val coroutineScope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val integrityStatus = remember { AppIntegrityGuard.verifyAppSigningIntegrity(context) }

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
            DetailRow(label = "Email Terdaftar", value = userProfile?.email?.ifBlank { "-" } ?: "-")
            DetailRow(label = "Peran Akses", value = userProfile?.userRole?.displayName ?: "-")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SimlabStatusBadge(text = "Autentikasi Google: Aktif", variant = BadgeVariant.SUCCESS)
                SimlabStatusBadge(
                    text = if (integrityStatus.isTrusted) "Integritas Aplikasi: Terverifikasi" else "Integritas: Perlu Periksa",
                    variant = if (integrityStatus.isTrusted) BadgeVariant.SUCCESS else BadgeVariant.DANGER
                )
                SimlabStatusBadge(
                    text = if (appPreferences.hasConfiguredPin) "PIN Aplikasi: Aktif" else "PIN Aplikasi: Nonaktif",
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
                            text = "Kunci saat aplikasi di latar belakang",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Minta PIN kembali saat aplikasi dibuka ulang",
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
                    text = if (appPreferences.hasConfiguredPin) "Ubah PIN Aplikasi" else "Atur PIN 6 Digit",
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
                SimlabStatusBadge(text = "${recentLoginHistory.take(5).size} Catatan", variant = BadgeVariant.INFO)
            }

            if (recentLoginHistory.isEmpty()) {
                Text(
                    text = "Belum ada riwayat login tercatat untuk sesi saat ini.",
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
                                text = entry.deviceName.ifBlank { "Perangkat Android" },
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
                                text = "${entry.osVersion.ifBlank { "Android" }} • ${entry.provider.ifBlank { "Google" }} • Ketuk untuk detail",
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
                SimlabStatusBadge(text = "${activeSessions.size} Sesi", variant = BadgeVariant.SUCCESS)
            }

            if (activeSessions.isEmpty()) {
                Text(
                    text = "Belum ada sesi perangkat aktif yang tersinkronisasi.",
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
                                    text = session.deviceName.ifBlank { "Perangkat" },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isCurrentDevice) {
                                    SimlabStatusBadge(text = "Perangkat Ini • Aktif", variant = BadgeVariant.SUCCESS, fontSize = 9.5.sp)
                                }
                            }
                            Text(
                                text = "Aktif: $activeTime",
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
                                Text("Akhiri", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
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
                        text = "Keluar dari Semua Sesi Lain ($otherSessionsCount)",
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
                    Toast.makeText(context, "PIN aplikasi 6 digit berhasil disimpan.", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Gagal menyimpan PIN.", Toast.LENGTH_LONG).show()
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
                    Toast.makeText(context, "PIN aplikasi dinonaktifkan.", Toast.LENGTH_SHORT).show()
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
            title = { Text("Detail Riwayat Login", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailRow(label = "Perangkat", value = entry.deviceName.ifBlank { "-" })
                    DetailRow(label = "Sistem Operasi", value = entry.osVersion.ifBlank { "-" })
                    DetailRow(label = "Versi Aplikasi", value = entry.appVersion.ifBlank { "-" })
                    DetailRow(label = "Metode Masuk", value = entry.provider.ifBlank { "Google" })
                    DetailRow(label = "Waktu Login", value = formattedTime)
                    DetailRow(label = "ID Sesi", value = entry.sessionId.ifBlank { "-" })
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedHistoryDetail = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    // Dialog: Confirm Revoke Single Remote Session
    sessionToRevoke?.let { target ->
        SimlabConfirmDialog(
            title = "Akhiri Sesi Perangkat?",
            message = "Perangkat \"${target.deviceName.ifBlank { "Lainnya" }}\" akan otomatis keluar dari akun SIMLAB Anda.",
            confirmText = "Akhiri Sesi",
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
                        Toast.makeText(context, "Sesi perangkat berhasil diakhiri.", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "Gagal mengakhiri sesi: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    // Dialog: Confirm Revoke All Other Sessions
    if (showRevokeAllConfirm) {
        SimlabConfirmDialog(
            title = "Keluar dari Semua Sesi Lain?",
            message = "Semua sesi perangkat lain selain perangkat yang sedang Anda gunakan akan dihentikan.",
            confirmText = "Akhiri Semua Sesi Lain",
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
                        Toast.makeText(context, "$count sesi lain berhasil diakhiri.", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "Gagal mengakhiri sesi lain: ${err.message}", Toast.LENGTH_LONG).show()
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
                text = if (hasExistingPin) "Ubah PIN Aplikasi" else "Atur PIN Aplikasi (6 Digit)",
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
                        label = { Text("PIN Saat Ini") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("input_current_pin")
                    )
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { newPin = it; errorMsg = null } },
                    label = { Text("PIN Baru (6 digit angka)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("input_new_pin")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { confirmPin = it; errorMsg = null } },
                    label = { Text("Konfirmasi PIN Baru") },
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
                        errorMsg = "PIN baru harus tepat 6 digit angka."
                        return@Button
                    }
                    if (newPin != confirmPin) {
                        errorMsg = "Konfirmasi PIN tidak cocok."
                        return@Button
                    }
                    coroutineScope.launch {
                        isSaving = true
                        if (hasExistingPin && !onVerifyCurrent(currentPin)) {
                            isSaving = false
                            errorMsg = "PIN saat ini salah."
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
                Text(if (isSaving) "Menyimpan..." else "Simpan PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun DisableAppPinDialog(
    onVerifyAndDisable: suspend (String) -> Boolean,
    onDismiss: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        title = { Text("Nonaktifkan PIN Aplikasi?", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Masukkan PIN 6 digit saat ini untuk menonaktifkan kunci aplikasi.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin = it; errorMsg = null } },
                    label = { Text("PIN Saat Ini") },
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
                        errorMsg = "Masukkan 6 digit PIN Anda."
                        return@Button
                    }
                    coroutineScope.launch {
                        isProcessing = true
                        val ok = onVerifyAndDisable(pin)
                        isProcessing = false
                        if (ok) onDismiss() else errorMsg = "PIN salah. Coba lagi."
                    }
                },
                enabled = !isProcessing,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                modifier = Modifier.testTag("btn_confirm_disable_pin")
            ) {
                Text(if (isProcessing) "Memproses..." else "Nonaktifkan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isProcessing) {
                Text("Batal")
            }
        }
    )
}
