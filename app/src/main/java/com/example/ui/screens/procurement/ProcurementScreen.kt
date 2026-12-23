package com.example.ui.screens.procurement

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.WorkstationRepository
import com.example.data.repository.procurement.ProcurementRepository
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.domain.procurement.ProcurementWorkflow
import com.example.domain.shared.AccessAction
import com.example.domain.shared.AccessPolicy
import com.example.domain.shared.LocalLabFilterHelper
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.procurement.ProcurementRequestCard
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SimlabStrings
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.flow.emptyFlow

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

    val scopedRequests = remember(allRequests, selectedLabId, selectedLocalLabFilter, allowedLabIds, scopedLabs, isCreator) {
        allRequests.filter { req ->
            val inUserScope = isCreator || allowedLabIds.any { it.equals(req.labId, ignoreCase = true) }
            val matchesSelected = selectedLabId.isBlank() ||
                selectedLabId.equals("ALL", ignoreCase = true) ||
                req.labId.equals(selectedLabId, ignoreCase = true)
            val matchesLocalLab = LocalLabFilterHelper.matchesProcurementLabOrMajor(
                recordLabId = req.labId,
                recordMajorId = req.majorId,
                recordMajorCode = req.majorCode,
                selectedLocalLab = selectedLocalLabFilter,
                scopedLabs = scopedLabs
            )
            inUserScope && matchesSelected && matchesLocalLab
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

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<ProcurementStatus?>(null) }
    var priorityFilter by remember { mutableStateOf<ProcurementPriority?>(null) }

    var creatorLabFilter by remember { mutableStateOf("ALL") }
    LaunchedEffect(labs) {
        if (labs.size <= 1 || (creatorLabFilter != "ALL" && labs.none { it.code.equals(creatorLabFilter, ignoreCase = true) })) {
            creatorLabFilter = "ALL"
        }
    }
    var creatorMajorFilter by remember { mutableStateOf("ALL") }
    var creatorPriorityFilter by remember { mutableStateOf<ProcurementPriority?>(null) }
    var creatorItemTypeFilter by remember { mutableStateOf<ProcurementItemType?>(null) }
    var creatorDateRange by remember { mutableStateOf(DateRangeFilter.ALL) }
    var creatorStatusFilter by remember { mutableStateOf<ProcurementStatus?>(null) }
    var selectedCreatorIds by remember { mutableStateOf(setOf<String>()) }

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
        labs,
        searchQuery
    ) {
        val nowMs = System.currentTimeMillis()
        val cutoffMs = creatorDateRange.days?.let { nowMs - it * 86_400_000L }
        val q = searchQuery.trim().lowercase()
        creatorQueueBase.filter { req ->
            val matchLab = creatorLabFilter == "ALL" || LocalLabFilterHelper.matchesProcurementLabOrMajor(
                recordLabId = req.labId,
                recordMajorId = req.majorId,
                recordMajorCode = req.majorCode,
                selectedLocalLab = creatorLabFilter,
                scopedLabs = labs
            )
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

    var exportDialExpanded by remember(activeTab) { mutableStateOf(false) }

    fun exportStandardList(targetRequests: List<ProcurementRequest> = displayedRequests) {
        ExcelExportHelper.exportProcurementRequests(
            context = context,
            requests = targetRequests,
            labFilter = LocalLabFilterHelper.effectiveExportLabFilter(selectedLabId, selectedLocalLabFilter),
            priorityFilter = priorityFilter?.code ?: "ALL",
            actorName = userProfile?.name.orEmpty().ifBlank { userProfile?.email.orEmpty().ifBlank { "Lab Manager" } },
            language = lang
        ).onSuccess {
            showFeedback("Ekspor XLSX berhasil.", "XLSX export succeeded.")
        }.onFailure { err ->
            Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_SHORT).show()
        }
    }

    fun exportCreatorQueueList() {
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
    }

    val exportOptions = remember(
        activeTab,
        displayedRequests,
        filteredCreatorQueue,
        allRequests,
        isMutating,
        lang
    ) {
        when (activeTab) {
            ProcurementTab.CREATOR_QUEUE -> listOf(
                ProcurementExportOption(
                    id = "creator_filtered",
                    label = SimlabStrings.pick(lang, "Ekspor Antrian Filter (.xlsx)", "Export Filtered Queue (.xlsx)"),
                    enabled = filteredCreatorQueue.isNotEmpty() && !isMutating,
                    onClick = ::exportCreatorQueueList
                ),
                ProcurementExportOption(
                    id = "creator_summary",
                    label = SimlabStrings.pick(lang, "Ekspor Ringkasan Daftar (.xlsx)", "Export List Summary (.xlsx)"),
                    enabled = filteredCreatorQueue.isNotEmpty() && !isMutating,
                    onClick = { exportStandardList(filteredCreatorQueue) }
                )
            )
            else -> listOf(
                ProcurementExportOption(
                    id = "filtered",
                    label = SimlabStrings.pick(lang, "Ekspor Sesuai Filter (.xlsx)", "Export Filtered (.xlsx)"),
                    enabled = displayedRequests.isNotEmpty() && !isMutating,
                    onClick = { exportStandardList(displayedRequests) }
                ),
                ProcurementExportOption(
                    id = "all",
                    label = SimlabStrings.pick(lang, "Ekspor Semua Data (.xlsx)", "Export All Data (.xlsx)"),
                    enabled = allRequests.isNotEmpty() && !isMutating,
                    onClick = { exportStandardList(allRequests) }
                )
            )
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("procurement_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            Column(
                horizontalAlignment = androidx.compose.ui.Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProcurementExportSpeedDial(
                    expanded = exportDialExpanded,
                    onToggleExpanded = { exportDialExpanded = !exportDialExpanded },
                    onDismiss = { exportDialExpanded = false },
                    options = exportOptions,
                    lang = lang
                )
                if (canCreateRequest && activeTab == ProcurementTab.REQUESTS) {
                    FloatingActionButton(
                        onClick = {
                            exportDialExpanded = false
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

                        when (activeTab) {
                            ProcurementTab.REQUESTS -> ProcurementRequestsFilterSection(
                                lang = lang,
                                statusFilter = statusFilter,
                                priorityFilter = priorityFilter,
                                scopedLabs = scopedLabs,
                                selectedLocalLabFilter = selectedLocalLabFilter,
                                showMultiLabControls = showMultiLabControls,
                                canExport = displayedRequests.isNotEmpty() && !isMutating,
                                onStatusFilterChange = { statusFilter = it },
                                onPriorityFilterChange = { priorityFilter = it },
                                onLocalLabFilterChange = { selectedLocalLabFilter = it },
                                onExportClick = ::exportStandardList
                            )
                            ProcurementTab.APPROVAL_QUEUE -> ProcurementApprovalExportRow(
                                lang = lang,
                                scopedLabs = scopedLabs,
                                selectedLocalLabFilter = selectedLocalLabFilter,
                                showMultiLabControls = showMultiLabControls,
                                canExport = displayedRequests.isNotEmpty() && !isMutating,
                                onLocalLabFilterChange = { selectedLocalLabFilter = it },
                                onExportClick = ::exportStandardList
                            )
                            ProcurementTab.CREATOR_QUEUE -> ProcurementCreatorQueueFilterSection(
                                lang = lang,
                                majors = majors,
                                labs = labs,
                                creatorStatusFilter = creatorStatusFilter,
                                creatorDateRange = creatorDateRange,
                                creatorItemTypeFilter = creatorItemTypeFilter,
                                creatorPriorityFilter = creatorPriorityFilter,
                                creatorMajorFilter = creatorMajorFilter,
                                creatorLabFilter = creatorLabFilter,
                                filteredCount = filteredCreatorQueue.size,
                                filteredItemCount = creatorFilteredItemCount,
                                filteredEstimate = creatorFilteredEstimate,
                                selectedBulkCount = selectedApprovedForBulk.size,
                                isMutating = isMutating,
                                onStatusChange = { creatorStatusFilter = it },
                                onDateRangeChange = { creatorDateRange = it },
                                onItemTypeChange = { creatorItemTypeFilter = it },
                                onPriorityChange = { creatorPriorityFilter = it },
                                onMajorChange = { creatorMajorFilter = it },
                                onLabChange = { creatorLabFilter = it },
                                onExportClick = {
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
                                onBulkAcceptClick = { showBulkApproveDialog = true }
                            )
                        }
                    }
                }

                if (isAccessDenied) {
                    item(key = "proc_access_denied") {
                        ProcurementAccessDeniedCard(
                            lang = lang,
                            reduceMotion = reduceMotion,
                            onRetry = {
                                procurementRepository.clearAccessError()
                                CloudSyncMonitor.forceRefreshFromNetwork(context)
                            }
                        )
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
            ProcurementSpeedDialBackdrop(
                visible = exportDialExpanded,
                onDismiss = { exportDialExpanded = false }
            )
        }
    }

    ProcurementDialogsHost(
        context = context,
        lang = lang,
        scope = scope,
        userProfile = userProfile,
        isCreator = isCreator,
        isReadOnlyMaintenance = isReadOnlyMaintenance,
        selectedLabId = selectedLabId,
        labs = labs,
        scopedLabs = scopedLabs,
        majors = majors,
        categories = categories,
        allRequests = allRequests,
        selectedApprovedForBulk = selectedApprovedForBulk,
        showFormDialog = showFormDialog,
        requestToEdit = requestToEdit,
        selectedDetailRequest = selectedDetailRequest,
        requestToScreen = requestToScreen,
        requestToBypassScreen = requestToBypassScreen,
        requestToDelete = requestToDelete,
        requestToPrint = requestToPrint,
        showBulkApproveDialog = showBulkApproveDialog,
        isMutating = isMutating,
        canPrintForm = canPrintForm,
        generalInfo = generalInfo,
        reportSignatory = reportSignatory,
        schoolLogoBase64 = schoolLogoBase64,
        operationalPolicy = operationalPolicy,
        procurementRepository = procurementRepository,
        inventoryRepository = inventoryRepository,
        consumableRepository = consumableRepository,
        workstationRepository = workstationRepository,
        reportSignatureRepository = reportSignatureRepository,
        appPreferencesRepository = appPreferencesRepository,
        auditRepository = auditRepository,
        reportVerificationRepository = reportVerificationRepository,
        onSetMutating = { isMutating = it },
        onCloseForm = {
            showFormDialog = false
            requestToEdit = null
        },
        onOpenEdit = { req ->
            requestToEdit = req
            showFormDialog = true
        },
        onClearDetail = { selectedDetailRequest = null },
        onOpenScreen = { requestToScreen = it },
        onClearScreen = { completedId ->
            requestToScreen = null
            if (completedId != null) selectedCreatorIds = selectedCreatorIds - completedId
        },
        onOpenBypass = { requestToBypassScreen = it },
        onClearBypass = { completedId ->
            requestToBypassScreen = null
            if (completedId != null) selectedCreatorIds = selectedCreatorIds - completedId
        },
        onOpenDelete = { requestToDelete = it },
        onClearDelete = { deleted ->
            requestToDelete = null
            if (deleted) selectedDetailRequest = null
        },
        onOpenPrint = { requestToPrint = it },
        onClearPrint = { requestToPrint = null },
        onCloseBulkApprove = { completed ->
            showBulkApproveDialog = false
            if (completed) selectedCreatorIds = emptySet()
        },
        showFeedback = ::showFeedback
    )
}
