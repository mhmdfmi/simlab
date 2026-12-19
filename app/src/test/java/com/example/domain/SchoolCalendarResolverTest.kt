package com.example.domain

import com.example.data.model.booking.KbmExclusion
import com.example.data.repository.governance.LabHoliday
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.notification.ReminderPreferences
import com.example.domain.booking.QuietHoursPolicy
import com.example.domain.shared.CalendarDayOperationalMode
import com.example.domain.shared.CalendarOverrideEntry
import com.example.domain.shared.CalendarSyncConfig
import com.example.domain.shared.SchoolCalendarResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SchoolCalendarResolverTest {

    @Test
    fun `fixed national observances and Milad Muhammadiyah default to OPEN_WITH_NOTICE`() {
        val policy = SystemOperationalPolicy()

        val pancasila = SchoolCalendarResolver.resolveDay("2026-06-01", policy)
        assertEquals(CalendarDayOperationalMode.OPEN_WITH_NOTICE, pancasila.mode)
        assertFalse(pancasila.blocksOperations)
        assertFalse(pancasila.suppressesRegularKbm)
        assertTrue(pancasila.hasSpecialEvents)

        val hariGuru = SchoolCalendarResolver.resolveDay("2026-11-25", policy)
        assertEquals(CalendarDayOperationalMode.OPEN_WITH_NOTICE, hariGuru.mode)
        assertFalse(hariGuru.blocksOperations)

        val milad = SchoolCalendarResolver.resolveDay("2026-11-18", policy)
        assertEquals(CalendarDayOperationalMode.OPEN_WITH_NOTICE, milad.mode)
        assertFalse(milad.blocksOperations)
        assertTrue(milad.events.any { it.titleId.contains("Milad Muhammadiyah") })
    }

    @Test
    fun `national holidays and Muhammadiyah Eid default to FULL_HOLIDAY`() {
        val policy = SystemOperationalPolicy()

        listOf("2026-01-01", "2026-08-17", "2026-12-25", "2026-03-20", "2026-05-27", "2027-03-09", "2027-05-16").forEach { dateIso ->
            val day = SchoolCalendarResolver.resolveDay(dateIso, policy)
            assertEquals("Expected FULL_HOLIDAY for $dateIso", CalendarDayOperationalMode.FULL_HOLIDAY, day.mode)
            assertTrue("Expected blocksOperations for $dateIso", day.blocksOperations)
            assertTrue("Expected suppressesRegularKbm for $dateIso", day.suppressesRegularKbm)
        }
    }

    @Test
    fun `manual override switches holiday to OPEN_WITH_NOTICE and unsilences quiet hours`() {
        val tz = TimeZone.getTimeZone("Asia/Jakarta")
        val independenceDay = Calendar.getInstance(tz).apply {
            set(2026, Calendar.AUGUST, 17, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val prefs = ReminderPreferences(
            quietHoursEnabled = true,
            quietStartMinutes = 21 * 60,
            quietEndMinutes = 6 * 60,
            quietOnWeekendsAndHolidays = true
        )

        val defaultPolicy = SystemOperationalPolicy()
        assertTrue(
            QuietHoursPolicy.shouldSuppressNotification(
                preferences = prefs,
                holidays = emptyList(),
                isCriticalSecurityAlert = false,
                nowMillis = independenceDay.timeInMillis,
                timeZoneId = "Asia/Jakarta",
                operationalPolicy = defaultPolicy
            )
        )

        val overridePolicy = SystemOperationalPolicy(
            specialDayOverrides = listOf(
                CalendarOverrideEntry(
                    dateIso = "2026-08-17",
                    mode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
                    customLabel = "Upacara HUT RI & Piket Lab"
                )
            )
        )
        val resolved = SchoolCalendarResolver.resolveDay("2026-08-17", overridePolicy)
        assertEquals(CalendarDayOperationalMode.OPEN_WITH_NOTICE, resolved.mode)
        assertFalse(resolved.blocksOperations)
        assertFalse(resolved.suppressesRegularKbm)
        assertTrue(resolved.isOverridden)

        assertFalse(
            QuietHoursPolicy.shouldSuppressNotification(
                preferences = prefs,
                holidays = emptyList(),
                isCriticalSecurityAlert = false,
                nowMillis = independenceDay.timeInMillis,
                timeZoneId = "Asia/Jakarta",
                operationalPolicy = overridePolicy
            )
        )
    }

    @Test
    fun `manual override NO_KBM_OPEN suppresses KBM while keeping booking allowed`() {
        val policy = SystemOperationalPolicy(
            specialDayOverrides = listOf(
                CalendarOverrideEntry(
                    dateIso = "2026-06-01",
                    mode = CalendarDayOperationalMode.NO_KBM_OPEN,
                    customLabel = "Upacara Hari Lahir Pancasila"
                )
            )
        )
        val resolved = SchoolCalendarResolver.resolveDay("2026-06-01", policy)
        assertEquals(CalendarDayOperationalMode.NO_KBM_OPEN, resolved.mode)
        assertFalse(resolved.blocksOperations)
        assertTrue(resolved.suppressesRegularKbm)
        assertFalse(SchoolCalendarResolver.isFullHolidayForQuietHours("2026-06-01", policy))
    }

    @Test
    fun `legacy holidays apply when unoverridden and manual override takes precedence`() {
        val legacyOnly = SystemOperationalPolicy(
            holidays = listOf(LabHoliday("2026-04-06", "Libur Ujian"))
        )
        assertEquals(CalendarDayOperationalMode.FULL_HOLIDAY, SchoolCalendarResolver.resolveDay("2026-04-06", legacyOnly).mode)

        val withOverride = legacyOnly.copy(
            specialDayOverrides = listOf(
                CalendarOverrideEntry(
                    dateIso = "2026-04-06",
                    mode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
                    customLabel = "Tetap Buka Ujian"
                )
            )
        )
        assertEquals(CalendarDayOperationalMode.OPEN_WITH_NOTICE, SchoolCalendarResolver.resolveDay("2026-04-06", withOverride).mode)
    }

    @Test
    fun `disabling syncMuhammadiyahCalendar excludes Muhammadiyah-only events`() {
        val policy = SystemOperationalPolicy(
            calendarSyncConfig = CalendarSyncConfig(syncMuhammadiyahCalendar = false)
        )
        val milad = SchoolCalendarResolver.resolveDay("2026-11-18", policy)
        assertEquals(CalendarDayOperationalMode.NORMAL, milad.mode)
        assertFalse(milad.hasSpecialEvents)
    }

    @Test
    fun `active KBM exclusion yields NO_KBM_OPEN without blocking operations`() {
        val exclusion = KbmExclusion(
            id = "ex-1",
            title = "Classmeeting",
            startDateIso = "2026-06-10",
            endDateIso = "2026-06-12",
            scopeType = KbmExclusion.SCOPE_SCHOOL,
            isActive = true
        )
        val resolved = SchoolCalendarResolver.resolveDay(
            isoDate = "2026-06-11",
            policy = SystemOperationalPolicy(),
            kbmExclusions = listOf(exclusion),
            labId = "TKJ1"
        )
        assertEquals(CalendarDayOperationalMode.NO_KBM_OPEN, resolved.mode)
        assertFalse(resolved.blocksOperations)
        assertTrue(resolved.suppressesRegularKbm)
    }
}
