package com.example.ui.screens.booking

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.shared.DefaultListViewMode
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemAppState
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemNumberingQrPolicy
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.shared.AppLanguage
import com.example.domain.booking.LabBookingDayPolicyStatus
import com.example.domain.booking.LabBookingDaySyncHelper
import com.example.domain.shared.HistoryDeduplicator
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.booking.ActiveKbmExclusionBanner
import com.example.ui.components.booking.BookingDataTable
import com.example.ui.components.booking.BookingItemCard
import com.example.ui.components.booking.BookingSemesterHistoryDialog
import com.example.ui.components.shared.BookingQrTicketDialog
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.components.booking.KbmExclusionManagementDialog
import com.example.ui.components.booking.LabBookingDialogHost
import kotlinx.coroutines.launch
import com.example.ui.components.inventory.LabRoomQrScannerDialog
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
import com.example.ui.components.booking.canManageKbmExclusions
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberText
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.BookingSortOption
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils
import com.example.util.ScheduleTimeUtils
import kotlinx.coroutines.flow.emptyFlow

enum class BookingViewMode {
    TABLE,
    CARD
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabBookingScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    bookingRepository: BookingRepository,
    systemConfigRepository: SystemConfigRepository,
    auditRepository: AuditRepository,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolMajors: List<SchoolMajor> = emptyList(),
    sharedBookings: List<LabBooking>? = null,
    sharedOperationalHours: SchoolOperationalHours? = null,
    sharedAssets: List<Asset> = emptyList(),
    defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE,
    isReadOnlyMaintenance: Boolean = false,
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    kbmExclusionRepository: KbmExclusionRepository? = null,
    sharedKbmExclusions: List<KbmExclusion>? = null,
    prefilledLab: Lab? = null,
    onConsumePrefilledLab: () -> Unit = {},
    onOpenOperationalPolicy: (() -> Unit)? = null,
    schoolName: String = "SIMLAB",
    numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory()
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val appStateFlow = remember(sharedOperationalHours == null, systemConfigRepository) {
        if (sharedOperationalHours != null) emptyFlow() else systemConfigRepository.observeAppState()
    }
    val appState by appStateFlow.collectAsStateWithLifecycle(initialValue = SystemAppState())
    val operationalHours = sharedOperationalHours ?: appState.operationalHours

    val scopedLabs = remember(labs, userProfile) {
        MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
    }
    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
    }
    val labDisplayNames = remember(labs) {
        labs.associate { it.code.trim().uppercase() to it.name.ifBlank { it.code } }
    }
    val showMultiLabControls = scopedLabs.size > 1 &&
        (selectedLabId.isBlank() || selectedLabId.equals("ALL", ignoreCase = true))

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var selectedLocalLabFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(BookingSortOption.NEWEST) }
    var viewMode by remember(defaultViewMode) {
        mutableStateOf(
            if (defaultViewMode == DefaultListViewMode.CARDS) BookingViewMode.CARD else BookingViewMode.TABLE
        )
    }

    val availableSortOptions = remember(showMultiLabControls) {
        if (showMultiLabControls) BookingSortOption.entries
        else BookingSortOption.entries.filterNot { it.isLabSort }
    }

    androidx.compose.runtime.LaunchedEffect(showMultiLabControls, selectedLabId, scopedLabs) {
        if (!showMultiLabControls) {
            selectedLocalLabFilter = null
            if (sortOption.isLabSort) sortOption = BookingSortOption.NEWEST
        } else if (selectedLocalLabFilter != null && scopedLabs.none { it.code.equals(selectedLocalLabFilter, ignoreCase = true) }) {
            selectedLocalLabFilter = null
        }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showLabQrScanner by remember { mutableStateOf(false) }
    var pendingScannedLabCode by remember { mutableStateOf<String?>(null) }
    var pendingScannedPurpose by remember { mutableStateOf<String?>(null) }
    var bookingToViewDetail by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToViewQr by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToApprove by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToReject by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToComplete by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToEdit by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToDelete by remember { mutableStateOf<LabBooking?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }
    var isQuickMenuOpen by remember { mutableStateOf(false) }
    var showKbmExclusionDialog by remember { mutableStateOf(false) }
    var showSemesterHistoryDialog by remember { mutableStateOf(false) }
    val todayIso = remember { ScheduleTimeUtils.todayIsoDate() }
    var selectedDateIso by remember { mutableStateOf(todayIso) }
    var showDatePicker by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(prefilledLab, isReadOnlyMaintenance) {
        if (prefilledLab != null) {
            if (!isReadOnlyMaintenance) {
                pendingScannedLabCode = prefilledLab.code
                pendingScannedPurpose = null
                showCreateDialog = true
            }
            onConsumePrefilledLab()
        }
    }

    val isPermanentCreator = userProfile?.isPermanentCreatorWeb == true
    val allowedMajorIds = remember(userProfile, scopedLabs, isPermanentCreator) {
        if (isPermanentCreator) null
        else buildSet<String> {
            userProfile?.assignedMajorId?.trim()?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
            scopedLabs.forEach { lab ->
                val mId = lab.effectiveMajorId().trim().uppercase()
                if (mId.isNotBlank() && mId != Lab.SHARED_MAJOR_ID) add(mId)
            }
        }
    }
    val kbmExclusionsFallbackFlow = remember(sharedKbmExclusions == null, kbmExclusionRepository, allowedLabIds, allowedMajorIds) {
        if (sharedKbmExclusions != null || kbmExclusionRepository == null) emptyFlow()
        else kbmExclusionRepository.observeExclusions(
            labIdFilter = "ALL",
            allowedLabIds = allowedLabIds,
            allowedMajorIds = allowedMajorIds
        )
    }
    val observedKbmExclusions by kbmExclusionsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allKbmExclusions = sharedKbmExclusions ?: observedKbmExclusions
    val effectiveLabFilter = selectedLocalLabFilter ?: selectedLabId.ifBlank { "ALL" }
    val effectiveLabMeta = remember(labs, effectiveLabFilter) {
        labs.firstOrNull { it.code.equals(effectiveLabFilter, ignoreCase = true) }
    }
    val selectedDateActiveExclusions = remember(
        allKbmExclusions,
        selectedDateIso,
        effectiveLabFilter,
        effectiveLabMeta,
        allowedLabIds,
        allowedMajorIds,
        isPermanentCreator
    ) {
        allKbmExclusions.filter { ex ->
            val matchesSelected = effectiveLabFilter.isBlank() || effectiveLabFilter.equals("ALL", ignoreCase = true) ||
                ex.appliesToLab(
                    targetLabId = effectiveLabFilter,
                    targetMajorId = effectiveLabMeta?.effectiveMajorId(),
                    targetMajorCode = effectiveLabMeta?.effectiveMajorCode()
                )
            val matchesScope = when (ex.resolvedScopeType()) {
                KbmExclusion.SCOPE_SCHOOL -> true
                KbmExclusion.SCOPE_MAJOR -> isPermanentCreator || allowedMajorIds == null || ex.majorId.trim().uppercase() in allowedMajorIds
                else -> isPermanentCreator || allowedLabIds == null || allowedLabIds.isEmpty() || ex.isAllLabs() || allowedLabIds.any { it.equals(ex.labId, ignoreCase = true) }
            }
            ex.isActive && ex.coversDate(selectedDateIso) && matchesSelected && matchesScope
        }
    }

    val activeBookingsFlow = remember(sharedBookings == null, selectedLabId, allowedLabIds, bookingRepository) {
        if (sharedBookings != null) emptyFlow() else bookingRepository.observeActiveBookings(selectedLabId, allowedLabIds)
    }
    val archivedBookingsFlow = remember(sharedBookings == null, selectedLabId, allowedLabIds, bookingRepository) {
        if (sharedBookings != null) emptyFlow() else bookingRepository.observeArchivedBookings(selectedLabId, allowedLabIds)
    }

    val activeBookings by activeBookingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val archivedBookings by archivedBookingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val rawScopedBookings = remember(sharedBookings, activeBookings, archivedBookings, selectedLabId, userProfile, labs) {
        val merged = if (sharedBookings != null) {
            val filteredByLab = if (selectedLabId.isBlank() || selectedLabId == "ALL") {
                sharedBookings
            } else {
                sharedBookings.filter { b ->
                    b.labId.equals(selectedLabId, ignoreCase = true) ||
                        b.labId.equals("ALL", ignoreCase = true) ||
                        b.applyToAllLabs
                }
            }
            HistoryDeduplicator.deduplicateAndSortBookings(filteredByLab, RecordSortOrder.NEWEST)
        } else {
            HistoryDeduplicator.deduplicateAndSortBookings(activeBookings + archivedBookings, RecordSortOrder.NEWEST)
        }
        MultiMajorScopePolicy.filterScopedBookings(merged, userProfile, labs)
    }

    val labFilteredBookings = remember(rawScopedBookings, selectedLocalLabFilter) {
        rawScopedBookings.filter { booking ->
            selectedLocalLabFilter == null ||
                booking.labId.equals(selectedLocalLabFilter, ignoreCase = true) ||
                booking.labId.equals("ALL", ignoreCase = true) ||
                booking.applyToAllLabs
        }
    }

    val dayResolution = remember(
        labFilteredBookings,
        selectedDateIso,
        labs,
        operationalHours,
        allKbmExclusions,
        operationalPolicy,
        effectiveLabFilter
    ) {
        LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = labFilteredBookings,
            targetIsoDate = selectedDateIso,
            labs = labs,
            schoolHours = operationalHours,
            kbmExclusions = allKbmExclusions,
            operationalPolicy = operationalPolicy,
            selectedLabFilter = effectiveLabFilter
        )
    }

    val isEnglish = lang == AppLanguage.ENGLISH
    val selectedDateFormatted = remember(selectedDateIso, isEnglish) {
        LabBookingDaySyncHelper.formatDayAndDate(selectedDateIso, isEnglish)
    }
    val displayInfoByBookingId = remember(dayResolution, isEnglish) {
        dayResolution.entries.associate { entry ->
            val info = if (isEnglish) {
                entry.displayInfo.copy(displayDateLabel = LabBookingDaySyncHelper.formatDayAndDate(entry.displayInfo.targetIsoDate, true))
            } else entry.displayInfo
            entry.booking.id to info
        }
    }

    val allBookings = remember(dayResolution) {
        dayResolution.entries.map { it.booking }
    }

    val filteredBookings = remember(
        allBookings,
        searchQuery,
        selectedStatusFilter,
        sortOption,
        labDisplayNames
    ) {
        val base = allBookings.filter { booking ->
            val matchesQuery = searchQuery.isBlank() ||
                booking.borrowerName.contains(searchQuery, ignoreCase = true) ||
                booking.borrowerClass.contains(searchQuery, ignoreCase = true) ||
                booking.purpose.contains(searchQuery, ignoreCase = true) ||
                booking.id.contains(searchQuery, ignoreCase = true) ||
                booking.labName.contains(searchQuery, ignoreCase = true)
            val matchesStatus = selectedStatusFilter == null || booking.status == selectedStatusFilter
            matchesQuery && matchesStatus
        }
        RecordSortUtils.sortBookings(base, sortOption, labDisplayNames)
    }

    val totalCount = allBookings.size
    val pendingCount = remember(allBookings) { allBookings.count { it.status == BookingStatus.PENDING.code } }
    val approvedCount = remember(allBookings) { allBookings.count { it.status == BookingStatus.APPROVED.code } }
    val completedCount = remember(allBookings) { allBookings.count { it.status == BookingStatus.COMPLETED.code } }

    val primary = MaterialTheme.colorScheme.primary
    val statItems = remember(totalCount, pendingCount, approvedCount, completedCount, primary, lang) {
        listOf(
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Total Pengajuan", "Total Bookings"),
                totalCount.toString(),
                SimlabStrings.all(lang),
                Icons.Default.CalendarMonth,
                primary
            ),
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Menunggu", "Pending"),
                pendingCount.toString(),
                SimlabStrings.pick(lang, "Verifikasi", "Verification"),
                Icons.Default.HourglassTop,
                Color(0xFF0284C7)
            ),
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Disetujui", "Approved"),
                approvedCount.toString(),
                SimlabStrings.pick(lang, "Terjadwal", "Scheduled"),
                Icons.Default.CheckCircle,
                Color(0xFF10B981)
            ),
            SimlabMiniStatItem(
                SimlabStrings.pick(lang, "Selesai", "Completed"),
                completedCount.toString(),
                SimlabStrings.pick(lang, "Arsip", "Archive"),
                Icons.Default.DoneAll,
                Color(0xFF8B5CF6)
            )
        )
    }

    val canCreateOrScanBooking = scopedLabs.isNotEmpty() && userProfile?.banned != true && !isReadOnlyMaintenance
    val canManageTanpaKbm = canManageKbmExclusions(userProfile) && !isReadOnlyMaintenance &&
        (kbmExclusionRepository != null || onOpenOperationalPolicy != null)
    val speedDialActions = buildList {
        if (canCreateOrScanBooking) {
            add(
                SimlabSpeedDialAction(
                    label = localizedText("QR Lab", "Lab QR"),
                    icon = Icons.Default.QrCodeScanner,
                    accentColor = primary,
                    testTag = "btn_scan_qr_booking",
                    onClick = { showLabQrScanner = true }
                )
            )
        }
        add(
            SimlabSpeedDialAction(
                label = localizedText("Riwayat Semester", "Semester History"),
                icon = Icons.Default.History,
                accentColor = Color(0xFF0284C7),
                testTag = "btn_semester_booking_history",
                onClick = { showSemesterHistoryDialog = true }
            )
        )
        if (canManageTanpaKbm) {
            add(
                SimlabSpeedDialAction(
                    label = localizedText("Tanpa KBM", "No-KBM"),
                    icon = Icons.Default.EventBusy,
                    accentColor = Color(0xFFD97706),
                    testTag = "btn_open_tanpa_kbm_policy",
                    onClick = {
                        if (onOpenOperationalPolicy != null) onOpenOperationalPolicy()
                        else showKbmExclusionDialog = true
                    }
                )
            )
        }
    }

    val showLimitNoticeBanner = rawScopedBookings.size >= 450
    val showTanpaKbmBanner = selectedDateActiveExclusions.isNotEmpty()
    val showDayPolicyNoticeBanner = !showTanpaKbmBanner &&
        dayResolution.policyStatus != LabBookingDayPolicyStatus.NORMAL

    SimlabOperationalListScaffold(
        headerTitle = SimlabStrings.labBookings(lang),
        headerIcon = Icons.Default.MeetingRoom,
        stats = statItems,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        searchPlaceholder = localizedText("Cari peminjam atau keperluan...", "Search borrower or purpose..."),
        filterChipsContent = {
            ConditionFilterChip(
                localizedText("Semua ($totalCount)", "All ($totalCount)"),
                isSelected = selectedStatusFilter == null,
                onClick = { selectedStatusFilter = null }
            )
            ConditionFilterChip(
                localizedText("Menunggu ($pendingCount)", "Pending ($pendingCount)"),
                isSelected = selectedStatusFilter == BookingStatus.PENDING.code,
                onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.PENDING.code) null else BookingStatus.PENDING.code }
            )
            ConditionFilterChip(
                localizedText("Disetujui ($approvedCount)", "Approved ($approvedCount)"),
                isSelected = selectedStatusFilter == BookingStatus.APPROVED.code,
                onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.APPROVED.code) null else BookingStatus.APPROVED.code }
            )
            ConditionFilterChip(
                localizedText("Selesai ($completedCount)", "Completed ($completedCount)"),
                isSelected = selectedStatusFilter == BookingStatus.COMPLETED.code,
                onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.COMPLETED.code) null else BookingStatus.COMPLETED.code }
            )
            ConditionFilterChip(
                localizedText("Ditolak", "Rejected"),
                isSelected = selectedStatusFilter == BookingStatus.REJECTED.code,
                onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.REJECTED.code) null else BookingStatus.REJECTED.code }
            )
            if (showMultiLabControls) {
                ConditionFilterChip(
                    label = localizedText("Semua Lab", "All Labs"),
                    isSelected = selectedLocalLabFilter == null,
                    onClick = { selectedLocalLabFilter = null },
                    modifier = Modifier.testTag("chip_booking_lab_all")
                )
                scopedLabs.forEach { lab ->
                    val isLabSelected = selectedLocalLabFilter.equals(lab.code, ignoreCase = true)
                    ConditionFilterChip(
                        label = lab.code.ifBlank { lab.name },
                        isSelected = isLabSelected,
                        onClick = {
                            selectedLocalLabFilter = if (isLabSelected) null else lab.code
                        },
                        modifier = Modifier.testTag("chip_booking_lab_${lab.code.trim().lowercase()}")
                    )
                }
            }
        },
        extraHeaderBanner = {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BookingDateSelectorBar(
                    dateLabel = selectedDateFormatted,
                    isToday = selectedDateIso == todayIso,
                    policyStatus = dayResolution.policyStatus,
                    hiddenKbmCount = dayResolution.hiddenKbmCount,
                    onPrevDay = { selectedDateIso = LabBookingDaySyncHelper.shiftIsoDate(selectedDateIso, -1) },
                    onNextDay = { selectedDateIso = LabBookingDaySyncHelper.shiftIsoDate(selectedDateIso, 1) },
                    onPickDate = { showDatePicker = true },
                    onResetToday = { selectedDateIso = todayIso }
                )
                if (showLimitNoticeBanner) {
                    Text(
                        text = localizedText(
                            "Menampilkan 500 catatan terbaru pada daftar langsung. Buka 'Riwayat Semester' pada menu aksi untuk memuat seluruh data semester.",
                            "Showing the latest 500 records in the live list. Open 'Semester History' in the action menu to load full semester records."
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("banner_booking_limit_notice")
                    )
                }
                if (showTanpaKbmBanner) {
                    ActiveKbmExclusionBanner(
                        exclusions = selectedDateActiveExclusions,
                        onManageClick = if (canManageTanpaKbm) {
                            {
                                if (onOpenOperationalPolicy != null) onOpenOperationalPolicy()
                                else showKbmExclusionDialog = true
                            }
                        } else null
                    )
                } else if (showDayPolicyNoticeBanner) {
                    BookingDayPolicyNoticeBanner(
                        reason = if (isEnglish) dayResolution.policyReasonEn else dayResolution.policyReasonId,
                        hiddenKbmCount = dayResolution.hiddenKbmCount
                    )
                }
            }
        },
        countText = localizedText("${filteredBookings.size} Pengajuan", "${filteredBookings.size} Bookings"),
        sortContent = {
            SimlabSortMenuChip(
                options = availableSortOptions,
                selectedOption = sortOption,
                optionLabel = { it.labelFor(lang) },
                onSelect = { sortOption = it },
                testTag = "btn_sort_booking"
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
        focusButton = if (allBookings.isNotEmpty()) {
            { compact ->
                SimlabFocusTableButton(
                    onClick = { showFocusTableDialog = true },
                    testTag = "btn_focus_booking_table",
                    compact = compact
                )
            }
        } else null,
        viewToggle = { compact ->
            SimlabViewModeToggle(
                isTableMode = viewMode == BookingViewMode.TABLE,
                onModeChange = { isTable -> viewMode = if (isTable) BookingViewMode.TABLE else BookingViewMode.CARD },
                compact = compact
            )
        },
        speedDialActions = speedDialActions,
        speedDialExpanded = isQuickMenuOpen,
        onSpeedDialExpandedChange = { isQuickMenuOpen = it },
        speedDialToggleTag = "fab_speed_dial_booking",
        mainFab = if (canCreateOrScanBooking) {
            {
                FloatingActionButton(
                    onClick = {
                        isQuickMenuOpen = false
                        showCreateDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_booking")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Catat Peminjaman Lab", "Record Lab Booking"))
                }
            }
        } else null
    ) {
        val contentState = when {
            filteredBookings.isEmpty() -> 0
            viewMode == BookingViewMode.TABLE -> 1
            else -> 2
        }

        AnimatedContent(
            targetState = contentState,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "booking_view_mode"
        ) { state ->
            when (state) {
                0 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val emptySubtitle = if (dayResolution.hiddenKbmCount > 0 && dayResolution.policyStatus != LabBookingDayPolicyStatus.NORMAL) {
                        val reason = if (isEnglish) dayResolution.policyReasonEn else dayResolution.policyReasonId
                        localizedText(
                            "Tidak ada peminjaman pada $selectedDateFormatted. ${dayResolution.hiddenKbmCount} jadwal KBM disembunyikan ($reason).",
                            "No bookings on $selectedDateFormatted. ${dayResolution.hiddenKbmCount} KBM schedule(s) hidden ($reason)."
                        )
                    } else {
                        localizedText(
                            "Tidak ada jadwal KBM atau peminjaman reguler pada $selectedDateFormatted.",
                            "No KBM classes or regular bookings on $selectedDateFormatted."
                        )
                    }
                    SimlabEmptyState(
                        icon = Icons.Default.MeetingRoom,
                        title = localizedText("Tidak Ada Peminjaman Lab", "No Lab Bookings"),
                        subtitle = emptySubtitle
                    )
                }
                1 -> BookingDataTable(
                    bookings = filteredBookings,
                    labs = labs,
                    userProfile = userProfile,
                    displayInfoByBookingId = displayInfoByBookingId,
                    modifier = Modifier.fillMaxSize(),
                    onViewDetail = { bookingToViewDetail = it },
                    onViewQr = { bookingToViewQr = it },
                    onEdit = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(context, SimlabStrings.pick(lang, "Mode pemeliharaan aktif: perubahan data dinonaktifkan.", "Maintenance mode active: data changes are disabled."), Toast.LENGTH_SHORT).show()
                        } else {
                            bookingToEdit = target
                        }
                    },
                    onDelete = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(context, SimlabStrings.pick(lang, "Mode pemeliharaan aktif: penghapusan dinonaktifkan.", "Maintenance mode active: deletion is disabled."), Toast.LENGTH_SHORT).show()
                        } else {
                            bookingToDelete = target
                        }
                    },
                    onApprove = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(context, SimlabStrings.pick(lang, "Mode pemeliharaan aktif: persetujuan dinonaktifkan.", "Maintenance mode active: approvals are disabled."), Toast.LENGTH_SHORT).show()
                        } else {
                            bookingToApprove = target
                        }
                    },
                    onRejectPrompt = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(context, SimlabStrings.pick(lang, "Mode pemeliharaan aktif: penolakan dinonaktifkan.", "Maintenance mode active: rejections are disabled."), Toast.LENGTH_SHORT).show()
                        } else {
                            bookingToReject = target
                        }
                    },
                    onComplete = { target ->
                        if (isReadOnlyMaintenance) {
                            Toast.makeText(context, SimlabStrings.pick(lang, "Mode pemeliharaan aktif: penyelesaian dinonaktifkan.", "Maintenance mode active: completion is disabled."), Toast.LENGTH_SHORT).show()
                        } else {
                            bookingToComplete = target
                        }
                    }
                )
                else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    val cardListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(state = cardListState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        simlabAdaptiveGridRows(
                            items = filteredBookings,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "book",
                            keySelector = { it.id }
                        ) { booking, compact ->
                            BookingItemCard(
                                booking = booking,
                                labs = labs,
                                userProfile = userProfile,
                                isCompact = compact,
                                displayInfo = displayInfoByBookingId[booking.id],
                                onApprove = { if (!isReadOnlyMaintenance) bookingToApprove = booking },
                                onReject = { if (!isReadOnlyMaintenance) bookingToReject = booking },
                                onComplete = { if (!isReadOnlyMaintenance) bookingToComplete = booking },
                                onViewDetail = { bookingToViewDetail = booking },
                                onViewQr = { bookingToViewQr = booking },
                                onEdit = { if (!isReadOnlyMaintenance) bookingToEdit = booking },
                                onDelete = { if (!isReadOnlyMaintenance) bookingToDelete = booking }
                            )
                        }
                        item(key = "book_bottom_spacer") { Spacer(modifier = Modifier.height(112.dp)) }
                    }
                }
            }
        }
    }

    LabBookingDialogHost(
        context = context,
        coroutineScope = coroutineScope,
        userProfile = userProfile,
        labs = labs,
        scopedLabs = scopedLabs,
        selectedLabId = selectedLabId,
        operationalHours = operationalHours,
        filteredBookings = filteredBookings,
        bookingRepository = bookingRepository,
        auditRepository = auditRepository,
        schoolPersonnel = schoolPersonnel,
        schoolClasses = schoolClasses,
        schoolMajors = schoolMajors,
        showCreateDialog = showCreateDialog,
        prefilledLabCode = pendingScannedLabCode,
        prefilledPurpose = pendingScannedPurpose,
        bookingToViewDetail = bookingToViewDetail,
        bookingToApprove = bookingToApprove,
        bookingToReject = bookingToReject,
        bookingToComplete = bookingToComplete,
        bookingToEdit = bookingToEdit,
        bookingToDelete = bookingToDelete,
        showExportCategoryDialog = showExportCategoryDialog,
        operationalPolicy = operationalPolicy,
        onDismissCreate = {
            showCreateDialog = false
            pendingScannedLabCode = null
            pendingScannedPurpose = null
        },
        onDismissDetail = { bookingToViewDetail = null },
        onDismissApprove = { bookingToApprove = null },
        onDismissReject = { bookingToReject = null },
        onDismissComplete = { bookingToComplete = null },
        onDismissEdit = { bookingToEdit = null },
        onDismissDelete = { bookingToDelete = null },
        onDismissExport = { showExportCategoryDialog = false }
    )

    bookingToViewQr?.let { booking ->
        BookingQrTicketDialog(
            booking = booking,
            schoolName = schoolName,
            numberingQrPolicy = numberingQrPolicy,
            reportSignatory = reportSignatory,
            onDismiss = { bookingToViewQr = null },
            onPrinted = { pages, uniqueBookingCode ->
                bookingToViewQr = null
                coroutineScope.launch {
                    auditRepository.logActivity(
                        actorId = userProfile?.id.orEmpty(),
                        actorName = userProfile?.name ?: "Pengelola Lab",
                        actorRole = userProfile?.role ?: "staf_lab",
                        action = "PRINT_BOOKING_QR",
                        entityType = "BOOKING",
                        entityId = booking.id.ifBlank { uniqueBookingCode },
                        labId = booking.labId,
                        details = "Mencetak tiket QR peminjaman lab $uniqueBookingCode ($pages halaman A4)"
                    )
                }
                Toast.makeText(
                    context,
                    SimlabStrings.pick(
                        lang,
                        "Menyiapkan cetak tiket QR $uniqueBookingCode ($pages halaman A4)...",
                        "Preparing print for QR ticket $uniqueBookingCode ($pages A4 pages)..."
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    if (showKbmExclusionDialog && kbmExclusionRepository != null) {
        KbmExclusionManagementDialog(
            userProfile = userProfile,
            scopedLabs = scopedLabs,
            majors = schoolMajors,
            exclusions = allKbmExclusions,
            kbmExclusionRepository = kbmExclusionRepository,
            auditRepository = auditRepository,
            defaultDateIso = selectedDateIso,
            onDismiss = { showKbmExclusionDialog = false }
        )
    }

    if (showDatePicker) {
        MaterialCalendarDatePickerModal(
            initialIsoDate = selectedDateIso,
            policyOverride = operationalPolicy,
            kbmExclusionsOverride = allKbmExclusions,
            onDismiss = { showDatePicker = false },
            onDateSelected = { isoDate, _, _, _ ->
                selectedDateIso = isoDate
                showDatePicker = false
            }
        )
    }

    if (showSemesterHistoryDialog) {
        BookingSemesterHistoryDialog(
            userProfile = userProfile,
            labs = labs,
            selectedLabId = selectedLabId,
            allowedLabIds = allowedLabIds.orEmpty(),
            operationalHours = operationalHours,
            kbmExclusions = allKbmExclusions,
            bookingRepository = bookingRepository,
            operationalPolicy = operationalPolicy,
            onDismiss = { showSemesterHistoryDialog = false }
        )
    }

    if (showLabQrScanner) {
        val scopedAssets = remember(sharedAssets, userProfile, labs) {
            MultiMajorScopePolicy.filterScopedAssets(sharedAssets, userProfile, labs)
        }
        LabRoomQrScannerDialog(
            labs = scopedLabs,
            assets = scopedAssets,
            bookings = rawScopedBookings,
            bookingCodePrefix = numberingQrPolicy.bookingCodePrefix,
            onDismiss = { showLabQrScanner = false },
            onBookingFound = { booking, _ ->
                showLabQrScanner = false
                bookingToViewQr = booking
            },
            onAssetUnitFound = { matchedLab, matchedAsset, parsed, _ ->
                if (!matchedLab.isActive) {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Ruang Lab ${matchedLab.code} (${matchedLab.name}) sedang nonaktif.",
                            "Lab Room ${matchedLab.code} (${matchedLab.name}) is currently inactive."
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    showLabQrScanner = false
                    pendingScannedLabCode = matchedLab.code
                    val unitPart = if (parsed.unitIndex != null && parsed.totalUnits != null) {
                        val label = parsed.unitLabel?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        " • Unit ${parsed.unitIndex}/${parsed.totalUnits}$label"
                    } else ""
                    pendingScannedPurpose = SimlabStrings.pick(
                        lang,
                        "Penggunaan ${matchedAsset.name} (${matchedAsset.code})$unitPart",
                        "Using ${matchedAsset.name} (${matchedAsset.code})$unitPart"
                    )
                    showCreateDialog = true
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "QR ${matchedAsset.code}$unitPart terpindai — membuka peminjaman lab ${matchedLab.code}",
                            "QR ${matchedAsset.code}$unitPart scanned — opening lab booking for ${matchedLab.code}"
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onLabFound = { matchedLab, matchedAsset, _ ->
                if (!matchedLab.isActive) {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Ruang Lab ${matchedLab.code} (${matchedLab.name}) sedang nonaktif.",
                            "Lab Room ${matchedLab.code} (${matchedLab.name}) is currently inactive."
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    showLabQrScanner = false
                    pendingScannedLabCode = matchedLab.code
                    pendingScannedPurpose = matchedAsset?.let {
                        SimlabStrings.pick(
                            lang,
                            "Penggunaan ${it.name} (${it.code})",
                            "Using ${it.name} (${it.code})"
                        )
                    }
                    showCreateDialog = true
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "QR Ruang Lab ${matchedLab.code} terpindai — membuka peminjaman lab",
                            "Lab Room ${matchedLab.code} QR scanned — opening lab booking"
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    if (showFocusTableDialog) {
        SimlabFocusTableDialog(
            title = "${localizedText("Mode Fokus", "Focus Mode")} • ${SimlabStrings.labBookings(lang)}",
            countLabel = "${filteredBookings.size} • $selectedDateFormatted",
            isWideMode = isFocusWideMode,
            onToggleWideMode = { isFocusWideMode = !isFocusWideMode },
            onDismiss = { showFocusTableDialog = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = localizedText("Cari peminjam atau keperluan...", "Search borrower or purpose..."),
            filterContent = {
                ConditionFilterChip(
                    localizedText("Semua ($totalCount)", "All ($totalCount)"),
                    isSelected = selectedStatusFilter == null,
                    onClick = { selectedStatusFilter = null }
                )
                ConditionFilterChip(
                    localizedText("Menunggu ($pendingCount)", "Pending ($pendingCount)"),
                    isSelected = selectedStatusFilter == BookingStatus.PENDING.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.PENDING.code) null else BookingStatus.PENDING.code }
                )
                ConditionFilterChip(
                    localizedText("Disetujui ($approvedCount)", "Approved ($approvedCount)"),
                    isSelected = selectedStatusFilter == BookingStatus.APPROVED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.APPROVED.code) null else BookingStatus.APPROVED.code }
                )
                ConditionFilterChip(
                    localizedText("Selesai ($completedCount)", "Completed ($completedCount)"),
                    isSelected = selectedStatusFilter == BookingStatus.COMPLETED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.COMPLETED.code) null else BookingStatus.COMPLETED.code }
                )
                ConditionFilterChip(
                    localizedText("Ditolak", "Rejected"),
                    isSelected = selectedStatusFilter == BookingStatus.REJECTED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.REJECTED.code) null else BookingStatus.REJECTED.code }
                )
                if (showMultiLabControls) {
                    ConditionFilterChip(
                        label = localizedText("Semua Lab", "All Labs"),
                        isSelected = selectedLocalLabFilter == null,
                        onClick = { selectedLocalLabFilter = null },
                        modifier = Modifier.testTag("chip_focus_booking_lab_all")
                    )
                    scopedLabs.forEach { lab ->
                        val isLabSelected = selectedLocalLabFilter.equals(lab.code, ignoreCase = true)
                        ConditionFilterChip(
                            label = lab.code.ifBlank { lab.name },
                            isSelected = isLabSelected,
                            onClick = {
                                selectedLocalLabFilter = if (isLabSelected) null else lab.code
                            },
                            modifier = Modifier.testTag("chip_focus_booking_lab_${lab.code.trim().lowercase()}")
                        )
                    }
                }
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = availableSortOptions,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_focus_sort_booking"
                )
            },
            isTableView = viewMode == BookingViewMode.TABLE,
            onViewModeChange = { isTable -> viewMode = if (isTable) BookingViewMode.TABLE else BookingViewMode.CARD }
        ) {
            if (filteredBookings.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.MeetingRoom,
                        title = localizedText("Tidak Ada Pengajuan", "No Bookings Found"),
                        subtitle = localizedText("Ubah filter atau kata kunci.", "Adjust filters or keywords.")
                    )
                }
            } else if (viewMode == BookingViewMode.TABLE) {
                BookingDataTable(
                    bookings = filteredBookings,
                    labs = labs,
                    userProfile = userProfile,
                    isWideMode = isFocusWideMode,
                    isFocusMode = true,
                    displayInfoByBookingId = displayInfoByBookingId,
                    modifier = Modifier.fillMaxSize(),
                    onViewDetail = { bookingToViewDetail = it },
                    onViewQr = { bookingToViewQr = it },
                    onEdit = { if (!isReadOnlyMaintenance) bookingToEdit = it },
                    onDelete = { if (!isReadOnlyMaintenance) bookingToDelete = it },
                    onApprove = { if (!isReadOnlyMaintenance) bookingToApprove = it },
                    onRejectPrompt = { if (!isReadOnlyMaintenance) bookingToReject = it },
                    onComplete = { if (!isReadOnlyMaintenance) bookingToComplete = it }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    val focusListState = rememberSimlabLookaheadLazyListState()
                    LazyColumn(state = focusListState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        simlabAdaptiveGridRows(
                            items = filteredBookings,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "focus_book",
                            keySelector = { it.id }
                        ) { booking, compact ->
                            BookingItemCard(
                                booking = booking,
                                labs = labs,
                                userProfile = userProfile,
                                isCompact = compact,
                                displayInfo = displayInfoByBookingId[booking.id],
                                onApprove = { if (!isReadOnlyMaintenance) bookingToApprove = booking },
                                onReject = { if (!isReadOnlyMaintenance) bookingToReject = booking },
                                onComplete = { if (!isReadOnlyMaintenance) bookingToComplete = booking },
                                onViewDetail = { bookingToViewDetail = booking },
                                onViewQr = { bookingToViewQr = booking },
                                onEdit = { if (!isReadOnlyMaintenance) bookingToEdit = booking },
                                onDelete = { if (!isReadOnlyMaintenance) bookingToDelete = booking }
                            )
                        }
                        item(key = "focus_book_bottom") { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookingDateSelectorBar(
    dateLabel: String,
    isToday: Boolean,
    policyStatus: LabBookingDayPolicyStatus,
    hiddenKbmCount: Int,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onPickDate: () -> Unit,
    onResetToday: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val hasPolicyNotice = policyStatus != LabBookingDayPolicyStatus.NORMAL

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onPrevDay,
                modifier = Modifier.testTag("btn_booking_prev_date")
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = localizedText("Hari sebelumnya", "Previous day")
                )
            }

            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onPickDate)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("btn_booking_pick_date"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (hasPolicyNotice) Icons.Default.EventBusy else Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = if (hasPolicyNotice) StatusAmberText else primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = dateLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    if (isToday || hiddenKbmCount > 0) {
                        val sub = when {
                            isToday && hiddenKbmCount > 0 -> localizedText(
                                "Hari Ini • $hiddenKbmCount KBM disembunyikan",
                                "Today • $hiddenKbmCount KBM hidden"
                            )
                            isToday -> localizedText("Hari Ini", "Today")
                            else -> localizedText(
                                "$hiddenKbmCount KBM disembunyikan",
                                "$hiddenKbmCount KBM hidden"
                            )
                        }
                        Text(
                            text = sub,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (hiddenKbmCount > 0) StatusAmberText else primary,
                            maxLines = 1
                        )
                    }
                }
            }

            if (!isToday) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = primary.copy(alpha = 0.12f),
                    onClick = onResetToday,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_booking_today")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = localizedText("Hari Ini", "Today"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary
                        )
                    }
                }
            }

            IconButton(
                onClick = onNextDay,
                modifier = Modifier.testTag("btn_booking_next_date")
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = localizedText("Hari berikutnya", "Next day")
                )
            }
        }
    }
}

@Composable
private fun BookingDayPolicyNoticeBanner(
    reason: String,
    hiddenKbmCount: Int
) {
    val lang = LocalAppLanguage.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StatusAmberBg)
            .border(1.dp, StatusAmberText.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("banner_booking_day_policy"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.EventBusy,
            contentDescription = null,
            tint = StatusAmberText,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = reason,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = StatusAmberText,
                maxLines = 2
            )
            Text(
                text = if (hiddenKbmCount > 0) {
                    localizedText(
                        "$hiddenKbmCount jadwal KBM tetap disembunyikan; peminjaman reguler tetap ditampilkan.",
                        "$hiddenKbmCount fixed KBM class(es) hidden; regular bookings remain visible."
                    )
                } else {
                    localizedText(
                        "Jadwal KBM tetap tidak aktif pada tanggal ini; peminjaman reguler tetap ditampilkan.",
                        "Fixed KBM classes are inactive on this date; regular bookings remain visible."
                    )
                },
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}
