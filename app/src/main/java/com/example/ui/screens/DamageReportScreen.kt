package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.DamageReportRepository
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DamageReportDialogHost
import com.example.ui.components.DamageReportItemCard
import com.example.ui.components.ReportDataTable
import com.example.ui.components.ReportStatMiniCard
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabSortToggleChip
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.theme.TealDark
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils
import kotlinx.coroutines.flow.emptyFlow

enum class ReportViewMode {
    TABLE,
    CARD
}

@Composable
fun DamageReportScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    damageReportRepository: DamageReportRepository,
    auditRepository: AuditRepository,
    sharedReports: List<DamageReport>? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
    }
    val scopedLabs = remember(labs, userProfile) {
        MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(RecordSortOrder.NEWEST) }
    var viewMode by remember { mutableStateOf(ReportViewMode.TABLE) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var reportToViewDetail by remember { mutableStateOf<DamageReport?>(null) }
    var pendingStatusUpdate by remember { mutableStateOf<Triple<DamageReport, DamageReportStatus, String>?>(null) }
    var reportToDelete by remember { mutableStateOf<DamageReport?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }

    val reportsFallbackFlow = remember(sharedReports == null, selectedLabId, allowedLabIds, damageReportRepository) {
        if (sharedReports != null) emptyFlow() else damageReportRepository.observeReports(selectedLabId, allowedLabIds)
    }
    val observedReports by reportsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val reports = remember(sharedReports, observedReports, selectedLabId, userProfile, labs) {
        val base = if (sharedReports != null) {
            if (selectedLabId.isBlank() || selectedLabId == "ALL") sharedReports
            else sharedReports.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
        } else observedReports
        MultiMajorScopePolicy.filterScopedReports(base, userProfile, labs)
    }

    val filteredReports = remember(reports, searchQuery, selectedStatusFilter, sortOrder) {
        val base = reports.filter { report ->
            val matchesQuery = searchQuery.isBlank() ||
                report.assetName.contains(searchQuery, ignoreCase = true) ||
                report.description.contains(searchQuery, ignoreCase = true) ||
                report.reporterName.contains(searchQuery, ignoreCase = true) ||
                report.id.contains(searchQuery, ignoreCase = true)
            val matchesStatus = selectedStatusFilter == null || report.status == selectedStatusFilter
            matchesQuery && matchesStatus
        }
        RecordSortUtils.sortByTimestamp(base, sortOrder) { it.createdAt?.seconds ?: 0L }
    }

    val totalCount = reports.size
    val pendingCount = reports.count { it.status == DamageReportStatus.PENDING.code }
    val inRepairCount = reports.count { it.status == DamageReportStatus.IN_REPAIR.code || it.status == DamageReportStatus.VERIFIED.code }
    val resolvedCount = reports.count { it.status == DamageReportStatus.RESOLVED.code }

    Scaffold(
        floatingActionButton = {
            if (scopedLabs.isNotEmpty() && userProfile?.banned != true) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = Color(0xFFDC2626),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_report")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Catat Kerusakan")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Laporan Kerusakan & Kendala Lab",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Pencatatan investigasi, tingkat urgensi (severity), dan tindak lanjut perbaikan sarana lab",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportStatMiniCard("Total Laporan", totalCount.toString(), Icons.Default.ReportProblem, Color(0xFFEF4444), Color(0x20EF4444))
                ReportStatMiniCard("Menunggu Verifikasi", pendingCount.toString(), Icons.Default.HourglassTop, Color(0xFFF59E0B), Color(0x20F59E0B))
                ReportStatMiniCard("Dalam Perbaikan", inRepairCount.toString(), Icons.Default.Construction, Color(0xFF8B5CF6), Color(0x208B5CF6))
                ReportStatMiniCard("Selesai Diperbaiki", resolvedCount.toString(), Icons.Default.CheckCircle, Color(0xFF10B981), Color(0x2010B981))
            }

            Spacer(modifier = Modifier.height(12.dp))

            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = "Cari nama alat/komponen, deskripsi kendala, atau pelapor..."
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip("Semua Laporan ($totalCount)", isSelected = selectedStatusFilter == null, onClick = { selectedStatusFilter = null })
                ConditionFilterChip(
                    "Baru / Menunggu ($pendingCount)",
                    isSelected = selectedStatusFilter == DamageReportStatus.PENDING.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.PENDING.code) null else DamageReportStatus.PENDING.code }
                )
                ConditionFilterChip(
                    "Diverifikasi",
                    isSelected = selectedStatusFilter == DamageReportStatus.VERIFIED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.VERIFIED.code) null else DamageReportStatus.VERIFIED.code }
                )
                ConditionFilterChip(
                    "Dalam Perbaikan ($inRepairCount)",
                    isSelected = selectedStatusFilter == DamageReportStatus.IN_REPAIR.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.IN_REPAIR.code) null else DamageReportStatus.IN_REPAIR.code }
                )
                ConditionFilterChip(
                    "Selesai ($resolvedCount)",
                    isSelected = selectedStatusFilter == DamageReportStatus.RESOLVED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.RESOLVED.code) null else DamageReportStatus.RESOLVED.code }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(6.dp).background(TealDark, CircleShape))
                    Text(
                        text = "Menampilkan ${filteredReports.size} Laporan",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SimlabSortToggleChip(
                    sortOrder = sortOrder,
                    onToggle = { sortOrder = sortOrder.toggled() },
                    testTag = "btn_sort_report"
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x1810B981))
                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable { showExportCategoryDialog = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Ekspor Excel", tint = Color(0xFF10B981), modifier = Modifier.size(15.dp))
                        Text("Ekspor Excel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(
                        Triple(ReportViewMode.TABLE, Icons.AutoMirrored.Filled.ViewList, "Tabel"),
                        Triple(ReportViewMode.CARD, Icons.Default.ViewAgenda, "Kartu")
                    ).forEach { (mode, icon, label) ->
                        val selected = viewMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) TealDark else Color.Transparent)
                                .clickable { viewMode = mode }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(icon, contentDescription = "Mode $label", tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (filteredReports.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Tidak ada laporan kerusakan yang sesuai filter.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            } else if (viewMode == ReportViewMode.TABLE) {
                ReportDataTable(
                    reports = filteredReports,
                    labs = labs,
                    userProfile = userProfile,
                    modifier = Modifier.weight(1f),
                    onViewDetail = { reportToViewDetail = it },
                    onUpdateStatus = { report, nextStatus, defaultAction ->
                        pendingStatusUpdate = Triple(report, nextStatus, defaultAction)
                    }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    val rows = remember(filteredReports, columns) { filteredReports.chunked(columns) }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(rows, key = { row -> row.joinToString("|") { it.id } }) { rowReports ->
                            SimlabEqualHeightRow(rowItems = rowReports, columns = columns, isCompact = isCompact) { report, compact ->
                                val matchedLab = labs.firstOrNull { it.code.equals(report.labId, ignoreCase = true) }
                                val canAct = if (matchedLab != null) userProfile?.hasLabScope(matchedLab) == true else userProfile?.hasLabScope(report.labId) == true
                                DamageReportItemCard(
                                    report = report,
                                    canAct = canAct,
                                    isCompact = compact,
                                    onViewDetail = { reportToViewDetail = report },
                                    onUpdateStatus = { nextStatus, action ->
                                        pendingStatusUpdate = Triple(report, nextStatus, action)
                                    }
                                )
                            }
                        }
                        item { Spacer(modifier = Modifier.height(84.dp)) }
                    }
                }
            }
        }
    }

    DamageReportDialogHost(
        context = context,
        coroutineScope = coroutineScope,
        userProfile = userProfile,
        labs = labs,
        scopedLabs = scopedLabs,
        selectedLabId = selectedLabId,
        filteredReports = filteredReports,
        damageReportRepository = damageReportRepository,
        auditRepository = auditRepository,
        showCreateDialog = showCreateDialog,
        reportToViewDetail = reportToViewDetail,
        pendingStatusUpdate = pendingStatusUpdate,
        reportToDelete = reportToDelete,
        showExportCategoryDialog = showExportCategoryDialog,
        onDismissCreate = { showCreateDialog = false },
        onDismissDetail = { reportToViewDetail = null },
        onRequestDelete = { reportToDelete = it },
        onDismissStatusUpdate = { pendingStatusUpdate = null },
        onDismissDelete = { reportToDelete = null },
        onDismissExport = { showExportCategoryDialog = false }
    )
}
