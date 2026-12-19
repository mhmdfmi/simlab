package com.example.ui.screens.procurement

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    canExport: Boolean,
    onStatusFilterChange: (ProcurementStatus?) -> Unit,
    onPriorityFilterChange: (ProcurementPriority?) -> Unit,
    onExportClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        OutlinedButton(
            enabled = canExport,
            onClick = onExportClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("btn_export_procurement_list_xlsx")
        ) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(SimlabStrings.pick(lang, "Ekspor Excel (.xlsx)", "Export Excel (.xlsx)"), fontSize = 12.sp)
        }
    }
}

@Composable
internal fun ProcurementApprovalExportRow(
    lang: AppLanguage,
    canExport: Boolean,
    onExportClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        OutlinedButton(
            enabled = canExport,
            onClick = onExportClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("btn_export_procurement_list_xlsx")
        ) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(SimlabStrings.pick(lang, "Ekspor Excel (.xlsx)", "Export Excel (.xlsx)"), fontSize = 12.sp)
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
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    enabled = filteredCount > 0 && !isMutating,
                    onClick = onExportClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_export_procurement_xlsx")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(SimlabStrings.pick(lang, "Ekspor XLSX", "Export XLSX"), fontSize = 12.sp)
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
