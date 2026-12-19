package com.example.ui.screens.procurement

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.procurement.ProcurementDecision
import com.example.data.model.procurement.ProcurementItemDecision
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.inventory.CategoryRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.WorkstationRepository
import com.example.data.repository.procurement.ProcurementRepository
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.report.shared.ReportType
import com.example.ui.components.procurement.ProcurementDetailDialog
import com.example.ui.components.procurement.ProcurementFormDialog
import com.example.ui.components.procurement.ProcurementScreenItemsDialog
import com.example.ui.components.reporting.PrintReportDialog
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusRedText
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun ProcurementDialogsHost(
    context: Context,
    lang: AppLanguage,
    scope: CoroutineScope,
    userProfile: UserProfile?,
    isCreator: Boolean,
    isReadOnlyMaintenance: Boolean,
    selectedLabId: String,
    labs: List<Lab>,
    scopedLabs: List<Lab>,
    majors: List<SchoolMajor>,
    categories: List<AssetCategory>,
    allRequests: List<ProcurementRequest>,
    selectedApprovedForBulk: List<ProcurementRequest>,
    showFormDialog: Boolean,
    requestToEdit: ProcurementRequest?,
    selectedDetailRequest: ProcurementRequest?,
    requestToScreen: ProcurementRequest?,
    requestToBypassScreen: ProcurementRequest?,
    requestToDelete: ProcurementRequest?,
    requestToPrint: ProcurementRequest?,
    showBulkApproveDialog: Boolean,
    isMutating: Boolean,
    canPrintForm: Boolean,
    generalInfo: SystemGeneralInfo,
    reportSignatory: SystemReportSignatory,
    schoolLogoBase64: String,
    operationalPolicy: SystemOperationalPolicy,
    procurementRepository: ProcurementRepository,
    inventoryRepository: InventoryRepository?,
    consumableRepository: ConsumableRepository?,
    workstationRepository: WorkstationRepository?,
    reportSignatureRepository: ReportSignatureRepository?,
    appPreferencesRepository: AppPreferencesRepository?,
    auditRepository: AuditRepository?,
    reportVerificationRepository: ReportVerificationRepository?,
    onSetMutating: (Boolean) -> Unit,
    onCloseForm: () -> Unit,
    onOpenEdit: (ProcurementRequest) -> Unit,
    onClearDetail: () -> Unit,
    onOpenScreen: (ProcurementRequest) -> Unit,
    onClearScreen: (String?) -> Unit,
    onOpenBypass: (ProcurementRequest) -> Unit,
    onClearBypass: (String?) -> Unit,
    onOpenDelete: (ProcurementRequest) -> Unit,
    onClearDelete: (Boolean) -> Unit,
    onOpenPrint: (ProcurementRequest) -> Unit,
    onClearPrint: () -> Unit,
    onCloseBulkApprove: (Boolean) -> Unit,
    showFeedback: (String, String) -> Unit
) {
    if (showFormDialog && userProfile != null) {
        val scopedProcurementCategories = remember(categories) {
            categories.filter { it.effectiveScope() == CategoryScope.PROCUREMENT }
                .ifEmpty { CategoryRepository.DEFAULT_PROCUREMENT_CATEGORIES }
        }
        ProcurementFormDialog(
            existingRequest = requestToEdit,
            scopedLabs = if (isCreator) labs else scopedLabs,
            categories = scopedProcurementCategories,
            defaultLabId = selectedLabId,
            isSubmitting = isMutating,
            onSave = { draft, submitNow ->
                onSetMutating(true)
                scope.launch {
                    val result = procurementRepository.saveDraft(
                        draft = draft,
                        actor = userProfile,
                        submitNow = submitNow,
                        operationalPolicy = operationalPolicy
                    )
                    onSetMutating(false)
                    result.onSuccess {
                        onCloseForm()
                        onClearDetail()
                        showFeedback(
                            if (submitNow) "Pengajuan berhasil diajukan." else "Draft pengajuan disimpan.",
                            if (submitNow) "Request submitted." else "Draft saved."
                        )
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = onCloseForm
        )
    }

    val liveDetailRequest = selectedDetailRequest?.let { current ->
        allRequests.firstOrNull { it.id == current.id } ?: current
    }
    if (liveDetailRequest != null) {
        ProcurementDetailDialog(
            request = liveDetailRequest,
            userProfile = userProfile,
            labs = labs,
            isReadOnlyMaintenance = isReadOnlyMaintenance,
            isProcessing = isMutating,
            onEdit = {
                onClearDetail()
                onOpenEdit(liveDetailRequest)
            },
            onSubmitDraft = {
                val actor = userProfile ?: return@ProcurementDetailDialog
                onSetMutating(true)
                scope.launch {
                    val result = procurementRepository.submit(liveDetailRequest, actor, operationalPolicy = operationalPolicy)
                    onSetMutating(false)
                    result.onSuccess {
                        onClearDetail()
                        showFeedback("Pengajuan berhasil diajukan.", "Request submitted.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onCancelRequest = { note ->
                val actor = userProfile ?: return@ProcurementDetailDialog
                onSetMutating(true)
                scope.launch {
                    val result = procurementRepository.cancel(liveDetailRequest.id, note, actor)
                    onSetMutating(false)
                    result.onSuccess {
                        onClearDetail()
                        showFeedback("Pengajuan dibatalkan.", "Request cancelled.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDeleteRequest = { onOpenDelete(liveDetailRequest) },
            onApproveStage = { stage, state, note ->
                val actor = userProfile ?: return@ProcurementDetailDialog
                onSetMutating(true)
                scope.launch {
                    val result = procurementRepository.decide(liveDetailRequest.id, stage, state, note, actor)
                    onSetMutating(false)
                    result.onSuccess {
                        onClearDetail()
                        showFeedback("Keputusan tahap berhasil disimpan.", "Stage decision saved.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onOpenScreenDialog = {
                onClearDetail()
                onOpenScreen(liveDetailRequest)
            },
            onBypassAndScreen = if (isCreator) {
                {
                    onClearDetail()
                    onOpenBypass(liveDetailRequest)
                }
            } else null,
            onPrintForm = if (canPrintForm) {
                {
                    onClearDetail()
                    onOpenPrint(liveDetailRequest)
                }
            } else null,
            onExportExcel = {
                ExcelExportHelper.exportProcurementRequest(
                    context = context,
                    request = liveDetailRequest,
                    actorName = userProfile?.name.orEmpty().ifBlank { userProfile?.email.orEmpty().ifBlank { "Lab Manager" } },
                    language = lang
                ).onSuccess {
                    showFeedback("Ekspor XLSX berhasil.", "XLSX export succeeded.")
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        SimlabStrings.localizeMessage(err.message, lang),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = onClearDetail
        )
    }

    val screenTarget = requestToScreen
    if (screenTarget != null && userProfile != null) {
        ProcurementScreenItemsDialog(
            request = screenTarget,
            isProcessing = isMutating,
            onConfirmScreen = { decisions, overallNote ->
                onSetMutating(true)
                scope.launch {
                    val result = procurementRepository.screen(screenTarget.id, decisions, overallNote, userProfile)
                    onSetMutating(false)
                    result.onSuccess {
                        onClearScreen(screenTarget.id)
                        showFeedback("Hasil penyaringan disimpan.", "Screening saved.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { onClearScreen(null) }
        )
    }

    val bypassTarget = requestToBypassScreen
    if (bypassTarget != null && userProfile != null) {
        ProcurementScreenItemsDialog(
            request = bypassTarget,
            isProcessing = isMutating,
            onConfirmScreen = { decisions, overallNote ->
                onSetMutating(true)
                scope.launch {
                    val result = procurementRepository.creatorBypassAndScreen(
                        requestId = bypassTarget.id,
                        decisions = decisions,
                        overallNote = overallNote,
                        actor = userProfile
                    )
                    onSetMutating(false)
                    result.onSuccess {
                        onClearBypass(bypassTarget.id)
                        showFeedback("Bypass & penyaringan langsung berhasil disimpan.", "Bypass & direct screening saved.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { onClearBypass(null) }
        )
    }

    val deleteTarget = requestToDelete
    if (deleteTarget != null && userProfile != null) {
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Hapus Pengajuan?", "Delete Request?"),
            message = SimlabStrings.pick(
                lang,
                "Yakin menghapus pengajuan ${deleteTarget.requestNo} (${deleteTarget.title})?",
                "Are you sure you want to delete ${deleteTarget.requestNo} (${deleteTarget.title})?"
            ),
            confirmText = SimlabStrings.delete(lang),
            accentColor = StatusRedText,
            confirmButtonTag = "btn_confirm_delete_procurement",
            isProcessing = isMutating,
            onConfirm = {
                onSetMutating(true)
                scope.launch {
                    val result = procurementRepository.delete(deleteTarget, userProfile)
                    onSetMutating(false)
                    result.onSuccess {
                        onClearDelete(true)
                        showFeedback("Pengajuan dihapus.", "Request deleted.")
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { onClearDelete(false) }
        )
    }

    if (showBulkApproveDialog && userProfile != null) {
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Terima Semua Item Terpilih?", "Accept All Selected Items?"),
            message = SimlabStrings.pick(
                lang,
                "Semua item pada ${selectedApprovedForBulk.size} pengajuan terpilih akan ditandai Diterima & Disaring Creator.",
                "All items across ${selectedApprovedForBulk.size} selected requests will be marked Accepted & Screened."
            ),
            confirmText = SimlabStrings.pick(lang, "Terima Semua", "Accept All"),
            confirmButtonTag = "btn_confirm_bulk_accept_procurement",
            isProcessing = isMutating,
            onConfirm = {
                onSetMutating(true)
                scope.launch {
                    var successCount = 0
                    var firstError: String? = null
                    selectedApprovedForBulk.forEach { req ->
                        val allAccepted = req.items.indices.associate { idx ->
                            idx.toString() to ProcurementItemDecision(
                                decision = ProcurementDecision.ACCEPTED.code,
                                note = ""
                            )
                        }
                        val res = procurementRepository.screen(
                            requestId = req.id,
                            decisions = allAccepted,
                            overallNote = "Diterima seluruhnya via saring massal Creator Web.",
                            actor = userProfile
                        )
                        res.onSuccess { successCount++ }
                            .onFailure { if (firstError == null) firstError = it.message }
                    }
                    onSetMutating(false)
                    onCloseBulkApprove(true)
                    if (firstError == null) {
                        showFeedback("$successCount pengajuan berhasil disaring.", "$successCount requests screened.")
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(firstError, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { onCloseBulkApprove(false) }
        )
    }

    val printTarget = requestToPrint
    if (printTarget != null &&
        inventoryRepository != null &&
        consumableRepository != null &&
        workstationRepository != null &&
        reportSignatureRepository != null &&
        appPreferencesRepository != null &&
        auditRepository != null
    ) {
        PrintReportDialog(
            initialType = ReportType.PROCUREMENT,
            initialRequest = printTarget,
            lockTargetType = true,
            userProfile = userProfile,
            labs = labs,
            majors = majors,
            generalInfo = generalInfo,
            reportSignatory = reportSignatory,
            schoolLogoBase64 = schoolLogoBase64,
            requests = allRequests,
            inventoryRepository = inventoryRepository,
            consumableRepository = consumableRepository,
            workstationRepository = workstationRepository,
            reportSignatureRepository = reportSignatureRepository,
            appPreferencesRepository = appPreferencesRepository,
            auditRepository = auditRepository,
            reportVerificationRepository = reportVerificationRepository,
            onDismiss = onClearPrint
        )
    }
}
