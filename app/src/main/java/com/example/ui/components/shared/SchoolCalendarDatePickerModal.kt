package com.example.ui.components.shared

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.booking.KbmExclusion
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.CalendarDayOperationalMode
import com.example.domain.shared.CalendarDaySource
import com.example.domain.shared.ResolvedCalendarDay
import com.example.domain.shared.SchoolCalendarResolver
import com.example.domain.shared.SpecialCalendarEvent
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.formatDateForLanguage
import com.example.ui.theme.localizeWeekdayShortLabel
import com.example.ui.theme.localizedText
import com.example.ui.theme.monthTitleForLanguage
import com.example.util.ScheduleTimeUtils
import java.util.Locale

import com.example.domain.shared.CachedHolidayDocument
import com.example.domain.shared.SchoolCalendarYearBounds

/**
 * Ambient school calendar state provided at the app shell root so every
 * date picker modal automatically reflects live System Settings, Firestore
 * `holidays_cache`, and No-KBM rules.
 */
data class SchoolCalendarUiContext(
    val policy: SystemOperationalPolicy = SystemOperationalPolicy(),
    val kbmExclusions: List<KbmExclusion> = emptyList(),
    val apiHolidayCache: Map<Int, CachedHolidayDocument> = emptyMap()
)

val LocalSchoolCalendarContext = compositionLocalOf { SchoolCalendarUiContext() }

private val HolidayRed = Color(0xFFDC2626)
private val MuhammadiyahGreen = Color(0xFF059669)
private val ObservanceBlue = Color(0xFF0284C7)

/**
 * Custom Material 3 calendar date picker synchronized with Indonesian SKB 3 Menteri,
 * Muhammadiyah / KHGT calendar, manual overrides, and active No-KBM exclusions.
 *
 * Visual rules:
 * - Sundays and active FULL_HOLIDAY dates display red numerals.
 * - Non-holiday special days keep normal numerals with color-coded dots underneath.
 * - Info panel displays details and source badges exclusively for the selected date.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HolidayAwareCalendarDatePickerModal(
    initialIsoDate: String,
    onDismiss: () -> Unit,
    policyOverride: SystemOperationalPolicy? = null,
    kbmExclusionsOverride: List<KbmExclusion>? = null,
    apiHolidayCacheOverride: Map<Int, CachedHolidayDocument>? = null,
    onDateSelected: (isoDate: String, year: Int, monthZeroBased: Int, dayOfMonth: Int) -> Unit
) {
    val lang = LocalAppLanguage.current
    val reduceMotion = LocalReduceMotion.current
    val ambientCalendar = LocalSchoolCalendarContext.current
    val policy = policyOverride ?: ambientCalendar.policy
    val kbmExclusions = kbmExclusionsOverride ?: ambientCalendar.kbmExclusions
    val apiHolidayCache = apiHolidayCacheOverride ?: ambientCalendar.apiHolidayCache

    val currentYear = remember { SchoolCalendarYearBounds.currentYearWib() }
    val minYearMonth = remember(currentYear) { SchoolCalendarYearBounds.minYearMonth(currentYear) }
    val maxYearMonth = remember(currentYear) { SchoolCalendarYearBounds.maxYearMonth(currentYear) }
    val todayIso = remember { ScheduleTimeUtils.todayIsoDate() }
    val safeTodayIso = remember(todayIso, currentYear) {
        SchoolCalendarYearBounds.clampIsoDate(todayIso, currentYear)
    }
    val normalizedInitial = remember(initialIsoDate, safeTodayIso, currentYear) {
        val candidate = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(initialIsoDate.trim())) {
            initialIsoDate.trim()
        } else {
            safeTodayIso
        }
        SchoolCalendarYearBounds.clampIsoDate(candidate, currentYear)
    }
    val initialYearMonth = remember(normalizedInitial, currentYear) {
        val ym = ScheduleTimeUtils.yearMonthFromIsoDate(normalizedInitial)
        SchoolCalendarYearBounds.clampYearMonth(ym.first, ym.second, currentYear)
    }

    var displayedYearMonth by remember(initialYearMonth) { mutableStateOf(initialYearMonth) }
    var selectedIsoDate by remember(normalizedInitial) { mutableStateOf(normalizedInitial) }
    var showYearPicker by remember { mutableStateOf(false) }

    val canGoPrevMonth = displayedYearMonth != minYearMonth
    val canGoNextMonth = displayedYearMonth != maxYearMonth

    val gridCells = remember(displayedYearMonth) {
        ScheduleTimeUtils.buildMonthGridDates(displayedYearMonth.first, displayedYearMonth.second)
    }
    val weekdayHeaders = remember(lang) {
        listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min").map { localizeWeekdayShortLabel(it, lang) }
    }
    val monthTitle = remember(displayedYearMonth, lang) {
        monthTitleForLanguage(displayedYearMonth.first, displayedYearMonth.second, lang)
    }
    val resolvedSelectedDay = remember(selectedIsoDate, policy, kbmExclusions, apiHolidayCache) {
        SchoolCalendarResolver.resolveDay(
            isoDate = selectedIsoDate,
            policy = policy,
            kbmExclusions = kbmExclusions,
            apiHolidayCache = apiHolidayCache
        )
    }
    val isSelectedSunday = remember(selectedIsoDate) {
        ScheduleTimeUtils.dayNameFromIsoDate(selectedIsoDate).equals("Minggu", ignoreCase = true)
    }
    val yearChoices = remember(currentYear) {
        SchoolCalendarYearBounds.allowedYears(currentYear)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 420.dp)
                .testTag("dialog_calendar_date_picker"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: selected date summary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = localizedText("Pilih Tanggal", "Select Date"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatDateForLanguage(selectedIsoDate, lang),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelectedSunday || resolvedSelectedDay.mode == CalendarDayOperationalMode.FULL_HOLIDAY) {
                                HolidayRed
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (selectedIsoDate != todayIso) {
                        TextButton(
                            onClick = {
                                selectedIsoDate = todayIso
                                displayedYearMonth = ScheduleTimeUtils.yearMonthFromIsoDate(todayIso)
                                showYearPicker = false
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_picker_jump_today")
                        ) {
                            Text(
                                text = localizedText("Hari Ini", "Today"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TealDark
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                // Month & Year navigator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (canGoPrevMonth) {
                                showYearPicker = false
                                val shifted = ScheduleTimeUtils.shiftMonth(
                                    displayedYearMonth.first,
                                    displayedYearMonth.second,
                                    -1
                                )
                                displayedYearMonth = SchoolCalendarYearBounds.clampYearMonth(
                                    shifted.first,
                                    shifted.second,
                                    currentYear
                                )
                            }
                        },
                        enabled = canGoPrevMonth,
                        modifier = Modifier.size(48.dp).testTag("btn_picker_prev_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = localizedText("Bulan Sebelumnya", "Previous Month"),
                            tint = if (canGoPrevMonth) TealDark else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .heightIn(min = 48.dp)
                            .clickable { showYearPicker = !showYearPicker }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("btn_picker_toggle_year"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = monthTitle,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = localizedText("Pilih Tahun", "Select Year"),
                            tint = TealDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            if (canGoNextMonth) {
                                showYearPicker = false
                                val shifted = ScheduleTimeUtils.shiftMonth(
                                    displayedYearMonth.first,
                                    displayedYearMonth.second,
                                    1
                                )
                                displayedYearMonth = SchoolCalendarYearBounds.clampYearMonth(
                                    shifted.first,
                                    shifted.second,
                                    currentYear
                                )
                            }
                        },
                        enabled = canGoNextMonth,
                        modifier = Modifier.size(48.dp).testTag("btn_picker_next_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = localizedText("Bulan Berikutnya", "Next Month"),
                            tint = if (canGoNextMonth) TealDark else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                    }
                }

                if (showYearPicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        yearChoices.chunked(3).forEach { rowYears ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowYears.forEach { year ->
                                    val isCurrentYear = year == displayedYearMonth.first
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isCurrentYear) TealDark else MaterialTheme.colorScheme.surface)
                                            .border(
                                                1.dp,
                                                if (isCurrentYear) TealLight else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                displayedYearMonth = year to displayedYearMonth.second
                                                showYearPicker = false
                                            }
                                            .testTag("picker_year_$year"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = year.toString(),
                                            fontSize = 13.sp,
                                            fontWeight = if (isCurrentYear) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isCurrentYear) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = localizedText(
                                "Tersedia tahun $currentYear dan ${currentYear + 1} (tahun lalu dikunci).",
                                "Available years: $currentYear and ${currentYear + 1} (past years locked)."
                            ),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                } else {
                    // Weekday headers (Sunday column header in red)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekdayHeaders.forEachIndexed { idx, label ->
                            Text(
                                text = label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (idx == 6) HolidayRed else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Calendar grid
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        gridCells.chunked(7).forEach { weekRow ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                weekRow.forEachIndexed { colIndex, cell ->
                                    if (cell == null) {
                                        Spacer(modifier = Modifier.weight(1f).height(48.dp))
                                    } else {
                                        val isSunday = colIndex == 6 || cell.dayName.equals("Minggu", ignoreCase = true)
                                        val isSelected = cell.isoDate == selectedIsoDate
                                        val isToday = cell.isoDate == todayIso
                                        val dayResolution = remember(cell.isoDate, policy, kbmExclusions, apiHolidayCache) {
                                            SchoolCalendarResolver.resolveDay(
                                                isoDate = cell.isoDate,
                                                policy = policy,
                                                kbmExclusions = kbmExclusions,
                                                apiHolidayCache = apiHolidayCache
                                            )
                                        }
                                        val isFullHoliday = dayResolution.mode == CalendarDayOperationalMode.FULL_HOLIDAY
                                        val isRedDate = isSunday || isFullHoliday

                                        val bgColor = when {
                                            isSelected -> TealDark
                                            isToday -> TealDark.copy(alpha = 0.08f)
                                            else -> Color.Transparent
                                        }
                                        val borderColor = when {
                                            isSelected -> TealLight
                                            isToday -> TealDark.copy(alpha = 0.7f)
                                            else -> Color.Transparent
                                        }
                                        val textColor = when {
                                            isSelected -> Color.White
                                            isRedDate -> HolidayRed
                                            isToday -> TealDark
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }

                                        val indicatorDots = remember(dayResolution, isFullHoliday) {
                                            buildList {
                                                if (isFullHoliday) {
                                                    add(HolidayRed)
                                                } else if (dayResolution.mode == CalendarDayOperationalMode.NO_KBM_OPEN) {
                                                    add(StatusAmberText)
                                                }
                                                if (!isFullHoliday && dayResolution.hasMuhammadiyahEvent) {
                                                    add(MuhammadiyahGreen)
                                                } else if (!isFullHoliday && dayResolution.mode == CalendarDayOperationalMode.OPEN_WITH_NOTICE) {
                                                    add(ObservanceBlue)
                                                } else if (isFullHoliday && dayResolution.hasMuhammadiyahEvent) {
                                                    add(MuhammadiyahGreen)
                                                }
                                            }.take(2)
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(bgColor)
                                                .border(
                                                    width = if (isSelected || isToday) 1.5.dp else 0.dp,
                                                    color = borderColor,
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .clickable { selectedIsoDate = cell.isoDate }
                                                .testTag("picker_day_${cell.isoDate}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = cell.dayOfMonth.toString(),
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isSelected || isToday || isRedDate) FontWeight.Bold else FontWeight.Medium,
                                                    color = textColor
                                                )
                                                Row(
                                                    modifier = Modifier.height(6.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    indicatorDots.forEach { dotColor ->
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .background(
                                                                    color = if (isSelected) Color.White else dotColor,
                                                                    shape = CircleShape
                                                                )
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

                    // Compact legend
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PickerLegendDot(HolidayRed, localizedText("Minggu / Libur", "Sun / Holiday"), isRedTextSample = true)
                        PickerLegendDot(MuhammadiyahGreen, localizedText("Muhammadiyah / Islam", "Muhammadiyah / Islamic"))
                        PickerLegendDot(ObservanceBlue, localizedText("Peringatan Masuk", "Open Observance"))
                        PickerLegendDot(StatusAmberText, localizedText("Tanpa KBM", "No-KBM"))
                    }
                }

                // Selected date info panel (ONLY for the currently selected date)
                if (reduceMotion) {
                    SelectedDateInfoPanel(
                        resolvedDay = resolvedSelectedDay,
                        isSunday = isSelectedSunday
                    )
                } else {
                    AnimatedContent(
                        targetState = Triple(selectedIsoDate, resolvedSelectedDay, isSelectedSunday),
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                        label = "picker_selected_day_info"
                    ) { (_, day, sunday) ->
                        SelectedDateInfoPanel(
                            resolvedDay = day,
                            isSunday = sunday
                        )
                    }
                }

                // Dialog actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_picker_cancel_date")
                    ) {
                        Text(SimlabStrings.cancel(lang))
                    }
                    Button(
                        onClick = {
                            val parts = selectedIsoDate.split("-")
                            val y = parts.getOrNull(0)?.toIntOrNull() ?: displayedYearMonth.first
                            val mZero = ((parts.getOrNull(1)?.toIntOrNull() ?: (displayedYearMonth.second + 1)) - 1).coerceIn(0, 11)
                            val d = parts.getOrNull(2)?.toIntOrNull() ?: 1
                            val formattedIso = String.format(Locale.US, "%04d-%02d-%02d", y, mZero + 1, d)
                            onDateSelected(formattedIso, y, mZero, d)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_picker_confirm_date")
                    ) {
                        Text(localizedText("Pilih Tanggal", "Select Date"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedDateInfoPanel(
    resolvedDay: ResolvedCalendarDay,
    isSunday: Boolean
) {
    val lang = LocalAppLanguage.current
    val isFullHoliday = resolvedDay.mode == CalendarDayOperationalMode.FULL_HOLIDAY
    val accent = when {
        isFullHoliday || isSunday -> HolidayRed
        resolvedDay.mode == CalendarDayOperationalMode.NO_KBM_OPEN -> StatusAmberText
        resolvedDay.hasMuhammadiyahEvent -> MuhammadiyahGreen
        resolvedDay.hasSpecialEvents -> ObservanceBlue
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val hasHighlights = isSunday || resolvedDay.hasSpecialEvents || resolvedDay.hasKbmExclusionRule || isFullHoliday

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (hasHighlights) accent.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            )
            .border(
                width = 1.dp,
                color = if (hasHighlights) accent.copy(alpha = 0.38f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(12.dp)
            .testTag("picker_selected_day_panel"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = when {
                        isFullHoliday -> Icons.Default.EventBusy
                        isSunday -> Icons.Default.Weekend
                        else -> Icons.AutoMirrored.Filled.EventNote
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = formatDateForLanguage(resolvedDay.isoDate, lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            val statusBadgeText = when {
                isFullHoliday -> resolvedDay.mode.shortLabel(lang)
                isSunday && resolvedDay.mode == CalendarDayOperationalMode.NORMAL -> localizedText("Libur Akhir Pekan", "Weekend")
                else -> resolvedDay.mode.shortLabel(lang)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = statusBadgeText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
        }

        if (resolvedDay.events.isNotEmpty()) {
            resolvedDay.events.forEachIndexed { idx, event ->
                if (idx > 0) {
                    HorizontalDivider(color = accent.copy(alpha = 0.18f))
                }
                EventDetailRow(event = event)
            }
        } else if (resolvedDay.hasKbmExclusionRule) {
            Text(
                text = localizedText(
                    "Masuk Tanpa KBM: ${resolvedDay.kbmExclusionTitle}",
                    "Open (No-KBM): ${resolvedDay.kbmExclusionTitle}"
                ),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = localizedText(
                    "Sekolah tetap masuk, jadwal KBM reguler disembunyikan.",
                    "School remains open; regular KBM schedule is hidden."
                ),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (isSunday) {
            Text(
                text = if (resolvedDay.events.isEmpty()) {
                    localizedText("Hari Minggu — Libur Akhir Pekan.", "Sunday — Weekend holiday.")
                } else {
                    localizedText("Bertepatan dengan hari Minggu (libur akhir pekan).", "Falls on Sunday (weekend holiday).")
                },
                fontSize = 11.sp,
                color = HolidayRed,
                fontWeight = FontWeight.Medium
            )
        }

        if (!hasHighlights) {
            Text(
                text = localizedText(
                    "Hari operasional normal — tidak ada hari libur atau peringatan khusus.",
                    "Regular operational day — no holidays or special observances."
                ),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventDetailRow(event: SpecialCalendarEvent) {
    val lang = LocalAppLanguage.current
    val sourceAccent = when (event.source) {
        CalendarDaySource.SKB_OFFICIAL -> HolidayRed
        CalendarDaySource.MUHAMMADIYAH_MAKLUMAT -> MuhammadiyahGreen
        CalendarDaySource.ESTIMATED -> StatusAmberText
        CalendarDaySource.SCHOOL_MANUAL -> TealDark
        CalendarDaySource.STATUTORY_FIXED -> ObservanceBlue
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = event.title(lang),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(sourceAccent.copy(alpha = 0.14f))
                    .border(0.5.dp, sourceAccent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = event.source.label(lang),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = sourceAccent
                )
            }
            if (event.hijriLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = event.hijriLabel,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        val note = event.note(lang)
        if (note.isNotBlank()) {
            Text(
                text = note,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun PickerLegendDot(
    color: Color,
    label: String,
    isRedTextSample: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (isRedTextSample) {
            Text(
                text = "17",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, CircleShape)
            )
        }
        Text(
            text = label,
            fontSize = 9.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
