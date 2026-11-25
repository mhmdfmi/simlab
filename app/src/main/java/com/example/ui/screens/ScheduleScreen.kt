package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolPersonnel
import com.example.data.model.SchoolSubject
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.SchoolOperationalHours
import com.example.data.repository.SystemAppState
import com.example.data.repository.SystemConfigRepository
import com.example.domain.HistoryDeduplicator
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.EmptyScheduleBox
import com.example.ui.components.ScheduleCategoryFilter
import com.example.ui.components.ScheduleDailyStripBar
import com.example.ui.components.ScheduleDialogHost
import com.example.ui.components.ScheduleModeSwitcher
import com.example.ui.components.ScheduleMonthlyCalendarCard
import com.example.ui.components.ScheduleViewMode
import com.example.ui.components.ScheduleWeeklyNavigatorBar
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.renderAdaptiveKbmRows
import com.example.ui.components.renderAdaptiveSpecialActivityRows
import com.example.ui.theme.TealDark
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
    sharedOperationalHours: SchoolOperationalHours? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isPermanentCreator = userProfile?.isPermanentCreatorWeb == true && userProfile.banned != true

    val scopedLabs = remember(labs, userProfile) { MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs) }
    val adminLabs = remember(scopedLabs, userProfile) {
        scopedLabs.filter { MultiMajorScopePolicy.canUserApproveInLab(userProfile, it) }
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
    var selectedBookingForDetail by remember { mutableStateOf<LabBooking?>(null) }
    var showAddScheduleDialog by remember { mutableStateOf(false) }
    var bookingToEdit by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToSwapClass by remember { mutableStateOf<LabBooking?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var bookingToDelete by remember { mutableStateOf<LabBooking?>(null) }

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

    val calendarDaysList = remember {
        val dateDisplayFormat = SimpleDateFormat("dd MMM", Locale.forLanguageTag("id-ID"))
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        (0..6).map { i ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, i) }
            Triple(ScheduleTimeUtils.indonesianDayName(cal.get(Calendar.DAY_OF_WEEK)), dateDisplayFormat.format(cal.time), isoFormat.format(cal.time))
        }
    }

    val selectedDayInfo = calendarDaysList.getOrNull(selectedDayOffset)
    val dailySelectedIso = customIsoDate ?: (selectedDayInfo?.third ?: todayIso)
    val dailySelectedDayName = remember(dailySelectedIso) { ScheduleTimeUtils.dayNameFromIsoDate(dailySelectedIso).ifBlank { "Senin" } }
    val dailySelectedDateDisplay = remember(customIsoDate, selectedDayInfo) {
        if (customIsoDate != null) ScheduleTimeUtils.formatIndonesianDate(customIsoDate!!) else (selectedDayInfo?.second ?: todayIso)
    }
    val dailyResolution = remember(dailySelectedIso, dailySelectedDayName, activeLabFilter, operationalHours, allBookings) {
        ScheduleTimeUtils.resolveEffectiveDaySchedule(dailySelectedIso, dailySelectedDayName, activeLabFilter, operationalHours, allBookings)
    }

    val weekDays = remember(weekOffset) { ScheduleTimeUtils.weekDatesFromOffset(weekOffset) }
    val displayedWeekDays = remember(weekDays, selectedWeekDayFilter) {
        if (selectedWeekDayFilter == "ALL") weekDays else weekDays.filter { it.dayName.equals(selectedWeekDayFilter, ignoreCase = true) }
    }
    val weekResolutions = remember(displayedWeekDays, activeLabFilter, operationalHours, allBookings) {
        displayedWeekDays.associate { dayMeta ->
            dayMeta.isoDate to ScheduleTimeUtils.resolveEffectiveDaySchedule(dayMeta.isoDate, dayMeta.dayName, activeLabFilter, operationalHours, allBookings)
        }
    }

    val monthlySelectedDayName = remember(monthlySelectedIso) { ScheduleTimeUtils.dayNameFromIsoDate(monthlySelectedIso).ifBlank { "Senin" } }
    val monthlyResolution = remember(monthlySelectedIso, monthlySelectedDayName, activeLabFilter, operationalHours, allBookings) {
        ScheduleTimeUtils.resolveEffectiveDaySchedule(monthlySelectedIso, monthlySelectedDayName, activeLabFilter, operationalHours, allBookings)
    }
    val activeIsoForCreate = when (viewMode) {
        ScheduleViewMode.DAILY -> dailySelectedIso
        ScheduleViewMode.WEEKLY -> displayedWeekDays.firstOrNull()?.isoDate ?: todayIso
        ScheduleViewMode.MONTHLY -> monthlySelectedIso
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = TealDark, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Jadwal & KBM Lab", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Bulanan, Mingguan, Harian & KBM Tetap", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (scopedLabs.isNotEmpty() && userProfile?.banned != true) {
                    Button(
                        onClick = { showAddScheduleDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("btn_add_schedule")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tambah", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(onClick = { showExportCategoryDialog = true }, shape = RoundedCornerShape(10.dp), modifier = Modifier.testTag("btn_export_schedule_excel")) {
                    Icon(Icons.Default.FileDownload, contentDescription = "Ekspor Excel", tint = TealDark, modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x120F766E))
                .border(1.dp, TealDark.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                    Column {
                        Text("Jam Operasional: ${operationalHours.startTime} - ${operationalHours.endTime} WIB", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealDark)
                        Text(operationalHours.workDays.joinToString(", "), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (isPermanentCreator) {
                    OutlinedButton(onClick = { showOperationalDialog = true }, shape = RoundedCornerShape(8.dp), modifier = Modifier.heightIn(min = 36.dp).testTag("btn_edit_school_hours")) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = TealDark, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Atur", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TealDark)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showAllScopedChip) {
                val allLabel = if (isPermanentCreator) "Semua Lab" else "Semua Lab (${userProfile?.effectiveMajorLabel().orEmpty()})"
                ConditionFilterChip(label = allLabel, count = allBookings.size, isSelected = activeLabFilter == "ALL" || activeLabFilter.isBlank(), onClick = { activeLabFilter = "ALL" })
            }
            scopedLabs.forEach { lab ->
                val labCount = allBookings.count { it.labId == lab.code || it.labId == "ALL" || it.applyToAllLabs }
                ConditionFilterChip(label = lab.name, count = labCount, isSelected = activeLabFilter == lab.code, onClick = { activeLabFilter = lab.code })
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        ScheduleModeSwitcher(selectedMode = viewMode, onSelectMode = { viewMode = it })
        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ScheduleCategoryFilter.entries.forEach { cat ->
                ConditionFilterChip(label = cat.label, isSelected = categoryFilter == cat, onClick = { categoryFilter = cat })
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (viewMode) {
            ScheduleViewMode.DAILY -> {
                ScheduleDailyStripBar(
                    calendarDaysList = calendarDaysList, selectedDayOffset = selectedDayOffset, customIsoDate = customIsoDate,
                    activeLabFilter = activeLabFilter, operationalHours = operationalHours, allBookings = allBookings,
                    onSelectOffset = { customIsoDate = null; selectedDayOffset = it }, onOpenDatePicker = { showDatePickerDialog = true }
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
            ScheduleViewMode.WEEKLY -> {
                ScheduleWeeklyNavigatorBar(
                    weekDays = weekDays, weekOffset = weekOffset, selectedWeekDayFilter = selectedWeekDayFilter,
                    activeLabFilter = activeLabFilter, operationalHours = operationalHours, allBookings = allBookings,
                    onPrevWeek = { weekOffset -= 1 }, onNextWeek = { weekOffset += 1 }, onResetThisWeek = { weekOffset = 0 },
                    onSelectDayFilter = { selectedWeekDayFilter = it }
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
            ScheduleViewMode.MONTHLY -> Unit
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isCompact = maxWidth < 380.dp
            val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 310.dp, maxColumns = 2)

            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (viewMode) {
                    ScheduleViewMode.DAILY -> {
                        val visibleSpecial = if (categoryFilter == ScheduleCategoryFilter.KBM_ONLY) emptyList() else dailyResolution.specialActivities
                        val visibleKbm = if (categoryFilter == ScheduleCategoryFilter.ACTIVITY_ONLY) emptyList() else dailyResolution.effectiveKbmEntries
                        val activeCount = visibleSpecial.size + visibleKbm.count { !it.isCompletelyReplaced }

                        item {
                            Text("Jadwal Efektif: $dailySelectedDayName, $dailySelectedDateDisplay ($activeCount Sesi Aktif)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        if (visibleSpecial.isNotEmpty()) {
                            item { Text("Kegiatan Khusus / Peminjaman Lab (${visibleSpecial.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706)) }
                            renderAdaptiveSpecialActivityRows("daily", visibleSpecial, columns, isCompact, dailySelectedIso, operationalHours, labs, userProfile,
                                { selectedBookingForDetail = it }, { bookingToEdit = it }, { bookingToSwapClass = it }, { bookingToDelete = it })
                        }
                        if (visibleKbm.isNotEmpty()) {
                            item { Text("Jadwal KBM Tetap Mingguan (${visibleKbm.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealDark) }
                            renderAdaptiveKbmRows("daily", visibleKbm, columns, isCompact, labs, userProfile,
                                { selectedBookingForDetail = it }, { bookingToEdit = it }, { bookingToSwapClass = it }, { bookingToDelete = it })
                        }
                        if (visibleSpecial.isEmpty() && visibleKbm.isEmpty()) {
                            item { EmptyScheduleBox("Tidak ada jadwal pada tanggal $dailySelectedDateDisplay untuk filter ini.") }
                        }
                    }

                    ScheduleViewMode.WEEKLY -> {
                        var anyWeekItem = false
                        displayedWeekDays.forEach { dayMeta ->
                            val res = weekResolutions[dayMeta.isoDate] ?: DayScheduleResolution(emptyList(), emptyList())
                            val visibleSpecial = if (categoryFilter == ScheduleCategoryFilter.KBM_ONLY) emptyList() else res.specialActivities
                            val visibleKbm = if (categoryFilter == ScheduleCategoryFilter.ACTIVITY_ONLY) emptyList() else res.effectiveKbmEntries
                            val hasDayContent = visibleSpecial.isNotEmpty() || visibleKbm.isNotEmpty()
                            if (hasDayContent || selectedWeekDayFilter != "ALL") {
                                anyWeekItem = anyWeekItem || hasDayContent
                                item(key = "wk_hdr_${dayMeta.isoDate}") {
                                    val dateFmt = ScheduleTimeUtils.formatShortDateDdMmm(dayMeta.isoDate)
                                    val count = visibleSpecial.size + visibleKbm.count { !it.isCompletelyReplaced }
                                    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${dayMeta.dayName}, $dateFmt", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (dayMeta.isoDate == todayIso) TealDark else MaterialTheme.colorScheme.onSurface)
                                        Text("$count Sesi Aktif", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
                                    }
                                }
                                if (!hasDayContent) {
                                    item(key = "wk_empty_${dayMeta.isoDate}") { EmptyScheduleBox("Tidak ada jadwal pada ${dayMeta.dayName}, ${ScheduleTimeUtils.formatIndonesianDate(dayMeta.isoDate)}.") }
                                } else {
                                    renderAdaptiveSpecialActivityRows("wk_${dayMeta.isoDate}", visibleSpecial, columns, isCompact, dayMeta.isoDate, operationalHours, labs, userProfile,
                                        { selectedBookingForDetail = it }, { bookingToEdit = it }, { bookingToSwapClass = it }, { bookingToDelete = it })
                                    renderAdaptiveKbmRows("wk_${dayMeta.isoDate}", visibleKbm, columns, isCompact, labs, userProfile,
                                        { selectedBookingForDetail = it }, { bookingToEdit = it }, { bookingToSwapClass = it }, { bookingToDelete = it })
                                }
                            }
                        }
                        if (!anyWeekItem && selectedWeekDayFilter == "ALL") {
                            item { EmptyScheduleBox("Tidak ada jadwal KBM atau kegiatan pada minggu ini untuk filter yang dipilih.") }
                        }
                    }

                    ScheduleViewMode.MONTHLY -> {
                        item(key = "monthly_grid") {
                            ScheduleMonthlyCalendarCard(
                                year = currentMonthYear.first, monthZeroBased = currentMonthYear.second, selectedIsoDate = monthlySelectedIso,
                                todayIsoDate = todayIso, activeLabFilter = activeLabFilter, operationalHours = operationalHours, allBookings = allBookings,
                                onPrevMonth = { currentMonthYear = ScheduleTimeUtils.shiftMonth(currentMonthYear.first, currentMonthYear.second, -1) },
                                onNextMonth = { currentMonthYear = ScheduleTimeUtils.shiftMonth(currentMonthYear.first, currentMonthYear.second, 1) },
                                onJumpToday = { currentMonthYear = todayYearMonth; monthlySelectedIso = todayIso },
                                onSelectDate = { monthlySelectedIso = it }
                            )
                        }
                        val visibleSpecial = if (categoryFilter == ScheduleCategoryFilter.KBM_ONLY) emptyList() else monthlyResolution.specialActivities
                        val visibleKbm = if (categoryFilter == ScheduleCategoryFilter.ACTIVITY_ONLY) emptyList() else monthlyResolution.effectiveKbmEntries
                        val activeCount = visibleSpecial.size + visibleKbm.count { !it.isCompletelyReplaced }
                        item(key = "monthly_agenda_hdr") {
                            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Agenda: $monthlySelectedDayName, ${ScheduleTimeUtils.formatIndonesianDate(monthlySelectedIso)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Text("$activeCount Sesi Aktif", fontSize = 11.sp, color = TealDark, fontWeight = FontWeight.SemiBold)
                                }
                                Text(
                                    text = "Buka Harian →", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealDark,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(TealDark.copy(alpha = 0.12f)).clickable { customIsoDate = monthlySelectedIso; viewMode = ScheduleViewMode.DAILY }.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        renderAdaptiveSpecialActivityRows("mo", visibleSpecial, columns, isCompact, monthlySelectedIso, operationalHours, labs, userProfile,
                            { selectedBookingForDetail = it }, { bookingToEdit = it }, { bookingToSwapClass = it }, { bookingToDelete = it })
                        renderAdaptiveKbmRows("mo", visibleKbm, columns, isCompact, labs, userProfile,
                            { selectedBookingForDetail = it }, { bookingToEdit = it }, { bookingToSwapClass = it }, { bookingToDelete = it })
                        if (visibleSpecial.isEmpty() && visibleKbm.isEmpty()) {
                            item(key = "monthly_empty") { EmptyScheduleBox("Tidak ada jadwal KBM atau kegiatan pada ${ScheduleTimeUtils.formatIndonesianDate(monthlySelectedIso)}.") }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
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
        onDismissExportDialog = { showExportCategoryDialog = false }
    )
}
