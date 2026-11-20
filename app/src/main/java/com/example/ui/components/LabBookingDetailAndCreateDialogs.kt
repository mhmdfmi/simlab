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
import com.example.data.model.BorrowerType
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
fun CreateBookingDialog(
    labs: List<Lab>,
    defaultLabId: String,
    operationalHours: SchoolOperationalHours,
    userProfile: UserProfile?,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolMajors: List<SchoolMajor> = emptyList(),
    onDismiss: () -> Unit,
    onSubmit: (LabBooking) -> Unit
) {
    val isoFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val todayIso = remember { isoFormat.format(Calendar.getInstance().time) }
    val tomorrowIso = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }.let { isoFormat.format(it.time) }
    }
    val canApplyAllLabs = userProfile?.isPermanentCreatorWeb == true || userProfile?.userRole == UserRole.KAPROG
    val scopedClasses = remember(schoolClasses, userProfile) {
        MultiMajorScopePolicy.filterScopedClassesForUser(schoolClasses, userProfile)
    }
    val scopedMajors = remember(schoolMajors, userProfile) {
        MultiMajorScopePolicy.selectableMajorsForFilter(schoolMajors, userProfile)
    }
    val personnelOptions = remember(schoolPersonnel) { buildPersonnelDropdownOptions(schoolPersonnel) }
    val classMajorOptions = remember(scopedClasses, scopedMajors) { buildClassMajorDropdownOptions(scopedClasses, scopedMajors) }

    val initialLab = remember(defaultLabId, labs, canApplyAllLabs) {
        when {
            defaultLabId == "ALL" && canApplyAllLabs -> "ALL"
            defaultLabId.isNotBlank() && labs.any { it.code.equals(defaultLabId, ignoreCase = true) } -> defaultLabId
            else -> labs.firstOrNull()?.code.orEmpty()
        }
    }
    var selectedLabCode by remember { mutableStateOf(initialLab) }
    var borrowerType by remember { mutableStateOf(BorrowerType.TEACHER) }
    var borrowerName by remember { mutableStateOf("") }
    var isOtherBorrowerName by remember { mutableStateOf(false) }
    var borrowerClass by remember { mutableStateOf("") }
    var isOtherBorrowerClass by remember { mutableStateOf(false) }
    var purpose by remember { mutableStateOf("") }
    var dateString by remember { mutableStateOf(todayIso) }
    var startTimeText by remember { mutableStateOf(operationalHours.startTime) }
    var endTimeText by remember { mutableStateOf("10:00") }
    var isFullDay by remember { mutableStateOf(false) }
    var overrideKbm by remember { mutableStateOf(false) }
    var transitionMinutes by remember { mutableIntStateOf(0) }
    var proofPhotoBase64 by remember { mutableStateOf("") }
    var proofPhotoCapturedAt by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Peminjaman / Kegiatan Lab", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Pilih Ruang Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val labCodes = remember(labs) { labs.map { it.code } }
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
                    isRequired = true,
                    isEditMode = false,
                    onPhotoSelected = { b64, ts ->
                        proofPhotoBase64 = b64
                        proofPhotoCapturedAt = ts
                        validationError = null
                    }
                )

                Text("Tipe Peminjam:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConditionFilterChip(label = "Guru Pengajar", isSelected = borrowerType == BorrowerType.TEACHER, onClick = { borrowerType = BorrowerType.TEACHER })
                    ConditionFilterChip(label = "Siswa", isSelected = borrowerType == BorrowerType.STUDENT, onClick = { borrowerType = BorrowerType.STUDENT })
                }

                MasterDropdownWithOther(
                    label = "Nama Peminjam / Penanggung Jawab *",
                    options = personnelOptions,
                    selectedValue = borrowerName,
                    isOtherMode = isOtherBorrowerName,
                    onSelectOption = { opt ->
                        borrowerName = opt.value
                        isOtherBorrowerName = false
                        validationError = null
                    },
                    onSelectOther = {
                        isOtherBorrowerName = true
                        borrowerName = ""
                        validationError = null
                    },
                    onManualValueChange = {
                        borrowerName = it
                        validationError = null
                    },
                    manualInputLabel = "Ketik Nama Peminjam Manual *",
                    manualInputPlaceholder = "mis. Nama Siswa / Tamu / Peminjam",
                    placeholderText = "Pilih Guru / Staff...",
                    emptyListHint = "Belum ada data Guru & Staff — pilih Lainnya untuk input manual",
                    dropdownTestTag = "dropdown_booking_borrower_name",
                    manualTestTag = "input_booking_borrower_name_other"
                )
                MasterDropdownWithOther(
                    label = "Kelas / Jurusan *",
                    options = classMajorOptions,
                    selectedValue = borrowerClass,
                    isOtherMode = isOtherBorrowerClass,
                    onSelectOption = { opt ->
                        borrowerClass = opt.value
                        isOtherBorrowerClass = false
                        validationError = null
                    },
                    onSelectOther = {
                        isOtherBorrowerClass = true
                        borrowerClass = ""
                        validationError = null
                    },
                    onManualValueChange = {
                        borrowerClass = it
                        validationError = null
                    },
                    manualInputLabel = "Ketik Kelas / Jurusan Manual *",
                    manualInputPlaceholder = "mis. XII A / Ekstrakurikuler",
                    placeholderText = "Pilih Kelas / Jurusan...",
                    emptyListHint = "Daftar Kelas/Jurusan kosong — pilih Lainnya untuk input manual",
                    dropdownTestTag = "dropdown_booking_borrower_class",
                    manualTestTag = "input_booking_borrower_class_other"
                )
                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text("Keperluan / Nama Kegiatan") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Tanggal Kegiatan (Kalender):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConditionFilterChip(label = "Hari Ini", isSelected = dateString == todayIso, onClick = { dateString = todayIso; validationError = null })
                    ConditionFilterChip(label = "Besok", isSelected = dateString == tomorrowIso, onClick = { dateString = tomorrowIso; validationError = null })
                }
                PickerTriggerField(
                    label = "Tanggal Pemakaian Lab",
                    valueText = dateString.ifBlank { "Pilih dari kalender" },
                    icon = Icons.Default.CalendarMonth,
                    onClick = { showDatePicker = true }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Kegiatan Sehari Penuh (Full Day)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Menggantikan seluruh jadwal KBM pada tanggal ini (${operationalHours.startTime}-${operationalHours.endTime} WIB)",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                        Text("Konfirmasi Kurangi / Timpa KBM Tetap", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Waktu KBM tetap pada tanggal ini akan otomatis dikurangi jam kegiatan", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = overrideKbm || isFullDay,
                        onCheckedChange = { checked -> if (!isFullDay) overrideKbm = checked }
                    )
                }

                if (!isFullDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickerTriggerField("Jam Mulai (WIB)", "$startTimeText WIB", Icons.Default.Schedule, { showStartTimePicker = true }, Modifier.weight(1f))
                        PickerTriggerField("Jam Selesai (WIB)", "$endTimeText WIB", Icons.Default.Schedule, { showEndTimePicker = true }, Modifier.weight(1f))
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

                if (validationError != null) {
                    Text(validationError!!, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedLabCode.isNotBlank(),
                onClick = {
                    if (proofPhotoBase64.isBlank()) {
                        validationError = "Foto bukti orang yang meminjam wajib diambil/diunggah sebelum menyimpan."
                        return@Button
                    }
                    val trimmedBorrowerName = borrowerName.trim()
                    if (trimmedBorrowerName.isBlank()) {
                        validationError = if (isOtherBorrowerName) "Nama Peminjam wajib diketik manual." else "Nama Peminjam wajib dipilih."
                        return@Button
                    }
                    val trimmedBorrowerClass = borrowerClass.trim()
                    if (trimmedBorrowerClass.isBlank()) {
                        validationError = if (isOtherBorrowerClass) "Kelas / Jurusan wajib diketik manual." else "Kelas / Jurusan wajib dipilih."
                        return@Button
                    }
                    val dayName = ScheduleTimeUtils.dayNameFromIsoDate(dateString)
                    if (dayName.isBlank()) {
                        validationError = "Format tanggal harus YYYY-MM-DD (mis. $todayIso)."
                        return@Button
                    }
                    val sStr = if (isFullDay) operationalHours.startTime else startTimeText
                    val eStr = if (isFullDay) operationalHours.endTime else endTimeText
                    val timestamps = ScheduleTimeUtils.buildTimestampsForDate(dateString, sStr, eStr)
                    if (timestamps == null) {
                        validationError = "Jam mulai & selesai tidak valid (gunakan HH:mm, jam selesai > mulai)."
                        return@Button
                    }

                    val sMin = ScheduleTimeUtils.parseTimeMinutes(sStr) ?: 0
                    val eMin = ScheduleTimeUtils.parseTimeMinutes(eStr) ?: 0
                    val formattedLessonHour = if (isFullDay) {
                        "${ScheduleTimeUtils.formatMinutes(sMin)} - ${ScheduleTimeUtils.formatMinutes(eMin)} (Sehari Penuh)"
                    } else {
                        "${ScheduleTimeUtils.formatMinutes(sMin)} - ${ScheduleTimeUtils.formatMinutes(eMin)}"
                    }

                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(
                        labId = selectedLabCode,
                        labs = labs,
                        actor = userProfile,
                        preferGlobalShared = userProfile?.isPermanentCreatorWeb == true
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

                    onSubmit(
                        LabBooking(
                            labId = selectedLabCode,
                            labName = labName,
                            majorId = scopeMeta.majorId,
                            majorCode = scopeMeta.majorCode,
                            scopeType = scopeMeta.scopeType,
                            borrowerType = borrowerType.code,
                            borrowerName = trimmedBorrowerName,
                            borrowerClass = trimmedBorrowerClass,
                            purpose = purpose.trim().ifBlank { "Praktikum Laboratorium" },
                            bookingType = "REGULAR",
                            dayOfWeek = dayName,
                            dateString = dateString.trim(),
                            lessonHour = formattedLessonHour,
                            isFullDay = isFullDay,
                            overrideKbm = overrideKbm || isFullDay,
                            transitionMinutes = if (isFullDay || !overrideKbm) 0 else transitionMinutes,
                            applyToAllLabs = selectedLabCode == "ALL",
                            proofPhotoBase64 = proofPhotoBase64,
                            proofPhotoCapturedAt = proofPhotoCapturedAt,
                            startTime = timestamps.first,
                            endTime = timestamps.second,
                            status = BookingStatus.APPROVED.code,
                            createdBy = userProfile?.id.orEmpty(),
                            createdByName = userProfile?.name ?: "Pengelola Lab",
                            decidedBy = userProfile?.id.orEmpty(),
                            decidedByName = userProfile?.name ?: "Pengelola Lab"
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Setujui & Catat")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )

    if (showDatePicker) {
        MaterialCalendarDatePickerModal(
            initialIsoDate = dateString,
            onDismiss = { showDatePicker = false },
            onDateSelected = { iso, _, _, _ ->
                dateString = iso
                validationError = null
                showDatePicker = false
            }
        )
    }
    if (showStartTimePicker) {
        val initMins = ScheduleTimeUtils.parseTimeMinutes(startTimeText) ?: (7 * 60)
        MaterialClockTimePickerModal("Jam Mulai Pemakaian Lab", initMins / 60, initMins % 60, { showStartTimePicker = false }) { _, _, formatted ->
            startTimeText = formatted
            validationError = null
            showStartTimePicker = false
        }
    }
    if (showEndTimePicker) {
        val initMins = ScheduleTimeUtils.parseTimeMinutes(endTimeText) ?: (10 * 60)
        MaterialClockTimePickerModal("Jam Selesai Pemakaian Lab", initMins / 60, initMins % 60, { showEndTimePicker = false }) { _, _, formatted ->
            endTimeText = formatted
            validationError = null
            showEndTimePicker = false
        }
    }
}
