package com.example.ui.components.booking

import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.util.CalendarDayMeta
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.example.ui.components.shared.ExcelCategoryExportDialog
import com.example.ui.components.shared.ExcelExportCategoryOption
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.components.shared.SimlabConfirmDialog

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
    onDismissExportDialog: () -> Unit,
    kbmExclusions: List<KbmExclusion> = emptyList(),
    kbmExclusionRepository: KbmExclusionRepository? = null,
    showKbmExclusionDialog: Boolean = false,
    onDismissKbmExclusionDialog: () -> Unit = {},
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
) {
    val lang = LocalAppLanguage.current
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
                    Toast.makeText(context, SimlabStrings.pick(lang, "Jam operasional sekolah disimpan & disinkronkan.", "School operating hours saved & synced."), Toast.LENGTH_SHORT).show()
                    onDismissOperationalDialog()
                } else {
                    val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menyimpan jam operasional", "Failed to save operating hours")
                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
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
                        Toast.makeText(context, SimlabStrings.pick(lang, "Jadwal berhasil ditambahkan!", "Schedule added successfully!"), Toast.LENGTH_SHORT).show()
                        onDismissAddDialog()
                    } else {
                        val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(context, "${SimlabStrings.pick(lang, "Gagal", "Failed")}: $err", Toast.LENGTH_LONG).show()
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
                            com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                "Memperbarui jadwal ${updatedBooking.subjectName.ifBlank { updatedBooking.purpose }} (${updatedBooking.dateString.ifBlank { updatedBooking.dayOfWeek }} ${updatedBooking.lessonHour})",
                                userProfile,
                                targetBooking.createdBy,
                                targetBooking.createdByName
                            )
                        )
                        Toast.makeText(context, SimlabStrings.pick(lang, "Jadwal berhasil diperbarui!", "Schedule updated successfully!"), Toast.LENGTH_SHORT).show()
                        onDismissEditDialog()
                    } else {
                        val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(context, "${SimlabStrings.pick(lang, "Gagal", "Failed")}: $err", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    bookingToDelete?.let { targetBooking ->
        val isKbm = targetBooking.isKbmSchedule()
        val scheduleLabel = targetBooking.subjectName.ifBlank { targetBooking.purpose }
        SimlabConfirmDialog(
            title = if (isKbm) SimlabStrings.pick(lang, "Hapus Jadwal KBM Tetap?", "Delete Weekly Class Schedule?") else SimlabStrings.pick(lang, "Konfirmasi Hapus Jadwal", "Confirm Schedule Deletion"),
            message = SimlabStrings.pick(
                lang,
                "Apakah Anda yakin ingin menghapus ${if (isKbm) "KBM Tetap" else "jadwal"} '$scheduleLabel' pada ${targetBooking.labName.ifBlank { targetBooking.labId }} (${targetBooking.dateString.ifBlank { targetBooking.dayOfWeek }})?",
                "Are you sure you want to delete ${if (isKbm) "weekly class" else "schedule"} '$scheduleLabel' in ${targetBooking.labName.ifBlank { targetBooking.labId }} (${targetBooking.dateString.ifBlank { targetBooking.dayOfWeek }})?"
            ),
            confirmText = SimlabStrings.pick(lang, "Ya, Hapus", "Yes, Delete"), icon = Icons.Default.Delete, accentColor = Color(0xFFEF4444), confirmButtonTag = "btn_confirm_delete_schedule",
            onDismiss = onDismissDeleteDialog,
            onConfirm = {
                coroutineScope.launch {
                    val res = bookingRepository.deleteBooking(targetBooking.id)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            userProfile?.id.orEmpty(), userProfile?.name ?: "Pengelola Lab", userProfile?.role ?: "staf_lab",
                            if (isKbm) "DELETE_KBM_TETAP" else "DELETE_SCHEDULE", "LAB_BOOKING", targetBooking.id, targetBooking.labId,
                            com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                                "Menghapus jadwal $scheduleLabel (${targetBooking.dateString.ifBlank { targetBooking.dayOfWeek }} ${targetBooking.lessonHour})",
                                userProfile,
                                targetBooking.createdBy,
                                targetBooking.createdByName
                            )
                        )
                        Toast.makeText(context, SimlabStrings.pick(lang, "Jadwal berhasil dihapus", "Schedule deleted"), Toast.LENGTH_SHORT).show()
                        onDismissDeleteDialog()
                    } else {
                        val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(context, "${SimlabStrings.pick(lang, "Gagal hapus", "Delete failed")}: $err", Toast.LENGTH_LONG).show()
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
                        com.example.domain.shared.AccessPolicy.withNonAdminOwnerAttribution(
                            "Mengganti kelas jadwal ${target.subjectName.ifBlank { target.purpose }} (${target.labId}) dari '${target.borrowerClass.ifBlank { "-" }}' menjadi '$newClass'",
                            userProfile,
                            target.createdBy,
                            target.createdByName
                        )
                    )
                    Toast.makeText(context, SimlabStrings.pick(lang, "Kelas berhasil diganti ke $newClass", "Class changed to $newClass"), Toast.LENGTH_SHORT).show()
                    onDismissSwapDialog()
                } else {
                    val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                    Toast.makeText(context, "${SimlabStrings.pick(lang, "Gagal mengganti kelas", "Failed to change class")}: $err", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    if (showKbmExclusionDialog && kbmExclusionRepository != null) {
        KbmExclusionManagementDialog(
            userProfile = userProfile,
            scopedLabs = scopedLabs,
            exclusions = kbmExclusions,
            kbmExclusionRepository = kbmExclusionRepository,
            auditRepository = auditRepository,
            defaultDateIso = activeIsoForCreate,
            onDismiss = onDismissKbmExclusionDialog
        )
    }

    if (showExportCategoryDialog) {
        val (allModeBookings, periodLabel) = buildScheduleExportPayload(
            viewMode, ScheduleCategoryFilter.ALL, dailySelectedIso, dailySelectedDayName,
            displayedWeekDays, currentMonthYear, activeLabFilter, operationalHours, allBookings, lang, kbmExclusions, operationalPolicy
        )
        val exportOptions = listOf(
            ExcelExportCategoryOption(
                "ALL",
                SimlabStrings.pick(lang, "Semua Jadwal (KBM & Kegiatan)", "All Schedules (Classes & Activities)"),
                SimlabStrings.pick(lang, "Periode $periodLabel", "Period $periodLabel"),
                allModeBookings.size
            ),
            ExcelExportCategoryOption(
                "KBM",
                SimlabStrings.pick(lang, "Kategori: Jadwal KBM Tetap", "Category: Weekly Regular Classes"),
                SimlabStrings.pick(lang, "Hanya slot KBM mingguan efektif • $periodLabel", "Effective weekly class slots only • $periodLabel"),
                allModeBookings.count { it.isKbmSchedule() }
            ),
            ExcelExportCategoryOption(
                "ACTIVITY",
                SimlabStrings.pick(lang, "Kategori: Peminjaman Lab & Kegiatan", "Category: Lab Bookings & Activities"),
                SimlabStrings.pick(lang, "Peminjaman lab & kegiatan non-KBM rutin • $periodLabel", "Lab bookings & non-regular class activities • $periodLabel"),
                allModeBookings.count { !it.isKbmSchedule() }
            )
        )
        ExcelCategoryExportDialog(SimlabStrings.pick(lang, "Ekspor Excel Jadwal Ruang Lab", "Export Lab Room Schedule to Excel"), exportOptions, onDismissExportDialog) { chosen ->
            val exportRows = when (chosen.key) {
                "KBM" -> allModeBookings.filter { it.isKbmSchedule() }
                "ACTIVITY" -> allModeBookings.filter { !it.isKbmSchedule() }
                else -> allModeBookings
            }
            onDismissExportDialog()
            val result = ExcelExportHelper.exportSchedule(
                context, exportRows, activeLabFilter, periodLabel,
                userProfile?.name ?: "Lab Manager", if (chosen.key == "ALL") null else chosen.label, lang
            )
            if (result.isSuccess) Toast.makeText(context, SimlabStrings.pick(lang, "Jadwal (${chosen.label}) berhasil diekspor ke Excel!", "Schedule (${chosen.label}) exported to Excel!"), Toast.LENGTH_SHORT).show()
            else Toast.makeText(context, "${SimlabStrings.pick(lang, "Gagal ekspor", "Export failed")}: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
        }
    }
}
