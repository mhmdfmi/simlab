package com.example.domain.shared

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Pure academic semester calendar aligned with SMK Muhammadiyah 2 Cileungsi /
 * West Java private vocational school rhythm:
 * - Ganjil (Odd): 15 Jul – 31 Dec -> academicYear = Y/(Y+1)
 * - Genap (Even): 1 Jan – 30 Jun -> academicYear = (Y-1)/Y
 * - Transition window (1 Jul – 14 Jul): remains Genap of (Y-1)/Y until 15 Jul.
 */
object AcademicSemesterCalendar {

    const val MODE_AUTO = "AUTO"
    const val MODE_MANUAL = "MANUAL"
    const val SEMESTER_GANJIL = "Ganjil"
    const val SEMESTER_GENAP = "Genap"

    const val GANJIL_START_MONTH = 7
    const val GANJIL_START_DAY = 15

    data class ResolvedSemester(
        val semester: String,
        val academicYear: String,
        val startIso: String,
        val endIso: String,
        val nextTransitionIso: String,
        val nextSemester: String,
        val nextAcademicYear: String
    ) {
        fun formattedPeriod(isEnglish: Boolean = false): String {
            val semLabel = if (isEnglish) {
                if (semester == SEMESTER_GENAP) "Even Semester" else "Odd Semester"
            } else {
                "Semester $semester"
            }
            return "$semLabel $academicYear"
        }
    }

    fun normalizeMode(rawMode: String?): String =
        if (rawMode?.trim()?.equals(MODE_MANUAL, ignoreCase = true) == true) MODE_MANUAL else MODE_AUTO

    fun resolveForDate(year: Int, month1Based: Int, dayOfMonth: Int): ResolvedSemester {
        val isGanjil = month1Based > GANJIL_START_MONTH ||
            (month1Based == GANJIL_START_MONTH && dayOfMonth >= GANJIL_START_DAY)

        return if (isGanjil) {
            ResolvedSemester(
                semester = SEMESTER_GANJIL,
                academicYear = "$year/${year + 1}",
                startIso = String.format(Locale.US, "%04d-07-15", year),
                endIso = String.format(Locale.US, "%04d-12-31", year),
                nextTransitionIso = String.format(Locale.US, "%04d-01-01", year + 1),
                nextSemester = SEMESTER_GENAP,
                nextAcademicYear = "$year/${year + 1}"
            )
        } else {
            ResolvedSemester(
                semester = SEMESTER_GENAP,
                academicYear = "${year - 1}/$year",
                startIso = String.format(Locale.US, "%04d-01-01", year),
                endIso = String.format(Locale.US, "%04d-06-30", year),
                nextTransitionIso = String.format(Locale.US, "%04d-07-15", year),
                nextSemester = SEMESTER_GANJIL,
                nextAcademicYear = "$year/${year + 1}"
            )
        }
    }

    fun resolveNow(
        nowMs: Long = System.currentTimeMillis(),
        timeZoneId: String = "Asia/Jakarta"
    ): ResolvedSemester {
        val tz = runCatching { TimeZone.getTimeZone(timeZoneId) }.getOrElse { TimeZone.getTimeZone("Asia/Jakarta") }
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        return resolveForDate(
            year = cal.get(Calendar.YEAR),
            month1Based = cal.get(Calendar.MONTH) + 1,
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun resolveEffective(
        semesterMode: String,
        manualAcademicYear: String,
        manualSemester: String,
        nowMs: Long = System.currentTimeMillis(),
        timeZoneId: String = "Asia/Jakarta"
    ): ResolvedSemester {
        val auto = resolveNow(nowMs = nowMs, timeZoneId = timeZoneId)
        if (normalizeMode(semesterMode) == MODE_AUTO) {
            return auto
        }
        val cleanSemester = if (manualSemester.trim().equals(SEMESTER_GENAP, ignoreCase = true)) {
            SEMESTER_GENAP
        } else {
            SEMESTER_GANJIL
        }
        val cleanYear = manualAcademicYear.trim().ifBlank { auto.academicYear }
        val years = cleanYear.split("/").mapNotNull { it.trim().toIntOrNull() }
        val startYear = years.getOrNull(0)
        val endYear = years.getOrNull(1) ?: startYear?.plus(1)
        val startIso = when {
            cleanSemester == SEMESTER_GANJIL && startYear != null -> String.format(Locale.US, "%04d-07-15", startYear)
            cleanSemester == SEMESTER_GENAP && endYear != null -> String.format(Locale.US, "%04d-01-01", endYear)
            else -> auto.startIso
        }
        val endIso = when {
            cleanSemester == SEMESTER_GANJIL && startYear != null -> String.format(Locale.US, "%04d-12-31", startYear)
            cleanSemester == SEMESTER_GENAP && endYear != null -> String.format(Locale.US, "%04d-06-30", endYear)
            else -> auto.endIso
        }
        return auto.copy(
            semester = cleanSemester,
            academicYear = cleanYear,
            startIso = startIso,
            endIso = endIso
        )
    }

    fun formatIsoDateIndonesian(isoDate: String, isEnglish: Boolean = false): String {
        val parts = isoDate.trim().split("-")
        if (parts.size != 3) return isoDate
        val year = parts[0].toIntOrNull() ?: return isoDate
        val month = parts[1].toIntOrNull() ?: return isoDate
        val day = parts[2].toIntOrNull() ?: return isoDate
        val monthsId = listOf(
            "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
            "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
        )
        val monthsEn = listOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        if (month !in 1..12) return isoDate
        val monthLabel = if (isEnglish) monthsEn[month - 1] else monthsId[month - 1]
        return "$day $monthLabel $year"
    }
}
