package com.example.ui.screens.notification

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
import com.example.data.model.documents.LabNotification
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.notification.ReminderPreferences
import com.example.domain.booking.ReminderSummary
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.actionLabelFor
import com.example.ui.theme.actorRoleLabelFor
import com.example.ui.theme.audienceBadgeLabelFor
import com.example.ui.theme.entityLabelFor
import com.example.ui.theme.scopeSummaryFor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class NotificationFeedFilter {
    ALL,
    TEAM,
    REMINDERS;

    fun labelFor(lang: AppLanguage): String = when (this) {
        ALL -> SimlabStrings.all(lang)
        TEAM -> SimlabStrings.pick(lang, "Aktivitas Tim", "Team Activity")
        REMINDERS -> SimlabStrings.pick(lang, "Pengingat Lab", "Lab Reminders")
    }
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
    onNavigateEntity: (String) -> Unit = {},
    currentUserId: String = ""
) {
    val lang = LocalAppLanguage.current
    var selectedFilter by remember { mutableStateOf(NotificationFeedFilter.ALL) }
    val reminderAlertCount = reminderSummary.kbmAlerts.size +
        reminderSummary.loanAlerts.size +
        reminderSummary.maintenanceAlerts.size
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
                    title = SimlabStrings.notifications(lang),
                    trailingContent = if (unreadCount > 0) {
                        {
                            SimlabStatusBadge(
                                text = SimlabStrings.pick(lang, "$unreadCount Baru", "$unreadCount New"),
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
                        Text(
                            SimlabStrings.pick(lang, "Suara & Preferensi", "Sound & Preferences"),
                            fontSize = 12.sp,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold
                        )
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
                            Text(
                                SimlabStrings.pick(lang, "Tandai Semua Dibaca", "Mark All as Read"),
                                fontSize = 12.sp,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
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
                            label = { Text("${filter.labelFor(lang)} ($count)", fontSize = 11.sp) },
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
                    text = SimlabStrings.pick(lang, "Pengingat ($reminderAlertCount)", "Reminders ($reminderAlertCount)"),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
            items(reminderSummary.kbmAlerts, key = { "kbm_${it.dedupeKey}" }) { alert ->
                val readKey = "rem_${alert.dedupeKey}"
                val isUnread = !preferences.isLocalAlertRead(readKey)
                val labLabel = alert.booking.labName.ifBlank { alert.booking.labId }
                val subject = alert.booking.subjectName.ifBlank { alert.booking.purpose }.ifBlank {
                    SimlabStrings.pick(lang, "Jadwal KBM", "Class Schedule")
                }
                Box(modifier = Modifier.animateItem()) {
                    ReminderFeedCard(
                        title = SimlabStrings.pick(lang, "KBM Sebentar Lagi • $labLabel", "Class Starting Soon • $labLabel"),
                        subtitle = "$subject • ${alert.formattedStartCountdown(lang)}",
                        badgeText = SimlabStrings.pick(lang, "Jadwal KBM", "Class Schedule"),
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
                val isUnread = !preferences.isLocalAlertRead(readKey)
                val labLabel = alert.loan.labName.ifBlank { alert.loan.labId }
                val titlePrefix = if (alert.isOverdue) {
                    SimlabStrings.pick(lang, "Terlambat Pengembalian", "Overdue Return")
                } else {
                    SimlabStrings.pick(lang, "Jatuh Tempo Pengembalian", "Return Due Soon")
                }
                val itemSuffix = SimlabStrings.pick(lang, "item", if (alert.totalItemCount == 1) "item" else "items")
                Box(modifier = Modifier.animateItem()) {
                    ReminderFeedCard(
                        title = "$titlePrefix • $labLabel",
                        subtitle = "${alert.loan.borrowerName} (${alert.totalItemCount} $itemSuffix) • ${alert.formattedUrgency(lang)}",
                        badgeText = if (alert.isOverdue) {
                            SimlabStrings.pick(lang, "Terlambat", "Overdue")
                        } else {
                            SimlabStrings.equipmentLoans(lang)
                        },
                        variant = if (alert.isOverdue) BadgeVariant.DANGER else BadgeVariant.WARNING,
                        isUnread = isUnread,
                        onClick = {
                            onMarkNotificationRead(readKey)
                            onNavigateEntity("EQUIPMENT_LOAN")
                        }
                    )
                }
            }
            items(reminderSummary.maintenanceAlerts, key = { "maint_${it.dedupeKey}" }) { alert ->
                val readKey = "rem_${alert.dedupeKey}"
                val isUnread = !preferences.isLocalAlertRead(readKey)
                val labLabel = alert.task.labName.ifBlank { alert.task.labId }
                val prefix = if (alert.isOverdue) {
                    SimlabStrings.pick(lang, "Lewat Jadwal", "Overdue")
                } else {
                    SimlabStrings.pick(lang, "Jadwal ${SimlabStrings.maintenance(lang)}", "${SimlabStrings.maintenance(lang)} Schedule")
                }
                Box(modifier = Modifier.animateItem()) {
                    ReminderFeedCard(
                        title = "$prefix • $labLabel",
                        subtitle = "${alert.task.title} • ${alert.task.scopeSummaryFor(lang)} • ${alert.formattedUrgency(lang)}",
                        badgeText = if (alert.isOverdue) {
                            SimlabStrings.pick(lang, "Lewat Jadwal", "Overdue")
                        } else {
                            SimlabStrings.maintenance(lang)
                        },
                        variant = if (alert.isOverdue) BadgeVariant.DANGER else BadgeVariant.WARNING,
                        isUnread = isUnread,
                        onClick = {
                            onMarkNotificationRead(readKey)
                            onNavigateEntity("MAINTENANCE_TASK")
                        }
                    )
                }
            }
        }

        if (showTeam && teamNotifications.isNotEmpty()) {
            item(key = "notif_team_section") {
                Text(
                    text = SimlabStrings.pick(lang, "Aktivitas Tim (${teamNotifications.size})", "Team Activity (${teamNotifications.size})"),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
            items(teamNotifications, key = { it.id.ifBlank { "${it.actorId}_${it.entityId}_${it.summary.hashCode()}" } }) { notif ->
                val isUnread = notif.id.isNotBlank() &&
                    !notif.isReadForUser(
                        userId = currentUserId,
                        localReadTimestamps = preferences.readNotificationTimestamps,
                        localReadIds = preferences.readNotificationIds,
                        markAllReadBeforeMs = preferences.markAllReadBeforeMs
                    )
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
                    title = SimlabStrings.pick(lang, "Belum Ada Notifikasi", "No Notifications Yet"),
                    subtitle = SimlabStrings.pick(lang, "Belum ada aktivitas tim atau pengingat.", "No team activity or reminders yet.")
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
    val lang = LocalAppLanguage.current
    val actionVariant = when (notification.action.uppercase()) {
        LabNotification.ACTION_CREATE -> BadgeVariant.SUCCESS
        LabNotification.ACTION_DELETE -> BadgeVariant.DANGER
        else -> BadgeVariant.WARNING
    }
    val labLabel = notification.labName.ifBlank { notification.labId }.ifBlank { SimlabStrings.labRoom(lang) }
    val timeLabel = remember(notification.createdAt, lang) {
        formatNotificationTime(notification.createdAt?.toDate()?.time, lang)
    }
    val actionLbl = notification.actionLabelFor(lang)
    val audienceLbl = notification.audienceBadgeLabelFor(lang)
    val primaryBadgeLbl = audienceLbl ?: actionLbl
    val primaryBadgeVariant = when (notification.audienceRole.trim().uppercase()) {
        LabNotification.AUDIENCE_APPROVAL -> BadgeVariant.WARNING
        LabNotification.AUDIENCE_APPROVAL_OPTIONAL -> BadgeVariant.INFO
        LabNotification.AUDIENCE_FILTER -> BadgeVariant.PURPLE
        LabNotification.AUDIENCE_INFO -> BadgeVariant.INFO
        else -> actionVariant
    }
    val entityLbl = notification.entityLabelFor(lang)
    val roleLbl = notification.actorRoleLabelFor(lang)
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
                    SimlabStatusBadge(text = primaryBadgeLbl, variant = primaryBadgeVariant)
                    SimlabStatusBadge(text = entityLbl, variant = BadgeVariant.INFO)
                    SimlabStatusBadge(text = labLabel, variant = BadgeVariant.PURPLE)
                }
                Text(
                    text = timeLabel,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "${notification.actorName.ifBlank { SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager") }} ($roleLbl)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = notification.summary.ifBlank {
                    SimlabStrings.pick(lang, "$actionLbl $entityLbl di $labLabel", "$actionLbl $entityLbl in $labLabel")
                },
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

private val NOTIF_DATE_FORMAT_ID = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("id-ID"))
}

private val NOTIF_DATE_FORMAT_EN = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd MMM HH:mm", Locale.ENGLISH)
}

private fun formatNotificationTime(millis: Long?, lang: AppLanguage): String {
    val justNow = SimlabStrings.pick(lang, "Baru saja", "Just now")
    if (millis == null || millis <= 0L) return justNow
    val diffMs = (System.currentTimeMillis() - millis).coerceAtLeast(0L)
    val diffMin = diffMs / 60_000L
    return when {
        diffMin < 1L -> justNow
        diffMin < 60L -> SimlabStrings.pick(lang, "$diffMin mnt lalu", "${diffMin}m ago")
        diffMin < 24L * 60L -> SimlabStrings.pick(lang, "${diffMin / 60L} jam lalu", "${diffMin / 60L}h ago")
        else -> {
            val fmt = if (lang == AppLanguage.ENGLISH) NOTIF_DATE_FORMAT_EN.get() else NOTIF_DATE_FORMAT_ID.get()
            fmt?.format(Date(millis)) ?: justNow
        }
    }
}
