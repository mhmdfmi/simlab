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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.BorrowerType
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

@Composable
fun CreateBookingDialog(
    labs: List<Lab>,
    defaultLabId: String,
    operationalHours: SchoolOperationalHours,
    userProfile: UserProfile?,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolMajors: List<SchoolMajor> = emptyList(),
    defaultPurpose: String = "",
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    onDismiss: () -> Unit,
    onSubmit: (LabBooking) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isoFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val todayIso = remember { isoFormat.format(Calendar.getInstance().time) }
    val tomorrowIso = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }.let { isoFormat.format(it.time) }
    }
    val canApplyAllLabs = userProfile?.isPermanentCreatorWeb == true
    val scopedClasses = remember(schoolClasses, userProfile) {
        MultiMajorScopePolicy.filterScopedClassesForUser(schoolClasses, userProfile)
    }
    val scopedMajors = remember(schoolMajors, userProfile) {
        MultiMajorScopePolicy.selectableMajorsForFilter(schoolMajors, userProfile)
    }
    val personnelOptions = remember(schoolPersonnel, lang) { buildPersonnelDropdownOptions(schoolPersonnel, lang) }
    val classMajorOptions = remember(scopedClasses, scopedMajors, lang) { buildClassMajorDropdownOptions(scopedClasses, scopedMajors, lang) }

    val initialLab = remember(defaultLabId, labs, canApplyAllLabs) {
        when {
            defaultLabId == "ALL" && canApplyAllLabs -> "ALL"
            defaultLabId.isNotBlank() && labs.any { it.code.equals(defaultLabId, ignoreCase = true) } -> defaultLabId
            else -> labs.firstOrNull()?.code.orEmpty()
        }
    }
    var selectedLabCode by rememberSaveable(initialLab) { mutableStateOf(initialLab) }
    var borrowerType by rememberSaveable { mutableStateOf(BorrowerType.TEACHER) }
    var borrowerName by rememberSaveable { mutableStateOf("") }
    var isOtherBorrowerName by rememberSaveable { mutableStateOf(false) }
    var borrowerClass by rememberSaveable { mutableStateOf("") }
    var isOtherBorrowerClass by rememberSaveable { mutableStateOf(false) }
    var purpose by rememberSaveable(defaultPurpose) { mutableStateOf(defaultPurpose) }
    var dateString by rememberSaveable { mutableStateOf(todayIso) }
    var startTimeText by rememberSaveable { mutableStateOf(operationalHours.startTime) }
    var endTimeText by rememberSaveable { mutableStateOf("10:00") }
    var isFullDay by rememberSaveable { mutableStateOf(false) }
    var overrideKbm by rememberSaveable { mutableStateOf(false) }
    var transitionMinutes by rememberSaveable { mutableIntStateOf(0) }
    var proofPhotoBase64 by remember { mutableStateOf("") }
    var proofPhotoCapturedAt by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                localizedText("Catat Peminjaman Lab", "Record Lab Booking"),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("dialog_create_booking_title")
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(localizedText("Pilih Ruang Lab:", "Select Lab Room:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val labCodes = remember(labs) { labs.map { it.code } }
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
                        ConditionFilterChip(
                            label = lCode,
                            isSelected = selectedLabCode == lCode,
                            onClick = { selectedLabCode = lCode },
                            modifier = Modifier.testTag("chip_booking_lab_$lCode")
                        )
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

                Text(localizedText("Tipe Peminjam:", "Borrower Type:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConditionFilterChip(
                        label = localizedText("Guru Pengajar", "Teacher"),
                        isSelected = borrowerType == BorrowerType.TEACHER,
                        onClick = { borrowerType = BorrowerType.TEACHER }
                    )
                    ConditionFilterChip(
                        label = localizedText("Siswa", "Student"),
                        isSelected = borrowerType == BorrowerType.STUDENT,
                        onClick = { borrowerType = BorrowerType.STUDENT }
                    )
                }

                MasterDropdownWithOther(
                    label = localizedText("Nama Peminjam / Penanggung Jawab *", "Borrower / Person in Charge *"),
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
                    manualInputLabel = localizedText("Ketik Nama Peminjam Manual *", "Enter Borrower Name Manually *"),
                    manualInputPlaceholder = localizedText("mis. Nama Siswa / Tamu / Peminjam", "e.g. Student / Guest / Borrower Name"),
                    placeholderText = localizedText("Pilih Guru / Staf...", "Select Teacher / Staff..."),
                    emptyListHint = localizedText(
                        "Belum ada data Guru & Staf — pilih Lainnya untuk input manual",
                        "No Teachers & Staff data yet — choose Other for manual input"
                    ),
                    dropdownTestTag = "dropdown_booking_borrower_name",
                    manualTestTag = "input_booking_borrower_name_other"
                )
                MasterDropdownWithOther(
                    label = localizedText("Kelas / Jurusan *", "Class / Major *"),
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
                    manualInputLabel = localizedText("Ketik Kelas / Jurusan Manual *", "Enter Class / Major Manually *"),
                    manualInputPlaceholder = localizedText("mis. XII A / Ekstrakurikuler", "e.g. XII A / Extracurricular"),
                    placeholderText = localizedText("Pilih Kelas / Jurusan...", "Select Class / Major..."),
                    emptyListHint = localizedText(
                        "Daftar Kelas/Jurusan kosong — pilih Lainnya untuk input manual",
                        "Class/Major list is empty — choose Other for manual input"
                    ),
                    dropdownTestTag = "dropdown_booking_borrower_class",
                    manualTestTag = "input_booking_borrower_class_other"
                )
                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text(localizedText("Keperluan / Nama Kegiatan", "Purpose / Activity Name")) },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(localizedText("Tanggal Kegiatan (Kalender):", "Activity Date (Calendar):"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConditionFilterChip(
                        label = localizedText("Hari Ini", "Today"),
                        isSelected = dateString == todayIso,
                        onClick = { dateString = todayIso; validationError = null }
                    )
                    ConditionFilterChip(
                        label = localizedText("Besok", "Tomorrow"),
                        isSelected = dateString == tomorrowIso,
                        onClick = { dateString = tomorrowIso; validationError = null }
                    )
                }
                PickerTriggerField(
                    label = localizedText("Tanggal Pemakaian Ruang Lab", "Lab Room Usage Date"),
                    valueText = dateString.ifBlank { localizedText("Pilih dari kalender", "Pick from calendar") },
                    icon = Icons.Default.CalendarMonth,
                    onClick = { showDatePicker = true }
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
                        color = infoColor,
                        modifier = Modifier.testTag("banner_booking_create_calendar_day")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(localizedText("Kegiatan Sehari Penuh (Full Day)", "Full Day Activity"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            localizedText(
                                "Menggantikan seluruh jadwal KBM pada tanggal ini (${operationalHours.startTime}-${operationalHours.endTime} WIB)",
                                "Replaces all regular classes on this date (${operationalHours.startTime}-${operationalHours.endTime} WIB)"
                            ),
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
                        Text(
                            localizedText("Konfirmasi Kurangi / Timpa KBM Tetap", "Adjust / Override Regular Classes"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            localizedText(
                                "Waktu KBM tetap pada tanggal ini akan otomatis dikurangi jam kegiatan",
                                "Regular class hours on this date will be automatically shortened"
                            ),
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
                        PickerTriggerField(localizedText("Jam Mulai (WIB)", "Start Time (WIB)"), "$startTimeText WIB", Icons.Default.Schedule, { showStartTimePicker = true }, Modifier.weight(1f))
                        PickerTriggerField(localizedText("Jam Selesai (WIB)", "End Time (WIB)"), "$endTimeText WIB", Icons.Default.Schedule, { showEndTimePicker = true }, Modifier.weight(1f))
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
                        validationError = SimlabStrings.pick(
                            lang,
                            "Foto bukti orang yang meminjam wajib diambil/diunggah sebelum menyimpan.",
                            "Borrower proof photo must be captured or uploaded before saving."
                        )
                        return@Button
                    }
                    val trimmedBorrowerName = borrowerName.trim()
                    if (trimmedBorrowerName.isBlank()) {
                        validationError = if (isOtherBorrowerName) {
                            SimlabStrings.pick(lang, "Nama Peminjam wajib diketik manual.", "Borrower Name must be entered manually.")
                        } else {
                            SimlabStrings.pick(lang, "Nama Peminjam wajib dipilih.", "Borrower Name must be selected.")
                        }
                        return@Button
                    }
                    val trimmedBorrowerClass = borrowerClass.trim()
                    if (trimmedBorrowerClass.isBlank()) {
                        validationError = if (isOtherBorrowerClass) {
                            SimlabStrings.pick(lang, "Kelas / Jurusan wajib diketik manual.", "Class / Major must be entered manually.")
                        } else {
                            SimlabStrings.pick(lang, "Kelas / Jurusan wajib dipilih.", "Class / Major must be selected.")
                        }
                        return@Button
                    }
                    val dayName = ScheduleTimeUtils.dayNameFromIsoDate(dateString)
                    if (dayName.isBlank()) {
                        validationError = SimlabStrings.pick(
                            lang,
                            "Format tanggal harus YYYY-MM-DD (mis. $todayIso).",
                            "Date format must be YYYY-MM-DD (e.g. $todayIso)."
                        )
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
                        validationError = SimlabStrings.pick(
                            lang,
                            "Jam mulai & selesai tidak valid (gunakan HH:mm, jam selesai > mulai).",
                            "Start & end times are invalid (use HH:mm, end time > start time)."
                        )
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

                    val autoApprove = !operationalPolicy.requireApprovalForLoans ||
                        (operationalPolicy.autoApproveSameDayLoans && cleanDate == todayIso) ||
                        com.example.domain.shared.AccessPolicy.canOperateLab(userProfile, selectedLabCode, labs) ||
                        userProfile?.isPermanentCreatorWeb == true
                    val targetStatus = if (autoApprove) BookingStatus.APPROVED.code else BookingStatus.PENDING.code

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
                            purpose = purpose.trim().ifBlank { SimlabStrings.pick(lang, "Praktikum Laboratorium", "Lab Practicum") },
                            bookingType = "REGULAR",
                            dayOfWeek = dayName,
                            dateString = cleanDate,
                            lessonHour = formattedLessonHour,
                            isFullDay = isFullDay,
                            overrideKbm = overrideKbm || isFullDay,
                            transitionMinutes = if (isFullDay || !overrideKbm) 0 else transitionMinutes,
                            applyToAllLabs = selectedLabCode == "ALL",
                            proofPhotoBase64 = proofPhotoBase64,
                            proofPhotoCapturedAt = proofPhotoCapturedAt,
                            startTime = timestamps.first,
                            endTime = timestamps.second,
                            status = targetStatus,
                            createdBy = userProfile?.id.orEmpty(),
                            createdByName = userProfile?.name ?: "Pengelola Lab",
                            decidedBy = if (autoApprove) userProfile?.id.orEmpty() else "",
                            decidedByName = if (autoApprove) (userProfile?.name ?: "Pengelola Lab") else ""
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                val willAutoApprove = !operationalPolicy.requireApprovalForLoans ||
                    (operationalPolicy.autoApproveSameDayLoans && dateString.trim() == todayIso) ||
                    com.example.domain.shared.AccessPolicy.canOperateLab(userProfile, selectedLabCode, labs) ||
                    userProfile?.isPermanentCreatorWeb == true
                Text(
                    if (willAutoApprove) localizedText("Setujui & Catat", "Approve & Record")
                    else localizedText("Ajukan Peminjaman", "Submit Request")
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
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
        MaterialClockTimePickerModal(
            localizedText("Jam Mulai Pemakaian Lab", "Lab Usage Start Time"),
            initMins / 60,
            initMins % 60,
            { showStartTimePicker = false }
        ) { _, _, formatted ->
            startTimeText = formatted
            validationError = null
            showStartTimePicker = false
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
            endTimeText = formatted
            validationError = null
            showEndTimePicker = false
        }
    }
}
