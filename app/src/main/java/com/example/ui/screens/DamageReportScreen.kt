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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.model.Asset
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LoanStatus
import com.example.data.model.UserProfile
import com.example.data.model.WorkstationUnit
import com.example.data.repository.AuditRepository
import com.example.data.repository.DamageReportRepository
import com.example.data.repository.DefaultListViewMode
import com.example.domain.AccessAction
import com.example.domain.AccessPolicy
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
import com.example.ui.components.SimlabSortMenuChip
import com.example.ui.components.SimlabUniformStatGrid
import com.example.ui.components.SimlabViewModeToggle
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.util.OperationalSortOption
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
    sharedReports: List<DamageReport>? = null,
    sharedAssets: List<Asset>? = null,
    sharedWorkstations: List<WorkstationUnit> = emptyList(),
    sharedLoans: List<EquipmentLoan> = emptyList(),
    prefilledAsset: Asset? = null,
    onConsumePrefilledAsset: () -> Unit = {},
    defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE,
    isReadOnlyMaintenance: Boolean = false
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()

    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
    }
    val scopedLabs = remember(labs, userProfile) {
        MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(OperationalSortOption.NEWEST) }
    var viewMode by remember(defaultViewMode) {
        mutableStateOf(
            if (defaultViewMode == DefaultListViewMode.CARDS) ReportViewMode.CARD else ReportViewMode.TABLE
        )
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingCreateAsset by remember { mutableStateOf<Asset?>(null) }
    var reportToViewDetail by remember { mutableStateOf<DamageReport?>(null) }
    var pendingStatusUpdate by remember { mutableStateOf<Triple<DamageReport, DamageReportStatus, String>?>(null) }
    var reportToDelete by remember { mutableStateOf<DamageReport?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

    LaunchedEffect(prefilledAsset, isReadOnlyMaintenance) {
        if (prefilledAsset != null) {
            if (!isReadOnlyMaintenance) {
                pendingCreateAsset = prefilledAsset
                showCreateDialog = true
            }
            onConsumePrefilledAsset()
        }
    }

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
    val scopedAssets = remember(sharedAssets, userProfile, labs) {
        sharedAssets?.let { MultiMajorScopePolicy.filterScopedAssets(it, userProfile, labs) } ?: emptyList()
    }
    val activeLoans = remember(sharedLoans) {
        sharedLoans.filter {
            it.status == LoanStatus.BORROWED.code ||
                it.status == LoanStatus.OVERDUE.code ||
                it.status == LoanStatus.PARTIALLY_RETURNED.code
        }
    }

    val filteredReports = remember(reports, searchQuery, selectedStatusFilter, sortOption) {
        val base = reports.filter { report ->
            val matchesQuery = searchQuery.isBlank() ||
                report.assetName.contains(searchQuery, ignoreCase = true) ||
                report.description.contains(searchQuery, ignoreCase = true) ||
                report.reporterName.contains(searchQuery, ignoreCase = true) ||
                report.id.contains(searchQuery, ignoreCase = true) ||
                report.targetUnitLabels.any { it.contains(searchQuery, ignoreCase = true) }
            val matchesStatus = selectedStatusFilter == null || report.status == selectedStatusFilter
            matchesQuery && matchesStatus
        }
        RecordSortUtils.sortReports(base, sortOption)
    }

    val totalCount = reports.size
    val pendingCount = remember(reports) { reports.count { it.status == DamageReportStatus.PENDING.code } }
    val inRepairCount = remember(reports) { reports.count { it.status == DamageReportStatus.IN_REPAIR.code || it.status == DamageReportStatus.VERIFIED.code } }
    val resolvedCount = remember(reports) { reports.count { it.status == DamageReportStatus.RESOLVED.code } }
    val rejectedCount = remember(reports) { reports.count { it.status == DamageReportStatus.REJECTED.code } }

    val statItems = remember(totalCount, pendingCount, inRepairCount, resolvedCount, lang) {
        listOf(
            SimlabMiniStatItem(SimlabStrings.pick(lang, "Total Laporan", "Total Reports"), totalCount.toString(), SimlabStrings.all(lang), Icons.Default.ReportProblem, Color(0xFFEF4444)),
            SimlabMiniStatItem(DamageReportStatus.PENDING.labelFor(lang), pendingCount.toString(), SimlabStrings.pick(lang, "Baru", "New"), Icons.Default.HourglassTop, Color(0xFFF59E0B)),
            SimlabMiniStatItem(SimlabStrings.pick(lang, "Perbaikan", "In Repair"), inRepairCount.toString(), SimlabStrings.pick(lang, "Proses", "Active"), Icons.Default.Construction, Color(0xFF8B5CF6)),
            SimlabMiniStatItem(DamageReportStatus.RESOLVED.labelFor(lang), resolvedCount.toString(), SimlabStrings.pick(lang, "Normal", "Resolved"), Icons.Default.CheckCircle, Color(0xFF10B981))
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (scopedLabs.isNotEmpty() && userProfile?.banned != true && !isReadOnlyMaintenance) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = Color(0xFFDC2626),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_report")
                ) {
                    Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Catat Kerusakan", "Report Damage"))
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
                title = SimlabStrings.pick(lang, "Laporan Kerusakan", "Damage Reports"),
                leadingIcon = Icons.Default.ReportProblem
            )

            Spacer(modifier = Modifier.height(12.dp))

            SimlabUniformStatGrid(stats = statItems)

            Spacer(modifier = Modifier.height(12.dp))

            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = SimlabStrings.pick(lang, "Cari aset, pelapor, atau unit...", "Search asset, reporter, or unit...")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip(SimlabStrings.all(lang), count = totalCount, isSelected = selectedStatusFilter == null, onClick = { selectedStatusFilter = null })
                ConditionFilterChip(
                    DamageReportStatus.PENDING.labelFor(lang),
                    count = pendingCount,
                    isSelected = selectedStatusFilter == DamageReportStatus.PENDING.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.PENDING.code) null else DamageReportStatus.PENDING.code }
                )
                ConditionFilterChip(
                    DamageReportStatus.VERIFIED.labelFor(lang),
                    isSelected = selectedStatusFilter == DamageReportStatus.VERIFIED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.VERIFIED.code) null else DamageReportStatus.VERIFIED.code }
                )
                ConditionFilterChip(
                    DamageReportStatus.IN_REPAIR.labelFor(lang),
                    count = inRepairCount,
                    isSelected = selectedStatusFilter == DamageReportStatus.IN_REPAIR.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.IN_REPAIR.code) null else DamageReportStatus.IN_REPAIR.code }
                )
                ConditionFilterChip(
                    DamageReportStatus.RESOLVED.labelFor(lang),
                    count = resolvedCount,
                    isSelected = selectedStatusFilter == DamageReportStatus.RESOLVED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.RESOLVED.code) null else DamageReportStatus.RESOLVED.code }
                )
                ConditionFilterChip(
                    DamageReportStatus.REJECTED.labelFor(lang),
                    count = rejectedCount,
                    isSelected = selectedStatusFilter == DamageReportStatus.REJECTED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.REJECTED.code) null else DamageReportStatus.REJECTED.code }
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
                        text = SimlabStrings.pick(lang, "${filteredReports.size} Laporan", "${filteredReports.size} Reports"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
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
                        Icon(Icons.Default.Share, contentDescription = SimlabStrings.exportExcel(lang), tint = Color(0xFF10B981), modifier = Modifier.size(15.dp))
                        Text(SimlabStrings.exportExcel(lang), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (reports.isNotEmpty()) {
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
                            title = SimlabStrings.pick(lang, "Tidak Ada Laporan", "No Reports Found"),
                            subtitle = SimlabStrings.pick(lang, "Ubah filter atau kata kunci pencarian.", "Adjust your filter or search keywords."),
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
                            if (isReadOnlyMaintenance) {
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Mode pemeliharaan aktif: perubahan status dinonaktifkan.", "Maintenance mode active: status updates are disabled."),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                pendingStatusUpdate = Triple(report, nextStatus, defaultAction)
                            }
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
                                val canAct = !isReadOnlyMaintenance && AccessPolicy.canAct(
                                    action = AccessAction.APPROVE_DAMAGE_REPORT,
                                    userProfile = userProfile,
                                    targetLabId = report.labId,
                                    labs = labs
                                )
                                DamageReportItemCard(
                                    report = report,
                                    canAct = canAct,
                                    isCompact = compact,
                                    onViewDetail = { reportToViewDetail = report },
                                    onUpdateStatus = { nextStatus, action ->
                                        if (!isReadOnlyMaintenance) {
                                            pendingStatusUpdate = Triple(report, nextStatus, action)
                                        }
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
        initialAsset = pendingCreateAsset,
        labAssets = scopedAssets,
        sharedWorkstations = sharedWorkstations,
        activeLoans = activeLoans,
        onDismissCreate = {
            showCreateDialog = false
            pendingCreateAsset = null
        },
        onDismissDetail = { reportToViewDetail = null },
        onRequestDelete = { target ->
            if (isReadOnlyMaintenance) {
                Toast.makeText(
                    context,
                    SimlabStrings.pick(lang, "Mode pemeliharaan aktif: penghapusan dinonaktifkan.", "Maintenance mode active: deletion is disabled."),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                reportToDelete = target
            }
        },
        onDismissStatusUpdate = { pendingStatusUpdate = null },
        onDismissDelete = { reportToDelete = null },
        onDismissExport = { showExportCategoryDialog = false }
    )

    if (showFocusTableDialog) {
        SimlabFocusTableDialog(
            title = SimlabStrings.pick(lang, "Mode Fokus • Laporan Kerusakan", "Focus Mode • Damage Reports"),
            countLabel = SimlabStrings.pick(lang, "${filteredReports.size} Laporan", "${filteredReports.size} Reports"),
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTableDialog = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = SimlabStrings.pick(lang, "Cari aset atau pelapor...", "Search asset or reporter..."),
            filterContent = {
                ConditionFilterChip(SimlabStrings.all(lang), count = totalCount, isSelected = selectedStatusFilter == null, onClick = { selectedStatusFilter = null })
                ConditionFilterChip(
                    DamageReportStatus.PENDING.labelFor(lang),
                    count = pendingCount,
                    isSelected = selectedStatusFilter == DamageReportStatus.PENDING.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.PENDING.code) null else DamageReportStatus.PENDING.code }
                )
                ConditionFilterChip(
                    DamageReportStatus.VERIFIED.labelFor(lang),
                    isSelected = selectedStatusFilter == DamageReportStatus.VERIFIED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.VERIFIED.code) null else DamageReportStatus.VERIFIED.code }
                )
                ConditionFilterChip(
                    DamageReportStatus.IN_REPAIR.labelFor(lang),
                    count = inRepairCount,
                    isSelected = selectedStatusFilter == DamageReportStatus.IN_REPAIR.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.IN_REPAIR.code) null else DamageReportStatus.IN_REPAIR.code }
                )
                ConditionFilterChip(
                    DamageReportStatus.RESOLVED.labelFor(lang),
                    count = resolvedCount,
                    isSelected = selectedStatusFilter == DamageReportStatus.RESOLVED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.RESOLVED.code) null else DamageReportStatus.RESOLVED.code }
                )
                ConditionFilterChip(
                    DamageReportStatus.REJECTED.labelFor(lang),
                    count = rejectedCount,
                    isSelected = selectedStatusFilter == DamageReportStatus.REJECTED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.REJECTED.code) null else DamageReportStatus.REJECTED.code }
                )
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_report"
                )
            },
            isTableView = viewMode == ReportViewMode.TABLE,
            onViewModeChange = { isTable -> viewMode = if (isTable) ReportViewMode.TABLE else ReportViewMode.CARD }
        ) {
            if (filteredReports.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.ReportProblem,
                        title = SimlabStrings.pick(lang, "Tidak Ada Laporan", "No Reports Found"),
                        subtitle = SimlabStrings.pick(lang, "Ubah filter atau kata kunci.", "Adjust filters or keywords."),
                        accentColor = Color(0xFFEF4444)
                    )
                }
            } else if (viewMode == ReportViewMode.TABLE) {
                ReportDataTable(
                    reports = filteredReports,
                    labs = labs,
                    userProfile = userProfile,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    modifier = Modifier.fillMaxSize(),
                    onViewDetail = { reportToViewDetail = it },
                    onUpdateStatus = { report, nextStatus, defaultAction ->
                        if (!isReadOnlyMaintenance) {
                            pendingStatusUpdate = Triple(report, nextStatus, defaultAction)
                        }
                    }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        simlabAdaptiveGridRows(
                            items = filteredReports,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_rep",
                            keySelector = { it.id }
                        ) { report, compact ->
                            val canAct = !isReadOnlyMaintenance && AccessPolicy.canAct(
                                action = AccessAction.APPROVE_DAMAGE_REPORT,
                                userProfile = userProfile,
                                targetLabId = report.labId,
                                labs = labs
                            )
                            DamageReportItemCard(
                                report = report,
                                canAct = canAct,
                                isCompact = compact,
                                onViewDetail = { reportToViewDetail = report },
                                onUpdateStatus = { nextStatus, action ->
                                    if (!isReadOnlyMaintenance) {
                                        pendingStatusUpdate = Triple(report, nextStatus, action)
                                    }
                                }
                            )
                        }
                        item(key = "focus_rep_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}
