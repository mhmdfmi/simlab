package com.example.ui.screens.procurement

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.repository.shared.AppLanguage
import com.example.ui.components.procurement.formatRupiah
import com.example.ui.components.shared.LocalLabFilterChips
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.StatusRedText
import com.example.ui.theme.labelFor

internal enum class ProcurementTab {
    REQUESTS,
    APPROVAL_QUEUE,
    CREATOR_QUEUE
}

internal enum class DateRangeFilter(val days: Long?) {
    ALL(null),
    LAST_7D(7L),
    LAST_30D(30L)
}

@Composable
internal fun ProcurementRequestsFilterSection(
    lang: AppLanguage,
    statusFilter: ProcurementStatus?,
    priorityFilter: ProcurementPriority?,
    scopedLabs: List<Lab>,
    selectedLocalLabFilter: String?,
    showMultiLabControls: Boolean,
    canExport: Boolean,
    onStatusFilterChange: (ProcurementStatus?) -> Unit,
    onPriorityFilterChange: (ProcurementPriority?) -> Unit,
    onLocalLabFilterChange: (String?) -> Unit,
    onExportClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = statusFilter == null,
            onClick = { onStatusFilterChange(null) },
            label = { Text(SimlabStrings.all(lang), fontSize = 11.5.sp) }
        )
        ProcurementStatus.entries.forEach { st ->
            FilterChip(
                selected = statusFilter == st,
                onClick = { onStatusFilterChange(if (statusFilter == st) null else st) },
                label = { Text(st.labelFor(lang), fontSize = 11.5.sp) }
            )
        }
        LocalLabFilterChips(
            scopedLabs = scopedLabs,
            selectedLabCode = selectedLocalLabFilter,
            showControls = showMultiLabControls,
            onSelectLab = onLocalLabFilterChange,
            testTagPrefix = "chip_procurement"
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = priorityFilter == null,
            onClick = { onPriorityFilterChange(null) },
            label = { Text(SimlabStrings.pick(lang, "Semua Prioritas", "All Priorities"), fontSize = 11.sp) }
        )
        ProcurementPriority.entries.forEach { p ->
            FilterChip(
                selected = priorityFilter == p,
                onClick = { onPriorityFilterChange(if (priorityFilter == p) null else p) },
                label = { Text(p.labelFor(lang), fontSize = 11.sp) }
            )
        }
    }
}

@Composable
internal fun ProcurementApprovalExportRow(
    lang: AppLanguage,
    scopedLabs: List<Lab>,
    selectedLocalLabFilter: String?,
    showMultiLabControls: Boolean,
    canExport: Boolean,
    onLocalLabFilterChange: (String?) -> Unit,
    onExportClick: () -> Unit
) {
    // Export Excel actions are now grouped in the upward Speed Dial FAB.
    if (showMultiLabControls) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LocalLabFilterChips(
                scopedLabs = scopedLabs,
                selectedLabCode = selectedLocalLabFilter,
                showControls = showMultiLabControls,
                onSelectLab = onLocalLabFilterChange,
                testTagPrefix = "chip_procurement_approval"
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProcurementCreatorQueueFilterSection(
    lang: AppLanguage,
    majors: List<SchoolMajor>,
    labs: List<Lab>,
    creatorStatusFilter: ProcurementStatus?,
    creatorDateRange: DateRangeFilter,
    creatorItemTypeFilter: ProcurementItemType?,
    creatorPriorityFilter: ProcurementPriority?,
    creatorMajorFilter: String,
    creatorLabFilter: String,
    filteredCount: Int,
    filteredItemCount: Int,
    filteredEstimate: Long,
    selectedBulkCount: Int,
    isMutating: Boolean,
    onStatusChange: (ProcurementStatus?) -> Unit,
    onDateRangeChange: (DateRangeFilter) -> Unit,
    onItemTypeChange: (ProcurementItemType?) -> Unit,
    onPriorityChange: (ProcurementPriority?) -> Unit,
    onMajorChange: (String) -> Unit,
    onLabChange: (String) -> Unit,
    onExportClick: () -> Unit,
    onBulkAcceptClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = creatorStatusFilter == null,
                onClick = { onStatusChange(null) },
                label = { Text(SimlabStrings.all(lang), fontSize = 11.sp) }
            )
            FilterChip(
                selected = creatorStatusFilter == ProcurementStatus.APPROVED,
                onClick = {
                    onStatusChange(if (creatorStatusFilter == ProcurementStatus.APPROVED) null else ProcurementStatus.APPROVED)
                },
                label = { Text(SimlabStrings.pick(lang, "Menunggu Saring", "Awaiting Screening"), fontSize = 11.sp) }
            )
            FilterChip(
                selected = creatorStatusFilter == ProcurementStatus.SCREENED,
                onClick = {
                    onStatusChange(if (creatorStatusFilter == ProcurementStatus.SCREENED) null else ProcurementStatus.SCREENED)
                },
                label = { Text(ProcurementStatus.SCREENED.labelFor(lang), fontSize = 11.sp) }
            )
            DateRangeFilter.entries.forEach { range ->
                val label = when (range) {
                    DateRangeFilter.ALL -> SimlabStrings.pick(lang, "Semua Tanggal", "All Dates")
                    DateRangeFilter.LAST_7D -> SimlabStrings.pick(lang, "7 Hari", "7 Days")
                    DateRangeFilter.LAST_30D -> SimlabStrings.pick(lang, "30 Hari", "30 Days")
                }
                FilterChip(
                    selected = creatorDateRange == range,
                    onClick = { onDateRangeChange(range) },
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = creatorItemTypeFilter == null,
                onClick = { onItemTypeChange(null) },
                label = { Text(SimlabStrings.pick(lang, "Alat & Bahan", "All Types"), fontSize = 11.sp) }
            )
            ProcurementItemType.entries.forEach { t ->
                FilterChip(
                    selected = creatorItemTypeFilter == t,
                    onClick = { onItemTypeChange(if (creatorItemTypeFilter == t) null else t) },
                    label = { Text(t.labelFor(lang), fontSize = 11.sp) }
                )
            }
            ProcurementPriority.entries.forEach { p ->
                FilterChip(
                    selected = creatorPriorityFilter == p,
                    onClick = { onPriorityChange(if (creatorPriorityFilter == p) null else p) },
                    label = { Text(p.labelFor(lang), fontSize = 11.sp) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = creatorMajorFilter == "ALL",
                onClick = { onMajorChange("ALL") },
                label = { Text(SimlabStrings.pick(lang, "Semua Jurusan", "All Majors"), fontSize = 11.sp) }
            )
            majors.forEach { major ->
                val code = major.code.trim().uppercase()
                if (code.isNotBlank()) {
                    FilterChip(
                        selected = creatorMajorFilter == code,
                        onClick = { onMajorChange(if (creatorMajorFilter == code) "ALL" else code) },
                        label = { Text(code, fontSize = 11.sp) }
                    )
                }
            }
            if (labs.size > 1) {
                FilterChip(
                    selected = creatorLabFilter == "ALL",
                    onClick = { onLabChange("ALL") },
                    label = { Text(SimlabStrings.pick(lang, "Semua Lab", "All Labs"), fontSize = 11.sp) }
                )
                labs.forEach { lab ->
                    FilterChip(
                        selected = creatorLabFilter == lab.code,
                        onClick = { onLabChange(if (creatorLabFilter == lab.code) "ALL" else lab.code) },
                        label = { Text(lab.code, fontSize = 11.sp) }
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(primary.copy(alpha = 0.08f))
                .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "$filteredCount pengajuan • $filteredItemCount item",
                        "$filteredCount requests • $filteredItemCount items"
                    ),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formatRupiah(filteredEstimate),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
            }
            if (selectedBulkCount > 0) {
                Button(
                    enabled = !isMutating,
                    onClick = onBulkAcceptClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_bulk_accept_procurement")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        SimlabStrings.pick(
                            lang,
                            "Terima semua item ($selectedBulkCount)",
                            "Accept all items ($selectedBulkCount)"
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProcurementAccessDeniedCard(
    lang: AppLanguage,
    reduceMotion: Boolean,
    onRetry: () -> Unit
) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(if (reduceMotion) 0 else 200)),
        exit = fadeOut(tween(if (reduceMotion) 0 else 150))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(StatusRedBg)
                .border(1.dp, StatusRedText.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(16.dp)
                .testTag("procurement_access_denied_card"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = SimlabStrings.pick(
                        lang,
                        "Peringatan akses ditolak",
                        "Access denied warning"
                    ),
                    tint = StatusRedText,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Akses Data Pengajuan Ditolak",
                        "Procurement Access Denied"
                    ),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusRedText
                )
            }
            Text(
                text = SimlabStrings.pick(
                    lang,
                    "Server menolak akses data Pengajuan. Kemungkinan aturan keamanan Firestore versi 3.4.3 belum dipublikasikan. Hubungi admin sistem.",
                    "The server denied access to Procurement data. Firestore security rules v3.4.3 may not be published yet. Contact your system administrator."
                ),
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusRedText,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_retry_procurement_access")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = SimlabStrings.pick(lang, "Coba lagi", "Retry"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

internal data class ProcurementExportOption(
    val id: String,
    val label: String,
    val enabled: Boolean,
    val onClick: () -> Unit
)

@Composable
internal fun ProcurementSpeedDialBackdrop(
    visible: Boolean,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .testTag("procurement_speed_dial_backdrop")
        )
    }
}

@Composable
internal fun ProcurementExportSpeedDial(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onDismiss: () -> Unit,
    options: List<ProcurementExportOption>,
    lang: AppLanguage
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.testTag("procurement_export_speed_dial")
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(160)) + expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(180)),
            exit = fadeOut(tween(120)) + shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(140))
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = surfaceColor,
                            shadowElevation = 4.dp,
                            onClick = {
                                if (option.enabled) {
                                    onDismiss()
                                    option.onClick()
                                }
                            },
                            enabled = option.enabled,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("speed_dial_export_label_${option.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = option.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (option.enabled) onSurface else onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                        SmallFloatingActionButton(
                            onClick = {
                                if (option.enabled) {
                                    onDismiss()
                                    option.onClick()
                                }
                            },
                            shape = CircleShape,
                            containerColor = if (option.enabled) primary.copy(alpha = 0.14f) else surfaceColor.copy(alpha = 0.7f),
                            contentColor = if (option.enabled) primary else onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("speed_dial_export_${option.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.TableChart,
                                contentDescription = option.label,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        SmallFloatingActionButton(
            onClick = onToggleExpanded,
            shape = CircleShape,
            containerColor = if (expanded) MaterialTheme.colorScheme.secondaryContainer else surfaceColor,
            contentColor = if (expanded) MaterialTheme.colorScheme.onSecondaryContainer else primary,
            modifier = Modifier
                .size(48.dp)
                .border(1.dp, primary.copy(alpha = if (expanded) 0.45f else 0.35f), CircleShape)
                .testTag("fab_export_procurement_speed_dial")
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.Close else Icons.Default.Download,
                contentDescription = SimlabStrings.pick(
                    lang,
                    if (expanded) "Tutup menu ekspor Excel" else "Buka menu ekspor Excel",
                    if (expanded) "Close Excel export menu" else "Open Excel export menu"
                ),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

