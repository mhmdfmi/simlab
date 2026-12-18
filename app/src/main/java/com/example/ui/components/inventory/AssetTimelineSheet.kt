package com.example.ui.components.inventory

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AuditLog
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.shared.AppLanguage
import com.example.domain.inventory.AssetStockPolicy
import com.example.domain.inventory.AssetTimelineAggregator
import com.example.domain.inventory.TimelineEventCategory
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabStatusBadge

@Composable
fun AssetTimelineSheet(
    asset: Asset,
    loans: List<EquipmentLoan>,
    reports: List<DamageReport>,
    maintenanceTasks: List<MaintenanceTask>,
    workstations: List<WorkstationUnit>,
    auditLogs: List<AuditLog>,
    opnameSessions: List<StockOpnameSession>,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    var selectedCategory by remember { mutableStateOf(TimelineEventCategory.ALL) }

    val allEvents = remember(asset, loans, reports, maintenanceTasks, workstations, auditLogs, opnameSessions, lang) {
        AssetTimelineAggregator.aggregate(
            asset = asset,
            loans = loans,
            reports = reports,
            maintenanceTasks = maintenanceTasks,
            workstations = workstations,
            auditLogs = auditLogs,
            opnameSessions = opnameSessions,
            lang = lang
        )
    }

    val filteredEvents = remember(allEvents, selectedCategory) {
        if (selectedCategory == TimelineEventCategory.ALL) allEvents
        else allEvents.filter { it.category == selectedCategory }
    }

    val dateFormatter = remember(lang) {
        val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
        SimpleDateFormat("dd MMM yyyy, HH:mm", locale)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Timeline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                text = "${SimlabStrings.assetTimeline360(lang)} • ${asset.name}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${asset.code} • ${SimlabStrings.labRoom(lang)} ${asset.labId} • ${allEvents.size} ${localizedText("jejak aktivitas", "events")}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_timeline_sheet")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = SimlabStrings.close(lang))
                    }
                }

                val usable = AssetStockPolicy.usableUnits(asset)
                val avail = AssetStockPolicy.effectiveAvailableStock(asset, loans)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = localizedText(
                            "Ringkasan Stok: $avail tersedia / $usable siap pakai / ${asset.totalStock} total",
                            "Stock Summary: $avail available / $usable usable / ${asset.totalStock} total"
                        ),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimelineEventCategory.entries.forEach { cat ->
                        val cnt = if (cat == TimelineEventCategory.ALL) allEvents.size
                        else allEvents.count { it.category == cat }
                        ConditionFilterChip(
                            label = cat.label(lang),
                            count = cnt,
                            isSelected = selectedCategory == cat,
                            onClick = { selectedCategory = cat }
                        )
                    }
                }

                if (filteredEvents.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SimlabEmptyState(
                            icon = Icons.Default.History,
                            title = localizedText("Belum Ada Riwayat Tercatat", "No History Recorded Yet"),
                            subtitle = localizedText(
                                "Jejak peminjaman alat, laporan kerusakan, perawatan, unit PC, opname, dan audit akan muncul di sini secara otomatis.",
                                "Equipment loans, damage reports, maintenance, workstation units, opname, and audit events appear here automatically."
                            )
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredEvents, key = { it.id }) { ev ->
                            val (tint, icon, variant) = when (ev.category) {
                                TimelineEventCategory.LOAN -> Triple(Color(0xFF0284C7), Icons.Default.Handyman, BadgeVariant.INFO)
                                TimelineEventCategory.DAMAGE -> Triple(Color(0xFFDC2626), Icons.Default.ReportProblem, BadgeVariant.DANGER)
                                TimelineEventCategory.MAINTENANCE -> Triple(Color(0xFFD97706), Icons.Default.Build, BadgeVariant.WARNING)
                                TimelineEventCategory.WORKSTATION -> Triple(Color(0xFF059669), Icons.Default.Computer, BadgeVariant.SUCCESS)
                                TimelineEventCategory.AUDIT, TimelineEventCategory.ALL -> Triple(Color(0xFF7C3AED), Icons.Default.History, BadgeVariant.PURPLE)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(tint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = ev.title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        SimlabStatusBadge(text = ev.badgeText, variant = variant)
                                    }
                                    if (ev.subtitle.isNotBlank()) {
                                        Text(
                                            text = ev.subtitle,
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 16.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (ev.timestampMs > 0L) dateFormatter.format(Date(ev.timestampMs)) else "-",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (ev.actorName.isNotBlank()) {
                                            Text(
                                                text = ev.actorName,
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
