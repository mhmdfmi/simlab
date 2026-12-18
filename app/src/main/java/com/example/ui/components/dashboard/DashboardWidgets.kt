package com.example.ui.components.dashboard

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.AnnouncementPriority
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.GlobalAnnouncement
import com.example.data.repository.shared.CloudSyncState
import com.example.data.repository.shared.CloudSyncStatus
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.domain.booking.ReminderSummary
import com.example.ui.navigation.SimlabNavDestination
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.ui.theme.scopeSummaryFor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabEqualHeightRow
import com.example.ui.components.shared.SimlabStatusBadge

@Composable
fun DashboardAnnouncementsSection(
    announcements: List<GlobalAnnouncement>,
    isCreatorWeb: Boolean,
    onDismissAnnouncement: (String) -> Unit,
    onManageAnnouncements: () -> Unit
) {
    val lang = LocalAppLanguage.current
    if (announcements.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        announcements.take(3).forEach { ann ->
            val (accent, badgeVariant) = when (ann.priorityEnum) {
                AnnouncementPriority.URGENT -> Color(0xFFDC2626) to BadgeVariant.DANGER
                AnnouncementPriority.WARNING -> Color(0xFFD97706) to BadgeVariant.WARNING
                AnnouncementPriority.INFO -> Color(0xFF0284C7) to BadgeVariant.INFO
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.09f))
                    .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .testTag("dashboard_announcement_${ann.id}")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (ann.isPinned) Icons.Default.PushPin else Icons.Default.Campaign,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = ann.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            SimlabStatusBadge(text = ann.priorityEnum.labelFor(lang), variant = badgeVariant)
                        }
                        if (!ann.isPinned) {
                            IconButton(
                                onClick = { onDismissAnnouncement(ann.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = SimlabStrings.close(lang),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = ann.message,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                    if (isCreatorWeb) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onManageAnnouncements) {
                                Text(localizedText("Kelola Pengumuman", "Manage Broadcasts"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardLowStockConsumablesCard(
    lowStockItems: List<ConsumableItem>,
    onOpenConsumables: () -> Unit
) {
    val lang = LocalAppLanguage.current
    if (lowStockItems.isEmpty()) return
    val outCount = lowStockItems.count { it.isOutOfStock }
    val accent = if (outCount > 0) Color(0xFFDC2626) else Color(0xFFD97706)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.09f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenConsumables)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("card_dashboard_low_consumables"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Cable, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = localizedText(
                    "${lowStockItems.size} ${SimlabStrings.consumables(lang)} Menipis / Habis",
                    "${lowStockItems.size} Low / Out-of-Stock ${SimlabStrings.consumables(lang)}"
                ),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = lowStockItems.take(3).joinToString(", ") { "${it.name} (${it.currentStock} ${it.unit})" },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = SimlabStrings.consumables(lang),
            tint = accent
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardReminderBannerCard(
    reminderSummary: ReminderSummary,
    onNavigate: (SimlabNavDestination) -> Unit
) {
    if (!reminderSummary.hasAnyAlert) return
    val lang = LocalAppLanguage.current
    val hasOverdue = reminderSummary.overdueLoanCount > 0 || reminderSummary.overdueMaintenanceCount > 0
    val accent = if (hasOverdue) Color(0xFFEF4444) else Color(0xFFF59E0B)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.09f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("dashboard_reminder_banner")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text(
                            text = if (hasOverdue) {
                                localizedText("Pengingat Jatuh Tempo & Jadwal", "Overdue & Upcoming Reminders")
                            } else {
                                localizedText("Pengingat Operasional Terdekat", "Upcoming Operational Reminders")
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = buildList {
                                add(
                                    SimlabStrings.pick(
                                        lang,
                                        "${reminderSummary.loanAlerts.size} jatuh tempo ${SimlabStrings.equipmentLoans(lang).lowercase()}",
                                        "${reminderSummary.loanAlerts.size} due loans"
                                    )
                                )
                                add(
                                    SimlabStrings.pick(
                                        lang,
                                        "${reminderSummary.kbmAlerts.size} KBM segera mulai",
                                        "${reminderSummary.kbmAlerts.size} upcoming classes"
                                    )
                                )
                                if (reminderSummary.maintenanceAlerts.isNotEmpty()) {
                                    add(
                                        SimlabStrings.pick(
                                            lang,
                                            "${reminderSummary.maintenanceAlerts.size} jadwal ${SimlabStrings.maintenance(lang).lowercase()}",
                                            "${reminderSummary.maintenanceAlerts.size} maintenance tasks"
                                        )
                                    )
                                }
                            }.joinToString(" • "),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SimlabStatusBadge(
                    text = "${reminderSummary.totalCount} Info",
                    variant = if (hasOverdue) BadgeVariant.DANGER else BadgeVariant.WARNING
                )
            }

            reminderSummary.loanAlerts.take(2).forEach { alert ->
                Text(
                    text = "• ${SimlabStrings.equipmentLoans(lang)} (${alert.loan.borrowerName}, ${alert.loan.labId}): ${alert.formattedUrgency(lang)}",
                    fontSize = 11.sp,
                    color = if (alert.isOverdue) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (alert.isOverdue) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            reminderSummary.kbmAlerts.take(2).forEach { alert ->
                val title = alert.booking.subjectName.ifBlank { alert.booking.purpose }
                Text(
                    text = "• KBM ${alert.booking.labId} ($title): ${alert.formattedStartCountdown(lang)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            reminderSummary.maintenanceAlerts.take(2).forEach { alert ->
                Text(
                    text = "• ${SimlabStrings.maintenance(lang)} (${alert.task.scopeSummaryFor(lang)}): ${alert.formattedUrgency(lang)}",
                    fontSize = 11.sp,
                    color = if (alert.isOverdue) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (alert.isOverdue) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (reminderSummary.loanAlerts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onNavigate(SimlabNavDestination.LOAN) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("btn_reminder_go_loan")
                    ) {
                        Text(localizedText("Cek Peminjaman Alat", "Check Loans"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (reminderSummary.kbmAlerts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onNavigate(SimlabNavDestination.SCHEDULE) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("btn_reminder_go_schedule")
                    ) {
                        Text(localizedText("Lihat Jadwal Lab", "View Schedule"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (reminderSummary.maintenanceAlerts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onNavigate(SimlabNavDestination.MAINTENANCE) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("btn_reminder_go_maintenance")
                    ) {
                        Text(localizedText("Cek Perawatan", "Check Maintenance"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardInfrastructureMonitorSection(
    deviceModel: String,
    androidVersion: String,
    memoryInfo: String,
    storageInfo: String,
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    pushConfig: PushDispatcherConfig = PushDispatcherConfig(),
    timeZoneTag: String = "WIB",
    onOpenStorageSync: () -> Unit = {}
) {
    val lang = LocalAppLanguage.current
    val statusColor = when (cloudSyncStatus.state) {
        CloudSyncState.ONLINE_SYNCED -> Color(0xFF10B981)
        CloudSyncState.SYNCING_PENDING_WRITES -> Color(0xFFF59E0B)
        CloudSyncState.OFFLINE_CACHE -> Color(0xFFF97316)
        CloudSyncState.SERVER_ERROR -> Color(0xFFEF4444)
    }
    val statusHeaderLabel = when (cloudSyncStatus.state) {
        CloudSyncState.ONLINE_SYNCED -> SimlabStrings.pick(lang, "Online", "Online")
        CloudSyncState.SYNCING_PENDING_WRITES -> SimlabStrings.pick(
            lang,
            "Sinkronisasi (${cloudSyncStatus.pendingWriteCountEstimate.coerceAtLeast(1)})",
            "Syncing (${cloudSyncStatus.pendingWriteCountEstimate.coerceAtLeast(1)})"
        )
        CloudSyncState.OFFLINE_CACHE -> SimlabStrings.pick(lang, "Offline (Cache)", "Offline (Cache)")
        CloudSyncState.SERVER_ERROR -> SimlabStrings.pick(lang, "Gangguan Server", "Sync Issue")
    }
    val cloudCardHeadline = when (cloudSyncStatus.state) {
        CloudSyncState.ONLINE_SYNCED -> SimlabStrings.pick(lang, "Realtime Tersinkron", "Realtime Synced")
        CloudSyncState.SYNCING_PENDING_WRITES -> SimlabStrings.pick(
            lang,
            "Mengunggah ${cloudSyncStatus.pendingWriteCountEstimate.coerceAtLeast(1)} perubahan",
            "Uploading ${cloudSyncStatus.pendingWriteCountEstimate.coerceAtLeast(1)} changes"
        )
        CloudSyncState.OFFLINE_CACHE -> if (cloudSyncStatus.pendingWriteCountEstimate > 0) {
            SimlabStrings.pick(
                lang,
                "Offline • ${cloudSyncStatus.pendingWriteCountEstimate} antrean",
                "Offline • ${cloudSyncStatus.pendingWriteCountEstimate} queued"
            )
        } else {
            SimlabStrings.pick(lang, "Mode Cache Lokal", "Local Cache Mode")
        }
        CloudSyncState.SERVER_ERROR -> SimlabStrings.pick(lang, "Menunggu Koneksi", "Waiting for Cloud")
    }
    val cloudIcon = when (cloudSyncStatus.state) {
        CloudSyncState.ONLINE_SYNCED -> Icons.Default.CloudDone
        CloudSyncState.SYNCING_PENDING_WRITES -> Icons.Default.CloudSync
        CloudSyncState.OFFLINE_CACHE, CloudSyncState.SERVER_ERROR -> Icons.Default.CloudOff
    }
    val lastSyncLabel = if (cloudSyncStatus.lastServerSyncAtMs > 0L) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        "${fmt.format(Date(cloudSyncStatus.lastServerSyncAtMs))} $timeZoneTag"
    } else {
        SimlabStrings.pick(lang, "Cache Lokal", "Local Cache")
    }
    val pushLabel = if (pushConfig.isConfigured) {
        SimlabStrings.pick(lang, "Push Aktif", "Push Ready")
    } else {
        SimlabStrings.pick(lang, "Push Lokal", "Local Push")
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(statusColor, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = localizedText("Status Sistem", "System Status"),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = statusHeaderLabel,
                fontSize = 10.sp,
                color = statusColor,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("text_dashboard_system_status")
            )
        }

        SimlabEqualHeightRow(horizontalSpacing = 8.dp) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(localizedText("Perangkat", "Device"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = deviceModel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = androidVersion,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$memoryInfo • $storageInfo",
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenStorageSync)
                    .padding(12.dp)
                    .testTag("card_dashboard_cloud_sync")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(cloudIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cloud Sync", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = localizedText("Kelola Sinkronisasi", "Manage Sync"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = cloudCardHeadline,
                        fontSize = 10.5.sp,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Firestore • $lastSyncLabel",
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pushLabel,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun DashboardAnalyticsShortcutCard(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x140284C7))
            .border(1.dp, Color(0xFF0284C7).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("card_dashboard_analytics_shortcut")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0284C7).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Analytics, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = localizedText("Analitik Lab", "Lab Analytics"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = localizedText("Pemakaian Ruang Lab & kondisi aset", "Lab Room utilization & asset condition"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0284C7).copy(alpha = 0.18f))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(localizedText("Grafik", "Charts"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = localizedText("Buka Analitik", "Open Analytics"), tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
fun ClearDummyPromptCard(onClickClear: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x10EF4444))
            .border(1.dp, Color(0x30EF4444), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color(0x20EF4444), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                }
                Column {
                    Text(localizedText("Data Demo", "Demo Data"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                    Text(
                        text = localizedText("Hapus data contoh (akun & Ruang Lab aman)", "Clear sample data (accounts & Lab Rooms preserved)"),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onClickClear,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text(localizedText("Bersihkan", "Clear"), fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun ClearDummyConfirmationDialog(
    isCleaningDummy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val lang = LocalAppLanguage.current
    AlertDialog(
        onDismissRequest = { if (!isCleaningDummy) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444))
                Text(localizedText("Bersihkan Data Demo?", "Clear Demo Data?"), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    localizedText(
                        "Tindakan ini akan menghapus permanen di Cloud Firestore seluruh data contoh pada:",
                        "This action permanently removes all sample data from Cloud Firestore in:"
                    ),
                    fontSize = 13.sp
                )
                Text(localizedText("• Aset & Inventaris contoh", "• Sample Assets & Inventory"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(localizedText("• Jadwal Lab & Peminjaman Lab contoh", "• Sample Lab Schedules & Lab Bookings"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(localizedText("• Riwayat Peminjaman Alat contoh", "• Sample Equipment Loans"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(localizedText("• Laporan Kerusakan contoh", "• Sample Damage Reports"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(localizedText("• Dokumen & Berkas contoh", "• Sample Documents & Files"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = localizedText(
                        "Catatan: Tombol pembersihan ini hanya digunakan satu kali dan status pembersihan akan sinkron untuk semua akun.",
                        "Note: This one-time action syncs across all accounts."
                    ),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFEF4444)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x1510B981))
                        .padding(10.dp)
                ) {
                    Text(
                        text = localizedText(
                            "PERLINDUNGAN KEAMANAN: Akun Creator Web permanen, seluruh akun pengguna, serta data Ruang Lab TETAP AMAN & TIDAK DIHAPUS.",
                            "SAFETY GUARD: Permanent Creator Web accounts, user profiles, and Lab Room master records remain UNTOUCHED."
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TealLight
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isCleaningDummy,
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) {
                Text(if (isCleaningDummy) localizedText("Membersihkan...", "Clearing...") else localizedText("Ya, Bersihkan Data Demo", "Yes, Clear Demo Data"))
            }
        },
        dismissButton = {
            TextButton(enabled = !isCleaningDummy, onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}
