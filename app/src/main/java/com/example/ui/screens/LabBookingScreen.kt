package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BookingStatus
import com.example.data.model.BorrowerType
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.UserProfile
import com.example.data.repository.BookingRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DetailRow
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.TableHeaderCell
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.util.ExcelExportHelper
import com.google.firebase.Timestamp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class BookingViewMode {
    TABLE,
    CARD
}

@Composable
fun LabBookingScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    bookingRepository: BookingRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var viewMode by remember { mutableStateOf(BookingViewMode.TABLE) }

    // Dialog states
    var showCreateDialog by remember { mutableStateOf(false) }
    var bookingToViewDetail by remember { mutableStateOf<LabBooking?>(null) }
    var bookingToReject by remember { mutableStateOf<LabBooking?>(null) }

    val activeBookings by bookingRepository.observeActiveBookings(selectedLabId).collectAsState(initial = emptyList())
    val archivedBookings by bookingRepository.observeArchivedBookings(selectedLabId).collectAsState(initial = emptyList())

    val allBookings = remember(activeBookings, archivedBookings) {
        (activeBookings + archivedBookings).distinctBy { it.id }
    }

    val filteredBookings = allBookings.filter { booking ->
        val matchesQuery = searchQuery.isBlank() ||
                booking.borrowerName.contains(searchQuery, ignoreCase = true) ||
                booking.borrowerClass.contains(searchQuery, ignoreCase = true) ||
                booking.purpose.contains(searchQuery, ignoreCase = true) ||
                booking.id.contains(searchQuery, ignoreCase = true) ||
                booking.labName.contains(searchQuery, ignoreCase = true)

        val matchesStatus = selectedStatusFilter == null || booking.status == selectedStatusFilter
        matchesQuery && matchesStatus
    }

    // Metric counts
    val totalCount = allBookings.size
    val pendingCount = allBookings.count { it.status == BookingStatus.PENDING.code }
    val approvedCount = allBookings.count { it.status == BookingStatus.APPROVED.code }
    val completedCount = allBookings.count { it.status == BookingStatus.COMPLETED.code }

    Scaffold(
        floatingActionButton = {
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            // Title Header (Spacious)
            Text(
                text = "Peminjaman Ruangan Lab",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Pencatatan pemakaian ruang lab atas nama guru/siswa dengan validasi bentrok jadwal",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Stat Summary Cards (Horizontal scroll)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BookingStatMiniCard(
                    title = "Total Pengajuan",
                    value = totalCount.toString(),
                    icon = Icons.Default.CalendarMonth,
                    tint = TealLight,
                    bgTint = Color(0x2014B8A6)
                )
                BookingStatMiniCard(
                    title = "Menunggu Persetujuan",
                    value = pendingCount.toString(),
                    icon = Icons.Default.HourglassTop,
                    tint = Color(0xFF0284C7),
                    bgTint = Color(0x200284C7)
                )
                BookingStatMiniCard(
                    title = "Disetujui Mendatang",
                    value = approvedCount.toString(),
                    icon = Icons.Default.CheckCircle,
                    tint = Color(0xFF10B981),
                    bgTint = Color(0x2010B981)
                )
                BookingStatMiniCard(
                    title = "Selesai / Arsip",
                    value = completedCount.toString(),
                    icon = Icons.Default.DoneAll,
                    tint = Color(0xFF8B5CF6),
                    bgTint = Color(0x208B5CF6)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search Bar
            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = "Cari nama peminjam, kelas, keperluan, atau ID..."
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Status Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip(
                    label = "Semua Status ($totalCount)",
                    isSelected = selectedStatusFilter == null,
                    onClick = { selectedStatusFilter = null }
                )
                ConditionFilterChip(
                    label = "Menunggu Approval ($pendingCount)",
                    isSelected = selectedStatusFilter == BookingStatus.PENDING.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == BookingStatus.PENDING.code) null else BookingStatus.PENDING.code
                    }
                )
                ConditionFilterChip(
                    label = "Disetujui ($approvedCount)",
                    isSelected = selectedStatusFilter == BookingStatus.APPROVED.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == BookingStatus.APPROVED.code) null else BookingStatus.APPROVED.code
                    }
                )
                ConditionFilterChip(
                    label = "Selesai ($completedCount)",
                    isSelected = selectedStatusFilter == BookingStatus.COMPLETED.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == BookingStatus.COMPLETED.code) null else BookingStatus.COMPLETED.code
                    }
                )
                ConditionFilterChip(
                    label = "Ditolak / Batal",
                    isSelected = selectedStatusFilter == BookingStatus.REJECTED.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == BookingStatus.REJECTED.code) null else BookingStatus.REJECTED.code
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Toolbar: Hasil filter & View Mode Toggle (Tabel / Kartu) + Export Excel
            // Toolbar Info: Hasil filter & jumlah data
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(TealDark, CircleShape)
                    )
                    Text(
                        text = "Menampilkan ${filteredBookings.size} Pengajuan",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Toolbar Aksi: Tombol Ekspor Excel (Kiri) & Switcher Mode Tampilan Tabel / Kartu (Kanan)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tombol Ekspor Excel (Kiri, luas & terpisah)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x1810B981))
                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable {
                            ExcelExportHelper.exportLabBookings(
                                context = context,
                                bookings = filteredBookings,
                                labFilter = selectedLabId,
                                actorName = userProfile?.name ?: "Pengelola Lab"
                            )
                            Toast.makeText(context, "Membuka format ekspor Excel...", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Ekspor Excel",
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Ekspor Excel",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    }
                }

                // Toggle View: Table vs Card (Kanan)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (viewMode == BookingViewMode.TABLE) TealDark else Color.Transparent)
                            .clickable { viewMode = BookingViewMode.TABLE }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Default.ViewList,
                                contentDescription = "Mode Tabel",
                                tint = if (viewMode == BookingViewMode.TABLE) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Tabel",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == BookingViewMode.TABLE) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (viewMode == BookingViewMode.CARD) TealDark else Color.Transparent)
                            .clickable { viewMode = BookingViewMode.CARD }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Default.ViewAgenda,
                                contentDescription = "Mode Kartu",
                                tint = if (viewMode == BookingViewMode.CARD) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Kartu",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == BookingViewMode.CARD) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (filteredBookings.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.MeetingRoom,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tidak ada pengajuan peminjaman yang sesuai filter.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                if (viewMode == BookingViewMode.TABLE) {
                    // Modern Scrollable Data Table
                    BookingDataTable(
                        bookings = filteredBookings,
                        userProfile = userProfile,
                        modifier = Modifier.weight(1f),
                        onViewDetail = { bookingToViewDetail = it },
                        onApprove = { booking ->
                            coroutineScope.launch {
                                bookingRepository.approveBooking(
                                    bookingId = booking.id,
                                    actorId = userProfile?.id ?: "",
                                    actorName = userProfile?.name ?: "Pengelola Lab"
                                )
                                Toast.makeText(context, "Peminjaman disetujui", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onRejectPrompt = { bookingToReject = it },
                        onComplete = { booking ->
                            coroutineScope.launch {
                                bookingRepository.completeBooking(booking.id)
                                Toast.makeText(context, "Peminjaman selesai & diarsipkan", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                } else {
                    // Card List Mode
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredBookings, key = { it.id }) { booking ->
                            BookingItemCard(
                                booking = booking,
                                userProfile = userProfile,
                                onApprove = {
                                    coroutineScope.launch {
                                        bookingRepository.approveBooking(
                                            bookingId = booking.id,
                                            actorId = userProfile?.id ?: "",
                                            actorName = userProfile?.name ?: "Pengelola"
                                        )
                                        Toast.makeText(context, "Peminjaman disetujui", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onReject = { bookingToReject = booking },
                                onComplete = {
                                    coroutineScope.launch {
                                        bookingRepository.completeBooking(booking.id)
                                        Toast.makeText(context, "Peminjaman selesai & diarsipkan", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onViewDetail = { bookingToViewDetail = booking }
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.height(70.dp))
                        }
                    }
                }
            }
        }
    }

    // Dialog Catat Peminjaman Lab
    if (showCreateDialog) {
        CreateBookingDialog(
            labs = labs,
            defaultLabId = if (selectedLabId != "ALL" && selectedLabId.isNotBlank()) selectedLabId else "TKJ1",
            userProfile = userProfile,
            onDismiss = { showCreateDialog = false },
            onSubmit = { newBooking ->
                coroutineScope.launch {
                    val result = bookingRepository.createBooking(newBooking)
                    if (result.isSuccess) {
                        Toast.makeText(context, "Peminjaman lab berhasil dicatat!", Toast.LENGTH_SHORT).show()
                        showCreateDialog = false
                    } else {
                        Toast.makeText(context, result.exceptionOrNull()?.message ?: "Gagal mencatat peminjaman", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    // Dialog Detail Peminjaman
    bookingToViewDetail?.let { booking ->
        BookingDetailDialog(
            booking = booking,
            onDismiss = { bookingToViewDetail = null }
        )
    }

    // Dialog Konfirmasi Tolak Peminjaman
    bookingToReject?.let { booking ->
        RejectBookingDialog(
            booking = booking,
            onDismiss = { bookingToReject = null },
            onConfirmReject = { reason ->
                coroutineScope.launch {
                    bookingRepository.rejectBooking(
                        bookingId = booking.id,
                        actorId = userProfile?.id ?: "",
                        actorName = userProfile?.name ?: "Pengelola Lab",
                        reason = reason.ifBlank { "Ruangan sedang digunakan / pemeliharaan" }
                    )
                    Toast.makeText(context, "Peminjaman ditolak", Toast.LENGTH_SHORT).show()
                    bookingToReject = null
                }
            }
        )
    }
}

@Composable
fun BookingStatMiniCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    bgTint: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(text = title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text = value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/**
 * Modern Responsive Data Table for Lab Bookings
 */
@Composable
fun BookingDataTable(
    bookings: List<LabBooking>,
    userProfile: UserProfile?,
    modifier: Modifier = Modifier,
    onViewDetail: (LabBooking) -> Unit,
    onApprove: (LabBooking) -> Unit,
    onRejectPrompt: (LabBooking) -> Unit,
    onComplete: (LabBooking) -> Unit
) {
    val horizontalScrollState = rememberScrollState()
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale("id", "ID")) }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yy", Locale("id", "ID")) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScrollState)
        ) {
            // Table Header Row
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell(text = "NO / ID", width = 110.dp)
                TableHeaderCell(text = "RUANG LAB", width = 85.dp)
                TableHeaderCell(text = "PEMINJAM", width = 200.dp)
                TableHeaderCell(text = "WAKTU PEMAKAIAN", width = 170.dp)
                TableHeaderCell(text = "TUJUAN KEGIATAN", width = 200.dp)
                TableHeaderCell(text = "STATUS", width = 130.dp)
                TableHeaderCell(text = "DISETUJUI OLEH", width = 130.dp)
                TableHeaderCell(text = "AKSI", width = 170.dp)
            }

            // Table Data Rows
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(bookings, key = { _, item -> item.id }) { index, booking ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }

                    val canAct = userProfile?.hasLabScope(booking.labId) == true

                    val statusVariant = when (booking.bookingStatus) {
                        BookingStatus.APPROVED -> BadgeVariant.SUCCESS
                        BookingStatus.PENDING -> BadgeVariant.WARNING
                        BookingStatus.REJECTED -> BadgeVariant.DANGER
                        BookingStatus.COMPLETED -> BadgeVariant.INFO
                        BookingStatus.CANCELLED -> BadgeVariant.NEUTRAL
                    }

                    val startDayStr = booking.startTime?.toDate()?.let { dateFormat.format(it) } ?: "-"
                    val startTimeStr = booking.startTime?.toDate()?.let { timeFormat.format(it) } ?: "-"
                    val endTimeStr = booking.endTime?.toDate()?.let { timeFormat.format(it) } ?: "-"

                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .border(width = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // ID
                        Box(modifier = Modifier.width(110.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x200284C7))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = booking.id.takeLast(8).uppercase(),
                                    color = Color(0xFF0284C7),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        // Lab
                        Box(modifier = Modifier.width(85.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x2014B8A6))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = booking.labName.ifBlank { booking.labId },
                                    color = TealLight,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Peminjam
                        Column(modifier = Modifier.width(200.dp).padding(end = 12.dp)) {
                            Text(
                                text = booking.borrowerName,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${booking.borrowerTypeEnum.displayName} • ${booking.borrowerClass}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Waktu
                        Column(modifier = Modifier.width(170.dp).padding(end = 8.dp)) {
                            Text(
                                text = startDayStr,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$startTimeStr - $endTimeStr WIB",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 11.sp
                            )
                        }

                        // Keperluan
                        Box(modifier = Modifier.width(200.dp).padding(end = 10.dp)) {
                            Text(
                                text = booking.purpose,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Status Badge
                        Box(modifier = Modifier.width(130.dp)) {
                            SimlabStatusBadge(
                                text = booking.bookingStatus.displayName,
                                variant = statusVariant
                            )
                        }

                        // Disetujui Oleh
                        Box(modifier = Modifier.width(130.dp).padding(end = 8.dp)) {
                            Text(
                                text = booking.decidedByName.ifBlank { "-" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Aksi
                        Row(
                            modifier = Modifier.width(170.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canAct && booking.bookingStatus == BookingStatus.PENDING) {
                                // Approve
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x2010B981))
                                        .clickable { onApprove(booking) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Default.Check, contentDescription = "Setujui", tint = Color(0xFF10B981), modifier = Modifier.size(13.dp))
                                        Text("Setujui", color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                // Reject
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x15EF4444))
                                        .clickable { onRejectPrompt(booking) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Tolak", tint = Color(0xFFEF4444), modifier = Modifier.size(13.dp))
                                        Text("Tolak", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else if (canAct && booking.bookingStatus == BookingStatus.APPROVED) {
                                // Complete
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x200284C7))
                                        .clickable { onComplete(booking) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Default.DoneAll, contentDescription = "Selesai", tint = Color(0xFF0284C7), modifier = Modifier.size(13.dp))
                                        Text("Selesai", color = Color(0xFF0284C7), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // Detail View Icon
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable { onViewDetail(booking) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Detail",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(70.dp))
                }
            }
        }
    }
}

@Composable
fun BookingItemCard(
    booking: LabBooking,
    userProfile: UserProfile?,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onComplete: () -> Unit,
    onViewDetail: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("EEE, dd MMM yyyy • HH:mm", Locale("id", "ID")) }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale("id", "ID")) }

    val startStr = booking.startTime?.toDate()?.let { dateFormat.format(it) } ?: "Waktu mulai"
    val endStr = booking.endTime?.toDate()?.let { timeFormat.format(it) } ?: "Selesai"

    val statusVariant = when (booking.bookingStatus) {
        BookingStatus.APPROVED -> BadgeVariant.SUCCESS
        BookingStatus.PENDING -> BadgeVariant.WARNING
        BookingStatus.REJECTED -> BadgeVariant.DANGER
        BookingStatus.COMPLETED -> BadgeVariant.INFO
        BookingStatus.CANCELLED -> BadgeVariant.NEUTRAL
    }

    val canAct = userProfile?.hasLabScope(booking.labId) == true

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(16.dp)
            )
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(Color(0x2014B8A6), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = booking.labName.ifBlank { booking.labId },
                        color = TealLight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                SimlabStatusBadge(
                    text = booking.bookingStatus.displayName,
                    variant = statusVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = booking.purpose,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Peminjam: ${booking.borrowerName} (${booking.borrowerTypeEnum.displayName} • ${booking.borrowerClass})",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )

            Text(
                text = "Jadwal: $startStr - $endStr WIB",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (booking.decidedByName.isNotBlank()) {
                Text(
                    text = "Disetujui oleh: ${booking.decidedByName}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onViewDetail,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Detail", fontSize = 11.sp)
                }

                if (canAct && booking.bookingStatus == BookingStatus.PENDING) {
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = onReject,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tolak", fontSize = 11.sp)
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Setujui", fontSize = 11.sp)
                    }
                } else if (canAct && booking.bookingStatus == BookingStatus.APPROVED) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = onComplete,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tandai Selesai", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun BookingDetailDialog(
    booking: LabBooking,
    onDismiss: () -> Unit
) {
    val fullDateFormat = remember { SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm", Locale("id", "ID")) }
    val timeFormat = remember { SimpleDateFormat("HH:mm 'WIB'", Locale("id", "ID")) }

    val startStr = booking.startTime?.toDate()?.let { fullDateFormat.format(it) } ?: "-"
    val endStr = booking.endTime?.toDate()?.let { timeFormat.format(it) } ?: "-"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = TealLight)
                Text("Detail Peminjaman Ruang", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow(label = "ID Booking", value = booking.id)
                DetailRow(label = "Laboratorium", value = booking.labName.ifBlank { booking.labId })
                DetailRow(label = "Peminjam", value = "${booking.borrowerName} (${booking.borrowerTypeEnum.displayName})")
                DetailRow(label = "Kelas / Jurusan", value = booking.borrowerClass)
                DetailRow(label = "Keperluan", value = booking.purpose)
                DetailRow(label = "Mulai Pemakaian", value = startStr)
                DetailRow(label = "Selesai Pemakaian", value = endStr)
                DetailRow(label = "Status", value = booking.bookingStatus.displayName)
                DetailRow(label = "Pemberi Izin", value = booking.decidedByName.ifBlank { "-" })
                DetailRow(label = "Dicatat Oleh", value = booking.createdByName.ifBlank { "-" })

                if (booking.rejectionReason.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x20EF4444))
                            .padding(10.dp)
                    ) {
                        Column {
                            Text("Alasan Penolakan:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                            Text(booking.rejectionReason, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun RejectBookingDialog(
    booking: LabBooking,
    onDismiss: () -> Unit,
    onConfirmReject: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tolak Pengajuan Peminjaman?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Berikan alasan penolakan peminjaman oleh ${booking.borrowerName} untuk lab ${booking.labName.ifBlank { booking.labId }}:",
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Alasan Penolakan") },
                    placeholder = { Text("Contoh: Ruang lab sedang maintenance atau jadwal bentrok...") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmReject(reason) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) {
                Text("Tolak Pengajuan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun CreateBookingDialog(
    labs: List<Lab>,
    defaultLabId: String,
    userProfile: UserProfile?,
    onDismiss: () -> Unit,
    onSubmit: (LabBooking) -> Unit
) {
    var selectedLabCode by remember { mutableStateOf(defaultLabId) }
    var borrowerType by remember { mutableStateOf(BorrowerType.TEACHER) }
    var borrowerName by remember { mutableStateOf("") }
    var borrowerClass by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var durationHours by remember { mutableStateOf("2") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Peminjaman Lab", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Lab Selector
                Text("Pilih Ruang Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val labCodes = if (labs.isNotEmpty()) labs.map { it.code } else listOf("TKJ1", "TKJ2", "TKJ3", "TIK", "SRV")
                    labCodes.forEach { lCode ->
                        ConditionFilterChip(
                            label = lCode,
                            isSelected = selectedLabCode == lCode,
                            onClick = { selectedLabCode = lCode }
                        )
                    }
                }

                // Tipe Peminjam (Guru / Siswa)
                Text("Tipe Peminjam:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConditionFilterChip(
                        label = "Guru Pengajar",
                        isSelected = borrowerType == BorrowerType.TEACHER,
                        onClick = { borrowerType = BorrowerType.TEACHER }
                    )
                    ConditionFilterChip(
                        label = "Siswa",
                        isSelected = borrowerType == BorrowerType.STUDENT,
                        onClick = { borrowerType = BorrowerType.STUDENT }
                    )
                }

                OutlinedTextField(
                    value = borrowerName,
                    onValueChange = { borrowerName = it },
                    label = { Text("Nama Peminjam (Guru / Siswa)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = borrowerClass,
                    onValueChange = { borrowerClass = it },
                    label = { Text("Kelas / Jurusan (mis: X TKJ 1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text("Keperluan / Mata Pelajaran") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = durationHours,
                    onValueChange = { durationHours = it },
                    label = { Text("Durasi Pemakaian (Jam)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cal = Calendar.getInstance()
                    val startTime = Timestamp(cal.time)
                    val hours = durationHours.toIntOrNull() ?: 2
                    cal.add(Calendar.HOUR_OF_DAY, hours)
                    val endTime = Timestamp(cal.time)

                    val labName = labs.firstOrNull { it.code == selectedLabCode }?.name ?: selectedLabCode

                    val booking = LabBooking(
                        labId = selectedLabCode,
                        labName = labName,
                        borrowerType = borrowerType.code,
                        borrowerName = borrowerName.ifBlank { "Guru Pengajar" },
                        borrowerClass = borrowerClass.ifBlank { "Kelas TKJ" },
                        purpose = purpose.ifBlank { "Praktikum Laboratorium" },
                        startTime = startTime,
                        endTime = endTime,
                        status = BookingStatus.APPROVED.code,
                        createdBy = userProfile?.id ?: "",
                        createdByName = userProfile?.name ?: "Pengelola Lab",
                        decidedBy = userProfile?.id ?: "",
                        decidedByName = userProfile?.name ?: "Pengelola Lab"
                    )
                    onSubmit(booking)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Setujui & Catat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
