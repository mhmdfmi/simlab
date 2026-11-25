package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.BookingStatus
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.SchoolOperationalHours
import com.example.data.repository.SystemAppState
import com.example.data.repository.SystemConfigRepository
import com.example.domain.HistoryDeduplicator
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.BookingDataTable
import com.example.ui.components.BookingDetailDialog
import com.example.ui.components.BookingItemCard
import com.example.ui.components.BookingStatMiniCard
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.CreateBookingDialog
import com.example.ui.components.EditBookingDialog
import com.example.ui.components.ExcelCategoryExportDialog
import com.example.ui.components.ExcelExportCategoryOption
import com.example.ui.components.LabBookingDialogHost
import com.example.ui.components.RejectBookingDialog
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabSortToggleChip
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.util.ExcelExportHelper
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

enum class BookingViewMode {
    TABLE,
    CARD
}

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
    sharedOperationalHours: SchoolOperationalHours? = null
) {
    val context = LocalContext.current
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
    var sortOrder by remember { mutableStateOf(RecordSortOrder.NEWEST) }
    var viewMode by remember { mutableStateOf(BookingViewMode.TABLE) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var bookingToViewDetail by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToApprove by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToReject by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToComplete by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToEdit by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToDelete by remember { mutableStateOf<LabBooking?>(null) }
    var showExportCategoryDialog by remember { mutableStateOf(false) }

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

    val filteredBookings = remember(allBookings, searchQuery, selectedStatusFilter, sortOrder) {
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
        RecordSortUtils.sortBookings(base, sortOrder)
    }

    val totalCount = allBookings.size
    val pendingCount = allBookings.count { it.status == BookingStatus.PENDING.code }
    val approvedCount = allBookings.count { it.status == BookingStatus.APPROVED.code }
    val completedCount = allBookings.count { it.status == BookingStatus.COMPLETED.code }

    Scaffold(
        floatingActionButton = {
            if (scopedLabs.isNotEmpty() && userProfile?.banned != true) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = TealDark,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_booking")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Catat Peminjaman")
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
            Spacer(modifier = Modifier.height(14.dp))

            Text("Peminjaman Ruangan Lab", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text("Pencatatan pemakaian ruang lab atas nama guru/siswa dengan validasi bentrok jadwal", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BookingStatMiniCard("Total Pengajuan", totalCount.toString(), Icons.Default.CalendarMonth, TealLight, Color(0x2014B8A6))
                BookingStatMiniCard("Menunggu Persetujuan", pendingCount.toString(), Icons.Default.HourglassTop, Color(0xFF0284C7), Color(0x200284C7))
                BookingStatMiniCard("Disetujui Mendatang", approvedCount.toString(), Icons.Default.CheckCircle, Color(0xFF10B981), Color(0x2010B981))
                BookingStatMiniCard("Selesai / Arsip", completedCount.toString(), Icons.Default.DoneAll, Color(0xFF8B5CF6), Color(0x208B5CF6))
            }

            Spacer(modifier = Modifier.height(12.dp))

            SimlabSearchFilterBar(query = searchQuery, onQueryChanged = { searchQuery = it }, placeholder = "Cari nama peminjam, kelas, keperluan, atau ID...")

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip("Semua Status ($totalCount)", isSelected = selectedStatusFilter == null, onClick = { selectedStatusFilter = null })
                ConditionFilterChip(
                    "Menunggu Approval ($pendingCount)",
                    isSelected = selectedStatusFilter == BookingStatus.PENDING.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.PENDING.code) null else BookingStatus.PENDING.code }
                )
                ConditionFilterChip(
                    "Disetujui ($approvedCount)",
                    isSelected = selectedStatusFilter == BookingStatus.APPROVED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.APPROVED.code) null else BookingStatus.APPROVED.code }
                )
                ConditionFilterChip(
                    "Selesai ($completedCount)",
                    isSelected = selectedStatusFilter == BookingStatus.COMPLETED.code,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == BookingStatus.COMPLETED.code) null else BookingStatus.COMPLETED.code }
                )
                ConditionFilterChip(
                    "Ditolak / Batal",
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
                    Box(modifier = Modifier.size(6.dp).background(TealDark, CircleShape))
                    Text("Menampilkan ${filteredBookings.size} Pengajuan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                SimlabSortToggleChip(sortOrder = sortOrder, onToggle = { sortOrder = sortOrder.toggled() }, testTag = "btn_sort_booking")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x1810B981))
                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable { showExportCategoryDialog = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Ekspor Excel", tint = Color(0xFF10B981), modifier = Modifier.size(15.dp))
                        Text("Ekspor Excel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                    }
                }

                BookingViewModeSwitcher(viewMode = viewMode, onModeChange = { viewMode = it })
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (filteredBookings.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Tidak ada pengajuan peminjaman yang sesuai filter.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            } else if (viewMode == BookingViewMode.TABLE) {
                BookingDataTable(
                    bookings = filteredBookings,
                    labs = labs,
                    userProfile = userProfile,
                    modifier = Modifier.weight(1f),
                    onViewDetail = { bookingToViewDetail = it },
                    onEdit = { bookingToEdit = it },
                    onDelete = { bookingToDelete = it },
                    onApprove = { bookingToApprove = it },
                    onRejectPrompt = { bookingToReject = it },
                    onComplete = { bookingToComplete = it }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val isCompact = maxWidth < 380.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 3)
                    val rows = remember(filteredBookings, columns) { filteredBookings.chunked(columns) }
                    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(rows, key = { row -> row.joinToString("|") { it.id } }) { rowBookings ->
                            SimlabEqualHeightRow(rowItems = rowBookings, columns = columns, isCompact = isCompact) { booking, compact ->
                                BookingItemCard(
                                    booking = booking,
                                    labs = labs,
                                    userProfile = userProfile,
                                    isCompact = compact,
                                    onApprove = { bookingToApprove = booking },
                                    onReject = { bookingToReject = booking },
                                    onComplete = { bookingToComplete = booking },
                                    onViewDetail = { bookingToViewDetail = booking },
                                    onEdit = { bookingToEdit = booking },
                                    onDelete = { bookingToDelete = booking }
                                )
                            }
                        }
                        item { Spacer(modifier = Modifier.height(84.dp)) }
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
        bookingToViewDetail = bookingToViewDetail,
        bookingToApprove = bookingToApprove,
        bookingToReject = bookingToReject,
        bookingToComplete = bookingToComplete,
        bookingToEdit = bookingToEdit,
        bookingToDelete = bookingToDelete,
        showExportCategoryDialog = showExportCategoryDialog,
        onDismissCreate = { showCreateDialog = false },
        onDismissDetail = { bookingToViewDetail = null },
        onDismissApprove = { bookingToApprove = null },
        onDismissReject = { bookingToReject = null },
        onDismissComplete = { bookingToComplete = null },
        onDismissEdit = { bookingToEdit = null },
        onDismissDelete = { bookingToDelete = null },
        onDismissExport = { showExportCategoryDialog = false }
    )
}

@Composable
private fun BookingViewModeSwitcher(viewMode: BookingViewMode, onModeChange: (BookingViewMode) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(
            Triple(BookingViewMode.TABLE, Icons.AutoMirrored.Filled.ViewList, "Tabel"),
            Triple(BookingViewMode.CARD, Icons.Default.ViewAgenda, "Kartu")
        ).forEach { (mode, icon, label) ->
            val selected = viewMode == mode
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) TealDark else Color.Transparent)
                    .clickable { onModeChange(mode) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(icon, contentDescription = "Mode $label", tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
