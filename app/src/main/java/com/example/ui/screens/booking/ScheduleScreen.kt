package com.example.ui.screens.booking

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemAppState
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.HistoryDeduplicator
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.domain.shared.SchoolCalendarResolver
import com.example.ui.components.booking.ActiveKbmExclusionBanner
import com.example.ui.components.booking.CalendarSpecialDayBanner
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.booking.EmptyScheduleBox
import com.example.ui.components.booking.ScheduleCategoryFilter
import com.example.ui.components.booking.ScheduleDailyStripBar
import com.example.ui.components.booking.ScheduleDialogHost
import com.example.ui.components.booking.ScheduleModeSwitcher
import com.example.ui.components.booking.ScheduleMonthlyCalendarCard
import com.example.ui.components.booking.ScheduleViewMode
import com.example.ui.components.booking.ScheduleWeeklyNavigatorBar
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSpeedDialAction
import com.example.ui.components.shared.SimlabSpeedDialFabColumn
import com.example.ui.components.shared.SimlabSpeedDialScrim
import com.example.ui.components.booking.canManageKbmExclusions
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.booking.renderAdaptiveKbmRows
import com.example.ui.components.booking.renderAdaptiveSpecialActivityRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.effectiveMajorLabelFor
import com.example.ui.theme.formatDateForLanguage
import com.example.ui.theme.formatShortDateForLanguage
import com.example.ui.theme.localizeDayName
import com.example.ui.theme.localizedText
import com.example.util.DayScheduleResolution
import com.example.util.RecordSortOrder
import com.example.util.ScheduleTimeUtils
import kotlinx.coroutines.flow.emptyFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun ScheduleScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    bookingRepository: BookingRepository,
    systemConfigRepository: SystemConfigRepository,
    auditRepository: AuditRepository,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolSubjects: List<SchoolSubject> = emptyList(),
    sharedBookings: List<LabBooking>? = null,
    sharedOperationalHours: SchoolOperationalHours? = null,
    isReadOnlyMaintenance: Boolean = false,
    kbmExclusionRepository: KbmExclusionRepository? = null,
    sharedKbmExclusions: List<KbmExclusion>? = null,
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    onOpenOperationalPolicy: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val isPermanentCreator = userProfile?.isPermanentCreatorWeb == true && userProfile.banned != true
    val canManageTanpaKbm = canManageKbmExclusions(userProfile) && !isReadOnlyMaintenance && kbmExclusionRepository != null

    val scopedLabs = remember(labs, userProfile) { MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs) }
    val adminLabs = remember(scopedLabs, userProfile) {
        scopedLabs.filter { com.example.domain.shared.AccessPolicy.canOperateLab(userProfile, it) }
    }
    val allowedLabIds = remember(userProfile, labs) { MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs) }
    val showAllScopedChip = isPermanentCreator || scopedLabs.size > 1

    var activeLabFilter by remember(selectedLabId) { mutableStateOf(selectedLabId) }
    LaunchedEffect(userProfile, scopedLabs, selectedLabId) {
        val allowedCodes = scopedLabs.map { it.code }
        if (!isPermanentCreator && allowedCodes.isNotEmpty()) {
            if (activeLabFilter != "ALL" && activeLabFilter !in allowedCodes) {
                activeLabFilter = if (selectedLabId in allowedCodes) selectedLabId else if (showAllScopedChip) "ALL" else allowedCodes.first()
            }
        } else if (!isPermanentCreator && allowedCodes.isEmpty()) {
            activeLabFilter = "__NO_LAB__"
        }
    }

    val todayIso = remember { ScheduleTimeUtils.todayIsoDate() }
    val todayYearMonth = remember(todayIso) { ScheduleTimeUtils.yearMonthFromIsoDate(todayIso) }

    var viewMode by remember { mutableStateOf(ScheduleViewMode.DAILY) }
    var categoryFilter by remember { mutableStateOf(ScheduleCategoryFilter.ALL) }
    var selectedDayOffset by remember { mutableIntStateOf(0) }
    var customIsoDate by remember { mutableStateOf<String?>(null) }
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var weekOffset by remember { mutableIntStateOf(0) }
    var selectedWeekDayFilter by remember { mutableStateOf("ALL") }
    var currentMonthYear by remember { mutableStateOf(todayYearMonth) }
    var monthlySelectedIso by remember { mutableStateOf(todayIso) }

    var showOperationalDialog by remember { mutableStateOf(false) }
    var showKbmExclusionDialog by remember { mutableStateOf(false) }
    var selectedBookingForDetail by remember { mutableStateOf<LabBooking?>(null) }
    var showAddScheduleDialog by remember { mutableStateOf(false) }
    var bookingToEdit by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToSwapClass by remember { mutableStateOf<LabBooking?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var bookingToDelete by remember { mutableStateOf<LabBooking?>(null) }
    var isQuickMenuOpen by remember { mutableStateOf(false) }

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
    val kbmExclusionFlow = remember(sharedKbmExclusions == null, kbmExclusionRepository, allowedLabIds, allowedMajorIds) {
        if (sharedKbmExclusions != null || kbmExclusionRepository == null) emptyFlow()
        else kbmExclusionRepository.observeExclusions(
            labIdFilter = "ALL",
            allowedLabIds = allowedLabIds,
            allowedMajorIds = allowedMajorIds
        )
    }
    val observedKbmExclusions by kbmExclusionFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allKbmExclusions = sharedKbmExclusions ?: observedKbmExclusions
    val activeExclusions = remember(allKbmExclusions, allowedLabIds, allowedMajorIds, isPermanentCreator) {
        allKbmExclusions.filter { ex ->
            ex.isActive && when (ex.resolvedScopeType()) {
                KbmExclusion.SCOPE_SCHOOL -> true
                KbmExclusion.SCOPE_MAJOR -> isPermanentCreator || allowedMajorIds == null || ex.majorId.trim().uppercase() in allowedMajorIds
                else -> isPermanentCreator || allowedLabIds == null || allowedLabIds.isEmpty() || ex.isAllLabs() || allowedLabIds.any { it.equals(ex.labId, ignoreCase = true) }
            }
        }
    }

    val appStateFlow = remember(sharedOperationalHours == null, systemConfigRepository) {
        if (sharedOperationalHours != null) emptyFlow() else systemConfigRepository.observeAppState()
    }
    val appState by appStateFlow.collectAsStateWithLifecycle(initialValue = SystemAppState())
    val operationalHours = sharedOperationalHours ?: appState.operationalHours

    val bookingsFallbackFlow = remember(sharedBookings == null, activeLabFilter, allowedLabIds, bookingRepository) {
        if (sharedBookings != null) emptyFlow() else bookingRepository.observeAllBookings(activeLabFilter, allowedLabIds)
    }
    val observedBookings by bookingsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allBookings = remember(sharedBookings, observedBookings, activeLabFilter, userProfile, labs) {
        val raw = if (sharedBookings != null) {
            when {
                activeLabFilter == "__NO_LAB__" -> emptyList()
                activeLabFilter.isBlank() || activeLabFilter == "ALL" -> sharedBookings
                else -> sharedBookings.filter { b ->
                    b.labId.equals(activeLabFilter, ignoreCase = true) ||
                        b.labId.equals("ALL", ignoreCase = true) ||
                        b.applyToAllLabs
                }
            }
        } else observedBookings
        val dedup = HistoryDeduplicator.deduplicateAndSortBookings(raw, RecordSortOrder.NEWEST)
        MultiMajorScopePolicy.filterScopedBookings(dedup, userProfile, labs)
    }

    val calendarDaysList = remember(lang) {
        val dateDisplayFormat = SimpleDateFormat("dd MMM", if (lang == com.example.data.repository.shared.AppLanguage.ENGLISH) Locale.ENGLISH else Locale.forLanguageTag("id-ID"))
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        (0..6).map { i ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, i) }
            Triple(ScheduleTimeUtils.indonesianDayName(cal.get(Calendar.DAY_OF_WEEK)), dateDisplayFormat.format(cal.time), isoFormat.format(cal.time))
        }
    }

    val selectedDayInfo = calendarDaysList.getOrNull(selectedDayOffset)
    val dailySelectedIso = customIsoDate ?: (selectedDayInfo?.third ?: todayIso)
    val dailySelectedDayName = remember(dailySelectedIso) { ScheduleTimeUtils.dayNameFromIsoDate(dailySelectedIso).ifBlank { "Senin" } }
    val dailySelectedDateDisplay = remember(customIsoDate, selectedDayInfo, lang) {
        if (customIsoDate != null) formatDateForLanguage(customIsoDate!!, lang) else (selectedDayInfo?.second ?: todayIso)
    }
    val activeLabObj = remember(labs, activeLabFilter) {
        labs.firstOrNull { it.code.equals(activeLabFilter, ignoreCase = true) }
    }
    val dailyCalendarDay = remember(dailySelectedIso, operationalPolicy, activeExclusions, activeLabFilter, activeLabObj) {
        SchoolCalendarResolver.resolveDay(
            isoDate = dailySelectedIso,
            policy = operationalPolicy,
            kbmExclusions = activeExclusions,
            labId = activeLabFilter,
            majorId = activeLabObj?.effectiveMajorId(),
            majorCode = activeLabObj?.effectiveMajorCode()
        )
    }
    val dailyResolution = remember(dailySelectedIso, dailySelectedDayName, activeLabFilter, operationalHours, allBookings, activeExclusions, operationalPolicy) {
        ScheduleTimeUtils.resolveEffectiveDaySchedule(dailySelectedIso, dailySelectedDayName, activeLabFilter, operationalHours, allBookings, activeExclusions, operationalPolicy)
    }

    val weekDays = remember(weekOffset) { ScheduleTimeUtils.weekDatesFromOffset(weekOffset) }
    val displayedWeekDays = remember(weekDays, selectedWeekDayFilter) {
        if (selectedWeekDayFilter == "ALL") weekDays else weekDays.filter { it.dayName.equals(selectedWeekDayFilter, ignoreCase = true) }
    }
    val weekResolutions = remember(displayedWeekDays, activeLabFilter, operationalHours, allBookings, activeExclusions, operationalPolicy) {
        displayedWeekDays.associate { dayMeta ->
            dayMeta.isoDate to ScheduleTimeUtils.resolveEffectiveDaySchedule(dayMeta.isoDate, dayMeta.dayName, activeLabFilter, operationalHours, allBookings, activeExclusions, operationalPolicy)
        }
    }

    val monthlySelectedDayName = remember(monthlySelectedIso) { ScheduleTimeUtils.dayNameFromIsoDate(monthlySelectedIso).ifBlank { "Senin" } }
    val monthlyCalendarDay = remember(monthlySelectedIso, operationalPolicy, activeExclusions, activeLabFilter, activeLabObj) {
        SchoolCalendarResolver.resolveDay(
            isoDate = monthlySelectedIso,
            policy = operationalPolicy,
            kbmExclusions = activeExclusions,
            labId = activeLabFilter,
            majorId = activeLabObj?.effectiveMajorId(),
            majorCode = activeLabObj?.effectiveMajorCode()
        )
    }
    val monthlyResolution = remember(monthlySelectedIso, monthlySelectedDayName, activeLabFilter, operationalHours, allBookings, activeExclusions, operationalPolicy) {
        ScheduleTimeUtils.resolveEffectiveDaySchedule(monthlySelectedIso, monthlySelectedDayName, activeLabFilter, operationalHours, allBookings, activeExclusions, operationalPolicy)
    }
    val activeIsoForCreate = when (viewMode) {
        ScheduleViewMode.DAILY -> dailySelectedIso
        ScheduleViewMode.WEEKLY -> displayedWeekDays.firstOrNull()?.isoDate ?: todayIso
        ScheduleViewMode.MONTHLY -> monthlySelectedIso
    }

    val labBookingCounts = remember(allBookings, scopedLabs) {
        scopedLabs.associate { lab ->
            lab.code to allBookings.count { it.labId == lab.code || it.labId == "ALL" || it.applyToAllLabs }
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val canCreateSchedule = scopedLabs.isNotEmpty() && userProfile?.banned != true && !isReadOnlyMaintenance
    val canConfigureHours = isPermanentCreator && !isReadOnlyMaintenance
    val speedDialActions = buildList {
        add(
            SimlabSpeedDialAction(
                label = localizedText("Ekspor Excel", "Export Excel"),
                icon = Icons.Default.FileDownload,
                accentColor = Color(0xFF10B981),
                testTag = "btn_export_schedule_excel",
                onClick = { showExportCategoryDialog = true }
            )
        )
        if (canConfigureHours) {
            add(
                SimlabSpeedDialAction(
                    label = localizedText("Atur Jam", "Operating Hours"),
                    icon = Icons.Default.Tune,
                    accentColor = primary,
                    testTag = "btn_edit_school_hours",
                    onClick = { showOperationalDialog = true }
                )
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            SimlabSpeedDialFabColumn(
                actions = speedDialActions,
                expanded = isQuickMenuOpen,
                onExpandedChange = { isQuickMenuOpen = it },
                toggleTestTag = "fab_speed_dial_schedule",
                mainFab = if (canCreateSchedule) {
                    {
                        FloatingActionButton(
                            onClick = {
                                isQuickMenuOpen = false
                                showAddScheduleDialog = true
                            },
                            containerColor = primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("fab_add_schedule")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = localizedText("Tambah Jadwal Lab", "Add Lab Schedule")
                            )
                        }
                    }
                } else null
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                SimlabPageHeader(
                    title = localizedText("Jadwal & KBM Ruang Lab", "Lab Room Schedule & Classes"),
                    leadingIcon = Icons.Default.CalendarMonth
                )

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(primary.copy(alpha = 0.08f))
                        .border(1.dp, primary.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.AccessTime, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                        Column {
                            Text(
                                localizedText(
                                    "Operasional: ${operationalHours.startTime}–${operationalHours.endTime} WIB",
                                    "Operating Hours: ${operationalHours.startTime}–${operationalHours.endTime} WIB"
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = primary
                            )
                            Text(
                                operationalHours.workDays.joinToString(", ") { localizeDayName(it, lang) },
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth().clipToBounds().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (showAllScopedChip) {
                        val allLabel = if (isPermanentCreator) SimlabStrings.allLabRooms(lang) else "${SimlabStrings.allLabRooms(lang)} (${userProfile?.effectiveMajorLabelFor(lang).orEmpty()})"
                        ConditionFilterChip(label = allLabel, count = allBookings.size, isSelected = activeLabFilter == "ALL" || activeLabFilter.isBlank(), onClick = { activeLabFilter = "ALL" })
                    }
                    scopedLabs.forEach { lab ->
                        val labCount = labBookingCounts[lab.code] ?: 0
                        ConditionFilterChip(label = lab.name, count = labCount, isSelected = activeLabFilter == lab.code, onClick = { activeLabFilter = lab.code })
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                ScheduleModeSwitcher(selectedMode = viewMode, onSelectMode = { viewMode = it })
                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth().clipToBounds().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScheduleCategoryFilter.entries.forEach { cat ->
                        ConditionFilterChip(label = cat.labelFor(lang), isSelected = categoryFilter == cat, onClick = { categoryFilter = cat })
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                AnimatedContent(
                    targetState = viewMode,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                    label = "schedule_mode_transition"
                ) { mode ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        when (mode) {
                            ScheduleViewMode.DAILY -> {
                                ScheduleDailyStripBar(
                                    calendarDaysList = calendarDaysList, selectedDayOffset = selectedDayOffset, customIsoDate = customIsoDate,
                                    activeLabFilter = activeLabFilter, operationalHours = operationalHours, allBookings = allBookings,
                                    kbmExclusions = activeExclusions,
                                    operationalPolicy = operationalPolicy,
                                    onSelectOffset = { customIsoDate = null; selectedDayOffset = it }, onOpenDatePicker = { showDatePickerDialog = true }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            ScheduleViewMode.WEEKLY -> {
                                ScheduleWeeklyNavigatorBar(
                                    weekDays = weekDays, weekOffset = weekOffset, selectedWeekDayFilter = selectedWeekDayFilter,
                                    activeLabFilter = activeLabFilter, operationalHours = operationalHours, allBookings = allBookings,
                                    kbmExclusions = activeExclusions,
                                    operationalPolicy = operationalPolicy,
                                    onPrevWeek = { weekOffset -= 1 }, onNextWeek = { weekOffset += 1 }, onResetThisWeek = { weekOffset = 0 },
                                    onSelectDayFilter = { selectedWeekDayFilter = it }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            ScheduleViewMode.MONTHLY -> Unit
                        }

                        val activeLabObj = remember(activeLabFilter, labs) {
                            labs.firstOrNull { it.code.equals(activeLabFilter, ignoreCase = true) }
                        }
                        val focusedExclusions = remember(mode, activeExclusions, dailySelectedIso, weekDays, monthlySelectedIso, activeLabFilter, activeLabObj) {
                            activeExclusions.filter { ex ->
                                val labMatches = activeLabFilter == "ALL" || activeLabFilter.isBlank() || ex.appliesToLab(
                                    targetLabId = activeLabFilter,
                                    targetMajorId = activeLabObj?.effectiveMajorId(),
                                    targetMajorCode = activeLabObj?.effectiveMajorCode()
                                )
                                val dateMatches = when (mode) {
                                    ScheduleViewMode.DAILY -> ex.coversDate(dailySelectedIso)
                                    ScheduleViewMode.WEEKLY -> weekDays.any { ex.coversDate(it.isoDate) }
                                    ScheduleViewMode.MONTHLY -> ex.coversDate(monthlySelectedIso)
                                }
                                labMatches && dateMatches
                            }
                        }
                        if (focusedExclusions.isNotEmpty()) {
                            ActiveKbmExclusionBanner(
                                exclusions = focusedExclusions,
                                onManageClick = if (canManageTanpaKbm) (onOpenOperationalPolicy ?: { showKbmExclusionDialog = true }) else null,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            val isCompact = maxWidth < 380.dp
                            val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 310.dp, maxColumns = 2)

                            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                when (mode) {
                                    ScheduleViewMode.DAILY -> {
                                        val visibleSpecial = if (categoryFilter == ScheduleCategoryFilter.KBM_ONLY) emptyList() else dailyResolution.specialActivities
                                        val visibleKbm = if (categoryFilter == ScheduleCategoryFilter.ACTIVITY_ONLY) {
                                            emptyList()
                                        } else {
                                            dailyResolution.effectiveKbmEntries.filterNot { entry ->
                                                val labMeta = labs.firstOrNull { it.code.equals(entry.masterBooking.labId, ignoreCase = true) }
                                                SchoolCalendarResolver.resolveDay(
                                                    isoDate = dailySelectedIso,
                                                    policy = operationalPolicy,
                                                    kbmExclusions = activeExclusions,
                                                    labId = entry.masterBooking.labId,
                                                    majorId = entry.masterBooking.majorId.ifBlank { labMeta?.effectiveMajorId() },
                                                    majorCode = entry.masterBooking.majorCode.ifBlank { labMeta?.effectiveMajorCode() }
                                                ).suppressesRegularKbm
                                            }
                                        }
                                        val activeCount = visibleSpecial.size + visibleKbm.count { !it.isCompletelyReplaced }

                                        item(key = "daily_hdr") {
                                            Text("${localizeDayName(dailySelectedDayName, lang)}, $dailySelectedDateDisplay • ${localizedText("$activeCount sesi", "$activeCount sessions")}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                        if (dailyCalendarDay.hasSpecialEvents || dailyCalendarDay.blocksOperations) {
                                            item(key = "daily_special_banner") {
                                                CalendarSpecialDayBanner(resolvedDay = dailyCalendarDay)
                                            }
                                        }
                                        if (visibleSpecial.isNotEmpty()) {
                                            item(key = "daily_sp_hdr") { Text("${localizedText("Kegiatan & Peminjaman Lab", "Activities & Lab Bookings")} (${visibleSpecial.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706)) }
                                            renderAdaptiveSpecialActivityRows("daily", visibleSpecial, columns, isCompact, dailySelectedIso, operationalHours, labs, userProfile,
                                                { selectedBookingForDetail = it }, { if (!isReadOnlyMaintenance) bookingToEdit = it }, { if (!isReadOnlyMaintenance) bookingToSwapClass = it }, { if (!isReadOnlyMaintenance) bookingToDelete = it })
                                        }
                                        if (visibleKbm.isNotEmpty()) {
                                            item(key = "daily_kbm_hdr") { Text("${localizedText("KBM Mingguan", "Weekly Classes")} (${visibleKbm.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primary) }
                                            renderAdaptiveKbmRows("daily", visibleKbm, columns, isCompact, labs, userProfile,
                                                { selectedBookingForDetail = it }, { if (!isReadOnlyMaintenance) bookingToEdit = it }, { if (!isReadOnlyMaintenance) bookingToSwapClass = it }, { if (!isReadOnlyMaintenance) bookingToDelete = it })
                                        }
                                        if (visibleSpecial.isEmpty() && visibleKbm.isEmpty()) {
                                            item(key = "daily_empty") { EmptyScheduleBox(localizedText("Tidak ada jadwal pada $dailySelectedDateDisplay.", "No schedule on $dailySelectedDateDisplay.")) }
                                        }
                                    }

                                    ScheduleViewMode.WEEKLY -> {
                                        var anyWeekItem = false
                                        displayedWeekDays.forEach { dayMeta ->
                                            val res = weekResolutions[dayMeta.isoDate] ?: DayScheduleResolution(emptyList(), emptyList())
                                            val visibleSpecial = if (categoryFilter == ScheduleCategoryFilter.KBM_ONLY) emptyList() else res.specialActivities
                                            val dayCal = SchoolCalendarResolver.resolveDay(
                                                isoDate = dayMeta.isoDate,
                                                policy = operationalPolicy,
                                                kbmExclusions = activeExclusions,
                                                labId = activeLabFilter,
                                                majorId = activeLabObj?.effectiveMajorId(),
                                                majorCode = activeLabObj?.effectiveMajorCode()
                                            )
                                            val visibleKbm = if (categoryFilter == ScheduleCategoryFilter.ACTIVITY_ONLY) {
                                                emptyList()
                                            } else {
                                                res.effectiveKbmEntries.filterNot { entry ->
                                                    val labMeta = labs.firstOrNull { it.code.equals(entry.masterBooking.labId, ignoreCase = true) }
                                                    SchoolCalendarResolver.resolveDay(
                                                        isoDate = dayMeta.isoDate,
                                                        policy = operationalPolicy,
                                                        kbmExclusions = activeExclusions,
                                                        labId = entry.masterBooking.labId,
                                                        majorId = entry.masterBooking.majorId.ifBlank { labMeta?.effectiveMajorId() },
                                                        majorCode = entry.masterBooking.majorCode.ifBlank { labMeta?.effectiveMajorCode() }
                                                    ).suppressesRegularKbm
                                                }
                                            }
                                            val hasDayContent = visibleSpecial.isNotEmpty() || visibleKbm.isNotEmpty()
                                            if (hasDayContent || dayCal.hasSpecialEvents || dayCal.blocksOperations || selectedWeekDayFilter != "ALL") {
                                                anyWeekItem = anyWeekItem || hasDayContent || dayCal.hasSpecialEvents || dayCal.blocksOperations
                                                item(key = "wk_hdr_${dayMeta.isoDate}") {
                                                    val dateFmt = formatShortDateForLanguage(dayMeta.isoDate, lang)
                                                    val count = visibleSpecial.size + visibleKbm.count { !it.isCompletelyReplaced }
                                                    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                        Text("${localizeDayName(dayMeta.dayName, lang)}, $dateFmt", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (dayMeta.isoDate == todayIso) primary else MaterialTheme.colorScheme.onSurface)
                                                        Text(localizedText("$count sesi", "$count sessions"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = primary)
                                                    }
                                                }
                                                if (dayCal.hasSpecialEvents || dayCal.blocksOperations) {
                                                    item(key = "wk_special_${dayMeta.isoDate}") {
                                                        CalendarSpecialDayBanner(resolvedDay = dayCal)
                                                    }
                                                }
                                                if (!hasDayContent) {
                                                    item(key = "wk_empty_${dayMeta.isoDate}") { EmptyScheduleBox(localizedText("Tidak ada jadwal.", "No schedule.")) }
                                                } else {
                                                    renderAdaptiveSpecialActivityRows("wk_${dayMeta.isoDate}", visibleSpecial, columns, isCompact, dayMeta.isoDate, operationalHours, labs, userProfile,
                                                        { selectedBookingForDetail = it }, { if (!isReadOnlyMaintenance) bookingToEdit = it }, { if (!isReadOnlyMaintenance) bookingToSwapClass = it }, { if (!isReadOnlyMaintenance) bookingToDelete = it })
                                                    renderAdaptiveKbmRows("wk_${dayMeta.isoDate}", visibleKbm, columns, isCompact, labs, userProfile,
                                                        { selectedBookingForDetail = it }, { if (!isReadOnlyMaintenance) bookingToEdit = it }, { if (!isReadOnlyMaintenance) bookingToSwapClass = it }, { if (!isReadOnlyMaintenance) bookingToDelete = it })
                                                }
                                            }
                                        }
                                        if (!anyWeekItem && selectedWeekDayFilter == "ALL") {
                                            item(key = "wk_empty_all") { EmptyScheduleBox(localizedText("Tidak ada jadwal pada minggu ini.", "No schedule this week.")) }
                                        }
                                    }

                                    ScheduleViewMode.MONTHLY -> {
                                        item(key = "monthly_grid") {
                                            ScheduleMonthlyCalendarCard(
                                                year = currentMonthYear.first, monthZeroBased = currentMonthYear.second, selectedIsoDate = monthlySelectedIso,
                                                todayIsoDate = todayIso, activeLabFilter = activeLabFilter, operationalHours = operationalHours, allBookings = allBookings,
                                                kbmExclusions = activeExclusions,
                                                labs = labs,
                                                operationalPolicy = operationalPolicy,
                                                onPrevMonth = {
                                                    val shifted = ScheduleTimeUtils.shiftMonth(currentMonthYear.first, currentMonthYear.second, -1)
                                                    currentMonthYear = com.example.domain.shared.SchoolCalendarYearBounds.clampYearMonth(shifted.first, shifted.second)
                                                },
                                                onNextMonth = {
                                                    val shifted = ScheduleTimeUtils.shiftMonth(currentMonthYear.first, currentMonthYear.second, 1)
                                                    currentMonthYear = com.example.domain.shared.SchoolCalendarYearBounds.clampYearMonth(shifted.first, shifted.second)
                                                },
                                                onJumpToday = { currentMonthYear = todayYearMonth; monthlySelectedIso = todayIso },
                                                onSelectDate = { monthlySelectedIso = it }
                                            )
                                        }
                                        val visibleSpecial = if (categoryFilter == ScheduleCategoryFilter.KBM_ONLY) emptyList() else monthlyResolution.specialActivities
                                        val visibleKbm = if (categoryFilter == ScheduleCategoryFilter.ACTIVITY_ONLY) {
                                            emptyList()
                                        } else {
                                            monthlyResolution.effectiveKbmEntries.filterNot { entry ->
                                                val labMeta = labs.firstOrNull { it.code.equals(entry.masterBooking.labId, ignoreCase = true) }
                                                SchoolCalendarResolver.resolveDay(
                                                    isoDate = monthlySelectedIso,
                                                    policy = operationalPolicy,
                                                    kbmExclusions = activeExclusions,
                                                    labId = entry.masterBooking.labId,
                                                    majorId = entry.masterBooking.majorId.ifBlank { labMeta?.effectiveMajorId() },
                                                    majorCode = entry.masterBooking.majorCode.ifBlank { labMeta?.effectiveMajorCode() }
                                                ).suppressesRegularKbm
                                            }
                                        }
                                        val activeCount = visibleSpecial.size + visibleKbm.count { !it.isCompletelyReplaced }
                                        item(key = "monthly_agenda_hdr") {
                                            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${localizeDayName(monthlySelectedDayName, lang)}, ${formatDateForLanguage(monthlySelectedIso, lang)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                                    Text(localizedText("$activeCount sesi", "$activeCount sessions"), fontSize = 11.sp, color = primary, fontWeight = FontWeight.SemiBold)
                                                }
                                                Text(
                                                    text = localizedText("Buka Harian →", "Open Daily →"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primary,
                                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(primary.copy(alpha = 0.12f)).clickable { customIsoDate = monthlySelectedIso; viewMode = ScheduleViewMode.DAILY }.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                        if (monthlyCalendarDay.hasSpecialEvents || monthlyCalendarDay.blocksOperations) {
                                            item(key = "monthly_special_banner") {
                                                CalendarSpecialDayBanner(resolvedDay = monthlyCalendarDay)
                                            }
                                        }
                                        renderAdaptiveSpecialActivityRows("mo", visibleSpecial, columns, isCompact, monthlySelectedIso, operationalHours, labs, userProfile,
                                            { selectedBookingForDetail = it }, { if (!isReadOnlyMaintenance) bookingToEdit = it }, { if (!isReadOnlyMaintenance) bookingToSwapClass = it }, { if (!isReadOnlyMaintenance) bookingToDelete = it })
                                        renderAdaptiveKbmRows("mo", visibleKbm, columns, isCompact, labs, userProfile,
                                            { selectedBookingForDetail = it }, { if (!isReadOnlyMaintenance) bookingToEdit = it }, { if (!isReadOnlyMaintenance) bookingToSwapClass = it }, { if (!isReadOnlyMaintenance) bookingToDelete = it })
                                        if (visibleSpecial.isEmpty() && visibleKbm.isEmpty()) {
                                            item(key = "monthly_empty") { EmptyScheduleBox(localizedText("Tidak ada jadwal pada tanggal ini.", "No schedule on this date.")) }
                                        }
                                    }
                                }
                                item(key = "schedule_bottom_spacer") { Spacer(modifier = Modifier.height(104.dp)) }
                            }
                        }
                    }
                }
            }
            if (speedDialActions.isNotEmpty()) {
                SimlabSpeedDialScrim(
                    visible = isQuickMenuOpen,
                    onDismiss = { isQuickMenuOpen = false }
                )
            }
        }
    }

    ScheduleDialogHost(
        context = context,
        coroutineScope = coroutineScope,
        userProfile = userProfile,
        labs = labs,
        scopedLabs = scopedLabs,
        adminLabs = adminLabs,
        operationalHours = operationalHours,
        activeLabFilter = activeLabFilter,
        viewMode = viewMode,
        dailySelectedIso = dailySelectedIso,
        dailySelectedDayName = dailySelectedDayName,
        displayedWeekDays = displayedWeekDays,
        currentMonthYear = currentMonthYear,
        activeIsoForCreate = activeIsoForCreate,
        categoryFilter = categoryFilter,
        allBookings = allBookings,
        schoolPersonnel = schoolPersonnel,
        schoolClasses = schoolClasses,
        schoolSubjects = schoolSubjects,
        bookingRepository = bookingRepository,
        systemConfigRepository = systemConfigRepository,
        auditRepository = auditRepository,
        showDatePickerDialog = showDatePickerDialog,
        showOperationalDialog = showOperationalDialog,
        selectedBookingForDetail = selectedBookingForDetail,
        showAddScheduleDialog = showAddScheduleDialog,
        bookingToEdit = bookingToEdit,
        bookingToDelete = bookingToDelete,
        bookingToSwapClass = bookingToSwapClass,
        showExportCategoryDialog = showExportCategoryDialog,
        onDismissDatePicker = { showDatePickerDialog = false },
        onSelectCustomDate = { chosenIso ->
            customIsoDate = chosenIso
            showDatePickerDialog = false
        },
        onDismissOperationalDialog = { showOperationalDialog = false },
        onDismissDetail = { selectedBookingForDetail = null },
        onDismissAddDialog = { showAddScheduleDialog = false },
        onDismissEditDialog = { bookingToEdit = null },
        onDismissDeleteDialog = { bookingToDelete = null },
        onDismissSwapDialog = { bookingToSwapClass = null },
        onDismissExportDialog = { showExportCategoryDialog = false },
        kbmExclusions = allKbmExclusions,
        kbmExclusionRepository = kbmExclusionRepository,
        showKbmExclusionDialog = showKbmExclusionDialog,
        onDismissKbmExclusionDialog = { showKbmExclusionDialog = false },
        operationalPolicy = operationalPolicy
    )
}
