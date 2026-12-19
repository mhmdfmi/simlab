package com.example.ui.components.booking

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
import com.example.data.model.booking.BookingStatus
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.CalendarDayOperationalMode
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.domain.shared.SchoolCalendarResolver
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.ScheduleTimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.MasterDropdownWithOther
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.components.shared.MaterialClockTimePickerModal
import com.example.ui.components.shared.PickerTriggerField
import com.example.ui.components.shared.ProofPhotoPickerCard
import com.example.ui.components.shared.buildClassMajorDropdownOptions
import com.example.ui.components.shared.buildPersonnelDropdownOptions
import com.example.ui.components.shared.resolveInitialOtherMode

@Composable
fun EditBookingDialog(
    booking: LabBooking,
    labs: List<Lab>,
    operationalHours: SchoolOperationalHours,
    userProfile: UserProfile?,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolMajors: List<SchoolMajor> = emptyList(),
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    onDismiss: () -> Unit,
    onSubmit: (LabBooking) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isoFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val initialIso = remember(booking) {
        booking.dateString.ifBlank {
            booking.startTime?.toDate()?.let { isoFormat.format(it) }
                ?: isoFormat.format(Calendar.getInstance().time)
        }
    }
    val initialRange = remember(booking) { ScheduleTimeUtils.parseTimeRange(booking.lessonHour) }
    val canApplyAllLabs = userProfile?.isPermanentCreatorWeb == true && !booking.isKbmSchedule()

    val scopedClasses = remember(schoolClasses, userProfile) {
        MultiMajorScopePolicy.filterScopedClassesForUser(schoolClasses, userProfile)
    }
    val scopedMajors = remember(schoolMajors, userProfile) {
        MultiMajorScopePolicy.selectableMajorsForFilter(schoolMajors, userProfile)
    }
    val personnelOptions = remember(schoolPersonnel, lang) { buildPersonnelDropdownOptions(schoolPersonnel, lang) }
    val classMajorOptions = remember(scopedClasses, scopedMajors, lang) { buildClassMajorDropdownOptions(scopedClasses, scopedMajors, lang) }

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
        title = { Text(localizedText("Edit Peminjaman Lab", "Edit Lab Booking"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${SimlabStrings.labRoom(lang)}:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                            SimlabStrings.allLabRooms(lang)
                        } else {
                            localizedText(
                                "Semua Ruang Lab ${userProfile?.assignedMajorCode.orEmpty()}".trim(),
                                "All ${userProfile?.assignedMajorCode.orEmpty()} Lab Rooms".trim()
                            )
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
                    label = localizedText("Nama Peminjam / Penanggung Jawab *", "Borrower / Person in Charge *"),
                    options = personnelOptions,
                    selectedValue = borrowerName,
                    isOtherMode = isOtherBorrowerName,
                    onSelectOption = { opt -> borrowerName = opt.value; isOtherBorrowerName = false; validationError = null },
                    onSelectOther = { isOtherBorrowerName = true; borrowerName = ""; validationError = null },
                    onManualValueChange = { borrowerName = it; validationError = null },
                    manualInputLabel = localizedText("Ketik Nama Peminjam Manual *", "Enter Borrower Name Manually *"),
                    manualInputPlaceholder = localizedText("mis. Nama Siswa / Tamu / Peminjam", "e.g. Student / Guest / Borrower Name"),
                    placeholderText = localizedText("Pilih Guru / Staf...", "Select Teacher / Staff..."),
                    dropdownTestTag = "dropdown_edit_booking_borrower_name",
                    manualTestTag = "input_edit_booking_borrower_name_other"
                )
                MasterDropdownWithOther(
                    label = localizedText("Kelas / Jurusan *", "Class / Major *"),
                    options = classMajorOptions,
                    selectedValue = borrowerClass,
                    isOtherMode = isOtherBorrowerClass,
                    onSelectOption = { opt -> borrowerClass = opt.value; isOtherBorrowerClass = false; validationError = null },
                    onSelectOther = { isOtherBorrowerClass = true; borrowerClass = ""; validationError = null },
                    onManualValueChange = { borrowerClass = it; validationError = null },
                    manualInputLabel = localizedText("Ketik Kelas / Jurusan Manual *", "Enter Class / Major Manually *"),
                    manualInputPlaceholder = localizedText("mis. XII A / Ekstrakurikuler", "e.g. XII A / Extracurricular"),
                    placeholderText = localizedText("Pilih Kelas / Jurusan...", "Select Class / Major..."),
                    dropdownTestTag = "dropdown_edit_booking_borrower_class",
                    manualTestTag = "input_edit_booking_borrower_class_other"
                )
                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text(localizedText("Keperluan / Mata Pelajaran", "Purpose / Subject")) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (!booking.isKbmSchedule()) {
                    PickerTriggerField(
                        localizedText("Tanggal Pemakaian Ruang Lab", "Lab Room Usage Date"),
                        dateString.ifBlank { localizedText("Pilih dari kalender", "Pick from calendar") },
                        Icons.Default.CalendarMonth,
                        { showDatePicker = true }
                    )
                    val resolvedSelectedDay = remember(dateString, operationalPolicy, selectedLabCode) {
                        SchoolCalendarResolver.resolveDay(
                            isoDate = dateString.trim(),
                            policy = operationalPolicy,
                            labId = selectedLabCode
                        )
                    }
                    if (resolvedSelectedDay.mode != CalendarDayOperationalMode.NORMAL) {
                        val infoColor = when (resolvedSelectedDay.mode) {
                            CalendarDayOperationalMode.FULL_HOLIDAY -> Color(0xFFDC2626)
                            CalendarDayOperationalMode.NO_KBM_OPEN -> Color(0xFFD97706)
                            CalendarDayOperationalMode.OPEN_WITH_NOTICE -> Color(0xFF0284C7)
                            CalendarDayOperationalMode.NORMAL -> Color.Transparent
                        }
                        Text(
                            text = resolvedSelectedDay.displayBlockReason(lang),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = infoColor
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(localizedText("Sehari Penuh (Full Day)", "Full Day"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                localizedText("Gantikan KBM penuh tanggal ini", "Replace full-day regular classes on this date"),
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
                            Text(localizedText("Kurangi / Timpa KBM Tetap", "Adjust / Override Regular Classes"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                localizedText("Potong waktu KBM sesuai kegiatan", "Shorten regular class time for this activity"),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = overrideKbm || isFullDay,
                            onCheckedChange = { checked -> if (!isFullDay) overrideKbm = checked }
                        )
                    }

                    if (!isFullDay) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PickerTriggerField(localizedText("Jam Mulai", "Start Time"), "$startTimeText WIB", Icons.Default.Schedule, { showStartTimePicker = true }, Modifier.weight(1f))
                            PickerTriggerField(localizedText("Jam Selesai", "End Time"), "$endTimeText WIB", Icons.Default.Schedule, { showEndTimePicker = true }, Modifier.weight(1f))
                        }
                        if (overrideKbm) {
                            Text(localizedText("Jeda Transisi Pasca Kegiatan:", "Post-Activity Transition Buffer:"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0, 15, 30, 60).forEach { mins ->
                                    ConditionFilterChip(
                                        label = if (mins == 0) localizedText("Langsung (0 mnt)", "Immediate (0 min)") else localizedText("+$mins mnt", "+$mins min"),
                                        isSelected = transitionMinutes == mins,
                                        onClick = { transitionMinutes = mins }
                                    )
                                }
                            }
                        }
                    }
                }

                Text(localizedText("Status Peminjaman:", "Booking Status:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BookingStatus.entries.forEach { st ->
                        ConditionFilterChip(label = st.labelFor(lang), isSelected = status == st.code, onClick = { status = st.code })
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
                        validationError = if (isOtherBorrowerName) {
                            SimlabStrings.pick(lang, "Nama Peminjam wajib diketik manual.", "Borrower Name must be entered manually.")
                        } else {
                            SimlabStrings.pick(lang, "Nama Peminjam wajib dipilih.", "Borrower Name must be selected.")
                        }
                        return@Button
                    }
                    val trimmedClass = borrowerClass.trim()
                    if (trimmedClass.isBlank()) {
                        validationError = if (isOtherBorrowerClass) {
                            SimlabStrings.pick(lang, "Kelas / Jurusan wajib diketik manual.", "Class / Major must be entered manually.")
                        } else {
                            SimlabStrings.pick(lang, "Kelas / Jurusan wajib dipilih.", "Class / Major must be selected.")
                        }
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
                            validationError = SimlabStrings.pick(lang, "Format tanggal harus YYYY-MM-DD.", "Date format must be YYYY-MM-DD.")
                            return@Button
                        }
                        val cleanDate = dateString.trim()
                        val resolvedDay = SchoolCalendarResolver.resolveDay(
                            isoDate = cleanDate,
                            policy = operationalPolicy,
                            labId = selectedLabCode
                        )
                        if (resolvedDay.blocksOperations) {
                            val holidayName = resolvedDay.primaryTitle(lang).ifBlank { cleanDate }
                            validationError = SimlabStrings.pick(
                                lang,
                                "Lab libur pada $cleanDate ($holidayName). Peminjaman lab tidak tersedia.",
                                "Lab is closed on $cleanDate ($holidayName). Lab bookings are unavailable."
                            )
                            return@Button
                        }
                        val sStr = if (isFullDay) operationalHours.startTime else startTimeText
                        val eStr = if (isFullDay) operationalHours.endTime else endTimeText
                        val timestamps = ScheduleTimeUtils.buildTimestampsForDate(dateString, sStr, eStr)
                        if (timestamps == null) {
                            validationError = SimlabStrings.pick(lang, "Jam mulai & selesai tidak valid.", "Start & end times are invalid.")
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
                Text(localizedText("Simpan Perubahan", "Save Changes"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )

    if (showDatePicker) {
        MaterialCalendarDatePickerModal(dateString, { showDatePicker = false }) { iso, _, _, _ ->
            dateString = iso; validationError = null; showDatePicker = false
        }
    }
    if (showStartTimePicker) {
        val initMins = ScheduleTimeUtils.parseTimeMinutes(startTimeText) ?: (7 * 60)
        MaterialClockTimePickerModal(
            localizedText("Jam Mulai Pemakaian Lab", "Lab Usage Start Time"),
            initMins / 60,
            initMins % 60,
            { showStartTimePicker = false }
        ) { _, _, formatted ->
            startTimeText = formatted; validationError = null; showStartTimePicker = false
        }
    }
    if (showEndTimePicker) {
        val initMins = ScheduleTimeUtils.parseTimeMinutes(endTimeText) ?: (10 * 60)
        MaterialClockTimePickerModal(
            localizedText("Jam Selesai Pemakaian Lab", "Lab Usage End Time"),
            initMins / 60,
            initMins % 60,
            { showEndTimePicker = false }
        ) { _, _, formatted ->
            endTimeText = formatted; validationError = null; showEndTimePicker = false
        }
    }
}
