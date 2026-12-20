package com.example.domain

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.CachedHolidayDocument
import com.example.domain.shared.CachedHolidayEntry
import com.example.domain.shared.CalendarDayOperationalMode
import com.example.domain.shared.CalendarOverrideEntry
import com.example.domain.shared.CalendarSyncConfig
import com.example.domain.shared.GlobalHolidayCacheStore
import com.example.domain.shared.SchoolCalendarResolver
import com.example.domain.shared.SchoolCalendarYearBounds
import com.example.ui.components.shared.HolidayAwareCalendarDatePickerModal
import com.example.ui.theme.SimlabTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HolidayCacheAndBoundsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        GlobalHolidayCacheStore.clearForTests()
    }

    @After
    fun tearDown() {
        GlobalHolidayCacheStore.clearForTests()
    }

    @Test
    fun yearBoundsLockPastAndFarFutureYears() {
        val refYear = 2026
        assertEquals(listOf(2026, 2027), SchoolCalendarYearBounds.allowedYears(refYear))
        assertFalse(SchoolCalendarYearBounds.isYearAllowed(2025, refYear))
        assertTrue(SchoolCalendarYearBounds.isYearAllowed(2026, refYear))
        assertTrue(SchoolCalendarYearBounds.isYearAllowed(2027, refYear))
        assertFalse(SchoolCalendarYearBounds.isYearAllowed(2028, refYear))

        assertFalse(SchoolCalendarYearBounds.isDateIsoAllowed("2025-12-31", refYear))
        assertTrue(SchoolCalendarYearBounds.isDateIsoAllowed("2026-06-01", refYear))
        assertFalse(SchoolCalendarYearBounds.isDateIsoAllowed("2028-01-01", refYear))

        assertEquals(2026 to 0, SchoolCalendarYearBounds.clampYearMonth(2025, 11, refYear))
        assertEquals(2027 to 11, SchoolCalendarYearBounds.clampYearMonth(2028, 0, refYear))
        assertEquals("2026-01-01", SchoolCalendarYearBounds.clampIsoDate("2024-05-10", refYear))
        assertEquals("2027-12-31", SchoolCalendarYearBounds.clampIsoDate("2029-02-01", refYear))
    }

    @Test
    fun resolverMergesApiHolidayCacheAndPreservesManualOverridePriority() {
        val apiCache = mapOf(
            2026 to CachedHolidayDocument(
                year = 2026,
                provider = "apiindonesia",
                updatedAt = "2026-12-20T05:00:00.000Z",
                holidays = listOf(
                    CachedHolidayEntry("2026-07-07", "Libur Revisi SKB Uji", isJointLeave = false),
                    CachedHolidayEntry("2026-12-24", "Cuti Bersama Natal (API)", isJointLeave = true)
                )
            )
        )
        val policy = SystemOperationalPolicy(
            calendarSyncConfig = CalendarSyncConfig(
                syncNationalHolidays = true,
                syncJointLeave = true,
                syncMuhammadiyahCalendar = true,
                defaultJointLeaveMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
            ),
            specialDayOverrides = listOf(
                CalendarOverrideEntry(
                    dateIso = "2026-07-07",
                    mode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
                    customLabel = "Tetap Masuk Rapat"
                )
            )
        )

        val overridden = SchoolCalendarResolver.resolveDay(
            isoDate = "2026-07-07",
            policy = policy,
            apiHolidayCache = apiCache
        )
        assertEquals(CalendarDayOperationalMode.OPEN_WITH_NOTICE, overridden.mode)
        assertTrue(overridden.isOverridden)

        val jointLeave = SchoolCalendarResolver.resolveDay(
            isoDate = "2026-12-24",
            policy = policy,
            apiHolidayCache = apiCache
        )
        assertEquals(CalendarDayOperationalMode.OPEN_WITH_NOTICE, jointLeave.mode)
        assertTrue(jointLeave.events.any { it.titleId == "Cuti Bersama Natal (API)" })

        // Muhammadiyah date stays intact alongside API SKB cache
        val muh = SchoolCalendarResolver.resolveDay(
            isoDate = "2026-03-20",
            policy = policy,
            apiHolidayCache = apiCache
        )
        assertTrue(muh.hasMuhammadiyahEvent)
        assertEquals(CalendarDayOperationalMode.FULL_HOLIDAY, muh.mode)
    }

    @Test
    fun datePickerModalLocksPreviousYearAndShowsOnlyAllowedYears() {
        val currentYear = SchoolCalendarYearBounds.currentYearWib()
        val prevYear = currentYear - 1
        val nextYear = currentYear + 1
        val janCurrent = String.format("%04d-01-15", currentYear)

        composeRule.setContent {
            SimlabTheme {
                HolidayAwareCalendarDatePickerModal(
                    initialIsoDate = janCurrent,
                    onDismiss = {},
                    onDateSelected = { _, _, _, _ -> }
                )
            }
        }

        // At January of currentYear, navigating backwards must be disabled
        composeRule.onNodeWithTag("btn_picker_prev_month").assertIsNotEnabled()

        // Year picker exposes strictly [currentYear, currentYear + 1]
        composeRule.onNodeWithTag("btn_picker_toggle_year").performClick()
        composeRule.onNodeWithText(currentYear.toString()).assertExists()
        composeRule.onNodeWithText(nextYear.toString()).assertExists()
        composeRule.onNodeWithText(prevYear.toString()).assertDoesNotExist()
    }
}
