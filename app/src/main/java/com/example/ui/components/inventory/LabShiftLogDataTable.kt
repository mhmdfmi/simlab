package com.example.ui.components.inventory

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.access.UserProfile
import com.example.domain.shared.AccessPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.TableHeaderCell
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState

@Composable
fun LabShiftLogDataTable(
    logs: List<LabShiftLog>,
    labs: List<Lab>,
    userProfile: UserProfile?,
    canOperate: Boolean,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    onEdit: (LabShiftLog) -> Unit,
    onDelete: (LabShiftLog) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val horizontalScrollState = rememberScrollState()
    val wScale = if (isWideMode) 1.22f else 1f
    val colDate = 112.dp * wScale
    val colShift = 110.dp * wScale
    val colLab = 120.dp * wScale
    val colChecks = 115.dp * wScale
    val colSummary = 240.dp * wScale
    val colHandover = 220.dp * wScale
    val colStaff = 145.dp * wScale
    val colActions = if (canOperate) 104.dp else 0.dp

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
                TableHeaderCell(text = localizedText("TANGGAL", "DATE"), width = colDate)
                TableHeaderCell(text = "SHIFT", width = colShift)
                TableHeaderCell(text = localizedText("RUANG LAB", "LAB ROOM"), width = colLab)
                TableHeaderCell(text = localizedText("CHECKLIST", "CHECKLIST"), width = colChecks)
                TableHeaderCell(text = localizedText("RINGKASAN KONDISI", "CONDITION SUMMARY"), width = colSummary)
                TableHeaderCell(text = localizedText("SERAH TERIMA", "HANDOVER NOTES"), width = colHandover)
                TableHeaderCell(text = localizedText("PETUGAS", "STAFF"), width = colStaff)
                if (canOperate) {
                    TableHeaderCell(text = localizedText("AKSI", "ACTIONS"), width = colActions)
                }
            }

            val tableListState = rememberSimlabLookaheadLazyListState()
            LazyColumn(
                state = tableListState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("shift_log_data_table_list")
            ) {
                itemsIndexed(
                    items = logs,
                    key = { _, it -> it.id },
                    contentType = { _, _ -> "shift_log_table_row" }
                ) { index, log ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }
                    val allOk = log.passedChecklistCount == 5
                    val canOperateLog = AccessPolicy.canOperateLab(userProfile, log.labId, labs)
                    val canModify = canOperateLog || log.createdBy == userProfile?.id

                    Row(
                        modifier = Modifier
                            .animateItem()
                            .background(rowBg)
                            .border(width = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = log.dateString.ifBlank { "-" },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.width(colDate)
                        )
                        Box(modifier = Modifier.width(colShift)) {
                            SimlabStatusBadge(text = log.shiftEnum.labelFor(lang), variant = BadgeVariant.INFO)
                        }
                        Box(modifier = Modifier.width(colLab).padding(end = 8.dp)) {
                            Text(
                                text = log.labName.ifBlank { log.labId },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(modifier = Modifier.width(colChecks)) {
                            SimlabStatusBadge(
                                text = "${log.passedChecklistCount}/5 OK",
                                variant = if (allOk) BadgeVariant.SUCCESS else BadgeVariant.WARNING
                            )
                        }
                        Text(
                            text = log.summaryNotes.ifBlank { "-" },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (isWideMode) 3 else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(colSummary).padding(end = 10.dp)
                        )
                        Text(
                            text = log.handoverNotes.ifBlank { "-" },
                            fontSize = 11.5.sp,
                            color = if (log.handoverNotes.isNotBlank()) Color(0xFF0284C7) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (isWideMode) 3 else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(colHandover).padding(end = 10.dp)
                        )
                        Text(
                            text = log.createdByName.ifBlank { "-" },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(colStaff).padding(end = 8.dp)
                        )

                        if (canOperate) {
                            Row(
                                modifier = Modifier.width(colActions),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (canModify) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0x2014B8A6))
                                            .clickable { onEdit(log) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = SimlabStrings.edit(lang),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    if (canOperateLog) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0x18EF4444))
                                                .clickable { onDelete(log) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = SimlabStrings.delete(lang),
                                                tint = Color(0xFFEF4444),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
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
