package com.example.util

import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.LabBooking
import com.example.data.repository.governance.SchoolOperationalHours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleTimeUtilsTest {

    private val defaultSchoolHours = SchoolOperationalHours(
        startTime = "07:00",
        endTime = "16:00",
        workDays = ScheduleTimeUtils.WORK_DAYS
    )

    @Test
    fun partialActivityOverride_subtractsWindowFromFixedKbm() {
        val fixedKbm = LabBooking(
            id = "kbm1",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Senin",
            lessonHour = "07:00 - 16:00",
            subjectName = "ASJ",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )
        val specialActivity = LabBooking(
            id = "act1",
            labId = "TKJ1",
            bookingType = "REGULAR",
            dayOfWeek = "Senin",
            dateString = "2026-04-20",
            lessonHour = "07:00 - 10:00",
            purpose = "Kegiatan A",
            overrideKbm = true,
            transitionMinutes = 0,
            status = BookingStatus.APPROVED.code
        )

        val resolution = ScheduleTimeUtils.resolveEffectiveDaySchedule(
            isoDate = "2026-04-20",
            dayName = "Senin",
            labFilter = "TKJ1",
            schoolHours = defaultSchoolHours,
            allBookings = listOf(fixedKbm, specialActivity)
        )

        assertEquals(1, resolution.specialActivities.size)
        assertEquals(1, resolution.effectiveKbmEntries.size)
        val entry = resolution.effectiveKbmEntries.first()
        assertFalse(entry.isCompletelyReplaced)
        assertTrue(entry.wasAdjusted)
        assertEquals(listOf(TimeWindow(10 * 60, 16 * 60)), entry.effectiveSegments)
    }

    @Test
    fun partialActivityOverride_withTransitionBuffer_startsKbmAt1100() {
        val fixedKbm = LabBooking(
            id = "kbm1",
            labId = "TKJ1",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Senin",
            lessonHour = "07:00 - 16:00",
            subjectName = "ASJ",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )
        val specialActivity = LabBooking(
            id = "act1",
            labId = "TKJ1",
            bookingType = "REGULAR",
            dayOfWeek = "Senin",
            dateString = "2026-04-20",
            lessonHour = "07:00 - 10:00",
            purpose = "Kegiatan A",
            overrideKbm = true,
            transitionMinutes = 60,
            status = BookingStatus.APPROVED.code
        )

        val resolution = ScheduleTimeUtils.resolveEffectiveDaySchedule(
            isoDate = "2026-04-20",
            dayName = "Senin",
            labFilter = "TKJ1",
            schoolHours = defaultSchoolHours,
            allBookings = listOf(fixedKbm, specialActivity)
        )

        val entry = resolution.effectiveKbmEntries.first()
        assertEquals(listOf(TimeWindow(11 * 60, 16 * 60)), entry.effectiveSegments)
    }

    @Test
    fun fullDayOverride_allLabs_replacesFixedKbmCompletely() {
        val fixedKbm = LabBooking(
            id = "kbm1",
            labId = "TKJ2",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Selasa",
            lessonHour = "07:00 - 15:00",
            subjectName = "TLJ",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )
        val fullDayEvent = LabBooking(
            id = "event1",
            labId = "ALL",
            applyToAllLabs = true,
            bookingType = "REGULAR",
            dayOfWeek = "Selasa",
            dateString = "2026-04-21",
            purpose = "Ujian Kompetensi Keahlian",
            isFullDay = true,
            overrideKbm = true,
            status = BookingStatus.APPROVED.code
        )

        val resolution = ScheduleTimeUtils.resolveEffectiveDaySchedule(
            isoDate = "2026-04-21",
            dayName = "Selasa",
            labFilter = "TKJ2",
            schoolHours = defaultSchoolHours,
            allBookings = listOf(fixedKbm, fullDayEvent)
        )

        assertEquals(1, resolution.specialActivities.size)
        val entry = resolution.effectiveKbmEntries.first()
        assertTrue(entry.isCompletelyReplaced)
        assertTrue(entry.effectiveSegments.isEmpty())
    }

    @Test
    fun operationalHoursChange_clampsFixedKbmEnd() {
        val fixedKbm = LabBooking(
            id = "kbm1",
            labId = "TKJ1",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Rabu",
            lessonHour = "07:00 - 16:00",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )
        val shortenedHours = SchoolOperationalHours(
            startTime = "07:30",
            endTime = "14:00",
            workDays = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat")
        )

        val resolution = ScheduleTimeUtils.resolveEffectiveDaySchedule(
            isoDate = "2026-04-22",
            dayName = "Rabu",
            labFilter = "TKJ1",
            schoolHours = shortenedHours,
            allBookings = listOf(fixedKbm)
        )

        val entry = resolution.effectiveKbmEntries.first()
        assertTrue(entry.wasAdjusted)
        assertEquals(listOf(TimeWindow(7 * 60 + 30, 14 * 60)), entry.effectiveSegments)
    }

    @Test
    fun buildMonthGridDates_november2026StartsSundayWithSixLeadingNulls() {
        // November 1, 2026 is a Sunday -> Monday-first grid has 6 leading nulls + 30 days = 36 -> padded to 42 (6 rows)
        val grid = ScheduleTimeUtils.buildMonthGridDates(2026, java.util.Calendar.NOVEMBER)
        assertEquals(42, grid.size)
        assertTrue(grid.take(6).all { it == null })
        assertEquals("2026-11-01", grid[6]?.isoDate)
        assertEquals("Minggu", grid[6]?.dayName)
        assertEquals("2026-11-30", grid[35]?.isoDate)
        assertEquals("Senin", grid[35]?.dayName)
        assertTrue(grid.drop(36).all { it == null })
    }

    @Test
    fun shiftMonth_handlesYearBoundariesCorrectly() {
        val next = ScheduleTimeUtils.shiftMonth(2026, java.util.Calendar.DECEMBER, 1)
        assertEquals(2027 to java.util.Calendar.JANUARY, next)

        val prev = ScheduleTimeUtils.shiftMonth(2026, java.util.Calendar.JANUARY, -1)
        assertEquals(2025 to java.util.Calendar.DECEMBER, prev)
    }

    @Test
    fun weekDatesFromOffset_returnsMondayThroughSunday() {
        // Anchor: Wednesday 2026-11-11 -> week starts Monday 2026-11-09, ends Sunday 2026-11-15
        val week0 = ScheduleTimeUtils.weekDatesFromOffset(0, "2026-11-11")
        assertEquals(7, week0.size)
        assertEquals("2026-11-09", week0.first().isoDate)
        assertEquals("Senin", week0.first().dayName)
        assertEquals("2026-11-15", week0.last().isoDate)
        assertEquals("Minggu", week0.last().dayName)

        val weekNext = ScheduleTimeUtils.weekDatesFromOffset(1, "2026-11-11")
        assertEquals("2026-11-16", weekNext.first().isoDate)
        assertEquals("2026-11-22", weekNext.last().isoDate)
    }

    @Test
    fun monthDates_returnsAll30DaysForNovember2026InOrder() {
        val novDays = ScheduleTimeUtils.monthDates(2026, java.util.Calendar.NOVEMBER)
        assertEquals(30, novDays.size)
        assertEquals("2026-11-01", novDays.first().isoDate)
        assertEquals("2026-11-30", novDays.last().isoDate)
    }

    @Test
    fun buildScheduleExportEntriesForDates_monthlyExportsEntireMonthNotSingleDay() {
        val kbmMonday = LabBooking(
            id = "kbm-mon",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Senin",
            lessonHour = "07:30 - 10:00",
            subjectName = "ASJ",
            teacherName = "Guru A",
            isRecurringKBM = false, // simulate legacy record where only bookingType was KBM_TETAP
            status = BookingStatus.APPROVED.code
        )
        val specialActivity = LabBooking(
            id = "act-1",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            bookingType = "REGULAR",
            dayOfWeek = "Rabu",
            dateString = "2026-11-18",
            lessonHour = "13:00 - 15:00",
            purpose = "Pelatihan Mikrotik",
            isRecurringKBM = false,
            status = BookingStatus.APPROVED.code
        )

        val novDays = ScheduleTimeUtils.monthDates(2026, java.util.Calendar.NOVEMBER)
        val exported = ScheduleTimeUtils.buildScheduleExportEntriesForDates(
            dates = novDays,
            labFilter = "TKJ1",
            schoolHours = defaultSchoolHours,
            allBookings = listOf(kbmMonday, specialActivity)
        )

        // November 2026 has 5 Mondays (Nov 2, 9, 16, 23, 30) + 1 special activity on Nov 18 = 6 entries
        assertEquals(6, exported.size)
        val kbmExports = exported.filter { it.isKbmSchedule() }
        assertEquals(5, kbmExports.size)
        assertEquals(
            listOf("2026-11-02", "2026-11-09", "2026-11-16", "2026-11-23", "2026-11-30"),
            kbmExports.map { it.dateString }
        )
        assertTrue(kbmExports.all { it.isRecurringKBM && it.bookingType == "KBM_TETAP" })

        val actExports = exported.filter { !it.isKbmSchedule() }
        assertEquals(1, actExports.size)
        assertEquals("2026-11-18", actExports.first().dateString)
    }

    @Test
    fun labBooking_isKbmSchedule_recognizesFlagOrBookingType() {
        assertTrue(LabBooking(isRecurringKBM = true, bookingType = "REGULAR").isKbmSchedule())
        assertTrue(LabBooking(isRecurringKBM = false, bookingType = "KBM_TETAP").isKbmSchedule())
        assertFalse(LabBooking(isRecurringKBM = false, bookingType = "REGULAR").isKbmSchedule())
    }
}
