package com.example.ui.components.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.localizedText
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Clickable picker field styled consistently with Material 3 outlined inputs,
 * meeting >= 48.dp touch target height.
 */
@Composable
fun PickerTriggerField(
    label: String,
    valueText: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = valueText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TealDark,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Material 3 Calendar DatePickerDialog returning YYYY-MM-DD (UTC-safe conversion).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialCalendarDatePickerModal(
    initialIsoDate: String,
    onDismiss: () -> Unit,
    onDateSelected: (isoDate: String, year: Int, monthZeroBased: Int, dayOfMonth: Int) -> Unit
) {
    val lang = LocalAppLanguage.current
    val initialUtcMillis = remember(initialIsoDate) {
        isoDateToUtcMidnightMillis(initialIsoDate)
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis ?: initialUtcMillis
                    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                        timeInMillis = millis
                    }
                    val y = utcCal.get(Calendar.YEAR)
                    val m = utcCal.get(Calendar.MONTH)
                    val d = utcCal.get(Calendar.DAY_OF_MONTH)
                    val iso = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                    onDateSelected(iso, y, m, d)
                }
            ) {
                Text(localizedText("Pilih Tanggal", "Select Date"), fontWeight = FontWeight.Bold, color = TealDark)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

/**
 * Material 3 24-hour TimePicker dialog returning hour & minute + "HH:mm".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialClockTimePickerModal(
    title: String? = null,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onTimeSelected: (hour: Int, minute: Int, formatted: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val resolvedTitle = title ?: localizedText("Pilih Jam (WIB)", "Select Time (WIB)")
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(resolvedTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = timePickerState)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val h = timePickerState.hour
                    val m = timePickerState.minute
                    val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                    onTimeSelected(h, m, formatted)
                }
            ) {
                Text(localizedText("Pilih Jam", "Select Time"), fontWeight = FontWeight.Bold, color = TealDark)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}

/**
 * Combined Date (Calendar) + Time (Clock) row selector for a Calendar timestamp.
 */
@Composable
fun CalendarDateTimeRow(
    sectionLabel: String,
    timeInMillis: Long,
    onTimeChanged: (Long) -> Unit
) {
    val lang = LocalAppLanguage.current
    val cal = remember(timeInMillis) {
        Calendar.getInstance().apply { setTimeInMillis(timeInMillis) }
    }
    val locale = remember(lang) {
        if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
    }
    val dateDisplayFormat = remember(locale) { SimpleDateFormat("EEE, dd MMM yyyy", locale) }
    val timeDisplayFormat = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val isoFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = sectionLabel,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PickerTriggerField(
                label = localizedText("Tanggal (Kalender)", "Date (Calendar)"),
                valueText = dateDisplayFormat.format(cal.time),
                icon = Icons.Default.CalendarMonth,
                onClick = { showDatePicker = true },
                modifier = Modifier.weight(1.35f)
            )
            PickerTriggerField(
                label = localizedText("Jam (WIB)", "Time (WIB)"),
                valueText = "${timeDisplayFormat.format(cal.time)} WIB",
                icon = Icons.Default.Schedule,
                onClick = { showTimePicker = true },
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showDatePicker) {
        MaterialCalendarDatePickerModal(
            initialIsoDate = isoFormat.format(cal.time),
            onDismiss = { showDatePicker = false },
            onDateSelected = { _, year, monthZeroBased, dayOfMonth ->
                val updated = Calendar.getInstance().apply {
                    setTimeInMillis(timeInMillis)
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, monthZeroBased)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onTimeChanged(updated.timeInMillis)
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        MaterialClockTimePickerModal(
            title = localizedText("Pilih Jam ($sectionLabel)", "Select Time ($sectionLabel)"),
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            onDismiss = { showTimePicker = false },
            onTimeSelected = { hour, minute, _ ->
                val updated = Calendar.getInstance().apply {
                    setTimeInMillis(timeInMillis)
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onTimeChanged(updated.timeInMillis)
                showTimePicker = false
            }
        )
    }
}

private fun isoDateToUtcMidnightMillis(isoDate: String): Long {
    val parts = isoDate.trim().split("-")
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    if (parts.size == 3) {
        val y = parts[0].toIntOrNull()
        val m = parts[1].toIntOrNull()
        val d = parts[2].toIntOrNull()
        if (y != null && m != null && d != null && m in 1..12 && d in 1..31) {
            utcCal.set(y, m - 1, d, 0, 0, 0)
            utcCal.set(Calendar.MILLISECOND, 0)
            return utcCal.timeInMillis
        }
    }
    val local = Calendar.getInstance()
    utcCal.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    utcCal.set(Calendar.MILLISECOND, 0)
    return utcCal.timeInMillis
}
