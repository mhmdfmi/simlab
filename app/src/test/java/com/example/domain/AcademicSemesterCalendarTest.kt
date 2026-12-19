package com.example.domain

import com.example.domain.shared.AcademicSemesterCalendar
import org.junit.Assert.assertEquals
import org.junit.Test

class AcademicSemesterCalendarTest {

    @Test
    fun `resolveForDate aligns with SMK Muhammadiyah 2 Cileungsi semester boundaries`() {
        val dec31 = AcademicSemesterCalendar.resolveForDate(2026, 12, 31)
        assertEquals("Ganjil", dec31.semester)
        assertEquals("2026/2027", dec31.academicYear)
        assertEquals("2026-07-15", dec31.startIso)
        assertEquals("2026-12-31", dec31.endIso)
        assertEquals("2027-01-01", dec31.nextTransitionIso)

        val jan1 = AcademicSemesterCalendar.resolveForDate(2027, 1, 1)
        assertEquals("Genap", jan1.semester)
        assertEquals("2026/2027", jan1.academicYear)
        assertEquals("2027-01-01", jan1.startIso)
        assertEquals("2027-06-30", jan1.endIso)
        assertEquals("2027-07-15", jan1.nextTransitionIso)

        val jun30 = AcademicSemesterCalendar.resolveForDate(2027, 6, 30)
        assertEquals("Genap", jun30.semester)
        assertEquals("2026/2027", jun30.academicYear)

        // Transition window (1 Jul - 14 Jul) stays Genap until 15 Jul.
        val jul1 = AcademicSemesterCalendar.resolveForDate(2027, 7, 1)
        assertEquals("Genap", jul1.semester)
        assertEquals("2026/2027", jul1.academicYear)

        val jul14 = AcademicSemesterCalendar.resolveForDate(2027, 7, 14)
        assertEquals("Genap", jul14.semester)
        assertEquals("2026/2027", jul14.academicYear)

        val jul15 = AcademicSemesterCalendar.resolveForDate(2027, 7, 15)
        assertEquals("Ganjil", jul15.semester)
        assertEquals("2027/2028", jul15.academicYear)
        assertEquals("2027-07-15", jul15.startIso)
        assertEquals("2027-12-31", jul15.endIso)
    }

    @Test
    fun `resolveEffective respects MANUAL override and falls back to AUTO`() {
        val manual = AcademicSemesterCalendar.resolveEffective(
            semesterMode = AcademicSemesterCalendar.MODE_MANUAL,
            manualAcademicYear = "2025/2026",
            manualSemester = "Genap",
            nowMs = 1_767_225_600_000L // 2026-01-01 UTC
        )
        assertEquals("Genap", manual.semester)
        assertEquals("2025/2026", manual.academicYear)
        assertEquals("2026-01-01", manual.startIso)
        assertEquals("2026-06-30", manual.endIso)

        val auto = AcademicSemesterCalendar.resolveEffective(
            semesterMode = "UNKNOWN",
            manualAcademicYear = "2020/2021",
            manualSemester = "Ganjil",
            nowMs = 1_767_225_600_000L, // 2026-01-01 07:00 WIB
            timeZoneId = "Asia/Jakarta"
        )
        assertEquals("Genap", auto.semester)
        assertEquals("2025/2026", auto.academicYear)
    }

    @Test
    fun `formatIsoDateIndonesian formats ID and EN month abbreviations`() {
        assertEquals("15 Jul 2026", AcademicSemesterCalendar.formatIsoDateIndonesian("2026-07-15", false))
        assertEquals("31 Des 2026", AcademicSemesterCalendar.formatIsoDateIndonesian("2026-12-31", false))
        assertEquals("31 Dec 2026", AcademicSemesterCalendar.formatIsoDateIndonesian("2026-12-31", true))
    }
}
