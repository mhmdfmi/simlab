package com.example.ui.components.procurement

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementDecision
import com.example.data.model.procurement.ProcurementItemDecision
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.access.UserProfile
import com.example.domain.procurement.ProcurementWorkflow
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.StatusGreenText
import com.example.ui.theme.StatusRedText
import com.example.ui.theme.labelFor
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabStatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProcurementDetailDialog(
    request: ProcurementRequest,
    userProfile: UserProfile?,
    labs: List<Lab>,
    isReadOnlyMaintenance: Boolean,
    isProcessing: Boolean,
    onEdit: () -> Unit,
    onSubmitDraft: () -> Unit,
    onCancelRequest: (note: String) -> Unit,
    onDeleteRequest: () -> Unit,
    onApproveStage: (stage: String, state: ProcurementStageState, note: String) -> Unit,
    onOpenScreenDialog: () -> Unit,
    onBypassAndScreen: (() -> Unit)? = null,
    onPrintForm: (() -> Unit)? = null,
    onExportExcel: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val uriHandler = LocalUriHandler.current
    val isCreator = userProfile?.isPermanentCreatorWeb == true
    val writeAllowed = !isReadOnlyMaintenance || isCreator

    val canEdit = writeAllowed && ProcurementWorkflow.canEdit(userProfile, request, labs)
    val canCancel = writeAllowed && ProcurementWorkflow.canCancel(userProfile, request, labs)
    val canDelete = writeAllowed && ProcurementWorkflow.canDelete(userProfile, request, labs)
    val ownStage = ProcurementWorkflow.stageForRole(userProfile?.role)
    val canApproveOwnStage = writeAllowed &&
        ownStage != null &&
        ProcurementWorkflow.canApprove(userProfile, request, ownStage, labs)
    val canRejectEitherOneApproved = writeAllowed &&
        ownStage != null &&
        ProcurementWorkflow.canRejectOnApprovedEitherOne(userProfile, request, ownStage, labs)
    val canScreen = ProcurementWorkflow.canScreen(userProfile, request)
    val canBypassAndScreen = writeAllowed && ProcurementWorkflow.canCreatorBypassAndScreen(userProfile, request)

    var stageNote by remember(request.id) { mutableStateOf("") }
    var pendingDecision by remember(request.id) { mutableStateOf<ProcurementStageState?>(null) }

    val kepala = request.approvals[ProcurementWorkflow.STAGE_KEPALA_LAB] ?: ProcurementStage()
    val kaprog = request.approvals[ProcurementWorkflow.STAGE_KAPROG] ?: ProcurementStage()

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isProcessing,
            dismissOnClickOutside = !isProcessing
        ),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .testTag("dialog_procurement_detail"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = request.requestNo.ifBlank { request.id },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SimlabStatusBadge(
                            text = request.statusEnum.labelFor(lang),
                            variant = procurementStatusBadgeVariant(request.statusEnum)
                        )
                        SimlabStatusBadge(
                            text = request.priorityEnum.labelFor(lang),
                            variant = procurementPriorityBadgeVariant(request.priorityEnum)
                        )
                    }
                }
                Text(text = request.title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProcurementFiveStageStepper(request = request, compact = false)

                DetailRow(
                    label = SimlabStrings.labRoom(lang),
                    value = buildString {
                        append(request.labName.ifBlank { request.labId })
                        if (request.majorCode.isNotBlank()) append(" (${request.majorCode})")
                    }
                )
                DetailRow(
                    label = SimlabStrings.pick(lang, "Pengaju", "Requester"),
                    value = request.createdByName.ifBlank { "-" }
                )
                DetailRow(
                    label = SimlabStrings.pick(lang, "Mode Persetujuan", "Approval Mode"),
                    value = request.approvalModeEnum.labelFor(lang)
                )
                if (request.neededBy != null) {
                    DetailRow(
                        label = SimlabStrings.pick(lang, "Dibutuhkan", "Needed By"),
                        value = formatProcurementDate(request.neededBy, lang)
                    )
                }
                if (request.revisionCount > 0) {
                    DetailRow(
                        label = SimlabStrings.pick(lang, "Revisi ke-", "Revision #"),
                        value = "${request.revisionCount}"
                    )
                }
                if (request.reason.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = SimlabStrings.pick(lang, "Alasan Pengajuan", "Justification"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = request.reason, fontSize = 12.5.sp)
                    }
                }

                // Stage details (Kepala Lab, Kaprog, Creator)
                Text(
                    text = SimlabStrings.pick(lang, "Status Persetujuan & Penyaringan", "Approval & Screening Status"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                StageStatusInfoCard(
                    title = SimlabStrings.pick(lang, "1. Kepala Lab", "1. Lab Head"),
                    stage = kepala
                )
                StageStatusInfoCard(
                    title = SimlabStrings.pick(lang, "2. Kaprog", "2. Program Head"),
                    stage = kaprog
                )
                if (request.statusEnum == ProcurementStatus.SCREENED || request.creatorReview.state.isNotBlank()) {
                    StageStatusInfoCard(
                        title = SimlabStrings.pick(lang, "3. Penyaringan Creator Web", "3. Creator Web Screening"),
                        stage = request.creatorReview
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = SimlabStrings.pick(lang, "Daftar Item (${request.items.size})", "Items (${request.items.size})"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (request.totalEstimatedCost > 0L) {
                        Text(
                            text = formatRupiah(request.totalEstimatedCost),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                request.items.forEachIndexed { idx, item ->
                    val itemDecision = request.itemDecisions[idx.toString()]
                    val parsedDecision = ProcurementDecision.fromCode(itemDecision?.decision)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${item.name}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            SimlabStatusBadge(
                                text = item.itemTypeEnum.labelFor(lang),
                                variant = if (item.itemTypeEnum.code == "EQUIPMENT") BadgeVariant.INFO else BadgeVariant.WARNING,
                                fontSize = 10.sp
                            )
                        }
                        Text(
                            text = buildString {
                                append("${item.quantity} ${item.unit}")
                                if (item.category.isNotBlank()) append(" • ${item.category}")
                                if (item.estUnitPrice > 0L) {
                                    append(" • @${formatRupiah(item.estUnitPrice)} = ${formatRupiah(item.subtotalEstimate)}")
                                }
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.specification.isNotBlank()) {
                            Text(
                                text = "${SimlabStrings.pick(lang, "Spesifikasi", "Specification")}: ${item.specification}",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.storeLocation.isNotBlank()) {
                            val trimmedStore = item.storeLocation.trim()
                            val isWebUrl = trimmedStore.startsWith("http://", ignoreCase = true) ||
                                trimmedStore.startsWith("https://", ignoreCase = true) ||
                                trimmedStore.startsWith("www.", ignoreCase = true)
                            if (isWebUrl) {
                                val normalizedUrl = if (trimmedStore.startsWith("www.", ignoreCase = true)) {
                                    "https://$trimmedStore"
                                } else trimmedStore
                                Text(
                                    text = "${SimlabStrings.pick(lang, "Link / Toko", "Store Link")}: $trimmedStore",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { runCatching { uriHandler.openUri(normalizedUrl) } }
                                        .padding(vertical = 4.dp)
                                )
                            } else {
                                Text(
                                    text = "${SimlabStrings.pick(lang, "Toko / Alamat", "Store / Address")}: $trimmedStore",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (item.notes.isNotBlank()) {
                            Text(
                                text = "${SimlabStrings.pick(lang, "Catatan", "Notes")}: ${item.notes}",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (parsedDecision != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SimlabStatusBadge(
                                    text = parsedDecision.labelFor(lang),
                                    variant = if (parsedDecision == ProcurementDecision.ACCEPTED) BadgeVariant.SUCCESS else BadgeVariant.DANGER,
                                    fontSize = 10.sp
                                )
                                if (!itemDecision?.note.isNullOrBlank()) {
                                    Text(
                                        text = itemDecision!!.note,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if ((canApproveOwnStage || canRejectEitherOneApproved) && ownStage != null) {
                    HorizontalDivider()
                    Text(
                        text = if (canApproveOwnStage) {
                            SimlabStrings.pick(lang, "Tindakan Persetujuan Anda", "Your Approval Action")
                        } else {
                            SimlabStrings.pick(
                                lang,
                                "Keberatan / Penolakan (Mode Salah Satu)",
                                "Objection / Rejection (Either-One Mode)"
                            )
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = stageNote,
                        onValueChange = { if (it.length <= 500) stageNote = it },
                        label = {
                            Text(
                                SimlabStrings.pick(
                                    lang,
                                    "Catatan (wajib >=5 karakter untuk Tolak / Revisi)",
                                    "Note (required >=5 chars for Reject / Revision)"
                                )
                            )
                        },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_approval_stage_note")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (canApproveOwnStage) {
                            Button(
                                enabled = !isProcessing,
                                onClick = { onApproveStage(ownStage, ProcurementStageState.APPROVED, stageNote) },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusGreenText),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_approve_procurement_stage")
                            ) {
                                Text(SimlabStrings.approve(lang), color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        val noteValidForRejectOrRevision = ProcurementWorkflow.validateDecisionNote(
                            ProcurementStageState.REVISION.code,
                            stageNote
                        )
                        if (canApproveOwnStage) {
                            OutlinedButton(
                                enabled = !isProcessing && noteValidForRejectOrRevision,
                                onClick = { onApproveStage(ownStage, ProcurementStageState.REVISION, stageNote) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_revision_procurement_stage")
                            ) {
                                Text(
                                    SimlabStrings.pick(lang, "Minta Revisi", "Request Revision"),
                                    color = if (noteValidForRejectOrRevision) StatusAmberText else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            enabled = !isProcessing && noteValidForRejectOrRevision,
                            onClick = { pendingDecision = ProcurementStageState.REJECTED },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_reject_procurement_stage")
                        ) {
                            Text(
                                SimlabStrings.reject(lang),
                                color = if (noteValidForRejectOrRevision) StatusRedText else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (request.timeline.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = SimlabStrings.pick(lang, "Linimasa Aktivitas", "Activity Timeline"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    request.timeline.asReversed().forEach { entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${entry.byName.ifBlank { entry.byRole }} • ${entry.action}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = formatProcurementTimestamp(entry.at, lang),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (entry.note.isNotBlank()) {
                                Text(text = entry.note, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val hasPrimaryActions = canScreen ||
                (canBypassAndScreen && onBypassAndScreen != null) ||
                canEdit
            val hasDocumentActions = onPrintForm != null || onExportExcel != null
            val hasDestructiveActions = canCancel || canDelete

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasPrimaryActions) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (canScreen) {
                            Button(
                                enabled = !isProcessing,
                                onClick = onOpenScreenDialog,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_open_creator_screening")
                            ) {
                                Text(SimlabStrings.pick(lang, "Saring Item", "Screen Items"), fontWeight = FontWeight.Bold)
                            }
                        }
                        if (canBypassAndScreen && onBypassAndScreen != null) {
                            Button(
                                enabled = !isProcessing,
                                onClick = onBypassAndScreen,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_creator_bypass_screen")
                            ) {
                                Text(
                                    SimlabStrings.pick(lang, "Saring Langsung (Bypass)", "Direct Screen (Bypass)"),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (canEdit && request.statusEnum == ProcurementStatus.DRAFT) {
                            Button(
                                enabled = !isProcessing,
                                onClick = onSubmitDraft,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_submit_draft_now")
                            ) {
                                Text(SimlabStrings.pick(lang, "Ajukan Sekarang", "Submit Now"), fontWeight = FontWeight.Bold)
                            }
                        }
                        if (canEdit) {
                            OutlinedButton(
                                enabled = !isProcessing,
                                onClick = onEdit,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_edit_procurement")
                            ) {
                                Text(
                                    if (request.statusEnum == ProcurementStatus.REVISION_REQUESTED) {
                                        SimlabStrings.pick(lang, "Revisi & Ajukan", "Revise & Submit")
                                    } else {
                                        SimlabStrings.edit(lang)
                                    }
                                )
                            }
                        }
                    }
                }

                if (hasDocumentActions) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (onPrintForm != null) {
                            OutlinedButton(
                                enabled = !isProcessing,
                                onClick = onPrintForm,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_print_procurement_form")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Print,
                                    contentDescription = SimlabStrings.pick(lang, "Cetak Formulir", "Print Form"),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(SimlabStrings.pick(lang, "Cetak Formulir", "Print Form"), fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (onExportExcel != null) {
                            OutlinedButton(
                                enabled = !isProcessing,
                                onClick = onExportExcel,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_export_procurement_detail_xlsx")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = SimlabStrings.pick(lang, "Ekspor Excel", "Export Excel"),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(SimlabStrings.pick(lang, "Ekspor Excel", "Export Excel"), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (hasDestructiveActions) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (canCancel) {
                            TextButton(
                                enabled = !isProcessing,
                                onClick = { onCancelRequest("") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_cancel_procurement")
                            ) {
                                Text(SimlabStrings.pick(lang, "Batalkan", "Cancel Request"), color = StatusAmberText)
                            }
                        }
                        if (canDelete) {
                            TextButton(
                                enabled = !isProcessing,
                                onClick = onDeleteRequest,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_delete_procurement")
                            ) {
                                Text(SimlabStrings.delete(lang), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                if (hasPrimaryActions || hasDocumentActions || hasDestructiveActions) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        enabled = !isProcessing,
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_close_procurement_detail")
                    ) {
                        Text(SimlabStrings.close(lang), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    )

    if (pendingDecision == ProcurementStageState.REJECTED && ownStage != null) {
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Konfirmasi Penolakan", "Confirm Rejection"),
            message = SimlabStrings.pick(
                lang,
                "Yakin menolak pengajuan ${request.requestNo}? Pengajuan yang ditolak tidak bisa diajukan ulang tanpa membuat baru.",
                "Are you sure you want to reject ${request.requestNo}?"
            ),
            confirmText = SimlabStrings.reject(lang),
            accentColor = StatusRedText,
            confirmButtonTag = "btn_confirm_reject_procurement",
            isProcessing = isProcessing,
            onConfirm = {
                pendingDecision = null
                onApproveStage(ownStage, ProcurementStageState.REJECTED, stageNote)
            },
            onDismiss = { pendingDecision = null }
        )
    }
}

@Composable
private fun StageStatusInfoCard(
    title: String,
    stage: ProcurementStage
) {
    val lang = LocalAppLanguage.current
    val state = stage.stageState
    val variant = if (stage.state.equals(ProcurementStatus.SCREENED.code, ignoreCase = true)) {
        BadgeVariant.PURPLE
    } else {
        procurementStageBadgeVariant(state)
    }
    val badgeText = if (stage.state.equals(ProcurementStatus.SCREENED.code, ignoreCase = true)) {
        SimlabStrings.pick(lang, "Disaring", "Screened")
    } else {
        state.labelFor(lang)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            SimlabStatusBadge(text = badgeText, variant = variant, fontSize = 10.sp)
        }
        if (stage.byName.isNotBlank()) {
            Text(
                text = "${stage.byName} • ${formatProcurementTimestamp(stage.at, lang)}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (stage.note.isNotBlank()) {
            Text(
                text = "\"${stage.note}\"",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProcurementScreenItemsDialog(
    request: ProcurementRequest,
    isProcessing: Boolean,
    onConfirmScreen: (decisions: Map<String, ProcurementItemDecision>, overallNote: String) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val decisionStates = remember(request.id) {
        mutableStateMapOf<String, ProcurementItemDecision>().apply {
            request.items.indices.forEach { idx ->
                val key = idx.toString()
                val existing = request.itemDecisions[key]
                put(
                    key,
                    ProcurementItemDecision(
                        decision = existing?.decision?.takeIf { it.isNotBlank() } ?: ProcurementDecision.ACCEPTED.code,
                        note = existing?.note.orEmpty()
                    )
                )
            }
        }
    }
    var overallNote by remember(request.id) { mutableStateOf(request.creatorReview.note) }

    val acceptedItemsCount = request.items.indices.count { idx ->
        decisionStates[idx.toString()]?.decision == ProcurementDecision.ACCEPTED.code
    }
    val acceptedCost = request.items.indices.sumOf { idx ->
        if (decisionStates[idx.toString()]?.decision == ProcurementDecision.ACCEPTED.code) {
            request.items[idx].subtotalEstimate
        } else 0L
    }

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isProcessing,
            dismissOnClickOutside = !isProcessing
        ),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .testTag("dialog_creator_screen_items"),
        title = {
            Column {
                Text(
                    text = SimlabStrings.pick(lang, "Saring Item Pengajuan", "Screen Request Items"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${request.requestNo} • ${request.title}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            request.items.indices.forEach { idx ->
                                val key = idx.toString()
                                val prev = decisionStates[key] ?: ProcurementItemDecision()
                                decisionStates[key] = prev.copy(decision = ProcurementDecision.ACCEPTED.code)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(SimlabStrings.pick(lang, "Terima Semua", "Accept All"), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            request.items.indices.forEach { idx ->
                                val key = idx.toString()
                                val prev = decisionStates[key] ?: ProcurementItemDecision()
                                decisionStates[key] = prev.copy(decision = ProcurementDecision.REJECTED.code)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(SimlabStrings.pick(lang, "Tolak Semua", "Reject All"), fontSize = 12.sp)
                    }
                }

                request.items.forEachIndexed { idx, item ->
                    val key = idx.toString()
                    val current = decisionStates[key] ?: ProcurementItemDecision(decision = ProcurementDecision.ACCEPTED.code)
                    val isAccepted = current.decision == ProcurementDecision.ACCEPTED.code

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${idx + 1}. ${item.name} (${item.quantity} ${item.unit})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (item.estUnitPrice > 0L) {
                            Text(
                                text = formatRupiah(item.subtotalEstimate),
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (item.specification.isNotBlank()) {
                            Text(
                                text = "${SimlabStrings.pick(lang, "Spesifikasi", "Specification")}: ${item.specification}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.storeLocation.isNotBlank()) {
                            Text(
                                text = "${SimlabStrings.pick(lang, "Toko / Link", "Store / Link")}: ${item.storeLocation}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.notes.isNotBlank()) {
                            Text(
                                text = "${SimlabStrings.pick(lang, "Catatan", "Notes")}: ${item.notes}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = isAccepted,
                                onClick = {
                                    decisionStates[key] = current.copy(decision = ProcurementDecision.ACCEPTED.code)
                                },
                                label = { Text(ProcurementDecision.ACCEPTED.labelFor(lang)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StatusGreenText,
                                    selectedLabelColor = Color.White
                                )
                            )
                            FilterChip(
                                selected = !isAccepted,
                                onClick = {
                                    decisionStates[key] = current.copy(decision = ProcurementDecision.REJECTED.code)
                                },
                                label = { Text(ProcurementDecision.REJECTED.labelFor(lang)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StatusRedText,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                        OutlinedTextField(
                            value = current.note,
                            onValueChange = {
                                if (it.length <= 300) decisionStates[key] = current.copy(note = it)
                            },
                            label = { Text(SimlabStrings.pick(lang, "Catatan item (opsional)", "Item note (optional)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedTextField(
                    value = overallNote,
                    onValueChange = { if (it.length <= 500) overallNote = it },
                    label = { Text(SimlabStrings.pick(lang, "Catatan Ringkasan Creator", "Creator Summary Note")) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Diterima: $acceptedItemsCount/${request.items.size} item",
                            "Accepted: $acceptedItemsCount/${request.items.size} items"
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (acceptedCost > 0L) {
                        Text(
                            text = formatRupiah(acceptedCost),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isProcessing,
                onClick = { onConfirmScreen(decisionStates.toMap(), overallNote) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_confirm_creator_screen")
            ) {
                Text(SimlabStrings.pick(lang, "Simpan Hasil Saring", "Save Screening"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isProcessing,
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}
