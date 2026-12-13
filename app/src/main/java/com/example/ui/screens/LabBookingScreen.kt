package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import com.example.data.model.BookingStatus
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.DefaultListViewMode
import com.example.data.repository.SchoolOperationalHours
import com.example.data.repository.SystemAppState
import com.example.data.repository.SystemConfigRepository
import com.example.data.repository.SystemOperationalPolicy
import com.example.domain.HistoryDeduplicator
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.BookingDataTable
import com.example.ui.components.BookingItemCard
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.LabBookingDialogHost
import com.example.ui.components.LabRoomQrScannerDialog
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabFocusTableButton
import com.example.ui.components.SimlabFocusTableDialog
import com.example.ui.components.SimlabMiniStatItem
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabSortMenuChip
import com.example.ui.components.SimlabUniformStatGrid
import com.example.ui.components.SimlabViewModeToggle
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.OperationalSortOption
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils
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
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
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

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(OperationalSortOption.NEWEST) }
    var viewMode by remember(defaultViewMode) {
        mutableStateOf(
            if (defaultViewMode == DefaultListViewMode.CARDS) BookingViewMode.CARD else BookingViewMode.TABLE
        )
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showLabQrScanner by remember { mutableStateOf(false) }
    var pendingScannedLabCode by remember { mutableStateOf<String?>(null) }
    var pendingScannedPurpose by remember { mutableStateOf<String?>(null) }
    var bookingToViewDetail by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToApprove by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToReject by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToComplete by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToEdit by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToDelete by remember { mutableStateOf<LabBooking?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var showFocusTableDialog by remember { mutableStateOf(false) }
    var isFocusWideMode by remember { mutableStateOf(true) }

    val activeBookingsFlow = remember(sharedBookings == null, selectedLabId, allowedLabIds, bookingRepository) {
        if (sharedBookings != null) emptyFlow() else bookingRepository.observeActiveBookings(selectedLabId, allowedLabIds)
    }
    val archivedBookingsFlow = remember(sharedBookings == null, selectedLabId, allowedLabIds, bookingRepository) {
        if (sharedBookings != null) emptyFlow() else bookingRepository.observeArchivedBookings(selectedLabId, allowedLabIds)
    }

    val activeBookings by activeBookingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val archivedBookings by archivedBookingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val allBookings = remember(sharedBookings, activeBookings, archivedBookings, selectedLabId, userProfile, labs) {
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

    val filteredBookings = remember(allBookings, searchQuery, selectedStatusFilter, sortOption) {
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
        RecordSortUtils.sortBookings(base, sortOption)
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

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (scopedLabs.isNotEmpty() && userProfile?.banned != true && !isReadOnlyMaintenance) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_booking")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Catat Peminjaman Lab", "Record Lab Booking"))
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
            Spacer(modifier = Modifier.height(12.dp))

            SimlabPageHeader(
                title = SimlabStrings.labBookings(lang),
                leadingIcon = Icons.Default.MeetingRoom
            )

            Spacer(modifier = Modifier.height(12.dp))

            SimlabUniformStatGrid(stats = statItems)

            Spacer(modifier = Modifier.height(12.dp))

            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = localizedText("Cari peminjam atau keperluan...", "Search borrower or purpose...")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                    Box(modifier = Modifier.size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                    Text(
                        localizedText("${filteredBookings.size} Pengajuan", "${filteredBookings.size} Bookings"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
                    selectedOption = sortOption,
                    optionLabel = { it.labelFor(lang) },
                    onSelect = { sortOption = it },
                    testTag = "btn_sort_booking"
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x1810B981))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable { showExportCategoryDialog = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Share, contentDescription = SimlabStrings.exportExcel(lang), tint = Color(0xFF10B981), modifier = Modifier.size(14.dp))
                            Text(localizedText("Ekspor", "Export"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981), maxLines = 1)
                        }
                    }

                    if (scopedLabs.isNotEmpty() && userProfile?.banned != true && !isReadOnlyMaintenance) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .clickable { showLabQrScanner = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("btn_scan_qr_booking"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = localizedText("Pindai QR Lab", "Scan Lab QR"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                Text(localizedText("QR Lab", "Lab QR"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (allBookings.isNotEmpty()) {
                        SimlabFocusTableButton(
                            onClick = { showFocusTableDialog = true },
                            testTag = "btn_focus_booking_table"
                        )
                    }
                    SimlabViewModeToggle(
                        isTableMode = viewMode == BookingViewMode.TABLE,
                        onModeChange = { isTable -> viewMode = if (isTable) BookingViewMode.TABLE else BookingViewMode.CARD }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val contentState = when {
                filteredBookings.isEmpty() -> 0
                viewMode == BookingViewMode.TABLE -> 1
                else -> 2
            }

            AnimatedContent(
                targetState = contentState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "booking_view_mode"
            ) { state ->
                when (state) {
                    0 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        SimlabEmptyState(
                            icon = Icons.Default.MeetingRoom,
                            title = localizedText("Tidak Ada Peminjaman Lab", "No Lab Bookings"),
                            subtitle = localizedText("Ubah filter atau kata kunci pencarian.", "Adjust filters or search keywords.")
                        )
                    }
                    1 -> BookingDataTable(
                        bookings = filteredBookings,
                        labs = labs,
                        userProfile = userProfile,
                        modifier = Modifier.fillMaxSize(),
                        onViewDetail = { bookingToViewDetail = it },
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
                        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    onApprove = { if (!isReadOnlyMaintenance) bookingToApprove = booking },
                                    onReject = { if (!isReadOnlyMaintenance) bookingToReject = booking },
                                    onComplete = { if (!isReadOnlyMaintenance) bookingToComplete = booking },
                                    onViewDetail = { bookingToViewDetail = booking },
                                    onEdit = { if (!isReadOnlyMaintenance) bookingToEdit = booking },
                                    onDelete = { if (!isReadOnlyMaintenance) bookingToDelete = booking }
                                )
                            }
                            item(key = "book_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                        }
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

    if (showLabQrScanner) {
        val scopedAssets = remember(sharedAssets, userProfile, labs) {
            MultiMajorScopePolicy.filterScopedAssets(sharedAssets, userProfile, labs)
        }
        LabRoomQrScannerDialog(
            labs = scopedLabs,
            assets = scopedAssets,
            onDismiss = { showLabQrScanner = false },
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
            countLabel = localizedText("${filteredBookings.size} Pengajuan", "${filteredBookings.size} Bookings"),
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
            },
            sortContent = {
                SimlabSortMenuChip(
                    options = OperationalSortOption.entries,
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
                    modifier = Modifier.fillMaxSize(),
                    onViewDetail = { bookingToViewDetail = it },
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
                    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                onApprove = { if (!isReadOnlyMaintenance) bookingToApprove = booking },
                                onReject = { if (!isReadOnlyMaintenance) bookingToReject = booking },
                                onComplete = { if (!isReadOnlyMaintenance) bookingToComplete = booking },
                                onViewDetail = { bookingToViewDetail = booking },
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
