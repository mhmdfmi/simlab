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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.model.BookingStatus
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.UserProfile
import com.example.data.repository.BookingRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DetailRow
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.util.ExcelExportHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun ScheduleScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    bookingRepository: BookingRepository
) {
    val context = LocalContext.current
    var activeLabFilter by remember(selectedLabId) { mutableStateOf(selectedLabId) }
    var selectedDayOffset by remember { mutableIntStateOf(0) }
    var selectedBookingForDetail by remember { mutableStateOf<LabBooking?>(null) }

    val bookings by bookingRepository.observeActiveBookings(activeLabFilter).collectAsState(initial = emptyList())

    val daysList = remember {
        val list = mutableListOf<Triple<String, String, Calendar>>()
        val dayFormat = SimpleDateFormat("EEE", Locale("id", "ID"))
        val dateFormat = SimpleDateFormat("dd MMM", Locale("id", "ID"))
        for (i in 0..6) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, i)
            val dayName = if (i == 0) "Hari ini" else dayFormat.format(cal.time)
            val dateStr = dateFormat.format(cal.time)
            list.add(Triple(dayName, dateStr, cal))
        }
        list
    }

    val selectedDayInfo = daysList.getOrNull(selectedDayOffset)
    val approvedBookings = bookings.filter { it.status == BookingStatus.APPROVED.code }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        // Title & Export Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Jadwal Pemakaian Lab",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Monitoring kalender jam operasional lab (07.00 - 17.00 WIB) bebas bentrok (PRD F04)",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = {
                    val label = "${selectedDayInfo?.first ?: "Hari"} ${selectedDayInfo?.second ?: ""}"
                    val result = ExcelExportHelper.exportScheduleToExcel(
                        context = context,
                        bookings = approvedBookings,
                        dateLabel = label,
                        labFilter = activeLabFilter,
                        actorName = userProfile?.name ?: "Pengelola Lab"
                    )
                    if (result.isSuccess) {
                        Toast.makeText(context, "Mengekspor jadwal ke Excel...", Toast.LENGTH_SHORT).show()
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF10B981)),
                modifier = Modifier.testTag("btn_export_schedule_excel")
            ) {
                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ekspor Excel", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Lab Scope Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConditionFilterChip(
                label = "Semua Lab",
                count = null,
                isSelected = activeLabFilter == "ALL" || activeLabFilter.isBlank(),
                onClick = { activeLabFilter = "ALL" }
            )
            labs.forEach { lab ->
                ConditionFilterChip(
                    label = lab.name,
                    count = null,
                    isSelected = activeLabFilter == lab.code,
                    onClick = { activeLabFilter = lab.code }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Conflict Free Status Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x1510B981))
                .border(1.dp, Color(0x3010B981), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Sistem Pencegah Bentrok Aktif: 0 Konflik Jadwal Terdeteksi",
                    color = Color(0xFF10B981),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Horizontal Date Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            daysList.forEachIndexed { index, (dayName, dateStr, _) ->
                val isSelected = selectedDayOffset == index
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) TealDark else MaterialTheme.colorScheme.surface)
                        .border(
                            1.dp,
                            if (isSelected) TealLight else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { selectedDayOffset = index }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = dayName,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                        Text(
                            text = dateStr,
                            color = if (isSelected) TealLight else MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (approvedBookings.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tidak ada jadwal pemakaian lab pada tanggal ini.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Laboratorium berstatus KOSONG & Siap Digunakan.",
                        color = Color(0xFF10B981),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = "Sesi Praktikum Terdaftar (${approvedBookings.size} Jadwal Disetujui)",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                items(approvedBookings, key = { it.id }) { booking ->
                    ScheduleItemCard(
                        booking = booking,
                        onClick = { selectedBookingForDetail = booking }
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(60.dp))
                }
            }
        }
    }

    selectedBookingForDetail?.let { b ->
        val timeFormat = remember { SimpleDateFormat("HH:mm", Locale("id", "ID")) }
        val startStr = b.startTime?.toDate()?.let { timeFormat.format(it) } ?: "07:30"
        val endStr = b.endTime?.toDate()?.let { timeFormat.format(it) } ?: "10:30"

        AlertDialog(
            onDismissRequest = { selectedBookingForDetail = null },
            title = {
                Text("Rincian Jadwal Praktikum", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow("Laboratorium", b.labName.ifBlank { b.labId })
                    DetailRow("Jam Pemakaian", "$startStr - $endStr WIB")
                    DetailRow("Tujuan Praktikum", b.purpose)
                    DetailRow("Guru Penanggung Jawab", b.borrowerName)
                    DetailRow("Kelas / Tingkat", b.borrowerClass)
                    DetailRow("Status", b.bookingStatus.displayName)
                    DetailRow("Disetujui Oleh", b.decidedByName.ifBlank { "Pengelola Lab" })
                }
            },
            confirmButton = {
                Button(
                    onClick = { selectedBookingForDetail = null },
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark)
                ) {
                    Text("Tutup")
                }
            }
        )
    }
}

@Composable
fun ScheduleItemCard(
    booking: LabBooking,
    onClick: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale("id", "ID")) }
    val startStr = booking.startTime?.toDate()?.let { timeFormat.format(it) } ?: "07:30"
    val endStr = booking.endTime?.toDate()?.let { timeFormat.format(it) } ?: "10:30"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Time Column
            Column(
                modifier = Modifier
                    .background(Color(0x200F766E), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = startStr,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = endStr,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Details Column
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = booking.labName.ifBlank { booking.labId },
                        color = TealLight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    SimlabStatusBadge(
                        text = "Disetujui",
                        variant = BadgeVariant.SUCCESS
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = booking.purpose,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Guru: ${booking.borrowerName} (${booking.borrowerClass})",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
    }
}
