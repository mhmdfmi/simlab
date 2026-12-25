package com.example.ui.screens.inventory

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.ConsumableTxType
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.shared.DefaultListViewMode
import com.example.domain.shared.AccessPolicy
import com.example.domain.shared.LocalLabFilterHelper
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.LocalLabFilterChips
import com.example.ui.components.inventory.ConsumableDataTable
import com.example.ui.components.inventory.ConsumableFormDialog
import com.example.ui.components.inventory.ConsumableTransactionDialog
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabFocusTableButton
import com.example.ui.components.shared.SimlabFocusTableDialog
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabOperationalListScaffold
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState
import com.example.ui.components.shared.SimlabSortMenuChip
import com.example.ui.components.shared.SimlabSortToggleChip
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.SimlabToolbarActionChip
import com.example.ui.components.shared.SimlabViewModeToggle
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.ExcelExportHelper
import com.example.util.OperationalSortOption
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

private enum class ConsumableViewMode {
    TABLE,
    CARD
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConsumablesScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    consumables: List<ConsumableItem>,
    consumableLogs: List<ConsumableTransaction>,
    consumableRepository: ConsumableRepository,
    auditRepository: AuditRepository,
    categories: List<AssetCategory> = emptyList(),
    defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE,
    defaultMinStock: Int = 5,
    isReadOnlyMaintenance: Boolean = false
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    val canOperate = userProfile?.isActiveApproved == true && !isReadOnlyMaintenance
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
    val allowedLabSet = remember(scopedLabs) {
        scopedLabs.map { it.code.uppercase() }.toSet()
    }

    val scopedItems = remember(consumables, selectedLabId, selectedLocalLabFilter, userProfile, allowedLabSet) {
        consumables.filter { item ->
            val inLab = selectedLabId.isBlank() || selectedLabId == "ALL" || item.labId.equals(selectedLabId, ignoreCase = true)
            val inScope = userProfile?.hasGlobalLabAccess == true || item.labId.uppercase() in allowedLabSet
            inLab && inScope && LocalLabFilterHelper.matchesLab(item.labId, selectedLocalLabFilter)
        }
    }
    val scopedLogs = remember(consumableLogs, selectedLabId, selectedLocalLabFilter, userProfile, allowedLabSet) {
        consumableLogs.filter { log ->
            val inLab = selectedLabId.isBlank() || selectedLabId == "ALL" || log.labId.equals(selectedLabId, ignoreCase = true)
            val inScope = userProfile?.hasGlobalLabAccess == true || log.labId.uppercase() in allowedLabSet
            inLab && inScope && LocalLabFilterHelper.matchesLab(log.labId, selectedLocalLabFilter)
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var stockFilter by remember { mutableStateOf<String?>(null) } // null, "LOW", "OUT"
    var sortOption by remember { mutableStateOf(OperationalSortOption.NEWEST) }
    var logSortOrder by remember { mutableStateOf(RecordSortOrder.NEWEST) }
    var viewMode by remember(defaultViewMode) {
        mutableStateOf(
            if (defaultViewMode == DefaultListViewMode.CARDS) ConsumableViewMode.CARD else ConsumableViewMode.TABLE
        )
    }
    var showFocusDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ConsumableItem?>(null) }
    var txTarget by remember { mutableStateOf<Pair<ConsumableItem, ConsumableTxType>?>(null) }
    var deletingItem by remember { mutableStateOf<ConsumableItem?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val filteredItems = remember(scopedItems, searchQuery, stockFilter, sortOption) {
        val q = searchQuery.trim()
        val matched = scopedItems.filter { item ->
            val matchQ = q.isBlank() ||
                item.name.contains(q, ignoreCase = true) ||
                item.code.contains(q, ignoreCase = true) ||
                item.category.contains(q, ignoreCase = true) ||
                item.labId.contains(q, ignoreCase = true)
            val matchFilter = when (stockFilter) {
                "LOW" -> item.isLowStock
                "OUT" -> item.isOutOfStock
                else -> true
            }
            matchQ && matchFilter
        }
        RecordSortUtils.sortConsumables(matched, sortOption)
    }

    val filteredLogs = remember(scopedLogs, searchQuery, logSortOrder) {
        val q = searchQuery.trim()
        val matched = scopedLogs.filter { log ->
            q.isBlank() ||
                log.consumableName.contains(q, ignoreCase = true) ||
                log.purposeOrSource.contains(q, ignoreCase = true) ||
                log.actorName.contains(q, ignoreCase = true) ||
                log.labId.contains(q, ignoreCase = true)
        }
        RecordSortUtils.sortConsumableLogs(matched, logSortOrder)
    }

    val lowCount = remember(scopedItems) { scopedItems.count { it.isLowStock && !it.isOutOfStock } }
    val outCount = remember(scopedItems) { scopedItems.count { it.isOutOfStock } }
    val dateFmt = remember(lang) {
        SimpleDateFormat("dd MMM, HH:mm", if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID"))
    }

    val exportActionClick = {
        ExcelExportHelper.exportConsumables(
            context = context,
            items = filteredItems,
            labFilter = LocalLabFilterHelper.effectiveExportLabFilter(selectedLabId, selectedLocalLabFilter),
            actorName = userProfile?.name ?: "Staf Lab",
            language = lang
        ).onFailure { err ->
            Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
        }
        Unit
    }

    SimlabOperationalListScaffold(
        headerTitle = SimlabStrings.consumables(lang),
        headerSubtitle = localizedText(
            "Stok bahan habis pakai & riwayat mutasi lab",
            "Consumable supplies & stock mutation ledger"
        ),
        headerIcon = Icons.Default.Cable,
        stats = listOf(
            SimlabMiniStatItem(localizedText("Total Item", "Total Items"), "${scopedItems.size}", localizedText("Terdaftar", "Registered"), Icons.Default.Inventory2, TealDark),
            SimlabMiniStatItem(localizedText("Stok Menipis", "Low Stock"), "$lowCount", localizedText("Perlu restock", "Restock soon"), Icons.Default.Warning, Color(0xFFF59E0B)),
            SimlabMiniStatItem(localizedText("Stok Habis", "Out of Stock"), "$outCount", localizedText("Kritis", "Critical"), Icons.Default.RemoveCircleOutline, Color(0xFFEF4444)),
            SimlabMiniStatItem(localizedText("Mutasi Log", "Ledger Logs"), "${scopedLogs.size}", localizedText("Tercatat", "Recorded"), Icons.Default.History, Color(0xFF0284C7))
        ),
        topTabsContent = {
            TabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(localizedText("Stok (${scopedItems.size})", "Stock (${scopedItems.size})"), fontSize = 12.sp) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(localizedText("Mutasi (${scopedLogs.size})", "Ledger (${scopedLogs.size})"), fontSize = 12.sp) }
                )
            }
        },
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        searchPlaceholder = localizedText("Cari bahan, kode, atau kategori...", "Search item, code, or category..."),
        searchTestTag = "input_search_consumables",
        filterChipsContent = if (selectedTab == 0) {
            {
                ConditionFilterChip(
                    label = SimlabStrings.all(lang),
                    count = scopedItems.size,
                    isSelected = stockFilter == null,
                    onClick = { stockFilter = null }
                )
                ConditionFilterChip(
                    label = localizedText("Stok Menipis", "Low Stock"),
                    count = scopedItems.count { it.isLowStock },
                    isSelected = stockFilter == "LOW",
                    onClick = { stockFilter = if (stockFilter == "LOW") null else "LOW" }
                )
                ConditionFilterChip(
                    label = localizedText("Habis", "Out of Stock"),
                    count = outCount,
                    isSelected = stockFilter == "OUT",
                    onClick = { stockFilter = if (stockFilter == "OUT") null else "OUT" }
                )
                LocalLabFilterChips(
                    scopedLabs = scopedLabs,
                    selectedLabCode = selectedLocalLabFilter,
                    showControls = showMultiLabControls,
                    onSelectLab = { selectedLocalLabFilter = it },
                    testTagPrefix = "chip_consumable"
                )
            }
        } else if (showMultiLabControls) {
            {
                LocalLabFilterChips(
                    scopedLabs = scopedLabs,
                    selectedLabCode = selectedLocalLabFilter,
                    showControls = showMultiLabControls,
                    onSelectLab = { selectedLocalLabFilter = it },
                    testTagPrefix = "chip_consumable_log"
                )
            }
        } else null,
        countText = if (selectedTab == 0) {
            localizedText(
                "${filteredItems.size} Bahan • ${filteredItems.sumOf { it.currentStock.coerceAtLeast(0) }} Total Stok",
                "${filteredItems.size} Items • ${filteredItems.sumOf { it.currentStock.coerceAtLeast(0) }} Total Units"
            )
        } else {
            localizedText("${filteredLogs.size} Mutasi Stok", "${filteredLogs.size} Stock Mutations")
        },
        sortContent = {
            if (selectedTab == 0) {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_sort_consumables"
                )
            } else {
                SimlabSortToggleChip(
                    sortOrder = logSortOrder,
                    onToggle = { logSortOrder = logSortOrder.toggled() },
                    testTag = "btn_sort_consumable_logs"
                )
            }
        },
        exportAction = if (selectedTab == 0) {
            { compact ->
                SimlabToolbarActionChip(
                    label = localizedText("Ekspor", "Export"),
                    icon = Icons.Default.Share,
                    accentColor = Color(0xFF10B981),
                    compact = compact,
                    contentDescription = SimlabStrings.exportExcel(lang),
                    onClick = exportActionClick,
                    modifier = Modifier.testTag("btn_export_consumables_xlsx")
                )
            }
        } else null,
        focusButton = if (selectedTab == 0 && scopedItems.isNotEmpty()) {
            { compact ->
                SimlabFocusTableButton(
                    onClick = { showFocusDialog = true },
                    testTag = "btn_focus_consumables_table",
                    compact = compact
                )
            }
        } else null,
        viewToggle = if (selectedTab == 0) {
            { compact ->
                SimlabViewModeToggle(
                    isTableMode = viewMode == ConsumableViewMode.TABLE,
                    onModeChange = { isTable ->
                        viewMode = if (isTable) ConsumableViewMode.TABLE else ConsumableViewMode.CARD
                    },
                    compact = compact
                )
            }
        } else null,
        mainFab = if (canOperate && scopedLabs.isNotEmpty() && selectedTab == 0) {
            {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_consumable")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Tambah Bahan", "Add Consumable"))
                }
            }
        } else null
    ) {
        if (selectedTab == 0) {
            val contentState = when {
                filteredItems.isEmpty() -> 0
                viewMode == ConsumableViewMode.TABLE -> 1
                else -> 2
            }
            AnimatedContent(
                targetState = contentState,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "consumables_view_mode"
            ) { state ->
                when (state) {
                    0 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        SimlabEmptyState(
                            icon = Icons.Default.Cable,
                            title = localizedText("Belum Ada Bahan", "No Consumables Yet"),
                            subtitle = localizedText(
                                "Tambahkan Kabel UTP, RJ45, atau Pasta Termal untuk memantau stok.",
                                "Add UTP cables, RJ45 plugs, or thermal paste to track stock."
                            )
                        )
                    }
                    1 -> ConsumableDataTable(
                        items = filteredItems,
                        labs = labs,
                        userProfile = userProfile,
                        canOperate = canOperate,
                        onUseStock = { txTarget = it to ConsumableTxType.OUT },
                        onRestock = { txTarget = it to ConsumableTxType.IN },
                        onEditItem = { editingItem = it },
                        onDeleteItem = { deletingItem = it },
                        modifier = Modifier.fillMaxSize()
                    )
                    else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isCompact = maxWidth < 380.dp
                        val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                        val cardListState = rememberSimlabLookaheadLazyListState()
                        LazyColumn(
                            state = cardListState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            simlabAdaptiveGridRows(
                                items = filteredItems,
                                columns = columns,
                                isCompact = isCompact,
                                keyPrefix = "bhp",
                                keySelector = { it.id.ifBlank { it.code } }
                            ) { item, _ ->
                                ConsumableItemCard(
                                    item = item,
                                    canOperate = canOperate,
                                    canDelete = AccessPolicy.canOperateLab(userProfile, item.labId, labs),
                                    onUseStock = { txTarget = item to ConsumableTxType.OUT },
                                    onRestock = { txTarget = item to ConsumableTxType.IN },
                                    onEdit = { editingItem = item },
                                    onDelete = { deletingItem = item }
                                )
                            }
                            item(key = "bhp_bottom_spacer") { Spacer(modifier = Modifier.height(104.dp)) }
                        }
                    }
                }
            }
        } else {
            if (filteredLogs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.History,
                        title = localizedText("Belum Ada Riwayat Mutasi", "No Stock Transactions Yet"),
                        subtitle = localizedText(
                            "Setiap pemakaian dan penambahan stok bahan habis pakai tercatat permanen di sini.",
                            "Every consumable restock and usage is permanently logged here."
                        )
                    )
                }
            } else {
                val logsListState = rememberSimlabLookaheadLazyListState()
                LazyColumn(
                    state = logsListState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = filteredLogs,
                        key = { it.id },
                        contentType = { "consumable_log_row" }
                    ) { log ->
                        val isIn = log.typeEnum == ConsumableTxType.IN
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(log.consumableName, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(log.purposeOrSource, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                val timeStr = log.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "-"
                                Text("${log.labId} • ${log.actorName} • $timeStr", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SimlabStatusBadge(
                                    text = if (isIn) "+${log.quantity}" else "-${log.quantity}",
                                    variant = if (isIn) BadgeVariant.SUCCESS else BadgeVariant.INFO
                                )
                                Text(
                                    text = "${log.beforeStock} → ${log.afterStock}",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(40.dp)) }
                }
            }
        }
    }

    if (showFocusDialog) {
        SimlabFocusTableDialog(
            title = localizedText("Mode Fokus • Bahan Habis Pakai", "Focus Mode • Consumables"),
            countLabel = localizedText("${filteredItems.size} Bahan", "${filteredItems.size} Items"),
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusDialog = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = localizedText("Cari bahan, kode, atau kategori...", "Search item, code, or category..."),
            filterContent = {
                ConditionFilterChip(
                    label = SimlabStrings.all(lang),
                    count = scopedItems.size,
                    isSelected = stockFilter == null,
                    onClick = { stockFilter = null }
                )
                ConditionFilterChip(
                    label = localizedText("Stok Menipis", "Low Stock"),
                    count = scopedItems.count { it.isLowStock },
                    isSelected = stockFilter == "LOW",
                    onClick = { stockFilter = if (stockFilter == "LOW") null else "LOW" }
                )
                ConditionFilterChip(
                    label = localizedText("Habis", "Out of Stock"),
                    count = outCount,
                    isSelected = stockFilter == "OUT",
                    onClick = { stockFilter = if (stockFilter == "OUT") null else "OUT" }
                )
                LocalLabFilterChips(
                    scopedLabs = scopedLabs,
                    selectedLabCode = selectedLocalLabFilter,
                    showControls = showMultiLabControls,
                    onSelectLab = { selectedLocalLabFilter = it },
                    testTagPrefix = "chip_consumable_focus"
                )
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_consumables"
                )
            },
            isTableView = viewMode == ConsumableViewMode.TABLE,
            onViewModeChange = { isTable ->
                viewMode = if (isTable) ConsumableViewMode.TABLE else ConsumableViewMode.CARD
            }
        ) {
            if (filteredItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.Cable,
                        title = localizedText("Belum Ada Bahan", "No Consumables Yet"),
                        subtitle = localizedText("Ubah filter atau kata kunci.", "Adjust filters or keywords.")
                    )
                }
            } else if (viewMode == ConsumableViewMode.TABLE) {
                ConsumableDataTable(
                    items = filteredItems,
                    labs = labs,
                    userProfile = userProfile,
                    canOperate = canOperate,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    onUseStock = { txTarget = it to ConsumableTxType.OUT },
                    onRestock = { txTarget = it to ConsumableTxType.IN },
                    onEditItem = { editingItem = it },
                    onDeleteItem = { deletingItem = it },
                    modifier = Modifier.fillMaxSize()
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
                            items = filteredItems,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_bhp",
                            keySelector = { it.id.ifBlank { it.code } }
                        ) { item, _ ->
                            ConsumableItemCard(
                                item = item,
                                canOperate = canOperate,
                                canDelete = AccessPolicy.canOperateLab(userProfile, item.labId, labs),
                                onUseStock = { txTarget = item to ConsumableTxType.OUT },
                                onRestock = { txTarget = item to ConsumableTxType.IN },
                                onEdit = { editingItem = item },
                                onDelete = { deletingItem = item }
                            )
                        }
                        item(key = "focus_bhp_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingItem != null) {
        ConsumableFormDialog(
            labs = scopedLabs,
            defaultLabId = selectedLabId,
            initial = editingItem,
            categories = categories,
            existingConsumables = consumables,
            defaultMinStock = defaultMinStock,
            isSubmitting = isBusy,
            onDismiss = {
                showCreateDialog = false
                editingItem = null
            },
            onSave = { item ->
                isBusy = true
                scope.launch {
                    var resolvedCode = item.code
                    val res = consumableRepository.saveConsumable(
                        item = item.copy(createdBy = item.createdBy.ifBlank { userProfile?.id.orEmpty() }),
                        actorName = userProfile?.name ?: "Staf Lab",
                        autoResolveDuplicateCode = true,
                        onCodeResolved = { resolvedCode = it }
                    )
                    isBusy = false
                    res.onSuccess { docId ->
                        if (resolvedCode != item.code) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(
                                    lang,
                                    "Kode disesuaikan otomatis menjadi $resolvedCode karena duplikat di lab ini.",
                                    "Code auto-adjusted to $resolvedCode to avoid duplicates in this lab."
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Staf Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = if (editingItem == null) "CREATE_CONSUMABLE" else "UPDATE_CONSUMABLE",
                            entityType = "CONSUMABLE",
                            entityId = docId,
                            labId = item.labId,
                            details = "$resolvedCode • ${item.name} (${item.currentStock} ${item.unit})"
                        )
                        showCreateDialog = false
                        editingItem = null
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    txTarget?.let { (item, txType) ->
        ConsumableTransactionDialog(
            item = item,
            txType = txType,
            isSubmitting = isBusy,
            onDismiss = { txTarget = null },
            onConfirm = { qty, purpose ->
                isBusy = true
                scope.launch {
                    val res = consumableRepository.recordTransaction(
                        consumableId = item.id,
                        txType = txType,
                        quantity = qty,
                        purposeOrSource = purpose,
                        actorId = userProfile?.id.orEmpty(),
                        actorName = userProfile?.name ?: "Staf Lab"
                    )
                    isBusy = false
                    res.onSuccess { afterStock ->
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Staf Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = if (txType == ConsumableTxType.IN) "CONSUMABLE_RESTOCK" else "CONSUMABLE_USAGE",
                            entityType = "CONSUMABLE",
                            entityId = item.id,
                            labId = item.labId,
                            details = "${item.name} (${txType.code} $qty ${item.unit} -> sisa $afterStock): $purpose"
                        )
                        txTarget = null
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    deletingItem?.let { item ->
        SimlabConfirmDialog(
            title = localizedText("Hapus ${item.name}?", "Delete ${item.name}?"),
            message = localizedText(
                "Item bahan habis pakai ${item.code} akan dihapus dari daftar stok Lab ${item.labId}.",
                "Consumable item ${item.code} will be removed from Lab ${item.labId}."
            ),
            confirmText = SimlabStrings.delete(lang),
            dismissText = SimlabStrings.cancel(lang),
            accentColor = Color(0xFFDC2626),
            onConfirm = {
                deletingItem = null
                scope.launch {
                    consumableRepository.deleteConsumable(item.id)
                        .onSuccess {
                            auditRepository.logActivity(
                                actorId = userProfile?.id.orEmpty(),
                                actorName = userProfile?.name ?: "Staf Lab",
                                actorRole = userProfile?.role ?: "staf_lab",
                                action = "DELETE_CONSUMABLE",
                                entityType = "CONSUMABLE",
                                entityId = item.id,
                                labId = item.labId,
                                details = "Menghapus BHP ${item.code} • ${item.name} (${item.currentStock} ${item.unit})"
                            )
                        }
                        .onFailure { err ->
                            Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                        }
                }
            },
            onDismiss = { deletingItem = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsumableItemCard(
    item: ConsumableItem,
    canOperate: Boolean,
    canDelete: Boolean,
    onUseStock: () -> Unit,
    onRestock: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val badgeVariant = when {
        item.isOutOfStock -> BadgeVariant.DANGER
        item.isLowStock -> BadgeVariant.WARNING
        else -> BadgeVariant.SUCCESS
    }
    val badgeText = when {
        item.isOutOfStock -> localizedText("Habis", "Out of Stock")
        item.isLowStock -> localizedText("Stok Menipis", "Low Stock")
        else -> localizedText("Aman", "Sufficient")
    }
    val itemKey = item.id.ifBlank { item.code }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("card_consumable_$itemKey"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${item.labId} • ${item.code}",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0284C7),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            SimlabStatusBadge(text = badgeText, variant = badgeVariant)
        }
        Text(item.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = "${item.category} • ${localizedText("Batas min", "Min threshold")}: ${item.minStock} ${item.unit}",
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (item.notes.isNotBlank()) {
            Text(item.notes, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${item.currentStock} ${item.unit}",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (item.isLowStock) Color(0xFFEF4444) else Color(0xFF059669),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text(
                text = localizedText("Stok saat ini", "Current stock"),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (canOperate) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f).padding(end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onUseStock,
                        enabled = item.currentStock > 0,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("btn_use_consumable_$itemKey")
                    ) {
                        Text(localizedText("- Pakai", "- Use"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onRestock,
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("btn_restock_consumable_$itemKey")
                    ) {
                        Text(localizedText("+ Restock", "+ Restock"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("btn_edit_consumable_$itemKey")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = SimlabStrings.edit(lang), modifier = Modifier.size(18.dp))
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("btn_delete_consumable_$itemKey")
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = SimlabStrings.delete(lang),
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
