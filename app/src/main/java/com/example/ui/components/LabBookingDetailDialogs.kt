package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.ui.theme.TealLight
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun BookingDetailDialog(
    booking: LabBooking,
    onDismiss: () -> Unit
) {
    val fullDateFormat = remember { SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm", Locale.forLanguageTag("id-ID")) }
    val timeFormat = remember { SimpleDateFormat("HH:mm 'WIB'", Locale.forLanguageTag("id-ID")) }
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
                val labLabel = when {
                    booking.labId == "ALL" && booking.majorCode.isNotBlank() && booking.majorCode != Lab.SHARED_MAJOR_CODE ->
                        "Semua Laboratorium Jurusan ${booking.majorCode}"
                    booking.labId == "ALL" || booking.applyToAllLabs -> "Semua Laboratorium"
                    else -> booking.labName.ifBlank { booking.labId }
                }
                DetailRow(label = "Laboratorium", value = labLabel)
                DetailRow(label = "Peminjam", value = "${booking.borrowerName} (${booking.borrowerTypeEnum.displayName})")
                DetailRow(label = "Kelas / Jurusan", value = booking.borrowerClass)
                DetailRow(label = "Keperluan", value = booking.purpose)
                if (booking.dateString.isNotBlank()) {
                    DetailRow(label = "Tanggal", value = "${booking.dateString} (${booking.dayOfWeek})")
                }
                DetailRow(label = "Mulai Pemakaian", value = startStr)
                DetailRow(label = "Selesai Pemakaian", value = endStr)
                DetailRow(
                    label = "Dampak KBM Tetap",
                    value = when {
                        booking.isFullDay -> "Menggantikan KBM Sehari Penuh"
                        booking.overrideKbm -> "Mengurangi Jam KBM Tetap (+${booking.transitionMinutes} mnt jeda)"
                        else -> "Tidak menimpa KBM Tetap"
                    }
                )
                DetailRow(label = "Status", value = booking.bookingStatus.displayName)
                DetailRow(label = "Pemberi Izin", value = booking.decidedByName.ifBlank { "-" })
                DetailRow(label = "Dicatat Oleh", value = booking.createdByName.ifBlank { "-" })

                ProofPhotoViewerCard(
                    proofPhotoBase64 = booking.proofPhotoBase64,
                    proofPhotoCapturedAt = booking.proofPhotoCapturedAt
                )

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
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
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
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
