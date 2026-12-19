package com.example.util

import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.booking.LabBooking
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.SchoolCalendarResolver
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

data class TimeWindow(
    val startMinutes: Int,
    val endMinutes: Int
) {
    fun format(): String = "${ScheduleTimeUtils.formatMinutes(startMinutes)} - ${ScheduleTimeUtils.formatMinutes(endMinutes)}"
}

data class EffectiveKbmEntry(
    val masterBooking: LabBooking,
    val originalWindow: TimeWindow?,
    val effectiveSegments: List<TimeWindow>,
    val isCompletelyReplaced: Boolean,
    val wasAdjusted: Boolean,
    val adjustmentReason: String,
    val overridingActivities: List<LabBooking>
)

data class DayScheduleResolution(
    val effectiveKbmEntries: List<EffectiveKbmEntry>,
    val specialActivities: List<LabBooking>
)

object ScheduleTimeUtils {

    const val MAX_SEMESTER_DAYS = 186L
    val WORK_DAYS = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")

    fun findMatchingKbmExclusion(
        isoDate: String,
        labId: String,
        exclusions: List<KbmExclusion>,
        majorId: String? = null,
        majorCode: String? = null
    ): KbmExclusion? {
        if (isoDate.isBlank() || exclusions.isEmpty()) return null
        return exclusions.firstOrNull { ex ->
            ex.coversDate(isoDate) && ex.appliesToLab(
                targetLabId = labId,
                targetMajorId = majorId,
                targetMajorCode = majorCode
            )
        }
    }

    fun countDaysInclusive(startIso: String, endIso: String): Long? {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val start = sdf.parse(startIso.trim()) ?: return null
            val end = sdf.parse(endIso.trim()) ?: return null
            if (end.time < start.time) return null
            TimeUnit.MILLISECONDS.toDays(end.time - start.time) + 1L
        } catch (_: Exception) {
            null
        }
    }

    fun validateSemesterRange(startIso: String, endIso: String): String? {
        val cleanStart = startIso.trim()
        val cleanEnd = endIso.trim()
        if (cleanStart.isBlank() || cleanEnd.isBlank()) {
            return "Tanggal mulai dan selesai periode wajib diisi."
        }
        val days = countDaysInclusive(cleanStart, cleanEnd)
            ?: return "Tanggal selesai harus sama atau lebih besar dari tanggal mulai."
        if (days > MAX_SEMESTER_DAYS) {
            return "Rentang laporan maksimal 1 semester ajaran (6 bulan / $MAX_SEMESTER_DAYS hari). Saat ini: $days hari."
        }
        return null
    }

    fun defaultSemesterRange(todayIso: String = todayIsoDate()): Pair<String, String> {
        val (year, monthZero) = yearMonthFromIsoDate(todayIso)
        return if (monthZero >= Calendar.JULY) {
            String.format(Locale.US, "%04d-07-01", year) to todayIso
        } else {
            String.format(Locale.US, "%04d-01-01", year) to todayIso
        }
    }

    fun enumerateDates(startIso: String, endIso: String): List<CalendarDayMeta> {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val startDate = runCatching { sdf.parse(startIso.trim()) }.getOrNull() ?: return emptyList()
        val endDate = runCatching { sdf.parse(endIso.trim()) }.getOrNull() ?: return emptyList()
        if (endDate.time < startDate.time) return emptyList()
        val days = TimeUnit.MILLISECONDS.toDays(endDate.time - startDate.time) + 1L
        if (days > MAX_SEMESTER_DAYS) return emptyList()

        val cal = Calendar.getInstance().apply {
            time = startDate
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val list = mutableListOf<CalendarDayMeta>()
        for (i in 0 until days.toInt()) {
            list.add(
                CalendarDayMeta(
                    isoDate = sdf.format(cal.time),
                    dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
                    dayName = indonesianDayName(cal.get(Calendar.DAY_OF_WEEK))
                )
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return list
    }

    fun parseTimeMinutes(raw: String): Int? {
        val match = Regex("""(\d{1,2})[:.](\d{2})""").find(raw.trim()) ?: return null
        val (hStr, mStr) = match.destructured
        val h = hStr.toIntOrNull() ?: return null
        val m = mStr.toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun formatMinutes(minutes: Int): String {
        val clamped = minutes.coerceIn(0, 23 * 60 + 59)
        val h = clamped / 60
        val m = clamped % 60
        return "%02d:%02d".format(Locale.US, h, m)
    }

    fun parseTimeRange(lessonHour: String): TimeWindow? {
        val regex = Regex("""(\d{1,2})[:.](\d{2})\s*[-–]\s*(\d{1,2})[:.](\d{2})""")
        val match = regex.find(lessonHour) ?: return null
        val (h1, m1, h2, m2) = match.destructured
        val startH = h1.toIntOrNull() ?: return null
        val startM = m1.toIntOrNull() ?: return null
        val endH = h2.toIntOrNull() ?: return null
        val endM = m2.toIntOrNull() ?: return null
        if (startH !in 0..23 || startM !in 0..59 || endH !in 0..23 || endM !in 0..59) return null
        val start = startH * 60 + startM
        val end = endH * 60 + endM
        if (end <= start) return null
        return TimeWindow(start, end)
    }

    fun indonesianDayName(dayOfWeek: Int): String {
        return when (dayOfWeek) {
            Calendar.SUNDAY -> "Minggu"
            Calendar.MONDAY -> "Senin"
            Calendar.TUESDAY -> "Selasa"
            Calendar.WEDNESDAY -> "Rabu"
            Calendar.THURSDAY -> "Kamis"
            Calendar.FRIDAY -> "Jumat"
            Calendar.SATURDAY -> "Sabtu"
            else -> ""
        }
    }

    fun dayNameFromIsoDate(isoDate: String): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val date = sdf.parse(isoDate.trim()) ?: return ""
            val cal = Calendar.getInstance().apply { time = date }
            indonesianDayName(cal.get(Calendar.DAY_OF_WEEK))
        } catch (_: Exception) {
            ""
        }
    }

    fun buildTimestampsForDate(isoDate: String, startHhMm: String, endHhMm: String): Pair<Timestamp, Timestamp>? {
        val startMin = parseTimeMinutes(startHhMm) ?: return null
        val endMin = parseTimeMinutes(endHhMm) ?: return null
        if (endMin <= startMin) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val parsed = sdf.parse(isoDate.trim()) ?: return null
            val startCal = Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, startMin / 60)
                set(Calendar.MINUTE, startMin % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, endMin / 60)
                set(Calendar.MINUTE, endMin % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            Timestamp(startCal.time) to Timestamp(endCal.time)
        } catch (_: Exception) {
            null
        }
    }

    fun extractBookingWindowOnDate(
        booking: LabBooking,
        isoDate: String,
        schoolHours: SchoolOperationalHours
    ): TimeWindow? {
        val opStart = parseTimeMinutes(schoolHours.startTime) ?: (7 * 60)
        val opEnd = parseTimeMinutes(schoolHours.endTime) ?: (16 * 60)
        if (booking.isFullDay) {
            return TimeWindow(opStart, opEnd.coerceAtLeast(opStart + 1))
        }
        parseTimeRange(booking.lessonHour)?.let { return it }

        val s = booking.startTime
        val e = booking.endTime
        if (s != null && e != null && e.seconds > s.seconds) {
            val sCal = Calendar.getInstance().apply { time = s.toDate() }
            val eCal = Calendar.getInstance().apply { time = e.toDate() }
            val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val sIso = isoFormat.format(sCal.time)
            val eIso = isoFormat.format(eCal.time)
            val startMin = if (sIso < isoDate) 0 else sCal.get(Calendar.HOUR_OF_DAY) * 60 + sCal.get(Calendar.MINUTE)
            val endMin = if (eIso > isoDate) 24 * 60 - 1 else eCal.get(Calendar.HOUR_OF_DAY) * 60 + eCal.get(Calendar.MINUTE)
            if (endMin > startMin) return TimeWindow(startMin, endMin)
        }
        return null
    }

    fun doesDatedBookingFallOnDate(booking: LabBooking, isoDate: String): Boolean {
        if (booking.dateString.isNotBlank() && booking.dateString == isoDate) return true
        val s = booking.startTime
        val e = booking.endTime
        if (s != null && e != null) {
            val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val sIso = isoFormat.format(s.toDate())
            val eIso = isoFormat.format(e.toDate())
            return isoDate in sIso..eIso
        }
        return false
    }

    fun subtractIntervals(
        baseStart: Int,
        baseEnd: Int,
        subtractions: List<TimeWindow>
    ): List<TimeWindow> {
        if (baseEnd <= baseStart) return emptyList()
        var current = listOf(TimeWindow(baseStart, baseEnd))
        for (sub in subtractions) {
            if (sub.endMinutes <= sub.startMinutes) continue
            val next = mutableListOf<TimeWindow>()
            for (seg in current) {
                if (sub.endMinutes <= seg.startMinutes || sub.startMinutes >= seg.endMinutes) {
                    next.add(seg)
                } else {
                    if (sub.startMinutes > seg.startMinutes) {
                        next.add(TimeWindow(seg.startMinutes, sub.startMinutes))
                    }
                    if (sub.endMinutes < seg.endMinutes) {
                        next.add(TimeWindow(sub.endMinutes, seg.endMinutes))
                    }
                }
            }
            current = next
        }
        return current.filter { it.endMinutes > it.startMinutes }
    }

    fun resolveEffectiveDaySchedule(
        isoDate: String,
        dayName: String,
        labFilter: String,
        schoolHours: SchoolOperationalHours,
        allBookings: List<LabBooking>,
        kbmExclusions: List<KbmExclusion> = emptyList(),
        operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
    ): DayScheduleResolution {
        val opStart = parseTimeMinutes(schoolHours.startTime) ?: (7 * 60)
        val opEnd = parseTimeMinutes(schoolHours.endTime) ?: (16 * 60)

        val activeStatuses = setOf(BookingStatus.APPROVED.code, BookingStatus.PENDING.code)
        val validBookings = allBookings.filter { it.status in activeStatuses }

        val specialActivities = validBookings.filter { item ->
            if (item.isKbmSchedule()) return@filter false
            val matchesLab = labFilter == "ALL" || labFilter.isBlank() ||
                item.labId == labFilter || item.labId == "ALL" || item.applyToAllLabs
            val matchesDate = doesDatedBookingFallOnDate(item, isoDate)
            matchesLab && matchesDate
        }.sortedBy { extractBookingWindowOnDate(it, isoDate, schoolHours)?.startMinutes ?: 0 }

        val kbmItems = validBookings.filter { item ->
            if (!item.isKbmSchedule()) return@filter false
            val matchesLab = labFilter == "ALL" || labFilter.isBlank() || item.labId == labFilter
            val matchesDay = item.dayOfWeek.equals(dayName, ignoreCase = true)
            matchesLab && matchesDay
        }.sortedBy { parseTimeRange(it.lessonHour)?.startMinutes ?: 0 }

        val isWorkDay = schoolHours.workDays.any { it.equals(dayName, ignoreCase = true) }

        val effectiveKbmEntries = kbmItems.map { kbm ->
            val rawRange = parseTimeRange(kbm.lessonHour) ?: TimeWindow(opStart, opEnd)
            val clampedStart = maxOf(rawRange.startMinutes, opStart)
            val clampedEnd = minOf(rawRange.endMinutes, opEnd)
            val resolvedCalendarDay = SchoolCalendarResolver.resolveDay(
                isoDate = isoDate,
                policy = operationalPolicy,
                kbmExclusions = kbmExclusions,
                labId = kbm.labId,
                majorId = kbm.majorId,
                majorCode = kbm.majorCode
            )
            val matchedExclusion = findMatchingKbmExclusion(
                isoDate = isoDate,
                labId = kbm.labId,
                exclusions = kbmExclusions,
                majorId = kbm.majorId,
                majorCode = kbm.majorCode
            )

            val applicableOverrides = specialActivities.filter { act ->
                (act.overrideKbm || act.isFullDay) &&
                    (act.labId == kbm.labId || act.labId == "ALL" || act.applyToAllLabs)
            }

            if (!isWorkDay) {
                EffectiveKbmEntry(
                    masterBooking = kbm,
                    originalWindow = rawRange,
                    effectiveSegments = emptyList(),
                    isCompletelyReplaced = true,
                    wasAdjusted = true,
                    adjustmentReason = "Hari $dayName di luar hari operasional sekolah.",
                    overridingActivities = emptyList()
                )
            } else if (resolvedCalendarDay.blocksOperations) {
                val holidayTitle = resolvedCalendarDay.primaryEvent?.titleId.orEmpty().ifBlank { isoDate }
                EffectiveKbmEntry(
                    masterBooking = kbm,
                    originalWindow = rawRange,
                    effectiveSegments = emptyList(),
                    isCompletelyReplaced = true,
                    wasAdjusted = true,
                    adjustmentReason = "Libur Penuh ($holidayTitle).",
                    overridingActivities = emptyList()
                )
            } else if (resolvedCalendarDay.suppressesRegularKbm) {
                val reasonSuffix = matchedExclusion?.reason?.trim()?.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                val reasonTitle = if (matchedExclusion != null) {
                    "Tanpa KBM (${matchedExclusion.title}): ${matchedExclusion.startDateIso} s.d. ${matchedExclusion.endDateIso}$reasonSuffix"
                } else {
                    "Masuk Tanpa KBM (${resolvedCalendarDay.primaryEvent?.titleId.orEmpty().ifBlank { isoDate }})"
                }
                EffectiveKbmEntry(
                    masterBooking = kbm,
                    originalWindow = rawRange,
                    effectiveSegments = emptyList(),
                    isCompletelyReplaced = true,
                    wasAdjusted = true,
                    adjustmentReason = reasonTitle,
                    overridingActivities = emptyList()
                )
            } else if (clampedEnd <= clampedStart) {
                EffectiveKbmEntry(
                    masterBooking = kbm,
                    originalWindow = rawRange,
                    effectiveSegments = emptyList(),
                    isCompletelyReplaced = true,
                    wasAdjusted = true,
                    adjustmentReason = "Di luar jam operasional sekolah (${schoolHours.startTime} - ${schoolHours.endTime} WIB).",
                    overridingActivities = emptyList()
                )
            } else {
                val fullDayOverride = applicableOverrides.firstOrNull { it.isFullDay }
                if (fullDayOverride != null) {
                    EffectiveKbmEntry(
                        masterBooking = kbm,
                        originalWindow = rawRange,
                        effectiveSegments = emptyList(),
                        isCompletelyReplaced = true,
                        wasAdjusted = true,
                        adjustmentReason = "Digantikan sehari penuh oleh kegiatan '${fullDayOverride.purpose}'",
                        overridingActivities = listOf(fullDayOverride)
                    )
                } else {
                    val subtractionWindows = applicableOverrides.mapNotNull { act ->
                        val w = extractBookingWindowOnDate(act, isoDate, schoolHours) ?: return@mapNotNull null
                        val endWithBuffer = (w.endMinutes + act.transitionMinutes.coerceAtLeast(0)).coerceAtMost(24 * 60)
                        TimeWindow(w.startMinutes, endWithBuffer)
                    }

                    val remaining = subtractIntervals(clampedStart, clampedEnd, subtractionWindows)
                    val trimmedByOpHours = clampedStart > rawRange.startMinutes || clampedEnd < rawRange.endMinutes
                    val reducedByEvents = applicableOverrides.isNotEmpty() &&
                        (remaining.size != 1 || remaining.firstOrNull() != TimeWindow(clampedStart, clampedEnd))
                    val wasAdjusted = trimmedByOpHours || reducedByEvents || remaining.isEmpty()

                    val reason = when {
                        remaining.isEmpty() && applicableOverrides.isNotEmpty() ->
                            "Waktu KBM habis digunakan oleh: ${applicableOverrides.joinToString(", ") { it.purpose }}"
                        applicableOverrides.isNotEmpty() && reducedByEvents ->
                            "Waktu KBM disesuaikan otomatis (asal ${rawRange.format()} WIB, dikurangi ${applicableOverrides.joinToString(", ") { it.purpose }})"
                        trimmedByOpHours ->
                            "Waktu disesuaikan mengikuti jam operasional sekolah (${schoolHours.startTime} - ${schoolHours.endTime} WIB)"
                        else -> ""
                    }

                    EffectiveKbmEntry(
                        masterBooking = kbm,
                        originalWindow = rawRange,
                        effectiveSegments = remaining,
                        isCompletelyReplaced = remaining.isEmpty(),
                        wasAdjusted = wasAdjusted,
                        adjustmentReason = reason,
                        overridingActivities = applicableOverrides
                    )
                }
            }
        }

        return DayScheduleResolution(
            effectiveKbmEntries = effectiveKbmEntries,
            specialActivities = specialActivities
        )
    }

    fun todayIsoDate(): String {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return isoFormat.format(Calendar.getInstance().time)
    }

    fun formatIndonesianDate(isoDate: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(isoDate.trim())
                ?: return isoDate
            SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(parsed)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun formatShortDateDdMmm(isoDate: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(isoDate.trim())
                ?: return isoDate
            SimpleDateFormat("dd MMM", Locale.forLanguageTag("id-ID")).format(parsed)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun yearMonthFromIsoDate(isoDate: String): Pair<Int, Int> {
        val cal = Calendar.getInstance()
        try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(isoDate.trim())
            if (parsed != null) {
                cal.time = parsed
            }
        } catch (_: Exception) {
        }
        return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun shiftMonth(year: Int, monthZeroBased: Int, deltaMonths: Int): Pair<Int, Int> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun monthTitleIndonesian(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val raw = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("id-ID")).format(cal.time)
        return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("id-ID")) else it.toString() }
    }

    /**
     * Builds a Monday-first 7-column calendar grid for [year] and [monthZeroBased].
     * Leading/trailing slots outside the month are null.
     */
    fun buildMonthGridDates(year: Int, monthZeroBased: Int): List<CalendarDayMeta?> {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        // Monday = 0, Tuesday = 1, ..., Saturday = 5, Sunday = 6
        val leadingEmptyCount = (firstDayOfWeek - Calendar.MONDAY + 7) % 7
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val result = mutableListOf<CalendarDayMeta?>()
        repeat(leadingEmptyCount) { result.add(null) }

        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            result.add(
                CalendarDayMeta(
                    isoDate = isoFormat.format(cal.time),
                    dayOfMonth = day,
                    dayName = indonesianDayName(cal.get(Calendar.DAY_OF_WEEK))
                )
            )
        }

        while (result.size % 7 != 0) {
            result.add(null)
        }
        return result
    }

    /**
     * Returns 7 consecutive days (Monday..Sunday) for the week offset relative to [anchorIsoDate] (or today).
     */
    fun weekDatesFromOffset(weekOffset: Int, anchorIsoDate: String? = null): List<CalendarDayMeta> {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        if (!anchorIsoDate.isNullOrBlank()) {
            try {
                val parsed = isoFormat.apply { isLenient = false }.parse(anchorIsoDate.trim())
                if (parsed != null) cal.time = parsed
            } catch (_: Exception) {
            }
        }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        val deltaFromMonday = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
        cal.add(Calendar.DAY_OF_YEAR, -deltaFromMonday + (weekOffset * 7))

        val list = mutableListOf<CalendarDayMeta>()
        for (i in 0..6) {
            list.add(
                CalendarDayMeta(
                    isoDate = isoFormat.format(cal.time),
                    dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
                    dayName = indonesianDayName(cal.get(Calendar.DAY_OF_WEEK))
                )
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return list
    }

    /**
     * Returns all calendar dates (day 1..daysInMonth) for [year] and [monthZeroBased] in chronological order.
     */
    fun monthDates(year: Int, monthZeroBased: Int): List<CalendarDayMeta> =
        buildMonthGridDates(year, monthZeroBased).filterNotNull()

    /**
     * Resolves effective schedule rows across a list of [dates] (Daily = 1 day, Weekly = 7 days, Monthly = full month)
     * and stamps each entry with its resolved dateString and effective lessonHour for clean Excel export.
     */
    fun buildScheduleExportEntriesForDates(
        dates: List<CalendarDayMeta>,
        labFilter: String,
        schoolHours: SchoolOperationalHours,
        allBookings: List<LabBooking>,
        includeKbm: Boolean = true,
        includeActivity: Boolean = true,
        kbmExclusions: List<KbmExclusion> = emptyList(),
        excludeReplacedKbm: Boolean = false,
        excludeTanpaKbm: Boolean = true,
        operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
    ): List<LabBooking> {
        if (dates.isEmpty()) return emptyList()
        val results = mutableListOf<LabBooking>()
        dates.forEach { dayMeta ->
            val resolved = resolveEffectiveDaySchedule(
                isoDate = dayMeta.isoDate,
                dayName = dayMeta.dayName,
                labFilter = labFilter,
                schoolHours = schoolHours,
                allBookings = allBookings,
                kbmExclusions = kbmExclusions,
                operationalPolicy = operationalPolicy
            )
            val dayEntries = mutableListOf<Pair<Int, LabBooking>>()
            if (includeActivity) {
                resolved.specialActivities.forEach { act ->
                    val startMin = extractBookingWindowOnDate(act, dayMeta.isoDate, schoolHours)?.startMinutes ?: 0
                    dayEntries.add(
                        startMin to act.copy(
                            dateString = act.dateString.ifBlank { dayMeta.isoDate },
                            dayOfWeek = act.dayOfWeek.ifBlank { dayMeta.dayName }
                        )
                    )
                }
            }
            if (includeKbm) {
                resolved.effectiveKbmEntries.forEach { entry ->
                    val calDay = SchoolCalendarResolver.resolveDay(
                        isoDate = dayMeta.isoDate,
                        policy = operationalPolicy,
                        kbmExclusions = kbmExclusions,
                        labId = entry.masterBooking.labId,
                        majorId = entry.masterBooking.majorId,
                        majorCode = entry.masterBooking.majorCode
                    )
                    val isSuppressed = excludeTanpaKbm && calDay.suppressesRegularKbm
                    if (isSuppressed || (excludeReplacedKbm && entry.isCompletelyReplaced)) {
                        return@forEach
                    }
                    val effectiveLessonHour = when {
                        entry.isCompletelyReplaced -> "Digantikan (${entry.adjustmentReason})"
                        entry.wasAdjusted -> entry.effectiveSegments.joinToString(", ") { "${it.format()} WIB" }
                        else -> entry.masterBooking.lessonHour
                    }
                    dayEntries.add(
                        (entry.originalWindow?.startMinutes ?: 0) to entry.masterBooking.copy(
                            dateString = dayMeta.isoDate,
                            dayOfWeek = entry.masterBooking.dayOfWeek.ifBlank { dayMeta.dayName },
                            lessonHour = effectiveLessonHour,
                            isRecurringKBM = true,
                            bookingType = "KBM_TETAP"
                        )
                    )
                }
            }
            dayEntries.sortedBy { it.first }.forEach { results.add(it.second) }
        }
        return results
    }
}

data class CalendarDayMeta(
    val isoDate: String,
    val dayOfMonth: Int,
    val dayName: String
)
