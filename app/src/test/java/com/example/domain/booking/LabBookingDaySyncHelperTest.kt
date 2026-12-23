package com.example.domain.booking

import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.Lab
import com.example.data.repository.governance.LabHoliday
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemOperationalPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabBookingDaySyncHelperTest {

    private val labTik = Lab(
        id = "tik",
        code = "TIK",
        name = "Lab TIK",
        majorId = "major_tjkt",
        majorCode = "TJKT"
    )

    private val labRpl = Lab(
        id = "rpl",
        code = "RPL",
        name = "Lab RPL",
        majorId = "major_pplg",
        majorCode = "PPLG"
    )

    private val labs = listOf(labTik, labRpl)

    private val schoolHours = SchoolOperationalHours(
        startTime = "07:00",
        endTime = "16:00",
        workDays = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
    )

    private val mondayIso = "2026-12-21"
    private val sundayIso = "2026-12-27"

    private fun kbmBooking(
        id: String,
        labId: String = "TIK",
        dayOfWeek: String = "Senin",
        lessonHour: String = "07:30 - 09:30",
        majorId: String = "",
        majorCode: String = ""
    ) = LabBooking(
        id = id,
        labId = labId,
        majorId = majorId,
        majorCode = majorCode,
        bookingType = "KBM_TETAP",
        isRecurringKBM = true,
        dayOfWeek = dayOfWeek,
        lessonHour = lessonHour,
        subjectName = "Jaringan Dasar",
        teacherName = "Pak Budi",
        status = BookingStatus.APPROVED.code
    )

    private fun regularBooking(
        id: String,
        labId: String = "TIK",
        dateString: String = mondayIso,
        lessonHour: String = "10:00 - 11:30",
        status: BookingStatus = BookingStatus.APPROVED,
        isFullDay: Boolean = false,
        overrideKbm: Boolean = false
    ) = LabBooking(
        id = id,
        labId = labId,
        bookingType = "REGULAR",
        isRecurringKBM = false,
        dateString = dateString,
        lessonHour = lessonHour,
        purpose = "Rapat Lab",
        isFullDay = isFullDay,
        overrideKbm = overrideKbm,
        status = status.code
    )

    @Test
    fun resolveBookingsForDate_normalWorkday_showsOnlyMatchingDayKbmWithDisplayMetadata() {
        val kbmMonday = kbmBooking(id = "kbm_mon", dayOfWeek = "Senin", lessonHour = "07:30 - 09:30")
        val kbmTuesday = kbmBooking(id = "kbm_tue", dayOfWeek = "Selasa", lessonHour = "08:00 - 10:00")
        val regMonday = regularBooking(id = "reg_mon", dateString = mondayIso, lessonHour = "13:00 - 14:30")

        val res = LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = listOf(kbmMonday, kbmTuesday, regMonday),
            targetIsoDate = mondayIso,
            labs = labs,
            schoolHours = schoolHours
        )

        assertEquals(LabBookingDayPolicyStatus.NORMAL, res.policyStatus)
        assertEquals(0, res.hiddenKbmCount)
        assertEquals(listOf("kbm_mon", "reg_mon"), res.entries.map { it.booking.id })

        val kbmEntry = res.entries.first { it.booking.id == "kbm_mon" }
        assertTrue(kbmEntry.displayInfo.isKbm)
        assertFalse(kbmEntry.displayInfo.wasAdjusted)
        assertEquals(mondayIso, kbmEntry.displayInfo.targetIsoDate)
        assertEquals("Senin", kbmEntry.displayInfo.dayName)
        assertTrue(kbmEntry.displayInfo.effectiveTimeLabel.contains("07:30"))
        assertTrue(kbmEntry.displayInfo.effectiveTimeLabel.contains("09:30"))
        assertTrue(kbmEntry.displayInfo.effectiveTimeLabel.contains("WIB"))
        assertTrue(kbmEntry.displayInfo.displayDateLabel.contains("2026"))
    }

    @Test
    fun resolveBookingsForDate_kbmExclusionScopeLab_hidesOnlyTargetLabAndKeepsRegular() {
        val kbmTik = kbmBooking(id = "kbm_tik", labId = "TIK")
        val kbmRpl = kbmBooking(id = "kbm_rpl", labId = "RPL")
        val regTik = regularBooking(id = "reg_tik", labId = "TIK", dateString = mondayIso)
        val exclusion = KbmExclusion(
            id = "ex_lab",
            title = "Ujian Praktik TIK",
            scopeType = KbmExclusion.SCOPE_LAB,
            labId = "TIK",
            startDateIso = mondayIso,
            endDateIso = mondayIso,
            isActive = true
        )

        val res = LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = listOf(kbmTik, kbmRpl, regTik),
            targetIsoDate = mondayIso,
            labs = labs,
            schoolHours = schoolHours,
            kbmExclusions = listOf(exclusion),
            selectedLabFilter = "TIK"
        )

        assertEquals(LabBookingDayPolicyStatus.NO_KBM, res.policyStatus)
        assertEquals(1, res.hiddenKbmCount)
        assertEquals(listOf("kbm_rpl", "reg_tik"), res.entries.map { it.booking.id })
        assertTrue(res.policyReasonId.contains("Ujian Praktik TIK"))
    }

    @Test
    fun resolveBookingsForDate_kbmExclusionScopeMajor_enrichesBlankMajorFromLabMetadata() {
        val kbmTikBlankMajor = kbmBooking(id = "kbm_tik", labId = "TIK", majorId = "", majorCode = "")
        val kbmRplBlankMajor = kbmBooking(id = "kbm_rpl", labId = "RPL", majorId = "", majorCode = "")
        val exclusionMajorTjkt = KbmExclusion(
            id = "ex_major",
            title = "Kunjungan Industri TJKT",
            scopeType = KbmExclusion.SCOPE_MAJOR,
            labId = "ALL",
            majorId = "major_tjkt",
            majorCode = "TJKT",
            startDateIso = mondayIso,
            endDateIso = mondayIso,
            isActive = true
        )

        val res = LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = listOf(kbmTikBlankMajor, kbmRplBlankMajor),
            targetIsoDate = mondayIso,
            labs = labs,
            schoolHours = schoolHours,
            kbmExclusions = listOf(exclusionMajorTjkt),
            selectedLabFilter = "ALL"
        )

        assertEquals(1, res.hiddenKbmCount)
        assertEquals(listOf("kbm_rpl"), res.entries.map { it.booking.id })
        // Original booking reference must not be mutated
        assertEquals("", kbmTikBlankMajor.majorId)
    }

    @Test
    fun resolveBookingsForDate_kbmExclusionScopeSchool_hidesAllKbmAndKeepsRegular() {
        val kbmTik = kbmBooking(id = "kbm_tik", labId = "TIK")
        val kbmRpl = kbmBooking(id = "kbm_rpl", labId = "RPL")
        val regTik = regularBooking(id = "reg_tik", labId = "TIK", dateString = mondayIso)
        val exclusionSchool = KbmExclusion(
            id = "ex_school",
            title = "Pembagian Rapor",
            scopeType = KbmExclusion.SCOPE_SCHOOL,
            labId = "ALL",
            startDateIso = mondayIso,
            endDateIso = mondayIso,
            isActive = true
        )

        val res = LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = listOf(kbmTik, kbmRpl, regTik),
            targetIsoDate = mondayIso,
            labs = labs,
            schoolHours = schoolHours,
            kbmExclusions = listOf(exclusionSchool)
        )

        assertEquals(LabBookingDayPolicyStatus.NO_KBM, res.policyStatus)
        assertEquals(2, res.hiddenKbmCount)
        assertEquals(listOf("reg_tik"), res.entries.map { it.booking.id })
    }

    @Test
    fun resolveBookingsForDate_holidayPolicy_hidesKbmAndKeepsRegular() {
        val kbmTik = kbmBooking(id = "kbm_tik", labId = "TIK")
        val regTik = regularBooking(id = "reg_tik", labId = "TIK", dateString = mondayIso)
        val policy = SystemOperationalPolicy(
            holidays = listOf(LabHoliday(dateIso = mondayIso, label = "Libur Nasional"))
        )

        val res = LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = listOf(kbmTik, regTik),
            targetIsoDate = mondayIso,
            labs = labs,
            schoolHours = schoolHours,
            operationalPolicy = policy
        )

        assertEquals(LabBookingDayPolicyStatus.HOLIDAY, res.policyStatus)
        assertEquals(1, res.hiddenKbmCount)
        assertEquals(listOf("reg_tik"), res.entries.map { it.booking.id })
    }

    @Test
    fun resolveBookingsForDate_nonWorkday_setsNonWorkDayHidesKbmAndKeepsRegular() {
        val kbmSunday = kbmBooking(id = "kbm_sun", dayOfWeek = "Minggu")
        val regSunday = regularBooking(id = "reg_sun", dateString = sundayIso)

        val res = LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = listOf(kbmSunday, regSunday),
            targetIsoDate = sundayIso,
            labs = labs,
            schoolHours = schoolHours
        )

        assertEquals(LabBookingDayPolicyStatus.NON_WORK_DAY, res.policyStatus)
        assertEquals(1, res.hiddenKbmCount)
        assertEquals(listOf("reg_sun"), res.entries.map { it.booking.id })
    }

    @Test
    fun resolveBookingsForDate_fullDayAndPartialOverride_adjustOrHideKbm() {
        val kbmTik = kbmBooking(id = "kbm_tik", labId = "TIK", lessonHour = "07:00 - 12:00")
        val fullDayOverride = regularBooking(
            id = "reg_full",
            labId = "TIK",
            dateString = mondayIso,
            lessonHour = "07:00 - 16:00",
            isFullDay = true
        )

        val fullRes = LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = listOf(kbmTik, fullDayOverride),
            targetIsoDate = mondayIso,
            labs = labs,
            schoolHours = schoolHours
        )
        assertEquals(1, fullRes.hiddenKbmCount)
        assertEquals(listOf("reg_full"), fullRes.entries.map { it.booking.id })

        val partialOverride = regularBooking(
            id = "reg_partial",
            labId = "TIK",
            dateString = mondayIso,
            lessonHour = "09:00 - 10:00",
            overrideKbm = true
        )
        val partialRes = LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = listOf(kbmTik, partialOverride),
            targetIsoDate = mondayIso,
            labs = labs,
            schoolHours = schoolHours
        )
        assertEquals(0, partialRes.hiddenKbmCount)
        val kbmEntry = partialRes.entries.first { it.booking.id == "kbm_tik" }
        assertTrue(kbmEntry.displayInfo.wasAdjusted)
        assertTrue(kbmEntry.displayInfo.adjustmentNote.isNotBlank())
        assertTrue(kbmEntry.displayInfo.effectiveTimeLabel.contains("07:00"))
        assertTrue(kbmEntry.displayInfo.effectiveTimeLabel.contains("12:00"))
    }

    @Test
    fun resolveBookingsForDate_preservesNonActiveRegularBookingStatuses() {
        val completed = regularBooking(id = "reg_done", dateString = mondayIso, status = BookingStatus.COMPLETED)
        val rejected = regularBooking(id = "reg_rej", dateString = mondayIso, status = BookingStatus.REJECTED)

        val res = LabBookingDaySyncHelper.resolveBookingsForDate(
            bookings = listOf(completed, rejected),
            targetIsoDate = mondayIso,
            labs = labs,
            schoolHours = schoolHours
        )

        assertEquals(listOf("reg_done", "reg_rej"), res.entries.map { it.booking.id })
    }

    @Test
    fun shiftIsoDate_handlesMonthAndYearBoundaries() {
        assertEquals("2027-01-01", LabBookingDaySyncHelper.shiftIsoDate("2026-12-31", 1))
        assertEquals("2026-12-31", LabBookingDaySyncHelper.shiftIsoDate("2027-01-01", -1))
        assertEquals("2026-02-28", LabBookingDaySyncHelper.shiftIsoDate("2026-03-01", -1))
        assertEquals("2026-03-01", LabBookingDaySyncHelper.shiftIsoDate("2026-02-28", 1))
    }

    @Test
    fun formatDayAndDate_formatsIndonesianAndEnglishLabels() {
        val idLabel = LabBookingDaySyncHelper.formatDayAndDate(mondayIso, isEnglish = false)
        val enLabel = LabBookingDaySyncHelper.formatDayAndDate(mondayIso, isEnglish = true)
        assertTrue(idLabel.startsWith("Senin"))
        assertTrue(idLabel.contains("21"))
        assertTrue(idLabel.contains("2026"))
        assertTrue(enLabel.startsWith("Monday"))
        assertTrue(enLabel.contains("21"))
        assertTrue(enLabel.contains("2026"))
    }
}
