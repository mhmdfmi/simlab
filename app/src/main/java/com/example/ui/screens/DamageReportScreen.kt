package com.example.ui.screens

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabFocusTableButton
import com.example.ui.components.SimlabFocusTableDialog
import com.example.ui.components.SimlabMiniStatItem
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabSortToggleChip
import com.example.ui.components.SimlabUniformStatGrid
import com.example.ui.components.SimlabViewModeToggle
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils
import kotlinx.coroutines.flow.emptyFlow

enum class ReportViewMode {
    TABLE,
    CARD
}

@OptIn(ExperimentalLayoutApi::class)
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
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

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
    val pendingCount = remember(reports) { reports.count { it.status == DamageReportStatus.PENDING.code } }
    val inRepairCount = remember(reports) { reports.count { it.status == DamageReportStatus.IN_REPAIR.code || it.status == DamageReportStatus.VERIFIED.code } }
    val resolvedCount = remember(reports) { reports.count { it.status == DamageReportStatus.RESOLVED.code } }

    val statItems = remember(totalCount, pendingCount, inRepairCount, resolvedCount) {
        listOf(
            SimlabMiniStatItem("Total Laporan", totalCount.toString(), "Semua", Icons.Default.ReportProblem, Color(0xFFEF4444)),
            SimlabMiniStatItem("Menunggu", pendingCount.toString(), "Baru", Icons.Default.HourglassTop, Color(0xFFF59E0B)),
            SimlabMiniStatItem("Perbaikan", inRepairCount.toString(), "Servis", Icons.Default.Construction, Color(0xFF8B5CF6)),
            SimlabMiniStatItem("Selesai", resolvedCount.toString(), "Normal", Icons.Default.CheckCircle, Color(0xFF10B981))
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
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
            Spacer(modifier = Modifier.height(12.dp))

            SimlabPageHeader(
                title = "Laporan Kerusakan",
                leadingIcon = Icons.Default.ReportProblem
            )

            Spacer(modifier = Modifier.height(12.dp))

            SimlabUniformStatGrid(stats = statItems)

            Spacer(modifier = Modifier.height(12.dp))

            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = "Cari alat atau pelapor..."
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
                    Box(modifier = Modifier.size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                    Text(
                        text = "${filteredReports.size} Laporan",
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

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x1810B981))
                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable { showExportCategoryDialog = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Ekspor Excel", tint = Color(0xFF10B981), modifier = Modifier.size(15.dp))
                        Text("Ekspor Excel", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredReports.isNotEmpty()) {
                        SimlabFocusTableButton(
                            onClick = { showFocusTableDialog = true },
                            testTag = "btn_focus_report_table"
                        )
                    }
                    SimlabViewModeToggle(
                        isTableMode = viewMode == ReportViewMode.TABLE,
                        onModeChange = { isTable -> viewMode = if (isTable) ReportViewMode.TABLE else ReportViewMode.CARD }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val contentState = when {
                filteredReports.isEmpty() -> 0
                viewMode == ReportViewMode.TABLE -> 1
                else -> 2
            }

            AnimatedContent(
                targetState = contentState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "report_view_mode"
            ) { state ->
                when (state) {
                    0 -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        SimlabEmptyState(
                            icon = Icons.Default.ReportProblem,
                            title = "Tidak Ada Laporan",
                            subtitle = "Ubah filter atau kata kunci pencarian.",
                            accentColor = Color(0xFFEF4444)
                        )
                    }
                    1 -> ReportDataTable(
                        reports = filteredReports,
                        labs = labs,
                        userProfile = userProfile,
                        modifier = Modifier.fillMaxSize(),
                        onViewDetail = { reportToViewDetail = it },
                        onUpdateStatus = { report, nextStatus, defaultAction ->
                            pendingStatusUpdate = Triple(report, nextStatus, defaultAction)
                        }
                    )
                    else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isCompact = maxWidth < 380.dp
                        val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            simlabAdaptiveGridRows(
                                items = filteredReports,
                                columns = columns,
                                isCompact = isCompact,
                                keyPrefix = "rep",
                                keySelector = { it.id }
                            ) { report, compact ->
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
                            item(key = "rep_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                        }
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

    if (showFocusTableDialog) {
        SimlabFocusTableDialog(
            title = "Mode Fokus • Laporan Kerusakan",
            countLabel = "${filteredReports.size} Laporan Ditampilkan",
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTableDialog = false }
        ) {
            ReportDataTable(
                reports = filteredReports,
                labs = labs,
                userProfile = userProfile,
                isWideMode = isFocusWideMode,
                isFocusMode = true,
                modifier = Modifier.fillMaxSize(),
                onViewDetail = { reportToViewDetail = it },
                onUpdateStatus = { report, nextStatus, defaultAction ->
                    pendingStatusUpdate = Triple(report, nextStatus, defaultAction)
                }
            )
        }
    }
}
