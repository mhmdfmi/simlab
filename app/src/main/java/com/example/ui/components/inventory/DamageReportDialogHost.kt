package com.example.ui.components.inventory

import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.DamageSeverity
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.inventory.DamageReportRepository
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.example.ui.components.shared.ExcelCategoryExportDialog
import com.example.ui.components.shared.ExcelExportCategoryOption
import com.example.ui.components.shared.SimlabConfirmDialog

@Composable
fun DamageReportDialogHost(
    context: Context,
    coroutineScope: CoroutineScope,
    userProfile: UserProfile?,
    labs: List<Lab>,
    scopedLabs: List<Lab>,
    selectedLabId: String,
    filteredReports: List<DamageReport>,
    damageReportRepository: DamageReportRepository,
    auditRepository: AuditRepository,
    showCreateDialog: Boolean,
    reportToViewDetail: DamageReport?,
    pendingStatusUpdate: Triple<DamageReport, DamageReportStatus, String>?,
    reportToDelete: DamageReport?,
    showExportCategoryDialog: Boolean,
    initialAsset: Asset? = null,
    labAssets: List<Asset> = emptyList(),
    sharedWorkstations: List<WorkstationUnit> = emptyList(),
    activeLoans: List<EquipmentLoan> = emptyList(),
    onDismissCreate: () -> Unit,
    onDismissDetail: () -> Unit,
    onRequestDelete: (DamageReport) -> Unit,
    onDismissStatusUpdate: () -> Unit,
    onDismissDelete: () -> Unit,
    onDismissExport: () -> Unit
) {
    val lang = LocalAppLanguage.current
    if (showCreateDialog) {
        val defaultLab = if (selectedLabId != "ALL" && scopedLabs.any { it.code == selectedLabId }) {
            selectedLabId
        } else {
            scopedLabs.firstOrNull()?.code.orEmpty()
        }
        CreateDamageReportDialog(
            labs = scopedLabs,
            defaultLabId = defaultLab,
            userProfile = userProfile,
            initialAsset = initialAsset,
            labAssets = labAssets,
            sharedWorkstations = sharedWorkstations,
            activeLoans = activeLoans,
            onDismiss = onDismissCreate,
            onSubmit = { newReport ->
                coroutineScope.launch {
                    val result = damageReportRepository.createReport(newReport)
                    if (result.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "CREATE_REPORT",
                            entityType = "DAMAGE_REPORT",
                            entityId = result.getOrNull().orEmpty(),
                            labId = newReport.labId,
                            details = "Melaporkan kerusakan '${newReport.assetName}' (${newReport.affectedQuantity} unit, Kondisi: ${newReport.reportedCondition}, Urgensi: ${newReport.damageSeverity.displayName})"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Laporan kerusakan berhasil dicatat & stok disinkronkan!", "Damage report recorded & stock synced!"),
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismissCreate()
                    } else {
                        val errMsg = SimlabStrings.localizeMessage(result.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal mencatat laporan: $errMsg", "Failed to record report: $errMsg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    reportToViewDetail?.let { report ->
        val canAdmin = com.example.domain.shared.AccessPolicy.canOperateLab(userProfile, report.labId, labs)
        val canDelete = canAdmin || (userProfile?.banned != true && report.reportedBy == userProfile?.id)
        ReportDetailDialog(
            report = report,
            canDelete = canDelete,
            onDelete = { onRequestDelete(report) },
            onDismiss = onDismissDetail
        )
    }

    pendingStatusUpdate?.let { (report, nextStatus, actionNote) ->
        val linkedAsset = remember(report.assetId, labAssets) {
            if (report.assetId.isNotBlank()) {
                labAssets.firstOrNull { it.id == report.assetId }
            } else null
        }
        UpdateDamageReportStatusDialog(
            report = report,
            nextStatus = nextStatus,
            defaultActionNote = actionNote,
            linkedAsset = linkedAsset,
            onDismiss = onDismissStatusUpdate,
            onConfirm = { finalNote, repairedSuccess, syncCounts ->
                onDismissStatusUpdate()
                coroutineScope.launch {
                    val res = if (syncCounts != null && syncCounts.size == 4) {
                        damageReportRepository.updateReportStatusWithAssetSync(
                            reportId = report.id,
                            newStatus = nextStatus,
                            actionTaken = finalNote,
                            updatedGood = syncCounts[0],
                            updatedMinor = syncCounts[1],
                            updatedHeavy = syncCounts[2],
                            updatedLost = syncCounts[3]
                        )
                    } else {
                        damageReportRepository.updateReportStatus(
                            reportId = report.id,
                            newStatus = nextStatus,
                            actionTaken = finalNote,
                            repairedSuccess = repairedSuccess
                        )
                    }
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "UPDATE_REPORT_STATUS",
                            entityType = "DAMAGE_REPORT",
                            entityId = report.id,
                            labId = report.labId,
                            details = com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                "Mengubah status laporan '${report.assetName}' menjadi ${nextStatus.displayName}" +
                                    when {
                                        syncCounts != null -> " & menyinkronkan kondisi unit aset"
                                        report.hasAutomaticStockSync && (nextStatus == DamageReportStatus.REJECTED || (nextStatus == DamageReportStatus.RESOLVED && repairedSuccess)) -> " & memulihkan stok aset"
                                        else -> ""
                                    },
                                userProfile,
                                report.reportedBy,
                                report.reporterName
                            )
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Status laporan diperbarui ke ${nextStatus.labelFor(lang)}",
                                "Report status updated to ${nextStatus.labelFor(lang)}"
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val errMsg = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal memperbarui status: $errMsg", "Failed to update status: $errMsg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    reportToDelete?.let { report ->
        val willAutoRestore = report.hasAutomaticStockSync &&
            report.stockSyncState == DamageReport.SYNC_APPLIED &&
            report.reportStatus != DamageReportStatus.RESOLVED &&
            report.reportStatus != DamageReportStatus.REJECTED
        val deleteMsg = if (willAutoRestore) {
            SimlabStrings.pick(
                lang,
                "Hapus permanen laporan '${report.assetName.ifBlank { "Sarana Lab" }}' (${report.labName.ifBlank { report.labId }})? Karena laporan masih aktif, ${report.affectedQuantity} unit terdampak akan otomatis dipulihkan ke stok.",
                "Permanently delete report '${report.assetName.ifBlank { "Lab Facility" }}' (${report.labName.ifBlank { report.labId }})? Because this report is still active, ${report.affectedQuantity} affected unit(s) will be automatically restored to stock."
            )
        } else {
            SimlabStrings.pick(
                lang,
                "Apakah Anda yakin ingin menghapus permanen laporan kerusakan '${report.assetName.ifBlank { "Sarana Lab" }}' (${report.labName.ifBlank { report.labId }})?",
                "Are you sure you want to permanently delete the damage report for '${report.assetName.ifBlank { "Lab Facility" }}' (${report.labName.ifBlank { report.labId }})?"
            )
        }
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Hapus Laporan Kerusakan?", "Delete Damage Report?"),
            message = deleteMsg,
            confirmText = SimlabStrings.pick(lang, "Ya, Hapus", "Yes, Delete"),
            icon = Icons.Default.Delete,
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_delete_report",
            onConfirm = {
                onDismissDelete()
                onDismissDetail()
                coroutineScope.launch {
                    val res = damageReportRepository.deleteReport(report.id)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "DELETE_REPORT",
                            entityType = "DAMAGE_REPORT",
                            entityId = report.id,
                            labId = report.labId,
                            details = com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                "Menghapus laporan kerusakan '${report.assetName}'",
                                userProfile,
                                report.reportedBy,
                                report.reporterName
                            )
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Laporan kerusakan berhasil dihapus.", "Damage report deleted successfully."),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val errMsg = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal menghapus: $errMsg", "Failed to delete: $errMsg"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onDismiss = onDismissDelete
        )
    }

    if (showExportCategoryDialog) {
        val exportOptions = remember(filteredReports, lang) {
            val allOpt = ExcelExportCategoryOption(
                "ALL",
                SimlabStrings.pick(lang, "Semua Laporan Tampil", "All Visible Reports"),
                SimlabStrings.pick(lang, "Seluruh laporan kerusakan sesuai filter aktif", "All damage reports matching the active filter"),
                filteredReports.size
            )
            val sevOpts = DamageSeverity.entries.map { sev ->
                val sevLabel = sev.labelFor(lang)
                ExcelExportCategoryOption(
                    "SEV_${sev.code}",
                    SimlabStrings.pick(lang, "Tingkat: $sevLabel", "Severity: $sevLabel"),
                    SimlabStrings.pick(lang, "Laporan dengan tingkat kerusakan $sevLabel", "Reports with $sevLabel severity"),
                    filteredReports.count { it.severity == sev.code }
                )
            }
            val statusOpts = DamageReportStatus.entries.map { st ->
                val stLabel = st.labelFor(lang)
                ExcelExportCategoryOption(
                    "STATUS_${st.code}",
                    "Status: $stLabel",
                    SimlabStrings.pick(lang, "Laporan berstatus $stLabel", "Reports with status $stLabel"),
                    filteredReports.count { it.status == st.code }
                )
            }
            listOf(allOpt) + sevOpts + statusOpts
        }
        ExcelCategoryExportDialog(
            title = SimlabStrings.pick(lang, "Ekspor Excel Laporan Kerusakan", "Export Damage Reports to Excel"),
            options = exportOptions,
            onDismiss = onDismissExport,
            onExport = { chosen ->
                val exportRows = when {
                    chosen.key.startsWith("SEV_") -> filteredReports.filter { it.severity == chosen.key.removePrefix("SEV_") }
                    chosen.key.startsWith("STATUS_") -> filteredReports.filter { it.status == chosen.key.removePrefix("STATUS_") }
                    else -> filteredReports
                }
                onDismissExport()
                ExcelExportHelper.exportDamageReports(
                    context = context,
                    reports = exportRows,
                    labFilter = selectedLabId,
                    actorName = userProfile?.name ?: SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager"),
                    categoryLabel = if (chosen.key == "ALL") null else chosen.label,
                    language = lang
                )
                Toast.makeText(
                    context,
                    SimlabStrings.pick(lang, "Membuka ekspor Excel (${chosen.label})...", "Opening Excel export (${chosen.label})..."),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }
}
