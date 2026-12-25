package com.example.ui.components.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.DamageSeverity
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.domain.shared.AccessAction
import com.example.domain.shared.AccessPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.TableHeaderCell
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState

@Composable
fun ReportStatMiniCard(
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

@Composable
fun ReportDataTable(
    reports: List<DamageReport>,
    labs: List<Lab> = emptyList(),
    userProfile: UserProfile?,
    modifier: Modifier = Modifier,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    onViewDetail: (DamageReport) -> Unit,
    onUpdateStatus: (DamageReport, DamageReportStatus, String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val horizontalScrollState = rememberScrollState()
    val dateLocale = if (lang == com.example.data.repository.shared.AppLanguage.ENGLISH) Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    val dateFormat = remember(lang) { SimpleDateFormat("dd/MM/yy HH:mm", dateLocale) }
    val wScale = if (isWideMode) 1.25f else 1f
    val colId = 110.dp * wScale
    val colLab = 85.dp * wScale
    val colAsset = 210.dp * wScale
    val colSeverity = 110.dp * wScale
    val colStatus = 140.dp * wScale
    val colReporter = 180.dp * wScale
    val colAction = 200.dp * wScale
    val colActions = 240.dp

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
                TableHeaderCell(text = SimlabStrings.pick(lang, "NO / ID", "NO / ID"), width = colId)
                TableHeaderCell(text = SimlabStrings.labRoom(lang).uppercase(), width = colLab)
                TableHeaderCell(text = SimlabStrings.pick(lang, "ASET / KOMPONEN", "ASSET / COMPONENT"), width = colAsset)
                TableHeaderCell(text = SimlabStrings.pick(lang, "URGENSI", "SEVERITY"), width = colSeverity)
                TableHeaderCell(text = SimlabStrings.pick(lang, "STATUS", "STATUS"), width = colStatus)
                TableHeaderCell(text = SimlabStrings.pick(lang, "PELAPOR & TANGGAL", "REPORTER & DATE"), width = colReporter)
                TableHeaderCell(text = SimlabStrings.pick(lang, "TINDAK LANJUT / SOLUSI", "ACTION TAKEN / SOLUTION"), width = colAction)
                TableHeaderCell(text = SimlabStrings.pick(lang, "AKSI", "ACTIONS"), width = colActions)
            }

            val tableListState = rememberSimlabLookaheadLazyListState()
            LazyColumn(state = tableListState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = reports,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "damage_report_table_row" }
                ) { index, report ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }
                    val canAct = AccessPolicy.canAct(
                        action = AccessAction.APPROVE_DAMAGE_REPORT,
                        userProfile = userProfile,
                        targetLabId = report.labId,
                        labs = labs
                    )

                    val severityVariant = when (report.damageSeverity) {
                        DamageSeverity.LOW -> BadgeVariant.INFO
                        DamageSeverity.MEDIUM -> BadgeVariant.WARNING
                        DamageSeverity.HIGH, DamageSeverity.CRITICAL -> BadgeVariant.DANGER
                    }
                    val statusVariant = when (report.reportStatus) {
                        DamageReportStatus.PENDING -> BadgeVariant.WARNING
                        DamageReportStatus.VERIFIED -> BadgeVariant.INFO
                        DamageReportStatus.IN_REPAIR -> BadgeVariant.PURPLE
                        DamageReportStatus.RESOLVED -> BadgeVariant.SUCCESS
                        DamageReportStatus.REJECTED -> BadgeVariant.DANGER
                    }
                    val dateStr = report.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "-"
                    val reportedCond = report.effectiveReportedCondition
                    val canAdvanceOrReject = canAct &&
                        report.reportStatus != DamageReportStatus.RESOLVED &&
                        report.reportStatus != DamageReportStatus.REJECTED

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
                                    .background(Color(0x20DC2626))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = report.id.takeLast(8).uppercase(),
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Box(modifier = Modifier.width(colLab)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x2014B8A6))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = report.labName.ifBlank { report.labId },
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Column(modifier = Modifier.width(colAsset).padding(end = 10.dp)) {
                            Text(
                                text = report.assetName.ifBlank { SimlabStrings.pick(lang, "Sarana Lab", "Lab Facility") },
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (reportedCond != null) {
                                val unitPart = if (report.targetUnitLabels.isNotEmpty()) {
                                    " (${report.targetUnitLabels.joinToString(", ")})"
                                } else {
                                    ""
                                }
                                Text(
                                    text = "${reportedCond.labelFor(lang)} • ${SimlabStrings.unitCount(report.affectedQuantity.coerceAtLeast(1), lang)}$unitPart",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = report.description,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = if (isWideMode) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(modifier = Modifier.width(colSeverity)) {
                            SimlabStatusBadge(text = report.damageSeverity.labelFor(lang), variant = severityVariant)
                        }
                        Box(modifier = Modifier.width(colStatus)) {
                            SimlabStatusBadge(text = report.reportStatus.labelFor(lang), variant = statusVariant)
                        }

                        Column(modifier = Modifier.width(colReporter).padding(end = 8.dp)) {
                            Text(text = report.reporterName, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(text = dateStr, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
                        }

                        Box(modifier = Modifier.width(colAction).padding(end = 10.dp)) {
                            Text(
                                text = report.actionTaken.ifBlank { SimlabStrings.pick(lang, "Menunggu penanganan", "Awaiting action") },
                                color = if (report.actionTaken.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = if (isWideMode) 3 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.width(colActions),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canAdvanceOrReject) {
                                when (report.reportStatus) {
                                    DamageReportStatus.PENDING -> {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0x2014B8A6))
                                                .clickable {
                                                    onUpdateStatus(
                                                        report,
                                                        DamageReportStatus.VERIFIED,
                                                        SimlabStrings.pick(lang, "Sudah diverifikasi pengelola", "Verified by lab staff")
                                                    )
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Default.Check, contentDescription = SimlabStrings.pick(lang, "Verifikasi", "Verify"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                                Text(SimlabStrings.pick(lang, "Verifikasi", "Verify"), color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    DamageReportStatus.VERIFIED -> {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0x20F59E0B))
                                                .clickable {
                                                    onUpdateStatus(
                                                        report,
                                                        DamageReportStatus.IN_REPAIR,
                                                        SimlabStrings.pick(lang, "Sedang diperbaiki teknisi", "Currently under technician repair")
                                                    )
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Default.Construction, contentDescription = SimlabStrings.pick(lang, "Perbaiki", "Repair"), tint = Color(0xFFF59E0B), modifier = Modifier.size(13.dp))
                                                Text(SimlabStrings.pick(lang, "Mulai Perbaikan", "Start Repair"), color = Color(0xFFF59E0B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    DamageReportStatus.IN_REPAIR -> {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0x2010B981))
                                                .clickable {
                                                    onUpdateStatus(
                                                        report,
                                                        DamageReportStatus.RESOLVED,
                                                        SimlabStrings.pick(lang, "Perbaikan selesai, aset berfungsi normal", "Repair completed, asset functioning normally")
                                                    )
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Default.DoneAll, contentDescription = DamageReportStatus.RESOLVED.labelFor(lang), tint = Color(0xFF10B981), modifier = Modifier.size(13.dp))
                                                Text(DamageReportStatus.RESOLVED.labelFor(lang), color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    else -> Unit
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x20EF4444))
                                        .clickable {
                                            onUpdateStatus(
                                                report,
                                                DamageReportStatus.REJECTED,
                                                SimlabStrings.pick(lang, "Laporan ditolak setelah pemeriksaan fisik", "Report rejected after physical inspection")
                                            )
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .testTag("btn_reject_report_${report.id}")
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = SimlabStrings.reject(lang), tint = Color(0xFFEF4444), modifier = Modifier.size(13.dp))
                                        Text(SimlabStrings.reject(lang), color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable { onViewDetail(report) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Info, contentDescription = SimlabStrings.pick(lang, "Detail", "Details"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(if (isFocusMode) 16.dp else 84.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DamageReportItemCard(
    report: DamageReport,
    canAct: Boolean,
    isCompact: Boolean = false,
    onViewDetail: () -> Unit,
    onUpdateStatus: (DamageReportStatus, String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val dateLocale = if (lang == com.example.data.repository.shared.AppLanguage.ENGLISH) Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    val dateFormat = remember(lang) { SimpleDateFormat("dd MMM yyyy • HH:mm", dateLocale) }
    val dateStr = report.createdAt?.toDate()?.let { dateFormat.format(it) } ?: SimlabStrings.pick(lang, "Waktu lapor", "Report time")
    val reportedCond = report.effectiveReportedCondition

    val statusVariant = when (report.reportStatus) {
        DamageReportStatus.PENDING -> BadgeVariant.WARNING
        DamageReportStatus.VERIFIED -> BadgeVariant.INFO
        DamageReportStatus.IN_REPAIR -> BadgeVariant.PURPLE
        DamageReportStatus.RESOLVED -> BadgeVariant.SUCCESS
        DamageReportStatus.REJECTED -> BadgeVariant.DANGER
    }

    val canAdvanceOrReject = canAct &&
        report.reportStatus != DamageReportStatus.RESOLVED &&
        report.reportStatus != DamageReportStatus.REJECTED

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
                            .background(Color(0x20DC2626), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${report.labName.ifBlank { report.labId }} • ${report.damageSeverity.labelFor(lang)}",
                            color = Color(0xFFEF4444),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    SimlabStatusBadge(text = report.reportStatus.labelFor(lang), variant = statusVariant)
                    if (reportedCond != null) {
                        SimlabStatusBadge(
                            text = "${reportedCond.labelFor(lang)} • ${SimlabStrings.unitCount(report.affectedQuantity.coerceAtLeast(1), lang)}",
                            variant = BadgeVariant.INFO
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = report.assetName.ifBlank { SimlabStrings.pick(lang, "Sarana Lab", "Lab Facility") },
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (report.targetUnitLabels.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Unit PC: ${report.targetUnitLabels.joinToString(", ")}",
                            "PC Units: ${report.targetUnitLabels.joinToString(", ")}"
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = report.description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "${report.reporterName} • $dateStr",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (report.actionTaken.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Tindak lanjut: ${report.actionTaken}", "Action taken: ${report.actionTaken}"),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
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
                OutlinedButton(
                    onClick = onViewDetail,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(SimlabStrings.pick(lang, "Detail", "Details"), fontSize = 11.sp)
                }

                if (canAdvanceOrReject) {
                    OutlinedButton(
                        onClick = {
                            onUpdateStatus(
                                DamageReportStatus.REJECTED,
                                SimlabStrings.pick(lang, "Laporan ditolak setelah pemeriksaan fisik", "Report rejected after physical inspection")
                            )
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(36.dp).testTag("btn_card_reject_report_${report.id}")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(SimlabStrings.reject(lang), fontSize = 11.sp)
                    }

                    when (report.reportStatus) {
                        DamageReportStatus.PENDING -> {
                            Button(
                                onClick = {
                                    onUpdateStatus(
                                        DamageReportStatus.VERIFIED,
                                        SimlabStrings.pick(lang, "Sudah dicek fisik oleh pengelola", "Physically inspected by lab staff")
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(SimlabStrings.pick(lang, "Verifikasi", "Verify"), fontSize = 11.sp)
                            }
                        }
                        DamageReportStatus.VERIFIED -> {
                            Button(
                                onClick = {
                                    onUpdateStatus(
                                        DamageReportStatus.IN_REPAIR,
                                        SimlabStrings.pick(lang, "Sedang diperbaiki teknisi", "Currently under technician repair")
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.Construction, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(SimlabStrings.pick(lang, "Mulai Perbaikan", "Start Repair"), fontSize = 11.sp)
                            }
                        }
                        DamageReportStatus.IN_REPAIR -> {
                            Button(
                                onClick = {
                                    onUpdateStatus(
                                        DamageReportStatus.RESOLVED,
                                        SimlabStrings.pick(lang, "Perbaikan selesai, aset kembali berfungsi normal", "Repair completed, asset is working normally again")
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(SimlabStrings.pick(lang, "Tandai Selesai", "Mark Resolved"), fontSize = 11.sp)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}
