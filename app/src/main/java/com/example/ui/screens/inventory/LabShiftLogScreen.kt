package com.example.ui.screens.inventory

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.ShiftPeriod
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.shared.DefaultListViewMode
import com.example.data.repository.inventory.LabShiftLogRepository
import com.example.domain.shared.AccessPolicy
import com.example.domain.shared.LocalLabFilterHelper
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.domain.shared.AcademicSemesterCalendar
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.LocalLabFilterChips
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.components.inventory.LabShiftLogDataTable
import com.example.ui.components.shared.SimlabConfirmDialog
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
import com.example.ui.theme.localizedText
import com.example.util.ExcelExportHelper
import com.example.util.OperationalSortOption
import com.example.util.RecordSortUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabShiftLogScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    shiftLogs: List<LabShiftLog>,
    shiftLogRepository: LabShiftLogRepository,
    auditRepository: AuditRepository,
    defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE,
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
    val scopedLogs = remember(shiftLogs, selectedLabId, selectedLocalLabFilter, userProfile, allowedLabSet) {
        shiftLogs.filter { log ->
            val inLab = selectedLabId.isBlank() || selectedLabId == "ALL" || log.labId.equals(selectedLabId, ignoreCase = true)
            val inScope = userProfile?.hasGlobalLabAccess == true || log.labId.uppercase() in allowedLabSet
            inLab && inScope && LocalLabFilterHelper.matchesLab(log.labId, selectedLocalLabFilter)
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var shiftFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(OperationalSortOption.NEWEST) }
    var isTableMode by remember(defaultViewMode) {
        mutableStateOf(defaultViewMode != DefaultListViewMode.CARDS)
    }
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingLog by remember { mutableStateOf<LabShiftLog?>(null) }
    var deletingLog by remember { mutableStateOf<LabShiftLog?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val filteredLogs = remember(scopedLogs, searchQuery, shiftFilter, sortOption) {
        val q = searchQuery.trim()
        val filtered = scopedLogs.filter { log ->
            val matchQ = q.isBlank() ||
                log.summaryNotes.contains(q, ignoreCase = true) ||
                log.handoverNotes.contains(q, ignoreCase = true) ||
                log.createdByName.contains(q, ignoreCase = true) ||
                log.labId.contains(q, ignoreCase = true) ||
                log.dateString.contains(q, ignoreCase = true)
            val matchShift = shiftFilter == null || log.shiftPeriod == shiftFilter
            matchQ && matchShift
        }
        RecordSortUtils.sortShiftLogs(filtered, sortOption)
    }

    val allPassedCount = remember(scopedLogs) { scopedLogs.count { it.passedChecklistCount == 5 } }
    val issueFlaggedCount = remember(scopedLogs) { scopedLogs.count { it.passedChecklistCount < 5 } }
    val withHandoverCount = remember(scopedLogs) { scopedLogs.count { it.handoverNotes.isNotBlank() } }

    val statItems = remember(scopedLogs.size, allPassedCount, issueFlaggedCount, withHandoverCount, lang) {
        listOf(
            SimlabMiniStatItem(SimlabStrings.pick(lang, "Total Log", "Total Logs"), "${scopedLogs.size}", SimlabStrings.pick(lang, "Catatan shift", "Shift entries"), Icons.Default.AssignmentTurnedIn, TealDark),
            SimlabMiniStatItem(SimlabStrings.pick(lang, "Kondisi Prima", "All Clear"), "$allPassedCount", "5/5 OK", Icons.Default.CheckCircle, Color(0xFF10B981)),
            SimlabMiniStatItem(SimlabStrings.pick(lang, "Ada Temuan", "Flagged"), "$issueFlaggedCount", SimlabStrings.pick(lang, "Perlu perhatian", "Needs attention"), Icons.Default.Warning, Color(0xFFF59E0B)),
            SimlabMiniStatItem(SimlabStrings.pick(lang, "Serah Terima", "Handovers"), "$withHandoverCount", SimlabStrings.pick(lang, "Ada catatan", "With notes"), Icons.Default.SwapHoriz, Color(0xFF0284C7))
        )
    }

    SimlabOperationalListScaffold(
        headerTitle = SimlabStrings.shiftLogbook(lang),
        headerSubtitle = localizedText(
            "Checklist kesiapan lab (listrik, jaringan, AC, kebersihan, kunci) & serah terima shift",
            "Daily readiness checklist (power, network, AC, cleanliness, security) & shift handover"
        ),
        headerIcon = Icons.Default.AssignmentTurnedIn,
        stats = statItems,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        searchPlaceholder = localizedText("Cari catatan shift, petugas, tanggal, atau lab...", "Search notes, staff, date, or lab room..."),
        filterChipsContent = {
            ConditionFilterChip(
                label = SimlabStrings.all(lang),
                count = scopedLogs.size,
                isSelected = shiftFilter == null,
                onClick = { shiftFilter = null }
            )
            ShiftPeriod.entries.forEach { sp ->
                ConditionFilterChip(
                    label = sp.labelFor(lang),
                    count = scopedLogs.count { it.shiftEnum == sp },
                    isSelected = shiftFilter == sp.code,
                    onClick = { shiftFilter = if (shiftFilter == sp.code) null else sp.code }
                )
            }
            LocalLabFilterChips(
                scopedLabs = scopedLabs,
                selectedLabCode = selectedLocalLabFilter,
                showControls = showMultiLabControls,
                onSelectLab = { selectedLocalLabFilter = it },
                testTagPrefix = "chip_shift_log"
            )
        },
        countText = localizedText("${filteredLogs.size} Log Shift", "${filteredLogs.size} Shift Logs"),
        sortContent = {
            SimlabSortMenuChip(
                options = OperationalSortOption.entries,
                selectedOption = sortOption,
                optionLabel = { it.labelFor(lang) },
                onSelect = { sortOption = it },
                testTag = "btn_sort_shift_log"
            )
        },
        exportAction = if (filteredLogs.isNotEmpty()) {
            { compact ->
                SimlabToolbarActionChip(
                    label = SimlabStrings.pick(lang, "Ekspor", "Export"),
                    icon = Icons.Default.Share,
                    accentColor = Color(0xFF10B981),
                    compact = compact,
                    contentDescription = SimlabStrings.exportExcel(lang),
                    modifier = Modifier.testTag("btn_export_shift_logs_xlsx"),
                    onClick = {
                        val res = ExcelExportHelper.exportShiftLogs(
                            context = context,
                            logs = filteredLogs,
                            labFilter = LocalLabFilterHelper.effectiveExportLabFilter(selectedLabId, selectedLocalLabFilter),
                            actorName = userProfile?.name ?: SimlabStrings.pick(lang, "Staf Lab", "Lab Staff"),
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
                onClick = { showFocusTableDialog = true },
                testTag = "btn_focus_shift_log_table",
                compact = compact
            )
        },
        viewToggle = { compact ->
            SimlabViewModeToggle(
                isTableMode = isTableMode,
                onModeChange = { isTableMode = it },
                compact = compact,
                tableTag = "btn_shift_log_view_table",
                cardTag = "btn_shift_log_view_card"
            )
        },
        mainFab = if (canOperate && scopedLabs.isNotEmpty()) {
            {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_shift_log")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Catat Log Shift", "Add Shift Log"))
                }
            }
        } else null
    ) {
        if (filteredLogs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SimlabEmptyState(
                    icon = Icons.Default.AssignmentTurnedIn,
                    title = localizedText("Belum Ada Log Harian Lab", "No Daily Shift Logs Yet"),
                    subtitle = localizedText(
                        "Catat kondisi ruang lab saat pembukaan atau penutupan shift beserta catatan serah terima petugas berikutnya.",
                        "Record lab readiness checks during shift open/close along with handover notes for the next shift."
                    )
                )
            }
        } else if (isTableMode) {
            LabShiftLogDataTable(
                logs = filteredLogs,
                labs = labs,
                userProfile = userProfile,
                canOperate = canOperate,
                isWideMode = false,
                isFocusMode = false,
                onEdit = { editingLog = it },
                onDelete = { deletingLog = it },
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
                        items = filteredLogs,
                        columns = columns,
                        isCompact = isCompact,
                        keyPrefix = "shift_log",
                        keySelector = { it.id }
                    ) { log, _ ->
                        ShiftLogCard(
                            log = log,
                            labs = labs,
                            userProfile = userProfile,
                            canOperate = canOperate,
                            onEdit = { editingLog = log },
                            onDelete = { deletingLog = log }
                        )
                    }
                    item(key = "shift_log_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }
    }

    if (showFocusTableDialog) {
        SimlabFocusTableDialog(
            title = localizedText("Mode Fokus • Buku Log Shift Lab", "Focus Mode • Lab Shift Logbook"),
            countLabel = localizedText("${filteredLogs.size} Log Shift", "${filteredLogs.size} Shift Logs"),
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTableDialog = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = localizedText("Cari catatan shift, petugas, atau lab...", "Search notes, staff, or lab..."),
            filterContent = {
                ConditionFilterChip(
                    label = SimlabStrings.all(lang),
                    count = scopedLogs.size,
                    isSelected = shiftFilter == null,
                    onClick = { shiftFilter = null }
                )
                ShiftPeriod.entries.forEach { sp ->
                    ConditionFilterChip(
                        label = sp.labelFor(lang),
                        count = scopedLogs.count { it.shiftEnum == sp },
                        isSelected = shiftFilter == sp.code,
                        onClick = { shiftFilter = if (shiftFilter == sp.code) null else sp.code }
                    )
                }
                LocalLabFilterChips(
                    scopedLabs = scopedLabs,
                    selectedLabCode = selectedLocalLabFilter,
                    showControls = showMultiLabControls,
                    onSelectLab = { selectedLocalLabFilter = it },
                    testTagPrefix = "chip_shift_log_focus"
                )
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_shift_log"
                )
            },
            isTableView = isTableMode,
            onViewModeChange = { isTableMode = it }
        ) {
            if (filteredLogs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.AssignmentTurnedIn,
                        title = localizedText("Log Shift Tidak Ditemukan", "No Shift Logs Found"),
                        subtitle = localizedText("Ubah filter atau kata kunci.", "Adjust filters or keywords.")
                    )
                }
            } else if (isTableMode) {
                LabShiftLogDataTable(
                    logs = filteredLogs,
                    labs = labs,
                    userProfile = userProfile,
                    canOperate = canOperate,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    onEdit = { editingLog = it },
                    onDelete = { deletingLog = it },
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
                            items = filteredLogs,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_shift_log",
                            keySelector = { it.id }
                        ) { log, _ ->
                            ShiftLogCard(
                                log = log,
                                labs = labs,
                                userProfile = userProfile,
                                canOperate = canOperate,
                                onEdit = { editingLog = log },
                                onDelete = { deletingLog = log }
                            )
                        }
                        item(key = "focus_shift_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingLog != null) {
        ShiftLogFormDialog(
            labs = scopedLabs,
            defaultLabId = selectedLabId,
            initial = editingLog,
            isSubmitting = isBusy,
            onDismiss = {
                showCreateDialog = false
                editingLog = null
            },
            onSave = { log ->
                isBusy = true
                scope.launch {
                    val enriched = log.copy(
                        createdBy = log.createdBy.ifBlank { userProfile?.id.orEmpty() },
                        createdByName = log.createdByName.ifBlank { userProfile?.name ?: userProfile?.email.orEmpty() }
                    )
                    val res = shiftLogRepository.saveShiftLog(enriched)
                    isBusy = false
                    res.onSuccess { docId ->
                        val baseDetails = "Shift ${enriched.shiftPeriod} (${enriched.dateString}) • ${enriched.passedChecklistCount}/5 OK"
                        val details = if (editingLog != null) {
                            AccessPolicy.withNonAdminOwnerAttribution(
                                baseDetails,
                                userProfile,
                                editingLog!!.createdBy,
                                editingLog!!.createdByName
                            )
                        } else {
                            baseDetails
                        }
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Staf Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = if (editingLog == null) "CREATE_SHIFT_LOG" else "UPDATE_SHIFT_LOG",
                            entityType = "LAB_SHIFT_LOG",
                            entityId = docId,
                            labId = enriched.labId,
                            details = details
                        )
                        showCreateDialog = false
                        editingLog = null
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    deletingLog?.let { log ->
        SimlabConfirmDialog(
            title = localizedText("Hapus Log Shift?", "Delete Shift Log?"),
            message = localizedText(
                "Catatan shift ${log.dateString} (${log.shiftEnum.labelFor(lang)}) untuk ${log.labId} akan dihapus.",
                "Shift log ${log.dateString} (${log.shiftEnum.labelFor(lang)}) for ${log.labId} will be deleted."
            ),
            confirmText = SimlabStrings.delete(lang),
            dismissText = SimlabStrings.cancel(lang),
            accentColor = Color(0xFFDC2626),
            onConfirm = {
                deletingLog = null
                scope.launch {
                    shiftLogRepository.deleteShiftLog(log.id)
                        .onSuccess {
                            auditRepository.logActivity(
                                actorId = userProfile?.id.orEmpty(),
                                actorName = userProfile?.name ?: "Staf Lab",
                                actorRole = userProfile?.role ?: "staf_lab",
                                action = "DELETE_SHIFT_LOG",
                                entityType = "LAB_SHIFT_LOG",
                                entityId = log.id,
                                labId = log.labId,
                                details = AccessPolicy.withNonAdminOwnerAttribution(
                                    "Menghapus log shift ${log.dateString} (${log.shiftPeriod})",
                                    userProfile,
                                    log.createdBy,
                                    log.createdByName
                                )
                            )
                        }
                        .onFailure { err ->
                            Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                        }
                }
            },
            onDismiss = { deletingLog = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShiftLogCard(
    log: LabShiftLog,
    labs: List<Lab>,
    userProfile: UserProfile?,
    canOperate: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val allOk = log.passedChecklistCount == 5
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("card_shift_log_${log.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${log.labName.ifBlank { log.labId }} • ${log.dateString}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SimlabStatusBadge(text = log.shiftEnum.labelFor(lang), variant = BadgeVariant.INFO)
                SimlabStatusBadge(
                    text = "${log.passedChecklistCount}/5 OK",
                    variant = if (allOk) BadgeVariant.SUCCESS else BadgeVariant.WARNING
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CheckBadge(localizedText("Listrik", "Power"), log.powerOk)
            CheckBadge(localizedText("Jaringan", "Network"), log.networkOk)
            CheckBadge("AC", log.acOk)
            CheckBadge(localizedText("Kebersihan", "Cleanliness"), log.cleanlinessOk)
            CheckBadge(localizedText("Kunci Aman", "Security Lock"), log.securityLockOk)
        }

        Text(log.summaryNotes, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)

        if (log.handoverNotes.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x140284C7))
                    .border(1.dp, Color(0x330284C7), RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = localizedText("Catatan Serah Terima Shift:", "Shift Handover Notes:"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0284C7)
                    )
                    Text(log.handoverNotes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${localizedText("Petugas", "Staff")}: ${log.createdByName.ifBlank { "-" }}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val canOperateLog = AccessPolicy.canOperateLab(userProfile, log.labId, labs)
            val canModify = canOperateLog || log.createdBy == userProfile?.id
            if (canOperate && canModify) {
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Edit, contentDescription = SimlabStrings.edit(lang), modifier = Modifier.size(18.dp))
                    }
                    if (canOperateLog) {
                        IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = SimlabStrings.delete(lang), tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckBadge(label: String, ok: Boolean) {
    SimlabStatusBadge(
        text = if (ok) "✓ $label" else "✗ $label",
        variant = if (ok) BadgeVariant.SUCCESS else BadgeVariant.DANGER,
        fontSize = 10.sp
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ShiftLogFormDialog(
    labs: List<Lab>,
    defaultLabId: String,
    initial: LabShiftLog?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (LabShiftLog) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == com.example.data.repository.shared.AppLanguage.ENGLISH
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val yesterday = remember {
        val cal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, -1) }
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    val initialLab = remember(initial, labs, defaultLabId) {
        initial?.labId?.takeIf { it.isNotBlank() }
            ?: defaultLabId.takeIf { it.isNotBlank() && it != "ALL" }
            ?: labs.firstOrNull()?.code.orEmpty()
    }
    var selectedLabId by remember { mutableStateOf(initialLab) }
    var labExpanded by remember { mutableStateOf(false) }
    var dateString by remember(initial) { mutableStateOf(initial?.dateString?.ifBlank { today } ?: today) }
    var showDatePicker by remember { mutableStateOf(false) }
    var shiftPeriod by remember(initial) { mutableStateOf(initial?.shiftEnum ?: ShiftPeriod.MORNING) }
    var powerOk by remember(initial) { mutableStateOf(initial?.powerOk ?: true) }
    var networkOk by remember(initial) { mutableStateOf(initial?.networkOk ?: true) }
    var acOk by remember(initial) { mutableStateOf(initial?.acOk ?: true) }
    var cleanlinessOk by remember(initial) { mutableStateOf(initial?.cleanlinessOk ?: true) }
    var securityLockOk by remember(initial) { mutableStateOf(initial?.securityLockOk ?: true) }
    var summaryNotes by remember(initial) { mutableStateOf(initial?.summaryNotes.orEmpty()) }
    var handoverNotes by remember(initial) { mutableStateOf(initial?.handoverNotes.orEmpty()) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (initial == null) localizedText("Catat Buku Log Shift", "New Shift Logbook Entry")
                else localizedText("Ubah Log Shift", "Edit Shift Log"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = labExpanded,
                    onExpandedChange = { labExpanded = !labExpanded }
                ) {
                    val matchedLab = labs.firstOrNull { it.code == selectedLabId }
                    OutlinedTextField(
                        value = matchedLab?.let { "${it.name} (${it.code})" } ?: selectedLabId,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(SimlabStrings.labRoom(lang)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = labExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = labExpanded, onDismissRequest = { labExpanded = false }) {
                        labs.forEach { lab ->
                            DropdownMenuItem(
                                text = { Text("${lab.name} (${lab.code})") },
                                onClick = {
                                    labExpanded = false
                                    selectedLabId = lab.code
                                }
                            )
                        }
                    }
                }

                Text(localizedText("Tanggal Shift *", "Shift Date *"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = dateString == today,
                        onClick = { dateString = today },
                        label = { Text(localizedText("Hari Ini", "Today"), fontSize = 11.sp) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = dateString == yesterday,
                        onClick = { dateString = yesterday },
                        label = { Text(localizedText("Kemarin", "Yesterday"), fontSize = 11.sp) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("input_shift_date"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = AcademicSemesterCalendar.formatIsoDateIndonesian(dateString, isEn),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = dateString,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = localizedText("Pilih tanggal shift", "Pick shift date"),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Text(localizedText("Periode Shift", "Shift Period"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShiftPeriod.entries.forEach { sp ->
                        FilterChip(
                            selected = shiftPeriod == sp,
                            onClick = { shiftPeriod = sp },
                            label = { Text(sp.labelFor(lang), fontSize = 11.sp) }
                        )
                    }
                }

                Text(localizedText("Checklist Kondisi Ruangan", "Room Readiness Checklist"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                ShiftCheckRow(localizedText("Kelistrikan & MCB Aman", "Electrical & MCB OK"), powerOk) { powerOk = it }
                ShiftCheckRow(localizedText("Jaringan Internet / LAN Aktif", "Network / LAN Active"), networkOk) { networkOk = it }
                ShiftCheckRow(localizedText("AC & Pendingin Berfungsi", "AC / Cooling Operational"), acOk) { acOk = it }
                ShiftCheckRow(localizedText("Kebersihan & Kerapian Lab", "Lab Clean & Tidy"), cleanlinessOk) { cleanlinessOk = it }
                ShiftCheckRow(localizedText("Pintu, Kunci & Jendela Terkunci", "Doors & Windows Secured"), securityLockOk) { securityLockOk = it }

                OutlinedTextField(
                    value = summaryNotes,
                    onValueChange = { summaryNotes = it },
                    label = { Text(localizedText("Ringkasan Kondisi & Kejadian Shift", "Shift Summary & Observations")) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("input_shift_summary")
                )
                OutlinedTextField(
                    value = handoverNotes,
                    onValueChange = { handoverNotes = it },
                    label = { Text(localizedText("Catatan Serah Terima ke Shift Berikutnya", "Handover Notes for Next Shift")) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("input_shift_handover")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val matchedLab = labs.firstOrNull { it.code == selectedLabId }
                    val base = initial ?: LabShiftLog()
                    onSave(
                        base.copy(
                            labId = selectedLabId,
                            labName = matchedLab?.name.orEmpty().ifBlank { selectedLabId },
                            dateString = dateString.trim(),
                            shiftPeriod = shiftPeriod.code,
                            powerOk = powerOk,
                            networkOk = networkOk,
                            acOk = acOk,
                            cleanlinessOk = cleanlinessOk,
                            securityLockOk = securityLockOk,
                            summaryNotes = summaryNotes.trim(),
                            handoverNotes = handoverNotes.trim()
                        )
                    )
                },
                enabled = !isSubmitting && selectedLabId.isNotBlank() && dateString.isNotBlank() && summaryNotes.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_shift_log")
            ) {
                com.example.ui.components.shared.SimlabButtonContent(
                    isLoading = isSubmitting,
                    indicatorColor = Color.White
                ) {
                    Text(SimlabStrings.save(lang))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text(SimlabStrings.cancel(lang)) }
        }
    )

    if (showDatePicker) {
        MaterialCalendarDatePickerModal(
            initialIsoDate = dateString,
            onDismiss = { showDatePicker = false },
            onDateSelected = { isoDate, _, _, _ ->
                dateString = isoDate
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun ShiftCheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
