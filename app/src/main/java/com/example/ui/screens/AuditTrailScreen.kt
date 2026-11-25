package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AuditLog
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DetailRow
import com.example.ui.components.ExcelCategoryExportDialog
import com.example.ui.components.ExcelExportCategoryOption
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.SimlabSortToggleChip
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.util.ExcelExportHelper
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AuditTrailScreen(
    selectedLabId: String,
    auditRepository: AuditRepository,
    userProfile: UserProfile?
) {
    val context = LocalContext.current
    var selectedActionFilter by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(RecordSortOrder.NEWEST) }
    var selectedLogForDetail by remember { mutableStateOf<AuditLog?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }

    val actorIdFilter = remember(userProfile) {
        when {
            userProfile == null -> "__NONE__"
            userProfile.isPermanentCreatorWeb -> null
            else -> userProfile.id.ifBlank { "__NONE__" }
        }
    }
    val auditLogs by auditRepository.observeAuditLogs(selectedLabId, actorIdFilter).collectAsState(initial = emptyList())
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy • HH:mm:ss", Locale.forLanguageTag("id-ID")) }

    val filteredLogs = remember(auditLogs, selectedActionFilter, sortOrder) {
        val distinctLogs = auditLogs.distinctBy { it.id }
        val filtered = distinctLogs.filter { log ->
            selectedActionFilter == null || log.action.contains(selectedActionFilter!!, ignoreCase = true)
        }
        RecordSortUtils.sortByTimestamp(filtered, sortOrder) { it.createdAt?.seconds ?: 0L }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Riwayat Aktivitas & Audit Trail",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (userProfile?.isPermanentCreatorWeb == true) {
                        "Rekam jejak seluruh aktivitas pengelola laboratorium secara global (Creator Web Permanen)"
                    } else {
                        "Rekam jejak aktivitas pribadi akun ${userProfile?.name ?: "Pengelola Lab"}"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = { showExportCategoryDialog = true },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF10B981)),
                modifier = Modifier.testTag("btn_export_audit_excel")
            ) {
                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ekspor Excel", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConditionFilterChip(
                label = "Semua Aksi",
                count = auditLogs.size,
                isSelected = selectedActionFilter == null,
                onClick = { selectedActionFilter = null }
            )
            listOf("LOGIN", "LOGOUT", "CREATE", "UPDATE", "DELETE", "APPROVE", "REJECT", "RETURN", "CLEAR").forEach { action ->
                val count = auditLogs.count { it.action.contains(action, ignoreCase = true) }
                ConditionFilterChip(
                    label = action,
                    count = count,
                    isSelected = selectedActionFilter == action,
                    onClick = { selectedActionFilter = action }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Menampilkan ${filteredLogs.size} Log Aktivitas",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            SimlabSortToggleChip(
                sortOrder = sortOrder,
                onToggle = { sortOrder = sortOrder.toggled() },
                testTag = "btn_sort_audit"
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Belum ada catatan aktivitas pada kategori ini.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isCompact = maxWidth < 380.dp
                val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                val rows = remember(filteredLogs, columns) { filteredLogs.chunked(columns) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(rows, key = { row -> row.joinToString("|") { it.id } }) { rowLogs ->
                        SimlabEqualHeightRow(rowItems = rowLogs, columns = columns, isCompact = isCompact) { log, _ ->
                            AuditItemCard(
                                log = log,
                                dateFormat = dateFormat,
                                onClick = { selectedLogForDetail = log }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(60.dp)) }
                }
            }
        }
    }

    selectedLogForDetail?.let { log ->
        val dateStr = log.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "-"
        AlertDialog(
            onDismissRequest = { selectedLogForDetail = null },
            title = { Text("Rincian Log Audit", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow("ID Log", log.id)
                    DetailRow("Nama Aktor", log.actorName)
                    DetailRow("Peran Aktor", log.actorRole)
                    DetailRow("Jenis Aksi", log.action)
                    DetailRow("Entitas", log.entityType)
                    DetailRow("Laboratorium", log.labId.ifBlank { "Semua Lab" })
                    DetailRow("Waktu Kejadian", dateStr)
                    DetailRow("Rincian Perubahan", log.details)
                }
            },
            confirmButton = {
                Button(onClick = { selectedLogForDetail = null }, colors = ButtonDefaults.buttonColors(containerColor = TealDark)) {
                    Text("Tutup")
                }
            }
        )
    }

    if (showExportCategoryDialog) {
        val exportOptions = remember(filteredLogs) {
            listOf(
                ExcelExportCategoryOption("ALL", "Semua Log Tampil", "Seluruh catatan audit sesuai filter aktif", filteredLogs.size),
                ExcelExportCategoryOption(
                    "CREATE",
                    "Aktivitas Pembuatan (CREATE)",
                    "Penambahan aset, jadwal, dokumen, & master data",
                    filteredLogs.count { it.action.contains("CREATE", ignoreCase = true) }
                ),
                ExcelExportCategoryOption(
                    "UPDATE",
                    "Aktivitas Perubahan (UPDATE / SWAP)",
                    "Pembaruan data & pergantian kelas/jadwal",
                    filteredLogs.count { it.action.contains("UPDATE", ignoreCase = true) || it.action.contains("SWAP", ignoreCase = true) }
                ),
                ExcelExportCategoryOption(
                    "DELETE",
                    "Aktivitas Penghapusan (DELETE / CLEAR)",
                    "Penghapusan data atau pembersihan sistem",
                    filteredLogs.count { it.action.contains("DELETE", ignoreCase = true) || it.action.contains("CLEAR", ignoreCase = true) }
                ),
                ExcelExportCategoryOption(
                    "WORKFLOW",
                    "Persetujuan, Pengembalian & Perbaikan",
                    "Approve, Reject, Complete, Return, & Status Laporan",
                    filteredLogs.count {
                        it.action.contains("APPROVE", ignoreCase = true) ||
                            it.action.contains("REJECT", ignoreCase = true) ||
                            it.action.contains("COMPLETE", ignoreCase = true) ||
                            it.action.contains("RETURN", ignoreCase = true) ||
                            it.action.contains("REPORT", ignoreCase = true)
                    }
                ),
                ExcelExportCategoryOption(
                    "AUTH",
                    "Autentikasi (LOGIN / LOGOUT)",
                    "Riwayat masuk & keluar sesi pengguna",
                    filteredLogs.count { it.action.contains("LOGIN", ignoreCase = true) || it.action.contains("LOGOUT", ignoreCase = true) }
                )
            )
        }
        ExcelCategoryExportDialog(
            title = "Ekspor Excel Log Audit",
            options = exportOptions,
            onDismiss = { showExportCategoryDialog = false },
            onExport = { chosen ->
                val exportRows = when (chosen.key) {
                    "CREATE" -> filteredLogs.filter { it.action.contains("CREATE", ignoreCase = true) }
                    "UPDATE" -> filteredLogs.filter { it.action.contains("UPDATE", ignoreCase = true) || it.action.contains("SWAP", ignoreCase = true) }
                    "DELETE" -> filteredLogs.filter { it.action.contains("DELETE", ignoreCase = true) || it.action.contains("CLEAR", ignoreCase = true) }
                    "WORKFLOW" -> filteredLogs.filter {
                        it.action.contains("APPROVE", ignoreCase = true) ||
                            it.action.contains("REJECT", ignoreCase = true) ||
                            it.action.contains("COMPLETE", ignoreCase = true) ||
                            it.action.contains("RETURN", ignoreCase = true) ||
                            it.action.contains("REPORT", ignoreCase = true)
                    }
                    "AUTH" -> filteredLogs.filter { it.action.contains("LOGIN", ignoreCase = true) || it.action.contains("LOGOUT", ignoreCase = true) }
                    else -> filteredLogs
                }
                showExportCategoryDialog = false
                val result = ExcelExportHelper.exportAuditLogsToExcel(
                    context = context,
                    logs = exportRows,
                    labFilter = selectedLabId,
                    actorName = userProfile?.name ?: "Pengelola Lab",
                    categoryLabel = if (chosen.key == "ALL") null else chosen.label
                )
                if (result.isSuccess) {
                    Toast.makeText(context, "Berkas Excel Audit (${chosen.label}) berhasil dibuat!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Gagal ekspor: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}

@Composable
fun AuditItemCard(
    log: AuditLog,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit
) {
    val dateStr = log.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Waktu aktivitas"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = log.actorName,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        SimlabStatusBadge(text = log.actorRole, variant = BadgeVariant.PURPLE)
                    }

                    if (log.labId.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .background(Color(0x200F766E), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(text = log.labId, color = TealLight, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = log.details,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Aksi: ${log.action}",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = dateStr,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
