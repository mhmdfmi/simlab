package com.example.ui.screens.inventory

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.inventory.Asset
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.MaintenanceScope
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.shared.DefaultListViewMode
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.MaintenanceRepository
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.inventory.WorkstationRepository
import com.example.domain.shared.AccessAction
import com.example.domain.shared.AccessPolicy
import com.example.domain.shared.LocalLabFilterHelper
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.report.shared.ReportType
import com.example.ui.components.inventory.CompleteMaintenanceDialog
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.LocalLabFilterChips
import com.example.ui.components.inventory.CreateOrEditMaintenanceDialog
import com.example.ui.components.inventory.MaintenanceDataTable
import com.example.ui.components.inventory.MaintenanceTaskCard
import com.example.ui.components.reporting.PrintReportDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabFocusTableButton
import com.example.ui.components.shared.SimlabFocusTableDialog
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabOperationalListScaffold
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState
import com.example.ui.components.shared.SimlabSortMenuChip
import com.example.ui.components.shared.SimlabSpeedDialAction
import com.example.ui.components.shared.SimlabToolbarActionChip
import com.example.ui.components.shared.SimlabViewModeToggle
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.ui.theme.scopeSummaryFor
import com.example.util.ExcelExportHelper
import com.example.util.OperationalSortOption
import com.example.util.RecordSortUtils
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private const val FILTER_OVERDUE = "OVERDUE"
private const val FILTER_COMPLETED = "COMPLETED"

@Composable
fun MaintenanceScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    maintenanceRepository: MaintenanceRepository,
    inventoryRepository: InventoryRepository,
    auditRepository: AuditRepository,
    sharedMaintenanceTasks: List<MaintenanceTask>? = null,
    sharedAssets: List<Asset>? = null,
    sharedWorkstations: List<WorkstationUnit> = emptyList(),
    prefilledAsset: Asset? = null,
    onConsumePrefilledAsset: () -> Unit = {},
    defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE,
    isReadOnlyMaintenance: Boolean = false,
    majors: List<SchoolMajor> = emptyList(),
    generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    schoolLogoBase64: String = "",
    consumableRepository: ConsumableRepository? = null,
    workstationRepository: WorkstationRepository? = null,
    reportSignatureRepository: ReportSignatureRepository? = null,
    appPreferencesRepository: AppPreferencesRepository? = null,
    reportVerificationRepository: ReportVerificationRepository? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val canOperate = userProfile?.isActiveApproved == true && !isReadOnlyMaintenance
    val canDelete = !isReadOnlyMaintenance && AccessPolicy.canAct(
        AccessAction.MANAGE_MAINTENANCE,
        userProfile
    )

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

    var taskLimit by remember { mutableLongStateOf(MaintenanceRepository.DEFAULT_TASKS_LIMIT) }
    val useSharedTasks = sharedMaintenanceTasks != null && taskLimit <= MaintenanceRepository.DEFAULT_TASKS_LIMIT

    val tasksFallbackFlow = remember(useSharedTasks, selectedLabId, allowedLabIds, maintenanceRepository, taskLimit) {
        if (useSharedTasks) emptyFlow()
        else maintenanceRepository.observeTasks(selectedLabId, allowedLabIds, limit = taskLimit)
    }
    val assetsFallbackFlow = remember(sharedAssets == null, selectedLabId, allowedLabIds, inventoryRepository) {
        if (sharedAssets != null) emptyFlow()
        else inventoryRepository.observeAssets(selectedLabId, allowedLabIds)
    }
    val observedTasks by tasksFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val observedAssets by assetsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val tasks = remember(useSharedTasks, sharedMaintenanceTasks, observedTasks, selectedLabId, selectedLocalLabFilter, userProfile, labs) {
        val base = if (useSharedTasks) {
            if (selectedLabId.isBlank() || selectedLabId == "ALL") sharedMaintenanceTasks
            else sharedMaintenanceTasks.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
        } else observedTasks
        MultiMajorScopePolicy.filterScopedMaintenanceTasks(base, userProfile, labs)
            .filter { LocalLabFilterHelper.matchesLab(it.labId, selectedLocalLabFilter) }
    }
    val assets = remember(sharedAssets, observedAssets, userProfile, labs) {
        MultiMajorScopePolicy.filterScopedAssets(sharedAssets ?: observedAssets, userProfile, labs)
    }

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(OperationalSortOption.URGENT_FIRST) }
    var isTableMode by remember(defaultViewMode) {
        mutableStateOf(defaultViewMode != DefaultListViewMode.CARDS)
    }
    var showFocusTable by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var prefillTargetAsset by remember { mutableStateOf<Asset?>(null) }
    var editingTask by remember { mutableStateOf<MaintenanceTask?>(null) }
    var completingTask by remember { mutableStateOf<MaintenanceTask?>(null) }
    var deletingTask by remember { mutableStateOf<MaintenanceTask?>(null) }
    var showMonthlyReportDialog by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var isQuickMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(prefilledAsset, isReadOnlyMaintenance) {
        if (prefilledAsset != null) {
            if (!isReadOnlyMaintenance) {
                prefillTargetAsset = prefilledAsset
                editingTask = null
                showCreateDialog = true
            }
            onConsumePrefilledAsset()
        }
    }

    val nowMs = remember(tasks) { System.currentTimeMillis() }
    val scheduledCount = remember(tasks, nowMs) {
        tasks.count { it.effectiveStatus(nowMs) == MaintenanceStatus.SCHEDULED }
    }
    val overdueCount = remember(tasks, nowMs) {
        tasks.count { it.effectiveStatus(nowMs) == MaintenanceStatus.OVERDUE }
    }
    val completedCount = remember(tasks, nowMs) {
        tasks.count { it.effectiveStatus(nowMs) == MaintenanceStatus.COMPLETED }
    }
    val specificUnitCount = remember(tasks) {
        tasks.count { it.scope == MaintenanceScope.SPECIFIC_UNITS }
    }

    val filteredTasks = remember(tasks, searchQuery, activeFilter, sortOption, nowMs) {
        val q = searchQuery.trim()
        val filtered = tasks.filter { t ->
            val eff = t.effectiveStatus(nowMs)
            val matchFilter = when (activeFilter) {
                null -> true
                MaintenanceScope.SPECIFIC_UNITS.code -> t.scope == MaintenanceScope.SPECIFIC_UNITS
                MaintenanceScope.ALL_UNITS.code -> t.scope == MaintenanceScope.ALL_UNITS
                MaintenanceScope.LAB_WIDE.code -> t.scope == MaintenanceScope.LAB_WIDE
                FILTER_OVERDUE -> eff == MaintenanceStatus.OVERDUE
                FILTER_COMPLETED -> eff == MaintenanceStatus.COMPLETED
                else -> true
            }
            val matchQuery = q.isBlank() ||
                t.title.contains(q, ignoreCase = true) ||
                t.assetName.contains(q, ignoreCase = true) ||
                t.assetCode.contains(q, ignoreCase = true) ||
                t.labId.contains(q, ignoreCase = true) ||
                t.targetUnitLabels.any { it.contains(q, ignoreCase = true) }
            matchFilter && matchQuery
        }
        RecordSortUtils.sortMaintenanceTasks(filtered, sortOption, nowMs)
    }

    val statItems = remember(tasks.size, specificUnitCount, scheduledCount, overdueCount, completedCount, lang) {
        listOf(
            SimlabMiniStatItem(SimlabStrings.pick(lang, "Total Jadwal", "Total Tasks"), "${tasks.size}", SimlabStrings.pick(lang, "$specificUnitCount per-unit", "$specificUnitCount per-unit"), Icons.Default.Build, TealDark),
            SimlabMiniStatItem(MaintenanceStatus.SCHEDULED.labelFor(lang), "$scheduledCount", SimlabStrings.pick(lang, "Menunggu servis", "Pending service"), Icons.Default.Schedule, Color(0xFF0284C7)),
            SimlabMiniStatItem(MaintenanceStatus.OVERDUE.labelFor(lang), "$overdueCount", SimlabStrings.pick(lang, "Perlu tindakan", "Action needed"), Icons.Default.Warning, Color(0xFFEF4444)),
            SimlabMiniStatItem(MaintenanceStatus.COMPLETED.labelFor(lang), "$completedCount", SimlabStrings.pick(lang, "Tercatat rapi", "Logged"), Icons.Default.CheckCircle, Color(0xFF10B981))
        )
    }

    val canOpenMonthlyReport = consumableRepository != null &&
        workstationRepository != null &&
        reportSignatureRepository != null &&
        appPreferencesRepository != null
    val speedDialActions = buildList {
        if (canOpenMonthlyReport) {
            add(
                SimlabSpeedDialAction(
                    label = localizedText("Laporan", "Report"),
                    icon = Icons.Default.Description,
                    accentColor = Color(0xFF1D4ED8),
                    testTag = "btn_maintenance_monthly_report",
                    onClick = { showMonthlyReportDialog = true }
                )
            )
        }
    }

    SimlabOperationalListScaffold(
        headerTitle = localizedText("Jadwal Perawatan", "Maintenance Schedule"),
        headerSubtitle = localizedText(
            "Perawatan berkala PC, aset, atau Ruang Lab",
            "Scheduled maintenance for PCs, assets, or Lab Rooms"
        ),
        headerIcon = Icons.Default.Build,
        stats = statItems,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        searchPlaceholder = localizedText("Cari jadwal, PC-01, aset, atau Lab...", "Search task, PC-01, asset, or Lab..."),
        filterChipsContent = {
            ConditionFilterChip(label = SimlabStrings.all(lang), count = tasks.size, isSelected = activeFilter == null, onClick = { activeFilter = null })
            ConditionFilterChip(label = localizedText("Per Unit / PC", "Per Unit"), count = specificUnitCount, isSelected = activeFilter == MaintenanceScope.SPECIFIC_UNITS.code, onClick = { activeFilter = MaintenanceScope.SPECIFIC_UNITS.code })
            ConditionFilterChip(label = localizedText("Semua Unit", "All Units"), isSelected = activeFilter == MaintenanceScope.ALL_UNITS.code, onClick = { activeFilter = MaintenanceScope.ALL_UNITS.code })
            ConditionFilterChip(label = localizedText("Seluruh Lab", "Lab-Wide"), isSelected = activeFilter == MaintenanceScope.LAB_WIDE.code, onClick = { activeFilter = MaintenanceScope.LAB_WIDE.code })
            ConditionFilterChip(label = MaintenanceStatus.OVERDUE.labelFor(lang), count = overdueCount, isSelected = activeFilter == FILTER_OVERDUE, onClick = { activeFilter = FILTER_OVERDUE })
            ConditionFilterChip(label = MaintenanceStatus.COMPLETED.labelFor(lang), count = completedCount, isSelected = activeFilter == FILTER_COMPLETED, onClick = { activeFilter = FILTER_COMPLETED })
            LocalLabFilterChips(
                scopedLabs = scopedLabs,
                selectedLabCode = selectedLocalLabFilter,
                showControls = showMultiLabControls,
                onSelectLab = { selectedLocalLabFilter = it },
                testTagPrefix = "chip_maintenance"
            )
        },
        countText = localizedText("${filteredTasks.size} Jadwal", "${filteredTasks.size} Tasks"),
        sortContent = {
            SimlabSortMenuChip(
                options = OperationalSortOption.entries,
                selectedOption = sortOption,
                optionLabel = { it.labelFor(lang) },
                onSelect = { sortOption = it },
                testTag = "btn_sort_maintenance"
            )
        },
        exportAction = if (filteredTasks.isNotEmpty()) {
            { compact ->
                SimlabToolbarActionChip(
                    label = SimlabStrings.pick(lang, "Ekspor", "Export"),
                    icon = Icons.Default.Share,
                    accentColor = Color(0xFF10B981),
                    compact = compact,
                    contentDescription = SimlabStrings.exportExcel(lang),
                    modifier = Modifier.testTag("btn_export_maintenance_xlsx"),
                    onClick = {
                        val res = ExcelExportHelper.exportMaintenanceTasks(
                            context = context,
                            tasks = filteredTasks,
                            labFilter = LocalLabFilterHelper.effectiveExportLabFilter(selectedLabId, selectedLocalLabFilter),
                            actorName = userProfile?.name ?: SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager"),
                            language = lang
                        )
                        res.onFailure {
                            val errMsg = SimlabStrings.localizeMessage(it.message, lang)
                            Toast.makeText(context, SimlabStrings.pick(lang, "Gagal ekspor: $errMsg", "Export failed: $errMsg"), Toast.LENGTH_LONG).show()
                        }
                    }
                )
            }
        } else null,
        focusButton = { compact ->
            SimlabFocusTableButton(
                onClick = { showFocusTable = true },
                testTag = "btn_focus_maintenance_table",
                compact = compact
            )
        },
        viewToggle = { compact ->
            SimlabViewModeToggle(
                isTableMode = isTableMode,
                onModeChange = { isTableMode = it },
                compact = compact,
                tableTag = "btn_maint_view_table",
                cardTag = "btn_maint_view_card"
            )
        },
        bottomFooter = if (tasks.size >= taskLimit) {
            {
                OutlinedButton(
                    onClick = { taskLimit += MaintenanceRepository.DEFAULT_TASKS_LIMIT },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 10.dp)
                        .heightIn(min = 48.dp)
                        .testTag("btn_load_more_maintenance")
                ) {
                    Text(
                        text = SimlabStrings.pick(lang, "Muat lebih banyak", "Load more"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else null,
        speedDialActions = speedDialActions,
        speedDialExpanded = isQuickMenuOpen,
        onSpeedDialExpandedChange = { isQuickMenuOpen = it },
        speedDialToggleTag = "fab_speed_dial_maintenance",
        mainFab = if (canOperate) {
            {
                FloatingActionButton(
                    onClick = {
                        isQuickMenuOpen = false
                        prefillTargetAsset = null
                        editingTask = null
                        showCreateDialog = true
                    },
                    containerColor = TealDark,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_create_maintenance")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Buat Jadwal Perawatan", "Create Maintenance Schedule"))
                }
            }
        } else null
    ) {
        if (filteredTasks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SimlabEmptyState(
                    icon = Icons.Default.Build,
                    title = if (tasks.isEmpty()) {
                        localizedText("Belum Ada Jadwal Perawatan", "No Maintenance Tasks Yet")
                    } else {
                        localizedText("Jadwal Tidak Ditemukan", "No Matching Tasks Found")
                    },
                    subtitle = if (tasks.isEmpty()) {
                        localizedText(
                            "Buat jadwal perawatan per PC, unit aset, atau Ruang Lab.",
                            "Create maintenance schedules per PC, asset unit, or Lab Room."
                        )
                    } else {
                        localizedText(
                            "Tidak ada jadwal yang sesuai dengan filter atau pencarian.",
                            "No schedules match your current filter or search."
                        )
                    },
                    actionLabel = if (tasks.isEmpty() && canOperate) localizedText("Buat Jadwal", "Create Schedule") else null,
                    onActionClick = if (tasks.isEmpty() && canOperate) ({ showCreateDialog = true }) else null
                )
            }
        } else if (isTableMode) {
            MaintenanceDataTable(
                tasks = filteredTasks,
                canOperate = canOperate,
                canDelete = canDelete,
                isWideMode = false,
                isFocusMode = false,
                onComplete = { completingTask = it },
                onEdit = { editingTask = it; prefillTargetAsset = null; showCreateDialog = true },
                onDelete = { deletingTask = it },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isCompact = maxWidth < 380.dp
                val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
                val cardListState = rememberSimlabLookaheadLazyListState()
                LazyColumn(
                    state = cardListState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    simlabAdaptiveGridRows(
                        items = filteredTasks,
                        columns = columns,
                        isCompact = isCompact,
                        keyPrefix = "maint",
                        keySelector = { it.id }
                    ) { task, _ ->
                        MaintenanceTaskCard(
                            task = task,
                            canOperate = canOperate,
                            canDelete = !isReadOnlyMaintenance && AccessPolicy.canOperateLab(userProfile, task.labId, labs),
                            onComplete = { completingTask = it },
                            onEdit = { editingTask = it; prefillTargetAsset = null; showCreateDialog = true },
                            onDelete = { deletingTask = it }
                        )
                    }
                    item(key = "maint_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateOrEditMaintenanceDialog(
            labs = scopedLabs,
            assets = assets,
            workstations = sharedWorkstations,
            defaultLabId = selectedLabId,
            userProfile = userProfile,
            initialAsset = prefillTargetAsset,
            editingTask = editingTask,
            isSubmitting = isSubmitting,
            onDismiss = { showCreateDialog = false; editingTask = null; prefillTargetAsset = null },
            onSubmit = { task ->
                isSubmitting = true
                coroutineScope.launch {
                    val isEdit = task.id.isNotBlank()
                    val res = if (isEdit) {
                        maintenanceRepository.updateTask(task).map { task.id }
                    } else {
                        maintenanceRepository.createTask(task)
                    }
                    isSubmitting = false
                    res.onSuccess { taskId ->
                        val baseDetails = "${if (isEdit) "Memperbarui" else "Membuat"} jadwal perawatan '${task.title}' (${task.scopeSummary()})"
                        val details = if (isEdit) {
                            AccessPolicy.withNonAdminOwnerAttribution(
                                baseDetails,
                                userProfile,
                                editingTask?.createdBy ?: task.createdBy,
                                editingTask?.createdByName ?: task.createdByName
                            )
                        } else {
                            baseDetails
                        }
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Teknisi",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = if (isEdit) "UPDATE_MAINTENANCE" else "CREATE_MAINTENANCE",
                            entityType = "MAINTENANCE_TASK",
                            entityId = taskId,
                            labId = task.labId,
                            details = details
                        )
                        showCreateDialog = false
                        editingTask = null
                        prefillTargetAsset = null
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(err.message, lang, "Gagal menyimpan jadwal perawatan", "Failed to save maintenance schedule"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (completingTask != null) {
        val target = completingTask!!
        val linkedAsset = remember(target.assetId, assets) {
            if (target.assetId.isBlank()) null else assets.firstOrNull { it.id == target.assetId }
        }
        CompleteMaintenanceDialog(
            task = target,
            linkedAsset = linkedAsset,
            isSubmitting = isSubmitting,
            onDismiss = { completingTask = null },
            onConfirm = { notes, scheduleNextCycle, assetSync ->
                isSubmitting = true
                coroutineScope.launch {
                    val res = maintenanceRepository.completeTask(
                        taskId = target.id,
                        technicianNotes = notes,
                        completedByUid = userProfile?.id.orEmpty(),
                        completedByName = userProfile?.name ?: "Teknisi Lab",
                        assetSync = assetSync,
                        scheduleNextCycle = scheduleNextCycle
                    )
                    isSubmitting = false
                    res.onSuccess { nextId ->
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Teknisi",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "COMPLETE_MAINTENANCE",
                            entityType = "MAINTENANCE_TASK",
                            entityId = target.id,
                            labId = target.labId,
                            details = AccessPolicy.withNonAdminOwnerAttribution(
                                buildString {
                                    append("Menyelesaikan perawatan '${target.title}' (${target.scopeSummary()})")
                                    if (assetSync != null) append(" + sinkron kondisi inventaris")
                                    if (!nextId.isNullOrBlank()) append(" + jadwal siklus berikutnya")
                                },
                                userProfile,
                                target.createdBy,
                                target.createdByName
                            )
                        )
                        completingTask = null
                        Toast.makeText(
                            context,
                            if (!nextId.isNullOrBlank()) {
                                SimlabStrings.pick(lang, "Perawatan selesai & siklus berikutnya dijadwalkan.", "Maintenance completed & next cycle scheduled.")
                            } else {
                                SimlabStrings.pick(lang, "Perawatan selesai dicatat.", "Maintenance marked as completed.")
                            },
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(err.message, lang, "Gagal menyelesaikan perawatan", "Failed to complete maintenance"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (deletingTask != null) {
        val target = deletingTask!!
        AlertDialog(
            onDismissRequest = { deletingTask = null },
            title = { Text(localizedText("Hapus Jadwal Perawatan?", "Delete Maintenance Schedule?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    localizedText(
                        "Jadwal '${target.title}' (${target.scopeSummaryFor(lang)}) akan dihapus permanen.",
                        "Schedule '${target.title}' (${target.scopeSummaryFor(lang)}) will be permanently deleted."
                    ),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val res = maintenanceRepository.deleteTask(target.id)
                            res.onSuccess {
                                auditRepository.logActivity(
                                    actorId = userProfile?.id.orEmpty(),
                                    actorName = userProfile?.name ?: "Pengelola Lab",
                                    actorRole = userProfile?.role ?: "staf_lab",
                                    action = "DELETE_MAINTENANCE",
                                    entityType = "MAINTENANCE_TASK",
                                    entityId = target.id,
                                    labId = target.labId,
                                    details = AccessPolicy.withNonAdminOwnerAttribution(
                                        "Menghapus jadwal perawatan '${target.title}'",
                                        userProfile,
                                        target.createdBy,
                                        target.createdByName
                                    )
                                )
                                deletingTask = null
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    SimlabStrings.localizeMessage(err.message, lang, "Gagal menghapus jadwal", "Failed to delete schedule"),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) { Text(SimlabStrings.delete(lang)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingTask = null }) { Text(SimlabStrings.cancel(lang)) }
            }
        )
    }

    if (showFocusTable) {
        SimlabFocusTableDialog(
            title = localizedText("Mode Fokus • Jadwal Perawatan", "Focus Mode • Maintenance"),
            countLabel = localizedText("${filteredTasks.size} Jadwal", "${filteredTasks.size} Tasks"),
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTable = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = localizedText("Cari jadwal, PC-01, atau aset...", "Search task, PC-01, or asset..."),
            filterContent = {
                ConditionFilterChip(label = SimlabStrings.all(lang), count = tasks.size, isSelected = activeFilter == null, onClick = { activeFilter = null })
                ConditionFilterChip(label = localizedText("Per Unit / PC", "Per Unit"), count = specificUnitCount, isSelected = activeFilter == MaintenanceScope.SPECIFIC_UNITS.code, onClick = { activeFilter = MaintenanceScope.SPECIFIC_UNITS.code })
                ConditionFilterChip(label = localizedText("Semua Unit", "All Units"), isSelected = activeFilter == MaintenanceScope.ALL_UNITS.code, onClick = { activeFilter = MaintenanceScope.ALL_UNITS.code })
                ConditionFilterChip(label = localizedText("Seluruh Lab", "Lab-Wide"), isSelected = activeFilter == MaintenanceScope.LAB_WIDE.code, onClick = { activeFilter = MaintenanceScope.LAB_WIDE.code })
                ConditionFilterChip(label = MaintenanceStatus.OVERDUE.labelFor(lang), count = overdueCount, isSelected = activeFilter == FILTER_OVERDUE, onClick = { activeFilter = FILTER_OVERDUE })
                ConditionFilterChip(label = MaintenanceStatus.COMPLETED.labelFor(lang), count = completedCount, isSelected = activeFilter == FILTER_COMPLETED, onClick = { activeFilter = FILTER_COMPLETED })
                LocalLabFilterChips(
                    scopedLabs = scopedLabs,
                    selectedLabCode = selectedLocalLabFilter,
                    showControls = showMultiLabControls,
                    onSelectLab = { selectedLocalLabFilter = it },
                    testTagPrefix = "chip_maintenance_focus"
                )
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_maintenance"
                )
            },
            isTableView = isTableMode,
            onViewModeChange = { isTableMode = it }
        ) {
            if (filteredTasks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.Build,
                        title = localizedText("Jadwal Tidak Ditemukan", "No Matching Tasks"),
                        subtitle = localizedText("Ubah filter atau kata kunci.", "Adjust filters or keywords.")
                    )
                }
            } else if (isTableMode) {
                MaintenanceDataTable(
                    tasks = filteredTasks,
                    canOperate = canOperate,
                    canDelete = canDelete,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    onComplete = { completingTask = it },
                    onEdit = { editingTask = it; prefillTargetAsset = null; showCreateDialog = true },
                    onDelete = { deletingTask = it },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
                    val focusListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(
                        state = focusListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simlabAdaptiveGridRows(
                            items = filteredTasks,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_maint",
                            keySelector = { it.id }
                        ) { task, _ ->
                            MaintenanceTaskCard(
                                task = task,
                                canOperate = canOperate,
                                canDelete = !isReadOnlyMaintenance && AccessPolicy.canOperateLab(userProfile, task.labId, labs),
                                onComplete = { completingTask = it },
                                onEdit = { editingTask = it; prefillTargetAsset = null; showCreateDialog = true },
                                onDelete = { deletingTask = it }
                            )
                        }
                        item(key = "focus_maint_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    if (showMonthlyReportDialog &&
        consumableRepository != null &&
        workstationRepository != null &&
        reportSignatureRepository != null &&
        appPreferencesRepository != null
    ) {
        val initialLab = remember(scopedLabs, selectedLabId) {
            if (selectedLabId.isBlank() || selectedLabId.equals("ALL", ignoreCase = true)) null
            else scopedLabs.firstOrNull { it.code.equals(selectedLabId, ignoreCase = true) }
        }
        PrintReportDialog(
            initialType = ReportType.MAINTENANCE,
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
            maintenanceRepository = maintenanceRepository,
            onDismiss = { showMonthlyReportDialog = false }
        )
    }
}
