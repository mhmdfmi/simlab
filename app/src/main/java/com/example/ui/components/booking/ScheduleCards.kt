package com.example.ui.components.booking

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizeDayName
import com.example.ui.theme.localizeScheduleAdjustment
import com.example.ui.theme.localizedText
import com.example.util.EffectiveKbmEntry
import com.example.util.ScheduleTimeUtils
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EffectiveKbmCardItem(
    entry: EffectiveKbmEntry,
    canEdit: Boolean,
    canSwapClass: Boolean,
    canDelete: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onSwapClass: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val booking = entry.masterBooking
    val borderColor = when {
        entry.isCompletelyReplaced -> Color(0xFFEF4444).copy(alpha = 0.45f)
        entry.wasAdjusted -> Color(0xFFF59E0B).copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(TealDark.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = booking.dayOfWeek.ifBlank { localizedText("Hari Kerja", "Workday") }.let { localizeDayName(it, lang) },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = TealDark,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (entry.isCompletelyReplaced) {
                            Text(
                                text = entry.originalWindow?.format() ?: booking.lessonHour,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.LineThrough,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = entry.effectiveSegments.joinToString(", ") { "${it.format()} WIB" },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (entry.wasAdjusted) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when {
                            entry.isCompletelyReplaced -> SimlabStatusBadge(text = localizedText("Digantikan", "Replaced"), variant = BadgeVariant.DANGER)
                            entry.wasAdjusted -> SimlabStatusBadge(text = localizedText("Disesuaikan", "Adjusted"), variant = BadgeVariant.WARNING)
                            else -> SimlabStatusBadge(text = localizedText("KBM Tetap", "Regular Class"), variant = BadgeVariant.PURPLE)
                        }
                        if (canEdit) {
                            IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = localizedText("Edit Jadwal KBM", "Edit Class Schedule"), tint = TealDark, modifier = Modifier.size(17.dp))
                            }
                        }
                        if (canDelete) {
                            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = localizedText("Hapus Jadwal KBM", "Delete Class Schedule"), tint = Color(0xFFEF4444), modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }

                Text(
                    text = booking.subjectName.ifBlank { booking.purpose },
                    color = if (entry.isCompletelyReplaced) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (entry.isCompletelyReplaced) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (entry.wasAdjusted && entry.adjustmentReason.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (entry.isCompletelyReplaced) Color(0x14EF4444) else Color(0x18F59E0B))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = localizeScheduleAdjustment(entry.adjustmentReason, lang),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (entry.isCompletelyReplaced) Color(0xFFDC2626) else Color(0xFFB45309),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val teacher = booking.teacherName.ifBlank { booking.borrowerName }.ifBlank { "-" }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                ) {
                    Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = TealLight, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${booking.labName.ifBlank { booking.labId }} • $teacher",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                CompactClassSwapChip(
                    className = booking.borrowerClass.ifBlank { localizedText("Semua Kelas", "All Classes") },
                    canSwap = canSwapClass,
                    onClick = onSwapClass
                )
            }
        }
    }
}

@Composable
fun SpecialActivityCardItem(
    booking: LabBooking,
    isoDate: String,
    operationalHours: SchoolOperationalHours,
    canEdit: Boolean,
    canSwapClass: Boolean,
    canDelete: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onSwapClass: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val window = ScheduleTimeUtils.extractBookingWindowOnDate(booking, isoDate, operationalHours)
    val timeLabel = when {
        booking.isFullDay -> localizedText("Sehari Penuh (${operationalHours.startTime}-${operationalHours.endTime})", "Full Day (${operationalHours.startTime}-${operationalHours.endTime})")
        window != null -> "${window.format()} WIB"
        else -> booking.lessonHour.ifBlank { localizedText("Terjadwal", "Scheduled") }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x0DF59E0B))
            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    ) {
                        Icon(Icons.Default.EventBusy, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = timeLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB45309),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when {
                            booking.isFullDay -> SimlabStatusBadge(text = localizedText("Sehari Penuh", "Full Day"), variant = BadgeVariant.DANGER)
                            booking.overrideKbm -> SimlabStatusBadge(text = localizedText("Kurangi KBM", "Override Class"), variant = BadgeVariant.WARNING)
                            else -> SimlabStatusBadge(text = booking.bookingStatus.labelFor(lang), variant = BadgeVariant.SUCCESS)
                        }
                        if (canEdit) {
                            IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = localizedText("Edit Kegiatan", "Edit Activity"), tint = TealDark, modifier = Modifier.size(17.dp))
                            }
                        }
                        if (canDelete) {
                            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = localizedText("Hapus Kegiatan", "Delete Activity"), tint = Color(0xFFEF4444), modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }

                Text(
                    text = booking.subjectName.ifBlank { booking.purpose },
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (booking.overrideKbm && booking.transitionMinutes > 0 && !booking.isFullDay) {
                    Text(
                        text = localizedText(
                            "Jeda transisi: +${booking.transitionMinutes} mnt sebelum KBM",
                            "Transition buffer: +${booking.transitionMinutes} min before class"
                        ),
                        fontSize = 10.sp,
                        color = Color(0xFFB45309),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val labLabel = when {
                    booking.labId == "ALL" && booking.majorCode.isNotBlank() && booking.majorCode != Lab.SHARED_MAJOR_CODE ->
                        localizedText("Semua Ruang Lab ${booking.majorCode}", "All ${booking.majorCode} Lab Rooms")
                    booking.labId == "ALL" || booking.applyToAllLabs -> SimlabStrings.allLabRooms(lang)
                    else -> booking.labName.ifBlank { booking.labId }
                }
                Text(
                    text = "$labLabel • ${localizedText("PJ", "PIC")}: ${booking.teacherName.ifBlank { booking.borrowerName }}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )

                CompactClassSwapChip(
                    className = booking.borrowerClass.ifBlank { localizedText("Kegiatan", "Activity") },
                    canSwap = canSwapClass,
                    onClick = onSwapClass
                )
            }
        }
    }
}

