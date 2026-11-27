package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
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
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabFocusTableButton
import com.example.ui.components.SimlabFocusTableDialog
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabSortToggleChip
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.SimlabViewModeToggle
import com.example.ui.components.TableHeaderCell
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
import com.example.util.ExcelExportHelper
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils
import java.text.SimpleDateFormat
import java.util.Locale

enum class AuditViewMode {
    TABLE,
    CARD
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuditTrailScreen(
    selectedLabId: String,
    auditRepository: AuditRepository,
    userProfile: UserProfile?
) {
    val context = LocalContext.current
    var selectedActionFilter by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(RecordSortOrder.NEWEST) }
    var viewMode by remember { mutableStateOf(AuditViewMode.TABLE) }
    var selectedLogForDetail by remember { mutableStateOf<AuditLog?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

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

    val actionFilters = remember { listOf("LOGIN", "LOGOUT", "CREATE", "UPDATE", "DELETE", "APPROVE", "REJECT", "RETURN", "CLEAR") }
    val actionCounts = remember(auditLogs, actionFilters) {
        actionFilters.associateWith { action ->
            auditLogs.count { it.action.contains(action, ignoreCase = true) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        SimlabPageHeader(
            title = "Riwayat Aktivitas & Audit",
            leadingIcon = Icons.Default.History,
            trailingContent = {
                OutlinedButton(
                    onClick = { showExportCategoryDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF10B981)),
                    modifier = Modifier.heightIn(min = 40.dp).testTag("btn_export_audit_excel")
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ekspor", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        )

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
            actionFilters.forEach { action ->
                ConditionFilterChip(
                    label = action,
                    count = actionCounts[action] ?: 0,
                    isSelected = selectedActionFilter == action,
                    onClick = { selectedActionFilter = if (selectedActionFilter == action) null else action }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${filteredLogs.size} Log",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                SimlabSortToggleChip(
                    sortOrder = sortOrder,
                    onToggle = { sortOrder = sortOrder.toggled() },
                    testTag = "btn_sort_audit"
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filteredLogs.isNotEmpty()) {
                    SimlabFocusTableButton(
                        onClick = { showFocusTableDialog = true },
                        testTag = "btn_focus_audit_table"
                    )
                }
                SimlabViewModeToggle(
                    isTableMode = viewMode == AuditViewMode.TABLE,
                    onModeChange = { isTable -> viewMode = if (isTable) AuditViewMode.TABLE else AuditViewMode.CARD }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val contentState = when {
            filteredLogs.isEmpty() -> 0
            viewMode == AuditViewMode.TABLE -> 1
            else -> 2
        }

        AnimatedContent(
            targetState = contentState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "audit_view_mode"
        ) { state ->
            when (state) {
                0 -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    SimlabEmptyState(
                        icon = Icons.Default.History,
                        title = "Belum Ada Log",
                        subtitle = "Belum ada aktivitas pada filter ini."
                    )
                }
                1 -> AuditDataTable(
                    logs = filteredLogs,
                    dateFormat = dateFormat,
                    modifier = Modifier.fillMaxSize(),
                    onSelectLog = { selectedLogForDetail = it }
                )
                else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simlabAdaptiveGridRows(
                            items = filteredLogs,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "audit",
                            keySelector = { it.id }
                        ) { log, _ ->
                            AuditItemCard(
                                log = log,
                                dateFormat = dateFormat,
                                onClick = { selectedLogForDetail = log }
                            )
                        }
                        item(key = "audit_bottom_spacer") { Spacer(modifier = Modifier.height(60.dp)) }
                    }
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
                Button(onClick = { selectedLogForDetail = null }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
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

    if (showFocusTableDialog) {
        SimlabFocusTableDialog(
            title = "Mode Fokus • Riwayat Aktivitas & Audit",
            countLabel = "${filteredLogs.size} Log Ditampilkan",
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTableDialog = false }
        ) {
            AuditDataTable(
                logs = filteredLogs,
                dateFormat = dateFormat,
                isWideMode = isFocusWideMode,
                isFocusMode = true,
                modifier = Modifier.fillMaxSize(),
                onSelectLog = { selectedLogForDetail = it }
            )
        }
    }
}

@Composable
fun AuditDataTable(
    logs: List<AuditLog>,
    dateFormat: SimpleDateFormat,
    modifier: Modifier = Modifier,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    onSelectLog: (AuditLog) -> Unit
) {
    val horizontalScrollState = rememberScrollState()
    val wScale = if (isWideMode) 1.25f else 1f
    val colTime = 160.dp * wScale
    val colActor = 175.dp * wScale
    val colRole = 115.dp * wScale
    val colAction = 140.dp * wScale
    val colEntity = 120.dp * wScale
    val colLab = 95.dp * wScale
    val colDetails = 280.dp * wScale
    val colDetailBtn = 90.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScrollState)
        ) {
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell(text = "WAKTU", width = colTime)
                TableHeaderCell(text = "AKTOR", width = colActor)
                TableHeaderCell(text = "PERAN", width = colRole)
                TableHeaderCell(text = "AKSI", width = colAction)
                TableHeaderCell(text = "ENTITAS", width = colEntity)
                TableHeaderCell(text = "LAB", width = colLab)
                TableHeaderCell(text = "RINCIAN AKTIVITAS", width = colDetails)
                TableHeaderCell(text = "DETAIL", width = colDetailBtn)
            }

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(logs, key = { _, item -> item.id }) { index, log ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }
                    val dateStr = log.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "-"

                    Row(
                        modifier = Modifier
                            .animateItem()
                            .background(rowBg)
                            .border(width = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            .clickable { onSelectLog(log) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(colTime).padding(end = 8.dp)) {
                            Text(
                                text = dateStr,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(modifier = Modifier.width(colActor).padding(end = 8.dp)) {
                            Text(
                                text = log.actorName.ifBlank { "-" },
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(modifier = Modifier.width(colRole).padding(end = 8.dp)) {
                            SimlabStatusBadge(text = log.actorRole, variant = BadgeVariant.PURPLE)
                        }
                        Box(modifier = Modifier.width(colAction).padding(end = 8.dp)) {
                            Text(
                                text = log.action,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(modifier = Modifier.width(colEntity).padding(end = 8.dp)) {
                            Text(
                                text = log.entityType,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(modifier = Modifier.width(colLab).padding(end = 8.dp)) {
                            Text(
                                text = log.labId.ifBlank { "ALL" },
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Box(modifier = Modifier.width(colDetails).padding(end = 10.dp)) {
                            Text(
                                text = log.details,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                maxLines = if (isWideMode) 3 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(colDetailBtn)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable { onSelectLog(log) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Rincian Log",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Lihat",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(if (isFocusMode) 16.dp else 64.dp)) }
            }
        }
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
                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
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
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(text = log.labId, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
