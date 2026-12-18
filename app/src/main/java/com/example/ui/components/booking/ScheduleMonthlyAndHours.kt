package com.example.ui.components.booking

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.localizeDayName
import com.example.ui.theme.localizeWeekdayShortLabel
import com.example.ui.theme.localizedText
import com.example.ui.theme.monthTitleForLanguage
import com.example.util.ScheduleTimeUtils
import com.example.ui.components.shared.MaterialClockTimePickerModal
import com.example.ui.components.shared.PickerTriggerField

@Composable
fun ScheduleMonthlyCalendarCard(
    year: Int,
    monthZeroBased: Int,
    selectedIsoDate: String,
    todayIsoDate: String,
    activeLabFilter: String,
    operationalHours: SchoolOperationalHours,
    allBookings: List<LabBooking>,
    kbmExclusions: List<KbmExclusion> = emptyList(),
    labs: List<Lab> = emptyList(),
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    onSelectDate: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val monthTitle = remember(year, monthZeroBased, lang) {
        monthTitleForLanguage(year, monthZeroBased, lang)
    }
    val gridCells = remember(year, monthZeroBased) {
        ScheduleTimeUtils.buildMonthGridDates(year, monthZeroBased)
    }
    val todayYm = remember(todayIsoDate) { ScheduleTimeUtils.yearMonthFromIsoDate(todayIsoDate) }
    val isCurrentMonth = year == todayYm.first && monthZeroBased == todayYm.second
    val weekdayHeaders = remember(lang) { listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min").map { localizeWeekdayShortLabel(it, lang) } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPrevMonth,
                modifier = Modifier.size(48.dp).testTag("btn_prev_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = localizedText("Bulan Sebelumnya", "Previous Month"),
                    tint = TealDark
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = monthTitle,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!isCurrentMonth) {
                    Text(
                        text = localizedText("Kembali ke Bulan Ini", "Back to This Month"),
                        fontSize = 10.sp,
                        color = TealDark,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable(onClick = onJumpToday)
                            .padding(top = 2.dp)
                    )
                }
            }

            IconButton(
                onClick = onNextMonth,
                modifier = Modifier.size(48.dp).testTag("btn_next_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = localizedText("Bulan Berikutnya", "Next Month"),
                    tint = TealDark
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            weekdayHeaders.forEachIndexed { idx, label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (idx == 6) Color(0xFFDC2626).copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            gridCells.chunked(7).forEach { weekRow ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    weekRow.forEach { cell ->
                        if (cell == null) {
                            Spacer(modifier = Modifier.weight(1f).height(48.dp))
                        } else {
                            val isSelected = cell.isoDate == selectedIsoDate
                            val isToday = cell.isoDate == todayIsoDate
                            val isWorkDay = operationalHours.workDays.any { it.equals(cell.dayName, ignoreCase = true) }

                            val markers = remember(allBookings, kbmExclusions, cell.isoDate, cell.dayName, operationalHours, activeLabFilter) {
                                val res = ScheduleTimeUtils.resolveEffectiveDaySchedule(
                                    isoDate = cell.isoDate,
                                    dayName = cell.dayName,
                                    labFilter = activeLabFilter,
                                    schoolHours = operationalHours,
                                    allBookings = allBookings,
                                    kbmExclusions = kbmExclusions
                                )
                                val hasKbm = res.effectiveKbmEntries.any { !it.isCompletelyReplaced }
                                val hasSpecial = res.specialActivities.isNotEmpty()
                                val activeLabObj = labs.firstOrNull { it.code.equals(activeLabFilter, ignoreCase = true) }
                                val hasExclusion = ScheduleTimeUtils.findMatchingKbmExclusion(
                                    isoDate = cell.isoDate,
                                    labId = activeLabFilter,
                                    exclusions = kbmExclusions,
                                    majorId = activeLabObj?.effectiveMajorId(),
                                    majorCode = activeLabObj?.effectiveMajorCode()
                                ) != null
                                Triple(hasKbm, hasSpecial, hasExclusion)
                            }

                            val bgColor = when {
                                isSelected -> TealDark
                                markers.third -> StatusAmberBg.copy(alpha = 0.65f)
                                isToday -> TealDark.copy(alpha = 0.12f)
                                else -> Color.Transparent
                            }
                            val borderColor = when {
                                isSelected -> TealLight
                                markers.third -> StatusAmberText.copy(alpha = 0.55f)
                                isToday -> TealDark.copy(alpha = 0.65f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
                            }
                            val textColor = when {
                                isSelected -> Color.White
                                !isWorkDay -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                isToday -> TealDark
                                else -> MaterialTheme.colorScheme.onSurface
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor)
                                    .border(if (isToday || isSelected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
                                    .clickable { onSelectDate(cell.isoDate) }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = cell.dayOfMonth.toString(),
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected || isToday) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = textColor
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.height(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (markers.first) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .background(if (isSelected) Color.White else TealLight, CircleShape)
                                            )
                                        }
                                        if (markers.second) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .background(Color(0xFFF59E0B), CircleShape)
                                            )
                                        }
                                        if (markers.third && !markers.first && !markers.second) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .background(if (isSelected) Color.White else StatusAmberText, CircleShape)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarLegendItem(dotColor = TealLight, label = localizedText("KBM Tetap", "Regular Classes"))
            CalendarLegendItem(dotColor = Color(0xFFF59E0B), label = localizedText("Kegiatan / Pinjam Lab", "Activities / Bookings"))
            CalendarLegendItem(dotColor = StatusAmberText, label = localizedText("Tanpa KBM", "No-KBM"))
            CalendarLegendItem(dotColor = TealDark, label = localizedText("Hari Ini", "Today"), isOutlined = true)
        }
    }
}

@Composable
private fun CalendarLegendItem(
    dotColor: Color,
    label: String,
    isOutlined: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .then(
                    if (isOutlined) Modifier.border(1.5.dp, dotColor, CircleShape)
                    else Modifier.background(dotColor, CircleShape)
                )
        )
        Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SchoolOperationalHoursDialog(
    currentHours: SchoolOperationalHours,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>) -> Unit
) {
    val lang = LocalAppLanguage.current
    var startTime by remember { mutableStateOf(currentHours.startTime) }
    var endTime by remember { mutableStateOf(currentHours.endTime) }
    var selectedDays by remember { mutableStateOf(currentHours.workDays.toSet()) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AccessTime, contentDescription = null, tint = TealDark, modifier = Modifier.size(20.dp))
                Text(localizedText("Pengaturan Operasional Sekolah", "School Operating Hours Settings"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = localizedText(
                        "Khusus Creator Web Permanen: Mengatur batas jam buka/tutup sekolah yang digunakan sebagai acuan KBM Tetap dan kegiatan pengganti.",
                        "Permanent Creator Web Only: Configures school open/close hours used as reference for regular classes and override activities."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickerTriggerField(
                        label = localizedText("Jam Buka (WIB)", "Opening Time (WIB)"),
                        valueText = "$startTime WIB",
                        icon = Icons.Default.Schedule,
                        onClick = { showStartPicker = true },
                        modifier = Modifier.weight(1f)
                    )
                    PickerTriggerField(
                        label = localizedText("Jam Tutup (WIB)", "Closing Time (WIB)"),
                        valueText = "$endTime WIB",
                        icon = Icons.Default.Schedule,
                        onClick = { showEndPicker = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(localizedText("Hari Operasional (Senin - Sabtu):", "Operating Days (Monday - Saturday):"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ScheduleTimeUtils.WORK_DAYS.forEach { day ->
                        val checked = selectedDays.contains(day)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedDays = if (checked && selectedDays.size > 1) {
                                        selectedDays - day
                                    } else {
                                        selectedDays + day
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedDays = if (!isChecked && selectedDays.size > 1) {
                                        selectedDays - day
                                    } else {
                                        selectedDays + day
                                    }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = TealDark)
                            )
                            Text(localizeDayName(day, lang), fontSize = 12.sp)
                        }
                    }
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val s = ScheduleTimeUtils.parseTimeMinutes(startTime)
                    val e = ScheduleTimeUtils.parseTimeMinutes(endTime)
                    if (s == null || e == null) {
                        errorMsg = SimlabStrings.pick(lang, "Gunakan format HH:mm yang valid (mis. 07:00 dan 16:00).", "Use a valid HH:mm format (e.g., 07:00 and 16:00).")
                        return@Button
                    }
                    if (e <= s) {
                        errorMsg = SimlabStrings.pick(lang, "Jam tutup harus lebih besar daripada jam buka.", "Closing time must be later than opening time.")
                        return@Button
                    }
                    val orderedDays = ScheduleTimeUtils.WORK_DAYS.filter { selectedDays.contains(it) }
                    onSave(ScheduleTimeUtils.formatMinutes(s), ScheduleTimeUtils.formatMinutes(e), orderedDays)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text(localizedText("Simpan Pengaturan", "Save Settings"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )

    if (showStartPicker) {
        val mins = ScheduleTimeUtils.parseTimeMinutes(startTime) ?: (7 * 60)
        MaterialClockTimePickerModal(
            title = SimlabStrings.pick(lang, "Jam Buka Sekolah", "School Opening Time"),
            initialHour = mins / 60,
            initialMinute = mins % 60,
            onDismiss = { showStartPicker = false },
            onTimeSelected = { _, _, formatted ->
                startTime = formatted
                errorMsg = null
                showStartPicker = false
            }
        )
    }

    if (showEndPicker) {
        val mins = ScheduleTimeUtils.parseTimeMinutes(endTime) ?: (16 * 60)
        MaterialClockTimePickerModal(
            title = SimlabStrings.pick(lang, "Jam Tutup Sekolah", "School Closing Time"),
            initialHour = mins / 60,
            initialMinute = mins % 60,
            onDismiss = { showEndPicker = false },
            onTimeSelected = { _, _, formatted ->
                endTime = formatted
                errorMsg = null
                showEndPicker = false
            }
        )
    }
}
