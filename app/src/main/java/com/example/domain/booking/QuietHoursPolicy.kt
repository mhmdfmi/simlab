package com.example.domain.booking

import com.example.data.repository.governance.LabHoliday
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.notification.ReminderPreferences
import com.example.domain.shared.SchoolCalendarResolver
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure domain evaluator for Notification Quiet Hours, Sunday/Holiday silencing,
 * and critical security alert bypass rules.
 */
object QuietHoursPolicy {

    const val MINUTES_PER_DAY = 24 * 60

    fun clampMinutes(minutes: Int): Int {
        return minutes.coerceIn(0, MINUTES_PER_DAY - 1)
    }

    fun formatMinutes(minutes: Int): String {
        val m = clampMinutes(minutes)
        return String.format(Locale.US, "%02d:%02d", m / 60, m % 60)
    }

    fun isWithinQuietTimeRange(
        nowMinutes: Int,
        startMinutes: Int,
        endMinutes: Int
    ): Boolean {
        val now = clampMinutes(nowMinutes)
        val start = clampMinutes(startMinutes)
        val end = clampMinutes(endMinutes)
        if (start == end) return false
        return if (start < end) {
            now in start until end
        } else {
            // Overnight window, e.g. 21:00 (1260) -> 06:00 (360)
            now >= start || now < end
        }
    }

    fun isHolidayOrSunday(
        nowMillis: Long,
        holidays: List<LabHoliday>,
        timeZoneId: String = "Asia/Jakarta",
        operationalPolicy: SystemOperationalPolicy? = null
    ): Boolean {
        val tz = runCatching { TimeZone.getTimeZone(timeZoneId) }.getOrElse { TimeZone.getDefault() }
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            return true
        }
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = tz
        }.format(Date(nowMillis))
        if (operationalPolicy != null) {
            return SchoolCalendarResolver.isFullHolidayForQuietHours(todayIso, operationalPolicy)
        }
        if (holidays.isEmpty()) return false
        return holidays.any { it.dateIso.trim() == todayIso }
    }

    fun shouldSuppressNotification(
        preferences: ReminderPreferences,
        holidays: List<LabHoliday> = emptyList(),
        isCriticalSecurityAlert: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
        timeZoneId: String = "Asia/Jakarta",
        operationalPolicy: SystemOperationalPolicy? = null
    ): Boolean {
        if (isCriticalSecurityAlert && preferences.bypassQuietForSecurityAlerts) {
            return false
        }
        val tz = runCatching { TimeZone.getTimeZone(timeZoneId) }.getOrElse { TimeZone.getDefault() }
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val inDailyQuiet = preferences.quietHoursEnabled && isWithinQuietTimeRange(
            nowMinutes = nowMinutes,
            startMinutes = preferences.quietStartMinutes,
            endMinutes = preferences.quietEndMinutes
        )
        val inHolidayQuiet = preferences.quietOnWeekendsAndHolidays && isHolidayOrSunday(
            nowMillis = nowMillis,
            holidays = holidays,
            timeZoneId = timeZoneId,
            operationalPolicy = operationalPolicy
        )
        return inDailyQuiet || inHolidayQuiet
    }
}
