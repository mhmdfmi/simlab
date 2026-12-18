package com.example.ui.screens.procurement

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementDecision
import com.example.data.model.procurement.ProcurementItemDecision
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.procurement.ProcurementRepository
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.inventory.WorkstationRepository
import com.example.domain.shared.AccessAction
import com.example.domain.shared.AccessPolicy
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.domain.procurement.ProcurementWorkflow
import com.example.report.shared.ReportType
import com.example.ui.components.reporting.PrintReportDialog
import com.example.ui.components.procurement.ProcurementDetailDialog
import com.example.ui.components.procurement.ProcurementFormDialog
import com.example.ui.components.procurement.ProcurementRequestCard
import com.example.ui.components.procurement.ProcurementScreenItemsDialog
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.procurement.formatRupiah
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.StatusRedText
import com.example.ui.theme.labelFor
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private enum class ProcurementTab {
    REQUESTS,
    APPROVAL_QUEUE,
    CREATOR_QUEUE
}

private enum class DateRangeFilter(val days: Long?) {
    ALL(null),
    LAST_7D(7L),
    LAST_30D(30L)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProcurementScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    categories: List<AssetCategory> = emptyList(),
    selectedLabId: String,
    procurementRepository: ProcurementRepository,
    sharedProcurementRequests: List<ProcurementRequest>? = null,
    isReadOnlyMaintenance: Boolean = false,
    generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    schoolLogoBase64: String = "",
    inventoryRepository: InventoryRepository? = null,
    consumableRepository: ConsumableRepository? = null,
    workstationRepository: WorkstationRepository? = null,
    reportSignatureRepository: ReportSignatureRepository? = null,
    appPreferencesRepository: AppPreferencesRepository? = null,
    auditRepository: AuditRepository? = null,
    reportVerificationRepository: ReportVerificationRepository? = null,
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val accessState by procurementRepository.accessState.collectAsStateWithLifecycle()
    val isAccessDenied = accessState is ProcurementRepository.ProcurementAccessState.Denied

    val isCreator = userProfile?.isPermanentCreatorWeb == true
    val writeAllowed = !isReadOnlyMaintenance || isCreator
    val ownStage = ProcurementWorkflow.stageForRole(userProfile?.role)
    val canSeeApprovalTab = !isCreator && ownStage != null
    val canSeeCreatorTab = isCreator

    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs).orEmpty()
    }
    val scopedLabs = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
    }

    val fallbackFlow = remember(sharedProcurementRequests == null, userProfile, allowedLabIds, selectedLabId, procurementRepository) {
        if (sharedProcurementRequests != null) {
            emptyFlow()
        } else {
            procurementRepository.observeForUser(
                profile = userProfile,
                allowedLabIds = allowedLabIds,
                labIdFilter = selectedLabId
            )
        }
    }
    val fallbackList by fallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allRequests = sharedProcurementRequests ?: fallbackList

    val scopedRequests = remember(allRequests, selectedLabId, allowedLabIds, isCreator) {
        allRequests.filter { req ->
            val inUserScope = isCreator || allowedLabIds.any { it.equals(req.labId, ignoreCase = true) }
            val matchesSelected = selectedLabId.isBlank() ||
                selectedLabId.equals("ALL", ignoreCase = true) ||
                req.labId.equals(selectedLabId, ignoreCase = true)
            inUserScope && matchesSelected
        }
    }

    val awaitingMyApproval = remember(scopedRequests, userProfile, ownStage, isCreator, labs) {
        if (isCreator || ownStage == null) emptyList()
        else scopedRequests.filter { ProcurementWorkflow.canApprove(userProfile, it, ownStage, labs) }
    }

    val creatorQueueBase = remember(allRequests, isCreator) {
        if (!isCreator) emptyList()
        else allRequests.filter {
            it.status == ProcurementStatus.APPROVED.code || it.status == ProcurementStatus.SCREENED.code
        }
    }
    val awaitingCreatorScreenCount = remember(creatorQueueBase) {
        creatorQueueBase.count { it.status == ProcurementStatus.APPROVED.code }
    }

    var activeTab by remember(userProfile?.id) { mutableStateOf(ProcurementTab.REQUESTS) }
    var userManuallyPickedTab by remember(userProfile?.id) { mutableStateOf(false) }

    LaunchedEffect(
        userProfile?.id,
        awaitingMyApproval.size,
        awaitingCreatorScreenCount,
        canSeeApprovalTab,
        canSeeCreatorTab
    ) {
        if (!userManuallyPickedTab) {
            activeTab = when {
                canSeeApprovalTab && awaitingMyApproval.isNotEmpty() -> ProcurementTab.APPROVAL_QUEUE
                canSeeCreatorTab && awaitingCreatorScreenCount > 0 -> ProcurementTab.CREATOR_QUEUE
                else -> ProcurementTab.REQUESTS
            }
        }
    }

    // Shared / Requests filters
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<ProcurementStatus?>(null) }
    var priorityFilter by remember { mutableStateOf<ProcurementPriority?>(null) }

    // Creator Queue filters
    var creatorLabFilter by remember { mutableStateOf("ALL") }
    var creatorMajorFilter by remember { mutableStateOf("ALL") }
    var creatorPriorityFilter by remember { mutableStateOf<ProcurementPriority?>(null) }
    var creatorItemTypeFilter by remember { mutableStateOf<ProcurementItemType?>(null) }
    var creatorDateRange by remember { mutableStateOf(DateRangeFilter.ALL) }
    var creatorStatusFilter by remember { mutableStateOf<ProcurementStatus?>(null) }
    var selectedCreatorIds by remember { mutableStateOf(setOf<String>()) }

    // Modals & action state
    var showFormDialog by remember { mutableStateOf(false) }
    var requestToEdit by remember { mutableStateOf<ProcurementRequest?>(null) }
    var selectedDetailRequest by remember { mutableStateOf<ProcurementRequest?>(null) }
    var requestToScreen by remember { mutableStateOf<ProcurementRequest?>(null) }
    var requestToBypassScreen by remember { mutableStateOf<ProcurementRequest?>(null) }
    var requestToDelete by remember { mutableStateOf<ProcurementRequest?>(null) }
    var requestToPrint by remember { mutableStateOf<ProcurementRequest?>(null) }
    var showBulkApproveDialog by remember { mutableStateOf(false) }
    var isMutating by remember { mutableStateOf(false) }

    val canPrintForm = inventoryRepository != null &&
        consumableRepository != null &&
        workstationRepository != null &&
        reportSignatureRepository != null &&
        appPreferencesRepository != null &&
        auditRepository != null

    val availableTabs = remember(canSeeApprovalTab, canSeeCreatorTab) {
        buildList {
            add(ProcurementTab.REQUESTS)
            if (canSeeApprovalTab) add(ProcurementTab.APPROVAL_QUEUE)
            if (canSeeCreatorTab) add(ProcurementTab.CREATOR_QUEUE)
        }
    }

    val canCreateRequest = writeAllowed &&
        (isCreator || scopedLabs.isNotEmpty()) &&
        AccessPolicy.canAct(AccessAction.SUBMIT_PROCUREMENT, userProfile, selectedLabId.takeIf { it != "ALL" }, labs)

    val filteredStandardList = remember(scopedRequests, awaitingMyApproval, activeTab, searchQuery, statusFilter, priorityFilter) {
        val base = if (activeTab == ProcurementTab.APPROVAL_QUEUE) awaitingMyApproval else scopedRequests
        val q = searchQuery.trim().lowercase()
        base.filter { req ->
            val matchStatus = activeTab != ProcurementTab.REQUESTS || statusFilter == null || req.statusEnum == statusFilter
            val matchPriority = priorityFilter == null || req.priorityEnum == priorityFilter
            val matchSearch = q.isBlank() ||
                req.title.lowercase().contains(q) ||
                req.requestNo.lowercase().contains(q) ||
                req.createdByName.lowercase().contains(q) ||
                req.labName.lowercase().contains(q) ||
                req.items.any { it.name.lowercase().contains(q) }
            matchStatus && matchPriority && matchSearch
        }
    }

    val filteredCreatorQueue = remember(
        creatorQueueBase,
        creatorLabFilter,
        creatorMajorFilter,
        creatorPriorityFilter,
        creatorItemTypeFilter,
        creatorDateRange,
        creatorStatusFilter,
        searchQuery
    ) {
        val nowMs = System.currentTimeMillis()
        val cutoffMs = creatorDateRange.days?.let { nowMs - it * 86_400_000L }
        val q = searchQuery.trim().lowercase()
        creatorQueueBase.filter { req ->
            val matchLab = creatorLabFilter == "ALL" || req.labId.equals(creatorLabFilter, ignoreCase = true)
            val matchMajor = creatorMajorFilter == "ALL" || req.majorCode.equals(creatorMajorFilter, ignoreCase = true)
            val matchPriority = creatorPriorityFilter == null || req.priorityEnum == creatorPriorityFilter
            val matchStatus = creatorStatusFilter == null || req.statusEnum == creatorStatusFilter
            val matchItemType = creatorItemTypeFilter == null ||
                req.items.any { it.itemTypeEnum == creatorItemTypeFilter }
            val reqMs = (req.updatedAt ?: req.submittedAt ?: req.createdAt)?.toDate()?.time
            val matchDate = cutoffMs == null || (reqMs != null && reqMs >= cutoffMs)
            val matchSearch = q.isBlank() ||
                req.title.lowercase().contains(q) ||
                req.requestNo.lowercase().contains(q) ||
                req.createdByName.lowercase().contains(q) ||
                req.labName.lowercase().contains(q) ||
                req.items.any { it.name.lowercase().contains(q) }
            matchLab && matchMajor && matchPriority && matchStatus && matchItemType && matchDate && matchSearch
        }
    }

    val displayedRequests = if (activeTab == ProcurementTab.CREATOR_QUEUE) filteredCreatorQueue else filteredStandardList

    val selectedApprovedForBulk = remember(filteredCreatorQueue, selectedCreatorIds) {
        filteredCreatorQueue.filter {
            it.id in selectedCreatorIds && it.status == ProcurementStatus.APPROVED.code
        }
    }

    val creatorFilteredItemCount = remember(filteredCreatorQueue, creatorItemTypeFilter) {
        filteredCreatorQueue.sumOf { req ->
            if (creatorItemTypeFilter == null) req.items.size
            else req.items.count { it.itemTypeEnum == creatorItemTypeFilter }
        }
    }
    val creatorFilteredEstimate = remember(filteredCreatorQueue, creatorItemTypeFilter) {
        filteredCreatorQueue.sumOf { req ->
            req.items
                .filter { creatorItemTypeFilter == null || it.itemTypeEnum == creatorItemTypeFilter }
                .sumOf { it.subtotalEstimate }
        }
    }

    fun showFeedback(msgId: String, msgEn: String) {
        Toast.makeText(context, SimlabStrings.pick(lang, msgId, msgEn), Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("procurement_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (canCreateRequest && activeTab == ProcurementTab.REQUESTS) {
                FloatingActionButton(
                    onClick = {
                        requestToEdit = null
                        showFormDialog = true
                    },
                    containerColor = primary,
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier.testTag("fab_create_procurement")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = SimlabStrings.pick(lang, "Buat Pengajuan", "Create Request")
                    )
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            val isCompact = maxWidth < 380.dp
            val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 320.dp, maxColumns = 2)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("procurement_lazy_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "proc_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SimlabPageHeader(
                            title = SimlabStrings.procurement(lang),
                            subtitle = SimlabStrings.pick(
                                lang,
                                "Pengajuan alat & bahan lab dengan persetujuan berjenjang",
                                "Lab equipment & supply requests with multi-stage approval"
                            ),
                            leadingIcon = Icons.Default.ShoppingCart
                        )

                        if (availableTabs.size > 1) {
                            val selectedIndex = availableTabs.indexOf(activeTab).coerceAtLeast(0)
                            TabRow(selectedTabIndex = selectedIndex) {
                                availableTabs.forEach { tab ->
                                    val label = when (tab) {
                                        ProcurementTab.REQUESTS -> SimlabStrings.pick(
                                            lang,
                                            "Pengajuan (${scopedRequests.size})",
                                            "Requests (${scopedRequests.size})"
                                        )
                                        ProcurementTab.APPROVAL_QUEUE -> SimlabStrings.pick(
                                            lang,
                                            "Perlu Persetujuan (${awaitingMyApproval.size})",
                                            "Needs Approval (${awaitingMyApproval.size})"
                                        )
                                        ProcurementTab.CREATOR_QUEUE -> SimlabStrings.pick(
                                            lang,
                                            "Antrean Creator ($awaitingCreatorScreenCount)",
                                            "Creator Queue ($awaitingCreatorScreenCount)"
                                        )
                                    }
                                    Tab(
                                        selected = activeTab == tab,
                                        onClick = {
                                            userManuallyPickedTab = true
                                            activeTab = tab
                                        },
                                        text = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                        modifier = Modifier.testTag("tab_procurement_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        SimlabSearchFilterBar(
                            query = searchQuery,
                            onQueryChanged = { searchQuery = it },
                            placeholder = SimlabStrings.pick(
                                lang,
                                "Cari nomor, judul, pemohon, atau item...",
                                "Search request no, title, requester, or item..."
                            )
                        )

                        if (activeTab == ProcurementTab.REQUESTS) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = statusFilter == null,
                                    onClick = { statusFilter = null },
                                    label = { Text(SimlabStrings.all(lang), fontSize = 11.5.sp) }
                                )
                                ProcurementStatus.entries.forEach { st ->
                                    FilterChip(
                                        selected = statusFilter == st,
                                        onClick = { statusFilter = if (statusFilter == st) null else st },
                                        label = { Text(st.labelFor(lang), fontSize = 11.5.sp) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = priorityFilter == null,
                                    onClick = { priorityFilter = null },
                                    label = { Text(SimlabStrings.pick(lang, "Semua Prioritas", "All Priorities"), fontSize = 11.sp) }
                                )
                                ProcurementPriority.entries.forEach { p ->
                                    FilterChip(
                                        selected = priorityFilter == p,
                                        onClick = { priorityFilter = if (priorityFilter == p) null else p },
                                        label = { Text(p.labelFor(lang), fontSize = 11.sp) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    enabled = displayedRequests.isNotEmpty() && !isMutating,
                                    onClick = {
                                        ExcelExportHelper.exportProcurementRequests(
                                            context = context,
                                            requests = displayedRequests,
                                            labFilter = selectedLabId,
                                            priorityFilter = priorityFilter?.code ?: "ALL",
                                            actorName = userProfile?.name.orEmpty().ifBlank { userProfile?.email.orEmpty().ifBlank { "Lab Manager" } },
                                            language = lang
                                        ).onSuccess {
                                            showFeedback("Ekspor XLSX berhasil.", "XLSX export succeeded.")
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                SimlabStrings.localizeMessage(err.message, lang),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_export_procurement_list_xlsx")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(SimlabStrings.pick(lang, "Ekspor Excel (.xlsx)", "Export Excel (.xlsx)"), fontSize = 12.sp)
                                }
                            }
                        } else if (activeTab == ProcurementTab.APPROVAL_QUEUE) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    enabled = displayedRequests.isNotEmpty() && !isMutating,
                                    onClick = {
                                        ExcelExportHelper.exportProcurementRequests(
                                            context = context,
                                            requests = displayedRequests,
                                            labFilter = selectedLabId,
                                            priorityFilter = priorityFilter?.code ?: "ALL",
                                            actorName = userProfile?.name.orEmpty().ifBlank { userProfile?.email.orEmpty().ifBlank { "Lab Manager" } },
                                            language = lang
                                        ).onSuccess {
                                            showFeedback("Ekspor XLSX berhasil.", "XLSX export succeeded.")
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                SimlabStrings.localizeMessage(err.message, lang),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_export_procurement_list_xlsx")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(SimlabStrings.pick(lang, "Ekspor Excel (.xlsx)", "Export Excel (.xlsx)"), fontSize = 12.sp)
                                }
                            }
                        } else if (activeTab == ProcurementTab.CREATOR_QUEUE) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                // Status & Date filters
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = creatorStatusFilter == null,
                                        onClick = { creatorStatusFilter = null },
                                        label = { Text(SimlabStrings.all(lang), fontSize = 11.sp) }
                                    )
                                    FilterChip(
                                        selected = creatorStatusFilter == ProcurementStatus.APPROVED,
                                        onClick = {
                                            creatorStatusFilter = if (creatorStatusFilter == ProcurementStatus.APPROVED) null else ProcurementStatus.APPROVED
                                        },
                                        label = { Text(SimlabStrings.pick(lang, "Menunggu Saring", "Awaiting Screening"), fontSize = 11.sp) }
                                    )
                                    FilterChip(
                                        selected = creatorStatusFilter == ProcurementStatus.SCREENED,
                                        onClick = {
                                            creatorStatusFilter = if (creatorStatusFilter == ProcurementStatus.SCREENED) null else ProcurementStatus.SCREENED
                                        },
                                        label = { Text(ProcurementStatus.SCREENED.labelFor(lang), fontSize = 11.sp) }
                                    )
                                    DateRangeFilter.entries.forEach { range ->
                                        val label = when (range) {
                                            DateRangeFilter.ALL -> SimlabStrings.pick(lang, "Semua Tanggal", "All Dates")
                                            DateRangeFilter.LAST_7D -> SimlabStrings.pick(lang, "7 Hari", "7 Days")
                                            DateRangeFilter.LAST_30D -> SimlabStrings.pick(lang, "30 Hari", "30 Days")
                                        }
                                        FilterChip(
                                            selected = creatorDateRange == range,
                                            onClick = { creatorDateRange = range },
                                            label = { Text(label, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                // Lab, Major, ItemType, Priority filters
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = creatorItemTypeFilter == null,
                                        onClick = { creatorItemTypeFilter = null },
                                        label = { Text(SimlabStrings.pick(lang, "Alat & Bahan", "All Types"), fontSize = 11.sp) }
                                    )
                                    ProcurementItemType.entries.forEach { t ->
                                        FilterChip(
                                            selected = creatorItemTypeFilter == t,
                                            onClick = { creatorItemTypeFilter = if (creatorItemTypeFilter == t) null else t },
                                            label = { Text(t.labelFor(lang), fontSize = 11.sp) }
                                        )
                                    }
                                    ProcurementPriority.entries.forEach { p ->
                                        FilterChip(
                                            selected = creatorPriorityFilter == p,
                                            onClick = { creatorPriorityFilter = if (creatorPriorityFilter == p) null else p },
                                            label = { Text(p.labelFor(lang), fontSize = 11.sp) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = creatorMajorFilter == "ALL",
                                        onClick = { creatorMajorFilter = "ALL" },
                                        label = { Text(SimlabStrings.pick(lang, "Semua Jurusan", "All Majors"), fontSize = 11.sp) }
                                    )
                                    majors.forEach { major ->
                                        val code = major.code.trim().uppercase()
                                        if (code.isNotBlank()) {
                                            FilterChip(
                                                selected = creatorMajorFilter == code,
                                                onClick = { creatorMajorFilter = if (creatorMajorFilter == code) "ALL" else code },
                                                label = { Text(code, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                    FilterChip(
                                        selected = creatorLabFilter == "ALL",
                                        onClick = { creatorLabFilter = "ALL" },
                                        label = { Text(SimlabStrings.pick(lang, "Semua Lab", "All Labs"), fontSize = 11.sp) }
                                    )
                                    labs.forEach { lab ->
                                        FilterChip(
                                            selected = creatorLabFilter == lab.code,
                                            onClick = { creatorLabFilter = if (creatorLabFilter == lab.code) "ALL" else lab.code },
                                            label = { Text(lab.code, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                // Summary + Export + Bulk actions
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(primary.copy(alpha = 0.08f))
                                        .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = SimlabStrings.pick(
                                                lang,
                                                "${filteredCreatorQueue.size} pengajuan • $creatorFilteredItemCount item",
                                                "${filteredCreatorQueue.size} requests • $creatorFilteredItemCount items"
                                            ),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = formatRupiah(creatorFilteredEstimate),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = primary
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            enabled = filteredCreatorQueue.isNotEmpty() && !isMutating,
                                            onClick = {
                                                ExcelExportHelper.exportProcurementCreatorQueue(
                                                    context = context,
                                                    requests = filteredCreatorQueue,
                                                    labFilter = creatorLabFilter,
                                                    majorFilter = creatorMajorFilter,
                                                    priorityFilter = creatorPriorityFilter?.code ?: "ALL",
                                                    itemTypeFilter = creatorItemTypeFilter?.code ?: "ALL",
                                                    actorName = userProfile?.name.orEmpty().ifBlank { "Creator Web" },
                                                    language = lang
                                                ).onSuccess {
                                                    showFeedback("Ekspor XLSX berhasil.", "XLSX export succeeded.")
                                                }.onFailure { err ->
                                                    Toast.makeText(
                                                        context,
                                                        SimlabStrings.localizeMessage(err.message, lang),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_export_procurement_xlsx")
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(SimlabStrings.pick(lang, "Ekspor XLSX", "Export XLSX"), fontSize = 12.sp)
                                        }
                                        if (selectedApprovedForBulk.isNotEmpty()) {
                                            Button(
                                                enabled = !isMutating,
                                                onClick = { showBulkApproveDialog = true },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("btn_bulk_accept_procurement")
                                            ) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    SimlabStrings.pick(
                                                        lang,
                                                        "Terima semua item (${selectedApprovedForBulk.size})",
                                                        "Accept all items (${selectedApprovedForBulk.size})"
                                                    ),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isAccessDenied) {
                    item(key = "proc_access_denied") {
                        AnimatedVisibility(
                            visible = true,
                            enter = fadeIn(tween(if (reduceMotion) 0 else 200)),
                            exit = fadeOut(tween(if (reduceMotion) 0 else 150))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(StatusRedBg)
                                    .border(1.dp, StatusRedText.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                    .padding(16.dp)
                                    .testTag("procurement_access_denied_card"),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = SimlabStrings.pick(
                                            lang,
                                            "Peringatan akses ditolak",
                                            "Access denied warning"
                                        ),
                                        tint = StatusRedText,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = SimlabStrings.pick(
                                            lang,
                                            "Akses Data Pengajuan Ditolak",
                                            "Procurement Access Denied"
                                        ),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusRedText
                                    )
                                }
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Server menolak akses data Pengajuan. Kemungkinan aturan keamanan Firestore versi 3.4.3 belum dipublikasikan. Hubungi admin sistem.",
                                        "The server denied access to Procurement data. Firestore security rules v3.4.3 may not be published yet. Contact your system administrator."
                                    ),
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Button(
                                    onClick = {
                                        procurementRepository.clearAccessError()
                                        CloudSyncMonitor.forceRefreshFromNetwork(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StatusRedText,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_retry_procurement_access")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = SimlabStrings.pick(lang, "Coba lagi", "Retry"),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                if (displayedRequests.isEmpty()) {
                    if (!isAccessDenied) {
                        item(key = "proc_empty") {
                            SimlabEmptyState(
                                title = SimlabStrings.pick(lang, "Belum Ada Pengajuan", "No Requests Yet"),
                                subtitle = when (activeTab) {
                                    ProcurementTab.APPROVAL_QUEUE -> SimlabStrings.pick(
                                        lang,
                                        "Tidak ada pengajuan yang menunggu persetujuan peran Anda.",
                                        "No requests awaiting your role approval."
                                    )
                                    ProcurementTab.CREATOR_QUEUE -> SimlabStrings.pick(
                                        lang,
                                        "Belum ada pengajuan yang masuk antrean Creator.",
                                        "No requests in the Creator queue yet."
                                    )
                                    ProcurementTab.REQUESTS -> SimlabStrings.pick(
                                        lang,
                                        "Tekan tombol + untuk membuat pengajuan alat atau bahan lab.",
                                        "Tap + to create a lab equipment or supply request."
                                    )
                                },
                                icon = Icons.Default.ShoppingCart
                            )
                        }
                    }
                } else {
                    simlabAdaptiveGridRows(
                        items = displayedRequests,
                        columns = columns,
                        isCompact = isCompact,
                        keyPrefix = "proc_${activeTab.name.lowercase()}",
                        keySelector = { it.id }
                    ) { request, _ ->
                        val isCreatorSelectable = activeTab == ProcurementTab.CREATOR_QUEUE &&
                            request.status == ProcurementStatus.APPROVED.code
                        ProcurementRequestCard(
                            request = request,
                            showSelectionCheckbox = isCreatorSelectable,
                            isSelected = request.id in selectedCreatorIds,
                            onToggleSelect = {
                                selectedCreatorIds = if (request.id in selectedCreatorIds) {
                                    selectedCreatorIds - request.id
                                } else {
                                    selectedCreatorIds + request.id
                                }
                            },
                            showQuickScreenButton = isCreatorSelectable,
                            onQuickScreen = { requestToScreen = request },
                            onClick = { selectedDetailRequest = request }
                        )
                    }
                }
            }
        }
    }

    if (showFormDialog && userProfile != null) {
        val scopedProcurementCategories = remember(categories) {
            categories.filter { it.effectiveScope() == CategoryScope.PROCUREMENT }
                .ifEmpty { com.example.data.repository.inventory.CategoryRepository.DEFAULT_PROCUREMENT_CATEGORIES }
        }
        ProcurementFormDialog(
            existingRequest = requestToEdit,
            scopedLabs = if (isCreator) labs else scopedLabs,
            categories = scopedProcurementCategories,
            defaultLabId = selectedLabId,
            isSubmitting = isMutating,
            onSave = { draft, submitNow ->
                isMutating = true
                scope.launch {
                    val result = procurementRepository.saveDraft(
                        draft = draft,
                        actor = userProfile,
                        submitNow = submitNow,
                        operationalPolicy = operationalPolicy
                    )
                    isMutating = false
                    result.onSuccess {
                        showFormDialog = false
                        requestToEdit = null
                        selectedDetailRequest = null
                        showFeedback(
                            if (submitNow) "Pengajuan berhasil diajukan." else "Draft pengajuan disimpan.",
                            if (submitNow) "Request submitted." else "Draft saved."
                        )
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = {
                showFormDialog = false
                requestToEdit = null
            }
        )
    }

    val liveDetailRequest = selectedDetailRequest?.let { current ->
        allRequests.firstOrNull { it.id == current.id } ?: current
    }
    if (liveDetailRequest != null) {
        ProcurementDetailDialog(
            request = liveDetailRequest,
            userProfile = userProfile,
            labs = labs,
            isReadOnlyMaintenance = isReadOnlyMaintenance,
            isProcessing = isMutating,
            onEdit = {
                selectedDetailRequest = null
                requestToEdit = liveDetailRequest
                showFormDialog = true
            },
            onSubmitDraft = {
                val actor = userProfile ?: return@ProcurementDetailDialog
                isMutating = true
                scope.launch {
                    val result = procurementRepository.submit(liveDetailRequest, actor, operationalPolicy = operationalPolicy)
                    isMutating = false
                    result.onSuccess {
                        selectedDetailRequest = null
                        showFeedback("Pengajuan berhasil diajukan.", "Request submitted.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onCancelRequest = { note ->
                val actor = userProfile ?: return@ProcurementDetailDialog
                isMutating = true
                scope.launch {
                    val result = procurementRepository.cancel(liveDetailRequest.id, note, actor)
                    isMutating = false
                    result.onSuccess {
                        selectedDetailRequest = null
                        showFeedback("Pengajuan dibatalkan.", "Request cancelled.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDeleteRequest = { requestToDelete = liveDetailRequest },
            onApproveStage = { stage, state, note ->
                val actor = userProfile ?: return@ProcurementDetailDialog
                isMutating = true
                scope.launch {
                    val result = procurementRepository.decide(liveDetailRequest.id, stage, state, note, actor)
                    isMutating = false
                    result.onSuccess {
                        selectedDetailRequest = null
                        showFeedback("Keputusan tahap berhasil disimpan.", "Stage decision saved.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onOpenScreenDialog = {
                selectedDetailRequest = null
                requestToScreen = liveDetailRequest
            },
            onBypassAndScreen = if (isCreator) {
                {
                    selectedDetailRequest = null
                    requestToBypassScreen = liveDetailRequest
                }
            } else null,
            onPrintForm = if (canPrintForm) {
                {
                    selectedDetailRequest = null
                    requestToPrint = liveDetailRequest
                }
            } else null,
            onExportExcel = {
                ExcelExportHelper.exportProcurementRequest(
                    context = context,
                    request = liveDetailRequest,
                    actorName = userProfile?.name.orEmpty().ifBlank { userProfile?.email.orEmpty().ifBlank { "Lab Manager" } },
                    language = lang
                ).onSuccess {
                    showFeedback("Ekspor XLSX berhasil.", "XLSX export succeeded.")
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        SimlabStrings.localizeMessage(err.message, lang),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { selectedDetailRequest = null }
        )
    }

    val screenTarget = requestToScreen
    if (screenTarget != null && userProfile != null) {
        ProcurementScreenItemsDialog(
            request = screenTarget,
            isProcessing = isMutating,
            onConfirmScreen = { decisions, overallNote ->
                isMutating = true
                scope.launch {
                    val result = procurementRepository.screen(screenTarget.id, decisions, overallNote, userProfile)
                    isMutating = false
                    result.onSuccess {
                        requestToScreen = null
                        selectedCreatorIds = selectedCreatorIds - screenTarget.id
                        showFeedback("Hasil penyaringan disimpan.", "Screening saved.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { requestToScreen = null }
        )
    }

    val bypassTarget = requestToBypassScreen
    if (bypassTarget != null && userProfile != null) {
        ProcurementScreenItemsDialog(
            request = bypassTarget,
            isProcessing = isMutating,
            onConfirmScreen = { decisions, overallNote ->
                isMutating = true
                scope.launch {
                    val result = procurementRepository.creatorBypassAndScreen(
                        requestId = bypassTarget.id,
                        decisions = decisions,
                        overallNote = overallNote,
                        actor = userProfile
                    )
                    isMutating = false
                    result.onSuccess {
                        requestToBypassScreen = null
                        selectedCreatorIds = selectedCreatorIds - bypassTarget.id
                        showFeedback("Bypass & penyaringan langsung berhasil disimpan.", "Bypass & direct screening saved.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { requestToBypassScreen = null }
        )
    }

    val deleteTarget = requestToDelete
    if (deleteTarget != null && userProfile != null) {
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Hapus Pengajuan?", "Delete Request?"),
            message = SimlabStrings.pick(
                lang,
                "Yakin menghapus pengajuan ${deleteTarget.requestNo} (${deleteTarget.title})?",
                "Are you sure you want to delete ${deleteTarget.requestNo} (${deleteTarget.title})?"
            ),
            confirmText = SimlabStrings.delete(lang),
            accentColor = StatusRedText,
            confirmButtonTag = "btn_confirm_delete_procurement",
            isProcessing = isMutating,
            onConfirm = {
                isMutating = true
                scope.launch {
                    val result = procurementRepository.delete(deleteTarget, userProfile)
                    isMutating = false
                    result.onSuccess {
                        requestToDelete = null
                        selectedDetailRequest = null
                        showFeedback("Pengajuan dihapus.", "Request deleted.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { requestToDelete = null }
        )
    }

    if (showBulkApproveDialog && userProfile != null) {
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Terima Semua Item Terpilih?", "Accept All Selected Items?"),
            message = SimlabStrings.pick(
                lang,
                "Semua item pada ${selectedApprovedForBulk.size} pengajuan terpilih akan ditandai Diterima & Disaring Creator.",
                "All items across ${selectedApprovedForBulk.size} selected requests will be marked Accepted & Screened."
            ),
            confirmText = SimlabStrings.pick(lang, "Terima Semua", "Accept All"),
            confirmButtonTag = "btn_confirm_bulk_accept_procurement",
            isProcessing = isMutating,
            onConfirm = {
                isMutating = true
                scope.launch {
                    var successCount = 0
                    var firstError: String? = null
                    selectedApprovedForBulk.forEach { req ->
                        val allAccepted = req.items.indices.associate { idx ->
                            idx.toString() to ProcurementItemDecision(
                                decision = ProcurementDecision.ACCEPTED.code,
                                note = ""
                            )
                        }
                        val res = procurementRepository.screen(
                            requestId = req.id,
                            decisions = allAccepted,
                            overallNote = "Diterima seluruhnya via saring massal Creator Web.",
                            actor = userProfile
                        )
                        res.onSuccess { successCount++ }
                            .onFailure { if (firstError == null) firstError = it.message }
                    }
                    isMutating = false
                    showBulkApproveDialog = false
                    selectedCreatorIds = emptySet()
                    if (firstError == null) {
                        showFeedback("$successCount pengajuan berhasil disaring.", "$successCount requests screened.")
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(firstError, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { showBulkApproveDialog = false }
        )
    }

    val printTarget = requestToPrint
    if (printTarget != null &&
        inventoryRepository != null &&
        consumableRepository != null &&
        workstationRepository != null &&
        reportSignatureRepository != null &&
        appPreferencesRepository != null &&
        auditRepository != null
    ) {
        PrintReportDialog(
            initialType = ReportType.PROCUREMENT,
            initialRequest = printTarget,
            lockTargetType = true,
            userProfile = userProfile,
            labs = labs,
            majors = majors,
            generalInfo = generalInfo,
            reportSignatory = reportSignatory,
            schoolLogoBase64 = schoolLogoBase64,
            requests = allRequests,
            inventoryRepository = inventoryRepository,
            consumableRepository = consumableRepository,
            workstationRepository = workstationRepository,
            reportSignatureRepository = reportSignatureRepository,
            appPreferencesRepository = appPreferencesRepository,
            auditRepository = auditRepository,
            reportVerificationRepository = reportVerificationRepository,
            onDismiss = { requestToPrint = null }
        )
    }
}
