package com.example.domain.booking

import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.notification.ReminderPreferences
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.util.ScheduleTimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import com.example.domain.shared.MultiMajorScopePolicy

data class LoanDueAlert(
    val loan: EquipmentLoan,
    val isOverdue: Boolean,
    val hoursDelta: Long,
    val totalItemCount: Int,
    val dedupeKey: String
) {
    fun formattedUrgency(lang: AppLanguage = AppLanguage.INDONESIAN): String {
        return if (lang == AppLanguage.ENGLISH) {
            if (isOverdue) {
                val lateHours = (-hoursDelta).coerceAtLeast(1)
                if (lateHours >= 24) "Overdue by ${lateHours / 24} day(s)" else "Overdue by $lateHours hr(s)"
            } else {
                val left = hoursDelta.coerceAtLeast(0)
                if (left == 0L) "Due in < 1 hour" else "Due in $left hour(s)"
            }
        } else {
            if (isOverdue) {
                val lateHours = (-hoursDelta).coerceAtLeast(1)
                if (lateHours >= 24) "Terlambat ${lateHours / 24} hari" else "Terlambat $lateHours jam"
            } else {
                val left = hoursDelta.coerceAtLeast(0)
                if (left == 0L) "Jatuh tempo < 1 jam lagi" else "Jatuh tempo dalam $left jam"
            }
        }
    }
}

data class KbmUpcomingAlert(
    val booking: LabBooking,
    val segmentLabel: String,
    val minutesUntilStart: Int,
    val dedupeKey: String
) {
    fun formattedStartCountdown(lang: AppLanguage = AppLanguage.INDONESIAN): String =
        if (lang == AppLanguage.ENGLISH) {
            when {
                minutesUntilStart <= 0 -> "Starting now ($segmentLabel)"
                minutesUntilStart == 1 -> "Starts in 1 minute ($segmentLabel)"
                else -> "Starts in $minutesUntilStart minutes ($segmentLabel)"
            }
        } else {
            when {
                minutesUntilStart <= 0 -> "Sedang dimulai sekarang ($segmentLabel)"
                minutesUntilStart == 1 -> "Mulai 1 menit lagi ($segmentLabel)"
                else -> "Mulai $minutesUntilStart menit lagi ($segmentLabel)"
            }
        }
}

data class MaintenanceDueAlert(
    val task: MaintenanceTask,
    val isOverdue: Boolean,
    val daysDelta: Long,
    val dedupeKey: String
) {
    fun formattedUrgency(lang: AppLanguage = AppLanguage.INDONESIAN): String {
        return if (lang == AppLanguage.ENGLISH) {
            when {
                isOverdue -> {
                    val late = (-daysDelta).coerceAtLeast(1L)
                    "Overdue by $late day(s)"
                }
                daysDelta <= 0L -> "Scheduled for today"
                else -> "Scheduled in $daysDelta day(s)"
            }
        } else {
            when {
                isOverdue -> {
                    val late = (-daysDelta).coerceAtLeast(1L)
                    "Lewat jadwal $late hari"
                }
                daysDelta <= 0L -> "Jadwal perawatan hari ini"
                else -> "Jadwal perawatan $daysDelta hari lagi"
            }
        }
    }
}

data class ReminderSummary(
    val loanAlerts: List<LoanDueAlert> = emptyList(),
    val kbmAlerts: List<KbmUpcomingAlert> = emptyList(),
    val maintenanceAlerts: List<MaintenanceDueAlert> = emptyList()
) {
    val totalCount: Int get() = loanAlerts.size + kbmAlerts.size + maintenanceAlerts.size
    val overdueLoanCount: Int get() = loanAlerts.count { it.isOverdue }
    val overdueMaintenanceCount: Int get() = maintenanceAlerts.count { it.isOverdue }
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
        nowMillis: Long = System.currentTimeMillis(),
        maintenanceTasks: List<MaintenanceTask> = emptyList(),
        kbmExclusions: List<KbmExclusion> = emptyList(),
        operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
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
        val scopedMaintenance = MultiMajorScopePolicy.filterScopedMaintenanceTasks(maintenanceTasks, user, labs)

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
                schoolHours = schoolHours,
                kbmExclusions = kbmExclusions,
                operationalPolicy = operationalPolicy
            )
        } else {
            emptyList()
        }

        val maintenanceAlerts = if (preferences.maintenanceReminderEnabled) {
            evaluateMaintenance(scopedMaintenance, todayIso, nowMillis)
        } else {
            emptyList()
        }

        return ReminderSummary(
            loanAlerts = loanAlerts,
            kbmAlerts = kbmAlerts,
            maintenanceAlerts = maintenanceAlerts
        )
    }

    private fun evaluateMaintenance(
        scopedTasks: List<MaintenanceTask>,
        todayIso: String,
        nowMillis: Long
    ): List<MaintenanceDueAlert> {
        val thresholdMs = TimeUnit.DAYS.toMillis(3)
        return scopedTasks
            .asSequence()
            .filter {
                val eff = it.effectiveStatus(nowMillis)
                eff == MaintenanceStatus.SCHEDULED || eff == MaintenanceStatus.OVERDUE
            }
            .mapNotNull { task ->
                val schedMs = task.scheduledAtMs
                if (schedMs <= 0L) return@mapNotNull null
                val diffMs = schedMs - nowMillis
                val isOverdue = diffMs < 0L
                val isDueSoon = diffMs in 0L..thresholdMs
                if (!isOverdue && !isDueSoon) return@mapNotNull null

                val daysDelta = if (diffMs >= 0L) {
                    TimeUnit.MILLISECONDS.toDays(diffMs)
                } else {
                    -TimeUnit.MILLISECONDS.toDays(-diffMs).coerceAtLeast(1L)
                }
                val key = "MAINT_${task.id}_${todayIso}_${if (isOverdue) "OVERDUE" else "DUE"}"
                MaintenanceDueAlert(
                    task = task,
                    isOverdue = isOverdue,
                    daysDelta = daysDelta,
                    dedupeKey = key
                )
            }
            .sortedWith(compareByDescending<MaintenanceDueAlert> { it.isOverdue }.thenBy { it.daysDelta })
            .toList()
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
        schoolHours: SchoolOperationalHours,
        kbmExclusions: List<KbmExclusion> = emptyList(),
        operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
    ): List<KbmUpcomingAlert> {
        val resolution = ScheduleTimeUtils.resolveEffectiveDaySchedule(
            isoDate = todayIso,
            dayName = dayName,
            labFilter = "ALL",
            schoolHours = schoolHours,
            allBookings = scopedBookings,
            kbmExclusions = kbmExclusions,
            operationalPolicy = operationalPolicy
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
        nowMillis: Long = System.currentTimeMillis(),
        maintenanceTasks: List<MaintenanceTask> = emptyList(),
        kbmExclusions: List<KbmExclusion> = emptyList(),
        operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
    ): Long? {
        if (!preferences.remindersEnabled || user == null || user.banned) return null

        val candidateDelays = mutableListOf<Long>()
        val scopedLoans = MultiMajorScopePolicy.filterScopedLoans(loans, user, labs)
        val scopedBookings = MultiMajorScopePolicy.filterScopedBookings(bookings, user, labs)
        val scopedMaintenance = MultiMajorScopePolicy.filterScopedMaintenanceTasks(maintenanceTasks, user, labs)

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

        if (preferences.maintenanceReminderEnabled) {
            val leadWindowMs = TimeUnit.DAYS.toMillis(3)
            scopedMaintenance
                .asSequence()
                .filter {
                    val eff = it.effectiveStatus(nowMillis)
                    eff == MaintenanceStatus.SCHEDULED || eff == MaintenanceStatus.OVERDUE
                }
                .forEach { task ->
                    val schedMs = task.scheduledAtMs
                    if (schedMs <= 0L) return@forEach
                    val soonTriggerMs = schedMs - leadWindowMs
                    if (soonTriggerMs > nowMillis) {
                        candidateDelays.add(soonTriggerMs - nowMillis)
                    }
                    if (schedMs > nowMillis) {
                        candidateDelays.add(schedMs - nowMillis)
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
                    allBookings = scopedBookings,
                    kbmExclusions = kbmExclusions,
                    operationalPolicy = operationalPolicy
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
