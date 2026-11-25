package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BookingStatus
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.UserProfile
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingItemCard(
    booking: LabBooking,
    labs: List<Lab> = emptyList(),
    userProfile: UserProfile?,
    isCompact: Boolean = false,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onComplete: () -> Unit,
    onViewDetail: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("EEE, dd MMM yyyy • HH:mm", Locale.forLanguageTag("id-ID")) }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")) }
    val startStr = booking.startTime?.toDate()?.let { dateFormat.format(it) } ?: "Waktu mulai"
    val endStr = booking.endTime?.toDate()?.let { timeFormat.format(it) } ?: "Selesai"

    val statusVariant = when (booking.bookingStatus) {
        BookingStatus.APPROVED -> BadgeVariant.SUCCESS
        BookingStatus.PENDING -> BadgeVariant.WARNING
        BookingStatus.REJECTED -> BadgeVariant.DANGER
        BookingStatus.COMPLETED -> BadgeVariant.INFO
        BookingStatus.CANCELLED -> BadgeVariant.NEUTRAL
    }

    val canAct = canUserActOnBooking(userProfile, booking, labs)
    val canAdmin = canUserAdminBooking(userProfile, booking, labs)
    val canEditCard = if (booking.isKbmSchedule()) canAdmin else canAct
    val canDeleteCard = canAdmin || (userProfile?.banned != true && booking.createdBy == userProfile?.id && !booking.isKbmSchedule())

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(if (isCompact) 12.dp else 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color(0x2014B8A6), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        val labLabel = when {
                            booking.labId == "ALL" && booking.majorCode.isNotBlank() && booking.majorCode != Lab.SHARED_MAJOR_CODE -> "Semua Lab ${booking.majorCode}"
                            booking.labId == "ALL" || booking.applyToAllLabs -> "Semua Lab"
                            else -> booking.labName.ifBlank { booking.labId }
                        }
                        Text(labLabel, color = TealLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    if (booking.isFullDay) {
                        SimlabStatusBadge(text = "Sehari Penuh", variant = BadgeVariant.DANGER)
                    } else if (booking.overrideKbm) {
                        SimlabStatusBadge(text = "Kurangi KBM", variant = BadgeVariant.WARNING)
                    }
                    ProofPhotoBadge(hasPhoto = booking.proofPhotoBase64.isNotBlank())
                    SimlabStatusBadge(text = booking.bookingStatus.displayName, variant = statusVariant)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = booking.purpose,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Peminjam: ${booking.borrowerName} (${booking.borrowerTypeEnum.displayName} • ${booking.borrowerClass})",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (booking.dateString.isNotBlank() && booking.lessonHour.isNotBlank()) {
                        "Jadwal: ${booking.dateString} • ${booking.lessonHour} WIB"
                    } else {
                        "Jadwal: $startStr - $endStr WIB"
                    },
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (booking.decidedByName.isNotBlank()) {
                    Text(
                        text = "Disetujui oleh: ${booking.decidedByName}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(onClick = onViewDetail, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(36.dp)) {
                    Text("Detail", fontSize = 11.sp)
                }
                if (canEditCard) {
                    OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(36.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit", fontSize = 11.sp)
                    }
                }
                if (canDeleteCard) {
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color(0xFFEF4444))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hapus", fontSize = 11.sp, color = Color(0xFFEF4444))
                    }
                }
                if (canAct && booking.bookingStatus == BookingStatus.PENDING) {
                    OutlinedButton(onClick = onReject, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tolak", fontSize = 11.sp)
                    }
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Setujui", fontSize = 11.sp)
                    }
                } else if (canAct && booking.bookingStatus == BookingStatus.APPROVED) {
                    Button(
                        onClick = onComplete,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(36.dp)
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
