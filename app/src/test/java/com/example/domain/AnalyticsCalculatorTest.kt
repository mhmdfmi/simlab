package com.example.domain

import com.example.data.model.inventory.Asset
import com.example.data.model.booking.BookingStatus
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.util.ScheduleTimeUtils
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.concurrent.TimeUnit
import com.example.domain.analytics.AnalyticsCalculator
import com.example.domain.analytics.AnalyticsPeriod

class AnalyticsCalculatorTest {

    private val majorTkj = SchoolMajor(id = "major_tkj", code = "TKJ", name = "Teknik Komputer & Jaringan")
    private val majorTkr = SchoolMajor(id = "major_tkr", code = "TKR", name = "Teknik Kendaraan Ringan")

    private val labTkj1 = Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "major_tkj", majorCode = "TKJ")
    private val labTkr1 = Lab(id = "TKR1", code = "TKR1", name = "Bengkel TKR 1", majorId = "major_tkr", majorCode = "TKR")
    private val labTik = Lab(
        id = "TIK",
        code = "TIK",
        name = "Lab TIK Bersama",
        majorId = Lab.SHARED_MAJOR_ID,
        majorCode = Lab.SHARED_MAJOR_CODE,
        isSharedRoom = true
    )
    private val labs = listOf(labTkj1, labTkr1, labTik)
    private val majors = listOf(majorTkj, majorTkr)

    private val permCreator = UserProfile(
        id = "u-perm",
        email = "muhamadfahmi3240@gmail.com",
        role = UserRole.CREATOR_WEB.code,
        isSystemOwner = true
    )

    private val kaprogTkj = UserProfile(
        id = "u-kaprog-tkj",
        email = "kaprog.tkj@school.sch.id",
        role = UserRole.KAPROG.code,
        assignedMajorId = "major_tkj",
        assignedMajorCode = "TKJ",
        assignedLabIds = listOf("TKJ1", "TIK")
    )

    private val nowMillis: Long = Calendar.getInstance().apply {
        set(2026, Calendar.NOVEMBER, 18, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val defaultHours = SchoolOperationalHours("07:00", "16:00", ScheduleTimeUtils.WORK_DAYS)

    private val sampleBookings = listOf(
        LabBooking(
            id = "b-tkj",
            labId = "TKJ1",
            majorId = "major_tkj",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Senin",
            lessonHour = "08:00 - 10:00",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        ),
        LabBooking(
            id = "b-tkr",
            labId = "TKR1",
            majorId = "major_tkr",
            bookingType = "REGULAR",
            dayOfWeek = "Selasa",
            dateString = "2026-11-17",
            lessonHour = "09:00 - 12:00",
            status = BookingStatus.APPROVED.code,
            startTime = Timestamp(Date(nowMillis - TimeUnit.DAYS.toMillis(1)))
        ),
        LabBooking(
            id = "b-tik",
            labId = "TIK",
            majorId = Lab.SHARED_MAJOR_ID,
            bookingType = "REGULAR",
            dayOfWeek = "Rabu",
            dateString = "2026-11-18",
            lessonHour = "13:00 - 14:00",
            status = BookingStatus.APPROVED.code,
            startTime = Timestamp(Date(nowMillis))
        )
    )

    private val sampleLoans = listOf(
        EquipmentLoan(
            id = "l-tkj",
            labId = "TKJ1",
            majorId = "major_tkj",
            status = LoanStatus.OVERDUE.code,
            loanDate = Timestamp(Date(nowMillis - TimeUnit.DAYS.toMillis(2))),
            items = listOf(LoanItem(assetId = "a-tkj", assetName = "Router", quantity = 2))
        ),
        EquipmentLoan(
            id = "l-tkr",
            labId = "TKR1",
            majorId = "major_tkr",
            status = LoanStatus.BORROWED.code,
            loanDate = Timestamp(Date(nowMillis - TimeUnit.DAYS.toMillis(1))),
            items = listOf(LoanItem(assetId = "a-tkr", assetName = "Dongkrak", quantity = 1))
        )
    )

    private val sampleAssets = listOf(
        Asset(
            id = "a-tkj",
            labId = "TKJ1",
            majorId = "major_tkj",
            totalStock = 10,
            availableStock = 7,
            goodCount = 9,
            minorDamageCount = 1
        ),
        Asset(
            id = "a-tkr",
            labId = "TKR1",
            majorId = "major_tkr",
            totalStock = 5,
            availableStock = 4,
            goodCount = 5
        )
    )

    @Test
    fun nonPermanentUser_isStrictlyScopedToOwnMajorEvenIfSelectedMajorIsAll() {
        val summary = AnalyticsCalculator.calculate(
            user = kaprogTkj,
            labs = labs,
            majors = majors,
            bookings = sampleBookings,
            assets = sampleAssets,
            loans = sampleLoans,
            schoolHours = defaultHours,
            period = AnalyticsPeriod.MONTH_30D,
            selectedMajorId = "ALL",
            nowMillis = nowMillis
        )

        assertEquals("TKJ", summary.activeMajorFilterCode)
        assertEquals(2, summary.totalBookings) // TKJ1 + shared TIK
        assertEquals(3.0f, summary.totalUtilizationHours, 0.01f)
        assertEquals(1, summary.activeLoansCount)
        assertEquals(1, summary.overdueLoansCount)
        assertEquals(9, summary.assetHealth.goodUnits)
        assertEquals(1, summary.assetHealth.minorDamageUnits)
        assertEquals(2, summary.assetHealth.borrowedUnits)
        assertEquals(1, summary.majorComparisons.size)
        assertEquals("TKJ", summary.majorComparisons.first().majorCode)
    }

    @Test
    fun permanentCreator_canViewAllMajorsAndFilterPerMajor() {
        val allSummary = AnalyticsCalculator.calculate(
            user = permCreator,
            labs = labs,
            majors = majors,
            bookings = sampleBookings,
            assets = sampleAssets,
            loans = sampleLoans,
            schoolHours = defaultHours,
            period = AnalyticsPeriod.MONTH_30D,
            selectedMajorId = "ALL",
            nowMillis = nowMillis
        )

        assertEquals("Semua Jurusan", allSummary.activeMajorFilterCode)
        assertEquals(3, allSummary.totalBookings)
        assertEquals(6.0f, allSummary.totalUtilizationHours, 0.01f)
        assertEquals(2, allSummary.activeLoansCount)
        assertEquals(14, allSummary.assetHealth.goodUnits)
        assertEquals(1, allSummary.assetHealth.minorDamageUnits)
        assertEquals(3, allSummary.assetHealth.borrowedUnits)
        assertEquals(2, allSummary.majorComparisons.size)
    }

    @Test
    fun stafLab_analyticsIsScopedStrictlyToAssignedLabsAndMajor() {
        val labTkj2 = Lab(id = "TKJ2", code = "TKJ2", name = "Lab TKJ 2", majorId = "major_tkj", majorCode = "TKJ")
        val stafTkj1Only = UserProfile(
            id = "u-staf-tkj1",
            email = "staf.tkj1@school.sch.id",
            role = UserRole.STAF_LAB.code,
            assignedMajorId = "major_tkj",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )
        val extraBookingTkj2 = LabBooking(
            id = "b-tkj2",
            labId = "TKJ2",
            majorId = "major_tkj",
            bookingType = "KBM_TETAP",
            dayOfWeek = "Kamis",
            lessonHour = "08:00 - 10:00",
            isRecurringKBM = true,
            status = BookingStatus.APPROVED.code
        )
        val extraAssetTkj2 = Asset(
            id = "a-tkj2",
            labId = "TKJ2",
            majorId = "major_tkj",
            totalStock = 20,
            availableStock = 20,
            goodCount = 20
        )

        val summary = AnalyticsCalculator.calculate(
            user = stafTkj1Only,
            labs = labs + labTkj2,
            majors = majors,
            bookings = sampleBookings + extraBookingTkj2,
            assets = sampleAssets + extraAssetTkj2,
            loans = sampleLoans,
            schoolHours = defaultHours,
            period = AnalyticsPeriod.MONTH_30D,
            selectedMajorId = "ALL",
            nowMillis = nowMillis
        )

        assertEquals("TKJ", summary.activeMajorFilterCode)
        assertEquals(1, summary.labUtilizations.size)
        assertEquals("TKJ1", summary.labUtilizations.first().labCode)
        assertEquals(1, summary.totalBookings)
        assertEquals(10, summary.assetHealth.totalUnits)
        assertEquals(1, summary.activeLoansCount)
        assertEquals(1, summary.majorComparisons.size)
    }
}
