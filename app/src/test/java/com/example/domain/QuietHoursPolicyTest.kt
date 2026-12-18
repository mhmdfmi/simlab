package com.example.domain

import com.example.data.repository.governance.LabHoliday
import com.example.data.repository.notification.ReminderPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import com.example.domain.booking.QuietHoursPolicy

class QuietHoursPolicyTest {

    @Test
    fun `formatMinutes formats hours and minutes cleanly`() {
        assertEquals("00:00", QuietHoursPolicy.formatMinutes(-15))
        assertEquals("06:30", QuietHoursPolicy.formatMinutes(6 * 60 + 30))
        assertEquals("21:00", QuietHoursPolicy.formatMinutes(21 * 60))
        assertEquals("23:59", QuietHoursPolicy.formatMinutes(25 * 60))
    }

    @Test
    fun `isWithinQuietTimeRange handles daytime and overnight windows`() {
        // Daytime window 08:00 - 12:00
        assertFalse(QuietHoursPolicy.isWithinQuietTimeRange(7 * 60 + 59, 8 * 60, 12 * 60))
        assertTrue(QuietHoursPolicy.isWithinQuietTimeRange(8 * 60, 8 * 60, 12 * 60))
        assertTrue(QuietHoursPolicy.isWithinQuietTimeRange(10 * 60, 8 * 60, 12 * 60))
        assertFalse(QuietHoursPolicy.isWithinQuietTimeRange(12 * 60, 8 * 60, 12 * 60))

        // Overnight window 21:00 - 06:00
        val start = 21 * 60
        val end = 6 * 60
        assertFalse(QuietHoursPolicy.isWithinQuietTimeRange(20 * 60 + 59, start, end))
        assertTrue(QuietHoursPolicy.isWithinQuietTimeRange(21 * 60, start, end))
        assertTrue(QuietHoursPolicy.isWithinQuietTimeRange(23 * 60 + 45, start, end))
        assertTrue(QuietHoursPolicy.isWithinQuietTimeRange(2 * 60 + 15, start, end))
        assertTrue(QuietHoursPolicy.isWithinQuietTimeRange(5 * 60 + 59, start, end))
        assertFalse(QuietHoursPolicy.isWithinQuietTimeRange(6 * 60, start, end))
        assertFalse(QuietHoursPolicy.isWithinQuietTimeRange(14 * 60, start, end))

        // Zero-length range never matches
        assertFalse(QuietHoursPolicy.isWithinQuietTimeRange(12 * 60, 12 * 60, 12 * 60))
    }

    @Test
    fun `isHolidayOrSunday detects Sunday and configured LabHoliday`() {
        val tz = TimeZone.getTimeZone("Asia/Jakarta")
        // Sunday: 2026-04-05 10:00 WIB
        val sundayCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.APRIL, 5, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertTrue(QuietHoursPolicy.isHolidayOrSunday(sundayCal.timeInMillis, emptyList(), "Asia/Jakarta"))

        // Monday: 2026-04-06 10:00 WIB (not a holiday unless listed)
        val mondayCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.APRIL, 6, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertFalse(QuietHoursPolicy.isHolidayOrSunday(mondayCal.timeInMillis, emptyList(), "Asia/Jakarta"))

        val holidayList = listOf(LabHoliday(dateIso = "2026-04-06", label = "Libur Ujian Sekolah"))
        assertTrue(QuietHoursPolicy.isHolidayOrSunday(mondayCal.timeInMillis, holidayList, "Asia/Jakarta"))
    }

    @Test
    fun `shouldSuppressNotification respects quiet hours, holidays, and security bypass`() {
        val tz = TimeZone.getTimeZone("Asia/Jakarta")
        // Monday 2026-04-06 at 22:15 WIB
        val nightCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.APRIL, 6, 22, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // Monday 2026-04-06 at 10:30 WIB
        val dayCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.APRIL, 6, 10, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val prefs = ReminderPreferences(
            quietHoursEnabled = true,
            quietStartMinutes = 21 * 60,
            quietEndMinutes = 6 * 60,
            quietOnWeekendsAndHolidays = true,
            bypassQuietForSecurityAlerts = true
        )

        // Regular alert suppressed at 22:15
        assertTrue(
            QuietHoursPolicy.shouldSuppressNotification(
                preferences = prefs,
                holidays = emptyList(),
                isCriticalSecurityAlert = false,
                nowMillis = nightCal.timeInMillis,
                timeZoneId = "Asia/Jakarta"
            )
        )

        // Critical security alert bypasses quiet hours when enabled
        assertFalse(
            QuietHoursPolicy.shouldSuppressNotification(
                preferences = prefs,
                holidays = emptyList(),
                isCriticalSecurityAlert = true,
                nowMillis = nightCal.timeInMillis,
                timeZoneId = "Asia/Jakarta"
            )
        )

        // Critical security alert is suppressed if bypass is turned off
        assertTrue(
            QuietHoursPolicy.shouldSuppressNotification(
                preferences = prefs.copy(bypassQuietForSecurityAlerts = false),
                holidays = emptyList(),
                isCriticalSecurityAlert = true,
                nowMillis = nightCal.timeInMillis,
                timeZoneId = "Asia/Jakarta"
            )
        )

        // Daytime on a configured holiday suppresses regular alert
        val holidays = listOf(LabHoliday("2026-04-06", "Libur Semester"))
        assertTrue(
            QuietHoursPolicy.shouldSuppressNotification(
                preferences = prefs,
                holidays = holidays,
                isCriticalSecurityAlert = false,
                nowMillis = dayCal.timeInMillis,
                timeZoneId = "Asia/Jakarta"
            )
        )
    }
}
