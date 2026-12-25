package com.example.ui.screens.inventory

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
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.shared.DefaultListViewMode
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.governance.SystemNumberingQrPolicy
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.domain.inventory.AssetStockPolicy
import com.example.domain.shared.HistoryDeduplicator
import com.example.domain.shared.LocalLabFilterHelper
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.LocalLabFilterChips
import com.example.ui.components.inventory.EquipmentLoanDialogHost
import com.example.ui.components.inventory.LoanDataTable
import com.example.ui.components.inventory.LoanItemCard
import com.example.ui.components.inventory.QrScannerDialog
import com.example.ui.components.shared.LoanQrTicketDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabFocusTableButton
import com.example.ui.components.shared.SimlabFocusTableDialog
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabOperationalListScaffold
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState
import com.example.ui.components.shared.SimlabSortMenuChip
import com.example.ui.components.shared.SimlabSpeedDialAction
import com.example.ui.components.shared.SimlabToolbarActionChip
import com.example.ui.components.shared.SimlabUniformStatGrid
import com.example.ui.components.shared.SimlabViewModeToggle
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.launch
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.OperationalSortOption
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
    sharedAssets: List<Asset>? = null,
    prefilledAsset: Asset? = null,
    onConsumePrefilledAsset: () -> Unit = {},
    defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE,
    isReadOnlyMaintenance: Boolean = false,
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    sharedWorkstations: List<com.example.data.model.inventory.WorkstationUnit> = emptyList(),
    schoolName: String = "SIMLAB",
    numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory()
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val scopedLabs = remember(labs, userProfile) {
        MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
    }
    val showMultiLabControls = remember(scopedLabs, selectedLabId) {
        LocalLabFilterHelper.shouldShowMultiLabFilter(scopedLabs, selectedLabId)
    }
    var selectedLocalLabFilter by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showMultiLabControls, selectedLabId, scopedLabs) {
        val normalized = LocalLabFilterHelper.normalizeSelection(
            currentSelection = selectedLocalLabFilter,
            showMultiLabControls = showMultiLabControls,
            scopedLabs = scopedLabs
        )
        if (normalized != selectedLocalLabFilter) {
            selectedLocalLabFilter = normalized
        }
    }
    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(OperationalSortOption.NEWEST) }
    var viewMode by remember(defaultViewMode) {
        mutableStateOf(
            if (defaultViewMode == DefaultListViewMode.CARDS) LoanViewMode.CARD else LoanViewMode.TABLE
        )
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingCreateAsset by remember { mutableStateOf<Asset?>(null) }
    var showQrScanner by remember { mutableStateOf(false) }
    var speedDialExpanded by remember { mutableStateOf(false) }
    var loanToViewDetail by remember { mutableStateOf<EquipmentLoan?>(null) }
    var loanToViewQr by remember { mutableStateOf<EquipmentLoan?>(null) }
    var loanToEdit by remember { mutableStateOf<EquipmentLoan?>(null) }
    var loanToReturn by remember { mutableStateOf<EquipmentLoan?>(null) }
    var loanToDelete by remember { mutableStateOf<EquipmentLoan?>(null) }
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
    val allScopedLoans = remember(sharedLoans, activeLoans, archivedLoans, selectedLabId, userProfile, labs) {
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
    val allLoans = remember(allScopedLoans, selectedLocalLabFilter) {
        allScopedLoans.filter { LocalLabFilterHelper.matchesLab(it.labId, selectedLocalLabFilter) }
    }

    val filteredLoans = remember(allLoans, searchQuery, selectedStatusFilter, sortOption) {
        val base = allLoans.filter { loan ->
            val matchesQuery = searchQuery.isBlank() ||
                loan.borrowerName.contains(searchQuery, ignoreCase = true) ||
                loan.borrowerClass.contains(searchQuery, ignoreCase = true) ||
                loan.id.contains(searchQuery, ignoreCase = true) ||
                loan.items.any { it.assetName.contains(searchQuery, ignoreCase = true) }
            val matchesStatus = when (selectedStatusFilter) {
                null -> true
                LoanStatus.BORROWED.code -> loan.status == LoanStatus.BORROWED.code ||
                    loan.status == LoanStatus.PARTIALLY_RETURNED.code ||
                    loan.status == LoanStatus.OVERDUE.code
                else -> loan.status == selectedStatusFilter
            }
            matchesQuery && matchesStatus
        }
        RecordSortUtils.sortLoans(base, sortOption)
    }

    val totalCount = allLoans.size
    val borrowedCount = remember(allLoans) {
        allLoans.count {
            it.status == LoanStatus.BORROWED.code ||
                it.status == LoanStatus.PARTIALLY_RETURNED.code ||
                it.status == LoanStatus.OVERDUE.code
        }
    }
    val overdueCount = remember(allLoans) { allLoans.count { it.status == LoanStatus.OVERDUE.code } }
    val returnedCount = remember(allLoans) { allLoans.count { it.status == LoanStatus.RETURNED.code } }

    val primary = MaterialTheme.colorScheme.primary
    val statItems = remember(totalCount, borrowedCount, overdueCount, returnedCount, primary, lang) {
        listOf(
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Total Pinjaman", "Total Loans"),
                totalCount.toString(),
                SimlabStrings.all(lang),
                Icons.Default.Handyman,
                primary
            ),
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Dipinjam", "Borrowed"),
                borrowedCount.toString(),
                SimlabStrings.pick(lang, "Aktif / Sebagian", "Active / Partial"),
                Icons.Default.HourglassTop,
                Color(0xFF0284C7)
            ),
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Terlambat", "Overdue"),
                overdueCount.toString(),
                SimlabStrings.pick(lang, "Lewat tenggat", "Past due"),
                Icons.Default.Warning,
                Color(0xFFEF4444)
            ),
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Dikembalikan", "Returned"),
                returnedCount.toString(),
                SimlabStrings.pick(lang, "Selesai", "Completed"),
                Icons.Default.CheckCircle,
                Color(0xFF10B981)
            )
        )
    }

    val canOperateLoans = scopedLabs.isNotEmpty() && userProfile?.banned != true && !isReadOnlyMaintenance
    val speedDialActions = remember(canOperateLoans, lang) {
        if (!canOperateLoans) {
            emptyList()
        } else {
            listOf(
                SimlabSpeedDialAction(
                    label = SimlabStrings.pick(lang, "Pindai QR Aset", "Scan Asset QR"),
                    icon = Icons.Default.QrCodeScanner,
                    accentColor = Color(0xFF0284C7),
                    testTag = "btn_scan_qr_loan",
                    onClick = { showQrScanner = true }
                )
            )
        }
    }

    SimlabOperationalListScaffold(
        headerTitle = SimlabStrings.equipmentLoans(lang),
        headerIcon = Icons.Default.Handyman,
        stats = statItems,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        searchPlaceholder = localizedText("Cari peminjam atau aset...", "Search borrower or asset..."),
        filterChipsContent = {
            ConditionFilterChip(
                localizedText("Semua ($totalCount)", "All ($totalCount)"),
                isSelected = selectedStatusFilter == null,
                onClick = { selectedStatusFilter = null }
            )
            ConditionFilterChip(
                localizedText("Dipinjam ($borrowedCount)", "Borrowed ($borrowedCount)"),
                isSelected = selectedStatusFilter == LoanStatus.BORROWED.code,
                onClick = { selectedStatusFilter = if (selectedStatusFilter == LoanStatus.BORROWED.code) null else LoanStatus.BORROWED.code }
            )
            ConditionFilterChip(
                localizedText("Terlambat ($overdueCount)", "Overdue ($overdueCount)"),
                isSelected = selectedStatusFilter == LoanStatus.OVERDUE.code,
                onClick = { selectedStatusFilter = if (selectedStatusFilter == LoanStatus.OVERDUE.code) null else LoanStatus.OVERDUE.code }
            )
            ConditionFilterChip(
                localizedText("Kembali ($returnedCount)", "Returned ($returnedCount)"),
                isSelected = selectedStatusFilter == LoanStatus.RETURNED.code,
                onClick = { selectedStatusFilter = if (selectedStatusFilter == LoanStatus.RETURNED.code) null else LoanStatus.RETURNED.code }
            )
            LocalLabFilterChips(
                scopedLabs = scopedLabs,
                selectedLabCode = selectedLocalLabFilter,
                showControls = showMultiLabControls,
                onSelectLab = { selectedLocalLabFilter = it },
                testTagPrefix = "chip_loan"
            )
        },
        countText = localizedText("${filteredLoans.size} Transaksi", "${filteredLoans.size} Loans"),
        sortContent = {
            SimlabSortMenuChip(
                options = OperationalSortOption.entries,
                selectedOption = sortOption,
                optionLabel = { it.labelFor(lang) },
                onSelect = { sortOption = it },
                testTag = "btn_sort_loan"
            )
        },
        exportAction = { compact ->
            SimlabToolbarActionChip(
                label = localizedText("Ekspor", "Export"),
                icon = Icons.Default.Share,
                accentColor = Color(0xFF10B981),
                compact = compact,
                contentDescription = SimlabStrings.exportExcel(lang),
                onClick = { showExportCategoryDialog = true }
            )
        },
        focusButton = if (allLoans.isNotEmpty()) {
            { compact ->
                SimlabFocusTableButton(
                    onClick = { showFocusTableDialog = true },
                    testTag = "btn_focus_loan_table",
                    compact = compact
                )
            }
        } else null,
        viewToggle = { compact ->
            SimlabViewModeToggle(
                isTableMode = viewMode == LoanViewMode.TABLE,
                onModeChange = { isTable -> viewMode = if (isTable) LoanViewMode.TABLE else LoanViewMode.CARD },
                compact = compact
            )
        },
        speedDialActions = speedDialActions,
        speedDialExpanded = speedDialExpanded,
        onSpeedDialExpandedChange = { speedDialExpanded = it },
        speedDialToggleTag = "fab_speed_dial_loan",
        mainFab = if (canOperateLoans) {
            {
                FloatingActionButton(
                    onClick = {
                        speedDialExpanded = false
                        showCreateDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_loan")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Catat Peminjaman Alat", "Record Equipment Loan"))
                }
            }
        } else null
    ) {
        val contentState = when {
            filteredLoans.isEmpty() -> 0
            viewMode == LoanViewMode.TABLE -> 1
            else -> 2
        }

        AnimatedContent(
            targetState = contentState,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "loan_view_mode"
        ) { state ->
            when (state) {
                0 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.Handyman,
                        title = localizedText("Tidak Ada Transaksi", "No Transactions"),
                        subtitle = localizedText("Ubah filter atau kata kunci pencarian.", "Adjust filters or search keywords.")
                    )
                }
                1 -> LoanDataTable(
                    loans = filteredLoans,
                    labs = labs,
                    userProfile = userProfile,
                    modifier = Modifier.fillMaxSize(),
                    onViewDetail = { loanToViewDetail = it },
                    onViewQr = { loanToViewQr = it },
                    onEdit = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Mode pemeliharaan aktif: perubahan data dinonaktifkan.", "Maintenance mode active: data changes are disabled."),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            loanToEdit = target
                        }
                    },
                    onDelete = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Mode pemeliharaan aktif: penghapusan dinonaktifkan.", "Maintenance mode active: deletion is disabled."),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            loanToDelete = target
                        }
                    },
                    onReturn = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Mode pemeliharaan aktif: pengembalian dinonaktifkan.", "Maintenance mode active: returns are disabled."),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            loanToReturn = target
                        }
                    }
                )
                else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    val cardListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(state = cardListState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                onViewQr = { loanToViewQr = loan },
                                onEdit = { if (!isReadOnlyMaintenance) loanToEdit = loan },
                                onDelete = { if (!isReadOnlyMaintenance) loanToDelete = loan },
                                onReturn = { if (!isReadOnlyMaintenance) loanToReturn = loan }
                            )
                        }
                        item(key = "loan_bottom_spacer") { Spacer(modifier = Modifier.height(104.dp)) }
                    }
                }
            }
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            assets = allSystemAssets,
            loans = allScopedLoans,
            loanCodePrefix = numberingQrPolicy.loanCodePrefix,
            title = localizedText("Pindai QR Pinjaman & Aset", "Scan Loan & Asset QR"),
            subtitle = localizedText(
                "Pindai QR Aset/Unit untuk meminjam cepat, atau QR Tiket/Unit Pinjaman untuk membuka detailnya.",
                "Scan an Asset/Unit QR to start a loan, or a Loan Ticket/Unit QR to inspect it."
            ),
            onDismiss = { showQrScanner = false },
            onLoanFound = { loan, _, _ ->
                showQrScanner = false
                loanToViewQr = loan
            },
            onAssetUnitFound = { asset, parsed, _ ->
                showQrScanner = false
                val unitPart = if (parsed.unitIndex != null && parsed.totalUnits != null) {
                    val label = parsed.unitLabel?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    " • Unit ${parsed.unitIndex}/${parsed.totalUnits}$label"
                } else ""
                if (AssetStockPolicy.isActuallyAvailable(asset, allScopedLoans)) {
                    if (unitPart.isNotEmpty()) {
                        Toast.makeText(context, "${asset.code}$unitPart", Toast.LENGTH_SHORT).show()
                    }
                    pendingCreateAsset = asset
                    showCreateDialog = true
                } else {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Aset ${asset.name}$unitPart sedang tidak tersedia untuk dipinjam.",
                            "Asset ${asset.name}$unitPart is currently unavailable for borrowing."
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            onAssetFound = { asset, _ ->
                showQrScanner = false
                if (AssetStockPolicy.isActuallyAvailable(asset, allScopedLoans)) {
                    pendingCreateAsset = asset
                    showCreateDialog = true
                } else {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Aset ${asset.name} sedang tidak tersedia untuk dipinjam.",
                            "Asset ${asset.name} is currently unavailable for borrowing."
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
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
        initialAsset = pendingCreateAsset,
        operationalPolicy = operationalPolicy,
        sharedWorkstations = sharedWorkstations,
        onDismissCreate = {
            showCreateDialog = false
            pendingCreateAsset = null
        },
        onDismissDetail = { loanToViewDetail = null },
        onDismissEdit = { loanToEdit = null },
        onDismissDelete = { loanToDelete = null },
        onDismissReturn = { loanToReturn = null },
        onDismissExport = { showExportCategoryDialog = false }
    )

    loanToViewQr?.let { loan ->
        LoanQrTicketDialog(
            loan = loan,
            schoolName = schoolName,
            numberingQrPolicy = numberingQrPolicy,
            reportSignatory = reportSignatory,
            onDismiss = { loanToViewQr = null },
            onPrinted = { count, pages, uniqueLoanCode ->
                loanToViewQr = null
                coroutineScope.launch {
                    auditRepository.logActivity(
                        actorId = userProfile?.id.orEmpty(),
                        actorName = userProfile?.name ?: "Pengelola Lab",
                        actorRole = userProfile?.role ?: "staf_lab",
                        action = "PRINT_LOAN_QR",
                        entityType = "LOAN",
                        entityId = loan.id.ifBlank { uniqueLoanCode },
                        labId = loan.labId,
                        details = "Mencetak QR peminjaman $uniqueLoanCode ($count label, $pages halaman A4)"
                    )
                }
                Toast.makeText(
                    context,
                    SimlabStrings.pick(
                        lang,
                        "Menyiapkan cetak $count label QR $uniqueLoanCode ($pages halaman A4)...",
                        "Preparing print for $count QR labels of $uniqueLoanCode ($pages A4 pages)..."
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    if (showFocusTableDialog) {
        SimlabFocusTableDialog(
            title = "${localizedText("Mode Fokus", "Focus Mode")} • ${SimlabStrings.equipmentLoans(lang)}",
            countLabel = localizedText("${filteredLoans.size} Transaksi", "${filteredLoans.size} Loans"),
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTableDialog = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = localizedText("Cari peminjam atau aset...", "Search borrower or asset..."),
            filterContent = {
                ConditionFilterChip(
                    localizedText("Semua ($totalCount)", "All ($totalCount)"),
                    isSelected = selectedStatusFilter == null,
                    onClick = { selectedStatusFilter = null }
                )
                ConditionFilterChip(
                    localizedText("Dipinjam ($borrowedCount)", "Borrowed ($borrowedCount)"),
                    isSelected = selectedStatusFilter == LoanStatus.BORROWED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == LoanStatus.BORROWED.code) null else LoanStatus.BORROWED.code }
                )
                ConditionFilterChip(
                    localizedText("Terlambat ($overdueCount)", "Overdue ($overdueCount)"),
                    isSelected = selectedStatusFilter == LoanStatus.OVERDUE.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == LoanStatus.OVERDUE.code) null else LoanStatus.OVERDUE.code }
                )
                ConditionFilterChip(
                    localizedText("Kembali ($returnedCount)", "Returned ($returnedCount)"),
                    isSelected = selectedStatusFilter == LoanStatus.RETURNED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == LoanStatus.RETURNED.code) null else LoanStatus.RETURNED.code }
                )
                LocalLabFilterChips(
                    scopedLabs = scopedLabs,
                    selectedLabCode = selectedLocalLabFilter,
                    showControls = showMultiLabControls,
                    onSelectLab = { selectedLocalLabFilter = it },
                    testTagPrefix = "chip_loan_focus"
                )
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_loan"
                )
            },
            isTableView = viewMode == LoanViewMode.TABLE,
            onViewModeChange = { isTable -> viewMode = if (isTable) LoanViewMode.TABLE else LoanViewMode.CARD }
        ) {
            if (filteredLoans.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.Handyman,
                        title = localizedText("Tidak Ada Transaksi", "No Loans Found"),
                        subtitle = localizedText("Ubah filter atau kata kunci.", "Adjust filters or keywords.")
                    )
                }
            } else if (viewMode == LoanViewMode.TABLE) {
                LoanDataTable(
                    loans = filteredLoans,
                    labs = labs,
                    userProfile = userProfile,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    modifier = Modifier.fillMaxSize(),
                    onViewDetail = { loanToViewDetail = it },
                    onViewQr = { loanToViewQr = it },
                    onEdit = { if (!isReadOnlyMaintenance) loanToEdit = it },
                    onDelete = { if (!isReadOnlyMaintenance) loanToDelete = it },
                    onReturn = { if (!isReadOnlyMaintenance) loanToReturn = it }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    val focusListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(state = focusListState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        simlabAdaptiveGridRows(
                            items = filteredLoans,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_loan",
                            keySelector = { it.id }
                        ) { loan, compact ->
                            LoanItemCard(
                                loan = loan,
                                labs = labs,
                                userProfile = userProfile,
                                isCompact = compact,
                                onViewDetail = { loanToViewDetail = loan },
                                onViewQr = { loanToViewQr = loan },
                                onEdit = { if (!isReadOnlyMaintenance) loanToEdit = loan },
                                onDelete = { if (!isReadOnlyMaintenance) loanToDelete = loan },
                                onReturn = { if (!isReadOnlyMaintenance) loanToReturn = loan }
                            )
                        }
                        item(key = "focus_loan_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}
