package com.example.ui.components.booking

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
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
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ProofPhotoBadge
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.TableHeaderCell
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState

@Composable
fun BookingStatMiniCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    bgTint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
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
                Text(text = title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(text = value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
    }
}

internal fun canUserActOnBooking(userProfile: UserProfile?, booking: LabBooking, labs: List<Lab>): Boolean {
    if (userProfile == null || userProfile.banned) return false
    if (userProfile.isPermanentCreatorWeb) return true
    if (booking.labId.equals("ALL", ignoreCase = true) || booking.applyToAllLabs) return false
    val matchedLab = labs.firstOrNull { it.code.equals(booking.labId, ignoreCase = true) }
    return if (matchedLab != null) userProfile.hasLabScope(matchedLab) else userProfile.hasLabScope(booking.labId)
}

internal fun canUserAdminBooking(userProfile: UserProfile?, booking: LabBooking, labs: List<Lab>): Boolean {
    if (userProfile == null || userProfile.banned) return false
    if (userProfile.isPermanentCreatorWeb) return true
    if (booking.labId.equals("ALL", ignoreCase = true) || booking.applyToAllLabs) return false
    return com.example.domain.shared.AccessPolicy.canOperateLab(userProfile, booking.labId, labs)
}

@Composable
fun BookingDataTable(
    bookings: List<LabBooking>,
    labs: List<Lab> = emptyList(),
    userProfile: UserProfile?,
    modifier: Modifier = Modifier,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    displayInfoByBookingId: Map<String, LabBookingDayDisplayInfo> = emptyMap(),
    onViewDetail: (LabBooking) -> Unit,
    onViewQr: (LabBooking) -> Unit = onViewDetail,
    onEdit: (LabBooking) -> Unit,
    onDelete: (LabBooking) -> Unit,
    onApprove: (LabBooking) -> Unit,
    onRejectPrompt: (LabBooking) -> Unit,
    onComplete: (LabBooking) -> Unit
) {
    val lang = LocalAppLanguage.current
    val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
    val horizontalScrollState = rememberScrollState()
    val timeFormat = remember(lang) { SimpleDateFormat("HH:mm", locale) }
    val dateFormat = remember(lang) { SimpleDateFormat("dd/MM/yy", locale) }
    val wScale = if (isWideMode) 1.25f else 1f
    val colId = 110.dp * wScale
    val colLab = 105.dp * wScale
    val colBorrower = 200.dp * wScale
    val colTime = 170.dp * wScale
    val colPurpose = 200.dp * wScale
    val colStatus = 130.dp * wScale
    val colPhoto = 105.dp * wScale
    val colDecider = 130.dp * wScale
    val colActions = 304.dp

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
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell(text = "NO / ID", width = colId)
                TableHeaderCell(text = SimlabStrings.labRoom(lang).uppercase(), width = colLab)
                TableHeaderCell(text = localizedText("PEMINJAM", "BORROWER"), width = colBorrower)
                TableHeaderCell(text = localizedText("WAKTU PEMAKAIAN", "USAGE TIME"), width = colTime)
                TableHeaderCell(text = localizedText("TUJUAN KEGIATAN", "PURPOSE"), width = colPurpose)
                TableHeaderCell(text = "STATUS", width = colStatus)
                TableHeaderCell(text = localizedText("BUKTI FOTO", "PROOF PHOTO"), width = colPhoto)
                TableHeaderCell(text = localizedText("DISETUJUI OLEH", "APPROVED BY"), width = colDecider)
                TableHeaderCell(text = localizedText("AKSI", "ACTIONS"), width = colActions)
            }

            val tableListState = rememberSimlabLookaheadLazyListState()
            LazyColumn(state = tableListState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = bookings,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "booking_table_row" }
                ) { index, booking ->
                    val rowBg = if (index % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    val canAct = canUserActOnBooking(userProfile, booking, labs)
                    val canAdmin = canUserAdminBooking(userProfile, booking, labs)
                    val canEditRow = if (booking.isKbmSchedule()) canAdmin else canAct
                    val canDeleteRow = canAdmin || (userProfile?.banned != true && booking.createdBy == userProfile?.id && !booking.isKbmSchedule())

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
                            .animateItem()
                            .background(rowBg)
                            .border(width = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(colId)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x200284C7))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(booking.id.takeLast(8).uppercase(), color = Color(0xFF0284C7), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            }
                        }

                        Box(modifier = Modifier.width(colLab)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x2014B8A6))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                val labLabel = when {
                                    booking.labId == "ALL" && booking.majorCode.isNotBlank() && booking.majorCode != Lab.SHARED_MAJOR_CODE ->
                                        localizedText("Semua Ruang Lab ${booking.majorCode}", "All ${booking.majorCode} Lab Rooms")
                                    booking.labId == "ALL" || booking.applyToAllLabs -> SimlabStrings.allLabRooms(lang)
                                    else -> booking.labName.ifBlank { booking.labId }
                                }
                                Text(labLabel, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Column(modifier = Modifier.width(colBorrower).padding(end = 12.dp)) {
                            Text(booking.borrowerName, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${booking.borrowerTypeEnum.labelFor(lang)} • ${booking.borrowerClass}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        val info = displayInfoByBookingId[booking.id]
                        Column(modifier = Modifier.width(colTime).padding(end = 8.dp)) {
                            Text(
                                text = info?.displayDateLabel ?: booking.dateString.ifBlank { startDayStr },
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = info?.effectiveTimeLabel?.ifBlank { null }
                                    ?: booking.lessonHour.ifBlank { "$startTimeStr - $endTimeStr WIB" },
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(modifier = Modifier.width(colPurpose).padding(end = 10.dp)) {
                            Text(booking.purpose, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = if (isWideMode) 3 else 2, overflow = TextOverflow.Ellipsis)
                            if (booking.isKbmSchedule()) {
                                Text(
                                    text = if (info?.wasAdjusted == true) {
                                        localizedText("KBM Tetap • Disesuaikan", "Fixed KBM • Adjusted")
                                    } else {
                                        localizedText("KBM Tetap", "Fixed KBM")
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (info?.wasAdjusted == true) Color(0xFFD97706) else Color(0xFF0284C7)
                                )
                            } else if (booking.isFullDay) {
                                Text(localizedText("Sehari Penuh • Gantikan KBM", "Full Day • Replaces Class"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                            } else if (booking.overrideKbm) {
                                Text(localizedText("Kurangi KBM Tetap", "Adjusts Regular Class"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                            }
                        }

                        Box(modifier = Modifier.width(colStatus)) {
                            SimlabStatusBadge(text = booking.bookingStatus.labelFor(lang), variant = statusVariant)
                        }
                        Box(modifier = Modifier.width(colPhoto)) {
                            ProofPhotoBadge(hasPhoto = booking.proofPhotoBase64.isNotBlank())
                        }
                        Box(modifier = Modifier.width(colDecider).padding(end = 8.dp)) {
                            Text(booking.decidedByName.ifBlank { "-" }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Row(
                            modifier = Modifier.width(colActions),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canAct && booking.bookingStatus == BookingStatus.PENDING) {
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x2010B981)).clickable { onApprove(booking) }.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Default.Check, contentDescription = SimlabStrings.approve(lang), tint = Color(0xFF10B981), modifier = Modifier.size(13.dp))
                                        Text(SimlabStrings.approve(lang), color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x15EF4444)).clickable { onRejectPrompt(booking) }.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = SimlabStrings.reject(lang), tint = Color(0xFFEF4444), modifier = Modifier.size(13.dp))
                                        Text(SimlabStrings.reject(lang), color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else if (canAct && booking.bookingStatus == BookingStatus.APPROVED) {
                                Box(
                                    modifier = Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(8.dp)).background(Color(0x200284C7)).clickable { onComplete(booking) }.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Default.DoneAll, contentDescription = localizedText("Selesai", "Complete"), tint = Color(0xFF0284C7), modifier = Modifier.size(13.dp))
                                        Text(localizedText("Selesai", "Complete"), color = Color(0xFF0284C7), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x18047857))
                                    .clickable { onViewQr(booking) }
                                    .testTag("btn_booking_table_qr_${booking.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.QrCode2, contentDescription = localizedText("Tiket QR", "QR Ticket"), tint = Color(0xFF047857), modifier = Modifier.size(16.dp))
                            }
                            Box(
                                modifier = Modifier.minimumInteractiveComponentSize().size(34.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).clickable { onViewDetail(booking) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Info, contentDescription = localizedText("Detail", "Details"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                            if (canEditRow) {
                                Box(
                                    modifier = Modifier.minimumInteractiveComponentSize().size(34.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x2014B8A6)).clickable { onEdit(booking) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = SimlabStrings.edit(lang), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                            if (canDeleteRow) {
                                Box(
                                    modifier = Modifier.minimumInteractiveComponentSize().size(34.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x20EF4444)).clickable { onDelete(booking) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = SimlabStrings.delete(lang), tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(if (isFocusMode) 16.dp else 84.dp)) }
            }
        }
    }
}
