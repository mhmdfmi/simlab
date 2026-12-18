package com.example.ui.components.procurement

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.procurement.ProcurementApprovalMode
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.repository.shared.AppLanguage
import com.example.domain.procurement.ProcurementWorkflow
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.StatusGreenText
import com.example.ui.theme.StatusRedText
import com.example.ui.theme.StatusSkyText
import com.example.ui.theme.StatusVioletText
import com.example.ui.theme.labelFor
import com.example.ui.theme.shortLabelFor
import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge

fun formatRupiah(amount: Long): String {
    val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
    return "Rp ${nf.format(amount.coerceAtLeast(0L))}"
}

fun formatProcurementTimestamp(ts: Timestamp?, lang: AppLanguage): String {
    val date = ts?.toDate() ?: return "-"
    val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
    return SimpleDateFormat("dd MMM yyyy, HH:mm", locale).format(date)
}

fun formatProcurementDate(ts: Timestamp?, lang: AppLanguage): String {
    val date = ts?.toDate() ?: return "-"
    val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
    return SimpleDateFormat("dd MMM yyyy", locale).format(date)
}

fun procurementStatusBadgeVariant(status: ProcurementStatus): BadgeVariant = when (status) {
    ProcurementStatus.DRAFT -> BadgeVariant.NEUTRAL
    ProcurementStatus.SUBMITTED -> BadgeVariant.INFO
    ProcurementStatus.REVISION_REQUESTED -> BadgeVariant.WARNING
    ProcurementStatus.REJECTED -> BadgeVariant.DANGER
    ProcurementStatus.CANCELLED -> BadgeVariant.NEUTRAL
    ProcurementStatus.APPROVED -> BadgeVariant.SUCCESS
    ProcurementStatus.SCREENED -> BadgeVariant.PURPLE
}

fun procurementPriorityBadgeVariant(priority: ProcurementPriority): BadgeVariant = when (priority) {
    ProcurementPriority.LOW -> BadgeVariant.NEUTRAL
    ProcurementPriority.NORMAL -> BadgeVariant.INFO
    ProcurementPriority.HIGH -> BadgeVariant.WARNING
    ProcurementPriority.URGENT -> BadgeVariant.DANGER
}

fun procurementStageBadgeVariant(state: ProcurementStageState): BadgeVariant = when (state) {
    ProcurementStageState.PENDING -> BadgeVariant.INFO
    ProcurementStageState.APPROVED -> BadgeVariant.SUCCESS
    ProcurementStageState.REJECTED -> BadgeVariant.DANGER
    ProcurementStageState.REVISION -> BadgeVariant.WARNING
    ProcurementStageState.SKIPPED -> BadgeVariant.NEUTRAL
    ProcurementStageState.AUTO_PASSED_24H -> BadgeVariant.PURPLE
}

@Composable
fun ProcurementFiveStageStepper(
    request: ProcurementRequest,
    compact: Boolean = true,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val kepala = request.approvals[ProcurementWorkflow.STAGE_KEPALA_LAB] ?: ProcurementStage()
    val kaprog = request.approvals[ProcurementWorkflow.STAGE_KAPROG] ?: ProcurementStage()
    val status = request.statusEnum

    val submittedDone = request.submittedAt != null || status != ProcurementStatus.DRAFT
    val approvedDone = status == ProcurementStatus.APPROVED || status == ProcurementStatus.SCREENED
    val screenedDone = status == ProcurementStatus.SCREENED

    data class StepNode(
        val label: String,
        val color: Color,
        val isDone: Boolean,
        val isRejected: Boolean = false,
        val isRevision: Boolean = false
    )

    fun stageColor(stage: ProcurementStage): Triple<Color, Boolean, Boolean> = when (stage.stageState) {
        ProcurementStageState.APPROVED -> Triple(StatusGreenText, true, false)
        ProcurementStageState.REJECTED -> Triple(StatusRedText, false, false)
        ProcurementStageState.REVISION -> Triple(StatusAmberText, false, true)
        ProcurementStageState.PENDING -> Triple(StatusSkyText, false, false)
        ProcurementStageState.SKIPPED -> Triple(StatusVioletText, true, false)
        ProcurementStageState.AUTO_PASSED_24H -> Triple(StatusVioletText, true, false)
    }

    val (kColor, kDone, kRev) = stageColor(kepala)
    val (gColor, gDone, gRev) = stageColor(kaprog)

    val steps = listOf(
        StepNode(
            label = SimlabStrings.pick(lang, "Diajukan", "Submitted"),
            color = if (submittedDone) StatusGreenText else MaterialTheme.colorScheme.onSurfaceVariant,
            isDone = submittedDone
        ),
        StepNode(
            label = SimlabStrings.pick(lang, "Kepala Lab", "Lab Head"),
            color = kColor,
            isDone = kDone,
            isRejected = kepala.stageState == ProcurementStageState.REJECTED,
            isRevision = kRev
        ),
        StepNode(
            label = SimlabStrings.pick(lang, "Kaprog", "Program Head"),
            color = gColor,
            isDone = gDone,
            isRejected = kaprog.stageState == ProcurementStageState.REJECTED,
            isRevision = gRev
        ),
        StepNode(
            label = SimlabStrings.pick(lang, "Disetujui", "Approved"),
            color = if (approvedDone) StatusGreenText else MaterialTheme.colorScheme.onSurfaceVariant,
            isDone = approvedDone
        ),
        StepNode(
            label = SimlabStrings.pick(lang, "Creator", "Creator"),
            color = if (screenedDone) StatusVioletText else MaterialTheme.colorScheme.onSurfaceVariant,
            isDone = screenedDone
        )
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        steps.forEachIndexed { idx, step ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 22.dp else 26.dp)
                        .clip(CircleShape)
                        .background(
                            if (step.isDone || step.isRejected || step.isRevision) {
                                step.color.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                        .border(1.2.dp, step.color.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    val icon = when {
                        step.isDone -> Icons.Default.Check
                        step.isRejected -> Icons.Default.Close
                        step.isRevision -> Icons.Default.Edit
                        else -> Icons.Default.HourglassTop
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = step.label,
                        tint = step.color,
                        modifier = Modifier.size(if (compact) 12.dp else 14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = step.label,
                    fontSize = if (compact) 9.sp else 10.sp,
                    fontWeight = if (step.isDone) FontWeight.Bold else FontWeight.Medium,
                    color = if (step.isDone || step.isRejected || step.isRevision) step.color else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (idx < steps.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(10.dp)
                        .height(1.5.dp)
                        .background(
                            if (step.isDone) StatusGreenText.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProcurementRequestCard(
    request: ProcurementRequest,
    showSelectionCheckbox: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    showQuickScreenButton: Boolean = false,
    onQuickScreen: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val reduceMotion = LocalReduceMotion.current
    val status = request.statusEnum
    val priority = request.priorityEnum
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 160),
        label = "proc_card_border"
    )
    val equipmentCount = request.items.count { it.itemTypeEnum == ProcurementItemType.EQUIPMENT }
    val supplyCount = request.items.count { it.itemTypeEnum == ProcurementItemType.SUPPLY }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(if (isSelected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("procurement_card_${request.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (showSelectionCheckbox && onToggleSelect != null) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("checkbox_select_proc_${request.id}")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.requestNo.ifBlank { request.id },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = request.title,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SimlabStatusBadge(
                    text = status.labelFor(lang),
                    variant = procurementStatusBadgeVariant(status)
                )
                SimlabStatusBadge(
                    text = priority.labelFor(lang),
                    variant = procurementPriorityBadgeVariant(priority),
                    fontSize = 10.sp
                )
                if (request.approvalModeEnum != ProcurementApprovalMode.REQUIRED_BOTH) {
                    SimlabStatusBadge(
                        text = request.approvalModeEnum.shortLabelFor(lang),
                        variant = BadgeVariant.PURPLE,
                        fontSize = 9.5.sp
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Inventory2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = buildString {
                        append(request.labName.ifBlank { request.labId })
                        if (request.majorCode.isNotBlank()) append(" (${request.majorCode})")
                    },
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = request.createdByName.ifBlank { "-" },
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (request.neededBy != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = formatProcurementDate(request.neededBy, lang),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        ProcurementFiveStageStepper(request = request, compact = true)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = SimlabStrings.pick(
                    lang,
                    "${request.items.size} item ($equipmentCount alat, $supplyCount bahan)",
                    "${request.items.size} items ($equipmentCount equip, $supplyCount supply)"
                ),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (request.totalEstimatedCost > 0L) {
                Text(
                    text = formatRupiah(request.totalEstimatedCost),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (showQuickScreenButton && onQuickScreen != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onQuickScreen,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_quick_screen_${request.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Saring", "Screen"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
