package com.example.ui.components.booking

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
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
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
import com.example.data.model.booking.BookingStatus
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppLanguage
import com.example.domain.booking.LabBookingDayDisplayInfo
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ProofPhotoBadge
import com.example.ui.components.shared.SimlabStatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingItemCard(
    booking: LabBooking,
    labs: List<Lab> = emptyList(),
    userProfile: UserProfile?,
    isCompact: Boolean = false,
    displayInfo: LabBookingDayDisplayInfo? = null,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onComplete: () -> Unit,
    onViewDetail: () -> Unit,
    onViewQr: () -> Unit = onViewDetail,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
    val dateFormat = remember(lang) { SimpleDateFormat("EEE, dd MMM yyyy • HH:mm", locale) }
    val timeFormat = remember(lang) { SimpleDateFormat("HH:mm", locale) }
    val startStr = booking.startTime?.toDate()?.let { dateFormat.format(it) } ?: localizedText("Waktu mulai", "Start time")
    val endStr = booking.endTime?.toDate()?.let { timeFormat.format(it) } ?: localizedText("Selesai", "End")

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
                            booking.labId == "ALL" && booking.majorCode.isNotBlank() && booking.majorCode != Lab.SHARED_MAJOR_CODE ->
                                localizedText("Semua Ruang Lab ${booking.majorCode}", "All ${booking.majorCode} Lab Rooms")
                            booking.labId == "ALL" || booking.applyToAllLabs -> SimlabStrings.allLabRooms(lang)
                            else -> booking.labName.ifBlank { booking.labId }
                        }
                        Text(labLabel, color = TealLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    if (booking.isKbmSchedule()) {
                        SimlabStatusBadge(text = localizedText("KBM Tetap", "Fixed KBM"), variant = BadgeVariant.INFO)
                    }
                    if (booking.isFullDay) {
                        SimlabStatusBadge(text = localizedText("Sehari Penuh", "Full Day"), variant = BadgeVariant.DANGER)
                    } else if (booking.overrideKbm) {
                        SimlabStatusBadge(text = localizedText("Kurangi KBM", "Adjust Class"), variant = BadgeVariant.WARNING)
                    }
                    ProofPhotoBadge(hasPhoto = booking.proofPhotoBase64.isNotBlank())
                    SimlabStatusBadge(text = booking.bookingStatus.labelFor(lang), variant = statusVariant)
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
                    text = "${booking.borrowerName} • ${booking.borrowerClass}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val scheduleLine = when {
                    displayInfo != null && displayInfo.effectiveTimeLabel.isNotBlank() ->
                        "${displayInfo.displayDateLabel} • ${displayInfo.effectiveTimeLabel}"
                    displayInfo != null -> displayInfo.displayDateLabel
                    booking.dateString.isNotBlank() && booking.lessonHour.isNotBlank() ->
                        "${booking.dateString} • ${booking.lessonHour} WIB"
                    else -> "$startStr - $endStr WIB"
                }
                Text(
                    text = scheduleLine,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (displayInfo?.wasAdjusted == true && displayInfo.adjustmentNote.isNotBlank()) {
                    Text(
                        text = displayInfo.adjustmentNote,
                        color = Color(0xFFD97706),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (booking.decidedByName.isNotBlank()) {
                    Text(
                        text = localizedText("Oleh: ${booking.decidedByName}", "By: ${booking.decidedByName}"),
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
                IconButton(
                    onClick = onViewQr,
                    modifier = Modifier.testTag("btn_booking_card_qr_${booking.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode2,
                        contentDescription = localizedText("Tiket QR Peminjaman Lab", "Lab Booking QR Ticket"),
                        tint = Color(0xFF047857),
                        modifier = Modifier.size(20.dp)
                    )
                }
                OutlinedButton(onClick = onViewDetail, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(36.dp)) {
                    Text(localizedText("Detail", "Details"), fontSize = 11.sp)
                }
                if (canEditCard) {
                    OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(36.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.edit(lang), fontSize = 11.sp)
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
                        Text(SimlabStrings.delete(lang), fontSize = 11.sp, color = Color(0xFFEF4444))
                    }
                }
                if (canAct && booking.bookingStatus == BookingStatus.PENDING) {
                    OutlinedButton(onClick = onReject, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.reject(lang), fontSize = 11.sp)
                    }
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.approve(lang), fontSize = 11.sp)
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
                        Text(localizedText("Tandai Selesai", "Mark Completed"), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
