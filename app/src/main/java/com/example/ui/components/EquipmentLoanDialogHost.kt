package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.example.data.model.Asset
import com.example.data.model.BorrowerType
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LoanStatus
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.LoanRepository
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun EquipmentLoanDialogHost(
    context: Context,
    coroutineScope: CoroutineScope,
    userProfile: UserProfile?,
    labs: List<Lab>,
    scopedLabs: List<Lab>,
    selectedLabId: String,
    allSystemAssets: List<Asset>,
    filteredLoans: List<EquipmentLoan>,
    schoolPersonnel: List<SchoolPersonnel>,
    schoolClasses: List<SchoolClass>,
    schoolMajors: List<SchoolMajor>,
    loanRepository: LoanRepository,
    auditRepository: AuditRepository,
    showCreateDialog: Boolean,
    loanToViewDetail: EquipmentLoan?,
    loanToEdit: EquipmentLoan?,
    loanToDelete: EquipmentLoan?,
    loanToReturn: EquipmentLoan?,
    showExportCategoryDialog: Boolean,
    onDismissCreate: () -> Unit,
    onDismissDetail: () -> Unit,
    onDismissEdit: () -> Unit,
    onDismissDelete: () -> Unit,
    onDismissReturn: () -> Unit,
    onDismissExport: () -> Unit
) {
    if (showCreateDialog) {
        val defaultScopedLab = if (selectedLabId != "ALL" && scopedLabs.any { it.code == selectedLabId }) {
            selectedLabId
        } else {
            scopedLabs.firstOrNull()?.code.orEmpty()
        }
        CreateLoanDialog(
            labs = scopedLabs,
            defaultLabId = defaultScopedLab,
            availableAssets = allSystemAssets.filter { it.availableStock > 0 },
            userProfile = userProfile,
            schoolPersonnel = schoolPersonnel,
            schoolClasses = schoolClasses,
            schoolMajors = schoolMajors,
            onDismiss = onDismissCreate,
            onSubmit = { newLoan ->
                coroutineScope.launch {
                    val res = loanRepository.createLoan(newLoan)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "CREATE_LOAN",
                            entityType = "EQUIPMENT_LOAN",
                            entityId = res.getOrDefault(""),
                            labId = newLoan.labId,
                            details = "Mencatat peminjaman alat oleh ${newLoan.borrowerName} (${newLoan.borrowerClass}): ${newLoan.items.joinToString { "${it.assetName} (${it.quantity}x)" }}"
                        )
                        Toast.makeText(context, "Peminjaman alat berhasil dicatat!", Toast.LENGTH_SHORT).show()
                        onDismissCreate()
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal mencatat peminjaman", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    loanToViewDetail?.let { LoanDetailDialog(loan = it, onDismiss = onDismissDetail) }

    loanToEdit?.let { loan ->
        val editableLabs = (scopedLabs + labs.filter { it.code == loan.labId }).distinctBy { it.code }
        EditLoanDialog(
            loan = loan,
            labs = editableLabs,
            userProfile = userProfile,
            schoolPersonnel = schoolPersonnel,
            schoolClasses = schoolClasses,
            schoolMajors = schoolMajors,
            onDismiss = onDismissEdit,
            onSubmit = { updated ->
                coroutineScope.launch {
                    val result = loanRepository.updateLoan(updated)
                    if (result.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "UPDATE_LOAN",
                            entityType = "EQUIPMENT_LOAN",
                            entityId = updated.id,
                            labId = updated.labId,
                            details = "Memperbarui peminjaman alat oleh ${updated.borrowerName} (${updated.status})"
                        )
                        Toast.makeText(context, "Peminjaman alat diperbarui", Toast.LENGTH_SHORT).show()
                        onDismissEdit()
                    } else {
                        Toast.makeText(context, "Gagal update: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    loanToDelete?.let { loan ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text("Hapus Data Peminjaman Alat?", fontWeight = FontWeight.Bold) },
            text = { Text("Apakah Anda yakin ingin menghapus data peminjaman oleh ${loan.borrowerName} (${loan.items.joinToString { it.assetName }})?") },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val res = loanRepository.deleteLoan(loan.id)
                            if (res.isSuccess) {
                                auditRepository.logActivity(
                                    actorId = userProfile?.id.orEmpty(),
                                    actorName = userProfile?.name ?: "Pengelola Lab",
                                    actorRole = userProfile?.role ?: "staf_lab",
                                    action = "DELETE_LOAN",
                                    entityType = "EQUIPMENT_LOAN",
                                    entityId = loan.id,
                                    labId = loan.labId,
                                    details = "Menghapus riwayat peminjaman alat oleh ${loan.borrowerName}"
                                )
                                Toast.makeText(context, "Data peminjaman alat dihapus", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Gagal menghapus: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            }
                            onDismissDelete()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) { Text("Hapus Peminjaman") }
            },
            dismissButton = { TextButton(onClick = onDismissDelete) { Text("Batal") } }
        )
    }

    loanToReturn?.let { loan ->
        val itemSummary = loan.items.joinToString(", ") { "${it.assetName} (${it.quantity}x)" }.ifBlank { "Alat Lab" }
        SimlabConfirmDialog(
            title = "Konfirmasi Pengembalian Alat",
            message = "Pastikan alat telah diterima kembali dalam kondisi baik. Proses pengembalian untuk ${loan.borrowerName} ($itemSummary)? Stok inventaris akan otomatis dipulihkan.",
            confirmText = "Ya, Kembalikan",
            icon = Icons.AutoMirrored.Filled.AssignmentReturn,
            accentColor = Color(0xFF10B981),
            confirmButtonTag = "btn_confirm_return_loan",
            onConfirm = {
                onDismissReturn()
                coroutineScope.launch {
                    val result = loanRepository.returnLoan(loan.id, loan.items)
                    if (result.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "RETURN_LOAN",
                            entityType = "EQUIPMENT_LOAN",
                            entityId = loan.id,
                            labId = loan.labId,
                            details = "Memproses pengembalian alat oleh ${loan.borrowerName}: $itemSummary"
                        )
                        Toast.makeText(context, "Pengembalian alat berhasil diproses. Stok dikembalikan.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, result.exceptionOrNull()?.message ?: "Gagal memproses pengembalian", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = onDismissReturn
        )
    }

    if (showExportCategoryDialog) {
        val exportOptions = remember(filteredLoans) {
            val allOpt = ExcelExportCategoryOption("ALL", "Semua Transaksi Tampil", "Seluruh peminjaman alat sesuai filter aktif", filteredLoans.size)
            val borrowerOpts = BorrowerType.entries.map { bt ->
                ExcelExportCategoryOption("BORROWER_${bt.code}", "Peminjam: ${bt.displayName}", "Transaksi peminjam kategori ${bt.displayName}", filteredLoans.count { it.borrowerType == bt.code })
            }
            val statusOpts = LoanStatus.entries.map { st ->
                ExcelExportCategoryOption("STATUS_${st.code}", "Status: ${st.displayName}", "Transaksi dengan status ${st.displayName}", filteredLoans.count { it.status == st.code })
            }
            listOf(allOpt) + borrowerOpts + statusOpts
        }
        ExcelCategoryExportDialog(
            title = "Ekspor Excel Peminjaman Alat",
            options = exportOptions,
            onDismiss = onDismissExport,
            onExport = { chosen ->
                val exportRows = when {
                    chosen.key.startsWith("BORROWER_") -> filteredLoans.filter { it.borrowerType == chosen.key.removePrefix("BORROWER_") }
                    chosen.key.startsWith("STATUS_") -> filteredLoans.filter { it.status == chosen.key.removePrefix("STATUS_") }
                    else -> filteredLoans
                }
                onDismissExport()
                ExcelExportHelper.exportEquipmentLoans(
                    context = context,
                    loans = exportRows,
                    labFilter = selectedLabId,
                    actorName = userProfile?.name ?: "Pengelola Lab",
                    categoryLabel = if (chosen.key == "ALL") null else chosen.label
                )
                Toast.makeText(context, "Membuka ekspor Excel (${chosen.label})...", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
