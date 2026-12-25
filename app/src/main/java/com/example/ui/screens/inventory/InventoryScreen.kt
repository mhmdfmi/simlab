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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.inventory.CategoryRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.shared.DefaultListViewMode
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemNumberingQrPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.inventory.WorkstationRepository
import com.example.domain.shared.AccessAction
import com.example.domain.shared.AccessPolicy
import com.example.domain.inventory.AssetStockPolicy
import com.example.domain.shared.LocalLabFilterHelper
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.report.shared.ReportType
import com.example.ui.components.inventory.AssetItemCardWithActions
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.LocalLabFilterChips
import com.example.ui.components.inventory.InventoryDataTable
import com.example.ui.components.inventory.InventoryDialogHost
import com.example.ui.components.reporting.PrintReportDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabFocusTableButton
import com.example.ui.components.shared.SimlabFocusTableDialog
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabOperationalListScaffold
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState
import com.example.ui.components.shared.SimlabSortMenuChip
import com.example.ui.components.shared.SimlabSpeedDialAction
import com.example.ui.components.shared.SimlabViewModeToggle
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.AssetSortOption
import com.example.util.RecordSortUtils
import kotlinx.coroutines.flow.emptyFlow

enum class InventoryViewMode {
    TABLE,
    CARD
}

private const val FILTER_NONACTIVE_LOST = "NONACTIVE_LOST"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InventoryScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    inventoryRepository: InventoryRepository,
    categoryRepository: CategoryRepository,
    auditRepository: AuditRepository,
    loanRepository: LoanRepository? = null,
    onNavigateToCategories: () -> Unit = {},
    onOpenQrScanner: () -> Unit = {},
    highlightedAssetId: String? = null,
    onConsumeHighlightedAsset: () -> Unit = {},
    schoolName: String = "SIMLAB",
    sharedAssets: List<Asset>? = null,
    sharedLoans: List<EquipmentLoan>? = null,
    sharedCategories: List<AssetCategory>? = null,
    sharedWorkstations: List<WorkstationUnit> = emptyList(),
    workstationRepository: WorkstationRepository? = null,
    sharedReports: List<DamageReport> = emptyList(),
    sharedMaintenanceTasks: List<MaintenanceTask> = emptyList(),
    sharedOpnameSessions: List<StockOpnameSession> = emptyList(),
    defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE,
    isReadOnlyMaintenance: Boolean = false,
    numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    majors: List<SchoolMajor> = emptyList(),
    consumableRepository: ConsumableRepository? = null,
    reportSignatureRepository: ReportSignatureRepository? = null,
    appPreferencesRepository: AppPreferencesRepository? = null,
    generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    schoolLogoBase64: String = "",
    reportVerificationRepository: ReportVerificationRepository? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
    }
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

    val assetsFallbackFlow = remember(sharedAssets == null, selectedLabId, allowedLabIds, inventoryRepository) {
        if (sharedAssets != null) emptyFlow() else inventoryRepository.observeAssets(selectedLabId, allowedLabIds)
    }
    val loansFallbackFlow = remember(sharedLoans == null, selectedLabId, allowedLabIds, loanRepository) {
        if (sharedLoans != null || loanRepository == null) emptyFlow()
        else loanRepository.observeAllLoans(selectedLabId, allowedLabIds)
    }
    val categoriesFallbackFlow = remember(sharedCategories == null, categoryRepository) {
        if (sharedCategories != null) emptyFlow() else categoryRepository.observeCategories()
    }

    val observedAssets by assetsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val observedLoans by loansFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val observedCategories by categoriesFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val assets = remember(sharedAssets, observedAssets, selectedLabId, selectedLocalLabFilter, userProfile, labs) {
        val base = if (sharedAssets != null) {
            if (selectedLabId.isBlank() || selectedLabId == "ALL") sharedAssets
            else sharedAssets.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
        } else observedAssets
        MultiMajorScopePolicy.filterScopedAssets(base, userProfile, labs)
            .filter { LocalLabFilterHelper.matchesLab(it.labId, selectedLocalLabFilter) }
    }
    val allScopedLoans = remember(sharedLoans, observedLoans, selectedLabId, selectedLocalLabFilter, userProfile, labs) {
        val base = if (sharedLoans != null) {
            if (selectedLabId.isBlank() || selectedLabId == "ALL") sharedLoans
            else sharedLoans.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
        } else observedLoans
        MultiMajorScopePolicy.filterScopedLoans(base, userProfile, labs)
            .filter { LocalLabFilterHelper.matchesLab(it.labId, selectedLocalLabFilter) }
    }
    val activeLoans = remember(allScopedLoans) {
        allScopedLoans.filter { l ->
            l.status == LoanStatus.BORROWED.code ||
                l.status == LoanStatus.OVERDUE.code ||
                l.status == LoanStatus.PARTIALLY_RETURNED.code
        }
    }
    val categoryOptions = remember(sharedCategories, observedCategories) {
        val raw = (sharedCategories ?: observedCategories)
            .filter { it.effectiveScope() == CategoryScope.INVENTORY }
        if (raw.isNotEmpty()) raw else CategoryRepository.DEFAULT_INVENTORY_CATEGORIES
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedConditionFilter by remember { mutableStateOf<String?>(null) }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(AssetSortOption.NEWEST) }
    var viewMode by remember(defaultViewMode) {
        mutableStateOf(
            if (defaultViewMode == DefaultListViewMode.CARDS) InventoryViewMode.CARD else InventoryViewMode.TABLE
        )
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var assetToEdit by remember { mutableStateOf<Asset?>(null) }
    var assetToViewDetail by remember { mutableStateOf<Asset?>(null) }
    var assetToViewLabel by remember { mutableStateOf<Asset?>(null) }
    var assetToDelete by remember { mutableStateOf<Asset?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var showPrintLabelsDialog by remember { mutableStateOf(false) }
    var showPrintOfficialReportDialog by remember { mutableStateOf(false) }
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }
    var isQuickMenuOpen by remember { mutableStateOf(false) }
    val canPrintOfficialReport = scopedLabs.isNotEmpty() &&
        consumableRepository != null &&
        workstationRepository != null &&
        reportSignatureRepository != null &&
        appPreferencesRepository != null

    LaunchedEffect(highlightedAssetId, assets) {
        val targetId = highlightedAssetId?.trim().orEmpty()
        if (targetId.isNotEmpty() && assets.isNotEmpty()) {
            val matched = assets.firstOrNull { it.id == targetId || it.code.equals(targetId, ignoreCase = true) }
            if (matched != null) {
                assetToViewDetail = matched
            }
            onConsumeHighlightedAsset()
        }
    }

    val filteredAssets = remember(assets, activeLoans, searchQuery, selectedConditionFilter, selectedStatusFilter, sortOption) {
        val base = assets.filter { asset ->
            val matchesQuery = searchQuery.isBlank() ||
                asset.name.contains(searchQuery, ignoreCase = true) ||
                asset.code.contains(searchQuery, ignoreCase = true) ||
                asset.brand.contains(searchQuery, ignoreCase = true) ||
                asset.categoryName.contains(searchQuery, ignoreCase = true)
            val matchesCondition = when (selectedConditionFilter) {
                null -> true
                AssetCondition.GOOD.code -> AssetStockPolicy.hasGoodUnits(asset)
                AssetCondition.MINOR_DAMAGE.code -> AssetStockPolicy.needsRepairOrMinorDamage(asset)
                AssetCondition.HEAVY_DAMAGE.code -> AssetStockPolicy.hasHeavyDamage(asset)
                AssetCondition.LOST.code -> AssetStockPolicy.hasLostUnits(asset)
                FILTER_NONACTIVE_LOST -> AssetStockPolicy.isNonActiveOrLost(asset)
                else -> asset.condition == selectedConditionFilter
            }
            val matchesStatus = when (selectedStatusFilter) {
                null -> true
                AssetStatus.AVAILABLE.code -> AssetStockPolicy.isActuallyAvailable(asset, activeLoans)
                else -> asset.status == selectedStatusFilter
            }
            matchesQuery && matchesCondition && matchesStatus
        }
        RecordSortUtils.sortAssets(base, sortOption, activeLoans)
    }

    val totalCount = assets.size
    val totalUnits = remember(assets) { assets.sumOf { it.totalStock.coerceAtLeast(0) } }
    val goodItemCount = remember(assets) { assets.count { AssetStockPolicy.hasGoodUnits(it) } }
    val goodUnits = remember(assets) { assets.sumOf { AssetStockPolicy.goodUnits(it) } }
    val repairItemCount = remember(assets) { assets.count { AssetStockPolicy.needsRepairOrMinorDamage(it) } }
    val minorUnits = remember(assets) { assets.sumOf { AssetStockPolicy.minorDamageUnits(it) } }
    val heavyItemCount = remember(assets) { assets.count { AssetStockPolicy.hasHeavyDamage(it) } }
    val lostItemCount = remember(assets) { assets.count { AssetStockPolicy.hasLostUnits(it) } }
    val nonActiveItemCount = remember(assets) { assets.count { AssetStockPolicy.isNonActiveOrLost(it) } }
    val nonActiveUnits = remember(assets) { assets.sumOf { AssetStockPolicy.nonActiveOrLostUnits(it) } }
    val availableItemCount = remember(assets, activeLoans) {
        assets.count { AssetStockPolicy.isActuallyAvailable(it, activeLoans) }
    }

    val primary = MaterialTheme.colorScheme.primary
    val statItems = remember(
        totalCount, totalUnits,
        goodItemCount, goodUnits,
        repairItemCount, minorUnits,
        nonActiveItemCount, nonActiveUnits,
        primary, lang
    ) {
        listOf(
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Total Aset", "Total Assets"),
                totalCount.toString(),
                SimlabStrings.unitCount(totalUnits, lang),
                Icons.Default.Inventory2,
                primary
            ),
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Kondisi Baik", "Good Condition"),
                goodItemCount.toString(),
                SimlabStrings.unitCount(goodUnits, lang),
                Icons.Default.CheckCircle,
                Color(0xFF10B981)
            ),
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Perlu Perbaikan", "Needs Repair"),
                repairItemCount.toString(),
                SimlabStrings.pick(lang, "$minorUnits R.Ringan", "$minorUnits Minor"),
                Icons.Default.Build,
                Color(0xFFF59E0B)
            ),
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Nonaktif / Hilang", "Inactive / Lost"),
                nonActiveItemCount.toString(),
                SimlabStrings.unitCount(nonActiveUnits, lang),
                Icons.Default.Warning,
                Color(0xFFEF4444)
            )
        )
    }

    val conditionSummaryBanner = remember(selectedConditionFilter, filteredAssets, lang) {
        when (selectedConditionFilter) {
            AssetCondition.HEAVY_DAMAGE.code -> {
                val heavyUnits = filteredAssets.sumOf { AssetStockPolicy.heavyDamageUnits(it) }
                SimlabStrings.pick(
                    lang,
                    "Rusak Berat: ${filteredAssets.size} aset • $heavyUnits unit (tidak tersedia)",
                    "Heavy Damage: ${filteredAssets.size} assets • $heavyUnits units (unavailable)"
                )
            }
            AssetCondition.MINOR_DAMAGE.code -> {
                val mUnits = filteredAssets.sumOf { AssetStockPolicy.minorDamageUnits(it) }
                val usable = filteredAssets.sumOf { AssetStockPolicy.usableUnits(it) }
                SimlabStrings.pick(
                    lang,
                    "Rusak Ringan: ${filteredAssets.size} aset • $mUnits unit ($usable siap pakai)",
                    "Minor Damage: ${filteredAssets.size} assets • $mUnits units ($usable usable)"
                )
            }
            AssetCondition.LOST.code -> {
                val lUnits = filteredAssets.sumOf { AssetStockPolicy.lostUnits(it) }
                SimlabStrings.pick(
                    lang,
                    "Hilang: ${filteredAssets.size} aset • $lUnits unit (stok dikurangi)",
                    "Lost: ${filteredAssets.size} assets • $lUnits units (deducted)"
                )
            }
            FILTER_NONACTIVE_LOST -> {
                val naUnits = filteredAssets.sumOf { AssetStockPolicy.nonActiveOrLostUnits(it) }
                SimlabStrings.pick(
                    lang,
                    "Nonaktif / Hilang: ${filteredAssets.size} aset • $naUnits unit",
                    "Inactive / Lost: ${filteredAssets.size} assets • $naUnits units"
                )
            }
            else -> null
        }
    }

    val canManageInventory = remember(userProfile, selectedLabId, labs, isReadOnlyMaintenance) {
        val targetLab = selectedLabId.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
        !isReadOnlyMaintenance && AccessPolicy.canAct(AccessAction.MANAGE_ASSETS, userProfile, targetLab, labs)
    }

    val speedDialActions = buildList {
        add(
            SimlabSpeedDialAction(
                label = SimlabStrings.scanQr(lang),
                icon = Icons.Default.QrCodeScanner,
                accentColor = primary,
                testTag = "btn_scan_qr_inventory",
                onClick = { onOpenQrScanner() }
            )
        )
        if (assets.isNotEmpty()) {
            add(
                SimlabSpeedDialAction(
                    label = localizedText("Label QR", "Labels"),
                    icon = Icons.Default.Print,
                    accentColor = Color(0xFF0284C7),
                    testTag = "btn_print_inventory_labels",
                    onClick = { showPrintLabelsDialog = true }
                )
            )
        }
        if (canPrintOfficialReport) {
            add(
                SimlabSpeedDialAction(
                    label = localizedText("Laporan", "Report"),
                    icon = Icons.Default.Description,
                    accentColor = Color(0xFF1D4ED8),
                    testTag = "btn_print_official_inventory_report",
                    onClick = { showPrintOfficialReportDialog = true }
                )
            )
        }
        if (userProfile?.canManageCategories == true) {
            add(
                SimlabSpeedDialAction(
                    label = localizedText("Kategori", "Categories"),
                    icon = Icons.Default.Category,
                    accentColor = primary,
                    testTag = "btn_manage_categories",
                    onClick = { onNavigateToCategories() }
                )
            )
        }
    }

    SimlabOperationalListScaffold(
        headerTitle = localizedText("Inventaris Aset", "Asset Inventory"),
        headerIcon = Icons.Default.Inventory2,
        stats = statItems,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        searchPlaceholder = localizedText("Cari aset...", "Search assets..."),
        filterChipsContent = {
            ConditionFilterChip(
                label = "${SimlabStrings.all(lang)} (${assets.size})",
                isSelected = selectedConditionFilter == null && selectedStatusFilter == null,
                onClick = {
                    selectedConditionFilter = null
                    selectedStatusFilter = null
                },
                modifier = Modifier.testTag("chip_filter_all")
            )
            ConditionFilterChip(
                label = "${AssetCondition.GOOD.labelFor(lang)} ($goodItemCount)",
                isSelected = selectedConditionFilter == AssetCondition.GOOD.code,
                onClick = {
                    selectedConditionFilter = if (selectedConditionFilter == AssetCondition.GOOD.code) null else AssetCondition.GOOD.code
                },
                modifier = Modifier.testTag("chip_filter_good")
            )
            ConditionFilterChip(
                label = localizedText("Rusak Ringan ($repairItemCount)", "Minor ($repairItemCount)"),
                isSelected = selectedConditionFilter == AssetCondition.MINOR_DAMAGE.code,
                onClick = {
                    selectedConditionFilter = if (selectedConditionFilter == AssetCondition.MINOR_DAMAGE.code) null else AssetCondition.MINOR_DAMAGE.code
                },
                modifier = Modifier.testTag("chip_filter_minor_damage")
            )
            ConditionFilterChip(
                label = "${AssetCondition.HEAVY_DAMAGE.labelFor(lang)} ($heavyItemCount)",
                isSelected = selectedConditionFilter == AssetCondition.HEAVY_DAMAGE.code,
                onClick = {
                    selectedConditionFilter = if (selectedConditionFilter == AssetCondition.HEAVY_DAMAGE.code) null else AssetCondition.HEAVY_DAMAGE.code
                },
                modifier = Modifier.testTag("chip_filter_heavy_damage")
            )
            ConditionFilterChip(
                label = "${AssetCondition.LOST.labelFor(lang)} ($lostItemCount)",
                isSelected = selectedConditionFilter == AssetCondition.LOST.code,
                onClick = {
                    selectedConditionFilter = if (selectedConditionFilter == AssetCondition.LOST.code) null else AssetCondition.LOST.code
                },
                modifier = Modifier.testTag("chip_filter_lost")
            )
            ConditionFilterChip(
                label = localizedText("Nonaktif ($nonActiveItemCount)", "Inactive ($nonActiveItemCount)"),
                isSelected = selectedConditionFilter == FILTER_NONACTIVE_LOST,
                onClick = {
                    selectedConditionFilter = if (selectedConditionFilter == FILTER_NONACTIVE_LOST) null else FILTER_NONACTIVE_LOST
                },
                modifier = Modifier.testTag("chip_filter_nonactive")
            )
            ConditionFilterChip(
                label = SimlabStrings.maintenance(lang),
                isSelected = selectedStatusFilter == AssetStatus.UNDER_REPAIR.code,
                onClick = {
                    selectedStatusFilter = if (selectedStatusFilter == AssetStatus.UNDER_REPAIR.code) null else AssetStatus.UNDER_REPAIR.code
                },
                modifier = Modifier.testTag("chip_filter_maintenance")
            )
            ConditionFilterChip(
                label = "${AssetStatus.AVAILABLE.labelFor(lang)} ($availableItemCount)",
                isSelected = selectedStatusFilter == AssetStatus.AVAILABLE.code,
                onClick = {
                    selectedStatusFilter = if (selectedStatusFilter == AssetStatus.AVAILABLE.code) null else AssetStatus.AVAILABLE.code
                },
                modifier = Modifier.testTag("chip_filter_available")
            )
            LocalLabFilterChips(
                scopedLabs = scopedLabs,
                selectedLabCode = selectedLocalLabFilter,
                showControls = showMultiLabControls,
                onSelectLab = { selectedLocalLabFilter = it },
                testTagPrefix = "chip_inventory"
            )
        },
        extraHeaderBanner = if (conditionSummaryBanner != null) {
            {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = conditionSummaryBanner,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        } else null,
        countText = localizedText(
            "${filteredAssets.size} Aset • ${filteredAssets.sumOf { AssetStockPolicy.effectiveAvailableStock(it, activeLoans) }}/${filteredAssets.sumOf { it.totalStock }} Unit",
            "${filteredAssets.size} Assets • ${filteredAssets.sumOf { AssetStockPolicy.effectiveAvailableStock(it, activeLoans) }}/${filteredAssets.sumOf { it.totalStock }} Units"
        ),
        sortContent = {
            SimlabSortMenuChip(
                options = AssetSortOption.entries,
                selectedOption = sortOption,
                optionLabel = { it.labelFor(lang) },
                onSelect = { sortOption = it },
                testTag = "btn_sort_inventory"
            )
        },
        exportAction = { compact ->
            com.example.ui.components.shared.SimlabToolbarActionChip(
                label = localizedText("Ekspor", "Export"),
                icon = Icons.Default.Share,
                accentColor = Color(0xFF10B981),
                compact = compact,
                contentDescription = SimlabStrings.exportExcel(lang),
                onClick = { showExportCategoryDialog = true }
            )
        },
        focusButton = if (assets.isNotEmpty()) {
            { compact ->
                SimlabFocusTableButton(
                    onClick = { showFocusTableDialog = true },
                    testTag = "btn_focus_inventory_table",
                    compact = compact
                )
            }
        } else null,
        viewToggle = { compact ->
            SimlabViewModeToggle(
                isTableMode = viewMode == InventoryViewMode.TABLE,
                onModeChange = { isTable -> viewMode = if (isTable) InventoryViewMode.TABLE else InventoryViewMode.CARD },
                compact = compact
            )
        },
        speedDialActions = speedDialActions,
        speedDialExpanded = isQuickMenuOpen,
        onSpeedDialExpandedChange = { isQuickMenuOpen = it },
        speedDialToggleTag = "fab_speed_dial_inventory",
        mainFab = if (scopedLabs.isNotEmpty() && canManageInventory) {
            {
                FloatingActionButton(
                    onClick = {
                        isQuickMenuOpen = false
                        showAddDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_asset")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Tambah Aset", "Add Asset"))
                }
            }
        } else null,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) {
        val contentState = when {
            filteredAssets.isEmpty() -> 0
            viewMode == InventoryViewMode.TABLE -> 1
            else -> 2
        }

        AnimatedContent(
            targetState = contentState,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "inventory_view_mode"
        ) { state ->
            when (state) {
                0 -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    SimlabEmptyState(
                        icon = Icons.Default.Inventory2,
                        title = localizedText("Tidak Ada Aset", "No Assets Found"),
                        subtitle = localizedText("Ubah filter atau kata kunci pencarian.", "Adjust filters or search keywords.")
                    )
                }
                1 -> InventoryDataTable(
                    assets = filteredAssets,
                    activeLoans = activeLoans,
                    labs = labs,
                    userProfile = userProfile,
                    modifier = Modifier.fillMaxSize(),
                    onEditAsset = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Mode pemeliharaan aktif: perubahan data dinonaktifkan.", "Maintenance mode active: data changes are disabled."),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            assetToEdit = target
                        }
                    },
                    onViewDetail = { assetToViewDetail = it },
                    onViewLabel = { assetToViewLabel = it },
                    onDeleteAsset = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Mode pemeliharaan aktif: penghapusan dinonaktifkan.", "Maintenance mode active: deletion is disabled."),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            assetToDelete = target
                        }
                    }
                )
                else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    val cardListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(
                        state = cardListState,
                        modifier = Modifier.fillMaxSize().testTag("inventory_card_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simlabAdaptiveGridRows(
                            items = filteredAssets,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "inv",
                            keySelector = { it.id.ifBlank { it.code } }
                        ) { asset, compact ->
                            val canEdit = !isReadOnlyMaintenance && AccessPolicy.canAct(AccessAction.MANAGE_ASSETS, userProfile, asset.labId, labs)
                            val canDelete = !isReadOnlyMaintenance && AccessPolicy.canAct(AccessAction.DELETE_ASSET, userProfile, asset.labId, labs)
                            AssetItemCardWithActions(
                                asset = asset,
                                activeLoans = activeLoans,
                                canEdit = canEdit,
                                canDelete = canDelete,
                                isCompact = compact,
                                onEdit = { assetToEdit = asset },
                                onViewDetail = { assetToViewDetail = asset },
                                onViewLabel = { assetToViewLabel = asset },
                                onDelete = { assetToDelete = asset }
                            )
                        }
                        item(key = "inv_bottom_spacer") { Spacer(modifier = Modifier.height(112.dp)) }
                    }
                }
            }
        }
    }

    InventoryDialogHost(
        context = context,
        coroutineScope = coroutineScope,
        userProfile = userProfile,
        labs = labs,
        scopedLabs = scopedLabs,
        selectedLabId = selectedLabId,
        assets = assets,
        filteredAssets = filteredAssets,
        activeLoans = activeLoans,
        allLoans = allScopedLoans,
        categoryOptions = categoryOptions,
        inventoryRepository = inventoryRepository,
        auditRepository = auditRepository,
        workstations = sharedWorkstations,
        workstationRepository = workstationRepository,
        reports = sharedReports,
        maintenanceTasks = sharedMaintenanceTasks,
        opnameSessions = sharedOpnameSessions,
        showAddDialog = showAddDialog,
        assetToEdit = assetToEdit,
        assetToViewDetail = assetToViewDetail,
        assetToViewLabel = assetToViewLabel,
        assetToDelete = assetToDelete,
        showExportCategoryDialog = showExportCategoryDialog,
        showPrintLabelsDialog = showPrintLabelsDialog,
        schoolName = schoolName,
        numberingQrPolicy = numberingQrPolicy,
        reportSignatory = reportSignatory,
        onDismissAdd = { showAddDialog = false },
        onDismissEdit = { assetToEdit = null },
        onDismissDetail = { assetToViewDetail = null },
        onDismissLabel = { assetToViewLabel = null },
        onOpenLabelFromDetail = { assetToViewLabel = it },
        onSwitchDetailToEdit = { target ->
            assetToViewDetail = null
            if (isReadOnlyMaintenance) {
                Toast.makeText(
                    context,
                    SimlabStrings.pick(lang, "Mode pemeliharaan aktif: perubahan data dinonaktifkan.", "Maintenance mode active: data changes are disabled."),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                assetToEdit = target
            }
        },
        onDismissDelete = { assetToDelete = null },
        onDismissExport = { showExportCategoryDialog = false },
        onDismissPrintLabels = { showPrintLabelsDialog = false }
    )

    if (showFocusTableDialog) {
        SimlabFocusTableDialog(
            title = localizedText("Mode Fokus • Inventaris Aset", "Focus Mode • Asset Inventory"),
            countLabel = localizedText("${filteredAssets.size} Aset", "${filteredAssets.size} Assets"),
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTableDialog = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = localizedText("Cari aset...", "Search assets..."),
            filterContent = {
                ConditionFilterChip(
                    label = "${SimlabStrings.all(lang)} (${assets.size})",
                    isSelected = selectedConditionFilter == null && selectedStatusFilter == null,
                    onClick = {
                        selectedConditionFilter = null
                        selectedStatusFilter = null
                    }
                )
                ConditionFilterChip(
                    label = "${AssetCondition.GOOD.labelFor(lang)} ($goodItemCount)",
                    isSelected = selectedConditionFilter == AssetCondition.GOOD.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.GOOD.code) null else AssetCondition.GOOD.code
                    }
                )
                ConditionFilterChip(
                    label = localizedText("Rusak Ringan ($repairItemCount)", "Minor ($repairItemCount)"),
                    isSelected = selectedConditionFilter == AssetCondition.MINOR_DAMAGE.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.MINOR_DAMAGE.code) null else AssetCondition.MINOR_DAMAGE.code
                    }
                )
                ConditionFilterChip(
                    label = "${AssetCondition.HEAVY_DAMAGE.labelFor(lang)} ($heavyItemCount)",
                    isSelected = selectedConditionFilter == AssetCondition.HEAVY_DAMAGE.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.HEAVY_DAMAGE.code) null else AssetCondition.HEAVY_DAMAGE.code
                    }
                )
                ConditionFilterChip(
                    label = "${AssetCondition.LOST.labelFor(lang)} ($lostItemCount)",
                    isSelected = selectedConditionFilter == AssetCondition.LOST.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.LOST.code) null else AssetCondition.LOST.code
                    }
                )
                ConditionFilterChip(
                    label = localizedText("Nonaktif ($nonActiveItemCount)", "Inactive ($nonActiveItemCount)"),
                    isSelected = selectedConditionFilter == FILTER_NONACTIVE_LOST,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == FILTER_NONACTIVE_LOST) null else FILTER_NONACTIVE_LOST
                    }
                )
                ConditionFilterChip(
                    label = SimlabStrings.maintenance(lang),
                    isSelected = selectedStatusFilter == AssetStatus.UNDER_REPAIR.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == AssetStatus.UNDER_REPAIR.code) null else AssetStatus.UNDER_REPAIR.code
                    }
                )
                ConditionFilterChip(
                    label = "${AssetStatus.AVAILABLE.labelFor(lang)} ($availableItemCount)",
                    isSelected = selectedStatusFilter == AssetStatus.AVAILABLE.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == AssetStatus.AVAILABLE.code) null else AssetStatus.AVAILABLE.code
                    }
                )
                LocalLabFilterChips(
                    scopedLabs = scopedLabs,
                    selectedLabCode = selectedLocalLabFilter,
                    showControls = showMultiLabControls,
                    onSelectLab = { selectedLocalLabFilter = it },
                    testTagPrefix = "chip_inventory_focus"
                )
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = AssetSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_inventory"
                )
            },
            isTableView = viewMode == InventoryViewMode.TABLE,
            onViewModeChange = { isTable -> viewMode = if (isTable) InventoryViewMode.TABLE else InventoryViewMode.CARD }
        ) {
            if (filteredAssets.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.Inventory2,
                        title = localizedText("Tidak Ada Aset", "No Assets Found"),
                        subtitle = localizedText("Ubah filter atau kata kunci.", "Adjust filters or keywords.")
                    )
                }
            } else if (viewMode == InventoryViewMode.TABLE) {
                InventoryDataTable(
                    assets = filteredAssets,
                    activeLoans = activeLoans,
                    labs = labs,
                    userProfile = userProfile,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    modifier = Modifier.fillMaxSize(),
                    onEditAsset = { target ->
                        if (!isReadOnlyMaintenance) assetToEdit = target
                    },
                    onViewDetail = { assetToViewDetail = it },
                    onViewLabel = { assetToViewLabel = it },
                    onDeleteAsset = { target ->
                        if (!isReadOnlyMaintenance) assetToDelete = target
                    }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    val focusListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(
                        state = focusListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simlabAdaptiveGridRows(
                            items = filteredAssets,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_inv",
                            keySelector = { it.id.ifBlank { it.code } }
                        ) { asset, compact ->
                            val canEdit = !isReadOnlyMaintenance && AccessPolicy.canAct(AccessAction.MANAGE_ASSETS, userProfile, asset.labId, labs)
                            val canDelete = !isReadOnlyMaintenance && AccessPolicy.canAct(AccessAction.DELETE_ASSET, userProfile, asset.labId, labs)
                            AssetItemCardWithActions(
                                asset = asset,
                                activeLoans = activeLoans,
                                canEdit = canEdit,
                                canDelete = canDelete,
                                isCompact = compact,
                                onEdit = { assetToEdit = asset },
                                onViewDetail = { assetToViewDetail = asset },
                                onViewLabel = { assetToViewLabel = asset },
                                onDelete = { assetToDelete = asset }
                            )
                        }
                        item(key = "focus_inv_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    if (showPrintOfficialReportDialog &&
        consumableRepository != null &&
        workstationRepository != null &&
        reportSignatureRepository != null &&
        appPreferencesRepository != null
    ) {
        val initialLab = remember(scopedLabs, selectedLabId) {
            scopedLabs.firstOrNull { it.code.equals(selectedLabId, ignoreCase = true) }
                ?: scopedLabs.firstOrNull()
        }
        PrintReportDialog(
            initialType = ReportType.INVENTORY,
            initialLab = initialLab,
            lockTargetType = true,
            userProfile = userProfile,
            labs = labs,
            majors = majors,
            generalInfo = generalInfo,
            reportSignatory = reportSignatory,
            schoolLogoBase64 = schoolLogoBase64,
            requests = emptyList(),
            inventoryRepository = inventoryRepository,
            consumableRepository = consumableRepository,
            workstationRepository = workstationRepository,
            reportSignatureRepository = reportSignatureRepository,
            appPreferencesRepository = appPreferencesRepository,
            auditRepository = auditRepository,
            reportVerificationRepository = reportVerificationRepository,
            onDismiss = { showPrintOfficialReportDialog = false }
        )
    }
}
