package com.example.ui.components.booking

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.BorrowerType
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.localizeDayName
import com.example.ui.theme.localizedText
import com.example.util.ScheduleTimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.DropdownOptionItem
import com.example.ui.components.shared.MasterDropdownWithOther
import com.example.ui.components.shared.PickerTriggerField
import com.example.ui.components.shared.ProofPhotoPickerCard
import com.example.ui.components.shared.resolveInitialOtherMode

@Composable
fun AddEditScheduleDialog(
    labs: List<Lab>,
    operationalHours: SchoolOperationalHours,
    defaultIsoDate: String,
    existingBooking: LabBooking?,
    userProfile: UserProfile?,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolSubjects: List<SchoolSubject> = emptyList(),
    defaultIsRecurring: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (LabBooking) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isEdit = existingBooking != null
    val canAdminMasterKbm = remember(labs, userProfile) {
        userProfile?.isPermanentCreatorWeb == true || labs.any { com.example.domain.shared.AccessPolicy.canOperateLab(userProfile, it) }
    }
    val canApplyAllLabs = remember(userProfile) { userProfile?.isPermanentCreatorWeb == true }

    var isRecurringKBM by remember(existingBooking?.id, defaultIsRecurring, canAdminMasterKbm) {
        mutableStateOf(existingBooking?.isKbmSchedule() ?: (defaultIsRecurring && canAdminMasterKbm))
    }
    var selectedLabId by remember(existingBooking?.id, labs) {
        mutableStateOf(existingBooking?.labId?.ifBlank { labs.firstOrNull()?.code.orEmpty() } ?: labs.firstOrNull()?.code.orEmpty())
    }
    var dayOfWeek by remember(existingBooking?.id, defaultIsoDate) {
        mutableStateOf(
            existingBooking?.dayOfWeek?.ifBlank {
                ScheduleTimeUtils.dayNameFromIsoDate(defaultIsoDate).ifBlank { "Senin" }
            } ?: ScheduleTimeUtils.dayNameFromIsoDate(defaultIsoDate).ifBlank { "Senin" }
        )
    }
    var dateString by remember(existingBooking?.id, defaultIsoDate) {
        mutableStateOf(
            existingBooking?.dateString?.ifBlank { defaultIsoDate }
                ?: defaultIsoDate.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time) }
        )
    }

    val initialRange = existingBooking?.let { ScheduleTimeUtils.parseTimeRange(it.lessonHour) }
    var startTimeText by remember { mutableStateOf(initialRange?.let { ScheduleTimeUtils.formatMinutes(it.startMinutes) } ?: operationalHours.startTime) }
    var endTimeText by remember { mutableStateOf(initialRange?.let { ScheduleTimeUtils.formatMinutes(it.endMinutes) } ?: "10:00") }

    var isFullDay by remember { mutableStateOf(existingBooking?.isFullDay ?: false) }
    var overrideKbm by remember { mutableStateOf(existingBooking?.overrideKbm ?: false) }
    var transitionMinutes by remember { mutableIntStateOf(existingBooking?.transitionMinutes ?: 0) }

    val initialTeacherName = existingBooking?.teacherName?.ifBlank { existingBooking.borrowerName }.orEmpty()
    var subjectName by remember { mutableStateOf(existingBooking?.subjectName.orEmpty()) }
    var teacherName by remember { mutableStateOf(initialTeacherName) }
    var borrowerClass by remember { mutableStateOf(existingBooking?.borrowerClass.orEmpty()) }
    var purpose by remember { mutableStateOf(existingBooking?.purpose.orEmpty()) }
    var proofPhotoBase64 by remember { mutableStateOf(existingBooking?.proofPhotoBase64.orEmpty()) }
    var proofPhotoCapturedAt by remember { mutableStateOf(existingBooking?.proofPhotoCapturedAt.orEmpty()) }

    val guruList = remember(schoolPersonnel) { schoolPersonnel.filter { it.isTeacher } }
    val activePersonnelPool = remember(isRecurringKBM, guruList, schoolPersonnel) {
        if (isRecurringKBM) guruList else schoolPersonnel
    }
    val personnelOptions = remember(activePersonnelPool, lang) { buildSchedulePersonnelOptions(activePersonnelPool, lang) }
    val scopedClasses = remember(schoolClasses, userProfile) {
        MultiMajorScopePolicy.filterScopedClassesForUser(schoolClasses, userProfile)
    }
    val classOptions = remember(scopedClasses, lang) {
        scopedClasses.map { cls -> DropdownOptionItem(value = cls.name, label = cls.name, subtitle = SimlabStrings.pick(lang, "Jurusan ${cls.majorCode}", "Major ${cls.majorCode}")) }
    }

    var isOtherTeacher by remember {
        mutableStateOf(initialTeacherName.isNotBlank() && activePersonnelPool.none { it.name.equals(initialTeacherName.trim(), ignoreCase = true) })
    }
    var isOtherClass by remember { mutableStateOf(resolveInitialOtherMode(existingBooking?.borrowerClass.orEmpty(), classOptions)) }
    val selectedGuru = remember(isRecurringKBM, isOtherTeacher, teacherName, guruList) {
        if (!isRecurringKBM || isOtherTeacher || teacherName.isBlank()) null
        else guruList.firstOrNull { it.name.equals(teacherName.trim(), ignoreCase = true) }
    }
    val selectedClassObj = remember(isOtherClass, borrowerClass, scopedClasses) {
        if (isOtherClass || borrowerClass.isBlank()) null
        else scopedClasses.firstOrNull { it.name.equals(borrowerClass.trim(), ignoreCase = true) }
    }
    val dependentSubjectOptions = remember(isRecurringKBM, selectedGuru, isOtherTeacher, selectedClassObj, borrowerClass, schoolSubjects, lang) {
        buildScheduleSubjectOptions(isRecurringKBM, selectedGuru, isOtherTeacher, selectedClassObj, borrowerClass, schoolSubjects, lang)
    }
    var isOtherSubject by remember {
        mutableStateOf(
            (existingBooking?.subjectName.orEmpty()).isNotBlank() &&
                dependentSubjectOptions.none { it.value.equals(existingBooking?.subjectName?.trim(), ignoreCase = true) }
        )
    }

    var labDropdownExpanded by remember { mutableStateOf(false) }
    var dayDropdownExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when {
                    isEdit -> localizedText("Edit Jadwal / Kegiatan", "Edit Schedule / Activity")
                    isRecurringKBM -> localizedText("Tambah Jadwal KBM Tetap", "Add Weekly Regular Class")
                    else -> localizedText("Tambah Kegiatan / Override KBM", "Add Activity / Class Override")
                },
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canAdminMasterKbm) {
                    ScheduleRecurringToggleRow(
                        isRecurringKBM = isRecurringKBM,
                        onCheckedChange = { checked ->
                            isRecurringKBM = checked
                            if (checked && selectedLabId == "ALL") selectedLabId = labs.firstOrNull()?.code.orEmpty()
                            if (checked && !isOtherTeacher && teacherName.isNotBlank() && guruList.none { it.name.equals(teacherName.trim(), ignoreCase = true) }) {
                                teacherName = ""
                            }
                            validationError = null
                        }
                    )
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    val allLabLabel = if (userProfile?.isPermanentCreatorWeb == true) {
                        localizedText("Semua Ruang Lab (Global)", "All Lab Rooms (Global)")
                    } else {
                        localizedText("Semua Ruang Lab Jurusan ${userProfile?.assignedMajorCode?.ifBlank { "" }.orEmpty()}", "All ${userProfile?.assignedMajorCode?.ifBlank { "" }.orEmpty()} Lab Rooms").trim()
                    }
                    val selectedLabDisplay = if (selectedLabId == "ALL") allLabLabel else labs.firstOrNull { it.code == selectedLabId }?.name ?: selectedLabId
                    OutlinedTextField(value = selectedLabDisplay, onValueChange = {}, readOnly = true, label = { Text(SimlabStrings.labRoom(lang)) }, modifier = Modifier.fillMaxWidth())
                    Box(modifier = Modifier.matchParentSize().clickable { labDropdownExpanded = true })
                    DropdownMenu(expanded = labDropdownExpanded, onDismissRequest = { labDropdownExpanded = false }) {
                        if (!isRecurringKBM && canApplyAllLabs) {
                            DropdownMenuItem(text = { Text(allLabLabel) }, onClick = { labDropdownExpanded = false; selectedLabId = "ALL" })
                        }
                        labs.forEach { lab ->
                            DropdownMenuItem(text = { Text("${lab.name} (${lab.code})") }, onClick = { labDropdownExpanded = false; selectedLabId = lab.code })
                        }
                    }
                }

                if (isRecurringKBM) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(value = localizeDayName(dayOfWeek, lang), onValueChange = {}, readOnly = true, label = { Text(localizedText("Hari Pelaksanaan", "Schedule Day")) }, modifier = Modifier.fillMaxWidth())
                        Box(modifier = Modifier.matchParentSize().clickable { dayDropdownExpanded = true })
                        DropdownMenu(expanded = dayDropdownExpanded, onDismissRequest = { dayDropdownExpanded = false }) {
                            ScheduleTimeUtils.WORK_DAYS.forEach { d ->
                                DropdownMenuItem(text = { Text(localizeDayName(d, lang)) }, onClick = { dayDropdownExpanded = false; dayOfWeek = d })
                            }
                        }
                    }
                } else {
                    PickerTriggerField(
                        label = localizedText("Tanggal Kegiatan (Kalender)", "Activity Date (Calendar)"),
                        valueText = "$dateString (${ScheduleTimeUtils.dayNameFromIsoDate(dateString).let { if (it.isBlank()) localizedText("Pilih", "Select") else localizeDayName(it, lang) }})",
                        icon = Icons.Default.CalendarMonth,
                        onClick = { showDatePicker = true }
                    )
                    if (!isEdit || proofPhotoBase64.isNotBlank()) {
                        ProofPhotoPickerCard(
                            proofPhotoBase64 = proofPhotoBase64,
                            proofPhotoCapturedAt = proofPhotoCapturedAt,
                            isRequired = false,
                            isEditMode = isEdit,
                            onPhotoSelected = { b64, ts -> proofPhotoBase64 = b64; proofPhotoCapturedAt = ts }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(localizedText("Sehari Penuh (Full Day)", "Full Day"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(localizedText("Menggantikan seluruh KBM tetap pada tanggal ini", "Replaces all regular classes on this date"), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = isFullDay, onCheckedChange = { checked ->
                            isFullDay = checked
                            if (checked) {
                                overrideKbm = true
                                startTimeText = operationalHours.startTime
                                endTimeText = operationalHours.endTime
                            }
                        })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(localizedText("Konfirmasi: Kurangi / Timpa KBM Tetap", "Confirm: Reduce / Override Regular Classes"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(localizedText("Otomatis potong jam KBM tetap sesuai waktu kegiatan", "Automatically adjusts regular class hours around this activity"), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = overrideKbm || isFullDay, onCheckedChange = { checked -> if (!isFullDay) overrideKbm = checked })
                    }
                }

                if (isRecurringKBM || !isFullDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickerTriggerField(label = localizedText("Jam Mulai (WIB)", "Start Time (WIB)"), valueText = "$startTimeText WIB", icon = Icons.Default.Schedule, onClick = { showStartTimePicker = true }, modifier = Modifier.weight(1f))
                        PickerTriggerField(label = localizedText("Jam Selesai (WIB)", "End Time (WIB)"), valueText = "$endTimeText WIB", icon = Icons.Default.Schedule, onClick = { showEndTimePicker = true }, modifier = Modifier.weight(1f))
                    }
                }

                if (!isRecurringKBM && overrideKbm && !isFullDay) {
                    Text(localizedText("Jeda Transisi Pasca Kegiatan (Opsional):", "Post-Activity Transition Buffer (Optional):"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 15, 30, 60).forEach { mins ->
                            ConditionFilterChip(
                                label = if (mins == 0) localizedText("Langsung (0 mnt)", "Immediate (0 min)") else "+$mins ${localizedText("mnt", "min")}",
                                isSelected = transitionMinutes == mins,
                                onClick = { transitionMinutes = mins }
                            )
                        }
                    }
                }

                MasterDropdownWithOther(
                    label = if (isRecurringKBM) localizedText("Guru Pengampu *", "Subject Teacher *") else localizedText("Penanggung Jawab *", "Person in Charge *"),
                    options = personnelOptions,
                    selectedValue = teacherName,
                    isOtherMode = isOtherTeacher,
                    onSelectOption = { opt ->
                        teacherName = opt.value
                        isOtherTeacher = false
                        if (isRecurringKBM) {
                            val chosenGuru = guruList.firstOrNull { it.name.equals(opt.value, ignoreCase = true) }
                            val allowedNames = chosenGuru?.subjectIds?.mapNotNull { sid -> schoolSubjects.firstOrNull { it.id == sid } }
                                ?.filter { it.appliesToClass(selectedClassObj, borrowerClass) }?.map { it.name }
                                ?.ifEmpty { chosenGuru.subjectNames }.orEmpty()
                            if (subjectName.isNotBlank() && !isOtherSubject && allowedNames.none { it.equals(subjectName.trim(), ignoreCase = true) }) subjectName = ""
                        }
                        validationError = null
                    },
                    onSelectOther = { isOtherTeacher = true; teacherName = ""; if (isRecurringKBM && !isOtherSubject) subjectName = ""; validationError = null },
                    onManualValueChange = { teacherName = it; validationError = null },
                    manualInputLabel = if (isRecurringKBM) localizedText("Ketik Nama Guru Pengampu Manual *", "Enter Teacher Name Manually *") else localizedText("Ketik Nama Penanggung Jawab Manual *", "Enter Person in Charge Name Manually *"),
                    manualInputPlaceholder = localizedText("mis. Budi Santoso, S.Kom", "e.g. Budi Santoso, S.Kom"),
                    placeholderText = if (isRecurringKBM) localizedText("Pilih guru pengampu...", "Select teacher...") else localizedText("Pilih penanggung jawab...", "Select person in charge..."),
                    emptyListHint = localizedText("Belum ada data master Guru/Staff — pilih Lainnya untuk input manual", "No Teacher/Staff master data yet — select Other to enter manually"),
                    dropdownTestTag = "dropdown_schedule_teacher",
                    manualTestTag = "input_schedule_teacher_other"
                )

                val classDropdownBlock: @Composable () -> Unit = {
                    MasterDropdownWithOther(
                        label = localizedText("Kelas / Peserta *", "Class / Participants *"),
                        options = classOptions,
                        selectedValue = borrowerClass,
                        isOtherMode = isOtherClass,
                        onSelectOption = { opt ->
                            borrowerClass = opt.value
                            isOtherClass = false
                            if (isRecurringKBM && !isOtherSubject && subjectName.isNotBlank()) {
                                val nextClsObj = scopedClasses.firstOrNull { it.name.equals(opt.value, ignoreCase = true) }
                                val guruPool = selectedGuru?.subjectIds?.mapNotNull { sid -> schoolSubjects.firstOrNull { it.id == sid } } ?: schoolSubjects
                                if (guruPool.none { it.name.equals(subjectName.trim(), ignoreCase = true) && it.appliesToClass(nextClsObj, opt.value) }) subjectName = ""
                            }
                            validationError = null
                        },
                        onSelectOther = { isOtherClass = true; borrowerClass = ""; if (isRecurringKBM && !isOtherSubject) subjectName = ""; validationError = null },
                        onManualValueChange = { manualVal ->
                            borrowerClass = manualVal
                            if (isRecurringKBM && !isOtherSubject && subjectName.isNotBlank()) {
                                val guruPool = selectedGuru?.subjectIds?.mapNotNull { sid -> schoolSubjects.firstOrNull { it.id == sid } } ?: schoolSubjects
                                if (guruPool.none { it.name.equals(subjectName.trim(), ignoreCase = true) && it.appliesToClass(null, manualVal) }) subjectName = ""
                            }
                            validationError = null
                        },
                        manualInputLabel = localizedText("Ketik Kelas / Peserta Manual *", "Enter Class / Participants Manually *"),
                        manualInputPlaceholder = localizedText("mis. Tim LKS / XI A", "e.g. Robotics Team / Grade 11 A"),
                        placeholderText = localizedText("Pilih kelas dari daftar...", "Select class from list..."),
                        emptyListHint = localizedText("Daftar kelas kosong — pilih Lainnya untuk input manual", "Class list is empty — select Other to enter manually"),
                        dropdownTestTag = "dropdown_schedule_class",
                        manualTestTag = "input_schedule_class_other"
                    )
                }

                if (isRecurringKBM) {
                    classDropdownBlock()
                    MasterDropdownWithOther(
                        label = localizedText("Mata Pelajaran *", "Subject *"),
                        options = dependentSubjectOptions,
                        selectedValue = subjectName,
                        isOtherMode = isOtherSubject,
                        onSelectOption = { opt -> subjectName = opt.value; isOtherSubject = false; validationError = null },
                        onSelectOther = { isOtherSubject = true; subjectName = ""; validationError = null },
                        onManualValueChange = { subjectName = it; validationError = null },
                        manualInputLabel = localizedText("Ketik Nama Mata Pelajaran Manual *", "Enter Subject Name Manually *"),
                        manualInputPlaceholder = localizedText("mis. Praktikum Jaringan Dasar", "e.g. Basic Networking Practicum"),
                        placeholderText = when {
                            selectedGuru == null && !isOtherTeacher -> localizedText("Pilih Guru Pengampu terlebih dahulu...", "Select Teacher first...")
                            borrowerClass.isBlank() -> localizedText("Pilih Kelas / Peserta terlebih dahulu...", "Select Class / Participants first...")
                            else -> localizedText("Pilih mata pelajaran kelas $borrowerClass...", "Select subject for class $borrowerClass...")
                        },
                        emptyListHint = when {
                            selectedGuru == null && !isOtherTeacher -> localizedText("Pilih Guru Pengampu terlebih dahulu atau pilih Lainnya", "Select Teacher first or choose Other")
                            borrowerClass.isBlank() -> localizedText("Pilih Kelas / Peserta terlebih dahulu agar mapel tersaring", "Select Class / Participants first to filter subjects")
                            else -> localizedText("Guru ini belum memiliki mapel untuk kelas '$borrowerClass' — pilih Lainnya", "This teacher has no subjects for class '$borrowerClass' — choose Other")
                        },
                        dropdownTestTag = "dropdown_schedule_subject",
                        manualTestTag = "input_schedule_subject_other"
                    )
                    if ((selectedGuru != null || isOtherTeacher) && borrowerClass.isNotBlank()) {
                        Text(
                            localizedText(
                                "Menampilkan ${dependentSubjectOptions.size} mapel ${selectedGuru?.name ?: "master"} untuk kelas $borrowerClass",
                                "Showing ${dependentSubjectOptions.size} subjects (${selectedGuru?.name ?: "master"}) for class $borrowerClass"
                            ),
                            fontSize = 10.sp,
                            color = TealDark,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it; validationError = null },
                        label = { Text(localizedText("Nama Kegiatan / Praktikum *", "Activity / Practicum Name *")) },
                        placeholder = { Text(localizedText("mis. Uji Kompetensi Keahlian / Rapat Jurusan", "e.g. Competency Exam / Department Meeting")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_schedule_activity_name")
                    )
                    classDropdownBlock()
                }

                OutlinedTextField(value = purpose, onValueChange = { purpose = it }, label = { Text(localizedText("Keterangan / Materi Tambahan", "Notes / Additional Material")) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                if (validationError != null) {
                    Text(validationError!!, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedTeacher = teacherName.trim()
                    val trimmedSubject = subjectName.trim()
                    val trimmedClass = borrowerClass.trim()
                    if (selectedLabId.isBlank()) {
                        validationError = SimlabStrings.pick(lang, "Ruang Lab wajib dipilih.", "Lab Room is required.")
                        return@Button
                    }
                    if (trimmedTeacher.isBlank()) {
                        validationError = if (isOtherTeacher) {
                            SimlabStrings.pick(lang, "Nama ${if (isRecurringKBM) "Guru Pengampu" else "Penanggung Jawab"} wajib diketik manual.", "${if (isRecurringKBM) "Teacher" else "Person in Charge"} name must be entered manually.")
                        } else {
                            SimlabStrings.pick(lang, "${if (isRecurringKBM) "Guru Pengampu" else "Penanggung Jawab"} wajib dipilih.", "${if (isRecurringKBM) "Teacher" else "Person in Charge"} must be selected.")
                        }
                        return@Button
                    }
                    if (trimmedSubject.isBlank()) {
                        validationError = if (isRecurringKBM) SimlabStrings.pick(lang, "Mata Pelajaran wajib diisi.", "Subject is required.") else SimlabStrings.pick(lang, "Nama Kegiatan / Praktikum wajib diisi.", "Activity / Practicum name is required.")
                        return@Button
                    }
                    if (trimmedClass.isBlank()) {
                        validationError = SimlabStrings.pick(lang, "Kelas / Peserta wajib diisi.", "Class / Participants is required.")
                        return@Button
                    }
                    val sStr = if (!isRecurringKBM && isFullDay) operationalHours.startTime else startTimeText
                    val eStr = if (!isRecurringKBM && isFullDay) operationalHours.endTime else endTimeText
                    val sMin = ScheduleTimeUtils.parseTimeMinutes(sStr)
                    val eMin = ScheduleTimeUtils.parseTimeMinutes(eStr)
                    if (sMin == null || eMin == null || eMin <= sMin) {
                        validationError = SimlabStrings.pick(lang, "Jam mulai & selesai harus valid (format HH:mm, selesai > mulai).", "Start & end times must be valid (HH:mm format, end > start).")
                        return@Button
                    }
                    if (isRecurringKBM) {
                        val opStart = ScheduleTimeUtils.parseTimeMinutes(operationalHours.startTime) ?: (7 * 60)
                        val opEnd = ScheduleTimeUtils.parseTimeMinutes(operationalHours.endTime) ?: (16 * 60)
                        if (sMin < opStart || eMin > opEnd) {
                            validationError = SimlabStrings.pick(lang, "Jadwal KBM Tetap harus di dalam jam operasional (${operationalHours.startTime} - ${operationalHours.endTime} WIB).", "Regular class schedule must be within operating hours (${operationalHours.startTime} - ${operationalHours.endTime} WIB).")
                            return@Button
                        }
                    } else {
                        val dayFromIso = ScheduleTimeUtils.dayNameFromIsoDate(dateString)
                        if (dayFromIso.isBlank()) {
                            validationError = SimlabStrings.pick(lang, "Tanggal tidak valid. Gunakan format YYYY-MM-DD.", "Invalid date. Use YYYY-MM-DD format.")
                            return@Button
                        }
                        dayOfWeek = dayFromIso
                    }
                    val fStart = ScheduleTimeUtils.formatMinutes(sMin)
                    val fEnd = ScheduleTimeUtils.formatMinutes(eMin)
                    val lessonHourFormatted = if (!isRecurringKBM && isFullDay) "$fStart - $fEnd (Sehari Penuh)" else "$fStart - $fEnd"
                    val timestamps = if (!isRecurringKBM) ScheduleTimeUtils.buildTimestampsForDate(dateString, fStart, fEnd) else null
                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(selectedLabId, labs, userProfile, preferGlobalShared = userProfile?.isPermanentCreatorWeb == true)
                    val labName = if (selectedLabId == "ALL") {
                        if (scopeMeta.scopeType == LabBooking.SCOPE_MAJOR_ALL) "Semua Lab ${scopeMeta.majorCode}" else "Semua Lab"
                    } else {
                        labs.firstOrNull { it.code == selectedLabId }?.name ?: selectedLabId
                    }
                    onSubmit(
                        (existingBooking ?: LabBooking()).copy(
                            labId = selectedLabId,
                            labName = labName,
                            majorId = scopeMeta.majorId,
                            majorCode = scopeMeta.majorCode,
                            scopeType = scopeMeta.scopeType,
                            borrowerType = BorrowerType.TEACHER.code,
                            dayOfWeek = dayOfWeek,
                            dateString = if (isRecurringKBM) "" else dateString.trim(),
                            lessonHour = lessonHourFormatted,
                            subjectName = trimmedSubject,
                            teacherName = trimmedTeacher,
                            borrowerName = trimmedTeacher,
                            borrowerClass = trimmedClass,
                            purpose = purpose.trim().ifBlank { trimmedSubject },
                            bookingType = if (isRecurringKBM) "KBM_TETAP" else "REGULAR",
                            isRecurringKBM = isRecurringKBM,
                            isFullDay = if (isRecurringKBM) false else isFullDay,
                            overrideKbm = if (isRecurringKBM) false else (overrideKbm || isFullDay),
                            transitionMinutes = if (isRecurringKBM || isFullDay || !overrideKbm) 0 else transitionMinutes,
                            applyToAllLabs = !isRecurringKBM && selectedLabId == "ALL",
                            startTime = if (isRecurringKBM) null else (timestamps?.first ?: existingBooking?.startTime),
                            endTime = if (isRecurringKBM) null else (timestamps?.second ?: existingBooking?.endTime),
                            status = BookingStatus.APPROVED.code,
                            proofPhotoBase64 = if (isRecurringKBM) (existingBooking?.proofPhotoBase64.orEmpty()) else proofPhotoBase64,
                            proofPhotoCapturedAt = if (isRecurringKBM) (existingBooking?.proofPhotoCapturedAt.orEmpty()) else proofPhotoCapturedAt,
                            createdBy = existingBooking?.createdBy?.ifBlank { userProfile?.id.orEmpty() } ?: userProfile?.id.orEmpty(),
                            createdByName = existingBooking?.createdByName?.ifBlank { userProfile?.name ?: "Pengelola Lab" } ?: (userProfile?.name ?: "Pengelola Lab"),
                            decidedBy = userProfile?.id ?: existingBooking?.decidedBy.orEmpty(),
                            decidedByName = userProfile?.name ?: existingBooking?.decidedByName ?: "Pengelola Lab"
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_submit_schedule")
            ) {
                Text(if (isEdit) localizedText("Simpan Perubahan", "Save Changes") else localizedText("Tambah Jadwal", "Add Schedule"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )

    SchedulePickerModalsHost(
        dateString = dateString,
        startTimeText = startTimeText,
        endTimeText = endTimeText,
        showDatePicker = showDatePicker,
        showStartTimePicker = showStartTimePicker,
        showEndTimePicker = showEndTimePicker,
        onDismissDatePicker = { showDatePicker = false },
        onDatePicked = { isoDate ->
            dateString = isoDate
            ScheduleTimeUtils.dayNameFromIsoDate(isoDate).takeIf { it.isNotBlank() }?.let { dayOfWeek = it }
            validationError = null
            showDatePicker = false
        },
        onDismissStartTimePicker = { showStartTimePicker = false },
        onStartTimePicked = { fmt -> startTimeText = fmt; validationError = null; showStartTimePicker = false },
        onDismissEndTimePicker = { showEndTimePicker = false },
        onEndTimePicked = { fmt -> endTimeText = fmt; validationError = null; showEndTimePicker = false }
    )
}
