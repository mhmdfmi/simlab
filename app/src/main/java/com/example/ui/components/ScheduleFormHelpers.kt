package com.example.ui.components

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
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolPersonnel
import com.example.data.model.SchoolSubject
import com.example.util.ScheduleTimeUtils

fun buildSchedulePersonnelOptions(pool: List<SchoolPersonnel>): List<DropdownOptionItem> {
    return pool.map { person ->
        val sub = if (person.isTeacher) {
            val mapelText = person.subjectNames.joinToString(", ")
            if (person.homeroomClassName.isNotBlank()) "Guru • Wali ${person.homeroomClassName}" else "Guru • $mapelText"
        } else {
            "Staff"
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
    schoolSubjects: List<SchoolSubject>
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
                        subtitle = "$codePrefix${s.classScopeLabel()}"
                    )
                }
        } else {
            selectedGuru.subjectNames.map { sName ->
                DropdownOptionItem(value = sName, label = sName, subtitle = "Mapel Pengampu")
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
                    subtitle = "$codePrefix${s.classScopeLabel()}"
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
            Text("Jadwal KBM Tetap Mingguan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Berulang tiap minggu (Senin-Sabtu)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    if (showDatePicker) {
        MaterialCalendarDatePickerModal(
            initialIsoDate = dateString,
            onDismiss = onDismissDatePicker,
            onDateSelected = { isoDate, _, _, _ -> onDatePicked(isoDate) }
        )
    }
    if (showStartTimePicker) {
        val mins = ScheduleTimeUtils.parseTimeMinutes(startTimeText) ?: (7 * 60)
        MaterialClockTimePickerModal("Pilih Jam Mulai", mins / 60, mins % 60, onDismissStartTimePicker) { _, _, fmt ->
            onStartTimePicked(fmt)
        }
    }
    if (showEndTimePicker) {
        val mins = ScheduleTimeUtils.parseTimeMinutes(endTimeText) ?: (10 * 60)
        MaterialClockTimePickerModal("Pilih Jam Selesai", mins / 60, mins % 60, onDismissEndTimePicker) { _, _, fmt ->
            onEndTimePicked(fmt)
        }
    }
}
