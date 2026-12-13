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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.data.model.UserRole
import com.example.data.repository.AppLanguage
import com.example.data.repository.AuditRepository
import com.example.data.repository.DefaultListViewMode
import com.example.domain.AccessAction
import com.example.domain.AccessPolicy
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DetailRow
import com.example.ui.components.ExcelCategoryExportDialog
import com.example.ui.components.ExcelExportCategoryOption
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabFocusTableButton
import com.example.ui.components.SimlabFocusTableDialog
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabSortMenuChip
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.SimlabViewModeToggle
import com.example.ui.components.TableHeaderCell
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.shortLabelFor
import com.example.util.ExcelExportHelper
import com.example.util.OperationalSortOption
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
    userProfile: UserProfile?,
    defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedActionFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(OperationalSortOption.NEWEST) }
    var viewMode by remember(defaultViewMode) {
        mutableStateOf(
            if (defaultViewMode == DefaultListViewMode.CARDS) AuditViewMode.CARD else AuditViewMode.TABLE
        )
    }
    var selectedLogForDetail by remember { mutableStateOf<AuditLog?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

    val isPersonalOnly = remember(userProfile) { AccessPolicy.isPersonalAuditOnly(userProfile) }
    val canExportAudit = remember(userProfile) { AccessPolicy.canAct(AccessAction.EXPORT_AUDIT_LOGS, userProfile) }
    val scopedAllowedLabs = remember(userProfile) {
        when {
            userProfile == null -> emptyList()
            userProfile.isPermanentCreatorWeb -> null
            else -> userProfile.assignedLabIds.filter { it.isNotBlank() && it != "ALL" && it != "GLOBAL" }
        }
    }
    val actorIdFilter = remember(userProfile, scopedAllowedLabs, isPersonalOnly) {
        when {
            userProfile == null -> "__NONE__"
            userProfile.isPermanentCreatorWeb -> null
            isPersonalOnly -> userProfile.id.ifBlank { "__NONE__" }
            !scopedAllowedLabs.isNullOrEmpty() -> null
            else -> userProfile.id.ifBlank { "__NONE__" }
        }
    }
    val auditLogs by auditRepository.observeAuditLogs(
        labIdFilter = selectedLabId,
        actorIdFilter = actorIdFilter,
        allowedLabIds = scopedAllowedLabs
    ).collectAsStateWithLifecycle(initialValue = emptyList())
    val dateLocale = if (lang == AppLanguage.ENGLISH) Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    val dateFormat = remember(lang) { SimpleDateFormat("dd MMM yyyy • HH:mm:ss", dateLocale) }

    val filteredLogs = remember(auditLogs, searchQuery, selectedActionFilter, sortOption) {
        val distinctLogs = auditLogs.distinctBy { it.id }
        val q = searchQuery.trim()
        val filtered = distinctLogs.filter { log ->
            val matchAction = selectedActionFilter == null || log.action.contains(selectedActionFilter!!, ignoreCase = true)
            val matchQuery = q.isBlank() ||
                log.actorName.contains(q, ignoreCase = true) ||
                log.action.contains(q, ignoreCase = true) ||
                log.entityType.contains(q, ignoreCase = true) ||
                log.labId.contains(q, ignoreCase = true) ||
                log.details.contains(q, ignoreCase = true) ||
                log.id.contains(q, ignoreCase = true)
            matchAction && matchQuery
        }
        RecordSortUtils.sortAuditLogs(filtered, sortOption)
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

        val headerTitle = if (isPersonalOnly) {
            SimlabStrings.pick(lang, "Aktivitas Saya", "My Activity")
        } else {
            SimlabStrings.pick(lang, "Riwayat Aktivitas & Audit", "Activity & Audit Trail")
        }
        SimlabPageHeader(
            title = headerTitle,
            leadingIcon = Icons.Default.History,
            trailingContent = if (canExportAudit) {
                {
                    OutlinedButton(
                        onClick = { showExportCategoryDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF10B981)),
                        modifier = Modifier.heightIn(min = 40.dp).testTag("btn_export_audit_excel")
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.pick(lang, "Ekspor", "Export"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else null
        )

        Spacer(modifier = Modifier.height(10.dp))

        SimlabSearchFilterBar(
            query = searchQuery,
            onQueryChanged = { searchQuery = it },
            placeholder = SimlabStrings.pick(lang, "Cari aktor, aksi, entitas, atau rincian...", "Search actor, action, entity, or details...")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConditionFilterChip(
                label = SimlabStrings.pick(lang, "Semua Aksi", "All Actions"),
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
                    text = SimlabStrings.pick(lang, "${filteredLogs.size} Log", "${filteredLogs.size} Logs"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_sort_audit"
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (auditLogs.isNotEmpty()) {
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
                        title = SimlabStrings.pick(lang, "Belum Ada Log", "No Logs Yet"),
                        subtitle = SimlabStrings.pick(lang, "Belum ada aktivitas pada filter ini.", "No activity recorded for this filter.")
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
            title = { Text(SimlabStrings.pick(lang, "Rincian Log Audit", "Audit Log Details"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow(SimlabStrings.pick(lang, "ID Log", "Log ID"), log.id)
                    DetailRow(SimlabStrings.pick(lang, "Nama Aktor", "Actor Name"), log.actorName)
                    DetailRow(SimlabStrings.pick(lang, "Peran Aktor", "Actor Role"), UserRole.fromCode(log.actorRole).shortLabelFor(lang))
                    DetailRow(SimlabStrings.pick(lang, "Jenis Aksi", "Action Type"), log.action)
                    DetailRow(SimlabStrings.pick(lang, "Entitas", "Entity"), log.entityType)
                    DetailRow(SimlabStrings.labRoom(lang), log.labId.ifBlank { SimlabStrings.allLabRooms(lang) })
                    DetailRow(SimlabStrings.pick(lang, "Waktu Kejadian", "Timestamp"), dateStr)
                    DetailRow(SimlabStrings.pick(lang, "Rincian Perubahan", "Change Details"), log.details)
                }
            },
            confirmButton = {
                Button(onClick = { selectedLogForDetail = null }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                    Text(SimlabStrings.close(lang))
                }
            }
        )
    }

    if (showExportCategoryDialog) {
        val exportOptions = remember(filteredLogs, lang) {
            listOf(
                ExcelExportCategoryOption(
                    "ALL",
                    SimlabStrings.pick(lang, "Semua Log Tampil", "All Visible Logs"),
                    SimlabStrings.pick(lang, "Seluruh catatan audit sesuai filter aktif", "All audit records matching the active filter"),
                    filteredLogs.size
                ),
                ExcelExportCategoryOption(
                    "CREATE",
                    SimlabStrings.pick(lang, "Aktivitas Pembuatan (CREATE)", "Creation Activities (CREATE)"),
                    SimlabStrings.pick(lang, "Penambahan aset, jadwal, dokumen, & master data", "Adding assets, schedules, documents, & master data"),
                    filteredLogs.count { it.action.contains("CREATE", ignoreCase = true) }
                ),
                ExcelExportCategoryOption(
                    "UPDATE",
                    SimlabStrings.pick(lang, "Aktivitas Perubahan (UPDATE / SWAP)", "Modification Activities (UPDATE / SWAP)"),
                    SimlabStrings.pick(lang, "Pembaruan data & pergantian kelas/jadwal", "Data updates & class/schedule swaps"),
                    filteredLogs.count { it.action.contains("UPDATE", ignoreCase = true) || it.action.contains("SWAP", ignoreCase = true) }
                ),
                ExcelExportCategoryOption(
                    "DELETE",
                    SimlabStrings.pick(lang, "Aktivitas Penghapusan (DELETE / CLEAR)", "Deletion Activities (DELETE / CLEAR)"),
                    SimlabStrings.pick(lang, "Penghapusan data atau pembersihan sistem", "Data deletion or system cleanup"),
                    filteredLogs.count { it.action.contains("DELETE", ignoreCase = true) || it.action.contains("CLEAR", ignoreCase = true) }
                ),
                ExcelExportCategoryOption(
                    "WORKFLOW",
                    SimlabStrings.pick(lang, "Persetujuan, Pengembalian & Perbaikan", "Approvals, Returns & Repairs"),
                    SimlabStrings.pick(lang, "Approve, Reject, Complete, Return, & Status Laporan", "Approve, Reject, Complete, Return, & Report Status"),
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
                    SimlabStrings.pick(lang, "Autentikasi (LOGIN / LOGOUT)", "Authentication (LOGIN / LOGOUT)"),
                    SimlabStrings.pick(lang, "Riwayat masuk & keluar sesi pengguna", "User session sign-in & sign-out history"),
                    filteredLogs.count { it.action.contains("LOGIN", ignoreCase = true) || it.action.contains("LOGOUT", ignoreCase = true) }
                )
            )
        }
        ExcelCategoryExportDialog(
            title = SimlabStrings.pick(lang, "Ekspor Excel Log Audit", "Export Audit Logs to Excel"),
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
                    actorName = userProfile?.name ?: SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager"),
                    categoryLabel = if (chosen.key == "ALL") null else chosen.label,
                    language = lang
                )
                if (result.isSuccess) {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(lang, "Berkas Excel Audit (${chosen.label}) berhasil dibuat!", "Audit Excel file (${chosen.label}) created!"),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    val errMsg = SimlabStrings.localizeMessage(result.exceptionOrNull()?.message, lang)
                    Toast.makeText(context, SimlabStrings.pick(lang, "Gagal ekspor: $errMsg", "Export failed: $errMsg"), Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    if (showFocusTableDialog) {
        SimlabFocusTableDialog(
            title = SimlabStrings.pick(lang, "Mode Fokus • Log Audit", "Focus Mode • Audit Trail"),
            countLabel = SimlabStrings.pick(lang, "${filteredLogs.size} Log", "${filteredLogs.size} Logs"),
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTableDialog = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = SimlabStrings.pick(lang, "Cari aktor, aksi, atau rincian...", "Search actor, action, or details..."),
            filterContent = {
                ConditionFilterChip(
                    label = SimlabStrings.pick(lang, "Semua Aksi", "All Actions"),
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
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_audit"
                )
            },
            isTableView = viewMode == AuditViewMode.TABLE,
            onViewModeChange = { isTable -> viewMode = if (isTable) AuditViewMode.TABLE else AuditViewMode.CARD }
        ) {
            if (filteredLogs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.History,
                        title = SimlabStrings.pick(lang, "Belum Ada Log", "No Logs Yet"),
                        subtitle = SimlabStrings.pick(lang, "Ubah filter atau kata kunci.", "Adjust filters or keywords.")
                    )
                }
            } else if (viewMode == AuditViewMode.TABLE) {
                AuditDataTable(
                    logs = filteredLogs,
                    dateFormat = dateFormat,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    modifier = Modifier.fillMaxSize(),
                    onSelectLog = { selectedLogForDetail = it }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        simlabAdaptiveGridRows(
                            items = filteredLogs,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_audit",
                            keySelector = { it.id }
                        ) { log, _ ->
                            AuditItemCard(
                                log = log,
                                dateFormat = dateFormat,
                                onClick = { selectedLogForDetail = log }
                            )
                        }
                        item(key = "focus_audit_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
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
    val lang = LocalAppLanguage.current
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
                TableHeaderCell(text = SimlabStrings.pick(lang, "WAKTU", "TIMESTAMP"), width = colTime)
                TableHeaderCell(text = SimlabStrings.pick(lang, "AKTOR", "ACTOR"), width = colActor)
                TableHeaderCell(text = SimlabStrings.pick(lang, "PERAN", "ROLE"), width = colRole)
                TableHeaderCell(text = SimlabStrings.pick(lang, "AKSI", "ACTION"), width = colAction)
                TableHeaderCell(text = SimlabStrings.pick(lang, "ENTITAS", "ENTITY"), width = colEntity)
                TableHeaderCell(text = SimlabStrings.labRoom(lang).uppercase(), width = colLab)
                TableHeaderCell(text = SimlabStrings.pick(lang, "RINCIAN AKTIVITAS", "ACTIVITY DETAILS"), width = colDetails)
                TableHeaderCell(text = SimlabStrings.pick(lang, "DETAIL", "DETAIL"), width = colDetailBtn)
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
                            SimlabStatusBadge(text = UserRole.fromCode(log.actorRole).shortLabelFor(lang), variant = BadgeVariant.PURPLE)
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
                                text = log.labId.ifBlank { SimlabStrings.all(lang) },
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
                                    contentDescription = SimlabStrings.pick(lang, "Rincian Log", "Log Details"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = SimlabStrings.pick(lang, "Lihat", "View"),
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
    val lang = LocalAppLanguage.current
    val dateStr = log.createdAt?.toDate()?.let { dateFormat.format(it) } ?: SimlabStrings.pick(lang, "Waktu aktivitas", "Activity time")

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
                        SimlabStatusBadge(text = UserRole.fromCode(log.actorRole).shortLabelFor(lang), variant = BadgeVariant.PURPLE)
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
                        text = SimlabStrings.pick(lang, "Aksi: ${log.action}", "Action: ${log.action}"),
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
