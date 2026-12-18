package com.example.ui.components.booking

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
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.ProofPhotoViewerCard

@Composable
fun BookingDetailDialog(
    booking: LabBooking,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
    val fullDateFormat = remember(lang) { SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm", locale) }
    val timeFormat = remember(lang) { SimpleDateFormat("HH:mm 'WIB'", locale) }
    val startStr = booking.startTime?.toDate()?.let { fullDateFormat.format(it) } ?: "-"
    val endStr = booking.endTime?.toDate()?.let { timeFormat.format(it) } ?: "-"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = TealLight)
                Text(localizedText("Detail Peminjaman Lab", "Lab Booking Details"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow(label = localizedText("ID Peminjaman", "Booking ID"), value = booking.id)
                val labLabel = when {
                    booking.labId == "ALL" && booking.majorCode.isNotBlank() && booking.majorCode != Lab.SHARED_MAJOR_CODE ->
                        localizedText("Semua Ruang Lab Jurusan ${booking.majorCode}", "All Lab Rooms (${booking.majorCode})")
                    booking.labId == "ALL" || booking.applyToAllLabs -> SimlabStrings.allLabRooms(lang)
                    else -> booking.labName.ifBlank { booking.labId }
                }
                DetailRow(label = SimlabStrings.labRoom(lang), value = labLabel)
                DetailRow(
                    label = localizedText("Peminjam", "Borrower"),
                    value = "${booking.borrowerName} (${booking.borrowerTypeEnum.labelFor(lang)})"
                )
                DetailRow(label = localizedText("Kelas / Jurusan", "Class / Major"), value = booking.borrowerClass)
                DetailRow(label = localizedText("Keperluan", "Purpose"), value = booking.purpose)
                if (booking.dateString.isNotBlank()) {
                    DetailRow(label = localizedText("Tanggal", "Date"), value = "${booking.dateString} (${booking.dayOfWeek})")
                }
                DetailRow(label = localizedText("Mulai Pemakaian", "Start Time"), value = startStr)
                DetailRow(label = localizedText("Selesai Pemakaian", "End Time"), value = endStr)
                DetailRow(
                    label = localizedText("Dampak KBM Tetap", "Class Schedule Impact"),
                    value = when {
                        booking.isFullDay -> localizedText("Menggantikan KBM Sehari Penuh", "Replaces Full-Day Regular Classes")
                        booking.overrideKbm -> localizedText(
                            "Mengurangi Jam KBM Tetap (+${booking.transitionMinutes} mnt jeda)",
                            "Adjusts Regular Class Hours (+${booking.transitionMinutes} min buffer)"
                        )
                        else -> localizedText("Tidak menimpa KBM Tetap", "Does not override Regular Classes")
                    }
                )
                DetailRow(label = "Status", value = booking.bookingStatus.labelFor(lang))
                DetailRow(label = localizedText("Pemberi Izin", "Approved By"), value = booking.decidedByName.ifBlank { "-" })
                DetailRow(label = localizedText("Dicatat Oleh", "Recorded By"), value = booking.createdByName.ifBlank { "-" })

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
                            Text(
                                localizedText("Alasan Penolakan:", "Rejection Reason:"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFEF4444)
                            )
                            Text(booking.rejectionReason, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.close(lang)) } }
    )
}

@Composable
fun RejectBookingDialog(
    booking: LabBooking,
    onDismiss: () -> Unit,
    onConfirmReject: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedText("Tolak Peminjaman Lab?", "Reject Lab Booking?"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = localizedText(
                        "Berikan alasan penolakan peminjaman oleh ${booking.borrowerName} untuk ruang lab ${booking.labName.ifBlank { booking.labId }}:",
                        "Provide a rejection reason for ${booking.borrowerName}'s booking of ${booking.labName.ifBlank { booking.labId }}:"
                    ),
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(localizedText("Alasan Penolakan", "Rejection Reason")) },
                    placeholder = {
                        Text(
                            localizedText(
                                "Contoh: Ruang lab sedang dalam perawatan atau jadwal bentrok...",
                                "Example: Lab room is under maintenance or schedule conflict..."
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmReject(reason) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) {
                Text(localizedText("Tolak Pengajuan", "Reject Booking"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )
}
