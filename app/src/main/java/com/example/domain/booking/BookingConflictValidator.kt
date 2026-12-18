package com.example.domain.booking

import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.LabBooking
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.util.ScheduleTimeUtils
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Pure domain validator untuk aturan jadwal KBM tetap, peminjaman ruang, dan deteksi bentrok waktu.
 */
object BookingConflictValidator {

    fun validateBookingFields(booking: LabBooking) {
        val isRecurring = booking.isKbmSchedule()
        val startSec = booking.startTime?.seconds ?: 0L
        val endSec = booking.endTime?.seconds ?: 0L
        if (!isRecurring && startSec > 0 && endSec > 0) {
            require(endSec > startSec) { "Waktu selesai harus lebih besar daripada waktu mulai." }
        }
        if (isRecurring) {
            require(booking.dayOfWeek.isNotBlank()) { "Hari wajib diisi untuk jadwal KBM tetap." }
            require(booking.lessonHour.isNotBlank()) { "Jam pelajaran wajib diisi untuk jadwal KBM tetap." }
            val parsed = ScheduleTimeUtils.parseTimeRange(booking.lessonHour)
                ?: throw IllegalArgumentException("Format jam pelajaran harus 'HH:mm - HH:mm' (mis. 07:30 - 10:30).")
            require(parsed.endMinutes > parsed.startMinutes) { "Jam selesai KBM harus lebih besar dari jam mulai." }
        }
    }

    fun findConflict(
        candidate: LabBooking,
        existingBookings: List<LabBooking>,
        schoolHours: SchoolOperationalHours,
        excludeId: String? = null,
        onlyApproved: Boolean = false
    ): LabBooking? {
        val filtered = existingBookings.filter { item ->
            item.id != excludeId &&
                (if (onlyApproved) item.status == BookingStatus.APPROVED.code
                else item.status == BookingStatus.APPROVED.code || item.status == BookingStatus.PENDING.code) &&
                labsOverlap(candidate, item)
        }

        val candidateIsRecurring = candidate.isKbmSchedule()
        if (candidateIsRecurring) {
            return filtered.firstOrNull { item ->
                if (item.isKbmSchedule()) {
                    isRecurringPairOverlapping(candidate, item)
                } else {
                    false // Kegiatan harian khusus tetap diizinkan dan memangkas KBM pada tanggal terkait
                }
            }
        }

        val candidateOverridesKbm = candidate.overrideKbm || candidate.isFullDay
        val isoDate = resolveIsoDate(candidate)

        val datedConflict = filtered.firstOrNull { item ->
            !item.isKbmSchedule() && isDatedPairOverlapping(candidate, item, schoolHours)
        }
        if (datedConflict != null) return datedConflict

        if (!candidateOverridesKbm && isoDate.isNotBlank()) {
            val dayName = candidate.dayOfWeek.ifBlank { ScheduleTimeUtils.dayNameFromIsoDate(isoDate) }
            val dayResolution = ScheduleTimeUtils.resolveEffectiveDaySchedule(
                isoDate = isoDate,
                dayName = dayName,
                labFilter = candidate.labId,
                schoolHours = schoolHours,
                allBookings = filtered
            )
            val candWindow = ScheduleTimeUtils.extractBookingWindowOnDate(candidate, isoDate, schoolHours)
            for (kbmEntry in dayResolution.effectiveKbmEntries) {
                if (kbmEntry.isCompletelyReplaced) continue
                if (candWindow == null) return kbmEntry.masterBooking
                val overlapsSegment = kbmEntry.effectiveSegments.any { seg ->
                    candWindow.startMinutes < seg.endMinutes && candWindow.endMinutes > seg.startMinutes
                }
                if (overlapsSegment) return kbmEntry.masterBooking
            }
        }
        return null
    }

    fun labsOverlap(a: LabBooking, b: LabBooking): Boolean {
        val aIsAll = a.labId == "ALL" || a.applyToAllLabs
        val bIsAll = b.labId == "ALL" || b.applyToAllLabs
        if (aIsAll && bIsAll) {
            return a.majorId.isBlank() || b.majorId.isBlank() ||
                a.effectiveScopeType() == LabBooking.SCOPE_SHARED_GLOBAL ||
                b.effectiveScopeType() == LabBooking.SCOPE_SHARED_GLOBAL ||
                a.majorId == b.majorId
        }
        if (aIsAll) {
            return a.effectiveScopeType() == LabBooking.SCOPE_SHARED_GLOBAL ||
                a.majorId.isBlank() ||
                b.majorId.isBlank() ||
                a.majorId == b.majorId
        }
        if (bIsAll) {
            return b.effectiveScopeType() == LabBooking.SCOPE_SHARED_GLOBAL ||
                b.majorId.isBlank() ||
                a.majorId.isBlank() ||
                a.majorId == b.majorId
        }
        return a.labId.equals(b.labId, ignoreCase = true)
    }

    fun resolveIsoDate(booking: LabBooking): String {
        if (booking.dateString.isNotBlank()) return booking.dateString
        val ts = booking.startTime ?: return ""
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(ts.toDate())
    }

    private fun isRecurringPairOverlapping(a: LabBooking, b: LabBooking): Boolean {
        if (!a.dayOfWeek.equals(b.dayOfWeek, ignoreCase = true)) return false
        val aMin = ScheduleTimeUtils.parseTimeRange(a.lessonHour)
        val bMin = ScheduleTimeUtils.parseTimeRange(b.lessonHour)
        if (aMin != null && bMin != null) {
            return aMin.startMinutes < bMin.endMinutes && aMin.endMinutes > bMin.startMinutes
        }
        return a.lessonHour.equals(b.lessonHour, ignoreCase = true) || a.lessonHour.isBlank() || b.lessonHour.isBlank()
    }

    private fun isDatedPairOverlapping(
        a: LabBooking,
        b: LabBooking,
        schoolHours: SchoolOperationalHours
    ): Boolean {
        val aDate = resolveIsoDate(a)
        val bDate = resolveIsoDate(b)
        if (aDate.isNotBlank() && bDate.isNotBlank()) {
            if (aDate != bDate) return false
            if (a.isFullDay || b.isFullDay) return true
            val aWin = ScheduleTimeUtils.extractBookingWindowOnDate(a, aDate, schoolHours)
            val bWin = ScheduleTimeUtils.extractBookingWindowOnDate(b, bDate, schoolHours)
            if (aWin != null && bWin != null) {
                return aWin.startMinutes < bWin.endMinutes && aWin.endMinutes > bWin.startMinutes
            }
            return true
        }
        val aStart = a.startTime?.seconds ?: 0L
        val aEnd = a.endTime?.seconds ?: 0L
        val bStart = b.startTime?.seconds ?: 0L
        val bEnd = b.endTime?.seconds ?: 0L
        if (aStart > 0 && aEnd > 0 && bStart > 0 && bEnd > 0) {
            return aStart < bEnd && aEnd > bStart
        }
        return false
    }
}
