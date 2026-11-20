package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.example.data.model.BookingStatus
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.SchoolOperationalHours
import com.example.ui.theme.TealDark
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun LabBookingDialogHost(
    context: Context,
    coroutineScope: CoroutineScope,
    userProfile: UserProfile?,
    labs: List<Lab>,
    scopedLabs: List<Lab>,
    selectedLabId: String,
    operationalHours: SchoolOperationalHours,
    filteredBookings: List<LabBooking>,
    bookingRepository: BookingRepository,
    auditRepository: AuditRepository,
    schoolPersonnel: List<SchoolPersonnel>,
    schoolClasses: List<SchoolClass>,
    schoolMajors: List<SchoolMajor>,
    showCreateDialog: Boolean,
    bookingToViewDetail: LabBooking?,
    bookingToApprove: LabBooking?,
    bookingToReject: LabBooking?,
    bookingToComplete: LabBooking?,
    bookingToEdit: LabBooking?,
    bookingToDelete: LabBooking?,
    showExportCategoryDialog: Boolean,
    onDismissCreate: () -> Unit,
    onDismissDetail: () -> Unit,
    onDismissApprove: () -> Unit,
    onDismissReject: () -> Unit,
    onDismissComplete: () -> Unit,
    onDismissEdit: () -> Unit,
    onDismissDelete: () -> Unit,
    onDismissExport: () -> Unit
) {
    if (showCreateDialog) {
        val defaultScopedLab = if (selectedLabId != "ALL" && scopedLabs.any { it.code == selectedLabId }) selectedLabId else scopedLabs.firstOrNull()?.code.orEmpty()
        CreateBookingDialog(
            labs = scopedLabs,
            defaultLabId = defaultScopedLab,
            operationalHours = operationalHours,
            userProfile = userProfile,
            schoolPersonnel = schoolPersonnel,
            schoolClasses = schoolClasses,
            schoolMajors = schoolMajors,
            onDismiss = onDismissCreate,
            onSubmit = { newBooking ->
                coroutineScope.launch {
                    val result = bookingRepository.createBooking(newBooking)
                    if (result.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "CREATE_BOOKING",
                            entityType = "LAB_BOOKING",
                            entityId = result.getOrDefault(""),
                            labId = newBooking.labId,
                            details = "Mencatat peminjaman ruang ${newBooking.labName.ifBlank { newBooking.labId }} oleh ${newBooking.borrowerName} (${newBooking.borrowerClass}) • ${newBooking.purpose}"
                        )
                        Toast.makeText(context, "Peminjaman lab berhasil dicatat!", Toast.LENGTH_SHORT).show()
                        onDismissCreate()
                    } else {
                        Toast.makeText(context, result.exceptionOrNull()?.message ?: "Gagal mencatat peminjaman", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    bookingToViewDetail?.let { BookingDetailDialog(booking = it, onDismiss = onDismissDetail) }

    bookingToReject?.let { booking ->
        RejectBookingDialog(
            booking = booking,
            onDismiss = onDismissReject,
            onConfirmReject = { reason ->
                val finalReason = reason.ifBlank { "Ruangan sedang digunakan / pemeliharaan" }
                coroutineScope.launch {
                    val res = bookingRepository.rejectBooking(booking.id, userProfile?.id.orEmpty(), userProfile?.name ?: "Pengelola Lab", finalReason)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "REJECT_BOOKING",
                            entityType = "LAB_BOOKING",
                            entityId = booking.id,
                            labId = booking.labId,
                            details = "Menolak peminjaman ruang ${booking.labName.ifBlank { booking.labId }} oleh ${booking.borrowerName}: $finalReason"
                        )
                        Toast.makeText(context, "Peminjaman ditolak", Toast.LENGTH_SHORT).show()
                        onDismissReject()
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal menolak peminjaman", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    bookingToEdit?.let { booking ->
        val editableLabs = (scopedLabs + labs.filter { it.code == booking.labId }).distinctBy { it.code }
        EditBookingDialog(
            booking = booking,
            labs = editableLabs,
            operationalHours = operationalHours,
            userProfile = userProfile,
            schoolPersonnel = schoolPersonnel,
            schoolClasses = schoolClasses,
            schoolMajors = schoolMajors,
            onDismiss = onDismissEdit,
            onSubmit = { updated ->
                coroutineScope.launch {
                    val result = bookingRepository.updateBooking(updated)
                    if (result.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "UPDATE_BOOKING",
                            entityType = "LAB_BOOKING",
                            entityId = updated.id,
                            labId = updated.labId,
                            details = "Memperbarui peminjaman ruang ${updated.labName.ifBlank { updated.labId }} (${updated.borrowerName}) • Status: ${updated.status}"
                        )
                        Toast.makeText(context, "Peminjaman berhasil diperbarui", Toast.LENGTH_SHORT).show()
                        onDismissEdit()
                    } else {
                        Toast.makeText(context, "Gagal update: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    bookingToDelete?.let { booking ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text("Hapus Peminjaman Lab?", fontWeight = FontWeight.Bold) },
            text = { Text("Apakah Anda yakin ingin menghapus data peminjaman ${booking.purpose} oleh ${booking.borrowerName} (${booking.labName})?") },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val res = bookingRepository.deleteBooking(booking.id)
                            if (res.isSuccess) {
                                auditRepository.logActivity(
                                    actorId = userProfile?.id.orEmpty(),
                                    actorName = userProfile?.name ?: "Pengelola Lab",
                                    actorRole = userProfile?.role ?: "staf_lab",
                                    action = "DELETE_BOOKING",
                                    entityType = "LAB_BOOKING",
                                    entityId = booking.id,
                                    labId = booking.labId,
                                    details = "Menghapus peminjaman ruang ${booking.labName.ifBlank { booking.labId }} (${booking.borrowerName} - ${booking.purpose})"
                                )
                                Toast.makeText(context, "Data peminjaman lab dihapus", Toast.LENGTH_SHORT).show()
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

    bookingToApprove?.let { booking ->
        val labTitle = if (booking.labId == "ALL" || booking.applyToAllLabs) "Semua Lab" else booking.labName.ifBlank { booking.labId }
        SimlabConfirmDialog(
            title = "Setujui Peminjaman Lab?",
            message = "Apakah Anda yakin ingin menyetujui peminjaman ruang $labTitle oleh ${booking.borrowerName} (${booking.purpose})?",
            confirmText = "Ya, Setujui",
            icon = Icons.Default.CheckCircle,
            accentColor = TealDark,
            confirmButtonTag = "btn_confirm_approve_booking",
            onConfirm = {
                onDismissApprove()
                coroutineScope.launch {
                    val res = bookingRepository.approveBooking(booking.id, userProfile?.id.orEmpty(), userProfile?.name ?: "Pengelola Lab")
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "APPROVE_BOOKING",
                            entityType = "LAB_BOOKING",
                            entityId = booking.id,
                            labId = booking.labId,
                            details = "Menyetujui peminjaman ruang $labTitle oleh ${booking.borrowerName} (${booking.purpose})"
                        )
                        Toast.makeText(context, "Peminjaman disetujui", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal menyetujui peminjaman", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = onDismissApprove
        )
    }

    bookingToComplete?.let { booking ->
        val labTitle = if (booking.labId == "ALL" || booking.applyToAllLabs) "Semua Lab" else booking.labName.ifBlank { booking.labId }
        SimlabConfirmDialog(
            title = "Selesaikan Peminjaman Lab?",
            message = "Tandai kegiatan '${booking.purpose}' oleh ${booking.borrowerName} di $labTitle sebagai selesai dan arsipkan ke riwayat?",
            confirmText = "Ya, Selesaikan",
            icon = Icons.Default.DoneAll,
            accentColor = Color(0xFF0284C7),
            confirmButtonTag = "btn_confirm_complete_booking",
            onConfirm = {
                onDismissComplete()
                coroutineScope.launch {
                    val res = bookingRepository.completeBooking(booking.id)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "COMPLETE_BOOKING",
                            entityType = "LAB_BOOKING",
                            entityId = booking.id,
                            labId = booking.labId,
                            details = "Menandai selesai & mengarsipkan peminjaman $labTitle (${booking.borrowerName})"
                        )
                        Toast.makeText(context, "Peminjaman selesai & diarsipkan", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal menyelesaikan peminjaman", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = onDismissComplete
        )
    }

    if (showExportCategoryDialog) {
        val exportOptions = remember(filteredBookings) {
            val baseOpts = listOf(
                ExcelExportCategoryOption("ALL", "Semua Pengajuan Tampil", "Seluruh peminjaman & kegiatan lab sesuai filter aktif", filteredBookings.size),
                ExcelExportCategoryOption("TYPE_KBM", "Jenis: KBM Tetap", "Khusus jadwal kegiatan belajar mengajar rutin", filteredBookings.count { it.isKbmSchedule() }),
                ExcelExportCategoryOption("TYPE_ACTIVITY", "Jenis: Peminjaman / Kegiatan", "Peminjaman lab non-KBM rutin", filteredBookings.count { !it.isKbmSchedule() })
            )
            val statusOpts = BookingStatus.entries.map { st ->
                ExcelExportCategoryOption("STATUS_${st.code}", "Status: ${st.displayName}", "Ekspor data berstatus ${st.displayName}", filteredBookings.count { it.status == st.code })
            }
            baseOpts + statusOpts
        }
        ExcelCategoryExportDialog(
            title = "Ekspor Excel Peminjaman Lab",
            options = exportOptions,
            onDismiss = onDismissExport,
            onExport = { chosen ->
                val exportRows = when {
                    chosen.key == "TYPE_KBM" -> filteredBookings.filter { it.isKbmSchedule() }
                    chosen.key == "TYPE_ACTIVITY" -> filteredBookings.filter { !it.isKbmSchedule() }
                    chosen.key.startsWith("STATUS_") -> filteredBookings.filter { it.status == chosen.key.removePrefix("STATUS_") }
                    else -> filteredBookings
                }
                onDismissExport()
                ExcelExportHelper.exportLabBookings(
                    context = context,
                    bookings = exportRows,
                    labFilter = selectedLabId,
                    actorName = userProfile?.name ?: "Pengelola Lab",
                    categoryLabel = if (chosen.key == "ALL") null else chosen.label
                )
                Toast.makeText(context, "Membuka ekspor Excel (${chosen.label})...", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
