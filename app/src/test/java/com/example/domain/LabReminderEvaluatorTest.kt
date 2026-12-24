package com.example.domain

import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.notification.ReminderPreferences
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.util.ScheduleTimeUtils
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.concurrent.TimeUnit
import com.example.domain.booking.LabReminderEvaluator

class LabReminderEvaluatorTest {

    private val labTkj1 = Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "major_tkj", majorCode = "TKJ")
    private val labTkr1 = Lab(id = "TKR1", code = "TKR1", name = "Bengkel TKR 1", majorId = "major_tkr", majorCode = "TKR")
    private val allLabs = listOf(labTkj1, labTkr1)

    private val kaprogTkj = UserProfile(
        id = "u-kaprog-tkj",
        email = "kaprog.tkj@school.sch.id",
        role = UserRole.KAPROG.code,
        assignedMajorId = "major_tkj",
        assignedMajorCode = "TKJ",
        assignedLabIds = listOf("TKJ1")
    )

    // Fixed time: Wednesday 2026-11-18 at 07:15:00 local time
    private val nowMillis: Long = Calendar.getInstance().apply {
        set(2026, Calendar.NOVEMBER, 18, 7, 15, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val defaultHours = SchoolOperationalHours(
        startTime = "07:00",
        endTime = "16:00",
        workDays = ScheduleTimeUtils.WORK_DAYS
    )

    @Test
    fun evaluate_detectsDueSoonOverdueAndUpcomingKbmWithinMajorScopeOnly() {
        val overdueLoanTkj = EquipmentLoan(
            id = "loan-overdue",
            labId = "TKJ1",
            borrowerName = "Budi",
            dueDate = Timestamp(Date(nowMillis - TimeUnit.HOURS.toMillis(3))),
            status = LoanStatus.BORROWED.code,
            items = listOf(LoanItem(assetId = "a1", assetName = "Mikrotik", quantity = 2))
        )
        val dueSoonLoanTkj = EquipmentLoan(
            id = "loan-soon",
            labId = "TKJ1",
            borrowerName = "Siti",
            dueDate = Timestamp(Date(nowMillis + TimeUnit.HOURS.toMillis(6))),
            status = LoanStatus.BORROWED.code,
            items = listOf(LoanItem(assetId = "a2", assetName = "Crimping", quantity = 1))
        )
        val returnedLoanTkj = EquipmentLoan(
            id = "loan-returned",
            labId = "TKJ1",
            borrowerName = "Andi",
            dueDate = Timestamp(Date(nowMillis - TimeUnit.HOURS.toMillis(2))),
            status = LoanStatus.RETURNED.code,
            items = listOf(LoanItem(assetId = "a3", assetName = "LAN Tester", quantity = 1))
        )
        val overdueLoanTkr = EquipmentLoan(
            id = "loan-tkr",
            labId = "TKR1",
            borrowerName = "Roni",
            dueDate = Timestamp(Date(nowMillis - TimeUnit.HOURS.toMillis(5))),
            status = LoanStatus.OVERDUE.code,
            items = listOf(LoanItem(assetId = "a4", assetName = "Scanner OBD", quantity = 1))
        )

        val upcomingKbmTkj = LabBooking(
            id = "kbm-tkj",
            labId = "TKJ1",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Rabu",
            lessonHour = "07:30 - 10:00",
            subjectName = "ASJ",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )
        val tooFarKbmTkj = LabBooking(
            id = "kbm-tkj-late",
            labId = "TKJ1",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Rabu",
            lessonHour = "13:00 - 15:00",
            subjectName = "TLJ",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )
        val upcomingKbmTkr = LabBooking(
            id = "kbm-tkr",
            labId = "TKR1",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Rabu",
            lessonHour = "07:30 - 09:30",
            subjectName = "Chasis",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )

        val summary = LabReminderEvaluator.evaluate(
            user = kaprogTkj,
            labs = allLabs,
            loans = listOf(dueSoonLoanTkj, overdueLoanTkj, returnedLoanTkj, overdueLoanTkr),
            bookings = listOf(upcomingKbmTkj, tooFarKbmTkj, upcomingKbmTkr),
            schoolHours = defaultHours,
            preferences = ReminderPreferences(
                remindersEnabled = true,
                loanReminderEnabled = true,
                kbmReminderEnabled = true,
                kbmLeadMinutes = 30
            ),
            nowMillis = nowMillis
        )

        assertEquals(2, summary.loanAlerts.size)
        assertEquals(listOf("loan-overdue", "loan-soon"), summary.loanAlerts.map { it.loan.id })
        assertTrue(summary.loanAlerts[0].isOverdue)
        assertFalse(summary.loanAlerts[1].isOverdue)
        assertEquals("LOAN_loan-overdue_2026-11-18_OVERDUE", summary.loanAlerts[0].dedupeKey)
        assertEquals("LOAN_loan-soon_2026-11-18_DUE", summary.loanAlerts[1].dedupeKey)

        assertEquals(1, summary.kbmAlerts.size)
        assertEquals("kbm-tkj", summary.kbmAlerts.first().booking.id)
        assertEquals(15, summary.kbmAlerts.first().minutesUntilStart)
        assertEquals("KBM_kbm-tkj_2026-11-18_450", summary.kbmAlerts.first().dedupeKey)
    }

    @Test
    fun evaluate_respectsDisabledPreferences() {
        val loan = EquipmentLoan(
            id = "loan-overdue",
            labId = "TKJ1",
            dueDate = Timestamp(Date(nowMillis - 3_600_000L)),
            status = LoanStatus.OVERDUE.code,
            items = listOf(LoanItem(assetId = "a1", assetName = "Router", quantity = 1))
        )
        val disabledAll = LabReminderEvaluator.evaluate(
            user = kaprogTkj,
            labs = allLabs,
            loans = listOf(loan),
            bookings = emptyList(),
            schoolHours = defaultHours,
            preferences = ReminderPreferences(remindersEnabled = false),
            nowMillis = nowMillis
        )
        assertFalse(disabledAll.hasAnyAlert)
    }

    @Test
    fun nextTriggerDelayMillis_computesNearestLoanLeadDueAndUpcomingKbmWindow() {
        val futureLoan = EquipmentLoan(
            id = "loan-future",
            labId = "TKJ1",
            borrowerName = "Budi",
            dueDate = Timestamp(Date(nowMillis + TimeUnit.HOURS.toMillis(25))),
            status = LoanStatus.BORROWED.code,
            items = listOf(LoanItem(assetId = "a1", assetName = "Router", quantity = 1))
        )
        // 25h dueDate -> 24h lead trigger hits in exactly 1h
        val loanDelay = LabReminderEvaluator.nextTriggerDelayMillis(
            user = kaprogTkj,
            labs = allLabs,
            loans = listOf(futureLoan),
            bookings = emptyList(),
            schoolHours = defaultHours,
            preferences = ReminderPreferences(remindersEnabled = true, loanReminderEnabled = true, kbmReminderEnabled = false),
            nowMillis = nowMillis
        )
        assertEquals(TimeUnit.HOURS.toMillis(1), loanDelay)

        // KBM starts at 08:30 on Wednesday (today is 07:15) with lead 30 min -> lead trigger at 08:00 (45 min)
        val kbmFuture = LabBooking(
            id = "kbm-future",
            labId = "TKJ1",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Rabu",
            lessonHour = "08:30 - 10:00",
            subjectName = "ASJ",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )
        val kbmDelay = LabReminderEvaluator.nextTriggerDelayMillis(
            user = kaprogTkj,
            labs = allLabs,
            loans = emptyList(),
            bookings = listOf(kbmFuture),
            schoolHours = defaultHours,
            preferences = ReminderPreferences(remindersEnabled = true, loanReminderEnabled = false, kbmReminderEnabled = true, kbmLeadMinutes = 30),
            nowMillis = nowMillis
        )
        assertEquals(TimeUnit.MINUTES.toMillis(45), kbmDelay)

        // Disabled returns null
        val disabledDelay = LabReminderEvaluator.nextTriggerDelayMillis(
            user = kaprogTkj,
            labs = allLabs,
            loans = listOf(futureLoan),
            bookings = listOf(kbmFuture),
            schoolHours = defaultHours,
            preferences = ReminderPreferences(remindersEnabled = false),
            nowMillis = nowMillis
        )
        assertEquals(null, disabledDelay)
    }

    @Test
    fun evaluate_and_nextTriggerDelay_suppressKbmOnExclusionDate() {
        val upcomingKbmTkj = LabBooking(
            id = "kbm-tkj",
            labId = "TKJ1",
            majorId = "major_tkj",
            majorCode = "TKJ",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Rabu",
            lessonHour = "07:30 - 10:00",
            subjectName = "ASJ",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )
        val exclusionToday = KbmExclusion(
            id = "exc-1",
            title = "Rapat Dewan Guru",
            scopeType = KbmExclusion.SCOPE_SCHOOL,
            labId = "ALL",
            startDateIso = "2026-11-18",
            endDateIso = "2026-11-18",
            isActive = true
        )

        val summary = LabReminderEvaluator.evaluate(
            user = kaprogTkj,
            labs = allLabs,
            loans = emptyList(),
            bookings = listOf(upcomingKbmTkj),
            schoolHours = defaultHours,
            preferences = ReminderPreferences(
                remindersEnabled = true,
                loanReminderEnabled = false,
                kbmReminderEnabled = true,
                kbmLeadMinutes = 30
            ),
            nowMillis = nowMillis,
            kbmExclusions = listOf(exclusionToday)
        )
        assertTrue(summary.kbmAlerts.isEmpty())

        val nextDelay = LabReminderEvaluator.nextTriggerDelayMillis(
            user = kaprogTkj,
            labs = allLabs,
            loans = emptyList(),
            bookings = listOf(upcomingKbmTkj),
            schoolHours = defaultHours,
            preferences = ReminderPreferences(
                remindersEnabled = true,
                loanReminderEnabled = false,
                kbmReminderEnabled = true,
                kbmLeadMinutes = 30
            ),
            nowMillis = nowMillis,
            kbmExclusions = listOf(exclusionToday)
        )
        assertEquals(null, nextDelay)
    }
}
