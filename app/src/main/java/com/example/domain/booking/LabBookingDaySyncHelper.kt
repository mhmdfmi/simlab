package com.example.domain.booking

import com.example.data.model.booking.KbmExclusion
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.Lab
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.SchoolCalendarResolver
import com.example.util.ScheduleTimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class LabBookingDayPolicyStatus {
    NORMAL,
    NO_KBM,
    HOLIDAY,
    NON_WORK_DAY
}

data class LabBookingDayDisplayInfo(
    val targetIsoDate: String,
    val dayName: String,
    val displayDateLabel: String,
    val effectiveTimeLabel: String,
    val isKbm: Boolean,
    val wasAdjusted: Boolean = false,
    val adjustmentNote: String = ""
)

data class LabBookingDayEntry(
    val booking: LabBooking,
    val displayInfo: LabBookingDayDisplayInfo
)

data class LabBookingDayResolution(
    val targetIsoDate: String,
    val dayName: String,
    val entries: List<LabBookingDayEntry>,
    val policyStatus: LabBookingDayPolicyStatus,
    val policyReasonId: String = "",
    val policyReasonEn: String = "",
    val hiddenKbmCount: Int = 0,
    val activeExclusions: List<KbmExclusion> = emptyList()
)

object LabBookingDaySyncHelper {

    fun shiftIsoDate(isoDate: String, deltaDays: Int): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val cal = Calendar.getInstance()
        val parsed = runCatching { sdf.parse(isoDate.trim()) }.getOrNull()
        if (parsed != null) {
            cal.time = parsed
        }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        return sdf.format(cal.time)
    }

    fun formatDayAndDate(isoDate: String, isEnglish: Boolean = false): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val parsed = runCatching { sdf.parse(isoDate.trim()) }.getOrNull() ?: return isoDate
        val locale = if (isEnglish) Locale.US else Locale.forLanguageTag("id-ID")
        val dayAndDate = SimpleDateFormat("EEEE, dd MMM yyyy", locale).format(parsed)
        return dayAndDate.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    fun resolveBookingsForDate(
        bookings: List<LabBooking>,
        targetIsoDate: String,
        labs: List<Lab>,
        schoolHours: SchoolOperationalHours,
        kbmExclusions: List<KbmExclusion> = emptyList(),
        operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
        selectedLabFilter: String = "ALL"
    ): LabBookingDayResolution {
        val cleanIso = targetIsoDate.trim().ifBlank { ScheduleTimeUtils.todayIsoDate() }
        val dayName = ScheduleTimeUtils.dayNameFromIsoDate(cleanIso)
        val isWorkDay = schoolHours.workDays.any { it.equals(dayName, ignoreCase = true) }

        val labsByCode = labs.associateBy { it.code.trim().uppercase() }
        val originalById = LinkedHashMap<String, LabBooking>()
        val normalizedBookings = bookings.mapIndexed { idx, booking ->
            val key = booking.id.ifBlank { "__tmp_$idx" }
            originalById[key] = booking
            val labMeta = labsByCode[booking.labId.trim().uppercase()]
            booking.copy(
                id = key,
                labId = booking.labId.trim().uppercase(),
                majorId = booking.majorId.ifBlank { labMeta?.effectiveMajorId().orEmpty() },
                majorCode = booking.majorCode.ifBlank { labMeta?.effectiveMajorCode().orEmpty() }
            )
        }

        val activeExclusions = kbmExclusions.filter { ex ->
            ex.isActive && ex.coversDate(cleanIso)
        }

        val resolved = ScheduleTimeUtils.resolveEffectiveDaySchedule(
            isoDate = cleanIso,
            dayName = dayName,
            labFilter = "ALL",
            schoolHours = schoolHours,
            allBookings = normalizedBookings,
            kbmExclusions = activeExclusions,
            operationalPolicy = operationalPolicy
        )

        val entries = mutableListOf<LabBookingDayEntry>()
        var hiddenKbmCount = 0

        resolved.effectiveKbmEntries.forEach { effectiveKbm ->
            val original = originalById[effectiveKbm.masterBooking.id] ?: effectiveKbm.masterBooking
            if (effectiveKbm.isCompletelyReplaced || effectiveKbm.effectiveSegments.isEmpty()) {
                hiddenKbmCount += 1
                return@forEach
            }
            val effectiveTime = effectiveKbm.effectiveSegments.joinToString(", ") { "${it.format()} WIB" }
            entries.add(
                LabBookingDayEntry(
                    booking = original,
                    displayInfo = LabBookingDayDisplayInfo(
                        targetIsoDate = cleanIso,
                        dayName = dayName,
                        displayDateLabel = formatDayAndDate(cleanIso),
                        effectiveTimeLabel = effectiveTime,
                        isKbm = true,
                        wasAdjusted = effectiveKbm.wasAdjusted,
                        adjustmentNote = if (effectiveKbm.wasAdjusted) effectiveKbm.adjustmentReason else ""
                    )
                )
            )
        }

        // Keep ALL regular (non-KBM) bookings falling on targetIsoDate regardless of No-KBM/holiday or status
        bookings.forEach { booking ->
            if (!booking.isKbmSchedule() && ScheduleTimeUtils.doesDatedBookingFallOnDate(booking, cleanIso)) {
                val timeLabel = when {
                    booking.lessonHour.isNotBlank() -> {
                        if (booking.lessonHour.contains("WIB", ignoreCase = true)) booking.lessonHour
                        else "${booking.lessonHour} WIB"
                    }
                    else -> {
                        val window = ScheduleTimeUtils.extractBookingWindowOnDate(booking, cleanIso, schoolHours)
                        window?.let { "${it.format()} WIB" }.orEmpty()
                    }
                }
                entries.add(
                    LabBookingDayEntry(
                        booking = booking,
                        displayInfo = LabBookingDayDisplayInfo(
                            targetIsoDate = cleanIso,
                            dayName = dayName,
                            displayDateLabel = formatDayAndDate(cleanIso),
                            effectiveTimeLabel = timeLabel,
                            isKbm = false
                        )
                    )
                )
            }
        }

        val cleanLabFilter = selectedLabFilter.trim().takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
        val targetLabMeta = cleanLabFilter?.let { labsByCode[it.uppercase()] }
        val dayCal = SchoolCalendarResolver.resolveDay(
            isoDate = cleanIso,
            policy = operationalPolicy,
            kbmExclusions = activeExclusions,
            labId = cleanLabFilter ?: "ALL",
            majorId = targetLabMeta?.effectiveMajorId(),
            majorCode = targetLabMeta?.effectiveMajorCode()
        )

        val scopedExclusions = activeExclusions.filter { ex ->
            cleanLabFilter == null || ex.appliesToLab(
                targetLabId = cleanLabFilter,
                targetMajorId = targetLabMeta?.effectiveMajorId(),
                targetMajorCode = targetLabMeta?.effectiveMajorCode()
            )
        }

        val policyStatus: LabBookingDayPolicyStatus
        val policyReasonId: String
        val policyReasonEn: String
        when {
            dayCal.blocksOperations -> {
                policyStatus = LabBookingDayPolicyStatus.HOLIDAY
                policyReasonId = dayCal.blockReasonId.ifBlank { dayCal.primaryEvent?.titleId.orEmpty().ifBlank { "Hari Libur" } }
                policyReasonEn = dayCal.blockReasonEn.ifBlank { dayCal.primaryEvent?.titleEn.orEmpty().ifBlank { "Holiday" } }
            }
            dayCal.suppressesRegularKbm -> {
                policyStatus = LabBookingDayPolicyStatus.NO_KBM
                val exTitle = scopedExclusions.firstOrNull()?.title.orEmpty()
                policyReasonId = dayCal.blockReasonId.ifBlank {
                    if (exTitle.isNotBlank()) "Tanpa KBM ($exTitle)" else "Masuk Tanpa KBM"
                }
                policyReasonEn = dayCal.blockReasonEn.ifBlank {
                    if (exTitle.isNotBlank()) "No-KBM ($exTitle)" else "Open without KBM"
                }
            }
            !isWorkDay -> {
                policyStatus = LabBookingDayPolicyStatus.NON_WORK_DAY
                policyReasonId = "Di luar hari operasional sekolah ($dayName)"
                policyReasonEn = "Outside school operational days ($dayName)"
            }
            else -> {
                policyStatus = LabBookingDayPolicyStatus.NORMAL
                policyReasonId = ""
                policyReasonEn = ""
            }
        }

        return LabBookingDayResolution(
            targetIsoDate = cleanIso,
            dayName = dayName,
            entries = entries,
            policyStatus = policyStatus,
            policyReasonId = policyReasonId,
            policyReasonEn = policyReasonEn,
            hiddenKbmCount = hiddenKbmCount,
            activeExclusions = scopedExclusions
        )
    }
}
