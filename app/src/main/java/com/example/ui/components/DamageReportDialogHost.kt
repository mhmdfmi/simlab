package com.example.ui.components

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
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.DamageSeverity
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.DamageReportRepository
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.theme.TealDark
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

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
    onDismissCreate: () -> Unit,
    onDismissDetail: () -> Unit,
    onRequestDelete: (DamageReport) -> Unit,
    onDismissStatusUpdate: () -> Unit,
    onDismissDelete: () -> Unit,
    onDismissExport: () -> Unit
) {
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
                            details = "Melaporkan kerusakan '${newReport.assetName}' (Urgensi: ${newReport.damageSeverity.displayName})"
                        )
                        Toast.makeText(context, "Laporan kerusakan berhasil dicatat!", Toast.LENGTH_SHORT).show()
                        onDismissCreate()
                    } else {
                        Toast.makeText(context, "Gagal mencatat laporan: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    reportToViewDetail?.let { report ->
        val matchedLab = labs.firstOrNull { it.code.equals(report.labId, ignoreCase = true) }
        val canAdmin = if (matchedLab != null) MultiMajorScopePolicy.canUserApproveInLab(userProfile, matchedLab) else userProfile?.canAdminLab(report.labId) == true
        val canDelete = canAdmin || (userProfile?.banned != true && report.reportedBy == userProfile?.id)
        ReportDetailDialog(
            report = report,
            canDelete = canDelete,
            onDelete = { onRequestDelete(report) },
            onDismiss = onDismissDetail
        )
    }

    pendingStatusUpdate?.let { (report, nextStatus, actionNote) ->
        SimlabConfirmDialog(
            title = "Ubah Status Laporan?",
            message = "Apakah Anda yakin ingin mengubah status laporan '${report.assetName.ifBlank { "Sarana Lab" }}' (${report.labName.ifBlank { report.labId }}) menjadi '${nextStatus.displayName}'?",
            confirmText = "Ya, Perbarui",
            icon = when (nextStatus) {
                DamageReportStatus.VERIFIED -> Icons.Default.Check
                DamageReportStatus.IN_REPAIR -> Icons.Default.Construction
                DamageReportStatus.RESOLVED -> Icons.Default.DoneAll
                else -> Icons.Default.Warning
            },
            accentColor = when (nextStatus) {
                DamageReportStatus.IN_REPAIR -> Color(0xFFF59E0B)
                DamageReportStatus.RESOLVED -> Color(0xFF10B981)
                else -> TealDark
            },
            confirmButtonTag = "btn_confirm_report_status",
            onConfirm = {
                onDismissStatusUpdate()
                coroutineScope.launch {
                    val res = damageReportRepository.updateReportStatus(report.id, nextStatus, actionNote)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "UPDATE_REPORT_STATUS",
                            entityType = "DAMAGE_REPORT",
                            entityId = report.id,
                            labId = report.labId,
                            details = "Mengubah status laporan '${report.assetName}' menjadi ${nextStatus.displayName}"
                        )
                        Toast.makeText(context, "Status laporan diperbarui ke ${nextStatus.displayName}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Gagal memperbarui status: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = onDismissStatusUpdate
        )
    }

    reportToDelete?.let { report ->
        SimlabConfirmDialog(
            title = "Hapus Laporan Kerusakan?",
            message = "Apakah Anda yakin ingin menghapus permanen laporan kerusakan '${report.assetName.ifBlank { "Sarana Lab" }}' (${report.labName.ifBlank { report.labId }})?",
            confirmText = "Ya, Hapus",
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
                            details = "Menghapus laporan kerusakan '${report.assetName}'"
                        )
                        Toast.makeText(context, "Laporan kerusakan berhasil dihapus.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Gagal menghapus: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = onDismissDelete
        )
    }

    if (showExportCategoryDialog) {
        val exportOptions = remember(filteredReports) {
            val allOpt = ExcelExportCategoryOption("ALL", "Semua Laporan Tampil", "Seluruh laporan kerusakan sesuai filter aktif", filteredReports.size)
            val sevOpts = DamageSeverity.entries.map { sev ->
                ExcelExportCategoryOption("SEV_${sev.code}", "Tingkat: ${sev.displayName}", "Laporan dengan tingkat kerusakan ${sev.displayName}", filteredReports.count { it.severity == sev.code })
            }
            val statusOpts = DamageReportStatus.entries.map { st ->
                ExcelExportCategoryOption("STATUS_${st.code}", "Status: ${st.displayName}", "Laporan berstatus ${st.displayName}", filteredReports.count { it.status == st.code })
            }
            listOf(allOpt) + sevOpts + statusOpts
        }
        ExcelCategoryExportDialog(
            title = "Ekspor Excel Laporan Kerusakan",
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
                    actorName = userProfile?.name ?: "Pengelola Lab",
                    categoryLabel = if (chosen.key == "ALL") null else chosen.label
                )
                Toast.makeText(context, "Membuka ekspor Excel (${chosen.label})...", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
