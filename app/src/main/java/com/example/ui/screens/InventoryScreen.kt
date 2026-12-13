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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Asset
import com.example.data.model.AssetCategory
import com.example.data.model.AssetCondition
import com.example.data.model.AssetStatus
import com.example.data.model.DamageReport
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LoanStatus
import com.example.data.model.MaintenanceTask
import com.example.data.model.SchoolMajor
import com.example.data.model.StockOpnameSession
import com.example.data.model.UserProfile
import com.example.data.model.WorkstationUnit
import com.example.data.repository.AppPreferencesRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.CategoryRepository
import com.example.data.repository.ConsumableRepository
import com.example.data.repository.DefaultListViewMode
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LoanRepository
import com.example.data.repository.ReportSignatureRepository
import com.example.data.repository.ReportVerificationRepository
import com.example.data.repository.SystemGeneralInfo
import com.example.data.repository.SystemNumberingQrPolicy
import com.example.data.repository.SystemReportSignatory
import com.example.data.repository.WorkstationRepository
import com.example.domain.AccessAction
import com.example.domain.AccessPolicy
import com.example.domain.AssetStockPolicy
import com.example.domain.MultiMajorScopePolicy
import com.example.report.ReportType
import com.example.ui.components.AssetItemCardWithActions
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.InventoryDataTable
import com.example.ui.components.InventoryDialogHost
import com.example.ui.components.PrintReportDialog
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

    val assets = remember(sharedAssets, observedAssets, selectedLabId, userProfile, labs) {
        val base = if (sharedAssets != null) {
            if (selectedLabId.isBlank() || selectedLabId == "ALL") sharedAssets
            else sharedAssets.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
        } else observedAssets
        MultiMajorScopePolicy.filterScopedAssets(base, userProfile, labs)
    }
    val allScopedLoans = remember(sharedLoans, observedLoans, selectedLabId, userProfile, labs) {
        val base = if (sharedLoans != null) {
            if (selectedLabId.isBlank() || selectedLabId == "ALL") sharedLoans
            else sharedLoans.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
        } else observedLoans
        MultiMajorScopePolicy.filterScopedLoans(base, userProfile, labs)
    }
    val activeLoans = remember(allScopedLoans) {
        allScopedLoans.filter { l ->
            l.status == LoanStatus.BORROWED.code ||
                l.status == LoanStatus.OVERDUE.code ||
                l.status == LoanStatus.PARTIALLY_RETURNED.code
        }
    }
    val categoryOptions = remember(sharedCategories, observedCategories) {
        val raw = sharedCategories ?: observedCategories
        if (raw.isNotEmpty()) raw else CategoryRepository.DEFAULT_CATEGORIES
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
    var assetToDelete by remember { mutableStateOf<Asset?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var showPrintLabelsDialog by remember { mutableStateOf(false) }
    var showPrintOfficialReportDialog by remember { mutableStateOf(false) }
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }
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

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (scopedLabs.isNotEmpty() && canManageInventory) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_asset")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Tambah Aset", "Add Asset"))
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
                title = localizedText("Inventaris Aset", "Asset Inventory"),
                leadingIcon = Icons.Default.Inventory2
            )

            Spacer(modifier = Modifier.height(12.dp))

            SimlabUniformStatGrid(stats = statItems)

            Spacer(modifier = Modifier.height(12.dp))

            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = localizedText("Cari aset...", "Search assets...")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
            }

            if (conditionSummaryBanner != null) {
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

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                    Text(
                        text = localizedText(
                            "${filteredAssets.size} Aset • ${filteredAssets.sumOf { AssetStockPolicy.effectiveAvailableStock(it, activeLoans) }}/${filteredAssets.sumOf { it.totalStock }} Unit",
                            "${filteredAssets.size} Assets • ${filteredAssets.sumOf { AssetStockPolicy.effectiveAvailableStock(it, activeLoans) }}/${filteredAssets.sumOf { it.totalStock }} Units"
                        ),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SimlabSortMenuChip(
                    options = AssetSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_sort_inventory"
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x1810B981))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable { showExportCategoryDialog = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Share, contentDescription = SimlabStrings.exportExcel(lang), tint = Color(0xFF10B981), modifier = Modifier.size(14.dp))
                            Text(localizedText("Ekspor", "Export"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981), maxLines = 1)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .clickable { onOpenQrScanner() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("btn_scan_qr_inventory"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = localizedText("Pindai QR Aset", "Scan Asset QR"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                            Text(SimlabStrings.scanQr(lang), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        }
                    }

                    if (assets.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x180284C7))
                                .border(1.dp, Color(0xFF0284C7).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable { showPrintLabelsDialog = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("btn_print_inventory_labels"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Print, contentDescription = localizedText("Cetak Label QR", "Print QR Labels"), tint = Color(0xFF0284C7), modifier = Modifier.size(14.dp))
                                Text(localizedText("Label QR", "Labels"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), maxLines = 1)
                            }
                        }
                    }

                    if (canPrintOfficialReport) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x181D4ED8))
                                .border(1.dp, Color(0xFF1D4ED8).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable { showPrintOfficialReportDialog = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("btn_print_official_inventory_report"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Description, contentDescription = localizedText("Cetak Laporan", "Print Report"), tint = Color(0xFF1D4ED8), modifier = Modifier.size(14.dp))
                                Text(localizedText("Laporan", "Report"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), maxLines = 1)
                            }
                        }
                    }

                    if (userProfile?.canManageCategories == true) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .clickable { onNavigateToCategories() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("btn_manage_categories"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Category, contentDescription = localizedText("Kategori", "Categories"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                Text(localizedText("Kategori", "Categories"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (assets.isNotEmpty()) {
                        SimlabFocusTableButton(
                            onClick = { showFocusTableDialog = true },
                            testTag = "btn_focus_inventory_table"
                        )
                    }
                    SimlabViewModeToggle(
                        isTableMode = viewMode == InventoryViewMode.TABLE,
                        onModeChange = { isTable -> viewMode = if (isTable) InventoryViewMode.TABLE else InventoryViewMode.CARD }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val contentState = when {
                filteredAssets.isEmpty() -> 0
                viewMode == InventoryViewMode.TABLE -> 1
                else -> 2
            }

            AnimatedContent(
                targetState = contentState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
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
                        LazyColumn(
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
                                    onDelete = { assetToDelete = asset }
                                )
                            }
                            item(key = "inv_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                        }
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
        assetToDelete = assetToDelete,
        showExportCategoryDialog = showExportCategoryDialog,
        showPrintLabelsDialog = showPrintLabelsDialog,
        schoolName = schoolName,
        numberingQrPolicy = numberingQrPolicy,
        reportSignatory = reportSignatory,
        onDismissAdd = { showAddDialog = false },
        onDismissEdit = { assetToEdit = null },
        onDismissDetail = { assetToViewDetail = null },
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
                    onDeleteAsset = { target ->
                        if (!isReadOnlyMaintenance) assetToDelete = target
                    }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    LazyColumn(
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
