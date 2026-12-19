package com.example.ui.components.booking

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
import com.example.data.model.booking.BookingStatus
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.example.ui.components.shared.ExcelCategoryExportDialog
import com.example.ui.components.shared.ExcelExportCategoryOption
import com.example.ui.components.shared.SimlabConfirmDialog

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
    prefilledLabCode: String? = null,
    prefilledPurpose: String? = null,
    bookingToViewDetail: LabBooking?,
    bookingToApprove: LabBooking?,
    bookingToReject: LabBooking?,
    bookingToComplete: LabBooking?,
    bookingToEdit: LabBooking?,
    bookingToDelete: LabBooking?,
    showExportCategoryDialog: Boolean,
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    onDismissCreate: () -> Unit,
    onDismissDetail: () -> Unit,
    onDismissApprove: () -> Unit,
    onDismissReject: () -> Unit,
    onDismissComplete: () -> Unit,
    onDismissEdit: () -> Unit,
    onDismissDelete: () -> Unit,
    onDismissExport: () -> Unit
) {
    val lang = LocalAppLanguage.current
    if (showCreateDialog) {
        val defaultScopedLab = when {
            !prefilledLabCode.isNullOrBlank() && scopedLabs.any { it.code.equals(prefilledLabCode, ignoreCase = true) } ->
                scopedLabs.first { it.code.equals(prefilledLabCode, ignoreCase = true) }.code
            selectedLabId != "ALL" && scopedLabs.any { it.code == selectedLabId } -> selectedLabId
            else -> scopedLabs.firstOrNull()?.code.orEmpty()
        }
        CreateBookingDialog(
            labs = scopedLabs,
            defaultLabId = defaultScopedLab,
            operationalHours = operationalHours,
            userProfile = userProfile,
            schoolPersonnel = schoolPersonnel,
            schoolClasses = schoolClasses,
            schoolMajors = schoolMajors,
            defaultPurpose = prefilledPurpose.orEmpty(),
            operationalPolicy = operationalPolicy,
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
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Peminjaman lab berhasil dicatat!", "Lab booking recorded successfully!"),
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismissCreate()
                    } else {
                        val err = SimlabStrings.localizeMessage(
                            result.exceptionOrNull()?.message,
                            lang,
                            "Gagal mencatat peminjaman",
                            "Failed to record booking"
                        )
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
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
                val finalReason = reason.ifBlank {
                    SimlabStrings.pick(
                        lang,
                        "Ruang lab sedang digunakan / dalam perawatan",
                        "Lab room is currently occupied / under maintenance"
                    )
                }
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
                            details = com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                "Menolak peminjaman ruang ${booking.labName.ifBlank { booking.labId }} oleh ${booking.borrowerName}: $finalReason",
                                userProfile,
                                booking.createdBy,
                                booking.createdByName
                            )
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Peminjaman lab ditolak", "Lab booking rejected"),
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismissReject()
                    } else {
                        val err = SimlabStrings.localizeMessage(
                            res.exceptionOrNull()?.message,
                            lang,
                            "Gagal menolak peminjaman",
                            "Failed to reject booking"
                        )
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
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
            operationalPolicy = operationalPolicy,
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
                            details = com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                "Memperbarui peminjaman ruang ${updated.labName.ifBlank { updated.labId }} (${updated.borrowerName}) • Status: ${updated.status}",
                                userProfile,
                                booking.createdBy,
                                booking.createdByName
                            )
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Peminjaman lab berhasil diperbarui", "Lab booking updated"),
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismissEdit()
                    } else {
                        val err = SimlabStrings.localizeMessage(
                            result.exceptionOrNull()?.message,
                            lang,
                            "Gagal memperbarui peminjaman",
                            "Failed to update booking"
                        )
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    bookingToDelete?.let { booking ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text(localizedText("Hapus Peminjaman Lab?", "Delete Lab Booking?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    localizedText(
                        "Apakah Anda yakin ingin menghapus data peminjaman ${booking.purpose} oleh ${booking.borrowerName} (${booking.labName})?",
                        "Are you sure you want to delete the booking '${booking.purpose}' by ${booking.borrowerName} (${booking.labName})?"
                    )
                )
            },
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
                                    details = com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                        "Menghapus peminjaman ruang ${booking.labName.ifBlank { booking.labId }} (${booking.borrowerName} - ${booking.purpose})",
                                        userProfile,
                                        booking.createdBy,
                                        booking.createdByName
                                    )
                                )
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Data peminjaman lab dihapus", "Lab booking deleted"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                val err = SimlabStrings.localizeMessage(
                                    res.exceptionOrNull()?.message,
                                    lang,
                                    "Gagal menghapus peminjaman",
                                    "Failed to delete booking"
                                )
                                Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                            }
                            onDismissDelete()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) { Text(localizedText("Hapus Peminjaman", "Delete Booking")) }
            },
            dismissButton = { TextButton(onClick = onDismissDelete) { Text(SimlabStrings.cancel(lang)) } }
        )
    }

    bookingToApprove?.let { booking ->
        val labTitle = if (booking.labId == "ALL" || booking.applyToAllLabs) SimlabStrings.allLabRooms(lang) else booking.labName.ifBlank { booking.labId }
        SimlabConfirmDialog(
            title = localizedText("Setujui Peminjaman Lab?", "Approve Lab Booking?"),
            message = localizedText(
                "Apakah Anda yakin ingin menyetujui peminjaman ruang lab $labTitle oleh ${booking.borrowerName} (${booking.purpose})?",
                "Approve booking for lab room $labTitle by ${booking.borrowerName} (${booking.purpose})?"
            ),
            confirmText = localizedText("Ya, Setujui", "Yes, Approve"),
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
                            details = com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                "Menyetujui peminjaman ruang $labTitle oleh ${booking.borrowerName} (${booking.purpose})",
                                userProfile,
                                booking.createdBy,
                                booking.createdByName
                            )
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Peminjaman lab disetujui", "Lab booking approved"),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val err = SimlabStrings.localizeMessage(
                            res.exceptionOrNull()?.message,
                            lang,
                            "Gagal menyetujui peminjaman",
                            "Failed to approve booking"
                        )
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = onDismissApprove
        )
    }

    bookingToComplete?.let { booking ->
        val labTitle = if (booking.labId == "ALL" || booking.applyToAllLabs) SimlabStrings.allLabRooms(lang) else booking.labName.ifBlank { booking.labId }
        SimlabConfirmDialog(
            title = localizedText("Selesaikan Peminjaman Lab?", "Complete Lab Booking?"),
            message = localizedText(
                "Tandai kegiatan '${booking.purpose}' oleh ${booking.borrowerName} di $labTitle sebagai selesai dan arsipkan ke riwayat?",
                "Mark '${booking.purpose}' by ${booking.borrowerName} at $labTitle as completed and archive it?"
            ),
            confirmText = localizedText("Ya, Selesaikan", "Yes, Complete"),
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
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Peminjaman lab selesai & diarsipkan", "Lab booking completed & archived"),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val err = SimlabStrings.localizeMessage(
                            res.exceptionOrNull()?.message,
                            lang,
                            "Gagal menyelesaikan peminjaman",
                            "Failed to complete booking"
                        )
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = onDismissComplete
        )
    }

    if (showExportCategoryDialog) {
        val exportOptions = remember(filteredBookings, lang) {
            val baseOpts = listOf(
                ExcelExportCategoryOption(
                    "ALL",
                    SimlabStrings.pick(lang, "Semua Pengajuan Tampil", "All Visible Bookings"),
                    SimlabStrings.pick(lang, "Seluruh peminjaman & kegiatan ruang lab sesuai filter aktif", "All lab room bookings & activities matching active filters"),
                    filteredBookings.size
                ),
                ExcelExportCategoryOption(
                    "TYPE_KBM",
                    SimlabStrings.pick(lang, "Jenis: KBM Tetap", "Type: Regular Class"),
                    SimlabStrings.pick(lang, "Khusus jadwal kegiatan belajar mengajar rutin", "Regular scheduled teaching classes only"),
                    filteredBookings.count { it.isKbmSchedule() }
                ),
                ExcelExportCategoryOption(
                    "TYPE_ACTIVITY",
                    SimlabStrings.pick(lang, "Jenis: Peminjaman Lab / Kegiatan", "Type: Lab Booking / Activity"),
                    SimlabStrings.pick(lang, "Peminjaman ruang lab non-KBM rutin", "Non-regular class lab room bookings"),
                    filteredBookings.count { !it.isKbmSchedule() }
                )
            )
            val statusOpts = BookingStatus.entries.map { st ->
                val stLabel = st.labelFor(lang)
                ExcelExportCategoryOption(
                    "STATUS_${st.code}",
                    SimlabStrings.pick(lang, "Status: $stLabel", "Status: $stLabel"),
                    SimlabStrings.pick(lang, "Ekspor data berstatus $stLabel", "Export records with status $stLabel"),
                    filteredBookings.count { it.status == st.code }
                )
            }
            baseOpts + statusOpts
        }
        ExcelCategoryExportDialog(
            title = "${SimlabStrings.exportExcel(lang)} ${SimlabStrings.labBookings(lang)}",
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
