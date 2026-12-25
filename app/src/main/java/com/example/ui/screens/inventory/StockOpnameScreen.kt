package com.example.ui.screens.inventory

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.model.inventory.Asset
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.OpnameItemCheckStatus
import com.example.data.model.inventory.OpnameSessionStatus
import com.example.data.model.inventory.StockOpnameItem
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.shared.DefaultListViewMode
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.StockOpnameRepository
import com.example.domain.shared.AccessPolicy
import com.example.domain.shared.LocalLabFilterHelper
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.LocalLabFilterChips
import com.example.ui.components.inventory.CreateOpnameSessionDialog
import com.example.ui.components.inventory.OpnameChecklistItemCard
import com.example.ui.components.inventory.OpnameItemCheckDialog
import com.example.ui.components.inventory.OpnameSessionCard
import com.example.ui.components.inventory.OpnameSessionItemsDataTable
import com.example.ui.components.inventory.OpnameSessionsDataTable
import com.example.ui.components.inventory.QrScannerDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabFocusTableButton
import com.example.ui.components.shared.SimlabFocusTableDialog
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabOperationalListScaffold
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState
import com.example.ui.components.shared.SimlabSortMenuChip
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.SimlabToolbarActionChip
import com.example.ui.components.shared.SimlabViewModeToggle
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.util.ExcelExportHelper
import com.example.util.OperationalSortOption
import com.example.util.RecordSortUtils
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockOpnameScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    stockOpnameRepository: StockOpnameRepository,
    inventoryRepository: InventoryRepository,
    auditRepository: AuditRepository,
    sharedOpnameSessions: List<StockOpnameSession>? = null,
    sharedAssets: List<Asset>? = null,
    generalInfo: com.example.data.repository.governance.SystemGeneralInfo = com.example.data.repository.governance.SystemGeneralInfo(),
    defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE,
    isReadOnlyMaintenance: Boolean = false
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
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
    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
    }

    var sessionLimit by remember { mutableLongStateOf(StockOpnameRepository.DEFAULT_SESSIONS_LIMIT) }
    val useSharedSessions = sharedOpnameSessions != null && sessionLimit <= StockOpnameRepository.DEFAULT_SESSIONS_LIMIT

    val sessionsFallbackFlow = remember(useSharedSessions, selectedLabId, allowedLabIds, stockOpnameRepository, sessionLimit) {
        if (useSharedSessions) emptyFlow()
        else stockOpnameRepository.observeSessions(selectedLabId, allowedLabIds, limit = sessionLimit)
    }
    val assetsFallbackFlow = remember(sharedAssets == null, selectedLabId, allowedLabIds, inventoryRepository) {
        if (sharedAssets != null) emptyFlow()
        else inventoryRepository.observeAssets(selectedLabId, allowedLabIds)
    }
    val observedSessions by sessionsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val observedAssets by assetsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val allScopedSessions = remember(useSharedSessions, sharedOpnameSessions, observedSessions, selectedLabId, userProfile, labs) {
        val base = if (useSharedSessions) {
            if (selectedLabId.isBlank() || selectedLabId == "ALL") sharedOpnameSessions
            else sharedOpnameSessions.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
        } else observedSessions
        MultiMajorScopePolicy.filterScopedOpnameSessions(base, userProfile, labs)
    }
    val sessions = remember(allScopedSessions, selectedLocalLabFilter) {
        allScopedSessions.filter { LocalLabFilterHelper.matchesLab(it.labId, selectedLocalLabFilter) }
    }
    val allScopedAssets = remember(sharedAssets, observedAssets, userProfile, labs) {
        MultiMajorScopePolicy.filterScopedAssets(sharedAssets ?: observedAssets, userProfile, labs)
    }

    var selectedSessionId by remember { mutableStateOf<String?>(null) }
    val selectedSession = remember(allScopedSessions, selectedSessionId) {
        allScopedSessions.firstOrNull { it.id == selectedSessionId }
    }

    var searchQuery by remember { mutableStateOf("") }
    var sessionStatusFilter by remember { mutableStateOf<String?>(null) }
    var itemStatusFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(OperationalSortOption.NEWEST) }
    var isTableMode by remember(defaultViewMode) {
        mutableStateOf(defaultViewMode != DefaultListViewMode.CARDS)
    }
    var showFocusSessionsDialog by remember { mutableStateOf(false) }
    var showFocusItemsDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var isCreatingSession by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<StockOpnameItem?>(null) }
    var editingViaQr by remember { mutableStateOf(false) }
    var isSavingItem by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showFinalizeConfirm by remember { mutableStateOf(false) }
    var isFinalizing by remember { mutableStateOf(false) }
    var pendingDeleteSession by remember { mutableStateOf<StockOpnameSession?>(null) }

    if (selectedSession != null) {
        BackHandler {
            selectedSessionId = null
            searchQuery = ""
            itemStatusFilter = null
        }
    }

    val itemsFlow = remember(selectedSession?.id, stockOpnameRepository) {
        val sid = selectedSession?.id.orEmpty()
        if (sid.isBlank()) emptyFlow() else stockOpnameRepository.observeSessionItems(sid)
    }
    val sessionItems by itemsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val filteredSessions = remember(sessions, searchQuery, sessionStatusFilter, sortOption) {
        val q = searchQuery.trim()
        val filtered = sessions.filter { s ->
            val matchStatus = sessionStatusFilter == null || s.status.equals(sessionStatusFilter, ignoreCase = true)
            val matchQuery = q.isBlank() ||
                s.title.contains(q, ignoreCase = true) ||
                s.labId.contains(q, ignoreCase = true) ||
                s.labName.contains(q, ignoreCase = true) ||
                s.periodLabel.contains(q, ignoreCase = true)
            matchStatus && matchQuery
        }
        RecordSortUtils.sortOpnameSessions(filtered, sortOption)
    }

    val filteredItems = remember(sessionItems, searchQuery, itemStatusFilter, sortOption) {
        val q = searchQuery.trim()
        val filtered = sessionItems.filter { item ->
            val matchStatus = itemStatusFilter == null || item.checkStatus.equals(itemStatusFilter, ignoreCase = true)
            val matchQuery = q.isBlank() ||
                item.assetCode.contains(q, ignoreCase = true) ||
                item.assetName.contains(q, ignoreCase = true) ||
                item.categoryName.contains(q, ignoreCase = true)
            matchStatus && matchQuery
        }
        RecordSortUtils.sortOpnameItems(filtered, sortOption)
    }

    if (selectedSession == null) {
        val draftCount = remember(sessions) { sessions.count { it.sessionStatus == OpnameSessionStatus.DRAFT } }
        val finalCount = remember(sessions) { sessions.count { it.sessionStatus == OpnameSessionStatus.FINALIZED } }
        val totalDiscrepancy = remember(sessions) { sessions.sumOf { it.discrepancyItems } }

        val sessionStats = remember(sessions.size, draftCount, finalCount, totalDiscrepancy, lang) {
            listOf(
                SimlabMiniStatItem(SimlabStrings.pick(lang, "Total Sesi", "Total Sessions"), "${sessions.size}", SimlabStrings.pick(lang, "Semua periode", "All periods"), Icons.AutoMirrored.Filled.FactCheck, TealDark),
                SimlabMiniStatItem(SimlabStrings.pick(lang, "Draft Aktif", "Active Drafts"), "$draftCount", SimlabStrings.pick(lang, "Sedang dicek", "In inspection"), Icons.Default.Inventory2, Color(0xFFD97706)),
                SimlabMiniStatItem(SimlabStrings.pick(lang, "Selesai", "Finalized"), "$finalCount", SimlabStrings.pick(lang, "Sudah sinkron", "Synced"), Icons.Default.CheckCircle, Color(0xFF10B981)),
                SimlabMiniStatItem(SimlabStrings.pick(lang, "Penyesuaian", "Adjustments"), "$totalDiscrepancy", SimlabStrings.pick(lang, "Item selisih", "Variance items"), Icons.Default.Warning, Color(0xFFEF4444))
            )
        }

        SimlabOperationalListScaffold(
            headerTitle = SimlabStrings.pick(lang, "Stock Opname Lab", "Lab Stock Opname"),
            headerSubtitle = SimlabStrings.pick(lang, "Audit stok fisik per Ruang Lab", "Physical stock audit per Lab Room"),
            headerIcon = Icons.AutoMirrored.Filled.FactCheck,
            stats = sessionStats,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = SimlabStrings.pick(lang, "Cari judul sesi, Ruang Lab, atau periode...", "Search session title, Lab Room, or period..."),
            filterChipsContent = {
                ConditionFilterChip(label = SimlabStrings.all(lang), count = sessions.size, isSelected = sessionStatusFilter == null, onClick = { sessionStatusFilter = null })
                ConditionFilterChip(label = SimlabStrings.pick(lang, "Draft", "Draft"), count = draftCount, isSelected = sessionStatusFilter == OpnameSessionStatus.DRAFT.code, onClick = { sessionStatusFilter = OpnameSessionStatus.DRAFT.code })
                ConditionFilterChip(label = SimlabStrings.pick(lang, "Selesai", "Finalized"), count = finalCount, isSelected = sessionStatusFilter == OpnameSessionStatus.FINALIZED.code, onClick = { sessionStatusFilter = OpnameSessionStatus.FINALIZED.code })
                LocalLabFilterChips(
                    scopedLabs = scopedLabs,
                    selectedLabCode = selectedLocalLabFilter,
                    showControls = showMultiLabControls,
                    onSelectLab = { selectedLocalLabFilter = it },
                    testTagPrefix = "chip_opname"
                )
            },
            countText = SimlabStrings.pick(lang, "${filteredSessions.size} Sesi", "${filteredSessions.size} Sessions"),
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_sort_opname_sessions"
                )
            },
            focusButton = { compact ->
                SimlabFocusTableButton(
                    onClick = { showFocusSessionsDialog = true },
                    testTag = "btn_focus_opname_sessions_table",
                    compact = compact
                )
            },
            viewToggle = { compact ->
                SimlabViewModeToggle(
                    isTableMode = isTableMode,
                    onModeChange = { isTableMode = it },
                    compact = compact,
                    tableTag = "btn_opname_sessions_view_table",
                    cardTag = "btn_opname_sessions_view_card"
                )
            },
            bottomFooter = if (allScopedSessions.size >= sessionLimit) {
                {
                    OutlinedButton(
                        onClick = { sessionLimit += StockOpnameRepository.DEFAULT_SESSIONS_LIMIT },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 10.dp)
                            .heightIn(min = 48.dp)
                            .testTag("btn_load_more_opname")
                    ) {
                        Text(
                            text = SimlabStrings.pick(lang, "Muat lebih banyak", "Load more"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else null,
            mainFab = if (canOperate) {
                {
                    FloatingActionButton(
                        onClick = { showCreateDialog = true },
                        containerColor = TealDark,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("fab_create_opname")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Buat Sesi Stock Opname", "Create Stock Opname Session"))
                    }
                }
            } else null
        ) {
            if (filteredSessions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.AutoMirrored.Filled.FactCheck,
                        title = if (sessions.isEmpty()) {
                            SimlabStrings.pick(lang, "Belum Ada Sesi Stock Opname", "No Stock Opname Sessions Yet")
                        } else {
                            SimlabStrings.pick(lang, "Sesi Tidak Ditemukan", "No Sessions Found")
                        },
                        subtitle = if (sessions.isEmpty()) {
                            SimlabStrings.pick(
                                lang,
                                "Mulai sesi untuk memeriksa stok fisik aset di Lab.",
                                "Start a session to verify physical asset stock in the Lab."
                            )
                        } else {
                            SimlabStrings.pick(lang, "Ubah filter status atau kata kunci.", "Adjust status filter or search keywords.")
                        },
                        actionLabel = if (sessions.isEmpty() && canOperate) SimlabStrings.pick(lang, "Buat Sesi", "New Session") else null,
                        onActionClick = if (sessions.isEmpty() && canOperate) ({ showCreateDialog = true }) else null
                    )
                }
            } else if (isTableMode) {
                OpnameSessionsDataTable(
                    sessions = filteredSessions,
                    labs = labs,
                    userProfile = userProfile,
                    canOperate = canOperate,
                    isWideMode = false,
                    isFocusMode = false,
                    onOpenSession = {
                        selectedSessionId = it.id
                        searchQuery = ""
                        itemStatusFilter = null
                    },
                    onDeleteDraft = { pendingDeleteSession = it },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
                    val sessionsListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(
                        state = sessionsListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simlabAdaptiveGridRows(
                            items = filteredSessions,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "opname_session",
                            keySelector = { it.id }
                        ) { session, _ ->
                            OpnameSessionCard(
                                session = session,
                                canDeleteDraft = !isReadOnlyMaintenance && AccessPolicy.canOperateLab(userProfile, session.labId, labs),
                                onOpenSession = {
                                    selectedSessionId = it.id
                                    searchQuery = ""
                                    itemStatusFilter = null
                                },
                                onDeleteDraft = { pendingDeleteSession = it }
                            )
                        }
                        item(key = "opname_sessions_bottom") { Spacer(modifier = Modifier.height(84.dp)) }
                    }
                }
            }
        }
    } else {
        val isDraft = selectedSession.sessionStatus == OpnameSessionStatus.DRAFT
        val (pendingCount, matchCount, adjustedCount) = remember(sessionItems) {
            var pending = 0
            var matched = 0
            var adjusted = 0
            for (item in sessionItems) {
                when (item.itemStatus) {
                    OpnameItemCheckStatus.PENDING -> pending++
                    OpnameItemCheckStatus.MATCH -> matched++
                    OpnameItemCheckStatus.ADJUSTED -> adjusted++
                }
            }
            Triple(pending, matched, adjusted)
        }
        val progress = if (sessionItems.isNotEmpty()) {
            (sessionItems.size - pendingCount).toFloat() / sessionItems.size.toFloat()
        } else 0f

        val detailStats = remember(sessionItems.size, pendingCount, matchCount, adjustedCount, lang) {
            listOf(
                SimlabMiniStatItem(SimlabStrings.pick(lang, "Total Aset", "Total Assets"), "${sessionItems.size}", SimlabStrings.pick(lang, "Target audit", "Audit scope"), Icons.AutoMirrored.Filled.FactCheck, TealDark),
                SimlabMiniStatItem(OpnameItemCheckStatus.PENDING.labelFor(lang), "$pendingCount", SimlabStrings.pick(lang, "Belum dicek", "Unchecked"), Icons.Default.Inventory2, Color(0xFFD97706)),
                SimlabMiniStatItem(OpnameItemCheckStatus.MATCH.labelFor(lang), "$matchCount", SimlabStrings.pick(lang, "Stok cocok", "Exact match"), Icons.Default.CheckCircle, Color(0xFF10B981)),
                SimlabMiniStatItem(OpnameItemCheckStatus.ADJUSTED.labelFor(lang), "$adjustedCount", SimlabStrings.pick(lang, "Penyesuaian", "Adjusted"), Icons.Default.Warning, Color(0xFFEF4444))
            )
        }

        SimlabOperationalListScaffold(
            headerTitle = selectedSession.title,
            headerSubtitle = "${selectedSession.labName.ifBlank { selectedSession.labId }} • ${selectedSession.periodLabel}",
            headerIcon = Icons.AutoMirrored.Filled.FactCheck,
            headerTrailing = {
                SimlabStatusBadge(
                    text = selectedSession.sessionStatus.labelFor(lang),
                    variant = if (isDraft) BadgeVariant.WARNING else BadgeVariant.SUCCESS
                )
            },
            stats = detailStats,
            topTabsContent = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            selectedSessionId = null
                            searchQuery = ""
                            itemStatusFilter = null
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_back_to_opname_sessions")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(SimlabStrings.pick(lang, "Kembali ke Daftar Sesi", "Back to Sessions"), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = SimlabStrings.pick(lang, "Cari kode atau nama aset dalam sesi...", "Search asset code or name in session..."),
            filterChipsContent = {
                ConditionFilterChip(label = SimlabStrings.all(lang), count = sessionItems.size, isSelected = itemStatusFilter == null, onClick = { itemStatusFilter = null })
                ConditionFilterChip(label = OpnameItemCheckStatus.PENDING.labelFor(lang), count = pendingCount, isSelected = itemStatusFilter == OpnameItemCheckStatus.PENDING.code, onClick = { itemStatusFilter = OpnameItemCheckStatus.PENDING.code })
                ConditionFilterChip(label = OpnameItemCheckStatus.MATCH.labelFor(lang), count = matchCount, isSelected = itemStatusFilter == OpnameItemCheckStatus.MATCH.code, onClick = { itemStatusFilter = OpnameItemCheckStatus.MATCH.code })
                ConditionFilterChip(label = OpnameItemCheckStatus.ADJUSTED.labelFor(lang), count = adjustedCount, isSelected = itemStatusFilter == OpnameItemCheckStatus.ADJUSTED.code, onClick = { itemStatusFilter = OpnameItemCheckStatus.ADJUSTED.code })
            },
            extraHeaderBanner = {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = if (isDraft) TealDark else Color(0xFF10B981)
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Dicek: ${sessionItems.size - pendingCount}/${sessionItems.size} • Sesuai: $matchCount • Selisih: $adjustedCount",
                            "Checked: ${sessionItems.size - pendingCount}/${sessionItems.size} • Match: $matchCount • Adjusted: $adjustedCount"
                        ),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isDraft && canOperate) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showQrScanner = true },
                                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_opname_scan_qr")
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(SimlabStrings.pick(lang, "Scan QR Verifikasi", "Scan QR Verify"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { showFinalizeConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_opname_finalize")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(SimlabStrings.pick(lang, "Finalisasi & Sinkron", "Finalize & Sync"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            countText = SimlabStrings.pick(lang, "${filteredItems.size} Aset", "${filteredItems.size} Assets"),
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_sort_opname_items"
                )
            },
            exportAction = { compact ->
                SimlabToolbarActionChip(
                    label = SimlabStrings.pick(lang, "Ekspor", "Export"),
                    icon = Icons.Default.Share,
                    accentColor = Color(0xFF10B981),
                    compact = compact,
                    contentDescription = SimlabStrings.pick(lang, "Ekspor Berita Acara", "Export Official Report"),
                    modifier = Modifier.testTag("btn_opname_export_excel"),
                    onClick = {
                        val res = ExcelExportHelper.exportStockOpnameReport(
                            context = context,
                            session = selectedSession,
                            items = sessionItems,
                            actorName = userProfile?.name ?: SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager"),
                            language = lang
                        )
                        res.onFailure {
                            val errMsg = SimlabStrings.localizeMessage(it.message, lang)
                            Toast.makeText(context, SimlabStrings.pick(lang, "Gagal ekspor: $errMsg", "Export failed: $errMsg"), Toast.LENGTH_LONG).show()
                        }
                    }
                )
            },
            focusButton = { compact ->
                SimlabFocusTableButton(
                    onClick = { showFocusItemsDialog = true },
                    testTag = "btn_focus_opname_table",
                    compact = compact
                )
            },
            viewToggle = { compact ->
                SimlabViewModeToggle(
                    isTableMode = isTableMode,
                    onModeChange = { isTableMode = it },
                    compact = compact,
                    tableTag = "btn_opname_view_table",
                    cardTag = "btn_opname_view_card"
                )
            }
        ) {
            if (filteredItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.Inventory2,
                        title = SimlabStrings.pick(lang, "Tidak Ada Item Opname", "No Opname Items"),
                        subtitle = SimlabStrings.pick(lang, "Tidak ada aset yang cocok dengan filter atau pencarian saat ini.", "No assets match the current filter or search.")
                    )
                }
            } else if (isTableMode) {
                OpnameSessionItemsDataTable(
                    items = filteredItems,
                    isWideMode = false,
                    isFocusMode = false,
                    onItemClick = { item ->
                        if (!isDraft || !canOperate) {
                            Toast.makeText(
                                context,
                                if (isReadOnlyMaintenance) {
                                    SimlabStrings.pick(lang, "Mode pemeliharaan aktif: pemeriksaan opname dinonaktifkan.", "Maintenance mode active: opname edits are disabled.")
                                } else {
                                    SimlabStrings.pick(lang, "Sesi sudah selesai atau hanya baca.", "Session is finalized or read-only.")
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            editingItem = item
                            editingViaQr = item.scannedViaQr
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
                    val itemsListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(
                        state = itemsListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simlabAdaptiveGridRows(
                            items = filteredItems,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "opname_item",
                            keySelector = { it.assetId.ifBlank { it.id } }
                        ) { item, _ ->
                            OpnameChecklistItemCard(
                                item = item,
                                isEditable = isDraft && canOperate,
                                onClick = {
                                    editingItem = item
                                    editingViaQr = item.scannedViaQr
                                }
                            )
                        }
                        item(key = "opname_items_bottom") { Spacer(modifier = Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateOpnameSessionDialog(
            labs = scopedLabs,
            defaultLabId = selectedLabId,
            generalInfo = generalInfo,
            isSubmitting = isCreatingSession,
            onDismiss = { showCreateDialog = false },
            onSubmit = { lab, title, periodLabel, notes ->
                isCreatingSession = true
                coroutineScope.launch {
                    val res = stockOpnameRepository.createSession(
                        lab = lab,
                        title = title,
                        periodLabel = periodLabel,
                        notes = notes,
                        actorUid = userProfile?.id.orEmpty(),
                        actorName = userProfile?.name ?: "Petugas Lab"
                    )
                    isCreatingSession = false
                    res.onSuccess { newSessionId ->
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Petugas Lab",
                            actorRole = userProfile?.role ?: "staf",
                            action = "CREATE_OPNAME_SESSION",
                            entityType = "STOCK_OPNAME",
                            entityId = newSessionId,
                            labId = lab.code,
                            details = "Memulai sesi stock opname '$title' di ${lab.code}"
                        )
                        showCreateDialog = false
                        selectedSessionId = newSessionId
                    }.onFailure { err ->
                        val errMsg = SimlabStrings.localizeMessage(err.message, lang)
                        Toast.makeText(context, SimlabStrings.pick(lang, "Gagal membuat sesi opname: $errMsg", "Failed to create opname session: $errMsg"), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (editingItem != null && selectedSession != null) {
        val currentItem = editingItem!!
        val isDraft = selectedSession.sessionStatus == OpnameSessionStatus.DRAFT
        OpnameItemCheckDialog(
            item = currentItem,
            isQrVerified = editingViaQr,
            isReadOnly = !isDraft || !canOperate,
            isSaving = isSavingItem,
            onDismiss = { editingItem = null; editingViaQr = false },
            onSave = { updated ->
                isSavingItem = true
                coroutineScope.launch {
                    val res = stockOpnameRepository.updateItemCheck(
                        sessionId = selectedSession.id,
                        item = updated,
                        actorUid = userProfile?.id.orEmpty(),
                        actorName = userProfile?.name ?: "Petugas Lab"
                    )
                    isSavingItem = false
                    res.onSuccess {
                        editingItem = null
                        editingViaQr = false
                    }.onFailure { err ->
                        val errMsg = SimlabStrings.localizeMessage(err.message, lang)
                        Toast.makeText(context, SimlabStrings.pick(lang, "Gagal menyimpan cek fisik: $errMsg", "Failed to save physical check: $errMsg"), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showQrScanner && selectedSession != null) {
        val labAssets = remember(allScopedAssets, selectedSession.labId) {
            allScopedAssets.filter { it.labId.equals(selectedSession.labId, ignoreCase = true) }
        }
        QrScannerDialog(
            assets = labAssets,
            title = SimlabStrings.pick(lang, "Scan QR Opname ${selectedSession.labId}", "Opname QR Scan ${selectedSession.labId}"),
            subtitle = SimlabStrings.pick(lang, "Pindai label QR aset/unit di Ruang Lab ${selectedSession.labId} untuk verifikasi fisik.", "Scan the asset/unit QR label in Lab Room ${selectedSession.labId} for physical verification."),
            onDismiss = { showQrScanner = false },
            onAssetUnitFound = { asset, parsed, viaQr ->
                val targetItem = sessionItems.firstOrNull {
                    it.assetId == asset.id || it.assetCode.equals(asset.code, ignoreCase = true)
                }
                showQrScanner = false
                if (targetItem != null) {
                    if (parsed.unitIndex != null) {
                        val tot = parsed.totalUnits?.let { "/$it" }.orEmpty()
                        val label = parsed.unitLabel?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Terpindai ${asset.code} • Unit ${parsed.unitIndex}$tot$label",
                                "Scanned ${asset.code} • Unit ${parsed.unitIndex}$tot$label"
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    editingItem = targetItem
                    editingViaQr = viaQr
                } else {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(lang, "Aset ${asset.code} tidak termasuk dalam daftar sesi opname ini.", "Asset ${asset.code} is not included in this opname session."),
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            onAssetFound = { asset, viaQr ->
                val targetItem = sessionItems.firstOrNull {
                    it.assetId == asset.id || it.assetCode.equals(asset.code, ignoreCase = true)
                }
                showQrScanner = false
                if (targetItem != null) {
                    editingItem = targetItem
                    editingViaQr = viaQr
                } else {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(lang, "Aset ${asset.code} tidak termasuk dalam daftar sesi opname ini.", "Asset ${asset.code} is not included in this opname session."),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }

    if (showFinalizeConfirm && selectedSession != null) {
        AlertDialog(
            onDismissRequest = { if (!isFinalizing) showFinalizeConfirm = false },
            title = { Text(SimlabStrings.pick(lang, "Finalisasi & Sinkronkan Inventaris?", "Finalize & Sync Inventory?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    SimlabStrings.pick(
                        lang,
                        "Hasil hitung fisik '${selectedSession.title}' akan disinkronkan ke master Inventaris. Sesi final tidak dapat diubah.",
                        "Physical counts in '${selectedSession.title}' will sync to master Inventory. Finalized sessions are locked."
                    ),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    enabled = !isFinalizing,
                    onClick = {
                        isFinalizing = true
                        coroutineScope.launch {
                            val res = stockOpnameRepository.finalizeSession(
                                sessionId = selectedSession.id,
                                actorUid = userProfile?.id.orEmpty(),
                                actorName = userProfile?.name ?: "Petugas Lab",
                                actorRole = userProfile?.role ?: "staf"
                            )
                            isFinalizing = false
                            res.onSuccess { summary ->
                                showFinalizeConfirm = false
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(
                                        lang,
                                        "Opname selesai: ${summary.totalAssetsSynced} aset disinkronkan (${summary.adjustedAssetsCount} penyesuaian).",
                                        "Opname finalized: ${summary.totalAssetsSynced} assets synced (${summary.adjustedAssetsCount} adjusted)."
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                            }.onFailure { err ->
                                val errMsg = SimlabStrings.localizeMessage(err.message, lang)
                                Toast.makeText(context, SimlabStrings.pick(lang, "Gagal finalisasi opname: $errMsg", "Failed to finalize opname: $errMsg"), Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    modifier = Modifier.testTag("btn_confirm_finalize_opname")
                ) {
                    Text(if (isFinalizing) SimlabStrings.pick(lang, "Menyinkronkan...", "Syncing...") else SimlabStrings.pick(lang, "Ya, Finalisasi Sekarang", "Yes, Finalize Now"))
                }
            },
            dismissButton = {
                TextButton(enabled = !isFinalizing, onClick = { showFinalizeConfirm = false }) { Text(SimlabStrings.cancel(lang)) }
            }
        )
    }

    if (pendingDeleteSession != null) {
        val target = pendingDeleteSession!!
        AlertDialog(
            onDismissRequest = { pendingDeleteSession = null },
            title = { Text(SimlabStrings.pick(lang, "Hapus Draft Stock Opname?", "Delete Stock Opname Draft?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    SimlabStrings.pick(
                        lang,
                        "Draft sesi '${target.title}' akan dihapus permanen. Data master inventaris tidak berubah.",
                        "Draft session '${target.title}' will be permanently deleted. Master inventory data remains unchanged."
                    ),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val res = stockOpnameRepository.deleteDraftSession(target.id)
                            res.onSuccess {
                                auditRepository.logActivity(
                                    actorId = userProfile?.id.orEmpty(),
                                    actorName = userProfile?.name ?: "Petugas Lab",
                                    actorRole = userProfile?.role ?: "staf_lab",
                                    action = "DELETE_OPNAME_SESSION",
                                    entityType = "STOCK_OPNAME",
                                    entityId = target.id,
                                    labId = target.labId,
                                    details = AccessPolicy.withNonAdminOwnerAttribution(
                                        "Menghapus draft sesi stock opname '${target.title}' di ${target.labId}",
                                        userProfile,
                                        target.createdBy,
                                        target.createdByName
                                    )
                                )
                                if (selectedSessionId == target.id) selectedSessionId = null
                                pendingDeleteSession = null
                            }.onFailure { err ->
                                val errMsg = SimlabStrings.localizeMessage(err.message, lang)
                                Toast.makeText(context, SimlabStrings.pick(lang, "Gagal menghapus draft: $errMsg", "Failed to delete draft: $errMsg"), Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) { Text(SimlabStrings.pick(lang, "Hapus Draft", "Delete Draft")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSession = null }) { Text(SimlabStrings.cancel(lang)) }
            }
        )
    }

    if (showFocusSessionsDialog && selectedSession == null) {
        val draftCount = remember(sessions) { sessions.count { it.sessionStatus == OpnameSessionStatus.DRAFT } }
        val finalCount = remember(sessions) { sessions.count { it.sessionStatus == OpnameSessionStatus.FINALIZED } }
        SimlabFocusTableDialog(
            title = SimlabStrings.pick(lang, "Mode Fokus • Sesi Stock Opname", "Focus Mode • Opname Sessions"),
            countLabel = SimlabStrings.pick(lang, "${filteredSessions.size} Sesi", "${filteredSessions.size} Sessions"),
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusSessionsDialog = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = SimlabStrings.pick(lang, "Cari judul sesi, lab, atau periode...", "Search session title, lab, or period..."),
            filterContent = {
                ConditionFilterChip(label = SimlabStrings.all(lang), count = sessions.size, isSelected = sessionStatusFilter == null, onClick = { sessionStatusFilter = null })
                ConditionFilterChip(label = SimlabStrings.pick(lang, "Draft", "Draft"), count = draftCount, isSelected = sessionStatusFilter == OpnameSessionStatus.DRAFT.code, onClick = { sessionStatusFilter = OpnameSessionStatus.DRAFT.code })
                ConditionFilterChip(label = SimlabStrings.pick(lang, "Selesai", "Finalized"), count = finalCount, isSelected = sessionStatusFilter == OpnameSessionStatus.FINALIZED.code, onClick = { sessionStatusFilter = OpnameSessionStatus.FINALIZED.code })
                LocalLabFilterChips(
                    scopedLabs = scopedLabs,
                    selectedLabCode = selectedLocalLabFilter,
                    showControls = showMultiLabControls,
                    onSelectLab = { selectedLocalLabFilter = it },
                    testTagPrefix = "chip_opname_focus"
                )
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_opname_sessions"
                )
            },
            isTableView = isTableMode,
            onViewModeChange = { isTableMode = it }
        ) {
            if (filteredSessions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.AutoMirrored.Filled.FactCheck,
                        title = SimlabStrings.pick(lang, "Sesi Tidak Ditemukan", "No Sessions Found"),
                        subtitle = SimlabStrings.pick(lang, "Ubah filter status atau kata kunci.", "Adjust status filter or keywords.")
                    )
                }
            } else if (isTableMode) {
                OpnameSessionsDataTable(
                    sessions = filteredSessions,
                    labs = labs,
                    userProfile = userProfile,
                    canOperate = canOperate,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    onOpenSession = {
                        showFocusSessionsDialog = false
                        selectedSessionId = it.id
                        searchQuery = ""
                        itemStatusFilter = null
                    },
                    onDeleteDraft = { pendingDeleteSession = it },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
                    val focusSessionsListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(
                        state = focusSessionsListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simlabAdaptiveGridRows(
                            items = filteredSessions,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_opname_session",
                            keySelector = { it.id }
                        ) { session, _ ->
                            OpnameSessionCard(
                                session = session,
                                canDeleteDraft = !isReadOnlyMaintenance && AccessPolicy.canOperateLab(userProfile, session.labId, labs),
                                onOpenSession = {
                                    showFocusSessionsDialog = false
                                    selectedSessionId = it.id
                                    searchQuery = ""
                                    itemStatusFilter = null
                                },
                                onDeleteDraft = { pendingDeleteSession = it }
                            )
                        }
                        item(key = "focus_opname_sessions_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    if (showFocusItemsDialog && selectedSession != null) {
        val pendingCount = remember(sessionItems) { sessionItems.count { it.itemStatus == OpnameItemCheckStatus.PENDING } }
        val matchCount = remember(sessionItems) { sessionItems.count { it.itemStatus == OpnameItemCheckStatus.MATCH } }
        val adjustedCount = remember(sessionItems) { sessionItems.count { it.itemStatus == OpnameItemCheckStatus.ADJUSTED } }
        SimlabFocusTableDialog(
            title = SimlabStrings.pick(lang, "Mode Fokus • ${selectedSession.title}", "Focus Mode • ${selectedSession.title}"),
            countLabel = SimlabStrings.pick(lang, "${filteredItems.size} Item", "${filteredItems.size} Items"),
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusItemsDialog = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = SimlabStrings.pick(lang, "Cari kode atau nama aset...", "Search asset code or name..."),
            filterContent = {
                ConditionFilterChip(label = SimlabStrings.all(lang), count = sessionItems.size, isSelected = itemStatusFilter == null, onClick = { itemStatusFilter = null })
                ConditionFilterChip(label = OpnameItemCheckStatus.PENDING.labelFor(lang), count = pendingCount, isSelected = itemStatusFilter == OpnameItemCheckStatus.PENDING.code, onClick = { itemStatusFilter = OpnameItemCheckStatus.PENDING.code })
                ConditionFilterChip(label = OpnameItemCheckStatus.MATCH.labelFor(lang), count = matchCount, isSelected = itemStatusFilter == OpnameItemCheckStatus.MATCH.code, onClick = { itemStatusFilter = OpnameItemCheckStatus.MATCH.code })
                ConditionFilterChip(label = OpnameItemCheckStatus.ADJUSTED.labelFor(lang), count = adjustedCount, isSelected = itemStatusFilter == OpnameItemCheckStatus.ADJUSTED.code, onClick = { itemStatusFilter = OpnameItemCheckStatus.ADJUSTED.code })
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_opname"
                )
            },
            isTableView = isTableMode,
            onViewModeChange = { isTableMode = it }
        ) {
            if (filteredItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.Inventory2,
                        title = SimlabStrings.pick(lang, "Tidak Ada Item", "No Items Found"),
                        subtitle = SimlabStrings.pick(lang, "Ubah filter atau kata kunci.", "Adjust filters or keywords.")
                    )
                }
            } else if (isTableMode) {
                OpnameSessionItemsDataTable(
                    items = filteredItems,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    onItemClick = { item ->
                        if (selectedSession.sessionStatus == OpnameSessionStatus.DRAFT && canOperate) {
                            editingItem = item
                            editingViaQr = item.scannedViaQr
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val isDraft = selectedSession.sessionStatus == OpnameSessionStatus.DRAFT
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
                    val focusItemsListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(
                        state = focusItemsListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simlabAdaptiveGridRows(
                            items = filteredItems,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_opname_item",
                            keySelector = { it.assetId.ifBlank { it.id } }
                        ) { item, _ ->
                            OpnameChecklistItemCard(
                                item = item,
                                isEditable = isDraft && canOperate,
                                onClick = {
                                    editingItem = item
                                    editingViaQr = item.scannedViaQr
                                }
                            )
                        }
                        item(key = "focus_opname_items_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}
