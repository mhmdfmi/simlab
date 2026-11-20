package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BookingStatus
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SchoolOperationalHours
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.theme.TealDark
import com.example.util.ScheduleTimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun EditBookingDialog(
    booking: LabBooking,
    labs: List<Lab>,
    operationalHours: SchoolOperationalHours,
    userProfile: UserProfile?,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolMajors: List<SchoolMajor> = emptyList(),
    onDismiss: () -> Unit,
    onSubmit: (LabBooking) -> Unit
) {
    val isoFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val initialIso = remember(booking) {
        booking.dateString.ifBlank {
            booking.startTime?.toDate()?.let { isoFormat.format(it) }
                ?: isoFormat.format(Calendar.getInstance().time)
        }
    }
    val initialRange = remember(booking) { ScheduleTimeUtils.parseTimeRange(booking.lessonHour) }
    val canApplyAllLabs = (userProfile?.isPermanentCreatorWeb == true || userProfile?.userRole == UserRole.KAPROG) &&
        !booking.isKbmSchedule()

    val scopedClasses = remember(schoolClasses, userProfile) {
        MultiMajorScopePolicy.filterScopedClassesForUser(schoolClasses, userProfile)
    }
    val scopedMajors = remember(schoolMajors, userProfile) {
        MultiMajorScopePolicy.selectableMajorsForFilter(schoolMajors, userProfile)
    }
    val personnelOptions = remember(schoolPersonnel) { buildPersonnelDropdownOptions(schoolPersonnel) }
    val classMajorOptions = remember(scopedClasses, scopedMajors) { buildClassMajorDropdownOptions(scopedClasses, scopedMajors) }

    var selectedLabCode by remember { mutableStateOf(booking.labId) }
    var borrowerName by remember { mutableStateOf(booking.borrowerName) }
    var isOtherBorrowerName by remember { mutableStateOf(resolveInitialOtherMode(booking.borrowerName, personnelOptions)) }
    var borrowerClass by remember { mutableStateOf(booking.borrowerClass) }
    var isOtherBorrowerClass by remember { mutableStateOf(resolveInitialOtherMode(booking.borrowerClass, classMajorOptions)) }
    var purpose by remember { mutableStateOf(booking.purpose) }
    var dateString by remember { mutableStateOf(initialIso) }
    var startTimeText by remember {
        mutableStateOf(
            initialRange?.let { ScheduleTimeUtils.formatMinutes(it.startMinutes) }
                ?: booking.startTime?.toDate()?.let { SimpleDateFormat("HH:mm", Locale.US).format(it) }
                ?: operationalHours.startTime
        )
    }
    var endTimeText by remember {
        mutableStateOf(
            initialRange?.let { ScheduleTimeUtils.formatMinutes(it.endMinutes) }
                ?: booking.endTime?.toDate()?.let { SimpleDateFormat("HH:mm", Locale.US).format(it) }
                ?: "10:00"
        )
    }
    var isFullDay by remember { mutableStateOf(booking.isFullDay) }
    var overrideKbm by remember { mutableStateOf(booking.overrideKbm) }
    var transitionMinutes by remember { mutableIntStateOf(booking.transitionMinutes) }
    var status by remember { mutableStateOf(booking.status) }
    var proofPhotoBase64 by remember { mutableStateOf(booking.proofPhotoBase64) }
    var proofPhotoCapturedAt by remember { mutableStateOf(booking.proofPhotoCapturedAt) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Peminjaman Lab", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Ruang Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val labCodes = remember(labs, booking.labId) {
                    labs.map { it.code }.ifEmpty { listOf(booking.labId).filter { it.isNotBlank() && it != "ALL" } }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (canApplyAllLabs) {
                        val allLabel = if (userProfile?.isPermanentCreatorWeb == true) {
                            "Semua Lab"
                        } else {
                            "Semua Lab ${userProfile?.assignedMajorCode.orEmpty()}".trim()
                        }
                        ConditionFilterChip(label = allLabel, isSelected = selectedLabCode == "ALL", onClick = { selectedLabCode = "ALL" })
                    }
                    labCodes.forEach { lCode ->
                        ConditionFilterChip(label = lCode, isSelected = selectedLabCode == lCode, onClick = { selectedLabCode = lCode })
                    }
                }

                ProofPhotoPickerCard(
                    proofPhotoBase64 = proofPhotoBase64,
                    proofPhotoCapturedAt = proofPhotoCapturedAt,
                    isRequired = false,
                    isEditMode = true,
                    onPhotoSelected = { b64, ts ->
                        proofPhotoBase64 = b64
                        proofPhotoCapturedAt = ts
                        validationError = null
                    }
                )

                MasterDropdownWithOther(
                    label = "Nama Peminjam / Penanggung Jawab *",
                    options = personnelOptions,
                    selectedValue = borrowerName,
                    isOtherMode = isOtherBorrowerName,
                    onSelectOption = { opt -> borrowerName = opt.value; isOtherBorrowerName = false; validationError = null },
                    onSelectOther = { isOtherBorrowerName = true; borrowerName = ""; validationError = null },
                    onManualValueChange = { borrowerName = it; validationError = null },
                    manualInputLabel = "Ketik Nama Peminjam Manual *",
                    manualInputPlaceholder = "mis. Nama Siswa / Tamu / Peminjam",
                    placeholderText = "Pilih Guru / Staff...",
                    dropdownTestTag = "dropdown_edit_booking_borrower_name",
                    manualTestTag = "input_edit_booking_borrower_name_other"
                )
                MasterDropdownWithOther(
                    label = "Kelas / Jurusan *",
                    options = classMajorOptions,
                    selectedValue = borrowerClass,
                    isOtherMode = isOtherBorrowerClass,
                    onSelectOption = { opt -> borrowerClass = opt.value; isOtherBorrowerClass = false; validationError = null },
                    onSelectOther = { isOtherBorrowerClass = true; borrowerClass = ""; validationError = null },
                    onManualValueChange = { borrowerClass = it; validationError = null },
                    manualInputLabel = "Ketik Kelas / Jurusan Manual *",
                    manualInputPlaceholder = "mis. XII A / Ekstrakurikuler",
                    placeholderText = "Pilih Kelas / Jurusan...",
                    dropdownTestTag = "dropdown_edit_booking_borrower_class",
                    manualTestTag = "input_edit_booking_borrower_class_other"
                )
                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text("Keperluan / Mata Pelajaran") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (!booking.isKbmSchedule()) {
                    PickerTriggerField("Tanggal Pemakaian Lab", dateString.ifBlank { "Pilih dari kalender" }, Icons.Default.CalendarMonth, { showDatePicker = true })

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sehari Penuh (Full Day)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Gantikan KBM penuh tanggal ini", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = isFullDay,
                            onCheckedChange = { checked ->
                                isFullDay = checked
                                if (checked) {
                                    overrideKbm = true
                                    startTimeText = operationalHours.startTime
                                    endTimeText = operationalHours.endTime
                                }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Kurangi / Timpa KBM Tetap", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Potong waktu KBM sesuai kegiatan", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = overrideKbm || isFullDay,
                            onCheckedChange = { checked -> if (!isFullDay) overrideKbm = checked }
                        )
                    }

                    if (!isFullDay) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PickerTriggerField("Jam Mulai", "$startTimeText WIB", Icons.Default.Schedule, { showStartTimePicker = true }, Modifier.weight(1f))
                            PickerTriggerField("Jam Selesai", "$endTimeText WIB", Icons.Default.Schedule, { showEndTimePicker = true }, Modifier.weight(1f))
                        }
                        if (overrideKbm) {
                            Text("Jeda Transisi Pasca Kegiatan:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0, 15, 30, 60).forEach { mins ->
                                    ConditionFilterChip(
                                        label = if (mins == 0) "Langsung (0 mnt)" else "+$mins mnt",
                                        isSelected = transitionMinutes == mins,
                                        onClick = { transitionMinutes = mins }
                                    )
                                }
                            }
                        }
                    }
                }

                Text("Status Peminjaman:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BookingStatus.entries.forEach { st ->
                        ConditionFilterChip(label = st.displayName, isSelected = status == st.code, onClick = { status = st.code })
                    }
                }

                if (validationError != null) {
                    Text(validationError!!, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = borrowerName.trim()
                    if (trimmedName.isBlank()) {
                        validationError = if (isOtherBorrowerName) "Nama Peminjam wajib diketik manual." else "Nama Peminjam wajib dipilih."
                        return@Button
                    }
                    val trimmedClass = borrowerClass.trim()
                    if (trimmedClass.isBlank()) {
                        validationError = if (isOtherBorrowerClass) "Kelas / Jurusan wajib diketik manual." else "Kelas / Jurusan wajib dipilih."
                        return@Button
                    }

                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(
                        labId = selectedLabCode,
                        labs = labs,
                        actor = userProfile,
                        preferGlobalShared = userProfile?.isPermanentCreatorWeb == true && booking.effectiveScopeType() == LabBooking.SCOPE_SHARED_GLOBAL
                    )
                    val labName = if (selectedLabCode == "ALL") {
                        if (scopeMeta.scopeType == LabBooking.SCOPE_MAJOR_ALL && scopeMeta.majorCode.isNotBlank()) {
                            "Semua Lab ${scopeMeta.majorCode}"
                        } else {
                            "Semua Lab"
                        }
                    } else {
                        labs.firstOrNull { it.code == selectedLabCode }?.name ?: selectedLabCode
                    }
                    val preservedPhoto = proofPhotoBase64.ifBlank { booking.proofPhotoBase64 }
                    val preservedCapturedAt = proofPhotoCapturedAt.ifBlank { booking.proofPhotoCapturedAt }

                    if (booking.isKbmSchedule()) {
                        onSubmit(
                            booking.copy(
                                labId = selectedLabCode,
                                labName = labName,
                                majorId = scopeMeta.majorId,
                                majorCode = scopeMeta.majorCode,
                                scopeType = scopeMeta.scopeType,
                                borrowerName = trimmedName,
                                borrowerClass = trimmedClass,
                                purpose = purpose.trim().ifBlank { booking.purpose },
                                proofPhotoBase64 = preservedPhoto,
                                proofPhotoCapturedAt = preservedCapturedAt,
                                status = status
                            )
                        )
                    } else {
                        val dayName = ScheduleTimeUtils.dayNameFromIsoDate(dateString)
                        if (dayName.isBlank()) {
                            validationError = "Format tanggal harus YYYY-MM-DD."
                            return@Button
                        }
                        val sStr = if (isFullDay) operationalHours.startTime else startTimeText
                        val eStr = if (isFullDay) operationalHours.endTime else endTimeText
                        val timestamps = ScheduleTimeUtils.buildTimestampsForDate(dateString, sStr, eStr)
                        if (timestamps == null) {
                            validationError = "Jam mulai & selesai tidak valid."
                            return@Button
                        }
                        val sMin = ScheduleTimeUtils.parseTimeMinutes(sStr) ?: 0
                        val eMin = ScheduleTimeUtils.parseTimeMinutes(eStr) ?: 0
                        val formattedHour = if (isFullDay) {
                            "${ScheduleTimeUtils.formatMinutes(sMin)} - ${ScheduleTimeUtils.formatMinutes(eMin)} (Sehari Penuh)"
                        } else {
                            "${ScheduleTimeUtils.formatMinutes(sMin)} - ${ScheduleTimeUtils.formatMinutes(eMin)}"
                        }
                        onSubmit(
                            booking.copy(
                                labId = selectedLabCode,
                                labName = labName,
                                majorId = scopeMeta.majorId,
                                majorCode = scopeMeta.majorCode,
                                scopeType = scopeMeta.scopeType,
                                borrowerName = trimmedName,
                                borrowerClass = trimmedClass,
                                purpose = purpose.trim().ifBlank { booking.purpose },
                                dayOfWeek = dayName,
                                dateString = dateString.trim(),
                                lessonHour = formattedHour,
                                isFullDay = isFullDay,
                                overrideKbm = overrideKbm || isFullDay,
                                transitionMinutes = if (isFullDay || !overrideKbm) 0 else transitionMinutes,
                                applyToAllLabs = selectedLabCode == "ALL",
                                proofPhotoBase64 = preservedPhoto,
                                proofPhotoCapturedAt = preservedCapturedAt,
                                startTime = timestamps.first,
                                endTime = timestamps.second,
                                status = status
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )

    if (showDatePicker) {
        MaterialCalendarDatePickerModal(dateString, { showDatePicker = false }) { iso, _, _, _ ->
            dateString = iso; validationError = null; showDatePicker = false
        }
    }
    if (showStartTimePicker) {
        val initMins = ScheduleTimeUtils.parseTimeMinutes(startTimeText) ?: (7 * 60)
        MaterialClockTimePickerModal("Jam Mulai Pemakaian Lab", initMins / 60, initMins % 60, { showStartTimePicker = false }) { _, _, formatted ->
            startTimeText = formatted; validationError = null; showStartTimePicker = false
        }
    }
    if (showEndTimePicker) {
        val initMins = ScheduleTimeUtils.parseTimeMinutes(endTimeText) ?: (10 * 60)
        MaterialClockTimePickerModal("Jam Selesai Pemakaian Lab", initMins / 60, initMins % 60, { showEndTimePicker = false }) { _, _, formatted ->
            endTimeText = formatted; validationError = null; showEndTimePicker = false
        }
    }
}
