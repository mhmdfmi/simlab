package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolPersonnel
import com.example.data.model.SchoolSubject
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.SchoolOperationalHours
import com.example.data.repository.SystemConfigRepository
import com.example.util.CalendarDayMeta
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun ScheduleDialogHost(
    context: Context,
    coroutineScope: CoroutineScope,
    userProfile: UserProfile?,
    labs: List<Lab>,
    scopedLabs: List<Lab>,
    adminLabs: List<Lab>,
    operationalHours: SchoolOperationalHours,
    activeLabFilter: String,
    viewMode: ScheduleViewMode,
    dailySelectedIso: String,
    dailySelectedDayName: String,
    displayedWeekDays: List<CalendarDayMeta>,
    currentMonthYear: Pair<Int, Int>,
    activeIsoForCreate: String,
    categoryFilter: ScheduleCategoryFilter,
    allBookings: List<LabBooking>,
    schoolPersonnel: List<SchoolPersonnel>,
    schoolClasses: List<SchoolClass>,
    schoolSubjects: List<SchoolSubject>,
    bookingRepository: BookingRepository,
    systemConfigRepository: SystemConfigRepository,
    auditRepository: AuditRepository,
    showDatePickerDialog: Boolean,
    showOperationalDialog: Boolean,
    selectedBookingForDetail: LabBooking?,
    showAddScheduleDialog: Boolean,
    bookingToEdit: LabBooking?,
    bookingToDelete: LabBooking?,
    bookingToSwapClass: LabBooking?,
    showExportCategoryDialog: Boolean,
    onDismissDatePicker: () -> Unit,
    onSelectCustomDate: (String) -> Unit,
    onDismissOperationalDialog: () -> Unit,
    onDismissDetail: () -> Unit,
    onDismissAddDialog: () -> Unit,
    onDismissEditDialog: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onDismissSwapDialog: () -> Unit,
    onDismissExportDialog: () -> Unit
) {
    if (showDatePickerDialog) {
        MaterialCalendarDatePickerModal(dailySelectedIso, onDismissDatePicker) { chosenIso, _, _, _ ->
            onSelectCustomDate(chosenIso)
        }
    }
    if (showOperationalDialog) {
        SchoolOperationalHoursDialog(operationalHours, onDismissOperationalDialog) { newStart, newEnd, newDays ->
            coroutineScope.launch {
                val res = systemConfigRepository.updateSchoolOperationalHours(
                    newStart, newEnd, newDays,
                    userProfile?.id.orEmpty(), userProfile?.name ?: "Creator Web"
                )
                if (res.isSuccess) {
                    auditRepository.logActivity(
                        userProfile?.id.orEmpty(), userProfile?.name ?: "Creator Web", userProfile?.role ?: "creator_web",
                        "UPDATE_SCHOOL_HOURS", "SYSTEM", "app_state", "ALL",
                        "Mengubah jam operasional sekolah menjadi $newStart - $newEnd WIB (${newDays.joinToString(", ")})"
                    )
                    Toast.makeText(context, "Jam operasional sekolah disimpan & disinkronkan.", Toast.LENGTH_SHORT).show()
                    onDismissOperationalDialog()
                } else {
                    Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal menyimpan jam operasional", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    selectedBookingForDetail?.let { ScheduleDetailDialog(it, onDismissDetail) }

    if (showAddScheduleDialog) {
        val availableLabs = if (adminLabs.isNotEmpty()) adminLabs else scopedLabs
        AddEditScheduleDialog(
            labs = availableLabs, operationalHours = operationalHours, defaultIsoDate = activeIsoForCreate, existingBooking = null,
            userProfile = userProfile, schoolPersonnel = schoolPersonnel, schoolClasses = schoolClasses, schoolSubjects = schoolSubjects,
            defaultIsRecurring = categoryFilter == ScheduleCategoryFilter.KBM_ONLY,
            onDismiss = onDismissAddDialog,
            onSubmit = { newBooking ->
                coroutineScope.launch {
                    val res = bookingRepository.createBooking(newBooking)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            userProfile?.id.orEmpty(), userProfile?.name ?: "Pengelola Lab", userProfile?.role ?: "staf_lab",
                            if (newBooking.isKbmSchedule()) "CREATE_KBM_TETAP" else "CREATE_SCHEDULE", "LAB_BOOKING", res.getOrDefault(""), newBooking.labId,
                            "Menambahkan ${if (newBooking.overrideKbm) "kegiatan override KBM" else "jadwal"} ${newBooking.subjectName.ifBlank { newBooking.purpose }} di ${newBooking.labName.ifBlank { newBooking.labId }} (${newBooking.dateString.ifBlank { newBooking.dayOfWeek }} ${newBooking.lessonHour})"
                        )
                        Toast.makeText(context, "Jadwal berhasil ditambahkan!", Toast.LENGTH_SHORT).show()
                        onDismissAddDialog()
                    } else {
                        Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    bookingToEdit?.let { targetBooking ->
        val editableLabs = if (targetBooking.isKbmSchedule()) {
            (adminLabs + labs.filter { it.code == targetBooking.labId }).distinctBy { it.code }
        } else {
            (scopedLabs + labs.filter { it.code == targetBooking.labId }).distinctBy { it.code }
        }
        AddEditScheduleDialog(
            labs = editableLabs, operationalHours = operationalHours, defaultIsoDate = targetBooking.dateString.ifBlank { activeIsoForCreate },
            existingBooking = targetBooking, userProfile = userProfile, schoolPersonnel = schoolPersonnel, schoolClasses = schoolClasses, schoolSubjects = schoolSubjects,
            onDismiss = onDismissEditDialog,
            onSubmit = { updatedBooking ->
                coroutineScope.launch {
                    val res = bookingRepository.updateBooking(updatedBooking)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            userProfile?.id.orEmpty(), userProfile?.name ?: "Pengelola Lab", userProfile?.role ?: "staf_lab",
                            if (updatedBooking.isKbmSchedule()) "UPDATE_KBM_TETAP" else "UPDATE_SCHEDULE", "LAB_BOOKING", updatedBooking.id, updatedBooking.labId,
                            "Memperbarui jadwal ${updatedBooking.subjectName.ifBlank { updatedBooking.purpose }} (${updatedBooking.dateString.ifBlank { updatedBooking.dayOfWeek }} ${updatedBooking.lessonHour})"
                        )
                        Toast.makeText(context, "Jadwal berhasil diperbarui!", Toast.LENGTH_SHORT).show()
                        onDismissEditDialog()
                    } else {
                        Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    bookingToDelete?.let { targetBooking ->
        val isKbm = targetBooking.isKbmSchedule()
        val scheduleLabel = targetBooking.subjectName.ifBlank { targetBooking.purpose }
        SimlabConfirmDialog(
            title = if (isKbm) "Hapus Jadwal KBM Tetap?" else "Konfirmasi Hapus Jadwal",
            message = "Apakah Anda yakin ingin menghapus ${if (isKbm) "KBM Tetap" else "jadwal"} '$scheduleLabel' pada ${targetBooking.labName.ifBlank { targetBooking.labId }} (${targetBooking.dateString.ifBlank { targetBooking.dayOfWeek }})?",
            confirmText = "Ya, Hapus", icon = Icons.Default.Delete, accentColor = Color(0xFFEF4444), confirmButtonTag = "btn_confirm_delete_schedule",
            onDismiss = onDismissDeleteDialog,
            onConfirm = {
                coroutineScope.launch {
                    val res = bookingRepository.deleteBooking(targetBooking.id)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            userProfile?.id.orEmpty(), userProfile?.name ?: "Pengelola Lab", userProfile?.role ?: "staf_lab",
                            if (isKbm) "DELETE_KBM_TETAP" else "DELETE_SCHEDULE", "LAB_BOOKING", targetBooking.id, targetBooking.labId,
                            "Menghapus jadwal $scheduleLabel (${targetBooking.dateString.ifBlank { targetBooking.dayOfWeek }} ${targetBooking.lessonHour})"
                        )
                        Toast.makeText(context, "Jadwal berhasil dihapus", Toast.LENGTH_SHORT).show()
                        onDismissDeleteDialog()
                    } else {
                        Toast.makeText(context, "Gagal hapus: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    bookingToSwapClass?.let { target ->
        QuickSwapClassDialog(booking = target, schoolClasses = schoolClasses, userProfile = userProfile, onDismiss = onDismissSwapDialog) { newClass ->
            coroutineScope.launch {
                val res = bookingRepository.swapBookingClass(target.id, newClass)
                if (res.isSuccess) {
                    auditRepository.logActivity(
                        userProfile?.id.orEmpty(), userProfile?.name ?: "Pengelola Lab", userProfile?.role ?: "staf_lab",
                        "SWAP_SCHEDULE_CLASS", "LAB_BOOKING", target.id, target.labId,
                        "Mengganti kelas jadwal ${target.subjectName.ifBlank { target.purpose }} (${target.labId}) dari '${target.borrowerClass.ifBlank { "-" }}' menjadi '$newClass'"
                    )
                    Toast.makeText(context, "Kelas berhasil diganti ke $newClass", Toast.LENGTH_SHORT).show()
                    onDismissSwapDialog()
                } else {
                    Toast.makeText(context, "Gagal mengganti kelas: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    if (showExportCategoryDialog) {
        val (allModeBookings, periodLabel) = buildScheduleExportPayload(
            viewMode, ScheduleCategoryFilter.ALL, dailySelectedIso, dailySelectedDayName,
            displayedWeekDays, currentMonthYear, activeLabFilter, operationalHours, allBookings
        )
        val exportOptions = listOf(
            ExcelExportCategoryOption("ALL", "Semua Jadwal (KBM & Kegiatan)", "Periode $periodLabel", allModeBookings.size),
            ExcelExportCategoryOption("KBM", "Kategori: Jadwal KBM Tetap", "Hanya slot KBM mingguan efektif • $periodLabel", allModeBookings.count { it.isKbmSchedule() }),
            ExcelExportCategoryOption("ACTIVITY", "Kategori: Peminjaman & Kegiatan", "Peminjaman lab & kegiatan non-KBM rutin • $periodLabel", allModeBookings.count { !it.isKbmSchedule() })
        )
        ExcelCategoryExportDialog("Ekspor Excel Jadwal Lab", exportOptions, onDismissExportDialog) { chosen ->
            val exportRows = when (chosen.key) {
                "KBM" -> allModeBookings.filter { it.isKbmSchedule() }
                "ACTIVITY" -> allModeBookings.filter { !it.isKbmSchedule() }
                else -> allModeBookings
            }
            onDismissExportDialog()
            val result = ExcelExportHelper.exportSchedule(
                context, exportRows, activeLabFilter, periodLabel,
                userProfile?.name ?: "Pengelola Lab", if (chosen.key == "ALL") null else chosen.label
            )
            if (result.isSuccess) Toast.makeText(context, "Jadwal (${chosen.label}) berhasil diekspor ke Excel!", Toast.LENGTH_SHORT).show()
            else Toast.makeText(context, "Gagal ekspor: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
        }
    }
}
