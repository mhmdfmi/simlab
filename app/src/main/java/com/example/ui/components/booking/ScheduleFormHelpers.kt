package com.example.ui.components.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.classScopeLabelFor
import com.example.ui.theme.localizedText
import com.example.util.ScheduleTimeUtils
import com.example.ui.components.shared.DropdownOptionItem
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.components.shared.MaterialClockTimePickerModal

fun buildSchedulePersonnelOptions(
    pool: List<SchoolPersonnel>,
    lang: AppLanguage = AppLanguage.INDONESIAN
): List<DropdownOptionItem> {
    return pool.map { person ->
        val sub = if (person.isTeacher) {
            val mapelText = person.subjectNames.joinToString(", ")
            if (person.homeroomClassName.isNotBlank()) {
                SimlabStrings.pick(lang, "Guru • Wali ${person.homeroomClassName}", "Teacher • Homeroom ${person.homeroomClassName}")
            } else {
                "${SimlabStrings.pick(lang, "Guru", "Teacher")} • $mapelText"
            }
        } else {
            SimlabStrings.pick(lang, "Staf", "Staff")
        }
        DropdownOptionItem(value = person.name, label = person.name, subtitle = sub)
    }
}

fun buildScheduleSubjectOptions(
    isRecurringKBM: Boolean,
    selectedGuru: SchoolPersonnel?,
    isOtherTeacher: Boolean,
    selectedClassObj: SchoolClass?,
    borrowerClass: String,
    schoolSubjects: List<SchoolSubject>,
    lang: AppLanguage = AppLanguage.INDONESIAN
): List<DropdownOptionItem> {
    if (!isRecurringKBM) return emptyList()
    if (selectedGuru == null && !isOtherTeacher) return emptyList()
    if (borrowerClass.isBlank()) return emptyList()

    return if (selectedGuru != null) {
        val resolvedSubjects = selectedGuru.subjectIds.mapNotNull { sid ->
            schoolSubjects.firstOrNull { it.id == sid }
        }
        if (resolvedSubjects.isNotEmpty()) {
            resolvedSubjects
                .filter { it.appliesToClass(selectedClassObj, borrowerClass) }
                .distinctBy { it.name.trim().lowercase() }
                .map { s ->
                    val codePrefix = if (s.code.isNotBlank()) "${s.code} • " else ""
                    DropdownOptionItem(
                        value = s.name,
                        label = s.name,
                        subtitle = "$codePrefix${s.classScopeLabelFor(lang)}"
                    )
                }
        } else {
            selectedGuru.subjectNames.map { sName ->
                DropdownOptionItem(value = sName, label = sName, subtitle = SimlabStrings.pick(lang, "Mapel Pengampu", "Assigned Subject"))
            }
        }
    } else {
        schoolSubjects
            .filter { it.appliesToClass(selectedClassObj, borrowerClass) }
            .distinctBy { it.name.trim().lowercase() }
            .map { s ->
                val codePrefix = if (s.code.isNotBlank()) "${s.code} • " else ""
                DropdownOptionItem(
                    value = s.name,
                    label = s.name,
                    subtitle = "$codePrefix${s.classScopeLabelFor(lang)}"
                )
            }
    }
}

@Composable
internal fun ScheduleRecurringToggleRow(
    isRecurringKBM: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(localizedText("Jadwal KBM Tetap Mingguan", "Weekly Regular Class Schedule"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(localizedText("Berulang tiap minggu (Senin-Sabtu)", "Repeats weekly (Mon–Sat)"), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = isRecurringKBM, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun SchedulePickerModalsHost(
    dateString: String,
    startTimeText: String,
    endTimeText: String,
    showDatePicker: Boolean,
    showStartTimePicker: Boolean,
    showEndTimePicker: Boolean,
    onDismissDatePicker: () -> Unit,
    onDatePicked: (String) -> Unit,
    onDismissStartTimePicker: () -> Unit,
    onStartTimePicked: (String) -> Unit,
    onDismissEndTimePicker: () -> Unit,
    onEndTimePicked: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    if (showDatePicker) {
        MaterialCalendarDatePickerModal(
            initialIsoDate = dateString,
            onDismiss = onDismissDatePicker,
            onDateSelected = { isoDate, _, _, _ -> onDatePicked(isoDate) }
        )
    }
    if (showStartTimePicker) {
        val mins = ScheduleTimeUtils.parseTimeMinutes(startTimeText) ?: (7 * 60)
        MaterialClockTimePickerModal(SimlabStrings.pick(lang, "Pilih Jam Mulai", "Select Start Time"), mins / 60, mins % 60, onDismissStartTimePicker) { _, _, fmt ->
            onStartTimePicked(fmt)
        }
    }
    if (showEndTimePicker) {
        val mins = ScheduleTimeUtils.parseTimeMinutes(endTimeText) ?: (10 * 60)
        MaterialClockTimePickerModal(SimlabStrings.pick(lang, "Pilih Jam Selesai", "Select End Time"), mins / 60, mins % 60, onDismissEndTimePicker) { _, _, fmt ->
            onEndTimePicked(fmt)
        }
    }
}
