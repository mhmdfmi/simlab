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
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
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
import com.example.data.model.Asset
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LoanStatus
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LoanRepository
import com.example.domain.HistoryDeduplicator
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.EquipmentLoanDialogHost
import com.example.ui.components.LoanDataTable
import com.example.ui.components.LoanItemCard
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

enum class LoanViewMode {
    TABLE,
    CARD
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EquipmentLoanScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    loanRepository: LoanRepository,
    inventoryRepository: InventoryRepository,
    auditRepository: AuditRepository,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolMajors: List<SchoolMajor> = emptyList(),
    sharedLoans: List<EquipmentLoan>? = null,
    sharedAssets: List<Asset>? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val scopedLabs = remember(labs, userProfile) {
        MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
    }
    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(RecordSortOrder.NEWEST) }
    var viewMode by remember { mutableStateOf(LoanViewMode.TABLE) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var loanToViewDetail by remember { mutableStateOf<EquipmentLoan?>(null) }
    var loanToEdit by remember { mutableStateOf<EquipmentLoan?>(null) }
    var loanToReturn by remember { mutableStateOf<EquipmentLoan?>(null) }
    var loanToDelete by remember { mutableStateOf<EquipmentLoan?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

    val activeLoansFlow = remember(sharedLoans == null, selectedLabId, allowedLabIds, loanRepository) {
        if (sharedLoans != null) emptyFlow() else loanRepository.observeActiveLoans(selectedLabId, allowedLabIds)
    }
    val archivedLoansFlow = remember(sharedLoans == null, selectedLabId, allowedLabIds, loanRepository) {
        if (sharedLoans != null) emptyFlow() else loanRepository.observeArchivedLoans(selectedLabId, allowedLabIds)
    }
    val assetsFallbackFlow = remember(sharedAssets == null, allowedLabIds, inventoryRepository) {
        if (sharedAssets != null) emptyFlow() else inventoryRepository.observeAssets("ALL", allowedLabIds)
    }

    val activeLoans by activeLoansFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val archivedLoans by archivedLoansFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val observedAssets by assetsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val allSystemAssets = remember(sharedAssets, observedAssets, userProfile, labs) {
        val raw = sharedAssets ?: observedAssets
        MultiMajorScopePolicy.filterScopedAssets(raw, userProfile, labs)
    }
    val allLoans = remember(sharedLoans, activeLoans, archivedLoans, selectedLabId, userProfile, labs) {
        val merged = if (sharedLoans != null) {
            val filteredByLab = if (selectedLabId.isBlank() || selectedLabId == "ALL") {
                sharedLoans
            } else {
                sharedLoans.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
            }
            HistoryDeduplicator.deduplicateAndSortLoans(filteredByLab, RecordSortOrder.NEWEST)
        } else {
            HistoryDeduplicator.deduplicateAndSortLoans(activeLoans + archivedLoans, RecordSortOrder.NEWEST)
        }
        MultiMajorScopePolicy.filterScopedLoans(merged, userProfile, labs)
    }

    val filteredLoans = remember(allLoans, searchQuery, selectedStatusFilter, sortOrder) {
        val base = allLoans.filter { loan ->
            val matchesQuery = searchQuery.isBlank() ||
                loan.borrowerName.contains(searchQuery, ignoreCase = true) ||
                loan.borrowerClass.contains(searchQuery, ignoreCase = true) ||
                loan.id.contains(searchQuery, ignoreCase = true) ||
                loan.items.any { it.assetName.contains(searchQuery, ignoreCase = true) }
            val matchesStatus = selectedStatusFilter == null || loan.status == selectedStatusFilter
            matchesQuery && matchesStatus
        }
        RecordSortUtils.sortLoans(base, sortOrder)
    }

    val totalCount = allLoans.size
    val borrowedCount = remember(allLoans) { allLoans.count { it.status == LoanStatus.BORROWED.code } }
    val overdueCount = remember(allLoans) { allLoans.count { it.status == LoanStatus.OVERDUE.code } }
    val returnedCount = remember(allLoans) { allLoans.count { it.status == LoanStatus.RETURNED.code } }

    val primary = MaterialTheme.colorScheme.primary
    val statItems = remember(totalCount, borrowedCount, overdueCount, returnedCount, primary) {
        listOf(
            SimlabMiniStatItem("Total Pinjaman", totalCount.toString(), "Semua", Icons.Default.Handyman, primary),
            SimlabMiniStatItem("Dipinjam", borrowedCount.toString(), "Aktif", Icons.Default.HourglassTop, Color(0xFF0284C7)),
            SimlabMiniStatItem("Terlambat", overdueCount.toString(), "Lewat tenggat", Icons.Default.Warning, Color(0xFFEF4444)),
            SimlabMiniStatItem("Dikembalikan", returnedCount.toString(), "Selesai", Icons.Default.CheckCircle, Color(0xFF10B981))
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (scopedLabs.isNotEmpty() && userProfile?.banned != true) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_loan")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Pinjam Alat")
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
                title = "Peminjaman Alat",
                leadingIcon = Icons.Default.Handyman
            )

            Spacer(modifier = Modifier.height(12.dp))

            SimlabUniformStatGrid(stats = statItems)

            Spacer(modifier = Modifier.height(12.dp))

            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = "Cari peminjam atau alat..."
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip("Semua Peminjaman ($totalCount)", isSelected = selectedStatusFilter == null, onClick = { selectedStatusFilter = null })
                ConditionFilterChip(
                    "Sedang Dipinjam ($borrowedCount)",
                    isSelected = selectedStatusFilter == LoanStatus.BORROWED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == LoanStatus.BORROWED.code) null else LoanStatus.BORROWED.code }
                )
                ConditionFilterChip(
                    "Terlambat ($overdueCount)",
                    isSelected = selectedStatusFilter == LoanStatus.OVERDUE.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == LoanStatus.OVERDUE.code) null else LoanStatus.OVERDUE.code }
                )
                ConditionFilterChip(
                    "Dikembalikan ($returnedCount)",
                    isSelected = selectedStatusFilter == LoanStatus.RETURNED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == LoanStatus.RETURNED.code) null else LoanStatus.RETURNED.code }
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
                    Text("${filteredLoans.size} Transaksi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                SimlabSortToggleChip(sortOrder = sortOrder, onToggle = { sortOrder = sortOrder.toggled() }, testTag = "btn_sort_loan")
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
                    if (filteredLoans.isNotEmpty()) {
                        SimlabFocusTableButton(
                            onClick = { showFocusTableDialog = true },
                            testTag = "btn_focus_loan_table"
                        )
                    }
                    SimlabViewModeToggle(
                        isTableMode = viewMode == LoanViewMode.TABLE,
                        onModeChange = { isTable -> viewMode = if (isTable) LoanViewMode.TABLE else LoanViewMode.CARD }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val contentState = when {
                filteredLoans.isEmpty() -> 0
                viewMode == LoanViewMode.TABLE -> 1
                else -> 2
            }

            AnimatedContent(
                targetState = contentState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "loan_view_mode"
            ) { state ->
                when (state) {
                    0 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        SimlabEmptyState(
                            icon = Icons.Default.Handyman,
                            title = "Tidak Ada Transaksi",
                            subtitle = "Ubah filter atau kata kunci pencarian."
                        )
                    }
                    1 -> LoanDataTable(
                        loans = filteredLoans,
                        labs = labs,
                        userProfile = userProfile,
                        modifier = Modifier.fillMaxSize(),
                        onViewDetail = { loanToViewDetail = it },
                        onEdit = { loanToEdit = it },
                        onDelete = { loanToDelete = it },
                        onReturn = { loanToReturn = it }
                    )
                    else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isCompact = maxWidth < 380.dp
                        val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            simlabAdaptiveGridRows(
                                items = filteredLoans,
                                columns = columns,
                                isCompact = isCompact,
                                keyPrefix = "loan",
                                keySelector = { it.id }
                            ) { loan, compact ->
                                LoanItemCard(
                                    loan = loan,
                                    labs = labs,
                                    userProfile = userProfile,
                                    isCompact = compact,
                                    onViewDetail = { loanToViewDetail = loan },
                                    onEdit = { loanToEdit = loan },
                                    onDelete = { loanToDelete = loan },
                                    onReturn = { loanToReturn = loan }
                                )
                            }
                            item(key = "loan_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                        }
                    }
                }
            }
        }
    }

    EquipmentLoanDialogHost(
        context = context,
        coroutineScope = coroutineScope,
        userProfile = userProfile,
        labs = labs,
        scopedLabs = scopedLabs,
        selectedLabId = selectedLabId,
        allSystemAssets = allSystemAssets,
        filteredLoans = filteredLoans,
        schoolPersonnel = schoolPersonnel,
        schoolClasses = schoolClasses,
        schoolMajors = schoolMajors,
        loanRepository = loanRepository,
        auditRepository = auditRepository,
        showCreateDialog = showCreateDialog,
        loanToViewDetail = loanToViewDetail,
        loanToEdit = loanToEdit,
        loanToDelete = loanToDelete,
        loanToReturn = loanToReturn,
        showExportCategoryDialog = showExportCategoryDialog,
        onDismissCreate = { showCreateDialog = false },
        onDismissDetail = { loanToViewDetail = null },
        onDismissEdit = { loanToEdit = null },
        onDismissDelete = { loanToDelete = null },
        onDismissReturn = { loanToReturn = null },
        onDismissExport = { showExportCategoryDialog = false }
    )

    if (showFocusTableDialog) {
        SimlabFocusTableDialog(
            title = "Mode Fokus • Peminjaman Alat Lab",
            countLabel = "${filteredLoans.size} Transaksi Ditampilkan",
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTableDialog = false }
        ) {
            LoanDataTable(
                loans = filteredLoans,
                labs = labs,
                userProfile = userProfile,
                isWideMode = isFocusWideMode,
                isFocusMode = true,
                modifier = Modifier.fillMaxSize(),
                onViewDetail = { loanToViewDetail = it },
                onEdit = { loanToEdit = it },
                onDelete = { loanToDelete = it },
                onReturn = { loanToReturn = it }
            )
        }
    }
}
