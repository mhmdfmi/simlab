package com.example.domain

import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.LoanStatus
import com.example.data.model.UserProfile
import com.example.data.repository.ReminderPreferences
import com.example.data.repository.SchoolOperationalHours
import com.example.util.ScheduleTimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class LoanDueAlert(
    val loan: EquipmentLoan,
    val isOverdue: Boolean,
    val hoursDelta: Long,
    val totalItemCount: Int,
    val dedupeKey: String
) {
    fun formattedUrgency(): String {
        return if (isOverdue) {
            val lateHours = (-hoursDelta).coerceAtLeast(1)
            if (lateHours >= 24) "Terlambat ${lateHours / 24} hari" else "Terlambat $lateHours jam"
        } else {
            val left = hoursDelta.coerceAtLeast(0)
            if (left == 0L) "Jatuh tempo < 1 jam lagi" else "Jatuh tempo dalam $left jam"
        }
    }
}

data class KbmUpcomingAlert(
    val booking: LabBooking,
    val segmentLabel: String,
    val minutesUntilStart: Int,
    val dedupeKey: String
) {
    fun formattedStartCountdown(): String = when {
        minutesUntilStart <= 0 -> "Sedang dimulai sekarang ($segmentLabel)"
        minutesUntilStart == 1 -> "Mulai 1 menit lagi ($segmentLabel)"
        else -> "Mulai $minutesUntilStart menit lagi ($segmentLabel)"
    }
}

data class ReminderSummary(
    val loanAlerts: List<LoanDueAlert> = emptyList(),
    val kbmAlerts: List<KbmUpcomingAlert> = emptyList()
) {
    val totalCount: Int get() = loanAlerts.size + kbmAlerts.size
    val overdueLoanCount: Int get() = loanAlerts.count { it.isOverdue }
    val hasAnyAlert: Boolean get() = totalCount > 0
}

/**
 * Pure domain evaluator for upcoming/overdue equipment loans and upcoming KBM schedules,
 * strictly enforcing multi-jurusan visibility scope.
 */
object LabReminderEvaluator {

    private val ACTIVE_LOAN_STATUSES = setOf(
        LoanStatus.BORROWED.code,
        LoanStatus.OVERDUE.code,
        LoanStatus.PARTIALLY_RETURNED.code
    )

    fun evaluate(
        user: UserProfile?,
        labs: List<Lab>,
        loans: List<EquipmentLoan>,
        bookings: List<LabBooking>,
        schoolHours: SchoolOperationalHours,
        preferences: ReminderPreferences,
        nowMillis: Long = System.currentTimeMillis()
    ): ReminderSummary {
        if (!preferences.remindersEnabled || user == null || user.banned) {
            return ReminderSummary()
        }

        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dayName = ScheduleTimeUtils.indonesianDayName(cal.get(Calendar.DAY_OF_WEEK))
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val scopedLoans = MultiMajorScopePolicy.filterScopedLoans(loans, user, labs)
        val scopedBookings = MultiMajorScopePolicy.filterScopedBookings(bookings, user, labs)

        val loanAlerts = if (preferences.loanReminderEnabled) {
            evaluateLoans(scopedLoans, todayIso, nowMillis)
        } else {
            emptyList()
        }

        val kbmAlerts = if (preferences.kbmReminderEnabled) {
            evaluateUpcomingKbm(
                scopedBookings = scopedBookings,
                todayIso = todayIso,
                dayName = dayName,
                nowMinutes = nowMinutes,
                leadMinutes = preferences.kbmLeadMinutes,
                schoolHours = schoolHours
            )
        } else {
            emptyList()
        }

        return ReminderSummary(
            loanAlerts = loanAlerts,
            kbmAlerts = kbmAlerts
        )
    }

    private fun evaluateLoans(
        scopedLoans: List<EquipmentLoan>,
        todayIso: String,
        nowMillis: Long
    ): List<LoanDueAlert> {
        val thresholdMs = TimeUnit.HOURS.toMillis(24)
        return scopedLoans
            .asSequence()
            .filter { it.status in ACTIVE_LOAN_STATUSES }
            .mapNotNull { loan ->
                val dueMs = loan.dueDate?.toDate()?.time
                val isExplicitOverdue = loan.status == LoanStatus.OVERDUE.code
                val diffMs = if (dueMs != null) dueMs - nowMillis else Long.MAX_VALUE
                val isOverdue = isExplicitOverdue || (dueMs != null && diffMs <= 0L)
                val isDueSoon = dueMs != null && diffMs in 1L..thresholdMs
                if (!isOverdue && !isDueSoon) return@mapNotNull null

                val hoursDelta = if (dueMs != null) {
                    if (diffMs >= 0) TimeUnit.MILLISECONDS.toHours(diffMs)
                    else -TimeUnit.MILLISECONDS.toHours(-diffMs).coerceAtLeast(1)
                } else {
                    -24L
                }
                val itemTotal = loan.items.sumOf { it.quantity.coerceAtLeast(0) }.coerceAtLeast(1)
                val key = "LOAN_${loan.id}_${todayIso}_${if (isOverdue) "OVERDUE" else "DUE"}"
                LoanDueAlert(
                    loan = loan,
                    isOverdue = isOverdue,
                    hoursDelta = hoursDelta,
                    totalItemCount = itemTotal,
                    dedupeKey = key
                )
            }
            .sortedWith(compareByDescending<LoanDueAlert> { it.isOverdue }.thenBy { it.hoursDelta })
            .toList()
    }

    private fun evaluateUpcomingKbm(
        scopedBookings: List<LabBooking>,
        todayIso: String,
        dayName: String,
        nowMinutes: Int,
        leadMinutes: Int,
        schoolHours: SchoolOperationalHours
    ): List<KbmUpcomingAlert> {
        val resolution = ScheduleTimeUtils.resolveEffectiveDaySchedule(
            isoDate = todayIso,
            dayName = dayName,
            labFilter = "ALL",
            schoolHours = schoolHours,
            allBookings = scopedBookings
        )
        val clampedLead = leadMinutes.coerceIn(5, 120)
        return resolution.effectiveKbmEntries
            .asSequence()
            .filter { !it.isCompletelyReplaced && it.effectiveSegments.isNotEmpty() }
            .mapNotNull { entry ->
                val nextSeg = entry.effectiveSegments.firstOrNull { seg ->
                    val diff = seg.startMinutes - nowMinutes
                    diff in 0..clampedLead
                } ?: return@mapNotNull null

                val diffMin = nextSeg.startMinutes - nowMinutes
                val key = "KBM_${entry.masterBooking.id}_${todayIso}_${nextSeg.startMinutes}"
                KbmUpcomingAlert(
                    booking = entry.masterBooking,
                    segmentLabel = nextSeg.format(),
                    minutesUntilStart = diffMin,
                    dedupeKey = key
                )
            }
            .sortedBy { it.minutesUntilStart }
            .toList()
    }

    fun nextTriggerDelayMillis(
        user: UserProfile?,
        labs: List<Lab>,
        loans: List<EquipmentLoan>,
        bookings: List<LabBooking>,
        schoolHours: SchoolOperationalHours,
        preferences: ReminderPreferences,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (!preferences.remindersEnabled || user == null || user.banned) return null

        val candidateDelays = mutableListOf<Long>()
        val scopedLoans = MultiMajorScopePolicy.filterScopedLoans(loans, user, labs)
        val scopedBookings = MultiMajorScopePolicy.filterScopedBookings(bookings, user, labs)

        if (preferences.loanReminderEnabled) {
            val leadWindowMs = TimeUnit.HOURS.toMillis(24)
            scopedLoans
                .asSequence()
                .filter { it.status in ACTIVE_LOAN_STATUSES }
                .forEach { loan ->
                    val dueMs = loan.dueDate?.toDate()?.time ?: return@forEach
                    val soonTriggerMs = dueMs - leadWindowMs
                    if (soonTriggerMs > nowMillis) {
                        candidateDelays.add(soonTriggerMs - nowMillis)
                    }
                    if (dueMs > nowMillis) {
                        candidateDelays.add(dueMs - nowMillis)
                    }
                }
        }

        if (preferences.kbmReminderEnabled) {
            val clampedLead = preferences.kbmLeadMinutes.coerceIn(5, 120)
            val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            for (dayOffset in 0..6) {
                val dayCal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val dayStartMs = dayCal.timeInMillis
                val dayIso = isoFormat.format(dayCal.time)
                val dayName = ScheduleTimeUtils.indonesianDayName(dayCal.get(Calendar.DAY_OF_WEEK))
                val resolution = ScheduleTimeUtils.resolveEffectiveDaySchedule(
                    isoDate = dayIso,
                    dayName = dayName,
                    labFilter = "ALL",
                    schoolHours = schoolHours,
                    allBookings = scopedBookings
                )
                resolution.effectiveKbmEntries
                    .asSequence()
                    .filter { !it.isCompletelyReplaced && it.effectiveSegments.isNotEmpty() }
                    .forEach { entry ->
                        entry.effectiveSegments.forEach { seg ->
                            val leadTriggerMs = dayStartMs + TimeUnit.MINUTES.toMillis((seg.startMinutes - clampedLead).toLong())
                            if (leadTriggerMs > nowMillis) {
                                candidateDelays.add(leadTriggerMs - nowMillis)
                            }
                            val startMs = dayStartMs + TimeUnit.MINUTES.toMillis(seg.startMinutes.toLong())
                            if (startMs > nowMillis && leadTriggerMs <= nowMillis) {
                                candidateDelays.add(startMs - nowMillis)
                            }
                        }
                    }
            }
        }

        return candidateDelays.minOrNull()
    }
}
