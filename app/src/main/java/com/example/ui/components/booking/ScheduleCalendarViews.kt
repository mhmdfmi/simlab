package com.example.ui.components.booking

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.data.model.booking.LabBooking
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.localizeWeekdayShortLabel
import com.example.ui.theme.localizedText
import com.example.util.CalendarDayMeta
import com.example.util.ScheduleTimeUtils

enum class ScheduleViewMode(val label: String, val tag: String) {
    DAILY("Harian", "tab_schedule_daily"),
    WEEKLY("Mingguan", "tab_schedule_weekly"),
    MONTHLY("Bulanan", "tab_schedule_monthly");

    fun labelFor(lang: AppLanguage): String = when (this) {
        DAILY -> SimlabStrings.pick(lang, "Harian", "Daily")
        WEEKLY -> SimlabStrings.pick(lang, "Mingguan", "Weekly")
        MONTHLY -> SimlabStrings.pick(lang, "Bulanan", "Monthly")
    }
}

enum class ScheduleCategoryFilter(val label: String, val tag: String) {
    ALL("Semua", "filter_schedule_all"),
    KBM_ONLY("KBM Tetap", "filter_schedule_kbm"),
    ACTIVITY_ONLY("Kegiatan", "filter_schedule_activity");

    fun labelFor(lang: AppLanguage): String = when (this) {
        ALL -> SimlabStrings.all(lang)
        KBM_ONLY -> SimlabStrings.pick(lang, "KBM Tetap", "Regular Classes")
        ACTIVITY_ONLY -> SimlabStrings.pick(lang, "Kegiatan", "Activities")
    }
}

@Composable
fun ScheduleModeSwitcher(
    selectedMode: ScheduleViewMode,
    onSelectMode: (ScheduleViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ScheduleViewMode.entries.forEach { mode ->
            val isSelected = mode == selectedMode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) TealDark else Color.Transparent)
                    .clickable { onSelectMode(mode) }
                    .padding(vertical = 8.dp, horizontal = 6.dp)
                    .testTag(mode.tag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.labelFor(LocalAppLanguage.current),
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ScheduleDailyStripBar(
    calendarDaysList: List<Triple<String, String, String>>,
    selectedDayOffset: Int,
    customIsoDate: String?,
    activeLabFilter: String,
    operationalHours: SchoolOperationalHours,
    allBookings: List<LabBooking>,
    kbmExclusions: List<KbmExclusion> = emptyList(),
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    onSelectOffset: (Int) -> Unit,
    onOpenDatePicker: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        calendarDaysList.forEachIndexed { index, (dayName, dateStr, isoDate) ->
            val isSelected = customIsoDate == null && selectedDayOffset == index
            val hasActivity = remember(allBookings, kbmExclusions, isoDate, dayName, operationalHours, activeLabFilter, operationalPolicy) {
                val res = ScheduleTimeUtils.resolveEffectiveDaySchedule(
                    isoDate = isoDate,
                    dayName = dayName,
                    labFilter = activeLabFilter,
                    schoolHours = operationalHours,
                    allBookings = allBookings,
                    kbmExclusions = kbmExclusions,
                    operationalPolicy = operationalPolicy
                )
                res.specialActivities.isNotEmpty() || res.effectiveKbmEntries.any { !it.isCompletelyReplaced }
            }

            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) TealDark else MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        if (isSelected) TealLight else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelectOffset(index) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val lang = LocalAppLanguage.current
                    Text(
                        text = if (index == 0) localizedText("Hari ini", "Today") else localizeWeekdayShortLabel(dayName.take(3), lang),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = dateStr,
                        fontSize = 10.sp,
                        color = if (isSelected) Color(0xFFCCFBF1) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (hasActivity) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(if (isSelected) Color.White else TealLight, CircleShape)
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (customIsoDate != null) TealDark else MaterialTheme.colorScheme.surface)
                .border(
                    1.dp,
                    if (customIsoDate != null) TealLight else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    RoundedCornerShape(12.dp)
                )
                .clickable(onClick = onOpenDatePicker)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("btn_pick_custom_date")
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = localizedText("Pilih Tgl", "Pick Date"),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (customIsoDate != null) Color.White else TealDark
                )
                Text(
                    text = customIsoDate ?: localizedText("Kalender", "Calendar"),
                    fontSize = 10.sp,
                    color = if (customIsoDate != null) Color(0xFFCCFBF1) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ScheduleWeeklyNavigatorBar(
    weekDays: List<CalendarDayMeta>,
    weekOffset: Int,
    selectedWeekDayFilter: String,
    activeLabFilter: String,
    operationalHours: SchoolOperationalHours,
    allBookings: List<LabBooking>,
    kbmExclusions: List<KbmExclusion> = emptyList(),
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onResetThisWeek: () -> Unit,
    onSelectDayFilter: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val firstIso = weekDays.firstOrNull()?.isoDate.orEmpty()
    val lastIso = weekDays.lastOrNull()?.isoDate.orEmpty()
    val rangeTitle = remember(firstIso, lastIso, lang) {
        if (firstIso.isNotBlank() && lastIso.isNotBlank()) {
            "${com.example.ui.theme.formatShortDateForLanguage(firstIso, lang)} – ${com.example.ui.theme.formatDateForLanguage(lastIso, lang)}"
        } else {
            SimlabStrings.pick(lang, "Minggu Ini", "This Week")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPrevWeek,
                modifier = Modifier.size(48.dp).testTag("btn_prev_week")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = localizedText("Minggu Sebelumnya", "Previous Week"),
                    tint = TealDark
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = rangeTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (weekOffset == 0) {
                    Text(
                        text = localizedText("Minggu Berjalan", "Current Week"),
                        fontSize = 10.sp,
                        color = TealDark,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Text(
                        text = localizedText("Ketuk untuk kembali ke Minggu Ini", "Tap to return to This Week"),
                        fontSize = 10.sp,
                        color = TealDark,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onResetThisWeek)
                    )
                }
            }

            IconButton(
                onClick = onNextWeek,
                modifier = Modifier.size(48.dp).testTag("btn_next_week")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = localizedText("Minggu Berikutnya", "Next Week"),
                    tint = TealDark
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isAllSelected = selectedWeekDayFilter == "ALL"
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isAllSelected) TealDark else MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        if (isAllSelected) TealLight else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectDayFilter("ALL") }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = SimlabStrings.all(lang),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isAllSelected) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText("7 Hari", "7 Days"),
                        fontSize = 10.sp,
                        color = if (isAllSelected) Color(0xFFCCFBF1) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            weekDays.forEach { dayMeta ->
                val isSelected = selectedWeekDayFilter.equals(dayMeta.dayName, ignoreCase = true)
                val daySummary = remember(allBookings, kbmExclusions, dayMeta.isoDate, dayMeta.dayName, operationalHours, activeLabFilter, operationalPolicy) {
                    val res = ScheduleTimeUtils.resolveEffectiveDaySchedule(
                        isoDate = dayMeta.isoDate,
                        dayName = dayMeta.dayName,
                        labFilter = activeLabFilter,
                        schoolHours = operationalHours,
                        allBookings = allBookings,
                        kbmExclusions = kbmExclusions,
                        operationalPolicy = operationalPolicy
                    )
                    val kbmCount = res.effectiveKbmEntries.count { !it.isCompletelyReplaced }
                    val specCount = res.specialActivities.size
                    kbmCount to specCount
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) TealDark else MaterialTheme.colorScheme.surface)
                        .border(
                            1.dp,
                            if (isSelected) TealLight else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectDayFilter(dayMeta.dayName) }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = localizeWeekdayShortLabel(dayMeta.dayName.take(3), lang),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${dayMeta.dayOfMonth}",
                            fontSize = 10.sp,
                            color = if (isSelected) Color(0xFFCCFBF1) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (daySummary.first > 0 || daySummary.second > 0) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                if (daySummary.first > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .background(if (isSelected) Color.White else TealLight, CircleShape)
                                    )
                                }
                                if (daySummary.second > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .background(Color(0xFFF59E0B), CircleShape)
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

@Composable
fun EmptyScheduleBox(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
