package com.example.domain.analytics

import com.example.data.model.inventory.Asset
import com.example.data.model.booking.BookingStatus
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.util.ScheduleTimeUtils
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import com.example.domain.shared.MultiMajorScopePolicy

enum class AnalyticsPeriod(val code: String, val label: String, val daysLookback: Int?) {
    WEEK_7D("7D", "7 Hari", 7),
    MONTH_30D("30D", "30 Hari", 30),
    ALL_TIME("ALL", "Semua Waktu", null)
}

data class LabUtilizationStat(
    val labCode: String,
    val labName: String,
    val majorCode: String,
    val isSharedRoom: Boolean,
    val bookingCount: Int,
    val kbmSessionCount: Int,
    val totalMinutes: Int
) {
    val totalHours: Float get() = (totalMinutes / 60f)
    val roundedHoursLabel: String get() = "${((totalHours * 10f).roundToInt() / 10f)} jam"
}

data class AssetConditionSummary(
    val goodUnits: Int = 0,
    val minorDamageUnits: Int = 0,
    val heavyDamageUnits: Int = 0,
    val lostUnits: Int = 0,
    val borrowedUnits: Int = 0
) {
    val totalUnits: Int get() = goodUnits + minorDamageUnits + heavyDamageUnits + lostUnits
    val damagedOrLostUnits: Int get() = minorDamageUnits + heavyDamageUnits + lostUnits
}

data class MajorComparisonStat(
    val majorId: String,
    val majorCode: String,
    val bookingCount: Int,
    val activeLoanCount: Int,
    val totalAssetUnits: Int,
    val damagedUnits: Int
)

data class WeekdayActivityPoint(
    val dayLabel: String,
    val count: Int
)

data class AnalyticsSummary(
    val activeMajorFilterCode: String = "Semua",
    val period: AnalyticsPeriod = AnalyticsPeriod.MONTH_30D,
    val totalBookings: Int = 0,
    val totalUtilizationHours: Float = 0f,
    val activeLoansCount: Int = 0,
    val overdueLoansCount: Int = 0,
    val labUtilizations: List<LabUtilizationStat> = emptyList(),
    val assetHealth: AssetConditionSummary = AssetConditionSummary(),
    val majorComparisons: List<MajorComparisonStat> = emptyList(),
    val weekdayTrend: List<WeekdayActivityPoint> = emptyList()
)

/**
 * Pure domain analytics aggregator for lab utilization & asset health per jurusan.
 */
object AnalyticsCalculator {

    private val WEEKDAY_LABELS = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab")
    private val FULL_WEEKDAY_NAMES = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
    private val ACTIVE_BOOKING_STATUSES = setOf(BookingStatus.APPROVED.code, BookingStatus.COMPLETED.code, BookingStatus.PENDING.code)
    private val ACTIVE_LOAN_STATUSES = setOf(LoanStatus.BORROWED.code, LoanStatus.OVERDUE.code, LoanStatus.PARTIALLY_RETURNED.code)

    fun calculate(
        user: UserProfile?,
        labs: List<Lab>,
        majors: List<SchoolMajor>,
        bookings: List<LabBooking>,
        assets: List<Asset>,
        loans: List<EquipmentLoan>,
        schoolHours: SchoolOperationalHours,
        period: AnalyticsPeriod = AnalyticsPeriod.MONTH_30D,
        selectedMajorId: String = "ALL",
        nowMillis: Long = System.currentTimeMillis()
    ): AnalyticsSummary {
        val scopedLabs = MultiMajorScopePolicy.scopedLabsForUser(user, labs)
        val scopedBookings = MultiMajorScopePolicy.filterScopedBookings(bookings, user, labs)
        val scopedAssets = MultiMajorScopePolicy.filterScopedAssets(assets, user, labs)
        val scopedLoans = MultiMajorScopePolicy.filterScopedLoans(loans, user, labs)

        val effectiveMajorId = when {
            user != null && !user.isPermanentCreatorWeb && user.assignedMajorId.isNotBlank() -> user.assignedMajorId
            else -> selectedMajorId.trim().ifBlank { "ALL" }
        }

        val filteredLabs = if (effectiveMajorId == "ALL") {
            scopedLabs
        } else {
            scopedLabs.filter { it.majorId == effectiveMajorId || it.isSharedRoom }
        }
        val filteredLabCodes = filteredLabs.map { it.code.trim().uppercase() }.toSet()

        val cutoffMillis = period.daysLookback?.let { days ->
            nowMillis - TimeUnit.DAYS.toMillis(days.toLong())
        }

        val bookingsInPeriod = scopedBookings.filter { booking ->
            if (booking.status !in ACTIVE_BOOKING_STATUSES) return@filter false
            val matchesMajor = effectiveMajorId == "ALL" ||
                booking.labId.trim().uppercase() in filteredLabCodes ||
                (booking.labId == "ALL" && (booking.majorId == effectiveMajorId || booking.effectiveScopeType() == LabBooking.SCOPE_SHARED_GLOBAL))
            if (!matchesMajor) return@filter false
            if (booking.isKbmSchedule() || cutoffMillis == null) return@filter true
            val ts = booking.startTime?.toDate()?.time ?: booking.createdAt?.toDate()?.time ?: nowMillis
            ts >= cutoffMillis
        }

        val assetsInScope = scopedAssets.filter { asset ->
            effectiveMajorId == "ALL" || asset.labId.trim().uppercase() in filteredLabCodes || asset.majorId == effectiveMajorId
        }

        val loansInScope = scopedLoans.filter { loan ->
            val matchesMajor = effectiveMajorId == "ALL" || loan.labId.trim().uppercase() in filteredLabCodes || loan.majorId == effectiveMajorId
            if (!matchesMajor) return@filter false
            if (cutoffMillis == null) return@filter true
            val ts = loan.loanDate?.toDate()?.time ?: loan.createdAt?.toDate()?.time ?: nowMillis
            ts >= cutoffMillis
        }

        val labStats = filteredLabs.map { lab ->
            val labBookings = bookingsInPeriod.filter { b ->
                b.labId.equals(lab.code, ignoreCase = true) ||
                    (b.labId == "ALL" && (b.effectiveScopeType() == LabBooking.SCOPE_SHARED_GLOBAL || b.majorId == lab.majorId))
            }
            val kbmCount = labBookings.count { it.isKbmSchedule() }
            val totalMinutes = labBookings.sumOf { estimateBookingMinutes(it, schoolHours) }
            LabUtilizationStat(
                labCode = lab.code,
                labName = lab.name,
                majorCode = lab.effectiveMajorCode(),
                isSharedRoom = lab.isSharedRoom,
                bookingCount = labBookings.size,
                kbmSessionCount = kbmCount,
                totalMinutes = totalMinutes
            )
        }.sortedByDescending { it.totalMinutes }

        val activeLoans = scopedLoans.filter { it.status in ACTIVE_LOAN_STATUSES }
        val assetHealth = AssetConditionSummary(
            goodUnits = assetsInScope.sumOf { it.effectiveGoodCount() },
            minorDamageUnits = assetsInScope.sumOf { it.effectiveMinorDamageCount() },
            heavyDamageUnits = assetsInScope.sumOf { it.effectiveHeavyDamageCount() },
            lostUnits = assetsInScope.sumOf { it.effectiveLostCount() },
            borrowedUnits = assetsInScope.sumOf { it.activeLoanedQuantity(activeLoans) }
        )

        val majorComparisons = buildMajorComparisons(
            majors = majors,
            labs = scopedLabs,
            bookings = scopedBookings,
            assets = scopedAssets,
            loans = activeLoans,
            effectiveMajorId = effectiveMajorId
        )

        val weekdayTrend = FULL_WEEKDAY_NAMES.mapIndexed { idx, dayName ->
            val count = bookingsInPeriod.count { b ->
                val resolvedDay = b.dayOfWeek.ifBlank { ScheduleTimeUtils.dayNameFromIsoDate(b.dateString) }
                resolvedDay.equals(dayName, ignoreCase = true)
            }
            WeekdayActivityPoint(dayLabel = WEEKDAY_LABELS[idx], count = count)
        }

        val totalMinutesAll = labStats.sumOf { it.totalMinutes }
        val activeMajorCode = if (effectiveMajorId == "ALL") {
            "Semua Jurusan"
        } else {
            majors.firstOrNull { it.id == effectiveMajorId }?.code
                ?: user?.assignedMajorCode?.ifBlank { "Jurusan" }
                ?: "Jurusan"
        }

        return AnalyticsSummary(
            activeMajorFilterCode = activeMajorCode,
            period = period,
            totalBookings = bookingsInPeriod.size,
            totalUtilizationHours = totalMinutesAll / 60f,
            activeLoansCount = loansInScope.count { it.status in ACTIVE_LOAN_STATUSES },
            overdueLoansCount = loansInScope.count { it.status == LoanStatus.OVERDUE.code },
            labUtilizations = labStats,
            assetHealth = assetHealth,
            majorComparisons = majorComparisons,
            weekdayTrend = weekdayTrend
        )
    }

    private fun buildMajorComparisons(
        majors: List<SchoolMajor>,
        labs: List<Lab>,
        bookings: List<LabBooking>,
        assets: List<Asset>,
        loans: List<EquipmentLoan>,
        effectiveMajorId: String
    ): List<MajorComparisonStat> {
        val targetMajors = if (effectiveMajorId == "ALL") {
            majors
        } else {
            majors.filter { it.id == effectiveMajorId }
        }
        return targetMajors.map { major ->
            val majorLabCodes = labs.filter { it.majorId == major.id }
                .map { it.code.trim().uppercase() }
                .toSet()
            val bCount = bookings.count { b ->
                b.status in ACTIVE_BOOKING_STATUSES &&
                    (b.majorId == major.id || b.labId.trim().uppercase() in majorLabCodes)
            }
            val lCount = loans.count { l ->
                l.majorId == major.id || l.labId.trim().uppercase() in majorLabCodes
            }
            val majorAssets = assets.filter { a ->
                a.majorId == major.id || a.labId.trim().uppercase() in majorLabCodes
            }
            MajorComparisonStat(
                majorId = major.id,
                majorCode = major.code,
                bookingCount = bCount,
                activeLoanCount = lCount,
                totalAssetUnits = majorAssets.sumOf { it.totalStock.coerceAtLeast(0) },
                damagedUnits = majorAssets.sumOf { it.damagedOrLostCount() }
            )
        }
    }

    private fun estimateBookingMinutes(booking: LabBooking, schoolHours: SchoolOperationalHours): Int {
        if (booking.isFullDay) {
            val opStart = ScheduleTimeUtils.parseTimeMinutes(schoolHours.startTime) ?: (7 * 60)
            val opEnd = ScheduleTimeUtils.parseTimeMinutes(schoolHours.endTime) ?: (16 * 60)
            return (opEnd - opStart).coerceAtLeast(60)
        }
        val window = ScheduleTimeUtils.parseTimeRange(booking.lessonHour)
        if (window != null) return (window.endMinutes - window.startMinutes).coerceAtLeast(15)
        val s = booking.startTime?.toDate()?.time
        val e = booking.endTime?.toDate()?.time
        if (s != null && e != null && e > s) {
            return TimeUnit.MILLISECONDS.toMinutes(e - s).toInt().coerceIn(15, 12 * 60)
        }
        return 90
    }
}
