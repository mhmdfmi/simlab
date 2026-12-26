package com.example.ui.screens.governance

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.application.SimlabAppUiState
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.BackupRestoreMode
import com.example.data.repository.governance.DataGovernanceRepository
import com.example.domain.governance.BackupSerializer
import com.example.domain.governance.SimlabBackupBundle
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.SimlabUniformStatGrid
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.localizedText
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupRestoreScreen(
    currentUserProfile: UserProfile?,
    uiState: SimlabAppUiState,
    dataGovernanceRepository: DataGovernanceRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    if (currentUserProfile?.isPermanentCreatorWeb != true) {
        CreatorOnlyAccessGuard()
        return
    }

    var isBusy by remember { mutableStateOf(false) }
    var pendingRestoreBundle by remember { mutableStateOf<SimlabBackupBundle?>(null) }
    var selectedMode by remember { mutableStateOf(BackupRestoreMode.MERGE_SAFE) }
    var lastStatusNote by remember { mutableStateOf<String?>(null) }

    val totalRecords = remember(uiState) {
        uiState.sharedAssets.size + uiState.sharedBookings.size + uiState.sharedLoans.size +
            uiState.sharedReports.size + uiState.sharedMaintenanceTasks.size +
            uiState.sharedWorkstations.size + uiState.sharedConsumables.size + uiState.sharedShiftLogs.size +
            uiState.sharedProcurementRequests.size
    }

    val createBackupJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isBusy = true
        scope.launch {
            val actorName = currentUserProfile.name.ifBlank { currentUserProfile.email }
            val writeRes = withContext(Dispatchers.IO) {
                runCatching {
                    val bundle = BackupSerializer.buildBundle(
                        exportedBy = actorName,
                        labs = uiState.allLabs,
                        categories = uiState.categories,
                        majors = uiState.majors,
                        classes = uiState.classes,
                        subjects = uiState.subjects,
                        personnel = uiState.personnel,
                        assets = uiState.sharedAssets,
                        workstations = uiState.sharedWorkstations,
                        consumables = uiState.sharedConsumables,
                        consumableLogs = uiState.sharedConsumableLogs,
                        bookings = uiState.sharedBookings,
                        loans = uiState.sharedLoans,
                        damageReports = uiState.sharedReports,
                        maintenanceTasks = uiState.sharedMaintenanceTasks,
                        shiftLogs = uiState.sharedShiftLogs,
                        announcements = uiState.sharedAnnouncements,
                        procurementRequests = uiState.sharedProcurementRequests
                    )
                    val json = BackupSerializer.toJson(bundle)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(StandardCharsets.UTF_8))
                    } ?: error("Tidak dapat membuka berkas tujuan.")
                    bundle.totalRecordCount
                }
            }
            isBusy = false
            writeRes.onSuccess { count ->
                auditRepository.logActivity(
                    actorId = currentUserProfile.id,
                    actorName = actorName.ifBlank { "Creator Web" },
                    actorRole = currentUserProfile.role,
                    action = "EXPORT_JSON_BACKUP",
                    entityType = "SYSTEM_BACKUP",
                    entityId = "json_snapshot",
                    labId = "ALL",
                    details = "Mengekspor cadangan JSON global ($count entri)"
                )
                val note = SimlabStrings.pick(
                    lang,
                    "Cadangan JSON berhasil disimpan ($count entri).",
                    "JSON backup saved successfully ($count records)."
                )
                lastStatusNote = note
                Toast.makeText(context, note, Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
            }
        }
    }

    val openBackupJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isBusy = true
        scope.launch {
            val parseRes = withContext(Dispatchers.IO) {
                runCatching {
                    val json = context.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().toString(StandardCharsets.UTF_8)
                    } ?: error("Tidak dapat membaca berkas JSON.")
                    BackupSerializer.fromJson(json).getOrThrow()
                }
            }
            isBusy = false
            parseRes.onSuccess { bundle ->
                pendingRestoreBundle = bundle
            }.onFailure { err ->
                Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
            }
        }
    }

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
            title = SimlabStrings.backupRestore(lang),
            subtitle = localizedText(
                "Cadangan JSON terstruktur, pemulihan database, dan ekspor Excel multi-sheet.",
                "Structured JSON snapshots, database restore, and global multi-sheet Excel export."
            ),
            leadingIcon = Icons.Default.Backup,
            trailingContent = {
                SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
            }
        )

        SimlabUniformStatGrid(
            stats = listOf(
                SimlabMiniStatItem(
                    title = SimlabStrings.assets(lang),
                    value = uiState.sharedAssets.size.toString(),
                    subtitle = "${uiState.sharedWorkstations.size} ${localizedText("unit PC", "PC units")}",
                    icon = Icons.Default.Backup,
                    accentColor = primary
                ),
                SimlabMiniStatItem(
                    title = localizedText("Total Operasional", "Operational Records"),
                    value = totalRecords.toString(),
                    subtitle = "${uiState.allLabs.size} ${SimlabStrings.labRooms(lang)}",
                    icon = Icons.Default.TableView,
                    accentColor = Color(0xFF0284C7)
                )
            )
        )

        // Card 1: Global Multi-Sheet Excel Export
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = localizedText("Ekspor Workbook Excel Global (.xlsx)", "Global Multi-Sheet Excel Export (.xlsx)"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = localizedText(
                        "Menghasilkan satu file Excel berisi 7 sheet lengkap: Inventaris Aset, Bahan Habis Pakai, Peminjaman Lab, Peminjaman Alat, Laporan Kerusakan, Perawatan, dan Log Shift Lab.",
                        "Generates one Excel workbook containing 7 complete sheets: Asset Inventory, Consumables, Lab Bookings, Equipment Loans, Damage Reports, Maintenance, and Shift Logbook."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
                Button(
                    onClick = {
                        isBusy = true
                        scope.launch {
                            val actorName = currentUserProfile.name.ifBlank { currentUserProfile.email }
                            val res = withContext(Dispatchers.IO) {
                                ExcelExportHelper.exportGlobalWorkbook(
                                    context = context,
                                    assets = uiState.sharedAssets,
                                    bookings = uiState.sharedBookings,
                                    loans = uiState.sharedLoans,
                                    reports = uiState.sharedReports,
                                    maintenanceTasks = uiState.sharedMaintenanceTasks,
                                    consumables = uiState.sharedConsumables,
                                    shiftLogs = uiState.sharedShiftLogs,
                                    actorName = actorName,
                                    language = lang
                                )
                            }
                            isBusy = false
                            res.onSuccess {
                                auditRepository.logActivity(
                                    actorId = currentUserProfile.id,
                                    actorName = actorName.ifBlank { "Creator Web" },
                                    actorRole = currentUserProfile.role,
                                    action = "EXPORT_GLOBAL_WORKBOOK",
                                    entityType = "SYSTEM_BACKUP",
                                    entityId = "global_xlsx",
                                    labId = "ALL",
                                    details = "Mengekspor workbook Excel global (${uiState.sharedAssets.size} aset, ${uiState.sharedBookings.size} jadwal)"
                                )
                            }.onFailure { err ->
                                Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_export_global_excel")
                ) {
                    com.example.ui.components.shared.SimlabButtonContent(
                        isLoading = isBusy,
                        loadingText = localizedText("Mengekspor...", "Exporting..."),
                        indicatorColor = Color.White
                    ) {
                        Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(localizedText("Ekspor Workbook Excel Global", "Export Global Excel Workbook"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        // Card 2: JSON Snapshot Backup & Restore
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = localizedText("Backup & Restore Snapshot JSON", "JSON Snapshot Backup & Restore"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = localizedText(
                        "Simpan salinan penuh master & operasional dalam format JSON melalui pemilih file sistem (SAF), atau pulihkan dari berkas cadangan SIMLAB.",
                        "Save a full JSON snapshot of master & operational records via Android Storage Access Framework, or restore from a SIMLAB backup file."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            createBackupJsonLauncher.launch("SIMLAB_Backup_$stamp.json")
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_backup_json_export")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(localizedText("Simpan JSON", "Save JSON"), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            openBackupJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_backup_json_restore")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(localizedText("Muat & Restore", "Load & Restore"), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        lastStatusNote?.let { note ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x1610B981))
                    .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(text = note, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    pendingRestoreBundle?.let { bundle ->
        val dateText = remember(bundle.exportedAtMs, lang) {
            val locale = if (lang == com.example.data.repository.shared.AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
            SimpleDateFormat("dd MMM yyyy, HH:mm", locale).format(Date(bundle.exportedAtMs))
        }
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingRestoreBundle = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFD97706))
                    Text(localizedText("Konfirmasi Restore Cadangan", "Confirm Backup Restore"), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = localizedText(
                            "Diekspor oleh ${bundle.exportedBy.ifBlank { "-" }} pada $dateText • Total ${bundle.totalRecordCount} entri.",
                            "Exported by ${bundle.exportedBy.ifBlank { "-" }} at $dateText • ${bundle.totalRecordCount} total records."
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = localizedText(
                            "Aset: ${bundle.assets.size} | Ruang Lab: ${bundle.labs.size} | Workstation: ${bundle.workstations.size} | Bahan Habis Pakai: ${bundle.consumables.size} | Peminjaman Lab: ${bundle.bookings.size} | Peminjaman Alat: ${bundle.loans.size} | Laporan Kerusakan: ${bundle.damageReports.size} | Perawatan: ${bundle.maintenanceTasks.size} | Log Shift: ${bundle.shiftLogs.size} | Pengajuan: ${bundle.procurementRequests.size}",
                            "Assets: ${bundle.assets.size} | Lab Rooms: ${bundle.labs.size} | Workstations: ${bundle.workstations.size} | Consumables: ${bundle.consumables.size} | Lab Bookings: ${bundle.bookings.size} | Equipment Loans: ${bundle.loans.size} | Damage Reports: ${bundle.damageReports.size} | Maintenance: ${bundle.maintenanceTasks.size} | Shift Logs: ${bundle.shiftLogs.size} | Requests: ${bundle.procurementRequests.size}"
                        ),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(localizedText("Mode Pemulihan:", "Restore Mode:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = selectedMode == BackupRestoreMode.MERGE_SAFE,
                            onClick = { selectedMode = BackupRestoreMode.MERGE_SAFE }
                        )
                        Column {
                            Text(localizedText("Gabung Aman (Lewati ID yang Ada)", "Safe Merge (Skip Existing IDs)"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(localizedText("Hanya menulis dokumen yang belum ada di Firestore.", "Only writes documents that do not yet exist in Firestore."), fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = selectedMode == BackupRestoreMode.OVERWRITE_RECORDS,
                            onClick = { selectedMode = BackupRestoreMode.OVERWRITE_RECORDS }
                        )
                        Column {
                            Text(localizedText("Timpa / Sinkronisasi Penuh", "Overwrite / Merge Updates"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(localizedText("Menimpa data dengan ID yang sama dari berkas cadangan.", "Updates matching document IDs from the backup file."), fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isBusy = true
                        scope.launch {
                            val actorName = currentUserProfile.name.ifBlank { currentUserProfile.email.ifBlank { "Creator Web" } }
                            val res = dataGovernanceRepository.restoreFromBackup(
                                bundle = bundle,
                                mode = selectedMode,
                                actorUid = currentUserProfile.id,
                                actorName = actorName
                            )
                            isBusy = false
                            res.onSuccess { summary ->
                                auditRepository.logActivity(
                                    actorId = currentUserProfile.id,
                                    actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                                    actorRole = currentUserProfile.role,
                                    action = "RESTORE_JSON_BACKUP",
                                    entityType = "SYSTEM_BACKUP",
                                    entityId = "json_restore",
                                    labId = "ALL",
                                    details = "Restore mode ${selectedMode.name}: ${summary.restoredCount} dipulihkan, ${summary.skippedCount} dilewati"
                                )
                                val msg = SimlabStrings.pick(
                                    lang,
                                    "Restore selesai: ${summary.restoredCount} dipulihkan, ${summary.skippedCount} dilewati.",
                                    "Restore completed: ${summary.restoredCount} restored, ${summary.skippedCount} skipped."
                                )
                                lastStatusNote = msg
                                pendingRestoreBundle = null
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706), contentColor = Color.White),
                    modifier = Modifier.testTag("btn_confirm_backup_restore")
                ) {
                    com.example.ui.components.shared.SimlabButtonContent(
                        isLoading = isBusy,
                        loadingText = localizedText("Memulihkan...", "Restoring..."),
                        indicatorColor = Color.White
                    ) {
                        Text(localizedText("Jalankan Restore", "Run Restore"))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreBundle = null }, enabled = !isBusy) {
                    Text(SimlabStrings.cancel(lang))
                }
            }
        )
    }
}

@Composable
internal fun CreatorOnlyAccessGuard() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = localizedText(
                "Akses ditolak. Fitur ini hanya tersedia untuk Creator Web Permanen.",
                "Access denied. This feature is restricted to Permanent Creator Web."
            ),
            color = Color(0xFFEF4444),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}
