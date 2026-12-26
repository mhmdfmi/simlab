package com.example.ui.screens.settings

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.ClientVersionPolicy
import com.example.data.repository.notification.PushDispatcherClient
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.notification.ReminderPreferences
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.launch

@Composable
fun SystemSettingsScreen(
    currentUserProfile: UserProfile?,
    systemConfigRepository: SystemConfigRepository,
    auditRepository: AuditRepository,
    pushConfig: PushDispatcherConfig = PushDispatcherConfig(),
    reminderPreferences: ReminderPreferences = ReminderPreferences(),
    generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    maintenanceModeEnabled: Boolean = false,
    onNavigateToGeneralInfo: () -> Unit = {},
    onNavigateToOperationalPolicy: () -> Unit = {},
    onNavigateToNumberingQr: () -> Unit = {},
    onNavigateToMaintenanceMode: () -> Unit = {},
    onNavigateToReportSignatory: () -> Unit = {},
    onNavigateToRooms: () -> Unit,
    onNavigateToCategories: () -> Unit,
    onNavigateToDocumentManagement: () -> Unit,
    onNavigateToPersonnel: () -> Unit,
    onNavigateToClassesMajors: () -> Unit,
    onNavigateToSubjects: () -> Unit,
    onNavigateToBackupRestore: () -> Unit = {},
    onNavigateToDataHealth: () -> Unit = {},
    onNavigateToBulkImport: () -> Unit = {},
    onNavigateToGlobalAnnouncements: () -> Unit = {},
    onNavigateToSecurityAuditRadar: () -> Unit = {}
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()

    var pushUrlInput by remember(pushConfig.endpointUrl) { mutableStateOf(pushConfig.endpointUrl) }
    var pushEnabledInput by remember(pushConfig.enabled) { mutableStateOf(pushConfig.enabled) }
    var isSavingPushConfig by remember { mutableStateOf(false) }
    var isTestingPushHealth by remember { mutableStateOf(false) }
    var isTestingSelfFcm by remember { mutableStateOf(false) }
    var pushHealthDiagnostic by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val cachedClientPolicy = remember { systemConfigRepository.getCachedClientPolicy(context) }
    val clientPolicy by systemConfigRepository
        .observeClientPolicy(context)
        .collectAsStateWithLifecycle(initialValue = cachedClientPolicy)
    var showClientPolicyDialog by remember { mutableStateOf(false) }
    var minVersionInput by remember(clientPolicy.minSupportedVersionCode) {
        mutableStateOf(clientPolicy.minSupportedVersionCode.toString())
    }
    var latestVersionInput by remember(clientPolicy.latestVersionCode) {
        mutableStateOf(maxOf(clientPolicy.latestVersionCode, BuildConfig.VERSION_CODE).toString())
    }
    var clientPolicyMessageInput by remember(clientPolicy.message) {
        mutableStateOf(clientPolicy.message)
    }
    var clientPolicyUrlInput by remember(clientPolicy.updateUrl) {
        mutableStateOf(clientPolicy.updateUrl.ifBlank { ClientVersionPolicy.DEFAULT_UPDATE_URL })
    }
    var isSavingClientPolicy by remember { mutableStateOf(false) }

    if (currentUserProfile?.canManageSystemSettings != true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = localizedText(
                    "Akses ditolak. Menu Pengaturan Sistem hanya tersedia untuk akun Creator Web.",
                    "Access denied. System Settings is restricted to Creator Web accounts."
                ),
                color = Color(0xFFEF4444),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
        return
    }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SimlabPageHeader(
            title = localizedText("Pengaturan Sistem", "System Settings"),
            leadingIcon = Icons.Default.Settings,
            trailingContent = {
                SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
            }
        )

        // Section 1: Free Vercel Push Notification Dispatcher (Creator Web Only)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.CloudQueue,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = localizedText("Server Push (Vercel)", "Push Server (Vercel)"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    SimlabStatusBadge(
                        text = if (pushConfig.isConfigured) localizedText("Aktif", "Active") else localizedText("Belum Diatur", "Not Configured"),
                        variant = if (pushConfig.isConfigured) BadgeVariant.SUCCESS else BadgeVariant.WARNING
                    )
                }

                OutlinedTextField(
                    value = pushUrlInput,
                    onValueChange = {
                        pushUrlInput = it
                        pushHealthDiagnostic = null
                    },
                    label = { Text(localizedText("URL Server Vercel (HTTPS)", "Vercel Server URL (HTTPS)"), fontSize = 12.sp) },
                    placeholder = { Text("https://simlab-push.vercel.app", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_vercel_push_url")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = localizedText("Push Otomatis", "Auto Push"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = pushEnabledInput,
                        onCheckedChange = { pushEnabledInput = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_vercel_push_enabled")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                isSavingPushConfig = true
                                val res = systemConfigRepository.updatePushDispatcherConfig(
                                    endpointUrl = pushUrlInput,
                                    enabled = pushEnabledInput,
                                    actorId = currentUserProfile.id,
                                    actorName = currentUserProfile.name.ifBlank { currentUserProfile.email },
                                    context = context
                                )
                                isSavingPushConfig = false
                                res.onSuccess { saved ->
                                    pushUrlInput = saved.normalizedBaseUrl
                                    auditRepository.logActivity(
                                        actorId = currentUserProfile.id,
                                        actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                                        actorRole = currentUserProfile.role,
                                        action = "UPDATE_PUSH_DISPATCHER",
                                        entityType = "SYSTEM_CONFIG",
                                        entityId = "push_dispatcher",
                                        labId = "GLOBAL",
                                        details = if (saved.isConfigured) {
                                            "Mengaktifkan server push Vercel (${saved.normalizedBaseUrl})"
                                        } else {
                                            "Memperbarui konfigurasi server push Vercel (nonaktif/kosong)"
                                        }
                                    )
                                    Toast.makeText(
                                        context,
                                        SimlabStrings.pick(lang, "Konfigurasi server push tersimpan!", "Push server config saved!"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        SimlabStrings.localizeMessage(err.message, lang, "Gagal menyimpan URL server push.", "Failed to save push server URL."),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        },
                        enabled = !isSavingPushConfig && !isTestingPushHealth && !isTestingSelfFcm,
                        colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_save_vercel_push")
                    ) {
                        if (isSavingPushConfig) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = onPrimary, strokeWidth = 2.dp)
                        } else {
                            Text(localizedText("Simpan URL", "Save URL"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                isTestingPushHealth = true
                                val expectedProject = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
                                val expectedDb = runCatching { context.getString(R.string.firestore_database_id) }.getOrDefault("")
                                val res = PushDispatcherClient.checkHealth(
                                    baseUrl = pushUrlInput,
                                    expectedProjectId = expectedProject,
                                    expectedDatabaseId = expectedDb
                                )
                                isTestingPushHealth = false
                                res.onSuccess { health ->
                                    val healthy = health.reachabilityOk && health.adminConfigured
                                    val detail = buildString {
                                        append(health.message)
                                        if (health.projectId.isNotBlank()) {
                                            append(" (Project: ${health.projectId}, DB: ${health.databaseId.ifBlank { "(default)" }})")
                                        }
                                    }
                                    pushHealthDiagnostic = healthy to detail
                                    Toast.makeText(context, detail, Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    val msg = SimlabStrings.localizeMessage(err.message, lang, "Gagal menghubungi server Vercel.", "Failed to reach Vercel server.")
                                    pushHealthDiagnostic = false to msg
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = !isSavingPushConfig && !isTestingPushHealth && !isTestingSelfFcm,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_test_vercel_push")
                    ) {
                        com.example.ui.components.shared.SimlabButtonContent(
                            isLoading = isTestingPushHealth,
                            indicatorColor = primary
                        ) {
                            Text(localizedText("Uji Koneksi", "Test Connection"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primary)
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        coroutineScope.launch {
                            isTestingSelfFcm = true
                            val res = PushDispatcherClient.sendTestPushToSelf(
                                context = context,
                                rawUrlOverride = pushUrlInput
                            )
                            isTestingSelfFcm = false
                            res.onSuccess { msg ->
                                pushHealthDiagnostic = true to msg
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                val msg = err.message ?: "Gagal mengirim uji push FCM."
                                pushHealthDiagnostic = false to msg
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = !isSavingPushConfig && !isTestingPushHealth && !isTestingSelfFcm,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_test_self_fcm_push")
                ) {
                    com.example.ui.components.shared.SimlabButtonContent(
                        isLoading = isTestingSelfFcm,
                        indicatorColor = primary
                    ) {
                        Text(localizedText("Uji Push FCM", "Test FCM Push"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primary)
                    }
                }

                if (reminderPreferences.lastPushDispatchDetail.isNotBlank()) {
                    val lastOk = reminderPreferences.lastPushDispatchOk
                    val noteColor = if (lastOk) primary else Color(0xFFEF4444)
                    Text(
                        text = "${localizedText("Log Push Terakhir:", "Last Push Log:")} ${reminderPreferences.lastPushDispatchDetail}",
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = noteColor
                    )
                }

                AnimatedVisibility(
                    visible = pushHealthDiagnostic != null,
                    enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                    exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
                ) {
                    pushHealthDiagnostic?.let { (healthy, message) ->
                        val statusColor = if (healthy) Color(0xFF10B981) else Color(0xFFEF4444)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(statusColor.copy(alpha = 0.1f))
                                .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = if (healthy) "${localizedText("Terhubung & Siap:", "Connected & Ready:")} $message" else "${localizedText("Perlu Periksa:", "Needs Attention:")} $message",
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Section 2: Master Data & General Info Sub-Menus
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = localizedText("Informasi & Master Data", "Information & Master Data"),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            SettingsMenuCard(
                title = localizedText("Informasi Umum", "General Information"),
                subtitle = localizedText("Logo sekolah, nama sekolah, tahun ajaran & zona waktu", "School logo, school name, academic year & time zone"),
                badgeText = generalInfo.shortZoneTag,
                icon = Icons.Default.Settings,
                accentColor = primary,
                testTag = "btn_sys_general_info",
                onClick = onNavigateToGeneralInfo
            )

            SettingsMenuCard(
                title = localizedText("Kebijakan Lab & Tanpa KBM", "Lab Policy & No-KBM"),
                subtitle = localizedText("Hari Tanpa KBM, batas pinjam, ACC pengajuan, stok min BHP & libur", "No-KBM dates, loan limits, procurement rules, min stock & holidays"),
                icon = Icons.Default.EventBusy,
                accentColor = Color(0xFF0E7490),
                testTag = "btn_sys_operational_policy",
                onClick = onNavigateToOperationalPolicy
            )

            SettingsMenuCard(
                title = localizedText("Format Kode & Label QR", "Asset Code & QR Preset"),
                subtitle = localizedText("Awalan kode aset otomatis & ukuran cetak stiker QR A4 default", "Automatic asset code prefixes & default A4 QR print layout"),
                icon = Icons.Default.QrCode2,
                accentColor = Color(0xFF2563EB),
                testTag = "btn_sys_numbering_qr",
                onClick = onNavigateToNumberingQr
            )

            SettingsMenuCard(
                title = localizedText("Mode Pemeliharaan Sistem", "System Maintenance Mode"),
                subtitle = localizedText("Banner pemberitahuan global & kunci baca-saja sementara", "Global maintenance banner & temporary read-only lock"),
                badgeText = if (maintenanceModeEnabled) localizedText("Aktif", "Active") else localizedText("Normal", "Normal"),
                icon = Icons.Default.Engineering,
                accentColor = Color(0xFFD97706),
                testTag = "btn_sys_maintenance_mode",
                onClick = onNavigateToMaintenanceMode
            )

            SettingsMenuCard(
                title = localizedText("Penandatangan & TTD Digital", "Signatories & Digital Signatures"),
                subtitle = localizedText(
                    "Tautan Pengelola Lab, Kepala Lab, Kaprog, stempel & unggah TTD digital",
                    "Link Lab Managers, Head of Lab, Kaprog, stamp & upload digital signatures"
                ),
                icon = Icons.Default.Verified,
                accentColor = Color(0xFF059669),
                testTag = "btn_sys_report_signatory",
                onClick = onNavigateToReportSignatory
            )

            SettingsMenuCard(
                title = SimlabStrings.labRooms(lang),
                subtitle = localizedText("Kapasitas, lokasi, & penanggung jawab Ruang Lab", "Capacity, location, & Lab Room person-in-charge"),
                icon = Icons.Default.Domain,
                accentColor = primary,
                testTag = "btn_sys_rooms",
                onClick = onNavigateToRooms
            )

            SettingsMenuCard(
                title = localizedText("Master Data Kategori", "Master Category Data"),
                subtitle = localizedText(
                    "Kategori Inventaris, Bahan Habis Pakai, & Pengadaan",
                    "Inventory, Consumables, & Procurement categories"
                ),
                icon = Icons.Default.Category,
                accentColor = Color(0xFF0284C7),
                testTag = "btn_sys_categories",
                onClick = onNavigateToCategories
            )

            SettingsMenuCard(
                title = localizedText("File & Folder Dokumen", "Files & Document Folders"),
                subtitle = localizedText("Folder, hak akses, & kebijakan unggah", "Folders, permissions, & upload policy"),
                icon = Icons.Default.FolderShared,
                accentColor = Color(0xFF7C3AED),
                testTag = "btn_sys_doc_management",
                onClick = onNavigateToDocumentManagement
            )

            SettingsMenuCard(
                title = localizedText("Manajemen Guru & Staf", "Teachers & Staff Management"),
                subtitle = localizedText("Data guru, wali kelas, & staf", "Teachers, homeroom teachers, & staff records"),
                icon = Icons.Default.Group,
                accentColor = Color(0xFF059669),
                testTag = "btn_sys_personnel",
                onClick = onNavigateToPersonnel
            )

            SettingsMenuCard(
                title = localizedText("Manajemen Kelas & Jurusan", "Classes & Majors Management"),
                subtitle = localizedText("Jurusan, kelas X–XII, & paralel", "Majors, grades X–XII, & sections"),
                icon = Icons.Default.Class,
                accentColor = Color(0xFFD97706),
                testTag = "btn_sys_classes_majors",
                onClick = onNavigateToClassesMajors
            )

            SettingsMenuCard(
                title = localizedText("Manajemen Mata Pelajaran", "Subjects Management"),
                subtitle = localizedText("Kode mata pelajaran & relasi kelas", "Subject codes & class mapping"),
                icon = Icons.AutoMirrored.Filled.MenuBook,
                accentColor = Color(0xFFDB2777),
                testTag = "btn_sys_subjects",
                onClick = onNavigateToSubjects
            )
        }

        // Section 3: Data Governance & System Security (Creator Web Only)
        if (currentUserProfile.isPermanentCreatorWeb) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = localizedText("Tata Kelola Data & Keamanan Sistem", "Data Governance & System Security"),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7C3AED),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                SettingsMenuCard(
                    title = SimlabStrings.backupRestore(lang),
                    subtitle = localizedText("Cadangan JSON, pemulihan database, & Excel global 7-sheet", "JSON snapshots, database restore, & 7-sheet global Excel"),
                    icon = Icons.Default.Backup,
                    accentColor = primary,
                    testTag = "btn_sys_backup_restore",
                    onClick = onNavigateToBackupRestore
                )

                SettingsMenuCard(
                    title = SimlabStrings.dataHealth(lang),
                    subtitle = localizedText("Pindai inkonsistensi stok, relasi Ruang Lab, & perbaikan atomik", "Scan stock mismatches, broken Lab Room links, & batch repair"),
                    icon = Icons.Default.HealthAndSafety,
                    accentColor = Color(0xFF059669),
                    testTag = "btn_sys_data_health",
                    onClick = onNavigateToDataHealth
                )

                SettingsMenuCard(
                    title = SimlabStrings.bulkImport(lang),
                    subtitle = localizedText("Unduh template & impor massal Aset / Jadwal KBM", "Download templates & batch import Assets / KBM Schedules"),
                    icon = Icons.Default.UploadFile,
                    accentColor = Color(0xFF0284C7),
                    testTag = "btn_sys_bulk_import",
                    onClick = onNavigateToBulkImport
                )

                SettingsMenuCard(
                    title = SimlabStrings.globalAnnouncements(lang),
                    subtitle = localizedText("Buat banner pengumuman prioritas di Dashboard pengguna", "Publish targeted priority banners to users' Dashboards"),
                    icon = Icons.Default.Campaign,
                    accentColor = Color(0xFFD97706),
                    testTag = "btn_sys_global_announcements",
                    onClick = onNavigateToGlobalAnnouncements
                )

                SettingsMenuCard(
                    title = SimlabStrings.securityAuditRadar(lang),
                    subtitle = localizedText("Pantau antrean akses, undangan, akun diblokir, & log sensitif", "Monitor access requests, invites, banned users, & critical logs"),
                    icon = Icons.Default.Shield,
                    accentColor = Color(0xFF7C3AED),
                    testTag = "btn_sys_security_audit_radar",
                    onClick = onNavigateToSecurityAuditRadar
                )

                SettingsMenuCard(
                    title = localizedText("Kebijakan Versi Minimum Aplikasi", "Minimum App Version Policy"),
                    subtitle = localizedText(
                        "Kelola versi minimum APK yang diizinkan server (system_config/client_policy)",
                        "Manage minimum APK version allowed by server (system_config/client_policy)"
                    ),
                    badgeText = "min ${clientPolicy.minSupportedVersionCode}",
                    icon = Icons.Default.SystemUpdate,
                    accentColor = Color(0xFF0E7490),
                    testTag = "btn_sys_client_policy",
                    onClick = {
                        minVersionInput = clientPolicy.minSupportedVersionCode.toString()
                        latestVersionInput = maxOf(clientPolicy.latestVersionCode, BuildConfig.VERSION_CODE).toString()
                        clientPolicyMessageInput = clientPolicy.message
                        clientPolicyUrlInput = clientPolicy.updateUrl.ifBlank { ClientVersionPolicy.DEFAULT_UPDATE_URL }
                        showClientPolicyDialog = true
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showClientPolicyDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSavingClientPolicy) showClientPolicyDialog = false },
            title = {
                Text(
                    localizedText("Kebijakan Versi Minimum Aplikasi", "Minimum App Version Policy"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = localizedText(
                            "Versi terpasang saat ini: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}). Klien dengan versionCode di bawah batas minimum akan diminta memperbarui aplikasi sebelum masuk.",
                            "Installed version: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}). Clients below minSupportedVersionCode will be prompted to update before signing in."
                        ),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = minVersionInput,
                        onValueChange = { minVersionInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text(localizedText("minSupportedVersionCode *", "minSupportedVersionCode *"), fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_client_policy_min_version")
                    )
                    OutlinedTextField(
                        value = latestVersionInput,
                        onValueChange = { latestVersionInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text(localizedText("latestVersionCode *", "latestVersionCode *"), fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_client_policy_latest_version")
                    )
                    OutlinedTextField(
                        value = clientPolicyMessageInput,
                        onValueChange = { if (it.length <= 300) clientPolicyMessageInput = it },
                        label = { Text(localizedText("Pesan Pembaruan (maks 300)", "Update Message (max 300)"), fontSize = 12.sp) },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("input_client_policy_message")
                    )
                    OutlinedTextField(
                        value = clientPolicyUrlInput,
                        onValueChange = { clientPolicyUrlInput = it },
                        label = { Text(localizedText("URL Pembaruan (HTTPS) *", "Update URL (HTTPS) *"), fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_client_policy_url")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val minCode = minVersionInput.toIntOrNull()
                        val latestCode = latestVersionInput.toIntOrNull()
                        if (minCode == null || minCode < 1 || latestCode == null || latestCode < minCode) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(
                                    lang,
                                    "Masukkan versionCode angka yang valid (latest >= min >= 1).",
                                    "Enter valid integer versionCodes (latest >= min >= 1)."
                                ),
                                Toast.LENGTH_LONG
                            ).show()
                            return@Button
                        }
                        coroutineScope.launch {
                            isSavingClientPolicy = true
                            val res = systemConfigRepository.updateClientPolicy(
                                policy = ClientVersionPolicy(
                                    minSupportedVersionCode = minCode,
                                    latestVersionCode = latestCode,
                                    message = clientPolicyMessageInput,
                                    updateUrl = clientPolicyUrlInput
                                ),
                                actorId = currentUserProfile.id,
                                actorName = currentUserProfile.name.ifBlank { currentUserProfile.email },
                                context = context
                            )
                            isSavingClientPolicy = false
                            res.onSuccess { saved ->
                                auditRepository.logActivity(
                                    actorId = currentUserProfile.id,
                                    actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                                    actorRole = currentUserProfile.role,
                                    action = "UPDATE_CLIENT_POLICY",
                                    entityType = "SYSTEM_CONFIG",
                                    entityId = "client_policy",
                                    labId = "GLOBAL",
                                    details = "Mengatur kebijakan versi minimum klien: min=${saved.minSupportedVersionCode}, latest=${saved.latestVersionCode}"
                                )
                                showClientPolicyDialog = false
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Kebijakan versi aplikasi tersimpan!", "Client version policy saved!"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    SimlabStrings.localizeMessage(
                                        err.message,
                                        lang,
                                        "Gagal menyimpan kebijakan versi aplikasi.",
                                        "Failed to save client version policy."
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !isSavingClientPolicy,
                    colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                    modifier = Modifier.testTag("btn_save_client_policy")
                ) {
                    Text(if (isSavingClientPolicy) SimlabStrings.saving(lang) else SimlabStrings.save(lang))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClientPolicyDialog = false },
                    enabled = !isSavingClientPolicy
                ) {
                    Text(SimlabStrings.cancel(lang))
                }
            }
        )
    }
}
