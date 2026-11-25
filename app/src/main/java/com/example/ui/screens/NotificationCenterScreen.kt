package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LabNotification
import com.example.data.repository.ReminderPreferences
import com.example.domain.ReminderSummary
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class NotificationFeedFilter(val label: String) {
    ALL("Semua"),
    TEAM("Aktivitas Tim"),
    REMINDERS("Pengingat Lab")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationCenterScreen(
    teamNotifications: List<LabNotification>,
    reminderSummary: ReminderSummary,
    preferences: ReminderPreferences,
    unreadCount: Int,
    onMarkNotificationRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateEntity: (String) -> Unit = {}
) {
    var selectedFilter by remember { mutableStateOf(NotificationFeedFilter.ALL) }
    val reminderAlertCount = reminderSummary.kbmAlerts.size + reminderSummary.loanAlerts.size
    val accentColor = MaterialTheme.colorScheme.primary

    val showTeam = selectedFilter == NotificationFeedFilter.ALL || selectedFilter == NotificationFeedFilter.TEAM
    val showReminders = selectedFilter == NotificationFeedFilter.ALL || selectedFilter == NotificationFeedFilter.REMINDERS

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("notification_center_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "notif_header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SimlabPageHeader(
                    title = "Pusat Notifikasi",
                    trailingContent = if (unreadCount > 0) {
                        {
                            SimlabStatusBadge(
                                text = "$unreadCount Baru",
                                variant = BadgeVariant.INFO
                            )
                        }
                    } else null
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("btn_open_notification_settings")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Suara & Preferensi", fontSize = 12.sp, color = accentColor, fontWeight = FontWeight.SemiBold)
                    }
                    if (unreadCount > 0 || teamNotifications.isNotEmpty() || reminderAlertCount > 0) {
                        TextButton(
                            onClick = onMarkAllRead,
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("btn_mark_all_notifications_read")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tandai Semua Dibaca", fontSize = 12.sp, color = accentColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NotificationFeedFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            NotificationFeedFilter.ALL -> teamNotifications.size + reminderAlertCount
                            NotificationFeedFilter.TEAM -> teamNotifications.size
                            NotificationFeedFilter.REMINDERS -> reminderAlertCount
                        }
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text("${filter.label} ($count)", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("chip_notif_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (showReminders && reminderAlertCount > 0) {
            item(key = "notif_reminder_section") {
                Text(
                    text = "Pengingat ($reminderAlertCount)",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
            items(reminderSummary.kbmAlerts, key = { "kbm_${it.dedupeKey}" }) { alert ->
                val readKey = "rem_${alert.dedupeKey}"
                val isUnread = readKey !in preferences.readNotificationIds
                val labLabel = alert.booking.labName.ifBlank { alert.booking.labId }
                val subject = alert.booking.subjectName.ifBlank { alert.booking.purpose }.ifBlank { "Jadwal KBM" }
                Box(modifier = Modifier.animateItem()) {
                    ReminderFeedCard(
                        title = "KBM Sebentar Lagi • $labLabel",
                        subtitle = "$subject • ${alert.formattedStartCountdown()}",
                        badgeText = "Jadwal KBM",
                        variant = BadgeVariant.INFO,
                        isUnread = isUnread,
                        onClick = {
                            onMarkNotificationRead(readKey)
                            onNavigateEntity("LAB_BOOKING")
                        }
                    )
                }
            }
            items(reminderSummary.loanAlerts, key = { "loan_${it.dedupeKey}" }) { alert ->
                val readKey = "rem_${alert.dedupeKey}"
                val isUnread = readKey !in preferences.readNotificationIds
                val labLabel = alert.loan.labName.ifBlank { alert.loan.labId }
                val prefix = if (alert.isOverdue) "Terlambat" else "Jatuh Tempo"
                Box(modifier = Modifier.animateItem()) {
                    ReminderFeedCard(
                        title = "$prefix Pengembalian • $labLabel",
                        subtitle = "${alert.loan.borrowerName} (${alert.totalItemCount} item) • ${alert.formattedUrgency()}",
                        badgeText = if (alert.isOverdue) "Terlambat" else "Pinjam Alat",
                        variant = if (alert.isOverdue) BadgeVariant.DANGER else BadgeVariant.WARNING,
                        isUnread = isUnread,
                        onClick = {
                            onMarkNotificationRead(readKey)
                            onNavigateEntity("EQUIPMENT_LOAN")
                        }
                    )
                }
            }
        }

        if (showTeam && teamNotifications.isNotEmpty()) {
            item(key = "notif_team_section") {
                Text(
                    text = "Aktivitas Tim (${teamNotifications.size})",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
            items(teamNotifications, key = { it.id.ifBlank { "${it.actorId}_${it.entityId}_${it.summary.hashCode()}" } }) { notif ->
                val createdMs = notif.createdAt?.toDate()?.time
                val isUnread = notif.id.isNotBlank() &&
                    notif.id !in preferences.readNotificationIds &&
                    (preferences.markAllReadBeforeMs <= 0L || (createdMs ?: Long.MAX_VALUE) > preferences.markAllReadBeforeMs)
                Box(modifier = Modifier.animateItem()) {
                    TeamNotificationCard(
                        notification = notif,
                        isUnread = isUnread,
                        onClick = {
                            if (notif.id.isNotBlank()) {
                                onMarkNotificationRead(notif.id)
                            }
                            onNavigateEntity(notif.entityType)
                        }
                    )
                }
            }
        }

        val hasAnyVisible = (showReminders && reminderAlertCount > 0) || (showTeam && teamNotifications.isNotEmpty())
        if (!hasAnyVisible) {
            item(key = "notif_empty") {
                SimlabEmptyState(
                    icon = Icons.Default.NotificationsNone,
                    title = "Belum Ada Notifikasi",
                    subtitle = "Belum ada aktivitas tim atau pengingat."
                )
            }
        }

        item(key = "notif_bottom") { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun TeamNotificationCard(
    notification: LabNotification,
    isUnread: Boolean,
    onClick: () -> Unit
) {
    val actionVariant = when (notification.action.uppercase()) {
        LabNotification.ACTION_CREATE -> BadgeVariant.SUCCESS
        LabNotification.ACTION_DELETE -> BadgeVariant.DANGER
        else -> BadgeVariant.WARNING
    }
    val labLabel = notification.labName.ifBlank { notification.labId }.ifBlank { "Lab" }
    val timeLabel = remember(notification.createdAt) {
        formatNotificationTime(notification.createdAt?.toDate()?.time)
    }
    val accentColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isUnread) accentColor.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
            )
            .border(
                width = 1.dp,
                color = if (isUnread) accentColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("team_notif_card_${notification.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isUnread) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                    }
                    SimlabStatusBadge(text = notification.actionLabel, variant = actionVariant)
                    SimlabStatusBadge(text = notification.entityLabel, variant = BadgeVariant.INFO)
                    SimlabStatusBadge(text = labLabel, variant = BadgeVariant.PURPLE)
                }
                Text(
                    text = timeLabel,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "${notification.actorName.ifBlank { "Pengelola Lab" }} (${notification.actorRoleLabel})",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = notification.summary.ifBlank { "${notification.actionLabel} ${notification.entityLabel} di $labLabel" },
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReminderFeedCard(
    title: String,
    subtitle: String,
    badgeText: String,
    variant: BadgeVariant,
    isUnread: Boolean,
    onClick: () -> Unit
) {
    val accentColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isUnread) accentColor.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (isUnread) accentColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (variant == BadgeVariant.INFO) Icons.Default.Schedule else Icons.Default.NotificationsActive,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SimlabStatusBadge(text = badgeText, variant = variant)
                if (isUnread) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(accentColor))
                }
            }
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val NOTIF_DATE_FORMAT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("id-ID"))
}

private fun formatNotificationTime(millis: Long?): String {
    if (millis == null || millis <= 0L) return "Baru saja"
    val diffMs = (System.currentTimeMillis() - millis).coerceAtLeast(0L)
    val diffMin = diffMs / 60_000L
    return when {
        diffMin < 1L -> "Baru saja"
        diffMin < 60L -> "$diffMin mnt lalu"
        diffMin < 24L * 60L -> "${diffMin / 60L} jam lalu"
        else -> NOTIF_DATE_FORMAT.get()?.format(Date(millis)) ?: "Baru saja"
    }
}
