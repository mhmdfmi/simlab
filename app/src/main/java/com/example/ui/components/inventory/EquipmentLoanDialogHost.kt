package com.example.ui.components.inventory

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
import com.example.data.model.inventory.Asset
import com.example.data.model.booking.BorrowerType
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.example.ui.components.shared.ExcelCategoryExportDialog
import com.example.ui.components.shared.ExcelExportCategoryOption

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
    initialAsset: Asset? = null,
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    sharedWorkstations: List<com.example.data.model.inventory.WorkstationUnit> = emptyList(),
    onDismissCreate: () -> Unit,
    onDismissDetail: () -> Unit,
    onDismissEdit: () -> Unit,
    onDismissDelete: () -> Unit,
    onDismissReturn: () -> Unit,
    onDismissExport: () -> Unit
) {
    val lang = LocalAppLanguage.current
    if (showCreateDialog) {
        val defaultScopedLab = if (selectedLabId != "ALL" && scopedLabs.any { it.code == selectedLabId }) {
            selectedLabId
        } else {
            scopedLabs.firstOrNull()?.code.orEmpty()
        }
        CreateLoanDialog(
            labs = scopedLabs,
            defaultLabId = defaultScopedLab,
            availableAssets = allSystemAssets.filter { com.example.domain.inventory.AssetStockPolicy.isActuallyAvailable(it) },
            userProfile = userProfile,
            schoolPersonnel = schoolPersonnel,
            schoolClasses = schoolClasses,
            schoolMajors = schoolMajors,
            initialAsset = initialAsset,
            operationalPolicy = operationalPolicy,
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
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Peminjaman alat berhasil dicatat!", "Equipment loan recorded successfully!"),
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismissCreate()
                    } else {
                        val err = SimlabStrings.localizeMessage(
                            res.exceptionOrNull()?.message,
                            lang,
                            "Gagal mencatat peminjaman",
                            "Failed to record loan"
                        )
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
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
                            details = com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                "Memperbarui peminjaman alat oleh ${updated.borrowerName} (${updated.status})",
                                userProfile,
                                loan.createdBy,
                                loan.createdByName
                            )
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Peminjaman alat diperbarui", "Equipment loan updated"),
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismissEdit()
                    } else {
                        val err = SimlabStrings.localizeMessage(
                            result.exceptionOrNull()?.message,
                            lang,
                            "Gagal memperbarui peminjaman",
                            "Failed to update loan"
                        )
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    loanToDelete?.let { loan ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text(localizedText("Hapus Data Peminjaman Alat?", "Delete Equipment Loan?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    localizedText(
                        "Apakah Anda yakin ingin menghapus data peminjaman oleh ${loan.borrowerName} (${loan.items.joinToString { it.assetName }})?",
                        "Are you sure you want to delete the loan by ${loan.borrowerName} (${loan.items.joinToString { it.assetName }})?"
                    )
                )
            },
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
                                    details = com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                        "Menghapus riwayat peminjaman alat oleh ${loan.borrowerName}",
                                        userProfile,
                                        loan.createdBy,
                                        loan.createdByName
                                    )
                                )
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Data peminjaman alat dihapus", "Equipment loan deleted"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                val err = SimlabStrings.localizeMessage(
                                    res.exceptionOrNull()?.message,
                                    lang,
                                    "Gagal menghapus peminjaman",
                                    "Failed to delete loan"
                                )
                                Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                            }
                            onDismissDelete()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) { Text(localizedText("Hapus Peminjaman", "Delete Loan")) }
            },
            dismissButton = { TextButton(onClick = onDismissDelete) { Text(SimlabStrings.cancel(lang)) } }
        )
    }

    loanToReturn?.let { loan ->
        val itemSummary = loan.items.joinToString(", ") { "${it.assetName} (${it.quantity}x)" }
            .ifBlank { localizedText("Aset Lab", "Lab Asset") }
        ReturnLoanDialog(
            loan = loan,
            allSystemAssets = allSystemAssets,
            sharedWorkstations = sharedWorkstations,
            onDismiss = onDismissReturn,
            onConfirm = { assessments ->
                onDismissReturn()
                coroutineScope.launch {
                    val result = loanRepository.returnLoan(
                        loanId = loan.id,
                        items = loan.items,
                        assessments = assessments,
                        returnedByUid = userProfile?.id.orEmpty(),
                        returnedByName = userProfile?.name.orEmpty()
                    )
                    if (result.isSuccess) {
                        val issueSummary = assessments.filter { it.minorDamageQty + it.heavyDamageQty + it.lostQty > 0 }
                            .joinToString("; ") { a ->
                                "ID ${a.assetId}: Baik=${a.goodQty}, R.Ringan=${a.minorDamageQty}, R.Berat=${a.heavyDamageQty}, Hilang=${a.lostQty}"
                            }
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "RETURN_LOAN",
                            entityType = "EQUIPMENT_LOAN",
                            entityId = loan.id,
                            labId = loan.labId,
                            details = com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                "Memproses pengembalian alat oleh ${loan.borrowerName}: $itemSummary" +
                                    if (issueSummary.isNotBlank()) " [Temuan: $issueSummary]" else "",
                                userProfile,
                                loan.createdBy,
                                loan.createdByName
                            )
                        )
                        Toast.makeText(
                            context,
                            if (issueSummary.isNotBlank()) {
                                SimlabStrings.pick(
                                    lang,
                                    "Pengembalian diproses & laporan kerusakan otomatis dibuat.",
                                    "Return processed & automatic damage report(s) created."
                                )
                            } else {
                                SimlabStrings.pick(
                                    lang,
                                    "Pengembalian alat berhasil diproses. Stok dikembalikan.",
                                    "Equipment return processed. Stock restored."
                                )
                            },
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val err = SimlabStrings.localizeMessage(
                            result.exceptionOrNull()?.message,
                            lang,
                            "Gagal memproses pengembalian",
                            "Failed to process return"
                        )
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showExportCategoryDialog) {
        val exportOptions = remember(filteredLoans, lang) {
            val allOpt = ExcelExportCategoryOption(
                "ALL",
                SimlabStrings.pick(lang, "Semua Transaksi Tampil", "All Visible Transactions"),
                SimlabStrings.pick(lang, "Seluruh peminjaman alat sesuai filter aktif", "All equipment loans matching active filters"),
                filteredLoans.size
            )
            val borrowerOpts = BorrowerType.entries.map { bt ->
                val btLabel = bt.labelFor(lang)
                ExcelExportCategoryOption(
                    "BORROWER_${bt.code}",
                    SimlabStrings.pick(lang, "Peminjam: $btLabel", "Borrower: $btLabel"),
                    SimlabStrings.pick(lang, "Transaksi peminjam kategori $btLabel", "Loans for borrower type $btLabel"),
                    filteredLoans.count { it.borrowerType == bt.code }
                )
            }
            val statusOpts = LoanStatus.entries.map { st ->
                val stLabel = st.labelFor(lang)
                ExcelExportCategoryOption(
                    "STATUS_${st.code}",
                    SimlabStrings.pick(lang, "Status: $stLabel", "Status: $stLabel"),
                    SimlabStrings.pick(lang, "Transaksi dengan status $stLabel", "Transactions with status $stLabel"),
                    filteredLoans.count { it.status == st.code }
                )
            }
            listOf(allOpt) + borrowerOpts + statusOpts
        }
        ExcelCategoryExportDialog(
            title = "${SimlabStrings.exportExcel(lang)} ${SimlabStrings.equipmentLoans(lang)}",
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
