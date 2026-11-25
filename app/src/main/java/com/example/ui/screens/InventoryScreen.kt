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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.example.data.model.AssetCategory
import com.example.data.model.AssetCondition
import com.example.data.model.AssetStatus
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LoanStatus
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.CategoryRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LoanRepository
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.AddAssetDialog
import com.example.ui.components.AssetDetailDialog
import com.example.ui.components.AssetItemCardWithActions
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DeleteAssetConfirmDialog
import com.example.ui.components.EditAssetDialog
import com.example.ui.components.ExcelCategoryExportDialog
import com.example.ui.components.ExcelExportCategoryOption
import com.example.ui.components.InventoryDataTable
import com.example.ui.components.InventoryDialogHost
import com.example.ui.components.InventoryStatMiniCard
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabSortToggleChip
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.util.ExcelExportHelper
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

enum class InventoryViewMode {
    TABLE,
    CARD
}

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
    sharedAssets: List<Asset>? = null,
    sharedLoans: List<EquipmentLoan>? = null,
    sharedCategories: List<AssetCategory>? = null
) {
    val context = LocalContext.current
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
        else loanRepository.observeActiveLoans(selectedLabId, allowedLabIds)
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
    val activeLoans = remember(sharedLoans, observedLoans, selectedLabId, userProfile, labs) {
        val base = if (sharedLoans != null) {
            sharedLoans.filter { l ->
                val isActive = l.status == LoanStatus.BORROWED.code ||
                    l.status == LoanStatus.OVERDUE.code ||
                    l.status == LoanStatus.PARTIALLY_RETURNED.code
                val matchesLab = selectedLabId.isBlank() || selectedLabId == "ALL" ||
                    l.labId.equals(selectedLabId, ignoreCase = true)
                isActive && matchesLab
            }
        } else observedLoans
        MultiMajorScopePolicy.filterScopedLoans(base, userProfile, labs)
    }
    val categoryOptions = remember(sharedCategories, observedCategories) {
        val raw = sharedCategories ?: observedCategories
        if (raw.isNotEmpty()) raw else CategoryRepository.DEFAULT_CATEGORIES
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedConditionFilter by remember { mutableStateOf<String?>(null) }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(RecordSortOrder.NEWEST) }
    var viewMode by remember { mutableStateOf(InventoryViewMode.TABLE) }

    var showAddDialog by remember { mutableStateOf(false) }
    var assetToEdit by remember { mutableStateOf<Asset?>(null) }
    var assetToViewDetail by remember { mutableStateOf<Asset?>(null) }
    var assetToDelete by remember { mutableStateOf<Asset?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }

    val filteredAssets = remember(assets, searchQuery, selectedConditionFilter, selectedStatusFilter, sortOrder) {
        val base = assets.filter { asset ->
            val matchesQuery = searchQuery.isBlank() ||
                asset.name.contains(searchQuery, ignoreCase = true) ||
                asset.code.contains(searchQuery, ignoreCase = true) ||
                asset.brand.contains(searchQuery, ignoreCase = true) ||
                asset.categoryName.contains(searchQuery, ignoreCase = true)
            val matchesCondition = selectedConditionFilter == null || asset.condition == selectedConditionFilter
            val matchesStatus = selectedStatusFilter == null || asset.status == selectedStatusFilter
            matchesQuery && matchesCondition && matchesStatus
        }
        RecordSortUtils.sortAssets(base, sortOrder)
    }

    val totalCount = assets.size
    val goodCount = assets.count { it.condition == AssetCondition.GOOD.code }
    val repairCount = assets.count {
        it.condition == AssetCondition.MINOR_DAMAGE.code ||
            it.condition == AssetCondition.HEAVY_DAMAGE.code ||
            it.status == AssetStatus.UNDER_REPAIR.code
    }
    val lostOrDisposedCount = assets.count {
        it.condition == AssetCondition.LOST.code || it.status == AssetStatus.DISPOSED.code
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (scopedLabs.isNotEmpty() && userProfile?.banned != true) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = TealDark,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_asset")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Aset")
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
                text = "Inventaris & Sarana Lab",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Tabel pengelolaan aset, kondisi fisik, dan status maintenance",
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
                InventoryStatMiniCard("Total Aset", totalCount.toString(), Icons.Default.Inventory2, TealLight, Color(0x2014B8A6))
                InventoryStatMiniCard("Kondisi Baik", goodCount.toString(), Icons.Default.CheckCircle, Color(0xFF10B981), Color(0x2010B981))
                InventoryStatMiniCard("Perlu Perbaikan", repairCount.toString(), Icons.Default.Build, Color(0xFFF59E0B), Color(0x20F59E0B))
                InventoryStatMiniCard("Hilang / Nonaktif", lostOrDisposedCount.toString(), Icons.Default.Warning, Color(0xFFEF4444), Color(0x20EF4444))
            }

            Spacer(modifier = Modifier.height(12.dp))

            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = "Cari nama alat, kode, merk, atau kategori..."
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip(
                    label = "Semua (${assets.size})",
                    isSelected = selectedConditionFilter == null && selectedStatusFilter == null,
                    onClick = {
                        selectedConditionFilter = null
                        selectedStatusFilter = null
                    }
                )
                ConditionFilterChip(
                    label = "Baik ($goodCount)",
                    isSelected = selectedConditionFilter == AssetCondition.GOOD.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.GOOD.code) null else AssetCondition.GOOD.code
                    }
                )
                ConditionFilterChip(
                    label = "Rusak Ringan",
                    isSelected = selectedConditionFilter == AssetCondition.MINOR_DAMAGE.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.MINOR_DAMAGE.code) null else AssetCondition.MINOR_DAMAGE.code
                    }
                )
                ConditionFilterChip(
                    label = "Rusak Berat",
                    isSelected = selectedConditionFilter == AssetCondition.HEAVY_DAMAGE.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.HEAVY_DAMAGE.code) null else AssetCondition.HEAVY_DAMAGE.code
                    }
                )
                ConditionFilterChip(
                    label = "Maintenance",
                    isSelected = selectedStatusFilter == AssetStatus.UNDER_REPAIR.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == AssetStatus.UNDER_REPAIR.code) null else AssetStatus.UNDER_REPAIR.code
                    }
                )
                ConditionFilterChip(
                    label = "Tersedia",
                    isSelected = selectedStatusFilter == AssetStatus.AVAILABLE.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == AssetStatus.AVAILABLE.code) null else AssetStatus.AVAILABLE.code
                    }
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
                        text = "Menampilkan ${filteredAssets.size} Aset",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    SimlabSortToggleChip(
                        sortOrder = sortOrder,
                        onToggle = { sortOrder = sortOrder.toggled() },
                        testTag = "btn_sort_inventory"
                    )
                    if (userProfile?.canManageCategories == true) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(TealDark.copy(alpha = 0.14f))
                                .border(1.dp, TealDark.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .clickable { onNavigateToCategories() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("btn_manage_categories")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Category, contentDescription = "Kelola Kategori", tint = TealLight, modifier = Modifier.size(13.dp))
                                Text("Kategori", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealLight, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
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

                InventoryViewModeSwitcher(viewMode = viewMode, onModeChange = { viewMode = it })
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (filteredAssets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tidak ada aset yang sesuai kriteria pencarian.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else if (viewMode == InventoryViewMode.TABLE) {
                InventoryDataTable(
                    assets = filteredAssets,
                    activeLoans = activeLoans,
                    labs = labs,
                    userProfile = userProfile,
                    modifier = Modifier.weight(1f),
                    onEditAsset = { assetToEdit = it },
                    onViewDetail = { assetToViewDetail = it },
                    onDeleteAsset = { assetToDelete = it }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    val rows = remember(filteredAssets, columns) { filteredAssets.chunked(columns) }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(rows, key = { row -> row.joinToString("|") { it.id.ifBlank { it.code } } }) { rowAssets ->
                            SimlabEqualHeightRow(rowItems = rowAssets, columns = columns, isCompact = isCompact) { asset, compact ->
                                val matchedLab = labs.firstOrNull { it.code.equals(asset.labId, ignoreCase = true) }
                                val canEdit = if (matchedLab != null) userProfile?.hasLabScope(matchedLab) == true else userProfile?.hasLabScope(asset.labId) == true
                                val canDelete = if (matchedLab != null) MultiMajorScopePolicy.canUserApproveInLab(userProfile, matchedLab) else userProfile?.canAdminLab(asset.labId) == true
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
                        }
                        item { Spacer(modifier = Modifier.height(84.dp)) }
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
        categoryOptions = categoryOptions,
        inventoryRepository = inventoryRepository,
        auditRepository = auditRepository,
        showAddDialog = showAddDialog,
        assetToEdit = assetToEdit,
        assetToViewDetail = assetToViewDetail,
        assetToDelete = assetToDelete,
        showExportCategoryDialog = showExportCategoryDialog,
        onDismissAdd = { showAddDialog = false },
        onDismissEdit = { assetToEdit = null },
        onDismissDetail = { assetToViewDetail = null },
        onSwitchDetailToEdit = { target ->
            assetToViewDetail = null
            assetToEdit = target
        },
        onDismissDelete = { assetToDelete = null },
        onDismissExport = { showExportCategoryDialog = false }
    )
}

@Composable
private fun InventoryViewModeSwitcher(
    viewMode: InventoryViewMode,
    onModeChange: (InventoryViewMode) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(
            Triple(InventoryViewMode.TABLE, Icons.AutoMirrored.Filled.ViewList, "Tabel"),
            Triple(InventoryViewMode.CARD, Icons.Default.ViewAgenda, "Kartu")
        ).forEach { (mode, icon, label) ->
            val selected = viewMode == mode
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) TealDark else Color.Transparent)
                    .clickable { onModeChange(mode) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        imageVector = icon,
                        contentDescription = "Mode $label",
                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
